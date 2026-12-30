package eu.kanade.tachiyomi.ui.browse

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.core.screen.Screen
import eu.kanade.domain.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.presentation.browse.components.RemoveMangaDialog
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.manga.DuplicateMangaDialog
import eu.kanade.tachiyomi.source.MugiAskBook
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mihon.feature.migration.dialog.MigrateMangaDialog
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.interactor.GetRemoteManga
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One tap on +: a new one each time, so the same book can be asked for again. */
internal class MugiAdding(val book: Manga)

/** Adds a book to the Library (or takes it off) exactly like holding it on its source's page: same shelves, same questions. */
@Composable
internal fun MugiAddBook(adding: MugiAdding, on: Screen, push: (Screen) -> Unit) {
    val model = viewModel<BrowseSourceViewModel>(
        key = "add-${adding.book.source}",
        factory = BrowseSourceViewModel.Factory,
        extras = CreationExtras {
            set(BrowseSourceViewModel.SOURCE_ID_KEY, adding.book.source)
            set(BrowseSourceViewModel.LISTING_QUERY_KEY, GetRemoteManga.QUERY_POPULAR)
        },
    )
    val state by model.state.collectAsState()
    LaunchedEffect(adding) {
        val book = adding.book
        val same = withContext(Dispatchers.IO) { model.getDuplicateLibraryManga(book) }
        when {
            book.favorite -> model.setDialog(BrowseSourceViewModel.Dialog.RemoveManga(book))
            same.isNotEmpty() -> model.setDialog(BrowseSourceViewModel.Dialog.AddDuplicateManga(book, same))
            else -> model.addFavorite(book)
        }
    }
    val close = { model.setDialog(null) }
    when (val d = state.dialog) {
        is BrowseSourceViewModel.Dialog.AddDuplicateManga -> DuplicateMangaDialog(
            duplicates = d.duplicates, onDismissRequest = close, onConfirm = { model.addFavorite(d.manga) }, onOpenManga = { push(MangaScreen(it.id)) },
            onMigrate = { model.setDialog(BrowseSourceViewModel.Dialog.Migrate(d.manga, it)) },
        )
        is BrowseSourceViewModel.Dialog.Migrate -> with(on) { MigrateMangaDialog(
            current = d.current, target = d.target, onClickTitle = { push(MangaScreen(d.current.id)) }, onDismissRequest = close,
        ) }
        is BrowseSourceViewModel.Dialog.RemoveManga -> RemoveMangaDialog(onDismissRequest = close, onConfirm = { model.changeMangaFavorite(d.manga) }, mangaToRemove = d.manga)
        is BrowseSourceViewModel.Dialog.ChangeMangaCategory -> ChangeCategoryDialog(
            initialSelection = d.initialSelection, onDismissRequest = close,
            suggestion = if (!d.manga.favorite) eu.kanade.tachiyomi.data.library.SmartCategories.suggest(d.manga) else null,
            addingManga = if (!d.manga.favorite) d.manga else null,
            onEditCategories = { push(CategoryScreen()) },
            onConfirm = { include, _ ->
                model.changeMangaFavorite(d.manga)
                model.moveMangaToCategories(d.manga, include)
                model.rememberCategorySelection(include)
            },
        )
        else -> Unit
    }
}

/** Straight to where you are in a book, or its first chapter. False when its chapters can't be had: then its page opens. */
internal suspend fun mugiReadNow(context: Context, book: Manga): Boolean {
    val next = Injekt.get<GetNextChapters>()
    suspend fun known() = next.await(book.id).firstOrNull() ?: next.await(book.id, onlyUnread = false).lastOrNull()
    val chapter = try {
        withContext(Dispatchers.IO) {
            known() ?: withTimeout(30_000) {
                val source = Injekt.get<SourceManager>().get(book.source) ?: return@withTimeout null
                Injekt.get<SyncChaptersWithSource>().await(MugiAskBook.chapters(source, book.toSManga()), book, source)
                known()
            }
        }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        null
    } ?: return false
    context.startActivity(ReaderActivity.newIntent(context, book.id, chapter.id))
    return true
}
