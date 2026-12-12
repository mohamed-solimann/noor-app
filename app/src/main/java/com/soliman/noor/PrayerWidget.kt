package com.soliman.noor

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Calendar

/**
 * The home-screen widget: the prayer coming up, how long is left on it, and the four codes he
 * logs a prayer with, all without opening the app.
 *
 * It is a plain RemoteViews widget, so the launcher draws it and nothing has to stay running.
 * The countdown text is refreshed once a minute by an inexact repeating alarm, which the system
 * batches and which we never hold a wakelock for; the widget also refreshes itself the moment he
 * unlocks the phone, when the clock or the timezone changes, after a reboot, and after any prayer
 * is logged (from here or from inside the app), so the widget and the app never disagree.
 */
object PrayerWidget {
    const val ACTION_TICK = "com.soliman.noor.widget.TICK"
    const val ACTION_LOG = "com.soliman.noor.widget.LOG"
    const val EXTRA_STATE = "state"

    private const val TICK_MS = 60_000L

    /** What the widget shows: the prayer coming up, and the one he is in now (the one a tap logs). */
    data class Frame(
        val nextName: String,
        val nextTime: String,
        val countdown: String,
        val currentKey: String,
        val currentLabel: String,
        val currentDay: String
    )

    /** The four codes, in the order the widget lays them out, with the id of each chip. */
    private val CHIPS = listOf(
        R.id.widget_chip_ontime to 1,
        R.id.widget_chip_jamaa to 2,
        R.id.widget_chip_mosque to 3,
        R.id.widget_chip_prayed to Tracker.PRAYED
    )

    fun frame(ctx: Context): Frame {
        val cal = Calendar.getInstance()
        val loc = PrayerConfig.resolve(ctx, deviceLocation(ctx))
        val method = PrayerConfig.method(ctx)
        val times = PrayerCalc.times(cal, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes)
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val (next, left) = PrayerCalc.next(times, nowMin)

        // The prayer he is praying right now is the latest one whose time has already come in.
        // Before fajr that is last night's isha, so a late isha lands on the day it belongs to.
        var day = Tracker.dayKey(cal)
        var key = "isha"
        var label = "العشاء"
        val started = Tracker.PRAYERS.mapNotNull { (k, l) ->
            times.firstOrNull { it.name == l }?.let { Triple(k, l, it.minutes()) }
        }.filter { it.third <= nowMin }
        if (started.isEmpty()) {
            val yesterday = Calendar.getInstance()
            yesterday.add(Calendar.DAY_OF_MONTH, -1)
            day = Tracker.dayKey(yesterday)
        } else {
            val last = started.last()
            key = last.first
            label = last.second
        }

        return Frame(
            nextName = next.name,
            nextTime = clock(next.minutes()),
            countdown = countdown(left),
            currentKey = key,
            currentLabel = label,
            currentDay = day
        )
    }

    /** 15:45 reads as ٣:٤٥ م, the way every other time in the app reads. */
    private fun clock(minutes: Int): String {
        val h24 = (minutes / 60) % 24
        val suffix = if (h24 < 12) "ص" else "م"
        val h = if (h24 % 12 == 0) 12 else h24 % 12
        return "${arabicNum(h)}:${two(minutes % 60)} $suffix"
    }

    private fun two(n: Int): String = if (n < 10) "٠" + arabicNum(n) else arabicNum(n)

    private fun countdown(left: Int): String = "${arabicNum(left / 60)}:${two(left % 60)}"

    fun views(ctx: Context): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_prayer)
        val f = frame(ctx)
        rv.setTextViewText(R.id.widget_name, f.nextName)
        rv.setTextViewText(R.id.widget_time, f.nextTime)
        rv.setTextViewText(R.id.widget_countdown, f.countdown)

        val logged = Tracker.get(ctx, f.currentDay, f.currentKey)
        val loggedLabel = Tracker.STATES.firstOrNull { it.first == logged }?.second
        rv.setTextViewText(
            R.id.widget_log_caption,
            if (logged > 0 && loggedLabel != null) "${f.currentLabel}: $loggedLabel ✓"
            else "سجّل ${f.currentLabel}"
        )
        for ((id, state) in CHIPS) {
            rv.setInt(
                id, "setBackgroundResource",
                if (logged == state) R.drawable.widget_chip_on else R.drawable.widget_chip
            )
            rv.setOnClickPendingIntent(id, logIntent(ctx, state))
        }
        rv.setOnClickPendingIntent(R.id.widget_root, openIntent(ctx))
        return rv
    }

    /** Redraws every copy of the widget on the home screen and re-arms the minute tick. */
    fun refresh(ctx: Context) {
        updateAll(ctx)
        schedule(ctx)
    }

    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, PrayerWidgetProvider::class.java))
        if (ids.isEmpty()) return
        for (id in ids) mgr.updateAppWidget(id, views(ctx))
    }

    private fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = tickIntent(ctx)
        am.cancel(pi)
        // Inexact on purpose: the system is free to batch this with other work, and the minute is
        // all the countdown needs. No wakelock, no wake-up broadcast of our own.
        am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + TICK_MS, TICK_MS, pi)
    }

    fun stop(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(tickIntent(ctx))
    }

    private fun tickIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1,
        Intent(ctx, PrayerWidgetProvider::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun logIntent(ctx: Context, state: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, 100 + state,
        Intent(ctx, PrayerWidgetProvider::class.java)
            .setAction(ACTION_LOG)
            .putExtra(EXTRA_STATE, state),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun openIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 2,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** Receives the widget's own taps and the system events the countdown depends on. */
class PrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, PrayerWidget.views(ctx))
        PrayerWidget.refresh(ctx)
    }

    override fun onEnabled(ctx: Context) {
        PrayerWidget.refresh(ctx)
    }

    override fun onDisabled(ctx: Context) {
        PrayerWidget.stop(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            PrayerWidget.ACTION_LOG -> {
                // The widget is drawn from the same store the app reads, so one write is enough:
                // Tracker.log also refreshes the widget and wakes the screens that show the logs.
                val state = intent.getIntExtra(PrayerWidget.EXTRA_STATE, 1)
                val f = PrayerWidget.frame(ctx)
                Tracker.log(ctx, f.currentDay, f.currentKey, state)
            }
            PrayerWidget.ACTION_TICK,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_PRESENT -> PrayerWidget.refresh(ctx)
            else -> super.onReceive(ctx, intent)
        }
    }
}
