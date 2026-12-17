package com.soliman.noor

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsEntry(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(26.dp),
        color = colors.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.background(Brush.horizontalGradient(listOf(colors.surface, colors.primaryContainer)))
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(colors.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Settings, null, tint = colors.onPrimary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("إعدادات التطبيق", color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("المواقيت والأذان والمصحف والمظهر", color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.ChevronLeft, null, tint = colors.primary)
        }
    }
}

@Composable
fun AppSettingsScreen(dark: Boolean, onToggleDark: (Boolean) -> Unit, onBack: () -> Unit, onOpenAbout: () -> Unit = {}, onOpenLicenses: () -> Unit = {}) {
    val ctx = LocalContext.current
    var pickCity by remember { mutableStateOf(false) }
    var pickMethod by remember { mutableStateOf(false) }
    var pickWird by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var mushafImages by remember { mutableStateOf(Prefs.mushafImages(ctx)) }
    val city = remember(refresh) { PrayerConfig.cities.getOrNull(Prefs.city(ctx))?.name ?: "موقعي الحالي" }
    val method = remember(refresh) { PrayerConfig.method(ctx).name }
    val target = remember(refresh) { Prefs.wirdTarget(ctx) }
    val read = remember(refresh) { Progress.pagesRead(ctx) }
    val today = remember(refresh) { Progress.todayPages(ctx) }
    val completedToday = remember(refresh) { Progress.wirdConfirmed(ctx) }
    var reset by remember { mutableStateOf<ReadReset?>(null) }
    // The age answer is his to change; the row below shows what is stored right now.
    var pickAge by remember { mutableStateOf(false) }
    val ageLabel = remember(refresh) { Age.label(ctx) }
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronRight, "رجوع") }
            Column {
                Text("إعدادات التطبيق", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = colors.onBackground)
                Text("اضبط التطبيق على طريقتك", fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column {
            SettingRow(
                icon = Icons.Rounded.Place,
                title = "المدينة",
                value = city,
                onClick = { pickCity = true }
            )
            Spacer(Modifier.height(8.dp))
            SettingRow(
                icon = Icons.Rounded.Calculate,
                title = "طريقة حساب المواقيت",
                value = method,
                onClick = { pickMethod = true }
            )
            Spacer(Modifier.height(8.dp))
            SettingRow(
                icon = Icons.Rounded.AutoStories,
                title = "الورد اليومي",
                value = "${arabicNum(target)} صفحة",
                onClick = { pickWird = true }
            )
            Spacer(Modifier.height(8.dp))
            SettingRow(
                icon = Icons.Rounded.Person,
                title = "السن",
                value = ageLabel,
                onClick = { pickAge = true }
            )
            Spacer(Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoStories, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text("صور مصحف المدينة", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Switch(checked = mushafImages, onCheckedChange = { mushafImages = it; Prefs.setMushafImages(ctx, it) })
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text("الوضع الداكن", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Switch(checked = dark, onCheckedChange = { onToggleDark(it) })
                }
            }
                }
            }
            item { AdhanSettings() }
            item { SalatSettings() }
            item {
                SettingRow(
                    icon = Icons.Rounded.Info,
                    title = "عن التطبيق",
                    value = "",
                    onClick = onOpenAbout
                )
            }
            item {
                SettingRow(
                    icon = Icons.Rounded.Description,
                    title = "التراخيص والمصادر",
                    value = "",
                    onClick = onOpenLicenses
                )
            }
            item { DataTransferCard() }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("إعادة ضبط القراءة", color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("هيتصفّر العدّاد اللي تختاره. العلامات وآخر صفحة والهدف اليومي هيفضلوا زي ما هم.",
                            color = colors.onSurfaceVariant, fontSize = 12.sp)
                        ResetRow("صفحات المصحف المقروءة", "${arabicNum(read)} صفحة", read > 0) { reset = ReadReset.Mushaf }
                        ResetRow("ورد النهارده", "${arabicNum(today)} صفحة", today > 0 || completedToday) { reset = ReadReset.Today }
                        TextButton(enabled = read > 0 || today > 0 || completedToday, onClick = { reset = ReadReset.Both }) {
                            Text("تصفير العدّادين", color = if (read > 0 || today > 0 || completedToday) colors.error else colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (pickAge) {
        AlertDialog(
            onDismissRequest = { pickAge = false },
            title = { Text("كام سنك؟") },
            text = {
                Column {
                    Text(
                        "الإجابة بتتخزن على الموبايل بس ومش بتتبعت لحد. أقل من ١٣ بيقفل «التسميع» " +
                            "بالنت، لأن الصوت بيسيب الموبايل في الحالة دي.",
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    AgeChoices(onPick = { band ->
                        Prefs.setAgeBand(ctx, band)
                        Prefs.setAgeAsked(ctx, true)
                        pickAge = false
                        refresh++
                    })
                }
            },
            confirmButton = {}
        )
    }

    reset?.let { choice ->
        AlertDialog(
            onDismissRequest = { reset = null },
            title = { Text(choice.title) },
            text = { Text(choice.details) },
            confirmButton = { TextButton(onClick = {
                Progress.resetReadCounts(ctx, mushaf = choice != ReadReset.Today, today = choice != ReadReset.Mushaf)
                reset = null
                refresh++
                Toast.makeText(ctx, choice.done, Toast.LENGTH_SHORT).show()
            }) { Text("تأكيد التصفير", color = colors.error) } },
            dismissButton = { TextButton(onClick = { reset = null }) { Text("إلغاء") } }
        )
    }
    if (pickCity) {
        AlertDialog(
            onDismissRequest = { pickCity = false },
            title = { Text("اختر المدينة") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(PrayerConfig.cities.size) { i ->
                        val c = PrayerConfig.cities[i]
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                Prefs.setCity(ctx, i); Adhan.schedule(ctx); PrayerWidget.refresh(ctx); pickCity = false; refresh++
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(c.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                            Spacer(Modifier.weight(1f))
                            if (Prefs.city(ctx) == i) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickCity = false }) { Text("تم") } }
        )
    }
    if (pickMethod) {
        AlertDialog(
            onDismissRequest = { pickMethod = false },
            title = { Text("طريقة الحساب") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(PrayerConfig.methods.size) { i ->
                        val mm = PrayerConfig.methods[i]
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                Prefs.setMethod(ctx, i); Adhan.schedule(ctx); PrayerWidget.refresh(ctx); pickMethod = false; refresh++
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(mm.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                            Spacer(Modifier.weight(1f))
                            if (Prefs.method(ctx) == i) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickMethod = false }) { Text("تم") } }
        )
    }
    if (pickWird) {
        AlertDialog(
            onDismissRequest = { pickWird = false },
            title = { Text("الورد اليومي (صفحات)") },
            text = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(1, 2, 4, 5, 10).forEach { n ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (Prefs.wirdTarget(ctx) == n) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { Prefs.setWirdTarget(ctx, n); pickWird = false; refresh++ }
                        ) {
                            Text(
                                arabicNum(n),
                                color = if (Prefs.wirdTarget(ctx) == n) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickWird = false }) { Text("تم") } }
        )
    }
}

@Composable
private fun ResetRow(label: String, count: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(count, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(enabled = enabled, onClick = onClick) {
            Text("تصفير", color = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private enum class ReadReset(val title: String, val details: String, val done: String) {
    Mushaf("تصفير عدّاد المصحف؟", "هيتصفّر إجمالي الصفحات المقروءة في المصحف. ورد النهارده وآخر صفحة والعلامات مش هيتغيّروا.", "تم تصفير عدّاد المصحف"),
    Today("تصفير ورد النهارده؟", "هيتصفّر عدد صفحات ورد النهارده وحالة إتمامه. إجمالي المصحف والهدف اليومي والسجل القديم مش هيتغيّروا.", "تم تصفير ورد النهارده"),
    Both("تصفير عدّاد المصحف وورد النهارده؟", "هيتصفّر إجمالي صفحات المصحف وعدّاد ورد النهارده وحالة إتمامه. العلامات وآخر صفحة والهدف والسجل القديم هيفضلوا محفوظين.", "تم تصفير العدّادين")
}
