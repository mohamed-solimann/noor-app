package com.soliman.noor

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * The mushaf's front page and the reciter panel, drawn for real: the cards folding away in the
 * order he asked for, and a panel with every control on it, so both can be looked at rather than
 * described. CI pulls the PNGs out of files/quran next to the other shots.
 */
@RunWith(AndroidJUnit4::class)
class QuranShotTest {

    @get:Rule
    val rule = createComposeRule()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun dir() = File(ctx.filesDir, "quran").apply { mkdirs() }

    private fun shot(name: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir(), "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun theCardsFoldUpAndThePanelShows() {
        rule.setContent {
            NoorTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MushafIndex(onContinue = {}, onPick = {}, onTasmee = {})
                }
            }
        }
        rule.waitForIdle()
        shot("1_top")

        // A short drag, not a fling: the progress card goes up under «تسميع» and «تسميع» is still
        // pinned under «كمّل من حيث وقفت».
        rule.onRoot().performTouchInput {
            swipe(start = Offset(center.x, height * 0.75f), end = Offset(center.x, height * 0.60f), durationMillis = 800)
        }
        rule.waitForIdle()
        shot("2_mid")

        // Another one: «تسميع» follows the progress card up, and the surah names have the screen.
        rule.onRoot().performTouchInput {
            swipe(start = Offset(center.x, height * 0.75f), end = Offset(center.x, height * 0.40f), durationMillis = 800)
        }
        rule.waitForIdle()
        shot("3_scrolled")
    }

    @Test
    fun theReciterPanel() {
        rule.setContent {
            NoorTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // The panel is drawn where the app draws it: a bar under the page, not a sheet
                    // floating on an empty screen. The page above it is the real mushaf front page.
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            MushafIndex(onContinue = {}, onPick = {}, onTasmee = {})
                        }
                        QuranPlayerPanel(
                            reciterName = "مشاري راشد العفاسي",
                            surahName = "الكهف",
                            ayah = 10,
                            playing = true,
                            repeat = true,
                            volume = 0.7f,
                            positionMs = 42_000,
                            durationMs = 96_000,
                            onPlayPause = {},
                            onRepeat = {},
                            onPrevious = {},
                            onNext = {},
                            onVolume = {},
                            onStop = {},
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        shot("player")
    }
}
