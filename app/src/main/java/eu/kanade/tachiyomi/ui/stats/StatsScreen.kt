package eu.kanade.tachiyomi.ui.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.stats.StatsScreenContent
import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.util.Screen
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen

class StatsScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow

        val viewModel = viewModel<StatsViewModel>()
        val state by viewModel.state.collectAsState()

        // MugiVerse: the page made over. The Private Library keeps the plain one: its reading is never put together with the rest
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.presentation.components.MugiIslandLook.secretNow()) {
            eu.kanade.presentation.more.settings.MugiReadSettingsTheme {
                val reading = eu.kanade.presentation.more.stats.rememberMugiReading()
                val context = androidx.compose.ui.platform.LocalContext.current
                Scaffold(topBar = { eu.kanade.presentation.more.settings.MugiSettingsTop("Statistics", navigator::pop) {} }) { padding ->
                    val numbers = state as? StatsScreenState.Success
                    if (reading == null || numbers == null) {
                        LoadingScreen()
                    } else {
                        eu.kanade.presentation.more.stats.MugiStatsPage(
                            reading, numbers, padding, onBook = { navigator.push(eu.kanade.tachiyomi.ui.manga.MangaScreen(it, true)) },
                            onLog = if (eu.kanade.tachiyomi.EmbeddedHost.openVoyage != null) ({ eu.kanade.tachiyomi.EmbeddedHost.voyage(context, "LOG") }) else null,
                        )
                    }
                }
            }
            return
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.label_stats),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { paddingValues ->
            if (state is StatsScreenState.Loading) {
                LoadingScreen()
                return@Scaffold
            }

            StatsScreenContent(
                state = state as StatsScreenState.Success,
                paddingValues = paddingValues,
            )
        }
    }
}
