package com.soliman.noor

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * The home-screen widget: today with both its dates, the prayer coming up with the time left on it,
 * a bar that fills as that time comes, the six prayers of the day as cards he can tick off, and the
 * chips that record a prayer in its own code, all without opening the app.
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
    const val EXTRA_PRAYER = "prayer"

    private const val TICK_MS = 60_000L

    /** How much of the card a placed widget has room for. The launcher hands us the height, and a
     *  shorter copy drops rows instead of clipping them. */
    enum class Size { FULL, MEDIUM, COMPACT }

    /** One prayer of the day as the card row shows it. A sunrise card carries no key: it is a time,
     *  not a prayer, so it has nothing to tick off. */
    data class Card(
        val key: String,
        val label: String,
        val time: String,
        val state: Int,
        val day: String,
        val isNext: Boolean
    )

    /** Everything the widget draws. One frame per redraw, read from the same calculators and the
     *  same store the app reads, which is why the two can never drift apart. */
    data class Frame(
        val dayName: String,
        val dates: String,
        val city: String,
        val nextName: String,
        val nextTime: String,
        val countdown: String,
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

    /** The four codes, in the order the row lays them out. The first is the big button: the usual
     *  tap, and the only one that is filled. */
    private val CODES = listOf(
        R.id.widget_cta to Tracker.PRAYED,
        R.id.widget_chip_ontime to 1,
        R.id.widget_chip_jamaa to 2,
        R.id.widget_chip_mosque to 3
    )

    /** The six cards, in the order PrayerCalc returns the times. */
    private val CARD_IDS = listOf(
        intArrayOf(R.id.widget_card_fajr, R.id.widget_c_fajr_icon, R.id.widget_c_fajr_name, R.id.widget_c_fajr_time, R.id.widget_c_fajr_state),
        intArrayOf(R.id.widget_card_sunrise, R.id.widget_c_sunrise_icon, R.id.widget_c_sunrise_name, R.id.widget_c_sunrise_time, R.id.widget_c_sunrise_state),
        intArrayOf(R.id.widget_card_dhuhr, R.id.widget_c_dhuhr_icon, R.id.widget_c_dhuhr_name, R.id.widget_c_dhuhr_time, R.id.widget_c_dhuhr_state),
        intArrayOf(R.id.widget_card_asr, R.id.widget_c_asr_icon, R.id.widget_c_asr_name, R.id.widget_c_asr_time, R.id.widget_c_asr_state),
        intArrayOf(R.id.widget_card_maghrib, R.id.widget_c_maghrib_icon, R.id.widget_c_maghrib_name, R.id.widget_c_maghrib_time, R.id.widget_c_maghrib_state),
        intArrayOf(R.id.widget_card_isha, R.id.widget_c_isha_icon, R.id.widget_c_isha_name, R.id.widget_c_isha_time, R.id.widget_c_isha_state)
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

    fun frame(ctx: Context): Frame {
        val cal = Calendar.getInstance()
        val loc = PrayerConfig.resolve(ctx, deviceLocation(ctx))
        val method = PrayerConfig.method(ctx)
        val times = PrayerCalc.times(cal, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes)
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val (next, left) = PrayerCalc.next(times, nowMin)

        // The prayer he is praying right now is the latest one whose time has already come in.
        // Before fajr that is last night's isha, so a late isha lands on the day it belongs to.
        val started = Tracker.PRAYERS.mapNotNull { (k, l) ->
            times.firstOrNull { it.name == l }?.let { Triple(k, l, it.minutes()) }
        }.filter { it.third <= nowMin }

        val todayKey = Tracker.dayKey(cal)
        val yesterdayCal = Calendar.getInstance()
        yesterdayCal.add(Calendar.DAY_OF_MONTH, -1)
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
            countdown = countdown(left),
            remaining = remainingWords(left),
            percent = "${arabicNum(Math.round(elapsed * 100f / span))}٪",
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
        return "${arabicNum(h)}:${two(minutes % 60)} $suffix"
    }

    private fun two(n: Int): String = if (n < 10) "٠" + arabicNum(n) else arabicNum(n)

    private fun countdown(left: Int): String = "${arabicNum(left / 60)}:${two(left % 60)}"

    private fun hours(n: Int): String = when {
        n == 1 -> "ساعة"
        n == 2 -> "ساعتين"
        n in 3..10 -> "${arabicNum(n)} ساعات"
        else -> "${arabicNum(n)} ساعة"
    }

    private fun minutes(n: Int): String = when {
        n == 1 -> "دقيقة"
        n == 2 -> "دقيقتين"
        n in 3..10 -> "${arabicNum(n)} دقائق"
        else -> "${arabicNum(n)} دقيقة"
    }

    /** "باقي ساعة و١٨ دقيقة", said the way it is said, not "باقي 1 ساعة". */
    fun remainingWords(left: Int): String {
        val h = left / 60
        val m = left % 60
        return when {
            h == 0 && m == 0 -> "دلوقتي"
            h == 0 -> "باقي ${minutes(m)}"
            m == 0 -> "باقي ${hours(h)}"
            else -> "باقي ${hours(h)} و${minutes(m)}"
        }
    }

    fun views(ctx: Context): RemoteViews = views(ctx, Size.FULL)

    fun views(ctx: Context, size: Size): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_prayer)
        val f = frame(ctx)

        rv.setTextViewText(R.id.widget_day, f.dayName)
        rv.setTextViewText(R.id.widget_dates, f.dates)
        rv.setTextViewText(R.id.widget_city, f.city)

        rv.setTextViewText(R.id.widget_name, "صلاة ${f.nextName}")
        rv.setTextViewText(R.id.widget_time, f.nextTime)
        rv.setTextViewText(R.id.widget_countdown, f.countdown)
        rv.setTextViewText(R.id.widget_remaining, f.remaining)
        rv.setTextViewText(R.id.widget_percent, f.percent)
        rv.setInt(R.id.widget_bar, "setMax", f.span)
        rv.setInt(R.id.widget_bar, "setProgress", f.elapsed)

        // The chips all record the prayer he is inside of now, in whichever code he picks.
        val logged = Tracker.get(ctx, f.currentDay, f.currentKey)
        for ((id, state) in CODES) {
            val on = logged == state
            if (id == R.id.widget_cta) {
                rv.setTextViewText(
                    id,
                    if (on) "تم إتمام ${f.currentLabel} ✓" else "تم إتمام ${f.currentLabel}"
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
            val marked = card.state > 0
            rv.setInt(
                ids[0], "setBackgroundResource",
                if (marked || card.isNext) R.drawable.widget_card_hl else R.drawable.widget_card
            )
            rv.setImageViewResource(ids[1], if (marked || card.isNext) ICONS[i] else ICONS_DIM[i])
            rv.setTextViewText(ids[2], card.label)
            rv.setTextViewText(ids[3], card.time)
            rv.setTextViewText(
                ids[4],
                when {
                    marked -> "✓ تمت"
                    card.isNext -> "قادمة"
                    else -> ""
                }
            )
            if (card.key.isNotEmpty()) {
                rv.setOnClickPendingIntent(ids[0], logIntent(ctx, 200 + i, card.key, Tracker.PRAYED))
            }
        }

        rv.setTextViewText(R.id.widget_footer_text, "صلوات اليوم ${arabicNum(f.done)}/٥")
        f.cards.filter { it.key.isNotEmpty() }.forEachIndexed { i, card ->
            val seg = SEGMENTS.getOrNull(i) ?: return@forEachIndexed
            rv.setInt(
                seg, "setBackgroundResource",
                if (card.state > 0) R.drawable.widget_seg_on else R.drawable.widget_seg
            )
        }

        when (size) {
            Size.FULL -> {}
            Size.MEDIUM -> {
                rv.setViewVisibility(R.id.widget_cards, View.GONE)
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
            }
            Size.COMPACT -> {
                rv.setViewVisibility(R.id.widget_cards, View.GONE)
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
                rv.setViewVisibility(R.id.widget_dates, View.GONE)
                rv.setViewVisibility(R.id.widget_remaining, View.GONE)
                rv.setViewVisibility(R.id.widget_chip_ontime, View.GONE)
                rv.setViewVisibility(R.id.widget_chip_jamaa, View.GONE)
                rv.setViewVisibility(R.id.widget_chip_mosque, View.GONE)
                rv.setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_SP, 24f)
                rv.setTextViewTextSize(R.id.widget_name, TypedValue.COMPLEX_UNIT_SP, 13f)
            }
        }

        rv.setOnClickPendingIntent(R.id.widget_root, openIntent(ctx))
        return rv
    }

    /** The card as it should be drawn for one placed widget: how tall the launcher made it decides
     *  how much of the design it gets. */
    fun viewsFor(ctx: Context, widgetId: Int): RemoteViews {
        val opts = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
        val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val size = when {
            h <= 0 -> Size.FULL
            h >= 250 -> Size.FULL
            h >= 205 -> Size.MEDIUM
            else -> Size.COMPACT
        }
        return views(ctx, size)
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
        for (id in ids) mgr.updateAppWidget(id, viewsFor(ctx, id))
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
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_PRESENT -> PrayerWidget.refresh(ctx)
            else -> super.onReceive(ctx, intent)
        }
    }
}
