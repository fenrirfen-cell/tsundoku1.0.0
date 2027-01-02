package eu.kanade.presentation.more.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.components.MugiAccent
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.drawMugiBackdrop
import eu.kanade.presentation.components.mugiMain
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** The seven looks, each with a small picture of itself (owner, Dec 30); the page behind changes the moment you tap one. */
@Composable
internal fun MugiThemes(ui: UiPreferences, across: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val look = MugiGlass.look
    var saving by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo ->
        if (photo == null) return@rememberLauncherForActivityResult
        saving = true
        scope.launch {
            val kept = MugiBackdrop.usePicture(context, photo)
            saving = false
            if (kept) MugiGlass.use(MugiLook.PICTURE) else context.toast("This picture can't be opened. Try another one.")
        }
    }
    fun choosePhoto() {
        runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            .onFailure { context.toast("No app for photos was found on this phone.") }
    }
    val book by produceState(MugiBackdrop.cached(MugiBackdrop.cover.value), MugiBackdrop.cover.value) { value = MugiBackdrop.cover.value?.let { MugiBackdrop.of(context, it) } }
    val photo by produceState(MugiBackdrop.mine, MugiBackdrop.pictures.intValue) { value = MugiBackdrop.picture(context) }
    val closed by eu.kanade.tachiyomi.vault.Vault.closedFlow.collectAsState()
    // the row that holds this lays its parts on top of each other, so they stand in one column
    Column(Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (if (across > 0) MugiLook.entries.chunked(across) else MugiLook.entries.partition { !it.light }.toList()).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                row.forEach { l ->
                    ThemePicture(l, l == look, if (l == MugiLook.PICTURE) photo else if (l == MugiLook.BOOK && !closed) book else null, Modifier.weight(1f)) {
                        if (l == MugiLook.PICTURE && !MugiBackdrop.hasPicture(context)) choosePhoto() else MugiGlass.use(l)
                    }
                }
                repeat(across - row.size) { Box(Modifier.weight(1f)) }
            }
        }
        if (look == MugiLook.PICTURE || saving) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 50.dp).mugiSettingPanel(CircleShape).clickable(enabled = !saving, role = Role.Button) { choosePhoto() },
                contentAlignment = Alignment.Center,
            ) { Text(if (saving) "Saving your picture…" else "Choose another picture", color = MugiScreenColors.Ivory, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
    if (look == MugiLook.COLOR) Box(Modifier.padding(top = 14.dp)) { MugiThemeColors(ui) }
    MugiShadeSlider(look)
    }
}

/** From lighter to darker, for the look that is on; each look keeps its own. The page behind goes along while you slide. */
@Composable
internal fun MugiShadeSlider(look: MugiLook) {
    val at = MugiGlass.shade(look)
    val now by androidx.compose.runtime.rememberUpdatedState(look)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Lighter", color = MugiScreenColors.Ivory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Darker", color = MugiScreenColors.Ivory, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Canvas(
            Modifier.fillMaxWidth().height(44.dp)
                .pointerInput(Unit) {
                    fun to(x: Float) = ((x - 18.dp.toPx()) / (size.width - 36.dp.toPx())).coerceIn(0f, 1f)
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        MugiGlass.shade(now, to(down.position.x), false)
                        horizontalDrag(down.id) { c -> c.consume(); MugiGlass.shade(now, to(c.position.x), false) }
                        MugiGlass.shade(now, MugiGlass.shade(now), true)
                    }
                }
                .semantics {
                    contentDescription = "How light"
                    progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f)
                    setProgress { MugiGlass.shade(now, it, true); true }
                },
        ) {
            val m = size.height / 2
            val t = 16.dp.toPx()
            val from = if (look.light) Color.White else Color(0xFF9A9AA2)
            val end = if (look.light) MugiGlass.deep(look) else Color(0xFF0A0A0C)
            drawRoundRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(from, end)), Offset(0f, m - t / 2), Size(size.width, t), CornerRadius(t))
            drawRoundRect(Color(0xCCFFFFFF), Offset(0f, m - t / 2), Size(size.width, t), CornerRadius(t), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
            val r = 17.dp.toPx()
            val x = 18.dp.toPx() + (size.width - 36.dp.toPx()) * at
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0.7f to Color(0x59301A08), 1f to Color.Transparent, center = Offset(x, m + 2.dp.toPx()), radius = r * 1.3f), r * 1.3f, Offset(x, m + 2.dp.toPx()))
            drawCircle(Color(0xFFFFFBF4), r, Offset(x, m))
            drawCircle(Color(0x33000000), r, Offset(x, m), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
        }
    }
}

/** The page as it will look, small: what's behind, a card on it, and two lines of words. */
@Composable
private fun ThemePicture(look: MugiLook, on: Boolean, picture: ImageBitmap?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(17.dp)
    val ink = MugiGlass.inkOf(look)
    Column(
        modifier.clip(shape).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(116.dp).clip(shape).border(if (on) 2.5.dp else 1.dp, if (on) eu.kanade.presentation.components.MugiGlass.ink else MugiIslandLook.Rim, shape)) {
            Canvas(Modifier.matchParentSize()) {
                // drawn as big as a page and then made small, so the light falls the way it does there
                val s = size.height / 780.dp.toPx()
                val wide = size.width / s
                val high = size.height / s
                withTransform({ scale(s, s, Offset.Zero); inset(0f, 0f, size.width - wide, size.height - high) }) { drawMugiBackdrop(look, picture, null, 1f) }
                val u = 1.dp.toPx()
                val m = 9 * u
                val body = Color.White.copy(alpha = if (look.light) 0.6f else 0.2f)
                drawRoundRect(ink, Offset(m, 13 * u), Size(size.width * 0.42f, 6 * u), CornerRadius(3 * u))
                drawRoundRect(body, Offset(m, 28 * u), Size(size.width - m * 2, 42 * u), CornerRadius(8 * u))
                drawRoundRect(ink.copy(alpha = 0.85f), Offset(m + 7 * u, 37 * u), Size((size.width - m * 2) * 0.6f, 5 * u), CornerRadius(3 * u))
                drawRoundRect(ink.copy(alpha = 0.5f), Offset(m + 7 * u, 49 * u), Size((size.width - m * 2) * 0.42f, 5 * u), CornerRadius(3 * u))
                drawRoundRect(body, Offset(m, 78 * u), Size(size.width - m * 2, 26 * u), CornerRadius(8 * u))
            }
            if (on) {
                Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(22.dp).clip(CircleShape).background(mugiMain(MugiScreenColors.Accent)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = if (MugiGlass.settings) MugiGlass.onMain else Color(0xFF141416), modifier = Modifier.size(15.dp))
                }
            }
        }
        Text(
            look.title, color = MugiScreenColors.Ivory, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(top = 6.dp, bottom = 3.dp),
        )
    }
}

/** The colors of "One color"; the whole Read side changes the moment you tap one. */
@Composable
internal fun MugiThemeColors(ui: UiPreferences) {
    val theme by ui.appTheme.collectAsState()
    val context = LocalContext.current
    // Yin & Yang and Monochrome would both be white: one is enough, unless you already have the other
    val themes = remember {
        AppTheme.entries.filter { it.titleRes != null && (it != AppTheme.MONET || android.os.Build.VERSION.SDK_INT >= 31) && (it != AppTheme.MONOCHROME || theme == AppTheme.MONOCHROME) }
    }
    val state = rememberLazyListState((themes.indexOf(theme) - 1).coerceAtLeast(0))
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(themes, key = { it.name }) { t ->
            val on = t == theme
            val color = MugiAccent.of(t, context)
            val shape = RoundedCornerShape(17.dp)
            Column(
                Modifier.width(92.dp).clip(shape).clickable(role = Role.RadioButton) { ui.appTheme.set(t); MugiAccent.use(t, context) }.semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.fillMaxWidth().height(116.dp).clip(shape).background(Color(0xFF0C0C0E)).border(if (on) 2.5.dp else 1.dp, if (on) color else MugiIslandLook.Rim, shape).padding(11.dp)) {
                    Box(Modifier.fillMaxWidth(0.55f).height(11.dp).clip(CircleShape).background(color))
                    repeat(2) { Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(Color(0xFF3A3B40))) }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.fillMaxWidth().height(17.dp).clip(CircleShape).background(color))
                }
                Text(
                    stringResource(t.titleRes!!), color = if (on) color else MugiScreenColors.Ivory, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center, minLines = 2, maxLines = 2, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
