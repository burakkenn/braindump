package dev.braindump.app

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.RemoteViews
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import kotlin.math.ceil

private val fonts = java.util.concurrent.ConcurrentHashMap<Int, Typeface>()
fun outfit(c: Context, weight: Int): Typeface = fonts.getOrPut(weight) { Typeface.Builder(c.assets, "ui/outfit.ttf").setFontVariationSettings("'wght' $weight").setWeight(weight).build() }

/** Ana ekran widget'ı: yazma satırı ve üç sayı. Düşüncelerin yazısı burada hiç görünmez. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        val r = goAsync()
        Thread { try { refresh(c.applicationContext as App) } finally { r?.finish() } }.start()
    }

    companion object {
        /** Sayılar kilit içinde okunur; aynı anda iki yenileme olursa eski sayı üste yazılmaz. */
        @Synchronized fun refresh(app: App) {
            runCatching {
                val m = AppWidgetManager.getInstance(app); val me = ComponentName(app, Widget::class.java)
                if (m.getAppWidgetIds(me).isNotEmpty()) m.updateAppWidget(me, RemoteViews(mapOf(SizeF(200f, 40f) to view(app, false), SizeF(200f, 140f) to view(app, true))))
            }
        }

        fun view(app: App, big: Boolean) = RemoteViews(app.packageName, if (big) R.layout.widget_buyuk else R.layout.widget_kucuk).apply {
            val ask = if (app.draft.isBlank()) "Aklında ne var?" else "Yarım yazın var"
            setImageViewBitmap(R.id.soru, word(app, ask, 22f, 500, 0xFFFFFFFF.toInt()))
            setContentDescription(R.id.yaz, "$ask Yazmak için dokun")
            // Değiştirilebilir olması, ana ekranın widget'ın yerini bildirebilmesi için; hedef sabit.
            setOnClickPendingIntent(R.id.yaz, PendingIntent.getActivity(app, 10, Intent(app, WriteActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            if (big) app.db.counts().zip(TILES).forEachIndexed { i, (n, t) ->
                setImageViewBitmap(t.number, word(app, "$n", 34f, 600, t.color, tight = true)); setImageViewBitmap(t.label, word(app, t.name, 14f, 500, 0xFFFFFFFF.toInt()))
                setContentDescription(t.box, "${t.name}, $n")
                setOnClickPendingIntent(t.box, PendingIntent.getActivity(app, 11 + i, Intent(app, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab", t.tab), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }

        private class Tile(val tab: String, val name: String, val color: Int, val box: Int, val number: Int, val label: Int)
        private val TILES = listOf(
            Tile("is", "Yapılacaklar", 0xFFF9DF96.toInt(), R.id.`is`, R.id.is_n, R.id.is_ad),
            Tile("on", "Öneriler", 0xFFFFC0AB.toInt(), R.id.on, R.id.on_n, R.id.on_ad),
            Tile("du", "Düşünceler", 0xFFCAECDF.toInt(), R.id.du, R.id.du_n, R.id.du_ad))

        /** Android widget'larda özel yazı tipine izin vermez; yazı bu yüzden resim olarak çizilir. */
        private fun word(c: Context, s: String, sp: Float, weight: Int, color: Int, tight: Boolean = false): Bitmap {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = outfit(c, weight); textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, c.resources.displayMetrics); this.color = color }
            // tight: rakamların üstündeki boşluk atılır, yoksa sayı kutuda aşağıda durur
            val f = p.fontMetrics; val up: Float; val down: Float
            if (tight) { val r = android.graphics.Rect(); p.getTextBounds("0", 0, 1, r); up = -r.top + 1f; down = r.bottom + 1f } else { up = -f.ascent; down = f.descent }
            return Bitmap.createBitmap(ceil(p.measureText(s)).toInt() + 2, ceil(up + down).toInt(), Bitmap.Config.ARGB_8888).also { it.density = c.resources.displayMetrics.densityDpi; Canvas(it).drawText(s, 1f, up, p) }
        }
    }
}

/** Widget'a dokununca ana ekranın üstünde açılan küçük yazma kutusu. */
class WriteActivity : Activity() {
    private val app get() = application as App
    private lateinit var text: EditText

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.setDecorFitsSystemWindows(false)
        setContentView(R.layout.yazma_kutusu)
        val root = findViewById<View>(R.id.zemin); val card = findViewById<View>(R.id.kart); val go = findViewById<Button>(R.id.gonder); val open = findViewById<TextView>(R.id.ac)
        text = findViewById(R.id.yazi)
        text.typeface = outfit(this, 500); go.typeface = outfit(this, 600); open.typeface = outfit(this, 400); open.paint.isUnderlineText = true

        fun enable() { go.isEnabled = text.text.isNotBlank(); go.alpha = if (go.isEnabled) 1f else .35f }
        text.setText(app.draft); text.setSelection(text.length()); enable()
        text.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable) { app.draft = s.toString(); enable() }
        })

        // Kutu widget'ın olduğu yerde açılır; klavyenin altında kalacaksa yukarı kayar.
        val gap = (12 * resources.displayMetrics.density).toInt(); val wanted = intent.sourceBounds?.top ?: (gap * 11)
        var top = 0; var bottom = 0
        fun place() { card.translationY = wanted.coerceAtMost(root.height - bottom - gap - card.height).coerceAtLeast(top + gap).toFloat() }
        root.setOnApplyWindowInsetsListener { _, i ->
            top = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).top
            bottom = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime()).bottom
            place(); WindowInsets.CONSUMED
        }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        card.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        card.alpha = 0f; card.scaleX = .96f; card.scaleY = .96f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(PathInterpolator(.23f, 1f, .32f, 1f)).start()

        root.setOnClickListener { finish() }
        go.setOnClickListener { send() }
        open.setOnClickListener { startActivity(Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab", "yaz")); finish() }
        text.requestFocus()
    }

    private fun send() {
        val s = text.text.toString()
        if (isFinishing || s.isBlank()) return
        if (s.length > MAX_TEXT) { say("Bu çok uzun. İki parçaya bölüp gönder."); return }
        try { app.handle("send", JSONObject().put("text", s.trim())) } catch (e: Exception) { say("Kaydedemedim, yazın duruyor. Yeniden dene."); return }
        if (app.auth.signedIn) runCatching { ReadJob.now(this) }
        say(if (app.auth.signedIn) "Kaydettim, ChatGPT okuyacak" else "Kaydettim, ChatGPT’ye bağlanınca okunacak")
        finish()
    }

    private fun say(s: String) = Toast.makeText(applicationContext, s, Toast.LENGTH_SHORT).show()

    /** Başka yere geçilince kutu kapanır; yarım yazı durur. */
    override fun onStop() { super.onStop(); app.refreshWidget(); if (!isChangingConfigurations) finish() }
}
