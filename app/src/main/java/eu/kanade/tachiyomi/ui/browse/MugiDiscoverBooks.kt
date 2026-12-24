package eu.kanade.tachiyomi.ui.browse

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import eu.kanade.presentation.library.components.MugiSourcePause
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.isNovelSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mihon.domain.manga.model.toDomainManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Browse › Discover › Popular and Latest (owner, Dec 24): the first books of each source you ask for, a few sources at a
 * time. Kept for a quarter of an hour, so going back and forth doesn't ask the sources again.
 */
internal object MugiDiscoverBooks {
    sealed interface Row {
        data object Loading : Row
        data class Books(val books: List<Manga>, val at: Long) : Row
        /** The source is down, slow, or has nothing here. */
        data class Nothing(val why: String, val at: Long) : Row
    }

    private const val KEEP_MS = 15 * 60_000L
    private const val WAIT_MS = 25_000L
    const val SHOWN = 12
    /** At most this many sources; "See all" and Sources have the rest. */
    const val SOURCES = 8

    /** By source and by list ("12L" = source 12, Latest). */
    val rows = mutableStateMapOf<String, Row>()
    fun key(source: Long, latest: Boolean) = "$source" + if (latest) "L" else "P"

    private fun old(row: Row?, now: Long): Boolean = when (row) {
        null, Row.Loading -> true
        is Row.Books -> now - row.at > KEEP_MS
        is Row.Nothing -> now - row.at > 60_000
    }

    /** Goes up when you ask for a refresh; the page then loads what it shows. */
    val round = mutableIntStateOf(0)

    fun again() {
        rows.clear()
        round.intValue++
    }

    /** Leaving the page stops it; what isn't there yet starts again next time. */
    suspend fun load(sources: List<Long>, latest: Boolean) = coroutineScope {
        val now = System.currentTimeMillis()
        val need = sources.filter { old(rows[key(it, latest)], now) }
        need.forEach { if (rows[key(it, latest)] !is Row.Books) rows[key(it, latest)] = Row.Loading }
        val few = Semaphore(3)
        need.map { id -> async { few.withPermit { rows[key(id, latest)] = fetch(id, latest) } } }.awaitAll()
        Unit
    }

    private suspend fun fetch(id: Long, latest: Boolean): Row = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val source = Injekt.get<SourceManager>().get(id) as? CatalogueSource ?: return@withContext Row.Nothing("Not installed", now)
        if (id in MugiSourcePause.pausedIds()) return@withContext Row.Nothing("Not working right now", now)
        try {
            val page = withTimeout(WAIT_MS) { if (latest) source.getLatestUpdates(1) else source.getPopularManga(1) }
            val books = page.mangas.map { it.toDomainManga(id, source.isNovelSource()) }.distinctBy { it.url }.take(SHOWN)
                .let { Injekt.get<NetworkToLocalManga>()(it) }
            MugiSourcePause.recordSuccess(id)
            if (books.isEmpty()) Row.Nothing("Nothing here right now", now) else Row.Books(books, now)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Row.Nothing("Took too long to answer", now)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Row.Nothing("Didn't load", now)
        } catch (e: LinkageError) {
            // an extension too old for this app
            Row.Nothing("Didn't load", now)
        }
    }
}
