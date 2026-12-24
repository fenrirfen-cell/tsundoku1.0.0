package mihon.feature.upcoming.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.MugiCardWords
import eu.kanade.presentation.components.MugiGlowCover
import eu.kanade.presentation.manga.components.MangaCover
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.presentation.core.components.material.padding

private val UpcomingItemHeight = 96.dp

@Composable
fun UpcomingItem(
    upcoming: Manga,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
        MugiUpcomingItem(upcoming, onClick, modifier)
        return
    }
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .height(UpcomingItemHeight)
            .padding(
                horizontal = MaterialTheme.padding.medium,
                vertical = MaterialTheme.padding.small,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.large),
    ) {
        MangaCover.Book(
            modifier = Modifier.fillMaxHeight(),
            data = upcoming.asMangaCover(),
        )
        Text(
            modifier = Modifier.weight(1f),
            text = upcoming.title,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/**
 * MugiVerse: gold-bordered cover, serif title, how often it usually updates (from its own
 * history; no chapter number or time is shown because sources don't publish them) and a bell
 * for a reminder on the expected day.
 */
@Composable
private fun MugiUpcomingItem(
    upcoming: Manga,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gold = mihon.feature.upcoming.MugiUpcoming.Gold
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { mihon.feature.upcoming.UpcomingReminders.load(context) }
    val reminders by mihon.feature.upcoming.UpcomingReminders.ids.collectAsState()
    val on = upcoming.id in reminders
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        // the same card as in New and History (owner-approved mockup, Dec 24)
        eu.kanade.presentation.components.MugiGlowCard(
            modifier = modifier, onClick = onClick, label = "Open",
            picture = { MugiGlowCover(upcoming.asMangaCover()) },
        ) {
            MangaCover.Book(data = upcoming.asMangaCover(), shape = RoundedCornerShape(11.dp), modifier = Modifier.width(60.dp))
            MugiCardWords(upcoming.title) {
                val every = upcoming.fetchInterval.takeIf { it > 0 }
                eu.kanade.presentation.components.MugiCardLine(if (every == null) "Expected" else if (every == 1) "Usually every day" else "Usually every $every days")
            }
            eu.kanade.presentation.components.MugiRoundButton(if (on) Icons.Rounded.Notifications else Icons.Rounded.NotificationsNone, if (on) "Reminder on" else "Remind me", lit = on) {
                mihon.feature.upcoming.UpcomingReminders.toggle(context, upcoming.id, upcoming.title, upcoming.expectedNextUpdate?.toEpochMilliseconds())
            }
        }
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .height(84.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MangaCover.Book(
            modifier = Modifier
                .fillMaxHeight()
                // Modern: the clear glass rim on the cover; Voyage: its gold frame
                .then(
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier
                    else Modifier.border(1.dp, gold, RoundedCornerShape(4.dp)).padding(1.dp),
                ),
            data = upcoming.asMangaCover(),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = upcoming.title,
                fontFamily = eu.kanade.presentation.components.MugiPlayfair,
                fontWeight = FontWeight.Bold,
                color = mihon.feature.upcoming.MugiUpcoming.Ivory,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val every = upcoming.fetchInterval.takeIf { it > 0 }
            Text(
                text = if (every != null) "Expected · usually every ${if (every == 1) "day" else "$every days"}" else "Expected",
                color = androidx.compose.ui.graphics.Color(0xFFBFA77F),
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = if (on) Icons.Rounded.Notifications else Icons.Rounded.NotificationsNone,
            contentDescription = if (on) "Reminder on" else "Remind me",
            tint = gold,
            modifier = Modifier
                .clip(CircleShape)
                .clickable {
                    mihon.feature.upcoming.UpcomingReminders.toggle(
                        context,
                        upcoming.id,
                        upcoming.title,
                        upcoming.expectedNextUpdate?.toEpochMilliseconds(),
                    )
                }
                .padding(8.dp)
                .size(22.dp),
        )
    }
}
