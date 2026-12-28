package eu.kanade.presentation.vault

import android.content.Context
import eu.kanade.presentation.library.components.mugiFragmentActivity
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.manga.MangaViewModel
import eu.kanade.tachiyomi.vault.BookPass
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Runs [then] on a book. Usually at once; for a private book that is closed right now it first checks it's you and
 * opens that one book, with the Private Library staying closed. Cancelled or wrong: nothing happens and nothing is said
 * about why, so the page keeps looking like a book you never saved.
 */
internal fun withPrivateBook(context: Context, mangaId: Long, then: () -> Unit) {
    if (!Vault.isHidden(mangaId)) return then()
    val activity = context.mugiFragmentActivity() ?: return
    MainScope().launch {
        val error = runCatching { Vault.openOne(activity, mangaId, BookPass.From.PAGE) }.getOrElse { it.message ?: "Not unlocked" }
        if (error == null) then()
    }
}

/**
 * How a closed private book looks on the regular side: never saved, never read, no notes and no trackers. Only what is
 * shown changes; the book itself keeps everything.
 */
internal fun MangaViewModel.State.Success.asNeverSaved(): MangaViewModel.State.Success = copy(
    manga = manga.copy(favorite = false, notes = "", fetchInterval = 0),
    chapters = chapters.map { item ->
        item.copy(
            chapter = item.chapter.copy(read = false, bookmark = false, lastPageRead = 0L),
            downloadState = Download.State.NOT_DOWNLOADED,
            downloadProgress = 0,
        )
    },
    trackingCount = 0,
    similarNovels = emptyList(),
    categories = emptyList(),
)
