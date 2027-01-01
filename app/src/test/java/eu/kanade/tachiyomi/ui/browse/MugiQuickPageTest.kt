package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiQuickPage
import org.jsoup.Jsoup
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MugiQuickPageTest {
    private val long = "A made-up girl follows a ship that only she can see, and nobody in the harbor believes her until it lands."

    @Test
    fun `the page's own words are read`() {
        val s = MugiQuickPage.read(
            Jsoup.parse(
                """<head><meta property="og:description" content="Read Moon Harbor online free at Site, latest chapters"><meta property="og:novel:genre" content="Action, Fantasy">
                <meta property="og:novel:author" content="Hana Ito"><meta property="og:novel:status" content="Ongoing"></head><body><div class="desc-text"><p>$long</p><p>Second part.</p><button>See more</button></div></body>""",
            ),
        )
        assertEquals("$long\n\nSecond part.", s.story)
        assertEquals(listOf("Action", "Fantasy"), s.genres)
        assertEquals("Hana Ito", s.author)
        assertEquals(SManga.ONGOING, s.status)
    }

    @Test
    fun `an advertisement is not a story`() {
        val s = MugiQuickPage.read(Jsoup.parse("""<meta name="description" content="Read Moon Harbor novel online free from your mobile, tablet or computer. Latest chapters every day."><p>x</p>"""))
        assertNull(s.story)
    }
}
