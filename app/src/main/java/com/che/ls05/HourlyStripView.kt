package com.che.ls05

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import com.che.ls05.protocol.WeatherSummary
import com.che.ls05.protocol.WxHour
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

/**
 * 48 saatlik şerit. Sütun başına 44 dp: üstte gün adı ve gün doğumu/batımı işareti, simge, sıcaklık eğrisi ve
 * değerleri, yağış olasılığı çubukları, en altta saat. Şimdiki saat vurgulanır, gece yarısında ince ayraç çizilir.
 * Yatay kaydırma için HorizontalScrollView içine konur. Renkler kaynaklardan gelir (açık/koyu tema).
 */
class HourlyStripView(context: Context) : View(context) {

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val colW = dp(44f)
    private val dayRowH = dp(18f)
    private val glyphH = dp(32f)
    private val curveH = dp(76f)
    private val barH = dp(44f)
    private val labelH = dp(22f)

    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val temp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val curve = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hl = Paint(Paint.ANTI_ALIAS_FLAG)
    private val divider = Paint()
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    private var hours: List<WxHour> = emptyList()
    private var now: LocalDateTime = LocalDateTime.now()
    private var threshold = 50
    private var sunTimes: List<Pair<LocalDateTime, Boolean>> = emptyList() // true: gün doğumu

    init {
        text.textSize = sp(12f)
        text.textAlign = Paint.Align.CENTER
        temp.textSize = sp(13f)
        temp.textAlign = Paint.Align.CENTER
        temp.isFakeBoldText = true
        curve.style = Paint.Style.STROKE
        curve.strokeWidth = dp(2f)
        curve.strokeCap = Paint.Cap.ROUND
        divider.strokeWidth = max(1f, d)
        sunPaint.textSize = sp(10f)
        sunPaint.textAlign = Paint.Align.LEFT
        bar.style = Paint.Style.FILL
    }

    /** [sun]: (an, gün doğumu mu) çiftleri; şeridin dışındakiler çizilmez. */
    fun set(hours: List<WxHour>, now: LocalDateTime, threshold: Int, sun: List<Pair<LocalDateTime, Boolean>>) {
        this.hours = hours
        this.now = now
        this.threshold = threshold
        this.sunTimes = sun
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (dp(4f) + dayRowH + glyphH + curveH + barH + labelH).toInt()
        setMeasuredDimension(max((hours.size * colW).toInt(), suggestedMinimumWidth), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = hours.size
        if (n == 0) return
        val cText = context.getColor(R.color.text)
        val cText2 = context.getColor(R.color.text2)
        val cAccent = context.getColor(R.color.accent)
        val cBlue = context.getColor(R.color.rain_blue)
        val cSun = context.getColor(R.color.wx_sun)
        val top = dp(4f)
        val glyphTop = top + dayRowH
        val curveTop = glyphTop + glyphH
        val barTop = curveTop + curveH
        val labelTop = barTop + barH
        val bottom = labelTop + labelH
        val nowHour = now.withMinute(0).withSecond(0).withNano(0)

        // Şimdiki saat vurgusu
        val cur = hours.indexOfFirst { it.time == nowHour }
        if (cur >= 0) {
            hl.color = context.getColor(R.color.accent_bg)
            rect.set(cur * colW + dp(2f), top, (cur + 1) * colW - dp(2f), bottom)
            canvas.drawRoundRect(rect, dp(14f), dp(14f), hl)
        }

        // Gün ayracı ve gün adı
        divider.color = context.getColor(R.color.border)
        text.color = cText2
        text.textAlign = Paint.Align.LEFT
        text.textSize = sp(11f)
        text.isFakeBoldText = true
        val dayLabels = ArrayList<RectF>()
        for (i in 0 until n) {
            val first = i == 0
            val midnight = hours[i].time.hour == 0
            if (!first && !midnight) continue
            val x = i * colW
            if (midnight && !first) canvas.drawLine(x, top, x, bottom, divider)
            val name = WeatherSummary.dayName(hours[i].time.toLocalDate(), now.toLocalDate())
            val tw = text.measureText(name)
            canvas.drawText(name, x + dp(6f), top + dp(12f), text)
            dayLabels += RectF(x + dp(6f), top, x + dp(6f) + tw, top + dayRowH)
        }
        text.isFakeBoldText = false

        // Eğri noktaları
        val tMin = hours.minOf { it.temp }
        val tMax = hours.maxOf { it.temp }
        val span = max(tMax - tMin, 4.0)
        val padTop = dp(24f)
        val padBot = dp(10f)
        val usable = curveH - padTop - padBot
        val xs = FloatArray(n) { it * colW + colW / 2f }
        val ys = FloatArray(n) { (curveTop + padTop + usable * (1f - ((hours[it].temp - tMin) / span).toFloat())) }

        // Simgeler, saat etiketleri
        for (i in 0 until n) {
            val h = hours[i]
            WeatherGlyph.draw(context, canvas, xs[i], glyphTop + glyphH / 2f, dp(26f), h.wmo, h.isDay)
        }

        // Yağış çubukları
        val barW = dp(14f)
        val maxBar = barH - dp(16f)
        text.textSize = sp(10f)
        text.textAlign = Paint.Align.CENTER
        for (i in 0 until n) {
            val p = hours[i].probability.coerceIn(0, 100)
            if (p <= 0) continue
            val bh = max(dp(2f), maxBar * p / 100f)
            bar.color = cBlue
            bar.alpha = if (p >= threshold) 255 else 110
            rect.set(xs[i] - barW / 2f, labelTop - bh, xs[i] + barW / 2f, labelTop)
            canvas.drawRoundRect(rect, dp(3f), dp(3f), bar)
            if (p >= threshold) {
                text.color = cBlue
                text.isFakeBoldText = true
                canvas.drawText("%$p", xs[i], labelTop - bh - dp(3f), text)
                text.isFakeBoldText = false
            }
        }

        // Sıcaklık eğrisi (Catmull-Rom'dan Bezier; taşmayı komşu değer aralığına sıkıştırır)
        path.reset()
        path.moveTo(xs[0], ys[0])
        for (i in 0 until n - 1) {
            val p0 = if (i > 0) i - 1 else i
            val p3 = if (i + 2 < n) i + 2 else i + 1
            val lo = min(ys[i], ys[i + 1])
            val hi = max(ys[i], ys[i + 1])
            val c1x = xs[i] + (xs[i + 1] - xs[p0]) / 6f
            val c1y = (ys[i] + (ys[i + 1] - ys[p0]) / 6f).coerceIn(lo, hi)
            val c2x = xs[i + 1] - (xs[p3] - xs[i]) / 6f
            val c2y = (ys[i + 1] - (ys[p3] - ys[i]) / 6f).coerceIn(lo, hi)
            path.cubicTo(c1x, c1y, c2x, c2y, xs[i + 1], ys[i + 1])
        }
        curve.color = cAccent
        canvas.drawPath(path, curve)
        dot.color = cAccent
        for (i in 0 until n) {
            canvas.drawCircle(xs[i], ys[i], dp(2.5f), dot)
            temp.color = cText
            canvas.drawText("${Math.round(hours[i].temp)}°", xs[i], ys[i] - dp(8f), temp)
        }

        // Saat etiketleri
        text.textSize = sp(12f)
        text.textAlign = Paint.Align.CENTER
        for (i in 0 until n) {
            val t = hours[i].time
            val label = if (i == cur) "Şimdi" else Fmt.hm(t.hour, 0)
            text.color = if (i == cur) context.getColor(R.color.accent_text) else cText2
            text.isFakeBoldText = i == cur
            canvas.drawText(label, xs[i], labelTop + dp(15f), text)
        }
        text.isFakeBoldText = false

        // Gün doğumu / batımı işaretleri: saatin dakikasına göre sütunlar arasında
        val start = hours.first().time
        val endExclusive = hours.last().time.plusHours(1)
        sunPaint.color = cSun
        for ((at, rise) in sunTimes) {
            if (at.isBefore(start) || !at.isBefore(endExclusive)) continue
            val x = (Duration.between(start, at).toMinutes() / 60f) * colW
            val label = Fmt.hm(at.hour, at.minute)
            val tw = sunPaint.measureText(label)
            val tx = x + dp(5f)
            if (tx + tw > width - dp(2f)) continue
            val area = RectF(x - dp(6f), top, tx + tw, top + dayRowH)
            if (dayLabels.any { RectF.intersects(it, area) }) continue
            path.reset()
            val cy = top + dayRowH / 2f
            if (rise) {
                path.moveTo(x - dp(3.5f), cy + dp(3f)); path.lineTo(x + dp(3.5f), cy + dp(3f)); path.lineTo(x, cy - dp(3.5f))
            } else {
                path.moveTo(x - dp(3.5f), cy - dp(3f)); path.lineTo(x + dp(3.5f), cy - dp(3f)); path.lineTo(x, cy + dp(3.5f))
            }
            path.close()
            sunPaint.style = Paint.Style.FILL
            canvas.drawPath(path, sunPaint)
            canvas.drawText(label, tx + dp(2f), cy + dp(3.5f), sunPaint)
        }
        // Gün doğumu/batımı için ince çizgi
        sunPaint.alpha = 90
        sunPaint.strokeWidth = max(1f, d)
        for ((at, _) in sunTimes) {
            if (at.isBefore(start) || !at.isBefore(endExclusive)) continue
            val x = (Duration.between(start, at).toMinutes() / 60f) * colW
            canvas.drawLine(x, glyphTop, x, labelTop, sunPaint)
        }
        sunPaint.alpha = 255
    }
}
