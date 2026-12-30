package eu.kanade.presentation.more

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiReadGlassCover
import androidx.compose.ui.draw.drawWithCache
import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.firstOrNull
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.interactor.GetLibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/*
 * Atlas expansion on the Library side (inside Reading Atlas, regular Library only): Universe, Story Bridge,
 * Story Memory and a reading Catch-Up Planner for one book. Everything comes from data Reading Atlas
 * already has (AniList relations of books linked through Tracking) and the book's own chapters on this
 * phone. Secret Library books never reach Reading Atlas, so they never reach these pages.
 */

/** One related work as AniList states it (Reading Atlas item, kept small). */
data class AtlasPlusWork(
    val id: Int,
    val malId: Int?,
    val title: String,
    val cover: String?,
    val anime: Boolean,
    val format: String?,
    /** Sequel, Prequel, Side story, Spin-off, Adaptation, Alternative version … */
    val relation: String,
    val status: String?,
    /** As stated: "2027", "Mar 2027", "2027-03-14". */
    val dateText: String?,
    val units: String?,
    /**
     * The work's identity with its catalog: "al:123" (AniList), "mal:…", "mu:…". [id] is only a list key for works
     * AniList doesn't list (negative); use [aniListId] for anything that talks to AniList.
     */
    val ref: String = if (id > 0) "al:$id" else "",
) {
    /** The AniList id, or null when the work isn't on AniList — never pass [id] itself to AniList. */
    val aniListId: Int? get() = id.takeIf { it > 0 && (ref.isEmpty() || ref.startsWith("al:")) }
}

private object P {
    val Bg get() = eu.kanade.presentation.components.MugiIslandLook.base()
    val Text get() = eu.kanade.presentation.components.MugiScreenColors.Ivory
    val Muted get() = eu.kanade.presentation.components.MugiScreenColors.Secondary
    val Border get() = if (eu.kanade.presentation.components.MugiGlass.settings) eu.kanade.presentation.components.MugiGlass.line else Color(0xFF313133)
    val Accent get() = eu.kanade.presentation.components.MugiScreenColors.Mark
    val OnAccent get() = eu.kanade.presentation.components.MugiScreenColors.OnMark
    val Warn get() = if (eu.kanade.presentation.components.MugiGlass.light) Color(0xFF8A5200) else Color(0xFFFFB547)
    val Glass get() = if (eu.kanade.presentation.components.MugiGlass.settings) eu.kanade.presentation.components.MugiIslandLook.Card else Brush.verticalGradient(listOf(Color(0xE8272729), Color(0xF0151517)))
    val Edge = Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x12FFFFFF), Color(0x0AFFFFFF)))
}

private enum class PlusPage { UNIVERSE, BRIDGE, MEMORY, PLAN }

internal fun statusText(s: String?): String? = when (s) {
    "FINISHED" -> "Finished"; "RELEASING" -> "Releasing"; "NOT_YET_RELEASED" -> "Not released yet"
    "CANCELLED" -> "Cancelled"; "HIATUS" -> "On hiatus"; else -> null
}

/** The row of actions under a book in Reading Atlas. */
@Composable
fun ReadingAtlasActions(mangaId: Long, aniListId: Int, title: String, works: List<AtlasPlusWork>) {
    var page by remember { mutableStateOf<PlusPage?>(null) }
    val anime = works.filter { it.anime }
    // the Atlas tools as glass tiles, two per row (Atlas reference)
    val tools = buildList {
        add(Triple("Universe", "Explore the full world") { page = PlusPage.UNIVERSE })
        add(Triple("Story Memory", "Your story so far") { page = PlusPage.MEMORY })
        if (anime.isNotEmpty()) add(Triple("Story Bridge", "Compare adaptations") { page = PlusPage.BRIDGE })
        add(Triple("Planner", "Plan your catch-up") { page = PlusPage.PLAN })
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tools.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (t, sub, go) ->
                    Column(
                        Modifier.weight(1f).defaultMinSize(minHeight = 56.dp).plusGlass(radius = 16.dp)
                            .clickable(role = Role.Button, onClickLabel = "Open $t", onClick = go).padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(t + "  ›", color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(sub, color = P.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    when (page) {
        PlusPage.UNIVERSE -> PlusUniverse(title, works) { page = null }
        PlusPage.BRIDGE -> PlusBridge(mangaId, aniListId, title, anime) { page = null }
        PlusPage.MEMORY -> PlusMemory(mangaId, aniListId, title) { page = null }
        PlusPage.PLAN -> PlusPlan(mangaId, title) { page = null }
        null -> {}
    }
}

/** Opens one Reading Atlas tool page for a book directly (Reading Assistant). Same pages, same spoiler rules. */
@Composable
fun ReadingAtlasToolPage(tool: ReadingTool, mangaId: Long, aniListId: Int, title: String, works: List<AtlasPlusWork>, onBack: () -> Unit) {
    when (tool) {
        ReadingTool.UNIVERSE -> PlusUniverse(title, works, onBack)
        ReadingTool.BRIDGE -> PlusBridge(mangaId, aniListId, title, works.filter { it.anime }, onBack)
        ReadingTool.MEMORY -> PlusMemory(mangaId, aniListId, title, onBack)
        ReadingTool.PLAN -> PlusPlan(mangaId, title, onBack)
        ReadingTool.ATLAS -> onBack()
    }
}

@Composable
private fun PlusChip(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label, color = P.Text, fontSize = 12.sp, maxLines = 1,
        modifier = Modifier.defaultMinSize(minHeight = 40.dp).plusGlass(radius = 20.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

@Composable
private fun PlusPageFrame(title: String, subtitle: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        eu.kanade.presentation.components.MugiToTopHost(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(P.Bg).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).plusGlass(radius = 24.dp).clickable(onClickLabel = "Back", onClick = onBack), contentAlignment = Alignment.Center) {
                    Text("←", color = P.Text, fontSize = 22.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = P.Text, fontWeight = FontWeight.Bold, fontSize = 24.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(subtitle, color = P.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxSize(), content = content)
            }
        }
        }
    }
}

@Composable
private fun PlusNote(text: String, color: Color = P.Muted) {
    Text(text, color = color, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

@Composable
private fun PlusButton(label: String, filled: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.defaultMinSize(minHeight = 48.dp)
            .then(if (filled && enabled) Modifier.plusGlass(selected = true, radius = 24.dp) else if (filled) Modifier.clip(shape).background(P.Accent.copy(alpha = 0.35f)) else Modifier.plusGlass(radius = 24.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (filled) P.OnAccent else P.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
}

private fun Context.activity(): Activity? = generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** Opens an anime's details page in Cinema by its exact public ids (AniList, or MyAnimeList when AniList lacks it); nothing about the book goes along. */
private fun watch(context: Context, w: AtlasPlusWork) {
    val a = context.activity() ?: return
    val al = w.aniListId
    if (al != null) {
        eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle?.invoke(a, al, w.malId, w.format == "Movie", w.title, w.cover)
        return
    }
    // not on AniList: only an exact catalog id (never a title search, never the list key)
    val ids = listOfNotNull(w.ref.takeIf { it.startsWith("mal:") }?.let { "mal" to it.removePrefix("mal:") } ?: w.malId?.let { "mal" to it.toString() }).toMap()
    if (ids.isNotEmpty()) eu.kanade.tachiyomi.EmbeddedHost.openWatchIds?.invoke(a, ids, w.format == "Movie", w.title, w.cover)
}

@Composable
private fun WorkRow(w: AtlasPlusWork, onFind: () -> Unit, onWatch: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).plusGlass(radius = 16.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp, 80.dp).clip(RoundedCornerShape(10.dp)).background(P.Bg)) {
            if (w.cover != null) AsyncImage(model = w.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().mugiReadGlassCover(true, 10.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(w.title, color = P.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(w.relation, if (w.anime) "Anime" else null, w.format, w.dateText, w.units, statusText(w.status)).distinct().joinToString(" · "), color = P.Muted, fontSize = 11.sp, maxLines = 2)
        }
        val (label, action) = if (w.anime) "Watch" to onWatch else "Find" to onFind
        if (action != null) Text(
            label, color = P.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "$label ${w.title}", onClick = action).padding(12.dp),
        )
    }
}

/* ───────────── Universe (reading side): this book's related works, grouped ───────────── */

@Composable
private fun PlusUniverse(title: String, works: List<AtlasPlusWork>, onBack: () -> Unit) {
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    PlusPageFrame("Universe", title, onBack) {
        LazyColumn(state = tachiyomi.presentation.core.components.rememberToTopList(), contentPadding = PaddingValues(bottom = 32.dp)) {
            val groups = listOf(
                "Story" to works.filter { !it.anime && (it.relation == "Sequel" || it.relation == "Prequel" || it.relation == "Main story") },
                "Side stories & spin-offs" to works.filter { !it.anime && (it.relation == "Side story" || it.relation == "Spin-off") },
                "Other versions" to works.filter { !it.anime && it.relation == "Alternative version" },
                "Adaptations" to works.filter { it.anime },
            ).filter { it.second.isNotEmpty() }
            item { PlusHero(works.firstOrNull { it.cover != null }?.cover, title, "${works.size} related ${if (works.size == 1) "work" else "works"} in this universe") }
            item { PlusLegend() }
            if (groups.isEmpty()) item { PlusNote("AniList lists no related works for this book.") }
            groups.forEach { (name, list) ->
                item(key = "g-$name") {
                    Text("$name (${list.size})", color = P.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp))
                    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(list.size, key = { "w-${list[it].id}" }) { i ->
                            val w = list[i]
                            val action: (() -> Unit)? = if (w.anime) {
                                if (eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle != null) ({ watch(context, w) }) else null
                            } else ({ onBack(); findInSources(scope, context, navigator, w.title, w.aniListId, w.ref, w.format == "Novel" || w.format == "NOVEL" || w.format == "Light Novel", w.status) })
                            PlusArtCard(w, action)
                        }
                    }
                }
            }
            item { PlusNote("From AniList relations (one source). A relationship list isn't a reading order. Tap a book to find it in your sources; an anime opens in Cinema.") }
        }
    }
}

/** Kit hero: the artwork band with the title over it (public catalog art only). */
@Composable
private fun PlusHero(art: String?, title: String, subtitle: String) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(150.dp).plusGlass(radius = 22.dp, frosted = true)) {
        if (art != null) AsyncImage(model = art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color(0xF20E0E10))))
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color(0xFFD5D9E0), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun relColor(rel: String, anime: Boolean): Color = when {
    anime -> Color(0xFF85E5AD)
    rel == "Main story" -> Color(0xFF6EE7C8)
    rel == "Sequel" -> Color(0xFFB9A4FF)
    rel == "Prequel" -> Color(0xFFD7A8FF)
    else -> Color(0xFFFFCF86)
}

@Composable
private fun PlusLegend() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).plusGlass(radius = 16.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("Main story" to false, "Sequel" to false, "Prequel" to false, "Adaptation" to true, "Extras" to false).forEach { (l, a) ->
            Box(Modifier.size(9.dp).clip(CircleShape).background(relColor(l, a)))
            Text(" $l   ", color = P.Text, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** Kit node card: artwork, relation badge, title over a soft fade; Find (book) or Watch (anime). */
@Composable
private fun PlusArtCard(w: AtlasPlusWork, onClick: (() -> Unit)?) {
    Column(Modifier.width(118.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.70f).plusGlass(radius = 14.dp)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = (if (w.anime) "Watch " else "Find ") + w.title, onClick = onClick) else Modifier),
        ) {
            if (w.cover != null) AsyncImage(model = w.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().mugiReadGlassCover(true, 14.dp))
            Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xE6121519))))
            Text(
                if (w.anime) "Adaptation" else w.relation, color = Color(0xFF121214), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(50)).background(relColor(w.relation, w.anime)).padding(horizontal = 7.dp, vertical = 2.dp),
            )
            Text(
                if (w.anime) "Watch" else "Find", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            )
        }
        Text(w.title, color = P.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text(listOfNotNull(w.format, w.dateText?.take(4), statusText(w.status)).joinToString(" · "), color = P.Muted, fontSize = 10.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/* ───────────── Story Bridge: book → anime adaptation ───────────── */

@Composable
private fun PlusBridge(mangaId: Long, aniListId: Int, title: String, anime: List<AtlasPlusWork>, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_atlas_x_read"), Context.MODE_PRIVATE) }
    // cited points where each adaptation stops in this book (MugiVerse Story Intelligence dataset, shared with Cinema)
    var points by remember { mutableStateOf<List<StoryPoint>>(emptyList()) }
    var coverage by remember { mutableStateOf<Pair<String?, String?>?>(null) }
    val kbPrefs = remember { context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_kb2"), Context.MODE_PRIVATE) }
    var muOn by remember { mutableStateOf(kbPrefs.getBoolean("mu_lookups", false)) }
    // both fill in after the page is already showing; neither waits for the other
    LaunchedEffect(aniListId) {
        points = withContext(Dispatchers.IO) { runCatching { MugiKnowledge.pointsForBook(context, aniListId) }.getOrDefault(emptyList()) }
    }
    LaunchedEffect(aniListId, muOn) {
        coverage = if (!muOn) null else withContext(Dispatchers.IO) { runCatching { MugiKnowledge.coverage(context, aniListId) }.getOrNull() }
    }
    PlusPageFrame("Story Bridge", title, onBack) {
        LazyColumn(state = tachiyomi.presentation.core.components.rememberToTopList(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { PlusHero(anime.firstOrNull { it.cover != null }?.cover, title, "From the book to its adaptations") }
            item {
                Text("Adaptation comparison", color = P.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp))
                androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(anime.size, key = { "c-${anime[it].id}" }) { i ->
                        val w = anime[i]
                        PlusArtCard(w, if (eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle != null) ({ watch(context, w) }) else null)
                    }
                }
            }
            item { Text("Where to pick up", color = P.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 2.dp)) }
            anime.forEach { w ->
                item(key = "b-${w.id}") {
                    val key = "note_${mangaId}_${w.id}"
                    var note by remember { mutableStateOf(prefs.getString(key, null)) }
                    var editing by remember { mutableStateOf(false) }
                    var draft by remember { mutableStateOf(note ?: "") }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).plusGlass(radius = 18.dp).padding(12.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(Modifier.size(72.dp, 104.dp).clip(RoundedCornerShape(10.dp)).background(P.Bg)) {
                                if (w.cover != null) AsyncImage(model = w.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(w.title, color = P.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(w.relation, w.format, w.dateText, w.units, statusText(w.status)).joinToString(" · "), color = P.Muted, fontSize = 12.sp)
                                Spacer(Modifier.height(4.dp))
                                val point = points.firstOrNull { it.anime == w.id }
                                if (point != null) {
                                    Text(
                                        "The anime covers up to " + listOfNotNull(point.volume?.let { "Vol. $it" }, point.chapter?.let { "Ch. $it" }).joinToString(", "),
                                        color = P.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    )
                                    Text("${point.confidence} · MugiVerse Knowledge Base · " + point.citations.firstOrNull().orEmpty(), color = P.Muted, fontSize = 10.sp, maxLines = 2)
                                } else Text(
                                    "Adaptation found · continuation point unknown", color = P.Warn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, P.Warn.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (note != null && !editing) {
                            Text("Your note (not from a source): $note", color = P.Text, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                            Text("Doesn't change any progress", color = P.Muted, fontSize = 11.sp)
                        }
                        if (editing) OutlinedTextField(
                            value = draft, onValueChange = { draft = it.take(120) }, singleLine = true,
                            label = { Text("Where the anime picks up (e.g. Season 2, Ep 1)") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = P.Text, unfocusedTextColor = P.Text, focusedBorderColor = P.Accent, unfocusedBorderColor = P.Border,
                                focusedLabelColor = P.Accent, unfocusedLabelColor = P.Muted, cursorColor = P.Accent,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (editing) {
                                PlusButton("Save note", true, Modifier.weight(1f), enabled = draft.isNotBlank()) {
                                    prefs.edit().putString(key, draft.trim()).apply(); note = draft.trim(); editing = false
                                }
                                PlusButton("Cancel", false, Modifier.weight(1f)) { editing = false }
                            } else {
                                PlusButton("Watch the adaptation", true, Modifier.weight(1f), enabled = eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle != null) { watch(context, w) }
                                PlusButton(if (note == null) "Add your note" else "Edit note", false, Modifier.weight(1f)) { draft = note ?: ""; editing = true }
                            }
                        }
                        if (note != null && !editing) Text(
                            "Remove note", color = P.Muted, fontSize = 12.sp,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { prefs.edit().remove(key).apply(); note = null }.padding(8.dp),
                        )
                    }
                }
            }
            coverage?.let { (a, b) ->
                item { PlusNote("MangaUpdates notes the anime covers " + listOfNotNull(a, b).joinToString(" – ") + " (community-edited; which adaptation or season isn't stated).", P.Text) }
            }
            item {
                Text(
                    if (muOn) "MangaUpdates notes: on · Turn off" else "MangaUpdates notes: off · Turn on",
                    color = eu.kanade.presentation.components.MugiAccent.now, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) {
                        muOn = !muOn; kbPrefs.edit().putBoolean("mu_lookups", muOn).apply()
                    }.padding(8.dp),
                )
                PlusNote("When on, this page asks MangaUpdates for its \"anime covers chapters X–Y\" note for this one series. Only the public series ID is sent, but the request tells MangaUpdates which title you opened. Everything else comes from the general data download that every user gets, and is matched on this phone.")
            }
            if (anime.size > 1) item { PlusNote("Several adaptations exist: they can cover different parts, cut or reorder material, or add original episodes.") }
            item {
                PlusNote(
                    "Links: AniList relations · Community (one source). A point is shown only when the MugiVerse Knowledge Base has a " +
                        "reviewed, cited entry; otherwise it says unknown. Opening the anime sends only its public AniList id to Cinema.",
                )
            }
        }
    }
}

/* ───────────── Story Memory (reading): where you stopped; no invented recap ───────────── */

private data class ReadMemory(
    val lastRead: String?, val read: Int, val total: Int, val unreadAfter: Int, val volume: Int? = null,
    /** Volume summaries you may see: only volumes whose every chapter you've read (VolumeRecapRules). */
    val recaps: List<MugiKnowledge.WikiVolume> = emptyList(),
    val wikiPages: List<Pair<String, Long?>> = emptyList(),
    val hiddenAfter: Int = 0,
)

@Composable
private fun PlusMemory(mangaId: Long, aniListId: Int, title: String, onBack: () -> Unit) {
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    val context = LocalContext.current
    var m by remember { mutableStateOf<ReadMemory?>(null) }
    LaunchedEffect(mangaId) {
        m = withContext(Dispatchers.IO) {
            runCatching {
                val chapters = Injekt.get<GetChaptersByMangaId>().await(mangaId).sortedBy { it.chapterNumber }
                val last = chapters.filter { it.read }.maxByOrNull { it.chapterNumber }
                // whole chapter numbers in your copy → read or not (half chapters like 10.5 don't decide a volume)
                val byNumber = HashMap<Int, Boolean>()
                chapters.filter { it.chapterNumber > 0 && it.chapterNumber % 1.0 == 0.0 }.forEach { c ->
                    val n = c.chapterNumber.toInt(); byNumber[n] = (byNumber[n] ?: true) && c.read
                }
                val wiki = if (aniListId > 0 && last != null) MugiKnowledge.wikiVolumes(context, aniListId) else null
                val finished = if (wiki == null) emptySet() else VolumeRecapRules.finishedVolumes(
                    byNumber, MugiKnowledge.volumeBounds(context, aniListId),
                    wiki.volumes.mapNotNull { v -> v.chapters?.let { v.volume to it } }.toMap(),
                ).toSet()
                ReadMemory(
                    last?.name, chapters.count { it.read }, chapters.size, chapters.count { !it.read && last != null && it.chapterNumber > last.chapterNumber },
                    last?.takeIf { aniListId > 0 && it.chapterNumber > 0 }?.let { MugiKnowledge.volumeOf(context, aniListId, it.chapterNumber) },
                    recaps = wiki?.volumes.orEmpty().filter { it.volume in finished },
                    wikiPages = wiki?.pages.orEmpty(),
                    hiddenAfter = wiki?.volumes.orEmpty().count { it.volume !in finished },
                )
            }.getOrNull()
        }
    }
    PlusPageFrame("Story Memory", title, onBack) {
        val r = m
        // scrolls on its own (bounded by weight) now that the full cast can be shown here
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(12.dp).plusGlass(radius = 18.dp).padding(14.dp)) {
            Text("Your story so far", color = P.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(r?.lastRead?.let { "Last chapter read: $it" } ?: "No chapters read yet", color = P.Text, fontSize = 15.sp)
            if (r != null && r.total > 0) {
                val f = r.read.toFloat() / r.total
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(Color(0xFF404042))) {
                        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(P.Accent))
                    }
                    Text("  ${(f * 100).toInt()}%", color = P.Text, fontSize = 13.sp)
                }
                Text("${r.read} of ${r.total} chapters read · ${r.unreadAfter} after where you stopped", color = P.Muted, fontSize = 12.sp)
            }
            Text("🛡 Spoiler Shield active · nothing beyond what you've read", color = Color(0xFF6EE7A8), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
            if (r?.volume != null) Text("That chapter is in volume ${r.volume} (Dango community mapping)", color = P.Muted, fontSize = 12.sp)
            Text("From this book's chapters on this phone; never changed here.", color = P.Muted, fontSize = 11.sp)
        }
        if (r != null && r.recaps.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).plusGlass(radius = 18.dp).padding(14.dp)) {
                Text("Volume recaps", color = P.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Only volumes whose every chapter you've read.", color = P.Muted, fontSize = 12.sp)
                r.recaps.forEach { v ->
                    Text("Volume ${v.volume}", color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    Text(v.summary, color = P.Text, fontSize = 13.sp)
                }
                if (r.hiddenAfter > 0) Text("${r.hiddenAfter} more volume summaries are hidden until you've read them.", color = P.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                r.wikiPages.forEach { (t, rev) ->
                    Text(
                        "From Wikipedia: \"$t\" (CC BY-SA 4.0; markup removed). Open the article",
                        color = P.Accent, fontSize = 11.sp,
                        modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(6.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button) {
                            uri.openUri("https://en.wikipedia.org/w/index.php?title=" + java.net.URLEncoder.encode(t.replace(' ', '_'), "UTF-8") + (rev?.let { "&oldid=$it" } ?: ""))
                        }.padding(vertical = 8.dp),
                    )
                }
                Text("Licence: creativecommons.org/licenses/by-sa/4.0", color = P.Muted, fontSize = 11.sp)
            }
        } else PlusNote(
            if (r != null && r.hiddenAfter > 0) "Volume summaries appear once you've read every chapter of a volume (${r.hiddenAfter} hidden for now)."
            else "Recap unavailable: no connected source gives a summary for this book yet, and Atlas never writes or guesses one.",
        )
        // owner request Dec 18: an option to see the characters early (asks first, may spoil)
        MugiAllCharacters(
            mangaId, aniListId.takeIf { it > 0 }, P.Text, P.Muted, P.Accent,
            Modifier.padding(12.dp).plusGlass(radius = 18.dp).padding(14.dp),
        )
        }
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            PlusButton("▶  Resume reading", true, Modifier.fillMaxWidth().height(56.dp)) { onBack(); navigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(mangaId)) }
        }
    }
}

/* ───────────── reading Catch-Up Planner: your own minutes per chapter, labelled as an estimate ───────────── */

@Composable
private fun PlusPlan(mangaId: Long, title: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_atlas_x_read"), Context.MODE_PRIVATE) }
    var unread by remember { mutableStateOf<Int?>(null) }
    var isNovel by remember { mutableStateOf(false) }
    var cover by remember { mutableStateOf<String?>(null) }
    var readCount by remember { mutableStateOf(0) }
    LaunchedEffect(mangaId) {
        withContext(Dispatchers.IO) {
            runCatching {
                val lm = Injekt.get<GetLibraryManga>().await().firstOrNull { it.manga.id == mangaId }
                unread = lm?.let { (it.totalChapters - it.readCount).toInt().coerceAtLeast(0) }
                readCount = lm?.readCount?.toInt() ?: 0
                // the book's own cover only if it's a web address (never a local file path in this view)
                cover = lm?.manga?.thumbnailUrl?.takeIf { it.startsWith("http") }
                isNovel = lm?.manga?.isNovel == true
            }
        }
    }
    var perChapter by remember { mutableIntStateOf(prefs.getInt("plan_ch_$mangaId", -1)) }
    var perDay by remember { mutableIntStateOf(prefs.getInt("plan_day_$mangaId", 30)) }
    val chapterMin = if (perChapter > 0) perChapter else if (isNovel) 12 else 5
    PlusPageFrame("Catch-Up Planner", title, onBack) {
        LazyColumn(state = tachiyomi.presentation.core.components.rememberToTopList(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                val u = unread
                PlusHero(cover, title, if (u == null) "Looking at the book…" else "$u unread · $readCount read")
                if (u != null && u + readCount > 0) {
                    val f = readCount.toFloat() / (u + readCount)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(Color(0xFF404042))) {
                            Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(P.Accent))
                        }
                        Text("  ${(f * 100).toInt()}%", color = P.Text, fontSize = 13.sp)
                    }
                }
                Text("Your goal", color = P.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp))
            }
            item {
                PlanStepper("Time per day", "$perDay min", { perDay = (perDay - 5).coerceAtLeast(5); prefs.edit().putInt("plan_day_$mangaId", perDay).apply() }) {
                    perDay = (perDay + 5).coerceAtMost(600); prefs.edit().putInt("plan_day_$mangaId", perDay).apply()
                }
                PlanStepper("Your estimate per chapter", "$chapterMin min", { perChapter = (chapterMin - 1).coerceAtLeast(1); prefs.edit().putInt("plan_ch_$mangaId", perChapter).apply() }) {
                    perChapter = (chapterMin + 1).coerceAtMost(120); prefs.edit().putInt("plan_ch_$mangaId", perChapter).apply()
                }
            }
            item {
                val u = unread
                val text = when {
                    u == null -> "Looking at the book…"
                    u == 0 -> "You're caught up on the chapters this phone knows about."
                    chapterMin > perDay -> "One chapter (your estimate: $chapterMin min) is longer than $perDay min a day. Raise your daily time to plan it."
                    else -> {
                        val perDayCh = perDay / chapterMin
                        val days = (u + perDayCh - 1) / perDayCh
                        val total = u * chapterMin
                        val finish = java.time.LocalDate.now().plusDays((days - 1).toLong())
                        "$u unread chapters × $chapterMin min = about ${total / 60} h ${total % 60} m. At $perDayCh ${if (perDayCh == 1) "chapter" else "chapters"} " +
                            "($perDay min) a day that's $days ${if (days == 1) "day" else "days"}, finishing ${finish.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)}, ${finish.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)} ${finish.dayOfMonth}."
                    }
                }
                Column(Modifier.fillMaxWidth().padding(12.dp).plusGlass(radius = 18.dp).padding(14.dp)) {
                    Text(text, color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                PlusNote(
                    "Minutes per chapter are your own estimate (no source records reading length); change it to match how you read. " +
                        "A plan never marks chapters read. New chapters that arrive later aren't included until they show up in the book.",
                )
            }
        }
    }
}

@Composable
private fun PlanStepper(title: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = P.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Box(Modifier.size(48.dp).clip(CircleShape).border(1.dp, P.Border, CircleShape).clickable(role = Role.Button, onClickLabel = "Less", onClick = minus).semantics { contentDescription = "Less: $title" }, contentAlignment = Alignment.Center) {
            Text("−", color = P.Text, fontSize = 20.sp)
        }
        Text(value, color = P.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(48.dp).clip(CircleShape).border(1.dp, P.Border, CircleShape).clickable(role = Role.Button, onClickLabel = "More", onClick = plus).semantics { contentDescription = "More: $title" }, contentAlignment = Alignment.Center) {
            Text("+", color = P.Text, fontSize = 20.sp)
        }
    }
}

/* ───────────── Reading Radar row (in Reading Atlas) ───────────── */

/**
 * Find: looks for the work in your installed sources by all its known titles (KB + AniList names), then opens your
 * Library copy or the one checked source result; otherwise a normal search with the title that worked best.
 * The answer is kept for the status labels ([MugiSourceFind.cached]).
 */
fun findInSources(
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    navigator: cafe.adriel.voyager.navigator.Navigator?,
    title: String,
    aniListId: Int?,
    ref: String,
    novel: Boolean,
    releaseStatus: String? = null,
) {
    scope.launch {
        android.widget.Toast.makeText(context, "Looking for “$title” in your sources…", android.widget.Toast.LENGTH_SHORT).show()
        val work = withContext(Dispatchers.IO) { sourceWork(context, title, aniListId, ref, novel, releaseStatus) }
        // opens the first verified match as soon as a source gives it, instead of waiting for every source
        var r: MugiSourceFind.Result? = null
        var id: Long? = null
        runCatching {
            kotlinx.coroutines.withTimeoutOrNull(25_000) {
                MugiSourceFind.checkFlow(context, work).firstOrNull { partial ->
                    r = partial
                    partial.state == MugiSourceFind.State.IN_LIBRARY || partial.hits.any { it.verified }
                }
            }
        }
        r?.let { last -> id = withContext(Dispatchers.IO) { MugiSourceFind.openableMangaId(last) } }
        if (id != null) {
            navigator?.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(id))
            return@launch
        }
        val last = r
        last?.let { android.widget.Toast.makeText(context, it.state.label, android.widget.Toast.LENGTH_SHORT).show() }
        val q = last?.bestQuery ?: title
        navigator?.push(
            if (novel) eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchScreen(q)
            else eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen(q),
        )
    }
}

/** The work as Find sees it: catalog identity, every known title (KB, AniList), authors. */
suspend fun sourceWork(context: Context, title: String, aniListId: Int?, ref: String, novel: Boolean, releaseStatus: String? = null): MugiSourceFind.Work {
    val al = aniListId?.takeIf { it > 0 }
    val kb = al?.let { runCatching { MugiKnowledge.titleWork(context, it) }.getOrNull() }
    val live = al?.let { runCatching { MugiCatalogs.anilist(null, it.toLong(), novel = null).hits.firstOrNull() }.getOrNull() }
    val names = (listOf(title) + live?.names.orEmpty() + kb?.names.orEmpty()).filter { it.isNotBlank() }.distinct()
    val ids = buildMap {
        al?.let { put("al", it.toString()) }
        ref.split(':', limit = 2).takeIf { it.size == 2 && it[0] != "title" && it[0] != "al" }?.let { put(it[0], it[1]) }
    }
    return MugiSourceFind.Work(
        key = ref.ifEmpty { al?.let { "al:$it" } ?: "title:$title" }, title = title, names = names,
        authors = (live?.staff.orEmpty() + kb?.staff.orEmpty()).distinct(), ids = ids, novel = novel,
        kind = live?.kind ?: kb?.kind, releaseStatus = releaseStatus,
    )
}

@Composable
fun ReadingRadarRow(bookTitle: String, w: AtlasPlusWork) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
    Column {
        Text(bookTitle, color = P.Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 16.dp, top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        WorkRow(
            w,
            onFind = { findInSources(scope, context, navigator, w.title, w.aniListId, w.ref, w.format == "Novel" || w.format == "NOVEL" || w.format == "Light Novel", w.status) },
            onWatch = if (eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle != null) ({ watch(context, w) }) else null,
        )
    }
}

/** One reviewed point: the anime [anime] (AniList) ends at this chapter of the book. */
data class StoryPoint(val anime: Int, val afterEpisode: Int?, val chapter: String?, val volume: String?, val confidence: String, val citations: List<String>)

/**
 * Reading side of the MugiVerse Knowledge Base (github.com/fenrirfen-cell/mugiverse-kb), the same public
 * files Cinema reads. Index checked at most every 12 h and only from Reading Atlas pages; shards downloaded only
 * when their sha256 changed, verified, kept offline; an older index version is refused (rollback protection).
 * Nothing about the Library is sent: only public files are requested.
 */
object MugiKnowledge {
    private const val BASE = "https://raw.githubusercontent.com/fenrirfen-cell/mugiverse-kb/main/dist/v1/"
    private val parsed = HashMap<String, kotlinx.serialization.json.JsonElement>()

    private fun http(url: String): String? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.network.NetworkHelper>().client
            .newCall(eu.kanade.tachiyomi.network.GET(url)).execute().use { r -> if (r.isSuccessful) r.body.string() else null }
    }.getOrNull()

    private fun sha256(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun obj(text: String?) = text?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) as kotlinx.serialization.json.JsonObject }.getOrNull() }

    /** A usable index: schema 1, a version, and a 64-hex sha256 for every shard. */
    private fun indexOk(o: kotlinx.serialization.json.JsonObject?): Boolean = o != null &&
        o["schema"]?.jsonPrimitive?.intOrNull == 1 && o["version"]?.jsonPrimitive?.intOrNull != null &&
        (o["files"] as? kotlinx.serialization.json.JsonObject)?.values?.all {
            (it as? kotlinx.serialization.json.JsonObject)?.get("sha256")?.jsonPrimitive?.contentOrNull?.length == 64
        } == true

    private fun shapeOk(name: String, el: kotlinx.serialization.json.JsonElement): Boolean = when (name) {
        "ids.json" -> (el as? kotlinx.serialization.json.JsonObject)?.let { it["anime"] is kotlinx.serialization.json.JsonObject && it["manga"] is kotlinx.serialization.json.JsonObject } == true
        "continuations.json", "episodes.json", "placements.json" -> el is kotlinx.serialization.json.JsonArray
        // AniList id → manga / manhwa / manhua / novel / oneshot (Dango, MIT); optional until the owner merges it
        "types.json" -> (el as? kotlinx.serialization.json.JsonObject)?.let { o ->
            (o["types"] as? kotlinx.serialization.json.JsonObject ?: o).values.all { v -> (v as? kotlinx.serialization.json.JsonPrimitive)?.isString == true }
        } == true
        else -> el is kotlinx.serialization.json.JsonObject
    }

    /**
     * One verified shard. A new index is accepted only when well-formed and not older than the last accepted one;
     * a shard is used only when its sha256 and shape check out. Anything corrupted, conflicting or incompatible is
     * ignored and the last verified copy on the phone keeps working (also offline).
     */
    @Synchronized
    private fun shard(context: Context, name: String): kotlinx.serialization.json.JsonElement? {
        parsed[name]?.let { return it }
        val prefs = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_kb2"), Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val saved = prefs.getString("index", null)
        // the copy shipped inside the app (works offline from the first launch); a saved index replaces it only when newer
        val bundled = bundledText(context, "index.json")
        val savedVersion = obj(saved)?.get("version")?.jsonPrimitive?.intOrNull ?: 0
        val bundledVersion = obj(bundled)?.takeIf { indexOk(it) }?.get("version")?.jsonPrimitive?.intOrNull ?: 0
        val accepted = if (saved != null && savedVersion >= bundledVersion) saved else bundled ?: saved
        val acceptedVersion = maxOf(savedVersion, bundledVersion)
        val index = if (now - prefs.getLong("index_at", 0L) > 12 * 3_600_000L) {
            val fresh = http(BASE + "index.json")
            val fo = obj(fresh)
            prefs.edit().putLong("index_at", now).apply()
            if (indexOk(fo) && fo!!["version"]!!.jsonPrimitive.intOrNull!! >= acceptedVersion) {
                prefs.edit().putString("index", fresh).putLong("index_ok_at", now).apply(); fresh
            } else accepted
        } else accepted
        val dir = java.io.File(context.filesDir, "mugi_kb2").apply { mkdirs() }
        fun verified(f: java.io.File, sha: String) = runCatching { f.readText() }.getOrNull()
            ?.takeIf { sha256(it) == sha }?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) }.getOrNull() }?.takeIf { shapeOk(name, it) }
        val sha = ((obj(index)?.get("files") as? kotlinx.serialization.json.JsonObject)?.get(name) as? kotlinx.serialization.json.JsonObject)
            ?.get("sha256")?.jsonPrimitive?.contentOrNull
        if (sha != null) {
            val file = java.io.File(dir, "$name.$sha")
            if (!file.exists()) http(BASE + name)?.let { body -> java.io.File(dir, "$name.$sha.tmp").apply { writeText(body) } }
                ?.let { tmp -> if (verified(tmp, sha) != null) tmp.renameTo(file) else tmp.delete() }
            // the shipped copy, when it is this exact file
            if (!file.exists()) bundledText(context, name)?.let { body -> java.io.File(dir, "$name.$sha.tmp").apply { writeText(body) } }
                ?.let { tmp -> if (verified(tmp, sha) != null) tmp.renameTo(file) else tmp.delete() }
            verified(file, sha)?.let { el ->
                dir.listFiles()?.filter { it.name.startsWith("$name.") && it.name != file.name }?.forEach { it.delete() }
                parsed[name] = el
                return el
            }
        }
        // fall back to the last verified copy (file name carries its own sha256), then to the shipped copy
        dir.listFiles()?.filter { it.name.startsWith("$name.") && !it.name.endsWith(".tmp") }
            ?.firstNotNullOfOrNull { f -> verified(f, f.name.removePrefix("$name.")) }?.let { parsed[name] = it; return it }
        val bSha = ((obj(bundled)?.get("files") as? kotlinx.serialization.json.JsonObject)?.get(name) as? kotlinx.serialization.json.JsonObject)
            ?.get("sha256")?.jsonPrimitive?.contentOrNull ?: return null
        return bundledText(context, name)?.takeIf { sha256(it) == bSha }
            ?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) }.getOrNull() }?.takeIf { shapeOk(name, it) }
            ?.also { parsed[name] = it }
    }

    /** A file of the Knowledge Base copy shipped in the app (assets/mugi_kb/v1), or null. */
    private fun bundledText(context: Context, name: String): String? =
        runCatching { context.assets.open("mugi_kb/v1/$name").bufferedReader().use { it.readText() } }.getOrNull()

    data class KbStatus(val version: Int, val updatedAt: Long?, val shipped: Boolean)

    /** What the Library is using: the data version, when an update last succeeded (null = only the shipped copy). */
    fun status(context: Context): KbStatus {
        val prefs = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_kb2"), Context.MODE_PRIVATE)
        val savedVersion = obj(prefs.getString("index", null))?.get("version")?.jsonPrimitive?.intOrNull ?: 0
        val bundledVersion = obj(bundledText(context, "index.json"))?.get("version")?.jsonPrimitive?.intOrNull ?: 0
        return KbStatus(maxOf(savedVersion, bundledVersion), prefs.getLong("index_ok_at", 0L).takeIf { it > 0 }, bundledVersion >= savedVersion)
    }

    const val ATTRIBUTION = "MugiVerse Knowledge Base: ids from Wikidata (CC0); work types, volume boundaries and " +
        "MyAnimeList links from dango-service/community-mapping (MIT, © 2026 community-mapping contributors); anime ids and " +
        "episode counts from anime-offline-database (ODbL v1.0, its own file); volume summaries from Wikipedia (CC BY-SA 4.0, " +
        "its own files; each recap names its article); multilingual titles and authors from Wikidata (CC0)."

    /** Reviewed points where an anime adaptation stops in this book (reverse of Cinema's Story Bridge). */
    fun pointsForBook(context: Context, bookAniList: Int): List<StoryPoint> =
        if (bookAniList <= 0) emptyList() else ((shard(context, "continuations.json") as? kotlinx.serialization.json.JsonArray).orEmpty()).mapNotNull { e ->
            val o = e as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull
            val cites = (o["citations"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
            if (s("continuesIn")?.toIntOrNull() != bookAniList || cites.isEmpty()) return@mapNotNull null
            StoryPoint(
                s("anilist")?.toIntOrNull() ?: return@mapNotNull null, s("afterEpisode")?.toIntOrNull(), s("chapter"), s("volume"),
                if (s("status") == "conflicting") "Conflicting" else s("confidence") ?: "Community", cites,
            )
        }

    /**
     * MangaUpdates' community-edited "the anime covers start – end" note for this book, read from MangaUpdates
     * itself (never republished by us): the series id comes from Wikidata (via the Knowledge Base); only that
     * public id is sent; cached 7 days on the phone; credited on screen.
     */
    fun coverage(context: Context, bookAniList: Int): Pair<String?, String?>? {
        if (bookAniList <= 0) return null // only real AniList ids (books without AniList have none)
        val e = ((shard(context, "ids.json") as? kotlinx.serialization.json.JsonObject)?.get("manga") as? kotlinx.serialization.json.JsonObject)
            ?.get(bookAniList.toString()) as? kotlinx.serialization.json.JsonObject ?: return null
        val raw = (e["mu"] as? kotlinx.serialization.json.JsonArray)?.singleOrNull()?.jsonPrimitive?.contentOrNull?.trim() ?: return null
        val mu = raw.toLongOrNull() ?: runCatching { raw.lowercase().toLong(36) }.getOrNull() ?: return null
        val prefs = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_kb2"), Context.MODE_PRIVATE)
        if (!prefs.getBoolean("mu_lookups", false)) return null
        val now = System.currentTimeMillis()
        val body = prefs.getString("mu_$mu", null)?.takeIf { now - prefs.getLong("mu_at_$mu", 0L) < 7 * 86_400_000L }
            ?: http("https://api.mangaupdates.com/v1/series/$mu")?.also { prefs.edit().putString("mu_$mu", it).putLong("mu_at_$mu", now).apply() }
            ?: prefs.getString("mu_$mu", null) ?: return null
        val anime = runCatching { (kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject)["anime"] as? kotlinx.serialization.json.JsonObject }.getOrNull() ?: return null
        val a = anime["start"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val b = anime["end"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        return if (a == null && b == null) null else a to b
    }

    /**
     * The kind of a book by its AniList id from the Knowledge Base `types.json` (manga, manhwa, manhua, novel,
     * oneshot), or null when the file isn't published yet or the work isn't in it. Read once, then from memory.
     */
    fun typeOf(context: Context, bookAniList: Int): String? {
        val o = shard(context, "types.json") as? kotlinx.serialization.json.JsonObject ?: return null
        val map = o["types"] as? kotlinx.serialization.json.JsonObject ?: o
        return map[bookAniList.toString()]?.jsonPrimitive?.contentOrNull?.lowercase()
    }

    @Volatile private var titleIndex: Pair<Map<String, List<Int>>, Map<Int, BookMatchRules.Candidate>>? = null

    /**
     * Works whose name is exactly one of [titles] (ignoring case, accents, spacing and punctuation; any language), from
     * the Knowledge Base's multilingual title and author index (titles.json, Wikidata CC0) when the app has it.
     * Offline; nothing is sent anywhere.
     */
    fun titleCandidates(context: Context, titles: List<String>): List<BookMatchRules.Candidate> {
        val (index, works) = titleIndex ?: run {
            val o = shard(context, "titles.json") as? kotlinx.serialization.json.JsonObject ?: return emptyList()
            val w = (o["works"] as? kotlinx.serialization.json.JsonObject) ?: return emptyList()
            val idx = HashMap<String, MutableList<Int>>()
            val ws = HashMap<Int, BookMatchRules.Candidate>()
            w.forEach { (k, v) ->
                val al = k.toIntOrNull() ?: return@forEach
                val e = v as? kotlinx.serialization.json.JsonObject ?: return@forEach
                fun list(key: String) = (e[key] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val names = list("n")
                ws[al] = BookMatchRules.Candidate(
                    id = al, names = names, format = null, staff = list("a"),
                    kind = BookMatchRules.kindOf(e["k"]?.jsonPrimitive?.contentOrNull), year = e["y"]?.jsonPrimitive?.intOrNull,
                    ids = mapOf("al" to al.toString()), providers = listOf("Knowledge Base"),
                )
                names.map { BookMatchRules.compact(it) }.filter { it.length >= 2 }.toSet().forEach { idx.getOrPut(it) { ArrayList() } += al }
            }
            // Korean / Chinese works AniList doesn't list ("mu:…", "nu:…"): negative keys inside the index only
            var next = -1
            (o["other"] as? kotlinx.serialization.json.JsonObject)?.forEach { (k, v) ->
                val e = v as? kotlinx.serialization.json.JsonObject ?: return@forEach
                val (cat, id) = k.split(':', limit = 2).takeIf { it.size == 2 } ?: return@forEach
                fun list(key: String) = (e[key] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val names = list("n")
                val key = next--
                ws[key] = BookMatchRules.Candidate(
                    id = 0, names = names, format = null, staff = list("a"),
                    kind = BookMatchRules.kindOf(e["k"]?.jsonPrimitive?.contentOrNull), year = e["y"]?.jsonPrimitive?.intOrNull,
                    ids = mapOf(cat to if (cat == "nu") "/series/${id.trim('/')}/" else id), providers = listOf("Knowledge Base"),
                )
                names.map { BookMatchRules.compact(it) }.filter { it.length >= 2 }.toSet().forEach { idx.getOrPut(it) { ArrayList() } += key }
            }
            (idx as Map<String, List<Int>> to ws as Map<Int, BookMatchRules.Candidate>).also { titleIndex = it }
        }
        return titles.map { BookMatchRules.compact(it) }.filter { it.length >= 2 }.flatMap { index[it].orEmpty() }.distinct().mapNotNull { works[it] }
    }

    /**
     * Story Detective 2.0: KB works whose names are close to [query] (multilingual, misspellings: trigram similarity over
     * compact names, plus simple romanisation variants). Best first; scores 0..1.
     */
    fun fuzzyTitles(context: Context, query: String, max: Int = 8): List<Pair<BookMatchRules.Candidate, Double>> {
        titleCandidates(context, emptyList())
        val (index, works) = titleIndex ?: return emptyList()
        val qs = MugiExpedition.variants(query).map { BookMatchRules.compact(it) }.filter { it.length >= 3 }.distinct()
        if (qs.isEmpty()) return emptyList()
        val qgrams = qs.map { MugiExpedition.trigrams(it) }
        val best = HashMap<Int, Double>()
        index.forEach { (name, ids) ->
            if (name.length < 3) return@forEach
            val g = MugiExpedition.trigrams(name)
            val sc = qgrams.maxOf { MugiExpedition.jaccard(it, g) }
            if (sc >= 0.45) ids.forEach { id -> if (sc > (best[id] ?: 0.0)) best[id] = sc }
        }
        return best.entries.sortedByDescending { it.value }.take(max).mapNotNull { (id, sc) -> works[id]?.let { it to sc } }
    }

    /** Every known name and the authors of an AniList work in the title index (offline), or null. */
    fun titleWork(context: Context, aniListId: Int): BookMatchRules.Candidate? {
        if (aniListId <= 0) return null
        titleCandidates(context, emptyList()) // loads the index
        return titleIndex?.second?.get(aniListId) // positive keys only (AniList ids)
    }

    @Volatile private var trackerIndex: Pair<Map<Long, Int>, Map<Long, Int>>? = null

    /**
     * MyAnimeList and MangaUpdates ids → AniList id for manga, from the general Knowledge Base download (ids.json,
     * Wikidata; plus malmap.json from Dango when present). Only one-to-one links are kept: an id that points to two
     * AniList entries is left out rather than guessed.
     */
    fun mangaByTracker(context: Context): Pair<Map<Long, Int>, Map<Long, Int>> {
        trackerIndex?.let { return it }
        val mal = HashMap<Long, MutableSet<Int>>()
        val mu = HashMap<Long, MutableSet<Int>>()
        ((shard(context, "ids.json") as? kotlinx.serialization.json.JsonObject)?.get("manga") as? kotlinx.serialization.json.JsonObject)?.forEach { (k, v) ->
            val al = k.toIntOrNull() ?: return@forEach
            val o = v as? kotlinx.serialization.json.JsonObject ?: return@forEach
            (o["mal"] as? kotlinx.serialization.json.JsonArray)?.forEach { e -> e.jsonPrimitive.contentOrNull?.toLongOrNull()?.let { mal.getOrPut(it) { HashSet() } += al } }
            (o["mu"] as? kotlinx.serialization.json.JsonArray)?.forEach { e ->
                val raw = e.jsonPrimitive.contentOrNull?.trim() ?: return@forEach
                (raw.toLongOrNull() ?: runCatching { raw.lowercase().toLong(36) }.getOrNull())?.let { mu.getOrPut(it) { HashSet() } += al }
            }
        }
        (shard(context, "malmap.json") as? kotlinx.serialization.json.JsonObject)?.forEach { (k, v) ->
            val al = k.toIntOrNull() ?: return@forEach
            (v as? kotlinx.serialization.json.JsonArray)?.forEach { e -> e.jsonPrimitive.contentOrNull?.toLongOrNull()?.let { mal.getOrPut(it) { HashSet() } += al } }
        }
        val out = mal.filterValues { it.size == 1 }.mapValues { it.value.first() } to mu.filterValues { it.size == 1 }.mapValues { it.value.first() }
        if (out.first.isNotEmpty() || out.second.isNotEmpty()) trackerIndex = out
        return out
    }

    data class WikiVolume(val volume: Int, val summary: String, val chapters: IntRange?)
    data class WikiVolumes(val volumes: List<WikiVolume>, val pages: List<Pair<String, Long?>>)

    /**
     * Wikipedia volume summaries for a book (CC BY-SA 4.0), from the general download: the file is one of 64
     * buckets, so the request never names the title. Null when Wikipedia has none or the data isn't available.
     */
    fun wikiVolumes(context: Context, bookAniList: Int): WikiVolumes? {
        if (bookAniList <= 0) return null // only real AniList ids: never a made-up shard name
        val name = "wikivol-" + (bookAniList % 64).toString(16).padStart(2, '0') + ".json"
        val e = (shard(context, name) as? kotlinx.serialization.json.JsonObject)?.get(bookAniList.toString()) as? kotlinx.serialization.json.JsonObject ?: return null
        val vols = (e["volumes"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { v ->
            val o = v as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            val n = o["v"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val text = o["summary"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val ch = (o["ch"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }?.takeIf { it.size == 2 && it[0] <= it[1] }?.let { it[0]..it[1] }
            WikiVolume(n, text, ch)
        }
        val pages = (e["pages"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { p ->
            val o = p as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            (o["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null) to o["rev"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
        }
        return WikiVolumes(vols, pages).takeIf { vols.isNotEmpty() }
    }

    /** Dango's volume → last chapter for a book (empty when unknown). */
    fun volumeBounds(context: Context, bookAniList: Int): Map<Int, Int> {
        if (bookAniList <= 0) return emptyMap()
        val o = (shard(context, "volumes.json") as? kotlinx.serialization.json.JsonObject)?.get(bookAniList.toString()) as? kotlinx.serialization.json.JsonObject ?: return emptyMap()
        return o.entries.mapNotNull { (v, last) -> v.toIntOrNull()?.let { k -> last.jsonPrimitive.intOrNull?.let { k to it } } }.toMap()
    }

    /** The volume a chapter is in (Dango community boundaries), or null when not known. */
    fun volumeOf(context: Context, bookAniList: Int, chapter: Double): Int? {
        if (bookAniList <= 0) return null
        val o = (shard(context, "volumes.json") as? kotlinx.serialization.json.JsonObject)?.get(bookAniList.toString()) as? kotlinx.serialization.json.JsonObject ?: return null
        return o.entries.mapNotNull { (v, last) -> v.toIntOrNull()?.let { it to (last.jsonPrimitive.intOrNull ?: return@mapNotNull null) } }
            .sortedBy { it.first }.firstOrNull { chapter <= it.second }?.first
    }
}


/** Knowledge Base status and credits (version, last successful update, licences), for Reading Atlas and Book matches. */
@Composable
fun KbSourcesNote(muted: Color, accent: Color) {
    val context = LocalContext.current
    var st by remember { mutableStateOf<MugiKnowledge.KbStatus?>(null) }
    var showLicence by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { st = withContext(Dispatchers.IO) { runCatching { MugiKnowledge.status(context) }.getOrNull() } }
    val s = st ?: return
    val fmt = remember { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(
            "Knowledge Base v${s.version} · " + (s.updatedAt?.let { "last updated " + fmt.format(java.util.Date(it)) } ?: "copy included with the app") +
                ". " + MugiKnowledge.ATTRIBUTION,
            color = muted, fontSize = 12.sp,
        )
        Text(
            if (showLicence) "Hide licences" else "Show the licences",
            color = accent, fontSize = 12.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { showLicence = !showLicence }.padding(vertical = 10.dp),
        )
        if (showLicence) {
            // every licence shipped with the Knowledge Base copy (assets/licenses: Dango MIT, ODbL, …)
            val text = remember {
                val names = runCatching { context.assets.list("licenses")?.toList() }.getOrNull().orEmpty()
                    .filter { it.startsWith("dango_") || it.startsWith("kb_") }.sorted()
                names.joinToString("\n\n— — —\n\n") { n -> runCatching { context.assets.open("licenses/$n").bufferedReader().use { it.readText() } }.getOrDefault("") }
            }
            Text(text, color = muted, fontSize = 11.sp)
        }
    }
}

/**
 * Atlas glass for the reading tools (owner's Atlas Compose kit on the shared MugiReadGlass tokens, same as
 * Cinema's xGlass): opaque body, top-left sheen behind the content, a diagonal clear rim and a faint inner rim.
 */
internal fun Modifier.plusGlass(radius: androidx.compose.ui.unit.Dp = 18.dp, selected: Boolean = false, frosted: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius)
    if (eu.kanade.presentation.components.MugiGlass.settings) return if (selected) clip(shape).background(eu.kanade.presentation.components.MugiGlass.main) else mugiGlass(shape)
    val body = when {
        selected -> androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFDEDEE1), P.Accent, Color(0xFF9B9B9E)))
        frosted -> eu.kanade.presentation.components.MugiReadGlass.Frost
        else -> eu.kanade.presentation.components.MugiReadGlass.Smoke
    }
    return this.clip(shape).background(body).drawWithCache {
        val r = radius.toPx()
        val w = 0.9.dp.toPx()
        val rim = androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.55f), Color(0xFFD2D2D5).copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)),
            start = androidx.compose.ui.geometry.Offset.Zero, end = androidx.compose.ui.geometry.Offset(size.width, size.height),
        )
        val sheen = androidx.compose.ui.graphics.Brush.radialGradient(
            listOf(Color.White.copy(alpha = if (selected) 0.22f else 0.10f), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset(size.width * 0.12f, 0f), radius = (size.width * 0.65f).coerceAtLeast(1f),
        )
        onDrawWithContent {
            drawRoundRect(sheen, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
            drawContent()
            if (size.width > w * 4 && size.height > w * 4) {
                drawRoundRect(rim, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - w / 2).coerceAtLeast(0f)), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                drawRoundRect(Color.White.copy(alpha = 0.06f), topLeft = androidx.compose.ui.geometry.Offset(w * 2, w * 2), size = androidx.compose.ui.geometry.Size(size.width - w * 4, size.height - w * 4), cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - w * 2).coerceAtLeast(0f)), style = androidx.compose.ui.graphics.drawscope.Stroke(w / 2))
            }
        }
    }
}


/** Book page "Open recap" (Book-page handoff): the Story Memory page on its own, capped at what you've read. */
class MugiStoryMemoryScreen(private val mangaId: Long, private val aniListId: Int, private val title: String) : eu.kanade.presentation.util.Screen() {
    @Composable
    override fun Content() {
        val navigator = cafe.adriel.voyager.navigator.LocalNavigator.current
        PlusMemory(mangaId, aniListId, title) { navigator?.pop() }
    }
}
