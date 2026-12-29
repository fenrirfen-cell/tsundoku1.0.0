package eu.kanade.tachiyomi.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Extension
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
import eu.kanade.presentation.components.FenrirBars
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiMenuLine
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopBar
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.components.mugiSwitchThumb
import eu.kanade.presentation.components.mugiSwitchTrack
import eu.kanade.presentation.library.components.MugiRecentSources
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.presentation.library.components.MugiSourceOrder
import eu.kanade.tachiyomi.EmbeddedHost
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
    val sources = run {
        val byName = installed.orEmpty().sortedBy { it.name.lowercase() }
        MugiSourceOrder.all(byName, { Pin.Actual in it.pin }) { it.id }
    }
    LaunchedEffect(installed != null, novels) {
        installed?.let { all -> MugiSourceOrder.keepPinnedFirst(if (novels) "novels" else "manga", all.map { it.id to (Pin.Actual in it.pin) }) }
    }
    var openId by MugiHomeState.source
    var searching by MugiHomeState.searching
    var choosing by remember { mutableStateOf(false) }
    val open = sources.firstOrNull { it.id == openId }
    // removed, turned off, or on the other side: back to the front
    LaunchedEffect(installed, openId) { if (installed != null && openId != null && open == null) openId = null }

    val flip = {
        openId = null
        MugiRecentSources.setNovels(!MugiRecentSources.novels.value)
    }
    val onTab: (Long?) -> Unit = { id ->
        if (id != null) MugiRecentSources.opened(id)
        openId = if (openId == id) null else id
    }
    val menu: @Composable androidx.compose.foundation.layout.ColumnScope.(() -> Unit) -> Unit = { close ->
        MugiMenuRow("Sources", Icons.Outlined.Layers, count = sources.size) { close(); nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
        MugiMenuRow("Extensions", Icons.Outlined.Extension) { close(); nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }
        MugiMenuRow("Migrate", Icons.Outlined.SwapHoriz) { close(); nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.MIGRATE)) }
        MugiMenuLine()
        MugiMenuRow("Choose rows", Icons.Outlined.Tune) { close(); choosing = true }
        MugiMenuRow("Check again", Icons.Outlined.Refresh) {
            close()
            MugiDiscoverBooks.again()
            MugiSourceHealth.checkAll(sources.map { it.id })
            // a new version of the app too, like the Library's and Updates' refresh
            runCatching { EmbeddedHost.checkAppUpdate?.invoke { } }
        }
    }

    BackHandler(enabled = searching) { searching = false }
    Box(Modifier.fillMaxSize().mugiIslandPage()) {
        if (searching) {
            HomeSearch(novels, onClose = { searching = false }) { q ->
                MugiRecentSearches.add(q)
                searching = false
                nav?.push(if (novels) NovelGlobalSearchScreen(q) else GlobalSearchScreen(q))
            }
        } else if (open != null) {
            // its own page, with this top in place of a back arrow
            BrowseSourceScreen(open.id, GetRemoteManga.QUERY_POPULAR).Embedded(
                top = { bar ->
                    val status = rememberMugiSourceStatus()(open.id)
                    var details by remember { mutableStateOf(false) }
                    Column {
                        HideOnScroll {
                            MugiTopBar(
                                title = open.name,
                                line = status.label + " ⌄",
                                left = MugiTopAction(Icons.Outlined.Search, "Search ${open.name}", bar.search),
                                onTitle = { details = true },
                                titleEnd = { Dot(status.color, Modifier.padding(start = 7.dp)) },
                                insets = false,
                                menu = menu,
                            )
                        }
                        HomeTabs(sources, openId, onTab) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
                    }
                    if (details) StatusSheet(open, status, bar.website) { details = false }
                },
                onBack = { openId = null },
            )
        } else {
            Column(Modifier.fillMaxSize()) {
                HideOnScroll {
                    MugiTopBar(
                        title = if (hideManga) "Home" else if (novels) "Novels" else "Manga",
                        left = MugiTopAction(Icons.Outlined.Search, "Search all sources") { searching = true },
                        onTitle = flip.takeIf { !hideManga },
                        titleEnd = {
                            if (!hideManga) {
                                Icon(
                                    Icons.Outlined.SwapHoriz, contentDescription = if (novels) "Switch to manga" else "Switch to novels",
                                    tint = MugiScreenColors.Accent, modifier = Modifier.padding(start = 6.dp).size(22.dp),
                                )
                            }
                        },
                        insets = false,
                        menu = menu,
                    )
                }
                if (sources.isNotEmpty()) HomeTabs(sources, null, onTab) { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.SOURCES)) }
                HomeFront(installed != null, sources, novels, onOpen = { onTab(it) }, onAdd = { nav?.push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }) {
                    nav?.push(MangaScreen(it, true))
                }
            }
        }
    }
    if (choosing) ChooseRows(sources) { choosing = false }
}

/** The name row leaves while you scroll down and comes back when you scroll up; the tabs under it stay. */
@Composable
private fun HideOnScroll(content: @Composable () -> Unit) {
    val shown by FenrirBars.shown.collectAsState()
    Column {
        // the tabs never slide under the clock
        Spacer(Modifier.statusBarsPadding())
        androidx.compose.animation.AnimatedVisibility(
            shown,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
        ) { content() }
    }
}

@Composable
private fun Dot(color: Color, modifier: Modifier = Modifier) = Box(modifier.size(8.dp).clip(CircleShape).background(color))

/** Home first (always in reach, only its house once you scroll), then your sources; + opens the full list. */
@Composable
private fun HomeTabs(sources: List<Source>, open: Long?, onTab: (Long?) -> Unit, onAll: () -> Unit) {
    val status = rememberMugiSourceStatus()
    val accent = MugiScreenColors.Accent
    val row = rememberLazyListState()
    val moved by remember { derivedStateOf { row.firstVisibleItemIndex > 0 || row.firstVisibleItemScrollOffset > 0 } }
    // the open one is always in view
    LaunchedEffect(open, sources.size) {
        val at = sources.indexOfFirst { it.id == open }
        if (at >= 0 && row.layoutInfo.visibleItemsInfo.none { it.index == at }) row.animateScrollToItem(at)
    }
    // hold a tab and drag it where you want it; Home stays in front, + stays at the end
    val haptic = LocalHapticFeedback.current
    val reorder = rememberReorderableLazyListState(row) { from, to ->
        val f = from.key as? Long ?: return@rememberReorderableLazyListState
        val t = to.key as? Long ?: return@rememberReorderableLazyListState
        MugiSourceOrder.moveTo(sources.map { it.id }, f, t)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        HomeTab(open == null, accent, "Home", { onTab(null) }) {
            Icon(Icons.Filled.Home, contentDescription = null, tint = if (open == null) accent else White, modifier = Modifier.size(17.dp))
            if (!moved) TabWord("Home", open == null, accent, Modifier.padding(start = 7.dp))
        }
        LazyRow(state = row, contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(sources, key = { it.id }) { s ->
                val on = s.id == open
                val ui = status(s.id)
                ReorderableItem(reorder, key = s.id) { held ->
                HomeTab(
                    on, accent, s.name + if (trouble(ui)) ", ${ui.label}" else "", { onTab(s.id) }, held = held,
                    modifier = Modifier.longPressDraggableHandle(onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }),
                ) {
                    Box {
                        Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))) { SourceIcon(source = s, modifier = Modifier.fillMaxSize()) }
                        // only when there's something to know; a working source needs no dot
                        if (trouble(ui)) Dot(ui.color, Modifier.align(Alignment.BottomEnd))
                    }
                    TabWord(s.name, on, accent, Modifier.padding(start = 7.dp).widthIn(max = 150.dp))
                }
                }
            }
            item(key = "all") {
                HomeTab(false, accent, "All sources", onAll) { Icon(Icons.Outlined.Add, contentDescription = null, tint = White, modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

private fun trouble(ui: MugiSourceStatusUi.Ui) = ui.kind == MugiSourceStatusUi.Kind.OFFLINE || ui.kind == MugiSourceStatusUi.Kind.AUTO_DISABLED ||
    ui.kind == MugiSourceStatusUi.Kind.LOGIN || ui.kind == MugiSourceStatusUi.Kind.TEMPORARY

@Composable
private fun TabWord(text: String, on: Boolean, accent: Color, modifier: Modifier) =
    Text(text, color = if (on) accent else White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
private fun HomeTab(
    on: Boolean, accent: Color, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, held: Boolean = false, content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val lift by animateFloatAsState(if (held) 1f else 0f, label = "tabLift")
    // looks small, but the whole height can be touched
    Box(
        modifier.heightIn(min = 48.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label; selected = on }
            .graphicsLayer { scaleX = 1f + 0.08f * lift; scaleY = 1f + 0.08f * lift; translationY = -5.dp.toPx() * lift },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 34.dp).mugiPick(on, shape, accent, if (held) Color(0xFF2C2D33) else MugiIslandLook.Chip)
                .then(if (held) Modifier.border(2.dp, White, shape) else if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, shape))
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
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
    LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState().withToTop(), contentPadding = PaddingValues(bottom = 130.dp)) {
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

@Composable
private fun HomeNote(title: String, text: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(text, color = Soft, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
        Box(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).background(eu.kanade.presentation.components.mugiMain(MugiScreenColors.Accent))
                .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 26.dp),
            contentAlignment = Alignment.Center,
        ) { Text(action, color = Color(0xFF17171A), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Search over Home: type, or tap one of your last searches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeSearch(novels: Boolean, onClose: () -> Unit, onSearch: (String) -> Unit) {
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
                    if (query.isEmpty()) Text(if (novels) "Search novels" else "Search manga", color = Soft, fontSize = 16.sp)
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

/** Which rows Home has, in which order (the tabs and the Library's quick sources follow the same order). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChooseRows(sources: List<Source>, onDismiss: () -> Unit) {
    val accent = MugiScreenColors.Accent
    val off by MugiHomeRows.off
    val latest by MugiHomeRows.latest
    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val f = from.key as? Long ?: return@rememberReorderableLazyListState
        val t = to.key as? Long ?: return@rememberReorderableLazyListState
        MugiSourceOrder.moveTo(sources.map { it.id }, f, t)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = White,
    ) {
        Text("Choose rows", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Popular" to false, "Latest" to true).forEach { (word, value) ->
                val on = latest == value
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).mugiPick(on, CircleShape, accent, Color(0x14FFFFFF)).clickable(role = Role.RadioButton) { MugiHomeRows.setLatest(value) }
                        .semantics { selected = on },
                    contentAlignment = Alignment.Center,
                ) { Text(word, color = if (on) accent else White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        Text("Drag ≡ to move a source, or hold its tab on Home.", color = Soft, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
        LazyColumn(Modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(bottom = 28.dp)) {
            items(sources, key = { it.id }) { s ->
                ReorderableItem(reorder, key = s.id) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).draggableHandle(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.DragHandle, contentDescription = "Drag to move ${s.name}", tint = Soft)
                        }
                        Text(s.name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(
                            checked = s.id !in off, onCheckedChange = { MugiHomeRows.show(s.id, it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = mugiSwitchTrack(accent), checkedThumbColor = mugiSwitchThumb(Color.White)),
                        )
                    }
                }
            }
        }
    }
}
