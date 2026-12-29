package eu.kanade.tachiyomi.vault

import eu.kanade.tachiyomi.vault.KeepClosed.Choice
import eu.kanade.tachiyomi.vault.KeepClosed.How
import eu.kanade.tachiyomi.vault.KeepClosed.Page
import eu.kanade.tachiyomi.vault.KeepClosed.What
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KeepClosedTest {
    private fun closedPages(what: What, opened: Boolean = false) = Page.entries.filter { KeepClosed.closed(Choice(what, How.PIN), opened, it) }

    @Test
    fun `each choice closes the right pages`() {
        assertEquals(emptyList<Page>(), closedPages(What.OFF))
        assertEquals(listOf(Page.UPDATES, Page.LOCKS), closedPages(What.UPDATES))
        assertEquals(listOf(Page.LIBRARY, Page.UPDATES, Page.ABOUT_YOU, Page.LOCKS), closedPages(What.LIBRARY_AND_UPDATES))
    }

    @Test
    fun `opening one opens all of it`() {
        What.entries.forEach { assertEquals(emptyList<Page>(), closedPages(it, opened = true)) }
    }

    @Test
    fun `what gives the same away is hidden too`() {
        val updates = Choice(What.UPDATES, How.TAP)
        assertTrue(KeepClosed.hidesContinueReading(updates, false))
        assertFalse(KeepClosed.hidesLibraryMarks(updates, false))
        assertTrue(KeepClosed.hidesWidget(updates))
        // one tap isn't a lock: notifications stay as they are
        assertFalse(KeepClosed.hidesNames(updates))
        assertTrue(KeepClosed.hidesNames(updates.copy(how = How.PIN)))
        assertFalse(KeepClosed.hidesWidget(Choice()))
    }

    @Test
    fun `a PIN can't be turned off without it`() {
        val pin = Choice(What.UPDATES, How.PIN)
        assertTrue(KeepClosed.asksBeforeChange(pin, Choice(), false))
        assertTrue(KeepClosed.asksBeforeChange(pin, pin.copy(how = How.TAP), false))
        assertFalse(KeepClosed.asksBeforeChange(pin, Choice(), true))
        assertFalse(KeepClosed.asksBeforeChange(Choice(What.UPDATES, How.TAP), pin, false))
    }

    @Test
    fun `beta 79 settings come along`() {
        assertEquals(Choice(What.LIBRARY_AND_UPDATES, How.PIN), KeepClosed.from(locked = true, cover = false))
        assertEquals(Choice(What.LIBRARY_AND_UPDATES, How.TAP), KeepClosed.from(locked = false, cover = true))
        assertEquals(Choice(), KeepClosed.from(locked = false, cover = false))
    }

    @Test
    fun `wrong PINs wait longer each time, also after closing the app`() {
        assertEquals(listOf(0L, 0L, 30L, 60L, 300L, 900L, 3600L, 3600L), listOf(1, 4, 5, 6, 7, 8, 9, 50).map { PinRule.wait(it) / 1000 })
        assertEquals(0L, PinRule.waitAfterStart(3))
        assertEquals(3_600_000L, PinRule.waitAfterStart(20))
    }
}
