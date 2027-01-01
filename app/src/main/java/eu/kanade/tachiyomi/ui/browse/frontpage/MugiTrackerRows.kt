package eu.kanade.tachiyomi.ui.browse.frontpage

import eu.kanade.presentation.more.MugiCatalogs
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One list of a tracker. [ask]: how the tracker calls it. [mixed]: comics and novels in one list, so it has no places of its own. */
internal data class MugiTrackerList(val name: String, val kind: Kind, val ask: String, val sign: String, val mixed: Boolean = false)

/**
 * Rows from trackers besides AniList (owner-approved picture, Dec 31): what everyone reads there, without an account and
 * without books for adults. Tapping a book does what it does on AniList: your copy opens, or your sources are searched.
 * Nothing about you is sent. The name of a list is what a row remembers, so a name never changes.
 */
internal enum class MugiTracker(val id: Long, val title: String, val icon: Int, private val host: String, private val gap: Long, val manga: List<MugiTrackerList>, val novels: List<MugiTrackerList>) {
    MAL(
        -7_318_002L, "MyAnimeList", R.drawable.brand_myanimelist, "mal", 1_000,
        listOf(
            MugiTrackerList("Top rated", Kind.AL_TOP, "manga", "★"), MugiTrackerList("Most read", Kind.POPULAR, "bypopularity", "★", mixed = true),
            MugiTrackerList("Manhwa", Kind.AL_MANHWA, "manhwa", "★"), MugiTrackerList("Manhua", Kind.AL_MANHWA, "manhua", "★"),
        ),
        // its list of what's read most has no novels in the first hundred (the row was empty): the best novels, the most read first
        listOf(MugiTrackerList("Top rated", Kind.AL_TOP, "novels", "★"), MugiTrackerList("Most read", Kind.POPULAR, "novels&by=readers", "★", mixed = true)),
    ),
    UPDATES(
        -7_318_003L, "MangaUpdates", R.drawable.brand_mangaupdates, "mangaupdates", 1_500,
        listOf(
            MugiTrackerList("Popular this week", Kind.AL_TRENDING, "week_pos", "↑"), MugiTrackerList("Popular this month", Kind.AL_TRENDING, "month1_pos", "↑"),
            MugiTrackerList("Top rated", Kind.AL_TOP, "rating", "★"),
        ),
        listOf(
            MugiTrackerList("Popular this week", Kind.AL_TRENDING, "week_pos", "↑"), MugiTrackerList("Popular this month", Kind.AL_TRENDING, "month1_pos", "↑"),
            MugiTrackerList("Top rated", Kind.AL_TOP, "rating", "★"),
        ),
    ),
    KITSU(
        -7_318_004L, "Kitsu", R.drawable.brand_kitsu, "kitsu", 1_000,
        listOf(MugiTrackerList("Trending", Kind.AL_TRENDING, "trending", "↑"), MugiTrackerList("Top rated", Kind.AL_TOP, "ratingRank", "★"), MugiTrackerList("Most read", Kind.POPULAR, "popularityRank", "↑")),
        listOf(MugiTrackerList("Top rated", Kind.AL_TOP, "ratingRank", "★"), MugiTrackerList("Most read", Kind.POPULAR, "popularityRank", "↑")),
    ),
    ;

    fun lists(novel: Boolean) = if (novel) novels else manga

    /** [what]: "n" or "m", then the list's name. Page [n] starts at 1. */
    suspend fun list(what: String?, n: Int): MugiShelfFill.Page {
        val novel = what?.startsWith("n") == true
        val list = lists(novel).firstOrNull { it.name == what?.drop(1) } ?: return MugiShelfFill.Page(emptyList(), false, false)
        // trending is one page
        if (list.ask == "trending" && n > 1) return MugiShelfFill.Page(emptyList(), false)
        val text = ask(list, novel, n) ?: return MugiShelfFill.Page(emptyList(), false, false)
        val found = read(text, novel)
        val per = per(list)
        val books = found.mapIndexed { i, b -> shelved(b, if (list.mixed) b.score?.let { "★ $it%" } else "${list.sign} ${place((n - 1) * per + i + 1)}") }
        return MugiShelfFill.Page(books, more(text, n, per) && list.ask != "trending")
    }

    private fun per(list: MugiTrackerList) = if (list.ask.endsWith("readers")) 200 else if (list.mixed) 100 else if (this == KITSU) 20 else 25

    private suspend fun ask(list: MugiTrackerList, novel: Boolean, n: Int): String? {
        val per = per(list)
        val request = when (this) {
            MAL -> Request.Builder().url(
                "https://api.myanimelist.net/v2/manga/ranking?ranking_type=${list.ask.substringBefore('&')}&limit=$per&offset=${(n - 1) * per}" +
                    "&fields=alternative_titles,mean,media_type,status,num_chapters,num_volumes,genres,synopsis,nsfw,authors%7Bfirst_name,last_name%7D" + if (list.ask.endsWith("readers")) ",num_list_users" else "",
            ).header("X-MAL-CLIENT-ID", MyAnimeListApi.PUBLIC_CLIENT_ID)
            UPDATES -> Request.Builder().url("https://api.mangaupdates.com/v1/series/search").post(updatesBody(list.ask, novel, n, per).toRequestBody("application/json".toMediaType()))
            KITSU -> Request.Builder().url(
                if (list.ask == "trending") "https://kitsu.app/api/edge/trending/manga?limit=$per"
                else "https://kitsu.app/api/edge/manga?sort=${list.ask}&filter%5Bsubtype%5D=${if (novel) "novel" else "manga,manhwa,manhua"}&page%5Blimit%5D=$per&page%5Boffset%5D=${(n - 1) * per}",
            ).header("Accept", "application/vnd.api+json")
        }.header("User-Agent", MugiCatalogs.ua).build()
        val key = "trow|$name|${list.ask}|$novel|$n"
        return try {
            MugiCatalogs.cached(key, 1) {
                MugiCatalogs.paced(host, gap) { Injekt.get<NetworkHelper>().client.newCall(request).awaitSuccess().use { it.body.string() } }?.takeIf { read(it, novel).isNotEmpty() }
            // no internet, or it's busy: the last answer is better than an empty row
            }.first ?: MugiCatalogs.cached(key, 30) { null }.first
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Pure (tested): an answer as books. Never one for adults, and novels and comics never mixed. */
    fun read(text: String, novel: Boolean): List<MugiAniListBook> = runCatching {
        val root = Json.parseToJsonElement(text)
        when (this) {
            // how many have it is only asked for when that is the order
            MAL -> root.at("data").all().map { it.at("node") }.sortedByDescending { it.at("num_list_users").word()?.toLongOrNull() ?: 0L }.mapNotNull { mal(it, novel) }
            UPDATES -> root.at("results").all().mapNotNull { updates(it.at("record"), novel) }
            KITSU -> root.at("data").all().mapNotNull { kitsu(it, novel) }
        }.distinctBy { it.key }
    }.getOrDefault(emptyList())

    private fun more(text: String, n: Int, per: Int): Boolean = runCatching {
        val root = Json.parseToJsonElement(text)
        when (this) {
            MAL -> root.at("paging").at("next").word() != null
            UPDATES -> (root.at("total_hits").word()?.toIntOrNull() ?: 0) > n * per
            KITSU -> root.at("links").at("next").word() != null
        }
    }.getOrDefault(false)

    private fun book(
        id: String, names: List<String?>, novel: Boolean, link: String, cover: String?, score: Int?, story: String? = null, authors: List<String> = emptyList(),
        genres: List<String> = emptyList(), code: String? = null, chapters: String? = null, volumes: String? = null,
    ): MugiAniListBook? {
        val all = names.mapNotNull { MugiBookFacts.plain(it) }.distinct()
        fun many(s: String?) = s?.toIntOrNull()?.takeIf { it > 0 }
        return MugiAniListBook(
            id = 0, malId = if (this == MAL) id.toIntOrNull() else null, title = all.firstOrNull() ?: return null, names = all, authors = authors, story = story?.let(MugiBookFacts::plain),
            score = score, status = MugiBookFacts.status(code), statusCode = code, chapters = many(chapters), volumes = many(volumes), genres = genres, cover = cover, novel = novel, country = null,
            site = title, link = link, number = id.toLongOrNull() ?: return null,
        )
    }

    private fun mal(m: JsonElement?, novel: Boolean): MugiAniListBook? {
        val id = m.at("id").word() ?: return null
        val type = m.at("media_type").word().orEmpty()
        if (type.contains("novel") != novel || type == "doujinshi" || m.at("nsfw").word() == "black") return null
        val genres = m.at("genres").all().mapNotNull { it.at("name").word() }
        if (adult(genres)) return null
        val other = m.at("alternative_titles")
        val code = when (m.at("status").word()) {
            "currently_publishing" -> "RELEASING"
            "finished" -> "FINISHED"
            "on_hiatus" -> "HIATUS"
            "discontinued" -> "CANCELLED"
            else -> null
        }
        return book(
            id, listOf(other.at("en").word(), m.at("title").word(), other.at("ja").word()) + other.at("synonyms").all().map { it.word() }, novel, "https://myanimelist.net/manga/$id",
            m.at("main_picture").let { it.at("large").word() ?: it.at("medium").word() }, m.at("mean").word()?.toDoubleOrNull()?.let { (it * 10).toInt() }, m.at("synopsis").word(),
            m.at("authors").all().mapNotNull { a -> listOfNotNull(a.at("node").at("first_name").word(), a.at("node").at("last_name").word()).joinToString(" ").ifEmpty { null } },
            genres, code, m.at("num_chapters").word(), m.at("num_volumes").word(),
        )
    }

    private fun updates(m: JsonElement?, novel: Boolean): MugiAniListBook? {
        val id = m.at("series_id").word() ?: return null
        if (m.at("type").word().orEmpty().contains("novel", true) != novel) return null
        val genres = m.at("genres").all().mapNotNull { it.at("genre").word() }
        if (adult(genres)) return null
        return book(
            id, listOf(m.at("title").word()), novel, m.at("url").word() ?: "https://www.mangaupdates.com/series.html?id=$id", m.at("image").at("url").let { it.at("original").word() ?: it.at("thumb").word() },
            m.at("bayesian_rating").word()?.toDoubleOrNull()?.let { (it * 10).toInt() }, m.at("description").word(), genres = genres,
        )
    }

    private fun kitsu(m: JsonElement?, novel: Boolean): MugiAniListBook? {
        val id = m.at("id").word() ?: return null
        val a = m.at("attributes")
        if ((a.at("subtype").word() == "novel") != novel || a.at("subtype").word() == "doujin" || a.at("ageRating").word() == "R18") return null
        val code = when (a.at("status").word()) {
            "current" -> "RELEASING"
            "finished" -> "FINISHED"
            else -> null
        }
        val names = a.at("titles") as? JsonObject
        // its text isn't shown: whether that is allowed was never answered
        return book(
            id, listOf(names.at("en").word(), a.at("canonicalTitle").word()) + names?.values.orEmpty().map { it.word() }, novel, "https://kitsu.app/manga/${a.at("slug").word() ?: id}",
            a.at("posterImage").let { it.at("medium").word() ?: it.at("original").word() }, a.at("averageRating").word()?.toDoubleOrNull()?.toInt(),
            code = code, chapters = a.at("chapterCount").word(), volumes = a.at("volumeCount").word(),
        )
    }

    /** Looks like any other book in the rows. Its number is far below AniList's, and each tracker has its own part. */
    private fun shelved(b: MugiAniListBook, line: String?): MugiShelfBook {
        val id = -(ordinal + 1) * PART - b.number
        MugiAniList.keep(id, b)
        MugiRowPlan.know(b.names)
        return MugiShelfBook(
            Manga.create().copy(
                id = id, source = MugiAniList.ID, url = b.key, title = b.title, author = b.authors.firstOrNull(), description = b.story, genre = b.genres.ifEmpty { null },
                thumbnailUrl = b.cover, isNovel = b.novel, initialized = true,
                status = when (b.statusCode) {
                    "RELEASING" -> SManga.ONGOING
                    "FINISHED" -> SManga.COMPLETED
                    "HIATUS" -> SManga.ON_HIATUS
                    "CANCELLED" -> SManga.CANCELLED
                    else -> SManga.UNKNOWN
                }.toLong(),
            ),
            chapter = line,
        )
    }

    companion object {
        private const val PART = 100_000_000_000_000L
        private val Adult = setOf("adult", "hentai", "smut", "erotica", "lolicon", "shotacon")
        private fun adult(genres: List<String>) = genres.any { it.lowercase() in Adult }

        fun of(id: Long?): MugiTracker? = entries.firstOrNull { it.id == id }

        /** Pure (tested). */
        fun place(n: Int): String = "$n" + if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }

        /** Pure (tested): the question for MangaUpdates. */
        fun updatesBody(order: String, novel: Boolean, n: Int, per: Int): String = buildJsonObject {
            put("orderby", order)
            put("page", n)
            put("perpage", per)
            put("type", buildJsonArray { (if (novel) listOf("Novel") else listOf("Manga", "Manhwa", "Manhua")).forEach { add(it) } })
            put("exclude_genre", buildJsonArray { listOf("Adult", "Hentai", "Smut").forEach { add(it) } })
        }.toString()

        private fun JsonElement?.at(k: String): JsonElement? = (this as? JsonObject)?.get(k)
        private fun JsonElement?.all(): List<JsonElement> = (this as? JsonArray).orEmpty()
        private fun JsonElement?.word(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}
