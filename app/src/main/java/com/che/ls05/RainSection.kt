package com.che.ls05

import android.app.AlertDialog
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.che.ls05.protocol.RainPlanner
import java.time.LocalDateTime

/**
 * Hava durumu bölümündeki "Yağmur uyarısı" ayarları. Her değişiklik anında kaydedilir ve alarmlar yeniden kurulur.
 */
class RainSection(private val act: MainActivity) {

    private val ui = act.ui

    val view: LinearLayout = ui.vertical()

    private val master: SwitchRow = ui.switchRow(
        "Yağmur uyarısı",
        "Akşam, yarın yağmur olacaksa telefona ve saate bildirim gelir.",
        Prefs.rainOn(act),
    ) { on ->
        Prefs.setRainOn(act, on)
        changed()
    }

    private val details: LinearLayout = ui.vertical()
    private val timesSub = ui.caption("")
    private val chips: LinearLayout = ui.horizontal()
    private val windowRow: NavRow = ui.navRow(null, "Yarın için saatler", null, "") { editWindow() }
    private val threshold: Segmented = ui.segmented(
        RainPlanner.THRESHOLDS.map { "%$it" },
        RainPlanner.THRESHOLDS.indexOf(Prefs.rainThreshold(act)).coerceAtLeast(0),
    ) { i ->
        Prefs.setRainThreshold(act, RainPlanner.THRESHOLDS[i])
        changed()
    }
    private val soonRow: SwitchRow = ui.switchRow(
        "Yağmur yaklaşınca uyar",
        "Gün içinde 07:00-22:00 arası saat başı bakılır. Aynı yağmur için bir kez uyarır.",
        Prefs.rainSoonOn(act),
    ) { on ->
        Prefs.setRainSoonOn(act, on)
        changed()
    }
    private val leadBox: LinearLayout = ui.vertical()
    private val lead: Segmented = ui.segmented(
        RainPlanner.LEADS.map { "$it saat" },
        RainPlanner.LEADS.indexOf(Prefs.rainSoonLead(act)).coerceAtLeast(0),
    ) { i ->
        Prefs.setRainSoonLead(act, RainPlanner.LEADS[i])
        changed()
    }
    private val noneRow: SwitchRow = ui.switchRow(
        "Yağmur yoksa da bildir",
        "Yarın yağmur beklenmiyorsa da akşam kısa bir bildirim gelir.",
        Prefs.rainNone(act),
    ) { on ->
        Prefs.setRainNone(act, on)
        changed()
    }
    private val state = ui.caption("")

    // Yağmur tahmini paneli: uyarı açık olmasa da hava durumu ve şehir varsa görünür.
    private val panel: LinearLayout = ui.vertical()
    private val todayLabel = ui.caption("Bugün")
    private val todayText: TextView = ui.text("", 14f)
    private val tomorrowLabel = ui.caption("Yarın")
    private val tomorrowText: TextView = ui.text("", 14f)
    private val strip = RainStripView(act)
    private val panelNote = ui.caption("")
    private var loading = false
    private var lastTry = 0L
    private val tryButton = ui.tonal("Şimdi dene") { tryNow() }

    init {
        ui.add(view, ui.divider(), height = ui.dp(1), topDp = 8)
        ui.add(view, master.view, topDp = 4)

        ui.add(panel, ui.divider(), height = ui.dp(1), topDp = 4)
        ui.add(panel, ui.text("Yağmur tahmini", 15f), topDp = 12)
        val r1 = ui.horizontal()
        ui.add(r1, todayLabel, width = ui.dp(56))
        ui.add(r1, todayText, width = 0, weight = 1f)
        ui.add(panel, r1, topDp = 8)
        val r2 = ui.horizontal()
        ui.add(r2, tomorrowLabel, width = ui.dp(56))
        ui.add(r2, tomorrowText, width = 0, weight = 1f)
        ui.add(panel, r2, topDp = 6)
        ui.add(panel, strip, height = ui.dp(72), topDp = 12)
        ui.add(panel, panelNote, topDp = 4)
        ui.add(view, panel)

        ui.add(details, ui.divider(), height = ui.dp(1))
        ui.add(details, ui.text("Akşam uyarı saatleri", 15f), topDp = 12)
        ui.add(details, timesSub, topDp = 2)
        val scroll = HorizontalScrollView(act)
        scroll.isHorizontalScrollBarEnabled = false
        scroll.addView(chips)
        ui.add(details, scroll, topDp = 6)
        ui.add(details, ui.divider(), height = ui.dp(1), topDp = 8)
        ui.add(details, windowRow.view)
        ui.add(details, ui.divider(), height = ui.dp(1))
        ui.add(details, ui.text("Eşik", 15f), topDp = 12)
        ui.add(details, ui.caption("Yağmur olasılığı bu değere ulaşınca yağmurlu sayılır."), topDp = 2)
        ui.add(details, threshold.view, topDp = 8)
        ui.add(details, ui.divider(), height = ui.dp(1), topDp = 12)
        ui.add(details, soonRow.view)
        ui.add(leadBox, ui.caption("Yağmur başlamadan en çok ne kadar önce uyarılsın?"))
        ui.add(leadBox, lead.view, topDp = 6)
        ui.add(leadBox, ui.space(), height = ui.dp(8))
        ui.add(details, leadBox)
        ui.add(details, ui.divider(), height = ui.dp(1))
        ui.add(details, noneRow.view)
        ui.add(details, ui.divider(), height = ui.dp(1))
        val bottom = ui.horizontal()
        ui.add(bottom, state, width = 0, weight = 1f)
        ui.add(bottom, tryButton, width = Ui.WRAP, leftDp = 8)
        ui.add(details, bottom, topDp = 8)
        ui.add(view, details)
        refresh()
    }

    /** Ayar değişti: alarmları yeniden kur, ekranı tazele. */
    private fun changed() {
        RainAlerts.reschedule(act)
        refresh()
    }

    fun refresh() {
        master.toggle.set(Prefs.rainOn(act))
        details.visibility = if (Prefs.rainOn(act)) View.VISIBLE else View.GONE
        timesSub.text = if (RainAlerts.exactAvailable(act)) {
            "Dokununca silinir. En çok ${RainPlanner.MAX_TIMES} saat."
        } else {
            "Tam zamanlı alarm izni yok; saatler ±10 dk oynayabilir. Dokununca silinir."
        }
        refreshChips()
        windowRow.value.text = "${RainPlanner.hour(Prefs.rainStart(act))}–${RainPlanner.hour(Prefs.rainEnd(act))}"
        threshold.select(RainPlanner.THRESHOLDS.indexOf(Prefs.rainThreshold(act)).coerceAtLeast(0))
        soonRow.toggle.set(Prefs.rainSoonOn(act))
        leadBox.visibility = if (Prefs.rainSoonOn(act)) View.VISIBLE else View.GONE
        lead.select(RainPlanner.LEADS.indexOf(Prefs.rainSoonLead(act)).coerceAtLeast(0))
        noneRow.toggle.set(Prefs.rainNone(act))
        val line = RainAlerts.stateLine(act)
        val off = if (!Prefs.weatherEnabled(act) || Prefs.weatherLat(act) == null) {
            "Hava durumu kapalı ya da şehir seçilmedi; uyarı çalışmaz."
        } else null
        state.text = off ?: line ?: ""
        state.visibility = if (state.text.isEmpty()) View.GONE else View.VISIBLE
        refreshPanel()
        if (RainAlerts.forecastAvailable(act) && !RainAlerts.forecastFresh(act)) reload(force = false)
    }

    /** Paneli önbellekten çizer (ağa çıkmaz). */
    private fun refreshPanel() {
        if (!RainAlerts.forecastAvailable(act)) { panel.visibility = View.GONE; return }
        panel.visibility = View.VISIBLE
        val f = RainAlerts.cachedForecast(act)
        if (f == null) {
            todayText.text = if (loading) "Alınıyor…" else "Veri yok"
            tomorrowText.text = ""
            strip.visibility = View.GONE
            panelNote.text = ""
            return
        }
        val s = Prefs.rainSettings(act)
        val now = LocalDateTime.now()
        val today = RainPlanner.panelRow("Bugün", RainPlanner.todayForecast(f.points, s, now), showPeak = false)
        val tomorrow = RainPlanner.panelRow("Yarın", RainPlanner.tomorrowForecast(f.points, s, now), showPeak = true)
        todayText.text = today.text
        todayText.setTextColor(ui.color(if (today.rainy) R.color.accent_text else R.color.text))
        tomorrowText.text = tomorrow.text
        tomorrowText.setTextColor(ui.color(if (tomorrow.rainy) R.color.accent_text else R.color.text))
        val next = RainPlanner.next24(f.points, now)
        strip.set(next, s.threshold)
        strip.visibility = if (next.isEmpty()) View.GONE else View.VISIBLE
        val t = Fmt.local(f.at)
        val at = if (t.toLocalDate() == now.toLocalDate()) Fmt.hm(t.hour, t.minute) else Fmt.dayMs(f.at)
        panelNote.text = if (loading) "Güncelleniyor…" else "Son veri $at"
    }

    /** Tahmin verisini yeniler. [force] false ise art arda denemeler dakikada bir ile sınırlanır. */
    fun reload(force: Boolean) {
        if (!RainAlerts.forecastAvailable(act) || loading) return
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastTry < 60_000L) return
        lastTry = nowMs
        loading = true
        refreshPanel()
        RainAlerts.loadForecast(act) {
            loading = false
            refreshPanel()
        }
    }

    private fun refreshChips() {
        chips.removeAllViews()
        val times = Prefs.rainTimes(act)
        for (m in times) {
            val chip = ui.chip(RainPlanner.hm(m)) { confirmRemove(m) }
            ui.setChip(chip, true)
            ui.add(chips, chip, width = Ui.WRAP, leftDp = if (chips.childCount == 0) 0 else 8)
        }
        if (times.size < RainPlanner.MAX_TIMES) {
            val add = ui.chip("+ Saat ekle") { addTime() }
            ui.add(chips, add, width = Ui.WRAP, leftDp = if (chips.childCount == 0) 0 else 8)
        }
    }

    private fun addTime() {
        act.pickTime(20, 0) { h, m ->
            val list = Prefs.rainTimes(act)
            val at = h * 60 + m
            if (at in list) {
                act.toast("Bu saat zaten var.")
            } else {
                Prefs.setRainTimes(act, list + at)
                changed()
            }
        }
    }

    private fun confirmRemove(minute: Int) {
        val d = AlertDialog.Builder(act)
            .setTitle("Saati sil")
            .setMessage("${RainPlanner.hm(minute)} uyarısı silinsin mi?")
            .setPositiveButton("Sil") { _, _ ->
                Prefs.setRainTimes(act, Prefs.rainTimes(act) - minute)
                changed()
            }
            .setNegativeButton("Vazgeç", null)
            .create()
        act.track(d)
        d.show()
    }

    private fun editWindow() {
        val starts = (0..22).toList()
        val d = AlertDialog.Builder(act)
            .setTitle("Başlangıç saati")
            .setItems(starts.map { RainPlanner.hour(it) }.toTypedArray()) { _, i -> pickEnd(starts[i]) }
            .setNegativeButton("Vazgeç", null)
            .create()
        act.track(d)
        d.show()
    }

    private fun pickEnd(start: Int) {
        val ends = ((start + 1)..24).toList()
        val d = AlertDialog.Builder(act)
            .setTitle("Bitiş saati")
            .setItems(ends.map { RainPlanner.hour(it) }.toTypedArray()) { _, i ->
                Prefs.setRainWindow(act, start, ends[i])
                changed()
            }
            .setNegativeButton("Vazgeç", null)
            .create()
        act.track(d)
        d.show()
    }

    private fun tryNow() {
        tryButton.isEnabled = false
        state.visibility = View.VISIBLE
        state.text = "Kontrol ediliyor…"
        RainAlerts.tryNow(act) { result ->
            tryButton.isEnabled = true
            act.toast(result)
            refresh()
        }
    }
}
