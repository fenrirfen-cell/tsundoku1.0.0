package eu.kanade.tachiyomi.ui.reader

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiWebtoonDefaultTest {
    @Test
    fun webtoonTagsOpenAsLongStrip() {
        assertTrue(MugiWebtoonDefault.isLongStrip(listOf("Action", "Manhwa")))
        assertTrue(MugiWebtoonDefault.isLongStrip(listOf("Long Strip")))
        assertFalse(MugiWebtoonDefault.isLongStrip(listOf("Romance", "Shounen")))
        assertFalse(MugiWebtoonDefault.isLongStrip(null))
    }
}
