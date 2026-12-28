package eu.kanade.presentation.manga

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Novel previews (owner, Dec 27: they stopped working after one slow or cancelled load). */
class FenrirNovelSnippetsTest {
    @Test
    fun aFailedChapterIsTriedAgain() {
        assertEquals(true, FenrirNovelSnippets.mayRetry(null, 0))
        assertEquals(false, FenrirNovelSnippets.mayRetry(1_000, 31_000))
        assertEquals(true, FenrirNovelSnippets.mayRetry(1_000, 61_001))
    }

    @Test
    fun paragraphsStayAndTheTitleIsDropped() {
        val s = FenrirNovelSnippets.snipOf("<h1>Chapter 1: Rain</h1><p>It rained.</p><p>It&#8217;s cold &mdash; still.</p>", "Chapter 1: Rain")!!
        assertEquals("It rained.\n\nIt\u2019s cold \u2014 still.", s.text)
        assertEquals(6, s.words)
    }

    @Test
    fun longTextIsCutBetweenWords() {
        val s = FenrirNovelSnippets.snipOf("word ".repeat(1000), "x")!!
        assertEquals(true, s.text.endsWith("word…"))
        assertEquals(1000, s.words)
    }

    @Test
    fun emptyChapterIsNoPreview() = assertNull(FenrirNovelSnippets.snipOf("<p> </p>", "x"))
}
