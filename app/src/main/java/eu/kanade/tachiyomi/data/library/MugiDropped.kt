package eu.kanade.tachiyomi.data.library

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.mugi.MugiProfileData
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Books you dropped, and books you're taking a break from (owner, Dec 29). A dropped book stays yours, with your place, but
 * leaves the Library's shelves, Continue Reading and the checks for new chapters. Kept by source and link, so it survives
 * new ids; in the backup it travels with the book ([encode]), so a private book's reasons never land in an ordinary backup.
 */
object MugiDropped {
    data class Mark(val broke: Boolean, val at: Long, val chapter: String? = null, val tags: List<String> = emptyList(), val note: String = "")

    /** The reasons shown first, and the rest (owner-approved words). */
    val First = listOf("Slow", "Lost interest", "Repetitive", "Characters", "Writing", "Translation")
    val More = listOf("Boring", "Confusing", "Too dark", "Bad ending", "Art", "Updates too slow")

    private fun prefs() = runCatching { MugiProfileData.prefs(Injekt.get<android.app.Application>(), MugiProfileData.DROPPED) }.getOrNull()
    private fun key(source: Long, url: String) = "b|$source|$url"

    private val marks = mutableStateMapOf<String, Mark>().apply {
        prefs()?.all.orEmpty().forEach { (k, v) -> if (k.startsWith("b|")) (v as? String)?.let(::decode)?.let { put(k, it) } }
    }

    /** Goes up with every change, for lists that are worked out outside of compose. */
    var version by mutableStateOf(0)
        private set

    /** Your own reasons, newest first. */
    var own by mutableStateOf(prefs()?.getString("own", null)?.split("\n").orEmpty().filter { it.isNotBlank() })
        private set

    fun addOwn(word: String) {
        val w = word.trim().replace("\n", " ").take(24)
        if (w.isEmpty() || (First + More + own).any { it.equals(w, true) }) return
        own = (listOf(w) + own).take(20)
        prefs()?.edit()?.putString("own", own.joinToString("\n"))?.apply()
    }

    fun of(source: Long, url: String): Mark? = marks[key(source, url)]
    fun of(book: Manga): Mark? = of(book.source, book.url)
    fun isDropped(book: Manga): Boolean = of(book)?.broke == false
    fun onBreak(book: Manga): Boolean = of(book)?.broke == true
    val any: Boolean get() = marks.isNotEmpty()

    fun set(source: Long, url: String, mark: Mark?) {
        val k = key(source, url)
        if (mark == null) marks.remove(k) else marks[k] = mark
        prefs()?.edit()?.apply { if (mark == null) remove(k) else putString(k, encode(mark)) }?.apply()
        version++
    }

    fun set(book: Manga, mark: Mark?) = set(book.source, book.url, mark)

    /** Marks it now; the reasons can come after. */
    suspend fun mark(book: Manga, broke: Boolean) {
        val place = place(book)
        withContext(Dispatchers.Main) { set(book, Mark(broke, System.currentTimeMillis(), place)) }
    }

    /** "34": the furthest chapter you read. */
    private suspend fun place(book: Manga): String? = withContext(Dispatchers.IO) {
        runCatching { Injekt.get<GetChaptersByMangaId>().await(book.id).filter { it.read && it.chapterNumber >= 0 }.maxOfOrNull { it.chapterNumber } }.getOrNull()
            ?.let { n -> if (n % 1.0 == 0.0) n.toLong().toString() else n.toString() }
    }

    fun encode(m: Mark): String = JSONObject().put("b", m.broke).put("at", m.at).put("ch", m.chapter ?: "").put("t", JSONArray(m.tags)).put("n", m.note).toString()

    fun decode(s: String): Mark? = runCatching {
        val o = JSONObject(s)
        val t = o.optJSONArray("t")
        Mark(o.getBoolean("b"), o.getLong("at"), o.optString("ch").ifEmpty { null }, (0 until (t?.length() ?: 0)).map { t!!.getString(it) }, o.optString("n"))
    }.getOrNull()
}

/** The one mark a cover wears outside your Library (owner-approved, Dec 29). */
object MugiCoverMarks {
    enum class Mark(val word: String) { DROPPED("Dropped"), FINISHED("Finished"), BREAK("On a break"), NEW("new"), CAUGHT_UP("Caught up"), READING("Reading"), NOT_STARTED("Not started"), SAVED("In Library") }

    private fun prefs() = runCatching { MugiProfileData.prefs(Injekt.get<android.app.Application>(), "mugi_home") }.getOrNull()
    var on by mutableStateOf(prefs()?.getBoolean("cover_marks", true) ?: true)
        private set

    fun turn(on: Boolean) {
        this.on = on
        prefs()?.edit()?.putBoolean("cover_marks", on)?.apply()
    }

    private val words = mutableStateOf<Map<Long, String>>(emptyMap())
    private val elsewhere = mutableStateOf<Map<String, String>>(emptyMap())
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun key(book: Manga): String? = Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(book.source)
        ?.let { (if (it.isNovelSource) "n|" else "m|") + eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.same(book.title) }

    /**
     * The same book, saved from another source of yours (in the picture the owner approved): exactly the same name, and a
     * novel never counts for a manga. Private books are never in here, and nothing is said while the Library is closed.
     */
    fun ofOther(book: Manga): String? {
        if (!on || eu.kanade.tachiyomi.vault.Vault.hidesLibraryMarks()) return null
        watch()
        if (elsewhere.value.isEmpty()) return null
        return key(book)?.let { elsewhere.value[it] }
    }

    /** Pure (tested): when the same book is saved twice, the copy you read the most speaks for it. */
    fun byName(books: List<Triple<String, Long, String>>): Map<String, String> =
        books.groupBy { it.first }.mapValues { (_, same) -> same.maxBy { it.second }.third }

    /** Pure (tested): the first that fits. "Finished" only when the story really ended, not when it was cancelled. */
    fun decide(mark: MugiDropped.Mark?, total: Long, read: Long, ended: Boolean, newSinceRead: Boolean): String = when {
        mark?.broke == false -> Mark.DROPPED.word
        total > 0 && read >= total && ended -> Mark.FINISHED.word
        mark != null -> Mark.BREAK.word
        read > 0 && newSinceRead && total - read in 1..20 -> "${total - read} ${Mark.NEW.word}"
        total > 0 && read >= total -> Mark.CAUGHT_UP.word
        read > 0 -> Mark.READING.word
        else -> Mark.NOT_STARTED.word
    }

    /** Pure (tested): on Home and in the sources what matters about a book you haven't started is that it's yours. */
    fun outside(word: String): String = if (word == Mark.NOT_STARTED.word) Mark.SAVED.word else word

    /** On a cover in your Library: every book says where you are with it (owner, Dec 29). */
    fun inLibrary(b: LibraryManga): String? {
        @Suppress("UNUSED_EXPRESSION") MugiDropped.version
        return if (on) word(b) else null
    }

    private fun word(b: LibraryManga) = decide(
        MugiDropped.of(b.manga), b.totalChapters, b.readCount,
        ended = b.manga.status == SManga.COMPLETED.toLong() || b.manga.status == SManga.PUBLISHING_FINISHED.toLong(),
        newSinceRead = b.lastRead > 0 && b.chapterFetchedAt > b.lastRead,
    )

    /** For a saved book; the plain word until the Library was read once. */
    fun of(id: Long): String {
        watch()
        @Suppress("UNUSED_EXPRESSION") MugiDropped.version
        return words.value[id] ?: Mark.SAVED.word
    }

    @OptIn(FlowPreview::class)
    private fun watch() {
        if (job != null) return
        job = scope.launch {
            runCatching {
                kotlinx.coroutines.flow.combine(Injekt.get<GetLibraryManga>().subscribe(), androidx.compose.runtime.snapshotFlow { MugiDropped.version }) { all, _ -> all }
                    .debounce(300).collect { all ->
                        val mine = all.associate { it.id to outside(word(it)) }
                        val names = byName(all.filterNot { eu.kanade.tachiyomi.vault.Vault.isPrivate(it.id) }.mapNotNull { b -> key(b.manga)?.let { Triple(it, b.readCount, mine.getValue(b.id)) } })
                        withContext(Dispatchers.Main) { words.value = mine; elsewhere.value = names }
                    }
            }
            job = null
        }
    }
}
