package eu.kanade.presentation.more.atlas2

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiPlayfair
import eu.kanade.presentation.more.plusGlass

/**
 * Reading Atlas 2.0 look: Modern = graphite glass with the shared accent (MugiReadGlass via plusGlass); pirate /
 * Voyage = warm wood with gold edges and Playfair headings. Every colour comes from here, so both themes stay in step.
 */
internal object A2 {
    val modern: Boolean get() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val Bg get() = if (modern) eu.kanade.presentation.components.MugiIslandLook.base() else Color(0xFF140E09)
    val Card get() = if (modern) eu.kanade.presentation.components.MugiIslandLook.Plain else Color(0xFF2C1D12)
    val Text get() = if (modern) eu.kanade.presentation.components.MugiScreenColors.Ivory else Color(0xFFF5E8D0)
    val Muted get() = if (modern) eu.kanade.presentation.components.MugiScreenColors.Secondary else Color(0xFFC8BAA5)
    val Accent get() = if (modern) eu.kanade.presentation.components.MugiScreenColors.Mark else Color(0xFFE2BD6B)
    val OnAccent get() = if (modern) eu.kanade.presentation.components.MugiScreenColors.OnMark else Color(0xFF2B1A0C)
    val Edge get() = if (eu.kanade.presentation.components.MugiGlass.settings) eu.kanade.presentation.components.MugiGlass.line else if (modern) Color(0x33FFFFFF) else Color(0xCCB98A3E)
    val Good get() = if (eu.kanade.presentation.components.MugiGlass.light) Color(0xFF14653A) else Color(0xFF4CD787)
    val Warn get() = if (eu.kanade.presentation.components.MugiGlass.light) Color(0xFF8A5200) else Color(0xFFFFB547)
    val Track get() = if (eu.kanade.presentation.components.MugiGlass.settings) eu.kanade.presentation.components.MugiGlass.track else if (modern) Color(0x26FFFFFF) else Color(0x33E2BD6B)
    val Heading: FontFamily? get() = if (modern) null else MugiPlayfair
}

/** Card surface for the current theme. */
internal fun Modifier.a2Card(radius: Dp = 18.dp, selected: Boolean = false): Modifier {
    if (A2.modern) return this.plusGlass(radius = radius, selected = selected)
    val shape = RoundedCornerShape(radius)
    return this.clip(shape)
        .background(if (selected) Brush.verticalGradient(listOf(Color(0xFFF6D88E), Color(0xFFD4AF65), Color(0xFFA87832))) else Brush.verticalGradient(listOf(Color(0xFF36241A), Color(0xFF26180F))))
        .border(1.dp, A2.Edge, shape)
}

@Composable
internal fun A2Title(text: String, modifier: Modifier = Modifier, size: Int = 20) {
    Text(
        text, color = A2.Text, fontSize = size.sp, fontWeight = FontWeight.Bold, fontFamily = A2.Heading, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
internal fun A2Section(title: String, subtitle: String? = null, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            A2Title(title)
            if (subtitle != null) Text(subtitle, color = A2.Muted, fontSize = 13.sp, lineHeight = 17.sp)
        }
        trailing()
    }
}

@Composable
internal fun A2Note(text: String, modifier: Modifier = Modifier, color: Color = A2.Muted) {
    Text(text, color = color, fontSize = 12.sp, lineHeight = 16.sp, modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

@Composable
internal fun A2Button(label: String, modifier: Modifier = Modifier, filled: Boolean = true, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.defaultMinSize(minHeight = 48.dp)
            .then(if (filled) Modifier.a2Card(radius = 24.dp, selected = enabled) else Modifier.a2Card(radius = 24.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val c = if (filled && enabled) A2.OnAccent else A2.Text
        if (icon != null) { Icon(icon, contentDescription = null, tint = c, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(label, color = c, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Small status pill ("Found in your sources", "Spoiler Shield active"). */
@Composable
internal fun A2Pill(label: String, color: Color = A2.Accent, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp)) }
        Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun A2ShieldPill(detail: String = "Spoiler Shield active") = A2Pill(detail, A2.Good, Icons.Outlined.Shield)

@Composable
internal fun A2Chip(label: String, selected: Boolean, icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 44.dp).a2Card(radius = 14.dp, selected = selected)
            .clickable(role = Role.Checkbox, onClickLabel = label, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (selected) A2.OnAccent else A2.Text
        if (icon != null) { Icon(icon, contentDescription = null, tint = c, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(label, color = c, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** A tool tile: icon, title and a one-line purpose (Expedition / Companion / Story Paths). */
@Composable
internal fun A2Tile(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 72.dp).a2Card(radius = 16.dp)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Open $title", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) A2.Accent else A2.Muted, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) A2.Text else A2.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = A2.Muted, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Tiles in rows of [columns]. */
@Composable
internal fun A2TileGrid(columns: Int, tiles: List<@Composable (Modifier) -> Unit>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Cover art, or a neutral placeholder (book icon) — never generated art. */
@Composable
internal fun A2Cover(model: Any?, modifier: Modifier = Modifier, radius: Dp = 10.dp, description: String? = null) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.clip(shape).background(A2.Card), contentAlignment = Alignment.Center) {
        if (model != null) AsyncImage(model = model, contentDescription = description, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Outlined.AutoStories, contentDescription = description, tint = A2.Muted.copy(alpha = 0.6f), modifier = Modifier.size(28.dp))
    }
}

@Composable
internal fun A2Progress(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(A2.Track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(A2.Accent))
    }
}

/** Loading skeleton blocks (soft pulse; no shimmer sweep, cheap to draw). */
@Composable
internal fun A2Skeleton(heights: List<Dp> = listOf(180.dp, 96.dp, 96.dp)) {
    val t = rememberInfiniteTransition(label = "a2sk")
    val a by t.animateFloat(0.45f, 0.85f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a2ska")
    Column(Modifier.padding(top = 8.dp).semantics { contentDescription = "Loading" }) {
        heights.forEach { h -> Box(Modifier.fillMaxWidth().height(h).padding(horizontal = 14.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(A2.Card.copy(alpha = a))) }
    }
}

/** Offline / partial / error banner with an optional Retry. */
@Composable
internal fun A2Banner(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).a2Card(radius = 14.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = A2.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
        if (action != null && onAction != null) Text(
            action, color = A2.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 10.dp, vertical = 12.dp),
        )
    }
}

/** Empty state as an invitation: what to do next, with one action. */
@Composable
internal fun A2Empty(title: String, message: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = A2.Accent, modifier = Modifier.size(44.dp))
        Text(title, color = A2.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = A2.Heading, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(message, color = A2.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null && onAction != null) A2Button(action, onClick = onAction)
    }
}

/** A plain glass panel. */
@Composable
internal fun A2Panel(modifier: Modifier = Modifier, padding: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).a2Card().padding(padding), content = content)
}

/** A row with cover, title, subtitle, optional pill and trailing action (Recommended / results / directory). */
@Composable
internal fun A2Row(
    cover: Any?,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    detail: String? = null,
    pill: (@Composable () -> Unit)? = null,
    coverWidth: Dp = 64.dp,
    showCover: Boolean = true,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = { if (onClick != null) Text("›", color = A2.Muted, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 8.dp)) },
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).a2Card(radius = 16.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCover) {
            A2Cover(cover, Modifier.width(coverWidth).aspectRatio(2f / 3f))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = A2.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, color = A2.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(detail, color = A2.Muted, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (pill != null) Box(Modifier.padding(top = 4.dp)) { pill() }
        }
        trailing()
    }
}

internal val A2PanelShape: Shape = RoundedCornerShape(18.dp)

/** Glass search / text field with an IME action (Search or Done). */
@Composable
internal fun A2TextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    leading: ImageVector? = null,
    onSubmit: (() -> Unit)? = null,
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value, onValueChange = onValueChange, singleLine = singleLine,
        textStyle = androidx.compose.ui.text.TextStyle(color = A2.Text, fontSize = 15.sp),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(A2.Accent),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = if (onSubmit != null) androidx.compose.ui.text.input.ImeAction.Search else androidx.compose.ui.text.input.ImeAction.Done),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSubmit?.invoke() }, onDone = { onSubmit?.invoke() }),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Row(Modifier.heightIn(min = 52.dp).a2Card(radius = 16.dp).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top) {
                if (leading != null) { Icon(leading, contentDescription = null, tint = A2.Muted, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, color = A2.Muted, fontSize = 15.sp, maxLines = if (singleLine) 1 else 3)
                    inner()
                }
            }
        },
    )
}

/** On/off row with a switch (Source availability, Companion opt-in). */
@Composable
internal fun A2Switch(title: String, subtitle: String, checked: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).a2Card(radius = 16.dp)
            .clickable(role = Role.Switch, onClickLabel = title) { onChange(!checked) }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, contentDescription = null, tint = A2.Accent, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = A2.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = A2.Muted, fontSize = 12.sp, lineHeight = 15.sp)
        }
        androidx.compose.material3.Switch(
            checked = checked, onCheckedChange = null,
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(A2.Accent), checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(A2.OnAccent)),
        )
    }
}
