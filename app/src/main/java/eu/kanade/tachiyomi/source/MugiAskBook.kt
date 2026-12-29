package eu.kanade.tachiyomi.source

import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * The one way to ask a source about a book (owner, Dec 29: descriptions only came after opening the book).
 *
 * Extensions made for version 1.6 only answer [Source.getMangaUpdate]; the older getMangaDetails / getChapterList throw
 * there. For older extensions and novel plugins getMangaUpdate asks the old ones by itself, so it works for all.
 *
 * Those extensions also refuse a second question about the same book while the first is on its way. So it's one at a time
 * for each book, and the book's own page goes first: a card that was asking lets go.
 */
object MugiAskBook {
    private class Turn {
        val lock = Mutex()
        var waiting = 0

        @Volatile var quiet: Job? = null
    }

    private val turns = HashMap<String, Turn>()

    suspend fun details(source: Source, manga: SManga): SManga =
        one(source.id, manga.url, front = false) { source.getMangaUpdate(manga, emptyList(), fetchDetails = true, fetchChapters = false).manga }

    suspend fun chapters(source: Source, manga: SManga): List<SChapter> =
        one(source.id, manga.url, front = false) { source.getMangaUpdate(manga, emptyList(), fetchDetails = false, fetchChapters = true).chapters }

    /** [front]: someone is waiting for this on the book's page; a quiet question about the same book stops. */
    suspend fun <T> one(source: Long, url: String, front: Boolean, ask: suspend () -> T): T {
        val key = "$source|$url"
        val turn = synchronized(turns) { turns.getOrPut(key) { Turn() }.also { it.waiting++ } }
        try {
            if (front) turn.quiet?.cancel()
            return turn.lock.withLock {
                if (front) {
                    ask()
                } else {
                    supervisorScope {
                        val job = async { ask() }
                        turn.quiet = job
                        try {
                            job.await()
                        } catch (e: CancellationException) {
                            currentCoroutineContext().ensureActive()
                            throw IOException("The book's page is asking", e)
                        } finally {
                            turn.quiet = null
                        }
                    }
                }
            }
        } finally {
            synchronized(turns) { if (--turn.waiting == 0) turns.remove(key) }
        }
    }
}
