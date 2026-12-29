package eu.kanade.tachiyomi.vault

/** How long to wait after wrong PINs. Four digits are only 10,000 tries: this makes going through them take months. */
object PinRule {
    const val FREE = 5
    private val Waits = longArrayOf(30_000L, 60_000L, 5 * 60_000L, 15 * 60_000L, 60 * 60_000L)

    /** After the 5th wrong try 30 s, then 1, 5 and 15 minutes, then an hour for every next one. */
    fun wait(fails: Int): Long = if (fails < FREE) 0L else Waits[(fails - FREE).coerceAtMost(Waits.lastIndex)]

    /** "30 s", "5 min": an hour isn't "3600 s". */
    fun words(seconds: Int): String = if (seconds < 60) "$seconds s" else "${(seconds + 59) / 60} min"

    /** The app starts and there were wrong tries before: the last wait counts again. */
    fun waitAfterStart(fails: Int): Long = wait(fails)
}
