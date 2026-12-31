package eu.kanade.presentation.updates

import androidx.compose.material.icons.outlined.ViewAgenda
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopBar
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.FenrirBars
import eu.kanade.presentation.components.FenrirIslandSnackbarHost
import eu.kanade.presentation.components.MugiCardWords
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiLineInk
import eu.kanade.presentation.components.MugiSoft
import eu.kanade.presentation.components.MugiWhite
import eu.kanade.presentation.more.settings.MugiChangePage
import eu.kanade.presentation.more.settings.MugiChangePageHost
import eu.kanade.presentation.more.settings.MugiGlassPage
import eu.kanade.tachiyomi.vault.Vault
import eu.kanade.presentation.components.MugiGlowCard
import eu.kanade.presentation.components.MugiGlowCover
import eu.kanade.presentation.components.MugiPageTitle
import eu.kanade.presentation.components.MugiPart
import eu.kanade.presentation.components.MugiPills
import eu.kanade.presentation.components.MugiReadEmpty
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiReadScreenBackground
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.manga.components.ChapterDownloadAction
import eu.kanade.presentation.manga.components.ChapterDownloadIndicator
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.updates.UpdatesFilter
import eu.kanade.tachiyomi.ui.updates.UpdatesItem
import eu.kanade.tachiyomi.ui.updates.UpdatesViewModel
import eu.kanade.tachiyomi.util.lang.toLocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.theme.active
import kotlin.time.Duration.Companion.seconds

/** The new chapters of one book on one day (or of all days, with "One card per book"). */
private class BookUpdates(val key: String, val items: List<UpdatesItem>) {
    val first = items.first().update
    val fresh = items.count { !it.update.read }
    val selected = items.any { it.selected }
}

/**
 * Updates › New (owner-approved mockup, Dec 24): one card per book and day in the colors of its cover. A card with more
 * chapters opens to show them; holding one selects it, like before.
 */
@Composable
internal fun MugiUpdateScreen(
    state: UpdatesViewModel.State,
    snackbarHostState: SnackbarHostState,
    showFilterChips: Boolean,
    lastUpdated: Long,
    onClickCover: (UpdatesItem) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
    onUpdateLibrary: () -> Boolean,
    onDownloadChapter: (List<UpdatesItem>, ChapterDownloadAction) -> Unit,
    onMultiBookmarkClicked: (List<UpdatesItem>, bookmark: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<UpdatesItem>, read: Boolean) -> Unit,
    onMultiDeleteClicked: (List<UpdatesItem>) -> Unit,
    onUpdateSelected: (UpdatesItem, Boolean, Boolean) -> Unit,
    onOpenChapter: (UpdatesItem) -> Unit,
    onFilterSelected: (UpdatesFilter) -> Unit,
    onFilterClicked: () -> Unit,
    hasActiveFilters: Boolean,
    onToggleGroupByNovel: () -> Unit,
    onLoadMore: () -> Unit,
    tabs: @Composable () -> Unit,
) {
    BackHandler(enabled = state.selectionMode) { onSelectAll(false) }
    var open by remember { mutableStateOf(emptySet<String>()) }
    val cards = remember(state.items, state.groupByNovel) {
        // by day, then by book, both newest first (that's how they come)
        if (state.groupByNovel) listOf<Pair<LocalDate?, List<BookUpdates>>>(null to state.items.groupBy { it.update.mangaId }.map { (id, l) -> BookUpdates("all-$id", l) })
        else state.items.groupBy { it.update.dateFetch.toLocalDate() }.map { (day, all) -> day to all.groupBy { it.update.mangaId }.map { (id, l) -> BookUpdates("$day-$id", l) } }
    }
    val vaultOpen by Vault.unlocked.collectAsState()
    MugiChangePageHost(MugiChangePage.Page.UPDATES)
    // the regular side is in the glass look, so its theme shows here too
    MugiGlassPage { Box(Modifier.fillMaxSize().then(if (vaultOpen) Modifier.mugiReadScreenBackground() else Modifier)) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { scrollBehavior ->
                val shown by FenrirBars.shown.collectAsState()
                AnimatedVisibility(shown || state.selectionMode, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column {
                        if (!state.selectionMode) {
                            MugiTopBar(
                                title = "Updates",
                                line = if (lastUpdated > 0) "Checked " + relativeTimeSpanString(lastUpdated).replaceFirstChar { it.lowercase() } else "Not checked yet",
                                left = MugiTopAction(Icons.Outlined.Refresh, stringResource(MR.strings.action_update_library)) { onUpdateLibrary() },
                                menu = { close ->
                                    MugiMenuRow(stringResource(MR.strings.action_filter), Icons.Outlined.FilterList, on = hasActiveFilters) { close(); onFilterClicked() }
                                    MugiMenuRow(if (state.groupByNovel) "Show day by day" else "One card per book", Icons.Outlined.ViewAgenda) { close(); onToggleGroupByNovel() }
                                    if (!vaultOpen) MugiMenuRow("Change this page", Icons.Outlined.Tune) { close(); MugiChangePage.show(MugiChangePage.Page.UPDATES) }
                                    eu.kanade.presentation.vault.MugiKeepClosedRows(close)
                                },
                            )
                        } else AppBar(
                            title = null,
                            backgroundColor = Color.Transparent,
                            actionModeCounter = state.selected.size,
                            onCancelActionMode = { onSelectAll(false) },
                            actionModeActions = {
                                AppBarActions(
                                    listOf(
                                        AppBar.Action(title = stringResource(MR.strings.action_select_all), icon = Icons.Outlined.SelectAll, onClick = { onSelectAll(true) }),
                                        AppBar.Action(title = stringResource(MR.strings.action_select_inverse), icon = Icons.Outlined.FlipToBack, onClick = onInvertSelection),
                                    ),
                                )
                            },
                            scrollBehavior = scrollBehavior,
                        )
                        if (!state.selectionMode) {
                            tabs()
                            if (showFilterChips) {
                                val kinds = listOf("All" to UpdatesFilter.ALL, "Manga" to UpdatesFilter.MANGA, "Novel" to UpdatesFilter.NOVELS, "Manhwa" to UpdatesFilter.MANHWA, "Manhua" to UpdatesFilter.MANHUA)
                                MugiPills(kinds.map { it.first }, { state.filter == kinds[it].second }, { onFilterSelected(kinds[it].second) }, Modifier.padding(top = 8.dp, bottom = 2.dp))
                            }
                        }
                    }
                }
            },
            bottomBar = {
                UpdatesBottomBar(state.selected, onDownloadChapter, onMultiBookmarkClicked, onMultiMarkAsReadClicked, onMultiDeleteClicked)
            },
            snackbarHost = { FenrirIslandSnackbarHost(snackbarHostState) },
        ) { contentPadding ->
            if (state.isLoading) {
                LoadingScreen(Modifier.padding(contentPadding))
                return@Scaffold
            }
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            var refreshing by remember { mutableStateOf(false) }
            PullRefresh(
                refreshing = refreshing,
                onRefresh = {
                    // also check quietly for a new app version
                    eu.kanade.presentation.library.components.fenrirCheckAppUpdate(context)
                    if (onUpdateLibrary()) scope.launch {
                        // it's a long task: the circle only shows that it started
                        refreshing = true
                        delay(1.seconds)
                        refreshing = false
                    }
                },
                enabled = !state.selectionMode,
                indicatorPadding = contentPadding,
            ) {
                val list = rememberLazyListState()
                LaunchedEffect(list) {
                    snapshotFlow { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to list.layoutInfo.totalItemsCount }
                        .collect { (last, total) -> if (total > 0 && last >= total - 3) onLoadMore() }
                }
                FastScrollLazyColumn(
                    modifier = Modifier.mugiUnderTop(contentPadding),
                    contentPadding = mugiIslandPadding(contentPadding),
                    state = list,
                ) {
                    if (state.items.isEmpty()) item(key = "empty") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
                            MugiReadEmpty(title = "All caught up", message = "No new chapters yet. Pull down to check your library for updates.", scrollable = false)
                        }
                    }
                    cards.forEach { (day, books) ->
                        if (day != null) item(key = "day-$day", contentType = "day") { MugiPart(relativeDateText(day)) }
                        items(books, key = { it.key }, contentType = { "book" }) { b ->
                            BookCard(
                                b, open = b.key in open, selecting = state.selectionMode,
                                onToggle = { open = if (b.key in open) open - b.key else open + b.key },
                                onOpenChapter = onOpenChapter, onClickCover = onClickCover, onDownload = onDownloadChapter,
                                onSelect = { item, on, held -> onUpdateSelected(item, on, held) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    } }
}

/** Nothing of a list shows under a see-through top bar. */
@Composable
internal fun Modifier.mugiUnderTop(padding: PaddingValues): Modifier {
    val top = with(LocalDensity.current) { padding.calculateTopPadding().toPx() }
    return drawWithContent { clipRect(top = top) { this@drawWithContent.drawContent() } }
}

/** Room to scroll the last card up above the bar at the bottom. */
@Composable
internal fun mugiIslandPadding(padding: PaddingValues): PaddingValues = PaddingValues(
    top = padding.calculateTopPadding(),
    bottom = padding.calculateBottomPadding() + 116.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(
    book: BookUpdates,
    open: Boolean,
    selecting: Boolean,
    onToggle: () -> Unit,
    onOpenChapter: (UpdatesItem) -> Unit,
    onClickCover: (UpdatesItem) -> Unit,
    onDownload: (List<UpdatesItem>, ChapterDownloadAction) -> Unit,
    onSelect: (UpdatesItem, Boolean, Boolean) -> Unit,
    modifier: Modifier,
) {
    val single = book.items.singleOrNull()
    val selectAll = { val on = !book.selected; book.items.forEach { onSelect(it, on, false) } }
    Column(modifier) {
        MugiGlowCard(
            onClick = { if (selecting) selectAll() else if (single != null) onOpenChapter(single) else onToggle() },
            onLongClick = { if (single != null) onSelect(single, !single.selected, true) else selectAll() },
            label = if (single != null) "Read" else if (open) "Hide the chapters" else "Show the chapters",
            selected = book.selected, dim = book.fresh == 0,
            picture = { MugiGlowCover(book.first.coverData) },
        ) {
            MangaCover.Book(
                data = book.first.coverData, shape = RoundedCornerShape(11.dp), modifier = Modifier.width(60.dp),
                onClick = { onClickCover(book.items.first()) }.takeIf { !selecting },
            )
            MugiCardWords(book.first.mangaTitle) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (book.fresh > 0) Text("${book.fresh} new", color = MugiScreenColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (book.fresh > 0) Text(" · ", color = MugiLineInk, fontSize = 15.sp)
                    Text(
                        MugiUpdateWords.chapters(book.items.reversed().map { it.update.chapterName }), color = MugiLineInk, fontSize = 15.sp, lineHeight = 19.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (single != null) ReadSoFar(single)
            }
            Download(book.items, selecting, onDownload)
        }
        AnimatedVisibility(open && single == null) {
            Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, bottom = 6.dp)) {
                book.items.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(16.dp)).background(if (item.selected) MugiScreenColors.Accent.copy(alpha = 0.2f) else if (MugiGlass.light) Color(0x80FFFFFF) else Color(0x12FFFFFF))
                            .combinedClickable(
                                onClickLabel = "Read", onLongClick = { onSelect(item, !item.selected, true) },
                                onClick = { if (selecting) onSelect(item, !item.selected, false) else onOpenChapter(item) },
                            ).heightIn(min = 52.dp).padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!item.update.read) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(MugiScreenColors.Accent))
                            Spacer(Modifier.width(9.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (item.update.bookmark) { Icon(Icons.Filled.Bookmark, "Bookmarked", tint = MugiScreenColors.Accent, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(4.dp)) }
                                Text(item.update.chapterName, color = if (item.update.read) (if (MugiGlass.light) MugiGlass.soft else Color(0xFF9AA7B6)) else MugiWhite, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            ReadSoFar(item)
                        }
                        Download(listOf(item), selecting, onDownload)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadSoFar(item: UpdatesItem) {
    val at = item.update.lastPageRead.takeIf { !item.update.read && it > 0 } ?: return
    Text(
        if (item.isNovel) stringResource(tachiyomi.i18n.novel.TDMR.strings.chapter_progress_novel, at.toInt()) else stringResource(MR.strings.chapter_progress, at + 1),
        color = MugiSoft, fontSize = 13.sp, maxLines = 1,
    )
}

/** Downloads every chapter on the card; it shows how far all of them are together. */
@Composable
private fun Download(items: List<UpdatesItem>, selecting: Boolean, onDownload: (List<UpdatesItem>, ChapterDownloadAction) -> Unit) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (MugiGlass.light) MugiGlass.line else Color(0x21FFFFFF)))
        CompositionLocalProvider(LocalContentColor provides MugiWhite) {
            ChapterDownloadIndicator(
                enabled = !selecting,
                downloadStateProvider = {
                    val all = items.map { it.downloadStateProvider() }
                    when {
                        all.all { it == Download.State.DOWNLOADED } -> Download.State.DOWNLOADED
                        all.any { it == Download.State.DOWNLOADING } -> Download.State.DOWNLOADING
                        all.any { it == Download.State.QUEUE } -> Download.State.QUEUE
                        all.any { it == Download.State.ERROR } -> Download.State.ERROR
                        else -> Download.State.NOT_DOWNLOADED
                    }
                },
                downloadProgressProvider = { items.sumOf { if (it.downloadStateProvider() == Download.State.DOWNLOADED) 100 else it.downloadProgressProvider() } / items.size },
                onClick = { action ->
                    val which = if (action == ChapterDownloadAction.DELETE) items else items.filter { it.downloadStateProvider() != Download.State.DOWNLOADED }
                    if (which.isNotEmpty()) onDownload(which, action)
                },
            )
        }
    }
}
