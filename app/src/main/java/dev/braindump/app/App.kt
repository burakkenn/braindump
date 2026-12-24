package dev.braindump.app

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Uygulamanın tek örnekleri ve ekranın istediği, pencere gerektirmeyen işler. */
class App : Application() {
    val db by lazy { Db(this) }
    val auth by lazy { Auth(KeystoreVault(this), RealHttp) }
    private val models by lazy { Models(db::meta, db::meta) }
    private val ai: Ai by lazy { ChatGpt(auth, RealHttp, models) }
    val organizer by lazy { Organizer(db, ai, changed = { tell("changed") }) }
    val updater by lazy { Updater(this) }
    private val prefs by lazy { getSharedPreferences("ayar", Context.MODE_PRIVATE) }
    private val reader = Executors.newSingleThreadExecutor()
    private val busy = AtomicInteger()

    /** Bitmiş ama ekranda henüz gösterilmemiş giriş; boş metin başarı demektir. */
    @Volatile var loginResult: String? = null

    /** Ekran kapalıyken biten arama, dönünce yeniden iletilir. */
    @Volatile var searchResult: JSONObject? = null

    /** Ekran kapalıyken gelen soru cevabı da öyle. */
    @Volatile var askResult: JSONObject? = null

    /** Ekran açıkken haberleri ona iletir. */
    @Volatile var listener: ((String, JSONObject) -> Unit)? = null
    fun tell(name: String, o: JSONObject = JSONObject()) { if (name == "changed") Widget.refresh(this); if (name == "changed" || name == "toast") runCatching { Reminder.arm(this) }; listener?.invoke(name, o) }
    fun refreshWidget() = Thread { Widget.refresh(this) }.start()

    var remind: String
        get() = prefs.getString("remind", "09:00")!!
        set(v) { prefs.edit().putString("remind", v).apply(); Reminder.arm(this) }
    var backupAt: Long
        get() = prefs.getLong("backupAt", 0)
        set(v) { prefs.edit().putLong("backupAt", v).apply() }
    /** Gönderilmemiş yazı; uygulama ve widget kutusu ortak kullanır. */
    var draft: String
        get() = prefs.getString("draft", "")!!
        set(v) { prefs.edit().putString("draft", v).apply() }
    /** Gönderilmemiş karşılıklar: düşünce numarası → yazı. */
    private val halves get() = JSONObject(prefs.getString("half", "{}")!!)
    private fun half(id: Long, text: String) = prefs.edit().putString("half", halves.apply { if (text.isBlank()) remove("$id") else put("$id", text) }.toString()).apply()
    var askedNotify: Boolean
        get() = prefs.getBoolean("askedNotify", false)
        set(v) { prefs.edit().putBoolean("askedNotify", v).apply() }

    @Volatile private var visible = 0
    /** Bir ekranı açık mı, okuma ya da giriş sürüyor mu? O sırada güncelleme kurulmaz. */
    val inUse get() = visible > 0 || busy.get() > 0 || auth.waiting || unsaved

    /** Uygulama kapanırsa kaybolacak yazı: kaydedilmemiş pencere ya da açık paylaşım kutusu. Taslak ve karşılık zaten kayıtlıdır. */
    val unsaved get() = dirty || shares > 0
    @Volatile var dirty = false
    @Volatile var shares = 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { visible++ }
            override fun onActivityStopped(a: Activity) { visible-- }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        runCatching { Reminder.arm(this) }; UpdateJob.arm(this)
    }

    fun checkUpdate(gap: Long) = Thread { runCatching { updater.check(gap); if (updater.canAuto) UpdateJob.soon(this) } }.start()

    /** Bekleyenleri okutur. Uygulama kapanırsa ya da internet yoksa işi ReadJob sürdürür. */
    fun read(review: Boolean = false, done: (Outcome?) -> Unit = {}) {
        busy.incrementAndGet()
        reader.execute {
            val r = runCatching { organizer.run() }.getOrNull()
            busy.decrementAndGet(); tell("changed")
            if (r == Outcome.DONE && auth.signedIn) runCatching { organizer.week() } // done, arka plan işini bitirir; özet ondan önce
            done(r)
            if (review && r == Outcome.DONE) runCatching { organizer.review() }
        }
    }

    fun readSoon() { if (db.waiting()) { ReadJob.schedule(this); read(done = ::settle) } }
    private fun settle(r: Outcome?) { if (r == Outcome.DONE || r == Outcome.LOGIN) { ReadJob.cancel(this); if (r == Outcome.DONE && db.waiting()) ReadJob.schedule(this) } }

    /** Ekran öne gelince. */
    fun opened() {
        runCatching { db.purge() }
        checkUpdate(6 * 60 * 60_000)
        if (!auth.signedIn) return
        if (db.waiting()) ReadJob.schedule(this)
        read(review = true, done = ::settle)
    }

    private fun state(): JSONObject = db.state(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        .put("signedIn", auth.signedIn).put("wasSignedIn", auth.known).put("email", auth.email).put("waiting", auth.waiting).put("busy", busy.get() > 0)
        .put("wait", db.meta("wait") ?: "").put("about", db.about).put("remind", remind).put("backupAt", backupAt).put("draft", draft).put("half", halves).put("week", organizer.currentWeek() ?: JSONObject.NULL)
        .let(models::state).let(updater::state)

    /** Hesapta açık modelleri tazeler; olmazsa eldeki liste kalır. */
    private fun refreshModels() = Thread { runCatching { models.save(RealHttp.models(auth.access())) }.onSuccess { tell("models") } }.start()

    /** Ağ isteğini yapar, aksilik olursa sonuca anlaşılır bir "error" yazar. */
    private fun fill(o: JSONObject, f: () -> Unit) = o.apply {
        try { f() } catch (e: AiProblem) {
            put("error", when (e) {
                is AiProblem.Offline -> "İnternete ulaşamadım."; is AiProblem.Quota -> "ChatGPT kullanım sınırın dolmuş, sonra dene."
                is AiProblem.NeedLogin -> "Bunun için önce ChatGPT’ye bağlan."; is AiProblem.Broken -> "ChatGPT’den düzgün bir cevap gelmedi."
            })
        } catch (e: Exception) { put("error", "Bir aksilik oldu, yeniden dene.") }
    }

    private fun search(q: String) = Thread {
        val o = JSONObject().put("q", q)
        fill(o) { o.put("ids", org.json.JSONArray(organizer.search(q))) }
        searchResult = o
        tell("search", o)
    }.start()

    /** id: ekranın verdiği numara; geç gelen eski bir cevap yeni sorunun yerine geçmesin. */
    private fun ask(id: Long, q: String) = Thread {
        val o = JSONObject().put("id", id)
        fill(o) { val (text, from) = organizer.answer(q); o.put("text", text).put("ids", org.json.JSONArray(from)) }
        askResult = o
        tell("answer", o)
    }.start()

    /** Düşünceyi kaydeder ve okutur. clearDraft: yarım yazı buysa silinir, paylaşımda durur. */
    fun save(text: String, clearDraft: Boolean): Long {
        require(text.isNotBlank())
        val new = db.addThought(text)
        if (clearDraft) prefs.edit().remove("draft").apply()
        runCatching { readSoon() } // düşünce artık kayıtlı; buradaki aksilik "kaydedilemedi" sayılmasın
        return new
    }

    private fun remindOf(o: JSONObject): String? = if (o.isNull("remind")) null else o.getString("remind").let { if (it.isEmpty()) it else requireNotNull(clock(it)) }

    /** Ekrandan gelen istek. Bilinmeyen ad null döner. */
    fun handle(name: String, o: JSONObject): JSONObject? {
        val id = o.optLong("id")
        when (name) {
            "state" -> return state()
            "draft" -> draft = o.getString("text")
            "send" -> return JSONObject().put("id", save(o.getString("text"), true))
            "retry" -> { db.setState(id, "pending"); readSoon() }
            "models" -> if (auth.signedIn) refreshModels()
            "model" -> models.pick(o.getString("id"))
            "effort" -> models.pickEffort(o.getString("level"))
            "reply" -> { val text = o.getString("text"); val new = db.addReply(id, text); half(id, ""); runCatching { readSoon() }; return JSONObject().put("id", new) }
            "half" -> half(id, o.getString("text"))
            "replyRetry" -> { db.setReplyState(id, "pending"); readSoon() }
            "dirty" -> dirty = o.getBoolean("on")
            "updateCheck" -> checkUpdate(60_000)
            "about" -> db.about = o.getString("text")
            "copy" -> getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("BrainDump", o.getString("text")))
            "seen" -> { db.seen(); db.meta("weekSeen", "1") }
            "suggestion" -> db.suggestion(id, o.getString("state").also { require(it in setOf("open", "accepted", "rejected")) })
            "jobDone" -> db.jobDone(id, o.getBoolean("done"))
            "jobSet" -> {
                db.setJob(id, o.getString("text"), if (o.isNull("due")) null else validDay(o.getString("due")))
                if (o.has("remind")) db.setRemind(id, remindOf(o))
            }
            "jobRemind" -> db.setRemind(id, remindOf(o))
            "jobDelete" -> db.deleteJob(id, o.getBoolean("deleted"))
            "thoughtDelete" -> { db.deleteThought(id, o.getBoolean("deleted")); if (!o.getBoolean("deleted")) readSoon() }
            "ask" -> { askResult = null; ask(id, o.getString("text").also { require(it.isNotBlank()) }) }
            "search" -> search(o.getString("q"))
            "remind" -> remind = o.getString("time").also { require(it.isEmpty() || Reminder.time(it) != null) }
            else -> return null
        }
        if (name.startsWith("job") || name == "suggestion") Reminder.arm(this)
        return JSONObject()
    }
}
