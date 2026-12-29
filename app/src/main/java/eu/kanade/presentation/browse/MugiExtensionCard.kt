package eu.kanade.presentation.browse

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtItem
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtSide
import eu.kanade.tachiyomi.ui.browse.extension.MugiExtensionRules
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import tachiyomi.domain.manga.model.MangaCover
import kotlin.math.abs
import kotlin.math.roundToInt

private val CardShape = RoundedCornerShape(22.dp)

/** With covers, and without (nothing remembered from it yet). */
private val Tall = 147.dp
private val Short = 76.dp

/** How far a card opens. */
private val Reach = 99.dp

/** What a card can do; the page says how. */
internal class MugiExtCardActions(
    val open: () -> Unit,
    val more: () -> Unit,
    val update: () -> Unit,
    val switch: () -> Unit,
    val delete: () -> Unit,
    val trust: () -> Unit,
    val pick: () -> Unit,
)

/**
 * One extension: a card in the color of its icon with its books along the bottom. Slid left there's Delete behind it, slid
 * right Turn off; it gets narrower, so its icon and name stay. The covers don't scroll, so sliding is free.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiExtensionCard(
    item: MugiExtItem,
    covers: List<MangaCover>,
    health: MugiExtHealth,
    working: String?,
    /** The side that's open; the page keeps it, so only one card is open at a time. */
    side: MugiExtSide?,
    onSide: (MugiExtSide?) -> Unit,
    picking: Boolean,
    picked: Boolean,
    actions: MugiExtCardActions,
    modifier: Modifier = Modifier,
    /** The first-time tip moves the card itself; you can't. */
    shown: Boolean = false,
) {
    val colors = rememberMugiExtColors(item)
    // a cover that doesn't load is left out
    var missing by remember(covers) { mutableStateOf(emptySet<Long>()) }
    val books = covers.filterNot { it.mangaId in missing }
    val scope = rememberCoroutineScope()
    val reach = with(LocalDensity.current) { Reach.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // moved right here while a finger is on it: when it waited for a coroutine, a quick slide was judged before it had moved
    val x = remember { mutableFloatStateOf(0f) }
    var glide by remember { mutableStateOf<Job?>(null) }
    fun rest(s: MugiExtSide?) = when (s) {
        MugiExtSide.DELETE -> -reach
        MugiExtSide.SWITCH -> reach
        null -> 0f
    }
    fun glideTo(s: MugiExtSide?) {
        glide?.cancel()
        glide = scope.launch { animate(x.floatValue, rest(s), animationSpec = spring(stiffness = if (shown) 120f else 500f)) { v, _ -> x.floatValue = v } }
    }
    LaunchedEffect(side, reach) { glideTo(side) }
    val closed by remember { derivedStateOf { abs(x.floatValue) < 1f } }
    val left by remember { derivedStateOf { x.floatValue < 0f } }
    val slides = !picking && !shown && !item.needsTrust
    val drag = rememberDraggableState { d ->
        glide?.cancel()
        x.floatValue = (x.floatValue + d).coerceIn(-reach, reach)
    }
    val switchWord = if (item.off) "Turn on" else "Turn off"

    Box(
        modifier.fillMaxWidth().height(if (books.isEmpty()) Short else Tall).draggable(
            state = drag, orientation = Orientation.Horizontal, enabled = slides, reverseDirection = rtl,
            onDragStopped = { velocity ->
                val to = MugiExtensionRules.settle(x.floatValue, if (rtl) -velocity else velocity, reach, side)
                onSide(to)
                // the side may be the same as before: then nothing else would bring it back
                glideTo(to)
            },
        ),
    ) {
        if (!closed) Behind(left, switchWord, item, shown = shown, onClick = { if (left) actions.delete() else actions.switch(); onSide(null) })
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val d = x.floatValue.roundToInt()
                    val w = (constraints.maxWidth - abs(d)).coerceAtLeast(0)
                    val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                    layout(constraints.maxWidth, p.height) { p.placeRelative(d.coerceAtLeast(0), 0) }
                }
                .fillMaxHeight()
                .clip(CardShape)
                .background(extCardBrush(colors))
                .border(
                    if (picked) 2.dp else 1.dp,
                    if (picked) Brush.verticalGradient(listOf(MugiScreenColors.Accent, MugiScreenColors.Accent)) else Brush.verticalGradient(listOf(Color(0x24FFFFFF), Color(0x0AFFFFFF))),
                    CardShape,
                )
                .combinedClickable(
                    enabled = !shown, role = Role.Button, onClickLabel = if (picking) "Pick" else if (item.needsTrust) "Trust" else "About ${item.name}",
                    onLongClickLabel = "Pick several",
                    onLongClick = { if (!item.needsTrust) actions.pick() },
                    onClick = {
                        when {
                            !closed -> onSide(null)
                            picking -> actions.pick()
                            item.needsTrust -> actions.trust()
                            else -> actions.open()
                        }
                    },
                )
                .semantics {
                    if (picking) selected = picked
                    if (!item.needsTrust && !picking && !shown) {
                        customActions = listOf(
                            CustomAccessibilityAction(switchWord) { actions.switch(); true },
                            CustomAccessibilityAction("Delete") { actions.delete(); true },
                        )
                    }
                },
        ) {
            if (books.isNotEmpty()) CardBooks(books, colors, item.off) { missing = missing + it }
            Row(
                Modifier.fillMaxWidth().padding(start = 15.dp, top = 15.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExtIcon(item, 45.dp, dim = item.off)
                Column(Modifier.weight(1f).padding(start = 11.dp, end = 6.dp)) {
                    Text(
                        item.name, color = if (item.off) Color(0x99FFFFFF) else Color.White, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (working != null) Text(working, color = Color(0xC8FFFFFF), fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1)
                    else ExtLine(if (item.obsolete) "${item.kind} · No longer updated" else item.kind, health, dim = item.off)
                }
                if (picking) {
                    if (!item.needsTrust) PickMark(picked)
                } else if (closed && !shown) {
                    CardEnd(item, working != null, actions)
                }
            }
        }
    }
}

/** Update, Turn on or Trust, and ⋯. */
@Composable
private fun CardEnd(item: MugiExtItem, working: Boolean, actions: MugiExtCardActions) {
    when {
        item.needsTrust -> ExtSmallButton("Trust", label = "Trust ${item.name}", onClick = actions.trust)
        item.off -> ExtSmallButton("Turn on", outlined = true, label = "Turn on ${item.name}", onClick = actions.switch)
        item.update != null && !working -> ExtSmallButton("Update", label = "Update ${item.name}", onClick = actions.update)
    }
    // an extension you haven't trusted has nothing to open or set yet
    if (item.needsTrust) {
        Box(Modifier.width(10.dp))
        return
    }
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "More for ${item.name}", onClick = actions.more)
            .semantics { contentDescription = "More for ${item.name}" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.MoreHoriz, contentDescription = null, tint = Color(0xB3FFFFFF), modifier = Modifier.size(22.dp)) }
}

/** An empty ring, or a white check. */
@Composable
private fun PickMark(on: Boolean) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).then(if (on) Modifier.background(ExtWhite) else Modifier.border(1.5.dp, Color(0x66FFFFFF), CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = ExtInk, modifier = Modifier.size(19.dp)) }
    }
}

/** The covers along the bottom, running off the bottom and the right edge, fading into the card's color. */
@Composable
private fun BoxScope.CardBooks(books: List<MangaCover>, colors: MugiExtColors, off: Boolean, onMissing: (Long) -> Unit) {
    Row(
        // wider than the card on purpose: the last ones are cut off
        Modifier.align(Alignment.BottomStart).wrapContentWidth(Alignment.Start, unbounded = true).padding(start = 15.dp).offset(y = 12.dp)
            .graphicsLayer { alpha = if (off) 0.35f else 1f },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        books.forEach { cover ->
            androidx.compose.runtime.key(cover.mangaId) {
                ExtCover(cover, Modifier.requiredWidth(62.dp).height(86.dp).clip(RoundedCornerShape(9.dp)), ask = true, gray = off) { onMissing(cover.mangaId) }
            }
        }
    }
    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0.58f to Color.Transparent, 1f to colors.dark.copy(alpha = 0.93f))))
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.8f to Color.Transparent, 1f to colors.dark.copy(alpha = 0.8f))))
}

/** What's behind the card: dark red with the can on the right, gray with the power sign on the left. */
@Composable
private fun BoxScope.Behind(delete: Boolean, switchWord: String, item: MugiExtItem, shown: Boolean, onClick: () -> Unit) {
    val body = if (delete) {
        Brush.horizontalGradient(0.5f to Color(0xFF160F11), 0.74f to Color(0xFF3A191E), 1f to Color(0xFF5A242C))
    } else {
        Brush.horizontalGradient(0f to Color(0xFF3A3D45), 0.26f to Color(0xFF26282E), 0.5f to Color(0xFF101114))
    }
    Box(Modifier.matchParentSize().clip(CardShape).background(body).border(1.dp, if (delete) Color(0x22FF9296) else Color(0x1CFFFFFF), CardShape)) {
        val word = if (delete) "Delete" else switchWord
        val ink = if (delete) Color(0xFFFFB3B6) else ExtWhite
        val icon: ImageVector = if (delete) Icons.Outlined.Delete else Icons.Outlined.PowerSettingsNew
        Column(
            Modifier.align(if (delete) Alignment.CenterEnd else Alignment.CenterStart).width(Reach).fillMaxHeight()
                .clickable(enabled = !shown, role = Role.Button, onClickLabel = "$word ${item.name}", onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
            Text(word, color = ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
