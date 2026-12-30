package eu.kanade.presentation.more

import eu.kanade.presentation.components.mugiPick
import androidx.compose.foundation.layout.heightIn
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.asMangaCover
import eu.kanade.presentation.components.mugiReadFrostPanel
import eu.kanade.presentation.components.mugiReadGlassCover
import tachiyomi.domain.track.interactor.GetTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Reading Atlas: what's next for books in your REGULAR Library, from AniList relations.
 * - Secret Library books are never read here, never sent anywhere, never shown (Vault.isPrivate).
 * - Only books linked to AniList through Tracking are used (identity by tracker id, never by title).
 * - Sequels / prequels you don't have = "Main story"; side stories, spin-offs, alternative versions =
 *   "Extras". Anime adaptations are listed as facts only.
 * - On demand only (this screen); batched (≤ 25 books per request); results cached 1 day on this
 *   device and shown from the cache when offline.
 */
private val MugiReadingAtlasJson = Json { ignoreUnknownKeys = true }

class MugiReadingAtlasScreen : Screen() {
    // id: AniList id, or a negative list key for works AniList doesn't list; ref: the work with its catalog ("al:1", "mal:2", "mu:…")
    internal data class Item(val id: Int, val title: String, val format: String?, val cover: String?, val year: Int?, val kind: String, val ref: String = if (id > 0) "al:$id" else "")
    internal data class Book(
        val title: String, val cover: String?, val main: List<Item>, val extras: List<Item>, val adaptations: List<String>,
        // Atlas expansion: the book's own id (local progress) and every related work with status / date precision
        val mangaId: Long = -1L, val works: List<AtlasPlusWork> = emptyList(), val aniListId: Int = 0,
        // how the book was identified: only tracker-linked or confirmed books get Story tools with numbers
        val trusted: Boolean = true, val source: String = "",
        // your own copy's cover (regular Library only), for the cards
        val localCover: Any? = null,
        // your own AniList tracking for this book ("Reading · ch 42"), from the tracker data on this phone
        val tracking: String? = null,
        // the work's ids in every catalog (books AniList doesn't list are confirmed by these)
        val ids: Map<String, String> = emptyMap(),
    )
    internal data class Result(val books: List<Book>, val unlinked: Int, val fromCache: Boolean, val failed: Boolean, val counts: MugiBookIdentity.Counts? = null)

    @Composable
    override fun Content() = eu.kanade.presentation.more.settings.MugiGlassPage { Page() }

    @Composable
    private fun Page() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        val bg = if (modern) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF140E09)
        val card = if (modern) eu.kanade.presentation.components.MugiIslandLook.Plain else Color(0xFF302116)
        val text = if (modern) eu.kanade.presentation.components.MugiScreenColors.Ivory else Color(0xFFF5D99A)
        val muted = if (modern) eu.kanade.presentation.components.MugiScreenColors.Secondary else Color(0xFFC8BAA5)
        val accent = eu.kanade.presentation.components.MugiScreenColors.Mark
        val onAccent = eu.kanade.presentation.components.MugiScreenColors.OnMark
        val glassShape = RoundedCornerShape(18.dp)
        // the same glass as Library / Cinema (Modern); Voyage keeps its flat card
        fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = glassShape): Modifier =
            if (modern) this.clip(shape).background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
                .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, shape)
            else this.clip(shape).background(card)
        var result by remember { mutableStateOf<Result?>(null) }
        var tab by remember { mutableStateOf(0) }
        var pathTab by remember { mutableStateOf(0) }
        var refreshing by remember { mutableStateOf(false) }
        var force by remember { mutableStateOf(0) }

        // matches: phone-side evidence at once; the background check (if on) runs afterwards and the page reloads when it ends
        val idProgress by MugiBookIdentity.progress.collectAsState()
        val idChanged by MugiBookIdentity.changed.collectAsState()
        var reloads by remember { mutableStateOf(0) }
        LaunchedEffect(Unit) { MugiBookIdentity.startChecks(context) }
        LaunchedEffect(idProgress.running) { if (!idProgress.running && idProgress.total > 0) reloads++ }
        // also reloads after your confirmations/fixes (not on every step of the background check); ↻ skips the 1-day cache
        // progressive: while books are being identified the tabs fill in every 10 books (cached lookups, no repeats)
        LaunchedEffect(reloads, force, if (idProgress.running) -(1 + idProgress.done / 10) else idChanged) {
            refreshing = true
            // the saved copy stays on screen while the new one loads (no blank page)
            result = withContext(Dispatchers.IO) { load(context, force = force > 0) }
            refreshing = false
        }
        // Find: every known title in your working sources, checked against the work (MugiSourceFind)
        val findScope = androidx.compose.runtime.rememberCoroutineScope()
        val find: (Item) -> Unit = { w ->
            findInSources(findScope, context, navigator, w.title, w.id.takeIf { it > 0 }, w.ref, w.format?.contains("ovel", ignoreCase = true) == true)
        }

        Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back") { navigator.pop() }, contentAlignment = Alignment.Center) {
                    Text("←", color = text, fontSize = 24.sp)
                }
                Text("Reading Atlas", color = text, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !refreshing, onClickLabel = "Refresh Reading Atlas") { force++ },
                    contentAlignment = Alignment.Center,
                ) { Text("↻", color = if (refreshing) muted else text, fontSize = 22.sp) }
                // Reading Assistant (the Library header's Assistant tile opens the same one)
                Text(
                    "Ask", color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(end = 8.dp).glass(RoundedCornerShape(50))
                        .clickable(onClickLabel = "Open Reading Assistant") { MugiReadingAssistant.open(context) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            MugiReadingAssistantHost()
            if (refreshing && result != null) androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp), color = accent, trackColor = Color.Transparent,
            )
            // tabs: Discovery / Story Paths / Following
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().height(44.dp).glass(RoundedCornerShape(50)).padding(3.dp)) {
                    listOf("Discovery", "Story Paths", "Following").forEachIndexed { i, l ->
                        val on = tab == i
                        Box(
                            Modifier.weight(1f).fillMaxHeight().mugiPick(on, RoundedCornerShape(50), accent, Color.Transparent)
                                .clickable(onClickLabel = l) { tab = i },
                            contentAlignment = Alignment.Center,
                        ) { Text(l, color = if (on) eu.kanade.presentation.components.mugiPickText(accent, onAccent) else text, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
                    }
                }
            }
            val r = result
            if (r == null) {
                // first open, nothing saved yet: skeletons only where content is missing
                Column(Modifier.padding(top = 8.dp)) {
                    Text("Looking at your Library…", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    repeat(3) { i -> Box(Modifier.fillMaxWidth().height(if (i == 0) 180.dp else 96.dp).padding(horizontal = 14.dp, vertical = 6.dp).glass()) }
                }
                return@Column
            }
            val pending = r.counts?.let { it.suggested + it.ambiguous + it.unmatched } ?: 0
            LazyColumn(state = tachiyomi.presentation.core.components.rememberToTopList(), contentPadding = PaddingValues(bottom = 24.dp)) {
                // status: offline / partial / matching progress, with Retry where it helps
                item {
                    val notes = buildList {
                        if (r.fromCache) add("Offline · showing your last saved results.")
                        if (r.failed && !r.fromCache) add("Some books couldn't be loaded right now.")
                    }
                    if (notes.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(notes.joinToString(" "), color = muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        if (r.failed) Text(
                            "Retry", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !refreshing) { force++ }.padding(horizontal = 10.dp, vertical = 10.dp),
                        )
                    }
                }
                when (tab) {
                    0 -> {
                        // identification status (regular Library only): progress, then four honest states.
                        // Fixing a match is optional — a small link, not the point of the page.
                        r.counts?.let { c ->
                            item {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).glass().padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    if (idProgress.running && idProgress.total > 0) {
                                        Text("Identifying ${idProgress.done} of ${idProgress.total} books…", color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        androidx.compose.material3.LinearProgressIndicator(
                                            progress = { idProgress.done.toFloat() / idProgress.total },
                                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp).height(4.dp).clip(RoundedCornerShape(50)),
                                            color = accent, trackColor = Color(0x26FFFFFF), drawStopIndicator = {},
                                        )
                                    }
                                    val waiting = if (idProgress.running) (idProgress.total - idProgress.done).coerceAtLeast(0) else 0
                                    Row(Modifier.fillMaxWidth()) {
                                        listOf(
                                            Triple((c.matched - c.sourceOnly).coerceAtLeast(0), "Matched", Color(0xFF4CD787)),
                                            Triple(c.sourceOnly, "Source only", Color(0xFFCACACD)),
                                            Triple(c.toCheck, "Uncertain", Color(0xFFFFB547)),
                                            Triple(waiting, "Pending", accent),
                                            // while the check runs, "not found" isn't final yet
                                            Triple((c.unmatched - waiting).coerceAtLeast(0), if (idProgress.running) "Not found yet" else "Not found", muted),
                                        ).forEach { (n, l, col) ->
                                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("$n", color = col, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                                Text(l, color = muted, fontSize = 11.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                    if (c.toCheck + c.unmatched > 0) Text(
                                        "Fix a match (optional) ›", color = accent, fontSize = 13.sp,
                                        modifier = Modifier.align(Alignment.End).padding(top = 4.dp).clip(RoundedCornerShape(8.dp))
                                            .clickable(onClickLabel = "Fix a book match") { navigator.push(MugiBookMatchesScreen()) }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                        val featured = r.books.firstOrNull { it.trusted && it.main.isNotEmpty() } ?: r.books.firstOrNull { it.main.isNotEmpty() || it.extras.isNotEmpty() }
                        if (featured != null) item {
                            // featured discovery card: frosted glass (Modern)
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                                    .then(if (modern) Modifier.mugiReadFrostPanel(glassShape) else Modifier.glass()).padding(12.dp),
                            ) {
                                Box(Modifier.width(96.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(bg)) {
                                    if (featured.localCover != null) AsyncImage(model = featured.localCover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().mugiReadGlassCover(modern, 12.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(featured.title, color = text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    // match provenance: how this book was identified
                                    Text(featured.source.ifBlank { "From your AniList tracker" }, color = muted, fontSize = 12.sp, maxLines = 2)
                                    featured.tracking?.let { Text("AniList · $it", color = accent, fontSize = 12.sp, maxLines = 1) }
                                    val next = featured.main.firstOrNull { it.kind == "Sequel" } ?: featured.main.firstOrNull() ?: featured.extras.firstOrNull()
                                    if (next != null) {
                                        Text("Up next", color = muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                                        Text(listOfNotNull(next.title, next.kind.ifBlank { null }).joinToString(" · "), color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "Find", color = onAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(eu.kanade.presentation.components.mugiMain(accent))
                                                .clickable(onClickLabel = "Find ${next.title} in your sources") { find(next) }
                                                .padding(horizontal = 18.dp, vertical = 9.dp),
                                        )
                                    }
                                }
                            }
                        }
                        val discover = r.books.filter { it.main.isNotEmpty() || it.extras.isNotEmpty() || it.adaptations.isNotEmpty() }
                        if (discover.isEmpty()) item {
                            Text(
                                when {
                                    r.books.isEmpty() && r.failed -> "AniList couldn't be reached and there's no saved copy yet, so nothing can be shown."
                                    idProgress.running -> "Still identifying ${(idProgress.total - idProgress.done).coerceAtLeast(0)} books — related stories appear here as they're matched."
                                    r.counts?.matched == 0 -> "No books are matched yet. Review your matches to start discovering related stories."
                                    pending > 0 -> "Nothing related among your matched books. $pending of your books aren't matched yet, so they're not included."
                                    else -> "Nothing related to discover in your Library yet."
                                },
                                color = muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp),
                            )
                        }
                        items(discover, key = { "d-" + it.title }) { b ->
                            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).glass().padding(vertical = 10.dp)) {
                                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.width(36.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(bg)) {
                                        if (b.localCover != null) AsyncImage(model = b.localCover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(b.title, color = text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        b.tracking?.let { Text("AniList · $it", color = accent, fontSize = 12.sp, maxLines = 1) }
                                        Text(
                                            buildList {
                                                b.main.count { it.kind == "Prequel" }.takeIf { it > 0 }?.let { add("$it prequel" + if (it > 1) "s" else "") }
                                                b.main.count { it.kind == "Sequel" }.takeIf { it > 0 }?.let { add("$it sequel" + if (it > 1) "s" else "") }
                                                b.extras.size.takeIf { it > 0 }?.let { add("$it side stor" + if (it > 1) "ies" else "y") }
                                                b.adaptations.size.takeIf { it > 0 }?.let { add("$it adaptation" + if (it > 1) "s" else "") }
                                            }.joinToString(" · "),
                                            color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                val related = (b.main + b.extras).distinctBy { it.id }
                                if (related.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 8.dp),
                                ) {
                                    items(related, key = { it.id }) { it ->
                                        Column(
                                            Modifier.width(104.dp).clip(RoundedCornerShape(10.dp))
                                                .clickable(onClickLabel = "Find ${it.title} in your sources") { find(it) },
                                        ) {
                                            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(bg)) {
                                                if (it.cover != null) AsyncImage(model = it.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                                if (it.kind.isNotBlank()) Text(
                                                    it.kind, color = Color.White, fontSize = 10.sp, maxLines = 1,
                                                    modifier = Modifier.align(Alignment.TopStart).padding(5.dp).clip(RoundedCornerShape(50)).background(Color(0xCC0E0E10)).padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                            Text(it.title, color = text, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                            Text(listOfNotNull(it.format, it.year?.toString()).joinToString(" · "), color = muted, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                }
                                if (b.adaptations.isNotEmpty()) Text(
                                    "Adapted as: " + b.adaptations.joinToString(", "),
                                    color = muted, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp),
                                )
                            }
                        }
                        item {
                            Text("From AniList, for books in your regular Library matched on this phone.", color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            eu.kanade.presentation.library.components.MugiRediscoverSettingRow()
                            MugiDataSourcesSection(text, muted, accent)
                        }
                    }
                    1 -> {
                        item {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Main story", "Extras").forEachIndexed { i, l ->
                                    val on = pathTab == i
                                    Text(
                                        l, color = if (on) onAccent else text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.then(if (on) Modifier.mugiPick(true, RoundedCornerShape(50), accent) else Modifier.clip(RoundedCornerShape(50)).glass(RoundedCornerShape(50)))
                                            .clickable(onClickLabel = l) { pathTab = i }.padding(horizontal = 16.dp, vertical = 9.dp),
                                    )
                                }
                            }
                            Text(
                                if (pathTab == 0) "Prequels and sequels you don't have yet, as AniList links them." else "Side stories, spin-offs and alternative versions.",
                                color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                            )
                        }
                        val books = r.books.filter { if (pathTab == 0) it.main.isNotEmpty() else it.extras.isNotEmpty() }
                        if (books.isEmpty()) item {
                            Text(
                                when {
                                    // never claim "nothing missing" when part of the Library couldn't be looked at
                                    r.books.isEmpty() && r.failed -> "AniList couldn't be reached and there's no saved copy yet, so nothing can be shown."
                                    idProgress.running -> "Still identifying ${(idProgress.total - idProgress.done).coerceAtLeast(0)} books — paths appear here as they're matched."
                                    pending > 0 -> (if (pathTab == 0) "Nothing missing among your matched books." else "No side stories or spin-offs among your matched books.") +
                                        " $pending of your books aren't matched yet, so they're not included."
                                    pathTab == 0 -> "Nothing missing from your main stories."
                                    else -> "No side stories or spin-offs to explore."
                                },
                                color = muted, modifier = Modifier.padding(16.dp),
                            )
                        }
                        items(books, key = { "p-" + it.title }) { b ->
                            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).glass().padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.width(44.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(bg)) {
                                        if (b.localCover != null) AsyncImage(model = b.localCover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(b.title, color = text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        b.tracking?.let { Text("AniList · $it", color = accent, fontSize = 12.sp, maxLines = 1) }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                val list = if (pathTab == 0) b.main else b.extras
                                list.forEachIndexed { i, it ->
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                            .clickable(onClickLabel = "Find ${it.title} in your sources") { find(it) }
                                            .padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier.size(24.dp).clip(CircleShape).border(1.5.dp, accent, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) { Text("${i + 1}", color = text, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        Spacer(Modifier.width(8.dp))
                                        Box(Modifier.size(40.dp, 56.dp).clip(RoundedCornerShape(6.dp)).background(bg)) {
                                            if (it.cover != null) AsyncImage(model = it.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(it.title, color = text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(listOfNotNull(it.kind.ifBlank { null }, it.format, it.year?.toString()).joinToString(" · "), color = muted, fontSize = 12.sp, maxLines = 1)
                                        }
                                        Text("Find", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp))
                                    }
                                }
                                if (b.adaptations.isNotEmpty()) Text(
                                    "Adapted as: " + b.adaptations.joinToString(", "),
                                    color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
                                )
                                if (!b.trusted) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(b.source, color = muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                    Text(
                                        "Confirm", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Confirm ${b.title} is this entry") {
                                            // books AniList doesn't list are confirmed by their other catalogs' ids
                                            if (b.aniListId > 0) MugiBookIdentity.confirm(context, b.mangaId, b.aniListId)
                                            else MugiBookIdentity.confirmIds(context, b.mangaId, b.ids)
                                        }.padding(horizontal = 10.dp, vertical = 12.dp),
                                    )
                                    Text(
                                        "Fix", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Fix the match for ${b.title}") {
                                            navigator.push(MugiBookMatchesScreen(focus = b.mangaId))
                                        }.padding(horizontal = 10.dp, vertical = 12.dp),
                                    )
                                }
                                // Atlas expansion: Universe, Story Bridge, Story Memory, Plan — only for books identified for sure
                                if (b.mangaId > 0 && b.trusted) ReadingAtlasActions(b.mangaId, b.aniListId, b.title, b.works)
                            }
                        }
                    }
                    else -> {
                        // Following · Release Radar: what's announced or releasing around your regular-Library books (no reminders:
                        // chapter alerts already come from library updates, so nothing is doubled)
                        val radar = r.books.flatMap { b ->
                            b.works.filter { it.status == "NOT_YET_RELEASED" || (!it.anime && it.status == "RELEASING" && (it.relation == "Sequel" || it.relation == "Side story" || it.relation == "Spin-off")) }
                                .map { b.title to it }
                        }.distinctBy { it.second.id }.sortedBy { (_, w) -> if (w.status == "RELEASING") "0" else (w.dateText ?: "9999") }
                        item {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                Text("Release Radar", color = text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "Announced and releasing works related to your books (AniList). Exact dates, months and years stay as AniList states them.",
                                    color = muted, fontSize = 12.sp,
                                )
                            }
                        }
                        if (radar.isEmpty()) item {
                            Text(
                                when {
                                    r.books.isEmpty() && r.failed -> "AniList couldn't be reached and there's no saved copy yet."
                                    idProgress.running -> "Still identifying books — announcements appear here as they're matched."
                                    else -> "Nothing announced right now."
                                },
                                color = muted, modifier = Modifier.padding(16.dp),
                            )
                        }
                        items(radar, key = { "radar-" + it.second.id }) { (book, w) ->
                            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).glass(RoundedCornerShape(14.dp))) { ReadingRadarRow(book, w) }
                        }
                    }
                }
            }
        }
    }

    private val json get() = MugiReadingAtlasJson

    private fun statusName(s: Long): String = when (s) {
        eu.kanade.tachiyomi.data.track.anilist.Anilist.READING -> "Reading"
        eu.kanade.tachiyomi.data.track.anilist.Anilist.COMPLETED -> "Completed"
        eu.kanade.tachiyomi.data.track.anilist.Anilist.ON_HOLD -> "On hold"
        eu.kanade.tachiyomi.data.track.anilist.Anilist.DROPPED -> "Dropped"
        eu.kanade.tachiyomi.data.track.anilist.Anilist.PLAN_TO_READ -> "Plan to read"
        eu.kanade.tachiyomi.data.track.anilist.Anilist.REREADING -> "Rereading"
        else -> "Tracked"
    }

    /** Also used by Reading Atlas 2.0 (Story Paths): regular Library only, cached 1 day. */
    internal suspend fun load(context: Context, force: Boolean = false, cacheOnly: Boolean = false): Result {
        // regular Library only (MugiBookIdentity removes Secret Library books before anything else)
        val all = MugiBookIdentity.matches(context)
        val counts = MugiBookIdentity.counts(all)
        val linked = LinkedHashMap<Int, String>() // AniList id -> your title
        val mangaIds = HashMap<Int, Long>() // AniList id -> the book (local progress for the expansion pages)
        val trustOf = HashMap<Int, Pair<Boolean, String>>()
        all.filter { it.usable }.forEach { m ->
            val al = m.aniListId!!
            if (al in linked && trustOf[al]?.first == true) return@forEach
            linked[al] = m.title; mangaIds[al] = m.mangaId; trustOf[al] = m.trusted to m.source
        }
        // books identified in other catalogs but not on AniList: their story information from those catalogs
        // (MugiWorkInfo, fetched in the background after identification; read from the phone here, never waited for)
        val elsewhere = all.filter { it.identified && it.aniListId == null }.mapNotNull { m ->
            val info = MugiWorkInfo.cached(context, m.mangaId) ?: return@mapNotNull null
            bookFromCatalogs(m, info)
        }
        val unlinked = all.size - linked.size - elsewhere.size
        if (linked.isEmpty()) return Result(elsewhere.sortedBy { it.title.lowercase() }, unlinked, fromCache = false, failed = false, counts = counts)
        val prefs = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_reading_atlas"), Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val media = HashMap<Int, JsonObject>()
        var fromCache = false
        var failed = false
        linked.keys.chunked(25).forEach { batch ->
            // cacheOnly: what's saved on the phone, at once (the screen shows it while the network refresh runs)
            val fresh = cacheOnly || (!force && batch.all { (prefs.getLong("v2t$it", 0L) > now - 86_400_000L) && prefs.contains("v2m$it") })
            val loaded = if (fresh) null else runCatching { fetch(batch) }.getOrNull()
            if (loaded != null) {
                val edit = prefs.edit()
                loaded.forEach { (id, o) -> media[id] = o; edit.putString("v2m$id", o.toString()).putLong("v2t$id", now) }
                edit.apply()
            } else {
                if (!fresh) { failed = true; fromCache = true }
                batch.forEach { id ->
                    (prefs.getString("v2m$id", null) ?: prefs.getString("m$id", null))?.let { runCatching { json.parseToJsonElement(it) as JsonObject }.getOrNull() }?.let { media[id] = it }
                }
            }
        }
        if (fromCache && media.isEmpty()) fromCache = false
        val mine = linked.keys
        val books = linked.mapNotNull { (id, yourTitle) ->
            val o = media[id] ?: return@mapNotNull null
            val main = ArrayList<Item>(); val extras = ArrayList<Item>(); val adapt = ArrayList<String>()
            val works = ArrayList<AtlasPlusWork>()
            ((o["relations"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty().forEach { e ->
                val eo = e as? JsonObject ?: return@forEach
                val rel = eo["relationType"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val n = eo["node"] as? JsonObject ?: return@forEach
                val nid = n["id"]?.jsonPrimitive?.intOrNull ?: return@forEach
                if (n["isAdult"]?.jsonPrimitive?.contentOrNull == "true") return@forEach
                val type = n["type"]?.jsonPrimitive?.contentOrNull
                // the work's name in the book's own language / script where the catalog has it (BookMatchRules.displayName):
                // English stays English, Korean stays Korean; English, then romaji, when nothing is closer
                val title = (n["title"] as? JsonObject)?.let { t ->
                    val names = listOf("english", "romaji", "native").mapNotNull { k -> t[k]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull }
                    BookMatchRules.displayName(BookMatchRules.Local(title = yourTitle), names).ifBlank { names.firstOrNull() ?: "" }.ifBlank { null }
                } ?: return@forEach
                run {
                    // every stated work, with its status and date as AniList gives them (Atlas expansion)
                    val d = n["startDate"] as? JsonObject
                    fun num(k: String) = d?.get(k)?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull
                    val y = num("year"); val mo = num("month"); val dy = num("day")
                    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                    val dateText = when {
                        y == null -> null
                        mo != null && dy != null -> "%04d-%02d-%02d".format(y, mo, dy)
                        mo != null -> "${months.getOrElse(mo - 1) { "" }} $y".trim()
                        else -> y.toString()
                    }
                    val relLabel = when (rel) {
                        "SEQUEL" -> "Sequel"; "PREQUEL" -> "Prequel"; "PARENT" -> "Main story"; "SIDE_STORY" -> "Side story"; "SPIN_OFF" -> "Spin-off"
                        "ALTERNATIVE" -> "Alternative version"; "ADAPTATION" -> "Adaptation"; "SOURCE" -> "Source"; else -> null
                    }
                    if (relLabel != null && !(type == "MANGA" && nid in mine)) works += AtlasPlusWork(
                        id = nid, malId = n["idMal"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull, title = title,
                        cover = ((n["coverImage"] as? JsonObject)?.get("medium"))?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull,
                        anime = type == "ANIME",
                        format = n["format"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.uppercase() },
                        relation = relLabel, status = n["status"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull, dateText = dateText,
                        units = n["episodes"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull?.let { "$it ep" }
                            ?: n["chapters"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull?.let { "$it ch" },
                    )
                }
                if (type == "ANIME") { if (rel == "ADAPTATION" || rel == "ALTERNATIVE") adapt += title; return@forEach }
                if (type != "MANGA" || nid in mine) return@forEach
                val item = Item(
                    id = nid, title = title,
                    format = n["format"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.uppercase() },
                    cover = ((n["coverImage"] as? JsonObject)?.get("medium"))?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull,
                    year = ((n["startDate"] as? JsonObject)?.get("year"))?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull,
                    kind = when (rel) { "SEQUEL" -> "Sequel"; "PREQUEL" -> "Prequel"; "SIDE_STORY" -> "Side story"; "SPIN_OFF" -> "Spin-off"; "ALTERNATIVE" -> "Alternative version"; else -> "" },
                )
                when (rel) {
                    "SEQUEL", "PREQUEL" -> main += item
                    "SIDE_STORY", "SPIN_OFF", "ALTERNATIVE" -> extras += item
                }
            }
            if (main.isEmpty() && extras.isEmpty() && adapt.isEmpty() && works.isEmpty()) null
            else Book(yourTitle, null, main.distinctBy { it.id }, extras.distinctBy { it.id }, adapt.distinct().take(3), mangaIds[id] ?: -1L, works.distinctBy { it.id }, id, trustOf[id]?.first ?: true, trustOf[id]?.second.orEmpty())
        }.sortedBy { it.title.lowercase() }.let { list ->
            // tracking status per book (regular Library only: these books already passed the Secret Library filter)
            val tracks = runCatching { Injekt.get<GetTracks>().awaitAll() }.getOrDefault(emptyList())
                .filter { it.trackerId == eu.kanade.tachiyomi.data.track.TrackerManager.ANILIST }
                .associateBy { it.mangaId }
            list.map { b ->
                val t = tracks[b.mangaId] ?: return@map b
                val ch = t.lastChapterRead.takeIf { it > 0 }?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
                b.copy(tracking = statusName(t.status) + (ch?.let { " · ch $it" } ?: ""))
            }
        }.map { b ->
            if (b.mangaId <= 0) b else b.copy(
                localCover = runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(b.mangaId)?.asMangaCover() }.getOrNull(),
            )
        }
        return Result((books + elsewhere).sortedBy { it.title.lowercase() }, unlinked, fromCache, failed, counts)
    }

    /**
     * A book AniList doesn't list, from the other catalogs' information (exact ids only; nothing invented). Related
     * manga get a private negative id (never an AniList id); anime adaptations keep their exact AniList id, or no
     * Watch button. Story tools: exact links only, like every other book.
     */
    private fun bookFromCatalogs(m: MugiBookIdentity.Match, info: MugiWorkInfo.Info): Book? {
        fun refOf(r: MugiWorkInfo.Related) = r.malId?.let { "mal:$it" } ?: r.muId?.let { "mu:$it" } ?: "title:${r.title}"
        // a list key only (negative: can never be an AniList id); the identity is refOf()
        fun localId(r: MugiWorkInfo.Related) = -((refOf(r).hashCode() and 0x3fffffff) + 1)
        val main = ArrayList<Item>(); val extras = ArrayList<Item>(); val adapt = ArrayList<String>(); val works = ArrayList<AtlasPlusWork>()
        info.related.forEach { r ->
            if (r.anime) {
                if (r.relation == "Adaptation" || r.relation == "Alternative version") adapt += r.title
                val al = r.aniListId
                if (al != null) works += AtlasPlusWork(
                    id = al, malId = r.malId?.toInt(), title = r.title, cover = r.cover, anime = true, format = r.format,
                    relation = r.relation, status = r.status, dateText = r.dateText, units = r.units,
                )
                // not on AniList: its exact MyAnimeList id (Cinema opens it by MyAnimeList / Kitsu id)
                else if (r.malId != null) works += AtlasPlusWork(
                    id = localId(r), malId = r.malId.toInt(), title = r.title, cover = r.cover, anime = true, format = r.format,
                    relation = r.relation, status = r.status, dateText = r.dateText, units = r.units, ref = "mal:${r.malId}",
                )
                return@forEach
            }
            val id = localId(r)
            works += AtlasPlusWork(
                id = id, malId = null, title = r.title, cover = r.cover, anime = false, format = r.format,
                relation = r.relation, status = r.status, dateText = r.dateText, units = r.units, ref = refOf(r),
            )
            val item = Item(id = id, title = r.title, format = r.format, cover = r.cover, year = r.dateText?.take(4)?.toIntOrNull(), kind = if (r.relation == "Main story" || r.relation == "Source") "" else r.relation, ref = refOf(r))
            when (r.relation) {
                "Sequel", "Prequel" -> main += item
                "Side story", "Spin-off", "Alternative version" -> extras += item
            }
        }
        if (main.isEmpty() && extras.isEmpty() && adapt.isEmpty() && works.isEmpty()) return null
        val credit = "Story details from " + info.providers.joinToString(", ")
        return Book(
            title = m.title, cover = info.cover, main = main.distinctBy { it.id }, extras = extras.distinctBy { it.id }, adaptations = adapt.distinct().take(3),
            mangaId = m.mangaId, works = works.distinctBy { it.id }, aniListId = 0, trusted = m.status == MugiBookIdentity.Status.LINKED,
            source = m.source + " · " + credit, ids = m.ids,
        )
    }

    private suspend fun fetch(ids: List<Int>): Map<Int, JsonObject> {
        if (ids.any { it <= 0 }) return fetch(ids.filter { it > 0 }) // only real AniList ids are ever sent
        if (ids.isEmpty()) return emptyMap()
        val q = "query(\$ids:[Int]){Page(perPage:50){media(id_in:\$ids,type:MANGA){id relations{edges{relationType " +
            "node{id idMal type format status episodes chapters isAdult title{romaji english native} coverImage{medium} startDate{year month day}}}}}}}"
        val body = buildJsonObject {
            put("query", q)
            put("variables", buildJsonObject { putJsonArray("ids") { ids.forEach { add(it) } } })
        }.toString().toRequestBody("application/json".toMediaType())
        val text = Injekt.get<NetworkHelper>().client.newCall(POST("https://graphql.anilist.co", body = body)).awaitSuccess().use { it.body.string() }
        val arr = (((json.parseToJsonElement(text) as JsonObject)["data"] as JsonObject)["Page"] as JsonObject)["media"] as JsonArray
        return arr.mapNotNull { m -> (m as? JsonObject)?.let { o -> o["id"]?.jsonPrimitive?.intOrNull?.let { it to o } } }.toMap()
    }
}

/**
 * "Data sources & licences": one short visible line with the sources, expanding to the full Knowledge
 * Base note and every licence (required attribution kept, just out of the way).
 */
@Composable
internal fun MugiDataSourcesSection(text: Color, muted: Color, accent: Color) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = if (open) "Hide data sources and licences" else "Show data sources and licences") { open = !open }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Data sources & licences", color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Public catalogs and the MugiVerse Knowledge Base (open data, see licences)", color = muted, fontSize = 12.sp, maxLines = 2)
            }
            Text(if (open) "▴" else "▾", color = accent, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
        }
        if (open) KbSourcesNote(muted, accent)
    }
}
