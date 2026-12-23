package dev.braindump.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.KeyFactory
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val PLAN_SCOPE = "chatgpt.tokens.use.direct"
const val SCOPES = "openid profile email offline_access resource.invoke $PLAN_SCOPE"
const val NEW_CLIENT = "dynamic_agent_client"

/** Tek bir giriş denemesinin gizli değerleri. */
class Attempt(port: Int, private val savedClientId: String?) {
    val state = random()
    val nonce = random()
    val verifier = random()
    val redirect = "http://127.0.0.1:$port/auth/callback"

    fun url(hostId: String): String {
        val p = linkedMapOf(
            "client_id" to (savedClientId ?: NEW_CLIENT), "ext_agent_host_id" to hostId, "response_type" to "code", "redirect_uri" to redirect,
            "scope" to SCOPES, "resource" to API, "state" to state, "nonce" to nonce, "code_challenge_method" to "S256", "code_challenge" to challenge(verifier),
        )
        if (savedClientId == null) p["agent_name_hint"] = "BrainDump"
        return AUTH_URL + "?" + form(p)
    }

    /** Dönüş adresini doğrular; (kod, client_id) verir. */
    fun accept(q: Map<String, String>): Pair<String, String> {
        if (q["state"] != state) throw ApiError(0, "state", "Güvenlik kodu uyuşmadı, girişi baştan başlat.")
        if (q["error"] != null) throw ApiError(0, q["error"], "Giriş tamamlanmadı.")
        val code = q["code"] ?: throw ApiError(0, null, "Giriş tamamlanmadı, baştan dene.")
        val returned = q["client_id"]
        if (savedClientId != null && returned != null && returned != savedClientId) throw ApiError(0, "client_id", "Beklenmeyen bir cevap geldi, baştan dene.")
        val id = savedClientId ?: returned
        if (id == null || id == NEW_CLIENT) throw ApiError(0, "client_id", "Kayıt tamamlanmadı, baştan dene.")
        return code to id
    }

    companion object {
        fun random(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
        fun challenge(v: String): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(v.toByteArray(Charsets.US_ASCII)))
    }
}

fun parseQuery(target: String): Map<String, String> = runCatching {
    target.substringAfter('?', "").substringBefore('#').split('&').filter { '=' in it }
        .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
}.getOrDefault(emptyMap())

/** Yalnızca telefonun kendi içinden (127.0.0.1) gelen dönüşü bekler. */
class Loopback : AutoCloseable {
    private val loop = InetAddress.getByName("127.0.0.1")
    private val server = (try { ServerSocket(1455, 5, loop) } catch (e: IOException) { ServerSocket(0, 5, loop) }).apply { soTimeout = 10 * 60_000 }
    val port: Int get() = server.localPort

    fun await(expectedState: String): Map<String, String> {
        while (true) server.accept().use { s ->
            try {
                s.soTimeout = 5000
                val r = s.getInputStream().bufferedReader()
                val target = r.readLine()?.split(' ')?.getOrNull(1).orEmpty()
                while (!r.readLine().isNullOrEmpty()) { /* başlıkları geç */ }
                val q = if (target.substringBefore('?') == "/auth/callback") parseQuery(target) else emptyMap()
                val ok = q["state"] == expectedState
                val body = (if (ok) PAGE else "Bulunamadı").toByteArray()
                runCatching {
                    s.getOutputStream().apply {
                        write(("HTTP/1.1 ${if (ok) "200 OK" else "404 Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
                            "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray())
                        write(body); flush()
                    }
                }
                if (ok) return q
            } catch (e: IOException) { /* yarım kalan bağlantı; beklemeye devam */ }
        }
    }

    override fun close() = server.close()

    companion object {
        const val PAGE = "<!doctype html><meta name=viewport content='width=device-width'><body style='font-family:sans-serif;text-align:center;padding:20vh 24px;background:#0b2229;color:#fff'>" +
            "<h2>Giriş alındı</h2><p><a style='font-size:20px;color:#fff' href='braindump://tamam'>BrainDump'a dön</a></p>"
    }
}

private fun part(s: String) = Base64.getUrlDecoder().decode(s)

/** Kimlik belgesinin imzasını ve içeriğini denetler, e-postayı verir. */
fun verifyIdToken(jwt: String, jwks: JSONObject, clientId: String, nonce: String, nowSec: Long): String {
    val p = jwt.split('.')
    require(p.size == 3) { "Kimlik belgesi bozuk." }
    val head = JSONObject(String(part(p[0])))
    require(head.getString("alg") == "RS256") { "Kimlik imzası beklenen türde değil." }
    val key = jwks.getJSONArray("keys").objects().firstOrNull { it.optString("kid") == head.getString("kid") && it.optString("kty") == "RSA" }
    requireNotNull(key) { "Kimlik imzasının anahtarı bulunamadı." }
    val pub = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(1, part(key.getString("n"))), BigInteger(1, part(key.getString("e")))))
    val ok = Signature.getInstance("SHA256withRSA").run { initVerify(pub); update("${p[0]}.${p[1]}".toByteArray()); runCatching { verify(part(p[2])) }.getOrDefault(false) }
    require(ok) { "Kimlik imzası geçersiz." }
    val c = JSONObject(String(part(p[1])))
    val aud = c.get("aud").let { if (it is JSONArray) it.strings() else listOf(it.toString()) }
    require(c.getString("iss").trimEnd('/') == "https://auth.openai.com") { "Kimliği veren adres yanlış." }
    require(clientId in aud) { "Kimlik başka bir uygulama için verilmiş." }
    require(c.getString("nonce") == nonce) { "Kimlik bu girişe ait değil." }
    require(c.getLong("exp") > nowSec - 60) { "Kimliğin süresi dolmuş." }
    return c.optString("email")
}

/** Küçük gizli değerlerin durduğu yer. */
interface Vault {
    fun load(): JSONObject
    fun save(o: JSONObject)
}

/** Android'in güvenli deposundaki anahtarla şifreler; anahtar telefondan çıkmaz. */
class KeystoreVault(ctx: Context) : Vault {
    private val prefs = ctx.getSharedPreferences("kasa", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("braindump", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("braindump", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    override fun load(): JSONObject = try {
        val b = Base64.getDecoder().decode(prefs.getString("v", null) ?: return JSONObject())
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }
        JSONObject(String(c.doFinal(b, 12, b.size - 12)))
    } catch (e: Exception) { JSONObject() } // açılamıyorsa yeniden giriş istenir

    override fun save(o: JSONObject) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        prefs.edit().putString("v", Base64.getEncoder().encodeToString(c.iv + c.doFinal(o.toString().toByteArray()))).commit().also { if (!it) throw IOException("Anahtar kaydedilemedi.") }
    }
}

class Auth(private val vault: Vault, private val http: Http, private val now: () -> Long = System::currentTimeMillis) {
    private val lock = Any()
    // edit() her seferinde yeni nesne koyar; ekran kilidi beklemeden okuyabilir.
    @Volatile private var v = vault.load()
    @Volatile private var attempt: Attempt? = null
    private var exchanging: Attempt? = null
    private var loopback: Loopback? = null

    val signedIn: Boolean get() = v.has("refresh")
    val email: String get() = v.optString("email")
    val known: Boolean get() = v.has("client")
    val waiting: Boolean get() = attempt != null

    private fun edit(f: JSONObject.() -> Unit) { v = JSONObject(v.toString()).apply(f); vault.save(v) }
    private fun forget() = edit { listOf("access", "refresh", "exp", "email").forEach(::remove) }

    /** Girişi başlatır, tarayıcıda açılacak adresi verir. Sonuç done ile gelir (hata yoksa null). */
    fun begin(done: (String?) -> Unit): String {
        cancel()
        val l = Loopback(); val a: Attempt; val host: String
        synchronized(lock) {
            if (!v.has("host")) edit { put("host", "urn:uuid:${UUID.randomUUID()}") }
            host = v.getString("host")
            a = Attempt(l.port, v.optString("client").ifEmpty { null })
            loopback = l; attempt = a
        }
        Thread {
            val q = try { l.await(a.state) } catch (e: SocketTimeoutException) { if (attempt === a) { cancel(); done("Giriş 10 dakikada tamamlanmadı, yeniden dene.") }; return@Thread }
                catch (e: IOException) { return@Thread } // vazgeçildi ya da adres yapıştırıldı
            finish(a, q, done)
        }.start()
        return a.url(host)
    }

    fun cancel() = synchronized(lock) { loopback?.close(); loopback = null; attempt = null; exchanging = null }

    /** Tarayıcı uygulamaya dönemezse adres elle yapıştırılır. Adres bu girişe ait değilse false. */
    fun paste(url: String, done: (String?) -> Unit): Boolean {
        val a = attempt ?: return false
        val q = parseQuery(url.trim())
        if (q["state"] != a.state) return false
        Thread { finish(a, q, done) }.start()
        return true
    }

    fun finish(a: Attempt, q: Map<String, String>, done: (String?) -> Unit) {
        synchronized(lock) { if (attempt !== a) return; attempt = null; exchanging = a; loopback?.close(); loopback = null }
        done(try {
            val (code, client) = a.accept(q)
            val o = http.token(mapOf("grant_type" to "authorization_code", "client_id" to client, "code" to code, "code_verifier" to a.verifier, "redirect_uri" to a.redirect, "resource" to API))
            val mail = verifyIdToken(o.getString("id_token"), http.jwks(), client, a.nonce, now() / 1000)
            if (PLAN_SCOPE !in o.optString("scope", SCOPES).split(' ')) throw ApiError(0, "scope", "Giriş oldu ama ChatGPT planını kullanma izni verilmedi. Baştan deneyip izni aç.")
            synchronized(lock) {
                if (exchanging !== a) return // bu arada vazgeçildi ya da başka bir giriş başladı
                exchanging = null; edit { put("client", client); put("email", mail); tokens(o) }
            }
            null
        } catch (e: IOException) { "İnternete ulaşılamadı, girişi yeniden dene." }
        catch (e: ApiError) { if (e.status == 0) e.message else "ChatGPT girişi kabul etmedi (${e.status}). Yeniden dene." }
        catch (e: Exception) { (e as? IllegalArgumentException)?.message ?: "Giriş tamamlanamadı, yeniden dene." })
    }

    private fun JSONObject.tokens(o: JSONObject) {
        put("access", o.getString("access_token")); put("exp", now() + o.optLong("expires_in", 3600) * 1000)
        o.optString("refresh_token").ifEmpty { null }?.let { put("refresh", it) }
    }

    /** Geçerli anahtarı verir; süresi dolmak üzereyse yeniler. */
    fun access(): String = synchronized(lock) {
        if (!v.has("refresh")) throw AiProblem.NeedLogin()
        if (v.has("access") && v.optLong("exp") - now() > 120_000) return v.getString("access")
        try {
            val o = http.token(mapOf("grant_type" to "refresh_token", "client_id" to v.getString("client"), "refresh_token" to v.getString("refresh"), "resource" to API))
            edit { tokens(o) }
        } catch (e: ApiError) {
            if (e.status == 400 || e.status == 401) { forget(); throw AiProblem.NeedLogin() }
            throw e
        }
        v.getString("access")
    }

    /** Sunucu anahtarı reddederse bir sonraki istek yenilesin. */
    fun expire() = synchronized(lock) { edit { remove("access") } }

    fun logout() {
        val (r, c) = synchronized(lock) { (v.optString("refresh") to v.optString("client")).also { forget() } }
        if (r.isNotEmpty()) runCatching { http.revoke(mapOf("token" to r, "client_id" to c)) }
    }
}
