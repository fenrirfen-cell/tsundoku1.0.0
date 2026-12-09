package eu.kanade.presentation.manga.components

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import eu.kanade.presentation.components.mugiReadGlassCover
import coil3.compose.AsyncImage
import coil3.request.crossfade
import eu.kanade.presentation.util.rememberResourceBitmapPainter
import eu.kanade.tachiyomi.R

enum class MangaCover(val ratio: Float) {
    Square(1f / 1f),
    Book(2f / 3f),
    ;

    @Composable
    operator fun invoke(
        data: Any?,
        modifier: Modifier = Modifier,
        contentDescription: String = "",
        shape: Shape = MaterialTheme.shapes.extraSmall,
        onClick: (() -> Unit)? = null,
        /** Modern clear-glass edge; off for blurred backdrops and for covers inside drawn book frames. */
        glass: Boolean = true,
    ) {
        // MugiVerse (library shelves and Continue Reading only): covers appear without the 300 ms cross-fade. While shelves turn and Continue
        // Reading changes category, a re-shown cover cross-faded from its placeholder looked like a
        // ghost copy or a dark flicker; cached covers now simply appear.
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val model = if (LocalMugiNoCrossfade.current && data != null) {
            androidx.compose.runtime.remember(data) {
                coil3.request.ImageRequest.Builder(ctx).data(data).crossfade(false).build()
            }
        } else {
            data
        }
        // the glass edge and glint only on real artwork: a placeholder or missing cover stays a clean plain tile
        var artLoaded by androidx.compose.runtime.remember(data) { androidx.compose.runtime.mutableStateOf(false) }
        AsyncImage(
            model = model,
            onState = { artLoaded = it is coil3.compose.AsyncImagePainter.State.Success },
            placeholder = ColorPainter(CoverPlaceholderColor),
            error = rememberResourceBitmapPainter(id = R.drawable.cover_error),
            fallback = rememberResourceBitmapPainter(id = R.drawable.cover_default),
            contentDescription = contentDescription,
            modifier = modifier
                .aspectRatio(ratio)
                .clip(shape)
                // MugiVerse Modern: the shared clear glass cover (rim, inner depth rim, corner glint) on
                // the artwork only — badges and progress drawn by the callers stay on top of it
                .then(
                    // one edge per cover, at the cover's own corner (callers pass their corner as `shape`)
                    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && glass && artLoaded && shape != androidx.compose.ui.graphics.RectangleShape) {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val radius = (shape as? androidx.compose.foundation.shape.CornerBasedShape)
                            ?.topStart?.toPx(androidx.compose.ui.geometry.Size(400f, 600f), density)
                            ?.let { with(density) { it.toDp() } } ?: 4.dp
                        Modifier.mugiReadGlassCover(enabled = true, radius = radius)
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                ),
            contentScale = ContentScale.Crop,
        )
    }
}

private val CoverPlaceholderColor = Color(0x1F888888)

/** Set in the library (shelves, Continue Reading): covers there appear without a cross-fade. */
val LocalMugiNoCrossfade = androidx.compose.runtime.staticCompositionLocalOf { false }
