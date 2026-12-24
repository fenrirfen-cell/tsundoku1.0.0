package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import sh.calvin.reorderable.ReorderableItem
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import eu.kanade.domain.source.interactor.GetEnabledNovelSources
import eu.kanade.domain.source.interactor.GetEnabledSources
import eu.kanade.presentation.components.TabContent
import eu.kanade.presentation.library.components.MugiRecentSources
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchScreen
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.model.Pin
import tachiyomi.i18n.MR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Searches you ran from Discover (newest first, removable). */
object MugiRecentSearches {
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_sources"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val list = mutableStateOf(prefs()?.getString("searches", null).orEmpty().split('\n').filter { it.isNotBlank() })

    private fun save(l: List<String>) {
        list.value = l
        prefs()?.edit()?.putString("searches", l.joinToString("\n"))?.apply()
    }

    fun add(q: String) = save((listOf(q) + list.value.filterNot { it.equals(q, ignoreCase = true) }).take(10))
    fun remove(q: String) = save(list.value - q)
    fun clear() = save(emptyList())
}

/**
 * Browse → Discover (MugiVerse): search your installed sources for manga or novels, recent
 * searches, and your pinned / recently opened sources. Opening a source goes to its own catalog;
 * Back returns here.
 */
@Composable
fun Screen.mugiDiscoverTab(onAllSources: () -> Unit): TabContent {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val ids = if (modern) mugiInstalledSources(MugiRecentSources.novels.value)?.map { it.id } else null
    return TabContent(
        titleRes = MR.strings.browse,
        line = ids?.let { eu.kanade.presentation.browse.mugiSourceCounts(it) },
        actions = if (!modern) emptyList() else listOf(
            eu.kanade.presentation.components.AppBar.Action("Check again", Icons.Outlined.Refresh, onClick = {
                eu.kanade.presentation.library.components.MugiSourceHealth.checkAll(ids.orEmpty())
                // and the books on the page
                MugiDiscoverBooks.again()
            }),
        ),
        content = { contentPadding, _ ->
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) MugiDiscoverModern(contentPadding, onAllSources) else MugiDiscover(contentPadding, onAllSources)
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MugiDiscover(contentPadding: PaddingValues, onAllSources: () -> Unit) {
    val nav = LocalNavigator.current
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val novels by MugiRecentSources.novels
    var query by remember { mutableStateOf("") }
    val manga by remember { Injekt.get<GetEnabledSources>().subscribe() }.collectAsState(initial = emptyList())
    val novel by remember { Injekt.get<GetEnabledNovelSources>().subscribe() }.collectAsState(initial = emptyList())
    val sources = (if (novels) novel else manga).filterNot { it.isUsedLast }.distinctBy { it.id }
    val recentIds = MugiRecentSources.recent.value
    val sourceOrder by eu.kanade.presentation.library.components.MugiSourceOrder.order
    var editOrder by remember { mutableStateOf(false) }
    // every installed source: pinned first, then the rest; both in your own order (Edit order)
    val shortlist = run {
        val order = eu.kanade.presentation.library.components.MugiSourceOrder
        val byName = sources.sortedBy { it.name.lowercase() }
        order.sorted(byName.filter { Pin.Actual in it.pin }) { it.id } + order.sorted(byName.filterNot { Pin.Actual in it.pin }) { it.id }
    }
    val text = if (modern) Color(0xFFF5F7FA) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFD8C7A6)
    // Private Library mode: the source pages wear the private red (owner Dec 17)
    val accent = if (modern) (if (eu.kanade.tachiyomi.vault.Vault.currentView().secret) Color(0xFFFF797D) else Color(0xFF19F4FF)) else Color(0xFFE2BA72)
    val surface = if (modern) Color(0xFF191D23) else Color(0xCC2A1A0E)
    val line = if (modern) Color(0xFF2E323D) else Color(0xFFC9954D)
    val search: (String) -> Unit = { q ->
        val t = q.trim()
        if (t.isNotEmpty()) {
            MugiRecentSearches.add(t)
            nav?.push(if (novels) NovelGlobalSearchScreen(t) else GlobalSearchScreen(t))
        }
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pinnedIds = shortlist.filter { Pin.Actual in it.pin }.map { it.id }.toSet()
    // drag and drop (Edit order): a source moves within its own group, pinned ones stay on top
    val reorder = sh.calvin.reorderable.rememberReorderableLazyListState(listState) { from, to ->
        val f = (from.key as? String)?.removePrefix("s-")?.toLongOrNull() ?: return@rememberReorderableLazyListState
        val t = (to.key as? String)?.removePrefix("s-")?.toLongOrNull() ?: return@rememberReorderableLazyListState
        if ((f in pinnedIds) != (t in pinnedIds)) return@rememberReorderableLazyListState
        eu.kanade.presentation.library.components.MugiSourceOrder.moveTo(shortlist.map { it.id }.distinct(), f, t)
    }

    LazyColumn(
        Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "search") {
            Row(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                    .background(surface).border(1.5.dp, accent, RoundedCornerShape(24.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = text, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search manga or novels…", color = muted, fontSize = 16.sp)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = text, fontSize = 16.sp), cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search(query) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item(key = "kind") {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().clip(RoundedCornerShape(50)).border(1.dp, line, RoundedCornerShape(50))) {
                listOf(false to "Manga", true to "Novels").forEach { (isNovel, label) ->
                    val on = novels == isNovel
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(if (on) accent else Color.Transparent)
                            .clickable(role = Role.Tab, onClickLabel = label) { MugiRecentSources.setNovels(isNovel) },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = if (on) Color.Black else text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                }
            }
        }
        val recent = MugiRecentSearches.list.value
        if (recent.isNotEmpty()) {
            item(key = "recent") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recent searches", color = text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        Text("Clear all", color = accent, fontSize = 14.sp, modifier = Modifier.heightIn(min = 44.dp).clickable { MugiRecentSearches.clear() }.padding(10.dp))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recent.forEach { q ->
                            Row(
                                Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50)).border(1.dp, line, RoundedCornerShape(50))
                                    .clickable { query = q; search(q) }.padding(start = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Search, contentDescription = null, tint = muted, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(q, color = text, fontSize = 14.sp, maxLines = 1)
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = "Remove $q") { MugiRecentSearches.remove(q) },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Outlined.Close, contentDescription = "Remove", tint = muted, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }
        }
        item(key = "sources-title") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Installed sources", color = text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                // pick which source goes on top (the Library's Sources button follows the same order)
                Text(
                    if (editOrder) "Done" else "Edit order", color = if (editOrder) accent else muted, fontSize = 14.sp,
                    modifier = Modifier.heightIn(min = 44.dp).clickable(onClickLabel = if (editOrder) "Done" else "Edit order") { editOrder = !editOrder }.padding(10.dp),
                )
                Text("All sources ›", color = accent, fontSize = 14.sp, modifier = Modifier.heightIn(min = 44.dp).clickable(onClick = onAllSources).padding(10.dp))
            }
        }
        if (editOrder && sources.isNotEmpty()) {
            item(key = "drag-tip") { Text("Drag ≡ (or hold a card) to move it. Pinned stay on top.", color = muted, fontSize = 12.sp) }
        }
        if (sources.isEmpty()) {
            item(key = "none") { Text("No ${if (novels) "novel" else "manga"} sources installed yet. Add some in Extensions.", color = muted, fontSize = 14.sp) }
        }
        items(shortlist, key = { "s-${it.id}" }) { s ->
            ReorderableItem(reorder, key = "s-${s.id}", enabled = editOrder) { dragging ->
            Row(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (dragging && modern) Color(0xFF262A34) else surface)
                    .border(if (dragging) 1.5.dp else 1.dp, if (dragging) accent else line, RoundedCornerShape(14.dp))
                    .then(if (editOrder) Modifier.longPressDraggableHandle() else Modifier)
                    .clickable(enabled = !editOrder, onClickLabel = "Open ${s.name}") {
                        MugiRecentSources.opened(s.id)
                        nav?.push(BrowseSourceScreen(s.id, if (s.supportsLatest) tachiyomi.domain.source.interactor.GetRemoteManga.QUERY_LATEST else null))
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, color = text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(if (novels) "Novels" else "Manga", s.lang.uppercase(), if (Pin.Actual in s.pin) "Pinned" else null).filterNotNull().joinToString(" · "),
                        color = muted, fontSize = 12.sp, maxLines = 1,
                    )
                }
                if (editOrder) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).draggableHandle(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.DragHandle,
                            contentDescription = "Drag to move ${s.name}",
                            tint = if (dragging) accent else muted,
                        )
                    }
                } else Text("›", color = muted, fontSize = 20.sp)
            }
            }
        }
    }
}

/**
 * Modern Discover (owner-approved mockups, Dec 24): search first, Manga / Novels, then Sources / Popular / Latest. Sources
 * = your recent searches and your sources; Popular and Latest show the books themselves, from your pinned sources.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MugiDiscoverModern(contentPadding: PaddingValues, onAllSources: () -> Unit) {
    val nav = LocalNavigator.current
    val novels by MugiRecentSources.novels
    var query by remember { mutableStateOf("") }
    val installed = mugiInstalledSources(novels)
    val sources = installed.orEmpty()
    @Suppress("UNUSED_VARIABLE") val sourceOrder by eu.kanade.presentation.library.components.MugiSourceOrder.order
    var editOrder by remember { mutableStateOf(false) }
    /** 0 = your sources, 1 = popular books, 2 = the newest books. */
    var view by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val shortlist = run {
        val order = eu.kanade.presentation.library.components.MugiSourceOrder
        val byName = sources.sortedBy { it.name.lowercase() }
        order.sorted(byName.filter { Pin.Actual in it.pin }) { it.id } + order.sorted(byName.filterNot { Pin.Actual in it.pin }) { it.id }
    }
    val text = Color(0xFFF5F7FA)
    val muted = Color(0xFFC3D0DE)
    val accent = eu.kanade.presentation.components.MugiScreenColors.Accent
    val statusOf = eu.kanade.presentation.browse.rememberMugiSourceStatus()
    val search: (String) -> Unit = { q ->
        val t = q.trim()
        if (t.isNotEmpty()) {
            MugiRecentSearches.add(t)
            nav?.push(if (novels) NovelGlobalSearchScreen(t) else GlobalSearchScreen(t))
        }
    }
    val open: (Long, Boolean) -> Unit = { id, latest ->
        MugiRecentSources.opened(id)
        nav?.push(BrowseSourceScreen(id, if (latest) tachiyomi.domain.source.interactor.GetRemoteManga.QUERY_LATEST else tachiyomi.domain.source.interactor.GetRemoteManga.QUERY_POPULAR))
    }
    // whose books to show: the pinned sources, or the first few when nothing is pinned
    val pinned = shortlist.filter { Pin.Actual in it.pin }
    val latest = view == 2
    val asked = pinned.ifEmpty { shortlist.take(4) }.filter { !latest || it.supportsLatest }.take(MugiDiscoverBooks.SOURCES)
    val askedIds = asked.map { it.id }
    if (view != 0) androidx.compose.runtime.LaunchedEffect(askedIds, latest, MugiDiscoverBooks.round.intValue) { MugiDiscoverBooks.load(askedIds, latest) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pinnedIds = pinned.map { it.id }.toSet()
    val reorder = sh.calvin.reorderable.rememberReorderableLazyListState(listState) { from, to ->
        val f = (from.key as? String)?.removePrefix("s-")?.toLongOrNull() ?: return@rememberReorderableLazyListState
        val t = (to.key as? String)?.removePrefix("s-")?.toLongOrNull() ?: return@rememberReorderableLazyListState
        if ((f in pinnedIds) != (t in pinnedIds)) return@rememberReorderableLazyListState
        eu.kanade.presentation.library.components.MugiSourceOrder.moveTo(shortlist.map { it.id }.distinct(), f, t)
    }
    LazyColumn(
        Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(top = 8.dp, bottom = contentPadding.calculateBottomPadding()),
    ) {
        item(key = "search") {
            val shape = RoundedCornerShape(20.dp)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 50.dp).clip(shape).background(Color(0x12FFFFFF)).border(1.dp, Color(0x47A0DCF0), shape).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = muted, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search manga or novels…", color = muted, fontSize = 17.sp, maxLines = 1)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = text, fontSize = 17.sp), cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search(query) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Clear") { query = "" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = muted, modifier = Modifier.size(18.dp))
                }
            }
        }
        item(key = "kind") {
            eu.kanade.presentation.components.MugiPills(listOf("Manga", "Novels"), { (it == 1) == novels }, { MugiRecentSources.setNovels(it == 1) }, Modifier.padding(top = 10.dp))
        }
        item(key = "view") {
            eu.kanade.presentation.components.MugiPills(listOf("Sources", "Popular", "Latest"), { it == view }, { view = it; editOrder = false }, Modifier.padding(top = 8.dp, bottom = 4.dp))
        }
        if (installed != null && sources.isEmpty()) {
            item(key = "none") { MugiDiscoverNote("No ${if (novels) "novel" else "manga"} sources yet. Add some in Extensions.") }
        }
        if (view != 0) {
            if (sources.isNotEmpty() && asked.isEmpty()) item(key = "no-latest") { MugiDiscoverNote("Your pinned sources don't have a Latest list. Try Popular.") }
            else if (pinned.isEmpty() && asked.isNotEmpty()) item(key = "pin-tip") { MugiDiscoverNote("Pin the sources you like in Sources, and their books show here.") }
            items(asked, key = { "b-${it.id}" }) { s ->
                MugiDiscoverBookRow(s, MugiDiscoverBooks.rows[MugiDiscoverBooks.key(s.id, latest)], onAll = { open(s.id, latest) }) { nav?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(it, true)) }
            }
            return@LazyColumn
        }
        val recent = MugiRecentSearches.list.value
        if (recent.isNotEmpty()) {
            item(key = "recent") {
                Column {
                    eu.kanade.presentation.components.MugiPart("Recent searches") { eu.kanade.presentation.components.MugiWordButton("Clear all") { MugiRecentSearches.clear() } }
                    FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recent.forEach { q ->
                            Row(
                                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(Color(0x17FFFFFF)).clickable { query = q; search(q) }.padding(start = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(q, color = text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Remove $q") { MugiRecentSearches.remove(q) },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Outlined.Close, contentDescription = "Remove", tint = muted, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }
        }
        if (sources.isNotEmpty()) item(key = "sources-title") {
            eu.kanade.presentation.components.MugiPart("Your sources") {
                eu.kanade.presentation.components.MugiWordButton(if (editOrder) "Done" else "Edit order") { editOrder = !editOrder }
            }
        }
        if (editOrder && sources.isNotEmpty()) {
            item(key = "drag-tip") { MugiDiscoverNote("Drag ≡ (or hold a card) to move it. Pinned stay on top.") }
        }
        items(shortlist, key = { "s-${it.id}" }) { s ->
            ReorderableItem(reorder, key = "s-${s.id}", enabled = editOrder) { dragging ->
                val handle = Modifier.draggableHandle()
                eu.kanade.presentation.browse.MugiSourceGlow(
                    s, statusOf(s.id), onClick = { open(s.id, s.supportsLatest) }, onLongClick = null, clickable = !editOrder,
                    modifier = if (editOrder) Modifier.longPressDraggableHandle() else Modifier,
                    end = if (editOrder) ({
                        Box(Modifier.size(48.dp).clip(CircleShape).then(handle), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.DragHandle, contentDescription = "Drag to move ${s.name}", tint = if (dragging) accent else muted)
                        }
                    }) else null,
                )
            }
        }
        if (sources.isNotEmpty() && !editOrder) item(key = "all-sources") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                eu.kanade.presentation.components.MugiWordButton("All sources", onAllSources)
            }
        }
    }
}

/** Your sources of one kind; null while they're still being read. */
@Composable
private fun mugiInstalledSources(novels: Boolean): List<tachiyomi.domain.source.model.Source>? {
    val manga by remember { Injekt.get<GetEnabledSources>().subscribe() }.collectAsState(initial = null)
    val novel by remember { Injekt.get<GetEnabledNovelSources>().subscribe() }.collectAsState(initial = null)
    return (if (novels) novel else manga)?.filterNot { it.isUsedLast }?.distinctBy { it.id }
}

@Composable
private fun MugiDiscoverNote(text: String) = Text(text, color = Color(0xFFC3D0DE), fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 17.dp, vertical = 10.dp))

/** One source's books: three fit, the rest slide in from the side. */
@Composable
private fun MugiDiscoverBookRow(source: tachiyomi.domain.source.model.Source, row: MugiDiscoverBooks.Row?, onAll: () -> Unit, onBook: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 17.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            eu.kanade.presentation.components.MugiCardIcon(28.dp) { eu.kanade.presentation.browse.components.SourceIcon(source = source) }
            Spacer(Modifier.width(9.dp))
            Text(source.name, color = Color(0xFFF5F7FA), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            eu.kanade.presentation.components.MugiWordButton("See all", onAll)
        }
        if (row is MugiDiscoverBooks.Row.Nothing) {
            MugiDiscoverNote(row.why)
            return@Column
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            // about 125 dp each, and always whole covers in view
            val fit = ((maxWidth.value - 16f) / 133f).toInt().coerceIn(3, 8)
            val wide = (maxWidth - 24.dp - 8.dp * (fit - 1)) / fit
            val books = (row as? MugiDiscoverBooks.Row.Books)?.books
            val shape = RoundedCornerShape(14.dp)
            androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = books != null) {
                if (books == null) items(fit) {
                    Column(Modifier.width(wide)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(shape).background(Color(0x14FFFFFF)))
                        Text(if (it == 0) "Loading…" else "", color = Color(0xFFC3D0DE), fontSize = 15.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                } else items(books, key = { it.id }) { book ->
                    Column(Modifier.width(wide).clip(shape).clickable(onClickLabel = "Open ${book.title}") { onBook(book.id) }) {
                        coil3.compose.AsyncImage(
                            model = book.asMangaCover(), contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).clip(shape).background(Color(0x14FFFFFF)),
                        )
                        Text(book.title, color = Color(0xFFF5F7FA), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp, start = 2.dp))
                    }
                }
            }
        }
    }
}
