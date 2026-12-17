package com.soliman.noor

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The one question «التسميع» needs answered before it is offered.
 *
 * On a phone with no Arabic model on the device, the words go to the phone's own speech service to
 * be turned into text, and that means the recording leaves the phone. He chose that a child under
 * 13 should never take that path, so the answer is asked once, kept on this phone only, and never
 * sent anywhere. It changes nothing else in the app: the prayer times, the mushaf, the adhkar, the
 * library and the widgets open whether it is answered or not.
 */
object Age {
    /** Under 13: the online path is closed. On-device tasmee still works where the phone has it. */
    const val U13 = "u13"

    /** 13 or over: unchanged behaviour, still behind the existing consent. */
    const val TEEN = "13p"

    fun band(ctx: Context): String = Prefs.ageBand(ctx)

    /** Only a clear "13 or over" opens the online path. An unanswered question opens nothing. */
    fun allowsOnline(ctx: Context): Boolean = band(ctx) == TEEN

    fun label(ctx: Context): String = when (band(ctx)) {
        U13 -> "أقل من ١٣ سنة"
        TEEN -> "١٣ سنة أو أكثر"
        else -> "مش متحدد"
    }
}

/** The question itself, shared by the first-run screen, the tasmee screen and the settings. */
@Composable
fun AgeChoices(onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Age.U13 to "أقل من ١٣ سنة", Age.TEEN to "١٣ سنة أو أكثر").forEach { (band, text) ->
            Surface(
                onClick = { onPick(band) },
                shape = RoundedCornerShape(18.dp),
                color = colors.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text,
                    color = colors.onPrimaryContainer,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
        }
    }
}

/**
 * The first-run screen: one question, answered or skipped, and the app carries on either way.
 * Skipping does not nag him again at launch; the tasmee screen asks when the answer is the thing
 * that matters, which is the moment the words would otherwise leave the phone.
 */
@Composable
fun AgeScreen(onDone: (band: String?) -> Unit) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    BackHandler { onDone(null) }
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("سؤال واحد قبل ما نبدأ", color = colors.onBackground, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                "كام سنك؟ بنسأل عشان «التسميع» بالنت: الصوت بيتبعت لخدمة التعرّف على الكلام بتاعة " +
                    "الموبايل عشان يتحوّل لنص، وده مابيحصلش لو السن أقل من ١٣. الإجابة بتتخزن على " +
                    "الموبايل بس، ومش بتتبعت لأي حد، وتقدر تغيّرها من الإعدادات.",
                color = colors.onSurfaceVariant,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(18.dp))
            AgeChoices(onPick = { band -> Prefs.setAgeBand(ctx, band); onDone(band) })
            TextButton(onClick = { onDone(null) }) {
                Text("بعدين", color = colors.onSurfaceVariant, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "التطبيق كله شغال عادي من غير إجابة: المواقيت والمصحف والأذكار والمكتبة والويدجت.",
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
