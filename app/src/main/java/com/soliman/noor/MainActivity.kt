package com.soliman.noor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NoorTheme { AppRoot() } }
    }
}

fun deviceLocation(ctx: Context): Pair<Double, Double> {
    return try {
        val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!ok) return 30.0444 to 31.2357
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        if (loc != null) loc.latitude to loc.longitude else 30.0444 to 31.2357
    } catch (e: Exception) { 30.0444 to 31.2357 }
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var openSurah by remember { mutableStateOf<Surah?>(null) }
    var coords by remember { mutableStateOf(deviceLocation(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        coords = deviceLocation(ctx)
    }
    LaunchedEffect(Unit) {
        val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!ok) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    val surah = openSurah
    if (surah != null) {
        SurahScreen(surah = surah, onBack = { openSurah = null })
        return
    }
    Scaffold(
        containerColor = Night,
        bottomBar = {
            NavigationBar(containerColor = Night2, tonalElevation = 0.dp) {
                val items = listOf(
                    Triple("الرئيسية", Icons.Rounded.Home, 0),
                    Triple("القرآن", Icons.Rounded.MenuBook, 1),
                    Triple("القبلة", Icons.Rounded.Explore, 2),
                    Triple("الأذكار", Icons.Rounded.AutoStories, 3),
                    Triple("السبحة", Icons.Rounded.Fingerprint, 4)
                )
                items.forEach { (label, icon, idx) ->
                    NavigationBarItem(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Gold,
                            selectedTextColor = Gold,
                            unselectedIconColor = TextDim,
                            unselectedTextColor = TextDim,
                            indicatorColor = Card2
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(Brush.verticalGradient(listOf(Night, Color(0xFF0E1426))))) {
            when (tab) {
                0 -> HomeScreen(coords) { openSurah = it; tab = 1 }
                1 -> QuranListScreen { openSurah = it }
                2 -> QiblaScreen(coords)
                3 -> AdhkarScreen()
                else -> TasbihScreen()
            }
        }
    }
}

@Composable
fun HomeScreen(coords: Pair<Double, Double>, onContinue: (Surah) -> Unit) {
    val ctx = LocalContext.current
    val cal = remember { Calendar.getInstance() }
    val times = remember(coords) { PrayerCalc.times(cal, coords.first, coords.second) }
    val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val nextPair = PrayerCalc.next(times, nowMin)
    val next = nextPair.first
    val mins = nextPair.second
    val (ls, la, lts) = Progress.last(ctx)
    val surahs = remember { QuranRepo.all(ctx) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
        item {
            Text("السلام عليكم", color = TextDim, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text("نور", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(18.dp))
        }
        item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1B2440), Color(0xFF101733))))
                    .padding(20.dp)
            ) {
                Column {
                    Text("الصلاة القادمة", color = TextDim, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(next.name, color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        Text(next.text(), color = TextMain, fontSize = 22.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    val h = mins / 60
                    val m = mins % 60
                    Text(
                        if (h > 0) "باقي $h ساعة و $m دقيقة" else "باقي $m دقيقة",
                        color = Mint, fontSize = 15.sp
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        item {
            Text("مواقيت اليوم", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
        }
        items(times) { p ->
            val isNext = p.name == next.name
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (isNext) Card2 else Color(0x11FFFFFF))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(p.name, color = if (isNext) Gold else TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text(p.text(), color = if (isNext) Gold else TextDim, fontSize = 17.sp)
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            Text("كمّل قراءتك", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            val s = surahs.firstOrNull { it.number == ls } ?: surahs.first()
            Card(
                colors = CardDefaults.cardColors(containerColor = Card2),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth().clickable { onContinue(s) }
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(s.name, color = Gold, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (lts == 0L) "ابدأ من أول المصحف" else "وقفت عند الآية ${la + 1}",
                        color = TextDim, fontSize = 14.sp
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun QuranListScreen(onOpen: (Surah) -> Unit) {
    val ctx = LocalContext.current
    val surahs = remember { QuranRepo.all(ctx) }
    var q by remember { mutableStateOf("") }
    val filtered = remember(q) {
        if (q.isBlank()) surahs else surahs.filter { it.name.contains(q) || it.english.contains(q, true) || it.number.toString() == q }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("القرآن الكريم", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card2).padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, null, tint = TextDim)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text("ابحث باسم السورة أو رقمها", color = TextDim, fontSize = 15.sp)
                    BasicTextField(
                        value = q, onValueChange = { q = it },
                        textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 16.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(filtered) { s ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color(0x0DFFFFFF)).clickable { onOpen(s) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Card2),
                        contentAlignment = Alignment.Center
                    ) { Text("${s.number}", color = Gold, fontSize = 13.sp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text("${s.ayahs.size} آية • ${if (s.type == "Medinan") "مدنية" else "مكية"}", color = TextDim, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronLeft, null, tint = TextDim)
                }
            }
        }
    }
}

@Composable
fun SurahScreen(surah: Surah, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val listState = rememberLazyListState()
    var playing by remember { mutableStateOf(false) }
    var currentAyah by remember { mutableIntStateOf(-1) }
    val player = remember { AyahPlayer(ctx) }
    val saved = remember { Progress.perSurah(ctx, surah.number) }
    var lastSaved by remember { mutableIntStateOf(saved) }

    DisposableEffect(Unit) {
        player.onAdvance = { s, a ->
            if (s == surah.number && a < surah.ayahs.size) {
                player.play(surah.number, a + 1)
                currentAyah = a + 1
            } else {
                playing = false
                currentAyah = -1
            }
        }
        onDispose { player.stop() }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .collect { idx ->
                val ayah = (idx - 1).coerceAtLeast(0)
                if (ayah != lastSaved) {
                    lastSaved = ayah
                    Progress.savePerSurah(ctx, surah.number, ayah)
                    Progress.save(ctx, surah.number, ayah)
                }
            }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { player.stop(); onBack() }) { Icon(Icons.Rounded.ArrowForward, null, tint = TextMain) }
            Column(Modifier.weight(1f)) {
                Text(surah.name, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("${surah.ayahs.size} آية", color = TextDim, fontSize = 12.sp)
            }
            IconButton(onClick = {
                if (playing) { player.stop(); playing = false; currentAyah = -1 }
                else {
                    val start = if (lastSaved > 0) lastSaved + 1 else 1
                    playing = true; currentAyah = start
                    player.play(surah.number, start)
                }
            }) {
                Icon(if (playing) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle, null, tint = Gold, modifier = Modifier.size(34.dp))
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), state = listState) {
            item {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF1B2440), Color(0xFF101733))))
                        .padding(20.dp), contentAlignment = Alignment.Center
                ) {
                    Text(surah.name, color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
            }
            items(surah.ayahs.size) { i ->
                val n = i + 1
                val isCurrent = n == currentAyah
                val read = Progress.isRead(ctx, surah.number, i)
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isCurrent) Color(0x33F4D06F) else if (read) Color(0x0DFFFFFF) else Color.Transparent)
                        .clickable {
                            Progress.savePerSurah(ctx, surah.number, i)
                            Progress.save(ctx, surah.number, i)
                            lastSaved = i
                        }
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(if (read) Mint else Card2),
                            contentAlignment = Alignment.Center
                        ) { Text("$n", color = if (read) Night else TextDim, fontSize = 12.sp) }
                        Spacer(Modifier.weight(1f))
                        Icon(
                            Icons.Rounded.PlayArrow, null, tint = TextDim,
                            modifier = Modifier.size(20.dp).clickable {
                                playing = true; currentAyah = n
                                player.play(surah.number, n)
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        surah.ayahs[i], color = TextMain, fontSize = 24.sp,
                        textAlign = TextAlign.Justify, lineHeight = 44.sp
                    )
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
}

@Composable
fun QiblaScreen(coords: Pair<Double, Double>) {
    val ctx = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    val bearing = remember(coords) { Qibla.bearing(coords.first, coords.second).toFloat() }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val r = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(r, e.values)
                val o = FloatArray(3)
                SensorManager.getOrientation(r, o)
                var deg = Math.toDegrees(o[0].toDouble()).toFloat()
                if (deg < 0) deg += 360f
                azimuth = deg
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    val needle = (bearing - azimuth + 360f) % 360f
    val angle by animateFloatAsState(targetValue = needle, label = "needle")
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(10.dp))
        Text("اتجاه القبلة", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("${bearing.toInt()}° من الشمال", color = TextDim, fontSize = 14.sp)
        Spacer(Modifier.height(30.dp))
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color(0x1AFFFFFF), radius = size.minDimension / 2)
                drawCircle(Card2, radius = size.minDimension / 2 - 12.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    val r1 = size.minDimension / 2 - 26.dp.toPx()
                    val r2 = size.minDimension / 2 - 14.dp.toPx()
                    val cx = center.x; val cy = center.y
                    drawLine(
                        color = Color(0x55FFFFFF),
                        start = Offset(cx + (r1 * kotlin.math.sin(a)).toFloat(), cy - (r1 * kotlin.math.cos(a)).toFloat()),
                        end = Offset(cx + (r2 * kotlin.math.sin(a)).toFloat(), cy - (r2 * kotlin.math.cos(a)).toFloat()),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
                    )
                }
            }
            Box(
                Modifier.fillMaxSize().rotate(angle), contentAlignment = Alignment.TopCenter
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val cx = center.x
                    drawLine(
                        color = Gold, start = Offset(cx, center.y),
                        end = Offset(cx, center.y - size.minDimension / 2 + 30.dp.toPx()),
                        strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round
                    )
                    drawCircle(Gold, radius = 14.dp.toPx(), center = Offset(cx, center.y - size.minDimension / 2 + 30.dp.toPx()))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🕋", fontSize = 44.sp)
                Text("الكعبة", color = TextDim, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(26.dp))
        Text("حرّك الموبايل براحة لحد ما السهم يبقى لفوق", color = TextDim, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun AdhkarScreen() {
    var open by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Text("الأذكار", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        LazyColumn {
            items(AdhkarData.groups.size) { gi ->
                val g = AdhkarData.groups[gi]
                val isOpen = gi == open
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp))
                        .background(Card2).clickable { open = if (isOpen) -1 else gi }.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.title, color = Gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Icon(if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = TextDim)
                    }
                    if (isOpen) {
                        Spacer(Modifier.height(10.dp))
                        g.items.forEach { d ->
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Text(d.text, color = TextMain, fontSize = 19.sp, lineHeight = 34.sp)
                                if (d.count.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(d.count, color = Mint, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun TasbihScreen() {
    val ctx = LocalContext.current
    var count by remember { mutableIntStateOf(0) }
    var target by remember { mutableIntStateOf(33) }
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Text("السبحة", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(30.dp))
        Box(
            Modifier.size(240.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF1E2A4A), Color(0xFF0E1426))))
                .clickable {
                    count++
                    if (count > target) count = 0
                    try {
                        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                        v.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
                    } catch (_: Exception) {}
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$count", color = Gold, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                Text("من $target", color = TextDim, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(26.dp))
        Row {
            listOf(33, 99, 100).forEach { t ->
                TextButton(onClick = { target = t; count = 0 }) {
                    Text("$t", color = if (target == t) Gold else TextDim, fontSize = 16.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("دوس على الدايرة كل ما تسبّح", color = TextDim, fontSize = 14.sp)
    }
}
