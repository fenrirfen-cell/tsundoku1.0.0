package eu.kanade.presentation.library.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.History
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.data.library.MugiAltSources
import eu.kanade.tachiyomi.data.library.MugiReadingChoice
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.abs

/** A chapter picked from the chapter list (Resume becomes "Read Ch. X"); kept only on this screen. */
private data class PickedChapter(val chapterId: Long, val number: Double, val name: String)

/**
 * Approved card motion: the whole card turns slightly in 3D as it moves; the next card comes in
 * at the same time. Reduced motion: plain slide.
 */
internal fun Modifier.readingCardMotion(pager: PagerState, page: Int, reduceMotion: Boolean): Modifier =
    graphicsLayer {
        val d = ((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
        val distance = abs(d)
        // approved Signature values: 15° at most, 5.5% smaller, slight fade
        rotationY = if (reduceMotion) 0f else d * 15f
        cameraDistance = 20f * density
        val s = if (reduceMotion) 1f else 1f - distance * .055f
        scaleX = s
        scaleY = s
        alpha = if (reduceMotion) 1f else 1f - distance * .25f
    }

/**
 * MugiVerse Continue Reading (approved design). Heading and History above; whole cards in a pager
 * (neighbours peek; the pager owns the horizontal gesture, so vertical scrolling and taps behave);
 * dots below. Each card: large cover (45% of the card, 2:3, full art) with the bookmark at its lower
 * right, then source (globe icon + chevron), title, Chapter X / Y (chevron), progress, Resume and ⓘ.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiContinueReadingPager(
    entries: List<ContinueEntry>,
    savedBook: (Long) -> LibraryManga?,
    onResumeSaved: (LibraryManga) -> Unit,
    modifier: Modifier = Modifier,
    categoryKey: Long? = null,
    loading: Boolean = false,
    // Modern Library: the heading lives in [MugiContinueUtilityRow] above (always shown, with its tools)
    showHeading: Boolean = true,
    /** Modern (design handoff p.2/p.12): the card's corner "Sources" tab (the quick sources sheet). */
    onQuickSources: (() -> Unit)? = null,
    /**
     * Owner design 39350 (Dec 18): tabs (Continue · Rediscover · New · For You · ⋯) at the top of one glass card
     * that holds the book; the dots go under the card. Null keeps the older layout.
     */
    tabs: (@Composable () -> Unit)? = null,
) {
    val unlocked by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    val viewState by eu.kanade.tachiyomi.vault.Vault.libraryView.collectAsState(initial = eu.kanade.tachiyomi.vault.Vault.currentView())
    val secret = eu.kanade.tachiyomi.vault.Vault.currentView().secret.also { viewState.generation }
    if (entries.isEmpty() && !(unlocked && secret) && tabs == null) {
        // Modern: Rediscover is placed by LibraryContent (shown whenever it has eligible stories)
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val accent = MugiLibraryAccent.of(modern, secret)
    val reduce = remember { mugiReduceMotion(context) }
    val count = entries.size
    val memKey = secret to categoryKey
    val picked = remember { mutableStateMapOf<Long, PickedChapter>() }
    var shelfOpenFor by remember { mutableStateOf<Long?>(null) }
    var chaptersFor by remember { mutableStateOf<ContinueEntry?>(null) }
    var sourcesFor by remember { mutableStateOf<ContinueEntry?>(null) }
    // owner Dec 18 (option 1): the card's source button opens the Sources panel, "This book" on top
    var quickFor by remember { mutableStateOf<ContinueEntry?>(null) }
    val pager = rememberPagerState(initialPage = (MugiModeMemory.carousel[memKey] ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))) { count }
    // a new book read (newest changed) shows first; anything else keeps the card you're on
    val newest = entries.firstOrNull()?.mangaId
    val lastNewest = remember(secret) { mutableStateOf(newest) }
    LaunchedEffect(newest, count) {
        if (count == 0) return@LaunchedEffect
        if (newest != lastNewest.value) {
            lastNewest.value = newest
            pager.scrollToPage(0)
        }
    }
    LaunchedEffect(pager.settledPage, memKey) { MugiModeMemory.carousel[memKey] = pager.settledPage }
    val resume: (ContinueEntry) -> Unit = { e ->
        val pick = picked[e.mangaId]
        when {
            pick != null -> {
                picked.remove(e.mangaId)
                context.startActivity(ReaderActivity.newIntent(context, e.mangaId, pick.chapterId))
            }
            e.saved && savedBook(e.mangaId) != null -> onResumeSaved(savedBook(e.mangaId)!!)
            else -> scope.launch { resumeContinueEntry(context, e) }
        }
    }
    Column(modifier.fillMaxWidth()) {
        // heading and History outside the cards
        if (showHeading) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (secret) "Secret Reading" else "Continue Reading",
                color = if (secret) MugiLibraryAccent.Secret else if (modern) Color(0xFFF5F7FA) else Color(0xFFF4E5C7),
                fontFamily = if (modern) null else eu.kanade.presentation.components.MugiPlayfair,
                fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            // Atlas expansion: Smart Rediscovery for the regular Library only (never in Secret Reading)
            if (!secret && !modern) MugiRediscoverLink(Color(0xFFE2BA72))
            MugiHistoryLink(if (secret) MugiLibraryAccent.Secret else if (modern) Color(0xFF19F4FF) else Color(0xFFE2BA72))
        }
        if (tabs != null && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            MugiContinueFramed(
                entries = entries, secret = secret, accent = accent, pager = pager, tabs = tabs, loading = loading,
                picked = picked, reduce = reduce,
                onResume = resume,
                onChapters = { chaptersFor = it },
                onSources = { quickFor = it },
                onInfo = { e -> navigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(e.mangaId)) },
                pagerEnabled = chaptersFor == null && sourcesFor == null && quickFor == null,
            )
            quickFor?.let { e ->
                val name = remember(e.sourceId) {
                    runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source")
                }
                MugiQuickSources(
                    onDismiss = { quickFor = null },
                    bookSource = name,
                    bookIsNovel = e.isNovel,
                    onSwitchBook = { quickFor = null; sourcesFor = e },
                )
            }
            return@Column
        }
        if (count == 0) {
            Text(
                if (loading) "" else "No private books to continue yet",
                color = if (modern) Color(0xFFB9BEC9) else Color(0xFFC8B48A), fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            return@Column
        }
        // owner Dec 17: several books again (swipe the card; the next one peeks in, dots under it).
        // r720 had one card only; the pager below now serves Modern and Voyage alike.
        androidx.compose.runtime.CompositionLocalProvider(LocalContinueSecret provides secret) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                // Dec 17 (owner chose mockup A, landscape / unfolded): the card keeps its normal size in the middle and the
                // previous / next books peek in, dimmed, at both sides, across the full width like the rails
                val cardMax = 620.dp
                val wide = modern && count > 1 && maxWidth >= 760.dp
                val side = if (wide) ((maxWidth - 24.dp - cardMax) / 2).coerceAtLeast(0.dp) else 0.dp
                HorizontalPager(
                    state = pager,
                    // wide screens: the card stops growing (no stretched panel)
                    modifier = if (wide) Modifier.fillMaxWidth().padding(horizontal = 12.dp) else Modifier.widthIn(max = cardMax).fillMaxWidth(),
                    // Modern: the card keeps nearly its full width (a thin peek of the next book on the right only),
                    // so the title and "Ch. 363 / 660" aren't squeezed (owner Dec 17)
                    contentPadding = when {
                        wide -> PaddingValues(start = side, end = side, top = 6.dp, bottom = 6.dp)
                        modern -> PaddingValues(start = 12.dp, end = if (count > 1) 24.dp else 12.dp, top = 6.dp, bottom = 6.dp)
                        else -> PaddingValues(horizontal = if (count > 1) 22.dp else 12.dp, vertical = 6.dp)
                    },
                    pageSpacing = if (wide) 16.dp else if (modern) 8.dp else 10.dp,
                    // the carousel holds still while the cover or a picker is open
                    userScrollEnabled = shelfOpenFor == null && chaptersFor == null && sourcesFor == null,
                    key = { entries[it].mangaId },
                    // snaps in about 340 ms (no auto-play)
                    flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                        state = pager,
                        snapAnimationSpec = androidx.compose.animation.core.tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    ),
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    val e = entries[page]
                    if (modern) FoldReadingCard(
                        e = e,
                        secret = secret,
                        picked = picked[e.mangaId],
                        onResume = { resume(e) },
                        onChapters = { chaptersFor = e },
                        onSources = { sourcesFor = e },
                        onQuickSources = onQuickSources ?: { sourcesFor = e },
                        modifier = Modifier.readingCardMotion(pager, page, reduce).then(
                            if (wide) {
                                Modifier.graphicsLayer {
                                    // the side books stay dimmed until they slide into the middle
                                    val d = abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                                    alpha = 1f - d * 0.45f
                                }
                            } else {
                                Modifier
                            },
                        ),
                    ) else ReadingCard(
                        e = e,
                        modern = modern,
                        accent = accent,
                        picked = picked[e.mangaId],
                        shelfOpen = shelfOpenFor == e.mangaId,
                        onShelf = { open -> shelfOpenFor = if (open) e.mangaId else null },
                        onResume = { resume(e) },
                        onChapters = { chaptersFor = e },
                        onSources = { sourcesFor = e },
                        onInfo = { navigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(e.mangaId)) },
                        modifier = Modifier.readingCardMotion(pager, page, reduce),
                    )
                }
            }
            // Modern: the dots row keeps its place even for a single book, so categories with one
            // book and with many have the same height (no jump when switching)
            if (count == 1 && modern) Spacer(Modifier.height(26.dp))
            if (count > 1) {
                val visible = minOf(count, 7)
                val start = (pager.currentPage - visible / 2).coerceIn(0, (count - visible).coerceAtLeast(0))
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.Center) {
                    repeat(visible) { k ->
                        val i = k + start
                        val on = i == pager.currentPage
                        Box(
                            Modifier.size(width = if (on) 30.dp else 16.dp, height = 24.dp)
                                .clickable(onClickLabel = "Book ${i + 1} of $count") { scope.launch { pager.animateScrollToPage(i) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(width = if (on) 22.dp else 9.dp, height = 4.dp).clip(CircleShape)
                                    .background(if (on) accent else Color(0x80808080)),
                            )
                        }
                    }
                }
            }
        }
        // Rediscover (approved row) is placed by the Library right under this card, so it stays even
        // when Continue Reading is empty (LibraryContent)
    }
    chaptersFor?.let { e ->
        MugiChapterPicker(
            e = e,
            current = picked[e.mangaId]?.chapterId ?: e.chapterId,
            modern = modern,
            onDismiss = { chaptersFor = null },
            onPick = { c ->
                chaptersFor = null
                // the chapter you were on: back to plain Resume; another: Resume reads it once
                if (c.id == e.chapterId) picked.remove(e.mangaId) else picked[e.mangaId] = PickedChapter(c.id, c.chapterNumber, c.name)
            },
        )
    }
    sourcesFor?.let { e -> MugiSourcePicker(e = e, modern = modern, onDismiss = { sourcesFor = null }) }
}

@Composable
private fun ReadingCard(
    e: ContinueEntry,
    modern: Boolean,
    accent: Color,
    picked: PickedChapter?,
    shelfOpen: Boolean,
    onShelf: (Boolean) -> Unit,
    onResume: () -> Unit,
    onChapters: () -> Unit,
    onSources: () -> Unit,
    onInfo: () -> Unit,
    modifier: Modifier,
) {
    val ink = if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFF38200F).copy(alpha = 0.78f)
    val serif = if (modern) null else eu.kanade.presentation.components.MugiPlayfair
    val sourceName = remember(e.sourceId) {
        runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source")
    }
    val progress = if (e.total > 0) e.read.toFloat() / e.total else 0f
    val chapterNo = MugiReadingChoice.numberLabel(e.chapterNumber)
    val chapterText = when {
        picked != null -> "Selected: ${MugiReadingChoice.numberLabel(picked.number)?.let { "Ch. $it" } ?: picked.name}"
        chapterNo != null && e.total > 0 -> "Chapter $chapterNo / ${e.total}"
        e.total > 0 -> "${e.read} / ${e.total} read"
        else -> "Chapters"
    }
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .fillMaxWidth()
            .then(if (modern) Modifier.clip(shape).background(Color(0xFF15181D)) else Modifier),
    ) {
        if (modern) {
            // adaptive Liquid Glass (shared material): this card's own cached cover, downsampled and
            // blurred, under a tint light enough for its colour to show and dark enough for crisp text;
            // a soft reflection on top and the clear rim. (The Secret card is only ever drawn while the
            // Secret Library is unlocked, where its cover is already on screen.)
            eu.kanade.presentation.components.MugiReadGlass.ArtBackdrop(e.cover, Modifier.matchParentSize())
            Box(
                // frosted material: the shared soft top light (same token as Continue Watching)
                Modifier.matchParentSize().background(eu.kanade.presentation.components.MugiReadGlass.FrostSheen).border(
                    1.dp,
                    if (LocalContinueSecret.current) androidx.compose.ui.graphics.SolidColor(MugiLibraryAccent.Secret.copy(alpha = 0.7f))
                    else eu.kanade.presentation.components.MugiReadGlass.Edge,
                    shape,
                ),
            )
        }
        if (!modern) {
            Image(
                painterResource(eu.kanade.tachiyomi.R.drawable.continue_reading_parchment),
                contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize(),
            )
        }
        // Modern: compact (about a third shorter): a smaller cover, tighter rows; on wide screens (unfolded Fold,
        // tablet) the actions move to the right so the card is one short horizontal band
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        // the compact horizontal band: wide cards, and every card on a wide window (unfolded Fold,
        // tablet, landscape), even with large text or display size
        val windowWide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
        val wide = modern && (maxWidth >= 520.dp || windowWide)
        Row(Modifier.fillMaxWidth().padding(if (modern) 10.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = if (wide) Alignment.CenterVertically else Alignment.Top) {
            // large cover: 45% of the card, full art, hinged on its spine (bookmark lower right)
            MugiHingedCover(
                mangaId = e.mangaId,
                coverData = e.cover,
                open = shelfOpen,
                onOpenChange = onShelf,
                onCoverClick = onResume,
                contentDescription = "${e.title}, resume",
                // capped on wide screens (unfolded Fold, tablet) so the card stays compact and the shelf
                // header below isn't pushed under the island
                modifier = if (modern) Modifier.width(if (wide) 96.dp else 112.dp) else Modifier.weight(45f).widthIn(max = 190.dp),
            )
            Column(if (modern) Modifier.weight(1f) else Modifier.weight(55f)) {
                // source ⌄ (compact; 48 dp to touch)
                Row(
                    Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Change source") { onSources() }
                        .semantics(mergeDescendants = true) { contentDescription = "Source: $sourceName. Change source" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Language, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(sourceName, color = accent, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = accent, modifier = Modifier.padding(start = 2.dp).size(18.dp))
                }
                Text(
                    e.title, color = ink, fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 21.sp,
                    // Modern: always two lines' room, so a short or long title never changes the card height
                    maxLines = if (modern) 2 else 3, minLines = if (modern) 2 else 1, overflow = TextOverflow.Ellipsis,
                )
                // chapter count ⌄ → the real chapter list
                Row(
                    Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Choose chapter") { onChapters() }
                        .semantics(mergeDescendants = true) { contentDescription = "$chapterText. Choose chapter" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(chapterText, color = muted, fontFamily = serif, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = muted, modifier = Modifier.padding(start = 2.dp).size(18.dp))
                }
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (modern) Color(0xFF3B4550) else Color(0xFF9C8460))) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).fillMaxHeight().background(if (modern || LocalContinueSecret.current) accent else Color(0xFFB02A30)))
                    }
                    Spacer(Modifier.width(8.dp))
                    // whole-book progress (chapters read / chapters), not progress inside the current chapter
                    Text(
                        "${(progress * 100).toInt()}%", color = ink, fontSize = 11.sp, maxLines = 1,
                        modifier = Modifier.semantics { contentDescription = "Book progress ${(progress * 100).toInt()} percent, ${e.read} of ${e.total} chapters read" },
                    )
                }
                if (!wide) {
                Spacer(Modifier.height(if (modern) 6.dp else 10.dp))
                ResumeRow(modern, ink, picked, onResume, onInfo)
                }
            }
            if (wide) ResumeRow(modern, ink, picked, onResume, onInfo, Modifier.width(260.dp))
        }
        }
    }
}

/**
 * Design handoff p.2 / p.12 (prototype `.reader`): backdrop art under a left-to-right shade, "Continue Reading"
 * at the top left, a corner "Sources ⌄" tab at the top right, then the cover, the title (two lines),
 * "Ch. X / Y · Source" and the progress bar, with the "▷ Resume" pill at the bottom right.
 * Tap the chapter for the chapter list and the source name for this book's other sources (not drawn differently).
 */
@Composable
private fun FoldReadingCard(
    e: ContinueEntry,
    secret: Boolean,
    picked: PickedChapter?,
    onResume: () -> Unit,
    onChapters: () -> Unit,
    onSources: () -> Unit,
    onQuickSources: () -> Unit,
    modifier: Modifier,
) {
    val accent = if (secret) MugiLibraryAccent.Secret else MugiLibraryAccent.Normal
    val ink = Color(0xFFF7FBFF)
    val muted = Color(0xFFB5C5D4)
    val line = Color(0x33B4DFFF)
    val shape = RoundedCornerShape(15.dp)
    val sourceName = remember(e.sourceId) {
        runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source")
    }
    val progress = if (e.total > 0) e.read.toFloat() / e.total else 0f
    val chapterNo = MugiReadingChoice.numberLabel(e.chapterNumber)
    val chapterText = when {
        picked != null -> MugiReadingChoice.numberLabel(picked.number)?.let { "Ch. $it" } ?: picked.name
        chapterNo != null && e.total > 0 -> "Ch. $chapterNo / ${e.total}"
        chapterNo != null -> "Ch. $chapterNo"
        e.total > 0 -> "${e.read} / ${e.total} read"
        else -> "Chapters"
    }
    val ctx = LocalContext.current
    Box(modifier.fillMaxWidth().clip(shape).background(Color(0xFF00111E)).border(1.dp, if (secret) accent.copy(alpha = 0.6f) else line, shape)) {
        // backdrop art: the book's own art (the cover, cropped), sharp, under the shade
        val req = remember(e.cover) { coil3.request.ImageRequest.Builder(ctx).data(e.cover).build() }
        coil3.compose.AsyncImage(
            model = req, contentDescription = null, contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            Modifier.matchParentSize().background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to Color(0xF500111E), 0.24f to Color(0xF500111E), 0.5f to Color(0xB000111E), 0.8f to Color(0x0000111E),
                ),
            ),
        )
        Box(
            Modifier.matchParentSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color(0x66000000), 0.28f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color(0xEE000000),
                ),
            ),
        )
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                if (secret) "Secret Reading" else "Continue Reading",
                color = if (secret) accent else ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1,
                modifier = Modifier.padding(end = 110.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
                // cover 62 x 78 dp (16 x 20 cqw), radius 7; tap resumes
                Box(
                    Modifier.size(width = 62.dp, height = 78.dp).clip(RoundedCornerShape(7.dp))
                        .clickable(role = Role.Button, onClickLabel = "Resume") { onResume() }
                        .semantics { contentDescription = "${e.title}, resume" },
                ) {
                    coil3.compose.AsyncImage(
                        model = req, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        e.title, color = ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 16.sp,
                        maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            chapterText, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClickLabel = "Choose chapter") { onChapters() }
                                .semantics { contentDescription = "$chapterText. Choose chapter" },
                        )
                        Text(" · ", color = muted, fontSize = 12.sp, maxLines = 1)
                        Text(
                            sourceName, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClickLabel = "Change source") { onSources() }
                                .semantics { contentDescription = "Source: $sourceName. Change source" },
                        )
                    }
                    Box(
                        Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF53687D))
                            .semantics { contentDescription = "Book progress ${(progress * 100).toInt()} percent, ${e.read} of ${e.total} chapters read" },
                    ) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(accent))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    // "▷ Resume" pill: white text, translucent white rim (prototype .reader .pill)
                    Row(
                        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xD900101B))
                            .border(1.dp, Color(0x77FFFFFF), RoundedCornerShape(22.dp))
                            .clickable(role = Role.Button, onClickLabel = "Resume reading") { onResume() }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            MugiReadingChoice.resumeLabel(picked?.number, picked?.name), color = ink, fontSize = 13.sp,
                            maxLines = 1, softWrap = false,
                        )
                    }
                }
            }
        }
        // corner "Sources ⌄" tab (prototype .corner): top right, bottom-left rounded
        Row(
            Modifier.align(Alignment.TopEnd)
                .clip(RoundedCornerShape(bottomStart = 15.dp))
                .background(Color(0xE8061522))
                .clickable(role = Role.Button, onClickLabel = "Sources", onClick = onQuickSources)
                .heightIn(min = 32.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Sources", color = ink, fontSize = 12.sp, maxLines = 1)
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ResumeRow(modern: Boolean, ink: Color, picked: PickedChapter?, onResume: () -> Unit, onInfo: () -> Unit, modifier: Modifier = Modifier) {
                Row(modifier, verticalAlignment = Alignment.CenterVertically) {
                    ContinueButton(
                        if (modern) MugiReadingChoice.resumeLabel(picked?.number, picked?.name) else "▶  " + MugiReadingChoice.resumeLabel(picked?.number, picked?.name),
                        primary = true,
                        modern = modern,
                        modifier = Modifier.weight(1f),
                        icon = if (modern) Icons.AutoMirrored.Outlined.MenuBook else null,
                        onClick = onResume,
                    )
                    Spacer(Modifier.width(6.dp))
                    // ⓘ: the book's full details page
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Book details") { onInfo() }
                            .semantics { contentDescription = "Book details" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).border(1.dp, if (modern) Color(0xFF667582) else Color(0xFF8A6526), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Outlined.Info, null, tint = ink, modifier = Modifier.size(20.dp)) }
                    }
                }
}

/** The real chapter records (any numbering), searchable; the current one marked; read status from the database. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MugiChapterPicker(e: ContinueEntry, current: Long, modern: Boolean, onDismiss: () -> Unit, onPick: (Chapter) -> Unit) {
    var chapters by remember(e.mangaId) { mutableStateOf<List<Chapter>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(e.mangaId) {
        chapters = withContext(Dispatchers.IO) {
            runCatching { Injekt.get<GetChaptersByMangaId>().await(e.mangaId, applyScanlatorFilter = true) }.getOrDefault(emptyList())
        }.sortedBy { it.sourceOrder }
    }
    val ink = if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFF6B4A2A)
    val accent = MugiLibraryAccent.of(modern, LocalContinueSecret.current)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = if (modern) eu.kanade.presentation.components.MugiIslandLook.Sheet else Color(0xFFF1E2C2)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("Chapters", color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Search number or name") },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            val list = chapters
            when {
                list == null -> Text("Loading…", color = muted, modifier = Modifier.padding(vertical = 16.dp))
                list.isEmpty() -> Text("No chapters saved for this book yet.", color = muted, modifier = Modifier.padding(vertical = 16.dp))
                else -> {
                    val shown = remember(list, query) { MugiReadingChoice.search(list, query, { it.chapterNumber }, { it.name }) }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                        items(shown, key = { it.id }) { c ->
                            val isCurrent = c.id == current
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { onPick(c) }
                                    .then(if (isCurrent) Modifier.background(accent.copy(alpha = 0.14f)) else Modifier)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    c.name, color = if (c.read && !isCurrent) muted else ink, fontSize = 14.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                )
                                Text(
                                    when {
                                        isCurrent -> "Current"
                                        c.read -> "Read"
                                        else -> ""
                                    },
                                    color = if (isCurrent) accent else muted, fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Source picker: the current source (checked), the book's saved backups, and, only when you ask,
 * the same title in your other sources. Picking one first checks that your chapter exists there by
 * number; the switch (the app's own migration: read chapters, folders and tracking move over, no
 * duplicate) happens only after you confirm. Cancel, offline or a missing chapter changes nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MugiSourcePicker(e: ContinueEntry, modern: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sm = remember { Injekt.get<SourceManager>() }
    val ink = if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFF6B4A2A)
    val accent = MugiLibraryAccent.of(modern, LocalContinueSecret.current)
    var manga by remember { mutableStateOf<tachiyomi.domain.manga.model.Manga?>(null) }
    var found by remember { mutableStateOf<List<MugiAltSources.Alt>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf<MugiAltSources.Alt?>(null) }
    var result by remember { mutableStateOf<Pair<MugiAltSources.Alt, MugiAltSources.SwitchCheck>?>(null) }
    var switching by remember { mutableStateOf(false) }
    var switchPreview by remember { mutableStateOf<Triple<tachiyomi.domain.manga.model.Manga, tachiyomi.domain.manga.model.Manga, String>?>(null) }
    switchPreview?.let { (book, target, name) ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        mihon.feature.migration.dialog.MigrationPreviewDialog(
            current = book,
            target = target,
            replace = true,
            onDismiss = { switchPreview = null },
            onMigrated = {
                MugiAltSources.afterMadeMain(book, target)
                switchPreview = null
                android.widget.Toast.makeText(ctx, "Now reading from $name", android.widget.Toast.LENGTH_SHORT).show()
                onDismiss()
            },
        )
    }
    LaunchedEffect(e.mangaId) {
        manga = withContext(Dispatchers.IO) { runCatching { Injekt.get<GetManga>().await(e.mangaId) }.getOrNull() }
    }
    val m = manga
    val backups = remember(e.mangaId) { MugiAltSources.backups(e.mangaId) }
    fun check(alt: MugiAltSources.Alt) {
        val book = m ?: return
        checking = alt
        result = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { MugiAltSources.checkSwitch(book, alt, e.chapterNumber) }
            if (checking == alt) { result = alt to r; checking = null }
        }
    }
    ModalBottomSheet(onDismissRequest = { if (!switching) onDismiss() }, containerColor = if (modern) eu.kanade.presentation.components.MugiIslandLook.Sheet else Color(0xFFF1E2C2)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Text("Source", color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            val cur = remember(e.sourceId) { runCatching { sm.getOrStub(e.sourceId) }.getOrNull() }
            SourceRow("✓ ${cur?.name ?: "Current"}", langOf(cur), "Reading here", ink, muted, null)
            backups.forEach { b ->
                val s = sm.get(b.sourceId)
                SourceRow(s?.name ?: "Backup", langOf(s), b.title, ink, muted) { check(b) }
            }
            found?.forEach { a ->
                val s = sm.get(a.sourceId)
                SourceRow(s?.name ?: "Source", langOf(s), a.title, ink, muted) { check(a) }
            }
            when {
                searching -> Text("Looking in your other sources…", color = muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
                searchFailed -> SourceAction("Couldn't search. Retry", accent) { searchFailed = false; found = null }
                found == null && m != null -> SourceAction("Find on other sources", accent) {
                    searching = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching { MugiAltSources.findInOtherSources(m, limit = 12, exactOnly = true) }.getOrNull()
                        }
                        searching = false
                        if (r == null) searchFailed = true
                        else found = r.map { c -> MugiAltSources.Alt(e.mangaId, c.source.id, c.manga.url, c.manga.title) }
                    }
                }
                found?.isEmpty() == true -> Text("Not found in your other sources.", color = muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
            }
            checking?.let { Text("Checking chapters on ${sm.get(it.sourceId)?.name ?: "that source"}…", color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
            result?.let { (alt, r) ->
                val name = sm.get(alt.sourceId)?.name ?: "that source"
                val ch = MugiReadingChoice.numberLabel(e.chapterNumber)
                Text(
                    when (r.match) {
                        MugiReadingChoice.ChapterMatch.EXACT -> "Chapter ${ch ?: ""} found on $name (${r.chapters} chapters)."
                        MugiReadingChoice.ChapterMatch.AMBIGUOUS -> "Your chapter isn't a single exact match on $name. After switching, pick the chapter yourself."
                        MugiReadingChoice.ChapterMatch.UNAVAILABLE -> "$name doesn't have chapter ${ch ?: "you're on"}. Choose another source, or switch and pick a chapter."
                        MugiReadingChoice.ChapterMatch.FAILED -> "$name didn't answer. Nothing changed."
                    },
                    color = ink, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp),
                )
                val book = m
                when {
                    r.match == MugiReadingChoice.ChapterMatch.FAILED -> SourceAction("Retry", accent) { check(alt) }
                    book == null || !book.favorite -> Text("Save this book first to switch its source.", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    switching -> Text("Switching…", color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    else -> SourceAction(if (r.match == MugiReadingChoice.ChapterMatch.EXACT) "Switch to $name" else "Switch anyway", accent) {
                        switching = true
                        scope.launch {
                            // the migration preview below confirms (chapter matching, Secret Library)
                            val t = withContext(Dispatchers.IO) { runCatching { MugiAltSources.prepareMain(book, alt) } }
                            switching = false
                            val target = t.getOrNull()
                            if (target != null) {
                                switchPreview = Triple(book, target, name)
                            } else {
                                android.widget.Toast.makeText(context, "Couldn't switch: ${t.exceptionOrNull()?.message ?: "$name isn't available"}. Still on ${cur?.name ?: "your source"}.", android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceRow(name: String, lang: String, detail: String, ink: Color, muted: Color, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (lang.isNotEmpty()) Text(lang, color = muted, fontSize = 11.sp)
    }
}

@Composable
private fun SourceAction(label: String, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.padding(top = 10.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).border(1.dp, accent, RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

private fun langOf(s: eu.kanade.tachiyomi.source.Source?): String =
    (s as? eu.kanade.tachiyomi.source.CatalogueSource)?.lang?.uppercase().orEmpty()


/**
 * Modern Library (approved reference 01): "Continue Reading  ⟳ | Sources ▾ | History ›" on one row
 * under the Cinema | Library tabs. Refresh checks for new chapters, Sources opens the quick sources
 * sheet, History opens reading history. On narrow screens (Fold cover) Sources drops its word
 * (keeps its spoken label) and History keeps its icon and word, so no control is lost.
 */
@Composable
internal fun MugiContinueUtilityRow(secret: Boolean, onRefresh: () -> Unit, onSources: () -> Unit, modifier: Modifier = Modifier) {
    val ice = if (secret) MugiLibraryAccent.Secret else Color(0xFF19F4FF)
    val text = Color(0xFFF5F7FA)
    val divider = Color(0x33FFFFFF)
    // (screen width, not BoxWithConstraints: this row may be measured for intrinsics)
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 380
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // title + refresh take what's left after the tools; the title shortens only if it must
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (secret) "Secret Reading" else "Continue Reading",
                color = if (secret) MugiLibraryAccent.Secret else text,
                fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Check for new chapters", onClick = onRefresh),
                contentAlignment = Alignment.Center,
            ) { Icon(androidx.compose.material.icons.Icons.Outlined.Refresh, contentDescription = "Check for new chapters", tint = ice, modifier = Modifier.size(20.dp)) }
            }
            Box(Modifier.width(1.dp).height(16.dp).background(divider))
            Row(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Sources", onClick = onSources)
                    .semantics { if (narrow) contentDescription = "Sources" }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Link, contentDescription = null, tint = ice, modifier = Modifier.size(16.dp))
                if (!narrow) {
                    Spacer(Modifier.width(4.dp))
                    Text("Sources", color = text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
                Icon(androidx.compose.material.icons.Icons.Filled.ArrowDropDown, contentDescription = null, tint = text, modifier = Modifier.size(16.dp))
            }
            // (History moved to the shortcut row under the Library title: design handoff p.12)
        }
        // phones / Fold cover: on its own short line under the row (only when there is something to rediscover)
    }
}


/**
 * Owner design 39350 (Dec 18): one glass card in the island's colours (navy, or the red island's plum in the Private
 * Library) with the tabs on top and the book under them; swipe the book part for the next one, dots under the card.
 */
@Composable
private fun MugiContinueFramed(
    entries: List<ContinueEntry>,
    secret: Boolean,
    accent: Color,
    pager: androidx.compose.foundation.pager.PagerState,
    tabs: @Composable () -> Unit,
    loading: Boolean,
    picked: Map<Long, PickedChapter>,
    reduce: Boolean,
    onResume: (ContinueEntry) -> Unit,
    onChapters: (ContinueEntry) -> Unit,
    onSources: (ContinueEntry) -> Unit,
    onInfo: (ContinueEntry) -> Unit,
    pagerEnabled: Boolean,
) {
    val scope = rememberCoroutineScope()
    val count = entries.size
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        // owner design 39362: the card is the island's glass bubble
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                .mugiIslandBubble(shape, secret).clip(shape),
        ) {
            tabs()
            if (count == 0) {
                Text(
                    when {
                        loading -> ""
                        secret -> "No private books to continue yet"
                        else -> "Nothing to continue in this category"
                    },
                    color = Color(0xFFB5C5D4), fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                )
            } else {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxWidth(),
                    userScrollEnabled = pagerEnabled,
                    key = { entries[it].mangaId },
                    flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                        state = pager,
                        snapAnimationSpec = androidx.compose.animation.core.tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    ),
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    val e = entries[page]
                    FramedBook(
                        e = e, secret = secret, accent = accent, picked = picked[e.mangaId],
                        onResume = { onResume(e) }, onChapters = { onChapters(e) }, onSources = { onSources(e) }, onInfo = { onInfo(e) },
                        modifier = Modifier.readingCardMotion(pager, page, reduce),
                    )
                }
            }
        }
    }
    // dots under the card (kept for one book too, so categories don't change height)
    if (count <= 1) {
        Spacer(Modifier.height(if (count == 1) 24.dp else 4.dp))
    } else {
        val visible = minOf(count, 7)
        val start = (pager.currentPage - visible / 2).coerceIn(0, (count - visible).coerceAtLeast(0))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(visible) { k ->
                val i = k + start
                val on = i == pager.currentPage
                Box(
                    Modifier.size(width = if (on) 34.dp else 18.dp, height = 24.dp)
                        .clickable(onClickLabel = "Book ${i + 1} of $count") { scope.launch { pager.animateScrollToPage(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(width = if (on) 24.dp else 8.dp, height = if (on) 6.dp else 8.dp).clip(CircleShape)
                            .background(if (on) accent else Color(0x66B5C5D4)),
                    )
                }
            }
        }
    }
}

/** One book in the framed card: big cover, title, "Chapter X of Y", the Source picker, progress with %, Resume and Details. */
@Composable
private fun FramedBook(
    e: ContinueEntry,
    secret: Boolean,
    accent: Color,
    picked: PickedChapter?,
    onResume: () -> Unit,
    onChapters: () -> Unit,
    onSources: () -> Unit,
    onInfo: () -> Unit,
    modifier: Modifier,
) {
    val ink = Color(0xFFF7FBFF)
    val muted = Color(0xFFB5C5D4)
    val ctx = LocalContext.current
    val sourceName = remember(e.sourceId) {
        runCatching { Injekt.get<SourceManager>().getOrStub(e.sourceId).name }.getOrDefault("Source")
    }
    val progress = if (e.total > 0) (e.read.toFloat() / e.total).coerceIn(0f, 1f) else 0f
    val percent = (progress * 100).toInt()
    val chapterNo = MugiReadingChoice.numberLabel(e.chapterNumber)
    val chapterText = when {
        picked != null -> MugiReadingChoice.numberLabel(picked.number)?.let { "Chapter $it" } ?: picked.name
        chapterNo != null && e.total > 0 -> "Chapter $chapterNo of ${e.total}"
        chapterNo != null -> "Chapter $chapterNo"
        e.total > 0 -> "${e.read} of ${e.total} read"
        else -> "Chapters"
    }
    val req = remember(e.cover) { coil3.request.ImageRequest.Builder(ctx).data(e.cover).build() }
    // owner design 39362: cover on the left; title, chapter, source, progress, then Resume and Details on the right
    Row(modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 16.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.width(104.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClickLabel = "Book details") { onInfo() }
                .semantics { contentDescription = "${e.title}, book details" },
        ) {
            coil3.compose.AsyncImage(model = req, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.title, color = ink, fontWeight = FontWeight.Medium, fontSize = 19.sp, lineHeight = 23.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClickLabel = "Book details") { onInfo() },
            )
            Text(
                chapterText, color = muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.heightIn(min = 30.dp).wrapContentHeight(Alignment.CenterVertically)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = "Choose chapter") { onChapters() }
                    .semantics { contentDescription = "$chapterText. Choose chapter" },
            )
            // the book's source in a small glass pill: tap to switch to another source of the same book
            val pill = RoundedCornerShape(22.dp)
            Row(
                Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 44.dp)
                    .mugiIslandBubble(pill, secret, glow = false).clip(pill)
                    .clickable(role = Role.Button, onClickLabel = "Change source") { onSources() }
                    .semantics { contentDescription = "Source: $sourceName. Change source" }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Layers, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(sourceName, color = ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Row(
                Modifier.padding(top = 12.dp).semantics { contentDescription = "Book progress $percent percent, ${e.read} of ${e.total} chapters read" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Color(0x2EFFFFFF))) {
                    Box(Modifier.fillMaxWidth(progress.coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(accent))
                }
                Text("$percent%", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 10.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Resume: a glossy cyan (red) glass bubble
                val btn = RoundedCornerShape(24.dp)
                Row(
                    Modifier.weight(1f).height(48.dp)
                        .drawBehind {
                            drawRoundRect(accent.copy(alpha = 0.22f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2), topLeft = androidx.compose.ui.geometry.Offset(-3.dp.toPx(), -3.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()))
                        }
                        .clip(btn)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.62f))))
                        .border(1.dp, Color.White.copy(alpha = 0.55f), btn)
                        .clickable(role = Role.Button, onClickLabel = "Resume reading") { onResume() },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        MugiReadingChoice.resumeLabel(picked?.number, picked?.name), color = Color.White,
                        fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    Modifier.weight(1f).height(48.dp).mugiIslandBubble(btn, secret, glow = false).clip(btn)
                        .clickable(role = Role.Button, onClickLabel = "Book details") { onInfo() },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = ink, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Details", color = ink, fontSize = 15.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
