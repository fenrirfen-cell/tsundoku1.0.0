package eu.kanade.presentation.more

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Story information for books AniList doesn't list: shapes as the catalogs answered in the live probe (Dec 9). */
class MugiWorkInfoTest {

    private fun o(s: String) = Json.parseToJsonElement(s) as JsonObject

    private val mal = o(
        """{"id":121496,"title":"Solo Leveling","main_picture":{"medium":"https://cdn.myanimelist.net/images/manga/3/222295.jpg"},
        "status":"finished","num_volumes":15,"num_chapters":201,"start_date":"2018-03-04","end_date":"2023-05-31",
        "related_manga":[{"node":{"id":172429,"title":"Solo Leveling: Ragnarok","main_picture":{"medium":"r.jpg"}},"relation_type":"sequel","relation_type_formatted":"Sequel"},
                         {"node":{"id":5,"title":"Some Character Book"},"relation_type":"character"}],
        "related_anime":[{"node":{"id":52299,"title":"Ore dake Level Up na Ken"},"relation_type":"adaptation"},
                         {"node":{"id":99999,"title":"Unmapped Anime"},"relation_type":"adaptation"}]}""",
    )
    private val mu = o(
        """{"series_id":15180124327,"title":"Solo Leveling","year":"2018","completed":true,"latest_chapter":201,
        "related_series":[{"relation_type":"Sequel","related_series_id":47955563021,"related_series_name":"Solo Leveling: Ragnarok"},
                          {"relation_type":"Adapted From","related_series_id":13184758110,"related_series_name":"Solo Leveling (Novel)"},
                          {"relation_type":"Spin-Off","related_series_id":33692781764,"related_series_name":"Solo Leveling: Arise"}],
        "anime":{"start":"Chap 0 (S1) / Chap 46 (S2)","end":"Chap 45 (S1) / Chap 110 (S2)"},
        "publishers":[{"publisher_name":"Daum","type":"Original"},{"publisher_name":"IZE Press","type":"English"}]}""",
    )
    private val anilistAnime = listOf(
        o("""{"id":151807,"idMal":52299,"format":"TV","status":"FINISHED","episodes":12,"title":{"english":"Solo Leveling","romaji":"Ore dake Level Up na Ken"},"startDate":{"year":2024,"month":1,"day":7},"coverImage":{"medium":"a.jpg"}}"""),
    )

    @Test
    fun mergesCatalogsWithoutInventingAnything() {
        val i = MugiWorkInfo.merge(mal, mu, null, anilistAnime)
        assertEquals("Completed", i.status)
        assertEquals("2018–2023", i.years)
        assertEquals(15, i.volumes)
        assertEquals(201, i.chapters)
        assertEquals(listOf("Daum"), i.publishers)
        assertEquals(listOf("MyAnimeList", "MangaUpdates"), i.providers)
        assertEquals("Chap 0 (S1) / Chap 46 (S2) → Chap 45 (S1) / Chap 110 (S2)", i.animeNote)
        val titles = i.related.map { it.title to it.relation }
        // the sequel once (MyAnimeList and MangaUpdates both list it), the novel as the source, the spin-off
        assertEquals(1, titles.count { it.first == "Solo Leveling: Ragnarok" })
        assertTrue("Solo Leveling (Novel)" to "Source" in titles)
        assertTrue("Solo Leveling: Arise" to "Spin-off" in titles)
        // relations that aren't story works are left out
        assertFalse(titles.any { it.first == "Some Character Book" })
        // the anime: only the one AniList lists under the same MyAnimeList id, with its exact AniList id
        val anime = i.related.filter { it.anime && it.aniListId != null }
        assertEquals(1, anime.size)
        assertEquals(151807, anime.single().aniListId)
        assertEquals("2024-01-07", anime.single().dateText)
        assertEquals("12 ep", anime.single().units)
        // an anime only MyAnimeList lists: its exact MyAnimeList id, no AniList id, nothing else made up
        val malOnly = i.related.single { it.anime && it.aniListId == null }
        assertEquals(99999L, malOnly.malId)
        assertEquals("Unmapped Anime", malOnly.title)
        assertEquals(null, malOnly.status)
        assertEquals(null, malOnly.dateText)
    }

    @Test
    fun missingFieldsStayEmpty() {
        val i = MugiWorkInfo.merge(null, o("""{"series_id":1,"title":"X","related_series":[]}"""), null, emptyList())
        assertNull(i.status)
        assertNull(i.volumes)
        assertNull(i.animeNote)
        assertTrue(i.related.isEmpty())
    }

    @Test
    fun relationNames() {
        assertEquals("Sequel", MugiWorkInfo.relationLabel("sequel"))
        assertEquals("Spin-off", MugiWorkInfo.relationLabel("Spin-Off"))
        assertEquals("Source", MugiWorkInfo.relationLabel("Adapted From"))
        assertEquals("Alternative version", MugiWorkInfo.relationLabel("alternative_version"))
        assertNull(MugiWorkInfo.relationLabel("character"))
        assertNull(MugiWorkInfo.relationLabel("Doujinshi"))
    }
}
