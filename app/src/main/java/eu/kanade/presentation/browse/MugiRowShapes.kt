package eu.kanade.presentation.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiFeed
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover

/**
 * The thirteen looks of a row (owner-approved pictures, Dec 31). Only the shape of the books differs: the theme's colors, the
 * names, the space around a row and what the buttons do are the same, so any two go together.
 */

private val CardRound = RoundedCornerShape(18.dp)
private val PosterRound = RoundedCornerShape(17.dp)
private val ArchCover = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 12, bottomStartPercent = 12)
private val BookRound = RoundedCornerShape(topStart = 5.dp, topEnd = 11.dp, bottomEnd = 11.dp, bottomStart = 5.dp)
private val PosterSoft = Color(0xD1FFFFFF)

// ---- the shapes ----

/** A panel of a manga page: its sides lean, its corners are soft. */
internal class MugiLean(private val left: Boolean, private val right: Boolean, private val by: Dp, private val round: Dp = 9.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { by.toPx() }.coerceAtMost(size.width / 2)
        val r = with(density) { round.toPx() }.coerceAtMost(minOf(size.width, size.height) / 3)
        val at = listOf(Offset(if (left) s else 0f, 0f), Offset(size.width, 0f), Offset(if (right) size.width - s else size.width, size.height), Offset(0f, size.height))
        fun toward(a: Offset, b: Offset): Offset {
            val d = b - a
            val long = d.getDistance()
            return if (long == 0f) a else a + d * (r / long)
        }
        return Outline.Generic(
            Path().apply {
                at.forEachIndexed { i, p ->
                    val from = toward(p, at[(i + 3) % 4])
                    val to = toward(p, at[(i + 1) % 4])
                    if (i == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
                    quadraticTo(p.x, p.y, to.x, to.y)
                }
                close()
            },
        )
    }
}

/** A collector card: a bright metal edge around a deep card. Both let the page through, so they take the theme's color. */
internal fun Modifier.mugiCollector(round: Dp): Modifier = drawBehind {
    val light = MugiGlass.light
    val rim = 3.dp.toPx()
    val r = round.toPx()
    val dim = if (light) lerp(Color.White, MugiGlass.progress, 0.38f) else Color(0x6BFFFFFF)
    val lit = if (light) Color.White else Color(0xF2FFFFFF)
    drawRoundRect(
        Brush.verticalGradient(if (light) listOf(Color(0xE0FFFFFF), Color(0xB8FFFFFF)) else listOf(Color(0x7A14122A), Color(0xB30E0C1E))),
        topLeft = Offset(rim, rim), size = Size(size.width - rim * 2, size.height - rim * 2), cornerRadius = CornerRadius(r - rim),
    )
    drawRoundRect(
        Brush.linearGradient(0f to lit, 0.22f to dim, 0.42f to lit, 0.62f to dim, 0.82f to lit, 1f to dim, start = Offset.Zero, end = Offset(size.width, size.height)),
        topLeft = Offset(rim / 2, rim / 2), size = Size(size.width - rim, size.height - rim), cornerRadius = CornerRadius(r - rim / 2), style = Stroke(rim),
    )
}.clip(RoundedCornerShape(round)).padding(3.dp)

/** A book you could pick up: its spine on the left, its pages on the right and under it. */
@Composable
private fun RealBook(book: Manga, modifier: Modifier, badge: Boolean = true) = Box(modifier) {
    Box(
        Modifier.matchParentSize().padding(start = 4.dp, top = 4.dp).shadow(9.dp, BookRound).clip(BookRound).drawBehind {
            drawRect(Color(0xFFF1ECE0))
            val step = 1.7.dp.toPx()
            var x = size.width
            while (x > size.width - 9.dp.toPx()) {
                drawRect(Color(0xFFCBC4B3), Offset(x, 0f), Size(step * 0.38f, size.height))
                x -= step
            }
            var y = size.height
            while (y > size.height - 7.dp.toPx()) {
                drawRect(Color(0xFFCBC4B3), Offset(0f, y), Size(size.width, step * 0.38f))
                y -= step
            }
        },
    )
    Box(Modifier.fillMaxSize().padding(end = 5.dp, bottom = 5.dp).clip(BookRound)) {
        MugiCoverArt(book, Modifier.fillMaxSize(), badge, BookRound)
        Box(Modifier.fillMaxHeight().fillMaxWidth(0.11f).background(Brush.horizontalGradient(0f to Color(0x55FFFFFF), 0.25f to Color(0x10FFFFFF), 0.72f to Color(0x59000000), 0.84f to Color(0x2EFFFFFF), 1f to Color.Transparent)))
    }
}

/** The end of the cover again, upside down and fading, as if it stood on a shining floor. */
@Composable
private fun Mirrored(book: Manga, modifier: Modifier, ratio: Float = 0.7f) = Box(
    modifier.padding(top = 3.dp).clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)).clipToBounds().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = if (MugiGlass.light) 0.42f else 0.62f), 0.95f to Color.Transparent), blendMode = BlendMode.DstIn)
    },
) {
    AsyncImage(
        book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).aspectRatio(ratio).graphicsLayer { scaleY = -1f }.blur(1.dp),
    )
}

/** A cover in the shape of the look: lists use it. */
@Composable
internal fun MugiStyledArt(style: MugiStyle, book: Manga, modifier: Modifier, badge: Boolean = true, round: Dp = 14.dp) = when (style) {
    MugiStyle.BOOKS -> RealBook(book, modifier, badge)
    MugiStyle.ARCHES -> MugiCoverArt(book, modifier, badge, ArchCover, look = Alignment.TopCenter)
    MugiStyle.PANELS -> MugiLean(left = false, right = true, by = if (round < 12.dp) 9.dp else 16.dp, round = if (round < 12.dp) 5.dp else 8.dp).let { MugiCoverArt(book, modifier.border(1.5.dp, MugiGlass.ink, it), badge, it) }
    MugiStyle.COLLECTOR -> RoundedCornerShape(round - 2.dp).let { MugiCoverArt(book, modifier.border(1.5.dp, Color(0x8CFFFFFF), it), badge, it) }
    else -> MugiCoverArt(book, modifier, badge, RoundedCornerShape(round))
}

// ---- words ----

/** Small words on a lit box: the usual grey can't be read there. */
private val OnLit: Color get() = MugiGlass.ink.copy(alpha = 0.86f)

/** The one line under a name: the new chapter, and its genre when both fit. */
@Composable
private fun under(shelved: MugiShelfBook, book: Manga, novel: Boolean): String {
    val tag = mugiTagLine(book, novel).substringBefore(" · ")
    val chapter = shelved.chapter?.let(::brief) ?: return tag
    return if (tag.isNotEmpty() && chapter.length + tag.length <= 17) "$chapter · $tag" else chapter
}

@Composable
private fun Name(text: String, lines: Int, modifier: Modifier = Modifier, size: TextUnit = 13.5.sp, color: Color = MugiGlass.ink, center: Boolean = false, style: TextStyle = TextStyle.Default) = Text(
    text, color = color, fontSize = size, lineHeight = size * 1.24f, fontWeight = FontWeight.Bold, maxLines = lines, overflow = TextOverflow.Ellipsis,
    textAlign = if (center) TextAlign.Center else null, style = style, modifier = modifier,
)

/** Room for the whole name and the line under it, so cards beside each other end at the same height. */
@Composable
private fun Words(lines: Int, more: Boolean, modifier: Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val tall = with(androidx.compose.ui.platform.LocalDensity.current) { (13.5f * 1.24f * lines + if (more) 15f else 0f).sp.toDp() } + if (more) 3.dp else 0.dp
    Column(modifier.heightIn(min = tall), content = content)
}

@Composable
private fun Under(text: String, modifier: Modifier = Modifier, color: Color = MugiGlass.soft, center: Boolean = false, style: TextStyle = TextStyle.Default) = Text(
    text, color = color, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    textAlign = if (center) TextAlign.Center else null, style = style, modifier = modifier,
)

/** What a big card says. [boxed]: the name goes first and the story has its own box. */
@Composable
private fun About(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, boxed: Boolean = false) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    val from = actions.sourceOf?.invoke(book.source)
    val small = shelved.why ?: from?.name ?: told.author
    Column(modifier) {
        if (!boxed && small != null) MugiQuiet(small)
        Name(actions.titleOf(book), 2, Modifier.padding(top = if (boxed) 0.dp else 2.dp), 18.sp)
        if (boxed && small != null) MugiQuiet(small, Modifier.padding(top = 2.dp))
        val room = Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)
        Box(if (boxed && (told.story != null || told.waiting)) room.clip(RoundedCornerShape(9.dp)).background(MugiGlass.ink.copy(alpha = 0.1f)).padding(horizontal = 9.dp, vertical = 6.dp) else room) {
            when {
                told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis)
                told.waiting -> MugiWaiting(0.95f, 0.88f, 0.6f)
            }
        }
        MugiTagMarks(mugiGenresOf(book, told).take(2), Modifier.padding(top = 7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(top = 6.dp)) {
            told.facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
            (told.state ?: shelved.chapter?.let(::brief))?.let { MugiQuiet(it, size = 13.5f) }
            if (shelved.why != null && from != null) MugiQuiet(from.name, size = 13.5f)
        }
    }
}

// ---- covers ----

/** Rows of covers. [small]: the genres row, with less under a cover. [turn]: which row it is, so Big and small can swap sides. */
@Composable
internal fun MugiStyledCovers(style: MugiStyle, feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, small: Boolean = false, turn: Int = 0) = when (style) {
    MugiStyle.BOXES -> CoverPages(feed, novel, actions, small)
    MugiStyle.OPEN, MugiStyle.BANDS -> CoverPages(feed, novel, actions, small, Edge)
    MugiStyle.CARDS -> CoverPages(feed, novel, actions, small, Edge, 8.dp) { b, m -> Card(b, novel, actions, m, small) }
    MugiStyle.BOOKS -> CoverPages(feed, novel, actions, small, Edge, 11.dp) { b, m -> BookCard(b, novel, actions, m, small) }
    MugiStyle.ARCHES -> CoverPages(feed, novel, actions, small, Edge, 8.dp) { b, m -> Arch(b, novel, actions, m) }
    MugiStyle.COLLECTOR -> CoverPages(feed, novel, actions, small, Edge, 8.dp) { b, m -> Collected(b, novel, actions, m) }
    MugiStyle.MIRROR -> CoverPages(feed, novel, actions, small, Edge, 10.dp) { b, m -> Reflected(b, novel, actions, m, small) }
    MugiStyle.POSTERS -> Posters(feed, novel, actions, small)
    MugiStyle.TILES -> Groups(feed, novel, 4, 94.dp * 2 + 8.dp, small) { books, m -> TileGroup(books, novel, actions, m) }
    MugiStyle.PANELS -> Panels(feed, novel, actions, small)
    MugiStyle.DEPTH -> Turning(feed, novel, small) { b, m -> Card(b, novel, actions, m, small, one = true) }
    MugiStyle.MIXED -> Groups(feed, novel, 3, 206.dp, small) { books, m -> Mixed(books, novel, actions, m, flip = turn % 2 == 1) }
}

@Composable
private fun Card(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, small: Boolean, one: Boolean = false) {
    val book = live(shelved.manga)
    val lines = if (small || one) 1 else 2
    Column(modifier.mugiGlass(CardRound).mugiOpens(book, actions).padding(start = 5.5.dp, end = 5.5.dp, top = 5.5.dp, bottom = 9.dp)) {
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.7f), shape = RoundedCornerShape(13.dp))
        Words(lines, !small, Modifier.padding(top = 7.dp, start = 3.dp, end = 3.dp)) {
            Name(actions.titleOf(book), lines)
            if (!small) Under(under(shelved, book, novel), Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun BookCard(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, small: Boolean) {
    val book = live(shelved.manga)
    Column(modifier.mugiOpens(book, actions)) {
        RealBook(book, Modifier.fillMaxWidth().aspectRatio(0.72f))
        Words(if (small) 1 else 2, !small, Modifier.padding(top = 8.dp, start = 1.dp)) {
            Name(actions.titleOf(book), if (small) 1 else 2)
            if (!small) Under(under(shelved, book, novel), Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun Arch(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    BoxWithConstraints(modifier) {
        val r = maxWidth / 2
        Column(
            Modifier.fillMaxWidth().mugiGlass(RoundedCornerShape(topStart = r, topEnd = r, bottomEnd = 18.dp, bottomStart = 18.dp)).mugiOpens(book, actions).padding(start = 5.5.dp, end = 5.5.dp, top = 5.5.dp, bottom = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val inner = r - 5.5.dp
            MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.72f), shape = RoundedCornerShape(topStart = inner, topEnd = inner, bottomEnd = 13.dp, bottomStart = 13.dp), look = Alignment.TopCenter)
            Name(actions.titleOf(book), 1, Modifier.padding(top = 7.dp, start = 3.dp, end = 3.dp), center = true)
            Under(under(shelved, book, novel), Modifier.padding(top = 2.dp, start = 3.dp, end = 3.dp), center = true)
        }
    }
}

@Composable
private fun Collected(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val score = MugiBookFacts.of(book.title, novel)?.score
    val tag = mugiTagLine(book, novel).substringBefore(" · ")
    Column(modifier.mugiCollector(18.dp).mugiOpens(book, actions).padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 6.dp)) {
        Name(actions.titleOf(book), 1, Modifier.padding(start = 2.dp, end = 2.dp, bottom = 5.dp), 12.5.sp)
        val r = RoundedCornerShape(10.dp)
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.78f).border(1.5.dp, Color(0x8CFFFFFF), r), shape = r)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(19.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val left = tag.ifEmpty { shelved.chapter?.let(::brief).orEmpty() }
            if (left.isNotEmpty()) {
                Box(Modifier.weight(1f, fill = false).fillMaxHeight().clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.14f)).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                    Text(left, color = MugiGlass.ink, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (score != null) {
                Spacer(Modifier.weight(0.01f))
                Text(mugiRating(score), color = MugiGlass.ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Reflected(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, small: Boolean) {
    val book = live(shelved.manga)
    val shade = if (MugiGlass.light) TextStyle.Default else TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 12f))
    val round = RoundedCornerShape(11.dp)
    Column(modifier.mugiOpens(book, actions)) {
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.7f).border(1.dp, if (MugiGlass.light) Color(0xB3FFFFFF) else Color(0x66FFFFFF), round), shape = round)
        Box(Modifier.fillMaxWidth().height(if (small) 44.dp else 56.dp)) {
            Mirrored(book, Modifier.fillMaxWidth().height(50.dp))
            Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Name(actions.titleOf(book), 1, Modifier.fillMaxWidth(), center = true, style = shade)
                if (!small) Under(under(shelved, book, novel), Modifier.fillMaxWidth().padding(top = 1.dp), if (MugiGlass.light) MugiGlass.soft else PosterSoft, true, shade)
            }
        }
    }
}

/** The picture fades to dark at its end, so white words can be read on any cover. */
@Composable
private fun BoxScope.Shade(from: Float) = Box(Modifier.matchParentSize().background(Brush.verticalGradient(from to Color.Transparent, from + (1f - from) * 0.72f to Color(0xD9000000), 1f to Color(0xE6000000))))

@Composable
private fun Posters(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, small: Boolean) {
    val wide = if (small) 140.dp else 160.dp
    val tall = if (small) 187.dp else 220.dp
    val books = feed.books?.toList()
    if (books == null) {
        Row(Modifier.fillMaxWidth().clipToBounds().padding(start = Edge, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) { repeat(2) { Box(Modifier.size(wide, tall).mugiGlass(PosterRound)) } }
        return
    }
    val pager = rememberPagerState { books.size }
    val at = if (!pager.canScrollForward && pager.canScrollBackward) books.lastIndex else pager.currentPage
    MugiAsk(books, pager.currentPage, 6, novel)
    MugiMore(feed, at, books.size, 3)
    HorizontalPager(
        pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = Edge), pageSize = PageSize.Fixed(wide), pageSpacing = 9.dp, beyondViewportPageCount = 1, key = { it },
        flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(pager, androidx.compose.foundation.pager.PagerSnapDistance.atMost(4)),
    ) { n ->
        val shelved = books.getOrNull(n) ?: return@HorizontalPager
        val book = live(shelved.manga)
        Box(Modifier.fillMaxWidth().height(tall).clip(PosterRound).mugiOpens(book, actions)) {
            MugiCoverArt(book, Modifier.fillMaxSize(), shape = PosterRound, badgeAt = Alignment.TopStart)
            Shade(0.35f)
            Column(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 9.dp, bottom = 10.dp)) {
                Name(actions.titleOf(book), if (small) 1 else 2, size = 14.sp, color = Color.White)
                if (!small) Under(under(shelved, book, novel), Modifier.padding(top = 2.dp), PosterSoft)
            }
            Box(Modifier.matchParentSize().border(1.dp, Color(0x40FFFFFF), PosterRound))
        }
    }
    if (small) Spacer(Modifier.height(6.dp)) else MugiDots(pager, at)
}

/** Pages of a few books that make one picture together; two such pictures side by side on a wide screen. */
@Composable
private fun Groups(feed: MugiFeed, novel: Boolean, many: Int, tall: Dp, small: Boolean, group: @Composable (List<MugiShelfBook>, Modifier) -> Unit) {
    val books = feed.books?.toList()
    if (books == null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(bottom = 16.dp).height(tall).mugiGlass(CardRound))
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val beside = if (maxWidth >= 600.dp) 2 else 1
        val parts = books.chunked(many * beside)
        val pager = rememberPagerState { parts.size }
        MugiAsk(books, pager.currentPage * many * beside, many * beside * 2, novel)
        MugiMore(feed, pager.currentPage, parts.size)
        Column {
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1, key = { it }) { n ->
                Row(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    val two = parts.getOrNull(n).orEmpty().chunked(many)
                    two.forEach { group(it, Modifier.weight(1f)) }
                    repeat(beside - two.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (small) Spacer(Modifier.height(6.dp)) else MugiDots(pager)
        }
    }
}

@Composable
private fun TileGroup(books: List<MugiShelfBook>, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    books.chunked(2).forEach { two ->
        Row(Modifier.fillMaxWidth().height(94.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            two.forEach { Tile(it, novel, actions, Modifier.weight(1f).fillMaxHeight()) }
            if (two.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tile(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, art: Dp = 57.dp, lines: Int = 2) {
    val book = live(shelved.manga)
    Row(modifier.mugiGlass(PosterRound).mugiOpens(book, actions).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        MugiCoverArt(book, Modifier.width(art).fillMaxHeight(), badge = false, shape = RoundedCornerShape(if (art > 50.dp) 12.dp else 10.dp))
        Column(Modifier.weight(1f).padding(start = 9.dp, end = 3.dp)) {
            Name(actions.titleOf(book), lines)
            under(shelved, book, novel).takeIf { it.isNotEmpty() }?.let { Under(it, Modifier.padding(top = 3.dp)) }
        }
    }
}

/** Big and small: one large cover with its name in a lit box, and two more under it. */
@Composable
private fun Mixed(books: List<MugiShelfBook>, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, flip: Boolean) = Row(modifier.height(206.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    val main = books.firstOrNull() ?: return@Row
    val book = live(main.manga)
    val cover = @Composable { MugiCoverArt(book, Modifier.width(143.dp).fillMaxHeight().clip(CardRound).mugiOpens(book, actions), shape = CardRound) }
    if (!flip) cover()
    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().mugiGlass(RoundedCornerShape(15.dp), on = true).mugiOpens(book, actions).padding(horizontal = 11.dp), verticalArrangement = Arrangement.Center) {
            Name(actions.titleOf(book), 1, size = 14.5.sp)
            under(main, book, novel).takeIf { it.isNotEmpty() }?.let { Under(it, Modifier.padding(top = 2.dp), OnLit) }
        }
        books.drop(1).take(2).forEach { Tile(it, novel, actions, Modifier.weight(1f).fillMaxWidth(), 38.dp, 1) }
        repeat(3 - books.size.coerceAtMost(3)) { Spacer(Modifier.weight(1f)) }
    }
    if (flip) cover()
}

/** A strip of a manga page. */
@Composable
private fun Panels(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, small: Boolean) {
    val tall = 187.dp
    val lean = 27.dp
    val gap = 4.dp
    val books = feed.books?.toList()
    if (books == null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(bottom = 16.dp).height(tall).mugiGlass(CardRound))
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = mugiCoversAcross(maxWidth.value)
        val one = (maxWidth - Edge * 2 - gap * (across - 1)) / across
        val parts = books.chunked(across)
        val pager = rememberPagerState { parts.size }
        MugiAsk(books, pager.currentPage * across, across * 2, novel)
        MugiMore(feed, pager.currentPage, parts.size)
        Column {
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1, key = { it }) { n ->
                val part = parts.getOrNull(n).orEmpty()
                Box(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(top = 2.dp, bottom = 4.dp).height(tall)) {
                    part.forEachIndexed { i, shelved ->
                        val book = live(shelved.manga)
                        val left = i > 0
                        val right = i < part.lastIndex
                        val shape = MugiLean(left, right, lean)
                        // a slanted side goes half its lean over the straight line between two books
                        val from = (one + gap) * i - if (left) lean / 2 else 0.dp
                        val to = (one + gap) * i + one + if (right) lean / 2 else 0.dp
                        Box(Modifier.offset(x = from).width(to - from).fillMaxHeight().clip(shape).mugiOpens(book, actions)) {
                            MugiCoverArt(book, Modifier.fillMaxSize(), shape = shape, badgeAt = Alignment.TopCenter)
                            Shade(0.5f)
                            Column(Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = if (right) lean else 9.dp, bottom = 8.dp)) {
                                Name(actions.titleOf(book), 2, size = 13.sp, color = Color.White)
                                Under(under(shelved, book, novel), Modifier.padding(top = 1.dp), PosterSoft)
                            }
                            Box(Modifier.matchParentSize().border(2.dp, MugiGlass.ink, shape))
                        }
                    }
                }
            }
            if (small) Spacer(Modifier.height(8.dp)) else MugiDots(pager)
        }
    }
}

/** How a page of a turning row stands: the one in front is flat, the ones beside it turn away. */
private fun Modifier.turned(pager: PagerState, n: Int, shrink: Float, angle: Float) = graphicsLayer {
    val far = (pager.currentPage - n) + pager.currentPageOffsetFraction
    val away = far.coerceIn(-1f, 1f)
    // a turned card is narrower: the ones behind it move up, so the gaps stay even
    val narrow = 1f - (1f - shrink) * kotlin.math.cos(Math.toRadians(angle.toDouble())).toFloat()
    translationX = (far - away) * size.width * narrow
    val much = kotlin.math.abs(away)
    transformOrigin = TransformOrigin(if (away > 0) 1f else 0f, 0.5f)
    cameraDistance = 9f * density
    rotationY = away * angle
    scaleX = 1f - much * shrink
    scaleY = 1f - much * shrink
    alpha = 1f - much * 0.22f
}

@Composable
private fun Turning(feed: MugiFeed, novel: Boolean, small: Boolean, card: @Composable (MugiShelfBook, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val books = feed.books?.toList()
    val wide = 126.dp
    val side = ((maxWidth - wide) / 2).coerceAtLeast(0.dp)
    if (books == null) {
        Box(Modifier.padding(start = side, bottom = 16.dp).size(wide, 212.dp).mugiGlass(CardRound))
        return@BoxWithConstraints
    }
    // the second book in front, so there's one on each side
    val pager = rememberPagerState(if (books.size > 2) (side / wide).toInt().coerceIn(1, (books.size - 1) / 2) else 0) { books.size }
    MugiAsk(books, (pager.currentPage - 2).coerceAtLeast(0), 6, novel)
    MugiMore(feed, pager.currentPage, books.size, 3)
    Column {
        HorizontalPager(
            pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = side), pageSize = PageSize.Fixed(wide), pageSpacing = 9.dp, beyondViewportPageCount = 2, key = { it },
            flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(pager, androidx.compose.foundation.pager.PagerSnapDistance.atMost(4)),
        ) { n -> books.getOrNull(n)?.let { card(it, Modifier.fillMaxWidth().padding(vertical = 3.dp).turned(pager, n, 0.12f, 34f)) } }
        if (small) Spacer(Modifier.height(6.dp)) else MugiDots(pager)
    }
}

// ---- big cards ----

@Composable
internal fun MugiStyledBig(style: MugiStyle, feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, turn: Int = 0) = when (style) {
    MugiStyle.BOXES, MugiStyle.OPEN, MugiStyle.CARDS, MugiStyle.TILES -> BigOnes(feed, novel, actions)
    MugiStyle.POSTERS -> BigOnes(feed, novel, actions, 213.dp) { b, wide -> WidePoster(b, novel, actions, Modifier.size(wide, 213.dp)) }
    MugiStyle.COLLECTOR -> BigOnes(feed, novel, actions, 197.dp) { b, wide ->
        Row(Modifier.size(wide, 197.dp).mugiCollector(20.dp).mugiOpens(live(b.manga), actions).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MugiStyledArt(style, live(b.manga), Modifier.fillMaxHeight().aspectRatio(0.7f), round = 13.dp)
            About(b, novel, actions, Modifier.weight(1f).fillMaxHeight().padding(top = 2.dp, end = 4.dp, bottom = 2.dp), boxed = true)
        }
    }
    MugiStyle.ARCHES -> BigOnes(feed, novel, actions, 186.dp) { b, wide ->
        Row(Modifier.size(wide, 186.dp).mugiGlass(RoundedCornerShape(topStart = 26.dp, topEnd = 70.dp, bottomEnd = 26.dp, bottomStart = 26.dp)).mugiOpens(live(b.manga), actions).padding(9.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            About(b, novel, actions, Modifier.weight(1f).fillMaxHeight().padding(start = 7.dp, top = 5.dp, bottom = 5.dp))
            MugiCoverArt(live(b.manga), Modifier.fillMaxHeight().aspectRatio(0.73f), shape = RoundedCornerShape(topStart = 61.dp, topEnd = 61.dp, bottomEnd = 18.dp, bottomStart = 18.dp), look = Alignment.TopCenter)
        }
    }
    MugiStyle.BANDS -> BigPages(feed, novel, 157.dp) { b, m ->
        Beside(b, novel, actions, m) { MugiCoverArt(it, Modifier.fillMaxHeight().aspectRatio(0.667f)) }
    }
    MugiStyle.BOOKS -> BigPages(feed, novel, 178.dp) { b, m ->
        Beside(b, novel, actions, m) { RealBook(it, Modifier.fillMaxHeight().aspectRatio(0.71f)) }
    }
    MugiStyle.MIRROR -> BigPages(feed, novel, 222.dp) { b, m ->
        Row(m.mugiOpens(live(b.manga), actions), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            Column(Modifier.width(122.dp)) {
                val round = RoundedCornerShape(11.dp)
                MugiCoverArt(live(b.manga), Modifier.size(122.dp, 174.dp).border(1.dp, Color(0x66FFFFFF), round), shape = round)
                Mirrored(live(b.manga), Modifier.fillMaxWidth().height(48.dp))
            }
            About(b, novel, actions, Modifier.weight(1f).height(174.dp).padding(vertical = 3.dp))
        }
    }
    MugiStyle.PANELS -> BigPages(feed, novel, 199.dp) { b, m -> BigPanels(b, novel, actions, m) }
    MugiStyle.DEPTH -> BigTurning(feed, novel, actions)
    MugiStyle.MIXED -> BigPages(feed, novel, 206.dp, 2) { b, m -> BigMixed(b, feed.books.orEmpty(), novel, actions, m, turn % 2 == 1) }
}

@Composable
private fun Beside(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, art: @Composable (Manga) -> Unit) {
    val book = live(shelved.manga)
    Row(modifier.mugiOpens(book, actions), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        art(book)
        About(shelved, novel, actions, Modifier.weight(1f).fillMaxHeight().padding(vertical = 2.dp))
    }
}

@Composable
private fun WidePoster(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    Box(modifier.clip(PanelRound).mugiOpens(book, actions)) {
        MugiCoverArt(book, Modifier.fillMaxSize(), shape = PanelRound, badgeAt = Alignment.TopStart, look = androidx.compose.ui.BiasAlignment(0f, -0.55f))
        Shade(0.22f)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 15.dp, end = 15.dp, bottom = 13.dp)) {
            (shelved.why ?: actions.sourceOf?.invoke(book.source)?.name)?.let { Under(it, Modifier.padding(bottom = 1.dp), PosterSoft) }
            Name(actions.titleOf(book), 1, size = 20.sp, color = Color.White)
            told.story?.let { Text(it, color = Color(0xEBFFFFFF), fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)) }
            Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                mugiGenresOf(book, told).take(2).forEach { t ->
                    Box(Modifier.weight(1f, fill = false).height(22.dp).clip(CircleShape).background(Color(0x38FFFFFF)).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                        Text(t, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                told.facts?.score?.let { Text("★ $it%", color = Color(0xFFF5C45E), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        Box(Modifier.matchParentSize().border(1.dp, Color(0x55FFFFFF), PanelRound))
    }
}

/** The book in front gives the page its colors, as the big cards always did. */
@Composable
private fun InFront(book: MugiShelfBook?) {
    val own = LocalMugiOwnColors.current
    LaunchedEffect(book?.manga?.id, own) { if (own && book != null) MugiBackdrop.page.value = book.manga.asMangaCover() }
}

/** One big book at a time over the whole width (two on a wide screen). [step]: how many books one page shows. */
@Composable
private fun BigPages(feed: MugiFeed, novel: Boolean, tall: Dp, step: Int = 1, page: @Composable (MugiShelfBook, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val books = feed.books?.toList()
    if (books == null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(bottom = 16.dp).height(tall).mugiGlass(PanelRound))
        return@BoxWithConstraints
    }
    val heads = books.filterIndexed { i, _ -> i % step == 0 }
    val pager = rememberPagerState { heads.size }
    val wide = if (maxWidth >= 600.dp) (maxWidth - Edge * 3) / 2 else maxWidth - Edge * 2
    val at = if (!pager.canScrollForward && pager.canScrollBackward) heads.lastIndex else pager.currentPage
    MugiAsk(books, pager.currentPage * step, 4 * step, novel)
    MugiMore(feed, at, heads.size, 3)
    InFront(heads.getOrNull(pager.currentPage))
    Column {
        HorizontalPager(pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = Edge), pageSize = PageSize.Fixed(wide), pageSpacing = Edge, beyondViewportPageCount = 1, key = { it }) { n ->
            heads.getOrNull(n)?.let { page(it, Modifier.fillMaxWidth().padding(top = 2.dp).height(tall)) }
        }
        MugiDots(pager, at)
    }
}

@Composable
private fun BigPanels(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    BoxWithConstraints(modifier) {
        val lean = 40.dp
        val cut = maxWidth * 0.475f
        val first = MugiLean(left = false, right = true, by = lean, round = 13.dp)
        val second = MugiLean(left = true, right = false, by = lean, round = 13.dp)
        Box(Modifier.width(cut).fillMaxHeight().clip(first).mugiOpens(book, actions)) {
            MugiCoverArt(book, Modifier.fillMaxSize(), shape = first, look = Alignment.TopCenter)
            Box(Modifier.matchParentSize().border(2.dp, MugiGlass.ink, first))
        }
        Box(Modifier.offset(x = cut - lean + 5.dp).width(maxWidth - cut + lean - 5.dp).fillMaxHeight().mugiGlass(second).border(2.dp, MugiGlass.ink, second).mugiOpens(book, actions)) {
            About(shelved, novel, actions, Modifier.fillMaxSize().padding(start = lean + 5.dp, end = 11.dp, top = 11.dp, bottom = 12.dp))
        }
    }
}

@Composable
private fun BigTurning(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val books = feed.books?.toList()
    val wide = minOf(maxWidth - 78.dp, 380.dp)
    val side = (maxWidth - wide) / 2
    if (books == null) {
        Box(Modifier.padding(start = side, bottom = 16.dp).size(wide, BigTall).mugiGlass(PanelRound))
        return@BoxWithConstraints
    }
    val pager = rememberPagerState { books.size }
    MugiAsk(books, pager.currentPage, 5, novel)
    MugiMore(feed, pager.currentPage, books.size, 4)
    InFront(books.getOrNull(pager.currentPage))
    Column {
        HorizontalPager(pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = side), pageSize = PageSize.Fixed(wide), pageSpacing = 7.dp, beyondViewportPageCount = 1, key = { it }) { n ->
            books.getOrNull(n)?.let { b -> Box(Modifier.padding(vertical = 3.dp).turned(pager, n, 0.1f, 30f)) { BigOne(b, novel, wide, actions) } }
        }
        MugiDots(pager)
    }
}

/** Big and small, large: one book with its story, and the next one under it. */
@Composable
private fun BigMixed(shelved: MugiShelfBook, all: List<MugiShelfBook>, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, flip: Boolean) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    val next = all.getOrNull(all.indexOfFirst { it.manga.id == shelved.manga.id } + 1)
    val cover = @Composable { MugiCoverArt(book, Modifier.width(143.dp).fillMaxHeight().clip(CardRound).mugiOpens(book, actions), shape = CardRound) }
    if (!flip) cover()
    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Column(Modifier.weight(1.45f).fillMaxWidth().mugiGlass(CardRound, on = true).mugiOpens(book, actions).padding(horizontal = 12.dp, vertical = 10.dp)) {
            (shelved.why ?: actions.sourceOf?.invoke(book.source)?.name ?: told.author)?.let { Under(it, color = OnLit) }
            Name(actions.titleOf(book), if (told.story == null) 2 else 1, Modifier.padding(top = 1.dp), 17.sp)
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 3.dp)) {
                told.story?.let { Text(it, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 12.5.sp, lineHeight = 16.5.sp, overflow = TextOverflow.Ellipsis) }
            }
            Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                told.facts?.score?.let { Text(mugiRating(it), color = MugiGlass.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                Under(under(shelved, book, novel), color = OnLit)
            }
        }
        if (next != null) Tile(next, novel, actions, Modifier.weight(1f).fillMaxWidth(), 44.dp, 2) else Spacer(Modifier.weight(1f))
    }
    if (flip) cover()
}
