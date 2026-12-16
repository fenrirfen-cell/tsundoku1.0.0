package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

/** Owner's Read-wheel handoff (Dec 15): where release-to-read opens, the category swipe intent, the info card text. */
class MugiReadWheelTest {
    private fun ch(id: Long, read: Boolean = false, page: Long = 0) = Chapter.create().copy(id = id, read = read, lastPageRead = page)

    @Test
    fun unreadBookOpensFirstChapterFirstPage() {
        val (c, p) = MugiWheelTarget.pick(listOf(ch(1), ch(2), ch(3)))!!
        assertEquals(1L, c.id); assertEquals(0, p)
    }

    @Test
    fun startedBookOpensSavedPage() {
        val (c, p) = MugiWheelTarget.pick(listOf(ch(1, read = true), ch(2, page = 11), ch(3)))!!
        assertEquals(2L, c.id); assertEquals(11, p)
    }

    @Test
    fun finishedChapterOpensTheNextOne() {
        val (c, p) = MugiWheelTarget.pick(listOf(ch(1, read = true), ch(2, read = true), ch(3)))!!
        assertEquals(3L, c.id); assertEquals(0, p)
    }

    @Test
    fun noChapters() = assertNull(MugiWheelTarget.pick(emptyList()))

    @Test
    fun verticalOrDiagonalStartKeepsTheCategory() {
        assertFalse(MugiPagerIntent.isHorizontal(3f, 10f))   // vertical, drifting sideways
        assertFalse(MugiPagerIntent.isHorizontal(10f, 9f))   // diagonal
        assertTrue(MugiPagerIntent.isHorizontal(12f, 4f))    // deliberate sideways swipe
    }

    @Test
    fun premiseIsShort() {
        assertEquals("A courier follows a message.", MugiWheelInfo.premise("A courier follows a message.\nSecond line"))
        val long = "x".repeat(70) + ". " + "y".repeat(120)
        assertEquals("x".repeat(70) + ".", MugiWheelInfo.premise(long))
        assertNull(MugiWheelInfo.premise(null))
    }

    @Test
    fun offlinePagesInNaturalOrder() {
        assertEquals(listOf("p/2.jpg", "p/10.jpg", "p/11.png"), MugiWheelTarget.pageOrder(listOf("p/10.jpg", "ComicInfo.xml", "p/2.jpg", "p/11.png", "p/.thumb.jpg")))
    }

    @Test
    fun novelHtmlBecomesParagraphs() {
        assertEquals("Hello & welcome\n\nSecond line", MugiWheelInfo.plainText("<p>Hello &amp; welcome</p><p>Second<br/>line</p>").replace("Second\n\nline", "Second line"))
        assertEquals("plain", MugiWheelInfo.plainText("  plain "))
    }

    @Test
    fun ageReadsShort() {
        val now = 10L * 24 * 60 * 60_000
        assertEquals("2 h ago", MugiWheelInfo.age(now - 2 * 60 * 60_000, now))
        assertEquals("3 d ago", MugiWheelInfo.age(now - 3L * 24 * 60 * 60_000, now))
        assertEquals(null, MugiWheelInfo.age(0L, now))
    }

    @Test
    fun travelsOnlyNearTheEnds() {
        assertEquals(-1, eu.kanade.presentation.components.MugiWheelTravel.edgeDirection(5f, 100f))
        assertEquals(0, eu.kanade.presentation.components.MugiWheelTravel.edgeDirection(50f, 100f))
        assertEquals(1, eu.kanade.presentation.components.MugiWheelTravel.edgeDirection(95f, 100f))
    }

    @Test
    fun lockedDockNeverLeavesTheScreen() {
        val G = eu.kanade.presentation.components.MugiReadDockGeometry
        // a gap recorded mid-slide (negative / huge) is ignored
        assertFalse(G.plausible(-300, 2000))
        assertFalse(G.plausible(900, 2000))
        assertEquals(0, G.lockedShift(60, -300, 2000, 100))
        // a real difference moves it, bounded, and never below the screen edge
        assertEquals(20, G.lockedShift(80, 60, 2000, 100))
        assertEquals(100, G.lockedShift(400, 60, 2000, 100))
        assertEquals(-100, G.lockedShift(10, 300, 2000, 100))
    }
}
