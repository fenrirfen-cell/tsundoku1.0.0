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
            wikipediaTitles(keywords(d) + listOfNotNull(c.format?.name?.lowercase()?.replace('_', ' '))).take(5).forEach { title ->
                val clean = title.replace(Regex("\\s*\\((manga|manhwa|manhua|novel|light novel|web novel|anime|TV series)\\)", RegexOption.IGNORE_CASE), "")
                val found = MugiCatalogs.anilist(clean, novel = null).hits.firstOrNull { h -> h.id > 0 && h.names.any { BookMatchRules.similarity(it, clean) >= 0.9 } }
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
