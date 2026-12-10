package mihon.domain.migration

import mihon.domain.migration.MigrationAlignment.Ch
import mihon.domain.migration.MigrationAlignment.Kind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Fictional books only ("The Lantern Keeper", "Harbor of Glass"). */
class MigrationAlignmentTest {

    private fun ch(id: Long, n: Double, name: String = "Chapter $n", read: Boolean = false, page: Long = 0, bm: Boolean = false) =
        Ch(id, n, name, read = read, bookmark = bm, lastPageRead = page)

    private fun MigrationAlignment.Result.t(newId: Long) = transfers.single { it.newId == newId }

    @Test
    fun exactNumbersCarryReadBookmarkAndHistory() {
        val old = listOf(ch(1, 1.0, read = true), ch(2, 2.0, read = true, bm = true), ch(3, 3.0))
        val new = listOf(ch(11, 1.0), ch(12, 2.0), ch(13, 3.0))
        val r = MigrationAlignment.align(old, new)
        assertTrue(r.t(11).read)
        assertTrue(r.t(12).read && r.t(12).bookmark)
        assertFalse(r.t(13).read)
        assertEquals(mapOf(1L to 11L, 2L to 12L, 3L to 13L), r.historyMap)
        assertTrue(r.unmatchedOld.isEmpty() && r.unmatchedNew.isEmpty())
    }

    @Test
    fun noBlanketMarkingUpToTheHighestReadNumber() {
        // old skipped chapter 2 (never read); the new source has it: it must stay unread
        val old = listOf(ch(1, 1.0, read = true), ch(3, 3.0, read = true))
        val new = listOf(ch(11, 1.0), ch(12, 2.0), ch(13, 3.0))
        val r = MigrationAlignment.align(old, new)
        assertTrue(r.transfers.none { it.newId == 12L && it.read })
        assertEquals(listOf(12L), r.unmatchedNew.map { it.id })
    }

    @Test
    fun splitChapterReadMarksEveryPart() {
        val old = listOf(ch(1, 1.0, read = true), ch(2, 2.0, read = true))
        val new = listOf(ch(11, 1.0), ch(21, 2.1), ch(22, 2.2))
        val r = MigrationAlignment.align(old, new)
        assertEquals(1, r.split)
        assertTrue(r.t(21).read && r.t(22).read)
        assertEquals(21L, r.historyMap[2L])
    }

    @Test
    fun mergedChapterReadOnlyWhenEveryPartWasRead() {
        val old = listOf(ch(1, 5.1, read = true), ch(2, 5.2), ch(3, 6.1, read = true), ch(4, 6.2, read = true))
        val new = listOf(ch(15, 5.0), ch(16, 6.0))
        val r = MigrationAlignment.align(old, new)
        assertEquals(2, r.merged)
        assertFalse(r.t(15).read)
        assertTrue(r.t(16).read)
    }

    @Test
    fun aSingleDecimalIsNotTreatedAsASplit() {
        val old = listOf(ch(1, 4.0, read = true))
        val new = listOf(ch(11, 4.5, name = "Extra: Harbor of Glass"))
        val r = MigrationAlignment.align(old, new)
        assertTrue(r.transfers.isEmpty())
        assertEquals(1, r.readUnmatched.size)
    }

    @Test
    fun offsetNumberingNeedsTitleAgreement() {
        // the new source counts the prologue as 1, so everything shifts by one
        val old = listOf(
            ch(1, 1.0, "Ch. 1 - The Lantern", read = true),
            ch(2, 2.0, "Ch. 2 - Salt Roads", read = true),
            ch(3, 3.0, "Ch. 3 - Glass Harbor"),
        )
        val new = listOf(
            ch(10, 0.0, "Ch. 0 - Before"),
            ch(11, 2.0, "Chapter 2: The Lantern"),
            ch(12, 3.0, "Chapter 3: Salt Roads"),
            ch(13, 4.0, "Chapter 4: Glass Harbor"),
        )
        val r = MigrationAlignment.align(old, new)
        // numbers 2 and 3 exist on both sides but carry other chapters' titles: the titles win
        assertEquals(1.0, r.offset)
        assertTrue(r.t(11).read && r.t(12).read)
        assertFalse(r.t(13).read)
        assertEquals(listOf(10L), r.unmatchedNew.map { it.id })
    }

    @Test
    fun offsetAppliesWhenNumbersDoNotOverlap() {
        val old = listOf(
            ch(1, 1.0, "The Lantern", read = true),
            ch(2, 2.0, "Salt Roads", read = true),
            ch(3, 3.0, "Glass Harbor"),
        )
        val new = listOf(
            ch(11, 101.0, "The Lantern"),
            ch(12, 102.0, "Salt Roads"),
            ch(13, 103.0, "Glass Harbor"),
            ch(14, 104.0, "Tidewatch"),
        )
        val r = MigrationAlignment.align(old, new)
        assertEquals(100.0, r.offset)
        assertTrue(r.t(11).read && r.t(12).read)
        assertFalse(r.t(13).read)
        assertEquals(listOf(14L), r.unmatchedNew.map { it.id })
    }

    @Test
    fun aSingleTitleAgreementIsNotEnoughForAnOffset() {
        val old = listOf(ch(1, 1.0, "The Lantern", read = true))
        val new = listOf(ch(11, 7.0, "The Lantern"))
        val r = MigrationAlignment.align(old, new)
        assertNull(r.offset)
        assertTrue(r.transfers.isEmpty())
    }

    @Test
    fun unnumberedChaptersMatchByTitle() {
        val old = listOf(ch(1, -1.0, "Prologue", read = true), ch(2, 1.0, read = true))
        val new = listOf(ch(11, -1.0, "prologue"), ch(12, 1.0))
        val r = MigrationAlignment.align(old, new)
        assertTrue(r.t(11).read)
    }

    @Test
    fun mangaPagePositionsAreNeverCopied() {
        val old = listOf(ch(1, 1.0, read = true), ch(2, 2.0, page = 14))
        val new = listOf(ch(11, 1.0), ch(12, 2.0))
        val r = MigrationAlignment.align(old, new, novel = false)
        assertNull(r.t(12).progress)
        assertEquals(listOf(2L), r.restartedInProgress)
        assertEquals(12L, r.historyMap[2L]) // Continue Reading still points at chapter 2
    }

    @Test
    fun novelPercentCopiedOnlyForExactNumberAndTitle() {
        val old = listOf(ch(1, 3.0, "Chapter 3 - Salt Roads", page = 42), ch(2, 4.0, "Chapter 4 - Tidewatch", page = 30))
        val new = listOf(ch(11, 3.0, "Ch.3 Salt Roads"), ch(12, 4.0, "Ch.4 A Different Night"))
        val r = MigrationAlignment.align(old, new, novel = true)
        assertEquals(42L, r.t(11).progress)
        assertNull(r.t(12).progress)
        assertEquals(listOf(2L), r.restartedInProgress)
    }

    @Test
    fun duplicateGroupsOfTheSameNumberCountOnce() {
        val old = listOf(ch(1, 1.0, read = true), ch(2, 1.0))
        val new = listOf(ch(11, 1.0))
        val r = MigrationAlignment.align(old, new)
        assertTrue(r.t(11).read)
        assertEquals(11L, r.historyMap[1L])
        assertEquals(11L, r.historyMap[2L])
    }

    @Test
    fun titleKeyRemovesNumbering() {
        assertEquals("the lantern", MigrationAlignment.titleKey("Vol.2 Ch. 12 - The Lantern"))
        assertEquals("", MigrationAlignment.titleKey("Chapter 12"))
    }
}
