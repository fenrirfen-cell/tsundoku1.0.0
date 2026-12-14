package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsNone
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.library.model.LibraryManga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Smart Shelves on the Library home (approved Library redesign): chips under Rediscover that narrow the current
 * category's books. Computed on this phone from the library's own numbers (no requests, nothing sent). Shelves with
 * no books hide. Regular Library only: the chips are never shown in the Secret Library, and they only ever see the
 * books the current (regular) view already shows.
 */
enum class MugiShelf(val label: String) {
    NEW_CHAPTERS("New"),
    READY_OFFLINE("Offline"),
    EXPECTED_SOON("Expected soon"),
    ALMOST_FINISHED("Almost finished"),
}

/** The numbers a shelf rule needs, so the rules are plain functions (tested without a database). */
data class ShelfFacts(
    val totalChapters: Long,
    val readCount: Long,
    val lastRead: Long,
    val latestUpload: Long,
    val chapterFetchedAt: Long,
    val nextUpdate: Long,
    val ended: Boolean,
    val downloaded: Int,
)

object MugiShelves {
    const val DAY_MS = 86_400_000L

    /** Which shelves a book is on right now. */
    fun shelvesOf(f: ShelfFacts, now: Long): Set<MugiShelf> = buildSet {
        val unread = f.totalChapters - f.readCount
        val started = f.readCount > 0
        // chapters that arrived after you last read it (you've started it, and there's something unread)
        val newest = maxOf(f.latestUpload, f.chapterFetchedAt)
        if (started && unread > 0 && f.lastRead > 0 && newest > f.lastRead) add(MugiShelf.NEW_CHAPTERS)
        // the app's own estimate of the next update, within a week; never for finished series
        if (!f.ended && f.nextUpdate > now && f.nextUpdate - now <= 7 * DAY_MS) add(MugiShelf.EXPECTED_SOON)
        // downloaded chapters you can read without a connection (only when some are still unread)
        if (f.downloaded > 0 && unread > 0) add(MugiShelf.READY_OFFLINE)
        // started, and at most 3 chapters or 10% left
        if (started && unread > 0 && f.totalChapters > 0 && (unread <= 3 || unread * 10 <= f.totalChapters)) {
            add(MugiShelf.ALMOST_FINISHED)
        }
    }

    fun factsOf(lm: LibraryManga, downloaded: Int): ShelfFacts {
        val st = lm.manga.status
        val ended = st == eu.kanade.tachiyomi.source.model.SManga.COMPLETED.toLong() ||
            st == eu.kanade.tachiyomi.source.model.SManga.PUBLISHING_FINISHED.toLong() ||
            st == eu.kanade.tachiyomi.source.model.SManga.CANCELLED.toLong()
        return ShelfFacts(
            totalChapters = lm.totalChapters, readCount = lm.readCount, lastRead = lm.lastRead,
            latestUpload = lm.latestUpload, chapterFetchedAt = lm.chapterFetchedAt,
            nextUpdate = lm.manga.nextUpdate, ended = ended, downloaded = downloaded,
        )
    }

    /** The shelf picked on the Library home (one at a time; not saved: the Library opens unfiltered). */
    val picked = mutableStateOf<MugiShelf?>(null)

    /** Books on each shelf, for the books the current view shows (filled in the background). */
    val members = mutableStateOf<Map<MugiShelf, Set<Long>>>(emptyMap())

    fun matches(id: Long): Boolean {
        val s = picked.value ?: return true
        return id in members.value[s].orEmpty()
    }

    suspend fun compute(books: List<LibraryManga>, now: Long = System.currentTimeMillis()): Map<MugiShelf, Set<Long>> =
        withContext(Dispatchers.Default) {
            val counts: Map<Long, Int> = runCatching {
                Injekt.get<eu.kanade.tachiyomi.data.download.DownloadManager>()
                    .getDownloadCounts(books.map { it.manga })
            }.getOrDefault(emptyMap())
            val out = HashMap<MugiShelf, MutableSet<Long>>()
            val dl: Map<Long, Int> = counts
            books.forEach { b ->
                shelvesOf(factsOf(b, dl[b.manga.id] ?: 0), now).forEach { out.getOrPut(it) { HashSet() } += b.manga.id }
            }
            out
        }
}

/**
 * The chip row: For You first (opens your reading suggestions), then the shelves that have books, each with its
 * count. Tap a shelf to show only its books; tap it again (or "All books") to go back.
 */
@Composable
internal fun MugiShelfChips(books: List<LibraryManga>, accent: Color, modifier: Modifier = Modifier) {
    val key = remember(books) { books.sumOf { (it.manga.id * 31 + it.readCount * 7 + it.totalChapters + it.lastRead / 1000).hashCode().toLong() } }
    LaunchedEffect(key) { MugiShelves.members.value = MugiShelves.compute(books) }
    val members by MugiShelves.members
    val picked by MugiShelves.picked
    // a picked shelf that emptied (you finished the book) lets go, so the page never sits empty
    LaunchedEffect(members, picked) { if (picked != null && members[picked].isNullOrEmpty()) MugiShelves.picked.value = null }
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // design handoff p.12: Rediscover · New · Offline · For You · More (More opens the other shelves in place)
        MugiRediscoverLink(accent, chip = true)
        if (picked != null) ShelfChip("All books", null, selected = false, accent = accent) { MugiShelves.picked.value = null }
        var more by remember { mutableStateOf(false) }
        val main = listOf(MugiShelf.NEW_CHAPTERS, MugiShelf.READY_OFFLINE)
        val extra = listOf(MugiShelf.EXPECTED_SOON, MugiShelf.ALMOST_FINISHED)
        @Composable fun shelf(s: MugiShelf) {
            val n = members[s]?.size ?: 0
            if (n > 0) ShelfChip(s.label, n, selected = picked == s, accent = accent) {
                MugiShelves.picked.value = if (picked == s) null else s
            }
        }
        main.forEach { shelf(it) }
        ShelfChip("For You", null, selected = false, accent = accent) { FenrirReadForYou.show() }
        if (more || picked in extra) extra.forEach { shelf(it) }
        if (extra.any { (members[it]?.size ?: 0) > 0 } && !(more || picked in extra)) {
            ShelfChip("More", null, selected = false, accent = accent) { more = true }
        }
    }
}

@Composable
private fun ShelfChip(label: String, count: Int?, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .then(
                if (selected) Modifier.background(accent.copy(alpha = 0.22f)).border(1.dp, accent, shape)
                else Modifier.background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
                    .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, shape),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = if (count != null) "$label, $count books" else label
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color(0xFFF5F7FA), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (count != null) Text(
            "  $count", color = if (selected) accent else Color(0xFFB9BEC9), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        )
    }
}

/**
 * Browse · Updates · History (design handoff p.12): the Library's shortcuts under its title. Updates shows how many
 * books have new chapters since you last read them (the same count as the New shelf), when there are any.
 */
@Composable
internal fun MugiLibraryShortcuts(modifier: Modifier = Modifier) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val members by MugiShelves.members
    val updates = members[MugiShelf.NEW_CHAPTERS]?.size ?: 0
    val accent = Color(0xFF7DD3FC)
    fun open(tab: eu.kanade.tachiyomi.ui.home.HomeScreen.Tab) {
        scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(tab) }
    }
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShortcutChip("Browse", androidx.compose.material.icons.Icons.Outlined.Explore, null, accent) { open(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse()) }
        ShortcutChip("Updates", androidx.compose.material.icons.Icons.Outlined.NotificationsNone, updates.takeIf { it > 0 }, accent) { open(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Updates) }
        ShortcutChip("History", androidx.compose.material.icons.Icons.Outlined.History, null, accent) { open(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.History) }
    }
}

@Composable
private fun ShortcutChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int?, accent: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.heightIn(min = 44.dp).clip(shape)
            .background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
            .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (count != null) "$label, $count" else label }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = Color(0xFFF5F7FA), modifier = Modifier.size(18.dp))
        Text("  $label", color = Color(0xFFF5F7FA), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (count != null) Text(
            " $count", color = Color(0xFF06222E), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(50)).background(accent).padding(horizontal = 7.dp, vertical = 1.dp),
        )
    }
}
