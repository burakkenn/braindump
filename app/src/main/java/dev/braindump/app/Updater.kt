package dev.braindump.app

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Yayınlanmış bir sürüm. sha256: dosyanın özeti, GitHub vermediyse boş. */
data class Release(val version: String, val url: String, val sha256: String)

interface Releases { fun latest(): Release?; fun download(r: Release, to: File) }

/** Sürümler depodaki "Releases" sayfasından gelir. İstekte kişiye ait hiçbir şey yoktur. */
object GitHub : Releases {
    private const val REPO = "burakkenn/braindump"
    private const val FILE = "BrainDump.apk"
    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 20_000; readTimeout = 60_000; setRequestProperty("User-Agent", "BrainDump") }
        .also { if (it.responseCode != 200) throw IOException("Hata ${it.responseCode}") }

    fun parse(o: JSONObject): Release? {
        val v = Regex("v(\\d+(\\.\\d+)+)").matchEntire(o.getString("tag_name"))?.groupValues?.get(1) ?: return null
        val a = o.getJSONArray("assets").objects().firstOrNull { it.getString("name") == FILE } ?: return null
        return Release(v, "https://github.com/$REPO/releases/download/v$v/$FILE", a.optString("digest").takeIf { it.startsWith("sha256:") }?.substring(7).orEmpty())
    }

    override fun latest() = parse(JSONObject(open("https://api.github.com/repos/$REPO/releases/latest").inputStream.bufferedReader().use { it.readText() }))
    override fun download(r: Release, to: File) { open(r.url).inputStream.use { i -> to.outputStream().use { i.copyTo(it) } } }
}

fun newer(a: String, b: String): Boolean {
    fun parts(s: String) = s.split('.').map { it.toIntOrNull() ?: 0 }
    val x = parts(a); val y = parts(b)
    for (i in 0 until maxOf(x.size, y.size)) (x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }).let { if (it != 0) return it > 0 }
    return false
}

/**
 * Yeni sürümü bulur, indirir ve kurar. İmzası farklı ya da daha eski bir paketi Android zaten kurmaz.
 * Uygulama ekrandayken kendiliğinden kurulmaz, çünkü kurulum uygulamayı kapatır.
 */
class Updater(private val app: App, private val source: Releases = GitHub, private val code: (File) -> Long = { f -> app.packageManager.getPackageArchiveInfo(f.path, 0)?.longVersionCode ?: 0 }, private val now: () -> Long = System::currentTimeMillis) {
    private val prefs = app.getSharedPreferences("guncelleme", Context.MODE_PRIVATE)
    private val installer get() = app.packageManager.packageInstaller
    val current: String = app.packageManager.getPackageInfo(app.packageName, 0).versionName!!
    @Volatile private var working = false
    @Volatile private var error = ""

    private val found: Release? get() = prefs.getString("version", null)?.takeIf { newer(it, current) }?.let { Release(it, prefs.getString("url", "")!!, prefs.getString("sha", "")!!) }
    val allowed get() = app.packageManager.canRequestPackageInstalls()

    /** Kullanıcı düğmeye bastı ve izin ekranına gitti; dönünce kurulum sürer. Android izin verilince uygulamayı kapatabildiği için kayıtlı. */
    var asked: Boolean
        get() = now() - prefs.getLong("asked", 0) in 0..10 * 60_000L
        set(v) { prefs.edit().putLong("asked", if (v) now() else 0).apply() }

    fun state(o: JSONObject): JSONObject = o.put("version", current).put("latest", prefs.getLong("ok", 0) > 0).put("update", found?.version ?: "").put("updating", working).put("updateError", error)

    /** Yeni sürüm var mı? gap: son bakıştan beri en az bu kadar geçmediyse bakmaz. */
    @Synchronized fun check(gap: Long) {
        if (now() - prefs.getLong("ok", 0) in 0 until gap) return
        val r = runCatching { source.latest() }.getOrElse { return }
        prefs.edit().putLong("ok", now()).apply { if (r != null) putString("version", r.version).putString("url", r.url).putString("sha", r.sha256) }.apply()
        app.tell("update")
    }

    /** Kendiliğinden kurulum bu sürüm için hâlâ denenebilir mi? */
    val canAuto get() = found.let { it != null && allowed && prefs.getString("tried", "") != it.version }

    /** Sormadan kurmayı sürüm başına bir kez dener; olmazsa Ayarlar'daki düğme kalır. Uygulama kullanılıyorsa false. */
    @Synchronized fun auto(): Boolean {
        if (!canAuto) return true
        if (app.inUse) return false
        return install(false)
    }

    /** İndirip kurulumu başlatır. Kurulum başarılıysa Android uygulamayı kapatır, sonrası çalışmaz. */
    @Synchronized fun install(byUser: Boolean): Boolean {
        val r = found ?: return true
        working = true; error = ""; app.tell("update")
        try {
            val f = File(app.cacheDir, "guncelleme.apk")
            if (r.sha256.isEmpty() || !f.exists() || sha(f) != r.sha256) { source.download(r, f); if (r.sha256.isNotEmpty() && sha(f) != r.sha256) { f.delete(); throw IOException("eksik indi") } }
            if (!byUser && app.inUse) { over(""); return false }
            if (!byUser) prefs.edit().putString("tried", r.version).commit() // uygulama birazdan kapanabilir, hemen yazılmalı
            check(code(f) > app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode) { "paket yeni değil" }
            for (s in installer.mySessions) runCatching { installer.abandonSession(s.sessionId) }
            val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName); setSize(f.length()); setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            })
            installer.openSession(id).use { s ->
                s.openWrite("BrainDump", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
                // Kopyalarken yazmaya başlanmış olabilir; kapatmadan hemen önce son kez bakılır.
                if (if (byUser) app.unsaved else app.inUse) {
                    s.abandon(); if (!byUser) prefs.edit().remove("tried").commit()
                    over(if (byUser) "Kaydetmediğin bir yazı var. Kaydedip yeniden dene." else ""); return byUser
                }
                s.commit(PendingIntent.getBroadcast(app, 20, Intent(app, UpdateReceiver::class.java).putExtra("user", byUser), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
            }
        } catch (e: Exception) { over(if (byUser) (if (e is IOException) "İndiremedim. İnternetine bakıp yeniden dene." else "Kurulamadı, yeniden dene.") else "") }
        return true
    }

    private fun over(e: String) { working = false; error = e; app.tell("update") }

    /** Android'in kurulum hakkındaki haberi. */
    fun result(i: Intent) {
        val user = i.getBooleanExtra("user", false)
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val ask = i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                if (user && app.inUse && ask != null) { over(""); runCatching { app.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                else { runCatching { installer.abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) }; over("") }
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> over("")
            else -> over(if (user) "Kurulamadı, yeniden dene." else "")
        }
    }

    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").let { d -> f.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }; d.digest().joinToString("") { "%02x".format(it) } }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = (c.applicationContext as App).updater.result(i)
}

/** Günde iki kez yeni sürüme bakar, varsa uygulama kullanılmıyorken kurar. */
class UpdateJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        val app = application as App
        Thread { val done = runCatching { app.updater.check(60 * 60_000); app.updater.auto() }.getOrDefault(true); jobFinished(p, !done) }.start()
        return true
    }
    override fun onStopJob(p: JobParameters) = true

    companion object {
        const val ID = 3
        private const val SOON = 4
        private fun job(c: Context, id: Int) = JobInfo.Builder(id, ComponentName(c, UpdateJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
        private fun jobs(c: Context) = c.getSystemService(JobScheduler::class.java)
        fun arm(c: Context) { if (jobs(c).getPendingJob(ID) == null) jobs(c).schedule(job(c, ID).setPeriodic(12 * 60 * 60_000L).build()) }
        /** Uygulama açıkken yeni sürüm bulunduysa kapandıktan sonra kurulsun. */
        fun soon(c: Context) { jobs(c).schedule(job(c, SOON).setMinimumLatency(10 * 60_000).build()) }
    }
}
