package com.soliman.noor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NoorApp() }
    }
}

val QuranFont = FontFamily(Font(R.font.amiri_quran))

/** A mushaf page only counts as read after this long in front of him, without interruption. */
private const val PAGE_READ_MILLIS = 40_000L

fun arabicNum(n: Int): String {
    val d = "٠١٢٣٤٥٦٧٨٩"
    return n.toString().map { d[it - '0'] }.joinToString("")
}

/** The Activity behind a Context, so reading-only mode can hide the system bars too. */
fun Context.findActivity(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        val next = c.baseContext
        if (next === c) return null
        c = next
    }
    return null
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
        // Set by the mushaf reader while it is in reading-only mode, so the app's bottom bar
        // gets out of the way and the page has the whole screen.
        var mushafOnly by remember { mutableStateOf(false) }
        // Same idea for the library reader: while it is in reading-only mode the bottom bar goes.
        var libraryOnly by remember { mutableStateOf(false) }
        var coords by remember { mutableStateOf(deviceLocation(ctx)) }
        val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            coords = deviceLocation(ctx)
        }
        LaunchedEffect(Unit) {
            val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val notifOk = android.os.Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!ok || !notifOk) {
                val ask = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                if (android.os.Build.VERSION.SDK_INT >= 33) ask.add(Manifest.permission.POST_NOTIFICATIONS)
                permLauncher.launch(ask.toTypedArray())
            }
            // The adhan and its ten-minute warning live on alarms, so they are booked the moment the
            // app opens and re-booked on every fire, reboot and time change after that.
            Adhan.ensureChannels(ctx)
            Adhan.schedule(ctx)
            // The «صلِّ على محمد» reminder keeps one alarm of its own; opening the app re-arms it
            // from now, so a phone that was off for a while comes back to one reminder, not a pile.
            SalatReminder.ensureChannel(ctx)
            if (SalatReminder.enabled(ctx)) SalatReminder.schedule(ctx)
        }
        // التقويم والتقارير open over the whole app, from صفحة المزيد or from the header itself.
        var overlay by remember { mutableStateOf<Overlay?>(null) }
        // The age question, asked once over everything on the first run. Nothing but the online
        // tasmee path waits on the answer: the rest of the app opens either way, answered or not.
        var askAge by remember { mutableStateOf(!Prefs.ageAsked(ctx)) }
        BackHandler(enabled = tab != 0 || overlay != null) {
            if (overlay != null) overlay = null else tab = 0
        }

        Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                // The bar floats over the page, so every page keeps this much room under it.
                val barShown = !(tab == 1 && mushafOnly) && !(tab == 4 && libraryOnly)
                Box(Modifier.fillMaxSize().padding(bottom = if (barShown) NavBarRoom else 0.dp)) {
                    when (tab) {
                        0 -> HomeScreen(
                            coords,
                            onOpenMushaf = { tab = 1 },
                            onOpenCalendar = { overlay = Overlay.CalendarPage },
                            onOpenReports = { overlay = Overlay.ReportsPage }
                        )
                        1 -> MushafScreen(onImmersiveChange = { mushafOnly = it })
                        2 -> QiblaScreen(coords)
                        3 -> AdhkarScreen()
                        4 -> LibraryTab(
                            onImmersiveChange = { libraryOnly = it },
                            onOpenProphets = { overlay = Overlay.ProphetsPage }
                        )
                        else -> MoreScreen(
                            onOpenSettings = { overlay = Overlay.SettingsPage },
                            onOpenLibrary = { tab = 4 },
                            onOpenCalendar = { overlay = Overlay.CalendarPage },
                            onOpenReports = { overlay = Overlay.ReportsPage }
                        )
                    }
                }
                if (barShown) {
                    Box(
                        Modifier.align(Alignment.BottomCenter)
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 10.dp)
                    ) {
                        FloatingNavBar(tab) { tab = it }
                    }
                }
                val page = overlay
                if (page != null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        when (page) {
                            Overlay.CalendarPage -> HijriCalendarScreen(onBack = { overlay = null })
                            Overlay.ReportsPage -> ReportsScreen(onBack = { overlay = null })
                            Overlay.ProphetsPage -> ProphetStoriesScreen(onBack = { overlay = null })
                            Overlay.SettingsPage -> AppSettingsScreen(
                                dark = dark,
                                onToggleDark = { dark = it; Prefs.setDark(ctx, it) },
                                onBack = { overlay = null },
                                onOpenAbout = { overlay = Overlay.AboutPage },
                                onOpenLicenses = { overlay = Overlay.LicensesPage }
                            )
                            Overlay.AboutPage -> AboutScreen(onBack = { overlay = Overlay.SettingsPage })
                            Overlay.LicensesPage -> LicensesScreen(onBack = { overlay = Overlay.SettingsPage })
                        }
                    }
                }
                if (askAge) {
                    AgeScreen { band ->
                        if (band != null) Prefs.setAgeBand(ctx, band)
                        Prefs.setAgeAsked(ctx, true)
                        askAge = false
                    }
                }
            }
        }
    }
}

/**
 * The last seven days, and a way further back than that. Tapping a day opens it for logging, which
 * is what he asked for: a day he forgot to record is still a day he prayed, and the log should be
 * able to say so afterwards. The dots are that day's five prayers, so the strip reads at a glance.
 */
@Composable
fun DayStrip(
    ctx: Context,
    today: String = Tracker.dayKey(Calendar.getInstance()),
    selected: String = today,
    weekOffset: Int = 0,
    onSelect: ((String) -> Unit)? = null,
    onWeek: ((Int) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        // One height for the whole row and one weight per chip: all seven are the same box, so
        // selecting a day changes its fill and nothing moves or resizes.
        Row(
            Modifier.fillMaxWidth().height(66.dp).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (idx in 0 until 7) {
                val back = (6 - idx) + 7 * weekOffset
                val c = Calendar.getInstance()
                c.add(Calendar.DAY_OF_MONTH, -back)
                val key = Tracker.dayKey(c)
                val done = Tracker.dayDone(ctx, key)
                val isToday = key == today
                val isSelected = key == selected
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight()
                        .clickable(enabled = onSelect != null) { onSelect?.invoke(key) },
                    shape = RoundedCornerShape(18.dp),
                    color = when {
                        isToday -> colors.primary
                        isSelected -> colors.primaryContainer
                        else -> colors.surface
                    },
                    tonalElevation = 0.dp
                ) {
                    // The dots are pinned to the bottom of the chip and the name and number are
                    // centred in the room above them, so a font that measures taller than its size
                    // cannot push the dots out of the box and clip them, which is what happened
                    // when the chip got a fixed height.
                    Box(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().padding(top = 3.dp, bottom = 13.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                ArabicDate.shortDay(-back),
                                color = if (isToday) colors.onPrimary else colors.onSurfaceVariant,
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                arabicNum(c.get(Calendar.DAY_OF_MONTH)),
                                color = if (isToday) colors.onPrimary
                                else if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                                fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            repeat(5) { k ->
                                Box(
                                    Modifier.size(4.dp).clip(CircleShape)
                                        .background(
                                            if (k < done) (if (isToday) colors.onPrimary else colors.primary)
                                            else (if (isToday) colors.onPrimary.copy(alpha = 0.35f) else colors.surfaceVariant)
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
        // He did not want the way back on screen while he is on today: it appears only once he has
        // opened a past day, and disappears again the moment he returns to today.
        if (onWeek != null && (selected != today || weekOffset > 0)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (selected != today) {
                    TextButton(onClick = { onWeek(weekOffset + 1) }) {
                        Text("أقدم", color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (weekOffset > 0) {
                    TextButton(onClick = { onWeek(weekOffset - 1) }) {
                        Text("أحدث", color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { onWeek(0) }) {
                        Text("النهارده", color = colors.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** One width for both stat cards in the اليوم header, so the pair is symmetrical. */
private val HeaderStatWidth = 54.dp

/** A single header stat, small enough to stay out of the date's way. The pair are the same size
 *  because they share [HeaderStatWidth] and the row's height, and each one centres its own two
 *  lines, so the value and the label sit on the same lines across the two cards. */
@Composable
private fun HeaderStat(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(16.dp), color = Color.White.copy(alpha = 0.15f), modifier = modifier) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false
            )
            Text(
                label, color = Color.White.copy(alpha = 0.7f), fontSize = 8.5.sp,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
fun HomeScreen(
    coords: Pair<Double, Double>,
    onOpenMushaf: () -> Unit,
    onOpenCalendar: () -> Unit = {},
    onOpenReports: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val cal = remember { Calendar.getInstance() }
    val cityIdx = Prefs.city(ctx)
    val methodIdx = Prefs.method(ctx)
    val loc = remember(cityIdx, coords) { PrayerConfig.resolve(ctx, coords) }
    val method = remember(methodIdx) { PrayerConfig.method(ctx) }
    val cityName = PrayerConfig.cities.getOrNull(cityIdx)?.name ?: "موقعي الحالي"
    val times = remember(loc, method) { PrayerCalc.times(cal, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes) }
    val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val nextPair = PrayerCalc.next(times, nowMin)
    val next = nextPair.first
    val mins = nextPair.second
    val today = Tracker.dayKey(cal)
    var refresh by remember { mutableIntStateOf(0) }
    // A log made from the home-screen widget bumps this, so the day re-reads without a restart.
    val dataV = DataSignal.version
    val points = remember(refresh, dataV) { Tracker.totalPoints(ctx) }
    val streak = remember(refresh, dataV) { Tracker.streak(ctx) }
    // The day the list below is about. It starts on today and moves when he taps the strip, so a
    // day he forgot to record can be opened and filled in afterwards.
    var selected by remember { mutableStateOf(today) }
    var weekOffset by remember { mutableIntStateOf(0) }
    val doneSelected = remember(refresh, dataV, selected) { Tracker.dayDone(ctx, selected) }
    var editing by remember { mutableStateOf<String?>(null) }
    // Which half of the screen is open: 0 is «الفرائض», the day and the five prayers; 1 is
    // «العبادة», which waits for the content he is preparing.
    var tab by remember { mutableIntStateOf(0) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(30.dp),
                color = Color.Transparent
            ) {
                Box(
                    Modifier.background(
                        Brush.linearGradient(listOf(GreenDeep, Green, Color(0xFF3E8563)))
                    ).padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                // The stat pair takes room from the date, so on a narrow phone the date
                                // drops a size instead of wrapping: one line always, never two, so the
                                // header keeps its height whatever the cards measure.
                                BoxWithConstraints {
                                    val dateSize = when {
                                        maxWidth < 150.dp -> 16.sp
                                        maxWidth < 190.dp -> 19.sp
                                        else -> 22.sp
                                    }
                                    Text(
                                        ArabicDate.today(), color = Color.White,
                                        fontSize = dateSize, fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Clip
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                // The Hijri date opens the calendar.
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onOpenCalendar() },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(Hijri.today(), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Rounded.CalendarMonth, contentDescription = "التقويم",
                                        tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(13.dp)
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Place, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(13.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(cityName, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                                }
                            }
                            // The two header stats read as one pair: same width, same height, one even gap.
                            // No icon: the pair stays compact and each card centres its value over its label.
                            Row(
                                Modifier.height(IntrinsicSize.Min).clickable { onOpenReports() },
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HeaderStat(
                                    value = arabicNum(streak),
                                    label = "أيام متتالية",
                                    modifier = Modifier.width(HeaderStatWidth).fillMaxHeight()
                                )
                                HeaderStat(
                                    value = arabicNum(points),
                                    label = "نقطة",
                                    modifier = Modifier.width(HeaderStatWidth).fillMaxHeight()
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("الصلاة القادمة", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(next.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.weight(1f))
                            Text(next.text(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light)
                        }
                        Spacer(Modifier.height(2.dp))
                        val h = mins / 60
                        val m = mins % 60
                        Text(
                            if (h > 0) "باقي $h ساعة و $m دقيقة" else "باقي $m دقيقة",
                            color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        // All the day's times live in one rounded panel, so they read as a single block
                        // instead of columns floating on the header. Every column takes an equal share
                        // of the width, which keeps the six of them evenly spaced on a narrow phone.
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
                                // One line for the day instead of a dot under each prayer: the part
                                // that has gone is solid, the stretch still to come is faded and
                                // broken up, and the sun or the moon sits at this minute.
                                PrayerTrack(times, nowMin, Modifier.padding(horizontal = 6.dp))
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    times.forEach { p ->
                                        val isNext = p.name == next.name
                                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                p.name, color = Color.White.copy(alpha = if (isNext) 1f else 0.75f),
                                                fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip
                                            )
                                            Text(
                                                p.text(), color = Color.White.copy(alpha = if (isNext) 1f else 0.6f),
                                                fontSize = 10.sp, maxLines = 1, softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val lv = Tracker.level(points)
                        val prog = Tracker.levelProgress(points)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("المستوى ${arabicNum(lv)} · ${Tracker.levelName(lv)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            Text("باقي ${arabicNum(prog.second - prog.first)} نقطة", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.2f))
                        ) {
                            Box(
                                Modifier.fillMaxWidth(prog.first.toFloat() / prog.second.toFloat()).height(8.dp)
                                    .clip(RoundedCornerShape(50)).background(Color(0xFF9FD9B6))
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            HomeTabs(tab) { tab = it }
            Spacer(Modifier.height(16.dp))
        }
        if (tab == 0) {
            item {
                DayStrip(
                    ctx = ctx,
                    today = today,
                    selected = selected,
                    weekOffset = weekOffset,
                    onSelect = { selected = it },
                    onWeek = { weekOffset = it }
                )
                Spacer(Modifier.height(18.dp))
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الصلوات المفروضة", color = MaterialTheme.colorScheme.onBackground, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${arabicNum(doneSelected)}/٥", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                if (selected != today) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "بتسجّل يوم ${ArabicDate.full(selected)}",
                            color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { selected = today; weekOffset = 0 }) {
                            Text("النهارده", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            items(Tracker.PRAYERS) { entry ->
                val key = entry.first
                val label = entry.second
                val state = Tracker.get(ctx, selected, key)
                // A past day's times are not stored, and today's would be a small lie next to it.
                val time = if (selected == today) times.firstOrNull { it.name == label }?.text() ?: "" else ""
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { editing = key },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape)
                                .background(if (state > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (state > 0) Icons.Rounded.Check else Icons.Rounded.Schedule,
                                null,
                                tint = if (state > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(time, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                        if (state > 0) {
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(
                                    Tracker.STATES.first { it.first == state }.second,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("+${arabicNum(Tracker.pointsFor(state))}", color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("سجّل", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            item {
                WorshipEmpty()
                Spacer(Modifier.height(20.dp))
            }
        }
        item {
            Spacer(Modifier.height(18.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onOpenMushaf() },
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("كمّل قراءتك", color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (Progress.hasStarted(ctx)) "وقفت عند صفحة ${arabicNum(Progress.lastPage(ctx))}" else "ابدأ من أول المصحف",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp
                        )
                    }
                    Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    val editingKey = editing
    if (editingKey != null) {
        val label = Tracker.PRAYERS.first { it.first == editingKey }.second
        val past = selected != today
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (past) "سجّل صلاة $label · ${ArabicDate.full(selected)}" else "سجّل صلاة $label") },
            text = {
                Column {
                    if (past) {
                        Text(
                            "اليوم ده فات. اللي هتسجله بيتحسب في النقط والأيام المتتالية زي أي يوم تاني.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Tracker.STATES.forEach { (st, name) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                Tracker.log(ctx, selected, editingKey, st)
                                editing = null
                                refresh++
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(name, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                            Spacer(Modifier.weight(1f))
                            if (st > 0) Text("+${arabicNum(Tracker.pointsFor(st))}", color = MaterialTheme.colorScheme.secondary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (Tracker.get(ctx, selected, editingKey) == st) {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editing = null }) { Text("تم") } }
        )
    }
}

@Composable
fun SettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun MoreScreen(
    onOpenSettings: () -> Unit,
    onOpenLibrary: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenReports: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val dataV = DataSignal.version
    val points = remember(dataV) { Tracker.totalPoints(ctx) }
    val streak = remember(dataV) { Tracker.streak(ctx) }
    val week = remember(dataV) { Tracker.weekCount(ctx) }
    val month = remember(dataV) { Tracker.monthPoints(ctx) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
        item {
            Text("إحصائياتك", color = MaterialTheme.colorScheme.onBackground, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(12.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("السلسلة", arabicNum(streak), "يوم", Modifier.weight(1f))
                StatCard("النقاط", arabicNum(points), "نقطة", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("هذا الأسبوع", arabicNum(week), "صلاة", Modifier.weight(1f))
                StatCard("آخر ٣٠ يوم", arabicNum(month), "نقطة", Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            DayStrip(ctx)
            Spacer(Modifier.height(18.dp))
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickEntry(
                    title = "التقويم الهجري",
                    subtitle = "الشهور والمناسبات",
                    icon = Icons.Rounded.CalendarMonth,
                    onClick = onOpenCalendar,
                    modifier = Modifier.weight(1f)
                )
                QuickEntry(
                    title = "التقارير",
                    subtitle = "أداؤك بالأرقام",
                    icon = Icons.Rounded.Insights,
                    onClick = onOpenReports,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        item {
            LibraryEntry(onOpen = onOpenLibrary)
            Spacer(Modifier.height(20.dp))
            Text("السبحة", color = MaterialTheme.colorScheme.onBackground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
        }
        item { TasbihCard() }
        item {
            Spacer(Modifier.height(14.dp))
            SettingsEntry(onClick = onOpenSettings)
        }
    }
}

@Composable
fun StatCard(title: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(4.dp))
                Text(unit, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun TasbihCard() {
    val ctx = LocalContext.current
    var count by remember { mutableIntStateOf(0) }
    var target by remember { mutableIntStateOf(33) }
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(180.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surface)))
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
                    Text(arabicNum(count), color = MaterialTheme.colorScheme.primary, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold)
                    Text("من ${arabicNum(target)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row {
                listOf(33, 99, 100).forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (target == t) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(horizontal = 5.dp).clickable { target = t; count = 0 }
                    ) {
                        Text(
                            arabicNum(t),
                            color = if (target == t) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * The mushaf's front page: where he left off, the tasmee door, how far through the book he is,
 * and the surahs. «كمّل من حيث وقفت» holds the top of the screen; as he scrolls, «تقدّمك في
 * المصحف» goes up under «تسميع», then «تسميع» goes up under «كمّل من حيث وقفت», and the surah
 * names get the room to be picked from.
 */
/** The «تسميع» card's list key, so its own position is read rather than a guessed index. */
private const val TASMEE_KEY = "mushaf-tasmee"

@Composable
fun MushafIndex(onContinue: (Int) -> Unit, onPick: (Int) -> Unit, onTasmee: () -> Unit) {
    val ctx = LocalContext.current
    val surahs = remember { QuranRepo.all(ctx) }
    val pages = remember { QuranRepo.pages(ctx) }
    val last = remember { Progress.lastPage(ctx) }
    var bmVersion by remember { mutableIntStateOf(0) }
    val bookmarks = remember(bmVersion) { Bookmarks.all(ctx) }
    fun surahNameOfPage(p: Int): String {
        val pg = pages.getOrNull(p - 1) ?: return ""
        return surahs.getOrNull(pg.surah - 1)?.name ?: ""
    }
    var q by remember { mutableStateOf("") }
    val filtered = remember(surahs, q) { SurahSearch.filter(surahs, q) }
    val readPages = remember { Progress.pagesRead(ctx) }

    // The list is: the title, «كمّل من حيث وقفت» pinned at the top, «تسميع» hanging under it, then
    // the progress card and the surahs. «تسميع» holds its place while the progress card slides up
    // past it, then it goes up under «كمّل» too and the surah names have the screen.
    //
    // The hold is a drawing offset, not a height: the pinned card never changes size, so the list
    // under it is never pushed around mid-scroll. Animating a height here made the search box and
    // the first surah row jump on every frame, because the collapse moved the very thing that
    // decided when to collapse.
    val listState = rememberLazyListState()
    var headerH by remember { mutableIntStateOf(0) }
    var tasmeeH by remember { mutableIntStateOf(0) }
    val tasmeeGapPx = with(LocalDensity.current) { 12.dp.toPx() }
    // Found by key, never by index: the pinned card above it is itself an item, and an index that
    // is off by one pushes «تسميع» down over the card below it even before he has scrolled at all.
    val tasmeeHold by remember {
        derivedStateOf {
            val card = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == TASMEE_KEY }
            val pinnedAt = headerH + tasmeeGapPx
            val dy = if (card == null) 0f else (pinnedAt - card.offset).coerceAtLeast(0f)
            dy.coerceIn(0f, tasmeeH.toFloat())
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        item {
            Column {
                Spacer(Modifier.height(12.dp))
                Text(
                    "المصحف الشريف", color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 24.sp, fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(10.dp))
            }
        }
        stickyHeader {
            Column(
                Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .zIndex(2f)
                    .onSizeChanged { headerH = it.height }
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { onContinue(last - 1) },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "كمّل من حيث وقفت", color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 17.sp, fontWeight = FontWeight.Bold
                            )
                            Text(
                                "صفحة ${arabicNum(last)}",
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                fontSize = 13.sp
                            )
                        }
                        Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        // تسميع: he recites and the page follows him, word by word. It hangs under the pinned card
        // while the progress card goes up past it, then follows it up and out.
        item(key = TASMEE_KEY) {
            Column(
                Modifier.fillMaxWidth()
                    .zIndex(1f)
                    .onSizeChanged { tasmeeH = it.height }
                    .graphicsLayer { translationY = tasmeeHold }
            ) {
                Spacer(Modifier.height(12.dp))
                // Its own shadow, so the card it is covering stays visibly behind it: without an
                // edge the two white cards met flush and read as one card with a stray progress bar.
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { onTasmee() },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Mic, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "تسميع", color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold
                            )
                            Text(
                                "اقرا والكلمات تظهر واحدة واحدة، والغلط يتلوّن أحمر",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                            )
                        }
                        Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // How much of the whole mushaf he has read: every page that stayed on screen counts once,
        // so the number only grows and a page he revisits is never counted twice.
        item {
            Column {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.MenuBook, null, tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "تقدّمك في المصحف", color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${arabicNum(readPages * 100 / TOTAL_PAGES)}٪",
                                color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                Modifier.fillMaxWidth((readPages.toFloat() / TOTAL_PAGES).coerceIn(0f, 1f))
                                    .height(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Text(
                                "قرأت ${arabicNum(readPages)} من ٦٠٤ صفحة",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "فاضل ${arabicNum(TOTAL_PAGES - readPages)} صفحة",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
        if (bookmarks.isNotEmpty()) item {
            Column {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Bookmarks, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "العلامات (${arabicNum(bookmarks.size)})",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                    bookmarks.forEach { b ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .clickable { onContinue(b.page - 1) }.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (b.isAyah) "آية ${arabicNum(b.ayah)} • صفحة ${arabicNum(b.page)}" else "صفحة ${arabicNum(b.page)}",
                                color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                surahs.getOrNull((if (b.isAyah) b.surah else (pages.getOrNull(b.page - 1)?.surah ?: 1)) - 1)?.name ?: "",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                            )
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { Bookmarks.remove(ctx, b); bmVersion++ }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Rounded.DeleteOutline, contentDescription = "حذف العلامة",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Column {
                Spacer(Modifier.height(16.dp))
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = q,
                            onValueChange = { q = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontFamily = Cairo
                            ),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (q.isEmpty()) Text("ابحث باسم السورة أو رقمها", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                                inner()
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (filtered.isEmpty()) item {
            Text(
                "مفيش سورة بالاسم ده", color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp), fontSize = 14.sp
            )
        }
        items(filtered) { s ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                    .clickable { onPick(s.number) }.padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Text(arabicNum(s.number), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("${arabicNum(s.ayahs.size)} آية • ${if (s.type == "Medinan") "مدنية" else "مكية"}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun MushafScreen(onImmersiveChange: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    val pages = remember { QuranRepo.pages(ctx) }
    val surahs = remember { QuranRepo.all(ctx) }
    var inReader by remember { mutableStateOf(false) }
    var inTasmee by remember { mutableStateOf(false) }
    var pendingPage by remember { mutableStateOf<Int?>(null) }
    val pagerState = rememberPagerState(initialPage = (Progress.lastPage(ctx) - 1).coerceIn(0, pages.size - 1)) { pages.size }
    var playing by remember { mutableStateOf(false) }
    // Paused in the middle of an ayah: the panel stays, and play picks it up where it stopped.
    var paused by remember { mutableStateOf(false) }
    // The panel's own controls: the ayah on repeat, and the player's volume, which is its own
    // and not the phone's media volume.
    var repeatAyah by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(1f) }
    var posMs by remember { mutableIntStateOf(0) }
    var durMs by remember { mutableIntStateOf(0) }
    // The ayah that is being recited right now, so the screen can show it.
    var nowPlaying by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showJump by remember { mutableStateOf(false) }
    var showReciters by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var jumpText by remember { mutableStateOf("") }
    var reciter by remember { mutableStateOf(Reciters.byId(Prefs.reciter(ctx))) }
    var todayPages by remember { mutableIntStateOf(0) }
    val wirdTarget = remember { Prefs.wirdTarget(ctx).coerceAtLeast(1) }
    val imageMode = remember { Prefs.mushafImages(ctx) }
    // One zoom level for the whole mushaf, remembered across pages and restarts.
    var zoom by remember { mutableFloatStateOf(Prefs.mushafZoom(ctx)) }
    // Reading-only mode (only the page on screen) and the bookmark list, both remembered.
    var immersive by remember { mutableStateOf(Prefs.mushafImmersive(ctx)) }
    var showBookmarks by remember { mutableStateOf(false) }
    var bmVersion by remember { mutableIntStateOf(0) }
    val bookmarkList = remember(bmVersion) { Bookmarks.all(ctx) }
    // The ayat he marked, so the page can draw a highlight over them wherever they sit.
    val bookmarkedAyahs = bookmarkList.filter { it.isAyah }
    // The daily wird is his to close: reaching the target asks him, and only his own yes
    // marks the day done. "Not yet" leaves it open and the counter keeps going.
    var wirdDone by remember { mutableStateOf(Progress.wirdConfirmed(ctx)) }
    var showWirdAsk by remember { mutableStateOf(false) }
    val darkTheme = remember { Prefs.dark(ctx) }
    val player = remember { AyahPlayer(ctx) }
    val scope = rememberCoroutineScope()
    // The ayah he tapped on the page (or chose from the list), shown in a small card,
    // and the page it belongs to, so turning the page puts the card away.
    var sel by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var selPage by remember { mutableIntStateOf(0) }

    LaunchedEffect(reciter) { player.reciter = reciter }

    LaunchedEffect(pagerState.currentPage) {
        if (sel != null && selPage != pagerState.currentPage + 1) sel = null
    }

    // The ayah rectangles are read once, off the main thread, so the first tap is instant.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { AyahBoxes.prepare(ctx) } }

    // The page turns itself to follow the reciter: each ayah is one file, so when the player moves
    // on to an ayah that sits on another page, that page comes into view with the wash on it.
    LaunchedEffect(nowPlaying, inReader) {
        val np = nowPlaying ?: return@LaunchedEffect
        if (!inReader) return@LaunchedEffect
        val page = withContext(Dispatchers.IO) { QuranRepo.pageOfAyah(ctx, np.first, np.second) }
        val target = (page - 1).coerceIn(0, pages.size - 1)
        if (target != pagerState.currentPage) pagerState.animateScrollToPage(target)
    }

    // Plays one ayah and keeps going through the ayat after it, across pages and surahs,
    // until the end of the Qur'an or until he stops.
    fun playFrom(surah: Int, ayah: Int) {
        playing = true
        paused = false
        nowPlaying = surah to ayah
        posMs = 0
        durMs = 0
        player.repeat = repeatAyah
        player.volume = volume
        player.onAdvance = { s, a ->
            val next = QuranRepo.nextAyah(ctx, s, a)
            if (next != null) playFrom(next.first, next.second)
            else { playing = false; paused = false; nowPlaying = null }
        }
        player.play(surah, ayah)
    }

    // The panel's clock, so the bar and the time follow the recitation while it runs.
    LaunchedEffect(playing, paused, nowPlaying) {
        while (playing && !paused) {
            posMs = player.positionMs()
            durMs = player.durationMs()
            delay(400)
        }
        posMs = player.positionMs()
        durMs = player.durationMs()
    }

    fun stopAudio() {
        player.stop()
        playing = false
        paused = false
        nowPlaying = null
    }

    // Reading-only mode hides the app bars and the phone's status/navigation bars; leaving it
    // (or the reader) puts everything back.
    LaunchedEffect(immersive, inReader) {
        val only = immersive && inReader
        onImmersiveChange(only)
        val act = ctx.findActivity()
        if (act != null) {
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            if (only) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            onImmersiveChange(false)
            val act = ctx.findActivity()
            if (act != null) {
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(Unit) {
        Progress.migrateWird(ctx)
        Progress.migrateReadPages(ctx)
        todayPages = Progress.todayPages(ctx)
    }

    // Fetch the page he left at while the index is still in front of him, so «متابعة القراءة»
    // opens on a page already on disk instead of a spinner.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            MushafPages.ensure(ctx, Progress.lastPage(ctx).coerceIn(1, TOTAL_PAGES), darkTheme)
        }
    }

    // The question is put to him once, the first time the counter reaches the target.
    LaunchedEffect(todayPages, wirdDone, inReader) {
        if (inReader && !wirdDone && todayPages >= wirdTarget && !Progress.wirdAsked(ctx)) showWirdAsk = true
    }

    // The resume pointer follows the page straight away...
    LaunchedEffect(pagerState.currentPage, inReader) {
        if (inReader) Progress.savePage(ctx, pagerState.currentPage + 1)
    }

    // ...but a page only counts toward the daily wird and the all-time progress once it has
    // stayed in front of him for one continuous minute. Turning the page, leaving the reader,
    // or leaving the app (screen off, another app, a call) cancels the clock, and it starts
    // again from zero the next time that page is in front of him. A glance or a jump to a
    // surah never counts a page.
    val lifecycleOwner = LocalLifecycleOwner.current
    var appInFront by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> appInFront = true
                Lifecycle.Event.ON_PAUSE -> appInFront = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // While he is in the Quran the «صلِّ على محمد» reminder keeps quiet, so nothing interrupts his
    // reading; it is back to its own schedule the moment he leaves this screen or the app.
    LaunchedEffect(appInFront) {
        SalatReminder.setQuiet(ctx, appInFront)
    }
    DisposableEffect(Unit) { onDispose { SalatReminder.setQuiet(ctx, false) } }

    // While he is in the reader the screen stays on, so the one-minute page clock can finish even
    // when his phone's screen timeout is shorter than that. The flag is cleared the moment he
    // leaves the reader, and again while the app is in the background, so no other screen of the
    // app ever holds the display on.
    DisposableEffect(inReader, appInFront) {
        val act = ctx.findActivity()
        if (act != null) {
            if (inReader && appInFront) act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { ctx.findActivity()?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(pagerState.currentPage, inReader, appInFront) {
        if (!inReader || !appInFront) return@LaunchedEffect
        val page = pagerState.currentPage + 1
        delay(PAGE_READ_MILLIS)
        Progress.addPageRead(ctx, page)
        todayPages = Progress.todayPages(ctx)
    }

    // Keep the pages next to the current one on disk so turning pages works offline.
    // The page on screen goes first: the neighbours wait a moment so the page he is looking at
    // gets the whole connection, and each one only ever holds its own lock.
    LaunchedEffect(pagerState.currentPage, inReader, imageMode) {
        if (!inReader || !imageMode) return@LaunchedEffect
        val current = pagerState.currentPage
        val around = listOf(current + 1, current - 1, current + 2)
        withContext(Dispatchers.IO) {
            delay(1500)
            for (i in around) {
                if (!isActive) break
                if (i in pages.indices) MushafPages.ensure(ctx, pages[i].number, darkTheme)
            }
        }
    }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    if (inTasmee) {
        TasmeeScreen(onClose = { inTasmee = false })
        return
    }

    if (!inReader) {
        MushafIndex(
            onTasmee = { inTasmee = true },
            onContinue = { page ->
                pendingPage = page.coerceIn(0, pages.size - 1)
                inReader = true
            },
            onPick = { surah ->
                pendingPage = (QuranRepo.pageOfSurah(ctx, surah) - 1).coerceIn(0, pages.size - 1)
                inReader = true
            }
        )
        return
    }

    LaunchedEffect(pendingPage, inReader) {
        val target = pendingPage
        if (target != null) {
            pagerState.scrollToPage(target)
            Progress.savePage(ctx, target + 1)
            pendingPage = null
        }
    }

    BackHandler {
        when {
            sel != null -> sel = null
            immersive -> {
                immersive = false
                Prefs.setMushafImmersive(ctx, false)
            }
            else -> { stopAudio(); inReader = false }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!immersive) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { stopAudio(); inReader = false }) {
                    Icon(Icons.Rounded.MenuBook, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        surahs.getOrNull(pages[pagerState.currentPage].surah - 1)?.name ?: "المصحف",
                        color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    val np = nowPlaying
                    if (np != null) {
                        Text(
                            "يقرأ: ${surahs.getOrNull(np.first - 1)?.name ?: ""} • آية ${arabicNum(np.second)}",
                            color = MaterialTheme.colorScheme.primary, fontSize = 11.sp
                        )
                    }
                }
                IconButton(onClick = { showReciters = true }) {
                    Icon(Icons.Rounded.RecordVoiceOver, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showJump = true }) { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = {
                    if (playing) stopAudio()
                    else {
                        // Start at the ayah he has selected, else at the top of the page.
                        val start = sel
                            ?: AyahBoxes.ayatOn(ctx, pages[pagerState.currentPage].number).firstOrNull()
                            ?: QuranRepo.pageAyahs(ctx, pages[pagerState.currentPage]).firstOrNull()
                                ?.let { it.first to it.second + 1 }
                        if (start != null) playFrom(start.first, start.second)
                    }
                }) {
                    Icon(
                        if (playing) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle,
                        null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp)
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ورد اليوم", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${arabicNum(todayPages)} من ${arabicNum(wirdTarget)} صفحة",
                            color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        when {
                            wirdDone -> Text(
                                "خلصت الورد ✓", color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold
                            )
                            todayPages >= wirdTarget -> Text(
                                "خلصته؟",
                                color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                                    Progress.confirmWird(ctx)
                                    wirdDone = true
                                }.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            else -> Text(
                                "فاضل ${arabicNum(wirdTarget - todayPages)} صفحة",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Box(
                            Modifier.fillMaxWidth(
                                if (wirdDone) 1f else (todayPages.toFloat() / wirdTarget.toFloat()).coerceIn(0f, 1f)
                            )
                                .height(6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // The mushaf turns right to left: the pager's layout direction is pinned to RTL so
                // the next page is the one revealed by dragging the page rightward (it slides in
                // from the left), whatever language the phone is set to. Page order is unchanged.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        pageSpacing = 4.dp
                    ) { index ->
                        if (imageMode) {
                            val pageNo = pages[index].number
                            // The highlight of every ayah he marked on this page, in image pixels.
                            val marks = remember(bmVersion, pageNo) {
                                bookmarkedAyahs.filter { it.page == pageNo }
                                    .flatMap { AyahBoxes.rectsOf(ctx, pageNo, it.surah, it.ayah).toList() }
                            }
                            // The ayah the reciter is on, if it is on this page.
                            val playingNow = remember(nowPlaying, pageNo) {
                                val np = nowPlaying
                                if (np == null) emptyList()
                                else if (QuranRepo.pageOfAyah(ctx, np.first, np.second) == pageNo)
                                    AyahBoxes.rectsOf(ctx, pageNo, np.first, np.second).toList()
                                else emptyList()
                            }
                            MushafImagePage(
                                page = pages[index],
                                dark = darkTheme,
                                zoom = zoom,
                                highlight = marks,
                                onZoom = { z ->
                                    if (kotlin.math.abs(z - zoom) > 0.001f) {
                                        zoom = z
                                        Prefs.setMushafZoom(ctx, z)
                                    }
                                },
                                onNextPage = {
                                    scope.launch { pagerState.animateScrollToPage((index + 1).coerceAtMost(pages.size - 1)) }
                                },
                                onPreviousPage = {
                                    scope.launch { pagerState.animateScrollToPage((index - 1).coerceAtLeast(0)) }
                                },
                                onPickAyah = { s, a ->
                                    selPage = pages[index].number
                                    sel = s to a
                                },
                                playing = playingNow
                            )
                        } else MushafTextPage(pages[index], playing = nowPlaying)
                    }
                }
                // The ayah he tapped: its text, a bookmark button and a listen button.
                val chosen = sel
                if (chosen != null) {
                    AyahSelectionCard(
                        surahName = surahs.getOrNull(chosen.first - 1)?.name ?: "",
                        ayah = chosen.second,
                        text = QuranRepo.ayahText(ctx, chosen.first, chosen.second),
                        playing = playing && nowPlaying == chosen,
                        onBookmark = {
                            val page = QuranRepo.pageOfAyah(ctx, chosen.first, chosen.second)
                            Bookmarks.addAyah(ctx, page, chosen.first, chosen.second)
                            bmVersion++
                            android.widget.Toast.makeText(
                                ctx,
                                "علامة عند ${surahs.getOrNull(chosen.first - 1)?.name ?: ""} • آية ${arabicNum(chosen.second)}",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        onPlay = {
                            if (playing && nowPlaying == chosen) stopAudio()
                            else playFrom(chosen.first, chosen.second)
                        },
                        onClose = { sel = null },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
            // The reciter panel: it is there for as long as an ayah is loaded, playing or paused.
            val np = nowPlaying
            if (np != null) {
                QuranPlayerPanel(
                    reciterName = reciter.label,
                    surahName = surahs.getOrNull(np.first - 1)?.name ?: "",
                    ayah = np.second,
                    playing = playing && !paused,
                    repeat = repeatAyah,
                    volume = volume,
                    positionMs = posMs,
                    durationMs = durMs,
                    onPlayPause = {
                        if (paused) {
                            player.resume()
                            paused = false
                        } else {
                            player.pause()
                            paused = true
                        }
                    },
                    onRepeat = {
                        repeatAyah = !repeatAyah
                        player.repeat = repeatAyah
                    },
                    onPrevious = {
                        QuranRepo.prevAyah(ctx, np.first, np.second)?.let { playFrom(it.first, it.second) }
                    },
                    onNext = {
                        QuranRepo.nextAyah(ctx, np.first, np.second)?.let { playFrom(it.first, it.second) }
                    },
                    onVolume = { v ->
                        volume = v.coerceIn(0f, 1f)
                        player.volume = volume
                    },
                    onStop = { stopAudio() },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                )
            }
            if (!immersive) {
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MushafAction(
                            icon = Icons.Rounded.BookmarkAdd,
                            label = "علامة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            val page = pagerState.currentPage + 1
                            Bookmarks.add(ctx, page)
                            bmVersion++
                            android.widget.Toast.makeText(
                                ctx, "تمت إضافة علامة عند صفحة ${arabicNum(page)}", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        Spacer(Modifier.width(6.dp))
                        MushafAction(
                            icon = Icons.Rounded.Bookmarks,
                            label = "العلامات",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        ) { showBookmarks = true }
                        Spacer(Modifier.width(6.dp))
                        MushafAction(
                            icon = Icons.Rounded.FormatListNumbered,
                            label = "آية",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        ) { showPicker = true }
                        Spacer(Modifier.width(6.dp))
                        MushafAction(
                            icon = Icons.Rounded.Fullscreen,
                            label = "قراءة فقط",
                            tint = MaterialTheme.colorScheme.primary
                        ) {
                            immersive = true
                            Prefs.setMushafImmersive(ctx, true)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } }) {
                            Text("السابق", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.weight(1f))
                        Text("صفحة ${arabicNum(pagerState.currentPage + 1)} من ٦٠٤", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pages.size - 1)) } }) {
                            Text("التالي", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            }
        }
        if (immersive) {
            // The way back out of reading-only mode: one small button over the page.
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                shadowElevation = 3.dp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp).size(44.dp)
                    .clickable {
                        immersive = false
                        Prefs.setMushafImmersive(ctx, false)
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.FullscreenExit,
                        contentDescription = "خروج من وضع القراءة فقط",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        if (showWirdAsk) {
            AlertDialog(
                onDismissRequest = {
                    Progress.markWirdAsked(ctx)
                    showWirdAsk = false
                },
                title = { Text("خلصت ورد النهاردة؟") },
                text = {
                    Text(
                        "وصلت ${arabicNum(todayPages)} صفحة من ${arabicNum(wirdTarget)}. تحب أحسب ورد النهاردة خلص؟"
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        Progress.confirmWird(ctx)
                        wirdDone = true
                        showWirdAsk = false
                    }) { Text("أيوه، خلصته") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        Progress.markWirdAsked(ctx)
                        showWirdAsk = false
                    }) { Text("لسه مخلصتوش") }
                }
            )
        }
        if (showBookmarks) {
            BookmarksDialog(
                bookmarks = bookmarkList,
                surahName = { n -> surahs.getOrNull(n - 1)?.name ?: "" },
                onJump = { b ->
                    showBookmarks = false
                    scope.launch {
                        pagerState.scrollToPage((b.page - 1).coerceIn(0, pages.size - 1))
                        if (b.isAyah) {
                            selPage = b.page
                            sel = b.surah to b.ayah
                        }
                    }
                },
                onDelete = { b ->
                    Bookmarks.remove(ctx, b)
                    bmVersion++
                },
                onDismiss = { showBookmarks = false }
            )
        }
        if (showPicker) {
            AyahPickerDialog(
                surahs = surahs,
                onPick = { s, a ->
                    showPicker = false
                    selPage = QuranRepo.pageOfAyah(ctx, s, a)
                    sel = s to a
                    scope.launch {
                        pagerState.scrollToPage((selPage - 1).coerceIn(0, pages.size - 1))
                    }
                },
                onDismiss = { showPicker = false }
            )
        }
        if (showReciters) {
            AlertDialog(
                onDismissRequest = { showReciters = false },
                title = { Text("اختر القارئ") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(Reciters.all) { r ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    reciter = r
                                    Prefs.setReciter(ctx, r.id)
                                    showReciters = false
                                    stopAudio()
                                }.padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(r.label, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                                Spacer(Modifier.weight(1f))
                                if (r.id == reciter.id) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showReciters = false }) { Text("تم") } }
            )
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

/** "0:42" of a clip, in the app's own digits. */
fun quranClock(ms: Int): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return arabicNum(m) + ":" + (if (s < 10) "٠" else "") + arabicNum(s)
}

/**
 * The reciter panel: what is being recited and how far in, then the controls he asked for —
 * play and pause, repeat the ayah, the ayah before and the one after, and the volume up and down.
 */
@Composable
fun QuranPlayerPanel(
    reciterName: String,
    surahName: String,
    ayah: Int,
    playing: Boolean,
    repeat: Boolean,
    volume: Float,
    positionMs: Int,
    durationMs: Int,
    onPlayPause: () -> Unit,
    onRepeat: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onVolume: (Float) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.RecordVoiceOver, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "سورة $surahName • آية ${arabicNum(ayah)}",
                        color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                    Text(reciterName, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                IconButton(onClick = onStop, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.Close, contentDescription = "إيقاف التلاوة",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    Modifier.fillMaxWidth(frac).height(6.dp).clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Spacer(Modifier.height(3.dp))
            Row {
                Text(quranClock(positionMs), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                Spacer(Modifier.weight(1f))
                Text(quranClock(durationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            }
            Spacer(Modifier.height(2.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(40.dp)) {
                    Icon(
                        // In this right-to-left layout «السابقة» sits on the right, so its arrow
                        // points right, the same way tasmee's own ayah arrows do. The skip glyphs
                        // are drawn left-to-right and cannot be used here without flipping them.
                        Icons.Rounded.ChevronRight, contentDescription = "الآية السابقة",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onRepeat, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Rounded.Repeat, contentDescription = if (repeat) "إلغاء تكرار الآية" else "تكرار الآية",
                        tint = if (repeat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(52.dp).clickable { onPlayPause() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "إيقاف مؤقت" else "تشغيل",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                IconButton(onClick = onNext, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Rounded.ChevronLeft, contentDescription = "الآية التالية",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onVolume(volume - 0.1f) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.VolumeDown, contentDescription = "تخفيض الصوت",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
                    )
                }
                Slider(
                    value = volume,
                    onValueChange = onVolume,
                    modifier = Modifier.weight(1f).height(28.dp)
                )
                IconButton(onClick = { onVolume(volume + 0.1f) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Rounded.VolumeUp, contentDescription = "رفع الصوت",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/** The ayah he tapped: its text, a bookmark button and a listen button. */
@Composable
fun AyahSelectionCard(
    surahName: String,
    ayah: Int,
    text: String,
    playing: Boolean,
    onBookmark: () -> Unit,
    onPlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "سورة $surahName • آية ${arabicNum(ayah)}",
                    color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.Close, contentDescription = "إغلاق",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text,
                fontFamily = QuranFont,
                fontSize = 16.sp,
                lineHeight = 30.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBookmark) {
                    Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("علامة على الآية")
                }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onPlay) {
                    Icon(
                        if (playing) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                        null, modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (playing) "إيقاف" else "استمع")
                }
            }
        }
    }
}

/** Pick an ayah by surah and number, for pages where tapping the page is not what he wants. */
@Composable
fun AyahPickerDialog(
    surahs: List<Surah>,
    onPick: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var chosen by remember { mutableStateOf<Surah?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (chosen == null) "اختر السورة" else "سورة ${chosen!!.name}") },
        text = {
            val s = chosen
            if (s == null) {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(surahs) { item ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { chosen = item }.padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(arabicNum(item.number), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(item.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                            Spacer(Modifier.weight(1f))
                            Text("${arabicNum(item.ayahs.size)} آية", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(s.ayahs.size) { i ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { onPick(s.number, i + 1) }.padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                arabicNum(i + 1), color = MaterialTheme.colorScheme.primary,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                s.ayahs[i], fontFamily = QuranFont, fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (chosen != null) TextButton(onClick = { chosen = null }) { Text("رجوع") }
            else TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun MushafImagePage(
    page: Page,
    dark: Boolean,
    zoom: Float,
    onZoom: (Float) -> Unit,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
    highlight: List<FloatArray> = emptyList(),
    onPickAyah: (Int, Int) -> Unit = { _, _ -> },
    playing: List<FloatArray> = emptyList()
) {
    val ctx = LocalContext.current
    var bmp by remember(page.number, dark) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(page.number, dark) { mutableStateOf(false) }

    LaunchedEffect(page.number, dark) {
        val loaded = withContext(Dispatchers.IO) { MushafPages.bitmap(ctx, page.number, dark) }
        if (loaded != null) bmp = loaded else failed = true
    }

    val image = bmp
    when {
        image != null -> Surface(
            modifier = Modifier.fillMaxSize().padding(horizontal = 1.dp),
            shape = RoundedCornerShape(18.dp),
            color = if (dark) Color(0xFF0D0F12) else Color.White
        ) {
            ZoomablePage(
                zoom = zoom,
                onZoom = onZoom,
                imageWidth = image.width,
                imageHeight = image.height,
                onNextPage = onNextPage,
                onPreviousPage = onPreviousPage,
                // A marked ayah carries a translucent wash so he can see where he left a mark:
                // amber on the light page, mint on the dark one, always over the printed text.
                highlightRects = highlight,
                highlightFill = if (dark) Color(0x4D4ADE80) else Color(0x59FFC53D),
                highlightStroke = if (dark) Color(0xCC4ADE80) else Color(0xB3E8A200),
                // The ayah the reciter is on right now, in a colour of its own so it is never
                // mistaken for one of his own marks.
                playingRects = playing,
                playingFill = if (dark) Color(0x5A60A5FA) else Color(0x4D3B82F6),
                playingStroke = if (dark) Color(0xCC60A5FA) else Color(0xCC2563EB),
                onTapImage = { x, y ->
                    // The ayah under the finger, or the closest one when the tap lands between
                    // two lines or in the margin, so a tap on the page always answers.
                    val hit = AyahBoxes.at(ctx, page.number, x, y)
                        ?: AyahBoxes.nearest(ctx, page.number, x, y)
                    if (hit != null) onPickAyah(hit.first, hit.second)
                }
            ) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = "صفحة ${arabicNum(page.number)} من مصحف المدينة المنورة",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        }
        failed -> MushafTextPage(page)
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(10.dp))
                Text("جارٍ تحميل صفحة ${arabicNum(page.number)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }
}

private const val MushafMaxZoom = 4f

/** A mushaf page he can pinch or double tap to zoom, pannable to its edges once zoomed in.
 *  One gesture loop owns the whole page surface. A one finger drag pans the page while it is
 *  zoomed in (and turns the page once it runs past the edge of the page); at 1x the same drag is
 *  left to the pager. A pinch zooms. A finger that lifts again without travelling is a tap, and
 *  it reports the point it landed on in page-image pixels, so the ayah under it can be found at
 *  any zoom level. Nothing else competes for the gesture, so a tap always reaches the ayah. */
@Composable
fun ZoomablePage(
    zoom: Float,
    onZoom: (Float) -> Unit,
    imageWidth: Int,
    imageHeight: Int,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
    highlightRects: List<FloatArray> = emptyList(),
    highlightFill: Color = Color.Transparent,
    highlightStroke: Color = Color.Transparent,
    playingRects: List<FloatArray> = emptyList(),
    playingFill: Color = Color.Transparent,
    playingStroke: Color = Color.Transparent,
    onTapImage: (Float, Float) -> Unit = { _, _ -> },
    content: @Composable () -> Unit
) {
    var scale by remember { mutableFloatStateOf(zoom.coerceIn(1f, MushafMaxZoom)) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    // How far this gesture has pulled past the edge of the page.
    var edgePull by remember { mutableFloatStateOf(0f) }
    val edgeTurnPx = with(LocalDensity.current) { 56.dp.toPx() }
    // A finger that travels further than this was dragging, not tapping.
    val tapSlopPx = with(LocalDensity.current) { 14.dp.toPx() }
    val doubleTapSlopPx = with(LocalDensity.current) { 48.dp.toPx() }
    val scope = rememberCoroutineScope()
    var tapJob by remember { mutableStateOf<Job?>(null) }
    var lastTapAt by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }

    fun drawnSize(): Pair<Float, Float> {
        if (box.width == 0 || box.height == 0 || imageWidth == 0 || imageHeight == 0) return 0f to 0f
        val fit = minOf(box.width.toFloat() / imageWidth.toFloat(), box.height.toFloat() / imageHeight.toFloat())
        return imageWidth * fit to imageHeight * fit
    }

    fun clampOffset(o: Offset, s: Float): Offset {
        val (w, h) = drawnSize()
        val maxX = ((w * s) - box.width).coerceAtLeast(0f) / 2f
        val maxY = ((h * s) - box.height).coerceAtLeast(0f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    fun applyScale(s: Float) {
        val next = s.coerceIn(1f, MushafMaxZoom)
        scale = next
        offset = if (next <= 1.001f) Offset.Zero else clampOffset(offset, next)
    }

    /** A point on screen, undone through the zoom and pan, to a pixel of the page image. */
    fun toImage(point: Offset): Pair<Float, Float>? {
        if (box.width == 0 || box.height == 0 || imageWidth == 0 || imageHeight == 0) return null
        val fit = minOf(box.width.toFloat() / imageWidth.toFloat(), box.height.toFloat() / imageHeight.toFloat())
        val drawnW = imageWidth * fit
        val drawnH = imageHeight * fit
        val left = (box.width - drawnW) / 2f
        val top = (box.height - drawnH) / 2f
        val cx = box.width / 2f
        val cy = box.height / 2f
        val contentX = cx + (point.x - offset.x - cx) / scale
        val contentY = cy + (point.y - offset.y - cy) / scale
        val x = (contentX - left) / fit
        val y = (contentY - top) / fit
        if (x < 0f || y < 0f || x > imageWidth || y > imageHeight) return null
        return x to y
    }

    // A zoomed page opens on its first line instead of its middle, so reading carries on
    // downwards from the top of the page. Only once, when the page is first laid out.
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(box) {
        if (!started && box != IntSize.Zero) {
            started = true
            if (scale > 1.001f) offset = clampOffset(Offset(0f, 1e6f), scale)
        }
    }

    // A page that opens later picks up the level he chose on an earlier page.
    LaunchedEffect(zoom) {
        val z = zoom.coerceIn(1f, MushafMaxZoom)
        if (kotlin.math.abs(z - scale) > 0.001f) applyScale(z)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            // One gesture loop owns the page: a pinch zooms, a one finger drag pans (and turns
            // the page when it runs past the edge), and a down that lifts again without
            // travelling is a tap on the ayah under the finger. Everything used to sit in two
            // stacked detectors, and the pan one ate the gesture before the tap detector saw it.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    var travel = 0f
                    var turned = false
                    var lastTime = down.uptimeMillis
                    while (true) {
                        val event = awaitPointerEvent()
                        lastTime = event.changes.maxOfOrNull { it.uptimeMillis } ?: lastTime
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val next = (scale * zoomChange).coerceIn(1f, MushafMaxZoom)
                            if (next != scale || panChange != Offset.Zero) {
                                scale = next
                                offset = if (next <= 1.001f) Offset.Zero else clampOffset(offset + panChange, next)
                            }
                            edgePull = 0f
                            travel = tapSlopPx * 2f
                            event.changes.forEach { if (it.pressed) it.consume() }
                        } else if (pressed == 1) {
                            val panChange = event.calculatePan()
                            travel += panChange.getDistance()
                            if (scale > 1.001f && panChange != Offset.Zero) {
                                val wanted = offset + panChange
                                val clamped = clampOffset(wanted, scale)
                                offset = clamped
                                // Whatever the clamp refused is a pull past the edge of the page.
                                // Only a sideways drag counts, so a vertical pan never flips the page.
                                val pastEdge = wanted.x - clamped.x
                                val sideways = kotlin.math.abs(panChange.x) > kotlin.math.abs(panChange.y)
                                edgePull = if (sideways && kotlin.math.abs(pastEdge) > 0.5f) edgePull + pastEdge else 0f
                                event.changes.forEach { if (it.pressed) it.consume() }
                                if (!turned) {
                                    // Pulling rightward past the left edge of the page is the same
                                    // direction that turns forward in the right-to-left pager.
                                    if (edgePull > edgeTurnPx) {
                                        turned = true
                                        edgePull = 0f
                                        onNextPage()
                                    } else if (edgePull < -edgeTurnPx) {
                                        turned = true
                                        edgePull = 0f
                                        onPreviousPage()
                                    }
                                }
                            }
                        }
                        if (pressed == 0) break
                    }
                    onZoom(scale)
                    if (turned || travel > tapSlopPx) return@awaitEachGesture
                    // A tap selects the ayah under the finger. The second tap of a double tap
                    // zooms instead, so a single tap waits out the double tap window first.
                    val isDouble = lastTime - lastTapAt < 300L &&
                        (downPos - lastTapPos).getDistance() < doubleTapSlopPx
                    if (isDouble) {
                        tapJob?.cancel()
                        tapJob = null
                        lastTapAt = 0L
                        applyScale(if (scale > 1.01f) 1f else 2.2f)
                        onZoom(scale)
                    } else {
                        lastTapAt = lastTime
                        lastTapPos = downPos
                        tapJob?.cancel()
                        tapJob = scope.launch {
                            delay(260)
                            toImage(downPos)?.let { (x, y) -> onTapImage(x, y) }
                        }
                    }
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        ) {
            content()
            // The highlight sits inside the same scaled box as the page, so it stays on the right
            // ayah at every zoom level and moves with the page when he pans.
            if ((highlightRects.isNotEmpty() || playingRects.isNotEmpty()) && box.width > 0 && box.height > 0 &&
                imageWidth > 0 && imageHeight > 0
            ) {
                val fit = minOf(box.width.toFloat() / imageWidth.toFloat(), box.height.toFloat() / imageHeight.toFloat())
                val drawnW = imageWidth * fit
                val drawnH = imageHeight * fit
                val left = (box.width - drawnW) / 2f
                val top = (box.height - drawnH) / 2f
                Canvas(Modifier.fillMaxSize()) {
                    val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    fun wash(rects: List<FloatArray>, fill: Color, stroke: Color) {
                        rects.forEach { r ->
                            val tl = Offset(left + r[0] * fit, top + r[1] * fit)
                            val size = Size((r[2] - r[0]) * fit, (r[3] - r[1]) * fit)
                            drawRoundRect(color = fill, topLeft = tl, size = size, cornerRadius = corner)
                            drawRoundRect(
                                color = stroke, topLeft = tl, size = size, cornerRadius = corner,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                        }
                    }
                    // His own marks first, the ayah being recited over them.
                    wash(highlightRects, highlightFill, highlightStroke)
                    wash(playingRects, playingFill, playingStroke)
                }
            }
        }
    }
}

/** One compact labelled action in the mushaf's bottom bar. */
@Composable
fun MushafAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BookmarksDialog(
    bookmarks: List<Bookmark>,
    surahName: (Int) -> String,
    onJump: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("العلامات المحفوظة") },
        text = {
            if (bookmarks.isEmpty()) {
                Text(
                    "لا توجد علامات بعد. اضغط زر علامة وأنت على الصفحة التي تريد الرجوع إليها، أو المس آية على الصفحة لتحفظها.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(bookmarks, key = { "${it.page}-${it.surah}-${it.ayah}-${it.addedAt}" }) { b ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .clickable { onJump(b) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (b.isAyah) Icons.Rounded.BookmarkAdded else Icons.Rounded.Bookmark,
                                null, tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (b.isAyah) "سورة ${surahName(b.surah)} • آية ${arabicNum(b.ayah)}"
                                    else "صفحة ${arabicNum(b.page)}",
                                    color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (b.isAyah) "صفحة ${arabicNum(b.page)}" else "علامة صفحة",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                                )
                            }
                            IconButton(onClick = { onDelete(b) }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Rounded.DeleteOutline, contentDescription = "حذف العلامة",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تم") } }
    )
}


@Composable
fun MushafTextPage(page: Page, playing: Pair<Int, Int>? = null) {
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
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        surahName,
                        modifier = Modifier.padding(vertical = 8.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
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
            // The ayah the reciter is on is washed, so the eye can follow the voice on the text
            // page too, not only on the page image.
            val wash = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            val body = buildAnnotatedString {
                ayahs.forEach { item ->
                    val on = playing != null && item.first == playing.first && item.second + 1 == playing.second
                    withStyle(if (on) SpanStyle(background = wash) else SpanStyle()) {
                        append(item.third.trim())
                        append(" ﴿")
                        append(arabicNum(item.second + 1))
                        append("﴾ ")
                    }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(
                    body,
                    fontFamily = QuranFont,
                    fontSize = 21.sp,
                    lineHeight = 40.sp,
                    textAlign = TextAlign.Justify,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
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

/** The pages that open over the app from صفحة المزيد or the header. */
private enum class Overlay { CalendarPage, ReportsPage, SettingsPage, ProphetsPage, AboutPage, LicensesPage }

/** How much of a page the floating bar takes: the pill, its shadow and the gap under it. */
private val NavBarRoom = 84.dp

private data class NavItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val NavItems = listOf(
    NavItem("اليوم", Icons.Rounded.Home),
    NavItem("المصحف", Icons.Rounded.MenuBook),
    NavItem("القبلة", Icons.Rounded.Explore),
    NavItem("الأذكار", Icons.Rounded.AutoStories),
    NavItem("المكتبة", Icons.Rounded.LocalLibrary),
    NavItem("المزيد", Icons.Rounded.GridView)
)

/**
 * The bar under every page: a rounded pill floating above the content, the six items spread
 * evenly across it, the active one filled in his green with its icon and label lit. The page
 * keeps [NavBarRoom] free underneath, so the bar never sits on top of anything.
 */
@Composable
private fun FloatingNavBar(tab: Int, onSelect: (Int) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 18.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItems.forEachIndexed { idx, item ->
                val selected = tab == idx
                val fill by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    label = "navFill"
                )
                val ink by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "navInk"
                )
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(fill)
                        .clickable { onSelect(idx) }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(item.icon, contentDescription = item.label, tint = ink, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label, color = ink, fontSize = 9.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, softWrap = false
                    )
                }
            }
        }
    }
}

/** A half-width card on صفحة المزيد for the pages that open from behind it. */
@Composable
private fun QuickEntry(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.clickable { onClick() }
    ) {
        Column(Modifier.padding(14.dp)) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.5.sp,
                lineHeight = 14.sp, maxLines = 2
            )
        }
    }
}
