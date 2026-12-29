package eu.kanade.presentation.more.onboarding

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.components.ExtensionIcon
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiIslandPage
import eu.kanade.presentation.components.mugiMain
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.library.SmartCategories
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.ui.browse.MugiHomeRows
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionScreenState
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionUiModel
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.domain.category.interactor.CreateCategoryWithName
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.MugiSwitch
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val Ink = Color(0xFFF5F6F8)
private val Soft = Color(0xFFB4B5BA)
private val Dark = Color(0xFF17171A)
private val Idle = Color(0xFF5C5D62)

/** What the Sources step needs; the lists and the downloads are the app's own. */
internal class MugiSetupSources(
    val manga: ExtensionScreenState,
    val novels: ExtensionScreenState,
    val get: (Extension) -> Unit,
    val paste: () -> Unit,
    val all: () -> Unit,
)

/**
 * First-time setup (owner-approved pictures setup-and-extensions 1 to 3 and setup-shelves, Dec 28): Welcome, Sources,
 * Reading, Shelves. Nothing in it is needed: Skip leaves, and everything is also in Settings.
 */
@Composable
internal fun MugiSetup(sources: MugiSetupSources, onRestore: () -> Unit, onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }
    Column(Modifier.fillMaxSize().mugiIslandPage().statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp)) {
            Row(
                Modifier.align(Alignment.Center).semantics { contentDescription = "Step ${step + 1} of $STEPS" },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(STEPS) { Box(Modifier.size(width = 34.dp, height = 4.dp).clip(CircleShape).background(if (it <= step) MugiScreenColors.Accent else Color(0x26FFFFFF))) }
            }
            Box(
                Modifier.align(Alignment.CenterEnd).heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Skip the setup", onClick = onDone).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Skip", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        }
        when (step) {
            0 -> Welcome(onRestore) { step = 1 }
            1 -> Sources(sources) { step = 2 }
            2 -> Reading { step = 3 }
            else -> Shelves(onDone)
        }
    }
}

private const val STEPS = 4

/** The scrolling part of a step and its white button. Never wider than a phone, also on a big screen. */
@Composable
private fun ColumnScope.Step(title: String, line: String, button: String, icon: ImageVector? = null, onNext: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) {
                Box(
                    Modifier.padding(bottom = 14.dp).size(68.dp).clip(RoundedCornerShape(20.dp)).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, contentDescription = null, tint = MugiScreenColors.Accent, modifier = Modifier.size(32.dp)) }
            }
            Text(title, color = Ink, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
            Text(line, color = Soft, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp))
        }
        content()
        Spacer(Modifier.height(12.dp))
    }
    Box(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp).heightIn(min = 54.dp).clip(CircleShape)
            .background(mugiMain(MugiScreenColors.Accent)).clickable(role = Role.Button, onClick = onNext),
        contentAlignment = Alignment.Center,
    ) { Text(button, color = Dark, fontSize = 16.5.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun Label(text: String) = Text(text, color = Soft, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 3.dp, top = 8.dp).semantics { heading() })

@Composable
private fun Card(name: String, line: String?, picture: @Composable () -> Unit, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(16.dp)).background(MugiIslandLook.Surface)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Color(0x12FFFFFF)), contentAlignment = Alignment.Center) { picture() }
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(name, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, color = Soft, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

@Composable
private fun Glyph(icon: ImageVector) = Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(21.dp))

@Composable
private fun Arrow() = Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Soft, modifier = Modifier.size(22.dp))

// ---- 1 ----

@Composable
private fun ColumnScope.Welcome(onRestore: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val storage = remember { Injekt.get<StoragePreferences>().baseStorageDirectory }
    val folder by storage.collectAsState()
    val pick = SettingsDataScreen.storageLocationPicker(storage)
    val where = SettingsDataScreen.storageLocationText(storage)
    Step("Set up reading", "Three quick steps. You can change it all later in Settings.", "Start", Icons.AutoMirrored.Outlined.MenuBook, onNext) {
        Card("Sources", "Where your manga and novels come from", { Glyph(Icons.Outlined.Extension) })
        Card("Reading", "How pages turn and how big covers are", { Glyph(Icons.Outlined.GridView) })
        Card("Shelves", "Where your books go", { Glyph(Icons.AutoMirrored.Outlined.LibraryBooks) })
        Label("For downloads and backups")
        Card("Pick a folder", if (folder.isNotEmpty() && storage.isSet()) where else "Without one, chapters can't be downloaded", { Glyph(Icons.Outlined.Folder) }, onClick = {
            try { pick.launch(null) } catch (_: ActivityNotFoundException) { context.toast(MR.strings.file_picker_error) }
        }) { Arrow() }
        Label("Coming from another phone?")
        Card("Restore a backup", null, { Glyph(Icons.Outlined.Restore) }, onClick = onRestore) { Arrow() }
    }
}

// ---- 2 ----

/** How many of each kind; the rest is one tap away. */
private const val SOME = 5

@Composable
private fun ColumnScope.Sources(sources: MugiSetupSources, onNext: () -> Unit) {
    val aniList by MugiHomeRows.aniList
    fun some(state: ExtensionScreenState): List<ExtensionUiModel.Item> {
        val all = state.items.values.flatten().distinctBy { it.extension.pkgName }
        return (all.filter { added(it.extension) } + all.filter { !added(it.extension) }.take(SOME)).sortedBy { it.extension.name.lowercase() }
    }
    val manga = some(sources.manga)
    val novels = some(sources.novels)
    Step("Pick your sources", "You can add more any time.", "Continue", onNext = onNext) {
        if (manga.isEmpty() && novels.isEmpty() && (sources.manga.isLoading || sources.novels.isLoading)) {
            Box(Modifier.fillMaxWidth().heightIn(min = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = MugiScreenColors.Accent, strokeWidth = 2.5.dp) }
        }
        if (manga.isNotEmpty()) {
            Label("Manga and comics")
            manga.forEach { SourceRow(it, sources.get) }
        }
        if (novels.isNotEmpty()) {
            Label("Novels")
            novels.forEach { SourceRow(it, sources.get) }
        }
        Label("Finds books")
        Card("AniList", "No chapters. A tab on your Home, no sign-in", {
            Icon(painterResource(R.drawable.brand_anilist), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.fillMaxSize())
        }) { Pill(if (aniList) "Added" else "Get", aniList) { MugiHomeRows.setAniList(!aniList) } }
        Label("More")
        Card("Add a store", "Paste its link", { Glyph(Icons.Outlined.Add) }, onClick = sources.paste) { Arrow() }
        if (manga.size + novels.size > 0) Card("See everything", "All your stores have", { Glyph(Icons.Outlined.Search) }, onClick = sources.all) { Arrow() }
    }
}

private fun added(e: Extension) = when (e) {
    is Extension.Available -> false
    is Extension.JsPlugin -> e.isInstalled
    else -> true
}

@Composable
private fun SourceRow(item: ExtensionUiModel.Item, get: (Extension) -> Unit) {
    val e = item.extension
    val has = added(e)
    val lang = e.lang?.takeIf { it.isNotBlank() && it != "all" }?.let { runCatching { java.util.Locale.forLanguageTag(it).displayLanguage }.getOrNull() }
    Card(e.name, lang ?: "Many languages", { ExtensionIcon(extension = e, modifier = Modifier.fillMaxSize()) }) {
        when (item.installStep) {
            InstallStep.Pending, InstallStep.Downloading, InstallStep.Installing -> CircularProgressIndicator(Modifier.padding(horizontal = 16.dp).size(20.dp), color = MugiScreenColors.Accent, strokeWidth = 2.dp)
            InstallStep.Error -> Pill("Try again", false) { get(e) }
            else -> Pill(if (has) "Added" else "Get", has, if (has) null else ({ get(e) }))
        }
    }
}

/** "Get" is white; "Added" only has an outline. */
@Composable
private fun Pill(text: String, quiet: Boolean, onClick: (() -> Unit)?) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 32.dp).clip(CircleShape).then(if (quiet) Modifier.border(1.dp, Color(0x40FFFFFF), CircleShape) else Modifier.background(mugiMain(MugiScreenColors.Accent))).padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (quiet) Icon(Icons.Filled.Check, contentDescription = null, tint = Ink, modifier = Modifier.padding(end = 5.dp).size(15.dp))
            Text(text, color = if (quiet) Ink else Dark, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

// ---- 3 ----

@Composable
private fun ColumnScope.Reading(onNext: () -> Unit) {
    val modePref = remember { Injekt.get<ReaderPreferences>().defaultReadingMode }
    val mode by modePref.collectAsState()
    val columnsPref = remember { Injekt.get<LibraryPreferences>().portraitColumns }
    val columns by columnsPref.collectAsState()
    val down = mode == ReadingMode.WEBTOON.flagValue || mode == ReadingMode.CONTINUOUS_VERTICAL.flagValue || mode == ReadingMode.VERTICAL.flagValue
    val right = mode == ReadingMode.LEFT_TO_RIGHT.flagValue
    Step("How do you read?", "For new books. Each book can have its own way.", "Continue", onNext = onNext) {
        Label("Pages")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Choice("Side to side", null, !down, Modifier.weight(1f), { if (down) modePref.set(ReadingMode.RIGHT_TO_LEFT.flagValue) }) { Tiles(2, 3, 26, 28, it) }
            Choice("Up and down", null, down, Modifier.weight(1f), { if (!down) modePref.set(ReadingMode.WEBTOON.flagValue) }) { Tiles(1, 4, 56, 20, it) }
        }
        if (!down) {
            Label("Direction")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Way("Manga", !right, false, Modifier.weight(1f)) { modePref.set(ReadingMode.RIGHT_TO_LEFT.flagValue) }
                Way("Comics", right, true, Modifier.weight(1f)) { modePref.set(ReadingMode.LEFT_TO_RIGHT.flagValue) }
            }
        }
        Label("Library covers")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // 0 = as many as fit, which is three on most phones
            Choice("Big", "2 in a row", columns in 1..2, Modifier.weight(1f), { columnsPref.set(2) }) { Tiles(2, 2, 25, 32, it) }
            Choice("Normal", "3 in a row", columns == 3 || columns == 0, Modifier.weight(1f), { columnsPref.set(3) }) { Tiles(3, 2, 18, 32, it) }
            Choice("Small", "4 in a row", columns > 3, Modifier.weight(1f), { columnsPref.set(4) }) { Tiles(4, 3, 13, 20, it) }
        }
        Text("Webtoons always open up and down.", color = Soft, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun Choice(name: String, line: String?, on: Boolean, modifier: Modifier, onClick: () -> Unit, picture: @Composable (Color) -> Unit) {
    val accent = MugiScreenColors.Accent
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.mugiPick(on, shape, accent, MugiIslandLook.Surface).then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, shape))
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(if (line == null) 92.dp else 70.dp), contentAlignment = Alignment.Center) { picture(if (on) accent else Idle) }
        Text(name, color = if (on) accent else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 9.dp))
        if (line != null) Text(line, color = Soft, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun Tiles(across: Int, down: Int, w: Int, h: Int, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(down) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(across) { Box(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(3.dp)).background(color)) } }
        }
    }
}

@Composable
private fun Way(name: String, on: Boolean, toRight: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = MugiScreenColors.Accent
    val ink = if (on) accent else Ink
    Row(
        modifier.heightIn(min = 50.dp).mugiPick(on, RoundedCornerShape(16.dp), accent, MugiIslandLook.Surface)
            .then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, RoundedCornerShape(16.dp)))
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on; contentDescription = if (toRight) "$name, left to right" else "$name, right to left" },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!toRight) Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = ink, modifier = Modifier.padding(end = 7.dp).size(17.dp))
        Text(name, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (toRight) Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = ink, modifier = Modifier.padding(start = 7.dp).size(17.dp))
    }
}

// ---- 4 ----

/** The shelves the step offers and the names it makes, without Android, so they can be tested. */
internal object MugiSetupShelves {
    val Sorted = listOf("Manga", "Webtoon", "Comics", "Light Novels")
    val Own = listOf("Reading", "Plan to read", "Finished", "Favorites")

    private fun same(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)
    fun has(name: String, existing: List<String>) = existing.any { same(it, name) }

    /** What the button makes: the checked ones you don't have yet. Without Smart Categories, only your own. */
    fun toMake(smart: Boolean, sorted: Set<String>, own: Set<String>, existing: List<String>): List<String> =
        ((if (smart) Sorted.filter { it in sorted } else emptyList()) + own).filter { !has(it, existing) }.distinctBy { it.trim().lowercase() }

    fun button(count: Int) = if (count == 0) "Done" else if (count == 1) "Make 1 shelf" else "Make $count shelves"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Shelves(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var smart by rememberSaveable { mutableStateOf(SmartCategories.enabled) }
    var sorted by rememberSaveable { mutableStateOf(ArrayList(MugiSetupShelves.Sorted)) }
    var own by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var mine by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var naming by remember { mutableStateOf(false) }
    var making by remember { mutableStateOf(false) }
    // opened again later: the ones you have already. Not while your Library is closed.
    var existing by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(Unit) {
        if (!eu.kanade.tachiyomi.vault.Vault.hidesLibraryMarks()) {
            existing = runCatching { Injekt.get<GetCategories>().await().filter { !it.isSystemCategory }.map { it.name } }.getOrDefault(emptyList())
        }
    }
    fun flip(list: ArrayList<String>, name: String) = ArrayList(if (name in list) list - name else list + name)
    val make = MugiSetupShelves.toMake(smart, sorted.toSet(), own.toSet(), existing)

    Step("Your shelves", "Smart Categories puts each book on the right shelf.", MugiSetupShelves.button(make.size), onNext = {
        if (!making) {
            making = true
            scope.launch {
                SmartCategories.enabled = smart
                // asked again here: with a closed Library the page doesn't know what's there
                val have = runCatching { Injekt.get<GetCategories>().await().map { it.name } }.getOrDefault(emptyList())
                val create = Injekt.get<CreateCategoryWithName>()
                make.filter { !MugiSetupShelves.has(it, have) }.forEach { create.await(it) }
                onDone()
            }
        }
    }) {
        Card("Smart Categories", "Picks the shelf when you save a book", { Glyph(Icons.Outlined.AutoAwesome) }, onClick = { smart = !smart }) { MugiSwitch(checked = smart, onCheckedChange = { smart = it }) }
        if (smart) {
            Label("Sorted for you")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MugiSetupShelves.Sorted.forEach { name ->
                    val has = MugiSetupShelves.has(name, existing)
                    Chip(name, has || name in sorted) { if (!has) sorted = flip(sorted, name) }
                }
            }
        }
        Label("Your own")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            (MugiSetupShelves.Own + mine + existing.filter { e -> !MugiSetupShelves.has(e, MugiSetupShelves.Sorted + MugiSetupShelves.Own + mine) }).forEach { name ->
                val has = MugiSetupShelves.has(name, existing)
                Chip(name, has || name in own) { if (!has) own = flip(own, name) }
            }
            if (!naming) Chip("New shelf", false, Icons.Outlined.Add) { naming = true }
        }
        if (naming) {
            NewShelf(onClose = { naming = false }) { name ->
                val known = MugiSetupShelves.has(name, MugiSetupShelves.Own + mine + existing) || (smart && MugiSetupShelves.has(name, MugiSetupShelves.Sorted))
                if (!known) {
                    mine = ArrayList(mine + name)
                    own = ArrayList(own + name)
                }
                naming = false
            }
        }
        Text(
            if (smart) "Web novels go to Light Novels. Not sure about a book? It asks you instead of guessing. You can always move it." else "You pick the shelf each time you save a book.",
            color = Soft, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 3.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun Chip(name: String, on: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val accent = MugiScreenColors.Accent
    Box(
        Modifier.heightIn(min = 48.dp).clickable(interactionSource = null, indication = null, role = if (icon == null) Role.Checkbox else Role.Button, onClick = onClick).semantics { selected = on },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 40.dp).mugiPick(on, CircleShape, accent, MugiIslandLook.Chip).then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, CircleShape)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val glyph = icon ?: Icons.Filled.Check.takeIf { on }
            if (glyph != null) Icon(glyph, contentDescription = null, tint = if (on) accent else Ink, modifier = Modifier.padding(end = 6.dp).size(16.dp))
            Text(name, color = if (on) accent else Ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
        }
    }
}

@Composable
private fun NewShelf(onClose: () -> Unit, onAdd: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val add = { name.trim().let { if (it.isEmpty()) onClose() else onAdd(it) } }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, CircleShape).padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (name.isEmpty()) Text("Name of the shelf", color = Soft, fontSize = 15.5.sp)
            BasicTextField(
                value = name, onValueChange = { name = it.take(40) }, singleLine = true, textStyle = TextStyle(color = Ink, fontSize = 15.5.sp), cursorBrush = SolidColor(MugiScreenColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }), modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Spacer(Modifier.width(8.dp))
        Pill("Add", false) { add() }
    }
}
