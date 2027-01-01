package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.more.MugiDiscovery
import eu.kanade.presentation.more.MugiSourceFind
import eu.kanade.presentation.more.sourceWork
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiHomeMix
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfFill
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTaste
import eu.kanade.tachiyomi.voyage.MugiReadingStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Books picked for you on Home (owner, Dec 30), only ones your plugins can open: what readers of your books also liked
 * (AniList), and what your plugins have in the genres you read most. Books kept private never count.
 */
internal object MugiForYou {
    /** [like]: the book of yours a row is about; null = the first row, picked from everything. [genre]: what its list is asked for. */
    class Row(val id: String, val like: MugiReadingStats.Book?, val genre: String?, val books: List<MugiShelfBook>)

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_for_you"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** Not for you, or read already: never picked again. */
    val no = mutableStateOf(prefs()?.getStringSet("no", emptySet()).orEmpty().toSet())

    fun never(book: Manga) {
        no.value = no.value + MugiRowPlan.same(book.title)
        prefs()?.edit()?.putStringSet("no", no.value)?.apply()
    }

    private val rows = mutableStateMapOf<Boolean, List<Row>>()
    private val at = HashMap<Boolean, Pair<List<Long>, Long>>()
    private val busy = Mutex()
    private const val KEEP_MS = 30 * 60_000L

    /** Nothing while your books are kept closed. */
    fun rows(novels: Boolean): List<Row> = if (MugiTaste.now.value.tags.isEmpty()) emptyList() else rows[novels].orEmpty()
        .map { r -> Row(r.id, r.like, r.genre, r.books.filter { MugiRowPlan.same(it.manga.title) !in no.value }) }.filter { it.books.size > 2 }

    suspend fun load(ids: List<Long>, novels: Boolean, again: Boolean = false) = busy.withLock {
        MugiTaste.load(again)
        val taste = MugiTaste.now.value
        if (taste.tags.isEmpty() || ids.isEmpty()) return@withLock
        val now = System.currentTimeMillis()
        if (!again && at[novels]?.let { it.first == ids && now - it.second < KEEP_MS } == true) return@withLock
        withContext(Dispatchers.IO) {
            val from = ids.take(5)
            // 1. your genres, from your plugins: here first
            val lists = coroutineScope { from.map { async { MugiShelfFill.list(it, Kind.FORYOU).books } }.awaitAll() }
            val picks = MugiHomeMix.mixed(lists, HashSet(), 24, least = 1)
            show(novels, Row("foryou", null, null, picks))
            // 2. like the two books you're in
            taste.last.filter { it.book.novel == novels }.take(2).forEachIndexed { i, n -> like(n.book, from, taste.tags)?.let { show(novels, it.let { r -> Row("like$i", r.like, r.genre, r.books) }) } }
            if (picks.isNotEmpty()) at[novels] = ids to now
            // 3. what readers of your books also liked, once one of your plugins turns out to have it
            liked(ids, novels, picks)
        }
    }

    private fun show(novels: Boolean, row: Row) {
        val had = rows[novels].orEmpty()
        rows[novels] = (had.filter { it.id != row.id } + row).sortedBy { listOf("foryou", "like0", "like1").indexOf(it.id) }
    }

    /** Books with the same two genres as one of yours; with one when there aren't enough. */
    private suspend fun like(book: MugiReadingStats.Book, ids: List<Long>, mine: List<String>): Row? {
        val m = Injekt.get<GetManga>().await(book.id) ?: return null
        val tags = MugiTaste.yoursFirst(MugiBookFacts.tagsOf(m, book.novel), mine) { it }.take(2)
        if (tags.isEmpty()) return null
        for (t in listOf(tags.joinToString(MugiShelfFill.AND), tags[0]).distinct()) {
            val lists = coroutineScope { ids.map { async { MugiTaste.fresh(MugiShelfFill.list(it, Kind.GENRES, t).books) } }.awaitAll() }
            val own = setOf(MugiRowPlan.same(book.title))
            val books = MugiHomeMix.mixed(lists, own.toHashSet(), 24, least = 4)
            if (books.size >= 6 || (t == tags[0] && books.isNotEmpty())) return Row("", book, t, books)
        }
        return null
    }

    private suspend fun liked(ids: List<Long>, novels: Boolean, picks: List<MugiShelfBook>) {
        try {
            val context = Injekt.get<android.app.Application>()
            val found = MugiDiscovery.refresh(context) ?: return
            val best = found.recommended.filter { !it.isAnime && (it.kind == "Light novel") == novels }.take(14)
            val have = ArrayList<MugiShelfBook>()
            for (c in best) {
                val work = sourceWork(context, c.title, c.aniListId, c.ref, novels, c.status)
                val r = MugiSourceFind.check(context, work, deep = false)
                if (r.state != MugiSourceFind.State.FOUND) continue
                val book = MugiSourceFind.openableMangaId(r)?.let { Injekt.get<GetManga>().await(it) }?.takeIf { it.source in ids } ?: continue
                val from = c.because.firstOrNull()?.let { Injekt.get<GetManga>().await(it) }?.title
                have += MugiTaste.fresh(listOf(MugiShelfBook(book, why = from?.let { "Like $it" })))
                val names = have.map { MugiRowPlan.same(it.manga.title) }.toSet()
                show(novels, Row("foryou", null, null, have.toList() + picks.filter { MugiRowPlan.same(it.manga.title) !in names }))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // AniList didn't answer: the plugins' own picks stay
        }
    }
}

/** Holding a picked book: save it, or say it isn't for you. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiForYouSheet(book: Manga, novel: Boolean, on: Screen, push: (Screen) -> Unit, onDone: () -> Unit) {
    var adding by remember { mutableStateOf<MugiAdding?>(null) }
    adding?.let {
        MugiAddBook(it, on, push)
        return
    }
    val ink = Color(0xFFF5F6F8)
    val soft = Color(0xFFB4B5BA)
    ModalBottomSheet(onDismissRequest = onDone, containerColor = MugiIslandLook.Sheet, contentColor = ink) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 26.dp)) {
            Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(58.dp, 82.dp).clip(RoundedCornerShape(11.dp)))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(book.title, color = ink, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val tags = MugiBookFacts.tagsOf(book, novel).take(3)
                    if (tags.isNotEmpty()) Text(tags.joinToString(" · "), color = soft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Choice(Icons.Outlined.Add, "Save it", "Goes on the right shelf by itself") { adding = MugiAdding(book) }
            Choice(Icons.Outlined.Close, "Not for me", "It won't be picked again") { MugiForYou.never(book); onDone() }
            Choice(Icons.Outlined.Check, "I read it already", "It won't be picked again") { MugiForYou.never(book); onDone() }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, name: String, line: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = Color(0xFFF5F6F8), modifier = Modifier.size(22.dp)) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(name, color = Color(0xFFF5F6F8), fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
            Text(line, color = Color(0xFFB4B5BA), fontSize = 13.5.sp)
        }
    }
}

/** Holding a book that isn't on this plugin: where to read it, or never again. */
@Composable
internal fun MugiExtraSheet(book: Manga, onFind: () -> Unit, onDone: () -> Unit) = eu.kanade.presentation.library.components.MugiGlassSheet(onDone) {
    val g = eu.kanade.presentation.components.MugiGlass
    Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(book.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(58.dp, 82.dp).clip(RoundedCornerShape(11.dp)))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(book.title, color = g.ink, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            MugiBookFacts.of(book.title, book.isNovel)?.let { f ->
                Text(listOfNotNull(f.author, f.score?.let { "$it%" }, f.status).joinToString(" · "), color = g.soft, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
    eu.kanade.presentation.library.components.MugiSheetRow("Find where to read it", arrow = true) { onDone(); onFind() }
    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
    eu.kanade.presentation.library.components.MugiSheetRow("Not for me") { MugiForYou.never(book); onDone() }
}
