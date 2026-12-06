package com.che.ls05

import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.che.ls05.protocol.WeatherCodes
import com.che.ls05.protocol.WeatherForecast
import com.che.ls05.protocol.WeatherSummary
import java.time.LocalDateTime

/**
 * Hava ekranı (tam ekran sayfa): başlık, 48 saatlik şerit, 7 günlük liste, uyarı ayarları ve son güncelleme.
 * Veri tek önbellekten ([WeatherSync.cached]) okunur; ağa yalnızca yenilemede çıkılır.
 * Şehir adı ve hava değerleri loga yazılmaz.
 */
class WeatherScreen(private val act: MainActivity) {

    private val ui = act.ui
    private val rain = RainSection(act)

    val view: LinearLayout = ui.vertical()

    // Boş durum
    private val emptyCard: LinearLayout = ui.card(padDp = 16)
    private val emptyTitle: TextView = ui.text("", 17f, R.color.text, bold = true)
    private val emptyBody: TextView = ui.caption("")
    private val emptyButton: Button

    // Dolu durum
    private val content: LinearLayout = ui.vertical()
    private val cityName: TextView = ui.text("", 20f, R.color.text, bold = true)
    private val tempText: TextView = ui.text("", 64f, R.color.text)
    private val glyph = WeatherGlyphView(act)
    private val condition: TextView = ui.text("", 17f, R.color.text)
    private val range: TextView = ui.caption("")
    private val feels: TextView = ui.caption("")
    private val summary: TextView = ui.text("", 15f, R.color.accent_text, bold = true)
    private val strip = HourlyStripView(act)
    private val stripScroll = HorizontalScrollView(act)
    private val weekBox: LinearLayout = ui.vertical()
    private val alerts: Collapsible = ui.collapsible("Uyarı ayarları", null, R.drawable.ic_rain, open = false)
    private val updated: TextView = ui.caption("")

    private var open = false
    private var loading = false
    private var pull: PullRefreshLayout? = null

    init {
        // Boş durum
        emptyButton = ui.filled("") { onEmptyAction() }
        ui.add(emptyCard, emptyTitle)
        ui.add(emptyCard, emptyBody, topDp = 6)
        ui.add(emptyCard, emptyButton, topDp = 14, width = Ui.WRAP)
        ui.add(view, emptyCard, topDp = 8)

        // Başlık
        val cityRow = ui.horizontal()
        cityRow.background = ui.pressable(12)
        cityRow.isClickable = true
        cityRow.isFocusable = true
        cityRow.contentDescription = "Şehri değiştir"
        cityRow.setOnClickListener { act.watch.pickCity() }
        cityName.maxLines = 1
        cityName.ellipsize = android.text.TextUtils.TruncateAt.END
        ui.add(cityRow, cityName, width = Ui.WRAP)
        ui.icon(R.drawable.ic_chevron, R.color.text2)?.let {
            it.rotation = 90f
            ui.add(cityRow, it, width = ui.dp(18), height = ui.dp(18), leftDp = 4)
        }
        val cityWrap = ui.horizontal()
        ui.add(cityWrap, cityRow, width = Ui.WRAP, height = ui.dp(44))
        ui.add(content, cityWrap)

        val tempRow = ui.horizontal()
        tempText.includeFontPadding = false
        val left = ui.vertical()
        ui.add(left, tempText)
        ui.add(left, condition, topDp = 4)
        ui.add(left, range, topDp = 4)
        ui.add(left, feels, topDp = 2)
        ui.add(tempRow, left, width = 0, weight = 1f)
        ui.add(tempRow, glyph, width = ui.dp(72), height = ui.dp(72))
        ui.add(content, tempRow, topDp = 4)
        ui.add(content, summary, topDp = 12)

        // 48 saat
        val hourly = ui.card(padDp = 0, padVDp = 12)
        val hourlyTitle = ui.cardTitle("48 saat")
        hourlyTitle.setPadding(ui.dp(16), 0, ui.dp(16), 0)
        ui.add(hourly, hourlyTitle)
        stripScroll.isHorizontalScrollBarEnabled = false
        stripScroll.overScrollMode = View.OVER_SCROLL_NEVER
        stripScroll.addView(strip)
        ui.add(hourly, stripScroll, topDp = 8)
        ui.add(content, hourly, topDp = 16)

        // 7 gün
        val week = ui.card(padDp = 16, padVDp = 12)
        ui.add(week, ui.cardTitle("7 günlük tahmin"))
        ui.add(week, weekBox, topDp = 4)
        ui.add(content, week, topDp = 12)

        // Uyarı ayarları
        ui.add(alerts.content, rain.view)
        ui.add(content, alerts.view, topDp = 12)

        // Son güncelleme
        val foot = ui.horizontal()
        ui.add(foot, updated, width = 0, weight = 1f)
        ui.add(foot, ui.iconButton(R.drawable.ic_sync, "Yenile") { manualRefresh() }, width = ui.dp(48), height = ui.dp(48))
        ui.add(content, foot, topDp = 8)
        ui.add(view, content)
    }

    /** Sayfayı açar; veri bir saatten eskiyse yeniler. */
    fun open() {
        render()
        act.showScreen("Hava durumu", view, wrap = { sv ->
            PullRefreshLayout(act, sv).also { p ->
                pull = p
                p.onRefresh = { startRefresh() }
            }
        }, onClose = { open = false; pull = null })
        open = true
        if (canFetch()) {
            loading = true
            renderFooter()
            WeatherSync.refresh(act, force = false) { err ->
                view.post {
                    loading = false
                    if (err != null) act.toast(err)
                    if (open) render()
                }
            }
        }
    }

    /** Ayar ya da veri değişti: sayfa açıksa yeniden çizer. */
    fun refresh() {
        if (open) render()
    }

    private fun canFetch(): Boolean = Prefs.weatherEnabled(act) && Prefs.weatherLat(act) != null

    private fun startRefresh(): Boolean {
        if (!canFetch()) { act.toast("Önce hava durumunu aç ve şehir seç."); return false }
        loading = true
        renderFooter()
        WeatherSync.refresh(act, force = true) { err ->
            view.post {
                loading = false
                pull?.setRefreshing(false)
                if (err != null) act.toast(err)
                if (open) render()
            }
        }
        return true
    }

    private fun manualRefresh() {
        if (startRefresh()) pull?.setRefreshing(true)
    }

    private fun onEmptyAction() {
        if (!canFetch()) act.watch.pickCity() else manualRefresh()
    }

    private fun showEmpty(title: String, body: String, action: String) {
        emptyCard.visibility = View.VISIBLE
        content.visibility = View.GONE
        emptyTitle.text = title
        emptyBody.text = body
        emptyButton.text = action
    }

    private fun render() {
        if (!canFetch()) {
            showEmpty(
                if (!Prefs.weatherEnabled(act)) "Hava durumu kapalı" else "Şehir seçilmedi",
                "Şehir seçince hava Open-Meteo'dan alınır. Yalnızca açıkken internete çıkılır.",
                "Şehir seç",
            )
            return
        }
        val f: WeatherForecast? = WeatherSync.cached(act)?.takeIf { it.hourly.isNotEmpty() }
        if (f == null) {
            showEmpty(
                "Veri henüz alınmadı",
                if (loading) "Alınıyor…" else "Yenilemek için düğmeye dokun ya da sayfayı aşağı çek.",
                "Yenile",
            )
            return
        }
        emptyCard.visibility = View.GONE
        content.visibility = View.VISIBLE
        val now = LocalDateTime.now()
        val today = f.today

        cityName.text = Prefs.weatherCityName(act).ifEmpty { "Hava durumu" }
        tempText.text = "${Math.round(f.current.temp)}°"
        glyph.set(f.current.wmo, f.current.isDay)
        val code = if (f.current.isDay) f.currentCode else WeatherCodes.nightCode(f.currentCode)
        condition.text = WeatherCodes.label(code)
        range.text = if (today != null) "En yüksek ${Math.round(today.high)}° · en düşük ${Math.round(today.low)}°" else ""
        feels.text = "Hissedilen ${Math.round(f.current.apparent)}°"
        val threshold = Prefs.rainThreshold(act)
        val sentence = WeatherSummary.sentence(f.hourly, now, threshold)
        summary.text = sentence
        summary.visibility = if (sentence.isEmpty()) View.GONE else View.VISIBLE

        val hours = f.nextHours(now)
        val sun = ArrayList<Pair<LocalDateTime, Boolean>>()
        for (d in f.daily) {
            d.sunrise?.let { sun += it to true }
            d.sunset?.let { sun += it to false }
        }
        val firstShown = stripScroll.childCount == 0 || strip.measuredWidth == 0
        strip.set(hours, now, threshold, sun)
        strip.contentDescription = sentence
        if (firstShown) stripScroll.scrollTo(0, 0)

        renderWeek(f)
        rain.refresh()
        renderFooter()
    }

    private fun renderWeek(f: WeatherForecast) {
        weekBox.removeAllViews()
        val days = f.daily.take(7)
        if (days.isEmpty()) return
        val min = days.minOf { it.low }
        val max = days.maxOf { it.high }
        val today = java.time.LocalDate.now()
        for ((i, d) in days.withIndex()) {
            val row = ui.horizontal()
            row.minimumHeight = ui.dp(44)
            ui.add(row, ui.text(WeatherSummary.dayName(d.date, today), 15f), width = ui.dp(56))
            val g = WeatherGlyphView(act)
            g.set(d.wmo, true)
            ui.add(row, g, width = ui.dp(28), height = ui.dp(28))
            val pct = ui.text(if (d.probabilityMax > 0) "%${d.probabilityMax}" else "", 12f, R.color.rain_blue, bold = true)
            pct.gravity = Gravity.CENTER
            ui.add(row, pct, width = ui.dp(40))
            val lo = ui.text("${Math.round(d.low)}°", 15f, R.color.text2)
            lo.gravity = Gravity.END
            ui.add(row, lo, width = ui.dp(36))
            val bar = WeekRangeView(act)
            bar.set(d.low, d.high, min, max, if (i == 0) f.current.temp else null)
            ui.add(row, bar, width = 0, height = ui.dp(24), weight = 1f, leftDp = 8)
            val hi = ui.text("${Math.round(d.high)}°", 15f, R.color.text, bold = true)
            ui.add(row, hi, width = ui.dp(40), leftDp = 8)
            ui.add(weekBox, row)
        }
    }

    private fun renderFooter() {
        val at = Prefs.weatherFetchedAt(act)
        updated.text = when {
            loading -> "Güncelleniyor…"
            at <= 0L -> ""
            else -> {
                val t = Fmt.local(at)
                "Son güncelleme " + if (t.toLocalDate() == java.time.LocalDate.now()) Fmt.hm(t.hour, t.minute) else Fmt.dayMs(at)
            }
        }
    }
}
