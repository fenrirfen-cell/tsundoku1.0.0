package eu.kanade.tachiyomi.ui.browse

import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionsViewModel
import eu.kanade.tachiyomi.ui.browse.extension.NovelExtensionsViewModel
import eu.kanade.tachiyomi.ui.browse.extension.extensionsTab
import eu.kanade.tachiyomi.ui.browse.extension.novelExtensionsTab
import eu.kanade.tachiyomi.ui.browse.migration.sources.migrateSourceTab
import eu.kanade.tachiyomi.ui.browse.migration.sources.novelMigrateSourceTab
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchScreen
import eu.kanade.tachiyomi.ui.browse.source.novelSourcesTab
import eu.kanade.tachiyomi.ui.browse.source.sourcesTab
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data object BrowseTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_browse_enter)
            return TabOptions(
                index = 4u,
                title = stringResource(MR.strings.browse),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    /** Home, tapped while you're on it: from a source back to the front of Home. False when you're there already. */
    fun toFront(): Boolean = MugiHomeState.toFront()

    override suspend fun onReselect(navigator: Navigator) {
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            if (mugiSearchInGlass() && MugiHomeState.source.value != eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList.ID) {
                val hide = uy.kohesive.injekt.Injekt.get<eu.kanade.domain.base.BasePreferences>().hideMangaUi.get()
                navigator.push(MugiSearchScreen(MugiHomeState.source.value, eu.kanade.presentation.library.components.MugiRecentSources.novels.value || hide))
            } else {
                MugiHomeState.searching.value = true
            }
            return
        }
        val hideMangaUi = Injekt.get<BasePreferences>().hideMangaUi.get()
        navigator.push(if (hideMangaUi) NovelGlobalSearchScreen() else GlobalSearchScreen())
    }

    private val switchToExtensionTabChannel = Channel<Unit>(1, BufferOverflow.DROP_OLDEST)
    private val switchToSourcesChannel = Channel<Unit>(1, BufferOverflow.DROP_OLDEST)

    fun showExtension() {
        switchToExtensionTabChannel.trySend(Unit)
    }

    /** MugiVerse: open the Sources page (on top of Home in Modern). */
    fun showSources() {
        switchToSourcesChannel.trySend(Unit)
    }

    @Composable
    override fun Content() {
        if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            BrowsePages(switchToExtensionTabChannel, switchToSourcesChannel)
            return
        }
        // Modern (owner, Dec 27): Home. Sources, Extensions and Migrate open on top of it, with a way back
        val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
        val context = LocalContext.current
        MugiReadHome()
        LaunchedEffect(Unit) {
            switchToExtensionTabChannel.receiveAsFlow().collectLatest { navigator?.push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }
        }
        LaunchedEffect(Unit) {
            switchToSourcesChannel.receiveAsFlow().collectLatest { navigator?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
        }
        LaunchedEffect(Unit) { (context as? MainActivity)?.ready = true }
    }
}

/** Sources, Extensions and Migrate on one page (Modern), opened from Home's ⋯. */
class MugiSourcesScreen(private val page: Page) : eu.kanade.presentation.util.Screen() {
    enum class Page { SOURCES, EXTENSIONS, MIGRATE }

    @Composable
    override fun Content() {
        val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
        // beta 80: Extensions is a page of its own, manga and novels in one list
        if (page == Page.EXTENSIONS && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            eu.kanade.tachiyomi.ui.browse.extension.MugiExtensionsAlone { navigator?.pop() }
            return
        }
        BrowsePages(null, null, start = page, navigateUp = { navigator?.pop() })
    }
}

@Composable
private fun cafe.adriel.voyager.core.screen.Screen.BrowsePages(
    toExtensions: Channel<Unit>?,
    toSources: Channel<Unit>?,
    /** Its own page, opened there; null = the Browse tab, Discover first. */
    start: MugiSourcesScreen.Page? = null,
    navigateUp: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val basePreferences = remember { Injekt.get<BasePreferences>() }
    val hideMangaUi by basePreferences.hideMangaUi.collectAsState()
    val hideMangaBrowseTabs = hideMangaUi

    // Hoisted for extensions tab's search bar
    val extensionsViewModel = viewModel<ExtensionsViewModel>()
    val extensionsState by extensionsViewModel.state.collectAsState()

    val novelExtensionsViewModel = viewModel<NovelExtensionsViewModel>()
    val novelExtensionsState by novelExtensionsViewModel.state.collectAsState()

    // MugiVerse: Discover first (search, recent searches, your sources), then Sources, Extensions, Migrate
    val discover = eu.kanade.tachiyomi.EmbeddedHost.isMugi && start == null
    val discoverScope = androidx.compose.runtime.rememberCoroutineScope()
    var sourcesPage by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<(() -> Unit)?>(null) }
    val baseTabs = if (hideMangaBrowseTabs) {
        listOf(
            novelSourcesTab(),
            novelExtensionsTab(novelExtensionsViewModel),
            novelMigrateSourceTab(),
        )
    } else {
        listOf(
            novelSourcesTab(),
            sourcesTab(),
            novelExtensionsTab(novelExtensionsViewModel),
            extensionsTab(extensionsViewModel),
            novelMigrateSourceTab(),
            migrateSourceTab(),
        )
    }
    val shift = if (discover) 1 else 0
    val tabs = if (discover) listOf(mugiDiscoverTab(onAllSources = { sourcesPage?.invoke() })) + baseTabs else baseTabs

    val novelExtensionsTabIndex = (if (hideMangaBrowseTabs) 1 else 2) + shift
    val mangaExtensionsTabIndex = if (hideMangaBrowseTabs) null else 3 + shift

    val novelSideNow = hideMangaBrowseTabs || eu.kanade.presentation.library.components.MugiRecentSources.novels.value
    val state = rememberPagerState(
        // the page asked for, on the side (manga or novels) Home is on
        initialPage = when {
            start == null -> 0
            hideMangaBrowseTabs -> start.ordinal
            else -> start.ordinal * 2 + if (novelSideNow) 0 else 1
        },
    ) { tabs.size }
    // the Sources page that matches Discover's Manga / Novels choice
    sourcesPage = {
        val novelSide = eu.kanade.presentation.library.components.MugiRecentSources.novels.value || hideMangaBrowseTabs
        discoverScope.launch { state.animateScrollToPage(if (novelSide) shift else shift + 1) }
    }

    TabbedScreen(
        titleRes = if (start == null) MR.strings.browse else MR.strings.label_sources,
        navigateUp = navigateUp,
        tabs = tabs,
        state = state,
        sectionOf = { rawIndex ->
            // Fenrir: Sources / Extensions / Migrate, each with Novel and Manga (MugiVerse: Discover first).
            if (discover && rawIndex == 0) {
                "Discover" to ""
            } else {
                val index = rawIndex - shift
                if (hideMangaBrowseTabs) {
                    listOf("Sources", "Extensions", "Migrate")[index.coerceIn(0, 2)] to "Novel"
                } else {
                    listOf("Sources", "Sources", "Extensions", "Extensions", "Migrate", "Migrate")[index.coerceIn(0, 5)] to
                        (if (index % 2 == 0) "Novel" else "Manga")
                }
            }
        },
        searchQuery = when (state.currentPage) {
            novelExtensionsTabIndex -> novelExtensionsState.searchQuery
            mangaExtensionsTabIndex -> extensionsState.searchQuery
            else -> null
        },
        onChangeSearchQuery = { query ->
            when (state.currentPage) {
                novelExtensionsTabIndex -> novelExtensionsViewModel.search(query)
                mangaExtensionsTabIndex -> extensionsViewModel.search(query)
            }
        },
    )
    LaunchedEffect(Unit) {
        (toExtensions ?: return@LaunchedEffect).receiveAsFlow()
            .collectLatest {
                state.scrollToPage(if (hideMangaBrowseTabs) novelExtensionsTabIndex else 3 + shift)
            }
    }
    LaunchedEffect(Unit) {
        (toSources ?: return@LaunchedEffect).receiveAsFlow().collectLatest { sourcesPage?.invoke() }
    }

    LaunchedEffect(Unit) {
        (context as? MainActivity)?.ready = true
    }
}
