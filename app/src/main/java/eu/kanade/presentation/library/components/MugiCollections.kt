package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import eu.kanade.presentation.category.visualName
import eu.kanade.tachiyomi.data.library.SmartCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.model.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Smart Categories in the library (Final Patch pictures 01–03): main collections (All, Manga,
 * Manhwa, Manhua, Comics, Novels › Light / Web / Traditional, Uncategorized) narrow the books on
 * the current category page; your own categories stay the pages. A book's collection comes only
 * from clear format tags (SmartCategories); with no clear tag it's Uncategorized, never guessed.
 * The choice is remembered (normal library only; the Private Library has its own screen).
 */
object MugiCollections {
    const val ALL = "All"
    val main = listOf("All", "Manga", "Manhwa", "Manhua", "Comics", "Novels", "Uncategorized")
    val novelTypes = listOf("Light Novels", "Web Novels", "Traditional Novels")

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences("mugi_collections", android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    val primary = mutableStateOf(prefs()?.getString("primary", ALL) ?: ALL)
    val subtype = mutableStateOf(prefs()?.getString("subtype", null))

    fun pick(p: String, s: String? = null) {
        primary.value = p
        subtype.value = s
        prefs()?.edit()?.putString("primary", p)?.putString("subtype", s)?.apply()
    }

    val active: Boolean get() = primary.value != ALL

    /** The label under the category bar ("Light Novels", "Manhwa"…); null for All. */
    val label: String? get() = subtype.value ?: primary.value.takeIf { it != ALL }

    fun matches(manga: Manga): Boolean {
        val p = primary.value
        if (p == ALL) return true
        val s = SmartCategories.suggestAlways(manga)
        val explicitManga = !manga.isNovel && manga.genre.orEmpty().any { it.trim().equals("japanese", true) || it.trim().equals("japanese manga", true) }
        return when (p) {
            "Novels" -> manga.isNovel && (subtype.value == null || s?.subtype == subtype.value)
            "Manga" -> explicitManga && s == null
            "Uncategorized" -> !manga.isNovel && s == null && !explicitManga
            else -> s?.primary == p
        }
    }
}

/** The compact tree: main collections (Novels opens its types), your categories, Manage categories. */
@Composable
internal fun MugiCollectionsPanel(
    categories: List<Category>,
    current: Int,
    onPickCategory: (Int) -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val modern = eu.kanade.tachiyomi.EmbeddedHost.isMugiModern
    val bg = if (modern) Color(0xFF1D2028) else Color(0xFF2A1A0E)
    val text = if (modern) Color(0xFFF5F5F6) else Color(0xFFF4E5C7)
    val muted = if (modern) Color(0xFFB9BEC9) else Color(0xFFD8C7A6)
    val amber = if (modern) Color(0xFFFFB62E) else Color(0xFFE2BA72)
    val line = if (modern) Color(0xFF2E323D) else Color(0xFFC9954D)
    val p = MugiCollections.primary.value
    val sub = MugiCollections.subtype.value
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bg)
                .border(1.dp, line, RoundedCornerShape(18.dp)).padding(vertical = 10.dp),
        ) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Layers, null, tint = amber, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text("Smart Categories", color = text, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Close", onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Text("✕", color = text, fontSize = 18.sp)
                }
            }
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("Main collections", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                MugiCollections.main.forEach { name ->
                    val on = p == name && (name != "Novels" || sub == null)
                    TreeRow(name, if (name == "Novels") Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.Folder, on, 0, text, amber) {
                        MugiCollections.pick(name); if (name != "Novels") onDismiss()
                    }
                    if (name == "Novels" && p == "Novels") {
                        MugiCollections.novelTypes.forEach { t ->
                            TreeRow(t, Icons.AutoMirrored.Outlined.MenuBook, sub == t, 1, text, amber) { MugiCollections.pick("Novels", t); onDismiss() }
                        }
                    }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(min = 1.dp).background(line))
                Text("Custom collections", color = muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                categories.forEachIndexed { i, c ->
                    TreeRow(c.visualName, Icons.Outlined.BookmarkBorder, i == current, 0, text, amber, chevron = true) { onPickCategory(i); onDismiss() }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(min = 1.dp).background(line))
                TreeRow("Manage categories", Icons.Outlined.Settings, false, 0, text, amber, chevron = true) { onDismiss(); onManage() }
            }
        }
    }
}

@Composable
private fun TreeRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    depth: Int,
    text: Color,
    amber: Color,
    chevron: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(start = (depth * 28).dp).heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp)).background(if (selected) amber.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) amber else text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = if (selected) amber else text, fontSize = 16.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (selected) Text("✓", color = amber, fontSize = 18.sp)
        if (chevron) Text("›", color = text, fontSize = 20.sp)
    }
}
