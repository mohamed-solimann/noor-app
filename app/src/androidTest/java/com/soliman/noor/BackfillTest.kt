package com.soliman.noor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** A day he opens from the strip keeps its own log: it is that day, not today, that gets written. */
@RunWith(AndroidJUnit4::class)
class BackfillTest {
    @Test fun loggingAPastDayLeavesTodayAlone() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val today = Tracker.dayKey(Calendar.getInstance())
        val past = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -3) }
        val pastKey = Tracker.dayKey(past)

        val todayBefore = Tracker.get(ctx, today, "fajr")
        val pastBefore = Tracker.PRAYERS.associate { it.first to Tracker.get(ctx, pastKey, it.first) }
        val pastDoneBefore = Tracker.dayDone(ctx, pastKey)
        try {
            Tracker.log(ctx, pastKey, "fajr", Tracker.PRAYED)

            assertEquals("the past day took the log", Tracker.PRAYED, Tracker.get(ctx, pastKey, "fajr"))
            assertEquals("today is untouched by a past day's log", todayBefore, Tracker.get(ctx, today, "fajr"))
            if (pastBefore["fajr"] == 0) {
                assertEquals("the past day counts one more prayer", pastDoneBefore + 1, Tracker.dayDone(ctx, pastKey))
            }
        } finally {
            for ((prayer, state) in pastBefore) Tracker.log(ctx, pastKey, prayer, state)
        }
    }
}
