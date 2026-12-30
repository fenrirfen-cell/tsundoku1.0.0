package eu.kanade.tachiyomi.voyage

import eu.kanade.tachiyomi.data.library.MugiDropped
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.flow.first
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Your reading in numbers (owner, Dec 29). The app keeps one line for each chapter: when you read it last and for how long.
 * Reading a chapter again therefore moves it to the newest day. Private books are never in here, not even while the Private
 * Library is open, and there is nothing at all while Read is locked or the Library is kept closed.
 */
object MugiReadingStats {
    class Read(val book: Long, val chapter: Long, val at: Long, val ms: Long)
    class Book(val id: Long, val title: String, val cover: MangaCover, val novel: Boolean)

    /** The book you're in. */
    class Now(val book: Book, val chapter: Long, val number: Double, val read: Long, val total: Long)
    class All(val reads: List<Read>, val books: Map<Long, Book>, val nows: List<Now>, val genres: List<Pair<String, Int>>, val saved: Int)

    val Nothing = All(emptyList(), emptyMap(), emptyList(), emptyList(), 0)

    suspend fun load(): All {
        if (Vault.readHidden() || Vault.hidesLibraryMarks() || Vault.currentView().secret) return Nothing
        val history = Injekt.get<GetHistory>().subscribe("", Long.MAX_VALUE).first().filterNot { Vault.isPrivate(it.mangaId) }
        val library = runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList()).filterNot { Vault.isPrivate(it.id) }.distinctBy { it.id }
        val byId = library.associateBy { it.id }
        val books = HashMap<Long, Book>()
        history.forEach { h -> books.getOrPut(h.mangaId) { Book(h.mangaId, h.title, h.coverData, h.isNovel) } }
        val nows = history.filter { (it.readAt?.time ?: 0L) > 0L }.groupBy { it.mangaId }.values.mapNotNull { list -> list.maxByOrNull { it.readAt?.time ?: 0L } }
            .sortedByDescending { it.readAt?.time ?: 0L }
            .mapNotNull { h ->
                val b: LibraryManga? = byId[h.mangaId]
                // done with it, or you put it away yourself
                if (b != null && (b.totalChapters in 1..b.readCount || MugiDropped.of(b.manga) != null)) return@mapNotNull null
                Now(books.getValue(h.mangaId), h.chapterId, h.chapterNumber, b?.readCount ?: 0L, b?.totalChapters ?: 0L)
            }.take(12)
        return All(
            history.mapNotNull { h -> h.readAt?.time?.takeIf { it > 0L }?.let { Read(h.mangaId, h.chapterId, it, h.readDuration.coerceAtLeast(0L)) } },
            books, nows, genres(library.map { it.manga.genre.orEmpty() }), library.size,
        )
    }

    // ---- plain sums, tested ----

    class Day(val ms: Long, val chapters: Int, val books: List<Long>)

    fun days(reads: List<Read>, zone: ZoneId): Map<LocalDate, Day> = reads.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.mapValues { (_, r) ->
        Day(r.sumOf { it.ms }, r.size, r.groupBy { it.book }.entries.sortedWith(compareByDescending<Map.Entry<Long, List<Read>>> { e -> e.value.sumOf { it.ms } }.thenByDescending { it.value.size }).map { it.key })
    }

    /** Days in a row until now; a day that has only begun doesn't break it. */
    fun inARow(read: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in read) today else today.minusDays(1)
        var n = 0
        while (day in read) { n++; day = day.minusDays(1) }
        return n
    }

    fun longest(read: Set<LocalDate>): Int {
        var best = 0
        read.forEach { d ->
            if (d.minusDays(1) !in read) {
                var n = 1
                while (d.plusDays(n.toLong()) in read) n++
                best = maxOf(best, n)
            }
        }
        return best
    }

    enum class Span(val word: String, val said: String) { WEEK("Week", "this week"), MONTH("Month", "this month"), YEAR("Year", "this year"), ALL("All", "in all") }

    /** One bar of the chart. */
    class Bar(val name: String, val ms: Long, val now: Boolean)

    fun start(span: Span, today: LocalDate): LocalDate? = when (span) {
        Span.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Span.MONTH -> today.withDayOfMonth(1)
        Span.YEAR -> today.withDayOfYear(1)
        Span.ALL -> null
    }

    fun bars(span: Span, days: Map<LocalDate, Day>, today: LocalDate): List<Bar> {
        fun sum(from: LocalDate, until: LocalDate) = days.entries.sumOf { (d, v) -> if (d in from..until) v.ms else 0L }
        val from = start(span, today)
        return when (span) {
            Span.WEEK -> (0L..6L).map { i -> from!!.plusDays(i).let { d -> Bar("MTWTFSS"[i.toInt()].toString(), sum(d, d), d == today) } }
            Span.MONTH -> {
                val last = YearMonth.from(today).atEndOfMonth()
                generateSequence(from!!) { it.plusDays(7) }.takeWhile { !it.isAfter(last) }.map { d ->
                    val end = minOf(d.plusDays(6), last)
                    Bar("${d.dayOfMonth}–${end.dayOfMonth}", sum(d, end), today in d..end)
                }.toList()
            }
            Span.YEAR -> (1..12).map { m -> YearMonth.of(today.year, m).let { Bar("JFMAMJJASOND"[m - 1].toString(), sum(it.atDay(1), it.atEndOfMonth()), m == today.monthValue) } }
            Span.ALL -> {
                val first = minOf(days.keys.minOrNull()?.year ?: today.year, today.year)
                (maxOf(first, today.year - 5)..today.year).map { y -> Bar(y.toString(), sum(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31)), y == today.year) }
            }
        }
    }

    /** More or less than the time before, up to the same day in it; null when there is nothing to compare with. */
    fun change(span: Span, days: Map<LocalDate, Day>, today: LocalDate): Int? {
        val from = start(span, today) ?: return null
        val before = when (span) {
            Span.WEEK -> from.minusWeeks(1)
            Span.MONTH -> from.minusMonths(1)
            else -> from.minusYears(1)
        }
        val until = minOf(before.plusDays(today.toEpochDay() - from.toEpochDay()), from.minusDays(1))
        val was = days.entries.sumOf { (d, v) -> if (d in before..until) v.ms else 0L }
        val now = days.entries.sumOf { (d, v) -> if (d in from..today) v.ms else 0L }
        // a few minutes last time would make any day look like a record
        if (was < 10 * 60_000L) return null
        return ((now - was) * 100 / was).toInt()
    }

    class Top(val book: Long, val ms: Long, val chapters: Int)

    fun top(reads: List<Read>, from: LocalDate?, zone: ZoneId, max: Int): List<Top> {
        val since = from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0L
        return reads.filter { it.at >= since }.groupBy { it.book }.map { (b, r) -> Top(b, r.sumOf { it.ms }, r.size) }
            .sortedWith(compareByDescending<Top> { it.ms }.thenByDescending { it.chapters }).take(max)
    }

    /** How much you read in each hour of the day. */
    fun hours(reads: List<Read>, zone: ZoneId): LongArray = LongArray(24).also { out -> reads.forEach { out[Instant.ofEpochMilli(it.at).atZone(zone).hour] += it.ms.coerceAtLeast(1L) } }

    /** The four hours in a row you read the most in: the hour they start. */
    fun best(hours: LongArray): Int = (0..23).maxByOrNull { h -> (0..3).sumOf { hours[(h + it) % 24] } } ?: 20

    /** Each book counts for its first three genres that say something. */
    fun genres(books: List<List<String>>): List<Pair<String, Int>> = books
        .flatMap { g -> g.map { it.trim() }.filter { it.length in 3..22 && it.lowercase() !in Kinds }.distinctBy { it.lowercase() }.take(3) }
        .groupBy { it.lowercase() }.map { (_, v) -> v.first().replaceFirstChar { it.uppercase() } to v.size }.sortedByDescending { it.second }

    private val Kinds = setOf("manga", "manhwa", "manhua", "webtoon", "webtoons", "novel", "novels", "light novel", "comic", "comics", "full color", "long strip", "web comic", "official colored", "adaptation", "ongoing", "completed")

    class Mile(val name: String, val line: String, val got: Boolean, val part: Float)

    /** The highest one you have, and the next one, for chapters, days in a row and time. */
    fun miles(chapters: Int, longest: Int, row: Int, ms: Long): List<Mile> {
        val out = mutableListOf<Mile>()
        val hours = (ms / 3_600_000L).toInt()
        fun step(have: Int, now: Int, steps: List<Int>, name: (Int) -> String, line: String, togo: (Int) -> String) {
            steps.lastOrNull { it <= have }?.let { out += Mile(name(it), line, true, 1f) }
            steps.firstOrNull { it > have }?.let { out += Mile(name(it), togo(it - now), false, (now.toFloat() / it).coerceIn(0f, 1f)) }
        }
        step(chapters, chapters, listOf(10, 50, 100, 500, 1_000, 2_500, 5_000, 10_000, 25_000, 50_000), { "%,d".format(java.util.Locale.US, it) }, "chapters") { "%,d to go".format(java.util.Locale.US, it) }
        step(longest, row, listOf(3, 7, 14, 30, 60, 100, 200, 365), { "$it days" }, "in a row") { "$it to go" }
        step(hours, hours, listOf(1, 10, 24, 50, 100, 250, 500, 1_000, 2_500), { "$it h" }, "read") { "$it h to go" }
        return out.sortedByDescending { it.got }
    }

    fun time(ms: Long): String {
        val m = ms / 60_000L
        return when {
            m < 1 -> "0m"
            m < 60 -> "${m}m"
            m < 24 * 60 -> if (m % 60 == 0L) "${m / 60}h" else "${m / 60}h ${m % 60}m"
            else -> "${m / 1440}d ${m % 1440 / 60}h"
        }
    }
}
