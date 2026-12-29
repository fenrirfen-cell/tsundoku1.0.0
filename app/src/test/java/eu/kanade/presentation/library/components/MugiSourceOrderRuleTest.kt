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
}
