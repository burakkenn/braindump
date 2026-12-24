package dev.braindump.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
private fun opener(c: Context, tab: String?) = PendingIntent.getActivity(c, if (tab == null) 0 else 1,
    Intent(c, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab", tab), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

/** Uygulama kapalıyken, internet gelince bekleyen düşünceleri okutur. */
class ReadJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        (application as App).read { r -> jobFinished(p, p.jobId == ID && (r == null || r == Outcome.OFFLINE || r == Outcome.QUOTA)) }
        return true
    }

    override fun onStopJob(p: JobParameters) = true

    companion object {
        private const val ID = 1
        private const val NOW = 2
        private fun jobs(c: Context) = c.getSystemService(JobScheduler::class.java)
        fun schedule(c: Context) {
            jobs(c).schedule(JobInfo.Builder(ID, ComponentName(c, ReadJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(60_000).setBackoffCriteria(10 * 60_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).setPersisted(true).build())
        }
        /** Widget'tan yazılınca uygulama ekranda değildir; Android okuma bitmeden dondurmasın diye hemen başlayan iş. Yarım kalırsa yukarıdaki sürdürür. */
        fun now(c: Context) { jobs(c).schedule(JobInfo.Builder(NOW, ComponentName(c, ReadJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExpedited(true).build()) }
        fun cancel(c: Context) = jobs(c).cancel(ID)
    }
}

/** Her işi kendi saatinde bildirir. Tek bir alarm hep sıradaki haber için kuruludur. */
object Reminder {
    fun time(s: String): LocalTime? = runCatching { LocalTime.parse(s) }.getOrNull()
    fun next(now: ZonedDateTime, t: LocalTime): ZonedDateTime = now.with(t).let { if (it.isAfter(now)) it else now.plusDays(1).with(t) }

    /** İşin haber anı; haber verilmeyecekse null. usual: saati seçilmeyen işlerin saati. */
    fun event(j: DatedJob, usual: LocalTime?, zone: ZoneId = ZoneId.systemDefault()): Long? =
        j.snooze ?: (if (j.remind == null) usual else time(j.remind))?.let { LocalDate.parse(j.due).atTime(it).atZone(zone).toInstant().toEpochMilli() }

    /** Sıradaki alarmı kurar; biten, silinen, ertelenen ya da haberi kapatılan işin duran bildirimini kaldırır. */
    @Synchronized fun arm(c: App) {
        val usual = time(c.remind); val jobs = c.db.dated(); val coming = jobs.mapNotNull { j -> event(j, usual)?.takeIf { it > j.told }?.let { j.id to it } }.toMap()
        val live = jobs.filter { event(it, usual) != null }.map { it.id.toInt() }.toSet() - coming.keys.map { it.toInt() }.toSet()
        manager(c).activeNotifications.filter { it.tag == TAG && it.id !in live }.forEach { manager(c).cancel(TAG, it.id) }
        val alarms = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, 0, Intent(c, ReminderReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE)
        val daily = usual?.let { next(ZonedDateTime.now(), it).toInstant().toEpochMilli() } // haftalık özet için her gün bir kez uyanır
        val at = (coming.values + listOfNotNull(daily)).minOrNull()
        if (at == null) alarms.cancel(pi)
        else if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Saati gelen ve henüz haber verilmeyen işler. Telefon kapalıyken kaçanlar da açılınca gelir. */
    @Synchronized fun show(c: App, now: Long = System.currentTimeMillis()) {
        val usual = time(c.remind); val today = Prompt.dayOf(now).toString()
        for (j in c.db.dated()) {
            val e = event(j, usual) ?: continue
            if (e > now || e <= j.told) continue
            manager(c).deleteNotificationChannel("sabah")
            manager(c).createNotificationChannel(NotificationChannel(TAG, "İş hatırlatmaları", NotificationManager.IMPORTANCE_HIGH))
            fun button(name: String, action: String) = Notification.Action.Builder(null, name, PendingIntent.getBroadcast(c, 0,
                Intent(c, ReminderReceiver::class.java).setAction(action).setData(Uri.parse("is:${j.id}")), PendingIntent.FLAG_IMMUTABLE)).build()
            manager(c).notify(TAG, j.id.toInt(), Notification.Builder(c, TAG).setSmallIcon(R.drawable.ic_bildirim).setColor(0xFF1F7378.toInt())
                .setContentTitle(j.text).setContentText(if (j.due < today) "Günü geçmişti" else "Bugün için yazmıştın").setWhen(e).setShowWhen(true)
                .setContentIntent(opener(c, "is")).setAutoCancel(true)
                .addAction(button("Bitti", DONE)).addAction(button("1 saat sonra", LATER)).addAction(button("Yarın", TOMORROW)).build())
            c.db.told(j.id, now)
        }
    }

    /** Bildirimdeki düğmeler. İş bu arada bittiyse ya da silindiyse yalnızca bildirim kalkar. */
    fun act(c: App, action: String, id: Long, now: Long = System.currentTimeMillis()) {
        val j = c.db.dated().firstOrNull { it.id == id }
        if (j != null) when (action) {
            DONE -> c.db.jobDone(id, true, now)
            LATER -> c.db.snooze(id, now + 60 * 60_000)
            TOMORROW -> { c.db.setJob(id, j.text, Prompt.dayOf(now).plusDays(1).toString(), now); if (j.remind == null) c.db.setRemind(id, c.remind.ifEmpty { "09:00" }, now) }
        }
        manager(c).cancel(TAG, id.toInt())
        c.tell("changed")
    }

    private const val TAG = "is"
    const val ACTION = "dev.braindump.app.HABER"
    const val DONE = "dev.braindump.app.BITTI"
    const val LATER = "dev.braindump.app.SONRA"
    const val TOMORROW = "dev.braindump.app.YARIN"
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as App
        val r = goAsync() // kayıtlar meşgulse ana iş parçacığı beklemesin
        if (i.action == Reminder.ACTION && LocalDate.now().dayOfWeek == java.time.DayOfWeek.MONDAY && app.auth.signedIn) runCatching { ReadJob.now(app) } // haftalık özet uygulama açılmadan hazır olsun
        Thread {
            try {
                val id = i.data?.schemeSpecificPart?.toLongOrNull()
                if (id != null && i.action in setOf(Reminder.DONE, Reminder.LATER, Reminder.TOMORROW)) Reminder.act(app, i.action!!, id)
                else try { Reminder.show(app) } finally { Reminder.arm(app) }
            } finally { r?.finish() }
        }.start()
    }
}

/** Tarayıcı öndeyken Android'in girişi bekleyen uygulamayı dondurmasını önler. İşi Auth yapar. */
class LoginService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        manager(this).createNotificationChannel(NotificationChannel("giris", "Giriş", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, Notification.Builder(this, "giris").setSmallIcon(R.drawable.ic_bildirim).setContentTitle("ChatGPT girişi bekleniyor").setContentIntent(opener(this, null)).build())
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int) = stopSelf()
}
