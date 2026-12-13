package com.soliman.noor

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * The home-screen widget, drawn to his reference card: the day large with both its dates and the
 * city, the prayer coming up in a glass panel with a countdown that ticks on its own, the bar with
 * its marker and how much of the stretch has gone, the pill that records the prayer he is in, the
 * six prayers of the day as cards he can tick off, and the day's total.
 *
 * It is a plain RemoteViews widget, so the launcher draws it and nothing has to stay running.
 * The countdown is a Chronometer counting down to the next prayer's time: the launcher repaints the
 * seconds itself, so no alarm, service or wakeup of ours is behind the tick. Everything else on the
 * card (bar, percentage, the words, the prayer states) is refreshed once a minute by an inexact
 * repeating alarm the system is free to batch, and again the moment he unlocks the phone, when the
 * clock or the timezone changes, after a reboot, and after any prayer is logged, so the widget and
 * the app never disagree. One exact alarm is set for the next prayer's own minute so the countdown
 * starts over on the next prayer instead of running past zero.
 */
object PrayerWidget {
    const val ACTION_TICK = "com.soliman.noor.widget.TICK"
    const val ACTION_FLIP = "com.soliman.noor.widget.FLIP"
    const val ACTION_ROLL = "com.soliman.noor.widget.ROLL"
    const val ACTION_LOG = "com.soliman.noor.widget.LOG"
    const val EXTRA_STATE = "state"
    const val EXTRA_PRAYER = "prayer"

    private const val TICK_MS = 60_000L

    /** One prayer of the day as the card row shows it. A sunrise card carries no key: it is a time,
     *  not a prayer, so it has nothing to tick off. */
    data class Card(
        val key: String,
        val label: String,
        val time: String,
        val state: Int,
        val day: String,
        val isNext: Boolean
    ) {
        val marked: Boolean get() = state > 0
    }

    /** Everything the widget draws. One frame per redraw, read from the same calculators and the
     *  same store the app reads, which is why the two can never drift apart. */
    data class Frame(
        val dayName: String,
        val dates: String,
        val city: String,
        val nextName: String,
        val nextTime: String,
        /** Milliseconds from now to the next prayer: what the Chronometer counts down. */
        val leftMs: Long,
        val remaining: String,
        val percent: String,
        val elapsed: Int,
        val span: Int,
        val cards: List<Card>,
        val currentKey: String,
        val currentLabel: String,
        val currentDay: String,
        val done: Int
    )

    /** The four codes, in the order the card lays them out. The first is the big pill: the usual
     *  tap, and the only one that is filled. */
    private val CODES = listOf(
        R.id.widget_cta to Tracker.PRAYED,
        R.id.widget_chip_ontime to 1,
        R.id.widget_chip_jamaa to 2,
        R.id.widget_chip_mosque to 3
    )

    /** The six cards, in the order PrayerCalc returns the times: the card, its icon, its name, its
     *  time, its tick box and the word under it. */
    private val CARD_IDS = listOf(
        R.id.widget_card_fajr, R.id.widget_card_dhuhr,
        R.id.widget_card_asr, R.id.widget_card_maghrib, R.id.widget_card_isha
    )

    /** [now] is the clock the card is drawn for. It is a parameter rather than a hidden read of the
     *  system clock, so a render test can draw the same card at two different minutes and see the
     *  bar and the percentage move; on a phone it is always the current time. */
    fun frame(ctx: Context, now: Calendar = Calendar.getInstance()): Frame {
        val loc = PrayerConfig.resolve(ctx, deviceLocation(ctx))
        val method = PrayerConfig.method(ctx)
        val times = PrayerCalc.times(now, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes)
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val (todayNext, _) = PrayerCalc.next(times, nowMin)
        val tomorrow = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val next = if (todayNext.minutes() <= nowMin) {
            PrayerCalc.times(tomorrow, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes).first()
        } else todayNext

        // The instant the next prayer comes in, which is what the countdown counts down to.
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, next.minutes() / 60)
            set(Calendar.MINUTE, next.minutes() % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_MONTH, 1)
        }
        val leftMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
        val left = ((leftMs + 59_999L) / 60_000L).toInt()

        // The prayer he is praying right now is the latest one whose time has already come in.
        // Before fajr that is last night's isha, so a late isha lands on the day it belongs to.
        val started = Tracker.PRAYERS.mapNotNull { (k, l) ->
            times.firstOrNull { it.name == l }?.let { Triple(k, l, it.minutes()) }
        }.filter { it.third <= nowMin }

        val todayKey = Tracker.dayKey(now)
        val yesterdayCal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
        val yesterdayKey = Tracker.dayKey(yesterdayCal)

        var day = todayKey
        var key = "isha"
        var label = "العشاء"
        if (started.isEmpty()) {
            day = yesterdayKey
        } else {
            val last = started.last()
            key = last.first
            label = last.second
        }

        // The bar measures the stretch he is inside right now: from the prayer that has come in to
        // the one coming up. It fills a little more every minute and starts over on the next prayer.
        val prevStart = started.lastOrNull()?.third ?: (times.last().minutes() - 24 * 60)
        val nextStart = if (next.minutes() > nowMin) next.minutes() else next.minutes() + 24 * 60
        val span = (nextStart - prevStart).coerceAtLeast(1)
        val elapsed = (nowMin - prevStart).coerceIn(0, span)

        // A card is read and written on the day its own time last came in, so a card tapped after
        // midnight still belongs to the prayer it is about.
        val cards = times.filterNot { it.name == "الشروق" }.map { p ->
            val entry = Tracker.PRAYERS.firstOrNull { it.second == p.name }
            if (entry == null) {
                Card("", p.name, clock(p.minutes()), 0, "", false)
            } else {
                val cardDay = if (p.minutes() <= nowMin) todayKey else yesterdayKey
                Card(
                    key = entry.first,
                    label = p.name,
                    time = clock(p.minutes()),
                    state = Tracker.get(ctx, cardDay, entry.first),
                    day = cardDay,
                    isNext = p.name == next.name
                )
            }
        }

        // The dates come from the same instant as the times, so a frame drawn across midnight
        // cannot carry today's times beside yesterday's date (or the other way round).
        val todayEpoch = HijriCal.epochOf(now)
        val city = PrayerConfig.cities.getOrNull(Prefs.city(ctx))?.name ?: "موقعي الحالي"

        return Frame(
            dayName = HijriCal.weekDays[HijriCal.weekday(todayEpoch)],
            dates = HijriCal.gregorianShort(todayEpoch) + " · " + HijriCal.text(HijriCal.fromEpoch(todayEpoch)),
            city = city,
            nextName = next.name,
            nextTime = clock(next.minutes()),
            leftMs = leftMs,
            remaining = remainingWords(left),
            percent = arabicNum(Math.round(elapsed * 100f / span)) + "٪",
            elapsed = elapsed,
            span = span,
            cards = cards,
            currentKey = key,
            currentLabel = label,
            currentDay = day,
            done = Tracker.dayDone(ctx, todayKey)
        )
    }

    /** The day a tap on this prayer's card belongs to: the day its time last came in. */
    fun dayFor(ctx: Context, prayerKey: String): String {
        val cal = Calendar.getInstance()
        val label = Tracker.PRAYERS.firstOrNull { it.first == prayerKey }?.second ?: return Tracker.dayKey(cal)
        val loc = PrayerConfig.resolve(ctx, deviceLocation(ctx))
        val method = PrayerConfig.method(ctx)
        val times = PrayerCalc.times(cal, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes)
        val mins = times.firstOrNull { it.name == label }?.minutes() ?: return Tracker.dayKey(cal)
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        if (mins <= nowMin) return Tracker.dayKey(cal)
        val yesterday = Calendar.getInstance()
        yesterday.add(Calendar.DAY_OF_MONTH, -1)
        return Tracker.dayKey(yesterday)
    }

    /** 15:45 reads as ٣:٤٥ م, the way every other time in the widget reads. */
    private fun clock(minutes: Int): String {
        val h24 = (minutes / 60) % 24
        val suffix = if (h24 < 12) "ص" else "م"
        val h = if (h24 % 12 == 0) 12 else h24 % 12
        return arabicNum(h) + ":" + two(minutes % 60) + " " + suffix
    }

    private fun two(n: Int): String = if (n < 10) "٠" + arabicNum(n) else arabicNum(n)

    private fun hours(n: Int): String = when {
        n == 1 -> "ساعة"
        n == 2 -> "ساعتين"
        n in 3..10 -> arabicNum(n) + " ساعات"
        else -> arabicNum(n) + " ساعة"
    }

    private fun minutes(n: Int): String = when {
        n == 1 -> "دقيقة"
        n == 2 -> "دقيقتين"
        n in 3..10 -> arabicNum(n) + " دقائق"
        else -> arabicNum(n) + " دقيقة"
    }

    /** "باقي ساعة و١٨ دقيقة", said the way it is said, not "باقي 1 ساعة". */
    fun remainingWords(left: Int): String {
        val h = left / 60
        val m = left % 60
        return when {
            h == 0 && m == 0 -> "دلوقتي"
            h == 0 -> "باقي " + minutes(m)
            m == 0 -> "باقي " + hours(h)
            else -> "باقي " + hours(h) + " و" + minutes(m)
        }
    }

    fun views(ctx: Context): RemoteViews = views(ctx, 320, 325)

    fun views(ctx: Context, width: Int, height: Int, now: Calendar = Calendar.getInstance()): RemoteViews {
        val compact = height < 200 || width < 245
        val f = frame(ctx, now)
        val art = PrayerWidgetArt.draw(ctx, f, width, height, compact)
        val rv = RemoteViews(ctx.packageName, if (compact) R.layout.widget_prayer_compact else R.layout.widget_prayer)
        rv.setImageViewBitmap(R.id.widget_art, art.bitmap)
        rv.setContentDescription(R.id.widget_root, "${f.dayName}، ${f.dates}، ${f.city}، الصلاة القادمة ${f.nextName} ${f.nextTime}")
        rv.setOnClickPendingIntent(R.id.widget_root, openIntent(ctx))
        // Static labels and card copy are Cairo pixels, independent of the launcher. A native
        // widget Chronometer keeps the seconds live without background redraws or a persistent service.
        rv.setChronometerCountDown(R.id.widget_countdown, true)
        rv.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + f.leftMs, null, true)
        rv.setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_DIP, art.clockSizeDp)
        val d = ctx.resources.displayMetrics.density
        rv.setViewPadding(R.id.widget_countdown, 0, (height * .008f * d).toInt(), (width * .057f * d).toInt(), 0)
        if (Build.VERSION.SDK_INT >= 31) {
            val heroH = if (compact) .70f else .34f
            rv.setViewLayoutHeight(R.id.widget_actions, height * heroH * .32f, TypedValue.COMPLEX_UNIT_DIP)
        }
        val actionNames = listOf("تم إتمام ${f.currentLabel}", "في الوقت", "جماعة", "في المسجد")
        CODES.forEachIndexed { i, (id, state) ->
            rv.setContentDescription(id, actionNames[i])
            rv.setOnClickPendingIntent(id, logIntent(ctx, 100 + state, null, state))
        }
        if (!compact) f.cards.forEachIndexed { i, card ->
            val id = CARD_IDS.getOrNull(i) ?: return@forEachIndexed
            rv.setContentDescription(id, "${card.label} ${card.time}" + if (card.marked) "، تم التسجيل" else "")
            if (card.key.isNotEmpty()) rv.setOnClickPendingIntent(id, logIntent(ctx, 200 + i, card.key, Tracker.PRAYED))
        }
        return rv
    }

    /** Use the measured launcher rectangle, not thresholds based on nominal cell count. */
    fun viewsFor(ctx: Context, widgetId: Int): RemoteViews {
        val opts = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
        val narrow = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320).takeIf { it > 0 } ?: 320
        val short = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 325).takeIf { it > 0 } ?: 325
        if (Build.VERSION.SDK_INT >= 33) {
            val sizes = opts.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, android.util.SizeF::class.java)
            // Two orientation alternatives fit the bitmap budget even on small-memory phones.
            // Newer launchers advertise the exact width/height pair they use for each one.
            if (!sizes.isNullOrEmpty() && sizes.size <= 2) {
                val exact = sizes.distinct().filter { it.width > 0 && it.height > 0 }
                if (exact.isNotEmpty()) return RemoteViews(exact.associateWith {
                    views(ctx, it.width.toInt(), it.height.toInt())
                })
            }
        }
        val wide = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, narrow).coerceAtLeast(narrow)
        val tall = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, short).coerceAtLeast(short)
        return if (wide == narrow && short == tall) views(ctx, narrow, tall)
        else RemoteViews(views(ctx, wide, short), views(ctx, narrow, tall))
    }

    /** Redraws every copy of the widget on the home screen, re-arms the minute tick, and sets the
     *  one exact alarm that starts the countdown over on the next prayer. */
    fun refresh(ctx: Context) {
        updateAll(ctx)
        NextPrayerWidget.updateAll(ctx)
        schedule(ctx)
        scheduleFlip(ctx)
    }

    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, PrayerWidgetProvider::class.java))
        if (ids.isEmpty()) return
        for (id in ids) mgr.updateAppWidget(id, viewsFor(ctx, id))
    }

    private fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // The minute tick below is inexact and the phone may be asleep for hours, so the day itself
        // gets one wake just after midnight: that is what keeps the card on today's date and times
        // instead of last night's until he happens to unlock it.
        val roll = rollIntent(ctx)
        am.cancel(roll)
        val midnight = (Calendar.getInstance() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 1); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        try {
            am.setExact(AlarmManager.RTC_WAKEUP, midnight.timeInMillis, roll)
        } catch (e: Exception) {
            am.set(AlarmManager.RTC_WAKEUP, midnight.timeInMillis, roll)
        }
        val pi = tickIntent(ctx)
        am.cancel(pi)
        // Inexact on purpose: the system is free to batch this with other work, and the minute is
        // all the bar, the percentage and the words need. No wakelock, no wake-up broadcast.
        am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + TICK_MS, TICK_MS, pi)
    }

    /** One alarm at the next prayer's own minute, so the countdown lands on the next prayer instead
     *  of running past zero until something else redraws the card. It wakes the phone on purpose:
     *  the live countdown is the launcher's Chronometer, and a phone asleep across a prayer time
     *  would otherwise wake up counting down past zero until he happened to unlock it. Five of
     *  these a day, one per prayer. */
    private fun scheduleFlip(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = flipIntent(ctx)
        am.cancel(pi)
        val at = System.currentTimeMillis() + frame(ctx).leftMs + 1_000L
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun stop(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(tickIntent(ctx))
        am.cancel(flipIntent(ctx))
        am.cancel(rollIntent(ctx))
    }

    private fun rollIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 4,
        Intent(ctx, PrayerWidgetProvider::class.java).setAction(ACTION_ROLL),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun tickIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1,
        Intent(ctx, PrayerWidgetProvider::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun flipIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 3,
        Intent(ctx, PrayerWidgetProvider::class.java).setAction(ACTION_FLIP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun logIntent(ctx: Context, request: Int, prayer: String?, state: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, request,
            Intent(ctx, PrayerWidgetProvider::class.java)
                .setAction(ACTION_LOG)
                .putExtra(EXTRA_STATE, state)
                .putExtra(EXTRA_PRAYER, prayer ?: ""),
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
        for (id in ids) mgr.updateAppWidget(id, PrayerWidget.viewsFor(ctx, id))
        PrayerWidget.refresh(ctx)
    }

    /** A resize can cross a size where the card drops rows, so redraw on it. */
    override fun onAppWidgetOptionsChanged(
        ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        mgr.updateAppWidget(id, PrayerWidget.viewsFor(ctx, id))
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
                val state = intent.getIntExtra(PrayerWidget.EXTRA_STATE, Tracker.PRAYED)
                val prayer = intent.getStringExtra(PrayerWidget.EXTRA_PRAYER).orEmpty()
                // Tracker.log is the one write path: it refreshes the widget and wakes the screens
                // that show the logs, so the widget and the app can never disagree.
                if (prayer.isEmpty()) {
                    val f = PrayerWidget.frame(ctx)
                    Tracker.log(ctx, f.currentDay, f.currentKey, state)
                } else {
                    val day = PrayerWidget.dayFor(ctx, prayer)
                    val logged = Tracker.get(ctx, day, prayer)
                    // A tap ticks a prayer; a second tap on the same card clears it, so a mistap is
                    // undoable from the widget instead of needing the app.
                    Tracker.log(ctx, day, prayer, if (logged > 0 && state == Tracker.PRAYED) 0 else state)
                }
            }
            PrayerWidget.ACTION_TICK,
            PrayerWidget.ACTION_FLIP,
            PrayerWidget.ACTION_ROLL,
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

/**
 * The small card he asked for: the prayer coming up, its time, and how long is left, in Cairo and
 * nothing else. It reads the same frame the big card draws, so the two can never disagree.
 */
object NextPrayerWidget {
    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, NextPrayerWidgetProvider::class.java))
        for (id in ids) mgr.updateAppWidget(id, viewsFor(ctx, id))
    }

    fun viewsFor(ctx: Context, widgetId: Int): RemoteViews {
        val opts = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
        val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 220).takeIf { it > 0 } ?: 220
        val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 44).takeIf { it > 0 } ?: 44
        return views(ctx, w, h)
    }

    fun views(ctx: Context, width: Int, height: Int, now: Calendar = Calendar.getInstance()): RemoteViews {
        val f = PrayerWidget.frame(ctx, now)
        val art = PrayerWidgetArt.drawNext(ctx, f, width, height)
        val rv = RemoteViews(ctx.packageName, R.layout.widget_next)
        rv.setImageViewBitmap(R.id.widget_next_art, art.bitmap)
        rv.setContentDescription(R.id.widget_next_root, "الصلاة القادمة ${f.nextName} ${f.nextTime}، ${f.remaining}")
        rv.setOnClickPendingIntent(R.id.widget_next_root, PendingIntent.getActivity(
            ctx, 5,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ))
        // The remaining time is the launcher's own Chronometer counting down to the instant of the
        // next prayer, so it repaints every second with nothing of ours running: no alarm, no
        // service, no wakeup. The stacked card has no room for it and draws the words itself.
        if (art.clockSizeDp > 0f) {
            val d = ctx.resources.displayMetrics.density
            rv.setViewVisibility(R.id.widget_next_countdown, View.VISIBLE)
            rv.setChronometerCountDown(R.id.widget_next_countdown, true)
            rv.setChronometer(R.id.widget_next_countdown, SystemClock.elapsedRealtime() + f.leftMs, null, true)
            rv.setTextViewTextSize(R.id.widget_next_countdown, TypedValue.COMPLEX_UNIT_DIP, art.clockSizeDp)
            rv.setViewPadding(R.id.widget_next_countdown, (art.clockPadDp * d).toInt(), 0, 0, 0)
        } else {
            rv.setViewVisibility(R.id.widget_next_countdown, View.GONE)
        }
        return rv
    }
}

/** The small card's own receiver: the system events that can move the next prayer redraw it. */
class NextPrayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, NextPrayerWidget.viewsFor(ctx, id))
        PrayerWidget.refresh(ctx)
    }

    override fun onAppWidgetOptionsChanged(
        ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        mgr.updateAppWidget(id, NextPrayerWidget.viewsFor(ctx, id))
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
