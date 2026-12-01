package com.che.ls05

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import com.che.ls05.protocol.RainHour
import com.che.ls05.protocol.RainPlanner

/**
 * Önümüzdeki saatlerin yağış olasılığı: ince dikey çubuklar, yükseklik = olasılık.
 * Eşik ve üstü vurgu renginde, altı soluk. Her 6 saatte bir saat etiketi. Renkler kaynaklardan gelir (açık/koyu tema).
 */
class RainStripView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG)
    private val base = Paint(Paint.ANTI_ALIAS_FLAG)
    private var hours: List<RainHour> = emptyList()
    private var threshold = RainPlanner.DEFAULT_THRESHOLD

    init {
        label.color = context.getColor(R.color.text2)
        label.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        base.color = context.getColor(R.color.border)
    }

    fun set(hours: List<RainHour>, threshold: Int) {
        this.hours = hours
        this.threshold = threshold
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = hours.size
        if (n == 0) return
        val w = width.toFloat()
        val labelH = 16f * density
        val chartH = height - labelH
        if (chartH <= 0f) return
        val slot = w / RainPlanner.STRIP_HOURS
        val barW = maxOf(2f * density, slot * 0.55f)
        val accent = context.getColor(R.color.accent)
        val muted = context.getColor(R.color.muted)
        canvas.drawRect(0f, chartH - density, w, chartH, base)
        for (i in 0 until n) {
            val h = hours[i]
            val p = h.probability.coerceIn(0, 100)
            val bh = maxOf(density, chartH * p / 100f)
            val cx = slot * (i + 0.5f)
            bar.color = if (p >= threshold) accent else muted
            canvas.drawRect(cx - barW / 2f, chartH - bh, cx + barW / 2f, chartH, bar)
        }
        for (i in RainPlanner.stripLabelIndexes(n)) {
            val t = RainPlanner.hour(hours[i].time.hour)
            val tw = label.measureText(t)
            val cx = slot * (i + 0.5f)
            val x = (cx - tw / 2f).coerceIn(0f, w - tw)
            canvas.drawText(t, x, height - 3f * density, label)
        }
    }
}
