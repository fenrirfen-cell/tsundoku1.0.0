package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.vault.PrivacyChange
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.model.Category
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Moving saved books between My Library and the Secret Library.
 *
 * One move = the book's folder (from the existing smart sorter, or the folder you picked) plus its
 * privacy flag, applied to that book only and read back. The book record itself is untouched, so
 * chapters, reading progress, history, source mappings, trackers and metadata all stay as they are.
 * If anything fails, the book's previous folders and flag are put back.
 *
 * Order keeps a moving book out of the library it is leaving: into Secret the flag goes on first,
 * then the folder changes (invisible to My Library); back to My Library the folder changes while it
 * is still private, then the flag comes off.
 */
object MugiCollectionMove {
    private val lock = Mutex()

    /** Folders saved before each move, so Undo puts books back where they were (by change id). */
    private val before = HashMap<Long, Map<Long, List<Long>>>()

    /** What to do with one book's folder. */
    sealed interface Target {
        /** Put it in these folders. */
        data class Folders(val ids: List<Long>) : Target
        /** Leave its folders as they are (it already sits where the sorter wants it). */
        data object Keep : Target
    }

    /** The smart sorter's folder for each book, or null when sorting is off or unsure (ask). */
    suspend fun plan(ids: Collection<Long>): Map<Long, Category?> = withContext(Dispatchers.IO) {
        val all = runCatching { Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await() }.getOrDefault(emptyList())
        ids.associateWith { id ->
            runCatching {
                if (!SmartCategories.enabled) return@runCatching null
                val manga = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(id) ?: return@runCatching null
                val type = if (manga.isNovel) Category.CONTENT_TYPE_NOVEL else Category.CONTENT_TYPE_MANGA
                val folders = all.filter { it.id != Category.UNCATEGORIZED_ID && (it.contentType == type || it.contentType == Category.CONTENT_TYPE_ALL) }
                SmartCategories.suggest(manga)?.let { SmartCategories.findCategory(folders, it) }
            }.getOrNull()
        }
    }

    /** The folders a picker may offer for these books (their content types; no "uncategorized"). */
    suspend fun foldersFor(ids: Collection<Long>): List<Category> = withContext(Dispatchers.IO) {
        runCatching {
            val types = ids.mapNotNull { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(it) }
                .map { if (it.isNovel) Category.CONTENT_TYPE_NOVEL else Category.CONTENT_TYPE_MANGA }.toSet()
            Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await()
                .filter { c -> c.id != Category.UNCATEGORIZED_ID && (c.contentType == Category.CONTENT_TYPE_ALL || c.contentType in types) }
        }.getOrDefault(emptyList())
    }

    private suspend fun categoriesOf(id: Long): List<Long> =
        Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await(id).map { it.id }.filter { it != Category.UNCATEGORIZED_ID }

    private suspend fun setCategories(id: Long, cats: List<Long>) =
        Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(id, cats)

    /**
     * Moves [targets] (book → folder decision) into the Secret Library ([toSecret]) or back to My
     * Library. Only books that actually change collection are touched. Returns the change (for
     * Undo / View), or null when nothing moved or the move failed and was rolled back.
     */
    suspend fun move(targets: Map<Long, Target>, toSecret: Boolean): PrivacyChange? = lock.withLock {
        val ids = targets.keys.filter { Vault.isPrivate(it) != toSecret }
        if (ids.isEmpty()) return@withLock null
        val saved = withContext(Dispatchers.IO) { ids.associateWith { runCatching { categoriesOf(it) }.getOrDefault(emptyList()) } }
        // a book that isn't saved only changes collection (its folders are set when it's saved)
        val savedBooks = withContext(Dispatchers.IO) {
            ids.filter { runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(it)?.favorite }.getOrNull() == true }.toSet()
        }
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                if (toSecret) Vault.add(ids)
                for (id in ids) {
                    val t = targets[id]
                    if (t is Target.Folders && id in savedBooks) setCategories(id, t.ids)
                }
                if (!toSecret) Vault.remove(ids)
                // read back: every book is in the right collection and folder
                ids.all { id ->
                    val t = targets[id]
                    Vault.isPrivate(id) == toSecret &&
                        (t !is Target.Folders || id !in savedBooks || categoriesOf(id).toSet() == t.ids.filter { it != Category.UNCATEGORIZED_ID }.toSet())
                }
            }.getOrDefault(false)
        }
        if (!ok) {
            withContext(Dispatchers.IO) { restore(saved, privateNow = !toSecret) }
            eu.kanade.presentation.library.components.MugiAddToLibrary.version.value += 1
            return@withLock null
        }
        eu.kanade.presentation.library.components.MugiAddToLibrary.version.value += 1
        val change = PrivacyChange(ids.toSet(), madePrivate = toSecret, generation = Vault.currentView().generation)
        before[change.id] = saved
        while (before.size > 8) before.remove(before.keys.first())
        Vault.lastPrivacyChange.value = change
        change
    }

    /** Undo: the books go back to their collection and their previous folders. */
    suspend fun undo(change: PrivacyChange) = lock.withLock {
        val saved = before.remove(change.id)
        withContext(Dispatchers.IO) {
            if (saved != null) restore(saved, privateNow = !change.madePrivate) else Vault.undo(change)
        }
        if (Vault.lastPrivacyChange.value?.id == change.id) Vault.lastPrivacyChange.value = null
        eu.kanade.presentation.library.components.MugiAddToLibrary.version.value += 1
    }

    /** Puts folders back and sets the flag to [privateNow], in the order that never shows a book in the wrong library. */
    private suspend fun restore(saved: Map<Long, List<Long>>, privateNow: Boolean) {
        if (privateNow) Vault.add(saved.keys)
        for ((id, cats) in saved) runCatching { setCategories(id, cats) }
        if (!privateNow) Vault.remove(saved.keys)
    }
}
