package eu.kanade.presentation.more.settings.screen.data

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.backup.MugiProfilesBackup
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun age(at: Long): String {
    if (at <= 0) return "no backup yet: open that profile and back it up"
    val h = (System.currentTimeMillis() - at) / 3_600_000
    return when {
        h < 1 -> "backed up just now"
        h < 48 -> "backed up $h h ago"
        else -> "backed up ${h / 24} days ago"
    }
}

/**
 * MugiVerse: owner-only backup and restore of every profile in one file. Ordinary data only; the
 * Secret Library stays in its own encrypted backup. Confirming it's the owner (screen lock) first.
 */
@Composable
fun MugiProfilesBackupPanel() {
    val context = LocalContext.current
    if (MugiProfileStore.activeId(context) != MugiProfileStore.OWNER_ID) return
    if (MugiProfileStore.profiles(context).size < 2) return
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showPlan by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = true
        status = "Backing up…"
        scope.launch {
            status = try {
                val parts = withContext(Dispatchers.IO) { MugiProfilesBackup.create(context, uri) }
                "Saved ${parts.size} profiles: " + parts.joinToString { it.name }
            } catch (e: Exception) {
                "Didn't work: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }

    fun owner(title: String, block: () -> Unit) {
        val activity = context as? android.app.Activity
        scope.launch {
            val err = if (activity == null) "Unlocking isn't available here." else Vault.authenticateFrom(activity, title)
            if (err == null) block() else status = err
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(
            "One file with every profile's ordinary backup, each restored to its own profile. Secret Library books, " +
                "PINs, the recovery code and account credentials are never included.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !busy, onClick = { owner("Back up all profiles") { showPlan = true } }) { Text("Back up") }
            OutlinedButton(enabled = !busy, onClick = { owner("Restore all profiles") { openFile.launch(arrayOf("*/*")) } }) { Text("Restore") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
    }

    if (showPlan) {
        val plan = remember { MugiProfilesBackup.plan(context) }
        AlertDialog(
            onDismissRequest = { showPlan = false },
            title = { Text("Back up all profiles") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    plan.forEach { p ->
                        val active = p.profileId == MugiProfileStore.activeId(context)
                        Text("${p.name}: " + if (active) "backed up now" else age(p.takenAt), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "Other profiles are included from their own newest backup.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showPlan = false
                    createFile.launch("mugiverse-all-profiles.${MugiProfilesBackup.EXTENSION}")
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPlan = false }) { Text("Cancel") } },
        )
    }

    restoreUri?.let { uri ->
        val parts = remember(uri) { runCatching { MugiProfilesBackup.read(context, uri) } }
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore all profiles?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    parts.onSuccess { list ->
                        list.forEach { Text("${it.name}: ${age(it.takenAt)}", style = MaterialTheme.typography.bodySmall) }
                        Text(
                            "Each part goes back to its own profile (new profiles are created without a PIN). " +
                                "Restoring adds to each library and never removes anything.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }.onFailure { Text(it.message ?: "Couldn't read this file.", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                if (parts.isSuccess) {
                    TextButton(onClick = {
                        restoreUri = null
                        busy = true
                        scope.launch {
                            status = try {
                                withContext(Dispatchers.IO) { MugiProfilesBackup.restore(context, uri) }.joinToString("\n")
                            } catch (e: Exception) {
                                "Didn't finish: ${e.message ?: e.javaClass.simpleName}. No existing data was removed."
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text("Restore") }
                }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }
}
