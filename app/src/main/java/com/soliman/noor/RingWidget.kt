package com.soliman.noor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Calendar

/**
 * The 1x1 card: an open ring that fills as the stretch to the next prayer passes, a bead on the
 * head of the arc, the time left in hours and minutes inside it, the prayer's own time under a
 * hairline, and the prayer's name under the ring.
 *
 * It is one bitmap, drawn by [PrayerWidgetArt.drawRing], so the card is exactly what was drawn and
 * the launcher never has to lay anything out. It is redrawn once a minute by the same inexact
 * repeating alarm the other cards use, and exactly at each prayer time, so the arc and the bead
 * move on their own without our code running between those. A deeply sleeping phone can batch the
 * minute tick and leave the arc a minute behind until the next update: the card never claims a
 * precision it does not have.
 */
object NextRingWidget {
    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, NextRingWidgetProvider::class.java))
        for (id in ids) mgr.updateAppWidget(id, viewsFor(ctx, id))
    }

    fun viewsFor(ctx: Context, widgetId: Int): RemoteViews {
        val opts = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
        val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 56).takeIf { it > 0 } ?: 56
        val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 56).takeIf { it > 0 } ?: 56
        return views(ctx, w, h)
    }

    fun views(ctx: Context, width: Int, height: Int, now: Calendar = Calendar.getInstance()): RemoteViews {
        val f = PrayerWidget.frame(ctx, now)
        val art = PrayerWidgetArt.drawRing(ctx, f, width, height)
        val rv = RemoteViews(ctx.packageName, R.layout.widget_ring)
        rv.setImageViewBitmap(R.id.widget_ring_art, art)
        rv.setContentDescription(
            R.id.widget_ring_root,
            "باقي ${f.remaining} على ${f.nextName} ${f.nextTime}"
        )
        rv.setOnClickPendingIntent(R.id.widget_ring_root, PendingIntent.getActivity(
            ctx, 6,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ))
        return rv
    }
}

/** The 1x1 card's own receiver: the system events that can move the next prayer redraw it. */
class NextRingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, NextRingWidget.viewsFor(ctx, id))
        PrayerWidget.refresh(ctx)
    }

    override fun onAppWidgetOptionsChanged(
        ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        mgr.updateAppWidget(id, NextRingWidget.viewsFor(ctx, id))
    }

    override fun onEnabled(ctx: Context) {
        PrayerWidget.refresh(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_PRESENT -> PrayerWidget.refresh(ctx)
            else -> super.onReceive(ctx, intent)
        }
    }
}
