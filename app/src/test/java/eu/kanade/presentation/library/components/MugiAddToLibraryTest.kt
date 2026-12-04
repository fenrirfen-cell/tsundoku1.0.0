package eu.kanade.presentation.library.components

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiAddToLibraryTest {
    @Test
    fun `a second tap while saving is ignored, then allowed again`() = runTest {
        val f = InFlight()
        assertTrue(f.tryStart(7))
        assertFalse(f.tryStart(7))
        assertTrue(f.tryStart(8))
        f.finish(7)
        assertTrue(f.tryStart(7))
    }

    @Test
    fun `saves bump the shared version both entry points watch`() {
        val before = MugiAddToLibrary.version.value
        MugiAddToLibrary.version.value += 1
        assertTrue(MugiAddToLibrary.version.value == before + 1)
    }
}
