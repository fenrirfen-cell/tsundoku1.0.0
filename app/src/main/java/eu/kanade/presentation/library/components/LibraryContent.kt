package eu.kanade.presentation.library.components

import tachiyomi.domain.manga.model.asMangaCover
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Link
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.Icons
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import eu.kanade.presentation.components.mugiCabin
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.imageResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.tachiyomi.ui.library.LibraryItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.presentation.core.components.material.PullRefresh
import kotlin.time.Duration.Companion.seconds

@Composable
fun LibraryContent(
    categories: List<Category>,
    searchQuery: String?,
    selection: Set<Long>,
    contentPadding: PaddingValues,
    currentPage: Int,
    hasActiveFilters: Boolean,
    isQueryRunning: Boolean,
    showPageTabs: Boolean,
    onChangeCurrentPage: (Int) -> Unit,
    onClickManga: (Long) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    onResumeBook: ((LibraryManga) -> Unit)? = null,
    onToggleSelection: (Category, LibraryManga) -> Unit,
    onToggleRangeSelection: (Category, LibraryManga) -> Unit,
    onRefresh: () -> Boolean,
    onGlobalSearchClicked: () -> Unit,
    getItemCountForCategory: (Category) -> Int?,
    getDisplayMode: (Int) -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    getItemsForCategory: (Category) -> List<LibraryItem>,
    titleMaxLines: Int = 2,
    showUrlInList: Boolean = false,
    paginationEnabled: Boolean = false,
    onCategoryFirstVisible: (Category) -> Unit = {},
    onLoadMore: (Category) -> Unit = {},
    getLoadMoreKey: (Category) -> Long = { 0 },
    isCategoryLoading: (Category) -> Boolean = { false },
) {
    // library covers (shelves, Continue Reading) appear without a cross-fade: no ghost or dark flicker while switching
    androidx.compose.runtime.CompositionLocalProvider(eu.kanade.presentation.manga.components.LocalMugiNoCrossfade provides eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
    // Fenrir: the top part (Continue reading case + category rail) slides away over the books as
    // you scroll down and slides back as soon as you scroll up. It moves on top of the list instead
    // of resizing it, so scrolling stays smooth and never jumps.
    // MugiVerse Smart Categories: the chosen collection narrows every category page (counts, unread,
    // Continue Reading and the grid all use the same filtered list)
    // the Smart sorter quietly works out books it doesn't know yet; the filters refresh as it learns
    val metaVersion by eu.kanade.tachiyomi.data.library.MugiMetadata.version.collectAsState()
    LaunchedEffect(Unit) {
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
            // load the sorter's saved answers off the screen thread, then let it work in the background
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { eu.kanade.tachiyomi.data.library.MugiMetadata.cached(-1L) }
            eu.kanade.tachiyomi.data.library.MugiMetadata.backgroundFill()
        }
    }
    // a type filter left on from before (e.g. "Manhua" on every page) is cleared when you have a folder for it
    LaunchedEffect(categories) {
        val p = MugiCollections.primary.value
        val sub = MugiCollections.subtype.value
        if (MugiCollections.folderFor(sub ?: p, categories) != null) MugiCollections.pick(MugiCollections.ALL)
    }
    // new sorter answers only matter while a type filter is on: otherwise the page list is left alone
    val chips = MugiCollections.countryChip.toMap()
    val novelChips = MugiCollections.novelChip.toMap()
    val genreChips = MugiCollections.genreChip.toMap()
    val grouped = MugiCollections.groupByType.value
    // Smart Shelves: a picked shelf narrows the page (regular Library only; see below)
    val shelf = MugiShelves.picked.value
    val shelfMembers = MugiShelves.members.value
    val usesTypes = MugiCollections.active || grouped || chips.isNotEmpty() || novelChips.isNotEmpty() || genreChips.isNotEmpty() || shelf != null
    val collectionKey = "${eu.kanade.tachiyomi.data.library.MugiDropped.version}|${searchQuery.isNullOrBlank()}|$shelf|${if (shelf != null) shelfMembers[shelf].hashCode() else 0}|" + MugiCollections.primary.value + "|" + MugiCollections.subtype.value + "|" + MugiCollections.status.value +
        "|" + chips + "|" + novelChips + "|" + genreChips + "|" + MugiCollections.pauseDays.value + "|" + grouped + "|" + (if (usesTypes) metaVersion else 0)
    // MugiVerse Secret Reading: ONE collection at a time (regular or private), from the shared view.
    // Every part of the page (grid, counts, chips, Continue Reading) uses this same list, and the
    // check reads the live state so a lock never shows one more frame of private books.
    val viewState by eu.kanade.tachiyomi.vault.Vault.libraryView.collectAsState(initial = eu.kanade.tachiyomi.vault.Vault.currentView())
    viewState.generation
    val view = eu.kanade.tachiyomi.vault.Vault.currentView()
    val rawItemsFor = getItemsForCategory
    // No per-category cache here: the list must be read live every time. (A cache keyed on the view
    // kept the first list read after a move / reveal, before the library had updated, so a folder
    // could show "0 books" or miss a just-saved book until you left and came back.)
    val viewItemsFor: (Category) -> List<LibraryItem> = remember(rawItemsFor, view) {
        val f: (Category) -> List<LibraryItem> = { c -> view.filter(rawItemsFor(c)) { it.libraryManga.manga.id } }
        f
    }
    val secretMode = view.secret
    MugiLibraryModeEffects(secretMode)
    // the number on Updates counts every shelf (never private books)
    if (!secretMode) LaunchedEffect(viewItemsFor, categories) {
        val books = categories.flatMap(viewItemsFor).map { it.libraryManga }
        MugiShelves.foundAt.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { MugiShelves.newBooks(books) }
    }
    val baseItemsFor = viewItemsFor
    val getItemsForCategory: (Category) -> List<LibraryItem> = remember(viewItemsFor, collectionKey) {
        if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi || !usesTypes) viewItemsFor
        else { c ->
            var list = viewItemsFor(c)
            // dropped books have their own shelf (Library ⋯ > Dropped); searching still finds them
            if (eu.kanade.tachiyomi.data.library.MugiDropped.any && searchQuery.isNullOrBlank()) list = list.filterNot { eu.kanade.tachiyomi.data.library.MugiDropped.isDropped(it.libraryManga.manga) }
            if (MugiCollections.active) list = list.filter { MugiCollections.matches(it.libraryManga.manga) && MugiCollections.statusMatches(it.libraryManga) }
            // a country chip in this folder (Korean / Chinese / Japanese)
            chips[c.id]?.let { want -> list = list.filter { MugiCollections.kindOf(it.libraryManga.manga)?.country == want } }
            // a novel chip in this folder (Light novel / Web novel)
            novelChips[c.id]?.let { want -> list = list.filter { MugiCollections.kindOf(it.libraryManga.manga)?.label == want } }
            // a genre picked in the sort sheet
            genreChips[c.id]?.let { want -> list = list.filter { want in MugiCollections.genresOf(it.libraryManga.manga) } }
            // manhwa together, then manhua, then Japanese webtoons… keeping your sort inside each group
            if (grouped) list = list.sortedBy { MugiCollections.kindOf(it.libraryManga.manga)?.rank ?: Int.MAX_VALUE }
            // a Smart Shelf (never in the Secret Library: the chips don't show there and the pick is dropped)
            if (shelf != null && !view.secret) list = list.filter { MugiShelves.matches(it.libraryManga.manga.id) }
            list
        }
    }
    // entering the Secret Library drops a picked shelf (its books are never counted or filtered by one)
    LaunchedEffect(view.secret) { if (view.secret) MugiShelves.picked.value = null }
    val scrollHeader = remember { FenrirScrollingHeader() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val pagerState = rememberPagerState(currentPage) { categories.size }
    val scope = rememberCoroutineScope()
    var isRefreshing by remember(pagerState.currentPage) { mutableStateOf(false) }
    LaunchedEffect(Unit) { fenrirAutoCheckAppUpdate(context) }

    // Secret Reading: each collection keeps its own category (by id) and scroll position
    val latestCategories by androidx.compose.runtime.rememberUpdatedState(categories)
    LaunchedEffect(secretMode) {
        androidx.compose.runtime.withFrameNanos { }
        val wantedId = MugiModeMemory.categoryId(secretMode)
        val wanted = categories.indexOfFirst { it.id == wantedId }.takeIf { it >= 0 } ?: MugiModeMemory.pages[secretMode]
        if (wanted != null && wanted != pagerState.currentPage && wanted in categories.indices) pagerState.scrollToPage(wanted)
        val page = pagerState.currentPage
        val saved = MugiModeMemory.scroll[secretMode to categories.getOrNull(page)?.id]
        androidx.compose.runtime.withFrameNanos { }
        scrollHeader.grids[page]?.let { g -> runCatching { g.scrollToItem(saved?.first ?: 0, saved?.second ?: 0) } }
        androidx.compose.runtime.snapshotFlow { pagerState.settledPage }.collect {
            MugiModeMemory.pages[secretMode] = it
            latestCategories.getOrNull(it)?.let { c -> MugiModeMemory.rememberCategory(secretMode, c.id) }
        }
    }
    // MugiVerse: switching categories never jumps the page up or down. Before and while a turn, the
    // shelves next to the current one are brought to the same header position (header as far up or
    // down as it is now); a shelf already scrolled into its books stays where it was when the header
    // is tucked away.
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
        LaunchedEffect(scrollHeader, pagerState) {
            // only while nothing moves: aligning a visible neighbour mid-turn shows as a jump
            androidx.compose.runtime.snapshotFlow {
                val cur = pagerState.currentPage
                val still = !pagerState.isScrollInProgress && scrollHeader.grids[cur]?.isScrollInProgress != true
                Triple(cur, still, scrollHeader.grids.keys.toSet())
            }.collect { (cur, still, _) ->
                if (!still) return@collect
                val h = scrollHeader.heightPx
                if (h <= 0) return@collect
                val c = (-scrollHeader.offsetFor(cur)).toInt().coerceIn(0, h)
                for ((p, g) in scrollHeader.grids.toMap()) {
                    if (p == cur) continue
                    val gc = if (g.firstVisibleItemIndex == 0) minOf(g.firstVisibleItemScrollOffset, h) else h
                    if (gc == c) continue
                    runCatching { g.scrollToItem(0, c) }
                }
            }
        }
    }
    // a tab appearing or disappearing (e.g. a book moved to the other collection) keeps the same
    // category open instead of whatever now sits at the old position
    val categoryIds = categories.map { it.id }
    LaunchedEffect(categoryIds) {
        val id = MugiModeMemory.categoryId(secretMode) ?: return@LaunchedEffect
        val idx = categoryIds.indexOf(id)
        if (idx >= 0 && idx != pagerState.currentPage && !pagerState.isScrollInProgress) pagerState.scrollToPage(idx)
    }
    LaunchedEffect(secretMode, pagerState.settledPage) {
        val page = pagerState.settledPage
        val catId = categories.getOrNull(page)?.id
        androidx.compose.runtime.withFrameNanos { }
        val grid = scrollHeader.grids[page] ?: return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }
            .collect { MugiModeMemory.scroll[secretMode to catId] = it }
    }
    // "View" on the Undo bar: bring the newly private books into view in the secret collection
    val focusIds = MugiModeMemory.focus.value
    LaunchedEffect(focusIds, secretMode) {
        if (!secretMode || focusIds.isEmpty()) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        val page = categories.indices.firstOrNull { i -> viewItemsFor(categories[i]).any { it.libraryManga.manga.id in focusIds } }
        if (page != null) {
            if (page != pagerState.currentPage) pagerState.scrollToPage(page)
            androidx.compose.runtime.withFrameNanos { }
            val idx = getItemsForCategory(categories[page]).indexOfFirst { it.libraryManga.manga.id in focusIds }
            if (idx >= 0) scrollHeader.grids[page]?.let { g -> runCatching { g.animateScrollToItem(idx + 1) } }
        }
        MugiModeMemory.focus.value = emptySet()
    }

    Box(
        modifier = Modifier
            .padding(
                top = contentPadding.calculateTopPadding(),
                start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
            )
            .clipToBounds(),
    ) {
      val look = FenrirLibraryLook.effective()
      // MugiVerse: the captain's cabin (Bookshelf look): gold frame, parchment category, cabin behind
      val mugiRead = eu.kanade.tachiyomi.EmbeddedHost.isMugi && look == FenrirLibraryLook.Look.Bookshelf
      androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
      // Fenrir (Luxury): two layouts picked from the width you have (folded / unfolded, split screen)
      val wide = maxWidth >= 600.dp
      val geom = if (wide) LuxGeom(true, maxWidth * 0.13f, 11.dp) else LuxGeom(false, 0.dp, 6.dp)
      androidx.compose.runtime.CompositionLocalProvider(LocalFenrirHeader provides scrollHeader, LocalLuxGeom provides geom) {
      FenrirLibraryLookPicker()
      Box(Modifier.fillMaxSize()) {
        val wheelPicking = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && selection.isEmpty() &&
            MugiWheel.preview.value != null
        val wheelDockInset = if (wheelPicking) eu.kanade.presentation.components.mugiIslandBottomInset(10.dp) else 0.dp
        val cardInset = if (wheelPicking) with(density) {
            MugiWheel.cardHeightPx.intValue.takeIf { it > 0 }?.toDp() ?: 86.dp
        } else 0.dp
        // The wheel footer owns real space below the pager. The pager cannot draw across the info card.
        val wheelFooter = if (wheelPicking) wheelDockInset + cardInset + 8.dp else 0.dp
        val wheelHeader = if (wheelPicking) 56.dp else 0.dp
        val wheelTopClearance = with(density) { (if (wheelPicking) 20.dp else 72.dp).toPx() }
        val wheelBottomClearance = with(density) { 10.dp.toPx() }
        androidx.compose.runtime.SideEffect {
            MugiWheel.topReservePx = wheelTopClearance
            MugiWheel.bottomReservePx = wheelBottomClearance
        }
        PullRefresh(
            refreshing = isRefreshing,
            enabled = selection.isEmpty(),
            indicatorPadding = PaddingValues(top = with(density) { scrollHeader.heightPx.toDp() }),
            onRefresh = {
                // Fenrir: also check quietly for a new app version (only says something if there is one).
                fenrirCheckAppUpdate(context)
                val started = onRefresh()
                if (!started) return@PullRefresh
                scope.launch {
                    // Fake refresh status but hide it after a second as it's a long running task
                    isRefreshing = true
                    delay(1.seconds)
                    isRefreshing = false
                }
            },
        ) {
            LibraryPager(
                state = pagerState,
                modifier = Modifier.padding(top = wheelHeader, bottom = wheelFooter).clipToBounds(),
                // Outside wheel browsing, the last rows can still scroll above the floating island.
                contentPadding = PaddingValues(
                    bottom = if (wheelPicking) {
                        0.dp
                    } else if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                        // measured from the island itself (any phone, Fold or tablet), not a guess
                        maxOf(contentPadding.calculateBottomPadding(), eu.kanade.presentation.components.mugiIslandBottomInset())
                    } else {
                        contentPadding.calculateBottomPadding()
                    },
                ),
                hasActiveFilters = hasActiveFilters,
                selection = selection,
                searchQuery = searchQuery,
                onGlobalSearchClicked = onGlobalSearchClicked,
                getCategoryForPage = { page -> categories[page] },
                getDisplayMode = getDisplayMode,
                getColumnsForOrientation = getColumnsForOrientation,
                getItemsForCategory = getItemsForCategory,
                onClickManga = { category, manga ->
                    if (selection.isNotEmpty()) {
                        onToggleSelection(category, manga)
                    } else {
                        onClickManga(manga.manga.id)
                    }
                },
                onLongClickManga = onToggleRangeSelection,
                onClickContinueReading = onContinueReadingClicked,
                titleMaxLines = titleMaxLines,
                showUrlInList = showUrlInList,
                paginationEnabled = paginationEnabled,
                onCategoryFirstVisible = onCategoryFirstVisible,
                onLoadMore = onLoadMore,
                getLoadMoreKey = getLoadMoreKey,
                isCategoryLoading = isCategoryLoading,
            )
        // owner Dec 18: the top part (rails, Continue Reading, shelves) sits inside the pull area too, so pulling
        // down anywhere on the Library checks for new chapters
        // Fenrir: the glass case + category rail, moving exactly with the books of this category.
        // dragging up / down anywhere on the top part (shortcuts, Continue Reading, category) scrolls
        // the books too, so the page scrolls from everywhere, not only from the covers
        val rtlHeader = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        val headerScroll = androidx.compose.foundation.gestures.rememberScrollableState { delta ->
            scrollHeader.grids[pagerState.currentPage]?.dispatchRawDelta(delta) ?: 0f
        }
        // MugiVerse: the header keeps its height while a shelf turns (a chips row or Continue Reading
        // of another size never shifts the rail mid-turn); after the turn it eases to the new height
        val mugiTurning = eu.kanade.tachiyomi.EmbeddedHost.isMugi && pagerState.isScrollInProgress
        var mugiHeldPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        LaunchedEffect(mugiTurning) { mugiHeldPx = if (mugiTurning) scrollHeader.heightPx else 0 }
        val mugiHeld = with(androidx.compose.ui.platform.LocalDensity.current) { mugiHeldPx.toDp() }
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                        Modifier
                            .heightIn(min = mugiHeld)
                            .animateContentSize(androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    } else {
                        Modifier
                    },
                )
                .onSizeChanged { scrollHeader.heightPx = it.height }
                .graphicsLayer {
                    translationY = if (wheelPicking) -size.height - 1f else scrollHeader.offsetFor(pagerState.currentPage)
                }
                .androidx_scrollable(headerScroll)
                // MugiVerse Infinity Shelf: a sideways swipe anywhere on the top part (Library row,
                // Horizon, chips, counts, empty space) turns the shelf exactly like swiping the books.
                // The reading card, the Horizon rail and a scrolling chip row keep their own swipes.
                .then(
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                        Modifier.mugiHorizontalSwipe(
                            key = categories.size to rtlHeader,
                            enabled = selection.isEmpty() && categories.size > 1,
                            onStart = { scope.launch { pagerState.stopScroll() } },
                            onDrag = { dx -> pagerState.dispatchRawDelta(if (rtlHeader) dx else -dx) },
                            onEnd = { vx ->
                                val pagePx = (pagerState.layoutInfo.pageSize + pagerState.layoutInfo.pageSpacing).toFloat().coerceAtLeast(1f)
                                val pos = pagerState.currentPage + pagerState.currentPageOffsetFraction
                                val perSec = (if (rtlHeader) vx else -vx) / pagePx
                                scope.launch { pagerState.animateScrollToPage(snapTarget(pos, perSec, categories.size), animationSpec = MugiShelfTurnSpec) }
                            },
                        )
                    } else Modifier,
                )
                .then(
                    when (look) {
                        FenrirLibraryLook.Look.Luxury -> Modifier.luxPageBack(geom, withCase = false)
                        FenrirLibraryLook.Look.Regular -> if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                            Modifier
                        } else Modifier.background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(androidx.compose.ui.graphics.Color(0xFF2C1317), androidx.compose.ui.graphics.Color(0xFF0A0A0B)),
                            ),
                        )
                        else -> if (mugiRead) Modifier.mugiCabin(header = false) else Modifier.fenrirBookcaseBack()
                    },
                ),
        ) {
                        // Fenrir: "● 1 source down · 4 books ›" when a source your books use stopped working.
            if (searchQuery.isNullOrEmpty() && selection.isEmpty()) {
                val allBooks = categories.flatMap { getItemsForCategory(it) }.map { it.libraryManga }
                FenrirSourceDownChip(books = allBooks, onOpenBook = onClickManga)
                if (allBooks.isNotEmpty()) FenrirAlertsCard()
            }

            // Fenrir (Luxury, wide): the curved side towers next to the cabinet
            if (look == FenrirLibraryLook.Look.Luxury && geom.wide) {
                Box(Modifier.fillMaxWidth().height(0.dp)) {
                    LuxTower(true, Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(start = 3.dp).wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true).width(geom.tower))
                    LuxTower(false, Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(end = 3.dp).wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true).width(geom.tower))
                }
            }
            // MugiVerse: no second READ title (the header ribbon says it); the lantern-and-scrolls
            // shelf trim sits above Continue Reading instead.
            // MugiVerse: Private Library and Sources. Voyage: on the walnut strip with the lantern;
            // Modern: a compact pair of buttons.
            val mugiAny = eu.kanade.tachiyomi.EmbeddedHost.isMugi
            var quickSources by remember { mutableStateOf(false) }
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && searchQuery.isNullOrEmpty() && selection.isEmpty()) {
                // design handoff p.2/p.12: "Continue Reading" and the "Sources" tab are inside the card now
                // (refresh stays on pull-to-refresh); the old heading row is only kept for an empty Secret Library
                // (Browse · Updates · History are in the bar at the bottom now, owner Dec 24: more room for books)
                // owner Dec 18: what a pull-down check is doing and what it found
                // owner Dec 20: find backups ahead of time for the books you're reading (Wi-Fi only, once per session)
                run { val lookCtx = androidx.compose.ui.platform.LocalContext.current; androidx.compose.runtime.LaunchedEffect(Unit) { eu.kanade.tachiyomi.data.library.MugiBackupLookahead.runOnce(lookCtx) } }
                MugiCheckBanner(secretMode)
                if (!secretMode) MugiNewSourceBanner()
            } else if (mugiAny && searchQuery.isNullOrEmpty() && selection.isEmpty()) {
                MugiLibraryShortcuts(
                    voyageStrip = mugiRead && look == FenrirLibraryLook.Look.Bookshelf,
                    onRefresh = { fenrirCheckAppUpdate(context); onRefresh() },
                    onSources = { quickSources = true },
                )
            } else if (mugiRead && look == FenrirLibraryLook.Look.Bookshelf && eu.kanade.tachiyomi.EmbeddedHost.showDecorations?.invoke() != false) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.library_top_shelf_lantern),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).aspectRatio(1100f / 163f),
                )
            }
            if (quickSources) MugiQuickSources(onDismiss = { quickSources = false })
            // Modern: your shelves come first, where Home has its sources
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && showPageTabs && categories.isNotEmpty() && (categories.size > 1 || !categories.first().isSystemCategory)) {
                MugiLibraryCategorySection(
                    categories = categories,
                    pagerState = pagerState,
                    itemsFor = getItemsForCategory,
                    chipItemsFor = baseItemsFor,
                    secret = secretMode,
                    enabled = selection.isEmpty(),
                )
            }
            // Fenrir: "Continue reading" glass display case for the most recently read book.
            // (says the same as History, so it's closed together with it)
            val closedNow by eu.kanade.tachiyomi.vault.Vault.closedFlow.collectAsState()
            if (searchQuery.isNullOrEmpty() && selection.isEmpty() && !closedNow) {
                val shownBooks = categories.asSequence()
                    .flatMap { getItemsForCategory(it).asSequence() }
                    .map { it.libraryManga }
                val listPick = shownBooks
                    .filter { it.lastRead > 0 && it.unreadCount > 0 }
                    .maxByOrNull { it.lastRead }
                // Fenrir: from reading history (fresh), not only the books the list shows right now
                val kinds = shownBooks.map { it.manga.isNovel }.toSet().takeIf { it.isNotEmpty() }
                val lastRead = rememberFenrirContinueBook(listPick, kinds)
                // MugiVerse: from reading history, saved and unsaved books, one full card at a time
                // Continue Reading follows the selected category: its saved books first, then unsaved
                // titles of the same type (not for custom categories, whose membership isn't guessed)
                // follows the category once a swipe has settled (not every frame of the swipe)
                // the same page the rail and the count show (not the last settled one)
                val currentCat = categories.getOrNull(pagerState.currentPage)
                val catBooks = currentCat?.let { c -> getItemsForCategory(c).map { it.libraryManga } }
                val catIds = catBooks?.map { it.manga.id }?.toSet()
                val catKinds = catBooks?.map { it.manga.isNovel }?.toSet()?.takeIf { it.isNotEmpty() } ?: kinds
                val systemCat = currentCat == null || currentCat.isSystemCategory || categories.size <= 1
                val mugiContinue: List<ContinueEntry>? = if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                    // follows the selected category exactly (the same page the Horizon, counts and grid
                    // show): History gives the order, the library's own category assignments decide
                    // membership; All = every eligible book. No other classification.
                    val allView = continueIsAllView(currentCat, categories.size)
                    // books you read but didn't save come back on shelves of their type (owner Dec 17)
                    val userCats = categories.filterNot { it.isSystemCategory }
                    val scope = remember(currentCat?.id, currentCat?.name, currentCat?.contentType, allView, userCats.map { it.id }) {
                        ContinueScope(
                            categoryId = if (allView) null else currentCat?.id,
                            type = currentCat?.let { continueShelfType(it.contentType, it.name) } ?: tachiyomi.domain.category.model.Category.CONTENT_TYPE_ALL,
                            userCats = userCats,
                        )
                    }
                    // membership changes (moves, manual corrections) refresh the queue straight away
                    val membershipKey = categories.sumOf { c -> getItemsForCategory(c).sumOf { it.libraryManga.manga.id.hashCode() * 31 + c.id.hashCode() } }
                    rememberContinueReading(kinds, scope = scope, membershipKey = membershipKey)
                } else emptyList()
                val mugiReduce = remember { eu.kanade.presentation.library.components.mugiReduceMotion(context) }
                // Continue Reading keeps one height in each library: the tallest card shown so far, so
                // a loading, empty or shorter card never moves the rail (separate for Secret)
                // per library and per width: folding/unfolding (or rotating) never keeps a taller card's height
                val mugiSlotMax = remember(secretMode, MugiReadStyle.now, androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp) { androidx.compose.runtime.mutableIntStateOf(0) }
                // the slot keeps the card height only while a category's queue is still loading (no
                // blank gap, no jump); a category with nothing to continue shrinks instead of pushing
                // the library down with empty space (the header column above eases the height change)
                val mugiSlotMin = with(androidx.compose.ui.platform.LocalDensity.current) {
                    if (mugiContinue == null) mugiSlotMax.intValue.toDp() else 0.dp
                }
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) androidx.compose.foundation.layout.Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = mugiSlotMin)
                        .graphicsLayer {
                            // same curved turn as the shelf, same progress; never while the Secret
                            // Library switches (no private card turning into My Library) or with reduced motion
                            if (!mugiReduce) {
                                val f = pagerState.currentPageOffsetFraction
                                if (f != 0f) mugiCurvedTurn(-f, size.width)
                            }
                        }
                        .onSizeChanged { if (!pagerState.isScrollInProgress && mugiContinue?.isNotEmpty() == true && it.height > mugiSlotMax.intValue) mugiSlotMax.intValue = it.height },
                ) {
                // only this category's own queue is ever shown: while it loads (a few frames), the slot
                // keeps its height empty rather than showing another category's books
                // (Browse · Updates · History now sits above, under the Library title)
                val shown = MugiContinueShown(currentCat?.id, secretMode, mugiContinue)
                val mugiContinue = shown.entries
                androidx.compose.runtime.key(shown.categoryId, shown.secret) {
                    // Modern: the framed card says it inside (owner design 39350); kept for nothing else
                    if (false && mugiContinue?.isEmpty() == true && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !systemCat && !view.unlocked) {
                        androidx.compose.material3.Text(
                            "Nothing to continue in this category",
                            color = androidx.compose.ui.graphics.Color(0xFFB4B5BA),
                            fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    if (mugiContinue != null || view.unlocked) MugiContinueReadingPager(
                        showHeading = !eu.kanade.tachiyomi.EmbeddedHost.isMugiModern,
                        onQuickSources = { quickSources = true },
                        categoryKey = shown.categoryId,
                        loading = mugiContinue == null,
                        entries = mugiContinue.orEmpty(),
                        savedBook = { id -> shownBooks.firstOrNull { it.manga.id == id } },
                        onResumeSaved = { book ->
                            val resume = onResumeBook ?: onContinueReadingClicked
                            if (resume != null) resume(book) else onClickManga(book.manga.id)
                        },
                    )
                } } else if (lastRead != null && look != FenrirLibraryLook.Look.Bookshelf) {
                    val open = {
                        val resume = onResumeBook ?: onContinueReadingClicked
                        if (resume != null) resume(lastRead) else onClickManga(lastRead.manga.id)
                    }
                    if (look == FenrirLibraryLook.Look.Luxury) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = geom.side - 4.dp)) { LuxContinueCabinet(lastRead) { open() } }
                    } else {
                        FenrirContinueReadingCard(lastRead, onOpen = { open() }, onClickCover = { onClickManga(lastRead.manga.id) })
                    }
                } else if (lastRead != null && mugiRead) {
                    MugiContinueReadingFrame(
                        manga = lastRead,
                        onOpen = {
                            val resume = onResumeBook ?: onContinueReadingClicked
                            if (resume != null) resume(lastRead) else onClickManga(lastRead.manga.id)
                        },
                    )
                } else if (lastRead == null && mugiRead) {
                    MugiEmptyContinueRow()
                } else if (lastRead != null) {
                    FenrirContinueReadingCase(
                        manga = lastRead,
                        onOpen = {
                            // straight into the next chapter
                            val resume = onResumeBook ?: onContinueReadingClicked
                            if (resume != null) resume(lastRead) else onClickManga(lastRead.manga.id)
                        },
                    )
                }
                // Modern (owner-approved Dec 27): All · New · Rediscover · For You · ⋯ right above the books, private books
                // only from the Private Library
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && (!secretMode || view.unlocked)) {
                    if (!secretMode && currentCat != null) {
                        MugiGlassShelfRow(currentCat, baseItemsFor(currentCat).map { it.libraryManga }, shown = catBooks.orEmpty().size) { quickSources = true }
                        // nothing to continue on this shelf: its first book gives the page its colors
                        val first = if (mugiContinue?.isEmpty() == true) catBooks?.firstOrNull()?.manga else null
                        if (first != null) LaunchedEffect(first.id) { eu.kanade.presentation.components.MugiBackdrop.cover.value = first.asMangaCover() }
                    } else MugiBookFilters(
                        books = currentCat?.let { c -> baseItemsFor(c).map { it.libraryManga } }.orEmpty(),
                        accent = if (secretMode) androidx.compose.ui.graphics.Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now,
                        secret = secretMode,
                        onQuickSources = { quickSources = true },
                    )
                }
            }

            if (showPageTabs && categories.isNotEmpty() && (categories.size > 1 || !categories.first().isSystemCategory)) {
                LaunchedEffect(categories) {
                    if (categories.size <= pagerState.currentPage) {
                        pagerState.scrollToPage(categories.size - 1)
                    }
                }
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && look != FenrirLibraryLook.Look.Luxury) {
                    // MugiVerse: Horizon rail → origin chips → counts and Sort (one shared category position)
                    if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) MugiLibraryCategorySection(
                        categories = categories,
                        pagerState = pagerState,
                        itemsFor = getItemsForCategory,
                        chipItemsFor = baseItemsFor,
                        secret = secretMode,
                        enabled = selection.isEmpty(),
                    )
                } else {
                // Fenrir: the bookcase's top rail (name, new count, dots, brass knobs); swipe to change category.
                    if (look == FenrirLibraryLook.Look.Luxury) Box(Modifier.fillMaxWidth().padding(horizontal = geom.side - 4.dp)) {
                    FenrirCategoryBar(
                        categories = categories,
                        pagerState = pagerState,
                        newCountFor = { category -> getItemsForCategory(category).count { it.unreadCount > 0 } },
                        onGoTo = { scope.launch { pagerState.animateScrollToPage(it) } },
                        countFor = { category -> getItemsForCategory(category).size },
                    )
                    } else FenrirCategoryBar(
                        categories = categories,
                        pagerState = pagerState,
                        newCountFor = { category -> getItemsForCategory(category).count { it.unreadCount > 0 } },
                        onGoTo = { scope.launch { pagerState.animateScrollToPage(it) } },
                        countFor = { category -> getItemsForCategory(category).size },
                    )
                    // MugiVerse: Korean / Chinese / Japanese chips when this folder holds more than one
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                        val cat = categories[pagerState.currentPage.coerceIn(0, categories.lastIndex)]
                        MugiCountryChips(cat, baseItemsFor(cat))
                    }
                }
                }
            // Fenrir (Luxury): the case's top cap and ceiling lights, joining the band to the shelves
            if (look == FenrirLibraryLook.Look.Luxury) LuxCaseTop(geom)
            // Fenrir: ivy hanging from the rail over the top corners of the bookcase.
            if (look == FenrirLibraryLook.Look.Bookshelf && !mugiRead) Box(Modifier.fillMaxWidth().height(0.dp)) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.fenrir_ivy_left),
                    contentDescription = null,
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart)
                        .wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true).width(30.dp).height(56.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = androidx.compose.ui.Alignment.TopStart,
                )
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.fenrir_ivy_right),
                    contentDescription = null,
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                        .wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true).width(30.dp).height(60.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = androidx.compose.ui.Alignment.TopEnd,
                )
            }
        }
        }

        // MugiVerse: the one-time "Sort your library by type?" card (only without type folders)
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && MugiSetupInGrid.intValue == 0) {
            MugiSetupFoldersCard(
                Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .padding(start = 14.dp, end = 14.dp, bottom = eu.kanade.presentation.components.mugiIslandBottomInset(gap = 26.dp)),
            )
        }

        // MugiVerse: after books were sorted into your folders, a small bar with Undo (until closed)
        val lastSort by eu.kanade.tachiyomi.data.library.MugiMetadata.lastSort.collectAsState()
        lastSort?.let { ls ->
            val modernBar = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
            androidx.compose.foundation.layout.Row(
                Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .padding(start = 14.dp, end = 14.dp, bottom = eu.kanade.presentation.components.mugiIslandBottomInset(gap = 26.dp))
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(if (modernBar) androidx.compose.ui.graphics.Color(0xF2202022) else androidx.compose.ui.graphics.Color(0xF22A1A0E))
                    .padding(start = 14.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Text(
                    "Sorted ${ls.moved} book" + (if (ls.moved == 1) "" else "s") + " into your folders",
                    color = androidx.compose.ui.graphics.Color(0xFFF5F6F8), fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.Text(
                    "Undo", color = eu.kanade.presentation.components.MugiAccent.now, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.heightIn(min = 48.dp).clickable { scope.launch { eu.kanade.tachiyomi.data.library.MugiMetadata.undoLastSort() } }.padding(horizontal = 12.dp, vertical = 14.dp),
                )
                androidx.compose.material3.Text(
                    "✕", color = androidx.compose.ui.graphics.Color(0xFFB4B5BA), fontSize = 16.sp,
                    modifier = Modifier.heightIn(min = 48.dp).clickable { eu.kanade.tachiyomi.data.library.MugiMetadata.lastSort.value = null }.padding(horizontal = 14.dp, vertical = 14.dp),
                )
            }
        }

        // Secret Reading: "2 books hidden · Undo · View" (never titles)
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && selection.isEmpty()) {
            MugiPrivacyUndoBar(
                Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .padding(start = 14.dp, end = 14.dp, bottom = eu.kanade.presentation.components.mugiIslandBottomInset(gap = 26.dp)),
            )
        }


      }
      }
      }

        // the page settled at its very top → the whole header (logo, tabs) comes back, even after a fling
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
            LaunchedEffect(scrollHeader, pagerState) {
                androidx.compose.runtime.snapshotFlow {
                    val g = scrollHeader.grids[pagerState.currentPage]
                    g != null && g.firstVisibleItemIndex == 0 && g.firstVisibleItemScrollOffset == 0 && !g.isScrollInProgress
                }.collect { top -> if (top) FenrirFollowBar.atTop.value = FenrirFollowBar.atTop.value + 1 }
            }
        }
        // Modern Glass (Option D): the compact header once the expanded header (shortcuts, Continue
        // Reading, category rail, chips) has scrolled away; gone again when the page returns to the top
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && categories.isNotEmpty()) {
            // it takes over as soon as what's left of the expanded header is no taller than the bar
            // itself (no gap between the two states, nothing scrolling bare under the status bar)
            val barPx = with(density) { 56.dp.toPx() }
            // how much of the expanded header is still on screen (0 = all scrolled away)
            val remaining by androidx.compose.runtime.remember(scrollHeader, pagerState) {
                androidx.compose.runtime.derivedStateOf {
                    val h = scrollHeader.heightPx
                    if (h <= 0) Float.MAX_VALUE else (h + scrollHeader.offsetFor(pagerState.currentPage)).coerceAtLeast(0f)
                }
            }
            // scroll-linked, not a timed pop: the bar slides down exactly as the expanded header's last
            // part scrolls up, its bottom edge on the header's bottom edge (no gap, no overlap, no jump)
            // while the wheel is browsing, the compact bar keeps its own top space (the pager is padded below it)
            val wheelPicking = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && selection.isEmpty() &&
                MugiWheel.preview.value != null
            if ((wheelPicking || remaining < barPx) && searchQuery.isNullOrEmpty() && selection.isEmpty()) {
                Box(
                    Modifier.align(androidx.compose.ui.Alignment.TopStart).fillMaxWidth()
                        .graphicsLayer { translationY = if (wheelPicking) 0f else -remaining.coerceIn(0f, barPx) },
                ) {
                    // the dial is open: only the shelf's name row stays above the books
                    if (wheelPicking && !secretMode) {
                        val c = categories[pagerState.currentPage.coerceIn(0, categories.lastIndex)]
                        MugiShelfNameRow(c, MugiShelves.picked.value, getItemsForCategory(c).size, MugiShelves.members.value, null, Modifier.padding(start = 28.dp, end = 20.dp, top = 6.dp))
                    } else MugiCompactLibraryBar(
                        categories = categories,
                        current = pagerState.currentPage,
                        countFor = { getItemsForCategory(it).size },
                        secret = secretMode,
                        onPick = { i -> scope.launch { pagerState.animateScrollToPage(i.coerceIn(0, categories.lastIndex), animationSpec = MugiShelfTurnSpec) } },
                    )
                }
            }
        }

        // Thumbwheel (Modern): fly through long pages; only the wheel itself takes the drag
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && categories.isNotEmpty() && selection.isEmpty()) {
            val wheelCat = categories[pagerState.currentPage.coerceIn(0, categories.lastIndex)]
            val wheelItems = getItemsForCategory(wheelCat)
            // design handoff: the thumbwheel is in the Library Fold dock; this page hands it its grid and books
            val wheelGrid = scrollHeader.grids[pagerState.currentPage]
            val wheelBooks = remember(wheelItems) { wheelItems.map { it.libraryManga.manga } }
            val wheelScope = androidx.compose.runtime.rememberCoroutineScope()
            androidx.compose.runtime.SideEffect {
                MugiWheel.attach(wheelGrid, wheelBooks, wheelScope)
                MugiWheel.unread = wheelItems.associate { it.libraryManga.manga.id to (it.libraryManga.totalChapters - it.libraryManga.readCount).coerceAtLeast(0L) }
            }
            // the page takes the colors of the book the dial is on
            val dialBook = if (secretMode) null else MugiWheel.preview.value?.let { wheelBooks.getOrNull(it) }
            LaunchedEffect(dialBook?.id) { eu.kanade.presentation.components.MugiBackdrop.dial.value = dialBook?.asMangaCover() }
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { eu.kanade.presentation.components.MugiBackdrop.dial.value = null } }
            // Back from the reader: the same shelf and the same book in view, highlighted (owner's 38784 @0:25–0:29)
            val wheelLife = androidx.lifecycle.compose.LocalLifecycleOwner.current
            val wheelIndex = MugiWheel.preview.value
            val measuredCardHeight = MugiWheel.cardHeightPx.intValue
            val wheelViewportHeight by remember(wheelGrid) {
                androidx.compose.runtime.derivedStateOf { wheelGrid?.layoutInfo?.viewportSize?.height }
            }
            LaunchedEffect(wheelGrid, wheelIndex, measuredCardHeight, wheelViewportHeight) {
                if (wheelIndex != null && MugiWheel.pinned.value == null) {
                    // Wait for the clipped viewport to adopt the new footer height.
                    androidx.compose.runtime.withFrameNanos { }
                    MugiWheel.follow(wheelIndex)
                }
            }
            androidx.compose.runtime.LaunchedEffect(wheelGrid, wheelBooks) {
                if (wheelLife.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    MugiWheel.restoreReturn()
                }
            }
            androidx.compose.runtime.DisposableEffect(wheelLife) {
                val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                    if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) MugiWheel.restoreReturn()
                }
                wheelLife.lifecycle.addObserver(obs)
                onDispose { wheelLife.lifecycle.removeObserver(obs) }
            }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { MugiWheel.detach() }
            }
            MugiWheelPreview(
                accent = if (secretMode) androidx.compose.ui.graphics.Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now,
                // Read-wheel handoff: the card sits above the island; the held page fills the area above it
                // owner (Dec 16): once released the preview takes the screen — the Library header and the dock step
                // away (LibraryTab / HomeScreen read MugiWheel.pinned), leaving only the system bars
                modifier = Modifier.fillMaxSize().then(
                    if (MugiWheel.pinned.value != null) {
                        Modifier.windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.navigationBars)
                    } else {
                        Modifier.padding(top = androidx.compose.ui.unit.Dp(8f), bottom = eu.kanade.presentation.components.mugiIslandBottomInset(10.dp))
                    },
                ),
            )
        }

        if (isQueryRunning && selection.isEmpty()) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().align(androidx.compose.ui.Alignment.BottomCenter),
            )
        }

        // Fenrir: the book-flight overlay is drawn by MainActivity, above the top and bottom bars.

        LaunchedEffect(pagerState.currentPage) {
            onChangeCurrentPage(pagerState.currentPage)
        }
    }
}
}


/** MugiVerse: the cabin picture (bottom part) behind Continue Reading and the category plate. */
@Composable
private fun Modifier.mugiCabinBack(): Modifier {
    val img = androidx.compose.ui.graphics.ImageBitmap.imageResource(eu.kanade.tachiyomi.R.drawable.mugi_library_cabin)
    return this.drawBehind {
        drawRect(androidx.compose.ui.graphics.Color(0xFF28170F))
        // scale to cover, keep the bottom (the lower shelves) under the frame
        val scale = maxOf(size.width / img.width, size.height / img.height)
        val w = img.width * scale
        val h = img.height * scale
        drawImage(
            img,
            dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2f).toInt(), (size.height - h).toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()),
        )
        drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.25f))
    }
}


/** MugiVerse: Private Library and Sources side by side. */
@Composable
fun MugiLibraryShortcuts(voyageStrip: Boolean, onRefresh: (() -> Unit)? = null, onSources: () -> Unit) {
    val nav = cafe.adriel.voyager.navigator.LocalNavigator.current
    // Modern: a compact unlock popup over the Library first (the Voyage cabinet keeps its own flow)
    var askUnlock by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val stripActivity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    // Silent Reveal: the button reveals private books in this same library (or hides them again);
    // with "Vault doors" chosen, the original vault / cabinet plays first and comes back here
    val openPrivate = {
        eu.kanade.presentation.components.MugiReveal.toggle(stripActivity) {
            nav?.push(eu.kanade.presentation.vault.PrivateLibraryScreen())
        }
        Unit
    }
    if (askUnlock) {
        eu.kanade.presentation.vault.ModernPrivateUnlockDialog(
            onDismiss = { askUnlock = false },
            onUnlocked = { askUnlock = false; nav?.push(eu.kanade.presentation.vault.PrivateLibraryScreen()) },
        )
    }
    if (voyageStrip) {
        // the existing walnut strip (lantern and scrolls stay on the right); buttons sit on its left
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 6.dp).aspectRatio(1100f / 163f)) {
            // wide screens (unfolded Fold, tablets): the shelf grows, so the buttons sit inside its
            // panel (past the left bracket, centred on the board) instead of floating at the edge
            val wide = maxWidth >= 600.dp
            val startPad = if (wide) maxWidth * 0.095f else 14.dp
            val down = if (wide) maxHeight * 0.05f else 0.dp
            if (eu.kanade.tachiyomi.EmbeddedHost.showDecorations?.invoke() != false) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.library_top_shelf_lantern),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize(),
                )
            }
            androidx.compose.foundation.layout.Row(
                Modifier.align(androidx.compose.ui.Alignment.CenterStart).then(androidx.compose.ui.Modifier.offset(y = down)).padding(start = startPad, end = 120.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                MugiStripButton("Private Library", lock = true, voyage = true, onClick = openPrivate)
                MugiStripButton("Sources", lock = false, voyage = true, onClick = onSources)
            }
        }
    } else {
        // Modern (approved Read reference): a quiet "Library" label with a small Sources chip; no visible
        // Private Library shortcut (private books come in with the compass hold or Privacy & Safety)
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 2.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Text(
                "Library",
                color = androidx.compose.ui.graphics.Color(0xFFB4B5BA),
                fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp),
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            // refresh: check your library for new chapters (pull down on the books does the same)
            if (onRefresh != null) {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Check for new chapters", onClick = onRefresh),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Outlined.Refresh, contentDescription = "Check for new chapters",
                        tint = eu.kanade.presentation.components.MugiAccent.now, modifier = Modifier.size(22.dp),
                    )
                }
            }
            val chip = androidx.compose.foundation.shape.RoundedCornerShape(50)
            androidx.compose.foundation.layout.Box(
                Modifier.heightIn(min = 48.dp).clip(chip).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Sources", onClick = onSources),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.foundation.layout.Row(
                    Modifier.clip(chip).background(androidx.compose.ui.graphics.Color(0xFF1C1C1E))
                        .border(1.dp, androidx.compose.ui.graphics.Color(0xFF313133), chip)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Outlined.Link, contentDescription = null,
                        tint = eu.kanade.presentation.components.MugiAccent.now, modifier = Modifier.size(16.dp),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                    androidx.compose.material3.Text(
                        "Sources ›",
                        color = androidx.compose.ui.graphics.Color(0xFFF5F6F8),
                        fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun MugiStripButton(label: String, lock: Boolean, voyage: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(if (voyage) 8.dp else 12.dp)
    val tint = if (voyage) androidx.compose.ui.graphics.Color(0xFFF1CF7E) else eu.kanade.presentation.components.MugiAccent.now
    androidx.compose.foundation.layout.Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (voyage) androidx.compose.ui.graphics.Color(0xE61C110A) else androidx.compose.ui.graphics.Color(0xFF1C1C1E))
            .border(1.dp, if (voyage) androidx.compose.ui.graphics.Color(0xFFC9954D) else androidx.compose.ui.graphics.Color(0xFF313133), shape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        androidx.compose.material3.Icon(
            if (lock) androidx.compose.material.icons.Icons.Outlined.Lock else androidx.compose.material.icons.Icons.Outlined.Explore,
            contentDescription = null, tint = tint, modifier = Modifier.size(18.dp),
        )
        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
        androidx.compose.material3.Text(
            "$label ›",
            color = if (voyage) androidx.compose.ui.graphics.Color(0xFFF4E5C7) else androidx.compose.ui.graphics.Color(0xFFF5F6F8),
            fontFamily = if (voyage) eu.kanade.presentation.components.MugiPlayfair else null,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            fontSize = if (voyage) 13.sp else 15.sp,
            maxLines = 1,
        )
    }
}


private fun Modifier.androidx_scrollable(state: androidx.compose.foundation.gestures.ScrollableState): Modifier =
    this.scrollable(state, androidx.compose.foundation.gestures.Orientation.Vertical, reverseDirection = true)


/** What the Continue Reading slot shows for one category (kept by the outgoing side of a cross-fade). */
internal data class MugiContinueShown(val categoryId: Long?, val secret: Boolean, val entries: List<ContinueEntry>?)




/** Owner Dec 21: after installing a new source, offer to look for backups in it right away. */
@Composable
private fun MugiNewSourceBanner() {
    val alts = eu.kanade.tachiyomi.data.library.MugiAltSources
    val name by alts.newSourceOffer.collectAsState()
    val n = name ?: return
    var count by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(n) {
        count = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { alts.booksWithoutBackup().size }.getOrDefault(0) }
        if (count == 0) alts.dismissNewSourceOffer()
    }
    val c = count ?: return
    if (c == 0) return
    val accent = androidx.compose.ui.graphics.Color(0xFFF2B544)
    val ink = androidx.compose.ui.graphics.Color(0xFFF5F6F8)
    val muted = androidx.compose.ui.graphics.Color(0xFFAEAEB1)
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .mugiIslandBubble(shape, false, glow = false).clip(shape).padding(14.dp),
    ) {
        androidx.compose.material3.Text("New source: $n", color = ink, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        androidx.compose.material3.Text(
            "$c of your books have no backup. Look for them in $n? It runs in the background, one book at a time.",
            color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
        )
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.Text(
                "Look now", color = androidx.compose.ui.graphics.Color(0xFF2A1A05), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.heightIn(min = 44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(eu.kanade.presentation.components.mugiMain(accent))
                    .clickable { alts.dismissNewSourceOffer(); alts.searchAllWithoutBackup() }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
            androidx.compose.material3.Text(
                "Not now", color = ink, fontSize = 13.sp,
                modifier = Modifier.heightIn(min = 44.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { alts.dismissNewSourceOffer() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

/** Owner Dec 18: "Checking 29 books for new chapters… 12 of 29", then "3 new chapters in 2 books · See them". */
@Composable
private fun MugiCheckBanner(secret: Boolean) {
    val st by eu.kanade.tachiyomi.mugi.MugiLibraryCheck.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val accent = if (secret) androidx.compose.ui.graphics.Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now
    val ink = androidx.compose.ui.graphics.Color(0xFFF5F6F8)
    val muted = androidx.compose.ui.graphics.Color(0xFFAEAEB1)
    val s = st
    if (s is eu.kanade.tachiyomi.mugi.MugiLibraryCheck.State.Done) {
        // the result stays a few seconds, then goes away by itself
        LaunchedEffect(s.at) { delay(8.seconds); eu.kanade.tachiyomi.mugi.MugiLibraryCheck.dismiss() }
    }
    androidx.compose.animation.AnimatedVisibility(visible = s !is eu.kanade.tachiyomi.mugi.MugiLibraryCheck.State.Idle) {
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                .mugiIslandBubble(shape, secret, glow = false).clip(shape)
                .heightIn(min = 56.dp).padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            when (s) {
                is eu.kanade.tachiyomi.mugi.MugiLibraryCheck.State.Checking -> {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        androidx.compose.material3.Text(
                            if (s.total > 0) "Checking ${s.total} books for new chapters… ${s.done} of ${s.total}" else "Checking your books for new chapters…",
                            color = ink, fontSize = 13.sp, maxLines = 2,
                        )
                        if (s.total > 0) {
                            val f = (s.done.toFloat() / s.total).coerceIn(0f, 1f)
                            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color(0x24FFFFFF))) {
                                Box(Modifier.fillMaxWidth(f).height(4.dp).clip(androidx.compose.foundation.shape.CircleShape).background(accent))
                            }
                        }
                    }
                    androidx.compose.material3.Text(
                        "Stop", color = muted, fontSize = 13.sp,
                        modifier = Modifier.heightIn(min = 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { eu.kanade.tachiyomi.data.library.LibraryUpdateJob.stop(context); eu.kanade.tachiyomi.mugi.MugiLibraryCheck.dismiss() }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                    )
                }
                is eu.kanade.tachiyomi.mugi.MugiLibraryCheck.State.Done -> {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Outlined.CheckCircle, contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color(0xFF3DDC84), modifier = Modifier.size(20.dp),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        androidx.compose.material3.Text(
                            if (s.newChapters > 0) "${s.newChapters} new chapter${if (s.newChapters == 1) "" else "s"} in ${s.books} book${if (s.books == 1) "" else "s"}" else "You're up to date",
                            color = ink, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        )
                        androidx.compose.material3.Text(
                            "Checked just now" + if (s.failed > 0) " · ${s.failed} couldn't be checked" else "",
                            color = muted, fontSize = 11.sp,
                        )
                    }
                    if (s.newChapters > 0) androidx.compose.material3.Text(
                        "See them", color = accent, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        modifier = Modifier.heightIn(min = 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable {
                                eu.kanade.tachiyomi.mugi.MugiLibraryCheck.dismiss()
                                scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Updates) }
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                    ) else androidx.compose.material3.Text(
                        "✕", color = muted, fontSize = 15.sp,
                        modifier = Modifier.heightIn(min = 48.dp).clickable { eu.kanade.tachiyomi.mugi.MugiLibraryCheck.dismiss() }.padding(horizontal = 14.dp, vertical = 14.dp),
                    )
                }
                else -> Unit
            }
        }
    }
}
