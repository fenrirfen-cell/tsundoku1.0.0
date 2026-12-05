package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.data.library.MugiReadingChoice.ChapterMatch
import eu.kanade.tachiyomi.data.library.MugiReadingChoice.Membership
import eu.kanade.tachiyomi.data.library.MugiReadingChoice.SaveStep
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiReadingChoiceTest {
    @Test fun `exact match by number including decimals and zero`() {
        assertEquals(ChapterMatch.EXACT, MugiReadingChoice.match(listOf(1.0, 2.0, 2.5, 3.0), 2.5))
        assertEquals(ChapterMatch.EXACT, MugiReadingChoice.match(listOf(0.0, 1.0), 0.0))
        assertEquals(ChapterMatch.UNAVAILABLE, MugiReadingChoice.match(listOf(12.0, 13.0), 12.05))
    }

    @Test fun `non contiguous lists and missing chapters`() {
        assertEquals(ChapterMatch.UNAVAILABLE, MugiReadingChoice.match(listOf(1.0, 2.0, 5.0, 9.0), 4.0))
        assertEquals(ChapterMatch.EXACT, MugiReadingChoice.match(listOf(1.0, 2.0, 5.0, 9.0), 9.0))
    }

    @Test fun `never matches by chapter count`() {
        // same number of chapters but the number you're on isn't there
        assertEquals(ChapterMatch.UNAVAILABLE, MugiReadingChoice.match(listOf(101.0, 102.0, 103.0), 3.0))
    }

    @Test fun `duplicates and unknown numbers are ambiguous, failures are failures`() {
        assertEquals(ChapterMatch.AMBIGUOUS, MugiReadingChoice.match(listOf(7.0, 7.0, 8.0), 7.0))
        assertEquals(ChapterMatch.AMBIGUOUS, MugiReadingChoice.match(listOf(7.0), -1.0))
        assertEquals(ChapterMatch.FAILED, MugiReadingChoice.match(null, 7.0))
        assertEquals(ChapterMatch.UNAVAILABLE, MugiReadingChoice.match(listOf(-1.0, -1.0), 7.0))
    }

    @Test fun `labels`() {
        assertEquals("12", MugiReadingChoice.numberLabel(12.0))
        assertEquals("12.5", MugiReadingChoice.numberLabel(12.5))
        assertEquals(null, MugiReadingChoice.numberLabel(-1.0))
        assertEquals("Resume", MugiReadingChoice.resumeLabel(null, null))
        assertEquals("Read Ch. 40", MugiReadingChoice.resumeLabel(40.0, "Chapter 40"))
        assertEquals("Read Ch. 10.5", MugiReadingChoice.resumeLabel(10.5, "x"))
        assertEquals("Read Extra", MugiReadingChoice.resumeLabel(-1.0, "Extra"))
    }

    private data class C(val n: Double, val name: String)

    @Test fun `chapter search by number or name`() {
        val list = listOf(C(1.0, "Chapter 1"), C(10.0, "Chapter 10"), C(10.5, "Chapter 10.5 Special"), C(-1.0, "Prologue"))
        assertEquals(listOf(C(10.0, "Chapter 10")), MugiReadingChoice.search(list, "10", { it.n }, { it.name }).filter { it.n == 10.0 })
        assertEquals(listOf(C(10.5, "Chapter 10.5 Special")), MugiReadingChoice.search(list, "10.5", { it.n }, { it.name }))
        assertEquals(listOf(C(-1.0, "Prologue")), MugiReadingChoice.search(list, "prolo", { it.n }, { it.name }))
        assertEquals(list, MugiReadingChoice.search(list, " ", { it.n }, { it.name }))
    }

    @Test fun `locked never reveals private membership`() {
        assertEquals(Membership.NONE, MugiReadingChoice.visibleMembership(favorite = true, private = true, unlocked = false))
        assertEquals(Membership.SECRET, MugiReadingChoice.visibleMembership(favorite = true, private = true, unlocked = true))
        assertEquals(Membership.LIBRARY, MugiReadingChoice.visibleMembership(favorite = true, private = false, unlocked = false))
        assertEquals(Membership.NONE, MugiReadingChoice.visibleMembership(favorite = false, private = false, unlocked = true))
    }

    @Test fun `save steps never duplicate and moves ask first`() {
        assertEquals(SaveStep.ADD, MugiReadingChoice.saveStep(favorite = false, private = false, toSecret = true))
        assertEquals(SaveStep.ADD, MugiReadingChoice.saveStep(favorite = false, private = false, toSecret = false))
        assertEquals(SaveStep.NOTHING, MugiReadingChoice.saveStep(favorite = true, private = false, toSecret = false))
        assertEquals(SaveStep.NOTHING, MugiReadingChoice.saveStep(favorite = true, private = true, toSecret = true))
        assertEquals(SaveStep.CONFIRM_MOVE, MugiReadingChoice.saveStep(favorite = true, private = false, toSecret = true))
        assertEquals(SaveStep.CONFIRM_MOVE, MugiReadingChoice.saveStep(favorite = true, private = true, toSecret = false))
    }

    @Test fun `verification before any secret change`() {
        assertTrue(MugiReadingChoice.needsVerify(toSecret = true, private = false, unlocked = false, protectOn = true))
        assertTrue(MugiReadingChoice.needsVerify(toSecret = false, private = true, unlocked = false, protectOn = true))
        assertFalse(MugiReadingChoice.needsVerify(toSecret = false, private = false, unlocked = false, protectOn = true))
        assertFalse(MugiReadingChoice.needsVerify(toSecret = true, private = false, unlocked = true, protectOn = true))
        assertFalse(MugiReadingChoice.needsVerify(toSecret = true, private = false, unlocked = false, protectOn = false))
    }
}

class MugiPairByNumberTest {
    @Test fun `pairs exact single matches only`() {
        val old = listOf(1.0, 2.0, 2.5, 3.0, -1.0)
        val new = listOf(1.0, 2.5, 3.0, 3.0, 4.0)
        val pairs = MugiReadingChoice.pairByNumber(old, new, { it }, { it })
        assertEquals(listOf(1.0 to 1.0, 2.5 to 2.5), pairs)
    }
}
