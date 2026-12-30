package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.tachiyomi.ui.library.LibraryItem
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.util.plus

@Composable
fun LibraryPager(
    state: PagerState,
    contentPadding: PaddingValues,
    hasActiveFilters: Boolean,
    selection: Set<Long>,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    getCategoryForPage: (Int) -> Category,
    getDisplayMode: (Int) -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    getItemsForCategory: (Category) -> List<LibraryItem>,
    onClickManga: (Category, LibraryManga) -> Unit,
    onLongClickManga: (Category, LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    titleMaxLines: Int = 2,
    showUrlInList: Boolean = false,
    paginationEnabled: Boolean = false,
    onCategoryFirstVisible: (Category) -> Unit = {},
    onLoadMore: (Category) -> Unit = {},
    getLoadMoreKey: (Category) -> Long = { 0 },
    isCategoryLoading: (Category) -> Boolean = { false },
    modifier: Modifier = Modifier,
) {
    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
    val shelfContext = androidx.compose.ui.platform.LocalContext.current
    val reduceShelf = androidx.compose.runtime.remember { mugiReduceMotion(shelfContext) }
    // Owner (Fold, Dec 15): a gesture that starts vertical stays in its category even if the thumb drifts sideways;
    // only a clearly horizontal swipe turns the shelf. The direction is decided early (half the touch slop, before the
    // grid or the pager claims the drag) and the pager ignores that whole gesture when it's vertical or unclear.
    val verticalLock = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    HorizontalPager(
        modifier = modifier.fillMaxSize().then(
            if (mugi) Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val early = viewConfiguration.touchSlop / 2f
                    var decided = false
                    while (true) {
                        val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        if (!decided) {
                            val d = c.position - down.position
                            if (d.getDistance() >= early) {
                                decided = true
                                verticalLock.value = !MugiPagerIntent.isHorizontal(d.x, d.y)
                            }
                        }
                    }
                    verticalLock.value = false
                }
            } else Modifier,
        ),
        state = state,
        verticalAlignment = Alignment.Top,
        // MugiVerse: no category swipe while picking books (long-press selection stays on its page), nor during a
        // gesture that started vertical
        userScrollEnabled = (!mugi || selection.isEmpty()) && !verticalLock.value,
        // a flick moves one category; the Horizon rail can carry up to two (snapTarget)
        flingBehavior = if (mugi) {
            androidx.compose.foundation.pager.PagerDefaults.flingBehavior(state = state, snapAnimationSpec = MugiShelfTurnSpec)
        } else {
            androidx.compose.foundation.pager.PagerDefaults.flingBehavior(state = state)
        },
        // MugiVerse: the next shelf is laid out before it turns in (no blank frames mid-turn)
        beyondViewportPageCount = if (mugi) 1 else 0,
    ) { page ->
        // Only the shelf in view and its neighbours are composed (a limited cache, never the whole
        // Library). MugiVerse also keeps the shelf being turned TO, so a two-step jump from the
        // Horizon rail never shows an empty page on the way.
        val near = page in ((state.currentPage - 1)..(state.currentPage + 1))
        val nearTarget = mugi && page in ((state.targetPage - 1)..(state.targetPage + 1))
        if (!near && !nearTarget) {
            return@HorizontalPager
        }
        // Fenrir: revolving bookcase. Each category is one side of a box that turns as you switch.
        val look = FenrirLibraryLook.effective()
        val pageBack = when (look) {
            FenrirLibraryLook.Look.Luxury -> Modifier.luxPageBack(LocalLuxGeom.current)
            FenrirLibraryLook.Look.Regular -> if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier else Modifier.background(androidx.compose.ui.graphics.Color(0xFF0A0A0B))
            else -> Modifier.fenrirBookcaseBack()
        }
        // MugiVerse: the Infinity Shelf moves the books themselves (flat at rest); other looks keep the turning bookcase
        // MugiVerse Signature shelf: the whole collection turns as ONE piece (outgoing and incoming
        // together, never book by book); flat at rest, so refreshes never animate
        Box(
            Modifier.fillMaxSize()
                .then(if (mugi) Modifier.mugiShelfTurn(state, page, reduceShelf) else Modifier.fenrirBookcaseTurn(state, page))
                .then(pageBack)
                .graphicsLayer { if (mugi) alpha = MugiPrivacyFlip.shelfAlpha },
        ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalFenrirPage provides page,
            tachiyomi.presentation.core.components.LocalToTopActive provides androidx.compose.runtime.remember(page) { androidx.compose.runtime.derivedStateOf { page == state.settledPage } }.value,
            // books turn on their spines on top of the shelf drum (flat at rest, off with reduced motion)
            LocalInfinityShelf provides if (mugi) InfinityShelf(state, page, enabled = !reduceShelf) else null,
        ) pageBlock@{
        val category = getCategoryForPage(page)
        // Silent Reveal: conceal at once (before the library list recomputes), never one frame late
        // Secret Reading guard: the live view (a lock hides private books this frame, not the next)
        val viewNow by eu.kanade.tachiyomi.vault.Vault.libraryView.collectAsState(initial = eu.kanade.tachiyomi.vault.Vault.currentView())
        val allItems = getItemsForCategory(category)
        val live = eu.kanade.tachiyomi.vault.Vault.currentView()
        val items = live.filter(allItems) { it.libraryManga.manga.id }.also { viewNow.generation }
        val novelShelf = remember(items) { items.count { it.libraryManga.manga.isNovel } * 2 >= items.size }
        androidx.compose.runtime.CompositionLocalProvider(LocalFenrirShelfNovel provides novelShelf) shelfBlock@{
        val fenrirHeaderDp = with(androidx.compose.ui.platform.LocalDensity.current) { (LocalFenrirHeader.current?.heightPx ?: 0).toDp() }
        val listPadding = contentPadding + PaddingValues(top = fenrirHeaderDp)

        if (paginationEnabled) {
            LaunchedEffect(category.id) { onCategoryFirstVisible(category) }
        }

        if (items.isEmpty()) {
            if (paginationEnabled && isCategoryLoading(category)) {
                Box(
                    modifier = Modifier
                        .padding(listPadding)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && LocalFenrirHeader.current != null) {
                // This shelf is empty but another one isn't (a novel just went to Light Novels, behind the star button):
                // say where the books are. Only what this view may show counts, so a private book is never hinted at.
                val fullest = (0 until state.pageCount).filter { it != page }.map { p ->
                    val c = getCategoryForPage(p)
                    Triple(p, c.name.ifBlank { "Default" }, live.filter(getItemsForCategory(c)) { it.libraryManga.manga.id }.size)
                }.filter { it.third > 0 }.maxByOrNull { it.third }
                val turn = androidx.compose.runtime.rememberCoroutineScope()
                // MugiVerse: an empty (or emptied) category scrolls with the header like a full one,
                // so the book count and Sort can always be brought up clear of the island
                MugiEmptyPage(contentPadding) {
                    LibraryPagerEmptyScreen(
                        searchQuery = searchQuery,
                        hasActiveFilters = hasActiveFilters,
                        contentPadding = PaddingValues(0.dp),
                        onGlobalSearchClicked = onGlobalSearchClicked,
                        elsewhere = fullest?.let { it.second to it.third },
                        onElsewhere = { fullest?.let { f -> turn.launch { state.scrollToPage(f.first) } } },
                    )
                }
            } else {
                LibraryPagerEmptyScreen(
                    searchQuery = searchQuery,
                    hasActiveFilters = hasActiveFilters,
                    contentPadding = listPadding,
                    onGlobalSearchClicked = onGlobalSearchClicked,
                )
            }
            return@shelfBlock
        }

        val onLoadMoreForCategory: (() -> Unit)? = if (paginationEnabled) {
            { onLoadMore(category) }
        } else {
            null
        }
        // Generation key (paginated) drives sentinel re-fire; item count otherwise.
        val loadMoreKey = if (paginationEnabled) getLoadMoreKey(category) else items.size.toLong()

        val displayMode by getDisplayMode(page)
        val columns by if (displayMode != LibraryDisplayMode.List) {
            val configuration = LocalConfiguration.current
            val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            remember(isLandscape) { getColumnsForOrientation(isLandscape) }
        } else {
            remember { mutableIntStateOf(0) }
        }

        val onClickManga: (LibraryManga) -> Unit = { onClickManga(category, it) }
        val onLongClickManga: (LibraryManga) -> Unit = { onLongClickManga(category, it) }

        when (displayMode) {
            LibraryDisplayMode.List -> {
                LibraryList(
                    items = items,
                    contentPadding = listPadding,
                    selection = selection,
                    onClick = onClickManga,
                    onLongClick = onLongClickManga,
                    onClickContinueReading = onClickContinueReading,
                    searchQuery = searchQuery,
                    onGlobalSearchClicked = onGlobalSearchClicked,
                    showUrl = showUrlInList,
                    onLoadMore = onLoadMoreForCategory,
                    loadMoreKey = loadMoreKey,
                )
            }
            LibraryDisplayMode.CompactGrid, LibraryDisplayMode.CoverOnlyGrid -> {
                LibraryCompactGrid(
                    items = items,
                    showTitle = displayMode is LibraryDisplayMode.CompactGrid,
                    columns = columns,
                    contentPadding = contentPadding,
                    selection = selection,
                    onClick = onClickManga,
                    onLongClick = onLongClickManga,
                    onClickContinueReading = onClickContinueReading,
                    searchQuery = searchQuery,
                    onGlobalSearchClicked = onGlobalSearchClicked,
                    onLoadMore = onLoadMoreForCategory,
                    loadMoreKey = loadMoreKey,
                )
            }
            LibraryDisplayMode.ComfortableGrid -> {
                LibraryComfortableGrid(
                    items = items,
                    columns = columns,
                    contentPadding = contentPadding,
                    selection = selection,
                    onClick = onClickManga,
                    onLongClick = onLongClickManga,
                    onClickContinueReading = onClickContinueReading,
                    searchQuery = searchQuery,
                    onGlobalSearchClicked = onGlobalSearchClicked,
                    titleMaxLines = titleMaxLines,
                    onLoadMore = onLoadMoreForCategory,
                    loadMoreKey = loadMoreKey,
                )
            }
        }
        }
        }
        }
    }
}

/** Turns a pager page like one side of a box (the revolving bookcase), darkening as it turns away. */
private fun Modifier.fenrirBookcaseTurn(state: PagerState, page: Int): Modifier = this
    .graphicsLayer {
        val o = ((page - state.currentPage) - state.currentPageOffsetFraction).coerceIn(-1f, 1f)
        cameraDistance = 14f * density
        transformOrigin = TransformOrigin(if (o < 0f) 1f else 0f, 0.5f)
        rotationY = 90f * o
    }
    .drawWithContent {
        drawContent()
        val o = ((page - state.currentPage) - state.currentPageOffsetFraction).coerceIn(-1f, 1f)
        val shade = kotlin.math.abs(o) * 0.45f
        if (shade > 0.01f) drawRect(Color.Black.copy(alpha = shade))
    }

/**
 * The empty-category page as a one-item grid under the scrolling header (registered like the book
 * grid), with the same bottom padding, so the header's count / Sort row scrolls above the island.
 */
@Composable
private fun MugiEmptyPage(contentPadding: PaddingValues, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val header = LocalFenrirHeader.current
        val page = LocalFenrirPage.current
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        if (header != null) {
            androidx.compose.runtime.DisposableEffect(gridState, page) {
                header.grids[page] = gridState
                onDispose { if (header.grids[page] === gridState) header.grids.remove(page) }
            }
        }
        val headerDp = with(androidx.compose.ui.platform.LocalDensity.current) { (header?.heightPx ?: 0).toDp() }
        val bottom = contentPadding.calculateBottomPadding()
        val bodyH = (maxHeight - headerDp - bottom).coerceAtLeast(320.dp)
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(1),
            state = gridState,
            contentPadding = PaddingValues(bottom = bottom),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(contentType = "fenrir_header_space") { androidx.compose.foundation.layout.Spacer(Modifier.height(headerDp)) }
            item(contentType = "mugi_empty") { Box(Modifier.fillMaxWidth().height(bodyH)) { content() } }
        }
    }
}

@Composable
private fun LibraryPagerEmptyScreen(
    searchQuery: String?,
    hasActiveFilters: Boolean,
    contentPadding: PaddingValues,
    onGlobalSearchClicked: () -> Unit,
    /** Another shelf that has books, and how many. */
    elsewhere: Pair<String, Int>? = null,
    onElsewhere: () -> Unit = {},
) {
    val msg = when {
        !searchQuery.isNullOrEmpty() -> MR.strings.no_results_found
        hasActiveFilters -> MR.strings.error_no_match
        else -> MR.strings.information_no_manga_category
    }

    Column(
        modifier = Modifier
            .padding(contentPadding + PaddingValues(8.dp))
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        if (!searchQuery.isNullOrEmpty()) {
            GlobalSearchItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally),
                searchQuery = searchQuery,
                onClick = onGlobalSearchClicked,
            )
        }

        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && searchQuery.isNullOrEmpty() && !hasActiveFilters) {
            // MugiVerse: an empty category shows the red Add a book (supplied artwork), which opens Browse
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val openBrowse: () -> Unit = {
                scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse()) }
            }
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                // Modern: a plain amber book icon, readable text and a button (no Voyage artwork)
                val filtered = MugiCollections.active
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(top = 32.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Outlined.AutoStories, null,
                        tint = eu.kanade.presentation.components.MugiAccent.now, modifier = Modifier.width(52.dp).aspectRatio(1f),
                    )
                    androidx.compose.material3.Text(
                        if (filtered) "No ${MugiCollections.label} books here" else "No books in this category yet",
                        color = androidx.compose.ui.graphics.Color(0xFFF5F6F8), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
                    )
                    androidx.compose.material3.Text(
                        if (filtered) "Books only show under a collection when their source tags them clearly. The rest are in Uncategorized."
                        else if (elsewhere != null) "You have ${elsewhere.second} ${if (elsewhere.second == 1) "book" else "books"} on ${elsewhere.first}."
                        else "Find something on Home and add it here.",
                        color = androidx.compose.ui.graphics.Color(0xFFB4B5BA), fontSize = 14.sp, lineHeight = 20.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                    )
                    androidx.compose.material3.Button(
                        onClick = { if (filtered) { MugiCollections.pick(MugiCollections.ALL); MugiCollections.pickStatus(null) } else if (elsewhere != null) onElsewhere() else openBrowse() },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = eu.kanade.presentation.components.mugiMain(eu.kanade.presentation.components.MugiAccent.now), contentColor = androidx.compose.ui.graphics.Color(0xFF0A0A0B)),
                        modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
                    ) {
                        androidx.compose.material3.Text(if (filtered) "Show all books" else if (elsewhere != null) "Open ${elsewhere.first}" else "Find a book", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            } else
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.library_add_book),
                    contentDescription = "Add a book",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier
                        .width(120.dp)
                        .aspectRatio(298f / 346f)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                        .clickable(onClickLabel = "Add a book", onClick = openBrowse),
                )
                androidx.compose.material3.Text(
                    "No books in this category yet",
                    color = androidx.compose.ui.graphics.Color(0xFFF2D592),
                    fontFamily = eu.kanade.presentation.components.MugiPlayfair,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(top = 14.dp),
                )
                androidx.compose.material3.Text(
                    "Tap the book to find something in Browse.",
                    color = androidx.compose.ui.graphics.Color(0xFFD9CDB6),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else {
            EmptyScreen(
                stringRes = msg,
                modifier = Modifier.weight(1f),
            )
        }
    }
}


/** Pure (unit-tested): a category swipe needs a clearly horizontal start (≥ ~56° from vertical, |dx| > 1.5·|dy|). */
object MugiPagerIntent {
    fun isHorizontal(dx: Float, dy: Float): Boolean = kotlin.math.abs(dx) > 1.5f * kotlin.math.abs(dy)
}
