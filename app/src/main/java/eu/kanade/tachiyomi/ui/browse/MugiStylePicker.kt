package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.LocalMugiOwnColors
import eu.kanade.presentation.browse.MugiGlassShelfRow
import eu.kanade.presentation.browse.MugiRowEdit
import eu.kanade.presentation.browse.MugiShelfActions
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.more.settings.mugiPageBackdrop
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiShelfBook
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiStyle

internal val MugiIdle = MugiShelfActions(onOpen = {})

/** One of your rows, in this look. */
@Composable
internal fun MugiRowSample(r: MugiEditRow, style: MugiStyle, pool: List<MugiShelfBook>, place: Int, novel: Boolean, look: Look? = null) {
    val books = remember(r.id, r.books?.size, pool.size) { (r.books?.takeIf { it.size >= 3 } ?: pool.drop(place * 3 % pool.size.coerceAtLeast(1)) + pool).take(8) }
    MugiGlassShelfRow(
        remember(r.id, books, look) { MugiShelf(r.name, r.kind, look ?: if (r.look == Look.GENRES) Look.COVERS else r.look, books, true) }, novel, MugiIdle,
        edit = MugiRowEdit(style, place, false, {}, r.look, null, null, null, null, null) {},
    ) {}
}

@Composable
internal fun MugiPictureChoice(name: String, on: Boolean, tall: Dp, onClick: () -> Unit, picture: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.fillMaxWidth().height(tall).clip(shape).mugiPageBackdrop().clipToBounds()) {
            CompositionLocalProvider(LocalMugiOwnColors provides false, eu.kanade.presentation.browse.LocalMugiStill provides true) {
                // drawn once and kept as a picture, so swiping through them stays light
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.clearAndSetSemantics {}) { picture() }
            }
            Box(Modifier.matchParentSize().border(if (on) 3.dp else 1.dp, if (on) MugiGlass.ink else MugiGlass.line, shape).clickable(interactionSource = null, indication = null, onClick = onClick).clearAndSetSemantics {})
        }
        Text(name, color = MugiGlass.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp, bottom = 2.dp))
    }

/** The real rows, laid out as wide as a phone and drawn small; as tall as they are. */
internal fun Modifier.mugiSmall(by: Float) = layout { m, c ->
    val wide = (c.maxWidth / by).toInt()
    val p = m.measure(Constraints(minWidth = wide, maxWidth = wide))
    val tall = (p.height * by).toInt()
    layout(c.maxWidth, if (c.hasBoundedHeight) tall.coerceAtMost(c.maxHeight) else tall) {
        p.placeWithLayer(0, 0) {
            scaleX = by
            scaleY = by
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}
