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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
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
    /** Modern (owner, Dec 27): a faint color from the open book's cover, behind the top of the page only (none: plain black). */
    val tint = androidx.compose.runtime.mutableStateOf<eu.kanade.presentation.components.MugiTint?>(null)
    private val t get() = if (modern && !secret.value) tint.value else null
    /** The book page is open in the glass look (never in the Private Library): its shared parts take the glass colors. */
    val open = androidx.compose.runtime.mutableIntStateOf(0)
    val glass: Boolean get() = modern && !secret.value
    private val g: Boolean get() = glass && open.intValue > 0
    val glassAccent: Color get() = if (secret.value) Color(0xFFFF797D) else if (g) eu.kanade.presentation.components.MugiGlass.progress else eu.kanade.presentation.components.MugiAccent.now
    // Modern (owner-approved Dec 27): black like every other page; buttons are always the app's red, never the cover's color
    val Bg: Color get() = if (voyage) Color(0xFF071521) else if (secret.value) Color(0xFF12070A) else if (g) eu.kanade.presentation.components.MugiGlass.base else Color(0xFF0A0A0B)
    /** The Cinema/Library island's body colour: the book page's top bar in Modern. */
    val IslandNavy: Color get() = Bg
    val GlowViolet: Color get() = Color(0xFF8E9096)
    /** Secret Library: the same page in the red of its island (owner, Dec 18: "make it look like the first picture"). */
    val GlowRed = Color(0xFFFF797D)
    /** The light behind the top of the page: the cover's color, red in the Private Library, none for a gray cover. */
    val glowTop: Color get() = if (secret.value) GlowRed else t?.glow ?: Color.Transparent
    val Card: Color get() = if (voyage) Color(0xFF0B1B29) else if (secret.value) Color(0xFF241014) else if (g) (if (eu.kanade.presentation.components.MugiGlass.light) Color(0x80FFFFFF) else Color(0x1AFFFFFF)) else Color(0xFF19191B)
    val Sheet: Color get() = if (voyage) Color(0xFF0B1B29) else if (secret.value) Color(0xFF1B0D10) else if (g && eu.kanade.presentation.components.MugiGlass.light) eu.kanade.presentation.components.MugiGlass.base else Color(0xFF1D1E21)
    /** The theme accent: ice blue (Modern, #7DD3FC) or gold (Voyage / pirate). */
    val Amber: Color get() = if (voyage) Color(0xFFF3BD59) else glassAccent
    /** Text / icons drawn on the accent: dark ink on ice blue, dark brown on gold. */
    val OnAmber: Color get() = if (voyage) Color(0xFF2A1704) else Color(0xFF2A0508)
    val Text: Color get() = if (voyage) Color(0xFFF7EBD6) else if (g) eu.kanade.presentation.components.MugiGlass.ink else Color(0xFFF4F4F5)
    val Muted: Color get() = if (voyage) Color(0xFFC9C0AE) else if (g) eu.kanade.presentation.components.MugiGlass.soft else Color(0xFFA1A1AA)
    val Border: Color get() = if (voyage) Color(0x8CD9A64F) else if (g) eu.kanade.presentation.components.MugiGlass.line else Color(0xFF2B2C30)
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
    /** MugiVerse Friends (private beta builds; owner-approved Dec 18): the book this row belongs to. */
    manga: tachiyomi.domain.manga.model.Manga? = null,
) {
    var friendsSheet by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // never for a private book you have open, and only when this build has Friends
    val privatePass by eu.kanade.tachiyomi.vault.Vault.pass.collectAsState()
    val friendsOn = manga != null && !MugiBook.secret.value && privatePass?.mangaId != manga.id && eu.kanade.tachiyomi.EmbeddedHost.friendsAvailable?.invoke() == true
    val days = androidx.compose.runtime.remember(nextUpdate) {
        nextUpdate?.let {
            kotlin.time.Clock.System.now().daysUntil(it, kotlinx.datetime.TimeZone.currentSystemDefault()).coerceAtLeast(0)
        }
    }
    val m = MugiBook.modern
    val update = when (days) {
        null -> "Unknown"
        0 -> "Soon"
        1 -> "In 1 day"
        else -> "In $days days"
    }
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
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
            if (m) (if (trackingCount == 0) "Add" else "Tracking") else null, if (trackingCount == 0) (if (m) "Tracker" else "Tracking") else if (trackingCount == 1) "1 tracker" else "$trackingCount trackers",
            tint = if (trackingCount == 0 || m) MugiBook.Text else MugiBook.Amber,
            onClick = onTracking, onLongClick = null,
        )
        if (onWebView != null) {
            CellDivider()
            ActionCell(Icons.Outlined.Public, if (m) "Open" else null, if (m) "Website" else "WebView", MugiBook.Text, onWebView, onWebViewLong)
        } else if (onSearchChapters != null) {
            CellDivider()
            ActionCell(Icons.Outlined.Search, if (m) "Chapters" else null, if (m) "Find" else "Search", MugiBook.Text, onSearchChapters, null)
        }
        if (friendsOn) {
            CellDivider()
            ActionCell(Icons.Outlined.Groups, if (m) "Share" else null, "Friends", if (m) MugiBook.Text else MugiBook.Amber, { friendsSheet = true }, null)
        }
    }
    if (friendsSheet && manga != null) MugiBookFriendsSheet(manga) { friendsSheet = false }
}

/** Never for a private book you have open, and only when this build has Friends. */
@androidx.compose.runtime.Composable
internal fun mugiFriendsOn(manga: tachiyomi.domain.manga.model.Manga): Boolean {
    val pass by eu.kanade.tachiyomi.vault.Vault.pass.collectAsState()
    return !MugiBook.secret.value && pass?.mangaId != manga.id && eu.kanade.tachiyomi.EmbeddedHost.friendsAvailable?.invoke() == true
}

/** Friends format for a book (the kinds the Friends server knows). */
private fun friendsFormat(manga: tachiyomi.domain.manga.model.Manga): String {
    return when (eu.kanade.presentation.library.components.MugiCollections.kindOf(manga)) {
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.MANHWA -> "manhwa"
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.MANHUA -> "manhua"
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEBTOON -> "webtoon"
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.LIGHT_NOVEL -> "light_novel"
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.WEB_NOVEL -> "web_novel"
        eu.kanade.tachiyomi.data.library.MugiMetadata.Kind.COMICS -> "other"
        else -> if (manga.isNovel) "web_novel" else "manga"
    }
}

/** Book page Friends sheet (owner-approved mockup, Dec 18): Share with friends · Read together · Send my extensions. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@androidx.compose.runtime.Composable
internal fun MugiBookFriendsSheet(manga: tachiyomi.domain.manga.model.Manga, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun go(action: String) {
        onDismiss()
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull() ?: return
        eu.kanade.tachiyomi.EmbeddedHost.friendsBook?.invoke(activity, action, manga.title, manga.author?.takeIf { it.isNotBlank() }, friendsFormat(manga))
    }
    val body: @androidx.compose.runtime.Composable () -> Unit = {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            androidx.compose.material3.Text(
                "${manga.title} with friends", color = MugiBook.Text, fontSize = 22.sp,
                fontFamily = if (MugiBook.glass) null else eu.kanade.presentation.components.MugiPlayfair, fontWeight = if (MugiBook.glass) androidx.compose.ui.text.font.FontWeight.ExtraBold else null,
                fontStyle = if (MugiBook.glass) null else androidx.compose.ui.text.font.FontStyle.Italic,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            androidx.compose.material3.Text("Only the title and kind of book are shared. Never your source or progress.", color = MugiBook.Muted, fontSize = 13.sp)
            FriendsSheetRow(Icons.AutoMirrored.Outlined.Send, "Share with friends", "Send it to a chat with Save and Find buttons") { go("share") }
            FriendsSheetRow(Icons.AutoMirrored.Outlined.MenuBook, "Read together", "A chat for this book with a spoiler shield") { go("read") }
            FriendsSheetRow(Icons.Outlined.Extension, "Send my extensions", "A link with your reading and watching repositories") { go("extensions") }
        }
    }
    if (MugiBook.glass) {
        eu.kanade.presentation.library.components.MugiGlassSheet(onDismiss) { body() }
        return
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MugiBook.IslandNavy,
    ) {
        body()
    }
}

@androidx.compose.runtime.Composable
private fun FriendsSheetRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color(0x40C1C1C4), RoundedCornerShape(16.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = MugiBook.Text, modifier = androidx.compose.ui.Modifier.size(24.dp))
        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(14.dp))
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.weight(1f)) {
            androidx.compose.material3.Text(title, color = MugiBook.Text, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            androidx.compose.material3.Text(subtitle, color = MugiBook.Muted, fontSize = 13.sp)
        }
        androidx.compose.material3.Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiBook.Muted)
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
    // Owner, Dec 21: the icon beside the words left no room ("Tracki…", "WebVi…"). The icon now sits above a short
    // label, every cell the same width, so four actions fit without cutting words.
    androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier.weight(1f).heightIn(min = 58.dp)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        // Voyage: gold icons
        val t = if (MugiBook.voyage && tint == MugiBook.Text) MugiBook.Amber else tint
        val m = MugiBook.modern
        androidx.compose.material3.Icon(icon, contentDescription = label ?: value, tint = t, modifier = androidx.compose.ui.Modifier.size(if (m) 20.dp else 22.dp))
        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(4.dp))
        androidx.compose.material3.Text(
            value, color = MugiBook.Text, fontSize = if (m) 13.sp else 14.sp, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (label != null) androidx.compose.material3.Text(
            label, color = MugiBook.Muted, fontSize = 11.sp, maxLines = 1, softWrap = false,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@androidx.compose.runtime.Composable
private fun CellDivider() {
    // Modern: plain items, no lines between them
    if (MugiBook.modern) return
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
        if (!tags.isNullOrEmpty() && MugiBook.modern) {
            // plain words: tap searches, hold copies
            androidx.compose.foundation.layout.FlowRow(verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                tags.forEachIndexed { i, tag ->
                    androidx.compose.material3.Text(
                        if (i < tags.lastIndex) "$tag  ·  " else tag, color = Color(0xFFB4B5BA), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, maxLines = 1,
                        modifier = androidx.compose.ui.Modifier.clip(RoundedCornerShape(8.dp))
                            .combinedClickable(onClickLabel = "Search $tag", onLongClickLabel = "Copy", onClick = { onTagSearch(tag) }, onLongClick = { onCopyTag(tag) })
                            .heightIn(min = 44.dp).padding(vertical = 12.dp),
                    )
                }
            }
        } else if (!tags.isNullOrEmpty()) {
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

/**
 * Modern book page background (owner-approved Dec 27): black, with a faint dark tint of the cover behind the top that is
 * gone by the time the chapters start. [strength] takes it away while you're down in the chapters.
 */
internal fun androidx.compose.ui.Modifier.mugiBookGlow(strength: () -> Float = { 1f }): androidx.compose.ui.Modifier =
    if (!MugiBook.modern) this else drawBehind {
        drawRect(MugiBook.Bg)
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to MugiBook.glowTop, 0.4f to MugiBook.glowTop.copy(alpha = MugiBook.glowTop.alpha * 0.8f), 0.85f to Color.Transparent,
            ),
            alpha = 0.2f * strength().coerceIn(0f, 1f),
        )
    }

/** Modern book page top bar: dark rounds behind the arrow and the [right] buttons, so they read on any cover. */
internal fun androidx.compose.ui.Modifier.mugiBookTopButtons(right: Int, strength: () -> Float): androidx.compose.ui.Modifier =
    if (!MugiBook.modern) this else if (MugiBook.glass) drawBehind {
        val d = 42.dp.toPx()
        val y = size.height - 32.dp.toPx()
        val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
        val light = eu.kanade.presentation.components.MugiGlass.light
        fun round(x: Float) {
            val c = androidx.compose.ui.geometry.Offset(if (rtl) size.width - x else x, y)
            drawCircle(if (light) Color(0xC7FFFFFF) else Color(0x80101013), d / 2, c)
            if (!light) drawCircle(Color(0x1FFFFFFF), d / 2, c)
            drawCircle(if (light) Color.White else Color(0x5CFFFFFF), d / 2, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        round(28.dp.toPx())
        repeat(right) { round(size.width - 28.dp.toPx() - it * 48.dp.toPx()) }
    } else drawBehind {
        val a = strength().coerceIn(0f, 1f)
        if (a > 0f) {
            val c = Color(0xFF0A0A0B).copy(alpha = 0.66f * a)
            val h = 40.dp.toPx()
            val y = size.height - 32.dp.toPx() - h / 2
            val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
            val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
            val wide = 48.dp.toPx() * right
            val edge = 4.dp.toPx()
            val back = if (rtl) size.width - edge - h - edge else edge + edge
            val rest = if (rtl) edge else size.width - edge - wide
            drawRoundRect(c, androidx.compose.ui.geometry.Offset(back, y), androidx.compose.ui.geometry.Size(h, h), r)
            drawRoundRect(c, androidx.compose.ui.geometry.Offset(rest, y), androidx.compose.ui.geometry.Size(wide, h), r)
        }
    }
