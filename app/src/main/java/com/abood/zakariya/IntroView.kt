package com.abood.zakariya

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.content.ContextCompat
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * المقدمة: قطع كلمة «زكريا» تتطاير من كل اتجاه وتتركّب، ثم تظهر لوحة الأيقونة
 * خلفها بتوهّج وشرارات، ثم تتلاشى المقدمة وتظهر الصفحة الرئيسية.
 * القطع تُبنى وقت التشغيل من wordmark_light بقناع wordmark_labels (رقم القطعة في القناة الحمراء).
 */
class IntroView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onFinished: (() -> Unit)? = null

    private class Piece(
        val bmp: Bitmap, val tcx: Float, val tcy: Float, val delay: Long,
        val ang: Float, val dist: Float, val rot0: Float, val s0: Float
    )

    private val pieces = ArrayList<Piece>()
    private var wmW = 1
    private var wmH = 1
    private var plateBmp: Bitmap? = null
    private var plateShader: BitmapShader? = null

    private val d = resources.displayMetrics.density
    private val cBg = ContextCompat.getColor(context, R.color.icon_bg)
    private val cGold = ContextCompat.getColor(context, R.color.gold)

    private val bgPaint = Paint().apply { color = cBg }
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val piecePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = cGold
    }

    private val over = OvershootInterpolator(1.3f)
    private val decel = DecelerateInterpolator(2f)

    private var t0 = 0L
    private var running = false
    private var finished = false

    private companion object {
        const val FLY_DUR = 760L
        const val STAGGER = 36L
        const val PLATE_AT = 1450L
        const val PLATE_DUR = 520L
        const val FADE_AT = 2350L
        const val TOTAL = 2850L
        const val SPARKS = 16
    }

    fun start() {
        if (running || finished) return
        buildPieces()
        if (pieces.isEmpty() || width <= 0 || height <= 0) {
            finish()
            return
        }
        layoutPlate()
        running = true
        t0 = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    private fun buildPieces() {
        try {
            val o = BitmapFactory.Options()
            o.inScaled = false
            o.inPreferredConfig = Bitmap.Config.ARGB_8888
            val wm = BitmapFactory.decodeResource(resources, R.drawable.wordmark_light, o) ?: return
            val lb = BitmapFactory.decodeResource(resources, R.drawable.wordmark_labels, o) ?: return
            if (wm.width != lb.width || wm.height != lb.height) return
            val w = wm.width
            val h = wm.height
            wmW = w
            wmH = h
            val a = IntArray(w * h)
            val l = IntArray(w * h)
            wm.getPixels(a, 0, w, 0, 0, w, h)
            lb.getPixels(l, 0, w, 0, 0, w, h)
            wm.recycle()
            lb.recycle()

            var maxId = 0
            for (v in l) {
                val id = v and 0xFF
                if (id > maxId) maxId = id
            }
            if (maxId == 0) return
            val minX = IntArray(maxId + 1) { w }
            val maxX = IntArray(maxId + 1) { -1 }
            val minY = IntArray(maxId + 1) { h }
            val maxY = IntArray(maxId + 1) { -1 }
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val id = l[y * w + x] and 0xFF
                    if (id == 0) continue
                    if (x < minX[id]) minX[id] = x
                    if (x > maxX[id]) maxX[id] = x
                    if (y < minY[id]) minY[id] = y
                    if (y > maxY[id]) maxY[id] = y
                }
            }

            class Raw(val bmp: Bitmap, val cx: Float, val cy: Float)

            val raws = ArrayList<Raw>()
            for (id in 1..maxId) {
                if (maxX[id] < 0) continue
                val bw = maxX[id] - minX[id] + 1
                val bh = maxY[id] - minY[id] + 1
                val px = IntArray(bw * bh)
                for (y in 0 until bh) {
                    for (x in 0 until bw) {
                        val sx = minX[id] + x
                        val sy = minY[id] + y
                        if ((l[sy * w + sx] and 0xFF) == id) px[y * bw + x] = a[sy * w + sx]
                    }
                }
                val bmp = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888)
                raws.add(Raw(bmp, minX[id] + bw / 2f, minY[id] + bh / 2f))
            }
            // من اليمين لليسار: القطع اليمنى تدخل أولاً
            raws.sortByDescending { it.cx }
            val rnd = java.util.Random(11L)
            for ((rank, r) in raws.withIndex()) {
                pieces.add(
                    Piece(
                        r.bmp, r.cx, r.cy, rank * STAGGER,
                        (rnd.nextFloat() * 2f * Math.PI).toFloat(),
                        0.6f + 0.5f * rnd.nextFloat(),
                        (rnd.nextFloat() - 0.5f) * 320f,
                        0.5f + 1.1f * rnd.nextFloat()
                    )
                )
            }
        } catch (e: Throwable) {
            pieces.clear()
        }
    }

    private fun plateSize(): Float = min(width, height) * 0.5f

    private fun layoutPlate() {
        val p = plateSize()
        try {
            if (plateBmp == null) {
                val o = BitmapFactory.Options()
                o.inScaled = false
                plateBmp = BitmapFactory.decodeResource(resources, R.drawable.ic_launcher_background, o)
            }
            val b = plateBmp
            if (b != null) {
                val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val m = Matrix()
                m.setScale(p / b.width, p / b.height)
                m.postTranslate(-p / 2f, -p / 2f)
                sh.setLocalMatrix(m)
                platePaint.shader = sh
                plateShader = sh
            } else {
                platePaint.color = cBg
            }
        } catch (e: Throwable) {
            platePaint.color = cBg
        }
        glowPaint.shader = RadialGradient(
            0f, 0f, p * 0.95f,
            intArrayOf(
                (cGold and 0x00FFFFFF) or (0x66 shl 24),
                cGold and 0x00FFFFFF
            ),
            floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (running && w > 0 && h > 0) layoutPlate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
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
        for (p in pieces) p.bmp.recycle()
        pieces.clear()
        plateBmp?.recycle()
        plateBmp = null
        onFinished?.invoke()
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!running || finished) return
        val t = SystemClock.uptimeMillis() - t0
        val w = width.toFloat()
        val h = height.toFloat()
        val fade = if (t > FADE_AT) 1f - ((t - FADE_AT).toFloat() / (TOTAL - FADE_AT)).coerceIn(0f, 1f) else 1f

        bgPaint.alpha = (255 * fade).toInt()
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val p = plateSize()
        val cx = w / 2f
        val cy = h * 0.45f
        val k = 0.58f * p / wmW

        // لوحة الأيقونة
        val pp = ((t - PLATE_AT).toFloat() / PLATE_DUR).coerceIn(0f, 1f)
        if (pp > 0f) {
            val e = decel.getInterpolation(pp)
            val grow = if (t > FADE_AT) 1f + 0.06f * (1f - fade) else 1f
            val s = (0.82f + 0.18f * e) * grow
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(s, s)
            glowPaint.alpha = (255 * e * fade).toInt()
            canvas.drawCircle(0f, 0f, p * 0.95f, glowPaint)
            platePaint.alpha = (255 * e * fade).toInt()
            canvas.drawRoundRect(-p / 2f, -p / 2f, p / 2f, p / 2f, p * 0.22f, p * 0.22f, platePaint)
            canvas.restore()
        }

        // القطع
        val ox = cx - wmW * k / 2f
        val oy = cy - wmH * k / 2f
        val far = max(w, h) * 0.6f
        for (pc in pieces) {
            val pr = ((t - pc.delay).toFloat() / FLY_DUR).coerceIn(0f, 1f)
            if (pr <= 0f) continue
            val e = over.getInterpolation(pr)
            val tx = ox + pc.tcx * k
            val ty = oy + pc.tcy * k
            val sx = tx + cos(pc.ang) * pc.dist * far
            val sy = ty + sin(pc.ang) * pc.dist * far
            val x = sx + (tx - sx) * e
            val y = sy + (ty - sy) * e
            val rot = pc.rot0 * (1f - e)
            val sc = (pc.s0 + (1f - pc.s0) * e) * k
            piecePaint.alpha = (255 * min(1f, pr * 3f) * fade).toInt()
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(rot)
            canvas.scale(sc, sc)
            canvas.drawBitmap(pc.bmp, -pc.bmp.width / 2f, -pc.bmp.height / 2f, piecePaint)
            canvas.restore()
        }

        // شرارات ذهبية حول اللوحة
        val st = t - (PLATE_AT + 150L)
        if (st > 0L) {
            val life = 650f
            val a = (st / life).coerceIn(0f, 1f)
            if (a < 1f) {
                for (i in 0 until SPARKS) {
                    val ang = (2.0 * Math.PI * i / SPARKS).toFloat() + 0.2f
                    val speed = (110f + (i * 37 % 90)) * d
                    val r0 = p * 0.5f + speed * (st / 1000f)
                    val x0 = cx + cos(ang) * r0
                    val y0 = cy + sin(ang) * r0
                    sparkPaint.alpha = (255 * (1f - a) * (1f - a) * fade).toInt()
                    sparkPaint.strokeWidth = (2.2f + (i % 3)) * d
                    canvas.drawLine(x0, y0, x0 - cos(ang) * 10f * d, y0 - sin(ang) * 10f * d, sparkPaint)
                }
            }
        }

        if (t >= TOTAL) finish() else postInvalidateOnAnimation()
    }
}
