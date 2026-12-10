package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.NovelBackwardRule
import eu.kanade.tachiyomi.ui.reader.viewer.text.shared.NovelBackwardRule.Seek
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NovelBackwardRuleTest {
    @Test
    fun forwardAndSmallStepsBackAreSaved() {
        assertTrue(NovelBackwardRule.accept(40, 55, 10, null, 0))
        assertTrue(NovelBackwardRule.accept(40, 32, 10, null, 0))
    }

    @Test
    fun strayZeroWithoutASeekIsStillRefused() {
        assertFalse(NovelBackwardRule.accept(73, 0, 10, null, 0))
    }

    @Test
    fun deliberateSliderJumpBackIsSaved() {
        val seek = Seek(target = 20, at = 1_000)
        assertTrue(NovelBackwardRule.accept(80, 20, 10, seek, 2_000))
        assertTrue(NovelBackwardRule.accept(80, 22, 10, seek, 2_000)) // lands a line off the target
    }

    @Test
    fun deliberateJumpToTheStartIsSaved() {
        assertTrue(NovelBackwardRule.accept(64, 0, 10, Seek(0, 5_000), 6_000))
    }

    @Test
    fun aStrayZeroDuringAJumpElsewhereIsRefused() {
        assertFalse(NovelBackwardRule.accept(80, 0, 10, Seek(40, 1_000), 1_500))
    }

    @Test
    fun anOldSeekNoLongerCounts() {
        assertFalse(NovelBackwardRule.accept(80, 20, 10, Seek(20, 0), NovelBackwardRule.WINDOW_MS + 1))
    }

    @Test
    fun unchangedIsNotSavedAgain() {
        assertFalse(NovelBackwardRule.accept(50, 50, 10, Seek(50, 0), 0))
    }
}
