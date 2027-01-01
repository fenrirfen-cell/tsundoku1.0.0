package eu.kanade.presentation.vault

import eu.kanade.tachiyomi.ui.browse.MugiSearchScreen
import eu.kanade.tachiyomi.ui.deeplink.MugiFindWorkScreen
import eu.kanade.tachiyomi.ui.more.NewUpdateScreen
import eu.kanade.tachiyomi.vault.KeepClosed.Page
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiClosedPagesTest {
    @Test
    fun `search and the page of a new version stay open`() {
        assertEquals(Page.OPEN, MugiClosedPages.of(MugiSearchScreen(null, false)))
        // it says that a book isn't in your Library
        assertEquals(Page.ABOUT_YOU, MugiClosedPages.of(MugiFindWorkScreen("Paper Fox", null, null)))
        assertEquals(Page.OPEN, MugiClosedPages.of(NewUpdateScreen("1", "", "", "")))
    }
}
