package eu.kanade.tachiyomi.ui.browse

import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowStyles
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiRowStylesTest {
    @Test
    fun `two looks take turns and one is for every row`() {
        val two = MugiRowStyles.Pick(MugiStyle.POSTERS, MugiStyle.TILES)
        assertEquals(listOf(MugiStyle.POSTERS, MugiStyle.TILES, MugiStyle.POSTERS), (0..2).map { two.at(it) })
        assertEquals(MugiStyle.POSTERS, two.at(-1))
        assertEquals(listOf(MugiStyle.ARCHES, MugiStyle.ARCHES), (0..1).map { MugiRowStyles.Pick(MugiStyle.ARCHES).at(it) })
    }

    @Test
    fun `what you picked is read back and nothing picked is Cards`() {
        (MugiRowStyles.Pairs + MugiRowStyles.Pick(MugiStyle.BOOKS)).forEach { assertEquals(it, MugiRowStyles.read(MugiRowStyles.write(it))) }
        assertEquals(MugiRowStyles.Pick(MugiStyle.CARDS), MugiRowStyles.read(null))
        assertEquals(MugiRowStyles.Pick(MugiStyle.CARDS), MugiRowStyles.read("GLOW"))
    }

    @Test
    fun `a pair is two different looks and is there once`() {
        assertTrue(MugiRowStyles.Pairs.all { it.second != null && it.second != it.first })
        assertEquals(MugiRowStyles.Pairs.size, MugiRowStyles.Pairs.distinct().size)
    }
}
