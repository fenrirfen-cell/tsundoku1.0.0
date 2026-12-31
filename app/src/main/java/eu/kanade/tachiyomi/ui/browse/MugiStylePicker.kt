package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.LocalMugiOwnColors
import eu.kanade.presentation.browse.MugiDots
import eu.kanade.presentation.browse.MugiLean
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.MugiStyledBig
import eu.kanade.presentation.browse.MugiStyledCovers
import eu.kanade.presentation.browse.mugiCollector
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiFeed
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowStyles
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle
import tachiyomi.domain.manga.model.asMangaCover

private const val Sheet = 6

/**
 * Row style in Change this page (owner-approved picture, Dec 31): pairs that go well together, or your own two. A tap counts at
 * once; the X on top puts everything back.
 */
@Composable
internal fun MugiStylePicker(books: List<MugiShelfBook>, novel: Boolean) {
    val pick = MugiRowStyles.pick.value
    var own by remember { mutableStateOf(pick !in MugiRowStyles.Pairs && pick != MugiRowStyles.Pick()) }
    Column(Modifier.fillMaxWidth().mugiGlass(RoundedCornerShape(26.dp)).padding(vertical = 13.dp)) {
        Text("Row style", color = MugiGlass.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp).semantics { heading() })
        Text("For Home and every plugin's page", color = MugiGlass.soft, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, bottom = 9.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Tab("Recommended", !own, Modifier.weight(1f)) { own = false }
            Tab("Make your own", own, Modifier.weight(1f)) { own = true }
        }
        Spacer(Modifier.height(8.dp))
        if (own) Own(pick, books) else Recommended(pick, books, novel)
    }
}

@Composable
private fun Tab(name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.height(48.dp).clip(CircleShape).clickable(role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().mugiGlassKey(CircleShape, on), contentAlignment = Alignment.Center) { Text(name, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
    }

// ---- recommended ----

@Composable
private fun Recommended(pick: MugiRowStyles.Pick, books: List<MugiShelfBook>, novel: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val across = if (maxWidth >= 600.dp) 3 else 2
    val sheets = MugiRowStyles.Pairs.chunked(Sheet)
    val pager = rememberPagerState(MugiRowStyles.Pairs.indexOf(pick).coerceAtLeast(0) / Sheet) { sheets.size }
    Column {
        HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, key = { it }) { n ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sheets[n].chunked(across).forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { p -> PairCard(p, p == pick, books, novel, Modifier.weight(1f)) }
                        repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        MugiDots(pager)
    }
}

@Composable
private fun PairCard(pair: MugiRowStyles.Pick, on: Boolean, books: List<MugiShelfBook>, novel: Boolean, modifier: Modifier) {
    val second = pair.second ?: pair.first
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.choice(shape, on).clickable(role = Role.RadioButton) { MugiRowStyles.use(pair) }.semantics { selected = on }.padding(bottom = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(140.dp)) {
            // your own books in both looks, small; nothing in it can be tapped
            CompositionLocalProvider(LocalMugiOwnColors provides false) {
                val some = remember(books) { MugiFeed(books.take(6), true, 0) {} }
                val rest = remember(books) { MugiFeed((books.drop(2) + books.take(2)).take(6), true, 0) {} }
                Column(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).clipToBounds().shrunk(0.4f).clearAndSetSemantics {}.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    if (books.isNotEmpty()) {
                        MugiStyledBig(pair.first, some, novel, Idle)
                        Spacer(Modifier.height(10.dp))
                        MugiStyledCovers(second, rest, novel, Idle, small = true, turn = 1)
                    }
                }
            }
            Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null) { MugiRowStyles.use(pair) }.clearAndSetSemantics {})
            if (on) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(MugiGlass.main), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Check, contentDescription = null, tint = MugiGlass.onMain, modifier = Modifier.size(14.dp))
                }
            }
        }
        Text(
            buildAnnotatedString {
                append(pair.first.title)
                pushStyle(SpanStyle(color = MugiGlass.soft))
                append(" + ${second.title}")
                pop()
            },
            color = MugiGlass.ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 7.dp),
        )
    }
}

private val Idle = MugiShelfActions(onOpen = {})

@Composable
private fun Modifier.choice(shape: Shape, on: Boolean): Modifier =
    clip(shape).background(if (MugiGlass.light) Color(0x66FFFFFF) else Color(0x2E000000)).border(if (on) 2.5.dp else 1.dp, if (on) MugiGlass.main else MugiGlass.line, shape)

/** The real rows, laid out as wide as a phone and drawn small. */
private fun Modifier.shrunk(by: Float) = layout { m, c ->
    val wide = (c.maxWidth / by).toInt()
    val p = m.measure(Constraints(minWidth = wide, maxWidth = wide))
    layout(c.maxWidth, c.maxHeight) {
        p.placeWithLayer(0, 0) {
            scaleX = by
            scaleY = by
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

// ---- your own two ----

@Composable
private fun Own(pick: MugiRowStyles.Pick, books: List<MugiShelfBook>) {
    // which of the two the next tap changes
    var slot by remember { mutableIntStateOf(1) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Slot(1, "First look", pick.first.title, slot == 1, Modifier.weight(1f)) { slot = 1 }
        Slot(2, "Second look", pick.second?.title ?: "Same as the first", slot == 2, Modifier.weight(1f)) { slot = 2 }
    }
    Spacer(Modifier.height(10.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = if (maxWidth >= 600.dp) 7 else 4
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            MugiStyle.entries.chunked(across).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    line.forEach { s ->
                        val number = if (s == pick.first) 1 else if (s == pick.second) 2 else 0
                        Look(s, number, books, Modifier.weight(1f)) {
                            if (slot == 1) {
                                // the second one was picked as first: they change places
                                MugiRowStyles.use(if (s == pick.second) MugiRowStyles.Pick(s, pick.first) else pick.copy(first = s))
                                slot = 2
                            } else {
                                MugiRowStyles.use(if (s == pick.first && pick.second != null) MugiRowStyles.Pick(pick.second, s) else pick.copy(second = s))
                                slot = 1
                            }
                        }
                    }
                    repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (pick.second != null) {
        Box(
            Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp).fillMaxWidth().heightIn(min = 48.dp).mugiGlassKey(CircleShape).clickable(role = Role.Button) { MugiRowStyles.use(MugiRowStyles.Pick(pick.first)); slot = 1 },
            contentAlignment = Alignment.Center,
        ) { Text("Use one look for every row", color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Number(n: Int, modifier: Modifier = Modifier) = Box(modifier.size(21.dp).clip(CircleShape).background(MugiGlass.main), contentAlignment = Alignment.Center) {
    Text("$n", color = MugiGlass.onMain, fontSize = 12.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.ExtraBold)
}

@Composable
private fun Slot(n: Int, word: String, name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Row(modifier.heightIn(min = 52.dp).mugiGlassKey(RoundedCornerShape(16.dp), on).clickable(role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Number(n)
        Column(Modifier.padding(start = 9.dp)) {
            Text(word, color = MugiGlass.soft, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(name, color = MugiGlass.ink, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

@Composable
private fun Look(style: MugiStyle, number: Int, books: List<MugiShelfBook>, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).semantics { selected = number > 0; contentDescription = style.title }, horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(13.dp)
        Box(Modifier.fillMaxWidth().height(84.dp).choice(shape, number > 0)) {
            Column(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(2) { row -> Small(style, List(4) { i -> books.getOrNull((row * 3 + i) % books.size.coerceAtLeast(1)) }) }
            }
            if (number > 0) Number(number, Modifier.align(Alignment.BottomEnd).padding(4.dp))
        }
        Text(style.title, color = MugiGlass.ink, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics {})
    }

/** A look in a few strokes: a row's name and its books. */
@Composable
private fun Small(style: MugiStyle, books: List<MugiShelfBook?>) {
    val ink = MugiGlass.ink
    val glass = Modifier.background(ink.copy(alpha = 0.16f))

    @Composable
    fun Art(i: Int, m: Modifier, shape: Shape = RoundedCornerShape(4.dp), up: Boolean = true) = Box(m.clip(shape).background(MugiGlass.line)) {
        books.getOrNull(i)?.let { AsyncImage(it.manga.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop, alignment = if (up) Alignment.TopCenter else Alignment.BottomCenter, modifier = Modifier.fillMaxSize()) }
    }

    @Composable
    fun Bar(m: Modifier) = Box(m.height(3.dp).clip(CircleShape).background(ink.copy(alpha = 0.9f)))
    val box = when (style) {
        MugiStyle.BOXES -> Modifier.padding(horizontal = 5.dp).clip(RoundedCornerShape(6.dp)).then(glass).border(0.7.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp, vertical = 3.dp)
        MugiStyle.BANDS -> glass.padding(horizontal = 7.dp, vertical = 3.dp)
        else -> Modifier.padding(horizontal = 7.dp)
    }
    Column(Modifier.fillMaxWidth().then(box), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (style != MugiStyle.BOXES && style != MugiStyle.BANDS) Bar(Modifier.width(18.dp))
        val tall = if (style == MugiStyle.BOXES || style == MugiStyle.BANDS) 25.dp else 25.5.dp
        Row(Modifier.fillMaxWidth().height(tall), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val each = Modifier.weight(1f).fillMaxHeight()
            when (style) {
                MugiStyle.POSTERS -> repeat(2) { Art(it, each, RoundedCornerShape(5.dp)) }
                MugiStyle.TILES -> repeat(2) { c ->
                    Column(each, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(2) { r ->
                            Row(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(3.dp)).then(glass).padding(1.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Art(c + r * 2, Modifier.fillMaxHeight().aspectRatio(0.8f), RoundedCornerShape(2.dp))
                                Bar(Modifier.padding(horizontal = 2.dp).weight(1f))
                            }
                        }
                    }
                }
                MugiStyle.DEPTH -> repeat(3) { i ->
                    val turn = 1 - i
                    Art(i, each.graphicsLayer { transformOrigin = TransformOrigin(if (turn > 0) 1f else 0f, 0.5f); cameraDistance = 5f * density; rotationY = turn * 34f; if (turn != 0) scaleY = 0.86f })
                }
                MugiStyle.PANELS -> repeat(3) { i -> Art(i, each, MugiLean(i > 0, i < 2, 4.dp, 1.5.dp)) }
                MugiStyle.BOOKS -> repeat(3) { i ->
                    Box(each) {
                        Box(Modifier.fillMaxSize().padding(start = 1.5.dp, top = 1.5.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFF1ECE0)))
                        Art(i, Modifier.fillMaxSize().padding(end = 1.8.dp, bottom = 1.8.dp), RoundedCornerShape(2.dp))
                    }
                }
                MugiStyle.ARCHES -> repeat(3) { Art(it, each, RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 12, bottomStartPercent = 12)) }
                MugiStyle.COLLECTOR -> repeat(3) { i -> Box(each.mugiCollector(5.dp)) { Art(i, Modifier.fillMaxSize(), RoundedCornerShape(2.dp)) } }
                MugiStyle.MIRROR -> repeat(3) { i ->
                    Column(each, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Art(i, Modifier.weight(1f).fillMaxWidth(), RoundedCornerShape(3.dp))
                        Art(i, Modifier.height(6.dp).fillMaxWidth().graphicsLayer { scaleY = -1f; alpha = 0.4f }, RoundedCornerShape(2.dp), up = false)
                    }
                }
                MugiStyle.MIXED -> {
                    Art(0, Modifier.weight(0.42f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(3) { Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(2.5.dp)).background(ink.copy(alpha = if (it == 0) 0.42f else 0.16f))) }
                    }
                }
                MugiStyle.CARDS -> repeat(3) { i -> Column(each.clip(RoundedCornerShape(4.dp)).then(glass).border(0.7.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(4.dp)).padding(1.5.dp)) { Art(i, Modifier.weight(1f).fillMaxWidth(), RoundedCornerShape(3.dp)); Spacer(Modifier.height(3.dp)) } }
                else -> repeat(3) { Art(it, each) }
            }
        }
    }
}
