package com.soliman.noor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/** The surahs he can be heard on: the short ones, where a mistake is easy to see and judge. */
private val TasmeeSurahs = listOf(1, 112, 113, 114, 108, 110, 103)

/**
 * تسميع: he recites an ayah, the words of the page are hidden, and each word appears as he says it
 * right. A word he gets wrong turns red and stays red, and the line under the ayah shows what was
 * heard, so a mistake is something he can see rather than something the app claims.
 *
 * The screen owns no recognition logic: it asks a [WordAligner] where each word stands and a
 * [SpeechSource] for the words. Both are parameters, so a different engine or a stricter alignment
 * can be dropped in without this file changing.
 */
@Composable
fun TasmeeScreen(
    onClose: () -> Unit,
    aligner: WordAligner = LevenshteinAligner,
    speechFactory: (Context) -> SpeechSource = { AndroidSpeechSource(it) }
) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val surahs = remember { QuranRepo.all(ctx) }
    var surahNumber by remember { mutableIntStateOf(1) }
    var ayahIndex by remember { mutableIntStateOf(0) }
    var confirmed by remember { mutableIntStateOf(0) }
    var livePrefix by remember { mutableIntStateOf(0) }
    var nextWrong by remember { mutableStateOf(false) }
    var heardLine by remember { mutableStateOf("") }
    var hintExtra by remember { mutableIntStateOf(0) }
    var listening by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<SpeechProblem?>(null) }
    var finished by remember { mutableStateOf(false) }

    val surah = surahs.getOrNull(surahNumber - 1)
    val ayahText = surah?.ayahs?.getOrNull(ayahIndex).orEmpty()
    val words = remember(ayahText) { TasmeeText.displayWords(ayahText) }

    val source = remember { speechFactory(ctx) }
    val onDevice = remember { source.isOnDevice() }

    fun resetAyah() {
        confirmed = 0
        livePrefix = 0
        nextWrong = false
        heardLine = ""
        hintExtra = 0
    }

    // What the engine says lands here. The words heard in this stretch are aligned against the
    // words of the ayah he has not yet been credited with, so a pause between ayat loses nothing.
    fun onSpeech(text: String, final: Boolean) {
        val heard = TasmeeText.words(text)
        if (heard.isEmpty()) return
        if (problem == SpeechProblem.OTHER || problem == SpeechProblem.NO_NETWORK) {
            problem = null
            message = null
        }
        heardLine = text.trim()
        val remaining = words.drop(confirmed)
        if (remaining.isEmpty()) return
        val states = aligner.states(remaining, heard)
        val prefix = states.takeWhile { it == WordState.CORRECT }.size
        livePrefix = prefix
        nextWrong = prefix < states.size && states[prefix] == WordState.WRONG
        if (!final) return
        confirmed = (confirmed + prefix).coerceAtMost(words.size)
        livePrefix = 0
        nextWrong = false
        if (confirmed >= words.size) {
            val lastAyah = ayahIndex >= (surah?.ayahs?.size ?: 0) - 1
            if (lastAyah) {
                finished = true
                source.stop()
                listening = false
            } else {
                ayahIndex += 1
                resetAyah()
            }
        }
    }

    val latestSpeech by rememberUpdatedState<(String, Boolean) -> Unit> { t, f -> onSpeech(t, f) }
    val latestError by rememberUpdatedState<(SpeechProblem, String) -> Unit> { p, m ->
        problem = p
        message = m
        if (p != SpeechProblem.OTHER) listening = false
    }

    DisposableEffect(source) {
        source.onHeard = { t, f -> latestSpeech(t, f) }
        source.onError = { p, m -> latestError(p, m) }
        onDispose {
            source.onHeard = null
            source.onError = null
            source.release()
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            source.start()
            listening = true
        } else {
            message = "من غير إذن الميكروفون مش هقدر أسمعك"
        }
    }

    fun beginListening() {
        message = null
        problem = null
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        heardLine = ""
        livePrefix = 0
        nextWrong = false
        source.start()
        listening = true
    }

    fun stopListening() {
        source.stop()
        listening = false
        livePrefix = 0
        nextWrong = false
    }

    Column(Modifier.fillMaxSize().background(colors.background).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { stopListening(); onClose() }) {
                Icon(Icons.Rounded.ArrowBack, "رجوع", tint = colors.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text("تسميع", color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${surah?.name ?: ""} · آية ${arabicNum(ayahIndex + 1)} من ${arabicNum(surah?.ayahs?.size ?: 0)}",
                    color = colors.onSurfaceVariant, fontSize = 12.sp
                )
            }
            IconButton(onClick = {
                if (ayahIndex > 0) {
                    ayahIndex -= 1
                    resetAyah()
                    finished = false
                }
            }) { Icon(Icons.Rounded.ChevronRight, "الآية السابقة", tint = colors.onBackground) }
            IconButton(onClick = {
                if (ayahIndex < (surah?.ayahs?.size ?: 1) - 1) {
                    ayahIndex += 1
                    resetAyah()
                }
            }) { Icon(Icons.Rounded.ChevronLeft, "الآية التالية", tint = colors.onBackground) }
        }

        Spacer(Modifier.height(8.dp))
        SurahChips(
            selected = surahNumber,
            onSelect = {
                stopListening()
                surahNumber = it
                ayahIndex = 0
                resetAyah()
                finished = false
            },
            surahs = surahs
        )

        Spacer(Modifier.height(6.dp))
        Text(
            if (onDevice) "التعرّف على الكلام بيتم على الموبايل، من غير نت"
            else "التعرّف على الكلام محتاج نت على الموبايل ده (مفيش موديل عربي متحمّل)",
            color = colors.onSurfaceVariant,
            fontSize = 10.sp
        )

        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(Modifier.padding(18.dp)) {
                val shown = confirmed + livePrefix
                val hintLimit = shown + hintExtra
                Text(
                    text = buildAnnotatedString {
                        words.forEachIndexed { idx, word ->
                            val style = when {
                                idx < shown -> SpanStyle(color = colors.onSurface)
                                idx == shown && nextWrong ->
                                    SpanStyle(color = colors.error, fontWeight = FontWeight.Bold)
                                idx < hintLimit -> SpanStyle(color = colors.onSurfaceVariant)
                                else -> SpanStyle(color = colors.onSurfaceVariant.copy(alpha = 0.35f))
                            }
                            withStyle(style) {
                                append(if (idx < shown || idx < hintLimit) word else "•••")
                            }
                            if (idx != words.lastIndex) append(" ")
                        }
                    },
                    fontFamily = QuranFont,
                    fontSize = 25.sp,
                    lineHeight = 46.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                if (heardLine.isNotEmpty()) {
                    Text("سمعت: $heardLine", color = colors.onSurfaceVariant, fontSize = 12.sp, maxLines = 2)
                }
                val note = message
                val blocked = problem == SpeechProblem.NO_LANGUAGE || problem == SpeechProblem.NO_RECOGNIZER
                if (note != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        note,
                        color = if (blocked || problem == SpeechProblem.PERMISSION ||
                            problem == SpeechProblem.NO_NETWORK
                        ) colors.error else colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                if (blocked) {
                    // Never a dead end: the one step that fixes it, and a way to try again after.
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "افتح إعدادات التعرّف على الكلام، اختار اللغة العربية (أو نزّل العربي من تطبيق Google)، وبعدها ارجع واضغط «جرّب تاني».",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { openSpeechSettings(ctx) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary)
                        ) { Text("إعدادات التعرّف على الكلام", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        OutlinedButton(
                            onClick = { beginListening() },
                            shape = RoundedCornerShape(50)
                        ) { Text("جرّب تاني", fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.weight(1f))
                val progress = if (words.isEmpty()) 0f else (confirmed.toFloat() / words.size).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = colors.primary,
                    trackColor = colors.surfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (finished) "خلصت السورة ✓"
                    else "${arabicNum(confirmed)} من ${arabicNum(words.size)} كلمة",
                    color = colors.onSurfaceVariant, fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().padding(bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { if (listening) stopListening() else beginListening() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (listening) colors.error else colors.primary
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f)
            ) {
                Icon(if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (listening) "وقّف" else "ابدأ التسميع", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = { hintExtra += 1 }, shape = RoundedCornerShape(50)) {
                Icon(Icons.Rounded.Lightbulb, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تلميح")
            }
            if (finished) {
                FilledTonalButton(
                    onClick = {
                        ayahIndex = 0
                        resetAyah()
                        finished = false
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("من الأول")
                }
            }
        }
    }
}

/** The short surahs, as chips, so he can move between them without leaving the screen. */
@Composable
private fun SurahChips(selected: Int, onSelect: (Int) -> Unit, surahs: List<Surah>) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TasmeeSurahs.forEach { n ->
            val name = surahs.getOrNull(n - 1)?.name ?: arabicNum(n)
            val picked = n == selected
            Surface(
                shape = RoundedCornerShape(50),
                color = if (picked) colors.primaryContainer else colors.surfaceVariant,
                modifier = Modifier.clickable { onSelect(n) }
            ) {
                Text(
                    name,
                    color = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/** The phone's own speech settings, where Arabic is added; falls back to the main settings page. */
private fun openSpeechSettings(ctx: Context) {
    val routes = listOf(
        android.content.Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS),
        android.content.Intent(android.provider.Settings.ACTION_SETTINGS)
    )
    for (route in routes) {
        route.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(route)
            return
        } catch (_: Exception) {
            // try the next one
        }
    }
}
