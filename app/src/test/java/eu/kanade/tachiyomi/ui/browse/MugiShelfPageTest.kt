package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiBookFacts
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MugiShelfPageTest {
    @Test
    fun `the day comes from how long ago`() {
        assertEquals(
            listOf("Today", "Today", "Yesterday", "Yesterday", "This week", "Earlier", "Earlier"),
            listOf("5 mins ago", "3h", "1d", "30 hours ago", "4 days ago", "9d", "2 weeks ago").map { MugiShelfPage.day(it) },
        )
        assertNull(MugiShelfPage.day(null))
        assertNull(MugiShelfPage.day("soon"))
    }

    @Test
    fun `only a book with exactly the same name counts`() {
        val text = """{"data":{"a0":{"media":[{"title":{"romaji":"Yoru no Kane","english":"The Ninth Bell"},"synonyms":[],"averageScore":88,"status":"RELEASING",
            "description":"A bell &amp; a door.<br><br>(Source: Somewhere)","staff":{"edges":[{"role":"Art","node":{"name":{"full":"B"}}},{"role":"Story","node":{"name":{"full":"Mara Quill"}}}]}}]},
            "a1":{"media":[{"title":{"romaji":"Winter Vow II"}}]}}}"""
        val facts = MugiBookFacts.read(text, listOf("Ninth Bell", "Winter Vow"))
        assertEquals(setOf("Ninth Bell"), facts.keys)
        assertEquals(MugiBookFacts.Facts("A bell & a door.", "Mara Quill", 88, "Ongoing"), facts["Ninth Bell"])
    }
}
