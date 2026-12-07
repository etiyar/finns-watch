package com.che.ls05

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Çökme kaydı: uygulama açılırken ya da çalışırken çökerse hata izi saklanır, bir sonraki açılışta
 * arayüz yerine bu iz gösterilir (kopyalanabilir). Kullanıcının logcat erişimi yok; bu tek kanıt yolu.
 * İz yalnızca sınıf ve satır bilgisi içerir; bildirim içeriği, adres ya da konum içermez.
 */
object CrashReport {
    private const val PREFS = "crash"
    private const val KEY = "trace"
    private var installed = false

    fun install(c: Context) {
        if (installed) return
        installed = true
        val app = c.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            save(app, e)
            previous?.uncaughtException(t, e)
        }
    }

    fun save(c: Context, e: Throwable) {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val text = "Sürüm ${BuildConfig.VERSION_NAME}\n" + sw.toString().take(12_000)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, text).commit()
    }

    fun pending(c: Context): String? = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    fun clear(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).commit()
    }

    /** Hata izini gösteren sade ekran. [onContinue]: iz silinir, uygulama normal açılmayı dener. */
    fun screen(a: Activity, trace: String, onContinue: () -> Unit): View {
        val d = a.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(32), dp(16), dp(16))
        val title = TextView(a)
        title.text = "Uygulama çöktü"
        title.textSize = 20f
        title.setTypeface(title.typeface, Typeface.BOLD)
        root.addView(title)
        val body = TextView(a)
        body.text = "Aşağıdaki hata izini kopyalayıp gönder. Sonra \"Yeniden aç\" ile uygulamayı tekrar dene."
        body.setPadding(0, dp(8), 0, dp(12))
        root.addView(body)
        val buttons = LinearLayout(a)
        val copy = Button(a)
        copy.text = "Kopyala"
        copy.setOnClickListener {
            val cm = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Finn's Watch hata izi", trace))
            copy.text = "Kopyalandı"
        }
        buttons.addView(copy)
        val again = Button(a)
        again.text = "Yeniden aç"
        again.setOnClickListener {
            clear(a)
            onContinue()
        }
        buttons.addView(again)
        root.addView(buttons)
        val scroll = ScrollView(a)
        val text = TextView(a)
        text.text = trace
        text.typeface = Typeface.MONOSPACE
        text.textSize = 11f
        text.setTextIsSelectable(true)
        text.setPadding(0, dp(12), 0, 0)
        scroll.addView(text)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }
}
