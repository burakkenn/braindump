package dev.braindump.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

const val AUTH_URL = "https://auth.openai.com/api/accounts/authorize"
const val TOKEN_URL = "https://auth.openai.com/api/accounts/oauth/token"
const val REVOKE_URL = "https://auth.openai.com/api/accounts/oauth/revoke"
const val JWKS_URL = "https://auth.openai.com/.well-known/jwks.json"
const val API = "https://api.openai.com/v1"

/** Mesajı yalnızca hata türünü taşır; istek ve anahtar içermez. */
class ApiError(val status: Int, val code: String?, message: String) : Exception(message)

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
fun form(params: Map<String, String>) = params.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }

interface Http {
    fun token(params: Map<String, String>): JSONObject
    fun revoke(params: Map<String, String>)
    fun jwks(): JSONObject
    fun models(access: String): List<Model>
    fun respond(access: String, body: JSONObject): String
}

object RealHttp : Http {
    private fun open(url: String, bearer: String? = null) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000; readTimeout = 120_000; instanceFollowRedirects = false
        bearer?.let { setRequestProperty("Authorization", "Bearer $it") }
    }

    private fun HttpURLConnection.post(type: String, body: String) = apply {
        requestMethod = "POST"; doOutput = true
        setRequestProperty("Content-Type", type)
        outputStream.use { it.write(body.toByteArray()) }
    }

    private fun HttpURLConnection.ok(): HttpURLConnection {
        if (responseCode in 200..299) return this
        val o = runCatching { JSONObject(errorStream?.bufferedReader()?.readText().orEmpty()) }.getOrNull()
        val e = o?.optJSONObject("error")
        val code = if (e != null) e.optString("code").ifEmpty { e.optString("type") } else o?.optString("error")
        throw ApiError(responseCode, code?.ifEmpty { null }, "Hata $responseCode ${code.orEmpty()}")
    }

    private fun HttpURLConnection.json() = JSONObject(ok().inputStream.bufferedReader().use { it.readText() })

    override fun token(params: Map<String, String>) = open(TOKEN_URL).post("application/x-www-form-urlencoded", form(params)).json()
    override fun revoke(params: Map<String, String>) { open(REVOKE_URL).post("application/x-www-form-urlencoded", form(params)).ok() }
    override fun jwks() = open(JWKS_URL).json()
    override fun models(access: String) =
        open("$API/models", access).json().getJSONArray("models").objects().filter { it.optString("visibility") == "list" }.map { m ->
            val l = m.optJSONArray("supported_reasoning_levels") ?: JSONArray()
            Model(m.getString("slug"), (0 until l.length()).mapNotNull { i -> (l.optJSONObject(i)?.optString("effort") ?: l.optString(i)).ifEmpty { null } })
        }

    override fun respond(access: String, body: JSONObject): String {
        val c = open("$API/responses", access)
        c.setRequestProperty("Accept", "text/event-stream")
        return c.post("application/json", body.toString()).ok().inputStream.use(::readStream)
    }
}

/** Akışı okur; yalnızca response.completed gelirse başarılı sayar. */
fun readStream(input: InputStream): String {
    val out = StringBuilder()
    val data = StringBuilder()
    val r: BufferedReader = input.bufferedReader()
    while (true) {
        val line = r.readLine()
        if (line != null && line.startsWith("data:")) { data.append(line.substring(5).trim()); continue }
        if (!line.isNullOrEmpty()) continue
        if (data.isNotEmpty() && data.toString() != "[DONE]") {
            val e = JSONObject(data.toString())
            when (e.optString("type")) {
                "response.output_text.delta" -> out.append(e.getString("delta"))
                "response.completed" -> return out.toString()
                "response.failed", "response.incomplete", "error" -> {
                    val err = e.optJSONObject("response")?.optJSONObject("error") ?: e.optJSONObject("error") ?: e
                    throw ApiError(200, err.optString("code"), "Yanıt tamamlanmadı ${err.optString("code")}")
                }
            }
        }
        data.clear()
        if (line == null) throw IOException("Bağlantı yarıda kesildi.")
    }
}

/** Yapay zekânın neden cevap veremediği; ekran ve sıra buna göre davranır. */
sealed class AiProblem(m: String) : Exception(m) {
    class Offline : AiProblem("offline")
    class Quota : AiProblem("quota")
    class NeedLogin : AiProblem("login")
    class Broken(m: String) : AiProblem(m)
}

/** Yapay zekâ seçeneklerinin ortak yüzü. Claude ve diğerleri sonra buraya eklenir. */
interface Ai { fun ask(q: Question): String }

class ChatGpt(private val auth: Auth, private val http: Http, private val models: Models) : Ai {
    private fun body(model: String, effort: String?, q: Question) = JSONObject().put("model", model).put("instructions", q.rules).put("store", false).put("stream", true)
        .put("input", JSONArray().put(JSONObject().put("role", "user").put("content", q.input.toString())))
        .put("text", JSONObject().put("format", JSONObject().put("type", "json_schema").put("name", q.name).put("strict", true).put("schema", q.schema)))
        .apply { if (effort != null) put("reasoning", JSONObject().put("effort", effort)) }

    override fun ask(q: Question): String {
        var renewed = false; var plain = false
        var tried: Pair<Model, String?>? = null
        while (true) {
            try {
                val access = auth.access()
                if (plain || models.list().isEmpty()) models.save(http.models(access))
                val m = models.current() ?: throw AiProblem.Broken("model yok")
                val e = if (plain || models.rejected(m)) null else models.effort(m)
                if (!plain) tried = m to e
                val r = http.respond(access, body(m.id, e, q))
                // Aynı model yalnızca seviye gönderilmeyince çalıştıysa sorun seviyededir.
                if (plain) tried?.let { (was, level) -> if (was.id == m.id && level != null) models.reject(m, level) }
                return r
            } catch (e: ApiError) {
                val code = e.code.orEmpty()
                when {
                    e.status == 429 || "limit" in code || "quota" in code -> throw AiProblem.Quota()
                    e.status >= 500 -> throw AiProblem.Offline()
                    e.status == 401 -> { if (renewed) throw AiProblem.NeedLogin(); renewed = true; auth.expire() }
                    e.status in 400..499 && !plain -> plain = true
                    else -> throw AiProblem.Broken(e.message!!)
                }
            } catch (e: IOException) { throw AiProblem.Offline() }
        }
    }
}
