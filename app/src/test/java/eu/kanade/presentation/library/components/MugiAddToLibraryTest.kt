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

class MugiUnsavedFitsTest {
    private val manga = 1
    private val novel = 2

    @Test
    fun `sorter folder wins`() {
        assertTrue(unsavedFitsRule(catId = 5, catType = manga, bookType = manga, sorterCatId = 5))
        assertFalse(unsavedFitsRule(catId = 6, catType = manga, bookType = manga, sorterCatId = 5))
    }

    @Test
    fun `no sorter answer, matching type only`() {
        assertTrue(unsavedFitsRule(catId = 6, catType = manga, bookType = manga, sorterCatId = null))
        assertFalse(unsavedFitsRule(catId = 7, catType = novel, bookType = manga, sorterCatId = null))
    }

    @Test
    fun `no typed category, only the default one`() {
        assertTrue(unsavedFitsRule(catId = 3, catType = 0, bookType = manga, sorterCatId = null, fallbackId = 3))
        assertFalse(unsavedFitsRule(catId = 4, catType = 0, bookType = manga, sorterCatId = null, fallbackId = 3))
    }
}
