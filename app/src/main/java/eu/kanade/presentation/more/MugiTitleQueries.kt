package eu.kanade.presentation.more

/**
 * Searching your sources for a work identified in a catalog (Cinema "Find in Library", adaptation links).
 * Plugins index works by different names: the English title, the romanized title, the original title or a shortened
 * light-novel title. One long translated title often finds nothing, or something unrelated.
 *
 * [queries] (pure, tested) gives the names to try, best first: each stated title as given (catalog order: English,
 * romanized, original, then alternates), plus the leading part of very long titles (before ":" "~" " - " "(" "!"),
 * de-duplicated ignoring case and punctuation. Nothing is invented; every query is one of the work's own names or the
 * start of one. A search result is never a verified match: you confirm it on its page.
 */
object MugiTitleQueries {

    data class Query(val text: String, val label: String)

    fun queries(names: List<String>, max: Int = 8): List<Query> {
        val out = LinkedHashMap<String, Query>()
        fun add(t: String, label: String) {
            val s = t.trim().trim('"', '“', '”').replace(Regex("\\s+"), " ")
            val k = BookMatchRules.normalize(s)
            if (k.length >= 2 && k !in out) out[k] = Query(s, label)
        }
        val cleaned = names.map { it.trim() }.filter { it.isNotBlank() }
        cleaned.forEachIndexed { i, n ->
            val script = BookMatchRules.scriptOf(n)
            val label = when {
                script == BookMatchRules.Script.KANA || script == BookMatchRules.Script.HAN || script == BookMatchRules.Script.HANGUL -> "Original title"
                i == 0 -> "Catalog title"
                else -> "Alternate title"
            }
            add(n, label)
        }
        // shortened forms of long Latin titles (light-novel style), after the full names
        cleaned.filter { BookMatchRules.scriptOf(it) == BookMatchRules.Script.LATIN }.forEach { n ->
            val head = n.split(Regex("\\s*(:|~|～| - | – | — |\\(|!|\\?)\\s*")).firstOrNull()?.trim().orEmpty()
            if (head != n.trim() && head.split(' ').count { it.isNotBlank() } >= 2) add(head, "Shortened")
            // the first words of a very long title (no punctuation to split on)
            val words = n.split(' ').filter { it.isNotBlank() }
            if (words.size >= 9) add(words.take(5).joinToString(" "), "Shortened")
        }
        return out.values.take(max)
    }
}
