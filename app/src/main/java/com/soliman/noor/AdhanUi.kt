package com.soliman.noor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Everything to do with the adhan, in one card in الإعدادات: which prayers sound, which muezzin
 * sings them (with a preview), whether fajr has its own, what happens on silent, and the
 * ten-minute warning. Nothing here opens another screen; the pickers are sheets over the list.
 */
@Composable
fun AdhanSettings() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var pickVoice by remember { mutableStateOf(false) }
    var pickFajr by remember { mutableStateOf(false) }

    val states = remember(version) { Tracker.PRAYERS.associate { it.first to Adhan.on(ctx, it.first) } }
    val voice = remember(version) { Adhan.voice(ctx) }
    val fajrVoice = remember(version) { Adhan.fajrVoice(ctx) }
    val loud = remember(version) { Adhan.loudInSilent(ctx) }
    val remind = remember(version) { Adhan.reminder(ctx) }
    val exact = remember(version) { Adhan.canScheduleExact(ctx) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VolumeUp, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text("الأذان", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "كل صلاة لوحدها",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tracker.PRAYERS.forEach { entry ->
                    val on = states[entry.first] == true
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            Adhan.setOn(ctx, entry.first, !on)
                            version++
                        }
                    ) {
                        Text(
                            entry.second,
                            color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            AdhanRow("صوت المؤذن", Adhan.muezzins[voice].name) { pickVoice = true }
            Spacer(Modifier.height(8.dp))
            AdhanRow("صوت أذان الفجر", Adhan.muezzins[fajrVoice].name) { pickFajr = true }
            Spacer(Modifier.height(4.dp))
            AdhanSwitch("الأذان في الوضع الصامت", loud) {
                Adhan.setLoudInSilent(ctx, it)
                version++
            }
            AdhanSwitch("تنبيه قبل الأذان بـ١٠ دقايق", remind) {
                Adhan.setReminder(ctx, it)
                version++
            }
            if (!exact) {
                Spacer(Modifier.height(4.dp))
                AdhanRow("الأذان في وقته بالظبط", "اضغط للسماح") { Adhan.requestExact(ctx) }
                Text(
                    "من غير السماح ده، الأذان ممكن يتأخر دقيقة أو دقيقتين.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }

    if (pickVoice) {
        VoiceDialog(
            title = "صوت المؤذن",
            selected = voice,
            onPick = {
                Adhan.setVoice(ctx, it)
                version++
            },
            onDismiss = { pickVoice = false }
        )
    }
    if (pickFajr) {
        VoiceDialog(
            title = "صوت أذان الفجر",
            selected = fajrVoice,
            onPick = {
                Adhan.setFajrVoice(ctx, it)
                version++
            },
            onDismiss = { pickFajr = false }
        )
    }
}

@Composable
private fun AdhanRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
    }
}

@Composable
private fun AdhanSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun VoiceDialog(title: String, selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(Adhan.muezzins.size) { i ->
                    val m = Adhan.muezzins[i]
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).clickable { onPick(i) }) {
                            Text(m.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                            Text(m.credit, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        IconButton(onClick = { Adhan.playPreview(ctx, i) }) {
                            Icon(
                                Icons.Rounded.PlayArrow, contentDescription = "اسمع",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (selected == i) {
                            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Adhan.stopPreview()
                onDismiss()
            }) { Text("تم") }
        }
    )
}
