package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import eu.kanade.tachiyomi.ui.browse.MugiShelfPage
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The books of a row while you swipe (owner, Dec 30: some rows ended after two swipes, because a site's front page only had
 * six). Near the end the next page of the same list is asked for, until the plugin has no more.
 */
internal class MugiFeed(val books: List<MugiShelfBook>?, val end: Boolean, val turn: Int, val more: suspend () -> Unit) {
    companion object {
        private val kept = object : LinkedHashMap<String, MugiShelfPage>(48, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MugiShelfPage>) = size > 40
        }

        @Composable
        fun of(shelf: MugiShelf): MugiFeed {
            val books = shelf.books
            if (books.isNullOrEmpty() || shelf.ids.isEmpty()) return MugiFeed(books, true, 0) {}
            val key = "${shelf.name}|${shelf.kind}|${shelf.genre}|${shelf.ids}|${books.size}|" + books.take(3).joinToString { "${it.manga.id}" }
            val page = remember(key) { synchronized(kept) { kept.getOrPut(key) { MugiShelfPage(shelf.kind, shelf.ids, shelf.genre).apply { start(books) } } } }
            // one that didn't answer stops here; coming back to the row tries again
            // "Not for me" takes it away at once
            val left = if (shelf.kind == Kind.FORYOU || shelf.kind == Kind.GENRES) page.books.filter { MugiRowPlan.same(it.manga.title) !in eu.kanade.tachiyomi.ui.browse.MugiForYou.no.value } else page.books
            // the site can't always leave a tag out: a book goes as soon as its tags are known
            val no = if (shelf.kind == Kind.GENRES) MugiWish.read(shelf.genre).copy(with = emptyList()).takeIf { it.without.isNotEmpty() } else null
            val kept = if (no == null) left else left.filter { no.allows(MugiBookFacts.tagsOf(it.manga, true)) && no.allows(MugiBookFacts.tagsOf(it.manga, false)) }
            return MugiFeed(kept, page.end || page.failed, page.next) { page.more() }
        }
    }
}

/** Genres for a plugin without a genre list: the ones its own books have (owner, Dec 30: Genres on almost every plugin). */
internal class MugiOwnTags private constructor(private val source: Long) {
    val books = mutableStateListOf<MugiShelfBook>()
    var end by mutableStateOf(false)
        private set
    var next by mutableStateOf(1)
        private set
    private val seen = HashSet<Long>()
    private val busy = Mutex()

    fun with(more: List<MugiShelfBook>) {
        books += more.filter { seen.add(it.manga.id) }
    }

    suspend fun more(novel: Boolean) {
        if (end || !busy.tryLock()) return
        try {
            val p = MugiShelfFill.list(source, Kind.POPULAR, null, next)
            with(p.books)
            withTimeoutOrNull(20_000) { MugiBookFacts.ask(p.books.map { it.manga.title }, novel) }
            next++
            if (!p.next || !p.ok || next > MOST) end = true
        } finally {
            busy.unlock()
        }
    }

    /** The ones on at least two books, the most first. */
    fun names(novel: Boolean): List<String> = count(books.map { MugiBookFacts.tagsOf(it.manga, novel) })

    companion object {
        private const val MOST = 12
        private val kept = HashMap<Long, MugiOwnTags>()
        fun of(source: Long): MugiOwnTags = synchronized(kept) { kept.getOrPut(source) { MugiOwnTags(source) } }

        /** Pure (tested). */
        fun count(books: List<List<String>>): List<String> {
            val n = LinkedHashMap<String, Pair<String, Int>>()
            books.forEach { b -> b.distinctBy { it.lowercase() }.forEach { t -> n[t.lowercase()] = t to ((n[t.lowercase()]?.second ?: 0) + 1) } }
            return n.values.filter { it.second > 1 }.sortedByDescending { it.second }.map { it.first }.take(40)
        }
    }
}
