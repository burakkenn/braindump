package dev.braindump.app

import android.content.Intent
import android.content.pm.PackageInstaller
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class UpdateTest {
    private val app = RuntimeEnvironment.getApplication() as App
    private val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad" // "abc"
    private var next: Release? = Release("99.0", "u", sha)
    private var body: String? = "abc"
    private var asked = 0; private var loads = 0; private var time = 1_000_000_000L
    private var apk = 1_000L; private var onSize = {}
    private val up = Updater(app, object : Releases {
        override fun latest(): Release? { asked++; if (body == null) throw IOException(); return next }
        override fun download(r: Release, to: File) { loads++; onSize(); to.writeText(body ?: throw IOException()) }
    }, { apk }) { time }
    private val sessions get() = app.packageManager.packageInstaller.mySessions
    private fun st() = up.state(JSONObject())
    private fun allow() = shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
    private fun news(status: Int, user: Boolean, ask: Intent? = null) = up.result(Intent().putExtra(PackageInstaller.EXTRA_STATUS, status).putExtra("user", user).putExtra(Intent.EXTRA_INTENT, ask).putExtra(PackageInstaller.EXTRA_SESSION_ID, sessions.firstOrNull()?.sessionId ?: -1))

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(newer("1.10", "1.9")); assertTrue(newer("2.0", "1.9.9")); assertTrue(newer("1.4.1", "1.4")); assertFalse(newer("1.4", "1.4")); assertFalse(newer("1.4.0", "1.4")); assertFalse(newer("1.3", "1.4"))
    }

    @Test fun readsRelease() {
        fun o(tag: String, name: String) = JSONObject("""{"tag_name":"$tag","assets":[{"name":"$name","digest":"sha256:$sha","browser_download_url":"https://kotu.com/x"}]}""")
        assertEquals(Release("1.5", "https://github.com/burakkenn/braindump/releases/download/v1.5/BrainDump.apk", sha), GitHub.parse(o("v1.5", "BrainDump.apk"))); assertNull(GitHub.parse(o("v1.5", "x.apk"))); assertNull(GitHub.parse(o("deneme", "BrainDump.apk")))
    }

    @Test fun checksOnceInAWhileAndIgnoresOldRelease() {
        body = null; up.check(1000); assertFalse(st().getBoolean("latest")); body = "abc"; next = Release("0.1", "u", ""); up.check(1000); up.check(1000); assertEquals(2, asked); assertEquals("", st().getString("update")); assertTrue(st().getBoolean("latest"))
        time += 2000; next = Release("99.0", "u", sha); up.check(1000); assertEquals("99.0", st().getString("update"))
    }

    @Test fun installsByItselfOnlyWhenAllowedAndNotInUse() {
        shadowOf(app.packageManager).setCanRequestPackageInstalls(false); up.check(0); assertTrue(up.auto()); assertEquals(0, loads); allow()
        Robolectric.buildActivity(WriteActivity::class.java).use { it.setup(); assertFalse(up.auto()); assertEquals(0, loads) }
        assertTrue(up.auto()); assertEquals(1, loads); assertEquals(1, sessions.size); assertTrue(st().getBoolean("updating"))
        news(PackageInstaller.STATUS_PENDING_USER_ACTION, false, Intent("onay")); assertNull(shadowOf(app).nextStartedActivity); assertFalse(st().getBoolean("updating")); assertEquals("99.0", st().getString("update")); assertFalse(up.canAuto)
        up.auto(); assertEquals(1, loads)
    }

    @Test fun buttonAsksAndReportsProblems() {
        allow(); up.check(0); body = "bozuk"; up.install(true); assertEquals("İndiremedim. İnternetine bakıp yeniden dene.", st().getString("updateError")); assertFalse(st().getBoolean("updating")); assertEquals(0, sessions.size)
        body = "abc"; up.install(true); assertEquals("", st().getString("updateError")); up.install(true); assertEquals(1, sessions.size); assertEquals(2, loads)
        Robolectric.buildActivity(WriteActivity::class.java).use { it.setup(); news(PackageInstaller.STATUS_PENDING_USER_ACTION, true, Intent("onay")); assertEquals("onay", shadowOf(app).nextStartedActivity.action) }
        news(PackageInstaller.STATUS_FAILURE_ABORTED, true); assertEquals("", st().getString("updateError")); news(PackageInstaller.STATUS_FAILURE_STORAGE, true); assertEquals("Kurulamadı, yeniden dene.", st().getString("updateError"))
    }

    @Test fun neverClosesOverUnsavedText() {
        allow(); up.check(0); app.dirty = true; assertFalse(up.auto()); up.install(true); assertEquals("Kaydetmediğin bir yazı var. Kaydedip yeniden dene.", st().getString("updateError")); assertEquals(0, sessions.size); app.dirty = false
        val share = Robolectric.buildActivity(ShareActivity::class.java, Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "x")).setup(); share.pause().stop(); assertFalse(up.auto()); share.destroy(); assertFalse(app.unsaved)
        File(app.cacheDir, "guncelleme.apk").delete(); onSize = { app.dirty = true }; assertFalse(up.auto()); assertTrue(up.canAuto); app.dirty = false; onSize = {}; assertTrue(up.auto()); assertEquals(1, sessions.size)
    }

    @Test fun mislabeledPackageIsNotInstalledAgainAndAgain() {
        allow(); up.check(0); apk = 1; assertTrue(up.auto()); assertFalse(up.canAuto); assertEquals(0, sessions.size); up.install(true); assertEquals("Kurulamadı, yeniden dene.", st().getString("updateError"))
    }

    @Test fun returningFromPermissionScreenContinuesOrGivesUp() {
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            shadowOf(app.packageManager).setCanRequestPackageInstalls(false); c.setup(); app.updater.asked = true; c.pause().resume(); assertFalse(app.updater.asked)
            app.updater.asked = true; allow(); c.pause().resume(); assertFalse(app.updater.asked)
        }
    }
}
