package eu.kanade.presentation.manga

import eu.kanade.tachiyomi.data.library.MugiAltSources
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class MugiOpenLatestTest {
    private fun ch(id: Long, n: Double, url: String = "/c$id") = Chapter.create().copy(id = id, chapterNumber = n, url = url)

    @Test
    fun backupAheadIsTriedFirstThenThePreviousIsOffered() {
        val main40 = ch(1, 40.0)
        val alt41 = ch(2, 41.0, "mugi-alt:7:/x41")
        val (newest, before) = MugiOpenLatest.pick(listOf(main40, alt41)) { it.startsWith("mugi-alt:") }!!
        assertEquals(listOf(alt41), newest)
        assertEquals(main40, before)
    }

    @Test
    fun mainCopyOfTheNewestNumberComesFirst() {
        val alt = ch(3, 41.0, "mugi-alt:7:/x41")
        val main = ch(4, 41.0)
        val (newest, before) = MugiOpenLatest.pick(listOf(alt, main)) { it.startsWith("mugi-alt:") }!!
        assertEquals(listOf(main, alt), newest)
        assertNull(before)
    }

    @Test
    fun inProgressBackupChapterStaysOnTheBackup() {
        val keep = MugiAltSources.keepOnBackup(
            existingAlt = listOf("mugi-alt:7:/a41" to 41.0, "mugi-alt:7:/a42" to 42.0, "mugi-alt:7:/a39" to 39.0),
            inProgress = setOf("mugi-alt:7:/a41"),
            mainNums = setOf(39.0, 40.0, 41.0),
        )
        assertEquals(setOf("mugi-alt:7:/a41", "mugi-alt:7:/a42"), keep)
    }
}
