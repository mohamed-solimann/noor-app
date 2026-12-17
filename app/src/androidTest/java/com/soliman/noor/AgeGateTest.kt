package com.soliman.noor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The age answer opens the online path for 13 and over, and for nothing else. */
@RunWith(AndroidJUnit4::class)
class AgeGateTest {
    @Test fun onlyThirteenOrOverOpensTheOnlinePath() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val band = Prefs.ageBand(ctx)
        val asked = Prefs.ageAsked(ctx)
        try {
            Prefs.setAgeBand(ctx, Age.U13)
            assertFalse("under 13 must not open the online path", Age.allowsOnline(ctx))
            assertEquals("أقل من ١٣ سنة", Age.label(ctx))

            Prefs.setAgeBand(ctx, Age.TEEN)
            assertTrue("13 and over keeps the online path", Age.allowsOnline(ctx))
            assertEquals("١٣ سنة أو أكثر", Age.label(ctx))

            // An unanswered question opens nothing: the safe side of not knowing.
            Prefs.setAgeBand(ctx, "")
            assertFalse("no answer must not open the online path", Age.allowsOnline(ctx))
            assertEquals("مش متحدد", Age.label(ctx))
        } finally {
            Prefs.setAgeBand(ctx, band)
            Prefs.setAgeAsked(ctx, asked)
        }
    }
}
