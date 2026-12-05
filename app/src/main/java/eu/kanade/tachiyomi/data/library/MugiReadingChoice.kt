package eu.kanade.tachiyomi.data.library

import kotlin.math.abs

/**
 * MugiVerse Continue Reading choices that must be exact: which chapter a source switch lands on,
 * which chapter a "Read Ch. X" pick opens, and what saving to My Library / Secret Library does.
 * Plain functions (no Android types) so every rule is unit tested.
 */
object MugiReadingChoice {

    /** How the chapter you're on maps onto another source's chapter list. */
    enum class ChapterMatch {
        /** Exactly one chapter with the same number (12, 12.5, 0 …). */
        EXACT,

        /** Several chapters share the number (scanlator copies, volume restarts), or yours has no number: you pick. */
        AMBIGUOUS,

        /** The other source doesn't have this chapter number. */
        UNAVAILABLE,

        /** The other source didn't answer (offline, error): nothing changes. */
        FAILED,
    }

    /**
     * Matches by chapter NUMBER only (never by how many chapters a source has). [numbers] are the
     * other source's parsed chapter numbers (-1 = unknown); [target] is yours (-1 = unknown).
     */
    fun match(numbers: List<Double>?, target: Double): ChapterMatch {
        if (numbers == null) return ChapterMatch.FAILED
        if (target < 0) return ChapterMatch.AMBIGUOUS
        val hits = numbers.count { it >= 0 && same(it, target) }
        return when {
            hits == 1 -> ChapterMatch.EXACT
            hits > 1 -> ChapterMatch.AMBIGUOUS
            else -> ChapterMatch.UNAVAILABLE
        }
    }

    /** Chapter numbers compare exactly up to float noise (12.5 ≠ 12.05). */
    fun same(a: Double, b: Double): Boolean = abs(a - b) < 1e-6

    /** "12", "12.5", or null for an unknown number. */
    fun numberLabel(n: Double): String? = when {
        n < 0 -> null
        n == kotlin.math.floor(n) -> n.toLong().toString()
        else -> ("%.2f".format(java.util.Locale.ROOT, n)).trimEnd('0').trimEnd('.')
    }

    /** The Resume label: "Resume", or "Read Ch. X" when a different chapter was picked. */
    fun resumeLabel(pickedNumber: Double?, pickedName: String?): String = when {
        pickedNumber == null && pickedName == null -> "Resume"
        pickedNumber != null && numberLabel(pickedNumber) != null -> "Read Ch. ${numberLabel(pickedNumber)}"
        else -> "Read ${pickedName.orEmpty().take(18)}"
    }

    /** Chapter search: by number ("12", "12.5") or by words in the chapter name. */
    fun <T> search(chapters: List<T>, query: String, number: (T) -> Double, name: (T) -> String): List<T> {
        val q = query.trim()
        if (q.isEmpty()) return chapters
        val asNumber = q.removePrefix("#").toDoubleOrNull()
        return chapters.filter { c ->
            (asNumber != null && same(number(c), asNumber)) ||
                name(c).contains(q, ignoreCase = true) ||
                (numberLabel(number(c))?.startsWith(q) == true)
        }
    }

    /** Where a book lives now, as far as the screen showing it is allowed to know. */
    enum class Membership { NONE, LIBRARY, SECRET }

    /** What to show while locked: private membership is never revealed (it reads as not saved). */
    fun visibleMembership(favorite: Boolean, private: Boolean, unlocked: Boolean): Membership = when {
        private && unlocked -> Membership.SECRET
        private -> Membership.NONE
        favorite -> Membership.LIBRARY
        else -> Membership.NONE
    }

    /** What picking a shelf does to the book. */
    enum class SaveStep {
        /** Already there: just close. */
        NOTHING,

        /** Add it to the library (folder from the sorter, or picked). */
        ADD,

        /** It's in the other shelf: ask first, then move it (same record, nothing copied). */
        CONFIRM_MOVE,
    }

    /** [toSecret] = Secret Library picked. Uses the REAL membership (the decision happens after verifying). */
    fun saveStep(favorite: Boolean, private: Boolean, toSecret: Boolean): SaveStep = when {
        !favorite -> SaveStep.ADD
        toSecret && private -> SaveStep.NOTHING
        !toSecret && !private -> SaveStep.NOTHING
        else -> SaveStep.CONFIRM_MOVE
    }

    /** Secret Library changes (or moving a private book out) need a verification first. */
    fun needsVerify(toSecret: Boolean, private: Boolean, unlocked: Boolean, protectOn: Boolean): Boolean =
        !unlocked && protectOn && (toSecret || private)

    /**
     * Pairs each old chapter with the new source's chapter of the SAME number, only when exactly one
     * new chapter has it (no guessing on duplicates or unknown numbers). Used to carry history and
     * the page you were on through a source switch.
     */
    fun <O, N> pairByNumber(old: List<O>, new: List<N>, oldNumber: (O) -> Double, newNumber: (N) -> Double): List<Pair<O, N>> {
        val byNumber = new.filter { newNumber(it) >= 0 }.groupBy { newNumber(it) }
        return old.mapNotNull { o ->
            val n = oldNumber(o)
            if (n < 0) return@mapNotNull null
            val hits = byNumber.entries.firstOrNull { same(it.key, n) }?.value ?: return@mapNotNull null
            if (hits.size == 1) o to hits[0] else null
        }
    }
}
