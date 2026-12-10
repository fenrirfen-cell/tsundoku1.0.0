package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Companion OCR: tall webtoon strips are read in overlapping slices; bubbles become paragraphs. */
class MugiOcrTest {

    @Test
    fun tallStripsAreSlicedWithOverlapAndCoverEverything() {
        assertEquals(listOf(0 until 1500), MugiOcr.slices(800, 1500))
        val s = MugiOcr.slices(720, 10_000, maxSlice = 2400, overlap = 120)
        assertEquals(0, s.first().first)
        assertEquals(9_999, s.last().last)
        s.zipWithNext().forEach { (a, b) -> assertTrue(b.first <= a.last) }
        assertTrue(s.all { it.last - it.first + 1 <= 2400 })
        assertEquals(emptyList<IntRange>(), MugiOcr.slices(0, 100))
    }

    @Test
    fun bubblesBecomeParagraphs_noiseDropped() {
        assertEquals(listOf("Where are you going, Kael?", "Ember City."), MugiOcr.paragraphs(listOf("WHERE ARE\nYOU GOING,\nKAEL?", "!!", "Ember City.", " ")))
    }

    @Test
    fun allCapsBubblesKeepCapitalsOnlyForUncommonWords() {
        assertEquals("Seris, wait for me! Kael is coming.", MugiOcr.normalizeCase("SERIS, WAIT FOR ME! KAEL IS COMING."))
        assertEquals("Already mixed Case stays", MugiOcr.normalizeCase("Already mixed Case stays"))
    }
}
