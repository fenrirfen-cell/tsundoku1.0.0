package eu.kanade.presentation.more

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class VolumeRecapRulesTest {
    private fun read(upTo: Int, total: Int = 30) = (1..total).associateWith { it <= upTo }

    @Test
    fun onlyWholeVolumesThatAreRead() {
        val dango = mapOf(1 to 8, 2 to 17, 3 to 26)
        assertEquals(listOf(1, 2), VolumeRecapRules.finishedVolumes(read(20), dango, emptyMap()))
        assertEquals(listOf(1), VolumeRecapRules.finishedVolumes(read(16), dango, emptyMap()))
    }

    @Test
    fun aSkippedChapterHidesTheVolume() {
        val ch = read(20).toMutableMap().apply { this[5] = false }
        assertEquals(listOf(2), VolumeRecapRules.finishedVolumes(ch, mapOf(1 to 8, 2 to 17), emptyMap()))
    }

    @Test
    fun missingChapterNumbersHideTheVolume() {
        val ch = read(20).filterKeys { it != 12 }
        assertEquals(listOf(1), VolumeRecapRules.finishedVolumes(ch, mapOf(1 to 8, 2 to 17), emptyMap()))
    }

    @Test
    fun sourcesMustAgree() {
        // Wikipedia says volume 2 ends at 18, Dango at 17: hidden; volume 3's start is then unknown too
        assertEquals(listOf(1), VolumeRecapRules.finishedVolumes(read(30), mapOf(1 to 8, 2 to 17, 3 to 26), mapOf(2 to 9..18)))
        // Wikipedia alone is never enough
        assertEquals(emptyList<Int>(), VolumeRecapRules.finishedVolumes(read(30), emptyMap(), mapOf(4 to 20..24)))
        // agreeing ranges are fine
        assertEquals(listOf(1, 2), VolumeRecapRules.finishedVolumes(read(30), mapOf(1 to 8, 2 to 17), mapOf(1 to 1..8, 2 to 9..17)))
    }
}
