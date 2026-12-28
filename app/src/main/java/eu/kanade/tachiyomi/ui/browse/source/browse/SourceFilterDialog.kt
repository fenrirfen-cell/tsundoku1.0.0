package eu.kanade.tachiyomi.ui.browse.source.browse

import eu.kanade.presentation.browse.MugiSourceGenres
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import tachiyomi.presentation.core.components.MugiCheckbox as Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.domain.source.model.FilterPreset
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import tachiyomi.core.common.preference.TriState
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.CollapsibleBox
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SelectItem
import tachiyomi.presentation.core.components.SortItem
import tachiyomi.presentation.core.components.TextItem
import tachiyomi.presentation.core.components.TriStateItem
import tachiyomi.presentation.core.components.material.Button
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun SourceFilterDialog(
    onDismissRequest: () -> Unit,
    filters: FilterList,
    onReset: () -> Unit,
    onFilter: () -> Unit,
    onUpdate: (FilterList) -> Unit,
    onOpenPresets: () -> Unit,
    @Suppress("UNUSED_PARAMETER") presets: List<FilterPreset>,
    onSavePreset: (name: String, setAsDefault: Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onLoadPreset: (Long) -> Unit,
    @Suppress("UNUSED_PARAMETER") onDeletePreset: (Long) -> Unit,
    /** The page's own buttons (view, translate, source settings), under the site's filters. */
    extra: (@Composable () -> Unit)? = null,
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    // filters change in place: counting the taps redraws the genre buttons
    var taps by remember { mutableIntStateOf(0) }
    val updateFilters = {
        taps++
        onUpdate(filters)
    }
    val before = remember { MugiSourceGenres.choices(filters) }
    val genres = remember(filters) { MugiSourceGenres(filters) }

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(MR.strings.action_filter),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (filters.isNotEmpty()) {
                    IconButton(onClick = { showSaveDialog = true }) {
                        Icon(imageVector = Icons.Filled.Save, contentDescription = "Save these filters")
                    }
                    IconButton(onClick = onOpenPresets) {
                        Icon(imageVector = Icons.Outlined.BookmarkBorder, contentDescription = "Saved filters")
                    }
                    TextButton(onClick = onReset) { Text(stringResource(MR.strings.action_reset)) }
                }
            }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                if (genres.all.isNotEmpty()) {
                    item(key = "mugi-genres") { GenreButtons(genres, taps, updateFilters) }
                }
                items(filters.filterNot { it === genres.from }) {
                    FilterItem(it, updateFilters)
                }
                extra?.let { item(key = "mugi-extra") { it() } }
            }
            Button(
                onClick = {
                    // nothing changed: stay on the list you were on
                    if (MugiSourceGenres.choices(filters) != before) onFilter()
                    onDismissRequest()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp).heightIn(min = 50.dp),
            ) {
                Text(if (filters.isEmpty()) "Done" else "Show books")
            }
        }
    }

    if (showSaveDialog) {
        SavePresetDialog(
            onDismiss = { showSaveDialog = false },
            onSave = { name, setAsDefault ->
                onSavePreset(name, setAsDefault)
                showSaveDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun GenreButtons(genres: MugiSourceGenres, taps: Int, onChange: () -> Unit) {
    var all by remember { mutableStateOf(false) }
    // the picked ones first when it opens; they keep their place while you tap
    val order = remember(genres) { genres.all.sortedByDescending { it.on || it.left } }
    val few = maxOf(8, order.count { it.on || it.left })
    Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
        PanelLabel("Genres")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            key(taps) {
                (if (all) order else order.take(few)).forEach { g ->
                    PanelChip(
                        text = if (g.left) "− ${g.name}" else g.name,
                        on = g.on,
                        struck = g.left,
                        onLong = if (g.canLeaveOut) ({ g.leaveOut(); onChange() }) else null,
                    ) {
                        g.tap()
                        onChange()
                    }
                }
            }
            if (order.size > few) {
                PanelChip(if (all) "Fewer" else "All ${order.size}", on = false, struck = false, onLong = null) { all = !all }
            }
        }
        if (genres.all.any { it.canLeaveOut }) {
            Text(
                "Hold a genre to leave it out",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
internal fun PanelLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PanelChip(text: String, on: Boolean, struck: Boolean, onLong: (() -> Unit)?, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Text(
        text,
        color = when {
            on -> accent
            struck -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        },
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (on) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .border(1.dp, if (on) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), CircleShape)
            .semantics { selected = on }
            .combinedClickable(onLongClickLabel = if (onLong != null) "Leave out" else null, onLongClick = onLong, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 11.dp),
    )
}

@Composable
private fun FilterItem(filter: Filter<*>, onUpdate: () -> Unit) {
    when (filter) {
        is Filter.Header -> {
            HeadingItem(filter.name)
        }
        is Filter.Separator -> {
            HorizontalDivider()
        }
        is Filter.CheckBox -> {
            CheckboxItem(
                label = filter.name,
                checked = filter.state,
            ) {
                filter.state = !filter.state
                onUpdate()
            }
        }
        is Filter.TriState -> {
            TriStateItem(
                label = filter.name,
                state = filter.state.toTriStateFilter(),
                toggles = true,
            ) {
                filter.state = filter.state.toTriStateFilter().next().toTriStateInt()
                onUpdate()
            }
        }
        is Filter.Text -> {
            TextItem(
                label = filter.name,
                value = filter.state,
            ) {
                filter.state = it
                onUpdate()
            }
        }
        is Filter.Select<*> -> {
            SelectItem(
                label = filter.name,
                options = filter.values,
                selectedIndex = filter.state,
            ) {
                filter.state = it
                onUpdate()
            }
        }
        is Filter.Sort -> {
            CollapsibleBox(
                heading = filter.name,
            ) {
                Column {
                    filter.values.mapIndexed { index, item ->
                        val sortAscending = filter.state?.ascending
                            ?.takeIf { index == filter.state?.index }
                        SortItem(
                            label = item,
                            sortDescending = if (sortAscending != null) !sortAscending else null,
                            onClick = {
                                val ascending = if (index == filter.state?.index) {
                                    !filter.state!!.ascending
                                } else {
                                    filter.state?.ascending ?: true
                                }
                                filter.state = Filter.Sort.Selection(
                                    index = index,
                                    ascending = ascending,
                                )
                                onUpdate()
                            },
                        )
                    }
                }
            }
        }
        is Filter.Group<*> -> {
            CollapsibleBox(
                heading = filter.name,
            ) {
                Column {
                    filter.state
                        .filterIsInstance<Filter<*>>()
                        .map { FilterItem(filter = it, onUpdate = onUpdate) }
                }
            }
        }
    }
}

private fun Int.toTriStateFilter(): TriState {
    return when (this) {
        Filter.TriState.STATE_IGNORE -> TriState.DISABLED
        Filter.TriState.STATE_INCLUDE -> TriState.ENABLED_IS
        Filter.TriState.STATE_EXCLUDE -> TriState.ENABLED_NOT
        else -> throw IllegalStateException("Unknown TriState state: $this")
    }
}

private fun TriState.toTriStateInt(): Int {
    return when (this) {
        TriState.DISABLED -> Filter.TriState.STATE_IGNORE
        TriState.ENABLED_IS -> Filter.TriState.STATE_INCLUDE
        TriState.ENABLED_NOT -> Filter.TriState.STATE_EXCLUDE
    }
}

@Composable
private fun SavePresetDialog(
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit,
) {
    var presetName by remember { mutableStateOf("") }
    var setAsDefault by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Filter Preset") },
        text = {
            Column {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = setAsDefault,
                        onCheckedChange = { setAsDefault = it },
                    )
                    Text(
                        text = "Set as default preset",
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(presetName, setAsDefault) },
                enabled = presetName.isNotBlank(),
            ) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
    )
}
