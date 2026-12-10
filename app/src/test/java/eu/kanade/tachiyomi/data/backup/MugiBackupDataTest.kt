package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MugiBackupDataTest {
    @Test
    fun secretsNeverGoIntoAnOrdinaryBackup() {
        val out = MugiBackupData.toBackup(
            mapOf(
                "reader_font" to "serif",
                "show_badges" to true,
                "app_pin_hash" to "x",
                "debrid_token" to "x",
                "owner_recovery" to "x",
                "friends_credential" to "x",
                "tags" to setOf("a", "b"),
            ),
        ).associateBy { it.key }
        assertEquals(setOf("reader_font", "show_badges", "tags"), out.keys)
        assertEquals(BooleanPreferenceValue(true), out["show_badges"]!!.value)
        assertTrue(out["tags"]!!.value is StringSetPreferenceValue)
    }

    @Test
    fun privateLibraryStoresAreNotOnTheAllowList() {
        assertTrue(MugiBackupData.SETTINGS_STORES.none { it.contains("mugi_vault") || it.contains("profile") })
    }
}
