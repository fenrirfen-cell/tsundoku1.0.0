package mihon.feature.upcoming.components.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tachiyomi.presentation.core.components.material.DISABLED_ALPHA
import kotlin.time.Clock

private const val MAX_EVENTS = 3

@Composable
fun CalendarDay(
    date: LocalDate,
    events: Int,
    onDayClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    mugi: Boolean = false,
) {
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    val gold = mihon.feature.upcoming.MugiUpcoming.Gold
    val ivory = mihon.feature.upcoming.MugiUpcoming.Ivory

    Box(
        modifier = modifier
            .then(
                when {
                    // Modern: the chosen day outlined in red, today in white; nothing is filled
                    eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && selected -> Modifier.border(BorderStroke(1.5.dp, gold), CircleShape)
                    eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && today == date -> Modifier.border(BorderStroke(1.dp, ivory.copy(alpha = 0.6f)), CircleShape)
                    // MugiVerse: the chosen day filled gold, today ringed in gold
                    mugi && selected -> Modifier
                        .clip(CircleShape)
                        .background(gold.copy(alpha = 0.9f))
                    mugi && today == date -> Modifier.border(BorderStroke(1.5.dp, gold), CircleShape)
                    selected -> Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    today == date -> Modifier.border(
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.onBackground,
                        ),
                        shape = CircleShape,
                    )
                    else -> Modifier
                },
            )
            .clip(shape = CircleShape)
            .clickable(onClick = onDayClick)
            .circleLayout(),
        contentAlignment = Alignment.Center,
    ) {
        val base = if (mugi) (if (selected) eu.kanade.presentation.components.mugiPickText(gold, mihon.feature.upcoming.MugiUpcoming.OnGold) else ivory) else MaterialTheme.colorScheme.onBackground
        Text(
            text = date.day.toString(),
            textAlign = TextAlign.Center,
            fontSize = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) 17.sp else if (mugi) 15.sp else 16.sp,
            color = if (date < today && !selected) base.copy(alpha = DISABLED_ALPHA) else base,
            fontWeight = FontWeight.SemiBold,
        )
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            // one clear dot: something should come that day
            if (events > 0 && !selected) Box(Modifier.offset(y = 15.dp).size(5.dp).clip(CircleShape).background(gold))
            return@Box
        }
        // release indicators under the date
        Row(Modifier.offset(y = 12.dp)) {
            val size = events.coerceAtMost(MAX_EVENTS)
            for (index in 0 until size) {
                CalendarIndicator(
                    index = index,
                    size = 56.dp,
                    color = if (mugi) (if (selected) mihon.feature.upcoming.MugiUpcoming.OnGold else gold) else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun Modifier.circleLayout() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)

    val currentHeight = placeable.height
    val currentWidth = placeable.width
    val newDiameter = maxOf(currentHeight, currentWidth)

    layout(newDiameter, newDiameter) {
        placeable.placeRelative(
            x = (newDiameter - currentWidth) / 2,
            y = (newDiameter - currentHeight) / 2,
        )
    }
}
