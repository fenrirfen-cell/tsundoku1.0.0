package eu.kanade.tachiyomi.ui.reader

/** Books whose genre tags say they are vertical-scroll comics: their default reading mode is Long strip (unit-tested). */
object MugiWebtoonDefault {
    private val tags = setOf("manhwa", "manhua", "webtoon", "webtoons", "long strip", "korean", "chinese", "full color webtoon")

    fun isLongStrip(genres: List<String>?): Boolean =
        genres.orEmpty().any { it.lowercase().trim() in tags }
}
