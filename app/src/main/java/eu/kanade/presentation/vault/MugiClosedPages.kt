package eu.kanade.presentation.vault

import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.tab.Tab
import eu.kanade.presentation.browse.FenrirCodeEditorScreen
import eu.kanade.presentation.browse.FenrirMakeExtensionScreen
import eu.kanade.presentation.library.components.FenrirWebnovelReviewsScreen
import eu.kanade.presentation.more.MugiReadNotificationsScreen
import eu.kanade.presentation.more.MugiReadSettingsGroupScreen
import eu.kanade.presentation.more.settings.screen.browse.ExtensionStoresScreen
import eu.kanade.presentation.util.OpenWhileClosed
import eu.kanade.tachiyomi.ui.browse.MugiSourcesScreen
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionFilterScreen
import eu.kanade.tachiyomi.ui.browse.extension.NovelExtensionReposScreen
import eu.kanade.tachiyomi.ui.browse.extension.details.ExtensionDetailsScreen
import eu.kanade.tachiyomi.ui.browse.extension.details.SourcePreferencesScreen
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceScreen
import eu.kanade.tachiyomi.ui.browse.source.custom.CustomSourcesScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.NovelGlobalSearchScreen
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.library.LibraryTab
import eu.kanade.tachiyomi.ui.library.NovelsTab
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.more.OnboardingScreen
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.updates.CalendarTab
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import eu.kanade.tachiyomi.ui.webview.WebViewScreen
import eu.kanade.tachiyomi.vault.KeepClosed.Page
import mihon.feature.upcoming.UpcomingScreen

/**
 * Which page is what, for Keep closed. Only pages that never show your own books are open: a page nobody listed here is
 * closed together with the Library, so a new one can't give anything away by accident. (By class, never by name: names
 * are scrambled in the released app.)
 */
internal object MugiClosedPages {
    fun of(screen: Screen): Page = when (screen) {
        // its tabs are closed one by one
        is HomeScreen -> Page.OPEN
        is OpenWhileClosed -> Page.OPEN
        // from a source; one from your Library, a notification or a link is yours
        is MangaScreen -> if (screen.fromSource) Page.OPEN else Page.LIBRARY
        is SettingsScreen -> settings(screen.place)
        is UpcomingScreen -> Page.UPDATES
        is ReadPrivacySettingsScreen -> Page.LOCKS
        is BrowseSourceScreen, is GlobalSearchScreen, is NovelGlobalSearchScreen, is MugiSourcesScreen, is CustomSourcesScreen, is WebViewScreen,
        is ExtensionDetailsScreen, is ExtensionFilterScreen, is NovelExtensionReposScreen, is ExtensionStoresScreen, is SourcePreferencesScreen,
        is FenrirMakeExtensionScreen, is FenrirCodeEditorScreen, is FenrirWebnovelReviewsScreen,
        is MugiReadSettingsGroupScreen, is MugiReadNotificationsScreen, is OnboardingScreen,
        -> Page.OPEN
        else -> Page.ABOUT_YOU
    }

    private fun settings(place: Int?): Page = when (place) {
        SettingsScreen.Destination.About.id, SettingsScreen.Destination.Reader.id, SettingsScreen.Destination.NovelReader.id,
        SettingsScreen.Destination.Appearance.id, SettingsScreen.Destination.Browse.id,
        -> Page.OPEN
        SettingsScreen.Destination.Security.id -> Page.LOCKS
        // the whole list also leads to tracking, backups and the locks
        else -> Page.ABOUT_YOU
    }

    fun ofTab(tab: Tab): Page = when (tab) {
        LibraryTab, NovelsTab -> Page.LIBRARY
        UpdatesTab, HistoryTab, CalendarTab -> Page.UPDATES
        else -> Page.OPEN
    }
}
