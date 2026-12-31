package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateOf
import eu.kanade.tachiyomi.ui.browse.MugiForYou
import eu.kanade.tachiyomi.vault.Vault
import eu.kanade.tachiyomi.voyage.MugiReadingStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What you read most, from the books in your Library (owner, Dec 30: picks for you). Never leaves the phone. */
internal object MugiTaste {
    /** [tags]: your genres, the most first. [last]: the books you're in, the newest first. [begun]: every book you opened. */
    class Taste(val tags: List<String>, val last: List<MugiReadingStats.Now>, val begun: Set<Long> = emptySet())

    private val None = Taste(emptyList(), emptyList())
    val now = mutableStateOf(None)
    private var at = 0L
    private const val KEEP_MS = 10 * 60_000L

    suspend fun load(again: Boolean = false) = withContext(Dispatchers.IO) {
        // nothing about your books while they're kept closed
        if (Vault.readHidden() || Vault.hidesLibraryMarks() || Vault.currentView().secret) {
            now.value = None
            at = 0L
            return@withContext
        }
        if (!again && System.currentTimeMillis() - at < KEEP_MS) return@withContext
        val all = try {
            MugiReadingStats.load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext
        }
        now.value = Taste(all.genres.sortedByDescending { it.second }.map { it.first }.filter { !notGenre(it) }.take(12), all.nows, all.books.keys)
        at = System.currentTimeMillis()
    }

    private val Kinds = setOf(
        "all", "any", "none", "manga", "manhwa", "manhua", "comic", "comics", "webtoon", "webtoons", "web comic", "webcomic", "novel", "novels", "light novel", "web novel",
        "one shot", "one-shot", "oneshot", "doujinshi", "long strip", "full color", "full colour", "uncensored", "official colored", "ongoing", "completed",
        "adaptation", "anthology", "award winning", "4-koma", "fan colored", "user created",
    )

    /** Pure (tested): says what kind of book it is, or nothing at all, and not what it's about. */
    fun notGenre(name: String): Boolean = name.trim().lowercase().removeSurrounding("<", ">") in Kinds

    /** Pure (tested): the genres you read most first, the rest as they were. */
    fun <T> yoursFirst(all: List<T>, mine: List<String>, name: (T) -> String): List<T> {
        val rank = mine.withIndex().associate { (i, t) -> t.lowercase() to i }
        return all.sortedBy { rank[name(it).lowercase()] ?: Int.MAX_VALUE }
    }

    /** Books you don't have, aren't in and didn't turn down. */
    fun fresh(books: List<MugiShelfBook>): List<MugiShelfBook> {
        val no = MugiForYou.no.value
        val open = now.value.begun
        return books.filter { !it.manga.favorite && it.manga.id !in open && MugiRowPlan.same(it.manga.title) !in no }
    }
}
