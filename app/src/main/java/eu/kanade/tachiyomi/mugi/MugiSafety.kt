package eu.kanade.tachiyomi.mugi

import android.app.Application
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse Safe Browse for the Read side, decided once when the app starts (switching profile
 * restarts the app, so it never changes while running).
 *
 * - Kids profiles run no third-party code: no manga/novel extensions, JS plugins, anime extensions,
 *   no installing, no adding repositories and no web pages. Their sources can't be checked for age,
 *   so they're blocked rather than guessed (fail closed).
 * - Every other profile is family friendly by default: sources marked adult-only (Tachiyomi
 *   `isNsfw` / content warning, Aniyomi `nsfw`) stay hidden and unloaded until the owner turns on
 *   adult content for that one profile with the owner PIN.
 */
object MugiSafety {

    private data class State(val kids: Boolean, val adult: Boolean, val owner: Boolean = false)

    @Volatile
    private var state: State? = null

    fun init(context: android.content.Context) {
        val p = MugiProfileStore.active(context)
        // Safety features are off for now: no Kids limits, no adult filter (owner's decision)
        val kids = false
        val owner = p.id == MugiProfileStore.OWNER_ID
        // Safe Browse adult filtering is off: every non-Kids profile sees all of its sources
        state = State(kids = kids, adult = !kids, owner = owner)
    }

    private fun current(): State = state ?: runCatching {
        init(Injekt.get<Application>())
        state
    }.getOrNull() ?: State(kids = false, adult = false)

    /** The app is running as a Kids profile. */
    val isKids: Boolean get() = current().kids

    /** The app is running as the owner profile. */
    val isOwner: Boolean get() = current().owner

    /** Third-party sources and plugins may run (not in Kids profiles). */
    val pluginsAllowed: Boolean get() = !current().kids

    /** Adult-only sources may be shown and loaded for this profile. */
    val adultAllowed: Boolean get() = current().adult

    const val KIDS_BLOCKED = "Not available in Kids profiles"
}
