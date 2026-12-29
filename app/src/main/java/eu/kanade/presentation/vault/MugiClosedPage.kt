package eu.kanade.presentation.vault

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import cafe.adriel.voyager.navigator.tab.Tab
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.MugiRevealPinPad
import eu.kanade.presentation.components.MugiTopAction
import eu.kanade.presentation.components.MugiTopBar
import eu.kanade.tachiyomi.ui.history.HistoryTab
import eu.kanade.tachiyomi.ui.updates.CalendarTab
import eu.kanade.tachiyomi.ui.updates.MugiUpdatesTabs
import eu.kanade.tachiyomi.ui.updates.UpdatesTab
import eu.kanade.tachiyomi.vault.KeepClosed
import eu.kanade.tachiyomi.vault.PinRule
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.launch

private val White = Color(0xFFF5F6F8)
private val Soft = Color(0xFFD6D7DB)

private fun Context.fragmentActivity(): FragmentActivity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<FragmentActivity>().firstOrNull()

/** How it opens right now, in words. */
@Composable
private fun opensHow(): String {
    val choice by Vault.keepClosed.collectAsState()
    val method by Vault.verifyMethod.collectAsState()
    return when {
        choice.how == KeepClosed.How.TAP -> "Tap anywhere to open"
        method == Vault.VerifyMethod.APP_PIN && Vault.hasAppPin() -> "Tap anywhere to enter your PIN"
        else -> "Tap anywhere to unlock"
    }
}

/** Opens what's closed: at once, with the PIN keys sliding up, or with the phone's own check. */
@Composable
private fun rememberOpener(onProblem: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    val phone: () -> Unit = {
        context.fragmentActivity()?.let { a -> scope.launch { onProblem(Vault.unlockRead(a)) } }
    }
    if (asking) {
        MugiPinSheet(
            onDismiss = { asking = false },
            onRight = {
                asking = false
                context.fragmentActivity()?.let { a -> scope.launch { onProblem(Vault.unlockRead(a, pinVerified = true)) } }
            },
            onPhone = { asking = false; phone() },
        )
    }
    return {
        onProblem(null)
        when {
            Vault.keepClosed.value.how == KeepClosed.How.TAP -> Vault.openCover()
            Vault.verifyMethod.value == Vault.VerifyMethod.APP_PIN && Vault.hasAppPin() -> asking = true
            else -> phone()
        }
    }
}

/** The PIN keys, up from the bottom (owner picked it Dec 28); slide them down to leave. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MugiPinSheet(onDismiss: () -> Unit, onRight: () -> Unit, onPhone: (() -> Unit)?) {
    var error by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MugiIslandLook.Sheet, contentColor = White,
    ) {
        Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
            MugiRevealPinPad(
                modern = true, card = false, onPhone = onPhone, errorText = error, onTyping = { error = null }, onCancel = onDismiss,
                onSubmit = { pin ->
                    val wait = Vault.pinWaitSeconds()
                    when {
                        wait > 0 -> error = "Too many tries. Wait ${PinRule.words(wait)}"
                        Vault.checkAppPin(pin) -> onRight()
                        else -> error = Vault.pinWaitSeconds().let { if (it > 0) "Too many tries. Wait ${PinRule.words(it)}" else "Wrong PIN" }
                    }
                },
            )
        }
    }
}

/** One of the bar's pages while it's closed. The bar stays, so everything else is one tap away. */
@Composable
internal fun MugiClosedTab(tab: Tab) {
    val updates = tab == UpdatesTab || tab == HistoryTab || tab == CalendarTab
    val choice by Vault.keepClosed.collectAsState()
    var problem by remember { mutableStateOf<String?>(null) }
    val open = rememberOpener { problem = it }
    val welcome = !updates && choice.how == KeepClosed.How.TAP
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0B))) {
        Box(Modifier.fillMaxSize().tapToOpen(open)) {
            // the Library's own shelf is too blurred to tell any book; behind a PIN not even that
            if (welcome) MugiHiddenShelf(Modifier.fillMaxSize()) else MadeUpShelf(Modifier.fillMaxSize().padding(top = if (updates) 130.dp else 0.dp))
            ClosedWords(
                when {
                    welcome -> "Welcome back"
                    tab == HistoryTab -> "History is closed"
                    tab == CalendarTab -> "Calendar is closed"
                    updates -> "Updates are closed"
                    else -> "Your Library is closed"
                },
                if (welcome) "Tap anywhere to open your library" else opensHow(), lock = choice.how == KeepClosed.How.PIN, problem = problem, modifier = Modifier.align(Alignment.Center),
            )
        }
        if (updates) {
            Column {
                MugiTopBar(title = "Updates", line = "Closed", left = null)
                MugiUpdatesTabs(tab)
            }
        }
    }
}

/** Any other page that shows your books, while the Library is closed. */
@Composable
internal fun MugiClosedScreen(onBack: () -> Unit) {
    val choice by Vault.keepClosed.collectAsState()
    var problem by remember { mutableStateOf<String?>(null) }
    val open = rememberOpener { problem = it }
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0B))) {
        Box(Modifier.fillMaxSize().tapToOpen(open)) {
            MadeUpShelf(Modifier.fillMaxSize().padding(top = 70.dp))
            ClosedWords("This page is closed", opensHow(), lock = choice.how == KeepClosed.How.PIN, problem = problem, modifier = Modifier.align(Alignment.Center))
        }
        MugiTopBar(title = "", left = MugiTopAction(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack))
    }
}

@Composable
private fun Modifier.tapToOpen(open: () -> Unit): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open", onClick = open)

@Composable
private fun ClosedWords(title: String, line: String, lock: Boolean, problem: String?, modifier: Modifier) {
    Column(modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (lock) Icon(Icons.Filled.Lock, contentDescription = null, tint = Soft, modifier = Modifier.padding(end = 7.dp).size(16.dp))
            Text(line, color = Soft, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        if (problem != null) {
            Text(problem, color = Color(0xFFFF8A8F), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

/** Soft colors in the shape of covers. Always the same ones: nothing here comes from your books. */
@Composable
private fun MadeUpShelf(modifier: Modifier) {
    Box(modifier.clipToBounds()) {
        Column(Modifier.fillMaxSize().blur(24.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MadeUp.chunked(3).forEach { row ->
                Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (a, b) -> Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(a), Color(b))))) }
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0x73000000), Color(0xD9000000)))))
    }
}

private val MadeUp = listOf(
    0xFF9A6A3C to 0xFF5A4A24, 0xFF356C9C to 0xFF27306E, 0xFF7C3F9A to 0xFF58225C,
    0xFF3F9A78 to 0xFF255C5C, 0xFFA83A44 to 0xFF6E3A22, 0xFFA8923A to 0xFF56642A,
    0xFF4C55A8 to 0xFF3A2A66, 0xFF9A3F72 to 0xFF662A3A, 0xFF359C92 to 0xFF24506A,
    0xFF6A8A3C to 0xFF2A5636, 0xFF8A4A3C to 0xFF4A2A44, 0xFF3C6A8A to 0xFF2A3A5A,
)
