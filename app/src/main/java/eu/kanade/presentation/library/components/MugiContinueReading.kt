package eu.kanade.presentation.library.components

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
 * otherwise one library category. [userCats] are your real categories, used by the existing
 * auto-sorter to place books you read but didn't save.
 */
data class ContinueScope(
    val categoryId: Long?,
    val userCats: List<tachiyomi.domain.category.model.Category>,
    /** Where the sorter's "not sure" books go: Default (Uncategorized) when shown, else the first tab. */
    val unsureCategoryId: Long? = null,
)

/**
 * Whether a book belongs to a category's queue (one rule, no separate classification):
 * All takes everything; a saved book goes by its real category membership (manual corrections
 * included; no category = Default); an unsaved book goes where the existing auto-sorter files it,
 * and nowhere but All when the sorter isn't sure ([sorterCategoryId] null).
 */
fun continueBelongs(
    categoryId: Long?,
    saved: Boolean,
    memberIds: List<Long>,
    sorterCategoryId: Long?,
    unsureCategoryId: Long? = null,
): Boolean = when {
    categoryId == null -> true
    saved -> categoryId in memberIds.ifEmpty { listOf(tachiyomi.domain.category.model.Category.UNCATEGORIZED_ID) }
    // the sorter's own rule: "not sure" means Uncategorized (shown as Default, or the first tab)
    else -> (sorterCategoryId ?: unsureCategoryId) == categoryId
}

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
    val tag = listOf(scope?.categoryId, scope?.userCats?.map { it.id }, privateOnly, kinds, membershipKey, view.secret, view.generation, view.privateIds.size)
    val tagged by produceState<Pair<Any?, List<ContinueEntry>>?>(null, recent, kinds, view, removed, privateOnly, savedIn, allowUnsaved, savedVersion, unsavedFits, tag) {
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
                    if (scope != null) {
                        // the selected category: real membership for saved books, the existing
                        // auto-sorter for unsaved ones (uncertain = only All); no other classification
                        val members = if (manga.favorite && scope.categoryId != null) {
                            runCatching { getCategories.await(h.mangaId).map { it.id } }.getOrDefault(emptyList())
                        } else emptyList()
                        val sorterId = if (!manga.favorite && scope.categoryId != null) {
                            runCatching {
                                eu.kanade.tachiyomi.data.library.SmartCategories.suggestAlways(manga)
                                    ?.let { eu.kanade.tachiyomi.data.library.SmartCategories.findCategory(scope.userCats, it) }?.id
                            }.getOrNull()
                        } else null
                        if (!continueBelongs(scope.categoryId, manga.favorite, members, sorterId, scope.unsureCategoryId)) continue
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
                    )
                }
                out
            }
        }.getOrDefault(emptyList())
        value = tag to result
    }
    // a result built for another queue (category switch, older state) is treated as still loading
    val entries = tagged?.takeIf { it.first == tag }?.second ?: return null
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
        runCatching {
            val source = Injekt.get<tachiyomi.domain.source.service.SourceManager>().getOrStub(manga.source)
            Injekt.get<eu.kanade.domain.track.interactor.AddTracks>().bindEnhancedTrackers(manga, source)
        }
    }
}

/** Secret Reading: the accent of the card being drawn (blue / Voyage gold, or coral in secret). */
internal val LocalContinueSecret = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * The Continue Reading card with Chapter Orbit Pro. [savedBook] finds a saved book in the library
 * list (so Resume keeps using the library's own path for it).
 *
 * One front-facing book at rest. Dragging the card turns the covers on a curved orbit inside the
 * cover window on the left (the outgoing cover curves back, the next swings forward; spine and page
 * edge show only while moving). Title, chapter and the % always belong to the book in front; the
 * bar slides between the two only while moving; Resume works once the card has settled.
 * While verified, the corner bookmark (bottom right) flips the whole card to the other collection.
 */
@Composable
internal fun MugiContinueReadingPager(
    entries: List<ContinueEntry>,
    savedBook: (Long) -> LibraryManga?,
    onResumeSaved: (LibraryManga) -> Unit,
    modifier: Modifier = Modifier,
    /** The category this card follows (its front book is remembered per collection and category). */
    categoryKey: Long? = null,
    /** The queue is still being built (after a flip or category change): keep the card's place. */
    loading: Boolean = false,
) {
    val unlocked by eu.kanade.tachiyomi.vault.Vault.unlocked.collectAsState()
    val viewState by eu.kanade.tachiyomi.vault.Vault.libraryView.collectAsState(initial = eu.kanade.tachiyomi.vault.Vault.currentView())
    val secret = eu.kanade.tachiyomi.vault.Vault.currentView().secret.also { viewState.generation }
    // the bookmark is the only way back, so the card stays (empty) while verified
    if (entries.isEmpty() && !unlocked) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val accent = MugiLibraryAccent.of(modern, secret)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    var seeAll by remember { mutableStateOf(false) }
    val resume: (ContinueEntry) -> Unit = { e ->
        val book = if (e.saved) savedBook(e.mangaId) else null
        if (book != null) onResumeSaved(book) else scope.launch { resumeContinueEntry(context, e) }
    }
    val add: (ContinueEntry) -> Unit = { e -> scope.launch { saveContinueEntry(e) } }
    val count = entries.size
    // fractional position on the orbit (0 = first book in front); kept per collection
    val memKey = secret to categoryKey
    val pos = remember(secret) { androidx.compose.animation.core.Animatable((MugiModeMemory.carousel[memKey] ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0)).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    // the newest book changed (you just read something): show it first. Saving a book or removing
    // another doesn't move the card you're on, and swiping never changes the category.
    val newest = entries.firstOrNull()?.mangaId
    val lastNewest = remember(secret) { mutableStateOf(newest) }
    androidx.compose.runtime.LaunchedEffect(newest, count) {
        if (count == 0) return@LaunchedEffect
        if (newest != lastNewest.value) {
            lastNewest.value = newest
            pos.snapTo(0f)
        } else if (pos.value > count - 1) {
            pos.snapTo((count - 1).toFloat())
        }
    }
    val focusIndex = if (count == 0) 0 else kotlin.math.round(pos.value).toInt().coerceIn(0, count - 1)
    androidx.compose.runtime.LaunchedEffect(focusIndex, secret) { MugiModeMemory.carousel[memKey] = focusIndex }
    val settled = !dragging && !pos.isRunning && kotlin.math.abs(pos.value - focusIndex) < 0.002f
    fun settleTo(target: Int) {
        scope.launch {
            pos.animateTo(
                target.coerceIn(0, (count - 1).coerceAtLeast(0)).toFloat(),
                androidx.compose.animation.core.tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            )
        }
    }
    // one book per this much finger travel (follows the finger, either direction, any time)
    val itemPx = with(density) { 180.dp.toPx() }
    // the whole card swipes (cover, title, buttons area and empty space); taps, Resume, History and
    // vertical scrolling are untouched until a drag is clearly sideways
    val orbitDrag = Modifier.mugiHorizontalSwipe(
        key = count to rtl,
        enabled = count > 1,
        onStart = { dragging = true; scope.launch { pos.stop() } },
        onDrag = { dx ->
            val d = (if (rtl) dx else -dx) / itemPx
            // a little resistance past the first and last book
            val next = pos.value + d
            val bounded = if (next < 0f || next > count - 1) pos.value + d * 0.3f else next
            scope.launch { pos.snapTo(bounded.coerceIn(-0.35f, count - 1 + 0.35f)) }
        },
        onEnd = { vx ->
            dragging = false
            val v = (if (rtl) vx else -vx) / itemPx
            settleTo(snapTarget(pos.value, v, count))
        },
    )
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .graphicsLayer {
                    rotationY = MugiPrivacyFlip.rotationY
                    cameraDistance = 12f * density.density
                }
                .then(
                    if (modern) {
                        Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF191D23))
                            .border(1.dp, if (secret) MugiLibraryAccent.Secret.copy(alpha = 0.7f) else Color(0xFF2E323D), RoundedCornerShape(16.dp))
                    } else {
                        Modifier.then(if (secret) Modifier.border(1.5.dp, MugiLibraryAccent.Secret.copy(alpha = 0.8f), RoundedCornerShape(6.dp)) else Modifier)
                    },
                )
                .semantics {
                    if (count > 1) {
                        customActions = listOf(
                            androidx.compose.ui.semantics.CustomAccessibilityAction("Next book") { settleTo(focusIndex + 1); true },
                            androidx.compose.ui.semantics.CustomAccessibilityAction("Previous book") { settleTo(focusIndex - 1); true },
                        )
                    }
                }
                .then(orbitDrag),
        ) {
            if (!modern) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.continue_reading_parchment),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize(),
                )
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalContinueSecret provides secret) {
            Column(Modifier.fillMaxWidth().padding(start = if (modern) 14.dp else 18.dp, end = if (modern) 14.dp else 18.dp, top = 12.dp, bottom = if (unlocked) 2.dp else 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (secret) "Secret Reading" else "Continue Reading",
                        color = if (secret) MugiLibraryAccent.Secret else if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F),
                        fontFamily = if (modern) null else eu.kanade.presentation.components.MugiPlayfair,
                        fontStyle = if (modern) null else FontStyle.Italic,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (modern) 20.sp else 19.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.weight(1f))
                    MugiHistoryLink(if (secret) MugiLibraryAccent.Secret else if (modern) Color(0xFF7DD3FC) else Color(0xFF7A2A16))
                }
                if (count == 0 && loading) {
                    Spacer(Modifier.height(118.dp))
                } else if (count == 0) {
                    Text(
                        if (secret) "No private books to continue yet" else "Nothing to continue here yet",
                        color = if (modern) Color(0xFFB9BEC9) else Color(0xFF38200F).copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                    )
                } else {
                    val e = entries[focusIndex]
                    ContinueOrbitCard(
                        entries = entries,
                        position = pos.value,
                        focus = e,
                        settled = settled,
                        modern = modern,
                        accent = accent,
                        onResume = { book -> if (settled) resume(book) },
                    )
                }
                if (count > 1 || unlocked) {
                    val visible = minOf(count, 7)
                    val start = (focusIndex - visible / 2).coerceIn(0, (count - visible).coerceAtLeast(0))
                    Row(
                        Modifier.fillMaxWidth().height(if (unlocked) 36.dp else 18.dp).padding(top = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (count > 1) repeat(visible) { k ->
                            val i = k + start
                            val on = i == focusIndex
                            Box(
                                Modifier.size(width = 12.dp, height = 18.dp).clickable(onClickLabel = "Book ${i + 1}") { settleTo(i) },
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Box(
                                    Modifier.size(6.dp).clip(CircleShape)
                                        .background(if (on) (if (modern || secret) accent else Color(0xFF9E2A20)) else Color(0x80808080)),
                                )
                            }
                        }
                    }
                }
            }
            }
            // the ONE switch between the regular and the private collection (only while verified)
            if (unlocked) {
                MugiReadingBookmark(secret = secret, modern = modern, modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
    }
    if (seeAll) ContinueSeeAll(entries, modern, onResume = { seeAll = false; resume(it) }, onAdd = add, onDismiss = { seeAll = false })
}

/**
 * One card: the orbit of covers on the left (clipped to its own window, never over the text) and
 * the details on the right, which slide with the covers: the outgoing book's details leave as the
 * next one's come in. Only the front book's buttons respond (and Resume only once settled).
 */
@Composable
private fun ContinueOrbitCard(
    entries: List<ContinueEntry>,
    position: Float,
    focus: ContinueEntry,
    settled: Boolean,
    modern: Boolean,
    accent: Color,
    onResume: (ContinueEntry) -> Unit,
) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val narrow = maxWidth < 330.dp
        val coverW = if (narrow) 56.dp else 70.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            ContinueOrbitCovers(
                entries = entries,
                position = position,
                modern = modern,
                width = coverW,
                modifier = Modifier,
                onClick = { onResume(focus) },
            )
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).clipToBounds()) {
                val lo = kotlin.math.floor(position).toInt().coerceIn(0, entries.lastIndex)
                val hi = kotlin.math.ceil(position).toInt().coerceIn(0, entries.lastIndex)
                val shown = if (settled) listOf(entries.indexOf(focus).coerceAtLeast(0)) else (lo..hi).toList()
                for (i in shown) {
                    val e = entries[i]
                    val front = e.mangaId == focus.mangaId
                    androidx.compose.runtime.key(e.mangaId) {
                        ContinueDetails(
                            e = e,
                            front = front,
                            settled = settled,
                            modern = modern,
                            accent = accent,
                            onResume = { onResume(e) },
                            modifier = Modifier
                                .graphicsLayer {
                                    val d = i - position
                                    translationX = d * size.width * 0.6f * (if (rtl) -1f else 1f)
                                    alpha = (1f - kotlin.math.abs(d) * 1.6f).coerceIn(0f, 1f)
                                }
                                .then(if (front) Modifier else Modifier.clearAndSetSemantics { }),
                        )
                    }
                }
            }
        }
    }
}

/** Title, chapter, library status, Resume and progress for one book (moves with its cover). */
@Composable
private fun ContinueDetails(
    e: ContinueEntry,
    front: Boolean,
    settled: Boolean,
    modern: Boolean,
    accent: Color,
    onResume: () -> Unit,
    modifier: Modifier,
) {
    val ink = if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFF38200F).copy(alpha = 0.8f)
    val serif = if (modern) null else eu.kanade.presentation.components.MugiPlayfair
    val progress = if (e.total > 0) e.read.toFloat() / e.total else 0f
    val chapterLine = if (e.total > 0) "Chapter ${(e.read + 1).coerceAtMost(e.total)} of ${e.total}" else "Keep reading"
    val live = front && settled
    Column(modifier.fillMaxWidth()) {
        Text(
            e.title, color = ink, fontFamily = serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 19.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(chapterLine, color = muted, fontFamily = serif, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // library status in one fixed slot: "✓ In library", or the "+ Add to library" chip
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            if (e.saved) SavedBadge(true, modern) else ContinueAddChip(e, modern, enabled = front)
        }
        // Resume, full width (opens this book only when it's in front and the card has settled)
        ContinueButton(
            "▶  Resume", primary = true, modern = modern, modifier = Modifier.fillMaxWidth()
                .graphicsLayer { alpha = if (live) 1f else 0.6f }
                .semantics { if (!live) disabled() },
            onClick = { if (live) onResume() },
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).height(6.dp).clip(CircleShape)
                    .background(if (modern) Color(0xFF2E323D) else Color(0xFF9C8460)),
            ) {
                Box(
                    Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).fillMaxHeight()
                        .background(if (modern || LocalContinueSecret.current) accent else Color(0xFFB02A30)),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("${(progress * 100).toInt()}%", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/**
 * The cover window: the front cover flat at rest; while moving, covers follow the orbit (x / depth
 * / yaw), showing a spine on the turning edge and a page edge on the other. Only the 2–3 covers
 * near the front are drawn; the window clips them so they never cover the details.
 */
@Composable
private fun ContinueOrbitCovers(
    entries: List<ContinueEntry>,
    position: Float,
    modern: Boolean,
    width: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val coverPx = with(density) { width.toPx() }
    val lo = (kotlin.math.floor(position).toInt() - 1).coerceAtLeast(0)
    val hi = (kotlin.math.ceil(position).toInt() + 1).coerceAtMost(entries.lastIndex)
    Box(
        modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .then(if (modern) Modifier.clip(RoundedCornerShape(8.dp)) else Modifier.androidxClipToBounds()),
    ) {
        // far ones first so the front cover is drawn on top
        val order = (lo..hi).sortedByDescending { kotlin.math.abs(it - position) }
        for (i in order) {
            val e = entries[i]
            val d = i - position
            if (kotlin.math.abs(d) > 1.2f) continue
            androidx.compose.runtime.key(e.mangaId) {
                eu.kanade.presentation.manga.components.MangaCover.Book(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val pose = chapterPose(d, coverPx)
                            val s = projectedScale(pose, coverPx * 6f)
                            translationX = pose.x
                            translationY = pose.y
                            rotationY = -pose.yaw
                            scaleX = s
                            scaleY = s
                            cameraDistance = 10f * density.density
                        }
                        .drawWithContent {
                            drawContent()
                            val t = kotlin.math.abs(d).coerceIn(0f, 1f)
                            if (t > 0.01f) {
                                val k = kotlin.math.sin(Math.PI * t).toFloat()
                                // shade toward the back, spine on the leading edge, page edge on the trailing one
                                drawRect(Color.Black.copy(alpha = 0.18f * t))
                                val spineW = size.width * 0.08f * k
                                val spineX = if (d > 0) 0f else size.width - spineW
                                drawRect(Color.Black.copy(alpha = 0.45f * k), topLeft = androidx.compose.ui.geometry.Offset(spineX, 0f), size = androidx.compose.ui.geometry.Size(spineW, size.height))
                                val pageW = size.width * 0.05f * k
                                val pageX = if (d > 0) size.width - pageW else 0f
                                drawRect(Color(0xFFF2EEE4).copy(alpha = 0.55f * k), topLeft = androidx.compose.ui.geometry.Offset(pageX, 0f), size = androidx.compose.ui.geometry.Size(pageW, size.height))
                            }
                        }
                        .then(if (modern) Modifier else Modifier.border(1.dp, Color(0xFFD4AF65), RoundedCornerShape(4.dp))),
                    data = e.cover,
                    onClick = if (kotlin.math.abs(d) < 0.5f) onClick else null,
                )
            }
        }
    }
}

private fun Modifier.androidxClipToBounds(): Modifier = this.clipToBounds()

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
    val accent = if (secretCard) MugiLibraryAccent.Secret else if (modern) Color(0xFF7DD3FC) else Color(0xFF7A2A16)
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
            color = if (modern || secretCard) Color(0xFF0D0F12) else Color(0xFFF4E5C7),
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
    val secretCard = LocalContinueSecret.current
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .then(
                when {
                    modern && primary -> Modifier.background(if (secretCard) MugiLibraryAccent.Secret else Color(0xFF7DD3FC))
                    modern -> Modifier.border(1.dp, Color(0xFF5A5F6B), shape)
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
    val accent = if (modern) Color(0xFF7DD3FC) else Color(0xFFE2BA72)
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
