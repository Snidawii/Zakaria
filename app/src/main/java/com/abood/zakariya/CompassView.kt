package com.abood.zakariya

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Color
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.exp

/**
 * بوصلة القبلة. القرص يدور مع اتجاه الجوال، وعليه رمز الكعبة بزاوية القبلة،
 * والمؤشر الثابت بالأعلى يمثّل الجهة التي يواجهها الجوال.
 */
class CompassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** زاوية القبلة من الشمال الحقيقي (0..360). */
    var qibla: Float = 0f
        set(v) {
            field = v
            invalidate()
        }

    /** المطلوب أن نصل إليه (اتجاه الجوال). */
    var heading: Float = 0f
        set(v) {
            field = v
            kick()
        }

    var aligned: Boolean = false
        set(v) {
            if (field != v) {
                field = v
                invalidate()
            }
        }

    var hasSensor: Boolean = true
        set(v) {
            field = v
            invalidate()
        }

    private val d = resources.displayMetrics.density
    private val sd = resources.displayMetrics.scaledDensity
    private val cFg = ContextCompat.getColor(context, R.color.fg)
    private val cMuted = ContextCompat.getColor(context, R.color.muted)
    private val cLine = ContextCompat.getColor(context, R.color.line)
    private val cGold = ContextCompat.getColor(context, R.color.gold)
    private val cOk = ContextCompat.getColor(context, R.color.ok)
    private val cSurface = ContextCompat.getColor(context, R.color.surface)
    private val cAccent = ContextCompat.getColor(context, R.color.accent)

    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cSurface }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = 13f * sd
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()
    private val path = Path()

    private var shownHeading = 0f
    private var lastFrame = 0L

    private fun norm180(a: Float): Float {
        var x = a % 360f
        if (x > 180f) x -= 360f
        if (x <= -180f) x += 360f
        return x
    }

    private fun kick() {
        lastFrame = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrame) / 1000f).coerceIn(0f, 0.05f)
        lastFrame = now

        val diff = norm180(heading - shownHeading)
        shownHeading += diff * (1f - exp(-dt * 12f))
        shownHeading = (shownHeading % 360f + 360f) % 360f
        val moving = abs(diff) > 0.05f

        val cx = width / 2f
        val cy = height / 2f
        val R = minOf(width, height) / 2f - 16f * d

        // توهّج عند التوافق
        if (aligned) {
            glowPaint.shader = RadialGradient(
                cx, cy, R * 1.25f,
                intArrayOf(Color.argb(150, Color.red(cOk), Color.green(cOk), Color.blue(cOk)), Color.argb(0, Color.red(cOk), Color.green(cOk), Color.blue(cOk))),
                floatArrayOf(0.72f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, R * 1.25f, glowPaint)
        }

        canvas.drawCircle(cx, cy, R, discPaint)
        ringPaint.color = if (aligned) cOk else cLine
        ringPaint.strokeWidth = (if (aligned) 5f else 2f) * d
        canvas.drawCircle(cx, cy, R, ringPaint)

        // القرص الدوّار
        canvas.save()
        canvas.rotate(-shownHeading, cx, cy)

        tickPaint.color = cMuted
        for (deg in 0 until 360 step 5) {
            if (deg % 90 == 0) continue
            val major = deg % 30 == 0
            val len = (if (major) 12f else 6f) * d
            tickPaint.strokeWidth = (if (major) 2f else 1.2f) * d
            canvas.save()
            canvas.rotate(deg.toFloat(), cx, cy)
            canvas.drawLine(cx, cy - R + 8f * d, cx, cy - R + 8f * d + len, tickPaint)
            canvas.restore()
        }

        val labels = arrayOf("شمال", "شرق", "جنوب", "غرب")
        for (i in 0 until 4) {
            canvas.save()
            canvas.rotate(i * 90f, cx, cy)
            textPaint.color = if (i == 0) cGold else cFg
            canvas.drawText(labels[i], cx, cy - R + 34f * d, textPaint)
            canvas.restore()
        }

        // إبرة القبلة والكعبة
        canvas.save()
        canvas.rotate(qibla, cx, cy)
        needlePaint.color = if (aligned) cOk else cGold
        needlePaint.strokeWidth = 3f * d
        canvas.drawLine(cx, cy - 16f * d, cx, cy - R + 66f * d, needlePaint)
        val ky = cy - R + 62f * d
        val ks = 15f * d
        if (aligned) {
            ringPaint.color = cOk
            ringPaint.strokeWidth = 3f * d
            canvas.drawCircle(cx, ky - 6f * d, ks * 1.55f, ringPaint)
        }
        rect.set(cx - ks, ky - 2f * ks, cx + ks, ky)
        fillPaint.color = Color.parseColor("#14161B")
        canvas.drawRoundRect(rect, 4f * d, 4f * d, fillPaint)
        fillPaint.color = cGold
        canvas.drawRect(cx - ks, ky - 1.62f * ks, cx + ks, ky - 1.22f * ks, fillPaint)
        fillPaint.color = Color.parseColor("#14161B")
        canvas.restore()

        canvas.restore()

        // المؤشر الثابت بالأعلى
        fillPaint.color = if (aligned) cOk else cFg
        path.reset()
        path.moveTo(cx, cy - R + 12f * d)
        path.lineTo(cx - 11f * d, cy - R - 12f * d)
        path.lineTo(cx + 11f * d, cy - R - 12f * d)
        path.close()
        canvas.drawPath(path, fillPaint)

        // المركز
        fillPaint.color = cSurface
        canvas.drawCircle(cx, cy, 11f * d, fillPaint)
        fillPaint.color = if (aligned) cOk else cGold
        canvas.drawCircle(cx, cy, 6f * d, fillPaint)

        if (!hasSensor) {
            textPaint.color = cMuted
            canvas.drawText("لا يوجد حسّاس بوصلة", cx, cy + R * 0.45f, textPaint)
        }

        if (moving) postInvalidateOnAnimation()
    }
}
