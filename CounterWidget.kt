package com.abood.zakariya

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import kotlin.math.cos
import kotlin.math.sin

/** ويدجت العدّاد: دائرة المسبحة، اضغطها لتعدّ بدون فتح التطبيق. */
class CounterWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_BUMP = "com.abood.zakariya.WIDGET_BUMP"

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, CounterWidget::class.java))
            if (ids.isEmpty()) return
            mgr.updateAppWidget(ids, build(ctx))
        }

        private fun ringBitmap(count: Int): Bitmap {
            val s = 300
            val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val m = Store.MILESTONE
            val p = if (count > 0 && count % m == 0) 1f else (count % m).toFloat() / m
            val cx = s / 2f
            val r = s * 0.40f
            val stroke = s * 0.07f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }
            paint.color = WidgetPalette.track
            c.drawCircle(cx, cx, r, paint)
            if (p > 0f) {
                paint.color = if (p >= 1f) WidgetPalette.gold else WidgetPalette.accent
                c.drawArc(RectF(cx - r, cx - r, cx + r, cx + r), -90f, 360f * p, false, paint)
                val a = (-Math.PI / 2 + 2 * Math.PI * p).toFloat()
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WidgetPalette.gold }
                c.drawCircle(cx + r * cos(a), cx + r * sin(a), stroke * 0.65f, dot)
            }
            return bmp
        }

        private fun build(ctx: Context): RemoteViews {
            Store.init(ctx)
            val rv = RemoteViews(ctx.packageName, R.layout.widget_counter)
            val n = Store.count()
            rv.setInt(R.id.cw_root, "setBackgroundResource", WidgetPalette.bgRes)
            rv.setImageViewBitmap(R.id.cw_ring, ringBitmap(n))
            rv.setTextViewText(R.id.cw_count, arabicNum(n))
            rv.setTextColor(R.id.cw_count, WidgetPalette.fg)
            rv.setTextColor(R.id.cw_label, WidgetPalette.muted)
            val bump = PendingIntent.getBroadcast(
                ctx, 11,
                Intent(ctx, CounterWidget::class.java).setAction(ACTION_BUMP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            rv.setOnClickPendingIntent(R.id.cw_root, bump)
            return rv
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        if (intent.action == ACTION_BUMP) Store.bump() else super.onReceive(context, intent)
    }
}
