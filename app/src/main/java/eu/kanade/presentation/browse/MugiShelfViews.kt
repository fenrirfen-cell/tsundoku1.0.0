package eu.kanade.presentation.browse

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.transformations
import eu.kanade.presentation.browse.components.InLibraryBadge
import eu.kanade.presentation.browse.components.MugiCoverStrip
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.browse.components.mugiHasMark
import eu.kanade.presentation.browse.components.mugiShownFavorite
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.components.rememberCoverTint
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.model.Source
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val Ink = Color(0xFFF5F6F8)
private val Soft = Color(0xFFB4B5BA)
private val Empty = Color(0x14FFFFFF)
private val Side = 16.dp
private val Gap = 10.dp
private val CoverShape = RoundedCornerShape(14.dp)

/** What the rows need from the page they're on. */
internal class MugiShelfActions(
    val onOpen: (Manga) -> Unit,
    /** Holding a book; null = nothing happens. */
    val onHold: ((Manga) -> Unit)? = null,
    val titleOf: (Manga) -> String = { it.title },
    /** Home: which source a book is from is said on it. */
    val sourceOf: ((Long) -> Source?)? = null,
)

/** The book as it is now: saved or taken off your Library on its page, and the mark here follows. */
@Composable
internal fun live(book: Manga): Manga {
    val now by produceState(book, book.id) {
        runCatching { Injekt.get<GetManga>().subscribe(book.url, book.source).collect { if (it != null) value = it } }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }
    return now
}

internal fun marked(book: Manga) = if (book.source == MugiAniList.ID) MugiAniList.book(book)?.let { MugiAniList.mine(it) } != null else mugiShownFavorite(book.id, book.favorite)

/** The name of a row, and on the right one button that opens it all. On Home that button says where the row is from (owner, Dec 29). */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun MugiShelfTitle(name: String, onAll: (() -> Unit)?, line: String? = null, icon: (@Composable () -> Unit)? = null, onHold: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp)
            .then(
                if (onHold != null) Modifier.combinedClickable(role = Role.Button, onClickLabel = "See all", onLongClickLabel = "Change this row", onLongClick = onHold) { onAll?.invoke() }
                else if (onAll != null) Modifier.clickable(role = Role.Button, onClickLabel = "See all", onClick = onAll) else Modifier,
            )
            .heightIn(min = 52.dp).padding(start = Side + 1.dp, end = Side),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name, color = Ink, fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (line != null || onAll != null) {
            Row(
                Modifier.padding(start = 10.dp).heightIn(min = 32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    .padding(start = if (icon != null) 7.dp else 12.dp, end = if (onAll != null) 6.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Box(Modifier.padding(end = 6.dp).size(18.dp).clip(RoundedCornerShape(5.dp))) { icon() }
                Text(line ?: "All", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
                if (onAll != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiScreenColors.Accent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** One row of a page in its own look. */
@Composable
internal fun MugiShelfRow(
    shelf: MugiShelf, novel: Boolean, actions: MugiShelfActions, line: String? = null, icon: (@Composable () -> Unit)? = null,
    onHoldTitle: (() -> Unit)? = null, edit: MugiRowEdit? = null, like: tachiyomi.domain.manga.model.MangaCover? = null, onAll: () -> Unit,
) {
    if (LocalMugiGlass.current) return MugiGlassShelfRow(shelf, novel, actions, line, icon, onHoldTitle, edit, like, onAll = onAll)
    Column(Modifier.fillMaxWidth()) {
        MugiShelfTitle(shelf.name, onAll.takeIf { shelf.more && shelf.books != null }, line, icon, onHoldTitle)
        when (shelf.look) {
            Look.BIG -> BigCards(shelf.books, novel, actions)
            Look.LIST -> SlidingList(shelf.books, novel, actions, onAll.takeIf { shelf.more })
            else -> Covers(shelf.books, novel, actions)
        }
    }
}

// ---- list, four at a time ----

private const val AtOnce = 4
private const val MostPages = 4
private const val SLIDE_TIP = "shelf_slide"

/**
 * A panel of four books, the first one big, and you slide sideways for the next four (owner, Dec 29; the whole panel
 * moves, and nothing peeks in until you slide).
 * After four pages one more that opens the whole list. On a wide screen two columns stand side by side.
 */
@Composable
private fun SlidingList(books: List<MugiShelfBook>?, novel: Boolean, actions: MugiShelfActions, onAll: (() -> Unit)?) {
    if (books == null) {
        WaitingPanel()
        return
    }
    if (books.isEmpty()) return
    LaunchedEffect(books, novel) { MugiBookFacts.ask(books.take(AtOnce * MostPages).map { it.manga.title }, novel) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 600.dp) 2 else 1
        val parts = remember(books, columns) { books.take(AtOnce * MostPages).chunked(AtOnce * columns) }
        val end = onAll != null && books.size > AtOnce * columns
        val count = parts.size + if (end) 1 else 0
        val pager = androidx.compose.foundation.pager.rememberPagerState { count }
        val density = androidx.compose.ui.platform.LocalDensity.current
        // the first time only: a small move, so you know it slides
        LaunchedEffect(count) {
            if (count > 1 && !MugiTips.seen(SLIDE_TIP) && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                kotlinx.coroutines.delay(1_200)
                if (pager.currentPage == 0 && !pager.isScrollInProgress) {
                    val far = with(density) { 56.dp.toPx() }
                    pager.animateScrollBy(far, androidx.compose.animation.core.tween(380))
                    pager.animateScrollBy(-far, androidx.compose.animation.core.tween(420))
                }
                MugiTips.done(SLIDE_TIP)
            }
        }
        Column {
            androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, beyondViewportPageCount = 1, key = { it }) { n ->
                val part = parts.getOrNull(n)
                if (part == null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = Side).height(PanelHeight), contentAlignment = Alignment.Center) { Everything(books, onAll ?: {}) }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = Side), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        part.chunked(AtOnce).let { c -> c + List(columns - c.size) { emptyList() } }.forEach { col ->
                            if (col.isEmpty()) Spacer(Modifier.weight(1f)) else Panel(Modifier.weight(1f)) { PanelBooks(col, novel, actions) }
                        }
                    }
                }
            }
            if (count > 1) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).semantics { contentDescription = "Page ${pager.currentPage + 1} of $count" }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    repeat(count) { i ->
                        val on = i == pager.currentPage
                        val w by androidx.compose.animation.core.animateDpAsState(if (on) 16.dp else 6.dp, label = "dot")
                        Box(Modifier.padding(horizontal = 3.dp).size(w, 6.dp).clip(CircleShape).background(if (on) MugiScreenColors.Accent else Color.White.copy(alpha = 0.24f)))
                    }
                }
            }
        }
    }
}

private val PanelShape = RoundedCornerShape(20.dp)
private val LeadHeight = 157.dp
/** Wide enough for "On a break". */
private val LineCover = 66.dp
private val LineShape = RoundedCornerShape(10.dp)
private val PanelHeight = LeadHeight + (LineCover / 0.7f + 12.dp) * (AtOnce - 1) + 7.dp


@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    Column(modifier.clip(PanelShape).background(PanelColor).border(1.dp, Color.White.copy(alpha = 0.09f), PanelShape), content = content)

private val PanelColor = Color(0xFF151517)

@Composable
private fun PanelBooks(books: List<MugiShelfBook>, novel: Boolean, actions: MugiShelfActions) {
    Lead(books.first(), novel, actions)
    books.drop(1).forEach { PanelLine(it, novel, actions) }
    if (books.size > 1) Spacer(Modifier.height(7.dp))
}

@Composable
private fun WaitingPanel() {
    Panel(Modifier.fillMaxWidth().padding(horizontal = Side)) {
        Row(Modifier.fillMaxWidth().height(LeadHeight).padding(14.dp)) {
            Box(Modifier.fillMaxHeight().aspectRatio(0.7f).clip(CoverShape).background(Empty))
            Column(Modifier.weight(1f).padding(start = 14.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(0.7f to 14, 0.4f to 9, 0.95f to 9, 0.8f to 9).forEach { (w, h) -> Box(Modifier.fillMaxWidth(w).height(h.dp).clip(CircleShape).background(Empty)) }
            }
        }
        repeat(AtOnce - 1) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(LineCover).aspectRatio(0.7f).clip(LineShape).background(Empty))
                Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.fillMaxWidth(0.6f).height(11.dp).clip(CircleShape).background(Empty))
                    Box(Modifier.fillMaxWidth(0.35f).height(9.dp).clip(CircleShape).background(Empty))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
    }
}

/** What's known about a book: from the book itself, AniList, and its own page when both say nothing. */
internal class Told(val author: String?, val story: String?, val facts: MugiBookFacts.Facts?, val state: String?, val waiting: Boolean)

@Composable
internal fun told(book: Manga, novel: Boolean): Told {
    // few novels are on AniList, so their own page doesn't wait for it
    val ask = book.description.isNullOrBlank() && (novel || !MugiBookFacts.waiting(book.title, novel)) && MugiBookFacts.of(book.title, novel)?.story == null
    LaunchedEffect(book.id, ask) { if (ask) MugiBookFacts.readOwn(book) }
    val facts = MugiBookFacts.of(book.title, novel).let { a -> MugiBookFacts.ownOf(book)?.let { o -> a?.copy(story = (if (novel) o.story ?: a.story else a.story ?: o.story), genres = a.genres.ifEmpty { o.genres }) ?: o } ?: a }
    val state = when (book.status) {
        SManga.ONGOING.toLong() -> "Ongoing"
        SManga.COMPLETED.toLong() -> "Finished"
        SManga.ON_HIATUS.toLong() -> "On hiatus"
        SManga.CANCELLED.toLong() -> "Cancelled"
        else -> facts?.status
    }
    return Told(
        book.author?.takeIf { it.isNotBlank() } ?: facts?.author,
        storyOf(book.description) ?: facts?.story,
        facts, state, (if (novel) false else MugiBookFacts.waiting(book.title, novel)) || (ask && MugiBookFacts.ownWaiting(book)),
    )
}

private val Gold = Color(0xFFF5C45E)

/** The story itself: some sites start with a line of stars, votes and bookmarks (seen on Comix, Dec 29). */
internal fun storyOf(text: String?): String? = text?.trim()?.lines()
    ?.dropWhile { it.isBlank() || it.trim().first() in "★☆⭐✩✪" }?.joinToString(" ") { it.trim() }?.replaceFirst(Counts, "")?.trim()?.takeIf { it.isNotEmpty() }

/** Others start with counts: "Views: 340 Chapters: 51" (seen on Novel Archive, Dec 31). */
private val Counts = Regex("""^(?:(?:total )?(?:views|chapters|words|rating|ratings|votes|likes|bookmarks|followers|readers|favorites|rank)\s*:\s*#?\d[\d.,]*(?:/\d+)?\s?[kmb]?(?![\w])[\s|·•,;–-]*)+""", RegexOption.IGNORE_CASE)

/** "Chapter 120" takes the room the name needs. */
internal fun brief(chapter: String) = chapter.replace(Regex("""^chapter\s+(?=\d)""", RegexOption.IGNORE_CASE), "Ch. ")

@Composable
private fun Score(score: Int, modifier: Modifier = Modifier, size: Float = 12.5f) = Text(
    androidx.compose.ui.text.buildAnnotatedString {
        pushStyle(androidx.compose.ui.text.SpanStyle(color = Gold)); append("★ "); pop(); append("$score%")
    },
    color = Color.White, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = modifier,
)

/** A cover as soft color, for behind a card. */
internal fun mugiSoftCover(context: android.content.Context, cover: tachiyomi.domain.manga.model.MangaCover): coil3.request.ImageRequest =
    coil3.request.ImageRequest.Builder(context).data(cover).size(64).memoryCacheKey("lead-${cover.mangaId}-${cover.url}-${cover.lastModified}").transformations(SoftCover).build()

/** A cover as soft color: made very small, then big again in steps. */
private object SoftCover : coil3.transform.Transformation() {
    override val cacheKey = "mugi-soft-1"
    override suspend fun transform(input: android.graphics.Bitmap, size: coil3.size.Size): android.graphics.Bitmap {
        var now = android.graphics.Bitmap.createScaledBitmap(input, 6, 8, true)
        for (w in intArrayOf(12, 24, 48, 96, 192)) now = android.graphics.Bitmap.createScaledBitmap(now, w, w * 4 / 3, true)
        return now
    }
}

/** The first book of a panel: big, with its story, and its own cover blurred behind it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Lead(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions) {
    val book = live(shelved.manga)
    val cover = book.asMangaCover()
    val tint = rememberCoverTint(cover)
    val told = told(book, novel)
    val from = actions.sourceOf?.invoke(book.source)
    val context = androidx.compose.ui.platform.LocalContext.current
    // blurred once and kept: a live blur is drawn again on every frame while you slide, and older phones can't do it
    val behind = remember(book.id, cover.url, cover.lastModified) {
        coil3.request.ImageRequest.Builder(context).data(cover).size(64).memoryCacheKey("lead-${book.id}-${cover.url}-${cover.lastModified}").transformations(SoftCover).build()
    }
    Box(
        Modifier.fillMaxWidth().background(tint?.bookCardEnd ?: PanelColor)
            .combinedClickable(role = Role.Button, onLongClickLabel = "Add to library".takeIf { actions.onHold != null }, onLongClick = actions.onHold?.let { hold -> { hold(book) } }) { actions.onOpen(book) },
    ) {
        AsyncImage(
            behind, contentDescription = null, contentScale = ContentScale.Crop, alpha = 0.75f,
            modifier = Modifier.matchParentSize(),
        )
        // dark enough for white words on a white cover, and it runs into the panel at the bottom
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x8C0A0A0B), 0.55f to Color(0x9E0A0A0B), 1f to PanelColor)))
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(90.dp).aspectRatio(0.7f).shadow(12.dp, CoverShape).clip(CoverShape).background(Color(0xFF232326))) {
                AsyncImage(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomStart).padding(4.dp)) { InLibraryBadge(enabled = marked(book), mangaId = book.id, book = book) }
            }
            var lines by remember { mutableIntStateOf(1) }
            Column(Modifier.weight(1f).heightIn(min = 128.5.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        actions.titleOf(book), color = Color.White, fontSize = 18.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        onTextLayout = { lines = it.lineCount },
                    )
                    if (from != null) From(from, shelved, Modifier.padding(top = 3.dp)) else told.author?.let { Small(it, Modifier.padding(top = 1.dp), 0.75f) }
                    val genres = book.genre.orEmpty().ifEmpty { told.facts?.genres.orEmpty() }.filter { it.isNotBlank() }.take(3)
                    if (told.story != null) {
                        Text(
                            told.story, color = Color.White.copy(alpha = 0.86f), fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = if (lines > 1) 2 else 3, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                    } else if (told.waiting) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 9.dp)) {
                            listOf(0.95f, 0.7f).forEach { Box(Modifier.fillMaxWidth(it).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) }
                        }
                    } else if (genres.isNotEmpty()) {
                        Small(genres.joinToString(" · "), Modifier.padding(top = 6.dp), 0.85f)
                    }
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val score = told.facts?.score
                    if (shelved.chapter != null) {
                        Text(
                            brief(shelved.chapter), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                        shelved.ago?.let { Small(it, alpha = 0.75f) }
                    } else {
                        if (score != null) Score(score, size = 13f)
                        (told.state ?: shelved.ago)?.let { Small(it, alpha = 0.8f) }
                    }
                }
            }
        }
    }
}

@Composable
private fun From(from: Source, shelved: MugiShelfBook, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SourceIcon(source = from, modifier = Modifier.size(15.dp).clip(RoundedCornerShape(4.dp)))
        Small(from.name + if (shelved.from.size > 1) " +${shelved.from.size - 1}" else "", Modifier.padding(start = 6.dp), 0.75f)
    }
}

/** A small cover with your tag on it. */
@Composable
private fun LineBook(book: Manga) {
    Box(Modifier.width(LineCover).aspectRatio(0.7f).clip(LineShape).background(Empty)) {
        AsyncImage(book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        MugiCoverStrip(marked(book), book)
    }
}

/** The ones under it: a small cover, the name and who made it, and on the right what's new. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PanelLine(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions) {
    val book = live(shelved.manga)
    val facts = MugiBookFacts.of(book.title, novel)
    val from = actions.sourceOf?.invoke(book.source)
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(role = Role.Button, onLongClick = actions.onHold?.let { hold -> { hold(book) } }) { actions.onOpen(book) }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBook(book)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(actions.titleOf(book), color = Ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (from != null) {
                From(from, shelved, Modifier.padding(top = 3.dp))
            } else {
                (book.author?.takeIf { it.isNotBlank() } ?: facts?.author)?.let { Text(it, color = Soft, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
        val second = if (shelved.chapter != null) shelved.ago else facts?.status ?: shelved.ago
        if (shelved.chapter != null || facts?.score != null || second != null) {
            Column(Modifier.padding(start = 10.dp).widthIn(max = 116.dp), horizontalAlignment = Alignment.End) {
                if (shelved.chapter != null) {
                    Text(brief(shelved.chapter), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    facts?.score?.let { Score(it, size = 13f) }
                }
                if (second != null) Text(second, color = Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** The last page. */
@Composable
private fun Everything(books: List<MugiShelfBook>, onAll: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxSize().padding(vertical = 6.dp).clip(shape).background(MugiIslandLook.Surface).border(1.dp, Color.White.copy(alpha = 0.12f), shape).clickable(role = Role.Button, onClick = onAll),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-18).dp)) {
            books.takeLast(4).forEach { b ->
                AsyncImage(
                    b.manga.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(62.dp).aspectRatio(0.7f).clip(RoundedCornerShape(9.dp)).background(Empty).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(9.dp)),
                )
            }
        }
        Text("See everything", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        Text("The full list", color = Soft, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

// ---- big cards ----

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BigCards(books: List<MugiShelfBook>?, novel: Boolean, actions: MugiShelfActions) {
    val shown = remember(books) { books?.take(10) }
    LaunchedEffect(shown, novel) { if (shown != null) MugiBookFacts.ask(shown.map { it.manga.title }, novel) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = minOf(maxWidth * 0.865f, 380.dp)
        if (shown == null) {
            Box(Modifier.padding(horizontal = Side).width(wide).height(BigHeight).clip(RoundedCornerShape(20.dp)).background(Empty))
        } else {
            val row = rememberLazyListState()
            LazyRow(
                state = row, contentPadding = PaddingValues(horizontal = Side), horizontalArrangement = Arrangement.spacedBy(Gap),
                flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
            ) { items(shown, key = { it.manga.id }) { BigCard(it, novel, wide, actions) } }
        }
    }
}

private val BigHeight = 168.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BigCard(shelved: MugiShelfBook, novel: Boolean, wide: Dp, actions: MugiShelfActions) {
    val book = live(shelved.manga)
    val title = actions.titleOf(book)
    val cover = book.asMangaCover()
    val tint = rememberCoverTint(cover)
    val shape = RoundedCornerShape(20.dp)
    val told = told(book, novel)
    val facts = told.facts
    Row(
        Modifier.width(wide).height(BigHeight).clip(shape)
            .background(Brush.linearGradient(listOf(tint?.bookCard ?: MugiIslandLook.Surface, tint?.bookCardEnd ?: MugiIslandLook.Surface)))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .combinedClickable(
                role = Role.Button, onLongClickLabel = "Add to library".takeIf { actions.onHold != null },
                onLongClick = actions.onHold?.let { hold -> { hold(book) } },
            ) { actions.onOpen(book) }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 3.dp, top = 2.dp)) {
            val from = actions.sourceOf?.invoke(book.source)
            if (from != null) From(from, shelved) else told.author?.let { Small(it, alpha = 0.75f) }
            Text(title, color = Color.White, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            val story = told.story
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp)) {
                if (story != null) {
                    Text(story, color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp, lineHeight = 17.sp, overflow = TextOverflow.Ellipsis)
                } else if (told.waiting) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 4.dp)) {
                        listOf(0.95f, 0.88f, 0.6f).forEach { Box(Modifier.fillMaxWidth(it).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) }
                    }
                } else {
                    // no story anywhere: what we do know, never an empty card
                    Column {
                        val genres = book.genre.orEmpty().ifEmpty { facts?.genres.orEmpty() }.filter { it.isNotBlank() }.take(2)
                        if (genres.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                genres.forEach { g ->
                                    Text(
                                        g, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        listOfNotNull(shelved.chapter, shelved.ago).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Small("Newest: $it", Modifier.padding(top = 8.dp), 0.85f) }
                    }
                }
            }
            if (facts?.score != null || told.state != null) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    facts?.score?.let { Score(it) }
                    told.state?.let { Small(it, alpha = 0.85f) }
                }
            }
        }
        Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f))) {
            AsyncImage(cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.BottomStart).padding(4.dp)) { InLibraryBadge(enabled = marked(book), mangaId = book.id, book = book) }
        }
    }
}

@Composable
private fun Small(text: String, modifier: Modifier = Modifier, alpha: Float = 1f) =
    Text(text, color = Color.White.copy(alpha = alpha), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

// ---- list ----

/** A small cover, the name, and what's new about it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiShelfLine(shelved: MugiShelfBook, actions: MugiShelfActions) {
    val book = live(shelved.manga)
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(role = Role.Button, onLongClick = actions.onHold?.let { hold -> { hold(book) } }) { actions.onOpen(book) }
            .heightIn(min = 86.dp).padding(horizontal = Side, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBook(book)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(actions.titleOf(book), color = Ink, fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                val from = actions.sourceOf?.invoke(book.source)
                if (from != null) SourceIcon(source = from, modifier = Modifier.padding(end = 6.dp).size(15.dp).clip(RoundedCornerShape(4.dp)))
                val line = listOfNotNull(from?.name, shelved.chapter, shelved.ago).joinToString(" · ")
                if (line.isNotEmpty()) Text(line, color = Soft, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
        }
    }
}

// ---- covers ----

@Composable
private fun Covers(books: List<MugiShelfBook>?, novel: Boolean, actions: MugiShelfActions) {
    // only where nothing else says something about the book
    LaunchedEffect(books, novel) {
        if (books != null && actions.sourceOf == null) MugiBookFacts.ask(books.take(10).filter { it.chapter == null }.map { it.manga.title }, novel)
    }
    if (books == null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Side), horizontalArrangement = Arrangement.spacedBy(Gap)) {
            repeat(3) { Box(Modifier.weight(1f).aspectRatio(0.7f).clip(CoverShape).background(Empty)) }
        }
        return
    }
    LazyRow(contentPadding = PaddingValues(horizontal = Side), horizontalArrangement = Arrangement.spacedBy(Gap)) {
        items(books.take(24), key = { it.manga.id }) { MugiShelfCover(it, novel, actions, Modifier.width(126.dp)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiShelfCover(shelved: MugiShelfBook, novel: Boolean, actions: MugiShelfActions, modifier: Modifier) {
    val book = live(shelved.manga)
    val from = actions.sourceOf?.invoke(book.source)
    // the rating sits on the cover, where nothing else is said about the book
    val score = if (from == null && shelved.chapter == null && shelved.ago == null) MugiBookFacts.of(book.title, novel)?.score else null
    Column(
        modifier.clip(CoverShape)
            .combinedClickable(role = Role.Button, onLongClick = actions.onHold?.let { hold -> { hold(book) } }) { actions.onOpen(book) },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(CoverShape).background(Empty)) {
            AsyncImage(book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            // your tag has the bottom left corner; the rating or the source then moves to the right
            val corner = if (mugiHasMark(marked(book), book)) Alignment.BottomEnd else Alignment.BottomStart
            if (score != null) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(52.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
                Score(score, Modifier.align(corner).padding(horizontal = 9.dp, vertical = 7.dp))
            }
            if (from != null) {
                Box(Modifier.align(corner).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000)).padding(2.dp)) {
                    SourceIcon(source = from, modifier = Modifier.size(17.dp).clip(RoundedCornerShape(4.dp)))
                }
            }
            Box(Modifier.align(Alignment.BottomStart).padding(5.dp)) { InLibraryBadge(enabled = marked(book), mangaId = book.id, book = book) }
        }
        Text(actions.titleOf(book), color = Ink, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 1.dp, end = 1.dp))
        val line = from?.name ?: listOfNotNull(shelved.chapter?.let(::brief), shelved.ago).joinToString(" · ").ifEmpty { null }
        if (line != null) Text(line, color = Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp, start = 1.dp, bottom = 2.dp))
    }
}

// ---- genres ----

/** Genre buttons with the books of the picked one under them. [idsOf]: the sources that have it. */
@Composable
internal fun MugiGenreShelf(
    name: String, genres: List<String>, picked: String, idsOf: (String) -> List<Long>, novel: Boolean, actions: MugiShelfActions,
    onPick: (String) -> Unit, onAll: () -> Unit,
) {
    val ids = idsOf(picked)
    LaunchedEffect(ids, picked) { MugiShelfFill.genre(ids, picked) }
    val books = MugiShelfFill.genreBooks[MugiShelfFill.genreKey(ids, picked)]
    val accent = MugiScreenColors.Accent
    Column(Modifier.fillMaxWidth()) {
        MugiShelfTitle(name, onAll)
        LazyRow(contentPadding = PaddingValues(horizontal = Side), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(genres, key = { it }) { g ->
                val on = g == picked
                Box(
                    Modifier.heightIn(min = 48.dp).semantics { selected = on }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onPick(g) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.heightIn(min = 34.dp).mugiPick(on, CircleShape, accent, MugiIslandLook.Chip)
                            .then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, CircleShape)).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Text(g, color = if (on) accent else Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        if (books != null && books.isEmpty()) {
            Text("Nothing here right now.", color = Soft, fontSize = 14.sp, modifier = Modifier.padding(horizontal = Side, vertical = 20.dp))
        } else {
            Covers(books, novel, actions)
        }
    }
}
