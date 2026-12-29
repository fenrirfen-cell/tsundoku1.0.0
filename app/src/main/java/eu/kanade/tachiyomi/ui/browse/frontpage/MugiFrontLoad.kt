package eu.kanade.tachiyomi.ui.browse.frontpage

import eu.kanade.tachiyomi.jsplugin.source.JsSource
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.isNovelSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.source.getMangaUrlOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mihon.domain.manga.model.toDomainManga
import tachiyomi.data.source.FirstPages
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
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
    private const val EMPTY_MS = 12 * 60 * 60_000L
    private const val FAILED_MS = 10 * 60_000L
    private const val WAIT_MS = 20_000L
    private const val BIG = 4L * 1024 * 1024

    private val kept = ConcurrentHashMap<Long, Kept>()
    private val waitUntil = ConcurrentHashMap<Long, Long>()

    /** What we have right now, also when it's old: shown while new ones are on their way. */
    fun last(id: Long): List<Row> = kept[id]?.rows.orEmpty()

    fun forget(id: Long) {
        kept.remove(id)
        waitUntil.remove(id)
    }

    suspend fun rows(source: CatalogueSource): List<Row> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        kept[source.id]?.takeIf { now - it.at < KEEP_MS }?.let { return@withContext it.rows }
        if (now < (waitUntil[source.id] ?: 0L)) return@withContext last(source.id)
        try {
            val new = withTimeout(WAIT_MS) { load(source) }
            if (new.isEmpty()) waitUntil[source.id] = now + EMPTY_MS else kept[source.id] = Kept(new, now)
            new.ifEmpty { last(source.id) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            waitUntil[source.id] = now + FAILED_MS
            last(source.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e is OutOfMemoryError) throw e
            waitUntil[source.id] = now + FAILED_MS
            last(source.id)
        }
    }

    private suspend fun load(source: CatalogueSource): List<Row> {
        val home = when (source) {
            is HttpSource -> source.getHomeUrl()
            is JsSource -> source.baseUrl
            else -> return emptyList()
        }.trimEnd('/') + "/"
        // the books it gave us show what its links look like, and how it saves them
        val known = FirstPages.popular(source).mangas
        // a few add-ons keep something extra with each book that a page can't tell us: those would open broken
        if (known.any { it.memo.isNotEmpty() }) return emptyList()
        val pairs = known.mapNotNull { m -> source.getMangaUrlOrNull(m)?.let { m.url to it } }
        val save = MugiBookAddress.learn(pairs) ?: return emptyList()

        val request = if (source is HttpSource) GET(home, source.headers) else GET(home)
        val client = if (source is HttpSource) source.client else Injekt.get<NetworkHelper>().client
        val html = client.newCall(request).awaitSuccess().use { r ->
            val type = r.header("Content-Type").orEmpty()
            if (type.isNotEmpty() && "html" !in type) return emptyList()
            r.peekBody(BIG).string()
        }
        val found = MugiFrontRows.read(html, home, pairs.map { it.second })
        if (found.isEmpty()) return emptyList()

        // the same book in two rows is saved once
        val byUrl = known.associateBy { it.url }
        val all = found.flatMap { it.books }.distinctBy { it.key }.mapNotNull { b ->
            val address = save(b.url) ?: return@mapNotNull null
            b.key to (
                byUrl[address] ?: SManga.create().apply {
                    url = address
                    title = b.title
                    thumbnail_url = b.cover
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
}
