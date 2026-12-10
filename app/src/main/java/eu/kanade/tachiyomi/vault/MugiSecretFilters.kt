package eu.kanade.tachiyomi.vault

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Library filters kept separately for My Library and the Secret Library.
 *
 * The library reads its filters from the app's filter settings. While the Secret Library is open,
 * My Library's filters are put aside and the Secret Library's own set is in place; when it closes
 * (switching back, locking, or the app restarting) My Library's filters come back exactly as they
 * were. The swap is written synchronously so a crash can't leave the wrong set behind: on start,
 * with the Secret Library closed, My Library's set is always restored.
 */
object MugiSecretFilters {
    private const val PREFS = "mugi_secret_filters"
    private const val ACTIVE = "active_secret"
    private val prefs by lazy {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName(PREFS), android.content.Context.MODE_PRIVATE)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var started = false

    private class Entry<T>(val pref: Preference<T>, val enc: (T) -> String, val dec: (String) -> T?) {
        fun save(slot: String) {
            val k = "$slot:${pref.key()}"
            if (pref.isSet()) prefs.edit().putString(k, enc(pref.get())).commit() else prefs.edit().remove(k).commit()
        }
        fun load(slot: String) {
            val v = prefs.getString("$slot:${pref.key()}", null)?.let { runCatching { dec(it) }.getOrNull() }
            if (v == null) pref.delete() else pref.set(v)
        }
    }

    private fun tri(p: Preference<TriState>) = Entry(p, { it.name }, { TriState.valueOf(it) })
    private fun bool(p: Preference<Boolean>) = Entry(p, { it.toString() }, { it.toBooleanStrictOrNull() })
    private fun int(p: Preference<Int>) = Entry(p, { it.toString() }, { it.toIntOrNull() })
    private fun set(p: Preference<Set<String>>) = Entry(
        p,
        { org.json.JSONArray(it.toList()).toString() },
        { s -> org.json.JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } },
    )

    private fun entries(): List<Entry<*>> {
        val lp = Injekt.get<LibraryPreferences>()
        val trackers = runCatching {
            Injekt.get<eu.kanade.tachiyomi.data.track.TrackerManager>().trackers.map { tri(lp.filterTracking(it.id.toInt())) }
        }.getOrDefault(emptyList())
        return listOf(
            tri(lp.filterDownloaded), tri(lp.filterUnread), tri(lp.filterStarted), tri(lp.filterBookmarked),
            tri(lp.filterCompleted), tri(lp.filterIntervalCustom()), tri(lp.filterNovel()), tri(lp.filterNoTags()),
            tri(lp.filterChapterCount()), int(lp.filterChapterCountThreshold),
            set(lp.includedTags), set(lp.excludedTags), set(lp.excludedExtensions),
            bool(lp.tagIncludeMode), bool(lp.tagExcludeMode), bool(lp.tagCaseSensitive),
        ) + trackers
    }

    /** Which set is in the filter settings right now. */
    fun secretActive(): Boolean = prefs.getBoolean(ACTIVE, false)

    /** Puts [secret]'s filters in place (no-op when they already are). */
    @Synchronized
    fun show(secret: Boolean) {
        if (secretActive() == secret) return
        val leaving = if (secret) "r" else "s"
        val coming = if (secret) "s" else "r"
        val all = entries()
        all.forEach { it.save(leaving) }
        all.forEach { it.load(coming) }
        prefs.edit().putBoolean(ACTIVE, secret).commit()
    }

    /** Follows the Secret Library opening and closing (once per process). */
    fun start() {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        runCatching { show(Vault.currentView().secret) }
        scope.launch {
            Vault.libraryView.collect { v -> runCatching { show(v.secret) } }
        }
    }
}
