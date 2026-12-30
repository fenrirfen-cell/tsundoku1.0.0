package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.data.backup.MugiBackupData
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MugiDroppedTest {
    private val dropped = MugiDropped.Mark(broke = false, at = 1L)
    private val resting = MugiDropped.Mark(broke = true, at = 1L)
    private fun word(m: MugiDropped.Mark?, total: Long, read: Long, ended: Boolean = false, new: Boolean = false) = MugiCoverMarks.decide(m, total, read, ended, new)

    @Test fun `one mark, the most telling one`() {
        word(dropped, 10, 10, ended = true) shouldBe "Dropped"
        word(resting, 10, 10, ended = true) shouldBe "Finished"
        word(resting, 10, 3) shouldBe "On a break"
        word(null, 10, 7, new = true) shouldBe "3 new"
        word(null, 10, 10) shouldBe "Caught up"
        word(null, 10, 3) shouldBe "Reading"
        word(null, 100, 3, new = true) shouldBe "Reading"
        word(null, 10, 0) shouldBe "Not started"
        word(null, 0, 0) shouldBe "Not started"
    }

    @Test fun `in a source a book you haven't started is just yours`() {
        MugiCoverMarks.outside("Not started") shouldBe "In Library"
        MugiCoverMarks.outside("Reading") shouldBe "Reading"
        MugiCoverMarks.outside("3 new") shouldBe "3 new"
    }

    @Test fun `the same book in another source, the copy you read speaks`() {
        MugiCoverMarks.byName(listOf(Triple("m|solo", 0L, "In Library"), Triple("m|solo", 12L, "Caught up"), Triple("n|solo", 3L, "Finished"))) shouldBe
            mapOf("m|solo" to "Caught up", "n|solo" to "Finished")
    }

    @Test fun `your Home is in the backup, your reasons travel with the book`() {
        ("mugi_home" in MugiBackupData.SETTINGS_STORES) shouldBe true
        MugiBackupData.SETTINGS_STORES.any { "dropped" in it } shouldBe false
    }
}
