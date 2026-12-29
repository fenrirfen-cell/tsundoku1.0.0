package eu.kanade.tachiyomi.ui.browse.frontpage

/**
 * How a source writes down its books. One saves "/series/ID/Name", another only "ID", a third the whole address; a book
 * saved the wrong way wouldn't open. It's learned from books the source gave us, and only used when it's right for all of them.
 */
object MugiBookAddress {
    private fun path(url: String) = url.substringAfter("://").substringBefore('#').substringBefore('?').let { if ('/' in it) "/" + it.substringAfter('/') else "/" }

    private fun ways(url: String): List<String?> {
        val parts = path(url).split('/').filter { it.isNotEmpty() }
        val whole = parts.joinToString("/")
        val from = url.substringBefore('#').substringBefore('?').trimEnd('/')
        return buildList {
            for (w in listOf(whole)) { add("/$w"); add("/$w/"); add(w); add("$w/") }
            add(from); add("$from/")
            // one part ("ID"), or the end from some part on ("ID/Name"); a missing part is a null, so the places stay the same
            for (i in 0 until MAX) {
                val one = parts.getOrNull(i)
                add(one); add(one?.let { "/$it" }); add(one?.let { "/$it/" })
                val rest = parts.drop(i).takeIf { i > 0 && it.size > 1 }?.joinToString("/")
                add(rest); add(rest?.let { "/$it" }); add(rest?.let { "/$it/" })
            }
        }
    }

    private const val MAX = 5

    /** [known]: how the source saved a book, and that book's address on the site. Null when no one way fits all of them. */
    fun learn(known: List<Pair<String, String>>): ((String) -> String?)? {
        val books = known.filter { it.first.isNotBlank() && it.second.startsWith("http", true) }.distinctBy { it.first }
        if (books.size < 3) return null
        val each = books.map { (saved, url) -> ways(url).map { it == saved } }
        val way = each[0].indices.firstOrNull { i -> each.all { it[i] } } ?: return null
        return { url -> ways(url)[way] }
    }
}
