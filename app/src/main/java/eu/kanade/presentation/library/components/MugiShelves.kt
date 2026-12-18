package eu.kanade.presentation.library.components

import androidx.compose.ui.graphics.drawOutline
import eu.kanade.presentation.components.mugiDockGlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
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
internal fun MugiShelfChips(books: List<LibraryManga>, accent: Color, modifier: Modifier = Modifier, secret: Boolean = false) {
    val key = remember(books) { books.sumOf { (it.manga.id * 31 + it.readCount * 7 + it.totalChapters + it.lastRead / 1000).hashCode().toLong() } }
    LaunchedEffect(key) { MugiShelves.members.value = MugiShelves.compute(books) }
    val members by MugiShelves.members
    val picked by MugiShelves.picked
    // a picked shelf that emptied (you finished the book) lets go, so the page never sits empty
    LaunchedEffect(members, picked) { if (picked != null && members[picked].isNullOrEmpty()) MugiShelves.picked.value = null }
    // design handoff / prototype: ONE glass rail — Rediscover | New | Offline | For You | More (no counts)
    var more by remember { mutableStateOf(false) }
    MugiGlassRail(modifier, secret) {
        MugiRediscoverLink(accent, chip = true, modifier = Modifier.weight(1.3f), secret = secret)
        RailDivider()
        RailPart("New", picked == MugiShelf.NEW_CHAPTERS, accent, Modifier.weight(0.8f)) {
            MugiShelves.picked.value = if (picked == MugiShelf.NEW_CHAPTERS) null else MugiShelf.NEW_CHAPTERS
        }
        RailDivider()
        RailPart("Offline", picked == MugiShelf.READY_OFFLINE, accent, Modifier.weight(1f)) {
            MugiShelves.picked.value = if (picked == MugiShelf.READY_OFFLINE) null else MugiShelf.READY_OFFLINE
        }
        RailDivider()
        RailPart("For You", false, accent, Modifier.weight(1.1f)) { FenrirReadForYou.show(secret) }
        RailDivider()
        Box(Modifier.weight(0.9f).fillMaxHeight()) {
            val extraOn = picked == MugiShelf.EXPECTED_SOON || picked == MugiShelf.ALMOST_FINISHED
            RailPart("More", extraOn, accent, Modifier.fillMaxSize()) { more = true }
            androidx.compose.material3.DropdownMenu(
                expanded = more, onDismissRequest = { more = false },
                containerColor = eu.kanade.presentation.components.MugiReadGlass.Panel,
                shape = RoundedCornerShape(14.dp),
            ) {
                listOf(MugiShelf.EXPECTED_SOON, MugiShelf.ALMOST_FINISHED).forEach { s ->
                    val n = members[s]?.size ?: 0
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (n > 0) "${s.label}  ·  $n" else s.label, color = if (picked == s) accent else Color(0xFFF5F7FA)) },
                        enabled = n > 0,
                        onClick = { more = false; MugiShelves.picked.value = if (picked == s) null else s },
                    )
                }
                if (picked != null) androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Show all books", color = accent) },
                    onClick = { more = false; MugiShelves.picked.value = null },
                )
            }
        }
    }
}

/** The prototype's clear-glass rail (design.css .rail): pill, thin rim, gradient fill, parts split by thin dividers. */
@Composable
internal fun MugiGlassRail(modifier: Modifier = Modifier, secret: Boolean = false, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val shape = RoundedCornerShape(50)
    // Private Library mode: the same rail in the red island's glass
    // owner design 39362: the island's glass bubble
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).heightIn(min = 48.dp).height(48.dp)
            .mugiIslandBubble(shape, secret)
            .clip(shape),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun RailDivider() {
    Box(Modifier.width(1.dp).height(22.dp).background(Color(0x40B4DFFF)))
}

@Composable
internal fun RailPart(label: String, selected: Boolean, accent: Color, modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, count: Int? = null, onClick: () -> Unit) {
    Row(
        modifier.fillMaxHeight()
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = if (count != null) "$label, $count" else label },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = Color(0xFFF5F7FA), modifier = Modifier.size(18.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
        }
        Text(label, color = if (selected) accent else Color(0xFFE8EEF7), fontSize = 14.sp, maxLines = 1, softWrap = false)
        if (count != null) Text(" $count", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
internal fun MugiLibraryShortcuts(modifier: Modifier = Modifier, secret: Boolean = false) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val members by MugiShelves.members
    val updates = members[MugiShelf.NEW_CHAPTERS]?.size ?: 0
    val accent = if (secret) Color(0xFFFF797D) else Color(0xFF19F4FF)
    fun open(tab: eu.kanade.tachiyomi.ui.home.HomeScreen.Tab) {
        scope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(tab) }
    }
    // prototype: one glass rail — Browse | Updates n | History (red in Private Library mode, where
    // Updates and History list private books only)
    // four parts on a narrow screen (Fold cover): labels only, so "Updates 7" and "Friends" never squeeze
    val friendsShown = !secret && eu.kanade.tachiyomi.EmbeddedHost.friendsAvailable?.invoke() == true
    // owner design 39362: labels only (no icons), like the design
    @Suppress("UNUSED_PARAMETER") fun ic(v: androidx.compose.ui.graphics.vector.ImageVector): androidx.compose.ui.graphics.vector.ImageVector? = null
    MugiGlassRail(modifier, secret) {
        RailPart("Browse", false, accent, Modifier.weight(1f), icon = ic(androidx.compose.material.icons.Icons.Outlined.GridView)) { open(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse()) }
        RailDivider()
        RailPart("Updates", false, accent, Modifier.weight(1.2f), icon = ic(androidx.compose.material.icons.Icons.Outlined.NotificationsNone), count = updates.takeIf { it > 0 }) { open(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Updates) }
        RailDivider()
        RailPart("History", false, accent, Modifier.weight(1f), icon = ic(androidx.compose.material.icons.Icons.Outlined.History)) { open(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.History) }
        // owner Dec 18: Friends joins the rail (experimental; never in the Private Library)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        if (friendsShown) {
            RailDivider()
            RailPart("Friends", false, accent, Modifier.weight(1f), icon = ic(androidx.compose.material.icons.Icons.Outlined.Groups)) {
                generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
                    .filterIsInstance<android.app.Activity>().firstOrNull()
                    ?.let { a -> eu.kanade.tachiyomi.EmbeddedHost.friendsBook?.invoke(a, "home", "", null, "") }
            }
        }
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

/**
 * Library backgrounds (owner Dec 18: "each background in Library matches the island"): the regular Library is the
 * island's navy (the book page's background), the Private Library the red island's dark plum.
 */
object MugiLibraryBg {
    val Normal = Color(0xFF0B1324)
    val Secret = Color(0xFF1A0A11)
    fun of(secret: Boolean) = if (secret) Secret else Normal
}

/** The Library background for what's showing right now (Private Library when it's open and showing private books). */
@Composable
fun mugiLibraryBg(): Color {
    val secret by eu.kanade.tachiyomi.vault.Vault.secretView.collectAsState()
    val open by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    return MugiLibraryBg.of(secret && open)
}

/**
 * Tabs at the top of the Continue Reading card (owner design 39350, Dec 18): Continue · Rediscover · New · For You · ⋯.
 * They do what the old shelf rail under the card did: Continue shows all books (no shelf), Rediscover opens its shelf,
 * New narrows the books to new chapters, For You opens suggestions, and ⋯ holds Offline, Expected soon, Almost
 * finished and the quick Sources sheet. Each tab is 48 dp tall.
 */
@Composable
internal fun MugiShelfTabs(books: List<LibraryManga>, accent: Color, secret: Boolean, onQuickSources: (() -> Unit)?) {
    val key = remember(books) { books.sumOf { (it.manga.id * 31 + it.readCount * 7 + it.totalChapters + it.lastRead / 1000).hashCode().toLong() } }
    LaunchedEffect(key) { MugiShelves.members.value = MugiShelves.compute(books) }
    val members by MugiShelves.members
    val picked by MugiShelves.picked
    LaunchedEffect(members, picked) { if (picked != null && members[picked].isNullOrEmpty()) MugiShelves.picked.value = null }
    var more by remember { mutableStateOf(false) }
    val line = Color(0x26FFFFFF)
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardTab("Continue", picked == null, accent, Modifier.weight(1.15f)) { MugiShelves.picked.value = null }
        Box(Modifier.weight(1.3f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            MugiRediscoverLink(accent, chip = true, modifier = Modifier.fillMaxWidth(), secret = secret, fontSize = 15.sp, textColor = Color(0x9EE8EEF7))
        }
        CardTab("New", picked == MugiShelf.NEW_CHAPTERS, accent, Modifier.weight(0.8f)) {
            MugiShelves.picked.value = if (picked == MugiShelf.NEW_CHAPTERS) null else MugiShelf.NEW_CHAPTERS
        }
        CardTab("For You", false, accent, Modifier.weight(1.1f)) { FenrirReadForYou.show(secret) }
        Box(Modifier.width(48.dp).fillMaxHeight()) {
            val extraOn = picked == MugiShelf.READY_OFFLINE || picked == MugiShelf.EXPECTED_SOON || picked == MugiShelf.ALMOST_FINISHED
            Box(
                Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "More shelves and Sources") { more = true }
                    .semantics { contentDescription = "More: Offline, Expected soon, Almost finished, Sources" },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Rounded.MoreHoriz, contentDescription = null,
                    tint = if (extraOn) accent else Color(0xFFE8EEF7), modifier = Modifier.size(24.dp),
                )
            }
            androidx.compose.material3.DropdownMenu(
                expanded = more, onDismissRequest = { more = false },
                containerColor = eu.kanade.presentation.components.MugiReadGlass.Panel,
                shape = RoundedCornerShape(14.dp),
            ) {
                listOf(MugiShelf.READY_OFFLINE, MugiShelf.EXPECTED_SOON, MugiShelf.ALMOST_FINISHED).forEach { s ->
                    val n = members[s]?.size ?: 0
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (n > 0) "${s.label}  ·  $n" else s.label, color = if (picked == s) accent else Color(0xFFF5F7FA)) },
                        enabled = n > 0,
                        onClick = { more = false; MugiShelves.picked.value = if (picked == s) null else s },
                    )
                }
                if (onQuickSources != null) androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Sources", color = Color(0xFFF5F7FA)) },
                    onClick = { more = false; onQuickSources() },
                )
                if (picked != null) androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Show all books", color = accent) },
                    onClick = { more = false; MugiShelves.picked.value = null },
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(line))
}

@Composable
private fun CardTab(label: String, selected: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight()
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (selected) Color(0xFFF7FBFF) else Color(0x9EE8EEF7), fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, softWrap = false,
        )
        if (selected) Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(width = 28.dp, height = 3.dp)
                .clip(RoundedCornerShape(2.dp)).background(accent),
        )
    }
}

/**
 * Owner design 39362 (Dec 18): the Library page lit like the island — its navy base with a teal light on the left and a
 * violet light on the right (the red island's plum with red and rose lights in the Private Library). Drawn once behind
 * the whole Library so the glass rails and card show it through.
 */
fun Modifier.mugiLibraryGlow(secret: Boolean): Modifier = drawBehind {
    drawRect(MugiLibraryBg.of(secret))
    val teal = if (secret) Color(0xFFFF9AA4) else Color(0xFF19F4FF)
    val violet = if (secret) Color(0xFFFF4D66) else Color(0xFFA293FF)
    fun glow(x: Float, y: Float, r: Float, c: Color, a: Float) {
        val p = androidx.compose.ui.geometry.Offset(size.width * x, size.height * y)
        drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), p, size.width * r), size.width * r, p)
    }
    glow(-0.05f, 0.30f, 0.85f, teal, 0.16f)
    glow(1.05f, 0.55f, 0.95f, violet, 0.20f)
    glow(0.30f, 0.98f, 0.80f, teal, 0.10f)
    glow(0.90f, 0.12f, 0.55f, violet, 0.08f)
}

/**
 * A glass bubble in the island's colours (owner design 39362): see-through body so the page's lights show, a bright
 * cyan-white top edge fading to violet, a soft sheen on the upper half and the island's outer glow. Red in the Private
 * Library.
 */
internal fun Modifier.mugiIslandBubble(shape: androidx.compose.ui.graphics.Shape, secret: Boolean, glow: Boolean = true): Modifier {
    val cyan = if (secret) Color(0xFFFF9AA4) else Color(0xFF6FEBFF)
    val violet = if (secret) Color(0xFFFF4D66) else Color(0xFFA293FF)
    val body = if (secret) Color(0x8C2A0C16) else Color(0x80101C33)
    return this
        .then(if (glow) Modifier.mugiDockGlow(shape, secret) else Modifier)
        .drawWithContent {
            val outline = shape.createOutline(size, layoutDirection, this)
            // body: see-through navy (plum), lit teal at the top and violet at the bottom like the island
            drawOutline(outline, body)
            drawOutline(
                outline,
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to cyan.copy(alpha = 0.12f), 0.4f to Color.Transparent, 0.75f to Color.Transparent, 1f to violet.copy(alpha = 0.14f),
                ),
            )
            // sheen over the upper part
            drawOutline(
                outline,
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.07f), 0.45f to Color.Transparent,
                ),
            )
            drawContent()
            // rim: bright at the top, teal on the left fading to violet on the right
            val w = 1.2.dp.toPx()
            drawOutline(
                outline,
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(cyan.copy(alpha = 0.75f), Color(0xFFCCD8F4).copy(alpha = 0.35f), violet.copy(alpha = 0.65f)),
                    start = androidx.compose.ui.geometry.Offset.Zero,
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height),
                ),
                style = androidx.compose.ui.graphics.drawscope.Stroke(w),
            )
            drawOutline(
                outline,
                androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.White.copy(alpha = 0.45f), 0.18f to Color.Transparent),
                style = androidx.compose.ui.graphics.drawscope.Stroke(w),
            )
        }
}
