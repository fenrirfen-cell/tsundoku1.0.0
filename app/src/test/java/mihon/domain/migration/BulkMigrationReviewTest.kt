package mihon.domain.migration

import mihon.domain.migration.MigrationAlignment.Ch
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BulkMigrationReviewTest {
    private fun align(oldRead: Int, newCount: Int) = MigrationAlignment.align(
        (1..oldRead).map { Ch(it.toLong(), it.toDouble(), "Chapter $it", read = true) },
        (1..newCount).map { Ch(100L + it, it.toDouble(), "Chapter $it") },
    )

    @Test
    fun aClearMatchIsTickedByDefault() {
        val r = BulkMigrationReview.assess("The Lantern Keeper", emptyList(), "Lantern Keeper, The", false, false, align(5, 8), null)
        // word order differs: treated as uncertain, so it must be ticked by hand
        assertFalse(r.includedByDefault)
        val ok = BulkMigrationReview.assess("The Lantern Keeper", emptyList(), "The Lantern Keeper (Official)", false, false, align(5, 8), null)
        assertTrue(ok.includedByDefault)
    }

    @Test
    fun aDifferentWorkOrFormatIsNeverTickedByDefault() {
        assertFalse(BulkMigrationReview.assess("Harbor of Glass", emptyList(), "Salt Roads", false, false, align(3, 3), null).includedByDefault)
        assertFalse(BulkMigrationReview.assess("Harbor of Glass", emptyList(), "Harbor of Glass", true, false, align(3, 3), null).includedByDefault)
    }

    @Test
    fun anAlternativeTitleCounts() {
        assertTrue(BulkMigrationReview.assess("Garasu no Minato", listOf("Harbor of Glass"), "Harbor of Glass", false, false, align(3, 3), null).includedByDefault)
    }

    @Test
    fun readingThatDoesNotLineUpIsFlagged() {
        val r = BulkMigrationReview.assess("Harbor of Glass", emptyList(), "Harbor of Glass", false, false, align(10, 2), null)
        assertTrue(r.uncertain)
        assertTrue(r.problems.any { it.contains("no reliable match") })
    }

    @Test
    fun secretLibraryBlocksAreNeverIncluded() {
        assertFalse(BulkMigrationReview.assess("Harbor of Glass", emptyList(), "Harbor of Glass", false, false, align(3, 3), "private").includedByDefault)
    }
}
