package eu.kanade.presentation.browse

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiFollowTopTest {
    @Test
    fun `it goes with the finger, no further than all of it`() {
        assertEquals(30f, MugiFollowTop.step(0f, -30f, 200f))
        assertEquals(200f, MugiFollowTop.step(190f, -30f, 200f))
        assertEquals(170f, MugiFollowTop.step(200f, 30f, 200f))
        assertEquals(0f, MugiFollowTop.step(10f, 30f, 200f))
        assertEquals(0f, MugiFollowTop.step(0f, -30f, 0f))
    }
}
