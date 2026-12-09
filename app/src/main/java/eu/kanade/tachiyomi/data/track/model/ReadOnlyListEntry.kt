package eu.kanade.tachiyomi.data.track.model

/**
 * One work on your own tracker list, read only (book identification; nothing is ever written back). [ids] uses the
 * catalog keys of book identification: "al", "mal", "mu", "kt", "nu". [type] is the tracker's own format word.
 */
data class ReadOnlyListEntry(
    val tracker: String,
    val ids: Map<String, String>,
    val names: List<String>,
    val type: String?,
)
