package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.MangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse Continue Reading: built from reading history (not only the library), so a book you
 * started from Browse without saving shows up too. One full-width card at a time, swiped by hand
 * (no autoplay, no peek of the next card). Saved books come first (newest first), then unsaved
 * ones. Private Library books, finished books and ones you removed from the list (until you read
 * them again) are left out.
 */
data class ContinueEntry(
    val mangaId: Long,
    val title: String,
    val cover: MangaCover,
    val isNovel: Boolean,
    val saved: Boolean,
    val chapterId: Long,
    val read: Int,
    val total: Int,
    val readAt: Long,
)

/** Titles you removed from Continue Reading (kept until you read them again). */
object MugiContinueHidden {
    private const val PREFS = "mugi_continue"
    private const val KEY = "hidden"
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val state = mutableStateOf(load())

    private fun load(): Map<Long, Long> = prefs()?.getString(KEY, null).orEmpty()
        .split(',').mapNotNull { p -> p.split(':').takeIf { it.size == 2 }?.let { (a, b) -> a.toLongOrNull()?.let { id -> b.toLongOrNull()?.let { id to it } } } }
        .toMap()

    private fun save(m: Map<Long, Long>) {
        state.value = m
        prefs()?.edit()?.putString(KEY, m.entries.joinToString(",") { "${it.key}:${it.value}" })?.apply()
    }

    fun hide(id: Long) = save(state.value + (id to System.currentTimeMillis()))
    fun undo(id: Long) = save(state.value - id)
}

@Composable
internal fun rememberContinueReading(
    kinds: Set<Boolean>?,
    privateOnly: Boolean = false,
    /** Saved books must be in this set (the selected category); null = any saved book. */
    savedIn: Set<Long>? = null,
    /** Unsaved titles are offered (not for custom categories, where membership can't be guessed). */
    allowUnsaved: Boolean = true,
): List<ContinueEntry> {
    val history = remember { Injekt.get<HistoryRepository>().getHistoryGrouped("", 80) }
    val recent by history.collectAsState(initial = null)
    val vaultHidden by eu.kanade.tachiyomi.vault.Vault.hiddenFlow.collectAsState(initial = eu.kanade.tachiyomi.vault.Vault.hiddenIds())
    val removed = MugiContinueHidden.state.value
    val entries by produceState(emptyList<ContinueEntry>(), recent, kinds, vaultHidden, removed, privateOnly, savedIn, allowUnsaved) {
        val list = recent ?: return@produceState
        value = runCatching {
            withContext(Dispatchers.IO) {
                val getChapters = Injekt.get<GetChaptersByMangaId>()
                val getManga = Injekt.get<GetManga>()
                val seen = HashSet<Long>()
                val out = ArrayList<ContinueEntry>()
                val scoped = HashSet<Long>()
                for (h in list.sortedByDescending { it.readAt?.time ?: 0L }) {
                    if (!seen.add(h.mangaId)) continue
                    // Private Library stays private: only shown inside it (privateOnly), never outside
                    if ((h.mangaId in vaultHidden) != privateOnly) continue
                    if (kinds != null && h.isNovel !in kinds) continue
                    val readAt = h.readAt?.time ?: 0L
                    val hiddenAt = removed[h.mangaId]
                    if (hiddenAt != null && readAt <= hiddenAt) continue
                    if (out.size >= 30) break
                    val chapters = runCatching { getChapters.await(h.mangaId, applyScanlatorFilter = true) }.getOrNull() ?: continue
                    val total = chapters.size
                    val read = chapters.count { it.read }
                    if (total > 0 && read >= total) continue // finished
                    val manga = runCatching { getManga.await(h.mangaId) }.getOrNull() ?: continue
                    // the first card comes from your library (the category you're on); the rest follow
                    // History, wherever the book is, so nothing you read recently goes missing
                    if (manga.favorite && (savedIn == null || h.mangaId in savedIn)) scoped.add(h.mangaId)
                    out += ContinueEntry(
                        mangaId = h.mangaId,
                        title = h.title,
                        cover = h.coverData,
                        isNovel = h.isNovel,
                        saved = manga.favorite,
                        chapterId = h.chapterId,
                        read = read,
                        total = total,
                        readAt = readAt,
                    )
                }
                // first: the library book you read most recently; then everything by History (newest first)
                val byTime = out.sortedByDescending { it.readAt }
                val first = byTime.firstOrNull { it.mangaId in scoped }
                if (first == null) byTime else listOf(first) + byTime.filter { it.mangaId != first.mangaId }
            }
        }.getOrDefault(emptyList())
    }
    // Silent Reveal: a conceal drops private cards the same frame (the list itself refreshes after)
    if (privateOnly || vaultHidden.isEmpty()) return entries
    return entries.filter { it.mangaId !in vaultHidden }
}

/** Opens the chapter you were on (the reader keeps the exact page), or the next one if it was done. */
internal suspend fun resumeContinueEntry(context: android.content.Context, e: ContinueEntry): Boolean {
    val next = runCatching {
        withContext(Dispatchers.IO) { Injekt.get<GetNextChapters>().await(e.mangaId, e.chapterId, onlyUnread = false).firstOrNull() }
    }.getOrNull() ?: return false
    context.startActivity(ReaderActivity.newIntent(context, next.mangaId, next.id))
    return true
}

/** Adds a book you've been reading to your library (default category), keeping its progress. */
internal suspend fun saveContinueEntry(e: ContinueEntry) = withContext(Dispatchers.IO) {
    runCatching {
        val manga = Injekt.get<GetManga>().await(e.mangaId) ?: return@runCatching
        if (manga.favorite) return@runCatching
        val update = Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>()
        if (!update.awaitUpdateFavorite(manga.id, true)) return@runCatching
        val categories = Injekt.get<GetCategories>().await().filterNot { it.isSystemCategory }
        val defaultId = Injekt.get<LibraryPreferences>().defaultCategory.get().toLong()
        val target = categories.firstOrNull { it.id == defaultId }
        Injekt.get<SetMangaCategories>().await(manga.id, listOfNotNull(target?.id))
        runCatching {
            val source = Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(manga.source)
            Injekt.get<eu.kanade.domain.track.interactor.AddTracks>().bindEnhancedTrackers(manga, source)
        }
    }
}

/**
 * The Continue Reading card pager. [savedBook] finds a saved book in the library list (so Resume
 * keeps using the library's own path for it).
 */
@Composable
internal fun MugiContinueReadingPager(
    entries: List<ContinueEntry>,
    savedBook: (Long) -> LibraryManga?,
    onResumeSaved: (LibraryManga) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    var seeAll by remember { mutableStateOf(false) }
    val resume: (ContinueEntry) -> Unit = { e ->
        val book = if (e.saved) savedBook(e.mangaId) else null
        if (book != null) onResumeSaved(book) else scope.launch { resumeContinueEntry(context, e) }
    }
    val add: (ContinueEntry) -> Unit = { e -> scope.launch { saveContinueEntry(e) } }
    val pager = rememberPagerState { entries.size }
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .then(
                    if (modern) {
                        Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF191D23)).border(1.dp, Color(0xFF2E323D), RoundedCornerShape(16.dp))
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (!modern) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.continue_reading_parchment),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = if (modern) 14.dp else 18.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Continue Reading",
                        color = if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F),
                        fontFamily = if (modern) null else eu.kanade.presentation.components.MugiPlayfair,
                        fontStyle = if (modern) null else FontStyle.Italic,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (modern) 20.sp else 19.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "See all ›",
                        color = if (modern) Color(0xFF83C9F4) else Color(0xFF7A2A16),
                        fontFamily = if (modern) null else eu.kanade.presentation.components.MugiPlayfair,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "See all to continue") { seeAll = true }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                    )
                }
                // one full card at a time: no peek of the next one, swipe for more
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxWidth(),
                    pageSize = PageSize.Fill,
                    pageSpacing = 0.dp,
                    key = { entries.getOrNull(it)?.mangaId ?: it.toLong() },
                ) { i ->
                    val e = entries.getOrNull(i) ?: return@HorizontalPager
                    ContinueCard(e, modern, onResume = { resume(e) }, onAdd = { add(e) })
                }
                if (entries.size > 1) {
                    val count = entries.size
                    val visible = minOf(count, 7)
                    val start = (pager.currentPage - visible / 2).coerceIn(0, count - visible)
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
                        repeat(visible) { k ->
                            val on = k + start == pager.currentPage
                            Box(
                                Modifier.padding(horizontal = 3.dp).size(6.dp).clip(CircleShape)
                                    .background(if (on) (if (modern) Color(0xFF83C9F4) else Color(0xFF9E2A20)) else Color(0x80808080)),
                            )
                        }
                    }
                }
            }
        }
    }
    if (seeAll) ContinueSeeAll(entries, modern, onResume = { seeAll = false; resume(it) }, onAdd = add, onDismiss = { seeAll = false })
}

@Composable
private fun ContinueCard(e: ContinueEntry, modern: Boolean, onResume: () -> Unit, onAdd: () -> Unit) {
    val ink = if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFF38200F).copy(alpha = 0.8f)
    val serif = if (modern) null else eu.kanade.presentation.components.MugiPlayfair
    val progress = if (e.total > 0) e.read.toFloat() / e.total else 0f
    val chapterLine = if (e.total > 0) "Chapter ${(e.read + 1).coerceAtMost(e.total)} of ${e.total}" else "Keep reading"
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val narrow = maxWidth < 330.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            eu.kanade.presentation.manga.components.MangaCover.Book(
                modifier = Modifier.width(if (narrow) 56.dp else 70.dp)
                    .then(if (modern) Modifier.clip(RoundedCornerShape(8.dp)) else Modifier.border(1.dp, Color(0xFFD4AF65), RoundedCornerShape(4.dp))),
                data = e.cover,
                onClick = onResume,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        e.title, color = ink, fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 19.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    SavedBadge(e.saved, modern)
                }
                Text(chapterLine, color = muted, fontFamily = serif, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                // Resume, and + Library for a book you haven't saved (same height either way)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ContinueButton("▶  Resume", primary = true, modern = modern, modifier = Modifier.weight(1f), onClick = onResume)
                    if (!e.saved) ContinueButton("+ Library", primary = false, modern = modern, onClick = onAdd)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(1f).height(6.dp).clip(CircleShape)
                            .background(if (modern) Color(0xFF2E323D) else Color(0xFF9C8460)),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).fillMaxHeight()
                                .background(if (modern) Color(0xFF83C9F4) else Color(0xFFB02A30)),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("${(progress * 100).toInt()}%", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SavedBadge(saved: Boolean, modern: Boolean) {
    val label = if (saved) "In library" else "Not saved"
    val (bg, fg) = when {
        modern && saved -> Color(0x3327A85A) to Color(0xFF7BD89C)
        modern -> Color(0xFF2E323D) to Color(0xFFB9BEC9)
        saved -> Color(0x332E6B3A) to Color(0xFF2E5A2E)
        else -> Color(0x22000000) to Color(0xFF5A4330)
    }
    Text(
        label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        fontStyle = if (modern) null else FontStyle.Italic,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun ContinueButton(label: String, primary: Boolean, modern: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (modern) 24.dp else 10.dp)
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .then(
                when {
                    modern && primary -> Modifier.background(Color(0xFF83C9F4))
                    modern -> Modifier.border(1.dp, Color(0xFF5A5F6B), shape)
                    primary -> Modifier.background(Brush.verticalGradient(listOf(Color(0xFF5A3418), Color(0xFF2E1A0B))))
                        .border(1.2.dp, Brush.verticalGradient(listOf(Color(0xFFF1CF7E), Color(0xFF8A6526))), shape)
                    else -> Modifier.background(Brush.verticalGradient(listOf(Color(0xFFF3DDA6), Color(0xFFD8B675))))
                        .border(1.dp, Color(0xFF8A6526), shape)
                },
            )
            .clickable(role = Role.Button, onClickLabel = label.trim('▶', ' '), onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = when {
                modern && primary -> Color.Black
                modern -> Color(0xFFF5F7FA)
                primary -> Color(0xFFF4E5C7)
                else -> Color(0xFF38200F)
            },
            fontFamily = if (modern) null else eu.kanade.presentation.components.MugiPlayfair,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
        )
    }
}

/** See all: everything in Continue Reading, filtered All / In Library / Not in Library; remove with undo. */
@Composable
private fun ContinueSeeAll(
    entries: List<ContinueEntry>,
    modern: Boolean,
    onResume: (ContinueEntry) -> Unit,
    onAdd: (ContinueEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember { mutableStateOf(0) }
    var lastRemoved by remember { mutableStateOf<ContinueEntry?>(null) }
    val bg = if (modern) Color(0xFF191D23) else Color(0xFF2A1A0E)
    val text = if (modern) Color(0xFFF5F7FA) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFD8C7A6)
    val accent = if (modern) Color(0xFF83C9F4) else Color(0xFFE2BA72)
    val shown = entries.filter {
        when (filter) {
            1 -> it.saved
            2 -> !it.saved
            else -> true
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(0.94f)) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = maxHeight * 0.8f)
                    .clip(RoundedCornerShape(18.dp)).background(bg)
                    .border(1.dp, if (modern) Color(0xFF2E323D) else Color(0xFFC9954D), RoundedCornerShape(18.dp))
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Continue Reading", color = text, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.weight(1f))
                    Text("✕", color = muted, fontSize = 18.sp, modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Close", onClick = onDismiss).padding(14.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    listOf("All", "In Library", "Not in Library").forEachIndexed { i, l ->
                        val on = i == filter
                        Text(
                            l, color = if (on) (if (modern) Color.Black else Color(0xFF2A1A0E)) else text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50))
                                .background(if (on) accent else Color.Transparent)
                                .border(1.dp, if (on) accent else muted.copy(alpha = 0.5f), RoundedCornerShape(50))
                                .clickable { filter = i }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                lastRemoved?.let { r ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x22FFFFFF)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Removed ${r.title}", color = muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                            "Undo", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            modifier = Modifier.heightIn(min = 44.dp).clickable { MugiContinueHidden.undo(r.mangaId); lastRemoved = null }.padding(horizontal = 8.dp, vertical = 12.dp),
                        )
                    }
                }
                if (shown.isEmpty()) {
                    Text("Nothing here yet.", color = muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 18.dp))
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(shown, key = { it.mangaId }) { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            eu.kanade.presentation.manga.components.MangaCover.Book(
                                modifier = Modifier.width(44.dp).clip(RoundedCornerShape(6.dp)),
                                data = e.cover,
                                onClick = { onResume(e) },
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f).clickable { onResume(e) }) {
                                Text(e.title, color = text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    (if (e.saved) "In library" else "Not saved") + " · " + (if (e.total > 0) "Chapter ${(e.read + 1).coerceAtMost(e.total)} of ${e.total}" else "Keep reading"),
                                    color = muted, fontSize = 12.sp, maxLines = 1,
                                )
                            }
                            if (!e.saved) {
                                Text(
                                    "+ Library", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable { onAdd(e) }.padding(horizontal = 8.dp, vertical = 12.dp),
                                )
                            }
                            Text(
                                "Remove", color = muted, fontSize = 13.sp,
                                modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable {
                                    // only leaves this list: the book, its history and progress stay
                                    MugiContinueHidden.hide(e.mangaId)
                                    lastRemoved = e
                                }.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
