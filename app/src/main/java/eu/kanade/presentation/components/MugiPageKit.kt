package eu.kanade.presentation.components

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The look of Updates, Browse and Friends (owner-approved mockups, Dec 24): even tabs, big words, and cards that take the
// color of their cover or icon. Only used in the Modern style; Friends has the same pieces in the app's :community part.

private val Pill = RoundedCornerShape(50)
internal val MugiCardShape = RoundedCornerShape(20.dp)
internal val MugiSoft get() = if (bright) MugiGlass.soft else Color(0xFFB4B5BA)
internal val MugiWhite get() = if (bright) MugiGlass.ink else Color(0xFFF5F6F8)

/** The words under a name. */
internal val MugiLineInk get() = if (bright) MugiGlass.soft else Color(0xFFE3E9F1)

/** On a page in one of the light looks: dark words, light cards. */
private val bright get() = MugiGlass.settings && MugiGlass.light
private val GlassLine = Color(0x47D1D1D4)

/** The big page name with a short line under it. */
@Composable
fun MugiPageTitle(title: String, line: String? = null) {
    Column {
        Text(title, color = MugiWhite, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 31.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
        if (!line.isNullOrEmpty()) Text(line, color = MugiSoft, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The tabs under a page's name: the same chips as Home's, all one width, the one you're on outlined in red. */
@Composable
fun MugiTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, badges: List<Int?> = emptyList()) {
    val accent = MugiScreenColors.Accent
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp).height(44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().mugiPick(on, Pill, accent, MugiIslandLook.Chip)
                    .then(if (on) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, Pill))
                    .clickable(role = Role.Tab, onClickLabel = label) { onSelect(i) }.semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                val n = badges.getOrNull(i)?.takeIf { it > 0 }
                // shrinks to fit with large text sizes, so a word is never cut off
                BasicText(
                    label,
                    style = TextStyle(color = if (on) accent else MugiWhite, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    maxLines = 1, softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = if (labels.size > 3) 15.sp else 16.sp),
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = if (n != null) 20.dp else 4.dp),
                )
                if (n != null) Text(
                    if (n > 99) "99+" else "$n", color = Color.White, fontSize = 10.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).clip(CircleShape).background(Color(0xFFE5484D)).widthIn(min = 15.dp).padding(horizontal = 3.dp),
                )
            }
        }
    }
}

/** Choices in one row, all the same width. */
@Composable
fun MugiPills(labels: List<String>, on: (Int) -> Boolean, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, dots: List<Boolean> = emptyList()) {
    val accent = MugiScreenColors.Accent
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, label ->
            val lit = on(i)
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).mugiPick(lit, Pill, accent, MugiIslandLook.Chip)
                    .then(if (lit) Modifier else Modifier.border(1.dp, MugiIslandLook.Rim, Pill))
                    .clickable(role = Role.Button, onClickLabel = label) { onSelect(i) }.semantics { selected = lit },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    label,
                    style = TextStyle(color = if (lit) accent else if (bright) MugiGlass.ink else Color(0xFFD6D7DB), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 15.sp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                )
                if (dots.getOrNull(i) == true) Box(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 12.dp).size(7.dp).clip(CircleShape).background(accent))
            }
        }
    }
}

/** "Today", "Pinned", "Installed": plain words, with room for something at the end. */
@Composable
fun MugiPart(text: String, modifier: Modifier = Modifier, count: Int? = null, end: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 17.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, color = MugiWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).semantics { heading() })
            if (count != null) Text("$count", color = MugiScreenColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(Pill).background(Color(0x14FFFFFF)).padding(horizontal = 8.dp, vertical = 1.dp))
        }
        end()
    }
}

/** Red words you can tap, at the end of a [MugiPart]. */
@Composable
fun MugiWordButton(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clip(Pill).clickable(role = Role.Button, onClickLabel = text, onClick = onClick).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MugiScreenColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A short word outlined at the end of a card ("Latest", "12 books"). Without [onClick] it only tells. */
@Composable
fun MugiWordPill(text: String, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.heightIn(min = 44.dp).then(if (onClick != null) Modifier.clip(Pill).clickable(role = Role.Button, onClickLabel = text, onClick = onClick) else Modifier).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = MugiScreenColors.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.clip(Pill).background(Color(0x14FFFFFF)).padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** A round button at the end of a card; [filled] = the one thing you'd do here (play). */
@Composable
fun MugiRoundButton(icon: ImageVector, description: String, filled: Boolean = false, lit: Boolean = false, onClick: () -> Unit) {
    val accent = MugiScreenColors.Accent
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = description, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (filled) mugiMain(accent) else if (lit) Color(0x33FFFFFF) else if (bright) MugiGlass.line else Color(0x21FFFFFF)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (filled) (if (bright) MugiGlass.onMain else Color(0xFF17171A)) else if (lit) accent else MugiWhite, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * A card in the colors of [picture] (a cover or an icon), which lies blurred behind it. It's drawn very small, blurred
 * there and then made big, so a long list stays smooth. Phones before Android 12 can't blur: there it's only a hint.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MugiGlowCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    label: String? = null,
    selected: Boolean = false,
    dim: Boolean = false,
    picture: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Box(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(MugiCardShape).background(if (bright) Color(0x99FFFFFF) else Color(0xCC252527))
            .border(if (selected) 2.dp else 1.dp, if (selected) MugiScreenColors.Accent else if (bright) Color(0xBFFFFFFF) else Color(0x29FFFFFF), MugiCardShape),
    ) {
        if (picture != null) {
            val blurs = Build.VERSION.SDK_INT >= 31
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
                Box(
                    Modifier.requiredSize(40.dp).graphicsLayer {
                        scaleX = 13f; scaleY = 6f
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.12f, 0.5f)
                        alpha = if (blurs) 0.85f else 0.25f
                    }.blur(8.dp, BlurredEdgeTreatment.Unbounded),
                    content = picture,
                )
            }
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(if (bright) listOf(Color(0xB3FFFFFF), Color(0xE0FFFFFF)) else listOf(Color(0x70151517), Color(0xD1151517)))))
        }
        if (selected) Box(Modifier.matchParentSize().background(MugiScreenColors.Accent.copy(alpha = 0.12f)))
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.combinedClickable(role = Role.Button, onClickLabel = label, onLongClick = onLongClick, onClick = onClick) else Modifier)
                .graphicsLayer { alpha = if (dim) 0.62f else 1f }
                .padding(start = 9.dp, end = 7.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** The picture for a [MugiGlowCard] from a book cover. */
@Composable
fun BoxScope.MugiGlowCover(cover: Any?) {
    val context = LocalContext.current
    val request = remember(cover) { coil3.request.ImageRequest.Builder(context).data(cover).size(48, 72).build() }
    coil3.compose.AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
}

/** A card's words: the name (two lines when it's long) and a line under it. */
@Composable
fun RowScope.MugiCardWords(name: String, lines: Int = 2, under: @Composable () -> Unit) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(name, color = MugiWhite, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = lines, overflow = TextOverflow.Ellipsis)
        under()
    }
}

/** The line under a card's name, with an optional colored dot in front. */
@Composable
fun MugiCardLine(text: String, dot: Color? = null, extra: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Text(text, color = MugiLineInk, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (extra != null) Text(extra, color = MugiSoft, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    }
}

/** A source's or extension's icon, rounded, as big as [size]. The icons come at 40 dp, so they're made bigger here. */
@Composable
fun MugiCardIcon(size: Dp = 50.dp, logo: @Composable () -> Unit) {
    Box(Modifier.size(size).clip(RoundedCornerShape(13.dp)).background(Color(0xFF18181A)), contentAlignment = Alignment.Center) {
        val scale = size.value / 40f
        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) { logo() }
    }
}
