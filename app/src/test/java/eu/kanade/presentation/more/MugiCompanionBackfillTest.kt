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

    // ---- format from the real pages (owner, Dec 11: a 119-chapter novel was treated as image chapters → 0 processed)

    @Test
    fun aNovelIsTextEvenWhenItsSourceIsNotLoadedOrUndeclared() {
        // the book's own flag counts on its own (source not loaded yet → null; plugin not declaring novel → false)
        assertTrue(MugiCompanionBackfill.startsAsText(bookIsNovel = true, sourceIsNovel = null, localNovel = false))
        assertTrue(MugiCompanionBackfill.startsAsText(bookIsNovel = true, sourceIsNovel = false, localNovel = false))
        assertTrue(MugiCompanionBackfill.startsAsText(bookIsNovel = false, sourceIsNovel = true, localNovel = false))
        assertTrue(MugiCompanionBackfill.startsAsText(bookIsNovel = false, sourceIsNovel = null, localNovel = true))
        assertEquals(false, MugiCompanionBackfill.startsAsText(bookIsNovel = false, sourceIsNovel = null, localNovel = false))
    }

    @Test
    fun chapterContentComesFromItsPages_notFromTheCategory() {
        val c = MugiCompanionBackfill
        // HTML text pages (downloaded novel) → text, even if the book is filed as a comic
        assertEquals(MugiCompanionBackfill.Content.TEXT, c.contentOf(listOf("<p>Kael walked in.</p>"), imagePages = 0))
        assertEquals(MugiCompanionBackfill.Content.TEXT, c.contentOf(listOf(null, "Plain text"), imagePages = 1))
        // markup or whitespace alone isn't text: image pages decide
        assertEquals(MugiCompanionBackfill.Content.IMAGES, c.contentOf(listOf("<img src=\"1.jpg\"/>", " "), imagePages = 12))
        assertEquals(MugiCompanionBackfill.Content.IMAGES, c.contentOf(emptyList(), imagePages = 3))
        assertEquals(MugiCompanionBackfill.Content.EMPTY, c.contentOf(listOf("", null), imagePages = 0))
    }

    @Test
    fun formatsMergeToMixed() {
        val c = MugiCompanionBackfill
        assertEquals(MugiCompanionBackfill.Format.TEXT, c.mergeFormat(null, MugiCompanionBackfill.Format.TEXT))
        assertEquals(MugiCompanionBackfill.Format.TEXT, c.mergeFormat(MugiCompanionBackfill.Format.TEXT, MugiCompanionBackfill.Format.TEXT))
        assertEquals(MugiCompanionBackfill.Format.MIXED, c.mergeFormat(MugiCompanionBackfill.Format.TEXT, MugiCompanionBackfill.Format.IMAGES))
    }

    @Test
    fun aNovelPositionIsUsedForTheReadPart_imageChaptersOnlyWhenMarkedRead() {
        // 119 read chapters of a novel: all planned, none "not read"
        val p = MugiCompanionBackfill.plan((1..119).map { ref(it, true, offline = false) }, emptyMap())
        assertEquals(119, p.online.size)
        assertEquals(0, p.offline.size)
        assertEquals(0, p.notRead)
    }
}
