package dev.braindump.app

import org.json.JSONException
import java.time.LocalDate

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

    /** Anlamına göre arar. AiProblem fırlatabilir. */
    fun search(q: String): List<Long> {
        val all = Prompt.context(db.thoughts(), q)
        if (all.isEmpty()) return emptyList()
        return try { ask(Prompt.search(q, all, db.about)) { Prompt.parseSearch(it, all.map(Thought::id).toSet()) } } catch (e: JSONException) { throw AiProblem.Broken("biçim") }
    }
}
