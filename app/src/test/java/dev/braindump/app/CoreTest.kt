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
    .put("isler", JSONArray().apply { job?.let { put(JSONObject().put("metin", it).put("tarih", due ?: JSONObject.NULL).put("haber", JSONObject.NULL).put("saatler", JSONArray())) } })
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

    @Test fun sameJobAtTwoTimesIsTwoJobsAndSnoozeIsBackedUp() {
        db.apply(db.addThought("a"), answer(listOf(NewJob("İlaç al", "2026-12-24", "08:00"), NewJob("İlaç al", "2026-12-24", "20:00"), NewJob("ilaç al", "2026-12-24", "20:00"), NewJob("İlaç al", "2026-12-24")))); assertEquals(listOf("08:00", "20:00"), db.dated().map { it.remind })
        db.snooze(db.dated()[0].id, 9_000_000_000_000); val n = newDb(); n.import(JSONObject(db.export().toString())); assertEquals(listOf(9_000_000_000_000, null), n.dated().map { it.snooze })
    }

    @Test fun remindTimesAreKeptAndBackedUp() {
        val a = db.addThought("a"); db.apply(a, answer(listOf(NewJob("Dişçi", "2026-12-24", null, listOf("14:00" to "1 saat önce")), NewJob("Kargo", "2026-12-24", "16:30"), NewJob("Kira", "2026-12-24", "")))); val asked = db.openJobsOf(a); val (d, k, r) = asked
        val o = JSONObject(db.export().toString()); val n = newDb(); n.import(o); assertEquals(listOf(null, "16:30", ""), n.dated().map { it.remind }); assertTrue(n.dated().all { it.told > 0 }); assertEquals("14:00", n.state(0).getJSONArray("jobs").objects().first { it.getString("text") == "Dişçi" }.getJSONArray("times").getJSONArray(0).getString(0))
        o.getJSONArray("jobs").objects().forEach { it.remove("remind"); it.remove("times") }; val e = newDb(); e.import(o); assertEquals(listOf(null, null, null), e.dated().map { it.remind })
        // ChatGPT cevaplarken elle seçilen saat kalır, metin düzeltmesi yine işlenir
        db.addReply(a, "düzelt"); db.setRemind(d.id, "13:00"); assertTrue(db.applyReply(db.pendingReplies().single(), ReplyAnswer("Tamam", listOf(d.copy(text = "Diş hekimi", remind = "10:00"), k.copy(remind = "18:00"), r), emptyList(), emptyList()), asked))
        assertEquals(listOf("Diş hekimi" to "13:00", "Kargo" to "18:00", "Kira" to ""), db.dated().map { it.text to it.remind }); assertEquals(2, db.state(0).getJSONArray("talk").getJSONObject(0).getJSONArray("did").length())
    }

    @Test fun oldRecordsSurviveTheUpdate() {
        val c = RuntimeEnvironment.getApplication(); val f = c.getDatabasePath("eski.db"); f.parentFile!!.mkdirs()
        // 1.3 sürümünün kayıt dosyası, birebir
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            d.execSQL("CREATE TABLE thoughts(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, at INTEGER NOT NULL, state TEXT NOT NULL, reply TEXT, topics TEXT NOT NULL DEFAULT '[]', deleted INTEGER)")
            d.execSQL("CREATE TABLE jobs(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, due TEXT, done INTEGER, thought INTEGER, at INTEGER NOT NULL, deleted INTEGER)")
            d.execSQL("CREATE TABLE links(a INTEGER NOT NULL, b INTEGER NOT NULL, reason TEXT NOT NULL, PRIMARY KEY(a, b))")
            d.execSQL("CREATE TABLE suggestions(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, text TEXT NOT NULL, reason TEXT NOT NULL, job TEXT NOT NULL, sources TEXT NOT NULL, state TEXT NOT NULL, seen INTEGER NOT NULL DEFAULT 0, job_id INTEGER, at INTEGER NOT NULL)")
            d.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)")
            d.execSQL("INSERT INTO thoughts(uid,text,at,state,reply) VALUES('u1','Eski düşünce',5,'done','Anladım.')"); d.execSQL("INSERT INTO jobs(uid,text,thought,at) VALUES('j1','Eski iş',1,5)"); d.execSQL("INSERT INTO meta VALUES('about','Ben')"); d.version = 1
        }
        // 1.6 sürümünün işler tablosu, birebir
        val g = c.getDatabasePath("orta.db"); f.copyTo(g); android.database.sqlite.SQLiteDatabase.openDatabase(g.path, null, 0).use { d -> d.execSQL("CREATE TABLE replies(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, thought INTEGER NOT NULL, me TEXT NOT NULL, ai TEXT, did TEXT NOT NULL DEFAULT '[]', state TEXT NOT NULL, at INTEGER NOT NULL)"); d.execSQL("UPDATE jobs SET due='2026-01-05'"); d.version = 2 }
        Db(c, "orta.db").use { d -> val j = d.dated().single(); assertEquals("Eski iş" to null, j.text to j.remind); assertTrue("eski iş güncellemede haber verirdi", j.told > System.currentTimeMillis() - 60_000); assertEquals(0, d.state(0).getJSONArray("jobs").getJSONObject(0).getJSONArray("times").length()) }
        repeat(2) { Db(c, "eski.db").use { d -> assertEquals("Eski düşünce", d.thoughts().single().text); assertEquals(listOf("Eski iş"), d.openJobs()); assertEquals("Ben", d.about); d.addReply(1, "karşılık"); assertEquals(it + 1, d.pendingReplies().size) } }
    }

    @Test fun replyFixesOnlyItsOwnOpenJobsAndOnce() {
        val a = db.addThought("a"); db.apply(a, answer(listOf(NewJob("Spor fiyatı", "2026-12-25"), NewJob("Bitmiş", null), NewJob("Gereksiz", null)))); val b = db.addThought("b"); db.apply(b, answer(listOf(NewJob("Başkasının", null))))
        fun job(t: String) = db.openJobsOf(null).first { it.text == t }
        val spor = job("Spor fiyatı"); val bitmis = job("Bitmiş"); val gereksiz = job("Gereksiz"); val other = job("Başkasının"); db.jobDone(bitmis.id, true)
        db.addReply(a, "yüzme"); val r = db.pendingReplies().single()
        val ans = ReplyAnswer("Düzelttim.", listOf(spor.copy(text = "Yüzme fiyatı"), other.copy(text = "X"), bitmis.copy(text = "Y")), listOf(gereksiz.id, other.id), listOf(NewJob("Mayo al", null), NewJob("başkasının", null)))
        val asked = db.openJobsOf(a); assertTrue(db.applyReply(r, ans, asked)); assertFalse(db.applyReply(r, ans, asked))
        assertEquals(setOf("Yüzme fiyatı", "Başkasının", "Mayo al"), db.openJobs().toSet()); assertTrue(db.pendingReplies().isEmpty())
        val m = st().getJSONArray("talk").getJSONObject(0); assertEquals(listOf("del", "fix", "add"), m.getJSONArray("did").objects().map { it.getString("k") }); assertEquals("Düzelttim.", m.getString("ai"))
        assertEquals("yüzme", db.thoughts().first { it.id == a }.extra)
    }

    @Test fun handEditWinsOverLateReply() {
        val a = db.addThought("a"); db.apply(a, answer(listOf(NewJob("Ali'yi ara", null), NewJob("Diğeri", null)))); db.addReply(a, "cumaya al"); val asked = db.openJobsOf(a); db.setJob(asked[0].id, "Ayşe'yi ara", null)
        db.applyReply(db.pendingReplies().single(), ReplyAnswer("Tamam", listOf(asked[0].copy(due = "2026-12-25"), asked[1].copy(due = "2026-12-25")), emptyList(), emptyList()), asked)
        assertEquals(listOf("Ayşe'yi ara" to null, "Diğeri" to "2026-12-25"), db.openJobsOf(a).map { it.text to it.due })
    }

    @Test fun answeredReplyInNewerBackupIsNotAskedAgain() {
        val a = db.addThought("a"); db.apply(a, answer()); db.addReply(a, "bir"); val early = JSONObject(db.export().toString()); db.applyReply(db.pendingReplies().single(), ReplyAnswer("Tamam", emptyList(), emptyList(), emptyList()), emptyList()); val late = JSONObject(db.export().toString())
        val o = newDb(); o.import(early); assertTrue(o.waiting()); o.import(late); assertFalse(o.waiting()); assertEquals("Tamam", o.state(0).getJSONArray("talk").getJSONObject(0).getString("ai")); o.import(early); assertFalse(o.waiting())
        repeat(25) { db.addReply(a, "k$it") }; assertEquals("k5\nk6", db.thoughts().single().extra.lines().take(2).joinToString("\n"))
    }

    @Test fun replyNeedsReadThoughtAndGoesWithIt() {
        val a = db.addThought("a"); assertTrue(runCatching { db.addReply(a, "x") }.isFailure); db.apply(a, answer()); assertTrue(runCatching { db.addReply(a, " ") }.isFailure); db.addReply(a, "x")
        val r = db.pendingReplies().single(); db.deleteThought(a, true, 1000); assertTrue(db.pendingReplies().isEmpty()); assertFalse(db.applyReply(r, ReplyAnswer("c", emptyList(), emptyList(), listOf(NewJob("iş", null))), emptyList())); assertTrue(db.openJobs().isEmpty())
        db.deleteThought(a, false); assertEquals(1, db.pendingReplies().size); db.deleteThought(a, true, 1000); db.purge(); assertEquals(0, st().getJSONArray("talk").length())
    }

    @Test fun repliesAreBackedUpAndOldBackupsStillLoad() {
        val a = db.addThought("a"); db.apply(a, answer()); db.addReply(a, "bir"); db.applyReply(db.pendingReplies().single(), ReplyAnswer("Tamam", emptyList(), emptyList(), listOf(NewJob("iş", "2026-12-25"))), emptyList()); db.addReply(a, "iki")
        val o = JSONObject(db.export().toString()); val other = newDb(); other.addThought("kaydır"); assertEquals(4, other.import(o)); assertEquals(0, other.import(o))
        val m = other.state(0).getJSONArray("talk").objects(); assertEquals(listOf("bir", "iki"), m.map { it.getString("me") }); assertEquals("2026-12-25", m[0].getJSONArray("did").getJSONObject(0).getString("due")); assertEquals("iki", other.pendingReplies().single().me)
        o.remove("replies"); val old = newDb(); assertEquals(2, old.import(o)); assertEquals(1, old.thoughts().size)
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

    @Test fun remindTimesAreChecked() {
        fun job(due: String?, ask: String?, vararg t: String) = JSONObject().put("metin", "iş").put("tarih", due ?: JSONObject.NULL).put("haber", ask ?: JSONObject.NULL).put("saatler", JSONArray(t.map { JSONObject().put("saat", it).put("neden", " sabah ") }))
        fun read(j: JSONObject) = Prompt.parse(JSONObject(raw()).put("isler", JSONArray(listOf(j))).toString(), emptySet(), DAY).jobs.single()
        assertEquals(listOf("09:00" to "sabah", "14:30" to "sabah", "18:00" to "sabah"), read(job("2026-12-24", null, "9:00", "25:00", "14.30", "09:00", "öğlen", "18:00", "20:00")).times)
        assertEquals(listOf("08:15", "", null, null), listOf("8:15", "Yok", "akşam", null).map { read(job("2026-12-24", it)).remind }); assertEquals(NewJob("iş", null), read(job(null, "08:15", "09:00")))
        val jobs = listOf(OpenJob(1, "a", "2026-12-25", 0, "09:00")); fun fix(h: String) = Prompt.parseReply("""{"cevap":"c","degisen":[{"id":1,"metin":"a","tarih":"2026-12-25","haber":$h}],"silinen":[],"yeni":[]}""", jobs, DAY).changed.single().remind
        assertEquals(listOf("09:00", "11:00", "", "09:00"), listOf("null", "\"11:00\"", "\"yok\"", "\"x\"").map(::fix)); assertNull(clock("24:00")); assertNull(clock("9"))
    }

    @Test fun keepsValidParts() {
        val a = Prompt.parse(raw("Fiyat sor", "2026-12-25", 1, listOf(1, 5)), setOf(1), DAY)
        assertEquals(NewJob("Fiyat sor", "2026-12-25"), a.jobs.single()); assertEquals(1L, a.links.single().id); assertEquals(listOf(1L), a.suggestions.single().sources)
        assertEquals(listOf(1L, 5L), Prompt.parse(raw(sources = listOf(1, 5)), setOf(1), DAY, 5).suggestions.single().sources); assertTrue(Prompt.parse(raw(sources = listOf(5)), setOf(1), DAY, 5).suggestions.isEmpty())
    }

    @Test fun badOrPastDateBecomesNull() {
        for (d in listOf("cuma", "2026-02-31", "2026-12-22", "")) assertNull(d, Prompt.parse(raw("iş", d), emptySet(), DAY).jobs.single().due)
        assertEquals("2026-12-23", Prompt.parse(raw("iş", "2026-12-23"), emptySet(), DAY).jobs.single().due)
    }

    @Test fun replyKeepsOldDateWhenNewOneIsBad() {
        val jobs = listOf(OpenJob(1, "a", "2026-12-25", 0), OpenJob(2, "b", "2026-12-25", 0), OpenJob(3, "c", "2026-12-25", 0))
        val a = Prompt.parseReply("""{"cevap":"Tamam","degisen":[{"id":1,"metin":"a2","tarih":"cuma","haber":null},{"id":2,"metin":"b","tarih":null,"haber":null},{"id":3,"metin":" ","tarih":null,"haber":null},{"id":9,"metin":"z","tarih":null,"haber":null}],"silinen":[3,9],"yeni":[{"metin":"d","tarih":"2020-01-01","haber":null,"saatler":[]}]}""", jobs, DAY)
        assertEquals(listOf("a2" to "2026-12-25", "b" to null), a.changed.map { it.text to it.due }); assertEquals(listOf(3L), a.removed); assertEquals(listOf(NewJob("d", null)), a.added)
        assertTrue(runCatching { Prompt.parseReply("""{"cevap":" ","degisen":[],"silinen":[],"yeni":[]}""", jobs, DAY) }.isFailure)
    }

    @Test fun repliesCountTowardsTheLimitAndAreSent() {
        val o = Thought(1, "eski", 0, "done", emptyList(), "ek bilgi"); assertEquals("ek bilgi", Prompt.search("x", listOf(o)).input.getJSONArray("dusunceler").getJSONObject(0).getString("ek"))
        assertTrue(Prompt.context(listOf(o.copy(extra = "x".repeat(Prompt.LIMIT)), o), "y").sumOf { it.size } <= Prompt.LIMIT)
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
        check(Prompt.reply(Reply(1, 2, "x", 5), t(2, "a"), "c", emptyList(), emptyList(), emptyList()).schema); check(Prompt.week(emptyList(), emptyList(), DAY).schema); check(Prompt.ask("x", emptyList(), emptyList(), DAY).schema)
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
        answers += raw("Faturayı öde", "2026-12-15"); org.run(); assertEquals(listOf("Faturayı öde" to "2026-12-15"), db.dated().map { it.text to it.due })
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

    private val fine = """{"cevap":"Anladım.","degisen":[],"silinen":[],"yeni":[]}"""
    @Test fun repliesWaitLikeThoughts() {
        val id = db.addThought("Spora yazıl"); answers += raw("Spora yazıl"); org.run(); db.addReply(id, "ilk"); answers += fine; org.run(); db.addReply(id, "ikinci")
        for (p in listOf(AiProblem.Offline(), AiProblem.Quota(), AiProblem.NeedLogin())) { answers += p; org.run(); assertEquals(1, db.pendingReplies().size); assertTrue(db.waiting()) }
        answers += fine; assertEquals(Outcome.DONE, org.run()); assertFalse(db.waiting())
        val q = last!!; assertEquals("karsilik", q.name); assertEquals("ikinci", q.input.getString("karsilik")); assertEquals("Anladım.", q.input.getString("cevabin")); assertEquals("ilk", q.input.getJSONArray("konusma").getJSONObject(0).getString("kisi")); assertEquals("Spora yazıl", q.input.getJSONArray("isler").getJSONObject(0).getString("metin"))
        db.addReply(id, "üç"); answers.addAll(listOf("bozuk", "{}")); org.run(); val r = db.state(0).getJSONArray("talk").objects().last(); assertEquals("failed", r.getString("state")); db.setReplyState(r.getLong("id"), "pending"); answers += fine; org.run(); assertFalse(db.waiting())
    }

    private fun on(d: String) = java.time.LocalDate.parse(d).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val sum = """{"ozet":"Yoğundun.","konular":[{"ad":"Az","idler":[1]},{"ad":"Spor","idler":[1,2,2,99]},{"ad":"Boş","idler":[99]}],"ertelenen":[1,2,99],"oneri":"Dinlen."}"""
    @Test fun weekIsSummedUpOnceOnMonday() {
        val ids = (1..4).map { db.addThought("$it", on("2026-12-2$it")) }; ids.forEach { db.setState(it, "done") }; db.addThought("pazartesi", on("2026-12-28")).let { db.setState(it, "done") }
        db.apply(db.addThought("eski", on("2026-12-01")), answer(listOf(NewJob("Eski iş", null))), on("2026-12-01")); db.apply(db.addThought("yeni", on("2026-12-28")), answer(listOf(NewJob("Yeni iş", null))), on("2026-12-28"))
        day = java.time.LocalDate.parse("2026-12-28"); org.week(); assertEquals(0, asked) // hafta içinde 4 düşünce
        db.setState(db.addThought("5", on("2026-12-27")), "done"); answers += AiProblem.Offline(); org.week(); assertEquals(1, asked); assertNull(org.currentWeek())
        answers += sum; org.week(); org.week(); assertEquals(2, asked); assertEquals(5, last!!.input.getJSONArray("dusunceler").length())
        val w = org.currentWeek()!!; assertEquals("2026-12-21", w.getString("from")); assertEquals("2026-12-27", w.getString("to")); assertEquals(5, w.getInt("n")); assertFalse(w.getBoolean("seen"))
        assertEquals(listOf("Spor" to 2, "Az" to 1), w.getJSONArray("topics").objects().map { it.getString("name") to it.getInt("n") }); assertEquals(listOf(1L), w.getJSONArray("late").longs())
        db.meta("weekSeen", "1"); assertTrue(org.currentWeek()!!.getBoolean("seen")); day = day.plusDays(6); assertNotNull(org.currentWeek()); day = day.plusDays(1); assertNull(org.currentWeek())
    }

    @Test fun brokenWeekIsTriedAgainNextDay() {
        (21..25).forEach { db.setState(db.addThought("$it", on("2026-12-$it")), "done") }; day = java.time.LocalDate.parse("2026-12-28")
        answers.addAll(listOf("bozuk", "{}")); org.week(); org.week(); assertEquals(2, asked); assertNull(org.currentWeek()); day = day.plusDays(1); answers += sum; org.week(); assertNotNull(org.currentWeek())
    }

    @Test fun questionIsAnsweredFromTheNotebookAndNotKept() {
        assertTrue(org.answer("Ne almalıydım?").first.startsWith("Henüz")); assertEquals(0, asked)
        val id = db.addThought("Anneme eldiven"); answers += raw("Eldiven al", "2099-01-02"); org.run(); val gone = db.addThought("silinen"); db.deleteThought(gone, true); db.about = "Öğrenciyim."
        answers += """{"cevap":" Eldiven. ","dayanak":[99,$gone,$id,$id]}"""; assertEquals("Eldiven." to listOf(id), org.answer("Ne almalıydım?"))
        val q = last!!; assertEquals("soru", q.name); assertEquals("Ne almalıydım?", q.input.getString("soru")); assertEquals(1, q.input.getJSONArray("dusunceler").length()); assertEquals("2099-01-02", q.input.getJSONArray("acik_isler").getJSONObject(0).getString("tarih")); assertEquals("Öğrenciyim.", q.input.getString("hakkinda"))
        assertEquals(1, db.thoughts().size); asked = 0
        answers.addAll(listOf("bozuk", """{"cevap":"","dayanak":[]}""")); assertTrue(runCatching { org.answer("x") }.exceptionOrNull() is AiProblem.Broken); assertEquals(2, asked)
        answers += AiProblem.Offline(); assertTrue(runCatching { org.answer("x") }.exceptionOrNull() is AiProblem.Offline)
    }

    @Test fun searchKeepsOnlyRealIds() { db.addThought("a"); answers += """{"idler":[5,1,1]}"""; assertEquals(listOf(1L), org.search("x")) }
}
