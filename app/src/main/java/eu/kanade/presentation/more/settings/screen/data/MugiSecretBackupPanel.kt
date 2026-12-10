package eu.kanade.presentation.more.settings.screen.data

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import eu.kanade.tachiyomi.data.backup.MugiSecretBackup
import eu.kanade.tachiyomi.data.backup.MugiSecretBox
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Mode { BACKUP, RESTORE }

/**
 * MugiVerse: encrypted backup of the Secret Library with its own password (Data and storage →
 * Backup). Confirming it's you (screen lock) comes first; the password is never saved.
 */
@Composable
fun MugiSecretBackupPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Pair<Mode, Uri>?>(null) }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) ask = Mode.BACKUP to uri
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) ask = Mode.RESTORE to uri
    }

    var pinThen by remember { mutableStateOf<(() -> Unit)?>(null) }
    pinThen?.let { next -> MugiAppPinDialog(onDismiss = { pinThen = null }, onOk = { pinThen = null; next() }) }

    // the same check as opening the Secret Library: screen lock, then the MugiVerse PIN if one is set
    fun verifiedThen(title: String, block: () -> Unit) {
        val activity = context as? android.app.Activity
        scope.launch {
            val err = if (activity == null) "Unlocking isn't available here." else Vault.authenticateFrom(activity, title)
            if (err != null) status = err else if (Vault.hasAppPin()) pinThen = block else block()
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(
            "Private books are never in the backup above. This makes a separate file, locked with a password " +
                "you choose. If you forget that password, the file can't be opened by anyone, including you.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !busy, onClick = {
                verifiedThen("Back up Secret Library") { createFile.launch("mugiverse-secret-library.mugisec") }
            }) { Text("Back up") }
            OutlinedButton(enabled = !busy, onClick = {
                verifiedThen("Restore Secret Library") { openFile.launch(arrayOf("*/*")) }
            }) { Text("Restore") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
    }

    ask?.let { (mode, uri) ->
        var pw by remember { mutableStateOf("") }
        var pw2 by remember { mutableStateOf("") }
        val ok = if (mode == Mode.BACKUP) pw.length >= MugiSecretBox.MIN_PASSWORD && pw == pw2 else pw.isNotEmpty()
        AlertDialog(
            onDismissRequest = { if (!busy) ask = null },
            title = { Text(if (mode == Mode.BACKUP) "Backup password" else "Enter the backup password") },
            text = {
                Column {
                    if (mode == Mode.BACKUP) {
                        Text(
                            "Use a password you'll remember (at least ${MugiSecretBox.MIN_PASSWORD} characters). " +
                                "It isn't saved, and it can't be reset: without it this backup can't be restored.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    OutlinedTextField(
                        value = pw, onValueChange = { pw = it }, label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    if (mode == Mode.BACKUP) {
                        OutlinedTextField(
                            value = pw2, onValueChange = { pw2 = it }, label = { Text("Repeat password") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = ok && !busy, onClick = {
                    val chars = pw.toCharArray()
                    pw = ""; pw2 = ""
                    ask = null
                    busy = true
                    status = if (mode == Mode.BACKUP) "Sealing…" else "Opening…"
                    scope.launch {
                        status = try {
                            withContext(Dispatchers.IO) {
                                if (mode == Mode.BACKUP) {
                                    val n = MugiSecretBackup.create(context, uri, chars)
                                    "Secret Library backup saved ($n books). Keep the password somewhere safe."
                                } else {
                                    val backup = MugiSecretBackup.read(context, uri, chars)
                                    val r = MugiSecretBackup.restore(context, backup)
                                    buildString {
                                        append("Restored ${r.restored} books into your Secret Library.")
                                        (r.skipped + r.failed).take(5).forEach { append("\n• ").append(it) }
                                    }
                                }
                            }
                        } catch (e: MugiSecretBox.WrongPasswordOrDamaged) {
                            e.message
                        } catch (e: MugiSecretBox.NotASecretBackup) {
                            e.message
                        } catch (e: Exception) {
                            "Didn't work: ${e.message ?: e.javaClass.simpleName}. Nothing was shown in your regular Library."
                        } finally {
                            chars.fill('\u0000')
                            busy = false
                        }
                    }
                }) { Text(if (mode == Mode.BACKUP) "Save" else "Restore") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { ask = null }) { Text("Cancel") } },
        )
    }
}
