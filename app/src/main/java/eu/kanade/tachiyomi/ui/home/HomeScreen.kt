package eu.kanade.tachiyomi.ui.home

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import eu.kanade.presentation.components.mugiBackdrop
import eu.kanade.presentation.more.settings.mugiPageBackdrop
import eu.kanade.presentation.library.components.mugiLibraryGlow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.util.fastForEach
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.EmbeddedModeSwitchBar
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.library.LibraryTab
import eu.kanade.tachiyomi.ui.library.NovelsTab
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.updates.CalendarTab
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import kotlinx.coroutines.channels.Channel
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.draw.drawBehind
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import soup.compose.material.motion.animation.materialFadeThroughIn
import soup.compose.material.motion.animation.materialFadeThroughOut
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.NavigationBar
import tachiyomi.presentation.core.components.material.NavigationRail
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object HomeScreen : Screen() {

    private val librarySearchEvent = Channel<String>()
    private val openTabEvent = Channel<Tab>()
    private val showBottomNavEvent = Channel<Boolean>()

    @Suppress("ConstPropertyName")
    private const val TabFadeDuration = 200

    @Suppress("ConstPropertyName")
    private const val TabNavigatorKey = "HomeTabs"

    /** The Library page you were last on (the Home button goes back to it). */
    private var mugiLastLibraryTab: eu.kanade.presentation.util.Tab = NovelsTab

    private val TABS = listOf(
        NovelsTab,
        LibraryTab,
        UpdatesTab,
        HistoryTab,
        BrowseTab,
        MoreTab,
    )

    private val JOINED_TABS = listOf(
        NovelsTab,
        UpdatesTab,
        HistoryTab,
        BrowseTab,
        MoreTab,
    )

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val libraryPreferences = remember { Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>() }
        val basePreferences = remember { Injekt.get<BasePreferences>() }
        val isJoined by libraryPreferences.joinedLibrary.collectAsState()
        val hideMangaUi by basePreferences.hideMangaUi.collectAsState()
        val tabs = if (isJoined || hideMangaUi) JOINED_TABS else TABS
        // where you were last, not always the Library
        val start = remember { MugiLastPlace.start(eu.kanade.tachiyomi.mugi.MugiSafety.isKids, isJoined || hideMangaUi) }
        TabNavigator(
            tab = start,
            key = TabNavigatorKey,
        ) { tabNavigator ->
            LaunchedEffect(tabNavigator.current) { MugiLastPlace.page(tabNavigator.current) }
            // only what's open on the normal pages
            LaunchedEffect(Unit) {
                androidx.compose.runtime.snapshotFlow { eu.kanade.tachiyomi.ui.browse.MugiHomeState.source.value }.collect {
                    if (!eu.kanade.tachiyomi.vault.Vault.unlocked.value) MugiLastPlace.source(it)
                }
            }
            // Provide usable navigator to content screen
            CompositionLocalProvider(LocalNavigator provides navigator) {
                // Fenrir: like the Watch side, scrolling down tucks away the FENRIR READ header
                // and the glass bar; scrolling up brings them back.
                val barsShown by eu.kanade.presentation.components.FenrirBars.shown.collectAsState()
                LaunchedEffect(tabNavigator.current) { eu.kanade.presentation.components.FenrirBars.shown.value = true }
                // The header follows the finger (no timed animation resizing the screen mid-scroll);
                // the island only flips after a clear swipe in one direction, so it doesn't flicker.
                val followBar = remember { eu.kanade.presentation.library.components.FenrirFollowBar() }
                LaunchedEffect(tabNavigator.current) { followBar.show() }
                // back at the very top of the library (however it got there): the complete header returns
                LaunchedEffect(followBar) {
                    eu.kanade.presentation.library.components.FenrirFollowBar.atTop.collect { if (it > 0) followBar.animateShow() }
                }
                // the up button: the title comes in on the way up, not after everything stopped
                LaunchedEffect(followBar) {
                    var first = true
                    tachiyomi.presentation.core.components.ToTopHost.going.collect { if (!first) followBar.animateShow(); first = false }
                }
                // keep a solid strip behind the clock when the header tucks away
                val statusTopPx = WindowInsets.statusBars.getTop(androidx.compose.ui.platform.LocalDensity.current)
                followBar.keepPx = statusTopPx
                followBar.stripColor = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) (if (eu.kanade.presentation.components.MugiGlass.page) androidx.compose.ui.graphics.Color.Transparent else eu.kanade.presentation.components.MugiIslandLook.base()) else MaterialTheme.colorScheme.background
                val barsScroll = remember {
                    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                        var run = 0f
                        override fun onPreScroll(
                            available: androidx.compose.ui.geometry.Offset,
                            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                        ): androidx.compose.ui.geometry.Offset {
                            // Fenrir: the top bars stay put (hiding/showing them pushed the books
                            // up and down while scrolling).
                            return androidx.compose.ui.geometry.Offset.Zero
                        }
                    }
                }
                // owner Dec 18: on the Library the header (Library title row) shows the same island-lit page as the rest,
                // navy or the Private Library's plum, instead of the plain graphite behind the top bar
                val libTop = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern &&
                    (tabNavigator.current == LibraryTab || tabNavigator.current == NovelsTab)
                val topSecret by eu.kanade.tachiyomi.vault.Vault.secretView.collectAsState()
                val topOpen by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
                // Keep closed: these pages show their closed side, the bar stays
                val closedNow by eu.kanade.tachiyomi.vault.Vault.closedFlow.collectAsState()
                val keepClosed by eu.kanade.tachiyomi.vault.Vault.keepClosed.collectAsState()
                val isShut: (cafe.adriel.voyager.navigator.tab.Tab) -> Boolean = { t ->
                    eu.kanade.tachiyomi.EmbeddedHost.isMugiModern &&
                        eu.kanade.tachiyomi.vault.KeepClosed.closed(keepClosed, !closedNow, eu.kanade.presentation.vault.MugiClosedPages.ofTab(t))
                }
                // owner Dec 30: the regular Library is glass over its book's own colors; the Private Library keeps its red
                // Settings too; nothing of a book shows there while the Library is closed ([mugiPageBackdrop])
                val glassSettings = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && tabNavigator.current == MoreTab && !topOpen
                val glassPage = libTop && !topOpen && !closedNow || glassSettings
                val pluginPage = tabNavigator.current == BrowseTab && !topOpen && eu.kanade.presentation.components.MugiGlass.plugin
                androidx.compose.runtime.SideEffect { eu.kanade.presentation.components.MugiGlass.page = glassPage || pluginPage }
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { eu.kanade.presentation.components.MugiGlass.page = false } }
                Scaffold(
                    modifier = if (glassSettings) Modifier.mugiPageBackdrop() else if (glassPage) Modifier.mugiBackdrop() else if (libTop) Modifier.mugiLibraryGlow(topSecret && topOpen) else Modifier,
                    containerColor = if (libTop || glassSettings) androidx.compose.ui.graphics.Color.Transparent else androidx.compose.material3.MaterialTheme.colorScheme.background,
                    // Watch / Read switch; only drawn when embedded in Nuvio.
                    topBar = {
                        androidx.compose.foundation.layout.Column {
                        // Fenrir: the crown (with the Watch / Read switch) only on the library; the other
                        // pages keep their own plain tops.
                        val onLibrary = tabNavigator.current == LibraryTab || tabNavigator.current == NovelsTab
                        if ((onLibrary && !isShut(tabNavigator.current) && !eu.kanade.presentation.components.MugiPicking.on.value) || !eu.kanade.tachiyomi.EmbeddedHost.isFenrirStyle) {
                            androidx.compose.foundation.layout.Box(Modifier.then(followBar.modifier)) {
                                EmbeddedModeSwitchBar()
                            }
                        }
                        }
                    },
                    // Fenrir: the glass island on every screen size (no side rail on tablets and folds).
                    // Fenrir: no bottomBar slot (it drew a black strip); the glass island floats over the content.
                    contentWindowInsets = WindowInsets(0),
                ) { contentPadding ->
                    Box(
                        modifier = Modifier
                            .padding(contentPadding)
                            .consumeWindowInsets(contentPadding)
                            .nestedScroll(barsScroll)
                            // MugiVerse: the header scrolls away and only comes back at the very top
                            // (only on the Library: elsewhere its hidden height swallowed the start of a scroll)
                            .then(if (eu.kanade.tachiyomi.EmbeddedHost.isMugi && (tabNavigator.current == LibraryTab || tabNavigator.current == NovelsTab)) Modifier.nestedScroll(followBar.connection) else Modifier)
                            // MugiVerse: scrolling here briefly stops the island taking swipes
                            .nestedScroll(eu.kanade.presentation.components.MugiReadScrollGuard.connection),
                    ) {
                        val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
                        val mugiMenu = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                        val bottomNavVisible by produceState(initialValue = true) {
                            showBottomNavEvent.receiveAsFlow().collectLatest { value = it }
                        }
                        val islandVisible = (mugiMenu.value || bottomNavVisible && barsShown) && !eu.kanade.presentation.components.MugiGlass.editing &&
                            eu.kanade.presentation.library.components.FenrirBookFlight.current == null &&
                            // a released wheel preview has the screen to itself until Open chapter / Back
                            eu.kanade.presentation.library.components.MugiWheel.pinned.value == null
                        val islandShown by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (islandVisible) 1f else 0f,
                            animationSpec = androidx.compose.animation.core.tween(260),
                            label = "mugiReadBarShown",
                        )
                        // Fenrir: what's behind the island, so its glass can blur it (like the Watch side).
                        val fenrirHaze = dev.chrisbanes.haze.rememberHazeState()
                        androidx.compose.runtime.DisposableEffect(fenrirHaze) {
                            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) eu.kanade.presentation.components.MugiReadHaze.state.value = fenrirHaze
                            onDispose { if (eu.kanade.presentation.components.MugiReadHaze.state.value === fenrirHaze) eu.kanade.presentation.components.MugiReadHaze.state.value = null }
                        }
                        // Fenrir: every Read page sits on the same dark wood as the library, with gold
                        // headings and gold-edged lines (the pages' own dark backgrounds go see-through).
                        val fenrirWood = false // wood and gold pages were tried; the other pages stay plain
                        val baseScheme = MaterialTheme.colorScheme
                        // Private Library mode (owner Dec 17): every Read page's highlights (tabs, chips,
                        // buttons, scroll bars) turn the private red; regular mode keeps its cyan
                        val privateRed by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
                        // Private Library mode: every Read page stays out of screenshots, recordings and the
                        // recent-apps preview the whole time (one shield, no switching between pages, so no
                        // black flashes and no page slipping through), unless recordings are allowed
                        val allowRec by eu.kanade.tachiyomi.vault.Vault.allowRecording.collectAsState()
                        // one private book opened on its own is kept out of them the same way
                        val privatePass by eu.kanade.tachiyomi.vault.Vault.pass.collectAsState()
                        val shieldOn = (privateRed || privatePass != null) && !allowRec
                        val shieldActivity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
                        androidx.compose.runtime.DisposableEffect(shieldOn) {
                            val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
                            if (shieldOn) shieldActivity?.window?.addFlags(flag) else shieldActivity?.window?.clearFlags(flag)
                            onDispose { if (shieldOn) shieldActivity?.window?.clearFlags(flag) }
                        }
                        val redOn = privateRed && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
                        val woodScheme = remember(baseScheme, fenrirWood, redOn) {
                            if (redOn) {
                                val red = androidx.compose.ui.graphics.Color(0xFFFF797D)
                                val onRed = androidx.compose.ui.graphics.Color(0xFF2A0508)
                                val deep = androidx.compose.ui.graphics.Color(0xFF4A1219)
                                val light = androidx.compose.ui.graphics.Color(0xFFFFD9DC)
                                baseScheme.copy(
                                    primary = red, onPrimary = onRed, secondary = red, onSecondary = onRed,
                                    primaryContainer = deep, onPrimaryContainer = light,
                                    secondaryContainer = deep, onSecondaryContainer = light,
                                    tertiary = red, onTertiary = onRed,
                                )
                            } else if (!fenrirWood) baseScheme else baseScheme.copy(
                                background = androidx.compose.ui.graphics.Color.Transparent,
                                surface = androidx.compose.ui.graphics.Color.Transparent,
                                outline = androidx.compose.ui.graphics.Color(0xFF9A7638),
                                outlineVariant = androidx.compose.ui.graphics.Color(0xFF5C4524),
                            )
                        }
                        val woodBack = if (fenrirWood) eu.kanade.presentation.library.components.fenrirPageWoodModifier() else Modifier
                        MaterialTheme(colorScheme = woodScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            tachiyomi.presentation.core.components.LocalListGroupHeaderColor provides
                                if (fenrirWood) androidx.compose.ui.graphics.Color(0xFFE8B95A) else androidx.compose.ui.graphics.Color.Unspecified,
                        ) {
                        AnimatedContent(
                            // MugiVerse's island doesn't blur: no per-frame blur copy of the whole Read screen
                            // r739 review: the Modern Library dock is frosted glass over the real page (Haze blur)
                            modifier = Modifier.then(woodBack).then(
                                if (mugi && !eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier else Modifier.hazeSource(state = fenrirHaze),
                            ),
                            targetState = tabNavigator.current,
                            transitionSpec = {
                                materialFadeThroughIn(initialScale = 1f, durationMillis = TabFadeDuration) togetherWith
                                    materialFadeThroughOut(durationMillis = TabFadeDuration)
                            },
                            label = "tabContent",
                        ) {
                            tabNavigator.saveableState(key = "currentTab", it) {
                                // MugiVerse: pages end above the island while it shows and get the space back
                                // smoothly as it slides away (same show state and timing as the island)
                                // Library, History and Updates leave room for the island themselves, so they
                                // run right behind it (no dark band); other pages still end above it
                                val behindIsland = mugi && (it == LibraryTab || it == NovelsTab || it == HistoryTab || it == UpdatesTab || it == CalendarTab || (it == MoreTab && glassSettings) || (it == BrowseTab && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern))
                                val islandInset = if (behindIsland) {
                                    // with the wheel on, the Library's bar is taller
                                    val wheelRoom = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) eu.kanade.presentation.components.MugiReadWheelRow.room(it == LibraryTab || it == NovelsTab) else 0.dp
                                    androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ((90.dp + wheelRoom) * islandShown)
                                } else 0.dp
                                val pad = if (behindIsland) {
                                    0.dp
                                } else if (mugi) {
                                    val navInset = androidx.compose.foundation.layout.WindowInsets.navigationBars
                                        .asPaddingValues().calculateBottomPadding()
                                    // the island's own size (lens row 76dp + its 6dp/8dp padding), not the whole bar
                                    // area: that also counted space above the lens and cut pages off ~60dp too early
                                    navInset + (90.dp * islandShown)
                                } else {
                                    0.dp
                                }
                                androidx.compose.runtime.CompositionLocalProvider(eu.kanade.presentation.components.LocalMugiIslandInset provides islandInset) {
                                eu.kanade.presentation.components.MugiToTopHost(
                                    Modifier.fillMaxSize(),
                                    bottom = (if (behindIsland) islandInset else pad) + 14.dp,
                                    inBar = it == BrowseTab && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState().value,
                                ) {
                                    val libGlow = mugi && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && (it == LibraryTab || it == NovelsTab)
                                    if (libGlow) {
                                        // owner design 39362: the Library page lit like the island (red in the Private Library)
                                        val sv by eu.kanade.tachiyomi.vault.Vault.secretView.collectAsState()
                                        val un by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
                                        // drawn once behind the whole screen (header included) by the Scaffold above, so the
                                        // header and the page are one surface with no seam
                                        if (false) Box(Modifier.fillMaxSize().mugiLibraryGlow(sv && un))
                                    } else if (mugi) {
                                        Box(
                                            Modifier.fillMaxSize().background(
                                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                                    // Modern: the same graphite as the pages, so no band shows behind the island
                                                    // (the Library itself: the island's navy, or the red island's plum in the Private Library — owner Dec 18)
                                                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) listOf(eu.kanade.presentation.components.MugiIslandLook.base(), eu.kanade.presentation.components.MugiIslandLook.base())
                                                    else listOf(androidx.compose.ui.graphics.Color(0xFF2A190E), androidx.compose.ui.graphics.Color(0xFF1A0F08)),
                                                ),
                                            ),
                                        )
                                    }
                                    Box(
                                        Modifier.padding(bottom = pad).clipToBounds().then(
                                            if (mugi && !behindIsland) {
                                                // a soft fade where the page meets the island, not a hard cut
                                                Modifier
                                                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                                                    .drawWithContent {
                                                        drawContent()
                                                        val fade = 22.dp.toPx()
                                                        drawRect(
                                                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                                                listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black),
                                                                startY = size.height - fade,
                                                                endY = size.height,
                                                            ),
                                                            topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - fade),
                                                            size = androidx.compose.ui.geometry.Size(size.width, fade),
                                                            blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                                                        )
                                                    }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    ) {
                                        val shut = isShut(it)
                                        if (!shut) it.Content()
                                        // the page draws first, then the closed side lets go of it
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = shut, enter = androidx.compose.animation.EnterTransition.None,
                                            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(420)),
                                        ) { eu.kanade.presentation.vault.MugiClosedTab(it) }
                                    }
                                }
                                }
                            }
                        }
                        }
                        }
                        // Fenrir: "may not work · Install anyway?" for novel plugins whose site is down.
                        eu.kanade.presentation.browse.FenrirInstallCheckDialog()
                        // MugiVerse: the Eternal Lens popover lives in the bar (ClearWaterReadBar).
                        run {
                            AnimatedVisibility(
                                visible = islandVisible,
                                modifier = Modifier.align(Alignment.BottomCenter),
                                enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(260)) { it } +
                                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
                                exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(260)) { it } +
                                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
                            ) {
                                if (mugi) {
                                    MugiNavBar(tabs, mugiMenu.value) { mugiMenu.value = !mugiMenu.value }
                                } else {
                                    FenrirGlassNavBar(tabs, fenrirHaze)
                                }
                            }
                        }
                    }
                }
            }

            val goToNovelsTab = { tabNavigator.current = NovelsTab }

            // MugiVerse: coming back to the Library from Cinema keeps your place (tab, category, sort,
            // scroll); there is no time limit any more. Secret Library still locks by its own timers
            // (Vault.leaveRead / onReadEntered), which never reopen private books by themselves.

            // Reading Assistant panel (opened by MugiReadingAssistant.open: header tile, Reading Atlas "Ask", Cinema hand-off)
            eu.kanade.presentation.more.MugiReadingAssistantHost()

            BackHandler(enabled = tabNavigator.current != NovelsTab, onBack = goToNovelsTab)

            LaunchedEffect(Unit) {
                launch {
                    librarySearchEvent.receiveAsFlow().collectLatest {
                        goToNovelsTab()
                        NovelsTab.search(it)
                    }
                }
                launch {
                    openTabEvent.receiveAsFlow().collectLatest {
                        tabNavigator.current = when (it) {
                            is Tab.Library -> if (it.mangaIdToOpen == null && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) mugiLastLibraryTab else if (isJoined || hideMangaUi) NovelsTab else LibraryTab
                            Tab.Updates -> UpdatesTab
                            Tab.History -> HistoryTab
                            is Tab.Browse -> if (eu.kanade.tachiyomi.mugi.MugiSafety.isKids) {
                                if (isJoined || hideMangaUi) NovelsTab else LibraryTab
                            } else {
                                if (it.toExtensions) {
                                    BrowseTab.showExtension()
                                }
                                BrowseTab
                            }
                            is Tab.More -> MoreTab
                        }

                        if (it is Tab.Library && it.mangaIdToOpen != null) {
                            navigator.push(MangaScreen(it.mangaIdToOpen))
                        }
                        if (it is Tab.More && it.toDownloads) {
                            navigator.push(DownloadQueueScreen())
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun FenrirGlassNavBar(tabs: List<eu.kanade.presentation.util.Tab>, hazeState: dev.chrisbanes.haze.HazeState) {
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars)
                .padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .height(68.dp),
            ) {
                // Fenrir: the same see-through glass as the Watch side's island (blurs what's behind)
                androidx.compose.foundation.layout.Box(Modifier.matchParentSize().clip(shape)) {
                    eu.kanade.presentation.components.glass.GlassBarSurface(hazeState, Modifier.matchParentSize())
                }
                androidx.compose.foundation.layout.Row(
                    Modifier.matchParentSize().padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.fastForEach { GlassNavItem(it) }
                }
            }
        }
    }

    // MugiVerse: Library · Updates · compass · History · Browse · More, gold rim, amber highlight.
    @Composable
    private fun MugiNavBar(tabs: List<eu.kanade.presentation.util.Tab>, menuOpen: Boolean, onCompass: () -> Unit) {
        // Private Library mode (owner, Dec 17): while the Secret Library is open every Read screen wears the red island
        val mugiPrivateMode by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
        val amber = when {
            !eu.kanade.tachiyomi.EmbeddedHost.isMugiModern -> androidx.compose.ui.graphics.Color(0xFFE4BC77)
            mugiPrivateMode -> androidx.compose.ui.graphics.Color(0xFFFF797D)
            else -> eu.kanade.presentation.components.MugiAccent.now
        } // Modern cyan (red in Private Library mode) / Voyage antique gold
        // MugiVerse: More lives in the header (⋯ More next to the bell); the bar keeps four tabs
        val tabNavigator = LocalTabNavigator.current
        val onMore = tabNavigator.current == MoreTab
        androidx.compose.runtime.SideEffect {
            eu.kanade.presentation.components.MugiReadMore.open = { tabNavigator.current = MoreTab }
            eu.kanade.presentation.components.MugiReadMore.selected = onMore
        }
        // MugiVerse Read island: Library · Updates | compass | Browse · Profile. History moved to the
        // Continue Reading "History" link; Profile (person) is the old More, which holds the settings.
        // Kids profiles have no sources, so no Browse tab
        val shown = tabs.filter { it != MoreTab && it != HistoryTab && !(it == BrowseTab && eu.kanade.tachiyomi.mugi.MugiSafety.isKids) } + MoreTab
        // Clear Water island + Eternal Lens: swipe the lens to roll to Watch / Ani-Drama, tap it for the popover
        val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
        val rootNavigator = LocalNavigator.currentOrThrow
        val navScope = rememberCoroutineScope()
        val revealGestureOn by eu.kanade.tachiyomi.vault.Vault.revealGesture.collectAsState()
        val silentOn by eu.kanade.tachiyomi.vault.Vault.silentRevealEnabled.collectAsState()
        val revealedNow by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
        val closedBar by eu.kanade.tachiyomi.vault.Vault.closedFlow.collectAsState()
        // the last private books, after holding Library (the regular side stays where it is)
        eu.kanade.presentation.vault.MugiQuickPrivateSheet()
        eu.kanade.presentation.components.ClearWaterReadBar(
            popoverOpen = menuOpen,
            onPopoverChange = { open -> if (open != menuOpen) onCompass() },
            onSwitch = { m ->
                when (m) {
                    eu.kanade.presentation.components.MugiReadMode.WATCH ->
                        activity?.let { eu.kanade.tachiyomi.vault.Vault.leaveRead(); eu.kanade.tachiyomi.EmbeddedHost.leaveToHost(it) }
                    eu.kanade.presentation.components.MugiReadMode.ANI_DRAMA ->
                        activity?.let { eu.kanade.tachiyomi.vault.Vault.leaveRead(); eu.kanade.tachiyomi.EmbeddedHost.openAniDrama?.invoke(it) }
                    eu.kanade.presentation.components.MugiReadMode.READ -> Unit
                }
            },
            canEnter = { m ->
                when (m) {
                    eu.kanade.presentation.components.MugiReadMode.WATCH -> eu.kanade.tachiyomi.EmbeddedHost.openWatch != null
                    eu.kanade.presentation.components.MugiReadMode.ANI_DRAMA -> eu.kanade.tachiyomi.EmbeddedHost.openAniDrama != null
                    eu.kanade.presentation.components.MugiReadMode.READ -> true
                }
            },
            left = { shown.take(2).fastForEach { GlassNavItem(it, amber, plain = true, enabled = !menuOpen) } },
            right = { shown.drop(2).fastForEach { GlassNavItem(it, amber, plain = true, enabled = !menuOpen) } },
            // Silent Reveal: hold the compass in the Read library (setting in Privacy & Safety)
            // the hold reveals only with Silent Reveal on; while private books show, one hold always hides them
            holdReveal = (tabNavigator.current == LibraryTab || tabNavigator.current == NovelsTab) && !closedBar &&
                eu.kanade.presentation.components.silentHoldAllowed(revealGestureOn, silentOn, revealedNow) && !eu.kanade.tachiyomi.mugi.MugiSafety.isKids,
            onHold = {
                eu.kanade.presentation.components.MugiReveal.toggle(activity, quick = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                    rootNavigator.push(eu.kanade.presentation.vault.PrivateLibraryScreen())
                }
            },
            // (a compass tap no longer opens Reading Atlas: Atlas is hidden; the hold above is unchanged)
            // owner Dec 24: the Library's pages are buttons in the bar now, Library itself included
            pages = if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) null else {
                eu.kanade.presentation.components.MugiReadPages(
                    current = when (tabNavigator.current) {
                        LibraryTab, NovelsTab -> eu.kanade.presentation.components.MugiReadPages.Page.LIBRARY
                        BrowseTab -> eu.kanade.presentation.components.MugiReadPages.Page.HOME
                        MoreTab -> eu.kanade.presentation.components.MugiReadPages.Page.SETTINGS
                        // New, History and Calendar are tabs on one page
                        UpdatesTab, HistoryTab, CalendarTab -> eu.kanade.presentation.components.MugiReadPages.Page.UPDATES
                        else -> null
                    },
                    updates = if (closedBar) 0 else eu.kanade.presentation.library.components.MugiShelves.unseen,
                    home = !eu.kanade.tachiyomi.mugi.MugiSafety.isKids,
                    open = { p ->
                        when (p) {
                            eu.kanade.presentation.components.MugiReadPages.Page.LIBRARY -> tabNavigator.current = mugiLastLibraryTab
                            // on Home already: the first tap goes back to the front of Home, the next one opens search
                            eu.kanade.presentation.components.MugiReadPages.Page.HOME -> if (tabNavigator.current != BrowseTab) tabNavigator.current = BrowseTab else if (!BrowseTab.toFront()) navScope.launch { BrowseTab.onReselect(rootNavigator) }
                            eu.kanade.presentation.components.MugiReadPages.Page.SETTINGS -> tabNavigator.current = MoreTab
                            eu.kanade.presentation.components.MugiReadPages.Page.UPDATES -> tabNavigator.current = UpdatesTab
                            eu.kanade.presentation.components.MugiReadPages.Page.FRIENDS -> activity?.let { eu.kanade.tachiyomi.EmbeddedHost.friendsBook?.invoke(it, "home", "", null, "") }
                        }
                    },
                )
            },
        )
        androidx.compose.runtime.SideEffect {
            if (tabNavigator.current == LibraryTab || tabNavigator.current == NovelsTab) mugiLastLibraryTab = tabNavigator.current as eu.kanade.presentation.util.Tab
        }
    }

    @Composable
    private fun RowScope.GlassNavItem(
        tab: eu.kanade.presentation.util.Tab,
        accent: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFFFF4D57),
        plain: Boolean = false,
        enabled: Boolean = true,
    ) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        val tint = if (selected) accent else if (plain && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) androidx.compose.ui.graphics.Color(0xFFF5F6F8) else if (plain) androidx.compose.ui.graphics.Color(0xFFE0D5C3) else androidx.compose.ui.graphics.Color(0xFFC9C9D2)
        androidx.compose.foundation.layout.Column(
            Modifier
                .weight(1f)
                .height(56.dp)
                .then(
                    if (selected && !plain) {
                        Modifier
                            .drawBehind {
                                drawRoundRect(
                                    androidx.compose.ui.graphics.Brush.radialGradient(
                                        listOf(accent.copy(alpha = 0.32f), androidx.compose.ui.graphics.Color.Transparent),
                                        center = center,
                                        radius = size.maxDimension * 0.62f,
                                    ),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                                )
                            }
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                            .background(accent.copy(alpha = 0.18f))
                            .border(
                                0.8.dp,
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.32f), androidx.compose.ui.graphics.Color.White.copy(alpha = 0.04f)),
                                ),
                                androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                            )
                    } else {
                        Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                    },
                )
                .clickable(enabled = enabled) {
                    if (!selected) {
                        tabNavigator.current = tab
                    } else {
                        scope.launch { tab.onReselect(navigator) }
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides tint) {
                if (plain && tab == MoreTab) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Person, contentDescription = null)
                } else {
                    NavigationIconItem(tab)
                }
            }
            Text(
                text = if (plain && tab == MoreTab) "Profile" else tab.options.title,
                color = tint,
                fontSize = 10.5.sp,
                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun RowScope.NavigationBarItem(tab: eu.kanade.presentation.util.Tab) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        NavigationBarItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = {
                Text(
                    text = tab.options.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = true,
        )
    }

    @Composable
    fun NavigationRailItem(tab: eu.kanade.presentation.util.Tab) {
        val tabNavigator = LocalTabNavigator.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val selected = tabNavigator.current::class == tab::class
        NavigationRailItem(
            selected = selected,
            onClick = {
                if (!selected) {
                    tabNavigator.current = tab
                } else {
                    scope.launch { tab.onReselect(navigator) }
                }
            },
            icon = { NavigationIconItem(tab) },
            label = {
                Text(
                    text = tab.options.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            alwaysShowLabel = true,
        )
    }

    @Composable
    private fun NavigationIconItem(tab: eu.kanade.presentation.util.Tab) {
        BadgedBox(
            badge = {
                when {
                    tab is UpdatesTab -> {
                        val count by produceState(initialValue = 0) {
                            val pref = Injekt.get<LibraryPreferences>()
                            combine(
                                pref.newShowUpdatesCount.changes(),
                                pref.newUpdatesCount.changes(),
                            ) { show, count -> if (show) count else 0 }
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.notification_chapters_generic,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                    BrowseTab::class.isInstance(tab) -> {
                        val count by produceState(initialValue = 0) {
                            Injekt.get<SourcePreferences>().extensionUpdatesCount.changes()
                                .collectLatest { value = it }
                        }
                        if (count > 0) {
                            Badge {
                                val desc = pluralStringResource(
                                    MR.plurals.update_check_notification_ext_updates,
                                    count = count,
                                    count,
                                )
                                Text(
                                    text = count.toString(),
                                    modifier = Modifier.semantics { contentDescription = desc },
                                )
                            }
                        }
                    }
                }
            },
        ) {
            Icon(
                painter = tab.options.icon!!,
                contentDescription = tab.options.title,
            )
        }
    }

    suspend fun search(query: String) {
        librarySearchEvent.send(query)
    }

    suspend fun openTab(tab: Tab) {
        openTabEvent.send(tab)
    }

    suspend fun showBottomNav(show: Boolean) {
        showBottomNavEvent.send(show)
    }

    sealed interface Tab {
        data class Library(val mangaIdToOpen: Long? = null) : Tab
        data object Updates : Tab
        data object History : Tab
        data class Browse(val toExtensions: Boolean = false) : Tab
        data class More(val toDownloads: Boolean) : Tab
    }
}
