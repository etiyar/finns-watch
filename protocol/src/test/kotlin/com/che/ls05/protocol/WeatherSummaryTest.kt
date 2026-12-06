package com.che.ls05.protocol

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeatherSummaryTest {
    private val day = LocalDate.of(2026, 12, 6)
    private val now = LocalDateTime.of(2026, 12, 6, 14, 20)

    private fun hours(rainy: Set<Int>, prob: Int = 80): List<WxHour> = (0 until 48).map { i ->
        val t = day.atStartOfDay().plusHours(i.toLong())
        WxHour(t, 10.0, if (i in rainy) prob else 5, 0.0, if (i in rainy && prob >= 50) 61 else 3, true)
    }

    @Test
    fun noRain() {
        assertEquals("Bugün ve yarın yağmur yok.", WeatherSummary.sentence(hours(emptySet()), now, 50))
    }

    @Test
    fun noRainTodayOnlyData() {
        assertEquals("Bugün yağmur yok.", WeatherSummary.sentence(hours(emptySet()).filter { it.time.toLocalDate() == day }, now, 50))
    }

    @Test
    fun rainLaterToday() {
        val h = hours(setOf(15, 16, 17))
        assertEquals("Yağmur 15:00–18:00, en çok %80.", WeatherSummary.sentence(h, now, 50))
        assertEquals("Yağmur 15:00–18:00", WeatherSummary.sentence(h, now, 50, short = true))
    }

    @Test
    fun rainTomorrowOnly() {
        val h = hours(setOf(33, 34, 35, 36), prob = 70)
        assertEquals("Yarın 09:00–13:00 yağmur, en çok %70.", WeatherSummary.sentence(h, now, 50))
        assertEquals("Yarın 09:00–13:00 yağmur", WeatherSummary.sentence(h, now, 50, short = true))
    }

    @Test
    fun rainOngoing() {
        val h = hours(setOf(14, 15, 16))
        assertEquals("Yağmur 17:00'e kadar sürecek, en çok %80.", WeatherSummary.sentence(h, now, 50))
    }

    @Test
    fun todayAndTomorrow() {
        val h = hours(setOf(16, 17, 33))
        assertEquals("Yağmur 16:00–18:00, en çok %80. Yarın da yağmur bekleniyor.", WeatherSummary.sentence(h, now, 50))
        assertEquals("Yağmur 16:00–18:00", WeatherSummary.sentence(h, now, 50, short = true))
    }

    @Test
    fun belowThresholdIgnored() {
        assertEquals("Bugün ve yarın yağmur yok.", WeatherSummary.sentence(hours(setOf(16), prob = 30), now, 50))
    }

    @Test
    fun pastRainIgnoredAndEmpty() {
        assertEquals("Bugün ve yarın yağmur yok.", WeatherSummary.sentence(hours(setOf(2, 3)), now, 50))
        assertEquals("", WeatherSummary.sentence(emptyList(), now, 50))
    }

    @Test
    fun dayNames() {
        assertEquals("Bugün", WeatherSummary.dayName(day, day))
        assertEquals("Yarın", WeatherSummary.dayName(day.plusDays(1), day))
        assertEquals("Sal", WeatherSummary.dayName(day.plusDays(2), day)) // 8 Aralık 2026 Salı
        assertEquals("Paz", WeatherSummary.dayName(LocalDate.of(2026, 12, 13), day))
    }

    @Test
    fun nextAlarm() {
        val zone = ZoneId.of("Europe/Istanbul")
        val nowMs = now.atZone(zone).toInstant().toEpochMilli()
        val alarms = listOf(
            AlarmSetting(true, 7, 15, 0x7F),
            AlarmSetting(true, 15, 0, 0x7F),
            AlarmSetting(false, 14, 30, 0x7F),
        )
        val next = NextAlarm.find(alarms, nowMs, zone)!!
        assertEquals(40L * 60_000L, next - nowMs) // 15:00, 40 dk sonra
        assertNull(NextAlarm.find(listOf(AlarmSetting(false, 7, 0, 0x7F)), nowMs, zone))
        // Yalnız hafta içi, Pazar günü: pazartesi 07:15
        val sunday = LocalDateTime.of(2026, 12, 6, 20, 0).atZone(zone).toInstant().toEpochMilli()
        val mon = NextAlarm.find(listOf(AlarmSetting(true, 7, 15, UteAlarm.WEEKDAYS)), sunday, zone)!!
        assertEquals(LocalDateTime.of(2026, 12, 7, 7, 15), LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(mon), zone))
    }

    @Test
    fun remainingText() {
        assertEquals("9 sa 20 dk sonra", NextAlarm.remaining((9 * 60 + 20) * 60_000L))
        assertEquals("45 dk sonra", NextAlarm.remaining(45 * 60_000L))
        assertEquals("2 sa sonra", NextAlarm.remaining(120 * 60_000L))
        assertEquals("1 gün 3 sa sonra", NextAlarm.remaining((27 * 60) * 60_000L))
        assertEquals("1 dk'dan az", NextAlarm.remaining(10_000L))
    }
}
