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

    @Test fun `lining up never cuts off the open tab`() {
        // the nearest stop (100) would push the open tab over the right edge
        MugiTabRule.rest(140, listOf(0, 100, 220), 400, 340..440, 50, 300) shouldBe 220
        // without an open tab in view it's simply the nearest
        MugiTabRule.rest(140, listOf(0, 100, 220), 400, null, 50, 300) shouldBe 100
        MugiTabRule.rest(140, listOf(0, 100, 220), 400, 900..990, 50, 300) shouldBe 100
        // no stop shows all of it: stay
        MugiTabRule.rest(140, listOf(0, 100), 400, 340..440, 50, 300) shouldBe 140
    }

    @Test fun `four tabs fill the row exactly and long names give way first`() {
        val row = MugiTabRule.fit(listOf(60, 125, 62, 90, 100, 36), 340, 5)
        row.take(4).sum() + 15 shouldBe 340
        row[0] shouldBe 60 // the short ones keep their size
        row.drop(4) shouldBe listOf(100, 36) // two alone aren't pulled wide
        val short = MugiTabRule.fit(listOf(50, 50, 50, 50), 340, 5)
        short.sum() + 15 shouldBe 340
        eu.kanade.presentation.browse.mugiCoversAcross(379f) shouldBe 3
        eu.kanade.presentation.browse.mugiCoversAcross(700f) shouldBe 5
    }

    @Test fun `the tab in your hand stays in sight and so does the one you put down`() {
        // the finger is past the right edge, then under Home
        MugiTabRule.inView(900f, 100, 5000, 200, 550) shouldBe 450f
        MugiTabRule.inView(50f, 100, 5000, 200, 550) shouldBe 200f
        // the strip ends before the edge does
        MugiTabRule.inView(900f, 100, 400, 200, 550) shouldBe 300f
        // four at a time: the page it is on now
        MugiTabRule.show(5, 0f, 80, 0, listOf(0, 345, 690), 53, 53, 411) shouldBe 345
        // else only as far as it takes
        MugiTabRule.show(1, 100f, 80, 300, null, 53, 53, 411) shouldBe 100
        MugiTabRule.show(9, 900f, 80, 300, null, 53, 53, 411) shouldBe 622
        MugiTabRule.show(3, 400f, 80, 300, null, 53, 53, 411) shouldBe 300
    }
}
