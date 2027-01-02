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
    fun `the books go smoothly from one place to the next`() {
        MugiScene.entries.forEach { scene ->
            scene.at(0f)!!.alpha shouldBe 1f
            val a = scene.at(0.999f)!!
            val b = scene.at(1f)!!
            (kotlin.math.abs(a.cover[0] - b.cover[0]) < 2f) shouldBe true
            scene.at(40f) shouldBe null
        }
    }

    @Test
    fun `on the turning plate the last book stands beside the first`() {
        mugiAway(6, 0f, 7, round = true) shouldBe -1f
        mugiAway(0, 7f, 7, round = true) shouldBe 0f
        mugiAway(6, 0f, 7, round = false) shouldBe 6f
    }

    @Test
    fun `the shelf is full and the open book in the middle when it can be`() {
        val wide = 388f
        val mid = mugiSpineRow(5f, 12, wide)[5]
        (mid.first + mid.second / 2f) shouldBe wide / 2f
        mugiSpineRow(0f, 12, wide)[0].first shouldBe 13f
        val few = mugiSpineRow(0f, 2, wide)
        (few.first().first + few.last().first + few.last().second) shouldBe wide
    }

    @Test
    fun `the books and their buttons end above the island on a short screen`() {
        (mugiBooksTall(657f, 36f, 48f) + 36f + 166f + 48f + 76f + 134f <= 657f + 0.5f) shouldBe true
        mugiBooksTall(914f, 36f, 24f) shouldBe 250f
    }
}
