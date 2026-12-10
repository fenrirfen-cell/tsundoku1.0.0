package eu.kanade.presentation.more

import eu.kanade.presentation.more.MugiCompanion.Data
import eu.kanade.presentation.more.MugiCompanionBackfill.Ref
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Companion for books already being read (owner: 84 chapters read, Companion showed nothing). */
class MugiCompanionBackfillTest {

    private fun ref(n: Int, read: Boolean, last: Long = 0, offline: Boolean = true) = Ref(n.toLong(), n.toFloat(), "Chapter $n", read, last, offline)

    @Test
    fun onlyChaptersMarkedReadAreProcessed_gapsStayUnread() {
        // read 1-3 and 5; 4 never read (a gap); 6 started at 40%; 7 unread
        val p = MugiCompanionBackfill.plan(
            listOf(ref(7, false), ref(1, true), ref(2, true), ref(3, true), ref(4, false), ref(5, true), ref(6, false, last = 40)),
            processed = emptyMap(),
        )
        assertEquals(listOf(1L, 2L, 3L, 5L, 6L), p.offline.map { it.chapterId }) // story order; 4 and 7 never
        assertEquals(1f, p.offline.first().fraction)
        assertEquals(0.35f, p.offline.last().fraction, 0.0001f) // the read part only, a little held back
        assertEquals(2, p.notRead)
    }

    @Test
    fun alreadyProcessedChaptersAreSkipped_offlineFirst() {
        val p = MugiCompanionBackfill.plan(
            listOf(ref(1, true), ref(2, true, offline = false), ref(3, true), ref(4, false, last = 50)),
            processed = mapOf(1L to 1f, 4L to 0.45f, 3L to 0.5f),
        )
        assertEquals(listOf(3L), p.offline.map { it.chapterId }) // 3 was only half done
        assertEquals(listOf(2L), p.online.map { it.chapterId }) // needs the source (only on request)
        assertEquals(2, p.alreadyDone)
    }

    @Test
    fun outOfOrderProcessingKeepsTheEarliestFirstMeeting() {
        var d = Data(enabled = true)
        val line = "Kael Ardyn walked into Ember City. Kael Ardyn smiled."
        d = MugiCompanion.addParagraph(d, 10L, 10f, 0, line)
        d = MugiCompanion.addParagraph(d, 2L, 2f, 0, line)
        val n = d.names["Kael Ardyn"]!!
        assertEquals(2f, n.firstChapter)
        assertEquals(2L, n.firstChapterId)
        assertEquals(10f, n.lastChapter)
        assertTrue(n.count >= 2)
    }
}
