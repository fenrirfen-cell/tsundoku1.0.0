package eu.kanade.tachiyomi.mugi

import eu.kanade.tachiyomi.data.library.MugiAltSources
import mihon.domain.migration.MigrationAlignment.Ch
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Claude 2 (Dec 10): the four Library edge cases left open in LIBRARY_RELIABILITY.md. */
class ReliabilityEdgeCasesTest {

    @Test
    fun onlyTheOwnerFreesARemovedProfilesData() {
        val retired = setOf("gone1")
        assertTrue(MugiRetainedData.mayFree("gone1", "owner", retired, setOf("owner", "b")))
        assertFalse(MugiRetainedData.mayFree("gone1", "b", retired, setOf("owner", "b"))) // not from another profile
        assertFalse(MugiRetainedData.mayFree("b", "owner", retired, setOf("owner", "b"))) // an existing profile
        assertFalse(MugiRetainedData.mayFree("gone1", "owner", retired, setOf("owner", "gone1"))) // id back in use
        assertFalse(MugiRetainedData.mayFree("owner", "owner", retired + "owner", setOf()))
    }

    @Test
    fun duplicateMergeCarriesOnlyAlignedChapters() {
        // kept copy: chapters 1-5 (1-2 read); duplicate: chapters 1-3 read and an extra "chapter 4.5" read
        val keep = (1..5).map { Ch(id = 100L + it, number = it.toDouble(), name = "Chapter $it", read = it <= 2) }
        val other = (1..3).map { Ch(id = 200L + it, number = it.toDouble(), name = "Chapter $it", read = true) } +
            Ch(id = 299, number = 4.5, name = "Chapter 4.5", read = true)
        val plan = MugiAltSources.mergePlan(keep, other, novel = false)
        // only chapter 3 is newly read; nothing up to "4.5" is assumed, chapters 4-5 stay unread, nothing unmarked
        assertEquals(listOf(103L), plan.filter { it.read == true }.map { it.id })
        assertTrue(plan.none { it.read == false })
    }

    @Test
    fun aRenumberedDuplicateNeverMarksBeyondWhatLinesUp() {
        // whatever the alignment decides for a renumbered copy, nothing it can't line up is marked and nothing is unmarked
        val keep = (1..4).map { Ch(id = 10L + it, number = it.toDouble(), name = "Chapter $it - T$it", read = it == 1) }
        val other = (1..4).map { Ch(id = 20L + it, number = it + 100.0, name = "Chapter ${it + 100} - T$it", read = it <= 2) }
        val plan = MugiAltSources.mergePlan(keep, other, novel = false)
        assertTrue(plan.none { it.read == false })
        assertTrue(plan.filter { it.read == true }.all { it.id == 12L }) // only the counterpart of a read chapter
    }
}
