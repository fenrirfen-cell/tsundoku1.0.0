package eu.kanade.tachiyomi.ui.browse.source.browse

import androidx.compose.ui.draw.drawBehind
import tachiyomi.domain.library.model.LibraryDisplayMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.material3.ExposedDropdownMenu
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.core.util.ifSourcesLoaded
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.browse.BrowseSourceContent
import eu.kanade.presentation.browse.MissingSourceScreen
import eu.kanade.presentation.browse.components.BrowseSourceToolbar
import eu.kanade.presentation.browse.components.RemoveMangaDialog
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.library.components.MassImportDialog
import eu.kanade.presentation.manga.DuplicateMangaDialog
import eu.kanade.presentation.util.AssistContentScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.source.isNovelSource
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.browse.extension.details.SourcePreferencesScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Listing
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.webview.WebViewScreen
import eu.kanade.tachiyomi.util.source.resolveRelativeUrl
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import mihon.feature.migration.dialog.MigrateMangaDialog
import mihon.presentation.core.util.collectAsLazyPagingItems
import tachiyomi.core.common.Constants
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.LocalNovelSource
import tachiyomi.source.local.LocalSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data class BrowseSourceScreen(
    val sourceId: Long,
    private val listingQuery: String?,
) : Screen(), AssistContentScreen {

    private var assistUrl: String? = null

    override fun onProvideAssistUrl() = assistUrl

    /** What Home's top needs from the source page under it. */
    class HomeBar(val search: () -> Unit, val website: (() -> Unit)?, val filter: () -> Unit)

    /** The same page as a tab of Home: [top] stands where its own bar would, and Back goes to Home's front. */
    private class HomeTab(val top: @Composable (HomeBar) -> Unit, val back: () -> Unit)

    @Composable
    fun Embedded(top: @Composable (HomeBar) -> Unit, onBack: () -> Unit) = androidx.compose.runtime.key(sourceId) { Page(HomeTab(top, onBack)) }

    @Composable
    override fun Content() = Page(null)

    @Composable
    private fun Page(tab: HomeTab?) {
        // MugiVerse Private Library mode: a source page opened from it uses the private red for its
        // chips, buttons and highlights (owner Dec 17); otherwise the normal theme
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && eu.kanade.tachiyomi.vault.Vault.currentView().secret) {
            val red = androidx.compose.ui.graphics.Color(0xFFFF797D)
            val scheme = androidx.compose.material3.MaterialTheme.colorScheme.copy(
                primary = red,
                onPrimary = androidx.compose.ui.graphics.Color(0xFF2A0508),
                secondary = red,
                onSecondary = androidx.compose.ui.graphics.Color(0xFF2A0508),
                primaryContainer = androidx.compose.ui.graphics.Color(0xFF4A1219),
                onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFFD9DC),
                secondaryContainer = androidx.compose.ui.graphics.Color(0xFF4A1219),
                onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFFFD9DC),
            )
            androidx.compose.material3.MaterialTheme(colorScheme = scheme) { SourceContent(tab) }
        } else {
            SourceContent(tab)
        }
    }

    @Composable
    private fun SourceContent(tab: HomeTab?) {
        if (!ifSourcesLoaded()) {
            LoadingScreen()
            return
        }

        val viewModel = viewModel<BrowseSourceViewModel>(
            // one per source: Home shows several of these pages on the same screen
            key = tab?.let { "home-$sourceId" },
            factory = BrowseSourceViewModel.Factory,
            extras = CreationExtras {
                set(BrowseSourceViewModel.SOURCE_ID_KEY, sourceId)
                set(BrowseSourceViewModel.LISTING_QUERY_KEY, listingQuery)
            },
        )
        val state by viewModel.state.collectAsState()
        val source = viewModel.source

        val navigator = LocalNavigator.currentOrThrow

        // Back confirmation state
        val sourcePreferences = remember { Injekt.get<SourcePreferences>() }
        val confirmBackAfterPages by sourcePreferences.confirmBackAfterPages.changes().collectAsState(initial = 0)
        val showPageNumber by sourcePreferences.showPageNumber.changes().collectAsState(initial = false)
        val skipCoverLoading by sourcePreferences.skipCoverLoading.changes().collectAsState(initial = false)
        val cards by sourcePreferences.sourceCards.changes().collectAsState(initial = sourcePreferences.sourceCards.get())
        val currentPage by viewModel.currentPage.collectAsState()
        var showBackConfirmDialog by remember { mutableStateOf(false) }

        // the source opens on its front unless you came for a list, a search, or browse with covers off
        var home by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(viewModel.state.value.listing == Listing.Popular) }
        val frontOfSource = {
            val away = !home || state.listing != Listing.Popular
            if (away) {
                if (state.listing != Listing.Popular) viewModel.clearFilters()
                home = true
            }
            away && !skipCoverLoading
        }

        val navigateUp: () -> Unit = {
            when {
                !state.isUserQuery && state.toolbarQuery != null -> viewModel.setToolbarQuery(null)
                // Check if we should show confirmation before going back
                source.isNovelSource() && confirmBackAfterPages > 0 && currentPage > confirmBackAfterPages -> {
                    showBackConfirmDialog = true
                }
                tab != null -> if (!frontOfSource()) tab.back()
                else -> navigator.pop()
            }
        }

        // Intercept system back button with the same threshold logic
        BackHandler(enabled = true) {
            navigateUp()
        }

        if (source is StubSource) {
            MissingSourceScreen(
                source = source,
                navigateUp = navigateUp,
            )
            return
        }

        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current
        val uriHandler = LocalUriHandler.current
        val snackbarHostState = remember { SnackbarHostState() }
        var showMassImportDialog by remember { mutableStateOf(false) }
        var lastImportResult by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }

        val mangaList = viewModel.mangaPagerFlowFlow.collectAsLazyPagingItems()

        val hasHome = source !is LocalSource && source !is LocalNovelSource && source is eu.kanade.tachiyomi.source.CatalogueSource && !skipCoverLoading
        val onHome = home && hasHome && !state.selectionMode && state.listing == Listing.Popular
        // site down: the normal page says so, with its Retry
        val showHome = onHome && (mangaList.itemCount > 0 || mangaList.loadState.refresh is androidx.paging.LoadState.Loading)
        val homeList = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(state.listing, state.selectionMode) { if (state.listing != Listing.Popular || state.selectionMode) home = false }
        val pageDialog = remember { mutableStateOf(false) }
        // its rows on Home show the light behind the top; everything else keeps the plain bar
        val glows = tab != null && showHome && state.toolbarQuery == null
        val barColor = if (glows) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surface
        val onMangaLong: (tachiyomi.domain.manga.model.Manga) -> Unit = { manga ->
            scope.launchIO {
                val duplicates = viewModel.getDuplicateLibraryManga(manga)
                when {
                    manga.favorite -> viewModel.setDialog(
                        BrowseSourceViewModel.Dialog.RemoveManga(manga),
                    )
                    duplicates.isNotEmpty() -> viewModel.setDialog(
                        BrowseSourceViewModel.Dialog.AddDuplicateManga(manga, duplicates),
                    )
                    else -> viewModel.addFavorite(manga)
                }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }

        // Auto-load pages when page range loading is active
        val targetEndPage by viewModel.targetEndPage.collectAsState()
        LaunchedEffect(currentPage, targetEndPage, mangaList.loadState.append) {
            val endPage = targetEndPage
            if (endPage != null && currentPage < endPage) {
                // Wait for current page to finish loading
                if (mangaList.loadState.append is androidx.paging.LoadState.NotLoading) {
                    // Small delay between page loads to avoid overwhelming the source
                    kotlinx.coroutines.delay(500)
                    // Trigger next page load by accessing beyond current items
                    if (mangaList.itemCount > 0) {
                        // Access the last item to trigger append
                        mangaList[mangaList.itemCount - 1]
                    }
                }
            } else if (endPage != null && currentPage >= endPage) {
                // Range loading complete
                viewModel.clearTargetEndPage()
                snackbarHostState.showSnackbar(
                    message = "Finished loading pages up to $endPage",
                    duration = SnackbarDuration.Short,
                )
            }
        }

        // Show snackbar when import completes
        LaunchedEffect(lastImportResult) {
            lastImportResult?.let { (added, skipped, errored) ->
                snackbarHostState.showSnackbar(
                    message = "Imported: $added added, $skipped skipped, $errored errors",
                    duration = SnackbarDuration.Short,
                )
            }
        }

        val onHelpClick = {
            val url = if (source is LocalNovelSource) LocalNovelSource.HELP_URL else LocalSource.HELP_URL
            uriHandler.openUri(url)
        }
        val onOpenFolderClick = {
            val localNovelSource = source as? LocalNovelSource
            val dirUri = localNovelSource?.getLocalSourceDir()
            if (dirUri != null) {
                val intent = Intent(Intent.ACTION_VIEW, dirUri).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(intent) }.onFailure {
                    scope.launchIO {
                        snackbarHostState.showSnackbar(
                            context.stringResource(TDMR.strings.local_novel_source_open_folder_error),
                        )
                    }
                }
            }
        }
        val onWebViewClick = f@{
            val url: String
            val name: String
            val id: Long

            when (source) {
                is HttpSource -> {
                    url = source.baseUrl
                    name = source.name
                    id = source.id
                }
                is eu.kanade.tachiyomi.jsplugin.source.JsSource -> {
                    url = source.baseUrl
                    name = source.name
                    id = source.id
                }
                else -> return@f
            }

            navigator.push(
                WebViewScreen(
                    url = url,
                    initialTitle = name,
                    sourceId = id,
                ),
            )
        }

        LaunchedEffect(source) {
            assistUrl = (source as? HttpSource)?.getHomeUrl()
        }

        // A source with rows only needs Filter (its rows have their own lists behind the arrow). Files on this phone, and
        // sources without covers, keep Popular and Latest: the one you're on, tapped again, goes back to the front
        val buttons: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val onPopular = state.listing == Listing.Popular && !onHome
                if (!hasHome) TopChip(stringResource(MR.strings.popular), onPopular, Modifier.weight(1f)) {
                    if (state.listing != Listing.Popular) viewModel.clearFilters()
                    home = onPopular && hasHome
                }
                if (!hasHome && viewModel.source.supportsLatest) {
                    TopChip(stringResource(MR.strings.latest), state.listing == Listing.Latest, Modifier.weight(1f)) {
                        if (state.listing == Listing.Latest && hasHome) {
                            frontOfSource()
                        } else {
                            viewModel.clearFilters()
                            viewModel.setListing(Listing.Latest)
                        }
                    }
                }
                val search = state.listing as? Listing.Search
                val picked = search?.let { eu.kanade.presentation.browse.MugiSourceGenres(it.filters).label }
                TopChip(
                    picked ?: stringResource(MR.strings.action_filter),
                    search != null,
                    if (hasHome) Modifier else Modifier.weight(1f),
                    onClear = if (hasHome && !onHome) ({ frontOfSource(); Unit }) else if (picked != null) viewModel::clearFilters else null,
                    onClick = viewModel::openFilterSheet,
                )
            }
        }

        val bar: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .drawBehind { drawRect(barColor) }
                        .pointerInput(Unit) {},
                ) {
                    if (tab != null && state.toolbarQuery == null && !state.selectionMode) {
                        tab.top(
                            HomeBar(
                                search = { viewModel.setToolbarQuery("") },
                                website = if (source is HttpSource || source is eu.kanade.tachiyomi.jsplugin.source.JsSource) ({ onWebViewClick() }) else null,
                                filter = viewModel::openFilterSheet,
                            ),
                        )
                    } else BrowseSourceToolbar(
                        searchQuery = state.toolbarQuery,
                        onSearchQueryChange = viewModel::setToolbarQuery,
                        source = viewModel.source,
                        displayMode = viewModel.displayMode,
                        onDisplayModeChange = { viewModel.displayMode = it },
                        navigateUp = navigateUp,
                        onWebViewClick = onWebViewClick,
                        showPageNumber = showPageNumber,
                        currentPage = currentPage,
                        onPageJump = { targetPage ->
                            viewModel.jumpToPage(targetPage)
                            scope.launchIO {
                                snackbarHostState.showSnackbar(
                                    message = "Jumping to page $targetPage...",
                                    duration = SnackbarDuration.Short,
                                )
                            }
                        },
                        onPageRangeLoad = { startPage, endPage ->
                            viewModel.loadPageRange(startPage, endPage)
                            scope.launchIO {
                                snackbarHostState.showSnackbar(
                                    message = "Loading pages $startPage to $endPage...",
                                    duration = SnackbarDuration.Short,
                                )
                            }
                        },
                        onHelpClick = onHelpClick,
                        onSettingsClick = { navigator.push(SourcePreferencesScreen(sourceId)) },
                        onSearch = viewModel::search,
                        clean = true,
                        backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
                        pageDialog = pageDialog,
                    )

                    // on Home a source's Filter is in the menu on top
                    if (!state.selectionMode && !(onHome && tab != null)) buttons()
                    if (state.selectionMode) Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = MaterialTheme.padding.small),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    ) {
                        // Multi-select chip for mass import
                        if (state.selectionMode) FilterChip(
                            selected = state.selectionMode,
                            onClick = viewModel::toggleSelectionMode,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(FilterChipDefaults.IconSize),
                                )
                            },
                            label = {
                                Text(
                                    text = if (state.selectionMode && state.selection.isNotEmpty()) {
                                        "${state.selection.size} selected"
                                    } else {
                                        "Tap books to pick"
                                    },
                                )
                            },
                        )
                        // Select All chip (only visible in selection mode)
                        if (state.selectionMode) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    viewModel.selectAll(mangaList.itemSnapshotList.items.mapNotNull { it.value })
                                },
                                label = {
                                    Text(text = stringResource(MR.strings.action_select_all))
                                },
                            )
                        }
                        if (state.selectionMode && state.selection.isNotEmpty()) {
                            if (source is LocalNovelSource) {
                                FilterChip(
                                    selected = true,
                                    onClick = { viewModel.showBulkAddLocalNovelsDialog() },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Favorite,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(TDMR.strings.local_novel_source_add_to_library))
                                    },
                                )
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        viewModel.refreshLocalNovelCovers(state.selection) { count ->
                                            scope.launchIO {
                                                snackbarHostState.showSnackbar(
                                                    context.stringResource(
                                                        TDMR.strings.local_novel_source_covers_refreshed,
                                                        count,
                                                    ),
                                                    duration = SnackbarDuration.Short,
                                                )
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Autorenew,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    },
                                    label = {
                                        Text(text = stringResource(TDMR.strings.local_novel_source_refresh_covers))
                                    },
                                )
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        viewModel.setDialog(
                                            BrowseSourceViewModel.Dialog.ConfirmDeleteLocalNovels(state.selection),
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    },
                                    label = { Text(text = stringResource(MR.strings.action_delete)) },
                                )
                            } else {
                                FilterChip(
                                    selected = true,
                                    onClick = { showMassImportDialog = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Favorite,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    },
                                    label = { Text(text = stringResource(MR.strings.add_to_library)) },
                                )
                            }
                        }
                    }

                    if (!onHome) HorizontalDivider()
                }
        }
        // on Home the bar stands above the books, not over them: when it goes away only places move, nothing is built again
        val above = tab != null && state.toolbarQuery == null && !state.selectionMode
        // the rows of a source on Home are drawn in glass (owner, Dec 30); the Private Library keeps its red
        val glass = glows && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value
        androidx.compose.runtime.DisposableEffect(glass) {
            eu.kanade.presentation.components.MugiGlass.plugin = glass
            onDispose { eu.kanade.presentation.components.MugiGlass.plugin = false }
        }
        androidx.compose.runtime.CompositionLocalProvider(eu.kanade.presentation.components.LocalMugiGlass provides glass) {
        Scaffold(
            containerColor = if (glows) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = { if (!above) bar() },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { paddingValues ->
            val inner = if (above) androidx.compose.foundation.layout.PaddingValues(bottom = maxOf(paddingValues.calculateBottomPadding(), 128.dp)) else paddingValues
            Column(Modifier.fillMaxSize()) {
            if (above) bar()
            androidx.compose.foundation.layout.Box(Modifier.weight(1f).fillMaxWidth()) {
            if (showHome) {
                // books from AniList and the trackers aren't on this plugin: a sheet finds where to read them
                val onAniList = eu.kanade.tachiyomi.ui.browse.rememberMugiAniListTap { navigator.push(it) }
                val aniList = eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList.ID
                var held by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<tachiyomi.domain.manga.model.Manga?>(null) }
                held?.let { h ->
                    if (h.source == aniList) eu.kanade.tachiyomi.ui.browse.MugiExtraSheet(h, onFind = { onAniList(h) }) { held = null }
                    else eu.kanade.tachiyomi.ui.browse.MugiHoldPreview(h, source.isNovelSource(), onInfo = { held = null; eu.kanade.presentation.library.components.MugiDropUi.open(h) { navigator.push(MangaScreen(h.id, true)) } }) { held = null }
                }
                val actions = remember(source.id, state.translateTitles, state.translatedTitles) {
                    eu.kanade.presentation.browse.MugiShelfActions(
                        onOpen = { if (it.source == aniList) onAniList(it) else eu.kanade.presentation.library.components.MugiDropUi.open(it) { navigator.push(MangaScreen(it.id, true)) } },
                        onHold = { if (it.source == aniList || eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value) held = it else onMangaLong(it) },
                        titleOf = { if (state.translateTitles) state.translatedTitles[it.id] ?: it.title else it.title },
                    )
                }
                val mine = source as eu.kanade.tachiyomi.source.CatalogueSource
                eu.kanade.presentation.browse.MugiPull(refresh = {
                    eu.kanade.tachiyomi.ui.browse.MugiDiscoverBooks.fresh()
                    eu.kanade.tachiyomi.ui.browse.frontpage.MugiSourceShelves.load(mine)
                }) { eu.kanade.presentation.browse.MugiSourceHome(
                    source = source as eu.kanade.tachiyomi.source.CatalogueSource,
                    listState = homeList,
                    contentPadding = inner,
                    actions = actions,
                    onShelves = { shelves ->
                        if (state.translateTitles) shelves.forEach { s -> s.books.orEmpty().take(12).forEach { viewModel.translateManga(it.manga) } }
                    },
                    onAll = { shelf, genres, own ->
                        val genre = genres.joinToString(eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill.AND).ifEmpty { null }
                        val added = eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginRows.line(shelf.name)
                        val extra = added != null || shelf.name in eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginExtras.names
                        val title = eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginRows.shown(shelf.name)
                        val screen = if (extra) {
                            eu.kanade.tachiyomi.ui.browse.MugiShelfScreen(title, (added ?: eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginExtras.line(shelf.name, source.isNovelSource())).orEmpty(), shelf.kind.name, shelf.ids, shelf.genre, source.isNovelSource())
                        } else if (own != null) {
                            // no genre list to ask: its books, and only the ones with these
                            eu.kanade.tachiyomi.ui.browse.MugiShelfScreen(genre ?: shelf.name, source.name, eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind.POPULAR.name, listOf(source.id), null, source.isNovelSource(), genres)
                        } else {
                            eu.kanade.tachiyomi.ui.browse.MugiShelfScreen(genre ?: title, source.name, shelf.kind.name, listOf(source.id), genre ?: shelf.genre, source.isNovelSource())
                        }
                        val first = own ?: if (genre == null) shelf.books.orEmpty() else emptyList()
                        eu.kanade.tachiyomi.ui.browse.MugiShelfPage.open(screen, first)
                        navigator.push(screen)
                    },
                ) }
                return@Box
            }
            eu.kanade.presentation.browse.MugiPull(enabled = !state.selectionMode, refresh = {
                mangaList.refresh()
                kotlinx.coroutines.delay(400)
                androidx.compose.runtime.snapshotFlow { mangaList.loadState.refresh is androidx.paging.LoadState.Loading }.first { !it }
            }) { BrowseSourceContent(
                source = viewModel.source,
                mangaList = mangaList,
                columns = viewModel.getColumnsPreference(LocalConfiguration.current.orientation),
                displayMode = viewModel.displayMode,
                snackbarHostState = snackbarHostState,
                contentPadding = inner,
                onWebViewClick = onWebViewClick,
                onHelpClick = { uriHandler.openUri(Constants.URL_HELP) },
                onLocalSourceHelpClick = onHelpClick,
                onOpenFolderClick = onOpenFolderClick,
                selectionMode = state.selectionMode,
                selection = state.selection,
                translateTitles = state.translateTitles,
                translatedTitles = state.translatedTitles,
                onTranslateManga = viewModel::translateManga,
                onMangaClick = { manga ->
                    if (state.selectionMode) {
                        viewModel.toggleSelection(manga)
                    } else {
                        eu.kanade.presentation.library.components.MugiDropUi.open(manga) { navigator.push(MangaScreen(manga.id, true)) }
                    }
                },
                titleMaxLines = viewModel.titleMaxLines,
                skipCoverLoading = skipCoverLoading,
                cards = cards,
                onMangaLongClick = { manga ->
                    if (state.selectionMode) {
                        viewModel.toggleSelection(manga)
                    } else {
                        onMangaLong(manga)
                    }
                },
            ) }
            }
            }
        }
        }

        val onDismissRequest = { viewModel.setDialog(null) }
        when (val dialog = state.dialog) {
            is BrowseSourceViewModel.Dialog.Filter -> {
                val presets by viewModel.filterPresets.collectAsState()
                SourceFilterDialog(
                    onDismissRequest = onDismissRequest,
                    filters = state.pendingFilters, // Use pendingFilters for editing
                    onReset = viewModel::resetFilters,
                    onFilter = { viewModel.search(filters = state.pendingFilters) }, // Apply pendingFilters on search
                    onUpdate = viewModel::setFilters,
                    onOpenPresets = viewModel::openPresetSheet,
                    presets = presets,
                    onSavePreset = viewModel::saveFilterPreset,
                    onLoadPreset = viewModel::loadFilterPreset,
                    onDeletePreset = viewModel::deleteFilterPreset,
                    extra = {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                            PanelLabel("View")
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val mode = viewModel.displayMode
                                PanelChip(
                                    "Title on cover",
                                    !cards && (mode == LibraryDisplayMode.CompactGrid || mode == LibraryDisplayMode.CoverOnlyGrid),
                                    false,
                                    null,
                                ) {
                                    sourcePreferences.sourceCards.set(false)
                                    viewModel.displayMode = LibraryDisplayMode.CompactGrid
                                }
                                PanelChip("Title below", !cards && mode == LibraryDisplayMode.ComfortableGrid, false, null) {
                                    sourcePreferences.sourceCards.set(false)
                                    viewModel.displayMode = LibraryDisplayMode.ComfortableGrid
                                }
                                PanelChip("List", !cards && mode == LibraryDisplayMode.List, false, null) {
                                    sourcePreferences.sourceCards.set(false)
                                    viewModel.displayMode = LibraryDisplayMode.List
                                }
                                PanelChip("Cards", cards, false, null) { sourcePreferences.sourceCards.set(true) }
                                PanelChip("Translate titles", state.translateTitles, false, null) { viewModel.toggleTranslateTitles() }
                            }
                            PanelLabel("More")
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                @Composable
                                fun go(text: String, action: () -> Unit) = PanelChip(text, false, false, null) {
                                    onDismissRequest()
                                    action()
                                }
                                go("Select books") { viewModel.toggleSelectionMode() }
                                go("Go to page") {
                                    home = false
                                    pageDialog.value = true
                                }
                                if (source is LocalSource || source is LocalNovelSource) {
                                    go(stringResource(MR.strings.label_help)) { onHelpClick() }
                                } else {
                                    go("Open website") { onWebViewClick() }
                                }
                                if (source is eu.kanade.tachiyomi.source.ConfigurableSource) {
                                    go("Source settings") { navigator.push(SourcePreferencesScreen(sourceId)) }
                                }
                            }
                        }
                    },
                )
            }
            is BrowseSourceViewModel.Dialog.FilterPresets -> {
                val presets by viewModel.filterPresets.collectAsState()
                val autoApplyEnabled by viewModel.autoApplyFilterPresets.collectAsState()
                FilterPresetsDialog(
                    onDismissRequest = onDismissRequest,
                    presets = presets,
                    currentFilters = state.filters,
                    autoApplyEnabled = autoApplyEnabled,
                    onSavePreset = { name, setAsDefault ->
                        viewModel.saveFilterPreset(name, setAsDefault)
                    },
                    onLoadPreset = { presetId ->
                        viewModel.loadFilterPreset(presetId)
                        // loadFilterPreset now opens the filter dialog automatically
                    },
                    onDeletePreset = viewModel::deleteFilterPreset,
                    onSetDefaultPreset = viewModel::setDefaultFilterPreset,
                    onToggleAutoApply = viewModel::setAutoApplyPresets,
                )
            }
            is BrowseSourceViewModel.Dialog.AddDuplicateManga -> {
                DuplicateMangaDialog(
                    duplicates = dialog.duplicates,
                    onDismissRequest = onDismissRequest,
                    onConfirm = { viewModel.addFavorite(dialog.manga) },
                    onOpenManga = { navigator.push(MangaScreen(it.id)) },
                    onMigrate = { viewModel.setDialog(BrowseSourceViewModel.Dialog.Migrate(dialog.manga, it)) },
                )
            }

            is BrowseSourceViewModel.Dialog.Migrate -> {
                MigrateMangaDialog(
                    current = dialog.current,
                    target = dialog.target,
                    // Initiated from the context of [dialog.target] so we show [dialog.current].
                    onClickTitle = { navigator.push(MangaScreen(dialog.current.id)) },
                    onDismissRequest = onDismissRequest,
                )
            }
            is BrowseSourceViewModel.Dialog.RemoveManga -> {
                RemoveMangaDialog(
                    onDismissRequest = onDismissRequest,
                    onConfirm = {
                        viewModel.changeMangaFavorite(dialog.manga)
                    },
                    mangaToRemove = dialog.manga,
                )
            }
            is BrowseSourceViewModel.Dialog.ChangeMangaCategory -> {
                ChangeCategoryDialog(
                    initialSelection = dialog.initialSelection,
                    onDismissRequest = onDismissRequest,
                    suggestion = if (!dialog.manga.favorite) eu.kanade.tachiyomi.data.library.SmartCategories.suggest(dialog.manga) else null,
                    addingManga = if (!dialog.manga.favorite) dialog.manga else null,
                    onEditCategories = { navigator.push(CategoryScreen()) },
                    onConfirm = { include, _ ->
                        viewModel.changeMangaFavorite(dialog.manga)
                        viewModel.moveMangaToCategories(dialog.manga, include)
                        // Remember selected categories for next selection
                        viewModel.rememberCategorySelection(include)
                    },
                )
            }
            is BrowseSourceViewModel.Dialog.ConfirmDeleteLocalNovels -> {
                AlertDialog(
                    onDismissRequest = onDismissRequest,
                    title = { Text(text = stringResource(TDMR.strings.local_novel_source_delete_title)) },
                    text = { Text(text = stringResource(TDMR.strings.local_novel_source_delete_message)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.deleteLocalNovels(dialog.mangas) { _, failed ->
                                    if (failed > 0) {
                                        scope.launchIO {
                                            snackbarHostState.showSnackbar(
                                                context.stringResource(
                                                    TDMR.strings.local_novel_source_delete_failed,
                                                    failed,
                                                ),
                                                duration = SnackbarDuration.Long,
                                            )
                                        }
                                    }
                                }
                            },
                        ) {
                            Text(text = stringResource(MR.strings.action_delete))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = onDismissRequest) {
                            Text(text = stringResource(MR.strings.action_cancel))
                        }
                    },
                )
            }
            is BrowseSourceViewModel.Dialog.BulkAddLocalNovels -> {
                LocalNovelsAddToCategoryDialog(
                    categories = dialog.categories,
                    onDismissRequest = onDismissRequest,
                    onConfirm = { categoryId ->
                        viewModel.massImportToCategory(categoryId)
                    },
                )
            }
            else -> {}
        }

        // Show the library's comprehensive mass import dialog for URL-based imports
        if (showMassImportDialog) {
            // Prefill dialog with selected novels' URLs (one per line)
            val selected = viewModel.state.value.selection
            val initialText = selected.joinToString("\n") { manga ->
                when (val resolvedSource = viewModel.source) {
                    is eu.kanade.tachiyomi.jsplugin.source.JsSource -> resolveRelativeUrl(
                        resolvedSource.baseUrl,
                        manga.url,
                    )
                    is HttpSource -> resolveRelativeUrl(resolvedSource.baseUrl, manga.url)
                    else -> manga.url
                }
            }

            MassImportDialog(
                onDismissRequest = {
                    showMassImportDialog = false
                    viewModel.clearSelection()
                },
                initialText = initialText,
                isNovelMode = viewModel.source.isNovelSource(),
                preferredSourceId = viewModel.source.id,
            )
        }

        // Back confirmation dialog when many pages loaded
        if (showBackConfirmDialog) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showBackConfirmDialog = false },
                title = { Text(text = "Leave browse?") },
                text = { Text(text = "You have loaded $currentPage pages. Are you sure you want to go back?") },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            showBackConfirmDialog = false
                            navigator.pop()
                        },
                    ) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { showBackConfirmDialog = false },
                    ) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                },
            )
        }

        LaunchedEffect(Unit) {
            queryEvent.receiveAsFlow()
                .collectLatest {
                    when (it) {
                        is SearchType.Genre -> viewModel.searchGenre(it.txt)
                        is SearchType.Text -> viewModel.search(it.txt)
                    }
                }
        }
    }

    suspend fun search(query: String) = queryEvent.send(SearchType.Text(query))
    suspend fun searchGenre(name: String) = queryEvent.send(SearchType.Genre(name))

    companion object {
        private val queryEvent = Channel<SearchType>()
    }

    sealed class SearchType(val txt: String) {
        class Text(txt: String) : SearchType(txt)
        class Genre(txt: String) : SearchType(txt)
    }
}

/** One of the four buttons under the source's name. */
@Composable
private fun TopChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClear: (() -> Unit)? = null, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = androidx.compose.foundation.shape.CircleShape
    Row(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f))
            .border(if (on) 1.5.dp else 1.dp, if (on) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), shape)
            .semantics { selected = on }
            .clickable(onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = if (onClear == null) 12.dp else 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = if (on) accent else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onClear != null) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Clear filter",
                tint = accent,
                modifier = Modifier.padding(start = 4.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(onClick = onClear).padding(8.dp).size(18.dp),
            )
        }
    }
}

@Composable
private fun LocalNovelsAddToCategoryDialog(
    categories: List<Category>,
    onDismissRequest: () -> Unit,
    onConfirm: (Long?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<Category?>(null) }
    val noCategoryLabel = stringResource(MR.strings.label_default)

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = stringResource(TDMR.strings.local_novel_source_add_to_library)) },
        text = {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it },
            ) {
                OutlinedTextField(
                    value = selectedCategory?.name ?: noCategoryLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(text = stringResource(TDMR.strings.local_novel_source_select_category)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(text = noCategoryLabel) },
                        onClick = {
                            selectedCategory = null
                            expanded = false
                        },
                    )
                    categories.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(text = category.visualName) },
                            onClick = {
                                selectedCategory = category
                                expanded = false
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedCategory?.id) }) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}
