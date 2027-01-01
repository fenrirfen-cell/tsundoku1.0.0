package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiPluginExtras
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga

class MugiPluginExtrasTest {
    private fun b(vararg n: String) = n.map { it to MugiShelfBook(Manga.create().copy(title = it)) }

    @Test
    fun `no book is in two rows, and a row with almost nothing left goes`() {
        val r = MugiPluginExtras.apart(listOf(listOf("a", "b")), listOf("one" to b("a", "c", "d", "e", "f"), "two" to b("c", "d", "g", "h"), "three" to b("i", "j", "k", "l")))
        assertEquals(listOf("one", "three"), r.map { it.first })
        assertEquals(listOf("c", "d", "e", "f"), r[0].second.map { it.manga.title })
    }
}
