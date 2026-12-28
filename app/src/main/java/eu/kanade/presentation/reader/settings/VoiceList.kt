package eu.kanade.presentation.reader.settings

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import tachiyomi.presentation.core.components.MugiButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.reader.FenrirAccent
import eu.kanade.presentation.reader.FenrirOnAccent
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.tts.NaturalVoices
import tachiyomi.presentation.core.util.collectAsState
import kotlin.math.roundToInt

private const val PHONE_VOICE = "Your phone's voice"

/** The name of the voice that reads now, for the Listen menu. */
@Composable
fun currentVoiceName(preferences: ReaderPreferences): String {
    val context = LocalContext.current
    val natural by preferences.novelTtsNatural.collectAsState()
    val voice by preferences.novelTtsNaturalVoice.collectAsState()
    val state by NaturalVoices.state.collectAsStateWithLifecycle()
    val ready = remember(state) { NaturalVoices.ready(context) }
    return NaturalVoices.all.getOrNull(voice)?.name?.takeIf { natural && ready } ?: PHONE_VOICE
}

/** Listen → Voices: every voice in one list, with the speed under it (owner, Dec 23). */
@Composable
fun VoicesSheet(preferences: ReaderPreferences, onDismissRequest: () -> Unit) {
    val speed by preferences.novelTtsSpeed.collectAsState()
    fun change(by: Int) = preferences.novelTtsSpeed.set((((speed * 10).roundToInt() + by).coerceIn(5, 60)) / 10f)
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Voices", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismissRequest) { Icon(Icons.Outlined.Close, "Close") }
            }
            Column(Modifier.weight(1f, fill = false).heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                VoiceList(preferences)
            }
            HorizontalDivider()
            Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Speed", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { change(-1) }, enabled = speed > 0.5f) { Icon(Icons.Outlined.Remove, "Slower") }
                Text(String.format("%.1fx", speed), Modifier.width(52.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { change(1) }, enabled = speed < 6f) { Icon(Icons.Outlined.Add, "Faster") }
            }
        }
    }
}

/**
 * The phone's own voice first, then the natural ones. The one that's marked is the one that reads: there's no switch
 * besides, and downloading changes nothing until a voice is tapped.
 */
@Composable
internal fun VoiceList(preferences: ReaderPreferences) {
    val context = LocalContext.current
    val state by NaturalVoices.state.collectAsStateWithLifecycle()
    val sampling by NaturalVoices.sampling.collectAsStateWithLifecycle()
    val natural by preferences.novelTtsNatural.collectAsState()
    val picked by preferences.novelTtsNaturalVoice.collectAsState()
    val phoneVoice by preferences.novelTtsVoice.collectAsState()
    val pitch by preferences.novelTtsPitch.collectAsState()
    var choosing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    // the phone's voices, asked once per opening: name to what's shown
    val phoneVoices = remember { mutableStateListOf<Pair<String, String>>() }
    DisposableEffect(Unit) {
        NaturalVoices.refresh(context)
        var tts: TextToSpeech? = null
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val found = runCatching { tts?.voices }.getOrNull().orEmpty()
                    .filter { !it.isNetworkConnectionRequired }
                    .map { it.name to "${it.locale.displayName} (${it.name})" }
                    .distinctBy { it.first }
                    .sortedBy { it.second }
                phoneVoices.clear()
                phoneVoices.add("" to "Your phone's choice")
                phoneVoices.addAll(found)
            }
        }
        onDispose {
            NaturalVoices.stopSample()
            tts.shutdown()
        }
    }

    val ready = state == NaturalVoices.State.Ready
    val naturalReads = natural && ready
    val rounded = RoundedCornerShape(18.dp)

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Title("Came with your phone")
        Row(
            Modifier.fillMaxWidth().clip(rounded)
                .background(if (naturalReads) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f) else FenrirAccent.copy(alpha = 0.13f))
                .border(BorderStroke(1.dp, if (naturalReads) MaterialTheme.colorScheme.outlineVariant else FenrirAccent), rounded),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VoiceRow(
                name = PHONE_VOICE,
                about = phoneVoices.firstOrNull { it.first == phoneVoice && it.first.isNotEmpty() }?.second ?: "The one MugiVerse started with",
                selected = !naturalReads,
                modifier = Modifier.weight(1f),
            ) { preferences.novelTtsNatural.set(false) }
            if (phoneVoices.size > 1) TextButton(onClick = { choosing = true }) { Text("Change", color = FenrirAccent) }
        }
        // the natural voices always keep their own pitch
        if (!naturalReads) Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val tenths = (pitch * 10).roundToInt()
            Text("Pitch", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (tenths != 10) TextButton(onClick = { preferences.novelTtsPitch.set(1f) }) { Text("Reset", color = FenrirAccent) }
            IconButton(onClick = { preferences.novelTtsPitch.set((tenths - 1) / 10f) }, enabled = tenths > 5) { Icon(Icons.Outlined.Remove, "Lower") }
            Text(if (tenths == 10) "Normal" else String.format("%.1fx", pitch), Modifier.width(64.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            IconButton(onClick = { preferences.novelTtsPitch.set((tenths + 1) / 10f) }, enabled = tenths < 20) { Icon(Icons.Outlined.Add, "Higher") }
        }

        // phones with very little memory can't run the natural ones
        if (remember { NaturalVoices.fits(context) }) {
            Title("Natural, sound like a person")
            Download(state, resumed = state == NaturalVoices.State.Absent && NaturalVoices.started(context)) {
                if (!ready) preferences.novelTtsNatural.set(false)
                NaturalVoices.download(context)
            }
            Column(
                Modifier.fillMaxWidth().clip(rounded)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), rounded),
            ) {
                NaturalVoices.all.forEachIndexed { i, voice ->
                    if (i > 0) HorizontalDivider()
                    val on = naturalReads && picked == voice.id
                    Row(
                        Modifier.fillMaxWidth().background(if (on) FenrirAccent.copy(alpha = 0.13f) else Color.Transparent),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VoiceRow(voice.name, voice.about, on, Modifier.weight(1f)) {
                            if (ready) {
                                preferences.novelTtsNaturalVoice.set(voice.id)
                                preferences.novelTtsNatural.set(true)
                                // last, so that a chapter waiting for the sample goes on in the new voice
                                NaturalVoices.stopSample()
                            } else {
                                // not here yet: let it be heard at least
                                NaturalVoices.sample(context, voice.id)
                            }
                        }
                        IconButton(onClick = { NaturalVoices.sample(context, voice.id) }, modifier = Modifier.size(56.dp)) {
                            if (sampling == voice.id) {
                                Icon(Icons.Outlined.Stop, "Stop ${voice.name}", tint = FenrirAccent)
                            } else {
                                Icon(Icons.Outlined.PlayArrow, "Hear ${voice.name}", tint = FenrirAccent)
                            }
                        }
                    }
                }
            }
            Text(
                "Chinese novels are always read by your phone's voice.",
                Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (ready) TextButton(onClick = { deleting = true }) { Text("Delete natural voices", color = MaterialTheme.colorScheme.error) }
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Your phone's voices") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(phoneVoices, key = { it.first }) { (name, shown) ->
                        VoiceRow(shown, null, phoneVoice == name, Modifier.fillMaxWidth()) {
                            preferences.novelTtsVoice.set(name)
                            preferences.novelTtsNatural.set(false)
                            choosing = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("Close") } },
        )
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete natural voices?") },
            text = { Text("This frees about 145 MB. Your phone's voice reads from then on, and you can download them again.") },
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
}

@Composable
private fun Title(text: String) = Text(
    text,
    Modifier.padding(start = 8.dp, top = 10.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun VoiceRow(name: String, about: String?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 58.dp).padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = FenrirAccent))
        Column(Modifier.padding(start = 14.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (about != null) FontWeight.SemiBold else null)
            if (about != null) {
                Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Download(state: NaturalVoices.State, resumed: Boolean, onStart: () -> Unit) {
    when (state) {
        NaturalVoices.State.Ready -> Unit
        NaturalVoices.State.Absent -> Button(
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(bottom = 10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = eu.kanade.presentation.components.mugiMain(FenrirAccent), contentColor = FenrirOnAccent),
        ) { Text(if (resumed) "Carry on downloading" else "Download all ten (${NaturalVoices.DOWNLOAD_MB} MB)") }
        is NaturalVoices.State.Downloading -> Column(Modifier.padding(horizontal = 8.dp)) {
            LinearProgressIndicator(progress = { state.part }, modifier = Modifier.fillMaxWidth(), color = FenrirAccent)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Downloading, ${(state.part * 100).toInt()}%", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = NaturalVoices::cancel) { Text("Stop", color = FenrirAccent) }
            }
        }
        NaturalVoices.State.Unpacking -> Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = FenrirAccent)
            Text("Almost ready. This can take a minute.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
        is NaturalVoices.State.Failed -> Column(Modifier.padding(horizontal = 8.dp)) {
            Text(state.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onStart) { Text("Try again", color = FenrirAccent) }
        }
    }
}
