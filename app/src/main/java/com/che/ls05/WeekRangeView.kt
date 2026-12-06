package com.che.ls05

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * Bir günün en düşük-en yüksek sıcaklık çubuğu; haftanın aralığına ([weekMin], [weekMax]) göre ölçeklenir.
 * [now] verilirse (yalnızca bugün) çubuk üstünde şimdiki sıcaklık için küçük nokta çizilir.
 */
class WeekRangeView(context: Context) : View(context) {

    private val d = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var low = 0.0
    private var high = 0.0
    private var weekMin = 0.0
    private var weekMax = 1.0
    private var now: Double? = null

    fun set(low: Double, high: Double, weekMin: Double, weekMax: Double, now: Double?) {
        this.low = low
        this.high = high
        this.weekMin = weekMin
        this.weekMax = weekMax
        this.now = now
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = 6f * d
        val top = (height - h) / 2f
        track.color = context.getColor(R.color.track)
        rect.set(0f, top, w, top + h)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, track)
        val span = (weekMax - weekMin).coerceAtLeast(1.0)
        val x0 = ((low - weekMin) / span * w).toFloat()
        val x1 = maxOf(((high - weekMin) / span * w).toFloat(), x0 + h)
        fill.shader = LinearGradient(
            0f, 0f, w, 0f, context.getColor(R.color.rain_blue), context.getColor(R.color.wx_sun), Shader.TileMode.CLAMP,
        )
        rect.set(x0, top, minOf(x1, w), top + h)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, fill)
        val n = now
        if (n != null) {
            val cx = (((n - weekMin) / span) * w).toFloat().coerceIn(h / 2f, w - h / 2f)
            dot.color = context.getColor(R.color.card)
            canvas.drawCircle(cx, top + h / 2f, h * 0.9f, dot)
            dot.color = context.getColor(R.color.text)
            canvas.drawCircle(cx, top + h / 2f, h * 0.55f, dot)
        }
    }
}
