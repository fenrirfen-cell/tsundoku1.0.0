package eu.kanade.tachiyomi.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import tachiyomi.presentation.core.components.MugiSwitch as Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.browse.MugiSourceStatusUi
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.browse.rememberMugiSourceStatus
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiMenuLine
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopBar
import eu.kanade.presentation.components.mugiBackdrop
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.components.mugiSwitchThumb
import eu.kanade.presentation.components.mugiSwitchTrack
import eu.kanade.presentation.library.components.MugiRecentSources
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.presentation.library.components.MugiSourceOrder
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.R
import eu.kanade.presentation.browse.MugiGenreShelf
import eu.kanade.presentation.browse.MugiPull
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.MugiShelfRow
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiHomeMix
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiSourceShelves
import eu.kanade.presentation.more.settings.mugiPageBackdrop
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.domain.source.interactor.GetRemoteManga
import tachiyomi.domain.source.model.Pin
import tachiyomi.domain.source.model.Source
import tachiyomi.presentation.core.components.withToTop
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** What Home is showing: the mixed front, one source, or the search field. Kept while the app runs. */
internal object MugiHomeState {
    /** The source whose tab is open; null = the front. */
    val source = mutableStateOf<Long?>(null)
    val searching = mutableStateOf(false)

    /** Back to the front. False when it was there already. */
    fun toFront(): Boolean {
        val was = source.value != null || searching.value
        source.value = null
        searching.value = false
        return was
    }
}

/** Which sources have a row on Home, and whether the rows are popular or new books (kept per profile). */
internal object MugiHomeRows {
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_home"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val off = mutableStateOf(prefs()?.getStringSet("rows_off", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet())
    val latest = mutableStateOf(prefs()?.getBoolean("rows_latest", false) ?: false)

    fun show(id: Long, on: Boolean) {
        off.value = if (on) off.value - id else off.value + id
        prefs()?.edit()?.putStringSet("rows_off", off.value.map { it.toString() }.toSet())?.apply()
    }

    fun setLatest(on: Boolean) {
        latest.value = on
        prefs()?.edit()?.putBoolean("rows_latest", on)?.apply()
    }

    // ---- Together or by source ----

    /**
     * All sources mixed (what new people start with), or a row for each. Someone who already had MugiVerse keeps their
     * rows until they pick; that's decided once and written down.
     */
    /** The Home you make yourself: on for new people; everyone else keeps theirs until they switch. */
    val own = mutableStateOf(startOwn())

    private fun startOwn(): Boolean {
        val p = prefs() ?: return false
        if (p.contains("own")) return p.getBoolean("own", false)
        val new = !p.contains("together") && p.all.keys.none { it == "mix_order" || it == "mix_off" || it == "rows_off" } && justInstalled()
        p.edit().putBoolean("own", new).apply()
        return new
    }

    private fun justInstalled() = runCatching {
        val app = Injekt.get<android.app.Application>()
        app.packageManager.getPackageInfo(app.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }
    }.getOrDefault(false)

    fun setOwn(on: Boolean) {
        own.value = on
        prefs()?.edit()?.putBoolean("own", on)?.apply()
    }

    /** After a backup was put back. [plain]: one from Tsundoku or Mihon, without a Home in it: you start with an empty one. */
    fun restored(plain: Boolean) {
        val p = prefs() ?: return
        if (plain) setOwn(true) else own.value = p.getBoolean("own", false)
        MugiMyRows.reload()
        card.value = readCard()
        off.value = p.getStringSet("rows_off", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        latest.value = p.getBoolean("rows_latest", false)
        together.value = p.getBoolean("together", true)
        aniList.value = p.getBoolean("anilist_tab", true)
        order.value = readOrder(p.getString("mix_order", null))
        hidden.value = readHidden(p.getStringSet("mix_off", emptySet()).orEmpty(), p.getStringSet("mix_on", emptySet()).orEmpty())
    }

    /** What stands on top of Home (owner, Dec 29: you choose). */
    val card = mutableStateOf(readCard())
    private fun readCard() = eu.kanade.presentation.more.stats.MugiHomeCardKind.entries.firstOrNull { it.name == prefs()?.getString("top_card", null) } ?: eu.kanade.presentation.more.stats.MugiHomeCardKind.KEEP

    fun setCard(k: eu.kanade.presentation.more.stats.MugiHomeCardKind) {
        card.value = k
        prefs()?.edit()?.putString("top_card", k.name)?.apply()
    }

    val together = mutableStateOf(startTogether())

    private fun startTogether(): Boolean {
        val p = prefs() ?: return true
        if (p.contains("together")) return p.getBoolean("together", true)
        val new = runCatching {
            val app = Injekt.get<android.app.Application>()
            val info = app.packageManager.getPackageInfo(app.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)
        p.edit().putBoolean("together", new).apply()
        return new
    }

    fun setTogether(on: Boolean) {
        together.value = on
        prefs()?.edit()?.putBoolean("together", on)?.apply()
    }

    /** AniList's tab right after Home, for who wants it. */
    val aniList = mutableStateOf(prefs()?.getBoolean("anilist_tab", true) ?: true)

    fun setAniList(on: Boolean) {
        aniList.value = on
        prefs()?.edit()?.putBoolean("anilist_tab", on)?.apply()
        if (!on && MugiHomeState.source.value == MugiAniList.ID) MugiHomeState.toFront()
    }

    /** The rows of the mixed page in your order, and the ones you turned off. */
    val order = mutableStateOf(readOrder(prefs()?.getString("mix_order", null)))
    val hidden = mutableStateOf(readHidden(prefs()?.getStringSet("mix_off", emptySet()).orEmpty(), prefs()?.getStringSet("mix_on", emptySet()).orEmpty()))

    private val All get() = MugiHomeMix.Kinds + MugiAniList.Kinds

    /** AniList's rows are off until you turn them on (tested). */
    internal fun readHidden(off: Set<String>, on: Set<String>): Set<MugiRowPlan.Kind> =
        MugiHomeMix.Kinds.filter { it.name in off }.toSet() + MugiAniList.Kinds.filter { it.name !in on }

    /** A row that came with a later version goes where it belongs: at the end. */
    internal fun readOrder(saved: String?): List<MugiRowPlan.Kind> {
        val mine = saved?.split(",").orEmpty().mapNotNull { n -> All.firstOrNull { it.name == n } }.distinct()
        return mine + (All - mine.toSet())
    }

    fun move(from: MugiRowPlan.Kind, to: MugiRowPlan.Kind) {
        val all = order.value.toMutableList()
        val at = all.indexOf(to)
        if (at < 0 || !all.remove(from)) return
        all.add(at, from)
        order.value = all
        prefs()?.edit()?.putString("mix_order", all.joinToString(",") { it.name })?.apply()
    }

    fun showRow(kind: MugiRowPlan.Kind, on: Boolean) {
        hidden.value = if (on) hidden.value - kind else hidden.value + kind
        prefs()?.edit()
            ?.putStringSet("mix_off", MugiHomeMix.Kinds.filter { it in hidden.value }.map { it.name }.toSet())
            ?.putStringSet("mix_on", MugiAniList.Kinds.filter { it !in hidden.value }.map { it.name }.toSet())?.apply()
    }

    /** Behind a row's arrow: a list or covers, remembered. */
    fun asList(kind: MugiRowPlan.Kind): Boolean = (kind == MugiRowPlan.Kind.LATEST).let { d -> prefs()?.getBoolean("list_${kind.name}", d) ?: d }
    fun setAsList(kind: MugiRowPlan.Kind, on: Boolean) { prefs()?.edit()?.putBoolean("list_${kind.name}", on)?.apply() }

    /** The sources that get a row: the ones left on, in your order, and never more than [max] at once. */
    fun <T> pick(sources: List<T>, off: Set<Long>, max: Int, id: (T) -> Long): List<T> = sources.filter { id(it) !in off }.take(max)
}

private val Soft = Color(0xFFB4B5BA)
private val White = Color(0xFFF5F6F8)

/**
 * Home (owner, Dec 27): your sources as tabs, no page inside a page. The front has a row of books from each source; a
 * tab is that source's own page, right here. The name on top switches between manga and novels.
 */
@Composable
internal fun MugiReadHome() {
    val nav = LocalNavigator.current
    val hideManga by remember { Injekt.get<BasePreferences>() }.hideMangaUi.collectAsState()
    val novels = MugiRecentSources.novels.value || hideManga
    val installed = mugiInstalledSources(novels)
    @Suppress("UNUSED_VARIABLE") val order by MugiSourceOrder.order
    val mine = run {
        val byName = installed.orEmpty().sortedBy { it.name.lowercase() }
        MugiSourceOrder.all(byName, { Pin.Actual in it.pin }) { it.id }
    }
    LaunchedEffect(installed != null, novels) {
        installed?.let { all -> MugiSourceOrder.keepPinnedFirst(if (novels) "novels" else "manga", all.map { it.id to (Pin.Actual in it.pin) }) }
    }
    var openId by MugiHomeState.source
    // one that doesn't work waits at the end and goes back to its place by itself; your order never changes
    @Suppress("UNUSED_VARIABLE") val health by MugiSourceHealth.results
    @Suppress("UNUSED_VARIABLE") val paused by eu.kanade.presentation.library.components.MugiSourcePause.version
    val broken = MugiSourceHealth.notWorkingIds()
    val sources = eu.kanade.presentation.library.components.MugiSourceOrderRule.brokenLast(mine, openId, broken) { it.id }.let { (a, b) -> a + b }
    RecheckBroken(mine.map { it.id })
    LaunchedEffect(novels, sources.take(2).map { it.id }) {
        // only when it costs nothing, and after the page you're on has had its turn
        val net = runCatching { Injekt.get<android.app.Application>().getSystemService(android.net.ConnectivityManager::class.java) }.getOrNull()
        if (!novels || net == null || net.isActiveNetworkMetered) return@LaunchedEffect
        kotlinx.coroutines.delay(1_200)
        sources.take(2).forEach { s -> eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill.source(s.id)?.let { MugiSourceShelves.load(it) } }
    }
    var searching by MugiHomeState.searching
    var choosing by remember { mutableStateOf(false) }
    var checks by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf(false) }
    val modern = EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value
    val aniListOn by MugiHomeRows.aniList
    val onAniList = aniListOn && openId == MugiAniList.ID
    val open = sources.firstOrNull { it.id == openId }
    // removed, turned off, or on the other side: back to the front
    LaunchedEffect(installed, openId, aniListOn) { if (installed != null && openId != null && open == null && !onAniList) openId = null }

    // files on this phone have no page of their own to mix in
    val mixed = MugiHomeRows.pick(sources.filter { it.id !in broken && it.id != 0L && it.id != tachiyomi.source.local.LocalNovelSource.ID }, MugiHomeRows.off.value, MugiDiscoverBooks.SOURCES) { it.id }
    // in glass the rows you turned off are kept with the page, so they can be turned on again there
    val homeOf = if (!modern) mixed else MugiHomeRows.pick(sources.filter { it.id !in broken && it.id != 0L && it.id != tachiyomi.source.local.LocalNovelSource.ID }, if (MugiHomeRows.own.value || MugiHomeRows.together.value) MugiHomeRows.off.value else emptySet(), MugiDiscoverBooks.SOURCES) { it.id }
    val flip = {
        openId = null
        MugiRecentSources.setNovels(!MugiRecentSources.novels.value)
    }
    // Manga and Novels in the panel: back to the plugin you had open on that side
    val onSide: (Boolean) -> Unit = { to ->
        if (to != novels) {
            val back = MugiHeads.turn(to, openId, MugiAniList.ID)
            MugiRecentSources.setNovels(to)
            openId = back
        }
    }
    val onTab: (Long?) -> Unit = { id ->
        if (id != null && id != MugiAniList.ID) MugiRecentSources.opened(id)
        openId = if (openId == id) null else id
    }
    val menu: @Composable androidx.compose.foundation.layout.ColumnScope.(() -> Unit) -> Unit = { close ->
        MugiMenuRow("Sources", Icons.Outlined.Layers, count = sources.size) { close(); nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
        MugiMenuRow("Extensions", Icons.Outlined.Extension) { close(); nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }
        MugiMenuRow("Migrate", Icons.Outlined.SwapHoriz) { close(); nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.MIGRATE)) }
        MugiMenuLine()
        if (!modern) MugiMenuRow("Edit Home", Icons.Outlined.Tune) { close(); choosing = true }
        // files on this phone have no rows
        else if (open == null || MugiSourceShelves.pages[open.id] != null) MugiMenuRow("Change this page", Icons.Outlined.Tune) { close(); changing = true }
        MugiMenuRow("Check again", Icons.Outlined.Refresh) {
            close()
            MugiDiscoverBooks.again()
            MugiSourceHealth.checkAll(sources.map { it.id })
            checks = true
            // a new version of the app too, like the Library's and Updates' refresh
            runCatching { EmbeddedHost.checkAppUpdate?.invoke { } }
        }
    }

    // one row of tabs for all of these pages: each page drew its own, so a tap on a tab threw the row back to its start
    // and the tab you had just picked was out of sight (owner's video, Dec 29)
    val row = remember(novels) { TabRow() }
    // the name row and the tabs go away while you scroll down (owner, Dec 29)
    val follow = eu.kanade.presentation.browse.rememberMugiFollowTop(openId, novels, searching)
    BackHandler(enabled = searching) { searching = false }
    androidx.compose.runtime.CompositionLocalProvider(eu.kanade.presentation.browse.LocalMugiFollowTop provides follow) {
    val glass = eu.kanade.presentation.components.MugiGlass.plugin
    val glassHome = modern && !searching && open == null && !onAniList
    val glassAni = onAniList && !searching && open == null && !eu.kanade.tachiyomi.vault.Vault.unlocked.value
    Box(
        Modifier.fillMaxSize()
            .then(if (glassHome) Modifier.mugiPageBackdrop() else if (glass) Modifier.mugiBackdrop() else Modifier.mugiIslandPage().then(eu.kanade.presentation.browse.MugiHomeGlow.modifier()))
            .nestedScroll(follow.connection),
    ) {
        if (searching) {
            HomeSearch(novels, "Search AniList".takeIf { onAniList }, onClose = { searching = false }) { q ->
                MugiRecentSearches.add(q)
                searching = false
                if (onAniList) nav?.push(mugiAniListScreen(MugiRowPlan.Kind.AL_SEARCH, novels, q)) else nav?.push(if (novels) NovelGlobalSearchScreen(q) else GlobalSearchScreen(q))
            }
        } else if (open != null) {
            // its own page, with this top in place of a back arrow
            BrowseSourceScreen(open.id, GetRemoteManga.QUERY_POPULAR).Embedded(
                top = { bar ->
                    val status = rememberMugiSourceStatus()(open.id)
                    var details by remember { mutableStateOf(false) }
                    if (LocalMugiGlass.current) Column(follow.modifier) {
                        NameRow {
                            MugiHead(
                                novels, hideManga, onSide, "Search ${open.name}", { if (mugiSearchInGlass()) nav?.push(MugiSearchScreen(open.id, novels)) else bar.search() },
                                line = "${open.name}: ${status.label}".takeIf { trouble(status) }, onLine = { details = true },
                                menu = { close ->
                                    MugiMenuRow("Filter", Icons.Outlined.FilterList) { close(); bar.filter() }
                                    MugiMenuRow("About ${open.name}", Icons.Outlined.Info) { close(); details = true }
                                    MugiMenuLine()
                                    menu(close)
                                },
                            ) { HomeTabs(row, mine, broken, openId, onTab, panel = true) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) } }
                        }
                    } else Column(follow.modifier) {
                        NameRow {
                            MugiTopBar(
                                title = open.name,
                                // the dot already says it works: words only when something is wrong
                                line = status.label.takeIf { trouble(status) },
                                left = MugiTopAction(Icons.Outlined.Search, "Search ${open.name}") { if (mugiSearchInGlass()) nav?.push(MugiSearchScreen(open.id, novels)) else bar.search() },
                                onTitle = { details = true },
                                titleEnd = { Dot(status.color, Modifier.padding(start = 7.dp)) },
                                insets = false, capsule = true,
                                menu = { close ->
                                    MugiMenuRow("Filter", Icons.Outlined.FilterList) { close(); bar.filter() }
                                    MugiMenuLine()
                                    menu(close)
                                },
                            )
                        }
                        HomeTabs(row, mine, broken, openId, onTab) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
                    }
                    if (details) StatusSheet(open, status, bar.website) { details = false }
                },
                onBack = { openId = null },
            )
        } else if (onAniList) {
            BackHandler { openId = null }
            androidx.compose.runtime.DisposableEffect(glassAni) {
                eu.kanade.presentation.components.MugiGlass.plugin = glassAni
                onDispose { eu.kanade.presentation.components.MugiGlass.plugin = false }
            }
            androidx.compose.runtime.CompositionLocalProvider(eu.kanade.presentation.components.LocalMugiGlass provides glassAni) {
            Column(Modifier.fillMaxSize()) {
                if (glassAni) Column(follow.modifier) {
                    NameRow {
                        MugiHead(novels, hideManga, onSide, "Search AniList", { searching = true }, menu = menu) {
                            HomeTabs(row, mine, broken, openId, onTab, panel = true) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
                        }
                    }
                } else Column(follow.modifier) {
                NameRow {
                    MugiTopBar(
                        title = "AniList", line = if (glassAni) null else if (novels) "Find novels" else "Find manga",
                        left = MugiTopAction(Icons.Outlined.Search, "Search AniList") { searching = true }, insets = false, capsule = true, menu = menu,
                    )
                }
                HomeTabs(row, mine, broken, openId, onTab) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
                }
                MugiAniListFront(novels) { nav?.push(it) }
            }
            }
        } else {
            androidx.compose.runtime.DisposableEffect(glassHome) {
                MugiGlass.plugin = glassHome
                onDispose { MugiGlass.plugin = false }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalMugiGlass provides glassHome) {
            Column(Modifier.fillMaxSize()) {
                if (glassHome) Column(follow.modifier) {
                    NameRow {
                        MugiHead(
                            novels, hideManga, onSide, "Search all sources", { if (mugiSearchInGlass()) nav?.push(MugiSearchScreen(null, novels)) else searching = true }, menu = menu,
                            tabs = if (sources.isNotEmpty() || aniListOn) { { HomeTabs(row, mine, broken, null, onTab, panel = true) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) } } } else null,
                        )
                    }
                } else Column(follow.modifier) {
                NameRow {
                    MugiTopBar(
                        title = if (hideManga) "Home" else if (novels) "Novels" else "Manga",
                        left = MugiTopAction(Icons.Outlined.Search, "Search all sources") { if (mugiSearchInGlass()) nav?.push(MugiSearchScreen(null, novels)) else searching = true },
                        line = mixed.size.takeIf { !glassHome && MugiHomeRows.together.value && !MugiHomeRows.own.value && it > 1 }?.let { "From $it sources" },
                        onTitle = flip.takeIf { !hideManga },
                        titleEnd = {
                            if (!hideManga) {
                                Icon(
                                    Icons.Outlined.SwapHoriz, contentDescription = if (novels) "Switch to manga" else "Switch to novels",
                                    tint = if (glassHome) MugiGlass.progress else MugiScreenColors.Accent, modifier = Modifier.padding(start = 6.dp).size(22.dp),
                                )
                            }
                        },
                        insets = false, capsule = glassHome,
                        menu = menu,
                    )
                }
                if (sources.isNotEmpty() || aniListOn) HomeTabs(row, mine, broken, null, onTab) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
                }
                if (glassHome) {
                    MugiGlassHome(homeOf, installed != null, sources.isNotEmpty(), novels, { onTab(it) }) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }
                } else if (MugiHomeRows.own.value && (sources.isNotEmpty() || aniListOn)) {
                    val ids = mixed.map { it.id }
                    MugiPull(refresh = { MugiMyRows.refresh(novels, ids) }) { HomeMine(mixed, novels) { nav?.push(it) } }
                } else if (MugiHomeRows.together.value && mixed.isNotEmpty()) {
                    val ids = mixed.map { it.id }
                    MugiPull(refresh = {
                        MugiDiscoverBooks.fresh()
                        MugiHomeMix.load(ids, novels)
                        if (MugiAniList.kinds(novels).any { it !in MugiHomeRows.hidden.value }) MugiAniList.load(novels, again = true)
                    }) { HomeMix(mixed, novels) { nav?.push(it) } }
                } else MugiPull(refresh = { MugiDiscoverBooks.again(); kotlinx.coroutines.delay(1_500) }) { HomeFront(installed != null, sources, novels, onOpen = { onTab(it) }, onAdd = { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }) {
                    nav?.push(MangaScreen(it, true))
                } }
            }
            }
        }
    }
    }
    // over the page, so it's as you left it when you're done
    if (changing && modern && !searching) {
        val done = { changing = false }
        val src = remember(open?.id) { open?.let { MugiShelfFill.source(it.id) } }
        when {
            open != null -> {
                val page = eu.kanade.presentation.browse.mugiPageOf(open.id)
                val off = MugiRowSetup.of(page).off
                val rows = src?.let { eu.kanade.presentation.browse.mugiSourceRows(it) }.orEmpty()
                MugiSetupEditor(page, rows.map { MugiEditRow(it.name, eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginRows.shown(it.name), it.kind, it.look, it.name !in off, it.books) }, onClose = done)
            }
            onAniList -> {
                val page = mugiAniListPage(novels)
                val off = MugiRowSetup.of(page).off
                MugiSetupEditor(page, mugiAniListRows(novels).map { MugiEditRow(it.kind.name, it.name, it.kind, it.look, it.kind.name !in off, it.books) }, onClose = done)
            }
            else -> MugiHomeEditor(homeOf, novels, { choosing = true }, done)
        }
    }
    if (choosing) EditHome(mine) { choosing = false }
    if (checks) CheckSheet(mine) { checks = false }
}

/** The name row, under the clock. */
@Composable
private fun NameRow(content: @Composable () -> Unit) {
    Column {
        Spacer(Modifier.statusBarsPadding())
        content()
    }
}

@Composable
private fun Dot(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(8.dp).clip(CircleShape).background(color))

/** Every minute while Home is on screen: the broken ones that are due get another try. */
@Composable
private fun RecheckBroken(ids: List<Long>) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(ids, owner) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                MugiSourceHealth.recheckBroken(ids)
                kotlinx.coroutines.delay(60_000)
            }
        }
    }
}

/** Where the row of tabs is, kept while you go from one page to the next. */
private class TabRow {
    val scroll = androidx.compose.foundation.ScrollState(0)
    var full by mutableStateOf(0)
    var home by mutableStateOf(0)
    var view by mutableStateOf(0)

    /** Where the row itself starts: in the panel not at the edge of the screen. */
    var left = 0
    val spots = HashMap<Long, IntRange>()
    val widths = androidx.compose.runtime.mutableStateMapOf<Long, Int>()
}

/**
 * Home first (always in reach, only its house once you scroll), then AniList and your sources in your order; + opens the
 * full list. Hold a tab and drag it anywhere. Tabs that scroll away fade out beside Home.
 */
@Composable
private fun HomeTabs(row: TabRow, sources: List<Source>, broken: Set<Long>, open: Long?, onTab: (Long?) -> Unit, panel: Boolean = false, onAll: () -> Unit) {
    val status = rememberMugiSourceStatus()
    val accent = MugiScreenColors.Accent
    val aniListOn by MugiHomeRows.aniList
    val scroll = row.scroll
    val moved by remember(row) { derivedStateOf { scroll.value > 0 } }
    val byId = remember(sources) { sources.associateBy { it.id } }
    // AniList is a tab like the others: first until you move something before it
    val ids = MugiSourceOrder.all(listOfNotNull(MugiAniList.ID.takeIf { aniListOn }) + sources.map { it.id }, { it == MugiAniList.ID }) { it }
    val (working, waiting) = eu.kanade.presentation.library.components.MugiSourceOrderRule.brokenLast(ids, open, broken) { it }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // the strip always starts after "Home" written out; only the house stays when it's slid away, and tabs pass under it
    // on a phone exactly four show and none is cut off; slide for the next four (owner, Dec 30)
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val fit = screen < 600 && !eu.kanade.tachiyomi.vault.Vault.unlocked.value
    // in the panel: circles, or names without a shape around each
    val round = panel && MugiHeads.look.value == MugiHeadLook.ROUND
    val gapDp = if (fit) if (panel) 2.dp else 5.dp else 8.dp
    val between = with(density) { gapDp.roundToPx() }
    // inside the panel the row starts closer to its edge
    val side = with(density) { 12.dp.roundToPx() }
    val across = if (row.view > 0) row.view else with(density) { (screen - if (panel) 24 else 0).dp.roundToPx() }
    // five circles as wide as each other, Home among them; on a wide screen as many as there's room for
    val cell = if (!round) 0 else if (fit) (across - side * 2 - between * 4) / 5 else with(density) { 76.dp.roundToPx() }
    val house = if (round) side + cell else with(density) { (12 + 36).dp.roundToPx() }
    val holding = remember { mutableStateOf(false) }
    val room = across - house - between - side
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val font = androidx.compose.material3.LocalTextStyle.current
    val names = (working + waiting).map { if (it == MugiAniList.ID) "AniList" else byId[it]?.name.orEmpty() }
    val short = remember(names) { mugiShortNames(names) }
    val sizes = if (!fit) emptyList() else if (round) List(names.size + 1) { cell } else remember(names, room, density) {
        val more = with(density) { (15 + 4 + 14).dp.roundToPx() }
        val each = names.map { measure.measure(it, font.merge(TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)), maxLines = 1).size.width + more + 1 }
        MugiTabRule.fit(each + with(density) { 36.dp.roundToPx() }, room, between)
    }
    val wide = remember(sizes, working, waiting) { (working + waiting).withIndex().associate { (i, id) -> id to (sizes.getOrNull(i) ?: 0) } }
    val leaves = if (fit) List((sizes.size + MugiTabRule.AtOnce - 1) / MugiTabRule.AtOnce) { it * (room + between) } else null
    // the open one is always in view
    val spots = row.spots
    // (once for each you open: after that the row stays where you slide it)
    var brought by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(open, sources.size) {
        if (open == null) brought = null
        if (open == null || brought == open) return@LaunchedEffect
        val at = spots[open] ?: return@LaunchedEffect
        brought = open
        if (fit) {
            val n = (working + waiting).indexOf(open)
            leaves?.getOrNull(n / MugiTabRule.AtOnce)?.takeIf { n >= 0 && it != scroll.value }?.let { scroll.animateScrollTo(it) }
            return@LaunchedEffect
        }
        // only as far as it takes to see all of it
        if (at.first < scroll.value + row.home + between) {
            scroll.animateScrollTo((at.first - row.home - between).coerceAtLeast(0))
        } else if (at.last > scroll.value + row.view) {
            scroll.animateScrollTo(at.last - row.view + between)
        }
    }
    @Composable
    fun Tab(id: Long, held: Boolean) {
        val on = id == open
        val s = byId[id]
        val where = Modifier.onGloballyPositioned { c -> spots[id] = (c.positionInRoot().x.toInt() - row.left + scroll.value).let { it..it + c.size.width } }
        if (round) {
            val ui = if (s == null) null else status(id)
            RoundTab(on, held, s?.name.orEmpty().ifEmpty { "AniList" } + if (ui != null && trouble(ui)) ", ${ui.label}" else "", short.getOrElse((working + waiting).indexOf(id)) { "" }, cell, { onTab(id) }, where) {
                if (s == null) Icon(painterResource(R.drawable.brand_anilist), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(23.dp).clip(RoundedCornerShape(6.dp)))
                else Box {
                    Box(Modifier.size(23.dp).clip(RoundedCornerShape(6.dp))) { SourceIcon(source = s, modifier = Modifier.fillMaxSize()) }
                    if (ui != null && trouble(ui)) Dot(ui.color, Modifier.align(Alignment.BottomEnd))
                }
            }
            return
        }
        if (s == null) {
            HomeTab(on, accent, "AniList", { onTab(id) }, held = held, modifier = where, wide = wide[id].takeIf { fit }, flat = panel) {
                Icon(painterResource(R.drawable.brand_anilist), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(if (fit) 15.dp else 18.dp).clip(RoundedCornerShape(if (fit) 4.dp else 5.dp)))
                TabWord("AniList", on, accent, Modifier.padding(start = if (fit) 4.dp else 7.dp), fit)
            }
            return
        }
        val ui = status(id)
        HomeTab(on, accent, s.name + if (trouble(ui)) ", ${ui.label}" else "", { onTab(id) }, held = held, modifier = where, wide = wide[id].takeIf { fit }, flat = panel) {
            Box {
                Box(Modifier.size(if (fit) 15.dp else 18.dp).clip(RoundedCornerShape(5.dp))) { SourceIcon(source = s, modifier = Modifier.fillMaxSize()) }
                // only when there's something to know; a working source needs no dot
                if (trouble(ui)) Dot(ui.color, Modifier.align(Alignment.BottomEnd))
            }
            TabWord(s.name, on, accent, if (fit) Modifier.padding(start = 4.dp) else Modifier.padding(start = 7.dp).widthIn(max = 150.dp), fit)
        }
    }
    Box(Modifier.fillMaxWidth().onSizeChanged { row.view = it.width }.onGloballyPositioned { row.left = it.positionInRoot().x.toInt() }) {
        // tabs fade out before the house instead of going under a dark patch, so the light behind the top stays whole
        val fade = if (fit) between.toFloat() else with(density) { 12.dp.toPx() }
        Row(
            Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // the next four wait out of sight, not with a sliver at the edge
                    if (fit) drawRect(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - side - 1f, endX = size.width - side + between),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                    if (scroll.value > 0) {
                        drawRect(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = row.home.toFloat(), endX = row.home + fade),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    }
                }.horizontalScroll(scroll, enabled = !holding.value),
            horizontalArrangement = Arrangement.spacedBy(gapDp), verticalAlignment = Alignment.CenterVertically) {
            val before = if (fit) house else row.full
            Spacer(Modifier.width(with(density) { before.toDp() }))
            MugiTabStrip(
                working, scroll, start = before + between, from = { (if (fit) house else row.home) + between }, view = { row.view },
                onMoved = { MugiSourceOrder.set(MugiTabRule.merge(ids, it)) }, widths = row.widths, open = open, gapDp = gapDp, pages = leaves, holding = holding,
            ) { id, held -> Tab(id, held) }
            if (waiting.isNotEmpty()) {
                if (!fit) Box(Modifier.size(1.dp, 20.dp).background(Color(0x40FFFFFF)))
                waiting.forEach { id -> androidx.compose.runtime.key(id) { Box(Modifier.graphicsLayer { alpha = 0.55f }) { Tab(id, false) } } }
            }
            if (round) RoundTab(false, false, "All sources", "All", cell, onAll) { Icon(Icons.Outlined.Add, contentDescription = null, tint = tabInk(), modifier = Modifier.size(20.dp)) }
            else HomeTab(false, accent, "All sources", onAll, wide = sizes.lastOrNull().takeIf { fit }, flat = panel) { Icon(Icons.Outlined.Add, contentDescription = null, tint = tabInk(), modifier = Modifier.size(18.dp)) }
            // the last page is as long as the others, so it stops at its own first tab
            val last = sizes.chunked(MugiTabRule.AtOnce).lastOrNull().orEmpty()
            val left = room - last.sum() - between * (last.size - 1).coerceAtLeast(0) + side - between
            Spacer(Modifier.width(if (fit) with(density) { left.coerceAtLeast(0).toDp() } else 4.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.onSizeChanged { row.home = it.width; row.full = maxOf(row.full, it.width) }.padding(start = 12.dp)) {
                if (round) RoundTab(open == null, false, "Home", "Home", cell, { onTab(null) }) { Icon(Icons.Filled.Home, contentDescription = null, tint = tabInk(), modifier = Modifier.size(21.dp)) }
                else HomeTab(open == null, accent, "Home", { onTab(null) }, wide = with(density) { 36.dp.roundToPx() }.takeIf { fit }, flat = panel) {
                    Icon(Icons.Filled.Home, contentDescription = null, tint = if (open == null && !LocalMugiGlass.current) accent else tabInk(), modifier = Modifier.size(17.dp))
                    if (!fit) androidx.compose.animation.AnimatedVisibility(
                        !moved, enter = androidx.compose.animation.expandHorizontally() + androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.shrinkHorizontally() + androidx.compose.animation.fadeOut(),
                    ) { TabWord("Home", open == null, accent, Modifier.padding(start = 7.dp)) }
                }
            }
        }
    }
}

/** A check while it's going: each source moves to its place the moment it answers. Closing it doesn't stop the check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckSheet(sources: List<Source>, onDismiss: () -> Unit) {
    val status = rememberMugiSourceStatus()
    val progress by MugiSourceHealth.progress
    val outage by MugiSourceHealth.lastRunWasOutage
    val inFlight by MugiSourceHealth.inFlight
    val groups = sources.groupBy { s ->
        when {
            s.id in inFlight -> 3
            MugiSourceHealth.notWorking(s.id) -> 0
            status(s.id).kind == MugiSourceStatusUi.Kind.LOGIN -> 1
            else -> 2
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MugiIslandLook.Sheet, contentColor = White,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (progress.running) "Checking sources" else if (outage) "No internet" else "Checked", fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (progress.running) Text("${progress.done} of ${progress.total}", color = Soft, fontSize = 14.sp)
        }
        if (!progress.running && outage) Text("Nothing was changed. Try again when you're online.", color = Soft, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        val part by animateFloatAsState(if (progress.running && progress.total > 0) progress.done / progress.total.toFloat() else 1f, label = "checked")
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 4.dp).clip(CircleShape).background(Color(0x1AFFFFFF))) {
            Box(Modifier.fillMaxWidth(part).size(width = androidx.compose.ui.unit.Dp.Infinity, height = 4.dp).clip(CircleShape).background(MugiScreenColors.Accent))
        }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 26.dp)) {
            listOf(0 to "Not working", 1 to "Needs you", 2 to "Working", 3 to "Still checking").forEach { (n, name) ->
                val some = groups[n].orEmpty()
                if (some.isEmpty()) return@forEach
                item(key = name) { Text(name, color = Soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp).animateItem()) }
                items(some, key = { it.id }) { s ->
                    val ui = status(s.id)
                    Row(Modifier.fillMaxWidth().animateItem().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))) { SourceIcon(source = s, modifier = Modifier.fillMaxSize()) }
                        Text(s.name, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                        Dot(ui.color)
                        Text(ui.label, color = Soft, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
                    }
                }
            }
        }
    }
}

private fun trouble(ui: MugiSourceStatusUi.Ui) = ui.kind == MugiSourceStatusUi.Kind.OFFLINE || ui.kind == MugiSourceStatusUi.Kind.AUTO_DISABLED ||
    ui.kind == MugiSourceStatusUi.Kind.LOGIN || ui.kind == MugiSourceStatusUi.Kind.TEMPORARY

@Composable
private fun tabInk() = if (LocalMugiGlass.current) MugiGlass.ink else White

@Composable
private fun TabWord(text: String, on: Boolean, accent: Color, modifier: Modifier, small: Boolean = false) =
    Text(text, color = if (LocalMugiGlass.current) MugiGlass.ink else if (on) accent else White, fontSize = if (small) 12.sp else 13.5.sp, fontWeight = if (small) FontWeight.Bold else FontWeight.SemiBold, letterSpacing = if (small) 0.sp else androidx.compose.ui.unit.TextUnit.Unspecified, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** One circle of the round row, as wide as the others. */
@Composable
private fun RoundTab(on: Boolean, held: Boolean, label: String, name: String, wide: Int, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val lift by animateFloatAsState(if (held) 1f else 0f, label = "tabLift")
    Box(
        modifier.width(with(androidx.compose.ui.platform.LocalDensity.current) { wide.toDp() })
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClickLabel = label, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label; selected = on }
            .graphicsLayer { scaleX = 1f + 0.06f * lift; scaleY = 1f + 0.06f * lift; translationY = -4.dp.toPx() * lift },
        contentAlignment = Alignment.TopCenter,
    ) { MugiRoundTab(on, held, name, icon) }
}

@Composable
private fun HomeTab(
    on: Boolean, accent: Color, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, held: Boolean = false, wide: Int? = null, flat: Boolean = false,
    content: @Composable () -> Unit,
) {
    val glass = LocalMugiGlass.current
    val shape = RoundedCornerShape(50)
    val lift by animateFloatAsState(if (held) 1f else 0f, label = "tabLift")
    // looks small, but the whole height can be touched
    Box(
        modifier.heightIn(min = 48.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label; selected = on }
            .graphicsLayer { scaleX = 1f + 0.06f * lift; scaleY = 1f + 0.06f * lift; translationY = -4.dp.toPx() * lift },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = if (wide != null) 36.dp else 34.dp).then(if (wide != null) Modifier.width(with(androidx.compose.ui.platform.LocalDensity.current) { wide.toDp() }) else Modifier)
                .then(if (flat) Modifier.mugiFlatTab(on, held) else if (glass) Modifier.mugiGlass(shape, on || held) else Modifier.mugiPick(on, shape, accent, if (held) Color(0xFF2C2D33) else MugiIslandLook.Chip))
                .then(if (glass) Modifier else if (held) Modifier.border(2.dp, White, shape) else if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, shape))
                .padding(horizontal = if (wide != null) 6.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) { content() }
    }
}

/** The front of Home with all sources together: the same book never shows twice, and each book says where it's from. */
@Composable
private fun HomeMix(sources: List<Source>, novels: Boolean, push: (cafe.adriel.voyager.core.screen.Screen) -> Unit) {
    val ids = sources.map { it.id }
    LaunchedEffect(ids, novels, MugiDiscoverBooks.round.intValue) { MugiHomeMix.load(ids, novels) }
    LaunchedEffect(ids) { if (ids.isNotEmpty()) MugiSourceHealth.refreshStaleIfDue(ids) }
    val mix = MugiHomeMix.mix(novels)
    val order by MugiHomeRows.order
    val hidden by MugiHomeRows.hidden
    val genres = mix?.genres.orEmpty()
    var picked by remember(novels) { mutableStateOf<String?>(null) }
    val byId = remember(sources) { sources.associateBy { it.id } }
    val aniKinds = MugiAniList.kinds(novels).filter { it !in hidden }
    LaunchedEffect(aniKinds.isNotEmpty(), novels, MugiDiscoverBooks.round.intValue) { if (aniKinds.isNotEmpty()) MugiAniList.load(novels) }
    val onAniList = rememberMugiAniListTap(push)
    val actions = remember(byId) { MugiShelfActions(onOpen = { if (it.source == MugiAniList.ID) onAniList(it) else eu.kanade.presentation.library.components.MugiDropUi.open(it) { push(MangaScreen(it.id, true)) } }, sourceOf = { byId[it] }) }
    fun all(shelf: MugiShelf, genre: String?, from: List<Long>) {
        val screen = MugiShelfScreen(genre ?: shelf.name, if (from.size == 1) byId[from[0]]?.name.orEmpty() else "From ${from.size} sources", shelf.kind.name, from, genre, novels)
        MugiShelfPage.open(screen, if (genre == null) shelf.books.orEmpty() else emptyList())
        push(screen)
    }
    eu.kanade.presentation.browse.MugiHomeGlow.Of(order.filter { it !in hidden }.firstNotNullOfOrNull { k -> (if (k in aniKinds) MugiAniList.shelf(k, novels) else mix?.shelves?.firstOrNull { it.kind == k })?.books?.ifEmpty { null } })
    LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState().withToTop(), contentPadding = PaddingValues(bottom = 130.dp)) {
        if (MugiHomeRows.card.value != eu.kanade.presentation.more.stats.MugiHomeCardKind.OFF) item(key = "card") { HomeCard(novels, push) }
        if (mix == null) {
            items(listOf(MugiRowPlan.Kind.POPULAR, MugiRowPlan.Kind.NEW).filter { it !in hidden }, key = { it.name }) { k ->
                MugiShelfRow(MugiShelf(MugiHomeMix.name(k), k, MugiHomeMix.look(k), null, false), novels, actions) {}
            }
        } else if (mix.shelves.isEmpty() && aniKinds.isEmpty()) {
            item(key = "none") { HomeNote("Nothing loaded", "Your sources didn't answer. Check your internet and try again.", "Try again") { MugiDiscoverBooks.again() } }
        } else if (order.all { it in hidden }) {
            item(key = "off") { HomeNote("Every row is turned off", "Turn one back on, or pick a source above.", "Show all rows") { MugiHomeMix.Kinds.forEach { MugiHomeRows.showRow(it, true) } } }
        } else {
            items(order.filter { it !in hidden }.mapNotNull { k -> if (k in aniKinds) MugiAniList.shelf(k, novels) else mix.shelves.firstOrNull { it.kind == k } }, key = { it.kind.name }, contentType = { it.look }) { shelf ->
                if (shelf.kind == MugiRowPlan.Kind.GENRES) {
                    val at = genres.firstOrNull { it.first == picked } ?: genres.firstOrNull()
                    if (at != null) {
                        MugiGenreShelf(shelf.name, genres.map { it.first }, at.first, { at.second }, novels, actions, { picked = it }) { all(shelf, at.first, at.second) }
                    }
                } else {
                    MugiShelfRow(shelf, novels, actions) { if (MugiAniList.isMine(shelf.kind)) openMugiAniListRow(shelf.kind, novels, push) else all(shelf, null, ids) }
                }
            }
        }
    }
}

/** The front of Home: a row of books from each source you left on. */
@Composable
private fun HomeFront(ready: Boolean, sources: List<Source>, novels: Boolean, onOpen: (Long) -> Unit, onAdd: () -> Unit, onBook: (Long) -> Unit) {
    val latest by MugiHomeRows.latest
    val off by MugiHomeRows.off
    val asked = MugiHomeRows.pick(sources.filter { !latest || it.supportsLatest }, off, MugiDiscoverBooks.SOURCES) { it.id }
    val ids = asked.map { it.id }
    LaunchedEffect(ids, latest, MugiDiscoverBooks.round.intValue) { MugiDiscoverBooks.load(ids, latest) }
    LaunchedEffect(ids) { if (ids.isNotEmpty()) MugiSourceHealth.refreshStaleIfDue(ids) }
    val nav = LocalNavigator.current
    LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState().withToTop(), contentPadding = PaddingValues(bottom = 130.dp)) {
        if (MugiHomeRows.card.value != eu.kanade.presentation.more.stats.MugiHomeCardKind.OFF) item(key = "card") { HomeCard(novels) { nav?.push(it) } }
        when {
            !ready -> Unit
            sources.isEmpty() -> item(key = "none") {
                HomeNote("No ${if (novels) "novel" else "manga"} sources yet", "Add one and its books show up here.", "Add sources", onAdd)
            }
            asked.isEmpty() -> item(key = "off") {
                if (latest && sources.any { it.id !in off }) {
                    HomeNote("No new-books list", "None of these sources have one. Popular works on all of them.", "Show popular") { MugiHomeRows.setLatest(false) }
                } else {
                    HomeNote("Every row is turned off", "Pick a source above, or turn its row back on.", "Show all rows") { sources.forEach { MugiHomeRows.show(it.id, true) } }
                }
            }
        }
        items(asked, key = { "b-${it.id}" }) { s ->
            MugiDiscoverBookRow(s, MugiDiscoverBooks.rows[MugiDiscoverBooks.key(s.id, latest)], onAll = { onOpen(s.id) }, onBook = onBook)
        }
    }
}

/** The card you chose for the top of Home. */
@Composable
internal fun HomeCard(novels: Boolean, push: (cafe.adriel.voyager.core.screen.Screen) -> Unit) =
    eu.kanade.presentation.more.stats.MugiHomeCard(MugiHomeRows.card.value, novels) { push(eu.kanade.tachiyomi.ui.stats.StatsScreen()) }

@Composable
internal fun HomeNote(title: String, text: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val glass = LocalMugiGlass.current
        Text(title, color = if (glass) MugiGlass.ink else White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(text, color = if (glass) MugiGlass.soft else Soft, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
        Box(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (glass) MugiGlass.main else eu.kanade.presentation.components.mugiMain(MugiScreenColors.Accent))
                .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 26.dp),
            contentAlignment = Alignment.Center,
        ) { Text(action, color = if (glass) MugiGlass.onMain else Color(0xFF17171A), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Search over Home: type, or tap one of your last searches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeSearch(novels: Boolean, hint: String?, onClose: () -> Unit, onSearch: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val go = { q: String -> q.trim().takeIf { it.isNotEmpty() }?.let(onSearch) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back", onClick = onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = White)
            }
            Spacer(Modifier.width(4.dp))
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, CircleShape).padding(start = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(hint ?: if (novels) "Search novels" else "Search manga", color = Soft, fontSize = 16.sp)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = White, fontSize = 16.sp), cursorBrush = SolidColor(MugiScreenColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { go(query) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(enabled = query.isNotEmpty(), onClickLabel = "Clear") { query = "" }, contentAlignment = Alignment.Center,
                ) { if (query.isNotEmpty()) Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = Soft, modifier = Modifier.size(20.dp)) }
            }
        }
        val recent = MugiRecentSearches.list.value
        // what you searched for says what you read
        if (recent.isNotEmpty() && !eu.kanade.tachiyomi.vault.Vault.hidesLibraryMarks()) {
            eu.kanade.presentation.components.MugiPart("Recent searches") { eu.kanade.presentation.components.MugiWordButton("Clear all") { MugiRecentSearches.clear() } }
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { q ->
                    Row(
                        Modifier.heightIn(min = 44.dp).clip(CircleShape).background(MugiIslandLook.Surface).clickable { go(q) }.padding(start = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(q, color = White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Remove $q") { MugiRecentSearches.remove(q) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove", tint = Soft, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The source's status in plain words, with the two things you'd do about it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusSheet(source: Source, ui: MugiSourceStatusUi.Ui, onWebsite: (() -> Unit)?, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MugiIslandLook.Sheet, contentColor = White) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(ui.color)
                Text(ui.label, color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
            }
            Text(ui.detail, color = Soft, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
            ui.advice?.let { Text(it, color = White, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.size(12.dp))
            SheetRow(Icons.Outlined.Refresh, "Check again") { MugiSourceHealth.checkAll(listOf(source.id)); onDismiss() }
            if (onWebsite != null) SheetRow(Icons.Outlined.Public, "Open website") { onDismiss(); onWebsite() }
        }
    }
}

@Composable
private fun SheetRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = White, modifier = Modifier.size(22.dp))
        Text(text, color = White, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp))
    }
}

/** Your Home: all sources together or a row for each, which rows, and in which order (owner-approved picture, Dec 28). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditHome(sources: List<Source>, onDismiss: () -> Unit) {
    val accent = MugiScreenColors.Accent
    val off by MugiHomeRows.off
    val latest by MugiHomeRows.latest
    val together by MugiHomeRows.together
    val own by MugiHomeRows.own
    val order by MugiHomeRows.order
    val hidden by MugiHomeRows.hidden
    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val f = from.key
        val t = to.key
        if (f is Long && t is Long) {
            MugiSourceOrder.moveTo(sources.map { it.id }, f, t)
        } else {
            val a = order.firstOrNull { "k-${it.name}" == f }
            val b = order.firstOrNull { "k-${it.name}" == t }
            if (a != null && b != null) MugiHomeRows.move(a, b)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = White,
    ) {
        Text("Your Home", fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeKind("Together", "All mixed", listOf(0xFF8B5CF6, 0xFF38A3C5, 0xFFDDA440, 0xFF4CB074), together && !own, accent, Modifier.weight(1f)) { MugiHomeRows.setOwn(false); MugiHomeRows.setTogether(true) }
            HomeKind("By source", "A row each", List(4) { 0xFF5C6070 }, !together && !own, accent, Modifier.weight(1f)) { MugiHomeRows.setOwn(false); MugiHomeRows.setTogether(false) }
            HomeKind("Your own", "You pick", listOf(0xFFFF5C63, 0xFF5C6070, 0xFF5C6070, 0xFF5C6070), own, accent, Modifier.weight(1f)) { MugiHomeRows.setOwn(true) }
        }
        if (!together && !own) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Popular" to false, "Latest" to true).forEach { (word, value) ->
                    val on = latest == value
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp).mugiPick(on, CircleShape, accent, Color(0x14FFFFFF)).clickable(role = Role.RadioButton) { MugiHomeRows.setLatest(value) }
                            .semantics { selected = on },
                        contentAlignment = Alignment.Center,
                    ) { Text(word, color = if (on) accent else White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            EditRow("AniList tab", "Finds books. No sign-in", MugiHomeRows.aniList.value, null) { MugiHomeRows.setAniList(it) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            EditRow("Marks on covers", "Reading, Caught up, Finished and more", eu.kanade.tachiyomi.data.library.MugiCoverMarks.on, null, Icons.Outlined.Bookmarks) { eu.kanade.tachiyomi.data.library.MugiCoverMarks.turn(it) }
        }
        Text("On top of Home", color = Soft, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            eu.kanade.presentation.more.stats.MugiHomeCardKind.entries.forEach { k ->
                HomeKind(
                    k.word, k.line,
                    when (k) {
                        eu.kanade.presentation.more.stats.MugiHomeCardKind.KEEP -> listOf(0xFF6A4C93, 0xFFF5F6F8)
                        eu.kanade.presentation.more.stats.MugiHomeCardKind.WEEK -> listOf(0xFF2F8F9D, 0xFFD1604D, 0xFF3F8F63)
                        else -> listOf(0xFF3A3B41)
                    },
                    MugiHomeRows.card.value == k, accent, Modifier.weight(1f),
                ) { MugiHomeRows.setCard(k) }
            }
        }
        // in glass the rows are changed with Change this page
        val here = EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value
        if (!here) Text(if (own) "Add rows on Home. Hold a row's name to move or remove it" else "Rows. Drag to move", color = Soft, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        if (!here) LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (own) {
                // nothing to list: the rows are changed on Home itself
            } else if (together) {
                items(order, key = { "k-${it.name}" }) { k ->
                    ReorderableItem(reorder, key = "k-${k.name}") {
                        EditRow(MugiHomeMix.name(k), when (MugiHomeMix.look(k)) {
                            MugiRowPlan.Look.BIG -> "Big cards"
                            MugiRowPlan.Look.LIST -> "List"
                            MugiRowPlan.Look.GENRES -> "Buttons and covers"
                            else -> "Covers"
                        }.let { if (MugiAniList.isMine(k)) "AniList · $it" else it }, k !in hidden, Modifier.draggableHandle()) { MugiHomeRows.showRow(k, it) }
                    }
                }
            } else {
                items(sources, key = { it.id }) { s ->
                    ReorderableItem(reorder, key = s.id) {
                        EditRow(s.name, null, s.id !in off, Modifier.draggableHandle()) { MugiHomeRows.show(s.id, it) }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 20.dp).heightIn(min = 52.dp).clip(CircleShape)
                .background(eu.kanade.presentation.components.mugiMain(accent)).clickable(role = Role.Button, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Text("Done", color = Color(0xFF17171A), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun HomeKind(name: String, line: String, colors: List<Long>, on: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape).background(if (on) accent.copy(alpha = 0.10f) else Color(0x0FFFFFFF)).border(if (on) 1.5.dp else 1.dp, if (on) accent else MugiIslandLook.Rim, shape)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            colors.forEach { Box(Modifier.size(width = 21.dp, height = 30.dp).clip(RoundedCornerShape(5.dp)).background(Color(it))) }
        }
        Text(name, color = if (on) accent else White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp))
        Text(line, color = Soft, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EditRow(name: String, line: String?, on: Boolean, handle: Modifier?, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onSwitch: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF26272B)).padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box((handle ?: Modifier).size(48.dp), contentAlignment = Alignment.Center) {
            if (handle != null) {
                Icon(Icons.Outlined.DragHandle, contentDescription = "Drag to move $name", tint = Soft)
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = White, modifier = Modifier.size(23.dp))
            } else {
                Icon(painterResource(R.drawable.brand_anilist), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)))
            }
        }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(name, color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, color = Soft, fontSize = 12.5.sp)
        }
        Switch(
            checked = on, onCheckedChange = onSwitch,
            // one that's off can be seen too
            colors = SwitchDefaults.colors(
                checkedTrackColor = mugiSwitchTrack(MugiScreenColors.Accent), checkedThumbColor = mugiSwitchThumb(Color.White),
                uncheckedTrackColor = Color(0x1FFFFFFF), uncheckedThumbColor = Color(0xFFB4B5BA), uncheckedBorderColor = Color(0x4DFFFFFF),
            ),
        )
    }
}
