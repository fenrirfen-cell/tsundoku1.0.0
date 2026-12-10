package eu.kanade.tachiyomi.mugi

import android.app.Application
import android.content.Context
import androidx.work.Data
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: background work that names books, chapters, files or choices of one profile is stamped
 * with that profile when it's queued. If the app has switched profile by the time it runs (or after a
 * restart), the work waits (retry) instead of touching the other profile's library. Work without a
 * stamp (periodic updates, automatic backups) always works on whichever profile is open.
 */
object MugiProfileJobs {
    const val KEY = "mugi_profile"

    private fun active(): String = runCatching { MugiProfileStore.activeId(Injekt.get<Application>()) }
        .getOrDefault(MugiProfileStore.OWNER_ID)

    fun stamp(data: Data): Data = Data.Builder().putAll(data).putString(KEY, active()).build()

    fun belongsHere(context: Context, data: Data): Boolean =
        data.getString(KEY)?.let { it == MugiProfileStore.activeId(context) } ?: true

    /** Pure rule (tested): stamped work runs only in its own profile. */
    fun belongs(stamp: String?, active: String): Boolean = stamp == null || stamp == active
}
