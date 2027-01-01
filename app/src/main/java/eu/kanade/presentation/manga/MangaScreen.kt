package eu.kanade.presentation.manga

import tachiyomi.presentation.core.util.collectAsState as mugiAsState
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.presentation.core.components.withToTop
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import eu.kanade.presentation.components.mugiBackdrop
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastMap
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.manga.components.ChapterDownloadAction
import eu.kanade.presentation.manga.components.ChapterHeader
import eu.kanade.presentation.manga.components.ExpandableMangaDescription
import eu.kanade.presentation.manga.components.MangaActionRow
import eu.kanade.presentation.manga.components.MangaBottomActionMenu
import eu.kanade.presentation.manga.components.MangaChapterListItem
import eu.kanade.presentation.manga.components.MangaInfoBox
import eu.kanade.presentation.manga.components.MangaToolbar
import eu.kanade.presentation.manga.components.MissingChapterCountListItem
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.source.getNameForMangaInfo
import eu.kanade.tachiyomi.ui.manga.ChapterList
import eu.kanade.tachiyomi.ui.manga.MangaViewModel
import eu.kanade.tachiyomi.util.chapter.getNextUnread
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.missingChaptersCount
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.components.VerticalFastScroller
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.shouldExpandFAB
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Instant

@Composable
fun MangaScreen(
    state: MangaViewModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    isTabletUi: Boolean,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,

    // For tags menu
    onTagSearch: (String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onToggleChapterOrder: () -> Unit = {},
    onChapterOrderForAll: () -> Unit = {},
    onRefresh: () -> Unit,
    onForceRefresh: (() -> Unit)? = null,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditFetchIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onSimilarNovelsClicked: (() -> Unit)?,
    onFindDuplicatesClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,
    onEditClicked: (() -> Unit)? = null,
    onClearCustomInfoClicked: (() -> Unit)? = null,
    onTranslateClicked: (() -> Unit)? = null,
    onTranslateDownloadedClicked: (() -> Unit)? = null,
    onExportEpubClicked: (() -> Unit)? = null,
    onSearchChaptersClicked: (() -> Unit)? = null,
    onWordCountClicked: (() -> Unit)? = null,
    showSourceName: Boolean = true,
    onToggleSourceNameVisibility: (() -> Unit)? = null,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,
    onMultiRemoveFromDbClicked: (List<Chapter>) -> Unit,
    onMultiDeleteTranslationClicked: (List<Chapter>) -> Unit,
    onTranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,
    onRetranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,

    // For chapter swipe
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
) {
    val mugiPrivateMode by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    // the private look only while the Private Library is open (owner, Dec 17). On the regular side a private book looks
    // like any other, so the page never gives it away (Dec 27); one read on its own there keeps the regular look too.
    // right away, so the page never starts in the other side's look
    if (MugiBook.secret.value != mugiPrivateMode) MugiBook.secret.value = mugiPrivateMode
    // the page in its cover's colors; put back when you leave, so nothing outside the book page takes them
    val coverColors by androidx.compose.runtime.remember {
        uy.kohesive.injekt.Injekt.get<eu.kanade.domain.ui.UiPreferences>().coverColors
    }.mugiAsState()
    val coverTint = eu.kanade.presentation.components.rememberCoverTint(
        state.manga.asMangaCover(),
        enabled = coverColors && MugiBook.modern,
    )
    androidx.lifecycle.compose.LifecycleStartEffect(coverTint) {
        MugiBook.tint.value = coverTint
        onStopOrDispose { if (MugiBook.tint.value === coverTint) MugiBook.tint.value = null }
    }
    val context = LocalContext.current
    val onCopyTagToClipboard: (tag: String) -> Unit = {
        if (it.isNotEmpty()) {
            context.copyToClipboard(it, it)
        }
    }

    MugiThemed(MugiBook.modern && !mugiPrivateMode) {
    if (!isTabletUi) {
        MangaScreenSmallImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            nextUpdate = nextUpdate,
            chapterSwipeStartAction = chapterSwipeStartAction,
            chapterSwipeEndAction = chapterSwipeEndAction,
            navigateUp = navigateUp,
            onChapterClicked = onChapterClicked,
            onDownloadChapter = onDownloadChapter,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onWebViewClicked = onWebViewClicked,
            onWebViewLongClicked = onWebViewLongClicked,
            onTrackingClicked = onTrackingClicked,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterClicked = onFilterButtonClicked,
            onToggleChapterOrder = onToggleChapterOrder,
            onChapterOrderForAll = onChapterOrderForAll,
            onRefresh = onRefresh,
            onForceRefresh = onForceRefresh,
            onContinueReading = onContinueReading,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onDownloadActionClicked = onDownloadActionClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            onMigrateClicked = onMigrateClicked,
            onSimilarNovelsClicked = onSimilarNovelsClicked,
            onFindDuplicatesClicked = onFindDuplicatesClicked,
            onEditNotesClicked = onEditNotesClicked,
            onEditClicked = onEditClicked,
            onClearCustomInfoClicked = onClearCustomInfoClicked,
            onTranslateClicked = onTranslateClicked,
            onTranslateDownloadedClicked = onTranslateDownloadedClicked,
            onExportEpubClicked = onExportEpubClicked,
            onSearchChaptersClicked = onSearchChaptersClicked,
            onWordCountClicked = onWordCountClicked,
            showSourceName = showSourceName,
            onToggleSourceNameVisibility = onToggleSourceNameVisibility,
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
            onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
            onMultiDeleteClicked = onMultiDeleteClicked,
            onMultiRemoveFromDbClicked = onMultiRemoveFromDbClicked,
            onMultiDeleteTranslationClicked = onMultiDeleteTranslationClicked,
            onTranslateSelectedClicked = onTranslateSelectedClicked,
            onRetranslateSelectedClicked = onRetranslateSelectedClicked,
            onChapterSwipe = onChapterSwipe,
            onChapterSelected = onChapterSelected,
            onAllChapterSelected = onAllChapterSelected,
            onInvertSelection = onInvertSelection,
        )
    } else {
        MangaScreenLargeImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            chapterSwipeStartAction = chapterSwipeStartAction,
            chapterSwipeEndAction = chapterSwipeEndAction,
            nextUpdate = nextUpdate,
            navigateUp = navigateUp,
            onChapterClicked = onChapterClicked,
            onDownloadChapter = onDownloadChapter,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onWebViewClicked = onWebViewClicked,
            onWebViewLongClicked = onWebViewLongClicked,
            onTrackingClicked = onTrackingClicked,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterButtonClicked = onFilterButtonClicked,
            onToggleChapterOrder = onToggleChapterOrder,
            onChapterOrderForAll = onChapterOrderForAll,
            onRefresh = onRefresh,
            onForceRefresh = onForceRefresh,
            onContinueReading = onContinueReading,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onDownloadActionClicked = onDownloadActionClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            onMigrateClicked = onMigrateClicked,
            onSimilarNovelsClicked = onSimilarNovelsClicked,
            onFindDuplicatesClicked = onFindDuplicatesClicked,
            onEditNotesClicked = onEditNotesClicked,
            onEditClicked = onEditClicked,
            onClearCustomInfoClicked = onClearCustomInfoClicked,
            onTranslateClicked = onTranslateClicked,
            onTranslateDownloadedClicked = onTranslateDownloadedClicked,
            onExportEpubClicked = onExportEpubClicked,
            onSearchChaptersClicked = onSearchChaptersClicked,
            onWordCountClicked = onWordCountClicked,
            showSourceName = showSourceName,
            onToggleSourceNameVisibility = onToggleSourceNameVisibility,
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
            onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
            onMultiDeleteClicked = onMultiDeleteClicked,
            onMultiRemoveFromDbClicked = onMultiRemoveFromDbClicked,
            onMultiDeleteTranslationClicked = onMultiDeleteTranslationClicked,
            onTranslateSelectedClicked = onTranslateSelectedClicked,
            onRetranslateSelectedClicked = onRetranslateSelectedClicked,
            onChapterSwipe = onChapterSwipe,
            onChapterSelected = onChapterSelected,
            onAllChapterSelected = onAllChapterSelected,
            onInvertSelection = onInvertSelection,
        )
    }
    }
}

@Composable
private fun MangaScreenSmallImpl(
    state: MangaViewModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterClicked: () -> Unit,
    onToggleChapterOrder: () -> Unit = {},
    onChapterOrderForAll: () -> Unit = {},
    onRefresh: () -> Unit,
    onForceRefresh: (() -> Unit)? = null,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onSimilarNovelsClicked: (() -> Unit)?,
    onFindDuplicatesClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,
    onEditClicked: (() -> Unit)?,
    onClearCustomInfoClicked: (() -> Unit)?,
    onTranslateClicked: (() -> Unit)?,
    onTranslateDownloadedClicked: (() -> Unit)?,
    onExportEpubClicked: (() -> Unit)?,
    onSearchChaptersClicked: (() -> Unit)?,
    onWordCountClicked: (() -> Unit)?,
    showSourceName: Boolean,
    onToggleSourceNameVisibility: (() -> Unit)?,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,
    onMultiRemoveFromDbClicked: (List<Chapter>) -> Unit,
    onMultiDeleteTranslationClicked: (List<Chapter>) -> Unit,
    onTranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,
    onRetranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,

    // For chapter swipe
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
) {
    val (chapters, listItem, isAnySelected) = remember(state) {
        Triple(
            first = state.processedChapters,
            second = state.chapterListItems,
            third = state.isAnySelected,
        )
    }

    val chapterListState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    val mugiMiddle = with(androidx.compose.ui.platform.LocalDensity.current) { (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.42f).roundToPx() }
    val context = LocalContext.current
    val scrollActions = remember(listItem, state.chapters, state.manga) {
        chapterScrollActions(
            scope = scrollScope,
            listState = chapterListState,
            headerItems = mugiHeaderItems(state.manga.favorite, tablet = false),
            listItem = listItem,
            nextUnreadId = { state.chapters.getNextUnread(state.manga)?.id },
            onNoTarget = { context.toast(TDMR.strings.manga_no_unread_chapter) },
        )
    }

    BackHandler(enabled = isAnySelected) {
        onAllChapterSelected(false)
    }

    // Fenrir: Chapters / Pages / Bookmarks in the bottom pill.
    var fenrirTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(FenrirBookTab.Chapters) }
    val fenrirOrdered = remember(chapters, state.manga) {
        val list = chapters.map { it.chapter }
        if (state.manga.sortDescending()) list.reversed() else list
    }
    val fenrirTarget = remember(state.chapters, state.manga) { state.chapters.getNextUnread(state.manga) }
    // the glass page (regular side): its story, its anime, and where that stopped
    val glass = MugiBook.glass
    val mugiLink = if (glass) rememberMugiBookLink(state.manga) else null
    val mugiResume = mugiResumeId(fenrirTarget, state.chapters)
    fun mugiGo(chapter: Double) {
        fenrirTab = FenrirBookTab.Chapters
        val at = listItem.indexOfFirst { it is ChapterList.Item && it.chapter.chapterNumber == chapter }
        if (at >= 0) scrollScope.launch { chapterListState.animateScrollToItem(at + mugiHeaderItems(state.manga.favorite, tablet = false), -mugiMiddle) }
    }
    // Fenrir: on the Pages tab the button follows the chapter you pick; Continue asks when you went back.
    var fenrirPicked by remember(state.manga.id) { mutableStateOf<tachiyomi.domain.chapter.model.Chapter?>(null) }
    var fenrirPopup by remember(state.manga.id) { mutableStateOf<String?>(null) }
    var mugiSheet by remember(state.manga.id) { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(fenrirTab) { if (fenrirTab != FenrirBookTab.Pages) fenrirPicked = null }
    // a book you're reading opens at your chapter, once
    var mugiOpened by androidx.compose.runtime.saveable.rememberSaveable(state.manga.id) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(state.manga.id, listItem.isEmpty()) {
        if (!glass || mugiOpened || listItem.isEmpty()) return@LaunchedEffect
        mugiOpened = true
        val at = listItem.indexOfFirst { it is ChapterList.Item && it.id == mugiResume }
        if (at >= 0 && fenrirTab == FenrirBookTab.Chapters) chapterListState.scrollToItem(at + mugiHeaderItems(state.manga.favorite, tablet = false), -mugiMiddle)
    }
    val fenrirContext = androidx.compose.ui.platform.LocalContext.current
    val fenrirContinue = rememberFenrirContinue(state.manga, fenrirOrdered) {
        if (fenrirTarget != null) onContinueReading() else fenrirOrdered.firstOrNull()?.let(onChapterClicked)
    }

    // Modern: the cover's own row has Continue; the bar at the bottom only comes once that row has scrolled away
    val mugiPastTop by remember { derivedStateOf { chapterListState.firstVisibleItemIndex > 0 } }
    val mugiScrolled = with(androidx.compose.ui.platform.LocalDensity.current) { 220.dp.toPx() }
    val readingBackdrop = if (MugiBook.modern) rememberHazeState() else null
    Scaffold(
        contentColor = if (glass) eu.kanade.presentation.components.MugiGlass.ink else androidx.compose.material3.contentColorFor(androidx.compose.material3.MaterialTheme.colorScheme.background),
        modifier = if (glass) Modifier.mugiBackdrop(state.manga.asMangaCover()) else Modifier.mugiBookGlow { if (chapterListState.firstVisibleItemIndex > 0) 0f else 1f - chapterListState.firstVisibleItemScrollOffset / 1600f },
        containerColor = if (MugiBook.modern) Color.Transparent else if (MugiBook.on) MugiBook.Bg else androidx.compose.material3.MaterialTheme.colorScheme.background,
        topBar = {
            val selectedChapterCount = remember(chapters) {
                chapters.count { it.selected }
            }
            val isFirstItemVisible by remember {
                derivedStateOf { chapterListState.firstVisibleItemIndex == 0 }
            }
            val isFirstItemScrolled by remember {
                derivedStateOf { chapterListState.firstVisibleItemScrollOffset > (if (MugiBook.modern) mugiScrolled else 0f) }
            }
            val titleAlpha by animateFloatAsState(
                if (!isFirstItemVisible) 1f else 0f,
                label = "Top Bar Title",
            )
            val backgroundAlpha by animateFloatAsState(
                if (!isFirstItemVisible || isFirstItemScrolled) 1f else 0f,
                label = "Top Bar Background",
            )
            MangaToolbar(
                book = state.manga,
                title = state.manga.title,
                vaultMangaId = state.manga.id.takeIf { state.manga.favorite },
                hasFilters = state.filterActive,
                navigateUp = navigateUp,
                onClickFilter = onFilterClicked,
                onClickShare = onShareClicked,
                onClickDownload = onDownloadActionClicked,
                onClickEditCategory = onEditCategoryClicked,
                onClickRefresh = onRefresh,
                onClickMigrate = onMigrateClicked,
                onClickSimilarNovels = onSimilarNovelsClicked,
                onClickFindDuplicates = onFindDuplicatesClicked,
                onClickEditNotes = onEditNotesClicked,
                onClickEdit = onEditClicked,
                onClickClearCustomInfo = onClearCustomInfoClicked,
                onClickTranslate = onTranslateClicked,
                onClickTranslateDownloaded = onTranslateDownloadedClicked,
                onClickExportEpub = onExportEpubClicked,
                onClickSearchChapters = onSearchChaptersClicked,
                onClickWordCount = onWordCountClicked,
                onClickScrollToTop = scrollActions.toTop,
                onClickScrollToLastRead = scrollActions.toNextUnread,
                onClickScrollToBottom = scrollActions.toBottom,
                actionModeCounter = selectedChapterCount,
                onCancelActionMode = { onAllChapterSelected(false) },
                onSelectAll = { onAllChapterSelected(true) },
                onInvertSelection = { onInvertSelection() },
                titleAlphaProvider = { titleAlpha },
                backgroundAlphaProvider = { backgroundAlpha },
            )
        },
        bottomBar = {
            val selectedChapters = remember(chapters) {
                chapters.filter { it.selected }
            }
            if (glass && !isAnySelected && fenrirPopup != "menu") MugiGlassReadBar(state, fenrirTarget, fenrirOrdered, fenrirPicked.takeIf { fenrirTab == FenrirBookTab.Pages }, Modifier, {
                val picked = fenrirPicked
                if (fenrirTab == FenrirBookTab.Pages && picked != null) fenrirOpenAt(fenrirContext, state.manga.id, picked, 0) else fenrirContinue()
            }) { fenrirPopup = "menu" }
            if (!glass && !isAnySelected && !(MugiBook.on && fenrirPopup == "menu") && (!MugiBook.modern || mugiPastTop || (fenrirTab == FenrirBookTab.Pages && fenrirPicked != null))) {
                val anyRead = remember(state.chapters) { state.chapters.fastAny { it.chapter.read || it.chapter.lastPageRead > 0 } } // a page saved (Ch 187 · page 3) is Continue, not Start
                FenrirBookBar(
                    continueLabel = when {
                        fenrirTab == FenrirBookTab.Pages && fenrirPicked != null -> "Read Ch. ${fenrirChapterNumber(fenrirPicked!!)}"
                        fenrirTarget != null && anyRead -> "Continue · Ch. ${fenrirChapterNumber(fenrirTarget)}"
                        fenrirTarget != null -> "Start · Ch. ${fenrirChapterNumber(fenrirTarget)}"
                        fenrirOrdered.isNotEmpty() -> "Read again"
                        else -> null
                    },
                    onContinue = {
                        val picked = fenrirPicked
                        if (fenrirTab == FenrirBookTab.Pages && picked != null) fenrirOpenAt(fenrirContext, state.manga.id, picked, 0) else fenrirContinue()
                    },
                    bookmarksOpen = fenrirPopup == "bookmarks",
                    onBookmarks = { fenrirPopup = if (fenrirPopup == "bookmarks") null else "bookmarks" },
                    menuOpen = fenrirPopup == "menu",
                    onMenu = { fenrirPopup = if (fenrirPopup == "menu") null else "menu" },
                    backdrop = readingBackdrop,
                )
            }
            if (isAnySelected) SharedMangaBottomActionMenu(
                selected = selectedChapters,
                onMultiBookmarkClicked = onMultiBookmarkClicked,
                onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
                onDownloadChapter = onDownloadChapter,
                onMultiDeleteClicked = onMultiDeleteClicked,
                onMultiRemoveFromDbClicked = onMultiRemoveFromDbClicked,
                onDeleteRangeClicked = null, // TODO: Implement delete range dialog
                onMultiDeleteTranslationClicked = onMultiDeleteTranslationClicked,
                onTranslateSelectedClicked = onTranslateSelectedClicked,
                onRetranslateSelectedClicked = onRetranslateSelectedClicked,
                fillFraction = 1f,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        val topPadding = contentPadding.calculateTopPadding()

        PullRefresh(
            modifier = if (glass) Modifier.mugiFadeTop({ if (chapterListState.firstVisibleItemIndex >= 3) topPadding + 48.dp else topPadding }) { if (chapterListState.firstVisibleItemIndex > 0) 1f else (chapterListState.firstVisibleItemScrollOffset - 300f) / 300f } else readingBackdrop?.let { Modifier.hazeSource(state = it) } ?: Modifier,
            refreshing = state.isRefreshingData,
            onRefresh = onRefresh,
            onForceRefresh = onForceRefresh,
            enabled = !isAnySelected,
            indicatorPadding = PaddingValues(top = topPadding),
        ) {
            val layoutDirection = LocalLayoutDirection.current
            chapterListState.withToTop()
            VerticalFastScroller(
                listState = chapterListState,
                topContentPadding = topPadding,
                endContentPadding = contentPadding.calculateEndPadding(layoutDirection),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxHeight(),
                    state = chapterListState,
                    contentPadding = PaddingValues(
                        start = contentPadding.calculateStartPadding(layoutDirection),
                        end = contentPadding.calculateEndPadding(layoutDirection),
                        bottom = mugiBookBottom(contentPadding.calculateBottomPadding()),
                    ),
                ) {
                    if (glass && mugiLink != null) {
                        item(key = MangaScreenItem.INFO_BOX, contentType = MangaScreenItem.INFO_BOX) {
                            MugiGlassBookTop(state.manga, mugiLink, mugiReading(state), topPadding, onCoverClicked, { fenrirTab = FenrirBookTab.Reviews }, onSearch) { mugiSheet = "episodes" }
                        }
                        item(key = MangaScreenItem.DESCRIPTION_WITH_TAG, contentType = MangaScreenItem.DESCRIPTION_WITH_TAG) {
                            MugiGlassAboutPart(state, nextUpdate, onTagSearch, onCopyTagToClipboard, onEditNotesClicked, onEditIntervalClicked, onTrackingClicked, onWebViewClicked, onWebViewLongClicked, onSearchChaptersClicked) { fenrirPopup = "bookmarks" }
                        }
                        item(key = "mugi-story-card", contentType = "mugi-story-card") { MugiGlassStoryPart(state, mugiLink) }
                    } else {
                    item(
                        key = MangaScreenItem.INFO_BOX,
                        contentType = MangaScreenItem.INFO_BOX,
                    ) {
                        if (MugiBook.modern) MugiBookTop(
                            manga = state.manga,
                            lang = remember { state.source.lang },
                            read = remember(state.chapters) { state.chapters.count { it.chapter.read } },
                            total = state.chapters.size,
                            topPadding = topPadding,
                            continueLabel = mugiContinueLabel(fenrirTarget, state.chapters, fenrirOrdered.isNotEmpty()),
                            onContinue = { fenrirContinue() },
                            onBookmarks = { fenrirPopup = "bookmarks" },
                            onOptions = { fenrirPopup = "menu" },
                            onCover = onCoverClicked,
                            doSearch = onSearch,
                        ) else MangaInfoBox(
                            isTabletUi = false,
                            appBarPadding = topPadding,
                            manga = state.manga,
                            sourceName = if (showSourceName) remember { state.source.getNameForMangaInfo() } else "",
                            isStubSource = remember { state.source is StubSource },
                            categories = state.categories,
                            onCoverClick = onCoverClicked,
                            doSearch = onSearch,
                        )
                    }

                    // Fenrir: ♡ Library chip and the info card (source, language, reading time, progress).
                    // MugiVerse: the cover's bookmark saves / moves / removes / changes folder, so the chip goes
                    if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi) item(key = "fenrir-library-chip", contentType = "fenrir-library-chip") {
                        FenrirLibraryChip(
                            favorite = state.manga.favorite,
                            onClick = onAddToLibraryClicked,
                            onLongClick = onEditCategoryClicked,
                        )
                    }
                    if (!MugiBook.modern) item(key = "fenrir-info-card", contentType = "fenrir-info-card") {
                        FenrirBookInfoCard(
                            manga = state.manga,
                            source = state.source,
                            chapters = remember(state.chapters) { state.chapters.map { it.chapter } },
                            isNovel = state.isNovel,
                        )
                    }
                    // MugiVerse: main + backup sources (only for books in your library)
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && state.manga.favorite) {
                        item(key = "mugi-book-sources", contentType = "mugi-book-sources") {
                            androidx.compose.foundation.layout.Column {
                                if (!MugiBook.modern) MugiBookSources(state.manga, state.source.name)
                                MugiOtherVersions(state.manga)
                            }
                        }
                    }

                    item(
                        key = MangaScreenItem.ACTION_ROW,
                        contentType = MangaScreenItem.ACTION_ROW,
                    ) {
                        if (MugiBook.on) MugiBookActionRow(nextUpdate, state.manga.fetchInterval < 0, state.trackingCount, onEditIntervalClicked, onTrackingClicked, onWebViewClicked, onWebViewLongClicked, onSearchChaptersClicked, manga = state.manga) else MangaActionRow(
                            favorite = state.manga.favorite,
                            trackingCount = state.trackingCount,
                            nextUpdate = nextUpdate,
                            isUserIntervalMode = state.manga.fetchInterval < 0,
                            onAddToLibraryClicked = onAddToLibraryClicked,
                            onWebViewClicked = onWebViewClicked,
                            onWebViewLongClicked = onWebViewLongClicked,
                            onSearchChaptersClicked = onSearchChaptersClicked,
                            onTrackingClicked = onTrackingClicked,
                            onEditIntervalClicked = onEditIntervalClicked,
                            onEditCategory = onEditCategoryClicked,
                            showLibraryButton = false,
                        )
                    }

                    item(
                        key = MangaScreenItem.DESCRIPTION_WITH_TAG,
                        contentType = MangaScreenItem.DESCRIPTION_WITH_TAG,
                    ) {
                        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }
                        val sortMangaTags by libraryPreferences.sortMangaTags.changes().collectAsState(
                            initial = false,
                        )
                        if (MugiBook.on) MugiBookDescription(
                            state.manga.description,
                            state.manga.genre.let { if (sortMangaTags && it != null) it.sortedBy { t -> t.lowercase() } else it },
                            state.manga.notes, onTagSearch, onCopyTagToClipboard, onEditNotesClicked,
                        ) else ExpandableMangaDescription(
                            defaultExpandState = state.isFromSource,
                            description = state.manga.description,
                            tagsProvider = {
                                val tags = state.manga.genre
                                if (sortMangaTags && tags != null) {
                                    tags.sortedBy { it.lowercase() }
                                } else {
                                    tags
                                }
                            },
                            notes = state.manga.notes,
                            onTagSearch = onTagSearch,
                            onCopyTagToClipboard = onCopyTagToClipboard,
                            onEditNotes = onEditNotesClicked,
                        )
                    }

                    // Fenrir: "You may like" (sequels, side stories, same author, popular on the source).
                    item(key = "fenrir-you-may-like", contentType = "fenrir-you-may-like") {
                        val fenrirNavigator = cafe.adriel.voyager.navigator.LocalNavigator.current
                        eu.kanade.presentation.library.components.FenrirYouMayLike(
                            manga = state.manga,
                            onOpenManga = { id -> fenrirNavigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(id)) },
                        )
                    }

                    item(key = "fenrir-reviews-card", contentType = "fenrir-reviews-card") {
                        run {
                            androidx.compose.runtime.remember(state.manga.id) {
                                eu.kanade.presentation.library.components.FenrirRatings.hintWebnovel(
                                    state.manga.title,
                                    eu.kanade.presentation.library.components.FenrirRatings.webnovelUrlOf(state.manga),
                                )
                            }
                            eu.kanade.presentation.library.components.FenrirReviewsCard(state.manga.title, state.isNovel) { fenrirTab = FenrirBookTab.Reviews }
                        }
                    }
                    }
                    item(key = "fenrir-tabs", contentType = "fenrir-tabs") {
                        FenrirBookTabs(fenrirTab, { fenrirTab = it })
                    }
                    when (fenrirTab) {
                        FenrirBookTab.Chapters -> {
                    // Modern: where the chapters come from sits right above them
                    if (glass) item(key = MangaScreenItem.CHAPTER_HEADER, contentType = MangaScreenItem.CHAPTER_HEADER) {
                        MugiGlassChapterTop(state, chapters, fenrirOrdered, !isAnySelected, onFilterClicked, mugiLink, ::mugiGo, { mugiSheet = "find" }) { onMultiMarkAsReadClicked(it, true) }
                    } else {
                    if (MugiBook.modern) item(key = "mugi-source-chips", contentType = "mugi-source-chips") { androidx.compose.foundation.layout.Column { MugiBookSources(state.manga, state.source.name) } }
                    item(key = "fenrir-skipped", contentType = "fenrir-skipped") {
                        FenrirSkippedChip(
                            mangaId = state.manga.id,
                            ordered = fenrirOrdered,
                            onMarkRead = { onMultiMarkAsReadClicked(it, true) },
                        )
                    }
                    item(
                        key = MangaScreenItem.CHAPTER_HEADER,
                        contentType = MangaScreenItem.CHAPTER_HEADER,
                    ) {
                        val missingChapterCount = remember(chapters) {
                            chapters.map { it.chapter.chapterNumber }.missingChaptersCount()
                        }
                        if (MugiBook.modern) MugiChapterCountRow(chapters.size, missingChapterCount, state.manga.sortDescending(), !isAnySelected, onFilterClicked, onToggleChapterOrder) else ChapterHeader(
                            enabled = !isAnySelected,
                            chapterCount = chapters.size,
                            missingChapterCount = missingChapterCount,
                            onClick = onFilterClicked,
                        )
                    }

                    item(key = "fenrir-order", contentType = "fenrir-order") {
                        if (!MugiBook.modern) FenrirChapterOrderRow(state.manga.sortDescending(), onToggleChapterOrder)
                    }
                    }
                    sharedChapterItems(
                        manga = state.manga,
                        chapters = listItem,
                        isAnyChapterSelected = chapters.fastAny { it.selected },
                        chapterSwipeStartAction = chapterSwipeStartAction,
                        chapterSwipeEndAction = chapterSwipeEndAction,
                        onChapterClicked = onChapterClicked,
                        onDownloadChapter = onDownloadChapter,
                        onChapterSelected = onChapterSelected,
                        onChapterSwipe = onChapterSwipe,
                        isNovel = state.isNovel,
                        resumeChapterId = mugiResume,
                        glass = glass,
                        animeStop = mugiLink?.spot?.exact,
                        animeSure = mugiLink?.foundByYou != true,
                    )
                        }
                        FenrirBookTab.Pages -> item(key = "fenrir-pages", contentType = "fenrir-pages") {
                            MugiTabCard(glass, dark = true) { FenrirPagesTab(
                                manga = state.manga,
                                source = state.source,
                                ordered = fenrirOrdered,
                                startChapterId = fenrirTarget?.id,
                                isNovel = state.isNovel,
                                onOpenChapter = onChapterClicked,
                                onPickChapter = { fenrirPicked = it },
                            ) }
                        }
                        FenrirBookTab.Bookmarks -> {}
                        FenrirBookTab.Story -> item(key = "mugi-story", contentType = "mugi-story") { MugiTabCard(glass, dark = false) { MugiStoryTab(state.manga, remember(state.chapters) { state.chapters.sumOf { (if (it.chapter.read) 1_000_000L else 0L) + it.chapter.lastPageRead } }, animeShown = mugiLink?.view != null) } }
                        FenrirBookTab.Reviews -> item(key = "fenrir-reviews", contentType = "fenrir-reviews") {
                            androidx.compose.foundation.layout.Box(Modifier.fillParentMaxHeight()) {
                                MugiTabCard(glass, dark = true) { eu.kanade.presentation.library.components.FenrirReviewsPanel(state.manga.title, state.isNovel, Modifier.fillMaxSize()) }
                            }
                        }
                    }
                    if (!MugiBook.modern) {
                        item(key = "fenrir-bottom-space") { androidx.compose.foundation.layout.Spacer(Modifier.height(96.dp)) }
                    }
                }
            }
        }
            // Fenrir: the tabs pin under the top bar once scrolled up to it.
        val fenrirDensity = androidx.compose.ui.platform.LocalDensity.current
        val fenrirTopPx = with(fenrirDensity) { topPadding.toPx() }
        val fenrirTabsPinned by remember {
            androidx.compose.runtime.derivedStateOf {
                val items = chapterListState.layoutInfo.visibleItemsInfo
                val tabs = items.firstOrNull { it.key == "fenrir-tabs" }
                if (tabs != null) {
                    tabs.offset < fenrirTopPx
                } else {
                    val k = items.firstOrNull()?.key
                    k == MangaScreenItem.CHAPTER_HEADER || (k is String && (k.startsWith("chapter-") || k.startsWith("missing-count") ||
                        k in setOf("fenrir-skipped", "mugi-source-chips", "fenrir-order", "fenrir-pages", "fenrir-reviews", "fenrir-bottom-space")))
                }
            }
        }
        if (fenrirTabsPinned && !(glass && isAnySelected)) {
            androidx.compose.foundation.layout.Column(
                Modifier.padding(top = topPadding).then(if (glass) Modifier else if (MugiBook.modern) Modifier.fillMaxWidth().background(MugiBook.Bg) else Modifier),
            ) {
                FenrirBookTabs(fenrirTab, { fenrirTab = it }, pinned = true)
                if (!glass && MugiBook.modern && fenrirTab == FenrirBookTab.Chapters && !isAnySelected) MugiPinnedSources(state.manga, state.source.name)
            }
        }
        // Fenrir: 🔖 bookmarks and ⋯ reading options pop up above the bottom bar.
        // MugiVerse Modern: the Reading options bottom sheet (the island hides while it's open)
        if (MugiBook.on && fenrirPopup == "menu") {
            MugiReadingOptionsSheet(
                manga = state.manga,
                ordered = fenrirOrdered,
                onIncognito = {
                    runCatching { Injekt.get<eu.kanade.domain.base.BasePreferences>().incognitoMode.set(true) }
                    if (fenrirTarget != null) onContinueReading() else fenrirOrdered.firstOrNull()?.let(onChapterClicked)
                },
                onFromStart = { fenrirOrdered.firstOrNull()?.let(onChapterClicked) },
                onDownloadNext5 = onDownloadActionClicked?.let { dl -> { dl(DownloadAction.NEXT_5_CHAPTERS) } },
                newestFirst = state.manga.sortDescending(),
                onToggleOrder = onToggleChapterOrder,
                onOrderForAll = onChapterOrderForAll,
                onDismiss = { fenrirPopup = null },
            )
        }
        if (mugiLink != null) MugiGlassBookSheets(mugiSheet, state.manga, state.source, fenrirOrdered, mugiLink, ::mugiGo, onChapterClicked) { mugiSheet = it }
        FenrirBookPopup(
            title = when (fenrirPopup) {
                "bookmarks" -> "🔖 Bookmarks"
                "menu" -> if (MugiBook.on) null else "Read"
                else -> null
            },
            onDismiss = { fenrirPopup = null },
        ) {
            when (fenrirPopup) {
                "bookmarks" -> FenrirBookmarksTab(
                    manga = state.manga,
                    ordered = fenrirOrdered,
                    onOpenChapter = { fenrirPopup = null; onChapterClicked(it) },
                )
                "menu" -> FenrirReadMenu(
                    manga = state.manga,
                    ordered = fenrirOrdered,
                    onIncognito = {
                        runCatching { Injekt.get<eu.kanade.domain.base.BasePreferences>().incognitoMode.set(true) }
                        if (fenrirTarget != null) onContinueReading() else fenrirOrdered.firstOrNull()?.let(onChapterClicked)
                    },
                    onFromStart = { fenrirOrdered.firstOrNull()?.let(onChapterClicked) },
                    onDownloadNext5 = onDownloadActionClicked?.let { dl -> { dl(DownloadAction.NEXT_5_CHAPTERS) } },
                    close = { fenrirPopup = null },
                    newestFirst = state.manga.sortDescending(),
                    onToggleOrder = onToggleChapterOrder,
                    onOrderForAll = onChapterOrderForAll,
                )
            }
        }

    }
}

@Composable
fun MangaScreenLargeImpl(
    state: MangaViewModel.State.Success,
    snackbarHostState: SnackbarHostState,
    nextUpdate: Instant?,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    navigateUp: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onToggleChapterOrder: () -> Unit = {},
    onChapterOrderForAll: () -> Unit = {},
    onRefresh: () -> Unit,
    onForceRefresh: (() -> Unit)? = null,
    onContinueReading: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onDownloadActionClicked: ((DownloadAction) -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    onSimilarNovelsClicked: (() -> Unit)?,
    onFindDuplicatesClicked: (() -> Unit)?,
    onEditNotesClicked: () -> Unit,
    onEditClicked: (() -> Unit)?,
    onClearCustomInfoClicked: (() -> Unit)?,
    onTranslateClicked: (() -> Unit)?,
    onTranslateDownloadedClicked: (() -> Unit)?,
    onExportEpubClicked: (() -> Unit)?,
    onSearchChaptersClicked: (() -> Unit)?,
    onWordCountClicked: (() -> Unit)?,
    showSourceName: Boolean,
    onToggleSourceNameVisibility: (() -> Unit)?,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,
    onMultiRemoveFromDbClicked: (List<Chapter>) -> Unit,
    onMultiDeleteTranslationClicked: (List<Chapter>) -> Unit,
    onTranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,
    onRetranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,

    // For swipe actions
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,

    // Chapter selection
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onAllChapterSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val (chapters, listItem, isAnySelected) = remember(state) {
        Triple(
            first = state.processedChapters,
            second = state.chapterListItems,
            third = state.isAnySelected,
        )
    }

    val insetPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues()
    var topBarHeight by remember { mutableIntStateOf(0) }

    val chapterListState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    val mugiMiddle = with(androidx.compose.ui.platform.LocalDensity.current) { (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.42f).roundToPx() }
    val context = LocalContext.current
    val scrollActions = remember(listItem, state.chapters, state.manga) {
        chapterScrollActions(
            scope = scrollScope,
            listState = chapterListState,
            headerItems = mugiHeaderItems(state.manga.favorite, tablet = true),
            listItem = listItem,
            nextUnreadId = { state.chapters.getNextUnread(state.manga)?.id },
            onNoTarget = { context.toast(TDMR.strings.manga_no_unread_chapter) },
        )
    }

    BackHandler(enabled = isAnySelected) {
        onAllChapterSelected(false)
    }

    // Fenrir: same book page as on phones — Chapters / Pages / Bookmarks in the bottom pill.
    var fenrirTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(FenrirBookTab.Chapters) }
    val fenrirOrdered = remember(chapters, state.manga) {
        val list = chapters.map { it.chapter }
        if (state.manga.sortDescending()) list.reversed() else list
    }
    val fenrirTarget = remember(state.chapters, state.manga) { state.chapters.getNextUnread(state.manga) }
    // the glass page (regular side): its story, its anime, and where that stopped
    val glass = MugiBook.glass
    val mugiLink = if (glass) rememberMugiBookLink(state.manga) else null
    val mugiResume = mugiResumeId(fenrirTarget, state.chapters)
    fun mugiGo(chapter: Double) {
        fenrirTab = FenrirBookTab.Chapters
        val at = listItem.indexOfFirst { it is ChapterList.Item && it.chapter.chapterNumber == chapter }
        if (at >= 0) scrollScope.launch { chapterListState.animateScrollToItem(at + mugiHeaderItems(state.manga.favorite, tablet = true), -mugiMiddle) }
    }
    // Fenrir: on the Pages tab the button follows the chapter you pick; Continue asks when you went back.
    var fenrirPicked by remember(state.manga.id) { mutableStateOf<tachiyomi.domain.chapter.model.Chapter?>(null) }
    var fenrirPopup by remember(state.manga.id) { mutableStateOf<String?>(null) }
    var mugiSheet by remember(state.manga.id) { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(fenrirTab) { if (fenrirTab != FenrirBookTab.Pages) fenrirPicked = null }
    // a book you're reading opens at your chapter, once
    var mugiOpened by androidx.compose.runtime.saveable.rememberSaveable(state.manga.id) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(state.manga.id, listItem.isEmpty()) {
        if (!glass || mugiOpened || listItem.isEmpty()) return@LaunchedEffect
        mugiOpened = true
        val at = listItem.indexOfFirst { it is ChapterList.Item && it.id == mugiResume }
        if (at >= 0 && fenrirTab == FenrirBookTab.Chapters) chapterListState.scrollToItem(at + mugiHeaderItems(state.manga.favorite, tablet = true), -mugiMiddle)
    }
    val fenrirContext = androidx.compose.ui.platform.LocalContext.current
    val fenrirContinue = rememberFenrirContinue(state.manga, fenrirOrdered) {
        if (fenrirTarget != null) onContinueReading() else fenrirOrdered.firstOrNull()?.let(onChapterClicked)
    }

    val readingBackdrop = if (MugiBook.modern) rememberHazeState() else null
    Scaffold(
        contentColor = if (glass) eu.kanade.presentation.components.MugiGlass.ink else androidx.compose.material3.contentColorFor(androidx.compose.material3.MaterialTheme.colorScheme.background),
        modifier = if (glass) Modifier.mugiBackdrop(state.manga.asMangaCover()) else Modifier.mugiBookGlow(),
        containerColor = if (MugiBook.modern) Color.Transparent else if (MugiBook.on) MugiBook.Bg else androidx.compose.material3.MaterialTheme.colorScheme.background,
        topBar = {
            val selectedChapterCount = remember(chapters) {
                chapters.count { it.selected }
            }
            MangaToolbar(
                book = state.manga,
                modifier = Modifier.onSizeChanged { topBarHeight = it.height },
                title = state.manga.title,
                hasFilters = state.filterActive,
                navigateUp = navigateUp,
                onClickFilter = onFilterButtonClicked,
                onClickShare = onShareClicked,
                onClickDownload = onDownloadActionClicked,
                onClickEditCategory = onEditCategoryClicked,
                onClickRefresh = onRefresh,
                onClickMigrate = onMigrateClicked,
                onClickSimilarNovels = onSimilarNovelsClicked,
                onClickFindDuplicates = onFindDuplicatesClicked,
                onClickEditNotes = onEditNotesClicked,
                onClickEdit = onEditClicked,
                onClickClearCustomInfo = onClearCustomInfoClicked,
                onClickTranslate = onTranslateClicked,
                onClickTranslateDownloaded = onTranslateDownloadedClicked,
                onClickExportEpub = onExportEpubClicked,
                onClickSearchChapters = onSearchChaptersClicked,
                onClickWordCount = onWordCountClicked,
                onClickScrollToTop = scrollActions.toTop,
                onClickScrollToLastRead = scrollActions.toNextUnread,
                onClickScrollToBottom = scrollActions.toBottom,
                onCancelActionMode = { onAllChapterSelected(false) },
                actionModeCounter = selectedChapterCount,
                onSelectAll = { onAllChapterSelected(true) },
                onInvertSelection = { onInvertSelection() },
                titleAlphaProvider = { 1f },
                backgroundAlphaProvider = { 1f },
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.BottomEnd,
            ) {
                val selectedChapters = remember(chapters) {
                    chapters.filter { it.selected }
                }
                // Modern: Continue is beside the cover, which is always on screen here
            if (glass && !isAnySelected && fenrirPopup != "menu") MugiGlassReadBar(state, fenrirTarget, fenrirOrdered, fenrirPicked.takeIf { fenrirTab == FenrirBookTab.Pages }, Modifier, {
                val picked = fenrirPicked
                if (fenrirTab == FenrirBookTab.Pages && picked != null) fenrirOpenAt(fenrirContext, state.manga.id, picked, 0) else fenrirContinue()
            }) { fenrirPopup = "menu" }
                if (!glass && !isAnySelected && !(MugiBook.on && fenrirPopup == "menu") && (!MugiBook.modern || (fenrirTab == FenrirBookTab.Pages && fenrirPicked != null))) {
                    val anyRead = remember(state.chapters) { state.chapters.fastAny { it.chapter.read || it.chapter.lastPageRead > 0 } } // a page saved (Ch 187 · page 3) is Continue, not Start
                    Box(Modifier.fillMaxWidth(0.5f)) {
                        FenrirBookBar(
                            continueLabel = when {
                                fenrirTab == FenrirBookTab.Pages && fenrirPicked != null -> "Read Ch. ${fenrirChapterNumber(fenrirPicked!!)}"
                                fenrirTarget != null && anyRead -> "Continue · Ch. ${fenrirChapterNumber(fenrirTarget)}"
                                fenrirTarget != null -> "Start · Ch. ${fenrirChapterNumber(fenrirTarget)}"
                                fenrirOrdered.isNotEmpty() -> "Read again"
                                else -> null
                            },
                            onContinue = {
                                val picked = fenrirPicked
                                if (fenrirTab == FenrirBookTab.Pages && picked != null) fenrirOpenAt(fenrirContext, state.manga.id, picked, 0) else fenrirContinue()
                            },
                            bookmarksOpen = fenrirPopup == "bookmarks",
                            onBookmarks = { fenrirPopup = if (fenrirPopup == "bookmarks") null else "bookmarks" },
                            menuOpen = fenrirPopup == "menu",
                            onMenu = { fenrirPopup = if (fenrirPopup == "menu") null else "menu" },
                            backdrop = readingBackdrop,
                        )
                    }
                }
                if (isAnySelected) SharedMangaBottomActionMenu(
                    selected = selectedChapters,
                    onMultiBookmarkClicked = onMultiBookmarkClicked,
                    onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
                    onMarkPreviousAsReadClicked = onMarkPreviousAsReadClicked,
                    onDownloadChapter = onDownloadChapter,
                    onMultiDeleteClicked = onMultiDeleteClicked,
                    onMultiRemoveFromDbClicked = onMultiRemoveFromDbClicked,
                    onDeleteRangeClicked = null, // TODO: Implement delete range dialog
                    onMultiDeleteTranslationClicked = onMultiDeleteTranslationClicked,
                    onTranslateSelectedClicked = onTranslateSelectedClicked,
                    onRetranslateSelectedClicked = onRetranslateSelectedClicked,
                    fillFraction = 0.5f,
                )
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        PullRefresh(
            modifier = if (glass) Modifier else readingBackdrop?.let { Modifier.hazeSource(state = it) } ?: Modifier,
            refreshing = state.isRefreshingData,
            onRefresh = onRefresh,
            onForceRefresh = onForceRefresh,
            enabled = !isAnySelected,
            indicatorPadding = PaddingValues(
                start = insetPadding.calculateStartPadding(layoutDirection),
                top = with(density) { topBarHeight.toDp() },
                end = insetPadding.calculateEndPadding(layoutDirection),
            ),
        ) {
            TwoPanelBox(
                modifier = Modifier.padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    end = contentPadding.calculateEndPadding(layoutDirection),
                ),
                startContent = {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = mugiBookBottom(contentPadding.calculateBottomPadding())),
                    ) {
                        if (glass && mugiLink != null) {
                            MugiGlassBookTop(state.manga, mugiLink, mugiReading(state), contentPadding.calculateTopPadding(), onCoverClicked, { fenrirTab = FenrirBookTab.Reviews }, onSearch) { mugiSheet = "episodes" }
                            MugiGlassAboutPart(state, nextUpdate, onTagSearch, onCopyTagToClipboard, onEditNotesClicked, onEditIntervalClicked, onTrackingClicked, onWebViewClicked, onWebViewLongClicked, onSearchChaptersClicked) { fenrirPopup = "bookmarks" }
                            MugiGlassStoryPart(state, mugiLink)
                        } else {
                        if (MugiBook.modern) MugiBookTop(
                            manga = state.manga,
                            lang = remember { state.source.lang },
                            read = remember(state.chapters) { state.chapters.count { it.chapter.read } },
                            total = state.chapters.size,
                            topPadding = contentPadding.calculateTopPadding(),
                            continueLabel = mugiContinueLabel(fenrirTarget, state.chapters, fenrirOrdered.isNotEmpty()),
                            onContinue = { fenrirContinue() },
                            onBookmarks = { fenrirPopup = "bookmarks" },
                            onOptions = { fenrirPopup = "menu" },
                            onCover = onCoverClicked,
                            doSearch = onSearch,
                        ) else MangaInfoBox(
                            isTabletUi = true,
                            appBarPadding = contentPadding.calculateTopPadding(),
                            manga = state.manga,
                            sourceName = if (showSourceName) remember { state.source.getNameForMangaInfo() } else "",
                            isStubSource = remember { state.source is StubSource },
                            categories = state.categories,
                            onCoverClick = onCoverClicked,
                            doSearch = onSearch,
                        )
                        if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi) FenrirLibraryChip(
                            favorite = state.manga.favorite,
                            onClick = onAddToLibraryClicked,
                            onLongClick = onEditCategoryClicked,
                        )
                        if (!MugiBook.modern) FenrirBookInfoCard(
                            manga = state.manga,
                            source = state.source,
                            chapters = remember(state.chapters) { state.chapters.map { it.chapter } },
                            isNovel = state.isNovel,
                        )
                        if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) { androidx.compose.foundation.layout.Column { if (!MugiBook.modern) MugiBookSources(state.manga, state.source.name); MugiOtherVersions(state.manga) } }
                        if (MugiBook.on) MugiBookActionRow(nextUpdate, state.manga.fetchInterval < 0, state.trackingCount, onEditIntervalClicked, onTrackingClicked, onWebViewClicked, onWebViewLongClicked, onSearchChaptersClicked, manga = state.manga) else MangaActionRow(
                            favorite = state.manga.favorite,
                            trackingCount = state.trackingCount,
                            nextUpdate = nextUpdate,
                            isUserIntervalMode = state.manga.fetchInterval < 0,
                            onAddToLibraryClicked = onAddToLibraryClicked,
                            onWebViewClicked = onWebViewClicked,
                            onWebViewLongClicked = onWebViewLongClicked,
                            onSearchChaptersClicked = onSearchChaptersClicked,
                            onTrackingClicked = onTrackingClicked,
                            onEditIntervalClicked = onEditIntervalClicked,
                            onEditCategory = onEditCategoryClicked,
                            showLibraryButton = false,
                        )
                        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }
                        val sortMangaTags by libraryPreferences.sortMangaTags.changes().collectAsState(
                            initial = false,
                        )
                        if (MugiBook.on) MugiBookDescription(
                            state.manga.description,
                            state.manga.genre.let { if (sortMangaTags && it != null) it.sortedBy { t -> t.lowercase() } else it },
                            state.manga.notes, onTagSearch, onCopyTagToClipboard, onEditNotesClicked,
                        ) else ExpandableMangaDescription(
                            defaultExpandState = true,
                            description = state.manga.description,
                            tagsProvider = {
                                val tags = state.manga.genre
                                if (sortMangaTags && tags != null) {
                                    tags.sortedBy { it.lowercase() }
                                } else {
                                    tags
                                }
                            },
                            notes = state.manga.notes,
                            onTagSearch = onTagSearch,
                            onCopyTagToClipboard = onCopyTagToClipboard,
                            onEditNotes = onEditNotesClicked,
                        )
                        val fenrirNavigator = cafe.adriel.voyager.navigator.LocalNavigator.current
                        eu.kanade.presentation.library.components.FenrirYouMayLike(
                            manga = state.manga,
                            onOpenManga = { id -> fenrirNavigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(id)) },
                        )
                        if (!MugiBook.modern) {
                            androidx.compose.foundation.layout.Spacer(Modifier.height(96.dp))
                        }
                        }
                    }
                },
                endContent = {
                    chapterListState.withToTop()
                    VerticalFastScroller(
                        listState = chapterListState,
                        topContentPadding = contentPadding.calculateTopPadding(),
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxHeight(),
                            state = chapterListState,
                            contentPadding = PaddingValues(
                                top = contentPadding.calculateTopPadding(),
                                bottom = mugiBookBottom(contentPadding.calculateBottomPadding()),
                            ),
                        ) {
                            if (!glass) item(key = "fenrir-reviews-card", contentType = "fenrir-reviews-card") {
                        run {
                            androidx.compose.runtime.remember(state.manga.id) {
                                eu.kanade.presentation.library.components.FenrirRatings.hintWebnovel(
                                    state.manga.title,
                                    eu.kanade.presentation.library.components.FenrirRatings.webnovelUrlOf(state.manga),
                                )
                            }
                            eu.kanade.presentation.library.components.FenrirReviewsCard(state.manga.title, state.isNovel) { fenrirTab = FenrirBookTab.Reviews }
                        }
                    }
                    item(key = "fenrir-tabs", contentType = "fenrir-tabs") {
                        FenrirBookTabs(fenrirTab, { fenrirTab = it })
                    }
                    when (fenrirTab) {
                                FenrirBookTab.Chapters -> {
                            // Modern: where the chapters come from sits right above them
                            if (glass) item(key = MangaScreenItem.CHAPTER_HEADER, contentType = MangaScreenItem.CHAPTER_HEADER) {
                        MugiGlassChapterTop(state, chapters, fenrirOrdered, !isAnySelected, onFilterButtonClicked, mugiLink, ::mugiGo, { mugiSheet = "find" }) { onMultiMarkAsReadClicked(it, true) }
                    } else {
                    if (MugiBook.modern) item(key = "mugi-source-chips", contentType = "mugi-source-chips") { androidx.compose.foundation.layout.Column { MugiBookSources(state.manga, state.source.name) } }
                            item(key = "fenrir-skipped", contentType = "fenrir-skipped") {
                                FenrirSkippedChip(
                                    mangaId = state.manga.id,
                                    ordered = fenrirOrdered,
                                    onMarkRead = { onMultiMarkAsReadClicked(it, true) },
                                )
                            }
                            item(
                                key = MangaScreenItem.CHAPTER_HEADER,
                                contentType = MangaScreenItem.CHAPTER_HEADER,
                            ) {
                                val missingChapterCount = remember(chapters) {
                                    chapters.map { it.chapter.chapterNumber }.missingChaptersCount()
                                }
                                if (MugiBook.modern) MugiChapterCountRow(chapters.size, missingChapterCount, state.manga.sortDescending(), !isAnySelected, onFilterButtonClicked, onToggleChapterOrder) else ChapterHeader(
                                    enabled = !isAnySelected,
                                    chapterCount = chapters.size,
                                    missingChapterCount = missingChapterCount,
                                    onClick = onFilterButtonClicked,
                                )
                            }

                            item(key = "fenrir-order", contentType = "fenrir-order") {
                        if (!MugiBook.modern) FenrirChapterOrderRow(state.manga.sortDescending(), onToggleChapterOrder)
                    }
                    }
                    sharedChapterItems(
                                manga = state.manga,
                                chapters = listItem,
                                isAnyChapterSelected = chapters.fastAny { it.selected },
                                chapterSwipeStartAction = chapterSwipeStartAction,
                                chapterSwipeEndAction = chapterSwipeEndAction,
                                onChapterClicked = onChapterClicked,
                                onDownloadChapter = onDownloadChapter,
                                onChapterSelected = onChapterSelected,
                                onChapterSwipe = onChapterSwipe,
                                isNovel = state.isNovel,
                                resumeChapterId = mugiResume,
                        glass = glass,
                        animeStop = mugiLink?.spot?.exact,
                        animeSure = mugiLink?.foundByYou != true,
                            )
                                }
                                FenrirBookTab.Pages -> item(key = "fenrir-pages", contentType = "fenrir-pages") {
                                    MugiTabCard(glass, dark = true) { FenrirPagesTab(
                                        manga = state.manga,
                                        source = state.source,
                                        ordered = fenrirOrdered,
                                        startChapterId = fenrirTarget?.id,
                                        isNovel = state.isNovel,
                                        onOpenChapter = onChapterClicked,
                                        onPickChapter = { fenrirPicked = it },
                                    ) }
                                }
                                FenrirBookTab.Bookmarks -> {}
                                FenrirBookTab.Story -> item(key = "mugi-story", contentType = "mugi-story") { MugiTabCard(glass, dark = false) { MugiStoryTab(state.manga, remember(state.chapters) { state.chapters.sumOf { (if (it.chapter.read) 1_000_000L else 0L) + it.chapter.lastPageRead } }, animeShown = mugiLink?.view != null) } }
                                FenrirBookTab.Reviews -> item(key = "fenrir-reviews", contentType = "fenrir-reviews") {
                            androidx.compose.foundation.layout.Box(Modifier.fillParentMaxHeight()) {
                                MugiTabCard(glass, dark = true) { eu.kanade.presentation.library.components.FenrirReviewsPanel(state.manga.title, state.isNovel, Modifier.fillMaxSize()) }
                            }
                        }
                            }
                            if (!MugiBook.modern) {
                                item(key = "fenrir-bottom-space") { androidx.compose.foundation.layout.Spacer(Modifier.height(96.dp)) }
                            }
                        }
                    }
                },
            )
        }
            // Fenrir: 🔖 bookmarks and ⋯ reading options pop up above the bottom bar.
        // MugiVerse Modern: the Reading options bottom sheet (the island hides while it's open)
        if (MugiBook.on && fenrirPopup == "menu") {
            MugiReadingOptionsSheet(
                manga = state.manga,
                ordered = fenrirOrdered,
                onIncognito = {
                    runCatching { Injekt.get<eu.kanade.domain.base.BasePreferences>().incognitoMode.set(true) }
                    if (fenrirTarget != null) onContinueReading() else fenrirOrdered.firstOrNull()?.let(onChapterClicked)
                },
                onFromStart = { fenrirOrdered.firstOrNull()?.let(onChapterClicked) },
                onDownloadNext5 = onDownloadActionClicked?.let { dl -> { dl(DownloadAction.NEXT_5_CHAPTERS) } },
                newestFirst = state.manga.sortDescending(),
                onToggleOrder = onToggleChapterOrder,
                onOrderForAll = onChapterOrderForAll,
                onDismiss = { fenrirPopup = null },
            )
        }
        if (mugiLink != null) MugiGlassBookSheets(mugiSheet, state.manga, state.source, fenrirOrdered, mugiLink, ::mugiGo, onChapterClicked) { mugiSheet = it }
        FenrirBookPopup(
            title = when (fenrirPopup) {
                "bookmarks" -> "🔖 Bookmarks"
                "menu" -> if (MugiBook.on) null else "Read"
                else -> null
            },
            onDismiss = { fenrirPopup = null },
        ) {
            when (fenrirPopup) {
                "bookmarks" -> FenrirBookmarksTab(
                    manga = state.manga,
                    ordered = fenrirOrdered,
                    onOpenChapter = { fenrirPopup = null; onChapterClicked(it) },
                )
                "menu" -> FenrirReadMenu(
                    manga = state.manga,
                    ordered = fenrirOrdered,
                    onIncognito = {
                        runCatching { Injekt.get<eu.kanade.domain.base.BasePreferences>().incognitoMode.set(true) }
                        if (fenrirTarget != null) onContinueReading() else fenrirOrdered.firstOrNull()?.let(onChapterClicked)
                    },
                    onFromStart = { fenrirOrdered.firstOrNull()?.let(onChapterClicked) },
                    onDownloadNext5 = onDownloadActionClicked?.let { dl -> { dl(DownloadAction.NEXT_5_CHAPTERS) } },
                    close = { fenrirPopup = null },
                    newestFirst = state.manga.sortDescending(),
                    onToggleOrder = onToggleChapterOrder,
                    onOrderForAll = onChapterOrderForAll,
                )
            }
        }

    }
}

/** "Continue Ch. 25", "Start Ch. 1" or "Read again"; null while there are no chapters. */
private fun mugiContinueLabel(next: tachiyomi.domain.chapter.model.Chapter?, chapters: List<ChapterList.Item>, any: Boolean): String? = when {
    next != null && chapters.fastAny { it.chapter.read || it.chapter.lastPageRead > 0 } -> "Continue · Ch. ${fenrirChapterNumber(next)}"
    next != null -> "Start · Ch. ${fenrirChapterNumber(next)}"
    any -> "Read again"
    else -> null
}

// Items each layout's LazyColumn shows before the chapter rows.
private fun mugiHeaderItems(saved: Boolean, tablet: Boolean): Int {
    // glass: top, about, story, tabs, and the chapter card's first row; on the wide page only the last two are in the list
    if (MugiBook.glass) return if (tablet) 2 else 5
    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
    // tablet: reviews, tabs, (sources), skipped, count, order. Phone: the book's own part comes first
    val list = 5 + if (MugiBook.modern) 1 else 0
    if (tablet) return list
    return list + 4 + (if (!MugiBook.modern) 1 else 0) + (if (!mugi) 1 else if (saved) 1 else 0)
}

private class ChapterScrollActions(
    val toTop: () -> Unit,
    val toNextUnread: () -> Unit,
    val toBottom: () -> Unit,
)

private fun chapterScrollActions(
    scope: CoroutineScope,
    listState: LazyListState,
    headerItems: Int,
    listItem: List<ChapterList>,
    nextUnreadId: () -> Long?,
    onNoTarget: () -> Unit,
) = ChapterScrollActions(
    toTop = { scope.launch { listState.animateScrollToItem(0) } },
    toNextUnread = {
        val id = nextUnreadId()
        val index = listItem.indexOfFirst { it is ChapterList.Item && it.chapter.id == id }
        if (id == null || index < 0) {
            onNoTarget()
        } else {
            scope.launch {
                val halfHeight = listState.layoutInfo.viewportSize.height / 2
                listState.animateScrollToItem(headerItems + index, scrollOffset = -halfHeight)
            }
        }
    },
    toBottom = { scope.launch { listState.animateScrollToItem(headerItems + listItem.lastIndex) } },
)

@Composable
private fun SharedMangaBottomActionMenu(
    selected: List<ChapterList.Item>,
    onMultiBookmarkClicked: (List<Chapter>, bookmarked: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<Chapter>, markAsRead: Boolean) -> Unit,
    onMarkPreviousAsReadClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onMultiDeleteClicked: (List<Chapter>) -> Unit,
    onMultiRemoveFromDbClicked: (List<Chapter>) -> Unit,
    onDeleteRangeClicked: (() -> Unit)?,
    onMultiDeleteTranslationClicked: ((List<Chapter>) -> Unit)? = null,
    onTranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,
    onRetranslateSelectedClicked: ((List<Chapter>) -> Unit)? = null,
    fillFraction: Float,
    modifier: Modifier = Modifier,
) {
    MangaBottomActionMenu(
        visible = selected.isNotEmpty(),
        modifier = modifier.fillMaxWidth(fillFraction),
        onBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.chapter }, true)
        }.takeIf { selected.fastAny { !it.chapter.bookmark } },
        onRemoveBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.chapter }, false)
        }.takeIf { selected.fastAll { it.chapter.bookmark } },
        onMarkAsReadClicked = {
            onMultiMarkAsReadClicked(selected.fastMap { it.chapter }, true)
        }.takeIf { selected.fastAny { !it.chapter.read } },
        onMarkAsUnreadClicked = {
            onMultiMarkAsReadClicked(selected.fastMap { it.chapter }, false)
        }.takeIf { selected.fastAny { it.chapter.read || it.chapter.lastPageRead > 0L } },
        onMarkPreviousAsReadClicked = {
            onMarkPreviousAsReadClicked(selected[0].chapter)
        }.takeIf { selected.size == 1 },
        onDownloadClicked = {
            onDownloadChapter!!(selected.toList(), ChapterDownloadAction.START)
        }.takeIf {
            onDownloadChapter != null && selected.fastAny { it.downloadState != Download.State.DOWNLOADED }
        },
        onDeleteClicked = {
            onMultiDeleteClicked(selected.fastMap { it.chapter })
        }.takeIf {
            selected.fastAny { it.downloadState == Download.State.DOWNLOADED }
        },
        onRemoveFromDbClicked = {
            onMultiRemoveFromDbClicked(selected.fastMap { it.chapter })
        },
        onDeleteRangeClicked = onDeleteRangeClicked,
        onDeleteTranslationClicked = onMultiDeleteTranslationClicked?.let {
            {
                it(selected.fastMap { item -> item.chapter })
            }.takeIf {
                selected.fastAny { item -> item.hasTranslation }
            }
        },
        onTranslateClicked = onTranslateSelectedClicked?.let {
            {
                it(selected.fastMap { item -> item.chapter })
            }.takeIf {
                selected.fastAny { item -> item.downloadState == Download.State.DOWNLOADED }
            }
        },
        onRetranslateClicked = onRetranslateSelectedClicked?.let {
            {
                it(selected.fastMap { item -> item.chapter })
            }.takeIf {
                selected.fastAny { item -> item.hasTranslation }
            }
        },
    )
}

private fun LazyListScope.sharedChapterItems(
    manga: Manga,
    chapters: List<ChapterList>,
    isAnyChapterSelected: Boolean,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    onChapterClicked: (Chapter) -> Unit,
    onDownloadChapter: ((List<ChapterList.Item>, ChapterDownloadAction) -> Unit)?,
    onChapterSelected: (ChapterList.Item, Boolean, Boolean) -> Unit,
    onChapterSwipe: (ChapterList.Item, LibraryPreferences.ChapterSwipeAction) -> Unit,
    isNovel: Boolean = false,
    /** MugiVerse Modern: the saved chapter Continue opens (marked "Resume"). */
    resumeChapterId: Long? = null,
    /** The glass page: all rows lie on one card, with a line where the anime stopped. */
    glass: Boolean = false,
    animeStop: Double? = null,
    animeSure: Boolean = true,
) {
    // newest first: above the first chapter the anime had; oldest first: above the first one it didn't have
    val numbers = if (animeStop == null) emptyList() else chapters.filterIsInstance<ChapterList.Item>()
    val lineAt = if (animeStop == null || numbers.none { it.chapter.chapterNumber > animeStop } || numbers.none { it.chapter.chapterNumber in 0.0..animeStop }) null
    else if (manga.sortDescending()) numbers.filter { it.chapter.chapterNumber in 0.0..animeStop }.maxByOrNull { it.chapter.chapterNumber }?.id
    else numbers.filter { it.chapter.chapterNumber > animeStop }.minByOrNull { it.chapter.chapterNumber }?.id
    items(
        items = chapters,
        key = { item ->
            when (item) {
                is ChapterList.MissingCount -> "missing-count-${item.id}"
                is ChapterList.Item -> "chapter-${item.id}"
            }
        },
        contentType = { MangaScreenItem.CHAPTER },
    ) { item ->
        val haptic = LocalHapticFeedback.current

        MugiRowOnCard(glass) {
        if (lineAt != null && item is ChapterList.Item && item.id == lineAt) MugiAnimeLine(animeSure)
        when (item) {
            is ChapterList.MissingCount -> {
                MissingChapterCountListItem(count = item.count)
            }
            is ChapterList.Item -> {
                var versionsOpen by remember { androidx.compose.runtime.mutableStateOf(false) }
                MangaChapterListItem(
                    title = when (manga.displayMode) {
                        Manga.CHAPTER_DISPLAY_NUMBER -> stringResource(
                            MR.strings.display_mode_chapter,
                            formatChapterNumber(item.chapter.chapterNumber),
                        )
                        Manga.CHAPTER_DISPLAY_BOTH -> {
                            val chapterNum = stringResource(
                                MR.strings.display_mode_chapter,
                                formatChapterNumber(item.chapter.chapterNumber),
                            )
                            if (item.chapter.name.isNotBlank() &&
                                !item.chapter.name.equals(chapterNum, ignoreCase = true)
                            ) {
                                "$chapterNum - ${item.chapter.name}"
                            } else {
                                chapterNum
                            }
                        }
                        else -> item.chapter.name
                    },
                    date = relativeDateText(item.chapter.dateUpload),
                    readProgress = item.chapter.lastPageRead
                        .takeIf { !item.chapter.read && it > 0L }
                        ?.let {
                            if (isNovel) {
                                // For novels, lastPageRead stores progress percentage (0-100)
                                stringResource(
                                    TDMR.strings.chapter_progress_novel,
                                    it.toInt(),
                                )
                            } else {
                                stringResource(
                                    MR.strings.chapter_progress,
                                    it + 1,
                                )
                            }
                        },
                    scanlator = item.chapter.scanlator.takeIf { !it.isNullOrBlank() },
                    backupSource = remember(item.chapter.url) {
                        eu.kanade.tachiyomi.data.library.MugiAltSources.sourceNameFor(item.chapter.url)
                    },
                    read = item.chapter.read,
                    bookmark = item.chapter.bookmark,
                    hasTranslation = item.hasTranslation,
                    selected = item.selected,
                    downloadIndicatorEnabled = !isAnyChapterSelected && !manga.isLocal(),
                    downloadStateProvider = { item.downloadState },
                    downloadProgressProvider = { item.downloadProgress },
                    chapterSwipeStartAction = chapterSwipeStartAction,
                    chapterSwipeEndAction = chapterSwipeEndAction,
                    onLongClick = {
                        onChapterSelected(item, !item.selected, true)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onClick = {
                        onChapterItemClick(
                            chapterItem = item,
                            isAnyChapterSelected = isAnyChapterSelected,
                            onToggleSelection = { onChapterSelected(item, !item.selected, false) },
                            onChapterClicked = onChapterClicked,
                        )
                    },
                    onDownloadClick = if (onDownloadChapter != null) {
                        { onDownloadChapter(listOf(item), it) }
                    } else {
                        null
                    },
                    onChapterSwipe = {
                        onChapterSwipe(item, it)
                    },
                    resume = resumeChapterId != null && item.id == resumeChapterId,
                    versions = item.versions.size,
                    onVersionsClick = if (item.versions.isEmpty()) null else ({ versionsOpen = true }),
                )
                // MugiVerse (owner Dec 20): pick another version of this chapter; the group sticks for this book
                if (versionsOpen) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { versionsOpen = false },
                        title = { androidx.compose.material3.Text("Versions of this chapter") },
                        text = {
                            androidx.compose.foundation.layout.Column {
                                (listOf(item.chapter) + item.versions).forEach { v ->
                                    androidx.compose.foundation.layout.Column(
                                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                            .clickable {
                                                versionsOpen = false
                                                eu.kanade.tachiyomi.util.chapter.MugiChapterVersions.pin(manga.id, v.scanlator)
                                                onChapterClicked(v)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                                        androidx.compose.material3.Text(
                                            (v.scanlator?.takeIf { it.isNotBlank() } ?: "Unknown group") + if (v.id == item.chapter.id) "  · shown" else "",
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        )
                                        androidx.compose.material3.Text(
                                            listOfNotNull(v.name.takeIf { it.isNotBlank() }, relativeDateText(v.dateUpload)).joinToString(" · "),
                                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = { versionsOpen = false }) { androidx.compose.material3.Text("Close") } },
                    )
                }
            }
        }
        }
    }
    if (glass) item(key = "chapter-end", contentType = "chapter-end") { androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = MugiBookSide).height(22.dp).mugiGlassPiece(bottom = true)) }
}

private fun onChapterItemClick(
    chapterItem: ChapterList.Item,
    isAnyChapterSelected: Boolean,
    onToggleSelection: (Boolean) -> Unit,
    onChapterClicked: (Chapter) -> Unit,
) {
    when {
        chapterItem.selected -> onToggleSelection(false)
        isAnyChapterSelected -> onToggleSelection(true)
        else -> onChapterClicked(chapterItem.chapter)
    }
}


private fun fenrirChapterNumber(chapter: Chapter): String =
    chapter.chapterNumber.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }.let { if (it == "-1") "?" else it }


/**
 * Modern uses the Scaffold's measured bottom bar (including its navigation inset) with a gap
 * before the last row. Content can still move behind the glass during a scroll.
 */
@Composable
private fun mugiBookBottom(scaffold: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp {
    if (MugiBook.modern) return scaffold + 12.dp
    if (!MugiBook.on) return scaffold
    val nav = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return maxOf(scaffold, 112.dp + nav)
}


/** MugiVerse Modern: the chapter Continue resumes, once the book has been started (book page handoff p.1). */
private fun mugiResumeId(target: Chapter?, chapters: List<ChapterList.Item>): Long? =
    target?.takeIf { t -> t.lastPageRead > 0L || chapters.fastAny { it.chapter.read } }?.id

@Composable
private fun MugiRowOnCard(glass: Boolean, content: @Composable () -> Unit) {
    if (glass) androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(horizontal = MugiBookSide).mugiGlassPiece()) { content() } else content()
}

@Composable
private fun MugiThemed(glass: Boolean, content: @Composable () -> Unit) = if (glass) MugiGlassBookTheme(content) else content()

@Composable
private fun MugiTabCard(glass: Boolean, dark: Boolean, content: @Composable () -> Unit) = if (glass) MugiGlassTabCard(dark, content) else content()

@Composable
private fun MugiGlassAboutPart(
    state: MangaViewModel.State.Success, nextUpdate: Instant?, onTag: (String) -> Unit, onCopyTag: (String) -> Unit, onNotes: () -> Unit, onUpdate: (() -> Unit)?, onTracker: () -> Unit,
    onWebsite: (() -> Unit)?, onWebsiteLong: (() -> Unit)?, onFind: (() -> Unit)?, onBookmarks: () -> Unit,
) {
    val sorted by remember { Injekt.get<LibraryPreferences>() }.sortMangaTags.changes().collectAsState(initial = false)
    MugiGlassAbout(
        state.manga.description, state.manga.genre.let { if (sorted && it != null) it.sortedBy { t -> t.lowercase() } else it }, state.manga.notes, nextUpdate, state.manga.fetchInterval < 0, state.trackingCount,
        onTag, onCopyTag, onNotes, onUpdate, onTracker, onWebsite, onWebsiteLong, onFind, onBookmarks,
    )
}

@Composable
private fun MugiGlassStoryPart(state: MangaViewModel.State.Success, link: MugiBookLink) {
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
        remember(state.manga.id) {
            eu.kanade.presentation.library.components.FenrirRatings.hintWebnovel(state.manga.title, eu.kanade.presentation.library.components.FenrirRatings.webnovelUrlOf(state.manga))
        }
        MugiGlassStory(state.manga, link) { id -> navigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(id)) }
        if (state.manga.favorite) MugiOtherVersions(state.manga)
    }
}

/** The chapter card's first row: the source, how many, the jump, the filter; and what the source has to say. */
@Composable
private fun MugiGlassChapterTop(
    state: MangaViewModel.State.Success, chapters: List<ChapterList.Item>, ordered: List<Chapter>, enabled: Boolean, onFilter: () -> Unit, link: MugiBookLink?, go: (Double) -> Unit, find: () -> Unit,
    onMarkRead: (List<Chapter>) -> Unit,
) {
    val missing = remember(chapters) { chapters.map { it.chapter.chapterNumber }.missingChaptersCount() }
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(start = MugiBookSide, end = MugiBookSide, top = 9.dp).mugiGlassPiece(top = true)) {
        MugiBookSources(state.manga, state.source.name, MugiChapterHead(chapters.size, missing, state.filterActive, enabled, onFilter, link?.let { mugiGoTo(it, ordered, go, find) }))
        FenrirSkippedChip(mangaId = state.manga.id, ordered = ordered, onMarkRead = onMarkRead)
    }
}

@Composable
private fun mugiReading(state: MangaViewModel.State.Success): MugiReadView = remember(state.chapters, state.manga.status, state.isRefreshingData) {
    val done = state.manga.status == eu.kanade.tachiyomi.source.model.SManga.COMPLETED.toLong() || state.manga.status == eu.kanade.tachiyomi.source.model.SManga.PUBLISHING_FINISHED.toLong()
    MugiReadView.of(state.chapters.count { it.chapter.read }, state.chapters.size, state.chapters.fastAny { it.chapter.lastPageRead > 0 }, done, state.isRefreshingData)
}

@Composable
private fun MugiGlassReadBar(state: MangaViewModel.State.Success, target: Chapter?, ordered: List<Chapter>, picked: Chapter?, modifier: Modifier, onRead: () -> Unit, onMore: () -> Unit) {
    val any = remember(state.chapters) { state.chapters.fastAny { it.chapter.read || it.chapter.lastPageRead > 0 } }
    val page = target?.lastPageRead?.takeIf { it > 0 }?.let { if (state.isNovel) " · $it%" else " · page ${it + 1}" }.orEmpty()
    MugiGlassBookBar(
        state.manga,
        title = when {
            picked != null -> "Read Ch. ${fenrirChapterNumber(picked)}"
            target != null && any -> "Continue"
            target != null -> "Start Ch. ${fenrirChapterNumber(target)}"
            ordered.isNotEmpty() -> "Read again"
            else -> null
        },
        line = if (picked == null && target != null && any) "Ch. ${fenrirChapterNumber(target)}$page" else null,
        onRead = onRead, onMore = onMore, modifier = modifier,
    )
}
