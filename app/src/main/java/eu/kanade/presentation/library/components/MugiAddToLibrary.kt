package eu.kanade.presentation.library.components

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.model.Category
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One save per book at a time: a second tap while the first is still saving is ignored. */
class InFlight {
    private val lock = Mutex()
    private val ids = HashSet<Long>()
    suspend fun tryStart(id: Long): Boolean = lock.withLock { ids.add(id) }
    suspend fun finish(id: Long) { lock.withLock { ids.remove(id) } }
}

/**
 * MugiVerse Add to Library, shared by the Continue Reading chip and the chapter-end card: the app's
 * own save, folders, sorter answer and tracking. Saving never touches reading history (so queues
 * keep their order) and both entry points see the result at once through [version].
 */
object MugiAddToLibrary {
    /** Bumped after every successful save or folder change (both entry points refresh from it). */
    val version = MutableStateFlow(0)

    private val inFlight = InFlight()

    /** The folders a book may go in (its content type or "all"), uncategorized left out. */
    suspend fun folders(mangaId: Long): List<Category> = withContext(Dispatchers.IO) {
        runCatching {
            val manga = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId) ?: return@runCatching emptyList()
            val type = if (manga.isNovel) Category.CONTENT_TYPE_NOVEL else Category.CONTENT_TYPE_MANGA
            Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await()
                .filter { it.id != Category.UNCATEGORIZED_ID && (it.contentType == type || it.contentType == Category.CONTENT_TYPE_ALL) }
        }.getOrDefault(emptyList())
    }

    /** Auto-sort on and sure: the existing sorter's folder (only when it really exists); else null. */
    suspend fun autoTarget(mangaId: Long, folders: List<Category>): Category? = withContext(Dispatchers.IO) {
        runCatching {
            if (!eu.kanade.tachiyomi.data.library.SmartCategories.enabled) return@runCatching null
            val manga = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId) ?: return@runCatching null
            eu.kanade.tachiyomi.data.library.SmartCategories.suggest(manga)
                ?.let { eu.kanade.tachiyomi.data.library.SmartCategories.findCategory(folders, it) }
        }.getOrNull()
    }

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * Like [autoTarget], and when the book's own page doesn't say what it is, it's looked up first (owner, Dec 30: a new book
     * was only looked up after you had picked its shelf yourself). Goes on when nobody waits any more, so it's known next time.
     * A private book is never looked up here.
     */
    suspend fun lookedUp(mangaId: Long, folders: List<Category>, waitMs: Long = 9_000): Category? {
        autoTarget(mangaId, folders)?.let { return it }
        if (folders.isEmpty() || !eu.kanade.tachiyomi.data.library.SmartCategories.enabled) return null
        if (eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId) || eu.kanade.tachiyomi.vault.Vault.currentView().secret) return null
        val asked = scope.async {
            runCatching {
                Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId)?.let {
                    // not found a while ago (often: no internet just then) is asked again, not kept for the whole day
                    val old = eu.kanade.tachiyomi.data.library.MugiMetadata.cached(mangaId)
                    val again = old != null && old.kind == null && System.currentTimeMillis() - old.checkedAt > 120_000
                    eu.kanade.tachiyomi.data.library.MugiMetadata.resolve(it, force = again)
                }
            }
            Unit
        }
        kotlinx.coroutines.withTimeoutOrNull(waitMs) { asked.await() } ?: return null
        return autoTarget(mangaId, folders)
    }

    /** The picked shelf, with the shelf you chose for every book next to it. */
    fun withDefault(picked: Category, folders: List<Category>): List<Long> {
        val always = runCatching { Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>().defaultCategory.get().toLong() }.getOrNull()
        return listOfNotNull(picked.id, always?.takeIf { d -> d > 0 && folders.any { it.id == d } }).distinct()
    }

    /** A short message on the phone while / after a book finds its own shelf. */
    fun say(context: android.content.Context, words: String) {
        runCatching { android.widget.Toast.makeText(context, words, android.widget.Toast.LENGTH_SHORT).show() }
    }

    /** Saves the book into [categoryIds]; true when it's in the library afterwards. Repeated taps are ignored. */
    suspend fun save(mangaId: Long, categoryIds: List<Long>): Boolean {
        if (!inFlight.tryStart(mangaId)) return false
        try {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val fresh = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId) ?: return@runCatching false
                    if (fresh.favorite) return@runCatching true
                    // Secret Reading: a book added from the secret collection stays private (flagged
                    // before it joins the library, so it never shows in the regular grid)
                    mugiKeepPrivateIfSecret(mangaId)
                    if (!Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>().awaitUpdateFavorite(mangaId, true)) return@runCatching false
                    Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(mangaId, categoryIds)
                    eu.kanade.tachiyomi.data.library.MugiMetadata.enqueue(fresh, categoryIds)
                    // a private book is never linked to a tracker automatically (its title stays on the phone)
                    if (!eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId)) Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(fresh.source)?.let { src ->
                        runCatching { Injekt.get<eu.kanade.domain.track.interactor.AddTracks>().bindEnhancedTrackers(fresh, src) }
                    }
                    true
                }.getOrDefault(false)
            }
            if (ok) version.value += 1
            return ok
        } finally {
            inFlight.finish(mangaId)
        }
    }

    /** Moves a saved book to another folder (Change folder). */
    suspend fun move(mangaId: Long, categoryIds: List<Long>) {
        withContext(Dispatchers.IO) {
            runCatching { Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(mangaId, categoryIds) }
        }
        version.value += 1
    }
}


/**
 * Whether a book read from History (not saved) belongs on [cat]'s Continue Reading: when the sorter
 * names a folder that exists, only that one; otherwise any category of the book's type (manga /
 * novels; "all"-type folders only take books the sorter sends there).
 */
fun continueUnsavedFits(manga: tachiyomi.domain.manga.model.Manga, cat: Category, cats: List<Category>): Boolean {
    val type = if (manga.isNovel) Category.CONTENT_TYPE_NOVEL else Category.CONTENT_TYPE_MANGA
    val sorted = runCatching {
        eu.kanade.tachiyomi.data.library.SmartCategories.suggestAlways(manga)
            ?.let { eu.kanade.tachiyomi.data.library.SmartCategories.findCategory(cats, it) }
    }.getOrNull()
    val typedExists = cats.any { it.contentType == type }
    val fallback = if (typedExists) null else runCatching {
        val def = uy.kohesive.injekt.Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>().defaultCategory.get().toLong()
        cats.firstOrNull { it.id == def } ?: cats.firstOrNull()
    }.getOrNull()?.id
    return unsavedFitsRule(cat.id, cat.contentType, type, sorted?.id, fallback)
}

/**
 * The rule itself (tested): the sorter's folder wins; otherwise a category of the book's type; with
 * no category of that type, only the [fallbackId] (default / first) category, so it shows in one place.
 */
fun unsavedFitsRule(catId: Long, catType: Int, bookType: Int, sorterCatId: Long?, fallbackId: Long? = null): Boolean = when {
    sorterCatId != null -> sorterCatId == catId
    fallbackId != null -> fallbackId == catId
    else -> catType == bookType
}


/** Adds [mangaId] to the private books when it's saved while the secret collection is shown. */
internal fun mugiKeepPrivateIfSecret(mangaId: Long) {
    if (!eu.kanade.tachiyomi.vault.Vault.currentView().secret) return
    eu.kanade.tachiyomi.vault.Vault.add(listOf(mangaId))
    // said once, so a book is never "lost": while your private books show, saving means saving privately
    if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern || saidPrivate) return
    saidPrivate = true
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        runCatching {
            android.widget.Toast.makeText(uy.kohesive.injekt.Injekt.get<android.app.Application>(), "Saved to your Private Library", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

private var saidPrivate = false
