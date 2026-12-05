package eu.kanade.presentation.library.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.data.library.MugiReadingChoice
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.model.Category
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * MugiVerse: the book's cover with a small bookmark at its lower right. The bookmark opens the
 * cover on its spine (left edge, 0 → -108°, 420 ms) and shows the inside page: "My Library",
 * "Secret Library", where the smart sorter will file it, and Close. Nothing else on the screen
 * moves. The same component is used on the Continue Reading card and on the book's details page.
 * A normal tap on the cover keeps doing what it did before ([onCoverClick]).
 */
@Composable
fun MugiHingedCover(
    mangaId: Long,
    coverData: Any?,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onCoverClick: (() -> Unit)? = null,
    contentDescription: String? = null,
) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val context = LocalContext.current
    val reduce = remember { mugiReduceMotion(context) }
    val angle by animateFloatAsState(
        targetValue = if (open) -108f else 0f,
        animationSpec = tween(if (reduce) 0 else 420),
        label = "Cover hinge",
    )
    val density = LocalDensity.current.density
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.aspectRatio(2f / 3f)) {
        // inside page (behind the cover): composed only while the cover is open or moving, so its
        // buttons are never reachable (or announced) through a closed cover
        if (open || angle < -0.5f) {
            MugiShelfPage(
                mangaId = mangaId,
                modern = modern,
                onClose = { onOpenChange(false) },
                modifier = Modifier.matchParentSize().clip(shape),
            )
            // page-edge thickness on the right while open
            Box(
                Modifier.align(Alignment.CenterEnd).width(3.dp).fillMaxHeight(0.96f)
                    .background(if (modern) Color(0xFF3B4550) else Color(0xFFB89868)),
            )
        }
        // the cover, hinged on its left edge
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    rotationY = angle
                    cameraDistance = 16f * density
                    shadowElevation = if (angle < -1f) 12f * density else 0f
                    this.shape = shape
                    clip = true
                },
        ) {
            if (angle > -90f) {
                eu.kanade.presentation.manga.components.MangaCover.Book(
                    modifier = Modifier.matchParentSize(),
                    data = coverData,
                    contentDescription = contentDescription ?: "",
                    onClick = if (!open) onCoverClick else null,
                )
            } else {
                // the back of the cover (themed board), seen once it has swung past edge-on
                Box(Modifier.matchParentSize().background(if (modern) Color(0xFF20262E) else Color(0xFF4A2A14)))
            }
        }
        // the bookmark: compact glyph, 48 dp touch target, only while closed
        if (!open && angle > -1f) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .clickable(role = Role.Button, onClickLabel = "Choose library") { onOpenChange(true) }
                    .semantics { this.contentDescription = "Save to library" },
                contentAlignment = Alignment.BottomEnd,
            ) {
                Box(
                    Modifier
                        .padding(end = 5.dp, bottom = 5.dp)
                        .size(width = 26.dp, height = 30.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (modern) Color(0xE6121820) else Color(0xE62A1A0E)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.BookmarkBorder,
                        contentDescription = null,
                        tint = if (modern) MugiLibraryAccent.Normal else MugiLibraryAccent.VoyageGold,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * The inside page: two understated printed choices, where the sorter puts it, and Close. Saving
 * to Secret Library verifies first (your Lock private books setting); cancel or failure changes
 * nothing. Moving between the two asks first. The same book record is used: nothing is copied.
 */
@Composable
private fun MugiShelfPage(mangaId: Long, modern: Boolean, onClose: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val activity = context as? androidx.fragment.app.FragmentActivity
    val scope = rememberCoroutineScope()
    val ink = if (modern) Color(0xFFF5F7FA) else Color(0xFF38200F)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFF38200F).copy(alpha = 0.75f)
    val unlocked by Vault.unlocked.collectAsState()
    val privateIds by Vault.privateIds.collectAsState()
    val version by MugiAddToLibrary.version.collectAsState()
    var favorite by remember(mangaId) { mutableStateOf<Boolean?>(null) }
    var folders by remember(mangaId) { mutableStateOf<List<Category>>(emptyList()) }
    var auto by remember(mangaId) { mutableStateOf<Category?>(null) }
    var sorted by remember(mangaId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pickFor by remember { mutableStateOf<Boolean?>(null) } // folder picker for (toSecret)
    var confirmFor by remember { mutableStateOf<Boolean?>(null) } // move confirmation for (toSecret)
    var note by remember { mutableStateOf<String?>(null) }
    // everything below is read off the UI thread, once per opening (no network)
    LaunchedEffect(mangaId, version) {
        favorite = withContext(Dispatchers.IO) {
            runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId)?.favorite }.getOrNull()
        } ?: false
        folders = MugiAddToLibrary.folders(mangaId)
        auto = MugiAddToLibrary.autoTarget(mangaId, folders)
        sorted = true
    }
    val private = mangaId in privateIds
    val shown = MugiReadingChoice.visibleMembership(favorite == true, private, unlocked)

    fun finish(message: String) {
        busy = false
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        onClose()
    }

    suspend fun add(toSecret: Boolean, cats: List<Long>) {
        // the privacy flag goes on BEFORE the book joins the library, so it never shows publicly
        if (toSecret) Vault.add(listOf(mangaId))
        val ok = MugiAddToLibrary.save(mangaId, cats)
        if (!ok && toSecret && favorite != true) Vault.remove(listOf(mangaId)) // failure changes nothing
        if (ok) finish("Saved") else { busy = false; note = "Couldn't save. Nothing changed." }
    }

    fun choose(toSecret: Boolean) {
        if (busy || favorite == null) return
        busy = true
        note = null
        scope.launch {
            if (MugiReadingChoice.needsVerify(toSecret, private, Vault.unlocked.value, Vault.protectPrivateLibrary.value)) {
                val error = activity?.let { runCatching { Vault.authenticate(it, "Secret Library") }.getOrElse { "cancelled" } } ?: "cancelled"
                if (error != null) { busy = false; note = "Not changed."; return@launch }
            }
            when (MugiReadingChoice.saveStep(favorite == true, Vault.isPrivate(mangaId), toSecret)) {
                MugiReadingChoice.SaveStep.NOTHING -> { busy = false; onClose() }
                MugiReadingChoice.SaveStep.CONFIRM_MOVE -> { busy = false; confirmFor = toSecret }
                MugiReadingChoice.SaveStep.ADD -> {
                    val target = auto
                    when {
                        target != null -> add(toSecret, listOf(target.id))
                        folders.isEmpty() -> add(toSecret, emptyList())
                        // smart sorting off or unsure: you pick the folder (reading isn't blocked)
                        else -> { busy = false; pickFor = toSecret }
                    }
                }
            }
        }
    }

    Box(modifier.background(if (modern) Color(0xFF191D23) else Color(0xFFEAD9B5))) {
        if (!modern) {
            Image(
                painterResource(eu.kanade.tachiyomi.R.drawable.continue_reading_parchment),
                contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize(),
            )
        }
        BoxWithConstraints(Modifier.matchParentSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
            val row = minOf(48.dp, (maxHeight - 26.dp) / 3.4f)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                ShelfOption("My Library", shown == MugiReadingChoice.Membership.LIBRARY, ink, row, enabled = !busy) { choose(false) }
                ShelfOption("Secret Library", shown == MugiReadingChoice.Membership.SECRET, ink, row, enabled = !busy) { choose(true) }
                // where the smart sorter files it (neutral, no titles; never a private membership while locked)
                Text(
                    note ?: when {
                        !sorted -> "…"
                        shown != MugiReadingChoice.Membership.NONE -> "Saved"
                        auto != null -> "Sorts into ${auto!!.name}"
                        eu.kanade.tachiyomi.data.library.SmartCategories.enabled -> "You'll pick a folder"
                        else -> "You'll pick a folder"
                    },
                    color = muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Box(
                    Modifier.fillMaxWidth().heightIn(min = row).clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onClose() }.padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Text("Close", color = muted, fontSize = 13.sp) }
            }
        }
    }
    pickFor?.let { toSecret ->
        eu.kanade.presentation.reader.FolderPicker(folders, onDismiss = { pickFor = null }) { picked ->
            pickFor = null
            busy = true
            scope.launch { add(toSecret, listOf(picked.id)) }
        }
    }
    confirmFor?.let { toSecret ->
        AlertDialog(
            onDismissRequest = { confirmFor = null },
            title = { Text(if (toSecret) "Move to Secret Library?" else "Move to My Library?") },
            text = { Text("The same book moves with its chapters, progress, downloads and tracking. Nothing is copied.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmFor = null
                    if (toSecret) Vault.makePrivate(listOf(mangaId)) else Vault.makePublic(listOf(mangaId))
                    finish("Moved")
                }) { Text("Move") }
            },
            dismissButton = { TextButton(onClick = { confirmFor = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ShelfOption(label: String, checked: Boolean, ink: Color, height: androidx.compose.ui.unit.Dp, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = if (checked) "$label, current" else label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = ink, fontSize = 14.sp, fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (checked) Text("✓", color = ink, fontSize = 14.sp)
        Spacer(Modifier.width(2.dp))
    }
}

/**
 * The details-page version: the bookmark on the book's cover there opens this same hinged cover,
 * larger, over the page (the cover there keeps its own tap).
 */
@Composable
fun MugiCoverShelfDialog(mangaId: Long, coverData: Any?, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { open = true }
    LaunchedEffect(closing) {
        if (closing) {
            kotlinx.coroutines.delay(440)
            onDismiss()
        }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = { open = false; closing = true }) {
        MugiHingedCover(
            mangaId = mangaId,
            coverData = coverData,
            open = open,
            onOpenChange = { o -> open = o; if (!o) closing = true },
            modifier = Modifier.width(220.dp),
        )
    }
}

/** The bookmark glyph laid over an existing cover (details page): opens [MugiCoverShelfDialog]. */
@Composable
fun MugiCoverBookmark(mangaId: Long, coverData: Any?, modifier: Modifier = Modifier) {
    if (!eu.kanade.tachiyomi.EmbeddedHost.isMugi) return
    var show by remember { mutableStateOf(false) }
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    Box(
        modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClickLabel = "Choose library") { show = true }
            .semantics { contentDescription = "Save to library" },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Box(
            Modifier.padding(end = 4.dp, bottom = 4.dp).size(width = 24.dp, height = 28.dp).clip(RoundedCornerShape(7.dp))
                .background(if (modern) Color(0xE6121820) else Color(0xE62A1A0E))
                .border(0.5.dp, Color(0x33FFFFFF), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.BookmarkBorder, null, tint = if (modern) MugiLibraryAccent.Normal else MugiLibraryAccent.VoyageGold, modifier = Modifier.size(16.dp))
        }
    }
    if (show) MugiCoverShelfDialog(mangaId, coverData) { show = false }
}
