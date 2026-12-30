package eu.kanade.presentation.more

import eu.kanade.presentation.more.settings.mugiPlainCard
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import tachiyomi.presentation.core.components.MugiSwitch as Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.notification.MugiQuietHours
import eu.kanade.tachiyomi.data.notification.MugiUpdateCheckJob
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: every Read notification setting on one page (Read settings only; Watch has its own).
 * It only shows the app's existing settings in plain words; nothing here runs on its own.
 */
class MugiReadNotificationsScreen : Screen() {

    @Composable
    override fun Content() = eu.kanade.presentation.more.settings.MugiGlassPage { Page() }

    @Composable
    private fun Page() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        val bg = if (modern) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF140E09)
        val card = if (modern) eu.kanade.presentation.components.MugiIslandLook.Plain else Color(0xFF302116)
        val text = if (modern) eu.kanade.presentation.components.MugiScreenColors.Ivory else Color(0xFFF5D99A)
        val muted = if (modern) eu.kanade.presentation.components.MugiScreenColors.Secondary else Color(0xFFC8BAA5)
        val accent = eu.kanade.presentation.components.MugiScreenColors.Mark

        val lib = remember { Injekt.get<LibraryPreferences>() }
        val sec = remember { Injekt.get<SecurityPreferences>() }
        val interval by lib.autoUpdateInterval.collectAsState()
        val device by lib.autoUpdateDeviceRestrictions.collectAsState()
        val rules by lib.autoUpdateMangaRestrictions.collectAsState()
        val quietOn by MugiQuietHours.enabled.collectAsState()
        val from by MugiQuietHours.fromHour.collectAsState()
        val until by MugiQuietHours.untilHour.collectAsState()
        val extOn by MugiUpdateCheckJob.enabled.collectAsState()
        val hide by sec.hideNotificationContent.collectAsState()
        var pickInterval by remember { mutableStateOf(false) }
        var pickHour by remember { mutableStateOf<Preference<Int>?>(null) }

        fun hour(h: Int) = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"

        @Composable
        fun Line(title: String, value: String, onClick: () -> Unit) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, color = text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(value, color = muted, fontSize = 13.sp)
            }
        }

        @Composable
        fun Toggle(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = text, fontSize = 15.sp)
                    Text(sub, color = muted, fontSize = 12.sp)
                }
                Switch(checked = on, onCheckedChange = set, colors = SwitchDefaults.colors(checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(accent), checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(Color(0xFF2A1C02))))
            }
        }

        Column(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                eu.kanade.presentation.components.MugiTopCircle(eu.kanade.presentation.components.MugiTopAction(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, "Back") { navigator.pop() })
                Spacer(Modifier.width(12.dp))
                Text("Notifications", color = text, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            }
            Text("Reading only. Watch has its own.", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), state = tachiyomi.presentation.core.components.rememberToTopList(careful = true), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column(Modifier.padding(top = 10.dp).fillMaxWidth().mugiPlainCard(RoundedCornerShape(14.dp), card).padding(horizontal = 14.dp, vertical = 4.dp)) {
                        val wifi = LibraryPreferences.DEVICE_ONLY_ON_WIFI in device
                        Line(
                            "New chapters",
                            if (interval <= 0) "Off" else "Every ${if (interval % 24 == 0) "${interval / 24}d" else "${interval}h"}" + (if (wifi) " · Wi-Fi" else ""),
                        ) { pickInterval = true }
                        Line(
                            "Which books get checked",
                            buildList {
                                if (LibraryPreferences.MANGA_NON_READ in rules) add("started")
                                if (LibraryPreferences.MANGA_NON_COMPLETED in rules) add("not completed")
                                if (LibraryPreferences.MANGA_HAS_UNREAD in rules) add("caught up")
                            }.joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "All books" },
                        ) { navigator.push(SettingsScreen(SettingsScreen.Destination.Library)) }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(14.dp), card).padding(horizontal = 14.dp, vertical = 4.dp)) {
                        Toggle("Quiet hours", "New chapter alerts wait until morning", quietOn) { MugiQuietHours.enabled.set(it) }
                        if (quietOn) {
                            Line("Quiet from", hour(from)) { pickHour = MugiQuietHours.fromHour }
                            Line("Quiet until", hour(until)) { pickHour = MugiQuietHours.untilHour }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().mugiPlainCard(RoundedCornerShape(14.dp), card).padding(horizontal = 14.dp, vertical = 4.dp)) {
                        Toggle("Extension and plugin updates", "Tells you when an extension or novel plugin has an update", extOn) { MugiUpdateCheckJob.enabled.set(it) }
                        Toggle("Hide book names", "Notifications only say how many chapters are new", hide) { sec.hideNotificationContent.set(it) }
                        var suggest by remember { mutableStateOf(eu.kanade.presentation.reader.MugiChapterEndPrompt.enabled) }
                        Toggle("Suggest adding books", "At the end of a chapter, offer to add a book you're reading", suggest) {
                            eu.kanade.presentation.reader.MugiChapterEndPrompt.enabled = it; suggest = it
                        }
                    }
                }
                item { Box(Modifier.heightIn(min = 24.dp)) }
            }
        }

        if (pickInterval) {
            val options = listOf(0 to "Off", 12 to "Every 12 hours", 24 to "Every day", 48 to "Every 2 days", 72 to "Every 3 days", 168 to "Every week")
            AlertDialog(
                onDismissRequest = { pickInterval = false },
                title = { Text("Check for new chapters") },
                text = {
                    Column {
                        options.forEach { (h, name) ->
                            Text(
                                name, fontSize = 16.sp, fontWeight = if (h == interval) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(8.dp)).clickable {
                                    lib.autoUpdateInterval.set(h)
                                    LibraryUpdateJob.setupTask(context, h)
                                    pickInterval = false
                                }.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pickInterval = false }) { Text("Cancel") } },
            )
        }
        pickHour?.let { pref ->
            AlertDialog(
                onDismissRequest = { pickHour = null },
                title = { Text(if (pref === MugiQuietHours.fromHour) "Quiet from" else "Quiet until") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(24) { h ->
                            Text(
                                hour(h), fontSize = 16.sp,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable {
                                    pref.set(h); pickHour = null
                                }.padding(horizontal = 8.dp, vertical = 11.dp),
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pickHour = null }) { Text("Cancel") } },
            )
        }
    }
}
