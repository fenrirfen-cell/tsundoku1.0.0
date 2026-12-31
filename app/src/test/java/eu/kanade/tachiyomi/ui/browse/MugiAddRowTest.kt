package eu.kanade.tachiyomi.ui.browse

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiAddRowTest {
    @Test
    fun `each kind gets a cover of its own and none twice`() {
        val own = listOf(listOf(1, 2), listOf(1, 3), emptyList(), listOf(1))
        assertEquals(listOf(1, 3, 9, 8), mugiOnePer(own, listOf(1, 3, 9, 9, 8)) { it })
        assertEquals(listOf(1, 3, null, null), mugiOnePer(own, listOf(1, 3)) { it })
    }
}
