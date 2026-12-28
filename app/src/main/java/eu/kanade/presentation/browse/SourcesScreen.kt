package eu.kanade.presentation.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import tachiyomi.presentation.core.components.MugiCheckbox as Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import eu.kanade.presentation.browse.components.BaseSourceItem
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.ui.browse.source.SourcesViewModel
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSourceViewModel.Listing
import eu.kanade.tachiyomi.util.system.LocaleHelper
import tachiyomi.domain.source.model.Pin
import tachiyomi.domain.source.model.Source
import tachiyomi.i18n.MR
import tachiyomi.i18n.novel.TDMR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.components.material.topSmallPaddingValues
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.theme.header
import tachiyomi.presentation.core.util.plus
import tachiyomi.source.local.isLocal

@Composable
fun SourcesScreen(
    state: SourcesViewModel.State,
    contentPadding: PaddingValues,
    onClickItem: (Source, Listing) -> Unit,
    onClickPin: (Source) -> Unit,
    onLongClickPin: (Source) -> Unit,
    onRemoveFromGroup: (Source, String) -> Unit,
    onLongClickItem: (Source) -> Unit,
    novelSide: Boolean = false,
) {
    when {
        state.isLoading -> LoadingScreen(Modifier.padding(contentPadding))
        state.isEmpty -> EmptyScreen(
            stringRes = MR.strings.source_empty_screen,
            modifier = Modifier.padding(contentPadding),
        )
        else -> {
            // Fenrir: "Continue browsing" card + compact pinned grid instead of the plain lists.
            val open: (Source, Listing) -> Unit = { source, listing ->
                FenrirPinPrefs.recordUse(source.id)
                onClickItem(source, listing)
            }
            val pinOrder by FenrirPinPrefs.orderFlow().collectAsState()
            val lastUsed = remember(state.items) {
                state.items.firstNotNullOfOrNull { (it as? SourceUiModel.Item)?.source?.takeIf { s -> s.isUsedLast } }
            }
            val pinnedRaw = remember(state.items) {
                state.items.mapNotNull { m ->
                    (m as? SourceUiModel.Item)?.takeIf { it.sectionKey.isEmpty() && !it.source.isUsedLast && Pin.Actual in it.source.pin }?.source
                }
            }
            val pinned = remember(pinnedRaw, pinOrder) { FenrirPinPrefs.sorted(pinnedRaw, pinOrder) }
            val rest = remember(state.items) {
                state.items.filter { m ->
                    when (m) {
                        is SourceUiModel.Header -> m.isGroup || (m.language != "pinned" && m.language != "last_used")
                        is SourceUiModel.Item -> m.sectionKey.isNotEmpty() || (!m.source.isUsedLast && Pin.Actual !in m.source.pin)
                    }
                }
            }
            val unpinned = remember(state.items) {
                state.items.mapNotNull { (it as? SourceUiModel.Item)?.source }
                    .filter { !it.isUsedLast && Pin.Pinned !in it.pin }
                    .distinctBy { it.id }
            }
            var editOrder by remember { mutableStateOf(false) }
            var addPin by remember { mutableStateOf(false) }
            val statusOf = rememberMugiSourceStatus()
            if (editOrder) FenrirPinOrderDialog(pinned = pinned, onDismiss = { editOrder = false })
            if (addPin) FenrirAddPinDialog(unpinned = unpinned, onPin = { onClickPin(it) }, onDismiss = { addPin = false })

            ScrollbarLazyColumn(
                contentPadding = contentPadding + topSmallPaddingValues,
            ) {
                item(key = "fenrir-mybooks", contentType = "mybooks") {
                    eu.kanade.presentation.library.components.FenrirMyBooksCard()
                }
                if (lastUsed != null) {
                    item(key = "fenrir-continue", contentType = "continue") {
                        FenrirContinueBrowsingCard(lastUsed, onOpen = { open(lastUsed, Listing.Popular) })
                    }
                }
                item(key = "fenrir-check", contentType = "check") {
                    val allSources = remember(state.items) {
                        state.items.mapNotNull { (it as? SourceUiModel.Item)?.source }.distinctBy { it.id }
                    }
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                        // Modern: compact health summary (counts, last check, refresh) from the existing checks
                        LaunchedEffect(Unit) { FenrirReadHealth.checkIfDue() }
                        MugiSourceHealthLine(allSources.map { it.id }, "Sources health", Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    } else {
                        FenrirCheckSourcesCard(allSources)
                    }
                }
                item(key = "fenrir-pinned", contentType = "pinned") {
                    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && pinned.isNotEmpty()) {
                        // one wide card each, so every name fits (owner-approved mockup, Dec 24)
                        Column(Modifier.fillMaxWidth()) {
                            eu.kanade.presentation.components.MugiPart("Pinned") {
                                eu.kanade.presentation.components.MugiWordButton("Edit order") { editOrder = true }
                                eu.kanade.presentation.components.MugiWordButton("+ Pin") { addPin = true }
                            }
                            pinned.forEach { source ->
                                MugiSourceGlow(
                                    source, statusOf(source.id), onClick = { open(source, Listing.Popular) }, onLongClick = { onLongClickItem(source) },
                                    end = if (source.supportsLatest) ({ eu.kanade.presentation.components.MugiWordPill("Latest") { open(source, Listing.Latest) } }) else null,
                                )
                            }
                        }
                    } else if (mugi && pinned.isNotEmpty()) {
                        // MugiVerse: two-column walnut cards with the real logo, Latest and a chevron
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Pinned", color = eu.kanade.presentation.components.MugiBrowse.Secondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text(
                                    "Edit order",
                                    color = eu.kanade.presentation.components.MugiBrowse.Gold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.clickable { editOrder = true }.padding(horizontal = 8.dp, vertical = 12.dp),
                                )
                                Text(
                                    "+ Pin",
                                    color = eu.kanade.presentation.components.MugiBrowse.Gold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.clickable { addPin = true }.padding(horizontal = 8.dp, vertical = 12.dp),
                                )
                            }
                            eu.kanade.presentation.components.MugiSourceGrid(pinned) { source, m ->
                                eu.kanade.presentation.components.MugiSourceCard(
                                    name = source.name,
                                    logo = { eu.kanade.presentation.browse.components.SourceIcon(source = source) },
                                    onClick = { open(source, Listing.Popular) },
                                    onLongClick = { onLongClickItem(source) },
                                    onLatest = if (source.supportsLatest) {
                                        { open(source, Listing.Latest) }
                                    } else {
                                        null
                                    },
                                    statusDot = fenrirReadHealthColor(source.id),
                                    modifier = m,
                                )
                            }
                        }
                    } else if (pinned.isNotEmpty()) {
                        FenrirPinnedGrid(
                            sources = pinned,
                            onPopular = { open(it, Listing.Popular) },
                            onLatest = { open(it, Listing.Latest) },
                            onLongClick = onLongClickItem,
                            onEditOrder = { editOrder = true },
                            onAddPin = { addPin = true },
                        )
                    } else {
                        Text(
                            "+ Pin your favourite sources",
                            color = if (mugi) eu.kanade.presentation.components.MugiBrowse.Gold else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .clickable { addPin = true }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
                items(
                    items = rest,
                    contentType = {
                        when (it) {
                            is SourceUiModel.Header -> "header"
                            is SourceUiModel.Item -> "item"
                        }
                    },
                    key = {
                        when (it) {
                            is SourceUiModel.Header -> it.hashCode()
                            is SourceUiModel.Item -> "source-${it.sectionKey}-${it.source.key()}"
                        }
                    },
                ) { model ->
                    when (model) {
                        is SourceUiModel.Header -> if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                            val context = LocalContext.current
                            eu.kanade.presentation.components.MugiBrowseHeading(
                                title = if (model.isGroup) model.language else LocaleHelper.getSourceDisplayName(model.language, context),
                                modifier = Modifier.animateItem(),
                            )
                        } else {
                            SourceHeader(
                                modifier = Modifier.animateItem(),
                                language = model.language,
                                isGroup = model.isGroup,
                            )
                        }
                        is SourceUiModel.Item -> if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                            MugiSourceItem(
                                modifier = Modifier.animateItem(),
                                status = statusOf(model.source.id),
                                source = model.source,
                                hasDefaultPreset = model.hasDefaultPreset,
                                groupSection = model.sectionKey.ifEmpty { null },
                                onClickItem = open,
                                onLongClickItem = onLongClickItem,
                                onClickPin = onClickPin,
                                onLongClickPin = onLongClickPin,
                                onRemoveFromGroup = onRemoveFromGroup,
                            )
                        } else SourceItem(
                            modifier = Modifier.animateItem(),
                            source = model.source,
                            hasDefaultPreset = model.hasDefaultPreset,
                            groupSection = model.sectionKey.ifEmpty { null },
                            onClickItem = open,
                            onLongClickItem = onLongClickItem,
                            onClickPin = onClickPin,
                            onLongClickPin = onLongClickPin,
                            onRemoveFromGroup = onRemoveFromGroup,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceHeader(
    language: String,
    modifier: Modifier = Modifier,
    isGroup: Boolean = false,
) {
    val context = LocalContext.current
    Text(
        text = if (isGroup) language else LocaleHelper.getSourceDisplayName(language, context),
        modifier = modifier
            .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small),
        style = MaterialTheme.typography.header,
    )
}

@Composable
private fun MugiSourceItem(
    source: Source,
    status: MugiSourceStatusUi.Ui,
    hasDefaultPreset: Boolean,
    groupSection: String?,
    onClickItem: (Source, Listing) -> Unit,
    onLongClickItem: (Source) -> Unit,
    onClickPin: (Source) -> Unit,
    onLongClickPin: (Source) -> Unit,
    onRemoveFromGroup: (Source, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        // Latest stays one tap away inside the source (its Popular / Latest switch), so these rows stay calm
        MugiSourceGlow(source, status, onClick = { onClickItem(source, Listing.Popular) }, onLongClick = { onLongClickItem(source) }, modifier = modifier) {
            if (hasDefaultPreset) eu.kanade.presentation.components.MugiRoundButton(Icons.Outlined.FilterList, stringResource(MR.strings.action_filter)) {
                onClickItem(source, Listing.Search(query = null, filters = FilterList()))
            }
            SourcePinButton(source, groupSection, onClickPin, onLongClickPin, onRemoveFromGroup)
        }
        return
    }
    eu.kanade.presentation.components.MugiSourceRow(
        name = source.visualName,
        logo = { eu.kanade.presentation.browse.components.SourceIcon(source = source) },
        onClick = { onClickItem(source, Listing.Popular) },
        onLongClick = { onLongClickItem(source) },
        onLatest = if (source.supportsLatest) {
            { onClickItem(source, Listing.Latest) }
        } else {
            null
        },
        modifier = modifier,
    ) {
        if (hasDefaultPreset) {
            IconButton(onClick = { onClickItem(source, Listing.Search(query = null, filters = FilterList())) }) {
                Icon(
                    imageVector = Icons.Outlined.FilterList,
                    tint = eu.kanade.presentation.components.MugiBrowse.Gold,
                    contentDescription = stringResource(MR.strings.action_filter),
                )
            }
        }
        SourcePinButton(
            source = source,
            groupSection = groupSection,
            onClickPin = onClickPin,
            onLongClickPin = onLongClickPin,
            onRemoveFromGroup = onRemoveFromGroup,
        )
    }
}

@Composable
private fun SourceItem(
    source: Source,
    hasDefaultPreset: Boolean,
    groupSection: String?,
    onClickItem: (Source, Listing) -> Unit,
    onLongClickItem: (Source) -> Unit,
    onClickPin: (Source) -> Unit,
    onLongClickPin: (Source) -> Unit,
    onRemoveFromGroup: (Source, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BaseSourceItem(
        modifier = modifier,
        source = source,
        onClickItem = { onClickItem(source, Listing.Popular) },
        onLongClickItem = { onLongClickItem(source) },
        action = {
            if (hasDefaultPreset) {
                IconButton(onClick = { onClickItem(source, Listing.Search(query = null, filters = FilterList())) }) {
                    Icon(
                        imageVector = Icons.Outlined.FilterList,
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = stringResource(MR.strings.action_filter),
                    )
                }
            }
            if (source.supportsLatest) {
                TextButton(onClick = { onClickItem(source, Listing.Latest) }) {
                    Text(
                        text = stringResource(MR.strings.latest),
                        style = LocalTextStyle.current.copy(
                            color = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
            SourcePinButton(
                source = source,
                groupSection = groupSection,
                onClickPin = onClickPin,
                onLongClickPin = onLongClickPin,
                onRemoveFromGroup = onRemoveFromGroup,
            )
        },
    )
}

@Composable
private fun SourcePinButton(
    source: Source,
    groupSection: String?,
    onClickPin: (Source) -> Unit,
    onLongClickPin: (Source) -> Unit,
    onRemoveFromGroup: (Source, String) -> Unit,
) {
    val isPinned = Pin.Pinned in source.pin
    val isInGroup = source.pinnedGroups.isNotEmpty()
    val showGroupIcon = groupSection != null || (isInGroup && !isPinned)

    val icon = when {
        showGroupIcon -> Icons.AutoMirrored.Filled.Label
        isPinned -> Icons.Filled.PushPin
        else -> Icons.Outlined.PushPin
    }
    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
    val tint = when {
        showGroupIcon -> if (mugi) eu.kanade.presentation.components.MugiBrowse.GoldLight else MaterialTheme.colorScheme.secondary
        isPinned -> if (mugi) eu.kanade.presentation.components.MugiBrowse.Gold else MaterialTheme.colorScheme.primary
        mugi -> eu.kanade.presentation.components.MugiBrowse.Ivory.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = SECONDARY_ALPHA)
    }
    val description = when {
        groupSection != null -> MR.strings.action_remove
        showGroupIcon -> TDMR.strings.action_pin_groups
        isPinned -> MR.strings.action_unpin
        else -> MR.strings.action_pin
    }
    // In a group section: remove from that group; grouped elsewhere: open dialog; else: toggle pin.
    val onClick: () -> Unit = when {
        groupSection != null -> {
            { onRemoveFromGroup(source, groupSection) }
        }
        showGroupIcon -> {
            { onLongClickPin(source) }
        }
        else -> {
            { onClickPin(source) }
        }
    }

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { onLongClickPin(source) },
                role = androidx.compose.ui.semantics.Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 24.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            tint = tint,
            contentDescription = stringResource(description),
        )
    }
}

@Composable
fun SourceOptionsDialog(
    source: Source,
    onClickPin: () -> Unit,
    onClickPinGroups: () -> Unit,
    onClickDisable: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        title = {
            Text(text = source.visualName)
        },
        text = {
            Column {
                val textId = if (Pin.Pinned in source.pin) MR.strings.action_unpin else MR.strings.action_pin
                Text(
                    text = stringResource(textId),
                    modifier = Modifier
                        .clickable(onClick = onClickPin)
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                )
                Text(
                    text = stringResource(TDMR.strings.action_pin_groups),
                    modifier = Modifier
                        .clickable(onClick = onClickPinGroups)
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                )
                if (!source.isLocal()) {
                    Text(
                        text = stringResource(MR.strings.action_disable),
                        modifier = Modifier
                            .clickable(onClick = onClickDisable)
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                    )
                }
            }
        },
        onDismissRequest = onDismiss,
        confirmButton = {},
    )
}

@Composable
fun SourcePinGroupsDialog(
    source: Source,
    pinGroups: Pair<List<String>, List<Boolean>>,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val (initialGroups, initialSelections) = pinGroups
    val groups = remember {
        mutableStateListOf<String>().apply { addAll(initialGroups) }
    }
    val selectedIndices = remember {
        mutableStateListOf<Boolean>().apply { addAll(initialSelections) }
    }
    var pinned by remember { mutableStateOf(isPinned) }
    var newGroupName by remember { mutableStateOf("") }
    var createNewGroup by remember { mutableStateOf(false) }
    var groupPendingDelete by remember { mutableStateOf<String?>(null) }

    groupPendingDelete?.let { group ->
        AlertDialog(
            onDismissRequest = { groupPendingDelete = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGroup(group)
                        val index = groups.indexOf(group)
                        if (index != -1) {
                            groups.removeAt(index)
                            selectedIndices.removeAt(index)
                        }
                        groupPendingDelete = null
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { groupPendingDelete = null }) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
            title = {
                Text(text = stringResource(TDMR.strings.delete_pin_group))
            },
            text = {
                Text(text = stringResource(TDMR.strings.delete_pin_group_confirmation, group))
            },
        )
    }

    AlertDialog(
        title = {
            Column {
                Text(text = source.visualName)
                Text(
                    text = stringResource(TDMR.strings.action_pin_groups),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            pinned = !pinned
                            onTogglePin()
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = null,
                        tint = if (pinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = stringResource(if (pinned) MR.strings.action_unpin else MR.strings.action_pin),
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                groups.forEachIndexed { index, group ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIndices[index] = !selectedIndices[index]
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = selectedIndices[index],
                            onCheckedChange = null,
                        )
                        Text(
                            text = group,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                        )
                        IconButton(
                            onClick = { groupPendingDelete = group },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(MR.strings.action_delete),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { createNewGroup = !createNewGroup }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = createNewGroup,
                        onCheckedChange = null,
                    )
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = {
                            val sanitized = it.replace("|", "")
                            newGroupName = sanitized
                            createNewGroup = sanitized.isNotBlank()
                        },
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .fillMaxWidth(),
                        placeholder = { Text(text = stringResource(TDMR.strings.action_add_pin_group)) },
                        singleLine = true,
                    )
                }
            }
        },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val finalGroups = groups
                        .filterIndexed { index, _ -> selectedIndices[index] }
                        .toMutableSet()

                    if (createNewGroup && newGroupName.isNotBlank()) {
                        finalGroups.add(newGroupName.trim())
                    }
                    onConfirm(finalGroups)
                },
            ) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}

sealed interface SourceUiModel {
    data class Item(
        val source: Source,
        val sectionKey: String = "",
        val hasDefaultPreset: Boolean = false,
    ) : SourceUiModel
    data class Header(
        val language: String,
        val isGroup: Boolean = false,
    ) : SourceUiModel
}
