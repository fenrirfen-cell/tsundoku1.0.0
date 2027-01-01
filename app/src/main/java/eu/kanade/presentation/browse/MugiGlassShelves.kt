package eu.kanade.presentation.browse

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTaste
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiOwnTags
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiFeed
import eu.kanade.presentation.components.MugiMenuRow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ArrowDownward
import eu.kanade.presentation.browse.components.InLibraryBadge
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiBookGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.rememberMugiBlur
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowStyles
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover

/** The rows of Home, a source's page and AniList's in glass (owner-approved, Dec 30). */

internal val Edge = 16.dp
internal val PanelRound = RoundedCornerShape(26.dp)
internal val CoverRound = RoundedCornerShape(14.dp)

private fun drawn(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString(path).toNodes(), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.White)).build()

private val Sparkle by lazy { drawn("sparkle", "M10.5 4l2.2 6.3L19 12.5l-6.3 2.2L10.5 21l-2.2-6.3L2 12.5l6.3-2.2zM18.5 1.5l1.1 2.9 2.9 1.1-2.9 1.1-1.1 2.9-1.1-2.9-2.9-1.1 2.9-1.1z") }
private val Rising by lazy { drawn("rising", "M14 5h7v7h-2.6V9.5l-5.9 5.9-4-4-4.6 4.6L2 14.1l6.5-6.5 4 4 4-4H14z") }
private val Clock by lazy { drawn("clock", "M12 2.5a9.5 9.5 0 1 0 0 19 9.5 9.5 0 0 0 0-19zM10.8 7h2.4v4.7l3.3 2-1.2 2-4.5-2.7z") }
private val Crown by lazy { drawn("crown", "M2.5 7L7.3 10.8 12 4l4.7 6.8L21.5 7l-2 10h-15zM4.5 18.5h15V21h-15z") }
private val Book by lazy { drawn("book", "M11 6.5C8.5 5 5.5 4.5 2 4.8V18.5c3.5-.3 6.5.2 9 1.7zM13 6.5c2.5-1.5 5.5-2 9-1.7V18.5c-3.5-.3-6.5.2-9 1.7z") }
private val Star by lazy { drawn("star", "M12 2.2l2.9 6.3 6.9.8-5.1 4.7 1.4 6.8-6.1-3.4-6.1 3.4 1.4-6.8-5.1-4.7 6.9-.8z") }
private val Flame by lazy { drawn("flame", "M13 2c.6 4-4.5 6-5.8 10.2C6 16 8.3 21.5 12.3 21.5c4.2 0 6.7-3 6.7-6.7 0-2.8-1.5-4.9-2.6-6.6-.3 1.7-1 2.6-2.1 3.2C15 7.8 14.6 4.2 13 2z") }

internal fun mugiRowIcon(kind: Kind, name: String): ImageVector = iconOf(kind, name)

private fun iconOf(kind: Kind, name: String): ImageVector = when (kind) {
    Kind.FEATURED, Kind.RECOMMENDED, Kind.FORYOU -> Sparkle
    Kind.LATEST -> if (name.contains("hot", true)) Flame else Clock
    Kind.POPULAR -> if (name.contains("rated", true)) Star else if (name.contains("trend", true)) Rising else Crown
    Kind.NEW -> Icons.Filled.NewReleases
    Kind.FINISHED -> Icons.Filled.CheckCircle
    Kind.GENRES -> Icons.Filled.Category
    Kind.AL_TRENDING -> Rising
    Kind.AL_POPULAR -> Crown
    Kind.AL_TOP -> Star
    else -> Book
}

/** The page takes the colors of its own books: the big card in front, or the first book when there is none. */
@Composable
internal fun MugiPageColors(on: Boolean, shelves: List<MugiShelf>?) {
    if (!on) return
    LaunchedEffect(shelves) {
        if (shelves != null && shelves.none { it.look == Look.BIG && !it.books.isNullOrEmpty() }) {
            shelves.firstNotNullOfOrNull { it.books?.firstOrNull() }?.let { MugiBackdrop.page.value = it.manga.asMangaCover() }
        }
    }
    DisposableEffect(Unit) { onDispose { MugiBackdrop.page.value = null } }
}

/** Where a row you made is from: one of [sources], or null for all of them together. */
internal class MugiRowFrom(val now: Long?, val sources: List<tachiyomi.domain.source.model.Source>, val kind: Kind, val genre: String?, val aniList: Boolean, val onPick: (Long?) -> Unit)

/** What holding a row's name can do. A null step means there's nowhere to go. */
internal class MugiRowEdit(val style: MugiStyle, val turn: Int, val ownStyle: Boolean, val onStyle: (MugiStyle?) -> Unit, val look: Look, val onLook: ((Look) -> Unit)?, val up: (() -> Unit)?, val down: (() -> Unit)?, val onRemove: (() -> Unit)? = null, val from: MugiRowFrom? = null, val onHide: () -> Unit)

/** On Home the page keeps the colors of the book you read; elsewhere the big card in front gives them. */
internal val LocalMugiOwnColors = androidx.compose.runtime.staticCompositionLocalOf { true }

@Composable
internal fun MugiGlassShelfRow(
    shelf: MugiShelf, novel: Boolean, actions: MugiShelfActions, from: String? = null, badge: (@Composable () -> Unit)? = null, onHold: (() -> Unit)? = null,
    edit: MugiRowEdit? = null, like: tachiyomi.domain.manga.model.MangaCover? = null, tracker: eu.kanade.tachiyomi.ui.browse.frontpage.MugiTracker? = null, onAll: () -> Unit,
) {
    val all = onAll.takeIf { shelf.more && shelf.books != null }
    val icon = remember(shelf.kind, shelf.name) { iconOf(shelf.kind, shelf.name) }
    val feed = MugiFeed.of(shelf)
    val style = edit?.style ?: MugiRowStyles.pick.value.first
    // big cards are cards already: only the bands go around them
    val shell = if (shelf.look == Look.BIG && style == MugiStyle.BOXES) MugiStyle.OPEN else style
    MugiRowShell(shell) {
        Title(shelf.name, icon, all, if (shell == MugiStyle.BOXES) InPanel else InOpen, from.takeIf { tracker == null }, badge.takeIf { tracker == null }, onHold, edit, like, tracker)
        when (shelf.look) {
            Look.BIG -> MugiStyledBig(style, feed, novel, actions, edit?.turn ?: 0)
            Look.LIST -> Lines(feed, novel, actions, style)
            else -> MugiStyledCovers(style, feed, novel, actions, turn = edit?.turn ?: 0)
        }
    }
}

private val InPanel = Modifier.padding(start = 16.dp, end = 11.dp, top = 4.dp)
private val InOpen = Modifier.padding(start = Edge + 1.dp, end = Edge)

/** What lies around a row: one glass box, a band from edge to edge, or nothing. */
@Composable
internal fun MugiRowShell(style: MugiStyle, content: @Composable ColumnScope.() -> Unit) = when (style) {
    MugiStyle.BOXES -> Panel(content)
    MugiStyle.BANDS -> Column(
        Modifier.fillMaxWidth().padding(bottom = 13.dp).drawBehind {
            val light = MugiGlass.light
            drawRect(Brush.verticalGradient(if (light) listOf(Color(0x94FFFFFF), Color(0x4DFFFFFF)) else listOf(Color(0x2BFFFFFF), Color(0x10FFFFFF))))
            val w = 1.dp.toPx()
            drawRect(if (light) Color.White else Color(0x50FFFFFF), size = Size(size.width, w))
            drawRect(if (light) Color(0xB3FFFFFF) else Color(0x28FFFFFF), topLeft = Offset(0f, size.height - w), size = Size(size.width, w))
        },
        content = content,
    )
    else -> Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), content = content)
}

/** Swiped near the end: the next books, until there are no more. */
@Composable
internal fun MugiMore(feed: MugiFeed, at: Int, of: Int, ahead: Int = 2) {
    val near = at >= of - 1 - ahead
    LaunchedEffect(near, feed.turn, feed.end) { if (near && !feed.end) feed.more() }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(bottom = 16.dp).mugiGlass(PanelRound), content = content)

/** A tracker's own picture. */
@Composable
internal fun MugiTrackerIcon(tracker: eu.kanade.tachiyomi.ui.browse.frontpage.MugiTracker, size: Dp, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(tracker.icon), contentDescription = null, modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.28f)))

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Title(
    name: String, icon: ImageVector, onAll: (() -> Unit)?, modifier: Modifier, from: String? = null, badge: (@Composable () -> Unit)? = null,
    onHold: (() -> Unit)? = null, edit: MugiRowEdit? = null, like: tachiyomi.domain.manga.model.MangaCover? = null, tracker: eu.kanade.tachiyomi.ui.browse.frontpage.MugiTracker? = null,
    tools: (@Composable () -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    val hold = onHold ?: edit?.let { { menu = true } }
    Box {
        Row(
            Modifier.fillMaxWidth()
                .then(
                    if (hold != null) Modifier.combinedClickable(role = Role.Button, onClickLabel = "See all", onLongClickLabel = "Change this row", onLongClick = hold) { onAll?.invoke() }
                    else if (onAll != null) Modifier.clickable(role = Role.Button, onClickLabel = "See all", onClick = onAll) else Modifier,
                )
                .heightIn(min = 50.dp).then(modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (like != null) AsyncImage(like, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.padding(vertical = 5.dp).size(30.dp, 43.dp).clip(RoundedCornerShape(7.dp)))
            else if (tracker != null) MugiTrackerIcon(tracker, 35.dp, Modifier.padding(vertical = 6.dp))
            else Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(start = 9.dp)) {
                if (like != null) MugiQuiet("Because you read") else if (tracker != null) MugiQuiet(tracker.title)
                Text(
                    name, color = MugiGlass.ink, fontSize = if (like != null) 17.sp else 20.sp, lineHeight = if (like != null) 21.sp else 24.sp, fontWeight = FontWeight.Bold,
                    maxLines = if (like != null) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                )
            }
            tools?.invoke()
            if (onAll != null || from != null) {
                Row(Modifier.padding(start = if (tools != null) 0.dp else 10.dp).height(32.dp).mugiGlassKey(CircleShape).padding(start = if (badge != null) 7.dp else 13.dp, end = if (onAll != null) 6.dp else 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (badge != null) Box(Modifier.padding(end = 6.dp).size(18.dp).clip(RoundedCornerShape(5.dp))) { badge() }
                    Text(from ?: "All", color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp))
                    if (onAll != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiGlass.progress, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (edit != null) RowMenu(menu, edit) { menu = false }
    }
}

/** Holding a row's name (owner, Dec 30: change it right there). */
@Composable
private fun RowMenu(open: Boolean, edit: MugiRowEdit, onClose: () -> Unit) {
    var looks by remember(open) { mutableStateOf(false) }
    var styles by remember(open) { mutableStateOf(false) }
    var places by remember(open) { mutableStateOf(false) }
    androidx.compose.material3.DropdownMenu(
        expanded = open, onDismissRequest = onClose, modifier = Modifier.width(214.dp), shape = RoundedCornerShape(20.dp),
        containerColor = eu.kanade.presentation.components.MugiIslandLook.Sheet, border = androidx.compose.foundation.BorderStroke(1.dp, eu.kanade.presentation.components.MugiIslandLook.Rim),
    ) {
        val from = edit.from
        if (places && from != null) {
            // only the ones that have such a list
            val able by androidx.compose.runtime.produceState(emptyList<tachiyomi.domain.source.model.Source>(), from.sources.map { it.id }, from.kind, from.genre) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    from.sources.filter { s ->
                        val src = MugiShelfFill.source(s.id) ?: return@filter false
                        runCatching { from.kind in MugiShelfFill.has(src) && (from.genre == null || MugiShelfFill.genres(src).any { it.equals(from.genre, true) }) }.getOrDefault(false)
                    }
                }
            }
            MugiMenuRow("All my sources", on = from.now == null) { from.onPick(null); onClose() }
            able.forEach { s -> MugiMenuRow(s.name, on = from.now == s.id) { from.onPick(s.id); onClose() } }
            if (from.aniList) MugiMenuRow("AniList", on = from.now == eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList.ID) { from.onPick(eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList.ID); onClose() }
        } else if (styles) {
            MugiMenuRow("Same as the others", on = !edit.ownStyle) { edit.onStyle(null); onClose() }
            MugiStyle.entries.forEach { s -> MugiMenuRow(s.title, on = edit.ownStyle && s == edit.style) { edit.onStyle(s); onClose() } }
        } else if (looks) {
            MugiLooks.forEach { (l, word) -> MugiMenuRow(word, on = l == edit.look) { edit.onLook?.invoke(l); onClose() } }
            eu.kanade.presentation.components.MugiMenuLine()
            MugiMenuRow("Style: ${edit.style.title}", Icons.Outlined.GridView) { styles = true }
        } else {
            MugiMenuRow("How it looks", Icons.Outlined.GridView) { if (edit.onLook != null) looks = true else styles = true }
            if (from != null) MugiMenuRow("Where it is from", Icons.Outlined.Layers) { places = true }
            edit.up?.let { MugiMenuRow("Move up", Icons.Outlined.ArrowUpward) { it(); onClose() } }
            edit.down?.let { MugiMenuRow("Move down", Icons.Outlined.ArrowDownward) { it(); onClose() } }
            MugiMenuRow("Hide this row", Icons.Outlined.VisibilityOff) { edit.onHide(); onClose() }
            // only the ones you made yourself
            edit.onRemove?.let { MugiMenuRow("Remove this row", Icons.Outlined.DeleteOutline) { onClose(); it() } }
        }
    }
}

internal val MugiLooks = listOf(Look.BIG to "Big cards", Look.COVERS to "Covers", Look.LIST to "List")

@Composable
internal fun MugiDots(pager: PagerState, at: Int = pager.currentPage) {
    val count = pager.pageCount
    if (count < 2) {
        Spacer(Modifier.height(12.dp))
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 15.dp).semantics { contentDescription = "Page ${at + 1} of $count" },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        // a long row: seven dots that go along with you
        val first = (at - 3).coerceIn(0, (count - 7).coerceAtLeast(0))
        (first until minOf(count, first + 7)).forEach { i ->
            val on = i == at
            val w by androidx.compose.animation.core.animateDpAsState(if (on) 16.dp else 6.dp, label = "dot")
            Box(Modifier.padding(horizontal = 3.dp).size(w, 6.dp).clip(CircleShape).background(if (on) MugiGlass.progress else MugiGlass.ink.copy(alpha = 0.3f)))
        }
    }
}

@Composable
internal fun mugiRating(score: Int) = buildAnnotatedString {
    pushStyle(SpanStyle(color = if (MugiGlass.light) Color(0xFFA8690A) else Color(0xFFF5C45E)))
    append("★ ")
    pop()
    append("$score%")
}

@Composable
internal fun MugiQuiet(text: String, modifier: Modifier = Modifier, size: Float = 13f) =
    Text(text, color = MugiGlass.soft, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
internal fun MugiWaiting(vararg wide: Float) = Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 8.dp)) {
    wide.forEach { Box(Modifier.fillMaxWidth(it).height(8.dp).clip(CircleShape).background(MugiGlass.line)) }
}

@Composable
internal fun MugiCoverArt(book: Manga, modifier: Modifier, badge: Boolean = true, shape: androidx.compose.ui.graphics.Shape = CoverRound, badgeAt: Alignment = Alignment.BottomStart, look: Alignment = Alignment.Center) {
    Box(modifier.clip(shape).background(MugiGlass.line)) {
        AsyncImage(book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, alignment = look, modifier = Modifier.fillMaxSize())
        if (badge) Box(Modifier.align(badgeAt).padding(5.dp)) { InLibraryBadge(enabled = marked(book), mangaId = book.id, book = book) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.mugiOpens(book: Manga, actions: MugiShelfActions) = combinedClickable(
    role = Role.Button, onLongClickLabel = "Add to library".takeIf { actions.onHold != null }, onLongClick = actions.onHold?.let { hold -> { hold(book) } },
) { actions.onOpen(book) }

// ---- big cards ----

internal val BigTall = 184.dp

@Composable
internal fun BigOnes(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, tall: Dp = BigTall, card: @Composable (MugiShelfBook, Dp) -> Unit = { b, wide -> BigOne(b, novel, wide, actions) }) {
    val shown = feed.books?.toList()
    val own = LocalMugiOwnColors.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = minOf(maxWidth * 0.865f, 380.dp)
        if (shown == null) {
            Box(Modifier.padding(horizontal = Edge).width(wide).height(tall).mugiGlass(PanelRound))
        } else {
            val row = rememberLazyListState()
            val seen by remember { derivedStateOf { row.firstVisibleItemIndex } }
            MugiAsk(shown, seen, 6, novel)
            MugiMore(feed, seen, shown.size, 4)
            val front by remember(shown.size, shown.firstOrNull()?.manga?.id) {
                derivedStateOf {
                    val i = row.layoutInfo
                    // the card at the left edge; at the very end the last one
                    val at = if (!row.canScrollForward && row.canScrollBackward) shown.lastIndex
                    else i.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset) }?.index ?: 0
                    shown.getOrNull(at)
                }
            }
            LaunchedEffect(front?.manga?.id, own) { if (own) front?.let { MugiBackdrop.page.value = it.manga.asMangaCover() } }
            LazyRow(
                state = row, contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(10.dp),
                flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
            ) { items(shown, key = { it.manga.id }) { card(it, wide) } }
        }
    }
}

@Composable
internal fun BigOne(shelved: MugiShelfBook, novel: Boolean, wide: Dp, actions: MugiShelfActions) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    Row(
        Modifier.width(wide).height(BigTall).mugiGlass(PanelRound).mugiOpens(book, actions).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 4.dp, top = 3.dp)) {
            val from = actions.sourceOf?.invoke(book.source)
            if (shelved.why != null) MugiQuiet(shelved.why) else if (from != null) MugiQuiet(from.name) else told.author?.let { MugiQuiet(it) }
            Text(
                actions.titleOf(book), color = MugiGlass.ink, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 5.dp)) {
                when {
                    told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis)
                    told.waiting -> MugiWaiting(0.95f, 0.88f, 0.6f)
                }
            }
            MugiTagMarks(mugiGenresOf(book, told).take(2), Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(top = 5.dp)) {
                told.facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                (told.state ?: shelved.chapter?.let(::brief))?.let { MugiQuiet(it, size = 13.5f) }
                if (shelved.why != null && from != null) MugiQuiet(from.name, size = 13.5f)
            }
        }
        MugiCoverArt(book, Modifier.fillMaxHeight().aspectRatio(2f / 3f))
    }
}

internal fun mugiGenresOf(book: Manga, told: Told) = book.genre.orEmpty().ifEmpty { told.facts?.genres.orEmpty() }.filter { it.isNotBlank() && !MugiTaste.notGenre(it) }.take(3)

/** A book's first genres as small marks. */
@Composable
internal fun MugiTagMarks(tags: List<String>, modifier: Modifier = Modifier) {
    if (tags.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tags.forEach { t ->
            Box(Modifier.weight(1f, fill = false).height(22.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.14f)).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                Text(t, color = MugiGlass.ink, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** AniList is asked about the books in view and the next few, not about a whole list. */
@Composable
internal fun MugiAsk(books: List<MugiShelfBook>, from: Int, many: Int, novel: Boolean) {
    val some = books.drop(from).take(many).map { it.manga.title }
    LaunchedEffect(some, novel) { MugiBookFacts.ask(some, novel) }
}

/** A book's genres in one line; when neither the plugin's list nor AniList has them, its own page is asked. */
@Composable
internal fun mugiTagLine(book: Manga, novel: Boolean): String {
    val tags = mugiTagsOf(book, novel)
    val ask = tags.isEmpty() && (novel || !MugiBookFacts.waiting(book.title, novel))
    LaunchedEffect(book.id, ask) { if (ask) MugiBookFacts.readOwn(book) }
    return tags.take(2).joinToString(" · ")
}

// ---- the list: the newest in its own lit card, three under it ----

private const val AtOnce = 4
private val LeadTall = 172.dp
private val LineTall = 86.dp
private val ListTall = LeadTall + LineTall * (AtOnce - 1) + 4.dp

@Composable
private fun Lines(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, style: MugiStyle = MugiStyle.BOXES) {
    val books = feed.books?.toList()
    if (books == null) {
        Box(Modifier.fillMaxWidth().height(ListTall).padding(horizontal = 16.dp)) { MugiWaiting(0.7f, 0.4f, 0.95f, 0.8f) }
        return
    }
    if (books.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 600.dp) 2 else 1
        val each = AtOnce * columns
        val parts = books.chunked(each)
        val pager = rememberPagerState { parts.size }
        MugiAsk(books, pager.currentPage * each, each * 2, novel)
        MugiMore(feed, pager.currentPage, parts.size)
        Column {
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1, key = { it }) { n ->
                Row(Modifier.fillMaxWidth()) {
                    parts.getOrNull(n).orEmpty().chunked(AtOnce).let { c -> c + List(columns - c.size) { emptyList() } }.forEach { col ->
                        Column(Modifier.weight(1f)) {
                            col.firstOrNull()?.let { Lead(it, novel, actions, style) }
                            col.drop(1).forEachIndexed { i, b -> Line(b, novel, actions, i > 0, style) }
                        }
                    }
                }
            }
            MugiDots(pager)
        }
    }
}

/** Looks where every book has a card of its own: in a list too. */
private val OwnCards = setOf(MugiStyle.CARDS, MugiStyle.POSTERS, MugiStyle.TILES, MugiStyle.DEPTH, MugiStyle.COLLECTOR, MugiStyle.MIXED)

@Composable
private fun Lead(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, style: MugiStyle) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (style == MugiStyle.BOXES) 8.dp else Edge).padding(top = 2.dp, bottom = 4.dp).height(LeadTall - 6.dp)
            .then(if (style == MugiStyle.COLLECTOR) Modifier.mugiCollector(20.dp) else Modifier.mugiGlass(RoundedCornerShape(20.dp), tint = false)).mugiOpens(book, actions).padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MugiStyledArt(style, book, Modifier.width(96.dp).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            told.author?.let { MugiQuiet(it, Modifier.padding(top = 2.dp)) }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 5.dp)) {
                when {
                    told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 17.5.sp, overflow = TextOverflow.Ellipsis)
                    told.waiting -> MugiWaiting(0.95f, 0.7f)
                }
            }
            MugiTagMarks(mugiGenresOf(book, told).take(2), Modifier.padding(top = 5.dp))
            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (shelved.chapter != null) {
                    Box(Modifier.weight(1f, fill = false).height(26.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.18f)).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                        Text(brief(shelved.chapter), color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    shelved.ago?.let { MugiQuiet(it) }
                } else {
                    told.facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    (told.state ?: shelved.ago)?.let { MugiQuiet(it) }
                }
            }
        }
    }
}

@Composable
private fun Line(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, under: Boolean, style: MugiStyle) {
    val book = live(shelved.manga)
    val facts = MugiBookFacts.of(book.title, novel)
    val own = style in OwnCards
    val line = under && !own
    Column(
        if (own) Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 3.dp).mugiGlass(RoundedCornerShape(18.dp)).mugiOpens(book, actions).padding(horizontal = 9.dp)
        else Modifier.fillMaxWidth().mugiOpens(book, actions).padding(horizontal = if (style == MugiStyle.BOXES) 14.dp else Edge),
    ) {
        if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
        Row(Modifier.fillMaxWidth().height(if (line) LineTall - 1.dp else LineTall), verticalAlignment = Alignment.CenterVertically) {
            MugiStyledArt(style, book, Modifier.size(52.dp, 74.dp), badge = false, round = 10.dp)
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 15.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val tags = mugiTagLine(book, novel)
                val under = if (marked(book)) "In Library" + (if (tags.isEmpty()) "" else " · $tags") else tags.ifEmpty { null } ?: book.author?.takeIf { it.isNotBlank() } ?: facts?.author
                under?.let { MugiQuiet(it, Modifier.padding(top = 3.dp)) }
            }
            Column(Modifier.padding(start = 10.dp).widthIn(max = 110.dp), horizontalAlignment = Alignment.End) {
                if (shelved.chapter != null) {
                    Text(brief(shelved.chapter), color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
                (if (shelved.chapter != null) shelved.ago else facts?.status ?: shelved.ago)?.let { MugiQuiet(it, Modifier.padding(top = 3.dp), 12.5f) }
            }
        }
    }
}

// ---- three whole covers at a time ----

/** Pure (tested): how many covers stand side by side. Three on a phone. */
internal fun mugiCoversAcross(wide: Float): Int = (wide / 138f).toInt().coerceIn(3, 8)

@Composable
internal fun CoverPages(
    feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, small: Boolean = false, side: Dp = 14.dp, gap: Dp = 10.dp,
    card: @Composable (MugiShelfBook, Modifier) -> Unit = { b, m -> MugiGlassCover(b, novel, actions, m, small) },
) {
    val books = feed.books?.toList()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = mugiCoversAcross(maxWidth.value)
        if (books == null) {
            Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = 2.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(across) { Box(Modifier.weight(1f).aspectRatio(0.7f).clip(CoverRound).background(MugiGlass.line)) }
            }
            return@BoxWithConstraints
        }
        val parts = books.chunked(across)
        val pager = rememberPagerState { parts.size }
        MugiAsk(books, pager.currentPage * across, across * 3, novel)
        MugiMore(feed, pager.currentPage, parts.size)
        Column {
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1, key = { it }) { n ->
                val part = parts.getOrNull(n).orEmpty()
                Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    part.forEach { card(it, Modifier.weight(1f)) }
                    repeat(across - part.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (small) Spacer(Modifier.height(12.dp)) else MugiDots(pager)
        }
    }
}

/** A cover with what's new (or its rating) and its name under it. */
@Composable
internal fun MugiGlassCover(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, small: Boolean = false) {
    val book = live(shelved.manga)
    if (small) {
        // the genres row: only the cover and one line (owner, Dec 30: too much going on)
        Column(modifier.clip(CoverRound).mugiOpens(book, actions)) {
            MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.7f))
            Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 14.sp, lineHeight = 17.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 1.dp))
        }
        return
    }
    val score = if (shelved.chapter == null) MugiBookFacts.of(book.title, novel)?.score else null
    Column(modifier.clip(CoverRound).mugiOpens(book, actions)) {
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.7f))
        val line = Modifier.padding(top = 8.dp, start = 1.dp)
        val under = shelved.chapter?.let(::brief) ?: shelved.ago
        if (under != null) {
            Text(under, color = MugiGlass.soft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = line)
        } else if (score != null) {
            Text(mugiRating(score), color = MugiGlass.soft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = line)
        }
        Text(
            actions.titleOf(book), color = MugiGlass.ink, fontSize = 14.sp, lineHeight = 17.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (under != null || score != null) 3.dp else 8.dp, start = 1.dp),
        )
        // two when they fit under a cover, never half a word
        Text(mugiTagLine(book, novel).let { if (it.length > 18) it.substringBefore(" · ") else it }, color = MugiGlass.soft, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp, start = 1.dp))
    }
}

// ---- genres ----

/**
 * Genres (owner-approved picture, Dec 30): four at a time and none cut off, the picked ones in front, and a search for the
 * rest right here. [own]: the plugin has no genre list, so its books' own genres are used.
 */
@Composable
internal fun MugiGlassGenreShelf(
    name: String, genres: List<String>, picked: List<String>, idsOf: (List<String>) -> List<Long>, several: Boolean, novel: Boolean, actions: MugiShelfActions,
    onPick: (List<String>) -> Unit, edit: MugiRowEdit? = null, own: MugiOwnTags? = null, onAll: (List<String>) -> Unit,
) {
    val mine = MugiTaste.now.value.tags
    val sorted = remember(genres, mine) { MugiTaste.yoursFirst(genres, mine) { it } }
    // nothing tapped yet: the genre you read most
    val on = picked.filter { it in genres }.ifEmpty { listOfNotNull(sorted.firstOrNull()) }
    val touched = picked.any { it in genres }
    val genre = on.joinToString(MugiShelfFill.AND)
    val ids = idsOf(on)
    val feed = if (own != null) {
        MugiFeed(own.books.filter { b -> MugiBookFacts.tagsOf(b.manga, novel).map { it.lowercase() }.let { has -> on.all { it.lowercase() in has } } }, own.end, own.next) { own.more(novel) }
    } else {
        LaunchedEffect(ids, genre) { MugiShelfFill.genre(ids, genre) }
        MugiFeed.of(MugiShelf(name, Kind.GENRES, Look.COVERS, MugiShelfFill.genreBooks[MugiShelfFill.genreKey(ids, genre)], true, ids, genre))
    }
    var finding by remember { mutableStateOf(false) }
    var words by remember { mutableStateOf("") }
    val line = remember(sorted, on, words) {
        val w = words.trim().lowercase()
        if (w.isEmpty()) on + (sorted - on.toSet()) else sorted.filter { w in it.lowercase() }.sortedBy { if (it.lowercase().startsWith(w)) 0 else 1 }
    }
    val pages = rememberPagerState { (line.size + FOUR - 1) / FOUR }
    val away = !finding && pages.currentPage > 0
    fun done() { finding = false; words = "" }
    LaunchedEffect(on, words) { if (pages.currentPage > 0) pages.scrollToPage(0) }
    val style = edit?.style ?: MugiRowStyles.pick.value.first
    MugiRowShell(style) {
        val pad = if (style == MugiStyle.BOXES) InPanel else InOpen
        if (finding) {
            androidx.activity.compose.BackHandler { done() }
            Find(words, { words = it }, pad, ::done)
        } else {
            Title(if (away) "$name: $genre" else name, iconOf(Kind.GENRES, name), { onAll(on) }, pad, edit = edit, tools = {
                Tool(Icons.Outlined.Search, "Find a genre") { finding = true }
            })
        }
        Fours(line, on.toSet(), pages, if (style == MugiStyle.BOXES) 14.dp else Edge) { g ->
            onPick(
                when {
                    g in on && touched -> on - g
                    // the one it started on wasn't your choice, and a plugin with a dropdown takes only one
                    !touched || !several -> listOf(g)
                    else -> (on + g).takeLast(3)
                },
            )
            if (finding) done()
        }
        Spacer(Modifier.height(8.dp))
        if (feed.books != null && feed.books.isEmpty() && feed.end) {
            MugiQuiet(if (on.size > 1) "No books with all of these." else "Nothing here right now.", Modifier.padding(horizontal = 16.dp, vertical = 20.dp), 14f)
        } else {
            if (feed.books?.isEmpty() == true) MugiMore(feed, 0, 0)
            androidx.compose.runtime.key(genre) { MugiStyledCovers(style, if (feed.books?.isEmpty() == true) MugiFeed(null, true, 0) {} else feed, novel, actions, small = true, turn = edit?.turn ?: 0) }
        }
    }
}

private const val FOUR = eu.kanade.tachiyomi.ui.browse.MugiTabRule.AtOnce

/** Picking one genre: [ask], a search, and four at a time. */
@Composable
internal fun MugiGenrePick(ask: String, genres: List<String>, onPick: (String) -> Unit) {
    var finding by remember { mutableStateOf(false) }
    var words by remember { mutableStateOf("") }
    val line = remember(genres, words) {
        val w = words.trim().lowercase()
        if (w.isEmpty()) MugiTaste.yoursFirst(genres, MugiTaste.now.value.tags) { it } else genres.filter { w in it.lowercase() }.sortedBy { if (it.lowercase().startsWith(w)) 0 else 1 }
    }
    val pages = rememberPagerState { (line.size + FOUR - 1) / FOUR }
    LaunchedEffect(words) { if (pages.currentPage > 0) pages.scrollToPage(0) }
    if (finding) {
        androidx.activity.compose.BackHandler { finding = false; words = "" }
        Find(words, { words = it }, InPanel) { finding = false; words = "" }
    } else {
        Title(ask, iconOf(Kind.GENRES, ask), null, InPanel, tools = { Tool(Icons.Outlined.Search, "Find a genre") { finding = true } })
    }
    Fours(line, emptySet(), pages, 14.dp, onPick)
    MugiDots(pages)
}

/** Pages of four that fill the line, like the plugins on top. */
@Composable
private fun Fours(all: List<String>, on: Set<String>, pages: PagerState, side: Dp, onTap: (String) -> Unit) {
    if (all.isEmpty()) {
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) { MugiQuiet("No genre with that name.", size = 14f) }
        return
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val style = androidx.compose.material3.LocalTextStyle.current.merge(androidx.compose.ui.text.TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = with(density) { (maxWidth - side * 2).roundToPx() }
        val gap = with(density) { 7.dp.roundToPx() }
        val wide = remember(all, room) {
            val more = with(density) { 20.dp.roundToPx() }
            eu.kanade.tachiyomi.ui.browse.MugiTabRule.fit(all.map { measure.measure(it, style, maxLines = 1).size.width + more + 1 }, room, gap)
        }
        HorizontalPager(pages, Modifier.fillMaxWidth(), key = { it }) { n ->
            Row(Modifier.fillMaxWidth().padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                all.drop(n * FOUR).take(FOUR).forEachIndexed { i, g ->
                    val lit = g in on
                    Box(
                        Modifier.width(with(density) { (wide.getOrNull(n * FOUR + i) ?: 0).toDp() }).heightIn(min = 48.dp).semantics { selected = lit }
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onTap(g) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.fillMaxWidth().height(36.dp).mugiGlassKey(CircleShape, lit).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                            Text(g, color = MugiGlass.ink, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** The name of the row is a place to type while you look for one. */
@Composable
private fun Find(words: String, onWords: (String) -> Unit, modifier: Modifier, onClose: () -> Unit) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).then(modifier), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp))
        androidx.compose.foundation.text.BasicTextField(
            words, onWords, singleLine = true, modifier = Modifier.weight(1f).padding(start = 9.dp).focusRequester(focus),
            textStyle = androidx.compose.ui.text.TextStyle(color = MugiGlass.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(MugiGlass.progress),
            decorationBox = { inner -> if (words.isEmpty()) Text("Find a genre", color = MugiGlass.soft, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); inner() },
        )
        Tool(Icons.Outlined.Close, "Stop looking", onClose)
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp))
    }

// ---- a whole list of books: cards and lines (covers are above) ----

internal fun mugiTagsOf(book: Manga, novel: Boolean): List<String> = MugiBookFacts.tagsOf(book, novel)

internal fun mugiAuthorOf(book: Manga, novel: Boolean): String? =
    book.author?.takeIf { it.isNotBlank() } ?: MugiBookFacts.of(book.title, novel)?.author ?: MugiBookFacts.ownOf(book)?.author

/** Who made it; in a list from several sources, where it's from. */
@Composable
private fun Maker(shelved: MugiShelfBook, author: String?, actions: MugiShelfActions, modifier: Modifier = Modifier) {
    val from = actions.sourceOf?.invoke(shelved.manga.source)
    if (from == null) {
        author?.let { MugiQuiet(it, modifier) }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        eu.kanade.presentation.browse.components.SourceIcon(source = from, modifier = Modifier.size(15.dp).clip(RoundedCornerShape(4.dp)))
        MugiQuiet(from.name + if (shelved.from.size > 1) " +${shelved.from.size - 1}" else "", Modifier.padding(start = 6.dp))
    }
}

/** A big card on the book's own colors. */
@Composable
internal fun MugiGlassBookCard(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier = Modifier, buttons: (@Composable (Manga) -> Unit)? = null) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    val blur = rememberMugiBlur(book.asMangaCover())
    Row(
        modifier.height(if (buttons != null) 236.dp else 206.dp).mugiBookGlass(blur, PanelRound).mugiOpens(book, actions).padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 2.dp)) {
            if (shelved.why != null) MugiQuiet(shelved.why) else Maker(shelved, told.author, actions)
            Text(
                actions.titleOf(book), color = MugiGlass.ink, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) {
                when {
                    told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 14.sp, lineHeight = 19.sp, maxLines = if (buttons != null) 2 else 4, overflow = TextOverflow.Ellipsis)
                    told.waiting -> MugiWaiting(0.95f, 0.88f, 0.6f)
                }
            }
            MugiTagMarks(mugiGenresOf(book, told).take(2), Modifier.padding(top = 5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                told.facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                (told.state ?: listOfNotNull(shelved.chapter?.let(::brief), shelved.ago).joinToString(" · ").ifEmpty { null })?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Book, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(15.dp))
                        Text(it, color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
            buttons?.invoke(book)
        }
        MugiCoverArt(book, Modifier.fillMaxHeight().aspectRatio(124f / 178f), shape = RoundedCornerShape(15.dp))
    }
}

/** One line of a list: the cover, who made it, its rating and its first tags. */
@Composable
internal fun MugiGlassBookLine(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, line: Boolean, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) {
    val book = live(shelved.manga)
    val facts = MugiBookFacts.of(book.title, novel)
    Column(modifier.mugiOpens(book, actions).padding(horizontal = 14.dp)) {
        if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
        Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            MugiCoverArt(book, Modifier.size(78.dp, 112.dp), badge = false, shape = RoundedCornerShape(13.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 16.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (shelved.why != null) MugiQuiet(shelved.why, Modifier.padding(top = 3.dp)) else Maker(shelved, mugiAuthorOf(book, novel), actions, Modifier.padding(top = 3.dp))
                Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    (facts?.status ?: shelved.chapter?.let(::brief) ?: shelved.ago)?.let { MugiQuiet(it) }
                    if (marked(book)) MugiQuiet("In Library")
                }
                val tags = mugiTagsOf(book, novel).take(2)
                if (tags.isNotEmpty()) {
                    Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.forEach { t ->
                            Box(Modifier.weight(1f, fill = false).height(24.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.12f)).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                Text(t, color = MugiGlass.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            end?.invoke()
        }
    }
}
