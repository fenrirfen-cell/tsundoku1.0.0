package eu.kanade.presentation.more

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class MugiReadingWeekTest {
    private val wednesday = LocalDate.of(2026, 12, 30)
    private fun at(day: LocalDate, minutes: Long = 10) = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli() to minutes * 60_000L

    @Test
    fun `counts this week from Monday and the days in a row`() {
        val w = mugiReadingWeek(listOf(at(wednesday), at(wednesday), at(wednesday.minusDays(1)), at(wednesday.minusDays(2)), at(wednesday.minusDays(3))), wednesday, ZoneOffset.UTC)
        w.days shouldBe listOf(1, 1, 2, 0, 0, 0, 0)
        w.today shouldBe 2
        w.chapters shouldBe 4
        w.minutes shouldBe 40
        w.inARow shouldBe 4
    }

    @Test
    fun `a day that has only begun keeps the row, a missed day ends it`() {
        mugiReadingWeek(listOf(at(wednesday.minusDays(1)), at(wednesday.minusDays(2))), wednesday, ZoneOffset.UTC).inARow shouldBe 2
        mugiReadingWeek(listOf(at(wednesday.minusDays(2))), wednesday, ZoneOffset.UTC).inARow shouldBe 0
        mugiReadingWeek(listOf(0L to 5L), wednesday, ZoneOffset.UTC).chapters shouldBe 0
    }
}
