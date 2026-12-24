package dev.braindump.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowInsets
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.window.OnBackInvokedDispatcher
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.time.LocalDate

/** Ekranı gösterir. Sayfa uygulamanın içinden gelir; bu görünüm internete hiç çıkmaz. */
class MainActivity : Activity() {
    private val app get() = application as App
    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private var leftAt = 0L
    private var ready = false
    private var insets = JSONObject().put("top", 0).put("bottom", 0)
    private var startTab: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.setDecorFitsSystemWindows(false)
        startTab = intent.getStringExtra("tab")
        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0b2229"))
            overScrollMode = WebView.OVER_SCROLL_NEVER
            settings.apply { javaScriptEnabled = true; allowFileAccess = false; allowContentAccess = false; textZoom = 100; setSupportZoom(false) }
            webViewClient = Local()
            addJavascriptInterface(Bridge(), "Native")
        }
        root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0b2229")); addView(web) }
        root.setOnApplyWindowInsetsListener { v, i ->
            val bars = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); val ime = i.getInsets(WindowInsets.Type.ime()).bottom
            v.setPadding(bars.left, 0, bars.right, ime) // klavye açılınca sayfa kısalır
            val d = resources.displayMetrics.density
            insets = JSONObject().put("top", (bars.top / d).toDouble()).put("bottom", if (ime > 0) 0.0 else (bars.bottom / d).toDouble())
            js("insets", insets)
            WindowInsets.CONSUMED
        }
        setContentView(root)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
            if (!ready) finish() else web.evaluateJavascript("onBack()") { if (it != "true") moveTaskToBack(true) }
        }
        web.loadUrl("$HOME/index.html")
    }

    override fun onStart() {
        super.onStart()
        app.listener = { n, o -> runOnUiThread { js(n, o); if (n == "changed") askNotify() } }
        val away = leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 5 * 60_000
        js(if (away) "fresh" else "changed", JSONObject())
        app.searchResult?.let { js("search", it) }; app.askResult?.let { js("answer", it) }
        app.opened()
    }

    override fun onStop() { leftAt = SystemClock.elapsedRealtime(); app.listener = null; app.refreshWidget(); super.onStop() }
    override fun onDestroy() { ready = false; app.dirty = false; root.removeView(web); web.destroy(); super.onDestroy() }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        i.getStringExtra("tab")?.let { startTab = it } // onResume açar; "fresh" haberi sekmeyi geri almasın
    }

    private fun openTab() { val t = startTab ?: return; if (ready) { startTab = null; if (t in TABS) js("tab", JSONObject().put("tab", t).put("write", t == "yaz")) } }
    private fun js(name: String, o: JSONObject) { if (ready) web.evaluateJavascript("onNative(${JSONObject.quote(name)},$o)", null) }
    private fun toast(text: String) = app.tell("toast", JSONObject().put("text", text))

    /** Bildirim izni ilk tarihli iş oluşunca bir kez istenir. */
    private fun askNotify(force: Boolean = false) {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        if (!force && (app.askedNotify || app.remind.isEmpty() || app.db.openDated() == 0)) return
        app.askedNotify = true
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 3)
    }

    private inner class Local : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = true
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse {
            val name = r.url.lastPathSegment
            val type = if (r.url.toString() == "$HOME/$name") TYPES[name] else null
            return if (type == null) WebResourceResponse("text/plain", "utf-8", 404, "Yok", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            else WebResourceResponse(type, "utf-8", assets.open("ui/$name"))
        }
        override fun onPageFinished(v: WebView, url: String) { ready = true; js("insets", insets); js("changed", JSONObject()); openTab(); deliverLogin() }
        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { ready = false; recreate(); return true }
    }

    private inner class Bridge {
        @JavascriptInterface fun call(name: String, json: String): String = try {
            val o = JSONObject(json)
            (app.handle(name, o) ?: screen(name, o)).toString()
        } catch (e: Exception) { JSONObject().put("error", e.javaClass.simpleName).toString() }
    }

    private fun screen(name: String, o: JSONObject): JSONObject {
        when (name) {
            "login" -> login()
            "loginPaste" -> return JSONObject().put("ok", app.auth.paste(o.getString("url"), ::loggedIn))
            "loginCancel" -> { app.auth.cancel(); stopService(Intent(this, LoginService::class.java)) }
            "logout" -> Thread { val ok = runCatching { app.auth.logout() }.isSuccess; app.tell("changed"); toast(if (ok) "Bağlantı kesildi" else "Bağlantı tam kesilemedi, yeniden dene") }.start()
            "backup" -> pick(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE, "braindump-yedek-${LocalDate.now()}.json"), BACKUP)
            "restore" -> pick(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), RESTORE)
            "update" -> runOnUiThread { update() }
            "notify" -> runOnUiThread { askNotify(true) }
            else -> throw IllegalArgumentException(name)
        }
        return JSONObject()
    }

    /** İlk seferde Android "bu kaynağa izin ver" ekranını ister; dönünce kurulum kendiliğinden sürer. */
    private fun update() {
        if (app.updater.allowed) { app.updater.asked = false; Thread { app.updater.install(true) }.start(); return }
        app.updater.asked = true
        try { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (e: Exception) { app.updater.asked = false; toast("İzin ekranı açılamadı") }
    }

    private fun login() {
        val url = app.auth.begin(::loggedIn)
        runOnUiThread {
            try {
                startService(Intent(this, LoginService::class.java))
                // Tarayıcı sekmesini uygulamanın üstünde açar.
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) }))
            } catch (e: Exception) { app.auth.cancel(); loggedIn("Tarayıcı açılamadı.") }
        }
    }

    private fun loggedIn(error: String?) {
        stopService(Intent(this, LoginService::class.java))
        app.loginResult = error ?: ""
        if (error == null) app.readSoon()
        runOnUiThread { deliverLogin() }
    }

    /** Sonuç tarayıcı öndeyken gelir; ekran geri gelince gösterilir. */
    private fun deliverLogin() {
        if (app.listener == null || !ready) return
        val r = app.loginResult ?: return
        app.loginResult = null
        js("login", JSONObject().put("error", r))
    }

    override fun onResume() { super.onResume(); openTab(); deliverLogin(); if (app.updater.asked) { if (app.updater.allowed) update() else app.updater.asked = false } }

    @Suppress("DEPRECATION")
    private fun pick(i: Intent, code: Int) = runOnUiThread {
        try { startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code) } catch (e: Exception) { toast("Dosya ekranı açılamadı") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        val uri = data?.data ?: return
        if (result != RESULT_OK) return
        Thread {
            val text = try {
                if (code == BACKUP) {
                    val bytes = app.db.export().toString(1).toByteArray()
                    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                    app.backupAt = System.currentTimeMillis()
                    "Yedek kaydedildi"
                } else {
                    val n = app.db.import(JSONObject(contentResolver.openInputStream(uri)!!.use { s -> s.readNBytes(MAX_FILE + 1).also { require(it.size <= MAX_FILE) } }.decodeToString()))
                    app.readSoon()
                    if (n == 0) "Bu yedekteki her şey zaten var" else "$n kayıt geri geldi"
                }
            } catch (e: Throwable) { if (code == BACKUP) "Yedek kaydedilemedi, yeniden dene" else "Bu dosya bir BrainDump yedeği değil" }
            runOnUiThread { if (ready) js("toast", JSONObject().put("text", text)) }
        }.start()
    }

    companion object {
        private const val HOME = "https://braindump.invalid" // hiç var olmayan bir adres; her istek yukarıda karşılanır
        private val TYPES = mapOf("index.html" to "text/html", "app.css" to "text/css", "app.js" to "text/javascript", "outfit.ttf" to "font/ttf")
        private val TABS = setOf("yaz", "is", "on", "du")
        private const val MAX_FILE = 30 * 1024 * 1024
        private const val BACKUP = 1
        private const val RESTORE = 2
    }
}
