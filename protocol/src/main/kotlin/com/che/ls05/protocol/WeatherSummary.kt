package com.che.ls05.protocol

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Hava ekranındaki özet cümle ve gün adları. Android'e bağlı değildir. */
object WeatherSummary {

    private val SHORT_DAYS = mapOf(
        DayOfWeek.MONDAY to "Pzt", DayOfWeek.TUESDAY to "Sal", DayOfWeek.WEDNESDAY to "Çar",
        DayOfWeek.THURSDAY to "Per", DayOfWeek.FRIDAY to "Cum", DayOfWeek.SATURDAY to "Cmt",
        DayOfWeek.SUNDAY to "Paz",
    )

    /** "Bugün", "Yarın", sonra kısa gün adı (Pzt, Sal...). */
    fun dayName(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Bugün"
        today.plusDays(1) -> "Yarın"
        else -> SHORT_DAYS.getValue(date.dayOfWeek)
    }

    private fun hm(t: LocalDateTime) = String.format("%02d:%02d", t.hour, t.minute)

    private class Run(val start: LocalDateTime, val end: LocalDateTime, val peak: Int)

    /**
     * Şimdiki saatten yarın gece yarısına kadar yağmur özeti. Yağmurlu saat: [RainPlanner.isRainy].
     * [short] true ise en yüksek olasılık ve ek cümle yazılmaz (Ana sayfa kartı). Veri yoksa boş metin.
     */
    fun sentence(hours: List<WxHour>, now: LocalDateTime, threshold: Int, short: Boolean = false): String {
        val from = now.withMinute(0).withSecond(0).withNano(0)
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        val window = hours.filter { !it.time.isBefore(from) && it.time.toLocalDate() <= tomorrow }.sortedBy { it.time }
        if (window.isEmpty()) return ""
        val runs = ArrayList<Run>()
        var cur = ArrayList<WxHour>()
        fun close() {
            if (cur.isEmpty()) return
            runs += Run(cur.first().time, cur.last().time.plusHours(1), cur.maxOf { it.probability })
            cur = ArrayList()
        }
        for (h in window) {
            val rainy = RainPlanner.isRainy(RainHour(h.time, h.probability, h.mm, h.wmo), threshold)
            if (!rainy) { close(); continue }
            if (cur.isNotEmpty() && cur.last().time.plusHours(1) != h.time) close()
            cur += h
        }
        close()
        val tomorrowKnown = window.any { it.time.toLocalDate() == tomorrow }
        if (runs.isEmpty()) {
            return if (tomorrowKnown) "Bugün ve yarın yağmur yok." else "Bugün yağmur yok."
        }
        val first = runs.first()
        val peak = if (!short && first.peak > 0) ", en çok %${first.peak}" else ""
        val text = when {
            first.start == from && first.end.toLocalDate() == first.start.toLocalDate() ->
                if (short) "Yağmur ${hm(first.end)}'e kadar" else "Yağmur ${hm(first.end)}'e kadar sürecek$peak."
            first.start == from ->
                if (short) "Yağmur sürüyor" else "Yağmur sürüyor$peak."
            first.start.toLocalDate() == tomorrow ->
                if (short) "Yarın ${hm(first.start)}–${hm(first.end)} yağmur"
                else "Yarın ${hm(first.start)}–${hm(first.end)} yağmur$peak."
            else ->
                if (short) "Yağmur ${hm(first.start)}–${hm(first.end)}"
                else "Yağmur ${hm(first.start)}–${hm(first.end)}$peak."
        }
        val laterTomorrow = !short && first.start.toLocalDate() == today && runs.drop(1).any { it.start.toLocalDate() == tomorrow }
        return if (laterTomorrow) "$text Yarın da yağmur bekleniyor." else text
    }
}

/** Sıradaki alarm hesabı ve kalan süre metni. */
object NextAlarm {

    private fun bit(t: ZonedDateTime): Int = 1 shl (t.dayOfWeek.value % 7)

    /** [alarms] içinden [afterMs] sonrası en erken çalacak an; açık ve günü seçili alarm yoksa null. */
    fun find(alarms: List<AlarmSetting>, afterMs: Long, zone: ZoneId): Long? {
        var best: Long? = null
        for (a in alarms) {
            if (!a.enabled || a.mask == 0) continue
            val after = java.time.Instant.ofEpochMilli(afterMs).atZone(zone)
            for (d in 0..7) {
                val date = after.toLocalDate().plusDays(d.toLong())
                val t = ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, a.hour, a.minute, 0, 0, zone)
                val ms = t.toInstant().toEpochMilli()
                if ((a.mask and bit(t)) != 0 && ms > afterMs) {
                    if (best == null || ms < best) best = ms
                    break
                }
            }
        }
        return best
    }

    /** "9 sa 20 dk sonra", "45 dk sonra", "1 gün 3 sa sonra", "1 dk'dan az". */
    fun remaining(diffMs: Long): String {
        val mins = (diffMs.coerceAtLeast(0L) + 59_999L) / 60_000L
        if (mins < 1L) return "1 dk'dan az"
        val d = mins / (24 * 60)
        val h = (mins / 60) % 24
        val m = mins % 60
        return when {
            d > 0 -> if (h > 0) "$d gün $h sa sonra" else "$d gün sonra"
            h > 0 -> if (m > 0) "$h sa $m dk sonra" else "$h sa sonra"
            else -> "$m dk sonra"
        }
    }
}
