package com.soliman.noor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

/** One day of his prayer log, counted the way the report reads it. */
data class DayReport(
    val epoch: Long,
    val points: Int,
    val logged: Int,
    val onTime: Int,
    val jamaa: Int,
    val mosque: Int,
    val prayed: Int
)

/** The numbers behind صفحة التقارير, all read from the logs he already keeps. */
object ReportData {
    val DAYS_IN_PERIOD = 7
    const val PRAYERS_PER_DAY = 5
    val maxDailyPoints = 27 * PRAYERS_PER_DAY

    fun day(ctx: Context, epoch: Long): DayReport {
        val key = Tracker.dayKey(epoch)
        var points = 0
        var logged = 0
        var onTime = 0
        var jamaa = 0
        var mosque = 0
        var prayed = 0
        for ((id, _) in Tracker.PRAYERS) {
            val state = Tracker.get(ctx, key, id)
            points += Tracker.pointsFor(state)
            if (state > 0) logged++
            when (state) {
                Tracker.PRAYED -> prayed++
                1 -> onTime++
                2 -> jamaa++
                3 -> mosque++
            }
        }
        return DayReport(epoch, points, logged, onTime, jamaa, mosque, prayed)
    }

    fun range(ctx: Context, start: Long, end: Long): List<DayReport> {
        val out = ArrayList<DayReport>()
        var e = start
        while (e <= end) {
            out.add(day(ctx, e))
            e++
        }
        return out
    }

    /** The streak targets he works towards, smallest first. */
    private val goals = listOf(7, 30, 60, 100, 180, 365)

    fun nextGoal(streak: Int): Pair<Int, Int> {
        val target = goals.firstOrNull { it > streak } ?: (((streak / 365) + 1) * 365)
        return target to (target - streak)
    }

    fun performanceWord(percent: Int): String = when {
        percent >= 100 -> "كامل"
        percent >= 85 -> "ممتاز"
        percent >= 70 -> "جيد جدًا"
        percent >= 50 -> "جيد"
        percent >= 25 -> "محتاج مواظبة"
        else -> "البداية"
    }
}

/**
 * صفحة التقارير: how the last week actually went, from his own logs. Two periods to compare,
 * the average of the period, a bar for every day, his streak, the goal he is walking towards,
 * and a count of every kind of prayer he recorded.
 */
@Composable
fun ReportsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val today = remember { HijriCal.todayEpoch() }
    var period by remember { mutableIntStateOf(0) }

    val start = if (period == 0) today - (ReportData.DAYS_IN_PERIOD - 1) else today - 13
    val end = if (period == 0) today else today - 7
    val dataV = DataSignal.version
    val days = remember(period, dataV) { ReportData.range(ctx, start, end) }
    val streak = remember(period, dataV) { Tracker.streak(ctx) }
    val best = remember(period, dataV) { Tracker.bestStreak(ctx) }

    val total = ReportData.DAYS_IN_PERIOD * ReportData.PRAYERS_PER_DAY
    val logged = days.sumOf { it.logged }
    val points = days.sumOf { it.points }
    val onTime = days.sumOf { it.onTime }
    val jamaa = days.sumOf { it.jamaa }
    val mosque = days.sumOf { it.mosque }
    val prayed = days.sumOf { it.prayed }
    val percent = (logged * 100 / total).coerceIn(0, 100)
    val (goal, remaining) = ReportData.nextGoal(streak)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Rounded.ChevronRight, contentDescription = "رجوع",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "التقارير", color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "صلواتك ونقاطك بالأرقام",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp)
        ) {
            listOf("آخر ٧ أيام", "الأسبوع اللي فات").forEachIndexed { i, label ->
                val selected = period == i
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { period = i }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        Text(
            "${HijriCal.gregorianShort(start)} – ${HijriCal.gregorianShort(end)}",
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
        )

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color.Transparent
        ) {
            Box(
                Modifier
                    .background(Brush.linearGradient(listOf(GreenDeep, Green, Color(0xFF3E8563))))
                    .padding(18.dp)
            ) {
                Column {
                    Text("متوسط الأداء", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "$percent٪", color = Color.White,
                            fontSize = 40.sp, fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            ReportData.performanceWord(percent),
                            color = Color(0xFF9FD9B6), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 7.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                arabicNum(points), color = Color.White,
                                fontSize = 22.sp, fontWeight = FontWeight.ExtraBold
                            )
                            Text("نقطة", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "الصلوات المسجلة ${arabicNum(logged)} من ${arabicNum(total)}",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "النقاط اليومية", color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "الأقصى ${arabicNum(ReportData.maxDailyPoints)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
                val ceiling = max(days.maxOfOrNull { it.points } ?: 0, 50)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    days.forEach { d ->
                        val weekday = HijriCal.weekDaysShort[HijriCal.weekday(d.epoch)]
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                arabicNum(d.points),
                                color = if (d.points > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, softWrap = false
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.height(96.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height((96f * d.points / ceiling).coerceAtLeast(if (d.points > 0) 6f else 3f).dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                        .background(
                                            if (d.points > 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                weekday,
                                color = if (d.epoch == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 9.sp,
                                fontWeight = if (d.epoch == today) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1, softWrap = false
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("السلسلة الحالية", arabicNum(streak), "يوم", Modifier.weight(1f))
            StatCard("أطول سلسلة", arabicNum(best), "يوم", Modifier.weight(1f))
        }

        Spacer(Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Flag, null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "الهدف الجاي: ${arabicNum(goal)} يوم",
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "فاضل ${arabicNum(remaining)}",
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "تفاصيل الفترة",
            modifier = Modifier.padding(horizontal = 20.dp),
            color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))

        val tiles = listOf(
            Triple("الصلوات المسجلة", "${arabicNum(logged)}/${arabicNum(total)}", MaterialTheme.colorScheme.primary),
            Triple("في الوقت", arabicNum(onTime), MaterialTheme.colorScheme.primary),
            Triple("متأخرة (تم الصلاة)", arabicNum(prayed), MaterialTheme.colorScheme.secondary),
            Triple("في المسجد", arabicNum(mosque), MaterialTheme.colorScheme.primary),
            Triple("جماعة", arabicNum(jamaa), MaterialTheme.colorScheme.primary),
            Triple("لم تُسجل", arabicNum(total - logged), MaterialTheme.colorScheme.onSurfaceVariant)
        )
        tiles.chunked(2).forEach { pair ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { (label, value, tint) ->
                    ReportTile(label, value, tint, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ReportTile(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(value, color = tint, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
                maxLines = 1, softWrap = false
            )
        }
    }
}
