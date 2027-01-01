package eu.kanade.presentation.browse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiFeed
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The eleven looks of a row (owner-approved pictures, Jan 1). Every row lies in the same glass card with the same title; only
 * the books in it differ. No dots: the next book looks in at the edge, so you can see that there is more.
 */

private val CardRound = RoundedCornerShape(17.dp)
private val PosterRound = RoundedCornerShape(16.dp)
private val ArchCover = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 12, bottomStartPercent = 12)
private val PosterSoft = Color(0xD1FFFFFF)
private val FoilInk = Color(0xFF3A2813)

/** How much of the next group of books looks in at the edge. */
private val Peek = 18.dp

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

/** A collector card: gold foil. */
internal fun Modifier.mugiCollector(round: Dp): Modifier = shadow(4.dp, RoundedCornerShape(round), ambientColor = Color(0xFF7A5C2A), spotColor = Color(0xFF7A5C2A)).clip(RoundedCornerShape(round)).drawBehind {
    drawRect(
        Brush.linearGradient(
            0f to Color(0xFFE9C98A), 0.3f to Color(0xFFFFF1CF), 0.6f to Color(0xFFD9B06A), 1f to Color(0xFFF6E0B0),
            start = Offset.Zero, end = Offset(size.width, size.height),
        ),
    )
}

/** A small card that lies on the row's own card. */
private fun Modifier.raised(shape: Shape): Modifier =
    if (MugiGlass.light) shadow(3.dp, shape, ambientColor = Color(0xFF7A5C2A), spotColor = Color(0xFF7A5C2A)).background(Color(0xFFFFFDF9), shape).clip(shape)
    else background(Color(0x21FFFFFF), shape).border(1.dp, Color(0x2EFFFFFF), shape).clip(shape)

// ---- a real book ----

/** Pure (tested): where the corners of a standing book are on the screen, as seen from a bit above and from its left. */
internal class MugiBookShape(wide: Float) {
    private val turn = Math.toRadians(24.0)
    private val tip = Math.toRadians(9.0)

    /** The cover's own size and how thick the book is. */
    val w = wide / 1.03f
    val h = w * 1.45f
    val d = w * 0.28f
    private val left = d * sin(turn).toFloat()
    private val far = w * 9.5f
    private val up = (raw(w, -h, -d).second).let { -it }

    /** The whole picture's height. */
    val tall = up + 2f

    private fun raw(x: Float, y: Float, z: Float): Pair<Float, Float> {
        val x1 = x * cos(turn) + z * sin(turn)
        val z1 = -x * sin(turn) + z * cos(turn)
        val y1 = y * cos(tip) + z1 * sin(tip)
        val z2 = -y * sin(tip) + z1 * cos(tip)
        // a little perspective, seen from the middle of the cover
        val k = far / (far - z2)
        return ((x1 - w / 2) * k + w / 2).toFloat() to ((y1 + h / 2) * k - h / 2).toFloat()
    }

    private fun at(x: Float, y: Float, z: Float): List<Float> = raw(x, y, z).let { (a, b) -> listOf(a + left, b + up) }

    /** Corners from the top left, clockwise. */
    val cover = (at(0f, -h, 0f) + at(w, -h, 0f) + at(w, 0f, 0f) + at(0f, 0f, 0f)).toFloatArray()
    val spine = (at(0f, -h, -d) + at(0f, -h, 0f) + at(0f, 0f, 0f) + at(0f, 0f, -d)).toFloatArray()
    val pages = (at(0f, -h, -d) + at(w, -h, -d) + at(w, -h, 0f) + at(0f, -h, 0f)).toFloatArray()
}

/** Draws what's inside as if it lay on the side of a book with these [corners]. */
private fun Modifier.onSide(corners: FloatArray): Modifier = drawWithContent {
    val m = android.graphics.Matrix()
    m.setPolyToPoly(floatArrayOf(0f, 0f, size.width, 0f, size.width, size.height, 0f, size.height), 0, corners, 0, 4)
    drawIntoCanvas { c ->
        c.nativeCanvas.save()
        c.nativeCanvas.concat(m)
        this@drawWithContent.drawContent()
        c.nativeCanvas.restore()
    }
}

/** A book you could pick up: its spine with its name, its cover, the pages on top and the shadow where it stands. */
@Composable
private fun RealBook(book: Manga, title: String, wide: Dp, modifier: Modifier = Modifier, badge: Boolean = true) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val shape = remember(wide, density) { MugiBookShape(with(density) { wide.toPx() }) }
    with(density) {
        Box(
            modifier.size(wide, shape.tall.toDp()).drawBehind {
                val s = shape
                // where it stands
                drawOval(
                    Brush.radialGradient(listOf(Color(0x8C2A1A08), Color(0x002A1A08)), center = Offset(s.w * 0.6f, s.tall - s.h * 0.012f), radius = s.w * 0.62f),
                    topLeft = Offset(-s.w * 0.02f, s.tall - s.h * 0.07f), size = Size(s.w * 1.24f, s.h * 0.11f),
                )
                val p = s.pages
                drawPath(
                    Path().apply { moveTo(p[0], p[1]); lineTo(p[2], p[3]); lineTo(p[4], p[5]); lineTo(p[6], p[7]); close() },
                    Brush.horizontalGradient(listOf(Color(0xFFD9CBA8), Color(0xFFFBF4E2), Color(0xFFFBF4E2), Color(0xFFE4D6B4)), startX = p[0], endX = p[2]),
                )
            },
        ) {
            // the spine carries on with the colors at the edge of the cover
            Box(Modifier.onSide(shape.spine).size(shape.d.toDp(), shape.h.toDp()).clipToBounds(), contentAlignment = Alignment.Center) {
                AsyncImage(
                    book.asMangaCover(), contentDescription = null, contentScale = ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize().wrapContentWidth(Alignment.Start, unbounded = true).requiredWidth((shape.d * 14).toDp()),
                )
                Box(Modifier.matchParentSize().background(Color(0x8F15110C)))
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0x33000000), 0.4f to Color(0x38FFFFFF), 0.7f to Color.Transparent, 1f to Color(0x70000000))))
                Box(Modifier.matchParentSize().padding(vertical = (shape.h * 0.02f).toDp()).drawBehind {
                    drawRect(Color(0xFFE9CF8C), size = Size(size.width, 1.3.dp.toPx()))
                    drawRect(Color(0xFFE9CF8C), topLeft = Offset(0f, size.height - 1.3.dp.toPx()), size = Size(size.width, 1.3.dp.toPx()))
                })
                Text(
                    title, color = Color(0xFFFFF6E0), fontSize = (shape.d * 0.46f).toSp(), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.requiredWidth((shape.h * 0.84f).toDp()).rotate(90f),
                )
            }
            val round = RoundedCornerShape(topStart = 2.dp, topEnd = 5.dp, bottomEnd = 5.dp, bottomStart = 2.dp)
            Box(Modifier.onSide(shape.cover).size(shape.w.toDp(), shape.h.toDp()).clip(round)) {
                MugiCoverArt(book, Modifier.fillMaxSize(), badge, round)
                // the groove where it folds open, and the light on the cover
                Box(
                    Modifier.matchParentSize().background(
                        Brush.horizontalGradient(
                            0f to Color(0x38FFFFFF), 0.02f to Color.Transparent, 0.05f to Color.Transparent, 0.065f to Color(0x60000000), 0.085f to Color(0x42FFFFFF), 0.12f to Color.Transparent,
                            0.38f to Color(0x22FFFFFF), 0.6f to Color.Transparent, 1f to Color(0x2B000000),
                        ),
                    ),
                )
            }
        }
    }
}

/** The end of the cover again, upside down and fading, as if it stood on a shining floor. */
@Composable
private fun Mirrored(book: Manga, modifier: Modifier, ratio: Float = 0.7f, strong: Float = 0.42f) = Box(
    modifier.padding(top = 2.dp).clipToBounds().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = strong), 0.95f to Color.Transparent), blendMode = BlendMode.DstIn)
    },
) {
    AsyncImage(
        book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).aspectRatio(ratio).graphicsLayer { scaleY = -1f },
    )
}

// ---- words ----

/** The one line under a name: the new chapter, and its genre when both fit. */
@Composable
private fun under(shelved: MugiShelfBook, book: Manga, novel: Boolean): String {
    val tag = mugiTagLine(book, novel).substringBefore(" · ")
    val chapter = shelved.chapter?.let(::brief) ?: return tag
    return if (tag.isNotEmpty() && chapter.length + tag.length <= 17) "$chapter · $tag" else chapter
}

/** [even]: a short name takes the room of [lines] too, so the lines under names beside each other are at the same height. */
@Composable
private fun Name(text: String, lines: Int, modifier: Modifier = Modifier, size: TextUnit = 13.5.sp, color: Color = MugiGlass.ink, center: Boolean = false, even: Boolean = false) = Text(
    text, color = color, fontSize = size, lineHeight = size * 1.24f, fontWeight = FontWeight.Bold, maxLines = lines, minLines = if (even) lines else 1, overflow = TextOverflow.Ellipsis,
    textAlign = if (center) TextAlign.Center else null, modifier = modifier,
)

@Composable
private fun Under(text: String, modifier: Modifier = Modifier, color: Color = MugiGlass.soft, center: Boolean = false) = Text(
    text, color = color, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    textAlign = if (center) TextAlign.Center else null, modifier = modifier,
)

/** A cover's name and the line under it. */
@Composable
private fun Said(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, center: Boolean = false, size: TextUnit = 13.5.sp) {
    val book = live(shelved.manga)
    Column(modifier) {
        Name(actions.titleOf(book), 2, Modifier.fillMaxWidth(), size, center = center, even = true)
        Under(under(shelved, book, novel), Modifier.fillMaxWidth().padding(top = 2.dp), center = center)
    }
}

/** What a big card says. */
@Composable
private fun About(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    val from = actions.sourceOf?.invoke(book.source)
    val small = shelved.why ?: from?.name
    Column(modifier) {
        if (small != null) MugiQuiet(small)
        Name(actions.titleOf(book), 2, Modifier.padding(top = 2.dp), 18.sp)
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 5.dp)) {
            when {
                told.story != null -> Text(told.story, color = MugiGlass.ink.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis)
                told.waiting -> MugiWaiting(0.95f, 0.88f, 0.6f)
            }
        }
        MugiTagMarks(mugiGenresOf(book, told).take(2), Modifier.padding(top = 7.dp))
        // one short line, so the story keeps its room
        val score = told.facts?.score
        if (score != null) Text(mugiRating(score), color = MugiGlass.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        else shelved.chapter?.let(::brief)?.let { MugiQuiet(it, Modifier.padding(top = 6.dp), 13.5f) }
    }
}

// ---- covers ----

/** Rows of covers, in the look you picked. */
@Composable
internal fun MugiStyledCovers(style: MugiStyle, feed: MugiFeed, novel: Boolean, actions: MugiShelfActions) = when (style) {
    MugiStyle.BOXES, MugiStyle.OPEN, MugiStyle.BANDS -> CoverRow(feed, novel) { b, m -> PlainCover(b, novel, actions, m) }
    MugiStyle.CARDS -> CoverRow(feed, novel, 1.6f) { b, m -> Card(b, novel, actions, m) }
    MugiStyle.ARCHES -> CoverRow(feed, novel) { b, m -> Arch(b, novel, actions, m) }
    MugiStyle.COLLECTOR -> CoverRow(feed, novel, 1.72f) { b, m -> Collected(b, novel, actions, m) }
    MugiStyle.MIRROR -> CoverRow(feed, novel) { b, m -> Reflected(b, novel, actions, m) }
    MugiStyle.POSTERS -> Posters(feed, novel, actions)
    MugiStyle.BOOKS -> Shelf(feed, novel, actions)
    MugiStyle.DEPTH -> Flow(feed, novel, actions, false)
    MugiStyle.TILES -> Groups(feed, novel, 4, TileTall * 2 + 8.dp) { books, m -> TileGroup(books, novel, actions, m) }
    MugiStyle.MIXED -> Groups(feed, novel, 4, 222.dp) { books, m -> Mixed(books, novel, actions, m) }
    MugiStyle.PANELS -> Panels(feed, novel, actions)
}

/** Three whole covers on a phone and the edge of the next one. */
@Composable
private fun CoverRow(feed: MugiFeed, novel: Boolean, tall: Float = 1.8f, card: @Composable (MugiShelfBook, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val books = feed.books?.toList()
    val across = mugiCoversAcross(maxWidth.value)
    val gap = 10.dp
    val one = (maxWidth - Edge - gap * across) / (across + 0.24f)
    if (books == null) {
        Row(Modifier.fillMaxWidth().padding(start = Edge).clipToBounds(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(across) { Box(Modifier.width(one).aspectRatio(1f / tall, matchHeightConstraintsFirst = false)) { Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(CoverRound).background(MugiGlass.line)) } }
        }
        return@BoxWithConstraints
    }
    val row = rememberLazyListState()
    val first by remember { derivedStateOf { row.firstVisibleItemIndex } }
    MugiAsk(books, first, across * 2 + 1, novel)
    MugiMore(feed, first + across, books.size, across)
    LazyRow(
        Modifier.fillMaxWidth(), state = row, userScrollEnabled = !LocalMugiStill.current, contentPadding = PaddingValues(start = Edge, end = Edge, top = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(gap),
        flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
    ) { itemsIndexed(books) { _, b -> card(b, Modifier.width(one)) } }
}

@Composable
private fun PlainCover(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    Column(modifier.clip(CoverRound).mugiOpens(book, actions)) {
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.69f))
        Said(shelved, novel, actions, Modifier.padding(top = 7.dp, start = 2.dp))
    }
}

@Composable
private fun Card(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    Column(modifier.raised(CardRound).mugiOpens(book, actions).padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 9.dp)) {
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.69f), shape = RoundedCornerShape(13.dp))
        Said(shelved, novel, actions, Modifier.padding(top = 7.dp, start = 3.dp), size = 12.8.sp)
    }
}

@Composable
private fun Arch(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    BoxWithConstraints(modifier) {
        val r = maxWidth / 2
        val shape = RoundedCornerShape(topStart = r, topEnd = r, bottomEnd = 13.dp, bottomStart = 13.dp)
        Column(Modifier.fillMaxWidth().clip(shape).mugiOpens(book, actions)) {
            MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.71f).border(3.dp, if (MugiGlass.light) Color(0xFFFFFDF9) else Color(0x8CFFFFFF), shape), shape = shape, badgeAt = Alignment.BottomCenter, look = Alignment.TopCenter)
            Said(shelved, novel, actions, Modifier.padding(top = 7.dp), center = true)
        }
    }
}

@Composable
private fun Collected(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val score = MugiBookFacts.of(book.title, novel)?.score
    val tag = mugiTagLine(book, novel).substringBefore(" · ")
    Column(modifier.mugiCollector(15.dp).mugiOpens(book, actions).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 7.dp)) {
        Name(actions.titleOf(book), 1, Modifier.padding(start = 2.dp, end = 2.dp, bottom = 5.dp), 12.sp, FoilInk)
        val r = RoundedCornerShape(9.dp)
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.74f).border(2.dp, Color(0x8CFFFFFF), r), shape = r)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(19.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val left = tag.ifEmpty { shelved.chapter?.let(::brief).orEmpty() }
            if (left.isNotEmpty()) {
                Box(Modifier.weight(1f, fill = false).fillMaxHeight().clip(CircleShape).background(Color(0x2E3A2813)).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                    Text(left, color = FoilInk, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (score != null) {
                Spacer(Modifier.weight(0.01f))
                Text("★ $score", color = FoilInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Reflected(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val round = RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp, bottomEnd = 3.dp, bottomStart = 3.dp)
    Column(modifier.clip(round).mugiOpens(book, actions)) {
        MugiCoverArt(book, Modifier.fillMaxWidth().aspectRatio(0.72f), shape = round)
        Mirrored(book, Modifier.fillMaxWidth().height(26.dp), 0.72f)
        Said(shelved, novel, actions, Modifier.padding(top = 3.dp, start = 2.dp))
    }
}

/** The picture fades to dark at its end, so white words can be read on any cover. */
@Composable
private fun BoxScope.Shade(from: Float) = Box(Modifier.matchParentSize().background(Brush.verticalGradient(from to Color.Transparent, from + (1f - from) * 0.72f to Color(0xD9000000), 1f to Color(0xE6000000))))

@Composable
private fun Poster(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, lines: Int = 2) {
    val book = live(shelved.manga)
    Box(modifier.clip(PosterRound).mugiOpens(book, actions)) {
        MugiCoverArt(book, Modifier.fillMaxSize(), shape = PosterRound, badgeAt = Alignment.TopStart)
        Shade(0.4f)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 10.dp, bottom = 11.dp)) {
            Name(actions.titleOf(book), lines, size = 15.sp, color = Color.White)
            Under(under(shelved, book, novel), Modifier.padding(top = 2.dp), PosterSoft)
        }
    }
}

@Composable
private fun Posters(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val wide = minOf(176.dp, (maxWidth - Edge - 20.dp) / 2.14f)
    val tall = wide * 1.32f
    val books = feed.books?.toList()
    if (books == null) {
        Row(Modifier.fillMaxWidth().clipToBounds().padding(start = Edge), horizontalArrangement = Arrangement.spacedBy(10.dp)) { repeat(2) { Box(Modifier.size(wide, tall).clip(PosterRound).background(MugiGlass.line)) } }
        return@BoxWithConstraints
    }
    val row = rememberLazyListState()
    val first by remember { derivedStateOf { row.firstVisibleItemIndex } }
    MugiAsk(books, first, 6, novel)
    MugiMore(feed, first + 2, books.size, 3)
    LazyRow(
        Modifier.fillMaxWidth(), state = row, userScrollEnabled = !LocalMugiStill.current, contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(10.dp),
        flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
    ) { itemsIndexed(books) { _, b -> Poster(b, novel, actions, Modifier.size(wide, tall)) } }
}

/** Groups of a few books that make one picture together, and the edge of the next one. */
@Composable
private fun Groups(feed: MugiFeed, novel: Boolean, many: Int, tall: Dp, group: @Composable (List<MugiShelfBook>, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val books = feed.books?.toList()
    if (books == null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Edge).height(tall).clip(CardRound).background(MugiGlass.line))
        return@BoxWithConstraints
    }
    val parts = books.chunked(many)
    val beside = if (maxWidth >= 600.dp) 2 else 1
    val wide = if (parts.size <= beside) (maxWidth - Edge * 2 - 10.dp * (beside - 1)) / beside else (maxWidth - Edge - Peek - 10.dp * beside) / beside
    val pager = rememberPagerState { parts.size }
    MugiAsk(books, pager.currentPage * many, many * (beside + 1), novel)
    MugiMore(feed, pager.currentPage + beside - 1, parts.size)
    HorizontalPager(pager, Modifier.fillMaxWidth(), userScrollEnabled = !LocalMugiStill.current, contentPadding = PaddingValues(horizontal = Edge), pageSize = PageSize.Fixed(wide), pageSpacing = 10.dp, beyondViewportPageCount = 1, verticalAlignment = Alignment.Top, key = { it }) { n ->
        group(parts.getOrNull(n).orEmpty(), Modifier.fillMaxWidth().padding(vertical = 2.dp))
    }
}

private val TileTall = 94.dp

@Composable
private fun TileGroup(books: List<MugiShelfBook>, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    books.chunked(2).forEach { two ->
        Row(Modifier.fillMaxWidth().height(TileTall), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            two.forEach { Tile(it, novel, actions, Modifier.weight(1f).fillMaxHeight()) }
            if (two.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tile(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, art: Dp = 56.dp, lines: Int = 3) {
    val book = live(shelved.manga)
    Row(modifier.raised(RoundedCornerShape(15.dp)).mugiOpens(book, actions).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        MugiCoverArt(book, Modifier.width(art).fillMaxHeight(), badge = false, shape = RoundedCornerShape(10.dp))
        Column(Modifier.weight(1f).padding(start = 9.dp, end = 2.dp)) {
            Name(actions.titleOf(book), lines, size = 13.sp)
            under(shelved, book, novel).takeIf { it.isNotEmpty() }?.let { Under(it, Modifier.padding(top = 2.dp)) }
        }
    }
}

/** Big and small: one large cover with its name on it, and three more beside it. */
@Composable
private fun Mixed(books: List<MugiShelfBook>, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) = Row(modifier.height(222.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val main = books.firstOrNull() ?: return@Row
    Poster(main, novel, actions, Modifier.weight(0.74f).fillMaxHeight(), 3)
    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        books.drop(1).take(3).forEach { Tile(it, novel, actions, Modifier.weight(1f).fillMaxWidth(), 42.dp, 2) }
        repeat((4 - books.size).coerceIn(0, 3)) { Spacer(Modifier.weight(1f)) }
    }
}

/** A strip of a manga page. */
@Composable
private fun Panels(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions) {
    val tall = 196.dp
    val lean = 23.dp
    val gap = 4.dp
    val books = feed.books?.toList()
    if (books == null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Edge).height(tall).clip(CardRound).background(MugiGlass.line))
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = mugiCoversAcross(maxWidth.value)
        val parts = books.chunked(across)
        val wide = if (parts.size < 2) maxWidth - Edge * 2 else maxWidth - Edge - Peek - 10.dp
        val one = (wide - gap * (across - 1)) / across
        val pager = rememberPagerState { parts.size }
        MugiAsk(books, pager.currentPage * across, across * 2, novel)
        MugiMore(feed, pager.currentPage, parts.size)
        HorizontalPager(pager, Modifier.fillMaxWidth(), userScrollEnabled = !LocalMugiStill.current, contentPadding = PaddingValues(horizontal = Edge), pageSize = PageSize.Fixed(wide), pageSpacing = 10.dp, beyondViewportPageCount = 1, verticalAlignment = Alignment.Top, key = { it }) { n ->
            val part = parts.getOrNull(n).orEmpty()
            Box(Modifier.width((one + gap) * part.size - gap).height(tall).clip(RoundedCornerShape(14.dp))) {
                part.forEachIndexed { i, shelved ->
                    val book = live(shelved.manga)
                    val left = i > 0
                    val right = i < part.lastIndex
                    val shape = MugiLean(left, right, lean, 2.dp)
                    // a slanted side goes half its lean over the straight line between two books
                    val from = (one + gap) * i - if (left) lean / 2 else 0.dp
                    val to = (one + gap) * i + one + if (right) lean / 2 else 0.dp
                    Box(Modifier.offset(x = from).width(to - from).fillMaxHeight().clip(shape).mugiOpens(book, actions)) {
                        MugiCoverArt(book, Modifier.fillMaxSize(), shape = shape, badgeAt = Alignment.TopCenter, look = androidx.compose.ui.BiasAlignment(0f, -0.6f))
                        Shade(0.5f)
                        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = if (right) lean else 9.dp, bottom = 10.dp)) {
                            Name(actions.titleOf(book), 2, size = 13.5.sp, color = Color.White)
                            Under(under(shelved, book, novel), Modifier.padding(top = 1.dp), PosterSoft)
                        }
                    }
                }
            }
        }
    }
}

// ---- the shelf ----

/** A ledge in the theme's own color; the books slide over it. */
private fun Modifier.ledge(): Modifier = drawBehind {
    val front = 11.dp.toPx()
    val top = size.height - front
    val inset = size.width * 0.035f
    val board = Path().apply { moveTo(inset, 0f); lineTo(size.width - inset, 0f); lineTo(size.width, top); lineTo(0f, top); close() }
    val face = androidx.compose.ui.geometry.RoundRect(0f, top, size.width, size.height, bottomLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()), bottomRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
    // the shadow under it
    drawRect(Brush.verticalGradient(listOf(Color(if (MugiGlass.light) 0x2E3A2813 else 0x66000000), Color.Transparent), startY = size.height, endY = size.height + 11.dp.toPx()), topLeft = Offset(5.dp.toPx(), size.height), size = Size(size.width - 10.dp.toPx(), 11.dp.toPx()))
    if (MugiGlass.light) {
        val base = MugiGlass.base
        drawPath(board, Brush.verticalGradient(listOf(lerp(Color.White, base, 0.62f), lerp(Color.White, base, 0.14f)), startY = 0f, endY = top))
        drawPath(Path().apply { addRoundRect(face) }, Brush.verticalGradient(listOf(Color.White, lerp(Color.White, base, 0.95f)), startY = top, endY = size.height))
    } else {
        drawPath(board, Brush.verticalGradient(listOf(Color(0x26FFFFFF), Color(0x52FFFFFF)), startY = 0f, endY = top))
        drawPath(Path().apply { addRoundRect(face) }, Brush.verticalGradient(listOf(Color(0x99FFFFFF), Color(0x33FFFFFF)), startY = top, endY = size.height))
    }
}

/** Real books (owner's pick, Jan 1: the light shelf): whole books side by side, and their names under the shelf. */
@Composable
private fun Shelf(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val across = mugiCoversAcross(maxWidth.value).let { if (it > 3) it - 1 else it }
    val cell = (maxWidth - 16.dp) / across
    val wide = minOf(cell - 16.dp, 130.dp)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tall = remember(wide, density) { with(density) { MugiBookShape(wide.toPx()).tall.toDp() } }
    val books = feed.books?.toList()
    Box(Modifier.padding(top = 4.dp + tall - 15.dp, start = 8.dp, end = 8.dp).fillMaxWidth().height(41.dp).ledge())
    if (books == null) {
        Spacer(Modifier.height(tall + 76.dp))
        return@BoxWithConstraints
    }
    val parts = books.chunked(across)
    val pager = rememberPagerState { parts.size }
    MugiAsk(books, pager.currentPage * across, across * 2, novel)
    MugiMore(feed, pager.currentPage, parts.size)
    HorizontalPager(pager, Modifier.fillMaxWidth(), userScrollEnabled = !LocalMugiStill.current, contentPadding = PaddingValues(horizontal = 8.dp), pageSpacing = 16.dp, beyondViewportPageCount = 1, verticalAlignment = Alignment.Top, key = { it }) { n ->
        val part = parts.getOrNull(n).orEmpty()
        Row(Modifier.fillMaxWidth()) {
            part.forEach { shelved ->
                val book = live(shelved.manga)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).mugiOpens(book, actions), horizontalAlignment = Alignment.CenterHorizontally) {
                    RealBook(book, actions.titleOf(book), wide, Modifier.padding(top = 4.dp))
                    Said(shelved, novel, actions, Modifier.padding(top = 38.dp, start = 5.dp, end = 5.dp), center = true)
                }
            }
            repeat(across - part.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// ---- 3D ----

/** Pure (tested): how far from the middle a cover of the 3D row stands, for a front cover that is 144 wide. */
internal fun mugiFlowAt(away: Float): Float {
    val far = abs(away)
    val x = if (far <= 1f) far * 92f else 92f + (far - 1f) * 58f
    return if (away < 0) -x else x
}

/** One big cover in front, two behind it on each side, all on a shining floor; only the one in front has its name. */
@Composable
private fun Flow(feed: MugiFeed, novel: Boolean, actions: MugiShelfActions, big: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val books = feed.books?.toList()
    val wide = minOf(maxWidth / 2.8f, if (big) 168.dp else 150.dp)
    val tall = wide / 0.69f
    val floor = 34.dp
    if (books == null) {
        Box(Modifier.fillMaxWidth().height(tall + floor + 46.dp), contentAlignment = Alignment.TopCenter) { Box(Modifier.size(wide, tall).clip(RoundedCornerShape(12.dp)).background(MugiGlass.line)) }
        return@BoxWithConstraints
    }
    if (books.isEmpty()) return@BoxWithConstraints
    val unit = wide.value / 144f
    val edge = ((maxWidth - wide * 0.64f) / 2).coerceAtLeast(0.dp)
    // a wide screen has room for more of them
    val beside = (1 + ((maxWidth.value / 2 / unit - 130f) / 58f).toInt()).coerceIn(2, 7)
    val pager = rememberPagerState(if (books.size >= 5) 2 else 0) { books.size }
    MugiAsk(books, (pager.currentPage - 2).coerceAtLeast(0), 6, novel)
    MugiMore(feed, pager.currentPage, books.size, 4)
    if (big) InFront(books.getOrNull(pager.currentPage))
    val scope = rememberCoroutineScope()
    val now by rememberUpdatedState(books)
    val front = live(books[pager.currentPage.coerceIn(0, books.lastIndex)].manga)
    val open = rememberUpdatedState(actions)
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(tall + floor + 8.dp).clipToBounds()
                .semantics { role = Role.Button; contentDescription = actions.titleOf(front); onClick { open.value.onOpen(front); true } }
                .pointerInput(Unit) {
                    // which cover was tapped: the one in front opens, one behind it comes to the front
                    fun hit(x: Float): Int {
                        val off = (x - size.width / 2) / density / unit
                        val far = abs(off)
                        val step = if (far <= 72f) 0 else 1 + ((far - 134f).coerceAtLeast(-1f) / 58f + 1f).toInt().coerceAtLeast(0)
                        return pager.currentPage + if (off < 0) -step else step
                    }
                    detectTapGestures(
                        onLongPress = { p -> if (hit(p.x) == pager.currentPage) now.getOrNull(pager.currentPage)?.let { b -> open.value.onHold?.invoke(b.manga) } },
                    ) { p ->
                        val n = hit(p.x)
                        if (n == pager.currentPage) now.getOrNull(n)?.let { open.value.onOpen(it.manga) } else if (n in now.indices) scope.launch { pager.animateScrollToPage(n) }
                    }
                },
        ) {
            ((pager.currentPage - beside - 1).coerceAtLeast(0)..(pager.currentPage + beside + 1).coerceAtMost(books.lastIndex)).forEach { n ->
                key(n) {
                    val book = live(books[n].manga)
                    val round = RoundedCornerShape(11.dp)
                    Column(
                        Modifier.align(Alignment.TopCenter).padding(top = 8.dp).zIndex(-abs(n - pager.currentPage).toFloat()).width(wide).graphicsLayer {
                            val away = n - pager.currentPage - pager.currentPageOffsetFraction
                            val deep = abs(away)
                            translationX = mugiFlowAt(away) * unit * density
                            transformOrigin = TransformOrigin(0.5f, 0.5f * tall.toPx() / size.height)
                            cameraDistance = 16f
                            rotationY = -away.coerceIn(-1f, 1f) * 48f
                            val s = if (deep <= 1f) 1f - 0.13f * deep else (0.87f - 0.09f * (deep - 1f)).coerceAtLeast(0.5f)
                            scaleX = s
                            scaleY = s
                            alpha = (beside + 1f - deep).coerceIn(0f, 1f)
                        },
                    ) {
                        Box(Modifier.size(wide, tall).shadow(7.dp, round).clip(round)) {
                            MugiCoverArt(book, Modifier.fillMaxSize(), badge = n == pager.currentPage, shape = round)
                            // the ones behind stand in the shade
                            val dark by animateFloatAsState(if (n == pager.currentPage) 0f else 0.3f, label = "shade")
                            Box(Modifier.matchParentSize().drawBehind { drawRect(Color(0xFF1A0F06).copy(alpha = dark)) })
                            if (n == pager.currentPage) Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0x30FFFFFF), Color.Transparent), end = Offset(260f, 420f))).border(1.dp, Color(0x59FFFFFF), round))
                        }
                        Mirrored(book, Modifier.fillMaxWidth().height(floor), 0.69f, 0.34f)
                    }
                }
            }
            // only for the swipe: the covers above follow it
            HorizontalPager(
                pager, Modifier.matchParentSize().zIndex(1f), userScrollEnabled = !LocalMugiStill.current, contentPadding = PaddingValues(horizontal = edge), pageSize = PageSize.Fixed(wide * 0.64f), key = { it },
                flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(pager, androidx.compose.foundation.pager.PagerSnapDistance.atMost(4)),
            ) { Box(Modifier.fillMaxSize()) }
        }
        val shelved = books.getOrNull(pager.currentPage) ?: return@Column
        Name(actions.titleOf(front), 1, Modifier.fillMaxWidth().padding(horizontal = 24.dp), 16.sp, center = true)
        Under(under(shelved, front, novel), Modifier.fillMaxWidth().padding(top = 2.dp), center = true)
    }
}

// ---- big cards ----

private val BigTall = 166.dp

/** One book with its story, in the look you picked. They lie on the row's own card, so there's no second card around them. */
@Composable
internal fun MugiStyledBig(style: MugiStyle, feed: MugiFeed, novel: Boolean, actions: MugiShelfActions) = when (style) {
    MugiStyle.DEPTH -> Flow(feed, novel, actions, true)
    MugiStyle.POSTERS -> BigPages(feed, novel, 213.dp) { b, m -> WidePoster(b, novel, actions, m) }
    MugiStyle.PANELS -> BigPages(feed, novel, 199.dp) { b, m -> BigPanels(b, novel, actions, m) }
    MugiStyle.BOOKS -> BigPages(feed, novel, 176.dp) { b, m -> Beside(b, novel, actions, m) { RealBook(it, actions.titleOf(it), 112.dp) } }
    MugiStyle.ARCHES -> BigPages(feed, novel, BigTall) { b, m -> Beside(b, novel, actions, m) { MugiCoverArt(it, Modifier.fillMaxHeight().aspectRatio(0.7f).border(3.dp, if (MugiGlass.light) Color(0xFFFFFDF9) else Color(0x8CFFFFFF), ArchCover), shape = ArchCover, look = Alignment.TopCenter) } }
    MugiStyle.COLLECTOR -> BigPages(feed, novel, 176.dp) { b, m -> Beside(b, novel, actions, m) { c -> Box(Modifier.fillMaxHeight().aspectRatio(0.7f).mugiCollector(15.dp).padding(6.dp)) { MugiCoverArt(c, Modifier.fillMaxSize(), shape = RoundedCornerShape(9.dp)) } } }
    MugiStyle.MIRROR -> BigPages(feed, novel, BigTall + 28.dp) { b, m ->
        Beside(b, novel, actions, m) {
            Column(Modifier.width(114.dp)) {
                MugiCoverArt(it, Modifier.size(114.dp, 163.dp), shape = RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp, bottomEnd = 3.dp, bottomStart = 3.dp))
                Mirrored(it, Modifier.fillMaxWidth().height(30.dp))
            }
        }
    }
    else -> BigPages(feed, novel, BigTall) { b, m -> Beside(b, novel, actions, m) { MugiCoverArt(it, Modifier.fillMaxHeight().aspectRatio(0.69f)) } }
}

@Composable
private fun Beside(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier, art: @Composable (Manga) -> Unit) {
    val book = live(shelved.manga)
    Row(modifier.clip(CoverRound).mugiOpens(book, actions), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        art(book)
        About(shelved, novel, actions, Modifier.weight(1f).fillMaxHeight().padding(vertical = 1.dp))
    }
}

@Composable
private fun WidePoster(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val told = told(book, novel)
    Box(modifier.clip(PosterRound).mugiOpens(book, actions)) {
        MugiCoverArt(book, Modifier.fillMaxSize(), shape = PosterRound, badgeAt = Alignment.TopStart, look = androidx.compose.ui.BiasAlignment(0f, -0.55f))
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
        Box(Modifier.matchParentSize().border(1.dp, Color(0x55FFFFFF), PosterRound))
    }
}


/** The book in front gives the page its colors, as the big cards always did. */
@Composable
private fun InFront(book: MugiShelfBook?) {
    val own = LocalMugiOwnColors.current
    LaunchedEffect(book?.manga?.id, own) { if (own && book != null) MugiBackdrop.page.value = book.manga.asMangaCover() }
}

/** One big book at a time and the edge of the next one (two on a wide screen). */
@Composable
private fun BigPages(feed: MugiFeed, novel: Boolean, tall: Dp, page: @Composable (MugiShelfBook, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val books = feed.books?.toList()
    if (books == null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Edge).height(tall).clip(CardRound).background(MugiGlass.line))
        return@BoxWithConstraints
    }
    val pager = rememberPagerState { books.size }
    val beside = if (maxWidth >= 600.dp) 2 else 1
    val wide = if (books.size <= beside) (maxWidth - Edge * 2 - 14.dp * (beside - 1)) / beside else (maxWidth - Edge - Peek - 14.dp * beside) / beside
    val at = if (!pager.canScrollForward && pager.canScrollBackward) books.lastIndex else pager.currentPage
    MugiAsk(books, pager.currentPage, 4, novel)
    MugiMore(feed, at, books.size, 3)
    InFront(books.getOrNull(pager.currentPage))
    HorizontalPager(pager, Modifier.fillMaxWidth(), userScrollEnabled = !LocalMugiStill.current, contentPadding = PaddingValues(horizontal = Edge), pageSize = PageSize.Fixed(wide), pageSpacing = 14.dp, beyondViewportPageCount = 1, key = { it }) { n ->
        books.getOrNull(n)?.let { page(it, Modifier.fillMaxWidth().height(tall)) }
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
        }
        Box(Modifier.offset(x = cut - lean + 5.dp).width(maxWidth - cut + lean - 5.dp).fillMaxHeight().raised(second).mugiOpens(book, actions)) {
            About(shelved, novel, actions, Modifier.fillMaxSize().padding(start = lean + 5.dp, end = 11.dp, top = 11.dp, bottom = 12.dp))
        }
    }
}

