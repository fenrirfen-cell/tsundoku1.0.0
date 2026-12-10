package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Owner's examples: Japanese light novels found nothing or unrelated novels when searched by one translated title. */
class MugiTitleQueriesTest {

    @Test
    fun everyNameIsTriedWithLongTitlesShortened() {
        val q = MugiTitleQueries.queries(
            listOf(
                "All My Neighbors Are Convinced the Female Knight Is My Wife: Living with a Knight",
                "Tonari no Kishi-sama wa Ore no Yome da to Omowareteiru",
                "隣の騎士様は俺の嫁だと思われている",
            ),
        )
        val texts = q.map { it.text }
        assertEquals("All My Neighbors Are Convinced the Female Knight Is My Wife: Living with a Knight", texts[0])
        assertTrue("Tonari no Kishi-sama wa Ore no Yome da to Omowareteiru" in texts)
        assertTrue("隣の騎士様は俺の嫁だと思われている" in texts)
        assertEquals("Original title", q.first { it.text.startsWith("隣") }.label)
        assertTrue("All My Neighbors Are Convinced the Female Knight Is My Wife" in texts) // shortened at ":"
    }

    @Test
    fun duplicatesIgnoringCaseAndPunctuationAreDropped() {
        val q = MugiTitleQueries.queries(listOf("Anjo the Mischievous Gal", "anjo the mischievous gal!", "Anjo-san"))
        assertEquals(listOf("Anjo the Mischievous Gal", "Anjo-san"), q.map { it.text })
    }

    @Test
    fun nothingIsInventedAndTheListIsCapped() {
        val names = (1..20).map { "Title number $it" }
        val q = MugiTitleQueries.queries(names)
        assertEquals(8, q.size)
        assertTrue(q.all { it.text in names })
    }
}
