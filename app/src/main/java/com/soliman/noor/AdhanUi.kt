package com.soliman.noor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Everything to do with the adhan, in one card in الإعدادات: which prayers sound, which muezzin
 * sings them (with a preview), whether fajr has its own, sounds added from his phone, the
 * ten-minute warning, and the two permissions that decide whether the adhan can be loud on a phone
 * that is on silent or in Do Not Disturb. Nothing here opens another screen; the pickers are
 * sheets over the list.
 */
@Composable
fun AdhanSettings() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var pickVoice by remember { mutableStateOf(false) }
    var pickFajr by remember { mutableStateOf(false) }
    var deleteAt by remember { mutableIntStateOf(-1) }

    val states = remember(version) { Tracker.PRAYERS.associate { it.first to Adhan.on(ctx, it.first) } }
    val voices = remember(version) { Adhan.voices(ctx) }
    val voice = remember(version) { Adhan.voice(ctx) }
    val fajrVoice = remember(version) { Adhan.fajrVoice(ctx) }
    val remind = remember(version) { Adhan.reminder(ctx) }
    val followUp = remember(version) { Adhan.followUp(ctx) }
    var volume by remember { mutableIntStateOf(Adhan.volume(ctx)) }
    val exact = remember(version) { Adhan.canScheduleExact(ctx) }
    val dnd = remember(version) { AlarmAudio.dndAllowed(ctx) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Some providers do not offer a lasting grant; the sound still plays while it lasts.
            }
            val name = soundName(ctx, uri)
            Adhan.addCustom(ctx, uri, name)
            Adhan.setVoice(ctx, Adhan.voices(ctx).size - 1)
            version++
            Toast.makeText(ctx, "اتضاف \"$name\" واتختار للمؤذن", Toast.LENGTH_LONG).show()
        }
    }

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
                "بيشتغل في وقته حتى لو الموبايل على الصامت أو صوت الوسائط على صفر",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("مستوى صوت الأذان", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("${arabicNum(volume)}٪", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Slider(
                value = volume.toFloat(),
                onValueChange = { value ->
                    volume = value.roundToInt()
                    Adhan.setVolume(ctx, volume)
                },
                valueRange = 0f..100f,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "مستوى صوت الأذان" }
            )
            Text(
                "بيتحكم في صوت الأذان وتذكير الصلاة جوه التطبيق بس. ٠٪ يكتم الصوت ويخلّي الإشعار يبان.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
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
            AdhanRow("صوت المؤذن · كل الصلوات", voices.getOrNull(voice)?.name ?: "") { pickVoice = true }
            Spacer(Modifier.height(8.dp))
            AdhanRow("صوت أذان الفجر · لوحده", voices.getOrNull(fajrVoice)?.name ?: "") { pickFajr = true }
            Text(
                "الفجر له صوته لو حبيت تغيّره، وباقي الصلوات بالصوت الأول.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth()
                    .clickable { picker.launch(arrayOf("audio/*")) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("أضف صوت من الموبايل", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "${Adhan.custom(ctx).size} مضاف",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(4.dp))
            AdhanSwitch("تنبيه قبل الأذان بـ١٠ دقايق", remind) {
                Adhan.setReminder(ctx, it)
                version++
            }
            Text(
                "بيقول \"اقتربت صلاة كذا\" بصوت عربي فصيح، وبيبان مكتوب في الإشعار.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            AdhanSwitch("تذكير بالصلاة لو ما اتسجلتش", followUp) {
                Adhan.setFollowUp(ctx, it)
                version++
            }
            Text(
                "بعد الأذان بـ١٠ و٢٠ و٣٠ دقيقة، وبيقف أول ما تسجّل الصلاة.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            AdhanRow(
                "الأذان مع عدم الإزعاج",
                if (dnd) "مسموح" else "اضغط للسماح"
            ) {
                if (!dnd) AlarmAudio.requestDnd(ctx) else version++
            }
            if (!dnd) {
                Text(
                    "من غير السماح ده، الأذان بيشتغل عادي في الوضع الصامت، لكن \"الصامت التام\" في عدم الإزعاج ممكن يخنقه.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            if (!exact) {
                Spacer(Modifier.height(6.dp))
                AdhanRow("الأذان في وقته بالظبط", "اضغط للسماح") { Adhan.requestExact(ctx) }
                Text(
                    "اسمح بالمنبّهات الدقيقة عشان الأذان والتذكير يوصلوا في وقتهم.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }

    if (pickVoice) {
        VoiceDialog(
            title = "صوت المؤذن · كل الصلوات",
            selected = voice,
            voices = voices,
            onPick = {
                Adhan.setVoice(ctx, it)
                version++
            },
            onAdd = { picker.launch(arrayOf("audio/*")) },
            onDelete = { deleteAt = it },
            onDismiss = { pickVoice = false }
        )
    }
    if (pickFajr) {
        VoiceDialog(
            title = "صوت أذان الفجر",
            selected = fajrVoice,
            voices = voices,
            onPick = {
                Adhan.setFajrVoice(ctx, it)
                version++
            },
            onAdd = { picker.launch(arrayOf("audio/*")) },
            onDelete = { deleteAt = it },
            onDismiss = { pickFajr = false }
        )
    }
    if (deleteAt >= 0) {
        val name = voices.getOrNull(deleteAt)?.name ?: "الصوت"
        AlertDialog(
            onDismissRequest = { deleteAt = -1 },
            title = { Text("تحذف \"$name\"؟") },
            text = { Text("هيتشال من القايمة، ولو كان مختار للمؤذن هيرجع لأول صوت.") },
            confirmButton = {
                TextButton(onClick = {
                    Adhan.removeCustom(ctx, deleteAt)
                    deleteAt = -1
                    version++
                }) { Text("احذف") }
            },
            dismissButton = {
                TextButton(onClick = { deleteAt = -1 }) { Text("خلاص") }
            }
        )
    }
}

/** The file's own name, short enough for the row. */
private fun soundName(ctx: Context, uri: Uri): String {
    try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getString(0)
                if (!n.isNullOrBlank()) return n.substringBeforeLast('.').take(28)
            }
        }
    } catch (e: Exception) {
        // No name from the provider; a plain label will do.
    }
    return "صوت من الموبايل"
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
private fun VoiceDialog(
    title: String,
    selected: Int,
    voices: List<Muezzin>,
    onPick: (Int) -> Unit,
    onAdd: () -> Unit,
    onDelete: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(voices.size) { i ->
                    val m = voices[i]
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
                        if (m.fromPhone) {
                            IconButton(onClick = { onDelete(i) }) {
                                Icon(
                                    Icons.Rounded.Delete, contentDescription = "احذف",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (selected == i) {
                            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { onAdd() }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("أضف صوت من الموبايل", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Adhan.stopPreview(ctx)
                onDismiss()
            }) { Text("تم") }
        }
    )
}
