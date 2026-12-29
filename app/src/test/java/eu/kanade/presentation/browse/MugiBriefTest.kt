package eu.kanade.presentation.browse

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiBriefTest {
    @Test
    fun `only the word chapter gets short`() {
        assertEquals("Ch. 120", brief("Chapter 120"))
        assertEquals("Ch. 12.5: Rain", brief("chapter 12.5: Rain"))
        assertEquals("Vol. 2 Chapter 3", brief("Vol. 2 Chapter 3"))
        assertEquals("Chapter One", brief("Chapter One"))
    }
}
