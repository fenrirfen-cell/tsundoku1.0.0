package eu.kanade.presentation.more

import eu.kanade.presentation.more.MugiExpedition.Filters
import eu.kanade.presentation.more.MugiExpedition.Format
import eu.kanade.presentation.more.MugiExpedition.Mode
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiExpeditionTest {

    @Test
    fun formatsBecomeOneSearchPerCountry() {
        val v = MugiExpedition.variables(Filters(formats = setOf(Format.MANHWA, Format.MANHUA), chaptersMin = 50, chaptersMax = 100, status = "FINISHED"))
        assertEquals(setOf("KR", "CN"), v.map { (it["country"] as JsonPrimitive).content }.toSet())
        assertEquals(49, (v[0]["chMin"] as JsonPrimitive).content.toInt()) // AniList's "greater than"
        assertEquals(101, (v[0]["chMax"] as JsonPrimitive).content.toInt())
    }

    @Test
    fun presetsAreHonestFilters() {
        val len = MugiExpedition.preset(Mode.SIMILAR_LENGTH, lengthOf = 100)
        assertEquals(80, len.chaptersMin)
        assertEquals("FINISHED", len.status)
        assertEquals(20, MugiExpedition.preset(Mode.SHORT).chaptersMax)
        val gems = MugiExpedition.preset(Mode.HIDDEN_GEMS)
        assertTrue(gems.maxPopularity != null && gems.minScore != null)
        val out = MugiExpedition.preset(Mode.OUTSIDE_USUAL, usualGenres = linkedSetOf("Action", "Fantasy"))
        assertTrue("Action" in out.excludeGenres)
    }

    @Test
    fun descriptionsKeepContentWords() {
        val k = MugiExpedition.keywords("A school where students are ranked by points and a quiet boy hides his ability")
        assertTrue("school" in k && "ranked" in k && "points" in k)
        assertFalse("where" in k || "a" in k)
    }

    @Test
    fun unknownChapterCountsStayUnknown() {
        val a = MugiDiscovery.Card(MugiDiscovery.Section.EXPEDITION, 1, title = "A", kind = "Manga", reason = "")
        val b = a.copy(aniListId = 2, units = "120 ch")
        val rows = MugiExpedition.compare(a, b).associate { it.first to (it.second to it.third) }
        assertEquals("Unknown" to "120 ch", rows["Published"])
    }
}
