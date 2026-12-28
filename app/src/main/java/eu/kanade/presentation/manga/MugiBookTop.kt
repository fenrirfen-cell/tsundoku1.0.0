package eu.kanade.presentation.manga

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.mugiMain
import eu.kanade.presentation.components.mugiPick
import eu.kanade.presentation.library.components.MugiBookLibraryButton
import eu.kanade.presentation.library.components.mugiTypeBadge
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.system.copyToClipboard
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** Words on a picture stay readable on a bright one. */
private val OnPicture = TextStyle(shadow = Shadow(Color(0xB3000000), Offset(0f, 2f), 10f))

/**
 * Modern book page, top (owner-approved Dec 27): the cover as one big picture that fades into the page, the name on
 * it, how far you are, and one row with everything you do most: read, save (hold: save privately, shelves), page
 * bookmarks and reading options. A small cover, or a wide screen, shows the whole cover on a soft copy of itself.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiBookTop(
    manga: Manga,
    lang: String,
    read: Int,
    total: Int,
    topPadding: Dp,
    continueLabel: String?,
    onContinue: () -> Unit,
    onBookmarks: () -> Unit,
    onOptions: () -> Unit,
    onCover: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    var small by remember(manga.id, manga.coverLastModified) { mutableStateOf(false) }
    val whole = small || config.screenWidthDp > 600
    val picture = topPadding + (config.screenHeightDp.dp * 0.34f).coerceIn(190.dp, 330.dp)
    val title = manga.title.ifBlank { stringResource(MR.strings.unknown_title) }
    Box(Modifier.fillMaxWidth()) {
        // the picture melts into whatever is behind the page, so there is never an edge
        Box(
            Modifier.fillMaxWidth().height(picture + 90.dp)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color(0x99000000), 0.3f to Color(0x26000000), 0.5f to Color(0x33000000), 1f to Color(0xB3000000)))
                    drawRect(Brush.verticalGradient(0f to Color.Black, 0.45f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                }
                .clickable(onClickLabel = "See the whole cover", onClick = onCover),
        ) {
            AsyncImage(
                model = manga.asMangaCover(), contentDescription = stringResource(MR.strings.manga_cover),
                contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                onSuccess = { small = it.painter.intrinsicSize.width < 340f },
                modifier = Modifier.fillMaxSize().then(if (whole) Modifier.blur(24.dp) else Modifier),
            )
            if (whole) {
                AsyncImage(
                    model = manga.asMangaCover(), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = topPadding + 6.dp)
                        .height((picture - topPadding) * 0.62f).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)),
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = picture - 76.dp, start = 16.dp, end = 16.dp, bottom = 8.dp)) {
            val status = when (manga.status) {
                SManga.ONGOING.toLong() -> stringResource(MR.strings.ongoing)
                SManga.COMPLETED.toLong() -> stringResource(MR.strings.completed)
                SManga.LICENSED.toLong() -> stringResource(MR.strings.licensed)
                SManga.PUBLISHING_FINISHED.toLong() -> stringResource(MR.strings.publishing_finished)
                SManga.CANCELLED.toLong() -> stringResource(MR.strings.cancelled)
                SManga.ON_HIATUS.toLong() -> stringResource(MR.strings.on_hiatus)
                else -> null
            }
            val language = remember(lang) {
                runCatching { java.util.Locale.forLanguageTag(lang).displayLanguage }.getOrNull()?.takeIf { it.isNotBlank() && lang.lowercase() !in setOf("all", "other") }
            }
            Text(
                listOfNotNull(mugiTypeBadge(manga).first.replace('_', ' '), status, language).joinToString(" · ").uppercase(),
                color = Color(0xFFD6D7DB), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = OnPicture,
            )
            Text(
                title, color = Color.White, fontSize = if (title.length > 28) 24.sp else 30.sp, lineHeight = if (title.length > 28) 29.sp else 35.sp,
                fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis, style = OnPicture,
                modifier = Modifier.padding(top = 3.dp).semantics { heading() }.combinedClickable(
                    onClickLabel = "Search for this title", onLongClickLabel = "Copy",
                    onLongClick = { if (manga.title.isNotBlank()) context.copyToClipboard(manga.title, manga.title) },
                    onClick = { if (manga.title.isNotBlank()) doSearch(manga.title, true) },
                ),
            )
            // the writer, and the artist when it's someone else
            val people = listOfNotNull(manga.author, manga.artist).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            people.forEach { person ->
                Text(
                    person, color = Color(0xFFD6D7DB), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = OnPicture,
                    modifier = Modifier.padding(top = 3.dp).combinedClickable(
                        onClickLabel = "Search for $person", onLongClickLabel = "Copy",
                        onLongClick = { context.copyToClipboard(person, person) }, onClick = { doSearch(person, true) },
                    ),
                )
            }
            if (total > 0) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val fraction = (read.toFloat() / total).coerceIn(0f, 1f)
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color(0x40FFFFFF))
                            .semantics { contentDescription = "$read of $total chapters read" },
                    ) { if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(Color(0xFFF5F6F8))) }
                    Text(
                        if (read == 0) (if (total == 1) "1 chapter" else "$total chapters") else "$read of $total",
                        color = Color(0xFFD6D7DB), fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (continueLabel != null) MugiContinuePill(continueLabel, onContinue, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                MugiBookLibraryButton(manga.id)
                TopCircle(Icons.Outlined.BookmarkBorder, "Page bookmarks", onBookmarks)
                TopCircle(Icons.Outlined.MoreHoriz, "Reading options", onOptions)
            }
        }
    }
}

/** The one white button: Continue, Start, Read again. */
@Composable
internal fun MugiContinuePill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 48.dp).widthIn(max = 340.dp).clip(CircleShape).background(mugiMain(MugiBook.glassAccent))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color(0xFF17171A), modifier = Modifier.size(22.dp))
        Text(
            label.replace(" · ", " "), color = Color(0xFF17171A), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun TopCircle(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color(0xB80A0A0B)).border(1.dp, Color(0x33FFFFFF), CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color(0xFFF5F6F8), modifier = Modifier.size(22.dp)) }
}

/** One source in the row above the chapters; [id] null is Auto. */
internal class MugiSourceChip(val id: Long?, val name: String, val source: tachiyomi.domain.source.model.Source?, val dot: Color?, val state: String?)

/**
 * Where the chapters come from, one tap each (owner-approved Dec 27). The picked one is outlined in red; while Auto is
 * picked, the source it is really using has a soft outline. + looks for a backup, or manages the ones you have.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MugiSourceChips(
    chips: List<MugiSourceChip>,
    picked: Long?,
    using: Long?,
    onPick: (Long?) -> Unit,
    onHold: () -> Unit,
    onPlus: (() -> Unit)?,
) {
    val accent = MugiBook.glassAccent
    LazyRow(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        items(chips, key = { it.id ?: -1L }) { c ->
            val on = c.id == picked
            Row(
                Modifier.heightIn(min = 44.dp).mugiPick(on, CircleShape, accent, MugiIslandLook.Chip)
                    .then(if (on) Modifier else Modifier.border(1.dp, if (picked == null && c.id == using) accent.copy(alpha = 0.55f) else MugiIslandLook.Rim, CircleShape))
                    .combinedClickable(role = Role.RadioButton, onLongClickLabel = "Manage sources", onLongClick = onHold) { onPick(c.id) }
                    .semantics { selected = on; contentDescription = c.name + (c.state?.let { ", $it" } ?: "") }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (c.source != null) {
                    Box(Modifier.padding(end = 8.dp)) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))) { SourceIcon(source = c.source, modifier = Modifier.fillMaxSize()) }
                        if (c.dot != null) Box(Modifier.align(Alignment.BottomEnd).size(8.dp).clip(CircleShape).background(c.dot))
                    }
                }
                Text(c.name, color = if (on) accent else Color(0xFFF5F6F8), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
            }
        }
        if (onPlus != null) item(key = "plus") {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MugiIslandLook.Chip).border(1.dp, MugiIslandLook.Rim, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Backup sources", onClick = onPlus),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Add, contentDescription = "Backup sources", tint = Color(0xFFF5F6F8), modifier = Modifier.size(20.dp)) }
        }
    }
}
