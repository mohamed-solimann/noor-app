package com.soliman.noor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * The «صلِّ على محمد» reminder, in one card in الإعدادات: on or off, how often, and the window it
 * keeps to. Everything the card sets goes straight to [SalatReminder], which owns the alarm, so
 * there is no second copy of the schedule to drift.
 */
@Composable
fun SalatSettings() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var on by remember(version) { mutableStateOf(SalatReminder.enabled(ctx)) }
    val step = remember(version) { SalatReminder.interval(ctx) }
    val start = remember(version) { SalatReminder.startMinute(ctx) }
    val end = remember(version) { SalatReminder.endMinute(ctx) }
    var picking by remember { mutableStateOf<String?>(null) }
    val exact = remember(version) { Adhan.canScheduleExact(ctx) }
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Favorite, null, tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("الصلاة على النبي", color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "بيقول «صلِّ على محمد» بصوته المسجّل في التطبيق، في الوقت اللي تختاره بس",
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                Switch(checked = on, onCheckedChange = {
                    on = it
                    SalatReminder.setEnabled(ctx, it)
                    version++
                })
            }
            if (!on) return@Column

            Spacer(Modifier.height(12.dp))
            Text("كل قد إيه؟", color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 60).forEach { m ->
                    val picked = step == m
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (picked) colors.primaryContainer else colors.surfaceVariant,
                        modifier = Modifier.clickable {
                            SalatReminder.setInterval(ctx, m)
                            version++
                        }
                    ) {
                        Text(
                            when (m) {
                                15 -> "١٥ دقيقة"
                                30 -> "٣٠ دقيقة"
                                else -> "ساعة"
                            },
                            color = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            var level by remember(version) { mutableIntStateOf(SalatReminder.volume(ctx)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("مستوى صوت «صلِّ على محمد»", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("${arabicNum(level)}٪", color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Slider(
                value = level.toFloat(),
                onValueChange = { v ->
                    level = v.roundToInt()
                    SalatReminder.setVolume(ctx, level)
                },
                valueRange = 0f..100f,
                modifier = Modifier.fillMaxWidth()
                    .semantics { contentDescription = "مستوى صوت الصلاة على النبي" }
            )
            Text(
                "مستقل عن صوت الأذان. ٠٪ يخلّي التذكير من غير صوت والإشعار بس.",
                color = colors.onSurfaceVariant,
                fontSize = 11.sp
            )

            Spacer(Modifier.height(8.dp))
            SalatRow("من", SalatReminder.clockText(start)) { picking = "start" }
            SalatRow("إلى", SalatReminder.clockText(end)) { picking = "end" }
            Text(
                "التذكير بيقف مع آخر الوقت ويرجع تاني أول الوقت. لو الموبايل كان مقفول، بيوصلك تذكير واحد بس لما تفتحه، مش كومة.",
                color = colors.onSurfaceVariant,
                fontSize = 11.sp
            )
            val next = SalatReminder.nextFireAt(ctx)
            if (next > 0L) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "الجاي: " + SalatReminder.clockText(SalatReminder.minuteOfDay(next)),
                    color = colors.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (!exact) {
                Spacer(Modifier.height(6.dp))
                SalatRow("التذكير في وقته بالظبط", "اضغط للسماح") { Adhan.requestExact(ctx) }
            }
        }
    }

    val which = picking
    if (which != null) {
        SalatTimeDialog(
            title = if (which == "start") "التذكير يبدأ" else "التذكير يقف",
            initial = if (which == "start") start else end,
            onDone = { minute ->
                if (which == "start") SalatReminder.setWindow(ctx, minute, end)
                else SalatReminder.setWindow(ctx, start, minute)
                picking = null
                version++
            },
            onDismiss = { picking = null }
        )
    }
}

@Composable
private fun SalatRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
    }
}

/** Hours and quarter-hours, because a window does not need a spinner. */
@Composable
private fun SalatTimeDialog(title: String, initial: Int, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    var hour by remember { mutableIntStateOf(initial / 60) }
    var minute by remember { mutableIntStateOf(initial % 60 / 15 * 15) }
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text("الساعة", color = colors.onSurfaceVariant, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(24) { h ->
                        val picked = hour == h
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (picked) colors.primaryContainer else colors.surfaceVariant,
                            modifier = Modifier.clickable { hour = h }
                        ) {
                            Text(
                                SalatReminder.hourText(h),
                                color = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                fontSize = 13.sp,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("الدقيقة", color = colors.onSurfaceVariant, fontSize = 12.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(4) { i ->
                        val value = i * 15
                        val picked = minute == value
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (picked) colors.primaryContainer else colors.surfaceVariant,
                            modifier = Modifier.clickable { minute = value }
                        ) {
                            Text(
                                arabicNum(value).let { if (value < 10) "٠$it" else it },
                                color = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                fontSize = 13.sp,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(hour * 60 + minute) }) { Text("تمام") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
