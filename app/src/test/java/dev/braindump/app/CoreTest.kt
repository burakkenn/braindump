package dev.braindump.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate

fun newDb() = Db(RuntimeEnvironment.getApplication(), null)
val DAY: LocalDate = LocalDate.parse("2026-12-23")
fun answer(jobs: List<NewJob> = emptyList(), links: List<NewLink> = emptyList(), s: List<NewSuggestion> = emptyList()) = Answer("Tamam.", listOf("Ev"), jobs, links, s)
fun raw(job: String? = null, due: String? = null, link: Long? = null, sources: List<Long>? = null) = JSONObject().put("cevap", "Anladım.").put("konular", JSONArray(listOf("Spor")))
    .put("isler", JSONArray().apply { job?.let { put(JSONObject().put("metin", it).put("tarih", due ?: JSONObject.NULL)) } })
    .put("baglar", JSONArray().apply { link?.let { put(JSONObject().put("id", it).put("neden", "İkisi de akşam.")) } })
    .put("oneriler", JSONArray().apply { sources?.let { put(JSONObject().put("metin", "Sabah dene.").put("neden", "Yazmıştın.").put("is", "Sabah spor").put("dayanak", JSONArray(it))) } }).toString()

@RunWith(RobolectricTestRunner::class)
class DbTest {
    private val db = newDb()
    private fun st() = db.state(0)

    @Test fun appliesOnlyOnce() {
        val id = db.addThought("Süt al")
        val a = answer(listOf(NewJob("Süt al", "2026-12-24")))
        assertTrue(db.apply(id, a)); assertFalse(db.apply(id, a))
        assertEquals(1, st().getJSONArray("jobs").length()); assertTrue(db.pending().isEmpty())
        assertEquals("Süt al", st().getJSONArray("thoughts").getJSONObject(0).getString("text"))
    }

    @Test fun ignoresAnswerForDeletedThought() {
        val id = db.addThought("x"); db.deleteThought(id, true)
        assertFalse(db.apply(id, answer(listOf(NewJob("iş", null))))); assertEquals(0, st().getJSONArray("jobs").length())
    }

    @Test fun dropsLinksToMissingAndDeleted() {
        val a = db.addThought("a"); val b = db.addThought("b"); val c = db.addThought("c"); db.deleteThought(b, true)
        db.apply(c, answer(links = listOf(NewLink(a, "r"), NewLink(b, "r"), NewLink(99, "r"), NewLink(c, "r"))))
        assertEquals(1, st().getJSONArray("links").length())
    }

    @Test fun sameOpenJobNotAddedTwice() {
        db.apply(db.addThought("1"), answer(listOf(NewJob("Fiyat sor.", null)))); db.apply(db.addThought("2"), answer(listOf(NewJob("fiyat SOR", null))))
        assertEquals(1, st().getJSONArray("jobs").length())
    }

    @Test fun sameJobOnTwoDaysIsTwoJobs() {
        db.apply(db.addThought("1"), answer(listOf(NewJob("İlacı al", "2026-12-24"), NewJob("İlacı al", "2026-12-25"), NewJob("ilacı al", null)))); assertEquals(2, db.openJobs().size)
    }

    @Test fun tooLongIsRefused() { assertTrue(runCatching { db.addThought("x".repeat(MAX_TEXT + 1)) }.isFailure); db.addThought("ş".repeat(MAX_TEXT)); assertEquals(1, db.thoughts().size) }

    @Test fun newerBackupClosesOpenSuggestion() {
        val t = db.addThought("a"); db.addSuggestions(listOf(NewSuggestion("ö", "n", "i", listOf(t)))); val early = JSONObject(db.export().toString())
        db.suggestion(st().getJSONArray("suggestions").getJSONObject(0).getLong("id"), "accepted"); val late = JSONObject(db.export().toString())
        val o = newDb(); o.import(early); assertEquals(1, o.import(late)); assertEquals(listOf("i"), o.openJobs()); assertTrue(o.suggestions("open").isEmpty())
    }

    @Test fun suggestionLifecycle() {
        val t = db.addThought("a"); val s = NewSuggestion("Sabah dene.", "çünkü", "Sabah spor", listOf(t))
        assertEquals(1, db.addSuggestions(listOf(s)))
        val id = st().getJSONArray("suggestions").getJSONObject(0).getLong("id")
        db.suggestion(id, "accepted"); assertEquals(listOf("Sabah spor"), db.openJobs())
        db.suggestion(id, "accepted"); assertEquals(1, db.openJobs().size)
        db.suggestion(id, "open"); assertTrue(db.openJobs().isEmpty())
        db.suggestion(id, "rejected"); assertEquals(0, db.addSuggestions(listOf(s.copy(text = "sabah dene"))))
    }

    @Test fun deleteKeepsJobsAndCanBeUndone() {
        val id = db.addThought("a"); db.apply(id, answer(listOf(NewJob("iş", null))))
        db.deleteThought(id, true, 1000); db.deleteThought(id, false); db.purge(); assertEquals(1, db.thoughts().size)
        db.deleteThought(id, true, 1000); db.purge()
        assertEquals(0, db.thoughts().size); assertEquals(listOf("iş"), db.openJobs()); assertTrue(st().getJSONArray("jobs").getJSONObject(0).isNull("thought"))
    }

    @Test fun jobsOrderedAndYesterdaysDoneHidden() {
        db.apply(db.addThought("a"), answer(listOf(NewJob("tarihsiz", null), NewJob("geç", "2027-01-02"), NewJob("erken", "2026-12-24"))))
        fun names() = db.state(5000).getJSONArray("jobs").objects().map { it.getString("text") }
        assertEquals(listOf("erken", "geç", "tarihsiz"), names())
        val id = db.state(0).getJSONArray("jobs").getJSONObject(0).getLong("id")
        db.jobDone(id, true, 6000); assertEquals(3, names().size); db.jobDone(id, true, 4000); assertEquals(2, names().size)
    }

    @Test fun backupRoundTripAndTwiceAddsNothing() {
        val a = db.addThought("a 'tırnak' <b>"); val b = db.addThought("b"); val del = db.addThought("silinen")
        db.apply(b, answer(listOf(NewJob("iş", "2026-12-24")), listOf(NewLink(a, "r")), listOf(NewSuggestion("ö", "n", "i", listOf(a)))))
        db.deleteThought(del, true)
        val o = JSONObject(db.export().toString()); val other = newDb(); other.addThought("buradaki")
        assertEquals(4, other.import(o)); assertEquals(0, other.import(o))
        val s = other.state(0)
        assertEquals(listOf(3, 1, 1, 1), listOf("thoughts", "jobs", "links", "suggestions").map { s.getJSONArray(it).length() })
        assertEquals(1, other.pending().count { it.text.startsWith("a ") })
        assertFalse(listOf("access", "refresh", "token").any { it in o.toString() })
    }

    @Test fun aboutIsBackedUpButNeverOverwritten() {
        db.about = "  Öğrenciyim. "; assertEquals("Öğrenciyim.", db.about); val o = JSONObject(db.export().toString())
        val a = newDb(); assertEquals(1, a.import(o)); assertEquals("Öğrenciyim.", a.about)
        val b = newDb(); b.about = "Buradaki"; assertEquals(0, b.import(o)); assertEquals("Buradaki", b.about); b.about = " "; assertEquals("", b.about)
        assertTrue(runCatching { b.about = "x".repeat(MAX_ABOUT + 1) }.isFailure); o.remove("about"); assertEquals(0, newDb().import(o))
    }

    @Test fun badBackupChangesNothing() {
        db.addThought("a"); val o = db.export(); o.getJSONArray("thoughts").put(JSONObject().put("uid", "yeni"))
        val other = newDb(); assertTrue(runCatching { other.import(o) }.isFailure); assertEquals(0, other.thoughts().size)
        assertTrue(runCatching { other.import(JSONObject("{}")) }.isFailure)
    }
}

@RunWith(RobolectricTestRunner::class)
class PromptTest {
    private fun t(id: Long, s: String) = Thought(id, s, id * 1000, "done", emptyList())

    @Test fun keepsValidParts() {
        val a = Prompt.parse(raw("Fiyat sor", "2026-12-25", 1, listOf(1, 5)), setOf(1), DAY)
        assertEquals(NewJob("Fiyat sor", "2026-12-25"), a.jobs.single()); assertEquals(1L, a.links.single().id); assertEquals(listOf(1L), a.suggestions.single().sources)
        assertEquals(listOf(1L, 5L), Prompt.parse(raw(sources = listOf(1, 5)), setOf(1), DAY, 5).suggestions.single().sources); assertTrue(Prompt.parse(raw(sources = listOf(5)), setOf(1), DAY, 5).suggestions.isEmpty())
    }

    @Test fun badOrPastDateBecomesNull() {
        for (d in listOf("cuma", "2026-02-31", "2026-12-22", "")) assertNull(d, Prompt.parse(raw("iş", d), emptySet(), DAY).jobs.single().due)
        assertEquals("2026-12-23", Prompt.parse(raw("iş", "2026-12-23"), emptySet(), DAY).jobs.single().due)
    }

    @Test fun dropsUnfoundedLinkAndSuggestion() {
        val a = Prompt.parse(raw(link = 7, sources = listOf(9)), setOf(1), DAY); assertTrue(a.links.isEmpty()); assertTrue(a.suggestions.isEmpty())
    }

    @Test fun contextShrinksOver60000() {
        val small = (1L..150).map { t(it, "kısa") }; assertEquals(150, Prompt.context(small, "x").size)
        val big = (1L..400).map { t(it, if (it == 3L) "gitar çalmak " + "x".repeat(200) else "y".repeat(210)) }
        val c = Prompt.context(big, "Gitara yeniden başlasam"); assertEquals(101, c.size); assertTrue(c.any { it.id == 3L }); assertTrue(c.sumOf { it.text.length } <= Prompt.LIMIT)
    }

    @Test fun schemaIsStrict() {
        fun check(o: JSONObject) {
            if (o.opt("type") == "object") { assertFalse(o.getBoolean("additionalProperties")); val p = o.getJSONObject("properties"); assertEquals(p.keys().asSequence().toSet(), o.getJSONArray("required").strings().toSet()); p.keys().forEach { check(p.getJSONObject(it)) } }
            o.optJSONObject("items")?.let(::check)
        }
        check(Prompt.organize(t(2, "a"), listOf(t(1, "b")), emptyList(), emptyList(), emptyList(), DAY).schema)
    }
}

@RunWith(RobolectricTestRunner::class)
class OrganizerTest {
    private val db = newDb()
    private val answers = ArrayDeque<Any>()
    private var asked = 0
    private var last: Question? = null
    private var day = DAY
    private val ai = object : Ai { override fun ask(q: Question): String { asked++; last = q; val a = answers.removeFirst(); if (a is Exception) throw a; return a as String } }
    private val org = Organizer(db, ai, { day })

    @Test fun aboutGoesWithEveryQuestion() {
        db.addThought("1"); answers += raw(); org.run(); assertFalse(last!!.input.has("hakkinda"))
        db.about = "Öğrenciyim."; db.addThought("2"); db.addThought("3"); repeat(2) { answers += raw() }; org.run(); assertEquals("Öğrenciyim.", last!!.input.getString("hakkinda"))
        answers += """{"oneriler":[]}"""; org.review(); assertEquals("bakis", last!!.name); assertEquals("Öğrenciyim.", last!!.input.getString("hakkinda"))
        answers += """{"idler":[]}"""; org.search("x"); assertEquals("Öğrenciyim.", last!!.input.getString("hakkinda"))
    }

    @Test fun readsInOrder() { db.addThought("1"); db.addThought("2"); answers.addAll(listOf(raw("a"), raw("b"))); assertEquals(Outcome.DONE, org.run()); assertEquals(listOf("a", "b"), db.openJobs()) }

    @Test fun lateReadingCountsFromTheDayWritten() {
        val monday = java.time.LocalDate.parse("2026-12-14"); db.addThought("Yarın faturayı öde", monday.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
        answers += raw("Faturayı öde", "2026-12-15"); org.run(); assertEquals(listOf("Faturayı öde"), db.jobsDue("2026-12-15"))
    }

    @Test fun problemsKeepPending() {
        db.addThought("1")
        for ((p, o) in listOf(AiProblem.Offline() to Outcome.OFFLINE, AiProblem.Quota() to Outcome.QUOTA, AiProblem.NeedLogin() to Outcome.LOGIN)) {
            answers += p; assertEquals(o, org.run()); assertEquals(1, db.pending().size); assertEquals(o.name, db.meta("wait"))
        }
        answers += raw(); org.run(); assertTrue(db.pending().isEmpty()); assertNull(db.meta("wait"))
    }

    @Test fun badAnswerRetriedOnceThenFailedAndRetryable() {
        val id = db.addThought("1"); answers.addAll(listOf("bozuk", "{}")); org.run()
        assertEquals(2, asked); assertEquals("failed", db.thoughts().single().state)
        db.setState(id, "pending"); answers += raw("iş"); org.run(); assertEquals(listOf("iş"), db.openJobs())
    }

    @Test fun reviewNeedsThreeNewAndRunsOncePerDay() {
        val r = JSONObject().put("oneriler", JSONObject(raw(sources = listOf(1))).getJSONArray("oneriler")).toString()
        repeat(2) { db.addThought("$it"); answers += raw() }; org.run(); asked = 0
        org.review(); assertEquals(0, asked)
        db.addThought("3"); answers += raw(); org.run(); asked = 0
        answers += AiProblem.Offline(); org.review(); assertEquals(1, asked)
        answers += r; org.review(); assertEquals(1, db.suggestions("open").size); org.review(); assertEquals(2, asked)
        day = day.plusDays(1); org.review(); assertEquals(2, asked)
    }

    @Test fun searchKeepsOnlyRealIds() { db.addThought("a"); answers += """{"idler":[5,1,1]}"""; assertEquals(listOf(1L), org.search("x")) }
}
