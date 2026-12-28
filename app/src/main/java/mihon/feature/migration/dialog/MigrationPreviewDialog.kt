package mihon.feature.migration.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import tachiyomi.presentation.core.components.MugiCheckbox as Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.manga.components.MangaCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.domain.migration.MigrationAlignment
import mihon.domain.migration.usecases.MigrateMangaUseCase
import mihon.domain.migration.usecases.MigrationOutcome
import mihon.domain.migration.usecases.MigrationPreview
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private sealed interface Step {
    data object Loading : Step
    data class Ready(val p: MigrationPreview) : Step
    data object Working : Step
    data class Failed(val message: String, val preview: MigrationPreview?) : Step
    data class Done(val outcome: MigrationOutcome) : Step
}

/**
 * MugiVerse: shows exactly what a migration will do (both books, chapter matching, what progress
 * moves and what can't) and commits only on confirmation. Errors are shown, never hidden. The
 * original's downloads are deleted only if the box (off by default) is ticked.
 */
@Composable
fun MigrationPreviewDialog(
    current: Manga,
    target: Manga,
    replace: Boolean,
    onDismiss: () -> Unit,
    onMigrated: (MigrationOutcome) -> Unit,
) {
    val useCase = remember { Injekt.get<MigrateMangaUseCase>() }
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<Step>(Step.Loading) }
    var deleteDownloads by remember { mutableStateOf(false) }

    LaunchedEffect(current.id, target.id) {
        step = try {
            Step.Ready(withContext(Dispatchers.IO) { useCase.preview(current, target) })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Step.Failed(e.message ?: "Couldn't prepare the migration.", null)
        }
    }

    fun commit(p: MigrationPreview) {
        step = Step.Working
        scope.launch {
            step = try {
                Step.Done(withContext(Dispatchers.IO) { useCase(current, target, replace, deleteDownloads, p) })
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Step.Failed(e.message ?: "Migration failed. Nothing was changed.", p)
            }
        }
    }

    val s = step
    AlertDialog(
        onDismissRequest = { if (s !is Step.Working) (if (s is Step.Done) onMigrated(s.outcome) else onDismiss()) },
        title = {
            Text(
                when (s) {
                    is Step.Done -> "Migrated"
                    is Step.Failed -> "Not migrated"
                    else -> if (replace) "Replace with this edition?" else "Copy to this edition?"
                },
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when (s) {
                    Step.Loading -> Busy("Matching chapters…")
                    Step.Working -> Busy("Migrating…")
                    is Step.Failed -> {
                        Text(s.message, color = MaterialTheme.colorScheme.error)
                        if (s.preview != null) Text("Your original book is unchanged.", modifier = Modifier.padding(top = 8.dp))
                    }
                    is Step.Done -> {
                        Text("Your reading moved to the new edition.")
                        s.outcome.warnings.forEach { Text("• $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }
                    }
                    is Step.Ready -> PreviewBody(s.p, replace, deleteDownloads) { deleteDownloads = it }
                }
            }
        },
        confirmButton = {
            when (s) {
                is Step.Ready -> if (s.p.blockedReason == null) {
                    TextButton(onClick = { commit(s.p) }) { Text(if (replace) "Replace" else "Copy") }
                }
                is Step.Done -> TextButton(onClick = { onMigrated(s.outcome) }) { Text("OK") }
                is Step.Failed -> if (s.preview != null && s.preview.blockedReason == null) {
                    TextButton(onClick = { commit(s.preview) }) { Text("Try again") }
                }
                else -> {}
            }
        },
        dismissButton = {
            if (s !is Step.Working && s !is Step.Done) TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun Busy(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}

@Composable
private fun BookSide(m: Manga, sourceName: String, chapters: Int, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MangaCover.Book(data = m, modifier = Modifier.padding(vertical = 4.dp).width(72.dp))
        Text(m.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        m.author?.takeIf { it.isNotBlank() }?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
        Text(if (m.isNovel) "Novel" else "Comic", style = MaterialTheme.typography.bodySmall)
        Text(sourceName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$chapters chapters", style = MaterialTheme.typography.bodySmall)
    }
}

private fun num(n: Double): String = if (n < 0) "?" else if (n == Math.floor(n)) n.toLong().toString() else n.toString()

@Composable
private fun PreviewBody(p: MigrationPreview, replace: Boolean, deleteDownloads: Boolean, onDelete: (Boolean) -> Unit) {
    val a = p.alignment
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BookSide(p.current, p.currentSourceName, p.oldChapterCount, "Now", Modifier.weight(1f))
        BookSide(p.target, p.targetSourceName, p.newChapterCount, "New edition", Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))

    p.blockedReason?.let {
        Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        return
    }
    if (p.isPrivate) Text("Stays in your Secret Library. It won't appear in your regular Library.", fontWeight = FontWeight.Bold)
    else if (p.targetIsPrivate) Text("The new edition is in your Secret Library, so this book will be private there.")

    Section("Chapters")
    val exact = a.matches.count { it.kind == MigrationAlignment.Kind.EXACT }
    Text("$exact matched by number" + listOfNotNull(
        a.split.takeIf { it > 0 }?.let { "$it split into parts" },
        a.merged.takeIf { it > 0 }?.let { "$it joined" },
        a.renumbered.takeIf { it > 0 }?.let { "$it renumbered (titles agree, off by ${num(a.offset ?: 0.0)})" },
        a.matches.count { it.kind == MigrationAlignment.Kind.TITLE }.takeIf { it > 0 }?.let { "$it matched by title" },
    ).joinToString(prefix = if (a.matches.size > exact) ", " else "", separator = ", ") + ".")
    if (a.unmatchedNew.isNotEmpty()) Text("${a.unmatchedNew.size} chapters only in the new edition (stay unread).")
    if (a.unmatchedOld.isNotEmpty()) {
        Text(
            "${a.unmatchedOld.size} chapters have no reliable match: " +
                a.unmatchedOld.take(8).joinToString { "${num(it.number).takeIf { n -> n != "?" } ?: it.name}${if (it.read) " (read)" else ""}" } +
                if (a.unmatchedOld.size > 8) "…" else "",
            color = if (a.readUnmatched.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }

    Section("Your reading")
    Text("${a.readCarried} read chapters carried over (of ${a.readBefore} read).")
    if (p.historyEntries > 0) Text("Reading history and Continue Reading move to the matched chapters.")
    if (a.restartedInProgress.isNotEmpty()) {
        Text("${a.restartedInProgress.size} unfinished chapters reopen at their start: page positions differ between editions.")
    }
    a.transfers.count { it.progress != null }.takeIf { it > 0 }?.let { Text("$it unfinished chapters keep their position (same chapter and title).") }
    if (p.bookmarkNotes > 0) Text("${p.bookmarkNotes} page bookmarks and notes are copied to matched chapters (to the chapter start where positions differ). The original keeps its own.")
    Text("Categories, trackers, notes and backup sources are kept as you chose.")

    if (replace) {
        Section("The original")
        Text("Leaves your Library but isn't deleted. Its chapters and data stay on the phone.")
    }
    if (p.hasDownloads) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = deleteDownloads, onCheckedChange = onDelete)
            Text("Also delete the original's downloads")
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}
