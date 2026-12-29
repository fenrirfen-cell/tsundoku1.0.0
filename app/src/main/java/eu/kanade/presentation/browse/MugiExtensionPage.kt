package eu.kanade.presentation.browse

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.TypedValue
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import androidx.preference.TwoStatePreference
import androidx.preference.forEach
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.SharedPreferencesDataStore
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.jsplugin.JsPluginManager
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.sourcePreferences
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtDelete
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtItem
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtensionRules
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtensionsViewModel
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.presentation.core.components.withToTop
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.presentation.core.components.MugiSwitch as Switch

/** Where an extension's own page leads. */
internal class MugiExtensionPageNav(
    val back: () -> Unit,
    val source: (Long) -> Unit,
    val settings: (Long) -> Unit,
    val book: (Long) -> Unit,
    val allBooks: () -> Unit,
    val website: (url: String, name: String, id: Long?) -> Unit,
)

/** Your books from [ids]; null while they may not be shown. Asks again when the Library or the Private Library opens or closes. */
@Composable
internal fun rememberMugiExtBooks(vm: MugiExtensionsViewModel, ids: List<Long>): List<Manga>? {
    val covered by Vault.coveredFlow.collectAsState()
    val unlocked by Vault.unlocked.collectAsState()
    val hidden by Vault.hiddenFlow.collectAsState(initial = emptySet())
    val books by produceState<List<Manga>?>(null, ids, covered, unlocked, hidden) { value = vm.booksFrom(ids) }
    // closed this very moment: nothing stays on screen until the answer is in
    return if (Vault.readHidden()) null else books?.filterNot { Vault.isPrivate(it.id) }
}

/** An extension's own page (owner-approved picture extension-page, Dec 28): everything about it, in the color of its icon. */
@Composable
internal fun MugiExtensionPage(vm: MugiExtensionsViewModel, item: MugiExtItem, nav: MugiExtensionPageNav) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val state by vm.state.collectAsState()
    val queue by FenrirUpdateQueue.items.collectAsState()
    val quiet by vm.withoutHistory.collectAsState(initial = emptySet())
    val health = rememberMugiExtHealth()(item)
    val colors = rememberMugiExtColors(item)
    val books = rememberMugiExtBooks(vm, item.ids)
    val covers = state.covers[item.key].orEmpty()
    val several = item.sources.size > 1
    val offered = rememberOffered(item)
    val apk = item.extension as? Extension.Installed
    val store = extStore(item)
    val site = remember(item) { vm.siteOf(item) }
    var asking by remember { mutableStateOf(false) }
    var rating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState().withToTop()
    // the name moves into the top as the big one goes under it; from there the top is solid, so nothing shows through
    val under = with(LocalDensity.current) { 100.dp.toPx() }
    val away by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > under } }

    val delete: () -> Unit = {
        if (vm.howDeleted(item) == MugiExtDelete.ANDROID) {
            vm.delete(listOf(item))
        } else {
            asking = true
        }
    }
    val switch: () -> Unit = { if (item.off) vm.turnOn(listOf(item)) else vm.turnOff(listOf(item)) }
    // which row is where, for ⚙ to scroll to the settings
    val rows = remember { mutableListOf<String>() }

    Box(Modifier.fillMaxSize().mugiIslandPage()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = ExtIsland + 24.dp)) {
            rows.clear()
            fun part(key: String, content: @Composable () -> Unit) {
                rows += key
                item(key = key) { content() }
            }
            part("top") { Hero(item, covers, colors, health) }
            part("buttons") {
                val updating = queue.firstOrNull { it.key == (item.plugin?.let { p -> "js:" + p.plugin.id } ?: item.extension.pkgName) }?.state
                    .let { it == FenrirUpdateQueue.State.Working || it == FenrirUpdateQueue.State.Waiting }
                val open = { vm.toOpen(item)?.let(nav.source) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.update != null) {
                        ExtBigButton(
                            if (updating) "Updating…" else if (item.update.isBlank()) "Update" else "Update to ${item.update}",
                            Modifier.weight(1f), ExtButtonLook.MAIN, enabled = !updating,
                        ) { vm.update(listOf(item)) }
                        ExtBigButton("Open source", Modifier.weight(1f)) { open() }
                    } else {
                        ExtBigButton("Open source", Modifier.weight(1f), ExtButtonLook.MAIN) { open() }
                        RoundGlass(Icons.Outlined.Settings, "Settings") {
                            // one source: its settings. Several: the list of them further down
                            if (several) scope.launch { list.animateScrollToItem(rows.indexOf("settings").coerceAtLeast(0)) } else item.ids.firstOrNull()?.let(nav.settings)
                        }
                    }
                }
            }
            part("numbers") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp).clip(RoundedCornerShape(19.dp)).background(Color(0x0DFFFFFF)).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(19.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // no number at all while the Library is closed
                    if (books != null) { Number("${books.size}", if (books.size == 1) "your book" else "your books", Modifier.weight(1f)); NumberLine() }
                    Number(MugiExtensionRules.speed(health.ms), "speed", Modifier.weight(1f))
                    NumberLine()
                    Number(item.version.ifBlank { "–" }, "version", Modifier.weight(1f))
                }
            }
            if (item.obsolete) part("old") {
                Text(
                    "Its store doesn't have it anymore. It may stop working, and it can't be added back after Delete.",
                    color = Color(0xFFFFC94D), fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp),
                )
            }
            if (!books.isNullOrEmpty()) part("books") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "All your books from here", onClick = nav.allBooks).padding(start = 16.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Your books from here", color = ExtWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiScreenColors.Accent)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(books.take(20), key = { it.id }) { book ->
                        ExtCover(
                            book.asMangaCover(),
                            Modifier.width(85.dp).height(123.dp).clip(RoundedCornerShape(9.dp)).clickable(role = Role.Button, onClickLabel = "Open") { nav.book(book.id) }.semantics { contentDescription = book.title },
                            ask = true,
                        )
                    }
                }
            }
            if (several) {
                part("languages") {
                    ExtGroup("Languages") {
                        // the same name in every language: the language says enough
                        val names = item.sources.map { it.name }.distinct().size > 1
                        item.sources.forEachIndexed { i, s ->
                            val lang = LocaleHelper.getSourceDisplayName(s.lang, context)
                            ExtSwitchRow(if (names) s.name else lang, if (names) lang else null, s.on, first = i == 0) { vm.switchSource(s.id, it) }
                        }
                    }
                }
            }
            part("settings") {
                ExtGroup("Settings") {
                    if (several) {
                        val on = item.sources.filter { it.on }.ifEmpty { item.sources }
                        on.forEachIndexed { i, s ->
                            ExtGoRow(if (item.sources.map { it.name }.distinct().size > 1) s.name else LocaleHelper.getSourceDisplayName(s.lang, context), null, first = i == 0) { nav.settings(s.id) }
                        }
                    } else {
                        val id = item.ids.firstOrNull()
                        offered.forEachIndexed { i, (title, value) -> ExtGoRow(title, value, first = i == 0) { id?.let(nav.settings) } }
                        if (id != null) ExtGoRow(if (offered.isEmpty()) "Chapter order" else "All settings", null, first = offered.isEmpty()) { nav.settings(id) }
                    }
                    // the app only knows this for extensions; for a novel plugin the switch would do nothing
                    if (apk != null) {
                        ExtSwitchRow("Read without history", "Nothing from here is saved in History", item.extension.pkgName in quiet, first = item.sources.isEmpty()) { vm.readWithoutHistory(item, it) }
                    }
                }
            }
            part("more") {
                ExtGroup("More") {
                    if (site != null) ExtGoRow("Open website", null, first = true) { nav.website(site, item.name, item.ids.firstOrNull()) }
                    if (store != null) ExtGoRow("Its store", store.first, first = site == null) { runCatching { uri.openUri(store.second) } }
                    ExtGoRow("Clear its cookies", "Helps when a site stops loading", first = site == null && store == null) { vm.clearCookies(item) }
                }
            }
            part("end") {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExtBigButton(if (item.off) "Turn on" else "Turn off", Modifier.weight(1f)) { switch() }
                    ExtBigButton("Delete", Modifier.weight(1f), ExtButtonLook.DELETE) { delete() }
                }
                Text(
                    if (item.off) "It's hidden from Home and search. Your books from it still open and still get new chapters."
                    else "Turn off hides it from Home and search. Your books from it still open and still get new chapters.",
                    color = ExtSoft, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp),
                )
            }
        }

        Box(if (away) Modifier.background(Brush.verticalGradient(0.88f to MugiIslandLook.Base, 1f to Color.Transparent)) else Modifier) {
            var open by remember { mutableStateOf(false) }
            ExtTop(if (away) item.name else "", MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", nav.back), MugiTopAction(Icons.Outlined.MoreHoriz, "More") { open = true })
            Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 56.dp, end = 13.dp)) {
                DropdownMenu(
                    expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(20.dp), containerColor = MugiIslandLook.Sheet,
                    border = BorderStroke(1.dp, MugiIslandLook.Rim),
                ) {
                    MugiMenuRow("Check it now") { open = false; MugiSourceHealth.checkAll(item.sources.filter { it.on }.map { it.id }) }
                    if (several) {
                        MugiMenuRow("Turn all languages on") { open = false; vm.switchAll(item, true) }
                        MugiMenuRow("Turn all languages off") { open = false; vm.switchAll(item, false) }
                    }
                    if (item.extension.isNsfw) MugiMenuRow("Age rating: 18+") { open = false; rating = true }
                    if (apk?.isShared == true) {
                        MugiMenuRow("App info") {
                            open = false
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.fromParts("package", item.extension.pkgName, null)))
                            }
                        }
                    }
                    MugiMenuRow("Copy details for a report") { open = false; context.copyToClipboard("Extension Debug information", extDebugInfo(item)) }
                }
            }
        }
        ExtBottom()
    }

    if (asking) ExtDeleteSheet(vm, listOf(item), onDismiss = { asking = false }) { asking = false; vm.delete(listOf(item)) }
    if (rating) {
        ExtSheet({ rating = false }) {
            Text("For adults", color = ExtWhite, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("This extension says its site can have books that are only for adults (18+).", color = ExtSoft, fontSize = 14.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
            ExtBigButton("OK", Modifier.fillMaxWidth(), ExtButtonLook.MAIN) { rating = false }
        }
    }
}

/** Tilted covers fading into its color, then the icon and the name. */
@Composable
private fun Hero(item: MugiExtItem, covers: List<tachiyomi.domain.manga.model.MangaCover>, colors: MugiExtColors, health: MugiExtHealth) {
    val context = LocalContext.current
    var missing by remember(covers) { mutableStateOf(emptySet<Long>()) }
    Box(Modifier.fillMaxWidth().height(276.dp).background(colors.dark)) {
        Row(
            Modifier.matchParentSize().clipToBounds().wrapContentWidth(Alignment.Start, unbounded = true).offset(x = (-13).dp, y = (-22).dp).rotate(-6f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            covers.filterNot { it.mangaId in missing }.forEach { c ->
                androidx.compose.runtime.key(c.mangaId) {
                    ExtCover(c, Modifier.width(100.dp).height(150.dp).clip(RoundedCornerShape(12.dp)), ask = true, gray = item.off) { missing = missing + c.mangaId }
                }
            }
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0f to Color(0x880A0A0B), 0.25f to colors.light.copy(alpha = 0.33f), 0.55f to colors.dark.copy(alpha = 0.87f), 1f to MugiIslandLook.Base),
            ),
        )
        Row(Modifier.align(Alignment.BottomStart).padding(start = 17.dp, end = 17.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
            ExtIcon(item, 74.dp, dim = item.off)
            Column(Modifier.padding(start = 14.dp, bottom = 2.dp)) {
                Text(item.name, color = ExtWhite, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                val langs = item.sources.map { it.lang }.distinct()
                val words = if (langs.size == 1) LocaleHelper.getSourceDisplayName(langs[0], context) else if (langs.size > 1) "${langs.size} languages" else null
                ExtLine(listOfNotNull(item.kind, words).joinToString(" · "), health, Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun RoundGlass(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color(0x17FFFFFF)).border(1.dp, Color(0x2EFFFFFF), CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = ExtWhite, modifier = Modifier.size(21.dp)) }
}

@Composable
private fun Number(value: String, word: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 11.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = ExtWhite, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(word, color = ExtSoft, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 1)
    }
}

@Composable
private fun NumberLine() = Box(Modifier.width(1.dp).height(54.dp).background(Color(0x12FFFFFF)))

@Composable
internal fun ExtGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text(title, color = ExtSoft, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 19.dp, bottom = 7.dp).semantics { heading() })
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(19.dp)).background(MugiIslandLook.Surface).border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(19.dp)),
            content = content,
        )
    }
}

@Composable
internal fun ExtGoRow(title: String, line: String?, first: Boolean, onClick: () -> Unit) {
    if (!first) HorizontalDivider(color = Color(0x0EFFFFFF))
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onClick).padding(start = 15.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RowWords(title, line, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Color(0xFF8D8F96), modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun ExtSwitchRow(title: String, line: String?, on: Boolean, first: Boolean, onChange: (Boolean) -> Unit) {
    if (!first) HorizontalDivider(color = Color(0x0EFFFFFF))
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Switch) { onChange(!on) }.padding(start = 15.dp, end = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RowWords(title, line, Modifier.weight(1f).padding(end = 10.dp))
        Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun RowWords(title: String, line: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, color = ExtWhite, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!line.isNullOrBlank()) Text(line, color = ExtSoft, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** All your books from it, three across. */
@Composable
internal fun MugiExtensionBooks(vm: MugiExtensionsViewModel, item: MugiExtItem, onBack: () -> Unit, onBook: (Long) -> Unit) {
    val books = rememberMugiExtBooks(vm, item.ids)
    Column(Modifier.fillMaxSize().mugiIslandPage()) {
        ExtTop(item.name, MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack), null)
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 13.dp, end = 13.dp, top = 6.dp, bottom = ExtIsland + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(books.orEmpty(), key = { it.id }) { book ->
                Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open") { onBook(book.id) }) {
                    ExtCover(book.asMangaCover(), Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(12.dp)), ask = true)
                    Text(book.title, color = Color(0xFFD5D6DA), fontSize = 13.5.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp, start = 2.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------- what the extension itself says

/** Its first settings with what they're set to now. They're changed on the settings page the app already has. */
@Composable
private fun rememberOffered(item: MugiExtItem): List<Pair<String, String?>> {
    val context = LocalContext.current
    var found by remember(item.key) { mutableStateOf<List<Pair<String, String?>>>(emptyList()) }
    val id = item.ids.singleOrNull()
    // read again when you come back from changing one
    LaunchedEffect(id, item.version) { found = id?.let { readOffered(context, it) }.orEmpty() }
    return found
}

private fun readOffered(context: Context, id: Long): List<Pair<String, String?>> = try {
    val source = Injekt.get<SourceManager>().get(id) as? ConfigurableSource
    if (source == null) {
        emptyList()
    } else {
        val theme = TypedValue()
        context.theme.resolveAttribute(R.attr.preferenceTheme, theme, true)
        val themed = ContextThemeWrapper(context, theme.resourceId)
        val manager = PreferenceManager(themed)
        manager.preferenceDataStore = SharedPreferencesDataStore(source.sourcePreferences())
        val screen = manager.createPreferenceScreen(themed)
        source.setupPreferenceScreen(screen)
        val all = mutableListOf<Pair<String, String?>>()
        screen.forEach { pref ->
            val title = pref.title?.toString()?.trim().orEmpty()
            if (pref.isVisible && title.isNotEmpty()) all += title to if (pref is TwoStatePreference) (if (pref.isChecked) "On" else "Off") else pref.summary?.toString()?.trim()?.ifEmpty { null }
        }
        all.take(4)
    }
} catch (_: Throwable) {
    // some extensions can't do this outside their own page; "Chapter order" still opens it
    emptyList()
}

/** The name of its store and the page to open for it. */
private fun extStore(item: MugiExtItem): Pair<String, String>? {
    val apk = item.extension as? Extension.Installed
    val url = (apk?.store?.indexUrl ?: item.plugin?.repositoryUrl)?.takeIf { it.isNotBlank() && it != JsPluginManager.CUSTOM_REPO && it.startsWith("http") } ?: return null
    val label = fenrirStoreLabel(url) ?: return null
    val name = apk?.store?.name?.ifBlank { null } ?: label
    return name to if (label.startsWith("github.com/")) "https://$label" else url
}

private fun extDebugInfo(item: MugiExtItem): String = buildString {
    val e = item.extension
    appendLine("Extension name: ${e.name} (lang: ${e.lang}; package: ${e.pkgName})")
    appendLine("Extension version: ${item.version} (lib: ${e.libVersion}; version code: ${e.versionCode})")
    appendLine("NSFW: ${e.isNsfw}")
    if (e is Extension.Installed) {
        appendLine()
        appendLine("Update available: ${e.hasUpdate}")
        appendLine("Orphaned: ${e.isObsolete}")
        appendLine("Shared: ${e.isShared}")
        e.store?.let { append("Repository: ${it.indexUrl}") }
    } else {
        appendLine("Update available: ${item.update != null}")
        append("Repository: ${item.plugin?.repositoryUrl}")
    }
}
