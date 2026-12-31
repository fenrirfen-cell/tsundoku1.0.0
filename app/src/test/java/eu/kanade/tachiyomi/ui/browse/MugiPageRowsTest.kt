package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiOwnTags
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTaste
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiPageRowsTest {
    private fun arranged(rows: List<String>, order: List<String>) = MugiRowSetup.arranged(rows, order) { it }

    @Test
    fun `your order counts and a new row stays behind the one before it`() {
        assertEquals(listOf("a", "b"), arranged(listOf("a", "b"), emptyList()))
        assertEquals(listOf("c", "a", "b"), arranged(listOf("a", "b", "c"), listOf("c", "a", "b", "gone")))
        assertEquals(listOf("c", "a", "new", "b"), arranged(listOf("a", "new", "b", "c"), listOf("c", "a", "b")))
        assertEquals(listOf("new", "b", "a"), arranged(listOf("new", "a", "b"), listOf("b", "a")))
    }

    @Test
    fun `a page comes back the way it was kept`() {
        val s = MugiRowSetup.Setup(listOf("a", "b"), setOf("b"), mapOf("a" to Look.LIST))
        assertEquals(s, MugiRowSetup.read(MugiRowSetup.write(s)))
        assertEquals(MugiRowSetup.Setup(), MugiRowSetup.read("nonsense"))
    }

    @Test
    fun `a kind of book is not a genre and yours come first`() {
        assertTrue(MugiTaste.notGenre("Manga"))
        assertTrue(MugiTaste.notGenre("<All>"))
        assertFalse(MugiTaste.notGenre("Action"))
        assertEquals(listOf("Magic", "Action", "Drama"), MugiTaste.yoursFirst(listOf("Action", "Drama", "Magic"), listOf("magic", "action")) { it })
    }

    @Test
    fun `genres of a plugin without a list are the ones its books share`() {
        assertEquals(listOf("Action", "Drama"), MugiOwnTags.count(listOf(listOf("Action", "Drama"), listOf("Action"), listOf("Drama", "Action", "Rare"))))
    }
}
