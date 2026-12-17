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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * It opens on choosing the surah, then the ayat he wants to be heard on — a whole surah or a range
 * of it. The words of the ayah in front of him are hidden until he says them right; a word he gets
 * wrong turns red and stays red; an ayah he finishes stays on the page, whole, while the next one
 * starts under it and the view slides up to keep him where he is.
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

    // Nothing is chosen until he chooses it: the screen opens on the surah list.
    var surahNumber by remember { mutableStateOf<Int?>(null) }
    var fromAyah by remember { mutableIntStateOf(1) }
    var toAyah by remember { mutableIntStateOf(1) }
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

    val surah = surahNumber?.let { surahs.getOrNull(it - 1) }
    val ayahText = surah?.ayahs?.getOrNull(ayahIndex).orEmpty()
    val words = remember(ayahText) { TasmeeText.displayWords(ayahText) }

    val source = remember { speechFactory(ctx) }
    val onDevice = remember { source.isOnDevice() }
    val listState = rememberLazyListState()

    // On a phone with no on-device Arabic model the words go to the phone's own speech service to
    // be turned into text, so he is told that once and asked before the first time it happens.
    var onlineChoice by remember { mutableIntStateOf(Prefs.onlineSpeech(ctx)) }
    var askOnline by remember { mutableStateOf(false) }
    // The age answer, read here and kept in step with the settings screen. Nothing goes online
    // until it says 13 or over; recognition on the phone itself needs no answer at all.
    var ageBand by remember { mutableStateOf(Prefs.ageBand(ctx)) }
    var askAge by remember { mutableStateOf(false) }
    fun mayListenOnline(): Boolean = onDevice || (ageBand == Age.TEEN && onlineChoice == 1)

    fun resetAyah() {
        confirmed = 0
        livePrefix = 0
        nextWrong = false
        heardLine = ""
        hintExtra = 0
    }

    fun stopListening() {
        source.stop()
        listening = false
        livePrefix = 0
        nextWrong = false
    }

    fun restartRange() {
        stopListening()
        ayahIndex = fromAyah - 1
        resetAyah()
        finished = false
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
            if (ayahIndex >= toAyah - 1) {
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
            if (mayListenOnline()) {
                source.start()
                listening = true
            } else if (ageBand == Age.TEEN) {
                askOnline = true
            } else {
                askAge = true
            }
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
        if (!mayListenOnline()) {
            if (ageBand == Age.TEEN) askOnline = true else askAge = true
            return
        }
        heardLine = ""
        livePrefix = 0
        nextWrong = false
        source.start()
        listening = true
    }

    // The page follows his voice: when an ayah is done the next one starts under it, and the view
    // slides up so he always reads where he is instead of hunting for it.
    LaunchedEffect(ayahIndex, finished) {
        val target = (ayahIndex - (fromAyah - 1) - 1).coerceAtLeast(0)
        if (ayahIndex > fromAyah - 1 || finished) listState.animateScrollToItem(target)
    }

    val chosen = surah
    if (chosen == null) {
        TasmeeSetup(
            surahs = surahs,
            onClose = onClose,
            onStart = { n, from, to ->
                surahNumber = n
                fromAyah = from
                toAyah = to
                ayahIndex = from - 1
                resetAyah()
                finished = false
            }
        )
        return
    }

    val blocked = problem == SpeechProblem.NO_LANGUAGE || problem == SpeechProblem.NO_RECOGNIZER

    Column(Modifier.fillMaxSize().background(colors.background).padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { stopListening(); onClose() }) {
                Icon(Icons.Rounded.ArrowBack, "رجوع", tint = colors.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text("تسميع", color = colors.onBackground, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${chosen.name} · آية ${arabicNum(ayahIndex + 1)} من ${arabicNum(toAyah)}" +
                        if (toAyah > fromAyah) " · ${arabicNum(toAyah - fromAyah + 1)} آيات" else "",
                    color = colors.onSurfaceVariant, fontSize = 11.sp
                )
            }
            IconButton(onClick = { stopListening(); surahNumber = null }) {
                Icon(Icons.Rounded.Search, "تغيير السورة أو الآيات", tint = colors.onSurfaceVariant)
            }
            IconButton(onClick = {
                if (ayahIndex > fromAyah - 1) {
                    ayahIndex -= 1
                    resetAyah()
                    finished = false
                }
            }) { Icon(Icons.Rounded.ChevronRight, "الآية السابقة", tint = colors.onBackground) }
            IconButton(onClick = {
                if (ayahIndex < toAyah - 1) {
                    ayahIndex += 1
                    resetAyah()
                }
            }) { Icon(Icons.Rounded.ChevronLeft, "الآية التالية", tint = colors.onBackground) }
        }

        Text(
            when {
                onDevice -> "التعرّف على الكلام بيتم على الموبايل، من غير نت"
                ageBand == Age.U13 -> "التسميع بالنت مقفول لأن السن أقل من ١٣: التسجيل بيسيب الموبايل."
                ageBand != Age.TEEN -> "قبل التسميع بالنت محتاجين نعرف سنك."
                onlineChoice == 2 -> "التسميع بالنت مقفول. الكلام مش بيتبعت لحد."
                else -> "الموبايل ده مفيهوش موديل عربي على الجهاز، فالكلام بيتبعت لخدمة التعرّف على الكلام بتاعة الموبايل عشان يتحوّل لنص"
            },
            color = colors.onSurfaceVariant,
            fontSize = 10.sp
        )
        if (!onDevice) {
            Text(
                when {
                    ageBand == Age.U13 -> "ليه؟ السن"
                    ageBand != Age.TEEN -> "قول سنك الأول"
                    onlineChoice == 2 -> "تشغيل التسميع بالنت"
                    else -> "ليه؟ اعرف أكتر وغيّر الاختيار"
                },
                color = colors.primary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { if (ageBand == Age.TEEN) askOnline = true else askAge = true }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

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
                        (fromAyah - 1..ayahIndex).toList(),
                        key = { _, i -> i }
                    ) { _, i ->
                        val text = chosen.ayahs.getOrNull(i).orEmpty()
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
                    if (finished) "خلصت اللي اخترته ✓"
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
                    onClick = { restartRange() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (finished) "من الأول" else "من أول الاختيار",
                        maxLines = 1, softWrap = false, fontSize = 13.sp
                    )
                }
            }
        }
    }

    if (askOnline) {
        AlertDialog(
            onDismissRequest = { askOnline = false },
            title = { Text("التسميع محتاج خدمة التعرّف على الكلام") },
            text = {
                Text(
                    "الموبايل ده مفيهوش موديل عربي بيشتغل من غير نت. عشان كده الصوت بيتسجّل وبيتبعت " +
                        "لخدمة التعرّف على الكلام بتاعة الموبايل (غالبًا جوجل) تتحوّل لنص، وممكن الخدمة " +
                        "تحتفظ بالصوت حسب سياستها. التطبيق نفسه مابيبعتش حاجة لأي سيرفر بتاعنا " +
                        "ومابيخزّنش أي صوت. تحب نكمّل بالنت؟",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onlineChoice = 1
                    Prefs.setOnlineSpeech(ctx, 1)
                    askOnline = false
                    beginListening()
                }) { Text("أيوه، كمّل") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onlineChoice = 2
                    Prefs.setOnlineSpeech(ctx, 2)
                    askOnline = false
                    message = "التسميع بالنت مقفول. تقدر تشغّله من تحت أي وقت."
                }) { Text("مش دلوقتي") }
            }
        )
    }

    if (askAge) {
        AlertDialog(
            onDismissRequest = { askAge = false },
            title = { Text("كام سنك؟") },
            text = {
                Column {
                    Text(
                        "بنسأل عشان «التسميع» بالنت: الصوت بيتسجل وبيتبعت لخدمة التعرّف على الكلام " +
                            "بتاعة الموبايل عشان يتحوّل لنص. الإجابة بتتخزن على الموبايل بس ومش بتتبعت " +
                            "لأي حد، وتقدر تغيّرها من إعدادات التطبيق.",
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    AgeChoices(onPick = { band ->
                        ageBand = band
                        Prefs.setAgeBand(ctx, band)
                        Prefs.setAgeAsked(ctx, true)
                        askAge = false
                        if (band == Age.TEEN) {
                            if (onlineChoice == 1) beginListening() else askOnline = true
                        } else {
                            message = "التسميع بالنت مقفول للسن ده. لو الموبايل فيه موديل عربي، التسميع على الجهاز شغال."
                        }
                    })
                }
            },
            confirmButton = {}
        )
    }
}

/**
 * The way in: the surah first, then the ayat. Nothing is recited until he has said which part of
 * the mushaf he wants to be heard on.
 */
@Composable
private fun TasmeeSetup(
    surahs: List<Surah>,
    onClose: () -> Unit,
    onStart: (surah: Int, from: Int, to: Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var chosen by remember { mutableStateOf<Int?>(null) }
    var q by remember { mutableStateOf("") }
    var from by remember { mutableIntStateOf(1) }
    var to by remember { mutableIntStateOf(1) }
    val filtered = remember(surahs, q) { SurahSearch.filter(surahs, q) }
    val surah = chosen?.let { surahs.getOrNull(it - 1) }

    Column(Modifier.fillMaxSize().background(colors.background).padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (chosen == null) onClose() else chosen = null }) {
                Icon(Icons.Rounded.ArrowBack, "رجوع", tint = colors.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text("تسميع", color = colors.onBackground, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (surah == null) "اختار السورة اللي عايز تسمّعها"
                    else "${surah.name} · اختار الآيات",
                    color = colors.onSurfaceVariant, fontSize = 11.sp
                )
            }
        }

        if (surah == null) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                placeholder = { Text("اسم السورة أو رقمها") },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.onSurfaceVariant) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(filtered) { _, s ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                chosen = s.number
                                from = 1
                                to = s.ayahs.size
                            }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            arabicNum(s.number),
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.width(34.dp)
                        )
                        Text(
                            s.name,
                            color = colors.onSurface,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${arabicNum(s.ayahs.size)} آية",
                            color = colors.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(22.dp), color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "${surah.name} · ${arabicNum(surah.ayahs.size)} آية",
                        color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(14.dp))
                    RangeRow(
                        label = "من الآية",
                        value = from,
                        onChange = { v ->
                            from = v.coerceIn(1, surah.ayahs.size)
                            if (to < from) to = from
                        },
                        min = 1,
                        max = surah.ayahs.size,
                        colors = colors
                    )
                    Spacer(Modifier.height(10.dp))
                    RangeRow(
                        label = "إلى الآية",
                        value = to,
                        onChange = { v ->
                            to = v.coerceIn(1, surah.ayahs.size)
                            if (from > to) from = to
                        },
                        min = 1,
                        max = surah.ayahs.size,
                        colors = colors
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { from = 1; to = surah.ayahs.size },
                            shape = RoundedCornerShape(50)
                        ) { Text("السورة كلها", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = {
                                from = 1
                                to = minOf(5, surah.ayahs.size)
                            },
                            shape = RoundedCornerShape(50)
                        ) { Text("أول ٥ آيات", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "هتتسمّع على ${arabicNum(to - from + 1)} آية، من ${arabicNum(from)} لـ${arabicNum(to)}",
                        color = colors.onSurfaceVariant, fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onStart(surah.number, from, to) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Mic, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("يلا نبدأ", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/** One end of the chosen range: a number he can step up or down, kept inside the surah. */
@Composable
private fun RangeRow(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    min: Int,
    max: Int,
    colors: ColorScheme
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.weight(1f))
        IconButton(
            onClick = { onChange((value - 1).coerceAtLeast(min)) },
            enabled = value > min
        ) { Icon(Icons.Rounded.Remove, "أنقص", tint = colors.onSurfaceVariant) }
        Text(
            arabicNum(value),
            color = colors.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 44.dp),
            textAlign = TextAlign.Center
        )
        IconButton(
            onClick = { onChange((value + 1).coerceAtMost(max)) },
            enabled = value < max
        ) { Icon(Icons.Rounded.Add, "زوّد", tint = colors.onSurfaceVariant) }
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
