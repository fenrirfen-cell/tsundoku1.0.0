package eu.kanade.presentation.library.components

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiBookGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.rememberMugiBlur
import eu.kanade.tachiyomi.data.library.MugiReadingChoice
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.abs
import kotlin.math.sign

/** How Continue Reading looks (owner-approved Dec 30). The button beside its heading changes it. */
internal enum class MugiReadStyle(val title: String) {
    CARD("Card"), COVERS("3D"), POSTER("Poster"), LIST("List"), SPINES("Spines");

    val pages: Boolean get() = this == CARD || this == POSTER

    companion object {
        private const val KEY = "continue_style"
        private fun prefs() = runCatching { Injekt.get<android.app.Application>().getSharedPreferences("mugi_read_bar", Context.MODE_PRIVATE) }.getOrNull()
        private val state = mutableStateOf(entries.firstOrNull { it.name == prefs()?.getString(KEY, null) } ?: CARD)
        val now: MugiReadStyle get() = state.value
        fun use(s: MugiReadStyle) {
            state.value = s
            prefs()?.edit()?.putString(KEY, s.name)?.apply()
        }
    }
}

/** What a book on Continue Reading can do; the same for every style. */
internal class ContinueActions(
    val chapter: (ContinueEntry) -> String,
    val picked: Map<Long, PickedChapter>,
    val fresh: (ContinueEntry) -> Int,
    val resume: (ContinueEntry) -> Unit,
    val chapters: (ContinueEntry) -> Unit,
    val sources: (ContinueEntry) -> Unit,
    val info: (ContinueEntry) -> Unit,
    val preview: (ContinueEntry) -> (() -> Unit)?,
)

private val Turn = tween<Dp>(420, easing = FastOutSlowInEasing)

/** Pure (tested): the first of the five books on the shelf, so the one in front is among them, in the middle when it can. */
internal fun mugiSpinesFrom(front: Int, count: Int): Int = (front - 2).coerceIn(0, (count - 5).coerceAtLeast(0))

/** Pure (tested): where a cover of the 3D row stands, [d] books away from the middle: sideways (dp), size, turn (degrees). */
internal fun mugiCoverPlace(d: Float): Triple<Float, Float, Float> {
    val a = abs(d).coerceAtMost(3f)
    fun mix(x: Float, y: Float, t: Float) = x + (y - x) * t
    val at = listOf(0f, 116f, 210f, 260f)
    val size = listOf(1f, 0.864f, 0.742f, 0.65f)
    val turn = listOf(0f, 36f, 48f, 50f)
    val i = a.toInt().coerceAtMost(2)
    val t = a - i
    return Triple(mix(at[i], at[i + 1], t) * sign(d), mix(size[i], size[i + 1], t), -mix(turn[i], turn[i + 1], t) * sign(d))
}

@Composable
internal fun MugiContinueStyles(entries: List<ContinueEntry>, pager: PagerState, enabled: Boolean, go: ContinueActions) {
    val style = MugiReadStyle.now
    var front by remember { mutableIntStateOf(pager.currentPage) }
    // List, Spines and 3D have no pages to swipe: they keep their own place, and hand it over when the style changes
    if (style.pages) {
        LaunchedEffect(Unit) { if (front != pager.currentPage && front in entries.indices) pager.scrollToPage(front) }
        LaunchedEffect(pager) { androidx.compose.runtime.snapshotFlow { pager.isScrollInProgress to pager.currentPage }.collect { (_, p) -> front = p } }
    }
    val shown = entries.getOrNull(if (style == MugiReadStyle.LIST) 0 else front.coerceAtMost(entries.lastIndex)) ?: return
    LaunchedEffect(shown.cover) { MugiBackdrop.cover.value = shown.cover }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth
        val page = minOf(maxWidth - 52.dp, if (style == MugiReadStyle.POSTER) 364.dp else 460.dp)
        when (style) {
            MugiReadStyle.CARD -> HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(page), contentPadding = PaddingValues(horizontal = 26.dp), pageSpacing = 8.dp,
                userScrollEnabled = enabled, key = { entries[it].mangaId }, verticalAlignment = Alignment.Top, beyondViewportPageCount = 1,
            ) { i ->
                val e = entries[i]
                MugiGlassContinueCard(e, go.chapter(e), go.picked[e.mangaId], go.fresh(e), { go.resume(e) }, { go.chapters(e) }, { go.sources(e) }, { go.info(e) }, go.preview(e))
            }
            MugiReadStyle.POSTER -> HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(page), contentPadding = PaddingValues(horizontal = maxOf(26.dp, (wide - page) / 2)), pageSpacing = 10.dp,
                userScrollEnabled = enabled, key = { entries[it].mangaId }, verticalAlignment = Alignment.Top, beyondViewportPageCount = 1,
            ) { i -> Poster(entries[i], page, go) }
            MugiReadStyle.COVERS -> Column {
                Covers(entries, front.coerceIn(entries.indices), wide, enabled, go) { front = it }
                Info(shown, front, entries.size, go)
            }
            MugiReadStyle.SPINES -> Column {
                Spines(entries, front.coerceIn(entries.indices), wide, enabled, go) { front = it }
                Info(shown, front, entries.size, go)
            }
            MugiReadStyle.LIST -> Rows(entries.take(3), go)
        }
    }
}

@Composable
private fun Cover(cover: MangaCover, modifier: Modifier = Modifier) =
    AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)

/** Turning covers; the one in front has the edges of its new chapters behind it. */
@Composable
private fun Covers(entries: List<ContinueEntry>, front: Int, wide: Dp, enabled: Boolean, go: ContinueActions, onFront: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val width = 194.dp
    val shape = RoundedCornerShape(22.dp)
    val still = LocalContext.current.let { c -> remember { mugiReduceMotion(c) } }
    // which book is in the middle, with everything between while you slide
    val at = remember { androidx.compose.animation.core.Animatable(front.toFloat()) }
    var sliding by remember { mutableStateOf(false) }
    // where the finger is right now: the drawing follows a moment later, and a quick swipe was over before it did
    val hand = remember { floatArrayOf(0f) }
    val turn by rememberUpdatedState(onFront)
    LaunchedEffect(front, sliding) { if (!sliding && at.value != front.toFloat()) at.animateTo(front.toFloat(), androidx.compose.animation.core.spring(stiffness = 260f)) }
    val step = with(androidx.compose.ui.platform.LocalDensity.current) { 150.dp.toPx() }
    Box(
        Modifier.fillMaxWidth().height(305.dp).draggable(
            state = androidx.compose.foundation.gestures.rememberDraggableState { dx ->
                hand[0] = (hand[0] - dx / step).coerceIn(-0.3f, entries.lastIndex + 0.3f)
                val to = hand[0]
                scope.launch { at.snapTo(to) }
            },
            orientation = androidx.compose.foundation.gestures.Orientation.Horizontal, enabled = enabled,
            onDragStarted = { hand[0] = at.value; sliding = true },
            onDragStopped = { v ->
                turn(mugiCoverStop(hand[0], v / step, entries.size))
                sliding = false
            },
        ),
        contentAlignment = Alignment.TopCenter,
    ) {
        entries.forEachIndexed { i, e -> if (abs(i - front) <= 4) androidx.compose.runtime.key(e.mangaId) {
        val fresh = go.fresh(e)
        Box(
            Modifier.zIndex(-abs(i - front).toFloat()).size(width, 291.dp).graphicsLayer {
                val d = i - at.value
                val (x, size, turn) = mugiCoverPlace(d)
                translationX = x.dp.toPx()
                scaleX = size
                scaleY = size
                rotationY = if (still) 0f else turn
                cameraDistance = 13f * density
                alpha = (3f - abs(d)).coerceIn(0f, 1f)
            },
        ) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    for (n in minOf(fresh, 6) downTo 1) drawRoundRect(
                        if (n % 2 == 0) Color(0xFFF4EFE6) else Color(0xFF8F8F96), topLeft = Offset(n * 3.dp.toPx(), n * 2.dp.toPx()), size = size, cornerRadius = CornerRadius(22.dp.toPx()),
                    )
                }.clip(shape).background(Color(0xFF1A1A1C))
                    .clickable(enabled = enabled, role = Role.Button, onClickLabel = if (i == front) "Book details" else "Bring to the front") {
                        if (i == front) go.info(e) else onFront(i)
                    }.semantics { contentDescription = e.title },
            ) {
                Cover(e.cover, Modifier.matchParentSize())
                Shine(shape)
                if (fresh > 0) MugiNewTag(fresh, big = true, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp))
            }
        }
        } }
    }
}

/** Pure (tested): the book that comes to the front when you let go at [at], moving [speed] books a second. */
internal fun mugiCoverStop(at: Float, speed: Float, count: Int): Int = kotlin.math.round(at - (speed * 0.18f).coerceIn(-1.4f, 1.4f)).toInt().coerceIn(0, (count - 1).coerceAtLeast(0))

/** The light on a cover's glass. */
@Composable
private fun BoxScope.Shine(shape: RoundedCornerShape) = Box(
    Modifier.matchParentSize().background(Brush.linearGradient(0f to Color(0x4DFFFFFF), 0.24f to Color(0x0FFFFFFF), 0.4f to Color.Transparent)).border(1.dp, Color(0x57FFFFFF), shape),
)

/** One big cover, what you need on glass at its bottom. */
@Composable
private fun Poster(e: ContinueEntry, width: Dp, go: ContinueActions) {
    val shape = RoundedCornerShape(28.dp)
    val blur = rememberMugiBlur(e.cover)
    Box(Modifier.width(width).height(width * (520f / 364f)).clip(shape).background(Color(0xFF1A1A1C)).clickable(role = Role.Button, onClickLabel = "Book details") { go.info(e) }.semantics { contentDescription = e.title }) {
        Cover(e.cover, Modifier.matchParentSize())
        Shine(shape)
        Column(Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth().mugiBookGlass(blur, RoundedCornerShape(22.dp), solid = true).padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(e.title, Modifier.weight(1f))
                go.fresh(e).let { if (it > 0) MugiNewTag(it, big = true, modifier = Modifier.padding(start = 10.dp)) }
            }
            Picks(e, go)
            MugiGlassBar(e.progress, Modifier.padding(top = 3.dp).fillMaxWidth())
            Keys(e, go)
        }
    }
}

/** Under the 3D covers and the spines: the book in front. */
@Composable
private fun Info(e: ContinueEntry, at: Int, count: Int, go: ContinueActions) {
    val blur = rememberMugiBlur(e.cover)
    var place by remember(e.mangaId, e.chapterId) { mutableStateOf<String?>(null) }
    LaunchedEffect(e.mangaId, e.chapterId) {
        kotlinx.coroutines.delay(120)
        place = MugiWheelTarget.resolve(e.mangaId)?.takeIf { it.started }?.let { t ->
            "You're on ${MugiWheelInfo.chapterNo(t.chapter)}, " + if (t.novel) "${t.page.coerceIn(0, 100)}% read" else "page ${t.page + 1}"
        }
    }
    Column(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp).widthIn(max = 560.dp).fillMaxWidth().mugiBookGlass(blur, RoundedCornerShape(26.dp)).padding(start = 15.dp, end = 15.dp, top = 11.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title(e.title, Modifier.weight(1f))
            Text("${at + 1} / $count", color = MugiGlass.ink.copy(alpha = 0.8f), fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        Picks(e, go)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(place.orEmpty(), color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(mugiCatchUp((e.total - e.read).toLong(), e.isNovel), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
        }
        MugiGlassBar(e.progress, Modifier.padding(top = 7.dp).fillMaxWidth())
        Keys(e, go)
    }
}

private val ContinueEntry.progress: Float get() = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else 0f

@Composable
private fun Title(text: String, modifier: Modifier) =
    Text(text, color = MugiGlass.ink, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
private fun Picks(e: ContinueEntry, go: ContinueActions) {
    val source = remember(e.sourceId) { runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source") }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(Triple(go.chapter(e), "Choose chapter") { go.chapters(e) }, Triple(source, "Change source") { go.sources(e) }).forEach { (text, action, tap) ->
            Row(
                Modifier.weight(1f, fill = false).heightIn(min = 36.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = action, onClick = tap).semantics { contentDescription = "$text. $action" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.padding(start = 3.dp).size(19.dp))
            }
        }
    }
}

@Composable
private fun Keys(e: ContinueEntry, go: ContinueActions) {
    val picked = go.picked[e.mangaId]
    Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MugiMainKey(if (picked != null) MugiReadingChoice.resumeLabel(picked.number, picked.name) else "Continue", "Continue reading ${e.title}", Modifier.weight(1f)) { go.resume(e) }
        go.preview(e)?.let { show ->
            Row(Modifier.height(44.dp).mugiGlass(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = show).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Visibility, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(19.dp))
                Text("Preview", color = MugiGlass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 7.dp))
            }
        }
    }
}

/** Three books, each with its own play button. */
@Composable
private fun Rows(entries: List<ContinueEntry>, go: ContinueActions) {
    Column(Modifier.padding(horizontal = 12.dp).widthIn(max = 560.dp).fillMaxWidth().mugiGlass(RoundedCornerShape(26.dp)).padding(horizontal = 12.dp)) {
        entries.forEachIndexed { i, e ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
            Row(Modifier.fillMaxWidth().height(96.dp).clickable(role = Role.Button, onClickLabel = "Book details") { go.info(e) }, verticalAlignment = Alignment.CenterVertically) {
                Cover(e.cover, Modifier.size(54.dp, 78.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x33000000)))
                Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.title, color = MugiGlass.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        go.fresh(e).let { if (it > 0) MugiNewTag(it, big = false, modifier = Modifier.padding(start = 8.dp)) }
                    }
                    Text(go.chapter(e), color = MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                    MugiGlassBar(e.progress, Modifier.padding(top = 8.dp).fillMaxWidth())
                }
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(MugiGlass.main).clickable(role = Role.Button, onClickLabel = "Continue reading") { go.resume(e) }.semantics { contentDescription = "Continue ${e.title}" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MugiGlass.onMain, modifier = Modifier.size(27.dp)) }
            }
        }
    }
}

/** Books side-on on a glass shelf; tap one and it turns its cover to you. */
@Composable
private fun Spines(entries: List<ContinueEntry>, front: Int, wide: Dp, enabled: Boolean, go: ContinueActions, onFront: (Int) -> Unit) {
    val from = mugiSpinesFrom(front, entries.size)
    val books = entries.subList(from, minOf(from + 5, entries.size))
    // all five fit on any phone
    val s = ((wide - 28.dp) / 386.dp).coerceAtMost(1f)
    val now by rememberUpdatedState(front)
    val turn by rememberUpdatedState(onFront)
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp).pointerInput(entries.size, enabled) {
            if (!enabled) return@pointerInput
            var moved = 0f
            detectHorizontalDragGestures(onDragStart = { moved = 0f }, onDragEnd = { if (abs(moved) > 36.dp.toPx()) turn((now + if (moved < 0) 1 else -1).coerceIn(entries.indices)) }) { c, dx -> c.consume(); moved += dx }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.height(236.dp * s), horizontalArrangement = Arrangement.spacedBy(6.dp * s), verticalAlignment = Alignment.Bottom) {
            books.forEachIndexed { k, e ->
                androidx.compose.runtime.key(e.mangaId) { Spine(e, k + from == front, listOf(214, 204, 220, 210, 206)[(k + from) % 5].dp, s, enabled, go) { if (k + from == front) go.info(e) else onFront(k + from) } }
            }
        }
        Box(
            Modifier.width((386.dp * s + 12.dp).coerceAtMost(wide)).height(14.dp).clip(RoundedCornerShape(5.dp)).background(Color(0x59141218))
                .background(Brush.verticalGradient(0f to Color(0x8CFFFFFF), 0.25f to Color(0x29FFFFFF), 1f to Color(0x0FFFFFFF))).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(5.dp)),
        )
    }
}

@Composable
private fun Spine(e: ContinueEntry, out: Boolean, tall: Dp, s: Float, enabled: Boolean, go: ContinueActions, onTap: () -> Unit) {
    val width by animateDpAsState((if (out) 154.dp else 52.dp) * s, Turn, label = "spineWidth")
    val height by animateDpAsState((if (out) 231.dp else tall) * s, Turn, label = "spineHeight")
    val shape = if (out) RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 14.dp, bottomEnd = 14.dp) else RoundedCornerShape(8.dp)
    val blur = rememberMugiBlur(e.cover)
    Box(
        Modifier.size(width, height).clip(shape).background(Color(0xFF26262A))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = if (out) "Book details" else "Turn it to you", onClick = onTap).semantics { contentDescription = e.title; selected = out },
    ) {
        if (out) {
            Cover(e.cover, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0x59000000), 0.04f to Color(0x38FFFFFF), 0.08f to Color(0x29000000), 0.12f to Color.Transparent)).border(1.dp, Color(0x4DFFFFFF), shape))
            go.fresh(e).let { if (it > 0) MugiNewTag(it, big = true, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)) }
        } else {
            if (blur != null) Image(blur, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(
                Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0x66000000), 0.28f to Color(0x4DFFFFFF), 0.55f to Color(0x1FFFFFFF), 1f to Color(0x59000000))).border(1.dp, Color(0x40FFFFFF), shape)
                    .drawBehind {
                        val line = 3.dp.toPx()
                        listOf(12.dp.toPx(), size.height - 15.dp.toPx()).forEach { y -> drawRect(Color(0x80FFFFFF), topLeft = Offset(0f, y), size = Size(size.width, line)) }
                    },
            )
            Text(
                e.title, color = Color.White, fontSize = (15 * s).sp, lineHeight = (17.5f * s).sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start,
                style = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 6f)),
                modifier = Modifier.align(Alignment.Center).requiredWidth(tall * s - 46.dp).rotate(90f),
            )
        }
    }
}

/** The small button beside the heading: a card half behind another. */
@Composable
internal fun MugiStyleButton(onClick: () -> Unit) {
    Box(
        Modifier.size(width = 46.dp, height = 42.dp).mugiGlass(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = "Change how Continue Reading looks", onClick = onClick)
            .semantics { contentDescription = "Continue Reading style" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(21.dp).drawBehind {
                val u = size.width / 24f
                val line = Stroke(2.2f * u)
                drawRoundRect(MugiGlass.ink, Offset(3.5f * u, 6 * u), Size(4 * u, 12 * u), CornerRadius(1.5f * u), line)
                drawRoundRect(MugiGlass.ink, Offset(10 * u, 3.5f * u), Size(10.5f * u, 17 * u), CornerRadius(2.5f * u), line)
            },
        )
    }
}

/** Five small pictures; the page behind changes while you tap. */
@Composable
internal fun MugiStyleSheet(covers: List<MangaCover>, onDismiss: () -> Unit) {
    MugiGlassSheet(onDismiss, scrim = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            MugiSheetTitle("Continue Reading style", Modifier.weight(1f))
            Box(Modifier.height(40.dp).mugiGlassKey(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onDismiss).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text("Done", color = MugiGlass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        MugiStylePictures(covers)
    }
}

/** The five styles, each with a small picture of itself; tapping one changes Continue Reading at once. */
@Composable
internal fun MugiStylePictures(covers: List<MangaCover>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MugiReadStyle.entries.forEach { s ->
            val on = s == MugiReadStyle.now
            // the picture and its name are one button
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(17.dp)).clickable(role = Role.Button, onClickLabel = s.title) { MugiReadStyle.use(s) }.semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(88.dp).mugiGlassKey(RoundedCornerShape(17.dp), on),
                    contentAlignment = Alignment.Center,
                ) { Small(s, covers) }
                Text(s.title, color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 7.dp, bottom = 4.dp))
            }
        }
    }
}

@Composable
private fun Small(style: MugiReadStyle, covers: List<MangaCover>) {
    val first = covers.getOrNull(0)
    @Composable
    fun Mini(c: MangaCover?, w: Int, h: Int, r: Int = 4, modifier: Modifier = Modifier) =
        Box(modifier.size(w.dp, h.dp).clip(RoundedCornerShape(r.dp)).background(Color(0xFF6A6A74))) { if (c != null) Cover(c, Modifier.matchParentSize()) }
    @Composable
    fun Line(w: Int, h: Int = 4) = Box(Modifier.size(w.dp, h.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.75f)))
    when (style) {
        MugiReadStyle.CARD -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Mini(first, 22, 34)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Line(22); Line(15); Line(22, 8) }
        }
        MugiReadStyle.COVERS -> Box(contentAlignment = Alignment.Center) {
            Mini(covers.getOrNull(1), 20, 34, modifier = Modifier.offset(x = (-15).dp))
            Mini(covers.getOrNull(2), 20, 34, modifier = Modifier.offset(x = 15.dp))
            Mini(first, 30, 46, 5)
        }
        MugiReadStyle.POSTER -> Box(contentAlignment = Alignment.BottomCenter) {
            Mini(first, 44, 62, 7)
            Box(Modifier.padding(bottom = 4.dp).size(36.dp, 15.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xCC17151A)), contentAlignment = Alignment.Center) { Box(Modifier.size(26.dp, 4.dp).clip(CircleShape).background(Color.White)) }
        }
        MugiReadStyle.LIST -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { i ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Mini(covers.getOrNull(i) ?: first, 13, 18, 3); Line(18); Line(8, 8) }
            }
        }
        MugiReadStyle.SPINES -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Mini(covers.getOrNull(1), 7, 38, 2); Mini(covers.getOrNull(2), 7, 34, 2); Mini(first, 27, 42, 3); Mini(covers.getOrNull(3), 7, 36, 2)
            }
            Box(Modifier.size(58.dp, 4.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.5f)))
        }
    }
}
