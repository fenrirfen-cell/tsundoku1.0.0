package eu.kanade.tachiyomi.vault

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibrarySort

class MugiSecretSortTest {
    private val regular = LibrarySort(LibrarySort.Type.Alphabetical, LibrarySort.Direction.Ascending)
    private val secret = LibrarySort(LibrarySort.Type.LastRead, LibrarySort.Direction.Descending)

    @Test fun `regular view always uses the regular sort`() {
        assertEquals(regular, MugiSecretSort.effectiveSort(regular, secret = false, stored = secret.serialize()))
    }

    @Test fun `secret view uses its own sort once set`() {
        assertEquals(secret, MugiSecretSort.effectiveSort(regular, secret = true, stored = secret.serialize()))
    }

    @Test fun `secret view starts from the regular sort until changed`() {
        assertEquals(regular, MugiSecretSort.effectiveSort(regular, secret = true, stored = null))
        assertEquals(regular, MugiSecretSort.effectiveSort(regular, secret = true, stored = ""))
    }
}
