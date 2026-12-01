package com.che.ls05

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.che.ls05.protocol.MSG_TYPE_GENERIC
import com.che.ls05.protocol.RainHour
import com.che.ls05.protocol.RainPlanner
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Yağmur uyarısı. Şehir hava durumu ayarından gelir; konum izni yoktur. Arka plan servisi yoktur:
 * AlarmManager ile akşam saatlerinde (yarın) ve isteğe bağlı saat başı (gün içi) kontrol yapılır.
 * Tam zamanlı alarm izni varsa akşam alarmları tam zamanlı, yoksa 10 dk'lık pencereyle kurulur.
 * Şehir, konum ve hava değerleri loga yazılmaz.
 */
object RainAlerts {

    const val EXTRA_KIND = "rainKind"
    const val EXTRA_AT = "rainAt"
    const val KIND_TOMORROW = "tomorrow"
    const val KIND_SOON = "soon"

    private const val CHANNEL_ID = "rain_alert"
    private const val NOTIF_TOMORROW = 7301
    private const val NOTIF_SOON = 7302
    private const val NOTIF_TRIAL = 7303
    private const val REQ_TOMORROW = 600 // 600..603
    private const val REQ_SOON = 610
    private const val WINDOW_MS = 10 * 60_000L
    /** Akşam alarmı bundan fazla gecikmişse (uyku/Doze) atılır. */
    private const val STALE_TOMORROW_MS = 2 * 60 * 60_000L
    private const val STALE_SOON_MS = 30 * 60_000L
    /** Ağ yoksa bu kadar eski önbellek kullanılır. */
    private const val CACHE_MAX_AGE_MS = 12 * 60 * 60_000L

    private val main = Handler(Looper.getMainLooper())

    /** Hava durumu açık, şehir seçili ve yağmur uyarısı açık mı. */
    fun active(c: Context): Boolean =
        Prefs.weatherEnabled(c) && Prefs.weatherLat(c) != null && Prefs.rainOn(c)

    // ---------- Zamanlama ----------

    private fun pending(c: Context, kind: String, index: Int, at: Long, create: Boolean): PendingIntent? {
        val i = Intent(c, RainReceiver::class.java)
            .setAction("com.che.ls05.RAIN.$kind.$index")
            .putExtra(EXTRA_KIND, kind)
            .putExtra(EXTRA_AT, at)
        val flags = PendingIntent.FLAG_IMMUTABLE or
            (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE)
        val code = if (kind == KIND_SOON) REQ_SOON else REQ_TOMORROW + index
        return PendingIntent.getBroadcast(c, code, i, flags)
    }

    private fun millis(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Tam zamanlı izin varsa tam zamanlı, yoksa (ya da [exact] false ise) 10 dk'lık pencere. */
    private fun arm(c: Context, am: AlarmManager, at: Long, pi: PendingIntent, exact: Boolean) {
        if (exact && Reminders.canExact(c)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                return
            } catch (e: SecurityException) {
                // izin geri alınmış: pencereye düş
            }
        }
        val now = System.currentTimeMillis()
        // Pencere ±5 dk ortalı; geçmişe düşerse hemen tetiklenmesin diye en erken şimdiden 1 dk sonra.
        val start = maxOf(at - WINDOW_MS / 2, now + 60_000L)
        am.setWindow(AlarmManager.RTC_WAKEUP, start, WINDOW_MS, pi)
    }

    /** Alarmları baştan kurar. Ayar, açılış, saat/saat dilimi değişimi ve her tetiklenmeden sonra çağrılır. */
    fun reschedule(c: Context) {
        val app = c.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        for (i in 0 until RainPlanner.MAX_TIMES) pending(app, KIND_TOMORROW, i, 0L, create = false)?.let { am.cancel(it); it.cancel() }
        pending(app, KIND_SOON, 0, 0L, create = false)?.let { am.cancel(it); it.cancel() }
        if (!active(app)) return
        val now = LocalDateTime.now()
        var n = 0
        Prefs.rainTimes(app).forEachIndexed { i, m ->
            val at = millis(RainPlanner.nextAt(m, now))
            val pi = pending(app, KIND_TOMORROW, i, at, create = true) ?: return@forEachIndexed
            arm(app, am, at, pi, exact = true)
            n++
        }
        var soon = false
        if (Prefs.rainSoonOn(app)) {
            val at = millis(RainPlanner.nextSoon(now))
            pending(app, KIND_SOON, 0, at, create = true)?.let { arm(app, am, at, it, exact = false); soon = true }
        }
        WatchHub.log("Yağmur uyarısı zamanlaması: $n akşam saati${if (soon) ", gün içi kontrol açık" else ""} (${if (Reminders.canExact(app)) "tam zamanlı" else "pencereli"}).")
    }

    /** Ayarlar ekranındaki alt yazı için: tam zamanlı alarm yoksa saatler oynayabilir. */
    fun exactAvailable(c: Context): Boolean = Reminders.canExact(c)

    // ---------- Veri ----------

    private fun parsePoints(text: String): List<RainHour> {
        val h = JSONObject(text).getJSONObject("hourly")
        val t = h.getJSONArray("time")
        fun ints(name: String): List<Int?> = h.optJSONArray(name)?.let { a ->
            (0 until a.length()).map { if (a.isNull(it)) null else a.getInt(it) }
        } ?: emptyList()
        fun dbls(name: String): List<Double?> = h.optJSONArray(name)?.let { a ->
            (0 until a.length()).map { if (a.isNull(it)) null else a.getDouble(it) }
        } ?: emptyList()
        return RainPlanner.points(
            (0 until t.length()).map { t.getString(it) },
            ints("precipitation_probability"), dbls("precipitation"), ints("weather_code"),
        )
    }

    private class Data(val points: List<RainHour>, val staleAt: Long?)

    /** Arka plan iş parçacığında çağrılır. Ağ yoksa ve [useCache] ise 12 saatten genç önbellek kullanılır. */
    private fun load(c: Context, useCache: Boolean): Data? {
        val lat = Prefs.weatherLat(c) ?: return null
        val lon = Prefs.weatherLon(c) ?: return null
        try {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&hourly=precipitation_probability,precipitation,weather_code&timezone=auto&forecast_days=2"
            val text = WeatherSync.get(url)
            val pts = parsePoints(text)
            Prefs.setRainCache(c, text, System.currentTimeMillis())
            return Data(pts, null)
        } catch (e: Exception) {
            WatchHub.log("Yağmur uyarısı: veri alınamadı (${e.javaClass.simpleName}).")
        }
        if (!useCache) return null
        val text = Prefs.rainCache(c) ?: return null
        val at = Prefs.rainCacheAt(c)
        if (at <= 0L || System.currentTimeMillis() - at > CACHE_MAX_AGE_MS) return null
        return try { Data(parsePoints(text), at) } catch (e: Exception) { null }
    }

    // ---------- Gönderim ----------

    private fun createChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(CHANNEL_ID, "Yağmur uyarısı", NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = "Yarın ya da yakında yağmur beklenirken"
        nm.createNotificationChannel(ch)
    }

    /** Telefona bildirim, saat hazırsa saate de aynı metin. Saat hazır değilse yalnızca telefon. */
    private fun deliver(c: Context, text: String, notifId: Int) {
        createChannel(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm != null && nm.areNotificationsEnabled()) {
            val open = PendingIntent.getActivity(
                c, 0, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = Notification.Builder(c, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_rain)
                .setContentTitle("Yağmur")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            try {
                nm.notify(notifId, n)
            } catch (e: Exception) {
                WatchHub.log("Yağmur uyarısı gösterilemedi (${e.javaClass.simpleName}).")
            }
        } else {
            WatchHub.log("Yağmur uyarısı: bildirim izni kapalı, telefonda gösterilemedi.")
        }
        main.post {
            val s = WatchHub.service
            if (s != null && s.isWatchReady()) {
                val now = System.currentTimeMillis()
                WatchHub.forward(
                    c,
                    WatchHub.Note(c.packageName, "Yağmur", "Yağmur", text, MSG_TYPE_GENERIC, now,
                        androidId = 500_000 + notifId, androidKey = "rain:$notifId:$now"),
                )
            } else {
                WatchHub.log("Yağmur uyarısı: saat hazır değil, yalnızca telefona gönderildi.")
            }
        }
    }

    private fun staleSuffix(at: Long?): String {
        if (at == null) return ""
        val t = Fmt.local(at)
        return " (son veri ${Fmt.hm(t.hour, t.minute)})"
    }

    /**
     * Bir kontrol yapar (arka planda). [trial] true ise yağmur olmasa da "Deneme:" önekiyle gönderir.
     * Sonuç metni [done] ile ana iş parçacığında döner.
     */
    private fun run(c: Context, kind: String, trial: Boolean, done: (String) -> Unit) {
        Thread({
            val msg = try { performCheck(c, kind, trial) } catch (e: Exception) {
                WatchHub.log("Yağmur uyarısı kontrolü başarısız (${e.javaClass.simpleName}).")
                "Kontrol yapılamadı."
            }
            main.post { done(msg) }
        }, "rain-check").start()
    }

    private fun performCheck(c: Context, kind: String, trial: Boolean): String {
        val s = Prefs.rainSettings(c)
        val nowMs = System.currentTimeMillis()
        val now = LocalDateTime.now()
        val data = load(c, useCache = kind == KIND_TOMORROW)
        if (data == null) {
            if (trial || kind == KIND_TOMORROW) Prefs.setRainLast(c, nowMs, "veri alınamadı")
            WatchHub.log("Yağmur uyarısı: veri yok, bildirim gönderilmedi.")
            return "Veri alınamadı."
        }
        if (kind == KIND_SOON) {
            val a = RainPlanner.soon(data.points, s, now, Prefs.rainSoonKey(c)) ?: return "Yağmur yaklaşmıyor."
            Prefs.setRainSoonKey(c, a.key)
            Prefs.setRainLast(c, nowMs, "yağmur yaklaşıyor")
            WatchHub.log("Yağmur uyarısı: gün içi uyarı gönderiliyor.")
            deliver(c, a.text, NOTIF_SOON)
            return a.text
        }
        val r = RainPlanner.tomorrowResult(data.points, s, now)
        if (!r.hasData) {
            Prefs.setRainLast(c, nowMs, "yarın için veri yok")
            WatchHub.log("Yağmur uyarısı: yarın için veri yok.")
            return "Yarın için veri yok."
        }
        Prefs.setRainLast(c, nowMs, r.summary)
        val text = r.text + staleSuffix(data.staleAt)
        if (trial) {
            // Deneme, yağmur olmasa da bildirir ve neyin kontrol edildiğini yazar.
            val body = (if (r.rainy) r.text else r.summary) + staleSuffix(data.staleAt)
            deliver(c, "Deneme: $body", NOTIF_TRIAL)
            return body
        }
        if (!r.rainy && !s.notifyNone) {
            WatchHub.log("Yağmur uyarısı: yarın yağmur yok, bildirim gönderilmedi.")
            return text
        }
        WatchHub.log("Yağmur uyarısı: akşam uyarısı gönderiliyor.")
        deliver(c, text, NOTIF_TOMORROW)
        return text
    }

    /** Alarm tetiklendi. Önce sonraki alarm kurulur, sonra kontrol yapılır. */
    fun fire(c: Context, kind: String, at: Long, finished: () -> Unit) {
        val app = c.applicationContext
        reschedule(app)
        val late = System.currentTimeMillis() - at
        val limit = if (kind == KIND_SOON) STALE_SOON_MS else STALE_TOMORROW_MS
        when {
            !active(app) -> finished()
            kind != KIND_TOMORROW && kind != KIND_SOON -> finished()
            kind == KIND_SOON && !Prefs.rainSoonOn(app) -> finished()
            at > 0L && late > limit -> {
                WatchHub.log("Yağmur uyarısı: ${late / 60_000} dakika gecikti, atlandı.")
                finished()
            }
            else -> run(app, kind, trial = false) { finished() }
        }
    }

    /** "Şimdi dene": yarın kontrolünü hemen yapar ve sonucu telefona ve saate "Deneme:" önekiyle gönderir. */
    fun tryNow(c: Context, done: (String) -> Unit) {
        if (Prefs.weatherLat(c) == null) { done("Önce şehir seç."); return }
        run(c.applicationContext, KIND_TOMORROW, trial = true, done = done)
    }

    /** "20:01 kontrol: yarın 07–21 yağmur yok (en yüksek %20)"; bugün değilse saatin önüne "dün" ya da tarih gelir. Kontrol yapılmadıysa null. */
    fun stateLine(c: Context): String? {
        val at = Prefs.rainLastAt(c)
        if (at <= 0L) return null
        val t = Fmt.local(at)
        val when_ = if (t.toLocalDate() == java.time.LocalDate.now()) Fmt.hm(t.hour, t.minute) else Fmt.dayMs(at)
        return "$when_ kontrol: ${Prefs.rainLastResult(c)}"
    }

    // ---------- Tahmin paneli ----------

    /** Panelin verisi: [at] verinin alındığı an (önbellek eskiyse eski an). */
    class Forecast(val points: List<RainHour>, val at: Long)

    /** Panel için yenileme eşiği. */
    const val PANEL_MAX_AGE_MS = 60 * 60_000L

    /** Hava durumu açık ve şehir seçili mi (yağmur uyarısı açık olmasa da). */
    fun forecastAvailable(c: Context): Boolean = Prefs.weatherEnabled(c) && Prefs.weatherLat(c) != null

    /** Önbellekteki saatlik veri (ağa çıkmaz); yoksa null. */
    fun cachedForecast(c: Context): Forecast? {
        val text = Prefs.rainCache(c) ?: return null
        val at = Prefs.rainCacheAt(c)
        if (at <= 0L) return null
        return try { Forecast(parsePoints(text), at) } catch (e: Exception) { null }
    }

    /** Önbellek panel için yeterince taze mi. */
    fun forecastFresh(c: Context): Boolean {
        val at = Prefs.rainCacheAt(c)
        return at > 0L && System.currentTimeMillis() - at <= PANEL_MAX_AGE_MS
    }

    /** Arka planda yeniler (başarısızsa 12 saatten genç önbellek); sonuç ana iş parçacığında. */
    fun loadForecast(c: Context, done: (Forecast?) -> Unit) {
        val app = c.applicationContext
        Thread({
            val f = try {
                load(app, useCache = true)?.let { Forecast(it.points, it.staleAt ?: System.currentTimeMillis()) }
            } catch (e: Exception) { null }
            main.post { done(f) }
        }, "rain-forecast").start()
    }
}

/** Yağmur uyarısı alarmları. */
class RainReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(RainAlerts.EXTRA_KIND) ?: return
        val at = intent.getLongExtra(RainAlerts.EXTRA_AT, 0L)
        val pending = goAsync()
        RainAlerts.fire(context.applicationContext, kind, at) { pending.finish() }
    }
}
