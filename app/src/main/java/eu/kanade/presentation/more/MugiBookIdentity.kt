package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.tachiyomi.data.library.MugiMetadata
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.track.interactor.GetTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Which AniList entry each regular-Library book is, for Reading Atlas and the Story tools.
 *
 * Evidence, strongest first (all on the phone): your choice → an AniList tracker link → a MyAnimeList or
 * MangaUpdates tracker link converted through the Knowledge Base → a background check of Smart Sort's saved id
 * and/or an AniList title search, judged by [BookMatchRules] (title + authors + format + year + competing entries).
 *
 * - Secret Library books are never looked at, searched or kept; anything saved about a book that later moves into
 *   the Secret Library is deleted ([purge]).
 * - The background check runs on its own thread, one AniList request at a time with a pause between them, only for
 *   books whose details changed since their last check (or unmatched for 30 days). It never runs while a screen is
 *   loading and can be turned off ("Look up unmatched books on AniList"); then only phone-side evidence is used.
 */
object MugiBookIdentity {

    enum class Status { LINKED, VERIFIED, SUGGESTED, UNSURE, UNMATCHED }

    /** How a book was identified (for the redesign and for "where did this come from"). */
    enum class Method { USER, TRACKER, KB_ID, SOURCE_ID, SMART_SORT, TITLE_MATCH, NONE }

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
    ) {
        /** Story tools may show chapter/episode numbers only for these. */
        val trusted: Boolean get() = status == Status.LINKED
        val usable: Boolean get() = aniListId != null && (status == Status.LINKED || status == Status.VERIFIED)
    }

    data class Counts(val matched: Int, val suggested: Int, val ambiguous: Int, val unmatched: Int) {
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

    // ------------------------------------------------------------------ reading the matches (phone only, no network)

    /** An AniList id the book's own source states (exactly one distinct anilist.co/manga link in its details or URL). */
    internal fun sourceStatedId(lm: LibraryManga): Int? {
        val text = listOfNotNull(lm.manga.description, lm.manga.url).joinToString(" ")
        val ids = Regex("anilist\\.co/manga/(\\d+)").findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
        return ids.singleOrNull()
    }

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
        return BookMatchRules.Local(
            title = m.title,
            altTitles = runCatching { MugiMetadata.altTitles(m) }.getOrDefault(emptyList()),
            authors = listOfNotNull(m.author, m.artist).filter { it.isNotBlank() }.distinct(),
            isNovel = m.isNovel,
            kind = info?.kind?.name?.takeIf { info.manual || info.confidence >= 0.75 }?.let { if (it == "WEBTOON") null else it },
        )
    }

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
    )

    private fun resolveOne(
        context: Context, lm: LibraryManga, p: android.content.SharedPreferences,
        tracks: Map<Long, List<tachiyomi.domain.track.model.Track>>, malMap: Map<Long, Int>, muMap: Map<Long, Int>,
    ): Match {
            val id = lm.manga.id
            val title = lm.manga.title
            val user = p.getInt("u$id", 0)
            val mine = tracks[id].orEmpty()
            val al = mine.firstOrNull { it.trackerId == TrackerManager.ANILIST && it.remoteId > 0 }?.remoteId?.toInt()
            val viaMal = mine.firstOrNull { it.trackerId == 1L && it.remoteId > 0 }?.remoteId?.let { malMap[it] }
            val viaMu = mine.firstOrNull { it.trackerId == 7L && it.remoteId > 0 }?.remoteId?.let { muMap[it] }
            val viaSource = sourceStatedId(lm)
            return when {
                user == -1 -> Match(id, title, null, Status.UNMATCHED, "You chose none", method = Method.USER)
                user > 0 -> Match(id, title, user, Status.LINKED, "Confirmed by you", method = Method.USER)
                al != null -> Match(id, title, al, Status.LINKED, "From your AniList tracker", method = Method.TRACKER)
                viaMal != null -> Match(id, title, viaMal, Status.LINKED, "From your MyAnimeList tracker (exact id link via Wikidata/Dango)", method = Method.KB_ID)
                viaMu != null -> Match(id, title, viaMu, Status.LINKED, "From your MangaUpdates tracker (exact id link via Wikidata)", method = Method.KB_ID)
                viaSource != null -> Match(id, title, viaSource, Status.LINKED, "Stated by the book's source (one AniList link in its details)", method = Method.SOURCE_ID)
                else -> stored(context, lm) ?: Match(id, title, null, Status.UNMATCHED, if (lookupsOn(context)) "Not checked yet" else "Not linked (AniList look-ups are off)")
            }
    }

    fun counts(all: List<Match>) = Counts(
        matched = all.count { it.usable },
        suggested = all.count { it.status == Status.SUGGESTED },
        ambiguous = all.count { it.status == Status.UNSURE },
        unmatched = all.count { it.status == Status.UNMATCHED },
    )

    /** The saved background check, if it still describes this book (otherwise null → the book is checked again). */
    private fun stored(context: Context, lm: LibraryManga): Match? {
        val raw = prefs(context).getString("b${lm.manga.id}", null) ?: return null
        val o = runCatching { json.parseToJsonElement(raw) as JsonObject }.getOrNull() ?: return null
        val fp = BookMatchRules.fingerprint(localOf(lm), MugiMetadata.cached(lm.manga.id)?.anilistId)
        if (o["fp"]?.jsonPrimitive?.contentOrNull != fp) return null
        val status = runCatching { Status.valueOf(o["st"]!!.jsonPrimitive.content) }.getOrNull() ?: return null
        val al = o["al"]?.jsonPrimitive?.intOrNull
        val no = rejected(context, lm.manga.id)
        val choices = (o["ch"] as? JsonArray).orEmpty().mapNotNull { c ->
            val co = c as? JsonObject ?: return@mapNotNull null
            val cid = co["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            Choice(
                cid, co["t"]?.jsonPrimitive?.contentOrNull.orEmpty(), co["d"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                cover = co["c"]?.jsonPrimitive?.contentOrNull, format = co["f"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                authors = co["a"]?.jsonPrimitive?.contentOrNull.orEmpty(), year = co["y"]?.jsonPrimitive?.intOrNull,
            )
        }.filter { it.aniListId !in no }
        if (al != null && al in no) return Match(lm.manga.id, lm.manga.title, null, if (choices.isEmpty()) Status.UNMATCHED else Status.UNSURE, "You said it isn't the suggested entry", choices)
        val method = if (o["smart"]?.jsonPrimitive?.contentOrNull == "true") Method.SMART_SORT else Method.TITLE_MATCH
        return Match(lm.manga.id, lm.manga.title, al, status, o["why"]?.jsonPrimitive?.contentOrNull.orEmpty(), choices, strong = o["strong"]?.jsonPrimitive?.contentOrNull == "true", method = method)
    }

    private fun needsCheck(context: Context, lm: LibraryManga, current: Match): Boolean {
        if (current.status == Status.LINKED || prefs(context).getInt("u${lm.manga.id}", 0) == -1) return false
        val raw = prefs(context).getString("b${lm.manga.id}", null) ?: return true
        val o = runCatching { json.parseToJsonElement(raw) as JsonObject }.getOrNull() ?: return true
        if (o["fp"]?.jsonPrimitive?.contentOrNull != BookMatchRules.fingerprint(localOf(lm), MugiMetadata.cached(lm.manga.id)?.anilistId)) return true
        val at = o["at"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
        return current.status == Status.UNMATCHED && System.currentTimeMillis() - at > 30L * 86_400_000L
    }

    // ------------------------------------------------------------------ background check

    /** Starts the background check (no-op when running or when look-ups are off). Never blocks the caller. */
    fun startChecks(context: Context) {
        if (job?.isActive == true || !lookupsOn(context)) return
        val app = context.applicationContext
        job = scope.launch {
            delay(1_500) // let the screen that asked finish drawing first
            val all = runCatching { matches(app) }.getOrDefault(emptyList()).associateBy { it.mangaId }
            val todo = regularLibrary().filter { lm -> all[lm.manga.id]?.let { needsCheck(app, lm, it) } == true }
            _progress.value = Progress(todo.isNotEmpty(), 0, todo.size)
            todo.forEachIndexed { i, lm ->
                if (!lookupsOn(app)) return@forEachIndexed
                if (Vault.isPrivate(lm.manga.id)) return@forEachIndexed
                runCatching { check(app, lm) }
                _progress.value = Progress(i + 1 < todo.size, i + 1, todo.size)
                _changed.value++
            }
            _progress.value = Progress(false, todo.size, todo.size)
        }
    }

    private suspend fun check(context: Context, lm: LibraryManga) {
        val local = localOf(lm)
        val smart = MugiMetadata.cached(lm.manga.id)?.anilistId?.toInt()
        val no = rejected(context, lm.manga.id)
        val found = LinkedHashMap<Int, BookMatchRules.Candidate>()
        search(local.title, null, local.isNovel).forEach { found[it.id] = it }
        if (found.isEmpty()) local.altTitles.firstOrNull()?.let { alt -> search(alt, null, local.isNovel).forEach { found[it.id] = it } }
        if (smart != null && smart !in found) search(null, smart, null).forEach { found[it.id] = it }
        val pool = found.values.filter { it.id !in no }
        val best = BookMatchRules.best(local, pool)
        val status = when (best?.second?.verdict) {
            BookMatchRules.Verdict.VERIFIED -> Status.VERIFIED
            BookMatchRules.Verdict.LIKELY -> Status.SUGGESTED
            BookMatchRules.Verdict.UNSURE -> Status.UNSURE
            else -> Status.UNMATCHED
        }
        val choices = BookMatchRules.choices(local, pool)
        val why = when (status) {
            Status.VERIFIED -> "Matched by title and author (" + best!!.second.reasons.joinToString(", ") + ")"
            Status.SUGGESTED -> "Suggested: " + best!!.second.reasons.joinToString(", ")
            Status.UNSURE -> "Several possible entries"
            else -> if (found.isEmpty()) "Nothing found on AniList" else "No entry fits closely enough"
        }
        val o = buildJsonObject {
            put("fp", BookMatchRules.fingerprint(local, MugiMetadata.cached(lm.manga.id)?.anilistId))
            put("st", status.name)
            if (status == Status.VERIFIED || status == Status.SUGGESTED) put("al", best!!.first.id)
            // strong = authors match and no similar entry competes (only these may be confirmed in bulk)
            if (status == Status.SUGGESTED && best!!.second.reasons.contains("author matches") && best.second.reasons.none { it.contains("similar") }) put("strong", "true")
            put("why", why)
            put("at", System.currentTimeMillis().toString())
            // the chosen entry is the one Smart Sort had saved (its evidence, checked again here)
            if (best != null && best.first.id == smart) put("smart", "true")
            // the suggested entry is always among the choices, so the review screen can show its cover and details
            val offered = (listOfNotNull(best?.first?.takeIf { status == Status.SUGGESTED || status == Status.VERIFIED }) + choices).distinctBy { it.id }
            put("ch", buildJsonArray { offered.forEach { c -> add(choiceJson(c)) } })
        }
        prefs(context).edit().putString("b${lm.manga.id}", o.toString()).apply()
    }

    private fun choiceJson(c: BookMatchRules.Candidate) = buildJsonObject {
        put("id", c.id); put("t", c.names.firstOrNull().orEmpty()); put("d", detail(c))
        c.cover?.let { put("c", it) }; put("f", formatLabel(c)); put("a", c.staff.take(2).joinToString(", ")); c.year?.let { put("y", it) }
    }

    private fun formatLabel(c: BookMatchRules.Candidate) =
        when (c.format?.uppercase()) { "NOVEL" -> "Novel"; "ONE_SHOT" -> "One-shot"; else -> when (c.country?.uppercase()) { "KR" -> "Manhwa"; "CN", "TW", "HK" -> "Manhua"; else -> "Manga" } }

    fun toChoice(c: BookMatchRules.Candidate) = Choice(c.id, c.names.firstOrNull().orEmpty(), detail(c), c.cover, formatLabel(c), c.staff.take(2).joinToString(", "), c.year)

    /** Your own search (from Book matches): one AniList request with the words you typed; nothing is saved until you choose. */
    suspend fun manualSearch(context: Context, mangaId: Long, text: String): List<Choice> = withContext(Dispatchers.IO) {
        val lm = regularLibrary().firstOrNull { it.manga.id == mangaId } ?: return@withContext emptyList()
        val local = localOf(lm)
        val no = rejected(context, mangaId)
        val found = search(text.trim(), null, null).filter { it.id !in no }
        // novels first for a novel, comics first for a comic; nothing is filtered out, the person decides
        found.sortedByDescending { (if (BookMatchRules.formatFits(local, it)) 2.0 else 0.0) + BookMatchRules.titleScore(local, it) }.map { toChoice(it) }
    }

    private fun detail(c: BookMatchRules.Candidate) = listOfNotNull(
        when (c.format?.uppercase()) { "NOVEL" -> "Novel"; "ONE_SHOT" -> "One-shot"; else -> when (c.country?.uppercase()) { "KR" -> "Manhwa"; "CN", "TW", "HK" -> "Manhua"; else -> "Manga" } },
        c.year?.toString(),
        c.staff.take(2).joinToString(", ").takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    private val gate = kotlinx.coroutines.sync.Mutex()
    private var lastCall = 0L

    /** One AniList request (public API, no sign-in), at least 2.5 s after the previous one. Sends only the title or id. */
    private suspend fun search(title: String?, id: Int?, novel: Boolean?): List<BookMatchRules.Candidate> = gate.withLockSafe {
        val wait = 2_500 - (System.currentTimeMillis() - lastCall)
        if (wait > 0) delay(wait)
        lastCall = System.currentTimeMillis()
        val fmt = when (novel) { true -> ",format_in:[NOVEL]"; false -> ",format_not_in:[NOVEL]"; null -> "" }
        val q = "query(\$s:String,\$id:Int){Page(perPage:8){media(search:\$s,id:\$id,type:MANGA$fmt){id format countryOfOrigin " +
            "title{romaji english native} synonyms startDate{year} coverImage{medium} staff(perPage:6){edges{role node{name{full native alternative}}}}}}}"
        val body = buildJsonObject {
            put("query", q)
            put("variables", buildJsonObject { if (title != null) put("s", title); if (id != null) put("id", id) })
        }.toString().toRequestBody("application/json".toMediaType())
        val text = runCatching {
            Injekt.get<NetworkHelper>().client.newCall(POST("https://graphql.anilist.co", body = body)).awaitSuccess().use { it.body.string() }
        }.getOrNull() ?: return@withLockSafe emptyList()
        parseCandidates(text)
    }

    internal fun parseCandidates(text: String): List<BookMatchRules.Candidate> {
        val media = runCatching { ((((json.parseToJsonElement(text) as JsonObject)["data"] as JsonObject)["Page"] as JsonObject)["media"] as JsonArray) }.getOrNull() ?: return emptyList()
        return media.mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            fun str(k: String, from: JsonObject) = from[k]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull
            val t = o["title"] as? JsonObject
            val staff = ((o["staff"] as? JsonObject)?.get("edges") as? JsonArray).orEmpty().mapNotNull { e ->
                val eo = e as? JsonObject ?: return@mapNotNull null
                val role = str("role", eo).orEmpty().lowercase()
                // only the people who wrote or drew it (not translators, letterers or editors)
                if (!(role.contains("story") || role.contains("art") || role.contains("original creator") || role.contains("author") || role.isEmpty())) return@mapNotNull null
                val n = ((eo["node"] as? JsonObject)?.get("name") as? JsonObject) ?: return@mapNotNull null
                listOfNotNull(str("full", n), str("native", n)) + ((n["alternative"] as? JsonArray)?.mapNotNull { it.takeIf { a -> a !is JsonNull }?.jsonPrimitive?.contentOrNull } ?: emptyList())
            }.flatten().filter { it.isNotBlank() }
            BookMatchRules.Candidate(
                id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                names = listOfNotNull(t?.let { str("romaji", it) }, t?.let { str("english", it) }, t?.let { str("native", it) }) +
                    ((o["synonyms"] as? JsonArray)?.mapNotNull { it.takeIf { e -> e !is JsonNull }?.jsonPrimitive?.contentOrNull } ?: emptyList()),
                format = str("format", o),
                country = str("countryOfOrigin", o),
                year = (o["startDate"] as? JsonObject)?.get("year")?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull,
                staff = staff,
                cover = ((o["coverImage"] as? JsonObject)?.get("medium"))?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull,
            )
        }
    }

    private suspend fun <T> kotlinx.coroutines.sync.Mutex.withLockSafe(block: suspend () -> T): T { lock(); try { return block() } finally { unlock() } }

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
