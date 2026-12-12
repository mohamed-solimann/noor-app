package com.soliman.noor

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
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
    const val ACTION_LOG = "com.soliman.noor.widget.LOG"
    const val EXTRA_STATE = "state"
    const val EXTRA_PRAYER = "prayer"

    private const val TICK_MS = 60_000L

    /** How much of the card a placed widget has room for. The launcher hands us the height, and a
     *  shorter copy drops rows instead of clipping them: XL keeps the three quieter codes as well,
     *  FULL is the reference card, MEDIUM loses the codes and the day's total, and COMPACT keeps
     *  only the header and the prayer coming up. */
    enum class Size { XL, FULL, MEDIUM, COMPACT }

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
        intArrayOf(R.id.widget_card_fajr, R.id.widget_c_fajr_icon, R.id.widget_c_fajr_name, R.id.widget_c_fajr_time, R.id.widget_c_fajr_tick, R.id.widget_c_fajr_state),
        intArrayOf(R.id.widget_card_sunrise, R.id.widget_c_sunrise_icon, R.id.widget_c_sunrise_name, R.id.widget_c_sunrise_time, R.id.widget_c_sunrise_tick, R.id.widget_c_sunrise_state),
        intArrayOf(R.id.widget_card_dhuhr, R.id.widget_c_dhuhr_icon, R.id.widget_c_dhuhr_name, R.id.widget_c_dhuhr_time, R.id.widget_c_dhuhr_tick, R.id.widget_c_dhuhr_state),
        intArrayOf(R.id.widget_card_asr, R.id.widget_c_asr_icon, R.id.widget_c_asr_name, R.id.widget_c_asr_time, R.id.widget_c_asr_tick, R.id.widget_c_asr_state),
        intArrayOf(R.id.widget_card_maghrib, R.id.widget_c_maghrib_icon, R.id.widget_c_maghrib_name, R.id.widget_c_maghrib_time, R.id.widget_c_maghrib_tick, R.id.widget_c_maghrib_state),
        intArrayOf(R.id.widget_card_isha, R.id.widget_c_isha_icon, R.id.widget_c_isha_name, R.id.widget_c_isha_time, R.id.widget_c_isha_tick, R.id.widget_c_isha_state)
    )

    private val ICONS = listOf(
        R.drawable.widget_ic_fajr, R.drawable.widget_ic_sunrise, R.drawable.widget_ic_dhuhr,
        R.drawable.widget_ic_asr, R.drawable.widget_ic_maghrib, R.drawable.widget_ic_isha
    )

    private val ICONS_DIM = listOf(
        R.drawable.widget_ic_fajr_dim, R.drawable.widget_ic_sunrise_dim, R.drawable.widget_ic_dhuhr_dim,
        R.drawable.widget_ic_asr_dim, R.drawable.widget_ic_maghrib_dim, R.drawable.widget_ic_isha_dim
    )

    private val SEGMENTS = listOf(
        R.id.widget_seg_1, R.id.widget_seg_2, R.id.widget_seg_3, R.id.widget_seg_4, R.id.widget_seg_5
    )

    /** [now] is the clock the card is drawn for. It is a parameter rather than a hidden read of the
     *  system clock, so a render test can draw the same card at two different minutes and see the
     *  bar and the percentage move; on a phone it is always the current time. */
    fun frame(ctx: Context, now: Calendar = Calendar.getInstance()): Frame {
        val loc = PrayerConfig.resolve(ctx, deviceLocation(ctx))
        val method = PrayerConfig.method(ctx)
        val times = PrayerCalc.times(now, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes)
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val (next, left) = PrayerCalc.next(times, nowMin)

        // The instant the next prayer comes in, which is what the countdown counts down to.
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, next.minutes() / 60)
            set(Calendar.MINUTE, next.minutes() % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_MONTH, 1)
        }
        val leftMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)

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
        val cards = times.map { p ->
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

        val todayEpoch = HijriCal.todayEpoch()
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
            done = cards.count { it.key.isNotEmpty() && it.state > 0 }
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

    fun views(ctx: Context): RemoteViews = views(ctx, Size.FULL)

    fun views(ctx: Context, size: Size, now: Calendar = Calendar.getInstance()): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_prayer)
        val f = frame(ctx, now)

        rv.setTextViewText(R.id.widget_day, f.dayName)
        rv.setTextViewText(R.id.widget_dates, f.dates)
        rv.setTextViewText(R.id.widget_city, f.city)

        rv.setTextViewText(R.id.widget_name, "صلاة " + f.nextName)
        rv.setTextViewText(R.id.widget_time, f.nextTime)
        // The countdown is a Chronometer counting down to the next prayer's own minute: the
        // launcher repaints the seconds itself, so nothing of ours runs between refreshes.
        rv.setChronometerCountDown(R.id.widget_countdown, true)
        rv.setChronometer(
            R.id.widget_countdown,
            SystemClock.elapsedRealtime() + f.leftMs,
            null,
            true
        )
        rv.setTextViewText(R.id.widget_remaining, f.remaining)
        rv.setTextViewText(R.id.widget_percent, f.percent)
        rv.setImageViewBitmap(R.id.widget_bar, barBitmap(ctx, f))

        // The pill and the three codes all record the prayer he is inside of now.
        val logged = Tracker.get(ctx, f.currentDay, f.currentKey)
        for ((id, state) in CODES) {
            val on = logged == state
            if (id == R.id.widget_cta) {
                rv.setTextViewText(
                    id,
                    if (on) "تم إتمام " + f.currentLabel + " ✓" else "تم إتمام " + f.currentLabel
                )
                rv.setInt(
                    id, "setBackgroundResource",
                    if (on) R.drawable.widget_primary_on else R.drawable.widget_primary
                )
            } else {
                rv.setInt(
                    id, "setBackgroundResource",
                    if (on) R.drawable.widget_chip_on else R.drawable.widget_chip
                )
            }
            rv.setOnClickPendingIntent(id, logIntent(ctx, 100 + state, null, state))
        }

        f.cards.forEachIndexed { i, card ->
            val ids = CARD_IDS.getOrNull(i) ?: return@forEachIndexed
            rv.setInt(
                ids[0], "setBackgroundResource",
                if (card.marked || card.isNext) R.drawable.widget_card_hl else R.drawable.widget_card
            )
            rv.setImageViewResource(ids[1], if (card.marked || card.isNext) ICONS[i] else ICONS_DIM[i])
            rv.setTextViewText(ids[2], card.label)
            rv.setTextViewText(ids[3], card.time)
            // The tick box carries the recorded state; the word under it is only for the prayer
            // coming up, so a card never says the same thing twice.
            rv.setImageViewResource(
                ids[4],
                if (card.marked) R.drawable.widget_tick_on else R.drawable.widget_tick
            )
            rv.setTextViewText(ids[5], if (card.isNext) "قادمة" else "")
            if (card.key.isNotEmpty()) {
                rv.setOnClickPendingIntent(ids[0], logIntent(ctx, 200 + i, card.key, Tracker.PRAYED))
            }
        }

        rv.setTextViewText(R.id.widget_footer_text, "صلوات اليوم " + arabicNum(f.done) + "/٥ تمت")
        f.cards.filter { it.key.isNotEmpty() }.forEachIndexed { i, card ->
            val seg = SEGMENTS.getOrNull(i) ?: return@forEachIndexed
            rv.setInt(
                seg, "setBackgroundResource",
                if (card.state > 0) R.drawable.widget_seg_on else R.drawable.widget_seg
            )
        }

        when (size) {
            Size.XL -> {}
            Size.FULL -> rv.setViewVisibility(R.id.widget_codes, View.GONE)
            Size.MEDIUM -> {
                rv.setViewVisibility(R.id.widget_codes, View.GONE)
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
            }
            Size.COMPACT -> {
                rv.setViewVisibility(R.id.widget_codes, View.GONE)
                rv.setViewVisibility(R.id.widget_cards, View.GONE)
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
                rv.setViewVisibility(R.id.widget_dates, View.GONE)
                rv.setViewVisibility(R.id.widget_remaining, View.GONE)
                rv.setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_SP, 23f)
                rv.setTextViewTextSize(R.id.widget_name, TypedValue.COMPLEX_UNIT_SP, 14f)
            }
        }

        rv.setOnClickPendingIntent(R.id.widget_root, openIntent(ctx))
        return rv
    }

    /** The bar under the countdown: the track, the fill up to now, and the dot that marks the end of
     *  it. The launcher refuses to inflate a SeekBar inside a widget and a ProgressBar cannot carry a
     *  marker that rides its fill, so the whole bar is drawn here and handed over as one image. It
     *  fills from the right, the way the card reads. */
    private fun barBitmap(ctx: Context, f: Frame): Bitmap {
        val dm = ctx.resources.displayMetrics
        val w = Math.max(2, ((300 - 54) * dm.density).toInt())
        val h = Math.max(2, (12 * dm.density).toInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val barH = 5f * dm.density
        val top = (h - barH) / 2f
        val radius = barH / 2f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.widget_track)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.widget_accent)
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.widget_marker_ring)
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.widget_marker)
        }
        canvas.drawRoundRect(0f, top, w.toFloat(), top + barH, radius, radius, track)
        val frac = if (f.span <= 0) 0f else (f.elapsed.toFloat() / f.span).coerceIn(0f, 1f)
        val dotR = 5f * dm.density
        val dotX = w - dotR - (w - 2 * dotR) * frac
        if (frac > 0f) {
            canvas.drawRoundRect(dotX, top, w.toFloat(), top + barH, radius, radius, fill)
        }
        canvas.drawCircle(dotX, h / 2f, dotR + 1.2f * dm.density, ring)
        canvas.drawCircle(dotX, h / 2f, dotR, dot)
        return bmp
    }

    /** The card as it should be drawn for one placed widget: how tall the launcher made it decides
     *  how much of the design it gets. */
    fun viewsFor(ctx: Context, widgetId: Int): RemoteViews {
        val opts = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
        val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val size = when {
            h <= 0 -> Size.FULL
            h >= 335 -> Size.XL
            h >= 285 -> Size.FULL
            h >= 225 -> Size.MEDIUM
            else -> Size.COMPACT
        }
        return views(ctx, size)
    }

    /** Redraws every copy of the widget on the home screen, re-arms the minute tick, and sets the
     *  one exact alarm that starts the countdown over on the next prayer. */
    fun refresh(ctx: Context) {
        updateAll(ctx)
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
        val pi = tickIntent(ctx)
        am.cancel(pi)
        // Inexact on purpose: the system is free to batch this with other work, and the minute is
        // all the bar, the percentage and the words need. No wakelock, no wake-up broadcast.
        am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + TICK_MS, TICK_MS, pi)
    }

    /** One alarm at the next prayer's own minute, so the countdown lands on the next prayer instead
     *  of running past zero until the next minute tick. It is RTC, not RTC_WAKEUP: a sleeping phone
     *  redraws the card when he unlocks it, which is the moment he would look at it anyway. */
    private fun scheduleFlip(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = flipIntent(ctx)
        am.cancel(pi)
        val at = System.currentTimeMillis() + frame(ctx).leftMs + 1_000L
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExact(AlarmManager.RTC, at, pi)
            } else {
                am.set(AlarmManager.RTC, at, pi)
            }
        } catch (e: SecurityException) {
            am.set(AlarmManager.RTC, at, pi)
        }
    }

    fun stop(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(tickIntent(ctx))
        am.cancel(flipIntent(ctx))
    }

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
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_PRESENT -> PrayerWidget.refresh(ctx)
            else -> super.onReceive(ctx, intent)
        }
    }
}
