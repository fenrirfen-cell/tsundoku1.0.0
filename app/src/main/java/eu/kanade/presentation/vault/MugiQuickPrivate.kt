package eu.kanade.presentation.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.MugiReveal
import eu.kanade.presentation.library.components.mugiFragmentActivity
import eu.kanade.tachiyomi.data.library.MugiReadingChoice
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.vault.BookPass
import eu.kanade.tachiyomi.vault.Vault
import eu.kanade.tachiyomi.voyage.VoyageRead
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One private book on the quick sheet. */
data class QuickPrivateBook(
    val mangaId: Long,
    val chapterId: Long,
    val title: String,
    val chapter: String,
    val cover: MangaCover,
    /** 0..1, or null when it isn't known. */
    val progress: Float?,
)

const val QUICK_PRIVATE_MAX = 3

/** The last [max] different private books, newest first. */
internal fun <T> lastPrivateRead(history: List<T>, privateIds: Set<Long>, max: Int, book: (T) -> Long, readAt: (T) -> Long): List<T> =
    history.filter { book(it) in privateIds && readAt(it) > 0L }
        .sortedByDescending(readAt)
        .distinctBy(book)
        .take(max)

/** Read from the real history, only after the hold; empty when there is nothing private to go on with. */
internal suspend fun quickPrivateBooks(): List<QuickPrivateBook> {
    Vault.ensureLoaded()
    val ids = Vault.privateIds.value
    if (ids.isEmpty()) return emptyList()
    val history = Injekt.get<GetHistory>().subscribe("", Long.MAX_VALUE).first()
    val last = lastPrivateRead(history, ids, QUICK_PRIVATE_MAX, { it.mangaId }, { it.readAt?.time ?: 0L })
    if (last.isEmpty()) return emptyList()
    val library = runCatching { Injekt.get<GetLibraryManga>().await() }.getOrDefault(emptyList()).associateBy { it.manga.id }
    return last.map { h ->
        val lm = library[h.mangaId]
        QuickPrivateBook(
            mangaId = h.mangaId,
            chapterId = h.chapterId,
            title = h.title,
            chapter = MugiReadingChoice.numberLabel(h.chapterNumber)?.let { "Chapter $it" }.orEmpty(),
            cover = h.coverData,
            progress = lm?.takeIf { it.totalChapters > 0 }?.let { (it.readCount.toFloat() / it.totalChapters).coerceIn(0f, 1f) },
        )
    }
}

/**
 * Quick private (owner, Dec 27): hold Library, check it's you, and go on with one of the last private books. The app
 * stays on the regular side the whole time; closing the book locks it again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MugiQuickPrivateSheet() {
    val books by MugiReveal.quickBooks
    if (books.isEmpty()) return
    val context = LocalContext.current
    val close = { MugiReveal.quickBooks.value = emptyList() }
    // leaving the app takes it away, like the Private Library itself
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { close() }
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1B0D10),
        contentColor = Color(0xFFF5F6F8),
        properties = ModalBottomSheetProperties(
            securePolicy = if (Vault.allowRecording.value) SecureFlagPolicy.Inherit else SecureFlagPolicy.SecureOn,
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            Text(
                "Just for you", fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                books.forEach { book ->
                    QuickBook(book, Modifier.weight(1f).widthIn(max = 180.dp)) {
                        close()
                        // not the sheet's own scope: closing the sheet would cancel it
                        kotlinx.coroutines.MainScope().launch {
                            if (!Vault.givePass(book.mangaId, BookPass.From.READER)) return@launch
                            val chapter = VoyageRead.resumeChapterId(book.mangaId, book.chapterId)
                            context.startActivity(ReaderActivity.newIntent(context, book.mangaId, chapter))
                        }
                    }
                }
                // one or two books keep the same size as three
                repeat(QUICK_PRIVATE_MAX - books.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) {
                        close()
                        val activity = context.mugiFragmentActivity() ?: return@clickable
                        kotlinx.coroutines.MainScope().launch { runCatching { Vault.unlock(activity) } }
                    }.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Open the whole Private Library", fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Color(0xFFC9A7AB))
            }
        }
    }
}

@Composable
private fun QuickBook(book: QuickPrivateBook, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Read", onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A1519))) {
            AsyncImage(model = book.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            book.progress?.let { p ->
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(7.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0x99000000)),
                ) { Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(Color(0xFFFF6B71))) }
            }
        }
        Text(book.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
        Text(book.chapter, fontSize = 12.sp, color = Color(0xFFC9A7AB), maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
    }
}
