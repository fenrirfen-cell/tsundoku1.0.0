package eu.kanade.presentation.reader

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle as FilledCheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.manga.MugiBook
import eu.kanade.presentation.manga.mugiWalnut
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse chapter end: "Chapter N complete", what's next, Continue, and (for a book that isn't in
 * your library yet) a card offering to add it. Uses the app's own save, folders, sorter answer and
 * tracking; nothing extra is fetched.
 */
object MugiChapterEndPrompt {
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_chapter_end"), Context.MODE_PRIVATE)
    }.getOrNull()

    /** Read settings → Notifications: "Suggest adding books you're reading". */
    var enabled: Boolean
        get() = prefs()?.getBoolean("prompts", true) ?: true
        set(v) { prefs()?.edit()?.putBoolean("prompts", v)?.apply() }

    fun dismissed(mangaId: Long) = prefs()?.getStringSet("not_now", emptySet())?.contains(mangaId.toString()) == true
    fun dismiss(mangaId: Long) {
        val p = prefs() ?: return
        p.edit().putStringSet("not_now", p.getStringSet("not_now", emptySet()).orEmpty() + mangaId.toString()).apply()
    }
}

/** Tells the readers' tap zones this tap was for one of our controls (see [MugiChapterEndState.tapZoneSuppressed]). */
private fun markTap() = MugiChapterEndState.markControlTap(android.os.SystemClock.uptimeMillis())

internal fun chapterLabel(c: Chapter): String =
    if (c.chapterNumber >= 0) "Chapter ${formatChapterNumber(c.chapterNumber)}" else c.name

/** Colours for the ending, from the reader's real background (never a card of our own). */
internal class EndInk(val light: Boolean, voyage: Boolean) {
    val text = if (light) Color(0xFF15161A) else MugiBook.Text
    val muted = if (light) Color(0xFF52525B) else MugiBook.Muted
    /** Ice blue (gold in Voyage), darkened on light pages so it stays readable. */
    val accent = when {
        voyage -> if (light) Color(0xFF8A5A12) else MugiBook.Amber
        light -> Color(0xFF57575A)
        else -> eu.kanade.presentation.components.MugiAccent.now
    }
    val saved = if (light) Color(0xFF15803D) else Color(0xFF79D5AB)
    val error = if (light) Color(0xFFB42318) else MugiBook.Down
    val warn = if (light) Color(0xFF9A5B00) else MugiBook.Warn
}

/** The three approved illustrations, decoded once off the main thread and kept (≈0.6 MB each). */
internal object EndArt {
    private val cache = HashMap<Int, androidx.compose.ui.graphics.ImageBitmap>()
    /** Endings already played in this app session (animations play once per ending). */
    private val played = LinkedHashSet<String>()

    fun res(e: MugiChapterEndState.Ending): Int = when (e) {
        MugiChapterEndState.Ending.CAUGHT_UP -> R.drawable.mugi_end_all_caught_up
        MugiChapterEndState.Ending.STORY_COMPLETE -> R.drawable.mugi_end_story_complete
        MugiChapterEndState.Ending.NEXT, MugiChapterEndState.Ending.UNKNOWN -> R.drawable.mugi_end_chapter_complete
    }

    @Synchronized fun cached(id: Int) = cache[id]

    suspend fun load(res: android.content.res.Resources, id: Int): androidx.compose.ui.graphics.ImageBitmap? =
        cached(id) ?: withContext(Dispatchers.IO) {
            runCatching { android.graphics.BitmapFactory.decodeResource(res, id) }.getOrNull()
                ?.asImageBitmap()
                ?.also { synchronized(this@EndArt) { cache[id] = it } }
        }

    @Synchronized fun firstTime(key: String): Boolean {
        val first = played.add(key)
        while (played.size > 128) played.remove(played.first())
        return first
    }
}

internal fun motionOff(ctx: Context): Boolean = runCatching {
    android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/** Facts for the ending, read from the phone only (database, tracker rows, cached catalog info, source health). */
internal suspend fun endingFacts(ctx: Context, manga: Manga, finished: Chapter, hasNext: Boolean): MugiChapterEndState.Facts =
    withContext(Dispatchers.IO) {
        val fresh = runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(manga.id) }.getOrNull() ?: manga
        val highest = runCatching {
            Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(manga.id)
                .filter { it.chapterNumber >= 0 }.maxOfOrNull { it.chapterNumber } ?: finished.chapterNumber
        }.getOrNull()
        val trackerTotal = runCatching {
            Injekt.get<tachiyomi.domain.track.interactor.GetTracks>().await(manga.id).maxOfOrNull { it.totalChapters }?.toInt()
        }.getOrNull()?.takeIf { it > 0 }
        // cached catalog info only (never fetched here); returns nothing for Secret Library books
        val info = runCatching { eu.kanade.presentation.more.MugiWorkInfo.cached(ctx, manga.id) }.getOrNull()
        val trustedCompleted = when (info?.status?.lowercase()) {
            "completed", "finished" -> true
            "publishing", "releasing", "ongoing", "on hiatus", "hiatus" -> false
            else -> null
        }
        val sourceTrouble = runCatching {
            val id = fresh.source
            val health = eu.kanade.presentation.library.components.MugiSourceHealth.info(id).health
            eu.kanade.presentation.library.components.MugiSourcePause.isPaused(id) ||
                eu.kanade.presentation.library.components.MugiSourcePause.needsLogin(id) ||
                health in setOf(
                    eu.kanade.presentation.library.components.MugiSourceHealth.Health.UNAVAILABLE,
                    eu.kanade.presentation.library.components.MugiSourceHealth.Health.AUTH_REQUIRED,
                    eu.kanade.presentation.library.components.MugiSourceHealth.Health.VERIFICATION_REQUIRED,
                    eu.kanade.presentation.library.components.MugiSourceHealth.Health.ACCESS_BLOCKED,
                ) ||
                (id != tachiyomi.source.local.LocalSource.ID && id != tachiyomi.source.local.LocalNovelSource.ID && Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(id) == null)
        }.getOrDefault(true)
        MugiChapterEndState.Facts(
            hasNext = hasNext,
            finishedNumber = finished.chapterNumber,
            highestKnownNumber = highest,
            sourceStatus = fresh.status,
            sourceTrouble = sourceTrouble,
            trustedCompleted = trustedCompleted,
            trustedTotal = trackerTotal ?: info?.chapters?.takeIf { it > 0 },
        )
    }

/**
 * MugiVerse chapter ending (approved Dec 10 design): illustration, heading and subtitle, cover/title row,
 * the two-button library row, a star divider and what happens next. No card, no toolbar: it sits on the
 * reader's own background, above the reader's own footer.
 *
 * @param direction the ACTIVE reader layout (cue text and arrow).
 * @param lightSurface the reader background is light (white page / light novel theme).
 * @param availableHeight the page height when the panel lives on a fixed page (pager), so the illustration
 *   shrinks before anything clips; null in scrolling readers.
 */
@Composable
fun MugiChapterEnd(
    manga: Manga?,
    finished: Chapter,
    next: Chapter?,
    gap: Int,
    onContinue: (() -> Unit)?,
    direction: MugiChapterEndState.Direction = MugiChapterEndState.Direction.VERTICAL_SCROLL,
    lightSurface: Boolean = false,
    availableHeight: androidx.compose.ui.unit.Dp? = null,
    showEnding: Boolean = true,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val ink = remember(lightSurface, MugiBook.voyage) { EndInk(lightSurface, MugiBook.voyage) }
    val hasNext = next != null

    // the ending never depends on library state; with a next chapter it is known at once
    var ending by remember(manga?.id, finished.id, hasNext) {
        mutableStateOf(
            when {
                hasNext -> MugiChapterEndState.Ending.NEXT
                !showEnding -> MugiChapterEndState.Ending.UNKNOWN // library row only: no ending to work out
                else -> null
            },
        )
    }
    LaunchedEffect(manga?.id, finished.id, hasNext) {
        if (ending != null) return@LaunchedEffect
        ending = MugiChapterEndActions.ending(ctx, manga, finished, hasNext = false)
    }
    val shown = ending ?: MugiChapterEndState.Ending.UNKNOWN

    // entrance: once per ending, 280 ms fade + 12 dp rise, drawn only (layout never moves); off with reduced motion
    val animKey = "${manga?.id}/${finished.id}/$shown"
    val animate = remember(animKey, ending != null) { ending != null && !motionOff(ctx) && EndArt.firstTime(animKey) }
    val enter = remember(animKey, ending != null) { androidx.compose.animation.core.Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animKey, ending != null) {
        if (ending != null && enter.value < 1f) enter.animateTo(1f, androidx.compose.animation.core.tween(280))
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val rise = with(density) { 12.dp.toPx() }
    // until a no-next ending is known (a few ms of local reads) the panel keeps its space but draws nothing
    val visible = if (ending == null) 0f else enter.value

    val body: @Composable () -> Unit = {
        EndBody(manga, finished, next, gap, onContinue, direction, ink, shown, showEnding)
    }
    val art: @Composable (androidx.compose.ui.unit.Dp?) -> Unit = { maxH -> EndIllustration(shown, ink, maxH) }

    androidx.compose.ui.layout.SubcomposeLayout(
        Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .graphicsLayer { alpha = visible; translationY = (1f - visible) * rise },
    ) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bodyP = subcompose("body", body).map { it.measure(loose.copy(maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }
        val bodyH = bodyP.sumOf { it.height }
        // a fixed page: the illustration gets what's left (hidden below 96 dp), so text never clips at large fonts
        val artMax = when {
            !showEnding -> 0
            availableHeight != null -> (availableHeight.roundToPx() - bodyH).coerceAtLeast(0)
            constraints.hasBoundedHeight -> (constraints.maxHeight - bodyH).coerceAtLeast(0)
            else -> Int.MAX_VALUE
        }
        val artP = if (artMax >= 96.dp.roundToPx()) {
            subcompose("art") { art(if (artMax == Int.MAX_VALUE) null else artMax.toDp()) }.map { it.measure(loose.copy(maxHeight = artMax)) }
        } else {
            emptyList()
        }
        // a fixed page too short even for the text (landscape + very large font, vertical pager has no scroll):
        // shrink the text block to fit (not below 60%) instead of clipping it; taps scale with it
        val avail = availableHeight?.roundToPx()
        val scale = if (avail != null && avail > 0 && bodyH > avail) (avail.toFloat() / bodyH).coerceAtLeast(0.6f) else 1f
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else (artP + bodyP).maxOfOrNull { it.width } ?: 0
        val h = constraints.constrainHeight(artP.sumOf { it.height } + (bodyH * scale).toInt())
        layout(w, h) {
            var y = 0
            artP.forEach { p -> p.placeRelative((w - p.width) / 2, y); y += p.height }
            bodyP.forEach { p ->
                if (scale < 1f) {
                    p.placeRelativeWithLayer((w - p.width) / 2, y) {
                        scaleX = scale; scaleY = scale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                    }
                } else {
                    p.placeRelative((w - p.width) / 2, y)
                }
                y += (p.height * scale).toInt()
            }
        }
    }
}

/** The approved artwork on a deliberate black vignette: edges fade out, so no bright rectangle on light pages. */
@Composable
private fun EndIllustration(ending: MugiChapterEndState.Ending, ink: EndInk, maxHeight: androidx.compose.ui.unit.Dp?) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val id = EndArt.res(ending)
    var bmp by remember(id) { mutableStateOf(EndArt.cached(id)) }
    LaunchedEffect(id) { if (bmp == null) bmp = EndArt.load(ctx.resources, id) }
    // 405 × 370 artwork, never wider than 360 dp and never taller than the page allows
    val ratio = 405f / 370f
    val cap = maxHeight?.let { minOf(it, 330.dp) } ?: 330.dp
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = minOf(this.maxWidth * 0.92f, 360.dp, cap * ratio)
        Box(
            Modifier
                .width(width)
                .height(width / ratio)
                .then(if (ink.light) Modifier.clip(RoundedCornerShape(28.dp)).background(Color.Black) else Modifier)
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // soft vignette: the floor's light and the sides fade into black / the page
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(0.78f to Color.Black, 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                    drawRect(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Transparent, 0.06f to Color.Black, 0.94f to Color.Black, 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
        ) {
            bmp?.let {
                Image(
                    bitmap = it,
                    contentDescription = null, // decorative: the heading says the same
                    contentScale = ContentScale.Fit,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }
}

private val EndSerif = androidx.compose.ui.text.font.FontFamily.Serif

@Composable
private fun EndBody(
    manga: Manga?,
    finished: Chapter,
    next: Chapter?,
    gap: Int,
    onContinue: (() -> Unit)?,
    direction: MugiChapterEndState.Direction,
    ink: EndInk,
    ending: MugiChapterEndState.Ending,
    showEnding: Boolean,
) {
    val current = chapterLabel(finished)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (showEnding) {
            val (title, sub) = when (ending) {
                MugiChapterEndState.Ending.NEXT, MugiChapterEndState.Ending.UNKNOWN -> current to "Complete"
                MugiChapterEndState.Ending.CAUGHT_UP -> "You're all caught up" to "$current complete"
                MugiChapterEndState.Ending.STORY_COMPLETE -> "Story complete" to "The End"
            }
            Text(
                title, color = ink.text, fontSize = 30.sp, lineHeight = 36.sp, fontFamily = EndSerif,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp).semantics { this.heading() },
            )
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(36.dp).height(1.dp).background(ink.accent.copy(alpha = 0.55f)))
                Text(
                    sub, color = ink.text.copy(alpha = 0.92f), fontSize = 18.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontFamily = EndSerif, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp).weight(1f, fill = false),
                )
                Box(Modifier.width(36.dp).height(1.dp).background(ink.accent.copy(alpha = 0.55f)))
            }
        }
        if (manga != null) {
            EndBookRow(manga, finished, ink)
        }
        if (showEnding) {
            StarDivider(ink, Modifier.padding(top = 18.dp, bottom = 10.dp))
            EndStatus(ending, next, gap, onContinue, direction, ink)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StarDivider(ink: EndInk, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, ink.accent.copy(alpha = 0.55f)))))
        androidx.compose.foundation.Canvas(Modifier.padding(horizontal = 10.dp).size(18.dp)) {
            // four-point star, thin and quiet
            val c = center; val r = size.minDimension / 2; val k = r * 0.18f
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(c.x, c.y - r); lineTo(c.x + k, c.y - k); lineTo(c.x + r, c.y); lineTo(c.x + k, c.y + k)
                lineTo(c.x, c.y + r); lineTo(c.x - k, c.y + k); lineTo(c.x - r, c.y); lineTo(c.x - k, c.y - k); close()
            }
            drawPath(p, ink.text.copy(alpha = 0.9f))
        }
        Box(Modifier.weight(1f).height(1.dp).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(ink.accent.copy(alpha = 0.55f), Color.Transparent))))
    }
}

@Composable
private fun EndStatus(
    ending: MugiChapterEndState.Ending,
    next: Chapter?,
    gap: Int,
    onContinue: (() -> Unit)?,
    direction: MugiChapterEndState.Direction,
    ink: EndInk,
) {
    when (ending) {
        MugiChapterEndState.Ending.NEXT -> {
            val label = "Next · ${next?.let(::chapterLabel).orEmpty()}"
            val arrow = MugiChapterEndState.arrow(direction)
            // optional, non-blocking: the same "next chapter" the reader's own swipe/tap zones go to
            Column(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (onContinue != null) Modifier.clickable(onClickLabel = "Continue to the next chapter", role = Role.Button) { markTap(); onContinue() } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (arrow == MugiChapterEndState.Arrow.LEFT_BEFORE) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = ink.accent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(label, color = ink.text, fontSize = 20.sp, fontFamily = EndSerif, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
                    if (arrow != MugiChapterEndState.Arrow.LEFT_BEFORE) {
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            if (arrow == MugiChapterEndState.Arrow.RIGHT_AFTER) Icons.AutoMirrored.Filled.ArrowForward else Icons.Filled.ArrowDownward,
                            contentDescription = null, tint = ink.accent, modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    MugiChapterEndState.cueText(direction), color = ink.muted, fontSize = 14.sp,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontFamily = EndSerif, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (gap > 0) {
                Text(
                    if (gap == 1) "1 chapter is missing" else "$gap chapters are missing",
                    color = ink.warn, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        MugiChapterEndState.Ending.CAUGHT_UP -> StatusLine(ink) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(ink.accent))
            Spacer(Modifier.width(14.dp))
            Text("Waiting for the next chapter", color = ink.text, fontSize = 18.sp, fontFamily = EndSerif)
        }
        MugiChapterEndState.Ending.STORY_COMPLETE -> StatusLine(ink) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = ink.saved, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Journey completed", color = ink.text, fontSize = 18.sp, fontFamily = EndSerif)
        }
        MugiChapterEndState.Ending.UNKNOWN -> StatusLine(ink) {
            Text("No next chapter available", color = ink.muted, fontSize = 17.sp, fontFamily = EndSerif, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun StatusLine(ink: EndInk, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// ---------------------------------------------------------------------------------------- book + library row

internal sealed interface RowUi {
    data object None : RowUi
    data class Offer(val auto: Category?, val folders: List<Category>) : RowUi
    data class Saved(val folderIds: List<Long>, val folders: List<Category>) : RowUi
    /** "Not now" tapped: the row keeps its height (no jump) and says how to add it later. */
    data object Declined : RowUi
}

/**
 * The chapter ending's decisions and library actions, shared by the Compose panel (comic readers, TextView novels)
 * and the WebView novel reader's HTML panel, so both behave the same. Local reads only; saves go through the shared
 * [eu.kanade.presentation.library.components.MugiAddToLibrary].
 */
internal object MugiChapterEndActions {
    fun profile(ctx: Context): String = runCatching { eu.kanade.tachiyomi.mugi.MugiProfileStore.activeId(ctx) }.getOrDefault("")

    fun sameProfile(ctx: Context, startedIn: String) = MugiChapterEndState.stillSameProfile(startedIn, profile(ctx))

    /** The existing prompt rules (no network): Mugi host, prompts on, not dismissed, not private, not in a private view. */
    fun promptAllowedNow(mangaId: Long): Boolean = runCatching {
        eu.kanade.tachiyomi.EmbeddedHost.isMugi && MugiChapterEndPrompt.enabled && !MugiChapterEndPrompt.dismissed(mangaId) &&
            !eu.kanade.tachiyomi.vault.Vault.isPrivate(mangaId) && !eu.kanade.tachiyomi.vault.Vault.currentView().secret &&
            !eu.kanade.tachiyomi.vault.Vault.readLocked()
    }.getOrDefault(false)

    /** First guess from memory/prefs only, so the row's space is right on the first frame. */
    fun initialRow(manga: Manga, finished: Chapter, profile: String): RowUi {
        val here = MugiChapterEndState.promptSave(profile, manga.id)
        // numbered chapters are known now; an unnumbered one waits for its place in the book ([resolveRow])
        val fromTwo = MugiChapterEndState.fromSecondChapter(finished.chapterNumber, null)
        return when (MugiChapterEndState.row(manga.favorite || here != null, here != null, fromTwo && promptAllowedNow(manga.id))) {
            MugiChapterEndState.Row.SAVED_HERE -> RowUi.Saved(here!!.categoryIds, emptyList())
            MugiChapterEndState.Row.OFFER -> RowUi.Offer(null, emptyList())
            MugiChapterEndState.Row.NONE -> RowUi.None
        }
    }

    /** Confirmed from the database (fresh favourite, incognito, place in the book, folders, the sorter's answer). */
    suspend fun resolveRow(manga: Manga, finished: Chapter, profile: String): Pair<Boolean, RowUi>? = withContext(Dispatchers.IO) {
        runCatching {
            val fresh = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(manga.id) ?: return@runCatching null
            val here = MugiChapterEndState.promptSave(profile, manga.id)
            val incognito = Injekt.get<eu.kanade.domain.source.interactor.GetIncognitoState>().await(manga.source)
            val position = if (finished.chapterNumber >= 0) {
                null
            } else {
                // place in the book from the start (source order 0 = newest, as the source lists them)
                Injekt.get<tachiyomi.domain.chapter.interactor.GetChaptersByMangaId>().await(manga.id)
                    .sortedByDescending { it.sourceOrder }.indexOfFirst { it.id == finished.id }.takeIf { it >= 0 }
            }
            val eligible = !incognito && MugiChapterEndState.fromSecondChapter(finished.chapterNumber, position) &&
                promptAllowedNow(manga.id)
            when (MugiChapterEndState.row(fresh.favorite, here != null, eligible)) {
                MugiChapterEndState.Row.NONE -> fresh.favorite to RowUi.None
                MugiChapterEndState.Row.SAVED_HERE -> {
                    val folders = eu.kanade.presentation.library.components.MugiAddToLibrary.folders(manga.id)
                    true to RowUi.Saved(here!!.categoryIds, folders)
                }
                MugiChapterEndState.Row.OFFER -> {
                    val folders = eu.kanade.presentation.library.components.MugiAddToLibrary.folders(manga.id)
                    false to RowUi.Offer(eu.kanade.presentation.library.components.MugiAddToLibrary.lookedUp(manga.id, folders, waitMs = 4_000), folders)
                }
            }
        }.getOrNull()
    }

    /** The ending, from local facts only (never depends on save state). */
    suspend fun ending(ctx: Context, manga: Manga?, finished: Chapter, hasNext: Boolean): MugiChapterEndState.Ending = when {
        hasNext -> MugiChapterEndState.Ending.NEXT
        manga == null -> MugiChapterEndState.Ending.UNKNOWN
        else -> MugiChapterEndState.decide(endingFacts(ctx, manga, finished, hasNext = false))
    }

    /** Shared save (duplicate taps ignored, Secret rules, sorter metadata, enhanced trackers); remembered for Undo. */
    suspend fun save(manga: Manga, ids: List<Long>, profile: String): Boolean {
        val ok = eu.kanade.presentation.library.components.MugiAddToLibrary.save(manga.id, ids)
        if (ok) MugiChapterEndState.recordSave(MugiChapterEndState.PromptSave(profile, manga.id, ids))
        return ok
    }

    /** Undo only the save this prompt made, in this profile; progress, downloads and trackers stay as they are. */
    suspend fun undo(ctx: Context, manga: Manga, profile: String): Boolean {
        val done = withContext(Dispatchers.IO) {
            runCatching {
                val fresh = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(manga.id) ?: return@runCatching false
                val mine = MugiChapterEndState.promptSave(profile, manga.id)
                if (!MugiChapterEndState.mayUndo(mine, profile(ctx), manga.id, fresh.favorite)) return@runCatching false
                if (!Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>().awaitUpdateFavorite(manga.id, false)) return@runCatching false
                Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(manga.id, emptyList())
                true
            }.getOrDefault(false)
        }
        if (done) {
            MugiChapterEndState.forget(profile, manga.id)
            eu.kanade.presentation.library.components.MugiAddToLibrary.version.value += 1
        }
        return done
    }

    suspend fun move(manga: Manga, to: Category, profile: String) {
        eu.kanade.presentation.library.components.MugiAddToLibrary.move(manga.id, listOf(to.id))
        MugiChapterEndState.updateFolders(profile, manga.id, listOf(to.id))
    }

    suspend fun autoTarget(manga: Manga, folders: List<Category>): Category? =
        eu.kanade.presentation.library.components.MugiAddToLibrary.lookedUp(manga.id, folders)
}

@Composable
private fun EndBookRow(manga: Manga, finished: Chapter, ink: EndInk) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = remember { MugiChapterEndActions.profile(ctx) }

    var row by remember(manga.id, finished.id, profile) { mutableStateOf(MugiChapterEndActions.initialRow(manga, finished, profile)) }
    var inLibrary by remember(manga.id) { mutableStateOf(manga.favorite) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<((Category) -> Unit)?>(null) }

    LaunchedEffect(manga.id, finished.id, profile) {
        val resolved = MugiChapterEndActions.resolveRow(manga, finished, profile)
        if (resolved != null && MugiChapterEndActions.sameProfile(ctx, profile)) {
            inLibrary = resolved.first
            if (row !is RowUi.Declined) row = resolved.second
        }
    }

    fun save(ids: List<Long>, folders: List<Category>) {
        if (busy || !MugiChapterEndActions.sameProfile(ctx, profile)) return
        busy = true; error = null
        scope.launch {
            val ok = MugiChapterEndActions.save(manga, ids, profile)
            busy = false
            if (!MugiChapterEndActions.sameProfile(ctx, profile)) return@launch
            if (ok) {
                inLibrary = true
                row = RowUi.Saved(ids, folders)
            } else {
                error = "Couldn't add it. Try again." // stays unsaved; the offer stays
            }
        }
    }

    fun undo() {
        if (busy) return
        busy = true
        scope.launch {
            val done = MugiChapterEndActions.undo(ctx, manga, profile)
            busy = false
            if (!MugiChapterEndActions.sameProfile(ctx, profile)) return@launch
            if (done) {
                inLibrary = false
                val folders = (row as? RowUi.Saved)?.folders.orEmpty()
                row = RowUi.Offer(MugiChapterEndActions.autoTarget(manga, folders), folders)
            } else {
                error = "Couldn't undo. It's still in your library."
            }
        }
    }

    fun move(to: Category) {
        if (busy) return
        busy = true
        scope.launch {
            MugiChapterEndActions.move(manga, to, profile)
            busy = false
            if (!MugiChapterEndActions.sameProfile(ctx, profile)) return@launch
            (row as? RowUi.Saved)?.let { row = it.copy(folderIds = listOf(to.id)) }
        }
    }

    // ---- cover + title
    Row(
        Modifier.padding(top = 18.dp).fillMaxWidth().widthIn(max = 420.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        eu.kanade.presentation.manga.components.MangaCover.Book(
            data = manga, // the app's cover cache (same model as the library)
            modifier = Modifier.width(72.dp),
            shape = RoundedCornerShape(6.dp),
        )
        Spacer(Modifier.width(16.dp))
        Box(Modifier.width(1.dp).height(84.dp).background(ink.muted.copy(alpha = 0.35f)))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                manga.title, color = ink.text, fontSize = 21.sp, lineHeight = 26.sp, fontFamily = EndSerif,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            // one line, always the same height: kind / auto-sort, "In your library", or an error
            val r = row
            Box(Modifier.padding(top = 6.dp).heightIn(min = 22.dp), contentAlignment = Alignment.CenterStart) {
                androidx.compose.animation.Crossfade(
                    targetState = Triple(error, inLibrary, (r as? RowUi.Offer)?.auto?.visualName(ctx)),
                    animationSpec = androidx.compose.animation.core.tween(250),
                    label = "endMeta",
                ) { (err, saved, auto) ->
                    when {
                        err != null -> Text(err, color = ink.error, fontSize = 14.sp)
                        saved -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.FilledCheckCircle, contentDescription = null, tint = ink.saved, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("In your library", color = ink.saved, fontSize = 15.sp, fontFamily = EndSerif)
                        }
                        auto != null -> Text("$auto · Auto-sort", color = ink.muted, fontSize = 14.sp, fontFamily = EndSerif, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        else -> Text(if (manga.isNovel) "Novel" else "Comic", color = ink.muted, fontSize = 14.sp, fontFamily = EndSerif)
                    }
                }
            }
        }
    }

    // ---- the two buttons: same geometry before and after saving; nothing floats
    if (row !is RowUi.None) {
        Box(Modifier.padding(top = 16.dp).fillMaxWidth().widthIn(max = 420.dp)) {
            androidx.compose.animation.Crossfade(row, animationSpec = androidx.compose.animation.core.tween(250), label = "endRow") { s ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (s) {
                        is RowUi.Offer -> {
                            val auto = s.auto
                            val label = when {
                                busy -> "Adding…"
                                auto != null || s.folders.isEmpty() -> "Add to library"
                                else -> "Choose folder"
                            }
                            EndButton(
                                label, ink, primary = true, enabled = !busy,
                                leading = if (auto != null || s.folders.isEmpty()) Icons.Filled.Add else Icons.Outlined.Folder,
                                a11y = when {
                                    auto != null -> "Add ${manga.title} to your library, folder ${auto.visualName(ctx)}"
                                    s.folders.isEmpty() -> "Add ${manga.title} to your library"
                                    else -> "Choose a folder and add ${manga.title} to your library"
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                when {
                                    auto != null -> save(listOf(auto.id), s.folders)
                                    s.folders.isEmpty() -> save(emptyList(), s.folders)
                                    else -> picking = { picked -> save(listOf(picked.id), s.folders) }
                                }
                            }
                            EndButton("Not now", ink, primary = false, enabled = !busy, a11y = "Not now, don't suggest this book again", modifier = Modifier.weight(1f)) {
                                MugiChapterEndPrompt.dismiss(manga.id)
                                row = RowUi.Declined
                            }
                        }
                        is RowUi.Saved -> {
                            val folder = s.folders.firstOrNull { it.id == s.folderIds.firstOrNull() }?.visualName(ctx) ?: "Library"
                            EndButton(
                                folder, ink, primary = true, enabled = !busy && s.folders.isNotEmpty(), trailing = Icons.Filled.KeyboardArrowDown,
                                a11y = "Folder: $folder. Change folder", modifier = Modifier.weight(1f),
                            ) { picking = { picked -> move(picked) } }
                            EndButton("Undo", ink, primary = false, enabled = !busy, a11y = "Undo, remove ${manga.title} from your library", modifier = Modifier.weight(1f)) { undo() }
                        }
                        RowUi.Declined -> Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                            Text("You can add it any time from the book page.", color = ink.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
                        }
                        RowUi.None -> Unit
                    }
                }
            }
        }
    }

    picking?.let { onPicked ->
        val folders = when (val s = row) {
            is RowUi.Offer -> s.folders
            is RowUi.Saved -> s.folders
            else -> emptyList()
        }
        FolderPicker(
            folders, onDismiss = { picking = null },
            action = if (row is RowUi.Saved) "Move" else "Add",
        ) { picked -> picking = null; onPicked(picked) }
    }
}

/** Thin outlined button, 48 dp tall; primary has the brighter edge, secondary the quieter one. */
@Composable
private fun EndButton(
    text: String,
    ink: EndInk,
    primary: Boolean,
    enabled: Boolean,
    a11y: String,
    modifier: Modifier = Modifier,
    leading: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailing: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .border(1.dp, ink.accent.copy(alpha = if (primary) 0.85f else 0.38f), shape)
            .clickable(enabled = enabled, role = Role.Button) { markTap(); onClick() }
            .semantics { contentDescription = a11y }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (enabled) ink.text else ink.muted
        // one line on a 360–411 dp phone at normal font size; two lines allowed at large sizes (never clipped)
        leading?.let { Icon(it, contentDescription = null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = color, fontSize = 16.sp, fontFamily = EndSerif, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
        trailing?.let { Spacer(Modifier.width(6.dp)); Icon(it, contentDescription = null, tint = color, modifier = Modifier.size(20.dp)) }
    }
}


/** The library folders (your own ones included); Add stays off until one is chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolderPicker(
    folders: List<Category>,
    onDismiss: () -> Unit,
    title: String = "Choose folder",
    action: String = "Add",
    onPick: (Category) -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val voyage = MugiBook.voyage
    var chosen by remember { mutableStateOf<Category?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (voyage) MugiBook.Walnut else MugiBook.Sheet,
        contentColor = MugiBook.Text,
        modifier = if (voyage) Modifier.border(1.5.dp, MugiBook.Brass, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) else Modifier,
    ) {
        Column(Modifier.fillMaxWidth().mugiWalnut().padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = MugiBook.Text, fontSize = if (voyage) 24.sp else 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading, modifier = Modifier.weight(1f))
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Close", onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = MugiBook.Text)
                }
            }
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                folders.forEach { c ->
                    val on = chosen?.id == c.id
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (on) MugiBook.Amber.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { chosen = c }.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Folder, contentDescription = null, tint = if (on) MugiBook.Amber else MugiBook.Text, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(c.visualName(ctx), color = MugiBook.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Outlined.CheckCircle, contentDescription = "Selected", tint = MugiBook.Amber, modifier = Modifier.size(20.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(MugiBook.Border))
                }
            }
            val pick = chosen
            Box(
                Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape)
                    .background(if (pick != null) MugiBook.Amber else MugiBook.Border)
                    .clickable(enabled = pick != null) { pick?.let(onPick) },
                contentAlignment = Alignment.Center,
            ) {
                Text(action, color = if (pick != null) MugiBook.OnAmber else MugiBook.Muted, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Voyage: the rope over the top-right corner of the chapter-end panel (decoration only). */
@Composable
fun MugiRopeCorner(modifier: Modifier = Modifier) {
    if (!MugiBook.voyage) return
    Image(
        painterResource(R.drawable.mugi_rope_corner),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(width = 72.dp, height = 66.dp),
    )
}


/** The cover/title + library row alone (the novel reader between chapters when infinite scroll goes on). */
@Composable
fun MugiAddToLibraryPrompt(manga: Manga, finished: Chapter, lightSurface: Boolean = false) {
    MugiChapterEnd(manga, finished, next = null, gap = 0, onContinue = null, lightSurface = lightSurface, showEnding = false)
}
