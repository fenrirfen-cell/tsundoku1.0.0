package eu.kanade.presentation.more.atlas2

import android.content.Context
import eu.kanade.tachiyomi.EmbeddedHost
import eu.kanade.tachiyomi.mugi.MugiProfileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Works you follow from Reading Atlas (announced adaptations, sequels). One following system: inside MugiVerse every
 * follow lives in Cinema's Release Radar (Calendar), which also drives the existing release alerts
 * ([EmbeddedHost.followWork]). The local per-profile file is only used when the Library runs without Cinema, and is
 * moved into Release Radar (losslessly, then removed) the first time Cinema is there. Never sent anywhere.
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
        val isMovie: Boolean = false,
        val malId: Int? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val _refs = MutableStateFlow<Set<String>>(emptySet())
    /** Followed refs (for the buttons). */
    val refs: StateFlow<Set<String>> = _refs.asStateFlow()
    private var loadedFor: String? = null

    private fun profile(context: Context) = runCatching { MugiProfileStore.activeId(context) }.getOrDefault(MugiProfileStore.OWNER_ID)
    private fun file(context: Context) = File(context.filesDir, "mugi_atlas_follows/${profile(context)}.json").apply { parentFile?.mkdirs() }

    private fun readLocal(context: Context): List<Follow> =
        runCatching { json.decodeFromString(ListSerializer(Follow.serializer()), file(context).readText()) }.getOrDefault(emptyList())

    private fun writeLocal(context: Context, list: List<Follow>) {
        runCatching { if (list.isEmpty()) file(context).delete() else file(context).writeText(json.encodeToString(ListSerializer(Follow.serializer()), list)) }
    }

    /** Pure (tested): the fields handed to Release Radar. */
    fun fields(f: Follow): Map<String, String> = buildMap {
        put("ref", f.ref); put("title", f.title)
        f.cover?.let { put("cover", it) }; f.kind?.let { put("kind", it) }; f.status?.let { put("status", it) }
        f.dateText?.let { put("dateText", it) }; put("isAnime", f.isAnime.toString()); put("isMovie", f.isMovie.toString())
        f.malId?.let { put("malId", it.toString()) }
    }

    /** Loads this profile's follows; inside MugiVerse first moves any Library-only follows into Release Radar. */
    @Synchronized
    fun load(context: Context): Set<String> {
        val p = profile(context)
        val host = EmbeddedHost.followWork
        if (host != null) {
            val local = readLocal(context)
            if (local.isNotEmpty()) {
                val already = EmbeddedHost.followedWorks?.invoke().orEmpty()
                local.filter { it.ref !in already }.forEach { host(fields(it), true) }
                writeLocal(context, emptyList())
            }
            _refs.value = EmbeddedHost.followedWorks?.invoke().orEmpty()
        } else if (loadedFor != p) {
            _refs.value = readLocal(context).map { it.ref }.toSet()
        }
        loadedFor = p
        return _refs.value
    }

    @Synchronized
    fun toggle(context: Context, f: Follow): Boolean {
        val on = f.ref !in load(context)
        val host = EmbeddedHost.followWork
        if (host != null) {
            host(fields(f.copy(followedAt = System.currentTimeMillis())), on)
            _refs.value = EmbeddedHost.followedWorks?.invoke().orEmpty()
        } else {
            val now = readLocal(context)
            val next = if (on) now + f.copy(followedAt = System.currentTimeMillis()) else now.filter { it.ref != f.ref }
            writeLocal(context, next)
            _refs.value = next.map { it.ref }.toSet()
        }
        return on
    }
}
