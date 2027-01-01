package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import eu.kanade.presentation.more.MugiBookIdentity
import eu.kanade.presentation.more.MugiCatalogs
import eu.kanade.presentation.more.MugiSourceFind
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** A book AniList told about. It has no chapters: those come from one of your sources. */
internal data class MugiAniListBook(
    val id: Int, val malId: Int?, val title: String, val names: List<String>, val authors: List<String>, val story: String?,
    val score: Int?, val status: String?, val statusCode: String?, val chapters: Int?, val volumes: Int?, val genres: List<String>,
    val cover: String?, val novel: Boolean, val country: String?,
    /** Another tracker told about it: [id] is 0 then, and it has a [number] and a page there. */
    val site: String = "AniList", val link: String? = null, val number: Long = 0,
) {
    val key: String get() = if (site == "AniList") "al:$id" else "$site:$number"
    /** "232 ch · 24 vol" */
    val size: String? get() = listOfNotNull(chapters?.let { "$it ch" }, volumes?.let { "$it vol" }).joinToString(" · ").ifEmpty { null }
    val web: String get() = link ?: "https://anilist.co/manga/$id"

    fun work() = MugiSourceFind.Work(
        key = key, title = title, names = names, authors = authors, novel = novel, releaseStatus = statusCode,
        kind = if (novel) "NOVEL" else null,
    )
}

/**
 * The AniList tab (owner-approved picture, Dec 28): what's popular, without an account and without books for adults. One
 * question brings all its rows, at the app's shared pace and at most once a day; last time's rows show without internet.
 */
internal object MugiAniList {
    /** Not a source: only marks its tab and its books. */
    const val ID = -7_318_001L
    const val MOST = 20

    val Kinds = listOf(Kind.AL_TRENDING, Kind.AL_POPULAR, Kind.AL_MANHWA, Kind.AL_TOP)
    fun isMine(kind: Kind) = kind in Kinds || kind == Kind.AL_SEARCH

    /** Novels have no manhwa row. */
    fun kinds(novels: Boolean) = if (novels) Kinds - Kind.AL_MANHWA else Kinds

    fun name(kind: Kind) = when (kind) {
        Kind.AL_TRENDING -> "Trending now"
        Kind.AL_POPULAR -> "All time popular"
        Kind.AL_MANHWA -> "Popular manhwa"
        else -> "Top rated"
    }
    fun look(kind: Kind) = if (kind == Kind.AL_TRENDING) Look.BIG else Look.COVERS

    // ---- rows ----

    private val rows = mutableStateMapOf<String, List<MugiShelfBook>>()
    private val books = HashMap<Long, MugiAniListBook>()
    private val loadedAt = HashMap<Boolean, Long>()
    private val busy = Mutex()
    val failed = mutableStateOf(false)
    private const val KEEP_MS = 6 * 3_600_000L
    private fun key(kind: Kind, novels: Boolean) = kind.name + if (novels) "|n" else "|m"

    fun shelf(kind: Kind, novels: Boolean): MugiShelf? {
        val mine = rows[key(kind, novels)]
        return if (mine != null && mine.isEmpty()) null else MugiShelf(name(kind), kind, look(kind), mine, true, listOf(ID), if (novels) "n" else "m")
    }

    fun any(novels: Boolean): Boolean = kinds(novels).any { !rows[key(it, novels)].isNullOrEmpty() }

    fun book(manga: Manga): MugiAniListBook? = synchronized(books) { books[manga.id] }

    /** A book of another tracker, so tapping it works the same. */
    fun keep(id: Long, book: MugiAniListBook) = synchronized(books) { books[id] = book }

    suspend fun know() = marks()

    suspend fun load(novels: Boolean, again: Boolean = false) = busy.withLock {
        marks()
        val now = System.currentTimeMillis()
        if (!again && any(novels) && now - (loadedAt[novels] ?: 0L) < KEEP_MS) return@withLock
        withContext(Dispatchers.IO) {
            if (!any(novels)) runCatching { file(novels).readText() }.getOrNull()?.let { show(read(it), novels) }
            val text = ask(kinds(novels).mapIndexed { i, k -> "r$i:" + page(k, novels, 1) })
                // more than it answers at once: row by row
                ?: kinds(novels).mapIndexedNotNull { i, k -> ask(listOf("r$i:" + page(k, novels, 1))) }.takeIf { it.isNotEmpty() }?.let(::joined)
            val new = text?.let(::read).orEmpty()
            failed.value = new.isEmpty()
            if (new.isNotEmpty()) {
                show(new, novels)
                loadedAt[novels] = now
                runCatching { file(novels).writeText(text!!) }
            }
        }
    }

    private fun show(pages: Map<String, List<MugiAniListBook>>, novels: Boolean) {
        kinds(novels).forEachIndexed { i, k -> pages["r$i"]?.takeIf { it.isNotEmpty() }?.let { rows[key(k, novels)] = shelved(it) } }
    }

    /** What anyone gets to see on AniList, nothing about you: the same file for every profile. */
    private fun file(novels: Boolean) = java.io.File(Injekt.get<android.app.Application>().filesDir, if (novels) "mugi_anilist_novels.json" else "mugi_anilist_manga.json")

    private fun joined(texts: List<String>): String {
        val data = texts.mapNotNull { (Json.parseToJsonElement(it) as? JsonObject)?.get("data") as? JsonObject }.flatMap { it.entries }
        return JsonObject(mapOf("data" to JsonObject(data.associate { it.key to it.value }))).toString()
    }

    /** One more page behind a row's arrow. [words]: what was searched for. */
    suspend fun more(kind: Kind, novels: Boolean, words: String?, n: Int): MugiShelfFill.Page = withContext(Dispatchers.IO) {
        marks()
        val text = ask(listOf("r0:" + page(kind, novels, n)), words) ?: return@withContext MugiShelfFill.Page(emptyList(), false, false)
        val next = runCatching {
            (Json.parseToJsonElement(text)).at("data").at("r0").at("pageInfo").at("hasNextPage").word() == "true"
        }.getOrDefault(false)
        MugiShelfFill.Page(shelved(read(text)["r0"].orEmpty()), next)
    }

    // ---- asking ----

    /** Pure (tested). Never a book for adults, and novels and comics never mixed. */
    fun page(kind: Kind, novels: Boolean, n: Int): String {
        val sort = when (kind) {
            Kind.AL_SEARCH -> "search:\$s,sort:[SEARCH_MATCH]"
            Kind.AL_TRENDING -> "sort:[TRENDING_DESC]"
            Kind.AL_TOP -> "sort:[SCORE_DESC]"
            else -> "sort:[POPULARITY_DESC]"
        }
        val format = if (novels) "format_in:[NOVEL]" else "format_not_in:[NOVEL]"
        val korean = if (kind == Kind.AL_MANHWA) ",countryOfOrigin:\"KR\"" else ""
        return "Page(page:$n,perPage:$MOST){pageInfo{hasNextPage} media(type:MANGA,isAdult:false,$sort,$format$korean){...F}}"
    }

    private suspend fun ask(pages: List<String>, words: String? = null): String? {
        val query = (if (words != null) "query(\$s:String)" else "query") + "{" + pages.joinToString(" ") + "} fragment F on Media{id idMal format countryOfOrigin status " +
            "chapters volumes averageScore description(asHtml:false) title{english romaji native} synonyms genres coverImage{extraLarge large} " +
            "staff(perPage:3){edges{role node{name{full}}}}}"
        val body = buildJsonObject {
            put("query", query)
            if (words != null) put("variables", buildJsonObject { put("s", words) })
        }.toString()
        return try {
            MugiCatalogs.cached("altab|$body", 1) {
                MugiCatalogs.paced("anilist", 2_400) {
                    Injekt.get<NetworkHelper>().client.newCall(POST("https://graphql.anilist.co", body = body.toRequestBody("application/json".toMediaType())))
                        .awaitSuccess().use { it.body.string() }
                }?.takeIf { "\"media\"" in it }
            }.first
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    // ---- reading ----

    /** Pure (tested): the pages of an answer, by their names in the question. */
    fun read(text: String): Map<String, List<MugiAniListBook>> = runCatching {
        val data = Json.parseToJsonElement(text).at("data") as? JsonObject ?: return emptyMap()
        data.mapValues { (_, page) -> page.at("media").all().mapNotNull(::one).distinctBy { it.id } }
    }.getOrDefault(emptyMap())

    private fun one(m: JsonElement): MugiAniListBook? {
        val id = m.at("id").word()?.toIntOrNull() ?: return null
        val t = m.at("title")
        val names = (listOf("english", "romaji", "native").mapNotNull { t.at(it).word() } + m.at("synonyms").all().mapNotNull { it.word() }).distinct()
        val staff = m.at("staff").at("edges").all()
        fun person(e: JsonElement) = e.at("node").at("name").at("full").word()
        val writers = staff.filter { e -> e.at("role").word().orEmpty().let { it.contains("story", true) || it.contains("art", true) } }.mapNotNull(::person)
        val writer = staff.firstOrNull { it.at("role").word().orEmpty().contains("story", true) }?.let(::person)
        val code = m.at("status").word()
        return MugiAniListBook(
            id = id, malId = m.at("idMal").word()?.toIntOrNull(), title = names.firstOrNull() ?: return null, names = names,
            authors = (listOfNotNull(writer) + writers).distinct(), story = MugiBookFacts.plain(m.at("description").word()),
            score = m.at("averageScore").word()?.toIntOrNull(), status = MugiBookFacts.status(code), statusCode = code,
            chapters = m.at("chapters").word()?.toIntOrNull(), volumes = m.at("volumes").word()?.toIntOrNull(),
            genres = m.at("genres").all().mapNotNull { it.word() }, cover = m.at("coverImage").let { it.at("large").word() ?: it.at("extraLarge").word() },
            novel = m.at("format").word() == "NOVEL", country = m.at("countryOfOrigin").word(),
        )
    }

    /** Looks like any other book in the rows; its number is never one of the app's own (those are above 0). */
    fun shelved(all: List<MugiAniListBook>): List<MugiShelfBook> = all.map { b ->
        MugiRowPlan.know(b.names)
        synchronized(books) { books[-1_000L - b.id] = b }
        MugiBookFacts.tell(b.title, b.novel, MugiBookFacts.Facts(b.story, b.authors.firstOrNull(), b.score, b.status, b.genres))
        MugiShelfBook(
            Manga.create().copy(
                id = -1_000L - b.id, source = ID, url = "al:${b.id}", title = b.title, author = b.authors.firstOrNull(), description = b.story,
                genre = b.genres, thumbnailUrl = b.cover, isNovel = b.novel, initialized = true,
                status = when (b.statusCode) {
                    "RELEASING" -> SManga.ONGOING
                    "FINISHED" -> SManga.COMPLETED
                    "HIATUS" -> SManga.ON_HIATUS
                    "CANCELLED" -> SManga.CANCELLED
                    else -> SManga.UNKNOWN
                }.toLong(),
            ),
            chapter = b.size,
        )
    }

    // ---- in your Library ----

    /** AniList's number of a book of yours, and where it is. Books of your Private Library are never in here. */
    private val yours = mutableStateOf<Map<Int, Long>>(emptyMap())
    private val yoursByName = mutableStateOf<Map<String, Long>>(emptyMap())
    /** All of yours by name, also the ones AniList knows: other trackers have other numbers. */
    private val everyName = mutableStateOf<Map<String, Long>>(emptyMap())
    private var marksAt = 0L

    private fun name(title: String, novel: Boolean) = (if (novel) "n|" else "m|") + MugiRowPlan.same(title)

    private suspend fun marks() {
        val now = System.currentTimeMillis()
        if (now - marksAt < 5_000L) return
        marksAt = now
        val all = runCatching { MugiBookIdentity.matches(Injekt.get<android.app.Application>()) }.getOrNull() ?: return
        yours.value = all.filter { it.identified && it.aniListId != null }.associate { it.aniListId!! to it.mangaId }
        // not looked up yet: the same name counts, unless two of yours have it
        val novel = runCatching { Injekt.get<GetLibraryManga>().await().associate { it.manga.id to it.manga.isNovel } }.getOrDefault(emptyMap())
        everyName.value = all.filter { it.mangaId in novel }.groupBy { name(it.title, novel[it.mangaId] == true) }.filterValues { it.size == 1 }.mapValues { it.value[0].mangaId }
        yoursByName.value = all.filter { it.aniListId == null && it.mangaId in novel }.groupBy { name(it.title, novel[it.mangaId] == true) }.filterValues { it.size == 1 }.mapValues { it.value[0].mangaId }
    }

    /** Your copy, or null: not in your Library, or your Library is closed and nothing may be said about it. */
    fun mine(book: MugiAniListBook): Long? {
        val byName = if (book.id == 0) everyName.value else yoursByName.value
        val id = yours.value[book.id] ?: book.names.firstNotNullOfOrNull { byName[name(it, book.novel)] } ?: return null
        return id.takeIf { eu.kanade.presentation.browse.components.mugiShownFavorite(it, true) }
    }

    private fun JsonElement?.at(k: String): JsonElement? = (this as? JsonObject)?.get(k)
    private fun JsonElement?.all(): List<JsonElement> = (this as? JsonArray).orEmpty()
    private fun JsonElement?.word(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
}
