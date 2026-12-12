package com.soliman.noor

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal const val CREDIT = "النص من كتاب قصص الأنبياء للإمام ابن كثير (ت 774هـ)، نقلاً عن ويكي مصدر تحت رخصة المشاع الإبداعي — النسبة 4.0 — الترخيص بالمثل"
internal const val SOURCE = "https://ar.wikisource.org/wiki/قصص_الأنبياء_لابن_كثير"
internal const val LICENSE = "https://creativecommons.org/licenses/by-sa/4.0/"

internal data class ProphetChapter(val id: String, val label: String, val detail: String)

internal object ProphetText {
    fun index(ctx: Context): List<ProphetChapter> {
        val json = JSONArray(ctx.assets.open("prophets/index.json").bufferedReader().use { it.readText() })
        return (0 until json.length()).map { i ->
            val row = json.getJSONObject(i)
            ProphetChapter(row.getString("id"), row.getString("label"), row.optString("detail"))
        }
    }
    fun paragraphs(ctx: Context, id: String): List<String> {
        require(id.matches(Regex("[a-z0-9_-]+")))
        // Only paragraph separators are consumed for layout. Wording, brackets, and chains remain untouched.
        return ctx.assets.open("prophets/$id.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
            .split(Regex("\\n[ \\t]*\\n+")).filterNot { it.isBlank() }
    }
    private fun sp(ctx: Context) = ctx.getSharedPreferences("noor_prophet_text", Context.MODE_PRIVATE)
    fun position(ctx: Context, id: String) = sp(ctx).getInt("$id:paragraph", 0) to sp(ctx).getInt("$id:offset", 0)
    fun save(ctx: Context, id: String, index: Int, offset: Int) {
        sp(ctx).edit().putInt("$id:paragraph", index).putInt("$id:offset", offset).apply()
    }
}

@Composable
fun ProphetStoriesEntry(onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onOpen, color = colors.primaryContainer, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(colors.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoStories, null, tint = colors.onPrimary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("قصص الأنبياء", color = colors.onPrimaryContainer, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("اقرأ من كتاب ابن كثير", color = colors.onSurfaceVariant, fontSize = 11.sp)
            }
            Icon(Icons.Rounded.ChevronLeft, null, tint = colors.primary)
        }
    }
}

@Composable
fun ProphetStoriesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val chapters by produceState<List<ProphetChapter>?>(null) {
        value = withContext(Dispatchers.IO) { ProphetText.index(ctx) }
    }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var credit by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val chapter = chapters?.firstOrNull { it.id == selected }
    BackHandler { if (selected == null) onBack() else selected = null }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (chapter != null) {
            key(chapter.id) { ProphetReader(chapter = chapter, onBack = { selected = null }) }
        } else Column(Modifier.fillMaxSize()) {
            ProphetHeader("قصص الأنبياء", "الإمام ابن كثير", onBack, onInfo = { credit = true })
            LazyColumn(state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(color = colors.primaryContainer, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("فهرس الكتاب", color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            Text(CREDIT, color = colors.onPrimaryContainer, fontSize = 12.sp, lineHeight = 23.sp)
                        }
                    }
                }
                items(chapters.orEmpty(), key = { it.id }) { item ->
                    val progress = ProphetText.position(ctx, item.id)
                    Surface(onClick = { selected = item.id }, shape = RoundedCornerShape(19.dp), color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 15.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (item.id in setOf("14", "15", "16")) Icons.Rounded.MenuBook else Icons.Rounded.AutoStories, null,
                                tint = colors.primary, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.label, color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                if (item.detail.isNotBlank()) Text(item.detail, color = colors.onSurfaceVariant, fontSize = 11.sp)
                            }
                            if (progress.first > 0 || progress.second > 0) Text("تابع القراءة", color = colors.primary, fontSize = 10.sp)
                            Icon(Icons.Rounded.ChevronLeft, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        if (credit) AlertDialog(onDismissRequest = { credit = false }, title = { Text("عن النص") },
            text = { Column(Modifier.heightIn(max = 470.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(CREDIT)
                Text("الرخصة دي تخص النص المنقول فقط، مش كود التطبيق.")
                Text("يعقوب مذكور في آخر باب إسحاق وداخل قصة يوسف. هارون في قصة موسى، وإلياس في باب الخضر وإلياس.")
                TextButton(onClick = { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(SOURCE))) }) { Text("المصدر: ويكي مصدر") }
                TextButton(onClick = { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(LICENSE))) }) { Text("نص الرخصة CC BY-SA 4.0") }
            } }, confirmButton = { TextButton(onClick = { credit = false }) { Text("تم") } })
    }
}

@Composable
private fun ProphetHeader(title: String, subtitle: String, onBack: () -> Unit, onInfo: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronRight, "رجوع") }
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = colors.onSurfaceVariant, fontSize = 12.sp)
        }
        if (onInfo != null) IconButton(onClick = onInfo) { Icon(Icons.Rounded.Info, "عن النص", tint = colors.primary) }
    }
}

@Composable
private fun ProphetReader(chapter: ProphetChapter, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val paragraphs by produceState<List<String>?>(null, chapter.id) {
        value = withContext(Dispatchers.IO) { ProphetText.paragraphs(ctx, chapter.id) }
    }
    Column(Modifier.fillMaxSize()) {
        ProphetHeader(chapter.label, "قصص الأنبياء · ابن كثير", onBack)
        val text = paragraphs
        if (text == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else {
            val remembered = remember(chapter.id) { ProphetText.position(ctx, chapter.id) }
            val state = rememberLazyListState(remembered.first.coerceIn(0, (text.size - 1).coerceAtLeast(0)), remembered.second.coerceAtLeast(0))
            LaunchedEffect(state, chapter.id) {
                snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.distinctUntilChanged()
                    .collect { pos -> ProphetText.save(ctx, chapter.id, pos.first, pos.second) }
            }
            LazyColumn(state = state, modifier = Modifier.fillMaxSize().padding(horizontal = 13.dp)
                .clip(RoundedCornerShape(22.dp)).background(colors.surface),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)) {
                items(text.size) { index ->
                    val raw = text[index]
                    val heading = raw.startsWith("=== ") && raw.endsWith(" ===")
                    Text(if (heading) raw.removePrefix("=== ").removeSuffix(" ===") else raw,
                        color = if (heading) colors.primary else colors.onSurface,
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.ContentOrRtl),
                        fontSize = if (heading) 21.sp else 19.sp, lineHeight = 34.sp,
                        fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
