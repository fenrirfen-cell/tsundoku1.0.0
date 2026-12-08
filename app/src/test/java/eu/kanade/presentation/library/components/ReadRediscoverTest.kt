package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga

class ReadRediscoverTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun book(id: Long, read: Long, total: Long, lastReadDaysAgo: Int?, latestUploadDaysAgo: Int, addedDaysAgo: Int = 400) = LibraryManga(
        manga = Manga.create().copy(id = id, title = "Book $id", favorite = true, dateAdded = now - addedDaysAgo * day),
        categories = emptyList(), totalChapters = total, readCount = read, bookmarkCount = 0,
        latestUpload = now - latestUploadDaysAgo * day, chapterFetchedAt = 0,
        lastRead = lastReadDaysAgo?.let { now - it * day } ?: 0,
    )

    @Test
    fun `private books are never suggested and recent reading stays in Continue Reading`() {
        val list = listOf(
            book(1, 10, 20, lastReadDaysAgo = 40, latestUploadDaysAgo = 5), // new chapters since you stopped
            book(2, 10, 20, lastReadDaysAgo = 40, latestUploadDaysAgo = 50), // paused
            book(3, 0, 20, lastReadDaysAgo = null, latestUploadDaysAgo = 50), // saved, not started
            book(4, 10, 20, lastReadDaysAgo = 3, latestUploadDaysAgo = 1), // read recently: Continue Reading has it
            book(5, 10, 20, lastReadDaysAgo = 40, latestUploadDaysAgo = 5), // private
            book(6, 20, 20, lastReadDaysAgo = 90, latestUploadDaysAgo = 90), // finished
        )
        val picks = readRediscover(list, isPrivate = { it == 5L }, hidden = { false }, now = now)
        assertEquals(listOf(1L, 2L, 3L), picks.map { it.mangaId })
        assertEquals(listOf("New chapters", "Unfinished", "Saved, not started"), picks.map { it.reason })
        assertTrue(picks.none { it.mangaId == 5L })
        assertEquals(listOf(2L, 3L), readRediscover(list, { it == 5L }, { it == 1L }, now).map { it.mangaId })
    }

    @Test
    fun `a forgotten favourite needs a high score, finishing alone never counts`() {
        val finishedLongAgo = book(7, 50, 50, 300, 400)
        val scoredLongAgo = book(8, 20, 50, 300, 400)
        val scoredRecently = book(9, 20, 50, 20, 400)
        val scores = mapOf(8L to 9.0, 9L to 9.0, 7L to 5.0)
        val picks = readRediscover(listOf(finishedLongAgo, scoredLongAgo, scoredRecently), { false }, { false }, now, score = { scores[it] })
        assertEquals("Forgotten favourite", picks.first { it.mangaId == 8L }.reason)
        assertEquals(null, picks.firstOrNull { it.reason == "Forgotten favourite" && it.mangaId != 8L })
    }
}
