package com.soliman.noor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the day's line on the home card at two minutes of the day — one with the sun up and one
 * after it has set — so the two states can be looked at as pictures instead of imagined.
 * Test source set only: it ships in nothing.
 */
@RunWith(AndroidJUnit4::class)
class TrackShotTest {

    @get:Rule
    val rule = createComposeRule()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun dir() = File(ctx.filesDir, "track").apply { mkdirs() }

    // The times from his reference, so the line is drawn where it will be drawn for him.
    private val times = listOf(
        Prayer("الفجر", 5 + 17 / 60.0),
        Prayer("الشروق", 6 + 50 / 60.0),
        Prayer("الظهر", 11 + 54 / 60.0),
        Prayer("العصر", 14 + 40 / 60.0),
        Prayer("المغرب", 16 + 58 / 60.0),
        Prayer("العشاء", 18 + 22 / 60.0)
    )

    private fun shot(name: String, nowMin: Int, nextName: String) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                NoorTheme(darkTheme = false) {
                    Column(Modifier.background(Green).padding(16.dp)) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
                                PrayerTrack(times, nowMin, Modifier.padding(horizontal = 6.dp))
                                Spacer(Modifier.height(2.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    times.forEach { p ->
                                        val isNext = p.name == nextName
                                        Column(
                                            Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                p.name,
                                                color = Color.White.copy(alpha = if (isNext) 1f else 0.75f),
                                                fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip
                                            )
                                            Text(
                                                p.text(),
                                                color = Color.White.copy(alpha = if (isNext) 1f else 0.6f),
                                                fontSize = 10.sp, maxLines = 1, softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir(), "$name.png")).use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        rule.mainClock.advanceTimeBy(1) // nothing to animate; keeps the next test starting clean
    }

    /** 1:20 in the afternoon: the sun is up, and the stretch to العصر is the one still to come. */
    @Test
    fun daytime() = shot("day", 13 * 60 + 20, "العصر")

    /** 9:30 at night: the sun has set, and the moon marks the stretch left before الفجر. */
    @Test
    fun nighttime() = shot("night", 17 * 60 + 30, "العشاء")
}
