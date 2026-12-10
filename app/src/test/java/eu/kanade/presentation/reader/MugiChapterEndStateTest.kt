package eu.kanade.presentation.reader

import eu.kanade.presentation.reader.MugiChapterEndState.Direction
import eu.kanade.presentation.reader.MugiChapterEndState.Ending
import eu.kanade.presentation.reader.MugiChapterEndState.Facts
import eu.kanade.presentation.reader.MugiChapterEndState.PromptSave
import eu.kanade.presentation.reader.MugiChapterEndState.Row
import eu.kanade.presentation.reader.MugiChapterEndState.STATUS_CANCELLED
import eu.kanade.presentation.reader.MugiChapterEndState.STATUS_COMPLETED
import eu.kanade.presentation.reader.MugiChapterEndState.STATUS_LICENSED
import eu.kanade.presentation.reader.MugiChapterEndState.STATUS_ONGOING
import eu.kanade.presentation.reader.MugiChapterEndState.STATUS_ON_HIATUS
import eu.kanade.presentation.reader.MugiChapterEndState.STATUS_PUBLISHING_FINISHED
import eu.kanade.presentation.reader.MugiChapterEndState.STATUS_UNKNOWN
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Fictional book: "The Lantern Keeper", 117 chapters read. */
class MugiChapterEndStateTest {

    @AfterEach fun reset() {
        MugiChapterEndState.clearForTests()
        MugiChapterEndState.resetTapsForTests()
    }

    private fun last(status: Long, total: Int? = null, trusted: Boolean? = null, highest: Double? = 117.0, trouble: Boolean = false) =
        MugiChapterEndState.decide(Facts(false, 117.0, highest, status, trouble, trusted, total))

    // ---------------------------------------------------------------- endings

    @Test fun nextChapterAlwaysWins() {
        listOf(STATUS_UNKNOWN, STATUS_ONGOING, STATUS_COMPLETED, STATUS_CANCELLED).forEach {
            assertEquals(Ending.NEXT, MugiChapterEndState.decide(Facts(true, 117.0, 200.0, it, true, true, 117)))
        }
    }

    @Test fun ongoingLatestIsCaughtUp() {
        assertEquals(Ending.CAUGHT_UP, last(STATUS_ONGOING))
        assertEquals(Ending.CAUGHT_UP, last(STATUS_ON_HIATUS))
        assertEquals(Ending.CAUGHT_UP, last(STATUS_ONGOING, total = 117))
    }

    @Test fun completedNeedsATrustedFinalChapter() {
        assertEquals(Ending.STORY_COMPLETE, last(STATUS_COMPLETED, total = 117))
        assertEquals(Ending.STORY_COMPLETE, last(STATUS_PUBLISHING_FINISHED, total = 117))
        assertEquals(Ending.STORY_COMPLETE, last(STATUS_UNKNOWN, total = 117, trusted = true))
        // the source's last available chapter alone is not proof
        assertEquals(Ending.UNKNOWN, last(STATUS_COMPLETED))
        assertEquals(Ending.UNKNOWN, last(STATUS_COMPLETED, total = 0))
        // completed, but chapters 118–120 aren't here
        assertEquals(Ending.UNKNOWN, last(STATUS_COMPLETED, total = 120))
    }

    @Test fun decimalFinalChapterCounts() {
        assertEquals(Ending.STORY_COMPLETE, MugiChapterEndState.decide(Facts(false, 117.5, 117.5, STATUS_COMPLETED, trustedTotal = 117)))
    }

    @Test fun unknownStatesNeverClaimAnything() {
        assertEquals(Ending.UNKNOWN, last(STATUS_UNKNOWN))
        assertEquals(Ending.UNKNOWN, last(STATUS_CANCELLED, total = 117))
        assertEquals(Ending.UNKNOWN, last(STATUS_LICENSED))
    }

    @Test fun sourceTroubleOrUnreadableListIsUnknown() {
        assertEquals(Ending.UNKNOWN, last(STATUS_ONGOING, trouble = true))
        assertEquals(Ending.UNKNOWN, last(STATUS_COMPLETED, total = 117, trouble = true))
        assertEquals(Ending.UNKNOWN, last(STATUS_ONGOING, highest = null))
    }

    @Test fun laterChaptersTheReaderCantReachIsUnknown() {
        // e.g. a scanlator filter hides 118
        assertEquals(Ending.UNKNOWN, last(STATUS_ONGOING, highest = 118.0))
        assertEquals(Ending.UNKNOWN, last(STATUS_COMPLETED, total = 118, highest = 118.0))
    }

    @Test fun unnumberedChapterIsUnknown() {
        assertEquals(Ending.UNKNOWN, MugiChapterEndState.decide(Facts(false, -1.0, 5.0, STATUS_ONGOING)))
    }

    @Test fun conflictingSourcesAreUnknown() {
        assertEquals(Ending.UNKNOWN, last(STATUS_ONGOING, total = 117, trusted = true))
        assertEquals(Ending.UNKNOWN, last(STATUS_COMPLETED, total = 117, trusted = false))
    }

    @Test fun ongoingWithMissingChaptersIsNotCaughtUp() {
        assertEquals(Ending.UNKNOWN, last(STATUS_ONGOING, total = 130))
    }

    // ---------------------------------------------------------------- direction

    @Test fun cuesFollowTheReaderLayout() {
        assertEquals("Swipe right to continue", MugiChapterEndState.cueText(Direction.RTL))
        assertEquals("Swipe left to continue", MugiChapterEndState.cueText(Direction.LTR))
        assertEquals("Scroll down to continue", MugiChapterEndState.cueText(Direction.VERTICAL_SCROLL))
        assertEquals("Swipe up to continue", MugiChapterEndState.cueText(Direction.VERTICAL_PAGED))
        assertEquals(MugiChapterEndState.Arrow.LEFT_BEFORE, MugiChapterEndState.arrow(Direction.RTL))
        assertEquals(MugiChapterEndState.Arrow.RIGHT_AFTER, MugiChapterEndState.arrow(Direction.LTR))
        assertEquals(MugiChapterEndState.Arrow.DOWN_AFTER, MugiChapterEndState.arrow(Direction.VERTICAL_SCROLL))
    }

    // ---------------------------------------------------------------- library row

    @Test fun historicMembershipGetsNoPromptAndNoUndo() {
        assertEquals(Row.NONE, MugiChapterEndState.row(favorite = true, savedHere = false, eligible = true))
        assertFalse(MugiChapterEndState.mayUndo(null, "p1", 5, favoriteNow = true))
    }

    @Test fun rowStates() {
        assertEquals(Row.OFFER, MugiChapterEndState.row(favorite = false, savedHere = false, eligible = true))
        assertEquals(Row.NONE, MugiChapterEndState.row(favorite = false, savedHere = false, eligible = false))
        assertEquals(Row.SAVED_HERE, MugiChapterEndState.row(favorite = true, savedHere = true, eligible = false))
        // undone elsewhere / removed: back to the offer rules
        assertEquals(Row.OFFER, MugiChapterEndState.row(favorite = false, savedHere = true, eligible = true))
    }

    @Test fun undoOnlyForThisPromptsSaveInTheSameProfile() {
        MugiChapterEndState.recordSave(PromptSave("p1", 5, listOf(3)))
        val s = MugiChapterEndState.promptSave("p1", 5)
        assertTrue(MugiChapterEndState.mayUndo(s, "p1", 5, favoriteNow = true))
        assertFalse(MugiChapterEndState.mayUndo(s, "p2", 5, favoriteNow = true))
        assertFalse(MugiChapterEndState.mayUndo(s, "p1", 6, favoriteNow = true))
        assertFalse(MugiChapterEndState.mayUndo(s, "p1", 5, favoriteNow = false))
        // the same book id in another profile is another book
        assertNull(MugiChapterEndState.promptSave("p2", 5))
    }

    @Test fun folderChangeAndForget() {
        MugiChapterEndState.recordSave(PromptSave("p1", 5, listOf(3)))
        MugiChapterEndState.updateFolders("p1", 5, listOf(9))
        assertEquals(listOf(9L), MugiChapterEndState.promptSave("p1", 5)?.categoryIds)
        MugiChapterEndState.forget("p1", 5)
        assertNull(MugiChapterEndState.promptSave("p1", 5))
    }

    @Test fun sessionMemoryIsBounded() {
        (1L..100L).forEach { MugiChapterEndState.recordSave(PromptSave("p1", it, emptyList())) }
        assertNull(MugiChapterEndState.promptSave("p1", 1))
        assertEquals(100L, MugiChapterEndState.promptSave("p1", 100)?.mangaId)
    }

    @Test fun offerOnlyFromChapterTwoOnward() {
        assertFalse(MugiChapterEndState.fromSecondChapter(0.0, 0))
        assertFalse(MugiChapterEndState.fromSecondChapter(1.0, 5)) // number wins over position
        assertFalse(MugiChapterEndState.fromSecondChapter(1.5, 2))
        assertTrue(MugiChapterEndState.fromSecondChapter(2.0, 0))
        assertTrue(MugiChapterEndState.fromSecondChapter(117.0, null))
        // unnumbered: by place in the book
        assertFalse(MugiChapterEndState.fromSecondChapter(-1.0, 0))
        assertTrue(MugiChapterEndState.fromSecondChapter(-1.0, 1))
        assertFalse(MugiChapterEndState.fromSecondChapter(-1.0, null))
    }

    @Test fun webViewTapsNeedTheTokenAndARealTouch() {
        assertTrue(MugiChapterEndState.webTapAccepted("t1", "t1", nowMs = 10_000, lastTouchUpMs = 9_800))
        assertFalse(MugiChapterEndState.webTapAccepted("t0", "t1", 10_000, 9_800)) // wrong / old page
        assertFalse(MugiChapterEndState.webTapAccepted("", "", 10_000, 9_800)) // panel cleared
        assertFalse(MugiChapterEndState.webTapAccepted("t1", "t1", 10_000, 0)) // never touched (script call)
        assertFalse(MugiChapterEndState.webTapAccepted("t1", "t1", 10_000, 5_000)) // touch too long ago
        assertFalse(MugiChapterEndState.webTapAccepted("t1", "t1", 10_000, 12_000)) // clock nonsense
    }

    @Test fun tapZonesSkipOnlyRightAfterAControlTap() {
        assertFalse(MugiChapterEndState.tapZoneSuppressed(1_000)) // nothing tapped yet: zones work
        MugiChapterEndState.markControlTap(10_000)
        assertTrue(MugiChapterEndState.tapZoneSuppressed(10_300)) // the same tap, confirmed later by the detector
        assertFalse(MugiChapterEndState.tapZoneSuppressed(11_000)) // the next tap: zones work again
        assertFalse(MugiChapterEndState.tapZoneSuppressed(9_000))
    }

    @Test fun profileSwitchStopsLateCallbacks() {
        assertTrue(MugiChapterEndState.stillSameProfile("p1", "p1"))
        assertFalse(MugiChapterEndState.stillSameProfile("p1", "p2"))
    }
}
