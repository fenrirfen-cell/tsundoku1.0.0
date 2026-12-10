package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.presentation.more.MugiDiscovery.Card
import eu.kanade.presentation.more.MugiDiscovery.Section
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Expedition (data only; the screen is Claude 1's): exploring on purpose, with combined filters, through AniList's
 * public search. Published chapter counts are AniList's (null = unknown, never estimated); what your sources have is a
 * separate fact ([MugiSourceFind]). Web novels mostly aren't on AniList: their exploration goes through your novel
 * plugins and Novel Updates, not these filters.
 */
object MugiExpedition {

    enum class Format(val aniList: String, val country: String?) {
        MANGA("MANGA", "JP"), MANHWA("MANGA", "KR"), MANHUA("MANGA", "CN"), LIGHT_NOVEL("NOVEL", null), ONE_SHOT("ONE_SHOT", null),
    }

    enum class Mode { FILTERS, SIMILAR_LENGTH, SHORT, LONG, COMPLETED, HIDDEN_GEMS, OUTSIDE_USUAL }

    data class Filters(
        val formats: Set<Format> = emptySet(),
        val chaptersMin: Int? = null,
        val chaptersMax: Int? = null,
        /** FINISHED, RELEASING, HIATUS, NOT_YET_RELEASED, CANCELLED */
        val status: String? = null,
        val genres: Set<String> = emptySet(),
        val excludeGenres: Set<String> = emptySet(),
        /** AniList tags (themes), all required */
        val themes: Set<String> = emptySet(),
        val yearFrom: Int? = null,
        val yearTo: Int? = null,
        val hasAnime: Boolean = false,
        val excludeOwned: Boolean = true,
        val minScore: Int? = null,
        val maxPopularity: Int? = null,
        val sort: String = "POPULARITY_DESC",
    )

    /** Ready-made explorations; [lengthOf] = chapters of the book you picked (Similar length). */
    fun preset(mode: Mode, base: Filters = Filters(), lengthOf: Int? = null, usualGenres: Set<String> = emptySet()): Filters = when (mode) {
        Mode.FILTERS -> base
        Mode.SIMILAR_LENGTH -> lengthOf?.let { base.copy(chaptersMin = (it * 0.8).toInt(), chaptersMax = (it * 1.2).toInt() + 1, status = "FINISHED") } ?: base
        Mode.SHORT -> base.copy(chaptersMax = 20)
        Mode.LONG -> base.copy(chaptersMin = 200)
        Mode.COMPLETED -> base.copy(status = "FINISHED")
        Mode.HIDDEN_GEMS -> base.copy(minScore = 75, maxPopularity = 15_000, sort = "SCORE_DESC")
        Mode.OUTSIDE_USUAL -> base.copy(excludeGenres = base.excludeGenres + usualGenres.take(3), sort = "SCORE_DESC", minScore = 70)
    }

    /** Pure (tested): the AniList search variables for the filters, one set per country / format group. */
    fun variables(f: Filters, page: Int = 1): List<JsonObject> {
        val groups = f.formats.ifEmpty { setOf(Format.MANGA, Format.MANHWA, Format.MANHUA, Format.LIGHT_NOVEL) }
            .groupBy { it.aniList to it.country }
        return groups.keys.map { (format, country) ->
            buildJsonObject {
                put("page", page)
                putJsonArray("format") { add(format) }
                country?.let { put("country", it) }
                f.status?.let { put("status", it) }
                if (f.genres.isNotEmpty()) putJsonArray("genres") { f.genres.forEach { add(it) } }
                if (f.excludeGenres.isNotEmpty()) putJsonArray("notGenres") { f.excludeGenres.forEach { add(it) } }
                if (f.themes.isNotEmpty()) putJsonArray("tags") { f.themes.forEach { add(it) } }
                f.chaptersMin?.let { put("chMin", (it - 1).coerceAtLeast(0)) }
                f.chaptersMax?.let { put("chMax", it + 1) }
                f.yearFrom?.let { put("from", it * 10000) }
                f.yearTo?.let { put("to", (it + 1) * 10000) }
                f.minScore?.let { put("score", it - 1) }
                f.maxPopularity?.let { put("pop", it) }
                putJsonArray("sort") { add(f.sort) }
            }
        }
    }

    private const val QUERY = "query(\$page:Int,\$format:[MediaFormat],\$country:CountryCode,\$status:MediaStatus,\$genres:[String]," +
        "\$notGenres:[String],\$tags:[String],\$chMin:Int,\$chMax:Int,\$from:FuzzyDateInt,\$to:FuzzyDateInt,\$score:Int,\$pop:Int," +
        "\$sort:[MediaSort]){Page(page:\$page,perPage:30){media(type:MANGA,isAdult:false,format_in:\$format,countryOfOrigin:\$country," +
        "status:\$status,genre_in:\$genres,genre_not_in:\$notGenres,tag_in:\$tags,chapters_greater:\$chMin,chapters_lesser:\$chMax," +
        "startDate_greater:\$from,startDate_lesser:\$to,averageScore_greater:\$score,popularity_lesser:\$pop,sort:\$sort){" +
        "${MugiDiscovery.NODE} averageScore popularity relations{edges{relationType node{type}}}}}}"

    /** Runs the exploration (AniList, paced and shared with the other look-ups). Owned books left out when asked. */
    suspend fun explore(context: Context, f: Filters, page: Int = 1): List<Card> = withContext(Dispatchers.IO) {
        val owned = if (f.excludeOwned) MugiBookIdentity.matches(context).mapNotNull { it.aniListId }.toSet() else emptySet()
        variables(f, page).flatMap { v ->
            val root = MugiDiscovery.post(QUERY, v) ?: return@flatMap emptyList()
            root.path("data", "Page", "media").mapNotNull { m ->
                val o = m as? JsonObject ?: return@mapNotNull null
                val id = o.int("id") ?: return@mapNotNull null
                if (id in owned) return@mapNotNull null
                if (f.hasAnime && o.path("relations", "edges").none { e -> (e as? JsonObject)?.let { it.str("relationType") == "ADAPTATION" && (it["node"] as? JsonObject)?.str("type") == "ANIME" } == true }) return@mapNotNull null
                MugiDiscovery.card(Section.EXPEDITION, o, null, reasonFor(f, o)).copy(score = (o.int("averageScore") ?: 0).toDouble())
            }
        }.distinctBy { it.aniListId }
    }

    private fun reasonFor(f: Filters, o: JsonObject): String = buildList {
        o.int("chapters")?.let { add("$it chapters published") } ?: add("Chapter count unknown")
        if (f.status == "FINISHED") add("completed")
        if (f.maxPopularity != null) o.int("popularity")?.let { add("a hidden gem ($it readers on AniList)") }
    }.joinToString(" · ")

    /** Stories similar to one book: AniList's community recommendations for it, owned books left out. */
    suspend fun similarTo(context: Context, aniListId: Int, title: String): List<Card> = withContext(Dispatchers.IO) {
        if (aniListId <= 0) return@withContext emptyList()
        val owned = MugiBookIdentity.matches(context).mapNotNull { it.aniListId }.toSet()
        val q = "query(\$id:Int){Media(id:\$id){recommendations(sort:RATING_DESC,perPage:25){nodes{rating mediaRecommendation{${MugiDiscovery.NODE}}}}}}"
        val root = MugiDiscovery.post(q, buildJsonObject { put("id", aniListId) }) ?: return@withContext emptyList()
        root.path1("data", "Media").path("recommendations", "nodes").mapNotNull { r ->
            val ro = r as? JsonObject ?: return@mapNotNull null
            val n = ro["mediaRecommendation"] as? JsonObject ?: return@mapNotNull null
            val rating = ro.int("rating") ?: 0
            if (rating <= 0 || n.int("id") in owned || n.str("isAdult") == "true") return@mapNotNull null
            MugiDiscovery.card(Section.EXPEDITION, n, null, "Recommended with $title ($rating readers agree)").copy(score = rating.toDouble())
        }
    }

    /** Other works by a writer or artist (AniList staff search), owned books left out. */
    suspend fun byCreator(context: Context, name: String): List<Card> = withContext(Dispatchers.IO) {
        val owned = MugiBookIdentity.matches(context).mapNotNull { it.aniListId }.toSet()
        val q = "query(\$s:String){Page(perPage:3){staff(search:\$s){name{full} staffMedia(type:MANGA,sort:POPULARITY_DESC,perPage:25){nodes{${MugiDiscovery.NODE}}}}}}"
        val root = MugiDiscovery.post(q, buildJsonObject { put("s", name) }) ?: return@withContext emptyList()
        root.path("data", "Page", "staff").mapNotNull { it as? JsonObject }
            .filter { st -> (st["name"] as? JsonObject)?.str("full")?.let { BookMatchRules.similarity(it, name) >= 0.85 } == true }
            .flatMap { st ->
                val full = (st["name"] as? JsonObject)?.str("full") ?: name
                st.path("staffMedia", "nodes").mapNotNull { it as? JsonObject }
                    .filter { it.int("id") !in owned && it.str("isAdult") != "true" }
                    .map { MugiDiscovery.card(Section.EXPEDITION, it, null, "By $full") }
            }.distinctBy { it.aniListId }
    }

    /** Story comparison: the catalog facts of two works side by side (no judgements). */
    fun compare(a: Card, b: Card): List<Triple<String, String, String>> = listOf(
        Triple("Type", a.kind, b.kind),
        Triple("Status", a.status ?: "Unknown", b.status ?: "Unknown"),
        Triple("Published", a.units ?: "Unknown", b.units ?: "Unknown"),
        Triple("Started", a.dateText ?: "Unknown", b.dateText ?: "Unknown"),
        Triple("Genres", a.genres.joinToString().ifEmpty { "Unknown" }, b.genres.joinToString().ifEmpty { "Unknown" }),
        Triple("Shared genres", a.genres.intersect(b.genres.toSet()).joinToString().ifEmpty { "None" }, ""),
    )

    // ------------------------------------------------------------------ Story Detective (structured)

    data class Clues(
        val characterNames: List<String> = emptyList(),
        val genres: Set<String> = emptySet(),
        val themes: Set<String> = emptySet(),
        val format: Format? = null,
        val yearApprox: Int? = null,
        /** Free text ("a school where students are ranked by points"): used for Wikipedia search only. */
        val description: String? = null,
    )

    data class Candidate(val card: Card, val evidence: List<String>, val points: Int)

    /**
     * Candidates for a story you half-remember. Always candidates, never "the answer": each says why it's here.
     * Evidence: a remembered character's name in AniList's character search, genres/themes/year/format filters,
     * and (with a description) Wikipedia's search, whose hits are checked against AniList by title.
     */
    suspend fun detective(context: Context, c: Clues): List<Candidate> = withContext(Dispatchers.IO) {
        val score = HashMap<Int, Int>()
        val why = HashMap<Int, MutableList<String>>()
        val cards = HashMap<Int, Card>()
        fun hit(card: Card, pts: Int, reason: String) {
            cards.putIfAbsent(card.aniListId, card)
            score[card.aniListId] = (score[card.aniListId] ?: 0) + pts
            why.getOrPut(card.aniListId) { ArrayList() }.let { if (reason !in it) it += reason }
        }
        // 1. remembered characters
        c.characterNames.filter { it.isNotBlank() }.take(4).forEach { name ->
            val q = "query(\$s:String){Page(perPage:8){characters(search:\$s){name{full} media(type:MANGA,perPage:5){nodes{${MugiDiscovery.NODE}}}}}}"
            val root = MugiDiscovery.post(q, buildJsonObject { put("s", name) }) ?: return@forEach
            root.path("data", "Page", "characters").forEach { ch ->
                val co = ch as? JsonObject ?: return@forEach
                val full = (co["name"] as? JsonObject)?.str("full") ?: return@forEach
                if (BookMatchRules.similarity(full, name) < 0.6 && full.split(' ').none { BookMatchRules.compact(it) == BookMatchRules.compact(name) }) return@forEach
                co.path("media", "nodes").mapNotNull { it as? JsonObject }.forEach { n ->
                    if (n.str("isAdult") == "true") return@forEach
                    hit(MugiDiscovery.card(Section.DETECTIVE, n, null, ""), 3, "Has a character named $full")
                }
            }
        }
        // 2. genres / themes / format / year
        if (c.genres.isNotEmpty() || c.themes.isNotEmpty()) {
            val f = Filters(
                formats = setOfNotNull(c.format), genres = c.genres, themes = c.themes, excludeOwned = false,
                yearFrom = c.yearApprox?.minus(3), yearTo = c.yearApprox?.plus(3),
            )
            explore(context, f).take(30).forEach { hit(it, 1, "Matches " + (c.genres + c.themes).joinToString(", ")) }
        }
        // 3. a description: Wikipedia's search (key-free); titles checked against AniList
        c.description?.takeIf { it.isNotBlank() }?.let { d ->
            // the description itself (measured: whole sentences find the right article twice as often as a keyword list,
            // 22/91 vs 11/91 top-1 in the combined benchmark); article titles are checked against MangaUpdates (fast,
            // strong on titles) then AniList
            val query = d.take(300).trim()
            wikipediaTitles(listOf(query)).take(5).forEach { title ->
                val clean = title.replace(Regex("\\s*\\((manga|manhwa|manhua|novel|light novel|web novel|anime|TV series)\\)", RegexOption.IGNORE_CASE), "")
                val muToAl = runCatching { MugiKnowledge.mangaByTracker(context).second }.getOrDefault(emptyMap())
                val viaMu = runCatching {
                    (MugiCatalogs.mangaUpdates(clean, novel = false).hits + MugiCatalogs.mangaUpdates(clean, novel = true).hits)
                        .firstOrNull { h -> h.names.any { sameTitle(it, clean) } }
                        ?.ids?.get("mu")?.let { BookMatchRules.muNumeric(it) }?.let { muToAl[it] }
                }.getOrNull()
                val found = (viaMu?.let { id -> BookMatchRules.Candidate(id, listOf(clean), null) })
                    ?: MugiCatalogs.anilist(clean, novel = null).hits.firstOrNull { h -> h.id > 0 && h.names.any { sameTitle(it, clean) } }
                    ?: return@forEach
                val n = MugiDiscovery.post("query(\$id:Int){Media(id:\$id){${MugiDiscovery.NODE}}}", buildJsonObject { put("id", found.id) })
                    ?.path1("data", "Media") ?: return@forEach
                hit(MugiDiscovery.card(Section.DETECTIVE, n, null, ""), 2, "Wikipedia article matches your description")
            }
        }
        score.entries.sortedByDescending { it.value }.take(15).mapNotNull { (id, pts) ->
            val ev = why[id].orEmpty()
            cards[id]?.let { Candidate(it.copy(reason = "Possible match · " + ev.joinToString(" · ")), ev, pts) }
        }
    }

    /** Pure (tested): the same title written differently ("Haikyu!!" / "Haikyuu!!"): compact equal, a long one inside the other, or ≥ 0.85 similar. */
    fun sameTitle(a: String, b: String): Boolean {
        val x = BookMatchRules.compact(a).replace("uu", "u").replace("ou", "o")
        val y = BookMatchRules.compact(b).replace("uu", "u").replace("ou", "o")
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || (minOf(x.length, y.length) >= 8 && (x in y || y in x)) || BookMatchRules.similarity(a, b) >= 0.85
    }

    private val stopWords = setOf("a", "an", "the", "where", "who", "which", "that", "with", "about", "and", "or", "of", "in", "on", "to", "for", "his", "her", "their", "is", "are", "was", "story", "book", "i", "remember", "it", "by")

    /** Pure: the content words of a description (Wikipedia's search matches words, not meaning). */
    fun keywords(d: String): List<String> = Regex("[\\p{L}\\p{N}'’-]+").findAll(d.lowercase()).map { it.value }.filter { it.length >= 3 && it !in stopWords }.distinct().take(10).toList()

    private suspend fun wikipediaTitles(words: List<String>): List<String> {
        if (words.isEmpty()) return emptyList()
        val q = java.net.URLEncoder.encode(words.joinToString(" "), "UTF-8")
        val text = MugiCatalogs.paced("en.wikipedia.org", 1_000) {
            Injekt.get<NetworkHelper>().client.newCall(GET("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=5&srsearch=$q")).awaitSuccess().use { it.body.string() }
        } ?: return emptyList()
        return (Json.parseToJsonElement(text) as? JsonObject).path("query", "search").mapNotNull { (it as? JsonObject)?.str("title") }
    }

    // ------------------------------------------------------------------ Expedition 2.0: natural language (pure, tested)

    /** A sentence understood as filters (shown and editable) plus "like X" titles and what wasn't understood. */
    data class Parsed(val filters: Filters, val like: List<String>, val labels: List<String>, val rest: String, val hiddenGems: Boolean = false) {
        val understood: Boolean get() = labels.isNotEmpty() || like.isNotEmpty()
    }

    val GENRES = listOf(
        "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music", "Mystery",
        "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
    )

    /** Words → AniList tag names (themes). Only tags AniList has; nothing else is invented. */
    val TAGS = mapOf(
        "isekai" to "Isekai", "another world" to "Isekai", "reincarnation" to "Reincarnation", "reincarnated" to "Reincarnation",
        "time travel" to "Time Manipulation", "time loop" to "Time Loop", "regression" to "Time Loop", "magic" to "Magic", "school" to "School",
        "martial arts" to "Martial Arts", "revenge" to "Revenge", "villainess" to "Villainess", "dungeon" to "Dungeon",
        "cultivation" to "Cultivation", "survival" to "Survival", "post-apocalyptic" to "Post-Apocalyptic", "apocalypse" to "Post-Apocalyptic",
        "female protagonist" to "Female Protagonist", "female lead" to "Female Protagonist", "male protagonist" to "Male Protagonist",
        "video game" to "Video Games", "game world" to "Video Games", "zombie" to "Zombie", "zombies" to "Zombie", "vampire" to "Vampire",
        "vampires" to "Vampire", "demons" to "Demons", "dragons" to "Dragons", "politics" to "Politics", "military" to "Military",
        "tragedy" to "Tragedy", "cooking" to "Cooking", "detective" to "Detective", "mythology" to "Mythology", "superpowers" to "Super Power",
        "super power" to "Super Power", "royalty" to "Royal Affairs", "kingdom building" to "Kingdom Management", "office" to "Office",
    )
    private val GENRE_WORDS = mapOf("romcom" to listOf("Romance", "Comedy"), "scifi" to listOf("Sci-Fi"), "sci fi" to listOf("Sci-Fi"), "science fiction" to listOf("Sci-Fi"), "funny" to listOf("Comedy"), "scary" to listOf("Horror"))

    fun parse(text: String): Parsed {
        var t = " " + text.lowercase().replace(Regex("[!?.;]"), " ") + " "
        val labels = ArrayList<String>()
        var f = Filters()
        var gems = false
        fun take(r: Regex): MatchResult? = r.find(t)?.also { m -> t = t.replaceRange(m.range, " ") }
        listOf(
            Regex("\\b(light novels?|novels?|\\bln\\b|web ?novels?)\\b") to Format.LIGHT_NOVEL,
            Regex("\\b(manhwa|webtoons?|korean)\\b") to Format.MANHWA,
            Regex("\\b(manhua|chinese)\\b") to Format.MANHUA,
            Regex("\\b(one[- ]?shots?)\\b") to Format.ONE_SHOT,
            Regex("\\b(manga|japanese)\\b") to Format.MANGA,
        ).forEach { (r, fm) -> if (take(r) != null) { f = f.copy(formats = f.formats + fm); labels += fm.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() } } }
        // "like X and Y" / "similar to X" (titles, up to the end or a filter word)
        val like = ArrayList<String>()
        take(Regex("\\b(?:like|similar to)\\s+(.+?)(?=\\s+(?:but|with|that|which|under|over|completed|finished|ongoing|short|long|in the)\\b|\\s+(?:from|after|before|since)\\s+(?:19|20)\\d{2}|$)"))?.let { m ->
            m.groupValues[1].split(Regex("\\s*(?:,|\\band\\b|&)\\s*")).map { it.trim().removePrefix("the ").trim() }.filter { it.length >= 2 }.forEach { like += it }
        }
        take(Regex("\\b(?:under|less than|fewer than|at most)\\s+(\\d{1,4})\\s+chapters?\\b"))?.let { f = f.copy(chaptersMax = it.groupValues[1].toInt()); labels += "≤ ${it.groupValues[1]} chapters" }
        take(Regex("\\b(?:over|more than|at least)\\s+(\\d{1,4})\\s+chapters?\\b"))?.let { f = f.copy(chaptersMin = it.groupValues[1].toInt()); labels += "≥ ${it.groupValues[1]} chapters" }
        if (f.chaptersMax == null && f.chaptersMin == null) {
            if (take(Regex("\\b(short|quick)\\b")) != null) { f = f.copy(chaptersMax = 20); labels += "Short (≤ 20 chapters)" }
            else if (take(Regex("\\b(long|epic)\\b")) != null) { f = f.copy(chaptersMin = 200); labels += "Long (≥ 200 chapters)" }
        }
        if (take(Regex("\\b(completed|finished|complete|ended)\\b")) != null) { f = f.copy(status = "FINISHED"); labels += "Completed" }
        else if (take(Regex("\\b(ongoing|releasing|still going)\\b")) != null) { f = f.copy(status = "RELEASING"); labels += "Ongoing" }
        take(Regex("\\b(?:from|after|since)\\s+((?:19|20)\\d{2})\\b"))?.let { f = f.copy(yearFrom = it.groupValues[1].toInt()); labels += "From ${it.groupValues[1]}" }
        take(Regex("\\bbefore\\s+((?:19|20)\\d{2})\\b"))?.let { f = f.copy(yearTo = it.groupValues[1].toInt()); labels += "Before ${it.groupValues[1]}" }
        take(Regex("\\b((?:19|20)\\d)0s\\b"))?.let { val y = (it.groupValues[1] + "0").toInt(); f = f.copy(yearFrom = y, yearTo = y + 9); labels += "${y}s" }
        if (take(Regex("\\b(with an anime|has an anime|with anime|adapted|anime adaptation)\\b")) != null) { f = f.copy(hasAnime = true); labels += "Has an anime" }
        if (take(Regex("\\b(hidden gems?|underrated|lesser[- ]known)\\b")) != null) { gems = true; labels += "Hidden gems" }
        GENRE_WORDS.forEach { (w, gs) -> if (take(Regex("\\b${Regex.escape(w)}\\b")) != null) gs.forEach { g -> if (g !in f.genres) { f = f.copy(genres = f.genres + g); labels += g } } }
        GENRES.forEach { g -> if (take(Regex("\\b${Regex.escape(g.lowercase())}\\b")) != null && g !in f.genres) { f = f.copy(genres = f.genres + g); labels += g } }
        TAGS.entries.sortedByDescending { it.key.length }.forEach { (w, tag) ->
            if (take(Regex("\\b${Regex.escape(w)}\\b")) != null && tag !in f.themes) { f = f.copy(themes = f.themes + tag); labels += tag }
        }
        val rest = t.split(Regex("\\s+")).filter { it.length > 2 && it !in setOf("stories", "story", "with", "the", "and", "about", "some", "want", "something", "books", "book", "series", "read", "that", "are", "for") }.joinToString(" ")
        return Parsed(f, like, labels, rest, gems)
    }

    /** Pure (tested): the parsed search without one of its chips (the chip's label or "like X"). */
    fun without(p: Parsed, label: String): Parsed {
        if (label.startsWith("like ")) return p.copy(like = p.like - label.removePrefix("like "))
        var f = p.filters
        var gems = p.hiddenGems
        when {
            label in GENRES -> f = f.copy(genres = f.genres - label)
            label in TAGS.values -> f = f.copy(themes = f.themes - label)
            label == "Completed" || label == "Ongoing" -> f = f.copy(status = null)
            label == "Has an anime" -> f = f.copy(hasAnime = false)
            label == "Hidden gems" -> gems = false
            label.startsWith("≤") || label.startsWith("Short") -> f = f.copy(chaptersMax = null)
            label.startsWith("≥") || label.startsWith("Long") -> f = f.copy(chaptersMin = null)
            label.startsWith("From") -> f = f.copy(yearFrom = null)
            label.startsWith("Before") -> f = f.copy(yearTo = null)
            label.endsWith("0s") -> f = f.copy(yearFrom = null, yearTo = null)
            else -> Format.entries.firstOrNull { it.name.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() } == label }?.let { fm -> f = f.copy(formats = f.formats - fm) }
        }
        return p.copy(filters = f, labels = p.labels - label, hiddenGems = gems)
    }

    /** Pure (tested): the stated filters checked on a card we already have (unknown values never pass a limit). */
    fun matchesLocally(c: Card, f: Filters): Boolean {
        val kindOf = mapOf(Format.MANGA to "Manga", Format.MANHWA to "Manhwa", Format.MANHUA to "Manhua", Format.LIGHT_NOVEL to "Light novel", Format.ONE_SHOT to "One-shot")
        if (f.formats.isNotEmpty() && f.formats.none { kindOf[it] == c.kind }) return false
        if (f.status != null && c.status != f.status) return false
        if (!c.genres.containsAll(f.genres)) return false
        if (f.excludeGenres.any { it in c.genres }) return false
        val ch = c.units?.takeIf { it.endsWith(" ch") }?.removeSuffix(" ch")?.toIntOrNull()
        if (f.chaptersMin != null && (ch == null || ch < f.chaptersMin)) return false
        if (f.chaptersMax != null && (ch == null || ch > f.chaptersMax)) return false
        val y = c.dateText?.take(4)?.toIntOrNull()
        if (f.yearFrom != null && (y == null || y < f.yearFrom)) return false
        if (f.yearTo != null && (y == null || y > f.yearTo)) return false
        return true
    }

    // ------------------------------------------------------------------ Story Detective 2.0 (pure parts, tested)

    /** Romanisation / spelling variants of a remembered title ("Tensei" ~ "Tensey", "ou" ~ "o", "wo" ~ "o"). */
    fun variants(q: String): List<String> {
        val base = q.trim()
        if (base.isEmpty()) return emptyList()
        val l = base.lowercase()
        return listOf(base, l.replace("ou", "o").replace("uu", "u"), l.replace(" wo ", " o "), l.replace("ō", "o").replace("ū", "u"), l.replace("-", " "))
            .distinct()
    }

    fun trigrams(s: String): Set<String> {
        val t = "  $s "
        return (0..t.length - 3).map { t.substring(it, it + 3) }.toSet()
    }

    fun jaccard(a: Set<String>, b: Set<String>): Double = if (a.isEmpty() || b.isEmpty()) 0.0 else a.intersect(b).size.toDouble() / a.union(b).size

    enum class Confidence(val label: String) { HIGH("High"), MEDIUM("Medium"), LOW("Low") }

    /**
     * Confidence from the evidence (never "confirmed"): High = an exact title / name match plus another independent kind
     * of evidence; Medium = an exact match, a close title (≥ 0.75), or two kinds of evidence; Low otherwise.
     */
    fun confidence(kinds: Set<String>, exact: Boolean, bestTitle: Double): Confidence = when {
        exact && kinds.size >= 2 -> Confidence.HIGH
        exact || bestTitle >= 0.75 || kinds.size >= 2 -> Confidence.MEDIUM
        else -> Confidence.LOW
    }

    /**
     * Pure (tested): what to ask for when the clues can't identify a work — only genres / themes, or nothing found.
     * Never asks again for something already given.
     */
    fun moreClues(c: Clues, title: String?, found: Int): List<String> {
        val specific = c.characterNames.any { it.isNotBlank() } || !c.description.isNullOrBlank() || !title.isNullOrBlank()
        if (specific && found > 0) return emptyList()
        return buildList {
            if (title.isNullOrBlank()) add("Any part of the title, in any language or spelling?")
            if (c.characterNames.none { it.isNotBlank() }) add("A character's name, even part of it?")
            if (c.description.isNullOrBlank()) add("Something that happens in the story, or how it starts?")
            if (c.yearApprox == null) add("Roughly when did you read it?")
            if (c.format == null) add("Was it a manga, a manhwa, a manhua or a novel?")
        }
    }

    /** Follow-up questions when the top candidates disagree on format, era or anime. */
    fun followUps(top: List<Card>): List<String> {
        if (top.size < 2) return emptyList()
        val out = ArrayList<String>()
        if (top.map { it.kind }.distinct().size > 1) out += "Was it a manga, a manhwa, a manhua or a novel?"
        val years = top.mapNotNull { it.dateText?.take(4)?.toIntOrNull() }
        if (years.isNotEmpty() && years.max() - years.min() >= 8) out += "Roughly when did you read it (which years)?"
        if (top.any { it.isAnime } != top.all { it.isAnime }) out += "Did it have an anime?"
        return out
    }

    data class Candidate2(val card: Card, val evidence: List<String>, val confidence: Confidence, val points: Int)

    /**
     * Story Detective 2.0: one ranked list from the Knowledge Base titles (fuzzy, multilingual), AniList (characters,
     * tags, genres), your installed sources (title search, a few sources) and — only with your own key — a web search
     * (Tavily / Exa). Wikipedia keyword search stays as a free fallback for descriptions.
     */
    suspend fun detective2(context: Context, c: Clues, title: String? = null): List<Candidate2> = withContext(Dispatchers.IO) {
        val base = detective(context, c)
        val cards = LinkedHashMap<Int, Card>()
        val ev = HashMap<Int, MutableList<String>>()
        val kinds = HashMap<Int, MutableSet<String>>()
        val pts = HashMap<Int, Int>()
        val exact = HashMap<Int, Boolean>()
        val bestTitle = HashMap<Int, Double>()
        fun hit(card: Card, kind: String, reason: String, p: Int) {
            if (card.aniListId <= 0) return
            cards.putIfAbsent(card.aniListId, card)
            ev.getOrPut(card.aniListId) { ArrayList() }.let { if (reason !in it) it += reason }
            kinds.getOrPut(card.aniListId) { HashSet() } += kind
            pts[card.aniListId] = (pts[card.aniListId] ?: 0) + p
        }
        base.forEach { b -> b.evidence.forEach { e -> hit(b.card, if (e.startsWith("Has a character")) "character" else if (e.startsWith("Wikipedia")) "wikipedia" else "tags", e, if (e.startsWith("Has a character")) 3 else 1) } }
        base.filter { b -> b.evidence.any { it.startsWith("Has a character") } }.forEach { b ->
            if (c.characterNames.any { n -> b.evidence.any { e -> e.equals("Has a character named $n", true) } }) exact[b.card.aniListId] = true
        }
        // remembered title: the Knowledge Base, fuzzy (offline)
        title?.takeIf { it.isNotBlank() }?.let { t ->
            MugiKnowledge.fuzzyTitles(context, t).filter { it.first.id > 0 }.forEach { (cand, sc) ->
                val n = post("query(\$id:Int){Media(id:\$id){${MugiDiscovery.NODE}}}", buildJsonObject { put("id", cand.id) })?.path1("data", "Media") ?: return@forEach
                val card = MugiDiscovery.card(Section.DETECTIVE, n, null, "")
                if (n.str("isAdult") == "true") return@forEach
                hit(card, "title", if (sc >= 0.95) "Title matches (Knowledge Base)" else "Title close to “$t” (${(sc * 100).toInt()}%)", if (sc >= 0.95) 4 else 2)
                bestTitle[cand.id] = maxOf(bestTitle[cand.id] ?: 0.0, sc)
                if (sc >= 0.95) exact[cand.id] = true
            }
        }
        // MangaUpdates title search: its alternate names (other languages, old titles) find works the other catalogs
        // list under another name; mapped to AniList by the KB's MangaUpdates ids, else by an exact AniList title
        title?.takeIf { it.isNotBlank() }?.let { t ->
            val muToAl = runCatching { MugiKnowledge.mangaByTracker(context).second }.getOrDefault(emptyMap())
            val hits = (MugiCatalogs.mangaUpdates(t, novel = false).hits + MugiCatalogs.mangaUpdates(t, novel = true).hits).distinctBy { it.ids["mu"] }
            hits.take(6).forEach { h ->
                val (name, sc) = h.names.map { it to BookMatchRules.similarity(it, t) }.maxByOrNull { it.second } ?: return@forEach
                if (sc < 0.7) return@forEach
                val al = h.ids["mu"]?.let { BookMatchRules.muNumeric(it) }?.let { muToAl[it] }
                    ?: MugiCatalogs.anilist(h.names.first(), novel = h.kind == "NOVEL").hits
                        .firstOrNull { x -> x.id > 0 && x.names.any { BookMatchRules.similarity(it, h.names.first()) >= 0.92 } }?.id
                    ?: return@forEach
                val n = post("query(\$id:Int){Media(id:\$id){${MugiDiscovery.NODE}}}", buildJsonObject { put("id", al) })?.path1("data", "Media") ?: return@forEach
                if (n.str("isAdult") == "true") return@forEach
                hit(
                    MugiDiscovery.card(Section.DETECTIVE, n, null, ""), "mangaupdates",
                    if (sc >= 0.95) "Title matches on MangaUpdates (“$name”)" else "Title close on MangaUpdates (“$name”, ${(sc * 100).toInt()}%)",
                    if (sc >= 0.95) 3 else 2,
                )
                bestTitle[al] = maxOf(bestTitle[al] ?: 0.0, sc)
                if (sc >= 0.95) exact[al] = true
            }
        }
        // your own web search key (optional)
        val webText = (title ?: c.description)?.takeIf { it.isNotBlank() }
        if (webText != null) MugiSearchKeys.search(context, webText + " manga OR manhwa OR novel").take(5).forEach { (provider, found) ->
            val clean = found.replace(Regex("\\s*[|–—-]\\s*(Wikipedia|MyAnimeList|AniList|Novel Updates|MangaUpdates|Fandom|Reddit).*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*\\((manga|manhwa|manhua|novel|light novel|web novel|anime)\\)", RegexOption.IGNORE_CASE), "").trim()
            if (clean.length < 2) return@forEach
            val h = MugiCatalogs.anilist(clean, novel = null).hits.firstOrNull { x -> x.id > 0 && x.names.any { BookMatchRules.similarity(it, clean) >= 0.9 } } ?: return@forEach
            val n = post("query(\$id:Int){Media(id:\$id){${MugiDiscovery.NODE}}}", buildJsonObject { put("id", h.id) })?.path1("data", "Media") ?: return@forEach
            hit(MugiDiscovery.card(Section.DETECTIVE, n, null, ""), "web", "Web search ($provider) points to it", 2)
        }
        // genres / themes alone only support other evidence: a list of popular works in a genre is not an answer
        cards.values.filter { card -> kinds[card.aniListId].orEmpty().any { it != "tags" } }.map { card ->
            val id = card.aniListId
            val conf = confidence(kinds[id].orEmpty(), exact[id] == true, bestTitle[id] ?: 0.0)
            Candidate2(card.copy(reason = "Possible match · ${conf.label} confidence"), ev[id].orEmpty(), conf, pts[id] ?: 0)
        }.sortedWith(compareBy({ it.confidence.ordinal }, { -it.points })).take(15)
    }

    private suspend fun post(q: String, v: JsonObject): JsonObject? = MugiDiscovery.post(q, v)

    // json helpers
    private fun JsonObject?.path(vararg p: String): List<JsonElement> {
        var o: JsonElement? = this
        for (k in p) o = (o as? JsonObject)?.get(k)
        return (o as? JsonArray).orEmpty()
    }
    private fun JsonObject?.path1(vararg p: String): JsonObject? {
        var o: JsonElement? = this
        for (k in p) o = (o as? JsonObject)?.get(k)
        return o as? JsonObject
    }
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toIntOrNull()
}
