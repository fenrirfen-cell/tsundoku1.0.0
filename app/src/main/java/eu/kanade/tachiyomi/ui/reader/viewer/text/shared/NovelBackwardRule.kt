package eu.kanade.tachiyomi.ui.reader.viewer.text.shared

/**
 * MugiVerse: when a novel's saved position may move backwards.
 *
 * Small steps back (up to the allowance, normally 10%) are ordinary reading. Bigger drops are
 * usually layout blips (a stray 0% while the page rebuilds) and are ignored, as before. A deliberate
 * jump (the progress slider, Back to top, a seek from the page's own controls) is announced first
 * with its target; a report that lands on that target within [WINDOW_MS] is saved however far back
 * it is. Anything else, including a 0% that arrives while a jump to 40% is pending, is still refused.
 */
object NovelBackwardRule {
    const val WINDOW_MS = 10_000L
    private const val TARGET_SLACK = 3

    data class Seek(val target: Int, val at: Long)

    fun accept(current: Int, next: Int, allowance: Int, seek: Seek?, now: Long): Boolean {
        if (next == current) return false
        if (next >= current - allowance) return true
        return matchesSeek(next, seek, now)
    }

    fun matchesSeek(next: Int, seek: Seek?, now: Long): Boolean =
        seek != null && now - seek.at in 0..WINDOW_MS && kotlin.math.abs(next - seek.target) <= TARGET_SLACK
}
