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

/** extra: kişinin bu düşünceye sonradan yazdığı karşılıklar. */
data class Thought(val id: Long, val text: String, val at: Long, val state: String, val topics: List<String>, val extra: String = "") { val size get() = text.length + extra.length }
data class Reply(val id: Long, val thought: Long, val me: String, val at: Long)
/** remind: haber saati "SS:DD"; null henüz seçilmedi, boş "haber verme" demektir. */
data class OpenJob(val id: Long, val text: String, val due: String?, val at: Long, val remind: String? = null)
/** Günü belli açık iş. snooze: ertelendiği an. told: bu ana kadarki haberler verildi ya da geçersiz. */
data class DatedJob(val id: Long, val text: String, val due: String, val remind: String?, val snooze: Long?, val told: Long)
data class ReplyAnswer(val reply: String, val changed: List<OpenJob>, val removed: List<Long>, val added: List<NewJob>)
/** times: önerilen haber saatleri ve kısa nedenleri. */
data class NewJob(val text: String, val due: String?, val remind: String? = null, val times: List<Pair<String, String>> = emptyList())
data class NewLink(val id: Long, val reason: String)
data class NewSuggestion(val text: String, val reason: String, val job: String, val sources: List<Long>)
data class Answer(val reply: String, val topics: List<String>, val jobs: List<NewJob>, val links: List<NewLink>, val suggestions: List<NewSuggestion>)

private val TR = Locale.forLanguageTag("tr")
private const val REPLIES = "CREATE TABLE replies(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, thought INTEGER NOT NULL, me TEXT NOT NULL, ai TEXT, did TEXT NOT NULL DEFAULT '[]', state TEXT NOT NULL, at INTEGER NOT NULL)"
/** Son 20 karşılık; hepsi olsa tek kayıt Android'in okuyabileceğinden büyük olabilirdi. */
private const val EXTRA = "(SELECT group_concat(me, char(10)) FROM (SELECT id, me FROM (SELECT id, me FROM replies WHERE thought=thoughts.id ORDER BY id DESC LIMIT 20) ORDER BY id))"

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
class Db(ctx: Context, name: String? = "braindump.db") : SQLiteOpenHelper(ctx, name, null, 3) {

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE thoughts(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, at INTEGER NOT NULL, state TEXT NOT NULL, reply TEXT, topics TEXT NOT NULL DEFAULT '[]', deleted INTEGER)")
        d.execSQL("CREATE TABLE jobs(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, due TEXT, done INTEGER, thought INTEGER, at INTEGER NOT NULL, deleted INTEGER, remind TEXT, times TEXT NOT NULL DEFAULT '[]', snooze INTEGER, told INTEGER NOT NULL DEFAULT 0)")
        d.execSQL("CREATE TABLE links(a INTEGER NOT NULL, b INTEGER NOT NULL, reason TEXT NOT NULL, PRIMARY KEY(a, b))")
        d.execSQL("CREATE TABLE suggestions(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, reason TEXT NOT NULL, job TEXT NOT NULL, sources TEXT NOT NULL, state TEXT NOT NULL, seen INTEGER NOT NULL DEFAULT 0, job_id INTEGER, at INTEGER NOT NULL)")
        d.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)")
        d.execSQL(REPLIES)
    }

    /** 1 → 2: karşılıklar tablosu. 2 → 3: işlerin haber saati. Eski kayıtlara dokunulmaz. */
    override fun onUpgrade(d: SQLiteDatabase, from: Int, to: Int) {
        check(from in 1..2 && to == 3) { "Bilinmeyen sürüm $from → $to" }
        if (from < 2) d.execSQL(REPLIES)
        for (c in listOf("remind TEXT", "times TEXT NOT NULL DEFAULT '[]'", "snooze INTEGER", "told INTEGER NOT NULL DEFAULT 0")) d.execSQL("ALTER TABLE jobs ADD COLUMN $c")
        d.execSQL("UPDATE jobs SET told=${System.currentTimeMillis()}") // geçmişte kalanlar güncellemeden sonra topluca gelmesin
    }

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

    private fun thought(c: Cursor) = Thought(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), JSONArray(c.getString(4)).strings(), c.str(5) ?: "")
    fun thoughts(): List<Thought> = rows("SELECT id,text,at,state,topics,$EXTRA FROM thoughts WHERE deleted IS NULL ORDER BY at DESC, id DESC", f = ::thought)
    fun pending(): List<Thought> = rows("SELECT id,text,at,state,topics,$EXTRA FROM thoughts WHERE deleted IS NULL AND state='pending' ORDER BY id", f = ::thought)

    // Karşılıklar
    fun addReply(thought: Long, text: String, now: Long = System.currentTimeMillis()): Long = tx {
        require(text.isNotBlank() && text.length <= MAX_TEXT && thoughts().any { it.id == thought && it.state == "done" })
        insertOrThrow("replies", null, values("uid" to uid(), "thought" to thought, "me" to text, "state" to "pending", "at" to now))
    }
    fun pendingReplies(): List<Reply> = rows("SELECT id,thought,me,at FROM replies WHERE state='pending' AND thought IN (SELECT id FROM thoughts WHERE deleted IS NULL AND state='done') ORDER BY id") { Reply(it.getLong(0), it.getLong(1), it.getString(2), it.getLong(3)) }
    fun setReplyState(id: Long, state: String) { writableDatabase.update("replies", values("state" to state), "id=? AND state<>'done'", arrayOf("$id")) }

    /** Bu karşılıktan önce konuşulanlar: (kişi, ChatGPT). */
    fun talk(thought: Long, before: Long): List<Pair<String, String?>> = rows("SELECT me,ai FROM replies WHERE thought=? AND id<? ORDER BY id DESC LIMIT 20", thought, before) { it.getString(0) to it.str(1) }.reversed()
    fun replyOf(thought: Long): String? = rows("SELECT reply FROM thoughts WHERE id=?", thought) { it.str(0) }.firstOrNull()
    fun openJobsOf(thought: Long?): List<OpenJob> = rows("SELECT id,text,due,at,remind FROM jobs WHERE done IS NULL AND deleted IS NULL" + (if (thought != null) " AND thought=$thought" else "") + " ORDER BY id") { OpenJob(it.getLong(0), it.getString(1), it.str(2), it.getLong(3), it.str(4)) }

    /** Cevabı bir kez işler. Yalnızca o düşünceden çıkan açık işlere dokunur; ne yaptığını kaydeder.
     *  asked: ChatGPT'ye gösterilen işler. Bu arada elle değiştirilmiş işe ya da elle seçilmiş saate dokunulmaz. */
    fun applyReply(r: Reply, a: ReplyAnswer, asked: List<OpenJob>, now: Long = System.currentTimeMillis()): Boolean = tx {
        if (thoughts().none { it.id == r.thought }) return@tx false
        val did = JSONArray()
        fun note(kind: String, text: String, due: String?) = did.put(JSONObject().put("k", kind).put("text", text).put("due", due ?: JSONObject.NULL))
        if (update("replies", values("state" to "done", "ai" to a.reply), "id=? AND state<>'done'", arrayOf("${r.id}")) == 0) return@tx false
        val shown = asked.associateBy { it.id }
        val mine = openJobsOf(r.thought).filter { shown[it.id]?.copy(remind = it.remind) == it }.associateBy { it.id }
        for (id in a.removed) mine[id]?.let { deleteJob(id, true, now); note("del", it.text, it.due) }
        for (j in a.changed) {
            val old = mine[j.id]?.takeIf { j.id !in a.removed } ?: continue
            val remind = if (old.remind == shown[j.id]?.remind) j.remind else old.remind
            if (old.text == j.text && old.due == j.due && old.remind == remind) continue
            setJob(j.id, j.text, j.due, now); if (old.remind != remind) setRemind(j.id, remind, now)
            note("fix", j.text, j.due)
        }
        for (j in addJobs(a.added, r.thought, now)) note("add", j.text, j.due)
        update("replies", values("did" to did), "id=?", arrayOf("${r.id}"))
        true
    }

    /** Okunmayı bekleyen düşünce ya da karşılık var mı? */
    fun waiting() = pending().isNotEmpty() || pendingReplies().isNotEmpty()

    fun setState(id: Long, state: String) { writableDatabase.update("thoughts", values("state" to state), "id=? AND state<>'done'", arrayOf("$id")) }

    fun deleteThought(id: Long, deleted: Boolean, now: Long = System.currentTimeMillis()) {
        writableDatabase.update("thoughts", values("deleted" to if (deleted) now else null), "id=?", arrayOf("$id"))
    }

    fun purge(now: Long = System.currentTimeMillis()) = tx {
        val old = arrayOf("${now - 10 * 60_000}")
        execSQL("DELETE FROM links WHERE a IN (SELECT id FROM thoughts WHERE deleted<?) OR b IN (SELECT id FROM thoughts WHERE deleted<?)", old + old)
        delete("thoughts", "deleted<?", old)
        delete("jobs", "deleted<?", old)
        execSQL("DELETE FROM replies WHERE thought NOT IN (SELECT id FROM thoughts)")
        execSQL("UPDATE jobs SET thought=NULL WHERE thought NOT IN (SELECT id FROM thoughts)")
    }

    /** Cevabı bir kez işler. Düşünce bu arada silindiyse ya da zaten okunduysa hiçbir şey yapmaz. */
    fun apply(id: Long, a: Answer, now: Long = System.currentTimeMillis()): Boolean = tx {
        val n = update("thoughts", values("state" to "done", "reply" to a.reply, "topics" to JSONArray(a.topics)), "id=? AND state<>'done' AND deleted IS NULL", arrayOf("$id"))
        if (n == 0) return@tx false
        val alive = thoughts().map { it.id }.toSet()
        for (l in a.links) if (l.id != id && l.id in alive)
            insertWithOnConflict("links", null, values("a" to id, "b" to l.id, "reason" to l.reason), SQLiteDatabase.CONFLICT_IGNORE)
        addJobs(a.jobs, id, now)
        addSuggestions(a.suggestions, now)
        true
    }

    /** Aynı iş iki kez yazılmaz; tarihleri ya da istenen haber saatleri farklıysa iki ayrı iştir. Eklenenleri verir. */
    private fun SQLiteDatabase.addJobs(jobs: List<NewJob>, thought: Long, now: Long): List<NewJob> {
        val open = openJobsOf(null).map { Triple(plain(it.text), it.due, it.remind) }.toMutableList()
        return jobs.filter { j ->
            (open.none { (t, due, remind) -> t == plain(j.text) && (due == null || j.due == null || due == j.due) && (remind == null || j.remind == null || remind == j.remind) } && open.add(Triple(plain(j.text), j.due, j.remind)))
                .also { if (it) insertOrThrow("jobs", null, values("uid" to uid(), "text" to j.text, "due" to j.due, "thought" to thought, "at" to now, "remind" to j.remind, "times" to times(j.times), "told" to now)) }
        }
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
        val new = if (state == "accepted") insertOrThrow("jobs", null, values("uid" to uid(), "text" to job, "at" to now, "told" to now)) else null
        update("suggestions", values("state" to state, "job_id" to new), "id=?", arrayOf("$id"))
    }

    /** Widget'taki sayılar: açık iş, öneri, düşünce. */
    fun counts(): List<Int> = listOf("jobs WHERE done IS NULL AND deleted IS NULL", "suggestions WHERE state='open'", "thoughts WHERE deleted IS NULL").map { q -> rows("SELECT COUNT(*) FROM $q") { it.getInt(0) }.first() }

    // İşler
    fun openJobs(): List<String> = rows("SELECT text FROM jobs WHERE done IS NULL AND deleted IS NULL ORDER BY id") { it.getString(0) }
    fun dated(): List<DatedJob> = rows("SELECT id,text,due,remind,snooze,told FROM jobs WHERE done IS NULL AND deleted IS NULL AND due IS NOT NULL ORDER BY id") { DatedJob(it.getLong(0), it.getString(1), it.getString(2), it.str(3), it.num(4), it.getLong(5)) }
    fun told(id: Long, now: Long) { writableDatabase.update("jobs", values("told" to now), "id=?", arrayOf("$id")) }
    fun snooze(id: Long, until: Long) { writableDatabase.update("jobs", values("snooze" to until), "id=?", arrayOf("$id")) }
    /** Saat değişince eski erteleme düşer; geçmiş bir saat seçildiyse hemen haber verilmez. */
    fun setRemind(id: Long, remind: String?, now: Long = System.currentTimeMillis()) = tx {
        if (rows("SELECT remind FROM jobs WHERE id=?", id) { it.str(0) }.firstOrNull() != remind) update("jobs", values("remind" to remind, "snooze" to null, "told" to now), "id=?", arrayOf("$id")); Unit
    }
    private fun times(l: List<Pair<String, String>>) = JSONArray(l.map { (t, why) -> JSONArray(listOf(t, why)) })
    fun openDated(): Int = rows("SELECT id FROM jobs WHERE done IS NULL AND deleted IS NULL AND due IS NOT NULL") { 1 }.size
    fun setJob(id: Long, text: String, due: String?, now: Long = System.currentTimeMillis()) = tx {
        if (rows("SELECT due FROM jobs WHERE id=?", id) { it.str(0) }.firstOrNull() != due) update("jobs", values("due" to due, "snooze" to null, "told" to now), "id=?", arrayOf("$id"))
        update("jobs", values("text" to text), "id=?", arrayOf("$id")); Unit
    }
    fun jobDone(id: Long, done: Boolean, now: Long = System.currentTimeMillis()) { writableDatabase.update("jobs", values("done" to if (done) now else null), "id=?", arrayOf("$id")) }
    fun deleteJob(id: Long, deleted: Boolean, now: Long = System.currentTimeMillis()) { writableDatabase.update("jobs", values("deleted" to if (deleted) now else null), "id=?", arrayOf("$id")) }

    /** Ekranın ihtiyacı olan her şey. Dünden önce biten işler artık görünmez. */
    fun state(todayStart: Long): JSONObject = JSONObject()
        .put("thoughts", JSONArray(rows("SELECT id,text,at,state,reply FROM thoughts WHERE deleted IS NULL ORDER BY at DESC, id DESC") {
            JSONObject().put("id", it.getLong(0)).put("text", it.getString(1)).put("at", it.getLong(2)).put("state", it.getString(3)).put("reply", it.str(4) ?: JSONObject.NULL)
        }))
        .put("jobs", JSONArray(rows("SELECT id,text,due,done,thought,at,remind,times FROM jobs WHERE deleted IS NULL AND (done IS NULL OR done>=?) ORDER BY due IS NULL, due, remind IS NULL OR remind='', remind, id DESC", todayStart) {
            JSONObject().put("id", it.getLong(0)).put("text", it.getString(1)).put("due", it.str(2) ?: JSONObject.NULL).put("done", !it.isNull(3)).put("thought", it.num(4) ?: JSONObject.NULL).put("at", it.getLong(5)).put("remind", it.str(6) ?: JSONObject.NULL).put("times", JSONArray(it.getString(7)))
        }))
        .put("talk", JSONArray(rows("SELECT id,thought,me,ai,did,state FROM replies WHERE thought IN (SELECT id FROM thoughts WHERE deleted IS NULL) ORDER BY id") {
            JSONObject().put("id", it.getLong(0)).put("thought", it.getLong(1)).put("me", it.getString(2)).put("ai", it.str(3) ?: JSONObject.NULL).put("did", JSONArray(it.getString(4))).put("state", it.getString(5))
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
            .put("jobs", list(rows("SELECT uid,text,due,done,thought,at,remind,times,snooze FROM jobs WHERE deleted IS NULL ORDER BY id") {
                JSONObject().put("uid", it.getString(0)).put("text", it.getString(1)).put("due", it.str(2)).put("done", it.num(3)).put("thought", uids[it.num(4)]).put("at", it.getLong(5)).put("remind", it.str(6)).put("times", JSONArray(it.getString(7))).put("snooze", it.num(8))
            }))
            .put("replies", list(rows("SELECT uid,thought,me,ai,did,state,at FROM replies ORDER BY id") {
                uids[it.getLong(1)]?.let { t -> JSONObject().put("uid", it.getString(0)).put("thought", t).put("me", it.getString(2)).put("ai", it.str(3)).put("did", JSONArray(it.getString(4))).put("state", it.getString(5)).put("at", it.getLong(6)) }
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
            if (old == null) j[u] = insertOrThrow("jobs", null, values("uid" to u, "text" to x.getString("text"), "due" to x.text("due")?.let(::validDay), "done" to x.long("done"), "thought" to x.text("thought")?.let(t::get), "at" to x.getLong("at"),
                "remind" to x.text("remind")?.let { r -> if (r.isEmpty()) r else clock(r) }, "times" to times(x.optJSONArray("times")?.let { l -> (0 until l.length()).map { l.getJSONArray(it) }.mapNotNull { p -> clock(p.getString(0))?.let { c -> c to p.getString(1) } } }.orEmpty()), "snooze" to x.long("snooze"), "told" to System.currentTimeMillis())).also { added++ } // 1.6 ve öncesinin yedeğinde saat yoktur
            else update("jobs", values("deleted" to null), "id=? AND deleted IS NOT NULL", arrayOf("$old"))
        }
        val known = ids("replies")
        for (x in o.optJSONArray("replies")?.objects().orEmpty()) { // 1.3 ve öncesinin yedeğinde yoktur
            val st = x.getString("state"); require(st in setOf("pending", "done", "failed")) { "Yedek dosyası bozuk." }
            val th = t[x.getString("thought")] ?: continue; val u = x.getString("uid")
            val did = JSONArray(x.getJSONArray("did").objects().map { d -> JSONObject().put("k", d.getString("k")).put("text", d.getString("text")).put("due", d.text("due") ?: JSONObject.NULL) })
            if (u in known) { if (st == "done") update("replies", values("state" to st, "ai" to x.text("ai"), "did" to did), "id=? AND state<>'done'", arrayOf("${known[u]}")) } // yedekte cevaplanmışsa ikinci kez sorulmaz
            else { known[u] = insertOrThrow("replies", null, values("uid" to u, "thought" to th, "me" to x.text("me")!!, "ai" to x.text("ai"), "did" to did, "state" to st, "at" to x.getLong("at"))); added++ }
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
