package com.abood.zakariya

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * دائرة المسبحة: حلقة تقدّم، خرزات (٣٣)، توهّج، موجات وشرارات ذهبية.
 * تستقبل الضغطة (onTap) والضغطة المطوّلة (onLongPress) وترسم كل التأثيرات بنفسها.
 */
class TapRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onTap: ((Float, Float) -> Unit)? = null
    var onLongPress: (() -> Unit)? = null
    var onPress: ((Boolean) -> Unit)? = null

    /** الجلسة شغالة: توهّج يتنفّس. */
    var active: Boolean = false
        set(v) {
            if (field != v) {
                field = v
                kick()
            }
        }

    private val d = resources.displayMetrics.density
    private val cAccent = ContextCompat.getColor(context, R.color.accent)
    private val cGold = ContextCompat.getColor(context, R.color.gold)
    private val cTrack = ContextCompat.getColor(context, R.color.ring_track)
    private val cSurface = ContextCompat.getColor(context, R.color.surface)

    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cSurface }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = cTrack
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()

    private var shown = 0f
    private var target = 0f
    private var pulse = 0f
    private var lastFrame = 0L

    private class Spark(
        var x: Float, var y: Float, val vx: Float, var vy: Float,
        val born: Long, val life: Long, val size: Float, val gold: Boolean
    )

    private class Wave(val born: Long, val life: Long, val gold: Boolean)

    private val sparks = ArrayList<Spark>()
    private val waves = ArrayList<Wave>()

    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 2f
    private var downX = 0f
    private var downY = 0f
    private var longFired = false
    private var cancelled = false
    private val longRunnable = Runnable {
        longFired = true
        onLongPress?.invoke()
    }

    // ---------- واجهة الاستعمال ----------

    fun setProgress(p: Float, animate: Boolean) {
        val v = p.coerceIn(0f, 1f)
        if (v < shown - 0.02f) shown = 0f // بدأت دورة جديدة
        target = v
        if (!animate) shown = v
        kick()
    }

    /** نبضة وتأثيرات عند التسبيح. milestone = ٣٣ وما يضاعفها. */
    fun burst(x: Float, y: Float, milestone: Boolean) {
        val now = SystemClock.uptimeMillis()
        pulse = 1f
        waves.add(Wave(now, if (milestone) 1000L else 650L, milestone))
        if (milestone) waves.add(Wave(now + 170L, 1000L, false))
        val n = if (milestone) 34 else 7
        val ox = if (milestone) width / 2f else x
        val oy = if (milestone) height / 2f else y
        for (i in 0 until n) {
            val ang = if (milestone) (2 * PI * i / n).toFloat() + (Math.random().toFloat() * 0.3f)
            else (Math.random() * 2 * PI).toFloat()
            val speed = (if (milestone) 140f + Math.random().toFloat() * 150f
            else 70f + Math.random().toFloat() * 110f) * d
            sparks.add(
                Spark(
                    ox, oy, cos(ang) * speed, sin(ang) * speed,
                    now, 480L + (Math.random() * 380).toLong(),
                    (if (milestone) 2.4f else 1.8f) * d + Math.random().toFloat() * d,
                    milestone || Math.random() < 0.7
                )
            )
        }
        kick()
    }

    private fun kick() {
        lastFrame = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    // ---------- اللمس ----------

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                longFired = false
                cancelled = false
                onPress?.invoke(true)
                if (active) postDelayed(longRunnable, 900L)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(e.x - downX, e.y - downY) > slop) {
                    cancelled = true
                    removeCallbacks(longRunnable)
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longRunnable)
                onPress?.invoke(false)
                if (!longFired && !cancelled) {
                    performClick()
                    onTap?.invoke(e.x, e.y)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longRunnable)
                onPress?.invoke(false)
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(longRunnable)
        super.onDetachedFromWindow()
    }

    // ---------- الرسم ----------

    private fun withAlpha(color: Int, a: Float): Int =
        Color.argb((255 * a.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val base = minOf(w, h) / 2f
        if (base <= 0f) return
        glowPaint.shader = RadialGradient(
            w / 2f, h / 2f, base,
            intArrayOf(withAlpha(cAccent, 0.55f), withAlpha(cAccent, 0f)),
            floatArrayOf(0.5f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrame) / 1000f).coerceIn(0f, 0.05f)
        lastFrame = now

        // تحريك القيم
        if (shown != target) {
            shown += (target - shown) * (1f - exp(-dt * 11f))
            if (kotlin.math.abs(target - shown) < 0.0015f) shown = target
        }
        if (pulse > 0f) pulse = (pulse - dt * 5.5f).coerceAtLeast(0f)
        val iter = sparks.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            val age = now - s.born
            if (age >= s.life) {
                iter.remove()
                continue
            }
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.vy += 90f * d * dt
        }
        waves.removeAll { now - it.born >= it.life }

        val cx = width / 2f
        val cy = height / 2f
        val base = minOf(width, height) / 2f
        val stroke = 12f * d
        val ease = pulse * pulse
        val r = base * 0.70f * (1f + 0.045f * ease)

        // توهّج
        val breath = if (active) 0.5f + 0.5f * sin(now * 2.0 * PI / 2600.0).toFloat() else 0f
        glowPaint.alpha = (255 * (0.20f + 0.30f * breath + 0.45f * pulse).coerceAtMost(1f)).toInt()
        canvas.drawCircle(cx, cy, base, glowPaint)

        // قرص خلف الأرقام
        canvas.drawCircle(cx, cy, r - stroke / 2f, discPaint)

        // الخرزات الـ٣٣
        val beadR = 2.3f * d
        val ringBeads = r + stroke * 1.55f
        for (i in 0 until Store.MILESTONE) {
            val a = (-PI / 2 + 2 * PI * i / Store.MILESTONE).toFloat()
            val lit = (i + 1).toFloat() / Store.MILESTONE <= shown + 0.001f && shown > 0f
            fillPaint.color = if (lit) cGold else withAlpha(cTrack, 0.9f)
            canvas.drawCircle(cx + ringBeads * cos(a), cy + ringBeads * sin(a), if (lit) beadR * 1.25f else beadR, fillPaint)
        }

        // المسار والتقدّم
        trackPaint.strokeWidth = stroke
        canvas.drawCircle(cx, cy, r, trackPaint)
        rect.set(cx - r, cy - r, cx + r, cy + r)
        barPaint.strokeWidth = stroke
        barPaint.color = if (shown >= 0.999f) cGold else cAccent
        if (shown > 0.001f) {
            canvas.drawArc(rect, -90f, 360f * shown, false, barPaint)
            val a = (-PI / 2 + 2 * PI * shown).toFloat()
            fillPaint.color = cGold
            canvas.drawCircle(cx + r * cos(a), cy + r * sin(a), stroke * 0.62f, fillPaint)
        }

        // الموجات
        for (w in waves) {
            val t = (now - w.born).toFloat() / w.life
            if (t < 0f) continue
            val e = 1f - (1f - t) * (1f - t)
            wavePaint.strokeWidth = (if (w.gold) 4f else 2.5f) * d * (1f - t * 0.6f)
            wavePaint.color = withAlpha(if (w.gold) cGold else cAccent, (1f - t) * 0.65f)
            canvas.drawCircle(cx, cy, r * (1f + 0.42f * e), wavePaint)
        }

        // الشرارات
        for (s in sparks) {
            val t = (now - s.born).toFloat() / s.life
            val al = (1f - t * t).coerceIn(0f, 1f)
            sparkPaint.color = withAlpha(if (s.gold) cGold else cAccent, al)
            sparkPaint.strokeWidth = s.size
            canvas.drawLine(s.x, s.y, s.x - s.vx * 0.05f, s.y - s.vy * 0.05f, sparkPaint)
        }

        val animating = shown != target || pulse > 0f || sparks.isNotEmpty() ||
            waves.isNotEmpty() || active
        if (animating) postInvalidateOnAnimation()
    }
}
