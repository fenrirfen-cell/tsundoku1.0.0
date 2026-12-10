package eu.kanade.tachiyomi.data.download

import eu.kanade.tachiyomi.data.download.MugiDownloadAttribution.Fate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiDownloadAttributionTest {
    private val claims = mapOf(
        "owner" to setOf("Lanterns (EN)/The Lantern Keeper", "Lanterns (EN)/Salt Roads"),
        "mira" to setOf("Lanterns (EN)/Harbor of Glass", "Lanterns (EN)/Salt Roads"),
        "tomo" to setOf("Lanterns (EN)/Harbor of Glass"),
    )

    @Test
    fun theOwnersOwnFoldersStay() {
        assertEquals(Fate.Stay, MugiDownloadAttribution.fate("Lanterns (EN)/The Lantern Keeper", claims))
        assertEquals(Fate.Stay, MugiDownloadAttribution.fate("Lanterns (EN)/Salt Roads", claims))
    }

    @Test
    fun aFolderOnlyAnotherProfileHasMovesThere() {
        assertEquals(Fate.MoveTo("mira"), MugiDownloadAttribution.fate("Lanterns (EN)/Harbor of Glass", claims - "tomo"))
    }

    @Test
    fun twoOtherProfilesMeansItStaysAndIsListed() {
        assertEquals(Fate.Shared, MugiDownloadAttribution.fate("Lanterns (EN)/Harbor of Glass", claims))
    }

    @Test
    fun foldersNobodyHasAreLeftAlone() {
        assertEquals(Fate.Stay, MugiDownloadAttribution.fate("Lanterns (EN)/Unknown", claims))
    }
}
