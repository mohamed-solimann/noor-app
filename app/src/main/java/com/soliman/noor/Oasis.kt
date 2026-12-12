package com.soliman.noor

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

/** A short buzz, the same one the rest of the app uses when he counts something. */
internal fun buzz(ctx: Context, ms: Long = 16L) {
    try {
        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) {
    }
}

/**
 * His istighfar oasis. The well is the hundred he is inside: it starts empty, every استغفار adds a
 * drop and lifts the water a little, and at the hundredth the well empties into a new planting
 * around it. Every thousand brings ten seconds of rain and thirty of green ground. The total is
 * kept for good, so closing the app never costs him a drop.
 */
object OasisStore {
    private const val P = "noor_oasis"
    private const val KEY = "total"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun total(ctx: Context): Int = sp(ctx).getInt(KEY, 0)

    fun add(ctx: Context, n: Int) {
        sp(ctx).edit().putInt(KEY, total(ctx) + n).apply()
    }
}

private const val TreeEvery = 100
private const val RainEvery = 1000

@Composable
fun OasisScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dark = remember { Prefs.dark(ctx) }
    val palette = remember(dark) { oasisPalette(dark) }
    var total by remember { mutableIntStateOf(OasisStore.total(ctx)) }

    // Rain: ten seconds at every thousand, then the ground stays green for thirty.
    var milestone by remember { mutableIntStateOf(total / RainEvery) }
    var rainKey by remember { mutableIntStateOf(0) }
    var raining by remember { mutableStateOf(false) }
    var greenGround by remember { mutableStateOf(false) }

    // Every tap is one drop. The queue only paces them so the picture stays smooth; no tap is
    // ever merged away, and the count itself moves on the tap, not on the animation.
    val pending = remember { intArrayOf(0) }
    val drops = remember { mutableListOf<Float>() }
    val ripples = remember { mutableListOf<Float>() }
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).toFloat().coerceIn(0f, 0.05f)
                last = now
                var changed = false
                var spawned = 0
                while (pending[0] > 0 && spawned < 2 && drops.size < 40) {
                    pending[0]--
                    drops.add(0f)
                    spawned++
                    changed = true
                }
                var i = 0
                while (i < drops.size) {
                    val p = drops[i] + dt / 0.42f
                    if (p >= 1f) {
                        drops.removeAt(i)
                        ripples.add(0f)
                    } else {
                        drops[i] = p
                        i++
                    }
                    changed = true
                }
                var r = 0
                while (r < ripples.size) {
                    val p = ripples[r] + dt / 0.65f
                    if (p >= 1f) ripples.removeAt(r) else { ripples[r] = p; r++ }
                    changed = true
                }
                if (changed || raining) frame = now
            }
        }
    }

    LaunchedEffect(total) {
        val m = total / RainEvery
        if (m > milestone) {
            milestone = m
            rainKey++
        }
    }

    LaunchedEffect(rainKey) {
        if (rainKey == 0) return@LaunchedEffect
        greenGround = false
        raining = true
        delay(10_000)
        raining = false
        greenGround = true
        delay(30_000)
        greenGround = false
    }

    val cycle = total % TreeEvery
    val trees = total / TreeEvery

    // The well empties first, then the water it gave up runs to the new planting and it takes root.
    var grown by remember { mutableIntStateOf(trees) }
    var pourSpot by remember { mutableIntStateOf(-1) }
    val pour = remember { Animatable(1f) }

    LaunchedEffect(trees) {
        if (trees <= grown) {
            grown = trees
            return@LaunchedEffect
        }
        val target = (trees - 1).coerceIn(0, TreeSpots.size - 1)
        delay(260)
        pourSpot = target
        pour.snapTo(0f)
        grown = trees
        pour.animateTo(1f, tween(1500, easing = LinearEasing))
    }

    val water by animateFloatAsState(cycle / TreeEvery.toFloat(), tween(520, easing = LinearEasing), label = "water")
    val green by animateFloatAsState(if (greenGround) 1f else 0f, tween(1500), label = "green")
    val rain by animateFloatAsState(if (raining) 1f else 0f, tween(600), label = "rain")
    val growth = FloatArray(TreeSpots.size)
    for (i in TreeSpots.indices) {
        growth[i] = animateFloatAsState(
            targetValue = if (i < grown) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = 260f),
            label = "tree$i"
        ).value
    }

    fun tap() {
        total += 1
        if (pending[0] < 600) pending[0]++
        OasisStore.add(ctx, 1)
        buzz(ctx, 12L)
    }

    BackHandler { onBack() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "رجوع", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "واحة الاستغفار", color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "كل استغفار نقطة ماء في البير",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                )
            }
            Icon(Icons.Rounded.WaterDrop, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                arabicNum(total), color = MaterialTheme.colorScheme.primary,
                fontSize = 18.sp, fontWeight = FontWeight.ExtraBold
            )
        }

        Box(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)
        ) {
            Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp))) {
                drawOasis(
                    p = palette,
                    water = water,
                    green = green,
                    rain = rain,
                    growth = growth,
                    drops = drops,
                    ripples = ripples,
                    pour = pour.value,
                    pourSpot = pourSpot,
                    seconds = frame / 1_000_000_000f
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (dark) Color(0xFF10201A).copy(alpha = 0.74f) else Color.White.copy(alpha = 0.80f),
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Forest, null,
                        tint = if (dark) Mint else Green, modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "${arabicNum(trees)} شجرة",
                        color = if (dark) TextMain else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            val note = when {
                raining -> "بتمطر" to Icons.Rounded.Cloud
                greenGround -> "الأرض اخضرّت" to Icons.Rounded.Grass
                pourSpot >= 0 && pour.value < 1f -> "اتزرعت شجرة" to Icons.Rounded.Spa
                else -> null
            }
            if (note != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (dark) Color(0xFF10201A).copy(alpha = 0.74f) else Color.White.copy(alpha = 0.84f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(note.second, null, tint = if (dark) Mint else Green, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(note.first, color = if (dark) TextMain else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (dark) Color(0xFF10201A).copy(alpha = 0.74f) else Color.White.copy(alpha = 0.80f),
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.WaterDrop, null,
                        tint = if (dark) palette.waterLight else palette.water, modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (cycle == 0) "البير فاضي" else "البير ${arabicNum(cycle)}٪",
                        color = if (dark) TextMain else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OasisChip(Icons.Rounded.Spa, "للشجرة الجاية", arabicNum(TreeEvery - cycle), Modifier.weight(1f))
            OasisChip(Icons.Rounded.Cloud, "للمطرة", arabicNum(RainEvery - (total % RainEvery)), Modifier.weight(1f))
        }

        Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(158.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 5.dp.toPx()
                    val tl = Offset(stroke / 2f, stroke / 2f)
                    val sz = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = (if (dark) Mint else Green).copy(alpha = 0.18f),
                        startAngle = -90f, sweepAngle = 360f, useCenter = false,
                        topLeft = tl, size = sz,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = if (dark) Mint else Green,
                        startAngle = -90f, sweepAngle = 360f * (cycle / TreeEvery.toFloat()), useCenter = false,
                        topLeft = tl, size = sz,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Box(
                    Modifier.size(138.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF3E8563), GreenDeep)))
                        .clickable { tap() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "أستغفر الله", color = Color.White,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            arabicNum(total), color = Color.White,
                            fontSize = 26.sp, fontWeight = FontWeight.ExtraBold
                        )
                        Text("مرة", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OasisChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Column {
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The button on صفحة المزيد that opens the oasis. */
@Composable
fun OasisEntry(onOpen: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.WaterDrop, null,
                    tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "واحة الاستغفار", color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "استغفر واملأ البير وازرع حواليه",
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f), fontSize = 11.sp
                )
            }
            Icon(
                Icons.Rounded.ChevronLeft, null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
