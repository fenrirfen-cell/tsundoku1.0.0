package eu.kanade.presentation.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiCoverTintTest {
    private fun of(vararg parts: Pair<Long, Int>) = parts.flatMap { (c, n) -> List(n) { c.toInt() } }.toIntArray()

    @Test
    fun grayCoversHaveNoColor() {
        assertNull(MugiCoverTint.pick(of(0xFF000000 to 50, 0xFFFFFFFF to 40, 0xFF808080 to 10)))
        assertNull(MugiCoverTint.pick(IntArray(0)))
    }

    @Test
    fun theMainColorWins() {
        val (hue, _) = MugiCoverTint.pick(of(0xFF2F8D6B to 60, 0xFFC4523F to 10, 0xFFFFFFFF to 30))!!
        assertTrue(hue in 145f..170f) { "$hue" }
    }

    @Test
    fun redIsOneColorAcrossTheEndOfTheWheel() {
        val (hue, _) = MugiCoverTint.pick(of(0xFFE01028 to 30, 0xFFE02810 to 30, 0xFF2040E0 to 35))!!
        assertTrue(hue > 345f || hue < 15f) { "$hue" }
    }

    @Test
    fun sizeDoesNotMatter() {
        val small = MugiCoverTint.pick(of(0xFF2F8D6B to 5))!!
        val big = MugiCoverTint.pick(of(0xFF2F8D6B to 50))!!
        assertEquals(small.first, big.first, 0.01f)
        assertEquals(small.second, big.second, 0.01f)
    }
}
