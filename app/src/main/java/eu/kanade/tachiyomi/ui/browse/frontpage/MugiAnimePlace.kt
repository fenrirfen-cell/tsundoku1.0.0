package eu.kanade.tachiyomi.ui.browse.frontpage

import kotlin.math.max

/** "Chap 419 (S2)": a chapter, and what it belongs to. */
internal data class MugiAnimeMark(val chapter: Double, val label: String)
internal data class MugiAnimeEnds(val starts: List<MugiAnimeMark>, val ends: List<MugiAnimeMark>)

/** A season or a part of the story: its episodes, counted from the very first, and its chapters. */
internal data class MugiAnimeSpan(val firstEpisode: Int, val lastEpisode: Int, val firstChapter: Double, val lastChapter: Double, val name: String? = null)

/**
 * Where you are in the book after [exact] (the anime stopped there for sure), or somewhere in [from]..[to] with [guess]
 * as the likely place. All null: nobody wrote it down, and then nothing is said.
 */
internal data class MugiAnimeSpot(val exact: Double? = null, val from: Double? = null, val to: Double? = null, val guess: Double? = null) {
    val known: Boolean get() = exact != null || from != null
}

/** Pure (tested): from episodes to chapters, never ahead of what you saw. */
internal object MugiAnimePlace {
    private val Chap = Regex("""ch(?:ap(?:ter)?s?)?\.?\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val Label = Regex("""\(([^()]*)\)""")
    private val NotSeason = Regex("""movie|film|ova|oad|special|recap""", RegexOption.IGNORE_CASE)

    fun marks(text: String?): List<MugiAnimeMark> = text.orEmpty().split(" / ", "\n", ";").mapNotNull { s ->
        val n = Chap.find(s)?.groupValues?.get(1)?.toDoubleOrNull() ?: return@mapNotNull null
        MugiAnimeMark(n, Label.find(s)?.groupValues?.get(1)?.trim().orEmpty())
    }

    /** "S1+OVA" is a season with something extra; "OVA" alone isn't one. */
    private fun season(m: MugiAnimeMark) = m.label.isEmpty() || !NotSeason.containsMatchIn(m.label) || m.label.contains('+') || Regex("""\bS\d|season""", RegexOption.IGNORE_CASE).containsMatchIn(m.label)

    /** The chapters of each season, when there are as many of them as seasons; else only the whole. */
    fun seasons(parts: List<Int?>, ends: MugiAnimeEnds?): List<MugiAnimeSpan> {
        val stop = ends?.ends.orEmpty().filter(::season)
        val start = ends?.starts.orEmpty().filter(::season)
        if (parts.isEmpty() || stop.isEmpty()) return emptyList()
        var from = 1
        val spans = ArrayList<MugiAnimeSpan>()
        if (stop.size == parts.size || (stop.size < parts.size && parts.drop(stop.size).all { it == null })) {
            for (i in stop.indices) {
                val n = parts[i] ?: return spans
                val first = start.getOrNull(i)?.chapter ?: spans.lastOrNull()?.let { it.lastChapter + 1 } ?: 1.0
                if (stop[i].chapter < first) return spans
                spans += MugiAnimeSpan(from, from + n - 1, first, stop[i].chapter)
                from += n
            }
        } else if (parts.all { it != null }) {
            val first = start.firstOrNull()?.chapter ?: 1.0
            val last = stop.maxOf { it.chapter }
            if (last >= first) spans += MugiAnimeSpan(1, parts.sumOf { it!! }, first, last)
        }
        return spans
    }

    fun spot(spans: List<MugiAnimeSpan>, watched: Int): MugiAnimeSpot {
        if (watched <= 0) return MugiAnimeSpot()
        val at = spans.lastOrNull { watched >= it.firstEpisode } ?: return MugiAnimeSpot()
        if (watched >= at.lastEpisode) {
            // past a part of the story, but not in the next one yet: episodes that aren't in the book
            val next = spans.getOrNull(spans.indexOf(at) + 1)
            return if (watched == at.lastEpisode || next != null) MugiAnimeSpot(exact = at.lastChapter) else MugiAnimeSpot()
        }
        val part = (watched - at.firstEpisode + 1).toDouble() / (at.lastEpisode - at.firstEpisode + 1)
        val guess = at.firstChapter + (at.lastChapter - at.firstChapter) * part
        return MugiAnimeSpot(from = at.firstChapter, to = at.lastChapter, guess = kotlin.math.floor(guess))
    }

    /** Story parts of anime that never had seasons. Parts after the one you're in are never shown. */
    fun longParts(aniListBook: Int): List<MugiAnimeSpan> = if (aniListBook == 30013) OnePiece else emptyList()

    private val OnePiece = listOf(
        listOf(1, 3, 1, 7) to "Romance Dawn", listOf(4, 8, 8, 21) to "Orange Town", listOf(9, 18, 22, 41) to "Syrup Village", listOf(19, 30, 42, 68) to "Baratie",
        listOf(31, 44, 69, 95) to "Arlong Park", listOf(45, 53, 96, 100) to "Loguetown", listOf(62, 63, 101, 105) to "Reverse Mountain", listOf(64, 67, 106, 114) to "Whisky Peak",
        listOf(70, 77, 115, 129) to "Little Garden", listOf(78, 91, 130, 154) to "Drum Island", listOf(92, 130, 155, 217) to "Alabasta", listOf(144, 152, 218, 236) to "Jaya",
        listOf(153, 195, 237, 302) to "Skypiea", listOf(207, 219, 303, 321) to "Long Ring Long Land", listOf(227, 263, 322, 374) to "Water 7", listOf(264, 312, 375, 430) to "Enies Lobby",
        listOf(313, 325, 431, 441) to "Post-Enies Lobby", listOf(337, 381, 442, 489) to "Thriller Bark", listOf(385, 405, 490, 513) to "Sabaody", listOf(408, 417, 514, 524) to "Amazon Lily",
        listOf(422, 452, 525, 549) to "Impel Down", listOf(457, 489, 550, 580) to "Marineford", listOf(490, 516, 581, 597) to "Post-War", listOf(517, 522, 598, 602) to "Return to Sabaody",
        listOf(523, 574, 603, 653) to "Fish-Man Island", listOf(579, 625, 654, 699) to "Punk Hazard", listOf(629, 746, 700, 801) to "Dressrosa", listOf(751, 779, 802, 824) to "Zou",
        listOf(783, 877, 825, 902) to "Whole Cake Island", listOf(878, 889, 903, 908) to "Levely", listOf(890, 1085, 909, 1057) to "Wano", listOf(1086, 1155, 1058, 1125) to "Egghead",
    ).map { (n, name) -> MugiAnimeSpan(n[0], n[1], n[2].toDouble(), n[3].toDouble(), name) }

    fun partOf(spans: List<MugiAnimeSpan>, episode: Int): MugiAnimeSpan? = spans.lastOrNull { episode >= it.firstEpisode }?.takeIf { it.name != null }
}

/**
 * Find my spot (owner-approved pictures, Jan 1): one page after another, a bit further each time, until one that you
 * didn't see yet. It starts early, so nothing is given away. Pure (tested).
 */
internal class MugiSpotSearch(private val chapters: List<Double>, from: Double, to: Double, guess: Double) {
    private val low = chapters.indexOfFirst { it >= from }.coerceAtLeast(0)
    private val high = chapters.indexOfLast { it <= to }.coerceAtLeast(low)
    private val step = max(3, ((high - low + 1) * 0.1).toInt())
    private data class State(val at: Int, val seen: Int?, val not: Int?)
    private val past = ArrayList<State>()
    private var now = State(
        (chapters.indexOfLast { it <= guess }.coerceIn(low, high) - ((high - low + 1) * 0.25).toInt()).coerceIn(low, high), null, null,
    )

    /** The chapter asked about now; null when the place is found. */
    val asked: Double? get() = if (found) null else chapters.getOrNull(now.at)
    private val found: Boolean get() {
        val s = now.seen
        val n = now.not
        return chapters.isEmpty() || (n != null && (s != null || n <= low)) || (s != null && s >= high)
    }

    /** The last chapter you saw; null when not even the first one of this part. */
    val seen: Double? get() = now.seen?.let(chapters::getOrNull)
    val next: Double? get() = chapters.getOrNull((now.seen ?: (low - 1)) + 1)
    val answers: Int get() = past.size

    fun yes() {
        if (found) return
        past += now
        now = State((now.at + step).coerceAtMost(high), now.at, now.not)
    }

    fun notYet() {
        if (found) return
        past += now
        now = State((now.at - step).coerceAtLeast(low), now.seen, now.at)
    }

    fun back(): Boolean {
        now = past.removeLastOrNull() ?: return false
        return true
    }
}
