package eu.kanade.presentation.browse

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.MugiIslandLook
import eu.kanade.presentation.components.rememberCoverTint
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import tachiyomi.domain.manga.model.asMangaCover

/** The soft light behind the top of Home and of each source's page, in the colors of its first two books (owner, Dec 29). */
internal object MugiHomeGlow {
    private val colors = mutableStateOf<Pair<Color, Color>?>(null)
    private var owner: Any? = null

    /** A page says what its first books are; it goes out with the page. */
    @Composable
    fun Of(books: List<MugiShelfBook>?) {
        val me = remember { Any() }
        val first = books?.getOrNull(0)
        val second = books?.getOrNull(1)
        val a = if (first != null) rememberCoverTint(first.manga.asMangaCover()) else null
        val b = if (second != null) rememberCoverTint(second.manga.asMangaCover()) else null
        LaunchedEffect(a, b) {
            owner = me
            val left = a ?: b
            colors.value = if (left == null) null else left.bookCard to (b ?: left).bookCard
        }
        DisposableEffect(me) { onDispose { if (owner === me) colors.value = null } }
    }

    @Composable
    fun modifier(): Modifier {
        val now = colors.value.takeIf { !MugiIslandLook.secretNow() }
        val left by animateColorAsState(now?.first ?: Color.Transparent, tween(600), label = "glowLeft")
        val right by animateColorAsState(now?.second ?: Color.Transparent, tween(600), label = "glowRight")
        return Modifier.drawBehind {
            val radius = minOf(size.width * 1.05f, 620.dp.toPx())
            fun light(x: Float, c: Color) {
                if (c.alpha == 0f) return
                drawRect(Brush.radialGradient(0f to c.copy(alpha = c.alpha * 0.85f), 0.45f to c.copy(alpha = c.alpha * 0.4f), 1f to c.copy(alpha = 0f), center = Offset(x, 70.dp.toPx()), radius = radius))
            }
            light(0f, left)
            light(size.width, right)
        }
    }
}
