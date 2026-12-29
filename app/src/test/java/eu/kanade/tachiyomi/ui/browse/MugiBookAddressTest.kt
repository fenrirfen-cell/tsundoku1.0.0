package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookAddress
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiBookAddressTest {
    private fun learned(url: (Int) -> String, saved: (Int) -> String): String? =
        MugiBookAddress.learn((1..6).map { saved(it) to url(it) })?.invoke(url(99))

    @Test
    fun `each way of saving a book is learned`() {
        val site = { i: Int -> "https://s.com/series/01J$i/book-$i" }
        val ways = listOf<(Int) -> String>(
            { "/series/01J$it/book-$it" }, { "series/01J$it/book-$it" }, { "01J$it" }, { "/01J$it" }, { "book-$it" }, { "01J$it/book-$it" },
            { "https://s.com/series/01J$it/book-$it" }, { "/series/01J$it/book-$it/" },
        )
        ways.forEach { assertEquals(it(99), learned(site, it)) }
        assertEquals("/manga/b99/", learned({ "https://s.com/manga/b$it/" }, { "/manga/b$it/" }))
        assertEquals("b99", learned({ "https://s.com/b$it.html" }, { "b$it.html" })?.removeSuffix(".html"))
    }

    @Test
    fun `no guess when it doesn't fit`() {
        // a number the address doesn't have, and one book that is different
        assertEquals(null, learned({ "https://s.com/manga/b$it" }, { "${it * 7}" }))
        assertEquals(null, learned({ "https://s.com/manga/b$it" }, { if (it == 3) "other" else "/manga/b$it" }))
        assertEquals(null, MugiBookAddress.learn(listOf("a" to "https://s.com/a")))
    }
}
