package eu.kanade.presentation.more

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * "See characters early" (owner request Dec 18): the book's whole AniList cast, shown only after you tap and confirm it
 * may spoil later chapters. The choice is remembered per book and can be hidden again. Plain Column, never a scrolling
 * list: it sits inside pages that already scroll (a scroll inside a scroll crashes).
 */
object MugiAllCharactersData {
    data class Character(val name: String, val native: String?, val role: String?, val image: String?)

    private val cache = HashMap<Int, List<Character>>()

    suspend fun load(aniListId: Int): List<Character>? {
        cache[aniListId]?.let { return it }
        val q = "query(\$id:Int){Media(id:\$id){characters(perPage:50,sort:[ROLE,RELEVANCE]){edges{role node{name{full native} image{medium}}}}}}"
        val root = MugiDiscovery.post(q, buildJsonObject { put("id", JsonPrimitive(aniListId)) }) ?: return null
        val edges = ((((root["data"] as? JsonObject)?.get("Media") as? JsonObject)?.get("characters") as? JsonObject)
            ?.get("edges") as? JsonArray).orEmpty()
        fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        val list = edges.mapNotNull { e ->
            val edge = e as? JsonObject ?: return@mapNotNull null
            val node = edge["node"] as? JsonObject ?: return@mapNotNull null
            val name = node["name"] as? JsonObject ?: return@mapNotNull null
            val full = name.str("full") ?: return@mapNotNull null
            Character(
                full, name.str("native"),
                when (edge.str("role")) { "MAIN" -> "Main"; "SUPPORTING" -> "Supporting"; "BACKGROUND" -> "Background"; else -> null },
                (node["image"] as? JsonObject)?.str("medium"),
            )
        }
        cache[aniListId] = list
        return list
    }

    private fun prefs(context: Context) = context.getSharedPreferences(
        eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_all_characters"), Context.MODE_PRIVATE,
    )
    fun shown(context: Context, mangaId: Long) = prefs(context).getBoolean("show_$mangaId", false)
    fun setShown(context: Context, mangaId: Long, on: Boolean) = prefs(context).edit().putBoolean("show_$mangaId", on).apply()
}

@Composable
fun MugiAllCharacters(
    mangaId: Long,
    aniListId: Int?,
    text: Color,
    muted: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var shown by remember(mangaId) { mutableStateOf(MugiAllCharactersData.shown(context, mangaId)) }
    var asking by remember { mutableStateOf(false) }
    var list by remember(aniListId) { mutableStateOf<List<MugiAllCharactersData.Character>?>(null) }
    var failed by remember(aniListId) { mutableStateOf(false) }
    LaunchedEffect(shown, aniListId) {
        if (shown && aniListId != null && aniListId > 0 && list == null) {
            val r = withContext(Dispatchers.IO) { runCatching { MugiAllCharactersData.load(aniListId) }.getOrNull() }
            if (r == null) failed = true else list = r
        }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!shown) {
            Text("All characters", color = text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (aniListId == null || aniListId <= 0) "This book isn't matched on AniList yet, so there's no character list to show."
                else "Hidden to protect you from spoilers. You can see the whole cast now, including people you haven't met yet.",
                color = muted, fontSize = 13.sp,
            )
            if (aniListId != null && aniListId > 0) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                        .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { asking = true },
                    contentAlignment = Alignment.Center,
                ) { Text("Show all characters", color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("All characters", color = text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("⚠ May include spoilers · from AniList", color = Color(0xFFFFB547), fontSize = 12.sp)
                }
                Text(
                    "Hide", color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) {
                        shown = false; MugiAllCharactersData.setShown(context, mangaId, false)
                    }.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
            val l = list
            when {
                failed -> Text("Couldn't reach AniList. Try again later.", color = muted, fontSize = 13.sp)
                l == null -> Text("Loading characters…", color = muted, fontSize = 13.sp)
                l.isEmpty() -> Text("AniList has no characters listed for this book.", color = muted, fontSize = 13.sp)
                else -> l.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x22FFFFFF))) {
                            if (c.image != null) coil3.compose.AsyncImage(
                                model = c.image, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val sub = listOfNotNull(c.role, c.native).joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Show all characters?") },
        text = { Text("This shows the book's full cast from AniList. It can include characters you haven't reached yet, which may spoil the story.") },
        confirmButton = {
            TextButton(onClick = { asking = false; shown = true; MugiAllCharactersData.setShown(context, mangaId, true) }) { Text("Show them") }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
    )
}
