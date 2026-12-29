package mihon.feature.upcoming

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import tachiyomi.presentation.core.util.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.updates.mugiIslandPadding
import eu.kanade.presentation.updates.mugiUnderTop
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.util.isTabletUi
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import mihon.feature.upcoming.components.UpcomingItem
import mihon.feature.upcoming.components.calendar.Calendar
import tachiyomi.core.common.Constants
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active

@Composable
fun UpcomingScreenContent(
    state: UpcomingViewModel.State,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickUpcoming: (manga: Manga) -> Unit,
    onClickFilter: () -> Unit,
    hasActiveFilters: Boolean,
    modifier: Modifier = Modifier,
    onSelectDate: (LocalDate) -> Unit = {},
    onWeekView: (Boolean) -> Unit = {},
    onStartedOnly: (Boolean) -> Unit = {},
    tabs: (@Composable () -> Unit)? = null,
) = MugiUpcomingTheme {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
    // tapping a date selects it and jumps to its releases (header + the filter row before it)
    val onClickDay: (LocalDate, Int) -> Unit = { date, offset ->
        onSelectDate(date)
        state.headerIndexes[date]?.let {
            scope.launch {
                listState.animateScrollToItem(it + offset)
            }
        }
    }
    val tablet = isTabletUi()
    val calendarHeader: @Composable () -> Unit = {
        androidx.compose.foundation.layout.Column {
            if (modern) eu.kanade.presentation.components.MugiPills(
                listOf("Month", "Week", "Started"),
                on = { if (it == 2) state.startedOnly else state.weekView == (it == 1) },
                onSelect = { if (it == 2) onStartedOnly(!state.startedOnly) else onWeekView(it == 1) },
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
            )
            Calendar(
                selectedYearMonth = state.selectedYearMonth,
                events = state.events,
                setSelectedYearMonth = setSelectedYearMonth,
                onClickDay = { onClickDay(it, if (tablet) 0 else 2) },
                selectedDate = state.selectedDate,
                weekView = state.weekView,
                mugi = mugi,
            )
            if (!modern) UpcomingViewSwitches(
                weekView = state.weekView,
                startedOnly = state.startedOnly,
                onWeekView = onWeekView,
                onStartedOnly = onStartedOnly,
                mugi = mugi,
            )
        }
    }
    Scaffold(
        topBar = {
            androidx.compose.foundation.layout.Column {
                UpcomingToolbar(
                    hasFilters = hasActiveFilters,
                    onClickFilter = onClickFilter,
                    page = tabs == null,
                )
                tabs?.invoke()
            }
        },
        modifier = modifier,
        containerColor = if (mugi) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background,
    ) { paddingValues ->
        if (tablet) {
            UpcomingScreenLargeImpl(
                listState = listState,
                items = state.items,
                paddingValues = paddingValues,
                calendar = calendarHeader,
                onClickUpcoming = onClickUpcoming,
            )
        } else {
            UpcomingScreenSmallImpl(
                listState = listState,
                items = state.items,
                paddingValues = paddingValues,
                calendar = calendarHeader,
                onClickUpcoming = onClickUpcoming,
            )
        }
    }
}

@Composable
private fun UpcomingToolbar(
    hasFilters: Boolean,
    onClickFilter: () -> Unit,
    /** A page of its own, with a way back. */
    page: Boolean = true,
) {
    val navigator = LocalNavigator.currentOrThrow
    val uriHandler = LocalUriHandler.current
    // Fenrir: say new chapters out loud (same switch as Settings → Library).
    val spokenPref = androidx.compose.runtime.remember { eu.kanade.tachiyomi.data.notification.SpokenChapterAlerts.enabledPreference() }
    val spokenOn by spokenPref.collectAsState()

    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
    val gold = mihon.feature.upcoming.MugiUpcoming.Gold
    val title = stringResource(MR.strings.label_upcoming)
    if (!page) {
        eu.kanade.presentation.components.MugiTopBar(
            title = "Updates",
            line = "When new chapters should come",
            left = eu.kanade.presentation.components.MugiTopAction(Icons.Outlined.FilterList, stringResource(MR.strings.action_filter), onClickFilter),
            menu = { close ->
                eu.kanade.presentation.components.MugiMenuRow(
                    if (spokenOn) "Stop saying chapters aloud" else "Say new chapters aloud",
                    if (spokenOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, on = spokenOn,
                ) { close(); spokenPref.set(!spokenOn) }
                eu.kanade.presentation.components.MugiMenuRow(stringResource(MR.strings.upcoming_guide), Icons.AutoMirrored.Outlined.HelpOutline) {
                    close(); uriHandler.openUri(Constants.URL_HELP_UPCOMING)
                }
                eu.kanade.presentation.vault.MugiKeepClosedRows(close)
            },
        )
        return
    }
    AppBar(
        titleContent = {
            if (!page) eu.kanade.presentation.components.MugiPageTitle("Updates", "When new chapters should come")
            else if (mugi) MugiUpcomingTitle(title) else eu.kanade.presentation.components.AppBarTitle(title)
        },
        backgroundColor = if (page) null else androidx.compose.ui.graphics.Color.Transparent,
        navigateUp = if (page) ({ navigator.pop(); Unit }) else null,
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = if (spokenOn) "Stop saying new chapters out loud" else "Say new chapters out loud",
                        icon = if (spokenOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                        iconTint = if (mugi) gold else if (spokenOn) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        onClick = { spokenPref.set(!spokenOn) },
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_filter),
                        icon = Icons.Outlined.FilterList,
                        iconTint = if (hasFilters) MaterialTheme.colorScheme.active else if (mugi) gold else LocalContentColor.current,
                        onClick = onClickFilter,
                    ),
                    if (!page) AppBar.OverflowAction(title = stringResource(MR.strings.upcoming_guide), onClick = { uriHandler.openUri(Constants.URL_HELP_UPCOMING) }) else AppBar.Action(
                        title = stringResource(MR.strings.upcoming_guide),
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        iconTint = if (mugi) gold else null,
                        onClick = { uriHandler.openUri(Constants.URL_HELP_UPCOMING) },
                    ),
                ),
            )
        },
    )
}

@Composable
private fun DateHeading(
    date: LocalDate,
    mangaCount: Int,
) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        eu.kanade.presentation.components.MugiPart(relativeDateText(date), count = mangaCount)
        return
    }
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
        MugiDateBanner(relativeDateText(date), mangaCount)
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = relativeDateText(date),
            modifier = Modifier
                .padding(MaterialTheme.padding.small)
                .padding(start = MaterialTheme.padding.small),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
        )
        Badge(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text("$mangaCount")
        }
    }
}

@Composable
private fun UpcomingScreenSmallImpl(
    listState: LazyListState,
    items: List<UpcomingUIModel>,
    paddingValues: PaddingValues,
    calendar: @Composable () -> Unit,
    onClickUpcoming: (manga: Manga) -> Unit,
) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    FastScrollLazyColumn(
        modifier = if (modern) Modifier.mugiUnderTop(paddingValues) else Modifier,
        contentPadding = if (modern) mugiIslandPadding(paddingValues) else paddingValues,
        state = listState,
    ) {
        item(key = "upcoming-calendar") { calendar() }
        item(key = "upcoming-switches-spacer") { androidx.compose.foundation.layout.Spacer(Modifier) }
        items(
            items = items,
            key = { "upcoming-${it.hashCode()}" },
            contentType = {
                when (it) {
                    is UpcomingUIModel.Header -> "header"
                    is UpcomingUIModel.Item -> "item"
                }
            },
        ) { item ->
            when (item) {
                is UpcomingUIModel.Item -> {
                    UpcomingItem(
                        upcoming = item.manga,
                        onClick = { onClickUpcoming(item.manga) },
                    )
                }

                is UpcomingUIModel.Header -> {
                    DateHeading(
                        date = item.date,
                        mangaCount = item.mangaCount,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingScreenLargeImpl(
    listState: LazyListState,
    items: List<UpcomingUIModel>,
    paddingValues: PaddingValues,
    calendar: @Composable () -> Unit,
    onClickUpcoming: (manga: Manga) -> Unit,
) {
    TwoPanelBox(
        modifier = Modifier.padding(paddingValues),
        startContent = { calendar() },
        endContent = {
            FastScrollLazyColumn(state = listState) {
                items(
                    items = items,
                    key = { "upcoming-${it.hashCode()}" },
                    contentType = {
                        when (it) {
                            is UpcomingUIModel.Header -> "header"
                            is UpcomingUIModel.Item -> "item"
                        }
                    },
                ) { item ->
                    when (item) {
                        is UpcomingUIModel.Item -> {
                            UpcomingItem(
                                upcoming = item.manga,
                                onClick = { onClickUpcoming(item.manga) },
                            )
                        }

                        is UpcomingUIModel.Header -> {
                            DateHeading(
                                date = item.date,
                                mangaCount = item.mangaCount,
                            )
                        }
                    }
                }
            }
        },
    )
}
