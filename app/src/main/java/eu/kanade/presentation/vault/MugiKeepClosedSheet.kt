package eu.kanade.presentation.vault

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiMenuLine
import eu.kanade.presentation.components.MugiMenuRow
import eu.kanade.presentation.components.MugiScreenColors
import eu.kanade.tachiyomi.vault.KeepClosed
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.launch

/** Keep closed can be opened from Updates, History, Calendar and Settings; there is one sheet for all of them. */
object MugiKeepClosed {
    val showing = mutableStateOf(false)
}

private val White = Color(0xFFF5F6F8)
private val Quiet = Color(0xFFB4B5BA)

/** The last lines of the ⋯ menu on New, History and Calendar. */
@Composable
internal fun MugiKeepClosedRows(close: () -> Unit) {
    val choice by Vault.keepClosed.collectAsState()
    MugiMenuLine()
    MugiMenuRow("Keep closed", Icons.Outlined.VisibilityOff, on = choice.what != KeepClosed.What.OFF) { close(); MugiKeepClosed.showing.value = true }
    if (choice.what != KeepClosed.What.OFF) MugiMenuRow("Close now", Icons.Outlined.Lock) { close(); Vault.closeNow() }
}

private fun Context.fragmentActivity(): FragmentActivity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<FragmentActivity>().firstOrNull()

private enum class Step { PICK, CHECK, NEW_PIN }

/** What stays closed and how it opens (owner-approved Dec 28, "A with b"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiKeepClosedSheet() {
    if (!MugiKeepClosed.showing.value) return
    val now by Vault.keepClosed.collectAsState()
    var what by remember { mutableStateOf(now.what) }
    var how by remember { mutableStateOf(now.how) }
    var step by remember { mutableStateOf(Step.PICK) }
    var problem by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val leave: () -> Unit = { MugiKeepClosed.showing.value = false }
    val next = KeepClosed.Choice(what, how)
    val save: () -> Unit = {
        // a PIN chosen here is the app's own one from now on
        if (next.what != KeepClosed.What.OFF && next.how == KeepClosed.How.PIN && now.how != KeepClosed.How.PIN && Vault.hasAppPin()) {
            Vault.setVerifyMethod(Vault.VerifyMethod.APP_PIN)
        }
        Vault.setKeepClosed(next)
        leave()
    }
    val afterCheck: () -> Unit = {
        val needsPin = next.what != KeepClosed.What.OFF && next.how == KeepClosed.How.PIN && now.how != KeepClosed.How.PIN && !Vault.hasAppPin()
        if (needsPin) step = Step.NEW_PIN else save()
    }
    val withPhone: () -> Unit = {
        context.fragmentActivity()?.let { a ->
            scope.launch {
                val err = Vault.authenticate(a, "Change Keep closed")
                if (err == null) afterCheck() else { problem = err; step = Step.PICK }
            }
        }
    }
    if (step == Step.CHECK) {
        MugiPinSheet(onDismiss = { step = Step.PICK }, onRight = { step = Step.PICK; afterCheck() }, onPhone = withPhone)
        return
    }
    ModalBottomSheet(
        onDismissRequest = leave, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = White,
    ) {
        if (step == Step.NEW_PIN) {
            NewPin(onDone = { pin -> if (Vault.setAppPin(pin)) save() }, onCancel = { step = Step.PICK })
            return@ModalBottomSheet
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x12FFFFFF)).border(1.dp, Color(0x24FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = White, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.padding(start = 13.dp)) {
                    Text("Keep closed", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Hide what you read from others", color = Quiet, fontSize = 13.5.sp)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WhatTile("Off", listOf(Icons.Filled.Visibility), what == KeepClosed.What.OFF, Modifier.weight(1f)) { what = KeepClosed.What.OFF }
                WhatTile("Only Updates", listOf(Icons.Filled.Notifications), what == KeepClosed.What.UPDATES, Modifier.weight(1f)) { what = KeepClosed.What.UPDATES }
                WhatTile("Library and Updates", listOf(Icons.AutoMirrored.Filled.MenuBook, Icons.Filled.Notifications), what == KeepClosed.What.LIBRARY_AND_UPDATES, Modifier.weight(1f)) {
                    what = KeepClosed.What.LIBRARY_AND_UPDATES
                }
            }
            if (what != KeepClosed.What.OFF) {
                val bar = RoundedCornerShape(50)
                Row(Modifier.fillMaxWidth().padding(top = 14.dp).background(Color(0xFF0F1011), bar).border(1.dp, Color(0x14FFFFFF), bar).padding(4.dp)) {
                    HowPart("One tap", Icons.Filled.TouchApp, how == KeepClosed.How.TAP, Modifier.weight(1f)) { how = KeepClosed.How.TAP }
                    HowPart("PIN", Icons.Filled.Lock, how == KeepClosed.How.PIN, Modifier.weight(1f)) { how = KeepClosed.How.PIN }
                }
            }
            Text(
                problem ?: sentence(what, how), color = if (problem != null) Color(0xFFFF8A8F) else Quiet, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Box(
                Modifier.fillMaxWidth().padding(top = 18.dp).heightIn(min = 50.dp).clip(CircleShape).background(White).clickable(role = Role.Button) {
                    problem = null
                    when {
                        next == now -> leave()
                        !KeepClosed.asksBeforeChange(now, next, justVerified = false) -> afterCheck()
                        Vault.verifyMethod.value == Vault.VerifyMethod.APP_PIN && Vault.hasAppPin() -> step = Step.CHECK
                        else -> withPhone()
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Text("Save", color = Color(0xFF17171A), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

private fun sentence(what: KeepClosed.What, how: KeepClosed.How): String {
    val pages = when (what) {
        KeepClosed.What.OFF -> return "Everything opens right away."
        KeepClosed.What.UPDATES -> "New, History and Calendar"
        KeepClosed.What.LIBRARY_AND_UPDATES -> "Your Library, Updates and pages about what you read"
    }
    return if (how == KeepClosed.How.PIN) "$pages ask for your PIN. Notifications don't show names." else "$pages open with one tap. It isn't a lock."
}

@Composable
private fun WhatTile(text: String, icons: List<ImageVector>, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = MugiScreenColors.Accent
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxHeight().clip(shape).background(if (on) accent.copy(alpha = 0.06f) else Color(0x0BFFFFFF))
            .border(if (on) 1.5.dp else 1.dp, if (on) accent else Color(0x1AFFFFFF), shape)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on; contentDescription = text }.padding(horizontal = 6.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row {
            icons.forEachIndexed { i, icon ->
                Box(
                    Modifier.offset(x = if (icons.size > 1) (if (i == 0) 6.dp else (-6).dp) else 0.dp).size(50.dp).clip(RoundedCornerShape(17.dp))
                        .background(if (i > 0) Color(0xFF303136) else Color(0xFF28292D)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(17.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, contentDescription = null, tint = if (on) accent else White, modifier = Modifier.size(25.dp)) }
            }
        }
        Text(text, color = if (on) accent else White, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 11.dp))
    }
}

@Composable
private fun HowPart(text: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val accent = MugiScreenColors.Accent
    val shape = RoundedCornerShape(50)
    val tint = if (on) accent else Color(0xFFC9CAD0)
    Row(
        modifier.heightIn(min = 46.dp).clip(shape).then(if (on) Modifier.background(Color(0xFF1F2023)).border(1.5.dp, accent, shape) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text, color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
    }
}

/** A new PIN of 4 to 8 numbers, typed twice. */
@Composable
private fun NewPin(onDone: (String) -> Unit, onCancel: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val wanted = first?.length
    val enough = if (wanted != null) pin.length == wanted else Vault.isValidPin(pin)
    val go: () -> Unit = {
        val f = first
        when {
            f == null -> { first = pin; pin = "" }
            f == pin -> onDone(pin)
            else -> { error = "They weren't the same. Start again."; first = null; pin = "" }
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (first == null) "Make a PIN" else "Type it again", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(error ?: if (first == null) "4 to 8 numbers" else "To be sure", color = if (error != null) Color(0xFFFF8A8F) else Quiet, fontSize = 13.5.sp, modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 18.dp, bottom = 8.dp).semantics { contentDescription = "${pin.length} numbers entered" }) {
            repeat(wanted ?: maxOf(4, pin.length)) { i -> Box(Modifier.size(12.dp).background(if (i < pin.length) White else Color(0x33FFFFFF), CircleShape)) }
        }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "delete", "0", "next").chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 10.dp)) {
                row.forEach { k ->
                    val label = when (k) { "delete" -> "Delete"; "next" -> if (first == null) "Next" else "Done"; else -> k }
                    val live = k != "next" || enough
                    Box(
                        Modifier.size(66.dp).clip(CircleShape)
                            .background(if (k == "next") (if (enough) White else Color(0x14FFFFFF)) else if (k == "delete") Color.Transparent else Color(0xFF2A2B2F))
                            .clickable(enabled = live, onClickLabel = label) {
                                when (k) {
                                    "delete" -> pin = pin.dropLast(1)
                                    "next" -> go()
                                    else -> if (pin.length < (wanted ?: 8)) { pin += k; error = null }
                                }
                            }
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (k) {
                            "delete" -> Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = White, modifier = Modifier.size(24.dp))
                            "next" -> Text(label, color = if (enough) Color(0xFF17171A) else Color(0xFF7D7F86), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                            else -> Text(k, color = White, fontSize = 25.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        Text("Cancel", color = Quiet, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp).clip(CircleShape).clickable(onClick = onCancel).padding(horizontal = 24.dp, vertical = 13.dp))
    }
}
