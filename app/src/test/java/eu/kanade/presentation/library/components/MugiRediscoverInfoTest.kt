package eu.kanade.presentation.library.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MugiRediscoverInfoTest {
    @Test
    fun oneLinePerFact() {
        assertEquals(
            listOf("12 unread", "New since you stopped 3 weeks ago"),
            MugiRediscoverInfo.detailLines("12 unread · new since you stopped 3 weeks ago"),
        )
        assertEquals(listOf("Added 2 months ago"), MugiRediscoverInfo.detailLines("Added 2 months ago"))
    }
}
