package eu.kanade.presentation.more

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Plot Intelligence V2: a device-local cache of public AniList synopses for the most popular works,
 * so "describe the plot" can find well-known stories without guessing titles through Wikipedia.
 *
 * - Off unless enabled (setting key [PREF]); built only on this device, never bundled or shared.
 * - Public catalog data only: no library, reading history, profile or query is sent while building.
 * - Shares AniList's app-wide pacing lane with every other AniList call; pauses while reading or searching.
 * - A hit is retrieval evidence for the ranker, never a verified identity.
 */
object MugiPlotIndex {
    const val PREF = "mugi_plot_index_enabled"
    private const val VERSION = 1
    private const val PAGE = 25 // matches the per-page size already proven with tags in structured plot search
    const val TARGET_PAGES = 320 // ~8,000 most popular non-adult works
    private const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000

    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var loaded: Pair<Long, PlotIndex>? = null
    @Volatile private var building = false
    private val searching = java.util.concurrent.atomic.AtomicInteger()

    /** Runs a user's plot search; the background build yields the AniList lane until it ends. */
    suspend fun <T> whileSearching(block: suspend () -> T): T {
        searching.incrementAndGet()
        try { return block() } finally { searching.decrementAndGet() }
    }

    private fun dir(context: Context) = File(context.filesDir, "mugi_plot_index").apply { mkdirs() }
    private fun data(context: Context) = File(dir(context), "v$VERSION.jsonl.gz")
    private fun meta(context: Context) = context.getSharedPreferences("mugi_plot_index", Context.MODE_PRIVATE)

    private fun settings(context: Context) = context.getSharedPreferences("mugi_plot_index_settings", Context.MODE_PRIVATE)
    fun enabled(context: Context): Boolean = settings(context).getBoolean(PREF, false)

    fun setEnabled(context: Context, on: Boolean) {
        settings(context).edit().putBoolean(PREF, on).apply()
        if (!on) clear(context)
    }

    fun clear(context: Context) {
        loaded = null
        data(context).delete()
        meta(context).edit().clear().apply()
    }

    /** Pages fetched so far (0..[TARGET_PAGES]). */
    fun pages(context: Context): Int = meta(context).getInt("pages", 0)
    fun ready(context: Context): Boolean = data(context).exists() && pages(context) > 0

    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonObject?.s(k: String) = (this?.get(k) as? JsonPrimitive)?.contentOrNull
    private fun JsonObject?.a(k: String) = (this?.get(k) as? JsonArray).orEmpty()
    private fun clean(s: String) = s.replace(Regex("<[^>]+>"), " ").replace("&quot;", "\"").replace("&amp;", "&")
        .replace(Regex("\\s+"), " ").trim()

    /** Start (or resume) building in the background when enabled and stale or incomplete. No-op otherwise. */
    fun ensure(context: Context) {
        val app = context.applicationContext
        if (!enabled(app) || building) return
        val fresh = System.currentTimeMillis() - meta(app).getLong("completedAt", 0) < MAX_AGE_MS
        if (fresh && pages(app) >= TARGET_PAGES) return
        scope.launch { build(app) }
    }

    /**
     * Fetch pages in popularity order and append them. Resumable: a later call continues from the last saved page.
     * Waits while the reader or a source search is active. Returns pages saved.
     */
    suspend fun build(context: Context, maxPages: Int = TARGET_PAGES, waitWhileBusy: Boolean = true): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!enabled(context)) return@withLock pages(context)
            building = true
            try {
                val m = meta(context)
                if (m.getLong("completedAt", 0) > 0 && System.currentTimeMillis() - m.getLong("completedAt", 0) >= MAX_AGE_MS) {
                    data(context).delete(); m.edit().clear().apply()
                }
                var page = m.getInt("pages", 0)
                val batch = ArrayList<String>(PAGE * 10)
                val seen = HashSet<String>()
                if (page > 0) readLines(context).forEach { line -> key(line)?.let(seen::add) }
                var stop = false
                while (!stop && page < maxPages && enabled(context)) {
                    if (waitWhileBusy) {
                        var waited = 0
                        while (eu.kanade.presentation.library.components.MugiSourceHealth.busy() && waited < 600) {
                            kotlinx.coroutines.delay(5_000); waited += 5
                        }
                    }
                    // Never compete with a user's own search for AniList's rate limit.
                    while (searching.get() > 0) kotlinx.coroutines.delay(1_000)
                    var root: JsonObject? = null
                    for (attempt in 0 until 3) {
                        if (attempt > 0) kotlinx.coroutines.delay(30_000L * attempt) // outlasts the 60 s pause after a 429
                        while (searching.get() > 0) kotlinx.coroutines.delay(1_000)
                        root = MugiDiscovery.post(
                        "query(\$page:Int){Page(page:\$page,perPage:$PAGE){pageInfo{hasNextPage} media(type:MANGA,isAdult:false,sort:POPULARITY_DESC)" +
                            "{id format countryOfOrigin popularity title{english romaji native} synonyms startDate{year} coverImage{medium} description(asHtml:false) tags{name rank isMediaSpoiler}}}}",
                        buildJsonObject { put("page", page + 1) },
                        )
                        if (root != null) break
                    }
                    if (root == null) { stop = true; continue } // rate limited / offline: keep what we have, resume later
                    val p = root.obj()?.get("data").obj()?.get("Page").obj()
                    val media = p.a("media")
                    media.forEach { e ->
                        val o = e.obj() ?: return@forEach
                        val id = o.s("id")?.toIntOrNull() ?: return@forEach
                        if (!seen.add("al:$id")) return@forEach
                        val desc = clean(o.s("description").orEmpty()).take(1500)
                        val tags = o.a("tags").mapNotNull { t ->
                            val to = t.obj() ?: return@mapNotNull null
                            if (to.s("isMediaSpoiler") == "true" || (to.s("rank")?.toIntOrNull() ?: 0) < 50) null else to.s("name")
                        }.take(15)
                        if (desc.isBlank() && tags.isEmpty()) return@forEach
                        val title = o.get("title").obj()
                        val names = (listOfNotNull(title.s("english"), title.s("romaji"), title.s("native")) +
                            o.a("synonyms").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.take(6)).distinct()
                        batch += buildJsonObject {
                            put("id", id)
                            put("f", o.s("format"))
                            put("c", o.s("countryOfOrigin"))
                            put("p", o.s("popularity")?.toIntOrNull() ?: 0)
                            o.get("startDate").obj().s("year")?.toIntOrNull()?.let { put("y", it) }
                            o.get("coverImage").obj().s("medium")?.let { put("i", it) }
                            putJsonArray("n") { names.forEach { add(JsonPrimitive(it)) } }
                            put("d", desc)
                            put("t", tags.joinToString(" "))
                        }.toString()
                    }
                    page++
                    val last = p.obj()?.get("pageInfo").obj().s("hasNextPage") == "false"
                    if (batch.size >= PAGE * 10 || last || page >= maxPages) {
                        append(context, batch); batch.clear()
                        m.edit().putInt("pages", page).apply()
                        loaded = null
                    }
                    if (last) stop = true
                }
                if (batch.isNotEmpty()) { append(context, batch); m.edit().putInt("pages", page).apply(); loaded = null }
                if (page >= maxPages) m.edit().putLong("completedAt", System.currentTimeMillis()).apply()
                page
            } finally {
                building = false
            }
        }
    }

    private fun key(line: String) = Regex("\"id\":(\\d+)").find(line)?.groupValues?.get(1)?.let { "al:$it" }

    private fun append(context: Context, rows: List<String>) {
        // GZIP members can be concatenated; GZIPInputStream reads them back as one stream.
        java.io.FileOutputStream(data(context), true).use { out ->
            GZIPOutputStream(out).bufferedWriter().use { w -> rows.forEach { w.write(it); w.write("\n") } }
        }
    }

    private fun readLines(context: Context): List<String> = runCatching {
        GZIPInputStream(data(context).inputStream().buffered()).bufferedReader().use { it.readLines() }
    }.getOrDefault(emptyList())

    private class Row(val candidate: BookMatchRules.Candidate, val synopsis: String)
    @Volatile private var rows: Map<String, Row> = emptyMap()

    private fun index(context: Context): PlotIndex? {
        val f = data(context)
        if (!f.exists()) return null
        loaded?.takeIf { it.first == f.lastModified() }?.let { return it.second }
        val t0 = android.os.SystemClock.elapsedRealtime()
        val entries = ArrayList<PlotIndex.Entry>()
        val byKey = HashMap<String, Row>()
        readLines(context).forEach { line ->
            val o = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: return@forEach
            val id = o.s("id")?.toIntOrNull() ?: return@forEach
            val names = o.a("n").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            if (names.isEmpty()) return@forEach
            val format = o.s("f")
            val country = o.s("c")
            val kind = if (format == "NOVEL") "NOVEL" else BookMatchRules.kindOf(country)
            val c = BookMatchRules.Candidate(id = id, names = names, format = format, country = country,
                year = o.s("y")?.toIntOrNull(), cover = o.s("i"), kind = kind,
                ids = mapOf("al" to id.toString()), providers = listOf("AniList"), popularity = o.s("p")?.toIntOrNull())
            val text = (o.s("d").orEmpty() + " " + o.s("t").orEmpty()).trim()
            val shown = when {
                kind == "NOVEL" -> "Novel"
                country == "KR" -> "Manhwa"
                country == "CN" || country == "TW" -> "Manhua"
                else -> "Manga"
            }
            entries += PlotIndex.Entry(c.key, names, shown, c.year ?: 0, c.popularity ?: 0, text)
            byKey[c.key] = Row(c, text)
        }
        if (entries.isEmpty()) return null
        val idx = PlotIndex(entries)
        rows = byKey
        loaded = f.lastModified() to idx
        lastLoadMs = android.os.SystemClock.elapsedRealtime() - t0
        return idx
    }

    /** Local candidates for a plot description: (candidate, synopsis + tags, retrieval rank). Empty when unavailable. */
    fun search(context: Context, plot: String, format: String, limit: Int = 40): List<Triple<BookMatchRules.Candidate, String, Int>> {
        if (!enabled(context) || plot.isBlank()) return emptyList()
        val idx = runCatching { index(context) }.getOrNull() ?: return emptyList()
        val snapshot = rows
        return idx.search(plot, format, limit).mapNotNull { h ->
            val r = snapshot[h.entry.key] ?: return@mapNotNull null
            Triple(r.candidate, r.synopsis, h.rank)
        }
    }

    @Volatile var lastLoadMs: Long = 0; private set

    fun size(context: Context): Int = runCatching { index(context)?.size() ?: 0 }.getOrDefault(0)
}
