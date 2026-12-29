package eu.kanade.presentation.browse

import eu.kanade.presentation.components.MugiIslandGlass
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiIslandGlassTest {
    @Test
    fun `every step is clearer than the one before, and so is everything in between`() {
        val looks = (0..50).map { MugiIslandGlass.look(it / 50f) }
        assertTrue(looks.zipWithNext().all { (a, b) -> b.first < a.first && b.second < a.second })
        assertEquals("Clear", MugiIslandGlass.step(0.8f).name)
        assertEquals("Crystal clear", MugiIslandGlass.step(1f).name)
        assertEquals(6, MugiIslandGlass.Steps.size)
    }
}
