package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginExtras
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga

class MugiPluginExtrasTest {
    private fun b(vararg n: String) = n.map { it to MugiShelfBook(Manga.create().copy(title = it)) }

    @Test
    fun `books from higher on the page go behind the new ones and no row goes away`() {
        val r = MugiPluginExtras.apart(listOf(listOf("a", "b")), listOf("one" to b("a", "c", "d", "e", "f"), "two" to b("c", "d", "g", "h"), "three" to b("a", "b")))
        assertEquals(listOf("one", "two"), r.map { it.first })
        assertEquals(listOf("c", "d", "e", "f", "a"), r[0].second.map { it.manga.title })
        assertEquals(listOf("g", "h", "c", "d"), r[1].second.map { it.manga.title })
    }

    @Test
    fun `the list with the most books this plugin does not show goes first`() {
        val r = MugiPluginExtras.byNew(listOf("Because you read", "x", "y", "Because you also read", "z"), mapOf("x" to listOf("a", "b", "c"), "y" to listOf("d", "e", "a")), setOf("a", "b"))
        assertEquals(listOf("Because you read", "y", "x", "Because you also read", "z"), r)
    }
}
