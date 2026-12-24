package mihon.feature.upcoming.components.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import io.woong.compose.grid.SimpleGridCells
import io.woong.compose.grid.VerticalGrid
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minusMonth
import kotlinx.datetime.plusMonth
import kotlinx.datetime.toJavaDayOfWeek
import mihon.core.designsystem.utils.isExpandedWidthWindow
import mihon.core.designsystem.utils.isMediumWidthWindow
import tachiyomi.presentation.core.components.material.padding
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val FontSize = 16.sp
private const val DAYS_OF_WEEK = 7

/** MugiVerse Read colours for the calendar. */
internal object MugiCalendarColors {
    val Gold get() = mihon.feature.upcoming.MugiUpcoming.Gold
    val BrightGold get() = mihon.feature.upcoming.MugiUpcoming.BrightGold
    val Ivory get() = mihon.feature.upcoming.MugiUpcoming.Ivory
    val Walnut get() = mihon.feature.upcoming.MugiUpcoming.Walnut
    val Panel get() = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) androidx.compose.ui.graphics.Color(0xFF1B1E25) else androidx.compose.ui.graphics.Color(0xFF24160D)
    val Muted get() = mihon.feature.upcoming.MugiUpcoming.Muted
}

@Composable
fun Calendar(
    selectedYearMonth: YearMonth,
    events: Map<LocalDate, Int>,
    setSelectedYearMonth: (YearMonth) -> Unit,
    onClickDay: (day: LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    selectedDate: LocalDate? = null,
    weekView: Boolean = false,
    mugi: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (mugi) {
                    // a thin gold border around the calendar on dark walnut
                    Modifier
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) 20.dp else 14.dp))
                        .then(
                            // Modern: the shared smoked glass panel; Voyage: walnut with a gold edge
                            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                                Modifier.background(androidx.compose.ui.graphics.Color(0x12FFFFFF)).border(1.dp, androidx.compose.ui.graphics.Color(0x3DA0DCF0), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(horizontal = 8.dp)
                            } else {
                                Modifier.background(MugiCalendarColors.Panel.copy(alpha = 0.85f))
                                    .border(1.dp, MugiCalendarColors.Gold.copy(alpha = 0.75f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            },
                        )
                        .padding(bottom = 6.dp)
                } else {
                    Modifier
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (mugi) 2.dp else 4.dp),
    ) {
        CalenderHeader(
            yearMonth = selectedYearMonth,
            onPreviousClick = { setSelectedYearMonth(selectedYearMonth.minusMonth()) },
            onNextClick = { setSelectedYearMonth(selectedYearMonth.plusMonth()) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (mugi) 2.dp else MaterialTheme.padding.small)
                .padding(start = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) 0.dp else MaterialTheme.padding.medium),
        )
        CalendarGrid(
            selectedYearMonth = selectedYearMonth,
            events = events,
            onClickDay = onClickDay,
            selectedDate = selectedDate,
            weekView = weekView,
            mugi = mugi,
        )
    }
}

@Composable
private fun CalendarGrid(
    selectedYearMonth: YearMonth,
    events: Map<LocalDate, Int>,
    onClickDay: (day: LocalDate) -> Unit,
    selectedDate: LocalDate?,
    weekView: Boolean,
    mugi: Boolean,
) {
    // Monday first by default; Sunday when chosen in MugiVerse's Appearance & Motion
    val sunday = eu.kanade.tachiyomi.EmbeddedHost.weekStartsSunday?.invoke() == true
    val firstDayOfWeek = if (sunday) DayOfWeek.SUNDAY.value else DayOfWeek.MONDAY.value
    val weekDays = remember(firstDayOfWeek) {
        (0 until DAYS_OF_WEEK)
            .map { DayOfWeek.of((firstDayOfWeek - 1 + it) % DAYS_OF_WEEK + 1) }
    }

    val days: List<LocalDate?> = if (weekView) {
        // the week holding the chosen day (or the 1st of the month shown)
        val anchor = selectedDate?.takeIf { it.year == selectedYearMonth.year && it.month == selectedYearMonth.month }
            ?: LocalDate(selectedYearMonth.year, selectedYearMonth.month, 1)
        val back = weekDays.indexOf(anchor.dayOfWeek.toJavaDayOfWeek())
        val start = anchor.toJavaLocalDate().minusDays(back.toLong())
        (0 until DAYS_OF_WEEK).map { start.plusDays(it.toLong()).toKotlinLocalDate() }
    } else {
        val empty = weekDays.indexOf(selectedYearMonth.firstDay.dayOfWeek.toJavaDayOfWeek())
        List(empty) { null } + (1..selectedYearMonth.numberOfDays).map { LocalDate(selectedYearMonth.year, selectedYearMonth.month, it) }
    }

    VerticalGrid(
        columns = SimpleGridCells.Fixed(DAYS_OF_WEEK),
        modifier = if (isMediumWidthWindow() && !isExpandedWidthWindow()) {
            Modifier.widthIn(max = 360.dp)
        } else {
            Modifier
        },
    ) {
        weekDays.fastForEach { item ->
            Text(
                text = item.getDisplayName(
                    TextStyle.NARROW,
                    Locale.getDefault(),
                ),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (mugi) 14.sp else FontSize,
                fontFamily = if (mugi) eu.kanade.presentation.components.MugiCinzel else null,
                color = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) androidx.compose.ui.graphics.Color(0xFFB9C7D6) else if (mugi) MugiCalendarColors.Ivory else androidx.compose.ui.graphics.Color.Unspecified,
            )
        }
        days.fastForEach { localDate ->
            if (localDate == null) {
                Box { }
            } else {
                CalendarDay(
                    date = localDate,
                    onDayClick = { onClickDay(localDate) },
                    events = events[localDate] ?: 0,
                    selected = localDate == selectedDate,
                    mugi = mugi,
                )
            }
        }
    }
}
