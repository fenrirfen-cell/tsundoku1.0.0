package eu.kanade.presentation.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopBar
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.components.mugiPick
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.library.SmartCategories
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.voyage.VoyageRead
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.core.common.Constants
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Modern Settings (owner-approved Dec 27): the Captain's Log card with this week's reading, three tiles you tap on and
 * off, then Settings and Your books. Every row of the old page is still here or one page further in.
 */

private val White = Color(0xFFF5F6F8)
private val Quiet = Color(0xFFB4B5BA)
private val Panel = RoundedCornerShape(20.dp)

internal object MugiTileColor {
    val Blue = Color(0xFF2B5D80)
    val Red = Color(0xFF8A3540)
    val Purple = Color(0xFF63478F)
    val Amber = Color(0xFF8C6026)
    val Green = Color(0xFF2C6B4B)
    val Gray = Color(0xFF4A4C53)
}

internal class MugiSettingRow(val title: String, val line: String?, val icon: ImageVector, val color: Color, val open: () -> Unit)

/** This week's reading: chapters on each day (Monday first), how many, for how long, and days in a row until now. */
internal data class MugiReadingWeek(val days: List<Int>, val today: Int, val chapters: Int, val minutes: Long, val inARow: Int)

/** [reads] = when a chapter was last read (ms) and how long it took. Nothing is counted from the future. */
internal fun mugiReadingWeek(reads: List<Pair<Long, Long>>, today: LocalDate, zone: ZoneId): MugiReadingWeek {
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    val byDay = reads.filter { it.first > 0L }.groupBy { Instant.ofEpochMilli(it.first).atZone(zone).toLocalDate() }
    val week = (0L..6L).map { byDay[monday.plusDays(it)].orEmpty() }
    // a day that has only begun doesn't break the row
    var day = if (byDay.containsKey(today)) today else today.minusDays(1)
    var row = 0
    while (byDay.containsKey(day)) { row++; day = day.minusDays(1) }
    return MugiReadingWeek(week.map { it.size }, today.dayOfWeek.value - 1, week.sumOf { it.size }, week.sumOf { d -> d.sumOf { it.second.coerceAtLeast(0L) } } / 60_000L, row)
}

@Composable
internal fun MugiSettingsHome(
    contentPadding: PaddingValues,
    downloadedOnly: Boolean,
    onDownloadedOnly: (Boolean) -> Unit,
    incognito: Boolean,
    onIncognito: (Boolean) -> Unit,
    onLog: (() -> Unit)?,
    onOffline: (() -> Unit)?,
) {
    val navigator = LocalNavigator.currentOrThrow
    val uri = LocalUriHandler.current
    var smart by remember { mutableStateOf(SmartCategories.enabled) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().mugiIslandPage(),
            state = tachiyomi.presentation.core.components.rememberToTopList(careful = true),
            contentPadding = contentPadding,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "title") {
                MugiTopBar(
                    title = "Settings",
                    left = MugiTopAction(Icons.Outlined.Search, "Search settings") { navigator.push(SettingsScreen(SettingsScreen.Destination.Search)) },
                    insets = false,
                    menu = { close ->
                        MugiMenuRow("Help", Icons.AutoMirrored.Outlined.HelpOutline) { close(); uri.openUri(Constants.URL_HELP) }
                        MugiMenuRow("About", Icons.Outlined.Info) { close(); navigator.push(SettingsScreen(SettingsScreen.Destination.About)) }
                    },
                )
            }
            if (onLog != null) item(key = "log") { LogCard(onLog) }
            item(key = "quick") {
                Row(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Tile(stringResource(MR.strings.label_downloaded_only), Icons.Outlined.Download, downloadedOnly, Modifier.weight(1f)) { onDownloadedOnly(!downloadedOnly) }
                    Tile("Incognito", ImageVector.vectorResource(R.drawable.ic_glasses_24dp), incognito, Modifier.weight(1f)) { onIncognito(!incognito) }
                    Tile("Smart Categories", Icons.Outlined.Layers, smart, Modifier.weight(1f)) { smart = !smart; SmartCategories.enabled = smart }
                }
            }
            item(key = "settings") {
                val open = { g: MugiReadSettingsGroup -> { navigator.push(MugiReadSettingsGroupScreen(g)) } }
                MugiSettingPart(
                    "Settings",
                    listOf(
                        MugiSettingRow("Library & Reader", "Pages, text, look and shelves", Icons.AutoMirrored.Outlined.MenuBook, MugiTileColor.Blue, open(MugiReadSettingsGroup.LibraryReader)),
                        MugiSettingRow("Privacy & Security", "Locks and private reading", Icons.Outlined.Shield, MugiTileColor.Red, open(MugiReadSettingsGroup.PrivacySecurity)),
                        MugiSettingRow("Sources & Tracking", "Extensions and trackers", Icons.Outlined.Layers, MugiTileColor.Purple, open(MugiReadSettingsGroup.SourcesTracking)),
                        MugiSettingRow("Notifications", "New chapters and quiet hours", Icons.Outlined.Notifications, MugiTileColor.Amber) { navigator.push(MugiReadNotificationsScreen()) },
                        MugiSettingRow("Data & App", "Downloads, backups and help", Icons.Outlined.Storage, MugiTileColor.Green, open(MugiReadSettingsGroup.DataApp)),
                    ),
                )
            }
            item(key = "books") {
                MugiSettingPart(
                    "Your books",
                    listOfNotNull(
                        MugiSettingRow("Reading Atlas", "Discovery, story paths, Companion", Icons.Outlined.Explore, MugiTileColor.Blue) { navigator.push(eu.kanade.presentation.more.atlas2.MugiAtlas2Screen()) },
                        MugiSettingRow("Organize My Library", "Suggested collections", Icons.Outlined.Layers, MugiTileColor.Purple) { navigator.push(MugiOrganizeLibraryScreen()) },
                        MugiSettingRow("Smart sorter", "Test run and unsure books", Icons.Outlined.FilterList, MugiTileColor.Green) { navigator.push(MugiSmartSorterScreen()) },
                        onOffline?.let { MugiSettingRow("Downloads", "What you can read offline", Icons.Outlined.Download, MugiTileColor.Amber, it) },
                    ),
                )
            }
            item(key = "footer") { MugiReadFooter() }
        }
        // a solid strip behind the clock so the list never shows under it while scrolling
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MugiIslandLook.base()))
    }
}

/** One settings page of the four: the same card with parts and rows, back and search at the top. */
@Composable
internal fun MugiSettingsPage(title: String, parts: List<Pair<String, List<MugiSettingRow>>>, padding: PaddingValues, after: Pair<String, @Composable () -> Unit>? = null) {
    val navigator = LocalNavigator.currentOrThrow
    LazyColumn(
        Modifier.fillMaxSize().mugiIslandPage(),
        state = tachiyomi.presentation.core.components.rememberToTopList(careful = true),
        contentPadding = padding, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "title") {
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Box(Modifier.align(Alignment.CenterStart)) { MugiTopCircle(MugiTopAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { navigator.pop() }) }
                Text(
                    title, color = White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 60.dp).semantics { heading() },
                )
                Box(Modifier.align(Alignment.CenterEnd)) {
                    MugiTopCircle(MugiTopAction(Icons.Outlined.Search, "Search settings") { navigator.push(SettingsScreen(SettingsScreen.Destination.Search)) })
                }
            }
        }
        parts.forEach { (name, rows) ->
            item(key = "p-$name") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MugiSettingPart(name, rows)
                    if (after?.first == name) Box(Modifier.widthIn(max = 640.dp)) { after.second() }
                }
            }
        }
        item(key = "footer") { Spacer(Modifier.height(120.dp)) }
    }
}

@Composable
private fun MugiSettingPart(name: String, rows: List<MugiSettingRow>) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp)) {
        Text(name, color = White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp).semantics { heading() })
        Column(Modifier.fillMaxWidth().clip(Panel).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, Panel)) {
            rows.forEachIndexed { i, r ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = r.open).heightIn(min = 66.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(r.color), contentAlignment = Alignment.Center) {
                        Icon(r.icon, contentDescription = null, tint = White, modifier = Modifier.size(21.dp))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(r.title, color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        if (r.line != null) Text(r.line, color = Quiet, fontSize = 13.sp, lineHeight = 17.sp)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF8E9096), modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** A tile that is on is outlined in red, like every picked thing. */
@Composable
private fun Tile(name: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val accent = MugiScreenColors.Accent
    Column(
        modifier.fillMaxHeight().heightIn(min = 108.dp).mugiPick(on, shape, accent, MugiIslandLook.Surface)
            .then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, shape))
            .clickable(role = Role.Switch, onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = if (on) "On" else "Off" }
            .padding(13.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (on) accent else White, modifier = Modifier.size(24.dp))
        Spacer(Modifier.weight(1f).heightIn(min = 10.dp))
        Text(name, color = White, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(if (on) "On" else "Off", color = if (on) accent else Quiet, fontSize = 13.sp)
    }
}

/** The Captain's Log: this week's reading at a glance. Without reading this week, or in the Private Library, only the name. */
@Composable
private fun LogCard(onClick: () -> Unit) {
    val private = MugiIslandLook.secretNow()
    val week by produceState<MugiReadingWeek?>(null, private) {
        value = if (private) null else withContext(Dispatchers.IO) {
            // private books are already left out here, and everything is while Read is locked
            runCatching { mugiReadingWeek(VoyageRead.snapshot().history.map { it.readAt to it.durationMs }, LocalDate.now(), ZoneId.systemDefault()) }.getOrNull()
        }
    }
    val w = week?.takeIf { it.chapters > 0 }
    Row(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(Panel).background(MugiIslandLook.Surface)
            .border(1.dp, MugiIslandLook.Rim, Panel).clickable(role = Role.Button, onClickLabel = "Open Captain's Log", onClick = onClick)
            .heightIn(min = 84.dp).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Captain's Log", color = if (w == null) White else Quiet, fontSize = if (w == null) 20.sp else 13.sp, fontWeight = FontWeight.SemiBold)
            if (w == null) {
                Text("Streaks, stats and bounties", color = Quiet, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            } else {
                val time = if (w.minutes >= 60) "${w.minutes / 60}h ${w.minutes % 60}m" else if (w.minutes > 0) "${w.minutes}m" else null
                val chapters = if (w.chapters == 1) "1 chapter" else "${w.chapters} chapters"
                Text(
                    if (w.inARow >= 2) "${w.inARow} reading days in a row" else "$chapters this week",
                    color = White, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp, bottom = 3.dp),
                )
                val line = if (w.inARow >= 2) listOfNotNull("$chapters this week", time).joinToString(", ") else time?.let { "$it of reading" }
                if (line != null) Text(line, color = Quiet, fontSize = 14.sp)
            }
        }
        if (w == null) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF8E9096), modifier = Modifier.size(22.dp))
        } else {
            val most = w.days.max().coerceAtLeast(1)
            Row(
                Modifier.padding(start = 14.dp).semantics { contentDescription = "This week, Monday to Sunday: ${w.days.joinToString(", ")} chapters" },
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom,
            ) {
                w.days.forEachIndexed { i, n ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.width(11.dp).height((5 + 39 * n / most).dp).clip(CircleShape)
                                .background(if (i == w.today) MugiScreenColors.Accent else if (n > 0) Color(0x80F5F6F8) else Color(0x26F5F6F8)),
                        )
                        Text("MTWTFSS"[i].toString(), color = Quiet, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                }
            }
        }
    }
}
