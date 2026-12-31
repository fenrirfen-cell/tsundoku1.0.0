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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.MugiShelfRow
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.components.LocalMugiGlass
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiMain
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.library.components.MugiDropUi
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiHomeMix
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTracker
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.source.model.Source
import tachiyomi.presentation.core.components.withToTop
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * A Home you make yourself (owner, Dec 29): empty for new people and for who comes from a Tsundoku backup, and you pick the
 * rows: what, from where, and how it looks. Everyone who had a Home keeps it and can switch in Edit Home.
 */
internal object MugiMyRows {
    /** [from]: a source; null = all of yours; [MugiAniList.ID] = AniList. */
    data class Row(val id: Long, val kind: Kind, val genre: String?, val from: Long?, val look: Look, val novels: Boolean) {
        val name get() = genre ?: nameOf(kind)

        /** Another tracker: [genre] is the name of its list. */
        val tracker get() = MugiTracker.of(from)

        /** What the row's place is asked for. */
        val ask: String? get() = if (tracker != null) (if (novels) "n" else "m") + genre.orEmpty() else genre
    }

    fun nameOf(kind: Kind) = when (kind) {
        Kind.POPULAR, Kind.AL_POPULAR -> "Popular"
        Kind.LATEST -> "Just updated"
        Kind.NEW -> "New series"
        Kind.FINISHED -> "Finished stories"
        Kind.GENRES -> "A genre"
        Kind.AL_TOP -> "Top rated"
        else -> MugiHomeMix.name(kind)
    }

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_home"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val rows = mutableStateOf(read(prefs()?.getString("my_rows", null)))

    fun reload() { rows.value = read(prefs()?.getString("my_rows", null)) }

    fun read(s: String?): List<Row> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                Row(o.getLong("id"), Kind.valueOf(o.getString("k")), o.optString("g").ifEmpty { null }, if (o.has("f")) o.getLong("f") else null, Look.valueOf(o.getString("l")), o.getBoolean("n"))
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun write(all: List<Row>): String = JSONArray(
        all.map { r -> JSONObject().put("id", r.id).put("k", r.kind.name).put("g", r.genre ?: "").put("l", r.look.name).put("n", r.novels).also { o -> r.from?.let { o.put("f", it) } } },
    ).toString()

    private fun set(all: List<Row>) {
        rows.value = all
        prefs()?.edit()?.putString("my_rows", write(all))?.apply()
    }

    fun add(r: Row) = set(rows.value + r)
    fun change(r: Row) = set(rows.value.map { if (it.id == r.id) r else it })
    /** The same row from another place: its books are asked again. */
    fun from(r: Row, id: Long?) {
        if (r.from == id) return
        books.remove(r.id)
        at.remove(r.id)
        prefs()?.edit()?.remove("my_books_${r.id}")?.apply()
        // AniList has its own lists
        val kind = if (id == MugiAniList.ID) Kind.AL_POPULAR else if (r.kind == Kind.AL_POPULAR) Kind.POPULAR else r.kind
        change(r.copy(from = id, kind = kind))
    }

    fun remove(id: Long) {
        set(rows.value.filter { it.id != id })
        books.remove(id)
        at.remove(id)
        prefs()?.edit()?.remove("my_books_$id")?.apply()
    }

    /** One step among the rows of the same side (manga or novels). */
    fun move(id: Long, by: Int) = set(moved(rows.value, id, by))

    fun moved(all: List<Row>, id: Long, by: Int): List<Row> {
        val r = all.firstOrNull { it.id == id } ?: return all
        val side = all.filter { it.novels == r.novels }
        val other = side.getOrNull(side.indexOf(r) + by) ?: return all
        return all.map { if (it.id == r.id) other else if (it.id == other.id) r else it }
    }

    // ---- the books ----

    val books = mutableStateMapOf<Long, List<MugiShelfBook>>()
    private val at = HashMap<Long, Long>()
    private const val KEEP_MS = 15 * 60_000L

    /** Pulled down: all rows of this side at once; AniList is asked one time for all of its rows. */
    suspend fun refresh(novels: Boolean, ids: List<Long>) = coroutineScope {
        MugiDiscoverBooks.fresh()
        val mine = rows.value.filter { it.novels == novels }
        (mine.filter { it.from != MugiAniList.ID } + listOfNotNull(mine.firstOrNull { it.from == MugiAniList.ID }))
            .map { async { runCatching { load(it, ids, again = true) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it } } }.awaitAll()
        Unit
    }

    suspend fun load(r: Row, ids: List<Long>, again: Boolean) {
        if (r.from == MugiAniList.ID) return MugiAniList.load(r.novels, again)
        if (r.id !in books) remembered(r.id)?.let { books[r.id] = it }
        if (!again && System.currentTimeMillis() - (at[r.id] ?: 0L) < KEEP_MS) return
        val from = if (r.from == null) ids else listOf(r.from)
        val found = if (r.kind == Kind.NEW) {
            MugiHomeMix.load(from, r.novels)
            MugiHomeMix.mix(r.novels)?.shelves?.firstOrNull { it.kind == Kind.NEW }?.books.orEmpty()
        } else {
            val lists = coroutineScope { from.map { id -> async { runCatching { MugiShelfFill.list(id, r.kind, r.ask).books }.getOrDefault(emptyList()) } }.awaitAll() }
            if (lists.size == 1) lists[0].take(24) else MugiHomeMix.mixed(lists, HashSet(), 24, popular = r.kind == Kind.POPULAR, least = 1)
        }
        // nothing came: what was there stays, and the next visit asks again
        if (found.isEmpty() && !books[r.id].isNullOrEmpty()) return
        books[r.id] = found
        if (found.isNotEmpty()) {
            at[r.id] = System.currentTimeMillis()
            // books of a tracker aren't written down on the phone as books; its answers are
            if (r.tracker != null) return
            prefs()?.edit()?.putString("my_books_${r.id}", found.joinToString(",") { it.manga.id.toString() })?.apply()
        }
    }

    private suspend fun remembered(id: Long): List<MugiShelfBook>? = withContext(Dispatchers.IO) {
        val get = Injekt.get<GetManga>()
        prefs()?.getString("my_books_$id", null)?.split(",")?.mapNotNull { it.toLongOrNull() }?.mapNotNull { runCatching { get.await(it) }.getOrNull() }?.map { MugiShelfBook(it) }?.ifEmpty { null }
    }

    /** Where a row is from, in words. */
    fun place(r: Row, byId: Map<Long, Source>) = if (r.from == null) "All my sources" else if (r.from == MugiAniList.ID) "AniList" else r.tracker?.title ?: byId[r.from]?.name ?: "Not installed"

    fun shelf(r: Row): MugiShelf = if (r.from == MugiAniList.ID) {
        MugiShelf(r.name, r.kind, r.look, MugiAniList.shelf(r.kind, r.novels)?.books, true)
    } else {
        MugiShelf(r.name, r.kind, r.look, books[r.id], r.kind != Kind.NEW)
    }
}

private val Ink = Color(0xFFF5F6F8)
private val Soft = Color(0xFFB4B5BA)

@Composable
private fun inkHere() = if (LocalMugiGlass.current) MugiGlass.ink else Ink

@Composable
private fun softHere() = if (LocalMugiGlass.current) MugiGlass.soft else Soft

/** Your own rows, one after the other; holding a row's name moves, changes or removes it. */
@Composable
internal fun HomeMine(sources: List<Source>, novels: Boolean, push: (cafe.adriel.voyager.core.screen.Screen) -> Unit) {
    val all by MugiMyRows.rows
    val mine = all.filter { it.novels == novels }
    val ids = sources.map { it.id }
    val byId = remember(sources) { sources.associateBy { it.id } }
    var adding by remember { mutableStateOf<Kind?>(null) }
    var asking by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf<Long?>(null) }
    val onAniList = rememberMugiAniListTap(push)
    val round = MugiDiscoverBooks.round.intValue
    val seenRound = remember { mutableStateOf(round) }
    val open: (tachiyomi.domain.manga.model.Manga) -> Unit = { if (it.source == MugiAniList.ID) onAniList(it) else MugiDropUi.open(it) { push(MangaScreen(it.id, true)) } }
    if (mine.isEmpty()) {
        Empty(sources.isEmpty(), { HomeCard(novels, push) }, { push(MugiSourcesScreen(MugiSourcesScreen.Page.EXTENSIONS)) }, { asking = true }) { adding = it; asking = true }
    } else {
        eu.kanade.presentation.browse.MugiHomeGlow.Of(mine.firstNotNullOfOrNull { MugiMyRows.shelf(it).books?.ifEmpty { null } })
        LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState().withToTop(), contentPadding = PaddingValues(bottom = 196.dp)) {
            if (MugiHomeRows.card.value != eu.kanade.presentation.more.stats.MugiHomeCardKind.OFF) item(key = "card") { HomeCard(novels, push) }
            items(mine, key = { it.id }) { r ->
                LaunchedEffect(r.id, ids, round) { MugiMyRows.load(r, ids, again = round != seenRound.value) }
                val shelf = MugiMyRows.shelf(r)
                val from = MugiMyRows.place(r, byId)
                // no moving animation: at the very top it threw the whole page off the screen for a second (owner's video, Dec 30)
                Column {
                    MugiShelfRow(
                        shelf, novels, MugiShelfActions(onOpen = open, sourceOf = { id: Long -> byId[id] }.takeIf { r.from == null }), line = from, icon = rowIcon(r.from, byId), onHoldTitle = { changing = r.id },
                    ) {
                        if (r.from == MugiAniList.ID) {
                            openMugiAniListRow(r.kind, novels, push)
                        } else {
                            val screen = MugiShelfScreen(r.name, from, r.kind.name, if (r.from == null) ids else listOf(r.from), r.ask, novels)
                            MugiShelfPage.open(screen, shelf.books.orEmpty())
                            push(screen)
                        }
                    }
                    if (shelf.books?.isEmpty() == true) Text("Nothing here right now", color = Soft, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 17.dp, vertical = 4.dp))
                }
            }
            item(key = "add") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(18.dp)).border(1.5.dp, Color(0x38FFFFFF), RoundedCornerShape(18.dp))
                        .clickable(role = Role.Button) { asking = true },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
                    Text("Add another row", color = Ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
    if (asking) AddRow(sources, novels, adding) { asking = false; adding = null }
    mine.firstOrNull { it.id == changing }?.let { r -> ChangeRow(r, mine.indexOf(r) > 0, mine.indexOf(r) < mine.lastIndex) { changing = null } }
}

/** The picture on a row's button: the source's, AniList's, or none for all of them together. */
internal fun rowIcon(from: Long?, byId: Map<Long, Source>): (@Composable () -> Unit)? = when (from) {
    null -> null
    MugiAniList.ID -> { { Icon(androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.brand_anilist), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.fillMaxSize()) } }
    else -> MugiTracker.of(from)?.let { t -> { Icon(androidx.compose.ui.res.painterResource(t.icon), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.fillMaxSize()) } } ?: byId[from]?.let { s -> { SourceIcon(source = s, modifier = Modifier.fillMaxSize()) } }
}

@Composable
internal fun Empty(none: Boolean, top: @Composable () -> Unit, onSources: () -> Unit, onAdd: () -> Unit, onQuick: (Kind) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 130.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        top()
        androidx.compose.foundation.layout.Spacer(Modifier.size(46.dp))
        Box(Modifier.size(210.dp, 128.dp)) {
            Card(-13f, -52, 0xFF0F3D3E, 0xFF58A4A0)
            Card(13f, 52, 0xFF3D1F47, 0xFFD1495B)
            Card(0f, 0, 0xFF1C2B4A, 0xFFE07A5F)
        }
        Text("Make it yours", color = inkHere(), fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp))
        Text(if (none) "First add a source, then pick what goes in here." else "Nothing shows up here by itself.\nYou pick what goes in.", color = softHere(), fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        Main(if (none) "Add sources" else "Add a row", Modifier.padding(top = 20.dp), if (none) onSources else onAdd)
        Text("Or tap one to start", color = softHere(), fontSize = 13.5.sp, modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (none) listOf(Kind.AL_TOP to "Top rated on AniList") else listOf(Kind.POPULAR to "Popular", Kind.LATEST to "Updated", Kind.AL_TOP to "Top rated")).forEach { (k, w) -> Chip(w, false) { onQuick(k) } }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Card(turn: Float, x: Int, a: Long, b: Long) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.align(Alignment.Center).graphicsLayer { translationX = x.dp.toPx(); rotationZ = turn; if (turn == 0f) translationY = -6.dp.toPx() }
            .size(80.dp, 114.dp).clip(shape).background(Brush.verticalGradient(listOf(Color(a), Color(b)))).border(1.dp, Color(0x30FFFFFF), shape),
    )
}

@Composable
private fun Main(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 50.dp).clip(CircleShape).background(if (LocalMugiGlass.current) MugiGlass.main else mugiMain(MugiScreenColors.Accent)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 34.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (LocalMugiGlass.current) MugiGlass.onMain else Color(0xFF17171A), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    if (LocalMugiGlass.current) {
        Box(
            Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { selected = on }.mugiGlassKey(CircleShape, on).padding(horizontal = 15.dp),
            contentAlignment = Alignment.Center,
        ) { Text(text, color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        return
    }
    val accent = MugiScreenColors.Accent
    Box(
        Modifier.heightIn(min = 42.dp).mugiPick(on, CircleShape, accent, MugiIslandLook.Chip).then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, CircleShape))
            .clickable(role = Role.Button, onClick = onClick).semantics { selected = on }.padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) accent else Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

@Composable
private fun Pick(name: String, line: String, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x0DFFFFFF)).clickable(role = Role.Button, onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x12FFFFFF)), contentAlignment = Alignment.Center) { icon() }
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, color = Soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF8D8F96), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Symbol(icon: ImageVector) = Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp))

/** Two questions, then your row as it will look. What was picked shows as a red word; tapping it goes back. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddRow(sources: List<Source>, novels: Boolean, first: Kind?, onDismiss: () -> Unit) {
    val id = remember { System.currentTimeMillis() }
    var kind by remember { mutableStateOf(first) }
    var genre by remember { mutableStateOf<String?>(null) }
    // null = not asked yet
    var from by remember { mutableStateOf<Pair<Long?, String>?>(null) }
    var look by remember { mutableStateOf<Look?>(null) }
    val ids = sources.map { it.id }
    // only one place has these: no question about it
    LaunchedEffect(kind) {
        if (kind == Kind.AL_TOP) from = MugiAniList.ID to "AniList"
        if (kind == Kind.NEW || first != null && kind == first && kind != Kind.AL_TOP) from = null to "All my sources"
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val step = when { kind == null -> 0; kind == Kind.GENRES && genre == null -> 1; from == null -> 2; else -> 3 }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheet, containerColor = MugiIslandLook.Sheet, contentColor = Ink,
    ) {
        // one size for every question, each one from its top; what you do next is always in the same place
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f)) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(androidx.compose.runtime.key(step) { rememberScrollState() }).padding(bottom = 16.dp)) {
            val side = Modifier.padding(horizontal = 16.dp)
            val k = kind
            val place = from
            if (k != null) {
                FlowRow(side.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(genre ?: MugiMyRows.nameOf(k), true) { kind = null; genre = null; from = null; look = null }
                    if (place != null) Chip(place.second, true) { if (k != Kind.AL_TOP && k != Kind.NEW) { from = null; look = null } }
                }
            }
            if (k == null) {
                Column(side) {
                    Ask("What do you want to see?")
                    Pick("Popular", "What most people read now", { Symbol(Icons.Outlined.LocalFireDepartment) }) { kind = Kind.POPULAR }
                    Pick("Just updated", "Books with new chapters", { Symbol(Icons.Outlined.NotificationsNone) }) { kind = Kind.LATEST }
                    Pick("New series", "Books that just started", { Symbol(Icons.Outlined.AutoAwesome) }) { kind = Kind.NEW }
                    Pick("Top rated", "The best scores, from AniList", { Symbol(Icons.Outlined.Star) }) { kind = Kind.AL_TOP }
                    Pick("A genre", "Romance, action, isekai and more", { Symbol(Icons.Outlined.TheaterComedy) }) { kind = Kind.GENRES }
                    Pick("Finished stories", "Nothing to wait for", { Symbol(Icons.Outlined.TaskAlt) }) { kind = Kind.FINISHED }
                }
            } else if (k == Kind.GENRES && genre == null) {
                val names by produceState<List<String>?>(null, ids) {
                    value = withContext(Dispatchers.IO) {
                        ids.flatMap { i -> MugiShelfFill.source(i)?.let { s -> runCatching { MugiShelfFill.genres(s) }.getOrNull() }.orEmpty() }
                            .groupBy { it.lowercase() }.values.sortedByDescending { it.size }.map { it.first() }.take(60)
                    }
                }
                Column(side) {
                    Ask("Which genre?")
                    if (names?.isEmpty() == true) Text("None of your sources has a genre list.", color = Soft, fontSize = 15.sp, modifier = Modifier.padding(vertical = 14.dp))
                    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        names.orEmpty().forEach { g -> Chip(g, false) { genre = g } }
                    }
                }
            } else if (place == null) {
                val able by produceState<List<Source>?>(null, k, genre) {
                    value = withContext(Dispatchers.IO) {
                        sources.filter { s ->
                            val src = MugiShelfFill.source(s.id) ?: return@filter false
                            runCatching { k in MugiShelfFill.has(src) && (genre == null || MugiShelfFill.genres(src).any { it.equals(genre, true) }) }.getOrDefault(false)
                        }
                    }
                }
                Column(side) {
                    Ask("From where?")
                    val list = able
                    if (list != null && list.isEmpty() && k != Kind.POPULAR) Text("None of your sources can show this.", color = Soft, fontSize = 15.sp, modifier = Modifier.padding(vertical = 14.dp))
                    if (list != null && list.size > 1) Pick("All my sources", "Mixed together, no repeats", { Symbol(Icons.Outlined.Layers) }) { from = null to "All my sources" }
                    if (k == Kind.POPULAR) {
                        Pick("AniList", "Finds books, no chapters", {
                            Icon(androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.brand_anilist), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)))
                        }) { kind = Kind.AL_POPULAR; from = MugiAniList.ID to "AniList" }
                    }
                    list?.forEach { s ->
                        Pick(s.name, "Only from here", { Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))) { SourceIcon(source = s, modifier = Modifier.fillMaxSize()) } }) { from = s.id to s.name }
                    }
                }
            } else {
                val shape = look ?: firstLook(k)
                val row = MugiMyRows.Row(id, k, genre, place.first, shape, novels)
                LaunchedEffect(k, genre, place) { MugiMyRows.load(row, ids, again = false) }
                val byId = remember(sources) { sources.associateBy { it.id } }
                Column(side) { Ask("This is your row") }
                MugiShelfRow(MugiMyRows.shelf(row), novels, MugiShelfActions(onOpen = {}, sourceOf = { i: Long -> byId[i] }.takeIf { place.first == null }), line = place.second, icon = rowIcon(place.first, byId)) {}
                if (MugiMyRows.shelf(row).books?.isEmpty() == true) Text("Nothing came back. You can still add it; it's asked again on Home.", color = Soft, fontSize = 14.sp, modifier = side)
            }
        }
        val k = kind
        val place = from
        if (step == 3 && k != null && place != null) {
            val shape = look ?: firstLook(k)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 20.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Looks.forEach { (l, w) -> Chip(w, l == shape) { look = l } } }
                Main("Add to Home", Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    MugiMyRows.add(MugiMyRows.Row(id, k, genre, place.first, shape, novels))
                    // it slides away, it doesn't just vanish
                    scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
                }
            }
        }
        }
    }
}

internal fun firstLook(k: Kind) = when (k) { Kind.POPULAR, Kind.AL_POPULAR -> Look.BIG; Kind.LATEST -> Look.LIST; else -> Look.COVERS }

private val Looks = listOf(Look.BIG to "Big cards", Look.COVERS to "Covers", Look.LIST to "List")

@Composable
private fun Ask(text: String) = Text(text, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangeRow(row: MugiMyRows.Row, up: Boolean, down: Boolean, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MugiIslandLook.Sheet, contentColor = Ink) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Ask(row.name)
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Looks.forEach { (l, w) -> Chip(w, l == row.look) { MugiMyRows.change(row.copy(look = l)) } }
            }
            if (up) Do(Icons.Outlined.ArrowUpward, "Move up") { MugiMyRows.move(row.id, -1) }
            if (down) Do(Icons.Outlined.ArrowDownward, "Move down") { MugiMyRows.move(row.id, 1) }
            Do(Icons.Outlined.DeleteOutline, "Remove this row", true) { MugiMyRows.remove(row.id); onDismiss() }
        }
    }
}

@Composable
private fun Do(icon: ImageVector, text: String, red: Boolean = false, onClick: () -> Unit) {
    val c = if (red) MugiScreenColors.Accent else Ink
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = c, modifier = Modifier.size(22.dp))
        Text(text, color = c, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 14.dp))
    }
}
