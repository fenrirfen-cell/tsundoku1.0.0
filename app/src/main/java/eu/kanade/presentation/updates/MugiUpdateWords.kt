package eu.kanade.presentation.updates

/** Short words for the cards in Updates and History. */
object MugiUpdateWords {
    private val named = Regex("""(?i)\b(?:chapter|chap|ch|episode|ep)\.?\s*(\d+(?:\.\d+)?)""")
    private val leading = Regex("""^\s*#?(\d+(?:\.\d+)?)\b""")

    /** "Vol. 3 Chapter 674 - The End" = "674"; null when there's no number to be sure of. */
    fun number(name: String): String? = (named.find(name) ?: leading.find(name))?.groupValues?.get(1)?.let(::tidy)

    fun number(n: Double): String = tidy(n.toString())

    private fun tidy(n: String): String = (if ('.' in n) n.trimEnd('0').trimEnd('.') else n).let { it.trimStart('0').ifEmpty { "0" } }.let { if (it.startsWith(".")) "0$it" else it }

    /** The chapters on one card, oldest first: "Chapter 674", "Ch. 673, 674" or "Ch. 670 to 674". */
    fun chapters(names: List<String>): String {
        if (names.isEmpty()) return ""
        if (names.size == 1) return names[0]
        val numbers = names.map { number(it) ?: return "${names.size} chapters" }.distinct().sortedBy { it.toDouble() }
        return when (numbers.size) {
            1 -> "Ch. ${numbers[0]}"
            2 -> "Ch. ${numbers[0]}, ${numbers[1]}"
            else -> "Ch. ${numbers.first()} to ${numbers.last()}"
        }
    }

    /** How far you are, 0..1. [at] is the chapter's own number, which can start again in every volume: then what you've read counts. */
    fun part(at: Double, total: Long, read: Long): Float? = when {
        total <= 0 -> null
        at > 0 && at <= total && at >= read * 0.5 -> (at / total).toFloat()
        else -> (read.toFloat() / total).coerceIn(0f, 1f)
    }
}
