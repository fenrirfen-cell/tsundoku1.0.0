package eu.kanade.presentation.browse

import androidx.compose.foundation.border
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.mugiReadGlassPanel
import eu.kanade.presentation.library.components.MugiSourceHealth
import eu.kanade.presentation.library.components.MugiSourcePause

/**
 * Modern Browse: how each source's status is SHOWN. Display only — all data comes from the shared store
 * [MugiSourceHealth.info] (second Claude's checker: ten statuses, stale marker, last attempt vs last success,
 * automatic pausing / login holds via [MugiSourcePause]). Nothing here runs its own checks or guesses.
 */
object MugiSourceStatusUi {
    enum class Kind { ONLINE, OFFLINE, STALE, NEVER, AUTO_DISABLED, DISABLED, LOGIN, TEMPORARY, CHECKING }
    data class Ui(val kind: Kind, val label: String, val color: Color, val detail: String, val advice: String? = null)

    fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
        val m = ((now - at) / 60_000).coerceAtLeast(0)
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 60 * 24 -> "${m / 60} hr ago"
            else -> "${m / (60 * 24)} day${if (m / (60 * 24) > 1) "s" else ""} ago"
        }
    }

    fun of(i: MugiSourceHealth.Info, now: Long = System.currentTimeMillis()): Ui {
        val color = Color(MugiSourceHealth.color(i.health))
        val lines = buildList {
            when {
                i.health == MugiSourceHealth.Health.MANUALLY_DISABLED -> add("Manually disabled")
                i.autoPaused -> add("Auto-disabled")
                i.needsLogin -> add("Skipped in searches for a while")
            }
            i.lastAttemptAt?.let { add("Checked ${ago(it, now)}" + if (i.stale && i.health != MugiSourceHealth.Health.CHECKING) " · stale" else "") }
            if (i.lastSuccessAt != null && i.lastSuccessAt != i.lastAttemptAt) add("Last worked ${ago(i.lastSuccessAt, now)}")
            if (isEmpty()) add(if (i.health == MugiSourceHealth.Health.CHECKING) "Checking now…" else "Not checked yet")
        }
        val kind = when {
            i.health == MugiSourceHealth.Health.MANUALLY_DISABLED -> Kind.DISABLED
            i.health == MugiSourceHealth.Health.CHECKING -> Kind.CHECKING
            i.autoPaused -> Kind.AUTO_DISABLED
            i.health == MugiSourceHealth.Health.AUTH_REQUIRED || i.health == MugiSourceHealth.Health.VERIFICATION_REQUIRED ||
                i.health == MugiSourceHealth.Health.ACCESS_BLOCKED || i.needsLogin -> Kind.LOGIN
            i.health == MugiSourceHealth.Health.NEVER_CHECKED -> Kind.NEVER
            i.stale -> Kind.STALE
            i.health == MugiSourceHealth.Health.ONLINE || i.health == MugiSourceHealth.Health.SLOW -> Kind.ONLINE
            i.health.temporary -> Kind.TEMPORARY
            else -> Kind.OFFLINE
        }
        // the shared labels as they are (Authentication required, Verification required, Access blocked, …);
        // a stale result keeps its status, with an amber dot and "stale" next to its time
        val label = i.health.label
        val dot = if (kind == Kind.STALE) Color(0xFFFFC94D) else color
        return Ui(kind, label, dot, lines.joinToString("\n"), MugiSourceHealth.advice(i))
    }
}

/** The current status lookup for composables (recomposes when results, checks or pauses change). */
@Composable
fun rememberMugiSourceStatus(): (Long) -> MugiSourceStatusUi.Ui {
    @Suppress("UNUSED_VARIABLE") val results by MugiSourceHealth.results
    @Suppress("UNUSED_VARIABLE") val inFlight by MugiSourceHealth.inFlight
    @Suppress("UNUSED_VARIABLE") val pauseVersion by MugiSourcePause.version
    return { id -> MugiSourceStatusUi.of(MugiSourceHealth.info(id)) }
}

/** Status dot + label and the detail lines (right side of a source row). Tap: plain-words advice, when there is any. */
@Composable
fun MugiSourceStatusText(ui: MugiSourceStatusUi.Ui, modifier: Modifier = Modifier) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier.widthIn(max = 124.dp).clip(RoundedCornerShape(8.dp))
                .then(if (ui.advice != null) Modifier.clickable(onClickLabel = "What this status means") { open = true } else Modifier),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(ui.color))
                Spacer(Modifier.width(6.dp))
                Text(ui.label, color = Color(0xFFF5F6F8), fontSize = 14.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (ui.advice != null) Text(" ⓘ", color = Color(0xFFB4B5BA), fontSize = 12.sp)
            }
            Text(ui.detail, color = Color(0xFFB4B5BA), fontSize = 12.sp, lineHeight = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        androidx.compose.material3.DropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            shape = RoundedCornerShape(14.dp), containerColor = eu.kanade.presentation.components.MugiIslandLook.Sheet,
        ) {
            Text(ui.advice.orEmpty(), color = Color(0xFFF5F6F8), fontSize = 13.sp, modifier = Modifier.widthIn(max = 280.dp).padding(horizontal = 14.dp, vertical = 8.dp))
        }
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
    val progress by MugiSourceHealth.progress
    val lastFull by MugiSourceHealth.lastFullCheck
    val outage by MugiSourceHealth.lastRunWasOutage
    // old results are refreshed quietly in the background (the shared checker decides when)
    androidx.compose.runtime.LaunchedEffect(ids) { if (ids.isNotEmpty()) MugiSourceHealth.refreshStaleIfDue(ids) }
    val list = ids.distinct().map(status)
    val online = list.count { it.kind == MugiSourceStatusUi.Kind.ONLINE }
    val offline = list.count { it.kind == MugiSourceStatusUi.Kind.OFFLINE || it.kind == MugiSourceStatusUi.Kind.AUTO_DISABLED }
    val stale = list.count { it.kind == MugiSourceStatusUi.Kind.STALE }
    val login = list.count { it.kind == MugiSourceStatusUi.Kind.LOGIN }
    val never = list.count { it.kind == MugiSourceStatusUi.Kind.NEVER }
    val last = lastFull ?: ids.mapNotNull { results[it]?.at }.maxOrNull()
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.widthIn(max = 640.dp).fillMaxWidth().mugiReadGlassPanel(shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "All sources", onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Layers, contentDescription = null, tint = Color(0xFFF5F6F8), modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFFF5F6F8), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                buildList {
                    add("$online Online"); add("$offline Offline")
                    if (stale > 0) add("$stale Stale")
                    if (login > 0) add("$login need access")
                    if (never > 0 && online + offline + stale == 0) add("$never not checked")
                }.joinToString(" • "),
                color = Color(0xFFD5D9E0), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    progress.running && !progress.background -> "Checking ${progress.done}/${progress.total}…"
                    progress.running -> "Refreshing old results in the background (${progress.done}/${progress.total})…"
                    last != null -> "Last checked ${MugiSourceStatusUi.ago(last)}" + if (outage) " · last check hit a connection problem, earlier results kept" else ""
                    else -> "Not checked yet"
                },
                color = Color(0xFFB4B5BA), fontSize = 12.sp, maxLines = 1,
            )
        }
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !checking && ids.isNotEmpty(), onClickLabel = "Check sources now") {
                    MugiSourceHealth.checkAll(ids)
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(40.dp).mugiReadGlassPanel(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = eu.kanade.presentation.components.MugiAccent.now)
                else Icon(Icons.Outlined.Refresh, contentDescription = null, tint = Color(0xFFF5F6F8), modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** The line under "Browse": "17 online, 1 needs a new check". */
@Composable
fun mugiSourceCounts(ids: List<Long>): String {
    val status = rememberMugiSourceStatus()
    val progress by MugiSourceHealth.progress
    val list = ids.distinct().map(status)
    if (list.isEmpty()) return "No sources yet"
    if (progress.running && !progress.background) return "Checking ${progress.done} of ${progress.total}"
    val online = list.count { it.kind == MugiSourceStatusUi.Kind.ONLINE }
    val old = list.count { it.kind == MugiSourceStatusUi.Kind.STALE || it.kind == MugiSourceStatusUi.Kind.NEVER }
    val off = list.size - online - old - list.count { it.kind == MugiSourceStatusUi.Kind.CHECKING }
    return listOfNotNull(
        "$online online",
        if (off > 0) "$off not working" else null,
        if (old == 1) "1 needs a new check" else if (old > 1) "$old need a new check" else null,
    ).joinToString(", ")
}

/** One short phrase for the health of [ids]: "4 stale", "2 offline · 1 need access", "Refreshing…", "All online". */
@Composable
fun mugiSourceHealthShort(ids: List<Long>): String {
    val status = rememberMugiSourceStatus()
    val progress by MugiSourceHealth.progress
    androidx.compose.runtime.LaunchedEffect(ids) { if (ids.isNotEmpty()) MugiSourceHealth.refreshStaleIfDue(ids) }
    val list = ids.distinct().map(status)
    val offline = list.count { it.kind == MugiSourceStatusUi.Kind.OFFLINE || it.kind == MugiSourceStatusUi.Kind.AUTO_DISABLED }
    val stale = list.count { it.kind == MugiSourceStatusUi.Kind.STALE }
    val login = list.count { it.kind == MugiSourceStatusUi.Kind.LOGIN }
    val never = list.count { it.kind == MugiSourceStatusUi.Kind.NEVER }
    val parts = buildList {
        if (offline > 0) add("$offline offline")
        if (stale > 0) add("$stale stale")
        if (login > 0) add("$login need access")
        if (isEmpty() && never > 0) add("$never not checked")
    }
    return when {
        progress.running -> (parts.firstOrNull()?.let { "$it · " } ?: "") + "refreshing"
        parts.isEmpty() -> if (list.isEmpty()) "No sources" else "All online"
        else -> parts.joinToString(" · ")
    }
}

/**
 * Slim one-line health row (Browse › Sources, owner-approved mockup Dec 19): title, a short status tag and refresh.
 * [onClick] opens All sources when given.
 */
@Composable
fun MugiSourceHealthLine(ids: List<Long>, title: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val checking by MugiSourceHealth.checking
    val short = mugiSourceHealthShort(ids)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x12FFFFFF)).border(1.dp, Color(0x3DD1D1D4), RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "All sources", onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fine = short == "All online"
        Box(Modifier.size(9.dp).clip(CircleShape).background(if (fine) Color(0xFF4CC27A) else Color(0xFFFFBE32)))
        Spacer(Modifier.width(10.dp))
        Text(if (fine) "All sources online" else "$title: $short", color = Color(0xFFF5F6F8), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !checking && ids.isNotEmpty(), onClickLabel = "Check sources now") { MugiSourceHealth.checkAll(ids) },
            contentAlignment = Alignment.Center,
        ) {
            if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = eu.kanade.presentation.components.MugiAccent.now)
            else Icon(Icons.Outlined.Refresh, contentDescription = "Check sources now", tint = Color(0xFFF5F6F8), modifier = Modifier.size(22.dp))
        }
    }
}

@Suppress("unused")
private val minTouch = Modifier.heightIn(min = 48.dp)
