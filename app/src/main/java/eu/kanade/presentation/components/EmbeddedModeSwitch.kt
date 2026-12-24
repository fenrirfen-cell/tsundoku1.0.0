package eu.kanade.presentation.components

import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.outlined.ArrowBack

import androidx.compose.ui.unit.sp

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.graphics.Brush

import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.wrapContentSize

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.border

import android.app.Activity
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.interaction.collectIsPressedAsState
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import uy.kohesive.injekt.api.get
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.outlined.Download
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.EmbeddedHost

/**
 * The Watch / Read pill shown at the top of the home screen when Tsundoku runs inside Nuvio.
 * Draws nothing in a standalone Tsundoku build.
 */
@Composable
fun EmbeddedModeSwitchBar(modifier: Modifier = Modifier) {
    val openWatch = EmbeddedHost.openWatch ?: return
    val context = LocalContext.current
    if (EmbeddedHost.isFenrirStyle) {
        FenrirReadHeader(modifier, openWatch)
        return
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 8.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        val openAniDrama = EmbeddedHost.openAniDrama
        val threeWay = openAniDrama != null
        Row(
            modifier = Modifier
                .then(if (threeWay) Modifier.fillMaxWidth().padding(horizontal = 12.dp) else Modifier)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val segmentModifier = if (threeWay) Modifier.weight(1f) else Modifier
            ModeSegment(
                label = EmbeddedHost.watchLabel,
                icon = Icons.Outlined.PlayArrow,
                selected = false,
                onClick = { context.findActivity()?.let(openWatch) },
                compact = threeWay,
                modifier = segmentModifier,
            )
            if (openAniDrama != null) {
                ModeSegment(
                    label = "Ani-drama",
                    icon = Icons.Outlined.Tv,
                    selected = false,
                    onClick = { context.findActivity()?.let(openAniDrama) },
                    compact = true,
                    modifier = segmentModifier,
                )
            }
            ModeSegment(
                label = EmbeddedHost.readLabel,
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                selected = true,
                onClick = {},
                compact = threeWay,
                modifier = segmentModifier,
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(CircleShape)
            .then(if (selected) Modifier.background(colors.secondaryContainer) else Modifier)
            .semantics { this.selected = selected }
            .clickable(enabled = !selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(if (compact) 18.dp else 22.dp),
            tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        )
        Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
        Text(
            text = label,
            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Fenrir style, matching the Watch side: FENRIR READ (bigger, on one baseline) centred on the
 * glass "📖 Read ▾" pill at the right, and the same glass Watch / Ani-drama / Read menu. When a new
 * version is out, a round download button sits before the pill.
 */
@Composable
private fun FenrirReadHeader(modifier: Modifier, openWatch: (Activity) -> Unit) {
    if (EmbeddedHost.isMugi) {
        MugiReadHeader(modifier)
        return
    }
    val topLook = eu.kanade.presentation.library.components.FenrirLibraryLook.effective()
    val context = LocalContext.current
    val accent = eu.kanade.presentation.reader.FenrirAccent
    val white = androidx.compose.ui.graphics.Color.White
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Fenrir: dark wood behind the crown, all the way up behind the status bar.
            .then(
                when (topLook) {
                    eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Bookshelf -> eu.kanade.presentation.library.components.fenrirCrownModifier()
                    eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Luxury -> Modifier.background(androidx.compose.ui.graphics.Color(0xFF0E0C0A))
                    // Regular: a soft red glow at the top, fading down into the page
                    else -> Modifier.background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFF3A161B), androidx.compose.ui.graphics.Color(0xFF2C1317))))
                },
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 2.dp),
    ) {
        // Fenrir: the top follows the library look (carved crown / gold-and-black / plain)
        val ratio = when (topLook) { eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Bookshelf -> CrownRatio; eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Luxury -> 1440f / 236f; else -> 1440f / 170f }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(ratio)) {
            val cw = maxWidth
            val ch = maxHeight
            val slots: List<FloatArray> = when (topLook) {
                eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Bookshelf -> listOf(floatArrayOf(0.1028f, 0.3902f, 0.2561f, 0.337f), floatArrayOf(0.641f, 0.3902f, 0.2561f, 0.337f))
                eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Luxury -> listOf(floatArrayOf(0.015f, 0.28f, 0.355f, 0.46f), floatArrayOf(0.63f, 0.28f, 0.355f, 0.46f))
                else -> listOf(floatArrayOf(0.03f, 0.2f, 0.42f, 0.58f), floatArrayOf(0.665f, 0.2f, 0.305f, 0.58f))
            }
            when (topLook) {
                eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Bookshelf -> androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.fenrir_crown),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Luxury -> {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.lux_marble), null,
                        Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                    slots.forEachIndexed { i, r ->
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(if (i == 0) eu.kanade.tachiyomi.R.drawable.lux_pill_l else eu.kanade.tachiyomi.R.drawable.lux_pill_r), null,
                            Modifier.offset(cw * r[0], ch * r[1]).size(cw * r[2], ch * r[3]),
                            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                        )
                    }
                    val ringW = cw * 0.25f
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.lux_ring), null,
                        Modifier.align(Alignment.TopCenter).size(ringW, ringW * (166f / 257f)),
                        contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    )
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.lux_wolf), null,
                        Modifier.align(Alignment.TopCenter).offset(y = ringW * 0.07f).size(ringW * 0.62f),
                    )
                }
                else -> Unit
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalTopStyle provides topLook.ordinal) {
            // the two button spots (left: FENRIR READ ▾, right: Read ▾)
            Box(Modifier.offset(cw * slots[0][0], ch * slots[0][1] + (if (topLook == eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Bookshelf) 3.dp else 0.dp)).size(cw * slots[0][2], ch * slots[0][3])) {
                FenrirReadWordmarkMenu()
            }
            // Fenrir (Regular): a round Search button next to Read; the rest is under FENRIR READ ▾
            if (topLook == eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Regular) {
                val d = ch * 0.58f
                Box(
                    Modifier
                        .offset(cw * 0.665f - d - 8.dp, ch * 0.2f)
                        .size(d)
                        .fenrirReaderGlassPill()
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .clickable(role = Role.Button) { eu.kanade.presentation.components.FenrirReadMenu.current.value?.search?.invoke() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = "Search your library", tint = white, modifier = Modifier.size(21.dp))
                }
            }
            Box(Modifier.offset(cw * slots[1][0], ch * slots[1][1] + (if (topLook == eu.kanade.presentation.library.components.FenrirLibraryLook.Look.Bookshelf) 3.dp else 0.dp)).size(cw * slots[1][2], ch * slots[1][3])) {
            val appUpdate by eu.kanade.tachiyomi.EmbeddedHost.appUpdate.collectAsState()
            Box(Modifier.fillMaxSize()) {
                FenrirCarvedPanel(onClick = { open = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color(0xFFE2343F),
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    FenrirCarvedText(EmbeddedHost.readLabel, 15.dp)
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Switch side",
                        tint = if (LocalTopStyle.current == 0) FenrirGoldText else androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                // Fenrir: red dot when a new app version is out (Update is at the top of the menu).
                if (appUpdate != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 6.dp)
                            .size(10.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(accent),
                    )
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = open,
                    onDismissRequest = { open = false },
                    modifier = Modifier.width(224.dp).padding(horizontal = 6.dp),
                    shape = RoundedCornerShape(26.dp),
                    containerColor = androidx.compose.ui.graphics.Color(0xFF1C1C22).copy(alpha = 0.96f),
                    tonalElevation = 0.dp,
                    shadowElevation = 18.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        0.8.dp,
                        Brush.verticalGradient(listOf(white.copy(alpha = 0.32f), white.copy(alpha = 0.05f), white.copy(alpha = 0.12f))),
                    ),
                ) {
                    appUpdate?.let { u ->
                        FenrirUpdateMenuItem(u) { open = false }
                        androidx.compose.material3.HorizontalDivider(
                            color = white.copy(alpha = 0.08f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    FenrirModeItem(EmbeddedHost.watchLabel, Icons.Outlined.PlayArrow, false) {
                        open = false
                        context.findActivity()?.let(openWatch)
                    }
                    EmbeddedHost.openAniDrama?.let { openAniDrama ->
                        FenrirModeItem("Ani-drama", Icons.Outlined.Tv, false) {
                            open = false
                            context.findActivity()?.let(openAniDrama)
                        }
                    }
                    FenrirModeItem(EmbeddedHost.readLabel, Icons.AutoMirrored.Outlined.MenuBook, true) { open = false }
                }
            }
            }
            }
        }
    }
}

/** 0 = carved crown, 1 = luxury gold-and-black, 2 = plain glass (follows the library look). */
private val LocalTopStyle = androidx.compose.runtime.compositionLocalOf { 0 }

/** The crown picture's shape (width / height). */
private const val CrownRatio = 1440f / 300f
private val FenrirGoldText = androidx.compose.ui.graphics.Color(0xFFF2C96A)

/**
 * Fenrir: a button carved into one of the crown's wood panels. The wood behind the words is a
 * little darker; pressing it makes the panel glow gold for a moment.
 */
@Composable
private fun FenrirCarvedPanel(onClick: (() -> Unit)?, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val glow by androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f, label = "panelGlow")
    val style = LocalTopStyle.current
    val shape = if (style == 0) RoundedCornerShape(8.dp) else RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .then(if (style == 2) Modifier.fenrirReaderGlassPill() else Modifier)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = if (style == 0) 0.3f else 0f))
            .background(
                Brush.radialGradient(
                    listOf(androidx.compose.ui.graphics.Color(0xFFFFC060).copy(alpha = 0.45f * glow), androidx.compose.ui.graphics.Color.Transparent),
                ),
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * Gold letters set into the wood: a thin dark carved edge, polished gold (light at the top,
 * deeper gold at the bottom) and a soft warm glow. Sized in dp so it always fits the panel.
 */
@Composable
private fun FenrirCarvedText(
    text: String,
    size: androidx.compose.ui.unit.Dp,
    red: Boolean = false,
    letterSpacing: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val fs = with(density) { size.toSp() }
    val ls = with(density) { letterSpacing.toSp() }
    val colors = if (red) {
        listOf(androidx.compose.ui.graphics.Color(0xFFFF7070), androidx.compose.ui.graphics.Color(0xFFD01E2C))
    } else {
        listOf(androidx.compose.ui.graphics.Color(0xFFFFE89A), androidx.compose.ui.graphics.Color(0xFFDE9624))
    }
    val glow = if (red) androidx.compose.ui.graphics.Color(0xCCFF3040) else androidx.compose.ui.graphics.Color(0xCCFFB040)
    if (LocalTopStyle.current != 0) {
        // Luxury / Regular: plain white letters, READ in the red branding
        Text(
            text, modifier = modifier, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = fs, letterSpacing = ls, fontWeight = FontWeight.Bold,
                color = if (red) androidx.compose.ui.graphics.Color(0xFFE53340) else androidx.compose.ui.graphics.Color.White,
            ),
        )
        return
    }
    Box(modifier) {
        Text(
            text,
            maxLines = 1,
            softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = fs,
                letterSpacing = ls,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color(0xFF1C0C02),
                drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = with(density) { 2.5.dp.toPx() }),
            ),
        )
        Text(
            text,
            maxLines = 1,
            softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = fs,
                letterSpacing = ls,
                fontWeight = FontWeight.Bold,
                brush = Brush.verticalGradient(colors),
                shadow = androidx.compose.ui.graphics.Shadow(glow, androidx.compose.ui.geometry.Offset.Zero, with(density) { 7.dp.toPx() }),
            ),
        )
    }
}

@Composable
private fun FenrirModeItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val accent = eu.kanade.presentation.reader.FenrirAccent
    val white = androidx.compose.ui.graphics.Color.White
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(label, color = white, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = if (selected) accent else white) },
        trailingIcon = if (selected) {
            { Icon(Icons.Outlined.Check, contentDescription = null, tint = accent) }
        } else {
            null
        },
        onClick = onClick,
        modifier = Modifier
            .padding(vertical = 2.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent),
    )
}

/** Same glass as the Watch side's buttons: see-through tint, top sheen, light rim, soft shadow. */
private fun Modifier.fenrirReaderGlassPill(): Modifier = this
    .shadow(12.dp, CircleShape, ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f))
    .clip(CircleShape)
    .background(androidx.compose.ui.graphics.Color(0xFF26262E).copy(alpha = 0.92f))
    .background(Brush.verticalGradient(0f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f), 0.55f to androidx.compose.ui.graphics.Color.Transparent))
    .border(
        1.dp,
        Brush.linearGradient(
            0f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f),
            0.4f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
            1f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f),
        ),
        CircleShape,
    )

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}


/** Top of the Watch / Read menu when a new version is out: Update, then Install. */
@Composable
private fun FenrirUpdateMenuItem(u: eu.kanade.tachiyomi.EmbeddedHost.AppUpdateInfo, onDone: () -> Unit) {
    val accent = eu.kanade.presentation.reader.FenrirAccent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.14f))
            .clickable(enabled = !u.downloading) {
                eu.kanade.tachiyomi.EmbeddedHost.startAppUpdate?.invoke()
                if (u.ready) onDone()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Download, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(
                when {
                    u.error != null -> "Update failed · tap to retry"
                    u.downloading -> "Downloading ${((u.progress ?: 0f) * 100).toInt().coerceIn(0, 100)}%"
                    u.ready -> "Install update"
                    else -> "Update to ${u.version.removePrefix("fenrir-").substringAfterLast("-")}"
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color.White,
                maxLines = 1,
            )
            Text(
                if (u.ready) "Ready to install" else "New version ready",
                fontSize = 11.sp,
                color = androidx.compose.ui.graphics.Color(0xFFB8B8C2),
                maxLines = 1,
            )
        }
        if (!u.downloading) {
            Text(
                "✕",
                fontSize = 13.sp,
                color = androidx.compose.ui.graphics.Color(0xFF8E8E99),
                modifier = Modifier
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable { eu.kanade.tachiyomi.EmbeddedHost.dismissAppUpdate?.invoke(); onDone() }
                    .padding(6.dp),
            )
        }
    }
}

/**
 * Fenrir: FENRIR READ ▾ as a glass pill. On the library it opens a glass menu with the library's
 * tools (search, For you, filter & sort, a random book, checking for new chapters, more).
 */
@Composable
private fun FenrirReadWordmarkMenu(label: (@Composable () -> Unit)? = null) {
    val accent = eu.kanade.presentation.reader.FenrirAccent
    val white = androidx.compose.ui.graphics.Color.White
    val entry = FenrirReadMenu.current.value
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var more by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        // MugiVerse: the logo is the button for the same library menu
        // vertically centred, so the Library logo sits exactly where Cinema's does
        if (label != null) Box(
            Modifier
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = entry != null, onClickLabel = "Library menu") { more = false; open = true },
        ) { label() } else
        FenrirCarvedPanel(onClick = if (entry != null) ({ more = false; open = true }) else null) {
            Row(verticalAlignment = Alignment.Bottom) {
                FenrirCarvedText("FENRIR", 14.5.dp, letterSpacing = 1.dp, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.width(4.dp))
                FenrirCarvedText("READ", 9.dp, red = true, letterSpacing = 1.dp, modifier = Modifier.alignByBaseline())
            }
            if (entry != null) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Library menu",
                    tint = if (LocalTopStyle.current == 0) FenrirGoldText else androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (entry != null) {
            androidx.compose.material3.DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.width(248.dp).padding(horizontal = 6.dp),
                shape = RoundedCornerShape(26.dp),
                containerColor = androidx.compose.ui.graphics.Color(0xFF1C1C22).copy(alpha = 0.94f),
                tonalElevation = 0.dp,
                shadowElevation = 18.dp,
                border = androidx.compose.foundation.BorderStroke(
                    0.8.dp,
                    Brush.verticalGradient(listOf(white.copy(alpha = 0.32f), white.copy(alpha = 0.05f), white.copy(alpha = 0.12f))),
                ),
            ) {
                fun run(action: () -> Unit) {
                    open = false
                    action()
                }
                if (!more) {
                    if (LocalTopStyle.current != 2) FenrirMenuRow("Search your library", Icons.Outlined.Search) { run(entry.search) }
                    FenrirMenuRow("For you", Icons.Filled.AutoAwesome, tint = accent) { run(entry.forYou) }
                    FenrirMenuRow("Filter & sort", Icons.Outlined.FilterList, tint = if (entry.hasFilters) accent else white) { run(entry.filter) }
                    androidx.compose.material3.HorizontalDivider(
                        color = white.copy(alpha = 0.08f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    FenrirMenuRow("Open a random book", Icons.Outlined.Casino) { run(entry.random) }
                    FenrirMenuRow("Check for new chapters", Icons.Outlined.Refresh) { run(entry.checkNew) }
                    FenrirMenuRow("Library look", Icons.Outlined.GridView) { run { eu.kanade.presentation.library.components.FenrirLibraryLook.pickerOpen.value = true } }
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                        // the Library island's old tabs and header tiles live here now (design handoff: header ⋮)
                        val ctx = LocalContext.current
                        val menuScope = androidx.compose.runtime.rememberCoroutineScope()
                        androidx.compose.material3.HorizontalDivider(color = white.copy(alpha = 0.08f), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        // Modern has it in the bar at the bottom (never in the Private Library)
                        if (!eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && !eu.kanade.tachiyomi.vault.Vault.unlocked.value && eu.kanade.tachiyomi.EmbeddedHost.friendsAvailable?.invoke() == true) {
                            FenrirMenuRow("Friends", Icons.Outlined.Groups) {
                                run {
                                    generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
                                        .filterIsInstance<android.app.Activity>().firstOrNull()
                                        ?.let { a -> eu.kanade.tachiyomi.EmbeddedHost.friendsBook?.invoke(a, "home", "", null, "") }
                                }
                            }
                        }
                        FenrirMenuRow("Captain's Log", Icons.Outlined.MenuBook) { run { eu.kanade.tachiyomi.EmbeddedHost.voyage(ctx, "LOG") } }
                        FenrirMenuRow("Reading Assistant", MugiReadAssistantIcon) { run { eu.kanade.presentation.more.MugiReadingAssistant.open(ctx) } }
                        FenrirMenuRow("More & settings", Icons.Outlined.Settings) {
                            run { menuScope.launch { eu.kanade.tachiyomi.ui.home.HomeScreen.openTab(eu.kanade.tachiyomi.ui.home.HomeScreen.Tab.More(toDownloads = false)) } }
                        }
                    }
                    if (entry.more.isNotEmpty()) {
                        FenrirMenuRow("More options", Icons.Outlined.MoreVert) { more = true }
                    }
                } else {
                    FenrirMenuRow("Back", Icons.AutoMirrored.Outlined.ArrowBack, tint = accent) { more = false }
                    androidx.compose.material3.HorizontalDivider(
                        color = white.copy(alpha = 0.08f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    entry.more.forEach { (label, action) ->
                        FenrirMenuRow(label, null) { run(action) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FenrirMenuRow(
    label: String,
    icon: ImageVector?,
    tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.White,
    onClick: () -> Unit,
) {
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(label, color = androidx.compose.ui.graphics.Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
        leadingIcon = if (icon != null) {
            { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
        } else {
            null
        },
        onClick = onClick,
        modifier = Modifier
            .padding(vertical = 1.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(18.dp)),
    )
}


/**
 * MugiVerse on Read: the captain's cabin behind the MugiVerse logo with a gold READ ribbon (tap
 * it for the library menu: looks, filters, import…), then Search and the bell (app updates).
 */
/**
 * The Read header shown over Captain's Quarters while Read is locked: identical look (so nothing
 * moves when the door opens), but no library menu or More, and Log / Surprise ask to unlock first.
 */
@Composable
fun MugiReadLockedHeader(guard: (() -> Unit) -> Unit, modifier: Modifier = Modifier, clear: Boolean = false) {
    if (clear) MugiReadModernHeader(modifier, guard, clear = true) else MugiReadHeader(modifier, guard)
}

@Composable
private fun MugiReadHeader(modifier: Modifier, guard: ((() -> Unit) -> Unit)? = null) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        MugiReadModernHeader(modifier, guard)
        return
    }
    val gold = androidx.compose.ui.graphics.Color(0xFFD9B26A)
    val appUpdate by eu.kanade.tachiyomi.EmbeddedHost.appUpdate.collectAsState()
    var bell by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(
        modifier
            .fillMaxWidth()
            .mugiCabin(header = true)
            // a carved beam along the bottom edge, with a soft shadow falling on the shelves below,
            // so the books slide under the ceiling instead of against a hard cut
            .drawWithContent {
                drawContent()
                val h = size.height
                drawRect(
                    Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFF3A2414), androidx.compose.ui.graphics.Color(0xFF1C110A)), startY = h - 6.dp.toPx(), endY = h),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, h - 6.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width, 6.dp.toPx()),
                )
                drawRect(
                    androidx.compose.ui.graphics.Color(0xFFB98A42).copy(alpha = 0.85f),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, h - 6.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()),
                )
                drawRect(
                    Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f), androidx.compose.ui.graphics.Color.Transparent), startY = h, endY = h + 22.dp.toPx()),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, h),
                    size = androidx.compose.ui.geometry.Size(size.width, 22.dp.toPx()),
                )
            },
    ) {
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f), androidx.compose.ui.graphics.Color.Transparent)),
            ),
        )
        // the rope rigging in the top-right corner, behind the header buttons (left out with fewer decorations)
        if (eu.kanade.tachiyomi.EmbeddedHost.showDecorations?.invoke() != false) Box(Modifier.matchParentSize().clipToBounds()) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.read_rigging_corner),
                contentDescription = null,
                alpha = 0.55f,
                modifier = Modifier.align(Alignment.TopEnd).size(width = 104.dp, height = 98.dp),
            )
        }
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.displayCutout.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))
                .fillMaxWidth(),
        ) {
            // wide window (unfolded, tablet, landscape): one row with Settings beside Alerts;
            // otherwise two rows with a gear on top. Decided by the window's width, and by
            // whether the one-row header really fits at this font size.
            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val expanded = maxWidth >= 600.dp && maxWidth >= (176.dp + 64.dp * 4 + 48.dp) * fontScale.coerceAtLeast(1f)
            val compact = !expanded
            val settings = MugiReadMore.open?.takeIf { guard == null }
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (compact) 106.dp else 84.dp)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            val narrow = false
            val panel = RoundedCornerShape(14.dp)
            // the same walnut panel with a thin brass edge as Watch and Ani-Drama
            Box(
                Modifier
                    .matchParentSize()
                    .clip(panel)
                    .border(1.dp, Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFFF1CF7E), androidx.compose.ui.graphics.Color(0xFF8A6526))), panel),
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_walnut_panel),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0x14FFFFFF), androidx.compose.ui.graphics.Color(0x33000000)))))
            }
            Row(
                Modifier.matchParentSize().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
            ) {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    val more = MugiReadMore.open
                    val scale = (maxWidth / 176.dp).coerceIn(0.6f, 1f)
                    Box(
                        Modifier.graphicsLayer {
                            scaleX = scale; scaleY = scale
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                        },
                    ) {
                        Box(Modifier.width(176.dp).height(70.dp)) {
                            val readLogo: @Composable () -> Unit = {
                                Box(Modifier.width(176.dp).height(70.dp)) {
                                    androidx.compose.foundation.Image(
                                        androidx.compose.ui.res.painterResource(if (eu.kanade.tachiyomi.EmbeddedHost.modernLook) eu.kanade.tachiyomi.R.drawable.mugi_logo_modern else eu.kanade.tachiyomi.R.drawable.mugi_logo),
                                        contentDescription = "MugiVerse",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        modifier = Modifier.width(168.dp).height(46.dp),
                                    )
                                    Text(
                                        "READ ▾",
                                        color = androidx.compose.ui.graphics.Color(0xFF2E180A),
                                        fontFamily = MugiPlayfair,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                        fontSize = 14.sp,
                                        letterSpacing = 0.5.sp,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .offset(x = 22.dp, y = (-2).dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFFF3C75F), androidx.compose.ui.graphics.Color(0xFFB98222))))
                                            .padding(horizontal = 16.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (guard == null) FenrirReadWordmarkMenu(label = readLogo) else readLogo()
                        }
                    }
                }
                val voyageCtx = LocalContext.current
                androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.End) {
                // compact: the gear on its own above the buttons
                if (compact && settings != null) {
                    MugiSettingsGear(voyage = true, selected = MugiReadMore.selected, onClick = settings)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                ) {
                if (eu.kanade.tachiyomi.EmbeddedHost.openVoyage != null) {
                    MugiReadHeaderTile("Log", narrow, compact = compact, onClick = { val go = { eu.kanade.tachiyomi.EmbeddedHost.voyage(voyageCtx, "LOG") }; if (guard != null) guard(go) else go() }) {
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_log_ship),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                            modifier = Modifier.size(width = 38.dp, height = 30.dp),
                        )
                    }
                    MugiReadHeaderTile("Surprise", narrow, compact = compact, onClick = { val go = { eu.kanade.tachiyomi.EmbeddedHost.voyage(voyageCtx, "SURPRISE") }; if (guard != null) guard(go) else go() }) {
                        MugiChestIcon(Modifier.size(width = 38.dp, height = 30.dp))
                    }
                }
                Box {
                    val extUpdates = rememberMugiExtUpdates()
                    MugiReadHeaderTile("Alerts", narrow, compact = compact, onClick = { bell = true }, badge = appUpdate != null || extUpdates.count > 0) {
                        Icon(Icons.Outlined.Notifications, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFFE9BE5A), modifier = Modifier.size(30.dp))
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = bell,
                        onDismissRequest = { bell = false; mugiForgetFinishedUpdates() },
                        modifier = Modifier.width(240.dp).padding(horizontal = 6.dp),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = androidx.compose.ui.graphics.Color(0xFF1E140C),
                        border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFFC9954D)),
                    ) {
                        val u = appUpdate
                        if (u != null) FenrirUpdateMenuItem(u) { bell = false }
                        if (extUpdates.show) MugiExtUpdatesMenuItem(extUpdates, androidx.compose.ui.graphics.Color(0xFFE9BE5A)) { bell = false }
                        if (u == null && !extUpdates.show) {
                            Text(
                                "You're all caught up",
                                color = androidx.compose.ui.graphics.Color(0xFFB9B3A8),
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
                // wide: Settings as one more button, label under the gear
                if (!compact && settings != null) {
                    MugiReadHeaderTile("Settings", narrow, onClick = settings) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFFE9BE5A), modifier = Modifier.size(28.dp))
                    }
                }
                }
                }
            }
        }
        }
        if (guard == null) MugiLogoTip(Modifier.align(Alignment.BottomStart).offset(x = 14.dp, y = 30.dp))
    }
}


/**
 * MugiVerse: "▲ Tap the logo for Search, Filter & sort, For you…", the first few times Read opens
 * (tap it to hide it for good). Nothing to see after that; the ▾ on READ stays as the cue.
 */
@Composable
private fun MugiLogoTip(modifier: Modifier) {
    val context = LocalContext.current
    val prefs = androidx.compose.runtime.remember { context.getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("fenrir_ui"), android.content.Context.MODE_PRIVATE) }
    var show by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (prefs.getInt("mugi_logo_tip_seen", 0) >= 4) return@LaunchedEffect
        // after the opening animation, and only for a few seconds
        kotlinx.coroutines.delay(3500)
        prefs.edit().putInt("mugi_logo_tip_seen", prefs.getInt("mugi_logo_tip_seen", 0) + 1).apply()
        show = true
        kotlinx.coroutines.delay(6000)
        show = false
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = show,
        modifier = modifier.wrapContentSize(unbounded = true),
        enter = androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.fadeOut(),
    ) {
        Text(
            "▲ Tap the logo for Search, Filter & sort, For you…",
            color = androidx.compose.ui.graphics.Color(0xFF2E180A),
            fontSize = 12.sp,
            maxLines = 1,
            modifier = Modifier
                .shadow(6.dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp))
                .background(androidx.compose.ui.graphics.Color(0xFFE2BA72))
                .clickable { prefs.edit().putInt("mugi_logo_tip_seen", 99).apply(); show = false }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/** A brass-edged header button for Read: icon with a small label (icon only on narrow screens). */
@Composable
private fun MugiReadHeaderTile(
    label: String,
    narrow: Boolean,
    onClick: () -> Unit,
    badge: Boolean = false,
    compact: Boolean = false,
    icon: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        Modifier
            .size(width = if (compact) 54.dp else if (narrow) 48.dp else 60.dp, height = if (compact) 48.dp else if (narrow) 56.dp else 64.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFF3A2414), androidx.compose.ui.graphics.Color(0xFF1C110A))))
            .border(1.dp, Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFFF1CF7E), androidx.compose.ui.graphics.Color(0xFF7A5520))), shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (compact) Box(Modifier.size(width = 30.dp, height = 22.dp), contentAlignment = Alignment.Center) { icon() } else icon()
            if (!narrow) {
                Text(label, color = androidx.compose.ui.graphics.Color(0xFFF0E4CC), fontFamily = MugiPlayfair, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = if (compact) 10.sp else 12.sp, maxLines = 1, lineHeight = if (compact) 11.sp else 13.sp)
            }
        }
        if (badge) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 5.dp).size(8.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape).background(eu.kanade.presentation.reader.FenrirAccent),
            )
        }
    }
}


/**
 * Modern Read header: brand mark + MugiVerse with the READ pill (opens the library menu), then
 * Log · Surprise · Alerts · More as plain icons with labels. Stays put while the page scrolls.
 */
@Composable
private fun MugiReadModernHeader(modifier: Modifier, guard: ((() -> Unit) -> Unit)?, clear: Boolean = false) {
    val text = androidx.compose.ui.graphics.Color(0xFFF5F7FA)
    val border = androidx.compose.ui.graphics.Color(0xFF2E323D)
    val amber = androidx.compose.ui.graphics.Color(0xFF19F4FF) // Modern Read: ice blue throughout, READ pill included (Silent Reveal brief)
    val appUpdate by eu.kanade.tachiyomi.EmbeddedHost.appUpdate.collectAsState()
    var bell by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val ctx = LocalContext.current
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .fillMaxWidth()
            // owner Dec 18: the Library matches the island (navy; the red island's plum in the Private Library)
            .background(if (guard != null && !clear) androidx.compose.ui.graphics.Color(0xFF0D0F12) else androidx.compose.ui.graphics.Color.Transparent)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.displayCutout.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal)),
    ) {
        // Same geometry as Cinema's header (MugiShell.MugiModernHeader + MugiAether.environmentTop):
        // 2 dp under the status bar, a 76 dp logo row whose tabs start 72 dp down, logo 34 dp, and the
        // four tiles Log · Assistant · Surprise · Alerts sharing the width the same way, so switching
        // Cinema ↔ Library never moves the logo, the icons or the tabs.
        val compact = maxWidth < 360.dp
        val tileW = if (compact) null else ((maxWidth - 24.dp - 150.dp) / 4).coerceIn(58.dp, 76.dp)
        val narrow = false
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(70.dp)) {
        // design handoff (prototype "Library" header): title, then Search · Surprise · Alerts · ⋮ (Library menu, which
        // also holds Captain's Log, the Reading Assistant and More & settings). No Cinema | Library tabs: the dock's
        // Watch circle switches.
        Row(
            Modifier.fillMaxWidth().height(70.dp).padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // the cover has its own big title under the book
            Text(if (clear) "" else "Library", color = text, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            @Composable fun headIcon(icon: ImageVector, label: String, badge: Boolean = false, onClick: () -> Unit) {
                Box(
                    Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label, onClick = onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = label, tint = text, modifier = Modifier.size(24.dp))
                    if (badge) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(amber))
                }
            }
            headIcon(Icons.Outlined.Search, "Search your library") {
                val go = { FenrirReadMenu.current.value?.search?.invoke() ?: Unit }; if (guard != null) guard(go) else go()
            }
            // owner Dec 18 (final): Search · Surprise · Alerts · ⋮ up here; Friends is in the bar at the bottom (Dec 24)
            headIcon(Icons.Outlined.CardGiftcard, "Surprise") {
                val go = { eu.kanade.tachiyomi.EmbeddedHost.voyage(ctx, "SURPRISE") }; if (guard != null) guard(go) else go()
            }
            Box {
                val extUpdates = rememberMugiExtUpdates()
                headIcon(Icons.Outlined.Notifications, "Alerts", badge = appUpdate != null || extUpdates.count > 0) { bell = true }
                androidx.compose.material3.DropdownMenu(
                    expanded = bell,
                    onDismissRequest = { bell = false; mugiForgetFinishedUpdates() },
                    modifier = Modifier.width(240.dp).padding(horizontal = 6.dp),
                    shape = RoundedCornerShape(18.dp),
                    containerColor = eu.kanade.presentation.components.MugiIslandLook.Sheet,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MugiReadGlass.Edge),
                ) {
                    val u = appUpdate
                    if (u != null) FenrirUpdateMenuItem(u) { bell = false }
                    // owner Dec 20: extension updates in Alerts too
                    if (extUpdates.show) MugiExtUpdatesMenuItem(extUpdates, amber) { bell = false }
                    if (u == null && !extUpdates.show) Text("You're all caught up", color = androidx.compose.ui.graphics.Color(0xFFB9BEC9), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
            Box(Modifier.size(48.dp)) {
                if (guard == null) FenrirReadWordmarkMenu(label = {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Library menu", tint = text, modifier = Modifier.size(24.dp))
                    }
                })
            }
        }
        }
        }
    }
}

@Composable
private fun MugiReadModernTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    narrow: Boolean,
    badge: Boolean = false,
    selected: Boolean = false,
    compact: Boolean = false,
    width: androidx.compose.ui.unit.Dp? = null,
    stateText: String? = null,
    onClick: () -> Unit,
) {
    val tint = if (selected) androidx.compose.ui.graphics.Color(0xFF19F4FF) else androidx.compose.ui.graphics.Color(0xFFF5F7FA)
    // identical to Cinema's MugiHeaderTile (Modern): size, icon box, 3 dp gap, 12 sp label
    Box(
        Modifier
            .size(width = width ?: if (compact) 52.dp else if (narrow) 48.dp else 58.dp, height = if (compact) 48.dp else 56.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label; if (stateText != null) stateDescription = stateText },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(if (compact) 20.dp else 24.dp), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(if (compact) 20.dp else 24.dp))
            }
            if (!narrow) androidx.compose.foundation.layout.Spacer(Modifier.height(3.dp))
            if (!narrow) Text(label, color = tint, fontSize = if (compact) 10.sp else 12.sp, maxLines = 1, lineHeight = if (compact) 12.sp else 14.sp)
        }
        if (badge) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp).size(8.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color(0xFFE91D42)),
            )
        }
    }
}

/** The small ringed-planet brand mark (drawn, crisp at any size). */
@Composable
internal fun MugiPlanetMarkRead(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val r = size.minDimension * 0.30f
        val c = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2)
        drawCircle(
            Brush.linearGradient(
                listOf(androidx.compose.ui.graphics.Color(0xFFFFC24A), androidx.compose.ui.graphics.Color(0xFFE8562A)),
                start = androidx.compose.ui.geometry.Offset(c.x - r, c.y - r),
                end = androidx.compose.ui.geometry.Offset(c.x + r, c.y + r),
            ),
            r, c,
        )
        withTransform({ rotate(-18f, c) }) {
            drawOval(
                androidx.compose.ui.graphics.Color(0xFFFFD27A),
                topLeft = androidx.compose.ui.geometry.Offset(c.x - r * 1.65f, c.y - r * 0.42f),
                size = androidx.compose.ui.geometry.Size(r * 3.3f, r * 0.84f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.06f),
            )
        }
    }
}

/**
 * MugiVerse header Settings gear (compact header: on its own, top right). Modern: a clean gear;
 * Voyage: antique brass. 48dp to tap.
 */
@Composable
internal fun MugiSettingsGear(voyage: Boolean, selected: Boolean, onClick: () -> Unit) {
    val tint = when {
        voyage -> androidx.compose.ui.graphics.Color(0xFFE9BE5A)
        selected -> androidx.compose.ui.graphics.Color(0xFF19F4FF)
        else -> androidx.compose.ui.graphics.Color(0xFFF5F7FA)
    }
    Box(
        Modifier
            .size(48.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Settings", onClick = onClick)
            .semantics { contentDescription = "Settings" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Settings, contentDescription = null, tint = tint, modifier = Modifier.size(if (voyage) 26.dp else 24.dp))
    }
}


/** Cinema | Library tabs for the Library side (Modern), matching Cinema's own row: 44 dp, ice-blue underline. */
@Composable
private fun MugiEnvironmentTabs(onCinema: () -> Unit) {
    val accent = androidx.compose.ui.graphics.Color(0xFF19F4FF)
    Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 16.dp)) {
        listOf("Cinema" to false, "Library" to true).forEach { (label, selected) ->
            androidx.compose.foundation.layout.Column(
                Modifier.weight(1f).fillMaxHeight()
                    .clickable(enabled = !selected, role = Role.Tab, onClickLabel = "Open $label") { onCinema() }
                    .semantics { this.selected = selected },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Bottom,
            ) {
                Text(
                    label,
                    color = if (selected) androidx.compose.ui.graphics.Color(0xFFF5F7FA) else androidx.compose.ui.graphics.Color(0xFFB9BEC9),
                    fontSize = 16.sp,
                    fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
                    maxLines = 1,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth(0.86f).height(3.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (selected) accent else androidx.compose.ui.graphics.Color.Transparent),
                )
            }
        }
    }
}


/** The Modern Assistant icon (same drawing as Cinema's MugiAether.AssistantIcon). */
internal val MugiReadAssistantIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "MugiAssistant", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.addPathNodes(
            "M7,3.5 H17 A4.5,4.5 0,0 1,21.5 8 V14 A4.5,4.5 0,0 1,17 18.5 H11 L6.5,21 V18.4 A4.5,4.5 0,0 1,2.5 14 V8 A4.5,4.5 0,0 1,7 3.5 Z",
        ),
        fill = null,
        stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color(0xFFF5F5F7)),
        strokeLineWidth = 1.9f,
        strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.addPathNodes(
            "M12,6.8 Q12.8,10.2 16.2,11 Q12.8,11.8 12,15.2 Q11.2,11.8 7.8,11 Q11.2,10.2 12,6.8 Z",
        ),
        fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color(0xFFF5F5F7)),
    ).build()
}


/** What the Alerts bell knows about extension updates: apk extensions, novel plugins, and the shared update queue. */
internal class MugiExtUpdates(
    val apk: List<eu.kanade.tachiyomi.extension.model.Extension.Installed>,
    val js: List<eu.kanade.tachiyomi.jsplugin.model.InstalledJsPlugin>,
    val queue: List<eu.kanade.presentation.browse.FenrirUpdateQueue.Item>,
    val running: Boolean,
) {
    val count: Int get() = apk.size + js.size
    /** There's something to show in Alerts (also while updating, and what became of it). */
    val show: Boolean get() = count > 0 || queue.isNotEmpty()
}

@Composable
internal fun rememberMugiExtUpdates(): MugiExtUpdates {
    val manager = androidx.compose.runtime.remember { uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.extension.ExtensionManager>() }
    val plugins = androidx.compose.runtime.remember { uy.kohesive.injekt.Injekt.get<eu.kanade.tachiyomi.jsplugin.JsPluginManager>() }
    val installed by manager.installedExtensionsFlow.collectAsState()
    val js by plugins.installedPlugins.collectAsState()
    val available by plugins.availablePlugins.collectAsState()
    val queue by eu.kanade.presentation.browse.FenrirUpdateQueue.items.collectAsState()
    val running by eu.kanade.presentation.browse.FenrirUpdateQueue.running.collectAsState()
    return androidx.compose.runtime.remember(installed, js, available, queue, running) {
        MugiExtUpdates(installed.filter { it.hasUpdate }, js.filter { i -> available.any { it.id == i.plugin.id && it.version != i.plugin.version } }, queue, running)
    }
}

/**
 * Alerts row: "N extension updates" with Update all right here, its progress, and Try again for any that failed
 * (owner Dec 23: no trip to another page). Tapping the words still opens Browse › Extensions.
 */
@Composable
internal fun MugiExtUpdatesMenuItem(updates: MugiExtUpdates, accent: androidx.compose.ui.graphics.Color, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val white = androidx.compose.ui.graphics.Color(0xFFF5F7FA)
    val soft = androidx.compose.ui.graphics.Color(0xFFB9BEC9)
    val states = eu.kanade.presentation.browse.FenrirUpdateQueue.State.entries.associateWith { st -> updates.queue.filter { it.state == st } }
    val done = states.getValue(eu.kanade.presentation.browse.FenrirUpdateQueue.State.Done).size
    val failed = states.getValue(eu.kanade.presentation.browse.FenrirUpdateQueue.State.Failed)
    val total = updates.queue.size
    val title = when {
        updates.running -> "Updating ${(done + failed.size + 1).coerceAtMost(total)} of $total"
        failed.isNotEmpty() -> if (failed.size == 1) "1 didn't update" else "${failed.size} didn't update"
        updates.count == 1 -> "1 extension update"
        updates.count > 1 -> "${updates.count} extension updates"
        else -> "Extensions updated"
    }
    val under = when {
        updates.running -> states.getValue(eu.kanade.presentation.browse.FenrirUpdateQueue.State.Working).firstOrNull()?.name ?: "Starting"
        failed.isNotEmpty() -> failed.joinToString { it.name }
        updates.count > 0 -> "See the list"
        else -> "You're all caught up"
    }
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Open Extensions") {
                    onDone()
                    runCatching { eu.kanade.tachiyomi.data.notification.NotificationReceiver.openExtensionsPendingActivity(ctx).send() }
                }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Notifications, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(title, color = white, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
                Text(under, color = soft, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        if (updates.running) {
            Box(Modifier.padding(horizontal = 6.dp, vertical = 6.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(androidx.compose.ui.graphics.Color(0x33FFFFFF))) {
                Box(Modifier.fillMaxWidth(((done + failed.size + 0.5f) / total.coerceAtLeast(1)).coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(3.dp)).background(accent))
            }
        }
        val action = when {
            updates.running -> "Stop"
            failed.isNotEmpty() -> "Try again"
            updates.count > 1 -> "Update all"
            updates.count == 1 -> "Update"
            else -> null
        }
        if (action != null) Box(
            Modifier.padding(top = 4.dp, bottom = 4.dp).fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp))
                .background(if (updates.running) androidx.compose.ui.graphics.Color(0x24FFFFFF) else accent)
                .clickable(role = Role.Button, onClickLabel = action) {
                    when {
                        updates.running -> eu.kanade.presentation.browse.FenrirUpdateQueue.stop()
                        failed.isNotEmpty() -> failed.forEach { eu.kanade.presentation.browse.FenrirUpdateQueue.retry(it.key) }
                        else -> eu.kanade.presentation.library.components.MugiExtensionUpdates.updateAll(updates.apk, updates.js)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(action, color = if (updates.running) white else androidx.compose.ui.graphics.Color(0xFF07131A), fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
        }
    }
}

/** "Extensions updated" is said once; anything that failed stays until it's tried again. */
internal fun mugiForgetFinishedUpdates() {
    val q = eu.kanade.presentation.browse.FenrirUpdateQueue
    if (!q.running.value && q.items.value.all { it.state == eu.kanade.presentation.browse.FenrirUpdateQueue.State.Done }) q.dismiss()
}
