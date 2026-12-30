package eu.kanade.presentation.library.components

import eu.kanade.presentation.components.mugiPick
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.semantics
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
    /** The book's source (for the source label; read locally, no network). */
    val sourceId: Long = -1L,
    /** Number of the chapter you last read (-1 = unknown). */
    val chapterNumber: Double = -1.0,
)

/** Each Continue Reading queue (every category and All) holds at most this many titles. */
const val CONTINUE_CAP = 10

/**
 * Whether a book belongs in a category's queue: saved books only in their own category (any
 * category for All, where [inCategory] is null); unsaved ones only where [allowUnsaved] (All).
 */
fun continueEligible(saved: Boolean, inCategory: Boolean?, allowUnsaved: Boolean): Boolean =
    if (saved) inCategory != false else allowUnsaved

/**
 * Which Continue Reading queue is being built: [categoryId] null = All (every eligible book),
 * otherwise one library category (the same category the Horizon, the counts and the grid show).
 */
data class ContinueScope(
    val categoryId: Long?,
    /** The shelf's book type (manga / novels) for books you read but didn't save; ALL = saved books only. */
    val type: Int = tachiyomi.domain.category.model.Category.CONTENT_TYPE_ALL,
    /** Your categories, so the existing auto-sorter can name the one shelf an unsaved book goes to. */
    val userCats: List<tachiyomi.domain.category.model.Category> = emptyList(),
)

/**
 * A shelf's book type: its own content type, or from its name when it has none (a "Manga", "Webtoon",
 * "Manhwa" or "Comics" shelf holds manga; a "Novel" shelf holds novels); anything else is a custom shelf.
 */
fun continueShelfType(contentType: Int, name: String): Int {
    val all = tachiyomi.domain.category.model.Category.CONTENT_TYPE_ALL
    if (contentType != all) return contentType
    val n = name.lowercase()
    return when {
        "novel" in n || "light novel" in n -> tachiyomi.domain.category.model.Category.CONTENT_TYPE_NOVEL
        listOf("manga", "manhwa", "manhua", "webtoon", "comic").any { it in n } -> tachiyomi.domain.category.model.Category.CONTENT_TYPE_MANGA
        else -> all
    }
}

/**
 * Whether a book you read but didn't save shows on a shelf (owner Dec 17, "like we had it before"):
 * where the auto-sorter files it when that shelf exists; otherwise every shelf of its type (manga on
 * manga shelves, novels on novel shelves). Custom shelves (no type) only show their own saved books.
 */
fun continueUnsavedBelongs(shelfId: Long, shelfType: Int, bookType: Int, sorterShelfId: Long?): Boolean = when {
    shelfType == tachiyomi.domain.category.model.Category.CONTENT_TYPE_ALL -> false
    sorterShelfId != null -> sorterShelfId == shelfId
    else -> shelfType == bookType
}

/**
 * Whether a book belongs to a category's queue. The library's own category assignments are the
 * only source of truth (no second classification): All takes every eligible book; a category
 * takes only saved books assigned to it (manual moves included; no category = Default). A book
 * you read but didn't save has no category, so it appears only under All.
 */
fun continueBelongs(categoryId: Long?, saved: Boolean, memberIds: List<Long>): Boolean = when {
    categoryId == null -> true
    saved -> categoryId in memberIds.ifEmpty { listOf(tachiyomi.domain.category.model.Category.UNCATEGORIZED_ID) }
    else -> false
}

/**
 * The category page that acts as "All": no categories at all, a single page, or your own category
 * named "All" (it shows every eligible book from every regular category, like the old single page).
 */
fun continueIsAllView(category: tachiyomi.domain.category.model.Category?, pageCount: Int): Boolean =
    category == null || pageCount <= 1 || (!category.isSystemCategory && category.name.trim().equals("All", ignoreCase = true))

/**
 * Finished for Continue Reading: every chapter read AND the series itself has ended (completed,
 * publishing finished or cancelled). A caught-up ongoing series stays, waiting for its next chapter.
 */
fun continueFinished(read: Int, total: Int, status: Long): Boolean =
    total > 0 && read >= total && status in setOf(2L, 4L, 5L)

/** Tracker links that prove identity: tracker + remote ID, only real (positive) remote IDs. */
fun verifiedTrackKeys(tracks: List<Pair<Long, Long>>): Set<String> =
    tracks.filter { it.second > 0 }.map { "${it.first}:${it.second}" }.toSet()

/**
 * Keeps the first (newest) of books that share a verified tracker link; books with no link are
 * never merged, even with identical titles.
 */
fun <T> dedupeVerified(items: List<T>, keys: (T) -> Set<String>): List<T> {
    val seen = HashSet<String>()
    return items.filter { item ->
        val k = keys(item)
        if (k.any { it in seen }) false else { seen += k; true }
    }
}

/** Queue order: newest actual reading first; equal times by ID, so the order never jumps. */
fun <T> continueOrder(items: List<T>, readAt: (T) -> Long, id: (T) -> Long, cap: Int = CONTINUE_CAP): List<T> =
    items.sortedWith(compareByDescending(readAt).thenBy(id)).distinctBy(id).take(cap)

/** Titles you removed from Continue Reading (kept until you read them again). */
object MugiContinueHidden {
    private const val PREFS = "mugi_continue"
    private const val KEY = "hidden"
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName(PREFS), android.content.Context.MODE_PRIVATE)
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
    /** For a category page: whether a book you read but didn't save belongs here (sorter / media type). */
    unsavedFits: ((tachiyomi.domain.manga.model.Manga) -> Boolean)? = null,
    /** The library category this queue follows (the selected page); null = old rules (Private Library). */
    scope: ContinueScope? = null,
    /** Changes when library membership changes (moves, manual corrections), so the queue updates at once. */
    membershipKey: Int = 0,
): List<ContinueEntry>? {
    val history = remember { Injekt.get<HistoryRepository>().getHistoryGrouped("", 400) }
    val recent by history.collectAsState(initial = null)
    // Secret Reading: the regular or the private collection, never both (same view as the grid)
    val viewState by eu.kanade.tachiyomi.vault.Vault.libraryView.collectAsState(initial = eu.kanade.tachiyomi.vault.Vault.currentView())
    val view = eu.kanade.tachiyomi.vault.Vault.currentView().also { viewState.generation }
    val removed = MugiContinueHidden.state.value
    val savedVersion by MugiAddToLibrary.version.collectAsState()
    // results are tagged with the queue they were built for, so a late result for another category
    // (or an older state) is never shown under the current one
    val tag = listOf(scope?.categoryId, privateOnly, kinds, membershipKey, view.secret, view.generation, view.privateIds.size)
    val tagged by produceState<Pair<Any?, List<ContinueEntry>>?>(null, recent, kinds, view, removed, privateOnly, savedIn, allowUnsaved, savedVersion, unsavedFits, tag, eu.kanade.tachiyomi.data.library.MugiDropped.version) {
        val list = recent ?: return@produceState
        val result = runCatching {
            withContext(Dispatchers.IO) {
                val getChapters = Injekt.get<GetChaptersByMangaId>()
                val getManga = Injekt.get<GetManga>()
                val seen = HashSet<Long>()
                val out = ArrayList<ContinueEntry>()
                val getTracks = Injekt.get<tachiyomi.domain.track.interactor.GetTracks>()
                val seenTrackKeys = HashSet<String>()
                val getCategories = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>()
                // Reading History is the only order: the query already returns newest read first
                // (one row per book), and nothing below sorts it again. Saved and unsaved are equal.
                for (h in list) {
                    if (!seen.add(h.mangaId)) continue
                    // Private Library stays private: only shown inside it (privateOnly), never outside
                    if (privateOnly) {
                        if (h.mangaId !in view.privateIds) continue
                    } else if (!view.shows(h.mangaId)) {
                        continue
                    }
                    if (kinds != null && h.isNovel !in kinds) continue
                    val readAt = h.readAt?.time ?: 0L
                    val hiddenAt = removed[h.mangaId]
                    if (hiddenAt != null && readAt <= hiddenAt) continue
                    if (out.size >= CONTINUE_CAP) break
                    val manga = runCatching { getManga.await(h.mangaId) }.getOrNull() ?: continue
                    // dropped, or on a break since you last read it
                    val rest = eu.kanade.tachiyomi.data.library.MugiDropped.of(manga)
                    if (rest != null && (!rest.broke || readAt <= rest.at)) continue
                    if (scope != null) {
                        // the selected category: the book's real category assignments only
                        val members = if (manga.favorite && scope.categoryId != null) {
                            runCatching { getCategories.await(h.mangaId).map { it.id } }.getOrDefault(emptyList())
                        } else emptyList()
                        val belongs = if (!manga.favorite && scope.categoryId != null) {
                            // read but not saved: the sorter's shelf, else shelves of the same type
                            val sorterId = runCatching {
                                eu.kanade.tachiyomi.data.library.SmartCategories.suggestAlways(manga)
                                    ?.let { eu.kanade.tachiyomi.data.library.SmartCategories.findCategory(scope.userCats, it) }?.id
                            }.getOrNull()
                            val bookType = if (manga.isNovel) tachiyomi.domain.category.model.Category.CONTENT_TYPE_NOVEL else tachiyomi.domain.category.model.Category.CONTENT_TYPE_MANGA
                            continueUnsavedBelongs(scope.categoryId, scope.type, bookType, sorterId)
                        } else continueBelongs(scope.categoryId, manga.favorite, members)
                        if (!belongs) continue
                    } else {
                        val unsavedOk = allowUnsaved || (!manga.favorite && unsavedFits?.invoke(manga) == true)
                        if (!continueEligible(manga.favorite, savedIn?.contains(h.mangaId), unsavedOk)) continue
                    }
                    val chapters = runCatching { getChapters.await(h.mangaId, applyScanlatorFilter = true) }.getOrNull() ?: continue
                    val total = chapters.size
                    val read = chapters.count { it.read }
                    // only an ended series you've fully read leaves; caught up on an ongoing one stays
                    if (continueFinished(read, total, manga.status)) continue
                    // the same book from another source counts once, only when both are linked to the same
                    // tracker entry (verified identity); a title match alone is never merged. The newest
                    // copy wins, so Resume uses the source you read last with its own progress.
                    val keys = runCatching { getTracks.await(h.mangaId) }.getOrDefault(emptyList())
                        .let { tracks -> verifiedTrackKeys(tracks.map { it.trackerId to it.remoteId }) }
                    if (keys.any { it in seenTrackKeys }) continue
                    seenTrackKeys += keys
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
                        sourceId = manga.source,
                        chapterNumber = chapters.firstOrNull { it.id == h.chapterId }?.chapterNumber ?: -1.0,
                    )
                }
                out
            }
        }.getOrDefault(emptyList())
        value = tag to result
    }
    // a result built for another queue (category switch, older state) is never shown under this one;
    // until the fresh one is ready, this queue's own last list (same category, same collection) is
    // index 3 is the secret flag (MugiContinueCache.forgetSecret); membership is part of the key, so a
    // book moved to another category never shows from an older list
    val cacheKey = listOf(scope?.categoryId, privateOnly, kinds, view.secret, view.generation, membershipKey)
    val fresh = tagged?.takeIf { it.first == tag }?.second
    if (fresh != null) MugiContinueCache.put(cacheKey, fresh)
    val entries = fresh ?: MugiContinueCache.get(cacheKey) ?: return null
    // a lock drops private cards the same frame (the list itself refreshes after)
    if (privateOnly) return entries
    val live = eu.kanade.tachiyomi.vault.Vault.currentView()
    return entries.filter { live.shows(it.mangaId) }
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
        mugiKeepPrivateIfSecret(manga.id)
        val update = Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>()
        if (!update.awaitUpdateFavorite(manga.id, true)) return@runCatching
        val categories = Injekt.get<GetCategories>().await().filterNot { it.isSystemCategory }
        val defaultId = Injekt.get<LibraryPreferences>().defaultCategory.get().toLong()
        val target = categories.firstOrNull { it.id == defaultId }
        Injekt.get<SetMangaCategories>().await(manga.id, listOfNotNull(target?.id))
        if (!eu.kanade.tachiyomi.vault.Vault.isPrivate(manga.id)) runCatching {
            val source = Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(manga.source)
            Injekt.get<eu.kanade.domain.track.interactor.AddTracks>().bindEnhancedTrackers(manga, source)
        }
    }
}

/** Secret Reading: the accent of the card being drawn (blue / Voyage gold, or coral in secret). */
internal val LocalContinueSecret = androidx.compose.runtime.staticCompositionLocalOf { false }

/** "+ Add to library" for a book you're reading but haven't saved: auto-sort when sure, otherwise you pick. */
@Composable
private fun ContinueAddChip(e: ContinueEntry, modern: Boolean, enabled: Boolean = true) {
    val scope = rememberCoroutineScope()
    var busy by remember(e.mangaId) { mutableStateOf(false) }
    var failed by remember(e.mangaId) { mutableStateOf(false) }
    var folders by remember(e.mangaId) { mutableStateOf<List<tachiyomi.domain.category.model.Category>>(emptyList()) }
    var picking by remember(e.mangaId) { mutableStateOf(false) }
    var addedTo by remember(e.mangaId) { mutableStateOf<tachiyomi.domain.category.model.Category?>(null) }
    var changing by remember(e.mangaId) { mutableStateOf(false) }
    fun saveInto(target: tachiyomi.domain.category.model.Category?, confirm: Boolean) {
        busy = true; failed = false
        scope.launch {
            val ok = MugiAddToLibrary.save(e.mangaId, listOfNotNull(target?.id))
            busy = false
            if (!ok) failed = true else if (confirm && target != null) addedTo = target
        }
    }
    val secretCard = LocalContinueSecret.current
    val accent = if (secretCard) MugiLibraryAccent.Secret else if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFF7A2A16)
    Row(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50))
            .clickable(enabled = enabled && !busy, role = Role.Button, onClickLabel = "Add to library") {
                if (busy) return@clickable
                busy = true; failed = false
                scope.launch {
                    val list = MugiAddToLibrary.folders(e.mangaId)
                    folders = list
                    val auto = MugiAddToLibrary.autoTarget(e.mangaId, list)
                    busy = false
                    when {
                        auto != null -> saveInto(auto, confirm = true)
                        list.isEmpty() -> saveInto(null, confirm = false)
                        else -> picking = true
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                busy -> "Adding…"
                failed -> "Couldn't add · Retry"
                else -> "+ Add to library"
            },
            color = if (modern || secretCard) Color(0xFF0A0A0B) else Color(0xFFF4E5C7),
            fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (failed) Color(0xFFE57373) else accent).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
    if (picking) {
        eu.kanade.presentation.reader.FolderPicker(folders, onDismiss = { picking = false }) { picked -> picking = false; saveInto(picked, confirm = false) }
    }
    addedTo?.let { folder ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { addedTo = null },
            title = { Text("Added to ${folder.name}") },
            text = { Text("Auto-sort chose this folder. Your progress is kept.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { addedTo = null }) { Text("OK") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { addedTo = null; changing = true }) { Text("Change folder") } },
        )
    }
    if (changing) {
        eu.kanade.presentation.reader.FolderPicker(folders, onDismiss = { changing = false }) { picked ->
            changing = false
            scope.launch { MugiAddToLibrary.move(e.mangaId, listOf(picked.id)) }
        }
    }
}

@Composable
private fun SavedBadge(saved: Boolean, modern: Boolean) {
    val label = if (saved) "✓ In library" else "Not saved"
    val (bg, fg) = when {
        modern && saved -> Color(0x3327A85A) to Color(0xFF7BD89C)
        modern -> Color(0xFF313133) to Color(0xFFB4B5BA)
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
internal fun ContinueButton(label: String, primary: Boolean, modern: Boolean, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (modern) 24.dp else 10.dp)
    val secretCard = LocalContinueSecret.current
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .then(
                when {
                    modern && primary -> Modifier.background(if (secretCard) MugiLibraryAccent.Secret else Color(0xFFF5F6F8))
                    modern -> Modifier.border(1.dp, Color(0xFF5E5F64), shape)
                    primary -> Modifier.background(Brush.verticalGradient(listOf(Color(0xFF5A3418), Color(0xFF2E1A0B))))
                        .border(1.2.dp, if (secretCard) Brush.verticalGradient(listOf(MugiLibraryAccent.Secret, Color(0xFFB4555A))) else Brush.verticalGradient(listOf(Color(0xFFF1CF7E), Color(0xFF8A6526))), shape)
                    else -> Modifier.background(Brush.verticalGradient(listOf(Color(0xFFF3DDA6), Color(0xFFD8B675))))
                        .border(1.dp, Color(0xFF8A6526), shape)
                },
            )
            .clickable(role = Role.Button, onClickLabel = label.trim('▶', ' '), onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) androidx.compose.material3.Icon(icon, contentDescription = null, tint = if (modern && primary) Color.Black else Color(0xFFF5F6F8), modifier = Modifier.padding(end = 8.dp).size(20.dp))
        Text(
            label,
            color = when {
                modern && primary -> Color.Black
                modern -> Color(0xFFF5F6F8)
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
    val bg = if (modern) Color(0xFF1C1C1E) else Color(0xFF2A1A0E)
    val text = if (modern) Color(0xFFF5F6F8) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB4B5BA) else Color(0xFFD8C7A6)
    val accent = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFE2BA72)
    val shown = entries.filter {
        when (filter) {
            1 -> it.saved
            2 -> !it.saved
            else -> true
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(0.94f)) {
            val tall = maxHeight * 0.8f
            eu.kanade.presentation.components.MugiToTopHost {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = tall)
                    .clip(RoundedCornerShape(18.dp)).background(bg)
                    .border(1.dp, if (modern) Color(0xFF313133) else Color(0xFFC9954D), RoundedCornerShape(18.dp))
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
                            l, color = if (on) eu.kanade.presentation.components.mugiPickText(accent, (if (modern) Color.Black else Color(0xFF2A1A0E))) else text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.heightIn(min = 36.dp)
                                .mugiPick(on, RoundedCornerShape(50), accent, Color.Transparent)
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
                LazyColumn(Modifier.weight(1f, fill = false), state = tachiyomi.presentation.core.components.rememberToTopList()) {
                    items(shown, key = { it.mangaId }) { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            eu.kanade.presentation.manga.components.MangaCover.Book(
                                modifier = Modifier.width(44.dp), shape = RoundedCornerShape(6.dp),
                                data = e.cover,
                                onClick = { onResume(e) },
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f).clickable { onResume(e) }) {
                                Text(e.title, color = text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    (if (e.saved) "In library" else "Not saved") + " · " + (if (e.total > 0) (if (e.read >= e.total) "Caught up" else "Chapter ${e.read + 1} of ${e.total}") else "Keep reading"),
                                    color = muted, fontSize = 12.sp, maxLines = 1,
                                )
                            }
                            if (!e.saved) {
                                Text(
                                    "+ Library", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable { onAdd(e) }.padding(horizontal = 8.dp, vertical = 12.dp),
                                )
                            }
                            if (!eu.kanade.tachiyomi.vault.Vault.currentView().secret) {
                                // moves the book and all its reading to the Private Library (owner Dec 17)
                                Text(
                                    "Private", color = muted, fontSize = 13.sp,
                                    modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable {
                                        eu.kanade.tachiyomi.vault.Vault.makePrivate(listOf(e.mangaId))
                                    }.padding(horizontal = 8.dp, vertical = 12.dp),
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
}


/** Last Continue Reading list per (category, collection), so switching back shows it at once. */
internal object MugiContinueCache {
    private val map = object : LinkedHashMap<List<Any?>, List<ContinueEntry>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<Any?>, List<ContinueEntry>>?) = size > 24
    }
    @Synchronized fun get(k: List<Any?>): List<ContinueEntry>? = map[k]
    /** Tests. */
    @Synchronized internal fun clear() = map.clear()
    @Synchronized fun put(k: List<Any?>, v: List<ContinueEntry>) { map[k] = v }
    /** Secret lists are dropped on every lock. */
    @Synchronized fun forgetSecret() { map.keys.removeAll { it.getOrNull(3) == true } }
}
