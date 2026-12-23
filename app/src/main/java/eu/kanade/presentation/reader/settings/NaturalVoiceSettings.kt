package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.tts.NaturalVoices
import tachiyomi.presentation.core.util.collectAsState

/**
 * Natural voices: hear them, download them, pick one, switch them off, delete them. True when they're the ones
 * reading, so the phone's own voice list can step aside.
 */
@Composable
internal fun NaturalVoiceSettings(preferences: ReaderPreferences): Boolean {
    val context = LocalContext.current
    val fits = remember { NaturalVoices.fits(context) }
    if (!fits) return false

    val state by NaturalVoices.state.collectAsStateWithLifecycle()
    val sampling by NaturalVoices.sampling.collectAsStateWithLifecycle()
    val on by preferences.novelTtsNatural.collectAsState()
    val picked by preferences.novelTtsNaturalVoice.collectAsState()
    var deleting by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        NaturalVoices.refresh(context)
        onDispose { NaturalVoices.stopSample() }
    }

    val ready = state == NaturalVoices.State.Ready
    val start = {
        // on as soon as they're there
        preferences.novelTtsNatural.set(true)
        NaturalVoices.download(context)
    }

    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .then(
                    if (ready) Modifier.toggleable(on, role = Role.Switch) { preferences.novelTtsNatural.set(it) } else Modifier,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Natural voices", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (ready && !on) "Off: your phone's own voice reads." else "They sound like a person and work offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (ready) Switch(checked = on, onCheckedChange = null)
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            when (val s = state) {
                NaturalVoices.State.Absent -> Button(onClick = start) {
                    Text(if (NaturalVoices.started(context)) "Carry on downloading" else "Download (${NaturalVoices.DOWNLOAD_MB} MB)")
                }
                is NaturalVoices.State.Downloading -> {
                    LinearProgressIndicator(progress = { s.part }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Downloading, ${(s.part * 100).toInt()}%", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = NaturalVoices::cancel) { Text("Stop") }
                    }
                }
                NaturalVoices.State.Unpacking -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Text("Almost ready. This can take a minute.", style = MaterialTheme.typography.bodyMedium)
                }
                is NaturalVoices.State.Failed -> {
                    Text(s.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = start) { Text("Try again") }
                }
                NaturalVoices.State.Ready -> Unit
            }
        }

        if (!ready || on) {
            Text(
                if (ready) "Tap a name to use it, or play to hear it." else "Play one to hear it first.",
                Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NaturalVoices.all.forEach { voice ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = picked == voice.id, role = Role.RadioButton) { preferences.novelTtsNaturalVoice.set(voice.id) }
                        .heightIn(min = 52.dp)
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = picked == voice.id, onClick = null)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(voice.name, style = MaterialTheme.typography.bodyLarge)
                        Text(voice.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { NaturalVoices.sample(context, voice.id) }) {
                        if (sampling == voice.id) {
                            Icon(Icons.Outlined.Stop, "Stop ${voice.name}")
                        } else {
                            Icon(Icons.Outlined.PlayArrow, "Hear ${voice.name}")
                        }
                    }
                }
            }
            Text(
                "Chinese novels are read by your phone's own voice.",
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (ready) {
            TextButton(onClick = { deleting = true }, modifier = Modifier.padding(horizontal = 4.dp)) { Text("Delete natural voices") }
        }
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete natural voices?") },
            text = { Text("This frees about 145 MB. Your phone's own voice reads from then on, and you can download them again.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    preferences.novelTtsNatural.set(false)
                    NaturalVoices.delete(context)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep") } },
        )
    }
    return ready && on
}
