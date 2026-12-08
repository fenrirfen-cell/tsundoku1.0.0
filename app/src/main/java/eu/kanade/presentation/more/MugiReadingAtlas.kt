package eu.kanade.presentation.more

import android.content.Context
import androidx.compose.foundation.background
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
    private data class Item(val id: Int, val title: String, val format: String?, val cover: String?, val year: Int?, val kind: String)
    private data class Book(val title: String, val cover: String?, val main: List<Item>, val extras: List<Item>, val adaptations: List<String>, val tracking: String? = null)
    private data class Result(val books: List<Book>, val unlinked: Int, val fromCache: Boolean, val failed: Boolean)

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        val bg = if (modern) Color(0xFF0D0F12) else Color(0xFF140E09)
        val card = if (modern) Color(0xFF191D23) else Color(0xFF302116)
        val text = if (modern) Color(0xFFF5F7FA) else Color(0xFFF5D99A)
        val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFC8BAA5)
        val accent = Color(0xFF7DD3FC)
        var result by remember { mutableStateOf<Result?>(null) }
        var tab by remember { mutableStateOf(0) }
        // refresh: asks AniList again (otherwise the 1-day saved copy is used)
        var refreshGen by remember { mutableStateOf(0) }

        LaunchedEffect(refreshGen) { result = withContext(Dispatchers.IO) { load(context, force = refreshGen > 0) } }

        Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back") { navigator.pop() }, contentAlignment = Alignment.Center) {
                    Text("←", color = text, fontSize = 24.sp)
                }
                Text("Reading Atlas", color = text, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Refresh from AniList") { result = null; refreshGen++ },
                    contentAlignment = Alignment.Center,
                ) { Text("↻", color = accent, fontSize = 22.sp) }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Main story", "Extras").forEachIndexed { i, l ->
                    val on = tab == i
                    Text(
                        l, color = if (on) Color(0xFF06222E) else text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) accent else card)
                            .clickable { tab = i }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            val r = result
            when {
                r == null -> Text("Looking at your Library…", color = muted, modifier = Modifier.padding(16.dp))
                else -> {
                    val books = r.books.filter { if (tab == 0) it.main.isNotEmpty() else it.extras.isNotEmpty() }
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        item {
                            Text(
                                buildList {
                                    add("From AniList, for books in your Library linked through Tracking.")
                                    if (r.unlinked > 0) add("${r.unlinked} books aren't linked to AniList, so they're not included.")
                                    if (r.fromCache) add("Showing the saved copy (AniList couldn't be reached).")
                                    if (r.failed && !r.fromCache) add("Some books couldn't be loaded right now.")
                                }.joinToString(" "),
                                color = muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        if (books.isEmpty()) item {
                            Text(
                                if (tab == 0) "Nothing missing from your main stories." else "No side stories or spin-offs to explore.",
                                color = muted, modifier = Modifier.padding(16.dp),
                            )
                        }
                        items(books, key = { it.title }) { b ->
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).clip(RoundedCornerShape(14.dp))
                                    .background(card).padding(12.dp),
                            ) {
                                Text(b.title, color = text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (b.tracking != null) Text("AniList · " + b.tracking, color = muted, fontSize = 12.sp)
                                Spacer(Modifier.height(6.dp))
                                (if (tab == 0) b.main else b.extras).forEach { it ->
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                            .clickable(onClickLabel = "Find ${it.title} in your sources") {
                                                navigator.push(eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen(it.title))
                                            }
                                            .padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(Modifier.size(40.dp, 56.dp).clip(RoundedCornerShape(6.dp)).background(bg)) {
                                            if (it.cover != null) AsyncImage(model = it.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(it.title, color = text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                listOfNotNull(it.kind, it.format, it.year?.toString()).joinToString(" · "),
                                                color = muted, fontSize = 12.sp,
                                            )
                                        }
                                        Text("Find", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (b.adaptations.isNotEmpty()) Text(
                                    "Adapted as: " + b.adaptations.joinToString(", "),
                                    color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // (the parser lives outside the screen: screens are saved with the app's state when it goes to the
    // background, and a Json instance can't be saved — keeping it here crashed the app on leaving it)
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

    private suspend fun load(context: Context, force: Boolean = false): Result {
        eu.kanade.tachiyomi.vault.Vault.ensureLoaded()
        // regular Library only: Secret Library books never leave the vault
        val library = runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList())
            .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
            .distinctBy { it.manga.id }
        val getTracks = Injekt.get<GetTracks>()
        val linked = LinkedHashMap<Int, String>() // AniList id -> your title
        val trackingOf = HashMap<Int, String>() // AniList id -> your tracking status (from your tracker data)
        var unlinked = 0
        library.forEach { lm ->
            val al = runCatching { getTracks.await(lm.manga.id) }.getOrDefault(emptyList())
                .firstOrNull { it.trackerId == eu.kanade.tachiyomi.data.track.TrackerManager.ANILIST && it.remoteId > 0 }
            if (al == null) unlinked++ else {
                linked[al.remoteId.toInt()] = lm.manga.title
                val ch = al.lastChapterRead.takeIf { it > 0 }?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
                trackingOf[al.remoteId.toInt()] = statusName(al.status) + (ch?.let { " · ch $it" } ?: "")
            }
        }
        if (linked.isEmpty()) return Result(emptyList(), unlinked, fromCache = false, failed = false)
        val prefs = context.getSharedPreferences("mugi_reading_atlas", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val media = HashMap<Int, JsonObject>()
        var fromCache = false
        var failed = false
        linked.keys.chunked(25).forEach { batch ->
            val fresh = !force && batch.all { (prefs.getLong("t$it", 0L) > now - 86_400_000L) && prefs.contains("m$it") }
            val loaded = if (fresh) null else runCatching { fetch(batch) }.getOrNull()
            if (loaded != null) {
                val edit = prefs.edit()
                loaded.forEach { (id, o) -> media[id] = o; edit.putString("m$id", o.toString()).putLong("t$id", now) }
                edit.apply()
            } else {
                if (!fresh) { failed = true; fromCache = true }
                batch.forEach { id ->
                    prefs.getString("m$id", null)?.let { runCatching { json.parseToJsonElement(it) as JsonObject }.getOrNull() }?.let { media[id] = it }
                }
            }
        }
        if (fromCache && media.isEmpty()) fromCache = false
        val mine = linked.keys
        val books = linked.mapNotNull { (id, yourTitle) ->
            val o = media[id] ?: return@mapNotNull null
            val main = ArrayList<Item>(); val extras = ArrayList<Item>(); val adapt = ArrayList<String>()
            ((o["relations"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty().forEach { e ->
                val eo = e as? JsonObject ?: return@forEach
                val rel = eo["relationType"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val n = eo["node"] as? JsonObject ?: return@forEach
                val nid = n["id"]?.jsonPrimitive?.intOrNull ?: return@forEach
                if (n["isAdult"]?.jsonPrimitive?.contentOrNull == "true") return@forEach
                val type = n["type"]?.jsonPrimitive?.contentOrNull
                val title = (n["title"] as? JsonObject)?.let { t ->
                    listOf("english", "romaji").firstNotNullOfOrNull { k -> t[k]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull }
                } ?: return@forEach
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
            if (main.isEmpty() && extras.isEmpty() && adapt.isEmpty()) null
            else Book(yourTitle, null, main.distinctBy { it.id }, extras.distinctBy { it.id }, adapt.distinct().take(3), trackingOf[id])
        }.sortedBy { it.title.lowercase() }
        return Result(books, unlinked, fromCache, failed)
    }

    private suspend fun fetch(ids: List<Int>): Map<Int, JsonObject> {
        val q = "query(\$ids:[Int]){Page(perPage:50){media(id_in:\$ids,type:MANGA){id relations{edges{relationType " +
            "node{id type format isAdult title{romaji english} coverImage{medium} startDate{year}}}}}}}"
        val body = buildJsonObject {
            put("query", q)
            put("variables", buildJsonObject { putJsonArray("ids") { ids.forEach { add(it) } } })
        }.toString().toRequestBody("application/json".toMediaType())
        val text = Injekt.get<NetworkHelper>().client.newCall(POST("https://graphql.anilist.co", body = body)).awaitSuccess().use { it.body.string() }
        val arr = (((json.parseToJsonElement(text) as JsonObject)["data"] as JsonObject)["Page"] as JsonObject)["media"] as JsonArray
        return arr.mapNotNull { m -> (m as? JsonObject)?.let { o -> o["id"]?.jsonPrimitive?.intOrNull?.let { it to o } } }.toMap()
    }
}
