package eu.kanade.presentation.browse

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiBriefTest {
    @Test
    fun `a card starts with the story, not with the site's stars`() {
        assertEquals("Mori, a child. Found.", storyOf("★★★★★ 9.8 (8068) \uD83D\uDD16 56,116\n\nMori, a child.\nFound."))
        assertEquals("Plain", storyOf("Plain"))
        assertEquals(null, storyOf("★★★ 5.1"))
        assertEquals(null, storyOf(null))
    }

    @Test
    fun `only the word chapter gets short`() {
        assertEquals("Ch. 120", brief("Chapter 120"))
        assertEquals("Ch. 12.5: Rain", brief("chapter 12.5: Rain"))
        assertEquals("Vol. 2 Chapter 3", brief("Vol. 2 Chapter 3"))
        assertEquals("Chapter One", brief("Chapter One"))
    }
}
