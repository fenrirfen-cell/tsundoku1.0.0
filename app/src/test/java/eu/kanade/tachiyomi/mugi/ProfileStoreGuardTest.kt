package eu.kanade.tachiyomi.mugi

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test
import java.io.File

/**
 * MugiVerse guard: every settings file opened by a fixed name must be either profile-scoped
 * (MugiProfileData.scopedName / MugiProfileStore.scopedPrefsName) or on one of the lists below.
 * A new unscoped store fails this test, so personal data can't quietly become shared again.
 */
class ProfileStoreGuardTest {
    /** Not personal: the same for every profile on the phone. */
    private val global = setOf(
        "mugi_profile_data", // which profile was open, one-time sorting state
        "fenrir_browse", // extension repository settings
        "fenrir_source_health", "fenrir_repo_health", // source/site reachability
        "mugi_plot_index", "mugi_plot_index_settings", // public AniList synopsis cache for plot search (opt-in, phone-wide)
    )

    /**
     * Still shared, owned by Claude 2 (Atlas / Smart Sort / identification), agreed to move to
     * MugiProfileData.scopedName with the same one-time sorting. Remove a name here once it's scoped.
     */
    // Claude 2 (Dec 10): all scoped; mugi_catalogs stays global on purpose (catalog host health only, no personal data)
    private val pendingClaude2 = setOf("mugi_catalogs")

    private fun sources(): File? {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(4) {
            listOf(File(dir, "app/src/main/java"), File(dir, "tsundoku/app/src/main/java"))
                .firstOrNull { File(it, "eu/kanade/tachiyomi/App.kt").exists() }?.let { return it }
            dir = dir?.parentFile
        }
        return null
    }

    @Test
    fun noNewUnscopedPersonalStores() {
        val root = sources() ?: return fail("Couldn't find the app sources from ${System.getProperty("user.dir")}")
        // a plain name followed by a comma (a name built with + the profile id is already per profile)
        val literal = Regex("""getSharedPreferences\(\s*"([A-Za-z0-9_]+)"\s*,""")
        val found = root.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            literal.findAll(f.readText()).map { it.groupValues[1] to f.name }
        }.toList()
        assertTrue(found.isNotEmpty(), "the scan found nothing; it isn't looking at the right files")
        val bad = found.filter { (name, _) -> name !in global && name !in pendingClaude2 }
        assertTrue(bad.isEmpty(), "Unscoped settings files (use MugiProfileData.scopedName): $bad")
    }

    @Test
    fun theOwnersDefaultSettingsFileIsNotReadDirectly() {
        val root = sources() ?: return fail("sources not found")
        val allowed = setOf("MugiProfileData.kt")
        val bad = root.walkTopDown().filter { it.extension == "kt" && it.name !in allowed }
            .filter { it.readText().contains("getDefaultSharedPreferences(") }
            .map { it.name }.toList()
        assertTrue(bad.isEmpty(), "getDefaultSharedPreferences is always the owner's file; use MugiProfileData.defaultPrefs: $bad")
    }
}
