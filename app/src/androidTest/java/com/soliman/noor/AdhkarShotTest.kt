package com.soliman.noor

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * The Adhkar page drawn for real, at the top and again after scrolling: «أذكار النهاردة» must stay
 * at the top of the page while «أذكاري» and then «واحة الاستغفار» slide up underneath it.
 *
 * CI pulls the PNGs out of files/adhkar next to the other shots, so the stacking is something to look at
 * rather than something claimed.
 */
@RunWith(AndroidJUnit4::class)
class AdhkarShotTest {

    @get:Rule
    val rule = createComposeRule()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun dir() = File(ctx.filesDir, "adhkar").apply { mkdirs() }

    private fun shot(name: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir(), "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun theDayCardStaysAndTheRestSlidesUnderIt() {
        rule.setContent {
            NoorTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AdhkarScreen()
                }
            }
        }
        rule.waitForIdle()
        shot("1_top")

        rule.onRoot().performTouchInput { swipeUp(durationMillis = 600) }
        rule.waitForIdle()
        shot("2_mid")

        rule.onRoot().performTouchInput { swipeUp(durationMillis = 600) }
        rule.waitForIdle()
        shot("3_scrolled")
    }
}
