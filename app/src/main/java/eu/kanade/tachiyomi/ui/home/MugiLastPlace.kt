package eu.kanade.tachiyomi.ui.home

import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.browse.MugiHomeState
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.library.LibraryTab
import eu.kanade.tachiyomi.ui.library.NovelsTab
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Where you were on the reading side (owner, Dec 31: "it should open to last place", not always the Library): the page in
 * the bar and, on Home, the plugin that was open. Kept per profile.
 */
internal object MugiLastPlace {
    private const val TAB = "tab"
    private const val SOURCE = "source"

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_last_place"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** Which page to open: [saved], unless it can't be shown now. [one] = novels and manga share one Library page. */
    fun page(saved: String?, kids: Boolean, one: Boolean): String = when (saved) {
        "home" -> if (kids) "novels" else saved
        "manga" -> if (one) "novels" else saved
        "updates", "history", "settings" -> saved
        else -> "novels"
    }

    /** The page to open with. */
    fun start(kids: Boolean, one: Boolean): Tab {
        val p = prefs()
        val page = page(p?.getString(TAB, null), kids, one)
        if (page == "home" && MugiHomeState.source.value == null) MugiHomeState.source.value = p?.takeIf { it.contains(SOURCE) }?.getLong(SOURCE, 0L)
        return when (page) {
            "home" -> BrowseTab
            "manga" -> LibraryTab
            "updates" -> UpdatesTab
            "history" -> HistoryTab
            "settings" -> MoreTab
            else -> NovelsTab
        }
    }

    fun page(tab: cafe.adriel.voyager.navigator.tab.Tab) {
        val name = when (tab) {
            BrowseTab -> "home"
            LibraryTab -> "manga"
            NovelsTab -> "novels"
            UpdatesTab -> "updates"
            HistoryTab -> "history"
            MoreTab -> "settings"
            // a page inside another one (the calendar): its own page stays the last place
            else -> return
        }
        prefs()?.edit()?.putString(TAB, name)?.apply()
    }

    /** Home's open plugin; null = the front. */
    fun source(id: Long?) {
        prefs()?.edit()?.apply { if (id == null) remove(SOURCE) else putLong(SOURCE, id) }?.apply()
    }
}
