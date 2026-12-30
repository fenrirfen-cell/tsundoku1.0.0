package eu.kanade.tachiyomi.ui.browse

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MugiBookFindTest {
    private val books = listOf(listOf("Romance", "Magic"), listOf("romance", "Drama"), listOf("Drama", "Action", "Action"), emptyList())

    @Test fun `tags are counted once per book and sorted by name`() {
        MugiBookFind.tags(books, emptyList(), "") shouldBe listOf("Action" to 1, "Drama" to 2, "Magic" to 1, "Romance" to 2)
        MugiBookFind.tags(books, listOf("Drama"), "ma") shouldBe listOf("Magic" to 1, "Romance" to 2)
        MugiBookFind.tags(books, emptyList(), "", most = 2).map { it.first } shouldBe listOf("Drama", "Romance")
    }

    @Test fun `one search for names writers and tags`() {
        val b = MugiBookFind.Book("Bloom Witch", "Jonas Reed", listOf("Magic", "Romance"))
        MugiBookFind.hit(b, emptyList(), "rom") shouldBe true
        MugiBookFind.hit(b, emptyList(), "reed witch") shouldBe true
        MugiBookFind.hit(b, listOf("romance"), "") shouldBe true
        MugiBookFind.hit(b, listOf("Romance", "Drama"), "") shouldBe false
        MugiBookFind.hit(MugiBookFind.Book("No tags", null, emptyList()), listOf("Romance"), "") shouldBe false
    }
}
