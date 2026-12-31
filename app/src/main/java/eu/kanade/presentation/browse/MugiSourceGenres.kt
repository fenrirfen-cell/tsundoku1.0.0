package eu.kanade.presentation.browse

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList

/** The genres a source offers, read from its own filters (its genre group, or a genre dropdown). Changes go straight into [filters]. */
internal class MugiSourceGenres(filters: FilterList) {
    class Genre(val name: String, private val filter: Filter<*>, private val index: Int = -1) {
        val on: Boolean
            get() = when (filter) {
                is Filter.CheckBox -> filter.state
                is Filter.TriState -> filter.state == Filter.TriState.STATE_INCLUDE
                is Filter.Select<*> -> filter.state == index
                else -> false
            }
        val left: Boolean get() = filter is Filter.TriState && filter.state == Filter.TriState.STATE_EXCLUDE
        val many: Boolean get() = filter !is Filter.Select<*>
        val canLeaveOut: Boolean get() = filter is Filter.TriState

        fun tap() {
            when (filter) {
                is Filter.CheckBox -> filter.state = !filter.state
                is Filter.TriState -> filter.state =
                    if (filter.state == Filter.TriState.STATE_IGNORE) Filter.TriState.STATE_INCLUDE else Filter.TriState.STATE_IGNORE
                is Filter.Select<*> -> filter.state = if (on) 0 else index
                else -> {}
            }
        }

        fun leaveOut() {
            if (filter is Filter.TriState) {
                filter.state = if (left) Filter.TriState.STATE_IGNORE else Filter.TriState.STATE_EXCLUDE
            }
        }
    }

    /** The filter these came from, so the panel doesn't list it a second time. */
    val from: Filter<*>?
    val all: List<Genre>

    init {
        val groups = filters.filterIsInstance<Filter.Group<*>>()
            .map { g -> g to g.state.filterIsInstance<Filter<*>>().filter { it is Filter.CheckBox || it is Filter.TriState } }
            .filter { it.second.size >= 4 }
        val group = groups.firstOrNull { it.first.name.contains("genre", true) }
            ?: groups.firstOrNull { g -> listOf("tag", "categor", "theme").any { g.first.name.contains(it, true) } }
        val select = filters.filterIsInstance<Filter.Select<*>>().firstOrNull { it.name.contains("genre", true) }
        if (group != null) {
            from = group.first.takeIf { group.second.size == it.state.size }
            all = group.second.map { Genre(it.name, it) }
        } else if (select != null) {
            from = select
            all = select.values.mapIndexed { i, v -> Genre(v.toString(), select, i) }.drop(1)
        } else {
            from = null
            all = emptyList()
        }
    }

    /** A genre list with boxes takes several at once; a dropdown only one. */
    val several: Boolean get() = all.size > 1 && all[0].many

    /** What the Filter button says: the genre picked ("Action", "Action +2"), or null when none is. */
    val label: String?
        get() {
            val on = all.filter { it.on }
            return when (on.size) {
                0 -> null
                1 -> on[0].name
                else -> "${on[0].name} +${on.size - 1}"
            }
        }

    companion object {
        /** Everything switched on, to tell whether the panel changed anything. */
        fun choices(filters: List<*>): String = filters.joinToString("|") { f ->
            when (f) {
                is Filter.Group<*> -> "[" + choices(f.state) + "]"
                is Filter.Sort -> f.state?.let { "${it.index}${it.ascending}" }.orEmpty()
                is Filter<*> -> f.state.toString()
                else -> ""
            }
        }
    }
}
