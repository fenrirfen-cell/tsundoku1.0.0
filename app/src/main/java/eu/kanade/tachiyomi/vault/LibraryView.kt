package eu.kanade.tachiyomi.vault

/**
 * MugiVerse Secret Reading: which collection the Read library shows. The regular and the private
 * collection never mix on the library page; private books appear only in the secret view, which
 * exists only while revealed. Privacy is a flag on the same book (same id, chapters, progress,
 * downloads, tracking); nothing is copied or deleted.
 */
data class LibraryView(
    val privateIds: Set<Long>,
    val unlocked: Boolean,
    val secret: Boolean,
    val generation: Long,
) {
    /** Whether a book belongs to what the library shows now. */
    fun shows(mangaId: Long): Boolean =
        if (secret && unlocked) mangaId in privateIds else mangaId !in privateIds

    fun <T> filter(items: List<T>, id: (T) -> Long): List<T> {
        if (!(secret && unlocked) && privateIds.isEmpty()) return items
        return items.filter { shows(id(it)) }
    }

    companion object {
        val LOCKED_EMPTY = LibraryView(emptySet(), unlocked = false, secret = false, generation = 0L)
    }
}

/**
 * Result of a Make private / Make public action, for the short Undo / View bar. It never holds
 * titles, only ids, so the bar can't show what was hidden.
 */
data class PrivacyChange(
    val ids: Set<Long>,
    val madePrivate: Boolean,
    val generation: Long,
    val id: Long = System.nanoTime(),
) {
    val message: String
        get() {
            val n = ids.size
            val noun = if (n == 1) "1 book" else "$n books"
            return if (madePrivate) "$noun hidden" else "$noun made public"
        }
}

/** What the selection bar offers for the picked books (mixed picks get explicit choices, never a toggle). */
enum class SelectionPrivacy { ALL_PUBLIC, ALL_PRIVATE, MIXED, NONE }

fun selectionPrivacy(selected: Collection<Long>, privateIds: Set<Long>): SelectionPrivacy {
    if (selected.isEmpty()) return SelectionPrivacy.NONE
    val priv = selected.count { it in privateIds }
    return when (priv) {
        0 -> SelectionPrivacy.ALL_PUBLIC
        selected.size -> SelectionPrivacy.ALL_PRIVATE
        else -> SelectionPrivacy.MIXED
    }
}
