package mihon.domain.migration

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiMigrationCarryTest {
    @Test
    fun bookmarksMoveToMatchedChaptersAndPagesOnlyWhereSafe() {
        val lines = setOf("1|14|100|Salt Roads begins", "2|7|200|a | note with bars", "3|5|300|unmatched")
        val moved = MugiMigrationCarry.mapBookmarkLines(lines, mapOf(1L to 11L, 2L to 12L), positionSafe = setOf(12L))
        assertEquals(setOf("11|0|100|Salt Roads begins", "12|7|200|a | note with bars"), moved)
    }

    @Test
    fun journalEntriesSurviveARoundTrip() {
        val job = MugiMigrationCarry.Job(
            oldId = 5, newId = 9, replace = true,
            chapters = mapOf(1L to 11L, 2L to 12L), positionSafe = setOf(12L),
            newSource = 200, oldSource = 100, oldUrl = "/novel/lantern|keeper?x=1", oldTitle = "The Lantern | Keeper",
        )
        assertEquals(job, MugiMigrationCarry.Job.decode(job.encode()))
    }
}
