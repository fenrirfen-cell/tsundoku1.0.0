package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import tachiyomi.presentation.core.components.FastScrollLazyVerticalGrid
import tachiyomi.presentation.core.util.plus

@Composable
internal fun LazyLibraryGrid(
    modifier: Modifier = Modifier,
    columns: Int,
    contentPadding: PaddingValues,
    shelfFill: Int = -1,
    titleMaxLines: Int = 2,
    /** The books end with [loadMoreSentinel]. */
    loadsMore: Boolean = false,
    content: LazyGridScope.() -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        // Fenrir: how many books fit on one shelf (same rule the grid uses below).
        eu.kanade.tachiyomi.vault.Vault.ensureLoaded()
        val mugiShelfCols = FenrirLibraryLook.effective() == FenrirLibraryLook.Look.Bookshelf && eu.kanade.tachiyomi.EmbeddedHost.isMugi &&
            eu.kanade.tachiyomi.vault.Vault.collectorBooks.collectAsState().value
        val perRow = if (columns > 0) {
            columns
        } else if (mugiShelfCols) {
            // MugiVerse shelves: 120 dp spots edge to edge (so every row can be filled out)
            (maxWidth / 116.dp).toInt().coerceIn(2, 8)
        } else {
            ((maxWidth - 16.dp + CommonMangaItemDefaults.GridHorizontalSpacer) / (128.dp + CommonMangaItemDefaults.GridHorizontalSpacer)).toInt().coerceAtLeast(1)
        }
        val header = LocalFenrirHeader.current
        val page = LocalFenrirPage.current
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        if (header != null) {
            androidx.compose.runtime.DisposableEffect(gridState, page) {
                header.grids[page] = gridState
                onDispose { if (header.grids[page] === gridState) header.grids.remove(page) }
            }
        }
        val wheelViewport = header != null && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern &&
            MugiWheel.preview.value != null
        val headerDp = if (wheelViewport) 0.dp else with(androidx.compose.ui.platform.LocalDensity.current) {
            (header?.heightPx ?: 0).toDp()
        }
        // Fenrir: how many shelves fit on the screen under the header. A spot's height is taken
        // from the grid once it's laid out (a close guess until then).
        val density = androidx.compose.ui.platform.LocalDensity.current
        // regular Library: the books lie on one glass panel (owner, Dec 30)
        val glassPanel = header != null && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && FenrirLibraryLook.effective() == FenrirLibraryLook.Look.Regular &&
            !eu.kanade.tachiyomi.vault.Vault.currentView().secret
        val cellW = (maxWidth - 16.dp - CommonMangaItemDefaults.GridHorizontalSpacer * (perRow - 1)) / perRow
        val guessH = cellW / FenrirTomeRatio + 50.dp
        val measuredPx by androidx.compose.runtime.remember(gridState) {
            androidx.compose.runtime.derivedStateOf {
                gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.contentType != "fenrir_header_space" && it.contentType != "library_global_search_item" }?.size?.height ?: 0
            }
        }
        val rowH = if (measuredPx > 0) with(density) { measuredPx.toDp() } else guessH
        // Fenrir: keep the last shelf's titles clear of the glass island at the bottom.
        val islandPad = when {
            // LibraryContent already shortens the viewport by the dock and card while browsing.
            wheelViewport -> 8.dp
            // what [contentPadding] already keeps free isn't added again: twice left an empty screen under the last book
            // (owner's video, Dec 29)
            eu.kanade.tachiyomi.EmbeddedHost.isMugi ->
                maxOf(12.dp, eu.kanade.presentation.components.LocalMugiIslandInset.current + 12.dp - contentPadding.calculateBottomPadding())
            header != null -> 92.dp + androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            else -> 0.dp
        }
        val bottomPad = contentPadding.calculateBottomPadding() + islandPad
        val room = maxHeight - headerDp - bottomPad - 16.dp
        val screenRows = if (room > 0.dp) {
            kotlin.math.ceil(room / (rowH + CommonMangaItemDefaults.GridVerticalSpacer) - 0.2f).toInt().coerceAtLeast(1)
        } else {
            1
        }
        val look = FenrirLibraryLook.effective()
        val lux = look == FenrirLibraryLook.Look.Luxury
        val totalItems by androidx.compose.runtime.remember(gridState) {
            androidx.compose.runtime.derivedStateOf { gridState.layoutInfo.totalItemsCount }
        }
        // rows of books (header space and this filler not counted), and the room they leave
        val bookRows = ((totalItems - 2).coerceAtLeast(0) + perRow - 1) / perRow
        val mugiMinFill = (maxHeight - bottomPad - (rowH + CommonMangaItemDefaults.GridVerticalSpacer) * bookRows).coerceAtLeast(0.dp)
        eu.kanade.tachiyomi.vault.Vault.ensureLoaded()
        val collectorShelves by eu.kanade.tachiyomi.vault.Vault.collectorBooks.collectAsState()
        val mugiShelves = look == FenrirLibraryLook.Look.Bookshelf && eu.kanade.tachiyomi.EmbeddedHost.isMugi && collectorShelves
        val geom = LocalLuxGeom.current
        // Fenrir (Luxury): shelf spots touch each other so the glass and the lights run on; the
        // collection sits inside the case frame (and between the towers on wide screens).
        val luxCols = if (lux) (if (columns > 0) columns else 3) else 0
        val fillCount = if (shelfFill >= 0 && look != FenrirLibraryLook.Look.Regular) {
            val used = shelfFill + 1
            val per = if (lux) luxCols else perRow
            val rows = maxOf((used + per - 1) / per, if (lux) 2 else screenRows)
            rows * per - used
        } else {
            -1
        }
        val bookTitles = LocalLuxBookTitles.current
        val novelShelf = LocalFenrirShelfNovel.current
        val luxCells = androidx.compose.runtime.remember(bookTitles, fillCount, luxCols, novelShelf) {
            if (!lux) {
                null
            } else {
                LuxCells(
                    titles = bookTitles + (if (fillCount >= 0) listOf("Add a book") + List(fillCount) { i -> decorName(decorFor(i, novelShelf)) } else emptyList()),
                    perRow = luxCols,
                )
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalLuxCells provides luxCells) {
        FastScrollLazyVerticalGrid(
            columns = if (lux) GridCells.Fixed(luxCols) else if (columns == 0) GridCells.Adaptive(if (glassPanel) 96.dp else if (look == FenrirLibraryLook.Look.Regular) 104.dp else if (mugiShelves) 116.dp else 128.dp) else GridCells.Fixed(columns),
            state = gridState,
            // the scroll handle stays below where the title was, instead of jumping up with the grid
            topShift = { if (header != null) FenrirFollowBar.away.floatValue else 0f },
            atEnd = listOfNotNull(
                if (loadsMore) 0 else null,
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && header != null && !lux && mugiMinFill > 0.dp) with(density) { mugiMinFill.roundToPx() } else null,
            ),
            modifier = Modifier.fillMaxSize().then(if (glassPanel && header != null) Modifier.mugiShelfPanel(gridState, { header.heightPx }, wheelViewport) else Modifier),
            contentPadding = if (lux) {
                contentPadding + PaddingValues(start = geom.side, end = geom.side, top = 0.dp, bottom = 8.dp) + PaddingValues(bottom = islandPad + 24.dp)
            } else if (mugiShelves) {
                // MugiVerse: shelf rows run edge to edge and stack with no gaps
                contentPadding + PaddingValues(top = 8.dp) + PaddingValues(bottom = islandPad + 16.dp)
            } else {
                contentPadding + PaddingValues(8.dp) + PaddingValues(start = if (glassPanel) 10.dp else 0.dp, end = if (glassPanel) 10.dp else 0.dp, bottom = islandPad)
            },
            verticalArrangement = Arrangement.spacedBy(if (lux || mugiShelves) 0.dp else CommonMangaItemDefaults.GridVerticalSpacer),
            horizontalArrangement = Arrangement.spacedBy(if (lux || mugiShelves) 0.dp else CommonMangaItemDefaults.GridHorizontalSpacer),
        ) {
            // Fenrir: room for the glass case + rail, which scroll along with this spot.
            if (header != null) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = { "fenrir_header_space" }) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(headerDp))
                }
            }
            content()
            // Fenrir: finish the bookcase down to the bottom of the screen (no further): an
            // "Add a book" spot after your books, then empty spots with a few decorations.
            if (fillCount >= 0) {
                val bookCount = shelfFill
                item(contentType = { "fenrir_add_book" }) {
                    if (lux) LuxAddBookCell(bookCount) else FenrirAddBookCell(titleMaxLines)
                }
                items(count = fillCount, contentType = { "fenrir_empty_shelf" }) { i ->
                    if (lux) {
                        val res = decorFor(i, novelShelf)
                        LuxDecorCell(bookCount + 1 + i, res, decorName(res))
                    } else {
                        FenrirEmptyShelfCell(titleMaxLines, i)
                    }
                }
            }
            // Fenrir (Luxury): the cabinet base right under the last row
            if (lux) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = { "lux_base" }) { LuxBase() }
            }
            // MugiVerse: a short category still scrolls far enough to tuck the header away, so the
            // count, Sort and chips can always come up clear of the island and every shelf can sit at
            // the same height as its neighbours while switching (no jump)
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && header != null && !lux && mugiMinFill > 0.dp) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = { "mugi_min_fill" }) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(mugiMinFill))
                }
            }
        }
        }
    }
}

/**
 * Invisible trailing item that fires [onLoadMore] when it enters composition (scrolled to end).
 * Keyed on [loadKey] (the per-category pagination generation) so it re-fires on every fetched page
 * even when in-memory filters hid the whole page, so a filtered-out page can't dead-end the
 * category. The key stops changing once the category is exhausted. No-op when [onLoadMore] null.
 */
internal fun LazyGridScope.loadMoreSentinel(loadKey: Long, onLoadMore: (() -> Unit)?) {
    if (onLoadMore == null) return
    item(
        span = { GridItemSpan(maxLineSpan) },
        contentType = { "library_load_more" },
    ) {
        LaunchedEffect(loadKey) { onLoadMore() }
    }
}

internal fun LazyListScope.loadMoreSentinel(loadKey: Long, onLoadMore: (() -> Unit)?) {
    if (onLoadMore == null) return
    item(contentType = "library_load_more") {
        LaunchedEffect(loadKey) { onLoadMore() }
    }
}

internal fun LazyGridScope.globalSearchItem(
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
) {
    if (!searchQuery.isNullOrEmpty()) {
        item(
            span = { GridItemSpan(maxLineSpan) },
            contentType = { "library_global_search_item" },
        ) {
            GlobalSearchItem(
                searchQuery = searchQuery,
                onClick = onGlobalSearchClicked,
            )
        }
    }
}
