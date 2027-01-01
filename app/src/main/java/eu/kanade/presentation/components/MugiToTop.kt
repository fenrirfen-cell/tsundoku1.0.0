package eu.kanade.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.EmbeddedHost
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.components.LocalToTopHost
import tachiyomi.presentation.core.components.ToTopHost

/** The way up of the page on Home: the Home button in the bar becomes Top then, and no arrow lies over the books (owner-approved, Jan 1). */
object MugiTopWay {
    internal val now = androidx.compose.runtime.mutableStateOf<ToTopHost.Way?>(null)
}

/**
 * Draws "Return to top" over [content], [bottom] above its lower edge (owner, Dec 27): the same button as Cinema's, in the
 * Library's navy, or the Private Library's plum and red while that's open.
 */
@Composable
fun MugiToTopHost(modifier: Modifier = Modifier, bottom: Dp? = null, inBar: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val host = remember { ToTopHost() }
    CompositionLocalProvider(LocalToTopHost provides if (EmbeddedHost.isMugi) host else null) {
        Box(modifier) {
            content()
            val way = host.way.takeIf { !inBar }
            if (inBar) {
                val up = host.way
                androidx.compose.runtime.DisposableEffect(up) {
                    MugiTopWay.now.value = up
                    onDispose { if (MugiTopWay.now.value === up) MugiTopWay.now.value = null }
                }
            }
            val scope = rememberCoroutineScope()
            val secret = MugiIslandLook.secretNow()
            val room = (bottom ?: (WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)) + if (host.raised) 72.dp else 0.dp
            AnimatedVisibility(
                visible = way != null,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = room),
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                Box(
                    Modifier.shadow(10.dp, CircleShape).size(48.dp).clip(CircleShape)
                        .background(if (secret) Color(0xFF3A1220) else Color(0xFF2C2C2E))
                        .border(1.dp, MugiIslandLook.Rim, CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Return to top") { way?.let { w -> scope.launch { w.go() } } },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.ArrowUpward, contentDescription = "Return to top",
                        tint = if (secret) Color(0xFFFF797D) else eu.kanade.presentation.components.MugiAccent.now, modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
