package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTracker
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiTrackerRowsTest {
    @Test
    fun `places in words`() {
        assertEquals(listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "112th"), listOf(1, 2, 3, 4, 11, 12, 13, 21, 112).map { MugiTracker.place(it) })
    }

    @Test
    fun `MyAnimeList keeps comics and novels apart`() {
        val text = """{"data":[{"node":{"id":7,"title":"Yoru no Kane","alternative_titles":{"en":"The Ninth Bell","synonyms":["Bell 9"]},"mean":8.84,"media_type":"manga","status":"finished","num_chapters":40,"num_volumes":0,
            "authors":[{"node":{"first_name":"Mara","last_name":"Quill"}}]}},{"node":{"id":8,"title":"Winter Vow","media_type":"light_novel"}}],"paging":{}}"""
        val b = MugiTracker.MAL.read(text, false).single()
        assertEquals(listOf("The Ninth Bell", "Yoru no Kane", "Bell 9"), b.names)
        assertEquals(listOf(88, 40, null, "Finished", "MyAnimeList:7"), listOf(b.score, b.chapters, b.volumes, b.status, b.key))
        assertEquals(listOf("Mara Quill"), b.authors)
        assertEquals(listOf("Winter Vow"), MugiTracker.MAL.read(text, true).map { it.title })
    }

    @Test
    fun `MangaUpdates never gives a book for adults`() {
        val text = """{"total_hits":2,"results":[{"record":{"series_id":55099564912,"title":"Bell &amp; Door","type":"Manhwa","bayesian_rating":8.1,"genres":[{"genre":"Action"}]}},
            {"record":{"series_id":2,"title":"No","type":"Manga","genres":[{"genre":"Smut"}]}}]}"""
        assertEquals(listOf("Bell & Door" to 55099564912L), MugiTracker.UPDATES.read(text, false).map { it.title to it.number })
        assertTrue("\"Novel\"" in MugiTracker.updatesBody("week_pos", true, 1, 25))
    }

    @Test
    fun `Kitsu, and an answer that is no list`() {
        val text = """{"data":[{"id":"12","attributes":{"canonicalTitle":"Paper Fox","titles":{"en_jp":"Kami Kitsune"},"slug":"paper-fox","averageRating":"84.21","subtype":"manga","status":"current"}},
            {"id":"13","attributes":{"canonicalTitle":"No","subtype":"manga","ageRating":"R18"}}]}"""
        assertEquals(listOf("https://kitsu.app/manga/paper-fox" to 84), MugiTracker.KITSU.read(text, false).map { it.web to it.score })
        assertEquals(emptyList<Any>(), MugiTracker.KITSU.read("<html>", false))
    }

    @Test
    fun `novels read most go first when how many read them is asked for`() {
        fun n(id: Int, t: String, c: Int) = """{"node":{"id":$id,"title":"$t","media_type":"light_novel","num_list_users":$c}}"""
        assertEquals(listOf("Big", "Mid", "Small"), MugiTracker.MAL.read("""{"data":[${n(1, "Small", 5)},${n(2, "Big", 900)},${n(3, "Mid", 70)}]}""", true).map { it.title })
    }
}
