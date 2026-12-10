package eu.kanade.presentation.more

import eu.kanade.presentation.more.MugiExpedition.Format
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiExpedition2Test {

    private fun card(kind: String = "Manhwa", status: String = "FINISHED", genres: List<String> = listOf("Action"), units: String? = "120 ch", date: String? = "2018-01-01", anime: Boolean = false) =
        MugiDiscovery.Card(MugiDiscovery.Section.EXPEDITION, 1, title = "T", kind = kind, status = status, genres = genres, units = units, dateText = date, reason = "", isAnime = anime)

    @Test
    fun aSentenceBecomesEditableFilters() {
        val p = MugiExpedition.parse("completed revenge manhwa with romance under 150 chapters like Solo Leveling and The Beginning After The End")
        assertEquals(setOf(Format.MANHWA), p.filters.formats)
        assertEquals("FINISHED", p.filters.status)
        assertEquals(150, p.filters.chaptersMax)
        assertTrue("Revenge" in p.filters.themes)
        assertTrue("Romance" in p.filters.genres)
        assertEquals(listOf("solo leveling", "beginning after the end"), p.like)
        assertTrue(p.understood)
        val q = MugiExpedition.parse("short isekai light novels from the 2010s, hidden gems")
        assertEquals(20, q.filters.chaptersMax)
        assertEquals(setOf(Format.LIGHT_NOVEL), q.filters.formats)
        assertEquals(2010, q.filters.yearFrom); assertEquals(2019, q.filters.yearTo)
        assertTrue(q.hiddenGems && "Isekai" in q.filters.themes)
        assertFalse(MugiExpedition.parse("the one with the boy and the dog").understood)
    }

    @Test
    fun removingAChipUndoesOnlyThatFilter() {
        val p = MugiExpedition.parse("completed revenge manhwa")
        val q = MugiExpedition.without(p, "Revenge")
        assertTrue(q.filters.themes.isEmpty())
        assertEquals("FINISHED", q.filters.status)
        assertNull(MugiExpedition.without(q, "Completed").filters.status)
        assertTrue(MugiExpedition.without(q, "Manhwa").filters.formats.isEmpty())
    }

    @Test
    fun localChecksNeverLetUnknownValuesThrough() {
        val f = MugiExpedition.Filters(formats = setOf(Format.MANHWA), status = "FINISHED", genres = setOf("Action"), chaptersMax = 150)
        assertTrue(MugiExpedition.matchesLocally(card(), f))
        assertFalse(MugiExpedition.matchesLocally(card(units = null), f)) // unknown length doesn't pass a limit
        assertFalse(MugiExpedition.matchesLocally(card(kind = "Manga"), f))
        assertFalse(MugiExpedition.matchesLocally(card(units = "300 ch"), f))
    }

    @Test
    fun fuzzyTitlesAndConfidence() {
        val a = MugiExpedition.trigrams(BookMatchRules.compact("Tensei shitara Slime Datta Ken"))
        val b = MugiExpedition.trigrams(BookMatchRules.compact("Tensei shitara Suraimu Datta Ken"))
        assertTrue(MugiExpedition.jaccard(a, b) > 0.5)
        assertTrue("kyokai no kanata" in MugiExpedition.variants("Kyoukai no Kanata"))
        assertEquals(MugiExpedition.Confidence.HIGH, MugiExpedition.confidence(setOf("title", "character"), exact = true, bestTitle = 1.0))
        assertEquals(MugiExpedition.Confidence.MEDIUM, MugiExpedition.confidence(setOf("title"), exact = false, bestTitle = 0.8))
        assertEquals(MugiExpedition.Confidence.LOW, MugiExpedition.confidence(setOf("tags"), exact = false, bestTitle = 0.0))
    }

    @Test
    fun followUpsAskOnlyWhenCandidatesDisagree() {
        assertEquals(listOf("Was it a manga, a manhwa, a manhua or a novel?"), MugiExpedition.followUps(listOf(card(kind = "Manga"), card(kind = "Manhwa"))))
        assertTrue(MugiExpedition.followUps(listOf(card(), card())).isEmpty())
        assertTrue(MugiExpedition.followUps(listOf(card(date = "2001-01-01"), card(date = "2015-01-01"))).any { it.startsWith("Roughly when") })
    }

    @Test
    fun providerTitles() {
        assertEquals(listOf("Solo Leveling - Wikipedia"), MugiSearchKeys.titlesOf("""{"results":[{"title":"Solo Leveling - Wikipedia","url":"x"},{"url":"y"}]}""", "results"))
        assertTrue(MugiSearchKeys.titlesOf("not json", "results").isEmpty())
    }
}
