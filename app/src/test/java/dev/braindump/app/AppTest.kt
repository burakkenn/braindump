package dev.braindump.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.job.JobScheduler
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalTime
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class AppTest {
    private val app = RuntimeEnvironment.getApplication() as App
    private fun ask(n: String, vararg p: Pair<String, Any?>) = app.handle(n, JSONObject(p.toMap()))!!
    private val shown get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications

    @Test fun nextReminder() {
        val nine = LocalTime.of(9, 0)
        assertEquals("2026-12-23T09:00+03:00", Reminder.next(ZonedDateTime.parse("2026-12-23T08:59+03:00"), nine).toString())
        assertEquals("2026-12-24T09:00+03:00", Reminder.next(ZonedDateTime.parse("2026-12-23T09:00+03:00"), nine).toString())
    }

    @Test fun reminderListsOnlyTodaysOpenJobs() {
        Reminder.show(app, DAY); assertTrue(shown.isEmpty())
        app.db.apply(app.db.addThought("a"), answer(listOf(NewJob("bugünkü", "2026-12-23"), NewJob("biten", "2026-12-23"), NewJob("yarınki", "2026-12-24"))))
        val id = app.db.state(0).getJSONArray("jobs").objects().first { it.getString("text") == "biten" }.getLong("id"); app.db.jobDone(id, true)
        Reminder.show(app, DAY); assertEquals("bugünkü", shown.single().extras.getCharSequence("android.text").toString())
    }

    @Test fun reminderCanBeTurnedOff() {
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        assertEquals(1, alarms.scheduledAlarms.size); ask("remind", "time" to ""); assertEquals(0, alarms.scheduledAlarms.size)
        ask("remind", "time" to "08:30"); assertEquals(1, alarms.scheduledAlarms.size); assertTrue(runCatching { ask("remind", "time" to "99") }.isFailure)
    }

    @Test fun sentThoughtIsSavedAndWaitsForNetwork() {
        ask("draft", "text" to "yarım"); assertEquals("yarım", ask("state").getString("draft"))
        val id = ask("send", "text" to "  Merhaba\n<b>").getLong("id"); val s = ask("state")
        assertEquals("", s.getString("draft")); assertEquals(id, s.getJSONArray("thoughts").getJSONObject(0).getLong("id")); assertEquals("  Merhaba\n<b>", app.db.thoughts().single().text)
        assertTrue(runCatching { ask("send", "text" to " ") }.isFailure); assertNull(app.handle("yok", JSONObject()))
    }

    @Test fun readJobNeedsNetwork() { ReadJob.schedule(app); assertEquals(1, app.getSystemService(JobScheduler::class.java).allPendingJobs.size); ReadJob.cancel(app); assertEquals(0, app.getSystemService(JobScheduler::class.java).allPendingJobs.size) }

    @Test fun jobEditKeepsOnlyRealDates() {
        app.db.apply(app.db.addThought("a"), answer(listOf(NewJob("iş", null)))); val id = ask("state").getJSONArray("jobs").getJSONObject(0).getLong("id")
        fun due() = ask("state").getJSONArray("jobs").getJSONObject(0).opt("due")
        ask("jobSet", "id" to id, "text" to "yeni", "due" to "2027-01-05"); assertEquals("2027-01-05", due()); ask("jobSet", "id" to id, "text" to "yeni", "due" to null); assertEquals(JSONObject.NULL, due())
    }

    @Test fun screenOpensLeavesAndCloses() {
        org.robolectric.Robolectric.buildActivity(MainActivity::class.java).use { c ->
            val a = c.setup().get(); assertNotNull(app.listener)
            assertEquals("https://braindump.invalid/index.html", shadowOf((a.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup).getChildAt(0) as android.webkit.WebView).lastLoadedUrl)
            c.pause().stop(); assertNull(app.listener); c.start().resume(); assertNotNull(app.listener)
        }
    }

    private fun box(top: Int? = null) = org.robolectric.Robolectric.buildActivity(WriteActivity::class.java, android.content.Intent().apply { top?.let { sourceBounds = android.graphics.Rect(0, it, 100, it + 100) } })
    private fun android.app.Activity.edit() = findViewById<android.widget.EditText>(R.id.yazi)
    private val toast get() = org.robolectric.shadows.ShadowToast.getTextOfLatestToast()

    @Test fun boxSavesAndCloses() = box().use { c ->
        val a = c.setup().get(); val go = a.findViewById<android.view.View>(R.id.gonder); assertFalse(go.isEnabled)
        a.edit().setText("  "); assertFalse(go.isEnabled); a.edit().setText(" Yeni fikir\n"); go.performClick(); go.performClick()
        assertEquals("Yeni fikir", app.db.thoughts().single().text); assertEquals("", app.draft); assertTrue(a.isFinishing); assertEquals("Kaydettim, ChatGPT’ye bağlanınca okunacak", toast)
        assertNull(shadowOf(a).nextStartedActivity)
    }

    @Test fun boxKeepsUnsentText() {
        app.draft = "yarım"
        box().use { c -> val a = c.setup().get(); assertEquals("yarım", a.edit().text.toString()); a.edit().append(" kaldı"); a.findViewById<android.view.View>(R.id.zemin).performClick(); assertTrue(a.isFinishing) }
        assertEquals("yarım kaldı", ask("state").getString("draft")); assertTrue(app.db.thoughts().isEmpty())
        box().use { c -> val a = c.setup().get(); a.edit().setText("x".repeat(MAX_TEXT + 1)); a.findViewById<android.view.View>(R.id.gonder).performClick(); assertFalse(a.isFinishing); assertTrue(app.db.thoughts().isEmpty())
            a.findViewById<android.view.View>(R.id.ac).performClick(); val i = shadowOf(a).nextStartedActivity; assertEquals(MainActivity::class.java.name, i.component!!.className); assertEquals("yaz", i.getStringExtra("tab")) }
    }

    private fun share(text: String?, title: String? = null) = org.robolectric.Robolectric.buildActivity(ShareActivity::class.java, android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text).putExtra(android.content.Intent.EXTRA_SUBJECT, title))
    @Test fun sharedLinkIsSavedWithNoteAndDraftStays() {
        app.draft = "yarım"
        share("https://ornek.com/a", "Sabah sporu").use { c -> val a = c.setup().get(); assertEquals("", a.edit().text.toString()); assertEquals("Sabah sporu", a.findViewById<android.widget.TextView>(R.id.alinti_ust).text.toString())
            a.edit().setText("Bunu dene"); c.pause().stop(); assertFalse(a.isFinishing); c.start().resume(); a.findViewById<android.view.View>(R.id.zemin).performClick(); assertFalse(a.isFinishing); a.findViewById<android.view.View>(R.id.gonder).performClick(); assertTrue(a.isFinishing); assertNull(shadowOf(a).nextStartedActivity) }
        assertEquals("Bunu dene\n\nSabah sporu\nhttps://ornek.com/a", app.db.thoughts().single().text); assertEquals("yarım", app.draft)
        share("Seçili yazı").use { c -> val a = c.setup().get(); assertEquals(android.view.View.GONE, a.findViewById<android.view.View>(R.id.alinti_alt).visibility); a.findViewById<android.view.View>(R.id.gonder).performClick() }
        assertEquals("Seçili yazı", app.db.thoughts().first().text)
        share("x").use { c -> val a = c.setup().get(); a.findViewById<android.view.View>(R.id.ac).performClick(); assertTrue(a.isFinishing); assertNull(shadowOf(a).nextStartedActivity) }
        for ((title, body, saved) in listOf(Triple("Art", "Article about music", "Art\nArticle about music"), Triple("Haber", "Haber: https://a.b", "Haber: https://a.b"))) { share(body, title).use { c -> c.setup().get().findViewById<android.view.View>(R.id.gonder).performClick() }; val t = app.db.thoughts().maxBy { it.id }; assertEquals(saved, t.text); app.db.deleteThought(t.id, true) }
        share(null).use { c -> assertTrue(c.setup().get().isFinishing) }; assertEquals(2, app.db.thoughts().size)
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").setPackage(app.packageName); assertEquals(ShareActivity::class.java.name, app.packageManager.resolveActivity(i, 0)!!.activityInfo.name)
    }

    @Test fun halfWrittenReplyIsKeptUntilSent() {
        val id = app.db.addThought("a"); app.db.apply(id, answer()); ask("half", "id" to id, "text" to "yarım"); assertEquals("yarım", ask("state").getJSONObject("half").getString("$id"))
        ask("reply", "id" to id, "text" to "tam"); val s = ask("state"); assertEquals(0, s.getJSONObject("half").length()); assertEquals("tam", s.getJSONArray("talk").getJSONObject(0).getString("me")); assertTrue(s.isNull("week"))
    }

    @Test fun boxOpensWhereWidgetIsButStaysOnScreen() {
        fun y(top: Int) = box(top).use { c -> val a = c.setup().visible().get(); val k = a.findViewById<android.view.View>(R.id.kart); assertTrue(k.height > 0); k.translationY to (k.rootView.height - k.height) }
        assertEquals(60f, y(60).first); val (y, max) = y(5000); assertTrue("$y $max", y > 60f && y <= max)
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun widgetCountsOpenThings() {
        val id = app.db.addThought("a"); app.db.addThought("b"); app.db.apply(id, answer(listOf(NewJob("bir", null), NewJob("iki", null))))
        app.db.jobDone(app.db.state(0).getJSONArray("jobs").getJSONObject(0).getLong("id"), true); app.db.deleteThought(app.db.addThought("c"), true)
        assertEquals(listOf(1, 0, 2), app.db.counts())
        val v = Widget.view(app, true).apply(app, android.widget.FrameLayout(app))
        assertEquals("Yapılacaklar, 1", v.findViewById<android.view.View>(R.id.`is`).contentDescription)
        app.draft = "gizli yazı"; assertEquals("Yarım yazın var Yazmak için dokun", Widget.view(app, false).apply(app, android.widget.FrameLayout(app)).findViewById<android.view.View>(R.id.yaz).contentDescription)
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun widgetTapsGoToTheRightPlace() {
        val v = Widget.view(app, true).apply(app, android.widget.FrameLayout(app))
        for ((id, tab) in listOf(R.id.yaz to null, R.id.`is` to "is", R.id.on to "on", R.id.du to "du")) {
            v.findViewById<android.view.View>(id).performClick(); val i = shadowOf(app).nextStartedActivity
            assertEquals((if (tab == null) WriteActivity::class.java else MainActivity::class.java).name, i.component!!.className); assertEquals(tab, i.getStringExtra("tab"))
        }
    }

    @Test fun readsRightAwayAfterBox() { ReadJob.now(app); val j = app.getSystemService(JobScheduler::class.java).allPendingJobs.single(); assertTrue(j.isExpedited); ReadJob.cancel(app); assertEquals(1, app.getSystemService(JobScheduler::class.java).allPendingJobs.size) }

    /** Gerçek çizimi app/build/gorunum içine kaydeder; widget seçicideki resim de buradan alınır. */
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) @org.robolectric.annotation.Config(qualifiers = "w412dp-h860dp-xxhdpi")
    @Test fun drawsWidgetAndBox() {
        repeat(3) { app.db.addThought("d$it") }; app.db.apply(app.db.addThought("a"), answer((1..4).map { NewJob("iş $it", null) }))
        val out = java.io.File("build/gorunum").apply { mkdirs() }
        fun draw(v: android.view.View, name: String) { val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); java.io.File(out, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        fun widget(big: Boolean, w: Int, h: Int, name: String) {
            val v = Widget.view(app, big).apply(app, android.widget.FrameLayout(app)); val m = android.view.View.MeasureSpec.EXACTLY
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w * 3, m), android.view.View.MeasureSpec.makeMeasureSpec(h * 3, m)); v.layout(0, 0, w * 3, h * 3); draw(v, name)
            if (big) { val n = v.findViewById<android.view.View>(R.id.is_n); val l = v.findViewById<android.view.View>(R.id.is_ad); assertEquals("ortalı", n.top.toFloat(), ((n.parent as android.view.View).height - l.bottom).toFloat(), 4f) }
            for (id in if (big) listOf(R.id.is_n, R.id.is_ad, R.id.on_ad, R.id.du_ad, R.id.soru) else listOf(R.id.soru)) { val x = v.findViewById<android.widget.ImageView>(id); val p = x.parent as android.view.View
                assertTrue("$name ${x.left} ${x.right}/${p.width} ${x.top} ${x.bottom}/${p.height}", x.width > 0 && x.top >= 0 && x.bottom <= p.height && x.right <= p.width); assertTrue("$name yazı küçüldü ${x.width}/${x.drawable.intrinsicWidth}", x.width >= x.drawable.intrinsicWidth * .85) }
        }
        widget(true, 360, 190, "buyuk"); widget(true, 300, 150, "buyuk-dar"); widget(false, 360, 76, "kucuk"); app.draft = "x"; widget(false, 250, 56, "kucuk-dar"); app.draft = "Cumaya kadar spor salonunun fiyatını sorayım"
        box(420).use { c -> val a = c.setup().visible().get(); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1)); draw(a.findViewById(R.id.kart), "kutu") }
        share("https://ornek.com/sabah-sporu", "Sabah sporu yapanlar güne nasıl başlıyor?").use { c -> val a = c.setup().visible().get(); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1)); draw(a.findViewById(R.id.kart), "paylas") }
    }
}
