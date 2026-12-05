package eu.kanade.tachiyomi.vault

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LibraryViewTest {
    private val priv = setOf(2L, 4L)
    private val all = listOf(1L, 2L, 3L, 4L, 5L)

    @Test fun `locked shows only public books`() {
        val v = LibraryView(priv, unlocked = false, secret = false, generation = 1)
        assertEquals(listOf(1L, 3L, 5L), v.filter(all) { it })
    }

    @Test fun `secret flag without unlock never shows private books`() {
        val v = LibraryView(priv, unlocked = false, secret = true, generation = 1)
        assertEquals(listOf(1L, 3L, 5L), v.filter(all) { it })
    }

    @Test fun `verified secret view shows only private books`() {
        val v = LibraryView(priv, unlocked = true, secret = true, generation = 2)
        assertEquals(listOf(2L, 4L), v.filter(all) { it })
    }

    @Test fun `verified normal view keeps the collections apart`() {
        val v = LibraryView(priv, unlocked = true, secret = false, generation = 2)
        assertEquals(listOf(1L, 3L, 5L), v.filter(all) { it })
    }

    @Test fun `empty secret collection is empty, not the regular one`() {
        val v = LibraryView(emptySet(), unlocked = true, secret = true, generation = 3)
        assertTrue(v.filter(all) { it }.isEmpty())
    }

    @Test fun `selection privacy is explicit for mixed picks`() {
        assertEquals(SelectionPrivacy.NONE, selectionPrivacy(emptyList(), priv))
        assertEquals(SelectionPrivacy.ALL_PUBLIC, selectionPrivacy(listOf(1L, 3L), priv))
        assertEquals(SelectionPrivacy.ALL_PRIVATE, selectionPrivacy(listOf(2L, 4L), priv))
        assertEquals(SelectionPrivacy.MIXED, selectionPrivacy(listOf(1L, 2L), priv))
    }

    @Test fun `undo bar message never names books`() {
        val c = PrivacyChange(setOf(7L, 8L), madePrivate = true, generation = 1)
        assertEquals("2 books hidden", c.message)
        assertEquals("1 book made public", PrivacyChange(setOf(7L), madePrivate = false, generation = 1).message)
        assertFalse(c.message.contains("7"))
    }
}
