package eu.kanade.presentation.vault

import eu.kanade.tachiyomi.ui.browse.MugiSearchScreen
import eu.kanade.tachiyomi.vault.KeepClosed.Page
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiClosedPagesTest {
    @Test
    fun `search stays open`() {
        assertEquals(Page.OPEN, MugiClosedPages.of(MugiSearchScreen(null, false)))
    }
}
