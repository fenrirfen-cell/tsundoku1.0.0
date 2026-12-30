package eu.kanade.presentation.more.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatAlignLeft
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.more.MugiTileColor
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.widget.highlightBackground
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val Ink get() = MugiScreenColors.Ivory
private val Quiet get() = MugiScreenColors.Secondary
private val Panel = RoundedCornerShape(22.dp)

/** Inside a card (owner-approved pictures, Dec 29): the picture in front of a row. [choice]: its second line is what you picked, so it goes on the right. */
internal class MugiRowLook(val icon: ImageVector, val color: Color, val choice: Boolean)

/** Null outside the cards: every row then looks like it always did. */
internal val LocalMugiRow = compositionLocalOf<MugiRowLook?> { null }

/** Which picture and color a setting gets. By words in its name, else by what kind of row it is; pure (tested). */
internal object MugiSettingPicture {
    private val words: List<Pair<List<String>, ImageVector>> = listOf(
        // the rows to the reader's own pages
        listOf("all page settings", "all long strip") to Icons.AutoMirrored.Outlined.MenuBook,
        listOf("e-ink") to Icons.Outlined.Brightness6,
        listOf("opening and") to Icons.Outlined.PlayArrow,
        listOf("read aloud") to Icons.AutoMirrored.Outlined.VolumeUp,
        listOf("fixing") to Icons.Outlined.Code,
        listOf("colors and screen", "screen settings") to Icons.Outlined.Palette,
        listOf("language", "translat") to Icons.Outlined.Translate,
        listOf("wi-fi", "wifi", "restriction", "network", "dns", "proxy") to Icons.Outlined.Wifi,
        listOf("notif", "alert") to Icons.Outlined.Notifications,
        listOf("tts", "voice", "loud", "pitch", "speech", "volume") to Icons.AutoMirrored.Outlined.VolumeUp,
        listOf("auto-scroll", "auto scroll", "animat", "transition", "flip") to Icons.Outlined.PlayArrow,
        listOf("speed", "parallel", "concurrent", "delay", "interval", "duration") to Icons.Outlined.Speed,
        listOf("font", "text size", "lowercase") to Icons.Outlined.FormatSize,
        listOf("align", "indent", "spacing", "line height", "margin", "padding") to Icons.AutoMirrored.Outlined.FormatAlignLeft,
        listOf("skip", "next chapter", "download ahead") to Icons.Outlined.SkipNext,
        listOf("delete", "clear", "remove", "clean") to Icons.Outlined.Delete,
        listOf("download") to Icons.Outlined.Download,
        listOf("crop") to Icons.Outlined.Crop,
        listOf("zoom") to Icons.Outlined.ZoomIn,
        listOf("scale", "wide", "cutout") to Icons.Outlined.AspectRatio,
        listOf("split", "swap", "invert", "swipe", "rotate the", "rotate wide") to Icons.Outlined.SwapHoriz,
        listOf("rotation", "rotate") to Icons.Outlined.ScreenRotation,
        listOf("tap", "navigat", "long press", "selectable", "scroll") to Icons.Outlined.TouchApp,
        listOf("fullscreen") to Icons.Outlined.Fullscreen,
        listOf("bright", "flash", "black", "screen on") to Icons.Outlined.Brightness6,
        listOf("theme", "color", "background", "css") to Icons.Outlined.Palette,
        listOf("html", "javascript", "user agent", "webview", "log", "debug", "rendering") to Icons.Outlined.Code,
        listOf("cover", "image", "media") to Icons.Outlined.Image,
        listOf("sort", "order", "alphabet") to Icons.AutoMirrored.Outlined.Sort,
        listOf("categor", "tag", "badge") to Icons.AutoMirrored.Outlined.Label,
        listOf("time", "date", "update", "daily") to Icons.Outlined.CalendarMonth,
        listOf("backup", "restore", "position") to Icons.Outlined.Restore,
        listOf("battery", "charging") to Icons.Outlined.BatteryStd,
        listOf("lock", "secure", "biometric", "fingerprint") to Icons.Outlined.Lock,
        listOf("api key", "token", "password", "username") to Icons.Outlined.Key,
        listOf("url", "link", "server", "endpoint") to Icons.Outlined.Link,
        listOf("folder", "location", "directory") to Icons.Outlined.Folder,
        listOf("storage", "cache", "database") to Icons.Outlined.Storage,
        listOf("extension", "repositor", "source", "plugin") to Icons.Outlined.Extension,
        listOf("track", "sync") to Icons.Outlined.Sync,
        listOf("hide", "show", "incognito", "18") to Icons.Outlined.Visibility,
        listOf("site", "model", "engine", "provider") to Icons.Outlined.Language,
        listOf("library", "manga") to Icons.Outlined.Collections,
        listOf("page", "chapter", "read", "book", "novel") to Icons.AutoMirrored.Outlined.MenuBook,
    )
    private val colors = listOf(MugiTileColor.Blue, MugiTileColor.Purple, MugiTileColor.Green, MugiTileColor.Amber, MugiTileColor.Red, MugiTileColor.Gray)

    fun icon(title: String): ImageVector {
        val t = title.lowercase()
        return words.firstOrNull { (w, _) -> w.any { it in t } }?.second ?: if (t.isBlank()) Icons.Outlined.Settings else Icons.Outlined.Tune
    }

    /** Neighbours never have the same one. */
    fun color(at: Int): Color = colors[at.mod(colors.size)]
}

/** One card, or something that stands on the page by itself (theme pictures, panels, a note). */
internal class MugiSettingBlock(val name: String?, val items: List<Preference.PreferenceItem<*, *>>, val bare: Boolean, val start: Int)

/** Pure (tested): the page's settings as cards. Loose ones at the start get a card too; hidden ones are left out. */
internal fun mugiSettingBlocks(all: List<Preference>): List<MugiSettingBlock> {
    val out = mutableListOf<MugiSettingBlock>()
    var count = 0
    fun add(name: String?, items: List<Preference.PreferenceItem<*, *>>) {
        var first = true
        val run = mutableListOf<Preference.PreferenceItem<*, *>>()
        fun flush(bare: Boolean) {
            if (run.isEmpty()) return
            out += MugiSettingBlock(name.takeIf { first }, run.toList(), bare, count)
            count += run.size
            first = false
            run.clear()
        }
        items.filter { it.enabled }.forEach { item ->
            if (item is Preference.PreferenceItem.CustomPreference || item is Preference.PreferenceItem.InfoPreference) {
                flush(false); run += item; flush(true)
            } else {
                run += item
            }
        }
        flush(false)
    }
    val loose = mutableListOf<Preference.PreferenceItem<*, *>>()
    all.forEach { p ->
        when (p) {
            is Preference.PreferenceItem<*, *> -> loose += p
            is Preference.PreferenceGroup -> {
                add(null, loose); loose.clear()
                if (p.enabled) add(p.title, p.preferenceItems)
            }
        }
    }
    add(null, loose)
    return out
}

@Composable
internal fun MugiPartName(name: String) = Text(
    name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
)

/** The body of a card, and the picture in front of a row: clear glass, or what they were outside the glass look. */
internal fun Modifier.mugiSettingPanel(shape: Shape): Modifier =
    if (MugiGlass.settings) mugiGlass(shape) else clip(shape).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, shape)

/** The same for the older pages, which have a color of their own outside the glass look. */
internal fun Modifier.mugiPlainCard(shape: Shape, color: Color): Modifier =
    if (MugiGlass.settings) mugiGlass(shape) else clip(shape).background(color)

internal fun Modifier.mugiTileBody(shape: Shape, color: Color): Modifier =
    if (MugiGlass.settings) mugiGlassKey(shape) else clip(shape).background(color)

@Composable
internal fun MugiCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).mugiSettingPanel(Panel)) { content() }
}

@Composable
internal fun MugiCardLine() = Box(Modifier.fillMaxWidth().height(1.dp).background(MugiScreenColors.Line))

@Composable
internal fun MugiTile(icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(38.dp).mugiTileBody(RoundedCornerShape(11.dp), color), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
    }
}

/** Every settings page as cards. [top] stands above them (the big picture of a reader). */
@Composable
internal fun MugiPreferenceCards(items: List<Preference>, modifier: Modifier, contentPadding: PaddingValues, top: (@Composable () -> Unit)? = null) {
    val state = rememberLazyListState()
    val blocks = mugiSettingBlocks(items)
    val wanted = SearchableSettings.highlightKey
    if (wanted != null) {
        LaunchedEffect(Unit) {
            val i = blocks.indexOfFirst { b -> b.items.any { it.title == wanted } }
            if (i >= 0) {
                delay(500)
                state.animateScrollToItem(i + if (top != null) 1 else 0)
            }
            SearchableSettings.highlightKey = null
        }
    }
    LazyColumn(modifier.mugiFadeUnder(contentPadding.calculateTopPadding()), state = state, contentPadding = contentPadding, horizontalAlignment = Alignment.CenterHorizontally) {
        if (top != null) item(key = "top") { Box(Modifier.widthIn(max = 640.dp).fillMaxWidth()) { top() } }
        blocks.forEach { b ->
            item {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    if (b.name != null) MugiPartName(b.name) else Spacer(Modifier.height(10.dp))
                    if (b.bare) {
                        b.items.forEach { PreferenceItem(it, wanted) }
                    } else {
                        MugiCard {
                            b.items.forEachIndexed { i, p ->
                                if (i > 0) MugiCardLine()
                                val choice = p is Preference.PreferenceItem.ListPreference<*> || p is Preference.PreferenceItem.BasicListPreference || p is Preference.PreferenceItem.MultiSelectListPreference<*>
                                CompositionLocalProvider(LocalMugiRow provides MugiRowLook(p.icon ?: MugiSettingPicture.icon(p.title), MugiSettingPicture.color(b.start + i), choice)) {
                                    PreferenceItem(p, wanted)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "footer") { Spacer(Modifier.height(110.dp)) }
    }
}

/** The top of a settings page: back, the name in the middle, and what the page can do on the right. */
@Composable
internal fun MugiSettingsTop(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit) {
    // what you scroll goes away under the name instead of standing behind it
    val page = androidx.compose.material3.MaterialTheme.colorScheme.background
    val under = androidx.compose.ui.graphics.Brush.verticalGradient(0f to page, 0.82f to page.copy(alpha = 0.97f), 1f to page.copy(alpha = 0f))
    Box(Modifier.fillMaxWidth().then(if (MugiGlass.settings) Modifier else Modifier.background(under)).windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp)) {
        if (onBack != null) Box(Modifier.align(Alignment.CenterStart)) { MugiTopCircle(MugiTopAction(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)) }
        Text(
            title, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 60.dp).semantics { heading() },
        )
        Row(Modifier.align(Alignment.CenterEnd).then(if (MugiGlass.settings) Modifier.mugiGlass(CircleShape) else Modifier.clip(CircleShape).background(MugiIslandLook.Surface)), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

/** A slider in a card: its picture, name and value on one line, the bar under it. */
@Composable
internal fun MugiSliderRow(item: Preference.PreferenceItem.SliderPreference, look: MugiRowLook, onChange: (Int) -> Unit) {
    val first = item.valueRange.first
    val last = item.valueRange.last
    var held by remember { mutableStateOf<Float?>(null) }
    val step = (last - first).toFloat() / (item.steps + 1).coerceAtLeast(1)
    fun fit(v: Float): Int = if (step <= 0f) first else (first + ((v - first) / step).roundToInt() * step).roundToInt().coerceIn(first, last)
    val said = item.valueString.takeUnless { it.isNullOrEmpty() } ?: item.value.toString()
    Column(Modifier.fillMaxWidth().highlightBackground(LocalPreferenceHighlighted.current).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MugiTile(look.icon, look.color)
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(item.title, color = Ink, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                item.subtitle?.takeIf { it.isNotBlank() }?.let { Text(it, color = Quiet, fontSize = 13.sp, lineHeight = 17.sp) }
            }
            Text(said, color = MugiScreenColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        val accent = MugiScreenColors.Accent
        Slider(
            value = held ?: item.value.toFloat().coerceIn(first.toFloat(), last.toFloat()),
            onValueChange = { v -> held = v; fit(v).let { if (it != item.value) onChange(it) } },
            onValueChangeFinished = { held = null },
            valueRange = first.toFloat()..last.toFloat().coerceAtLeast(first + 1f),
            colors = SliderDefaults.colors(thumbColor = if (MugiGlass.light) accent else Color.White, activeTrackColor = accent, inactiveTrackColor = if (MugiGlass.settings) MugiGlass.track else Color.White.copy(alpha = 0.18f)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics { contentDescription = item.title; stateDescription = said },
        )
    }
}
