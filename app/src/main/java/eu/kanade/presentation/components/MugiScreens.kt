package eu.kanade.presentation.components

import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** MugiVerse History / Updates: shared colours from the approved design. */
object MugiScreenColors {
    // Voyage: gold, ivory and warm wood. Modern: graphite surfaces with Read's amber.
    private val m get() = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val Gold get() = if (m) MugiIslandLook.Rim else Color(0xFFD4AF65)
    /** Private Library mode (Modern): the Read pages' accent turns the private red (owner Dec 17). */
    private val private get() = m && MugiIslandLook.secretNow()
    /** In the glass look what you picked is white, or the look's own dark red on a light one. */
    private val glass get() = m && MugiGlass.settings
    val Accent get() = if (glass) (if (MugiGlass.light) deeper(MugiGlass.progress) else MugiGlass.ink) else if (private) Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now
    /** Settings is all small words: on a light look they are a little nearer to its ink, so they stay easy to read. */
    private fun deeper(c: Color) = androidx.compose.ui.graphics.lerp(c, MugiGlass.ink, 0.45f)
    /** The older pages: always the theme color outside the glass look. */
    val Mark get() = if (glass) Accent else eu.kanade.presentation.components.MugiAccent.now
    val OnMark get() = if (glass) MugiGlass.onMain else Color(0xFF2A0508)
    val Arrow get() = if (glass) MugiGlass.soft else Color(0xFF8E9096)
    val Line get() = if (glass) MugiGlass.line else Color(0x14FFFFFF)
    val OnAccent get() = if (glass) MugiGlass.onMain else if (private) Color(0xFF2A0508) else Color(0xFF2A0508)
    val BrightGold get() = if (m) Accent else Color(0xFFFFD478)
    val DarkGold get() = if (m) MugiIslandLook.Rim else Color(0xFFA87832)
    val Ivory get() = if (glass) MugiGlass.ink else if (m) Color(0xFFF5F6F8) else Color(0xFFF5E8D0)
    val Secondary get() = if (glass) (if (MugiGlass.light) deeper(MugiGlass.soft) else MugiGlass.soft) else if (m) Color(0xFFB4B5BA) else Color(0xFFBDAE98)
    val ReadBackground get() = if (m) MugiIslandLook.base() else Color(0xFF160D08)
    val ReadSurface get() = if (m) MugiIslandLook.Surface else Color(0xFF28190F)
    val Red = Color(0xFFAB2028)
    val DarkRed = Color(0xFF591219)
    val DarkBrown get() = if (m) MugiIslandLook.Surface else Color(0xFF2B1A0C)
    val GoldGradient get() = if (m) Brush.verticalGradient(listOf(Accent, Accent)) else Brush.verticalGradient(listOf(Color(0xFFF6D88E), Color(0xFFD4AF65), Color(0xFFA87832)))
}

/** Thin gold frame for covers and posters (not for the ornate 3D books). */
fun Modifier.mugiCoverBorder(color: Color = MugiScreenColors.Gold, radius: Dp = 10.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.clip(shape).border(1.dp, color, shape)
}

/** "History" / "Updates": gold serif with a short gold underline. */
@Composable
fun MugiScreenTitle(title: String) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        Text(title, color = Color(0xFFF5F6F8), fontWeight = FontWeight.Bold, fontSize = 28.sp, maxLines = 1)
        return
    }
    Column {
        Text(
            title,
            color = Color(0xFFF2D592),
            fontFamily = MugiCinzel,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            maxLines = 1,
        )
        Box(
            Modifier
                .padding(top = 1.dp)
                .width(96.dp)
                .height(1.dp)
                .background(Brush.horizontalGradient(listOf(MugiScreenColors.Gold, Color.Transparent))),
        )
    }
}

/** Walnut screen background (shared with Browse). */
fun Modifier.mugiReadScreenBackground(): Modifier = mugiBrowseBackground()

/** Italic serif heading with a gold line that fades out. */
@Composable
fun MugiSectionTitle(title: String, modifier: Modifier = Modifier) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        Text(title, color = Color(0xFFF5F6F8), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, modifier = modifier.fillMaxWidth())
        return
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            color = MugiScreenColors.Ivory,
            fontFamily = MugiPlayfair,
            fontWeight = FontWeight.SemiBold,
            fontStyle = FontStyle.Italic,
            fontSize = 19.sp,
            maxLines = 1,
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(MugiScreenColors.Gold, Color.Transparent))))
    }
}

/** Gold-outlined round button with a 48dp touch target. */
@Composable
fun MugiHeaderAction(icon: ImageVector, description: String, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val modernNow = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        Box(
            Modifier
                .size(if (modernNow) 42.dp else 38.dp)
                .then(
                    when {
                        // Modern: rounded smoked-glass control (filled = the picked one: outlined)
                        modernNow && filled -> Modifier.mugiPick(true, RoundedCornerShape(13.dp), MugiScreenColors.Accent)
                        modernNow -> Modifier.mugiReadGlassPanel(RoundedCornerShape(13.dp))
                        filled -> Modifier.clip(CircleShape).background(MugiScreenColors.GoldGradient).border(1.dp, MugiScreenColors.Gold, CircleShape)
                        else -> Modifier.clip(CircleShape).background(Color(0x66140B05)).border(1.dp, MugiScreenColors.Gold, CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, tint = if (filled) (if (modernNow) MugiScreenColors.Accent else MugiScreenColors.DarkBrown) else if (modernNow) Color(0xFFF5F6F8) else MugiScreenColors.Gold, modifier = Modifier.size(20.dp))
        }
    }
}

/** All | Manga | Novels chips: antique gold with dark brown letters when picked. */
@Composable
fun MugiReadChip(label: String, selected: Boolean, compact: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val modernNow = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val shape = RoundedCornerShape(if (modernNow) 18.dp else 8.dp)
    val a by animateFloatAsState(if (selected) 1f else 0f, tween(180), label = "mugiReadChip")
    Box(
        modifier
            .heightIn(min = 36.dp)
            .widthIn(min = if (compact) 0.dp else 64.dp)
            .then(if (modernNow) Modifier.mugiReadGlassPanel(shape) else Modifier.clip(shape).background(Color(0xFF231509)))
            .drawBehind { if (a > 0f && !modernNow) drawRect(MugiScreenColors.GoldGradient, alpha = a) }
            .then(if (modernNow) (if (selected) Modifier.border(1.5.dp, MugiScreenColors.Accent, shape) else Modifier) else Modifier.border(1.dp, MugiScreenColors.Gold.copy(alpha = if (selected) 1f else 0.7f), shape))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            softWrap = false,
            color = if (selected) (if (modernNow) MugiScreenColors.Accent else MugiScreenColors.DarkBrown) else MugiScreenColors.Ivory,
            fontFamily = if (modernNow) null else MugiPlayfair,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = if (compact) 14.sp else 15.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun MugiReadChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** New chapters | Calendar: gold capsule, picked half in gold with dark brown text. */
@Composable
fun MugiReadSegmented(
    labels: List<String>,
    icons: List<ImageVector?>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(48.dp)
            .then(
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Modifier.mugiReadGlassPanel(shape).padding(2.dp)
                else Modifier.clip(shape).background(Color(0xFF1E120A)).border(1.dp, MugiScreenColors.Gold.copy(alpha = 0.85f), shape),
            ),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            val a by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "mugiSeg")
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .drawBehind {
                        if (a <= 0f) return@drawBehind
                        val round = CornerRadius(24.dp.toPx())
                        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                            // the picked one is outlined, never filled
                            val w = 1.5.dp.toPx()
                            drawRoundRect(
                                MugiScreenColors.Accent, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
                                size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                                cornerRadius = round, alpha = a, style = Stroke(w),
                            )
                        } else {
                            drawRoundRect(MugiScreenColors.GoldGradient, cornerRadius = round, alpha = a)
                        }
                    }
                    .selectable(selected = on, role = Role.Tab) { onSelect(i) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val modernNow = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
                val tint = if (on) (if (modernNow) MugiScreenColors.Accent else MugiScreenColors.DarkBrown) else MugiScreenColors.Ivory
                icons.getOrNull(i)?.takeIf { !modernNow }?.let {
                    Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(label, color = tint, fontFamily = if (modernNow) null else MugiPlayfair, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 16.sp, maxLines = 1)
            }
        }
    }
}

/** NEW: bright gold on dark red with a gold edge. */
@Composable
fun MugiNewBadge(modifier: Modifier = Modifier) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        // Modern: small ice pill with dark text
        Text(
            "New", color = MugiScreenColors.OnAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = modifier.clip(RoundedCornerShape(50)).background(MugiScreenColors.Accent).padding(horizontal = 8.dp, vertical = 1.dp),
        )
        return
    }
    val shape = RoundedCornerShape(5.dp)
    Text(
        "NEW",
        color = MugiScreenColors.BrightGold,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(shape)
            .background(MugiScreenColors.DarkRed)
            .border(1.dp, MugiScreenColors.Gold, shape)
            .padding(horizontal = 7.dp, vertical = 4.dp),
    )
}

/** A date written on the parchment strip, with a thin gold line to the edge. */
@Composable
fun MugiParchmentDate(text: String, modifier: Modifier = Modifier, detail: String? = null) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        // Modern: the day in bold on a slim smoked-glass header, the full date on the right when given
        Row(
            modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                .mugiReadGlassPanel(RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, color = Color(0xFFF5F6F8), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, modifier = Modifier.weight(1f))
            if (detail != null && detail != text) Text(detail, color = Color(0xFFB4B5BA), fontSize = 13.sp, maxLines = 1)
        }
        return
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.height(32.dp).widthIn(min = 140.dp), contentAlignment = Alignment.Center) {
            Image(
                painterResource(eu.kanade.tachiyomi.R.drawable.mugi_parchment),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.matchParentSize(),
            )
            Text(
                text,
                color = Color(0xFF38200F),
                fontFamily = MugiPlayfair,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                fontSize = 16.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(MugiScreenColors.Gold.copy(alpha = 0.8f), Color.Transparent))))
    }
}

/** Thin gold line between rows. */
@Composable
fun MugiRowSeparator(modifier: Modifier = Modifier, start: Dp = 16.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = start, end = 16.dp)
            .height(1.dp)
            .background(Brush.horizontalGradient(listOf(MugiScreenColors.Gold.copy(alpha = 0.35f), MugiScreenColors.Gold.copy(alpha = 0.08f)))),
    )
}

/** Chapters this week · Titles · Reading, on a walnut panel. */
@Composable
fun MugiReadingStatsPanel(chapters: Int, titles: Int, readingTime: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .background(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) MugiIslandLook.Card else Brush.verticalGradient(listOf(Color(0xFF33200F), MugiScreenColors.ReadSurface, Color(0xFF1C110A))))
            .border(1.dp, MugiScreenColors.DarkGold, shape)
            .drawBehind {
                // brass corner studs
                val r = 2.5.dp.toPx()
                val m = 7.dp.toPx()
                listOf(
                    androidx.compose.ui.geometry.Offset(m, m),
                    androidx.compose.ui.geometry.Offset(size.width - m, m),
                    androidx.compose.ui.geometry.Offset(m, size.height - m),
                    androidx.compose.ui.geometry.Offset(size.width - m, size.height - m),
                ).forEach { drawCircle(MugiScreenColors.Gold, r, it) }
                drawRoundRect(MugiScreenColors.Gold.copy(alpha = 0.25f), cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(1f))
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val stats = listOf(chapters.toString() to "chapters\nthis week", titles.toString() to "titles", readingTime to "reading")
        stats.forEachIndexed { i, (value, label) ->
            Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, color = MugiScreenColors.BrightGold, fontFamily = MugiPlayfair, fontWeight = FontWeight.Bold, fontSize = 25.sp, maxLines = 1)
                Text(
                    label,
                    color = MugiScreenColors.Ivory,
                    fontFamily = MugiPlayfair,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            if (i < stats.lastIndex) {
                Box(Modifier.width(1.dp).height(48.dp).background(MugiScreenColors.DarkGold.copy(alpha = 0.7f)))
            }
        }
    }
}

/** More → Captain's Log and Offline Voyage, as two wooden rows. */
@Composable
fun MugiVoyageMoreCard(onLog: () -> Unit, onOffline: () -> Unit, onVault: (() -> Unit)? = null, onPrivacy: (() -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) eu.kanade.presentation.components.MugiReadGlass.Smoke else Brush.verticalGradient(listOf(Color(0xFF3A2412), MugiScreenColors.ReadSurface, Color(0xFF1C110A))))
            .border(1.dp, MugiScreenColors.DarkGold, RoundedCornerShape(14.dp)),
    ) {
        listOfNotNull(
            Triple("Captain's Log", "Your streaks, stats and bounties", onLog),
            Triple(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) "Downloads (Offline reading)" else "Offline Voyage", "Get the next chapters ready for a trip", onOffline),
            onVault?.let { Triple("Private Library", "Books only you can open", it) },
            onPrivacy?.let { Triple("Read privacy settings", "Locks, notifications, incognito", it) },
        ).forEachIndexed { i, (title, sub, click) ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(MugiScreenColors.Gold.copy(alpha = 0.25f)))
            Row(
                Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) androidx.compose.material3.Icon(
                    listOf(androidx.compose.material.icons.Icons.Outlined.MenuBook, androidx.compose.material.icons.Icons.Outlined.Download, androidx.compose.material.icons.Icons.Outlined.Lock, androidx.compose.material.icons.Icons.Outlined.Shield)[i.coerceAtMost(3)],
                    contentDescription = null, tint = MugiScreenColors.Accent, modifier = Modifier.size(26.dp),
                ) else MugiChestIcon(Modifier.size(34.dp), ship = i == 0)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Color(0xFFF5F6F8) else Color(0xFFF2D592), fontFamily = MugiPlayfair, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(sub, color = MugiScreenColors.Secondary, fontSize = 12.5.sp)
                }
                Text("›", color = MugiScreenColors.Gold, fontSize = 24.sp)
            }
        }
    }
}

/** A small treasure chest (or the sailing ship), from the approved artwork. */
@Composable
fun MugiChestIcon(modifier: Modifier = Modifier, ship: Boolean = false) {
    if (ship) {
        Image(
            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.sailing_ship_small),
            null,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
        return
    }
    Image(
        androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_chest_icon),
        null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}
