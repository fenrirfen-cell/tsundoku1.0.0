package eu.kanade.presentation.more

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReadingAssistantBrainTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun book(
        id: Long, title: String, genres: List<String> = emptyList(), read: Long = 0, total: Long = 100,
        lastReadDaysAgo: Int? = null, uploadDaysAgo: Int = 300, addedDaysAgo: Int = 400, kb: String? = null, novel: Boolean = false,
    ) = AssistantBook(
        mangaId = id, title = title, cover = null, genres = genres, isNovel = novel,
        readCount = read, unreadCount = total - read, totalChapters = total,
        lastRead = lastReadDaysAgo?.let { now - it * day } ?: 0L, latestUpload = now - uploadDaysAgo * day,
        dateAdded = now - addedDaysAgo * day, kbType = kb,
    )

    @Test
    fun titleMatchingPrefersExactThenStart() {
        val books = listOf(book(1, "Frieren: Beyond Journey's End"), book(2, "Frieren"), book(3, "Solo Leveling"))
        assertEquals(listOf(2L, 1L), ReadingAssistantBrain.matchTitle("frieren", books).map { it.mangaId })
        assertEquals(listOf(3L), ReadingAssistantBrain.matchTitle("solo", books).map { it.mangaId })
        assertTrue(ReadingAssistantBrain.matchTitle("berserk", books).isEmpty())
    }

    @Test
    fun kindsComeFromKnowledgeBaseThenTags() {
        assertEquals(ReadType.MANHWA, ReadingAssistantBrain.kindOf(book(1, "A", kb = "manhwa", genres = listOf("Manga"))))
        assertEquals(ReadType.MANHWA, ReadingAssistantBrain.kindOf(book(2, "B", genres = listOf("Action", "Manhwa"))))
        assertEquals(ReadType.WEBTOON, ReadingAssistantBrain.kindOf(book(3, "C", genres = listOf("Long Strip"))))
        assertEquals(ReadType.NOVEL, ReadingAssistantBrain.kindOf(book(4, "D", novel = true)))
        assertEquals(null, ReadingAssistantBrain.kindOf(book(5, "E", genres = listOf("Action"))))
        assertTrue(ReadingAssistantBrain.isKind(book(6, "F", kb = "manhwa", genres = listOf("Long Strip")), ReadType.WEBTOON))
    }

    @Test
    fun recommendationsComeFromYourLibraryAndExplainWhy() {
        val books = listOf(
            book(1, "Read a lot", genres = listOf("Fantasy", "Adventure"), read = 150, total = 150, lastReadDaysAgo = 40),
            book(2, "Saved fantasy", genres = listOf("Fantasy"), read = 0),
            book(3, "Saved romance", genres = listOf("Romance"), read = 0),
            book(4, "Reading now", genres = listOf("Fantasy"), read = 10, lastReadDaysAgo = 2),
        )
        val recs = ReadingAssistantBrain.recommend(books, now, null)
        assertEquals(listOf(2L, 3L), recs.map { it.book.mangaId })
        assertTrue(recs.first().reason.contains("Fantasy"))
        assertFalse(recs.any { it.book.mangaId == 4L }) // read in the last two weeks → that's "continue"
    }

    @Test
    fun newChaptersAndLastReading() {
        val books = listOf(
            book(1, "New since", read = 10, lastReadDaysAgo = 20, uploadDaysAgo = 3),
            book(2, "Nothing new", read = 10, lastReadDaysAgo = 5, uploadDaysAgo = 30),
        )
        assertEquals(listOf(1L), ReadingAssistantBrain.newChapters(books).map { it.mangaId })
        assertEquals(2L, ReadingAssistantBrain.lastReading(books)?.mangaId)
    }

    @Test
    fun relationsFromReadingAtlasCache() {
        val o = Json.parseToJsonElement(
            """{"relations":{"edges":[
              {"relationType":"SEQUEL","node":{"id":2,"type":"MANGA","format":"MANGA","title":{"english":"Part Two"}}},
              {"relationType":"ADAPTATION","node":{"id":3,"idMal":30,"type":"ANIME","format":"TV","title":{"romaji":"The Anime"}}},
              {"relationType":"CHARACTER","node":{"id":4,"type":"ANIME","title":{"romaji":"Ignored"}}},
              {"relationType":"SIDE_STORY","node":{"id":5,"type":"MANGA","isAdult":"true","title":{"romaji":"Hidden"}}}
            ]}}""",
        ) as JsonObject
        val works = ReadingAssistantBrain.relatedFromCache(o)
        assertEquals(listOf(2, 3), works.map { it.aniListId })
        assertEquals(listOf(2), ReadingAssistantBrain.filterRelated(works, RelatedKind.SEQUELS).map { it.aniListId })
        assertEquals(listOf(3), ReadingAssistantBrain.filterRelated(works, RelatedKind.ANIME).map { it.aniListId })
        assertEquals(30, works.first { it.anime }.malId)
    }
}
