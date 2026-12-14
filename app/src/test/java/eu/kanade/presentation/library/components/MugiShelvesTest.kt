package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiShelvesTest {
    private val now = 100 * MugiShelves.DAY_MS
    private fun facts(
        total: Long = 50, read: Long = 10, lastRead: Long = now - 5 * MugiShelves.DAY_MS,
        upload: Long = 0, fetched: Long = 0, next: Long = 0, ended: Boolean = false, dl: Int = 0,
    ) = ShelfFacts(total, read, lastRead, upload, fetched, next, ended, dl)

    @Test
    fun newChaptersOnlyWhenSomethingArrivedAfterYouLastRead() {
        assertTrue(MugiShelf.NEW_CHAPTERS in MugiShelves.shelvesOf(facts(upload = now - MugiShelves.DAY_MS), now))
        assertFalse(MugiShelf.NEW_CHAPTERS in MugiShelves.shelvesOf(facts(upload = now - 9 * MugiShelves.DAY_MS), now))
        // never started: not "new chapters"
        assertFalse(MugiShelf.NEW_CHAPTERS in MugiShelves.shelvesOf(facts(read = 0, lastRead = 0, upload = now), now))
        // all read: nothing new to read
        assertFalse(MugiShelf.NEW_CHAPTERS in MugiShelves.shelvesOf(facts(total = 10, read = 10, upload = now), now))
    }

    @Test
    fun expectedSoonWithinAWeekAndNeverForFinishedSeries() {
        assertTrue(MugiShelf.EXPECTED_SOON in MugiShelves.shelvesOf(facts(next = now + 2 * MugiShelves.DAY_MS), now))
        assertFalse(MugiShelf.EXPECTED_SOON in MugiShelves.shelvesOf(facts(next = now + 9 * MugiShelves.DAY_MS), now))
        assertFalse(MugiShelf.EXPECTED_SOON in MugiShelves.shelvesOf(facts(next = now - 1), now))
        assertFalse(MugiShelf.EXPECTED_SOON in MugiShelves.shelvesOf(facts(next = now + MugiShelves.DAY_MS, ended = true), now))
    }

    @Test
    fun readyOfflineNeedsDownloadsAndUnreadChapters() {
        assertTrue(MugiShelf.READY_OFFLINE in MugiShelves.shelvesOf(facts(dl = 3), now))
        assertFalse(MugiShelf.READY_OFFLINE in MugiShelves.shelvesOf(facts(dl = 0), now))
        assertFalse(MugiShelf.READY_OFFLINE in MugiShelves.shelvesOf(facts(total = 10, read = 10, dl = 3), now))
    }

    @Test
    fun almostFinishedIsThreeChaptersOrTenPercentLeft() {
        assertTrue(MugiShelf.ALMOST_FINISHED in MugiShelves.shelvesOf(facts(total = 12, read = 9), now))
        assertTrue(MugiShelf.ALMOST_FINISHED in MugiShelves.shelvesOf(facts(total = 200, read = 181), now))
        assertFalse(MugiShelf.ALMOST_FINISHED in MugiShelves.shelvesOf(facts(total = 200, read = 150), now))
        assertFalse(MugiShelf.ALMOST_FINISHED in MugiShelves.shelvesOf(facts(total = 3, read = 0, lastRead = 0), now))
        assertEquals(emptySet<MugiShelf>(), MugiShelves.shelvesOf(facts(total = 12, read = 12), now))
    }
}
