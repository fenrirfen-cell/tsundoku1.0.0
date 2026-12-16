package eu.kanade.tachiyomi.data.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MugiSourceLabelTest {
    private val names = mapOf(1L to "Weeb Central", 2L to "Comix")

    @Test
    fun autoShowsPreferredAndTheBackupActuallyUsed() {
        val plain = MugiAltSources.sourceLabel(null, 1L, 1L) { names[it] }
        assertEquals("Preferred · Weeb Central", plain.primary)
        assertNull(plain.active)
        val backup = MugiAltSources.sourceLabel(null, 1L, 2L) { names[it] }
        assertEquals("Preferred · Weeb Central", backup.primary)
        assertEquals("Last read from · Comix (backup)", backup.active)
    }

    @Test
    fun handPickedSourceIsNamed() {
        assertEquals("Reading from · Comix", MugiAltSources.sourceLabel(2L, 1L, 1L) { names[it] }.primary)
        assertEquals("Reading from · Weeb Central only", MugiAltSources.sourceLabel(1L, 1L, 2L) { names[it] }.primary)
    }
}
