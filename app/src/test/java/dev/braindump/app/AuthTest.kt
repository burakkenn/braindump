package dev.braindump.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class AuthTest {
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private val jwks = (keys.public as RSAPublicKey).let {
        JSONObject().put("keys", JSONArray().put(JSONObject().put("kid", "k1").put("kty", "RSA").put("n", b64(it.modulus.toByteArray().dropWhile { b -> b == 0.toByte() }.toByteArray())).put("e", b64(it.publicExponent.toByteArray()))))
    }
    private fun jwt(nonce: String, kid: String = "k1", alg: String = "RS256", aud: String = "cl"): String {
        val h = b64("""{"alg":"$alg","kid":"$kid"}""".toByteArray()) + "." + b64("""{"iss":"https://auth.openai.com","aud":["$aud"],"nonce":"$nonce","exp":2000000,"email":"a@example.com"}""".toByteArray())
        return h + "." + b64(Signature.getInstance("SHA256withRSA").run { initSign(keys.private); update(h.toByteArray()); sign() })
    }

    private class Mem(var o: JSONObject = JSONObject()) : Vault { override fun load() = o; override fun save(o: JSONObject) { this.o = o } }
    private inner class Fake : Http {
        val calls = mutableListOf<Map<String, String>>(); var token: (Map<String, String>) -> JSONObject = { JSONObject() }
        var respond: (String, JSONObject) -> String = { _, _ -> "ok" }; var models = listOf(Model("m1")); var modelCalls = 0; val revoked = mutableListOf<String>()
        override fun token(params: Map<String, String>): JSONObject { calls += params; return token.invoke(params) }
        override fun revoke(params: Map<String, String>) { revoked += params.getValue("token") }
        override fun jwks() = jwks
        override fun models(access: String) = models.also { modelCalls++ }
        override fun respond(access: String, body: JSONObject) = respond.invoke(access, body)
    }
    private val http = Fake()
    private var now = 1_000_000L
    private fun signedIn() = Mem(JSONObject().put("client", "cl").put("access", "a1").put("refresh", "r1").put("exp", now + 3_600_000))

    @Test fun pkceMatchesRfcExample() = assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Attempt.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))

    @Test fun loopbackIgnoresWrongStateThenAccepts() = Loopback().use { l ->
        val got = CompletableFuture.supplyAsync { l.await("dogru") }
        fun hit(p: String) = (URL("http://127.0.0.1:${l.port}$p").openConnection() as HttpURLConnection).responseCode
        assertEquals(404, hit("/favicon.ico")); assertEquals(404, hit("/auth/callback?code=x&state=yanlis")); assertEquals(404, hit("/auth/callback?state=%zz"))
        assertEquals(200, hit("/auth/callback?code=a%2Bb&state=dogru&client_id=c")); assertEquals("a+b", got.get(5, TimeUnit.SECONDS)["code"])
    }

    @Test fun signatureChecks() {
        assertEquals("a@example.com", verifyIdToken(jwt("n"), jwks, "cl", "n", 1000))
        val good = jwt("n"); val p = good.split('.')
        val forged = p[0] + "." + b64(String(Base64.getUrlDecoder().decode(p[1])).replace("a@", "b@").toByteArray()) + "." + p[2]
        for (bad in listOf(forged, jwt("n", kid = "yok"), jwt("n", alg = "none"), jwt("z"), jwt("n", aud = "baska"), "a.b", p[0] + "." + p[1] + "."))
            assertTrue(bad, runCatching { verifyIdToken(bad, jwks, "cl", "n", 1000) }.isFailure)
        assertTrue(runCatching { verifyIdToken(good, jwks, "cl", "n", 9_000_000) }.isFailure)
    }

    @Test fun fullLoginThroughLoopback() {
        val mem = Mem(); val auth = Auth(mem, http) { now }; val end = CompletableFuture<String>()
        val q = parseQuery(auth.begin { end.complete(it ?: "") }); assertTrue(auth.waiting)
        http.token = { JSONObject().put("access_token", "a").put("refresh_token", "r").put("expires_in", 3600).put("id_token", jwt(q.getValue("nonce"))).put("scope", SCOPES) }
        assertEquals(200, (URL("${q["redirect_uri"]}?code=c&client_id=cl&state=${q["state"]}").openConnection() as HttpURLConnection).responseCode)
        assertEquals("", end.get(5, TimeUnit.SECONDS)); assertTrue(auth.signedIn); assertEquals("a@example.com", auth.email); assertEquals("a", auth.access())
        assertEquals(q["code_challenge"], Attempt.challenge(http.calls.single().getValue("code_verifier"))); assertTrue(Auth(mem, http).signedIn)
    }

    @Test fun missingPlanPermissionIsRejected() {
        val auth = Auth(Mem(), http) { now }; val end = CompletableFuture<String?>(); val q = parseQuery(auth.begin { end.complete(it) })
        http.token = { JSONObject().put("access_token", "a").put("refresh_token", "r").put("id_token", jwt(q.getValue("nonce"))).put("scope", "openid") }
        assertFalse(auth.paste("http://127.0.0.1/x?state=baska&code=1") {}); assertTrue(auth.paste("${q["redirect_uri"]}?code=c&client_id=cl&state=${q["state"]}") { end.complete(it) })
        assertTrue(end.get(5, TimeUnit.SECONDS)!!.contains("izni")); assertFalse(auth.signedIn)
    }

    @Test fun canceledLoginCannotFinishLater() {
        val auth = Auth(Mem(), http) { now }; val q = parseQuery(auth.begin {}); val inside = CompletableFuture<Unit>(); val release = CompletableFuture<Unit>(); val left = CompletableFuture<Unit>()
        http.token = { inside.complete(Unit); release.get(5, TimeUnit.SECONDS); left.complete(Unit); JSONObject().put("access_token", "a").put("refresh_token", "r").put("id_token", jwt(q.getValue("nonce"))).put("scope", SCOPES) }
        assertTrue(auth.paste("${q["redirect_uri"]}?code=c&client_id=cl&state=${q["state"]}") {}); inside.get(5, TimeUnit.SECONDS); auth.cancel(); release.complete(Unit); left.get(5, TimeUnit.SECONDS)
        Thread.sleep(400); assertFalse(auth.signedIn)
    }

    @Test fun refreshRotatesToken() {
        val mem = signedIn(); val auth = Auth(mem, http) { now }; assertEquals("a1", auth.access()); assertTrue(http.calls.isEmpty())
        now += 3_590_000; http.token = { JSONObject().put("access_token", "a2").put("refresh_token", "r2").put("expires_in", 3600) }
        assertEquals("a2", auth.access()); assertEquals("a2", auth.access()); assertEquals("r1", http.calls.single()["refresh_token"]); assertEquals("r2", mem.o.getString("refresh"))
    }

    @Test fun invalidGrantNeedsLoginButServerErrorDoesNot() {
        val auth = Auth(signedIn(), http) { now }; auth.expire()
        http.token = { throw IOException() }; assertThrows(IOException::class.java) { auth.access() }; assertTrue(auth.signedIn)
        http.token = { throw ApiError(503, null, "") }; assertThrows(ApiError::class.java) { auth.access() }; assertTrue(auth.signedIn)
        http.token = { throw ApiError(400, "invalid_grant", "") }; assertThrows(AiProblem.NeedLogin::class.java) { auth.access() }; assertFalse(auth.signedIn)
    }

    @Test fun logoutRevokes() { val a = Auth(signedIn(), http) { now }; a.logout(); assertFalse(a.signedIn); assertEquals(listOf("r1"), http.revoked) }

    private val q = Question("n", "kural", JSONObject(), JSONObject())
    private val mem = mutableMapOf<String, String?>()
    private val models = Models(mem::get) { k, v -> mem[k] = v }
    private fun gpt() = ChatGpt(Auth(signedIn(), http) { now }, http, models)

    @Test fun requestIsNotStored() { var b = JSONObject(); http.respond = { _, x -> b = x; "ok" }; gpt().ask(q); assertFalse(b.getBoolean("store")); assertEquals("m1", b.getString("model")) }

    @Test fun mapsErrors() {
        fun fails(e: Exception) = assertThrows(AiProblem::class.java) { http.respond = { _, _ -> throw e }; gpt().ask(q) }
        http.token = { JSONObject().put("access_token", "a2") }
        assertTrue(fails(IOException()) is AiProblem.Offline); assertTrue(fails(ApiError(502, null, "")) is AiProblem.Offline); assertTrue(fails(ApiError(429, null, "")) is AiProblem.Quota)
        assertTrue(fails(ApiError(200, "usage_limit_reached", "")) is AiProblem.Quota); assertTrue(fails(ApiError(401, null, "")) is AiProblem.NeedLogin); assertTrue(fails(ApiError(400, "x", "")) is AiProblem.Broken)
    }

    @Test fun retriesWithFreshTokenAndModel() {
        http.token = { JSONObject().put("access_token", "a2") }; http.respond = { a, _ -> if (a == "a1") throw ApiError(401, null, "") else "ok" }; assertEquals("ok", gpt().ask(q))
        models.save(listOf(Model("eski"))); http.models = listOf(Model("yeni")); http.respond = { _, b -> if (b.getString("model") == "eski") throw ApiError(404, "model_not_found", "") else "ok" }; assertEquals("ok", gpt().ask(q)); assertEquals("yeni", models.current()!!.id); assertFalse(models.rejected(Model("yeni")))
    }

    private val all = listOf(Model("gpt-6.3-astra", listOf("low", "medium")), Model("gpt-6.2-astra"), Model("gpt-6.1-sol"), Model("gpt-6.10-sol", listOf("low", "medium", "high", "max")), Model("gpt-6-luna"))
    @Test fun choosesNewestSolAndKeepsPick() {
        models.save(all); assertEquals(all, models.list())
        assertEquals("gpt-6.10-sol", models.current()!!.id); assertEquals("Sol 6.10", models.current()!!.name); assertEquals("medium", models.effort(models.current()!!))
        assertEquals(listOf("gpt-6.3-astra", "gpt-6.10-sol", "gpt-6-luna"), models.shown().map { it.id })
        models.pick("gpt-6.1-sol"); models.pickEffort("high"); assertEquals("gpt-6.1-sol", models.current()!!.id); assertTrue(models.shown().any { it.id == "gpt-6.1-sol" })
        assertEquals("medium", models.effort(all[0])); assertThrows(IllegalArgumentException::class.java) { models.pick("yok") }
        models.save(all.drop(3)); assertEquals("gpt-6.10-sol", models.current()!!.id)
    }

    @Test fun sendsChoice() {
        http.models = all; var b = JSONObject(); http.respond = { _, x -> b = x; "ok" }; gpt().ask(q)
        assertEquals("gpt-6.10-sol", b.getString("model")); assertEquals("medium", b.getJSONObject("reasoning").getString("effort"))
        models.pick("gpt-6.3-astra"); models.pickEffort("low"); gpt().ask(q); assertEquals("gpt-6.3-astra", b.getString("model")); assertEquals("low", b.getJSONObject("reasoning").getString("effort"))
    }

    @Test fun refusedEffortIsRemembered() {
        http.models = all; var n = 0; http.respond = { _, x -> n++; if (x.has("reasoning")) throw ApiError(400, "unsupported_value", "") else "ok" }
        assertEquals("ok", gpt().ask(q)); assertEquals(2, n); assertTrue(models.state(JSONObject()).getBoolean("effortOff"))
        gpt().ask(q); assertEquals(3, n); models.pickEffort("high"); assertFalse(models.state(JSONObject()).getBoolean("effortOff"))
    }

    @Test fun streamNeedsCompletion() {
        fun ev(t: String, f: JSONObject.() -> Unit = {}) = "event: $t\ndata: ${JSONObject().put("type", t).apply(f)}\n\n"
        val s = ev("response.output_text.delta") { put("delta", "ç\"a") } + ev("response.output_text.delta") { put("delta", "b") }
        assertEquals("ç\"ab", readStream((s + ev("response.completed")).byteInputStream())); assertThrows(IOException::class.java) { readStream(s.byteInputStream()) }
        assertEquals("limit", assertThrows(ApiError::class.java) { readStream(ev("response.failed") { put("response", JSONObject().put("error", JSONObject().put("code", "limit"))) }.byteInputStream()) }.code)
    }
}
