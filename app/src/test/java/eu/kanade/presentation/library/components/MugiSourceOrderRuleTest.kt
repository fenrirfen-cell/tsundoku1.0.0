package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiSourceOrderRuleTest {
    private fun all(order: List<Long>, pinned: Set<Long>, vararg ids: Long) = MugiSourceOrderRule.all(ids.toList(), order, { it in pinned }) { it }

    @Test
    fun `your order wins from pins`() = assertEquals(listOf(3L, 1L, 2L), all(listOf(3, 1, 2), setOf(2), 1, 2, 3))

    @Test
    fun `never moved - pinned to the front, new to the end`() {
        assertEquals(listOf(4L, 3L, 1L, 2L), all(listOf(3, 1), setOf(4), 1, 2, 3, 4))
        assertEquals(listOf(2L, 1L, 3L), all(emptyList(), setOf(2), 1, 2, 3))
    }

    @Test
    fun `the order from before beta 80 keeps pinned ones first`() = assertEquals(listOf(2L, 9L, 1L, 3L), MugiSourceOrderRule.pinnedFirst(listOf(1, 2, 3, 9), setOf(2, 9)))

    @Test
    fun `a check starts with the open one, then pinned, then your order, broken ones last`() =
        assertEquals(listOf(5L, 3L, 1L, 2L, 4L), MugiSourceOrderRule.checkFirst(listOf(1, 2, 3, 4, 5), open = 5, pinned = setOf(3, 4), order = listOf(4, 1, 2), broken = setOf(4)))

    @Test
    fun `broken ones wait at the end, but never the open one`() {
        assertEquals(listOf(1L, 3L) to listOf(2L), MugiSourceOrderRule.brokenLast(listOf(1L, 2L, 3L), null, setOf(2)) { it })
        assertEquals(listOf(1L, 2L, 3L) to emptyList<Long>(), MugiSourceOrderRule.brokenLast(listOf(1L, 2L, 3L), 2, setOf(2)) { it })
    }
}
