package eu.kanade.tachiyomi.ui.browse.frontpage

import android.content.Context
import eu.kanade.presentation.more.MugiBookIdentity
import eu.kanade.presentation.more.MugiCatalogs
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Another book of the same story, or one that readers of this book like. */
internal data class MugiStoryBook(val book: MugiAniListBook, val place: String, val name: String)

/** One anime of a book: its seasons in order. A second telling of the same book is another one. */
internal data class MugiStoryAnime(val title: String, val parts: List<EmbeddedHost.AnimePart>, val airing: Boolean)

/** Everything one question to AniList says about a book. */
internal data class MugiStoryFacts(
    val id: Int, val title: String, val score: Int?, val status: String?, val author: String?, val cover: String?, val tags: List<String>,
    val before: List<MugiStoryBook>, val after: List<MugiStoryBook>, val like: List<MugiStoryBook>, val anime: List<MugiStoryAnime>,
) {
    val story: Int get() = before.size + after.size
}

/**
 * The whole story a book belongs to, what its readers also like, and its anime (owner-approved picture, Jan 1). One
 * question for a book, kept two weeks; only a book that is surely this one counts.
 */
internal object MugiStoryLink {
    private const val BOOK = "id idMal format countryOfOrigin status isAdult popularity title{romaji english native} synonyms averageScore genres chapters volumes coverImage{large medium}"
    private const val NEAR = "relations{edges{relationType node{id idMal type format status isAdult episodes averageScore countryOfOrigin popularity title{romaji english native} synonyms genres chapters volumes " +
        "startDate{year month day} nextAiringEpisode{episode} coverImage{large medium} relations{edges{relationType node{id}}}}}}"
    private const val LIKE = "recommendations(perPage:12,sort:RATING_DESC){nodes{mediaRecommendation{$BOOK}}}"
    private const val STAFF = "staff(perPage:3){edges{role node{name{full}}}}"

    private val memory = object : LinkedHashMap<String, MugiStoryFacts?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MugiStoryFacts?>?) = size > 60
    }

    fun known(title: String, novel: Boolean): MugiStoryFacts? = synchronized(memory) { memory[key(title, novel)] }
    private fun key(title: String, novel: Boolean) = (if (novel) "n|" else "m|") + MugiRowPlan.same(title)

    /** For a book's page: the id you or a tracker gave it goes before its name. */
    suspend fun of(context: Context, book: Manga): MugiStoryFacts? {
        known(book.title, book.isNovel)?.let { return it }
        val id = if (!book.favorite) null else withContext(Dispatchers.IO) {
            runCatching { MugiBookIdentity.matches(context).firstOrNull { it.mangaId == book.id && it.usable }?.aniListId }.getOrNull()
        }
        return about(book.title, book.isNovel, id)
    }

    suspend fun about(title: String, novel: Boolean, id: Int? = null): MugiStoryFacts? {
        val k = key(title, novel)
        synchronized(memory) { if (k in memory) return memory[k] }
        val format = if (novel) "format_in:[NOVEL]" else "format_not_in:[NOVEL]"
        val query = if (id != null) "query(\$id:Int){a:Page(perPage:1){media(id:\$id,type:MANGA){$BOOK $STAFF $NEAR $LIKE}}}"
        else "query(\$s:String){a:Page(perPage:4){media(search:\$s,type:MANGA,isAdult:false,$format){$BOOK $STAFF $NEAR $LIKE}}}"
        val body = buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { if (id != null) put("id", id) else put("s", title) })
        }.toString()
        val text = withContext(Dispatchers.IO) {
            quiet {
                MugiCatalogs.cached("story|$body", 14) {
                    MugiCatalogs.paced("anilist", 2_400) {
                        Injekt.get<NetworkHelper>().client.newCall(POST("https://graphql.anilist.co", body = body.toRequestBody("application/json".toMediaType())))
                            .awaitSuccess().use { it.body.string() }
                    }
                }.first
            }
        } ?: return null
        val facts = quiet { read(text, title.takeIf { id == null }, novel) }
        synchronized(memory) { memory[k] = facts }
        return facts
    }

    private suspend fun <T> quiet(run: suspend () -> T?): T? = try {
        run()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private val Places = mapOf(
        "PREQUEL" to "Prequel", "PARENT" to "Original", "SEQUEL" to "Next", "SIDE_STORY" to "Side story", "SPIN_OFF" to "Spin-off", "ALTERNATIVE" to "Other version",
        "ADAPTATION" to "Novel", "SOURCE" to "Novel",
    )
    private val First = setOf("PREQUEL", "PARENT")
    private val Order = listOf("PREQUEL", "PARENT", "SEQUEL", "SPIN_OFF", "SIDE_STORY", "SOURCE", "ADAPTATION", "ALTERNATIVE")

    /** Pure (tested). [want]: the name it must have; null when it was asked by its id. */
    internal fun read(text: String, want: String?, novel: Boolean): MugiStoryFacts? {
        val all = Json.parseToJsonElement(text).at("data").at("a").at("media").all()
        val same = want?.let(MugiRowPlan::same)
        val m = (if (same == null) all else all.filter { b -> names(b).any { MugiRowPlan.same(it) == same } })
            .maxByOrNull { it.at("popularity").word()?.toIntOrNull() ?: 0 } ?: return null
        val adult = m.at("isAdult").word() == "true"
        val edges = m.at("relations").at("edges").all().map { it.at("relationType").word().orEmpty() to it.at("node") }
        val own = name(m)
        val books = edges.filter { (how, n) -> how in Places && n.at("type").word() == "MANGA" && (adult || n.at("isAdult").word() != "true") }
            .mapNotNull { (how, n) ->
                val b = book(n) ?: return@mapNotNull null
                val place = if (how in setOf("ADAPTATION", "SOURCE", "ALTERNATIVE") && b.novel != novel) (if (b.novel) "Novel" else "Manga") else if (how == "SOURCE" || how == "ADAPTATION") "Other version" else Places.getValue(how)
                how to MugiStoryBook(b, place, short(b.title, own))
            }.distinctBy { it.second.book.id }.sortedBy { Order.indexOf(it.first) }
        val like = m.at("recommendations").at("nodes").all().mapNotNull { r -> r.at("mediaRecommendation") }
            .filter { it !is JsonNull && (adult || it.at("isAdult").word() != "true") }.mapNotNull { n -> book(n)?.let { MugiStoryBook(it, it.score?.let { s -> "★ $s%" }.orEmpty(), it.title) } }
            .filter { l -> books.none { it.second.book.id == l.book.id } }
        val staff = m.at("staff").at("edges").all()
        return MugiStoryFacts(
            id = m.at("id").word()?.toIntOrNull() ?: return null, title = own, score = m.at("averageScore").word()?.toIntOrNull(), status = MugiBookFacts.status(m.at("status").word()),
            author = (staff.firstOrNull { it.at("role").word().orEmpty().contains("story", true) } ?: staff.firstOrNull()).at("node").at("name").at("full").word(),
            cover = m.at("coverImage").at("large").word(), tags = m.at("genres").all().mapNotNull { it.word() },
            before = books.filter { it.first in First }.map { it.second }, after = books.filter { it.first !in First }.map { it.second }, like = like,
            anime = anime(edges.filter { (how, n) -> how == "ADAPTATION" && n.at("type").word() == "ANIME" }.map { it.second!! }),
        )
    }

    /** Seasons that follow each other are one anime; specials, movies and clips aren't seasons. */
    private fun anime(all: List<JsonElement>): List<MugiStoryAnime> {
        val seasons = all.filter { a -> a.at("format").word() in setOf("TV", "TV_SHORT", "ONA") && a.at("status").word() != "NOT_YET_RELEASED" && a.at("status").word() != "CANCELLED" }
            .filter { (it.at("episodes").word()?.toIntOrNull() ?: 99) >= 3 }
            .sortedBy { a -> a.at("startDate").let { d -> (d.at("year").word()?.toIntOrNull() ?: 9999) * 10_000 + (d.at("month").word()?.toIntOrNull() ?: 12) * 100 + (d.at("day").word()?.toIntOrNull() ?: 31) } }
        val ids = seasons.mapNotNull { it.at("id").word()?.toIntOrNull() }
        val group = HashMap<Int, Int>()
        fun root(i: Int): Int = group[i]?.let { if (it == i) i else root(it) } ?: i
        seasons.forEach { a ->
            val me = a.at("id").word()?.toIntOrNull() ?: return@forEach
            group.getOrPut(me) { me }
            a.at("relations").at("edges").all().filter { it.at("relationType").word() in setOf("PREQUEL", "SEQUEL") }
                .mapNotNull { it.at("node").at("id").word()?.toIntOrNull() }.filter { it in ids }.forEach { group[root(it)] = root(me) }
        }
        return seasons.groupBy { a -> a.at("id").word()?.toIntOrNull()?.let(::root) }.values.map { list ->
            MugiStoryAnime(
                name(list.first()),
                list.map { a ->
                    val airing = a.at("status").word() == "RELEASING"
                    EmbeddedHost.AnimePart(
                        a.at("id").word()!!.toInt(), a.at("idMal").word()?.toIntOrNull(), name(a), a.at("coverImage").at("large").word(),
                        if (airing) a.at("nextAiringEpisode").at("episode").word()?.toIntOrNull()?.minus(1)?.takeIf { it > 0 } else a.at("episodes").word()?.toIntOrNull(),
                    )
                },
                list.any { it.at("status").word() == "RELEASING" },
            )
        }.sortedByDescending { it.parts.sumOf { p -> p.episodes ?: 0 } }
    }

    /** "Fairy Tail: 100 Years Quest" under a cover beside Fairy Tail is "100 Years Quest". */
    internal fun short(title: String, of: String): String {
        if (!title.startsWith(of, ignoreCase = true) || title.length <= of.length + 1) return title
        return title.drop(of.length).trimStart(' ', ':', '-', '–', '—', '~', '!', '.', ',').ifEmpty { title }.replaceFirstChar { it.uppercase() }
    }

    private fun names(m: JsonElement?) = (listOf("english", "romaji", "native").mapNotNull { m.at("title").at(it).word() } + m.at("synonyms").all().mapNotNull { it.word() }).distinct()
    private fun name(m: JsonElement?) = names(m).firstOrNull().orEmpty()

    private fun book(n: JsonElement?): MugiAniListBook? {
        val id = n.at("id").word()?.toIntOrNull() ?: return null
        val names = names(n)
        return MugiAniListBook(
            id = id, malId = n.at("idMal").word()?.toIntOrNull(), title = names.firstOrNull() ?: return null, names = names, authors = emptyList(), story = null,
            score = n.at("averageScore").word()?.toIntOrNull(), status = MugiBookFacts.status(n.at("status").word()), statusCode = n.at("status").word(),
            chapters = n.at("chapters").word()?.toIntOrNull(), volumes = n.at("volumes").word()?.toIntOrNull(), genres = n.at("genres").all().mapNotNull { it.word() },
            cover = n.at("coverImage").let { it.at("large").word() ?: it.at("medium").word() }, novel = n.at("format").word() == "NOVEL", country = n.at("countryOfOrigin").word(),
        )
    }

    // ---- where the anime stopped

    /** What MangaBaka wrote down about a book's anime ("Vol 49, Chap 419 (S2) / …"); credit: MangaBaka, CC BY-NC-SA. */
    suspend fun ends(aniList: Int): MugiAnimeEnds? = withContext(Dispatchers.IO) {
        quiet {
            MugiCatalogs.cached("baka|$aniList", 14) {
                MugiCatalogs.paced("mangabaka", 1_000) {
                    Injekt.get<NetworkHelper>().client.newCall(GET("https://api.mangabaka.org/v1/source/anilist/$aniList")).awaitSuccess().use { it.body.string() }
                }
            }.first?.let { text ->
                val anime = Json.parseToJsonElement(text).at("data").at("series").all().firstOrNull().at("anime")
                MugiAnimeEnds(MugiAnimePlace.marks(anime.at("start").word()), MugiAnimePlace.marks(anime.at("end").word()))
            }
        }
    }

    private fun JsonElement?.at(k: String): JsonElement? = (this as? JsonObject)?.get(k)
    private fun JsonElement?.all(): List<JsonElement> = (this as? JsonArray).orEmpty()
    private fun JsonElement?.word(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
}
