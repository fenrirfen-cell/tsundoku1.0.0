package eu.kanade.presentation.vault

import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import eu.kanade.presentation.components.mugiPick
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.imageResource
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.CollectionsBookmark
import eu.kanade.presentation.components.LockedReadTab
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import tachiyomi.presentation.core.components.MugiCheckbox as Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import tachiyomi.presentation.core.components.MugiSwitch as Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.library.components.MugiCollectorBook
import eu.kanade.presentation.library.components.VaultColors
import eu.kanade.presentation.library.components.bookStatusOf
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.vault.Vault
import kotlinx.coroutines.launch
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.MangaCover
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private val Serif get() = eu.kanade.presentation.components.MugiPlayfair

private fun android.content.Context.findFragmentActivity(): FragmentActivity? =
    generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<FragmentActivity>().firstOrNull()

private fun reduceMotion(context: android.content.Context): Boolean =
    eu.kanade.tachiyomi.EmbeddedHost.reduceMotion?.invoke() == true || runCatching {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

/** Keeps private screens out of screenshots and the recent-apps preview. */
@Composable
private fun SecureWindow() {
    val activity = LocalContext.current.findFragmentActivity()
    DisposableEffect(activity) {
        // the whole of Read is shielded from HomeScreen while private mode is on; here only the gate
        // and the Private Library screen itself (unless recordings are allowed)
        val shield = !Vault.allowRecording.value
        if (shield) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (shield && !(Vault.unlocked.value && !Vault.allowRecording.value)) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private fun Modifier.walnut(): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2A170C), VaultColors.Background, Color(0xFF0E0704))))
    var y = 0f
    var i = 0
    while (y < size.height) {
        drawLine(Color(0x12000000), Offset(0f, y), Offset(size.width, y + 5f), 2f)
        y += 18f + (i % 4) * 7f
        i++
    }
}

/** Soft warm light over a shelf (no harsh spotlights). */
fun Modifier.vaultShelfLighting(): Modifier = drawBehind {
    if (size.width > 0f && size.height > 0f) {
        drawRect(
            Brush.radialGradient(
                listOf(Color(0xFFFFD397).copy(alpha = 0.13f), Color(0xFFFFB45C).copy(alpha = 0.04f), Color.Transparent),
                center = Offset(size.width / 2f, 0f),
                radius = size.width * 0.65f,
            ),
        )
    }
}

@Composable
private fun GoldButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, filled: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (filled) Brush.verticalGradient(listOf(Color(0xFFF6D88E), Color(0xFFD4AF65), Color(0xFFA87832))) else SolidColor(Color(0x66140B05)))
            .border(1.dp, VaultColors.Gold, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (filled) Color(0xFF2B1A0C) else VaultColors.Ivory
        icon?.let {
            Icon(it, contentDescription = null, tint = if (filled) tint else VaultColors.Gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = tint, fontFamily = Serif, fontWeight = if (filled) FontWeight.Bold else FontWeight.Medium, fontSize = 16.sp, maxLines = 1)
    }
}

/** A small brass lantern (the lantern artwork) beside vault titles. */
@Composable
private fun VaultLantern() {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_lantern),
        contentDescription = null,
        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        modifier = Modifier.width(15.dp).height(32.dp),
    )
}

@Composable
private fun TitleBar(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back", onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = VaultColors.Gold)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            VaultLantern()
            Text(
                title,
                color = Color(0xFFF2D592),
                fontFamily = eu.kanade.presentation.components.MugiCinzel,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp),
            )
            VaultLantern()
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { action?.invoke() }
    }
}

/* ───────────── the cabinet (locked, opening) ───────────── */

/**
 * The cabinet from the approved artwork, laid out on its 1080 × 1280 reference canvas: back wall
 * and doors at (134, 134), padlock in a 180 × 180 box at (450, 600), the frame over the door
 * edges. [opened] releases the padlock (0–200 ms) and swings the doors out on their hinges
 * (200–700 ms); they stay visible as slim edges.
 */
@Composable
private fun VaultCabinet(
    opened: Boolean,
    reduce: Boolean,
    modifier: Modifier = Modifier,
    inside: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    front: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
) {
    val lock by animateFloatAsState(if (opened) 1f else 0f, tween(if (reduce) 0 else 100), label = "padlock")
    val doors by animateFloatAsState(
        if (opened) 1f else 0f,
        tween(if (reduce) 0 else 400, delayMillis = if (opened && !reduce) 100 else 0, easing = FastOutSlowInEasing),
        label = "doors",
    )
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // keep the cabinet artwork's own proportions (1080 × 1280): never stretched to the space
        val w = if (maxWidth / maxHeight > 1080f / 1280f) maxHeight * (1080f / 1280f) else maxWidth
        val h = w * (1280f / 1080f)
        fun x(v: Float) = w * (v / 1080f)
        fun y(v: Float) = h * (v / 1280f)
        Box(Modifier.size(w, h)) {
        val res = androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.vault_shelf_background)
        androidx.compose.foundation.Image(res, null, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, modifier = Modifier.offset(x(134f), y(134f)).size(x(836f), y(1060f)))
        Box(Modifier.offset(x(134f), y(134f)).size(x(836f), y(1060f)).androidxClip(), content = inside)
        listOf(true, false).forEach { left ->
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(if (left) eu.kanade.tachiyomi.R.drawable.vault_door_left else eu.kanade.tachiyomi.R.drawable.vault_door_right),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier
                    .offset(if (left) x(134f) else x(552f), y(134f))
                    .size(x(418f), y(1060f))
                    .graphicsLayer {
                        rotationY = (if (left) 82f else -82f) * doors
                        transformOrigin = TransformOrigin(if (left) 0f else 1f, 0.5f)
                        cameraDistance = 24f * density
                    },
            )
        }
        if (lock < 1f) {
            val side = minOf(x(180f), y(180f))
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.vault_padlock),
                contentDescription = if (opened) null else "Locked",
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier
                    .offset(x(540f) - side / 2, y(690f) - side / 2 + 26.dp * lock)
                    .size(side)
                    .graphicsLayer { alpha = 1f - lock; rotationZ = 14f * lock },
            )
        }
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.vault_cabinet_frame),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        front()
        }
    }
}

private fun Modifier.androidxClip(): Modifier = this.clipToBounds()

/** The plaque artwork with its title written on it. */
@Composable
private fun Plaque(text: String, modifier: Modifier = Modifier) {
    Box(modifier.height(72.dp).aspectRatio900(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.vault_plaque),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
        // live text centred inside the plaque's wooden inset (never clipped or stretched)
        BoxWithConstraints(
            Modifier.matchParentSize().padding(horizontal = maxOf(14.dp, 0.dp)).fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val inset = maxWidth * 0.72f
            val fit = (inset.value / (text.length.coerceAtLeast(1) * 0.68f)).coerceIn(9f, 21f)
            Text(
                text,
                color = Color(0xFFF2D592),
                fontFamily = eu.kanade.presentation.components.MugiCinzel,
                fontWeight = FontWeight.Bold,
                fontSize = fit.sp,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(inset),
            )
        }
    }
}

private fun Modifier.aspectRatio900(): Modifier = this.then(Modifier.aspectRatio(900f / 445f))

/** The decorated top shelf (books, globe, ship) with a small title. */
@Composable
private fun TopShelf(title: String) {
    Box(Modifier.fillMaxWidth().aspectRatioTop(), contentAlignment = Alignment.TopCenter) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.vault_top_shelf),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
        Row(
            Modifier.padding(top = 2.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xE6EAD7A8)).border(1.dp, VaultColors.Gold, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = Color(0xFF2E180A), modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = Color(0xFF2E180A), fontFamily = eu.kanade.presentation.components.MugiCinzel, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

private fun Modifier.aspectRatioTop(): Modifier = this.then(Modifier.aspectRatio(1080f / 378f))

/** The locked cabinet with Unlock; used by the Private Library and by "Lock entire Read mode". */
@Composable
fun LockedCabinet(title: String = "Private Library", onUnlocked: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TopShelf(title)
        VaultCabinet(opened = false, reduce = true, modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Plaque(title)
                Spacer(Modifier.height(10.dp))
                GoldButton(if (busy) "Checking…" else if (title == "Private Library") "Unlock Vault" else "Unlock", filled = true, modifier = Modifier.widthIn(min = 170.dp)) {
                    val activity = context.findFragmentActivity() ?: return@GoldButton
                    if (busy) return@GoldButton
                    busy = true
                    scope.launch {
                        error = Vault.unlock(activity)
                        busy = false
                        if (error == null) onUnlocked()
                    }
                }
                error?.let {
                    Text(
                        it,
                        color = Color(0xFFF2B8A8),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xCC1A0E06)).padding(8.dp),
                    )
                }
            }
        }
    }
}

/* ───────────── Private Library ───────────── */

private enum class VaultSort(val label: String) { TITLE("Title"), RECENT("Recently read"), PROGRESS("Most read") }
private enum class VaultFilter(val label: String) { ALL("All"), UNREAD("Unread"), READING("Reading"), DONE("Completed") }

class PrivateLibraryScreen : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        LaunchedEffect(Unit) { Vault.ensureLoaded() }
        val unlocked by Vault.unlocked.collectAsState()
        // the locked cabinet is generic art and may be captured; private books never can
        if (unlocked) SecureWindow()
        val reduce = remember { reduceMotion(context) || Vault.revealAnimation.value == Vault.RevealAnimation.NONE }
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // Modern: the graphite vault (doors slide open only after a real unlock)
        var revealing by remember { mutableStateOf(false) }
        // Silent Reveal: the vault / cabinet is only a way in. After a verified reveal (and its door
        // animation) it goes straight back to the one library, now showing private books too.
        if (unlocked && !revealing) {
            LaunchedEffect(Unit) { navigator.pop() }
            Box(Modifier.fillMaxSize().background(eu.kanade.presentation.components.MugiIslandLook.base()))
            return
        }
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern && (!unlocked || revealing)) {
            ModernVaultLocked(
                unlocked = unlocked,
                revealing = revealing,
                reduce = reduce,
                onBack = { navigator.pop() },
                onSettings = { navigator.push(ReadPrivacySettingsScreen()) },
                onVerified = { revealing = true },
                onRevealDone = { revealing = false },
            )
            return
        }
        Box(Modifier.fillMaxSize().walnut().padding(top = top)) {
            if (!unlocked) {
                Column(Modifier.fillMaxSize()) {
                    TitleBar("Private Library", onBack = { navigator.pop() }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Read privacy settings", tint = VaultColors.Gold, modifier = Modifier.clip(CircleShape).clickable { navigator.push(ReadPrivacySettingsScreen()) }.padding(10.dp))
                    }
                    LockedCabinet()
                }
            } else {
                UnlockedLibrary(reduce = reduce, onBack = { navigator.pop() })
            }
        }
    }
}

@Composable
private fun UnlockedLibrary(reduce: Boolean, onBack: () -> Unit) {
    val navigator = LocalNavigator.currentOrThrow
    val libraryFlow = remember { Injekt.get<GetLibraryManga>().subscribe() }
    val library by libraryFlow.collectAsState(initial = null)
    val privateIds by Vault.privateIds.collectAsState()
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(0) } // 0 all, 1 manga, 2 novels
    var sort by remember { mutableStateOf(VaultSort.TITLE) }
    var filter by remember { mutableStateOf(VaultFilter.ALL) }
    var sortOpen by remember { mutableStateOf(false) }
    var filterOpen by remember { mutableStateOf(false) }
    // the doors: they were just opened, so swing them out
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    val shelfAlpha by animateFloatAsState(if (opened) 1f else 0f, tween(if (reduce) 0 else 150, delayMillis = if (reduce) 0 else 500), label = "shelf")

    val books = remember(library, privateIds, query, kind, sort, filter) {
        library.orEmpty()
            .filter { it.manga.id in privateIds }
            .filter { kind == 0 || (kind == 2) == it.manga.isNovel }
            .filter { query.isBlank() || it.manga.title.contains(query.trim(), ignoreCase = true) }
            .filter {
                val st = bookStatusOf(it.readCount, it.totalChapters, it.manga.status)
                when (filter) {
                    VaultFilter.ALL -> true
                    VaultFilter.UNREAD -> st == eu.kanade.presentation.library.components.BookReadingStatus.UNREAD
                    VaultFilter.READING -> st == eu.kanade.presentation.library.components.BookReadingStatus.READING
                    VaultFilter.DONE -> st == eu.kanade.presentation.library.components.BookReadingStatus.COMPLETED
                }
            }
            .let { list ->
                when (sort) {
                    VaultSort.TITLE -> list.sortedBy { it.manga.title.lowercase() }
                    VaultSort.RECENT -> list.sortedByDescending { it.lastRead }
                    VaultSort.PROGRESS -> list.sortedByDescending { it.readCount }
                }
            }
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
        ModernUnlockedLibrary(
            books = books, loading = library == null, emptyVault = privateIds.isEmpty(),
            query = query, onQuery = { query = it }, kind = kind, onKind = { kind = it },
            bottom = bottom, onBack = onBack,
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        TitleBar("Private Library", onBack = onBack) {
            Icon(Icons.Filled.Settings, contentDescription = "Read privacy settings", tint = VaultColors.Gold, modifier = Modifier.clip(CircleShape).clickable { navigator.push(ReadPrivacySettingsScreen()) }.padding(10.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            GoldButton("Lock again", Icons.Filled.Lock) { Vault.lock() }
            GoldButton("Add Books", Icons.Filled.Add) { navigator.push(VaultAddBooksScreen()) }
        }
        // search · sort · filter
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(44.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, VaultColors.Gold, RoundedCornerShape(22.dp)).background(Color(0x66140B05)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = VaultColors.Gold, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search books…", color = Color(0xFFB8A88C), fontFamily = Serif, fontSize = 15.sp)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = VaultColors.Ivory, fontSize = 15.sp), cursorBrush = SolidColor(VaultColors.Gold), modifier = Modifier.fillMaxWidth())
            }
            Box {
                Text("☰ ${sort.label} ▾", color = VaultColors.Ivory, fontFamily = Serif, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { sortOpen = true }.padding(horizontal = 8.dp, vertical = 12.dp))
                DropdownMenu(sortOpen, { sortOpen = false }, containerColor = Color(0xFF2A1A0E)) {
                    VaultSort.entries.forEach { s -> DropdownMenuItem(text = { Text(s.label, color = VaultColors.Ivory) }, onClick = { sort = s; sortOpen = false }) }
                }
            }
            Box {
                Text("▼ ${filter.label}", color = VaultColors.Ivory, fontFamily = Serif, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { filterOpen = true }.padding(horizontal = 8.dp, vertical = 12.dp))
                DropdownMenu(filterOpen, { filterOpen = false }, containerColor = Color(0xFF2A1A0E)) {
                    VaultFilter.entries.forEach { f -> DropdownMenuItem(text = { Text(f.label, color = VaultColors.Ivory) }, onClick = { filter = f; filterOpen = false }) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(18.dp)).border(1.dp, VaultColors.Gold.copy(alpha = 0.8f), RoundedCornerShape(18.dp))) {
                listOf("All", "Manga", "Novels").forEachIndexed { i, l ->
                    val on = i == kind
                    Text(
                        l,
                        color = if (on) Color(0xFF2B1A0C) else VaultColors.Ivory,
                        fontFamily = Serif,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (on) Brush.verticalGradient(listOf(Color(0xFFF6D88E), Color(0xFFA87832))) else SolidColor(Color.Transparent))
                            .clickable { kind = i }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text("${books.size} ${if (books.size == 1) "book" else "books"}", color = VaultColors.Ivory, fontFamily = Serif, fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))
        // the cabinet: doors swung open at the sides, shelves inside
        VaultCabinet(opened = opened, reduce = reduce, modifier = Modifier.fillMaxWidth().weight(1f), inside = {
            BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = shelfAlpha }) {
                val columns = (maxWidth.value / 112f).toInt().coerceIn(2, 8).let { if (maxWidth < 360.dp) 3.coerceAtMost(it.coerceAtLeast(3)) else it }
                if (library == null) {
                    Text("Opening…", color = VaultColors.Ivory, modifier = Modifier.align(Alignment.Center))
                } else if (books.isEmpty()) {
                    Column(Modifier.align(Alignment.Center).padding(20.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xB31A0E06)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (privateIds.isEmpty()) "The cabinet is empty" else "No books match", color = Color(0xFFF2D592), fontFamily = Serif, fontSize = 19.sp)
                        Text(
                            if (privateIds.isEmpty()) "Use Add Books to move books here. They keep their progress and downloads." else "Try another search or filter.",
                            color = Color(0xFFE0D0B0),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    val rows = remember(books, columns) { books.chunked(columns) }
                    LazyColumn(Modifier.fillMaxSize(), state = tachiyomi.presentation.core.components.rememberToTopList(), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)) {
                        items(rows, key = { row -> row.joinToString("|") { it.manga.id.toString() } }) { row ->
                            Column(Modifier.fillMaxWidth().vaultShelfLighting()) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                                    row.forEach { lm -> VaultBookCell(lm, Modifier.weight(1f)) { navigator.push(MangaScreen(lm.manga.id)) } }
                                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                                // the shelf plank from the artwork, repeated for every row
                                androidx.compose.foundation.Image(
                                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.vault_shelf_row),
                                    contentDescription = null,
                                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxWidth().height(22.dp).offset(y = (-8).dp),
                                )
                            }
                        }
                    }
                }
            }
        })
        Spacer(Modifier.height(bottom + 8.dp))
    }
}

@Composable
private fun VaultBookCell(lm: LibraryManga, modifier: Modifier, onClick: () -> Unit) {
    val m = lm.manga
    val cover = remember(m.id, m.coverLastModified, m.thumbnailUrl) { MangaCover(m.id, m.source, m.favorite, m.thumbnailUrl, m.coverLastModified) }
    Column(modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        MugiCollectorBook(
            cover = cover,
            status = bookStatusOf(lm.readCount, lm.totalChapters, m.status),
            readCount = lm.readCount,
            totalChapters = lm.totalChapters,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(m.title, color = VaultColors.Ivory, fontFamily = Serif, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
}

/* ───────────── Add Books ───────────── */

class VaultAddBooksScreen : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        SecureWindow()
        val unlocked by Vault.unlocked.collectAsState()
        // protection can only be changed while the cabinet is open
        LaunchedEffect(unlocked) { if (!unlocked) navigator.pop() }
        val libraryFlow = remember { Injekt.get<GetLibraryManga>().subscribe() }
        val library by libraryFlow.collectAsState(initial = emptyList())
        val categoriesFlow = remember { Injekt.get<GetCategories>().subscribe() }
        val categories by categoriesFlow.collectAsState(initial = emptyList())
        val privateIds by Vault.privateIds.collectAsState()
        var query by remember { mutableStateOf("") }
        var selected by remember { mutableStateOf(setOf<Long>()) }
        var message by remember { mutableStateOf<String?>(null) }
        val list = remember(library, query) {
            library.filter { query.isBlank() || it.manga.title.contains(query.trim(), true) }.sortedBy { it.manga.title.lowercase() }
        }
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(Modifier.fillMaxSize().walnut().padding(top = top)) {
            TitleBar("Add Books", onBack = { navigator.pop() })
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(44.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, VaultColors.Gold, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = VaultColors.Gold, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search your library…", color = Color(0xFFB8A88C), fontSize = 15.sp)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = VaultColors.Ivory, fontSize = 15.sp), cursorBrush = SolidColor(VaultColors.Gold), modifier = Modifier.fillMaxWidth())
                }
            }
            if (categories.isNotEmpty()) {
                Text("Select a collection", color = Color(0xFFB8A88C), fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 4.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.filter { !it.isSystemCategory }.forEach { c ->
                        Text(
                            c.name,
                            color = VaultColors.Ivory,
                            fontFamily = Serif,
                            fontSize = 14.sp,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, VaultColors.Gold.copy(alpha = 0.8f), RoundedCornerShape(16.dp)).clickable {
                                selected = selected + library.filter { c.id in it.categories }.map { it.manga.id }
                            }.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = tachiyomi.presentation.core.components.rememberToTopList(careful = true), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(list, key = { it.manga.id }) { lm ->
                    val id = lm.manga.id
                    val isPrivate = id in privateIds
                    Row(
                        Modifier.fillMaxWidth().clickable { selected = if (id in selected) selected - id else selected + id }.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = id in selected,
                            onCheckedChange = { selected = if (it) selected + id else selected - id },
                            colors = CheckboxDefaults.colors(checkedColor = VaultColors.Gold, uncheckedColor = VaultColors.Gold.copy(alpha = 0.7f), checkmarkColor = Color(0xFF2B1A0C)),
                        )
                        eu.kanade.presentation.manga.components.MangaCover.Book(
                            data = MangaCover(id, lm.manga.source, lm.manga.favorite, lm.manga.thumbnailUrl, lm.manga.coverLastModified),
                            modifier = Modifier.width(40.dp).border(1.dp, VaultColors.Gold, RoundedCornerShape(4.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(lm.manga.title, color = VaultColors.Ivory, fontFamily = Serif, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                (if (lm.manga.isNovel) "Novel" else "Manga") + if (isPrivate) " · in the Private Library" else "",
                                color = if (isPrivate) VaultColors.Gold else Color(0xFFB8A88C),
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
            message?.let { Text(it, color = VaultColors.Gold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp)) }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom + 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val toAdd = selected.filter { it !in privateIds }
                val toRemove = selected.filter { it in privateIds }
                GoldButton("Move to Private Library (${toAdd.size})", filled = true, modifier = Modifier.weight(1f)) {
                    if (toAdd.isEmpty()) return@GoldButton
                    Vault.add(toAdd)
                    message = "Moved ${toAdd.size} ${if (toAdd.size == 1) "book" else "books"}."
                    selected = emptySet()
                }
                GoldButton("Move back (${toRemove.size})", modifier = Modifier.weight(1f)) {
                    if (toRemove.isEmpty()) return@GoldButton
                    val activity = context.findFragmentActivity() ?: return@GoldButton
                    scope.launch {
                        // taking protection off always asks again
                        val err = Vault.authenticate(activity, "Remove from Private Library")
                        if (err == null) {
                            Vault.remove(toRemove)
                            message = "Moved ${toRemove.size} back to the regular library."
                            selected = emptySet()
                        } else {
                            message = err
                        }
                    }
                }
            }
        }
    }
}

/* ───────────── Read privacy settings ───────────── */

class ReadPrivacySettingsScreen : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) { Vault.ensureLoaded() }
        val lockAll by Vault.lockEntireRead.collectAsState()
        val protectVault by Vault.protectPrivateLibrary.collectAsState()
        val timeout by Vault.lockTimeout.collectAsState()
        val vaultTimeoutNow by Vault.vaultTimeout.collectAsState()
        val lockReading by Vault.lockWhileReading.collectAsState()
        var timeoutMenu by remember { mutableStateOf(false) }
        val hideNotes by Vault.hideNotifications.collectAsState()
        val collector by Vault.collectorBooks.collectAsState()
        val basePrefs = remember { Injekt.get<BasePreferences>() }
        val incognito by basePrefs.incognitoMode.changes().collectAsState(initial = basePrefs.incognitoMode.get())
        var message by remember { mutableStateOf<String?>(null) }
        /** Turning a protection off asks for the screen lock first. */
        fun guarded(turningOff: Boolean, apply: () -> Unit) {
            if (!turningOff) { apply(); return }
            val activity = context.findFragmentActivity() ?: return
            scope.launch {
                val err = Vault.authenticate(activity, "Change privacy settings")
                if (err == null) apply() else message = err
            }
        }
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
            // Modern: the same settings in the approved layout (obsidian, charcoal cards, ice blue)
            val revealed by Vault.unlocked.collectAsState()
            val gestureOn by Vault.revealGesture.collectAsState()
            val animation by Vault.revealAnimation.collectAsState()
            val switchWaits by Vault.switchWaits.collectAsState()
            var animationMenu by remember { mutableStateOf(false) }
            Column(
                Modifier.fillMaxSize().background(MP.Bg).padding(top = top).verticalScroll(rememberScrollState())
                    .navigationBarsPadding().padding(bottom = 24.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
                    Spacer(Modifier.width(8.dp))
                    eu.kanade.presentation.components.MugiTopCircle(eu.kanade.presentation.components.MugiTopAction(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, "Back") { navigator.pop() })
                    Spacer(Modifier.width(4.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.padding(top = 4.dp)) {
                        Text("Read Privacy", color = MP.Text, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Text("Manage access to your library.", color = MP.Muted, fontSize = 14.sp)
                    }
                }
                // Silent Reveal: the explicit way in (works with the hold off, and with TalkBack)
                MPCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (revealed) Icons.Filled.LockOpen else Icons.Filled.Lock, contentDescription = null, tint = MP.Accent, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Silent Reveal", color = MP.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(if (revealed) "Private books are showing" else "Showing public books only", color = MP.Muted, fontSize = 13.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(eu.kanade.presentation.components.mugiMain(MP.Accent))
                                .clickable(onClickLabel = if (revealed) "Hide private books" else "Show private books") {
                                    eu.kanade.presentation.components.MugiReveal.toggle(context.findFragmentActivity()) { navigator.push(PrivateLibraryScreen()) }
                                }
                                .padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (revealed) "Hide" else "Show", color = MP.OnAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                    }
                }
                MPSection("Reveal controls")
                MPCard {
                    val silentOn by Vault.silentRevealEnabled.collectAsState()
                    MPSwitch("Silent Reveal", "On: hold Library to show or hide private books. Off: the hold can't show them; if they're showing, one more hold hides them.", silentOn) { on -> Vault.setSilentRevealEnabled(on) }
                    val recOn by Vault.allowRecording.collectAsState()
                    MPSwitch("Allow screen recording", "Off: in Private Library mode every Read page stays out of screenshots and recordings. On: you can record the screen (to show a problem).", recOn) { on -> Vault.setAllowRecording(on) }
                    MPDivider()
                    MPSwitch("Hold Library", "Hold 0.48 s (about half a second) to show or hide private books", gestureOn) { on -> Vault.setRevealGesture(on) }
                    MPDivider()
                    Box {
                        MPValue("Reveal animation", "Shown after your fingerprint or face is verified, and around the app PIN", animation.label, chevron = true) { animationMenu = true }
                        // opens under the value at the right edge, on the dark card, so it never covers the row text
                        Box(Modifier.align(Alignment.BottomEnd)) {
                            DropdownMenu(expanded = animationMenu, onDismissRequest = { animationMenu = false }, containerColor = Color(0xFF1C1C1E)) {
                                Vault.RevealAnimation.entries.forEach { a ->
                                    DropdownMenuItem(
                                        text = { Text(if (a == animation) "✓ ${a.label}" else a.label, color = if (a == animation) MP.Accent else MP.Text) },
                                        onClick = { animationMenu = false; Vault.setRevealAnimation(a) },
                                    )
                                }
                            }
                        }
                    }
                    MPDivider()
                    RevealPinSettings(title = MP.Text, body = MP.Muted, accent = MP.Accent)
                }
                MPSection("Access protection")
                MPCard {
                    // owner Dec 23: nothing, a picture one tap opens, or the lock
                    val coverOn by Vault.libraryCover.collectAsState()
                    val door = if (lockAll) Vault.LibraryDoor.LOCK else if (coverOn) Vault.LibraryDoor.COVER else Vault.LibraryDoor.OFF
                    var doorMenu by remember { mutableStateOf(false) }
                    Box {
                        MPValue(
                            "In front of the Library",
                            when (door) {
                                Vault.LibraryDoor.OFF -> "The Library opens straight away"
                                Vault.LibraryDoor.COVER -> "A picture that opens with one tap. It isn't a lock."
                                Vault.LibraryDoor.LOCK -> "Asks for your fingerprint or PIN"
                            },
                            door.label, chevron = true,
                        ) { doorMenu = true }
                        Box(Modifier.align(Alignment.BottomEnd)) {
                            DropdownMenu(expanded = doorMenu, onDismissRequest = { doorMenu = false }, containerColor = Color(0xFF1C1C1E)) {
                                Vault.LibraryDoor.entries.forEach { d ->
                                    DropdownMenuItem(
                                        text = { Text((if (d == door) "✓ " else "") + when (d) { Vault.LibraryDoor.OFF -> "Off"; Vault.LibraryDoor.COVER -> "Cover: one tap"; Vault.LibraryDoor.LOCK -> "Lock: fingerprint or PIN" }, color = if (d == door) MP.Accent else MP.Text) },
                                        // taking the lock away asks for it first
                                        onClick = { doorMenu = false; if (d != door) guarded(door == Vault.LibraryDoor.LOCK) { Vault.setLibraryDoor(d) } },
                                    )
                                }
                            }
                        }
                    }
                    if (coverOn && !lockAll) {
                        MPDivider()
                        MPValue("Close the Library now", "Puts the cover back. It also closes by itself after a minute away from MugiVerse.", "", chevron = true) { Vault.closeCover() }
                    }
                    MPDivider()
                    MPSwitch("Lock private books", "Verify separately before revealing private books", protectVault) { on -> guarded(!on) { Vault.setProtectPrivateLibrary(on) } }
                    MPDivider()
                    MPSwitch("Hide private notifications", "No private titles in notifications (no Read titles at all while Read is locked)", hideNotes) { on -> guarded(!on) { Vault.setHideNotifications(on) } }
                    if (lockAll) {
                        MPDivider()
                        MPValue("Lock Read now", "Locks Read straight away", "", chevron = true) { Vault.lockRead() }
                    }
                }
                MPSection("Auto-lock")
                MPCard {
                    // two independent timers; screen off, another app and Cinema all count as leaving
                    listOf(
                        Triple("Library", "Locks the Library after you leave it (screen off, another app or Cinema)", true),
                        Triple("Secret Library", "Hides the Secret Library after you leave it", false),
                    ).forEachIndexed { i, (name, help, library) ->
                        if (i > 0) MPDivider()
                        var open by remember { mutableStateOf(false) }
                        val current = if (library) timeout else vaultTimeoutNow
                        Box {
                            MPValue(
                                "$name auto-lock", help,
                                Vault.timeoutChoices.firstOrNull { it.first == current }?.second ?: "After 5 minutes",
                                chevron = false,
                            ) { open = true }
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                Vault.timeoutChoices.forEach { (secs, label) ->
                                    DropdownMenuItem(
                                        text = { Text(if (secs == current) "✓ $label" else label, color = if (secs == current) MP.Accent else MP.Text) },
                                        onClick = {
                                            open = false
                                            val rank = { t: Int -> if (t < 0) Int.MAX_VALUE else t }
                                            // a longer (weaker) lock asks for the screen lock first
                                            guarded(rank(secs) > rank(current)) {
                                                if (library) Vault.setLockTimeout(secs) else Vault.setVaultTimeout(secs)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                MPSection("Reading")
                MPCard {
                    MPSwitch("Incognito reading", "Don't record new reading history (old history stays)", incognito) { basePrefs.incognitoMode.set(it) }
                    MPDivider()
                    MPSwitch("Collector's edition books", "Slim books with bookmarks on the shelves (off: the ornate tomes)", collector) { Vault.setCollectorBooks(it) }
                }
                message?.let { Text(it, color = Color(0xFFF2B8A8), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) }
                Text(
                    "This hides books on your screen; it doesn't encrypt them. Your fingerprint and PIN stay with Android.",
                    color = MP.Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                )
            }
            return
        }
        Column(Modifier.fillMaxSize().walnut().padding(top = top).verticalScroll(rememberScrollState())) {
            TitleBar("Read Privacy Settings", onBack = { navigator.pop() })
            Box(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, VaultColors.Gold, Color.Transparent))))
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x99241309)).border(1.dp, VaultColors.Gold, RoundedCornerShape(14.dp)),
            ) {
                // Silent Reveal: private books join the one library only while revealed. This is the
                // explicit way in (it works with the compass hold turned off, and with TalkBack).
                val revealed by Vault.unlocked.collectAsState()
                val gestureOn by Vault.revealGesture.collectAsState()
                val animation by Vault.revealAnimation.collectAsState()
                var animationMenu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (revealed) Icons.Filled.LockOpen else Icons.Filled.Lock, contentDescription = null, tint = VaultColors.Gold, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Silent Reveal", color = Color(0xFFF2D592), fontFamily = eu.kanade.presentation.components.MugiCinzel, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(
                            if (revealed) "Private books are showing in your library" else "Your library shows public books only",
                            color = Color(0xFFCBB892),
                            fontSize = 13.sp,
                        )
                    }
                    GoldButton(if (revealed) "Hide" else "Show", filled = true) {
                        eu.kanade.presentation.components.MugiReveal.toggle(context.findFragmentActivity()) { navigator.push(PrivateLibraryScreen()) }
                    }
                }
                Divider()
                val silentOn by Vault.silentRevealEnabled.collectAsState()
                SettingRow("Silent Reveal", "On: hold Library to show or hide private books. Off: the hold can't show them; if they're showing, one more hold hides them.", silentOn) { on -> Vault.setSilentRevealEnabled(on) }
                val recOn by Vault.allowRecording.collectAsState()
                SettingRow("Allow screen recording", "Off: in Private Library mode every Read page stays out of screenshots and recordings. On: you can record the screen (to show a problem).", recOn) { on -> Vault.setAllowRecording(on) }
                Divider()
                SettingRow("Hold Library", "On the Library page, hold the Library button 0.48 s (about half a second) to show or hide private books", gestureOn) { on -> Vault.setRevealGesture(on) }
                Divider()
                Box {
                    Row(
                        Modifier.fillMaxWidth().clickable { animationMenu = true }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Reveal animation", color = Color(0xFFF2D592), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Shown after your fingerprint or face is verified, and around the app PIN", color = Color(0xFFCBB892), fontSize = 13.sp)
                        }
                        Text(animation.label, color = VaultColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(" ▾", color = VaultColors.Gold, fontSize = 13.sp)
                    }
                    DropdownMenu(expanded = animationMenu, onDismissRequest = { animationMenu = false }) {
                        Vault.RevealAnimation.entries.forEach { a ->
                            DropdownMenuItem(text = { Text(a.label) }, onClick = { animationMenu = false; Vault.setRevealAnimation(a) })
                        }
                    }
                }
                Divider()
                RevealPinSettings(title = Color(0xFFF2D592), body = Color(0xFFCBB892), accent = VaultColors.Gold)
                Divider()
                SettingRow("Captain's Quarters", "Lock all of Read: ask to unlock every time it opens", lockAll) { on -> guarded(!on) { Vault.setLockEntireRead(on) } }
                Divider()
                SettingRow("Captain's Vault", "Ask to verify before private books show (unlocking Read doesn't show them)", protectVault) { on -> guarded(!on) { Vault.setProtectPrivateLibrary(on) } }
                Divider()
                // when to lock again after leaving MugiVerse (making it later asks to unlock first)
                // two independent timers; screen off, another app and Watch all count as leaving
                listOf(true, false).forEachIndexed { i, library ->
                    if (i > 0) Divider()
                    var open by remember { mutableStateOf(false) }
                    val current = if (library) timeout else vaultTimeoutNow
                    Box {
                        Row(
                            Modifier.fillMaxWidth().clickable { open = true }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(if (library) "Library auto-lock" else "Secret Library auto-lock", color = Color(0xFFF2D592), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    if (library) "After leaving the Library (screen off, another app or Watch)" else "Hides the Secret Library after you leave it",
                                    color = Color(0xFFCBB892), fontSize = 13.sp,
                                )
                            }
                            Text(
                                Vault.timeoutChoices.firstOrNull { it.first == current }?.second ?: "After 5 minutes",
                                color = VaultColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            )
                            Text(" ▾", color = VaultColors.Gold, fontSize = 13.sp)
                        }
                        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                            Vault.timeoutChoices.forEach { (secs, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        open = false
                                        val rank = { t: Int -> if (t < 0) Int.MAX_VALUE else t }
                                        guarded(rank(secs) > rank(current)) {
                                            if (library) Vault.setLockTimeout(secs) else Vault.setVaultTimeout(secs)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Divider()
                SettingRow("Hide private notifications", "No private titles in notifications (no Read titles at all while Read is locked)", hideNotes) { on -> guarded(!on) { Vault.setHideNotifications(on) } }
            }
            if (lockAll) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    GoldButton("Lock Read now", Icons.Filled.Lock) { Vault.lockRead() }
                }
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x99241309)).border(1.dp, VaultColors.Gold, RoundedCornerShape(14.dp))) {
                SettingRow("Incognito Reading", "Do not record new reading history (old history stays)", incognito) { basePrefs.incognitoMode.set(it) }
                Divider()
                SettingRow("Collector's edition books", "Slim leather books with bookmarks on the shelves (off: the ornate tomes)", collector) { Vault.setCollectorBooks(it) }
            }
            message?.let { Text(it, color = Color(0xFFF2B8A8), fontSize = 13.sp, modifier = Modifier.padding(18.dp)) }
            Text(
                "This hides books on your screen; it doesn't encrypt them. Your fingerprint and PIN stay with Android.",
                color = Color(0xFFB8A88C),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
    }
}



/**
 * Option: verify reveals with a MugiVerse PIN typed in the hologram instead of the phone's prompt.
 * Setting, changing or removing the PIN first asks the phone's own fingerprint / face / PIN, so
 * nobody can swap it on an unlocked phone. Same rows in Modern (ice blue) and Voyage (gold).
 */
@Composable
private fun RevealPinSettings(title: Color, body: Color, accent: Color) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val method by Vault.verifyMethod.collectAsState()
    var hasPin by remember { mutableStateOf(Vault.hasAppPin()) }
    var methodMenu by remember { mutableStateOf(false) }
    var settingPin by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    fun withPhoneCheck(then: () -> Unit) {
        val fa = context.findFragmentActivity() ?: return
        scope.launch {
            val err = Vault.authenticate(fa, "Confirm it's you")
            if (err == null) then() else note = err
        }
    }
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClickLabel = "Verify with") { methodMenu = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Verify with", color = title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("Your phone's fingerprint / face / PIN, or a MugiVerse PIN typed in the app (no phone pop-up)", color = body, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                if (method == Vault.VerifyMethod.APP_PIN) "MugiVerse PIN" else "Phone",
                color = accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1,
            )
            Text(" ▾", color = accent, fontSize = 14.sp)
        }
        DropdownMenu(expanded = methodMenu, onDismissRequest = { methodMenu = false }) {
            DropdownMenuItem(text = { Text("Phone (fingerprint, face or PIN)") }, onClick = { methodMenu = false; Vault.setVerifyMethod(Vault.VerifyMethod.PHONE) })
            DropdownMenuItem(
                text = { Text("MugiVerse PIN in the hologram") },
                onClick = {
                    methodMenu = false
                    // switching to the PIN asks the phone first; with no PIN yet, set one now
                    withPhoneCheck { if (Vault.hasAppPin()) Vault.setVerifyMethod(Vault.VerifyMethod.APP_PIN) else settingPin = true }
                },
            )
        }
    }
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(body.copy(alpha = 0.2f)))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClickLabel = if (hasPin) "Change MugiVerse PIN" else "Set MugiVerse PIN") { withPhoneCheck { settingPin = true } }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (hasPin) "Change MugiVerse PIN" else "Set MugiVerse PIN", color = title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text("4 to 8 digits. Stored only as a secure hash on this phone", color = body, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Text(" ›", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
    if (hasPin) {
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(body.copy(alpha = 0.2f)))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Remove MugiVerse PIN") {
                withPhoneCheck { Vault.clearAppPin(); hasPin = false; note = "PIN removed. Reveals use your phone again." }
            }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Remove MugiVerse PIN", color = Color(0xFFF2B8B5), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
    }
    note?.let { Text(it, color = body, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
    if (settingPin) {
        var first by remember { mutableStateOf("") }
        var second by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { settingPin = false },
            title = { Text(if (hasPin) "Change MugiVerse PIN" else "Set MugiVerse PIN") },
            text = {
                Column {
                    androidx.compose.material3.OutlinedTextField(
                        value = first, onValueChange = { v -> first = v.filter { it.isDigit() }.take(8) },
                        label = { Text("New PIN (4–8 digits)") }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = second, onValueChange = { v -> second = v.filter { it.isDigit() }.take(8) },
                        label = { Text("Type it again") }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    )
                    err?.let { Text(it, color = Color(0xFFF2B8B5), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    when {
                        !Vault.isValidPin(first) -> err = "Use 4 to 8 digits"
                        first != second -> err = "The two PINs don't match"
                        else -> {
                            Vault.setAppPin(first)
                            Vault.setVerifyMethod(Vault.VerifyMethod.APP_PIN)
                            hasPin = true
                            settingPin = false
                            note = "PIN saved. Hold Library and type it."
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { settingPin = false }) { Text("Cancel") } },
        )
    }
}

/* Modern Read Privacy: obsidian page, charcoal cards, ice-blue controls (Voyage keeps its own look). */
private object MP {
    val Bg = Color(0xFF0A0A0B)
    val Card = Color(0xFF1C1C1E)
    val Border = Color(0xFF313133)
    val Text = Color(0xFFF5F6F8)
    val Muted = Color(0xFFB4B5BA)
    val Accent = Color(0xFFFF5C63)
    val OnAccent = Color(0xFF0A0A0B)
}

@Composable
private fun MPCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MP.Card)
            .border(1.dp, MP.Border, RoundedCornerShape(18.dp)),
        content = content,
    )
}

@Composable
private fun MPSection(title: String) {
    Text(
        title.uppercase(), color = MP.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun MPDivider() = Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(MP.Border))

@Composable
private fun MPSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = androidx.compose.ui.semantics.Role.Switch) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MP.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = MP.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = eu.kanade.presentation.components.mugiSwitchThumb(Color.White), checkedTrackColor = eu.kanade.presentation.components.mugiSwitchTrack(MP.Accent), checkedBorderColor = eu.kanade.presentation.components.mugiSwitchTrack(MP.Accent),
                uncheckedThumbColor = MP.Muted, uncheckedTrackColor = MP.Bg, uncheckedBorderColor = MP.Border,
            ),
        )
    }
}

/** A row with a value on the right (dropdown or link); the value never runs into the description. */
@Composable
private fun MPValue(title: String, subtitle: String, value: String, chevron: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClickLabel = title, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MP.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, color = MP.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Text(value, color = MP.Accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.widthIn(max = 132.dp))
        }
        Text(if (chevron) " ›" else " ▾", color = MP.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(VaultColors.Gold.copy(alpha = 0.25f)))

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = VaultColors.Ivory, fontFamily = Serif, fontSize = 17.sp)
            Text(subtitle, color = Color(0xFFB8A88C), fontSize = 12.5.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = VaultColors.Ivory, checkedTrackColor = VaultColors.Gold, uncheckedThumbColor = Color(0xFFB8A88C), uncheckedTrackColor = Color(0xFF3A2A1C)),
        )
    }
}

/* ───────────── Captain's Quarters (level 1: the whole of Read) ───────────── */

/**
 * The complete cabin doorway from the approved artwork, every layer on one 600 × 954 canvas with
 * one uniform scale (so nothing drifts apart on any screen):
 * frame 525 × 724 at (37.5, 0); door 401 × 664 at (99.5, 52), hinged on its left edge; opening
 * behind it at (97.5, 48); wooden stairs 525 × 249 at (37.5, 705); lanterns at the top corners.
 * The whole doorway shrinks to the space available (never cropped).
 */
@Composable
fun QuartersDoorAnimation(
    unlocked: Boolean,
    reduce: Boolean,
    modifier: Modifier = Modifier,
    onDoor: @Composable androidx.compose.foundation.layout.BoxScope.(scale: (Float) -> androidx.compose.ui.unit.Dp) -> Unit = {},
    onThreshold: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    libraryPreview: @Composable () -> Unit,
) {
    // 0–150 ms the lock lets go, 150–800 ms the door swings, light from 300 ms
    val rotation by animateFloatAsState(
        targetValue = if (unlocked) -82f else 0f,
        animationSpec = tween(durationMillis = if (reduce) 0 else 650, delayMillis = if (unlocked && !reduce) 150 else 0, easing = FastOutSlowInEasing),
        label = "Quarters entrance",
    )
    val lightAlpha by animateFloatAsState(
        targetValue = if (unlocked) 0.45f else 0f,
        animationSpec = tween(durationMillis = if (reduce) 0 else 500, delayMillis = if (unlocked && !reduce) 300 else 0),
        label = "Cabin light",
    )
    BoxWithConstraints(modifier.aspectRatio(600f / 954f, matchHeightConstraintsFirst = true)) {
        val unit = maxWidth / 600f
        fun d(v: Float) = unit * v
        // the doorway opening (inside the arch)
        Box(
            Modifier
                .offset(d(97.5f), d(48f))
                .size(d(405f), d(672f))
                .clip(RoundedCornerShape(topStart = d(202f), topEnd = d(202f)))
                .background(Color(0xFF170D08)),
        ) {
            if (unlocked) libraryPreview()
        }
        if (unlocked) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.quarters_light),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.offset(d(37.5f), 0.dp).size(d(525f), d(724f)).graphicsLayer { alpha = lightAlpha },
            )
        }
        // the door, hinged on its left edge
        Box(
            Modifier
                .offset(d(99.5f), d(52f))
                .size(d(401f), d(664f))
                .graphicsLayer {
                    rotationY = rotation
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    cameraDistance = 24f * density
                },
        ) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.quarters_door),
                contentDescription = "Captain's Quarters door",
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
            // the large brass plaque over the door's small plate (door coordinates: 260 × 103 at 70.5, 418)
            Box(Modifier.offset(d(70.5f), d(418f)).size(d(260f), d(103f)), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.quarters_plaque),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize(),
                )
                Text(
                    "CAPTAIN'S\nQUARTERS",
                    color = Color(0xFFF2D592),
                    fontFamily = eu.kanade.presentation.components.MugiCinzel,
                    fontWeight = FontWeight.Bold,
                    fontSize = (unit.value * 23f).sp,
                    lineHeight = (unit.value * 27f).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            Text(
                "—  LOCKED  —",
                color = Color(0xFFE9D3A0),
                fontFamily = eu.kanade.presentation.components.MugiCinzel,
                fontWeight = FontWeight.Bold,
                fontSize = (unit.value * 17f).sp,
                letterSpacing = (unit.value * 3f).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().offset(y = d(528f)).graphicsLayer { alpha = if (unlocked) 0f else 1f },
            )
            onDoor { v -> d(v) }
        }
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.quarters_frame),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            modifier = Modifier.offset(d(37.5f), 0.dp).size(d(525f), d(724f)),
        )
        // the wooden stairs up to the doorway
        Box(Modifier.offset(d(37.5f), d(705f)).size(d(525f), d(249f)), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.quarters_stairs),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.matchParentSize(),
            )
            onThreshold()
        }
        // the two lanterns at the top corners of the arch
        listOf(0f, 544f).forEach { x ->
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.quarters_lantern),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.offset(d(x), d(70f)).size(d(56f), d(105f)),
            )
        }
    }
}

/** What shows through the doorway while it opens: the cabin shelves only, never real titles. */
@Composable
private fun QuartersPreview() {
    Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.vault_shelf_background),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().vaultShelfLighting().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0x00000000), Color(0x55000000)))))
    }
}

/**
 * Captain's Quarters: covers all of Read while it's locked (MainActivity shows nothing else
 * underneath). Unlock Read asks Android's own fingerprint / screen-lock prompt first; only after
 * it succeeds does the door open. Unlocking here never opens Captain's Vault.
 */
@Composable
fun CaptainsQuartersGate() {
    remember { Vault.ensureLoaded() }
    val locked by Vault.readLockedFlow.collectAsState()
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    var visible by remember { mutableStateOf(locked) }
    var opening by remember { mutableStateOf(false) }
    LaunchedEffect(locked) {
        if (locked) {
            opening = false
            visible = true
        }
    }
    if (!locked && !visible) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduce = remember { reduceMotion(context) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // the door swings (~420ms), the cabin holds for a beat, then we step forward into the library
    val swing = remember { androidx.compose.animation.core.Animatable(0f) }
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    var afterUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(opening, locked, modern) {
        if (opening && !locked) {
            if (!modern && reduce) {
                swing.snapTo(1f); enter.snapTo(1f)
            } else if (!modern) {
                swing.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                kotlinx.coroutines.delay(100)
                enter.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
            }
            visible = false
            opening = false
            afterUnlock?.invoke()
            afterUnlock = null
        } else if (locked) {
            swing.snapTo(0f); enter.snapTo(0f)
        }
    }
    // Verify with: App PIN → the PIN pad first ("Use fingerprint instead" stays available)
    var pinFor by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    val usePin = Vault.verifyMethod.collectAsState().value == Vault.VerifyMethod.APP_PIN && Vault.hasAppPin()
    val finish: (androidx.fragment.app.FragmentActivity, Boolean, () -> Unit) -> Unit = { activity, pinOk, then ->
        busy = true
        error = null
        scope.launch {
            // authentication first; the door only opens after it succeeds
            val err = Vault.unlockRead(activity, pinVerified = pinOk)
            busy = false
            if (err == null && !Vault.readLocked()) {
                afterUnlock = then
                opening = true
            } else {
                error = err
            }
        }
    }
    val unlock: (() -> Unit) -> Unit = unlock@{ then ->
        val activity = context.findFragmentActivity() ?: return@unlock
        if (busy || opening) return@unlock
        if (usePin) {
            pinError = null
            pinFor = then
            return@unlock
        }
        finish(activity, false, then)
    }
    pinFor?.let { then ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { pinFor = null }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                eu.kanade.presentation.components.MugiRevealPinPad(
                    modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern,
                    title = "Unlock Read",
                    onPhone = null,
                    errorText = pinError,
                    onTyping = { pinError = null },
                    showBeam = false,
                    onCancel = { pinFor = null },
                    onSubmit = { pin ->
                        val wait = Vault.pinWaitSeconds()
                        when {
                            wait > 0 -> pinError = "Too many tries. Wait ${eu.kanade.tachiyomi.vault.PinRule.words(wait)}"
                            Vault.checkAppPin(pin) -> {
                                pinFor = null
                                context.findFragmentActivity()?.let { finish(it, true, then) }
                            }
                            else -> pinError = if (Vault.pinWaitSeconds() > 0) "Too many tries. Wait ${eu.kanade.tachiyomi.vault.PinRule.words(Vault.pinWaitSeconds())}" else "Wrong PIN"
                        }
                    },
                )
                Text(
                    "Use fingerprint instead",
                    color = Color(0xFFB4B5BA), fontSize = 15.sp,
                    modifier = Modifier.padding(top = 14.dp).heightIn(min = 48.dp)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                            pinFor = null
                            context.findFragmentActivity()?.let { finish(it, false, then) }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
    // the closed door is generic art and may be captured; from the moment it opens (when the
    // library starts to show behind it) screen capture is blocked
    if (opening || !locked) SecureWindow()
    val mugi = eu.kanade.tachiyomi.EmbeddedHost.isMugi
    val dock: @Composable () -> Unit = {
        var lensMenu by remember { mutableStateOf(false) }
        eu.kanade.presentation.components.ClearWaterReadBar(
            // Modern: the same Fold dock as the open Library, normal size, with "Unlock Library" inside
            lockedUnlock = if (modern) ({ if (!opening) unlock {} }) else null,
            popoverOpen = lensMenu,
            onPopoverChange = { lensMenu = it },
            onSwitch = { m ->
                val activity = context.findFragmentActivity() ?: return@ClearWaterReadBar
                when (m) {
                    eu.kanade.presentation.components.MugiReadMode.WATCH -> { eu.kanade.tachiyomi.vault.Vault.leaveRead(); eu.kanade.tachiyomi.EmbeddedHost.leaveToHost(activity) }
                    eu.kanade.presentation.components.MugiReadMode.ANI_DRAMA -> { eu.kanade.tachiyomi.vault.Vault.leaveRead(); eu.kanade.tachiyomi.EmbeddedHost.openAniDrama?.invoke(activity) }
                    eu.kanade.presentation.components.MugiReadMode.READ -> Unit
                }
            },
            canEnter = { m ->
                when (m) {
                    eu.kanade.presentation.components.MugiReadMode.WATCH -> eu.kanade.tachiyomi.EmbeddedHost.openWatch != null
                    eu.kanade.presentation.components.MugiReadMode.ANI_DRAMA -> eu.kanade.tachiyomi.EmbeddedHost.openAniDrama != null
                    eu.kanade.presentation.components.MugiReadMode.READ -> true
                }
            },
            left = {
                LockedReadTab("Library", Icons.Outlined.CollectionsBookmark)
                LockedReadTab("Updates", Icons.Outlined.NewReleases)
            },
            right = {
                LockedReadTab("History", Icons.Outlined.History)
                LockedReadTab("Browse", Icons.Outlined.Explore)
            },
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .then(if (modern) Modifier.background(Color(0xFF0A0A0B)) else Modifier)
            // nothing underneath can be touched while the door is shut
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // the same walnut header as the open library, so it never moves while the door opens
            if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                eu.kanade.presentation.components.MugiReadLockedHeader(guard = { go -> unlock(go) })
            } else {
                Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars))
            }
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = 1f - enter.value }
                    .background(if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) Color(0xFF0A0A0B) else Color(0xFF19120E))
                    .clipToBounds(),
            ) {
                if (eu.kanade.tachiyomi.EmbeddedHost.isMugiModern) {
                    ModernReadLock(
                        busy = busy,
                        error = error,
                        modifier = Modifier.fillMaxSize(),
                        onUnlock = { if (!opening) unlock {} },
                    )
                    return@BoxWithConstraints
                }
                // the door stands at the top; the cabin floor runs from its threshold to the bottom of
                // the screen, behind the island bar (room is kept for the bar and a strip of floor)
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val barRoom = if (eu.kanade.tachiyomi.EmbeddedHost.isMugi) 116.dp + navBottom else 56.dp + navBottom
                val sceneH = (maxHeight - barRoom - 36.dp).coerceAtLeast(200.dp).coerceAtMost(maxWidth * (887f / 620f))
                val threshold = 4.dp + sceneH * 0.975f
                // plank wall behind the doorway, darker towards the edges
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.quarters_plank_wall),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(threshold).graphicsLayer { alpha = 0.9f },
                )
                Box(Modifier.fillMaxWidth().height(threshold).background(Brush.radialGradient(listOf(Color.Transparent, Color(0xAA000000)), radius = 1400f)))
                // the polished floor, far edge at the threshold
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.captain_cabin_floor),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.offset(y = threshold).fillMaxWidth().height(maxHeight - threshold),
                )
                // a soft shadow where the floor meets the wall
                Box(
                    Modifier.offset(y = threshold).fillMaxWidth().height(18.dp)
                        .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))),
                )
                Column(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(sceneH)) {
                        CabinDoorScene(
                            swing = swing.value,
                            enter = enter.value,
                            unlocked = opening && !locked,
                            onDoorButton = if (opening) null else ({ unlock {} }),
                            busy = busy,
                        )
                    }
                    // the hint sits on the floor in front of the door (it used to run over the door's bottom)
                    if (!opening) {
                        Text(
                            "Use fingerprint or PIN",
                            color = Color(0xFFF2D592),
                            fontFamily = Serif,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            fontSize = 15.sp,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xB3170D08))
                                .padding(horizontal = 14.dp, vertical = 5.dp),
                        )
                    }
                    if (!opening && !eu.kanade.tachiyomi.EmbeddedHost.isMugi) {
                        Text(
                            "‹  Back to Watch",
                            color = Color(0xFFF2D592),
                            fontFamily = Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x99170D08))
                                .clickable(onClickLabel = "Back to Watch") {
                                    val activity = context.findFragmentActivity() ?: return@clickable
                                    eu.kanade.tachiyomi.EmbeddedHost.openWatch?.invoke(activity)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
                error?.let {
                    Text(
                        it,
                        color = Color(0xFFF2B8A8),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = barRoom + 8.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xCC1A0E06)).padding(8.dp),
                    )
                }
            }
            // Measure the footer in this window so the artwork reserves exactly the remaining space.
            if (mugi && modern) dock()
        }
        if (mugi && !modern) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) { dock() }
        }
    }
}

/**
 * Captain's Quarters, single door. Layers (art 620×887 units): the cabin interior (only seen through
 * the doorway), the stationary arch, then the door leaf hinged on its left edge carrying the frosted
 * porthole, the live plaque text and the Unlock button. The interior is generic art, never real titles.
 */
@Composable
private fun CabinDoorScene(
    swing: Float,
    enter: Float,
    unlocked: Boolean,
    onDoorButton: (() -> Unit)?,
    busy: Boolean,
) {
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val w = if (maxWidth / maxHeight > 620f / 887f) maxHeight * (620f / 887f) else maxWidth
        val u = w / 620f   // one art unit
        val h = u * 887f
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        Box(
            Modifier
                .size(w, h)
                .graphicsLayer {
                    // the brief step forward into the library
                    val sc = 1f + 0.35f * enter
                    scaleX = sc; scaleY = sc
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.45f)
                },
        ) {
            // interior, clipped to the doorway (frame's opening is x 100..530)
            Box(
                Modifier
                    .offset(x = u * 100f)
                    .size(u * 430f, u * 873f)
                    .clipToBounds(),
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.captain_cabin_interior),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.offset(x = -u * 107f).size(u * 634f, u * 887f),
                )
            }
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.captain_cabin_frame),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.size(w, h),
            )
            // the door leaf (art 520×887 placed at 54,-8), hinged on its left edge (x 20)
            Box(
                Modifier
                    .offset(x = u * 54f, y = -u * 8f)
                    .size(u * 520f, u * 887f)
                    .graphicsLayer {
                        rotationY = -90f * swing
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(20f / 520f, 0.5f)
                        cameraDistance = 12f * density
                        alpha = if (swing >= 0.98f) 0f else 1f
                    },
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.captain_cabin_door),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize(),
                )
                // frosted amber porthole glass (centre 262,240, radius ~75)
                Box(
                    Modifier
                        .offset(x = u * 187f, y = u * 165f)
                        .size(u * 150f)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0x66FFD98A), Color(0x88C98A2E), Color(0xAA6B3A12)))),
                )
                // the plaque, live text in its safe inset (x 150..385, y 410..525)
                Column(
                    Modifier
                        .offset(x = u * 160f, y = u * 418f)
                        .size(u * 215f, u * 100f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // sized to the plaque (not the phone's font size) so "CAPTAIN'S QUARTERS" never gets cut
                    val fs = (u.value * 16.5f).coerceAtLeast(8f) / androidx.compose.ui.platform.LocalDensity.current.fontScale
                    Text(
                        "CAPTAIN'S QUARTERS",
                        color = Color(0xFFF2D592),
                        fontFamily = Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = fs.sp,
                        lineHeight = (fs * 1.1f).sp,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                    )
                    Box(Modifier.padding(vertical = (u.value * 5f).dp).width(u * 150f).height(1.dp).background(Color(0x99D9B26A)))
                    Text(
                        if (unlocked) "UNLOCKED" else "LOCKED",
                        color = if (unlocked) Color(0xFFFFE6A6) else Color(0xFFE7C27A),
                        fontFamily = Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = (fs * 1.05f).sp,
                        letterSpacing = 2.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                // Unlock Read on the lower door
                if (onDoorButton != null) {
                    Column(
                        Modifier.offset(y = u * 590f).width(u * 520f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GoldButton(if (busy) "Checking…" else "Unlock Read", null, filled = true) { onDoorButton() }
                    }
                }
            }
        }
    }
}


/** Modern library lock artwork. Authentication is started from the dock below it. */
@Composable
private fun ModernReadLock(busy: Boolean, error: String?, modifier: Modifier = Modifier, onUnlock: (() -> Unit)? = null) {
    BoxWithConstraints(
        modifier.background(
            Brush.verticalGradient(
                0f to Color(0xFF0A0A0B),
                0.45f to Color(0xFF222224),
                1f to Color(0xFF0A0A0B),
            ),
        ),
    ) {
        val captionRatio = 784f / 1205f
        val stageHeight = maxHeight
        val padding = 16.dp
        val frameInset = 6.dp
        val statusHeight = 36.dp
        val maxArtWidth = (maxWidth - padding * 2 - frameInset * 2).coerceIn(0.dp, 400.dp)
        val availableHeight = (stageHeight - padding * 2 - frameInset * 2 - statusHeight - 8.dp).coerceAtLeast(0.dp)
        val artWidth = (availableHeight * captionRatio).coerceIn(minOf(220.dp, maxArtWidth), maxArtWidth)
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = stageHeight)
                .padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.clip(shape)
                    .background(Color(0xFF1B1B1D))
                    .border(1.dp, Brush.linearGradient(listOf(Color(0x99AEAEB1), Color(0x3357575A))), shape)
                    .then(if (onUnlock != null) Modifier.clickable(
                        enabled = !busy,
                        onClickLabel = "Unlock Library",
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClick = onUnlock,
                    ) else Modifier)
                    .padding(frameInset),
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(eu.kanade.tachiyomi.R.drawable.mugi_library_locked_comic),
                    contentDescription = "Library locked. Use your app PIN or fingerprint.",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.width(artWidth).aspectRatio(captionRatio).clip(RoundedCornerShape(12.dp)),
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.height(statusHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when {
                    error != null -> Text(error, color = Color(0xFFF2B8A8), fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
                    busy -> Text("Unlocking…", color = Color(0xFFB4B5BA), fontSize = 14.sp)
                }
            }
        }
    }
}

/**
 * Modern Private Library unlock (Phase 2 picture 3): a small card over the Library (at most ~40% of
 * the screen) with the amber lock, Unlock and the alternative method. Unlocking Read never unlocks it.
 */
@Composable
fun ModernPrivateUnlockDialog(onDismiss: () -> Unit, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // approved ice blue for the Read lock and the vault (reference 05)
    val amber = Color(0xFFFF5C63)
    val tryUnlock = {
        val activity = context.findFragmentActivity()
        if (activity != null && !busy) {
            busy = true; error = null
            scope.launch {
                val err = Vault.unlock(activity)
                busy = false
                if (err == null && Vault.unlocked.value) onUnlocked() else error = err
            }
        }
        Unit
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        val maxH = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.4f).dp
        Box(
            Modifier.fillMaxWidth(0.82f).heightIn(max = maxOf(maxH, 260.dp)).clip(RoundedCornerShape(20.dp))
                .background(eu.kanade.presentation.components.MugiReadGlass.Smoke).border(1.dp, eu.kanade.presentation.components.MugiReadGlass.Edge, RoundedCornerShape(20.dp)).padding(18.dp),
        ) {
            Box(Modifier.align(Alignment.TopEnd).size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClickLabel = "Close", onClick = onDismiss), contentAlignment = Alignment.Center) {
                Text("✕", color = Color(0xFFF5F6F8), fontSize = 18.sp)
            }
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Lock, null, tint = amber, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(6.dp))
                Text("Private Library", color = Color(0xFFF5F6F8), fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("Unlock to continue", color = Color(0xFFB4B5BA), fontSize = 15.sp)
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(eu.kanade.presentation.components.mugiMain(amber)).clickable(enabled = !busy, onClickLabel = "Unlock", onClick = tryUnlock),
                    contentAlignment = Alignment.Center,
                ) { Text(if (busy) "Unlocking…" else "Unlock", color = Color(0xFF0A0A0B), fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                Text(
                    "Use PIN or password",
                    color = Color(0xFFF5F6F8), fontSize = 14.sp,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    // the system prompt offers the phone's PIN, pattern or password as well as biometrics
                    modifier = Modifier.padding(top = 8.dp).heightIn(min = 44.dp).clickable(enabled = !busy, onClickLabel = "Use PIN or password", onClick = tryUnlock).padding(10.dp),
                )
                error?.let { Text(it, color = Color(0xFFF2B8A8), fontSize = 13.sp, textAlign = TextAlign.Center) }
            }
        }
    }
}


/**
 * Modern Private Library after unlocking (Phase 2 picture 3, right): back, title, manual lock,
 * Private badge, search, All / Manga / Novels, the private Continue Reading card (same component as
 * the normal Library, private history only) and the cover grid with unread counts.
 */
@Composable
private fun ModernUnlockedLibrary(
    books: List<LibraryManga>,
    loading: Boolean,
    emptyVault: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    kind: Int,
    onKind: (Int) -> Unit,
    bottom: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
) {
    val navigator = LocalNavigator.currentOrThrow
    val amber = Color(0xFFFF5C63)
    val text = Color(0xFFF5F6F8)
    val muted = Color(0xFFB4B5BA)
    val border = Color(0xFF313133)
    val kinds = when (kind) { 1 -> setOf(false); 2 -> setOf(true); else -> null }
    val continueEntries = eu.kanade.presentation.library.components.rememberContinueReading(kinds, privateOnly = true).orEmpty()
    BoxWithConstraints(Modifier.fillMaxSize().background(eu.kanade.presentation.components.MugiIslandLook.base())) {
        val columns = (maxWidth.value / 120f).toInt().coerceIn(3, 8)
        LazyColumn(Modifier.fillMaxSize(), state = tachiyomi.presentation.core.components.rememberToTopList(), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back", onClick = onBack), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = text)
                    }
                    Text("Private Library", color = text, fontWeight = FontWeight.Bold, fontSize = 28.sp, modifier = Modifier.weight(1f), maxLines = 1)
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).border(1.5.dp, amber, CircleShape).clickable(onClickLabel = "Lock Private Library") { Vault.lock() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Lock, contentDescription = "Lock", tint = amber) }
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Add books") { navigator.push(VaultAddBooksScreen()) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, contentDescription = "Add books", tint = text)
                    }
                }
                Row(
                    Modifier.padding(start = 56.dp, bottom = 6.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, amber, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = amber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Private", color = amber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            item(key = "search") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp).clip(RoundedCornerShape(24.dp))
                        .border(1.dp, border, RoundedCornerShape(24.dp)).background(Color(0xFF1C1C1E)).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search private library", color = muted, fontSize = 15.sp)
                        BasicTextField(query, onQuery, singleLine = true, textStyle = TextStyle(color = text, fontSize = 15.sp), cursorBrush = SolidColor(amber), modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            item(key = "kinds") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("All", "Manga", "Novels").forEachIndexed { i, l ->
                        val on = i == kind
                        Box(
                            Modifier.heightIn(min = 40.dp).mugiPick(on, RoundedCornerShape(20.dp), amber, Color.Transparent)
                                .border(1.dp, if (on) amber else border, RoundedCornerShape(20.dp)).clickable(onClickLabel = l) { onKind(i) }
                                .padding(horizontal = 22.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(l, color = if (on) eu.kanade.presentation.components.mugiPickText(amber, Color(0xFF0A0A0B)) else text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp) }
                    }
                }
            }
            if (continueEntries.isNotEmpty()) item(key = "continue") {
                eu.kanade.presentation.library.components.MugiContinueReadingPager(
                    entries = continueEntries,
                    savedBook = { id -> books.firstOrNull { it.manga.id == id } },
                    onResumeSaved = { lm -> navigator.push(MangaScreen(lm.manga.id)) },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            when {
                loading -> item(key = "loading") { Text("Opening…", color = muted, modifier = Modifier.padding(24.dp)) }
                books.isEmpty() -> item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (emptyVault) "Nothing here yet" else "No books match", color = text, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text(
                            if (emptyVault) "Tap + to move books here. They keep their progress and downloads." else "Try another search or filter.",
                            color = muted, fontSize = 14.sp, textAlign = TextAlign.Center,
                        )
                    }
                }
                else -> items(books.chunked(columns), key = { row -> "p-" + row.joinToString("|") { it.manga.id.toString() } }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { lm -> ModernPrivateCover(lm, Modifier.weight(1f)) { navigator.push(MangaScreen(lm.manga.id)) } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** A portrait cover with its unread-chapter count in an amber badge. */
@Composable
private fun ModernPrivateCover(lm: LibraryManga, modifier: Modifier, onClick: () -> Unit) {
    val m = lm.manga
    val cover = remember(m.id, m.coverLastModified, m.thumbnailUrl) { MangaCover(m.id, m.source, m.favorite, m.thumbnailUrl, m.coverLastModified) }
    val unread = (lm.totalChapters - lm.readCount).coerceAtLeast(0L)
    Box(modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).border(1.dp, Color(0xFF313133), RoundedCornerShape(12.dp)).clickable(onClickLabel = m.title, onClick = onClick)) {
        coil3.compose.AsyncImage(model = cover, contentDescription = m.title, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (unread > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(5.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFFF5C63)).padding(horizontal = 7.dp, vertical = 2.dp),
            ) { Text(unread.toString(), color = Color(0xFF0A0A0B), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }
    }
}


/**
 * Modern locked Private Library (approved vault reference): graphite page, the vault artwork, the
 * lock text and Unlock Vault. The existing Private Library unlock is used; the doors only open after
 * it succeeds (emblem fades ~140ms, doors slide ~450ms), never on cancel or failure. While opening,
 * the gap shows a neutral dark surface, never covers. Reduced motion skips the animation.
 */
@Composable
private fun ModernVaultLocked(
    unlocked: Boolean,
    revealing: Boolean,
    reduce: Boolean,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onVerified: () -> Unit,
    onRevealDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val emblem = remember { androidx.compose.animation.core.Animatable(1f) }
    val doors = remember { androidx.compose.animation.core.Animatable(0f) }
    // opening runs only for a verified unlock; locking again mid-way snaps back to closed
    LaunchedEffect(revealing, unlocked) {
        if (revealing && unlocked) {
            if (reduce) {
                emblem.snapTo(0f); doors.snapTo(1f)
            } else {
                emblem.animateTo(0f, tween(140))
                doors.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            }
            onRevealDone()
        } else {
            emblem.snapTo(1f); doors.snapTo(0f)
            if (revealing && !unlocked) onRevealDone()
        }
    }
    // approved ice blue for the Read lock and the vault (reference 05)
    val amber = Color(0xFFFF5C63)
    val closed = androidx.compose.ui.graphics.ImageBitmap.imageResource(eu.kanade.tachiyomi.R.drawable.modern_vault_closed_door_assembly)
    val frame = androidx.compose.ui.graphics.ImageBitmap.imageResource(eu.kanade.tachiyomi.R.drawable.modern_vault_frame)
    val left = androidx.compose.ui.graphics.ImageBitmap.imageResource(eu.kanade.tachiyomi.R.drawable.modern_vault_door_left)
    val right = androidx.compose.ui.graphics.ImageBitmap.imageResource(eu.kanade.tachiyomi.R.drawable.modern_vault_door_right)
    val emblemArt = androidx.compose.ui.graphics.ImageBitmap.imageResource(eu.kanade.tachiyomi.R.drawable.modern_vault_lock_emblem)
    Box(
        Modifier.fillMaxSize().background(Color(0xFF141416)).drawBehind {
            // a quiet amber glow and two orbit lines (static)
            val w = size.width; val h = size.height
            drawCircle(Brush.radialGradient(listOf(amber.copy(alpha = 0.16f), Color.Transparent), center = Offset(w / 2, h * 0.32f), radius = w * 0.75f), radius = w * 0.75f, center = Offset(w / 2, h * 0.32f))
            drawOval(amber.copy(alpha = 0.28f), topLeft = Offset(-w * 0.05f, h * 0.08f), size = androidx.compose.ui.geometry.Size(w * 1.05f, h * 0.38f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
            drawCircle(amber, radius = 5f, center = Offset(w * 0.82f, h * 0.12f))
            drawCircle(amber, radius = 4f, center = Offset(w * 0.07f, h * 0.41f))
        },
    ) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                Box(Modifier.align(Alignment.CenterStart).size(48.dp).clip(CircleShape).clickable(onClickLabel = "Back", onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFFF5F6F8))
                }
                Text("Private Library", color = Color(0xFFF5F6F8), fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.align(Alignment.Center))
                Box(Modifier.align(Alignment.CenterEnd).size(48.dp).clip(CircleShape).clickable(onClickLabel = "Read privacy settings", onClick = onSettings), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Settings, contentDescription = "Read privacy settings", tint = Color(0xFFF5F6F8))
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                val artW = minOf(maxWidth * 0.8f, 400.dp)
                androidx.compose.foundation.Canvas(Modifier.width(artW).aspectRatio(1298f / 1212f).semantics { contentDescription = "Locked vault" }) {
                    val sx = size.width / 1298f
                    val sy = size.height / 1212f
                    fun at(b: androidx.compose.ui.graphics.ImageBitmap, px: Float, py: Float, w: Float, h: Float, a: Float = 1f, cf: androidx.compose.ui.graphics.ColorFilter? = null) {
                        drawImage(b, dstOffset = androidx.compose.ui.unit.IntOffset((px * sx).toInt(), (py * sy).toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize((w * sx).toInt().coerceAtLeast(1), (h * sy).toInt().coerceAtLeast(1)), alpha = a, colorFilter = cf)
                    }
                    val p = doors.value
                    if (p == 0f) {
                        at(closed, 0f, 0f, 1298f, 1212f)
                    } else {
                        clipRect(174f * sx, 120f * sy, 1126f * sx, 1092f * sy) {
                            // a neutral dark gap only, never private covers
                            drawRect(Brush.radialGradient(listOf(Color(0xFF262628), Color(0xFF101012)), center = Offset(size.width / 2f, size.height / 2f)))
                            at(left, 174f - 476f * p, 120f, 476f, 972f)
                            at(right, 650f + 476f * p, 120f, 476f, 972f)
                        }
                        at(frame, 0f, 0f, 1298f, 1212f)
                    }
                    // the original emblem, recoloured to the approved ice blue at render time (reference 05)
                    if (emblem.value > 0f) at(emblemArt, 319f, 386f, 660f, 440f, emblem.value * 0.85f, IceBlueEmblem)
                }
            }
            Text("Private Library is locked", color = Color(0xFFF5F6F8), fontWeight = FontWeight.Bold, fontSize = 26.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp, start = 24.dp, end = 24.dp))
            Text("Unlock to access your private collection", color = Color(0xFFB4B5BA), fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp))
            Box(
                Modifier.padding(top = 24.dp).fillMaxWidth(0.82f).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFD2D2D5), amber)))
                    .clickable(enabled = !busy && !revealing, onClickLabel = "Unlock Vault") {
                        val activity = context.findFragmentActivity() ?: return@clickable
                        busy = true; error = null
                        scope.launch {
                            val err = Vault.unlock(activity)
                            busy = false
                            if (err == null && Vault.unlocked.value) onVerified() else error = err
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Text(if (busy) "Unlocking…" else "Unlock Vault", color = Color(0xFF0A0A0B), fontWeight = FontWeight.Bold, fontSize = 20.sp) }
            Text("Use fingerprint or PIN", color = Color(0xFFB4B5BA), fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            error?.let { Text(it, color = Color(0xFFF2B8A8), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp)) }
            Spacer(Modifier.height(24.dp))
        }
    }
}


/** Recolours the amber vault emblem to the approved ice blue (#7DD3FC), keeping its light and alpha. */
private val IceBlueEmblem: androidx.compose.ui.graphics.ColorFilter = run {
    val k = 1.35f
    val r = 0x83 / 255f * k
    val g = 0xC9 / 255f * k
    val b = 0xF4 / 255f * k
    androidx.compose.ui.graphics.ColorFilter.colorMatrix(
        androidx.compose.ui.graphics.ColorMatrix(
            floatArrayOf(
                0.299f * r, 0.587f * r, 0.114f * r, 0f, 0f,
                0.299f * g, 0.587f * g, 0.114f * g, 0f, 0f,
                0.299f * b, 0.587f * b, 0.114f * b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}
