package com.che.ls05

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout

/**
 * Alttan açılan panel (bottom sheet). Çerçevesiz [Dialog] içinde, alta yapışık, tam genişlik, üst köşeler 24 dp.
 * Zemin kart rengi (açık ve koyu temada kaynaklardan), üstte küçük tutamak, arkada karartma.
 * 250 ms yavaşlayarak yukarı kayar, 200 ms aşağı kayarak kapanır. Aşağı kaydırınca ya da karartmaya dokununca kapanır.
 * Gezinme çubuğu boşluğu eklenir. Animasyonlar sistemde kapalıysa ([Motion]) anında açılıp kapanır.
 * İçerik [content] içine konur; kaydırılan liste için uygun değildir (kısa içerikler içindir).
 */
class Sheet(private val act: MainActivity) {

    private val ui = act.ui
    private val dialog = SheetDialog(act)
    private val panel = DragLayout(act) { far -> if (far) close() else snapBack() }
    private var closing = false
    private var dimAnim: ValueAnimator? = null

    /** İçerik kutusu: dikey, yatayda ortalı. Çağıran görünümlerini buraya ekler. */
    val content: LinearLayout = ui.vertical()

    /** Panel kapandığında (her yolla) çağrılır. */
    var onDismiss: (() -> Unit)? = null

    val isShowing: Boolean get() = dialog.isShowing

    init {
        panel.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable()
        bg.setColor(ui.color(R.color.card))
        val r = ui.dp(24).toFloat()
        bg.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        panel.background = bg
        panel.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(16))
        val handle = View(act)
        handle.background = ui.round(ui.color(R.color.muted), 2)
        handle.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val hlp = LinearLayout.LayoutParams(ui.dp(40), ui.dp(4))
        hlp.gravity = Gravity.CENTER_HORIZONTAL
        hlp.bottomMargin = ui.dp(12)
        panel.addView(handle, hlp)
        content.gravity = Gravity.CENTER_HORIZONTAL
        panel.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun show() {
        val d = dialog
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(panel)
        // Gezinme çubuğunun arkasına düşerse alt boşluk eklenir.
        val basePad = panel.paddingBottom
        panel.setOnApplyWindowInsetsListener { v, insets ->
            val bottom = if (Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetBottom
            }
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, basePad + bottom)
            insets
        }
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.BOTTOM)
            w.setWindowAnimations(0)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (Motion.enabled(act)) 0f else DIM)
        }
        d.setCanceledOnTouchOutside(true)
        d.onRequestClose = { close() }
        d.setOnDismissListener {
            dimAnim?.cancel()
            onDismiss?.invoke()
        }
        // İlk çizimden önce aşağıya alınır, sonra yukarı kayar.
        if (Motion.enabled(act)) {
            panel.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    panel.viewTreeObserver.removeOnPreDrawListener(this)
                    panel.translationY = panel.height.toFloat()
                    panel.animate().translationY(0f).setDuration(250L).setInterpolator(DecelerateInterpolator()).start()
                    animateDim(0f, DIM, 250L)
                    return true
                }
            })
        }
        act.track(d)
        d.show()
    }

    /** Aşağı kayarak kapatır (animasyon kapalıysa anında). */
    fun dismiss() = close()

    private fun close() {
        if (closing) return
        closing = true
        if (!Motion.enabled(act) || panel.height == 0 || !dialog.isShowing) {
            finish()
            return
        }
        panel.animate().cancel()
        panel.animate().translationY(panel.height.toFloat()).setDuration(200L)
            .setInterpolator(AccelerateInterpolator()).withEndAction { finish() }.start()
        animateDim(DIM, 0f, 200L)
    }

    private fun finish() {
        try {
            if (dialog.isShowing) dialog.cancelNow()
        } catch (_: Exception) {
            // Etkinlik kapanmışsa pencere zaten gitmiştir.
        }
    }

    private fun snapBack() {
        if (panel.translationY <= 0f) return
        panel.animate().translationY(0f).setDuration(150L).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun animateDim(from: Float, to: Float, ms: Long) {
        val w = dialog.window ?: return
        dimAnim?.cancel()
        val a = ValueAnimator.ofFloat(from, to)
        a.duration = ms
        a.addUpdateListener { w.setDimAmount(it.animatedValue as Float) }
        dimAnim = a
        a.start()
    }

    private companion object {
        const val DIM = 0.5f
    }

    /** Geri tuşu ve karartmaya dokunma [cancel] çağırır; kapanış animasyonu için yakalanır. */
    private class SheetDialog(ctx: Context) : Dialog(ctx, R.style.AppDialog) {
        var onRequestClose: (() -> Unit)? = null

        override fun cancel() {
            val f = onRequestClose
            if (f != null) f() else super.cancel()
        }

        fun cancelNow() {
            super.cancel()
        }
    }

    /** Aşağı sürüklenebilen panel kökü. Bırakınca yeterince aşağıdaysa [onRelease](true), değilse false. */
    private class DragLayout(c: Context, private val onRelease: (Boolean) -> Unit) : LinearLayout(c) {
        private val slop = ViewConfiguration.get(c).scaledTouchSlop
        private var downY = 0f
        private var dragging = false

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downY = e.rawY; dragging = false }
                MotionEvent.ACTION_MOVE -> if (!dragging && e.rawY - downY > slop) dragging = true
            }
            return dragging
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> downY = e.rawY
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && e.rawY - downY > slop) dragging = true
                    if (dragging) translationY = maxOf(0f, e.rawY - downY)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val far = dragging && translationY > height * 0.3f
                    dragging = false
                    onRelease(far)
                }
            }
            return true
        }
    }
}

/**
 * Panelin ana düğmesi: dolu yeşil. Yüklenirken düğmenin içi soldan yüzdeye kadar dolar ve yüzde yazılır.
 * "Saatte" durumunda soluk görünür ve onay işareti çizer (basılamaz).
 */
class ProgressButton(private val ui: Ui) : View(ui.c) {

    enum class Mode { READY, BUSY, ON_WATCH, OFF }

    private var mode = Mode.READY
    private var label = ""
    private var percent = 0
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val check = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val tick = Path()

    init {
        minimumHeight = ui.dp(52)
        isClickable = true
        isFocusable = true
        text.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        text.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15f, resources.displayMetrics)
        text.textAlign = Paint.Align.CENTER
        check.style = Paint.Style.STROKE
        check.strokeWidth = ui.dp(2).toFloat()
        check.strokeCap = Paint.Cap.ROUND
        check.strokeJoin = Paint.Join.ROUND
        ui.pressScale(this)
    }

    fun set(mode: Mode, label: String, percent: Int = 0) {
        this.mode = mode
        this.label = label
        this.percent = percent.coerceIn(0, 100)
        contentDescription = label
        // Hazır: yükler. Kapalı: nedenini söyler. Yüklenirken ve saatteyken basılamaz.
        isClickable = mode == Mode.READY || mode == Mode.OFF
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = ui.dp(14).toFloat()
        rect.set(0f, 0f, w, h)
        val baseline = h / 2f - (text.descent() + text.ascent()) / 2f
        when (mode) {
            Mode.READY -> {
                fill.color = ui.color(R.color.accent_fill)
                canvas.drawRoundRect(rect, r, r, fill)
                text.color = ui.color(R.color.on_accent)
                canvas.drawText(label, w / 2f, baseline, text)
            }
            Mode.OFF -> {
                fill.color = ui.color(R.color.raised)
                canvas.drawRoundRect(rect, r, r, fill)
                text.color = ui.color(R.color.muted)
                canvas.drawText(label, w / 2f, baseline, text)
            }
            Mode.ON_WATCH -> {
                fill.color = ui.color(R.color.raised)
                canvas.drawRoundRect(rect, r, r, fill)
                text.color = ui.color(R.color.text2)
                val box = ui.dp(16).toFloat()
                val gap = ui.dp(8).toFloat()
                val total = box + gap + text.measureText(label)
                val x0 = (w - total) / 2f
                check.color = ui.color(R.color.accent_text)
                tick.reset()
                tick.moveTo(x0 + box * 0.05f, h / 2f + box * 0.02f)
                tick.lineTo(x0 + box * 0.38f, h / 2f + box * 0.36f)
                tick.lineTo(x0 + box * 0.95f, h / 2f - box * 0.34f)
                canvas.drawPath(tick, check)
                text.textAlign = Paint.Align.LEFT
                canvas.drawText(label, x0 + box + gap, baseline, text)
                text.textAlign = Paint.Align.CENTER
            }
            Mode.BUSY -> {
                clip.reset()
                clip.addRoundRect(rect, r, r, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(clip)
                fill.color = ui.color(R.color.accent_bg)
                canvas.drawRect(rect, fill)
                val fw = w * percent / 100f
                fill.color = ui.color(R.color.accent_fill)
                canvas.drawRect(0f, 0f, fw, h, fill)
                // Dolu kısımda açık yazı, boş kısımda yeşil yazı.
                canvas.save()
                canvas.clipRect(0f, 0f, fw, h)
                text.color = ui.color(R.color.on_accent)
                canvas.drawText(label, w / 2f, baseline, text)
                canvas.restore()
                canvas.save()
                canvas.clipRect(fw, 0f, w, h)
                text.color = ui.color(R.color.accent_text)
                canvas.drawText(label, w / 2f, baseline, text)
                canvas.restore()
                canvas.restore()
            }
        }
    }
}
