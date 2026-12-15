package eu.kanade.presentation.manga

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

/** Book-page handoff: the recap stops at the last completed chapter. */
class MugiBookStoryTest {
    private fun ch(n: Double, read: Boolean) = Chapter.create().copy(chapterNumber = n, read = read)

    @Test
    fun cutoffIsTheLastCompletedChapter() {
        assertEquals(86.0, MugiBookStory.recapCutoff(listOf(ch(85.0, true), ch(86.0, true), ch(87.0, false))))
        assertNull(MugiBookStory.recapCutoff(listOf(ch(1.0, false))))
        assertEquals("86", MugiBookStory.label(86.0))
    }
}
