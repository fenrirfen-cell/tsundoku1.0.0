package eu.kanade.presentation.more.atlas2

import tachiyomi.presentation.core.components.withToTop
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import kotlinx.coroutines.launch
import eu.kanade.presentation.more.MugiBookMatchesScreen
import eu.kanade.presentation.more.MugiDataSourcesSection
import eu.kanade.presentation.more.MugiDiscovery
import eu.kanade.presentation.more.MugiSourceFind
import eu.kanade.presentation.more.findInSources

/**
 * Discovery: "From page to screen" (adaptations of your books), Recommended for you, Missing installments and
 * Creators you read — each card with its reason. Diagnostics live only in "Matching & sources".
 */
@Composable
internal fun DiscoveryTab(model: Atlas2Model, width: Atlas2Rules.Width, refresh: Int, onOpenTab: (Int) -> Unit) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(refresh) { model.loadDiscovery(force = refresh > 0) }
    val followedRefs by MugiAtlasFollows.refs.collectAsState()
    LaunchedEffect(Unit) { MugiAtlasFollows.load(context) }
    val d = model.discovery
    val find: (MugiDiscovery.Card) -> Unit = { c ->
        findInSources(scope, context, navigator, c.title, c.aniListId, c.ref, c.kind == "Light novel", c.status)
    }
    val follow: (MugiDiscovery.Card) -> Unit = { c ->
        MugiAtlasFollows.toggle(context, MugiAtlasFollows.Follow(c.ref, c.title, c.cover, c.kind, c.status, c.dateText, c.isAnime, isMovie = c.format == "MOVIE", malId = c.malId))
    }
    val retry: () -> Unit = { scope.launch { model.loadDiscovery(force = false) } }
    val followed = followedRefs

    val header: LazyListScope.() -> Unit = {
        when (model.discoveryLoad) {
            Atlas2Model.Load.OFFLINE -> item("off") { A2Banner("Offline · showing your last saved discoveries.", "Retry") { retry() } }
            Atlas2Model.Load.ERROR -> item("err") { A2Banner("Discovery couldn't be loaded right now.", "Retry") { retry() } }
            else -> {}
        }
    }

    if (d == null) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            header()
            item("state") {
                when (model.discoveryLoad) {
                    Atlas2Model.Load.EMPTY -> A2Empty(
                        "Nothing to discover yet",
                        "Discovery starts from books in your regular Library that are identified in a public catalog. Identify a few books and their adaptations, sequels and recommendations appear here.",
                        "Matching & sources",
                    ) { navigator?.push(MugiBookMatchesScreen()) }
                    Atlas2Model.Load.ERROR -> A2Empty("Couldn't reach the catalogs", "Nothing is saved on this phone yet. Check your connection and try again.", "Retry") { retry() }
                    else -> A2Skeleton(listOf(300.dp, 110.dp, 110.dp, 110.dp))
                }
            }
        }
        return
    }

    // each work once across sections; recommendations take turns between kinds
    val sections = remember(d) { Atlas2Rules.deduplicated(d.missing, Atlas2Rules.carousel(d.adaptations), Atlas2Rules.balanced(d.recommended), d.creators) }
    val missing = sections[0]
    val adaptations = sections[1]
    val recommended = sections[2]
    val creators = sections[3]
    val left: LazyListScope.() -> Unit = {
        if (adaptations.isNotEmpty()) {
            item("ad-h") { A2Section("From page to screen", "Adaptations of stories in your Library") }
            item("ad") {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(adaptations, key = { "ad-${it.aniListId}" }) { c -> PosterCard(c, c.ref in followed, onWatch = { watchInCinema(context, c.aniListId, c.malId, c.format == "MOVIE", c.title, c.cover) }, onFollow = { follow(c) }) }
                }
            }
        }
        if (recommended.isNotEmpty()) {
            item("rec-h") { A2Section("Recommended for you", "From catalog recommendations for books you read") }
            items(recommended.take(20), key = { "rec-${it.aniListId}" }) { c -> CardRow(c, model.stateOf(c), c.ref in followed, { find(c) }, { follow(c) }) }
        }
        if (followed.isNotEmpty() && eu.kanade.tachiyomi.EmbeddedHost.openRadar != null) item("following") {
            A2Row(
                cover = null, showCover = false, title = "Following · ${followed.size}",
                subtitle = "Dates, announcements and reminders live in Release Radar (Calendar)",
                onClickLabel = "Open Release Radar", onClick = { context.activity()?.let { a -> eu.kanade.tachiyomi.EmbeddedHost.openRadar?.invoke(a) } },
            )
        }
        item("related") {
            A2Row(
                cover = null, showCover = false, title = "Related reading",
                subtitle = "Stories connected by length, themes and creators — explore them in Expedition",
                onClickLabel = "Open Expedition", onClick = { onOpenTab(2) },
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    val right: LazyListScope.() -> Unit = {
        if (missing.isNotEmpty()) {
            item("mis-h") { A2Section("Missing from your stories", "Sequels, prequels and side stories you don't have yet") }
            items(missing.take(20), key = { "mis-${it.aniListId}" }) { c -> CardRow(c, model.stateOf(c), c.ref in followed, { find(c) }, { follow(c) }) }
        }
        if (creators.isNotEmpty()) {
            item("cr-h") { A2Section("From creators you read", "Other works by writers and artists of your books") }
            items(creators.take(16), key = { "cr-${it.aniListId}" }) { c -> CardRow(c, model.stateOf(c), c.ref in followed, { find(c) }, { follow(c) }) }
        }
        item("manage") {
            Column(Modifier.padding(top = 12.dp)) {
                A2Row(
                    cover = null, showCover = false, title = "Matching & sources",
                    subtitle = "How your books were identified · fix a match (optional)",
                    onClickLabel = "Open Matching & sources", onClick = { navigator?.push(MugiBookMatchesScreen()) },
                )
                A2Note(
                    "Recommendations and adaptations come from public catalogs for books in your regular Library (${d.books} identified). " +
                        "Found / not found means your installed sources were actually searched.",
                )
                model.discoveryTiming?.let { A2Note("Last load on this phone: $it") }
                MugiDataSourcesSection(A2.Text, A2.Muted, A2.Accent)
            }
        }
    }
    val nothing = adaptations.isEmpty() && recommended.isEmpty() && missing.isEmpty() && creators.isEmpty()
    if (width == Atlas2Rules.Width.EXPANDED && !nothing) {
        Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1.1f), state = model.discoveryList.withToTop(), contentPadding = PaddingValues(bottom = 24.dp)) { header(); left() }
            LazyColumn(Modifier.weight(1f), state = model.discoveryRight, contentPadding = PaddingValues(bottom = 24.dp)) { right() }
        }
    } else {
        LazyColumn(state = model.discoveryList.withToTop(), contentPadding = PaddingValues(bottom = 24.dp)) {
            header()
            if (nothing) item("none") {
                A2Empty(
                    "All caught up",
                    "Your identified books have no adaptations, missing installments or recommendations right now. New ones appear after the daily refresh.",
                    "Explore instead",
                ) { onOpenTab(2) }
            }
            left(); right()
        }
    }
}

/**
 * Adaptation card: the poster with only its kind on it; title, facts, availability and one action below the art
 * (no text crowded over the image). Availability keeps its four separate facts (see [WatchStates]).
 */
@Composable
private fun PosterCard(c: MugiDiscovery.Card, followed: Boolean, onWatch: () -> Unit, onFollow: () -> Unit) {
    val access = remember(c) { MugiDiscovery.watchAccess(c) }
    val canPlay = access == null || !access.startsWith("None")
    val action = Atlas2Rules.actionFor(c, canPlay)
    Column(Modifier.width(176.dp).a2Card(radius = 18.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            A2Cover(c.cover, Modifier.fillMaxSize(), radius = 18.dp, description = null)
            A2Pill(c.kind, Color(0xFFDDE2EA), modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(Color(0x990E0E10), androidx.compose.foundation.shape.RoundedCornerShape(50)))
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(c.title, color = A2.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = A2.Heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(c.dateText?.take(4), Atlas2Rules.unitsText(c.units)).joinToString(" · ").ifEmpty { c.kind }, color = A2.Muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(c.reason, color = A2.Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (c.isAnime && !c.canFollow) WatchStates(c, access)
            when (action) {
                Atlas2Rules.CardAction.WATCH -> A2Button("Watch", icon = Icons.Outlined.PlayArrow, modifier = Modifier.padding(top = 4.dp), onClick = onWatch)
                Atlas2Rules.CardAction.FOLLOW -> A2Button(if (followed) "Following" else "Follow", filled = !followed, icon = if (followed) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone, modifier = Modifier.padding(top = 4.dp), onClick = onFollow)
                Atlas2Rules.CardAction.NONE -> if (c.canWatch) A2Button("Details", filled = false, modifier = Modifier.padding(top = 4.dp), onClick = onWatch)
                Atlas2Rules.CardAction.FIND -> {}
            }
        }
    }
}

/** Book card row with its reason and the saved Find state (never a guess: "Not checked" until searched). */
@Composable
private fun CardRow(c: MugiDiscovery.Card, state: MugiSourceFind.State?, followed: Boolean, onFind: () -> Unit, onFollow: () -> Unit) {
    val action = Atlas2Rules.actionFor(c, true)
    A2Row(
        cover = c.cover, title = c.title, subtitle = Atlas2Rules.formatsLine(c), detail = c.reason,
        onClickLabel = if (action == Atlas2Rules.CardAction.FOLLOW) "Follow ${c.title}" else "Find ${c.title} in your sources",
        onClick = if (action == Atlas2Rules.CardAction.FOLLOW) onFollow else onFind,
        pill = when {
            action == Atlas2Rules.CardAction.FOLLOW -> ({ A2Pill(if (followed) "Following" else "Announced" + (c.dateText?.let { " · $it" } ?: ""), if (followed) A2.Good else A2.Accent) })
            state == MugiSourceFind.State.IN_LIBRARY || state == MugiSourceFind.State.FOUND -> ({ A2Pill(state.label, A2.Good, Icons.AutoMirrored.Outlined.MenuBook) })
            state == MugiSourceFind.State.POSSIBLE -> ({ A2Pill(state.label, A2.Warn) })
            state != null && state != MugiSourceFind.State.NOT_CHECKED -> ({ A2Pill(state.label, A2.Muted) })
            else -> null
        },
        trailing = {
            Icon(
                if (action == Atlas2Rules.CardAction.FOLLOW) (if (followed) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone) else Icons.Outlined.TravelExplore,
                contentDescription = null, tint = A2.Accent, modifier = Modifier.padding(horizontal = 8.dp),
            )
        },
    )
}

/**
 * Four separate watch facts: Released (catalog) · Add-on coverage · Streams found (on request) · Verified playback.
 * Nothing is opened or played by checking.
 */
@Composable
private fun WatchStates(c: MugiDiscovery.Card, access: String?) {
    val ids = remember(c) { listOfNotNull("al" to c.aniListId.toString(), c.malId?.let { "mal" to it.toString() }).toMap() }
    val verified = remember(c) { runCatching { eu.kanade.tachiyomi.EmbeddedHost.verifiedPlayback?.invoke(ids) }.getOrNull() == true }
    var streams by remember(c) { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var asking by remember(c) { androidx.compose.runtime.mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lines = buildList {
        add((if (c.canWatch) "Released" else "Not released") to (if (c.canWatch) A2.Good else A2.Muted))
        if (access != null) add(access to (if (access.startsWith("None")) A2.Warn else A2.Good))
        if (verified) add("Played in Cinema" to A2.Good)
        streams?.let { add(it to if (it.startsWith("Streams found")) A2.Good else A2.Muted) }
    }
    Text(lines.joinToString(" · ") { it.first }, color = lines.lastOrNull()?.second ?: A2.Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    val find = eu.kanade.tachiyomi.EmbeddedHost.findStreams
    if (find != null && c.canWatch && streams == null && access != null && !access.startsWith("None")) Text(
        if (asking) "Asking your add-ons…" else "Check streams", color = A2.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.a2ClickText("Check streams for ${c.title}") {
            if (!asking) { asking = true; scope.launch { streams = runCatching { find(ids, c.format == "MOVIE") }.getOrNull() ?: "Couldn't ask the add-ons"; asking = false } }
        }.padding(vertical = 4.dp),
    )
}
