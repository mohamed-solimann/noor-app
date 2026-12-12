package com.soliman.noor

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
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
 * His istighfar oasis: every استغفار adds a drop to the well, every ١٠٠ plants a palm, and every
 * ١٠٠٠ brings ten seconds of rain followed by thirty seconds of green ground. The total is kept
 * for good, so closing the app never costs him a drop.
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

/** Where a palm stands around the well: fractions of the scene, and how big it is. */
private class TreeSpot(val x: Float, val y: Float, val scale: Float, val inFront: Boolean)

private val TreeSpots = listOf(
    TreeSpot(0.11f, 0.585f, 0.80f, false),
    TreeSpot(0.25f, 0.625f, 0.95f, false),
    TreeSpot(0.37f, 0.575f, 0.70f, false),
    TreeSpot(0.63f, 0.575f, 0.70f, false),
    TreeSpot(0.75f, 0.625f, 0.95f, false),
    TreeSpot(0.89f, 0.585f, 0.80f, false),
    TreeSpot(0.08f, 0.775f, 1.00f, true),
    TreeSpot(0.92f, 0.775f, 1.00f, true),
    TreeSpot(0.20f, 0.865f, 1.15f, true),
    TreeSpot(0.80f, 0.865f, 1.15f, true),
    TreeSpot(0.33f, 0.925f, 1.30f, true),
    TreeSpot(0.67f, 0.925f, 1.30f, true)
)

@Composable
fun OasisScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dark = remember { Prefs.dark(ctx) }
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

    val cycle = total % RainEvery
    val trees = total / TreeEvery
    val waterTarget = if (raining || greenGround) 1f else 0.30f + 0.70f * (cycle.toFloat() / RainEvery)
    val water by animateFloatAsState(waterTarget, tween(700), label = "water")
    val green by animateFloatAsState(if (greenGround) 1f else 0f, tween(1500), label = "green")
    val rain by animateFloatAsState(if (raining) 1f else 0f, tween(600), label = "rain")
    val growth = FloatArray(TreeSpots.size)
    for (i in TreeSpots.indices) {
        growth[i] = animateFloatAsState(
            targetValue = if (i < trees) 1f else 0f,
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
                val seconds = frame / 1_000_000_000f
                drawOasis(dark, water, green, rain, growth, drops, ripples, seconds)
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (dark) Color(0xFF10201A).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Forest, null,
                        tint = if (dark) Mint else Green, modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "${arabicNum(trees)} نخلة",
                        color = if (dark) TextMain else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            val note = when {
                raining -> "بتمطر" to Icons.Rounded.Cloud
                greenGround -> "الأرض اخضرّت" to Icons.Rounded.Grass
                else -> null
            }
            if (note != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (dark) Color(0xFF10201A).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(note.second, null, tint = if (dark) Mint else Green, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(note.first, color = if (dark) TextMain else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OasisChip(Icons.Rounded.Spa, "للنخلة الجاية", arabicNum(TreeEvery - (total % TreeEvery)), Modifier.weight(1f))
            OasisChip(Icons.Rounded.Cloud, "للمطرة", arabicNum(RainEvery - cycle), Modifier.weight(1f))
        }

        Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(140.dp).clip(CircleShape)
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

/** The whole scene: sky, sand, the well with its water, the palms around it, the drops and the rain. */
private fun DrawScope.drawOasis(
    dark: Boolean,
    water: Float,
    green: Float,
    rain: Float,
    growth: FloatArray,
    drops: List<Float>,
    ripples: List<Float>,
    seconds: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val horizon = h * 0.55f

    val skyTop = if (dark) Color(0xFF0A1714) else Color(0xFFE8F3EA)
    val skyBottom = if (dark) Color(0xFF1E3A2E) else Color(0xFFF8F4E8)
    val duneBack = if (dark) Color(0xFF20342A) else Color(0xFFE0E9DC)
    val sand = if (dark) Color(0xFF2A3A2E) else Color(0xFFE9E0C9)
    val grass = if (dark) Color(0xFF23563A) else Color(0xFF8DC79A)
    val stone = if (dark) Color(0xFF47584C) else Color(0xFFCFC6AF)
    val stoneLight = if (dark) Color(0xFF5A6C5F) else Color(0xFFDED6C1)
    val stoneDark = if (dark) Color(0xFF334237) else Color(0xFFB3A992)
    val shaft = if (dark) Color(0xFF141F19) else Color(0xFF8E8674)
    val waterCol = if (dark) Color(0xFF2F7F93) else Color(0xFF5FB2CC)
    val waterLight = if (dark) Color(0xFF54A8BB) else Color(0xFF9FD8E8)
    val trunk = if (dark) Color(0xFF6A5238) else Color(0xFF8A6B47)
    val leaf = if (dark) Color(0xFF3E8A5F) else Color(0xFF2E6B4F)
    val leaf2 = if (dark) Color(0xFF57A97A) else Color(0xFF3E8563)
    val shadow = Color.Black.copy(alpha = if (dark) 0.22f else 0.08f)

    drawRect(Brush.verticalGradient(listOf(skyTop, skyBottom)))

    // sun by day, moon by night, with a soft glow
    val light = if (dark) Color(0xFFEDEFE2) else Color(0xFFFFE7A0)
    drawCircle(light.copy(alpha = 0.18f), radius = w * 0.16f, center = Offset(w * 0.80f, h * 0.15f))
    drawCircle(light.copy(alpha = 0.85f), radius = w * 0.065f, center = Offset(w * 0.80f, h * 0.15f))

    // the far dunes behind the oasis
    val dunes = Path().apply {
        moveTo(0f, horizon)
        quadraticBezierTo(w * 0.22f, horizon - h * 0.10f, w * 0.45f, horizon - h * 0.02f)
        quadraticBezierTo(w * 0.70f, horizon + h * 0.06f, w, horizon - h * 0.06f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(dunes, duneBack)

    // the ground the palms stand on
    val ground = Path().apply {
        moveTo(0f, horizon + h * 0.05f)
        quadraticBezierTo(w * 0.5f, horizon - h * 0.02f, w, horizon + h * 0.04f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(ground, sand)
    if (green > 0.01f) drawPath(ground, grass.copy(alpha = green * 0.92f))

    // palms behind the well, then the well, then the ones in front of it
    for (i in TreeSpots.indices) if (!TreeSpots[i].inFront) drawPalm(TreeSpots[i], growth[i], trunk, leaf, leaf2, shadow)
    drawWell(cx, h * 0.635f, w * 0.40f, h * 0.135f, water, stone, stoneLight, stoneDark, shaft, waterCol, waterLight, shadow)
    for (i in TreeSpots.indices) if (TreeSpots[i].inFront) drawPalm(TreeSpots[i], growth[i], trunk, leaf, leaf2, shadow)

    // the water that is on its way down, and the rings it leaves behind
    val rimY = h * 0.635f
    val dropR = (w * 0.009f).coerceAtLeast(1.6f)
    for (p in drops) {
        val t = p * p
        val x = cx + sin(p * 7f) * w * 0.03f
        val y = h * 0.03f + (rimY - h * 0.03f) * t
        drawCircle(waterCol, radius = dropR, center = Offset(x, y))
    }
    for (p in ripples) {
        drawCircle(
            waterLight.copy(alpha = (1f - p) * 0.55f),
            radius = w * 0.11f * p,
            center = Offset(cx, rimY),
            style = Stroke(width = 1.6f.dp.toPx())
        )
    }

    if (rain > 0.02f) {
        // two clouds, and the rain falling out of them
        drawOval(
            Color.White.copy(alpha = 0.16f * rain),
            topLeft = Offset(w * 0.10f, h * 0.02f),
            size = Size(w * 0.34f, h * 0.075f)
        )
        drawOval(
            Color.White.copy(alpha = 0.13f * rain),
            topLeft = Offset(w * 0.55f, h * -0.01f),
            size = Size(w * 0.38f, h * 0.085f)
        )
        val rainCount = 70
        for (i in 0 until rainCount) {
            val seed = (i * 0.618f) % 1f
            val y = ((seconds * 1.15f + seed) % 1f) * h
            val x = ((i * 0.377f + seed * 0.5f) % 1f) * w
            drawLine(
                waterLight.copy(alpha = 0.42f * rain),
                Offset(x, y),
                Offset(x - w * 0.012f, y + h * 0.045f),
                strokeWidth = 1.4f.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawPalm(
    spot: TreeSpot,
    grow: Float,
    trunk: Color,
    leaf: Color,
    leaf2: Color,
    shadow: Color
) {
    val s = spot.scale * grow
    if (s < 0.02f) return
    val baseX = spot.x * size.width
    val baseY = spot.y * size.height
    val trunkH = size.height * 0.125f * s
    val topX = baseX - size.width * 0.012f * s
    val topY = baseY - trunkH

    drawOval(
        shadow,
        topLeft = Offset(baseX - size.width * 0.06f * s, baseY - size.height * 0.006f),
        size = Size(size.width * 0.12f * s, size.height * 0.016f * s)
    )
    drawLine(
        trunk, Offset(baseX, baseY), Offset(topX, topY),
        strokeWidth = (3.2f * s).dp.toPx(), cap = StrokeCap.Round
    )
    // six fronds fanning out of the crown and drooping at the tips
    val frond = size.height * 0.105f * s
    for (k in 0 until 6) {
        val a = -PI * 0.93 + k * PI * 0.172
        val ex = topX + (cos(a) * frond).toFloat()
        val ey = topY + (sin(a) * frond * 0.62).toFloat() + frond * 0.16f
        drawLine(
            if (k % 2 == 0) leaf else leaf2, Offset(topX, topY), Offset(ex, ey),
            strokeWidth = (2.6f * s).dp.toPx(), cap = StrokeCap.Round
        )
    }
    drawCircle(leaf, radius = (2.2f * s).dp.toPx(), center = Offset(topX, topY))
}

private fun DrawScope.drawWell(
    cx: Float,
    rimY: Float,
    wellW: Float,
    bodyH: Float,
    water: Float,
    stone: Color,
    stoneLight: Color,
    stoneDark: Color,
    shaft: Color,
    waterCol: Color,
    waterLight: Color,
    shadow: Color
) {
    val rimH = wellW * 0.34f
    drawOval(
        shadow,
        topLeft = Offset(cx - wellW * 0.56f, rimY + bodyH * 0.72f),
        size = Size(wellW * 1.12f, rimH * 0.7f)
    )
    val body = Path().apply {
        moveTo(cx - wellW * 0.5f, rimY)
        lineTo(cx - wellW * 0.42f, rimY + bodyH)
        quadraticBezierTo(cx, rimY + bodyH + rimH * 0.55f, cx + wellW * 0.42f, rimY + bodyH)
        lineTo(cx + wellW * 0.5f, rimY)
        close()
    }
    drawPath(body, stone)
    // a couple of stone courses so the wall reads as built, not painted
    for (k in 1..2) {
        val yy = rimY + bodyH * (0.34f * k)
        val halfW = wellW * (0.5f - 0.06f * k)
        drawLine(
            stoneDark.copy(alpha = 0.5f),
            Offset(cx - halfW, yy), Offset(cx + halfW, yy),
            strokeWidth = 1f.dp.toPx()
        )
    }
    drawOval(stoneLight, topLeft = Offset(cx - wellW * 0.5f, rimY - rimH * 0.5f), size = Size(wellW, rimH))
    val shaftW = wellW * 0.84f
    val shaftH = rimH * 0.78f
    drawOval(shaft, topLeft = Offset(cx - shaftW * 0.5f, rimY - shaftH * 0.5f), size = Size(shaftW, shaftH))
    // the water climbs toward the rim as he counts
    val k = 0.34f + 0.66f * water.coerceIn(0f, 1f)
    val wW = shaftW * k
    val wH = shaftH * k
    drawOval(waterCol, topLeft = Offset(cx - wW * 0.5f, rimY - wH * 0.5f), size = Size(wW, wH))
    drawOval(
        waterLight.copy(alpha = 0.65f),
        topLeft = Offset(cx - wW * 0.34f, rimY - wH * 0.34f),
        size = Size(wW * 0.34f, wH * 0.24f)
    )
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
                    "استغفر وازرع نخلة حوالين البير",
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
