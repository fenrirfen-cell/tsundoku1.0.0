package eu.kanade.presentation.more.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.MugiArt
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.presentation.components.mugiArt
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.screen.SettingsNovelReaderScreen
import eu.kanade.presentation.more.settings.screen.SettingsReaderScreen
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.util.collectAsState

private val Ink = Color(0xFFF5F6F8)
private val Quiet = Color(0xFFB4B5BA)
/** Words on the page itself; [Ink] and [Quiet] stand on the dark sample. */
private val Word get() = MugiScreenColors.Secondary

/** A page behind a row of the reader's settings: the old settings that belong together. */
internal class MugiReaderPart(val key: String, val name: String, val line: String, val items: List<Preference.PreferenceItem<out Any, out Any>>, val now: String? = null)

/** A setting that moved to a page of its own is still found by the settings search. */
internal class MugiReaderPartScreen(private val novel: Boolean, private val part: String, private val wanted: String? = null) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        // beside the list on a big screen there is no way back of its own
        val back = LocalBackPress.current ?: { navigator.pop(); Unit }
        remember { if (wanted != null) SearchableSettings.highlightKey = wanted; true }
        val page = (if (novel) SettingsNovelReaderScreen.mugiParts() else SettingsReaderScreen.mugiParts()).firstOrNull { it.key == this.part }
        PreferenceScaffold(titleRes = MR.strings.pref_category_reader, onBackPressed = back, mugiTitle = page?.name ?: "Reader") {
            listOfNotNull(page?.let { Preference.PreferenceGroup(title = it.name, preferenceItems = it.items) })
        }
    }
}

/** Rows to the other pages. */
@Composable
private fun rows(novel: Boolean, parts: List<MugiReaderPart>): List<Preference.PreferenceItem<out Any, out Any>> {
    val navigator = LocalNavigator.currentOrThrow
    return parts.map { p ->
        Preference.PreferenceItem.TextPreference(
            title = p.name, subtitle = p.line,
            widget = p.now?.let { now -> { Text(now, color = MugiScreenColors.Accent, fontSize = 15.sp, maxLines = 1) } },
            onClick = { navigator.push(MugiReaderPartScreen(novel, p.key)) },
        )
    }
}

/** Something you searched for that isn't on the first page: on to the page it's on. */
@Composable
private fun FindElsewhere(novel: Boolean, here: List<Preference>, parts: List<MugiReaderPart>) {
    val navigator = LocalNavigator.currentOrThrow
    val wanted = remember { SearchableSettings.highlightKey }
    LaunchedEffect(Unit) {
        if (wanted == null || here.any { g -> g is Preference.PreferenceGroup && g.preferenceItems.any { it.title == wanted } }) return@LaunchedEffect
        parts.firstOrNull { p -> p.items.any { it.title == wanted } }?.let { navigator.push(MugiReaderPartScreen(novel, it.key, wanted)) }
    }
}

// ---- manga ----

@Composable
internal fun MugiMangaReaderPage(pref: ReaderPreferences, parts: List<MugiReaderPart>, short: (strip: Boolean) -> List<Preference.PreferenceItem<out Any, out Any>>, actions: @Composable RowScope.() -> Unit) {
    val back = LocalBackPress.current
    val flag by pref.defaultReadingMode.collectAsState()
    val mode = ReadingMode.fromPreference(flag).takeIf { it in Modes.map { m -> m.mode } } ?: ReadingMode.RIGHT_TO_LEFT
    val strip = mode.type is ReadingMode.ViewerType.Webtoon
    val pages = parts.filter { it.key == if (strip) "strip" else "pages" }
    val rest = parts - pages.toSet()
    val shown = listOf(
        Preference.PreferenceGroup(title = "For this way of reading", preferenceItems = short(strip) + rows(false, pages)),
        Preference.PreferenceGroup(title = "Every way of reading", preferenceItems = rows(false, rest)),
    )
    FindElsewhere(false, shown, parts)
    PreferenceScaffold(
        titleRes = MR.strings.pref_category_reader, onBackPressed = back, mugiTitle = "Manga reader", actions = actions,
        top = { ReadingModes(mode) { pref.defaultReadingMode.set(it.flagValue) } },
    ) { shown }
}

private class ModeLook(val mode: ReadingMode, val name: String, val line: String, val kind: String)

private val Modes = listOf(
    ModeLook(ReadingMode.RIGHT_TO_LEFT, "Right to left", "The next page is on the left", "Manga"),
    ModeLook(ReadingMode.LEFT_TO_RIGHT, "Left to right", "The next page is on the right", "Comics"),
    ModeLook(ReadingMode.VERTICAL, "Vertical", "The next page is below", "One by one"),
    ModeLook(ReadingMode.WEBTOON, "Long strip", "One long page, you just keep scrolling", "Webtoon"),
    ModeLook(ReadingMode.CONTINUOUS_VERTICAL, "With gaps", "You keep scrolling, with space between pages", "Scrolling"),
)

/** How you read, shown by a sample page that moves (owner, Dec 29: "needs a major upgrade"). */
@Composable
private fun ReadingModes(mode: ReadingMode, onPick: (ReadingMode) -> Unit) {
    val look = Modes.first { it.mode == mode }
    val accent = MugiScreenColors.Accent
    val turn = rememberInfiniteTransition(label = "sample")
    val t by turn.animateFloat(0f, 1f, infiniteRepeatable(tween(if (mode.type is ReadingMode.ViewerType.Webtoon) 9000 else 3600, easing = LinearEasing), RepeatMode.Restart), label = "page")
    Column {
        MugiPartName("How you read")
        val shape = RoundedCornerShape(26.dp)
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(306.dp).clip(shape).background(Brush.linearGradient(listOf(Color(0xFF2B2431), Color(0xFF17171B))))
                .border(1.dp, MugiIslandLook.Rim, shape),
        ) {
            Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.30f), Color.Transparent), Offset(size.width * 0.72f, 30f), size.width * 0.6f), size.width * 0.6f, Offset(size.width * 0.72f, 30f))
                sample(mode, t)
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(112.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0xE60D0D0F), 1f to Color(0xFF0D0D0F))))
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(look.name, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(look.line, color = Quiet, fontSize = 13.5.sp, lineHeight = 18.sp)
                }
                Text(
                    look.kind, color = Ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x33FFFFFF), CircleShape).padding(horizontal = 11.dp, vertical = 5.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Modes.forEach { m ->
                val on = m.mode == mode
                Column(
                    Modifier.width(74.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.RadioButton) { onPick(m.mode) }.semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val s = RoundedCornerShape(16.dp)
                    Canvas(
                        Modifier.fillMaxWidth().height(68.dp).clip(s).background(if (on) accent.copy(alpha = 0.14f) else MugiIslandLook.Surface)
                            .border(if (on) 2.dp else 1.dp, if (on) accent else MugiIslandLook.Rim, s),
                    ) { small(m.mode) }
                    Text(
                        m.name, color = if (on) accent else Word, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Visible, modifier = Modifier.padding(top = 5.dp, bottom = 4.dp),
                    )
                }
            }
        }
    }
}

private fun ease(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

private val PageOne = listOf(MugiArt.CITY, MugiArt.MOON, MugiArt.SAND, MugiArt.PEAK)
private val PageTwo = listOf(MugiArt.PEAK, MugiArt.SEA, MugiArt.WOOD, MugiArt.MOON)

/** A manga page: white paper, four panels, two empty balloons. */
private fun DrawScope.paper(at: Offset, s: Size, arts: List<MugiArt>) {
    drawRoundRect(Color(0x66000000), at + Offset(0f, 6.dp.toPx()), s, CornerRadius(6.dp.toPx()))
    drawRoundRect(Color(0xFFF3F3F1), at, s, CornerRadius(5.dp.toPx()))
    val m = s.width * 0.055f
    val g = s.width * 0.03f
    val w = s.width - m * 2
    val h = s.height - m * 2
    fun panel(a: MugiArt, x: Float, y: Float, pw: Float, ph: Float) {
        val o = at + Offset(m + x, m + y)
        mugiArt(a, o, Size(pw, ph), gray = true)
        drawRect(Color(0xFF111111), o, Size(pw, ph), style = Stroke(1.2.dp.toPx()))
    }
    val r1 = h * 0.36f
    val r2 = h * 0.29f
    val r3 = h - r1 - r2 - g * 2
    panel(arts[0], 0f, 0f, w, r1)
    panel(arts[1], 0f, r1 + g, (w - g) / 2, r2)
    panel(arts[2], (w + g) / 2, r1 + g, (w - g) / 2, r2)
    panel(arts[3], 0f, r1 + r2 + g * 2, w, r3)
    listOf(Offset(0.12f, 0.06f), Offset(0.66f, 0.80f)).forEach { b ->
        val o = at + Offset(s.width * b.x, s.height * b.y)
        val bs = Size(s.width * 0.23f, s.height * 0.09f)
        drawOval(Color.White, o, bs)
        drawOval(Color(0xFF111111), o, bs, style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.sample(mode: ReadingMode, t: Float) {
    when (mode) {
        ReadingMode.WEBTOON, ReadingMode.CONTINUOUS_VERTICAL -> {
            val w = 146.dp.toPx()
            val x = (size.width - w) / 2
            val gap = if (mode == ReadingMode.CONTINUOUS_VERTICAL) 14.dp.toPx() else 0f
            val one = 128.dp.toPx() + gap
            val arts = listOf(MugiArt.CITY, MugiArt.SEA, MugiArt.MOON, MugiArt.PEAK, MugiArt.WOOD, MugiArt.SAND)
            drawRect(Color(0xFF0A0A0B), Offset(x - 5.dp.toPx(), 0f), Size(w + 10.dp.toPx(), size.height))
            clipRect(x, 0f, x + w, size.height) {
                val moved = t * one * arts.size
                val first = (moved / one).toInt()
                for (i in 0..3) mugiArt(arts[(first + i) % arts.size], Offset(x, (first + i) * one - moved), Size(w, one - gap))
            }
        }
        else -> {
            val s = Size(142.dp.toPx(), 200.dp.toPx())
            val home = Offset((size.width - s.width) / 2, 16.dp.toPx())
            // still, turn, still
            val k = ease(t, 0.30f, 0.62f)
            val far = if (mode == ReadingMode.VERTICAL) size.height else size.width
            val dir = when (mode) {
                ReadingMode.LEFT_TO_RIGHT -> Offset(1f, 0f)
                ReadingMode.VERTICAL -> Offset(0f, 1f)
                else -> Offset(-1f, 0f)
            }
            paper(home - dir * (far * k), s, PageOne)
            paper(home + dir * (far * (1f - k)), s, PageTwo)
        }
    }
}

/** The little picture on each button. */
private fun DrawScope.small(mode: ReadingMode) {
    fun box(a: MugiArt, x: Float, y: Float, w: Float, h: Float) {
        val u = 1.dp.toPx()
        mugiArt(a, Offset(x * u, y * u), Size(w * u, h * u), gray = true)
        drawRoundRect(Color(0xFFEEEEEE), Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(2 * u), style = Stroke(1.3f * u))
    }
    when (mode) {
        ReadingMode.LEFT_TO_RIGHT -> { box(MugiArt.CITY, 10f, 16f, 25f, 36f); box(MugiArt.WOOD, 39f, 16f, 25f, 36f) }
        ReadingMode.VERTICAL -> { box(MugiArt.SEA, 22f, 5f, 30f, 27f); box(MugiArt.SAND, 22f, 36f, 30f, 27f) }
        ReadingMode.WEBTOON -> { box(MugiArt.SAND, 23f, -3f, 28f, 37f); box(MugiArt.SEA, 23f, 34f, 28f, 37f) }
        ReadingMode.CONTINUOUS_VERTICAL -> { box(MugiArt.MOON, 23f, 3f, 28f, 17f); box(MugiArt.CITY, 23f, 25f, 28f, 17f); box(MugiArt.PEAK, 23f, 47f, 28f, 17f) }
        else -> { box(MugiArt.PEAK, 10f, 16f, 25f, 36f); box(MugiArt.MOON, 39f, 16f, 25f, 36f) }
    }
}

// ---- novels ----

@Composable
internal fun MugiNovelReaderPage(pref: ReaderPreferences, text: List<Preference.PreferenceItem<out Any, out Any>>, parts: List<MugiReaderPart>, actions: @Composable RowScope.() -> Unit) {
    val back = LocalBackPress.current
    val shown = listOf(
        Preference.PreferenceGroup(title = "Text", preferenceItems = text),
        Preference.PreferenceGroup(title = "More", preferenceItems = rows(true, parts)),
    )
    FindElsewhere(true, shown, parts)
    PreferenceScaffold(titleRes = MR.strings.pref_category_reader, onBackPressed = back, mugiTitle = "Novel reader", actions = actions, top = { NovelSample(pref) }) { shown }
}

/** The colors the reader really uses ("App" follows the app: dark). */
private fun paperOf(theme: String, bg: Int, ink: Int): Pair<Color, Color> = when (theme) {
    "light" -> Color.White to Color.Black
    "dark" -> Color(0xFF121212) to Color(0xFFE0E0E0)
    "sepia" -> Color(0xFFF4ECD8) to Color(0xFF5B4636)
    "black" -> Color.Black to Color(0xFFCCCCCC)
    "grey" -> Color(0xFF292832) to Color(0xFFCCCCCC)
    "custom" -> (if (bg != 0) Color(bg) else Color.White) to (if (ink != 0) Color(ink) else Color.Black)
    else -> MugiIslandLook.base(false) to Ink
}

/** A few lines of text that change while you set them. */
@Composable
private fun NovelSample(pref: ReaderPreferences) {
    val theme by pref.novelTheme.collectAsState()
    val size by pref.novelFontSize.collectAsState()
    val high by pref.novelLineHeight.collectAsState()
    val family by pref.novelFontFamily.collectAsState()
    val align by pref.novelTextAlign.collectAsState()
    val indent by pref.novelParagraphIndent.collectAsState()
    val between by pref.novelParagraphSpacing.collectAsState()
    val left by pref.novelMarginLeft.collectAsState()
    val right by pref.novelMarginRight.collectAsState()
    val lower by pref.novelForceTextLowercase.collectAsState()
    val bg by pref.novelBackgroundColor.collectAsState()
    val ink by pref.novelFontColor.collectAsState()
    val (paper, words) = paperOf(theme, bg, ink)
    val shape = RoundedCornerShape(22.dp)
    val style = TextStyle(
        color = words, fontSize = size.sp, lineHeight = (size * high).sp, textIndent = TextIndent(firstLine = indent.em),
        fontFamily = when {
            "mono" in family -> FontFamily.Monospace
            family == "sans-serif" || "sans-serif" in family -> FontFamily.SansSerif
            "serif" in family -> FontFamily.Serif
            else -> FontFamily.Default
        },
        textAlign = when (align) {
            "center" -> TextAlign.Center
            "right" -> TextAlign.Right
            "justify" -> TextAlign.Justify
            else -> TextAlign.Left
        },
    )
    fun said(t: String) = if (lower) t.lowercase() else t
    Column {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp).clip(shape).background(paper).border(1.dp, MugiIslandLook.Rim, shape)
                .heightIn(min = 150.dp, max = 250.dp).padding(start = left.dp, end = right.dp, top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy((size * between).dp),
        ) {
            Text(said("The lantern swayed once, then held still. Somewhere below the deck, the old compass had started to turn again."), style = style, overflow = TextOverflow.Clip)
            Text(said("“That’s not north,” she said."), style = style, overflow = TextOverflow.Clip)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("app" to "App", "black" to "Black", "grey" to "Grey", "sepia" to "Sepia", "light" to "Light") + if (theme == "custom") listOf("custom" to "Custom") else emptyList()).forEach { (t, n) ->
                val on = t == theme || (t == "app" && theme == "dark")
                val (p, w) = paperOf(t, bg, ink)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.RadioButton) { pref.novelTheme.set(t) }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(p).border(if (on) 2.dp else 1.dp, if (on) MugiScreenColors.Accent else Color(0x3DFFFFFF), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text("Aa", color = w, fontSize = 17.sp, fontFamily = FontFamily.Serif) }
                    Text(n, color = if (on) MugiScreenColors.Accent else Word, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 3.dp))
                }
            }
        }
    }
}
