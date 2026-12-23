package dev.braindump.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class Thought(val id: Long, val text: String, val at: Long, val state: String, val topics: List<String>)
data class NewJob(val text: String, val due: String?)
data class NewLink(val id: Long, val reason: String)
data class NewSuggestion(val text: String, val reason: String, val job: String, val sources: List<Long>)
data class Answer(val reply: String, val topics: List<String>, val jobs: List<NewJob>, val links: List<NewLink>, val suggestions: List<NewSuggestion>)

private val TR = Locale.forLanguageTag("tr")

/** İki metin aynı şeyi mi söylüyor diye bakarken noktalama ve büyük harf fark etmesin. */
fun plain(s: String) = s.lowercase(TR).filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(Regex(" +"), " ")

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
fun JSONArray.longs(): List<Long> = (0 until length()).map { getLong(it) }

/** Tek düşüncenin üst sınırı. Android çok büyük tek bir kaydı geri okuyamıyor. */
const val MAX_TEXT = 20_000

/** "Hakkımda" yazısının üst sınırı; her istekle gittiği için kısa tutulur. */
const val MAX_ABOUT = 10_000

/** Silinen kayıtlar "Geri al" için kısa süre saklanır, sonra tamamen kaldırılır. */
class Db(ctx: Context, name: String? = "braindump.db") : SQLiteOpenHelper(ctx, name, null, 1) {

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE thoughts(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, at INTEGER NOT NULL, state TEXT NOT NULL, reply TEXT, topics TEXT NOT NULL DEFAULT '[]', deleted INTEGER)")
        d.execSQL("CREATE TABLE jobs(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, due TEXT, done INTEGER, thought INTEGER, at INTEGER NOT NULL, deleted INTEGER)")
        d.execSQL("CREATE TABLE links(a INTEGER NOT NULL, b INTEGER NOT NULL, reason TEXT NOT NULL, PRIMARY KEY(a, b))")
        d.execSQL("CREATE TABLE suggestions(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, reason TEXT NOT NULL, job TEXT NOT NULL, sources TEXT NOT NULL, state TEXT NOT NULL, seen INTEGER NOT NULL DEFAULT 0, job_id INTEGER, at INTEGER NOT NULL)")
        d.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)")
    }

    override fun onUpgrade(d: SQLiteDatabase, from: Int, to: Int) = throw IllegalStateException("Bilinmeyen sürüm $from → $to")

    private fun <T> rows(sql: String, vararg args: Any?, f: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c -> buildList { while (c.moveToNext()) add(f(c)) } }

    private fun <T> tx(f: SQLiteDatabase.() -> T): T {
        val d = writableDatabase
        d.beginTransaction()
        try { return d.f().also { d.setTransactionSuccessful() } } finally { d.endTransaction() }
    }

    private fun Cursor.str(i: Int): String? = if (isNull(i)) null else getString(i)
    private fun Cursor.num(i: Int): Long? = if (isNull(i)) null else getLong(i)
    private fun values(vararg p: Pair<String, Any?>) = ContentValues().apply {
        for ((k, v) in p) when (v) { null -> putNull(k); is Long -> put(k, v); is Int -> put(k, v); else -> put(k, v.toString()) }
    }
    private fun uid() = UUID.randomUUID().toString()

    fun meta(k: String): String? = rows("SELECT v FROM meta WHERE k=?", k) { it.str(0) }.firstOrNull()
    fun meta(k: String, v: String?) { writableDatabase.insertWithOnConflict("meta", null, values("k" to k, "v" to v), SQLiteDatabase.CONFLICT_REPLACE) }

    /** Kişinin kendini anlattığı yazı. Her düşünce bunu bilerek okunur. */
    var about: String
        get() = meta("about") ?: ""
        set(v) { require(v.length <= MAX_ABOUT); meta("about", v.trim().ifEmpty { null }) }

    // Düşünceler
    fun addThought(text: String, now: Long = System.currentTimeMillis()): Long {
        require(text.length <= MAX_TEXT)
        return writableDatabase.insertOrThrow("thoughts", null, values("uid" to uid(), "text" to text, "at" to now, "state" to "pending"))
    }

    private fun thought(c: Cursor) = Thought(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), JSONArray(c.getString(4)).strings())
    fun thoughts(): List<Thought> = rows("SELECT id,text,at,state,topics FROM thoughts WHERE deleted IS NULL ORDER BY at DESC, id DESC", f = ::thought)
    fun pending(): List<Thought> = rows("SELECT id,text,at,state,topics FROM thoughts WHERE deleted IS NULL AND state='pending' ORDER BY id", f = ::thought)

    fun setState(id: Long, state: String) { writableDatabase.update("thoughts", values("state" to state), "id=? AND state<>'done'", arrayOf("$id")) }

    fun deleteThought(id: Long, deleted: Boolean, now: Long = System.currentTimeMillis()) {
        writableDatabase.update("thoughts", values("deleted" to if (deleted) now else null), "id=?", arrayOf("$id"))
    }

    fun purge(now: Long = System.currentTimeMillis()) = tx {
        val old = arrayOf("${now - 10 * 60_000}")
        execSQL("DELETE FROM links WHERE a IN (SELECT id FROM thoughts WHERE deleted<?) OR b IN (SELECT id FROM thoughts WHERE deleted<?)", old + old)
        delete("thoughts", "deleted<?", old)
        delete("jobs", "deleted<?", old)
        execSQL("UPDATE jobs SET thought=NULL WHERE thought NOT IN (SELECT id FROM thoughts)")
    }

    /** Cevabı bir kez işler. Düşünce bu arada silindiyse ya da zaten okunduysa hiçbir şey yapmaz. */
    fun apply(id: Long, a: Answer, now: Long = System.currentTimeMillis()): Boolean = tx {
        val n = update("thoughts", values("state" to "done", "reply" to a.reply, "topics" to JSONArray(a.topics)), "id=? AND state<>'done' AND deleted IS NULL", arrayOf("$id"))
        if (n == 0) return@tx false
        val alive = thoughts().map { it.id }.toSet()
        for (l in a.links) if (l.id != id && l.id in alive)
            insertWithOnConflict("links", null, values("a" to id, "b" to l.id, "reason" to l.reason), SQLiteDatabase.CONFLICT_IGNORE)
        val open = rows("SELECT text,due FROM jobs WHERE done IS NULL AND deleted IS NULL") { plain(it.getString(0)) to it.str(1) }.toMutableList()
        // Aynı iş iki kez yazılmaz; tarihleri farklıysa iki ayrı iştir.
        for (j in a.jobs) if (open.none { (t, due) -> t == plain(j.text) && (due == null || j.due == null || due == j.due) } && open.add(plain(j.text) to j.due))
            insertOrThrow("jobs", null, values("uid" to uid(), "text" to j.text, "due" to j.due, "thought" to id, "at" to now))
        addSuggestions(a.suggestions, now)
        true
    }

    // Öneriler
    fun addSuggestions(list: List<NewSuggestion>, now: Long = System.currentTimeMillis()): Int = tx {
        val known = rows("SELECT text FROM suggestions") { plain(it.getString(0)) }.toMutableSet()
        val alive = thoughts().map { it.id }.toSet()
        list.count { s ->
            val src = s.sources.filter { it in alive }
            (src.isNotEmpty() && known.add(plain(s.text))).also {
                if (it) insertOrThrow("suggestions", null, values("uid" to uid(), "text" to s.text, "reason" to s.reason, "job" to s.job, "sources" to JSONArray(src), "state" to "open", "at" to now))
            }
        }
    }

    fun suggestions(state: String, limit: Int = 50): List<String> =
        rows("SELECT text FROM suggestions WHERE state=? ORDER BY id DESC LIMIT $limit", state) { it.getString(0) }

    fun seen() = writableDatabase.execSQL("UPDATE suggestions SET seen=1 WHERE seen=0")

    /** Kabul edilen öneri işe dönüşür; geri alınınca o iş de kalkar. */
    fun suggestion(id: Long, state: String, now: Long = System.currentTimeMillis()) = tx {
        val (old, job, jobId) = rows("SELECT state,job,job_id FROM suggestions WHERE id=?", id) { Triple(it.getString(0), it.getString(1), it.num(2)) }.firstOrNull() ?: return@tx
        if (old == state) return@tx
        if (old == "accepted" && jobId != null) delete("jobs", "id=?", arrayOf("$jobId"))
        val new = if (state == "accepted") insertOrThrow("jobs", null, values("uid" to uid(), "text" to job, "at" to now)) else null
        update("suggestions", values("state" to state, "job_id" to new), "id=?", arrayOf("$id"))
    }

    /** Widget'taki sayılar: açık iş, öneri, düşünce. */
    fun counts(): List<Int> = listOf("jobs WHERE done IS NULL AND deleted IS NULL", "suggestions WHERE state='open'", "thoughts WHERE deleted IS NULL").map { q -> rows("SELECT COUNT(*) FROM $q") { it.getInt(0) }.first() }

    // İşler
    fun openJobs(): List<String> = rows("SELECT text FROM jobs WHERE done IS NULL AND deleted IS NULL ORDER BY id") { it.getString(0) }
    fun jobsDue(day: String): List<String> = rows("SELECT text FROM jobs WHERE done IS NULL AND deleted IS NULL AND due=? ORDER BY id", day) { it.getString(0) }
    fun openDated(): Int = rows("SELECT id FROM jobs WHERE done IS NULL AND deleted IS NULL AND due IS NOT NULL") { 1 }.size
    fun setJob(id: Long, text: String, due: String?) { writableDatabase.update("jobs", values("text" to text, "due" to due), "id=?", arrayOf("$id")) }
    fun jobDone(id: Long, done: Boolean, now: Long = System.currentTimeMillis()) { writableDatabase.update("jobs", values("done" to if (done) now else null), "id=?", arrayOf("$id")) }
    fun deleteJob(id: Long, deleted: Boolean, now: Long = System.currentTimeMillis()) { writableDatabase.update("jobs", values("deleted" to if (deleted) now else null), "id=?", arrayOf("$id")) }

    /** Ekranın ihtiyacı olan her şey. Dünden önce biten işler artık görünmez. */
    fun state(todayStart: Long): JSONObject = JSONObject()
        .put("thoughts", JSONArray(rows("SELECT id,text,at,state,reply FROM thoughts WHERE deleted IS NULL ORDER BY at DESC, id DESC") {
            JSONObject().put("id", it.getLong(0)).put("text", it.getString(1)).put("at", it.getLong(2)).put("state", it.getString(3)).put("reply", it.str(4) ?: JSONObject.NULL)
        }))
        .put("jobs", JSONArray(rows("SELECT id,text,due,done,thought FROM jobs WHERE deleted IS NULL AND (done IS NULL OR done>=?) ORDER BY due IS NULL, due, id DESC", todayStart) {
            JSONObject().put("id", it.getLong(0)).put("text", it.getString(1)).put("due", it.str(2) ?: JSONObject.NULL).put("done", !it.isNull(3)).put("thought", it.num(4) ?: JSONObject.NULL)
        }))
        .put("links", JSONArray(rows("SELECT a,b,reason FROM links WHERE a IN (SELECT id FROM thoughts WHERE deleted IS NULL) AND b IN (SELECT id FROM thoughts WHERE deleted IS NULL)") {
            JSONObject().put("a", it.getLong(0)).put("b", it.getLong(1)).put("reason", it.getString(2))
        }))
        .put("suggestions", JSONArray(rows("SELECT id,text,reason,seen,sources FROM suggestions WHERE state='open' ORDER BY id DESC") {
            JSONObject().put("id", it.getLong(0)).put("text", it.getString(1)).put("reason", it.getString(2)).put("seen", it.getInt(3) == 1).put("sources", JSONArray(it.getString(4)))
        }))

    // Yedek: numaralar telefona özel olduğu için kayıtlar uid ile yazılır.
    fun export(): JSONObject = tx {
        val uids = rows("SELECT id,uid FROM thoughts WHERE deleted IS NULL") { it.getLong(0) to it.getString(1) }.toMap()
        fun list(l: List<JSONObject?>) = JSONArray(l.filterNotNull())
        JSONObject().put("app", "braindump").put("version", 1).put("about", about)
            .put("thoughts", list(rows("SELECT uid,text,at,state,reply,topics FROM thoughts WHERE deleted IS NULL ORDER BY id") {
                JSONObject().put("uid", it.getString(0)).put("text", it.getString(1)).put("at", it.getLong(2)).put("state", it.getString(3)).put("reply", it.str(4)).put("topics", JSONArray(it.getString(5)))
            }))
            .put("jobs", list(rows("SELECT uid,text,due,done,thought,at FROM jobs WHERE deleted IS NULL ORDER BY id") {
                JSONObject().put("uid", it.getString(0)).put("text", it.getString(1)).put("due", it.str(2)).put("done", it.num(3)).put("thought", uids[it.num(4)]).put("at", it.getLong(5))
            }))
            .put("links", list(rows("SELECT a,b,reason FROM links") {
                val a = uids[it.getLong(0)]; val b = uids[it.getLong(1)]
                if (a == null || b == null) null else JSONObject().put("a", a).put("b", b).put("reason", it.getString(2))
            }))
            .put("suggestions", list(rows("SELECT uid,text,reason,job,sources,state,at,(SELECT uid FROM jobs WHERE id=job_id) FROM suggestions ORDER BY id") {
                JSONObject().put("uid", it.getString(0)).put("text", it.getString(1)).put("reason", it.getString(2)).put("job", it.getString(3))
                    .put("sources", JSONArray(JSONArray(it.getString(4)).longs().mapNotNull(uids::get))).put("state", it.getString(5)).put("at", it.getLong(6)).put("jobUid", it.str(7))
            }))
    }

    /** Yedektekileri ekler, telefondakileri silmez ya da değiştirmez. Hatalı dosyada hiçbir şey yazılmaz. */
    fun import(o: JSONObject): Int = tx {
        require(o.optString("app") == "braindump" && o.optInt("version") == 1) { "Bu dosya bir BrainDump yedeği değil." }
        fun JSONObject.text(k: String): String? = if (isNull(k)) null else getString(k).also { require(it.length <= MAX_TEXT) { "Yedek dosyası bozuk." } }
        fun JSONObject.long(k: String): Long? = if (isNull(k)) null else getLong(k)
        fun ids(table: String) = rows("SELECT uid,id FROM $table") { it.getString(0) to it.getLong(1) }.toMap().toMutableMap()
        val t = ids("thoughts"); val j = ids("jobs"); val s = ids("suggestions")
        var added = 0
        val old = o.optString("about")
        if (old.isNotBlank() && about.isEmpty()) { about = old; added++ } // telefondaki yazı varsa ona dokunulmaz
        for (x in o.getJSONArray("thoughts").objects()) {
            val u = x.getString("uid"); val st = x.getString("state")
            require(st in setOf("pending", "done", "failed")) { "Yedek dosyası bozuk." }
            val old = t[u]
            if (old == null) { t[u] = insertOrThrow("thoughts", null, values("uid" to u, "text" to x.text("text")!!, "at" to x.getLong("at"), "state" to st, "reply" to x.text("reply"), "topics" to x.getJSONArray("topics"))); added++ }
            else added += update("thoughts", values("deleted" to null), "id=? AND deleted IS NOT NULL", arrayOf("$old"))
        }
        for (x in o.getJSONArray("jobs").objects()) {
            val u = x.getString("uid"); val old = j[u]
            if (old == null) j[u] = insertOrThrow("jobs", null, values("uid" to u, "text" to x.getString("text"), "due" to x.text("due")?.let(::validDay), "done" to x.long("done"), "thought" to x.text("thought")?.let(t::get), "at" to x.getLong("at"))).also { added++ }
            else update("jobs", values("deleted" to null), "id=? AND deleted IS NOT NULL", arrayOf("$old"))
        }
        for (x in o.getJSONArray("links").objects()) {
            val a = t[x.getString("a")]; val b = t[x.getString("b")]
            if (a != null && b != null) insertWithOnConflict("links", null, values("a" to a, "b" to b, "reason" to x.getString("reason")), SQLiteDatabase.CONFLICT_IGNORE)
        }
        for (x in o.getJSONArray("suggestions").objects()) {
            val u = x.getString("uid"); val st = x.getString("state"); require(st in setOf("open", "accepted", "rejected")) { "Yedek dosyası bozuk." }
            val old = s[u]
            if (old != null) { // buradaki hâlâ açıksa ve yedekte karara bağlanmışsa o karar geçerli
                if (st != "open") update("suggestions", values("state" to st, "job_id" to x.text("jobUid")?.let(j::get)), "id=? AND state='open'", arrayOf("$old"))
                continue
            }
            added++
            insertOrThrow("suggestions", null, values("uid" to u, "text" to x.getString("text"), "reason" to x.getString("reason"), "job" to x.getString("job"),
                "sources" to JSONArray(x.getJSONArray("sources").strings().mapNotNull(t::get)), "state" to st, "seen" to 1, "job_id" to x.text("jobUid")?.let(j::get), "at" to x.getLong("at")))
        }
        added
    }
}
