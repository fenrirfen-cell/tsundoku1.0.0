package eu.kanade.tachiyomi.ui.browse.frontpage

/** Which look, name and place each row gets, on a source's page and on Home. The same thing is called the same everywhere. */
object MugiRowPlan {
    enum class Kind { FEATURED, POPULAR, LATEST, NEW, RECOMMENDED, FINISHED, GENRES, FORYOU, OTHER, AL_TRENDING, AL_POPULAR, AL_MANHWA, AL_TOP, AL_SEARCH }

    /** Big colored cards, a list with chapters, covers, or genre buttons with covers. */
    enum class Look { BIG, LIST, COVERS, GENRES, SURPRISE }

    /** [fill]: made from the source's own filters; its books are asked for when the row comes on screen. */
    data class Planned(val name: String, val kind: Kind, val look: Look, val row: MugiFrontRows.Row?, val fill: Boolean = false)

    private fun re(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val Kinds = listOf(
        Kind.FINISHED to re("complet|finish"),
        Kind.NEW to re("""new (series|manga|manhwa|comic|novel|title|volume)s?$|recently added|latest (novels|series)$|\bnew$"""),
        Kind.LATEST to re("""latest|updat|recent|new chap|new episode|what.?s new|releases?$"""),
        Kind.RECOMMENDED to re("recommend|for you|editor|choice|pick"),
        Kind.POPULAR to re("popular|hot|top|trend|most|rank|best|rising"),
        Kind.FEATURED to re("^featured$"),
    )
    private val PopularNames = listOf(
        re("today|daily|day") to "Popular today", re("week") to "Popular this week", re("month") to "Popular this month",
        re("all.?time") to "Popular of all time", re("trend") to "Trending", re("rating|rated|best") to "Top rated",
    )

    fun kind(name: String): Kind = Kinds.firstOrNull { it.second.containsMatchIn(name) }?.first ?: Kind.OTHER

    /** "LATEST MANGA RELEASES", "What's new" and "Recent chapters" are all Latest updates; "Latest Novels Updates" keeps its own name. */
    fun plain(name: String, kind: Kind = kind(name)): String = when (kind) {
        Kind.LATEST -> when {
            re("hot|popular").containsMatchIn(name) -> "Hot updates"
            re("project|novel|comic|volume").containsMatchIn(name) -> name
            else -> "Latest updates"
        }
        Kind.RECOMMENDED -> if (re("editor").containsMatchIn(name)) "Editor's picks" else "Recommended"
        Kind.POPULAR -> PopularNames.firstOrNull { it.first.containsMatchIn(name) }?.second ?: "Popular"
        Kind.FINISHED -> "Finished"
        Kind.NEW -> if (re("added").containsMatchIn(name)) "New here" else "New series"
        else -> name
    }

    /** A source's page: big cards, then the list, then covers. [has] = the rows this source can make from its own lists and filters. */
    fun page(rows: List<MugiFrontRows.Row>, has: List<Kind>): List<Planned> {
        val all = ArrayList<Planned>()
        for (r in rows) {
            val k = kind(r.name)
            val name = plain(r.name, k).takeIf { n -> all.none { it.name == n } } ?: r.name
            if (all.none { it.name == name }) all += Planned(name, k, Look.COVERS, r)
        }
        for (k in has) {
            if (all.size >= FULL) break
            if (all.none { it.kind == k }) all += Planned(FillNames.getValue(k), k, if (k == Kind.GENRES) Look.GENRES else Look.COVERS, null, true)
        }
        val big = listOf(Kind.FEATURED, Kind.RECOMMENDED, Kind.POPULAR).firstNotNullOfOrNull { k -> all.firstOrNull { it.kind == k } }
        val list = all.firstOrNull { p -> p.kind == Kind.LATEST && (p.row?.books?.let { b -> b.count { it.chapter != null } >= .6 * b.size } ?: false) }
        return listOfNotNull(big?.copy(look = Look.BIG), list?.copy(look = Look.LIST)) + all.filter { it !== big && it !== list }
    }

    /** So many rows a page gets when its site has less (owner, Dec 30: fuller plugin pages; 4 before). */
    const val FULL = 7

    private val FillNames = mapOf(
        Kind.POPULAR to "Popular", Kind.LATEST to "Latest updates", Kind.GENRES to "Genres", Kind.FINISHED to "Finished",
        Kind.NEW to "New series", Kind.RECOMMENDED to "Recommended", Kind.FEATURED to "Featured", Kind.FORYOU to "For you", Kind.OTHER to "More",
    )

    /** "3 hours ago" is "3h" next to a chapter. */
    fun short(ago: String?): String? {
        val m = re("""(\d+)\s*(min|m|h|d|w)""").find(ago ?: return null) ?: return ago
        return m.groupValues[1] + m.groupValues[2].lowercase().take(1)
    }

    // ---- Home, all sources together ----

    /** Small words and marks don't make it another book. */
    fun same(title: String): String = title.lowercase().replace(Regex("['’]"), "")
        .replace(Regex("""\b(the|a|an|manga|manhwa|manhua|novel|official|colored|uncensored)\b"""), "").filter { it.isLetterOrDigit() }.ifEmpty { title }

    /** The same book under another name: AniList knows the English, Japanese and short ones (owner, Jan 1: are the rows really different?). */
    private val other = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun know(names: List<String>) {
        val keys = names.map(::same).filter { it.length >= 5 }.distinct()
        if (keys.size < 2) return
        val one = keys.firstNotNullOfOrNull { other[it] } ?: keys.first()
        keys.forEach { other.putIfAbsent(it, one) }
    }

    /** What a book is called for telling books apart. */
    fun known(title: String): String = same(title).let { other[it] ?: it }

    /**
     * One book from each source in turn, never the same book twice on the page ([used] goes along from row to row).
     * [popular]: books on more than one of your sources go first. Under [least] books it isn't a row.
     */
    fun <T> mix(sources: List<List<T>>, used: MutableSet<String>, max: Int, popular: Boolean = false, least: Int = 4, title: (T) -> String): List<T> {
        val lists = sources.filter { it.isNotEmpty() }
        val on = HashMap<String, Int>()
        if (popular) lists.forEach { l -> l.take(15).map { same(title(it)) }.toSet().forEach { on.merge(it, 1, Int::plus) } }
        val turn = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        val order = if (popular) turn.sortedByDescending { b -> (on[same(title(b))] ?: 0).takeIf { it > 1 } ?: 0 } else turn
        val mine = LinkedHashMap<String, T>()
        for (b in order) {
            if (mine.size == max) break
            val k = same(title(b))
            if (k !in used) mine.putIfAbsent(k, b)
        }
        if (mine.size < least) return emptyList()
        used += mine.keys
        return mine.values.toList()
    }
}
