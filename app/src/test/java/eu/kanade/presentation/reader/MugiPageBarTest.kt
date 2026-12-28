package eu.kanade.presentation.reader.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiPageBarTest {
    @Test
    fun everyPageCanBeReached() {
        for (total in listOf(1, 2, 57, 300)) {
            assertEquals((1..total).toList(), (0..total * 10).map { pageAt(it / (total * 10f), total) }.distinct())
        }
        assertEquals(1, pageAt(-3f, 57))
        assertEquals(57, pageAt(9f, 57))
        assertEquals(1, pageAt(0.5f, 0))
    }

    @Test
    fun bigPagesLoadSmall() {
        assertEquals(1, shrink(200, 200))
        assertEquals(4, shrink(1000, 200))
        assertEquals(1, shrink(-1, 200))
    }
}
