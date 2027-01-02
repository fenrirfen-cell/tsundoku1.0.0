package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiOrder
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiSorts
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MugiWishTest {
    @Test
    fun `a tag goes from with to without to off`() {
        val a = MugiWish().tap("Harem")
        a.with shouldBe listOf("Harem")
        val b = a.tap("harem")
        b.without shouldBe listOf("harem")
        b.tap("Harem").empty shouldBe true
    }

    @Test
    fun `what was written is read back`() {
        val w = MugiWish(listOf("Fantasy", "School Life"), listOf("Harem"), MugiOrder.NEW)
        MugiWish.read(w.text) shouldBe w
        MugiWish.read("Action + Magic") shouldBe MugiWish(listOf("Action", "Magic"))
        MugiWish.read(null) shouldBe MugiWish()
    }

    @Test
    fun `a plugin's own words for its orders are found`() {
        val madara = listOf("Relevance", "Latest", "A-Z", "Rating", "Trending", "Most Views", "New")
        MugiSorts.pick(madara, MugiOrder.UPDATED) shouldBe 1
        MugiSorts.pick(madara, MugiOrder.NEW) shouldBe 6
        MugiSorts.pick(madara, MugiOrder.POPULAR) shouldBe 5
        val other = listOf("Popularity", "Last updated", "Recently added")
        MugiSorts.pick(other, MugiOrder.UPDATED) shouldBe 1
        MugiSorts.pick(other, MugiOrder.NEW) shouldBe 2
        MugiSorts.pick(listOf("Ascending", "Descending"), MugiOrder.NEW) shouldBe -1
    }

    @Test
    fun `books are kept by their tags`() {
        val w = MugiWish(listOf("Fantasy"), listOf("Harem"))
        w.allows(listOf("fantasy", "Action")) shouldBe true
        w.allows(listOf("Fantasy", "Harem")) shouldBe false
        w.allows(emptyList()) shouldBe false
        MugiWish(without = listOf("Harem")).allows(emptyList()) shouldBe true
    }
}
