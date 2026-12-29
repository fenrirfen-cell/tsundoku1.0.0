package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateMapOf
import eu.kanade.presentation.more.MugiCatalogs
import eu.kanade.tachiyomi.network.HttpException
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
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Writer, story, rating and status for the books in a row. Lists of a site only have a name and a cover, so AniList is
 * asked: one question for a whole row, and only a book with exactly the same name counts. Answers are kept for two weeks.
 */
internal object MugiBookFacts {
    data class Facts(val story: String?, val author: String?, val score: Int?, val status: String?)

    /** By name; null = asked, and AniList doesn't have it. */
    private val known = mutableStateMapOf<String, Facts?>()
    private val asking = HashSet<String>()
    private const val AT_ONCE = 10

    private fun key(title: String, novel: Boolean) = (if (novel) "n|" else "m|") + MugiRowPlan.same(title)

    fun of(title: String, novel: Boolean): Facts? = known[key(title, novel)]

    /** Still on its way: gray lines until it's here. */
    fun waiting(title: String, novel: Boolean): Boolean = key(title, novel) !in known

    suspend fun ask(titles: List<String>, novel: Boolean) {
        val new = synchronized(asking) {
            titles.distinctBy { key(it, novel) }.filter { t -> key(t, novel).let { it !in known && asking.add(it) } }
        }
        for (some in new.chunked(AT_ONCE)) {
            val found = try {
                withContext(Dispatchers.IO) { look(some, novel) }
            } catch (e: CancellationException) {
                synchronized(asking) { new.forEach { asking.remove(key(it, novel)) } }
                throw e
            } catch (e: Exception) {
                emptyMap()
            }
            some.forEach { t -> known[key(t, novel)] = found[t] }
        }
        synchronized(asking) { new.forEach { asking.remove(key(it, novel)) } }
    }

    private suspend fun look(titles: List<String>, novel: Boolean): Map<String, Facts> {
        val format = if (novel) "format_in:[NOVEL]" else "format_not_in:[NOVEL]"
        val query = titles.indices.joinToString(",", "query(", "){") { "\$s$it:String" } +
            titles.indices.joinToString(" ") { "a$it:Page(perPage:4){media(search:\$s$it,type:MANGA,$format){...F}}" } +
            "} fragment F on Media{title{romaji english native} synonyms averageScore status description(asHtml:false) " +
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

    internal fun read(text: String, titles: List<String>): Map<String, Facts> {
        val data = (Json.parseToJsonElement(text) as? JsonObject)?.get("data") as? JsonObject ?: return emptyMap()
        return titles.withIndex().mapNotNull { (i, title) ->
            val want = MugiRowPlan.same(title)
            val media = data["a$i"].at("media").all().firstOrNull { m ->
                val names = listOf("english", "romaji", "native").mapNotNull { m.at("title").at(it).word() } + m.at("synonyms").all().mapNotNull { it.word() }
                names.any { MugiRowPlan.same(it) == want }
            } ?: return@mapNotNull null
            val staff = media.at("staff").at("edges").all()
            val author = (staff.firstOrNull { it.at("role").word().orEmpty().contains("story", true) } ?: staff.firstOrNull())
                .at("node").at("name").at("full").word()
            title to Facts(plain(media.at("description").word()), author, media.at("averageScore").word()?.toIntOrNull(), status(media.at("status").word()))
        }.toMap()
    }

    private fun status(s: String?) = when (s) {
        "RELEASING" -> "Ongoing"
        "FINISHED" -> "Finished"
        "HIATUS" -> "On hiatus"
        "CANCELLED" -> "Cancelled"
        "NOT_YET_RELEASED" -> "Coming soon"
        else -> null
    }

    /** No tags, and nothing after "(Source: ...)". */
    private fun plain(s: String?): String? = s?.replace(Regex("<[^>]*>"), " ")?.replace(Regex("""\(\s*Source\s*:.*""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        ?.replace("&amp;", "&")?.replace("&quot;", "\"")?.replace("&#039;", "'")?.replace("&lt;", "<")?.replace("&gt;", ">")
        ?.replace(Regex("""\s+"""), " ")?.trim()?.ifEmpty { null }

    private fun JsonElement?.at(k: String): JsonElement? = (this as? JsonObject)?.get(k)
    private fun JsonElement?.all(): List<JsonElement> = (this as? JsonArray).orEmpty()
    private fun JsonElement?.word(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
}
