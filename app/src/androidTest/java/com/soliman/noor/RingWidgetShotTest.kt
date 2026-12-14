package com.soliman.noor

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/**
 * The 1x1 card at the sizes a launcher really gives it, so it is judged at its own size instead of
 * blown up. Three widths: the smallest the picker offers, the cell a five-column home screen hands
 * out, and one step larger for a roomier grid. The 2x1 picker image comes out of the same code the
 * small card draws with, so the picker and the card cannot show two different cards.
 */
@RunWith(AndroidJUnit4::class)
class RingWidgetShotTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.filesDir, "ring").apply { mkdirs() }

    private fun at(hour: Int, minute: Int): Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    @Test
    fun rendersAtOneCell() {
        val f = PrayerWidget.frame(ctx, at(14, 40))
        val dm = ctx.resources.displayMetrics
        val lines = StringBuilder()

        for ((name, dp) in listOf("ring_56" to 56, "ring_73" to 73, "ring_90" to 90)) {
            val bmp = PrayerWidgetArt.drawRing(ctx, f, dp, dp)
            FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            lines.append("$name ${bmp.width}x${bmp.height}px from ${dp}dp at density ${dm.density}\n")
        }
        // What the picker will show for the 1x1 card: the same drawing at a cell's size, from a
        // fixed clock so the thumbnail is the same card whatever time the build runs at.
        val sample = PrayerWidget.frame(ctx, at(11, 30))
        val ringPreview = PrayerWidgetArt.drawRing(ctx, sample, 73, 73)
        FileOutputStream(File(out, "preview_ring.png")).use { ringPreview.compress(Bitmap.CompressFormat.PNG, 100, it) }
        lines.append("preview_ring from 11:30 next=${sample.nextName} ${sample.nextTime} left=${sample.remaining}\n")

        val next = PrayerWidgetArt.drawNext(ctx, sample, 110, 40).bitmap
        FileOutputStream(File(out, "preview_next.png")).use { next.compress(Bitmap.CompressFormat.PNG, 100, it) }
        lines.append("preview_next ${next.width}x${next.height}px from 110x40dp\n")

        lines.append("next=${f.nextName} ${f.nextTime}, left=${f.remaining}, elapsed=${f.elapsed}/${f.span}\n")
        File(out, "check.txt").writeText(lines.toString())

        assertTrue("the next prayer is named", f.nextName.isNotEmpty())
        assertTrue("the stretch has a length", f.span > 0)
    }
}
