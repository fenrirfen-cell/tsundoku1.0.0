package eu.kanade.presentation.library.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.data.library.MugiCollectionMove
import eu.kanade.tachiyomi.vault.PrivacyChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tachiyomi.domain.category.model.Category

/**
 * Moves saved books between My Library and the Secret Library with the smart sorter: books the
 * sorter is sure about go straight to its folder; with sorting off or unsure, a folder picker asks
 * (cancelling it changes nothing). Shared by the cover bookmark and the selection bar.
 */
@Stable
class MugiPrivacyMover internal constructor(private val scope: CoroutineScope) {
    private class Ask(
        val toSecret: Boolean,
        val sure: Map<Long, Category>,
        val unsure: List<Long>,
        val folders: List<Category>,
        val onDone: (PrivacyChange?, Boolean) -> Unit,
    )

    private var ask by mutableStateOf<Ask?>(null)
    var busy by mutableStateOf(false)
        private set

    /** Starts a move; [onDone] gets the change (null when nothing moved) and whether you cancelled. */
    fun start(ids: Collection<Long>, toSecret: Boolean, onDone: (PrivacyChange?, Boolean) -> Unit = { _, _ -> }) {
        if (busy || ids.isEmpty()) return
        busy = true
        scope.launch {
            val plan = MugiCollectionMove.plan(ids)
            val sure = plan.mapNotNull { (id, c) -> c?.let { id to it } }.toMap()
            val unsure = plan.filterValues { it == null }.keys.toList()
            val folders = if (unsure.isEmpty()) emptyList() else MugiCollectionMove.foldersFor(unsure)
            if (unsure.isEmpty() || folders.isEmpty()) {
                finish(sure, unsure, null, toSecret, onDone)
            } else {
                ask = Ask(toSecret, sure, unsure, folders, onDone)
            }
        }
    }

    private suspend fun finish(
        sure: Map<Long, Category>,
        unsure: List<Long>,
        picked: Category?,
        toSecret: Boolean,
        onDone: (PrivacyChange?, Boolean) -> Unit,
    ) {
        val targets = HashMap<Long, MugiCollectionMove.Target>()
        sure.forEach { (id, c) -> targets[id] = MugiCollectionMove.Target.Folders(listOf(c.id)) }
        unsure.forEach { id ->
            targets[id] = picked?.let { MugiCollectionMove.Target.Folders(listOf(it.id)) } ?: MugiCollectionMove.Target.Keep
        }
        val change = MugiCollectionMove.move(targets, toSecret)
        busy = false
        onDone(change, false)
    }

    @Composable
    fun Host() {
        val a = ask ?: return
        val n = a.unsure.size
        eu.kanade.presentation.reader.FolderPicker(
            a.folders,
            onDismiss = { ask = null; busy = false; a.onDone(null, true) },
            title = when {
                n == 1 && a.toSecret -> "Folder in Secret Library"
                n == 1 -> "Folder in My Library"
                a.toSecret -> "Folder for $n books in Secret Library"
                else -> "Folder for $n books in My Library"
            },
            action = "Move",
        ) { picked ->
            ask = null
            scope.launch { finish(a.sure, a.unsure, picked, a.toSecret, a.onDone) }
        }
    }
}

@Composable
fun rememberMugiPrivacyMover(): MugiPrivacyMover {
    val scope = rememberCoroutineScope()
    return remember(scope) { MugiPrivacyMover(scope) }
}
