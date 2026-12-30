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
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover

/** The rows of a source's page and AniList's in glass (owner-approved, Dec 30). Home itself keeps its own look. */

private val Edge = 16.dp
private val PanelRound = RoundedCornerShape(26.dp)
private val CoverRound = RoundedCornerShape(14.dp)

private fun drawn(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString(path).toNodes(), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.White)).build()

private val Sparkle by lazy { drawn("sparkle", "M10.5 4l2.2 6.3L19 12.5l-6.3 2.2L10.5 21l-2.2-6.3L2 12.5l6.3-2.2zM18.5 1.5l1.1 2.9 2.9 1.1-2.9 1.1-1.1 2.9-1.1-2.9-2.9-1.1 2.9-1.1z") }
private val Rising by lazy { drawn("rising", "M14 5h7v7h-2.6V9.5l-5.9 5.9-4-4-4.6 4.6L2 14.1l6.5-6.5 4 4 4-4H14z") }
private val Clock by lazy { drawn("clock", "M12 2.5a9.5 9.5 0 1 0 0 19 9.5 9.5 0 0 0 0-19zM10.8 7h2.4v4.7l3.3 2-1.2 2-4.5-2.7z") }
private val Crown by lazy { drawn("crown", "M2.5 7L7.3 10.8 12 4l4.7 6.8L21.5 7l-2 10h-15zM4.5 18.5h15V21h-15z") }
private val Book by lazy { drawn("book", "M11 6.5C8.5 5 5.5 4.5 2 4.8V18.5c3.5-.3 6.5.2 9 1.7zM13 6.5c2.5-1.5 5.5-2 9-1.7V18.5c-3.5-.3-6.5.2-9 1.7z") }
private val Star by lazy { drawn("star", "M12 2.2l2.9 6.3 6.9.8-5.1 4.7 1.4 6.8-6.1-3.4-6.1 3.4 1.4-6.8-5.1-4.7 6.9-.8z") }
private val Flame by lazy { drawn("flame", "M13 2c.6 4-4.5 6-5.8 10.2C6 16 8.3 21.5 12.3 21.5c4.2 0 6.7-3 6.7-6.7 0-2.8-1.5-4.9-2.6-6.6-.3 1.7-1 2.6-2.1 3.2C15 7.8 14.6 4.2 13 2z") }

private fun iconOf(kind: Kind, name: String): ImageVector = when (kind) {
    Kind.FEATURED, Kind.RECOMMENDED -> Sparkle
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

@Composable
internal fun MugiGlassShelfRow(shelf: MugiShelf, novel: Boolean, actions: MugiShelfActions, onAll: () -> Unit) {
    val all = onAll.takeIf { shelf.more && shelf.books != null }
    val icon = remember(shelf.kind, shelf.name) { iconOf(shelf.kind, shelf.name) }
    if (shelf.look == Look.BIG) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Title(shelf.name, icon, all, Modifier.padding(start = Edge + 1.dp, end = Edge))
            BigOnes(shelf.books, novel, actions)
        }
        return
    }
    Panel {
        Title(shelf.name, icon, all, Modifier.padding(start = 16.dp, end = 11.dp, top = 4.dp))
        if (shelf.look == Look.LIST) Lines(shelf.books, novel, actions, onAll.takeIf { shelf.more }) else CoverPages(shelf.books, novel, actions)
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(bottom = 16.dp).mugiGlass(PanelRound), content = content)

@Composable
private fun Title(name: String, icon: ImageVector, onAll: (() -> Unit)?, modifier: Modifier) {
    Row(
        Modifier.fillMaxWidth().then(if (onAll != null) Modifier.clickable(role = Role.Button, onClickLabel = "See all", onClick = onAll) else Modifier)
            .heightIn(min = 50.dp).then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(22.dp))
        Text(
            name, color = MugiGlass.ink, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 9.dp).semantics { heading() },
        )
        if (onAll != null) {
            Row(Modifier.padding(start = 10.dp).height(32.dp).mugiGlassKey(CircleShape).padding(start = 13.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("All", color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiGlass.progress, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun Dots(pager: PagerState) {
    val count = pager.pageCount
    if (count < 2) {
        Spacer(Modifier.height(12.dp))
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 15.dp).semantics { contentDescription = "Page ${pager.currentPage + 1} of $count" },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val on = i == pager.currentPage
            val w by androidx.compose.animation.core.animateDpAsState(if (on) 16.dp else 6.dp, label = "dot")
            Box(Modifier.padding(horizontal = 3.dp).size(w, 6.dp).clip(CircleShape).background(if (on) MugiGlass.progress else MugiGlass.ink.copy(alpha = 0.3f)))
        }
    }
}

@Composable
private fun rating(score: Int) = buildAnnotatedString {
    pushStyle(SpanStyle(color = if (MugiGlass.light) Color(0xFFA8690A) else Color(0xFFF5C45E)))
    append("★ ")
    pop()
    append("$score%")
}

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier, size: Float = 13f) =
    Text(text, color = MugiGlass.soft, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
private fun Waiting(vararg wide: Float) = Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 8.dp)) {
    wide.forEach { Box(Modifier.fillMaxWidth(it).height(8.dp).clip(CircleShape).background(MugiGlass.line)) }
}

@Composable
private fun Cover(book: Manga, modifier: Modifier, badge: Boolean = true, shape: RoundedCornerShape = CoverRound) {
    Box(modifier.clip(shape).background(MugiGlass.line)) {
        AsyncImage(book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (badge) Box(Modifier.align(Alignment.BottomStart).padding(5.dp)) { InLibraryBadge(enabled = marked(book), mangaId = book.id, book = book) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.opens(book: Manga, actions: MugiShelfActions) = combinedClickable(
    role = Role.Button, onLongClickLabel = "Add to library".takeIf { actions.onHold != null }, onLongClick = actions.onHold?.let { hold -> { hold(book) } },
) { actions.onOpen(book) }

// ---- big cards ----

private val BigTall = 168.dp

@Composable
private fun BigOnes(books: List<MugiShelfBook>?, novel: Boolean, actions: MugiShelfActions) {
    val shown = remember(books) { books?.take(10) }
    LaunchedEffect(shown, novel) { if (shown != null) MugiBookFacts.ask(shown.map { it.manga.title }, novel) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = minOf(maxWidth * 0.865f, 380.dp)
        if (shown == null) {
            Box(Modifier.padding(horizontal = Edge).width(wide).height(BigTall).mugiGlass(PanelRound))
        } else {
            val row = rememberLazyListState()
            val front by remember(shown) {
                derivedStateOf {
                    val i = row.layoutInfo
                    // the card at the left edge; at the very end the last one
                    val at = if (!row.canScrollForward && row.canScrollBackward) shown.lastIndex
                    else i.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset) }?.index ?: 0
                    shown.getOrNull(at)
                }
            }
            LaunchedEffect(front?.manga?.id) { front?.let { MugiBackdrop.page.value = it.manga.asMangaCover() } }
            LazyRow(
                state = row, contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(10.dp),
                flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
            ) { items(shown, key = { it.manga.id }) { BigOne(it, novel, wide, actions) } }
        }
    }
}

@Composable
private fun BigOne(shelved: MugiShelfBook, novel: Boolean, wide: Dp, actions: MugiShelfActions) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    Row(
        Modifier.width(wide).height(BigTall).mugiGlass(PanelRound).opens(book, actions).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 4.dp, top = 3.dp)) {
            told.author?.let { Quiet(it) }
            Text(
                actions.titleOf(book), color = MugiGlass.ink, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 5.dp)) {
                val genres = genresOf(book, told)
                when {
                    told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis)
                    told.waiting -> Waiting(0.95f, 0.88f, 0.6f)
                    genres.isNotEmpty() -> Quiet(genres.joinToString(" · "))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(top = 5.dp)) {
                told.facts?.score?.let { Text(rating(it), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                (told.state ?: shelved.chapter?.let(::brief))?.let { Quiet(it, size = 13.5f) }
            }
        }
        Cover(book, Modifier.fillMaxHeight().aspectRatio(2f / 3f))
    }
}

private fun genresOf(book: Manga, told: Told) = book.genre.orEmpty().ifEmpty { told.facts?.genres.orEmpty() }.filter { it.isNotBlank() }.take(3)

// ---- the list: the newest in its own lit card, three under it ----

private const val AtOnce = 4
private const val MostPages = 4
private val LeadTall = 158.dp
private val LineTall = 86.dp
private val ListTall = LeadTall + LineTall * (AtOnce - 1) + 4.dp

@Composable
private fun Lines(books: List<MugiShelfBook>?, novel: Boolean, actions: MugiShelfActions, onAll: (() -> Unit)?) {
    if (books == null) {
        Box(Modifier.fillMaxWidth().height(ListTall).padding(horizontal = 16.dp)) { Waiting(0.7f, 0.4f, 0.95f, 0.8f) }
        return
    }
    if (books.isEmpty()) return
    LaunchedEffect(books, novel) { MugiBookFacts.ask(books.take(AtOnce * MostPages).map { it.manga.title }, novel) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 600.dp) 2 else 1
        val parts = remember(books, columns) { books.take(AtOnce * MostPages).chunked(AtOnce * columns) }
        val end = onAll != null && books.size > AtOnce * columns
        val pager = rememberPagerState { parts.size + if (end) 1 else 0 }
        Column {
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1, key = { it }) { n ->
                val part = parts.getOrNull(n)
                if (part == null) {
                    Everything(books, onAll ?: {})
                } else {
                    Row(Modifier.fillMaxWidth()) {
                        part.chunked(AtOnce).let { c -> c + List(columns - c.size) { emptyList() } }.forEach { col ->
                            Column(Modifier.weight(1f)) {
                                col.firstOrNull()?.let { Lead(it, novel, actions) }
                                col.drop(1).forEachIndexed { i, b -> Line(b, novel, actions, i > 0) }
                            }
                        }
                    }
                }
            }
            Dots(pager)
        }
    }
}

@Composable
private fun Lead(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 4.dp).height(LeadTall - 6.dp)
            .mugiGlass(RoundedCornerShape(20.dp), tint = false).opens(book, actions).padding(7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Cover(book, Modifier.width(96.dp).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            told.author?.let { Quiet(it, Modifier.padding(top = 2.dp)) }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 5.dp)) {
                val genres = genresOf(book, told)
                when {
                    told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 17.5.sp, overflow = TextOverflow.Ellipsis)
                    told.waiting -> Waiting(0.95f, 0.7f)
                    genres.isNotEmpty() -> Quiet(genres.joinToString(" · "))
                }
            }
            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (shelved.chapter != null) {
                    Box(Modifier.weight(1f, fill = false).height(26.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.18f)).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                        Text(brief(shelved.chapter), color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    shelved.ago?.let { Quiet(it) }
                } else {
                    told.facts?.score?.let { Text(rating(it), color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    (told.state ?: shelved.ago)?.let { Quiet(it) }
                }
            }
        }
    }
}

@Composable
private fun Line(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, line: Boolean) {
    val book = live(shelved.manga)
    val facts = MugiBookFacts.of(book.title, novel)
    Column(Modifier.fillMaxWidth().opens(book, actions).padding(horizontal = 14.dp)) {
        if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
        Row(Modifier.fillMaxWidth().height(if (line) LineTall - 1.dp else LineTall), verticalAlignment = Alignment.CenterVertically) {
            Cover(book, Modifier.size(52.dp, 74.dp), badge = false, shape = RoundedCornerShape(10.dp))
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 15.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val under = if (marked(book)) "In Library" else book.author?.takeIf { it.isNotBlank() } ?: facts?.author
                under?.let { Quiet(it, Modifier.padding(top = 3.dp)) }
            }
            Column(Modifier.padding(start = 10.dp).widthIn(max = 110.dp), horizontalAlignment = Alignment.End) {
                if (shelved.chapter != null) {
                    Text(brief(shelved.chapter), color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    facts?.score?.let { Text(rating(it), color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
                (if (shelved.chapter != null) shelved.ago else facts?.status ?: shelved.ago)?.let { Quiet(it, Modifier.padding(top = 3.dp), 12.5f) }
            }
        }
    }
}

/** The last page of the list. */
@Composable
private fun Everything(books: List<MugiShelfBook>, onAll: () -> Unit) {
    Column(Modifier.fillMaxWidth().height(ListTall), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy((-18).dp)) {
            books.takeLast(4).forEach { Cover(it.manga, Modifier.size(62.dp, 88.dp), badge = false, shape = RoundedCornerShape(9.dp)) }
        }
        Box(
            Modifier.padding(top = 18.dp).height(48.dp).clip(CircleShape).background(MugiGlass.main).clickable(role = Role.Button, onClick = onAll).padding(horizontal = 26.dp),
            contentAlignment = Alignment.Center,
        ) { Text("See everything", color = MugiGlass.onMain, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

// ---- three whole covers at a time ----

/** Pure (tested): how many covers stand side by side. Three on a phone. */
internal fun mugiCoversAcross(wide: Float): Int = (wide / 138f).toInt().coerceIn(3, 8)

@Composable
private fun CoverPages(books: List<MugiShelfBook>?, novel: Boolean, actions: MugiShelfActions) {
    LaunchedEffect(books, novel) { if (books != null) MugiBookFacts.ask(books.take(12).filter { it.chapter == null }.map { it.manga.title }, novel) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = mugiCoversAcross(maxWidth.value)
        if (books == null) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(across) { Box(Modifier.weight(1f).aspectRatio(0.7f).clip(CoverRound).background(MugiGlass.line)) }
            }
            return@BoxWithConstraints
        }
        val parts = remember(books, across) { books.take(24).chunked(across) }
        val pager = rememberPagerState { parts.size }
        Column {
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1, key = { it }) { n ->
                val part = parts.getOrNull(n).orEmpty()
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    part.forEach { MugiGlassCover(it, novel, actions, Modifier.weight(1f)) }
                    repeat(across - part.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Dots(pager)
        }
    }
}

/** A cover with what's new (or its rating) and its name under it. */
@Composable
internal fun MugiGlassCover(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val score = if (shelved.chapter == null) MugiBookFacts.of(book.title, novel)?.score else null
    Column(modifier.clip(CoverRound).opens(book, actions)) {
        Cover(book, Modifier.fillMaxWidth().aspectRatio(0.7f))
        val line = Modifier.padding(top = 8.dp, start = 1.dp)
        val under = shelved.chapter?.let(::brief) ?: shelved.ago
        if (under != null) {
            Text(under, color = MugiGlass.soft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = line)
        } else if (score != null) {
            Text(rating(score), color = MugiGlass.soft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = line)
        }
        Text(
            actions.titleOf(book), color = MugiGlass.ink, fontSize = 14.sp, lineHeight = 17.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (under != null || score != null) 3.dp else 8.dp, start = 1.dp),
        )
    }
}

// ---- genres ----

@Composable
internal fun MugiGlassGenreShelf(name: String, genres: List<String>, picked: String, ids: List<Long>, novel: Boolean, actions: MugiShelfActions, onPick: (String) -> Unit, onAll: () -> Unit) {
    LaunchedEffect(ids, picked) { MugiShelfFill.genre(ids, picked) }
    val books = MugiShelfFill.genreBooks[MugiShelfFill.genreKey(ids, picked)]
    Panel {
        Title(name, iconOf(MugiRowPlan.Kind.GENRES, name), onAll, Modifier.padding(start = 16.dp, end = 11.dp, top = 4.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(genres, key = { it }) { g ->
                val on = g == picked
                Box(
                    Modifier.heightIn(min = 48.dp).semantics { selected = on }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onPick(g) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.height(36.dp).mugiGlassKey(CircleShape, on).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(g, color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (books != null && books.isEmpty()) Quiet("Nothing here right now.", Modifier.padding(horizontal = 16.dp, vertical = 20.dp), 14f)
        else androidx.compose.runtime.key(picked) { CoverPages(books, novel, actions) }
    }
}

// ---- a whole list of books: cards and lines (covers are above) ----

internal fun mugiTagsOf(book: Manga, novel: Boolean): List<String> =
    book.genre.orEmpty().filter { it.isNotBlank() }.ifEmpty { MugiBookFacts.of(book.title, novel)?.genres.orEmpty() }.ifEmpty { MugiBookFacts.ownOf(book)?.genres.orEmpty() }

internal fun mugiAuthorOf(book: Manga, novel: Boolean): String? =
    book.author?.takeIf { it.isNotBlank() } ?: MugiBookFacts.of(book.title, novel)?.author ?: MugiBookFacts.ownOf(book)?.author

/** Who made it; in a list from several sources, where it's from. */
@Composable
private fun Maker(shelved: MugiShelfBook, author: String?, actions: MugiShelfActions, modifier: Modifier = Modifier) {
    val from = actions.sourceOf?.invoke(shelved.manga.source)
    if (from == null) {
        author?.let { Quiet(it, modifier) }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        eu.kanade.presentation.browse.components.SourceIcon(source = from, modifier = Modifier.size(15.dp).clip(RoundedCornerShape(4.dp)))
        Quiet(from.name + if (shelved.from.size > 1) " +${shelved.from.size - 1}" else "", Modifier.padding(start = 6.dp))
    }
}

/** A big card on the book's own colors. */
@Composable
internal fun MugiGlassBookCard(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier = Modifier, buttons: (@Composable (Manga) -> Unit)? = null) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    val blur = rememberMugiBlur(book.asMangaCover())
    Row(
        modifier.height(if (buttons != null) 236.dp else 206.dp).mugiBookGlass(blur, PanelRound).opens(book, actions).padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 2.dp)) {
            Maker(shelved, told.author, actions)
            Text(
                actions.titleOf(book), color = MugiGlass.ink, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) {
                val genres = genresOf(book, told)
                when {
                    told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 14.sp, lineHeight = 19.sp, maxLines = if (buttons != null) 2 else 4, overflow = TextOverflow.Ellipsis)
                    told.waiting -> Waiting(0.95f, 0.88f, 0.6f)
                    genres.isNotEmpty() -> Quiet(genres.joinToString(" · "))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                told.facts?.score?.let { Text(rating(it), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                (told.state ?: listOfNotNull(shelved.chapter?.let(::brief), shelved.ago).joinToString(" · ").ifEmpty { null })?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Book, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(15.dp))
                        Text(it, color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
            buttons?.invoke(book)
        }
        Cover(book, Modifier.fillMaxHeight().aspectRatio(124f / 178f), shape = RoundedCornerShape(15.dp))
    }
}

/** One line of a list: the cover, who made it, its rating and its first tags. */
@Composable
internal fun MugiGlassBookLine(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, line: Boolean, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) {
    val book = live(shelved.manga)
    val facts = MugiBookFacts.of(book.title, novel)
    Column(modifier.opens(book, actions).padding(horizontal = 14.dp)) {
        if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
        Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(book, Modifier.size(78.dp, 112.dp), badge = false, shape = RoundedCornerShape(13.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(actions.titleOf(book), color = MugiGlass.ink, fontSize = 16.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Maker(shelved, mugiAuthorOf(book, novel), actions, Modifier.padding(top = 3.dp))
                Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    facts?.score?.let { Text(rating(it), color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    (facts?.status ?: shelved.chapter?.let(::brief) ?: shelved.ago)?.let { Quiet(it) }
                    if (marked(book)) Quiet("In Library")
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
