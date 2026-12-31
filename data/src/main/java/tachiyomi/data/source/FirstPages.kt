package tachiyomi.data.source

import eu.kanade.tachiyomi.network.interceptor.InteractiveRateLimitBypass
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.MangasPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * The first page of a source's Popular and Latest, asked for once and shared (owner, Dec 28: sources and plugins got slow).
 * Home asked for a list, and opening that source asked for the same list again: many sites only take one question every few
 * seconds, so the second one stood in line. Whoever comes second now gets the same answer, also while it's still on its way.
 *
 * You're looking at these lists, so they skip the app's own pause between requests (3-4 s for novels) like opening a book
 * does. A pause the extension itself asks for stays.
 */
object FirstPages {
    /** How long an answer is shared. */
    const val KEEP_MS = 5 * 60_000L

    /** A question this old is stuck: the next one asks again instead of waiting for it. */
    private const val STUCK_MS = 30_000L

    private class Entry(val source: Source, val asked: Long) {
        lateinit var page: Deferred<MangasPage>

        /** 0 until it's here. */
        @Volatile var came = 0L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val entries = HashMap<String, Entry>()

    /** The site of a source, for the pause between requests (set once by the app). */
    @Volatile var hostOf: (Source) -> String? = { null }

    /** Hears how opening a source went (its popular list): id, how long, and what went wrong. */
    @Volatile var heard: (Long, Long, Throwable?) -> Unit = { _, _, _ -> }

    /** For tests. */
    internal var clock: () -> Long = System::currentTimeMillis

    suspend fun popular(source: Source): MangasPage = get(source, "${source.id}P") { source.getPopularManga(1) }

    /**
     * Another first page, like a genre's: For you, "Because you read" and the genres row often want the same one at the same
     * moment (seen Dec 31: three times in a row for one page).
     */
    suspend fun other(source: Source, what: String, ask: suspend () -> MangasPage): MangasPage = get(source, "${source.id}:$what", ask)

    suspend fun latest(source: Source): MangasPage = get(source, "${source.id}L") { source.getLatestUpdates(1) }

    /** How long the popular list took, if it came by itself lately: a health check needn't ask again. */
    fun popularTook(id: Long): Long? = synchronized(entries) { entries["${id}P"] }
        ?.takeIf { it.came > 0 && clock() - it.came < KEEP_MS }?.let { it.came - it.asked }

    /** Asked for new ones: of one source, or of all. */
    fun forget(id: Long? = null) = synchronized(entries) {
        if (id == null) {
            entries.clear()
        } else {
            entries.remove("${id}P")
            entries.remove("${id}L")
            entries.keys.removeAll { it.startsWith("$id:") }
        }
        Unit
    }

    private suspend fun get(source: Source, key: String, ask: suspend () -> MangasPage): MangasPage {
        // files on this phone (no site): always read again
        val host = hostOf(source) ?: return ask()
        val entry = synchronized(entries) {
            val now = clock()
            entries.entries.removeAll { (k, e) -> ':' in k && !usable(e, now) }
            entries[key]?.takeIf { it.source === source && usable(it, now) } ?: Entry(source, now).also { e ->
                e.page = scope.async(start = CoroutineStart.LAZY) {
                    try {
                        val page = InteractiveRateLimitBypass.bypassing(host) { ask() }
                        // an empty answer isn't kept
                        if (page.mangas.isEmpty()) drop(key, e) else e.came = clock()
                        // an empty one says nothing about the source
                        if (key.endsWith("P") && page.mangas.isNotEmpty()) heard(source.id, clock() - now, null)
                        page
                    } catch (t: Throwable) {
                        drop(key, e)
                        if (key.endsWith("P") && t !is kotlinx.coroutines.CancellationException) heard(source.id, clock() - now, t)
                        throw t
                    }
                }
                entries[key] = e
            }
        }
        // goes on when the one who asked leaves, so coming back finds it
        entry.page.start()
        return entry.page.await()
    }

    private fun usable(e: Entry, now: Long) = if (e.came > 0) now - e.came < KEEP_MS else now - e.asked < STUCK_MS

    private fun drop(key: String, e: Entry) {
        synchronized(entries) { if (entries[key] === e) entries.remove(key) }
    }
}
