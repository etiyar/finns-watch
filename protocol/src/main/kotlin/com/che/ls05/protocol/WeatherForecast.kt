package com.che.ls05.protocol

import java.time.LocalDate
import java.time.LocalDateTime

/** Şimdiki durum. Sıcaklık °C, rüzgâr km/sa, [wmo] Open-Meteo hava kodu. */
data class WxCurrent(
    val temp: Double,
    val apparent: Double,
    val wmo: Int,
    val windKmh: Double,
    val isDay: Boolean,
)

/** Saatlik tahmin satırı. [time] yerel saat (Open-Meteo timezone=auto), [probability] yağış olasılığı yüzde, [mm] yağış. */
data class WxHour(
    val time: LocalDateTime,
    val temp: Double,
    val probability: Int,
    val mm: Double,
    val wmo: Int,
    val isDay: Boolean,
)

/** Günlük tahmin satırı. [sunrise] ve [sunset] veri yoksa null. */
data class WxDay(
    val date: LocalDate,
    val wmo: Int,
    val high: Double,
    val low: Double,
    val probabilityMax: Int,
    val sunrise: LocalDateTime?,
    val sunset: LocalDateTime?,
    val windMaxKmh: Double,
)

/**
 * Tek Open-Meteo isteğinden gelen tahmin. Uygulamada tek önbellek, tek [fetchedAt] vardır.
 *
 * Hava ekranı için:
 *  - 48 saatlik şerit: [nextHours] (şimdiden başlayarak, varsayılan 48 saat).
 *  - 7 günlük liste: [daily] (bugün dahil, en çok 7).
 *  - Ana kart: [current], [today].
 * Android'e bağlı değildir; kod ve etiket eşlemesi için [WeatherCodes] kullanılır.
 */
class WeatherForecast(
    val current: WxCurrent,
    val hourly: List<WxHour>,
    val daily: List<WxDay>,
    val fetchedAt: Long,
) {
    /** Bugünün günlük satırı; veri yoksa null. */
    val today: WxDay? get() = daily.firstOrNull()

    /** Bugünün saat kodu cinsinden simgesi (şimdiki duruma göre, gece eşlemesi yok). */
    val currentCode: Int get() = WeatherCodes.fromWmo(current.wmo, current.windKmh)

    /** Saat kodu cinsinden bugünün kodu, [label] için. */
    val todayCode: Int get() = currentCode

    /** [from] saatinden (o saat dahil) başlayan en çok [count] saatlik şerit. */
    fun nextHours(from: LocalDateTime, count: Int = HOURS_STRIP): List<WxHour> {
        val start = from.withMinute(0).withSecond(0).withNano(0)
        return hourly.filter { !it.time.isBefore(start) }.take(count)
    }

    /** Yağmur planlayıcısının kullandığı saatlik liste. */
    val rainHours: List<RainHour>
        get() = hourly.map { RainHour(it.time, it.probability, it.mm, it.wmo) }

    /** Saat paketi için 7 gün: gün 0 simgesi şimdiki duruma göre, diğerleri günlük kodla. */
    fun watchDays(): List<UteWeather.Day> {
        if (daily.isEmpty()) return emptyList()
        val days = (0 until 7).map { i ->
            val d = daily[minOf(i, daily.size - 1)]
            UteWeather.Day(
                WeatherCodes.fromWmo(d.wmo, d.windMaxKmh),
                Math.round(d.high).toInt(),
                Math.round(d.low).toInt(),
            )
        }
        return listOf(days[0].copy(code = currentCode)) + days.drop(1)
    }

    companion object {
        const val HOURS_STRIP = 48
    }
}

/** LS05'e gönderilecek hava durumu: [current] şimdiki sıcaklık, [days] tam 7 gün (gün 0 simgesi seçilmiş kod). */
class WatchWeather(val current: Int, val days: List<UteWeather.Day>)

/** Saate gidecek hava durumunun seçimi (gece kareleri, akşamdan sonra yarının kodu). */
object WatchWeatherPlan {
    /** Bu saatten gece yarısına kadar saate yarının günlük kodu gönderilir. */
    const val EVENING_HOUR = 20

    /**
     * Gün 0 simgesi: [evening] ise yarının günlük kodu (gece eşlemesi uygulanmaz); değilse şimdiki kod,
     * gündüz değilse gece karesine çevrilir. [tomorrow] yarının saat kodu, yoksa null (o zaman şimdiki kod kullanılır).
     */
    fun pickCode(currentCode: Int, isDay: Boolean, tomorrow: Int?, now: LocalDateTime): Int {
        if (now.hour >= EVENING_HOUR && tomorrow != null) return tomorrow
        return if (isDay) currentCode else WeatherCodes.nightCode(currentCode)
    }

    /** [f] ve yerel zaman [now] için saate gidecek veri; tahmin günü yoksa null. */
    fun select(f: WeatherForecast, now: LocalDateTime): WatchWeather? {
        val days = f.watchDays()
        if (days.size != 7) return null
        val tomorrowDate = now.toLocalDate().plusDays(1)
        val idx = f.daily.indexOfFirst { it.date == tomorrowDate }
        val tomorrow = if (idx in 1 until days.size) days[idx].code else null
        val code = pickCode(f.currentCode, f.current.isDay, tomorrow, now)
        return WatchWeather(Math.round(f.current.temp).toInt(), listOf(days[0].copy(code = code)) + days.drop(1))
    }
}

/** Şehir/ilçe arama sonuçlarının görünen adı. */
object GeoLabel {
    /** "Ad · ilçe · il": boş ve yinelenen parçalar atlanır (ör. "Muratpaşa · Antalya"). */
    fun build(name: String, admin2: String?, admin1: String?): String {
        val parts = ArrayList<String>()
        for (raw in listOf(name, admin2, admin1)) {
            val p = raw?.trim().orEmpty()
            if (p.isEmpty() || p == "null") continue
            if (parts.any { it.equals(p, ignoreCase = true) }) continue
            parts += p
        }
        return parts.joinToString(" · ")
    }
}
