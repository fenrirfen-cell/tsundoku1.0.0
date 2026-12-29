package eu.kanade.tachiyomi.ui.browse

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MugiTabRuleTest {
    // different sizes, like real names
    private val w = mapOf(1L to 60, 2L to 120, 3L to 70, 4L to 150)
    private fun at(x: Float, held: Long, vararg o: Long) = MugiTabRule.order(o.toList(), held, x, w, 10)

    @Test fun `it passes a neighbour at its half`() {
        at(100f, 3, 1, 2, 3, 4) shouldBe listOf(1L, 3L, 2L, 4L)
        at(135f, 3, 1, 2, 3, 4) shouldBe listOf(1L, 2L, 3L, 4L)
    }

    @Test fun `a fast finger passes several`() {
        at(0f, 4, 1, 2, 3, 4) shouldBe listOf(4L, 1L, 2L, 3L)
        at(400f, 1, 1, 2, 3, 4) shouldBe listOf(2L, 3L, 4L, 1L)
    }

    @Test fun `staying put changes nothing, at any spot`() {
        for (held in 1L..4L) for (x in 0..430 step 3) {
            val once = at(x.toFloat(), held, 1, 2, 3, 4)
            MugiTabRule.order(once, held, x.toFloat(), w, 10) shouldBe once
        }
    }

    @Test fun `one that waits at the end keeps its own place`() {
        MugiTabRule.merge(listOf(1, 9, 2, 3), listOf(3, 1, 2)) shouldBe listOf(3L, 9L, 1L, 2L)
    }
}
