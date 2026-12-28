package eu.kanade.tachiyomi.vault

/**
 * One private book you may read right now while the Private Library stays closed (owner, Dec 27: "read it without
 * switching, and it doesn't show on the regular side"). It opens that book only: every list still leaves the book out,
 * and nothing is written about it anywhere the regular side can see. Memory only; any lock ends it.
 */
data class BookPass(val mangaId: Long, val from: From) {
    /** PAGE: given on its book page, ends when you leave that page. READER: ends when the chapter is closed. */
    enum class From { PAGE, READER }
}

/** The rules, on their own so they can be tested. */
object BookPassRule {
    /** Whether [mangaId] has to stay closed. The pass opens its own book and never another one. */
    fun hidden(mangaId: Long, privateIds: Set<Long>, unlocked: Boolean, pass: BookPass?): Boolean =
        !unlocked && mangaId in privateIds && pass?.mangaId != mangaId

    /** A pass is only for a private book, and never while the whole of Read is locked. */
    fun mayGive(mangaId: Long, privateIds: Set<Long>, readLocked: Boolean): Boolean = !readLocked && mangaId in privateIds

    /** Closing [from] ends only the pass it gave (closing the reader keeps the book page's pass). */
    fun afterLeaving(pass: BookPass?, mangaId: Long, from: BookPass.From): BookPass? =
        pass.takeUnless { it?.mangaId == mangaId && it.from == from }
}
