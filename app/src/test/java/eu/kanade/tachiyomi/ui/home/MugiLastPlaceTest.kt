package eu.kanade.tachiyomi.ui.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiLastPlaceTest {
    @Test
    fun `it opens where you were`() {
        for (p in listOf("home", "manga", "novels", "updates", "history", "settings")) assertEquals(p, MugiLastPlace.page(p, kids = false, one = false))
    }

    @Test
    fun `a page that can't be shown gives the Library`() {
        assertEquals("novels", MugiLastPlace.page(null, kids = false, one = false))
        assertEquals("novels", MugiLastPlace.page("home", kids = true, one = false))
        assertEquals("novels", MugiLastPlace.page("manga", kids = false, one = true))
    }
}
