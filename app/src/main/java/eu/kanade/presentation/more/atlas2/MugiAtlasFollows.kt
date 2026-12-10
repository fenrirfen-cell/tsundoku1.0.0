package eu.kanade.presentation.more.atlas2

import android.content.Context
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Works you follow from Reading Atlas (announced adaptations, sequels): per profile, on this phone only, never sent
 * anywhere. Only what the catalog states is kept (title, stated date, status). Phase B moves these into Calendar /
 * Release Radar (one scheduling system); nothing here schedules anything.
 */
object MugiAtlasFollows {

    @Serializable
    data class Follow(
        /** "al:123", "mal:…" — the work's catalog identity. */
        val ref: String,
        val title: String,
        val cover: String? = null,
        val kind: String? = null,
        val status: String? = null,
        /** As stated: "2027", "Mar 2027", "2027-03-14". */
        val dateText: String? = null,
        val isAnime: Boolean = false,
        val followedAt: Long = 0,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val _all = MutableStateFlow<List<Follow>>(emptyList())
    val all: StateFlow<List<Follow>> = _all.asStateFlow()
    private var loadedFor: String? = null

    private fun profile(context: Context) = runCatching { MugiProfileStore.activeId(context) }.getOrDefault(MugiProfileStore.OWNER_ID)
    private fun file(context: Context) = File(context.filesDir, "mugi_atlas_follows/${profile(context)}.json").apply { parentFile?.mkdirs() }

    @Synchronized
    fun load(context: Context): List<Follow> {
        val p = profile(context)
        if (loadedFor != p) {
            _all.value = runCatching { json.decodeFromString(ListSerializer(Follow.serializer()), file(context).readText()) }.getOrDefault(emptyList())
            loadedFor = p
        }
        return _all.value
    }

    fun isFollowed(context: Context, ref: String): Boolean = load(context).any { it.ref == ref }

    @Synchronized
    fun toggle(context: Context, f: Follow): Boolean {
        val now = load(context)
        val on = now.none { it.ref == f.ref }
        val next = if (on) now + f.copy(followedAt = System.currentTimeMillis()) else now.filter { it.ref != f.ref }
        runCatching { file(context).writeText(json.encodeToString(ListSerializer(Follow.serializer()), next)) }
        _all.value = next
        return on
    }
}
