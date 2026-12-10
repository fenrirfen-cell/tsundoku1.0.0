package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.MugiProfilesBackup.Part
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MugiProfilesBackupTest {
    private val parts = listOf(
        Part("owner", "Ana", "#C08040", "OWNER", 10, "profile-owner.tachibk"),
        Part("a1b2", "Mira", "#4060C0", "ADULT", 20, "profile-a1b2.tachibk", hadPin = true),
        Part("k9", "Tomo\tKid", "#40C080", "KIDS", 30, null),
    )

    @Test
    fun manifestRoundTripsAndHoldsNoSecrets() {
        val text = MugiProfilesBackup.encodeManifest(parts)
        val back = MugiProfilesBackup.decodeManifest(text)
        assertEquals(3, back.size)
        assertEquals("Tomo Kid", back[2].name)
        assertNull(back[2].entry)
        listOf("pin", "salt", "hash", "recovery", "token").forEach { assertFalse(text.lowercase().contains(it)) }
    }

    @Test
    fun partsGoToTheRightProfiles() {
        val local = listOf("owner" to "Ana", "zz" to "mira")
        val map = MugiProfilesBackup.mapTo(parts, local)
        assertEquals("owner", map["owner"])
        assertEquals("zz", map["a1b2"]) // same name on this phone
        assertNull(map["k9"]) // not here: a new profile is created for it
    }

    @Test
    fun theSameIdWinsOverTheSameName() {
        val map = MugiProfilesBackup.mapTo(parts, listOf("owner" to "Ana", "a1b2" to "Somebody", "zz" to "Mira"))
        assertEquals("a1b2", map["a1b2"])
    }

    @Test
    fun aPinProtectedProfileIsNotRestoredIntoAProfileWithoutAPin() {
        val back = MugiProfilesBackup.decodeManifest(MugiProfilesBackup.encodeManifest(parts))
        assertEquals(true, back[1].hadPin)
        assertEquals(true, MugiProfilesBackup.mustWaitForPin(hadPin = true, hasPinHere = false))
        assertEquals(false, MugiProfilesBackup.mustWaitForPin(hadPin = true, hasPinHere = true))
        assertEquals(false, MugiProfilesBackup.mustWaitForPin(hadPin = false, hasPinHere = false))
    }

    @Test
    fun outdatedAndMissingPartsAreRecognised() {
        val now = 100L * 24 * 3_600_000
        assertEquals(MugiProfilesBackup.Freshness.MISSING, MugiProfilesBackup.freshness(0, false, now))
        assertEquals(MugiProfilesBackup.Freshness.OUTDATED, MugiProfilesBackup.freshness(now - 8L * 24 * 3_600_000, true, now))
        assertEquals(MugiProfilesBackup.Freshness.FRESH, MugiProfilesBackup.freshness(now - 3_600_000, true, now))
    }
}
