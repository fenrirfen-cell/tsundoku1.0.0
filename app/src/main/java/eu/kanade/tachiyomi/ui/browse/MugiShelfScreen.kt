package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import eu.kanade.presentation.components.mugiGlass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.MugiShelfCover
import eu.kanade.presentation.browse.MugiShelfLine
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.MugiWordButton
import eu.kanade.presentation.util.OpenWhileClosed
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiHomeMix
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiOrder
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The books behind a row's arrow: first the row's own, then the lists of its sources, page after page. */
internal class MugiShelfPage(val kind: Kind, val ids: List<Long>, val genre: String?) {
    val books = mutableStateListOf<MugiShelfBook>()
    var end by mutableStateOf(false)
    var failed by mutableStateOf(false)
    /** The page that comes next; goes up after every answer. */
    var next by mutableStateOf(1)
        private set
    private val left = ids.toMutableList()
    private val seen = HashSet<String>()
    private val busy = Mutex()

    private fun key(b: MugiShelfBook) = if (ids.size > 1) MugiRowPlan.same(b.manga.title) else "${b.manga.id}"

    fun start(first: List<MugiShelfBook>) {
        if (books.isNotEmpty()) return
        books += first.filter { seen.add(key(it)) }
        if (kind !in Lists) end = true
    }

    /** The next page of every source that still has one. */
    suspend fun more() {
        if (end || !busy.tryLock()) return
        try {
            failed = false
            val asked = left.toList()
            val pages = coroutineScope { asked.map { async { MugiShelfFill.list(it, kind, genre, next) } }.awaitAll() }
            if (pages.all { !it.ok }) {
                failed = true
                return
            }
            val before = books.size
            val new = if (ids.size > 1) MugiHomeMix.mixed(pages.map { it.books }, HashSet(), Int.MAX_VALUE, least = 1) else pages.flatMap { it.books }
            books += new.filter { seen.add(key(it)) }
            asked.zip(pages).forEach { (id, p) -> if (!p.next || !p.ok) left -= id }
            next++
            // the first page is often the row itself; after that, a page with nothing new is the end
            if (left.isEmpty() || (books.size == before && next > 3)) end = true
        } finally {
            busy.unlock()
        }
    }

    companion object {
        val Lists = setOf(Kind.POPULAR, Kind.LATEST, Kind.GENRES, Kind.FINISHED, Kind.FORYOU, Kind.AL_SEARCH) + MugiAniList.Kinds

        /** The last few, so going into a book and back finds the page as you left it. */
        private val kept = object : LinkedHashMap<String, MugiShelfPage>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MugiShelfPage>) = size > 6
        }

        fun of(key: String, make: () -> MugiShelfPage): MugiShelfPage = synchronized(kept) { kept.getOrPut(key, make) }

        /** Coming from a row: always starts with that row's books. */
        fun open(screen: MugiShelfScreen, first: List<MugiShelfBook>) {
            val page = MugiShelfPage(screen.kind, screen.ids, screen.genre).apply { start(first) }
            synchronized(kept) { kept[screen.id] = page }
        }

        /** "3h" is today, "1d" yesterday. Null when the site doesn't say. */
        fun day(ago: String?): String? {
            val m = Regex("""(\d+)\s*(min|m|h|d|w)""", RegexOption.IGNORE_CASE).find(ago ?: return null) ?: return null
            val n = m.groupValues[1].toIntOrNull() ?: return null
            return when (m.groupValues[2].lowercase()) {
                "min", "m", "h" -> if (n < 24 || m.groupValues[2].lowercase() != "h") "Today" else "Yesterday"
                "d" -> if (n == 0) "Today" else if (n == 1) "Yesterday" else if (n < 7) "This week" else "Earlier"
                else -> "Earlier"
            }
        }

        /** In the order they came, with the day above each group; the ones without a time go under "More". */
        fun days(books: List<MugiShelfBook>): List<Pair<String?, List<MugiShelfBook>>> {
            if (books.count { day(it.ago) != null } < 4) return listOf(null to books)
            val order = listOf("Today", "Yesterday", "This week", "Earlier", "More")
            return books.groupBy { day(it.ago) ?: "More" }.toList().sortedBy { order.indexOf(it.first) }
        }
    }
}

/** Behind a row's arrow (owner-approved picture, Dec 28): updates as a list by day, the rest as covers; one button switches. */
internal data class MugiShelfScreen(
    val title: String,
    val line: String,
    val kindName: String,
    val ids: List<Long>,
    val genre: String?,
    val novel: Boolean,
    /** Tags that are picked already when it opens. */
    val tags: List<String> = emptyList(),
) : Screen(), OpenWhileClosed {
    val kind: Kind get() = runCatching { Kind.valueOf(kindName) }.getOrDefault(Kind.OTHER)
    val id: String get() = "$kindName|$title|$genre|" + ids.joinToString(",") + tags.joinToString("+", "|")

    @Composable
    override fun Content() {
        val nav = LocalNavigator.currentOrThrow
        val page = remember(id) { MugiShelfPage.of(id) { MugiShelfPage(kind, ids, genre).apply { start(emptyList()) } } }
        var list by remember { mutableStateOf(MugiHomeRows.asList(kind)) }
        val shown = remember { if (ids.size > 1) Injekt.get<SourceManager>() else null }
        val names = remember(ids) { HashMap<Long, tachiyomi.domain.source.model.Source?>() }
        val onAniList = rememberMugiAniListTap { nav.push(it) }
        var held by remember { mutableStateOf<tachiyomi.domain.manga.model.Manga?>(null) }
        val glassy = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value
        held?.let { h ->
            if (h.source == MugiAniList.ID) MugiExtraSheet(h, onFind = { onAniList(h) }) { held = null }
            else MugiHoldPreview(h, novel, kind == Kind.FORYOU, onInfo = { held = null; eu.kanade.presentation.library.components.MugiDropUi.open(h) { nav.push(MangaScreen(h.id, true)) } }) { held = null }
        }
        val actions = remember(id) {
            MugiShelfActions(
                onHold = { b: tachiyomi.domain.manga.model.Manga -> held = b }.takeIf { kind == Kind.FORYOU || glassy },
                onOpen = { if (it.source == MugiAniList.ID) onAniList(it) else eu.kanade.presentation.library.components.MugiDropUi.open(it) { nav.push(MangaScreen(it.id, true)) } },
                sourceOf = shown?.let { all ->
                    { sid ->
                        names.getOrPut(sid) {
                            all.get(sid)?.let { tachiyomi.domain.source.model.Source(it.id, it.lang, it.name, supportsLatest = false, isStub = false, isJsSource = it is eu.kanade.tachiyomi.jsplugin.source.JsSource) }
                        }
                    }
                },
            )
        }
        // the regular side in glass (owner, Dec 30); the Private Library keeps its look
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value) {
            val from = remember(id) {
                MugiWish.read(genre).let { w -> if (w.order != null) w else w.copy(order = when (kind) { Kind.LATEST, Kind.GENRES -> MugiOrder.UPDATED; Kind.FINISHED -> MugiOrder.FINISHED; else -> MugiOrder.POPULAR }) }
            }
            var wish by remember(id) { mutableStateOf(from) }
            var every by remember { mutableStateOf(false) }
            // a plugin's own lists can be asked for genres and another order, right here
            val plugins = remember(id) { if (kind in setOf(Kind.POPULAR, Kind.LATEST, Kind.GENRES, Kind.FINISHED)) ids.mapNotNull { MugiShelfFill.source(it) } else emptyList() }
            val names by androidx.compose.runtime.produceState(emptyList<String>(), id) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { plugins.flatMap { MugiShelfFill.genres(it) }.distinctBy { it.lowercase() } }
            }
            val can by androidx.compose.runtime.produceState(emptyList<MugiOrder>(), id) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { MugiOrder.entries.filter { o -> plugins.any { o in MugiShelfFill.orders(it) } } }
            }
            val shownPage = if (wish == from) page else remember(wish.text) { MugiShelfPage.of("$id|${wish.text}") { MugiShelfPage(Kind.GENRES, ids, wish.text).apply { start(emptyList()) } } }
            val name = if (wish == from) title else wish.label ?: wish.order?.title ?: title
            androidx.compose.runtime.key(shownPage) {
                MugiGlassShelfPage(
                    shownPage, name, if (wish == from) line else listOfNotNull(wish.order?.title, line).joinToString(" · "), novel, actions, tags,
                    bar = if (names.size < 4 || tags.isNotEmpty()) null else ({ MugiListBar(names, can, wish, { wish = it }) { every = true } }),
                ) { nav.pop() }
            }
            if (every) eu.kanade.presentation.components.MugiAllTags(names, wish) { every = false; wish = it }
            return
        }
        val lines = rememberLazyListState()
        val grid = rememberLazyGridState()
        // near the end: the next page
        val near by remember(page) {
            derivedStateOf {
                val (last, all) = if (list) lines.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) to it.totalItemsCount }
                else grid.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) to it.totalItemsCount }
                last >= all - 9
            }
        }
        LaunchedEffect(page) {
            snapshotFlow { Triple(near, page.next, page.end || page.failed) }.collect { (want, _, stop) -> if (want && !stop) page.more() }
        }
        Column(Modifier.fillMaxSize().background(MugiIslandLook.Base).statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Box(Modifier.align(Alignment.CenterStart)) { MugiTopCircle(MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back") { nav.pop() }) }
                Column(Modifier.align(Alignment.Center).padding(horizontal = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        title, color = Color(0xFFF5F6F8), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(line, color = Color(0xFFB4B5BA), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.align(Alignment.CenterEnd)) {
                    MugiTopCircle(
                        MugiTopAction(if (list) Icons.Outlined.GridView else Icons.AutoMirrored.Outlined.ViewList, if (list) "Show covers" else "Show a list") {
                            list = !list
                            MugiHomeRows.setAsList(kind, list)
                        },
                    )
                }
            }
            val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 28.dp
            val books = page.books.toList()
            if (list) {
                val days = remember(books) { MugiShelfPage.days(books) }
                LazyColumn(Modifier.fillMaxSize(), state = lines, contentPadding = PaddingValues(top = 4.dp, bottom = bottom)) {
                    days.forEach { (day, of) ->
                        if (day != null) item(key = "d-$day") { Day(day) }
                        items(of, key = { it.manga.id }) { MugiShelfLine(it, actions) }
                    }
                    item(key = "end") { End(page) }
                }
            } else {
                LazyVerticalGrid(
                    GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), state = grid,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(books, key = { it.manga.id }) { MugiShelfCover(it, novel, actions, Modifier.fillMaxWidth()) }
                    item(key = "end", span = { GridItemSpan(maxLineSpan) }) { End(page) }
                }
            }
        }
    }

    @Composable
    private fun Day(day: String) =
        Text(day, color = Color(0xFFB4B5BA), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 17.dp, top = 12.dp, bottom = 4.dp).semantics { heading() })

    @Composable
    private fun End(page: MugiShelfPage) {
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
            when {
                page.failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Didn't load", color = Color(0xFFB4B5BA), fontSize = 14.sp)
                    MugiWordButton("Try again") { page.failed = false }
                }
                !page.end -> CircularProgressIndicator(Modifier.size(24.dp), color = MugiScreenColors.Accent, strokeWidth = 2.5.dp)
                page.books.isEmpty() -> Text("Nothing here right now.", color = Color(0xFFB4B5BA), fontSize = 14.sp)
            }
        }
    }
}

/** At the bottom of a list: the genres, and the order under them, in one piece of glass. */
@Composable
private fun MugiListBar(names: List<String>, can: List<MugiOrder>, wish: MugiWish, onWish: (MugiWish) -> Unit, onAll: () -> Unit) {
    Column {
        eu.kanade.presentation.components.MugiTagLine(names, wish, onWish, onAll)
        if (can.size > 1) androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
            can.forEach { o ->
                val on = o == wish.order
                Box(
                    Modifier.weight(1f).height(36.dp).then(if (on) Modifier.mugiGlass(androidx.compose.foundation.shape.CircleShape, on = true) else Modifier)
                        .clickable(interactionSource = null, indication = null, role = androidx.compose.ui.semantics.Role.Button) { onWish(wish.copy(order = o)) },
                    contentAlignment = Alignment.Center,
                ) { Text(o.title, color = if (on) eu.kanade.presentation.components.MugiGlass.ink else eu.kanade.presentation.components.MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
    }
}
