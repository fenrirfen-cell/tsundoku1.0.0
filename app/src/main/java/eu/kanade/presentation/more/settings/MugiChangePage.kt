package eu.kanade.presentation.more.settings

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.components.MugiAccent
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiLook
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.library.components.MugiReadStyle
import eu.kanade.presentation.library.components.MugiStylePictures
import eu.kanade.presentation.library.components.MugiWheel
import eu.kanade.presentation.library.libraryDisplayModes
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

/**
 * "Change this page" on Library and Updates (owner, Dec 30). Every choice in it is one that Settings or the Continue
 * Reading style sheet already has, and works at once on the page behind. Done keeps them, ✕ puts everything back.
 */
object MugiChangePage {
    enum class Page { LIBRARY, UPDATES }

    internal val open = mutableStateOf<Page?>(null)

    /** How it was when it opened. Kept here, so turning or unfolding the phone doesn't lose it. */
    private var before: Before? = null

    private class Before(
        val look: MugiLook, val theme: AppTheme, val style: MugiReadStyle, val mode: LibraryDisplayMode, val upright: Int, val sideways: Int, val pictures: Int,
    )

    private fun picture(context: Context) = File(context.filesDir, "mugi_backdrop.jpg")
    private fun oldPicture(context: Context) = File(context.filesDir, "mugi_backdrop_before.jpg")

    fun show(page: Page) {
        val lib = Injekt.get<LibraryPreferences>()
        before = Before(
            MugiGlass.look, Injekt.get<UiPreferences>().appTheme.get(), MugiReadStyle.now, lib.displayMode.get(), lib.portraitColumns.get(), lib.landscapeColumns.get(),
            MugiBackdrop.pictures.intValue,
        )
        open.value = page
    }

    /** Your own picture is one file: choosing another one writes over it, so the old one is set aside first. */
    internal suspend fun keepPicture(context: Context) {
        if (before?.pictures != MugiBackdrop.pictures.intValue) return
        withContext(Dispatchers.IO) {
            runCatching {
                oldPicture(context).delete()
                if (picture(context).exists()) picture(context).copyTo(oldPicture(context), overwrite = true)
            }
        }
    }

    internal fun done(context: Context) {
        before = null
        open.value = null
        oldPicture(context).delete()
    }

    internal suspend fun putBack(context: Context) {
        before?.let { b ->
            val lib = Injekt.get<LibraryPreferences>()
            if (MugiReadStyle.now != b.style) MugiReadStyle.use(b.style)
            if (lib.displayMode.get() != b.mode) lib.displayMode.set(b.mode)
            if (lib.portraitColumns.get() != b.upright) lib.portraitColumns.set(b.upright)
            if (lib.landscapeColumns.get() != b.sideways) lib.landscapeColumns.set(b.sideways)
            val theme = Injekt.get<UiPreferences>().appTheme
            if (theme.get() != b.theme) theme.set(b.theme)
            MugiAccent.use(b.theme, context)
            if (MugiBackdrop.pictures.intValue != b.pictures) {
                if (oldPicture(context).exists()) MugiBackdrop.usePicture(context, Uri.fromFile(oldPicture(context))) else withContext(Dispatchers.IO) { picture(context).delete() }
            }
            if (MugiGlass.look != b.look) MugiGlass.use(b.look)
        }
        done(context)
    }
}

/** Put on the page itself; it's drawn only while [page] is being changed. */
@Composable
internal fun MugiChangePageHost(page: MugiChangePage.Page) {
    if (MugiChangePage.open.value != page || !EmbeddedHost.isMugiModern) return
    val context = LocalContext.current
    val vaultOpen by Vault.unlocked.collectAsState()
    if (vaultOpen) {
        LaunchedEffect(Unit) { MugiChangePage.done(context) }
        return
    }
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val back: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch { MugiChangePage.putBack(context) }
        }
    }
    LaunchedEffect(Unit) { MugiChangePage.keepPicture(context) }
    Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
        // the page behind stays as bright as it is: that's what you're looking at
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
        MugiGlassPage(backdrop = false) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val most = maxHeight * 0.55f
                Row(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 640.dp).fillMaxWidth().height(58.dp)
                        .mugiGlassSolid(CircleShape).padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MugiTopCircle(MugiTopAction(Icons.Outlined.Close, "Put everything back", back))
                    Text(
                        "Change this page", color = MugiGlass.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
                    )
                    Box(
                        Modifier.height(48.dp).clip(CircleShape).background(MugiGlass.main).clickable(enabled = !leaving, role = Role.Button) { MugiChangePage.done(context) }.padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Done", color = MugiGlass.onMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth().heightIn(max = most)
                        .mugiGlassSolid(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).navigationBarsPadding().padding(top = 14.dp, bottom = 14.dp),
                ) {
                    // one at a time, so the page behind stays in view
                    var part by rememberSaveable { mutableIntStateOf(0) }
                    if (page == MugiChangePage.Page.LIBRARY) Parts(listOf("Reading", "Covers", "Theme"), part) { part = it }
                    val shown = if (page == MugiChangePage.Page.LIBRARY) part else 2
                    Column(Modifier.fillMaxWidth().padding(top = 14.dp).verticalScroll(rememberScrollState(), enabled = true)) {
                        when (shown) {
                            0 -> {
                                Name("Continue Reading style")
                                Box(Modifier.padding(horizontal = 16.dp)) { MugiStylePictures(MugiWheel.books.value.take(4).map { it.asMangaCover() }) }
                            }
                            1 -> Covers()
                            else -> {
                                Name("Theme")
                                MugiThemes(remember { Injekt.get<UiPreferences>() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Name(text: String) =
    Text(text, color = MugiGlass.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp).semantics { heading() })

@Composable
private fun Parts(names: List<String>, on: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, name -> Choice(name, i == on, Modifier.weight(1f)) { onPick(i) } }
    }
}

@Composable
private fun Choice(name: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).mugiGlassKey(CircleShape, on).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(name, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** The Library's own display options: how a cover is shown, and how many go in a row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Covers() {
    val lib = remember { Injekt.get<LibraryPreferences>() }
    val mode by lib.displayMode.collectAsState()
    val sideways = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val across = remember(sideways) { if (sideways) lib.landscapeColumns else lib.portraitColumns }
    Name("Covers")
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        libraryDisplayModes.forEach { (name, m) -> Choice(stringResource(name), mode == m) { lib.displayMode.set(m) } }
    }
    if (mode != LibraryDisplayMode.List) {
        val n by across.collectAsState()
        SliderItem(
            value = n, valueRange = 0..15, label = stringResource(MR.strings.pref_library_columns), valueString = if (n > 0) "$n" else stringResource(MR.strings.label_auto),
            onChange = { across.set(it) }, pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}
