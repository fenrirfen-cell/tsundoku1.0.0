package eu.kanade.presentation.library.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.category.visualName
import eu.kanade.tachiyomi.data.library.MugiReadingChoice
import eu.kanade.tachiyomi.data.library.MugiReadingChoice.Membership
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.model.Category
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Approved Signature palette for the cover shelf. */
object MugiShelfColors {
    val Page = Color(0xFF2C2C2E)
    val Text = Color(0xFFF1F3F5)
    val Muted = Color(0xFF9B9EA6)
    val Cyan = Color(0xFFCECED1)
    val Crimson = Color(0xFFE35D68)
    val Edge = Color(0xFF5C5C5E)
    val Close = Color(0xFFD1D9E0)
}

/** Cover height that fits the three 48 dp controls, the sort line and padding inside the cover. */
internal val MugiShelfMinHeight: Dp = 176.dp

/** Height that also fits the "COLLECTIONS" heading. */
private val MugiShelfRoomyHeight: Dp = 226.dp

private val HingeEasing = CubicBezierEasing(.22f, .74f, .2f, 1f)

/** The activity behind any Compose context (dialogs and themed wrappers included). */
internal fun android.content.Context.mugiFragmentActivity(): androidx.fragment.app.FragmentActivity? {
    var c: android.content.Context? = this
    while (c != null) {
        if (c is androidx.fragment.app.FragmentActivity) return c
        c = (c as? android.content.ContextWrapper)?.baseContext
    }
    return null
}

/**
 * MugiVerse Signature cover: the real cover with a small bookmark at its lower right. The bookmark
 * opens THIS cover in place on its left spine (0 → -112°, 440 ms); the stationary inside page
 * beneath shows My Library / Secret Library, the smart-sort line and Close cover. Card and page
 * sizes never change. When the cover is too short for three 48 dp controls (e.g. the small cover
 * on a phone's book page), the same choices open as a compact menu anchored to the bookmark.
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
    /**
     * Book page (owner-approved option A, Dec 18): the badge is the library button. Saved: solid cyan with a check and
     * "✓ In library" under the cover; tap asks "Remove from library?". Not saved: "+ Add to library"; tap saves.
     * Holding the badge still opens the collections (My Library / Secret Library / folder).
     */
    libraryButton: Boolean = false,
) {
    if (libraryButton && eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        androidx.compose.foundation.layout.Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            MugiHingedCoverBody(mangaId, coverData, open, onOpenChange, Modifier.fillMaxWidth(), onCoverClick, contentDescription, libraryButton = true)
        }
    } else {
        MugiHingedCoverBody(mangaId, coverData, open, onOpenChange, modifier, onCoverClick, contentDescription, libraryButton = false)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MugiHingedCoverBody(
    mangaId: Long,
    coverData: Any?,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier,
    onCoverClick: (() -> Unit)?,
    contentDescription: String?,
    libraryButton: Boolean,
) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val context = LocalContext.current
    val reduce = remember { mugiReduceMotion(context) }
    val shelf = rememberShelfState(mangaId, open, speaks = libraryButton) { onOpenChange(false) }
    BoxWithConstraints(modifier.aspectRatio(2f / 3f)) {
        val inPlace = maxHeight >= MugiShelfMinHeight
        // Modern (ref 02): the glass cover swings a little past upright on a soft spring and settles
        // as a thin sliver beside its spine; Voyage keeps its original 112° / 440 ms turn
        val angle by animateFloatAsState(
            targetValue = if (open && inPlace) (if (modern) -104f else -112f) else 0f,
            animationSpec = when {
                reduce -> tween(0)
                modern -> androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 260f)
                else -> tween(440, easing = HingeEasing)
            },
            label = "Signature cover",
        )
        val density = LocalDensity.current.density
        val shape = RoundedCornerShape(8.dp)
        if (inPlace && (open || angle < -0.5f)) {
            // the stationary inside page, same bounds as the cover (never a duplicate cover)
            MugiShelfPage(shelf, modern, roomy = maxHeight >= MugiShelfRoomyHeight, modifier = Modifier.matchParentSize().clip(shape), panelWidth = maxWidth)
        }
        // the real cover, hinged on its left edge; front art until -90°, then its reverse side
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    rotationY = angle
                    cameraDistance = (if (modern) 13f else 20f) * density
                    shadowElevation = if (angle < -1f) (14f * kotlin.math.sin(Math.toRadians(-angle.toDouble())).toFloat().coerceAtLeast(0f) + 4f) * density else 0f
                    this.shape = shape
                    clip = true
                },
        ) {
            if (angle > -90f) {
                eu.kanade.presentation.manga.components.MangaCover.Book(
                    shape = shape,
                    modifier = Modifier.matchParentSize().then(
                        if (modern) Modifier.drawWithContent {
                            drawContent()
                            // the glass catches less light as it turns away from you
                            val t = (-angle / 90f).coerceIn(0f, 1f)
                            if (t > 0f) drawRect(Color.Black.copy(alpha = 0.32f * t))
                        } else Modifier,
                    ),
                    data = coverData,
                    contentDescription = contentDescription ?: "",
                    onClick = if (!open) onCoverClick else null,
                )
            } else {
                CoverBack(modern, coverData, Modifier.matchParentSize().graphicsLayer { rotationY = 180f })
            }
        }
        // Modern (ref 02): a refined glass spine on the hinge, with two small knuckles, while it turns
        if (modern && inPlace && angle < -0.5f) {
            val shown = (-angle / 30f).coerceIn(0f, 1f)
            Canvas(Modifier.align(Alignment.CenterStart).width(6.dp).fillMaxHeight(0.96f).graphicsLayer { alpha = shown }) {
                val w = 2.dp.toPx()
                val x = 0f
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color(0x8CFFFFFF), Color(0x33FFFFFF), Color(0x73FFFFFF))),
                    topLeft = Offset(x, 0f), size = androidx.compose.ui.geometry.Size(w, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w),
                )
                listOf(0.22f, 0.78f).forEach { f ->
                    val kh = 12.dp.toPx()
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Color(0xB3FFFFFF), Color(0x40FFFFFF))),
                        topLeft = Offset(x - 0.5f.dp.toPx(), size.height * f - kh / 2), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), kh),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                    )
                }
            }
        }
        // the bookmark: compact glyph, 48 dp touch target; hidden while the cover is open in place
        val saved = shelf.shown != Membership.NONE
        var menu by remember { mutableStateOf(false) }
        if (!(open && inPlace) && angle > -1f) {
            Box(Modifier.align(Alignment.BottomEnd)) {
                Box(
                    Modifier
                        .size(48.dp)
                        .then(
                            if (libraryButton) {
                                Modifier.combinedClickable(
                                    role = Role.Button,
                                    onClickLabel = if (saved) "Remove from library" else "Add to library",
                                    onLongClickLabel = "Save privately, shelves",
                                    onLongClick = { menu = true },
                                    onClick = { shelf.libraryTap() },
                                )
                            } else {
                                Modifier.clickable(role = Role.Button, onClickLabel = "Choose collection") { onOpenChange(!open) }
                            },
                        )
                        .semantics {
                            this.contentDescription = "Collections"
                            stateDescription = when (shelf.shown) {
                                Membership.LIBRARY -> "In My Library"
                                Membership.SECRET -> "In Secret Library"
                                Membership.NONE -> "Not saved"
                            }
                        },
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    if (libraryButton && saved) {
                        // saved: solid cyan (red on a Secret Library book) with a dark bookmark and a check
                        Box(
                            Modifier.padding(end = 5.dp, bottom = 5.dp).size(width = 26.dp, height = 30.dp).clip(RoundedCornerShape(7.dp))
                                .background(eu.kanade.presentation.manga.MugiBook.glassAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (shelf.passed) Icons.Outlined.Lock else androidx.compose.material.icons.Icons.Filled.BookmarkAdded, contentDescription = null,
                                tint = Color(0xFF2A0508), modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        Box(
                            Modifier.padding(end = 5.dp, bottom = 5.dp).size(width = 26.dp, height = 30.dp).clip(RoundedCornerShape(7.dp))
                                .background(if (modern) Color(0xE618181A) else Color(0xE62A1A0E)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.BookmarkBorder, contentDescription = null,
                                tint = if (modern) MugiShelfColors.Cyan else MugiLibraryAccent.VoyageGold, modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (libraryButton) MugiLibraryMenu(shelf, menu) { menu = false }
                // small covers: the same choices anchored to the bookmark (no enlarged duplicate cover)
                if (!inPlace) {
                    DropdownMenu(
                        expanded = open, onDismissRequest = { onOpenChange(false) },
                        containerColor = if (modern) eu.kanade.presentation.components.MugiIslandLook.Sheet else Color(0xFFEAD9B5),
                    ) {
                        Column(Modifier.width(232.dp).padding(horizontal = 8.dp)) { ShelfControls(shelf, modern, roomy = false) }
                    }
                }
            }
        }
        shelf.Dialogs()
    }
    if (libraryButton) {
        // the small tag under the cover; the same action as the badge
        val saved = shelf.shown != Membership.NONE
        androidx.compose.material3.Text(
            if (shelf.passed && shelf.shown == Membership.SECRET) "Saved privately" else if (saved) "✓ In library" else "+ Add to library",
            color = eu.kanade.presentation.manga.MugiBook.glassAccent,
            fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.padding(top = 2.dp).heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button) { shelf.libraryTap() }
                .padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

/**
 * Book page: what holding the library button offers (owner, Dec 27). Not saved: add it, save it privately, or pick the
 * shelf yourself. Saved: another shelf, the other library, or take it out. A closed private book gets the "not saved"
 * list, so holding never gives it away.
 */
@Composable
private fun MugiLibraryMenu(shelf: ShelfState, expanded: Boolean, onDismiss: () -> Unit) {
    val kids = eu.kanade.tachiyomi.mugi.MugiSafety.isKids
    DropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp), containerColor = Color(0xFF1D1E21),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x2BFFFFFF)),
    ) {
        @Composable
        fun row(icon: ImageVector, text: String, color: Color = Color(0xFFF5F6F8), go: () -> Unit) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium) },
                leadingIcon = { Icon(icon, null, tint = color, modifier = Modifier.size(20.dp)) },
                onClick = { onDismiss(); go() },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        when (shelf.shown) {
            Membership.NONE -> {
                row(Icons.AutoMirrored.Outlined.MenuBook, "Add to Library") { shelf.libraryTap() }
                if (!kids) row(Icons.Outlined.Lock, "Save privately") { shelf.savePrivately() }
                if (shelf.folders.size > 1) row(Icons.Outlined.BookmarkAdd, "Pick a shelf") { shelf.pickShelf() }
            }
            Membership.LIBRARY -> {
                if (shelf.folders.size > 1) row(Icons.Outlined.BookmarkAdd, "Change shelf") { shelf.pickShelf() }
                if (!kids) row(Icons.Outlined.Lock, "Move to private") { shelf.savePrivately() }
                row(Icons.Outlined.BookmarkBorder, "Remove from Library", Color(0xFFFF8A8F)) { shelf.libraryTap() }
            }
            Membership.SECRET -> {
                if (shelf.folders.size > 1) row(Icons.Outlined.BookmarkAdd, "Change shelf") { shelf.pickShelf() }
                row(Icons.AutoMirrored.Outlined.MenuBook, "Move to my regular Library") { shelf.choose(false) }
                row(Icons.Outlined.BookmarkBorder, "Remove from Library", Color(0xFFFF8A8F)) { shelf.libraryTap() }
            }
        }
    }
}

/**
 * The round library button of the book page's Continue row: + when it isn't saved, a check when it is, a lock when you
 * saved it privately from here. Tap adds or asks to remove; holding opens [MugiLibraryMenu].
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MugiBookLibraryButton(mangaId: Long, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    val shelf = rememberShelfState(mangaId, menu, speaks = true) {}
    val shown = shelf.shown
    val lit = shown != Membership.NONE
    Box(modifier) {
        Box(
            Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color(0xB80A0A0B))
                .border(
                    if (lit) 1.5.dp else 1.dp,
                    if (lit) eu.kanade.presentation.manga.MugiBook.glassAccent else Color(0x33FFFFFF),
                    androidx.compose.foundation.shape.CircleShape,
                )
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = if (lit) "Remove from Library" else "Add to Library",
                    onLongClickLabel = "Save privately, shelves",
                    onLongClick = { menu = true },
                    onClick = { shelf.libraryTap() },
                )
                .semantics {
                    contentDescription = "Library"
                    stateDescription = when (shown) {
                        Membership.LIBRARY -> "In your Library"
                        Membership.SECRET -> "In your Private Library"
                        Membership.NONE -> "Not saved"
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                when (shown) {
                    Membership.NONE -> Icons.Outlined.Add
                    Membership.LIBRARY -> Icons.Outlined.Check
                    Membership.SECRET -> Icons.Outlined.Lock
                },
                contentDescription = null,
                tint = if (lit) eu.kanade.presentation.manga.MugiBook.glassAccent else Color(0xFFF5F6F8),
                modifier = Modifier.size(22.dp),
            )
        }
        MugiLibraryMenu(shelf, menu) { menu = false }
        shelf.Dialogs()
    }
}

/** The same button in the glass bar at the bottom of a book: a tap saves or removes, holding it has the rest. */
@Composable
fun MugiBookLibraryKey(mangaId: Long, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    val shelf = rememberShelfState(mangaId, menu, speaks = true) {}
    val shown = shelf.shown
    val ink = eu.kanade.presentation.components.MugiGlass.ink
    Box(modifier) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))
                .combinedClickable(
                    role = Role.Button, onClickLabel = if (shown != Membership.NONE) "Remove from Library" else "Add to Library", onLongClickLabel = "Save privately, shelves",
                    onLongClick = { menu = true }, onClick = { shelf.libraryTap() },
                )
                .semantics(mergeDescendants = true) {
                    stateDescription = when (shown) {
                        Membership.LIBRARY -> "In your Library"
                        Membership.SECRET -> "In your Private Library"
                        Membership.NONE -> "Not saved"
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                when (shown) {
                    Membership.NONE -> Icons.Outlined.Add
                    Membership.LIBRARY -> Icons.Outlined.Check
                    Membership.SECRET -> Icons.Outlined.Lock
                },
                contentDescription = null, tint = ink, modifier = Modifier.size(24.dp),
            )
            Text("Library", color = ink, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        }
        MugiLibraryMenu(shelf, menu) { menu = false }
        shelf.Dialogs()
    }
}

@Composable
private fun CoverBack(modern: Boolean, coverData: Any?, modifier: Modifier) {
    if (modern) {
        // Modern (ref 02): the back of a clear glass cover — the art seen through it, dimmed, with the rim
        Box(modifier.clip(RoundedCornerShape(8.dp))) {
            eu.kanade.presentation.manga.components.MangaCover.Book(modifier = Modifier.matchParentSize(), data = coverData, contentDescription = "", shape = RoundedCornerShape(8.dp))
            Box(
                Modifier.matchParentSize()
                    .background(Brush.horizontalGradient(listOf(Color(0xB318181A), Color(0x8C202022))))
                    .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, RoundedCornerShape(8.dp)),
            )
        }
        return
    }
    Box(
        modifier
            .background(Brush.horizontalGradient(listOf(Color(0xFF3A2010), Color(0xFF5A3418))))
            .padding(6.dp)
            .border(0.6.dp, Color(0x55D4AF65), RoundedCornerShape(5.dp)),
    )
}

/** Everything the inside page needs, read from the real records (never assumed). */
@Stable
private class ShelfState(
    val mangaId: Long,
    val scope: CoroutineScope,
    val context: android.content.Context,
    val close: () -> Unit,
    val mover: MugiPrivacyMover,
) {
    var favorite by mutableStateOf<Boolean?>(null)
    var folders by mutableStateOf<List<Category>>(emptyList())
    var auto by mutableStateOf<Category?>(null)
    var sorted by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var note by mutableStateOf<String?>(null)
    var speaks = false
    var confirmed by mutableStateOf<Membership?>(null)
    var pickFor by mutableStateOf<Boolean?>(null) // folder picker: add to (secret?)
    var moveFolder by mutableStateOf(false) // folder picker: change folder
    var confirmMove by mutableStateOf<Boolean?>(null)
    var confirmRemove by mutableStateOf(false)
    /** The book page's library button asked: "Remove from library?" with a red Remove. */
    var simpleRemove by mutableStateOf(false)
    var looking by mutableStateOf(false)
    var privateNow by mutableStateOf(false)
    var unlocked by mutableStateOf(false)
    /** Saved privately from this page (or opened on its own): this one book is open, the Private Library isn't. */
    var passed by mutableStateOf(false)

    val shown: Membership get() = MugiReadingChoice.visibleMembership(favorite == true, privateNow, unlocked || passed)

    suspend fun reload() {
        favorite = withContext(Dispatchers.IO) {
            runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId)?.favorite }.getOrNull()
        } ?: false
        folders = MugiAddToLibrary.folders(mangaId)
        auto = MugiAddToLibrary.autoTarget(mangaId, folders)
        sorted = true
        // looked up while you're on its page, so the shelf is picked before you tap
        if (auto == null && favorite == false && folders.isNotEmpty() && !looking) {
            looking = eu.kanade.tachiyomi.data.library.SmartCategories.enabled
            scope.launch {
                try { MugiAddToLibrary.lookedUp(mangaId, folders)?.let { auto = it } } finally { looking = false }
            }
        }
    }

    /** True once the record really is where it should be (read back after the commit). */
    private suspend fun committed(toSecret: Boolean, saved: Boolean): Boolean {
        val fav = withContext(Dispatchers.IO) {
            runCatching { Injekt.get<tachiyomi.domain.manga.interactor.GetManga>().await(mangaId)?.favorite }.getOrNull()
        }
        return fav == saved && (!saved || Vault.isPrivate(mangaId) == toSecret)
    }

    /** The check on the inside page, then the cover closes. Only after a verified commit. */
    private suspend fun succeed(target: Membership) {
        confirmed = target
        busy = false
        delay(300)
        close()
        delay(460)
        confirmed = null
    }

    private fun fail(message: String) {
        busy = false
        note = message
        // the book page's button has no line of its own to say it on
        if (speaks) android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
    }

    fun choose(toSecret: Boolean) {
        if (busy || favorite == null) return
        busy = true
        note = null
        scope.launch {
            val private = Vault.isPrivate(mangaId)
            // verification first whenever the Secret Library is involved (configured lock policy)
            if (MugiReadingChoice.needsVerify(toSecret, private, Vault.unlocked.value, Vault.protectPrivateLibrary.value)) {
                val activity = context.mugiFragmentActivity()
                    ?: return@launch fail("Verification isn't available here. Nothing changed.")
                val error = runCatching { Vault.authenticate(activity, "Secret Library") }.getOrElse { it.message ?: "Not verified" }
                if (error != null) return@launch fail(friendly(error))
            }
            when (MugiReadingChoice.saveStep(favorite == true, Vault.isPrivate(mangaId), toSecret)) {
                // already there: close quietly (no misleading message)
                MugiReadingChoice.SaveStep.NOTHING -> { busy = false; close() }
                MugiReadingChoice.SaveStep.CONFIRM_MOVE -> { busy = false; confirmMove = toSecret }
                MugiReadingChoice.SaveStep.ADD -> {
                    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
                    if (auto == null && modern && looking && !toSecret) {
                        MugiAddToLibrary.say(context.applicationContext, "Finding the right shelf…")
                        auto = MugiAddToLibrary.lookedUp(mangaId, folders, waitMs = 6_000)
                    }
                    val target = auto
                    when {
                        // known: saved right away (owner, Dec 30). "Change shelf" still opens the list
                        target != null && modern -> {
                            add(toSecret, MugiAddToLibrary.withDefault(target, folders))
                            if (favorite == true && !toSecret) MugiAddToLibrary.say(context.applicationContext, "Added to " + target.visualName(context))
                        }
                        target != null -> add(toSecret, listOf(target.id))
                        folders.isEmpty() -> add(toSecret, emptyList())
                        // smart sorting off or unsure: you pick the folder (reading isn't blocked)
                        else -> { busy = false; pickFor = toSecret }
                    }
                }
            }
        }
    }

    /**
     * Book page, regular side (owner, Dec 27): puts this book in the Private Library and stays right here, so you can
     * read on without switching. Putting a book IN shows nothing private, so it doesn't ask for your PIN. The flag goes
     * on before the book is saved: it never shows on the regular side, not even for a moment.
     */
    fun savePrivately() {
        if (busy || favorite == null) return
        // already private and closed: it's you first, then this book opens again
        if (Vault.isHidden(mangaId)) return openAgain()
        busy = true
        note = null
        scope.launch {
            val wasPrivate = Vault.isPrivate(mangaId)
            if (!wasPrivate && !Vault.addNow(listOf(mangaId))) return@launch fail("Couldn't save. Nothing changed. Try again.")
            // stays open on this page only; leaving it closes the book like any other private one
            Vault.givePass(mangaId, eu.kanade.tachiyomi.vault.BookPass.From.PAGE)
            // text recognised from its pages, and any background work on it, goes too
            if (!wasPrivate) runCatching { eu.kanade.presentation.more.MugiCompanionBackfill.onMadePrivate(setOf(mangaId)) }
            val ok = favorite == true || MugiAddToLibrary.save(mangaId, listOfNotNull(auto?.id))
            if (!ok || !committed(toSecret = true, saved = true)) {
                if (!wasPrivate) {
                    Vault.leavePass(mangaId, eu.kanade.tachiyomi.vault.BookPass.From.PAGE)
                    Vault.removeNow(listOf(mangaId))
                }
                reload()
                return@launch fail("Couldn't save. Nothing changed. Try again.")
            }
            reload()
            busy = false
            android.widget.Toast.makeText(context, "Saved privately. You can keep reading here.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** A closed private book met on the regular side: checks it's you, then opens this one book on this page. */
    fun openAgain() = eu.kanade.presentation.vault.withPrivateBook(context, mangaId) {}

    fun pickShelf() {
        if (shown == Membership.NONE) pickFor = eu.kanade.presentation.manga.MugiBook.secret.value else moveFolder = true
    }

    suspend fun add(toSecret: Boolean, cats: List<Long>) {
        busy = true
        // the privacy flag goes on BEFORE the book joins the library, so it never shows publicly
        val wasPrivate = Vault.isPrivate(mangaId)
        if (toSecret) Vault.add(listOf(mangaId))
        val ok = MugiAddToLibrary.save(mangaId, cats) && committed(toSecret, saved = true)
        if (!ok) {
            if (toSecret && !wasPrivate) Vault.remove(listOf(mangaId)) // failure changes nothing
            reload()
            return fail("Couldn't save. Nothing changed — try again.")
        }
        reload()
        succeed(if (toSecret) Membership.SECRET else Membership.LIBRARY)
    }

    /** One atomic move: the smart sorter's folder (or the one you pick) plus the collection, this book only. */
    fun move(toSecret: Boolean) {
        busy = true
        mover.start(listOf(mangaId), toSecret) { _, cancelled ->
            scope.launch {
                reload()
                when {
                    Vault.isPrivate(mangaId) == toSecret -> succeed(if (toSecret) Membership.SECRET else Membership.LIBRARY)
                    cancelled -> busy = false
                    else -> fail("Couldn't move it. Nothing changed.")
                }
            }
        }
    }

    /** Book page library button: saved → ask to remove; not saved → save (Secret Library when that book page is secret). */
    fun libraryTap() {
        when {
            favorite == null || busy -> Unit
            Vault.isHidden(mangaId) -> openAgain()
            favorite == true -> { simpleRemove = true; confirmRemove = true }
            else -> choose(toSecret = eu.kanade.presentation.manga.MugiBook.secret.value)
        }
    }

    fun remove() {
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { Injekt.get<eu.kanade.domain.manga.interactor.UpdateManga>().awaitUpdateFavorite(mangaId, false) }.getOrDefault(false)
            } && committed(false, saved = false)
            MugiAddToLibrary.version.value += 1
            reload()
            if (ok) { busy = false; close() } else fail("Couldn't remove it. Nothing changed.")
        }
    }

    fun changeFolder(cat: Category) {
        busy = true
        scope.launch {
            MugiAddToLibrary.move(mangaId, listOf(cat.id))
            reload()
            succeed(shown)
        }
    }

    private fun friendly(error: String): String = when {
        error.contains("cancel", true) || error.contains("negative", true) -> "Verification cancelled. Nothing changed."
        error.contains("screen lock", true) -> error
        error.contains("Already", true) -> "Verification is already open."
        else -> "Not verified. Nothing changed."
    }

    @Composable
    fun Dialogs() {
        mover.Host()
        val nav = cafe.adriel.voyager.navigator.LocalNavigator.current
        pickFor?.let { toSecret ->
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                val shelves = remember(folders) { folders.map { tachiyomi.core.common.preference.CheckboxState.State.None(it) } }
                eu.kanade.presentation.category.components.MugiAddToLibrarySheet(
                    shelves, auto, onDismissRequest = { pickFor = null },
                    onEditCategories = nav?.let { { it.push(eu.kanade.tachiyomi.ui.category.CategoryScreen()) } }, looking = looking,
                ) { ids, _ -> scope.launch { add(toSecret, ids) } }
            } else eu.kanade.presentation.reader.FolderPicker(folders, onDismiss = { pickFor = null }) { picked ->
                pickFor = null
                scope.launch { add(toSecret, listOf(picked.id)) }
            }
        }
        if (moveFolder) {
            eu.kanade.presentation.reader.FolderPicker(folders, onDismiss = { moveFolder = false }) { picked ->
                moveFolder = false
                changeFolder(picked)
            }
        }
        confirmMove?.let { toSecret ->
            AlertDialog(
                onDismissRequest = { confirmMove = null },
                title = { Text(if (toSecret) "Move to Secret Library?" else "Move to My Library?") },
                text = { Text("The same book moves with its chapters, progress, downloads and tracking. Nothing is copied.") },
                confirmButton = { TextButton(onClick = { confirmMove = null; move(toSecret) }) { Text("Move") } },
                dismissButton = { TextButton(onClick = { confirmMove = null }) { Text("Cancel") } },
            )
        }
        if (confirmRemove && simpleRemove) {
            AlertDialog(
                onDismissRequest = { confirmRemove = false; simpleRemove = false },
                title = { Text("Remove from library?") },
                text = { Text("Your reading progress and downloads stay saved. You can add it again any time.") },
                confirmButton = {
                    TextButton(onClick = { confirmRemove = false; simpleRemove = false; remove() }) {
                        Text("Remove", color = Color(0xFFFF5C5C))
                    }
                },
                dismissButton = { TextButton(onClick = { confirmRemove = false; simpleRemove = false }) { Text("Cancel") } },
            )
        } else if (confirmRemove) {
            AlertDialog(
                onDismissRequest = { confirmRemove = false },
                title = { Text(if (privateNow) "Remove from Secret Library?" else "Remove from My Library?") },
                text = { Text("Your reading progress and history stay. You can save it again any time.") },
                confirmButton = { TextButton(onClick = { confirmRemove = false; remove() }) { Text("Remove") } },
                dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun rememberShelfState(mangaId: Long, open: Boolean, speaks: Boolean = false, close: () -> Unit): ShelfState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val mover = rememberMugiPrivacyMover()
    val state = remember(mangaId) { ShelfState(mangaId, scope, context, close, mover) }
    val unlocked by Vault.unlocked.collectAsState()
    val privateIds by Vault.privateIds.collectAsState()
    val pass by Vault.pass.collectAsState()
    val version by MugiAddToLibrary.version.collectAsState()
    state.unlocked = unlocked
    state.speaks = speaks
    state.privateNow = mangaId in privateIds
    state.passed = pass?.mangaId == mangaId
    // read on opening (and after any save), off the UI thread; never on scroll or composition
    LaunchedEffect(mangaId, open, version) { if (open || state.favorite == null) state.reload() }
    // a lock clears private indicators and abandons anything pending
    LaunchedEffect(unlocked) {
        if (!unlocked) {
            state.confirmMove = null
            if (state.confirmed == Membership.SECRET) state.confirmed = null
        }
    }
    return state
}

/** The inside page: approved Signature layout (charcoal paper in Modern, parchment in Voyage). */
@Composable
private fun MugiShelfPage(shelf: ShelfState, modern: Boolean, roomy: Boolean, modifier: Modifier, panelWidth: Dp = 232.dp) {
    if (modern) {
        // Modern (refs 01 / 02): the Collections panel in the shared smoked glass, same footprint as the cover
        Box(modifier.mugiReadGlassPanelCompat(RoundedCornerShape(8.dp))) {
            Column(
                Modifier.matchParentSize().padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) { ShelfControls(shelf, modern, roomy, panelWidth - 14.dp) }
        }
        return
    }
    Box(
        modifier
            .background(Brush.horizontalGradient(listOf(Color(0xFFD9C49A), Color(0xFFEAD9B5))))
            .border(1.dp, Color(0xFFB89868), RoundedCornerShape(8.dp))
            .paperGrain(false),
    ) {
        Image(
            painterResource(eu.kanade.tachiyomi.R.drawable.continue_reading_parchment),
            contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.matchParentSize(),
        )
        // the page stack's edge on the right (stationary)
        Box(
            Modifier.align(Alignment.CenterEnd).width(3.dp).fillMaxHeight(0.97f)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x66B89868)))),
        )
        Column(
            Modifier.matchParentSize().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) { ShelfControls(shelf, modern, roomy) }
    }
}

private fun Modifier.mugiReadGlassPanelCompat(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.clip(shape).background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, shape)

/** Grain: a few hundred faint specks drawn once per size (no allocation per frame). */
private fun Modifier.paperGrain(modern: Boolean): Modifier = drawWithCache {
    val rnd = java.util.Random(7)
    val specks = List(260) { Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height) }
    val color = if (modern) Color(0x0FFFFFFF) else Color(0x14000000)
    onDrawWithContent {
        drawContent()
        specks.forEach { drawCircle(color, radius = 0.8f, center = it) }
    }
}

@Composable
private fun ShelfControls(shelf: ShelfState, modern: Boolean, roomy: Boolean, panelWidth: Dp = 232.dp) {
    // Modern: labels sized to the panel so "My Library" / "Secret Library" stay on one line where
    // they fit (they wrap only on very narrow panels, e.g. a Fold cover screen with large text).
    // The width comes from the caller: no BoxWithConstraints here (this also runs inside a menu,
    // which measures intrinsics).
    ShelfControlsBody(shelf, modern, roomy, if (!modern || panelWidth >= 150.dp) 14.sp else 13.sp)
}

@Composable
private fun ShelfControlsBody(shelf: ShelfState, modern: Boolean, roomy: Boolean, labelSize: androidx.compose.ui.unit.TextUnit) {
    val ink = if (modern) MugiShelfColors.Text else Color(0xFF2E1A0B)
    val muted = if (modern) MugiShelfColors.Muted else Color(0xFF6B4A2A)
    val normalAccent = if (modern) MugiShelfColors.Cyan else Color(0xFF8A6526)
    val secretAccent = if (modern) MugiShelfColors.Crimson else Color(0xFFB8323E)
    val shown = shelf.confirmed ?: shelf.shown
    if (roomy) {
        Text(
            "COLLECTIONS", color = if (modern) Color(0xFFC9D1D9) else muted, fontSize = 11.sp, letterSpacing = if (modern) 3.sp else 2.5.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
        // small ornament: two lines and a diamond
        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
            val cy = size.height / 2
            val cx = size.width / 2
            val line = if (modern) Color(0xFF5E5E60) else Color(0x998A6526)
            val gapX = if (modern) 6f else 9f
            drawLine(if (modern) Color(0x40FFFFFF) else line, Offset(size.width * (if (modern) 0.08f else 0.16f), cy), Offset(cx - gapX, cy), strokeWidth = if (modern) 1f else 1.2f)
            drawLine(if (modern) Color(0x40FFFFFF) else line, Offset(cx + gapX, cy), Offset(size.width * (if (modern) 0.92f else 0.84f), cy), strokeWidth = if (modern) 1f else 1.2f)
            if (modern) {
                // Modern (ref 02): a hairline with a small light in the middle
                drawCircle(Color(0xFFC9D1D9), radius = 2.2f, center = Offset(cx, cy))
            } else {
                val d = 5f
                drawPath(
                    androidx.compose.ui.graphics.Path().apply { moveTo(cx, cy - d); lineTo(cx + d, cy); lineTo(cx, cy + d); lineTo(cx - d, cy); close() },
                    line,
                )
            }
        }
    }
    // owner (Dec 16): while you're in the Secret Library, adding a book offers the Secret Library first; elsewhere My
    // Library stays first. Only the order changes — choosing still goes through the same checks.
    val secretFirst = eu.kanade.tachiyomi.vault.Vault.currentView().secret
    val libraryRow: @Composable () -> Unit = {
    ShelfRow(
        label = "My Library",
        icon = Icons.Outlined.BookmarkAdd,
        accent = normalAccent,
        ink = ink,
        checked = shown == Membership.LIBRARY,
        animateCheck = shelf.confirmed == Membership.LIBRARY,
        enabled = !shelf.busy,
        onClick = { shelf.choose(false) },
        onRemove = if (shelf.shown == Membership.LIBRARY) { { shelf.confirmRemove = true } } else null,
        onChangeFolder = if (shelf.shown == Membership.LIBRARY && shelf.folders.size > 1) { { shelf.moveFolder = true } } else null,
        modern = modern,
        labelSize = labelSize,
    )
    }
    val secretRow: @Composable () -> Unit = {
    ShelfRow(
        label = "Secret Library",
        icon = Icons.Outlined.Lock,
        accent = secretAccent,
        ink = ink,
        checked = shown == Membership.SECRET,
        animateCheck = shelf.confirmed == Membership.SECRET,
        enabled = !shelf.busy,
        onClick = { shelf.choose(true) },
        onRemove = if (shelf.shown == Membership.SECRET) { { shelf.confirmRemove = true } } else null,
        onChangeFolder = if (shelf.shown == Membership.SECRET && shelf.folders.size > 1) { { shelf.moveFolder = true } } else null,
        modern = modern,
        labelSize = labelSize,
    )
    }
    if (secretFirst) secretRow() else libraryRow()
    HorizontalDivider(color = if (modern) Color(0x26FFFFFF) else Color(0xFF8A6526).copy(alpha = 0.5f), thickness = 1.dp, modifier = Modifier.padding(horizontal = 4.dp))
    if (secretFirst) libraryRow() else secretRow()
    if (modern) HorizontalDivider(color = Color(0x26FFFFFF), thickness = 1.dp, modifier = Modifier.padding(horizontal = 4.dp))
    // small muted smart-sort line, or the outcome of a failed attempt (actionable, never a false success)
    val line = shelf.note ?: when {
        !shelf.sorted -> " "
        !eu.kanade.tachiyomi.data.library.SmartCategories.enabled -> "✧ Smart sort off · you pick a folder"
        shelf.auto != null -> "✧ Smart sort · ${shelf.auto!!.name}"
        else -> "✧ Smart sort unsure · you pick a folder"
    }
    Text(
        line, color = if (shelf.note != null) ink else muted, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
    // Close cover: full width, subtle outline, book icon
    if (modern) {
        // Modern (ref 02): a slim glass button, proportionate to the panel (still 40 dp to tap)
        val pill = RoundedCornerShape(12.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clip(pill)
                .background(Color(0x14FFFFFF))
                .border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, pill)
                .clickable(role = Role.Button, onClickLabel = "Close cover") { shelf.close() }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = MugiShelfColors.Close, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("Close cover", color = MugiShelfColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Color(0xFF8A6526), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClickLabel = "Close cover") { shelf.close() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Close cover", color = ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ShelfRow(
    label: String,
    icon: ImageVector,
    accent: Color,
    ink: Color,
    checked: Boolean,
    animateCheck: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
    onChangeFolder: (() -> Unit)?,
    modern: Boolean = false,
    labelSize: androidx.compose.ui.unit.TextUnit = 14.sp,
) {
    var menu by remember { mutableStateOf(false) }
    val checkScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(if (animateCheck) 280 else 0),
        label = "check",
    )
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (modern) 44.dp else 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = label,
                    onLongClickLabel = if (onRemove != null) "More options" else null,
                    onLongClick = if (onRemove != null || onChangeFolder != null) { { menu = true } } else null,
                    onClick = onClick,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    stateDescription = if (checked) "Saved here" else "Not saved here"
                    val actions = buildList {
                        onChangeFolder?.let { add(CustomAccessibilityAction("Change folder") { it(); true }) }
                        onRemove?.let { add(CustomAccessibilityAction("Remove from $label") { it(); true }) }
                    }
                    if (actions.isNotEmpty()) customActions = actions
                }
                .padding(horizontal = if (modern) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(if (modern) 19.dp else 22.dp))
            Spacer(Modifier.width(if (modern) 7.dp else 8.dp))
            Text(label, color = ink, fontSize = labelSize, lineHeight = labelSize * 1.15f, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (checkScale > 0f) {
                Icon(Icons.Outlined.Check, null, tint = accent, modifier = Modifier.size(if (modern) 18.dp else 22.dp).graphicsLayer { scaleX = checkScale; scaleY = checkScale; alpha = checkScale })
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            onChangeFolder?.let { DropdownMenuItem(text = { Text("Change folder") }, onClick = { menu = false; it() }) }
            onRemove?.let { DropdownMenuItem(text = { Text("Remove from $label") }, onClick = { menu = false; it() }) }
        }
    }
}
