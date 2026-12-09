package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.presentation.more.BookMatchRules.Candidate
import eu.kanade.presentation.more.BookMatchRules.Verdict
import eu.kanade.tachiyomi.data.library.MugiMetadata
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.track.interactor.GetTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Which work each regular-Library book is, for Reading Atlas and the Story tools.
 *
 * Evidence, strongest first:
 * 1. your choice;
 * 2. exact ids: any of your trackers (AniList, MyAnimeList, MangaUpdates, Kitsu, Shikimori, Bangumi, MangaBaka,
 *    RanobeDB, Novel Updates), one catalog link on the book's own page, or the MangaDex entry a MangaDex book is;
 *    MyAnimeList / MangaUpdates ids reach AniList through the Knowledge Base or AniList's own MyAnimeList id;
 * 3. a background check in public catalogs ([MugiCatalogs], no accounts), starting from Smart Sort's saved ids and
 *    searching by title (then by the book's other names), in the order that suits the format (MangaUpdates first
 *    for manhwa / manhua, RanobeDB for light novels…), judged by [BookMatchRules].
 *
 * A book doesn't need an AniList entry to be identified ([Match.identified]); the Story tools use the ones that
 * have one ([Match.usable]); chapter mappings, recaps and continuation points use exact ids only ([Match.trusted]).
 * Original web novels found in no catalog keep a local identity ([Status.SOURCE_ONLY]) and aren't searched again
 * until something about them changes.
 *
 * - Secret Library books are never looked at, searched or kept ([purge]).
 * - The check runs in the background, one request per service at a time, steps aside while you read or search,
 *   reuses every saved answer (shared with Smart Sort) and never writes to your trackers.
 */
object MugiBookIdentity {

    /** Bump when the matching rules change: books checked by older rules are checked again in the background. */
    private const val ENGINE = 2

    enum class Status { LINKED, VERIFIED, STRONG, SUGGESTED, UNSURE, UNMATCHED, SOURCE_ONLY }

    /** How a book was identified (for the redesign and for "where did this come from"). */
    enum class Method { USER, TRACKER, KB_ID, SOURCE_ID, SMART_SORT, TITLE_MATCH, CATALOGS, LOCAL, NONE }

    /** An AniList entry offered for a book: cover, format badge, authors and year tell a novel from its adaptations. */
    data class Choice(
        val aniListId: Int,
        val title: String,
        val detail: String,
        val cover: String? = null,
        val format: String = "",
        val authors: String = "",
        val year: Int? = null,
    )

    data class Match(
        val mangaId: Long,
        val title: String,
        val aniListId: Int?,
        val status: Status,
        /** Where the match came from, shown to the person ("From your AniList tracker", "Matched by title and author"). */
        val source: String,
        val choices: List<Choice> = emptyList(),
        /** A suggestion strong enough for "Confirm all": authors match, nothing similar competes. */
        val strong: Boolean = false,
        val cover: String? = null,
        val authors: String = "",
        val method: Method = Method.NONE,
        /** The work's ids in each catalog ("al", "mal", "mu", "mb", "md", "kt", "bgm", "rdb", "nu"). */
        val ids: Map<String, String> = emptyMap(),
        /** The catalogs that identified it. */
        val providers: List<String> = emptyList(),
        /** Smart Sort's format for the report ("Manhwa", "Light Novels"…). */
        val kindLabel: String = "",
        /** Short reason code for the report (exact, catalogs, title, review, source-only, not-found, unreachable…). */
        val reason: String = "",
        /** The exact ids it was linked by (trackers, source links), before anything was looked up. */
        val exact: Map<String, String> = emptyMap(),
    ) {
        /** Chapter mappings, recaps and continuation points: exact ids or your own choice only. */
        val trusted: Boolean get() = status == Status.LINKED && aniListId != null
        /** Story discovery: identified and on AniList. */
        val usable: Boolean get() = aniListId != null && (status == Status.LINKED || status == Status.VERIFIED || status == Status.STRONG)
        /** Known work (an exact id, two catalogs, title and author, or an exact title), with or without AniList. */
        val identified: Boolean get() = status == Status.LINKED || status == Status.VERIFIED || status == Status.STRONG
    }

    /** [matched] = identified books plus source-only stories (both have an identity; neither needs you). */
    data class Counts(val matched: Int, val suggested: Int, val ambiguous: Int, val unmatched: Int, val sourceOnly: Int = 0) {
        val toCheck: Int get() = suggested + ambiguous
    }

    data class Progress(val running: Boolean, val done: Int, val total: Int)

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val _progress = MutableStateFlow(Progress(false, 0, 0))
    val progress: StateFlow<Progress> = _progress.asStateFlow()
    /** Bumped whenever a match changes, so open screens reload. */
    private val _changed = MutableStateFlow(0)
    val changed: StateFlow<Int> = _changed.asStateFlow()

    /** Per profile (the owner keeps the original file name). */
    private fun prefs(context: Context): android.content.SharedPreferences {
        val profile = runCatching { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) }.getOrDefault(eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID)
        return context.getSharedPreferences(if (profile == eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID) "mugi_identity" else "mugi_identity_$profile", Context.MODE_PRIVATE)
    }

    /**
     * Your own confirmations and rejections for books in the Secret Library: kept apart from regular-mode data (a
     * separate app-private file, keyed by the book's internal id only — no titles, covers or AniList data), never read
     * while the book is private, and moved back when it returns to the regular Library.
     */
    private fun held(context: Context) = context.getSharedPreferences(
        "mugi_identity_held_" +
            runCatching { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) }.getOrDefault(eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID),
        Context.MODE_PRIVATE,
    )

    fun lookupsOn(context: Context) = prefs(context).getBoolean("lookups", true)
    fun setLookups(context: Context, on: Boolean) { prefs(context).edit().putBoolean("lookups", on).apply() }

    // ------------------------------------------------------------------ your decisions

    fun confirm(context: Context, mangaId: Long, aniListId: Int) {
        prefs(context).edit().putInt("u$mangaId", aniListId).remove("x$mangaId").apply()
        _changed.value++
    }

    /** "Not this one": that entry is never suggested again for this book. */
    fun reject(context: Context, mangaId: Long, aniListId: Int) {
        val p = prefs(context)
        val set = p.getString("x$mangaId", "").orEmpty().split(',').filter { it.isNotBlank() }.toMutableSet().apply { add(aniListId.toString()) }
        p.edit().putString("x$mangaId", set.joinToString(",")).apply {
            if (p.getInt("u$mangaId", 0) == aniListId) remove("u$mangaId")
        }.apply()
        _changed.value++
    }

    /** "None of these": the book stays unmatched until you choose otherwise or its details change. */
    fun markNone(context: Context, mangaId: Long) { prefs(context).edit().putInt("u$mangaId", -1).apply(); _changed.value++ }

    /** Confirms only strong, unambiguous suggestions; anything else needs a look of its own. */
    fun confirmAll(context: Context, matches: List<Match>) {
        val e = prefs(context).edit()
        matches.filter { it.status == Status.SUGGESTED && it.strong && it.aniListId != null }.forEach { e.putInt("u${it.mangaId}", it.aniListId!!) }
        e.apply(); _changed.value++
    }

    /** Accepts "https://anilist.co/manga/12345/…" or a plain number. */
    fun parseAniListLink(text: String): Int? =
        Regex("anilist\\.co/manga/(\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: text.trim().toIntOrNull()?.takeIf { it > 0 }

    // ------------------------------------------------------------------ exact ids (phone only, no network)

    private val trackerKeys = mapOf(
        TrackerManager.ANILIST to ("al" to "AniList"), 1L to ("mal" to "MyAnimeList"), 7L to ("mu" to "MangaUpdates"),
        TrackerManager.KITSU to ("kt" to "Kitsu"), 4L to ("mal" to "Shikimori"), 5L to ("bgm" to "Bangumi"),
        TrackerManager.MANGABAKA to ("mb" to "MangaBaka"), TrackerManager.RANOBEDB to ("rdb" to "RanobeDB"),
        TrackerManager.NOVELUPDATES to ("nu" to "Novel Updates"),
    )

    private val linkRules = listOf(
        "al" to Regex("anilist\\.co/manga/(\\d+)"),
        "mal" to Regex("myanimelist\\.net/manga/(\\d+)"),
        "mu" to Regex("mangaupdates\\.com/series/([0-9a-z]{5,})(?:/|\\b)"),
        "kt" to Regex("kitsu\\.(?:io|app)/manga/(\\d+)"),
        "md" to Regex("mangadex\\.org/title/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})"),
        "mb" to Regex("mangabaka\\.(?:dev|org)/(\\d+)"),
    )

    /** An AniList id the book's own source states (exactly one distinct anilist.co/manga link in its details or URL). */
    internal fun sourceStatedId(lm: LibraryManga): Int? = sourceStatedIds(lm)["al"]?.toIntOrNull()

    /** Catalog ids the book's own page states (one distinct link per catalog; two different links prove nothing). */
    internal fun sourceStatedIds(lm: LibraryManga): Map<String, String> {
        val text = listOfNotNull(lm.manga.description, lm.manga.url).joinToString(" ")
        return linkRules.mapNotNull { (k, r) -> r.findAll(text).map { it.groupValues[1] }.toSet().singleOrNull()?.let { k to it } }.toMap()
    }

    private fun sourceName(lm: LibraryManga): String =
        runCatching { Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(lm.manga.source).name }.getOrDefault("")

    /** A book read through the MangaDex source is that MangaDex entry. */
    private fun mangaDexSelf(lm: LibraryManga): String? {
        if (!sourceName(lm).contains("mangadex", true)) return null
        return Regex("([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})").find(lm.manga.url)?.groupValues?.get(1)
    }

    /** Sites that publish their own original stories (no catalog lists most of them). */
    private val originalSites = listOf(
        "royal road", "royalroad", "scribble hub", "scribblehub", "wattpad", "tapas", "inkitt", "honeyfeed", "fanfiction",
        "archive of our own", "ao3", "fictionpress", "spacebattles", "sufficient velocity", "questionable questing", "webnovel",
    )

    private fun fromOriginalSite(lm: LibraryManga) = sourceName(lm).lowercase().let { n -> originalSites.any { n.contains(it) } }

    private data class Exact(val ids: Map<String, String>, val from: String, val method: Method)

    private fun exactOf(lm: LibraryManga, mine: List<tachiyomi.domain.track.model.Track>): Exact? {
        val ids = LinkedHashMap<String, String>()
        val from = ArrayList<String>()
        mine.filter { it.remoteId > 0 }.forEach { t ->
            trackerKeys[t.trackerId]?.let { (k, name) -> if (k !in ids) { ids[k] = t.remoteId.toString(); from += "your $name tracker" } }
        }
        if (ids.isNotEmpty()) return Exact(ids, "From " + from.joinToString(", "), Method.TRACKER)
        mangaDexSelf(lm)?.let { return Exact(mapOf("md" to it), "This book is read from MangaDex (its own entry and links)", Method.SOURCE_ID) }
        val stated = sourceStatedIds(lm)
        if (stated.isNotEmpty()) return Exact(stated, "Stated by the book's source (its catalog link" + (if (stated.size > 1) "s" else "") + ")", Method.SOURCE_ID)
        return null
    }

    /** AniList id for exact ids: directly, or through the Knowledge Base (MyAnimeList / MangaUpdates). */
    private fun alOf(ids: Map<String, String>, malMap: Map<Long, Int>, muMap: Map<Long, Int>): Int? =
        ids["al"]?.toIntOrNull()
            ?: ids["mal"]?.toLongOrNull()?.let { malMap[it] }
            ?: ids["mu"]?.let { BookMatchRules.muNumeric(it) }?.let { muMap[it] }

    // ------------------------------------------------------------------ reading the matches (phone only, no network)

    private fun rejected(context: Context, mangaId: Long): Set<Int> =
        prefs(context).getString("x$mangaId", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet()

    private suspend fun regularLibrary(): List<LibraryManga> {
        Vault.ensureLoaded()
        return runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList())
            .filter { it.manga.favorite && !Vault.isPrivate(it.manga.id) }.distinctBy { it.manga.id }
    }

    internal fun localOf(lm: LibraryManga): BookMatchRules.Local {
        val m = lm.manga
        val info = MugiMetadata.cached(m.id)
        val sure = info != null && (info.manual || info.confidence >= 0.75)
        val kind = info?.kind?.takeIf { sure }?.let { k ->
            when {
                k.isNovel -> "NOVEL"
                k == MugiMetadata.Kind.WEBTOON -> null
                else -> k.name
            }
        }
        return BookMatchRules.Local(
            title = m.title,
            altTitles = runCatching { MugiMetadata.altTitles(m) }.getOrDefault(emptyList()),
            authors = listOfNotNull(m.author, m.artist).filter { it.isNotBlank() }.distinct(),
            isNovel = m.isNovel,
            kind = kind,
            kindSure = info?.manual == true,
        )
    }

    private fun kindLabel(lm: LibraryManga): String =
        MugiMetadata.cached(lm.manga.id)?.kind?.label ?: if (lm.manga.isNovel) "Novels (type not sorted)" else "Comics (type not sorted)"

    /** Every regular-Library book with its match. Reads only what's saved on the phone. */
    suspend fun matches(context: Context): List<Match> = withContext(Dispatchers.IO) {
        purge(context)
        val books = regularLibrary()
        val tracks = runCatching { Injekt.get<GetTracks>().awaitAll() }.getOrDefault(emptyList()).groupBy { it.mangaId }
        val (malMap, muMap) = runCatching { MugiKnowledge.mangaByTracker(context) }.getOrDefault(emptyMap<Long, Int>() to emptyMap())
        val p = prefs(context)
        books.map { lm -> decorate(lm, resolveOne(context, lm, p, tracks, malMap, muMap)) }
    }

    private fun decorate(lm: LibraryManga, m: Match) = m.copy(
        cover = lm.manga.thumbnailUrl,
        authors = listOfNotNull(lm.manga.author, lm.manga.artist).filter { it.isNotBlank() }.distinct().joinToString(", "),
        kindLabel = kindLabel(lm),
    )

    private fun resolveOne(
        context: Context, lm: LibraryManga, p: android.content.SharedPreferences,
        tracks: Map<Long, List<tachiyomi.domain.track.model.Track>>, malMap: Map<Long, Int>, muMap: Map<Long, Int>,
    ): Match {
        val id = lm.manga.id
        val title = lm.manga.title
        val user = p.getInt("u$id", 0)
        if (user == -1) return Match(id, title, null, Status.UNMATCHED, "You chose none", method = Method.USER, reason = "you-chose-none")
        if (user > 0) return Match(id, title, user, Status.LINKED, "Confirmed by you", method = Method.USER, ids = mapOf("al" to user.toString()), reason = "you")
        val exact = exactOf(lm, tracks[id].orEmpty())
        if (exact != null) {
            // an AniList id found earlier for these exact ids (by id, never by title)
            val earlier = record(context, id)?.takeIf { it.s("st") == Status.LINKED.name && it.s("ex") == exactKey(exact.ids) }
            val al = alOf(exact.ids, malMap, muMap) ?: earlier?.s("al")?.toIntOrNull()
            val ids = exact.ids + (earlier?.get("ids") as? JsonObject)?.mapNotNull { (k, v) -> v.jsonPrimitive.contentOrNull?.let { k to it } }.orEmpty().toMap() +
                listOfNotNull(al?.let { "al" to it.toString() })
            val method = if (exact.ids["al"] == null && al != null && earlier == null) Method.KB_ID else exact.method
            val why = exact.from + if (exact.ids["al"] == null && al != null) " (linked to AniList by id)" else if (al == null) " (not on AniList: story information may be limited)" else ""
            return Match(id, title, al, Status.LINKED, why, method = method, ids = ids, providers = earlier?.strings("pv").orEmpty(), reason = "exact", exact = exact.ids)
        }
        return stored(context, lm) ?: Match(
            id, title, null, Status.UNMATCHED,
            if (lookupsOn(context)) "Not checked yet" else "Not identified (catalog look-ups are off)", reason = "not-checked",
        )
    }

    fun counts(all: List<Match>) = Counts(
        matched = all.count { it.identified || it.status == Status.SOURCE_ONLY },
        suggested = all.count { it.status == Status.SUGGESTED },
        ambiguous = all.count { it.status == Status.UNSURE },
        unmatched = all.count { it.status == Status.UNMATCHED },
        sourceOnly = all.count { it.status == Status.SOURCE_ONLY },
    )

    private fun exactKey(ids: Map<String, String>) = ids.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }

    private fun JsonObject.s(k: String): String? = this[k]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
    private fun JsonObject.strings(k: String): List<String> = (this[k] as? JsonArray)?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }.orEmpty()

    private fun record(context: Context, mangaId: Long): JsonObject? =
        prefs(context).getString("b$mangaId", null)?.let { raw -> runCatching { json.parseToJsonElement(raw) as JsonObject }.getOrNull() }

    /** The saved background check, if it still describes this book (otherwise null → the book is checked again). */
    private fun stored(context: Context, lm: LibraryManga): Match? {
        val o = record(context, lm.manga.id) ?: return null
        val fp = BookMatchRules.fingerprint(localOf(lm), MugiMetadata.cached(lm.manga.id)?.anilistId)
        if (o.s("fp") != fp) return null
        val status = runCatching { Status.valueOf(o.s("st")!!) }.getOrNull()?.takeIf { it != Status.LINKED } ?: return null
        val al = o.s("al")?.toIntOrNull()
        val no = rejected(context, lm.manga.id)
        val choices = (o["ch"] as? JsonArray).orEmpty().mapNotNull { c ->
            val co = c as? JsonObject ?: return@mapNotNull null
            val cid = co.s("id")?.toIntOrNull() ?: return@mapNotNull null
            Choice(
                cid, co.s("t").orEmpty(), co.s("d").orEmpty(), cover = co.s("c"), format = co.s("f").orEmpty(),
                authors = co.s("a").orEmpty(), year = co.s("y")?.toIntOrNull(),
            )
        }.filter { it.aniListId !in no }
        if (al != null && al in no) return Match(lm.manga.id, lm.manga.title, null, if (choices.isEmpty()) Status.UNMATCHED else Status.UNSURE, "You said it isn't the suggested entry", choices, reason = "you-said-no")
        val ids = (o["ids"] as? JsonObject)?.mapNotNull { (k, v) -> runCatching { v.jsonPrimitive.contentOrNull }.getOrNull()?.let { k to it } }.orEmpty().toMap()
        val method = when {
            o.s("smart") == "true" -> Method.SMART_SORT
            status == Status.SOURCE_ONLY -> Method.LOCAL
            o.strings("pv").size >= 2 -> Method.CATALOGS
            else -> Method.TITLE_MATCH
        }
        return Match(
            lm.manga.id, lm.manga.title, al, status, o.s("why").orEmpty(), choices, strong = o.s("strong") == "true",
            method = method, ids = ids, providers = o.strings("pv"), reason = o.s("rc").orEmpty(),
        )
    }

    private fun needsCheck(context: Context, lm: LibraryManga, current: Match): Boolean {
        if (prefs(context).getInt("u${lm.manga.id}", 0) != 0) return false
        val o = record(context, lm.manga.id)
        if (current.status == Status.LINKED) {
            // exact ids without an AniList id yet: one look-up by id (MangaDex / MangaBaka / AniList's MyAnimeList id)
            if (current.aniListId != null) return false
            if (o == null || o.s("st") != Status.LINKED.name || o.s("ex") != exactKey(current.exact)) return true
            // already looked up by id and not on AniList: once a month
            return System.currentTimeMillis() - (o.s("at")?.toLongOrNull() ?: 0L) > 30L * 86_400_000L
        }
        o ?: return true
        if (o.s("fp") != BookMatchRules.fingerprint(localOf(lm), MugiMetadata.cached(lm.manga.id)?.anilistId)) return true
        if (o.s("v")?.toIntOrNull() != ENGINE) return true
        val at = o.s("at")?.toLongOrNull() ?: 0L
        val age = System.currentTimeMillis() - at
        return when (current.status) {
            // a source-only story is searched again only when something about it changes (its fingerprint)
            Status.SOURCE_ONLY -> false
            Status.UNMATCHED -> if (o.s("rc") == "unreachable") age > 86_400_000L else age > 30L * 86_400_000L
            else -> false
        }
    }

    // ------------------------------------------------------------------ background check

    /**
     * Starts the background check (no-op when running or when look-ups are off). Never blocks the caller; waits
     * [startAfterMs] first and steps aside while you read or search.
     */
    fun startChecks(context: Context, startAfterMs: Long = 1_500) {
        if (job?.isActive == true || !lookupsOn(context)) return
        val app = context.applicationContext
        job = scope.launch {
            delay(startAfterMs)
            val all = runCatching { matches(app) }.getOrDefault(emptyList()).associateBy { it.mangaId }
            val todo = regularLibrary().filter { lm -> all[lm.manga.id]?.let { needsCheck(app, lm, it) } == true }
            if (todo.isEmpty()) return@launch
            _progress.value = Progress(true, 0, todo.size)
            todo.forEachIndexed { i, lm ->
                if (!lookupsOn(app)) return@forEachIndexed
                // reading and searching come first
                var waited = 0
                while (eu.kanade.presentation.library.components.MugiSourceHealth.busy() && waited < 30 * 60) { delay(5_000); waited += 5 }
                if (Vault.isPrivate(lm.manga.id)) return@forEachIndexed
                val current = all[lm.manga.id]
                runCatching { if (current?.status == Status.LINKED) checkExact(app, lm, current) else check(app, lm) }
                _progress.value = Progress(i + 1 < todo.size, i + 1, todo.size)
                _changed.value++
            }
            _progress.value = Progress(false, todo.size, todo.size)
        }
    }

    /** Exact ids without an AniList id: ask the catalogs by id (never by title). */
    private suspend fun checkExact(context: Context, lm: LibraryManga, current: Match) {
        val exact = current.exact
        val novel = lm.manga.isNovel
        val found = ArrayList<Candidate>()
        exact["md"]?.let { found += MugiCatalogs.mangaDexById(it).hits }
        exact["mb"]?.toLongOrNull()?.let { found += MugiCatalogs.mangaBakaById(it).hits }
        val mal = exact["mal"] ?: found.firstNotNullOfOrNull { it.ids["mal"] }
        val al = found.firstNotNullOfOrNull { it.ids["al"]?.toIntOrNull() }
            ?: mal?.toLongOrNull()?.let { m -> MugiCatalogs.anilist(null, null, novel, idMal = m).hits.singleOrNull()?.id }
        // your exact ids win over anything a catalog lists
        val ids = LinkedHashMap<String, String>().apply { found.forEach { putAll(it.ids) }; putAll(exact); al?.let { put("al", it.toString()) } }
        val o = buildJsonObject {
            put("st", Status.LINKED.name); put("ex", exactKey(exact)); put("at", System.currentTimeMillis().toString()); put("v", ENGINE)
            al?.let { put("al", it) }
            putJsonObject("ids") { ids.forEach { (k, v) -> put(k, v) } }
            put("pv", buildJsonArray { found.flatMap { it.providers }.distinct().forEach { add(it) } })
        }
        prefs(context).edit().putString("b${lm.manga.id}", o.toString()).apply()
    }

    /** The order catalogs are asked in, by format (the best coverage first; at most one request each per name). */
    private fun providerOrder(local: BookMatchRules.Local, novel: Boolean): List<String> = when {
        novel -> listOf("AniList", "MangaUpdates", "MangaBaka", "RanobeDB", "MyAnimeList", "Kitsu", "Shikimori", "Bangumi")
        local.kind == "MANHWA" || local.kind == "MANHUA" -> listOf("MangaUpdates", "AniList", "MangaBaka", "MangaDex", "MyAnimeList", "Kitsu", "Bangumi", "Shikimori")
        else -> listOf("AniList", "MangaBaka", "MangaUpdates", "MangaDex", "MyAnimeList", "Kitsu", "Shikimori", "Bangumi")
    }

    private suspend fun ask(provider: String, title: String, novel: Boolean): MugiCatalogs.Outcome = when (provider) {
        "AniList" -> MugiCatalogs.anilist(title, null, novel)
        "MangaUpdates" -> MugiCatalogs.mangaUpdates(title, novel)
        "MangaBaka" -> MugiCatalogs.mangaBaka(title, novel)
        "MangaDex" -> MugiCatalogs.mangaDex(title)
        "MyAnimeList" -> MugiCatalogs.myAnimeList(title, novel)
        "Kitsu" -> MugiCatalogs.kitsu(title, novel)
        "Shikimori" -> MugiCatalogs.shikimori(title, novel)
        "Bangumi" -> MugiCatalogs.bangumi(title, novel)
        "RanobeDB" -> MugiCatalogs.ranobeDb(title)
        else -> MugiCatalogs.Outcome(emptyList(), true)
    }

    private suspend fun check(context: Context, lm: LibraryManga) {
        val local = localOf(lm)
        val info = MugiMetadata.cached(lm.manga.id)
        val novel = local.isNovel || local.kind == "NOVEL"
        val no = rejected(context, lm.manga.id)
        val (malMap, muMap) = runCatching { MugiKnowledge.mangaByTracker(context) }.getOrDefault(emptyMap<Long, Int>() to emptyMap())
        val pool = ArrayList<Candidate>()
        val tried = LinkedHashSet<String>()
        val failed = LinkedHashSet<String>()
        fun take(name: String, o: MugiCatalogs.Outcome) { tried += name; if (!o.ok) failed += name else failed -= name; pool += o.hits }
        fun works() = BookMatchRules.cluster(pool, malMap, muMap).filter { it.id == 0 || it.id !in no }
        fun judge() = works().let { BookMatchRules.best(local, it) }

        // 1) Smart Sort's saved ids: fetched by id (no new search), then judged like any other entry
        info?.anilistId?.let { take("AniList", MugiCatalogs.anilist(null, it, novel)) }
        if (info?.anilistId == null) info?.malId?.let { take("AniList", MugiCatalogs.anilist(null, null, novel, idMal = it)) }
        info?.bakaId?.let { take("MangaBaka", MugiCatalogs.mangaBakaById(it)) }
        // 2) the Knowledge Base's multilingual title index (on the phone, when present)
        pool += runCatching { MugiKnowledge.titleCandidates(context, listOf(local.title) + local.altTitles) }.getOrDefault(emptyList())
        // 3) the catalogs, in the order that suits the format; other names when the first answers are weak
        val names = listOf(local.title) + local.altTitles
        val cjk = names.any { BookMatchRules.isCjk(it) }
        val order = providerOrder(local, novel).filter { p ->
            when (p) { "Bangumi" -> cjk; "MangaDex" -> !novel; "RanobeDB" -> novel; else -> true }
        }
        var altDone = false
        var asked = 0
        for (p in order) {
            if (!lookupsOn(context)) break
            take(p, ask(p, local.title, novel))
            asked++
            if (p == "MangaUpdates") enrichMangaUpdates(local, pool)
            val b = judge()
            if (b?.second?.verdict == Verdict.VERIFIED) break
            if (b?.second?.verdict == Verdict.STRONG && asked >= 2) break
            if (asked == 2 && !altDone && local.altTitles.isNotEmpty() && (b == null || b.second.verdict.ordinal >= Verdict.LIKELY.ordinal)) {
                altDone = true
                for (alt in local.altTitles.take(2)) for (q in order.take(2)) take(q, ask(q, alt, novel))
                if (order.take(2).contains("MangaUpdates")) enrichMangaUpdates(local, pool)
                val b2 = judge()
                if (b2?.second?.verdict == Verdict.VERIFIED || b2?.second?.verdict == Verdict.STRONG) break
            }
        }
        // stopped half-way (look-ups turned off): keep the last saved answer
        if (!lookupsOn(context)) return
        // the main catalogs must have answered before a book is called source-only or not found
        val coreDown = failed.any { it == "AniList" || it == "MangaUpdates" || it == "MangaBaka" }
        val all = works()
        val best = BookMatchRules.best(local, all)
        val verdict = best?.second?.verdict
        val bestWork = best?.first
        val choices = BookMatchRules.choices(local, all).filter { it.id > 0 }
        val status = when (verdict) {
            Verdict.VERIFIED -> Status.VERIFIED
            Verdict.STRONG -> Status.STRONG
            Verdict.LIKELY -> if (bestWork!!.id > 0) Status.SUGGESTED else if (choices.isNotEmpty()) Status.UNSURE else Status.UNMATCHED
            Verdict.UNSURE -> if (choices.isNotEmpty()) Status.UNSURE else Status.UNMATCHED
            else -> when {
                coreDown -> Status.UNMATCHED
                pool.none { BookMatchRules.titleScore(local, it) >= 0.6 } && (novel || fromOriginalSite(lm)) -> Status.SOURCE_ONLY
                else -> Status.UNMATCHED
            }
        }
        val reasons = best?.second?.reasons.orEmpty().joinToString(", ")
        val providers = bestWork?.providers?.distinct().orEmpty()
        val (why, rc) = when (status) {
            Status.VERIFIED -> (if (providers.size >= 2) "Found in ${providers.joinToString(" and ")} ($reasons)" else "Matched by title and author in ${providers.joinToString()} ($reasons)") to
                (if (providers.size >= 2) "catalogs" else "title-author")
            Status.STRONG -> "Same title in ${providers.joinToString()}, nothing similar competes ($reasons). Used for story discovery; chapter tools need an exact link." to "exact-title"
            Status.SUGGESTED -> "Suggested: $reasons" to "review-suggested"
            Status.UNSURE -> (if (verdict == Verdict.LIKELY) "Possible entry in ${providers.joinToString()} — confirm it" else "Several possible entries") to "review-ambiguous"
            Status.SOURCE_ONLY -> "Source-only story: not listed in ${tried.joinToString()}. It keeps its own identity here; external story information isn't available." to "source-only"
            else -> when {
                coreDown -> "Couldn't reach ${failed.joinToString()} — will try again later" to "unreachable"
                pool.isEmpty() -> "Not found in ${tried.joinToString()}" to "not-found"
                verdict == Verdict.LIKELY || verdict == Verdict.UNSURE -> "Possible entry in ${providers.joinToString()}, not on AniList (can't be confirmed here yet)" to "not-on-anilist"
                else -> "No entry fits closely enough (searched ${tried.joinToString()})" to "no-close-entry"
            }
        }
        val o = buildJsonObject {
            put("fp", BookMatchRules.fingerprint(local, info?.anilistId))
            put("v", ENGINE)
            put("st", status.name)
            if (status == Status.VERIFIED || status == Status.STRONG || status == Status.SUGGESTED) bestWork?.id?.takeIf { it > 0 }?.let { put("al", it) }
            if (status == Status.VERIFIED || status == Status.STRONG) putJsonObject("ids") { bestWork!!.ids.forEach { (k, v) -> put(k, v) } }
            // strong = authors match and no similar entry competes (only these may be confirmed in bulk)
            if (status == Status.SUGGESTED && best!!.second.reasons.contains("author matches") && best.second.reasons.none { it.contains("similar") }) put("strong", "true")
            put("why", why)
            put("rc", rc)
            put("pv", buildJsonArray { providers.forEach { add(it) } })
            put("tr", buildJsonArray { tried.forEach { add(it) } })
            put("fl", buildJsonArray { failed.forEach { add(it) } })
            bestWork?.kind?.let { put("kd", it) }
            put("at", System.currentTimeMillis().toString())
            // the chosen entry is the one Smart Sort had saved (its evidence, checked again here)
            if (bestWork != null && bestWork.id > 0 && bestWork.id.toLong() == info?.anilistId) put("smart", "true")
            // the suggested entry is always among the choices, so the review screen can show its cover and details
            val offered = (listOfNotNull(bestWork?.takeIf { it.id > 0 && (status == Status.SUGGESTED || status == Status.VERIFIED || status == Status.STRONG) }) + choices).distinctBy { it.id }
            put("ch", buildJsonArray { offered.forEach { c -> add(choiceJson(local, c)) } })
        }
        prefs(context).edit().putString("b${lm.manga.id}", o.toString()).apply()
    }

    /** MangaUpdates' other names and authors for its two closest results (one extra request each, cached). */
    private suspend fun enrichMangaUpdates(local: BookMatchRules.Local, pool: MutableList<Candidate>) {
        val done = pool.filter { it.providers == listOf("MangaUpdates") && it.staff.isNotEmpty() }.mapNotNull { it.ids["mu"] }.toSet()
        pool.filter { it.providers == listOf("MangaUpdates") && it.staff.isEmpty() && it.ids["mu"] !in done }
            .map { it to BookMatchRules.titleScore(local, it) }.filter { it.second >= 0.6 }
            .sortedByDescending { it.second }.take(2)
            .forEach { (c, _) -> MugiCatalogs.mangaUpdatesDetails(c.ids["mu"]!!)?.let { pool += it } }
    }

    /** Smart Sort reads the identified work's type (MANGA / MANHWA / MANHUA / NOVEL), for exact or verified books only. */
    fun identifiedKind(context: Context, mangaId: Long): String? {
        if (Vault.isPrivate(mangaId)) return null
        val o = record(context, mangaId) ?: return null
        return o.s("kd")?.takeIf { o.s("st") == Status.VERIFIED.name }
    }

    private fun choiceJson(local: BookMatchRules.Local, c: Candidate) = buildJsonObject {
        put("id", c.id); put("t", BookMatchRules.displayName(local, c.names)); put("d", detail(c))
        c.cover?.let { put("c", it) }; put("f", formatLabel(c)); put("a", c.staff.take(2).joinToString(", ")); c.year?.let { put("y", it) }
    }

    private fun formatLabel(c: Candidate) = when {
        c.format?.uppercase() == "NOVEL" || c.kind == "NOVEL" -> "Novel"
        c.format?.uppercase() == "ONE_SHOT" || c.kind == "ONESHOT" -> "One-shot"
        c.kind == "MANHWA" || c.country?.uppercase() == "KR" -> "Manhwa"
        c.kind == "MANHUA" || c.country?.uppercase() in setOf("CN", "TW", "HK") -> "Manhua"
        else -> "Manga"
    }

    fun toChoice(c: Candidate, local: BookMatchRules.Local? = null) =
        Choice(c.id, local?.let { BookMatchRules.displayName(it, c.names) } ?: c.names.firstOrNull().orEmpty(), detail(c), c.cover, formatLabel(c), c.staff.take(2).joinToString(", "), c.year)

    /** Your own search (from Book matches): AniList with the words you typed; nothing is saved until you choose. */
    suspend fun manualSearch(context: Context, mangaId: Long, text: String): List<Choice> = withContext(Dispatchers.IO) {
        val lm = regularLibrary().firstOrNull { it.manga.id == mangaId } ?: return@withContext emptyList()
        val local = localOf(lm)
        val no = rejected(context, mangaId)
        val found = MugiCatalogs.anilist(text.trim(), null, null).hits.filter { it.id !in no }
        // novels first for a novel, comics first for a comic; nothing is filtered out, the person decides
        found.sortedByDescending { (if (BookMatchRules.formatFits(local, it)) 2.0 else 0.0) + BookMatchRules.titleScore(local, it) }.map { toChoice(it, local) }
    }

    private fun detail(c: Candidate) = listOfNotNull(
        formatLabel(c),
        c.year?.toString(),
        c.staff.take(2).joinToString(", ").takeIf { it.isNotBlank() },
        c.providers.distinct().takeIf { it.isNotEmpty() && it != listOf("AniList") }?.joinToString(" + "),
    ).joinToString(" · ")

    // ------------------------------------------------------------------ diagnostic report (on the phone only)

    private val reasonLabels = linkedMapOf(
        "you" to "Confirmed by you", "exact" to "Exact id (tracker, source link or MangaDex)", "catalogs" to "Two catalogs agree",
        "title-author" to "Title and author", "exact-title" to "Exact title, nothing competing (discovery only)",
        "review-suggested" to "Needs review: suggested", "review-ambiguous" to "Needs review: several entries", "you-said-no" to "You rejected the suggestion",
        "source-only" to "Source-only story", "not-found" to "Not found in any catalog", "no-close-entry" to "Nothing close enough",
        "not-on-anilist" to "Found, but not on AniList", "unreachable" to "Catalogs unreachable (will retry)",
        "not-checked" to "Not checked yet", "you-chose-none" to "You chose none",
    )

    /**
     * Coverage by format, catalog and reason, from what's saved on the phone (regular Library only: Secret Library
     * books are never included). Optional: identification never waits for it.
     */
    suspend fun report(context: Context): String = withContext(Dispatchers.IO) {
        val all = matches(context)
        fun state(m: Match) = when (m.status) {
            Status.LINKED -> "exact"; Status.VERIFIED, Status.STRONG -> "identified"; Status.SUGGESTED, Status.UNSURE -> "review"
            Status.SOURCE_ONLY -> "source-only"; Status.UNMATCHED -> "unmatched"
        }
        val sb = StringBuilder()
        val c = counts(all)
        sb.append("Book identification report — ${all.size} books (Secret Library not included)\n")
        sb.append("Identified ${all.count { it.identified }} · source-only ${c.sourceOnly} · needs review ${c.toCheck} · unmatched ${c.unmatched}\n")
        sb.append("On AniList (story tools): ${all.count { it.usable }} · exact links (chapter tools): ${all.count { it.trusted }}\n\n")
        sb.append("By format (exact / identified / review / source-only / unmatched)\n")
        all.groupBy { it.kindLabel }.toSortedMap().forEach { (k, list) ->
            val by = list.groupingBy { state(it) }.eachCount()
            sb.append("  $k (${list.size}): ${by["exact"] ?: 0} / ${by["identified"] ?: 0} / ${by["review"] ?: 0} / ${by["source-only"] ?: 0} / ${by["unmatched"] ?: 0}\n")
        }
        sb.append("\nIdentified with the help of\n")
        all.filter { it.identified }.flatMap { m -> m.providers.ifEmpty { listOf(if (m.method == Method.USER) "You" else "Exact id") } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.forEach { (p, n) -> sb.append("  $p: $n\n") }
        sb.append("\nBy reason\n")
        all.groupingBy { it.reason }.eachCount().entries.sortedByDescending { it.value }
            .forEach { (r, n) -> sb.append("  ${reasonLabels[r] ?: r.ifBlank { "Other" }}: $n\n") }
        val unreachable = all.mapNotNull { record(context, it.mangaId)?.strings("fl") }.flatten().groupingBy { it }.eachCount()
        if (unreachable.isNotEmpty()) {
            sb.append("\nCatalogs that didn't answer on the last check\n")
            unreachable.entries.sortedByDescending { it.value }.forEach { (p, n) -> sb.append("  $p: $n books\n") }
        }
        sb.append("\n").append(MugiCatalogs.CREDIT)
        sb.toString()
    }

    // ------------------------------------------------------------------ Secret Library

    /**
     * Deletes everything saved about books now in the Secret Library: their matches and choices here, and Reading
     * Atlas' saved AniList copies for entries that only a private book used.
     */
    suspend fun purge(context: Context) = withContext(Dispatchers.IO) {
        Vault.ensureLoaded()
        val p = prefs(context)
        val privateIds = p.all.keys.mapNotNull { k -> if (k.length > 1 && k[0] in "bux") k.substring(1).toLongOrNull() else null }
            .filter { Vault.isPrivate(it) }.toSet()
        val gone = HashSet<Int>()
        if (privateIds.isNotEmpty()) {
            val e = p.edit()
            val h = held(context).edit()
            privateIds.forEach { id ->
                p.getInt("u$id", 0).takeIf { it > 0 }?.let { gone += it }
                p.getString("b$id", null)?.let { runCatching { (json.parseToJsonElement(it) as JsonObject)["al"]?.jsonPrimitive?.intOrNull }.getOrNull() }?.let { gone += it }
                // your decisions are kept aside (restored when the book returns); the derived check is simply dropped
                if (p.contains("u$id")) h.putInt("u$id", p.getInt("u$id", 0))
                p.getString("x$id", null)?.let { h.putString("x$id", it) }
                e.remove("b$id").remove("u$id").remove("x$id")
            }
            h.apply()
            e.apply()
        }
        // books that came back to the regular Library get your decisions back
        val hp = held(context)
        val back = hp.all.keys.mapNotNull { k -> if (k.length > 1 && k[0] in "ux") k.substring(1).toLongOrNull() else null }.toSet().filter { !Vault.isPrivate(it) }
        if (back.isNotEmpty()) {
            val e = p.edit()
            val h = hp.edit()
            back.forEach { id ->
                if (hp.contains("u$id")) e.putInt("u$id", hp.getInt("u$id", 0))
                hp.getString("x$id", null)?.let { e.putString("x$id", it) }
                h.remove("u$id").remove("x$id")
            }
            e.apply(); h.apply()
        }
        // Reading Atlas copies (keyed by AniList id): drop the ones a private book links to and no regular book does
        val tracks = runCatching { Injekt.get<GetTracks>().awaitAll() }.getOrDefault(emptyList())
            .filter { it.trackerId == TrackerManager.ANILIST && it.remoteId > 0 }
        tracks.filter { Vault.isPrivate(it.mangaId) }.forEach { gone += it.remoteId.toInt() }
        if (gone.isEmpty()) return@withContext
        val stillUsed = tracks.filter { !Vault.isPrivate(it.mangaId) }.map { it.remoteId.toInt() }.toSet() +
            p.all.entries.filter { it.key.startsWith("u") }.mapNotNull { (it.value as? Int)?.takeIf { v -> v > 0 } }
        val atlas = context.getSharedPreferences("mugi_reading_atlas", Context.MODE_PRIVATE)
        val e = atlas.edit()
        (gone - stillUsed).forEach { al -> listOf("v2m", "v2t", "m", "t").forEach { e.remove("$it$al") } }
        e.apply()
    }
}
