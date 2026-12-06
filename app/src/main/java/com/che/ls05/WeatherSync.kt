package com.che.ls05

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.che.ls05.protocol.GeoLabel
import com.che.ls05.protocol.WatchWeatherPlan
import com.che.ls05.protocol.WeatherCodes
import com.che.ls05.protocol.WeatherForecast
import com.che.ls05.protocol.WxCurrent
import com.che.ls05.protocol.WxDay
import com.che.ls05.protocol.WxHour
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Hava durumu (Open-Meteo, ücretsiz, anahtarsız). Yalnızca kullanıcı açarsa internete çıkar.
 * Tek istek, tek önbellek, tek "son güncelleme": şimdiki durum, saatlik ve günlük tahmin birlikte gelir.
 * Saate gönderim ([sendIfFresh]) ve yağmur uyarısı ([RainAlerts]) aynı önbellekten okur; yağmur tarafı kendi
 * isteğini yapmaz, [load] ile ortak yenilemeyi kullanır. Şehir elle seçilir ya da bir kerelik konumdan alınır.
 * Saatte bir yenilenir, saat bağlanınca son veri gönderilir.
 * Şehir adı ve hava değerleri loga yazılmaz.
 */
object WeatherSync {

    const val REFRESH_MS = 60 * 60 * 1000L
    /** Bu süreden eski veri saate gönderilmez. */
    const val MAX_AGE_MS = 6 * 60 * 60 * 1000L
    private const val TIMEOUT_MS = 10_000

    /** Aramadan gelen yer. [name] saklanan ad, [label] listede görünen "Ad · ilçe · il". */
    class City(val name: String, val label: String, val lat: Double, val lon: Double)

    /** Ortak isteğin adresi: şimdiki durum + 7 günlük saatlik ve günlük tahmin. */
    private fun forecastUrl(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max," +
            "sunrise,sunset,wind_speed_10m_max" +
            "&timezone=auto&forecast_days=7"

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var fetching = false

    internal fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = TIMEOUT_MS
        c.readTimeout = TIMEOUT_MS
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode != 200) throw IllegalStateException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Kullanıcıya gösterilecek kısa hata nedeni. */
    private fun reason(e: Exception): String = when (e) {
        is java.net.UnknownHostException -> "internet yok ya da sunucu bulunamadı."
        is java.net.SocketTimeoutException -> "sunucu yanıt vermedi. Biraz sonra tekrar dene."
        is IllegalStateException -> "sunucu hatası (${e.message})."
        is org.json.JSONException -> "yanıt okunamadı."
        else -> "bağlantı hatası (${e.javaClass.simpleName})."
    }

    /** Şehir arama (arka planda). */
    fun search(query: String, done: (List<City>?, String?) -> Unit) {
        Thread({
            val result = try {
                val q = URLEncoder.encode(query.trim(), "UTF-8")
                val json = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=10&language=tr&format=json"))
                val arr = json.optJSONArray("results")
                val list = ArrayList<City>()
                if (arr != null) for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.getString("name")
                    val label = GeoLabel.build(name, o.optString("admin2"), o.optString("admin1"))
                    list += City(name, label, o.getDouble("latitude"), o.getDouble("longitude"))
                }
                list to null
            } catch (e: Exception) {
                WatchHub.log("Hava şehir araması başarısız: ${e.javaClass.simpleName}")
                null to "Arama yapılamadı: ${reason(e)}"
            }
            main.post { done(result.first, result.second) }
        }, "weather-search").start()
    }

    private fun JSONObject.ints(name: String): List<Int?> = optJSONArray(name)?.let { a ->
        (0 until a.length()).map { if (a.isNull(it)) null else a.getInt(it) }
    } ?: emptyList()

    private fun JSONObject.dbls(name: String): List<Double?> = optJSONArray(name)?.let { a ->
        (0 until a.length()).map { if (a.isNull(it)) null else a.getDouble(it) }
    } ?: emptyList()

    private fun JSONObject.strs(name: String): List<String?> = optJSONArray(name)?.let { a ->
        (0 until a.length()).map { if (a.isNull(it)) null else a.getString(it) }
    } ?: emptyList()

    private fun time(s: String?): LocalDateTime? = try { s?.let { LocalDateTime.parse(it) } } catch (e: Exception) { null }

    /** Open-Meteo yanıtını modele çevirir. Saatlik kısım eksikse (eski önbellek) boş liste olur. */
    fun parse(text: String, fetchedAt: Long): WeatherForecast {
        val o = JSONObject(text)
        val cur = o.getJSONObject("current")
        val current = WxCurrent(
            cur.getDouble("temperature_2m"),
            cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m")),
            cur.getInt("weather_code"),
            cur.optDouble("wind_speed_10m", 0.0),
            cur.optInt("is_day", 1) != 0,
        )
        val daily = o.getJSONObject("daily")
        val dates = daily.strs("time")
        val wmo = daily.ints("weather_code")
        val hi = daily.dbls("temperature_2m_max")
        val lo = daily.dbls("temperature_2m_min")
        val pmax = daily.ints("precipitation_probability_max")
        val rise = daily.strs("sunrise")
        val set = daily.strs("sunset")
        val wind = daily.dbls("wind_speed_10m_max")
        val days = ArrayList<WxDay>()
        for (i in dates.indices) {
            val d = try { LocalDate.parse(dates[i]) } catch (e: Exception) { continue }
            days += WxDay(
                d, wmo.getOrNull(i) ?: 3, hi.getOrNull(i) ?: continue, lo.getOrNull(i) ?: continue,
                pmax.getOrNull(i) ?: 0, time(rise.getOrNull(i)), time(set.getOrNull(i)), wind.getOrNull(i) ?: 0.0,
            )
        }
        if (days.isEmpty()) throw org.json.JSONException("günlük veri yok")
        val hours = ArrayList<WxHour>()
        val h = o.optJSONObject("hourly")
        if (h != null) {
            val t = h.strs("time")
            val temp = h.dbls("temperature_2m")
            val prob = h.ints("precipitation_probability")
            val mm = h.dbls("precipitation")
            val hw = h.ints("weather_code")
            val day = h.ints("is_day")
            for (i in t.indices) {
                val at = time(t[i]) ?: continue
                hours += WxHour(at, temp.getOrNull(i) ?: current.temp, prob.getOrNull(i) ?: 0, mm.getOrNull(i) ?: 0.0,
                    hw.getOrNull(i) ?: 0, (day.getOrNull(i) ?: 1) != 0)
            }
        }
        return WeatherForecast(current, hours, days, fetchedAt)
    }

    /** Önbellekteki ortak tahmin (ağa çıkmaz). Önbellek yoksa ya da eski biçimdeyse null. */
    fun cached(c: Context): WeatherForecast? {
        val text = Prefs.weatherCache(c) ?: return null
        return try { parse(text, Prefs.weatherFetchedAt(c)) } catch (e: Exception) { null }
    }

    /** Önbellek en çok [maxAgeMs] eskiyse onu, değilse ağdan alıp önbelleğe yazarak döner. Arka plan iş parçacığında çağrılır. */
    @Synchronized
    fun load(c: Context, maxAgeMs: Long): WeatherForecast? {
        val app = c.applicationContext
        val lat = Prefs.weatherLat(app) ?: return null
        val lon = Prefs.weatherLon(app) ?: return null
        val have = cached(app)
        if (have != null && have.hourly.isNotEmpty() && System.currentTimeMillis() - have.fetchedAt <= maxAgeMs) return have
        val text = get(forecastUrl(lat, lon))
        val now = System.currentTimeMillis()
        val f = parse(text, now) // geçerli mi
        Prefs.setWeatherCache(app, text, now)
        main.post {
            sendIfFresh(app)
            WatchHub.settingsChanged()
        }
        return f
    }

    /** İnternetten yeniler; bitince saate gönderir. force=false ise son yenilemeden 1 saat geçmediyse atlar. */
    fun refresh(c: Context, force: Boolean, done: ((String?) -> Unit)? = null) {
        val app = c.applicationContext
        if (!Prefs.weatherEnabled(app) || Prefs.weatherLat(app) == null) { done?.invoke("Hava durumu kapalı ya da şehir seçilmedi."); return }
        if (!force && System.currentTimeMillis() - Prefs.weatherFetchedAt(app) < REFRESH_MS && cached(app)?.hourly?.isNotEmpty() == true) {
            sendIfFresh(app)
            done?.invoke(null)
            return
        }
        if (fetching) { done?.invoke(null); return }
        fetching = true
        Thread({
            val err = try {
                load(app, maxAgeMs = if (force) 0L else REFRESH_MS)
                null
            } catch (e: Exception) {
                "Hava durumu alınamadı: ${reason(e)}"
            }
            main.post {
                fetching = false
                WatchHub.log(if (err == null) "Hava durumu yenilendi." else "Hava durumu alınamadı.")
                WatchHub.settingsChanged()
                done?.invoke(err)
            }
        }, "weather-fetch").start()
    }

    /** Elde güncel veri varsa ve saat hazırsa gönderir. */
    fun sendIfFresh(c: Context) {
        if (!Prefs.weatherEnabled(c)) return
        val f = cached(c) ?: return
        if (System.currentTimeMillis() - f.fetchedAt > MAX_AGE_MS) return
        val s = WatchHub.service ?: return
        if (!s.isWatchReady()) return
        if (!WatchRegistry.caps(c).weather) return
        val w = WatchWeatherPlan.select(f, LocalDateTime.now()) ?: return
        if (!s.sendWeather(w.current, w.days, WeatherCodes.shortCity(Prefs.weatherCityName(c)))) return
        Prefs.setWeatherSentAt(c, System.currentTimeMillis())
    }

    /** Ayarlar ekranındaki özet satırı. */
    fun summary(c: Context): String {
        if (!Prefs.weatherEnabled(c)) return "Kapalı"
        if (Prefs.weatherLat(c) == null) return "Şehir seçilmedi"
        val f = cached(c) ?: return "${Prefs.weatherCityName(c)} · henüz alınmadı"
        val t = Fmt.local(f.fetchedAt)
        val at = if (t.toLocalDate() == java.time.LocalDate.now()) Fmt.hm(t.hour, t.minute) else Fmt.dayMs(f.fetchedAt)
        return "${Prefs.weatherCityName(c)} · Şu an: ${Math.round(f.current.temp)}° ${WeatherCodes.label(f.todayCode)} · $at"
    }
}
