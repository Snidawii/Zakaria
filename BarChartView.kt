package com.abood.zakariya

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/** أعمدة بسيطة لآخر أيام التسبيح. */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val d = resources.displayMetrics.density
    private val cAccent = ContextCompat.getColor(context, R.color.accent)
    private val cGold = ContextCompat.getColor(context, R.color.gold)
    private val cTrack = ContextCompat.getColor(context, R.color.ring_track)
    private val cMuted = ContextCompat.getColor(context, R.color.muted)
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    private var values: List<Int> = emptyList()
    private var labels: List<String> = emptyList()

    fun setData(v: List<Int>, l: List<String>) {
        values = v
        labels = l
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        setMeasuredDimension(width, (170 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val n = values.size
        if (n == 0) return
        val top = 22f * d
        val bottom = height - 22f * d
        val slot = width.toFloat() / n
        val bw = slot * 0.56f
        val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
        txt.textSize = 10f * d
        for (i in 0 until n) {
            val cx = slot * (i + 0.5f)
            // العمود الأحدث على اليمين لأن الصفحة RTL
            val x = width - cx
            val v = values[i]
            val h = (bottom - top) * v / max
            val last = i == n - 1
            bar.color = if (v == 0) cTrack else if (last) cGold else cAccent
            rect.set(x - bw / 2, bottom - maxOf(h, 3f * d), x + bw / 2, bottom)
            c.drawRoundRect(rect, 4f * d, 4f * d, bar)
            if (v > 0) {
                txt.color = cMuted
                c.drawText(arabicNum(v), x, bottom - h - 5f * d, txt)
            }
            txt.color = cMuted
            c.drawText(labels.getOrElse(i) { "" }, x, height - 6f * d, txt)
        }
    }
}
