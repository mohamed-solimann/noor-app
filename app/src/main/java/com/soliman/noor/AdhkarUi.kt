package com.soliman.noor

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One icon per adhkar section, in the order [AdhkarData.groups] lists them. */
private val AdhkarIcons = listOf<ImageVector>(
    Icons.Rounded.WbSunny,
    Icons.Rounded.NightsStay,
    Icons.Rounded.Bedtime,
    Icons.Rounded.Mosque,
    Icons.Rounded.DirectionsWalk,
    Icons.Rounded.Spa
)

private fun adhkarIcon(gi: Int): ImageVector =
    if (gi == 0) Icons.Rounded.Bookmark else AdhkarIcons.getOrElse(gi - 1) { Icons.Rounded.AutoStories }

/** «أذكاري» sits first, right under the day's card; the bundled sections follow it. */
private fun adhkarGroups(ctx: Context): List<DhikrGroup> =
    listOf(MyAdhkar.group(ctx)) + AdhkarData.groups

/**
 * الأذكار: the sections as cards with how much of each is done today, and every dhikr in a
 * section counted by a tap of its own card, with its own reset. The counts belong to the day.
 */
@Composable
fun AdhkarScreen() {
    val ctx = LocalContext.current
    var open by remember { mutableIntStateOf(-1) }
    // واحة الاستغفار opens from here and takes the whole tab until he comes back.
    var showOasis by remember { mutableStateOf(false) }
    // Bumped on every count and reset, so the cards and the day's progress follow the taps.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { AdhkarStore.prune(ctx) }
    if (showOasis) {
        OasisScreen(onBack = { showOasis = false })
        return
    }
    if (open < 0) {
        AdhkarCategories(tick = tick, onOpen = { open = it }, onOpenOasis = { showOasis = true })
    } else {
        AdhkarGroupView(
            gi = open,
            tick = tick,
            onCount = { tick++ },
            onSwitch = { open = it },
            onBack = { open = -1 }
        )
    }
}

@Composable
private fun AdhkarCategories(tick: Int, onOpen: (Int) -> Unit, onOpenOasis: () -> Unit) {
    val ctx = LocalContext.current
    val groups = remember(tick) { adhkarGroups(ctx) }
    val done = remember(tick) {
        IntArray(groups.size) { gi ->
            val g = groups[gi]
            // «أذكاري» has no set number for an entry, so an entry counts once he has said it.
            if (g.title == MyAdhkar.TITLE) g.items.indices.count { AdhkarStore.count(ctx, g.title, it) > 0 }
            else AdhkarStore.groupDone(ctx, g.title, g.items)
        }
    }
    val totalItems = remember(tick) { groups.sumOf { it.items.size } }
    val doneItems = done.sum()
    val pct = if (totalItems == 0) 0 else doneItems * 100 / totalItems

    val colors = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(16.dp))
            Text(
                "الأذكار", color = MaterialTheme.colorScheme.onBackground,
                fontSize = 24.sp, fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                ArabicDate.today() + " · " + Hijri.today(),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
            )
            Spacer(Modifier.height(12.dp))
        }
        // «أذكار النهاردة» stays at the top of the page: everything under it — «أذكاري» first, then
        // «واحة الاستغفار» — slides up underneath it as he scrolls.
        stickyHeader {
            Box(
                Modifier.fillMaxWidth()
                    .background(colors.background)
                    .padding(top = 4.dp, bottom = 10.dp)
            ) {
                TodayAdhkarCard(doneItems, totalItems, pct)
            }
        }
        item {
            // «أذكاري» is a band of its own under the day's card, not a tile in the grid: his own
            // adhkar are not one more section beside the bundled ones.
            if (groups.isNotEmpty()) {
                MyAdhkarBand(groups[0], done[0]) { onOpen(0) }
                Spacer(Modifier.height(10.dp))
            }
            OasisEntry(onOpen = onOpenOasis)
            Spacer(Modifier.height(16.dp))
        }
        items((groups.size) / 2) { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (c in 0 until 2) {
                    val gi = 1 + row * 2 + c
                    if (gi < groups.size) {
                        AdhkarCategoryCard(gi, groups[gi], done[gi], Modifier.weight(1f).fillMaxHeight()) { onOpen(gi) }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun TodayAdhkarCard(done: Int, total: Int, pct: Int) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "أذكار النهاردة", color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "خلصت ${arabicNum(done)} من ${arabicNum(total)}",
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f), fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                ) {
                    Box(
                        Modifier.fillMaxWidth(pct / 100f).height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.onPrimaryContainer)
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Box(
                Modifier.size(58.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${arabicNum(pct)}٪", color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 16.sp, fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun MyAdhkarBand(g: DhikrGroup, done: Int, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val total = g.items.size
    val frac = if (total == 0) 0f else done.toFloat() / total
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.surface,
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(colors.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bookmark, null, tint = colors.primary, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        g.title, color = colors.onSurface,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${arabicNum(total)} أذكار · ${arabicNum(done)} من ${arabicNum(total)}",
                        color = colors.onSurfaceVariant, fontSize = 11.sp
                    )
                }
                Text(
                    "${arabicNum((frac * 100).toInt())}٪",
                    color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
                    .background(colors.surfaceVariant)
            ) {
                Box(
                    Modifier.fillMaxWidth(frac).height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.primary)
                )
            }
        }
    }
}

@Composable
private fun AdhkarCategoryCard(gi: Int, g: DhikrGroup, done: Int, modifier: Modifier, onOpen: () -> Unit) {
    val total = g.items.size
    val complete = total > 0 && done >= total
    Surface(
        modifier = modifier.clickable { onOpen() },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(
                        if (complete) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        adhkarIcon(gi), null,
                        tint = if (complete) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (complete) {
                    Icon(
                        Icons.Rounded.CheckCircle, null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                g.title, color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                "${arabicNum(total)} أذكار", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp
            )
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    Modifier.fillMaxWidth(if (total == 0) 0f else done.toFloat() / total).height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "${arabicNum(done)} من ${arabicNum(total)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun AdhkarGroupView(
    gi: Int,
    tick: Int,
    onCount: () -> Unit,
    onSwitch: (Int) -> Unit,
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val groups = remember(tick) { adhkarGroups(ctx) }
    val g = groups[gi]
    var askReset by remember { mutableStateOf(false) }
    val unlimited = g.title == MyAdhkar.TITLE
    val done = remember(tick, gi) {
        if (unlimited) g.items.indices.count { AdhkarStore.count(ctx, g.title, it) > 0 }
        else AdhkarStore.groupDone(ctx, g.title, g.items)
    }
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize()) {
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
                    g.title, color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 19.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "${arabicNum(done)} من ${arabicNum(g.items.size)} خلصت",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                )
            }
            IconButton(onClick = { askReset = true }) {
                Icon(
                    Icons.Rounded.Replay, contentDescription = "تصفير القسم",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp)
                )
            }
        }
        // Moving between the sections from here, so he never has to go back to find another one.
        LazyRow(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(groups.size) { i ->
                val selected = i == gi
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.clickable { if (!selected) onSwitch(i) }
                ) {
                    Text(
                        groups[i].title,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
        ) {
            if (g.items.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text(
                                "لسه مفيش أذكار هنا",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "الأذكار اللي هتبعتها هتتحط هنا، كل ذكر وتحته شرحه أو فضله.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            items(g.items.size) { di ->
                DhikrCard(
                    group = g.title, di = di, d = g.items[di], tick = tick,
                    unlimited = unlimited, onCount = onCount
                )
            }
            if (g.items.isNotEmpty()) {
                item {
                    Text(
                        "دوس على الذكر نفسه عشان تعدّه، وعلامة السهم عشان تصفّره.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }

    if (askReset) {
        AlertDialog(
            onDismissRequest = { askReset = false },
            title = { Text("تصفير " + g.title) },
            text = { Text("عدّاد كل ذكر في القسم ده هيرجع لصفر. متأكد؟") },
            confirmButton = {
                TextButton(onClick = {
                    AdhkarStore.resetGroup(ctx, g.title, g.items.size)
                    askReset = false
                    onCount()
                }) { Text("صفّر") }
            },
            dismissButton = {
                TextButton(onClick = { askReset = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun DhikrCard(
    group: String,
    di: Int,
    d: Dhikr,
    tick: Int,
    unlimited: Boolean = false,
    onCount: () -> Unit
) {
    val ctx = LocalContext.current
    val target = remember(group, di) { dhikrTarget(d.count) }
    val count = remember(tick, group, di) { AdhkarStore.count(ctx, group, di) }
    // An entry of «أذكاري» has no ceiling: the count only ever goes up until he resets it.
    val done = !unlimited && count >= target
    val frac by animateFloatAsState(
        targetValue = if (target <= 1) {
            if (done) 1f else 0f
        } else {
            (count.toFloat() / target).coerceIn(0f, 1f)
        },
        animationSpec = tween(220),
        label = "dhikrProgress"
    )

    fun countOnce() {
        val next = if (unlimited) AdhkarStore.bumpOpen(ctx, group, di)
        else AdhkarStore.bump(ctx, group, di, target)
        buzz(ctx, if (!unlimited && next >= target) 22L else 10L)
        onCount()
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (done) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable { countOnce() }
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (d.count.isNotEmpty()) {
                    Text(
                        d.count, color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.weight(1f))
                if (done) {
                    Icon(
                        Icons.Rounded.CheckCircle, null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                d.text, color = MaterialTheme.colorScheme.onSurface,
                fontSize = 19.sp, lineHeight = 34.sp
            )
            if (d.note.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    d.note, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp, lineHeight = 22.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (unlimited) {
                    Text(
                        "كل دوسة تتحسب",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Box(
                        Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            Modifier.fillMaxWidth(frac).height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        when {
                            unlimited -> arabicNum(count)
                            done -> "تم"
                            else -> arabicNum(count) + " من " + arabicNum(target)
                        },
                        color = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = if (unlimited) 15.sp else 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                if (count > 0) {
                    IconButton(
                        onClick = {
                            AdhkarStore.reset(ctx, group, di)
                            onCount()
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Replay, contentDescription = "تصفير العدّ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
