package eu.kanade.tachiyomi.mugi

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiProfileJobsTest {
    @Test
    fun stampedWorkRunsOnlyInItsOwnProfile() {
        assertTrue(MugiProfileJobs.belongs("mira", "mira"))
        assertFalse(MugiProfileJobs.belongs("mira", "owner"))
        assertTrue(MugiProfileJobs.belongs(null, "owner")) // periodic work: whichever profile is open
    }

    @Test
    fun setAsideDataNeverMovesFromSecretToPublic() {
        // book 5 exists in Owner and Mira; it's in Mira's Secret Library
        assertEquals(listOf("mira"), MugiProfileData.allowedTargets(listOf("owner", "mira"), setOf("mira")))
        assertEquals(listOf("owner", "mira"), MugiProfileData.allowedTargets(listOf("owner", "mira"), emptySet()))
        assertEquals(emptyList<String>(), MugiProfileData.allowedTargets(emptyList(), emptySet()))
    }

    @Test
    fun setAsideItemsNameTheirBook() {
        assertEquals(5L, MugiProfileData.bookIdOf("fenrir_page_bookmarks:m_5"))
        assertEquals(7L, MugiProfileData.bookIdOf("fenrir_spots:last_7"))
        assertEquals(9L, MugiProfileData.bookIdOf("alt:9:1234"))
        assertEquals(null, MugiProfileData.bookIdOf("migration_job_state:active_current_ids"))
    }
}

class ProfileIdReuseTest {
    @Test
    fun aRemovedProfilesIdIsNeverGivenToANewProfile() {
        val taken = setOf("abc", "removed1")
        org.junit.jupiter.api.Assertions.assertFalse(MugiProfileStore.idIsFree("removed1", taken))
        org.junit.jupiter.api.Assertions.assertFalse(MugiProfileStore.idIsFree(MugiProfileStore.OWNER_ID, emptySet()))
        org.junit.jupiter.api.Assertions.assertTrue(MugiProfileStore.idIsFree("fresh2", taken))
    }
}
