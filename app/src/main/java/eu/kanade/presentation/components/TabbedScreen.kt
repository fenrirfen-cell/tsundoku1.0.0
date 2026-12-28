package eu.kanade.presentation.components

import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.icerock.moko.resources.StringResource
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.TabText
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun TabbedScreen(
    titleRes: StringResource,
    tabs: List<TabContent>,
    state: PagerState = rememberPagerState { tabs.size },
    searchQuery: String? = null,
    onChangeSearchQuery: (String?) -> Unit = {},
    /** Fenrir: (section, kind) per tab, e.g. ("Sources", "Novel"); shown as a switch + small toggle. */
    sectionOf: ((Int) -> Pair<String, String>)? = null,
    /** A page of its own, with a way back. */
    navigateUp: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // MugiVerse Browse: walnut background, serif title, gold capsule tabs and Novel / Manga pills
    val mugi = sectionOf != null && eu.kanade.tachiyomi.EmbeddedHost.isMugi

    androidx.compose.foundation.layout.Box(
        if (mugi) Modifier.fillMaxSize().mugiBrowseBackground() else Modifier.fillMaxSize(),
    ) {
    // MugiVerse Browse (owner request Dec 19, mockup approved): the title, the section switch and Manga | Novels slide
    // away as you scroll down and come back as soon as you scroll up, so the sources list gets the screen.
    val collapse = remember { MugiCollapsingHeader() }
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    androidx.compose.runtime.LaunchedEffect(state.currentPage, searchQuery) { collapse.offset = 0f }
    Scaffold(
        modifier = if (mugi && searchQuery == null) Modifier.nestedScroll(collapse.connection) else Modifier,
        containerColor = if (mugi) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = {
          androidx.compose.foundation.layout.Box(if (mugi) collapse.modifier(statusTop) else Modifier) {
          Column {
            val tab = tabs[state.currentPage]
            val searchEnabled = tab.searchEnabled

            SearchToolbar(
                titleContent = { if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && mugi) MugiPageTitle(stringResource(titleRes), tab.line) else if (mugi) MugiBrowseTitle(stringResource(titleRes)) else AppBarTitle(stringResource(titleRes)) },
                backgroundColor = if (mugi) androidx.compose.ui.graphics.Color.Transparent else null,
                navigateUp = navigateUp,
                searchEnabled = searchEnabled,
                searchQuery = if (searchEnabled) searchQuery else null,
                onChangeSearchQuery = onChangeSearchQuery,
                actions = { AppBarActions(tab.actions) },
            )
            if (mugi) BrowseSwitches(tabs, state, sectionOf!!, mugi)
          }
          }
        },
        snackbarHost = { eu.kanade.presentation.components.FenrirIslandSnackbarHost(snackbarHostState) },
    ) { contentPadding ->
        Column(
            modifier = Modifier.padding(
                top = contentPadding.calculateTopPadding(),
                start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
                end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
            ),
        ) {
            if (sectionOf != null && !mugi) {
                BrowseSwitches(tabs, state, sectionOf, mugi)
            } else if (sectionOf != null) {
                // (MugiVerse: drawn in the collapsing header above)
            } else {
                // Fenrir: tabs as one glass switch (scrolls sideways when there are many).
                FenrirSegmentSwitch(
                    labels = tabs.map { stringResource(it.titleRes) },
                    selected = state.currentPage,
                    onSelect = { index -> scope.launch { state.animateScrollToPage(index) } },
                    badges = tabs.map { it.badgeNumber },
                    modifier = Modifier.zIndex(1f),
                )
            }

            HorizontalPager(
                modifier = Modifier.fillMaxSize(),
                state = state,
                verticalAlignment = Alignment.Top,
            ) { page ->
                androidx.compose.runtime.CompositionLocalProvider(tachiyomi.presentation.core.components.LocalToTopActive provides androidx.compose.runtime.remember(page) { androidx.compose.runtime.derivedStateOf { page == state.settledPage } }.value) {
                tabs[page].content(
                    // Fenrir: room under the last row so the island never covers it.
                    PaddingValues(bottom = contentPadding.calculateBottomPadding() + 112.dp),
                    snackbarHostState,
                )
                }
            }
        }
    }
    }
}

data class TabContent(
    val titleRes: StringResource,
    val badgeNumber: Int? = null,
    val searchEnabled: Boolean = false,
    val actions: List<AppBar.AppBarAction> = listOf(),
    /** The line under "Browse" (Modern). */
    val line: String? = null,
    val content: @Composable (contentPadding: PaddingValues, snackbarHostState: SnackbarHostState) -> Unit,
)

/** Fenrir / MugiVerse Browse: "Sources | Extensions | Migrate" switch, then the Manga / Novels toggle. */
@Composable
private fun BrowseSwitches(
    tabs: List<TabContent>,
    state: PagerState,
    sectionOf: (Int) -> Pair<String, String>,
    mugi: Boolean,
) {
    val scope = rememberCoroutineScope()
                val pairs = tabs.indices.map(sectionOf)
                val sections = pairs.map { it.first }.distinct()
                val (curSection, curKind) = pairs[state.currentPage.coerceIn(0, pairs.lastIndex)]
                val onSection: (Int) -> Unit = { i ->
                    val target = pairs.indexOfFirst { it.first == sections[i] && it.second == curKind }
                        .takeIf { it >= 0 } ?: pairs.indexOfFirst { it.first == sections[i] }
                    scope.launch { state.animateScrollToPage(target) }
                }
                val sectionBadges = sections.map { sec ->
                    tabs.indices.filter { pairs[it].first == sec }.sumOf { tabs[it].badgeNumber ?: 0 }
                }
                if (mugi) {
                    MugiBrowseTabs(sections, sections.indexOf(curSection), onSection, sectionBadges, Modifier.zIndex(1f))
                } else {
                    FenrirSegmentSwitch(
                        labels = sections,
                        selected = sections.indexOf(curSection),
                        onSelect = onSection,
                        badges = sectionBadges,
                        modifier = Modifier.zIndex(1f),
                    )
                }
                val kindTabs = tabs.indices.filter { pairs[it].first == curSection }
                if (kindTabs.size > 1 && mugi) {
                    MugiKindFilter(
                        labels = kindTabs.map { pairs[it].second },
                        selected = kindTabs.indexOf(state.currentPage),
                        onSelect = { i -> scope.launch { state.animateScrollToPage(kindTabs[i]) } },
                        badges = kindTabs.map { tabs[it].badgeNumber },
                    )
                } else if (kindTabs.size > 1) {
                    FenrirKindToggle(
                        labels = kindTabs.map { pairs[it].second },
                        badges = kindTabs.map { tabs[it].badgeNumber },
                        selected = kindTabs.indexOf(state.currentPage),
                        onSelect = { i -> scope.launch { state.animateScrollToPage(kindTabs[i]) } },
                    )
                }
}

/**
 * Collapsing Browse header (enter-always): scrolling the list down slides the header up out of view (it stops at the
 * status bar), any upward scroll brings it straight back. The list itself never jumps: the header simply gives back
 * the space it used.
 */
private class MugiCollapsingHeader {
    var offset by androidx.compose.runtime.mutableFloatStateOf(0f)
    var heightPx = 0f
    private var minPx = 0f

    val connection = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPreScroll(
            available: androidx.compose.ui.geometry.Offset,
            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
        ): androidx.compose.ui.geometry.Offset {
            val range = (heightPx - minPx).coerceAtLeast(0f)
            if (range <= 0f || available.y == 0f) return androidx.compose.ui.geometry.Offset.Zero
            val before = offset
            offset = (offset + available.y).coerceIn(-range, 0f)
            return androidx.compose.ui.geometry.Offset(0f, offset - before)
        }
    }

    /** Keeps the status bar strip (never pushes the list under the clock) and fades the header out as it goes. */
    fun modifier(statusTop: androidx.compose.ui.unit.Dp): Modifier = Modifier
        .clipToBounds()
        .layout { measurable, constraints ->
            val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
            heightPx = p.height.toFloat()
            minPx = statusTop.toPx().coerceAtMost(heightPx)
            val shown = (p.height + offset).toInt().coerceIn(minPx.toInt(), p.height)
            layout(p.width, shown) { p.place(0, shown - p.height) }
        }
        .graphicsLayer {
            val range = (heightPx - minPx).coerceAtLeast(1f)
            alpha = (1f + offset / range).coerceIn(0f, 1f)
        }
}
