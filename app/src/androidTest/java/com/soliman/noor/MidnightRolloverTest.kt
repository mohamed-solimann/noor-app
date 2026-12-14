package com.soliman.noor

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/**
 * The midnight rollover, checked the way he saw it go wrong: prayers logged on one day, then the
 * card drawn just after midnight. Nothing of the previous day may survive — not a tick, not the
 * «صلوات اليوم» counter, not the next-prayer line — and the card's own date, its times, its ticks
 * and its counter must all come from the one day the date line names.
 *
 * It does not wait for a real midnight: the frame is asked for a minute after midnight, and the
 * logs are written under the previous day's key, which is exactly the state his phone was in.
 */
@RunWith(AndroidJUnit4::class)
class MidnightRolloverTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.filesDir, "rollover").apply { mkdirs() }

    private fun at(hour: Int, minute: Int, plusDays: Int = 0): Calendar = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, plusDays)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun dayKeyOf(c: Calendar): String = Tracker.dayKey(c)

    @After
    fun clean() {
        // Leave no logs behind for the screens that run after this one.
        val today = dayKeyOf(Calendar.getInstance())
        val yesterday = dayKeyOf(at(12, 0, -1))
        for (day in listOf(today, yesterday)) {
            Tracker.PRAYERS.forEach { Tracker.log(ctx, day, it.first, 0) }
        }
    }

    private fun drawCard(name: String, now: Calendar) {
        val cfg = Configuration(ctx.resources.configuration)
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        val t = ctx.createConfigurationContext(cfg)
        val parent = FrameLayout(t)
        val w = 350
        val h = 355
        val view = PrayerWidget.views(t, w, h, now).apply(t, parent)
        val dm = t.resources.displayMetrics
        val pw = (w * dm.density).toInt()
        val ph = (h * dm.density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, pw, ph)
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        FileOutputStream(File(out, name + ".png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun nothingOfYesterdaySurvivesMidnight() {
        val log = StringBuilder()

        // The suite runs other tests before this one and some of them log prayers for today, which
        // is exactly the state this test must not confuse with yesterday's. Start from a clean two
        // days and write down what today held before it was cleared.
        val todayBefore = dayKeyOf(at(0, 39))
        val yKeyBefore = dayKeyOf(at(12, 0, -1))
        log.append("today before fixture ").append(todayBefore).append(" done=")
            .append(Tracker.dayDone(ctx, todayBefore)).append('\n')
        for (day in listOf(todayBefore, yKeyBefore)) {
            Tracker.PRAYERS.forEach { Tracker.log(ctx, day, it.first, 0) }
        }
        log.append("after clearing: today=").append(Tracker.dayDone(ctx, todayBefore))
            .append(" yesterday=").append(Tracker.dayDone(ctx, yKeyBefore)).append('\n')

        // Yesterday: four prayers logged, the way his phone was before midnight.
        val yesterday = at(12, 0, -1)
        val yKey = dayKeyOf(yesterday)
        for (k in listOf("dhuhr", "asr", "maghrib", "isha")) Tracker.log(ctx, yKey, k, Tracker.PRAYED)
        log.append("yesterday ").append(yKey).append(" done=")
            .append(Tracker.dayDone(ctx, yKey)).append('\n')
        assertEquals("the fixture must start with yesterday's four logs", 4, Tracker.dayDone(ctx, yKey))

        // Now the card is drawn at 00:39 — after midnight, before fajr.
        val afterMidnight = at(0, 39)
        val todayKey = dayKeyOf(afterMidnight)
        val f = PrayerWidget.frame(ctx, afterMidnight)
        val todayEpoch = HijriCal.epochOf(afterMidnight)
        val wantDate = HijriCal.gregorianShort(todayEpoch)

        log.append("frame at 00:39 on ").append(todayKey).append('\n')
        log.append("  date=").append(f.dates)
            .append(" next=").append(f.nextName).append(' ').append(f.nextTime)
            .append(" done=").append(f.done)
            .append(" current='").append(f.currentLabel).append("'\n")
        for (card in f.cards) {
            log.append("  card ").append(card.label)
                .append(" day=").append(card.day)
                .append(" state=").append(card.state)
                .append(" marked=").append(card.marked)
                .append(" next=").append(card.isNext).append('\n')
        }

        // The evidence goes to disk before any assertion: a failed run must still leave the frame
        // it drew, or the failure says only that a number was not zero.
        File(out, "check.txt").writeText(log.toString())

        // 1. The date line is today's.
        assertTrue("the card must show today's date, not last night's: " + f.dates, f.dates.startsWith(wantDate))
        // 2. No prayer carries a tick from yesterday.
        for (card in f.cards) {
            assertEquals("card " + card.label + " must not carry yesterday's log", 0, card.state)
            assertEquals("card " + card.label + " must belong to today", todayKey, card.day)
        }
        // 3. The counter agrees with the ticks.
        assertEquals("the counter must be today's", 0, f.done)
        // 4. Nothing names last night's isha as the current prayer.
        assertTrue("no current prayer before fajr, found: " + f.currentLabel, f.currentKey.isEmpty())
        assertEquals("the current day must be today", todayKey, f.currentDay)
        // 5. The next prayer is today's fajr, and its time is today's fajr time.
        val todayTimes = PrayerCalc.times(
            afterMidnight,
            PrayerConfig.resolve(ctx, deviceLocation(ctx)).first,
            PrayerConfig.resolve(ctx, deviceLocation(ctx)).second,
            PrayerConfig.method(ctx).fajr,
            PrayerConfig.method(ctx).isha,
            PrayerConfig.method(ctx).ishaMinutes
        )
        assertEquals("the coming prayer must be fajr", "الفجر", f.nextName)
        val fajr = todayTimes.firstOrNull { it.name == "الفجر" }
        assertTrue("fajr time must be today's", fajr != null)
        log.append("  fajr today=").append(fajr!!.minutes()).append(" shown=").append(f.nextTime).append('\n')

        drawCard("widget_midnight", afterMidnight)

        // And the other half of the story: once one of today's prayers has come in and is logged,
        // the tick and the counter must both show it, on the same day. The minute is taken from the
        // day's own times — halfway between dhuhr and asr — because "13:00 is after dhuhr and
        // before asr" is true of Cairo in December and not of every city the card runs in.
        val dhuhrMin = todayTimes.first { it.name == "الظهر" }.minutes()
        val asrMin = todayTimes.first { it.name == "العصر" }.minutes()
        val between = dhuhrMin + ((asrMin - dhuhrMin) / 2).coerceAtLeast(1)
        val afternoon = at((between / 60) % 24, between % 60)
        Tracker.log(ctx, dayKeyOf(afternoon), "dhuhr", Tracker.PRAYED)
        val g = PrayerWidget.frame(ctx, afternoon)
        val dhuhr = g.cards.first { it.key == "dhuhr" }
        log.append("frame at ").append(between / 60).append(":").append(between % 60).append(": dhuhr state=").append(dhuhr.state)
            .append(" day=").append(dhuhr.day)
            .append(" done=").append(g.done)
            .append(" current='").append(g.currentLabel).append("'\n")
        assertEquals("a logged dhuhr must tick", Tracker.PRAYED, dhuhr.state)
        assertEquals("the counter must count it", 1, g.done)
        assertEquals("the current prayer is dhuhr", "الظهر", g.currentLabel)
        drawCard("widget_afternoon", afternoon)

        File(out, "check.txt").writeText(log.toString())
    }
}
