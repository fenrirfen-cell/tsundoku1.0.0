package eu.kanade.presentation.components

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.FenrirUpdateQueue
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.vault.Vault

/** One round button of the top bar. */
class MugiTopAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

private val Ink get() = if (MugiGlass.settings) MugiGlass.ink else Color(0xFFF5F6F8)
private val Quiet get() = if (MugiGlass.settings) MugiGlass.soft else Color(0xFFB4B5BA)

/**
 * The top of every Modern reading page (owner, Dec 27): one round button on the left, the page's name in the middle,
 * and Friends with ⋯ together in one shape on the right. The number on ⋯ counts what can be updated (the app and the
 * extensions), and the updates are the first thing in its menu. In the Private Library the lock takes Friends' place.
 */
@Composable
fun MugiTopBar(
    title: String,
    left: MugiTopAction?,
    modifier: Modifier = Modifier,
    line: String? = null,
    /** Tapping the name (Home: switches between manga and novels). */
    onTitle: (() -> Unit)? = null,
    titleEnd: @Composable () -> Unit = {},
    insets: Boolean = true,
    /** In glass: one long glass shape behind it all (a source's page). */
    capsule: Boolean = false,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    Box(
        modifier.fillMaxWidth()
            .then(
                if (insets) {
                    Modifier.windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                } else {
                    Modifier
                },
            )
            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp)
            .then(if (capsule && LocalMugiGlass.current) Modifier.mugiGlass(CircleShape).padding(2.dp) else Modifier),
    ) {
        if (left != null) Box(Modifier.align(Alignment.CenterStart)) { MugiTopCircle(left) }
        Column(
            // as wide as what is left between the two sides, so a long name never runs under a button
            Modifier.align(Alignment.Center).padding(horizontal = 104.dp)
                .then(
                    if (onTitle != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onTitle).heightIn(min = 48.dp).padding(horizontal = if (capsule) 2.dp else 10.dp)
                    else Modifier,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, color = if (LocalMugiGlass.current) MugiGlass.ink else Ink, fontSize = if (LocalMugiGlass.current && !capsule) 22.sp else if (capsule) 20.sp else 21.sp, letterSpacing = if (capsule) 0.sp else androidx.compose.ui.unit.TextUnit.Unspecified, lineHeight = 25.sp,
                    fontWeight = if (LocalMugiGlass.current) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                )
                titleEnd()
            }
            if (!line.isNullOrEmpty()) Text(line, color = Quiet, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MugiFriendsMore(Modifier.align(Alignment.CenterEnd), menu)
    }
}

@Composable
private fun Modifier.topGlass(): Modifier = if (LocalMugiGlass.current) mugiGlass(CircleShape) else clip(CircleShape).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, CircleShape)

/** A round dark button, 48 dp to tap. */
@Composable
fun MugiTopCircle(action: MugiTopAction) {
    Box(
        Modifier.size(48.dp).topGlass()
            .clickable(role = Role.Button, onClickLabel = action.label, onClick = action.onClick)
            .semantics { contentDescription = action.label },
        contentAlignment = Alignment.Center,
    ) { Icon(action.icon, contentDescription = null, tint = if (LocalMugiGlass.current) MugiGlass.ink else Ink, modifier = Modifier.size(22.dp)) }
}

/** Friends and ⋯ in one shape; alone, ⋯ is a circle. */
@Composable
internal fun MugiFriendsMore(modifier: Modifier, menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)?, flat: Boolean = false) {
    val context = LocalContext.current
    val private by Vault.unlocked.collectAsState()
    val friends = !private && EmbeddedHost.friendsAvailable?.invoke() == true
    val app by EmbeddedHost.appUpdate.collectAsState()
    val ext = rememberMugiExtUpdates()
    val count = ext.count + if (app != null) 1 else 0
    // nothing to open: no button that does nothing
    val more = menu != null || app != null || ext.show
    var open by remember { mutableStateOf(false) }
    if (!friends && !private && !more) return
    Box(modifier) {
        Row(
            // in a panel of its own the two need no shape
            if (flat) Modifier.height(48.dp) else Modifier.height(48.dp).topGlass(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = if (LocalMugiGlass.current) MugiGlass.ink else Ink
            if (private) {
                CapsuleButton(Icons.Outlined.Lock, "Close the Private Library", Color(0xFFFF797D)) { Vault.conceal() }
            } else if (friends) {
                CapsuleButton(Icons.Outlined.Groups, "Friends", ink) {
                    generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
                        ?.let { EmbeddedHost.friendsBook?.invoke(it, "home", "", null, "") }
                }
            }
            if (more) CapsuleButton(Icons.Outlined.MoreHoriz, if (count > 0) "More, $count to update" else "More", ink) { open = true }
        }
        if (count > 0 && more) {
            Text(
                if (count > 99) "99+" else "$count",
                color = MugiScreenColors.OnAccent, fontSize = 12.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = if (flat) (-1).dp else 3.dp, y = if (flat) 2.dp else (-5).dp).clip(CircleShape).background(MugiScreenColors.Accent)
                    .widthIn(min = 20.dp).padding(horizontal = 5.dp),
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false; mugiForgetFinishedUpdates() },
            modifier = Modifier.width(232.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = MugiIslandLook.Sheet,
            border = BorderStroke(1.dp, MugiIslandLook.Rim),
        ) {
            val close = { open = false }
            app?.let { AppUpdateRow(it, close) }
            if (ext.show) ExtUpdateRow(ext, close)
            if ((app != null || ext.show) && menu != null) MugiMenuLine()
            menu?.invoke(this, close)
        }
    }
}

@Composable
private fun CapsuleButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(23.dp)) }
}

/** A row of the ⋯ menu; [on] lights it (a filter that is set). */
@Composable
fun MugiMenuRow(text: String, icon: ImageVector? = null, on: Boolean = false, count: Int = 0, onClick: () -> Unit) {
    val tint = if (on) MugiScreenColors.Accent else Ink
    DropdownMenuItem(
        text = { Text(text, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) } },
        trailingIcon = if (count > 0) ({ Text("$count", color = Quiet, fontSize = 13.sp) }) else null,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
fun MugiMenuLine() = HorizontalDivider(color = if (MugiGlass.settings) MugiGlass.line else Color(0x1FFFFFFF), modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))

/** The app's own update: Update, how far it is, Install, or Try again; ✕ hides it. */
@Composable
private fun AppUpdateRow(u: EmbeddedHost.AppUpdateInfo, close: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                when {
                    u.error != null -> "Try the update again"
                    u.downloading -> "Downloading ${((u.progress ?: 0f) * 100).toInt().coerceIn(0, 100)}%"
                    u.ready -> "Install MugiVerse"
                    else -> "Update MugiVerse"
                },
                color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        },
        leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null, tint = MugiScreenColors.Accent, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (u.downloading) null else ({
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Hide this update") { EmbeddedHost.dismissAppUpdate?.invoke(); close() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Close, contentDescription = "Hide this update", tint = Quiet, modifier = Modifier.size(18.dp)) }
        }),
        enabled = !u.downloading,
        onClick = {
            EmbeddedHost.startAppUpdate?.invoke()
            if (u.ready) close()
        },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

/** Extension updates, all at once and right here. While it runs it says how far; "List" opens the Extensions page. */
@Composable
private fun ExtUpdateRow(ext: MugiExtUpdates, close: () -> Unit) {
    val context = LocalContext.current
    val done = ext.queue.count { it.state == FenrirUpdateQueue.State.Done }
    val failed = ext.queue.filter { it.state == FenrirUpdateQueue.State.Failed }
    fun many(n: Int) = if (n == 1) "1 extension" else "$n extensions"
    val text = when {
        ext.running -> "Updating ${(done + failed.size + 1).coerceAtMost(ext.queue.size.coerceAtLeast(1))} of ${ext.queue.size}"
        failed.isNotEmpty() -> "Retry ${many(failed.size)}"
        ext.count > 0 -> "Update ${many(ext.count)}"
        else -> "Extensions updated"
    }
    DropdownMenuItem(
        text = { Text(text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
        leadingIcon = { Icon(Icons.Outlined.Extension, contentDescription = null, tint = MugiScreenColors.Accent, modifier = Modifier.size(20.dp)) },
        trailingIcon = {
            Text(
                if (ext.running) "Stop" else "List", color = Quiet, fontSize = 13.sp,
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) {
                    if (ext.running) {
                        FenrirUpdateQueue.stop()
                    } else {
                        close()
                        runCatching { NotificationReceiver.openExtensionsPendingActivity(context).send() }
                    }
                }.padding(horizontal = 10.dp, vertical = 12.dp),
            )
        },
        onClick = {
            when {
                ext.running -> Unit
                failed.isNotEmpty() -> failed.forEach { FenrirUpdateQueue.retry(it.key) }
                ext.count > 0 -> eu.kanade.presentation.library.components.MugiExtensionUpdates.updateAll(ext.apk, ext.js)
                else -> close()
            }
        },
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

/** On while books are being picked: the Library's own title steps aside for [MugiPickedBar]. */
object MugiPicking { val on = mutableStateOf(false) }

/** While you pick things: ✕, how many, All, and ⋯ to swap the picked ones for the others. */
@Composable
fun MugiPickedBar(title: String, onClose: () -> Unit, onAll: () -> Unit, onInvert: () -> Unit) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        MugiPicking.on.value = true
        onDispose { MugiPicking.on.value = false }
    }
    var more by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().background(MugiIslandLook.base()).windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Box(Modifier.align(Alignment.CenterStart)) { MugiTopCircle(MugiTopAction(Icons.Outlined.Close, "Stop picking", onClose)) }
        Text(title, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.align(Alignment.Center).semantics { heading() })
        Box(Modifier.align(Alignment.CenterEnd)) {
            Row(
                Modifier.height(48.dp).clip(CircleShape).background(MugiIslandLook.Surface).border(1.dp, MugiIslandLook.Rim, CircleShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.height(48.dp).clickable(role = Role.Button, onClickLabel = "Pick all", onClick = onAll).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("All", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                CapsuleButton(Icons.Outlined.MoreHoriz, "More ways to pick", Ink) { more = true }
            }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, containerColor = MugiIslandLook.Sheet, shape = RoundedCornerShape(16.dp)) {
                MugiMenuRow("Pick the others instead") { more = false; onInvert() }
                MugiMenuRow("Pick none") { more = false; onClose() }
            }
        }
    }
}
