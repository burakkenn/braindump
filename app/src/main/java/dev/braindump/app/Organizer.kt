package dev.braindump.app

import org.json.JSONException
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class Outcome { DONE, OFFLINE, QUOTA, LOGIN }

/** Bekleyen düşünceleri sırayla okutur. Bir aksilikte düşünce sırada kalır, hiçbir zaman kaybolmaz. */
class Organizer(private val db: Db, private val ai: Ai, private val today: () -> LocalDate = LocalDate::now, private val changed: () -> Unit = {}) {

    private fun <T> ask(q: Question, parse: (String) -> T): T = try { parse(ai.ask(q)) } catch (e: JSONException) { parse(ai.ask(q)) } // biçim bozuksa bir kez daha

    private fun guard(f: () -> Unit): Outcome = try { f(); Outcome.DONE }
        catch (e: AiProblem.Offline) { Outcome.OFFLINE } catch (e: AiProblem.Quota) { Outcome.QUOTA } catch (e: AiProblem.NeedLogin) { Outcome.LOGIN }

    @Synchronized fun run(): Outcome {
        val r = guard {
            while (true) {
                val t = db.pending().firstOrNull() ?: break
                val old = Prompt.context(db.thoughts().filter { it.id != t.id }, t.text)
                val day = Prompt.dayOf(t.at)
                try {
                    val a = ask(Prompt.organize(t, old, db.openJobs(), db.suggestions("open"), db.suggestions("rejected"), day, db.about)) { Prompt.parse(it, old.map(Thought::id).toSet(), day, t.id) }
                    db.apply(t.id, a)
                } catch (e: JSONException) { db.setState(t.id, "failed") } catch (e: AiProblem.Broken) { db.setState(t.id, "failed") }
                changed()
            }
            while (true) {
                val p = db.pendingReplies().firstOrNull() ?: break
                val all = db.thoughts(); val t = all.firstOrNull { it.id == p.thought } ?: continue // tam o anda silindiyse
                val old = Prompt.context(all.filter { it.id != t.id }, t.text + " " + p.me); val jobs = db.openJobsOf(t.id)
                try {
                    val a = ask(Prompt.reply(p, t, db.replyOf(t.id).orEmpty(), db.talk(t.id, p.id), jobs, old, db.about)) { Prompt.parseReply(it, jobs, Prompt.dayOf(p.at)) }
                    db.applyReply(p, a, jobs)
                } catch (e: JSONException) { db.setReplyState(p.id, "failed") } catch (e: AiProblem.Broken) { db.setReplyState(p.id, "failed") }
                changed()
            }
        }
        db.meta("wait", if (r == Outcome.DONE) null else r.name)
        changed()
        return r
    }

    /** Günde bir kez ve son bakıştan beri en az 3 yeni düşünce varsa bütününe bakar. */
    @Synchronized fun review() {
        val day = today()
        if (db.meta("reviewDay") == day.toString()) return
        val done = db.thoughts().filter { it.state == "done" }
        val last = db.meta("reviewId")?.toLong() ?: 0
        if (done.count { it.id > last } < 3) return
        val all = Prompt.context(done, "")
        guard {
            try {
                val s = ask(Prompt.review(all, db.openJobs(), db.suggestions("open"), db.suggestions("rejected"), day, db.about)) { Prompt.parseReview(it, all.map(Thought::id).toSet()) }
                db.addSuggestions(s)
                db.meta("reviewId", done.maxOf { it.id }.toString())
            } catch (e: JSONException) { } catch (e: AiProblem.Broken) { }
            db.meta("reviewDay", day.toString())
            changed()
        }
    }

    /** Biten haftanın özeti: haftada bir kez, o hafta en az 5 düşünce yazıldıysa. */
    @Synchronized fun week() {
        val monday = today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if (db.meta("weekDone") == monday.toString() || db.meta("weekTry") == today().toString()) return
        val mine = db.thoughts().filter { Prompt.dayOf(it.at) >= monday.minusDays(7) && Prompt.dayOf(it.at) < monday }
        if (mine.size < 5) return
        val sent = Prompt.context(mine, ""); val jobs = db.openJobsOf(null)
        guard {
            try {
                val w = ask(Prompt.week(sent, jobs, today(), db.about)) { Prompt.parseWeek(it, mine.map(Thought::id).toSet(), jobs, monday) }
                db.meta("week", w.toString()); db.meta("weekSeen", null); db.meta("weekDone", monday.toString())
            } catch (e: JSONException) { db.meta("weekTry", today().toString()) } catch (e: AiProblem.Broken) { db.meta("weekTry", today().toString()) } // yarın yeniden denenir
            changed()
        }
    }

    /** Ekranda durduğu süre bir hafta; sonraki pazartesi kalkar. */
    fun currentWeek(): JSONObject? = db.meta("week")?.let(::JSONObject)?.takeIf { it.getString("to") == today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(1).toString() }?.put("seen", db.meta("weekSeen") != null)

    /** Anlamına göre arar. AiProblem fırlatabilir. */
    fun search(q: String): List<Long> {
        val all = Prompt.context(db.thoughts(), q)
        if (all.isEmpty()) return emptyList()
        return try { ask(Prompt.search(q, all, db.about)) { Prompt.parseSearch(it, all.map(Thought::id).toSet()) } } catch (e: JSONException) { throw AiProblem.Broken("biçim") }
    }

    /** Soruyu yazılmış düşüncelerden cevaplar: cevap ve dayandığı düşünceler. Soru kaydedilmez. AiProblem fırlatabilir. */
    fun answer(q: String): Pair<String, List<Long>> {
        val all = Prompt.context(db.thoughts(), q); val jobs = db.openJobsOf(null)
        if (all.isEmpty() && jobs.isEmpty()) return "Henüz bir şey yazmadın. Yazdıkça buradan sorabilirsin." to emptyList()
        return try { ask(Prompt.ask(q, all, jobs, today(), db.about)) { Prompt.parseAsk(it, all.map(Thought::id).toSet()) } } catch (e: JSONException) { throw AiProblem.Broken("biçim") }
    }
}
