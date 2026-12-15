package com.soliman.noor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/**
 * تسميع: he recites, and the page builds itself out of what he says.
 *
 * The words of the ayah in front of him are hidden until he says them right; a word he gets wrong
 * turns red and stays red; an ayah he finishes stays on the page, whole, while the next one starts
 * under it and the view slides up to keep him where he is. The surah is built ayah by ayah, and any
 * surah of the mushaf can be recited, not only the short ones.
 *
 * The screen owns no recognition logic: it asks a [WordAligner] where each word stands and a
 * [SpeechSource] for the words, so a different engine or a stricter alignment can be dropped in
 * without this file changing.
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
    var picking by remember { mutableStateOf(false) }

    val surah = surahs.getOrNull(surahNumber - 1)
    val ayahCount = surah?.ayahs?.size ?: 0
    val ayahText = surah?.ayahs?.getOrNull(ayahIndex).orEmpty()
    val words = remember(ayahText) { TasmeeText.displayWords(ayahText) }

    val source = remember { speechFactory(ctx) }
    val onDevice = remember { source.isOnDevice() }
    val listState = rememberLazyListState()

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
            val lastAyah = ayahIndex >= ayahCount - 1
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
            problem = SpeechProblem.PERMISSION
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

    fun restartSurah(number: Int) {
        stopListening()
        surahNumber = number
        ayahIndex = 0
        resetAyah()
        finished = false
    }

    // The page follows his voice: when an ayah is done the next one starts under it, and the view
    // slides up so he always reads where he is instead of hunting for it.
    LaunchedEffect(ayahIndex, finished) {
        val target = (ayahIndex - 1).coerceAtLeast(0)
        if (ayahIndex > 0 || finished) listState.animateScrollToItem(target)
    }

    Column(Modifier.fillMaxSize().background(colors.background).padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { stopListening(); onClose() }) {
                Icon(Icons.Rounded.ArrowBack, "رجوع", tint = colors.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text("تسميع", color = colors.onBackground, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${surah?.name ?: ""} · آية ${arabicNum(ayahIndex + 1)} من ${arabicNum(ayahCount)}",
                    color = colors.onSurfaceVariant, fontSize = 11.sp
                )
            }
            IconButton(onClick = { picking = true }) {
                Icon(Icons.Rounded.Search, "اختار سورة", tint = colors.onSurfaceVariant)
            }
            IconButton(onClick = {
                if (ayahIndex > 0) {
                    ayahIndex -= 1
                    resetAyah()
                    finished = false
                }
            }) { Icon(Icons.Rounded.ChevronRight, "الآية السابقة", tint = colors.onBackground) }
            IconButton(onClick = {
                if (ayahIndex < ayahCount - 1) {
                    ayahIndex += 1
                    resetAyah()
                }
            }) { Icon(Icons.Rounded.ChevronLeft, "الآية التالية", tint = colors.onBackground) }
        }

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
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        (0..ayahIndex).toList(),
                        key = { _, i -> i }
                    ) { _, i ->
                        val text = surah?.ayahs?.getOrNull(i).orEmpty()
                        val isCurrent = i == ayahIndex && !finished
                        val shown = if (isCurrent) confirmed + livePrefix else Int.MAX_VALUE
                        val states = remember(text, shown, nextWrong, isCurrent) {
                            val count = TasmeeText.displayWords(text).size
                            List(count) { k ->
                                when {
                                    k < shown -> WordState.CORRECT
                                    isCurrent && k == shown && nextWrong -> WordState.WRONG
                                    else -> WordState.HIDDEN
                                }
                            }
                        }
                        AyahBlock(
                            number = i + 1,
                            text = text,
                            states = states,
                            current = isCurrent,
                            colors = colors
                        )
                    }
                }

                val blocked = problem == SpeechProblem.NO_LANGUAGE || problem == SpeechProblem.NO_RECOGNIZER
                if (heardLine.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("سمعت: $heardLine", color = colors.onSurfaceVariant, fontSize = 11.sp, maxLines = 2)
                }
                val note = message
                if (note != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        note,
                        color = if (blocked || problem == SpeechProblem.PERMISSION ||
                            problem == SpeechProblem.NO_NETWORK
                        ) colors.error else colors.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
                if (blocked) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "افتح إعدادات التعرّف على الكلام، اختار اللغة العربية (أو نزّل العربي من تطبيق Google)، وبعدها ارجع واضغط «جرّب تاني».",
                        color = colors.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                val progress = if (words.isEmpty()) 0f else (confirmed.toFloat() / words.size).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = colors.primary,
                    trackColor = colors.surfaceVariant
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    if (finished) "خلصت السورة ✓"
                    else "${arabicNum(confirmed)} من ${arabicNum(words.size)} كلمة في الآية ${arabicNum(ayahIndex + 1)}",
                    color = colors.onSurfaceVariant, fontSize = 10.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        // The main action gets a row of its own so its label never has to wrap or squeeze.
        Button(
            onClick = { if (listening) stopListening() else beginListening() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (listening) colors.error else colors.primary
            ),
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (listening) "وقّف" else "ابدأ التسميع",
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (blocked) {
                OutlinedButton(
                    onClick = { beginListening() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) { Text("جرّب تاني", maxLines = 1, softWrap = false, fontSize = 13.sp) }
                OutlinedButton(
                    onClick = { openSpeechSettings(ctx) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1.4f)
                ) { Text("إعدادات التعرّف", maxLines = 1, softWrap = false, fontSize = 13.sp) }
            } else {
                // The hint is only useful while there is something left to be hinted at.
                if (!finished) {
                    OutlinedButton(
                        onClick = { hintExtra += 1 },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Lightbulb, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تلميح", maxLines = 1, softWrap = false, fontSize = 13.sp)
                    }
                }
                OutlinedButton(
                    onClick = { restartSurah(surahNumber) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (finished) "من الأول" else "من أول السورة",
                        maxLines = 1, softWrap = false, fontSize = 13.sp
                    )
                }
            }
        }
    }

    if (picking) {
        SurahPicker(
            surahs = surahs,
            current = surahNumber,
            onPick = { n ->
                picking = false
                restartSurah(n)
            },
            onDismiss = { picking = false }
        )
    }
}

/** One ayah on the page: whole and quiet when it is done, coming together while it is being said. */
@Composable
private fun AyahBlock(
    number: Int,
    text: String,
    states: List<WordState>,
    current: Boolean,
    colors: ColorScheme
) {
    val printed = remember(text) { TasmeeText.displayWords(text) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (current) colors.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = buildAnnotatedString {
                printed.forEachIndexed { idx, word ->
                    val state = states.getOrNull(idx) ?: WordState.HIDDEN
                    val style = when (state) {
                        WordState.CORRECT -> SpanStyle(color = colors.onSurface)
                        WordState.WRONG -> SpanStyle(color = colors.error, fontWeight = FontWeight.Bold)
                        WordState.HIDDEN -> SpanStyle(color = colors.onSurfaceVariant.copy(alpha = 0.3f))
                    }
                    withStyle(style) {
                        append(if (state == WordState.HIDDEN) "•••" else word)
                    }
                    if (idx != printed.lastIndex) append(" ")
                }
                append(" ﴿")
                withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.Bold)) {
                    append(arabicNum(number))
                }
                append("﴾")
            },
            fontFamily = QuranFont,
            fontSize = if (current) 23.sp else 21.sp,
            lineHeight = if (current) 42.sp else 38.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (current) 8.dp else 4.dp)
        )
    }
}

/** Every surah of the mushaf, searchable by name or number, so tasmee is not limited to short ones. */
@Composable
private fun SurahPicker(
    surahs: List<Surah>,
    current: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    val filtered = remember(surahs, q) { SurahSearch.filter(surahs, q) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختار سورة", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    placeholder = { Text("اسم السورة أو رقمها") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth()) {
                    itemsIndexed(filtered) { _, s ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { onPick(s.number) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                arabicNum(s.number),
                                color = if (s.number == current) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                modifier = Modifier.width(34.dp)
                            )
                            Text(
                                s.name,
                                color = if (s.number == current) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = if (s.number == current) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${arabicNum(s.ayahs.size)} آية",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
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
