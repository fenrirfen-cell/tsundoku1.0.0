package eu.kanade.tachiyomi.animeext

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** MugiVerse plugin updates: automatic Aniyomi updates only go ahead with the same signer. */
class AniyomiSameSignerTest {
    @Test
    fun manualUpdateAcceptsAnySigner() = assertTrue(AniyomiSigner.same(null, "abc"))

    @Test
    fun automaticUpdateNeedsTheSameSigner() {
        assertTrue(AniyomiSigner.same("abc", "abc"))
        assertFalse(AniyomiSigner.same("abc", "def"))
    }
}
