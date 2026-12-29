package eu.kanade.tachiyomi.ui.browse.extension

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiExtensionRulesTest {
    private val r = MugiExtensionRules

    @Test
    fun `off only when every source is off`() {
        assertTrue(r.isOff(listOf(1, 2), setOf("1", "2", "9")))
        assertFalse(r.isOff(listOf(1, 2), setOf("1")))
        assertFalse(r.isOff(emptyList(), setOf("1")))
    }

    @Test
    fun `turning on again leaves a language you had off alone`() {
        val ids = listOf(1L, 2L, 3L)
        val went = r.toTurnOff(ids, setOf("2"))
        assertEquals(listOf(1L, 3L), went)
        assertEquals(listOf(1L, 3L), r.toTurnOn(ids, went.toSet()))
        // turned off somewhere else, or an update gave it other sources
        assertEquals(ids, r.toTurnOn(ids, emptySet()))
        assertEquals(ids, r.toTurnOn(ids, setOf(77L)))
    }

    @Test
    fun `a card opens past the half or with a flick`() {
        assertEquals(MugiExtSide.DELETE, r.settle(-60f, 0f, 100f, null))
        assertEquals(MugiExtSide.SWITCH, r.settle(60f, 0f, 100f, null))
        assertNull(r.settle(-40f, 0f, 100f, null))
        assertEquals(MugiExtSide.DELETE, r.settle(-20f, -2000f, 100f, null))
        // flicked back: it closes
        assertNull(r.settle(-80f, 2000f, 100f, MugiExtSide.DELETE))
        assertEquals(MugiExtSide.DELETE, r.settle(-90f, 0f, 100f, MugiExtSide.DELETE))
    }

    @Test
    fun `closing one side never opens the other`() {
        assertNull(r.settle(80f, 0f, 100f, MugiExtSide.DELETE))
        assertNull(r.settle(-80f, -2000f, 100f, MugiExtSide.SWITCH))
    }

    @Test
    fun `delete says how many books, but not when it may not`() {
        assertTrue(r.deleteWords(14, true).startsWith("Your 14 books stay"))
        assertTrue(r.deleteWords(1, true).startsWith("Your book from it stays"))
        assertEquals(r.deleteWords(null, true), r.deleteWords(0, true))
        assertTrue("can't add it back" in r.deleteWords(3, false))
    }

    @Test
    fun `speed in seconds`() {
        assertEquals("0.8s", r.speed(812))
        assertEquals("0.1s", r.speed(20))
        assertEquals("–", r.speed(null))
    }

    @Test
    fun `opens a source that is on, in your language`() {
        val s = listOf(1L to "es", 2L to "en", 3L to "fr")
        fun open(disabled: Set<String>, langs: Set<String>) = r.toOpen(s, { it.first }, { it.second }, disabled, langs)?.first
        assertEquals(2L, open(emptySet(), setOf("en")))
        assertEquals(1L, open(setOf("2"), setOf("en")))
        assertEquals(1L, open(setOf("1", "2", "3"), setOf("de")))
    }
}
