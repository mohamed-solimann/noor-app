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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NoorApp() }
    }
}

val QuranFont = FontFamily(Font(R.font.amiri_quran))

fun arabicNum(n: Int): String {
    val d = "٠١٢٣٤٥٦٧٨٩"
    return n.toString().map { d[it - '0'] }.joinToString("")
}

fun deviceLocation(ctx: Context): Pair<Double, Double> {
    return try {
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return 30.0444 to 31.2357
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        if (loc != null) loc.latitude to loc.longitude else 30.0444 to 31.2357
    } catch (e: Exception) { 30.0444 to 31.2357 }
}

@Composable
fun NoorApp() {
    val ctx = LocalContext.current
    var dark by remember { mutableStateOf(Prefs.dark(ctx)) }
    NoorTheme(darkTheme = dark) {
        var tab by remember { mutableIntStateOf(0) }
        var coords by remember { mutableStateOf(deviceLocation(ctx)) }
        val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            coords = deviceLocation(ctx)
        }
        LaunchedEffect(Unit) {
            val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (!ok) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        BackHandler(enabled = tab != 0) { tab = 0 }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp, shadowElevation = 12.dp) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                        val items = listOf(
                            Triple("الرئيسية", Icons.Rounded.Home, 0),
                            Triple("المصحف", Icons.Rounded.MenuBook, 1),
                            Triple("القبلة", Icons.Rounded.Explore, 2),
                            Triple("الأذكار", Icons.Rounded.AutoStories, 3),
                            Triple("السبحة", Icons.Rounded.Fingerprint, 4)
                        )
                        items.forEach { (label, icon, idx) ->
                            NavigationBarItem(
                                selected = tab == idx,
                                onClick = { tab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (tab) {
                    0 -> HomeScreen(coords, dark, onToggleDark = { dark = it; Prefs.setDark(ctx, it) }, onOpenMushaf = { tab = 1 })
                    1 -> MushafScreen()
                    2 -> QiblaScreen(coords)
                    3 -> AdhkarScreen()
                    else -> TasbihScreen()
                }
            }
        }
    }
}

@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.padding(22.dp), content = content)
    }
}

@Composable
fun HomeScreen(coords: Pair<Double, Double>, dark: Boolean, onToggleDark: (Boolean) -> Unit, onOpenMushaf: () -> Unit) {
    val ctx = LocalContext.current
    val cal = remember { Calendar.getInstance() }
    val times = remember(coords) { PrayerCalc.times(cal, coords.first, coords.second) }
    val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val nextPair = PrayerCalc.next(times, nowMin)
    val next = nextPair.first
    val mins = nextPair.second
    val page = remember { Progress.lastPage(ctx) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("أهلاً بك", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                    Text("نور", color = MaterialTheme.colorScheme.onBackground, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                }
                IconButton(onClick = { onToggleDark(!dark) }) {
                    Icon(
                        if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = "الوضع",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        item {
            HeroCard {
                Text("الصلاة القادمة", color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f), fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(next.name, color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.width(12.dp))
                    Text(next.text(), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                val h = mins / 60
                val m = mins % 60
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                    Text(
                        if (h > 0) "باقي $h ساعة و $m دقيقة" else "باقي $m دقيقة",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }
        item {
            Text("مواقيت اليوم", color = MaterialTheme.colorScheme.onBackground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
        }
        items(times) { p ->
            val isNext = p.name == next.name
            Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                shape = RoundedCornerShape(22.dp),
                color = if (isNext) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        p.name,
                        color = if (isNext) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        p.text(),
                        color = if (isNext) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 17.sp
                    )
                }
            }
        }
        item {
            Spacer(Modifier.height(22.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onOpenMushaf() },
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("كمّل قراءتك", color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (Progress.hasStarted(ctx)) "وقفت عند صفحة ${arabicNum(page)}" else "ابدأ من أول المصحف",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp
                        )
                    }
                    Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun MushafScreen() {
    val ctx = LocalContext.current
    val pages = remember { QuranRepo.pages(ctx) }
    val start = remember { (Progress.lastPage(ctx) - 1).coerceIn(0, pages.size - 1) }
    val pagerState = rememberPagerState(initialPage = start) { pages.size }
    var playing by remember { mutableStateOf(false) }
    var showJump by remember { mutableStateOf(false) }
    var jumpText by remember { mutableStateOf("") }
    val player = remember { AyahPlayer(ctx) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        Progress.savePage(ctx, pagerState.currentPage + 1)
    }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("المصحف", color = MaterialTheme.colorScheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showJump = true }) { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = {
                    val page = pages[pagerState.currentPage]
                    if (playing) { player.stop(); playing = false }
                    else {
                        val first = QuranRepo.pageAyahs(ctx, page).firstOrNull()
                        if (first != null) {
                            playing = true
                            player.onAdvance = { s, a ->
                                val list = QuranRepo.pageAyahs(ctx, page)
                                val idx = list.indexOfFirst { it.first == s && it.second == a }
                                if (idx >= 0 && idx + 1 < list.size) player.play(list[idx + 1].first, list[idx + 1].second + 1)
                                else { playing = false }
                            }
                            player.play(first.first, first.second + 1)
                        }
                    }
                }) {
                    Icon(
                        if (playing) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle,
                        null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                pageSpacing = 12.dp
            ) { index ->
                MushafPage(pages[index])
            }
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pages.size - 1)) } }) {
                        Text("السابق", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "صفحة ${arabicNum(pagerState.currentPage + 1)} من ٦٠٤",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } }) {
                        Text("التالي", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (showJump) {
            AlertDialog(
                onDismissRequest = { showJump = false },
                title = { Text("اذهب إلى صفحة") },
                text = {
                    OutlinedTextField(
                        value = jumpText,
                        onValueChange = { jumpText = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("رقم الصفحة (١ - ٦٠٤)") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val n = jumpText.toIntOrNull()
                        if (n != null && n in 1..pages.size) scope.launch { pagerState.scrollToPage(n - 1) }
                        showJump = false
                    }) { Text("اذهب") }
                },
                dismissButton = { TextButton(onClick = { showJump = false }) { Text("إلغاء") } }
            )
        }
    }
}

@Composable
fun MushafPage(page: Page) {
    val ctx = LocalContext.current
    val ayahs = remember(page.number) { QuranRepo.pageAyahs(ctx, page) }
    val surahs = remember { QuranRepo.all(ctx) }
    val startsSurah = page.ayah == 1
    val surahName = surahs.getOrNull(page.surah - 1)?.name ?: ""

    Surface(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
            if (startsSurah) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        surahName,
                        modifier = Modifier.padding(vertical = 8.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (page.surah != 1 && page.surah != 9) {
                    Text(
                        "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        fontFamily = QuranFont,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 22.sp
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
            val body = buildString {
                ayahs.forEach { item ->
                    append(item.third.trim())
                    append(" ﴿")
                    append(arabicNum(item.second + 1))
                    append("﴾ ")
                }
            }
            Text(
                body,
                fontFamily = QuranFont,
                fontSize = 23.sp,
                lineHeight = 44.sp,
                textAlign = TextAlign.Justify,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                arabicNum(page.number),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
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
    val cSurfaceVar = MaterialTheme.colorScheme.surfaceVariant
    val cPrimary = MaterialTheme.colorScheme.primary
    val cSecondary = MaterialTheme.colorScheme.secondary
    val cOnSurfaceVar = MaterialTheme.colorScheme.onSurfaceVariant
    val needle = (bearing - azimuth + 360f) % 360f
    val angle by animateFloatAsState(targetValue = needle, animationSpec = spring(), label = "needle")
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        Text("اتجاه القبلة", color = MaterialTheme.colorScheme.onBackground, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(4.dp))
        Text("${bearing.toInt()}° من الشمال", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        Spacer(Modifier.height(28.dp))
        Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(cSurfaceVar.copy(alpha = 0.6f), radius = size.minDimension / 2)
                drawCircle(cPrimary.copy(alpha = 0.25f), radius = size.minDimension / 2 - 14.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    val r1 = size.minDimension / 2 - 30.dp.toPx()
                    val r2 = size.minDimension / 2 - 18.dp.toPx()
                    val cx = center.x
                    val cy = center.y
                    drawLine(
                        color = cOnSurfaceVar.copy(alpha = 0.35f),
                        start = Offset(cx + (r1 * kotlin.math.sin(a)).toFloat(), cy - (r1 * kotlin.math.cos(a)).toFloat()),
                        end = Offset(cx + (r2 * kotlin.math.sin(a)).toFloat(), cy - (r2 * kotlin.math.cos(a)).toFloat()),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
                    )
                }
            }
            Box(Modifier.fillMaxSize().rotate(angle), contentAlignment = Alignment.TopCenter) {
                Canvas(Modifier.fillMaxSize()) {
                    val cx = center.x
                    drawLine(
                        color = cPrimary,
                        start = Offset(cx, center.y),
                        end = Offset(cx, center.y - size.minDimension / 2 + 34.dp.toPx()),
                        strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round
                    )
                    drawCircle(cSecondary, radius = 15.dp.toPx(), center = Offset(cx, center.y - size.minDimension / 2 + 34.dp.toPx()))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🕋", fontSize = 46.sp)
                Text("الكعبة", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(26.dp))
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Text(
                "حرّك الموبايل براحة لحد ما السهم يبقى لفوق",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
fun AdhkarScreen() {
    var open by remember { mutableIntStateOf(0) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
        item {
            Text("الأذكار", color = MaterialTheme.colorScheme.onBackground, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(12.dp))
        }
        items(AdhkarData.groups.size) { gi ->
            val g = AdhkarData.groups[gi]
            val isOpen = gi == open
            Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { open = if (isOpen) -1 else gi },
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Icon(
                            if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            null, tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AnimatedVisibility(visible = isOpen) {
                        Column {
                            Spacer(Modifier.height(10.dp))
                            g.items.forEach { d ->
                                Column(Modifier.padding(vertical = 8.dp)) {
                                    Text(d.text, color = MaterialTheme.colorScheme.onSurface, fontSize = 19.sp, lineHeight = 34.sp)
                                    if (d.count.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(d.count, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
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
        Spacer(Modifier.height(12.dp))
        Text("السبحة", color = MaterialTheme.colorScheme.onBackground, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.size(250.dp).clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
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
                Text("$count", color = MaterialTheme.colorScheme.primary, fontSize = 68.sp, fontWeight = FontWeight.ExtraBold)
                Text("من $target", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
        Row {
            listOf(33, 99, 100).forEach { t ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (target == t) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.padding(horizontal = 6.dp).clickable { target = t; count = 0 }
                ) {
                    Text(
                        "$t",
                        color = if (target == t) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("دوس على الدايرة كل ما تسبّح", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}
