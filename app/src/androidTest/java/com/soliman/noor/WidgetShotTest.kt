package com.soliman.noor

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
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

    private data class Shot(val tag: String, val w: Int, val h: Int, val size: PrayerWidget.Size)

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
        size: PrayerWidget.Size,
        night: Boolean,
        now: Calendar
    ): View {
        val t = themed(night)
        val parent = FrameLayout(t)
        val view = PrayerWidget.views(ctx, size, now).apply(t, parent)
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

    @Test
    fun drawWidget() {
        // One prayer logged, so a ticked card, the lit segment and the footer total are all visible.
        Tracker.log(ctx, Tracker.dayKey(Calendar.getInstance()), "dhuhr", 2)
        val now = at(15, 5)
        val shots = listOf(
            Shot("", 320, 340, PrayerWidget.Size.XL),
            Shot("_4x4", 320, 300, PrayerWidget.Size.FULL),
            Shot("_medium", 320, 245, PrayerWidget.Size.MEDIUM),
            Shot("_compact", 320, 180, PrayerWidget.Size.COMPACT)
        )
        for (shot in shots) {
            for (night in listOf(false, true)) {
                draw(
                    "widget" + shot.tag + if (night) "_night" else "_day",
                    shot.w, shot.h, shot.size, night, now
                )
            }
        }
        // The same card twenty minutes after dhuhr and five minutes before asr: the bar, the
        // percentage and the words must all have moved on.
        draw("widget_early_day", 320, 300, PrayerWidget.Size.FULL, false, at(12, 20))
        draw("widget_late_day", 320, 300, PrayerWidget.Size.FULL, false, at(15, 20))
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

        // 2. What the applied card actually came out as: font per text, ticks, footer.
        val t = themed(false)
        val view = PrayerWidget.views(t, PrayerWidget.Size.FULL, at(15, 5)).apply(t, FrameLayout(t))
        for (id in listOf(
            R.id.widget_day, R.id.widget_dates, R.id.widget_next_label, R.id.widget_name,
            R.id.widget_time, R.id.widget_countdown, R.id.widget_remaining, R.id.widget_cta
        )) {
            val tv = view.findViewById<TextView>(id)
            val name = ctx.resources.getResourceEntryName(id)
            val text = tv.text?.toString().orEmpty()
            val own = tv.paint.measureText(text)
            val plain = Paint(tv.paint).apply { typeface = Typeface.DEFAULT }
            val plainWidth = plain.measureText(text)
            log.append("font ").append(name)
                .append(" typeface=").append(if (tv.typeface == null) "null" else "set")
                .append(" width=").append(own.toInt())
                .append(" widthInDefault=").append(plainWidth.toInt())
                .append(" differsFromDefault=").append(own != plainWidth)
                .append(" text=").append(text)
                .append('\n')
        }
        val f = PrayerWidget.frame(ctx, at(15, 5))
        for (card in f.cards) {
            log.append("card ").append(card.label)
                .append(" state=").append(card.state)
                .append(" marked=").append(card.marked)
                .append(" next=").append(card.isNext)
                .append('\n')
        }
        // How tall the card wants to be with nothing constraining it, in dp: the number that says
        // whether a 4x4 cell holds the whole thing.
        run {
            val dm = t.resources.displayMetrics
            val probe = PrayerWidget.views(t, PrayerWidget.Size.FULL, at(15, 5)).apply(t, FrameLayout(t))
            probe.measure(
                View.MeasureSpec.makeMeasureSpec((300 * dm.density).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            log.append("naturalHeightDp=").append((probe.measuredHeight / dm.density).toInt()).append('\n')
        }
        log.append("footer=").append(view.findViewById<TextView>(R.id.widget_footer_text).text).append('\n')
        log.append("cta=").append(view.findViewById<TextView>(R.id.widget_cta).text).append('\n')

        // 3. The countdown ticks by itself: put the card in a real window and read the Chronometer
        //    twice, three seconds apart, without touching it in between.
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val holder = arrayOfNulls<Chronometer>(1)
                scenario.onActivity { act ->
                    val parent = FrameLayout(act)
                    val applied = PrayerWidget.views(act, PrayerWidget.Size.FULL).apply(act, parent)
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
                log.append("chronometer t0=").append(first)
                    .append(" t+3.2s=").append(second)
                    .append(" seconds=").append(seconds(first)).append("->").append(seconds(second))
                    .append('\n')
            }
        } catch (e: Throwable) {
            log.append("chronometer check failed: ").append(e.toString()).append('\n')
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
