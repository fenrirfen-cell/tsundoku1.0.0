package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import kotlinx.coroutines.sync.Mutex

/** The book of "Surprise me", kept while you go around the app. */
@Stable
internal class MugiSurprise private constructor(private val ids: List<Long>, private val novel: Boolean) {
    var book by mutableStateOf<MugiShelfBook?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var none by mutableStateOf(false)
        private set
    private var asked: String? = null
    private val pool = ArrayList<MugiShelfBook>()
    private val shown = HashSet<Long>()
    private val one = Mutex()

    suspend fun start(wish: MugiWish) {
        if (asked == wish.text && book != null) return
        asked = wish.text
        pool.clear()
        none = false
        another(wish)
    }

    suspend fun another(wish: MugiWish) {
        if (ids.isEmpty() || !one.tryLock()) return
        busy = true
        try {
            // not only the famous ones: a page from further down the list too
            repeat(3) { n ->
                if (pool.size < 4) {
                    val id = ids.random()
                    val page = if (n == 2) 1 else (1..6).random()
                    val p = if (wish.empty) MugiShelfFill.list(id, Kind.POPULAR, null, page) else MugiShelfFill.list(id, Kind.GENRES, wish.copy(order = MugiOrder.POPULAR).text, page)
                    pool += MugiTaste.fresh(p.books).filter { it.manga.id !in shown && !it.manga.favorite }
                }
            }
            val mine = MugiTaste.now.value.tags.take(6).map { it.lowercase() }
            val near = pool.filter { b -> MugiBookFacts.tagsOf(b.manga, novel).any { it.lowercase() in mine } }
            val next = near.ifEmpty { pool }.randomOrNull()
            if (next == null) none = book == null else {
                pool.remove(next)
                shown += next.manga.id
                book = next
                MugiBookFacts.ask(listOf(next.manga.title), novel)
            }
        } finally {
            busy = false
            one.unlock()
        }
    }

    companion object {
        const val NAME = "Surprise me"
        private val kept = HashMap<String, MugiSurprise>()
        fun of(ids: List<Long>, novel: Boolean): MugiSurprise = synchronized(kept) { kept.getOrPut("$novel$ids") { MugiSurprise(ids, novel) } }
    }
}
