package eu.kanade.tachiyomi.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.MugiGenrePick
import eu.kanade.presentation.browse.MugiTrackerIcon
import eu.kanade.presentation.browse.mugiRowIcon
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAniList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiHomeMix
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTracker
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTrackerList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.model.Source

/** This line in the list of Home. */
private const val KEY = "add"

private val Choices = listOf(
    Kind.POPULAR to "Popular", Kind.LATEST to "Just updated", Kind.NEW to "New series", Kind.AL_TOP to "Top rated", Kind.GENRES to "A genre", Kind.FINISHED to "Finished",
)

/** Puts a new row at the end of your own Home: from all your sources, in its usual look. Holding its name changes the rest. */
internal fun mugiAddRow(page: String, all: List<String>, kind: Kind, genre: String?, novels: Boolean, tracker: MugiTracker? = null) {
    val id = System.currentTimeMillis()
    // rows you put in your own order: this one goes behind all of them
    MugiRowSetup.of(page).let { if (it.order.isNotEmpty()) MugiRowSetup.set(page, it.copy(order = all + "r$id")) }
    MugiMyRows.add(MugiMyRows.Row(id, kind, genre, tracker?.id ?: if (kind == Kind.AL_TOP) MugiAniList.ID else null, if (tracker != null) Look.COVERS else firstLook(kind), novels))
}

/** Pure (tested): a book for each of the six, one that belongs there when it's known, and none twice. */
internal fun <T : Any> mugiOnePer(own: List<List<T>>, rest: List<T>, id: (T) -> Any): List<T?> {
    val used = HashSet<Any>()
    val first = own.map { l -> l.firstOrNull { id(it) !in used }?.also { used += id(it) } }
    val left = rest.filter { id(it) !in used }.distinctBy(id).iterator()
    return first.map { it ?: if (left.hasNext()) left.next() else null }
}

/**
 * The end of your own Home (owner-approved picture B, Dec 31): a thin line with a small +. Tapped, the six kinds of rows as
 * round covers; one more tap and the row is there. [shown]: books that are on the page already, for covers.
 */
@Composable
internal fun MugiAddRowLine(list: LazyListState, open: Boolean, onOpen: (Boolean) -> Unit, sources: List<Source>, novels: Boolean, shown: List<MugiShelfBook>, plugin: eu.kanade.tachiyomi.source.CatalogueSource? = null, onAdd: (Kind, String?, MugiTracker?) -> Unit) {
    var genres by remember { mutableStateOf(false) }
    var tracker by remember { mutableStateOf<MugiTracker?>(null) }
    LaunchedEffect(open) { if (open) { genres = false; tracker = null } }
    BackHandler(open) { if (genres) genres = false else if (tracker != null) tracker = null else onOpen(false) }
    // it opens under the line: the page goes up until all of it is above the bar
    val closed = with(androidx.compose.ui.platform.LocalDensity.current) { 60.dp.roundToPx() }
    LaunchedEffect(open, genres, tracker) {
        if (!open) return@LaunchedEffect
        // it grows while it opens, on a slow phone for longer than the animation should take: go along until it's done
        var tall = -1
        var still = 0
        repeat(25) {
            delay(80)
            val info = list.layoutInfo
            val me = info.visibleItemsInfo.firstOrNull { it.key == KEY } ?: return@LaunchedEffect
            // the room under the last row is as high as the bar
            val under = me.offset + me.size - (info.viewportEndOffset - info.afterContentPadding)
            if (under > 0) list.animateScrollBy(under.toFloat())
            if (me.size == tall && under <= 0) still++ else still = 0
            tall = me.size
            // not before it has really grown
            if (still >= 3 && me.size > closed) return@LaunchedEffect
        }
    }
    Column(Modifier.fillMaxWidth()) {
        val turn by animateFloatAsState(if (open) 45f else 0f, label = "plus")
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            val ink = MugiGlass.ink
            Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, ink.copy(alpha = 0.24f)))))
            Box(
                Modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onOpen(!open) }.semantics { contentDescription = if (open) "Close" else "Add a row" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(30.dp).mugiGlassKey(CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.size(18.dp).rotate(turn))
                }
            }
            Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(ink.copy(alpha = 0.24f), Color.Transparent))))
        }
        AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            if (genres) Genres(plugin?.let { listOf(it.id) } ?: sources.map { it.id }) { onAdd(Kind.GENRES, it, null) } else Column {
                Round(sources, novels, shown, plugin) { if (it == Kind.GENRES) genres = true else onAdd(it, null, null) }
                Trackers(novels, shown, tracker, { tracker = if (tracker == it) null else it }) { t, l -> onAdd(l.kind, l.name, t) }
            }
        }
    }
}

@Composable
private fun Round(sources: List<Source>, novels: Boolean, shown: List<MugiShelfBook>, plugin: eu.kanade.tachiyomi.source.CatalogueSource?, onPick: (Kind) -> Unit) {
    val ids = sources.map { it.id }
    LaunchedEffect(ids, novels) { if (ids.isNotEmpty()) MugiHomeMix.load(ids, novels) }
    LaunchedEffect(novels) { MugiAniList.load(novels) }
    val mix = if (plugin != null) emptyList() else MugiHomeMix.mix(novels)?.shelves.orEmpty()
    // a plugin's own popular and new books are on its page already
    val able by produceState(if (plugin == null) Choices else Choices.filter { it.first == Kind.AL_TOP }, plugin?.id) {
        if (plugin != null) value = withContext(Dispatchers.IO) {
            val has = runCatching { MugiShelfFill.has(plugin) }.getOrDefault(emptyList())
            Choices.filter { (k, _) -> k == Kind.AL_TOP || (k == Kind.GENRES || k == Kind.FINISHED) && k in has }
        }
    }
    val top = MugiAniList.shelf(Kind.AL_TOP, novels)?.books.orEmpty()
    val mine = MugiMyRows.rows.value.filter { it.novels == novels }
    val own = able.map { (k, _) ->
        if (k == Kind.AL_TOP) top else mix.filter { it.kind == k }.flatMap { it.books.orEmpty() } + mine.filter { it.kind == k }.flatMap { MugiMyRows.books[it.id].orEmpty() }
    }
    val art = mugiOnePer(own, shown + mix.flatMap { it.books.orEmpty() } + top) { it.manga.id }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        val across = if (maxWidth >= 600.dp) 6 else 3
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            able.withIndex().chunked(across).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { line.forEach { (i, c) -> One(c.first, c.second, art.getOrNull(i), Modifier.weight(1f)) { onPick(c.first) } } }
            }
        }
    }
}

/** The same circles for trackers (owner-approved picture, Dec 31); a tap asks which of its lists, and one more adds the row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Trackers(novels: Boolean, shown: List<MugiShelfBook>, open: MugiTracker?, onOpen: (MugiTracker) -> Unit, onPick: (MugiTracker, MugiTrackerList) -> Unit) {
    val first = MugiTracker.entries.associateWith { t ->
        val books by produceState(emptyList<MugiShelfBook>(), t, novels) { value = MugiShelfFill.list(t.id, Kind.POPULAR, (if (novels) "n" else "m") + t.lists(novels).first().name).books }
        books
    }
    val art = mugiOnePer(MugiTracker.entries.map { first[it].orEmpty() }, shown.asReversed()) { it.manga.title }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
        Text("From your trackers", color = MugiGlass.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp))
        Row(Modifier.fillMaxWidth()) { MugiTracker.entries.forEachIndexed { i, t -> One(Kind.OTHER, t.title, art[i], Modifier.weight(1f), t) { onOpen(t) } } }
        if (open != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 12.dp).mugiGlass(RoundedCornerShape(26.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MugiTrackerIcon(open, 29.dp)
                    Text("Which list?", color = MugiGlass.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
                }
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    open.lists(novels).forEach { l ->
                        Box(Modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onPick(open, l) }, contentAlignment = Alignment.Center) {
                            Box(Modifier.height(36.dp).mugiGlassKey(CircleShape).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(l.name, color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun One(kind: Kind, name: String, book: MugiShelfBook?, modifier: Modifier, tracker: MugiTracker? = null, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 97.dp).fillMaxWidth(0.86f).aspectRatio(1f)) {
            Box(Modifier.fillMaxSize().border(1.4.dp, MugiGlass.ink.copy(alpha = 0.68f), CircleShape).padding(4.dp).clip(CircleShape).background(MugiGlass.line)) {
                if (book != null) AsyncImage(book.manga.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(MugiGlass.base).padding(1.5.dp).clip(CircleShape).background(if (MugiGlass.light) Color.White else Color(0xFF2B2B2E)), contentAlignment = Alignment.Center) {
                if (tracker != null) MugiTrackerIcon(tracker, 27.dp) else Icon(mugiRowIcon(kind, name), contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(15.dp))
            }
        }
        Text(name, color = MugiGlass.ink, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Which genre: four at a time and a search, like the genres row. */
@Composable
private fun Genres(ids: List<Long>, onPick: (String) -> Unit) {
    val names by produceState<List<String>?>(null, ids) { value = withContext(Dispatchers.IO) { mugiGenresFrom(ids) } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).mugiGlass(RoundedCornerShape(26.dp)).padding(bottom = 10.dp)) {
        when (val n = names) {
            null -> Spacer(Modifier.fillMaxWidth().height(98.dp))
            else -> if (n.isEmpty()) Text("None of your sources has a genre list.", color = MugiGlass.soft, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)) else MugiGenrePick("Which genre?", n, onPick)
        }
    }
}

internal fun mugiGenresFrom(ids: List<Long>): List<String> =
    ids.flatMap { i -> MugiShelfFill.source(i)?.let { s -> runCatching { MugiShelfFill.genres(s) }.getOrNull() }.orEmpty() }
        .groupBy { it.lowercase() }.values.sortedByDescending { it.size }.map { it.first() }.take(60)
