package mihon.feature.upcoming

import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.components.mugiPickText
import eu.kanade.presentation.components.mugiIslandPage
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiCinzel
import eu.kanade.presentation.components.MugiPlayfair
import eu.kanade.tachiyomi.EmbeddedHost

internal object MugiUpcoming {
    private val modern get() = EmbeddedHost.isMugiModern
    // theme accent: ice blue in Modern, gold in Voyage (pirate)
    val Gold: Color get() = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFD4AF65)
    val BrightGold: Color get() = if (modern) eu.kanade.presentation.components.MugiAccent.now else Color(0xFFF2D592)
    val Ivory: Color get() = if (modern) Color(0xFFF5F6F8) else Color(0xFFF5E8D0)
    val Walnut: Color get() = if (modern) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF1A100A)
    val Muted: Color get() = if (modern) Color(0xFFB4B5BA) else Color(0xFFBFA77F)
    val Ink: Color get() = if (modern) Color(0xFF2A0508) else Color(0xFF3A2410)
    /** Text / icons on a filled accent: dark ink on ice blue, dark brown on gold. */
    val OnGold: Color get() = if (modern) Color(0xFF2A0508) else Color(0xFF2A1A08)
}

/** Read's Upcoming in the MugiVerse look: dark walnut with a faint plank texture, gold accents. */
@Composable
internal fun MugiUpcomingTheme(content: @Composable () -> Unit) {
    if (!EmbeddedHost.isMugi) {
        content()
        return
    }
    val c = MugiUpcoming
    val scheme = MaterialTheme.colorScheme.copy(
        primary = c.Gold,
        onPrimary = c.OnGold,
        secondary = c.Gold,
        background = if (EmbeddedHost.isMugiModern) Color.Transparent else c.Walnut,
        onBackground = c.Ivory,
        surface = c.Walnut,
        onSurface = c.Ivory,
        surfaceVariant = if (EmbeddedHost.isMugiModern) eu.kanade.presentation.components.MugiIslandLook.Surface else Color(0xFF24160D),
        onSurfaceVariant = c.Muted,
        surfaceContainer = if (EmbeddedHost.isMugiModern) eu.kanade.presentation.components.MugiIslandLook.Surface else Color(0xFF24160D),
    )
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        // Modern (owner Dec 18): the Library home's island-lit page
        Box(Modifier.fillMaxSize().then(if (EmbeddedHost.isMugiModern) Modifier.mugiIslandPage() else Modifier.background(c.Walnut))) {
            // the plank wall is Voyage's; Modern stays matte near-black
            if (!EmbeddedHost.isMugiModern && EmbeddedHost.showDecorations?.invoke() != false) {
                Image(
                    painterResource(eu.kanade.tachiyomi.R.drawable.quarters_plank_wall),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.18f,
                    modifier = Modifier.matchParentSize(),
                )
            }
            content()
        }
    }
}

/** Month / Week and All / My Library, in one compact row under the calendar. */
@Composable
internal fun UpcomingViewSwitches(
    weekView: Boolean,
    startedOnly: Boolean,
    onWeekView: (Boolean) -> Unit,
    onStartedOnly: (Boolean) -> Unit,
    mugi: Boolean,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Segmented(listOf("Month", "Week"), if (weekView) 1 else 0, mugi) { onWeekView(it == 1) }
        Spacer(Modifier.weight(1f))
        Segmented(listOf("All", "My Library"), if (startedOnly) 1 else 0, mugi) { onStartedOnly(it == 1) }
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, mugi: Boolean, onSelect: (Int) -> Unit) {
    val accent = if (mugi) MugiUpcoming.Gold else MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .clip(CircleShape)
            .then(
                // Modern: a glass segmented capsule (filled ice blue with dark text when on)
                if (mugi && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier.background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, CircleShape)
                else Modifier.border(1.dp, accent.copy(alpha = 0.6f), CircleShape),
            )
            .padding(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Text(
                label,
                color = if (on) (if (mugi) mugiPickText(accent, MugiUpcoming.OnGold) else MaterialTheme.colorScheme.onPrimary) else (if (mugi) MugiUpcoming.Ivory else MaterialTheme.colorScheme.onSurface),
                fontSize = 13.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier
                    .mugiPick(on, CircleShape, accent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

/** A day's heading on the supplied parchment scroll, with the count in a red seal. */
@Composable
internal fun MugiDateBanner(label: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.heightIn(min = 30.dp).widthIn(min = 112.dp).wrapContentWidth(),
            contentAlignment = Alignment.Center,
        ) {
            // Voyage: the parchment banner; Modern: a plain ice-blue pill (dark text)
            if (EmbeddedHost.isMugiModern) {
                Box(Modifier.matchParentSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(MugiUpcoming.Gold))
            } else Image(
                painterResource(eu.kanade.tachiyomi.R.drawable.upcoming_date_banner),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize(),
            )
            Text(
                label,
                color = MugiUpcoming.Ink,
                fontFamily = MugiPlayfair,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.size(6.dp))
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFB3262E)).border(1.dp, MugiUpcoming.Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$count", color = MugiUpcoming.Ivory, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The toolbar title in antique gold serif. */
@Composable
internal fun MugiUpcomingTitle(text: String) {
    Text(text, color = MugiUpcoming.BrightGold, fontFamily = MugiPlayfair, fontWeight = FontWeight.Bold, fontSize = 24.sp, maxLines = 1)
}

/** Thin gold rule between releases. */
@Composable
internal fun MugiUpcomingDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 84.dp, end = 16.dp).height(1.dp).background(MugiUpcoming.Gold.copy(alpha = 0.25f)))
}
