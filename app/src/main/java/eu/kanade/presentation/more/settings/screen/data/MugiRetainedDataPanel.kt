package eu.kanade.presentation.more.settings.screen.data

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import eu.kanade.tachiyomi.mugi.MugiRetainedData
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MugiVerse: the owner's view of data removed profiles left on this phone (downloads, automatic backups, app files).
 * Owner profile only, after the screen lock (and the MugiVerse PIN if set). Only sizes are shown; each removed profile's
 * data is freed separately, after a confirmation. Existing profiles are never listed.
 */
@Composable
fun MugiRetainedDataPanel() {
    val context = LocalContext.current
    if (MugiProfileStore.activeId(context) != MugiProfileStore.OWNER_ID) return
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<MugiRetainedData.Retained>?>(null) }
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<MugiRetainedData.Retained?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var askPin by remember { mutableStateOf(false) }
    if (askPin) MugiAppPinDialog(onDismiss = { askPin = false }, onOk = { askPin = false; open = true })
    androidx.compose.runtime.LaunchedEffect(refresh) {
        items = withContext(Dispatchers.IO) { runCatching { MugiRetainedData.list(context) }.getOrDefault(emptyList()) }
    }
    fun mb(b: Long) = if (b <= 0) "0 MB" else "%.1f MB".format(b / 1_048_576.0)

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        val list = items
        Text(
            when {
                list == null -> "Checking…"
                list.isEmpty() -> "No removed profile left data on this phone."
                else -> "${list.size} removed ${if (list.size == 1) "profile" else "profiles"} left data here (downloads, automatic backups, settings). Nothing is shown or deleted until you review it."
            },
            style = MaterialTheme.typography.bodySmall,
        )
        if (!list.isNullOrEmpty()) {
            OutlinedButton(modifier = Modifier.padding(top = 8.dp), onClick = {
                val activity = context as? android.app.Activity
                scope.launch {
                    val err = if (activity == null) "Unlocking isn't available here." else Vault.authenticateFrom(activity, "Review removed profiles' data")
                    if (err != null) status = err else if (Vault.hasAppPin()) askPin = true else open = true
                }
            }) { Text("Review") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
    }

    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Removed profiles' data") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val list = items.orEmpty()
                if (list.isEmpty()) Text("Nothing left.")
                list.forEachIndexed { i, r ->
                    Text("Removed profile ${i + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    Text(
                        "Downloads ${mb(r.downloadsBytes)} · automatic backups ${mb(r.backupsBytes)} · ${r.appFiles} settings / database files",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = { confirm = r }) { Text("Free this space…") }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
    )

    confirm?.let { r ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Delete this removed profile's data?") },
            text = { Text("Its downloads (${mb(r.downloadsBytes)}), automatic backups (${mb(r.backupsBytes)}) and remaining settings are deleted from this phone. This can't be undone. Other profiles aren't affected.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { MugiRetainedData.free(context, r.profileId) }
                        status = if (ok) "Freed." else "Not deleted: this data no longer belongs to a removed profile."
                        refresh++
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep") } },
        )
    }
}
