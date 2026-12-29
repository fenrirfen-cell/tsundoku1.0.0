package eu.kanade.presentation.library.components

/** The rules behind [MugiSourceOrder], without the phone's storage, so they can be tested. */
object MugiSourceOrderRule {
    fun <T> all(items: List<T>, order: List<Long>, pinned: (T) -> Boolean, id: (T) -> Long): List<T> {
        val at = order.withIndex().associate { it.value to it.index }
        val (moved, never) = items.partition { id(it) in at }
        val (front, end) = never.partition(pinned)
        return front + moved.sortedBy { at.getValue(id(it)) } + end
    }

    fun pinnedFirst(order: List<Long>, pinned: Set<Long>): List<Long> = order.filter { it in pinned } + order.filterNot { it in pinned }
}
