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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CollectionsBookmark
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

private fun chapterLabel(c: Chapter): String =
    if (c.chapterNumber >= 0) "Chapter ${formatChapterNumber(c.chapterNumber)}" else c.name

@Composable
fun MugiChapterEnd(
    manga: Manga?,
    finished: Chapter,
    next: Chapter?,
    gap: Int,
    onContinue: (() -> Unit)?,
) {
    val voyage = MugiBook.voyage
    Column(
        Modifier.widthIn(max = 460.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (voyage) {
            Image(painterResource(R.drawable.mugi_compass), contentDescription = null, modifier = Modifier.size(48.dp))
        } else {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MugiBook.Amber, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "${chapterLabel(finished)} complete",
            color = MugiBook.Text, fontSize = if (voyage) 26.sp else 24.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = MugiBook.Heading, textAlign = TextAlign.Center,
        )
        Text(
            if (next != null) "Next · ${chapterLabel(next)}" else "No next chapter yet",
            color = MugiBook.Muted, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
        )
        if (gap > 0) {
            Text(
                if (gap == 1) "1 chapter is missing" else "$gap chapters are missing",
                color = MugiBook.Warn, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (next != null && onContinue != null) {
            Row(
                Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape)
                    .background(MugiBook.Amber).clickable(onClickLabel = "Continue to the next chapter", onClick = onContinue),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text("Continue", color = MugiBook.OnAmber, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MugiBook.OnAmber)
            }
        }
        if (manga != null) AddToLibraryCard(manga, finished)
    }
}

private sealed interface CardState {
    data object Hidden : CardState
    data class Offer(val target: Category?) : CardState
    data class Added(val folder: String?, val ids: List<Long>) : CardState
}

@Composable
private fun AddToLibraryCard(manga: Manga, finished: Chapter) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(manga.id) { mutableStateOf<CardState>(CardState.Hidden) }
    var folders by remember(manga.id) { mutableStateOf<List<Category>>(emptyList()) }
    var picking by remember { mutableStateOf<((Category?) -> Unit)?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // eligibility from what's on the phone already (no network): not saved, not dismissed, not
    // incognito or private, prompts on; shown from the first chapter you finish
    LaunchedEffect(manga.id, finished.id) {
        if (state !is CardState.Hidden) return@LaunchedEffect
        val offer = withContext(Dispatchers.IO) {
            runCatching {
                if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi || !MugiChapterEndPrompt.enabled) return@runCatching null
                val fresh = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(manga.id) ?: return@runCatching null
                if (fresh.favorite || MugiChapterEndPrompt.dismissed(manga.id)) return@runCatching null
                if (Injekt.get<eu.kanade.domain.source.interactor.GetIncognitoState>().await(manga.source)) return@runCatching null
                if (eu.kanade.tachiyomi.vault.Vault.isPrivate(manga.id)) return@runCatching null
                val type = if (manga.isNovel) Category.CONTENT_TYPE_NOVEL else Category.CONTENT_TYPE_MANGA
                val list = Injekt.get<tachiyomi.domain.category.interactor.GetCategories>().await()
                    .filter { it.id != Category.UNCATEGORIZED_ID && (it.contentType == type || it.contentType == Category.CONTENT_TYPE_ALL) }
                folders = list
                // auto-sort on: the sorter's existing answer, only when that folder really exists
                val target = if (eu.kanade.tachiyomi.data.library.SmartCategories.enabled) {
                    eu.kanade.tachiyomi.data.library.SmartCategories.suggest(manga)
                        ?.let { eu.kanade.tachiyomi.data.library.SmartCategories.findCategory(list, it) }
                } else {
                    null
                }
                CardState.Offer(target)
            }.getOrNull()
        }
        if (offer != null) state = offer
    }

    fun save(ids: List<Long>, folderName: String?) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val update = Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>()
                    val fresh = Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(manga.id) ?: return@runCatching false
                    if (fresh.favorite) return@runCatching true // already saved elsewhere: nothing to add twice
                    if (!update.awaitUpdateFavorite(manga.id, true)) return@runCatching false
                    Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(manga.id, ids)
                    eu.kanade.tachiyomi.data.library.MugiMetadata.enqueue(fresh, ids)
                    Injekt.get<tachiyomi.domain.source.service.SourceManager>().get(manga.source)?.let { src ->
                        runCatching { Injekt.get<eu.kanade.domain.track.interactor.AddTracks>().bindEnhancedTrackers(fresh, src) }
                    }
                    true
                }.getOrDefault(false)
            }
            busy = false
            if (ok) eu.kanade.presentation.library.components.MugiAddToLibrary.version.value += 1
            if (ok) state = CardState.Added(folderName, ids) else error = "Couldn't add it. Try again."
        }
    }

    fun undo() {
        if (busy) return
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>().awaitUpdateFavorite(manga.id, false)
                    Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(manga.id, emptyList())
                }
            }
            busy = false
            state = CardState.Offer((state as? CardState.Added)?.ids?.firstOrNull()?.let { id -> folders.firstOrNull { it.id == id } })
        }
    }

    fun move(to: Category?) {
        scope.launch {
            val ids = listOfNotNull(to?.id)
            withContext(Dispatchers.IO) { runCatching { Injekt.get<tachiyomi.domain.category.interactor.SetMangaCategories>().await(manga.id, ids) } }
            state = CardState.Added(to?.visualName(ctx), ids)
            eu.kanade.presentation.library.components.MugiAddToLibrary.version.value += 1
        }
    }

    val voyage = MugiBook.voyage
    val shape = RoundedCornerShape(16.dp)
    val cardMod = Modifier
        .padding(top = 18.dp)
        .fillMaxWidth()
        .clip(shape)
        .background(if (voyage) MugiBook.Walnut else MugiBook.Card)
        .mugiWalnut()
        .border(if (voyage) 1.5.dp else 1.dp, if (voyage) MugiBook.Brass else MugiBook.Border, shape)

    when (val s = state) {
        CardState.Hidden -> Unit
        is CardState.Offer -> Column(cardMod.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    if (voyage) Icons.Filled.Anchor else Icons.Outlined.CollectionsBookmark,
                    contentDescription = null, tint = MugiBook.Amber, modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Enjoying ${manga.title}?", color = MugiBook.Text, fontSize = if (voyage) 20.sp else 18.sp,
                        fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text("Save your place and follow new chapters.", color = MugiBook.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(1.dp).background(MugiBook.Border))
            val auto = s.target != null
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = folders.isNotEmpty(), onClickLabel = "Choose a library folder") {
                        picking = { picked -> save(listOfNotNull(picked?.id), picked?.visualName(ctx)) }
                    }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Folder, contentDescription = null, tint = MugiBook.Muted, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text(
                    when {
                        auto -> "Auto-sort · ${s.target!!.visualName(ctx)}"
                        folders.isEmpty() -> "Goes to your library"
                        else -> "Choose a library folder"
                    },
                    color = MugiBook.Text, fontSize = 15.sp, modifier = Modifier.weight(1f),
                )
                if (!auto && folders.isNotEmpty()) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MugiBook.Muted)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(MugiBook.Border))
            error?.let { Text(it, color = MugiBook.Down, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            Box(
                Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape)
                    .background(MugiBook.Amber)
                    .clickable(enabled = !busy) {
                        when {
                            // the sorter is sure and the folder exists: save there
                            auto -> save(listOf(s.target!!.id), s.target.visualName(ctx))
                            // no folders of your own: the library itself
                            folders.isEmpty() -> save(emptyList(), null)
                            // otherwise you pick (nothing is chosen for you)
                            else -> picking = { picked -> save(listOfNotNull(picked?.id), picked?.visualName(ctx)) }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (busy) "Adding…" else "Add to library", color = MugiBook.OnAmber, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading)
            }
            Box(
                Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                    .clickable { MugiChapterEndPrompt.dismiss(manga.id); state = CardState.Hidden },
                contentAlignment = Alignment.Center,
            ) { Text("Not now", color = MugiBook.Text, fontSize = 16.sp) }
        }
        is CardState.Added -> Column(cardMod.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = if (voyage) MugiBook.Amber else MugiBook.Online, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(14.dp))
                Text(
                    if (s.folder != null) "Added to ${s.folder}" else "Added to your library",
                    color = MugiBook.Text, fontSize = if (voyage) 20.sp else 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = MugiBook.Heading,
                )
            }
            Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(1.dp).background(MugiBook.Border))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (folders.isNotEmpty()) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                            .clickable { picking = { picked -> move(picked) } },
                        contentAlignment = Alignment.Center,
                    ) { Text("Change folder", color = MugiBook.Text, fontSize = 15.sp) }
                    Box(Modifier.width(1.dp).height(24.dp).background(MugiBook.Border))
                }
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = !busy) { undo() },
                    contentAlignment = Alignment.Center,
                ) { Text("Undo", color = MugiBook.Text, fontSize = 15.sp) }
            }
        }
    }

    picking?.let { onPicked ->
        FolderPicker(folders, onDismiss = { picking = null }) { picked -> picking = null; onPicked(picked) }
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


/** The add-to-library card alone, for readers without the chapter-end panel (the novel reader). */
@Composable
fun MugiAddToLibraryPrompt(manga: Manga, finished: Chapter) {
    AddToLibraryCard(manga, finished)
}
