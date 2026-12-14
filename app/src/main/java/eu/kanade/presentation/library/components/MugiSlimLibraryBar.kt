package eu.kanade.presentation.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design handoff p.12 "2 · Scrolling down": while you scroll down the Library header collapses to one slim clear-glass
 * bar "Category · count" with Sort on the right (the full header returns when you scroll up). It overlays the page, so
 * the book grid never moves. Tapping the title brings the full header back.
 */
@Composable
internal fun MugiSlimLibraryBar(
    visible: Boolean,
    category: String,
    count: Int?,
    onSort: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn() + slideInVertically { -it / 3 },
        // leaves quickly so it never overlaps the full header coming back
        exit = fadeOut(androidx.compose.animation.core.tween(110)),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color(0xFF010F19), 0.7f to Color(0xE6010F19), 1f to Color.Transparent))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.verticalGradient(listOf(Color(0x20B7FAFF), Color(0x130284AE), Color(0x1258DCFF))))
                    .border(1.dp, Brush.verticalGradient(listOf(Color(0xBDE7FFFF), Color(0x60B6EDFF))), RoundedCornerShape(20.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp)) // balances the Sort button so the title is centred
                Text(
                    if (count != null) "$category · $count" else category,
                    color = Color(0xFFF5F7FA), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Show the full header", onClick = onExpand),
                )
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onSort)
                        .semantics { contentDescription = "Sort" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Sort, null, tint = Color(0xFFE4F4FA), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
