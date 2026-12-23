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
}
