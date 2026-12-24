package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PreferenceGroupHeader(title: String) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp, top = 14.dp),
    ) {
        val mugi = eu.kanade.presentation.more.settings.LocalMugiReadSettings.current
        if (mugi && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            Text(
                text = title, color = eu.kanade.presentation.more.settings.MugiReadSettingsColors.ReadGold,
                modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
            )
            return@Box
        }
        Text(
            text = title,
            color = if (mugi) eu.kanade.presentation.more.settings.MugiReadSettingsColors.Gold else MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
            style = if (mugi) {
                MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = eu.kanade.presentation.components.MugiCinzel,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    letterSpacing = androidx.compose.ui.unit.TextUnit(0.8f, androidx.compose.ui.unit.TextUnitType.Sp),
                )
            } else {
                MaterialTheme.typography.bodyMedium
            },
        )
        if (mugi) {
            // a subtle gold rule under each heading
            androidx.compose.foundation.layout.Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = PrefsHorizontalPadding)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(eu.kanade.presentation.more.settings.MugiReadSettingsColors.Gold.copy(alpha = 0.3f)),
            )
        }
    }
}
