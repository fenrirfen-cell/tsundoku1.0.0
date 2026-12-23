package eu.kanade.tachiyomi.vault

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LibraryCoverRuleTest {
    @Test fun `closes after more than a minute away`() {
        assertTrue(LibraryCoverRule.closes(leftAt = 1_000, now = 61_001, reading = false))
        assertFalse(LibraryCoverRule.closes(leftAt = 1_000, now = 61_000, reading = false))
    }

    @Test fun `stays open when you never left or a chapter is open`() {
        assertFalse(LibraryCoverRule.closes(leftAt = 0, now = 900_000, reading = false))
        assertFalse(LibraryCoverRule.closes(leftAt = 1_000, now = 900_000, reading = true))
    }
}
