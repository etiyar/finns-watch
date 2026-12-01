package com.che.ls05.protocol

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RainPlannerTest {
    private val now = LocalDateTime.of(2026, 12, 1, 20, 0)
    private val s = RainSettings()

    /** Yarın (2 Aralık) için 24 saatlik sentetik veri; [rain] saat -> (olasılık, mm, kod). */
    private fun tomorrow(rain: Map<Int, Triple<Int, Double, Int>> = emptyMap()): List<RainHour> =
        (0..23).map { h ->
            val r = rain[h] ?: Triple(10, 0.0, 3)
            RainHour(LocalDateTime.of(2026, 12, 2, h, 0), r.first, r.second, r.third)
        }

    private fun wet(vararg hours: Int, p: Int = 80) = hours.associateWith { Triple(p, 0.0, 61) }

    @Test
    fun noRainGivesNoAlert() {
        assertNull(RainPlanner.tomorrow(tomorrow(), s, now))
        val r = RainPlanner.tomorrowResult(tomorrow(), s, now)
        assertTrue(r.hasData)
        assertFalse(r.rainy)
        assertEquals("Yarın yağmur beklenmiyor", r.text)
    }

    @Test
    fun noRainWithNotifyNone() {
        val a = RainPlanner.tomorrow(tomorrow(), s.copy(notifyNone = true), now)
        assertNotNull(a)
        assertEquals("Yarın yağmur beklenmiyor", a.text)
        assertFalse(a.rain)
    }

    @Test
    fun singleBlock() {
        val a = RainPlanner.tomorrow(tomorrow(wet(8, 9, 10)), s, now)
        assertEquals("Yarın yağmur: 08:00–11:00, %80", a?.text)
    }

    @Test
    fun twoBlocks() {
        val d = tomorrow(wet(8, 9, 10) + wet(17, 18, p = 60))
        assertEquals("Yarın yağmur: 08:00–11:00 ve 17:00–19:00, %80", RainPlanner.tomorrow(d, s, now)?.text)
    }

    @Test
    fun threeBlocksShowOnlyTwo() {
        val d = tomorrow(wet(8) + wet(12) + wet(16, p = 90))
        assertEquals("Yarın yağmur: 08:00–09:00 ve 12:00–13:00 …, %90", RainPlanner.tomorrow(d, s, now)?.text)
    }

    @Test
    fun thunder() {
        val d = tomorrow(mapOf(14 to Triple(70, 1.0, 95), 15 to Triple(70, 1.0, 95)))
        assertEquals("Yarın yağmur ve fırtına: 14:00–16:00, %70", RainPlanner.tomorrow(d, s, now)?.text)
    }

    @Test
    fun thresholdEdge() {
        val atLimit = tomorrow(mapOf(9 to Triple(50, 0.0, 3)))
        assertEquals("Yarın yağmur: 09:00–10:00, %50", RainPlanner.tomorrow(atLimit, s, now)?.text)
        val below = tomorrow(mapOf(9 to Triple(49, 0.0, 3)))
        assertNull(RainPlanner.tomorrow(below, s, now))
        assertNotNull(RainPlanner.tomorrow(below, s.copy(threshold = 40), now))
    }

    @Test
    fun mmAndCodeAlsoCount() {
        assertNotNull(RainPlanner.tomorrow(tomorrow(mapOf(9 to Triple(0, 0.3, 3))), s, now))
        assertNull(RainPlanner.tomorrow(tomorrow(mapOf(9 to Triple(0, 0.29, 3))), s, now))
        // Kod tek başına yeter; olasılık 0 ise yüzde yazılmaz.
        assertEquals("Yarın yağmur: 09:00–10:00", RainPlanner.tomorrow(tomorrow(mapOf(9 to Triple(0, 0.0, 80))), s, now)?.text)
        assertTrue(RainPlanner.isRainCode(51) && RainPlanner.isRainCode(67) && RainPlanner.isRainCode(82) && RainPlanner.isRainCode(99))
        assertFalse(RainPlanner.isRainCode(50) || RainPlanner.isRainCode(68) || RainPlanner.isRainCode(83) || RainPlanner.isRainCode(94) || RainPlanner.isRainCode(73))
    }

    @Test
    fun windowBoundaries() {
        // 06:00 pencere dışı, 07:00 içeride, 20:00 içeride, 21:00 dışarıda.
        assertNull(RainPlanner.tomorrow(tomorrow(wet(6)), s, now))
        assertEquals("Yarın yağmur: 07:00–08:00, %80", RainPlanner.tomorrow(tomorrow(wet(7)), s, now)?.text)
        assertEquals("Yarın yağmur: 20:00–21:00, %80", RainPlanner.tomorrow(tomorrow(wet(20)), s, now)?.text)
        assertNull(RainPlanner.tomorrow(tomorrow(wet(21)), s, now))
        assertEquals("Yarın yağmur: 06:00–07:00, %80", RainPlanner.tomorrow(tomorrow(wet(6)), s.copy(startHour = 6), now)?.text)
    }

    @Test
    fun onlyTomorrowCounts() {
        val today = (0..23).map { RainHour(LocalDateTime.of(2026, 12, 1, it, 0), 90, 2.0, 63) }
        assertFalse(RainPlanner.tomorrowResult(today, s, now).hasData)
        assertNull(RainPlanner.tomorrow(today, s.copy(notifyNone = true), now))
        val after = (0..23).map { RainHour(LocalDateTime.of(2026, 12, 3, it, 0), 90, 2.0, 63) }
        assertFalse(RainPlanner.tomorrowResult(after, s, now).hasData)
    }

    @Test
    fun gapInDataBreaksBlock() {
        val d = tomorrow(wet(8, 9, 11, 12)).filter { it.time.hour != 10 }
        assertEquals("Yarın yağmur: 08:00–10:00 ve 11:00–13:00, %80", RainPlanner.tomorrow(d, s, now)?.text)
    }

    @Test
    fun pointsParsing() {
        val p = RainPlanner.points(
            listOf("2026-12-02T08:00", "bozuk", "2026-12-02T09:00"),
            listOf(80, 10, null), listOf(0.5, 0.0, null), listOf(61, 3, null),
        )
        assertEquals(2, p.size)
        assertEquals(80, p[0].probability)
        assertEquals(0, p[1].probability)
        assertEquals(9, p[1].time.hour)
    }

    // ---------- Gün içi ----------

    private fun todayHours(rain: Map<Int, Triple<Int, Double, Int>>): List<RainHour> =
        (0..23).map { h ->
            val r = rain[h] ?: Triple(10, 0.0, 3)
            RainHour(LocalDateTime.of(2026, 12, 1, h, 0), r.first, r.second, r.third)
        }

    @Test
    fun soonFindsBlockWithinLead() {
        val d = todayHours(mapOf(15 to Triple(70, 0.0, 61), 16 to Triple(60, 0.0, 61)))
        val at = LocalDateTime.of(2026, 12, 1, 14, 0)
        val a = RainPlanner.soon(d, s, at, null)
        assertEquals("Yağmur 15:00 civarı, %70", a?.text)
        assertEquals("soon:2026-12-01T15:00", a?.key)
        // Aynı blok için ikinci kez verilmez.
        assertNull(RainPlanner.soon(d, s, at.plusMinutes(10), a?.key))
    }

    @Test
    fun soonRespectsLeadAndOngoing() {
        val d = todayHours(mapOf(16 to Triple(70, 0.0, 61)))
        val at = LocalDateTime.of(2026, 12, 1, 14, 0)
        assertNull(RainPlanner.soon(d, s, at, null))
        assertNotNull(RainPlanner.soon(d, s.copy(soonLeadHours = 2), at, null))
        // Blok başladı: "yaklaşıyor" denmez.
        assertNull(RainPlanner.soon(d, s, LocalDateTime.of(2026, 12, 1, 16, 5), null))
        // Sınır: tam lead kadar sonra.
        assertNotNull(RainPlanner.soon(d, s, LocalDateTime.of(2026, 12, 1, 15, 0), null))
    }

    @Test
    fun soonNewBlockSameDayIsSent() {
        val d = todayHours(mapOf(10 to Triple(70, 0.0, 61), 18 to Triple(80, 0.0, 95)))
        val first = RainPlanner.soon(d, s, LocalDateTime.of(2026, 12, 1, 9, 0), null)
        assertEquals("Yağmur 10:00 civarı, %70", first?.text)
        val second = RainPlanner.soon(d, s, LocalDateTime.of(2026, 12, 1, 17, 0), first?.key)
        assertEquals("Yağmur ve fırtına 18:00 civarı, %80", second?.text)
    }

    // ---------- Zamanlama ----------

    @Test
    fun timesEncoding() {
        assertEquals(listOf(1200, 1260), RainPlanner.decodeTimes(null))
        assertEquals(emptyList(), RainPlanner.decodeTimes(""))
        assertEquals("1080,1200,1260", RainPlanner.encodeTimes(listOf(1260, 1200, 1200, 1080, -5, 3000)))
        assertEquals(4, RainPlanner.clean(listOf(1, 2, 3, 4, 5, 6)).size)
        assertEquals("20:05", RainPlanner.hm(1205))
    }

    @Test
    fun nextOccurrence() {
        val n = LocalDateTime.of(2026, 12, 1, 20, 30)
        assertEquals(LocalDateTime.of(2026, 12, 1, 21, 0), RainPlanner.nextAt(21 * 60, n))
        assertEquals(LocalDateTime.of(2026, 12, 2, 20, 0), RainPlanner.nextAt(20 * 60, n))
        assertEquals(LocalDateTime.of(2026, 12, 2, 20, 0), RainPlanner.nextAt(20 * 60, LocalDateTime.of(2026, 12, 1, 20, 0)))
    }

    @Test
    fun nextSoonSlot() {
        assertEquals(LocalDateTime.of(2026, 12, 1, 15, 0), RainPlanner.nextSoon(LocalDateTime.of(2026, 12, 1, 14, 20)))
        assertEquals(LocalDateTime.of(2026, 12, 1, 7, 0), RainPlanner.nextSoon(LocalDateTime.of(2026, 12, 1, 3, 10)))
        assertEquals(LocalDateTime.of(2026, 12, 1, 22, 0), RainPlanner.nextSoon(LocalDateTime.of(2026, 12, 1, 21, 59)))
        assertEquals(LocalDateTime.of(2026, 12, 2, 7, 0), RainPlanner.nextSoon(LocalDateTime.of(2026, 12, 1, 22, 0)))
    }

    @Test
    fun windowValidity() {
        assertTrue(RainPlanner.validWindow(7, 21))
        assertFalse(RainPlanner.validWindow(21, 7))
        assertFalse(RainPlanner.validWindow(7, 7))
        assertTrue(RainPlanner.validWindow(0, 24))
    }

    @Test
    fun summaryNoRainShowsWindowAndPeak() {
        val d = tomorrow(mapOf(10 to Triple(20, 0.0, 3)))
        val r = RainPlanner.tomorrowResult(d, s, now)
        assertEquals(20, r.peak)
        assertEquals("yarın 07–21 yağmur yok (en yüksek %20)", r.summary)
    }

    @Test
    fun summaryPeakIgnoresHoursOutsideWindow() {
        val d = tomorrow(mapOf(3 to Triple(45, 0.0, 3), 12 to Triple(15, 0.0, 3)))
        assertEquals(15, RainPlanner.tomorrowResult(d, s, now).peak)
    }

    @Test
    fun summaryRain() {
        val d = tomorrow(wet(8, 9, 10))
        assertEquals("yarın 08:00–11:00 yağmur, %80", RainPlanner.tomorrowResult(d, s, now).summary)
        val t = tomorrow(mapOf(14 to Triple(70, 0.0, 95)))
        assertEquals("yarın 14:00–15:00 yağmur ve fırtına, %70", RainPlanner.tomorrowResult(t, s, now).summary)
    }

    private fun today(rain: Map<Int, Triple<Int, Double, Int>> = emptyMap()): List<RainHour> =
        (0..23).map { h ->
            val r = rain[h] ?: Triple(10, 0.0, 3)
            RainHour(LocalDateTime.of(2026, 12, 1, h, 0), r.first, r.second, r.third)
        }

    @Test
    fun todayForecastOnlyRemainingHours() {
        val d = today(wet(5, 6, 21, 22, p = 60))
        val f = RainPlanner.todayForecast(d + tomorrow(), s, LocalDateTime.of(2026, 12, 1, 20, 30))
        assertEquals(1, f.blocks.size)
        val row = RainPlanner.panelRow("Bugün", f, false)
        assertEquals(PanelRow("Bugün", "21:00–23:00 · %60", true), row)
    }

    @Test
    fun todayCurrentHourCounts() {
        val f = RainPlanner.todayForecast(today(wet(20)), s, LocalDateTime.of(2026, 12, 1, 20, 59))
        assertEquals("20:00–21:00 · %80", RainPlanner.panelRow("Bugün", f, false).text)
    }

    @Test
    fun panelNoRainAndNoData() {
        val f = RainPlanner.todayForecast(today(), s, now)
        assertEquals(PanelRow("Bugün", "Yağmur yok", false), RainPlanner.panelRow("Bugün", f, false))
        val tf = RainPlanner.tomorrowForecast(tomorrow(mapOf(9 to Triple(20, 0.0, 3))), s, now)
        assertEquals("Yağmur yok (en yüksek %20)", RainPlanner.panelRow("Yarın", tf, true).text)
        val none = RainPlanner.todayForecast(emptyList(), s, now)
        assertEquals("Veri yok", RainPlanner.panelRow("Bugün", none, false).text)
    }

    @Test
    fun panelTomorrowUsesWindowAndShowsThreeBlocks() {
        val d = tomorrow(wet(2, 8, 10, 12, 14, 16, p = 55))
        val f = RainPlanner.tomorrowForecast(d, s, now)
        assertEquals(5, f.blocks.size)
        val text = RainPlanner.panelRow("Yarın", f, true).text
        assertEquals("08:00–09:00 · %55, 10:00–11:00 · %55, 12:00–13:00 · %55 …", text)
    }

    @Test
    fun panelTwoBlocksFormat() {
        val d = tomorrow(mapOf(13 to Triple(40, 0.0, 3), 14 to Triple(40, 0.0, 3), 18 to Triple(55, 0.0, 3)))
        val f = RainPlanner.tomorrowForecast(d, s.copy(threshold = 40), now)
        assertEquals("13:00–15:00 · %40, 18:00–19:00 · %55", RainPlanner.panelRow("Yarın", f, true).text)
    }

    @Test
    fun next24StartsAtCurrentHour() {
        val pts = today() + tomorrow()
        val n = RainPlanner.next24(pts, LocalDateTime.of(2026, 12, 1, 20, 40))
        assertEquals(24, n.size)
        assertEquals(LocalDateTime.of(2026, 12, 1, 20, 0), n.first().time)
        assertEquals(LocalDateTime.of(2026, 12, 2, 19, 0), n.last().time)
    }

    @Test
    fun next24ShortData() {
        val n = RainPlanner.next24(today(), LocalDateTime.of(2026, 12, 1, 20, 0))
        assertEquals(4, n.size)
        assertEquals(listOf(0), RainPlanner.stripLabelIndexes(4))
        assertEquals(listOf(0, 6, 12, 18), RainPlanner.stripLabelIndexes(24))
    }
}
