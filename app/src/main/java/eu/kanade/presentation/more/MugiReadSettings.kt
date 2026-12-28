package eu.kanade.presentation.more

import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.components.mugiIslandPage
import androidx.compose.ui.semantics.heading
import eu.kanade.presentation.components.mugiReadGlassPanel
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.drawPillSlices
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsScreen
import kotlinx.coroutines.launch
import tachiyomi.core.common.Constants
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/*
 * MugiVerse Read settings: Captain's Log plaque, Private Library + Offline Voyage, the two quick
 * switches, then four categories (each opens a short list of the existing settings pages), footer.
 * Every existing setting stays reachable; only the first screen changes.
 */

internal object MugiReadSettingsColors {
    // Voyage: walnut glass and gold; Modern: graphite cards with Read's amber
    private val m get() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val Background get() = if (m) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF140E09)
    val Glass get() = if (m) eu.kanade.presentation.components.MugiIslandLook.Surface else Color(0xFF302116)
    val LightGlass get() = if (m) eu.kanade.presentation.components.MugiIslandLook.SurfaceHigh else Color(0xFF48321D)
    val Gold get() = if (m) eu.kanade.presentation.components.MugiIslandLook.Rim else Color(0xFFC79B50)
    val Text get() = if (m) Color(0xFFF5F6F8) else Color(0xFFF5D99A)
    val Secondary get() = if (m) Color(0xFFB4B5BA) else Color(0xFFC8BAA5)
    val SwitchOn get() = if (m) Color(0xFFFF5C63) else Color(0xFFD9A441)
    val SwitchOff get() = if (m) Color(0xFF313133) else Color(0xFF493721)
}
private val readSerif get() = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) FontFamily.Default else FontFamily.Serif

private val C = MugiReadSettingsColors

private fun reduceMotion(context: android.content.Context): Boolean =
    runCatching {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

/** Card press: 0.98 squeeze (not when animations are off) and a light haptic tick. */
@Composable
private fun Modifier.mugiPress(label: String, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val context = LocalContext.current
    val scale by animateFloatAsState(if (pressed && !reduceMotion(context)) 0.98f else 1f, tween(120), label = "press")
    val haptic = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClickLabel = label) {
            runCatching { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
            onClick()
        }
}

/** The four Read settings categories. */
enum class MugiReadSettingsGroup(val title: String, val subtitle: String, val icon: ImageVector) {
    LibraryReader("Library & Reader", "Categories, reader & layout", Icons.AutoMirrored.Outlined.MenuBook),
    PrivacySecurity("Privacy & Security", "Locks & private reading", Icons.Outlined.Shield),
    SourcesTracking("Sources & Tracking", "Manga, novels & trackers", Icons.Outlined.Layers),
    DataApp("Data & App", "Downloads, backups & help", Icons.Outlined.Storage),
}

/** The first Read settings screen (shown in place of the old More list in MugiVerse). */
@Composable
fun MugiReadSettingsHome(
    contentPadding: PaddingValues,
    downloadedOnly: Boolean,
    onDownloadedOnlyChange: (Boolean) -> Unit,
    incognitoMode: Boolean,
    onIncognitoModeChange: (Boolean) -> Unit,
    onLog: (() -> Unit)?,
    onOffline: (() -> Unit)?,
    onVault: () -> Unit,
    onPrivacy: () -> Unit = onVault,
) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        MugiSettingsHome(contentPadding, downloadedOnly, onDownloadedOnlyChange, incognitoMode, onIncognitoModeChange, onLog, onOffline)
        return
    }
    val navigator = LocalNavigator.currentOrThrow
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().then(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier.mugiIslandPage() else Modifier.background(C.Background).mugiMapBackground()),
        state = tachiyomi.presentation.core.components.rememberToTopList(careful = true),
        contentPadding = contentPadding,
    ) {
        item(key = "title") {
            val search = { navigator.push(SettingsScreen(SettingsScreen.Destination.Search)) }
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                eu.kanade.presentation.components.MugiTopBar(
                    title = "Settings",
                    left = eu.kanade.presentation.components.MugiTopAction(Icons.Rounded.Search, "Search settings", search),
                    insets = false,
                )
            } else {
                MugiReadSettingsTitle(title = "Settings", onBack = null, search)
            }
        }
        if (onLog != null) {
            item(key = "log") { CaptainsLogPlaque(onLog) }
        }
        item(key = "shortcuts") {
            // Narrow screens (phones, Fold cover): the two shortcuts stack, so names never get cut off.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
                val stacked = maxWidth < 480.dp
                val cards: @Composable (Modifier) -> Unit = { cardMod ->
                    // The old Private Library shortcut now opens Read privacy (books stay in the one library).
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                        ShortcutCard("Read privacy", cardMod, onPrivacy, subtitle = "Access & auto-lock") {
                            Icon(Icons.Outlined.Shield, null, tint = Color(0xFFFF5C63), modifier = Modifier.size(28.dp))
                        }
                    } else {
                        ShortcutCard("Private Library", cardMod, onPrivacy) {
                            LockedCabinet(Modifier.size(width = 50.dp, height = 56.dp))
                        }
                    }
                    if (onOffline != null) {
                        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                            ShortcutCard("Downloads", cardMod, onOffline, subtitle = "Offline reading") {
                                Icon(Icons.Outlined.Download, null, tint = Color(0xFFFF5C63), modifier = Modifier.size(28.dp))
                            }
                        } else {
                            ShortcutCard("Offline Voyage", cardMod, onOffline) {
                                Image(painterResource(R.drawable.mugi_chest_icon), null, Modifier.size(width = 58.dp, height = 40.dp), contentScale = ContentScale.Fit)
                            }
                        }
                    }
                }
                if (stacked) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { cards(Modifier.fillMaxWidth()) }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { cards(Modifier.weight(1f)) }
                }
            }
        }
        // App Style: Modern or Voyage for the whole app (same setting as in Watch's Settings)
        if (eu.kanade.tachiyomi.EmbeddedHost.setMugiModern != null && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) item(key = "app-style") {
            // Modern: heading and description first, then the two looks beneath (nothing overlaps)
            MugiAppStyleCard("Choose the look and feel of your Library.", Modifier.padding(horizontal = 16.dp, vertical = 5.dp))
        } else if (eu.kanade.tachiyomi.EmbeddedHost.setMugiModern != null) item(key = "app-style") {
            GlassPanel(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Palette, contentDescription = null, tint = C.Text, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("App Style", color = C.Text, fontSize = 16.sp, maxLines = 1, softWrap = false)
                        Text(if (eu.kanade.tachiyomi.EmbeddedHost.voyageLocked()) "Modern only for now" else "Voyage: under construction", color = Color(0xFF91A0AE), fontSize = 12.sp, maxLines = 1)
                    }
                    val shape = RoundedCornerShape(18.dp)
                    Row(Modifier.clip(shape).border(1.dp, C.Gold, shape)) {
                        listOf("Modern" to true, "Voyage" to false).forEach { (label, value) ->
                            val on = modern == value
                            if (!value && eu.kanade.tachiyomi.EmbeddedHost.voyageLocked()) {
                                // Voyage is visible but locked until Modern is approved
                                Row(
                                    Modifier.heightIn(min = 36.dp).padding(horizontal = 10.dp)
                                        .semantics(mergeDescendants = true) { contentDescription = "Voyage, locked, coming soon" },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = C.Secondary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Voyage", color = C.Secondary, fontSize = 14.sp, maxLines = 1, softWrap = false)
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        "Coming soon", color = C.Text, fontSize = 10.sp, maxLines = 1, softWrap = false,
                                        modifier = Modifier.clip(RoundedCornerShape(50)).background(eu.kanade.presentation.components.MugiReadGlass.Smoke)
                                            .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, RoundedCornerShape(50)).padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                return@forEach
                            }
                            Box(
                                Modifier.heightIn(min = 36.dp).mugiPick(on, shape, Color(0xFFFF5C63), Color.Transparent)
                                    .clickable(role = Role.Tab, onClickLabel = label) { eu.kanade.tachiyomi.EmbeddedHost.setMugiModern?.invoke(value) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(if (on) "✓ $label" else label, color = if (on) eu.kanade.presentation.components.mugiPickText(Color(0xFFFF5C63), Color(0xFF0A0A0B)) else C.Text, fontSize = 14.sp, maxLines = 1, softWrap = false, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
                        }
                    }
                }
            }
        }
        item(key = "quick") {
            GlassPanel(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                QuickSwitch(
                    title = stringResource(MR.strings.label_downloaded_only),
                    icon = Icons.Outlined.Download,
                    checked = downloadedOnly,
                    onCheckedChange = onDownloadedOnlyChange,
                )
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(C.Gold.copy(alpha = 0.22f)))
                // Smart Categories: suggest a collection when you save a new book (on by default)
                var smart by remember { androidx.compose.runtime.mutableStateOf(eu.kanade.tachiyomi.data.library.SmartCategories.enabled) }
                QuickSwitch(
                    title = "Smart Categories",
                    icon = Icons.Outlined.Layers,
                    checked = smart,
                    onCheckedChange = { smart = it; eu.kanade.tachiyomi.data.library.SmartCategories.enabled = it },
                )
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(C.Gold.copy(alpha = 0.22f)))
                QuickSwitch(
                    title = stringResource(MR.strings.pref_incognito_mode),
                    icon = ImageVector.vectorResource(R.drawable.ic_glasses_24dp),
                    checked = incognitoMode,
                    onCheckedChange = onIncognitoModeChange,
                )
            }
        }
        // Organize My Library: optional, preview first, never automatic
        item(key = "organize") {
            GlassPanel(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                CategoryRow("Organize My Library", "Suggested collections for books you already have", Icons.Outlined.Layers) {
                    navigator.push(MugiOrganizeLibraryScreen())
                }
                // Reading Atlas: regular Library only (the Secret Library is never read for it)
                CategoryRow("Reading Atlas", "Discovery, Story Paths, Expedition and Companion", Icons.Outlined.Layers) {
                    navigator.push(eu.kanade.presentation.more.atlas2.MugiAtlas2Screen())
                }
                // the previous design, kept reachable until Reading Atlas 2.0 is approved
                CategoryRow("Classic Atlas", "The previous Reading Atlas layout", Icons.Outlined.Layers) {
                    navigator.push(MugiReadingAtlasScreen())
                }
                CategoryRow("Smart sorter", "Test run, unsure books and where answers come from", Icons.Outlined.Layers) {
                    navigator.push(MugiSmartSorterScreen())
                }
                CategoryRow("Notifications", "New chapters, quiet hours and update alerts", Icons.Outlined.Layers) {
                    navigator.push(MugiReadNotificationsScreen())
                }
            }
        }
        MugiReadSettingsGroup.entries.forEach { g ->
            item(key = "group-${g.name}") {
                GlassPanel(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                    CategoryRow(g.title, g.subtitle, g.icon) { navigator.push(MugiReadSettingsGroupScreen(g)) }
                }
            }
        }
        item(key = "footer") { MugiReadFooter() }
    }
    // a solid strip behind the clock so the list never shows under it while scrolling
    androidx.compose.foundation.layout.Spacer(
        Modifier.fillMaxWidth()
            .windowInsetsTopHeight(androidx.compose.foundation.layout.WindowInsets.statusBars)
            .background(C.Background),
    )
    }
}

/** One category's list: links into the existing settings pages (nothing is moved or removed). */
class MugiReadSettingsGroupScreen(private val group: MugiReadSettingsGroup) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val uriHandler = LocalUriHandler.current
        val context = LocalContext.current
        val rows: List<Triple<String, ImageVector, () -> Unit>> = when (group) {
            MugiReadSettingsGroup.LibraryReader -> listOf(
                Triple("Categories", Icons.AutoMirrored.Outlined.Label) { navigator.push(CategoryScreen()) },
                Triple("Library", Icons.Outlined.Book) { navigator.push(SettingsScreen(SettingsScreen.Destination.Library)) },
                Triple("Reader (manga)", Icons.AutoMirrored.Outlined.MenuBook) { navigator.push(SettingsScreen(SettingsScreen.Destination.Reader)) },
                Triple("Reader (novels)", Icons.Outlined.Tune) { navigator.push(SettingsScreen(SettingsScreen.Destination.NovelReader)) },
                Triple("Appearance & layout", Icons.Outlined.Palette) { navigator.push(SettingsScreen(SettingsScreen.Destination.Appearance)) },
                Triple("Reading statistics", Icons.Outlined.QueryStats) { navigator.push(StatsScreen()) },
            )
            MugiReadSettingsGroup.PrivacySecurity -> listOf(
                Triple("Read privacy", Icons.Outlined.Shield) { navigator.push(eu.kanade.presentation.vault.ReadPrivacySettingsScreen()) },
                Triple("App lock & security", Icons.Outlined.Lock) { navigator.push(SettingsScreen(SettingsScreen.Destination.Security)) },
            )
            MugiReadSettingsGroup.SourcesTracking -> listOf(
                Triple("Manga & novel sources", Icons.Outlined.Extension) { navigator.popUntilRoot(); openSourcesTab() },
                Triple("Browse & extensions", Icons.Outlined.Explore) { navigator.push(SettingsScreen(SettingsScreen.Destination.Browse)) },
                Triple("Tracking", Icons.Outlined.Sync) { eu.kanade.presentation.more.settings.screen.MugiSharedTrackers.openTrackers { navigator.push(SettingsScreen(SettingsScreen.Destination.Tracking)) } },
                Triple("Translation and more", Icons.Outlined.Translate) { navigator.push(SettingsScreen()) },
            )
            MugiReadSettingsGroup.DataApp -> listOf(
                Triple("Download queue", Icons.Outlined.CloudDownload) { navigator.push(DownloadQueueScreen()) },
                Triple("Downloads (manga)", Icons.Outlined.Download) { navigator.push(SettingsScreen(SettingsScreen.Destination.Downloads)) },
                Triple("Downloads (novels)", Icons.Outlined.Download) { navigator.push(SettingsScreen(SettingsScreen.Destination.NovelDownloads)) },
                Triple("Data, storage & backup", Icons.Outlined.Storage) { navigator.push(SettingsScreen(SettingsScreen.Destination.DataAndStorage)) },
                Triple("Storage cleanup", Icons.Outlined.Storage) { navigator.push(eu.kanade.presentation.library.components.FenrirStorageScreen()) },
                Triple("All app settings", Icons.Outlined.Settings) { navigator.push(SettingsScreen()) },
                Triple("Advanced", Icons.Outlined.Tune) { navigator.push(SettingsScreen(SettingsScreen.Destination.Advanced)) },
                Triple("Help", Icons.AutoMirrored.Outlined.HelpOutline) { uriHandler.openUri(Constants.URL_HELP) },
                Triple("About, updates & acknowledgements", Icons.Outlined.Info) { navigator.push(SettingsScreen(SettingsScreen.Destination.About)) },
            )
        }
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            // the same rows in parts, each with a word about what's behind it
            val byName = rows.associate { it.first to (it.second to it.third) }
            fun row(name: String, line: String?, color: Color, title: String = name, icon: ImageVector? = null) =
                MugiSettingRow(title, line, icon ?: byName.getValue(name).first, color, byName.getValue(name).second)
            val T = MugiTileColor
            val parts: List<Pair<String, List<MugiSettingRow>>> = when (group) {
                MugiReadSettingsGroup.LibraryReader -> listOf(
                    "Reading" to listOf(
                        row("Reader (manga)", "Page layout, direction, crop", T.Blue, "Manga reader"),
                        row("Reader (novels)", "Text, font, colors, voices", T.Purple, "Novel reader"),
                    ),
                    "Look" to listOf(row("Appearance & layout", "Theme, dates and layout", T.Amber)),
                    "Library" to listOf(
                        row("Categories", "Your shelves", T.Green),
                        row("Library", "Updates, badges, swipes", T.Blue),
                        row("Reading statistics", "All your numbers", T.Purple),
                        MugiSettingRow("Classic Atlas", "The older Atlas", Icons.Outlined.Explore, T.Gray) { navigator.push(MugiReadingAtlasScreen()) },
                    ),
                )
                MugiReadSettingsGroup.PrivacySecurity -> listOf(
                    "Privacy" to listOf(
                        row("Read privacy", "Private Library, closed Library, auto-lock", T.Red),
                        row("App lock & security", "Fingerprint and screenshots", T.Gray),
                    ),
                )
                MugiReadSettingsGroup.SourcesTracking -> listOf(
                    "Sources" to listOf(
                        row("Manga & novel sources", "Turn on, pin and update", T.Purple),
                        row("Browse & extensions", "Repositories and browsing", T.Blue),
                    ),
                    "Connected" to listOf(
                        row("Tracking", "AniList, MyAnimeList and more", T.Green),
                        row("Translation and more", "Every other setting", T.Gray),
                    ),
                )
                MugiReadSettingsGroup.DataApp -> listOf(
                    "Downloads" to listOf(
                        row("Download queue", "What's downloading now", T.Amber),
                        row("Downloads (manga)", "Where, when and how many", T.Blue, "Manga downloads"),
                        row("Downloads (novels)", "Where, when and how many", T.Purple, "Novel downloads"),
                    ),
                    "Data" to listOf(
                        row("Data, storage & backup", "Backups, sync and space", T.Green, "Storage & backup"),
                        row("Storage cleanup", "Free up space", T.Gray),
                    ),
                    "App" to listOf(
                        row("All app settings", "The full list", T.Gray),
                        row("Advanced", "For fixing things", T.Red),
                        row("Help", null, T.Blue),
                        row("About, updates & acknowledgements", null, T.Purple, "About and updates"),
                    ),
                )
            }
            androidx.compose.material3.Scaffold(containerColor = C.Background) { padding ->
                MugiSettingsPage(
                    group.title, parts, padding,
                    after = if (group == MugiReadSettingsGroup.LibraryReader && eu.kanade.tachiyomi.EmbeddedHost.setMugiModern != null) {
                        "Look" to { MugiAppStyleCard("Choose the look and feel of your Library.", Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) }
                    } else null,
                )
            }
            return
        }
        androidx.compose.material3.Scaffold(containerColor = C.Background) { padding ->
            LazyColumn(Modifier.fillMaxSize().then(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier.mugiIslandPage() else Modifier.mugiMapBackground()), state = tachiyomi.presentation.core.components.rememberToTopList(careful = true), contentPadding = padding) {
                item(key = "title") { MugiReadSettingsTitle(title = group.title, onBack = { navigator.pop() }, onSearch = null) }
                item(key = "rows") {
                    GlassPanel(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                        rows.forEachIndexed { i, (title, icon, onClick) ->
                            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(C.Gold.copy(alpha = 0.22f)))
                            CategoryRow(title, null, icon, onClick)
                        }
                    }
                }
                item(key = "footer") { Spacer(Modifier.height(120.dp)) }
            }
        }
    }
}

/** Read's Browse tab on its extension list (same as the old "Sources" row). */
private fun openSourcesTab() {
    kotlinx.coroutines.MainScope().launch {
        eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.Browse(toExtensions = true))
    }
}

/** Faint nautical map behind everything (the Read cabin's map, kept dark for reading). */
@Composable
private fun Modifier.mugiMapBackground(): Modifier = this.drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color(0x332A1A0C), Color.Transparent)))
}

@Composable
private fun MugiReadSettingsTitle(title: String, onBack: (() -> Unit)?, onSearch: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back", onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = C.Gold)
            }
        }
        Text(
            title,
            color = C.Text,
            fontSize = if (onBack == null) 28.sp else 22.sp,
            fontFamily = readSerif,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        if (onSearch != null) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Search settings", onClick = onSearch),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search settings", tint = C.Text, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun CaptainsLogPlaque(onClick: () -> Unit) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        GlassPanel(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
            CategoryRow("Captain's Log", "Streaks, stats & bounties", Icons.AutoMirrored.Outlined.MenuBook, onClick)
        }
        return
    }
    val plaque = ImageBitmap.imageResource(R.drawable.quarters_plaque)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .heightIn(min = 84.dp)
            .drawBehind { drawPillSlices(plaque) }
            .mugiPress("Open Captain's Log", onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.mugi_sailing_ship), null, Modifier.size(64.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(1.dp).height(44.dp).background(C.Gold.copy(alpha = 0.7f)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Captain's Log", color = C.Text, fontSize = 22.sp, fontFamily = readSerif, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("Streaks, stats & bounties", color = C.Secondary, fontSize = 13.sp, maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = C.Gold, modifier = Modifier.size(26.dp))
    }
}

/** The Private Library's own doors with its padlock (not the treasure chest). */
@Composable
private fun LockedCabinet(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.vault_door_left), null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.FillBounds)
            Image(painterResource(R.drawable.vault_door_right), null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.FillBounds)
        }
        Image(painterResource(R.drawable.vault_padlock), null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun ShortcutCard(title: String, modifier: Modifier, onClick: () -> Unit, subtitle: String? = null, art: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = 72.dp)
            .clip(shape)
            .then(
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                    Modifier.background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, shape)
                } else {
                    Modifier.background(Brush.verticalGradient(listOf(C.LightGlass, C.Glass))).border(1.dp, C.Gold, shape)
                },
            )
            .mugiPress("Open $title", onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        art()
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(1.dp).height(36.dp).background(C.Gold.copy(alpha = 0.6f)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 17.sp, fontFamily = readSerif, fontWeight = FontWeight.Bold, lineHeight = 20.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = C.Text.copy(alpha = 0.72f), fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun GlassPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                    Modifier.background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, shape)
                } else {
                    Modifier.background(C.Glass.copy(alpha = 0.92f)).border(1.dp, C.Gold.copy(alpha = 0.7f), shape)
                },
            ),
        content = content,
    )
}

@Composable
private fun QuickSwitch(title: String, icon: ImageVector, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Switch, onClickLabel = title) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = C.Text, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, color = C.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(C.SwitchOn),
                // Modern: ice-white thumb on the ice track (never gold); Voyage keeps its cream
                checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Color(0xFFF5FBFF) else Color(0xFFFFF2D6)),
                checkedBorderColor = eu.kanade.presentation.components.mugiSwitchTrack(C.SwitchOn),
                uncheckedTrackColor = C.SwitchOff,
                uncheckedThumbColor = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Color(0xFFB4B5BA) else Color(0xFFCDB58A),
                uncheckedBorderColor = C.Gold.copy(alpha = 0.6f),
            ),
        )
    }
}

@Composable
private fun CategoryRow(title: String, subtitle: String?, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null) 64.dp else 56.dp)
            .mugiPress(title, onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = C.Text, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Box(Modifier.width(1.dp).height(32.dp).background(C.Gold.copy(alpha = 0.45f)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 18.sp, fontFamily = readSerif, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = C.Secondary, fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) C.Secondary else C.Gold, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun MugiReadFooter() {
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Made with ♥ by Tapframe and friends", color = C.Secondary, fontSize = 13.sp, textAlign = TextAlign.Center)
        Text(
            "${BuildConfig.VERSION_NAME} · build ${BuildConfig.VERSION_CODE}",
            color = C.Secondary.copy(alpha = 0.8f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * App Style (Modern): "App style" and its description, then Modern and Voyage side by side beneath.
 * Modern selected (ice blue, dark label, check); Voyage locked with Coming soon while the lock is on.
 * Same setting as Cinema's (EmbeddedHost.setMugiModern).
 */
@Composable
fun MugiAppStyleCard(description: String, modifier: Modifier = Modifier) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val locked = eu.kanade.tachiyomi.EmbeddedHost.voyageLocked()
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth().mugiReadGlassPanel(shape).padding(12.dp)) {
        Text("App style", color = Color(0xFFF5F6F8), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
        Text(description, color = Color(0xFFB4B5BA), fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(true, false).forEach { value ->
                val on = modern == value
                val disabled = !value && locked
                val tile = RoundedCornerShape(16.dp)
                Box(
                    Modifier.weight(1f).heightIn(min = 96.dp)
                        .then(if (on) Modifier.mugiPick(true, tile, Color(0xFFFF5C63)) else Modifier.mugiReadGlassPanel(tile))
                        .clickable(enabled = !disabled && !on, role = Role.RadioButton, onClickLabel = if (value) "Modern" else "Voyage") {
                            eu.kanade.tachiyomi.EmbeddedHost.setMugiModern?.invoke(value)
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = when {
                                disabled -> "Voyage, locked, coming soon"
                                on -> (if (value) "Modern" else "Voyage") + ", selected"
                                else -> if (value) "Modern" else "Voyage"
                            }
                        }
                        .padding(10.dp),
                ) {
                    if (on) Box(
                        Modifier.align(Alignment.TopEnd).size(22.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("✓", color = Color(0xFFFF5C63), fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    if (disabled) Icon(Icons.Outlined.Lock, contentDescription = null, tint = Color(0xFFB4B5BA), modifier = Modifier.align(Alignment.TopEnd).size(18.dp))
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            if (value) Icons.Outlined.Layers else Icons.Outlined.Explore, contentDescription = null,
                            tint = if (on) Color(0xFFFF5C63) else if (disabled) Color(0xFFB4B5BA) else Color(0xFFF5F6F8), modifier = Modifier.size(28.dp),
                        )
                        Text(
                            if (value) "Modern" else "Voyage", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            color = if (on) Color(0xFFFF5C63) else if (disabled) Color(0xFFB4B5BA) else Color(0xFFF5F6F8),
                        )
                        if (disabled) Text("Coming soon", color = Color(0xFFB4B5BA), fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
