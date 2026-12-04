package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiContinueQueueTest {
    private data class H(val id: Long, val at: Long)

    @Test
    fun `newest reading first, ties by id, duplicates once, capped at 10`() {
        val items = listOf(H(3, 100), H(1, 300), H(2, 300), H(1, 50)) + (10L..30L).map { H(it, 10) }
        val out = continueOrder(items, { it.at }, { it.id })
        assertEquals(listOf(1L, 2L, 3L), out.take(3).map { it.id })
        assertEquals(10, out.size)
        assertEquals(out.size, out.map { it.id }.toSet().size)
    }

    @Test
    fun `saved books only in their own category, unsaved only in All`() {
        assertTrue(continueEligible(saved = true, inCategory = true, allowUnsaved = false))
        assertFalse(continueEligible(saved = true, inCategory = false, allowUnsaved = true))
        assertTrue(continueEligible(saved = true, inCategory = null, allowUnsaved = true))
        assertTrue(continueEligible(saved = false, inCategory = null, allowUnsaved = true))
        assertFalse(continueEligible(saved = false, inCategory = false, allowUnsaved = false))
    }

    @Test
    fun `hold threshold is within the 450 to 500 ms window`() {
        assertTrue(eu.kanade.presentation.components.MugiRevealHoldMs in 450L..500L)
    }
}

class MugiContinueDedupTest {
    private data class B(val id: Long, val title: String, val links: List<Pair<Long, Long>>)

    @Test
    fun `same tracker entry from two sources counts once, newest kept`() {
        val newest = B(2, "Blue Flame", listOf(1L to 555L))
        val older = B(1, "Blue Flame (other source)", listOf(1L to 555L, 2L to 9L))
        val out = dedupeVerified(listOf(newest, older)) { verifiedTrackKeys(it.links) }
        assertEquals(listOf(2L), out.map { it.id })
    }

    @Test
    fun `identical titles without a verified link are never merged`() {
        val a = B(1, "Blue Flame", emptyList())
        val b = B(2, "Blue Flame", emptyList())
        val c = B(3, "Blue Flame", listOf(1L to 0L)) // remote ID 0 = not really linked
        val out = dedupeVerified(listOf(a, b, c)) { verifiedTrackKeys(it.links) }
        assertEquals(3, out.size)
    }
}
