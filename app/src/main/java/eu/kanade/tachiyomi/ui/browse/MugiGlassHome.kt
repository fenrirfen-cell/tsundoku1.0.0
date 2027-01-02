package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import eu.kanade.presentation.browse.LocalMugiOwnColors
import eu.kanade.presentation.browse.MugiGlassGenreShelf
import eu.kanade.presentation.browse.MugiGlassShelfRow
import eu.kanade.presentation.browse.MugiPageColors
import eu.kanade.presentation.browse.MugiPull
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.mugiRowEdit
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.library.components.MugiDropUi
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.presentation.more.stats.MugiHomeCardKind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiHomeMix
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowStyles
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.Source
import tachiyomi.presentation.core.components.withToTop

/** One row of Home, whichever Home you have (your own, together, or by source). */
internal class MugiHomeRow(
    val id: String, val shelf: MugiShelf, val label: String = shelf.name, val from: String? = null, val badge: (@Composable () -> Unit)? = null, val like: MangaCover? = null,
    val genres: List<Pair<String, List<Long>>> = emptyList(), val mixed: Boolean = false, val note: String? = null, val mine: MugiMyRows.Row? = null, val all: (List<String>) -> Unit,
) {
    fun looks(l: Look?) = if (l == null || shelf.look == Look.GENRES || shelf.look == Look.SURPRISE || l == shelf.look) this else MugiHomeRow(id, shelf.copy(look = l), label, from, badge, like, genres, mixed, note, mine, all)
}

internal fun mugiHomePage(novels: Boolean) = (if (MugiHomeRows.own.value) "h-own" else if (MugiHomeRows.together.value) "h-mix" else "h-by") + if (novels) "-n" else "-m"

/** The rows of Home in your order and in the look you gave them, the ones you turned off too. For you comes first until you move it. */
@Composable
internal fun mugiHomeRows(sources: List<Source>, novels: Boolean, push: (Screen) -> Unit, onOpen: (Long) -> Unit): List<MugiHomeRow> {
    val page = mugiHomePage(novels)
    // what you had set up in Edit Home stays
    remember(page) {
        when (page.substring(0, 5)) {
            "h-mix" -> MugiRowSetup.seed(page, MugiRowSetup.Setup(MugiHomeRows.order.value.map { it.name }, MugiHomeRows.hidden.value.map { it.name }.toSet()))
            "h-by-" -> MugiRowSetup.seed(page, MugiRowSetup.Setup(off = MugiHomeRows.off.value.map { "s$it" }.toSet()))
        }
    }
    val ids = sources.map { it.id }
    val byId = remember(sources) { sources.associateBy { it.id } }
    val fromAll = if (ids.size == 1) byId[ids[0]]?.name.orEmpty() else "From ${ids.size} sources"
    fun open(title: String, line: String, kind: Kind, from: List<Long>, genre: String?, first: List<MugiShelfBook>) {
        val screen = MugiShelfScreen(title, line, kind.name, from, genre, novels)
        MugiShelfPage.open(screen, first)
        push(screen)
    }
    val rows = ArrayList<MugiHomeRow>()
    MugiForYou.rows(novels).forEach { r ->
        if (r.like == null) {
            rows += MugiHomeRow(r.id, MugiShelf("For you", Kind.FORYOU, Look.BIG, r.books, true, ids), mixed = true) { open("For you", "Picked from the books you read", Kind.FORYOU, ids, null, r.books) }
        } else {
            rows += MugiHomeRow(r.id, MugiShelf(r.like.title, Kind.GENRES, Look.COVERS, r.books, true, ids, r.genre), "Because you read ${r.like.title}", like = r.like.cover, mixed = true) {
                open("Like ${r.like.title}", r.genre.orEmpty().replace(MugiShelfFill.AND, " · "), Kind.GENRES, ids, r.genre, r.books)
            }
        }
    }
    if (MugiHomeRows.own.value) {
        MugiMyRows.rows.value.filter { it.novels == novels }.forEach { r ->
            val from = MugiMyRows.place(r, byId)
            val shelf = MugiMyRows.shelf(r).let { if (r.from == MugiAniList.ID) it.copy(ids = listOf(MugiAniList.ID), genre = if (novels) "n" else "m") else if (it.more) it.copy(ids = if (r.from == null) ids else listOf(r.from), genre = r.ask) else it }
            rows += MugiHomeRow("r${r.id}", shelf, "${r.name} · $from", from, rowIcon(r.from, byId), mixed = r.from == null, note = "Nothing here right now".takeIf { shelf.books?.isEmpty() == true }, mine = r) {
                if (r.from == MugiAniList.ID) openMugiAniListRow(r.kind, novels, push) else open(r.name, from, r.kind, if (r.from == null) ids else listOf(r.from), r.ask, shelf.books.orEmpty())
            }
        }
    } else if (MugiHomeRows.together.value) {
        val mix = MugiHomeMix.mix(novels)
        MugiHomeMix.Kinds.forEach { k ->
            val shelf = if (mix == null) MugiShelf(MugiHomeMix.name(k), k, MugiHomeMix.look(k), null, false).takeIf { k == Kind.POPULAR || k == Kind.NEW } else mix.shelves.firstOrNull { it.kind == k }
            if (shelf != null) rows += MugiHomeRow(k.name, shelf, genres = if (k == Kind.GENRES) mix?.genres.orEmpty() else emptyList(), mixed = true) { picked ->
                val g = picked.joinToString(MugiShelfFill.AND).ifEmpty { null }
                val at = if (g == null) ids else having(mix?.genres.orEmpty(), picked)
                open(g ?: shelf.name, if (g == null) fromAll else if (at.size == 1) byId[at[0]]?.name.orEmpty() else "From ${at.size} sources", k, at, g, if (g == null) shelf.books.orEmpty() else emptyList())
            }
        }
        MugiAniList.kinds(novels).forEach { k -> MugiAniList.shelf(k, novels)?.let { s -> rows += MugiHomeRow(k.name, s, from = "AniList", badge = rowIcon(MugiAniList.ID, byId)) { openMugiAniListRow(k, novels, push) } } }
    } else {
        val latest = MugiHomeRows.latest.value
        sources.filter { !latest || it.supportsLatest }.forEach { s ->
            val got = MugiDiscoverBooks.rows[MugiDiscoverBooks.key(s.id, latest)]
            val books = when (got) {
                is MugiDiscoverBooks.Row.Books -> remember(got) { got.books.map { MugiShelfBook(it) } }
                is MugiDiscoverBooks.Row.Nothing -> emptyList()
                else -> null
            }
            rows += MugiHomeRow("s${s.id}", MugiShelf(s.name, if (latest) Kind.LATEST else Kind.POPULAR, Look.COVERS, books, true, listOf(s.id)), badge = rowIcon(s.id, byId), note = (got as? MugiDiscoverBooks.Row.Nothing)?.why) { onOpen(s.id) }
        }
    }
    // right above Genres, from all the plugins in your bar
    if (ids.isNotEmpty() && rows.isNotEmpty()) rows.add(
        rows.indexOfFirst { it.shelf.kind == Kind.GENRES && it.like == null }.let { if (it < 0) rows.size else it },
        MugiHomeRow("surprise", MugiShelf(eu.kanade.tachiyomi.ui.browse.frontpage.MugiSurprise.NAME, Kind.RECOMMENDED, Look.SURPRISE, null, false, ids), mixed = true) {},
    )
    val setup = MugiRowSetup.of(page)
    return MugiRowSetup.arranged(rows, setup.order) { it.id }.map { it.looks(setup.looks[it.id]) }
}

/** The sources that have all of these genres, and can be asked for more than one. */
private fun having(genres: List<Pair<String, List<Long>>>, picked: List<String>): List<Long> {
    val lists = picked.map { p -> genres.firstOrNull { it.first == p }?.second.orEmpty() }
    val all = lists.firstOrNull().orEmpty().filter { id -> lists.all { id in it } }
    return if (picked.size < 2) all else all.filter { canMany(it) }
}

private val many = mutableStateMapOf<Long, Boolean>()
private fun canMany(id: Long): Boolean = many[id] ?: runCatching { MugiShelfFill.source(id)?.let { MugiShelfFill.several(it) } ?: false }.getOrDefault(false)

/**
 * Home in glass (owner-approved pictures, Dec 30): your rows as you have them, with picks for you on top. The page keeps the
 * colors of the book you're reading.
 */
@Composable
internal fun MugiGlassHome(sources: List<Source>, ready: Boolean, any: Boolean, novels: Boolean, onOpen: (Long) -> Unit, onAdd: () -> Unit) {
    val nav = LocalNavigator.current
    val push: (Screen) -> Unit = { nav?.push(it) }
    val ids = sources.map { it.id }
    val round = MugiDiscoverBooks.round.intValue
    val own = MugiHomeRows.own.value
    val mixing = !own && MugiHomeRows.together.value
    val page = mugiHomePage(novels)
    val rows = mugiHomeRows(sources, novels, push, onOpen)
    val setup = MugiRowSetup.of(page)
    val shown = rows.filter { it.id !in setup.off }
    val aniList = mixing && MugiAniList.Kinds.any { it.name !in setup.off }
    LaunchedEffect(ids, novels, round) { if (ids.isNotEmpty()) MugiForYou.load(ids, novels, again = round > 0 && MugiForYou.rows(novels).isEmpty()) }
    LaunchedEffect(ids, novels, round, mixing) { if (mixing && ids.isNotEmpty()) MugiHomeMix.load(ids, novels) }
    LaunchedEffect(aniList, novels, round) { if (aniList) MugiAniList.load(novels) }
    LaunchedEffect(ids) { if (ids.isNotEmpty()) MugiSourceHealth.refreshStaleIfDue(ids) }
    val latest = MugiHomeRows.latest.value
    if (!own && !mixing) {
        val asked = sources.filter { (!latest || it.supportsLatest) && "s${it.id}" !in setup.off }.map { it.id }
        LaunchedEffect(asked, latest, round) { MugiDiscoverBooks.load(asked, latest) }
    }
    val byId = remember(sources) { sources.associateBy { it.id } }
    val onAniList = rememberMugiAniListTap(push)
    val open: (Manga) -> Unit = { if (it.source == MugiAniList.ID) onAniList(it) else MugiDropUi.open(it) { push(MangaScreen(it.id, true)) } }
    var held by remember { mutableStateOf<Manga?>(null) }
    var heldPick by remember { mutableStateOf(false) }
    val hold: (Manga) -> Unit = { heldPick = false; held = it }
    val plain = MugiShelfActions(onOpen = open, onHold = hold)
    val named = MugiShelfActions(onOpen = open, onHold = hold, sourceOf = { id: Long -> byId[id] })
    val forYou = MugiShelfActions(onOpen = open, onHold = { heldPick = true; held = it }, sourceOf = { id: Long -> byId[id] })
    val picked = remember(novels) { mutableStateOf(emptyList<String>()) }
    var asking by remember { mutableStateOf(false) }

    // nothing read yet: the first book on the page gives the colors
    val none = MugiBackdrop.cover.value == null
    if (none) MugiPageColors(true, shown.map { it.shelf })
    val seenRound = remember { mutableStateOf(round) }
    CompositionLocalProvider(LocalMugiOwnColors provides none) {
        MugiPull(refresh = {
            when {
                own -> MugiMyRows.refresh(novels, ids)
                mixing -> {
                    MugiDiscoverBooks.fresh()
                    MugiHomeMix.load(ids, novels)
                    if (aniList) MugiAniList.load(novels, again = true)
                }
                else -> { MugiDiscoverBooks.again(); kotlinx.coroutines.delay(1_500) }
            }
            MugiForYou.load(ids, novels, again = true)
        }) {
            if (own && rows.isEmpty() && !asking) {
                Empty(sources.isEmpty(), { HomeCard(novels, push) }, { push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }, { asking = true }) { mugiAddRow(page, emptyList(), it, null, novels) }
                return@MugiPull
            }
            val order = rows.map { it.id }
            val now = shown.map { it.id }
            val list = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize(), state = list.withToTop(), contentPadding = PaddingValues(bottom = 150.dp)) {
                if (MugiHomeRows.card.value != MugiHomeCardKind.OFF) item(key = "card") { HomeCard(novels, push) }
                when {
                    !ready -> Unit
                    own && rows.isEmpty() -> Unit
                    !any && !own -> item(key = "none") { HomeNote("No ${if (novels) "novel" else "manga"} sources yet", "Add one and its books show up here.", "Add sources", onAdd) }
                    shown.isEmpty() && rows.isNotEmpty() -> item(key = "off") { HomeNote("Every row is turned off", "Turn one back on, or pick a source above.", "Show all rows") { MugiRowSetup.set(page, setup.copy(off = emptySet())) } }
                    shown.isEmpty() && latest && !mixing -> item(key = "nolatest") { HomeNote("No new-books list", "None of these sources have one. Popular works on all of them.", "Show popular") { MugiHomeRows.setLatest(false) } }
                    shown.isEmpty() -> item(key = "nothing") { HomeNote("Nothing loaded", "Your sources didn't answer. Check your internet and try again.", "Try again") { MugiDiscoverBooks.again() } }
                }
                items(shown, key = { it.id }, contentType = { it.shelf.look }) { r ->
                    r.mine?.let { m -> LaunchedEffect(m.id, m.from, ids, round) { MugiMyRows.load(m, ids, again = round != seenRound.value) } }
                    val edit = mugiRowEdit(page, order, now, r.id, r.shelf.look, r.mine?.let { m -> { MugiMyRows.remove(m.id) } }, r.mine?.takeIf { it.kind != Kind.NEW && it.kind != Kind.AL_TOP && it.tracker == null }?.let { m ->
                        eu.kanade.presentation.browse.MugiRowFrom(m.from, sources, if (m.kind == Kind.AL_POPULAR) Kind.POPULAR else m.kind, m.genre, m.kind == Kind.POPULAR || m.kind == Kind.AL_POPULAR) { MugiMyRows.from(m, it) }
                    })
                    if (r.shelf.look == Look.SURPRISE) eu.kanade.presentation.browse.MugiSurpriseRow(r.shelf.ids, novels, eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish(), named, edit)
                    else if (r.shelf.look == Look.GENRES) {
                        LaunchedEffect(r.genres) { r.genres.flatMap { it.second }.distinct().forEach { if (it !in many) many[it] = canMany(it) } }
                        if (r.genres.isNotEmpty()) MugiGlassGenreShelf(
                            r.shelf.name, r.genres.map { it.first }, picked.value, { having(r.genres, it) }, many.values.any { it }, novels, plain, { picked.value = it }, edit,
                        ) { r.all(it) }
                    } else {
                        Column {
                            MugiGlassShelfRow(r.shelf, novels, if (r.shelf.kind == Kind.FORYOU || r.like != null) forYou else if (r.mixed) named else plain, r.from, r.badge, edit = edit, like = r.like, tracker = r.mine?.tracker) { r.all(emptyList()) }
                            if (r.note != null) Text(r.note, color = MugiGlass.soft, fontSize = 14.sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp))
                        }
                    }
                }
                if (own) item(key = "add") {
                    MugiAddRowLine(list, asking, { asking = it }, sources, novels, if (asking) shown.flatMap { it.shelf.books.orEmpty().take(4) } else emptyList()) { kind, genre, tracker ->
                        mugiAddRow(page, order, kind, genre, novels, tracker)
                        asking = false
                    }
                }
            }
        }
    }
    held?.let { h ->
        if (h.source == MugiAniList.ID) MugiExtraSheet(h, onFind = { onAniList(h) }) { held = null }
        else MugiHoldPreview(h, novels, heldPick, onInfo = { held = null; open(h) }) { held = null }
    }
}

/** Change this page, for Home. */
@Composable
internal fun MugiHomeEditor(sources: List<Source>, novels: Boolean, onMore: () -> Unit, onClose: () -> Unit) {
    val page = mugiHomePage(novels)
    val rows = mugiHomeRows(sources, novels, {}, {})
    MugiSetupEditor(page, rows.map { r -> MugiEditRow(r.id, r.label, if (r.like != null) Kind.FORYOU else r.shelf.kind, r.shelf.look, r.id !in MugiRowSetup.of(page).off, r.shelf.books) }, "More for Home" to onMore, onClose)
}

/** Change this page, for any page that keeps its rows in [MugiRowSetup]. */
@Composable
internal fun MugiSetupEditor(page: String, rows: List<MugiEditRow>, more: Pair<String, () -> Unit>? = null, onClose: () -> Unit) {
    val was = remember(page) { MugiRowSetup.of(page) }
    val looked = remember(page) { MugiRowStyles.pick.value }
    MugiPageEditor(
        rows,
        MugiPageChanges({ MugiRowSetup.set(page, MugiRowSetup.of(page).copy(order = it)) }, { id, on -> MugiRowSetup.show(page, id, on) }, { id, l -> MugiRowSetup.look(page, id, l) }) { MugiRowSetup.set(page, was); MugiRowStyles.use(looked) },
        more, page, onClose,
    )
}
