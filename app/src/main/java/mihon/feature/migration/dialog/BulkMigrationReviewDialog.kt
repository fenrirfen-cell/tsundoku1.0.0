package mihon.feature.migration.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import tachiyomi.presentation.core.components.MugiCheckbox as Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import mihon.domain.migration.BulkMigrationReview
import mihon.domain.migration.usecases.MigrateMangaUseCase
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private data class ReviewRow(
    val current: Manga,
    val target: Manga,
    val targetSource: String,
    val chapters: String,
    val assessment: BulkMigrationReview.Assessment?,
    val error: String?,
)

/**
 * MugiVerse: the summary before a bulk migration. Every proposed replacement is checked (chapters
 * lined up) first; books with any doubt about the edition start unticked, Secret Library conflicts
 * can't be ticked, and the person can untick anything. Only ticked books are migrated.
 */
@Composable
fun BulkMigrationReviewDialog(
    candidates: List<Pair<Manga, Manga>>,
    replace: Boolean,
    notFound: Int,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
) {
    val useCase = remember { Injekt.get<MigrateMangaUseCase>() }
    val rows = remember { mutableStateListOf<ReviewRow>() }
    val ticked = remember { mutableStateMapOf<Long, Boolean>() }
    var checked by remember { mutableIntStateOf(0) }

    LaunchedEffect(candidates) {
        val sem = Semaphore(3)
        coroutineScope {
            candidates.map { (current, target) ->
                async {
                    sem.withPermit {
                        val row = withContext(Dispatchers.IO) {
                            try {
                                val p = useCase.preview(current, target)
                                val a = BulkMigrationReview.assess(
                                    current.title, current.alternativeTitles, p.target.title,
                                    current.isNovel, p.target.isNovel, p.alignment, p.blockedReason,
                                )
                                ReviewRow(current, p.target, p.targetSourceName, "${p.oldChapterCount} → ${p.newChapterCount} chapters", a, null)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                ReviewRow(current, target, "", "", null, e.message ?: "Couldn't check this replacement")
                            }
                        }
                        rows += row
                        ticked[current.id] = row.assessment?.includedByDefault == true
                        checked++
                    }
                }
            }.awaitAll()
        }
    }

    val done = checked == candidates.size
    val count = ticked.count { it.value }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (replace) "Review replacements" else "Review copies") },
        text = {
            Column {
                if (!done) {
                    Text("Checking ${checked + 1} of ${candidates.size}…", style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { checked / candidates.size.coerceAtLeast(1).toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                }
                Text(
                    "Books with any doubt start unticked: tick them only if the replacement is the right edition." +
                        (if (notFound > 0) " $notFound books had no replacement and are left as they are." else ""),
                    style = MaterialTheme.typography.bodySmall,
                )
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(rows.sortedBy { if (it.assessment?.includedByDefault == true) 1 else 0 }, key = { it.current.id }) { r ->
                        val a = r.assessment
                        val canTick = a != null && a.blocked == null
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 6.dp)) {
                            Checkbox(
                                checked = ticked[r.current.id] == true,
                                enabled = canTick,
                                onCheckedChange = { ticked[r.current.id] = it },
                            )
                            Column {
                                Text(r.current.title, fontWeight = FontWeight.Bold)
                                Text("→ ${r.target.title}" + (if (r.targetSource.isNotEmpty()) " (${r.targetSource})" else ""), style = MaterialTheme.typography.bodySmall)
                                if (r.chapters.isNotEmpty()) Text(r.chapters, style = MaterialTheme.typography.bodySmall)
                                r.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                                a?.blocked?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                                a?.identity?.forEach { Text("⚠ $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                                a?.problems?.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = done && count > 0, onClick = { onConfirm(ticked.filterValues { it }.keys) }) {
                Text((if (replace) "Replace " else "Copy ") + "$count")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
