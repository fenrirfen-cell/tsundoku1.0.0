package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReadForYouSavedTest {
    private fun rec(url: String, source: Long = 1L) = SavedRec(source, url, "T $url")

    @Test
    fun rowFromABookNowInTheSecretLibraryIsDropped() {
        val saved = listOf(
            SavedReadRow("Because you read ", "Secret title", seedId = 7L, items = listOf(rec("/a"))),
            SavedReadRow("Popular on ", "Source", seedId = null, items = listOf(rec("/b"))),
        )
        val kept = FenrirReadForYou.keepSaved(saved, owned = emptySet(), isPrivate = { it == 7L })
        assertEquals(listOf("Source"), kept.map { it.accent })
    }

    @Test
    fun booksYouAddedLeaveTheRowsAndEmptyRowsGo() {
        val saved = listOf(
            SavedReadRow("More from ", "Author", seedId = 3L, items = listOf(rec("/a"), rec("/b"))),
            SavedReadRow("Popular on ", "Source", seedId = null, items = listOf(rec("/c"))),
        )
        val kept = FenrirReadForYou.keepSaved(saved, owned = setOf(1L to "/a", 1L to "/c"), isPrivate = { false })
        assertEquals(1, kept.size)
        assertEquals(listOf("/b"), kept.single().items.map { it.url })
    }

    @Test
    fun searchEverywhereItemsStay() {
        val saved = listOf(SavedReadRow("Because you read ", "X", seedId = 1L, items = listOf(rec("/a", FenrirRecs.SEARCH_EVERYWHERE))))
        val kept = FenrirReadForYou.keepSaved(saved, owned = setOf(FenrirRecs.SEARCH_EVERYWHERE to "/a"), isPrivate = { false })
        assertEquals(1, kept.size)
    }
}
