package com.soliman.noor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A scanned book that ships inside the APK. The PDF itself is bundled as an asset and copied to
 * the app's own files dir the first time it is opened, because PdfRenderer needs a real file it
 * can seek in; after that the copy is reused, so the book opens offline and instantly.
 */
data class Book(
    val id: String,
    val title: String,
    val subtitle: String,
    val author: String,
    val pages: Int,
    val asset: String,
    val bytes: Long
)

val LibraryBooks = listOf(
    Book(
        id = "sirah",
        title = "السيرة النبوية",
        subtitle = "من كتاب البداية والنهاية",
        author = "الحافظ ابن كثير",
        pages = 1468,
        asset = "books/sirah.pdf",
        bytes = 11976638L
    ),
    Book(
        id = "nawawi",
        title = "الأربعون النووية",
        subtitle = "الأربعون حديثًا",
        author = "الإمام يحيى بن شرف النووي",
        pages = 71,
        asset = "books/nawawi.pdf",
        bytes = 752180L
    ),
    Book(
        id = "riyad",
        title = "رياض الصالحين",
        subtitle = "من كلام سيد المرسلين",
        author = "الإمام يحيى بن شرف النووي",
        pages = 650,
        asset = "books/riyad.pdf",
        bytes = 5668717L
    ),
    Book(
        id = "addaa",
        title = "الداء والدواء",
        subtitle = "الجواب الكافي لمن سأل عن الدواء الشافي",
        author = "ابن قيم الجوزية",
        pages = 450,
        asset = "books/addaa.pdf",
        bytes = 3511573L
    )
)

/** Where he stopped in each book, how far he got, the pages he marked, and the reading settings. */
object LibraryStore {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("noor_library", Context.MODE_PRIVATE)

    fun lastPage(ctx: Context, id: String): Int = sp(ctx).getInt("last_$id", 1)
    fun furthest(ctx: Context, id: String): Int = sp(ctx).getInt("max_$id", 0)

    fun savePage(ctx: Context, id: String, page: Int) {
        val p = sp(ctx)
        val max = p.getInt("max_$id", 0)
        p.edit().putInt("last_$id", page).putInt("max_$id", maxOf(max, page)).apply()
    }

    fun started(ctx: Context, id: String): Boolean = furthest(ctx, id) > 0

    fun bookmarks(ctx: Context, id: String): List<Int> =
        (sp(ctx).getStringSet("marks_$id", emptySet()) ?: emptySet())
            .mapNotNull { it.toIntOrNull() }.sorted()

    fun isBookmarked(ctx: Context, id: String, page: Int): Boolean = bookmarks(ctx, id).contains(page)

    /** One mark per page: marking the same page again takes the mark off. */
    fun toggleBookmark(ctx: Context, id: String, page: Int) {
        val cur = bookmarks(ctx, id).toMutableSet()
        if (!cur.add(page)) cur.remove(page)
        sp(ctx).edit().putStringSet("marks_$id", cur.map { it.toString() }.toSet()).apply()
    }

    fun removeBookmark(ctx: Context, id: String, page: Int) {
        val cur = bookmarks(ctx, id).toMutableSet()
        cur.remove(page)
        sp(ctx).edit().putStringSet("marks_$id", cur.map { it.toString() }.toSet()).apply()
    }

    // One zoom level for every book, remembered across pages and restarts, like the mushaf's.
    fun zoom(ctx: Context): Float = sp(ctx).getFloat("zoom", 1f).coerceIn(1f, 4f)
    fun setZoom(ctx: Context, v: Float) { sp(ctx).edit().putFloat("zoom", v.coerceIn(1f, 4f)).apply() }

    fun immersive(ctx: Context): Boolean = sp(ctx).getBoolean("immersive", false)
    fun setImmersive(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("immersive", v).apply() }
}

object BookFiles {
    /** The book as a real file PdfRenderer can open, copied out of the assets the first time. */
    fun ensure(ctx: Context, book: Book): File {
        val dir = File(ctx.filesDir, "library")
        if (!dir.exists()) dir.mkdirs()
        val out = File(dir, book.id + ".pdf")
        if (out.exists() && out.length() == book.bytes) return out
        val tmp = File(dir, book.id + ".part")
        if (tmp.exists()) tmp.delete()
        ctx.assets.open(book.asset).use { input ->
            tmp.outputStream().use { output -> input.copyTo(output, 128 * 1024) }
        }
        if (out.exists()) out.delete()
        if (!tmp.renameTo(out)) {
            tmp.delete()
            throw java.io.IOException("could not move ${book.id} into place")
        }
        return out
    }
}

/** An open PDF: renders one page at a time to a bitmap, sized for the screen it is shown on. */
class PdfDoc private constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    val pageCount: Int = renderer.pageCount
    private var closed = false

    @Synchronized
    fun render(index: Int, targetWidth: Int): Bitmap? {
        if (closed) return null
        val i = index.coerceIn(0, pageCount - 1)
        var page: PdfRenderer.Page? = null
        return try {
            page = renderer.openPage(i)
            val ratio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
            val w = targetWidth.coerceIn(480, 1800)
            val h = (w * ratio).toInt().coerceIn(1, 6000)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        } catch (e: Exception) {
            null
        } finally {
            try { page?.close() } catch (_: Exception) {}
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        try { renderer.close() } catch (_: Exception) {}
        try { pfd.close() } catch (_: Exception) {}
    }

    companion object {
        fun open(file: File): PdfDoc {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return try {
                PdfDoc(pfd, PdfRenderer(pfd))
            } catch (e: Exception) {
                try { pfd.close() } catch (_: Exception) {}
                throw e
            }
        }
    }
}

/** Scanned pages are black on white; at night the page is turned over so it stays readable. */
private val NightPage = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 226f,
            0f, -1f, 0f, 0f, 226f,
            0f, 0f, -1f, 0f, 226f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

/** The المكتبة tab: the shelf, and the reader he opens a book into. */
@Composable
fun LibraryTab(onImmersiveChange: (Boolean) -> Unit = {}, onOpenProphets: () -> Unit = {}) {
    var open by remember { mutableStateOf<Book?>(null) }
    val book = open
    if (book == null) {
        LibraryIndex(onOpen = { open = it }, onOpenProphets = onOpenProphets)
    } else {
        BookReader(
            book = book,
            onBack = { open = null },
            onImmersiveChange = onImmersiveChange
        )
    }
}

@Composable
fun LibraryIndex(onOpen: (Book) -> Unit, onOpenProphets: () -> Unit = {}) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
    ) {
        item {
            Text(
                "المكتبة", color = MaterialTheme.colorScheme.onBackground,
                fontSize = 24.sp, fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "كتبك محفوظة في التطبيق وتشتغل بدون إنترنت",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))
        }
        // «قصص الأنبياء» sits at the top of the library, above the books.
        item {
            ProphetStoriesEntry(onOpen = onOpenProphets)
            Spacer(Modifier.height(12.dp))
        }
        items(LibraryBooks) { book ->
            val last = remember(version, book.id) { LibraryStore.lastPage(ctx, book.id) }
            val max = remember(version, book.id) { LibraryStore.furthest(ctx, book.id) }
            val marks = remember(version, book.id) { LibraryStore.bookmarks(ctx, book.id).size }
            BookCard(
                book = book,
                lastPage = last,
                furthest = max,
                marks = marks,
                onOpen = { onOpen(book) },
                onContinue = { onOpen(book) }
            )
            Spacer(Modifier.height(12.dp))
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun BookCard(
    book: Book,
    lastPage: Int,
    furthest: Int,
    marks: Int,
    onOpen: () -> Unit,
    onContinue: () -> Unit
) {
    val started = furthest > 0
    val fraction = (furthest.toFloat() / book.pages.toFloat()).coerceIn(0f, 1f)
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.MenuBook, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        book.title, color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        book.subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${book.author} • ${arabicNum(book.pages)} صفحة",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    Modifier.fillMaxWidth(fraction).height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (started) "وصلت لصفحة ${arabicNum(furthest)} من ${arabicNum(book.pages)}"
                    else "لسه ما بدأتش الكتاب",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                )
                Spacer(Modifier.weight(1f))
                if (marks > 0) {
                    Icon(
                        Icons.Rounded.Bookmarks, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        arabicNum(marks),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().clickable { onContinue() }
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.Bookmark, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (started) "كمّل من حيث وقفت • صفحة ${arabicNum(lastPage)}" else "افتح الكتاب",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/** A shortcut card for صفحة المزيد. */
@Composable
fun LibraryEntry(onOpen: () -> Unit) {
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
                    Icons.Rounded.LocalLibrary, null,
                    tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "المكتبة", color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "السيرة النبوية ورياض الصالحين والداء والدواء والأربعين النووية",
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

@Composable
fun BookReader(
    book: Book,
    onBack: () -> Unit,
    onImmersiveChange: (Boolean) -> Unit = {}
) {
    val ctx = LocalContext.current
    val dark = remember { Prefs.dark(ctx) }
    val holder = remember(book.id) { arrayOfNulls<PdfDoc>(1) }
    var doc by remember(book.id) { mutableStateOf<PdfDoc?>(null) }
    var preparing by remember(book.id) { mutableStateOf(true) }
    var failure by remember(book.id) { mutableStateOf<String?>(null) }

    // Unpack the bundled PDF once, then open it for rendering.
    LaunchedEffect(book.id) {
        val opened = withContext(Dispatchers.IO) {
            try {
                PdfDoc.open(BookFiles.ensure(ctx, book))
            } catch (e: Exception) {
                null
            }
        }
        if (opened == null) failure = "الكتاب مش عارف يتفتح على الجهاز ده"
        else { holder[0] = opened; doc = opened }
        preparing = false
    }
    DisposableEffect(book.id) {
        onDispose {
            holder[0]?.close()
            holder[0] = null
        }
    }

    val opened = doc
    when {
        preparing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text(
                    "بجهّز ${book.title}…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp
                )
            }
        }
        opened == null || failure != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    failure ?: "الكتاب مش عارف يتفتح",
                    color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = onBack) { Text("رجوع") }
            }
        }
        else -> BookReaderBody(
            book = book,
            doc = opened,
            dark = dark,
            onBack = onBack,
            onImmersiveChange = onImmersiveChange
        )
    }
}

@Composable
private fun BookReaderBody(
    book: Book,
    doc: PdfDoc,
    dark: Boolean,
    onBack: () -> Unit,
    onImmersiveChange: (Boolean) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val total = doc.pageCount
    val startPage = remember(book.id) { (LibraryStore.lastPage(ctx, book.id) - 1).coerceIn(0, (total - 1).coerceAtLeast(0)) }
    val pagerState = rememberPagerState(initialPage = startPage) { total }
    var zoom by remember { mutableFloatStateOf(LibraryStore.zoom(ctx)) }
    var immersive by remember { mutableStateOf(LibraryStore.immersive(ctx)) }
    var showMarks by remember { mutableStateOf(false) }
    var markVersion by remember { mutableIntStateOf(0) }
    val marks = remember(markVersion, book.id) { LibraryStore.bookmarks(ctx, book.id) }
    val current = pagerState.currentPage + 1

    // The page he is on is where the book reopens next time, and the furthest he reached is the
    // progress the shelf shows.
    LaunchedEffect(pagerState.currentPage) {
        LibraryStore.savePage(ctx, book.id, pagerState.currentPage + 1)
    }

    // Reading keeps the screen awake, and leaving the reader lets it sleep again.
    DisposableEffect(Unit) {
        val act = ctx.findActivity()
        act?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { act?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Reading-only mode takes the app bars and the phone's bars away, like the mushaf's.
    LaunchedEffect(immersive) {
        onImmersiveChange(immersive)
        val act = ctx.findActivity()
        if (act != null) {
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            if (immersive) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            onImmersiveChange(false)
            ctx.findActivity()?.let {
                WindowCompat.getInsetsController(it.window, it.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler {
        when {
            showMarks -> showMarks = false
            immersive -> {
                immersive = false
                LibraryStore.setImmersive(ctx, false)
            }
            else -> onBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!immersive) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Rounded.ArrowForward, contentDescription = "رجوع",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            book.title, color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            book.author, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        LibraryStore.toggleBookmark(ctx, book.id, current)
                        markVersion++
                    }) {
                        Icon(
                            if (marks.contains(current)) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                            contentDescription = "علامة",
                            tint = if (marks.contains(current)) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showMarks = true }) {
                        Icon(
                            Icons.Rounded.Bookmarks, contentDescription = "العلامات",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        immersive = true
                        LibraryStore.setImmersive(ctx, true)
                    }) {
                        Icon(
                            Icons.Rounded.Fullscreen, contentDescription = "قراءة فقط",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // The book turns right to left like the mushaf: pinned RTL, same pager behaviour.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        pageSpacing = 4.dp
                    ) { index ->
                        BookPageView(
                            doc = doc,
                            pageIndex = index,
                            zoom = zoom,
                            dark = dark,
                            onZoom = { z ->
                                if (kotlin.math.abs(z - zoom) > 0.001f) {
                                    zoom = z
                                    LibraryStore.setZoom(ctx, z)
                                }
                            },
                            onNext = {
                                scope.launch {
                                    pagerState.animateScrollToPage((index + 1).coerceAtMost(total - 1))
                                }
                            },
                            onPrev = {
                                scope.launch {
                                    pagerState.animateScrollToPage((index - 1).coerceAtLeast(0))
                                }
                            }
                        )
                    }
                }
            }
            if (!immersive) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MushafAction(
                                icon = if (marks.contains(current)) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                                label = "علامة",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                LibraryStore.toggleBookmark(ctx, book.id, current)
                                markVersion++
                            }
                            Spacer(Modifier.width(6.dp))
                            MushafAction(
                                icon = Icons.Rounded.Bookmarks,
                                label = "العلامات",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            ) { showMarks = true }
                            Spacer(Modifier.width(6.dp))
                            MushafAction(
                                icon = Icons.Rounded.Fullscreen,
                                label = "قراءة فقط",
                                tint = MaterialTheme.colorScheme.primary
                            ) {
                                immersive = true
                                LibraryStore.setImmersive(ctx, true)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                scope.launch { pagerState.animateScrollToPage((current - 2).coerceAtLeast(0)) }
                            }) {
                                Text("السابق", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "صفحة ${arabicNum(current)} من ${arabicNum(total)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                scope.launch { pagerState.animateScrollToPage((current).coerceAtMost(total - 1)) }
                            }) {
                                Text("التالي", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (immersive) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                shadowElevation = 3.dp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp).size(44.dp)
                    .clickable {
                        immersive = false
                        LibraryStore.setImmersive(ctx, false)
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.FullscreenExit,
                        contentDescription = "خروج من وضع القراءة فقط",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        if (showMarks) {
            AlertDialog(
                onDismissRequest = { showMarks = false },
                title = { Text("العلامات") },
                text = {
                    if (marks.isEmpty()) {
                        Text("لسه مفيش علامات في الكتاب ده. اضغط \"علامة\" وانت واقف على أي صفحة.")
                    } else {
                        LazyColumn(Modifier.heightIn(max = 420.dp)) {
                            items(marks) { p ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "صفحة ${arabicNum(p)}",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f).clickable {
                                            showMarks = false
                                            scope.launch { pagerState.scrollToPage((p - 1).coerceIn(0, total - 1)) }
                                        }.padding(vertical = 6.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            LibraryStore.removeBookmark(ctx, book.id, p)
                                            markVersion++
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline, contentDescription = "حذف العلامة",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showMarks = false }) { Text("تم") } }
            )
        }
    }
}

/** One page of a book: rendered from the PDF, then zoomed and panned exactly like a mushaf page. */
@Composable
private fun BookPageView(
    doc: PdfDoc,
    pageIndex: Int,
    zoom: Float,
    dark: Boolean,
    onZoom: (Float) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        // Rendered wider than the screen so zooming in stays sharp; capped so two pages of a
        // 2204 page book never push the app out of memory.
        val target = (widthPx * 1.7f).toInt().coerceIn(640, 1600)
        var bmp by remember(pageIndex, target) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(pageIndex, target) {
            bmp = withContext(Dispatchers.IO) { doc.render(pageIndex, target) }
        }
        val image = bmp
        if (image == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxSize().padding(horizontal = 1.dp),
                shape = RoundedCornerShape(18.dp),
                color = if (dark) Color(0xFF0D0F12) else Color.White
            ) {
                ZoomablePage(
                    zoom = zoom,
                    onZoom = onZoom,
                    imageWidth = image.width,
                    imageHeight = image.height,
                    onNextPage = onNext,
                    onPreviousPage = onPrev
                ) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = "صفحة ${arabicNum(pageIndex + 1)}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        colorFilter = if (dark) NightPage else null
                    )
                }
            }
        }
    }
}
