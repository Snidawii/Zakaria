package com.abood.zakariya

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** ويدجت الأذكار: ذكر عشوائي، والضغط عليه يبدّله. */
class ZakariyaWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_NEXT = "com.abood.zakariya.WIDGET_NEXT"

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ZakariyaWidget::class.java))
            if (ids.isEmpty()) return
            mgr.updateAppWidget(ids, build(ctx))
        }

        private fun build(ctx: Context): RemoteViews {
            Store.init(ctx)
            val rv = RemoteViews(ctx.packageName, R.layout.widget_zakariya)
            rv.setInt(R.id.w_root, "setBackgroundResource", WidgetPalette.bgRes)
            val d = Store.shownDhikr()
            rv.setTextViewText(R.id.w_text, d.text)
            rv.setTextColor(R.id.w_text, WidgetPalette.fg)
            val ex = d.extra()
            rv.setTextViewText(R.id.w_extra, ex)
            rv.setTextColor(R.id.w_extra, WidgetPalette.muted)
            rv.setViewVisibility(R.id.w_extra, if (ex.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE)
            rv.setTextColor(R.id.w_open, WidgetPalette.gold)
            rv.setTextColor(R.id.w_hint, WidgetPalette.muted)
            val next = PendingIntent.getBroadcast(
                ctx, 1,
                Intent(ctx, ZakariyaWidget::class.java).setAction(ACTION_NEXT),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            rv.setOnClickPendingIntent(R.id.w_text, next)
            val open = PendingIntent.getActivity(
                ctx, 4, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            rv.setOnClickPendingIntent(R.id.w_open, open)
            return rv
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Store.init(context)
        updateAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        if (intent.action == ACTION_NEXT) Store.nextRandom() else super.onReceive(context, intent)
    }
}
