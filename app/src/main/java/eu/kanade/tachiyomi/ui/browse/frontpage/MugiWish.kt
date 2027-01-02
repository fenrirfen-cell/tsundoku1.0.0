package eu.kanade.tachiyomi.ui.browse.frontpage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.ui.browse.frontpage.MugiRowPlan.Kind
import uy.kohesive.injekt.api.get

/** In which order the books of a genre come (owner, Jan 2: a genre only ever showed old, finished books). */
internal enum class MugiOrder(val title: String, val kind: Kind) {
    UPDATED("Updated", Kind.LATEST), NEW("New", Kind.NEW), POPULAR("Popular", Kind.POPULAR), FINISHED("Finished", Kind.FINISHED)
}

/** What a list is asked for: genres it must have, genres it must not have, and the order. Plain words, tested. */
internal data class MugiWish(val with: List<String> = emptyList(), val without: List<String> = emptyList(), val order: MugiOrder? = null) {
    val empty: Boolean get() = with.isEmpty() && without.isEmpty()

    /** One word that fits where a row's genre goes. */
    val text: String get() = with.joinToString(MugiShelfFill.AND) + (if (without.isEmpty()) "" else NOT + without.joinToString(MugiShelfFill.AND)) + (order?.let { BY + it.name }.orEmpty())

    /** With, then without, then off; three genres at most, or hardly any book is left. */
    fun tap(tag: String): MugiWish = when {
        with.any { it.equals(tag, true) } -> copy(with = with.filterNot { it.equals(tag, true) }, without = without + tag)
        without.any { it.equals(tag, true) } -> copy(without = without.filterNot { it.equals(tag, true) })
        else -> copy(with = (with + tag).takeLast(3))
    }

    /** What a button says: "Fantasy", "Fantasy +1", "No Harem". */
    val label: String? get() = when {
        with.size == 1 -> with[0]
        with.size > 1 -> "${with[0]} +${with.size - 1}"
        without.isNotEmpty() -> "No ${without[0]}"
        else -> null
    }

    /** Whether a book with these [tags] may stay. A book nobody knows the tags of isn't left out for what it may have. */
    fun allows(tags: List<String>): Boolean {
        val has = tags.map { it.trim().lowercase() }
        return with.all { it.lowercase() in has } && without.none { it.lowercase() in has }
    }

    companion object {
        private const val NOT = "\u0001"
        private const val BY = "\u0002"
        fun read(text: String?): MugiWish {
            val order = text.orEmpty().substringAfter(BY, "").let { n -> MugiOrder.entries.firstOrNull { it.name == n } }
            val rest = text.orEmpty().substringBefore(BY)
            fun list(s: String) = s.split(MugiShelfFill.AND).filter { it.isNotBlank() }
            return MugiWish(list(rest.substringBefore(NOT)), list(rest.substringAfter(NOT, "")), order)
        }
    }
}

/** A plugin's own sort filter, whatever it calls it. */
internal object MugiSorts {
    private fun re(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private val Names = re("sort|order|rank")
    private val Words = mapOf(
        MugiOrder.UPDATED to listOf(re("(latest|last|recent|new)\\w* *(updat|chap|releas|upload)"), re("updat"), re("^(latest|recent)"), re("modif")),
        MugiOrder.NEW to listOf(re("(recent|new|latest|date|time)\\w* *(add|creat|publish|series|manga|novel|title|book|stor)|creat\\w* (at|date|time)"), re("^new(est)?\\b"), re("added|creat|publish")),
        MugiOrder.POPULAR to listOf(re("popular"), re("most *(view|read|follow|bookmark)|total views"), re("view|trend|follow|bookmark|hot")),
    )

    /** Pure (tested): which of these words means [order]; -1 = none. */
    fun pick(values: List<String>, order: MugiOrder): Int {
        val mine = Words[order] ?: return -1
        val taken = if (order == MugiOrder.NEW) pick(values, MugiOrder.UPDATED) else -1
        mine.forEach { w -> values.forEachIndexed { i, v -> if (i != taken && w.containsMatchIn(v.trim())) return i } }
        return -1
    }

    /** False: this plugin can't do it. */
    fun set(filters: FilterList, order: MugiOrder): Boolean {
        val all = filters.flatMap { f -> if (f is Filter.Group<*>) f.state.filterIsInstance<Filter<*>>() else listOf(f) }
        all.filterIsInstance<Filter.Sort>().forEach { s ->
            val at = pick(s.values.toList(), order)
            if (at >= 0) { s.state = Filter.Sort.Selection(at, false); return true }
        }
        all.filterIsInstance<Filter.Select<*>>().filter { Names.containsMatchIn(it.name) }.forEach { s ->
            val at = pick(s.values.map { it.toString() }, order)
            if (at >= 0) { s.state = at; return true }
        }
        return false
    }
}

/** The genres in the island, for the plugin's page that is open (owner's own idea, Jan 2). */
internal object MugiBump {
    class Page(val source: Long, val genres: List<String>)

    /** Null: no plugin's page with genres is open, and the island has its normal shape. */
    var page by mutableStateOf<Page?>(null)
    var open by mutableStateOf(false)

    /** You scrolled down: it's out of the way until you go up a little. */
    var away by mutableStateOf(false)
    var all by mutableStateOf(false)

    private val picks = mutableStateMapOf<Long, MugiWish>()
    fun wish(source: Long): MugiWish = picks[source] ?: MugiWish()
    fun set(source: Long, wish: MugiWish) { picks[source] = wish }

    /** [dy]: how the finger or the page moved; less than 0 is down the page. */
    fun moved(dy: Float) {
        if (dy < -2f) { away = true; open = false } else if (dy > 2f) away = false
    }
}

/** The order Home's Genres row is in; stays how you left it. */
internal object MugiGenreOrder {
    private fun prefs() = runCatching {
        uy.kohesive.injekt.Injekt.get<android.app.Application>().getSharedPreferences("mugi_read_bar", android.content.Context.MODE_PRIVATE)
    }.getOrNull()
    var now by mutableStateOf(MugiOrder.entries.firstOrNull { it.name == prefs()?.getString("genre_order", null) } ?: MugiOrder.UPDATED)
        private set

    fun use(o: MugiOrder) {
        now = o
        prefs()?.edit()?.putString("genre_order", o.name)?.apply()
    }
}
