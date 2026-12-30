package eu.kanade.presentation.library.components

import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.outlined.Visibility
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.components.mugiGlass
import kotlinx.coroutines.async
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack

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
    private var scrollJob: kotlinx.coroutines.Job? = null
    private var highlightJob: kotlinx.coroutines.Job? = null
    private var arrowDismissJob: kotlinx.coroutines.Job? = null
    val arrowBrowsing = mutableStateOf(false)

    fun moved(now: Long) {
        ready.value = null
        lastMoveAt.longValue = now
    }

    fun attach(
        nextGrid: LazyGridState?,
        nextBooks: List<Manga>,
        nextScope: kotlinx.coroutines.CoroutineScope,
    ) {
        val oldId = cursor?.let { books.value.getOrNull(it)?.id }
        if (grid !== nextGrid || oldId != cursor?.let { nextBooks.getOrNull(it)?.id }) {
            scrollJob?.cancel()
            highlightJob?.cancel()
            cursor = null
            MugiWheelHighlight.id.value = null
            dismissPreview()
        }
        grid = nextGrid
        scope = nextScope
        if (books.value != nextBooks) books.value = nextBooks
    }

    fun detach() {
        scrollJob?.cancel()
        highlightJob?.cancel()
        MugiWheelHighlight.id.value = null
        dismissPreview()
        books.value = emptyList()
        cardHeightPx.intValue = 0
        cursor = null
        grid = null
        scope = null
    }

    /** During a drag: the grid follows focus (the focused book is scrolled into view, never opened). */
    fun follow(index: Int) {
        val g = grid ?: return
        val item = MugiThumbwheelMath.gridIndex(index)
        scrollJob?.cancel()
        scrollJob = scope?.launch {
            val before = g.layoutInfo
            val wasOffBottom = item > (before.visibleItemsInfo.lastOrNull()?.index ?: item)
            if (before.visibleItemsInfo.none { it.index == item }) {
                g.scrollToItem(item, -topReservePx.toInt())
            }
            val layout = g.layoutInfo
            val tile = layout.visibleItemsInfo.firstOrNull { it.index == item } ?: return@launch
            // Use the measured tile, including the title and progress, with room for its lift.
            val top = layout.viewportStartOffset + layout.beforeContentPadding + topReservePx
            val bottom = layout.viewportEndOffset - maxOf(layout.afterContentPadding.toFloat(), bottomReservePx)
            val tileBottom = tile.offset.y + tile.size.height
            val delta = when {
                tile.size.height > bottom - top -> tile.offset.y - top
                wasOffBottom || tileBottom > bottom -> tileBottom - bottom
                tile.offset.y < top -> tile.offset.y - top
                else -> 0f
            }
            if (delta != 0f) g.scrollBy(delta)
        }
    }

    /** The first book in view (grid item 0 is the page header). */
    fun focused(): Int = ((grid?.firstVisibleItemIndex ?: 1) - 1).coerceAtLeast(0)

    /** The book the ‹ › arrows and the wheel start from (one book per step, this category only). */
    var cursor: Int? = null

    /** The book whose preview page / text has been visible long enough (~350 ms): releasing now opens it. */
    val ready = mutableStateOf<Long?>(null)
    /** Released before [ready]: its preview stays on screen with "Open chapter". */
    val pinned = mutableStateOf<Long?>(null)
    /** Open this book now (MugiWheelPreview does it, with the resolved target). */
    val openNow = mutableStateOf<Long?>(null)
    const val READY_MS = 350L
    const val SETTLE_MS = 200L

    /** A deliberate release on [mangaId] (r736 handoff). */
    fun release(mangaId: Long) {
        // owner (Dec 16): the preview stays on screen until Open chapter is tapped (never opens by itself)
        pinned.value = mangaId
    }

    /** Unread chapters of the books on the dial, for "12 min to catch up". */
    var unread: Map<Long, Long> = emptyMap()

    /** The full preview of one book, straight from its card. */
    fun show(index: Int, mangaId: Long) {
        dismissPreview()
        cursor = index
        preview.value = index
        pinned.value = mangaId
    }

    /** Puts the dial's card away and goes back to the top of the shelf. */
    fun toTop() {
        val g = grid
        dismissPreview()
        cursor = null
        scrollJob?.cancel()
        scrollJob = scope?.launch { g?.animateScrollToItem(0) }
    }

    fun dismissPreview() {
        arrowDismissJob?.cancel()
        arrowBrowsing.value = false
        pinned.value = null; ready.value = null; openNow.value = null
        preview.value = null
    }

    /** Space the focused cover must keep clear: header at the top, info card + dock at the bottom (px). */
    var topReservePx = 0f
    var bottomReservePx = 0f
    val cardHeightPx = mutableIntStateOf(0)

    /** After Back from the reader: bring this book (same shelf) back into view, then forget it. */
    var returnToId: Long? = null
    var returnScroll: Pair<Int, Int>? = null

    fun restoreReturn() {
        val id = returnToId ?: return
        val i = books.value.indexOfFirst { it.id == id }
        if (i < 0) return
        val g = grid ?: return
        val owner = scope ?: return
        returnToId = null
        cursor = i
        val at = returnScroll
        returnScroll = null
        scrollJob?.cancel()
        scrollJob = owner.launch {
            // Restore the exact position if the saved index still exists in this shelf.
            if (at != null && at.first < g.layoutInfo.totalItemsCount) g.scrollToItem(at.first, at.second)
            else g.scrollToItem(MugiThumbwheelMath.gridIndex(i), -topReservePx.toInt())
            highlight(id, 3000L)
        }
    }

    fun step(delta: Int) {
        // an arrow only browses: a pinned / held preview closes, the reader never opens
        if (pinned.value != null || preview.value != null) dismissPreview()
        val list = books.value
        if (list.isEmpty()) return
        val from = (cursor ?: focused()).coerceIn(0, list.lastIndex)
        val to = (from + delta).coerceIn(0, list.lastIndex)
        cursor = to
        arrowBrowsing.value = true
        preview.value = to
        jump(to)
        // regular side: the card stays until you put it away (owner, Dec 30)
        if (eu.kanade.presentation.components.MugiIslandLook.secretNow()) arrowDismissJob = scope?.launch {
            kotlinx.coroutines.delay(3000L)
            if (arrowBrowsing.value) dismissPreview()
        }
    }

    fun jump(index: Int) {
        val list = books.value
        if (list.isEmpty()) return
        val i = index.coerceIn(0, list.lastIndex)
        highlight(list[i].id, if (arrowBrowsing.value) 3000L else 1600L)
        follow(i)
    }

    private fun highlight(id: Long, duration: Long) {
        highlightJob?.cancel()
        MugiWheelHighlight.id.value = id
        highlightJob = scope?.launch {
            kotlinx.coroutines.delay(duration)
            if (MugiWheelHighlight.id.value == id) MugiWheelHighlight.id.value = null
        }
    }
}

/** The wheel shows a compact reading summary and replaces it with the chapter preview after a hold. */
@Composable
internal fun MugiWheelPreview(accent: Color, modifier: Modifier = Modifier) {
    val W = MugiWheel
    val shown = W.preview.value ?: return
    val books = W.books.value
    val m = books.getOrNull(shown) ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    var target by remember(m.id) { mutableStateOf<MugiWheelTarget.Target?>(null) }
    var resolving by remember(m.id) { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(m.id) {
        target = MugiWheelTarget.resolve(m.id)
        resolving = false
    }
    val pinned = W.pinned.value == m.id
    // hold: same book, no sideways movement for HOLD_MS (or released early: the preview stays)
    var still by remember(m.id) { mutableStateOf(false) }
    val lastMove = W.lastMoveAt.longValue
    val arrows = W.arrowBrowsing.value
    androidx.compose.runtime.LaunchedEffect(m.id, lastMove, arrows) {
        still = false
        if (!arrows) {
            kotlinx.coroutines.delay(W.HOLD_MS)
            still = true
        }
    }
    val holding = !arrows && (still || pinned)
    // moving to another book invalidates the previous preview
    androidx.compose.runtime.LaunchedEffect(m.id) {
        if (W.ready.value != m.id) W.ready.value = null
        if (W.pinned.value != null && W.pinned.value != m.id) W.pinned.value = null
    }
    // owner (Dec 16): start loading once the wheel has settled on a book (~0.2 s still), not after the full hold; a new
    // book cancels the old load (the effect is keyed by the book), and the race's verified page is reused by the loader
    var settled by remember(m.id) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(m.id, lastMove) {
        settled = false
        kotlinx.coroutines.delay(W.SETTLE_MS)
        settled = true
    }
    var page by remember(m.id) { mutableStateOf<MugiWheelTarget.Page?>(null) }
    var attempt by remember(m.id) { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(m.id, target, settled || holding, attempt) {
        val t = target ?: return@LaunchedEffect
        if ((settled || holding) && page == null) page = MugiWheelTarget.loadPage(context, t)
    }
    val visiblePage = page ?: MugiWheelTarget.Page.Unavailable.takeIf { !resolving && target == null }
    val content = visiblePage is MugiWheelTarget.Page.Readable
    val showPanel = holding
    // "Release to read" only after the real page / text has been visible ~350 ms
    androidx.compose.runtime.LaunchedEffect(m.id, lastMove, showPanel, content) {
        if (showPanel && content) {
            kotlinx.coroutines.delay(W.READY_MS)
            W.ready.value = m.id
        } else if (W.ready.value == m.id) {
            W.ready.value = null
        }
    }
    val ready = W.ready.value == m.id
    // open: same book, source, chapter and page as the preview
    val openReq = W.openNow.value
    androidx.compose.runtime.LaunchedEffect(openReq, target) {
        if (openReq != m.id) return@LaunchedEffect
        val t = target ?: return@LaunchedEffect
        W.openNow.value = null
        W.pinned.value = null
        W.ready.value = null
        W.returnToId = m.id
        W.grid?.let { g -> W.returnScroll = g.firstVisibleItemIndex to g.firstVisibleItemScrollOffset }
        W.preview.value = null
        MugiWheelTarget.open(context, t, page as? MugiWheelTarget.Page.Readable)
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { W.pinned.value = null; W.ready.value = null; W.openNow.value = null } }
    androidx.activity.compose.BackHandler(enabled = pinned || (arrows && !eu.kanade.presentation.components.MugiIslandLook.secretNow())) { W.dismissPreview() }
    val novelLook = remember { MugiNovelLook.current() }
    Box(modifier) {
        androidx.compose.animation.AnimatedVisibility(
            visible = showPanel,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                // opaque from its first frame (no Library grid through it at 0:04 of 39034); full height once released
                Modifier.fillMaxSize().background(Color(0xFF0C0C0E)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.IconButton(onClick = { W.dismissPreview() }) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close preview", tint = Color(0xFFF5F6F8))
                    }
                    Text(
                        target?.let {
                            val pageIndex = (visiblePage as? MugiWheelTarget.Page.Readable)?.index ?: it.page
                            val position = if (it.novel) "${it.page.coerceIn(0, 100)}% read" else "Page ${pageIndex + 1}"
                            "${MugiWheelInfo.chapterNo(it.chapter).replace("Ch ", "Chapter ")} · $position"
                        } ?: m.title,
                        color = Color(0xFFF5F6F8), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                Box(
                    Modifier.weight(1f).widthIn(max = 500.dp).fillMaxWidth()
                        .padding(horizontal = 6.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (visiblePage is MugiWheelTarget.Page.Text) novelLook.background else Color(0xFF0E0E10)),
                    contentAlignment = Alignment.Center,
                ) {
                    when (val p = visiblePage) {
                        is MugiWheelTarget.Page.Image -> {
                            val aspect = p.bitmap.width.toFloat() / p.bitmap.height
                            val description = "${m.title}, ${target?.chapterLabel.orEmpty()}, page ${p.index + 1}"
                            if (aspect < 0.60f) {
                                // A tall webtoon strip is readable at page width. Scroll it after
                                // an early release without changing the reader's resume position.
                                Column(
                                    Modifier.fillMaxWidth().fillMaxHeight()
                                        .verticalScroll(rememberScrollState(), enabled = pinned),
                                ) {
                                    androidx.compose.foundation.Image(
                                        p.bitmap, contentDescription = description,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(aspect),
                                    )
                                }
                            } else {
                                androidx.compose.foundation.Image(
                                    p.bitmap, contentDescription = description,
                                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        // the novel reader's own type: its font size, line height, family, colours and side margins
                        is MugiWheelTarget.Page.Text -> Text(
                            p.text, color = novelLook.text, fontSize = novelLook.size.sp, lineHeight = (novelLook.size * novelLook.line).sp,
                            fontFamily = novelLook.family,
                            modifier = Modifier.fillMaxSize()
                                .verticalScroll(rememberScrollState(), enabled = pinned)
                                .padding(start = novelLook.marginStart.dp, end = novelLook.marginEnd.dp, top = 14.dp, bottom = 14.dp),
                        )
                        MugiWheelTarget.Page.Unavailable -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Couldn't load this chapter's preview", color = Color(0xFFB4B5BA), fontSize = 14.sp)
                            if (pinned && target != null) Text(
                                "Try again", color = accent, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { page = null; attempt++ }.padding(horizontal = 20.dp, vertical = 14.dp),
                            )
                        }
                        null -> Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                            Text("Loading preview…", color = Color(0xFFB4B5BA), fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
                if (pinned) {
                    val canOpen = visiblePage != null && target != null
                    androidx.compose.material3.OutlinedButton(
                        onClick = { W.openNow.value = m.id },
                        enabled = canOpen,
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, if (canOpen) accent else Color(0x55FFFFFF)),
                        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF5F6F8)),
                        modifier = Modifier.padding(vertical = 3.dp).widthIn(min = 200.dp),
                    ) {
                        Text(
                            when {
                                canOpen -> "Open chapter"
                                visiblePage == MugiWheelTarget.Page.Unavailable -> "No chapter available"
                                else -> "Loading preview…"
                            },
                            fontSize = 15.sp,
                        )
                    }
                } else {
                    Text(
                        when {
                            visiblePage == null -> "Loading preview…"
                            else -> "Release to keep the preview open"
                        },
                        color = if (ready) accent else Color(0xFFB4B5BA), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = !showPanel,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (!eu.kanade.presentation.components.MugiIslandLook.secretNow()) MugiGlassDialCard(
                m, shown, books.size, target, resolved = !resolving,
                modifier = Modifier.onSizeChanged { if (it.height > 0) W.cardHeightPx.intValue = it.height },
            ) else WheelInfoCard(
                m, shown, books.size, target, accent, resolved = !resolving,
                modifier = Modifier.onSizeChanged { if (it.height > 0) W.cardHeightPx.intValue = it.height },
            )
        }
    }
}

@Composable
private fun WheelInfoCard(
    m: Manga,
    index: Int,
    count: Int,
    t: MugiWheelTarget.Target?,
    accent: Color,
    modifier: Modifier = Modifier,
    resolved: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    val now = System.currentTimeMillis()
    val progress = when {
        t == null -> if (resolved) "No chapters yet" else "Loading…"
        !t.started -> "Not started"
        else -> {
            val position = if (t.novel) "${t.page.coerceIn(0, 100)}% read" else "Page ${t.page + 1}"
            "You're on · ${MugiWheelInfo.chapterNo(t.chapter)} · $position"
        }
    }
    val lastRead = MugiWheelInfo.age(t?.lastReadAt ?: 0L, now)?.let { "Last read · $it" }
    val sourceLine = listOfNotNull(lastRead, t?.sourceName).joinToString(" · ")
    Column(
        modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 12.dp)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF2252527), Color(0xF519191B))))
            .border(
                1.3.dp,
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xCC8E9096), accent.copy(alpha = 0.9f), Color(0xCC8E9096)),
                ),
                shape,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                m.title,
                color = Color(0xFFF5F6F8),
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${index + 1} / $count",
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Text(
            progress, color = accent, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        t?.latest?.let { latest ->
            Text(
                listOfNotNull("Latest update · $latest", MugiWheelInfo.age(t.latestAt, now), t.latestSource).joinToString(" · "),
                color = Color(0xFFE3E7EE), fontSize = 12.sp, lineHeight = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            sourceLine.ifBlank { "Hold to preview" },
            color = Color(0xFFB4B5BA), fontSize = 12.sp, lineHeight = 15.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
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
            .replace("&mdash;", "\u2014").replace("&ndash;", "\u2013").replace("&apos;", "'")
            // any other character written as a number (&#8217; &#x2019;)
            .replace(Regex("&#(x[0-9a-fA-F]{1,6}|[0-9]{1,7});")) { m ->
                val n = m.groupValues[1]
                val code = if (n.startsWith("x")) n.drop(1).toInt(16) else n.toInt()
                if (code in 32..0x10FFFF && code !in 0xD800..0xDFFF) String(Character.toChars(code)) else ""
            }
        return unescaped.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    /** Approximate the reader's saved scroll ratio in the plain-text preview. */
    fun novelExcerpt(raw: String, progress: Int): String {
        val text = plainText(raw)
        if (text.isBlank()) return text
        val offset = (text.length * (progress.coerceIn(0, 100) / 100f)).toInt()
            .coerceAtMost((text.length - 160).coerceAtLeast(0))
        val boundary = text.lastIndexOf('\n', offset)
        val start = if (boundary >= 0 && offset - boundary <= 240) boundary + 1 else {
            val space = text.lastIndexOf(' ', offset)
            if (space >= 0 && offset - space <= 40) space + 1 else offset
        }
        return text.drop(start).take(2400).trim()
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
                            .background(Color(0xFF1F1F21))
                            .then(if (front) Modifier.border(2.dp, accent, RoundedCornerShape(10.dp)) else Modifier),
                    ) {
                        if (m != null) AsyncImage(m.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    }
                }
            }
            Text(
                "${books.getOrNull(shown)?.title.orEmpty()} · ${shown + 1} / ${books.size}",
                color = Color(0xFFF5F6F8), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 280.dp).padding(top = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0xE619191B)).padding(horizontal = 10.dp, vertical = 4.dp),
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
            Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB4B5BA)))
            Text("✦", color = accent, fontSize = 15.sp)
            Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB4B5BA)))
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
        /** The source that supplied the newest chapter (a backup when it was ahead of the main source). */
        val latestSource: String? = null,
        /** When this book was last opened in the reader (history), and the source it reads from. */
        val lastReadAt: Long = 0L,
        val sourceName: String? = null,
        val novel: Boolean = false,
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
        val src = runCatching {
            val manga = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId)
            manga?.let { Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(it.source) }
        }.getOrNull()
        val lastSource = eu.kanade.tachiyomi.data.library.MugiAltSources.servedFrom(mangaId)
        val sourceName = lastSource?.let { Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(it)?.name }
            ?: src?.name
        Target(
            mangaId, c, page, started, label,
            latest = newest?.let { MugiWheelInfo.chapterNo(it) },
            latestAt = newest?.let { if (it.dateUpload > 0) it.dateUpload else it.dateFetch } ?: 0L,
            latestSource = newest?.let { c ->
                eu.kanade.tachiyomi.data.library.MugiAltSources.sourceNameFor(c.url) ?: src?.name
            },
            lastReadAt = lastRead,
            sourceName = sourceName,
            novel = src?.isNovelSource == true,
        )
    }.getOrNull()

    /** Opens the reader on [t] (its saved page for a started chapter, the first page otherwise). */
    fun open(context: android.content.Context, t: Target, page: Page.Readable?) {
        val index = if (t.novel) null else page?.index ?: t.page
        context.startActivity(
            eu.kanade.tachiyomi.ui.reader.ReaderActivity.newIntent(
                context, t.mangaId, t.chapter.id, previewSourceId = page?.sourceId, previewPage = index,
            ),
        )
    }

    sealed interface Page {
        sealed interface Readable : Page {
            val index: Int
            val sourceId: Long?
        }
        data class Image(
            val bitmap: androidx.compose.ui.graphics.ImageBitmap,
            override val index: Int,
            override val sourceId: Long?,
        ) : Readable
        data class Text(val text: String, override val index: Int, override val sourceId: Long?) : Readable
        data object Unavailable : Page
    }

    /**
     * A novel chapter's text, through the reader's own loader (downloads of every kind, imported books, online and the
     * backup source alike), and the source it came from. Null when it can't be had; slow sites get [timeoutMs].
     */
    suspend fun novelText(
        context: android.content.Context,
        manga: tachiyomi.domain.manga.model.Manga,
        source: eu.kanade.tachiyomi.source.Source,
        chapter: tachiyomi.domain.chapter.model.Chapter,
        timeoutMs: Long = 25_000,
    ): Pair<String, Long?>? {
        // on its own: a plugin's page load can't be stopped and may take minutes, and waiting for it to end would keep the
        // preview loading that long (owner, Dec 27: "it just keeps loading")
        val job = background.async { readNovelText(context, manga, source, chapter, timeoutMs) }
        try {
            return kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { job.await() }
        } finally {
            job.cancel()
        }
    }

    private val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    private suspend fun readNovelText(
        context: android.content.Context,
        manga: tachiyomi.domain.manga.model.Manga,
        source: eu.kanade.tachiyomi.source.Source,
        chapter: tachiyomi.domain.chapter.model.Chapter,
        timeoutMs: Long,
    ): Pair<String, Long?>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val rc = eu.kanade.tachiyomi.ui.reader.model.ReaderChapter(chapter)
        rc.ref()
        try {
            kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                val loader = eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader(context, Injekt.get(), Injekt.get(), manga, source, preview = true)
                loader.loadChapter(rc, previewPageIndex = 0)
                val page = rc.pages?.firstOrNull() ?: return@withTimeoutOrNull null
                val pl = rc.pageLoader
                if (page.text.isNullOrBlank() && pl != null) kotlinx.coroutines.coroutineScope {
                    eu.kanade.tachiyomi.ui.reader.viewer.text.shared.NovelPageLoader.awaitPageText("MugiPreview", page, pl, timeoutMs, this)
                }
                page.text?.takeIf { it.isNotBlank() }?.let { it to loader.sourceIdFor(pl) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        } finally {
            rc.unref()
        }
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
        if (source.isNovelSource) {
            val (text, from) = novelText(context, manga, source, t.chapter) ?: return@withContext Page.Unavailable
            return@withContext MugiWheelInfo.novelExcerpt(text, t.page).takeIf { it.isNotBlank() }?.let { Page.Text(it, 0, from) } ?: Page.Unavailable
        }
        val loader = eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader(
            context, Injekt.get(), Injekt.get(), manga, source, preview = true,
        )
        val rc = eu.kanade.tachiyomi.ui.reader.model.ReaderChapter(t.chapter)
        rc.ref()
        try {
            kotlinx.coroutines.withTimeoutOrNull(8_000) { loader.loadChapter(rc, previewPageIndex = if (t.novel) 0 else t.page) } ?: return@withContext Page.Unavailable
            val pages = rc.pages ?: return@withContext Page.Unavailable
            val index = (if (t.novel) 0 else t.page).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            val page = pages.getOrNull(index) ?: return@withContext Page.Unavailable
            val pl = rc.pageLoader
            val resolvedSourceId = loader.sourceIdFor(pl)
            page.text?.takeIf { it.isNotBlank() }?.let {
                return@withContext Page.Text(MugiWheelInfo.novelExcerpt(it, t.page), index, resolvedSourceId)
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
            Page.Image(bmp.asImageBitmap(), index, resolvedSourceId)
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

    private fun decode(bytes: ByteArray, index: Int): Page {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outHeight / sample > 2000 || bounds.outWidth / sample > 2000) sample *= 2
        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return Page.Unavailable
        return Page.Image(bmp.asImageBitmap(), index, null)
    }

    /** A downloaded / local chapter: a folder of images or a CBZ / ZIP, read without the native archive loader. */
    private fun offlinePage(file: com.hippo.unifile.UniFile, page: Int): Page = runCatching {
        if (file.isDirectory) {
            val files = file.listFiles().orEmpty().filter { it.isFile }
            val byName = files.associateBy { it.name.orEmpty() }
            val order = pageOrder(byName.keys.toList())
            val index = page.coerceIn(0, (order.size - 1).coerceAtLeast(0))
            val pick = order.getOrNull(index) ?: return Page.Unavailable
            val bytes = byName[pick]?.openInputStream()?.use { it.readBytes() } ?: return Page.Unavailable
            return decode(bytes, index)
        }
        val names = ArrayList<String>()
        java.util.zip.ZipInputStream(file.openInputStream().buffered()).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory) names += e.name }
        }
        val order = pageOrder(names)
        val index = page.coerceIn(0, (order.size - 1).coerceAtLeast(0))
        val pick = order.getOrNull(index) ?: return Page.Unavailable
        java.util.zip.ZipInputStream(file.openInputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == pick) return decode(z.readBytes(), index)
            }
        }
        Page.Unavailable
    }.getOrElse { Page.Unavailable }
}

/** The novel reader's typography, read once for the preview (same preferences as the reader). */
internal data class MugiNovelLook(
    val size: Float,
    val line: Float,
    val family: androidx.compose.ui.text.font.FontFamily,
    val text: Color,
    val background: Color,
    val marginStart: Int,
    val marginEnd: Int,
) {
    companion object {
        fun current(): MugiNovelLook = runCatching {
            val p = Injekt.get<eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences>()
            val fam = when (p.novelFontFamily.get().lowercase()) {
                "serif" -> androidx.compose.ui.text.font.FontFamily.Serif
                "monospace" -> androidx.compose.ui.text.font.FontFamily.Monospace
                else -> androidx.compose.ui.text.font.FontFamily.SansSerif
            }
            val bg = p.novelBackgroundColor.get().takeIf { it != 0 }?.let { Color(it) } ?: Color(0xFF151517)
            val fg = p.novelFontColor.get().takeIf { it != 0 }?.let { Color(it) } ?: Color(0xFFE6E8EC)
            MugiNovelLook(p.novelFontSize.get().toFloat().coerceIn(10f, 40f), p.novelLineHeight.get().coerceIn(1f, 3f), fam, fg, bg,
                p.novelMarginLeft.get().coerceIn(0, 64), p.novelMarginRight.get().coerceIn(0, 64))
        }.getOrDefault(MugiNovelLook(16f, 1.6f, androidx.compose.ui.text.font.FontFamily.SansSerif, Color(0xFFE6E8EC), Color(0xFF151517), 16, 16))
    }
}

/** The dial's book in the glass look: where you are, what's new, and what you can do with it. */
@Composable
private fun MugiGlassDialCard(m: Manga, index: Int, count: Int, t: MugiWheelTarget.Target?, resolved: Boolean, modifier: Modifier = Modifier) {
    val glass = eu.kanade.presentation.components.MugiGlass
    val W = MugiWheel
    val now = System.currentTimeMillis()
    val you = when {
        t == null -> if (resolved) "No chapters yet" else "Loading…"
        !t.started -> "Not started"
        else -> "You're on ${MugiWheelInfo.chapterNo(t.chapter)}, " + if (t.novel) "${t.page.coerceIn(0, 100)}% read" else "page ${t.page + 1}"
    }
    val latest = t?.latest?.let { l -> "Latest update " + listOfNotNull(l, MugiWheelInfo.age(t.latestAt, now), t.latestSource).joinToString(", ") }
    val last = listOfNotNull(MugiWheelInfo.age(t?.lastReadAt ?: 0L, now)?.let { "Last read $it" }, t?.sourceName).joinToString(", ")
    Column(modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 12.dp).mugiGlassSolid(RoundedCornerShape(26.dp)).padding(horizontal = 15.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.title, color = glass.ink, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${index + 1} / $count", color = glass.progress, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(you, color = glass.progress, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (t != null && t.started) W.unread[m.id]?.let { Text(mugiCatchUp(it, t.novel), color = glass.ink, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp)) }
        }
        // both lines keep their place while the next book loads, so the card doesn't jump
        Text(latest.orEmpty(), color = glass.ink, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(last, color = glass.soft, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 7.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MugiMainKey(if (t != null && !t.started) "Start reading" else "Continue", "Continue reading ${m.title}", Modifier.weight(1f), enabled = t != null) { W.openNow.value = m.id }
            Row(
                Modifier.height(44.dp).mugiGlass(RoundedCornerShape(50)).clickable(role = androidx.compose.ui.semantics.Role.Button) { W.arrowBrowsing.value = false; W.pinned.value = m.id }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Visibility, contentDescription = null, tint = glass.ink, modifier = Modifier.size(20.dp))
                Text("Preview", color = glass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
            }
            Box(
                Modifier.size(44.dp).mugiGlass(androidx.compose.foundation.shape.CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button) { W.toTop() }.semantics { contentDescription = "Back to top" },
                contentAlignment = Alignment.Center,
            ) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.ArrowUpward, contentDescription = null, tint = glass.progress, modifier = Modifier.size(21.dp)) }
        }
    }
}
