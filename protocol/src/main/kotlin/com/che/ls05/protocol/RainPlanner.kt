package com.che.ls05.protocol

import java.time.LocalDate
import java.time.LocalDateTime

/** Bir saatlik tahmin. [time] yerel saat (Open-Meteo timezone=auto), [probability] yüzde, [mm] yağış miktarı. */
data class RainHour(val time: LocalDateTime, val probability: Int, val mm: Double, val code: Int)

/** Yağmur uyarısı ayarları. [endHour] pencereye dahil değildir (07-21: 07:00..20:59). */
data class RainSettings(
    val startHour: Int = RainPlanner.DEFAULT_START,
    val endHour: Int = RainPlanner.DEFAULT_END,
    val threshold: Int = RainPlanner.DEFAULT_THRESHOLD,
    val notifyNone: Boolean = false,
    val soonLeadHours: Int = 1,
)

/** Gönderilecek uyarı. [key] aynı uyarının tekrarını engellemek içindir. */
data class RainAlert(val text: String, val key: String, val rain: Boolean)

/**
 * Yarın kontrolünün sonucu: [hasData] pencerede hiç saat yoksa false (veri eksik, "yağmur yok" denmez).
 * [peak] penceredeki en yüksek yağış olasılığı (yüzde). [summary] neyin kontrol edildiğini söyler (durum satırı için).
 */
data class TomorrowResult(
    val hasData: Boolean, val rainy: Boolean, val text: String,
    val peak: Int = 0, val summary: String = "",
)

/** Bir günün yağmur özeti (ekrandaki "Yağmur tahmini" paneli). [blocks] tamamı; ekranda en çok [RainPlanner.PANEL_BLOCKS]. */
class DayForecast(val hasData: Boolean, val blocks: List<RainPlanner.Block>, val peak: Int)

/** Panelde bir satır: [label] "Bugün"/"Yarın", [text] sağ taraf, [rainy] vurgu için. */
data class PanelRow(val label: String, val text: String, val rainy: Boolean)

/**
 * Yağmur uyarısı mantığı. Android'e bağlı değildir; saatler yerel saat olarak verilir.
 * Yağmurlu saat: yağış olasılığı >= eşik, ya da yağış >= 0,3 mm, ya da hava kodu yağmur/sağanak/gök gürültüsü.
 */
object RainPlanner {
    const val DEFAULT_START = 7
    const val DEFAULT_END = 21
    const val DEFAULT_THRESHOLD = 50
    const val MM_LIMIT = 0.3
    const val MAX_TIMES = 4
    const val MAX_RANGES = 2
    const val PANEL_BLOCKS = 3
    const val STRIP_HOURS = 24
    val THRESHOLDS = listOf(40, 50, 60, 70)
    val LEADS = listOf(1, 2, 3)
    val DEFAULT_TIMES = listOf(20 * 60, 21 * 60)
    const val SOON_FIRST_HOUR = 7
    const val SOON_LAST_HOUR = 22

    fun isRainCode(code: Int): Boolean = code in 51..67 || code in 80..82 || code in 95..99
    fun isThunderCode(code: Int): Boolean = code in 95..99

    fun isRainy(h: RainHour, threshold: Int): Boolean =
        h.probability >= threshold || h.mm >= MM_LIMIT || isRainCode(h.code)

    /** Open-Meteo saatlik dizilerinden saat listesi. Zamanı okunamayan satır atlanır; eksik değer 0 sayılır. */
    fun points(times: List<String>, prob: List<Int?>, mm: List<Double?>, codes: List<Int?>): List<RainHour> {
        val out = ArrayList<RainHour>()
        for (i in times.indices) {
            val t = try { LocalDateTime.parse(times[i]) } catch (e: Exception) { continue }
            out += RainHour(t, prob.getOrNull(i) ?: 0, mm.getOrNull(i) ?: 0.0, codes.getOrNull(i) ?: 0)
        }
        return out
    }

    /** Art arda yağmurlu saatlerin bloğu. [endHour] bloğun bittiği saat (son saat + 1). */
    class Block(val start: LocalDateTime, val endHour: Int, val maxProb: Int, val thunder: Boolean)

    fun blocks(hours: List<RainHour>, threshold: Int): List<Block> {
        val out = ArrayList<Block>()
        var cur: MutableList<RainHour>? = null
        fun close() {
            val c = cur ?: return
            out += Block(c.first().time, c.last().time.hour + 1, c.maxOf { it.probability }, c.any { isThunderCode(it.code) })
            cur = null
        }
        for (h in hours.sortedBy { it.time }) {
            if (!isRainy(h, threshold)) { close(); continue }
            val c = cur
            if (c != null && c.last().time.plusHours(1) == h.time) c += h
            else { close(); cur = mutableListOf(h) }
        }
        close()
        return out
    }

    fun hour(h: Int): String = String.format("%02d:00", h)
    fun hm(minuteOfDay: Int): String = String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

    private fun probText(p: Int) = if (p > 0) ", %$p" else ""

    /** Yarının penceresindeki saatler (başlangıç dahil, bitiş hariç). */
    fun tomorrowWindow(points: List<RainHour>, s: RainSettings, now: LocalDateTime): List<RainHour> {
        val day = now.toLocalDate().plusDays(1)
        return points.filter { it.time.toLocalDate() == day && it.time.hour >= s.startHour && it.time.hour < s.endHour }
    }

    fun tomorrowResult(points: List<RainHour>, s: RainSettings, now: LocalDateTime): TomorrowResult {
        val win = tomorrowWindow(points, s, now)
        if (win.isEmpty()) return TomorrowResult(false, false, "")
        val bl = blocks(win, s.threshold)
        val peak = peak(win)
        if (bl.isEmpty()) {
            return TomorrowResult(true, false, "Yarın yağmur beklenmiyor", peak,
                "yarın ${windowLabel(s)} yağmur yok (en yüksek %$peak)")
        }
        val shown = bl.take(MAX_RANGES).joinToString(" ve ") { "${hour(it.start.hour)}–${hour(it.endHour)}" }
        val more = if (bl.size > MAX_RANGES) " …" else ""
        val thunder = bl.any { it.thunder }
        val head = if (thunder) "Yarın yağmur ve fırtına: " else "Yarın yağmur: "
        val maxProb = bl.maxOf { it.maxProb }
        val kind = if (thunder) "yağmur ve fırtına" else "yağmur"
        return TomorrowResult(true, true, head + shown + more + probText(maxProb), peak,
            "yarın $shown$more $kind${probText(maxProb)}")
    }

    /** Saatler içindeki en yüksek yağış olasılığı (yüzde); boşsa 0. */
    fun peak(hours: List<RainHour>): Int = hours.maxOfOrNull { it.probability } ?: 0

    /** "07–21" gibi kısa pencere etiketi. */
    fun windowLabel(s: RainSettings): String = String.format("%02d–%02d", s.startHour, s.endHour)

    /** [day] gününde [fromHour] (dahil) ile [toHour] (hariç) arası blokları ve en yüksek olasılığı verir. */
    fun dayForecast(points: List<RainHour>, day: LocalDate, fromHour: Int, toHour: Int, threshold: Int): DayForecast {
        val win = points.filter { it.time.toLocalDate() == day && it.time.hour >= fromHour && it.time.hour < toHour }
        return DayForecast(win.isNotEmpty(), blocks(win, threshold), peak(win))
    }

    /** Bugünün kalan saatleri (şimdiki saat dahil, gece yarısına kadar). */
    fun todayForecast(points: List<RainHour>, s: RainSettings, now: LocalDateTime): DayForecast =
        dayForecast(points, now.toLocalDate(), now.hour, 24, s.threshold)

    /** Yarının, uyarılarla aynı saat penceresi. */
    fun tomorrowForecast(points: List<RainHour>, s: RainSettings, now: LocalDateTime): DayForecast =
        dayForecast(points, now.toLocalDate().plusDays(1), s.startHour, s.endHour, s.threshold)

    /** "21:00–23:00 · %60"; olasılık 0 ise yüzde yazılmaz. */
    fun blockText(b: Block): String = "${hour(b.start.hour)}–${hour(b.endHour)}" + (if (b.maxProb > 0) " · %${b.maxProb}" else "")

    /** Panel satırı. Yağmur varsa en çok [PANEL_BLOCKS] blok; yoksa "Yağmur yok" (yarın için en yüksek olasılıkla). */
    fun panelRow(label: String, f: DayForecast, showPeak: Boolean): PanelRow {
        if (!f.hasData) return PanelRow(label, "Veri yok", false)
        if (f.blocks.isEmpty()) {
            return PanelRow(label, if (showPeak) "Yağmur yok (en yüksek %${f.peak})" else "Yağmur yok", false)
        }
        val more = if (f.blocks.size > PANEL_BLOCKS) " …" else ""
        return PanelRow(label, f.blocks.take(PANEL_BLOCKS).joinToString(", ") { blockText(it) } + more, true)
    }

    /** Önümüzdeki 24 saat: şimdiki saatten başlar, en çok [STRIP_HOURS] saat. */
    fun next24(points: List<RainHour>, now: LocalDateTime): List<RainHour> {
        val from = now.withMinute(0).withSecond(0).withNano(0)
        return points.filter { !it.time.isBefore(from) }.sortedBy { it.time }.take(STRIP_HOURS)
    }

    /** Şeritte saat etiketi konacak sıralar: her 6 saatte bir. */
    fun stripLabelIndexes(count: Int): List<Int> = (0 until count step 6).toList()

    /** Akşam uyarısı. Yağmur yoksa yalnızca [RainSettings.notifyNone] açıksa uyarı verir; veri yoksa null. */
    fun tomorrow(points: List<RainHour>, s: RainSettings, now: LocalDateTime): RainAlert? {
        val r = tomorrowResult(points, s, now)
        if (!r.hasData || (!r.rainy && !s.notifyNone)) return null
        return RainAlert(r.text, "tomorrow:" + now.toLocalDate().plusDays(1), r.rainy)
    }

    /**
     * Gün içi uyarı: bugün, şimdiden sonraki [RainSettings.soonLeadHours] saat içinde başlayan yağmur bloğu.
     * Zaten süren blok sayılmaz. [lastKey] aynı blok için daha önce gönderilen anahtardır.
     */
    fun soon(points: List<RainHour>, s: RainSettings, now: LocalDateTime, lastKey: String?): RainAlert? {
        val today = points.filter { it.time.toLocalDate() == now.toLocalDate() }
        val limit = now.plusHours(s.soonLeadHours.toLong())
        val b = blocks(today, s.threshold).firstOrNull { it.start.isAfter(now) && !it.start.isAfter(limit) } ?: return null
        val key = "soon:" + b.start
        if (key == lastKey) return null
        val head = if (b.thunder) "Yağmur ve fırtına" else "Yağmur"
        return RainAlert("$head ${hour(b.start.hour)} civarı${probText(b.maxProb)}", key, true)
    }

    // ---------- Zamanlama ----------

    /** Kayıtlı akşam saatleri (gece yarısından dakika). null: hiç kaydedilmemiş, varsayılan. Boş dizge: kullanıcı hepsini sildi. */
    fun decodeTimes(s: String?): List<Int> =
        if (s == null) DEFAULT_TIMES else clean(s.split(',').mapNotNull { it.trim().toIntOrNull() })

    fun encodeTimes(list: List<Int>): String = clean(list).joinToString(",")

    fun clean(list: List<Int>): List<Int> = list.filter { it in 0..1439 }.distinct().sorted().take(MAX_TIMES)

    /** Verilen günlük saatin şimdiden sonraki ilk oluşu. */
    fun nextAt(minuteOfDay: Int, now: LocalDateTime): LocalDateTime {
        val t = now.toLocalDate().atStartOfDay().plusMinutes(minuteOfDay.toLong())
        return if (t.isAfter(now)) t else t.plusDays(1)
    }

    /** Gün içi kontrolün sonraki saat başı (07:00-22:00 arası). */
    fun nextSoon(now: LocalDateTime): LocalDateTime {
        var t = now.withMinute(0).withSecond(0).withNano(0).plusHours(1)
        while (t.hour < SOON_FIRST_HOUR || t.hour > SOON_LAST_HOUR) t = t.plusHours(1)
        return t
    }

    /** Ayarlar geçerli mi (başlangıç < bitiş). */
    fun validWindow(start: Int, end: Int): Boolean = start in 0..22 && end in 1..24 && start < end
}
