package eu.kanade.presentation.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTaste
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowStyles
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiOwnTags
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.isNovelSource
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginExtras
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginRows
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiSourceShelves
import androidx.compose.ui.input.nestedscroll.nestedScroll
import tachiyomi.presentation.core.components.withToTop

/** The rows of a source's page as you set them up, the ones you turned off too; null until the page is read. */
@Composable
internal fun mugiSourceRows(source: CatalogueSource): List<MugiShelf>? {
    val shelves = MugiSourceShelves.pages[source.id] ?: return null
    val novel = source.isNovelSource()
    val listed = MugiSourceShelves.genres[source.id].orEmpty()
    val own = remember(source.id) { MugiOwnTags.of(source.id) }
    val names by remember(source.id, listed) { derivedStateOf { listed.ifEmpty { own.names(novel) } } }
    LaunchedEffect(source.id, listed.isEmpty(), shelves.size) {
        if (listed.isNotEmpty() || MugiSourceShelves.several[source.id] == null) return@LaunchedEffect
        own.with(shelves.flatMap { it.books.orEmpty() })
        if (own.next == 1) own.more(novel)
    }
    // picked for you says what you read: not while your books are kept closed
    val rows = shelves.filter { it.kind != MugiRowPlan.Kind.FORYOU || MugiTaste.now.value.tags.isNotEmpty() }.toMutableList()
    val glassy = eu.kanade.presentation.components.LocalMugiGlass.current || !eu.kanade.tachiyomi.vault.Vault.unlocked.value
    // the genres live in the island now; the row only comes back when you turn it on (owner, Jan 2)
    val rowOn = MugiRowSetup.of(mugiPageOf(source.id)).order.contains(GENRES_ON)
    if (glassy && !rowOn) rows.removeAll { it.look == MugiRowPlan.Look.GENRES }
    if (glassy) rows.add(minOf(1, rows.size), MugiShelf(eu.kanade.tachiyomi.ui.browse.frontpage.MugiSurprise.NAME, MugiRowPlan.Kind.RECOMMENDED, MugiRowPlan.Look.SURPRISE, null, false, listOf(source.id)))
    if ((!glassy || rowOn) && rows.none { it.look == MugiRowPlan.Look.GENRES } && names.size >= 4) {
        rows.add(minOf(4, rows.size), MugiShelf("Genres", MugiRowPlan.Kind.GENRES, MugiRowPlan.Look.GENRES, null, true))
    }
    // not in the Private Library, and only once the plugin's own rows are there
    if (eu.kanade.presentation.components.LocalMugiGlass.current || !eu.kanade.tachiyomi.vault.Vault.unlocked.value) {
        LaunchedEffect(novel, MugiRowSetup.sharedOff()) { MugiPluginExtras.load(novel) }
        rows += MugiPluginExtras.rows(rows, novel)
        LaunchedEffect(source.id, MugiPluginRows.of(source.id, novel).size) { MugiPluginRows.load(source.id, novel) }
        rows += MugiPluginRows.shelves(source.id, novel)
    }
    val setup = MugiRowSetup.of(mugiPageOf(source.id))
    return MugiRowSetup.arranged(rows, setup.order) { it.name }.map { r -> setup.looks[r.name]?.takeIf { r.look != MugiRowPlan.Look.GENRES && r.look != MugiRowPlan.Look.SURPRISE }?.let { r.copy(look = it) } ?: r }
}

internal fun mugiPageOf(source: Long) = "s$source"

/** In a page's order: its Genres row is wanted too. */
internal const val GENRES_ON = "+genres"

/** The rows of a plugin's page while genres are picked: each order the plugin has, and only books with (and without) them. */
internal fun mugiWishedRows(source: CatalogueSource, wish: eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish, shown: List<MugiShelf>): List<MugiShelf> {
    val fill = eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
    val can = fill.orders(source)
    // in the order your rows have now, the other ones after them
    val order = (shown.mapNotNull { s -> can.firstOrNull { it.kind == s.kind } } + can).distinct()
    return order.map { o ->
        val text = wish.copy(order = o).text
        MugiShelf(
            o.title, MugiRowPlan.Kind.GENRES, shown.firstOrNull { it.kind == o.kind }?.look?.takeIf { it != MugiRowPlan.Look.LIST } ?: MugiRowPlan.Look.COVERS,
            fill.genreBooks[fill.genreKey(listOf(source.id), text)], true, listOf(source.id), text, wish.label,
        )
    }.filter { it.books?.isEmpty() != true }
}

/** What holding a row's name does on a page that keeps its setup in [MugiRowSetup]. */
internal fun mugiRowEdit(page: String, all: List<String>, shown: List<String>, id: String, look: MugiRowPlan.Look, onRemove: (() -> Unit)? = null, from: MugiRowFrom? = null): MugiRowEdit {
    val at = shown.indexOf(id)
    val mine = MugiRowSetup.of(page).styles[id]
    return MugiRowEdit(
        mine ?: MugiRowStyles.pick.value.at(at), at, mine != null, { MugiRowSetup.style(page, id, it) },
        look, { l: MugiRowPlan.Look -> MugiRowSetup.look(page, id, l) }.takeIf { look != MugiRowPlan.Look.GENRES && look != MugiRowPlan.Look.SURPRISE },
        { MugiRowSetup.move(page, all, shown, id, -1) }.takeIf { at > 0 }, { MugiRowSetup.move(page, all, shown, id, 1) }.takeIf { at >= 0 && at < shown.lastIndex }, onRemove, from,
    ) { MugiRowSetup.show(page, id, false) }
}

/**
 * A source opens on its own Home (owner-approved pictures, Dec 28): the rows its website has, big cards first, then what's
 * new, then covers. A site that can't be read gets its rows from its own lists and genres.
 */
@Composable
internal fun MugiSourceHome(
    source: CatalogueSource,
    listState: LazyListState,
    contentPadding: PaddingValues,
    actions: MugiShelfActions,
    onShelves: (List<MugiShelf>) -> Unit,
    /** [genres]: picked in the genres row. [own]: they're not from the plugin's list, but on its books. */
    onAll: (shelf: MugiShelf, genres: List<String>, own: List<eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook>?) -> Unit,
) {
    LaunchedEffect(source.id, eu.kanade.tachiyomi.ui.browse.MugiDiscoverBooks.round.intValue) { MugiSourceShelves.load(source) }
    val all = mugiSourceRows(source)
    val page = mugiPageOf(source.id)
    val off = MugiRowSetup.of(page).off
    val shelves = all?.filter { it.name !in off }
    val novel = source.isNovelSource()
    var adding by remember(source.id) { mutableStateOf(false) }
    var picked by rememberSaveable(source.id) { mutableStateOf(listOf<String>()) }
    LaunchedEffect(shelves) { if (shelves != null) onShelves(shelves) }
    val glass = eu.kanade.presentation.components.LocalMugiGlass.current
    MugiPageColors(glass, shelves)
    val bump = eu.kanade.tachiyomi.ui.browse.frontpage.MugiBump
    val wish = bump.wish(source.id)
    if (glass) {
        val listed = MugiSourceShelves.genres[source.id].orEmpty()
        val names by remember(source.id, listed) { derivedStateOf { listed.ifEmpty { MugiOwnTags.of(source.id).names(novel) } } }
        androidx.compose.runtime.DisposableEffect(source.id, names) {
            bump.page = if (names.size >= 4) eu.kanade.tachiyomi.ui.browse.frontpage.MugiBump.Page(source.id, names) else null
            bump.away = false
            onDispose { bump.page = null; bump.open = false }
        }
        LaunchedEffect(wish.text) { listState.scrollToItem(0) }
    }
    val wished = if (glass && !wish.empty && shelves != null) mugiWishedRows(source, wish, shelves) else null
    val follow = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, from: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                bump.moved(available.y)
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    if (!glass) MugiHomeGlow.Of(shelves?.firstOrNull { !it.books.isNullOrEmpty() }?.books)
    // the rows stop under the tabs: the light behind the top has to stay free
    LazyColumn(
        state = listState.withToTop(),
        modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()).nestedScroll(follow),
        contentPadding = PaddingValues(bottom = maxOf(contentPadding.calculateBottomPadding() + 24.dp, 140.dp)),
    ) {
        if (shelves == null) {
            // the first time, until the page is read
            item(key = "slow") { MugiSlowSite(source) }
            item(key = "wait") { MugiShelfRow(MugiShelf("Popular", MugiRowPlan.Kind.POPULAR, MugiRowPlan.Look.BIG, null, false), novel, actions) {} }
            item(key = "wait2") { MugiShelfRow(MugiShelf("Latest updates", MugiRowPlan.Kind.LATEST, MugiRowPlan.Look.COVERS, null, false), novel, actions) {} }
        } else if (wished != null) {
            item(key = "surprise") { MugiSurpriseRow(listOf(source.id), novel, wish, actions, null) }
            items(wished, key = { "w-${it.name}" }, contentType = { it.look }) { shelf ->
                LaunchedEffect(shelf.genre) { eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill.genre(shelf.ids, shelf.genre.orEmpty()) }
                MugiShelfRow(shelf, novel, actions) { onAll(shelf, emptyList(), null) }
            }
            if (wished.isEmpty()) item(key = "none") { MugiQuiet("No books with these. Take one off.", Modifier.padding(horizontal = 26.dp, vertical = 30.dp), 15f) }
        } else {
            val names = all.map { it.name }
            val shown = shelves.map { it.name }
            items(shelves, key = { it.name }, contentType = { it.look }) { shelf ->
                val edit = mugiRowEdit(page, names, shown, shelf.name, shelf.look, if (MugiPluginRows.added(shelf.name)) ({ MugiPluginRows.remove(shelf.name) }) else null)
                if (shelf.look == MugiRowPlan.Look.SURPRISE) MugiSurpriseRow(shelf.ids, novel, wish, actions, edit)
                else if (shelf.look == MugiRowPlan.Look.GENRES) {
                    val listed = MugiSourceShelves.genres[source.id].orEmpty()
                    val own = if (listed.isEmpty()) MugiOwnTags.of(source.id) else null
                    val genres = listed.ifEmpty { own?.names(novel).orEmpty() }
                    if (glass) {
                        MugiGlassGenreShelf(
                            shelf.name, genres, picked, { listOf(source.id) }, own != null || MugiSourceShelves.several[source.id] == true, novel, actions, { picked = it }, edit, own,
                        ) { onAll(shelf, it, own?.books?.toList()) }
                    } else if (own == null && genres.isNotEmpty()) {
                        val genre = picked.firstOrNull { it in genres } ?: genres.first()
                        MugiGenreShelf(shelf.name, genres, genre, { listOf(source.id) }, novel, actions, { picked = listOf(it) }) { onAll(shelf, listOf(genre), null) }
                    }
                } else {
                    MugiShelfRow(shelf, novel, actions, line = MugiPluginRows.line(shelf.name) ?: if (shelf.name in MugiPluginExtras.names) MugiPluginExtras.line(shelf.name, novel) else null, edit = edit) { onAll(shelf, emptyList(), null) }
                }
            }
            // the same + as on Home: a list of a tracker, a genre, the finished ones
            if (glass) item(key = "add") {
                eu.kanade.tachiyomi.ui.browse.MugiAddRowLine(
                    listState, adding, { adding = it }, emptyList(), novel, if (adding) shelves.flatMap { it.books.orEmpty().take(4) } else emptyList(), plugin = source,
                ) { kind, genre, tracker ->
                    adding = false
                    // one that belongs to the page anyway is only turned on, so it's never there twice
                    val there = MugiPluginExtras.nameOf(tracker, genre)
                    if (there != null) MugiRowSetup.show(page, there, true) else MugiPluginRows.add(source.id, kind, genre, tracker, novel)?.let { name ->
                        MugiRowSetup.of(page).let { if (it.order.isNotEmpty()) MugiRowSetup.set(page, it.copy(order = names + name)) }
                    }
                }
            }
        }
    }
}

/** After a few seconds of nothing: which site it is, and a way to look at it. */
@Composable
private fun MugiSlowSite(source: CatalogueSource) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var slow by remember(source.id) { mutableStateOf(false) }
    LaunchedEffect(source.id) { kotlinx.coroutines.delay(6_000); slow = true }
    if (!slow) return
    val site = when (source) {
        is eu.kanade.tachiyomi.jsplugin.source.JsSource -> source.baseUrl
        is eu.kanade.tachiyomi.source.online.HttpSource -> runCatching { source.getHomeUrl() }.getOrNull()
        else -> null
    }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 12.dp).mugiGlass(RoundedCornerShape(22.dp)).padding(start = 16.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(end = 10.dp)) {
            androidx.compose.material3.Text("${source.name} is slow right now", color = MugiGlass.ink, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            androidx.compose.material3.Text("Still trying. The site may be down.", color = MugiGlass.soft, fontSize = 13.sp)
        }
        if (site != null) {
            androidx.compose.material3.Text(
                "Open site", color = MugiGlass.ink, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.mugiGlassKey(androidx.compose.foundation.shape.CircleShape).clickable {
                    runCatching { context.startActivity(eu.kanade.tachiyomi.ui.webview.WebViewActivity.newIntent(context, site, source.id, source.name)) }
                }.padding(horizontal = 15.dp, vertical = 12.dp),
            )
        }
    }
}
