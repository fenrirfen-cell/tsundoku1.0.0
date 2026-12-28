package eu.kanade.presentation.reader.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt

/** Pure (unit-tested): the page (from 1) under a finger [at] this share of the bar. */
internal fun pageAt(at: Float, total: Int): Int = (at.coerceIn(0f, 1f) * total).toInt().plus(1).coerceIn(1, total.coerceAtLeast(1))

/** How much smaller to load a page so it's about [want] px wide (a power of two). */
internal fun shrink(width: Int, want: Int): Int {
    var by = 1
    while (width / (by * 2) >= want) by *= 2
    return by
}

/**
 * The page bar on the side (owner-approved mockup, Dec 27): it fills as you read. With [preview] the page you'd land on
 * shows beside it and you go there when you let go; without it the pages move along, like the bar at the bottom.
 */
@Composable
fun MugiPageBar(
    currentPage: Int,
    totalPages: Int,
    onLeft: Boolean,
    body: Color,
    preview: Boolean,
    pageOf: (Int) -> ReaderPage?,
    onNextChapter: () -> Unit,
    enabledNext: Boolean,
    onPreviousChapter: () -> Unit,
    enabledPrevious: Boolean,
    onPageIndexChange: (Int) -> Unit,
    onPageIndexChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current
    var sliding by remember { mutableStateOf<Int?>(null) }
    val shown = sliding ?: currentPage
    LaunchedEffect(sliding) { if (sliding != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    val go by rememberUpdatedState(onPageIndexChange)
    val done by rememberUpdatedState(onPageIndexChangeFinished)
    val rim = Color.White.copy(alpha = 0.24f)

    Column(modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChapterButton(Icons.Outlined.SkipPrevious, stringResource(MR.strings.action_previous_chapter), enabledPrevious, body, rim, onPreviousChapter)
        if (totalPages > 1) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val tall = maxHeight
                val label = "Page $shown of $totalPages"
                Box(
                    Modifier.width(48.dp).fillMaxHeight().clip(CircleShape).background(body)
                        .border(if (sliding != null) 2.dp else 1.dp, if (sliding != null) accent else rim, CircleShape)
                        .semantics {
                            contentDescription = label
                            progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), 1f..totalPages.toFloat(), totalPages - 2)
                            setProgress {
                                go(it.roundToInt().coerceIn(1, totalPages) - 1)
                                done()
                                true
                            }
                        }
                        .pointerInput(totalPages, preview) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                fun slide(y: Float) {
                                    val page = pageAt(y / size.height, totalPages)
                                    if (page == sliding) return
                                    sliding = page
                                    if (!preview) go(page - 1)
                                }
                                var kept = false
                                try {
                                    slide(down.position.y)
                                    // false when something else took the finger: stay where you were
                                    kept = verticalDrag(down.id) {
                                        it.consume()
                                        slide(it.position.y)
                                    }
                                } finally {
                                    val page = sliding
                                    if (preview && kept && page != null) go(page - 1)
                                    done()
                                    sliding = null
                                }
                            }
                        },
                ) {
                    val fill = (tall * (shown.toFloat() / totalPages)).coerceAtLeast(34.dp)
                    Box(Modifier.fillMaxWidth().height(fill).background(accent), contentAlignment = Alignment.BottomCenter) {
                        Text(
                            "$shown",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 7.dp),
                        )
                    }
                }
                val page = sliding
                if (preview && page != null) {
                    val card = 190.dp
                    val y = (tall * (page.toFloat() / totalPages) - card / 2).coerceIn(0.dp, (tall - card).coerceAtLeast(0.dp))
                    PagePreview(
                        page,
                        pageOf(page - 1),
                        body.copy(alpha = 1f),
                        accent,
                        // drawn beside the bar, over the page
                        Modifier.offset(x = if (onLeft) 60.dp else (-136).dp, y = y)
                            .wrapContentSize(Alignment.TopStart, unbounded = true),
                    )
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        ChapterButton(Icons.Outlined.SkipNext, stringResource(MR.strings.action_next_chapter), enabledNext, body, rim, onNextChapter)
    }
}

@Composable
private fun ChapterButton(icon: ImageVector, label: String, enabled: Boolean, body: Color, rim: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(body).border(1.dp, rim, CircleShape).clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.rotate(90f))
    }
}

/** The page's picture when it's already loaded or downloaded; just its number when it isn't. */
@Composable
private fun PagePreview(number: Int, page: ReaderPage?, body: Color, accent: Color, modifier: Modifier) {
    val picture by produceState<Bitmap?>(null, page) {
        value = null
        val stream = page?.stream ?: return@produceState
        // only for a page you stop on, not every one you pass
        delay(60)
        value = withContext(Dispatchers.IO) {
            runCatching {
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                stream().use { BitmapFactory.decodeStream(it, null, size) }
                // a webtoon strip can be very long: judged by its longer side too
                val by = maxOf(shrink(size.outWidth, 200), shrink(size.outHeight, 900))
                stream().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = by }) }
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.width(124.dp).clip(shape).background(body).border(1.dp, accent, shape).padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        picture?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxWidth().height(146.dp).clip(RoundedCornerShape(10.dp)),
            )
        }
        Text("Page $number", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
    }
}
