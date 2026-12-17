package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.ui.stats.mugiStatsDuration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiPrivateReadTest {
    @Test
    fun `only unsaved books read in Private Library mode become private`() {
        assertTrue(mugiShouldMakePrivate(secretView = true, favorite = false, alreadyPrivate = false))
        assertFalse(mugiShouldMakePrivate(secretView = false, favorite = false, alreadyPrivate = false))
        assertFalse(mugiShouldMakePrivate(secretView = true, favorite = true, alreadyPrivate = false))
        assertFalse(mugiShouldMakePrivate(secretView = true, favorite = false, alreadyPrivate = true))
    }

    @Test
    fun `reading time is split, never combined`() {
        assertEquals(700L, mugiStatsDuration(total = 1000L, privateDuration = 300L, secret = false))
        assertEquals(300L, mugiStatsDuration(total = 1000L, privateDuration = 300L, secret = true))
        assertEquals(0L, mugiStatsDuration(total = 100L, privateDuration = 300L, secret = false))
    }
}
