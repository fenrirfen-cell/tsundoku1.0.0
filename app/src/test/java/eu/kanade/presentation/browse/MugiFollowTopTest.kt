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

    @Test
    fun `let go half way, it goes on the way you moved`() {
        assertEquals(false, MugiFollowTop.settle(40f, 200f, down = true, left = 0f))
        assertEquals(true, MugiFollowTop.settle(160f, 200f, down = false, left = 0f))
        // a flick that reached the top
        assertEquals(true, MugiFollowTop.settle(200f, 200f, down = true, left = 900f))
        // all there, or all away with the page further down: leave it
        assertEquals(null, MugiFollowTop.settle(0f, 200f, down = true, left = 0f))
        assertEquals(null, MugiFollowTop.settle(200f, 200f, down = true, left = 0f))
    }
}
