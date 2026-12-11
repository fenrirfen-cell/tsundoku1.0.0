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
import kotlinx.coroutines.async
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
    private const val ENGINE = 9 // 9: one catalog + the same work in your tracker list can confirm

    enum class Status { LINKED, VERIFIED, STRONG, SUGGESTED, UNSURE, UNMATCHED, SOURCE_ONLY }

    /** How a book was identified (for the redesign and for "where did this come from"). */
    enum class Method { USER, TRACKER, KB_ID, SOURCE_ID, SMART_SORT, TITLE_MATCH, CATALOGS, LOCAL, NONE }

    /**
     * An entry offered for a book, from any catalog: cover, format badge, authors and year tell a novel from its
     * adaptations. [aniListId] is 0 when the work isn't on AniList; [key] / [ids] identify it in every catalog.
     */
    data class Choice(
        val aniListId: Int,
        val title: String,
        val detail: String,
        val cover: String? = null,
        val format: String = "",
        val authors: String = "",
        val year: Int? = null,
        val key: String = if (aniListId > 0) "al:$aniListId" else "",
        val ids: Map<String, String> = if (aniListId > 0) mapOf("al" to aniListId.toString()) else emptyMap(),
        val providers: List<String> = emptyList(),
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
        /** The exact ids it was linked by (trackers, source links, your choice), before anything was looked up. */
        val exact: Map<String, String> = emptyMap(),
        /** The matched work's key ("al:105398", "mu:…"), to find it among [choices]. */
        val workKey: String? = aniListId?.let { "al:$it" },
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
        if (Vault.isPrivate(mangaId) || aniListId <= 0) return // only real AniList ids
        prefs(context).edit().putInt("u$mangaId", aniListId).remove("x$mangaId").remove("c$mangaId").remove("r$mangaId").apply()
        _changed.value++
    }

    /** "Not this one": that entry is never suggested again for this book. */
    fun reject(context: Context, mangaId: Long, aniListId: Int) {
        if (Vault.isPrivate(mangaId)) return
        val p = prefs(context)
        val set = p.getString("x$mangaId", "").orEmpty().split(',').filter { it.isNotBlank() }.toMutableSet().apply { add(aniListId.toString()) }
        p.edit().putString("x$mangaId", set.joinToString(",")).apply {
            if (p.getInt("u$mangaId", 0) == aniListId) remove("u$mangaId")
        }.apply()
        _changed.value++
    }

    /** "None of these": the book stays unmatched until you choose otherwise or its details change. */
    fun markNone(context: Context, mangaId: Long) { if (Vault.isPrivate(mangaId)) return; prefs(context).edit().putInt("u$mangaId", -1).remove("c$mangaId").apply(); _changed.value++ }

    /** Confirms only strong, unambiguous suggestions; anything else needs a look of its own. */
    fun confirmAll(context: Context, matches: List<Match>) {
        // V2: inferred matches always require individual confirmation.
        _changed.value++
    }

    /** Your choice from any catalog (a work doesn't need to be on AniList). Never written to any tracker. */
    fun confirmChoice(context: Context, mangaId: Long, c: Choice) = confirmIds(context, mangaId, c.ids, c.title, c.providers)

    /** "Confirm" on a suggestion or an automatic match (whatever catalog it came from). */
    fun confirmMatch(context: Context, m: Match) {
        val ids = m.ids.ifEmpty { m.aniListId?.let { mapOf("al" to it.toString()) }.orEmpty() }
        if (ids.isEmpty()) return
        confirmIds(context, m.mangaId, ids, candidateOf(m)?.title.orEmpty(), m.providers)
    }

    /** "Not this" on a suggestion or an automatic match: never offered again for this book. */
    fun rejectMatch(context: Context, m: Match) {
        if (Vault.isPrivate(m.mangaId)) return
        m.aniListId?.let { reject(context, m.mangaId, it) }
        val key = m.workKey ?: return
        val p = prefs(context)
        val set = p.getString("r${m.mangaId}", "").orEmpty().split('|').filter { it.isNotBlank() }.toMutableSet().apply { add(key) }
        p.edit().putString("r${m.mangaId}", set.joinToString("|")).apply {
            if (p.getString("c${m.mangaId}", null)?.contains(key.substringAfter(':')) == true) remove("c${m.mangaId}")
        }.apply()
        _changed.value++
    }

    /** Stores your choice by its catalog ids (AniList id too when it has one, for the older screens). */
    fun confirmIds(context: Context, mangaId: Long, ids: Map<String, String>, title: String = "", providers: List<String> = emptyList()) {
        if (Vault.isPrivate(mangaId) || ids.isEmpty()) return
        val o = buildJsonObject {
            putJsonObject("ids") { ids.forEach { (k, v) -> put(k, v) } }
            put("t", title)
            put("pv", buildJsonArray { providers.forEach { add(it) } })
        }
        prefs(context).edit().apply {
            putString("c$mangaId", o.toString())
            ids["al"]?.toIntOrNull()?.let { putInt("u$mangaId", it) } ?: remove("u$mangaId")
            remove("x$mangaId"); remove("r$mangaId")
        }.apply()
        _changed.value++
    }

    /** The matched work among a match's choices (for its cover and details). */
    fun candidateOf(m: Match): Choice? =
        m.choices.firstOrNull { m.workKey != null && it.key == m.workKey } ?: m.choices.firstOrNull { m.aniListId != null && it.aniListId == m.aniListId }

    /**
     * A pasted catalog link (AniList, MyAnimeList, MangaUpdates, MangaDex, MangaBaka, Kitsu) or a plain AniList
     * number → its ids, or null when it isn't one.
     */
    fun parseCatalogLink(text: String): Map<String, String>? {
        val t = text.trim()
        Regex("^https?://(?:www\\.)?wikidata\\.org/wiki/(Q[1-9][0-9]{0,15})/?$").matchEntire(t)?.let { return mapOf("wd" to it.groupValues[1]) }
        linkRules.forEach { (k, r) -> r.find(t)?.let { return mapOf(k to it.groupValues[1]) } }
        return t.toIntOrNull()?.takeIf { it > 0 }?.let { mapOf("al" to it.toString()) }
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

    /** "Royal Road", "Webnovel"… when the book is read from an original-fiction site. */
    private fun originalSiteName(lm: LibraryManga): String? = sourceName(lm).takeIf { fromOriginalSite(lm) }

    private data class Exact(val ids: Map<String, String>, val from: String, val method: Method, val conflict: Boolean = false)

    private fun exactOf(lm: LibraryManga, mine: List<tachiyomi.domain.track.model.Track>): Exact? {
        val ids = LinkedHashMap<String, String>()
        val from = ArrayList<String>()
        var conflict = false
        mine.filter { it.remoteId > 0 }.forEach { t ->
            trackerKeys[t.trackerId]?.let { (k, name) -> if (k !in ids) { ids[k] = t.remoteId.toString(); from += "your $name tracker" } else if (ids[k] != t.remoteId.toString()) conflict = true }
        }
        if (ids.isNotEmpty()) return Exact(ids, "From " + from.joinToString(", "), Method.TRACKER, conflict)
        mangaDexSelf(lm)?.let { return Exact(mapOf("md" to it), "This book is read from MangaDex (its own entry and links)", Method.SOURCE_ID) }
        if (MugiCatalogs.NovelPlugin.NOVEL_UPDATES.matches(sourceName(lm)) && lm.manga.url.isNotBlank()) {
            return Exact(mapOf("nu" to lm.manga.url), "This book is read from Novel Updates (its own entry)", Method.SOURCE_ID)
        }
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

    /** Works you said aren't this book, by catalog key ("mu:…", "md:…", "al:…"). */
    private fun rejectedKeys(context: Context, mangaId: Long): Set<String> =
        prefs(context).getString("r$mangaId", "").orEmpty().split('|').filter { it.isNotBlank() }.toSet() +
            rejected(context, mangaId).map { "al:$it" }

    private fun isRejected(c: Candidate, keys: Set<String>) = c.key in keys || c.ids.any { (k, v) -> "$k:$v" in keys }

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
            synopsis = m.description?.take(2000),
            year = Regex("(?im)^\\s*(?:publication year|release year|year)\\s*[:：]\\s*((?:19|20)\\d{2})\\s*$").find(m.description.orEmpty())?.groupValues?.get(1)?.toIntOrNull(),
        )
    }

    private fun kindLabel(lm: LibraryManga): String =
        MugiMetadata.cached(lm.manga.id)?.kind?.label ?: if (lm.manga.isNovel) "Novels (type not sorted)" else "Comics (type not sorted)"

    /**
     * Cinema → Library: the one regular-Library book identified as this work (exact ids such as "al", "mal", "mu";
     * identified books only). Null when none or more than one book has those ids, so the caller falls back to search.
     * Secret Library books are never returned.
     */
    suspend fun bookForIds(context: Context, ids: Map<String, String>): Long? {
        val want = ids.filterValues { it.isNotBlank() && it != "0" }
        if (want.isEmpty()) return null
        val hits = matches(context).filter { m ->
            m.identified && want.any { (k, v) -> m.ids[k] == v || (k == "al" && m.aniListId?.toString() == v) }
        }.map { it.mangaId }.distinct()
        return hits.singleOrNull()
    }

    /**
     * Discovery (at most once a day) and a capped background source check of its first cards, after
     * identification; steps aside while you read or search.
     */
    private suspend fun discover(app: Context) {
        val d = runCatching { MugiDiscovery.refresh(app) }.getOrNull() ?: return
        runCatching { MugiDiscovery.prefetchAvailability(app, d) }
    }

    /** Every regular-Library book with its match. Reads only what's saved on the phone. */
    suspend fun matches(context: Context): List<Match> = withContext(Dispatchers.IO) {
        purge(context)
        val books = regularLibrary()
        val tracks = runCatching { Injekt.get<GetTracks>().awaitAll() }.getOrDefault(emptyList()).groupBy { it.mangaId }
        val (malMap, muMap) = runCatching { MugiKnowledge.mangaByTracker(context) }.getOrDefault(emptyMap<Long, Int>() to emptyMap())
        val p = prefs(context)
        books.filterNot { Vault.isPrivate(it.manga.id) }.map { lm -> decorate(lm, resolveOne(context, lm, p, tracks, malMap, muMap)) }.filterNot { Vault.isPrivate(it.mangaId) }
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
        // your choice from any catalog (stored by its ids); an AniList id found for it later by id is added
        p.getString("c$id", null)?.let { raw -> runCatching { json.parseToJsonElement(raw) as JsonObject }.getOrNull() }?.let { c ->
            val ids = (c["ids"] as? JsonObject)?.mapNotNull { (k, v) -> runCatching { v.jsonPrimitive.contentOrNull }.getOrNull()?.let { k to it } }.orEmpty().toMap()
            if (ids.isNotEmpty()) {
                val earlier = record(context, id)?.takeIf { it.s("v")?.toIntOrNull() == ENGINE && it.s("st") == Status.LINKED.name && it.s("ex") == exactKey(ids) }
                val al = alOf(ids, malMap, muMap) ?: earlier?.s("al")?.toIntOrNull()
                val all = ids + listOfNotNull(al?.let { "al" to it.toString() })
                val where = c.strings("pv").takeIf { it.isNotEmpty() }?.joinToString(" + ")
                val key = al?.let { "al:$it" } ?: ids.entries.sortedBy { it.key }.first().let { "${it.key}:${it.value}" }
                val chosen = Choice(al ?: 0, c.s("t")?.takeIf { it.isNotBlank() } ?: "Catalog link", all.entries.sortedBy { it.key }.joinToString(" · ") { "${it.key}:${it.value}" },
                    key = key, ids = all, providers = c.strings("pv"))
                return Match(
                    id, title, al, Status.LINKED, "Confirmed by you" + (where?.let { " ($it)" } ?: ""), method = Method.USER, ids = all,
                    choices = listOf(chosen), providers = c.strings("pv"), reason = "you", exact = ids,
                    workKey = key,
                )
            }
        }
        if (user > 0) return Match(id, title, user, Status.LINKED, "Confirmed by you", method = Method.USER, ids = mapOf("al" to user.toString()), reason = "you")
        val exact = exactOf(lm, tracks[id].orEmpty())
        if (exact != null) {
            val mapped = listOfNotNull(exact.ids["al"]?.toIntOrNull(),
                exact.ids["mal"]?.toLongOrNull()?.let { malMap[it] },
                exact.ids["mu"]?.let { BookMatchRules.muNumeric(it) }?.let { muMap[it] }).distinct()
            if (exact.conflict || mapped.size > 1) return Match(id, title, null, Status.UNSURE, "Catalog IDs disagree; review your tracking links", reason = "conflicting-ids")
            // an AniList id found earlier for these exact ids (by id, never by title)
            val earlier = record(context, id)?.takeIf { it.s("v")?.toIntOrNull() == ENGINE && it.s("st") == Status.LINKED.name && it.s("ex") == exactKey(exact.ids) }
            val al = alOf(exact.ids, malMap, muMap) ?: earlier?.s("al")?.toIntOrNull()
            val ids = (earlier?.get("ids") as? JsonObject)?.mapNotNull { (k, v) -> v.jsonPrimitive.contentOrNull?.let { k to it } }.orEmpty().toMap() + exact.ids +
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
        if (o.s("v")?.toIntOrNull() != ENGINE) return null
        val fp = BookMatchRules.fingerprint(localOf(lm), MugiMetadata.cached(lm.manga.id)?.anilistId)
        if (o.s("fp") != fp) return null
        val status = runCatching { Status.valueOf(o.s("st")!!) }.getOrNull()?.takeIf { it != Status.LINKED } ?: return null
        val al = o.s("al")?.toIntOrNull()
        val no = rejected(context, lm.manga.id)
        val noKeys = rejectedKeys(context, lm.manga.id)
        val choices = (o["ch"] as? JsonArray).orEmpty().mapNotNull { c ->
            val co = c as? JsonObject ?: return@mapNotNull null
            val cid = co.s("id")?.toIntOrNull() ?: return@mapNotNull null
            val cids = (co["ids"] as? JsonObject)?.mapNotNull { (k, v) -> runCatching { v.jsonPrimitive.contentOrNull }.getOrNull()?.let { k to it } }.orEmpty().toMap()
            Choice(
                cid, co.s("t").orEmpty(), co.s("d").orEmpty(), cover = co.s("c"), format = co.s("f").orEmpty(),
                authors = co.s("a").orEmpty(), year = co.s("y")?.toIntOrNull(),
                key = co.s("k") ?: if (cid > 0) "al:$cid" else "", ids = cids.ifEmpty { if (cid > 0) mapOf("al" to cid.toString()) else emptyMap() },
                providers = co.strings("pv"),
            )
        }.filter { it.aniListId !in no && it.key !in noKeys }
        if ((al != null && al in no) || o.s("wk") in noKeys) return Match(lm.manga.id, lm.manga.title, null, if (choices.isEmpty()) Status.UNMATCHED else Status.UNSURE, "You said it isn't the suggested entry", choices, reason = "you-said-no")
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
            workKey = o.s("wk") ?: al?.let { "al:$it" },
        )
    }

    private fun needsCheck(context: Context, lm: LibraryManga, current: Match, kbVersion: Int, listsChanged: Boolean = false): Boolean {
        if (current.reason == "conflicting-ids" || prefs(context).getInt("u${lm.manga.id}", 0) != 0) return false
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
        // your tracker lists changed: books still uncertain, unmatched or source-only are checked again when a list
        // entry could be them (offline test first)
        if (listsChanged && !current.identified && current.status != Status.LINKED &&
            runCatching { MugiTrackerLists.candidates(context, localOf(lm)).isNotEmpty() }.getOrDefault(false)
        ) return true
        val at = o.s("at")?.toLongOrNull() ?: 0L
        val age = System.currentTimeMillis() - at
        return when (current.status) {
            // a source-only story: again when its details change (fingerprint, above), when a newer Knowledge Base
            // lists one of its names (checked offline first), or every 90 days for new catalog entries
            Status.SOURCE_ONLY ->
                age > 90L * 86_400_000L ||
                    ((o.s("kb")?.toIntOrNull() ?: 0) < kbVersion &&
                        runCatching { MugiKnowledge.titleCandidates(context, listOf(lm.manga.title) + MugiMetadata.altTitles(lm.manga)).isNotEmpty() }.getOrDefault(false))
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
        val profile = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(app)
        fun active() = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(app) == profile && lookupsOn(app)
        job = scope.launch {
            delay(startAfterMs)
            if (!active() || !awaitIdle(::active)) return@launch
            val all = runCatching { matches(app) }.getOrDefault(emptyList()).associateBy { it.mangaId }
            val kb = runCatching { MugiKnowledge.status(app).version }.getOrDefault(0)
            // your tracker lists (read only, at most once a day, not in incognito)
            val listsChanged = runCatching { MugiTrackerLists.refreshIfDue(app) }.getOrDefault(false)
            val todo = regularLibrary().filter { lm -> all[lm.manga.id]?.let { needsCheck(app, lm, it, kb, listsChanged) } == true }
            if (todo.isEmpty()) { if (active()) enrich(app, ::active); if (active() && awaitIdle(::active)) discover(app); return@launch }
            _progress.value = Progress(true, 0, todo.size)
            todo.forEachIndexed { i, lm ->
                if (!active() || !awaitIdle(::active)) return@forEachIndexed
                // reading and searching come first, even after a long reading session
                if (Vault.isPrivate(lm.manga.id)) return@forEachIndexed
                val current = all[lm.manga.id]
                runCatching {
                    withContext(MugiCatalogs.AccessGuard { !Vault.isPrivate(lm.manga.id) && active() && !eu.kanade.presentation.library.components.MugiSourceHealth.busy() }) {
                        if (current?.status == Status.LINKED) checkExact(app, lm, current) else check(app, lm)
                    }
                }
                _progress.value = Progress(i + 1 < todo.size, i + 1, todo.size)
                _changed.value++
            }
            _progress.value = Progress(false, todo.size, todo.size)
            if (active()) enrich(app, ::active)
            if (active() && awaitIdle(::active)) discover(app)
        }
    }

    /**
     * After identification: story information for identified books AniList doesn't list ([MugiWorkInfo]), one book at
     * a time, only when nothing fresh is saved, stepping aside while you read or search.
     */
    private suspend fun awaitIdle(active: () -> Boolean): Boolean {
        while (active() && eu.kanade.presentation.library.components.MugiSourceHealth.busy()) delay(5_000)
        return active()
    }

    private suspend fun enrich(app: Context, active: () -> Boolean) {
        if (!active()) return
        val need = runCatching { matches(app) }.getOrDefault(emptyList()).filter { MugiWorkInfo.needs(app, it) }
        var changed = false
        for (m in need) {
            if (!awaitIdle(active)) break
            if (Vault.isPrivate(m.mangaId)) continue
            val allowed = { active() && !Vault.isPrivate(m.mangaId) && !eu.kanade.presentation.library.components.MugiSourceHealth.busy() }
            runCatching { withContext(MugiCatalogs.AccessGuard(allowed)) { MugiWorkInfo.refresh(app, m, allowed) } }
            changed = true
        }
        if (changed) _changed.value++
    }

    /** Exact ids without an AniList id: ask the catalogs by id (never by title). */
    private suspend fun checkExact(context: Context, lm: LibraryManga, current: Match) {
        fun allowed() = !Vault.isPrivate(lm.manga.id) && lookupsOn(context)
        if (!allowed()) return
        val exact = current.exact
        val novel = lm.manga.isNovel
        val found = ArrayList<Candidate>()
        exact["md"]?.let { if (allowed()) found += MugiCatalogs.mangaDexById(it).hits }
        exact["mb"]?.toLongOrNull()?.let { if (allowed()) found += MugiCatalogs.mangaBakaById(it).hits }
        if (!allowed()) return
        val conflicting = found.any { candidate -> exact.any { (k, v) -> candidate.ids[k]?.let { !BookMatchRules.sameCatalogId(k, it, v) } == true } } ||
            found.flatMap { it.ids.entries }.groupBy({ it.key }, { it.value }).any { (k, values) -> values.any { !BookMatchRules.sameCatalogId(k, it, values.first()) } }
        if (conflicting) found.clear()
        val mal = exact["mal"] ?: found.firstNotNullOfOrNull { it.ids["mal"] }
        val al = found.firstNotNullOfOrNull { it.ids["al"]?.toIntOrNull() }
            ?: mal?.toLongOrNull()?.let { m -> if (allowed() && !conflicting) MugiCatalogs.anilist(null, null, novel, idMal = m).hits.singleOrNull()?.id else null }
        if (!allowed() || !MugiCatalogs.allowed()) return
        // your exact ids win over anything a catalog lists
        val ids = LinkedHashMap<String, String>().apply { found.forEach { putAll(it.ids) }; putAll(exact); al?.let { put("al", it.toString()) } }
        val o = buildJsonObject {
            put("st", Status.LINKED.name); put("ex", exactKey(exact)); put("at", System.currentTimeMillis().toString()); put("v", ENGINE)
            al?.let { put("al", it) }
            putJsonObject("ids") { ids.forEach { (k, v) -> put(k, v) } }
            put("pv", buildJsonArray { found.flatMap { it.providers }.distinct().forEach { add(it) } })
        }
        if (!Vault.isPrivate(lm.manga.id) && MugiCatalogs.allowed()) prefs(context).edit().putString("b${lm.manga.id}", o.toString()).apply()
    }

    /**
     * The order catalogs are asked in, by format — the catalogs that cover that format best first, every other one
     * as a fallback:
     * - Japanese manga: MyAnimeList, AniList, then MangaBaka, MangaUpdates, MangaDex…
     * - manhwa and webtoons: MangaUpdates, MangaBaka, then AniList, MyAnimeList, MangaDex…
     * - manhua: MangaUpdates, MangaBaka, MangaDex, then AniList, MyAnimeList…
     * - light novels: RanobeDB, MyAnimeList, AniList, then MangaUpdates, MangaBaka…
     * - web and other novels: MangaUpdates, MangaBaka, MyAnimeList, AniList, RanobeDB…
     * [kind] is Smart Sort's type (any confidence: it only changes the order, never what's accepted); without it the
     * title's script decides (Hangul → manhwa, Chinese → manhua, kana → manga). A catalog whose last request failed
     * moves to the end; one that keeps failing isn't asked at all ([MugiCatalogs.available]).
     */
    /** What kind of novel a book looks like, for the order novel catalogs are asked in. */
    enum class NovelFlavor { TRANSLATED, ENGLISH_ORIGINAL, OTHER }

    /** From the book's own details: CJK title or Chinese / Korean / Japanese genres → translated; LitRPG-style → English. */
    internal fun novelFlavor(title: String, genres: List<String>, description: String?): NovelFlavor {
        val g = (genres.joinToString(" ") + " " + description.orEmpty().take(600)).lowercase()
        val asian = listOf("chinese", "korean", "japanese", "xianxia", "wuxia", "xuanhuan", "murim", "cultivation", "c-novel", "k-novel", "web novel (cn)", "qidian")
        val western = listOf("litrpg", "gamelit", "progression fantasy", "royal road", "royalroad", "portal fantasy")
        return when {
            BookMatchRules.isCjk(title) || asian.any { it in g } -> NovelFlavor.TRANSLATED
            western.any { it in g } -> NovelFlavor.ENGLISH_ORIGINAL
            else -> NovelFlavor.OTHER
        }
    }

    internal fun providerOrder(
        kind: String?, novel: Boolean, script: BookMatchRules.Script, failing: (String) -> Boolean = { false },
        flavor: NovelFlavor = NovelFlavor.OTHER,
    ): List<String> {
        val k = kind ?: when (script) {
            BookMatchRules.Script.HANGUL -> "MANHWA"
            BookMatchRules.Script.HAN -> "MANHUA"
            BookMatchRules.Script.KANA -> "MANGA"
            else -> null
        }
        // novel sites (Novel Updates, Webnovel, Royal Road) are asked only when their plugin is installed
        val order = when {
            novel && k == "LIGHT_NOVEL" -> listOf("RanobeDB", "MyAnimeList", "AniList", "Novel Updates", "MangaUpdates", "MangaBaka", "Kitsu", "Shikimori", "Bangumi")
            novel && flavor == NovelFlavor.TRANSLATED -> listOf("Novel Updates", "MangaUpdates", "MangaBaka", "MyAnimeList", "AniList", "Webnovel", "RanobeDB", "Kitsu", "Shikimori", "Bangumi")
            novel && flavor == NovelFlavor.ENGLISH_ORIGINAL -> listOf("Royal Road", "Webnovel", "MangaUpdates", "MangaBaka", "Novel Updates", "MyAnimeList", "AniList", "RanobeDB", "Kitsu")
            novel -> listOf("Webnovel", "Novel Updates", "MangaUpdates", "MangaBaka", "Royal Road", "MyAnimeList", "AniList", "RanobeDB", "Kitsu", "Shikimori", "Bangumi")
            k == "MANHWA" || k == "WEBTOON" -> listOf("MangaUpdates", "MangaBaka", "AniList", "MyAnimeList", "MangaDex", "Kitsu", "Bangumi", "Shikimori")
            k == "MANHUA" -> listOf("MangaUpdates", "MangaBaka", "MangaDex", "AniList", "MyAnimeList", "Bangumi", "Kitsu", "Shikimori")
            k == "MANGA" -> listOf("MyAnimeList", "AniList", "MangaBaka", "MangaUpdates", "MangaDex", "Kitsu", "Shikimori", "Bangumi")
            else -> listOf("AniList", "MyAnimeList", "MangaUpdates", "MangaBaka", "MangaDex", "Kitsu", "Shikimori", "Bangumi")
        }
        return order.sortedBy { if (failing(it)) 1 else 0 }
    }

    /** One catalog's answer, or null when it can't be asked (a novel site whose plugin isn't installed). */
    private suspend fun ask(provider: String, title: String, novel: Boolean): MugiCatalogs.Outcome? = when (provider) {
        "Novel Updates", "Webnovel", "Royal Road" -> MugiCatalogs.NovelPlugin.of(provider)?.let { MugiCatalogs.novelPlugin(it, title) }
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

    /** At most this many catalog requests per book (most books need 1–3). */
    private const val MAX_REQUESTS = 10

    private suspend fun check(context: Context, lm: LibraryManga) {
        if (Vault.isPrivate(lm.manga.id)) return
        val local = localOf(lm)
        val info = MugiMetadata.cached(lm.manga.id)
        val novel = local.isNovel || local.kind == "NOVEL"
        val noKeys = rejectedKeys(context, lm.manga.id)
        val (malMap, muMap) = runCatching { MugiKnowledge.mangaByTracker(context) }.getOrDefault(emptyMap<Long, Int>() to emptyMap())
        val pool = ArrayList<Candidate>()
        val tried = LinkedHashSet<String>()
        val searched = LinkedHashSet<String>() // title queries, not cached IDs
        val failed = LinkedHashSet<String>()
        var requests = 0
        fun cost(name: String) = if (MugiCatalogs.NovelPlugin.of(name) != null) 2 else 1
        fun take(name: String, o: MugiCatalogs.Outcome?) { if (o == null) return; requests += cost(name); tried += name; if (!o.ok) failed += name else failed -= name; pool += o.hits }
        fun works() = BookMatchRules.cluster(pool, malMap, muMap).filter { !isRejected(it, noKeys) }
        suspend fun askPublic(provider: String, title: String): MugiCatalogs.Outcome? =
            if (Vault.isPrivate(lm.manga.id) || !lookupsOn(context) || requests + cost(provider) > MAX_REQUESTS) null else ask(provider, title, novel)
        fun judge() = works().let { BookMatchRules.best(local, it) }
        fun settled(asked: Int) = asked >= 2 && searched.containsAll(listOf("AniList", "MangaUpdates", "MangaBaka")) && judge()?.second?.verdict == Verdict.VERIFIED

        // cheapest first: 1) the Knowledge Base's multilingual title index (on the phone, no request)
        pool += runCatching { MugiKnowledge.titleCandidates(context, listOf(local.title) + local.altTitles) }.getOrDefault(emptyList())
        // Reuse Story Detective's offline fuzzy retrieval only when exact aliases missed.
        if (pool.none { BookMatchRules.formatFits(local, it) && BookMatchRules.authorsAgree(local, it) != false } && !Vault.isPrivate(lm.manga.id) && local.title.length >= 6) {
            pool += runCatching { MugiKnowledge.fuzzyTitles(context, local.title, 8).map { it.first } }.getOrDefault(emptyList())
        }
        //    and your own tracker lists (read only, on the phone; checked by the same rules — a list entry is never
        //    accepted on its own name alone unless it's an exact, specific title with nothing competing)
        pool += runCatching { MugiTrackerLists.candidates(context, local) }.getOrDefault(emptyList())
        // 2) Smart Sort's saved ids, fetched by id (one cached request each; no new search)
        if (!Vault.isPrivate(lm.manga.id)) info?.anilistId?.let { take("AniList", MugiCatalogs.anilist(null, it, novel)) }
        if (!Vault.isPrivate(lm.manga.id) && info?.anilistId == null) info?.malId?.let { take("AniList", MugiCatalogs.anilist(null, null, novel, idMal = it)) }
        if (!Vault.isPrivate(lm.manga.id)) info?.bakaId?.let { take("MangaBaka", MugiCatalogs.mangaBakaById(it)) }
        // 3) the catalogs by title, in the order that suits the format; other names when the first answers are weak.
        //    Catalogs that keep failing are skipped for a while; it stops as soon as the evidence is sufficient.
        val names = listOf(local.title) + local.altTitles
        val cjk = names.any { BookMatchRules.isCjk(it) }
        val orderKind = info?.kind?.name ?: local.kind
        val flavor = novelFlavor(local.title, lm.manga.genre.orEmpty(), lm.manga.description)
        val order = providerOrder(orderKind, novel, BookMatchRules.scriptOf(local.title), MugiCatalogs::lastFailed, flavor).filter { p ->
            when (p) {
                "Bangumi" -> cjk
                "MangaDex" -> !novel
                "RanobeDB" -> novel
                // a plugin isn't asked for a book read from that same site (the book already is its entry)
                "Novel Updates", "Webnovel", "Royal Road" -> novel && MugiCatalogs.NovelPlugin.of(p)?.let { np ->
                    !np.matches(sourceName(lm)) && MugiCatalogs.installedPlugin(np) != null
                } == true
                else -> true
            } && MugiCatalogs.available(p)
        }
        // Leave two units for an unmatched web-fiction search; never take them from the core catalog checks.
        val reserveWeb = novel && orderKind != "LIGHT_NOVEL"
        var altDone = false
        var asked = 0
        for (p in order) {
            if (Vault.isPrivate(lm.manga.id) || !lookupsOn(context) || requests >= MAX_REQUESTS || (asked >= 2 && settled(asked))) break
            val reserve = if (reserveWeb && BookMatchRules.needsWebSerialFallback(local, works()) && p !in setOf("AniList", "MangaUpdates", "MangaBaka")) 2 else 0
            if (requests + cost(p) > MAX_REQUESTS - reserve) continue
            val answer = askPublic(p, local.title) ?: continue
            searched += p
            take(p, answer)
            asked++
            if (p == "MangaUpdates") requests += enrichMangaUpdates(local, pool, lm.manga.id,
                MAX_REQUESTS - requests - order.count { it !in searched && it in setOf("AniList", "MangaUpdates", "MangaBaka") } -
                    (if (reserveWeb && BookMatchRules.needsWebSerialFallback(local, works())) 2 else 0))
            if (asked >= 2 && settled(asked)) break
            val b = judge()
            if (asked == 2 && !altDone && (b == null || b.second.verdict.ordinal >= Verdict.LIKELY.ordinal)) {
                altDone = true
                // A strong author-supported public candidate can reveal a native/translated alias.
                // It is only a search hint, never new local evidence.
                val publicAliases = b?.first?.takeIf {
                    !it.conflict && BookMatchRules.authorsAgree(local, it) == true &&
                        BookMatchRules.formatFits(local, it) && BookMatchRules.titleScore(local, it) >= 0.9
                }?.names.orEmpty()
                val primary = BookMatchRules.compact(local.title)
                val alternatives = (local.altTitles + publicAliases).filter {
                    it.length in 3..160 && BookMatchRules.compact(it) != primary
                }.distinctBy(BookMatchRules::compact).take(2)
                for (alt in alternatives) for (q in order.take(2)) {
                    if (requests + cost(q) > MAX_REQUESTS - (if (reserveWeb && BookMatchRules.needsWebSerialFallback(local, works())) 2 else 0) - order.count { it !in searched && it in setOf("AniList", "MangaUpdates", "MangaBaka") }) continue
                    take(q, askPublic(q, alt))
                }
                if (order.take(2).contains("MangaUpdates")) requests += enrichMangaUpdates(local, pool, lm.manga.id,
                    MAX_REQUESTS - requests - order.count { it !in searched && it in setOf("AniList", "MangaUpdates", "MangaBaka") } -
                        (if (reserveWeb && BookMatchRules.needsWebSerialFallback(local, works())) 2 else 0))
            }
        }
        if (reserveWeb && BookMatchRules.needsWebSerialFallback(local, works()) && MugiCatalogs.available("Wikidata search")) {
            for (query in listOf(local.title, "${local.title} (web serial)")) {
                if (requests >= MAX_REQUESTS || Vault.isPrivate(lm.manga.id) || !lookupsOn(context)) break
                val result = MugiCatalogs.webSerialSearch(local.title, query)
                take("Wikidata search", result)
                if (result.hits.isNotEmpty() || !result.ok) break
            }
        }
        // stopped half-way (look-ups turned off): keep the last saved answer
        if (Vault.isPrivate(lm.manga.id) || !lookupsOn(context) || !MugiCatalogs.allowed()) return
        // a source-only verdict needs every catalog asked to have answered, the main three included; any temporary
        // error means "waiting for retry" (checked again after a day), never source-only
        val core = order.filter { it == "AniList" || it == "MangaUpdates" || it == "MangaBaka" }
        val incomplete = failed.isNotEmpty() || core.any { it !in searched } || listOf("AniList", "MangaUpdates", "MangaBaka").any { !MugiCatalogs.available(it) }
        val all = works()
        val best = BookMatchRules.best(local, all)
        val verdict = best?.second?.verdict
        val bestWork = best?.first
        val choices = BookMatchRules.choices(local, all)
        val status = when (verdict) {
            Verdict.VERIFIED -> if (incomplete) Status.SUGGESTED else Status.VERIFIED
            Verdict.STRONG -> Status.STRONG
            Verdict.LIKELY -> Status.SUGGESTED
            Verdict.UNSURE -> if (choices.isNotEmpty()) Status.UNSURE else Status.UNMATCHED
            else -> when {
                incomplete -> Status.UNMATCHED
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
            Status.UNSURE -> (if (verdict == Verdict.LIKELY) "Possible entry in ${providers.joinToString()} — confirm it" else "Several possible entries ($reasons)") to "review-ambiguous"
            Status.SOURCE_ONLY -> (
                originalSiteName(lm)?.let { "Original story on $it: not listed in ${tried.joinToString()}. Its details come from $it; other story information isn't available." }
                    ?: "Source-only story: not listed in ${tried.joinToString()}. It keeps its own identity here; external story information isn't available."
                ) to "source-only"
            else -> when {
                incomplete && pool.none { BookMatchRules.titleScore(local, it) >= 0.6 } ->
                    (if (failed.isNotEmpty()) "Couldn't reach ${failed.joinToString()} — will try again later" else "Some catalogs are resting after errors — will try again later") to "unreachable"
                pool.isEmpty() -> "Not found in ${tried.joinToString()}" to "not-found"
                else -> "No entry fits closely enough (searched ${tried.joinToString()})" to "no-close-entry"
            }
        }
        val o = buildJsonObject {
            put("fp", BookMatchRules.fingerprint(local, info?.anilistId))
            put("v", ENGINE)
            put("kb", runCatching { MugiKnowledge.status(context).version }.getOrDefault(0))
            put("st", status.name)
            if (status == Status.VERIFIED || status == Status.STRONG || status == Status.SUGGESTED) {
                bestWork?.id?.takeIf { it > 0 }?.let { put("al", it) }
                put("wk", bestWork!!.key)
                putJsonObject("ids") { bestWork.ids.forEach { (k, v) -> put(k, v) } }
            }
            // strong = authors match and no similar entry competes (only these may be confirmed in bulk)
            // V2 suggestions require individual confirmation; never bulk-confirm inferred matches.
            put("why", why)
            put("rc", rc)
            put("pv", buildJsonArray { providers.forEach { add(it) } })
            put("tr", buildJsonArray { tried.forEach { add(it) } })
            put("fl", buildJsonArray { failed.forEach { add(it) } })
            put("rq", requests)
            if (status == Status.VERIFIED) bestWork?.let(BookMatchRules::corroboratedKind)?.let { put("kd", it) }
            put("at", System.currentTimeMillis().toString())
            // the chosen entry is the one Smart Sort had saved (its evidence, checked again here)
            if (bestWork != null && bestWork.id > 0 && bestWork.id.toLong() == info?.anilistId) put("smart", "true")
            // the suggested entry is always among the choices, so the review screen can show its cover and details
            val offered = (listOfNotNull(bestWork?.takeIf { status == Status.SUGGESTED || status == Status.VERIFIED || status == Status.STRONG }) + choices).distinctBy { it.key }
            put("ch", buildJsonArray { offered.forEach { c -> add(choiceJson(local, c)) } })
        }
        if (!Vault.isPrivate(lm.manga.id) && MugiCatalogs.allowed()) prefs(context).edit().putString("b${lm.manga.id}", o.toString()).apply()
    }

    /** MangaUpdates' other names and authors for its two closest results (one extra request each, cached). */
    private suspend fun enrichMangaUpdates(local: BookMatchRules.Local, pool: MutableList<Candidate>, mangaId: Long, remaining: Int): Int {
        if (remaining <= 0 || Vault.isPrivate(mangaId)) return 0
        val done = pool.filter { it.providers == listOf("MangaUpdates") && it.staff.isNotEmpty() }.mapNotNull { it.ids["mu"] }.toSet()
        val todo = pool.filter { it.providers == listOf("MangaUpdates") && it.staff.isEmpty() && it.ids["mu"] !in done }
            .map { it to BookMatchRules.titleScore(local, it) }.filter { it.second >= 0.6 }
            .sortedByDescending { it.second }.take(minOf(2, remaining))
        var used = 0
        for ((c, _) in todo) {
            if (Vault.isPrivate(mangaId)) break
            val id = c.ids["mu"] ?: continue
            used++
            MugiCatalogs.mangaUpdatesDetails(id)?.let { pool += it }
        }
        return used
    }

    /** Smart Sort reads the identified work's type (MANGA / MANHWA / MANHUA / NOVEL), for exact or verified books only. */
    fun identifiedKind(context: Context, mangaId: Long): String? {
        if (Vault.isPrivate(mangaId)) return null
        val o = record(context, mangaId) ?: return null
        return o.s("kd")?.takeIf { o.s("v")?.toIntOrNull() == ENGINE && o.s("st") == Status.VERIFIED.name }
    }

    private fun choiceJson(local: BookMatchRules.Local, c: Candidate) = buildJsonObject {
        put("id", c.id); put("t", BookMatchRules.displayName(local, c.names)); put("d", detail(c))
        c.cover?.let { put("c", it) }; put("f", formatLabel(c)); put("a", c.staff.take(2).joinToString(", ")); c.year?.let { put("y", it) }
        put("k", c.key); putJsonObject("ids") { c.ids.forEach { (k, v) -> put(k, v) } }; put("pv", buildJsonArray { c.providers.distinct().forEach { add(it) } })
    }

    private fun formatLabel(c: Candidate) = when {
        c.format?.uppercase() == "NOVEL" || c.kind == "NOVEL" -> "Novel"
        c.format?.uppercase() == "ONE_SHOT" || c.kind == "ONESHOT" -> "One-shot"
        c.kind == "MANHWA" || c.country?.uppercase() == "KR" -> "Manhwa"
        c.kind == "MANHUA" || c.country?.uppercase() in setOf("CN", "TW", "HK") -> "Manhua"
        else -> "Manga"
    }

    fun toChoice(c: Candidate, local: BookMatchRules.Local? = null) = Choice(
        c.id, local?.let { BookMatchRules.displayName(it, c.names) } ?: c.names.firstOrNull().orEmpty(), detail(c), c.cover, formatLabel(c),
        c.staff.take(2).joinToString(", "), c.year, key = c.key, ids = c.ids, providers = c.providers.distinct(),
    )

    /**
     * Your own search (from Book matches), in several catalogs at once — AniList, MangaUpdates, MangaBaka,
     * MyAnimeList, and MangaDex for comics or your installed Novel Updates / Webnovel / Royal Road plugins for novels —
     * with the words you typed. Results for the same work are merged; nothing
     * is saved until you choose, and nothing is ever written to a tracker.
     */
    data class ManualSearchResult(val choices: List<Choice>, val message: String)

    /** Explicit search from review. Offline first; never confirm a search result. */
    suspend fun manualSearch(context: Context, mangaId: Long, text: String): ManualSearchResult {
        val profile = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context)
        fun visible() = eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) == profile && !Vault.isPrivate(mangaId)
        return withContext(Dispatchers.IO + MugiCatalogs.AccessGuard { visible() && lookupsOn(context) }) {
            if (!visible()) return@withContext ManualSearchResult(emptyList(), "Book unavailable.")
            val lm = regularLibrary().firstOrNull { it.manga.id == mangaId }
                ?: return@withContext ManualSearchResult(emptyList(), "Book unavailable.")
            val local = localOf(lm)
            val novel = local.isNovel || local.kind == "NOVEL"
            val q = text.trim().takeIf { it.length in 1..160 }
                ?: return@withContext ManualSearchResult(emptyList(), "Enter a title (up to 160 characters).")
            val (malMap, muMap) = runCatching { MugiKnowledge.mangaByTracker(context) }.getOrDefault(emptyMap<Long, Int>() to emptyMap())
            val search = local.copy(title = q, altTitles = listOf(local.title) + local.altTitles)
            val found = ArrayList<Candidate>()
            found += runCatching { MugiKnowledge.titleCandidates(context, listOf(q)) }.getOrDefault(emptyList())
            if (found.isEmpty() && !Vault.isPrivate(mangaId) && q.length >= 6) {
                found += runCatching { MugiKnowledge.fuzzyTitles(context, q, 8).map { it.first } }.getOrDefault(emptyList())
            }
            val offline = found.toList()
            var failures = 0
            val online = lookupsOn(context)
            if (online && !Vault.isPrivate(mangaId)) {
                val asks = (listOf("AniList", "MangaUpdates", "MangaBaka", "MyAnimeList") +
                    (if (novel) listOf("Novel Updates", "Webnovel", "Royal Road") else listOf("MangaDex")))
                    .filter { p -> MugiCatalogs.available(p) && (MugiCatalogs.NovelPlugin.of(p)?.let { MugiCatalogs.installedPlugin(it) != null } ?: true) }
                val results = kotlinx.coroutines.coroutineScope {
                    asks.map { p -> async {
                        if (Vault.isPrivate(mangaId) || !lookupsOn(context)) null
                        else runCatching { ask(p, q, novel) }.getOrElse { MugiCatalogs.Outcome(emptyList(), false) }
                    } }.map { it.await() }
                }
                failures = results.count { it?.ok == false }
                found += results.filterNotNull().flatMap { it.hits }
                if (novel && BookMatchRules.needsWebSerialFallback(search, BookMatchRules.cluster(found, malMap, muMap))) {
                    for (query in listOf(q, "$q (web serial)")) {
                        if (Vault.isPrivate(mangaId) || !lookupsOn(context) || !MugiCatalogs.available("Wikidata search")) break
                        val result = MugiCatalogs.webSerialSearch(q, query)
                        found += result.hits
                        if (!result.ok) { failures++; break }
                        if (result.hits.isNotEmpty()) break
                    }
                }
            }
            if (!visible()) return@withContext ManualSearchResult(emptyList(), "Book unavailable.")
            val interrupted = online && (!lookupsOn(context) || !MugiCatalogs.allowed())
            if (interrupted) { found.clear(); found.addAll(offline) }
            val works = BookMatchRules.cluster(found, malMap, muMap).filter { BookMatchRules.formatCheck(local, it) != 2 }
            val choices = works.sortedByDescending { BookMatchRules.titleScore(search, it) + it.providers.size * 0.05 }
                .take(12).map { toChoice(it, local) }
            val message = when {
                interrupted -> "Online search stopped — showing offline results only."
                !online -> "Online lookups are off — showing offline results only."
                failures > 0 -> "Some catalogs could not be reached. Try again later or use a catalog link."
                choices.isEmpty() -> "No matching format found. Try an alternate title or a catalog link."
                else -> "Choose only if the title, author and format match your book."
            }
            ManualSearchResult(choices, message)
        }
    }

    private fun detail(c: Candidate) = listOfNotNull(
        formatLabel(c),
        c.year?.toString(),
        c.staff.take(2).joinToString(", ").takeIf { it.isNotBlank() },
        c.providers.distinct().takeIf { it.isNotEmpty() && it != listOf("AniList") }?.joinToString(" + "),
    ).joinToString(" · ")

    // ------------------------------------------------------------------ diagnostic report (on the phone only)

    /** The report's groups, in the order they are shown. */
    enum class ReportGroup(val label: String) {
        IDENTIFIED("Automatically identified"),
        DISCOVERY("Automatically matched for discovery"),
        SOURCE_ONLY("Source-only stories"),
        UNCERTAIN("Genuinely uncertain (needs you)"),
        NOT_FOUND("Not found"),
        RETRY("Waiting for retry"),
    }

    fun groupOf(m: Match): ReportGroup = when (m.status) {
        Status.LINKED, Status.VERIFIED -> ReportGroup.IDENTIFIED
        Status.STRONG -> ReportGroup.DISCOVERY
        Status.SOURCE_ONLY -> ReportGroup.SOURCE_ONLY
        Status.SUGGESTED, Status.UNSURE -> ReportGroup.UNCERTAIN
        Status.UNMATCHED -> if (m.reason == "unreachable" || m.reason == "not-checked") ReportGroup.RETRY else ReportGroup.NOT_FOUND
    }

    private val reasonLabels = linkedMapOf(
        "you" to "Confirmed by you", "exact" to "Exact id (tracker, source link or MangaDex)", "catalogs" to "Two catalogs agree",
        "title-author" to "Title and author", "exact-title" to "Exact, specific title with nothing competing",
        "review-suggested" to "Suggestion to confirm", "review-ambiguous" to "Several possible entries", "you-said-no" to "You rejected the suggestion",
        "source-only" to "Source-only story", "not-found" to "Not in any catalog", "no-close-entry" to "Nothing close enough",
        "unreachable" to "Catalogs unreachable (retried after a day)", "not-checked" to "Not checked yet", "you-chose-none" to "You chose none",
    )

    /**
     * Optional diagnostic report from what's saved on the phone (regular Library only: Secret Library books are never
     * included, counted or named). No titles: counts by group, format, catalog and reason, and each catalog's recent
     * availability. Identification never waits for it. No accuracy figure: it can't know which matches are right.
     */
    suspend fun report(context: Context): String = withContext(Dispatchers.IO) {
        val all = matches(context)
        val fmt = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        val sb = StringBuilder()
        sb.append("Book identification report — ${all.size} books in your Library (Secret Library not included)\n\n")
        val byGroup = all.groupBy { groupOf(it) }
        ReportGroup.entries.forEach { g -> sb.append("${g.label}: ${byGroup[g]?.size ?: 0}\n") }
        sb.append("\nFor story tools: ${all.count { it.usable }} on AniList · ${all.count { it.trusted }} with an exact link (chapter numbers, recaps)\n")
        sb.append("\nCoverage by format (identified / discovery / source-only / uncertain / not found / retry)\n")
        all.groupBy { it.kindLabel }.toSortedMap().forEach { (k, list) ->
            val by = list.groupingBy { groupOf(it) }.eachCount()
            sb.append("  $k (${list.size}): " + ReportGroup.entries.joinToString(" / ") { "${by[it] ?: 0}" } + "\n")
        }
        sb.append("\nIdentified with the help of\n")
        all.filter { it.identified }.flatMap { m -> m.providers.ifEmpty { listOf(if (m.method == Method.USER) "You" else "Exact id") } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.forEach { (p, n) -> sb.append("  $p: $n\n") }
        sb.append("\nBy reason\n")
        all.groupingBy { it.reason }.eachCount().entries.sortedByDescending { it.value }
            .forEach { (r, n) -> sb.append("  ${reasonLabels[r] ?: r.ifBlank { "Other" }}: $n\n") }
        val records = all.mapNotNull { record(context, it.mangaId) }
        val requests = records.mapNotNull { it.s("rq")?.toIntOrNull() }
        if (requests.isNotEmpty()) sb.append("\nCatalog requests per checked book: average ${"%.1f".format(requests.average())}, most ${requests.max()} (answers are cached for two weeks)\n")
        sb.append("\nCatalog availability (since install)\n")
        MugiCatalogs.availability().forEach { a ->
            val state = when {
                a.ok == 0 && a.failed == 0 -> "not asked yet"
                a.failStreak >= 4 -> "resting after ${a.failStreak} failures in a row"
                a.failStreak > 0 -> "last request failed"
                else -> "answering"
            }
            sb.append("  ${a.name}: $state · ${a.ok} answers, ${a.failed} failures")
            if (a.lastError != null && a.failed > 0) sb.append(" · last error ${a.lastError} (${fmt.format(java.util.Date(a.lastFailAt))})")
            sb.append("\n")
        }
        val unreachable = records.flatMap { it.strings("fl") }.groupingBy { it }.eachCount()
        if (unreachable.isNotEmpty()) {
            sb.append("\nDidn't answer on a book's last check\n")
            unreachable.entries.sortedByDescending { it.value }.forEach { (p, n) -> sb.append("  $p: $n books\n") }
        }
        val (listsAt, listCounts) = MugiTrackerLists.status(context)
        sb.append("\nYour tracker lists (read only): ")
        sb.append(if (listsAt == 0L) "not read (sign into a tracker to use them)" else listCounts.entries.joinToString { "${it.key} ${it.value}" } + " (updated ${fmt.format(java.util.Date(listsAt))})")
        if (MugiTrackerLists.incognito()) sb.append(" · paused in incognito")
        sb.append("\n")
        sb.append("\nProviders (live look-ups / showing text & art / Knowledge Base bundling)\n")
        MugiCatalogs.registry.forEach { p -> sb.append("  ${p.name}: ${p.live.label} / ${p.display.label} / ${p.bundle.label}\n") }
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
        val privateIds = p.all.keys.mapNotNull { k -> if (k.length > 1 && k[0] in "buxcr") k.substring(1).toLongOrNull() else null }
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
                p.getString("c$id", null)?.let { h.putString("c$id", it) }
                p.getString("r$id", null)?.let { h.putString("r$id", it) }
                e.remove("b$id").remove("u$id").remove("x$id").remove("c$id").remove("r$id")
            }
            h.apply()
            e.apply()
        }
        // books that came back to the regular Library get your decisions back
        val hp = held(context)
        val back = hp.all.keys.mapNotNull { k -> if (k.length > 1 && k[0] in "uxcr") k.substring(1).toLongOrNull() else null }.toSet().filter { !Vault.isPrivate(it) }
        if (back.isNotEmpty()) {
            val e = p.edit()
            val h = hp.edit()
            back.forEach { id ->
                if (hp.contains("u$id")) e.putInt("u$id", hp.getInt("u$id", 0))
                hp.getString("x$id", null)?.let { e.putString("x$id", it) }
                hp.getString("c$id", null)?.let { e.putString("c$id", it) }
                hp.getString("r$id", null)?.let { e.putString("r$id", it) }
                h.remove("u$id").remove("x$id").remove("c$id").remove("r$id")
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
        val atlas = context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_reading_atlas"), Context.MODE_PRIVATE)
        val e = atlas.edit()
        (gone - stillUsed).forEach { al -> listOf("v2m", "v2t", "m", "t").forEach { e.remove("$it$al") } }
        e.apply()
    }
}
