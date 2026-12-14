package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiThumbwheelMathTest {
    @Test
    fun ends_and_middle() {
        assertEquals(0, MugiThumbwheelMath.bookAt(0f, 100))
        assertEquals(99, MugiThumbwheelMath.bookAt(1f, 100))
        assertEquals(50, MugiThumbwheelMath.bookAt(0.5f, 101))
        assertEquals(99, MugiThumbwheelMath.bookAt(3f, 100)) // past the end stays on the last book
        assertEquals(0, MugiThumbwheelMath.bookAt(-1f, 100))
        assertEquals(0, MugiThumbwheelMath.bookAt(0.5f, 0))
    }

    @Test
    fun roundTripAndHeaderOffset() {
        for (b in listOf(0, 17, 63, 99)) assertEquals(b, MugiThumbwheelMath.bookAt(MugiThumbwheelMath.fractionOf(b, 100), 100))
        assertEquals(1, MugiThumbwheelMath.gridIndex(0)) // item 0 is the page header
    }
}
