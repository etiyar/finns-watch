package com.che.ls05

import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.che.ls05.protocol.RainPlanner

/**
 * Hava ekranındaki "Uyarı ayarları" bölümünün içeriği: yağmur uyarısı. Her değişiklik anında kaydedilir ve alarmlar yeniden kurulur.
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

    private val tryButton = ui.tonal("Şimdi dene") { tryNow() }

    init {
        ui.add(view, master.view)

        ui.add(details, ui.divider(), height = ui.dp(1))
        ui.add(details, ui.text("Uyarı saatleri", 15f), topDp = 12)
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
            "Silmek için × işaretine dokun. En çok ${RainPlanner.MAX_TIMES} saat."
        } else {
            "Tam zamanlı alarm izni yok; saatler ±10 dk oynayabilir. Silmek için × işaretine dokun."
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
    }

    private fun refreshChips() {
        chips.removeAllViews()
        val times = Prefs.rainTimes(act)
        for (m in times) {
            ui.add(chips, timeChip(m), width = Ui.WRAP, leftDp = if (chips.childCount == 0) 0 else 8)
        }
        if (times.size < RainPlanner.MAX_TIMES) {
            val add = ui.chip("+ Saat ekle") { addTime() }
            ui.add(chips, add, width = Ui.WRAP, leftDp = if (chips.childCount == 0) 0 else 8)
        }
    }

    /** Saat kapsülü: saat yazısı ve silmek için küçük ×. Kapsülün kendisine dokunmak bir şey yapmaz. */
    private fun timeChip(minute: Int): View {
        val box = ui.horizontal()
        box.gravity = Gravity.CENTER_VERTICAL
        box.minimumHeight = ui.dp(44)
        val pill = ui.horizontal()
        pill.background = ui.round(ui.color(R.color.accent_bg), 18)
        val label = ui.text(RainPlanner.hm(minute), 13f, R.color.accent_text, bold = true)
        label.minWidth = ui.dp(48)
        label.gravity = Gravity.CENTER
        ui.add(pill, label, width = Ui.WRAP, height = ui.dp(36), leftDp = 0)
        (label.layoutParams as LinearLayout.LayoutParams).leftMargin = ui.dp(14)
        val x = ui.text("×", 18f, R.color.accent_text, bold = true)
        x.gravity = Gravity.CENTER
        x.contentDescription = "${RainPlanner.hm(minute)} uyarısını sil"
        x.background = ui.pressable(18)
        x.isClickable = true
        x.isFocusable = true
        x.setOnClickListener { confirmRemove(minute) }
        pill.addView(x, LinearLayout.LayoutParams(ui.dp(40), ui.dp(36)))
        box.addView(pill, LinearLayout.LayoutParams(Ui.WRAP, ui.dp(36)))
        return box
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
