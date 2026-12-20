package eu.kanade.tachiyomi.util.chapter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class MugiChapterVersionsTest {
    private fun ch(id: Long, n: Double, group: String, read: Boolean = false, date: Long = 0) =
        Chapter.create().copy(id = id, chapterNumber = n, scanlator = group, read = read, dateUpload = date, name = "Ch $n")

    @Test
    fun oneRowPerChapterAndTheGroupYouReadWins() {
        val list = listOf(
            ch(1, 3.0, "A"), ch(2, 3.0, "B"),
            ch(3, 2.0, "A"), ch(4, 2.0, "B", read = true),
            ch(5, 1.0, "B", read = true),
        )
        val g = MugiChapterVersions.collapse(list)
        assertEquals(listOf(3.0, 2.0, 1.0), g.map { it.shown.chapterNumber })
        assertEquals("B", g[0].shown.scanlator) // B is the group being read
        assertEquals(1, g[0].others.size)
    }

    @Test
    fun aReadVersionMakesTheChapterRead() {
        val g = MugiChapterVersions.collapse(listOf(ch(1, 5.0, "A", date = 9), ch(2, 5.0, "B", read = true)), pinnedScanlator = "A")
        assertEquals("A", g.single().shown.scanlator)
        assertTrue(g.single().shown.read)
    }

    @Test
    fun noDuplicatesMeansNothingChanges() {
        val list = listOf(ch(1, 2.0, "A"), ch(2, 1.0, "A"), ch(3, -1.0, "A"))
        assertEquals(list, MugiChapterVersions.collapse(list).map { it.shown })
    }

    @Test
    fun halfChapterDetection() {
        assertTrue(MugiChapterVersions.looksIncomplete(12, listOf(40)))
        assertFalse(MugiChapterVersions.looksIncomplete(38, listOf(40)))
        assertFalse(MugiChapterVersions.looksIncomplete(3, listOf(6)))
    }
}
