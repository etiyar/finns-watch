package com.che.ls05

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/**
 * Hava simgeleri, Canvas ile çizilir (kaynak dosyası gerekmez). Renkler kaynaklardan gelir (açık/koyu tema).
 * [wmo] Open-Meteo hava kodu; [isDay] false ise açık hava ay olarak çizilir.
 */
object WeatherGlyph {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val cut = Path()

    private enum class Kind { CLEAR, PARTLY, CLOUD, FOG, RAIN, SNOW, THUNDER }

    private fun kind(wmo: Int): Kind = when (wmo) {
        0 -> Kind.CLEAR
        1, 2 -> Kind.PARTLY
        45, 48 -> Kind.FOG
        in 51..67, in 80..82 -> Kind.RAIN
        in 71..77, 85, 86 -> Kind.SNOW
        in 95..99 -> Kind.THUNDER
        else -> Kind.CLOUD
    }

    /** [size] piksel kare; merkez ([cx], [cy]). */
    fun draw(c: Context, canvas: Canvas, cx: Float, cy: Float, size: Float, wmo: Int, isDay: Boolean) {
        val sun = c.getColor(R.color.wx_sun)
        val cloud = c.getColor(R.color.wx_cloud)
        val blue = c.getColor(R.color.rain_blue)
        val u = size / 24f // 24 birimlik tuval
        val k = kind(wmo)
        line.strokeWidth = 1.6f * u
        when (k) {
            Kind.CLEAR -> if (isDay) sun(canvas, cx, cy, 6f * u, u, sun) else moon(canvas, cx, cy, 7.5f * u, sun)
            Kind.PARTLY -> {
                if (isDay) sun(canvas, cx - 4f * u, cy - 4f * u, 4.5f * u, u * 0.8f, sun)
                else moon(canvas, cx - 4f * u, cy - 4f * u, 5.5f * u, sun)
                cloud(canvas, cx + 1f * u, cy + 3f * u, u, cloud)
            }
            Kind.CLOUD -> cloud(canvas, cx, cy + 1f * u, u * 1.1f, cloud)
            Kind.FOG -> {
                cloud(canvas, cx, cy - 3f * u, u * 0.9f, cloud)
                line.color = cloud
                for (i in 0..1) {
                    val y = cy + (6f + i * 4f) * u
                    canvas.drawLine(cx - 8f * u, y, cx + 8f * u, y, line)
                }
            }
            Kind.RAIN -> {
                cloud(canvas, cx, cy - 3f * u, u, cloud)
                line.color = blue
                for (i in -1..1) {
                    val x = cx + i * 5f * u
                    canvas.drawLine(x - 0.8f * u, cy + 6f * u, x - 2.2f * u, cy + 10f * u, line)
                }
            }
            Kind.SNOW -> {
                cloud(canvas, cx, cy - 3f * u, u, cloud)
                fill.color = blue
                fill.style = Paint.Style.FILL
                for (i in -1..1) canvas.drawCircle(cx + i * 5f * u, cy + (if (i == 0) 9f else 7.5f) * u, 1.4f * u, fill)
            }
            Kind.THUNDER -> {
                cloud(canvas, cx, cy - 3f * u, u, cloud)
                fill.color = sun
                fill.style = Paint.Style.FILL
                path.reset()
                path.moveTo(cx + 1.5f * u, cy + 3f * u)
                path.lineTo(cx - 2.5f * u, cy + 8.5f * u)
                path.lineTo(cx, cy + 8.5f * u)
                path.lineTo(cx - 1.5f * u, cy + 12f * u)
                path.lineTo(cx + 3.5f * u, cy + 6f * u)
                path.lineTo(cx + 0.5f * u, cy + 6f * u)
                path.close()
                canvas.drawPath(path, fill)
            }
        }
    }

    private fun sun(canvas: Canvas, cx: Float, cy: Float, r: Float, u: Float, color: Int) {
        fill.color = color
        fill.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, r, fill)
        line.color = color
        line.strokeWidth = 1.5f * u
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val c = Math.cos(a).toFloat()
            val s = Math.sin(a).toFloat()
            canvas.drawLine(cx + c * (r + 2f * u), cy + s * (r + 2f * u), cx + c * (r + 4.2f * u), cy + s * (r + 4.2f * u), line)
        }
    }

    private fun moon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        fill.color = color
        fill.style = Paint.Style.FILL
        path.reset()
        path.addCircle(cx, cy, r, Path.Direction.CW)
        cut.reset()
        cut.addCircle(cx + r * 0.55f, cy - r * 0.35f, r * 0.9f, Path.Direction.CW)
        path.op(cut, Path.Op.DIFFERENCE)
        canvas.drawPath(path, fill)
    }

    private fun cloud(canvas: Canvas, cx: Float, cy: Float, u: Float, color: Int) {
        fill.color = color
        fill.style = Paint.Style.FILL
        canvas.drawCircle(cx - 4.5f * u, cy + 1f * u, 4f * u, fill)
        canvas.drawCircle(cx + 0.5f * u, cy - 2f * u, 5.5f * u, fill)
        canvas.drawCircle(cx + 5.5f * u, cy + 1f * u, 4f * u, fill)
        canvas.drawRoundRect(cx - 8.5f * u, cy, cx + 9.5f * u, cy + 5f * u, 2.5f * u, 2.5f * u, fill)
    }
}

/** Tek simge gösteren görünüm. */
class WeatherGlyphView(context: Context) : View(context) {
    private var wmo = 3
    private var day = true

    fun set(wmo: Int, isDay: Boolean) {
        this.wmo = wmo
        this.day = isDay
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = minOf(width, height).toFloat()
        WeatherGlyph.draw(context, canvas, width / 2f, height / 2f, s, wmo, day)
    }
}
