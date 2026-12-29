package eu.kanade.presentation.browse

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * The small first-time tips: each is shown once on this phone. Settings > How to use can list them and call [again] for
 * "Show the tips again". The Private Library never gets a tip and is never listed: that would give it away.
 */
object MugiTips {
    /** Extensions: slide a card left or right. */
    const val SLIDE = "ext_slide"

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_tips"), Context.MODE_PRIVATE)
    }.getOrNull()

    private val seen = mutableStateOf(prefs()?.getStringSet("seen", emptySet()).orEmpty().toSet())

    fun seen(tip: String): Boolean = tip in seen.value

    fun done(tip: String) = keep(seen.value + tip)

    fun again() = keep(emptySet())

    private fun keep(now: Set<String>) {
        seen.value = now
        prefs()?.edit()?.putStringSet("seen", now)?.apply()
    }
}
