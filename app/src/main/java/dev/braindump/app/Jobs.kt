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
import android.os.IBinder
import java.time.LocalDate
import java.time.LocalTime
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

/** Tarihi gelen işleri sabah bildirir. */
object Reminder {
    fun time(s: String): LocalTime? = runCatching { LocalTime.parse(s) }.getOrNull()
    fun next(now: ZonedDateTime, t: LocalTime): ZonedDateTime = now.with(t).let { if (it.isAfter(now)) it else now.plusDays(1).with(t) }

    fun arm(c: App) {
        val alarms = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, 0, Intent(c, ReminderReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE)
        val t = time(c.remind)
        if (t == null) alarms.cancel(pi)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(ZonedDateTime.now(), t).toInstant().toEpochMilli(), pi)
    }

    fun show(c: App, today: LocalDate = LocalDate.now()) {
        val jobs = c.db.jobsDue(today.toString())
        if (jobs.isEmpty()) return
        manager(c).createNotificationChannel(NotificationChannel("sabah", "Sabah hatırlatması", NotificationManager.IMPORTANCE_DEFAULT))
        manager(c).notify(2, Notification.Builder(c, "sabah").setSmallIcon(R.drawable.ic_bildirim).setColor(0xFF1F7378.toInt())
            .setContentTitle(if (jobs.size == 1) "Bugün yapılacak" else "Bugün ${jobs.size} işin var").setContentText(jobs.joinToString(", "))
            .setStyle(Notification.BigTextStyle().bigText(jobs.joinToString("\n") { "• $it" })).setContentIntent(opener(c, "is")).setAutoCancel(true).build())
    }

    const val ACTION = "dev.braindump.app.SABAH"
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as App
        Reminder.arm(app)
        if (i.action != Reminder.ACTION) return
        val r = goAsync() // kayıtlar meşgulse ana iş parçacığı beklemesin
        if (LocalDate.now().dayOfWeek == java.time.DayOfWeek.MONDAY && app.auth.signedIn) runCatching { ReadJob.now(app) } // haftalık özet uygulama açılmadan hazır olsun
        Thread { try { Reminder.show(app) } finally { r?.finish() } }.start()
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
