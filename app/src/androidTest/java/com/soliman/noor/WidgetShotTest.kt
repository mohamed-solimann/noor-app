package com.soliman.noor

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/**
 * Draws the home-screen widget layout to PNGs, in the day and the night palette and at the three
 * sizes it is offered at, plus the same card at two different minutes so the bar and the percentage
 * can be seen to move, and writes down what the applied card actually did: the font each text came
 * out in, the tick boxes against the logged state, and whether the countdown ticks by itself.
 * Test source set only: it ships in nothing.
 */
@RunWith(AndroidJUnit4::class)
class WidgetShotTest {

    private data class Shot(val tag: String, val w: Int, val h: Int)

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.filesDir, "widget").apply { mkdirs() }

    private fun at(hour: Int, minute: Int): Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun themed(night: Boolean) = run {
        val cfg = Configuration(ctx.resources.configuration)
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        ctx.createConfigurationContext(cfg)
    }

    private fun draw(
        name: String,
        w: Int,
        h: Int,
        night: Boolean,
        now: Calendar
    ): View {
        val t = themed(night)
        val parent = FrameLayout(t)
        val view = PrayerWidget.views(t, w, h, now).apply(t, parent)
        val dm = t.resources.displayMetrics
        val pw = (w * dm.density).toInt()
        val ph = (h * dm.density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, pw, ph)
        val bitmap = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        FileOutputStream(File(out, name + ".png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return view
    }

    private fun drawNext(name: String, w: Int, h: Int, night: Boolean, now: Calendar) {
        val t = themed(night)
        val parent = FrameLayout(t)
        val view = NextPrayerWidget.views(t, w, h, now).apply(t, parent)
        val dm = t.resources.displayMetrics
        val pw = (w * dm.density).toInt()
        val ph = (h * dm.density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, pw, ph)
        val bitmap = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        FileOutputStream(File(out, name + ".png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun drawWidget() {
        // One prayer logged, so a ticked card, the lit segment and the footer total are all visible.
        Tracker.log(ctx, Tracker.dayKey(Calendar.getInstance()), "dhuhr", 2)
        val now = at(15, 5)
        val shots = listOf(
            Shot("", 350, 355),
            Shot("_4x4", 350, 265),
            Shot("_medium", 310, 215),
            Shot("_compact", 300, 152)
        )
        for (shot in shots) {
            for (night in listOf(false, true)) {
                draw(
                    "widget" + shot.tag + if (night) "_night" else "_day",
                    shot.w, shot.h, night, now
                )
            }
        }
        // The same card twenty minutes after dhuhr and five minutes before asr: the bar, the
        // percentage and the words must all have moved on.
        draw("widget_early_day", 320, 300, false, at(12, 20))
        draw("widget_late_day", 320, 300, false, at(15, 20))
        // The new small card: the prayer coming up and how long is left, at two sizes.
        for (night in listOf(false, true)) {
            drawNext("widget_next" + if (night) "_night" else "_day", 160, 160, night, now)
        }
        drawNext("widget_next_wide", 220, 140, false, now)
        // The strip he asked for: two cells by one, then the same card wide and a little taller.
        drawNext("widget_next_strip", 110, 40, false, now)
        drawNext("widget_next_strip_night", 110, 40, true, now)
        drawNext("widget_next_strip_mid", 160, 56, false, now)
        drawNext("widget_next_strip_wide", 250, 40, false, now)
        // What the widget picker shows: the same card with sample values instead of a live frame.
        val t = themed(false)
        val preview = android.view.LayoutInflater.from(t)
            .inflate(R.layout.widget_next_preview, FrameLayout(t), false)
        val dm = t.resources.displayMetrics
        preview.measure(
            View.MeasureSpec.makeMeasureSpec((220 * dm.density).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((44 * dm.density).toInt(), View.MeasureSpec.EXACTLY)
        )
        preview.layout(0, 0, preview.measuredWidth, preview.measuredHeight)
        val previewBitmap = Bitmap.createBitmap(
            preview.measuredWidth, preview.measuredHeight, Bitmap.Config.ARGB_8888
        )
        preview.draw(Canvas(previewBitmap))
        FileOutputStream(File(out, "widget_next_preview.png")).use {
            previewBitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        // The big card's picker preview too: it had the same empty placeholder.
        val bigPreview = android.view.LayoutInflater.from(t)
            .inflate(R.layout.widget_prayer_preview, FrameLayout(t), false)
        bigPreview.measure(
            View.MeasureSpec.makeMeasureSpec((250 * dm.density).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((250 * dm.density).toInt(), View.MeasureSpec.EXACTLY)
        )
        bigPreview.layout(0, 0, bigPreview.measuredWidth, bigPreview.measuredHeight)
        val bigBitmap = Bitmap.createBitmap(
            bigPreview.measuredWidth, bigPreview.measuredHeight, Bitmap.Config.ARGB_8888
        )
        bigPreview.draw(Canvas(bigBitmap))
        FileOutputStream(File(out, "widget_prayer_preview.png")).use {
            bigBitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun checks() {
        val log = StringBuilder()
        val day = Tracker.dayKey(Calendar.getInstance())
        Tracker.log(ctx, day, "dhuhr", 2)

        // 1. The bar and the percentage are the same numbers the card is drawn from.
        for (hm in listOf(at(12, 20), at(15, 20))) {
            val f = PrayerWidget.frame(ctx, hm)
            log.append("minute " + hm.get(Calendar.HOUR_OF_DAY) + ":" + hm.get(Calendar.MINUTE))
                .append(" next=").append(f.nextName)
                .append(" leftMinutes=").append(f.leftMs / 60000)
                .append(" bar=").append(f.elapsed).append("/").append(f.span)
                .append(" percent=").append(f.percent)
                .append(" words=").append(f.remaining)
                .append('\n')
        }

        // 2. The card is always the day it was drawn for, including the minute after midnight.
        //    Yesterday at 23:55, just after midnight, and the afternoon: the date printed on the
        //    card must be that same day every time, and just after midnight the next prayer is
        //    that day's fajr rather than anything left over from last night.
        val yesterday = (Calendar.getInstance() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
        val cases = listOf(
            "yesterday 23:55" to (yesterday.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 55) },
            "today 00:05" to at(0, 5),
            "today 15:05" to at(15, 5)
        )
        for ((name, cal) in cases) {
            val fr = PrayerWidget.frame(ctx, cal)
            val expected = HijriCal.gregorianShort(HijriCal.epochOf(cal))
            org.junit.Assert.assertTrue(
                "card date must be the day it is drawn for: $name showed " + fr.dates,
                fr.dates.startsWith(expected)
            )
            log.append("rollover ").append(name)
                .append(" dates=").append(fr.dates)
                .append(" next=").append(fr.nextName).append(" ").append(fr.nextTime)
                .append(" cards=").append(fr.cards.joinToString("/") { it.time })
                .append('\n')
        }
        val justAfterMidnight = PrayerWidget.frame(ctx, at(0, 5))
        org.junit.Assert.assertEquals("just after midnight the next prayer is fajr", "الفجر", justAfterMidnight.nextName)

        // Compare actual shaped image pixels, not typeface attributes or glyph widths from a TextView.
        val f = PrayerWidget.frame(ctx, at(15, 5))
        val cairo = PrayerWidgetArt.draw(ctx, f, 350, 355, false).bitmap
        val fallback = PrayerWidgetArt.draw(ctx, f, 350, 355, false, cairo = false).bitmap
        val a = IntArray(cairo.width * cairo.height)
        val b = IntArray(fallback.width * fallback.height)
        cairo.getPixels(a, 0, cairo.width, 0, 0, cairo.width, cairo.height)
        fallback.getPixels(b, 0, fallback.width, 0, 0, fallback.width, fallback.height)
        val different = a.indices.count { a[it] != b[it] }
        org.junit.Assert.assertTrue("Expected visibly different Cairo pixels", different > 500)
        log.append("Rendered Cairo differs from system fallback at $different pixels\n")
        FileOutputStream(File(out, "widget-system-font.png")).use { fallback.compress(Bitmap.CompressFormat.PNG, 100, it) }

        // 3. The countdown ticks by itself: put the card in a real window and read the Chronometer
        //    twice, three seconds apart, without touching it in between.
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val holder = arrayOfNulls<Chronometer>(1)
                scenario.onActivity { act ->
                    val parent = FrameLayout(act)
                    val applied = PrayerWidget.views(act).apply(act, parent)
                    act.addContentView(
                        applied,
                        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1500)
                    )
                    holder[0] = applied.findViewById(R.id.widget_countdown)
                }
                Thread.sleep(1500)
                var first = ""
                scenario.onActivity { first = holder[0]?.text?.toString().orEmpty() }
                Thread.sleep(3200)
                var second = ""
                scenario.onActivity { second = holder[0]?.text?.toString().orEmpty() }
                org.junit.Assert.assertTrue(seconds(first) - seconds(second) in 2..5)
                log.append("chronometer t0=").append(first)
                    .append(" t+3.2s=").append(second)
                    .append(" seconds=").append(seconds(first)).append("->").append(seconds(second))
                    .append('\n')
            }
        } catch (e: Throwable) {
            throw AssertionError("chronometer check failed", e)
        }

        // 4. The picker's own copy of the card: the provider declares a two-by-one strip and a
        //    real preview layout, so the picker draws the card instead of its empty placeholder.
        val ns = "http://schemas.android.com/apk/res/android"
        val xp = ctx.resources.getXml(R.xml.widget_next_info)
        var cellW = -1
        var cellH = -1
        var previewId = 0
        var initialId = 0
        var minH = -1
        var ev = xp.next()
        while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (ev == org.xmlpull.v1.XmlPullParser.START_TAG && xp.name == "appwidget-provider") {
                cellW = xp.getAttributeIntValue(ns, "targetCellWidth", -1)
                cellH = xp.getAttributeIntValue(ns, "targetCellHeight", -1)
                previewId = xp.getAttributeResourceValue(ns, "previewLayout", 0)
                initialId = xp.getAttributeResourceValue(ns, "initialLayout", 0)
                minH = xp.getAttributeIntValue(ns, "minHeight", -1)
            }
            ev = xp.next()
        }
        log.append("provider cells=").append(cellW).append("x").append(cellH)
            .append(" minHeight=").append(minH)
            .append(" preview=").append(if (previewId == 0) "none" else "set")
            .append('\n')
        org.junit.Assert.assertEquals("the small card is offered two cells wide", 2, cellW)
        org.junit.Assert.assertEquals("the small card is offered one cell tall", 1, cellH)
        org.junit.Assert.assertTrue(
            "the picker must be given a preview layout of its own, not the live card",
            previewId != 0 && previewId != initialId
        )

        // The preview really carries the card: sample prayer, sample time, no placeholder clock.
        val tp = themed(false)
        val pv = android.view.LayoutInflater.from(tp)
            .inflate(previewId, FrameLayout(tp), false)
        val seen = StringBuilder()
        fun walk(v: View) {
            if (v is TextView) seen.append(v.text).append('|')
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(pv)
        log.append("preview text=").append(seen).append('\n')
        org.junit.Assert.assertTrue("the preview must name a prayer", seen.contains("العشاء"))
        org.junit.Assert.assertTrue("the preview must show a countdown", seen.contains(":"))
        org.junit.Assert.assertFalse("the preview must not show the launcher's placeholder clock",
            seen.contains("00:00"))

        // 5. The strip's remaining time is the launcher's own Chronometer: put the card in a real
        //    window and read it twice, three seconds apart, without touching it in between.
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val strip = arrayOfNulls<Chronometer>(1)
                val stackedClock = arrayOfNulls<Chronometer>(1)
                scenario.onActivity { act ->
                    val parent = FrameLayout(act)
                    val applied = NextPrayerWidget.views(act, 220, 44).apply(act, parent)
                    act.addContentView(
                        applied,
                        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 260)
                    )
                    strip[0] = applied.findViewById(R.id.widget_next_countdown)
                    val squarer = NextPrayerWidget.views(act, 160, 160).apply(act, FrameLayout(act))
                    stackedClock[0] = squarer.findViewById(R.id.widget_next_countdown)
                }
                Thread.sleep(1500)
                var first = ""
                scenario.onActivity { first = strip[0]?.text?.toString().orEmpty() }
                Thread.sleep(3200)
                var second = ""
                scenario.onActivity { second = strip[0]?.text?.toString().orEmpty() }
                var stackedVisibility = -1
                scenario.onActivity { stackedVisibility = stackedClock[0]?.visibility ?: -1 }
                org.junit.Assert.assertTrue(
                    "the strip's countdown must tick by itself: $first then $second",
                    seconds(first) - seconds(second) in 2..5
                )
                org.junit.Assert.assertEquals(
                    "the stacked card draws its own words, so its Chronometer stays hidden",
                    View.GONE, stackedVisibility
                )
                log.append("strip chronometer t0=").append(first)
                    .append(" t+3.2s=").append(second)
                    .append(" seconds=").append(seconds(first)).append("->").append(seconds(second))
                    .append('\n')
            }
        } catch (e: Throwable) {
            throw AssertionError("strip countdown check failed", e)
        }

        File(out, "check.txt").writeText(log.toString())
    }

    /** "01:18:42" or "18:42" as a number of seconds, so the two reads can be compared. */
    private fun seconds(text: String): Long {
        val parts = text.trim().split(":")
        var total = 0L
        for (p in parts) total = total * 60 + (p.filter { it.isDigit() }.toLongOrNull() ?: 0L)
        return total
    }
}
