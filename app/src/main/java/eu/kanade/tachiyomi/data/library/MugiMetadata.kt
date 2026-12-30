package eu.kanade.tachiyomi.data.library

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.track.interactor.GetTracks
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.Normalizer

/**
 * MugiVerse metadata engine: one shared place that works out what a book is (Manga, Manhwa,
 * Manhua, Comics, Light/Web Novel) and keeps the answer in one cache for every feature.
 *
 * Rules it keeps:
 * - Background only. Nothing that opens, loads or reads a book ever waits for it.
 * - Reuse first: your manual fix, then this cache, then the book's own source details, then the
 *   trackers the book is already linked to (exact ID, no title guessing), and only then a title
 *   search on the public tracker APIs. Each answer is cached, so nothing is asked twice.
 * - Read-only towards tracking: it never binds, syncs, updates or logs in/out a tracker. Trackers
 *   that need sign-in are only asked when you're signed in to them.
 * - Installed metadata plugins (Novel Updates) are a last resort, for novels only, one at a time
 *   with a short time limit.
 * - Your fixes are never overwritten.
 */
object MugiMetadata {

    // ---- types -------------------------------------------------------------------------------

    enum class Kind(val label: String) {
        MANGA("Manga"), MANHWA("Manhwa"), MANHUA("Manhua"), COMICS("Comics"),
        // a Japanese (or other) vertical, full-colour webtoon: your WEBTOON folder, not MANGA
        WEBTOON("Webtoon"),
        LIGHT_NOVEL("Light Novels"), WEB_NOVEL("Web Novels"), TRADITIONAL("Traditional Novels"), NOVEL("Novels"),
        ;
        val isNovel get() = this == LIGHT_NOVEL || this == WEB_NOVEL || this == TRADITIONAL || this == NOVEL
        /** Scrolling comics that share the Webtoon folder. */
        val webtoonGroup get() = this == MANHWA || this == MANHUA || this == WEBTOON
        /** Where it comes from, for the chips in a folder ("Korean"…); null when not a webtoon. */
        val country get() = when (this) { MANHWA -> "Korean"; MANHUA -> "Chinese"; WEBTOON -> "Japanese"; else -> null }
        /** The word on the cover badge. */
        val badge get() = when (this) {
            MANGA -> "MANGA"; MANHWA -> "MANHWA"; MANHUA -> "MANHUA"; WEBTOON -> "WEBTOON"; COMICS -> "COMIC"
            LIGHT_NOVEL -> "LIGHT NOVEL"; WEB_NOVEL -> "WEB NOVEL"; TRADITIONAL, NOVEL -> "NOVEL"
        }
        /** The order books are grouped in ("Group by type"). */
        val rank get() = ordinal
        fun toSuggestion(): SmartCategories.Suggestion = when (this) {
            LIGHT_NOVEL, WEB_NOVEL, TRADITIONAL -> SmartCategories.Suggestion("Novels", label)
            // all scrolling comics go to Webtoon; Korean / Chinese is kept as the subtype (badges, chips)
            MANHWA, MANHUA -> SmartCategories.Suggestion("Webtoon", label)
            WEBTOON -> SmartCategories.Suggestion("Webtoon")
            else -> SmartCategories.Suggestion(label)
        }
    }

    /** One cached answer. [kind] is null when it isn't sure; [maybe] then holds the top guesses. */
    data class Info(
        val mangaId: Long,
        val kind: Kind?,
        val confidence: Double,
        val why: String,
        val maybe: List<Kind>,
        val manual: Boolean,
        val checkedAt: Long,
        val anilistId: Long? = null,
        val malId: Long? = null,
        val muId: Long? = null,
        val bakaId: Long? = null,
        val genres: String = "",
        val year: Int? = null,
    )

    // ---- cache (its own small database: nothing in the main library tables changes) -----------

    private class Db(ctx: android.content.Context) : SQLiteOpenHelper(ctx, eu.kanade.tachiyomi.mugi.MugiProfileData.metadataDbName(eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(ctx)), null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE book (manga_id INTEGER PRIMARY KEY, title_key TEXT, is_novel INTEGER, kind TEXT, " +
                    "confidence REAL, why TEXT, maybe TEXT, manual INTEGER, checked_at INTEGER, anilist_id INTEGER, " +
                    "mal_id INTEGER, mu_id INTEGER, baka_id INTEGER, genres TEXT, year INTEGER)",
            )
            db.execSQL("CREATE INDEX book_title ON book(title_key, is_novel)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val db by lazy { Db(Injekt.get<android.app.Application>()) }
    private val mem = java.util.concurrent.ConcurrentHashMap<Long, Info>()
    @Volatile private var memLoaded = false

    private fun loadAll() {
        if (memLoaded) return
        synchronized(this) {
            if (memLoaded) return
            runCatching {
                val p = metaPrefs()
                if ((p?.getInt("schema", 1) ?: 1) < 2) {
                    // Japanese vertical webtoons are told apart now: ask again about books called "Manga"
                    db.writableDatabase.delete("book", "manual = 0 AND kind = ?", arrayOf("MANGA"))
                    p?.edit()?.putInt("schema", 2)?.remove("last_fill")?.apply()
                }
                if ((p?.getInt("schema", 2) ?: 2) < 3) {
                    // better title matching and web-novel sites: ask again about unsure books and plain "Novel"
                    db.writableDatabase.delete("book", "manual = 0 AND (kind IS NULL OR kind = ?)", arrayOf("NOVEL"))
                    p?.edit()?.putInt("schema", 3)?.remove("last_fill")?.apply()
                }
            }
            runCatching {
                db.readableDatabase.rawQuery("SELECT * FROM book", null).use { c ->
                    while (c.moveToNext()) read(c)?.let { mem[it.mangaId] = it }
                }
            }
            memLoaded = true
        }
    }

    private fun read(c: android.database.Cursor): Info? = runCatching {
        fun s(n: String) = c.getString(c.getColumnIndexOrThrow(n))
        fun l(n: String) = c.getColumnIndexOrThrow(n).let { if (c.isNull(it)) null else c.getLong(it) }
        Info(
            mangaId = c.getLong(c.getColumnIndexOrThrow("manga_id")),
            kind = s("kind")?.let { k -> Kind.entries.firstOrNull { it.name == k } },
            confidence = c.getDouble(c.getColumnIndexOrThrow("confidence")),
            why = s("why").orEmpty(),
            maybe = s("maybe").orEmpty().split(',').mapNotNull { k -> Kind.entries.firstOrNull { it.name == k } },
            manual = (l("manual") ?: 0L) == 1L,
            checkedAt = l("checked_at") ?: 0L,
            anilistId = l("anilist_id"), malId = l("mal_id"), muId = l("mu_id"), bakaId = l("baka_id"),
            genres = s("genres").orEmpty(), year = l("year")?.toInt(),
        )
    }.getOrNull()

    /** Goes up (at most every few seconds) when answers change, so the library's filters refresh. */
    val version = MutableStateFlow(0)
    @Volatile private var bumpPending = false
    private fun bump() {
        if (bumpPending) return
        bumpPending = true
        scope.launch { delay(3_000); bumpPending = false; version.value = version.value + 1 }
    }

    private fun save(info: Info, titleKey: String, isNovel: Boolean) {
        mem[info.mangaId] = info
        bump()
        runCatching {
            db.writableDatabase.insertWithOnConflict(
                "book", null,
                ContentValues().apply {
                    put("manga_id", info.mangaId); put("title_key", titleKey); put("is_novel", if (isNovel) 1 else 0)
                    put("kind", info.kind?.name); put("confidence", info.confidence); put("why", info.why)
                    put("maybe", info.maybe.joinToString(",") { it.name }); put("manual", if (info.manual) 1 else 0)
                    put("checked_at", info.checkedAt); put("anilist_id", info.anilistId); put("mal_id", info.malId)
                    put("mu_id", info.muId); put("baka_id", info.bakaId); put("genres", info.genres); put("year", info.year)
                },
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
    }

    /** The cached answer for a book, if any (instant, no network). */
    fun cached(mangaId: Long): Info? { loadAll(); return mem[mangaId] }

    /** Saves your own pick for a book. It is never overwritten by a later check. */
    fun setManual(manga: Manga, kind: Kind) {
        rememberPick(manga, kind)
        val old = cached(manga.id)
        save(
            (old ?: Info(manga.id, null, 0.0, "", emptyList(), false, 0L)).copy(kind = kind, confidence = 1.0, why = "Your pick", maybe = emptyList(), manual = true, checkedAt = now()),
            titleKey(manga.title), manga.isNovel,
        )
    }

    /** Copies a type to another book without counting it as your pick (used by Make main). */
    fun setManualQuiet(manga: Manga, kind: Kind) {
        save(Info(manga.id, kind, 0.9, "Same book, another source", emptyList(), false, now()), titleKey(manga.title), manga.isNovel)
    }

    /** Removes your pick so the book is checked again. */
    fun clearManual(manga: Manga) {
        rememberPick(manga, null)
        cached(manga.id)?.takeIf { it.manual } ?: return
        mem.remove(manga.id)
        runCatching { db.writableDatabase.delete("book", "manga_id = ?", arrayOf(manga.id.toString())) }
    }

    private fun sameTitle(key: String, isNovel: Boolean, exclude: Long): Info? = runCatching {
        db.readableDatabase.rawQuery(
            "SELECT * FROM book WHERE title_key = ? AND is_novel = ? AND kind IS NOT NULL AND manga_id != ? ORDER BY manual DESC, confidence DESC LIMIT 1",
            arrayOf(key, if (isNovel) "1" else "0", exclude.toString()),
        ).use { c -> if (c.moveToFirst()) read(c) else null }
    }.getOrNull()

    // ---- title matching ------------------------------------------------------------------------

    private val noise = Regex("""\s*[\(\[][^\)\]]*(official|webtoon|novel|manga|manhwa|manhua|colou?red|uncensored|raw|eng|english)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE)

    fun titleKey(title: String): String {
        val t = Normalizer.normalize(noise.replace(title, ""), Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
        return t.filter { it.isLetterOrDigit() || it == ' ' }.replace(Regex("\\s+"), " ").trim()
    }

    /** 0..1: how sure we are that two titles name the same work. */
    private fun match(a: String, b: String): Double {
        val x = titleKey(a); val y = titleKey(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val xs = x.replace(" ", ""); val ys = y.replace(" ", "")
        if (xs == ys) return 0.97
        val ta = x.split(' ').toSet(); val tb = y.split(' ').toSet()
        val jac = ta.intersect(tb).size.toDouble() / ta.union(tb).size
        val contains = if (xs.length >= 6 && ys.length >= 6 && (xs.contains(ys) || ys.contains(xs))) {
            minOf(xs.length, ys.length).toDouble() / maxOf(xs.length, ys.length)
        } else 0.0
        // long titles: one is the other plus extra words (subtitles, "…so I broke up with her")
        val small = minOf(ta.size, tb.size)
        val cover = if (small >= 5) ta.intersect(tb).size.toDouble() / small else 0.0
        return maxOf(jac * 0.95, if (contains >= 0.7) 0.8 + 0.15 * contains else 0.0, if (cover >= 0.9) 0.85 else 0.0)
    }

    private fun bestMatch(title: String, names: List<String>) = names.filter { it.isNotBlank() }.maxOfOrNull { match(title, it) } ?: 0.0

    // ---- type words from any tracker ------------------------------------------------------------

    /** Turns a tracker's type word into a kind (null when it says nothing useful). */
    fun kindOf(word: String?, country: String? = null): Kind? {
        val w = word.orEmpty().trim().lowercase().replace('_', ' ').replace('-', ' ')
        val c = country.orEmpty().uppercase()
        return when (w) {
            "manga", "one shot", "oneshot", "doujinshi", "doujin" -> when (c) {
                "", "JP" -> Kind.MANGA
                "KR" -> Kind.MANHWA
                "CN", "TW", "HK" -> Kind.MANHUA
                else -> Kind.COMICS
            }
            "manhwa" -> Kind.MANHWA
            "manhua" -> Kind.MANHUA
            "oel", "comic", "comics", "french", "spanish", "nordic", "filipino", "thai", "indonesian", "vietnamese", "malaysian" -> Kind.COMICS
            "light novel" -> Kind.LIGHT_NOVEL
            "web novel" -> Kind.WEB_NOVEL
            "novel" -> when (c) {
                "JP" -> Kind.LIGHT_NOVEL
                "KR", "CN", "TW", "HK" -> Kind.WEB_NOVEL
                else -> Kind.NOVEL
            }
            "published novel" -> Kind.NOVEL
            else -> null
        }
    }

    // ---- polite, rate-limited network ---------------------------------------------------------

    /** One pace per service for the whole app: shared with book identification ([eu.kanade.presentation.more.MugiCatalogs.paced]). */
    private class Gate(val name: String, val gapMs: Long) {
        suspend fun <T> run(block: suspend () -> T): T? = eu.kanade.presentation.more.MugiCatalogs.paced(name, gapMs, block)
    }
    private val gates = HashMap<String, Gate>()
    private fun gate(name: String, gap: Long) = synchronized(gates) { gates.getOrPut(name) { Gate(name, gap) } }

    private val json = Json { ignoreUnknownKeys = true }

    private data class AlHit(val id: Long, val malId: Long?, val format: String, val country: String, val names: List<String>, val genres: List<String>, val year: Int?, val longStrip: Boolean = false)

    /** AniList's public API: no sign-in, so it works for everyone; it also gives the country. */
    private suspend fun anilist(search: String?, id: Long?, novel: Boolean): List<AlHit> = runCatching {
        // the same question book identification asks: one shared, cached answer
        val text = eu.kanade.presentation.more.MugiCatalogs.anilistText(search, id, novel) ?: return emptyList()
        val media = ((json.parseToJsonElement(text) as JsonObject)["data"] as JsonObject)["Page"].let { it as JsonObject }["media"] as JsonArray
        media.mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            fun str(k: String, from: JsonObject = o) = from[k]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull
            val t = o["title"] as? JsonObject
            AlHit(
                id = o["id"]?.jsonPrimitive?.intOrNull?.toLong() ?: return@mapNotNull null,
                malId = o["idMal"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull?.toLong(),
                format = str("format").orEmpty(),
                country = str("countryOfOrigin").orEmpty(),
                names = listOfNotNull(t?.let { str("romaji", it) }, t?.let { str("english", it) }, t?.let { str("native", it) }) +
                    ((o["synonyms"] as? JsonArray)?.mapNotNull { it.takeIf { e -> e !is JsonNull }?.jsonPrimitive?.contentOrNull } ?: emptyList()),
                genres = (o["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                year = (o["startDate"] as? JsonObject)?.get("year")?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull,
                longStrip = (o["tags"] as? JsonArray)?.any { t -> ((t as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull).equals("Long Strip", true) } == true,
            )
        }
    }.getOrDefault(emptyList())

    // ---- other versions (the same story as a manga, webtoon or novel), from AniList -------------

    data class Version(val title: String, val label: String, val names: List<String>)

    /**
     * The same story in other formats (AniList's adaptation / source / alternative links), for
     * the book page. Only for books the sorter already matched on AniList; asked once in the
     * background and kept, so opening a book never waits on it.
     */
    suspend fun otherVersions(manga: Manga): List<Version> {
        val alId = cached(manga.id)?.anilistId ?: return emptyList()
        val prefs = Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_versions"), android.content.Context.MODE_PRIVATE)
        prefs.getString(alId.toString(), null)?.let { saved ->
            return saved.lines().filter { it.isNotBlank() }.mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 2) null else Version(parts[0], parts[1], parts.drop(2))
            }
        }
        val found = gate("anilist", 2_200).run {
            val q = "query(\$id:Int){Media(id:\$id){relations{edges{relationType node{type format countryOfOrigin title{romaji english} synonyms}}}}}"
            val body = buildJsonObject {
                put("query", q)
                put("variables", buildJsonObject { put("id", alId) })
            }.toString().toRequestBody("application/json".toMediaType())
            val text = Injekt.get<NetworkHelper>().client.newCall(POST("https://graphql.anilist.co", body = body)).awaitSuccess().use { it.body.string() }
            val edges = (((json.parseToJsonElement(text) as JsonObject)["data"] as JsonObject)["Media"] as JsonObject)
                .let { (it["relations"] as JsonObject)["edges"] as JsonArray }
            edges.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val rel = o["relationType"]?.jsonPrimitive?.contentOrNull
                if (rel !in setOf("ADAPTATION", "SOURCE", "ALTERNATIVE")) return@mapNotNull null
                val n = o["node"] as? JsonObject ?: return@mapNotNull null
                if (n["type"]?.jsonPrimitive?.contentOrNull != "MANGA") return@mapNotNull null
                fun str(k: String, from: JsonObject) = from[k]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull
                val t = n["title"] as? JsonObject
                val title = t?.let { str("english", it) ?: str("romaji", it) } ?: return@mapNotNull null
                val country = str("countryOfOrigin", n).orEmpty()
                val label = when (str("format", n)) {
                    "NOVEL" -> "Novel"
                    "ONE_SHOT" -> "One-shot"
                    else -> when (country) { "KR" -> "Webtoon (Korean)"; "CN", "TW" -> "Webtoon (Chinese)"; else -> "Manga" }
                }
                val names = listOfNotNull(t.let { str("english", it) }, t.let { str("romaji", it) }) +
                    ((n["synonyms"] as? JsonArray)?.mapNotNull { it.takeIf { x -> x !is JsonNull }?.jsonPrimitive?.contentOrNull } ?: emptyList())
                Version(title, label, names.distinct())
            }
        } ?: return emptyList() // not saved: asked again next time
        prefs.edit().putString(
            alId.toString(),
            found.joinToString("\n") { v -> (listOf(v.title, v.label) + v.names).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') } }.ifEmpty { " " },
        ).apply()
        return found
    }

    private fun alKind(h: AlHit) = when (h.format) {
        "NOVEL" -> kindOf("novel", h.country)
        "MANGA", "ONE_SHOT" -> kindOf("manga", h.country)
        else -> null
    }

    // ---- the check ------------------------------------------------------------------------------

    private class Votes {
        val score = LinkedHashMap<Kind, Double>()
        val why = ArrayList<String>()
        fun add(k: Kind?, w: Double, from: String) {
            if (k == null || w <= 0) return
            score[k] = (score[k] ?: 0.0) + w
            why += "$from: ${k.label}"
        }
        fun best() = score.maxByOrNull { it.value }
        fun share(): Double { val t = score.values.sum(); return if (t <= 0) 0.0 else (best()?.value ?: 0.0) / t }
        /** Strong enough to stop asking more services. */
        fun settled() = (best()?.value ?: 0.0) >= 2.0 && share() >= 0.8
    }

    /** Folds a novel's kinds into its subtype votes, and keeps manga-side kinds out (and the reverse). */
    private fun fits(k: Kind?, novel: Boolean) = k != null && k.isNovel == novel

    private fun sourceEvidence(manga: Manga, v: Votes, ids: IdBag) {
        val novel = manga.isNovel
        if (!novel && manga.genre.orEmpty().any { it.trim().lowercase() in setOf("long strip", "webtoon", "webtoons", "vertical", "full color long strip") }) ids.longStrip = true
        // explicit tags and source names, as before
        SmartCategories.suggestFromTags(manga)?.let { (s, strength) ->
            val k = when (s.subtype ?: s.primary) {
                "Light Novels" -> Kind.LIGHT_NOVEL; "Web Novels" -> Kind.WEB_NOVEL; "Traditional Novels" -> Kind.TRADITIONAL
                "Manhwa" -> Kind.MANHWA; "Manhua" -> Kind.MANHUA; "Comics" -> Kind.COMICS; "Manga" -> Kind.MANGA
                else -> null
            }
            if (fits(k, novel)) v.add(k, strength, "Source")
        }
        // a "Type: …" line in the description (Novel Updates and others write one)
        Regex("""(?im)^\s*(?:type|format)\s*[:：]\s*([A-Za-z \-]{3,20})""").find(manga.description.orEmpty())?.groupValues?.get(1)?.let { w ->
            val k = kindOf(w)
            if (fits(k, novel)) v.add(k, 1.2, "Source details")
        }
        // the script of the title or alternate names in the description (weak hint only)
        val text = manga.title + " " + manga.description.orEmpty().take(600)
        val hangul = text.count { it in '가'..'힯' }
        val kana = text.count { it in '぀'..'ヿ' }
        if (!novel) {
            if (hangul >= 2 && kana == 0) v.add(Kind.MANHWA, 0.5, "Korean title")
            else if (kana >= 2 && hangul == 0) v.add(Kind.MANGA, 0.4, "Japanese title")
        }
    }

    private suspend fun trackedEvidence(manga: Manga, v: Votes, ids: IdBag) {
        val tracks = runCatching { Injekt.get<GetTracks>().await(manga.id) }.getOrDefault(emptyList())
        if (tracks.isEmpty()) return
        val tm = Injekt.get<TrackerManager>()
        val novel = manga.isNovel
        for (t in tracks) {
            if (v.settled()) return
            when (t.trackerId) {
                TrackerManager.ANILIST -> {
                    // MugiVerse Knowledge Base types.json (Dango community mapping, MIT): read from the verified local
                    // copy once loaded; never overrides your own pick (resolve() returns manual picks first)
                    knowledgeKind(t.remoteId)?.takeIf { fits(it, novel) }?.let { v.add(it, 1.5, "MugiVerse Knowledge Base") }
                    if (v.settled()) return
                    anilist(null, t.remoteId, novel).firstOrNull()?.let { h ->
                    ids.anilist = h.id; ids.mal = ids.mal ?: h.malId; ids.genres += h.genres; ids.year = ids.year ?: h.year; ids.longStrip = ids.longStrip || h.longStrip
                    alKind(h).takeIf { fits(it, novel) }?.let { v.add(it, 1.5, "AniList (tracked)") }
                    }
                }
                1L -> tm.get(1L)?.takeIf { it.isLoggedIn }?.let { mal ->
                    gate("mal", 1_000).run { mal.search("id:${t.remoteId}") }?.firstOrNull()?.let { r ->
                        ids.mal = t.remoteId
                        kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, 1.5, "MyAnimeList (tracked)") }
                    }
                }
                TrackerManager.MANGABAKA -> tm.get(TrackerManager.MANGABAKA)?.let { mb ->
                    gate("mangabaka", 2_200).run { mb.search("id:${t.remoteId}") }?.firstOrNull()?.let { r ->
                        ids.baka = t.remoteId
                        kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, 1.5, "MangaBaka (tracked)") }
                    }
                }
                7L -> run {
                    // public search: works without a MangaUpdates account (the tracker's own search needs one)
                    val hits = eu.kanade.presentation.more.MugiCatalogs.mangaUpdatesAsTracks(t.title, novel)
                    hits.firstOrNull { it.remote_id == t.remoteId }?.let { r ->
                        ids.mu = t.remoteId
                        kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, 1.5, "MangaUpdates (tracked)") }
                    }
                }
                TrackerManager.KITSU -> tm.get(TrackerManager.KITSU)?.takeIf { it.isLoggedIn }?.let { k ->
                    gate("kitsu", 1_000).run { k.search(t.title) }.orEmpty().firstOrNull { it.remote_id == t.remoteId }?.let { r ->
                        kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, 1.5, "Kitsu (tracked)") }
                    }
                }
                TrackerManager.RANOBEDB -> if (novel) v.add(Kind.LIGHT_NOVEL, 1.5, "RanobeDB (tracked)")
                TrackerManager.NOVELLIST -> if (novel) v.add(Kind.WEB_NOVEL, 0.5, "NovelList (tracked)")
                // Novel Updates only says "novel", which the source already told us; the plugin step can add the subtype
                else -> Unit
            }
        }
    }

    /** The type of the work book identification verified for this book (catalogs agreed; never a guess). */
    private fun identityEvidence(manga: Manga, v: Votes) {
        val k = runCatching {
            eu.kanade.presentation.more.MugiBookIdentity.identifiedKind(Injekt.get<android.app.Application>(), manga.id)
        }.getOrNull() ?: return
        val kind = when (k) { "MANGA", "ONESHOT" -> Kind.MANGA; "MANHWA" -> Kind.MANHWA; "MANHUA" -> Kind.MANHUA; "NOVEL" -> Kind.NOVEL; else -> null }
        kind?.takeIf { fits(it, manga.isNovel) }?.let { v.add(it, 1.5, "Book identification") }
    }

    /** The Knowledge Base kind for an AniList id (manga / manhwa / manhua / novel / oneshot), or null. */
    private fun knowledgeKind(aniListId: Long): Kind? = runCatching {
        val app = Injekt.get<android.app.Application>()
        when (eu.kanade.presentation.more.MugiKnowledge.typeOf(app, aniListId.toInt())) {
            "manga", "oneshot" -> Kind.MANGA
            "manhwa" -> Kind.MANHWA
            "manhua" -> Kind.MANHUA
            "novel" -> Kind.NOVEL
            else -> null
        }
    }.getOrNull()

    private class IdBag { var anilist: Long? = null; var mal: Long? = null; var mu: Long? = null; var baka: Long? = null; val genres = LinkedHashSet<String>(); var year: Int? = null; var longStrip = false }

    /** A tracker's title search: only the single clearly-best match counts, and only if it is clearly the same title. */
    /**
     * The book's other names from its own page ("Associated Names: …", "Alternative Titles: …",
     * "Alt: …"), so a title the databases list under another name (e.g. "Hello, Griffin the Fluffy
     * Bird!" for "Hello, Little Griffin!") is still found. Read only; nothing extra is downloaded.
     */
    fun altTitles(manga: Manga): List<String> {
        val d = manga.description.orEmpty()
        if (d.isBlank()) return emptyList()
        val label = Regex("""(?im)^\s*(?:associated names?|alternative(?: titles?| names?)?|alt(?:ernate)?(?: titles?| names?)?|other names?|also known as|aka)\s*[:：]\s*(.*)$""")
        val out = LinkedHashSet<String>()
        label.findAll(d).forEach { m ->
            // names follow on the same line, or on the next few lines
            val start = m.range.last + 1
            val rest = (m.groupValues[1] + "\n" + d.substring(minOf(start, d.length)).lineSequence().drop(1).take(6).takeWhile { it.isNotBlank() && !it.contains(':') }.joinToString("\n"))
            rest.split(';', '/', '\n', '|', '•').map { it.trim().trim('-', '*', ' ') }.filter { it.length in 2..120 }.forEach { seg ->
                // a name may contain commas ("Hello, Griffin the Fluffy Bird!"): keep it whole, and its
                // comma parts too when they're long enough to be names of their own
                out += seg
                if (seg.contains(',')) seg.split(',').map { it.trim() }.filter { it.length >= 8 }.forEach { out += it }
            }
        }
        out.removeAll { it.equals(manga.title, true) }
        return out.take(8)
    }

    private fun pick(ours: List<String>, hits: List<TrackSearch>, novel: Boolean): Pair<TrackSearch, Double>? {
        val scored = hits.map { h -> h to ours.maxOf { bestMatch(it, listOf(h.title) + h.synonyms) } }.sortedByDescending { it.second }
        val top = scored.firstOrNull() ?: return null
        if (top.second < 0.8) return null
        // two equally good matches that disagree on type: don't guess
        val rival = scored.getOrNull(1)
        if (rival != null && rival.second >= top.second - 0.02 && kindOf(rival.first.publishing_type) != kindOf(top.first.publishing_type)) return null
        return top
    }

    private suspend fun searchEvidence(manga: Manga, v: Votes, ids: IdBag) {
        val novel = manga.isNovel
        val title = manga.title
        val alts = altTitles(manga)
        val ours = listOf(title) + alts
        val tm = Injekt.get<TrackerManager>()
        // AniList and MangaUpdates are asked at the same time, and one that doesn't answer is passed over (you may be waiting)
        val (alHits, muHits) = kotlinx.coroutines.coroutineScope {
            val al = async {
                if (v.settled() || ids.anilist != null) return@async emptyList()
                val words = title.split(' ').filter { it.isNotBlank() }
                kotlinx.coroutines.withTimeoutOrNull(6_000) {
                    anilist(title, null, novel).ifEmpty {
                        // very long titles often find nothing: try the first words
                        if (words.size > 8) anilist(words.take(7).joinToString(" "), null, novel) else emptyList()
                    }
                }.orEmpty()
            }
            val mu = async {
                if (v.settled() || ids.mu != null) return@async emptyList()
                kotlinx.coroutines.withTimeoutOrNull(6_000) { eu.kanade.presentation.more.MugiCatalogs.mangaUpdatesAsTracks(title, novel) }.orEmpty()
            }
            al.await() to mu.await()
        }
        // 1) AniList (public)
        if (!v.settled() && ids.anilist == null) {
            val hits = alHits
            val scored = hits.map { h -> h to ours.maxOf { bestMatch(it, h.names) } }.sortedByDescending { it.second }
            val top = scored.firstOrNull()
            val rival = scored.getOrNull(1)
            if (top != null && top.second >= 0.8 && !(rival != null && rival.second >= top.second - 0.02 && alKind(rival.first) != alKind(top.first))) {
                ids.anilist = top.first.id; ids.mal = ids.mal ?: top.first.malId; ids.genres += top.first.genres; ids.year = ids.year ?: top.first.year
                ids.longStrip = ids.longStrip || top.first.longStrip
                alKind(top.first).takeIf { fits(it, novel) }?.let { v.add(it, top.second, "AniList") }
            }
        }
        // 2) MangaUpdates (public)
        if (!v.settled() && ids.mu == null) run {
            pick(ours, muHits, novel)?.let { (r, m) ->
                ids.mu = r.remote_id
                kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, m, "MangaUpdates") }
            }
        }
        // 2b) MangaDex (public, comics only): the language a book was first made in tells manga, manhwa and manhua apart
        if (!novel && !v.settled() && !eu.kanade.tachiyomi.vault.Vault.isPrivate(manga.id)) {
            val hits = kotlinx.coroutines.withTimeoutOrNull(6_000) { eu.kanade.presentation.more.MugiCatalogs.mangaDexAsTracks(title) }.orEmpty()
            pick(ours, hits, novel)?.let { (r, m) -> kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, m, "MangaDex") } }
        }
        // 3) MangaBaka (public)
        if (!v.settled() && ids.baka == null) tm.get(TrackerManager.MANGABAKA)?.let { mb ->
            val hits = gate("mangabaka", 2_200).run { if (novel) mb.searchNovels(title) else mb.search(title) }.orEmpty()
            pick(ours, hits, novel)?.let { (r, m) ->
                ids.baka = r.remote_id
                kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, m * 0.9, "MangaBaka") }
            }
        }
        // 4) Signed-in trackers: only when you're signed in, never starting a sign-in
        if (!v.settled() && ids.mal == null) tm.get(1L)?.takeIf { it.isLoggedIn }?.let { mal ->
            val hits = gate("mal", 1_000).run { if (novel) mal.searchNovels(title) else mal.search(title) }.orEmpty()
            pick(ours, hits, novel)?.let { (r, m) ->
                ids.mal = r.remote_id
                kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, m, "MyAnimeList") }
            }
        } else if (!v.settled() && ids.mal != null) tm.get(1L)?.takeIf { it.isLoggedIn }?.let { mal ->
            // AniList already told us the MyAnimeList ID: ask for that exact entry (MAL tells Light from Web novels best)
            gate("mal", 1_000).run { mal.search("id:${ids.mal}") }?.firstOrNull()?.let { r ->
                kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, 1.0, "MyAnimeList") }
            }
        }
        if (!v.settled() && !novel) tm.get(TrackerManager.KITSU)?.takeIf { it.isLoggedIn }?.let { k ->
            val hits = gate("kitsu", 1_000).run { k.search(title) }.orEmpty()
            pick(ours, hits, novel)?.let { (r, m) -> kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, m * 0.9, "Kitsu") } }
        }
        // 5) nothing found under the main title: ask AniList and MangaUpdates with the book's other names
        if (v.best() == null && alts.isNotEmpty()) {
            for (alt in alts.take(2)) {
                if (v.best() != null) break
                val ah = anilist(alt, null, novel)
                val top = ah.map { h -> h to ours.maxOf { bestMatch(it, h.names) } }.maxByOrNull { it.second }
                if (top != null && top.second >= 0.85) {
                    ids.anilist = top.first.id; ids.mal = ids.mal ?: top.first.malId; ids.longStrip = ids.longStrip || top.first.longStrip
                    alKind(top.first).takeIf { fits(it, novel) }?.let { v.add(it, top.second, "AniList (other name)") }
                }
                run {
                    val mh = eu.kanade.presentation.more.MugiCatalogs.mangaUpdatesAsTracks(alt, novel)
                    pick(ours, mh, novel)?.let { (r, m) -> kindOf(r.publishing_type).takeIf { fits(it, novel) }?.let { v.add(it, m, "MangaUpdates (other name)") } }
                }
            }
        }
        // 6) Novel-only databases, for the Light/Web split
        if (novel && !subtypeKnown(v)) tm.get(TrackerManager.RANOBEDB)?.let { rb ->
            val hits = gate("ranobedb", 1_500).run { rb.search(title) }.orEmpty()
            val m = hits.maxOfOrNull { bestMatch(title, listOf(it.title) + it.synonyms) } ?: 0.0
            if (m >= 0.85) v.add(Kind.LIGHT_NOVEL, 0.9, "RanobeDB")
        }
    }

    private fun subtypeKnown(v: Votes): Boolean {
        val sub = v.score.filterKeys { it != Kind.NOVEL }
        val b = sub.maxByOrNull { it.value } ?: return false
        return b.value >= 1.0 && b.value / sub.values.sum() >= 0.75
    }

    /** Last resort for novels: your installed Novel Updates plugin, one at a time, short time limit. */
    private suspend fun pluginEvidence(manga: Manga, v: Votes) {
        if (!manga.isNovel || subtypeKnown(v)) return
        val src = runCatching {
            Injekt.get<tachiyomi.domain.source.service.SourceManager>().getAll()
                .firstOrNull { it.isNovelSource && it.name.lowercase().replace(" ", "").contains("novelupdates") && it.id != manga.source }
        }.getOrNull() as? CatalogueSource ?: return
        gate("plugin-nu", 3_000).run {
            val page = src.getSearchManga(1, manga.title, src.getFilterList())
            val hit = page.mangas.map { it to match(manga.title, it.title) }.maxByOrNull { it.second }?.takeIf { it.second >= 0.85 }?.first ?: return@run
            val details = eu.kanade.tachiyomi.source.MugiAskBook.details(src, hit)
            Regex("""(?im)type\s*[:：]\s*([A-Za-z ]{3,20})""").find(details.description.orEmpty())?.groupValues?.get(1)?.let { w ->
                kindOf(w.trim())?.takeIf { it.isNovel }?.let { v.add(it, 1.2, "Novel Updates plugin") }
            }
        }
    }

    /** Works a book out (or returns the cached answer). Network is only touched when needed. */
    suspend fun resolve(manga: Manga, force: Boolean = false): Info {
        loadAll()
        val key = titleKey(manga.title)
        mem[manga.id]?.let { old ->
            if (old.manual) return old
            if (!force && old.kind != null) return old
            if (!force && System.currentTimeMillis() - old.checkedAt < 24 * 3600_000L) return old
        }
        // the same title already worked out for another copy of the book (another source)
        sameTitle(key, manga.isNovel, manga.id)?.let { other ->
            if (other.manual || other.confidence >= 0.75) {
                val copy = other.copy(mangaId = manga.id, manual = false, why = "Same title as another of your books (" + other.why + ")", checkedAt = now())
                save(copy, key, manga.isNovel); return copy
            }
        }
        val v = Votes(); val ids = IdBag()
        sourceEvidence(manga, v, ids)
        // a clear format tag from the source is enough on its own: no network
        val sourceOnly = v.best()?.value ?: 0.0
        if (!(sourceOnly >= 1.0 && v.share() == 1.0)) {
            identityEvidence(manga, v)
            trackedEvidence(manga, v, ids)
            searchEvidence(manga, v, ids)
            pluginEvidence(manga, v)
        }
        val info = decide(manga, v, ids)
        save(info, key, manga.isNovel)
        return info
    }

    private fun decide(manga: Manga, v: Votes, ids: IdBag): Info {
        val why = v.why.distinct().joinToString(" · ")
        val ranked = v.score.entries.sortedByDescending { it.value }
        val base = Info(
            manga.id, null, 0.0, why, ranked.take(2).map { it.key }, false, now(),
            ids.anilist, ids.mal, ids.mu, ids.baka, ids.genres.take(12).joinToString(","), ids.year,
        )
        if (manga.isNovel) {
            // the source already says it's a novel: only the Light/Web split can be unsure
            val sub = v.score.filterKeys { it != Kind.NOVEL }
            val b = sub.maxByOrNull { it.value }
            return if (b != null && b.value >= 0.9 && b.value / sub.values.sum() >= 0.66) {
                base.copy(kind = b.key, confidence = (b.value / sub.values.sum()) * minOf(1.0, b.value / 1.5), maybe = emptyList())
            } else {
                base.copy(kind = Kind.NOVEL, confidence = 0.7, maybe = ranked.map { it.key }.filter { it != Kind.NOVEL }.ifEmpty { listOf(Kind.LIGHT_NOVEL, Kind.WEB_NOVEL) })
            }
        }
        val b = v.best()
        return if (b != null && b.value >= 0.85 && v.share() >= 0.66) {
            // a Japanese work published as a vertical full-colour webtoon goes with the webtoons
            val k = if (b.key == Kind.MANGA && ids.longStrip) Kind.WEBTOON else b.key
            base.copy(kind = k, confidence = v.share() * minOf(1.0, b.value / 1.5), maybe = emptyList(),
                why = if (k == Kind.WEBTOON) (why + " · Long Strip (webtoon format)").trimStart(' ', '·') else why)
        } else base
    }

    private fun now() = System.currentTimeMillis()

    // ---- background queue (never blocks loading) --------------------------------------------------

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val single = Semaphore(1)

    /** Check one newly added book in the background, then move it if it was auto-filed and you haven't touched it. */
    fun enqueue(manga: Manga, autoFiledInto: List<Long>?) {
        scope.launch {
            single.withPermit {
                val info = runCatching { resolve(manga) }.getOrNull() ?: return@withPermit
                if (autoFiledInto == null || !SmartCategories.enabled || info.kind == null) return@withPermit
                delay(1_500) // let the add finish saving its categories first
                runCatching { refile(manga.id, info, autoFiledInto) }
            }
        }
    }

    private suspend fun refile(mangaId: Long, info: Info, autoFiledInto: List<Long>) {
        if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) return
        val getCats = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>()
        val current = getCats.await(mangaId).map { it.id }.filter { it != 0L }
        // only if the book is still exactly where it was put when you added it
        if (current.toSet() != autoFiledInto.filter { it != 0L }.toSet()) return
        val target = SmartCategories.findCategory(getCats.await(), info.kind!!.toSuggestion()) ?: return
        if (target.id in current) return
        val all = getCats.await()
        val typed = current.filter { id -> all.firstOrNull { it.id == id }?.let { c -> SmartCategories.isTypeCategory(c) } == true }
        Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(mangaId, (current - typed.toSet() + target.id).distinct())
    }

    // ---- test run over the whole library (dry run: moves nothing) --------------------------------

    data class Progress(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val current: String = "", val finishedAt: Long = 0L)

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()
    private var runJob: Job? = null

    /** Checks every library book (cached answers are reused; unsure ones are asked again if [recheckUnsure]). */
    fun startTestRun(recheckUnsure: Boolean, sortAfter: Boolean = false) {
        if (runJob?.isActive == true) return
        runJob = scope.launch {
            val books = runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await() }.getOrDefault(emptyList())
                .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
                .map { it.manga }.distinctBy { it.id }
            runCatching { restorePicks(books) }
            _progress.value = Progress(true, 0, books.size)
            val done = java.util.concurrent.atomic.AtomicInteger(0)
            val lanes = Semaphore(3)
            books.map { m ->
                launch {
                    lanes.withPermit {
                        if (!isActive) return@withPermit
                        val old = cached(m.id)
                        val force = recheckUnsure && old != null && !old.manual && (old.kind == null || old.kind == Kind.NOVEL)
                        runCatching { resolve(m, force) }
                        _progress.value = _progress.value.copy(done = done.incrementAndGet(), current = m.title)
                    }
                }
            }.forEach { it.join() }
            _progress.value = _progress.value.copy(running = false, current = "", finishedAt = now())
            if (sortAfter) {
                // only a finished pass counts (closed early, it carries on next time)
                metaPrefs()?.edit()?.putLong("last_fill", System.currentTimeMillis())?.apply()
                runCatching { sortIntoFolders() }
            }
        }
    }

    /**
     * Quietly checks library books that have no answer yet, in the background (the library calls this
     * when it opens; at most every 6 hours). Same polite pace as the test run; moves nothing.
     */
    fun backgroundFill() {
        // backups: restore after a reinstall, then (every 6 hours) find backups for books without one
        scope.launch {
            runCatching {
                MugiAltSources.restoreFromBackup(Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().map { it.manga }.distinctBy { it.id })
                MugiAltSources.autoFindBackups()
            }
        }
        if (runJob?.isActive == true) return
        // you signed in to (or out of) a tracker: ask again about the books it wasn't sure of
        val signedIn = runCatching {
            Injekt.get<TrackerManager>().trackers.filter { it.isLoggedIn }.map { it.id }.sorted().joinToString(",")
        }.getOrDefault("")
        val p = metaPrefs()
        if (p != null && p.getString("signed_in", null) != signedIn) {
            val first = !p.contains("signed_in")
            p.edit().putString("signed_in", signedIn).apply()
            if (!first || signedIn.isNotEmpty()) {
                startTestRun(recheckUnsure = true, sortAfter = true)
                return
            }
        }
        val last = p?.getLong("last_fill", 0L) ?: 0L
        if (System.currentTimeMillis() - last < 6 * 3600_000L) {
            // already checked lately: just put any known books into your folders
            scope.launch { runCatching { sortIntoFolders() } }
            return
        }
        startTestRun(recheckUnsure = false, sortAfter = true)
    }

    private fun metaPrefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_metadata"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    // ---- sorting books into your own folders (Option 1) ------------------------------------------

    /** The last automatic sort: how many books moved and when (for the library's Undo bar). */
    data class LastSort(val moved: Int, val at: Long)
    val lastSort = MutableStateFlow<LastSort?>(null)

    /**
     * Puts each library book the sorter is sure about into your folder for its type (Manhwa → your
     * Manhwa/Webtoon folder, Manga → Manga, Comics → Comic, Light Novels → Light Novel, …). It takes
     * the book out of your other type folders only; Favorites and your own themes stay. Books you
     * picked a type for always follow your pick. Unsure books stay where they are. Manhua gets its own
     * MANHUA folder if you don't have one. The old folders are kept for Undo.
     */
    /**
     * [everything]: "Sort everything again" re-files every book by its type, also ones that were in
     * a wrong folder before sorting started. Only books you picked a type for keep your pick.
     * Returns how many books moved. All of it is a background job: loading and reading never wait.
     */
    suspend fun sortIntoFolders(everything: Boolean = false): Int {
        if (!SmartCategories.enabled) return 0
        loadAll()
        val getCats = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>()
        val setCats = Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>()
        val prefs = metaPrefs()
        // an earlier build renamed your WEBTOON folder to MANHWA: it goes back to WEBTOON (once)
        if (prefs?.getBoolean("renamed_webtoon", false) == true && prefs.getBoolean("renamed_back", false) != true) {
            val all = getCats.await().filterNot { it.isSystemCategory }
            val m = all.firstOrNull { it.name.trim().equals("manhwa", true) }
            if (m != null && all.none { it.name.trim().equals("webtoon", true) }) {
                runCatching { Injekt.get<tachiyomi.domain.category.interactor.RenameCategory>().await(m.id, if (m.name == m.name.uppercase()) "WEBTOON" else "Webtoon") }
            }
            prefs.edit().putBoolean("renamed_back", true).apply()
        }
        // manhua lives in Webtoon now: an earlier MANHUA folder is emptied into Webtoon and removed (once)
        if (prefs?.getBoolean("merged_manhua", false) != true) {
            runCatching {
                val all = getCats.await().filterNot { it.isSystemCategory }
                val manhua = all.firstOrNull { it.name.trim().equals("manhua", true) && SmartCategories.folderTypeSetting(it) == null }
                if (manhua != null) {
                    val web = SmartCategories.findCategory(all.filter { it.id != manhua.id }, SmartCategories.Suggestion("Webtoon"))
                    if (web == null) {
                        // no Webtoon folder yet: this one becomes it
                        Injekt.get<tachiyomi.domain.category.interactor.RenameCategory>().await(manhua.id, if (manhua.name == manhua.name.uppercase()) "WEBTOON" else "Webtoon")
                    } else {
                        Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await().distinctBy { it.manga.id }
                            .filter { manhua.id in it.categories }
                            .forEach { lm -> setCats.await(lm.manga.id, (lm.categories.filter { it != 0L && it != manhua.id } + web.id).distinct()) }
                        Injekt.get<tachiyomi.domain.category.interactor.DeleteCategory>().await(manhua.id)
                    }
                }
            }
            prefs?.edit()?.putBoolean("merged_manhua", true)?.apply()
        }
        var cats = getCats.await().filterNot { it.isSystemCategory }
        SmartCategories.restoreFolderTypes(cats)
        // only when you already have type folders (otherwise there's nothing of yours to sort into)
        if (cats.none { SmartCategories.isTypeCategory(it) }) return 0
        val upperStyle = cats.filter { SmartCategories.isTypeCategory(it) }.all { it.name == it.name.uppercase() }
        val books = runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await() }.getOrDefault(emptyList())
            .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }
            .distinctBy { it.manga.id }
        val before = HashMap<Long, List<Long>>()
        // where the sorter itself put each book; a book you moved since is yours and never moved again
        val placed = HashMap<Long, Long>()
        prefs?.getString("placed", null).orEmpty().split(';').forEach { e ->
            val k = e.substringBefore(':').toLongOrNull(); val c = e.substringAfter(':', "").toLongOrNull()
            if (k != null && c != null) placed[k] = c
        }
        // books an earlier sort moved (before this record existed) count as placed by the sorter
        val movedBefore = prefs?.getString("undo", null).orEmpty().split(';').mapNotNull { it.substringBefore(':').toLongOrNull() }.toSet()
        // after the first full sort, books you keep in one of your type folders are left alone
        val sortedOnce = prefs?.getBoolean("sorted_once", false) == true || movedBefore.isNotEmpty()
        fun isType(id: Long) = cats.firstOrNull { it.id == id }?.let { SmartCategories.isTypeCategory(it) } == true
        for (lm in books) {
            val id = lm.manga.id
            val current = lm.categories.filter { it != 0L }
            val typeFolders = current.filter(::isType)
            val info = mem[id]
            if (typeFolders.isNotEmpty() && !everything) {
                val placedId = placed[id] ?: if (id in movedBefore && typeFolders.size == 1) typeFolders[0].also { placed[id] = it } else null
                if (placedId != null) {
                    if (typeFolders != listOf(placedId)) {
                        // you moved it: the folder you chose is its type from now on
                        val k = typeFolders.singleOrNull()?.let { fid -> cats.firstOrNull { it.id == fid } }?.let { kindForFolder(it) }
                        // (Webtoon folder = Korean, Chinese and Japanese webtoons: keep the country we know)
                        val sameGroup = k != null && k.webtoonGroup && info?.kind?.webtoonGroup == true
                        if (k != null && !sameGroup && info?.manual != true) rememberPick(lm.manga, k)
                        if (k != null && !sameGroup && info?.manual != true) mem[id]?.let { setManualById(id, it, k) } ?: setManual(lm.manga, k)
                        placed.remove(id)
                        continue
                    }
                    // still where the sorter put it: it may be re-sorted with a better answer (below)
                } else if (sortedOnce && info?.manual != true && typeFolders.size == 1) {
                    continue // you put it there yourself
                }
                // in two type folders at once (e.g. MANGA and WEBTOON): keep only the one for its type
            }
            val kind = info?.kind ?: continue
            if (!info.manual && info.confidence < 0.6 && kind != Kind.NOVEL) continue
            val type = if (lm.manga.isNovel) tachiyomi.domain.category.model.Category.CONTENT_TYPE_NOVEL else tachiyomi.domain.category.model.Category.CONTENT_TYPE_MANGA
            fun fits(c: tachiyomi.domain.category.model.Category) = c.contentType == type || c.contentType == tachiyomi.domain.category.model.Category.CONTENT_TYPE_ALL
            var target = SmartCategories.findCategory(cats.filter(::fits), kind.toSuggestion())
            if (target == null) continue
            if (typeFolders == listOf(target.id)) continue // already right
            // "a novel" with no Light/Web answer: leave it in the novel folder it's in
            if (kind == Kind.NOVEL && typeFolders.isNotEmpty()) continue
            // taking a book out of a type folder needs a surer answer (your pick always counts)
            if (typeFolders.isNotEmpty() && !info.manual && info.confidence < 0.7) continue
            val next = (current - typeFolders.toSet() + target.id).distinct()
            runCatching { setCats.await(id, next) }.onSuccess {
                before[id] = current
                placed[id] = target.id
            }
        }
        prefs?.edit()
            ?.putBoolean("sorted_once", true)
            ?.putString("placed", placed.entries.joinToString(";") { "${it.key}:${it.value}" })
            ?.apply()
        if (before.isNotEmpty()) {
            prefs?.edit()?.putString("undo", before.entries.joinToString(";") { (bid, c) -> "$bid:" + c.joinToString(",") })?.apply()
            lastSort.value = LastSort(before.size, System.currentTimeMillis())
        }
        return before.size
    }

    // ---- one-time "Sort your library by type?" card (people without type folders) ---------------

    private fun folderName(k: Kind) = when (k) {
        Kind.MANGA -> "Manga"
        Kind.MANHWA, Kind.WEBTOON, Kind.MANHUA -> "Webtoon"
        Kind.COMICS -> "Comics"
        Kind.LIGHT_NOVEL -> "Light Novels"
        Kind.WEB_NOVEL -> "Web Novels"
        Kind.TRADITIONAL, Kind.NOVEL -> "Novels"
    }

    /** The folders the card would make, with how many books go in each; null when it shouldn't show. */
    suspend fun setupOffer(): List<Pair<String, Int>>? {
        val prefs = metaPrefs() ?: return null
        if (prefs.getBoolean("setup_done", false) || !SmartCategories.enabled) return null
        val cats = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await().filterNot { it.isSystemCategory }
        if (cats.any { SmartCategories.isTypeCategory(it) }) return null // they already have their own
        loadAll()
        val books = Injekt.get<tachiyomi.domain.manga.interactor.GetLibraryManga>().await()
            .filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.manga.id) }.distinctBy { it.manga.id }
        if (books.size < 5) return null
        val counts = LinkedHashMap<String, Int>()
        books.forEach { lm -> mem[lm.manga.id]?.kind?.let { counts.merge(folderName(it), 1, Int::plus) } }
        if (counts.values.sum() < 3) return null // still working them out
        val order = listOf("Manga", "Webtoon", "Comics", "Light Novels", "Web Novels", "Novels")
        return order.mapNotNull { n -> counts[n]?.let { n to it } }
    }

    /** "Set up folders": makes only the folders needed, then sorts every book into them (Undo shows). */
    suspend fun setUpFolders() {
        val offer = setupOffer() ?: return
        val getCats = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>()
        val create = Injekt.get<tachiyomi.domain.category.interactor.CreateCategoryWithName>()
        val have = getCats.await().map { it.name.trim().lowercase() }.toSet()
        offer.forEach { (name, _) ->
            if (name.lowercase() !in have) {
                val type = if (name.contains("Novel")) tachiyomi.domain.category.model.Category.CONTENT_TYPE_NOVEL else tachiyomi.domain.category.model.Category.CONTENT_TYPE_MANGA
                runCatching { create.await(name, type) }
            }
        }
        metaPrefs()?.edit()?.putBoolean("setup_done", true)?.apply()
        sortIntoFolders(everything = true)
    }

    /** "No thanks": the card never shows again (the Smart Categories filters still work). */
    fun declineSetup() {
        metaPrefs()?.edit()?.putBoolean("setup_done", true)?.apply()
        version.value = version.value + 1
    }

    // ---- your picks go into the app's backup (the main settings file), so a reinstall keeps them ----

    private fun backupPrefs() = runCatching {
        eu.kanade.tachiyomi.mugi.MugiProfileData.defaultPrefs(Injekt.get<android.app.Application>())
    }.getOrNull()

    /** Your pick for a book, saved by source + link (ids change after a restore). */
    private fun rememberPick(manga: Manga, kind: Kind?) {
        val p = backupPrefs() ?: return
        val key = "${manga.source}|${manga.url}"
        val map = p.getString("mugi_sorter_picks", null).orEmpty().split('\n').filter { it.isNotBlank() && !it.startsWith("$key\t") }.toMutableList()
        if (kind != null) map += "$key\t${kind.name}"
        p.edit().putString("mugi_sorter_picks", map.joinToString("\n")).apply()
    }

    /** After a restore: your saved picks come back for the books in your library. */
    private fun restorePicks(books: List<Manga>) {
        val raw = backupPrefs()?.getString("mugi_sorter_picks", null).orEmpty()
        if (raw.isBlank()) return
        val picks = raw.split('\n').mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        books.forEach { m ->
            val k = picks["${m.source}|${m.url}"]?.let { n -> Kind.entries.firstOrNull { it.name == n } } ?: return@forEach
            if (mem[m.id]?.manual != true) {
                save((mem[m.id] ?: Info(m.id, null, 0.0, "", emptyList(), false, 0L)).copy(kind = k, confidence = 1.0, why = "Your pick", maybe = emptyList(), manual = true, checkedAt = now()), titleKey(m.title), m.isNovel)
            }
        }
    }

    // ---- the pages you read: manga pages or a webtoon strip ------------------------------------

    private val shapeSamples = java.util.concurrent.ConcurrentHashMap<Long, MutableList<Double>>()
    private val shapeDone = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Long, Boolean>())

    /**
     * Called by the reader with a page's image (size only is read, for the first few pages of a
     * book). Tall strips mean a webtoon, normal pages mean manga: it decides between the two for
     * Japanese titles that exist in both forms (e.g. Monster Eater), because it's *your* copy.
     */
    fun notePageShape(mangaId: Long, open: () -> java.io.InputStream) {
        if (mangaId in shapeDone) return
        val list = shapeSamples.getOrPut(mangaId) { java.util.Collections.synchronizedList(ArrayList()) }
        if (list.size >= 6) return
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { open().use { android.graphics.BitmapFactory.decodeStream(it, null, o) } }
        if (o.outWidth <= 0 || o.outHeight <= 0) return
        val r = o.outHeight.toDouble() / o.outWidth
        if (r < 1.1) return // a double-page spread or a wide panel: says nothing
        list += r
        if (list.size < 4) return
        shapeDone += mangaId
        val median = list.sorted()[list.size / 2]
        val strip = median >= 2.2
        val pages = median in 1.2..1.8
        if (!strip && !pages) return
        scope.launch {
            loadAll()
            val old = mem[mangaId]
            if (old?.manual == true) return@launch
            val k = old?.kind
            val next = when {
                strip && (k == null || k == Kind.MANGA) -> Kind.WEBTOON
                pages && k == Kind.WEBTOON -> Kind.MANGA
                else -> return@launch
            }
            val why = ((old?.why ?: "") + " · Your pages: " + (if (strip) "long strip" else "manga pages")).trimStart(' ', '·')
            val info = (old ?: Info(mangaId, null, 0.0, "", emptyList(), false, 0L)).copy(kind = next, confidence = 0.9, why = why, maybe = emptyList(), checkedAt = now())
            mem[mangaId] = info
            runCatching {
                // update only these fields (the book's other saved details stay)
                val v = ContentValues().apply {
                    put("kind", info.kind?.name); put("confidence", info.confidence); put("why", info.why); put("maybe", ""); put("checked_at", info.checkedAt)
                }
                if (db.writableDatabase.update("book", v, "manga_id = ?", arrayOf(mangaId.toString())) == 0) {
                    v.put("manga_id", mangaId); v.put("manual", 0)
                    db.writableDatabase.insert("book", null, v)
                }
            }
            bump()
            runCatching { sortIntoFolders() }
        }
    }

    private fun setManualById(id: Long, old: Info, kind: Kind) {
        mem[id] = old.copy(kind = kind, confidence = 1.0, why = "Your folder", maybe = emptyList(), manual = true, checkedAt = now())
        runCatching {
            db.writableDatabase.execSQL(
                "UPDATE book SET kind = ?, confidence = 1.0, why = 'Your folder', maybe = '', manual = 1, checked_at = ? WHERE manga_id = ?",
                arrayOf<Any>(kind.name, now(), id),
            )
        }
        bump()
    }

    /** The type a folder of yours stands for (MANHWA / Webtoon → Manhwa, LIGHT NOVEL → Light Novels…). */
    fun kindForFolder(c: tachiyomi.domain.category.model.Category): Kind? = SmartCategories.typeOfCategory(c)?.let { label -> Kind.entries.firstOrNull { it.label == label } }

    /** Puts the books from the last automatic sort back in the folders they were in. */
    suspend fun undoLastSort() {
        val prefs = metaPrefs()
        val raw = prefs?.getString("undo", null).orEmpty()
        val setCats = Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>()
        raw.split(';').filter { it.isNotBlank() }.forEach { e ->
            val id = e.substringBefore(':').toLongOrNull() ?: return@forEach
            val cats = e.substringAfter(':', "").split(',').mapNotNull { it.toLongOrNull() }
            runCatching { setCats.await(id, cats) }
        }
        prefs?.edit()?.remove("undo")?.putBoolean("sorted_once", true)?.apply()
        lastSort.value = null
    }

    fun stopTestRun() {
        runJob?.cancel()
        _progress.value = _progress.value.copy(running = false, current = "")
    }
}
