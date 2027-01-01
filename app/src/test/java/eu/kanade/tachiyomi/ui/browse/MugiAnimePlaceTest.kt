package eu.kanade.tachiyomi.ui.browse

import eu.kanade.presentation.manga.MugiAnimeView
import eu.kanade.presentation.manga.MugiReadView
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAnimeEnds
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiAnimePlace
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiSpotSearch
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStoryLink
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiAnimePlaceTest {
    private fun ends(start: String, end: String) = MugiAnimeEnds(MugiAnimePlace.marks(start), MugiAnimePlace.marks(end))
    private val fairy = ends("Vol 1, Chap 1 (S1) / Vol 36, Chap 300 (S2) / Vol 49, Chap 420 (Final Season)", "Vol 35, Chap 298  (S1+OVA ) / Vol 49, Chap 419 (S2) / Vol 63, Chap 545 (Final Season)")

    @Test
    fun `the box says how far you read`() {
        fun v(read: Int, total: Int, started: Boolean = read > 0, end: Boolean = false) = MugiReadView.of(read, total, started, end, false)
        assertEquals(listOf("23%", "127 of 548", "421 left"), v(127, 548).let { listOf(it.big, it.count, it.left) })
        assertEquals("1%", v(1, 548).big)
        assertEquals("99%", v(547, 548).big)
        assertEquals("0%", v(0, 548, started = true).big)
        assertEquals("Not started", v(0, 548).big)
        assertEquals("Caught up", v(45, 45).big)
        assertEquals("All read", v(45, 45, end = true).big)
        assertEquals("No chapters", v(0, 0).big)
    }

    @Test
    fun `a finished season says its chapter for sure`() {
        val s = MugiAnimePlace.seasons(listOf(175, 102, 51), fairy)
        assertEquals(298.0, MugiAnimePlace.spot(s, 175).exact)
        assertEquals(419.0, MugiAnimePlace.spot(s, 277).exact)
        assertEquals(545.0, MugiAnimePlace.spot(s, 328).exact)
        assertNull(MugiAnimePlace.spot(s, 0).exact)
    }

    @Test
    fun `in the middle of a season it only knows the part to look in`() {
        val s = MugiAnimePlace.spot(MugiAnimePlace.seasons(listOf(175, 102, 51), fairy), 119)
        assertNull(s.exact)
        assertEquals(1.0, s.from)
        assertEquals(298.0, s.to)
        assertTrue(s.guess!! < 298)
    }

    @Test
    fun `seasons that don't fit say nothing until everything is watched`() {
        val s = MugiAnimePlace.seasons(listOf(12, 13, 12), ends("Chap 1 (S1)", "Chap 45 (S1) / Chap 110 (S2)"))
        assertEquals(1, s.size)
        assertNull(MugiAnimePlace.spot(s, 12).exact)
        assertEquals(110.0, MugiAnimePlace.spot(s, 37).exact)
        assertTrue(MugiAnimePlace.seasons(listOf(12), ends("", "Vol 5 (S1)")).isEmpty())
        assertTrue(MugiAnimePlace.seasons(listOf(12, 12), ends("", "Chap 3 (OVA)")).isEmpty())
    }

    @Test
    fun `an airing season after the known ones`() {
        val s = MugiAnimePlace.seasons(listOf(28, null), ends("Chap 1 (S1)", "Chap 60 (S1)"))
        assertEquals(60.0, MugiAnimePlace.spot(s, 28).exact)
        assertNull(MugiAnimePlace.spot(s, 31).exact)
    }

    @Test
    fun `One Piece goes by parts of the story`() {
        val s = MugiAnimePlace.longParts(30013)
        assertEquals(217.0, MugiAnimePlace.spot(s, 130).exact)
        assertEquals(217.0, MugiAnimePlace.spot(s, 135).exact)
        assertEquals("Wano", MugiAnimePlace.partOf(s, 900)?.name)
        assertNull(MugiAnimePlace.spot(s, 2000).exact)
    }

    @Test
    fun `find my spot never goes past the first thing you didn't see`() {
        val chapters = (1..298).map { it.toDouble() }
        for (truth in listOf(1, 40, 150, 188, 250, 298)) {
            val search = MugiSpotSearch(chapters, 1.0, 298.0, 203.0)
            var asked = 0
            while (true) { val c = search.asked ?: break; if (c <= truth) search.yes() else search.notYet(); check(++asked < 40) }
            assertTrue((search.seen ?: 0.0) <= truth)
            assertTrue((search.next ?: 299.0) <= truth + 1)
        }
    }

    @Test
    fun `going back asks the same page again`() {
        val s = MugiSpotSearch((1..100).map { it.toDouble() }, 1.0, 100.0, 50.0)
        val first = s.asked
        s.yes()
        assertTrue(s.back())
        assertEquals(first, s.asked)
        assertTrue(!s.back())
    }

    private fun ep(n: Int, watched: Boolean = false, fraction: Float = 0f) = EmbeddedHost.AnimeEpisode(n, null, null, null, null, watched, fraction, null)

    @Test
    fun `the card says where you are`() {
        fun view(seen: Int, half: Int = 0) = MugiAnimeView.of("A", null, listOf(175, 102, 51), false, (1..328).map { ep(it, it <= seen, if (it == half) 0.6f else 0f) }, 0) { null }!!
        val a = view(119, 120)
        assertEquals(120, a.now?.n)
        assertEquals("119 of 175 watched", a.count)
        assertEquals("Season 1", a.place)
        val b = view(277)
        assertEquals(278, b.now?.n)
        assertEquals("277 of 328 watched", b.count)
        assertEquals("Season 3", b.place)
        assertNull(view(328).now)
        assertEquals(listOf(1 to 175, 176 to 277, 278 to 328), b.seasons.map { it.first to it.last })
    }

    @Test
    fun `reads the story and the seasons`() {
        fun node(id: Int, type: String, format: String, name: String, year: Int, more: String = "") =
            """{"id":$id,"type":"$type","format":"$format","status":"FINISHED","isAdult":false,"title":{"english":"$name"},"startDate":{"year":$year}$more}"""
        val next = ""","episodes":12,"relations":{"edges":[{"relationType":"SEQUEL","node":{"id":8}}]}"""
        val text = """{"data":{"a":{"media":[{"id":1,"format":"MANGA","status":"FINISHED","popularity":9,"title":{"english":"Fairy Tail"},"averageScore":70,"relations":{"edges":[
            {"relationType":"SEQUEL","node":${node(2, "MANGA", "MANGA", "Fairy Tail: 100 Years Quest", 2018)}},
            {"relationType":"PREQUEL","node":${node(3, "MANGA", "MANGA", "Fairy Tail Zero", 2014)}},
            {"relationType":"CHARACTER","node":${node(4, "MANGA", "MANGA", "Something else", 2014)}},
            {"relationType":"ADAPTATION","node":${node(8, "ANIME", "TV", "Fairy Tail 2", 2014, ",\"episodes\":13")}},
            {"relationType":"ADAPTATION","node":${node(7, "ANIME", "TV", "Fairy Tail", 2009, next)}},
            {"relationType":"ADAPTATION","node":${node(9, "ANIME", "MOVIE", "Film", 2012, ",\"episodes\":1")}}
        ]}}]}}}"""
        val f = MugiStoryLink.read(text, "Fairy Tail", false)!!
        assertEquals(listOf("Zero" to "Prequel"), f.before.map { it.name to it.place })
        assertEquals(listOf("100 Years Quest" to "Next"), f.after.map { it.name to it.place })
        assertEquals(listOf(listOf(7, 8)), f.anime.map { a -> a.parts.map { it.aniList } })
        assertNull(MugiStoryLink.read(text, "Fairy", false))
    }
}
