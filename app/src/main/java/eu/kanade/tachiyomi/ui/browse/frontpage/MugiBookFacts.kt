package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateMapOf
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.presentation.more.MugiCatalogs
import eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass
import eu.kanade.tachiyomi.source.MugiAskBook
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.domain.manga.model.toSManga
import tachiyomi.data.source.FirstPages
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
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
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Writer, story, rating and status for the books in a row. Lists of a site only have a name and a cover, so AniList is
 * asked: one question for a whole row, and only a book with exactly the same name counts. Answers are kept for two weeks.
 */
internal object MugiBookFacts {
    data class Facts(val story: String?, val author: String?, val score: Int?, val status: String?, val genres: List<String> = emptyList())

    /** By name; null = asked, and AniList doesn't have it. A question that failed isn't an answer: it's in [missed]. */
    private val known = mutableStateMapOf<String, Facts?>()
    private val missed = mutableStateMapOf<String, Boolean>()
    private val asking = HashSet<String>()
    private const val AT_ONCE = 10

    /** A question that failed is asked again after this long, as long as the row is on screen. */
    private val AGAIN_MS = longArrayOf(5_000, 20_000, 60_000)

    private fun key(title: String, novel: Boolean) = (if (novel) "n|" else "m|") + MugiRowPlan.same(title)

    /** From the book's own page, for the ones AniList doesn't have. Also written down with the book, so it's there next time. */
    private val own = mutableStateMapOf<Long, Facts?>()
    private val gaveUp = HashMap<Long, Long>()
    private const val GAVE_UP_MS = 2 * 60_000L

    fun ownOf(book: Manga): Facts? = own[book.id]
    fun ownWaiting(book: Manga): Boolean = book.id !in own

    /** Only for a card you're looking at, a few at a time for each source, and without the wait meant for background work. */
    suspend fun readOwn(book: Manga) {
        if (book.id in own && gaveUp[book.id].let { it == null || System.currentTimeMillis() - it < GAVE_UP_MS }) return
        // only so long that a book flying past isn't asked about
        kotlinx.coroutines.delay(60)
        val source = MugiShelfFill.source(book.source)
        if (source == null) {
            own[book.id] = null
            return
        }
        // a novel's page says it without the chapters; only what's missing there is asked from the plugin
        val quick = MugiQuickPage.of(source, book.toSManga())
        if (quick?.story != null) {
            own[book.id] = Facts(plain(quick.story), quick.author, null, statusOf(quick.status), quick.genres)
            gaveUp -= book.id
            keep(book, book.toSManga().also { it.description = quick.story; it.author = quick.author; it.status = quick.status }, quick.genres)
            if (quick.genres.isNotEmpty()) return
        }
        for (wait in longArrayOf(0, 5_000, 20_000)) {
            if (wait > 0) kotlinx.coroutines.delay(wait)
            val page = withContext(Dispatchers.IO) {
                MugiCatalogs.paced("card-${book.source}", 400) {
                    InteractiveRateLimitBypass.bypassing(FirstPages.hostOf(source)) { MugiAskBook.details(source, book.toSManga()) }
                }
            } ?: continue
            val genres = page.getGenres().orEmpty()
            own[book.id] = Facts(plain(page.description) ?: plain(quick?.story), page.author?.takeIf { a -> a.isNotBlank() }, null, statusOf(page.status), genres)
            gaveUp -= book.id
            keep(book, page, genres)
            return
        }
        if (own[book.id] == null) own[book.id] = null
        gaveUp[book.id] = System.currentTimeMillis()
    }

    /** Only what the book doesn't have yet; its own page still loads everything when you open it. */
    private suspend fun keep(book: Manga, page: SManga, genres: List<String>) = withContext(Dispatchers.IO) {
        runCatching {
            Injekt.get<UpdateManga>().await(
                MangaUpdate(
                    id = book.id,
                    description = page.description?.takeIf { it.isNotBlank() && book.description.isNullOrBlank() },
                    author = page.author?.takeIf { it.isNotBlank() && book.author.isNullOrBlank() },
                    genre = genres.takeIf { it.isNotEmpty() && book.genre.isNullOrEmpty() },
                    status = page.status.toLong().takeIf { it != 0L && book.status == 0L },
                ),
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    private fun statusOf(s: Int) = when (s) {
        SManga.ONGOING -> "Ongoing"
        SManga.COMPLETED, SManga.PUBLISHING_FINISHED -> "Finished"
        SManga.ON_HIATUS -> "On hiatus"
        SManga.CANCELLED -> "Cancelled"
        else -> null
    }

    fun of(title: String, novel: Boolean): Facts? = known[key(title, novel)]

    /** A book's genres: its own, AniList's, or what its page said. The ones that only say what kind of book it is are left out. */
    fun tagsOf(book: Manga, novel: Boolean): List<String> =
        real(book.genre.orEmpty()).ifEmpty { real(of(book.title, novel)?.genres.orEmpty()) }.ifEmpty { real(ownOf(book)?.genres.orEmpty()) }

    private fun real(all: List<String>) = all.map { it.trim() }.filter { it.isNotEmpty() && !MugiTaste.notGenre(it) }

    /** Something that came with the book already: not asked again. */
    fun tell(title: String, novel: Boolean, facts: Facts) {
        known[key(title, novel)] = facts
    }

    /** Still on its way: gray lines until it's here. */
    fun waiting(title: String, novel: Boolean): Boolean = key(title, novel).let { it !in known && it !in missed }

    suspend fun ask(titles: List<String>, novel: Boolean) {
        val new = synchronized(asking) {
            titles.distinctBy { key(it, novel) }.filter { t -> key(t, novel).let { it !in known && asking.add(it) } }
        }
        try {
            var left = new.chunked(AT_ONCE)
            var turn = 0
            while (left.isNotEmpty()) {
                val failed = ArrayList<List<String>>()
                for (some in left) {
                    val found = try {
                        withContext(Dispatchers.IO) { look(some, novel) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    if (found == null) {
                        // the books' own pages can go ahead meanwhile
                        some.forEach { missed[key(it, novel)] = true }
                        failed += some
                    } else {
                        some.forEach { t -> known[key(t, novel)] = found[t]; missed -= key(t, novel) }
                    }
                }
                left = failed
                if (turn >= AGAIN_MS.size) break
                if (left.isNotEmpty()) kotlinx.coroutines.delay(AGAIN_MS[turn++])
            }
        } finally {
            synchronized(asking) { new.forEach { asking.remove(key(it, novel)) } }
        }
    }

    private suspend fun look(titles: List<String>, novel: Boolean): Map<String, Facts> {
        val format = if (novel) "format_in:[NOVEL]" else "format_not_in:[NOVEL]"
        val query = titles.indices.joinToString(",", "query(", "){") { "\$s$it:String" } +
            titles.indices.joinToString(" ") { "a$it:Page(perPage:4){media(search:\$s$it,type:MANGA,isAdult:false,$format){...F}}" } +
            "} fragment F on Media{title{romaji english native} synonyms popularity averageScore status genres description(asHtml:false) " +
            "staff(perPage:3){edges{role node{name{full}}}}}"
        val body = buildJsonObject {
            put("query", query)
            put("variables", buildJsonObject { titles.forEachIndexed { i, t -> put("s$i", t) } })
        }.toString()
        val text = MugiCatalogs.cached("alrow|$body", 14) {
            MugiCatalogs.paced("anilist", 2_400) {
                Injekt.get<NetworkHelper>().client
                    .newCall(POST("https://graphql.anilist.co", body = body.toRequestBody("application/json".toMediaType())))
                    .awaitSuccess().use { it.body.string() }
            }
        }.first ?: throw HttpException(503)
        return read(text, titles)
    }

    /**
     * Fan comics are often named after the book they're about (owner, Dec 31: a wrong tag under a cover). Adult ones aren't
     * asked for, a book of that kind has its own page; and of all with the same name it's the one most people know.
     */
    internal fun read(text: String, titles: List<String>): Map<String, Facts> {
        val data = (Json.parseToJsonElement(text) as? JsonObject)?.get("data") as? JsonObject ?: return emptyMap()
        return titles.withIndex().mapNotNull { (i, title) ->
            val want = MugiRowPlan.same(title)
            val media = data["a$i"].at("media").all().filter { m ->
                val names = listOf("english", "romaji", "native").mapNotNull { m.at("title").at(it).word() } + m.at("synonyms").all().mapNotNull { it.word() }
                names.any { MugiRowPlan.same(it) == want }
            }.maxByOrNull { it.at("popularity").word()?.toIntOrNull() ?: 0 } ?: return@mapNotNull null
            val staff = media.at("staff").at("edges").all()
            val author = (staff.firstOrNull { it.at("role").word().orEmpty().contains("story", true) } ?: staff.firstOrNull())
                .at("node").at("name").at("full").word()
            title to Facts(plain(media.at("description").word()), author, media.at("averageScore").word()?.toIntOrNull(), status(media.at("status").word()), media.at("genres").all().mapNotNull { it.word() })
        }.toMap()
    }

    internal fun status(s: String?) = when (s) {
        "RELEASING" -> "Ongoing"
        "FINISHED" -> "Finished"
        "HIATUS" -> "On hiatus"
        "CANCELLED" -> "Cancelled"
        "NOT_YET_RELEASED" -> "Coming soon"
        else -> null
    }

    /** No tags, and nothing after "(Source: ...)". */
    internal fun plain(s: String?): String? = s?.replace(Regex("<[^>]*>"), " ")?.replace(Regex("""\(\s*Source\s*:.*""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        ?.replace("&amp;", "&")?.replace("&quot;", "\"")?.replace("&#039;", "'")?.replace("&lt;", "<")?.replace("&gt;", ">")
        ?.replace(Regex("""\s+"""), " ")?.trim()?.ifEmpty { null }

    private fun JsonElement?.at(k: String): JsonElement? = (this as? JsonObject)?.get(k)
    private fun JsonElement?.all(): List<JsonElement> = (this as? JsonArray).orEmpty()
    private fun JsonElement?.word(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
}
