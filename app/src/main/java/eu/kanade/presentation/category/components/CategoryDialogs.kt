package eu.kanade.presentation.category.components

import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import tachiyomi.presentation.core.components.MugiCheckbox as Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.core.preference.asToggleableState
import eu.kanade.presentation.category.visualName
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun CategoryCreateDialog(
    onDismissRequest: () -> Unit,
    onCreate: (String, Int) -> Unit,
    categories: List<String>,
) {
    var name by remember { mutableStateOf("") }
    var contentType by remember { mutableIntStateOf(Category.CONTENT_TYPE_ALL) }

    val focusRequester = remember { FocusRequester() }
    val nameAlreadyExists = remember(name) { categories.contains(name) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                enabled = name.isNotEmpty() && !nameAlreadyExists,
                onClick = {
                    onCreate(name, contentType)
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(text = stringResource(MR.strings.action_add_category))
        },
        text = {
            Column {
                OutlinedTextField(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    value = name,
                    onValueChange = { name = it },
                    label = {
                        Text(text = stringResource(MR.strings.name))
                    },
                    supportingText = {
                        val msgRes = if (name.isNotEmpty() && nameAlreadyExists) {
                            MR.strings.error_category_exists
                        } else {
                            MR.strings.information_required_plain
                        }
                        Text(text = stringResource(msgRes))
                    },
                    isError = name.isNotEmpty() && nameAlreadyExists,
                    singleLine = true,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(TDMR.strings.category_content_type),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )

                ContentTypeOption(
                    text = stringResource(TDMR.strings.category_content_type_all),
                    selected = contentType == Category.CONTENT_TYPE_ALL,
                    onClick = { contentType = Category.CONTENT_TYPE_ALL },
                )
                ContentTypeOption(
                    text = stringResource(TDMR.strings.category_content_type_manga),
                    selected = contentType == Category.CONTENT_TYPE_MANGA,
                    onClick = { contentType = Category.CONTENT_TYPE_MANGA },
                )
                ContentTypeOption(
                    text = stringResource(TDMR.strings.category_content_type_novel),
                    selected = contentType == Category.CONTENT_TYPE_NOVEL,
                    onClick = { contentType = Category.CONTENT_TYPE_NOVEL },
                )
            }
        },
    )

    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
    }
}

@Composable
private fun ContentTypeOption(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
fun CategoryRenameDialog(
    onDismissRequest: () -> Unit,
    onRename: (String) -> Unit,
    categories: List<String>,
    category: String,
) {
    var name by remember { mutableStateOf(category) }
    var valueHasChanged by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val nameAlreadyExists = remember(name) { categories.contains(name) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                enabled = valueHasChanged && !nameAlreadyExists,
                onClick = {
                    onRename(name)
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(text = stringResource(MR.strings.action_rename_category))
        },
        text = {
            OutlinedTextField(
                modifier = Modifier.focusRequester(focusRequester),
                value = name,
                onValueChange = {
                    valueHasChanged = name != it
                    name = it
                },
                label = { Text(text = stringResource(MR.strings.name)) },
                supportingText = {
                    val msgRes = if (valueHasChanged && nameAlreadyExists) {
                        MR.strings.error_category_exists
                    } else {
                        MR.strings.information_required_plain
                    }
                    Text(text = stringResource(msgRes))
                },
                isError = valueHasChanged && nameAlreadyExists,
                singleLine = true,
            )
        },
    )

    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
    }
}

@Composable
fun CategoryDeleteDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
    category: String,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(onClick = {
                onDelete()
                onDismissRequest()
            }) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(text = stringResource(MR.strings.delete_category))
        },
        text = {
            Text(text = stringResource(MR.strings.delete_category_confirmation, category))
        },
    )
}

@Composable
fun ChangeCategoryDialog(
    initialSelection: List<CheckboxState<Category>>,
    onDismissRequest: () -> Unit,
    onEditCategories: () -> Unit,
    onConfirm: (List<Long>, List<Long>) -> Unit,
    /** Smart Categories: the suggested collection (pre-ticked when a category of that name exists and nothing is ticked yet). */
    suggestion: eu.kanade.tachiyomi.data.library.SmartCategories.Suggestion? = null,
    /** The book being added (Modern shows the picture-01 "Add to Library" card for it). */
    addingManga: tachiyomi.domain.manga.model.Manga? = null,
) {
    if (addingManga != null && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && initialSelection.isNotEmpty()) {
        ModernAddToLibraryDialog(addingManga, initialSelection, suggestion, onDismissRequest, onEditCategories, onConfirm)
        return
    }
    if (initialSelection.isEmpty()) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = {
                tachiyomi.presentation.core.components.material.TextButton(
                    onClick = {
                        onDismissRequest()
                        onEditCategories()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_edit_categories))
                }
            },
            title = {
                Text(text = stringResource(MR.strings.action_move_category))
            },
            text = {
                Text(text = stringResource(MR.strings.information_empty_category_dialog))
            },
        )
        return
    }
    var selection by remember {
        val nothingTicked = initialSelection.none { it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include }
        val target = suggestion?.let { eu.kanade.tachiyomi.data.library.SmartCategories.findCategory(initialSelection.map { it.value }, it) }
        mutableStateOf(
            if (target != null && nothingTicked) {
                initialSelection.map { cb ->
                    if (cb is CheckboxState.State && !cb.isChecked && cb.value.id == target.id) cb.next() else cb
                }
            } else initialSelection,
        )
    }
    val initialById = remember(initialSelection) {
        initialSelection.associateBy { it.value.id }
    }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            Row {
                tachiyomi.presentation.core.components.material.TextButton(onClick = {
                    onDismissRequest()
                    onEditCategories()
                }) {
                    Text(text = stringResource(MR.strings.action_edit))
                }
                Spacer(modifier = Modifier.weight(1f))
                tachiyomi.presentation.core.components.material.TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
                tachiyomi.presentation.core.components.material.TextButton(
                    onClick = {
                        onDismissRequest()
                        val addIds = selection.filter { current ->
                            val initial = initialById[current.value.id]
                            val currentChecked =
                                current is CheckboxState.State.Checked || current is CheckboxState.TriState.Include
                            val initialChecked =
                                initial is CheckboxState.State.Checked || initial is CheckboxState.TriState.Include
                            currentChecked && !initialChecked
                        }.map { it.value.id }

                        val removeIds = selection.filter { current ->
                            val initial = initialById[current.value.id]
                            val initialChecked =
                                initial is CheckboxState.State.Checked || initial is CheckboxState.TriState.Include
                            val currentExcluded = current is CheckboxState.TriState.Exclude
                            val currentUnchecked = current is CheckboxState.State.None && initialChecked
                            currentExcluded || currentUnchecked
                        }.map { it.value.id }

                        onConfirm(addIds, removeIds)
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_ok))
                }
            }
        },
        title = {
            Text(text = stringResource(MR.strings.action_move_category))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                if (suggestion != null) {
                    Text(
                        text = "Suggested: ${suggestion.label}" +
                            if (initialSelection.none { it.value.name.trim().equals(suggestion.subtype ?: suggestion.primary, true) || it.value.name.trim().equals(suggestion.primary, true) }) " (make a category with that name to use it)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = MaterialTheme.padding.small),
                    )
                }
                selection.forEach { checkbox ->
                    val onChange: (CheckboxState<Category>) -> Unit = {
                        val index = selection.indexOf(it)
                        if (index != -1) {
                            val mutableList = selection.toMutableList()
                            mutableList[index] = it.next()
                            selection = mutableList.toList()
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChange(checkbox) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (checkbox) {
                            is CheckboxState.TriState -> {
                                TriStateCheckbox(
                                    state = checkbox.asToggleableState(),
                                    onClick = { onChange(checkbox) },
                                )
                            }
                            is CheckboxState.State -> {
                                Checkbox(
                                    checked = checkbox.isChecked,
                                    onCheckedChange = { onChange(checkbox) },
                                )
                            }
                        }

                        Text(
                            text = checkbox.value.visualName,
                            modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
                        )
                    }
                }
            }
        },
    )
}


/**
 * Modern "Add to Library" (Final Patch picture 01): the book, the suggested collection, your own
 * categories to tick, Change category / Create collection and Save. Your ticks always win; the
 * suggestion is only pre-ticked when a category of that name exists and nothing else is ticked.
 */
@Composable
private fun ModernAddToLibraryDialog(
    manga: tachiyomi.domain.manga.model.Manga,
    initialSelection: List<CheckboxState<Category>>,
    suggestion: eu.kanade.tachiyomi.data.library.SmartCategories.Suggestion?,
    onDismissRequest: () -> Unit,
    onEditCategories: () -> Unit,
    onConfirm: (List<Long>, List<Long>) -> Unit,
) {
    val amber = androidx.compose.ui.graphics.Color(0xFFFF5C63)
    val text = androidx.compose.ui.graphics.Color(0xFFF5F6F8)
    val muted = androidx.compose.ui.graphics.Color(0xFFB4B5BA)
    val line = androidx.compose.ui.graphics.Color(0xFF313133)
    var ticked by remember {
        val start = initialSelection.filter { it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include }.map { it.value.id }.toSet()
        val target = suggestion?.let { eu.kanade.tachiyomi.data.library.SmartCategories.findCategory(initialSelection.map { c -> c.value }, it) }
        mutableStateOf(if (start.isEmpty() && target != null) setOf(target.id) else start)
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(androidx.compose.ui.graphics.Color(0xFF1C1C1E))
                .border(1.dp, line, shape).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.LibraryAdd, null, tint = amber, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Text("Add to Library", color = text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
                androidx.compose.foundation.layout.Box(
                    Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClickLabel = "Close", onClick = onDismissRequest),
                    contentAlignment = Alignment.Center,
                ) { Text("✕", color = text, fontSize = 18.sp) }
            }
            Spacer(Modifier.height(10.dp))
            Row {
                val cover = remember(manga.id) { tachiyomi.domain.manga.model.MangaCover(manga.id, manga.source, manga.favorite, manga.thumbnailUrl, manga.coverLastModified) }
                coil3.compose.AsyncImage(
                    model = cover, contentDescription = manga.title, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.width(92.dp).height(130.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(manga.title, color = text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 18.sp, maxLines = 3)
                    if (suggestion != null) {
                        Spacer(Modifier.height(10.dp))
                        Text("Suggested:", color = text, fontSize = 14.sp)
                        Row(
                            Modifier.padding(top = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(amber).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(suggestion.label, color = androidx.compose.ui.graphics.Color(0xFF0A0A0B), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 14.sp)
                            Text("  ✦", color = androidx.compose.ui.graphics.Color(0xFF0A0A0B), fontSize = 13.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Categories (manual choice)", color = text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Column(
                Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(max = 220.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .border(1.dp, line, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).verticalScroll(rememberScrollState()),
            ) {
                initialSelection.forEach { cb ->
                    val on = cb.value.id in ticked
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { ticked = if (on) ticked - cb.value.id else ticked + cb.value.id }.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = { ticked = if (on) ticked - cb.value.id else ticked + cb.value.id })
                        Text(cb.value.visualName, color = text, fontSize = 15.sp)
                    }
                }
            }
            listOf("Change category", "Create collection").forEach { label ->
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .border(1.dp, line, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = label) { onDismissRequest(); onEditCategories() }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (label.startsWith("Create")) "＋  $label" else "✎  $label", color = text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("›", color = text, fontSize = 22.sp)
                }
            }
            androidx.compose.foundation.layout.Box(
                Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 52.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp)).background(eu.kanade.presentation.components.mugiMain(amber))
                    .clickable(onClickLabel = "Save") {
                        onDismissRequest()
                        val initial = initialSelection.filter { it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include }.map { it.value.id }.toSet()
                        onConfirm((ticked - initial).toList(), (initial - ticked).toList())
                    },
                contentAlignment = Alignment.Center,
            ) { Text("Save", color = androidx.compose.ui.graphics.Color(0xFF0A0A0B), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 19.sp) }
        }
    }
}
