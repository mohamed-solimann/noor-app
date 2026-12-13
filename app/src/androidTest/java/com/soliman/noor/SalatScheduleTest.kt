package com.soliman.noor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Calendar

/**
 * The «صلِّ على محمد» reminder's arithmetic, checked without waiting for a clock: which minute it
 * fires next from any given minute, that it never fires outside the window he set, that a phone
 * that was off for hours comes back to one reminder rather than a pile, and that a window which
 * runs past midnight is read as running past midnight.
 */
@RunWith(AndroidJUnit4::class)
class SalatScheduleTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.filesDir, "salat").apply { mkdirs() }

    private var wasOn = false
    private var wasStep = 30
    private var wasStart = 600
    private var wasEnd = 1320

    @Before
    fun remember() {
        wasOn = SalatReminder.enabled(ctx)
        wasStep = SalatReminder.interval(ctx)
        wasStart = SalatReminder.startMinute(ctx)
        wasEnd = SalatReminder.endMinute(ctx)
    }

    @After
    fun restore() {
        SalatReminder.setWindow(ctx, wasStart, wasEnd)
        SalatReminder.setInterval(ctx, wasStep)
        SalatReminder.setEnabled(ctx, wasOn)
    }

    private fun at(hour: Int, minute: Int, plusDays: Int = 0): Calendar = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, plusDays)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun hm(c: Calendar) = String.format("%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    private fun day(c: Calendar) = c.get(Calendar.DAY_OF_MONTH)

    @Test
    fun nextFire() {
        val log = StringBuilder()
        SalatReminder.setEnabled(ctx, false)
        SalatReminder.setWindow(ctx, 10 * 60, 22 * 60)

        fun expect(step: Int, from: Calendar, want: String, wantDay: Int = from.get(Calendar.DAY_OF_MONTH), note: String = "") {
            SalatReminder.setInterval(ctx, step)
            val got = SalatReminder.nextAt(ctx, from)
            log.append("step=$step from=").append(hm(from)).append(' ').append(note)
                .append(" -> ").append(hm(got)).append(" (want ").append(want).append(")\n")
            assertEquals("from " + hm(from) + " every " + step + " min: " + note, want, hm(got))
            assertEquals("day from " + hm(from) + " every " + step + " min: " + note, wantDay, day(got))
        }

        // Ten in the morning to ten at night, every half hour: the first is when the window opens.
        expect(30, at(9, 0), "10:00", note = "before the window opens")
        expect(30, at(10, 0), "10:30", note = "the minute it opens")
        expect(30, at(10, 29), "10:30")
        expect(30, at(12, 7), "12:30", note = "on the half hour, not seven minutes later")
        expect(30, at(21, 30), "10:00", at(21, 30, 1).get(Calendar.DAY_OF_MONTH), "the last one is 21:30, then tomorrow")
        expect(30, at(23, 0), "10:00", at(23, 0, 1).get(Calendar.DAY_OF_MONTH), "after the window shut")

        // Hourly, from the same window.
        expect(60, at(10, 10), "11:00", note = "hourly anchors on the hour it opened")
        expect(60, at(21, 5), "10:00", at(21, 5, 1).get(Calendar.DAY_OF_MONTH))

        // A window that runs past midnight is read as running past midnight.
        SalatReminder.setWindow(ctx, 22 * 60, 2 * 60)
        expect(30, at(23, 10), "23:30", note = "overnight window")
        // 01:40 is inside the window that opened at 22:00, but its closing minute (02:00) is not a
        // slot, so the next reminder is tonight at 22:00 rather than one at the shut of the window.
        expect(30, at(1, 40), "22:00", note = "inside the overnight window, last slot passed")
        expect(30, at(12, 0), "22:00", note = "the afternoon is outside it")

        // Back to the usual window for the rest of the checks.
        SalatReminder.setWindow(ctx, 10 * 60, 22 * 60)

        // Whatever minute of the day it is asked about, the answer is inside the window and after
        // now: a phone that was off for a day gets one reminder, not the day it missed.
        var minute = 0
        while (minute < 24 * 60) {
            val now = at(minute / 60, minute % 60)
            val next = SalatReminder.nextAt(ctx, now)
            assertTrue("next is after now at $minute", next.timeInMillis > now.timeInMillis)
            assertTrue("next is inside the window at $minute", SalatReminder.insideWindow(ctx, next))
            assertTrue("next is within a day at $minute", next.timeInMillis - now.timeInMillis <= 24 * 60 * 60 * 1000L)
            minute += 7
        }

        // And the window itself: open at ten, shut at ten.
        assertTrue(SalatReminder.insideWindow(ctx, at(10, 0)))
        assertTrue(SalatReminder.insideWindow(ctx, at(21, 59)))
        assertFalse(SalatReminder.insideWindow(ctx, at(22, 0)))
        assertFalse(SalatReminder.insideWindow(ctx, at(9, 59)))

        // The words and the time read the way the rest of the app reads.
        assertEquals("١٠:٣٠ ص", SalatReminder.clockText(10 * 60 + 30))
        assertEquals("١٢:٠٠ ص", SalatReminder.clockText(0))
        assertEquals("١:٠٠ م", SalatReminder.clockText(13 * 60))
        assertEquals("١٢:٠٠ م", SalatReminder.clockText(12 * 60))

        File(out, "check.txt").writeText(log.toString())
    }
}
