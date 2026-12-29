package eu.kanade.tachiyomi.ui.more

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.browse.FenrirReadAddSheet
import eu.kanade.presentation.more.onboarding.MugiSetup
import eu.kanade.presentation.more.onboarding.MugiSetupSources
import eu.kanade.presentation.more.onboarding.OnboardingScreen
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionScreenState
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionsViewModel
import eu.kanade.tachiyomi.ui.browse.extension.MugiGetMoreScreen
import eu.kanade.tachiyomi.ui.browse.extension.NovelExtensionsViewModel
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class OnboardingScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow

        val basePreferences = remember { Injekt.get<BasePreferences>() }
        val shownOnboardingFlow by basePreferences.shownOnboardingFlow.collectAsState()

        val finishOnboarding: () -> Unit = {
            basePreferences.shownOnboardingFlow.set(true)
            navigator.pop()
        }

        val restoreSettingKey = stringResource(SettingsDataScreen.restorePreferenceKeyString)

        BackHandler(enabled = !shownOnboardingFlow) {
            // Prevent exiting if onboarding hasn't been completed
        }

        val restore: () -> Unit = {
            finishOnboarding()
            SearchableSettings.highlightKey = restoreSettingKey
            navigator.push(SettingsScreen(SettingsScreen.Destination.DataAndStorage))
        }

        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            MugiFirstSetup(basePreferences, navigator, restore, finishOnboarding)
            return
        }

        OnboardingScreen(
            onComplete = finishOnboarding,
            onRestoreBackup = restore,
        )
    }
}

@Composable
private fun MugiFirstSetup(base: BasePreferences, navigator: Navigator, onRestore: () -> Unit, onDone: () -> Unit) {
    val hideManga by base.hideMangaUi.collectAsState()
    val manga = viewModel<ExtensionsViewModel>()
    val novel = viewModel<NovelExtensionsViewModel>()
    val mangaState by manga.state.collectAsState()
    val novelState by novel.state.collectAsState()
    var pasting by remember { mutableStateOf(false) }
    MugiSetup(
        MugiSetupSources(
            manga = if (hideManga) ExtensionScreenState(isLoading = false) else mangaState,
            novels = novelState,
            get = { e ->
                when (e) {
                    is Extension.JsPlugin -> novel.installJsPlugin(e)
                    is Extension.Available -> if (novelState.items.values.any { items -> items.any { it.extension.pkgName == e.pkgName } }) novel.installExtension(e) else manga.installExtension(e)
                    else -> Unit
                }
            },
            paste = { pasting = true },
            all = { navigator.push(MugiGetMoreScreen()) },
        ),
        onRestore = onRestore,
        onDone = onDone,
    )
    if (pasting) FenrirReadAddSheet(novelSide = hideManga, onDismiss = { pasting = false })
}
