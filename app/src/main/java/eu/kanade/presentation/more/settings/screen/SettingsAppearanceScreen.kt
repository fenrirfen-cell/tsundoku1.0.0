package eu.kanade.presentation.more.settings.screen

import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.appearance.AppLanguageScreen
import eu.kanade.presentation.more.settings.widget.AppThemeModePreferenceWidget
import eu.kanade.presentation.more.settings.widget.AppThemePreferenceWidget
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toLocalDateTime
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.time.Clock

object SettingsAppearanceScreen : SearchableSettings {

    override val supportsReset: Boolean get() = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_appearance

    @Composable
    override fun getPreferences(): List<Preference> {
        val uiPreferences = remember { Injekt.get<UiPreferences>() }
        val libraryPreferences = remember { Injekt.get<tachiyomi.domain.library.service.LibraryPreferences>() }

        if (eu.kanade.presentation.more.settings.mugiSettingCards()) return mugiGroups(uiPreferences, libraryPreferences)
        return listOf(
            getThemeGroup(uiPreferences = uiPreferences),
            getDisplayGroup(uiPreferences = uiPreferences),
            getLibraryLayoutGroup(libraryPreferences = libraryPreferences),
        )
    }

    /**
     * MugiVerse: the same settings in parts that belong together. System/Light/Dark and "pure black" do nothing in the
     * dark look, so they stay away until there is a light one.
     */
    @Composable
    private fun mugiGroups(ui: UiPreferences, library: tachiyomi.domain.library.service.LibraryPreferences): List<Preference> {
        val display = getDisplayGroup(ui).preferenceItems
        val glass = display.take(1)
        fun switches(vararg p: Any) = display.filter { i -> i is Preference.PreferenceItem.SwitchPreference && p.any { it === i.preference } }
        fun lists(vararg p: Any) = display.filter { i -> i is Preference.PreferenceItem.ListPreference<*> && p.any { it === i.preference } }
        return listOf(
            Preference.PreferenceGroup(
                title = "Your color",
                preferenceItems = listOf(Preference.PreferenceItem.CustomPreference(title = stringResource(MR.strings.pref_app_theme)) { eu.kanade.presentation.more.settings.MugiThemeColors(ui) }),
            ),
            Preference.PreferenceGroup(title = "Bottom bar", preferenceItems = glass),
            Preference.PreferenceGroup(title = "Language and dates", preferenceItems = display.filterIsInstance<Preference.PreferenceItem.TextPreference>().drop(1) + lists(ui.dateFormat) + switches(ui.relativeTime)),
            Preference.PreferenceGroup(title = "Book pages", preferenceItems = switches(ui.coverColors, ui.imagesInDescription, ui.mangaScrollActionsInOverflow)),
            Preference.PreferenceGroup(title = "Layout", preferenceItems = lists(ui.tabletUiMode) + getLibraryLayoutGroup(library).preferenceItems),
        )
    }

    @Composable
    private fun getThemeGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current

        val themeModePref = uiPreferences.themeMode
        val themeMode by themeModePref.collectAsState()

        val appThemePref = uiPreferences.appTheme
        val appTheme by appThemePref.collectAsState()

        val amoledPref = uiPreferences.themeDarkAmoled
        val amoled by amoledPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_theme),
            preferenceItems = listOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_app_theme),
                ) {
                    Column {
                        AppThemeModePreferenceWidget(
                            value = themeMode,
                            onItemClick = {
                                themeModePref.set(it)
                                setAppCompatDelegateThemeMode(it)
                            },
                        )

                        AppThemePreferenceWidget(
                            value = appTheme,
                            amoled = amoled,
                            onItemClick = { appThemePref.set(it) },
                        )
                    }
                },
                Preference.PreferenceItem.SwitchPreference(
                    preference = amoledPref,
                    title = stringResource(MR.strings.pref_dark_theme_pure_black),
                    enabled = themeMode != ThemeMode.LIGHT,
                    onValueChanged = {
                        (context as? Activity)?.let { ActivityCompat.recreate(it) }
                        true
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getDisplayGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val now = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).toJavaLocalDateTime() }

        val dateFormat by uiPreferences.dateFormat.collectAsState()
        val formattedNow = remember(dateFormat) {
            UiPreferences.dateFormat(dateFormat).format(now)
        }

        var glass by remember { androidx.compose.runtime.mutableStateOf(false) }
        if (glass) eu.kanade.presentation.more.settings.MugiIslandGlassSheet { glass = false }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_display),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = "Island glass",
                    subtitle = if (android.os.Build.VERSION.SDK_INT >= 31) "How clear the bottom bar is: ${eu.kanade.presentation.components.MugiIslandGlass.let { it.step(it.value).name }}" else "Needs Android 12 or newer",
                    enabled = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && android.os.Build.VERSION.SDK_INT >= 31,
                    onClick = { glass = true },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_app_language),
                    onClick = { navigator.push(AppLanguageScreen()) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.tabletUiMode,
                    entries = TabletUiMode.entries
                        .associateWith { stringResource(it.titleRes) },
                    title = stringResource(MR.strings.pref_tablet_ui_mode),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.dateFormat,
                    entries = DateFormats
                        .associateWith {
                            val formattedDate = UiPreferences.dateFormat(it).format(now)
                            "${it.ifEmpty { stringResource(MR.strings.label_default) }} ($formattedDate)"
                        },
                    title = stringResource(MR.strings.pref_date_format),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.relativeTime,
                    title = stringResource(MR.strings.pref_relative_format),
                    subtitle = stringResource(
                        MR.strings.pref_relative_format_summary,
                        stringResource(MR.strings.relative_time_today),
                        formattedNow,
                    ),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.coverColors,
                    title = "Cover colors on book pages",
                    subtitle = "Off: every book page is navy",
                    enabled = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.imagesInDescription,
                    title = stringResource(MR.strings.pref_display_images_description),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.mangaScrollActionsInOverflow,
                    title = stringResource(TDMR.strings.pref_manga_scroll_actions_in_overflow),
                    subtitle = stringResource(TDMR.strings.pref_manga_scroll_actions_in_overflow_summary),
                ),
            ),
        )
    }

    @Composable
    private fun getLibraryLayoutGroup(
        libraryPreferences: tachiyomi.domain.library.service.LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val basePreferences = remember { Injekt.get<eu.kanade.domain.base.BasePreferences>() }
        return Preference.PreferenceGroup(
            title = "Library layout",
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.joinedLibrary,
                    title = "Combined library",
                    subtitle = "Merge Novels and Manga into a single Library tab",
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = basePreferences.hideMangaUi,
                    title = stringResource(TDMR.strings.pref_hide_manga_ui),
                    subtitle = stringResource(TDMR.strings.pref_hide_manga_ui_summary),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
            ),
        )
    }
}

private val DateFormats = listOf(
    "", // Default
    "MM/dd/yy",
    "dd/MM/yy",
    "yyyy-MM-dd",
    "dd MMM yyyy",
    "MMM dd, yyyy",
)
