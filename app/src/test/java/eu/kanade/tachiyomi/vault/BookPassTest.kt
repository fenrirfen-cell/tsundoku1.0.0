package eu.kanade.tachiyomi.vault

import eu.kanade.presentation.vault.lastPrivateRead
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BookPassTest {
    private val private = setOf(1L, 2L)
    private val page = BookPass(1L, BookPass.From.PAGE)

    @Test
    fun `a pass opens its own book and no other private book`() {
        assertTrue(BookPassRule.hidden(1L, private, unlocked = false, pass = null))
        assertFalse(BookPassRule.hidden(1L, private, unlocked = false, pass = page))
        assertTrue(BookPassRule.hidden(2L, private, unlocked = false, pass = page))
        assertFalse(BookPassRule.hidden(9L, private, unlocked = false, pass = null))
        assertFalse(BookPassRule.hidden(2L, private, unlocked = true, pass = null))
    }

    @Test
    fun `only private books get one, never while Read is locked`() {
        assertTrue(BookPassRule.mayGive(1L, private, readLocked = false))
        assertFalse(BookPassRule.mayGive(9L, private, readLocked = false))
        assertFalse(BookPassRule.mayGive(1L, private, readLocked = true))
    }

    @Test
    fun `closing the chapter keeps the book page's pass, leaving the page ends it`() {
        assertEquals(page, BookPassRule.afterLeaving(page, 1L, BookPass.From.READER))
        assertEquals(page, BookPassRule.afterLeaving(page, 2L, BookPass.From.PAGE))
        assertNull(BookPassRule.afterLeaving(page, 1L, BookPass.From.PAGE))
        assertNull(BookPassRule.afterLeaving(null, 1L, BookPass.From.PAGE))
    }

    @Test
    fun `the quick sheet shows the last three different private books and no regular one`() {
        val history = listOf(1L to 10L, 9L to 99L, 2L to 50L, 1L to 70L, 2L to 0L)
        val shown = lastPrivateRead(history, private, 3, { it.first }, { it.second })
        assertEquals(listOf(1L to 70L, 2L to 50L), shown)
        assertEquals(1, lastPrivateRead(history, private, 1, { it.first }, { it.second }).size)
        assertTrue(lastPrivateRead(history, emptySet(), 3, { it.first }, { it.second }).isEmpty())
    }
}
