package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiRereadLogTest {
    private var t = 0L
    private fun session() = MugiRereadLog.Session { t }
    private fun read(s: MugiRereadLog.Session, ch: Long, pages: Int, msPerPage: Long, already: Boolean = true): Int =
        (0 until pages).count { i -> val r = s.onPage(ch, already, i, pages); t += msPerPage; r }

    @Test
    fun aReadChapterReadThroughAgainCountsOnce() {
        val s = session()
        var hits = read(s, 1, 20, 2_000)
        // going back and forth at the end adds nothing
        if (s.onPage(1, true, 18, 20)) hits++
        t += 2_000
        if (s.onPage(1, true, 19, 20)) hits++
        assertEquals(1, hits)
    }

    @Test
    fun fastReaderOfALongWebtoonChapterCounts() {
        // 120 short strips at 400 ms each: 48 s, every strip looked at
        assertEquals(1, read(session(), 2, 120, 400))
    }

    @Test
    fun fastReaderOfAShortChapterCounts() {
        // 12 pages at 1 s
        assertEquals(1, read(session(), 3, 12, 1_000))
    }

    @Test
    fun firstReadIsNotAReread() {
        assertEquals(0, read(session(), 4, 20, 2_000, already = false))
    }

    @Test
    fun scrubbingJumpingAndRestoringAreNotRereads() {
        assertEquals(0, read(session(), 5, 120, 30)) // slider scrub: 30 ms per page
        val s = session()
        t += 60_000
        assertFalse(s.onPage(6, true, 19, 20)) // restored at the last page
        val s2 = session()
        for (i in 0 until 20 step 5) { s2.onPage(7, true, i, 20); t += 30_000 }
        assertFalse(s2.onPage(7, true, 19, 20)) // skimmed a quarter of the pages
    }

    @Test
    fun tooQuickOverallIsNotAReread() {
        assertEquals(0, read(session(), 8, 12, 300)) // 12 pages in 3.6 s
    }

    @Test
    fun novels() {
        val s = session()
        var hit = false
        for (p in listOf(2, 12, 25, 38, 51, 64, 77, 88, 97)) { t += 8_000; hit = s.onNovelProgress(9, true, p) || hit }
        assertTrue(hit)
        assertFalse(s.onNovelProgress(9, true, 100)) // only once
        val fling = session()
        t += 40_000; fling.onNovelProgress(10, true, 3)
        t += 40_000; assertFalse(fling.onNovelProgress(10, true, 100)) // flung to the end
        val nearEnd = session()
        t += 120_000; nearEnd.onNovelProgress(11, true, 90)
        t += 120_000; assertFalse(nearEnd.onNovelProgress(11, true, 100)) // opened near the end
    }
}
