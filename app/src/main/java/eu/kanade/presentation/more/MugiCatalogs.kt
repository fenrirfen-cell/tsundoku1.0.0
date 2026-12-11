package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.net.URLEncoder
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * Public book catalogs, read without any account (book identification and Smart Sort share this).
 *
 * - AniList, MangaUpdates, MangaBaka, MangaDex, MyAnimeList (the app's registered client id, no sign-in), Kitsu,
 *   Shikimori, Bangumi and RanobeDB: only the book's title (or a catalog id) is sent, never anything about you.
 * - One pace per service for the whole app ([paced]: Smart Sort uses the same gates), a pause after "too many
 *   requests", an honest User-Agent (MangaDex requires one) and a shared on-phone cache ([cached]) so the same
 *   question is never asked twice in two weeks.
 * - MangaDex: non-commercial use with credit, as its API policy asks ("Book details from … MangaDex").
 * - Nothing is ever written to a catalog or to your tracker lists.
 */
object MugiCatalogs {

    /** What one catalog answered: its entries, and whether it answered at all ([ok] = false: try again later). */
    data class Outcome(val hits: List<Candidate>, val ok: Boolean)

    /** Optional book-specific gate inherited by child coroutines, rechecked after pacing and before cache writes. */
    class AccessGuard(private val predicate: () -> Boolean) : AbstractCoroutineContextElement(Key) {
        private val revoked = java.util.concurrent.atomic.AtomicBoolean(false)
        fun allowed(): Boolean {
            if (!predicate()) revoked.set(true)
            return !revoked.get()
        }
        companion object Key : CoroutineContext.Key<AccessGuard>
    }

    internal suspend fun allowed(): Boolean = coroutineContext[AccessGuard]?.allowed() != false

    // ------------------------------------------------------------------ provider registry (what each service allows)

    enum class Permit(val label: String) { YES("Yes"), PENDING("Pending"), NO("No"), NOT_APPLICABLE("—") }

    /**
     * One metadata provider: what it's used for, how it's reached, and what its terms allow. [live] = look-ups from the
     * phone; [display] = showing its text / artwork in the app; [cache] = keeping answers on the phone; [bundle] =
     * putting its data into the Knowledge Base (offline redistribution). [signIn] = what an optional sign-in through the
     * app's existing tracker or reading-source login adds. Shown in the report; the redesign can show it too.
     */
    data class Provider(
        val name: String, val access: String, val live: Permit, val display: Permit, val cache: String, val bundle: Permit,
        val signIn: String, val note: String,
    )

    val registry: List<Provider> = listOf(
        Provider("AniList", "public GraphQL API, no key", Permit.YES, Permit.YES, "14 days", Permit.NO,
            "your lists (read-only); same catalog", "Free for non-commercial use; 30 requests/min while degraded (we pace ~25/min)."),
        Provider("MyAnimeList", "official API v2 with the app's client id", Permit.YES, Permit.YES, "14 days", Permit.NO,
            "your manga list (read-only)", "Client-side storage only as long as reasonably necessary; no distributing or publishing its data."),
        Provider("MangaUpdates", "public API v1", Permit.YES, Permit.YES, "14–30 days", Permit.NO,
            "your reading lists (read-only)", "No published limits: paced 1 request / 1.5 s."),
        Provider("MangaBaka", "public API", Permit.YES, Permit.YES, "14–30 days", Permit.NO,
            "your library (read-only)", "Data CC BY-NC-SA 4.0 with credit; search 30/min, look-ups 120/min; bulk use via its database download."),
        Provider("MangaDex", "public API", Permit.YES, Permit.YES, "14–30 days", Permit.NO,
            "nothing extra for metadata", "Non-profit; credit MangaDex; no ads or paid services; honest User-Agent; ~5 requests/s max."),
        Provider("Kitsu", "public read-only API", Permit.YES, Permit.PENDING, "14 days", Permit.NO,
            "your library (read-only)", "Used to cross-check ids only; reuse terms for showing its text or images not found (pending)."),
        Provider("Shikimori", "public API", Permit.YES, Permit.PENDING, "14 days", Permit.NO,
            "your lists (read-only)", "Ids are MyAnimeList ids; used to cross-check only; display terms not confirmed."),
        Provider("Bangumi", "public API v0", Permit.YES, Permit.PENDING, "14 days", Permit.NO,
            "adult (R18) entries in search; your collections", "Chinese / Japanese names; asked only for CJK titles; display terms not confirmed."),
        Provider("RanobeDB", "public API (the app's tracker client)", Permit.YES, Permit.YES, "14 days", Permit.NO,
            "your lists (read-only)", "Light novels."),
        Provider("Novel Updates", "no API; only through your installed Novel Updates plugin", Permit.YES, Permit.YES, "14 days", Permit.NO,
            "your reading list (existing tracker login)", "Same requests the plugin makes when you browse it; one every 3 s; never past Cloudflare or logins. Translated novels."),
        Provider("Webnovel", "no API; only through your installed Webnovel plugin", Permit.YES, Permit.YES, "14 days", Permit.NO,
            "locked chapters only (not metadata)", "Same requests the plugin makes when you browse it; one every 3 s. Original web novels."),
        Provider("Royal Road", "no API; only through your installed Royal Road plugin", Permit.YES, Permit.YES, "14 days", Permit.NO,
            "your follows (not needed for metadata)", "No public API (an official one was declined); same requests the plugin makes when you browse it; one every 3 s."),
        Provider("Wikidata search", "public Action API; unmatched novels only", Permit.YES, Permit.YES, "14 days", Permit.NO,
            "—", "CC0 labels; suggestion only; no automatic verification or categorization."),
        Provider("Wikidata (Knowledge Base)", "offline, in the app", Permit.YES, Permit.YES, "bundled", Permit.YES,
            "—", "CC0: names, authors, years, ids."),
    )

    const val CREDIT = "Book details from AniList, MangaUpdates, MangaBaka, MangaDex, MyAnimeList, Kitsu, Shikimori, Bangumi and RanobeDB " +
        "(public catalogs, no account needed). Web-fiction suggestions from Wikidata (CC0). MangaDex data is used under its API policy: credit to MangaDex."

    private val json = Json { ignoreUnknownKeys = true }
    private val ua by lazy { "MugiVerse/${BuildConfig.VERSION_NAME} (Android; personal non-commercial book identification)" }
    private val client get() = Injekt.get<NetworkHelper>().client

    // ------------------------------------------------------------------ pacing (shared with Smart Sort)

    private class Gate { val lock = Mutex(); var last = 0L; var pausedUntil = 0L }
    private val gates = HashMap<String, Gate>()
    // In-memory per-process request outcomes (host:ok / host:fail / host:paused), for public benchmark diagnostics only.
    private val counts = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    private fun count(k: String) { counts.getOrPut(k) { java.util.concurrent.atomic.AtomicInteger() }.incrementAndGet() }
    fun outcomes(): Map<String, Int> = counts.mapValues { it.value.get() }

    /**
     * Runs [block] for [host] at most once per [gapMs] (one at a time, app-wide). Errors give null; "too many
     * requests" (429 / 412) leaves the service alone for a while, a 403 from MangaDex (its temporary ban) for an hour.
     */
    suspend fun <T> paced(host: String, gapMs: Long, block: suspend () -> T): T? {
        if (!allowed()) return null
        val g = synchronized(gates) { gates.getOrPut(host) { Gate() } }
        return g.lock.withLock {
            val now = System.currentTimeMillis()
            if (now < g.pausedUntil) { count("$host:paused"); return@withLock null }
            val wait = g.last + gapMs - now
            if (wait > 0) delay(wait)
            if (!allowed()) return@withLock null
            try {
                val r = withTimeoutOrNull(15_000) { if (allowed()) block() else null }
                if (!allowed()) return@withLock null
                if (r == null) note(host, false, "timed out") else note(host, true, null)
                count(if (r == null) "$host:timeout" else "$host:ok")
                r
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                val code = (e as? eu.kanade.tachiyomi.network.HttpException)?.code
                count(if (code == 429) "$host:429" else "$host:fail")
                if (code == 429 || code == 412) g.pausedUntil = System.currentTimeMillis() + if (host == "mangadex") 600_000 else 60_000
                if (code == 403 && host == "mangadex") g.pausedUntil = System.currentTimeMillis() + 3_600_000
                note(host, false, code?.let { "HTTP $it" } ?: e::class.simpleName ?: "error")
                null
            } finally {
                g.last = System.currentTimeMillis()
            }
        }
    }

    // ------------------------------------------------------------------ availability (for the report; no titles)

    /** One catalog's recent health: answers and failures (counts and times only, never what was asked). */
    data class Availability(val name: String, val ok: Int, val failed: Int, val failStreak: Int, val lastOkAt: Long, val lastFailAt: Long, val lastError: String?)

    private val hostNames = mapOf(
        "anilist" to "AniList", "mangaupdates" to "MangaUpdates", "mangabaka" to "MangaBaka", "mangadex" to "MangaDex",
        "mal" to "MyAnimeList", "kitsu" to "Kitsu", "shikimori" to "Shikimori", "bangumi" to "Bangumi", "ranobedb" to "RanobeDB", "wikidata" to "Wikidata search",
    )

    private fun stats() = app().getSharedPreferences("mugi_catalogs", Context.MODE_PRIVATE)

    private fun note(host: String, ok: Boolean, error: String?) {
        if (host !in hostNames) return
        runCatching {
            val p = stats()
            val now = System.currentTimeMillis()
            p.edit().apply {
                if (ok) {
                    putInt("$host.ok", p.getInt("$host.ok", 0) + 1); putInt("$host.streak", 0); putLong("$host.okAt", now)
                } else {
                    putInt("$host.fail", p.getInt("$host.fail", 0) + 1); putInt("$host.streak", p.getInt("$host.streak", 0) + 1)
                    putLong("$host.failAt", now); putString("$host.err", error)
                }
            }.apply()
        }
    }

    /** Every catalog's availability, for the matching report. */
    fun availability(): List<Availability> = runCatching {
        val p = stats()
        hostNames.map { (h, name) ->
            Availability(name, p.getInt("$h.ok", 0), p.getInt("$h.fail", 0), p.getInt("$h.streak", 0), p.getLong("$h.okAt", 0), p.getLong("$h.failAt", 0), p.getString("$h.err", null))
        }
    }.getOrDefault(emptyList())

    /** The catalog's last request failed (it's asked last until it answers again). */
    fun lastFailed(provider: String): Boolean {
        val host = hostNames.entries.firstOrNull { it.value == provider }?.key ?: return false
        return runCatching { stats().getInt("$host.streak", 0) > 0 }.getOrDefault(false)
    }

    /**
     * A catalog that failed 4 times in a row is left alone for 6 hours (it isn't asked, so it can't hold books up or
     * waste requests); it's tried again after that.
     */
    fun available(provider: String): Boolean {
        val host = hostNames.entries.firstOrNull { it.value == provider }?.key ?: return true
        return runCatching {
            val p = stats()
            !(p.getInt("$host.streak", 0) >= 4 && System.currentTimeMillis() - p.getLong("$host.failAt", 0) < 6 * 3_600_000L)
        }.getOrDefault(true)
    }

    // ------------------------------------------------------------------ shared cache (titles only as hashes)

    private fun app(): Context = Injekt.get<android.app.Application>()

    private fun cacheDir() = java.io.File(app().filesDir, "mugi_lookup").apply { mkdirs() }

    private fun sha(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * One answer per question for [days] days (file name = a hash of the question; no titles in names). Only
     * successful answers are kept. Returns the text and whether the service answered.
     */
    suspend fun cached(key: String, days: Int, fetch: suspend () -> String?): Pair<String?, Boolean> {
        if (!allowed()) return null to false
        val f = java.io.File(cacheDir(), sha(key))
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < days * 86_400_000L) {
            runCatching { f.readText() }.getOrNull()?.let { return it to true }
        }
        val text = fetch() ?: return null to false
        if (!allowed()) return null to false
        runCatching { f.writeText(text) }
        trim()
        return text to true
    }

    /** Keeps the cache under ~20 MB (oldest answers go first). */
    private fun trim() {
        val files = cacheDir().listFiles()?.toList().orEmpty()
        var total = files.sumOf { it.length() }
        if (total < 20_000_000L) return
        files.sortedBy { it.lastModified() }.forEach { if (total > 15_000_000L) { total -= it.length(); it.delete() } }
    }

    private suspend fun get(host: String, gap: Long, key: String, days: Int, request: () -> Request): Pair<String?, Boolean> =
        cached(key, days) {
            paced(host, gap) {
                client.newCall(request()).await().use { r ->
                    when {
                        r.isSuccessful -> r.body.string()
                        r.code == 404 -> "" // no such entry: a valid, empty answer
                        else -> throw eu.kanade.tachiyomi.network.HttpException(r.code)
                    }
                }
            }
        }

    private fun req(url: String, vararg headers: Pair<String, String>) =
        Request.Builder().url(url).header("User-Agent", ua).apply { headers.forEach { (k, v) -> header(k, v) } }.build()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    // ------------------------------------------------------------------ json helpers

    private fun parse(text: String?): JsonElement? = text?.takeIf { it.isNotBlank() }?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }
    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonElement?.arr() = (this as? JsonArray).orEmpty()
    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject?.s(k: String) = this?.get(k).str()
    private fun yearOf(s: String?) = s?.take(4)?.toIntOrNull()?.takeIf { it in 1900..2100 }

    // ------------------------------------------------------------------ AniList

    /**
     * AniList's public API. One query shape for book identification and Smart Sort, so both share the cached answer.
     * [novel] = only novels / only comics / both.
     */
    suspend fun anilistText(search: String?, id: Long?, novel: Boolean?, idMal: Long? = null): String? {
        // only real ids reach AniList (another catalog's id, or a list key, never does)
        if ((id != null && id <= 0) || (idMal != null && idMal <= 0) || (search == null && id == null && idMal == null)) return null
        val fmt = when (novel) { true -> ",format_in:[NOVEL]"; false -> ",format_not_in:[NOVEL]"; null -> "" }
        val q = "query(\$s:String,\$id:Int,\$mal:Int){Page(perPage:8){media(search:\$s,id:\$id,idMal:\$mal,type:MANGA$fmt){id idMal format countryOfOrigin " +
            "title{romaji english native} synonyms description(asHtml:false) genres tags{name} startDate{year} coverImage{medium} popularity " +
            "staff(perPage:6){edges{role node{name{full native alternative}}}}}}}"
        val body = buildJsonObject {
            put("query", q)
            put("variables", buildJsonObject { if (search != null) put("s", search); if (id != null) put("id", id); if (idMal != null) put("mal", idMal) })
        }.toString()
        return cached("al|$body", 14) {
            paced("anilist", 2_400) {
                client.newCall(
                    Request.Builder().url("https://graphql.anilist.co").header("User-Agent", ua)
                        .post(body.toRequestBody("application/json".toMediaType())).build(),
                ).await().use { r -> if (r.isSuccessful) r.body.string() else throw eu.kanade.tachiyomi.network.HttpException(r.code) }
            }
        }.first
    }

    suspend fun anilist(search: String?, id: Long? = null, novel: Boolean?, idMal: Long? = null): Outcome {
        val text = anilistText(search, id, novel, idMal) ?: return Outcome(emptyList(), false)
        return Outcome(parseAniList(text), true)
    }

    fun parseAniList(text: String): List<Candidate> =
        parse(text).obj()?.get("data").obj()?.get("Page").obj()?.get("media").arr().mapNotNull { m ->
            val o = m.obj() ?: return@mapNotNull null
            val t = o["title"].obj()
            val staff = o["staff"].obj()?.get("edges").arr().mapNotNull { e ->
                val eo = e.obj() ?: return@mapNotNull null
                val role = eo.s("role").orEmpty().lowercase()
                // only the people who wrote or drew it (not translators, letterers or editors)
                if (!(role.contains("story") || role.contains("art") || role.contains("original creator") || role.contains("author") || role.isEmpty())) return@mapNotNull null
                val n = eo["node"].obj()?.get("name").obj() ?: return@mapNotNull null
                listOfNotNull(n.s("full"), n.s("native")) + n["alternative"].arr().mapNotNull { it.str() }
            }.flatten()
            val id = o.s("id")?.toIntOrNull() ?: return@mapNotNull null
            val mal = o.s("idMal")
            val country = o.s("countryOfOrigin")
            Candidate(
                id = id,
                names = listOfNotNull(t.s("english"), t.s("romaji"), t.s("native")) + o["synonyms"].arr().mapNotNull { it.str() },
                format = o.s("format"),
                country = country,
                year = o["startDate"].obj().s("year")?.toIntOrNull(),
                staff = staff,
                cover = o["coverImage"].obj().s("medium"),
                kind = if (o.s("format") == "NOVEL") "NOVEL" else BookMatchRules.kindOf(country),
                ids = listOfNotNull("al" to id.toString(), mal?.let { "mal" to it }).toMap(),
                providers = listOf("AniList"),
                popularity = o.s("popularity")?.toIntOrNull(),
                synopsis = o.s("description")?.take(2000),
            )
        }

    /** Detective-only title verification with synopsis in the same response. The normal title lookup/cache is unchanged. */
    suspend fun anilistPlotTitle(search: String, novel: Boolean?): List<Pair<Candidate, String>> {
        val fmt = when (novel) { true -> ",format_in:[NOVEL]"; false -> ",format_not_in:[NOVEL]"; null -> "" }
        val q = "query(\$s:String){Page(perPage:8){media(search:\$s,type:MANGA,isAdult:false$fmt){id idMal format countryOfOrigin " +
            "title{romaji english native} synonyms startDate{year} coverImage{medium} popularity description(asHtml:false)}}}"
        val body = buildJsonObject {
            put("query", q)
            putJsonObject("variables") { put("s", search) }
        }.toString()
        val text = paced("anilist", 2_400) {
            client.newCall(
                Request.Builder().url("https://graphql.anilist.co").header("User-Agent", ua)
                    .post(body.toRequestBody("application/json".toMediaType())).build(),
            ).awaitSuccess().use { r -> r.body.string() }
        } ?: return emptyList()
        val descriptions = parse(text).obj()?.get("data").obj()?.get("Page").obj()?.get("media").arr()
            .mapNotNull { e -> val o = e.obj() ?: return@mapNotNull null; val id = o.s("id")?.toIntOrNull() ?: return@mapNotNull null; id to o.s("description").orEmpty() }.toMap()
        return parseAniList(text).map { c -> c to descriptions[c.id].orEmpty() }
    }

    /** Bounded aliased exact-title discovery: one paced request, up to four candidate names. */
    suspend fun anilistPlotTitles(searches: List<String>, novel: Boolean?): Map<String, List<Pair<Candidate, String>>> {
        val names = searches.filter { it.isNotBlank() }.distinct().take(4)
        if (names.isEmpty()) return emptyMap()
        val fmt = when (novel) { true -> ",format_in:[NOVEL]"; false -> ",format_not_in:[NOVEL]"; null -> "" }
        val fields = "id idMal format countryOfOrigin title{romaji english native} synonyms startDate{year} coverImage{medium} popularity description(asHtml:false)"
        val params = names.indices.joinToString(",") { "\$s${it}:String" }
        val pages = names.indices.joinToString(" ") { "p${it}:Page(perPage:5){media(search:\$s${it},type:MANGA,isAdult:false$fmt){$fields}}" }
        val body = buildJsonObject {
            put("query", "query($params){$pages}")
            putJsonObject("variables") { names.forEachIndexed { i, name -> put("s$i", name) } }
        }.toString()
        val text = paced("anilist", 2_400) {
            client.newCall(Request.Builder().url("https://graphql.anilist.co").header("User-Agent", ua)
                .post(body.toRequestBody("application/json".toMediaType())).build()).awaitSuccess().use { it.body.string() }
        } ?: return emptyMap()
        val data = parse(text).obj()?.get("data").obj() ?: return emptyMap()
        return names.mapIndexedNotNull { i, name ->
            val page = data["p$i"].obj() ?: return@mapIndexedNotNull null
            val descriptions = page["media"].arr().mapNotNull { e ->
                val o = e.obj() ?: return@mapNotNull null
                val id = o.s("id")?.toIntOrNull() ?: return@mapNotNull null
                id to o.s("description").orEmpty()
            }.toMap()
            val wrapped = buildJsonObject { putJsonObject("data") { put("Page", page) } }.toString()
            name to parseAniList(wrapped).map { c -> c to descriptions[c.id].orEmpty() }
        }.toMap()
    }

    // ------------------------------------------------------------------ MangaBaka (lists every catalog's id)

    suspend fun mangaBaka(search: String, novel: Boolean): Outcome {
        val url = "https://api.mangabaka.org/v1/series/search?q=${enc(search)}&" + if (novel) "type=novel" else "type_not=novel"
        val (text, ok) = get("mangabaka", 2_200, "mb|$url", 14) { req(url) }
        return Outcome(parse(text).obj()?.get("data").arr().mapNotNull { parseMangaBaka(it.obj()) }, ok)
    }

    suspend fun mangaBakaById(id: Long): Outcome {
        val url = "https://api.mangabaka.org/v1/series/$id"
        val (text, ok) = get("mangabaka", 2_200, "mb|$url", 30) { req(url) }
        return Outcome(listOfNotNull(parseMangaBaka(parse(text).obj()?.get("data").obj())), ok)
    }

    fun parseMangaBaka(o: JsonObject?): Candidate? {
        o ?: return null
        val id = o.s("id") ?: return null
        if (o.s("merged_with") != null) return null
        val src = o["source"].obj()
        fun sid(vararg k: String) = k.firstNotNullOfOrNull { key -> src?.get(key).let { it.obj().s("id") ?: it.str() } }
        val ids = buildMap {
            put("mb", id)
            sid("anilist")?.let { put("al", it) }
            sid("my_anime_list", "myanimelist")?.let { put("mal", it) }
            sid("manga_updates", "mangaupdates")?.let { put("mu", it) }
            sid("mangadex")?.let { put("md", it) }
            sid("kitsu")?.takeIf { it.all(Char::isDigit) }?.let { put("kt", it) }
        }
        return Candidate(
            id = ids["al"]?.toIntOrNull() ?: 0,
            names = (o["titles"].arr().mapNotNull { it.obj().s("title") } +
                listOfNotNull(o.s("title"), o.s("native_title"), o.s("romanized_title")) +
                o["secondary_titles"].obj().orEmpty().values.flatMap { group -> group.arr().mapNotNull { it.obj().s("title") } }).distinct().take(80),
            format = null,
            year = yearOf(o["published"].obj().s("start_date")) ?: o.s("year")?.toIntOrNull(),
            staff = o["authors"].arr().mapNotNull { it.str() } + o["artists"].arr().mapNotNull { it.str() },
            cover = o["cover"].obj()?.get("x250").obj().s("x1"),
            kind = BookMatchRules.kindOf(o.s("type")),
            ids = ids,
            providers = listOf("MangaBaka"),
            synopsis = o.s("description")?.take(2000),
        )
    }

    /** Explicit plot search only: resolve public tag labels, never send the raw plot to title search.
     * MangaBaka v2 filters by numeric tags; use existing rate gate and cache. No bulk crawl.
     */
    suspend fun mangaBakaPlotTags(labels: List<String>, kind: String?): List<Pair<Candidate, String>> {
        val tags = mutableListOf<String>()
        for (label in labels.distinct().take(2)) {
            val url = "https://api.mangabaka.org/v1/tags?q=${enc(label)}"
            val (text, _) = get("mangabaka", 2_200, "mb|$url", 14) { req(url) }
            val matches = parse(text).obj()?.get("data").arr().mapNotNull { it.obj() }
            matches.firstOrNull { BookMatchRules.compact(it.s("name").orEmpty()) == BookMatchRules.compact(label) }
                ?.s("id")?.takeIf { it.all(Char::isDigit) }?.let { tags += it }
        }
        if (tags.isEmpty()) return emptyList()
        val query = tags.distinct().joinToString("&") { "tag=$it" }
        val type = kind?.lowercase()?.takeIf { it in setOf("manga", "manhwa", "manhua", "novel") }
        val url = "https://api.mangabaka.org/v2/series/search?limit=12&content_rating=safe&content_rating=suggestive&$query" +
            (type?.let { "&type=$it" } ?: "")
        val (text, _) = get("mangabaka", 2_200, "mb|$url", 14) { req(url) }
        val rows = parse(text).obj()?.get("data").arr().mapNotNull { it.obj() }.take(12)
        val out = mutableListOf<Pair<Candidate, String>>()
        for ((index, o) in rows.withIndex()) {
            val details = if (o.s("description").isNullOrBlank() && index < 2) {
                o.s("id")?.toLongOrNull()?.let { mangaBakaWork(it) }
            } else null
            val item = details ?: o
            val c = parseMangaBaka(item) ?: continue
            val description = item.s("description").orEmpty()
            if (c.names.isNotEmpty() && description.isNotBlank()) out += c to description
        }
        return out
    }

    // ------------------------------------------------------------------ MangaUpdates (public search, no account)

    suspend fun mangaUpdates(search: String, novel: Boolean): Outcome {
        val body = buildJsonObject { put("search", search); put("perpage", 8) }.toString()
        val (text, ok) = cached("mu|$body", 14) {
            paced("mangaupdates", 1_500) {
                client.newCall(
                    Request.Builder().url("https://api.mangaupdates.com/v1/series/search").header("User-Agent", ua)
                        .post(body.toRequestBody("application/json".toMediaType())).build(),
                ).await().use { r -> if (r.isSuccessful) r.body.string() else throw eu.kanade.tachiyomi.network.HttpException(r.code) }
            }
        }
        val hits = parseMangaUpdatesSearch(text).filter { (it.kind == "NOVEL") == novel }
        return Outcome(hits, ok)
    }

    fun parseMangaUpdatesSearch(text: String?): List<Candidate> = parse(text).obj()?.get("results").arr().mapNotNull { r ->
        val ro = r.obj() ?: return@mapNotNull null
        val rec = ro["record"].obj() ?: return@mapNotNull null
        val id = rec.s("series_id") ?: return@mapNotNull null
        Candidate(
            id = 0,
            names = listOfNotNull(rec.s("title"), ro.s("hit_title")).distinct(),
            format = null,
            year = yearOf(rec.s("year")),
            cover = rec["image"].obj()?.get("url").obj().s("thumb"),
            kind = BookMatchRules.kindOf(rec.s("type")),
            ids = mapOf("mu" to id),
            providers = listOf("MangaUpdates"),
            synopsis = rec.s("description")?.take(2000),
        )
    }

    /** One series with its other names and authors (only fetched for close search results). */
    suspend fun mangaUpdatesDetails(id: String): Candidate? {
        val url = "https://api.mangaupdates.com/v1/series/$id"
        val (text, _) = get("mangaupdates", 1_500, "mu|$url", 30) { req(url) }
        val o = parse(text).obj() ?: return null
        return Candidate(
            id = 0,
            names = listOfNotNull(o.s("title")) + o["associated"].arr().mapNotNull { it.obj().s("title") },
            format = null,
            year = yearOf(o.s("year")),
            staff = o["authors"].arr().mapNotNull { it.obj().s("name") },
            cover = o["image"].obj()?.get("url").obj().s("thumb"),
            kind = BookMatchRules.kindOf(o.s("type")),
            ids = mapOf("mu" to (o.s("series_id") ?: id)),
            providers = listOf("MangaUpdates"),
            synopsis = o.s("description")?.take(2000),
        )
    }

    /** A MangaUpdates series in full (related series, status, publishers, anime note): the same cached answer as [mangaUpdatesDetails]. */
    suspend fun mangaUpdatesSeries(id: String): JsonObject? {
        val url = "https://api.mangaupdates.com/v1/series/$id"
        return parse(get("mangaupdates", 1_500, "mu|$url", 30) { req(url) }.first).obj()
    }

    /** A MyAnimeList manga's publication info and related works (app client id, no sign-in). */
    suspend fun myAnimeListWork(id: Long): JsonObject? {
        val fields = "status,num_volumes,num_chapters,start_date,end_date,main_picture,related_manga,related_anime"
        val url = "https://api.myanimelist.net/v2/manga/$id?fields=${enc(fields)}"
        return parse(get("mal", 1_000, "mal|$url", 14) { req(url, "X-MAL-CLIENT-ID" to eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi.PUBLIC_CLIENT_ID) }.first).obj()
    }

    /** A MangaBaka series in full (status, published dates, totals, cover). */
    suspend fun mangaBakaWork(id: Long): JsonObject? {
        val url = "https://api.mangabaka.org/v1/series/$id"
        return parse(get("mangabaka", 2_200, "mb|$url", 30) { req(url) }.first).obj()?.get("data").obj()
    }

    /**
     * AniList anime entries for MyAnimeList anime ids — an exact id-to-id look-up (never by title), so Watch opens the
     * right show. One request for all of a book's adaptations.
     */
    suspend fun aniListAnimeByMal(malIds: List<Long>): List<JsonObject> {
        if (malIds.none { it > 0 }) return emptyList()
        val q = "query(\$ids:[Int]){Page(perPage:25){media(idMal_in:\$ids,type:ANIME){id idMal format status episodes " +
            "title{romaji english native} startDate{year month day} coverImage{medium}}}}"
        val body = buildJsonObject { put("query", q); put("variables", buildJsonObject { put("ids", buildJsonArray { malIds.filter { it > 0 }.sorted().forEach { add(it) } }) }) }.toString()
        val text = cached("al|$body", 14) {
            paced("anilist", 2_400) {
                client.newCall(
                    Request.Builder().url("https://graphql.anilist.co").header("User-Agent", ua)
                        .post(body.toRequestBody("application/json".toMediaType())).build(),
                ).execute().use { r -> if (r.isSuccessful) r.body.string() else throw eu.kanade.tachiyomi.network.HttpException(r.code) }
            }
        }.first
        return parse(text).obj()?.get("data").obj()?.get("Page").obj()?.get("media").arr().mapNotNull { it.obj() }
    }

    /** Smart Sort's MangaUpdates evidence without an account (same answers, same cache). */
    suspend fun mangaUpdatesAsTracks(search: String, novel: Boolean): List<TrackSearch> =
        mangaUpdates(search, novel).hits.map { c ->
            TrackSearch.create(7L).apply {
                remote_id = c.ids["mu"]?.toLongOrNull() ?: 0L
                title = c.names.firstOrNull().orEmpty()
                synonyms = c.names.drop(1)
                publishing_type = when (c.kind) { "MANHWA" -> "Manhwa"; "MANHUA" -> "Manhua"; "NOVEL" -> "Novel"; "MANGA", "ONESHOT" -> "Manga"; else -> "" }
                tracking_url = ""
            }
        }

    // ------------------------------------------------------------------ MangaDex (credit: MangaDex)

    private const val MD_INCLUDES = "includes[]=author&includes[]=artist&contentRating[]=safe&contentRating[]=suggestive&contentRating[]=erotica&contentRating[]=pornographic"

    suspend fun mangaDex(search: String): Outcome {
        val url = "https://api.mangadex.org/manga?title=${enc(search)}&limit=8&$MD_INCLUDES"
        val (text, ok) = get("mangadex", 1_500, "md|$url", 14) { req(url) }
        return Outcome(parse(text).obj()?.get("data").arr().mapNotNull { parseMangaDex(it.obj()) }, ok)
    }

    suspend fun mangaDexById(uuid: String): Outcome {
        val url = "https://api.mangadex.org/manga/$uuid?$MD_INCLUDES"
        val (text, ok) = get("mangadex", 1_500, "md|$url", 30) { req(url) }
        return Outcome(listOfNotNull(parseMangaDex(parse(text).obj()?.get("data").obj())), ok)
    }

    fun parseMangaDex(o: JsonObject?): Candidate? {
        o ?: return null
        val id = o.s("id") ?: return null
        val a = o["attributes"].obj() ?: return null
        val names = a["title"].obj()?.values?.mapNotNull { it.str() }.orEmpty() +
            a["altTitles"].arr().flatMap { it.obj()?.values?.mapNotNull { v -> v.str() }.orEmpty() }
        val links = a["links"].obj()
        val ids = buildMap {
            put("md", id)
            links.s("al")?.let { put("al", it) }
            links.s("mal")?.let { put("mal", it) }
            links.s("mu")?.let { put("mu", it) }
            links.s("kt")?.takeIf { it.all(Char::isDigit) }?.let { put("kt", it) }
            links.s("nu")?.let { put("nu", it) }
        }
        val kind = when (a.s("originalLanguage")?.lowercase()) { "ja" -> "MANGA"; "ko" -> "MANHWA"; "zh", "zh-hk", "zh-ro" -> "MANHUA"; else -> null }
        return Candidate(
            id = ids["al"]?.toIntOrNull() ?: 0,
            names = names.distinct(),
            format = "MANGA", // MangaDex only has comics
            year = a.s("year")?.toIntOrNull(),
            staff = o["relationships"].arr().mapNotNull { r -> r.obj()?.takeIf { it.s("type") == "author" || it.s("type") == "artist" }?.get("attributes").obj().s("name") },
            kind = kind,
            ids = ids,
            providers = listOf("MangaDex"),
        )
    }

    // ------------------------------------------------------------------ MyAnimeList (app client id, no sign-in)

    private const val MAL_FIELDS = "alternative_titles,media_type,start_date,authors{first_name,last_name}"

    suspend fun myAnimeList(search: String, novel: Boolean): Outcome {
        val q = search.take(64).takeIf { it.trim().length >= 3 } ?: return Outcome(emptyList(), true)
        val url = "https://api.myanimelist.net/v2/manga?q=${enc(q)}&limit=8&nsfw=true&fields=${enc(MAL_FIELDS)}"
        val (text, ok) = get("mal", 1_000, "mal|$url", 14) { req(url, "X-MAL-CLIENT-ID" to eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi.PUBLIC_CLIENT_ID) }
        val hits = parse(text).obj()?.get("data").arr().mapNotNull { parseMal(it.obj()?.get("node").obj()) }
            .filter { (it.kind == "NOVEL") == novel }
        return Outcome(hits, ok)
    }

    suspend fun myAnimeListById(id: Long): Outcome {
        val url = "https://api.myanimelist.net/v2/manga/$id?fields=${enc(MAL_FIELDS)}"
        val (text, ok) = get("mal", 1_000, "mal|$url", 30) { req(url, "X-MAL-CLIENT-ID" to eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi.PUBLIC_CLIENT_ID) }
        return Outcome(listOfNotNull(parseMal(parse(text).obj())), ok)
    }

    fun parseMal(o: JsonObject?): Candidate? {
        o ?: return null
        val id = o.s("id") ?: return null
        val alt = o["alternative_titles"].obj()
        return Candidate(
            id = 0,
            names = listOfNotNull(o.s("title"), alt.s("en"), alt.s("ja")) + alt?.get("synonyms").arr().mapNotNull { it.str() },
            format = null,
            year = yearOf(o.s("start_date")),
            staff = o["authors"].arr().mapNotNull { a -> a.obj()?.get("node").obj()?.let { listOfNotNull(it.s("first_name"), it.s("last_name")).joinToString(" ").takeIf { n -> n.isNotBlank() } } },
            kind = BookMatchRules.kindOf(o.s("media_type")),
            ids = mapOf("mal" to id),
            providers = listOf("MyAnimeList"),
        )
    }

    // ------------------------------------------------------------------ Kitsu (public)

    suspend fun kitsu(search: String, novel: Boolean): Outcome {
        val url = "https://kitsu.app/api/edge/manga?filter%5Btext%5D=${enc(search)}&page%5Blimit%5D=6&include=mappings"
        val (text, ok) = get("kitsu", 1_000, "kt|$url", 14) { req(url, "Accept" to "application/vnd.api+json") }
        return Outcome(parseKitsu(text).filter { (it.kind == "NOVEL") == novel }, ok)
    }

    fun parseKitsu(text: String?): List<Candidate> {
        val root = parse(text).obj() ?: return emptyList()
        val mappings = root["included"].arr().mapNotNull { it.obj() }.filter { it.s("type") == "mappings" }.associateBy { it.s("id") }
        return root["data"].arr().mapNotNull { d ->
            val o = d.obj() ?: return@mapNotNull null
            val id = o.s("id") ?: return@mapNotNull null
            val a = o["attributes"].obj() ?: return@mapNotNull null
            val ids = HashMap<String, String>().apply { put("kt", id) }
            o["relationships"].obj()?.get("mappings").obj()?.get("data").arr().forEach { r ->
                val m = mappings[r.obj().s("id")]?.get("attributes").obj() ?: return@forEach
                val ext = m.s("externalId") ?: return@forEach
                when (m.s("externalSite")) {
                    "myanimelist/manga" -> ids["mal"] = ext
                    "anilist/manga" -> ids["al"] = ext
                    "mangaupdates" -> ids["mu"] = ext
                }
            }
            Candidate(
                id = ids["al"]?.toIntOrNull() ?: 0,
                names = listOfNotNull(a.s("canonicalTitle")) + a["titles"].obj()?.values?.mapNotNull { it.str() }.orEmpty() +
                    a["abbreviatedTitles"].arr().mapNotNull { it.str() },
                format = null,
                year = yearOf(a.s("startDate")),
                cover = a["posterImage"].obj().s("small"),
                kind = BookMatchRules.kindOf(a.s("subtype")),
                ids = ids,
                providers = listOf("Kitsu"),
            )
        }
    }

    // ------------------------------------------------------------------ Shikimori (public; its ids are MyAnimeList ids)

    suspend fun shikimori(search: String, novel: Boolean): Outcome {
        val url = "https://shikimori.io/api/${if (novel) "ranobe" else "mangas"}?search=${enc(search)}&limit=8"
        val (text, ok) = get("shikimori", 1_200, "sh|$url", 14) { req(url) }
        val hits = parse(text).arr().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val id = o.s("id") ?: return@mapNotNull null
            Candidate(
                id = 0, names = listOfNotNull(o.s("name"), o.s("russian")), format = null, year = yearOf(o.s("aired_on")),
                kind = BookMatchRules.kindOf(o.s("kind")), ids = mapOf("mal" to id), providers = listOf("Shikimori"),
            )
        }
        return Outcome(hits, ok)
    }

    // ------------------------------------------------------------------ Bangumi (public; Chinese / Japanese titles)

    suspend fun bangumi(search: String, novel: Boolean): Outcome {
        val body = buildJsonObject { put("keyword", search); putJsonObject("filter") { putJsonArray("type") { add(1) } } }.toString()
        val (text, ok) = cached("bgm|$body", 14) {
            paced("bangumi", 1_500) {
                client.newCall(
                    Request.Builder().url("https://api.bgm.tv/v0/search/subjects?limit=8").header("User-Agent", ua)
                        .post(body.toRequestBody("application/json".toMediaType())).build(),
                ).execute().use { r -> if (r.isSuccessful) r.body.string() else throw eu.kanade.tachiyomi.network.HttpException(r.code) }
            }
        }
        val hits = parse(text).obj()?.get("data").arr().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val id = o.s("id") ?: return@mapNotNull null
            val platform = o.s("platform").orEmpty()
            val isNovel = platform.contains("小说")
            if (isNovel != novel || platform.contains("画集")) return@mapNotNull null
            Candidate(
                id = 0, names = listOfNotNull(o.s("name"), o.s("name_cn")), format = if (isNovel) "NOVEL" else null,
                year = yearOf(o.s("date")), kind = if (isNovel) "NOVEL" else null, ids = mapOf("bgm" to id), providers = listOf("Bangumi"),
            )
        }
        return Outcome(hits, ok)
    }

    // ------------------------------------------------------------------ installed novel plugins (Novel Updates, Webnovel, Royal Road)

    /**
     * Novel sites without a public API, reached only through the reading-source plugin you installed for them (the
     * same requests the plugin makes when you browse it). Never their websites directly, never past Cloudflare,
     * logins or captchas: a blocked or failing plugin simply doesn't answer.
     */
    enum class NovelPlugin(val provider: String, val idKey: String, private val nameKey: String) {
        NOVEL_UPDATES("Novel Updates", "nu", "novelupdates"),
        WEBNOVEL("Webnovel", "wn", "webnovel"),
        ROYAL_ROAD("Royal Road", "rr", "royalroad"),
        ;
        fun matches(sourceName: String) = sourceName.lowercase().replace(" ", "").replace("-", "").contains(nameKey)
        companion object { fun of(provider: String) = entries.firstOrNull { it.provider == provider } }
    }

    /** The installed plugin for [p], or null (then the site simply isn't asked). */
    fun installedPlugin(p: NovelPlugin): eu.kanade.tachiyomi.source.CatalogueSource? = runCatching {
        Injekt.get<tachiyomi.domain.source.service.SourceManager>().getAll()
            .firstOrNull { it.isNovelSource && p.matches(it.name) } as? eu.kanade.tachiyomi.source.CatalogueSource
    }.getOrNull()

    /**
     * Search through an installed plugin: its closest results, with details (other names, authors, genres, status,
     * cover) for the closest one. Null when the plugin isn't installed. Cached two weeks; one request every 3 s.
     */
    data class NovelPlotHit(val candidate: Candidate, val description: String)

    suspend fun novelPlugin(p: NovelPlugin, search: String): Outcome? {
        val (text, ok) = novelPluginResponse(p, search) ?: return null
        return Outcome(parsePlugin(p, text), ok)
    }

    /** Reuse the normal plugin title lookup and its existing cache, never send a free-form plot to plugins. */
    suspend fun novelPluginPlot(p: NovelPlugin, title: String): List<NovelPlotHit> {
        val (text, _) = novelPluginResponse(p, title) ?: return emptyList()
        return parseNovelPlotHits(p, text)
    }

    internal fun parseNovelPlotHits(p: NovelPlugin, text: String?): List<NovelPlotHit> {
        val descriptions = parse(text).arr().mapNotNull { e ->
            val o = e.obj() ?: return@mapNotNull null
            val url = o.s("url") ?: return@mapNotNull null
            url to o.s("desc").orEmpty()
        }.toMap()
        return parsePlugin(p, text).map { candidate ->
            NovelPlotHit(candidate, descriptions[candidate.ids[p.idKey]].orEmpty())
        }
    }

    private suspend fun novelPluginResponse(p: NovelPlugin, search: String): Pair<String?, Boolean>? {
        val src = installedPlugin(p) ?: return null
        val (text, ok) = cached("plugin|${p.idKey}|${src.id}|$search", 14) {
            paced("plugin-${p.idKey}", 3_000) {
                val page = src.getSearchManga(1, search, src.getFilterList())
                val top = page.mangas.map { it to BookMatchRules.similarity(search, it.title) }.filter { it.second >= 0.6 }
                    .sortedByDescending { it.second }.take(3)
                buildJsonArray {
                    top.forEachIndexed { i, (m, _) ->
                        // details only for the closest result (one more request)
                        val d = if (i == 0 && allowed()) try {
                            src.getMangaDetails(m)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        } else null
                        add(
                            buildJsonObject {
                                put("url", m.url); put("title", m.title)
                                (d?.author ?: m.author)?.let { put("author", it) }; (d?.artist ?: m.artist)?.let { put("artist", it) }
                                (d?.genre ?: m.genre)?.let { put("genre", it) }
                                (d?.description)?.let { put("desc", it.take(2_000)) }
                                (d?.thumbnail_url ?: m.thumbnail_url)?.let { put("cover", it) }
                                put("status", d?.status ?: m.status)
                            },
                        )
                    }
                }.toString()
            }
        }
        return text to ok
    }

    /** The names a plugin's details list besides the title ("Associated Names", "Alternative titles"). */
    fun associatedNames(description: String?): List<String> {
        val d = description ?: return emptyList()
        val m = Regex("""(?is)(?:associated names?|alternative (?:names?|titles?)|other names?)\s*[:：]?\s*\n?(.+?)(?:\n\s*\n|\n[A-Z][A-Za-z ]{2,24}[:：]|$)""").find(d) ?: return emptyList()
        return m.groupValues[1].split('\n', ';', '|').map { it.trim().trim('-', '•', '*').trim() }
            .filter { it.length in 2..120 }.distinct().take(20)
    }

    fun parsePlugin(p: NovelPlugin, text: String?): List<Candidate> = parse(text).arr().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val url = o.s("url") ?: return@mapNotNull null
        Candidate(
            id = 0,
            names = (listOfNotNull(o.s("title")) + associatedNames(o.s("desc"))).distinct(),
            format = "NOVEL",
            staff = listOfNotNull(o.s("author"), o.s("artist")).flatMap { it.split(',', '&', '/') }.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            cover = o.s("cover"),
            kind = "NOVEL",
            ids = mapOf(p.idKey to url),
            providers = listOf(p.provider),
        )
    }

    // ------------------------------------------------------------------ Wikidata (suggestion-only fallback for web fiction)
    suspend fun webSerialSearch(title: String, query: String = title): Outcome {
        val url = "https://www.wikidata.org/w/api.php?action=wbsearchentities&language=en&format=json&limit=8&search=${enc(query)}"
        val (text, ok) = get("wikidata", 2_500, "wd|$url", 14) { req(url) }
        val result = parse(text).obj()
        if (result == null || result["search"] !is JsonArray) return Outcome(emptyList(), false)
        val hits = result["search"].arr().mapNotNull { item ->
            val o = item.obj() ?: return@mapNotNull null
            BookMatchRules.webSerialSuggestion(title, o.s("label") ?: return@mapNotNull null, o.s("description"), o.s("id") ?: return@mapNotNull null)
        }
        return Outcome(hits.distinctBy { it.key }, ok)
    }

    // ------------------------------------------------------------------ RanobeDB (light novels; public)

    suspend fun ranobeDb(search: String): Outcome {
        val tracks = paced("ranobedb", 1_500) { Injekt.get<eu.kanade.tachiyomi.data.track.TrackerManager>().ranobeDb.search(search) }
        return Outcome(
            tracks.orEmpty().map { t ->
                Candidate(
                    id = 0, names = listOf(t.title) + t.synonyms, format = "NOVEL", year = yearOf(t.start_date),
                    staff = t.authors + t.artists, kind = "NOVEL", ids = mapOf("rdb" to t.remote_id.toString()), providers = listOf("RanobeDB"),
                )
            },
            tracks != null,
        )
    }
}
