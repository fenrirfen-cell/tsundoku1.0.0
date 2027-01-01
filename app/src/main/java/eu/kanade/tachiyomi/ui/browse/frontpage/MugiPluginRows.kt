package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateOf
import eu.kanade.tachiyomi.ui.browse.MugiMyRows
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Rows you put on plugins' pages yourself with the + at the end (owner, Jan 1). A list of a tracker is there on every plugin; a
 * genre or the finished books only on the plugin you added it to.
 */
internal object MugiPluginRows {
    private const val MARK = " ·+"

    /** What a row is called on the page: [name] also tells two rows with the same words apart. */
    fun shown(name: String): String = name.substringBefore(MARK).removeSuffix(", everywhere")

    fun added(name: String): Boolean = MARK in name
    private fun name(r: MugiMyRows.Row) = r.name + MARK + r.id

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_plugin_rows"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    /** By plugin; 0 = on all of them. */
    private val all = mutableStateOf(runCatching { prefs()?.all.orEmpty().mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to MugiMyRows.read(v as? String) } }.toMap() }.getOrDefault(emptyMap()))

    private fun set(place: Long, rows: List<MugiMyRows.Row>) {
        all.value = all.value + (place to rows)
        prefs()?.edit()?.putString("$place", MugiMyRows.write(rows))?.apply()
    }

    fun of(source: Long, novel: Boolean): List<MugiMyRows.Row> = (all.value[source].orEmpty() + all.value[0L].orEmpty()).filter { it.novels == novel }

    /** @return its name on the page; null when it's there already. */
    fun add(source: Long, kind: Kind, genre: String?, tracker: MugiTracker?, novel: Boolean): String? {
        val from = tracker?.id ?: if (kind == Kind.AL_TOP) MugiAniList.ID else source
        if (of(source, novel).any { it.from == from && it.kind == kind && it.genre == genre }) return null
        val row = MugiMyRows.Row(System.currentTimeMillis(), kind, genre, from, Look.COVERS, novel)
        val place = if (from == source) source else 0L
        set(place, all.value[place].orEmpty() + row)
        return name(row)
    }

    fun remove(name: String) {
        val id = name.substringAfter(MARK).toLongOrNull() ?: return
        all.value.forEach { (place, rows) -> if (rows.any { it.id == id }) set(place, rows.filter { it.id != id }) }
    }

    /** Where it's from, small under its name; nothing for the plugin's own books. */
    fun line(name: String): String? {
        val id = name.substringAfter(MARK, "").toLongOrNull() ?: return null
        val from = all.value.values.flatten().firstOrNull { it.id == id }?.from
        return if (from == MugiAniList.ID) "AniList" else MugiTracker.of(from)?.title
    }

    fun shelves(source: Long, novel: Boolean): List<MugiShelf> = of(source, novel).map { r ->
        MugiMyRows.shelf(r).copy(name = name(r), more = true, ids = listOfNotNull(r.from), genre = if (r.from == MugiAniList.ID) (if (novel) "n" else "m") else r.ask)
    }

    suspend fun load(source: Long, novel: Boolean) = of(source, novel).forEach { r ->
        try {
            MugiMyRows.load(r, listOf(source), again = false)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // the next visit asks again
        }
    }
}
