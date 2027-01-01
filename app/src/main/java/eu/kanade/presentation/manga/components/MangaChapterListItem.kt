package eu.kanade.presentation.manga.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileDownloadOff
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.data.download.model.Download
import me.saket.swipe.SwipeableActionsBox
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.material.DISABLED_ALPHA
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.selectedBackground

@Composable
fun MangaChapterListItem(
    title: String,
    date: String?,
    readProgress: String?,
    scanlator: String?,
    read: Boolean,
    bookmark: Boolean,
    hasTranslation: Boolean,
    selected: Boolean,
    downloadIndicatorEnabled: Boolean,
    downloadStateProvider: () -> Download.State,
    downloadProgressProvider: () -> Int,
    chapterSwipeStartAction: LibraryPreferences.ChapterSwipeAction,
    chapterSwipeEndAction: LibraryPreferences.ChapterSwipeAction,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    onDownloadClick: ((ChapterDownloadAction) -> Unit)?,
    onChapterSwipe: (LibraryPreferences.ChapterSwipeAction) -> Unit,
    modifier: Modifier = Modifier,
    /** MugiVerse: the backup source this chapter comes from (shown as a small gray tag). */
    backupSource: String? = null,
    /** MugiVerse Modern: the saved chapter Continue opens (cyan glass row with "Resume"). */
    resume: Boolean = false,
    /** MugiVerse: how many other versions this chapter has in the same source; tap to pick one. */
    versions: Int = 0,
    onVersionsClick: (() -> Unit)? = null,
) {
    val start = getSwipeAction(
        action = chapterSwipeStartAction,
        read = read,
        bookmark = bookmark,
        downloadState = downloadStateProvider(),
        background = MaterialTheme.colorScheme.primaryContainer,
        onSwipe = { onChapterSwipe(chapterSwipeStartAction) },
    )
    val end = getSwipeAction(
        action = chapterSwipeEndAction,
        read = read,
        bookmark = bookmark,
        downloadState = downloadStateProvider(),
        background = MaterialTheme.colorScheme.primaryContainer,
        onSwipe = { onChapterSwipe(chapterSwipeEndAction) },
    )

    // MugiVerse Modern: roomier rows, amber unread dot, thin divider under each chapter
    val modern = eu.kanade.presentation.manga.MugiBook.on
    // the glass book page: rows of one glass card; the chapter you're in has a red outline and says where you are
    val glass = eu.kanade.presentation.manga.MugiBook.glass
    val g = eu.kanade.presentation.components.MugiGlass
    SwipeableActionsBox(
        modifier = Modifier.clipToBounds(),
        startActions = listOfNotNull(start),
        endActions = listOfNotNull(end),
        swipeThreshold = swipeActionThreshold,
        backgroundUntilSwipeThreshold = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = modifier
                .selectedBackground(selected)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .then(
                    if (glass && resume) {
                        val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                        Modifier.padding(horizontal = 6.dp, vertical = 3.dp).clip(shape).background(g.progress.copy(alpha = 0.26f), shape).border(1.25.dp, g.progress, shape)
                    } else if (glass) {
                        Modifier.drawBehind {
                            val y = size.height - 0.5.dp.toPx()
                            drawLine(g.line, androidx.compose.ui.geometry.Offset(15.dp.toPx(), y), androidx.compose.ui.geometry.Offset(size.width - 15.dp.toPx(), y), strokeWidth = 1.dp.toPx())
                        }
                    } else if (resume && eu.kanade.presentation.manga.MugiBook.modern) {
                        // owner (39050 / 39067): the resume chapter wears the reading island's glass (red in the Secret Library)
                        val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            .then(eu.kanade.presentation.components.mugiIslandGlass(shape, eu.kanade.presentation.manga.MugiBook.secret.value))
                    } else if (modern && resume) {
                        // book page handoff p.1: the resume chapter is a cyan-rimmed glass card
                        val accent = eu.kanade.presentation.manga.MugiBook.Amber
                        val shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                        // r736 handoff p.4: a clear Resume marker — brighter glass, firmer rim
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clip(shape)
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.10f))),
                                shape,
                            )
                            .border(1.5.dp, accent.copy(alpha = 0.85f), shape)
                    } else if (modern) {
                        Modifier.drawBehind {
                            drawLine(
                                eu.kanade.presentation.manga.MugiBook.Border.copy(alpha = if (eu.kanade.presentation.manga.MugiBook.voyage) 0.35f else 1f),
                                androidx.compose.ui.geometry.Offset(16.dp.toPx(), size.height - 0.5.dp.toPx()),
                                androidx.compose.ui.geometry.Offset(size.width - 16.dp.toPx(), size.height - 0.5.dp.toPx()),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .padding(start = if (glass) (if (resume) 9.dp else 15.dp) else if (modern && resume) 12.dp else if (modern) 20.dp else 16.dp, top = if (modern) 14.dp else 12.dp, end = if (modern) 12.dp else 8.dp, bottom = if (modern) 14.dp else 12.dp),
            verticalAlignment = if (modern) Alignment.CenterVertically else Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    var textHeight by remember { mutableIntStateOf(0) }
                    if (!read && !glass) {
                        Icon(
                            imageVector = Icons.Filled.Circle,
                            contentDescription = stringResource(MR.strings.unread),
                            modifier = Modifier
                                .height(8.dp)
                                .padding(end = 4.dp),
                            tint = if (modern) eu.kanade.presentation.manga.MugiBook.Amber else MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (bookmark) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = stringResource(MR.strings.action_filter_bookmarked),
                            modifier = Modifier
                                .sizeIn(maxHeight = with(LocalDensity.current) { textHeight.toDp() - 2.dp }),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (hasTranslation) {
                        Icon(
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = stringResource(TDMR.strings.action_translate),
                            modifier = Modifier
                                .sizeIn(maxHeight = with(LocalDensity.current) { textHeight.toDp() - 2.dp }),
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.let { if (glass) it.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) else it },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { textHeight = it.size.height },
                        color = LocalContentColor.current.copy(alpha = if (read) (if (glass) 0.62f else if (modern) 0.8f else DISABLED_ALPHA) else 1f),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (backupSource != null) {
                        Text(
                            text = backupSource,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .background(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                                    androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }

                Row {
                    val subtitleStyle = MaterialTheme.typography.bodySmall
                        .merge(
                            color = LocalContentColor.current
                                .copy(alpha = if (read) DISABLED_ALPHA else SECONDARY_ALPHA),
                        )
                    ProvideTextStyle(value = subtitleStyle) {
                        if (modern && resume && !glass) {
                            Text(
                                text = "▶ Resume",
                                maxLines = 1,
                                color = eu.kanade.presentation.manga.MugiBook.Amber,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            )
                            if (date != null || readProgress != null || scanlator != null) DotSeparatorText()
                        }
                        if (date != null) {
                            Text(
                                text = date,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if ((readProgress != null && !(glass && resume)) || scanlator != null) DotSeparatorText()
                        }
                        if (readProgress != null && !(glass && resume)) {
                            Text(
                                text = readProgress,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = LocalContentColor.current.copy(alpha = DISABLED_ALPHA),
                            )
                            if (scanlator != null) DotSeparatorText()
                        }
                        if (scanlator != null) {
                            Text(
                                text = scanlator,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        if (versions > 0) {
                            DotSeparatorText()
                            Text(
                                text = "${versions + 1} versions",
                                maxLines = 1,
                                color = eu.kanade.presentation.manga.MugiBook.Amber,
                                modifier = Modifier
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                    .then(if (onVersionsClick != null) Modifier.clickable(onClickLabel = "Other versions", onClick = onVersionsClick) else Modifier)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            if (glass && resume) Text(
                listOfNotNull("You are here", readProgress?.replaceFirstChar { it.lowercase() }).joinToString(" · "), color = g.ink, maxLines = 1,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), modifier = Modifier.padding(start = 8.dp),
            )
            if (modern && read) {
                // book page handoff p.1: completed chapters get a cyan check beside the download button
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Read",
                    tint = if (glass) g.soft else eu.kanade.presentation.manga.MugiBook.Amber,
                    modifier = Modifier.padding(start = 6.dp).size(18.dp),
                )
            }
            // read and not on the phone: the check says enough; holding the chapter still has Download
            if (!(glass && read && downloadStateProvider() == Download.State.NOT_DOWNLOADED)) ChapterDownloadIndicator(
                enabled = downloadIndicatorEnabled,
                modifier = Modifier.padding(start = 4.dp),
                downloadStateProvider = downloadStateProvider,
                downloadProgressProvider = downloadProgressProvider,
                onClick = { onDownloadClick?.invoke(it) },
            )
        }
    }
}

private fun getSwipeAction(
    action: LibraryPreferences.ChapterSwipeAction,
    read: Boolean,
    bookmark: Boolean,
    downloadState: Download.State,
    background: Color,
    onSwipe: () -> Unit,
): me.saket.swipe.SwipeAction? {
    return when (action) {
        LibraryPreferences.ChapterSwipeAction.ToggleRead -> swipeAction(
            icon = if (!read) Icons.Outlined.Done else Icons.Outlined.RemoveDone,
            background = background,
            isUndo = read,
            onSwipe = onSwipe,
        )
        LibraryPreferences.ChapterSwipeAction.ToggleBookmark -> swipeAction(
            icon = if (!bookmark) Icons.Outlined.BookmarkAdd else Icons.Outlined.BookmarkRemove,
            background = background,
            isUndo = bookmark,
            onSwipe = onSwipe,
        )
        LibraryPreferences.ChapterSwipeAction.Download -> swipeAction(
            icon = when (downloadState) {
                Download.State.NOT_DOWNLOADED, Download.State.ERROR -> Icons.Outlined.Download
                Download.State.QUEUE, Download.State.DOWNLOADING -> Icons.Outlined.FileDownloadOff
                Download.State.DOWNLOADED -> Icons.Outlined.Delete
            },
            background = background,
            onSwipe = onSwipe,
        )
        LibraryPreferences.ChapterSwipeAction.Disabled -> null
    }
}

private fun swipeAction(
    onSwipe: () -> Unit,
    icon: ImageVector,
    background: Color,
    isUndo: Boolean = false,
): me.saket.swipe.SwipeAction {
    return me.saket.swipe.SwipeAction(
        icon = {
            Icon(
                modifier = Modifier.padding(16.dp),
                imageVector = icon,
                tint = contentColorFor(background),
                contentDescription = null,
            )
        },
        background = background,
        onSwipe = onSwipe,
        isUndo = isUndo,
    )
}

private val swipeActionThreshold = 56.dp
