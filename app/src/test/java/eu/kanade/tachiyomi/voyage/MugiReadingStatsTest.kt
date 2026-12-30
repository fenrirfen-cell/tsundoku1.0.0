package eu.kanade.tachiyomi.voyage

import eu.kanade.tachiyomi.voyage.MugiReadingStats.Read
import eu.kanade.tachiyomi.voyage.MugiReadingStats.Span
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MugiReadingStatsTest {
    private val zone = ZoneId.of("America/New_York")
    private val today = LocalDate.of(2026, 12, 29) // a Tuesday
    private val min = 60_000L
    private var n = 0L
    private fun read(day: LocalDate, hour: Int, minutes: Int, book: Long = 1) = Read(book, n++, LocalDateTime.of(day.year, day.month, day.dayOfMonth, hour, 5).atZone(zone).toInstant().toEpochMilli(), minutes * min)

    @Test fun `days in a row, today may still be empty`() {
        val d = (1L..3L).map { today.minusDays(it) }.toSet()
        MugiReadingStats.inARow(d, today) shouldBe 3
        MugiReadingStats.inARow(d + today, today) shouldBe 4
        MugiReadingStats.inARow(setOf(today.minusDays(2)), today) shouldBe 0
        MugiReadingStats.longest(d + today.minusDays(9)) shouldBe 3
        MugiReadingStats.longest(emptySet()) shouldBe 0
    }

    @Test fun `the bars of a week, a month and a year`() {
        val days = MugiReadingStats.days(listOf(read(today, 20, 30), read(today.minusDays(1), 9, 60), read(today.minusDays(2), 9, 90)), zone)
        val week = MugiReadingStats.bars(Span.WEEK, days, today)
        week.map { it.ms / min } shouldBe listOf(60L, 30L, 0L, 0L, 0L, 0L, 0L)
        week.indexOfFirst { it.now } shouldBe 1
        MugiReadingStats.bars(Span.MONTH, days, today).let { m -> m.size shouldBe 5; m.last().name shouldBe "29–31"; m.sumOf { it.ms } / min shouldBe 180L }
        MugiReadingStats.bars(Span.YEAR, days, today).last().ms / min shouldBe 180L
        MugiReadingStats.bars(Span.ALL, emptyMap(), today).single().name shouldBe "2026"
    }

    @Test fun `compared up to the same day only`() {
        // last week: Monday 60, and a big Saturday that isn't fair to compare a Tuesday with
        val days = MugiReadingStats.days(listOf(read(today.minusDays(8), 9, 60), read(today.minusDays(3), 9, 500), read(today, 9, 90)), zone)
        MugiReadingStats.change(Span.WEEK, days, today) shouldBe 50
        MugiReadingStats.change(Span.ALL, days, today) shouldBe null
        MugiReadingStats.change(Span.WEEK, MugiReadingStats.days(listOf(read(today, 9, 90)), zone), today) shouldBe null
    }

    @Test fun `most read, and when`() {
        val r = listOf(read(today, 21, 10, 1), read(today, 22, 40, 2), read(today, 23, 5, 1), read(today.minusDays(40), 8, 900, 3))
        MugiReadingStats.top(r, MugiReadingStats.start(Span.WEEK, today), zone, 3).map { it.book } shouldBe listOf(2L, 1L)
        MugiReadingStats.top(r, null, zone, 1).single().book shouldBe 3L
        MugiReadingStats.best(MugiReadingStats.hours(r.take(3), zone)) shouldBe 20
        MugiReadingStats.days(r, zone).getValue(today).books shouldBe listOf(2L, 1L)
    }

    @Test fun `genres that say something`() {
        MugiReadingStats.genres(listOf(listOf("Manga", "action", "Fantasy"), listOf("Action", "Romance"), emptyList())) shouldBe listOf("Action" to 2, "Fantasy" to 1, "Romance" to 1)
    }

    @Test fun `milestones say how far it still is`() {
        val m = MugiReadingStats.miles(5263, 16, 12, 290 * 3_600_000L)
        m.count { it.got } shouldBe 3
        m.first { it.got }.name shouldBe "5,000"
        m.first { !it.got }.line shouldBe "4,737 to go"
        m.first { it.name == "30 days" }.line shouldBe "18 to go"
        MugiReadingStats.miles(0, 0, 0, 0L).none { it.got } shouldBe true
    }

    @Test fun `time in words`() {
        listOf(0L, 5L, 60L, 564L, 17_400L).map { MugiReadingStats.time(it * min) } shouldBe listOf("0m", "5m", "1h", "9h 24m", "12d 2h")
    }
}
