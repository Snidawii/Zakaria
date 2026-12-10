package com.abood.zakariya

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan

/** يرسم بطاقة الآية كصورة جاهزة للمشاركة (قصة ٩:١٦ أو منشور ٤:٥). */
object QuoteRenderer {

    class Style(val name: String, val top: Int, val bottom: Int, val fg: Int, val gold: Int)

    private fun c(s: String): Int = Color.parseColor(s)

    val STYLES: List<Style> = listOf(
        Style("ورق", c("#FBF5E6"), c("#EFE3C2"), c("#1E1A12"), c("#9A6F1E")),
        Style("ليل", c("#05213F"), c("#0C3A63"), c("#EAF3FB"), c("#E2B96B")),
        Style("أخضر", c("#0F2E24"), c("#1D4F3E"), c("#F3EEDC"), c("#D9B66A")),
        Style("فجر", c("#1B2B5E"), c("#B9795F"), c("#FFF6E6"), c("#FFE2A8"))
    )

    class Result(val bitmap: Bitmap, val fits: Boolean)

    /** آية واحدة (سورة، رقم). */
    class Item(val s: Int, val a: Int)

    private fun alpha(color: Int, a: Int): Int =
        Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))

    fun refText(surah: Int, from: Int, to: Int): String =
        "سورة " + Quran.surahName(surah) + " · " +
            if (from == to) "الآية " + arabicNum(from) else "الآيات " + arabicNum(from) + "–" + arabicNum(to)

    fun range(surah: Int, from: Int, to: Int): List<Item> = (from..to).map { Item(surah, it) }

    fun pageRef(page: Int, items: List<Item>): String =
        "صفحة " + arabicNum(page) + " · " +
            Pages.surahsOf(items).joinToString(" · ") { "سورة " + Quran.surahName(it) }

    fun plainText(items: List<Item>): String {
        val sb = StringBuilder()
        for (it in items) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(Quran.text(it.s, it.a)).append(" ﴿").append(arabicNum(it.a)).append('﴾')
        }
        return sb.toString()
    }

    fun render(ctx: Context, items: List<Item>, ref: String, styleIdx: Int, story: Boolean, page: Boolean = false): Result {
        val st = STYLES[styleIdx.coerceIn(0, STYLES.size - 1)]
        val w = 1080
        val h = if (story) 1920 else 1350
        val wf = w.toFloat()
        val hf = h.toFloat()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // الخلفية
        p.shader = LinearGradient(0f, 0f, 0f, hf, st.top, st.bottom, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, wf, hf, p)
        p.shader = RadialGradient(
            wf / 2f, hf * 0.40f, wf * 0.85f,
            intArrayOf(alpha(st.gold, 55), alpha(st.gold, 0)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, 0f, wf, hf, p)
        p.shader = null

        // الإطار
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        p.color = alpha(st.gold, 150)
        cv.drawRoundRect(RectF(48f, 48f, wf - 48f, hf - 48f), 36f, 36f, p)
        p.strokeWidth = 1.5f
        p.color = alpha(st.gold, 90)
        cv.drawRoundRect(RectF(66f, 66f, wf - 66f, hf - 66f), 26f, 26f, p)
        p.style = Paint.Style.FILL

        val topY = if (page) (if (story) 215f else 190f) else if (story) 330f else 215f
        val botOrnY = if (page) hf - 290f else if (story) hf - 560f else hf - 430f
        ornament(cv, p, wf / 2f, topY, st.gold)
        ornament(cv, p, wf / 2f, botOrnY, st.gold)

        // نص الآيات
        val tf = Quran.typeface(ctx)
        val sb = SpannableStringBuilder()
        for (it in items) {
            if (page && it.a == 1) {
                // عنوان السورة (والبسملة) داخل الصفحة
                if (sb.isNotEmpty()) sb.append('\n')
                val h0 = sb.length
                sb.append("سورة ").append(Quran.surahName(it.s)).append('\n')
                if (it.s != 1 && it.s != 9) sb.append(Quran.BISM).append('\n')
                sb.setSpan(ForegroundColorSpan(st.gold), h0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else if (sb.isNotEmpty() && sb[sb.length - 1] != '\n') {
                sb.append(' ')
            }
            sb.append(Quran.text(it.s, it.a))
            val s0 = sb.length
            sb.append(" ﴿").append(arabicNum(it.a)).append('﴾')
            sb.setSpan(ForegroundColorSpan(st.gold), s0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
        tp.typeface = tf
        tp.color = st.fg
        val textW = w - 2 * (if (page) 110 else 150)
        val areaTop = topY + 70f
        val areaBottom = botOrnY - 70f
        val availH = areaBottom - areaTop
        var size = if (page) (if (story) 50f else 46f) else if (story) 80f else 72f
        val minSize = if (page) 18f else 26f
        fun build(): StaticLayout {
            tp.textSize = size
            return StaticLayout.Builder.obtain(sb, 0, sb.length, tp, textW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(0f, if (page) 1.45f else 1.55f)
                .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build()
        }
        var layout = build()
        while (layout.height > availH && size > minSize) {
            size -= 3f
            layout = build()
        }
        val fits = layout.height <= availH
        cv.save()
        cv.translate(if (page) 110f else 150f, areaTop + maxOf(0f, (availH - layout.height) / 2f))
        layout.draw(cv)
        cv.restore()

        // المرجع
        val rp = Paint(Paint.ANTI_ALIAS_FLAG)
        rp.typeface = tf
        rp.color = st.gold
        rp.textSize = if (page) 38f else 44f
        rp.textAlign = Paint.Align.CENTER
        cv.drawText(ref, wf / 2f, botOrnY + (if (page) 70f else 90f), rp)

        // الشعار
        try {
            val o = BitmapFactory.Options()
            o.inScaled = false
            val wm = BitmapFactory.decodeResource(ctx.resources, R.drawable.wordmark_light, o)
            if (wm != null) {
                val lh = if (page) 90f else 120f
                val lw = lh * wm.width / wm.height
                val lp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                lp.colorFilter = PorterDuffColorFilter(st.gold, PorterDuff.Mode.SRC_IN)
                lp.alpha = 235
                val bottom = hf - (if (page) 80f else 130f)
                cv.drawBitmap(wm, null, RectF(wf / 2f - lw / 2f, bottom - lh, wf / 2f + lw / 2f, bottom), lp)
                wm.recycle()
            }
        } catch (e: Exception) {
            // الشعار اختياري
        }
        return Result(bmp, fits)
    }

    private fun ornament(cv: Canvas, p: Paint, cx: Float, y: Float, gold: Int) {
        p.color = alpha(gold, 200)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        cv.drawLine(cx - 190f, y, cx - 34f, y, p)
        cv.drawLine(cx + 34f, y, cx + 190f, y, p)
        p.style = Paint.Style.FILL
        val d = Path()
        d.moveTo(cx, y - 15f)
        d.lineTo(cx + 15f, y)
        d.lineTo(cx, y + 15f)
        d.lineTo(cx - 15f, y)
        d.close()
        cv.drawPath(d, p)
    }
}
