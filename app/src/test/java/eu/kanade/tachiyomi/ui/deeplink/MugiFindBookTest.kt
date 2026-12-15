package eu.kanade.tachiyomi.ui.deeplink

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** PDF p.10: only a title equal to one of the work's names counts as a confident match. */
class MugiFindBookTest {
    @Test
    fun confidentOnlyOnTheSameName() {
        val names = listOf("Silver Horizon: Beyond", "Gin no Chiheisen")
        assertTrue(MugiFindBook.confident("Silver Horizon - Beyond", names))
        assertTrue(MugiFindBook.confident("gin no chiheisen", names))
        assertFalse(MugiFindBook.confident("Silver Horizon", names))
        assertFalse(MugiFindBook.confident("", listOf("")))
    }
}
