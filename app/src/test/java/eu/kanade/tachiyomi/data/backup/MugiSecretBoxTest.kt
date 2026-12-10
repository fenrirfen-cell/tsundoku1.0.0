package eu.kanade.tachiyomi.data.backup

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Fictional content only. Uses the minimum rounds to keep the test fast. */
class MugiSecretBoxTest {
    private val plain = "The Lantern Keeper, chapter 12, page 4: \"the harbor of glass\"".toByteArray()
    private val rounds = 100_000

    @Test
    fun sealsAndOpensWithTheRightPassword() {
        val sealed = MugiSecretBox.seal(plain, "correct horse".toCharArray(), rounds)
        assertTrue(MugiSecretBox.isSecretBackup(sealed))
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("Lantern")) // nothing readable
        assertArrayEquals(plain, MugiSecretBox.open(sealed, "correct horse".toCharArray()))
    }

    @Test
    fun wrongPasswordIsRefused() {
        val sealed = MugiSecretBox.seal(plain, "correct horse".toCharArray(), rounds)
        assertThrows(MugiSecretBox.WrongPasswordOrDamaged::class.java) { MugiSecretBox.open(sealed, "correct hors".toCharArray()) }
    }

    @Test
    fun anyChangedByteIsDetected() {
        val sealed = MugiSecretBox.seal(plain, "correct horse".toCharArray(), rounds)
        for (i in listOf(10, 20, 40, sealed.size / 2, sealed.size - 1)) {
            val bad = sealed.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertThrows(Exception::class.java) { MugiSecretBox.open(bad, "correct horse".toCharArray()) }
        }
    }

    @Test
    fun truncatedFileIsRefused() {
        val sealed = MugiSecretBox.seal(plain, "correct horse".toCharArray(), rounds)
        assertThrows(MugiSecretBox.WrongPasswordOrDamaged::class.java) {
            MugiSecretBox.open(sealed.copyOf(sealed.size - 20), "correct horse".toCharArray())
        }
    }

    @Test
    fun anOrdinaryBackupIsNotMistakenForOne() {
        val gzip = byteArrayOf(0x1f, 0x8b.toByte(), 8, 0, 0, 0, 0, 0, 0, 0)
        assertFalse(MugiSecretBox.isSecretBackup(gzip))
        assertThrows(MugiSecretBox.NotASecretBackup::class.java) { MugiSecretBox.open(gzip, "whatever1".toCharArray()) }
    }

    @Test
    fun shortPasswordsAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { MugiSecretBox.seal(plain, "short".toCharArray(), rounds) }
    }

    @Test
    fun sameInputSealsDifferentlyEachTime() {
        val a = MugiSecretBox.seal(plain, "correct horse".toCharArray(), rounds)
        val b = MugiSecretBox.seal(plain, "correct horse".toCharArray(), rounds)
        assertFalse(a.contentEquals(b))
    }
}
