package com.che.ls05

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Saat > Kadranlar ızgarası: 3 sütun, her döşemede önizleme ve ad. Durum yazısı yalnızca durum varsa:
 * etkin kadranda "Saatte" (Band 8: "Etkin"), yüklenirken "Yükleniyor %N", derlenemediyse "Derlenemedi".
 * Diğer kartlarda yazı yoktur ama satır yeri ayrılır; kart yükseklikleri tutarlı kalır.
 * Etkinin çerçevesi 2 dp yeşil; diğerlerinde çerçeve yok. LS05 (yuvarlak) ve Band 8 (dikdörtgen) galerisi ortak kullanır.
 */
object FaceGrid {

    class Tile(
        val id: String,
        val name: String,
        val state: String,
        val active: Boolean,
        val preview: View,
        val previewW: Int,
        val previewH: Int,
        val onClick: () -> Unit,
    )

    /** Döşemeleri kurar; kimlik → durum yazısı görünümü (ilerleme sırasında yazıyı güncellemek için). */
    fun build(ui: Ui, grid: LinearLayout, tiles: List<Tile>): Map<String, TextView> {
        val states = LinkedHashMap<String, TextView>()
        var row: LinearLayout? = null
        tiles.forEachIndexed { i, t ->
            if (i % 3 == 0) {
                // Taban çizgisi hizası kapalı; döşemeler kendi yüksekliğinde (satır yüksekliği içerikten).
                row = LinearLayout(ui.c).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
                ui.add(grid, row!!, topDp = if (i == 0) 0 else 12)
            }
            ui.add(row!!, tile(ui, t, states), width = 0, height = Ui.WRAP, weight = 1f, leftDp = if (i % 3 == 0) 0 else 12)
        }
        val rest = tiles.size % 3
        if (rest != 0) repeat(3 - rest) { ui.add(row!!, ui.space(), width = 0, height = ui.dp(1), weight = 1f, leftDp = 12) }
        grid.requestLayout()
        return states
    }

    /** Durum yazısını ayarlar; boşken satır görünmez ama yer tutar. */
    fun setState(ui: Ui, v: TextView, text: String, active: Boolean) {
        v.text = if (text.isEmpty()) " " else text
        v.setTextColor(ui.color(if (active) R.color.accent_text else R.color.text2))
    }

    private fun tile(ui: Ui, t: Tile, states: MutableMap<String, TextView>): View {
        val col = ui.vertical()
        col.gravity = Gravity.CENTER_HORIZONTAL
        // Yalnızca etkin döşemenin 2 dp yeşil çerçevesi var; diğerlerinde çerçeve yok (kart içinde halka görünümü olmasın).
        val shape = ui.round(ui.color(R.color.card), 18)
        if (t.active) shape.setStroke(ui.dp(2), ui.color(R.color.accent))
        col.background = ui.ripple(shape, null)
        col.setPadding(ui.dp(6), ui.dp(12), ui.dp(6), ui.dp(10))
        col.isClickable = true
        col.isFocusable = true
        col.setOnClickListener { t.onClick() }
        // Basınca 0.97'ye küçülür, bırakınca 100 ms'de döner (animasyonlar kapalıysa yok).
        ui.pressScale(col)
        col.addView(t.preview, LinearLayout.LayoutParams(t.previewW, t.previewH))
        val name = ui.text(t.name, 12f, R.color.text, bold = true)
        name.gravity = Gravity.CENTER
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        ui.add(col, name, topDp = 6)
        val state = ui.text(" ", 11f, R.color.text2, bold = true)
        state.gravity = Gravity.CENTER
        state.maxLines = 1
        setState(ui, state, t.state, t.active)
        states[t.id] = state
        ui.add(col, state, topDp = 2)
        col.contentDescription = if (t.state.isEmpty()) t.name else "${t.name}, ${t.state}"
        return col
    }
}
