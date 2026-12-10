package eu.kanade.presentation.more.atlas2

import eu.kanade.presentation.more.MugiDiscovery
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Discovery: a work appears once; recommendations take turns between kinds. */
class Atlas2DiscoverySectionsTest {

    private fun card(id: Int, kind: String = "Manga") =
        MugiDiscovery.Card(MugiDiscovery.Section.RECOMMENDED, id, title = "T$id", kind = kind, status = "FINISHED", reason = "r")

    @Test
    fun eachWorkOnceAcrossSections_missingFirst() {
        val out = Atlas2Rules.deduplicated(listOf(card(1)), listOf(card(1), card(2)), listOf(card(2), card(3)), listOf(card(3), card(4)))
        assertEquals(listOf(listOf(1), listOf(2), listOf(3), listOf(4)), out.map { l -> l.map { it.aniListId } })
    }

    @Test
    fun kindsTakeTurnsKeepingTheirOwnOrder() {
        val recs = listOf(card(1), card(2), card(3), card(4), card(5, "Manhwa"), card(6, "Light novel"), card(7, "Manhwa"))
        assertEquals(listOf(1, 5, 6, 2, 7, 3, 4), Atlas2Rules.balanced(recs).map { it.aniListId })
    }

    @Test
    fun measuredLoadIsShownPlainly() {
        assertEquals("first content 180 ms · complete 3.4 s · warm · 139 books", discoveryTimingText(180, 3400, "warm", 139))
        assertEquals("no content · complete 950 ms · offline (saved copy)", discoveryTimingText(null, 950, "offline (saved copy)", null))
    }
}
