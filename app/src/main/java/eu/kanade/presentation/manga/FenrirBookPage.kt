package eu.kanade.presentation.manga

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import androidx.compose.material.icons.outlined.PlayArrow
import dev.chrisbanes.haze.HazeState
import eu.kanade.presentation.components.mugiDockGlow
import eu.kanade.presentation.components.mugiFrostedGlass
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import android.content.Context
import androidx.compose.material.icons.outlined.RateReview
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// MugiVerse Modern: amber and graphite instead of red and brown (see MugiBook)
private val Red: Color get() = if (MugiBook.on) MugiBook.Amber else Color(0xFFFF4D57)
private val Muted: Color get() = if (MugiBook.on) MugiBook.Muted else Color(0xFF9A9AA6)
private val Card: Color get() = if (MugiBook.on) MugiBook.Card else Color(0xFF17171A)
private val Rim: Color get() = if (MugiBook.on) MugiBook.Border else Color(0xFF2A2A2C)
private val Pink: Color get() = if (MugiBook.on) MugiBook.Amber else Pink
/** Text on a Red (Modern: amber) fill. */
private val OnRed: Color get() = if (MugiBook.on) MugiBook.OnAmber else Color.White

enum class FenrirBookTab { Story, Chapters, Pages, Bookmarks, Reviews }

/** Page bookmarks (chapter + page + optional note), kept on the phone per book. */
object FenrirPageBookmarks {
    data class Mark(val chapterId: Long, val page: Int, val at: Long, val note: String)

    val version = MutableStateFlow(0)
    private val prefs by lazy {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("fenrir_page_bookmarks"), Context.MODE_PRIVATE)
    }

    /** The marks to show: none for a private book that is closed right now. */
    fun list(mangaId: Long): List<Mark> =
        if (eu.kanade.tachiyomi.vault.Vault.isHidden(mangaId)) emptyList() else saved(mangaId)

    private fun saved(mangaId: Long): List<Mark> =
        prefs.getStringSet("m_$mangaId", emptySet()).orEmpty().mapNotNull { line ->
            val p = line.split('|', limit = 4)
            val ch = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            Mark(ch, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrNull(2)?.toLongOrNull() ?: 0L, p.getOrElse(3) { "" })
        }.sortedByDescending { it.at }

    fun has(mangaId: Long, chapterId: Long, page: Int) = list(mangaId).any { it.chapterId == chapterId && it.page == page }

    fun toggle(mangaId: Long, chapterId: Long, page: Int) {
        if (eu.kanade.tachiyomi.vault.Vault.isHidden(mangaId)) return
        val now = saved(mangaId)
        val next = if (now.any { it.chapterId == chapterId && it.page == page }) {
            now.filterNot { it.chapterId == chapterId && it.page == page }
        } else {
            now + Mark(chapterId, page, System.currentTimeMillis(), "")
        }
        prefs.edit().putStringSet("m_$mangaId", next.map { "${it.chapterId}|${it.page}|${it.at}|${it.note}" }.toSet()).apply()
        version.value++
    }
}

/** The ♡ Library chip under the title (red ♥ In library once added). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FenrirLibraryChip(favorite: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(start = 16.dp, top = 10.dp)
            .height(38.dp)
            .clip(CircleShape)
            .background(if (favorite) Red.copy(alpha = 0.18f) else Color(0xFF1D1E21))
            .border(1.dp, if (favorite) Red.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.16f), CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 12.dp, end = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = null,
            tint = if (favorite) Pink else Color(0xFFE4E4EA),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            if (favorite) "In library" else "Library",
            color = if (favorite) Pink else Color(0xFFE4E4EA),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

internal fun minutesPerChapter(isNovel: Boolean) = if (isNovel) 12.0 else 3.3

private fun formatTime(minutes: Double): String {
    val m = minutes.toInt()
    return when {
        m < 60 -> "$m min"
        m < 60 * 24 -> "${m / 60} h ${m % 60} m"
        else -> "${m / 60} h"
    }
}

/** Source, language, chapters with total reading time, and your progress. */
@Composable
fun FenrirBookInfoCard(manga: Manga, source: Source, chapters: List<Chapter>, isNovel: Boolean) {
    val status by eu.kanade.presentation.browse.FenrirReadHealth.status.collectAsState()
    val off by eu.kanade.presentation.browse.FenrirReadHealth.turnedOff.collectAsState()
    val health = when {
        off.any { it.id == source.id } -> Red to "not working"
        else -> eu.kanade.presentation.library.components.MugiSourceHealth.info(source.id).takeIf { it.health != eu.kanade.presentation.library.components.MugiSourceHealth.Health.NEVER_CHECKED }?.let {
            Color(eu.kanade.presentation.library.components.MugiSourceHealth.color(it.health)) to (it.health.label.lowercase() + if (it.stale) " · stale" else "")
        }
    }
    val total = chapters.size
    val read = chapters.count { it.read }
    val left = total - read
    val per = minutesPerChapter(isNovel)
    val lastRead = chapters.filter { it.read }.maxByOrNull { it.chapterNumber }
    if (MugiBook.modern) {
        MugiBookProgress(manga, source, total, read, lastRead)
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Card)
            .border(1.dp, Rim, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        InfoRow("Source") {
            Text(source.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (health != null) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(7.dp).clip(CircleShape).background(health.first))
                Spacer(Modifier.width(4.dp))
                Text(health.second, color = health.first, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        val lang = remember(source.lang) {
            runCatching { java.util.Locale.forLanguageTag(source.lang).displayLanguage }.getOrNull()?.takeIf { it.isNotBlank() } ?: source.lang
        }
        if (lang.isNotBlank()) InfoRow("Language") { Text(lang, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        if (total > 0) {
            InfoRow("Chapters") {
                Text("$total chapters · about ", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(formatTime(total * per), color = Pink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (read > 0) {
            val chLabel = lastRead?.let { "Ch. ${formatNumber(it.chapterNumber)} · " }.orEmpty()
            InfoRow("Your progress") {
                Text(
                    "$chLabel$left left · ~${formatTime(left * per)}",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Modern (book page handoff p.1): "English · 87 chapters", then a slim cyan progress bar with the last read
 * chapter at its right. The source and its status live in the Reading source card (library books); a book
 * outside the library names its source on the first line.
 */
@Composable
private fun MugiBookProgress(manga: Manga, source: Source, total: Int, read: Int, lastRead: Chapter?) {
    val lang = remember(source.lang) {
        runCatching { java.util.Locale.forLanguageTag(source.lang).displayLanguage }.getOrNull()?.takeIf { it.isNotBlank() } ?: source.lang
    }
    val line = listOfNotNull(
        lang.takeIf { it.isNotBlank() },
        if (total > 0) (if (total == 1) "1 chapter" else "$total chapters") else null,
        if (!manga.favorite) source.name else null,
    ).joinToString(" · ")
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)) {
        if (line.isNotBlank()) Text(line, color = MugiBook.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (total > 0) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val fraction = (read.toFloat() / total).coerceIn(0f, 1f)
                Box(
                    Modifier.weight(1f).height(4.dp).clip(CircleShape).background(MugiBook.Text.copy(alpha = 0.14f))
                        .semantics { contentDescription = "$read of $total chapters read" },
                ) {
                    if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(if (MugiBook.modern) MugiBook.glassAccent else MugiBook.Amber))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    lastRead?.let { "Ch. ${formatNumber(it.chapterNumber)}" } ?: "Not started",
                    color = MugiBook.Muted, fontSize = 12.sp, maxLines = 1,
                )
            }
        }
    }
}

private fun formatNumber(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()

@Composable
private fun InfoRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 14.sp, modifier = Modifier.width(112.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

/** "Ch. 12 and 19 still unread · Mark read" when Continue would skip older unread chapters. */
@Composable
fun FenrirSkippedChip(mangaId: Long, ordered: List<Chapter>, onMarkRead: (List<Chapter>) -> Unit) {
    var hidden by remember(mangaId) { mutableStateOf(false) }
    val skipped = remember(ordered) {
        eu.kanade.tachiyomi.util.chapter.FenrirContinue.skippedBefore(mangaId, ordered)
    }
    if (hidden || skipped.isEmpty()) return
    val names = skipped.take(3).joinToString(", ") { formatNumber(it.chapterNumber) } + if (skipped.size > 3) " +${skipped.size - 3}" else ""
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(42.dp)
            .clip(CircleShape)
            .background(Color(0x1AFFB547))
            .border(1.dp, Color(0x59FFB547), CircleShape)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Ch. $names still unread",
            color = Color(0xFFFFD08A),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            "Mark read",
            color = Color(0xFF1A1205),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clip(CircleShape).background(Color(0xFFFFB547)).clickable { onMarkRead(skipped); hidden = true }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        Text("✕", color = Muted, fontSize = 13.sp, modifier = Modifier.clip(CircleShape).clickable { hidden = true }.padding(8.dp))
    }
}

/** One pill: Chapters / Pages / Bookmarks on the left, Continue ▾ on the right. */
@Composable
fun FenrirBookPillBar(
    tab: FenrirBookTab,
    onTab: (FenrirBookTab) -> Unit,
    continueLabel: String?,
    onContinue: () -> Unit,
    onIncognito: () -> Unit,
    onFromStart: () -> Unit,
    onDownloadNext5: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF00A0A0B))))
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(32.dp))
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xF01D1E21))
                .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.13f), 0.6f to Color.Transparent))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(32.dp))
                .padding(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabIcon(Icons.AutoMirrored.Outlined.List, "Chapters", tab == FenrirBookTab.Chapters) { onTab(FenrirBookTab.Chapters) }
            TabIcon(Icons.Outlined.GridView, "Pages", tab == FenrirBookTab.Pages) { onTab(FenrirBookTab.Pages) }
            TabIcon(Icons.Outlined.BookmarkBorder, "Bookmarks", tab == FenrirBookTab.Bookmarks) { onTab(FenrirBookTab.Bookmarks) }
            TabIcon(Icons.Outlined.RateReview, "Reviews", tab == FenrirBookTab.Reviews) { onTab(FenrirBookTab.Reviews) }
            Spacer(Modifier.weight(1f))
            if (continueLabel != null) {
                Box {
                    Row(Modifier.height(46.dp).clip(CircleShape).background(Red), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.height(46.dp).clickable(onClick = onContinue).padding(start = 12.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = OnRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(continueLabel, color = OnRed, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Box(Modifier.width(1.dp).height(46.dp).background(Color.Black.copy(alpha = 0.25f)))
                        Box(Modifier.size(width = 36.dp, height = 46.dp).clickable { menu = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "More reading options", tint = OnRed, modifier = Modifier.size(20.dp))
                        }
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Read incognito") }, leadingIcon = { Icon(Icons.Outlined.VisibilityOff, null) }, onClick = { menu = false; onIncognito() })
                        DropdownMenuItem(text = { Text("Start from chapter 1") }, leadingIcon = { Icon(Icons.Outlined.SkipPrevious, null) }, onClick = { menu = false; onFromStart() })
                        if (onDownloadNext5 != null) {
                            DropdownMenuItem(text = { Text("Download next 5") }, leadingIcon = { Icon(Icons.Outlined.Download, null) }, onClick = { menu = false; onDownloadNext5() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (selected) Red.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) Red else Color(0xFFC9C9D2), modifier = Modifier.size(21.dp))
    }
}

/** Loads a chapter's pages: the downloaded files when there are some, otherwise from the source. */
internal suspend fun loadPages(source: Source, manga: Manga, chapter: Chapter): List<Page> = withContext(Dispatchers.IO) {
    val dm = Injekt.get<DownloadManager>()
    val downloaded = runCatching {
        dm.isChapterDownloaded(chapter.name, chapter.scanlator, chapter.url, manga.title, manga.source)
    }.getOrDefault(false)
    if (downloaded) {
        runCatching { dm.buildPageList(source, manga, chapter) }.getOrNull()?.let { return@withContext it }
    }
    runCatching { source.getPageList(chapter.toSChapter()) }.getOrDefault(emptyList())
}

@Composable
internal fun PageImage(source: Source, page: Page, modifier: Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    var gone by remember(page) { mutableStateOf(false) }
    val data by produceState<Any?>(initialValue = page.uri ?: page.imageUrl, page) {
        if (value == null && source is HttpSource) {
            value = try {
                withTimeoutOrNull(20_000L) { withContext(Dispatchers.IO) { source.getImageUrl(page) } }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        // no picture to be had: say so instead of a spinner that never ends
        gone = value == null
    }
    val model = remember(data) {
        val d = data ?: return@remember null
        val builder = ImageRequest.Builder(context).data(d)
        if (source is HttpSource && d is String) {
            builder.httpHeaders(
                NetworkHeaders.Builder().apply { source.headers.forEach { (k, v) -> set(k, v) } }.build(),
            )
        }
        builder.build()
    }
    Box(modifier.background(Color(0xFF232325)), contentAlignment = Alignment.Center) {
        if (model == null && gone) {
            Text("No preview", color = Muted, fontSize = 11.sp)
        } else if (model == null) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Red)
        } else {
            AsyncImage(model = model, contentDescription = null, contentScale = contentScale, modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * Pages: chapter pills on top, the chosen chapter's numbered pages below. Tap a page to open the
 * reader there; hold a page for a pages-only preview; the corner ribbon bookmarks a page.
 * Novels have no pages, so they get chapter cards instead.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FenrirPagesTab(
    manga: Manga,
    source: Source,
    ordered: List<Chapter>,
    startChapterId: Long?,
    isNovel: Boolean,
    onOpenChapter: (Chapter) -> Unit,
    onPickChapter: (Chapter) -> Unit = {},
) {
    val context = LocalContext.current
    if (ordered.isEmpty()) return
    var chosenId by remember(manga.id) { mutableStateOf(startChapterId ?: ordered.first().id) }
    val chosen = ordered.firstOrNull { it.id == chosenId } ?: ordered.first()
    val pillScroll = rememberScrollState()
    LaunchedEffect(Unit) {
        val idx = ordered.indexOfFirst { it.id == chosenId }
        if (idx > 0) pillScroll.scrollTo((idx - 1).coerceAtLeast(0) * 220)
    }
    if (isNovel) {
        FenrirNovelPages(manga, source, ordered, startChapterId, onOpenChapter)
        return
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(pillScroll).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ordered.forEach { ch ->
            val on = ch.id == chosen.id
            Text(
                "Ch. ${formatNumber(ch.chapterNumber)}",
                color = when {
                    on -> Pink
                    ch.read -> Color(0xFF6E6E78)
                    else -> Color.White
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) Red.copy(alpha = 0.18f) else if (ch.read) Color(0xFF1A1A20) else Color(0xFF232325))
                    .border(1.dp, if (on) Red.copy(alpha = 0.5f) else Color.Transparent, CircleShape)
                    .clickable { chosenId = ch.id; onPickChapter(ch) }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
            )
        }
    }
    val pages by produceState<List<Page>?>(initialValue = null, chosen.id) {
        value = null
        value = withTimeoutOrNull(30_000L) { loadPages(source, manga, chosen) }.orEmpty()
    }
    val marksVersion by FenrirPageBookmarks.version.collectAsState()
    var peekAt by remember { mutableStateOf<Int?>(null) }
    val list = pages
    when {
        list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Red)
        }
        list.isEmpty() -> Text(
            "Couldn't load this chapter's pages.",
            color = Muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(20.dp),
        )
        else -> Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val current = if (chosen.read) -1 else chosen.lastPageRead.toInt()
            list.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { page ->
                        val marked = remember(marksVersion) { FenrirPageBookmarks.has(manga.id, chosen.id, page.index) }
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(3f / 4.2f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    if (page.index == current) 2.5.dp else 1.dp,
                                    if (page.index == current) Red else Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(12.dp),
                                )
                                .combinedClickable(
                                    onClick = { fenrirOpenAt(context, manga.id, chosen, page.index) },
                                    onLongClick = { peekAt = page.index },
                                ),
                        ) {
                            PageImage(source, page, Modifier.fillMaxSize())
                            Icon(
                                if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = "Bookmark page",
                                tint = if (marked) Red else Color.White.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable { FenrirPageBookmarks.toggle(manga.id, chosen.id, page.index) }
                                    .padding(5.dp),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(7.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xD914141A))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${page.index + 1}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    val peek = peekAt
    if (peek != null && list != null && list.isNotEmpty()) {
        FenrirPagePeek(
            source,
            list,
            peek,
            onRead = { i -> peekAt = null; fenrirOpenAt(context, manga.id, chosen, i) },
            isMarked = { i -> FenrirPageBookmarks.has(manga.id, chosen.id, i) },
            onMark = { i -> FenrirPageBookmarks.toggle(manga.id, chosen.id, i) },
            chapterLabel = "Ch. ${formatNumber(chosen.chapterNumber)}",
        ) { peekAt = null }
    }
}

/** Pages big: swipe sideways to flip, tap outside or swipe down to close, Read from this page. */
@Composable
private fun FenrirPagePeek(
    source: Source,
    pages: List<Page>,
    start: Int,
    onRead: (Int) -> Unit,
    isMarked: (Int) -> Boolean,
    onMark: (Int) -> Unit,
    chapterLabel: String,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = start.coerceIn(0, pages.lastIndex)) { pages.size }
        val marksVersion by FenrirPageBookmarks.version.collectAsState()
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f))
                .pointerInput(Unit) {
                    var drag = 0f
                    detectVerticalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = { if (drag > 120f) onClose() },
                        onVerticalDrag = { _, dy -> drag += dy },
                    )
                }
                .clickable(onClick = onClose)
                .padding(vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("$chapterLabel · page ${pager.currentPage + 1} of ${pages.size}", color = Color(0xFFC9C9D2), fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            HorizontalPager(
                state = pager,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp),
                pageSpacing = 14.dp,
                modifier = Modifier.weight(1f, fill = false),
            ) { i ->
                PageImage(
                    source,
                    pages[i],
                    Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit,
                )
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(CircleShape).background(Red).clickable { onRead(pager.currentPage) }.padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = OnRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Read from page ${pager.currentPage + 1}", color = OnRed, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
                val marked = remember(marksVersion, pager.currentPage) { isMarked(pager.currentPage) }
                Box(
                    Modifier.size(46.dp).clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable { onMark(pager.currentPage) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Bookmark page",
                        tint = if (marked) Red else Color.White,
                    )
                }
            }
        }
    }
}

/** Bookmarked pages (newest first) and bookmarked chapters. */
@Composable
fun FenrirBookmarksTab(
    manga: Manga,
    ordered: List<Chapter>,
    onOpenChapter: (Chapter) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by FenrirPageBookmarks.version.collectAsState()
    val marks = remember(version, manga.id) { FenrirPageBookmarks.list(manga.id) }
    val byId = remember(ordered) { ordered.associateBy { it.id } }
    val chapterMarks = ordered.filter { it.bookmark }
    val spotVersion by FenrirSpot.version.collectAsState()
    val lastSpot = remember(spotVersion, ordered) { FenrirSpot.last(manga.id)?.let { (id, at) -> ordered.firstOrNull { it.id == id }?.let { it to at } } }
    val far = remember(spotVersion, ordered) { FenrirSpot.spots(manga.id, ordered) }
    if (lastSpot != null) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("AUTOMATIC", color = Muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 18.dp, top = 4.dp, bottom = 2.dp))
            val (ch, at) = lastSpot
            AutoSpotRow(
                "Where you stopped · Ch. ${formatNumber(ch.chapterNumber)}" + if (!ch.read && ch.lastPageRead > 0) " · page ${ch.lastPageRead + 1}" else "",
                ch.name + whenText(at),
            ) { fenrirOpenAt(context, manga.id, ch, if (ch.read) 0 else ch.lastPageRead.toInt()) }
            if (far != null) {
                AutoSpotRow(
                    "Furthest read · Ch. ${formatNumber(far.far.chapterNumber)}" + (far.farPage?.takeIf { it > 0 }?.let { " · page ${it + 1}" } ?: ""),
                    far.far.name,
                ) { fenrirOpenAt(context, manga.id, far.far, far.farPage) }
            }
        }
    }
    if (marks.isEmpty() && chapterMarks.isEmpty()) {
        if (lastSpot != null) return
        Column(Modifier.fillMaxWidth().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No bookmarks yet", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "In Pages, tap the ribbon on a page to bookmark it.",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        marks.forEach { m ->
            val ch = byId[m.chapterId] ?: return@forEach
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { fenrirOpenAt(context, manga.id, ch, m.page) }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Bookmark, contentDescription = null, tint = Red, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Chapter ${formatNumber(ch.chapterNumber)} · page ${m.page + 1}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(ch.name, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "Remove",
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.clip(CircleShape).clickable { FenrirPageBookmarks.toggle(manga.id, ch.id, m.page) }.padding(8.dp),
                )
            }
        }
        chapterMarks.forEach { ch ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpenChapter(ch) }.padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = Red, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Chapter ${formatNumber(ch.chapterNumber)}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(ch.name, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AutoSpotRow(title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Bookmark, contentDescription = null, tint = Color(0xFFFFB547), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/* ---------------------------------------------------------------- reading spots */

/** One-shot "open this chapter at this page" for the reader (also for chapters already read). */
object FenrirReaderJump {
    private val pending = java.util.concurrent.ConcurrentHashMap<Long, Int>()
    fun set(chapterId: Long, page: Int) { pending[chapterId] = page }
    fun take(chapterId: Long): Int? = pending.remove(chapterId)
}

fun fenrirOpenAt(context: Context, mangaId: Long, chapter: Chapter, page: Int?) {
    if (page != null) FenrirReaderJump.set(chapter.id, page)
    eu.kanade.presentation.vault.withPrivateBook(context, mangaId) {
        context.startActivity(eu.kanade.tachiyomi.ui.reader.ReaderActivity.newIntent(context, mangaId, chapter.id))
    }
}

/**
 * The automatic bookmark: the chapter you were in when you closed the app or backed out. The page
 * itself is the chapter's saved progress, so reopening lands on the right page.
 */
object FenrirSpot {
    private val prefs by lazy {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("fenrir_spots"), Context.MODE_PRIVATE)
    }
    val version = MutableStateFlow(0)

    fun saveLast(mangaId: Long, chapterId: Long) {
        runCatching {
            prefs.edit().putString("last_$mangaId", "$chapterId|${System.currentTimeMillis()}").apply()
            version.value++
        }
    }

    /** chapter id to when. */
    fun last(mangaId: Long): Pair<Long, Long>? = runCatching {
        if (eu.kanade.tachiyomi.vault.Vault.isHidden(mangaId)) return null
        val p = prefs.getString("last_$mangaId", null)?.split('|') ?: return null
        (p[0].toLongOrNull() ?: return null) to (p.getOrNull(1)?.toLongOrNull() ?: 0L)
    }.getOrNull()

    /** "last", "far" or null (ask). */
    fun choice(mangaId: Long): String? = runCatching { prefs.getString("choice_$mangaId", null) }.getOrNull()
    fun setChoice(mangaId: Long, c: String?) { runCatching { prefs.edit().putString("choice_$mangaId", c).apply() } }

    data class Spots(val last: Chapter, val lastAt: Long, val far: Chapter, val farPage: Int?)

    /** Where you just were vs. the furthest you've read, when those differ (you went back). */
    fun spots(mangaId: Long, ordered: List<Chapter>): Spots? {
        val (lastId, at) = last(mangaId) ?: return null
        val lastIdx = ordered.indexOfFirst { it.id == lastId }.takeIf { it >= 0 } ?: return null
        val farIdx = ordered.indexOfLast { it.read || it.lastPageRead > 0 }
        if (farIdx <= lastIdx) return null
        val f = ordered[farIdx]
        return if (f.read && farIdx < ordered.lastIndex) {
            Spots(ordered[lastIdx], at, ordered[farIdx + 1], 0)
        } else {
            Spots(ordered[lastIdx], at, f, f.lastPageRead.toInt())
        }
    }
}

private fun whenText(at: Long): String {
    if (at <= 0) return ""
    val days = ((System.currentTimeMillis() - at) / 86_400_000L).toInt()
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
    return when (days) {
        0 -> " · today $time"
        1 -> " · yesterday"
        else -> " · $days days ago"
    }
}

/**
 * Continue button behaviour: when you went back to an earlier chapter, asks whether to continue
 * there or jump to the furthest you've read (unless you ticked "Remember for this book").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberFenrirContinue(manga: Manga, ordered: List<Chapter>, fallback: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var ask by remember { mutableStateOf<FenrirSpot.Spots?>(null) }
    val open: (Chapter, Int?) -> Unit = { ch, page -> fenrirOpenAt(context, manga.id, ch, page) }
    ask?.let { s ->
        var keep by remember { mutableStateOf(false) }
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { ask = null }, containerColor = Color(0xFF151517)) {
            Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
                Text("Where do you want to continue?", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text("You went back to an earlier chapter", color = Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 3.dp, bottom = 14.dp))
                SpotOption(
                    "↩",
                    "Ch. ${formatNumber(s.last.chapterNumber)}" + if (!s.last.read) " · page ${s.last.lastPageRead + 1}" else "",
                    "Where you just were" + whenText(s.lastAt),
                    true,
                ) {
                    if (keep) FenrirSpot.setChoice(manga.id, "last")
                    ask = null
                    open(s.last, if (s.last.read) 0 else s.last.lastPageRead.toInt())
                }
                Spacer(Modifier.height(10.dp))
                SpotOption(
                    "⏩",
                    "Ch. ${formatNumber(s.far.chapterNumber)}" + (s.farPage?.takeIf { it > 0 }?.let { " · page ${it + 1}" } ?: ""),
                    "Furthest you've read",
                    false,
                ) {
                    if (keep) FenrirSpot.setChoice(manga.id, "far")
                    ask = null
                    open(s.far, s.farPage)
                }
                Row(
                    Modifier.padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).clickable { keep = !keep }.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = keep, onCheckedChange = { keep = it })
                    Text("Remember for this book", color = Color(0xFFC9C9D2), fontSize = 13.sp)
                }
            }
        }
    }
    return {
        val s = runCatching { FenrirSpot.spots(manga.id, ordered) }.getOrNull()
        if (s == null) {
            // No going back involved: reopen where you stopped (exact page), else the usual next chapter.
            val lastId = FenrirSpot.last(manga.id)?.first
            val last = ordered.firstOrNull { it.id == lastId }
            if (last != null && !last.read) open(last, last.lastPageRead.toInt()) else fallback()
        } else {
            when (FenrirSpot.choice(manga.id)) {
                "last" -> open(s.last, if (s.last.read) 0 else s.last.lastPageRead.toInt())
                "far" -> open(s.far, s.farPage)
                else -> ask = s
            }
        }
    }
}

@Composable
private fun SpotOption(icon: String, title: String, sub: String, main: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (main) Red.copy(alpha = 0.12f) else Color(0xFF1D1E21))
            .border(if (main) 1.5.dp else 1.dp, if (main) Red else Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 20.sp, color = Color.White)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text(sub, color = Color(0xFFC9C9D2), fontSize = 12.sp)
        }
        Text("›", color = if (main) Red else Muted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/* ---------------------------------------------------------------- novel chapter previews */

/** Opening lines + word count of a novel chapter, read the way the reader reads it; cached, never throws. */
object FenrirNovelSnippets {
    data class Snip(val text: String, val words: Int)
    private val cache = java.util.concurrent.ConcurrentHashMap<Long, Snip>()
    /** When a chapter last failed: cards wait a minute before trying it again by themselves. */
    private val failed = java.util.concurrent.ConcurrentHashMap<Long, Long>()
    /** Plugins load one chapter at a time, so the cards do too, and they wait while you have a preview open. */
    private val quiet = kotlinx.coroutines.sync.Semaphore(1)
    private val open = kotlinx.coroutines.flow.MutableStateFlow(0)
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val running = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Deferred<Snip?>>()

    fun cached(id: Long): Snip? = cache[id]

    /** The preview you opened: loads right away, whatever happened before, and gives up after [WAIT_MS]. */
    suspend fun open(context: Context, source: Source, manga: Manga, chapter: Chapter): Snip? {
        cache[chapter.id]?.let { return it }
        open.update { it + 1 }
        try {
            return withTimeoutOrNull(WAIT_MS) { start(context, source, manga, chapter).await() }
        } finally {
            open.update { it - 1 }
        }
    }

    /** A card on screen: one after another, never in the way of an open preview. */
    suspend fun quietly(context: Context, source: Source, manga: Manga, chapter: Chapter): Snip? {
        cache[chapter.id]?.let { return it }
        if (!mayRetry(failed[chapter.id], System.currentTimeMillis())) return null
        open.first { it == 0 }
        quiet.acquire()
        val job = try {
            start(context, source, manga, chapter)
        } catch (e: Throwable) {
            quiet.release()
            throw e
        }
        // the next card's turn comes when this chapter is really done, even if its card has left the screen
        job.invokeOnCompletion { quiet.release() }
        return job.await()
    }

    /** One load per chapter, shared by its card and its preview; it finishes on its own, so closing a preview loses nothing. */
    private fun start(context: Context, source: Source, manga: Manga, chapter: Chapter): kotlinx.coroutines.Deferred<Snip?> {
        val app = context.applicationContext
        return running.computeIfAbsent(chapter.id) { id ->
            scope.async(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                try {
                    val raw = eu.kanade.presentation.library.components.MugiWheelTarget.novelText(app, manga, source, chapter, 60_000)?.first
                    val snip = raw?.let { snipOf(it, chapter.name) }
                    if (snip == null) failed[id] = System.currentTimeMillis() else { cache[id] = snip; failed.remove(id) }
                    snip
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    failed[id] = System.currentTimeMillis()
                    null
                } finally {
                    running.remove(id)
                }
            }
        }.also { it.start() }
    }

    private const val WAIT_MS = 30_000L

    /** Pure (unit-tested). */
    internal fun mayRetry(failedAt: Long?, now: Long): Boolean = failedAt == null || now - failedAt > 60_000L

    /** Pure (unit-tested): paragraphs kept, the chapter's own title at the start dropped. */
    internal fun snipOf(raw: String, title: String): Snip? {
        val text = eu.kanade.presentation.library.components.MugiWheelInfo.plainText(raw).trim()
            .let { t -> if (title.isNotBlank() && t.startsWith(title.trim(), true)) t.drop(title.trim().length).trimStart(' ', '\n', ':', '-', '–', '—', '.') else t }
        if (text.isBlank()) return null
        val short = if (text.length <= 1600) text else text.take(1600).substringBeforeLast(' ') + "…"
        return Snip(short, text.split(Regex("\\s+")).size)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FenrirNovelPages(manga: Manga, source: Source, ordered: List<Chapter>, startChapterId: Long?, onOpenChapter: (Chapter) -> Unit) {
    val context = LocalContext.current
    val groups = remember(ordered) { ordered.chunked(40) }
    var group by remember(manga.id) {
        mutableStateOf(groups.indexOfFirst { g -> g.any { it.id == startChapterId } }.coerceAtLeast(0))
    }
    var preview by remember { mutableStateOf<Chapter?>(null) }
    val startIdx = ordered.indexOfFirst { it.id == startChapterId }
    Text(
        "Opening lines of each chapter · tap to read · hold to preview",
        color = Muted,
        fontSize = 12.5.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
    )
    if (groups.size > 1) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.forEachIndexed { i, g ->
                val on = i == group
                Text(
                    "${formatNumber(g.first().chapterNumber)}–${formatNumber(g.last().chapterNumber)}",
                    color = if (on) OnRed else Color(0xFFD5D5DE),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(if (on) Red else Color(0xFF232325)).clickable { group = i }
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                )
            }
        }
    }
    val dm = remember { Injekt.get<DownloadManager>() }
    val screenPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        groups.getOrNull(group).orEmpty().forEach { ch ->
            val idx = ordered.indexOf(ch)
            val current = ch.id == startChapterId
            // a card loads once it has been on screen for a moment, so only what you look at is fetched
            var seen by remember(ch.id) { mutableStateOf(false) }
            val snip by produceState(FenrirNovelSnippets.cached(ch.id), ch.id, seen, preview == null) {
                value = FenrirNovelSnippets.cached(ch.id)
                if (value == null && seen) {
                    kotlinx.coroutines.delay(500)
                    value = FenrirNovelSnippets.quietly(context, source, manga, ch)
                }
            }
            val s = snip
            Column(
                Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { at ->
                        val top = at.positionInWindow().y
                        val now = at.isAttached && top < screenPx && top + at.size.height > 0
                        if (now != seen) seen = now
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .background(Card)
                    .border(1.dp, if (current) Red else Rim, RoundedCornerShape(16.dp))
                    .combinedClickable(onClick = { onOpenChapter(ch) }, onLongClick = { preview = ch })
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CH. ${formatNumber(ch.chapterNumber)}", color = Muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        when {
                            current && !ch.read && ch.lastPageRead > 0 -> "Reading"
                            current -> "Up next"
                            ch.read -> "Read"
                            else -> "New"
                        },
                        color = if (ch.read && !current) Color(0xFF6E6E78) else Red,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    ch.name,
                    color = if (ch.read && !current) Color(0xFF9A9AA6) else Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (s != null) {
                    Text(
                        s.text.take(240).replace('\n', ' '),
                        color = Color(0xFFC9C9D2),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val mins = s?.let { (it.words / 230.0).coerceAtLeast(1.0).toInt() } ?: 12
                    Text(
                        if (s != null) "⏱ $mins min · ${"%,d".format(s.words)} words" else "⏱ ~$mins min · hold to preview",
                        color = Color(0xFF8E8E99),
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Read ›", color = Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    preview?.let { ch ->
        var attempt by remember(ch.id) { mutableStateOf(0) }
        // null while loading; then the text, or that it didn't work
        val result by produceState(FenrirNovelSnippets.cached(ch.id)?.let { Result.success(it) }, ch.id, attempt) {
            if (value?.isSuccess == true) return@produceState
            value = null
            value = FenrirNovelSnippets.open(context, source, manga, ch)?.let { Result.success(it) } ?: Result.failure(IllegalStateException())
        }
        val snip = result?.getOrNull()
        Dialog(onDismissRequest = { preview = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)).clickable { preview = null }.padding(horizontal = 22.dp, vertical = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFFF3EEE3))
                        .verticalScroll(rememberScrollState()).padding(22.dp),
                ) {
                    Text(
                        "CHAPTER ${formatNumber(ch.chapterNumber)}" + (snip?.let { " · ${(it.words / 230.0).coerceAtLeast(1.0).toInt()} MIN" } ?: ""),
                        color = Color(0xFF8A7F70),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(ch.name, color = Color(0xFF2A2622), fontSize = 21.sp, fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
                    val s = snip
                    when {
                        s != null -> Text(s.text, color = Color(0xFF2A2622), fontSize = 15.sp, lineHeight = 25.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                        result == null -> {
                            var slow by remember(attempt) { mutableStateOf(false) }
                            LaunchedEffect(attempt) { kotlinx.coroutines.delay(7_000); slow = true }
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color(0xFF8A7F70))
                            if (slow) Text("This site is slow. Still trying…", color = Color(0xFF6E6355), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                        }
                        else -> {
                            Text("Couldn't load this chapter. The site may be slow or down.", color = Color(0xFF6E6355), fontSize = 15.sp, lineHeight = 21.sp)
                            Text(
                                "Try again", color = Color(0xFFF3EEE3), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 14.dp).heightIn(min = 44.dp).clip(CircleShape).background(Color(0xFF2A2622))
                                    .clickable { attempt++ }.padding(horizontal = 20.dp, vertical = 11.dp),
                            )
                        }
                    }
                }
                Text(
                    "📖  Start reading Ch. ${formatNumber(ch.chapterNumber)}",
                    color = OnRed,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 16.dp).clip(CircleShape).background(Red)
                        .clickable { preview = null; onOpenChapter(ch) }.padding(horizontal = 24.dp, vertical = 13.dp),
                )
            }
        }
    }
}


/* ---------------------------------------------------------------- tabs, bar and pop-ups */

/** Chapters · Pages · Reviews. Sits under the reviews card and pins under the top bar when scrolled. */
@Composable
fun FenrirBookTabs(selected: FenrirBookTab, onSelect: (FenrirBookTab) -> Unit, modifier: Modifier = Modifier, pinned: Boolean = false) {
    if (MugiBook.glass) return MugiGlassBookTabs(selected, onSelect, pinned)
    val modern = MugiBook.on
    Column(modifier.fillMaxWidth()) {
    Row(
        Modifier
            .fillMaxWidth()
            // see-through while it sits in the page; the pinned copy brings its own background
            .background(if (MugiBook.modern) Color.Transparent else if (modern) MugiBook.Bg else Color(0xFF140E0A))
            .padding(horizontal = if (modern) 16.dp else 8.dp),
    ) {
        // Modern calls the page preview tab "Preview" (same tab, same behaviour)
        // Book-page handoff (Dec 15): Story · Chapters · Preview · Reviews in Modern
        (listOfNotNull(if (MugiBook.modern) FenrirBookTab.Story to "Story" else null) + listOf(FenrirBookTab.Chapters to "Chapters", FenrirBookTab.Pages to (if (modern) "Preview" else "Pages"), FenrirBookTab.Reviews to "Reviews")).forEach { (tab, label) ->
            val on = tab == selected
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp).clickable { onSelect(tab) }.padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    label,
                    color = if (on) (if (MugiBook.modern) MugiBook.glassAccent else if (modern) MugiBook.Text else Color.White) else (if (modern) MugiBook.Muted else Color(0xFF8E8E99)),
                    fontSize = if (modern) (if (MugiBook.voyage) 17.sp else 15.sp) else 14.sp,
                    fontWeight = if (modern) (if (on) FontWeight.SemiBold else FontWeight.Medium) else FontWeight.Bold,
                    fontFamily = if (modern) MugiBook.Heading else null,
                    maxLines = 1,
                )
                Spacer(Modifier.height(9.dp))
                Box(Modifier.fillMaxWidth(if (modern) 0.7f else 0.8f).height(if (modern) 2.dp else 3.dp).clip(CircleShape).background(if (on) Red else Color.Transparent))
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(if (modern) MugiBook.Border else Color(0xFF232325)))
    }
}

/** Small glass pill at the bottom: 🔖 · Continue · ⋯. */
@Composable
fun FenrirBookBar(
    continueLabel: String?,
    onContinue: () -> Unit,
    bookmarksOpen: Boolean,
    onBookmarks: () -> Unit,
    menuOpen: Boolean,
    onMenu: () -> Unit,
    backdrop: HazeState?,
) {
    if (MugiBook.on) {
        MugiReadingIsland(continueLabel, onContinue, bookmarksOpen, onBookmarks, menuOpen, onMenu, backdrop)
        return
    }
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 14.dp, top = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .shadow(16.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xF51D1E21))
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(if (bookmarksOpen) Red.copy(alpha = 0.25f) else Color.Transparent).clickable(onClick = onBookmarks),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.BookmarkBorder, contentDescription = "Bookmarks", tint = if (bookmarksOpen) Red else Color.White, modifier = Modifier.size(21.dp))
            }
            if (continueLabel != null) {
                Row(
                    Modifier.height(44.dp).clip(CircleShape).background(Red).clickable(onClick = onContinue).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(continueLabel, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                }
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(if (menuOpen) Color.White.copy(alpha = 0.12f) else Color.Transparent).clickable(onClick = onMenu),
                contentAlignment = Alignment.Center,
            ) {
                Text("⋯", color = Color(0xFFC9C9D2), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A card that pops up just above the bottom bar; tap outside or ✕ to close. */
@Composable
fun FenrirBookPopup(title: String?, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = title != null) { onDismiss() }
    androidx.compose.animation.AnimatedVisibility(
        visible = title != null,
        enter = androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.fadeOut(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 84.dp)
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .shadow(20.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF17171A))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
                    .padding(top = 12.dp, bottom = 6.dp),
            ) {
                Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title.orEmpty(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text("✕", color = Muted, fontSize = 15.sp, modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(6.dp))
                }
                Column(Modifier.verticalScroll(rememberScrollState())) { content() }
            }
        }
    }
}

@Composable
fun FenrirMenuRow(icon: String, title: String, sub: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 17.sp, color = Color.White, modifier = Modifier.width(26.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            sub?.let { Text(it, color = Muted, fontSize = 12.sp) }
        }
    }
}

/** The ⋯ "Read" pop-up: where you stopped, newest, and the reading options. */
@Composable
fun FenrirReadMenu(
    manga: Manga,
    ordered: List<Chapter>,
    onIncognito: () -> Unit,
    onFromStart: () -> Unit,
    onDownloadNext5: (() -> Unit)?,
    close: () -> Unit,
    newestFirst: Boolean = true,
    onToggleOrder: () -> Unit = {},
    onOrderForAll: () -> Unit = {},
) {
    val context = LocalContext.current
    val last = remember(ordered) { FenrirSpot.last(manga.id)?.let { (id, at) -> ordered.firstOrNull { it.id == id }?.let { it to at } } }
    last?.let { (ch, at) ->
        FenrirMenuRow(
            "↩",
            "Ch. ${formatNumber(ch.chapterNumber)}" + if (!ch.read && ch.lastPageRead > 0) " · page ${ch.lastPageRead + 1}" else "",
            "Where you stopped" + whenText(at),
        ) { close(); fenrirOpenAt(context, manga.id, ch, if (ch.read) 0 else ch.lastPageRead.toInt()) }
    }
    ordered.lastOrNull()?.let { ch ->
        FenrirMenuRow("⏩", "Ch. ${formatNumber(ch.chapterNumber)}", "Newest") { close(); fenrirOpenAt(context, manga.id, ch, 0) }
    }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color(0xFF242427)))
    FenrirMenuRow("🕶", "Read incognito") { close(); onIncognito() }
    FenrirMenuRow("⏮", "Start from chapter 1") { close(); onFromStart() }
    if (onDownloadNext5 != null) FenrirMenuRow("⤓", "Download next 5") { close(); onDownloadNext5() }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color(0xFF242427)))
    FenrirMenuRow(
        if (newestFirst) "↑" else "↓",
        if (newestFirst) "Show chapter 1 at the top" else "Show newest at the top",
        "For this book",
    ) { close(); onToggleOrder() }
    FenrirMenuRow("⇅", "Use this order for all books", if (newestFirst) "Newest at the top" else "Chapter 1 at the top") { close(); onOrderForAll() }
}

/** "Newest first ↓ / Chapter 1 first ↑" switch above the chapter list. */
@Composable
fun FenrirChapterOrderRow(newestFirst: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Order", color = Muted, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Row(
            Modifier.clip(CircleShape).background(Color(0xFF1D1E21)).border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape).padding(3.dp),
        ) {
            listOf(true to "Newest first", false to "Ch. 1 first").forEach { (desc, label) ->
                val on = desc == newestFirst
                Text(
                    label,
                    color = if (on) OnRed else Color(0xFFA9A9B4),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(if (on) Red else Color.Transparent)
                        .clickable(enabled = !on, onClick = onToggle).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}


/**
 * MugiVerse Modern (book page handoff p.1): "87 chapters" on the left (tap for filters, missing count beside it)
 * and the order on the right ("Newest first ▾" / "Ch. 1 first ▾", tap to flip). One row, above the list.
 */
@Composable
fun MugiChapterCountRow(
    count: Int,
    missing: Int,
    newestFirst: Boolean,
    enabled: Boolean,
    onFilter: () -> Unit,
    onToggleOrder: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f, fill = false).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                .clickable(enabled = enabled, onClickLabel = "Filter chapters", onClick = onFilter).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (count == 1) "1 chapter" else "$count chapters", color = MugiBook.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (missing > 0) Text("  ·  $missing missing", color = MugiBook.Muted, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Outlined.FilterList, contentDescription = null, tint = MugiBook.Muted, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                .clickable(enabled = enabled, onClickLabel = "Change chapter order", onClick = onToggleOrder).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (newestFirst) "Newest first" else "Ch. 1 first", color = MugiBook.Text, fontSize = 13.sp, maxLines = 1)
            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = MugiBook.Text, modifier = Modifier.size(18.dp))
        }
    }
}

/** Reading actions: clear glass in Modern and the carved dock in Voyage. */
@Composable
private fun MugiReadingIsland(
    continueLabel: String?,
    onContinue: () -> Unit,
    bookmarksOpen: Boolean,
    onBookmarks: () -> Unit,
    menuOpen: Boolean,
    onMenu: () -> Unit,
    backdrop: HazeState?,
) {
    val voyage = MugiBook.voyage
    val continueColor = if (voyage) MugiBook.OnAmber else Color(0xFF17171A) // dark on the white button
    val surface = if (voyage) {
        Modifier.clip(CircleShape).background(MugiBook.Walnut).mugiWalnut()
            .border(1.5.dp, MugiBook.Brass, CircleShape)
    } else {
        Modifier.mugiDockGlow(CircleShape, secret = MugiBook.secret.value)
            .mugiFrostedGlass(CircleShape, secret = MugiBook.secret.value, backdrop = backdrop)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp, top = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.widthIn(max = 420.dp)
                .then(if (voyage) Modifier else Modifier.fillMaxWidth())
                .then(surface)
                .padding(horizontal = 6.dp, vertical = if (voyage) 6.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(if (bookmarksOpen) MugiBook.Amber.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable(onClickLabel = "Bookmarks", onClick = onBookmarks),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.BookmarkBorder, contentDescription = "Bookmarks", tint = if (bookmarksOpen || MugiBook.voyage) MugiBook.Amber else MugiBook.Text, modifier = Modifier.size(22.dp))
            }
            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(24.dp).background(if (MugiBook.voyage) MugiBook.Brass.copy(alpha = 0.6f) else MugiBook.Border))
            if (continueLabel != null) {
                Row(
                    Modifier.weight(1f, fill = !voyage).heightIn(min = 46.dp).clip(CircleShape)
                        .background(eu.kanade.presentation.components.mugiMain(if (voyage) MugiBook.Amber else MugiBook.glassAccent))
                        .clickable(onClick = onContinue).padding(horizontal = if (voyage) 22.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        if (voyage) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.PlayArrow,
                        contentDescription = null, tint = continueColor, modifier = Modifier.size(21.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(continueLabel, color = continueColor, fontSize = if (voyage) 17.sp else 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(24.dp).background(if (MugiBook.voyage) MugiBook.Brass.copy(alpha = 0.6f) else MugiBook.Border))
            }
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(if (menuOpen) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                    .clickable(onClickLabel = "Reading options", onClick = onMenu),
                contentAlignment = Alignment.Center,
            ) {
                Icon(androidx.compose.material.icons.Icons.Filled.MoreVert, contentDescription = "Reading options", tint = if (MugiBook.voyage) MugiBook.Amber else MugiBook.Text, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * MugiVerse Modern: the Reading options sheet (replaces the floating ⋯ card in Modern). Same
 * actions as before: continue where you stopped, latest chapter, incognito, start from chapter 1,
 * download next 5, and the chapter order for this book or all books.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MugiReadingOptionsSheet(
    manga: Manga,
    ordered: List<Chapter>,
    onIncognito: () -> Unit,
    onFromStart: () -> Unit,
    onDownloadNext5: (() -> Unit)?,
    newestFirst: Boolean,
    onToggleOrder: () -> Unit,
    onOrderForAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // closes with its animation, then runs the action
    fun close(after: () -> Unit = {}) {
        if (MugiBook.glass) { onDismiss(); after(); return }
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss(); after() }
    }
    val last = remember(ordered) { FenrirSpot.last(manga.id)?.let { (id, at) -> ordered.firstOrNull { it.id == id }?.let { it to at } } }
    // newest = the highest chapter number, whatever order the list is shown in
    val latest = remember(ordered) { ordered.maxByOrNull { it.chapterNumber } }
    val body: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reading options", color = MugiBook.Text, fontSize = if (MugiBook.voyage) 24.sp else 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading, modifier = Modifier.weight(1f))
                // Voyage: a small compass in the header
                if (MugiBook.voyage) {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_compass),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp).padding(end = 4.dp),
                    )
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Close") { close() },
                    contentAlignment = Alignment.Center,
                ) { Icon(androidx.compose.material.icons.Icons.Filled.Close, contentDescription = "Close", tint = if (MugiBook.voyage) MugiBook.Amber else MugiBook.Text) }
            }
            Spacer(Modifier.height(8.dp))
            last?.let { (ch, at) ->
                OptionCard(
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    title = "Continue · Ch. ${formatNumber(ch.chapterNumber)}" + if (!ch.read && ch.lastPageRead > 0) " · page ${ch.lastPageRead + 1}" else "",
                    sub = sheetWhen(at),
                    highlighted = true,
                ) { close { fenrirOpenAt(context, manga.id, ch, if (ch.read) 0 else ch.lastPageRead.toInt()) } }
                Spacer(Modifier.height(10.dp))
            }
            latest?.let { ch ->
                OptionCard(
                    icon = androidx.compose.material.icons.Icons.Filled.FastForward,
                    title = "Latest · Ch. ${formatNumber(ch.chapterNumber)}",
                    sub = "Newest chapter across this book's sources",
                    highlighted = false,
                ) { close { MugiOpenLatest.launch(context, manga) } }
            }
            SheetDivider()
            OptionRow(androidx.compose.material.icons.Icons.Outlined.VisibilityOff, "Read incognito") { close(onIncognito) }
            OptionRow(androidx.compose.material.icons.Icons.Filled.SkipPrevious, "Start from chapter 1") { close(onFromStart) }
            if (onDownloadNext5 != null) OptionRow(androidx.compose.material.icons.Icons.Outlined.Download, "Download next 5") { close(onDownloadNext5) }
            SheetDivider()
            Text("Chapter order", color = if (MugiBook.voyage) MugiBook.Amber else MugiBook.Muted, fontSize = if (MugiBook.voyage) 16.sp else 14.sp, fontFamily = MugiBook.Heading, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp))
            OptionRow(
                if (newestFirst) androidx.compose.material.icons.Icons.Filled.ArrowUpward else androidx.compose.material.icons.Icons.Filled.ArrowDownward,
                if (newestFirst) "Oldest first" else "Newest first",
                "For this book",
                chevron = true,
            ) { close(onToggleOrder) }
            Box(Modifier.padding(start = 52.dp).fillMaxWidth().height(1.dp).background(MugiBook.Border))
            OptionRow(
                androidx.compose.material.icons.Icons.Filled.SwapVert,
                "Use this order for all books",
                if (newestFirst) "Currently newest first" else "Currently oldest first",
                chevron = true,
            ) { close(onOrderForAll) }
        }
    }
    // the glass page has glass sheets
    if (MugiBook.glass) {
        eu.kanade.presentation.library.components.MugiGlassSheet(onDismiss) { body() }
        return
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MugiBook.Sheet,
        contentColor = MugiBook.Text,
        // Voyage: a thin brass outline round the sheet
        modifier = if (MugiBook.voyage) Modifier.border(1.5.dp, MugiBook.Brass, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) else Modifier,
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle(color = if (MugiBook.voyage) MugiBook.Brass else Color(0xFF55565E)) },
    ) {
        body()
    }
}

private fun sheetWhen(at: Long): String {
    if (at <= 0) return "Where you stopped"
    val days = ((System.currentTimeMillis() - at) / 86_400_000L).toInt()
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
    return when (days) {
        0 -> "Today, $time"
        1 -> "Yesterday, $time"
        else -> "$days days ago"
    }
}

@Composable
private fun SheetDivider() {
    Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(1.dp).background(MugiBook.Border))
}

@Composable
private fun OptionCard(icon: ImageVector, title: String, sub: String, highlighted: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (highlighted) MugiBook.Amber.copy(alpha = if (MugiBook.voyage) 0.16f else 0.10f) else MugiBook.Card)
            .border(1.dp, if (highlighted) MugiBook.Amber.copy(alpha = 0.75f) else MugiBook.Border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (highlighted || MugiBook.voyage) MugiBook.Amber else MugiBook.Text, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = MugiBook.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, color = MugiBook.Muted, fontSize = 13.sp, maxLines = 1)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MugiBook.Muted)
    }
}

@Composable
private fun OptionRow(icon: ImageVector, title: String, sub: String? = null, chevron: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (MugiBook.voyage) MugiBook.Amber else MugiBook.Text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = MugiBook.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            sub?.let { Text(it, color = MugiBook.Muted, fontSize = 13.sp) }
        }
        if (chevron) Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MugiBook.Muted)
    }
}
