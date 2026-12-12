package com.soliman.noor

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What grows around the well: palms and other trees, so the grove is a mix, not a row of palms. */
internal enum class Kind { PALM, OLIVE, CYPRESS, BROAD, BUSH }

/**
 * One planting place: where it stands (fractions of the scene), how big it grows, whether it
 * stands in front of the well, which species it is, and two small variations (mirroring and a
 * tone shift) so two of the same species never look stamped from one shape.
 */
internal class TreeSpot(
    val x: Float,
    val y: Float,
    val scale: Float,
    val inFront: Boolean,
    val kind: Kind,
    val flip: Boolean = false,
    val tone: Float = 0f
)

/** Far ones first (small, behind the well), then the near ones that grow over the front ground. */
internal val TreeSpots = listOf(
    TreeSpot(0.095f, 0.578f, 0.70f, false, Kind.PALM, tone = 0.35f),
    TreeSpot(0.235f, 0.612f, 0.86f, false, Kind.OLIVE, tone = 0.10f),
    TreeSpot(0.352f, 0.566f, 0.62f, false, Kind.CYPRESS, tone = 0.20f),
    TreeSpot(0.455f, 0.598f, 0.52f, false, Kind.BUSH, tone = 0.30f),
    TreeSpot(0.632f, 0.566f, 0.62f, false, Kind.PALM, flip = true, tone = 0.20f),
    TreeSpot(0.762f, 0.612f, 0.86f, false, Kind.BROAD, tone = 0.15f),
    TreeSpot(0.898f, 0.578f, 0.70f, false, Kind.CYPRESS, flip = true, tone = 0.05f),
    TreeSpot(0.052f, 0.742f, 0.90f, true, Kind.OLIVE, tone = 0.20f),
    TreeSpot(0.948f, 0.742f, 0.90f, true, Kind.PALM, flip = true, tone = 0.15f),
    TreeSpot(0.168f, 0.842f, 1.06f, true, Kind.BROAD, tone = 0.05f),
    TreeSpot(0.836f, 0.842f, 1.06f, true, Kind.CYPRESS, flip = true, tone = 0.25f),
    TreeSpot(0.302f, 0.938f, 1.24f, true, Kind.PALM, tone = 0.25f),
    TreeSpot(0.700f, 0.938f, 1.24f, true, Kind.OLIVE, flip = true, tone = 0.15f),
    TreeSpot(0.448f, 0.998f, 1.34f, true, Kind.BUSH, tone = 0.10f),
    TreeSpot(0.566f, 0.998f, 1.34f, true, Kind.BROAD, flip = true, tone = 0.20f)
)

/** Every colour the scene uses, so light and night are two designed sets rather than an inversion. */
internal class OasisPalette(
    val skyTop: Color,
    val skyBottom: Color,
    val haze: Color,
    val duneFar: Color,
    val duneNear: Color,
    val sand: Color,
    val sandDark: Color,
    val sandLight: Color,
    val grass: Color,
    val grassDark: Color,
    val stone: Color,
    val stoneLight: Color,
    val stoneDark: Color,
    val mortar: Color,
    val moss: Color,
    val water: Color,
    val waterDeep: Color,
    val waterLight: Color,
    val trunk: Color,
    val trunkDark: Color,
    val leafA: Color,
    val leafB: Color,
    val leafC: Color,
    val shadow: Color,
    val sun: Color,
    val sunGlow: Color,
    val star: Color,
    val vignette: Color
)

internal fun oasisPalette(dark: Boolean): OasisPalette = if (dark) OasisPalette(
    skyTop = Color(0xFF07110E),
    skyBottom = Color(0xFF1B3A30),
    haze = Color(0x1A9FD9B6),
    duneFar = Color(0xFF16271F),
    duneNear = Color(0xFF1D3327),
    sand = Color(0xFF243428),
    sandDark = Color(0xFF1A271F),
    sandLight = Color(0xFF31463A),
    grass = Color(0xFF2F6B47),
    grassDark = Color(0xFF23533A),
    stone = Color(0xFF46564A),
    stoneLight = Color(0xFF5E7160),
    stoneDark = Color(0xFF2E3B32),
    mortar = Color(0xFF22302A),
    moss = Color(0xFF3E7A57),
    water = Color(0xFF2E7E8F),
    waterDeep = Color(0xFF17414C),
    waterLight = Color(0xFF6FC2D2),
    trunk = Color(0xFF6B563C),
    trunkDark = Color(0xFF453627),
    leafA = Color(0xFF2C6647),
    leafB = Color(0xFF3C8A5E),
    leafC = Color(0xFF57A97A),
    shadow = Color(0x66000000),
    sun = Color(0xFFEDEFE2),
    sunGlow = Color(0x22CFE8DC),
    star = Color(0xFFDCEFE4),
    vignette = Color(0x55000000)
) else OasisPalette(
    skyTop = Color(0xFFE9F4EC),
    skyBottom = Color(0xFFFCF8EC),
    haze = Color(0x66FFFFFF),
    duneFar = Color(0xFFD2E1D3),
    duneNear = Color(0xFFE1EAD6),
    sand = Color(0xFFEAE0C6),
    sandDark = Color(0xFFD6C8A8),
    sandLight = Color(0xFFF5EED8),
    grass = Color(0xFF8CC89A),
    grassDark = Color(0xFF6FAF80),
    stone = Color(0xFFCFC5AC),
    stoneLight = Color(0xFFE8E0CC),
    stoneDark = Color(0xFFAEA38B),
    mortar = Color(0xFF9A9078),
    moss = Color(0xFF7FB08C),
    water = Color(0xFF4FA8C4),
    waterDeep = Color(0xFF2B7A96),
    waterLight = Color(0xFFB2E2F0),
    trunk = Color(0xFF8B6C48),
    trunkDark = Color(0xFF6A5033),
    leafA = Color(0xFF2E6B4F),
    leafB = Color(0xFF3E8563),
    leafC = Color(0xFF57A97A),
    shadow = Color(0x1F1B2A22),
    sun = Color(0xFFFFE9A6),
    sunGlow = Color(0x40FFD98A),
    star = Color(0x00000000),
    vignette = Color(0x14000000)
)

/** A point on a quadratic curve, so drops and the pour can ride the same path they are drawn on. */
/** A point on a cubic curve, for the water running from the well to a new planting. */
internal fun cbez(
    x0: Float, y0: Float, x1: Float, y1: Float,
    x2: Float, y2: Float, x3: Float, y3: Float, u: Float
): Offset {
    val m = 1f - u
    val a = m * m * m
    val b = 3f * m * m * u
    val c = 3f * m * u * u
    val d = u * u * u
    return Offset(a * x0 + b * x1 + c * x2 + d * x3, a * y0 + b * y1 + c * y2 + d * y3)
}

internal fun qbez(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, u: Float): Offset {
    val a = (1f - u) * (1f - u)
    val b = 2f * (1f - u) * u
    val c = u * u
    return Offset(a * x0 + b * x1 + c * x2, a * y0 + b * y1 + c * y2)
}

/**
 * The whole scene: sky and light, the dunes and the ground, the trees behind the well, the well
 * with its water, the trees in front of it, the water leaving the well for a new planting, the
 * drops, and the rain. Everything is drawn from the scene size, so it holds at any width.
 */
internal fun DrawScope.drawOasis(
    p: OasisPalette,
    water: Float,
    green: Float,
    rain: Float,
    growth: FloatArray,
    drops: List<Float>,
    ripples: List<Float>,
    pour: Float,
    pourSpot: Int,
    seconds: Float
) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val horizon = h * 0.545f

    drawRect(Brush.verticalGradient(listOf(p.skyTop, p.skyBottom), 0f, h * 0.72f))

    drawSkyLight(p, w, h, horizon, seconds)
    drawDunes(p, w, h, horizon, green)
    drawGround(p, w, h, horizon, green)

    for (i in TreeSpots.indices) {
        if (!TreeSpots[i].inFront && growth[i] > 0.02f) {
            drawTree(TreeSpots[i], growth[i], p, far = true)
        }
    }

    val surfaceY = drawWell(p, cx, h * 0.632f, w * 0.42f, h * 0.125f, water, seconds)

    for (i in TreeSpots.indices) {
        if (TreeSpots[i].inFront && growth[i] > 0.02f) {
            drawTree(TreeSpots[i], growth[i], p, far = false)
        }
    }

    // the water the full well gives up when a hundred is reached: it runs to the new planting
    if (pour > 0f && pour < 1f && pourSpot in TreeSpots.indices) {
        val spot = TreeSpots[pourSpot]
        val tx = spot.x * w
        val ty = spot.y * h
        val side = if (tx >= cx) 1f else -1f
        val sx = cx + side * w * 0.20f
        val sy = h * 0.632f - h * 0.020f
        val c1x = sx + side * w * 0.07f
        val c1y = sy - h * 0.030f
        val c2x = tx - side * w * 0.06f
        val c2y = ty - h * 0.100f
        val arc = 1f - pour
        val stream = Path().apply {
            moveTo(sx, sy)
            cubicTo(c1x, c1y, c2x, c2y, tx, ty)
        }
        drawPath(
            stream,
            p.water.copy(alpha = 0.50f * arc),
            style = Stroke(width = (3.4f * arc).dp.toPx().coerceAtLeast(0.8f), cap = StrokeCap.Round)
        )
        for (k in 0 until 9) {
            val u = ((pour * 1.6f) + k / 9f) % 1f
            val pt = cbez(sx, sy, c1x, c1y, c2x, c2y, tx, ty, u)
            drawCircle(p.waterLight.copy(alpha = 0.85f * arc), radius = w * 0.006f, center = pt)
        }
        drawOval(
            p.waterLight.copy(alpha = (1f - pour) * 0.5f),
            topLeft = Offset(tx - w * 0.05f * pour, ty - h * 0.012f * pour),
            size = Size(w * 0.10f * pour, h * 0.024f * pour),
            style = Stroke(width = 1.4f.dp.toPx())
        )
    }

    // a drop on its way down, and the ring it leaves on the water
    val dropR = (w * 0.0085f).coerceAtLeast(1.6f)
    for (p0 in drops) {
        val t = p0 * p0
        val x = cx + sin(p0 * 6.4f) * w * 0.018f
        val y = h * 0.03f + (surfaceY - h * 0.03f) * t
        drawCircle(p.water.copy(alpha = 0.55f), radius = dropR * 1.9f, center = Offset(x, y + dropR * 2f))
        drawCircle(p.waterLight, radius = dropR, center = Offset(x, y))
    }
    for (r in ripples) {
        val rr = w * 0.085f * r
        drawOval(
            p.waterLight.copy(alpha = (1f - r) * 0.5f),
            topLeft = Offset(cx - rr, surfaceY - rr * 0.34f),
            size = Size(rr * 2f, rr * 0.68f),
            style = Stroke(width = 1.3f.dp.toPx())
        )
    }

    if (rain > 0.02f) drawRain(p, w, h, rain, seconds)

    drawRect(
        Brush.radialGradient(
            listOf(Color.Transparent, p.vignette),
            center = Offset(cx, h * 0.52f),
            radius = w * 0.92f
        )
    )
}

/** Sky: stars or a sun, the glow around it, the haze sitting on the horizon, and two soft clouds. */
internal fun DrawScope.drawSkyLight(p: OasisPalette, w: Float, h: Float, horizon: Float, seconds: Float) {
    val night = p.star.alpha > 0.01f
    if (night) {
        for (i in 0 until 26) {
            val sx = ((i * 0.618f) % 1f) * w
            val sy = ((i * 0.371f) % 1f) * horizon * 0.86f
            val tw = 0.45f + 0.55f * sin(seconds * 0.9f + i)
            drawCircle(
                p.star.copy(alpha = 0.30f + 0.35f * tw),
                radius = (w * 0.0035f) * (0.7f + 0.6f * tw),
                center = Offset(sx, sy)
            )
        }
    }
    val lx = w * 0.795f
    val ly = h * 0.145f
    drawCircle(
        Brush.radialGradient(
            listOf(p.sunGlow, Color.Transparent),
            center = Offset(lx, ly),
            radius = w * 0.24f
        ),
        radius = w * 0.24f,
        center = Offset(lx, ly)
    )
    drawCircle(p.sun, radius = w * 0.058f, center = Offset(lx, ly))
    if (night) {
        // a crescent: the moon's own sky-coloured bite out of its upper right
        drawCircle(p.skyTop, radius = w * 0.050f, center = Offset(lx + w * 0.028f, ly - h * 0.012f))
    } else {
        drawCircle(Color.White.copy(alpha = 0.35f), radius = w * 0.030f, center = Offset(lx - w * 0.014f, ly - h * 0.012f))
    }

    // haze lying on the horizon, so the far trees sit in air instead of on a hard line
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, p.haze, Color.Transparent),
            horizon - h * 0.10f,
            horizon + h * 0.04f
        ),
        topLeft = Offset(0f, horizon - h * 0.10f),
        size = Size(w, h * 0.14f)
    )

    val cloud = if (night) Color(0xFF22463A) else Color.White
    val ca = if (night) 0.55f else 0.72f
    drawOval(cloud.copy(alpha = ca * 0.7f), topLeft = Offset(w * 0.08f, h * 0.075f), size = Size(w * 0.24f, h * 0.038f))
    drawOval(cloud.copy(alpha = ca * 0.85f), topLeft = Offset(w * 0.15f, h * 0.058f), size = Size(w * 0.16f, h * 0.040f))
    drawOval(cloud.copy(alpha = ca * 0.55f), topLeft = Offset(w * 0.55f, h * 0.115f), size = Size(w * 0.19f, h * 0.030f))
}

/** Two ranges of dunes, the far one in haze and the near one catching the light on its ridge. */
internal fun DrawScope.drawDunes(p: OasisPalette, w: Float, h: Float, horizon: Float, green: Float) {
    val far = Path().apply {
        moveTo(0f, horizon + h * 0.01f)
        cubicTo(w * 0.18f, horizon - h * 0.085f, w * 0.34f, horizon - h * 0.055f, w * 0.50f, horizon - h * 0.012f)
        cubicTo(w * 0.66f, horizon + h * 0.030f, w * 0.80f, horizon - h * 0.070f, w, horizon - h * 0.028f)
        lineTo(w, horizon + h * 0.16f)
        lineTo(0f, horizon + h * 0.16f)
        close()
    }
    drawPath(far, Brush.verticalGradient(listOf(p.duneFar, p.duneNear), horizon - h * 0.09f, horizon + h * 0.14f))

    val near = Path().apply {
        moveTo(0f, horizon + h * 0.045f)
        cubicTo(w * 0.22f, horizon - h * 0.010f, w * 0.40f, horizon + h * 0.048f, w * 0.58f, horizon + h * 0.020f)
        cubicTo(w * 0.74f, horizon - h * 0.005f, w * 0.88f, horizon + h * 0.050f, w, horizon + h * 0.026f)
        lineTo(w, horizon + h * 0.18f)
        lineTo(0f, horizon + h * 0.18f)
        close()
    }
    drawPath(near, Brush.verticalGradient(listOf(p.sandLight, p.sand), horizon, horizon + h * 0.12f))
    drawPath(
        near,
        p.sandLight.copy(alpha = if (green > 0.05f) 0.25f else 0.55f),
        style = Stroke(width = 1.2f.dp.toPx())
    )
}

/** The ground the trees stand on: sand with its ripples and pebbles, turned green after the rain. */
internal fun DrawScope.drawGround(p: OasisPalette, w: Float, h: Float, horizon: Float, green: Float) {
    val top = horizon + h * 0.055f
    val ground = Path().apply {
        moveTo(0f, top)
        cubicTo(w * 0.30f, horizon + h * 0.010f, w * 0.70f, horizon + h * 0.012f, w, top)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(ground, Brush.verticalGradient(listOf(p.sand, p.sandLight, p.sand), top, h))
    if (green > 0.01f) {
        drawPath(
            ground,
            Brush.verticalGradient(
                listOf(p.grass.copy(alpha = green * 0.90f), p.grassDark.copy(alpha = green * 0.92f)),
                top, h
            )
        )
    }
    // ripples of sand, and the small stones lying in it
    for (i in 0 until 5) {
        val y = top + h * (0.06f + 0.075f * i)
        val inset = w * (0.05f + 0.03f * i)
        val ripple = Path().apply {
            moveTo(inset, y)
            quadraticBezierTo(w * 0.5f, y - h * (0.018f - 0.002f * i), w - inset, y + h * 0.004f)
        }
        drawPath(
            ripple,
            (if (green > 0.4f) p.grassDark else p.sandDark).copy(alpha = 0.30f),
            style = Stroke(width = 1.4f.dp.toPx(), cap = StrokeCap.Round)
        )
    }
    for (i in 0 until 9) {
        val px = w * (0.06f + ((i * 0.271f) % 0.88f))
        val py = top + h * (0.05f + ((i * 0.173f) % 0.42f))
        drawOval(
            p.sandDark.copy(alpha = 0.35f),
            topLeft = Offset(px, py),
            size = Size(w * 0.014f, w * 0.008f)
        )
    }
    // tufts of grass standing in the sand, so the ground is not a bare sheet
    for (i in 0 until 6) {
        val tx = w * (0.10f + ((i * 0.317f) % 0.80f))
        val ty = top + h * (0.09f + ((i * 0.263f) % 0.54f))
        val th = h * (0.010f + 0.004f * (i % 3))
        val blade = if (green > 0.4f) p.grassDark else p.leafB
        for (k in 0 until 3) {
            val bx = tx + (k - 1) * w * 0.006f
            val lean = (k - 1) * w * 0.009f
            drawLine(
                blade.copy(alpha = 0.42f),
                Offset(bx, ty), Offset(bx + lean, ty - th),
                strokeWidth = 1.2f.dp.toPx(), cap = StrokeCap.Round
            )
        }
    }
}

/** Ten seconds of rain: two heavy clouds and the streaks falling out of them. */
internal fun DrawScope.drawRain(p: OasisPalette, w: Float, h: Float, rain: Float, seconds: Float) {
    drawOval(
        Color(0xFF5C6E72).copy(alpha = 0.22f * rain),
        topLeft = Offset(w * 0.06f, h * 0.015f),
        size = Size(w * 0.42f, h * 0.085f)
    )
    drawOval(
        Color(0xFF5C6E72).copy(alpha = 0.18f * rain),
        topLeft = Offset(w * 0.52f, h * -0.005f),
        size = Size(w * 0.44f, h * 0.095f)
    )
    for (i in 0 until 74) {
        val seed = (i * 0.618f) % 1f
        val y = ((seconds * 1.15f + seed) % 1f) * h
        val x = ((i * 0.377f + seed * 0.5f) % 1f) * w
        drawLine(
            p.waterLight.copy(alpha = 0.40f * rain),
            Offset(x, y),
            Offset(x - w * 0.010f, y + h * 0.042f),
            strokeWidth = 1.4f.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/**
 * The well: stone courses under a lit rim, a dark shaft, and the water standing inside it at the
 * level his counting has reached. Returns the y of the water surface, so drops and rings land on
 * the water and not on the rim.
 */
internal fun DrawScope.drawWell(
    p: OasisPalette,
    cx: Float,
    rimY: Float,
    wellW: Float,
    bodyH: Float,
    water: Float,
    seconds: Float
): Float {
    val rimH = wellW * 0.30f
    val shaftW = wellW * 0.76f
    val shaftH = rimH * 0.74f
    val baseY = rimY + bodyH

    // the shadow it throws on the sand, soft at the edge and darker under the stone
    drawOval(
        p.shadow.copy(alpha = p.shadow.alpha * 0.45f),
        topLeft = Offset(cx - wellW * 0.62f, baseY - rimH * 0.34f),
        size = Size(wellW * 1.24f, rimH * 1.05f)
    )
    drawOval(
        p.shadow.copy(alpha = p.shadow.alpha * 0.70f),
        topLeft = Offset(cx - wellW * 0.50f, baseY - rimH * 0.26f),
        size = Size(wellW * 1.00f, rimH * 0.80f)
    )

    val body = Path().apply {
        moveTo(cx - wellW * 0.50f, rimY)
        lineTo(cx - wellW * 0.425f, baseY)
        quadraticBezierTo(cx, baseY + rimH * 0.52f, cx + wellW * 0.425f, baseY)
        lineTo(cx + wellW * 0.50f, rimY)
        close()
    }
    drawPath(
        body,
        Brush.horizontalGradient(
            listOf(p.stoneDark, p.stone, p.stoneLight, p.stone, p.stoneDark),
            cx - wellW * 0.5f,
            cx + wellW * 0.5f
        )
    )

    // stone courses: four rows of blocks, each row's joints offset from the one above
    for (row in 0 until 4) {
        val y = rimY + bodyH * (0.20f + 0.20f * row)
        val halfW = wellW * (0.485f - 0.020f * row)
        drawLine(
            p.mortar.copy(alpha = 0.55f),
            Offset(cx - halfW, y), Offset(cx + halfW, y),
            strokeWidth = 1.2f.dp.toPx()
        )
        val joints = if (row % 2 == 0) 3 else 2
        for (j in 1..joints) {
            val fx = if (joints == 3) -0.30f + 0.30f * j else -0.20f + 0.40f * j
            val jx = cx + halfW * fx
            drawLine(
                p.mortar.copy(alpha = 0.35f),
                Offset(jx, y), Offset(jx, y + bodyH * 0.20f),
                strokeWidth = 1f.dp.toPx()
            )
        }
    }
    // the lit left edge and the shaded right edge, so the wall reads as round
    drawPath(
        Path().apply {
            moveTo(cx - wellW * 0.50f, rimY)
            lineTo(cx - wellW * 0.425f, baseY)
            quadraticBezierTo(cx - wellW * 0.22f, baseY + rimH * 0.36f, cx - wellW * 0.10f, baseY + rimH * 0.30f)
            lineTo(cx - wellW * 0.16f, rimY)
            close()
        },
        p.stoneLight.copy(alpha = 0.35f)
    )

    // moss and two stones where the wall meets the sand
    for (i in 0 until 3) {
        val mx = cx + wellW * (-0.34f + 0.34f * i)
        val my = baseY + rimH * (0.17f + 0.04f * (i % 2))
        drawOval(
            p.moss.copy(alpha = 0.32f),
            topLeft = Offset(mx - wellW * 0.055f, my - rimH * 0.045f),
            size = Size(wellW * 0.11f, rimH * 0.09f)
        )
    }
    drawOval(p.stone.copy(alpha = 0.9f), topLeft = Offset(cx + wellW * 0.44f, baseY - rimH * 0.06f), size = Size(wellW * 0.12f, rimH * 0.14f))
    drawOval(p.stoneDark.copy(alpha = 0.7f), topLeft = Offset(cx - wellW * 0.58f, baseY + rimH * 0.02f), size = Size(wellW * 0.09f, rimH * 0.11f))

    // the rim, and the shaft inside it
    drawOval(
        Brush.verticalGradient(
            listOf(p.stoneLight, p.stone, p.stoneDark),
            rimY - rimH * 0.5f, rimY + rimH * 0.5f
        ),
        topLeft = Offset(cx - wellW * 0.5f, rimY - rimH * 0.5f),
        size = Size(wellW, rimH)
    )
    drawOval(
        p.stoneLight.copy(alpha = 0.85f),
        topLeft = Offset(cx - wellW * 0.5f, rimY - rimH * 0.5f),
        size = Size(wellW, rimH),
        style = Stroke(width = 1.6f.dp.toPx())
    )
    val shaft = Path().apply {
        addOval(Rect(cx - shaftW * 0.5f, rimY - shaftH * 0.5f, cx + shaftW * 0.5f, rimY + shaftH * 0.5f))
    }
    drawPath(
        shaft,
        Brush.verticalGradient(
            listOf(p.stoneDark, Color(0xFF1A241E)),
            rimY - shaftH * 0.5f, rimY + shaftH * 0.5f
        )
    )
    // a dry bottom, so an empty well looks like stone and not a hole
    drawOval(
        p.sandDark.copy(alpha = 0.85f),
        topLeft = Offset(cx - shaftW * 0.42f, rimY + shaftH * 0.24f),
        size = Size(shaftW * 0.84f, shaftH * 0.42f)
    )

    val level = water.coerceIn(0f, 1f)
    val surfaceY = (rimY + shaftH * 0.5f) - level * shaftH * 0.88f
    if (level > 0.004f) {
        clipPath(shaft) {
            drawRect(
                Brush.verticalGradient(
                    listOf(p.water, p.waterDeep),
                    surfaceY, rimY + shaftH * 0.5f
                ),
                topLeft = Offset(cx - shaftW * 0.5f, surfaceY),
                size = Size(shaftW, rimY + shaftH * 0.5f - surfaceY + 1f)
            )
            drawOval(
                Brush.verticalGradient(
                    listOf(p.waterLight, p.water),
                    surfaceY - shaftH * 0.16f, surfaceY + shaftH * 0.16f
                ),
                topLeft = Offset(cx - shaftW * 0.49f, surfaceY - shaftH * 0.16f),
                size = Size(shaftW * 0.98f, shaftH * 0.32f)
            )
            // the light sitting on the water, and the slow rings on it
            drawOval(
                p.waterLight.copy(alpha = 0.80f),
                topLeft = Offset(cx - shaftW * 0.30f, surfaceY - shaftH * 0.09f),
                size = Size(shaftW * 0.26f, shaftH * 0.08f)
            )
            val pulse = 0.55f + 0.45f * sin(seconds * 1.4f)
            drawOval(
                p.waterLight.copy(alpha = 0.28f * pulse),
                topLeft = Offset(cx - shaftW * 0.34f, surfaceY - shaftH * 0.12f),
                size = Size(shaftW * 0.68f, shaftH * 0.24f),
                style = Stroke(width = 1f.dp.toPx())
            )
        }
    }
    return surfaceY
}

/** One planting, in its own species, size and facing. */
internal fun DrawScope.drawTree(spot: TreeSpot, grow: Float, p: OasisPalette, far: Boolean) {
    val s = spot.scale * grow
    if (s < 0.02f) return
    val x = spot.x * size.width
    val baseY = spot.y * size.height
    val alpha = if (far) 0.94f else 1f

    // the shadow on the sand under it
    drawOval(
        p.shadow.copy(alpha = p.shadow.alpha * (if (far) 0.7f else 1f)),
        topLeft = Offset(x - size.width * 0.062f * s, baseY - size.height * 0.007f * s),
        size = Size(size.width * 0.124f * s, size.height * 0.017f * s)
    )

    when (spot.kind) {
        Kind.PALM -> drawPalm(x, baseY, s, spot.flip, p, alpha)
        Kind.OLIVE -> drawLeafy(x, baseY, s, spot.flip, p, alpha, wide = false)
        Kind.BROAD -> drawLeafy(x, baseY, s, spot.flip, p, alpha, wide = true)
        Kind.CYPRESS -> drawCypress(x, baseY, s, spot.flip, p, alpha)
        Kind.BUSH -> drawBush(x, baseY, s, p, alpha)
    }
}

/** A date palm: a leaning trunk with its rings, a crown of drooping fronds, and a cluster of dates. */
private fun DrawScope.drawPalm(x: Float, baseY: Float, s: Float, flip: Boolean, p: OasisPalette, alpha: Float) {
    val w = size.width
    val h = size.height
    val dir = if (flip) -1f else 1f
    val trunkH = h * 0.140f * s
    val topX = x + dir * w * 0.018f * s
    val topY = baseY - trunkH
    val bw = (3.6f * s).dp.toPx().coerceAtLeast(1.4f)

    val trunk = Path().apply {
        moveTo(x - bw * 0.55f, baseY)
        quadraticBezierTo(x - bw * 0.35f + dir * w * 0.006f * s, baseY - trunkH * 0.55f, topX - bw * 0.34f, topY)
        lineTo(topX + bw * 0.34f, topY)
        quadraticBezierTo(x + bw * 0.55f + dir * w * 0.006f * s, baseY - trunkH * 0.55f, x + bw * 0.62f, baseY)
        close()
    }
    drawPath(
        trunk,
        Brush.horizontalGradient(
            listOf(p.trunkDark, p.trunk, p.trunkDark),
            x - bw, x + bw
        ),
        alpha = alpha
    )
    for (k in 1..4) {
        val fy = baseY - trunkH * (0.18f * k)
        val fx = x + dir * w * 0.004f * s * k
        drawLine(
            p.trunkDark.copy(alpha = 0.45f * alpha),
            Offset(fx - bw * 0.34f, fy), Offset(fx + bw * 0.34f, fy),
            strokeWidth = (1.1f * s).dp.toPx().coerceAtLeast(0.6f)
        )
    }

    // the crown: nine fronds fanning out and drooping at their tips, over five shorter darker
    // ones, so the crown has depth instead of reading as a flat fan
    val frond = h * 0.112f * s
    for (k in 0 until 5) {
        frondArc(topX, topY, (-PI * 0.78 + k * PI * 0.155).toFloat(), frond * 0.58f, (2.4f * s).dp.toPx(), p.leafA, alpha)
    }
    for (k in 0 until 9) {
        val a = (-PI * 0.93 + k * PI * 0.107).toFloat()
        val leaf = when (k % 3) {
            0 -> p.leafC
            1 -> p.leafB
            else -> p.leafA
        }
        frondArc(topX, topY, a, frond * (0.84f + 0.16f * ((k * 37) % 7) / 6f), (3.2f * s).dp.toPx(), leaf, alpha)
    }
    // dates hanging under the crown
    for (k in 0 until 3) {
        drawCircle(
            Color(0xFFC08A2E).copy(alpha = 0.92f * alpha),
            radius = (1.9f * s).dp.toPx().coerceAtLeast(0.9f),
            center = Offset(topX + (k - 1) * (2.4f * s).dp.toPx(), topY + frond * 0.16f + k * (1.2f * s).dp.toPx())
        )
    }
    drawCircle(p.leafA.copy(alpha = alpha), radius = (2.2f * s).dp.toPx().coerceAtLeast(1f), center = Offset(topX, topY))
}

/** One palm frond: a curved, thick blade that arches out of the crown and droops at its tip. */
private fun DrawScope.frondArc(
    cx: Float,
    cy: Float,
    a: Float,
    len: Float,
    width: Float,
    color: Color,
    alpha: Float
) {
    val ca = cos(a)
    val sa = sin(a)
    val ex = cx + ca * len
    val ey = cy + sa * len * 0.52f + len * 0.30f
    val mx = cx + ca * len * 0.56f - sa * len * 0.10f
    val my = cy + sa * len * 0.32f - len * 0.20f
    val path = Path().apply {
        moveTo(cx, cy)
        quadraticBezierTo(mx, my, ex, ey)
    }
    drawPath(path, color, alpha = alpha, style = Stroke(width = width.coerceAtLeast(0.8f), cap = StrokeCap.Round))
}

/** An olive or a broad leafy tree: a short trunk and a crown of overlapping blobs, lit from one side. */
private fun DrawScope.drawLeafy(
    x: Float,
    baseY: Float,
    s: Float,
    flip: Boolean,
    p: OasisPalette,
    alpha: Float,
    wide: Boolean
) {
    val w = size.width
    val h = size.height
    val dir = if (flip) -1f else 1f
    val trunkH = h * (if (wide) 0.072f else 0.052f) * s
    val bw = (3.2f * s).dp.toPx().coerceAtLeast(1.2f)
    val topY = baseY - trunkH

    drawPath(
        Path().apply {
            moveTo(x - bw * 0.55f, baseY)
            lineTo(x - bw * 0.30f, topY)
            lineTo(x + bw * 0.30f, topY)
            lineTo(x + bw * 0.60f, baseY)
            close()
        },
        Brush.horizontalGradient(listOf(p.trunkDark, p.trunk, p.trunkDark), x - bw, x + bw),
        alpha = alpha
    )
    // two branches opening into the crown
    drawLine(p.trunkDark, Offset(x, topY + trunkH * 0.1f), Offset(x + dir * w * 0.018f * s, topY - h * 0.016f * s), strokeWidth = (1.8f * s).dp.toPx().coerceAtLeast(0.8f), cap = StrokeCap.Round)
    drawLine(p.trunkDark, Offset(x, topY + trunkH * 0.1f), Offset(x - dir * w * 0.014f * s, topY - h * 0.014f * s), strokeWidth = (1.6f * s).dp.toPx().coerceAtLeast(0.8f), cap = StrokeCap.Round)

    val cy = topY - h * (if (wide) 0.040f else 0.030f) * s
    val r = h * (if (wide) 0.058f else 0.044f) * s
    val blobs = if (wide) listOf(
        Triple(-0.85f, 0.10f, 0.62f), Triple(-0.40f, -0.30f, 0.74f), Triple(0.20f, -0.34f, 0.70f),
        Triple(0.78f, 0.06f, 0.60f), Triple(-0.10f, 0.22f, 0.80f), Triple(0.48f, 0.28f, 0.58f), Triple(-0.58f, 0.34f, 0.54f)
    ) else listOf(
        Triple(-0.70f, 0.12f, 0.66f), Triple(-0.24f, -0.34f, 0.72f), Triple(0.34f, -0.24f, 0.68f),
        Triple(0.68f, 0.16f, 0.58f), Triple(0.02f, 0.16f, 0.78f)
    )
    for ((dx, dy, rs) in blobs) {
        drawCircle(
            Brush.radialGradient(
                listOf(p.leafC, p.leafB, p.leafA),
                center = Offset(x + dx * r + r * 0.22f, cy + dy * r - r * 0.30f),
                radius = r * rs
            ),
            radius = r * rs,
            center = Offset(x + dx * r, cy + dy * r),
            alpha = alpha
        )
    }
    // the shadow under the crown, so it sits on the trunk instead of floating
    drawOval(
        p.leafA.copy(alpha = 0.45f * alpha),
        topLeft = Offset(x - r * 0.85f, cy + r * 0.30f),
        size = Size(r * 1.7f, r * 0.55f)
    )
}

/** A cypress: a tall narrow teardrop, darker on the shaded side. */
private fun DrawScope.drawCypress(x: Float, baseY: Float, s: Float, flip: Boolean, p: OasisPalette, alpha: Float) {
    val w = size.width
    val h = size.height
    val dir = if (flip) -1f else 1f
    val tall = h * 0.185f * s
    val halfW = w * 0.028f * s
    val apexY = baseY - tall

    drawPath(
        Path().apply {
            moveTo(x, apexY)
            quadraticBezierTo(x + halfW * 1.05f, baseY - tall * 0.48f, x + halfW * 0.62f, baseY)
            lineTo(x - halfW * 0.62f, baseY)
            quadraticBezierTo(x - halfW * 1.05f, baseY - tall * 0.48f, x, apexY)
            close()
        },
        Brush.verticalGradient(listOf(p.leafC, p.leafB, p.leafA), apexY, baseY),
        alpha = alpha
    )
    drawPath(
        Path().apply {
            moveTo(x, apexY + tall * 0.04f)
            quadraticBezierTo(x + dir * halfW * 0.92f, baseY - tall * 0.46f, x + dir * halfW * 0.56f, baseY)
            lineTo(x, baseY)
            close()
        },
        p.leafA.copy(alpha = 0.35f * alpha)
    )
    drawLine(
        p.trunkDark, Offset(x, baseY), Offset(x, baseY - tall * 0.06f),
        strokeWidth = (2f * s).dp.toPx().coerceAtLeast(0.9f), cap = StrokeCap.Round
    )
}

/** A low bush, for the gaps between the trees. */
private fun DrawScope.drawBush(x: Float, baseY: Float, s: Float, p: OasisPalette, alpha: Float) {
    val h = size.height
    val w = size.width
    val r = h * 0.030f * s
    val blobs = listOf(Triple(-0.75f, 0.06f, 0.78f), Triple(0.0f, -0.16f, 1.0f), Triple(0.72f, 0.10f, 0.72f))
    for ((dx, dy, rs) in blobs) {
        drawCircle(
            Brush.radialGradient(
                listOf(p.leafC, p.leafB, p.leafA),
                center = Offset(x + dx * r * 0.9f + r * 0.2f, baseY + dy * r - r * 0.4f),
                radius = r * rs
            ),
            radius = r * rs,
            center = Offset(x + dx * r * 0.9f, baseY + dy * r),
            alpha = alpha
        )
    }
    drawOval(
        p.sandDark.copy(alpha = 0.30f * alpha),
        topLeft = Offset(x - w * 0.035f * s, baseY - h * 0.004f * s),
        size = Size(w * 0.07f * s, h * 0.010f * s)
    )
}
