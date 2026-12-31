package eu.kanade.tachiyomi.ui.browse

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiHeadTest {
    @Test
    fun `names under circles are short and never the same`() {
        assertEquals(listOf("AniList", "Weeb", "Comix", "XOXO"), mugiShortNames(listOf("AniList", "Weeb Central", "Comix", "XOXO Comics")))
        assertEquals(listOf("Archive", "Fire", "Royal"), mugiShortNames(listOf("Novel Archive", "Novel Fire", "Royal Road Hub")))
        assertEquals(listOf("The Great Library", "Webnovelpub"), mugiShortNames(listOf("The Great Library", "Webnovelpub")))
    }

    @Test
    fun `switching sides comes back to the plugin of that side`() {
        assertEquals(null, MugiHeads.turn(toNovels = true, open = 5L, aniList = 1L))
        assertEquals(5L, MugiHeads.turn(toNovels = false, open = 9L, aniList = 1L))
        assertEquals(9L, MugiHeads.turn(toNovels = true, open = 5L, aniList = 1L))
        // AniList is on both sides
        assertEquals(1L, MugiHeads.turn(toNovels = false, open = 1L, aniList = 1L))
        assertEquals(null, MugiHeads.turn(toNovels = true, open = null, aniList = 1L))
    }

    @Test
    fun `nobody picked one yet is Glass`() {
        assertEquals(MugiHeadLook.GLASS, MugiHeads.read(null))
        assertEquals(MugiHeadLook.ROUND, MugiHeads.read("ROUND"))
    }
}
