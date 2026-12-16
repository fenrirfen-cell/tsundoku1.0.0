package eu.kanade.presentation.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.manga.DownloadAction
import eu.kanade.tachiyomi.vault.SelectionPrivacy
import androidx.compose.ui.graphics.drawOutline

/**
 * MugiVerse library selection bar (long-press books): Move · Read · Private · Download · More, each
 * with its label. Every earlier action is still here (Mark unread, Update, Migrate, Delete, Copy
 * links, Translate are under More). Private picks show "Make public"; a mixed pick asks which one,
 * never a silent toggle.
 */
@Composable
fun MugiLibrarySelectionBar(
    visible: Boolean,
    privacy: SelectionPrivacy,
    privateCount: Int,
    publicCount: Int,
    onMove: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onMakePrivate: () -> Unit,
    onMakePublic: () -> Unit,
    onDownload: ((DownloadAction) -> Unit)?,
    onDelete: () -> Unit,
    onMigrate: () -> Unit,
    onUpdate: (() -> Unit)? = null,
    onCopyLinks: (() -> Unit)? = null,
    onTranslate: (() -> Unit)? = null,
    onExportEpub: (() -> Unit)? = null,
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(animationSpec = tween(delayMillis = 200)),
        exit = shrinkVertically(animationSpec = tween()),
    ) {
        val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
        val bg = if (modern) Color(0xFF14171C) else Color(0xFF24160C)
        val ink = if (modern) Color(0xFFF5F7FA) else Color(0xFFF4E5C7)
        val secret = privacy == SelectionPrivacy.ALL_PRIVATE
        val accent = if (secret) MugiLibraryAccent.Secret else MugiLibraryAccent.of(modern, false)
        // r736 handoff design 03 (Modern): a floating glass capsule where the island sits — same bottom inset, rim
        // glow; Private keeps its cyan ring
        val shape = if (modern) RoundedCornerShape(30.dp) else RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    if (modern) Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                        .widthIn(max = 640.dp)
                        .drawBehind {
                            val o = androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(30.dp.toPx())))
                            drawOutline(o, Color(0xFF7C6CFF).copy(alpha = 0.12f), style = androidx.compose.ui.graphics.drawscope.Stroke(7.dp.toPx()))
                            drawOutline(o, Color(0xFF7C6CFF).copy(alpha = 0.22f), style = androidx.compose.ui.graphics.drawscope.Stroke(3.5.dp.toPx()))
                        }
                        .clip(shape)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF2232845), Color(0xF5131628))))
                        .border(1.3.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xF0F2FFFF), Color(0xA65FE8FF), Color(0xBF7C6CFF))), shape)
                    else Modifier
                        .clip(shape)
                        .background(bg)
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SelectionAction("Move", Icons.AutoMirrored.Outlined.Label, ink, onClick = onMove)
            SelectionAction("Read", Icons.AutoMirrored.Outlined.MenuBook, ink, onClick = onMarkRead)
            var privacyMenu by remember { mutableStateOf(false) }
            when (privacy) {
                SelectionPrivacy.ALL_PRIVATE -> SelectionAction("Make public", Icons.Outlined.LockOpen, accent, highlighted = true, onClick = onMakePublic)
                SelectionPrivacy.MIXED -> SelectionAction("Private", Icons.Outlined.Lock, accent, highlighted = true, onClick = { privacyMenu = true }) {
                    DropdownMenu(expanded = privacyMenu, onDismissRequest = { privacyMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Make $publicCount private") },
                            onClick = { privacyMenu = false; onMakePrivate() },
                        )
                        DropdownMenuItem(
                            text = { Text("Make $privateCount public") },
                            onClick = { privacyMenu = false; onMakePublic() },
                        )
                    }
                }
                else -> SelectionAction("Private", Icons.Outlined.Lock, accent, highlighted = true, onClick = onMakePrivate)
            }
            if (onDownload != null) {
                var downloadMenu by remember { mutableStateOf(false) }
                SelectionAction("Download", Icons.Outlined.Download, ink, onClick = { downloadMenu = true }) {
                    eu.kanade.presentation.components.DownloadDropdownMenu(
                        expanded = downloadMenu,
                        onDismissRequest = { downloadMenu = false },
                        onDownloadClicked = { downloadMenu = false; onDownload(it) },
                    )
                }
            }
            var more by remember { mutableStateOf(false) }
            SelectionAction("More", Icons.Outlined.MoreHoriz, ink, onClick = { more = true }) {
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    DropdownMenuItem(text = { Text("Mark as unread") }, onClick = { more = false; onMarkUnread() })
                    if (onUpdate != null) DropdownMenuItem(text = { Text("Update selected") }, onClick = { more = false; onUpdate() })
                    DropdownMenuItem(text = { Text("Migrate") }, onClick = { more = false; onMigrate() })
                    if (onCopyLinks != null) DropdownMenuItem(text = { Text("Copy links") }, onClick = { more = false; onCopyLinks() })
                    if (onTranslate != null) DropdownMenuItem(text = { Text("Translate") }, onClick = { more = false; onTranslate() })
                    if (onExportEpub != null) DropdownMenuItem(text = { Text("Export EPUB") }, onClick = { more = false; onExportEpub() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { more = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun RowScope.SelectionAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    menu: (@Composable () -> Unit)? = null,
) {
    Box(Modifier.weight(1f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (highlighted) Modifier.background(tint.copy(alpha = 0.14f))
                        .border(1.5.dp, tint.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                    else Modifier,
                )
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(label, color = tint, fontSize = 12.sp, fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        menu?.invoke()
    }
}
