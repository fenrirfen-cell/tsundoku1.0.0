package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiRereadLogTest {
    private var t = 0L
    private fun session() = MugiRereadLog.Session { t }

    @Test
    fun aReadChapterReadThroughAgainCountsOnce() {
        val s = session()
        var hits = 0
        for (i in 0 until 20) { t += 2_000; if (s.onPage(1, alreadyRead = true, pageIndex = i, pageCount = 20)) hits++ }
        // going back and forth at the end adds nothing
        t += 2_000; if (s.onPage(1, true, 18, 20)) hits++
        t += 2_000; if (s.onPage(1, true, 19, 20)) hits++
        assertEquals(1, hits)
    }

    @Test
    fun firstReadIsNotAReread() {
        val s = session()
        val hits = (0 until 20).count { t += 2_000; s.onPage(2, alreadyRead = false, pageIndex = it, pageCount = 20) }
        assertEquals(0, hits)
    }

    @Test
    fun jumpingToTheEndOrRestoringIsNotAReread() {
        val s = session()
        t += 60_000
        assertFalse(s.onPage(3, true, 19, 20)) // restored at the last page
        val s2 = session()
        assertFalse((0 until 20 step 5).any { t += 30_000; s2.onPage(4, true, it, 20) } || s2.onPage(4, true, 19, 20)) // skimmed
    }

    @Test
    fun tooFastIsNotAReread() {
        val s = session()
        assertFalse((0 until 40).any { t += 100; s.onPage(5, true, it, 40) })
    }

    @Test
    fun novels() {
        val s = session()
        assertFalse(s.onNovelProgress(6, true, 2))
        t += 30_000; assertFalse(s.onNovelProgress(6, true, 50))
        t += 40_000; assertTrue(s.onNovelProgress(6, true, 97))
        assertFalse(s.onNovelProgress(6, true, 100))
        val s2 = session()
        t += 120_000; assertFalse(s2.onNovelProgress(7, true, 90)) // opened near the end
        t += 120_000; assertFalse(s2.onNovelProgress(7, true, 100))
    }
}
