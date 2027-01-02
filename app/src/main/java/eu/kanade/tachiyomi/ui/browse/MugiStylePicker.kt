package eu.kanade.tachiyomi.ui.browse

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.LocalMugiOwnColors
import eu.kanade.presentation.browse.MugiGlassShelfRow
import eu.kanade.presentation.browse.MugiRowEdit
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.browse.MugiStyledCovers
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.more.settings.mugiPageBackdrop
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiFeed
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowSetup
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowStyles
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle

/** What you have now, in Change this page; it opens the page where you pick another. */
@Composable
internal fun MugiStyleLine(onOpen: () -> Unit) {
    val pick = MugiRowStyles.pick.value
    val now = MugiRowStyles.Sets.firstOrNull { it.second == pick }?.first ?: listOfNotNull(pick.first.title, pick.second?.title).joinToString(" + ")
    Row(
        Modifier.fillMaxWidth().mugiGlass(RoundedCornerShape(26.dp)).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 68.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("How rows look", color = MugiGlass.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(now, color = MugiGlass.soft, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("Change", color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MugiGlass.progress, modifier = Modifier.size(22.dp))
    }
}

private val Idle = MugiShelfActions(onOpen = {})

/**
 * How rows look (owner-approved picture, Jan 1): your own page on top as it will be, and under it ready-made sets, one look for
 * every row, or a look for the row you tap. Nothing counts until "Use this".
 */
@Composable
internal fun MugiStylePage(page: String, all: List<MugiEditRow>, novel: Boolean, onClose: () -> Unit) {
    var pick by remember { mutableStateOf(MugiRowStyles.pick.value) }
    var own by remember { mutableStateOf(MugiRowSetup.of(page).styles) }
    val pool = remember(all.map { it.id }) { all.flatMap { it.books.orEmpty().take(10) }.distinctBy { it.manga.id } }
    // the rows you can see; a genres row has its books once it was opened, so it borrows some here
    val rows = remember(all.map { it.id to it.on }, pool.size) { all.filter { it.on && it.look != Look.SURPRISE && (!it.books.isNullOrEmpty() || it.look == Look.GENRES) } }
    fun lookOf(i: Int): MugiStyle = own[rows[i].id] ?: pick.at(i)
    var tab by remember { mutableIntStateOf(if (own.isNotEmpty()) 2 else if (MugiRowStyles.Sets.any { it.second == pick }) 0 else if (pick.second == null) 1 else 0) }
    var marked by remember { mutableStateOf((rows.firstOrNull { it.look == Look.COVERS } ?: rows.firstOrNull { it.look != Look.LIST })?.id) }
    val scroll = rememberScrollState()
    val tops = remember { HashMap<String, Int>() }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().mugiPageBackdrop().pointerInput(Unit) { detectTapGestures {} }.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).mugiGlass(CircleShape).clickable(role = Role.Button, onClickLabel = "Close", onClick = onClose).semantics { contentDescription = "Close without changing" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Close, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(21.dp))
            }
            Text("How rows look", color = MugiGlass.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics { heading() })
            Box(
                Modifier.height(46.dp).clip(CircleShape).background(MugiGlass.main).clickable(role = Role.Button) {
                    MugiRowStyles.use(pick)
                    MugiRowSetup.set(page, MugiRowSetup.of(page).copy(styles = own))
                    onClose()
                }.padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Use this", color = MugiGlass.onMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) }
        }
        // your page
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val frame = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
            Box(
                Modifier.widthIn(max = 400.dp).fillMaxWidth(0.8f).fillMaxHeight().shadow(14.dp, frame).clip(frame).background(if (MugiGlass.light) Color(0xFF2A2018) else Color(0xFF3A3A40))
                    .padding(start = 5.dp, end = 5.dp, top = 5.dp).clip(RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp)).mugiPageBackdrop(),
            ) {
                CompositionLocalProvider(LocalMugiOwnColors provides false, eu.kanade.presentation.browse.LocalMugiStill provides true) {
                    Column(Modifier.fillMaxWidth().verticalScroll(scroll).small(0.76f).padding(top = 12.dp, bottom = 20.dp)) {
                        rows.forEachIndexed { i, r ->
                            val on = tab == 2 && marked == r.id
                            Box(Modifier.onGloballyPositioned { tops[r.id] = it.positionInParent().y.toInt() }) {
                                Box(Modifier.clearAndSetSemantics {}) { Sample(r, lookOf(i), pool, i, novel) }
                                Box(
                                    Modifier.matchParentSize().padding(horizontal = 10.dp).padding(bottom = 10.dp).clip(RoundedCornerShape(26.dp))
                                        .then(if (on) Modifier.border(4.dp, MugiGlass.ink, RoundedCornerShape(26.dp)) else Modifier)
                                        .clickable(role = Role.Button, onClickLabel = "Change only this row") { marked = r.id; tab = 2 }.semantics { contentDescription = r.name; selected = on },
                                )
                            }
                        }
                    }
                }
            }
        }
        // where you see what you pick: the row it's for, or the first rows of covers (a list and the big book on top look alike in most)
        LaunchedEffect(tab, marked, pick, own) {
            kotlinx.coroutines.delay(60)
            val at = if (tab == 2) marked else rows.firstOrNull { it.look == Look.COVERS }?.id
            tops[at]?.let { scroll.animateScrollTo((it * 0.76f).toInt().coerceAtLeast(0)) }
        }
        Panel(tab, { tab = it }) {
            when (tab) {
                0 -> {
                    Strip(MugiRowStyles.Sets, MugiRowStyles.Sets.indexOfFirst { it.second == pick && own.isEmpty() }) { (name, p) ->
                        Choice(name, pick == p && own.isEmpty(), 112.dp, 138.dp, { pick = p; own = emptyMap() }) {
                            Column(Modifier.fillMaxWidth().small(0.25f).padding(top = 18.dp)) {
                                rows.filter { it.look != Look.LIST }.take(3).forEachIndexed { i, r -> Sample(r, p.at(i), pool, i, novel, Look.COVERS) }
                            }
                        }
                    }
                    Hint("Sets that go well together. Tap one to see it on your page.")
                }
                1 -> {
                    Looks(pick.first.takeIf { pick.second == null && own.isEmpty() }, pool, novel) { pick = MugiRowStyles.Pick(it); own = emptyMap() }
                    Hint("Every row gets this look.")
                }
                else -> {
                    val at = rows.indexOfFirst { it.id == marked }
                    val row = rows.getOrNull(at)
                    Text(
                        buildAnnotatedString {
                            append("Look for ")
                            pushStyle(SpanStyle(color = MugiGlass.progress, fontWeight = FontWeight.Bold))
                            append(row?.name ?: "a row")
                            pop()
                        },
                        color = MugiGlass.soft, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp),
                    )
                    if (row?.look == Look.LIST) {
                        Hint("This row is a list. Hold its name on the page to make it covers first.")
                    } else {
                        Looks(if (at >= 0) lookOf(at) else null, pool, novel) { l -> if (row != null) own = if (l == pick.at(at)) own - row.id else own + (row.id to l) }
                        Hint("Tap a row above, then pick its look.")
                    }
                }
            }
        }
    }
}

/** One of your rows, in this look. */
@Composable
private fun Sample(r: MugiEditRow, style: MugiStyle, pool: List<MugiShelfBook>, place: Int, novel: Boolean, look: Look? = null) {
    val books = remember(r.id, r.books?.size, pool.size) { (r.books?.takeIf { it.size >= 3 } ?: pool.drop(place * 3 % pool.size.coerceAtLeast(1)) + pool).take(8) }
    MugiGlassShelfRow(
        remember(r.id, books, look) { MugiShelf(r.name, r.kind, look ?: if (r.look == Look.GENRES) Look.COVERS else r.look, books, true) }, novel, Idle,
        edit = MugiRowEdit(style, place, false, {}, r.look, null, null, null, null, null) {},
    ) {}
}

@Composable
private fun Panel(tab: Int, onTab: (Int) -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    // the bar with Home and Library lies over the page's end
    val bar = maxOf(eu.kanade.presentation.components.LocalMugiIslandInset.current, androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    Column(Modifier.fillMaxWidth().shadow(18.dp, shape).mugiGlassSolid(shape).then(if (MugiGlass.light) Modifier.background(Color(0xA6FFFFFF)) else Modifier).padding(bottom = bar).padding(top = 14.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(CircleShape).background(MugiGlass.ink.copy(alpha = 0.08f)).padding(4.dp)) {
            listOf("Ready-made", "One look", "Row by row").forEachIndexed { i, t ->
                val on = i == tab
                Box(
                    Modifier.weight(1f).height(44.dp).then(if (on) Modifier.shadow(if (MugiGlass.light) 3.dp else 0.dp, CircleShape).background(if (MugiGlass.light) Color.White else Color(0x3DFFFFFF), CircleShape) else Modifier)
                        .clip(CircleShape).clickable(role = Role.Tab) { onTab(i) }.semantics { selected = on },
                    contentAlignment = Alignment.Center,
                ) { Text(t, color = if (on) MugiGlass.ink else MugiGlass.soft, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
        Spacer(Modifier.height(12.dp))
        // the same height in all three, so the page above stays still
        Column(Modifier.fillMaxWidth().heightIn(min = 206.dp)) { content() }
    }
}

@Composable
private fun Hint(text: String) = Text(text, color = MugiGlass.soft, fontSize = 13.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))

@Composable
private fun <T> Strip(all: List<T>, at: Int, card: @Composable (T) -> Unit) {
    // all of them at once: a swipe never waits for the next picture
    val list = rememberScrollState()
    val step = with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.roundToPx() }
    LaunchedEffect(Unit) { if (at > 1) list.scrollTo((at - 1) * step) }
    Row(Modifier.fillMaxWidth().horizontalScroll(list).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) { all.forEach { card(it) } }
}

@Composable
private fun Looks(now: MugiStyle?, pool: List<MugiShelfBook>, novel: Boolean, onPick: (MugiStyle) -> Unit) = Strip(MugiRowStyles.All, MugiRowStyles.All.indexOf(now)) { l ->
    Choice(l.title, l == now, 142.dp, 112.dp, { onPick(l) }) {
        val feed = remember(pool.size) { MugiFeed(pool.drop(MugiRowStyles.All.indexOf(l)).ifEmpty { pool }.take(8), true, 0) {} }
        Column(Modifier.fillMaxWidth().small(0.36f).padding(top = 30.dp)) { MugiStyledCovers(l, feed, novel, Idle) }
    }
}

@Composable
private fun Choice(name: String, on: Boolean, wide: Dp, tall: Dp, onClick: () -> Unit, picture: @Composable () -> Unit) =
    Column(Modifier.width(wide).clip(RoundedCornerShape(19.dp)).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.fillMaxWidth().height(tall).clip(shape).mugiPageBackdrop().clipToBounds()) {
            CompositionLocalProvider(LocalMugiOwnColors provides false, eu.kanade.presentation.browse.LocalMugiStill provides true) {
                // drawn once and kept as a picture, so swiping through them stays light
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.clearAndSetSemantics {}) { picture() }
            }
            Box(Modifier.matchParentSize().border(if (on) 3.dp else 1.dp, if (on) MugiGlass.ink else MugiGlass.line, shape).clickable(interactionSource = null, indication = null, onClick = onClick).clearAndSetSemantics {})
        }
        Text(name, color = if (on) MugiGlass.progress else MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp, bottom = 2.dp))
    }

/** The real rows, laid out as wide as a phone and drawn small; as tall as they are. */
private fun Modifier.small(by: Float) = layout { m, c ->
    val wide = (c.maxWidth / by).toInt()
    val p = m.measure(Constraints(minWidth = wide, maxWidth = wide))
    val tall = (p.height * by).toInt()
    layout(c.maxWidth, if (c.hasBoundedHeight) tall.coerceAtMost(c.maxHeight) else tall) {
        p.placeWithLayer(0, 0) {
            scaleX = by
            scaleY = by
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}
