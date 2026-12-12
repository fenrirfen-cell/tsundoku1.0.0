package eu.kanade.presentation.more

import android.content.Context
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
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
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/**
 * Reading Atlas Discovery (data only; the cards are Claude 1's): what's worth reading or watching next, from the
 * books in your regular Library.
 *
 * - [Discovery.adaptations]: anime made from your books (posters, format, release status; Watch when released,
 *   Follow when announced). Only exact catalog links.
 * - [Discovery.missing]: sequels, prequels, side stories, spin-offs and alternative versions you don't have. Language
 *   versions and equivalent editions (colored / digital / official re-releases) of books you own are left out;
 *   remakes, adaptations and alternative storylines stay.
 * - [Discovery.recommended]: AniList's community recommendations for your books, combined over your whole Library,
 *   each with its reason ("Recommended with A and B").
 * - [Discovery.creators]: other works by the writers of several of your books.
 * - Every card is sorted with what your installed sources can open first ([MugiSourceFind] answers already on the
 *   phone), then by score. Books with nothing related make no franchise card; they still shape recommendations.
 *
 * Sent: AniList ids of your regular-Library books (no titles, no progress, never Secret Library); refreshed at most
 * once a day; kept on the phone (files/mugi_discovery.json).
 */
object MugiDiscovery {

    enum class Section { ADAPTATION, MISSING, RECOMMENDED, CREATOR, EXPEDITION, DETECTIVE }

    @Serializable
    data class Card(
        val section: Section,
        val aniListId: Int,
        val malId: Int? = null,
        val title: String,
        val cover: String? = null,
        val banner: String? = null,
        /** AniList's format: TV, MOVIE, OVA, ONA, SPECIAL, MANGA, NOVEL, ONE_SHOT … */
        val format: String? = null,
        /** "Anime", "Manga", "Manhwa", "Manhua", "Light novel", "One-shot" */
        val kind: String,
        /** AniList status: FINISHED, RELEASING, NOT_YET_RELEASED, HIATUS, CANCELLED */
        val status: String? = null,
        /** As stated: "2027", "2027-03", "2027-03-14" */
        val dateText: String? = null,
        val units: String? = null,
        /** How it relates: "Adaptation", "Sequel", "Side story", "Alternative version" … or null for recommendations */
        val relation: String? = null,
        /** Why it's here, ready to show: "Adapts Solo Leveling", "Recommended with Berserk and Vagabond" */
        val reason: String,
        /** The books of yours behind it (manga ids, regular Library) */
        val because: List<Long> = emptyList(),
        val score: Double = 0.0,
        val genres: List<String> = emptyList(),
        val isAnime: Boolean = false,
        /** AniList popularity (members); null when not stated. Used only to give lesser-known works a fair place. */
        val popularity: Int? = null,
    ) {
        val ref: String get() = "al:$aniListId"
        /** Released anime: Watch / Open. Announced: Follow / Remind. */
        val canWatch: Boolean get() = isAnime && (status == "FINISHED" || status == "RELEASING")
        val canFollow: Boolean get() = status == "NOT_YET_RELEASED"
    }

    @Serializable
    data class Discovery(
        val adaptations: List<Card> = emptyList(),
        val missing: List<Card> = emptyList(),
        val recommended: List<Card> = emptyList(),
        val creators: List<Card> = emptyList(),
        val at: Long = 0,
        val books: Int = 0,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private const val DAY = 86_400_000L
    /** Per profile (it is derived from your books); the owner keeps the original file name. */
    private fun file(context: Context): File {
        val p = runCatching { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(context) }.getOrDefault(eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID)
        return File(context.filesDir, if (p == eu.kanade.tachiyomi.mugi.MugiProfileStore.OWNER_ID) "mugi_discovery.json" else "mugi_discovery_p_$p.json")
    }

    /** The saved Discovery (instant; may be a day old), or null. */
    fun cached(context: Context): Discovery? =
        runCatching { json.decodeFromString(Discovery.serializer(), file(context).readText()) }.getOrNull()

    // ------------------------------------------------------------------ pure rules (tested)

    private val editionWords = setOf(
        "colored", "coloured", "color", "colour", "full", "digital", "official", "edition", "remastered", "deluxe",
        "omnibus", "collector", "collectors", "perfect", "kanzenban", "fullcolor", "webtoon", "version",
    )

    /**
     * True when [title] is just another edition or language version of a book you own: the same name once edition
     * words are dropped ("Berserk (Official Colored)" for "Berserk"). Remakes with a year, sequels with a number and
     * other storylines are not editions.
     */
    fun sameWorkEdition(title: String, owned: Collection<String>): Boolean {
        if (BookMatchRules.versionMarks(title).any { it.all(Char::isDigit) }) return false
        fun core(s: String) = BookMatchRules.normalize(s).split(' ').filter { it.isNotBlank() && it !in editionWords }.joinToString("")
        val c = core(title)
        if (c.length < 2) return false
        return owned.any { o -> core(o) == c && BookMatchRules.versionMarks(o).none { it.all(Char::isDigit) } }
    }

    /** "Recommended with A", "Recommended with A and B", "Recommended with A, B and 3 more" */
    /** Pure (tested): fewer than 5,000 AniList members counts as lesser-known (not stated = not claimed). */
    fun isLesserKnown(popularity: Int?): Boolean = popularity != null && popularity < 5_000

    /** Pure (tested): a modest lift so a lesser-known work with the same support isn't always below a famous one. */
    fun lesserKnownBoost(popularity: Int?): Double = if (isLesserKnown(popularity)) 1.3 else 1.0

    fun reasonFrom(books: List<String>): String = when (books.size) {
        0 -> "Recommended for you"
        1 -> "Recommended with ${books[0]}"
        2 -> "Recommended with ${books[0]} and ${books[1]}"
        else -> "Recommended with ${books[0]}, ${books[1]} and ${books.size - 2} more"
    }

    /** Orders cards: what your sources can open first, then score. Unknown (not checked) sits in between. */
    fun byAvailability(cards: List<Card>, state: (Card) -> MugiSourceFind.State?): List<Card> = cards.sortedWith(
        compareBy<Card> {
            when (state(it)) {
                MugiSourceFind.State.IN_LIBRARY, MugiSourceFind.State.FOUND -> 0
                MugiSourceFind.State.POSSIBLE -> 1
                null, MugiSourceFind.State.NOT_CHECKED, MugiSourceFind.State.UNAVAILABLE, MugiSourceFind.State.COMING_SOON -> 2
                MugiSourceFind.State.NOT_FOUND -> 3
            }
        }.thenByDescending { it.score },
    )

    // ------------------------------------------------------------------ build

    private val relationNames = mapOf(
        "SEQUEL" to "Sequel", "PREQUEL" to "Prequel", "SIDE_STORY" to "Side story", "SPIN_OFF" to "Spin-off",
        "ALTERNATIVE" to "Alternative version", "PARENT" to "Main story",
    )

    /**
     * Builds Discovery (background). Reuses the saved copy when it's less than a day old unless [force].
     * Returns null when nothing in your Library is identified yet.
     */
    /**
     * [onPartial]: called after each AniList batch with what's known so far (cold start shows the first sections after
     * the first request instead of after all of them). The final result is returned and saved as before.
     */
    suspend fun refresh(context: Context, force: Boolean = false, onPartial: (suspend (Discovery) -> Unit)? = null): Discovery? = withContext(Dispatchers.IO) {
        cached(context)?.takeIf { !force && System.currentTimeMillis() - it.at < DAY }?.let { return@withContext it }
        // regular Library only (MugiBookIdentity never returns Secret Library books)
        val matches = MugiBookIdentity.matches(context)
        val mine = matches.filter { it.usable && (it.aniListId ?: 0) > 0 }.associateBy { it.aniListId!! }
        if (mine.isEmpty()) return@withContext null
        val ownedIds = matches.mapNotNull { it.aniListId }.toSet()
        val ownedTitles = matches.map { it.title } + mine.keys.mapNotNull { MugiKnowledge.titleWork(context, it)?.names }.flatten()
        val data = HashMap<Int, JsonObject>()
        // everything Discovery shows, from the AniList answers so far (creators: one extra request, final pass only)
        suspend fun build(withCreators: Boolean): Discovery {
            val adaptations = LinkedHashMap<Int, Card>()
            val missing = LinkedHashMap<Int, Card>()
            val recScore = HashMap<Int, Double>()
            val recBooks = HashMap<Int, MutableList<String>>()
            val recNode = HashMap<Int, JsonObject>()
            val writers = HashMap<Int, MutableList<Int>>() // staff id -> your books
            val writerName = HashMap<Int, String>()

            data.forEach { (al, m) ->
                val book = mine[al] ?: return@forEach
                m.arr("relations", "edges").forEach rel@{ e ->
                    val eo = e as? JsonObject ?: return@rel
                    val type = eo.str("relationType") ?: return@rel
                    val n = eo["node"] as? JsonObject ?: return@rel
                    val id = n.int("id") ?: return@rel
                    if (n.bool("isAdult") == true || id in ownedIds) return@rel
                    val anime = n.str("type") == "ANIME"
                    if (anime) {
                        if (type != "ADAPTATION" && type != "ALTERNATIVE" && type != "SPIN_OFF" && type != "SIDE_STORY") return@rel
                        val prev = adaptations[id]
                        adaptations[id] = (prev ?: card(Section.ADAPTATION, n, if (type == "ADAPTATION") "Adaptation" else relationNames[type], "Adapts ${book.title}"))
                            .let { it.copy(because = (it.because + book.mangaId).distinct(), score = it.score + 1) }
                    } else {
                        val rel = relationNames[type] ?: return@rel
                        val c = card(Section.MISSING, n, rel, "$rel of ${book.title}")
                        if (sameWorkEdition(c.title, ownedTitles)) return@rel // another edition / language version of a book you own
                        val prev = missing[id]
                        missing[id] = (prev ?: c).let { it.copy(because = (it.because + book.mangaId).distinct(), score = it.score + relScore(type)) }
                    }
                }
                m.arr("recommendations", "nodes").forEach rec@{ r ->
                    val ro = r as? JsonObject ?: return@rec
                    val rating = ro.int("rating") ?: 0
                    if (rating <= 0) return@rec
                    val n = ro["mediaRecommendation"] as? JsonObject ?: return@rec
                    val id = n.int("id") ?: return@rec
                    if (id in ownedIds || n.bool("isAdult") == true) return@rec
                    recScore[id] = (recScore[id] ?: 0.0) + kotlin.math.ln(1.0 + rating)
                    recBooks.getOrPut(id) { ArrayList() } += book.title
                    recNode[id] = n
                }
                m.arr("staff", "edges").forEach st@{ s ->
                    val so = s as? JsonObject ?: return@st
                    val role = so.str("role")?.lowercase() ?: return@st
                    if ("story" !in role && "original" !in role) return@st
                    val n = so["node"] as? JsonObject ?: return@st
                    val sid = n.int("id") ?: return@st
                    writers.getOrPut(sid) { ArrayList() }.let { if (al !in it) it += al }
                    (n["name"] as? JsonObject)?.str("full")?.let { writerName[sid] = it }
                }
            }
            val recommended = recScore.entries.mapNotNull { (id, sc) ->
                val n = recNode[id] ?: return@mapNotNull null
                val c = card(Section.RECOMMENDED, n, null, reasonFrom(recBooks[id].orEmpty().distinct()))
                c.copy(score = sc * lesserKnownBoost(c.popularity), reason = c.reason + if (isLesserKnown(c.popularity)) " · lesser-known" else "")
            }
                // reading recommendations only: anime are adaptations and live in "From page to screen"
                .filter { !it.isAnime && !sameWorkEdition(it.title, ownedTitles) && it.aniListId !in missing }
                .sortedByDescending { it.score }.take(40)

            // writers of at least two of your books (or of your only books), their other works
            val favourite = writers.filter { it.value.size >= 2 }.keys.ifEmpty { writers.keys.take(5) }.take(8)
            val creators = if (!withCreators || favourite.isEmpty()) emptyList() else runCatching { fetchStaff(favourite.toList()) }.getOrDefault(emptyMap())
                .flatMap { (sid, works) ->
                    val name = writerName[sid] ?: return@flatMap emptyList()
                    val yours = writers[sid].orEmpty().mapNotNull { mine[it]?.title }
                    works.mapNotNull { n ->
                        val id = n.int("id") ?: return@mapNotNull null
                        if (id in ownedIds || n.bool("isAdult") == true) return@mapNotNull null
                        card(Section.CREATOR, n, null, "By $name, who wrote ${yours.first()}").copy(score = yours.size.toDouble())
                    }
                }.filter { !sameWorkEdition(it.title, ownedTitles) }.distinctBy { it.aniListId }.take(30)

            return Discovery(
                adaptations = adaptations.values.sortedWith(compareBy<Card>({ if (it.format == "TV" || it.format == "MOVIE") 0 else 1 }, { -it.score })),
                missing = missing.values.sortedByDescending { it.score },
                recommended = recommended,
                creators = creators,
                at = System.currentTimeMillis(),
                books = mine.size,
            )
        }

        val batches = mine.keys.chunked(25)
        batches.forEachIndexed { i, batch ->
            data += runCatching { fetch(batch) }.getOrDefault(emptyMap())
            if (onPartial != null && data.isNotEmpty() && i < batches.lastIndex) runCatching { onPartial(build(withCreators = false)) }
        }
        if (data.isEmpty()) return@withContext cached(context)
        val result = build(withCreators = true)

        runCatching { file(context).writeText(json.encodeToString(Discovery.serializer(), result)) }
        result
    }

    /** For an anime card: can your Cinema add-ons play it (null outside MugiVerse / not an anime). */
    fun watchAccess(c: Card): String? = if (!c.isAnime) null else eu.kanade.tachiyomi.EmbeddedHost.watchAccess?.invoke(
        listOfNotNull("al" to c.aniListId.toString(), c.malId?.let { "mal" to it.toString() }).toMap(), c.format == "MOVIE",
    )

    /** Discovery with what your sources can open first (answers already on the phone; no new searches). */
    fun ordered(context: Context, d: Discovery): Discovery {
        val fp = MugiSourceFind.fingerprint()
        val state: (Card) -> MugiSourceFind.State? = { c ->
            if (c.isAnime) null else MugiSourceFind.cached(context, MugiSourceFind.Work(key = c.ref, title = c.title), fp)?.state
        }
        return d.copy(missing = byAvailability(d.missing, state), recommended = byAvailability(d.recommended, state), creators = byAvailability(d.creators, state))
    }

    /**
     * Background source check (3 sources × 2 titles each, one at a time) for the first [limit] book cards without a
     * saved answer, so Discovery can put what you can open first. Not in incognito; stops while you read or search.
     */
    suspend fun prefetchAvailability(context: Context, d: Discovery, limit: Int = 12) {
        val fp = MugiSourceFind.fingerprint()
        val cards = (d.missing.take(6) + d.recommended.take(8) + d.creators.take(4)).filter { !it.isAnime }.distinctBy { it.aniListId }
        var done = 0
        for (c in cards) {
            if (done >= limit) break
            val work = sourceWork(context, c.title, c.aniListId, c.ref, c.kind == "Light novel", c.status)
            if (MugiSourceFind.cached(context, work, fp) != null) continue
            if (eu.kanade.presentation.library.components.MugiSourceHealth.busy()) break
            MugiSourceFind.check(context, work, deep = false)
            done++
        }
    }

    private fun relScore(type: String) = when (type) { "SEQUEL", "PREQUEL" -> 3.0; "PARENT" -> 2.5; "SIDE_STORY" -> 1.5; else -> 1.0 }

    internal fun card(section: Section, n: JsonObject, relation: String?, reason: String): Card {
        val t = n["title"] as? JsonObject
        val anime = n.str("type") == "ANIME"
        val format = n.str("format")
        val country = n.str("countryOfOrigin")
        val kind = when {
            anime -> "Anime"
            format == "NOVEL" -> "Light novel"
            format == "ONE_SHOT" -> "One-shot"
            country == "KR" -> "Manhwa"
            country == "CN" || country == "TW" -> "Manhua"
            else -> "Manga"
        }
        val sd = n["startDate"] as? JsonObject
        val date = sd?.int("year")?.let { y ->
            listOfNotNull(y.toString(), sd.int("month")?.let { "%02d".format(it) }, sd.int("day")?.let { "%02d".format(it) }).joinToString("-")
        }
        val units = when {
            anime && n.int("episodes") != null -> "${n.int("episodes")} ep"
            !anime && n.int("chapters") != null -> "${n.int("chapters")} ch"
            !anime && n.int("volumes") != null -> "${n.int("volumes")} vol"
            else -> null
        }
        return Card(
            section = section, aniListId = n.int("id") ?: 0, malId = n.int("idMal"),
            title = t?.str("english") ?: t?.str("romaji") ?: t?.str("native") ?: "Untitled",
            cover = (n["coverImage"] as? JsonObject)?.str("large") ?: (n["coverImage"] as? JsonObject)?.str("medium"),
            banner = n.str("bannerImage"), format = format, kind = kind, status = n.str("status"), dateText = date,
            units = units, relation = relation, reason = reason, isAnime = anime, popularity = n.int("popularity"),
            genres = (n["genres"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty(),
        )
    }

    internal const val NODE = "id idMal type format status episodes chapters volumes isAdult countryOfOrigin genres bannerImage popularity " +
        "title{romaji english native} coverImage{large medium} startDate{year month day}"

    internal suspend fun post(query: String, variables: JsonObject): JsonObject? = MugiCatalogs.paced("graphql.anilist.co", 2_100) {
        val body = buildJsonObject { put("query", query); put("variables", variables) }.toString().toRequestBody("application/json".toMediaType())
        Injekt.get<NetworkHelper>().client.newCall(POST("https://graphql.anilist.co", body = body)).awaitSuccess().use {
            Json.parseToJsonElement(it.body.string()) as? JsonObject
        }
    }

    private suspend fun fetch(ids: List<Int>): Map<Int, JsonObject> {
        val ok = ids.filter { it > 0 }
        if (ok.isEmpty()) return emptyMap()
        val q = "query(\$ids:[Int]){Page(perPage:50){media(id_in:\$ids,type:MANGA){id " +
            "relations{edges{relationType node{$NODE}}} " +
            "recommendations(sort:RATING_DESC,perPage:8){nodes{rating mediaRecommendation{$NODE}}} " +
            "staff(perPage:6){edges{role node{id name{full}}}}}}}"
        val root = post(q, buildJsonObject { putJsonArray("ids") { ok.forEach { add(it) } } }) ?: return emptyMap()
        return root.obj("data", "Page").arr("media").mapNotNull { m -> (m as? JsonObject)?.let { o -> o.int("id")?.let { it to o } } }.toMap()
    }

    private suspend fun fetchStaff(ids: List<Int>): Map<Int, List<JsonObject>> {
        val q = "query(\$ids:[Int]){Page(perPage:20){staff(id_in:\$ids){id staffMedia(type:MANGA,sort:POPULARITY_DESC,perPage:8){nodes{$NODE}}}}}"
        val root = post(q, buildJsonObject { putJsonArray("ids") { ids.forEach { add(it) } } }) ?: return emptyMap()
        return root.obj("data", "Page").arr("staff").mapNotNull { s ->
            val so = s as? JsonObject ?: return@mapNotNull null
            val id = so.int("id") ?: return@mapNotNull null
            id to so.arr("staffMedia", "nodes").mapNotNull { it as? JsonObject }
        }.toMap()
    }

    // ------------------------------------------------------------------ json helpers

    private fun JsonObject?.obj(vararg path: String): JsonObject? {
        var o: JsonElement? = this
        for (p in path) o = (o as? JsonObject)?.get(p)
        return o as? JsonObject
    }
    private fun JsonObject?.arr(vararg path: String): List<JsonElement> {
        var o: JsonElement? = this
        for (p in path) o = (o as? JsonObject)?.get(p)
        return (o as? JsonArray).orEmpty()
    }
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toIntOrNull()
    private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toBooleanStrictOrNull()
}
