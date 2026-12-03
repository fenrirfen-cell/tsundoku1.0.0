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
import tachiyomi.domain.source.model.Pin
import tachiyomi.i18n.MR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Searches you ran from Discover (newest first, removable). */
object MugiRecentSearches {
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences("mugi_sources", android.content.Context.MODE_PRIVATE)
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
    return TabContent(
        titleRes = MR.strings.browse,
        content = { contentPadding, _ -> MugiDiscover(contentPadding, onAllSources) },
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
    val text = if (modern) Color(0xFFF5F5F6) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFD8C7A6)
    val accent = if (modern) Color(0xFFFFB62E) else Color(0xFFE2BA72)
    val surface = if (modern) Color(0xFF1D2028) else Color(0xCC2A1A0E)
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
