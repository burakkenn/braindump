package dev.braindump.app

import org.json.JSONArray
import org.json.JSONObject

/** Hesapta açık olan bir model. efforts boşsa liste düşünme seviyesi bildirmemiştir. */
data class Model(val id: String, val efforts: List<String> = emptyList()) {
    private val parts = Regex("gpt-(\\d+(?:\\.\\d+)*)-([a-z]+)").matchEntire(id)?.groupValues
    val family: String? = parts?.get(2)
    val version: List<Int> = parts?.get(1)?.split('.')?.map { it.toIntOrNull() ?: 0 } ?: emptyList()
    val name = if (family != null) family.replaceFirstChar { it.uppercaseChar() } + " " + parts!![1] else id
    val levels = LEVELS.filter { efforts.isEmpty() || it in efforts }
}

val LEVELS = listOf("low", "medium", "high")
private fun newer(a: List<Int>, b: List<Int>) = (0 until maxOf(a.size, b.size)).map { (a.getOrNull(it) ?: 0) - (b.getOrNull(it) ?: 0) }.firstOrNull { it != 0 } ?: 0

/** Model ve düşünme seviyesi seçimi. Seçim yoksa en yeni Sol, orta seviye. */
class Models(private val get: (String) -> String?, private val set: (String, String?) -> Unit) {
    fun list(): List<Model> = runCatching {
        JSONArray(get("models") ?: "[]").objects().map { m -> m.getJSONArray("e").let { e -> Model(m.getString("id"), (0 until e.length()).map(e::getString)) } }
    }.getOrDefault(emptyList())
    fun save(l: List<Model>) = set("models", JSONArray(l.map { JSONObject().put("id", it.id).put("e", JSONArray(it.efforts)) }).toString())

    private fun newest(l: List<Model>) = l.filter { m -> m.family != null && l.none { it.family == m.family && newer(it.version, m.version) > 0 } }

    /** Ekranda gösterilenler: her aileden en yenisi, bir de hâlâ açıksa seçilmiş olan. */
    fun shown(): List<Model> { val l = list(); val n = newest(l).ifEmpty { l }; return l.filter { it in n || it.id == get("pick") } }
    fun current(): Model? { val l = list(); return l.find { it.id == get("pick") } ?: newest(l).find { it.family == "sol" } ?: l.firstOrNull() }
    fun effort(m: Model): String? { val e = get("effort") ?: "medium"; return if (e in m.levels) e else m.levels.lastOrNull { LEVELS.indexOf(it) < LEVELS.indexOf(e) } ?: m.levels.firstOrNull() }

    fun pick(id: String) { require(list().any { it.id == id }); set("pick", id); set("effortOff", null) }
    fun pickEffort(e: String) { require(e in LEVELS); set("effort", e); set("effortOff", null) }

    /** Hesabın kabul etmediği seviye bir daha gönderilmez; ekran bunu söyler. */
    fun reject(m: Model, e: String) = set("effortOff", "${m.id}/$e")
    fun rejected(m: Model) = effort(m)?.let { get("effortOff") == "${m.id}/$it" } ?: false

    fun state(o: JSONObject): JSONObject { val c = current(); return o.put("models", JSONArray(shown().map { JSONObject().put("id", it.id).put("name", it.name).put("family", it.family ?: "").put("levels", JSONArray(it.levels)) }))
        .put("model", c?.id ?: "").put("effort", c?.let(::effort) ?: "").put("effortOff", c != null && rejected(c)) }
}
