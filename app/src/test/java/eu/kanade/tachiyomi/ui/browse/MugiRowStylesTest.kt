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
        (MugiRowStyles.Sets.map { it.second } + MugiRowStyles.Pick(MugiStyle.BOOKS)).forEach { assertEquals(it, MugiRowStyles.read(MugiRowStyles.write(it))) }
        assertEquals(MugiRowStyles.Pick(MugiStyle.CARDS), MugiRowStyles.read(null))
        assertEquals(MugiRowStyles.Pick(MugiStyle.CARDS), MugiRowStyles.read("GLOW"))
    }

    @Test
    fun `looks saved before became Covers`() {
        assertEquals(MugiRowStyles.Pick(MugiStyle.BOXES), MugiRowStyles.read("BANDS+BOXES"))
        assertEquals(MugiRowStyles.Pick(MugiStyle.DEPTH, MugiStyle.BOXES), MugiRowStyles.read("DEPTH+OPEN"))
        assertTrue(MugiRowStyles.All.all { it == it.real } && MugiRowStyles.All.size == 11)
    }

    @Test
    fun `a standing book shows its cover its spine and its pages inside its picture`() {
        val b = eu.kanade.presentation.browse.MugiBookShape(300f)
        (b.cover + b.spine + b.pages).toList().chunked(2).forEach { (x, y) -> assertTrue(x >= -1f && x <= 301f && y >= -1f && y <= b.tall + 1f, "$x $y") }
        assertEquals(b.spine[2], b.cover[0], 0.01f)
        // the far side is shorter
        assertTrue(b.cover[5] - b.cover[3] < b.cover[7] - b.cover[1])
    }

    @Test
    fun `a book under another name is the same book`() {
        val plan = eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan
        plan.know(listOf("Moon Harbor Nine", "Tsuki no Minato", "MHN"))
        assertEquals(plan.known("moon harbor nine"), plan.known("Tsuki no Minato"))
        assertTrue(plan.known("Another Harbor") != plan.known("Tsuki no Minato"))
    }
}
