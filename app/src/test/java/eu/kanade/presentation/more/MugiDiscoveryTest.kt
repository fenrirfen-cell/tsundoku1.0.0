package eu.kanade.presentation.more

import eu.kanade.presentation.more.MugiDiscovery.Card
import eu.kanade.presentation.more.MugiDiscovery.Section
import eu.kanade.presentation.more.MugiSourceFind.Hit
import eu.kanade.presentation.more.MugiSourceFind.State
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiDiscoveryTest {

    @Test
    fun editionsOfOwnedBooksAreDroppedButRemakesStay() {
        val owned = listOf("Berserk", "Hunter x Hunter")
        assertTrue(MugiDiscovery.sameWorkEdition("Berserk (Official Colored)", owned))
        assertTrue(MugiDiscovery.sameWorkEdition("BERSERK Digital Colored Edition", owned))
        assertFalse(MugiDiscovery.sameWorkEdition("Hunter x Hunter (2011)", owned)) // a remake is its own work
        assertFalse(MugiDiscovery.sameWorkEdition("Berserk of Gluttony", owned)) // a different story
        assertFalse(MugiDiscovery.sameWorkEdition("Solo Leveling 2", listOf("Solo Leveling")))
    }

    @Test
    fun reasonsNameYourBooks() {
        assertEquals("Recommended with Berserk", MugiDiscovery.reasonFrom(listOf("Berserk")))
        assertEquals("Recommended with A, B and 2 more", MugiDiscovery.reasonFrom(listOf("A", "B", "C", "D")))
    }

    @Test
    fun whatYourSourcesCanOpenComesFirst() {
        fun c(id: Int, s: Double) = Card(Section.RECOMMENDED, id, title = "T$id", kind = "Manga", reason = "r", score = s)
        val states = mapOf(1 to State.NOT_FOUND, 2 to State.FOUND, 3 to null)
        val out = MugiDiscovery.byAvailability(listOf(c(1, 9.0), c(2, 1.0), c(3, 5.0))) { states[it.aniListId] }
        assertEquals(listOf(2, 3, 1), out.map { it.aniListId })
    }

    @Test
    fun titleOnlyMatchWithCompetitorIsNotAccepted() {
        val a = Hit(1, "A", "/a", "The Beginning After the End", null, 1.0, verified = true, query = "q")
        val b = Hit(2, "B", "/b", "The Beginning After The End (Novel)", null, 0.95, verified = false, query = "q")
        val out = MugiSourceFind.resolveCompetition(listOf(a, b))
        assertFalse(out.first().verified)
        // an author-checked hit stays verified
        val c = a.copy(author = "TurtleMe", byAuthor = true)
        assertTrue(MugiSourceFind.resolveCompetition(listOf(c, b)).first().verified)
    }

    @Test
    fun releasedAnimeCanBeWatchedAnnouncedFollowed() {
        val tv = Card(Section.ADAPTATION, 1, title = "X", kind = "Anime", reason = "r", status = "FINISHED", isAnime = true)
        assertTrue(tv.canWatch)
        val soon = tv.copy(status = "NOT_YET_RELEASED")
        assertFalse(soon.canWatch)
        assertTrue(soon.canFollow)
    }
}
