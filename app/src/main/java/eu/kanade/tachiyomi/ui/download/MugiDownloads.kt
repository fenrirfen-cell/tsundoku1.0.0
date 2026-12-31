package eu.kanade.tachiyomi.ui.download

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiFriendsBar
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.MugiReadPages
import eu.kanade.presentation.components.MugiTabs
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopCircle
import eu.kanade.presentation.components.drawMugiGlass
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.mugiGlassKey
import eu.kanade.presentation.components.mugiGlassSolid
import eu.kanade.presentation.library.components.MugiGlassBar
import eu.kanade.presentation.library.components.MugiShelves
import eu.kanade.presentation.more.settings.MugiGlassPage
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.data.translation.TranslationService
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.rememberToTopList
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/*
 * Downloads in the glass look (owner-approved picture, Dec 30): what is downloading, what comes next, and what didn't
 * work. Sort, filter and copying errors are under the three dots; tapping a chapter has the rest (move, cancel).
 */

private enum class Show { ALL, ACTIVE, ERRORS }
private enum class Part { MAIN, FILTER, SORT }

/** Pure: why a download failed, in plain words when it's one of the usual reasons. */
internal fun mugiWhyFailed(error: String?): String {
    val e = error.orEmpty()
    return when {
        "SocketTimeout" in e || "timed out" in e.lowercase() -> "The site didn't answer"
        "UnknownHost" in e || "ConnectException" in e -> "Couldn't reach the site"
        else -> e.lineSequence().firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: "Something went wrong"
    }
}

private fun chapters(n: Int) = if (n == 1) "1 chapter" else "$n chapters"

@Composable
internal fun MugiDownloads(initialTab: Int) = MugiGlassPage { Page(initialTab) }

@Composable
private fun Page(initialTab: Int) {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val model = viewModel<DownloadQueueViewModel>()
    val queue by model.glass.collectAsState()
    val running by model.isDownloaderRunning.collectAsState()
    val paused by model.pausedNovelMangaIds.collectAsState()
    val service = remember { Injekt.get<TranslationService>() }
    val tasks by service.queueState.collectAsState()
    val progress by service.progressState.collectAsState()
    val translationPaused by service.isPaused.collectAsState()
    val translating by service.currentTranslatingChapterId.collectAsState()

    var tab by rememberSaveable { mutableStateOf(initialTab.coerceIn(0, 2)) }
    var show by rememberSaveable { mutableStateOf(Show.ALL) }
    val novels = tab == 0
    val rows = queue?.let { if (novels) it.novels else it.manga }.orEmpty()
    val failed = if (show == Show.ACTIVE) emptyList() else rows.filter { it.status == Download.State.ERROR }
    val busy = if (show == Show.ERRORS) emptyList() else rows.filter { it.status == Download.State.DOWNLOADING }
    val queued = if (show == Show.ERRORS) emptyList() else rows.filter { it.status == Download.State.QUEUE }
    val errorLabel = stringResource(MR.strings.download_notifier_title_error)

    val list = rememberToTopList(careful = true)
    LaunchedEffect(tab) { list.scrollToItem(0) }

    // while you drag, and until the queue has the new order, the page shows yours
    var dragged by remember { mutableStateOf<List<DownloadQueueViewModel.Row>?>(null) }
    val waiting = if (novels) queued else dragged ?: queued
    val nowWaiting by rememberUpdatedState(waiting)
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val order = nowWaiting.toMutableList()
        val i = order.indexOfFirst { "b|${it.download.chapterId}" == from.key }
        val j = order.indexOfFirst { "b|${it.download.chapterId}" == to.key }
        if (i >= 0 && j >= 0) {
            order.add(j, order.removeAt(i))
            dragged = order
        }
    }
    LaunchedEffect(queued, tab) { if (!reorder.isAnyItemDragging) dragged = null }
    val canDrag = !novels && show == Show.ALL && waiting.size > 1

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Header(onBack = { navigator.pop() }) { close ->
            var part by remember { mutableStateOf(Part.MAIN) }
            when {
                tab == 2 -> {
                    if (progress.isRunning && !progress.isCancelling) {
                        MugiMenuRow(
                            stringResource(if (translationPaused) MR.strings.pref_translation_resume else MR.strings.pref_translation_pause),
                            if (translationPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        ) { close(); if (translationPaused) service.resume() else service.pause() }
                        MugiMenuRow(stringResource(MR.strings.pref_translation_cancel), Icons.Outlined.Stop) { close(); service.cancel() }
                    }
                    if (tasks.isNotEmpty()) MugiMenuRow(stringResource(MR.strings.pref_translation_clear_queue), Icons.Outlined.DeleteSweep) { close(); service.clearQueue() }
                    if (tasks.isEmpty() && !progress.isRunning) MugiMenuRow(stringResource(MR.strings.pref_translation_status_idle)) { close() }
                }
                part == Part.FILTER -> {
                    MugiMenuRow("Back", Icons.AutoMirrored.Outlined.ArrowBack) { part = Part.MAIN }
                    MugiMenuRow(stringResource(MR.strings.all), on = show == Show.ALL) { show = Show.ALL; close() }
                    MugiMenuRow(stringResource(MR.strings.ext_downloading), on = show == Show.ACTIVE) { show = Show.ACTIVE; close() }
                    MugiMenuRow(stringResource(MR.strings.channel_errors), on = show == Show.ERRORS) { show = Show.ERRORS; close() }
                }
                part == Part.SORT -> {
                    MugiMenuRow("Back", Icons.AutoMirrored.Outlined.ArrowBack) { part = Part.MAIN }
                    SortRows(novels, model, close)
                }
                else -> {
                    MugiMenuRow(stringResource(MR.strings.action_filter), Icons.Outlined.FilterList, on = show != Show.ALL) { part = Part.FILTER }
                    if (rows.isNotEmpty()) {
                        MugiMenuRow(stringResource(MR.strings.action_sort), Icons.AutoMirrored.Outlined.Sort) { part = Part.SORT }
                        val errors = rows.filter { it.status == Download.State.ERROR }
                        if (errors.isNotEmpty()) MugiMenuRow("Copy errors", Icons.Outlined.ContentCopy) {
                            close()
                            context.copyToClipboard(errorLabel, errors.joinToString("\n\n") { "${it.download.mangaTitle}, ${it.download.chapterName}\n${it.download.error ?: "Unknown error"}" })
                        }
                        MugiMenuRow(stringResource(MR.strings.action_cancel_all), Icons.Outlined.DeleteSweep) { close(); model.clearQueue() }
                    }
                }
            }
        }
        MugiTabs(
            listOf(stringResource(TDMR.strings.label_novels), stringResource(TDMR.strings.label_manga), stringResource(TDMR.strings.label_translations)), tab, { tab = it },
            Modifier.padding(top = 12.dp), badges = listOf(queue?.novels?.size, queue?.manga?.size, tasks.size),
        )
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp).panels(list), state = list,
            contentPadding = PaddingValues(top = 6.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 116.dp),
        ) {
            if (tab == 2) {
                val bad = tasks.filter { it.errorMessage != null }
                val next = tasks.filter { it.errorMessage == null && !(progress.isRunning && it.chapterId == translating) }
                val now = tasks.firstOrNull { progress.isRunning && it.chapterId == translating }
                if (progress.isRunning) section("a", "Translating", end = {
                    if (!progress.isCancelling) PauseKey(!translationPaused) { if (translationPaused) service.resume() else service.pause() }
                }) {
                    item(key = "a|now") {
                        Line(
                            model, now?.mangaId, now?.mangaTitle?.ifBlank { null } ?: progress.currentChapterName ?: "…",
                            if (now != null) now.chapterName.ifBlank { progress.currentChapterName.orEmpty() } else null,
                            when {
                                progress.isCancelling -> stringResource(MR.strings.pref_translation_status_cancelling)
                                translationPaused -> stringResource(MR.strings.paused)
                                else -> "${progress.completedChapters} of ${chapters(progress.totalChapters)}"
                            },
                            bar = progress.currentChapterProgress.takeIf { it > 0f }, onClose = if (now == null) null else ({ service.dequeue(now.chapterId) }),
                            menu = if (now == null) null else ({ close -> TaskMoves(service, now.mangaId, now.chapterId, close) }),
                        )
                    }
                }
                if (next.isNotEmpty()) section("b", "Up next", end = { Count(next.size) }) {
                    items(next, key = { "b|${it.chapterId}" }) { t ->
                        Line(
                            model, t.mangaId, t.mangaTitle.ifBlank { "#${t.mangaId}" }, t.chapterName.ifBlank { "#${t.chapterId}" }, "${t.sourceLanguage} → ${t.targetLanguage}",
                            line = t !== next.first(), onClose = { service.dequeue(t.chapterId) }, menu = { close -> TaskMoves(service, t.mangaId, t.chapterId, close) },
                        )
                    }
                }
                if (bad.isNotEmpty()) section("c", "Didn't work") {
                    items(bad, key = { "c|${it.chapterId}" }) { t ->
                        Line(
                            model, t.mangaId, t.mangaTitle.ifBlank { "#${t.mangaId}" }, t.chapterName.ifBlank { "#${t.chapterId}" }, mugiWhyFailed(t.errorMessage),
                            line = t !== bad.first(), onClose = { service.dequeue(t.chapterId) },
                            menu = { close ->
                                MugiMenuRow(stringResource(TDMR.strings.novel_downloads_copy_error), Icons.Outlined.ContentCopy) { close(); context.copyToClipboard(errorLabel, t.errorMessage.orEmpty()) }
                                TaskMoves(service, t.mangaId, t.chapterId, close)
                            },
                        )
                    }
                }
                if (tasks.isEmpty() && !progress.isRunning) item(key = "none") { NothingHere(stringResource(MR.strings.pref_translation_status_idle)) }
                return@LazyColumn
            }

            val toggle = { if (running) model.pauseDownloads() else model.startDownloads() }
            if (busy.isNotEmpty()) section("a", "Downloading", end = { PauseKey(running, toggle) }) {
                items(busy, key = { "a|${it.download.chapterId}" }) { r ->
                    if (novels) {
                        val book = queue?.books?.get(r.download.mangaId)
                        val all = rows.filter { it.download.mangaId == r.download.mangaId }.map { it.download }
                        val total = book ?: all.size
                        val done = (total - all.size).coerceAtLeast(0)
                        Line(
                            model, r.download.mangaId, r.download.mangaTitle, r.download.chapterName, "$done of ${chapters(total)}", line = r !== busy.first(),
                            bar = if (total > 0) done.toFloat() / total else 0f, onClose = { model.cancel(all) },
                            menu = { close -> BookMoves(model, r.download.mangaId, all, r.download.mangaId in paused, close) },
                        )
                    } else {
                        var pages by remember(r.download) { mutableStateOf(Triple(0, 0, 0f)) }
                        LaunchedEffect(r.download) {
                            while (true) {
                                val d = r.download
                                pages = Triple(d.downloadedImages, d.pages?.size ?: 0, d.progress / 100f)
                                delay(300)
                            }
                        }
                        Line(
                            model, r.download.mangaId, r.download.mangaTitle, r.download.chapterName,
                            if (pages.second > 0) "${pages.first} of ${pages.second} pages" else "Getting the pages", line = r !== busy.first(),
                            bar = pages.third, onClose = { model.cancel(listOf(r.download)) }, menu = { close -> ChapterMoves(model, r.download, close) },
                        )
                    }
                }
            }
            // a novel is one line for all its chapters, the way the queue takes them
            val books = if (novels) waiting.groupBy { it.download.mangaId }.filterKeys { id -> busy.none { it.download.mangaId == id } }.values.toList() else emptyList()
            val next = if (novels) books.sumOf { it.size } else waiting.size
            if (next > 0) section("b", "Up next", end = {
                Count(next)
                // nothing is downloading, so the button is here
                if (busy.isEmpty()) { Spacer(Modifier.width(10.dp)); PauseKey(running, toggle) }
            }) {
                if (novels) items(books, key = { "b|${it.first().download.mangaId}" }) { book ->
                    val d = book.first().download
                    val all = book.map { it.download }
                    Line(
                        model, d.mangaId, d.mangaTitle, if (book.size == 1) d.chapterName else chapters(book.size),
                        if (d.mangaId in paused || !running) stringResource(MR.strings.paused) else "Waiting", line = book !== books.first(),
                        onClose = { model.cancel(all) }, menu = { close -> BookMoves(model, d.mangaId, all, d.mangaId in paused, close) },
                    )
                } else items(waiting, key = { "b|${it.download.chapterId}" }) { r ->
                    ReorderableItem(reorder, key = "b|${r.download.chapterId}", enabled = canDrag) { lifted ->
                        Line(
                            model, r.download.mangaId, r.download.mangaTitle, r.download.chapterName, if (running) "Waiting" else stringResource(MR.strings.paused),
                            line = !lifted && r !== waiting.first(), onClose = { model.cancel(listOf(r.download)) }, menu = { close -> ChapterMoves(model, r.download, close) },
                            lifted = lifted,
                            handle = if (!canDrag) null else Modifier.draggableHandle(onDragStopped = { dragged?.let { order -> if (order != queued) model.dropManga(order.map { it.download }) else dragged = null } }),
                        )
                    }
                }
            }
            if (failed.isNotEmpty()) section("c", "Didn't work", end = { WordKey("Try again") { model.tryAgain(failed.map { it.download }) } }) {
                items(failed, key = { "c|${it.download.chapterId}" }) { r ->
                    Line(
                        model, r.download.mangaId, r.download.mangaTitle, r.download.chapterName, mugiWhyFailed(r.download.error), line = r !== failed.first(),
                        onClose = { model.cancel(listOf(r.download)) },
                        menu = { close ->
                            MugiMenuRow(stringResource(TDMR.strings.novel_downloads_copy_error), Icons.Outlined.ContentCopy) {
                                close()
                                context.copyToClipboard(errorLabel, "${r.download.chapterName}\n${r.download.error ?: "Unknown error"}")
                            }
                            ChapterMoves(model, r.download, close)
                        },
                    )
                }
            }
            if (queue != null && busy.isEmpty() && next == 0 && failed.isEmpty()) item(key = "none") { NothingHere(stringResource(MR.strings.information_no_downloads)) }
        }
    }
    BottomBar(Modifier.align(Alignment.BottomCenter))
    }
}

/** The bar of the reading side, none of its buttons lit: this page lies on top of them. */
@Composable
private fun BottomBar(modifier: Modifier) {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val activity = remember(context) { generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<ComponentActivity>().firstOrNull() }
    val closed by Vault.closedFlow.collectAsState()
    val seen = MugiShelves.unseen
    MugiFriendsBar(
        onPage = { page ->
            navigator.popUntilRoot()
            // the page's own scope ends with it, so the activity's takes over
            activity?.lifecycleScope?.launch {
                HomeScreen.openTab(
                    when (page) {
                        MugiReadPages.Page.HOME -> HomeScreen.Tab.Browse()
                        MugiReadPages.Page.UPDATES -> HomeScreen.Tab.Updates
                        MugiReadPages.Page.SETTINGS -> HomeScreen.Tab.More(toDownloads = false)
                        else -> HomeScreen.Tab.Library()
                    },
                )
            }
        },
        onWorlds = { activity?.let { Vault.leaveRead(); EmbeddedHost.leaveToHost(it) } },
        modifier = modifier, updates = if (closed) 0 else seen,
    )
}

@Composable
private fun SortRows(novels: Boolean, model: DownloadQueueViewModel, close: () -> Unit) {
    if (novels) {
        val count = stringResource(TDMR.strings.action_order_by_total_chapters)
        MugiMenuRow(stringResource(TDMR.strings.action_order_by_progress)) { close(); model.sortNovels { b, total -> -((total - b.size).toFloat() / total.coerceAtLeast(1)) } }
        MugiMenuRow(count) { close(); model.sortNovels { _, total -> -total } }
        MugiMenuRow(stringResource(TDMR.strings.action_order_by_extension)) { close(); model.sortNovels { b, _ -> b.first().source.name.lowercase() + "\n" + b.first().mangaTitle.lowercase() } }
        return
    }
    val up = stringResource(MR.strings.action_asc)
    val down = stringResource(MR.strings.action_desc)
    @Composable
    fun <R : Comparable<R>> Both(name: String, first: String, firstReversed: Boolean, second: String, by: (Download) -> R) {
        MugiMenuRow("$name: $first") { close(); model.sortManga(by, firstReversed) }
        MugiMenuRow("$name: $second") { close(); model.sortManga(by, !firstReversed) }
    }
    Both(stringResource(MR.strings.action_order_by_upload_date), stringResource(MR.strings.action_newest), true, stringResource(MR.strings.action_oldest)) { it.chapterDateUpload }
    Both(stringResource(MR.strings.action_order_by_chapter_number), up, false, down) { it.chapterNumber }
    Both(stringResource(TDMR.strings.action_order_by_progress), down, true, up) { it.progress }
    Both(stringResource(TDMR.strings.action_order_by_extension), up, false, down) { it.source.name.lowercase() }
}

@Composable
private fun ChapterMoves(model: DownloadQueueViewModel, d: Download, close: () -> Unit) {
    MugiMenuRow(stringResource(MR.strings.action_move_to_top)) { close(); model.moveManga(top = true) { it.chapterId == d.chapterId } }
    MugiMenuRow(stringResource(MR.strings.action_move_to_top_all_for_series)) { close(); model.moveManga(top = true) { it.mangaId == d.mangaId } }
    MugiMenuRow(stringResource(MR.strings.action_move_to_bottom)) { close(); model.moveManga(top = false) { it.chapterId == d.chapterId } }
    MugiMenuRow(stringResource(MR.strings.action_move_to_bottom_all_for_series)) { close(); model.moveManga(top = false) { it.mangaId == d.mangaId } }
    MugiMenuRow(stringResource(MR.strings.action_cancel)) { close(); model.cancel(listOf(d)) }
    MugiMenuRow(stringResource(MR.strings.cancel_all_for_series)) { close(); model.cancelBook(d.mangaId) }
}

@Composable
private fun TaskMoves(service: TranslationService, mangaId: Long, chapterId: Long, close: () -> Unit) {
    MugiMenuRow(stringResource(MR.strings.action_move_to_top_all_for_series)) { close(); service.moveMangaToFront(mangaId) }
    MugiMenuRow(stringResource(MR.strings.action_cancel)) { close(); service.dequeue(chapterId) }
    MugiMenuRow(stringResource(MR.strings.cancel_all_for_series)) { close(); service.dequeueAllForManga(mangaId) }
}

@Composable
private fun BookMoves(model: DownloadQueueViewModel, mangaId: Long, all: List<Download>, paused: Boolean, close: () -> Unit) {
    MugiMenuRow(stringResource(if (paused) MR.strings.action_resume else MR.strings.action_pause)) { close(); if (paused) model.resumeNovelGroup(mangaId) else model.pauseNovelGroup(mangaId) }
    MugiMenuRow(stringResource(TDMR.strings.novel_downloads_move_top)) { close(); model.moveNovel(mangaId, top = true) }
    MugiMenuRow(stringResource(TDMR.strings.novel_downloads_move_bottom)) { close(); model.moveNovel(mangaId, top = false) }
    MugiMenuRow(stringResource(MR.strings.action_cancel)) { close(); model.cancel(all) }
}

// ---------------------------------------------------------------- the parts

@Composable
private fun Header(onBack: () -> Unit, menu: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp).height(58.dp).mugiGlass(CircleShape).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MugiTopCircle(MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack))
        Text(
            "Downloads", color = MugiGlass.ink, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        Box {
            MugiTopCircle(MugiTopAction(Icons.Outlined.MoreHoriz, "More") { open = true })
            DropdownMenu(
                expanded = open, onDismissRequest = { open = false }, modifier = Modifier.width(264.dp), shape = RoundedCornerShape(20.dp),
                containerColor = MugiIslandLook.Sheet, border = BorderStroke(1.dp, MugiIslandLook.Rim),
            ) { menu { open = false } }
        }
    }
}

/** A part of the page: its name, its rows, and the end of its glass. [panels] draws the glass under them. */
private fun LazyListScope.section(id: String, title: String, end: @Composable () -> Unit = {}, rows: LazyListScope.() -> Unit) {
    item(key = "$id|head") {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 28.dp, end = 24.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = MugiGlass.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f).semantics { heading() })
            end()
        }
    }
    rows()
    item(key = "$id|foot") { Spacer(Modifier.height(12.dp)) }
    item(key = "gap-$id") { Spacer(Modifier.height(18.dp)) }
}

/** One glass panel under each part, scrolling with it. */
private fun Modifier.panels(list: LazyListState): Modifier = drawBehind {
    val info = list.layoutInfo
    val r = 26.dp.toPx()
    val side = 12.dp.toPx()
    listOf("a|", "b|", "c|").forEach { id ->
        val seen = info.visibleItemsInfo.filter { (it.key as? String)?.startsWith(id) == true }
        if (seen.isEmpty()) return@forEach
        // where the first or last row isn't on screen, the glass goes on past the edge
        val top = if (seen.first().key == id + "head") (seen.first().offset - info.viewportStartOffset).toFloat() else -2 * r
        val bottom = if (seen.last().key == id + "foot") (seen.last().offset + seen.last().size - info.viewportStartOffset).toFloat() else size.height + 2 * r
        if (bottom - top < r) return@forEach
        clipRect { inset(side, top, side, size.height - bottom) { drawMugiGlass(RoundedCornerShape(26.dp)) } }
    }
}

/** One chapter (or book): its cover, its name, how it's going, and ✕. Tapping it opens the rest. */
@Composable
private fun Line(
    model: DownloadQueueViewModel, mangaId: Long?, title: String, chapter: String?, state: String, line: Boolean = false, bar: Float? = null,
    onClose: (() -> Unit)?, menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)?, lifted: Boolean = false, handle: Modifier? = null,
) {
    var open by remember { mutableStateOf(false) }
    if (mangaId != null) LaunchedEffect(mangaId) { model.findCover(mangaId) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).then(if (lifted) Modifier.mugiGlassSolid(RoundedCornerShape(20.dp)) else Modifier)) {
        if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(MugiGlass.line))
        Row(
            Modifier.fillMaxWidth().then(if (menu != null) Modifier.clickable(role = Role.Button, onClickLabel = "More for $title") { open = true } else Modifier)
                .padding(start = 13.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(49.dp, 70.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x33000000))) {
                val cover = mangaId?.let { model.covers[it] }
                if (cover != null) AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            }
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = MugiGlass.ink, fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!chapter.isNullOrBlank()) Text(chapter, color = MugiGlass.soft, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (bar != null) MugiGlassBar(bar, Modifier.padding(vertical = 5.dp).fillMaxWidth())
                Text(state, color = MugiGlass.soft, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (handle != null) Box(handle.size(width = 40.dp, height = 48.dp).semantics { contentDescription = "Drag to move $title" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.DragHandle, contentDescription = null, tint = MugiGlass.soft, modifier = Modifier.size(22.dp))
            }
            if (onClose != null) Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Cancel", onClick = onClose).semantics { contentDescription = "Cancel $title" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(40.dp).mugiGlassKey(CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(20.dp)) }
            }
        }
        if (menu != null) DropdownMenu(
            expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(20.dp), containerColor = MugiIslandLook.Sheet, border = BorderStroke(1.dp, MugiIslandLook.Rim),
        ) { menu { open = false } }
    }
}

@Composable
private fun Count(n: Int) = Text(chapters(n), color = MugiGlass.soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)

@Composable
private fun PauseKey(running: Boolean, onClick: () -> Unit) =
    WordKey(stringResource(if (running) MR.strings.action_pause else MR.strings.action_resume), if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow, onClick)

@Composable
private fun WordKey(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(Modifier.height(40.dp).mugiGlassKey(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.padding(end = 6.dp).size(16.dp))
        Text(text, color = MugiGlass.ink, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun NothingHere(text: String) = Text(
    text, color = MugiGlass.soft, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 72.dp),
)
