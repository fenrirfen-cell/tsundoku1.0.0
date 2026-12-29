package eu.kanade.tachiyomi.ui.browse.extension

import java.util.Locale
import kotlin.math.abs

/** What waits behind a card: Delete when it's slid left, Turn off (or on) when it's slid right. */
internal enum class MugiExtSide { DELETE, SWITCH }

/** The small decisions of the Extensions page, without Android, so they can be tested. */
internal object MugiExtensionRules {
    /** Off = none of its sources shows anywhere (the app's own `disabledSources`). */
    fun isOff(ids: List<Long>, disabled: Set<String>): Boolean = ids.isNotEmpty() && ids.all { it.toString() in disabled }

    /** The sources that go off now; only these come back later, so a language you had off stays off. */
    fun toTurnOff(ids: List<Long>, disabled: Set<String>): List<Long> = ids.filter { it.toString() !in disabled }

    /** [remembered] = what [toTurnOff] gave last time. Nothing known: all of them. */
    fun toTurnOn(ids: List<Long>, remembered: Set<Long>): List<Long> = ids.filter { it in remembered }.ifEmpty { ids }

    /**
     * Where a card rests when you let go. [x] = how far it was slid (left is negative), [reach] = how far it opens. Past
     * the half, or a quick flick, opens it; from an open side the other side is never reached in one go.
     */
    fun settle(x: Float, velocity: Float, reach: Float, open: MugiExtSide?, flick: Float = 900f): MugiExtSide? {
        val side = when {
            abs(velocity) >= flick -> when {
                velocity < 0 && x < 0 -> MugiExtSide.DELETE
                velocity > 0 && x > 0 -> MugiExtSide.SWITCH
                else -> null
            }
            x <= -reach / 2 -> MugiExtSide.DELETE
            x >= reach / 2 -> MugiExtSide.SWITCH
            else -> null
        }
        return if (open != null && side != null && side != open) null else side
    }

    /** "0.8s"; a dash when it was never measured. */
    fun speed(ms: Long?): String = if (ms == null || ms <= 0) "–" else String.format(Locale.ROOT, "%.1fs", (ms / 1000.0).coerceAtLeast(0.1))

    /**
     * Under "Delete …?". [books] = your books from it, or null when that may not be said (the Library is kept closed).
     * Zero says nothing about "none": private books aren't in the number.
     */
    fun deleteWords(books: Int?, comesBack: Boolean): String {
        val which = when {
            books == null || books <= 0 -> "Books you saved from it stay in the Library with your progress."
            books == 1 -> "Your book from it stays in the Library with your progress."
            else -> "Your $books books stay in the Library with your progress."
        }
        return which + if (comesBack) " No new chapters until you add it back." else " No new chapters after this. It is not in your stores, so you can't add it back here."
    }

    /** The source "Open source" opens: one that is on, in a language you read, else the first one. */
    fun <T> toOpen(sources: List<T>, id: (T) -> Long, lang: (T) -> String, disabled: Set<String>, languages: Set<String>): T? {
        val on = sources.filter { id(it).toString() !in disabled }.ifEmpty { sources }
        return on.firstOrNull { lang(it) in languages } ?: on.firstOrNull()
    }
}
