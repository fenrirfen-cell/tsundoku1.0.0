package eu.kanade.presentation.more.settings.screen.data

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import eu.kanade.tachiyomi.mugi.MugiProfileData
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.launch

/**
 * MugiVerse: the owner's review of personal data whose profile couldn't be worked out when profiles
 * got their own files. Shown only in the owner profile, after the screen lock (and the MugiVerse PIN if
 * set). Contents are never shown (they may be another profile's Secret Library notes): only the kind
 * and count. An item can only go to a profile that has its book, and never from private to public.
 */
@Composable
fun MugiSetAsidePanel() {
    val context = LocalContext.current
    if (MugiProfileStore.activeId(context) != MugiProfileStore.OWNER_ID) return
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    val count = remember(refresh) { runCatching { MugiProfileData.setAside(context).size }.getOrDefault(0) }
    var open by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var askPin by remember { mutableStateOf(false) }
    if (askPin) MugiAppPinDialog(onDismiss = { askPin = false }, onOk = { askPin = false; open = true })

    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(
            if (count == 0) {
                "Nothing set aside. Personal data from before profiles had their own files has been sorted."
            } else {
                "$count items couldn't be matched to a single profile, so no profile can see them. Review them and choose who they belong to."
            },
            style = MaterialTheme.typography.bodySmall,
        )
        if (count > 0) {
            OutlinedButton(modifier = Modifier.padding(top = 8.dp), onClick = {
                val activity = context as? android.app.Activity
                scope.launch {
                    val err = if (activity == null) "Unlocking isn't available here." else Vault.authenticateFrom(activity, "Review set-aside data")
                    // the same check as the Secret Library: a MugiVerse PIN, if one is set, is asked too
                    if (err != null) status = err else if (Vault.hasAppPin()) askPin = true else open = true
                }
            }) { Text("Review") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
    }

    if (open) {
        val items = remember(refresh) { MugiProfileData.setAside(context) }
        val profiles = remember { MugiProfileStore.profiles(context) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Set-aside data") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (items.isEmpty()) Text("Nothing left to review.")
                    items.forEach { item ->
                        Text(item.kind, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                        Text(item.detail, style = MaterialTheme.typography.bodySmall)
                        Row {
                            if (item.recoverable) {
                                var menu by remember(item.id) { mutableStateOf(false) }
                                TextButton(onClick = { menu = true }) { Text("Give to…") }
                                val allowed = remember(item.id, menu) { if (menu) MugiProfileData.recoverTargets(context, item.id).toSet() else emptySet() }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    if (allowed.isEmpty()) {
                                        DropdownMenuItem(text = { Text("No profile can safely take this") }, onClick = { menu = false })
                                    }
                                    profiles.filter { it.id in allowed }.forEach { p ->
                                        DropdownMenuItem(text = { Text(p.name) }, onClick = {
                                            menu = false
                                            val ok = MugiProfileData.recover(context, item.id, p.id)
                                            status = if (ok) "Given to ${p.name}." else "Not given: ${p.name} already has this, or it isn't safe there. It stays set aside."
                                            refresh++
                                        })
                                    }
                                }
                            } else {
                                TextButton(onClick = {
                                    MugiProfileData.dismissNote(context, item.id)
                                    refresh++
                                }) { Text("Dismiss (no reading data; files stay)") }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
        )
    }
}
