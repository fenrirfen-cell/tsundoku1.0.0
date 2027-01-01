package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.mutableStateOf
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Look
import org.json.JSONArray
import org.json.JSONObject
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** How you set up a page's rows: their order, how each looks, and the ones you turned off. Each page keeps its own (owner, Dec 30). */
internal object MugiRowSetup {
    data class Setup(val order: List<String> = emptyList(), val off: Set<String> = emptySet(), val looks: Map<String, Look> = emptyMap(), val styles: Map<String, MugiStyle> = emptyMap())

    private fun prefs() = runCatching {
        Injekt.get<android.app.Application>().getSharedPreferences(eu.kanade.tachiyomi.mugi.MugiProfileData.scopedName("mugi_page_rows"), android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    private val all = mutableStateOf(runCatching { prefs()?.all.orEmpty().mapNotNull { (k, v) -> (v as? String)?.let { k to read(it) } }.toMap() }.getOrDefault(emptyMap()))

    /** The extra rows of plugins are turned on and off for all plugins together. */
    private const val SHARED = "s-all"
    private fun plugin(page: String) = page.startsWith("s") && page.drop(1).toLongOrNull() != null
    fun sharedOff(): Set<String> = all.value[SHARED]?.off ?: MugiPluginExtras.off

    fun of(page: String): Setup = (all.value[page] ?: Setup()).let { if (plugin(page)) it.copy(off = it.off - MugiPluginExtras.names + sharedOff()) else it }

    fun set(page: String, setup: Setup) {
        all.value = all.value + (page to setup)
        prefs()?.edit()?.putString(page, write(setup))?.apply()
    }

    /** The first time only: what you had before this. */
    fun seed(page: String, setup: Setup) { if (page !in all.value) set(page, setup) }

    fun look(page: String, id: String, look: Look) = of(page).let { set(page, it.copy(looks = it.looks + (id to look))) }

    /** Only this row its own shape; null = like the others again. */
    fun style(page: String, id: String, style: MugiStyle?) = of(page).let { set(page, it.copy(styles = if (style == null) it.styles - id else it.styles + (id to style))) }
    fun show(page: String, id: String, on: Boolean) = if (plugin(page) && id in MugiPluginExtras.names) {
        if (on) MugiPluginExtras.again()
        set(SHARED, Setup(off = if (on) sharedOff() - id else sharedOff() + id))
    } else of(page).let { set(page, it.copy(off = if (on) it.off - id else it.off + id)) }

    /** One step up or down among the rows that are [shown] now. */
    fun move(page: String, all: List<String>, shown: List<String>, id: String, by: Int) {
        val other = shown.getOrNull(shown.indexOf(id) + by) ?: return
        val order = all.toMutableList()
        val a = order.indexOf(id)
        val b = order.indexOf(other)
        if (a < 0 || b < 0) return
        order.removeAt(a)
        order.add(b, id)
        set(page, of(page).copy(order = order))
    }

    /** Pure (tested): in your order; a row you haven't placed stays behind the one it follows on the site. */
    fun <T : Any> arranged(rows: List<T>, order: List<String>, id: (T) -> String): List<T> {
        if (order.isEmpty()) return rows
        val byId = rows.associateBy(id)
        val out = order.mapNotNull { byId[it] }.toMutableList()
        rows.forEachIndexed { i, r ->
            if (id(r) in order) return@forEachIndexed
            val before = (i - 1 downTo 0).firstNotNullOfOrNull { n -> out.indexOfFirst { id(it) == id(rows[n]) }.takeIf { it >= 0 } }
            out.add(if (before == null) 0 else before + 1, r)
        }
        return out
    }

    fun write(s: Setup): String = JSONObject().put("o", JSONArray(s.order)).put("x", JSONArray(s.off.toList())).put("l", JSONObject(s.looks.mapValues { it.value.name })).put("s", JSONObject(s.styles.mapValues { it.value.name })).toString()

    fun read(text: String): Setup = runCatching {
        val o = JSONObject(text)
        fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val l = o.optJSONObject("l")
        Setup(list("o"), list("x").toSet(), l?.keys()?.asSequence()?.mapNotNull { k -> Look.entries.firstOrNull { it.name == l.getString(k) }?.let { k to it } }?.toMap().orEmpty(),
            o.optJSONObject("s")?.let { st -> st.keys().asSequence().mapNotNull { k -> MugiStyle.entries.firstOrNull { it.name == st.getString(k) }?.let { k to it } }.toMap() }.orEmpty())
    }.getOrDefault(Setup())
}
