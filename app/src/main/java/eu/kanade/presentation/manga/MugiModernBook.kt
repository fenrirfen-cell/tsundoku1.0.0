package eu.kanade.presentation.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.daysUntil

/**
 * MugiVerse book page tokens: the redesigned reading details screen in both MugiVerse styles.
 * Modern is flat graphite + amber; Voyage is navy, walnut, brass and gold. Off MugiVerse, the old
 * look stays (`on` is false).
 */
internal object MugiBook {
    /** The redesigned book page is used (any MugiVerse style). */
    val on: Boolean get() = eu.kanade.tachiyomi.EmbeddedHost.isMugi
    val modern: Boolean get() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val voyage: Boolean get() = on && !modern
    /** The open book is in the Secret Library: its glass accents (Resume row, source pick) turn red like that island. */
    val secret = androidx.compose.runtime.mutableStateOf(false)
    val glassAccent: Color get() = if (secret.value) Color(0xFFFF797D) else Color(0xFF19F4FF)
    val Bg: Color get() = if (voyage) Color(0xFF071521) else Color(0xFF121316)
    val Card: Color get() = if (voyage) Color(0xFF0B1B29) else Color(0xFF1D1F25)
    val Sheet: Color get() = if (voyage) Color(0xFF0B1B29) else Color(0xFF17181C)
    /** The theme accent: ice blue (Modern, #7DD3FC) or gold (Voyage / pirate). */
    val Amber: Color get() = if (voyage) Color(0xFFF3BD59) else Color(0xFF19F4FF)
    /** Text / icons drawn on the accent: dark ink on ice blue, dark brown on gold. */
    val OnAmber: Color get() = if (voyage) Color(0xFF2A1704) else Color(0xFF06222E)
    val Text: Color get() = if (voyage) Color(0xFFF7EBD6) else Color(0xFFF4F4F5)
    val Muted: Color get() = if (voyage) Color(0xFFC9C0AE) else Color(0xFFA1A1AA)
    val Border: Color get() = if (voyage) Color(0x8CD9A64F) else Color(0xFF303139)
    val Brass = Color(0xFFD9A64F)
    val Walnut = Color(0xFF392217)
    // status colours follow the real state, not the theme
    val Online = Color(0xFF69C5A4)
    val Warn = Color(0xFFE9B65A)
    val Down = Color(0xFFE5796F)
    /** Headings: serif in Voyage, the app font in Modern. */
    val Heading: androidx.compose.ui.text.font.FontFamily?
        get() = if (voyage) eu.kanade.presentation.components.MugiPlayfair else null
}

/** Voyage: dark walnut behind a card (the app's own walnut panel, darkened so text stays readable). */
internal fun androidx.compose.ui.Modifier.mugiWalnut(): androidx.compose.ui.Modifier = composed {
    if (!MugiBook.voyage) return@composed this
    val painter = androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_walnut_panel)
    this.drawBehind {
        with(painter) {
            // crop: cover the card without stretching the grain
            val scale = maxOf(size.width / intrinsicSize.width, size.height / intrinsicSize.height)
            val w = intrinsicSize.width * scale
            val h = intrinsicSize.height * scale
            translate((size.width - w) / 2f, (size.height - h) / 2f) { draw(androidx.compose.ui.geometry.Size(w, h)) }
        }
        drawRect(Color(0x66000000))
    }
}

/** Modern: Next update · Tracking · WebView in one evenly spaced row with thin dividers. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.compose.runtime.Composable
internal fun MugiBookActionRow(
    nextUpdate: kotlin.time.Instant?,
    isUserIntervalMode: Boolean,
    trackingCount: Int,
    onEditInterval: (() -> Unit)?,
    onTracking: () -> Unit,
    onWebView: (() -> Unit)?,
    onWebViewLong: (() -> Unit)?,
    onSearchChapters: (() -> Unit)?,
) {
    val days = androidx.compose.runtime.remember(nextUpdate) {
        nextUpdate?.let {
            kotlin.time.Clock.System.now().daysUntil(it, kotlinx.datetime.TimeZone.currentSystemDefault()).coerceAtLeast(0)
        }
    }
    val update = when (days) {
        null -> "Unknown"
        0 -> "Soon"
        1 -> "In 1 day"
        else -> "In $days days"
    }
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            // Modern (book page handoff p.1): one hairline above the row, compact two-line cells
            .then(if (MugiBook.modern) androidx.compose.ui.Modifier.drawBehind {
                drawLine(MugiBook.Border, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx())
            } else androidx.compose.ui.Modifier)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        ActionCell(
            if (MugiBook.modern) Icons.Outlined.CalendarToday else Icons.Outlined.HourglassEmpty, "Next update", update,
            tint = if (isUserIntervalMode) MugiBook.Amber else MugiBook.Text,
            onClick = { onEditInterval?.invoke() }, onLongClick = null,
        )
        CellDivider()
        ActionCell(
            if (trackingCount == 0) Icons.Outlined.Sync else Icons.Outlined.Done,
            null, if (trackingCount == 0) "Tracking" else if (trackingCount == 1) "1 tracker" else "$trackingCount trackers",
            tint = if (trackingCount == 0) MugiBook.Text else MugiBook.Amber,
            onClick = onTracking, onLongClick = null,
        )
        if (onWebView != null) {
            CellDivider()
            ActionCell(Icons.Outlined.Public, null, "WebView", MugiBook.Text, onWebView, onWebViewLong)
        } else if (onSearchChapters != null) {
            CellDivider()
            ActionCell(Icons.Outlined.Search, null, "Search", MugiBook.Text, onSearchChapters, null)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.compose.runtime.Composable
private fun androidx.compose.foundation.layout.RowScope.ActionCell(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String?,
    value: String,
    tint: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier.weight(1f).heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        // Voyage: gold icons
        val t = if (MugiBook.voyage && tint == MugiBook.Text) MugiBook.Amber else tint
        val m = MugiBook.modern
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = t, modifier = androidx.compose.ui.Modifier.size(if (m) 18.dp else 20.dp))
        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(8.dp))
        androidx.compose.foundation.layout.Column {
            if (label != null) androidx.compose.material3.Text(label, color = MugiBook.Muted, fontSize = if (m) 11.sp else 12.sp, maxLines = 1)
            androidx.compose.material3.Text(value, color = MugiBook.Text, fontSize = if (m) 13.sp else 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@androidx.compose.runtime.Composable
private fun CellDivider() {
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.padding(vertical = 12.dp).width(1.dp).fillMaxHeight().background(MugiBook.Border),
    )
}

/**
 * Modern: the synopsis (3 lines, then "Read more" / "Read less"), your notes, and compact genre
 * chips (tap to search, hold to copy).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.compose.runtime.Composable
internal fun MugiBookDescription(
    description: String?,
    tags: List<String>?,
    notes: String,
    onTagSearch: (String) -> Unit,
    onCopyTag: (String) -> Unit,
    onEditNotes: () -> Unit,
) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var overflows by androidx.compose.runtime.remember(description) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        val text = description?.takeIf { it.isNotBlank() }?.trim() ?: "No summary yet."
        androidx.compose.material3.Text(
            text,
            color = MugiBook.Text.copy(alpha = 0.92f),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows || expanded) {
            androidx.compose.foundation.layout.Row(
                androidx.compose.ui.Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = if (expanded) "Read less" else "Read more") { expanded = !expanded },
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Text(
                    if (expanded) "Read less" else "Read more",
                    color = MugiBook.Amber, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
                androidx.compose.material3.Icon(
                    if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null, tint = MugiBook.Amber, modifier = androidx.compose.ui.Modifier.size(20.dp),
                )
            }
        }
        if (notes.isNotBlank()) {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.padding(vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(MugiBook.Card).border(1.dp, MugiBook.Border, RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Edit notes", onClick = onEditNotes).padding(12.dp),
            ) {
                androidx.compose.material3.Text("Your notes", color = MugiBook.Muted, fontSize = 12.sp)
                androidx.compose.material3.Text(notes, color = MugiBook.Text, fontSize = 14.sp)
            }
        }
        if (!tags.isNullOrEmpty()) {
            androidx.compose.foundation.layout.FlowRow(
                androidx.compose.ui.Modifier.padding(top = 2.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                tags.forEach { tag ->
                    androidx.compose.material3.Text(
                        tag,
                        color = MugiBook.Text, fontSize = 13.sp, maxLines = 1,
                        modifier = androidx.compose.ui.Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MugiBook.Border, RoundedCornerShape(10.dp))
                            .combinedClickable(onClick = { onTagSearch(tag) }, onLongClick = { onCopyTag(tag) })
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
