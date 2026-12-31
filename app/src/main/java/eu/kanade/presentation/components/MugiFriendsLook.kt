package eu.kanade.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.vault.Vault
import eu.kanade.tachiyomi.voyage.MugiReadingStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The Library's glass look for the Friends page, which is in another part of the app and can't use [MugiGlass] itself. */
object MugiFriendsLook {
    /** Only the regular reading side has it. */
    @Composable
    fun on(): Boolean {
        val open by Vault.unlocked.collectAsState()
        return EmbeddedHost.isMugiModern && !open
    }

    val light: Boolean get() = MugiGlass.light
    val ink: Color get() = MugiGlass.ink
    val soft: Color get() = MugiGlass.soft
    val main: Color get() = MugiGlass.main
    val onMain: Color get() = MugiGlass.onMain
    val mark: Color get() = MugiGlass.progress
    val line: Color get() = MugiGlass.line

    fun glass(shape: Shape): Modifier = Modifier.mugiGlass(shape)
    fun key(shape: Shape): Modifier = Modifier.mugiGlassKey(shape)

    /** Counts the page from its very first frame, so a light look never starts with white words. */
    private class OpenPage : RememberObserver {
        init { MugiGlass.over++ }
        private var open = true
        private fun close() { if (open) { open = false; MugiGlass.over-- } }
        override fun onRemembered() = Unit
        override fun onForgotten() = close()
        override fun onAbandoned() = close()
    }

    /** What's behind the page: the book being read, or the picked theme. Nothing of a book while the Library is kept closed. */
    @Composable
    fun page(): Modifier {
        remember { OpenPage() }
        val closed by Vault.closedFlow.collectAsState()
        val look = MugiGlass.look
        if (closed && look == MugiLook.BOOK) return Modifier.drawBehind { drawMugiBackdrop(look, null, null, 1f) }
        LaunchedEffect(look) {
            if (look != MugiLook.BOOK || MugiBackdrop.cover.value != null) return@LaunchedEffect
            val cover = withContext(Dispatchers.IO) { runCatching { MugiReadingStats.load().nows.firstOrNull()?.book?.cover }.getOrNull() }
            if (cover != null && MugiBackdrop.cover.value == null) MugiBackdrop.cover.value = cover
        }
        return Modifier.mugiBackdrop(MugiBackdrop.cover.value)
    }
}
