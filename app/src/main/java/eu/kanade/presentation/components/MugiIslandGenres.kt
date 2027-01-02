package eu.kanade.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiTaste
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiWish
import kotlinx.coroutines.launch

/** The island with a small rise in its middle: one shape with one edge around it (owner-approved, Jan 2). [up]: how high it stands. */
internal data class MugiBumpShape(val round: Dp, val up: Dp, val wide: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val t = up.toPx()
        val r = minOf(round.toPx(), (size.height - t) / 2f, size.width / 2f)
        val c = size.width / 2f
        val a = wide.toPx() / 2f
        val s = 16.dp.toPx()
        val path = Path().apply {
            moveTo(r, t)
            if (t > 0.5f) {
                lineTo(c - a - s, t)
                cubicTo(c - a - 4.dp.toPx(), t, c - a - 5.dp.toPx(), 0f, c - a + 11.dp.toPx(), 0f)
                lineTo(c + a - 11.dp.toPx(), 0f)
                cubicTo(c + a + 5.dp.toPx(), 0f, c + a + 4.dp.toPx(), t, c + a + s, t)
            }
            lineTo(size.width - r, t)
            arcTo(Rect(size.width - 2 * r, t, size.width, t + 2 * r), -90f, 90f, false)
            lineTo(size.width, size.height - r)
            arcTo(Rect(size.width - 2 * r, size.height - 2 * r, size.width, size.height), 0f, 90f, false)
            lineTo(r, size.height)
            arcTo(Rect(0f, size.height - 2 * r, 2 * r, size.height), 90f, 90f, false)
            lineTo(0f, t + r)
            arcTo(Rect(0f, t, 2 * r, t + 2 * r), 180f, 90f, false)
            close()
        }
        Outline.Generic(path)
    }
}

/** One tag: raised glass = with it, crossed out = without it, plain words = neither. */
@Composable
internal fun MugiTagKey(name: String, wish: MugiWish, modifier: Modifier = Modifier, onTap: () -> Unit) {
    val with = wish.with.any { it.equals(name, true) }
    val without = wish.without.any { it.equals(name, true) }
    Box(
        modifier.height(38.dp).then(if (with) Modifier.mugiGlass(CircleShape, on = true) else if (without) Modifier.clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.08f)) else Modifier.clip(CircleShape))
            .clickable(role = Role.Button, onClickLabel = if (with) "Leave out $name" else if (without) "Forget $name" else "Only $name", onClick = onTap)
            .semantics { stateDescription = if (with) "With" else if (without) "Without" else "" }.padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name, color = if (with) MugiGlass.ink else if (without) MugiGlass.soft.copy(alpha = 0.75f) else MugiGlass.soft, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            textDecoration = if (without) TextDecoration.LineThrough else null,
        )
    }
}

/** The line of tags that comes up in the island, or at the bottom of a list: All, what you picked, your own first, and every tag behind the round button. */
@Composable
internal fun MugiTagLine(names: List<String>, wish: MugiWish, onWish: (MugiWish) -> Unit, onAll: () -> Unit, modifier: Modifier = Modifier) {
    val mine = MugiTaste.now.value.tags
    val rest = remember(names, mine, wish.with, wish.without) {
        val picked = (wish.with + wish.without).map { it.lowercase() }.toSet()
        MugiTaste.yoursFirst(names, mine) { it }.filter { it.lowercase() !in picked }.take(24)
    }
    val row = rememberLazyListState()
    LaunchedEffect(wish.with.size + wish.without.size) { row.scrollToItem(0) }
    Row(modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(state = row, modifier = Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            item(key = "all") {
                Box(
                    Modifier.height(38.dp).then(if (wish.empty) Modifier.mugiGlass(CircleShape, on = true) else Modifier.clip(CircleShape)).clickable(role = Role.Button, onClickLabel = "All books") { onWish(MugiWish(order = wish.order)) }.padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("All", color = if (wish.empty) MugiGlass.ink else MugiGlass.soft, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) }
            }
            items(wish.with, key = { "w-$it" }) { t -> MugiTagKey(t, wish) { onWish(wish.tap(t)) } }
            items(wish.without, key = { "o-$it" }) { t -> MugiTagKey(t, wish) { onWish(wish.tap(t)) } }
            items(rest, key = { it }) { t -> MugiTagKey(t, wish) { onWish(wish.tap(t)) } }
        }
        Box(
            Modifier.padding(end = 12.dp).size(38.dp).mugiGlass(CircleShape, on = true).clickable(role = Role.Button, onClick = onAll).semantics { contentDescription = "All tags" }, contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.GridView, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(19.dp)) }
    }
}

/** What stands in the rise: Genres, or the one you picked; an arrow while the tags are up. */
@Composable
internal fun MugiBumpKey(open: Boolean, wish: MugiWish, tall: Dp, onTap: () -> Unit) {
    Row(
        Modifier.height(tall).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (open) "Close genres" else "Open genres", onClick = onTap)
            .semantics { contentDescription = if (open) "Close genres" else wish.label?.let { "Genres: $it" } ?: "Genres" }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (open) Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(19.dp)) else {
            Icon(Icons.Outlined.Sell, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(13.dp))
            Text(wish.label ?: "Genres", color = MugiGlass.ink, fontSize = 12.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Every tag from A to Z, two beside each other, with the letters at the side. */
@Composable
internal fun MugiAllTags(names: List<String>, start: MugiWish, onDone: (MugiWish) -> Unit) {
    var wish by remember { mutableStateOf(start) }
    var words by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val groups = remember(names, words) {
        names.map { it.trim() }.filter { it.isNotEmpty() && words.trim().lowercase() in it.lowercase() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
            .groupBy { it.first().uppercaseChar().let { c -> if (c.isLetter()) c else '#' } }
    }
    val lines = remember(groups) { groups.flatMap { (c, all) -> listOf<Pair<Char?, List<String>>>(c to emptyList()) + all.chunked(2).map { null to it } } }
    Dialog({ onDone(wish) }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().drawBehind { drawRect(MugiGlass.base) }.statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                Round(Icons.Outlined.Close, "Close") { onDone(start) }
                Text("Tags", color = MugiGlass.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 13.dp))
                if (!wish.empty) Box(Modifier.height(40.dp).clip(CircleShape).clickable(role = Role.Button) { wish = MugiWish(order = wish.order) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text("Clear", color = MugiGlass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(Modifier.fillMaxWidth().height(46.dp).mugiGlass(CircleShape).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.size(20.dp))
                BasicTextField(
                    words, { words = it }, singleLine = true, modifier = Modifier.weight(1f).padding(start = 10.dp), textStyle = TextStyle(color = MugiGlass.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(MugiGlass.ink),
                    decorationBox = { inner -> if (words.isEmpty()) Text("Find a tag", color = MugiGlass.soft, fontSize = 16.sp); inner() },
                )
            }
            Row(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) {
                LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(bottom = 12.dp)) {
                    items(lines.size) { n ->
                        val (letter, two) = lines[n]
                        if (letter != null) Text("$letter", color = MugiGlass.soft, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 9.dp, bottom = 1.dp))
                        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            two.forEach { t -> Tag(t, wish, Modifier.weight(1f)) { wish = wish.tap(t) } }
                            if (two.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
                if (words.isBlank() && groups.size > 4) Column(Modifier.padding(start = 2.dp, bottom = 8.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                    groups.keys.forEach { c ->
                        Text("$c", color = MugiGlass.soft, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable { scope.launch { list.scrollToItem(lines.indexOfFirst { it.first == c }.coerceAtLeast(0)) } }.padding(horizontal = 9.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(50.dp).clip(CircleShape).background(MugiGlass.main).clickable(role = Role.Button) { onDone(wish) }, contentAlignment = Alignment.Center) {
                Text("Show books", color = MugiGlass.onMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).mugiGlass(CircleShape, on = true).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center,
) { Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(21.dp)) }

@Composable
private fun Tag(name: String, wish: MugiWish, modifier: Modifier, onTap: () -> Unit) {
    val with = wish.with.any { it.equals(name, true) }
    val without = wish.without.any { it.equals(name, true) }
    Row(
        modifier.height(44.dp).then(if (with) Modifier.mugiGlass(CircleShape, on = true) else if (without) Modifier.clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.08f)) else Modifier.clip(CircleShape))
            .clickable(role = Role.Button, onClick = onTap).semantics { stateDescription = if (with) "With" else if (without) "Without" else "" }.padding(start = 14.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name, color = if (without) MugiGlass.soft else MugiGlass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textDecoration = if (without) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f),
        )
        if (with || without) Icon(if (with) Icons.Rounded.Check else Icons.Rounded.Remove, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(18.dp))
    }
}
