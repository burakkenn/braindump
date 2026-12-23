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
    fun models(access: String): List<String>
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
        open("$API/models", access).json().getJSONArray("models").objects().filter { it.optString("visibility") == "list" }.map { it.getString("slug") }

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

class ChatGpt(private val auth: Auth, private val http: Http, private val getModel: () -> String?, private val setModel: (String?) -> Unit) : Ai {
    private fun body(model: String, q: Question) = JSONObject().put("model", model).put("instructions", q.rules).put("store", false).put("stream", true)
        .put("input", JSONArray().put(JSONObject().put("role", "user").put("content", q.input.toString())))
        .put("text", JSONObject().put("format", JSONObject().put("type", "json_schema").put("name", q.name).put("strict", true).put("schema", q.schema)))

    private fun model(access: String) = getModel() ?: (http.models(access).firstOrNull() ?: throw AiProblem.Broken("model yok")).also(setModel)

    override fun ask(q: Question): String {
        var retried = false
        while (true) {
            try {
                val access = auth.access()
                return http.respond(access, body(model(access), q))
            } catch (e: ApiError) {
                val code = e.code.orEmpty()
                when {
                    e.status == 429 || "limit" in code || "quota" in code -> throw AiProblem.Quota()
                    e.status >= 500 -> throw AiProblem.Offline()
                    retried -> throw if (e.status == 401) AiProblem.NeedLogin() else AiProblem.Broken(e.message!!)
                    e.status == 401 -> auth.expire()
                    e.status in 400..499 -> setModel(null)
                    else -> throw AiProblem.Broken(e.message!!)
                }
                retried = true
            } catch (e: IOException) { throw AiProblem.Offline() }
        }
    }
}
