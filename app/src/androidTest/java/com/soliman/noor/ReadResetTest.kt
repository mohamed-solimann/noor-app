package com.soliman.noor

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadResetTest {
    @Test fun resetScopesPreserveReadingPositionAndSettings() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = ctx.getSharedPreferences("noor_progress", Context.MODE_PRIVATE)
        val yesterday = "wird_2020-01-01"
        prefs.edit().clear().putStringSet(yesterday, setOf("1", "2")).commit()
        try {
            Progress.migrateReadPages(ctx)
            Progress.migrateWird(ctx)
            Progress.savePage(ctx, 25)
            Progress.addPageRead(ctx, 25)
            Progress.confirmWird(ctx)
            assertEquals(3, Progress.pagesRead(ctx))
            assertEquals(1, Progress.todayPages(ctx))
            val target = Prefs.wirdTarget(ctx)
            val bookmarks = Bookmarks.all(ctx)
            Progress.resetReadCounts(ctx, mushaf = true, today = false)
            assertEquals(0, Progress.pagesRead(ctx))
            assertEquals(1, Progress.todayPages(ctx))
            assertTrue(Progress.wirdConfirmed(ctx))
            Progress.migrateReadPages(ctx)
            assertEquals(0, Progress.pagesRead(ctx))
            Progress.addPageRead(ctx, 26)
            Progress.resetReadCounts(ctx, mushaf = false, today = true)
            assertEquals(1, Progress.pagesRead(ctx))
            assertEquals(0, Progress.todayPages(ctx))
            assertFalse(Progress.wirdConfirmed(ctx))
            assertFalse(Progress.wirdAsked(ctx))
            Progress.addPageRead(ctx, 27)
            Progress.resetReadCounts(ctx, mushaf = true, today = true)
            assertEquals(0, Progress.pagesRead(ctx))
            assertEquals(0, Progress.todayPages(ctx))
            assertEquals(25, Progress.lastPage(ctx))
            assertEquals(setOf("1", "2"), prefs.getStringSet(yesterday, emptySet()))
            assertEquals(target, Prefs.wirdTarget(ctx))
            assertEquals(bookmarks, Bookmarks.all(ctx))
        } finally { prefs.edit().clear().commit() }
    }
}
