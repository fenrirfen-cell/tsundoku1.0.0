package eu.kanade.presentation.updates

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import eu.kanade.presentation.components.mugiReadScreenBackground
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.manga.components.ChapterDownloadAction
import eu.kanade.presentation.manga.components.MangaBottomActionMenu
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.updates.UpdatesFilter
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import eu.kanade.tachiyomi.ui.updates.UpdatesViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.theme.active
import kotlin.time.Duration.Companion.seconds

@Composable
fun UpdateScreen(
    state: UpdatesViewModel.State,
    snackbarHostState: SnackbarHostState,
    showFilterChips: Boolean = true,
    lastUpdated: Long,
    onClickCover: (UpdatesItem) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
    onCalendarClicked: () -> Unit,
    onUpdateLibrary: () -> Boolean,
    onDownloadChapter: (List<UpdatesItem>, ChapterDownloadAction) -> Unit,
    onMultiBookmarkClicked: (List<UpdatesItem>, bookmark: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<UpdatesItem>, read: Boolean) -> Unit,
    onMultiDeleteClicked: (List<UpdatesItem>) -> Unit,
    onUpdateSelected: (UpdatesItem, Boolean, Boolean) -> Unit,
    onOpenChapter: (UpdatesItem) -> Unit,
    onFilterSelected: (UpdatesFilter) -> Unit = {},
    onFilterClicked: () -> Unit,
    hasActiveFilters: Boolean,
    showAllFilter: Boolean = true,
    showMangaFilter: Boolean = true,
    onToggleGroupByNovel: () -> Unit = {},
    onClickNovelGroup: (Long) -> Unit = {},
    onLoadMore: () -> Unit = {},
    /** New, History and Calendar (Modern). */
    tabs: @Composable () -> Unit = {},
) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        MugiUpdateScreen(
            state, snackbarHostState, showFilterChips, lastUpdated, onClickCover, onSelectAll, onInvertSelection, onUpdateLibrary, onDownloadChapter,
            onMultiBookmarkClicked, onMultiMarkAsReadClicked, onMultiDeleteClicked, onUpdateSelected, onOpenChapter, onFilterSelected, onFilterClicked,
            hasActiveFilters, onToggleGroupByNovel, onLoadMore, tabs,
        )
        return
    }
    BackHandler(enabled = state.selectionMode) {
        onSelectAll(false)
    }
    // MugiVerse: walnut log with gold title, buttons, segmented switch, chips and parchment dates
    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi

    androidx.compose.foundation.layout.Box(
        if (mugi) Modifier.fillMaxSize().mugiReadScreenBackground() else Modifier.fillMaxSize(),
    ) {
    Scaffold(
        containerColor = if (mugi) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = { scrollBehavior ->
            val fenrirTopShown by eu.kanade.presentation.components.FenrirBars.shown.collectAsState()
            androidx.compose.animation.AnimatedVisibility(
                visible = fenrirTopShown || state.selected.isNotEmpty(),
                enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
            ) {
            UpdatesAppBar(
                onCalendarClicked = { onCalendarClicked() },
                onUpdateLibrary = { onUpdateLibrary() },
                onToggleGroupByNovel = onToggleGroupByNovel,
                groupByNovel = state.groupByNovel,
                onFilterClicked = { onFilterClicked() },
                hasFilters = hasActiveFilters,
                actionModeCounter = state.selected.size,
                onSelectAll = { onSelectAll(true) },
                onInvertSelection = { onInvertSelection() },
                onCancelActionMode = { onSelectAll(false) },
                scrollBehavior = scrollBehavior,
                mugi = mugi,
            )
            }
        },
        bottomBar = {
            UpdatesBottomBar(
                selected = state.selected,
                onDownloadChapter = onDownloadChapter,
                onMultiBookmarkClicked = onMultiBookmarkClicked,
                onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                onMultiDeleteClicked = onMultiDeleteClicked,
            )
        },
        snackbarHost = { eu.kanade.presentation.components.FenrirIslandSnackbarHost(snackbarHostState) },
    ) { contentPadding ->
        val fenrirBarsShown by eu.kanade.presentation.components.FenrirBars.shown.collectAsState()
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        when {
            state.isLoading -> LoadingScreen(Modifier.padding(contentPadding))
            else -> {
                val scope = rememberCoroutineScope()
                var isRefreshing by remember { mutableStateOf(false) }
                val fenrirContext = androidx.compose.ui.platform.LocalContext.current

                PullRefresh(
                    refreshing = isRefreshing,
                    onRefresh = {
                        // Fenrir: also check quietly for a new app version.
                        eu.kanade.presentation.library.components.fenrirCheckAppUpdate(fenrirContext)
                        val started = onUpdateLibrary()
                        if (!started) return@PullRefresh
                        scope.launch {
                            // Fake refresh status but hide it after a second as it's a long running task
                            isRefreshing = true
                            delay(1.seconds)
                            isRefreshing = false
                        }
                    },
                    enabled = !state.selectionMode,
                    indicatorPadding = contentPadding,
                ) {
                    val lazyListState = rememberLazyListState()

                    // Trigger loadMore when near end of list
                    LaunchedEffect(lazyListState) {
                        snapshotFlow {
                            val layoutInfo = lazyListState.layoutInfo
                            val totalItems = layoutInfo.totalItemsCount
                            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            lastVisible to totalItems
                        }.collect { (lastVisible, totalItems) ->
                            if (totalItems > 0 && lastVisible >= totalItems - 3) {
                                onLoadMore()
                            }
                        }
                    }

                    // MugiVerse: the title bar is see-through, so the list may not show under it (owner, Dec 24)
                    val under = with(androidx.compose.ui.platform.LocalDensity.current) { contentPadding.calculateTopPadding().toPx() }
                    FastScrollLazyColumn(
                        modifier = if (mugi) Modifier.drawWithContent { clipRect(top = under) { this@drawWithContent.drawContent() } } else Modifier,
                        // MugiVerse: the page runs behind the island, so leave room to scroll past it
                        contentPadding = if (mugi) {
                            val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
                            androidx.compose.foundation.layout.PaddingValues(
                                start = contentPadding.calculateStartPadding(dir),
                                top = contentPadding.calculateTopPadding(),
                                end = contentPadding.calculateEndPadding(dir),
                                bottom = contentPadding.calculateBottomPadding() + 112.dp +
                                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                            )
                        } else {
                            contentPadding
                        },
                        state = lazyListState,
                    ) {
                        // Fenrir: New chapters / Calendar switch (the calendar lives here now).
                        if (mugi) {
                            item(key = "fenrir_switch") {
                                eu.kanade.presentation.components.MugiReadSegmented(
                                    labels = listOf("New chapters", "Calendar"),
                                    icons = listOf(Icons.Outlined.NewReleases, Icons.Outlined.CalendarMonth),
                                    selected = 0,
                                    onSelect = { if (it == 1) onCalendarClicked() },
                                )
                            }
                        } else
                        item(key = "fenrir_switch") {
                            eu.kanade.presentation.components.FenrirSegmentSwitch(
                                labels = listOf("New chapters", "Calendar"),
                                selected = 0,
                                onSelect = { if (it == 1) onCalendarClicked() },
                                icons = listOf(
                                    Icons.Outlined.NewReleases,
                                    Icons.Outlined.CalendarMonth,
                                ),
                            )
                        }
                        if (showFilterChips && mugi) {
                            item(key = "filter_chips") {
                                // owner Dec 17: same as History — All, Manga, Novel, Manhwa, Manhua, compact on one row
                                val chips = buildList {
                                    if (showAllFilter) add("All" to UpdatesFilter.ALL)
                                    if (showMangaFilter) add(stringResource(TDMR.strings.label_manga) to UpdatesFilter.MANGA)
                                    add("Novel" to UpdatesFilter.NOVELS)
                                    if (showMangaFilter) {
                                        add("Manhwa" to UpdatesFilter.MANHWA)
                                        add("Manhua" to UpdatesFilter.MANHUA)
                                    }
                                }
                                androidx.compose.foundation.layout.Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                ) {
                                    chips.forEach { (label, f) ->
                                        eu.kanade.presentation.components.MugiReadChip(
                                            label, state.filter == f, compact = true,
                                            modifier = Modifier.weight(label.length + 3f),
                                        ) { onFilterSelected(f) }
                                    }
                                }
                            }
                        } else if (showFilterChips) {
                            item(key = "filter_chips") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (showAllFilter) {
                                        FilterChip(
                                            selected = state.filter == UpdatesFilter.ALL,
                                            onClick = { onFilterSelected(UpdatesFilter.ALL) },
                                            label = { Text(stringResource(MR.strings.all)) },
                                        )
                                    }
                                    if (showMangaFilter) {
                                        FilterChip(
                                            selected = state.filter == UpdatesFilter.MANGA,
                                            onClick = { onFilterSelected(UpdatesFilter.MANGA) },
                                            label = { Text(stringResource(TDMR.strings.label_manga)) },
                                        )
                                    }
                                    FilterChip(
                                        selected = state.filter == UpdatesFilter.NOVELS,
                                        onClick = { onFilterSelected(UpdatesFilter.NOVELS) },
                                        label = { Text(stringResource(TDMR.strings.label_novels)) },
                                    )
                                }
                            }
                        }

                        updatesLastUpdatedItem(lastUpdated, mugi)

                        if (state.items.isEmpty()) {
                            item(key = "empty_state") {
                                // Use Box without verticalScroll for LazyColumn compatibility
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 64.dp),
                                    contentAlignment = androidx.compose.ui.Alignment.Center,
                                ) {
                                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                                        eu.kanade.presentation.components.MugiReadEmpty(
                                            title = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) "All caught up" else "Calm seas",
                                            message = "No new chapters yet. Pull down to check your library for updates.",
                                            scrollable = false,
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(MR.strings.information_no_recent),
                                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        } else if (state.groupByNovel) {
                            // Show updates grouped by novel
                            updatesNovelGroups(
                                groups = state.getNovelGroups(),
                                onClickGroup = onClickNovelGroup,
                            )
                        } else {
                            // Show individual chapter updates
                            updatesUiItems(
                                uiModels = state.getUiModel(),
                                selectionMode = state.selectionMode,
                                onUpdateSelected = onUpdateSelected,
                                onClickCover = onClickCover,
                                onClickUpdate = onOpenChapter,
                                onDownloadChapter = onDownloadChapter,
                                mugi = mugi,
                            )
                        }
                        if (mugi) {
                            item(key = "mugi-bottom-room") { androidx.compose.foundation.layout.Spacer(Modifier.height(112.dp)) }
                        }
                    }
                }
            }
        }
            eu.kanade.presentation.components.FenrirScrollPill(
            label = "Updates",
            visible = false && !fenrirBarsShown && state.selected.isEmpty(),
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter),
            actions = listOf(androidx.compose.material.icons.Icons.Outlined.CalendarMonth to { onCalendarClicked() }, androidx.compose.material.icons.Icons.Outlined.Refresh to { onUpdateLibrary(); Unit }),
        )
        }
    }
    }
}

@Composable
private fun UpdatesAppBar(
    onCalendarClicked: () -> Unit,
    onUpdateLibrary: () -> Unit,
    onToggleGroupByNovel: () -> Unit,
    groupByNovel: Boolean,
    onFilterClicked: () -> Unit,
    hasFilters: Boolean,
    // For action mode
    actionModeCounter: Int,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onCancelActionMode: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    mugi: Boolean = false,
) {
    AppBar(
        modifier = modifier,
        title = stringResource(MR.strings.label_recent_updates),
        backgroundColor = if (mugi && actionModeCounter == 0) androidx.compose.ui.graphics.Color.Transparent else null,
        titleContent = if (mugi) {
            { eu.kanade.presentation.components.MugiScreenTitle("Updates") }
        } else {
            null
        },
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_filter),
                        icon = Icons.Outlined.FilterList,
                        iconTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current,
                        onClick = onFilterClicked,
                    ),
                    AppBar.Action(
                        title = if (groupByNovel) "List View" else "Group by Novel",
                        icon = if (groupByNovel) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                        onClick = onToggleGroupByNovel,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_view_upcoming),
                        icon = Icons.Outlined.CalendarMonth,
                        onClick = onCalendarClicked,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_update_library),
                        icon = Icons.Outlined.Refresh,
                        onClick = onUpdateLibrary,
                    ),
                ),
            )
        },
        actionModeCounter = actionModeCounter,
        onCancelActionMode = onCancelActionMode,
        actionModeActions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_all),
                        icon = Icons.Outlined.SelectAll,
                        onClick = onSelectAll,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_inverse),
                        icon = Icons.Outlined.FlipToBack,
                        onClick = onInvertSelection,
                    ),
                ),
            )
        },
        scrollBehavior = scrollBehavior,
    )
}

@Composable
internal fun UpdatesBottomBar(
    selected: List<UpdatesItem>,
    onDownloadChapter: (List<UpdatesItem>, ChapterDownloadAction) -> Unit,
    onMultiBookmarkClicked: (List<UpdatesItem>, bookmark: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<UpdatesItem>, read: Boolean) -> Unit,
    onMultiDeleteClicked: (List<UpdatesItem>) -> Unit,
) {
    MangaBottomActionMenu(
        visible = selected.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
        onBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected, true)
        }.takeIf { selected.fastAny { !it.update.bookmark } },
        onRemoveBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected, false)
        }.takeIf { selected.fastAll { it.update.bookmark } },
        onMarkAsReadClicked = {
            onMultiMarkAsReadClicked(selected, true)
        }.takeIf { selected.fastAny { !it.update.read } },
        onMarkAsUnreadClicked = {
            onMultiMarkAsReadClicked(selected, false)
        }.takeIf { selected.fastAny { it.update.read || it.update.lastPageRead > 0L } },
        onDownloadClicked = {
            onDownloadChapter(selected, ChapterDownloadAction.START)
        }.takeIf {
            selected.fastAny { it.downloadStateProvider() != Download.State.DOWNLOADED }
        },
        onDeleteClicked = {
            onMultiDeleteClicked(selected)
        }.takeIf { selected.fastAny { it.downloadStateProvider() == Download.State.DOWNLOADED } },
    )
}

sealed interface UpdatesUiModel {
    data class Header(val date: LocalDate) : UpdatesUiModel
    data class Item(val item: UpdatesItem) : UpdatesUiModel
}
