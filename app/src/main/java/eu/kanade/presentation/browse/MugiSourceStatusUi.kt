package eu.kanade.presentation.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.mugiReadGlassPanel
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.presentation.library.components.MugiSourcePause
import kotlinx.coroutines.launch
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Modern Browse: how each source's status is SHOWN. Display only — the checks themselves belong to
 * [MugiSourceHealth] (results you started) and [MugiSourcePause] (auto-paused after failures); this
 * reads them and never runs a check on its own. Nothing here is guessed: no result = "Never checked".
 */
object MugiSourceStatusUi {
    enum class Kind { ONLINE, OFFLINE, STALE, NEVER, AUTO_DISABLED, DISABLED }
    data class Ui(val kind: Kind, val label: String, val color: Color, val detail: String)

    val Green = Color(0xFF4CD787)
    val Amber = Color(0xFFFFC94D)
    val Red = Color(0xFFFF5A5F)
    val Grey = Color(0xFF8E94A0)

    private const val STALE_MS = 24 * 60 * 60 * 1000L

    fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
        val m = ((now - at) / 60_000).coerceAtLeast(0)
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 60 * 24 -> "${m / 60} hr ago"
            else -> "${m / (60 * 24)} day${if (m / (60 * 24) > 1) "s" else ""} ago"
        }
    }

    fun of(id: Long, results: Map<Long, MugiSourceHealth.Result>, paused: Set<Long>, disabled: Set<String>, now: Long = System.currentTimeMillis()): Ui {
        val r = results[id]
        val checked = r?.let { "Checked ${ago(it.at, now)}" }
        return when {
            id.toString() in disabled -> Ui(Kind.DISABLED, "Disabled", Grey, "Manually disabled" + (checked?.let { "\n$it" } ?: ""))
            id in paused -> Ui(Kind.AUTO_DISABLED, "Offline", Red, "Auto-disabled" + (checked?.let { "\n$it" } ?: ""))
            r == null || r.status == MugiSourceHealth.Status.NOT_CHECKED -> Ui(Kind.NEVER, "Never checked", Grey, "Not checked yet")
            now - r.at >= STALE_MS -> Ui(Kind.STALE, "Stale", Amber, checked!!)
            r.status == MugiSourceHealth.Status.WORKING -> Ui(Kind.ONLINE, "Online", Green, checked!!)
            r.status == MugiSourceHealth.Status.SLOW -> Ui(Kind.ONLINE, "Online", Green, "Slow · " + checked!!)
            else -> Ui(Kind.OFFLINE, "Offline", Red, checked!!)
        }
    }
}

/** The current status lookup for composables (recomposes when results or pauses change). */
@Composable
fun rememberMugiSourceStatus(): (Long) -> MugiSourceStatusUi.Ui {
    val results by MugiSourceHealth.results
    val pauseVersion by MugiSourcePause.version
    val prefs = remember { Injekt.get<SourcePreferences>() }
    val disabled by prefs.disabledSources.collectAsState()
    val paused = remember(pauseVersion) { MugiSourcePause.pausedIds() }
    return { id -> MugiSourceStatusUi.of(id, results, paused, disabled) }
}

/** Status dot + label, and the detail lines under it (right side of a source row). */
@Composable
fun MugiSourceStatusText(ui: MugiSourceStatusUi.Ui, modifier: Modifier = Modifier) {
    Column(modifier.widthIn(max = 124.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(ui.color))
            Spacer(Modifier.width(6.dp))
            Text(ui.label, color = Color(0xFFF5F7FA), fontSize = 14.sp, maxLines = 1)
        }
        Text(ui.detail, color = Color(0xFFB9BEC9), fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The compact health summary: online / offline / stale counts over [ids], the last finished check,
 * and refresh (runs the existing check for these sources). [onClick] opens All sources when given.
 */
@Composable
fun MugiSourceHealthSummary(ids: List<Long>, title: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val status = rememberMugiSourceStatus()
    val results by MugiSourceHealth.results
    val checking by MugiSourceHealth.checking
    val scope = rememberCoroutineScope()
    val list = ids.distinct().map(status)
    val online = list.count { it.kind == MugiSourceStatusUi.Kind.ONLINE }
    val offline = list.count { it.kind == MugiSourceStatusUi.Kind.OFFLINE || it.kind == MugiSourceStatusUi.Kind.AUTO_DISABLED }
    val stale = list.count { it.kind == MugiSourceStatusUi.Kind.STALE }
    val never = list.count { it.kind == MugiSourceStatusUi.Kind.NEVER }
    val last = ids.mapNotNull { results[it]?.at }.maxOrNull()
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.widthIn(max = 640.dp).fillMaxWidth().mugiReadGlassPanel(shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "All sources", onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Layers, contentDescription = null, tint = Color(0xFFF5F7FA), modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFFF5F7FA), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                buildList {
                    add("$online Online"); add("$offline Offline")
                    if (stale > 0) add("$stale Stale")
                    if (never > 0 && online + offline + stale == 0) add("$never not checked")
                }.joinToString(" • "),
                color = Color(0xFFD5D9E0), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    checking -> "Checking…"
                    last != null -> "Last checked ${MugiSourceStatusUi.ago(last)}"
                    else -> "Not checked yet"
                },
                color = Color(0xFFB9BEC9), fontSize = 12.sp, maxLines = 1,
            )
        }
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !checking && ids.isNotEmpty(), onClickLabel = "Check sources now") {
                    scope.launch { MugiSourceHealth.check(ids) }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(40.dp).mugiReadGlassPanel(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF7DD3FC))
                else Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Color(0xFFF5F7FA), modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Suppress("unused")
private val minTouch = Modifier.heightIn(min = 48.dp)
