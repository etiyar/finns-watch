package com.che.ls05.protocol

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchWeatherPlanTest {
    private val day = LocalDate.of(2026, 12, 6)

    private fun forecast(curWmo: Int, isDay: Boolean, dayWmos: List<Int>): WeatherForecast {
        val daily = dayWmos.mapIndexed { i, w ->
            WxDay(day.plusDays(i.toLong()), w, 10.0 + i, 2.0, 0, null, null, 0.0)
        }
        return WeatherForecast(WxCurrent(7.4, 5.0, curWmo, 5.0, isDay), emptyList(), daily, 0L)
    }

    @Test
    fun nightMapping() {
        assertEquals(13, WeatherCodes.nightCode(UteWeather.SUNNY))
        assertEquals(14, WeatherCodes.nightCode(UteWeather.PARTLY_CLOUDY))
        assertEquals(14, WeatherCodes.nightCode(UteWeather.CLOUDY))
        assertEquals(15, WeatherCodes.nightCode(UteWeather.SHOWERS))
        assertEquals(15, WeatherCodes.nightCode(UteWeather.DRIZZLE))
        assertEquals(15, WeatherCodes.nightCode(UteWeather.HEAVY_RAIN))
        assertEquals(UteWeather.SNOW, WeatherCodes.nightCode(UteWeather.SNOW))
        assertEquals(UteWeather.THUNDER, WeatherCodes.nightCode(UteWeather.THUNDER))
        assertEquals(UteWeather.HAZE, WeatherCodes.nightCode(UteWeather.HAZE))
    }

    @Test
    fun daytimeKeepsCode() {
        val f = forecast(0, true, List(7) { 3 })
        val w = WatchWeatherPlan.select(f, day.atTime(14, 0))!!
        assertEquals(UteWeather.SUNNY, w.days[0].code)
        assertEquals(7, w.current)
    }

    @Test
    fun nightBeforeEveningUsesNightFrame() {
        val f = forecast(0, false, List(7) { 3 })
        assertEquals(13, WatchWeatherPlan.select(f, day.atTime(5, 30))!!.days[0].code)
        assertEquals(13, WatchWeatherPlan.select(f, day.atTime(19, 59))!!.days[0].code)
    }

    @Test
    fun eveningUsesTomorrowWithoutNightMapping() {
        // Yarın güneşli (0), şimdi gece bulutlu: 20:00'den sonra yarının güneşli kodu, gece karesi değil.
        val f = forecast(3, false, listOf(3, 0, 3, 3, 3, 3, 3))
        val w = WatchWeatherPlan.select(f, day.atTime(20, 0))!!
        assertEquals(UteWeather.SUNNY, w.days[0].code)
        assertEquals(7, w.current)
        assertEquals(10, w.days[0].high)
        assertEquals(UteWeather.CLOUDY, w.days[1].code)
        assertEquals(UteWeather.SUNNY, WatchWeatherPlan.select(f, day.atTime(23, 59))!!.days[0].code)
    }

    @Test
    fun pickCodeBoundaries() {
        val at = { h: Int -> LocalDateTime.of(2026, 12, 6, h, 0) }
        assertEquals(14, WatchWeatherPlan.pickCode(UteWeather.CLOUDY, false, UteWeather.SUNNY, at(19)))
        assertEquals(UteWeather.SUNNY, WatchWeatherPlan.pickCode(UteWeather.CLOUDY, false, UteWeather.SUNNY, at(WatchWeatherPlan.EVENING_HOUR)))
        // Yarın verisi yoksa şimdiki kod (gece eşlemeli) kullanılır.
        assertEquals(14, WatchWeatherPlan.pickCode(UteWeather.CLOUDY, false, null, at(21)))
    }

    @Test
    fun missingDailyGivesNull() {
        assertNull(WatchWeatherPlan.select(forecast(0, true, emptyList()), day.atTime(10, 0)))
    }

    @Test
    fun hoursStrip() {
        val hours = (0 until 60).map { WxHour(day.atStartOfDay().plusHours(it.toLong()), 1.0, 0, 0.0, 0, true) }
        val f = WeatherForecast(WxCurrent(1.0, 1.0, 0, 0.0, true), hours, emptyList(), 0L)
        val s = f.nextHours(day.atTime(10, 30))
        assertEquals(48, s.size)
        assertEquals(10, s.first().time.hour)
    }
}

class GeoLabelTest {
    @Test
    fun skipsEmptyAndDuplicates() {
        assertEquals("Muratpaşa · Antalya", GeoLabel.build("Muratpaşa", "", "Antalya"))
        assertEquals("Antalya", GeoLabel.build("Antalya", "Antalya", "Antalya"))
        assertEquals("Kadıköy · İstanbul", GeoLabel.build("Kadıköy", "İstanbul", null))
        assertEquals("Çankaya · Ankara · İç Anadolu", GeoLabel.build("Çankaya", "Ankara", "İç Anadolu"))
        assertEquals("Ankara", GeoLabel.build("Ankara", null, "null"))
    }
}
