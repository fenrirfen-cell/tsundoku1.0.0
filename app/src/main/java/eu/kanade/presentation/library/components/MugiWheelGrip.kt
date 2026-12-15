package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.asImageBitmap
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover

/**
 * The Library thumbwheel's shared state (Fold dock in MugiReadClearWater ↔ the Library grid in LibraryContent): the
 * page's grid and books, the preview index while dragging, and jumps (scroll + highlight, never open).
 */
object MugiWheel {
    var grid: LazyGridState? = null
    val books = mutableStateOf<List<Manga>>(emptyList())
    val preview = mutableStateOf<Int?>(null)
    var scope: kotlinx.coroutines.CoroutineScope? = null

    /** Uptime (ms) of the last real sideways movement on the wheel: a still thumb for ~0.5 s shows the whole page. */
    val lastMoveAt = androidx.compose.runtime.mutableLongStateOf(0L)
    const val HOLD_MS = 500L

    /** During a drag: the grid follows focus (the focused book is scrolled into view, never opened). */
    fun follow(index: Int) {
        val g = grid ?: return
        val item = MugiThumbwheelMath.gridIndex(index)
        val info = g.layoutInfo
        val v = info.visibleItemsInfo.firstOrNull { it.index == item }
        // the whole cover must sit in the upper ~55 % of the page: the info card and the dock cover the rest
        val clearBottom = info.viewportStartOffset + (info.viewportEndOffset - info.viewportStartOffset) * 0.55f
        val inView = v != null && v.offset.y >= info.viewportStartOffset && v.offset.y + v.size.height <= clearBottom
        if (!inView) scope?.launch { runCatching { g.animateScrollToItem(item, -(info.viewportSize.height * 0.12f).toInt()) } }
    }

    /** The first book in view (grid item 0 is the page header). */
    fun focused(): Int = ((grid?.firstVisibleItemIndex ?: 1) - 1).coerceAtLeast(0)

    /** The book the ‹ › arrows and the wheel start from (one book per step, this category only). */
    var cursor: Int? = null

    /** A deliberate release: open this book once its preview has visibly rendered (MugiWheelPreview does it). */
    val pendingOpen = mutableStateOf<Long?>(null)
    fun openAfterPreview(mangaId: Long) { pendingOpen.value = mangaId }

    /** After Back from the reader: bring this book (same shelf) back into view, then forget it. */
    var returnToId: Long? = null

    fun restoreReturn() {
        val id = returnToId ?: return
        val i = books.value.indexOfFirst { it.id == id }
        if (i < 0) return
        returnToId = null
        cursor = i
        val g = grid ?: return
        scope?.launch {
            runCatching { g.scrollToItem(MugiThumbwheelMath.gridIndex(i), -(g.layoutInfo.viewportSize.height * 0.12f).toInt()) }
            MugiWheelHighlight.id.value = id
            kotlinx.coroutines.delay(3000) // long enough to spot after Back (1.6 s had faded by the r736 frame)
            if (MugiWheelHighlight.id.value == id) MugiWheelHighlight.id.value = null
        }
    }

    fun step(delta: Int) {
        val list = books.value
        if (list.isEmpty()) return
        val from = (cursor ?: focused()).coerceIn(0, list.lastIndex)
        val to = (from + delta).coerceIn(0, list.lastIndex)
        cursor = to
        jump(to)
    }

    fun jump(index: Int) {
        val list = books.value
        if (list.isEmpty()) return
        val i = index.coerceIn(0, list.lastIndex)
        MugiWheelHighlight.id.value = list[i].id
        scope?.launch {
            runCatching { grid?.animateScrollToItem(MugiThumbwheelMath.gridIndex(i)) }
            kotlinx.coroutines.delay(1600)
            if (MugiWheelHighlight.id.value == list[i].id) MugiWheelHighlight.id.value = null
        }
    }
}

/**
 * While the dock's wheel is dragged (Read-wheel handoff): ONE cover with its book info above the island — title,
 * "i / n", format · genre, a short premise and the saved position (or "First page · Chapter 1" for an unread book),
 * "Release to read". A still thumb for ~0.5 s on the same book shows that whole page at reader size (uncropped) in
 * place of the card; the wheel stays visible; moving sideways brings the card back. Late page results for a book that
 * is no longer focused are dropped.
 */
@Composable
internal fun MugiWheelPreview(accent: Color, modifier: Modifier = Modifier) {
    val shown = MugiWheel.preview.value ?: return
    val books = MugiWheel.books.value
    val m = books.getOrNull(shown) ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    var target by remember(m.id) { mutableStateOf<MugiWheelTarget.Target?>(null) }
    androidx.compose.runtime.LaunchedEffect(m.id) { target = MugiWheelTarget.resolve(m.id) }
    // hold: same book, no sideways movement for HOLD_MS
    var holding by remember(m.id) { mutableStateOf(false) }
    val lastMove = MugiWheel.lastMoveAt.longValue
    androidx.compose.runtime.LaunchedEffect(m.id, lastMove) {
        if (MugiWheel.pendingOpen.value == m.id) return@LaunchedEffect
        holding = false
        kotlinx.coroutines.delay(MugiWheel.HOLD_MS)
        holding = true
    }
    var page by remember(m.id) { mutableStateOf<MugiWheelTarget.Page?>(null) }
    androidx.compose.runtime.LaunchedEffect(m.id, target, holding) {
        val t = target ?: return@LaunchedEffect
        if (holding && page == null) page = MugiWheelTarget.loadPage(context, t)
    }
    // deliberate release: keep this book's preview on screen until the page has rendered, then open the reader at the
    // same book, source and position (the preview's loader result is reused through MugiAutoRace); a different book
    // or leaving cancels
    val pending = MugiWheel.pendingOpen.value
    androidx.compose.runtime.LaunchedEffect(pending, m.id, target) {
        if (pending == null) return@LaunchedEffect
        if (pending != m.id) { MugiWheel.pendingOpen.value = null; return@LaunchedEffect }
        holding = true
        val t = target ?: return@LaunchedEffect
        kotlinx.coroutines.withTimeoutOrNull(7_000) {
            while (page == null) kotlinx.coroutines.delay(50)
        }
        if (page != null && page !is MugiWheelTarget.Page.Unavailable) kotlinx.coroutines.delay(450)
        if (MugiWheel.pendingOpen.value == m.id) {
            MugiWheel.pendingOpen.value = null
            MugiWheel.returnToId = m.id
            MugiWheel.preview.value = null
            MugiWheelTarget.open(context, t)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { MugiWheel.pendingOpen.value = null } }
    val showPage = holding && page != null && page !is MugiWheelTarget.Page.Unavailable
    Box(modifier) {
        androidx.compose.animation.AnimatedVisibility(
            visible = showPage,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            modifier = Modifier.fillMaxSize(),
        ) {
            // the whole page at reader size: the full width above the dock, uncropped (Fit)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(6.dp)).background(Color(0xFFF2F2F2)).padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when (val p = page) {
                        is MugiWheelTarget.Page.Image -> androidx.compose.foundation.Image(
                            p.bitmap, contentDescription = "${m.title}, ${target?.chapterLabel.orEmpty()}, page ${(target?.page ?: 0) + 1}",
                            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                        )
                        is MugiWheelTarget.Page.Text -> Text(p.text.take(1800), color = Color(0xFF15171C), fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(10.dp))
                        else -> Unit
                    }
                }
                Text("Move to browse  ·  Release to read", color = Color(0xFFB9BEC9), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = !showPage,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            WheelInfoCard(m, shown, books.size, target, accent)
        }
    }
}

@Composable
private fun WheelInfoCard(m: Manga, index: Int, count: Int, t: MugiWheelTarget.Target?, accent: Color) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(horizontal = 12.dp)
            .clip(shape).background(Color(0xF2141A22))
            .border(1.dp, Color(0x40FFFFFF), shape)
            .padding(10.dp),
    ) {
        Box(Modifier.size(width = 72.dp, height = 104.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1B1F27))) {
            AsyncImage(m.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(m.title, color = Color(0xFFF5F7FA), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${index + 1} / $count", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, top = 3.dp))
            }
            // r734 handoff: genre · status / You're on (or Not started) / Latest update / Last read · source
            val kind = listOfNotNull(m.genre?.firstOrNull() ?: MugiWheelInfo.format(m), MugiWheelInfo.status(m.status)).joinToString(" · ")
            if (kind.isNotBlank()) Text(kind, color = Color(0xFFB9BEC9), fontSize = 12.sp, maxLines = 1)
            val now = System.currentTimeMillis()
            Text(
                when {
                    t == null -> " "
                    t.started -> "You're on · ${MugiWheelInfo.chapterNo(t.chapter)} · Page ${t.page + 1}"
                    else -> "Not started"
                },
                color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 4.dp),
            )
            t?.latest?.let { l ->
                Text(
                    listOfNotNull("Latest update · $l", MugiWheelInfo.age(t.latestAt, now)).joinToString(" · "),
                    color = Color(0xFFE3E7EE), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (t != null && (t.lastReadAt > 0 || t.sourceName != null)) {
                Text(
                    listOfNotNull(MugiWheelInfo.age(t.lastReadAt, now)?.let { "Last read · $it" }, t.sourceName).joinToString(" · "),
                    color = Color(0xFFB9BEC9), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text("Release to read", color = Color(0xFF8D94A1), fontSize = 11.sp)
        }
    }
}

/** Pure helpers for the info card (unit-tested). */
object MugiWheelInfo {
    /** First sentence(s) of the description, ≤ 140 chars, no spoiler-ish source notes. */
    fun premise(description: String?): String? {
        val d = description?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() } ?: return null
        if (d.length <= 140) return d
        val cut = d.take(140)
        val dot = cut.lastIndexOf(". ")
        return if (dot >= 60) cut.substring(0, dot + 1) else cut.trimEnd() + "…"
    }

    /** Novel chapter HTML → readable paragraphs (unit-tested). */
    fun plainText(raw: String): String {
        if (!raw.contains('<')) return raw.trim()
        val withBreaks = raw.replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</h\\d>"), "\n")
        val noTags = withBreaks.replace(Regex("(?s)<(script|style)[^>]*>.*?</\\1>"), "").replace(Regex("<[^>]+>"), "")
        val unescaped = noTags.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&rsquo;", "\u2019").replace("&lsquo;", "\u2018")
            .replace("&ldquo;", "\u201C").replace("&rdquo;", "\u201D").replace("&hellip;", "\u2026")
        return unescaped.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    /** "2 h ago", "3 d ago", "5 mo ago" (unit-tested); null for unknown dates. */
    fun age(at: Long, now: Long): String? {
        if (at <= 0L) return null
        val m = ((now - at).coerceAtLeast(0L)) / 60_000L
        return when {
            m < 60 -> "${m.coerceAtLeast(1)} min ago"
            m < 60 * 24 -> "${m / 60} h ago"
            m < 60 * 24 * 30 -> "${m / (60 * 24)} d ago"
            m < 60 * 24 * 365 -> "${m / (60 * 24 * 30)} mo ago"
            else -> "${m / (60 * 24 * 365)} y ago"
        }
    }

    fun status(s: Long): String? = when (s) {
        1L -> "Ongoing"
        2L -> "Completed"
        3L -> "Licensed"
        4L -> "Publishing finished"
        5L -> "Cancelled"
        6L -> "On hiatus"
        else -> null
    }

    fun chapterNo(c: tachiyomi.domain.chapter.model.Chapter): String =
        if (c.chapterNumber >= 0) "Ch ${c.chapterNumber.toString().removeSuffix(".0")}" else c.name

    fun format(m: Manga): String? {
        val g = m.genre.orEmpty().map { it.lowercase() }
        return when {
            g.any { it.contains("novel") } -> "Novel"
            g.any { it == "manhwa" || it == "webtoon" } -> "Webtoon"
            g.any { it == "manhua" } -> "Manhua"
            g.any { it == "manga" } -> "Manga"
            else -> null
        }
    }
}

/** The book the wheel last landed on, briefly highlighted in the grid (id, or null). */
object MugiWheelHighlight {
    val id = mutableStateOf<Long?>(null)
}

/**
 * Library thumbwheel at the island (design handoff p.12): a short glass grip "−  ✦  −" right above the island. Drag it
 * sideways to move through the page's books: three small covers turn past (previous, current, next) with
 * "title · i / n"; letting go scrolls the grid to that book and highlights it, never opens it. The drag starts only on
 * the grip, so the island's own swipe and the compass hold are untouched; the island's compaction is held meanwhile.
 * Shown on pages with at least MugiThumbwheelMath.MIN_BOOKS books.
 */
@Composable
internal fun MugiWheelGrip(grid: LazyGridState?, books: List<Manga>, accent: Color, modifier: Modifier = Modifier) {
    if (grid == null || books.size < MugiThumbwheelMath.MIN_BOOKS) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var pos by remember { mutableFloatStateOf(0f) } // in books, fractional
    var shown by remember { mutableIntStateOf(0) }
    val perBookPx = 18f // a short swipe moves a few books; a long one goes far
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (dragging) {
            // three covers turning past, the current one in front
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                listOf(shown - 1, shown, shown + 1).forEach { i ->
                    val m = books.getOrNull(i)
                    val front = i == shown
                    val frac = pos - shown
                    Box(
                        Modifier
                            .size(width = if (front) 74.dp else 56.dp, height = if (front) 104.dp else 80.dp)
                            .graphicsLayer {
                                rotationY = ((i - shown) * 28f) - frac * 28f
                                alpha = if (m == null) 0f else if (front) 1f else 0.75f
                                cameraDistance = 12f * density
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1B1F27))
                            .then(if (front) Modifier.border(2.dp, accent, RoundedCornerShape(10.dp)) else Modifier),
                    ) {
                        if (m != null) AsyncImage(m.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    }
                }
            }
            Text(
                "${books.getOrNull(shown)?.title.orEmpty()} · ${shown + 1} / ${books.size}",
                color = Color(0xFFF5F7FA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 280.dp).padding(top = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0xE6151820)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        // the grip
        Row(
            Modifier
                .height(30.dp)
                .width(150.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
                .then(
                    if (dragging) Modifier.border(1.dp, accent, RoundedCornerShape(15.dp))
                    else Modifier.border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, RoundedCornerShape(15.dp)),
                )
                .semantics { contentDescription = "Thumbwheel: drag sideways to move through ${books.size} books" }
                .pointerInput(books.size) {
                    var last = -1
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragging = true
                            eu.kanade.presentation.components.MugiReadScrollGuard.frozen = true
                            pos = (grid.firstVisibleItemIndex - 1).coerceAtLeast(0).toFloat()
                            shown = pos.toInt(); last = shown
                        },
                        onDragEnd = {
                            dragging = false
                            eu.kanade.presentation.components.MugiReadScrollGuard.frozen = false
                            val target = shown
                            MugiWheelHighlight.id.value = books.getOrNull(target)?.id
                            scope.launch {
                                runCatching { grid.animateScrollToItem(MugiThumbwheelMath.gridIndex(target)) }
                                kotlinx.coroutines.delay(1600)
                                MugiWheelHighlight.id.value = null
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            eu.kanade.presentation.components.MugiReadScrollGuard.frozen = false
                        },
                    ) { change, dx ->
                        change.consume()
                        pos = (pos + dx / perBookPx).coerceIn(0f, (books.size - 1).toFloat())
                        shown = (pos + 0.5f).toInt().coerceIn(0, books.size - 1)
                        if (shown != last) {
                            last = shown
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB9BEC9)))
            Text("✦", color = accent, fontSize = 15.sp)
            Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB9BEC9)))
        }
    }
}

/**
 * Read wheel (owner's Read-wheel handoff, Dec 15): where a book opens and what its page looks like.
 * One resolver for the info card, the hold preview and release-to-read, so all three agree: an unread book opens at
 * the first readable page of its first chapter, a started book at its last saved position. Previewing never marks
 * anything read (pages are only loaded, not reported to history or trackers).
 */
object MugiWheelTarget {
    data class Target(
        val mangaId: Long,
        val chapter: tachiyomi.domain.chapter.model.Chapter,
        /** 0-based page in that chapter. */
        val page: Int,
        val started: Boolean,
        val chapterLabel: String,
        /** Newest chapter (by number, else source order) and when it was uploaded / fetched. */
        val latest: String? = null,
        val latestAt: Long = 0L,
        /** When this book was last opened in the reader (history), and the source it reads from. */
        val lastReadAt: Long = 0L,
        val sourceName: String? = null,
    )

    /** Pure (unit-tested): the chapter + page to open, from chapters in reading order (oldest first). */
    fun pick(chapters: List<tachiyomi.domain.chapter.model.Chapter>): Pair<tachiyomi.domain.chapter.model.Chapter, Int>? {
        if (chapters.isEmpty()) return null
        val inProgress = chapters.lastOrNull { !it.read && it.lastPageRead > 0 }
        if (inProgress != null) return inProgress to inProgress.lastPageRead.toInt()
        val lastRead = chapters.indexOfLast { it.read }
        if (lastRead < 0) return chapters.first() to 0
        val next = chapters.getOrNull(lastRead + 1) ?: return chapters[lastRead] to 0
        return next to 0
    }

    suspend fun resolve(mangaId: Long): Target? = runCatching {
        val chapters = Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>()
            .await(mangaId, applyScanlatorFilter = true)
            .sortedByDescending { it.sourceOrder }
        val (c, page) = pick(chapters) ?: return@runCatching null
        val history = runCatching { Injekt.get<tachiyomi.domain.history.interactor.GetHistory>().await(mangaId) }.getOrNull().orEmpty()
        // opened in the reader at least once (history), even if still on page 1, counts as started (r735 emulator:
        // "Not started" next to "Last read · 2 min ago")
        val started = chapters.any { it.read || it.lastPageRead > 0 } || history.isNotEmpty()
        val label = if (c.chapterNumber >= 0) "Chapter ${c.chapterNumber.toString().removeSuffix(".0")}" else c.name
        val newest = chapters.maxWithOrNull(compareBy({ it.chapterNumber }, { it.dateUpload }))
        val lastRead = history.maxOfOrNull { it.readAt?.time ?: 0L } ?: 0L
        val sourceName = runCatching {
            val manga = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId)
            manga?.let { Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(it.source).name }
        }.getOrNull()
        Target(
            mangaId, c, page, started, label,
            latest = newest?.let { MugiWheelInfo.chapterNo(it) },
            latestAt = newest?.let { if (it.dateUpload > 0) it.dateUpload else it.dateFetch } ?: 0L,
            lastReadAt = lastRead,
            sourceName = sourceName,
        )
    }.getOrNull()

    /** Opens the reader on [t] (its saved page for a started chapter, the first page otherwise). */
    fun open(context: android.content.Context, t: Target) {
        context.startActivity(eu.kanade.tachiyomi.ui.reader.ReaderActivity.newIntent(context, t.mangaId, t.chapter.id))
    }

    sealed interface Page {
        data class Image(val bitmap: androidx.compose.ui.graphics.ImageBitmap) : Page
        data class Text(val text: String) : Page
        data object Unavailable : Page
    }

    /** The page at [t], loaded the way the reader loads it (same book and source); capped to ~2000 px. */
    suspend fun loadPage(context: android.content.Context, t: Target): Page = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val manga = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(t.mangaId) ?: return@withContext Page.Unavailable
        val source = Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(manga.source)
        // r730 emulator: reading a local / downloaded archive through the reader's native archive loader during the
        // hold killed the app (black screen, then the Cinema launcher). Archives and folders are read here with plain
        // java.util.zip / file listing; only online chapters go through the reader's HTTP page loader.
        val sChapter = eu.kanade.tachiyomi.ui.reader.model.ReaderChapter(t.chapter).chapter
        val offline: com.hippo.unifile.UniFile? = runCatching {
            val dm = Injekt.get<eu.kanade.tachiyomi.data.download.DownloadManager>()
            if (dm.isChapterDownloaded(t.chapter.name, t.chapter.scanlator, t.chapter.url, manga.title, manga.source, skipCache = true)) {
                Injekt.get<eu.kanade.tachiyomi.data.download.DownloadProvider>().findChapterDir(t.chapter.name, t.chapter.scanlator, t.chapter.url, manga.title, source)
            } else if (source is tachiyomi.source.local.LocalSource) {
                when (val f = source.getFormat(sChapter)) {
                    is tachiyomi.source.local.io.Format.Archive -> f.file
                    is tachiyomi.source.local.io.Format.Directory -> f.file
                    else -> null
                }
            } else null
        }.getOrNull()
        if (offline != null && !source.isNovelSource) return@withContext offlinePage(offline, t.page)
        // novels (owner's 38784 @0:24–0:27): the text page comes from the reader's own novel loader
        if (!source.isNovelSource && (source is tachiyomi.source.local.LocalSource || source !is eu.kanade.tachiyomi.source.online.HttpSource)) return@withContext Page.Unavailable
        val loader = eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader(context, Injekt.get(), Injekt.get(), manga, source)
        val rc = eu.kanade.tachiyomi.ui.reader.model.ReaderChapter(t.chapter)
        rc.ref()
        try {
            kotlinx.coroutines.withTimeoutOrNull(8_000) { loader.loadChapter(rc) } ?: return@withContext Page.Unavailable
            val pages = rc.pages ?: return@withContext Page.Unavailable
            val page = pages.getOrNull(t.page.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) ?: return@withContext Page.Unavailable
            page.text?.takeIf { it.isNotBlank() }?.let { return@withContext Page.Text(MugiWheelInfo.plainText(it)) }
            val pl = rc.pageLoader
            if (source.isNovelSource && pl != null) {
                // the reader's own novel path (novel sources and Auto's backup alike): wait for the saved chapter text
                val ok = kotlinx.coroutines.coroutineScope {
                    eu.kanade.tachiyomi.ui.reader.viewer.text.shared.NovelPageLoader.awaitPageText("MugiWheel", page, pl, 8_000, this)
                }
                return@withContext page.text?.takeIf { ok && it.isNotBlank() }?.let { Page.Text(MugiWheelInfo.plainText(it)) } ?: Page.Unavailable
            }
            kotlinx.coroutines.coroutineScope {
                val job = launch { runCatching { pl?.loadPage(page) } }
                kotlinx.coroutines.withTimeoutOrNull(6_000) {
                    page.statusFlow.first { it == eu.kanade.tachiyomi.source.model.Page.State.Ready || it is eu.kanade.tachiyomi.source.model.Page.State.Error || page.stream != null }
                }
                job.cancel()
            }
            val open = page.stream ?: return@withContext Page.Unavailable
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outHeight / sample > 2000 || bounds.outWidth / sample > 2000) sample *= 2
            val bmp = open().use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
                ?: return@withContext Page.Unavailable
            Page.Image(bmp.asImageBitmap())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Page.Unavailable
        } finally {
            rc.unref()
        }
    }

    private val imageExt = Regex("\\.(jpe?g|png|webp|gif|avif|bmp|jxl)$", RegexOption.IGNORE_CASE)

    /** Pure (unit-tested): page files in reading order (natural sort by name). */
    fun pageOrder(names: List<String>): List<String> = names.filter { imageExt.containsMatchIn(it) && !it.substringAfterLast('/').startsWith(".") }
        .sortedWith { a, b -> naturalCompare(a.lowercase(), b.lowercase()) }

    private fun naturalCompare(a: String, b: String): Int {
        val ra = Regex("\\d+|\\D+").findAll(a).map { it.value }.toList()
        val rb = Regex("\\d+|\\D+").findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(ra.size, rb.size)) {
            val x = ra[i]; val y = rb[i]
            val c = if (x[0].isDigit() && y[0].isDigit()) (x.toBigInteger().compareTo(y.toBigInteger())) else x.compareTo(y)
            if (c != 0) return c
        }
        return ra.size - rb.size
    }

    private fun decode(bytes: ByteArray): Page {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outHeight / sample > 2000 || bounds.outWidth / sample > 2000) sample *= 2
        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return Page.Unavailable
        return Page.Image(bmp.asImageBitmap())
    }

    /** A downloaded / local chapter: a folder of images or a CBZ / ZIP, read without the native archive loader. */
    private fun offlinePage(file: com.hippo.unifile.UniFile, page: Int): Page = runCatching {
        if (file.isDirectory) {
            val files = file.listFiles().orEmpty().filter { it.isFile }
            val byName = files.associateBy { it.name.orEmpty() }
            val order = pageOrder(byName.keys.toList())
            val pick = order.getOrNull(page.coerceIn(0, (order.size - 1).coerceAtLeast(0))) ?: return Page.Unavailable
            val bytes = byName[pick]?.openInputStream()?.use { it.readBytes() } ?: return Page.Unavailable
            return decode(bytes)
        }
        val names = ArrayList<String>()
        java.util.zip.ZipInputStream(file.openInputStream().buffered()).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory) names += e.name }
        }
        val order = pageOrder(names)
        val pick = order.getOrNull(page.coerceIn(0, (order.size - 1).coerceAtLeast(0))) ?: return Page.Unavailable
        java.util.zip.ZipInputStream(file.openInputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == pick) return decode(z.readBytes())
            }
        }
        Page.Unavailable
    }.getOrElse { Page.Unavailable }
}
