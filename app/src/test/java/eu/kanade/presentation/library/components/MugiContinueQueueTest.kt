package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiContinueQueueTest {
    private data class H(val id: Long, val at: Long)

    @Test
    fun `newest reading first, ties by id, duplicates once, capped at 10`() {
        val items = listOf(H(3, 100), H(1, 300), H(2, 300), H(1, 50)) + (10L..30L).map { H(it, 10) }
        val out = continueOrder(items, { it.at }, { it.id })
        assertEquals(listOf(1L, 2L, 3L), out.take(3).map { it.id })
        assertEquals(10, out.size)
        assertEquals(out.size, out.map { it.id }.toSet().size)
    }

    @Test
    fun `saved books only in their own category, unsaved only in All`() {
        assertTrue(continueEligible(saved = true, inCategory = true, allowUnsaved = false))
        assertFalse(continueEligible(saved = true, inCategory = false, allowUnsaved = true))
        assertTrue(continueEligible(saved = true, inCategory = null, allowUnsaved = true))
        assertTrue(continueEligible(saved = false, inCategory = null, allowUnsaved = true))
        assertFalse(continueEligible(saved = false, inCategory = false, allowUnsaved = false))
    }

    @Test
    fun `hold threshold is within the 450 to 500 ms window`() {
        assertTrue(eu.kanade.presentation.components.MugiRevealHoldMs in 450L..500L)
    }
}

class MugiContinueDedupTest {
    private data class B(val id: Long, val title: String, val links: List<Pair<Long, Long>>)

    @Test
    fun `same tracker entry from two sources counts once, newest kept`() {
        val newest = B(2, "Blue Flame", listOf(1L to 555L))
        val older = B(1, "Blue Flame (other source)", listOf(1L to 555L, 2L to 9L))
        val out = dedupeVerified(listOf(newest, older)) { verifiedTrackKeys(it.links) }
        assertEquals(listOf(2L), out.map { it.id })
    }

    @Test
    fun `identical titles without a verified link are never merged`() {
        val a = B(1, "Blue Flame", emptyList())
        val b = B(2, "Blue Flame", emptyList())
        val c = B(3, "Blue Flame", listOf(1L to 0L)) // remote ID 0 = not really linked
        val out = dedupeVerified(listOf(a, b, c)) { verifiedTrackKeys(it.links) }
        assertEquals(3, out.size)
    }
}

class MugiContinueBelongsTest {
    @Test
    fun `All takes every eligible book, saved or not`() {
        assertTrue(continueBelongs(categoryId = null, saved = false, memberIds = emptyList()))
        assertTrue(continueBelongs(categoryId = null, saved = true, memberIds = listOf(4)))
    }

    @Test
    fun `a category shows only books assigned to it, manual moves included`() {
        val novels = 4L
        val manga = 7L
        assertTrue(continueBelongs(categoryId = novels, saved = true, memberIds = listOf(novels, 9)))
        // a manga (assigned to Manga) never appears under Novels, and the other way round
        assertFalse(continueBelongs(categoryId = novels, saved = true, memberIds = listOf(manga)))
        assertFalse(continueBelongs(categoryId = manga, saved = true, memberIds = listOf(novels)))
        // no category = Default
        assertTrue(continueBelongs(categoryId = 0, saved = true, memberIds = emptyList()))
        assertFalse(continueBelongs(categoryId = novels, saved = true, memberIds = emptyList()))
    }

    @Test
    fun `books read but not saved have no category, so only All shows them`() {
        for (cat in listOf(0L, 3L, 4L, 7L)) assertFalse(continueBelongs(categoryId = cat, saved = false, memberIds = emptyList()))
        assertTrue(continueBelongs(categoryId = null, saved = false, memberIds = emptyList()))
    }

    @Test
    fun `the All view is no categories, one page, or your own category named All`() {
        fun cat(id: Long, name: String) = tachiyomi.domain.category.model.Category(id = id, name = name, order = id, flags = 0L)
        assertTrue(continueIsAllView(null, 3))
        assertTrue(continueIsAllView(cat(4, "Novels"), 1))
        assertTrue(continueIsAllView(cat(2, " all "), 4))
        assertFalse(continueIsAllView(cat(4, "Novels"), 4))
        assertFalse(continueIsAllView(cat(0, "All"), 4)) // the system Default page keeps its own membership
    }
}

class MugiContinueDaysTest {
    @Test
    fun `caught up on an ongoing series stays, an ended fully-read one leaves`() {
        assertFalse(continueFinished(read = 120, total = 120, status = 1)) // ongoing
        assertFalse(continueFinished(read = 120, total = 120, status = 0)) // unknown
        assertFalse(continueFinished(read = 40, total = 120, status = 2)) // completed, still reading
        assertTrue(continueFinished(read = 120, total = 120, status = 2)) // completed
        assertTrue(continueFinished(read = 80, total = 80, status = 5)) // cancelled
    }

    @Test
    fun `unsaved books show on shelves of their type, sorter shelf wins, custom shelves never`() {
        val all = 0; val manga = 1; val novel = 2
        assertEquals(manga, continueShelfType(all, "Manga"))
        assertEquals(manga, continueShelfType(all, "Webtoon"))
        assertEquals(novel, continueShelfType(all, "Novels"))
        assertEquals(all, continueShelfType(all, "Favorites"))
        assertEquals(novel, continueShelfType(novel, "Anything"))
        assertTrue(continueUnsavedBelongs(5, manga, manga, null))
        assertFalse(continueUnsavedBelongs(5, manga, novel, null))
        assertFalse(continueUnsavedBelongs(5, all, manga, null))
        assertTrue(continueUnsavedBelongs(6, manga, manga, 6))
        assertFalse(continueUnsavedBelongs(5, manga, manga, 6))
    }

    @Test
    fun `the number on Updates goes away once you looked, and comes back with newer chapters`() {
        val found = mapOf(1L to 100L, 2L to 200L)
        assertEquals(2, MugiShelves.unseen(found, 0))
        assertEquals(0, MugiShelves.unseen(found, 200))
        assertEquals(1, MugiShelves.unseen(found + (3L to 300L), 200))
    }

    @Test
    fun `shelf names are never cut off, and the number of books goes before the words get small`() {
        // 335 px at full size with the number, 285 without
        fun size(room: Int) = mugiShelfSize { s, counted -> (if (counted) 335 else 285) * s <= room }
        assertEquals(1f to true, size(400))
        assertEquals(true, size(316).let { it.second && it.first * 335 <= 316 })
        assertEquals(false, size(270).second)
        assertTrue(size(200).let { !it.second && it.first * 285 <= 200 })
    }
}
