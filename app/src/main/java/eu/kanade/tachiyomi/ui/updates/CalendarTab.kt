package eu.kanade.tachiyomi.ui.updates

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.components.MugiTabs
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.history.HistoryTab
import mihon.feature.upcoming.UpcomingPage

/** When new chapters should come: the third tab of Updates (owner-approved mockup, Dec 24). */
data object CalendarTab : Tab {

    override val options: TabOptions
        @Composable
        get() = TabOptions(index = 6u, title = "Calendar", icon = rememberVectorPainter(Icons.Outlined.CalendarMonth))

    @Composable
    override fun Content() {
        UpcomingPage(tabs = { MugiUpdatesTabs(CalendarTab) })
    }
}

/** New, History and Calendar: three pages behind the bar's one Updates button. */
@Composable
internal fun MugiUpdatesTabs(here: cafe.adriel.voyager.navigator.tab.Tab) {
    val navigator = LocalTabNavigator.current
    val pages = listOf(UpdatesTab, HistoryTab, CalendarTab)
    MugiTabs(listOf("New", "History", "Calendar"), pages.indexOfFirst { it == here }, { navigator.current = pages[it] })
}
