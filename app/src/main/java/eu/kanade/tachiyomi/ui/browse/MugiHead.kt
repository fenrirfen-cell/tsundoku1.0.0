package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.components.SourceIcon
import eu.kanade.presentation.components.MugiBackdrop
import eu.kanade.presentation.components.MugiFriendsMore
import eu.kanade.presentation.components.MugiGlass
import eu.kanade.presentation.components.mugiColorPanel
import eu.kanade.presentation.components.mugiGlass
import eu.kanade.presentation.components.rememberMugiBlur
import eu.kanade.tachiyomi.R
import tachiyomi.domain.source.model.Source
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** How the top of Home, a plugin's page and AniList's looks (owner-approved pictures, Dec 31). */
internal enum class MugiHeadLook(val title: String, val line: String) {
    GLASS("Glass", "Like your cards"), ROUND("Round", "Plugins as circles"), BOOK("Book colors", "From the cover in front")
}

internal object MugiHeads {
    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_head"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val look = mutableStateOf(read(runCatching { prefs()?.getString("look", null) }.getOrNull()))

    fun use(next: MugiHeadLook) {
        look.value = next
        prefs()?.edit()?.putString("look", next.name)?.apply()
    }

    fun read(name: String?) = MugiHeadLook.entries.firstOrNull { it.name == name } ?: MugiHeadLook.GLASS

    /** The plugin that was open on each side (true = novels), to come back to when you switch. */
    private val left = HashMap<Boolean, Long?>()

    /** Leaves one side with [open]; gives what was open on the other. AniList is on both. */
    fun turn(toNovels: Boolean, open: Long?, aniList: Long): Long? {
        left[!toNovels] = open
        return if (open == aniList) open else left[toNovels]?.takeIf { it != aniList }
    }
}

/**
 * Pure (tested): the names under round plugins. Short ones whole; else the first word, or what follows it when others start
 * the same ("Novel Archive" and "Novel Fire" are "Archive" and "Fire").
 */
internal fun mugiShortNames(names: List<String>): List<String> {
    val firsts = names.groupingBy { it.trim().substringBefore(' ').lowercase() }.eachCount()
    return names.map { raw ->
        val n = raw.trim()
        val first = n.substringBefore(' ')
        val rest = n.substringAfter(' ', "").trim()
        when {
            n.length <= 9 || rest.isEmpty() -> n
            (firsts[first.lowercase()] ?: 0) > 1 -> rest
            first.length < 3 || first.equals("the", true) -> n
            else -> first
        }
    }
}

private val Round = RoundedCornerShape(24.dp)

@Composable
private fun Modifier.panel(look: MugiHeadLook): Modifier = when (look) {
    MugiHeadLook.GLASS -> mugiGlass(Round)
    // calmer than glass: no edge, the circles have theirs
    MugiHeadLook.ROUND -> {
        val light = MugiGlass.light
        clip(Round).background(Brush.verticalGradient(if (light) listOf(Color(0xC4FFFFFF), Color(0x80FFFFFF)) else listOf(Color(0x30FFFFFF), Color(0x17FFFFFF))))
    }
    MugiHeadLook.BOOK -> {
        val cover = MugiBackdrop.page.value ?: MugiBackdrop.cover.value
        if (cover == null) mugiGlass(Round) else mugiColorPanel(rememberMugiBlur(cover), Round)
    }
}

/**
 * One panel: Manga and Novels in big words (the grey one switches), search, Friends and ⋯, and the plugins under them.
 * [single]: only one kind of books is on, so there's nothing to switch. [line]: something is wrong with this plugin.
 */
@Composable
internal fun MugiHead(
    novels: Boolean, single: Boolean, onSide: (Boolean) -> Unit, search: String, onSearch: () -> Unit, line: String? = null, onLine: () -> Unit = {},
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)?, tabs: (@Composable () -> Unit)?,
) {
    val look = MugiHeads.look.value
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp).panel(look).padding(bottom = if (tabs == null) 4.dp else if (look == MugiHeadLook.ROUND) 9.dp else 5.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 7.dp, end = 5.dp, top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (single) {
                Word("Home", true) {}
            } else {
                Word("Manga", !novels) { onSide(false) }
                Word("Novels", novels) { onSide(true) }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(46.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = search, onClick = onSearch).semantics { contentDescription = search },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Search, contentDescription = null, tint = MugiGlass.ink, modifier = Modifier.size(23.dp)) }
            MugiFriendsMore(Modifier, menu, flat = true)
        }
        if (line != null) {
            Text(
                line, color = MugiGlass.progress, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 9.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "What's wrong", onClick = onLine).padding(horizontal = 6.dp, vertical = 5.dp),
            )
        }
        tabs?.invoke()
    }
}

/** Both words keep their place; the side you're on is the big one. */
@Composable
private fun Word(name: String, on: Boolean, onClick: () -> Unit) {
    val size by androidx.compose.animation.core.animateFloatAsState(if (on) 22f else 17f, label = "side")
    Box(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = !on, role = Role.Tab, onClickLabel = "Switch to $name", onClick = onClick)
            .semantics { selected = on; if (on) heading() }.padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(name, color = if (on) MugiGlass.ink else MugiGlass.ink.copy(alpha = if (MugiHeads.look.value == MugiHeadLook.BOOK) 0.66f else if (MugiGlass.light) 0.5f else 0.46f), fontSize = size.sp, lineHeight = 27.sp, letterSpacing = 0.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Bold, maxLines = 1)
    }
}

/** A plugin as a circle with its name under it; the open one has a bright ring. */
@Composable
internal fun MugiRoundTab(on: Boolean, held: Boolean, name: String, icon: @Composable () -> Unit) {
    val ink = MugiGlass.ink
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.padding(top = 3.dp).size(44.dp)
                .drawBehind { if (on && !MugiGlass.light) drawCircle(Brush.radialGradient(0.72f to Color(0x3DFFFFFF), 1f to Color.Transparent, radius = size.width * 0.72f), radius = size.width * 0.72f) }
                .clip(CircleShape).background(ink.copy(alpha = if (held) 0.3f else 0.1f)).border(if (on) 2.dp else 1.dp, if (on) ink else ink.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Text(
            name, color = if (on) ink else MugiGlass.soft, fontSize = 12.sp, lineHeight = 15.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 1.dp, end = 1.dp),
        )
    }
}

/** In a panel only the open plugin has a shape of its own. */
internal fun Modifier.mugiFlatTab(on: Boolean, held: Boolean): Modifier = clip(CircleShape).drawBehind {
    if (on || held) drawRect(if (MugiGlass.light) Color.White.copy(alpha = if (held) 1f else 0.92f) else Color.White.copy(alpha = if (held) 0.32f else 0.19f))
}

// ---- choosing ----

/** Top of the page in Change this page: the three looks with your own plugins in them. A tap counts at once. */
@Composable
internal fun MugiHeadPicker(novels: Boolean) {
    val now = MugiHeads.look.value
    val sources = mugiInstalledSources(novels).orEmpty().take(3)
    Column(Modifier.fillMaxWidth().mugiGlass(RoundedCornerShape(26.dp)).padding(start = 12.dp, end = 12.dp, top = 13.dp, bottom = 12.dp)) {
        Text("Top of the page", color = MugiGlass.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
        Text("For Home and every plugin's page", color = MugiGlass.soft, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 3.dp))
        MugiHeadLook.entries.forEach { l ->
            val on = l == now
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(shape).background(if (MugiGlass.light) Color(0x59FFFFFF) else Color(0x33000000)).border(if (on) 2.5.dp else 1.dp, if (on) MugiGlass.main else MugiGlass.line, shape)
                    .clickable(role = Role.RadioButton) { MugiHeads.use(l) }.semantics { selected = on }.padding(7.dp),
            ) {
                Small(l, novels, sources)
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 3.dp, top = 7.dp, bottom = 1.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(l.title, color = MugiGlass.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(l.line, color = MugiGlass.soft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) MugiGlass.main else Color.Transparent), contentAlignment = Alignment.Center) {
                        if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = MugiGlass.onMain, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Small(look: MugiHeadLook, novels: Boolean, sources: List<Source>) {
    val ink = MugiGlass.ink
    Column(Modifier.fillMaxWidth().clearAndSetSemantics {}.panel(look).padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Manga" to !novels, "Novels" to novels).forEach { (n, on) ->
                Text(n, color = if (on) ink else ink.copy(alpha = 0.46f), fontSize = if (on) 19.sp else 15.sp, lineHeight = 23.sp, letterSpacing = 0.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            listOf(Icons.Outlined.Search, Icons.Outlined.Groups, Icons.Outlined.MoreHoriz).forEach { Icon(it, contentDescription = null, tint = ink, modifier = Modifier.size(19.dp)) }
        }
        val names = mugiShortNames(listOf("AniList") + sources.map { it.name })

        @Composable
        fun Art(i: Int, size: Int) = if (i == 0) {
            Icon(painterResource(R.drawable.brand_anilist), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(size.dp).clip(RoundedCornerShape(5.dp)))
        } else {
            Box(Modifier.size(size.dp).clip(RoundedCornerShape(5.dp))) { SourceIcon(source = sources[i - 1], modifier = Modifier.fillMaxSize()) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (look == MugiHeadLook.ROUND) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MugiRoundTab(true, false, "Home") { Icon(Icons.Filled.Home, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp)) } }
                names.forEachIndexed { i, n -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { MugiRoundTab(false, false, n) { Art(i, 22) } } }
            } else {
                Box(Modifier.size(34.dp, 30.dp).mugiFlatTab(true, false), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Home, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp)) }
                names.forEachIndexed { i, n ->
                    Row(Modifier.weight(1f).height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Art(i, 14)
                        Text(n, color = MugiGlass.soft, fontSize = 11.5.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}
