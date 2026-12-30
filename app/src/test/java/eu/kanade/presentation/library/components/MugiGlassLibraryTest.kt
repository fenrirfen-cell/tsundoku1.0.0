package eu.kanade.presentation.library.components

import eu.kanade.presentation.components.MugiBlur
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibrarySort

class MugiGlassLibraryTest {
    @Test
    fun `time left is in words`() {
        mugiCatchUp(0, false) shouldBe "All caught up"
        mugiCatchUp(3, false) shouldBe "10 min to catch up"
        mugiCatchUp(3, true) shouldBe "36 min to catch up"
        mugiCatchUp(60, false) shouldBe "3 hr to catch up"
    }

    @Test
    fun `the shelf name reads like a sentence`() {
        mugiAllOf("Manga") shouldBe "All manga"
        mugiAllOf("Light Novels") shouldBe "All Light Novels"
        mugiAllOf("All") shouldBe "All books"
    }

    @Test
    fun `the sort that is on is always on the first page`() {
        mugiFirstSorts(LibrarySort.Type.DateAdded).size shouldBe 4
        mugiFirstSorts(LibrarySort.Type.Random).last() shouldBe LibrarySort.Type.Random
        mugiFirstSorts(LibrarySort.Type.Random).size shouldBe 4
    }

    @Test
    fun `genres that start with what you type come first`() {
        val all = listOf("Supernatural" to 10, "Martial Arts" to 5, "Slice of Life" to 8, "Tragedy" to 2)
        mugiFindGenres(all, "ar").map { it.first } shouldContainExactly listOf("Martial Arts")
        mugiFindGenres(all, "a").map { it.first } shouldContainExactly listOf("Martial Arts", "Supernatural", "Tragedy")
        mugiFindGenres(all, " ").size shouldBe 4
    }

    @Test
    fun `the blur keeps a plain color plain and only makes it darker`() {
        val gray = IntArray(40 * 60) { 0xFF808080.toInt() }
        val out = MugiBlur.soften(gray, 40, 60, 3, 1.35f, 0.5f)
        out.toSet().size shouldBe 1
        (out[0] and 0xFF) shouldBeInRange 60..66
    }

    @Test
    fun `the blur smooths a hard edge in both directions`() {
        val half = IntArray(40 * 60) { if (it % 40 < 20) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val out = MugiBlur.soften(half, 40, 60, 3, 1f, 1f)
        val row = (0 until 40).map { out[30 * 40 + it] and 0xFF }
        row shouldBe row.sorted()
        row[20] shouldBeInRange 90..190
    }

    @Test
    fun `the book in front is always one of the five spines`() {
        for (count in 1..12) for (front in 0 until count) {
            val from = mugiSpinesFrom(front, count)
            (front in from until minOf(from + 5, count)) shouldBe true
        }
        mugiSpinesFrom(5, 12) shouldBe 3
        mugiSpinesFrom(11, 12) shouldBe 7
    }

    @Test
    fun `the 3D covers stand the same way on both sides`() {
        mugiCoverPlace(0f) shouldBe Triple(0f, 1f, 0f)
        val (rx, rs, rt) = mugiCoverPlace(1f)
        val (lx, ls, lt) = mugiCoverPlace(-1f)
        rx shouldBe 116f
        lx shouldBe -rx
        ls shouldBe rs
        lt shouldBe -rt
        mugiCoverPlace(9f).second shouldBe 0.65f
    }

    @Test fun `letting go of the turning covers brings the nearest one, and a flick the next`() {
        mugiCoverStop(1.2f, 0f, 7) shouldBe 1
        mugiCoverStop(1.2f, -4f, 7) shouldBe 2
        mugiCoverStop(1.0f, 6f, 7) shouldBe 0
        mugiCoverStop(6.3f, -9f, 7) shouldBe 6
    }
}
