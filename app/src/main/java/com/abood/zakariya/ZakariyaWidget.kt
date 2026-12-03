package com.abood.zakariya

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** ويدجت الشاشة الرئيسية: ذكر عشوائي، والضغط عليه يبدّله، وزرّان للعدّ المباشر. */
class ZakariyaWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_NEXT = "com.abood.zakariya.WIDGET_NEXT"
        const val ACTION_ISTIGHFAR = "com.abood.zakariya.WIDGET_ISTIGHFAR"
        const val ACTION_TASBIH = "com.abood.zakariya.WIDGET_TASBIH"

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ZakariyaWidget::class.java))
            if (ids.isEmpty()) return
            mgr.updateAppWidget(ids, build(ctx))
        }

        private fun pending(ctx: Context, action: String, code: Int): PendingIntent {
            val i = Intent(ctx, ZakariyaWidget::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                ctx, code, i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        private fun build(ctx: Context): RemoteViews {
            Store.init(ctx)
            val rv = RemoteViews(ctx.packageName, R.layout.widget_zakariya)
            val d = Store.shownDhikr()
            rv.setTextViewText(R.id.w_text, d.text)
            rv.setTextViewText(
                R.id.w_ist,
                "الاستغفار  " + arabicNum(Store.count(Store.ISTIGHFAR))
            )
            rv.setTextViewText(
                R.id.w_tas,
                "التسبيح  " + arabicNum(Store.count(Store.TASBIH))
            )
            rv.setOnClickPendingIntent(R.id.w_text, pending(ctx, ACTION_NEXT, 1))
            rv.setOnClickPendingIntent(R.id.w_ist, pending(ctx, ACTION_ISTIGHFAR, 2))
            rv.setOnClickPendingIntent(R.id.w_tas, pending(ctx, ACTION_TASBIH, 3))
            val open = PendingIntent.getActivity(
                ctx, 4, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            rv.setOnClickPendingIntent(R.id.w_open, open)
            return rv
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        Store.init(context)
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        when (intent.action) {
            ACTION_NEXT -> Store.nextRandom()
            ACTION_ISTIGHFAR -> Store.bump(Store.ISTIGHFAR)
            ACTION_TASBIH -> Store.bump(Store.TASBIH)
            else -> super.onReceive(context, intent)
        }
    }
}
