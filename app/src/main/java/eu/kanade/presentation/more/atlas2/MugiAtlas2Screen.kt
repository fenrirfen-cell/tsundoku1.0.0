package eu.kanade.presentation.more.atlas2

import android.app.Activity
import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.MugiReadingAssistantHost
import eu.kanade.presentation.util.Screen
import kotlinx.coroutines.launch

/**
 * Reading Atlas 2.0 (owner-approved four-tab design, docs/atlas2/approved-four-tab-mockup.png):
 * Discovery · Story Paths · Expedition · Companion. Regular Library only; Secret Library and incognito content are
 * never read, shown or sent. Each tab loads the first time it's opened; the classic Atlas stays reachable from
 * settings ("Classic Atlas") until the owner approves the switch.
 */
class MugiAtlas2Screen(private val startTab: Int = 0) : Screen() {

    @Composable
    override fun Content() = eu.kanade.presentation.more.settings.MugiGlassPage { Page() }

    @Composable
    private fun Page() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val model = remember { Atlas2Model.shared(context.applicationContext) }
        // kept through rotation, folding / unfolding (saved state) and also in the per-profile model, so a recreated
        // screen (activity recreated by a window-size change) reopens the tab you were on
        var tab by rememberSaveable { mutableIntStateOf((if (startTab == 0) model.lastTab else startTab).coerceIn(0, 3)) }
        LaunchedEffect(tab) { model.lastTab = tab }
        // ↻ refreshes the open tab only (skips its 1-day cache)
        var refresh by remember { mutableIntStateOf(0) }
        val busy = when (tab) {
            0 -> model.discoveryLoad == Atlas2Model.Load.LOADING
            1 -> model.atlasLoad == Atlas2Model.Load.LOADING
            2 -> model.expLoad == Atlas2Model.Load.LOADING || model.checking
            else -> false
        }

        BoxWithConstraints(Modifier.fillMaxSize().background(A2.Bg)) {
            val width = Atlas2Rules.widthOf(maxWidth.value.toInt())
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Back") { navigator.pop() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = A2.Text)
                    }
                    Text(
                        "Reading Atlas", color = A2.Text, fontWeight = FontWeight.Bold, fontSize = 22.sp, fontFamily = A2.Heading,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !busy, role = Role.Button, onClickLabel = "Refresh ${Atlas2Rules.Tab.entries[tab].label}") { refresh++ },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = if (busy) A2.Muted else A2.Text) }
                }
                MugiReadingAssistantHost()
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = A2.Accent, trackColor = Color.Transparent)
                Atlas2Tabs(tab) { tab = it }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    // phones and fold cover screens: full width; fold inner screen: comfortable reading width; tablets: two panes inside each tab
                    val cap = if (width == Atlas2Rules.Width.MEDIUM) Modifier.widthIn(max = 760.dp) else Modifier
                    Crossfade(tab, animationSpec = tween(180), label = "atlas2tab", modifier = cap.fillMaxHeight()) { t ->
                        when (t) {
                            0 -> DiscoveryTab(model, width, refresh, onOpenTab = { tab = it })
                            1 -> StoryPathsTab(model, width, refresh)
                            2 -> ExpeditionTab(model, width, refresh)
                            else -> CompanionTab(model, width)
                        }
                    }
                }
            }
        }
    }
}

/** Segmented tabs: Discovery · Story Paths · Expedition · Companion (scrolls on very narrow cover screens). */
@Composable
private fun Atlas2Tabs(selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        // narrow cover screens: smaller labels so all four tabs stay readable without scrolling
        val labelSize = if (maxWidth < 380.dp) 12.sp else 14.sp
        Row(Modifier.widthIn(max = 620.dp).fillMaxWidth().height(46.dp).a2Card(radius = 23.dp).padding(3.dp)) {
            Atlas2Rules.Tab.entries.forEachIndexed { i, t ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                        .then(if (on) Modifier.a2Card(radius = 20.dp, selected = true) else Modifier)
                        .selectable(selected = on, role = Role.Tab) { onSelect(i) }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t.label, color = if (on) A2.OnAccent else A2.Text, fontSize = labelSize, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

internal fun Context.activity(): Activity? =
    generateSequence(this) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** Opens an anime / movie in Cinema by its exact AniList (or MyAnimeList) id; nothing about the book goes along. */
internal fun watchInCinema(context: Context, aniListId: Int?, malId: Int?, movie: Boolean, title: String, cover: String?) {
    val a = context.activity() ?: return
    if (aniListId != null && aniListId > 0) {
        eu.kanade.tachiyomi.EmbeddedHost.openWatchTitle?.invoke(a, aniListId, malId, movie, title, cover)
        return
    }
    if (malId != null) eu.kanade.tachiyomi.EmbeddedHost.openWatchIds?.invoke(a, mapOf("mal" to malId.toString()), movie, title, cover)
}

@Composable
internal fun rememberLauncher(): (suspend () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    return remember(scope) { { block -> scope.launch { block() } } }
}
