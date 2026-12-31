package eu.kanade.tachiyomi.ui.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.activity.compose.BackHandler
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.util.fastAll
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.library.DeleteLibraryMangaDialog
import eu.kanade.presentation.library.LibrarySettingsDialog
import eu.kanade.presentation.library.MarkReadConfirmationDialog
import eu.kanade.presentation.library.UpdateSelectedDialog
import eu.kanade.presentation.library.components.LibraryContent
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.components.MassImportDialog
import eu.kanade.presentation.manga.components.LibraryBottomActionMenu
import eu.kanade.presentation.more.onboarding.GETTING_STARTED_URL
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchScreen
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.library.duplicate.DuplicateDetectionScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import mihon.feature.migration.config.MigrationConfigScreen
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data object NovelsTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_library_enter)
            val libraryPreferences = remember { Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>() }
            val isJoined by libraryPreferences.joinedLibrary.collectAsState()
            return TabOptions(
                index = 0u,
                title = if (isJoined) stringResource(MR.strings.label_library) else "Novels",
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        requestOpenSettingsSheet()
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current
        eu.kanade.presentation.more.settings.MugiChangePageHost(eu.kanade.presentation.more.settings.MugiChangePage.Page.LIBRARY)
        // Fenrir: Import a book (link with safety checks, page scan, or from the phone).
        var fenrirImportOpen by remember { androidx.compose.runtime.mutableStateOf(false) }
        if (fenrirImportOpen) {
            eu.kanade.presentation.library.components.FenrirImportSheet(
                onDismiss = { fenrirImportOpen = false },
                openImporter = { uris -> navigator.push(ImportEpubScreen(initialUriStrings = uris)) },
            )
        }

        val libraryPreferences = remember { Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>() }
        val isJoined by libraryPreferences.joinedLibrary.collectAsState()
        val libraryType = if (isJoined) LibraryViewModel.LibraryType.All else LibraryViewModel.LibraryType.Novel
        val viewModel = viewModel<LibraryViewModel>(
            factory = LibraryViewModel.Factory,
            extras = CreationExtras {
                set(LibraryViewModel.TYPE_KEY, libraryType)
            },
        )
        val settingsViewModel = viewModel<LibrarySettingsViewModel>(
            factory = LibrarySettingsViewModel.Factory,
            extras = CreationExtras {
                set(LibrarySettingsViewModel.TYPE_KEY, libraryType)
            },
        )
        val state by viewModel.state.collectAsState()
        var held by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf<Pair<tachiyomi.domain.category.model.Category, tachiyomi.domain.library.model.LibraryManga>?>(null)
        }
        held?.let { (category, book) ->
            fun pick() = viewModel.toggleRangeSelection(category, book)
            eu.kanade.presentation.library.components.MugiHoldBook(
                book.manga,
                place = if (book.totalChapters > 0) (if (book.readCount >= book.totalChapters) "Caught up" else "${book.readCount} of ${book.totalChapters} read") else null,
                onSelect = { pick() },
                onMove = { pick(); viewModel.openChangeCategoryDialog() },
                onDownload = { pick(); viewModel.performDownloadAction(eu.kanade.presentation.manga.DownloadAction.NEXT_10_CHAPTERS); viewModel.clearSelection() }.takeIf { !book.manga.isLocal() },
                onDismiss = { held = null },
            )
        }
        val mugiConfirmPublic = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<Long>?>(null) }
        // every Make private / Make public goes through the same move (smart-sort folder, this book only)
        val mugiMover = eu.kanade.presentation.library.components.rememberMugiPrivacyMover()
        mugiMover.Host()
        mugiConfirmPublic.value?.let { ids ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { mugiConfirmPublic.value = null },
                title = { androidx.compose.material3.Text("Make public?") },
                text = { androidx.compose.material3.Text(if (ids.size == 1) "This book will show in your library for everyone using this profile." else "These ${ids.size} books will show in your library for everyone using this profile.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        mugiMover.start(ids, toSecret = false)
                        mugiConfirmPublic.value = null
                        viewModel.clearSelection()
                    }) { androidx.compose.material3.Text("Make Public") }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { mugiConfirmPublic.value = null }) { androidx.compose.material3.Text("Cancel") } },
            )
        }
        val titleMaxLines by settingsViewModel.libraryPreferences.titleMaxLines.changes().collectAsState(
            settingsViewModel.libraryPreferences.titleMaxLines.get(),
        )
        val showUrlInList by settingsViewModel.libraryPreferences.showUrlInList.changes().collectAsState(
            settingsViewModel.libraryPreferences.showUrlInList.get(),
        )

        val snackbarHostState = remember { SnackbarHostState() }

        // Local reload from database - doesn't fetch from sources
        val onLocalRefresh: () -> Unit = {
            viewModel.reloadLibraryFromDB()
            scope.launch {
                snackbarHostState.showSnackbar("Reloading library from database...")
            }
        }

        // Global update - fetches from sources
        val onGlobalUpdate: (Category?) -> Boolean = { category ->
            // owner Dec 18: a pull checks for new chapters and the Library shows the progress and result itself
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) eu.kanade.tachiyomi.mugi.MugiLibraryCheck.pulled()
            val started = LibraryUpdateJob.startNow(context, category)
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !started) eu.kanade.tachiyomi.mugi.MugiLibraryCheck.alreadyRunning()
            if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) scope.launch {
                val msgRes = when {
                    !started -> MR.strings.update_already_running
                    category != null -> MR.strings.updating_category
                    else -> MR.strings.updating_library
                }
                snackbarHostState.showSnackbar(context.stringResource(msgRes))
            }
            started
        }

        Scaffold(
            // owner design 39362: Modern Library shows the island-lit page drawn behind it (HomeScreen)
            containerColor = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) androidx.compose.ui.graphics.Color.Transparent else androidx.compose.material3.MaterialTheme.colorScheme.background,
            topBar = { scrollBehavior ->
                val title = state.getToolbarTitle(
                    defaultTitle = if (isJoined) stringResource(MR.strings.label_library) else "Novels",
                    defaultCategoryTitle = stringResource(MR.strings.label_default),
                    page = state.coercedActiveCategoryIndex,
                )
                // Fenrir: the title row tucks away while scrolling down (a small pill shows instead).
                val fenrirBarsShown by eu.kanade.presentation.components.FenrirBars.shown.collectAsState()
                androidx.compose.animation.AnimatedVisibility(
                    visible = fenrirBarsShown || state.selectionMode || state.toolbarQuery != null,
                    enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
                ) {
                LibraryToolbar(
                    hasActiveFilters = state.hasActiveFilters,
                    selectedCount = state.selection.size,
                    title = title,
                    onClickUnselectAll = viewModel::clearSelection,
                    onClickSelectAll = viewModel::selectAll,
                    onClickInvertSelection = viewModel::invertSelection,
                    onClickFilter = viewModel::showSettingsDialog,
                    onClickRefresh = onLocalRefresh,
                    onClickGlobalUpdate = { onGlobalUpdate(null) },
                    onClickOpenRandomManga = {
                        scope.launch {
                            val randomItem = viewModel.getRandomLibraryItemForCurrentCategory()
                            if (randomItem != null) {
                                navigator.push(MangaScreen(randomItem.libraryManga.manga.id))
                            } else {
                                snackbarHostState.showSnackbar(
                                    context.stringResource(MR.strings.information_no_entries_found),
                                )
                            }
                        }
                    },
                    searchQuery = state.toolbarQuery,
                    onSearchQueryChange = viewModel::search,
                    onSearch = viewModel::commitSearch,
                    onSearchClear = viewModel::clearSearch,
                    // For scroll overlay when no tab
                    scrollBehavior = scrollBehavior.takeIf { !state.showCategoryTabs },
                    onClickMassImport = viewModel::openMassImportDialog,
                    onClickImportEpub = { fenrirImportOpen = true },
                    onClickFindDuplicates = { navigator.push(DuplicateDetectionScreen()) },
                    onClickCategoryActions = {
                        state.activeCategory?.let(viewModel::openCategoryActionsDialog)
                    },
                )
                }
            },
            bottomBar = {
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                    val privacyMover = eu.kanade.presentation.library.components.rememberMugiPrivacyMover()
                    privacyMover.Host()
                    val privateIds by eu.kanade.tachiyomi.vault.Vault.privateIds.collectAsState()
                    val picked = state.selection
                    eu.kanade.presentation.library.components.MugiLibrarySelectionBar(
                        visible = state.selectionMode,
                        privacy = eu.kanade.tachiyomi.vault.selectionPrivacy(picked, privateIds),
                        privateCount = picked.count { it in privateIds },
                        publicCount = picked.count { it !in privateIds },
                        onMove = viewModel::openChangeCategoryDialog,
                        onMarkRead = { viewModel.showMarkReadConfirmation(true) },
                        onMarkUnread = { viewModel.showMarkReadConfirmation(false) },
                        onMakePrivate = { privacyMover.start(picked.toList(), toSecret = true); viewModel.clearSelection() },
                        onMakePublic = { privacyMover.start(picked.toList(), toSecret = false); viewModel.clearSelection() },
                        onDownload = viewModel::performDownloadAction.takeIf { state.selectedManga.fastAll { !it.isLocal() } },
                        onDelete = viewModel::openDeleteMangaDialog,
                        onMigrate = {
                            val selection = state.selection
                            viewModel.clearSelection()
                            navigator.push(MigrationConfigScreen(selection))
                        },
                        onUpdate = viewModel::openUpdateSelectedDialog,
                        onCopyLinks = {
                            val urls = viewModel.getSelectedMangaUrls()
                            if (urls.isNotEmpty()) context.copyToClipboard("Novel Links", urls.joinToString("\n"))
                            viewModel.clearSelection()
                        },
                        onTranslate = { viewModel.translateSelectedNovels() },
                        onExportEpub = viewModel::openExportEpubDialog,
                    )
                } else LibraryBottomActionMenu(
                    visible = state.selectionMode,
                    onChangeCategoryClicked = viewModel::openChangeCategoryDialog,
                    onMarkAsReadClicked = { viewModel.showMarkReadConfirmation(true) },
                    onMarkAsUnreadClicked = { viewModel.showMarkReadConfirmation(false) },
                    onDownloadClicked = viewModel::performDownloadAction
                        .takeIf { state.selectedManga.fastAll { !it.isLocal() } },
                    onDeleteClicked = viewModel::openDeleteMangaDialog,
                    // MugiVerse Silent Reveal: private books can only be picked while revealed (already
                    // verified), so the classification change needs no second prompt; going public asks first
                    privacyLabel = if (state.selection.isNotEmpty() && state.selection.all { eu.kanade.tachiyomi.vault.Vault.isPrivate(it) }) "Make Public" else "Make Private",
                    onPrivacyClicked = {
                        val ids = state.selection.toList()
                        if (ids.isNotEmpty() && ids.all { eu.kanade.tachiyomi.vault.Vault.isPrivate(it) }) {
                            mugiConfirmPublic.value = ids
                        } else {
                            mugiMover.start(ids, toSecret = true)
                            viewModel.clearSelection()
                        }
                    },
                    onMigrateClicked = {
                        val selection = state.selection
                        viewModel.clearSelection()
                        navigator.push(MigrationConfigScreen(selection))
                    },
                    onCopyLinksClicked = {
                        val urls = viewModel.getSelectedMangaUrls()
                        if (urls.isNotEmpty()) {
                            context.copyToClipboard("Novel Links", urls.joinToString("\n"))
                        }
                        viewModel.clearSelection()
                    },
                    onUpdateClicked = viewModel::openUpdateSelectedDialog,
                    onTranslateClicked = {
                        viewModel.translateSelectedNovels()
                    },
                    onExportEpubClicked = viewModel::openExportEpubDialog,
                )
            },
            snackbarHost = { eu.kanade.presentation.components.FenrirIslandSnackbarHost(snackbarHostState) },
        ) { contentPadding ->
            val fenrirPillShown by eu.kanade.presentation.components.FenrirBars.shown.collectAsState()
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            // Secret Reading: while verified the library page stays (its bookmark is the way back), even empty
            val mugiUnlocked by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
            when {
                state.isLoading -> {
                    LoadingScreen(Modifier.padding(contentPadding))
                }
                state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty && eu.kanade.tachiyomi.EmbeddedHost.isMugi && !mugiUnlocked -> {
                    // MugiVerse: the themed empty shelf, with a way to find books
                    val emptyScope = androidx.compose.runtime.rememberCoroutineScope()
                    eu.kanade.presentation.components.MugiReadEmpty(
                        title = "Your library awaits",
                        message = "Find manga and novels on Home and add them to your shelves.",
                        modifier = Modifier.padding(contentPadding).then(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier.padding(top = androidx.compose.ui.unit.Dp(48f)) else Modifier),
                        actionLabel = "Add a book",
                        showBookTile = true,
                        onAction = { emptyScope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse()) } },
                    )
                }
                state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty && !(eu.kanade.tachiyomi.EmbeddedHost.isMugi && mugiUnlocked) -> {
                    val handler = LocalUriHandler.current
                    EmptyScreen(
                        stringRes = MR.strings.information_empty_library,
                        modifier = Modifier.padding(contentPadding),
                        actions = listOf(
                            EmptyScreenAction(
                                stringRes = MR.strings.getting_started_guide,
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                onClick = { handler.openUri(GETTING_STARTED_URL) },
                            ),
                        ),
                    )
                }
                else -> {
                    LibraryContent(
                        categories = state.displayedCategories,
                        searchQuery = state.searchQuery,
                        selection = state.selection,
                        contentPadding = contentPadding,
                        currentPage = state.coercedActiveCategoryIndex,
                        hasActiveFilters = state.hasActiveFilters,
                        isQueryRunning = state.isQueryRunning,
                        showPageTabs = state.showCategoryTabs || !state.searchQuery.isNullOrEmpty(),
                        onChangeCurrentPage = viewModel::updateActiveCategoryIndex,
                        onClickManga = { navigator.push(MangaScreen(it)) },
                        onContinueReadingClicked = { it: LibraryManga ->
                            scope.launchIO {
                                val chapter = viewModel.getNextUnreadChapter(it.manga)
                                if (chapter != null) {
                                    context.startActivity(
                                        ReaderActivity.newIntent(context, chapter.mangaId, chapter.id),
                                    )
                                } else {
                                    snackbarHostState.showSnackbar(context.stringResource(MR.strings.no_next_chapter))
                                }
                            }
                            Unit
                        }.takeIf { state.showMangaContinueButton },
                        onResumeBook = { it: LibraryManga ->
                            scope.launchIO {
                                val chapter = viewModel.getNextUnreadChapter(it.manga)
                                if (chapter != null) {
                                    context.startActivity(
                                        ReaderActivity.newIntent(context, chapter.mangaId, chapter.id),
                                    )
                                } else {
                                    snackbarHostState.showSnackbar(context.stringResource(MR.strings.no_next_chapter))
                                }
                            }
                            Unit
                        },
                        onToggleSelection = viewModel::toggleSelection,
                        onToggleRangeSelection = { category, manga ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && !state.selectionMode) held = category to manga else viewModel.toggleRangeSelection(category, manga)
                        },
                        onRefresh = { onGlobalUpdate(state.activeCategory) },
                        onGlobalSearchClicked = {
                            navigator.push(eu.kanade.presentation.browse.FenrirSearchKind.let { it.screen(viewModel.state.value.searchQuery ?: "", it.last(eu.kanade.presentation.browse.FenrirSearchKind.Novels)) })
                        },
                        getItemCountForCategory = { state.getItemCountForCategory(it) },
                        getDisplayMode = { viewModel.getDisplayMode() },
                        getColumnsForOrientation = { viewModel.getColumnsForOrientation(it) },
                        getItemsForCategory = { state.getItemsForCategory(it) },
                        titleMaxLines = titleMaxLines,
                        showUrlInList = showUrlInList,
                        paginationEnabled = viewModel.paginationEnabled,
                        onCategoryFirstVisible = viewModel::onCategoryFirstVisible,
                        onLoadMore = viewModel::loadMoreForCategory,
                        getLoadMoreKey = { state.categoryLoadKey(it) },
                        isCategoryLoading = { state.paginationLoadingCategories.contains(it.id) },
                    )
                }
            }
            eu.kanade.presentation.library.components.FenrirReadForYouHost(
                onOpenManga = { navigator.push(MangaScreen(it)) },
            )
            eu.kanade.presentation.components.FenrirScrollPill(
                label = state.getToolbarTitle(defaultTitle = "Library", defaultCategoryTitle = "Default", page = state.coercedActiveCategoryIndex).text,
                visible = false && !fenrirPillShown && !state.selectionMode && state.toolbarQuery == null && !state.isLoading,
                modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter),
                actions = listOf(
                    androidx.compose.material.icons.Icons.Outlined.Search to {
                        eu.kanade.presentation.components.FenrirBars.shown.value = true
                        viewModel.search("")
                    },
                    androidx.compose.material.icons.Icons.Outlined.FilterList to { viewModel.showSettingsDialog() },
                ),
            )
            }
        }

        val onDismissRequest = viewModel::closeDialog
        when (val dialog = state.dialog) {
            is LibraryViewModel.Dialog.SettingsSheet -> run {
                LibrarySettingsDialog(
                    onDismissRequest = onDismissRequest,
                    viewModel = settingsViewModel,
                    category = state.activeCategory,
                )
            }
            is LibraryViewModel.Dialog.ChangeCategory -> {
                ChangeCategoryDialog(
                    initialSelection = dialog.initialSelection,
                    onDismissRequest = onDismissRequest,
                    onEditCategories = {
                        viewModel.clearSelection()
                        navigator.push(CategoryScreen())
                    },
                    onConfirm = { include, exclude ->
                        viewModel.clearSelection()
                        viewModel.setMangaCategories(dialog.manga, include, exclude)
                    },
                )
            }
            is LibraryViewModel.Dialog.UpdateSelected -> {
                UpdateSelectedDialog(
                    onDismissRequest = onDismissRequest,
                    onConfirm = { fetchChapters, fetchDetails, ignoreSkipRecentlyUpdated ->
                        viewModel.updateSelected(
                            dialog.manga,
                            fetchChapters,
                            fetchDetails,
                            ignoreSkipRecentlyUpdated,
                        )
                    },
                )
            }
            is LibraryViewModel.Dialog.DeleteManga -> {
                DeleteLibraryMangaDialog(
                    containsLocalManga = dialog.manga.any(Manga::isLocal),
                    onDismissRequest = onDismissRequest,
                    onConfirm = {
                            deleteManga,
                            deleteChapter,
                            clearChaptersFromDb,
                            deleteTranslations,
                            clearCovers,
                            clearDescriptions,
                            clearTags,
                        ->
                        viewModel.removeMangas(
                            dialog.manga,
                            deleteManga,
                            deleteChapter,
                            clearChaptersFromDb,
                            deleteTranslations,
                            clearCovers,
                            clearDescriptions,
                            clearTags,
                        )
                        viewModel.clearSelection()
                    },
                )
            }
            is LibraryViewModel.Dialog.CategoryAction -> {
                DeleteLibraryMangaDialog(
                    containsLocalManga = false,
                    onDismissRequest = onDismissRequest,
                    onConfirm = {
                            deleteManga,
                            deleteChapter,
                            clearChaptersFromDb,
                            deleteTranslations,
                            clearCovers,
                            clearDescriptions,
                            clearTags,
                        ->
                        viewModel.removeCategoryMangas(
                            categoryId = dialog.category.id,
                            deleteFromLibrary = deleteManga,
                            deleteChapters = deleteChapter,
                            clearChaptersFromDb = clearChaptersFromDb,
                            deleteTranslations = deleteTranslations,
                            clearCovers = clearCovers,
                            clearDescriptions = clearDescriptions,
                            clearTags = clearTags,
                        )
                    },
                )
            }
            is LibraryViewModel.Dialog.MarkReadConfirmation -> {
                MarkReadConfirmationDialog(
                    read = dialog.read,
                    onDismissRequest = onDismissRequest,
                    onConfirm = {
                        viewModel.markReadSelection(dialog.read)
                    },
                )
            }
            is LibraryViewModel.Dialog.MassImport -> {
                MassImportDialog(
                    onDismissRequest = onDismissRequest,
                )
            }
            is LibraryViewModel.Dialog.ImportEpub -> {
                // EPUB import now uses full-screen navigation from the toolbar action.
                onDismissRequest()
            }
            is LibraryViewModel.Dialog.ExportEpub -> {
                eu.kanade.presentation.library.components.BatchExportEpubDialog(
                    mangaList = dialog.manga,
                    onDismissRequest = onDismissRequest,
                    onExport = { uri, options ->
                        viewModel.exportNovelsAsEpub(dialog.manga, uri, options)
                    },
                )
            }
            // DuplicateDetection now navigates to new screen, not a dialog
            is LibraryViewModel.Dialog.DuplicateDetection -> {
                // Navigation handled by toolbar click, dismiss dialog
                onDismissRequest()
            }
            null -> {}
        }

        BackHandler(enabled = state.selectionMode || state.toolbarQuery != null) {
            when {
                state.selectionMode -> viewModel.clearSelection()
                state.toolbarQuery != null -> viewModel.clearSearch()
            }
        }

        // Secret Reading: a lock or a switch never leaves books from the other collection selected
        val mugiGen by eu.kanade.tachiyomi.vault.Vault.sessionGen.collectAsState()
        val mugiSecret by eu.kanade.tachiyomi.vault.Vault.secretView.collectAsState()
        LaunchedEffect(mugiGen, mugiSecret) {
            val live = eu.kanade.tachiyomi.vault.Vault.currentView()
            if (state.selection.any { !live.shows(it) }) viewModel.clearSelection()
        }
        LaunchedEffect(state.selectionMode, state.dialog) {
            HomeScreen.showBottomNav(!state.selectionMode)
        }

        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                (context as? MainActivity)?.ready = true
            }
        }

        LaunchedEffect(Unit) {
            launch { queryEvent.receiveAsFlow().collect(viewModel::search) }
            launch { requestSettingsSheetEvent.receiveAsFlow().collectLatest { viewModel.showSettingsDialog() } }
        }
    }

    // For invoking search from other screen
    private val queryEvent = Channel<String>()
    suspend fun search(query: String) = queryEvent.send(query)

    // For opening settings sheet in LibraryController
    private val requestSettingsSheetEvent = Channel<Unit>()
    private suspend fun requestOpenSettingsSheet() = requestSettingsSheetEvent.send(Unit)
}
