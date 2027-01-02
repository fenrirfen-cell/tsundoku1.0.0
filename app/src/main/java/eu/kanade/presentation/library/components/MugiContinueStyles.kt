package eu.kanade.presentation.library.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.abs

/** How Continue Reading looks (owner-approved Dec 30). The button beside its heading changes it. */
internal enum class MugiReadStyle(val title: String) {
    CARD("Card"), COVERS("Book Row"), TABLE("Turntable"), MIRROR("Mirror"), LINE("Line"), POSTER("Poster"), LIST("List"), SPINES("Spines");

    val pages: Boolean get() = this == CARD
    internal val scene: MugiScene? get() = when (this) { COVERS -> MugiScene.ROW; TABLE -> MugiScene.TABLE; MIRROR -> MugiScene.MIRROR; LINE -> MugiScene.LINE; else -> null }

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

/**
 * How high the books may be, so they and the buttons under them end above the island, also on a short screen (owner, Jan 2).
 * Pure (tested): everything in dp.
 */
internal fun mugiBooksTall(screen: Float, status: Float, nav: Float): Float = (screen - status - 166f - nav - 76f - 134f).coerceIn(172f, 250f)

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
        val page = minOf(maxWidth - 52.dp, 460.dp)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val window = androidx.compose.ui.platform.LocalView.current.rootView.height
        val tall = with(density) { mugiBooksTall(window.toDp().value, WindowInsets.statusBars.getTop(density).toDp().value, WindowInsets.navigationBars.getBottom(density).toDp().value) }.dp
        val at = front.coerceIn(entries.indices)
        when (style) {
            MugiReadStyle.CARD -> HorizontalPager(
                state = pager, pageSize = PageSize.Fixed(page), contentPadding = PaddingValues(horizontal = 26.dp), pageSpacing = 8.dp,
                userScrollEnabled = enabled, key = { entries[it].mangaId }, verticalAlignment = Alignment.Top, beyondViewportPageCount = 1,
            ) { i ->
                val e = entries[i]
                MugiGlassContinueCard(e, go.chapter(e), go.picked[e.mangaId], go.fresh(e), { go.resume(e) }, { go.chapters(e) }, { go.sources(e) }, { go.info(e) }, go.preview(e))
            }
            MugiReadStyle.POSTER -> Posters(entries, at, tall + 118.dp, enabled, go) { front = it }
            MugiReadStyle.SPINES -> Column {
                MugiSpineShelf(entries, at, tall, enabled, go) { front = it }
                Info(shown, at, entries.size, go)
            }
            MugiReadStyle.LIST -> Rows(entries.take(3), go)
            else -> style.scene?.let { scene ->
                Column {
                    androidx.compose.runtime.key(scene) { MugiBookStage(scene, entries, at, tall, enabled, go) { front = it } }
                    Info(shown, at, entries.size, go)
                }
            }
        }
    }
}

@Composable
private fun Cover(cover: MangaCover, modifier: Modifier = Modifier) =
    AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)

/** Like a film poster: the whole cover, the words in the dark at its end, the next ones tilted behind it. */
@Composable
private fun Posters(entries: List<ContinueEntry>, front: Int, tall: Dp, enabled: Boolean, go: ContinueActions, onFront: (Int) -> Unit) {
    val wide = tall * 0.7f
    val (slide, swipe) = rememberMugiSlide(front, entries.size, false, wide * 0.72f, enabled, onFront)
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().height(tall + 16.dp).then(swipe), contentAlignment = Alignment.Center) {
        entries.forEachIndexed { i, e ->
            if (abs(i - front) <= 3) androidx.compose.runtime.key(e.mangaId) {
                Box(
                    Modifier.zIndex(-abs(i - front).toFloat()).size(wide, tall).graphicsLayer {
                        val d = i - slide.at.value
                        val a = abs(d).coerceAtMost(1f)
                        translationX = (d.coerceIn(-1f, 1f) * 0.53f + (d - d.coerceIn(-1f, 1f)) * 0.25f) * size.width
                        val k = 1f - 0.24f * a
                        scaleX = k
                        scaleY = k
                        rotationZ = 3f * d.coerceIn(-1f, 1f)
                        alpha = (2f - abs(d)).coerceIn(0f, 1f)
                        shadowElevation = 10.dp.toPx()
                        this.shape = shape
                        clip = true
                    }.background(Color(0xFF1A1A1C)).clickable(enabled = enabled, role = Role.Button, onClickLabel = if (i == front) "Book details" else "Bring to the front") {
                        if (i == front) go.info(e) else { slide.goal = i.toFloat(); onFront(i) }
                    }.semantics { contentDescription = e.title },
                ) {
                    Cover(e.cover, Modifier.matchParentSize())
                    Box(Modifier.matchParentSize().border(1.dp, Color(0x59FFFFFF), shape))
                    Box(
                        Modifier.matchParentSize().graphicsLayer { alpha = (1f - abs(i - slide.at.value)).coerceIn(0f, 1f) }
                            .background(Brush.verticalGradient(0.42f to Color.Transparent, 0.62f to Color(0x990C0806), 0.82f to Color(0xEE0C0806), 1f to Color(0xFF0C0806))),
                    ) {
                        go.fresh(e).let { if (it > 0) MugiNewTag(it, big = true, modifier = Modifier.align(Alignment.TopEnd).padding(11.dp)) }
                        if (i == front) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 15.dp, end = 15.dp, bottom = 14.dp)) {
                            Text(e.title, color = Color.White, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(
                                Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Choose chapter") { go.chapters(e) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(go.chapter(e), color = Color(0xD9FFFFFF), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color(0xD9FFFFFF), modifier = Modifier.size(18.dp))
                            }
                            Box(Modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape).background(Color(0x3DFFFFFF))) { Box(Modifier.fillMaxWidth(e.progress).height(3.5.dp).background(Color(0xFFFF6A5C))) }
                            Row(Modifier.padding(top = 11.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val picked = go.picked[e.mangaId]
                                Box(
                                    Modifier.weight(1f).height(42.dp).clip(CircleShape).background(Color.White).clickable(role = Role.Button, onClickLabel = "Continue reading ${e.title}") { go.resume(e) },
                                    contentAlignment = Alignment.Center,
                                ) { Text(if (picked != null) MugiReadingChoice.resumeLabel(picked.number, picked.name) else "Continue", color = Color(0xFF1A120C), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp)) }
                                go.preview(e)?.let { show ->
                                    Box(
                                        Modifier.size(42.dp).clip(CircleShape).background(Color(0x33FFFFFF)).border(1.dp, Color(0x55FFFFFF), CircleShape).clickable(role = Role.Button, onClick = show).semantics { contentDescription = "Preview" },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Under the 3D covers and the spines: the book in front. */
@Composable
private fun Info(e: ContinueEntry, at: Int, count: Int, go: ContinueActions) {
    val blur = rememberMugiBlur(e.cover)
    Column(
        Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp).widthIn(max = 560.dp).fillMaxWidth().mugiBookGlass(blur, RoundedCornerShape(24.dp)).padding(start = 15.dp, end = 15.dp, top = 9.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Title(e.title, Modifier.weight(1f))
            Text("${at + 1} / $count", color = MugiGlass.ink.copy(alpha = 0.72f), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Picks(e, go) }
            Text(mugiCatchUp((e.total - e.read).toLong(), e.isNovel), color = MugiGlass.ink.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
        }
        MugiGlassBar(e.progress, Modifier.padding(top = 2.dp).fillMaxWidth())
        Keys(e, go, 9.dp)
    }
}

private val ContinueEntry.progress: Float get() = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else 0f

@Composable
private fun Title(text: String, modifier: Modifier) =
    Text(text, color = MugiGlass.ink, fontSize = 18.5.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
private fun Picks(e: ContinueEntry, go: ContinueActions) {
    val source = remember(e.sourceId) { runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source") }
    Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        listOf(Triple(go.chapter(e), "Choose chapter") { go.chapters(e) }, Triple(source, "Change source") { go.sources(e) }).forEach { (text, action, tap) ->
            Row(
                Modifier.weight(1f, fill = false).heightIn(min = 32.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = action, onClick = tap).semantics { contentDescription = "$text. $action" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.padding(start = 3.dp).size(19.dp))
            }
        }
    }
}

@Composable
private fun Keys(e: ContinueEntry, go: ContinueActions, above: Dp = 12.dp) {
    val picked = go.picked[e.mangaId]
    Row(Modifier.padding(top = above).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** A small picture of each style; the page behind changes while you tap. */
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

/** The styles, each with a small picture of itself; tapping one changes Continue Reading at once. */
@Composable
internal fun MugiStylePictures(covers: List<MangaCover>) {
    val list = androidx.compose.foundation.lazy.rememberLazyListState((MugiReadStyle.now.ordinal - 2).coerceAtLeast(0))
    androidx.compose.foundation.lazy.LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(MugiReadStyle.entries.size) { n ->
            val s = MugiReadStyle.entries[n]
            val on = s == MugiReadStyle.now
            // the picture and its name are one button
            Column(
                Modifier.width(78.dp).clip(RoundedCornerShape(17.dp)).clickable(role = Role.Button, onClickLabel = s.title) { MugiReadStyle.use(s) }.semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(88.dp).mugiGlassKey(RoundedCornerShape(17.dp), on),
                    contentAlignment = Alignment.Center,
                ) {
                    Small(s, covers)
                    if (on) Box(Modifier.align(Alignment.BottomEnd).padding(5.dp).size(18.dp).clip(CircleShape).background(MugiGlass.main), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MugiGlass.onMain, modifier = Modifier.size(13.dp))
                    }
                }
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
        MugiReadStyle.TABLE -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) { Mini(covers.getOrNull(1), 13, 28, 2); Mini(first, 25, 40, 3); Mini(covers.getOrNull(2), 13, 28, 2) }
            Box(Modifier.padding(top = 1.dp).size(62.dp, 9.dp).clip(RoundedCornerShape(50)).background(Color(0xFFFFE2A8)).border(1.5.dp, Color(0xFFFFFAEE), RoundedCornerShape(50)))
        }
        MugiReadStyle.MIRROR -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Mini(covers.getOrNull(1), 11, 44, 3); Mini(first, 29, 46, 4); Mini(covers.getOrNull(2), 11, 44, 3)
        }
        MugiReadStyle.LINE -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            Mini(first, 29, 48, 4); Mini(covers.getOrNull(1), 11, 43, 2); Mini(covers.getOrNull(2), 9, 38, 2); Mini(covers.getOrNull(3), 7, 33, 2)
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
