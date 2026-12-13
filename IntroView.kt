package com.abood.zakariya

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.max
import kotlin.math.min

/**
 * شاشة البداية: شعار التطبيق، ذكر عشوائي بخط المصحف، ودائرة تحميل تمتلئ خلال ٢٫٦ ثانية،
 * ثم تتلاشى (المجموع ٣ ثوانٍ كحد أقصى). الألوان تتبع الوضع الليلي/النهاري.
 */
class IntroView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onFinished: (() -> Unit)? = null

    companion object {
        private const val T_PROGRESS_START = 350L
        private const val T_PROGRESS_END = 2650L
        private const val T_TOTAL = 3000L
        private const val T_SKIP_AFTER = 700L

        private val FALLBACK = listOf(
            "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
            "لَا إِلَهَ إِلَّا اللَّهُ",
            "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ",
            "اللَّهُ أَكْبَرُ"
        )
    }

    private val d = resources.displayMetrics.density
    private val cBg = ContextCompat.getColor(context, R.color.bg)
    private val cAccent = ContextCompat.getColor(context, R.color.accent)
    private val cGold = ContextCompat.getColor(context, R.color.gold)
    private val cTrack = ContextCompat.getColor(context, R.color.ring_track)

    private val bgPaint = Paint().apply { color = cBg }
    private val patPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * d
        color = cGold
    }
    private val ornPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cGold }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * d
        color = cTrack
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * d
        strokeCap = Paint.Cap.ROUND
        color = cAccent
    }

    private var pattern: Bitmap? = null
    private var logo: Bitmap? = null
    private var dhikr: String = ""
    private var layout: StaticLayout? = null
    private var logoRect = RectF()
    private var textTop = 0f
    private var ringCx = 0f
    private var ringCy = 0f
    private val ringR = 15f * d
    private val arcRect = RectF()
    private val diamond = Path()

    private var t0 = 0L
    private var running = false
    private var finished = false

    init {
        try {
            val o = BitmapFactory.Options().apply { inSampleSize = 2 }
            pattern = BitmapFactory.decodeResource(resources, R.drawable.bg_main, o)
            logo = BitmapFactory.decodeResource(resources, R.drawable.logo)
        } catch (e: Throwable) {
            // نكمل بدون صور
        }
        dhikr = pickDhikr()
        textPaint.typeface = Quran.typeface(context)
        textPaint.color = cAccent
    }

    /** ذكر عشوائي من assets/intro_adhkar.txt، ولا يتكرر الذي قبله. */
    private fun pickDhikr(): String {
        val list = ArrayList<String>()
        try {
            context.assets.open("intro_adhkar.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val l = raw.trim()
                    if (l.isNotEmpty() && !l.startsWith("#")) list.add(l)
                }
            }
        } catch (e: Exception) {
            // قائمة احتياطية
        }
        if (list.isEmpty()) list.addAll(FALLBACK)
        var last = ""
        try {
            last = Store.sp.getString("intro_last", "") ?: ""
        } catch (e: Exception) {
            // لم يُهيَّأ Store بعد
        }
        val pool = list.filter { it != last }
        val pick = (if (pool.isEmpty()) list else pool).random()
        try {
            Store.sp.edit().putString("intro_last", pick).apply()
        } catch (e: Exception) {
            // اختياري
        }
        return pick
    }

    fun start() {
        t0 = SystemClock.uptimeMillis()
        running = true
        finished = false
        alpha = 1f
        postInvalidateOnAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val logoSize = min(w * 0.46f, h * 0.30f)
        val cx = w / 2f
        val ly = h * 0.12f
        logoRect.set(cx - logoSize / 2, ly, cx + logoSize / 2, ly + logoSize)

        val maxW = (w * 0.80f).toInt()
        fun build(sp: Float): StaticLayout {
            textPaint.textSize = android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics
            )
            return StaticLayout.Builder.obtain(dhikr, 0, dhikr.length, textPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(0f, 1.25f)
                .build()
        }
        var sp = 34f
        var lay = build(sp)
        while (lay.lineCount > 3 && sp > 18f) {
            sp -= 2f
            lay = build(sp)
        }
        layout = lay
        textTop = logoRect.bottom + h * 0.085f
        ringCx = cx
        ringCy = min(h * 0.88f, textTop + lay.height + h * 0.12f)
        arcRect.set(ringCx - ringR, ringCy - ringR, ringCx + ringR, ringCy + ringR)
        glowPaint.shader = RadialGradient(
            cx, logoRect.centerY(), logoSize * 0.95f,
            intArrayOf(withAlpha(cGold, 70), withAlpha(cGold, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
    }

    private fun withAlpha(c: Int, a: Int): Int =
        (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun ease(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP && running &&
            SystemClock.uptimeMillis() - t0 > T_SKIP_AFTER
        ) {
            performClick()
            finish()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun finish() {
        if (finished) return
        finished = true
        running = false
        onFinished?.invoke()
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = if (running) SystemClock.uptimeMillis() - t0 else 0L

        canvas.drawRect(0f, 0f, w, h, bgPaint)
        pattern?.let {
            canvas.drawBitmap(it, null, RectF(0f, 0f, w, h), patPaint)
        }

        // الشعار: يظهر بنعومة مع تكبير خفيف
        val lp = ease(t / 550f)
        val logoBmp = logo
        if (logoBmp != null) {
            glowPaint.alpha = (255 * lp).toInt()
            canvas.drawCircle(logoRect.centerX(), logoRect.centerY(), logoRect.width() * 0.95f, glowPaint)
            val sc = 0.92f + 0.08f * lp
            canvas.save()
            canvas.scale(sc, sc, logoRect.centerX(), logoRect.centerY())
            logoPaint.alpha = (255 * lp).toInt()
            canvas.drawBitmap(logoBmp, null, logoRect, logoPaint)
            canvas.restore()
        }

        // الذكر مع زخرفتين
        val tp = ease((t - 250f) / 650f)
        val lay = layout
        if (lay != null && tp > 0f) {
            val shift = (1f - tp) * 12f * d
            val a = (255 * tp).toInt()
            val cx = w / 2f
            val lw = w * 0.30f
            val gap = 18f * d
            val topY = textTop - gap + shift
            val botY = textTop + lay.height + gap + shift
            linePaint.alpha = (200 * tp).toInt()
            ornPaint.alpha = a
            for (y in floatArrayOf(topY, botY)) {
                canvas.drawLine(cx - lw - 8f * d, y, cx - 8f * d, y, linePaint)
                canvas.drawLine(cx + 8f * d, y, cx + lw + 8f * d, y, linePaint)
                diamond.reset()
                diamond.moveTo(cx, y - 4f * d)
                diamond.lineTo(cx + 4f * d, y)
                diamond.lineTo(cx, y + 4f * d)
                diamond.lineTo(cx - 4f * d, y)
                diamond.close()
                canvas.drawPath(diamond, ornPaint)
            }
            textPaint.alpha = a
            canvas.save()
            canvas.translate((w - lay.width) / 2f, textTop + shift)
            lay.draw(canvas)
            canvas.restore()
        }

        // دائرة التحميل
        val rp = ease((t - 200f) / 350f)
        if (rp > 0f) {
            trackPaint.alpha = (255 * rp).toInt()
            arcPaint.alpha = (255 * rp).toInt()
            canvas.drawCircle(ringCx, ringCy, ringR, trackPaint)
            val prog = ease((t - T_PROGRESS_START).toFloat() / (T_PROGRESS_END - T_PROGRESS_START))
            canvas.drawArc(arcRect, -90f, 360f * max(prog, 0.04f), false, arcPaint)
        }

        // التلاشي الأخير ثم الانتهاء
        if (running) {
            if (t >= T_PROGRESS_END) {
                alpha = 1f - ease((t - T_PROGRESS_END).toFloat() / (T_TOTAL - T_PROGRESS_END))
            }
            if (t >= T_TOTAL) {
                alpha = 0f
                finish()
            } else {
                postInvalidateOnAnimation()
            }
        }
    }
}
