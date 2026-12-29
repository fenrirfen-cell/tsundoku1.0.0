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

    /** What a check asks first: the open one, pinned, then your order; broken ones last. */
    fun checkFirst(ids: List<Long>, open: Long?, pinned: Set<Long>, order: List<Long>, broken: Set<Long>): List<Long> {
        val at = order.withIndex().associate { it.value to it.index }
        return ids.withIndex().sortedWith(
            compareBy({ it.value != open }, { it.value in broken }, { it.value !in pinned }, { at[it.value] ?: Int.MAX_VALUE }, { it.index }),
        ).map { it.value }
    }

    /** As shown: broken ones at the end, in their own order. Your order itself never changes. The [open] one stays put. */
    fun <T> brokenLast(items: List<T>, open: Long?, broken: Set<Long>, id: (T) -> Long): Pair<List<T>, List<T>> =
        items.partition { id(it) == open || id(it) !in broken }
}
