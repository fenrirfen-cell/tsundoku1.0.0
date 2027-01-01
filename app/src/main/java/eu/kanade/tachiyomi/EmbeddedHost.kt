package eu.kanade.tachiyomi

import android.app.Activity
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Hooks for when Tsundoku runs inside another app (the Nuvio "Read" mode).
 *
 * Everything here is null in a standalone Tsundoku build, so nothing changes there.
 * A host app sets these once from its Application.onCreate.
 */
object EmbeddedHost {

    /**
     * Switches from Tsundoku back to the host app's main screen. When set, the home screen
     * shows the Watch / Read switch at the top.
     */
    @Volatile
    var openWatch: ((Activity) -> Unit)? = null

    /**
     * Opens the host app's Ani-drama browser. When set, the switch shows three options:
     * Watch / Ani-drama / Read.
     */
    @Volatile
    var openAniDrama: ((Activity) -> Unit)? = null

    /**
     * MugiVerse worlds: the host shows Watch, Read and Shorts as cards. When set, the round button beside the Modern
     * dock says "Worlds" and opens them (instead of "Watch", which went straight to Cinema).
     */
    @Volatile
    var openWorlds: ((Activity) -> Unit)? = null

    /**
     * MugiVerse voyage screens (drawn by the host): "CONTINUE", "LOG", "BOUNTIES", "OFFLINE" or
     * "SURPRISE". Closing one comes back here.
     */
    @Volatile
    var openVoyage: ((Activity, String) -> Unit)? = null

    /**
     * Atlas expansion (Reading Atlas "Watch the adaptation"): opens an AniList anime's details page on
     * the Cinema side. Args: activity, AniList id, MAL id, is a movie, title, cover. Null outside MugiVerse.
     */
    var openWatchTitle: ((Activity, Int, Int?, Boolean, String, String?) -> Unit)? = null

    /**
     * Same, for an anime AniList doesn't list: opens it by its exact catalog ids ("mal", "kitsu", "tmdbTv", "imdb").
     * Args: activity, ids, is a movie, title, cover. Null outside MugiVerse (then there's no Watch button).
     */
    var openWatchIds: ((Activity, Map<String, String>, Boolean, String, String?) -> Unit)? = null

    /**
     * Can your Cinema add-ons play this anime? Args: exact ids ("al", "mal", "kitsu", "imdb", "tmdbTv"), is a movie.
     * Returns a short label ("Your add-ons cover this" / "None of your add-ons cover this" / "Not checked"), or
     * null outside MugiVerse. Released (catalog) and available (your add-ons) are separate facts.
     */
    var watchAccess: ((Map<String, String>, Boolean) -> String)? = null

    /**
     * Reading Atlas 2.0: one following system. Follow / unfollow a work in Cinema's Release Radar (which also feeds the
     * existing release alerts). Fields: ref, title, cover, kind, status, dateText, isAnime ("true"), isMovie, malId.
     * Null outside MugiVerse (then follows stay on the Library side only).
     */
    var followWork: ((Map<String, String>, Boolean) -> Unit)? = null

    /** The refs ("al:1", "mu:…") you follow from Reading Atlas, as Release Radar keeps them (this profile). */
    var followedWorks: (() -> Set<String>)? = null

    /** Opens Cinema's Complete Franchise view for an AniList work. Args: activity, AniList id, title. */
    var openFranchise: ((Activity, Int, String) -> Unit)? = null

    /** Opens Cinema's Release Radar (Calendar). */
    var openRadar: ((Activity) -> Unit)? = null

    /** MugiVerse Friends (private beta builds only): null / false = no Friends button on the book page. */
    var friendsAvailable: (() -> Boolean)? = null

    /**
     * The book page's Friends sheet: [action] "share" (send it to a chat), "read" (start Reading Together) or
     * "extensions" (Send my extensions). Only the title, author and kind of book leave the Library.
     */
    var friendsBook: ((Activity, action: String, title: String, author: String?, format: String) -> Unit)? = null

    /** Verified playback: Cinema's playback progress has a position for one of these exact ids (this profile). */
    var verifiedPlayback: ((Map<String, String>) -> Boolean)? = null

    /** One season of a book's anime, by its public ids. [episodes] is null while it's still airing. */
    class AnimePart(val aniList: Int, val mal: Int?, val title: String, val cover: String?, val episodes: Int?)

    /** [n] counts from the very first episode of all seasons. */
    data class AnimeEpisode(
        val n: Int, val name: String?, val picture: String?, val story: String?, val date: String?,
        val watched: Boolean, val fraction: Float, val minutesLeft: Int?,
    )
    class AnimeProgress(val episodes: List<AnimeEpisode>, val touchedAt: Long)

    /** Set by the host: what this profile watched of an anime, read on this phone only. */
    @JvmStatic
    var animeProgress: (suspend (List<AnimePart>) -> AnimeProgress?)? = null

    /** Set by the host: plays that episode in Cinema, from where you stopped. */
    @JvmStatic
    var playAnime: (suspend (Activity, List<AnimePart>, Int) -> Unit)? = null

    /**
     * Streams found, on request only: asks the covering add-ons for the exact id; returns a short label ("Streams
     * found (3)", "No streams found", …). Nothing is opened or played.
     */
    var findStreams: (suspend (Map<String, String>, Boolean) -> String)? = null

    fun voyage(context: android.content.Context, screen: String) {
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull() ?: return
        openVoyage?.invoke(activity, screen)
    }

    /** Label for the host side of the switch. */
    @Volatile
    var watchLabel: String = "Watch"

    /** Label for the Tsundoku side of the switch. */
    @Volatile
    var readLabel: String = "Read"

    /**
     * Fenrir style (Zangetsu-like look) from the host: when it returns true, the Read side uses
     * the Fenrir colors, the wordmark + mode pill header and the pill bottom bar.
     */
    @Volatile
    var fenrirStyle: (() -> Boolean)? = null

    /**
     * Quietly checks the host app for a new version (pull to refresh on the Read side).
     * Calls back with the new version's name only when there is one.
     */
    @Volatile
    var checkAppUpdate: ((onFound: (String) -> Unit) -> Unit)? = null

    /** A new host app version, mirrored for the Read side's small update pill (null = none). */
    data class AppUpdateInfo(
        val version: String,
        val progress: Float?,
        val downloading: Boolean,
        val ready: Boolean,
        val error: String?,
    )

    val appUpdate = kotlinx.coroutines.flow.MutableStateFlow<AppUpdateInfo?>(null)

    /** Download the update (or install it once downloaded). */
    @Volatile
    var startAppUpdate: (() -> Unit)? = null

    /** Close the update pill. */
    @Volatile
    var dismissAppUpdate: (() -> Unit)? = null

    /** The host's app-update notification settings (shown from Read's Settings → App updates). */
    var updateSettings: (@androidx.compose.runtime.Composable () -> Unit)? = null

    /** MugiVerse timer: its floating button, drawn over the reader. Argument: the reader's menu is showing. */
    var readerTimer: (@androidx.compose.runtime.Composable (Boolean) -> Unit)? = null

    /** The host's opening animation (shown once per app start, also when the app opens on Read). */
    var splash: (@androidx.compose.runtime.Composable () -> Unit)? = null

    /** MugiVerse look on (compass bar on the Read side too). Set by the host app. */
    var mugi: (() -> Boolean)? = null

    /** MugiVerse App Style is Modern (clean, flat) rather than Voyage (pirate artwork). Set by the host. */
    var mugiModern: (() -> Boolean)? = null

    /**
     * Aether (Modern): Watch and Ani-Drama are one Cinema environment. True when the Cinema side
     * last shown was Ani-Drama, so Library's compass tap / swipe returns there (else Watch).
     */
    var aetherCinemaIsAniDrama: (() -> Boolean)? = null
    /** Sets the app-wide App Style (true = Modern, false = Voyage); the same setting as Watch's. */
    var setMugiModern: ((Boolean) -> Unit)? = null

    /** True while Voyage is temporarily locked (Modern is the only active theme); set by the host app. */
    var voyageLocked: () -> Boolean = { true }

    /** The one-time "swipe the bar" tip: seen already? / mark it seen (shared with Watch and Ani-Drama). */
    var swipeHintSeen: (() -> Boolean)? = null
    /** Counts one visible showing of the swipe tip (at most once per app run). */
    var countSwipeHint: (() -> Unit)? = null
    var markSwipeHintSeen: (() -> Unit)? = null

    /** MugiVerse Appearance & Motion (set by the host): skip motion / leave out decorations. */
    var reduceMotion: (() -> Boolean)? = null
    var showDecorations: (() -> Boolean)? = null

    /** Calendars start the week on Sunday (MugiVerse Appearance & Motion); Monday otherwise. */
    var weekStartsSunday: (() -> Boolean)? = null

    /** MugiVerse: +1 when the island was swiped left to leave Read, -1 when swiped right (page slide direction). */
    @JvmStatic var lastSwitchDir: Int = -1

    /** MugiVerse Appearance & Motion → "Swipe to switch modes" (tapping the lens always works). */
    var swipeModes: (() -> Boolean)? = null

    /** MugiVerse: when Read was left for another mode (0 = not left). Back within a minute keeps the tab. */
    @JvmStatic var leftReadAt: Long = 0L
    val isMugi: Boolean get() = openWatch != null && mugi?.invoke() == true

    /** MugiVerse in its Modern style. */
    val isMugiModern: Boolean get() = isMugi && mugiModern?.invoke() == true

    /** The round dock button opens the worlds (Modern only; Voyage keeps its compass). */
    val worldsOn: Boolean get() = openWorlds != null && isMugiModern

    /** Leaves the Library: to the worlds' cards when they're on, otherwise straight to Cinema. */
    fun leaveToHost(activity: Activity) {
        if (worldsOn) openWorlds?.invoke(activity) else openWatch?.invoke(activity)
    }

    /** MugiVerse in its Voyage (pirate artwork) style. */
    val isMugiVoyage: Boolean get() = isMugi && mugiModern?.invoke() != true

    /** MugiVerse: the host's style choice (true = Modern: smooth gold hat, matte compass; false = Voyage). */
    @Volatile
    var modernLookProvider: (() -> Boolean)? = null

    /** Same as [isMugiModern] (kept for the compass and logo). */
    val modernLook: Boolean get() = isMugiModern

    val isFenrirStyle: Boolean get() = openWatch != null && fenrirStyle?.invoke() == true

    /** Installed manga extensions (for the host's Settings → Sources). */
    fun mangaExtensionCount(): Int = runCatching {
        Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>().installedExtensionsFlow.value.size
    }.getOrDefault(0)

    /** Installed novel (JS) plugins (for the host's Settings → Sources). */
    fun novelPluginCount(): Int = runCatching {
        Injekt.get<eu.kanade.tachiyomi.jsplugin.JsPluginManager>().installedPlugins.value.size
    }.getOrDefault(0)
}
