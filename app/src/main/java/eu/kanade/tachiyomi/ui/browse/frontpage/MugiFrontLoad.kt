package eu.kanade.tachiyomi.ui.browse.frontpage

import eu.kanade.tachiyomi.jsplugin.source.JsSource
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.isNovelSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.source.rateLimitHost
import eu.kanade.tachiyomi.util.source.getMangaUrlOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mihon.domain.manga.model.toDomainManga
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.data.source.FirstPages
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.ConcurrentHashMap

/**
 * The rows of a source's front page, as books of this app. One visit, with the source's own client, only when you open
 * its page or Home. Nothing here may ever get in the way: any trouble just means no rows, and the page fills up from the
 * source's own lists.
 */
internal object MugiFrontLoad {
    class Row(val name: String, val books: List<Book>, val more: String?)
    class Book(val manga: Manga, val chapter: String?, val ago: String?)
    private class Kept(val rows: List<Row>, val at: Long)

    /** Latest updates get old quickly; a site that gave nothing is left alone for longer. */
    private const val KEEP_MS = 30 * 60_000L
    private const val EMPTY_MS = 2 * 60 * 60_000L
    private const val FAILED_MS = 10 * 60_000L

    /** No internet: not the site's fault, so try again soon. */
    private const val OFFLINE_MS = 20_000L
    private const val WAIT_MS = 20_000L
    private const val BIG = 4L * 1024 * 1024

    private val kept = ConcurrentHashMap<Long, Kept>()
    private val waitUntil = ConcurrentHashMap<Long, Long>()

    /** Home and the source's page can ask at the same time: the second one waits for the first one's answer. */
    private val busy = ConcurrentHashMap<Long, Mutex>()

    /** What we have right now, also when it's old: shown while new ones are on their way. */
    fun last(id: Long): List<Row> = kept[id]?.rows.orEmpty()

    /** Nothing yet, but it's asked again soon: don't settle for a page without its rows. */
    fun soon(id: Long): Boolean = kept[id] == null && (waitUntil[id] ?: 0L) - System.currentTimeMillis() < 60_000L

    fun forget(id: Long) {
        kept.remove(id)
        waitUntil.remove(id)
        runCatching { prefs()?.edit()?.remove("$id")?.apply() }
    }

    /** Asked for new ones: the next visit really goes there, and what we have stays until then. */
    fun old() {
        kept.keys.forEach { id -> kept.computeIfPresent(id) { _, k -> Kept(k.rows, 0) } }
        waitUntil.clear()
    }

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_front_rows"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** The rows from last time, also after the app was closed. The times are left out: "3h" would be a lie by now. */
    suspend fun remembered(id: Long): List<Row> = last(id).ifEmpty {
        withContext(Dispatchers.IO) {
            runCatching {
                val rows = org.json.JSONArray(prefs()?.getString("$id", null) ?: return@runCatching emptyList<Row>())
                val get = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>()
                (0 until rows.length()).mapNotNull { i ->
                    val row = rows.getJSONObject(i)
                    val books = row.getJSONArray("b").let { b ->
                        (0 until b.length()).mapNotNull { n ->
                            val one = b.getJSONArray(n)
                            get.await(one.getLong(0))?.let { Book(it, one.optString(1).ifEmpty { null }, null) }
                        }
                    }
                    if (books.size < 4) null else Row(row.getString("n"), books, row.optString("m").ifEmpty { null })
                }
            }.getOrDefault(emptyList())
        }
    }

    private fun remember(id: Long, rows: List<Row>) {
        val all = org.json.JSONArray()
        rows.forEach { r ->
            val books = org.json.JSONArray()
            r.books.take(12).forEach { books.put(org.json.JSONArray().put(it.manga.id).put(it.chapter.orEmpty())) }
            all.put(org.json.JSONObject().put("n", r.name).put("m", r.more.orEmpty()).put("b", books))
        }
        prefs()?.edit()?.putString("$id", all.toString())?.apply()
    }

    suspend fun rows(source: CatalogueSource): List<Row> = busy.getOrPut(source.id) { Mutex() }.withLock { ask(source) }

    private suspend fun ask(source: CatalogueSource): List<Row> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        kept[source.id]?.takeIf { now - it.at < KEEP_MS }?.let { return@withContext it.rows }
        if (now < (waitUntil[source.id] ?: 0L)) return@withContext last(source.id)
        // the source's own list first, outside the time for the page: a plugin that starts up slowly isn't the site's fault
        val known = try {
            withTimeout(WAIT_MS + WAIT_MS) { FirstPages.popular(source).mangas }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        } catch (e: LinkageError) {
            emptyList()
        }
        if (known.isEmpty()) {
            waitUntil[source.id] = System.currentTimeMillis() + OFFLINE_MS
            return@withContext last(source.id)
        }
        try {
            val new = withTimeout(WAIT_MS) { load(source, known) }
            if (new.isEmpty()) {
                waitUntil[source.id] = now + EMPTY_MS
            } else {
                kept[source.id] = Kept(new, now)
                remember(source.id, new)
            }
            new.ifEmpty { last(source.id) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            waitUntil[source.id] = now + FAILED_MS
            last(source.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // a check for robots is an error too, and must not be tried again and again
            val offline = e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.NoRouteToHostException
            waitUntil[source.id] = now + if (offline) OFFLINE_MS else FAILED_MS
            last(source.id)
        } catch (e: LinkageError) {
            // an extension too old for this app
            waitUntil[source.id] = now + FAILED_MS
            last(source.id)
        }
    }

    private suspend fun load(source: CatalogueSource, known: List<SManga>): List<Row> {
        val home = when (source) {
            is HttpSource -> source.getHomeUrl()
            is JsSource -> source.baseUrl
            else -> return emptyList()
        }.trimEnd('/') + "/"
        // one site in several languages: its front page is in only one of them, and we can't tell which
        val host = home.toHttpUrlOrNull()?.host ?: return emptyList()
        val others = Injekt.get<SourceManager>().getAll().filter { it.id != source.id && it.lang != source.lang && it.rateLimitHost() == host }
        if (source.lang == "all" || others.isNotEmpty()) return emptyList()

        // the books it gave us show what its links look like, and how it saves them
        // a few add-ons keep something extra with each book that a page can't tell us: those would open broken
        if (known.any { it.memo.isNotEmpty() }) return emptyList()
        val pairs = known.mapNotNull { m -> source.getMangaUrlOrNull(m)?.let { m.url to it } }
        val save = MugiBookAddress.learn(pairs) ?: return emptyList()

        val request = if (source is HttpSource) GET(home, source.headers) else GET(home)
        val client = if (source is HttpSource) source.client else Injekt.get<NetworkHelper>().client
        val (html, at) = eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass.bypassing(request.url.host) { client.newCall(request).awaitSuccess() }.use { r ->
            val type = r.header("Content-Type").orEmpty()
            if (type.isNotEmpty() && "html" !in type) return emptyList()
            r.peekBody(BIG).string() to r.request.url
        }
        // sent on to another site: its books aren't saved the way we know
        val root = at.newBuilder().encodedPath("/").query(null).fragment(null).build().toString()
        if (at.host.removePrefix("www.") != pairs.first().second.toHttpUrlOrNull()?.host?.removePrefix("www.")) return emptyList()
        val found = MugiFrontRows.read(html, root, pairs.map { it.second })
        if (found.isEmpty()) return emptyList()

        // small covers look blurry on big cards. The full-size address is a good guess: used only when the first two really open
        val guess = found.flatMap { it.books }.filter { it.bigCover != it.cover }.distinctBy { it.bigCover }.take(2)
        val big = guess.isNotEmpty() && guess.all { opens(client, request, it.bigCover) }

        // the same book in two rows is saved once
        val byUrl = known.associateBy { it.url }
        val all = found.flatMap { it.books }.distinctBy { it.key }.mapNotNull { b ->
            val address = save(b.url) ?: return@mapNotNull null
            b.key to (
                byUrl[address] ?: SManga.create().apply {
                    url = address
                    title = b.title
                    thumbnail_url = if (big) b.bigCover else b.cover
                }
                )
        }
        val local = Injekt.get<NetworkToLocalManga>()(all.map { (_, m) -> m.toDomainManga(source.id, source.isNovelSource()) })
        val byKey = all.map { it.first }.zip(local).toMap()
        return found.mapNotNull { row ->
            val books = row.books.mapNotNull { b -> byKey[b.key]?.let { Book(it, b.chapter, b.ago) } }
            if (books.size < 4) null else Row(row.name, books, row.more)
        }
    }

    /** Only the first few bytes: enough to know that a picture is there. */
    private suspend fun opens(client: OkHttpClient, page: Request, picture: String): Boolean = try {
        withTimeout(6_000L) {
            val ask = page.newBuilder().url(picture).header("Referer", page.url.toString()).header("Range", "bytes=0-1023").build()
            eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass.bypassing(ask.url.host) { client.newCall(ask).awaitSuccess() }.use { it.header("Content-Type").orEmpty().startsWith("image") }
        }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        false
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }
}
