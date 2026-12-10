package eu.kanade.tachiyomi.data.backup

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * MugiVerse: the sealed container for an encrypted Secret Library backup.
 *
 * AES-256-GCM (authenticated: any change to the file is detected), with the key derived from the
 * backup password by PBKDF2-HMAC-SHA256 (310,000 rounds, random 16-byte salt). The header (format,
 * version, rounds, salt, nonce) is authenticated too. The password is never stored anywhere; the
 * caller's char array is wiped after use. A forgotten password cannot be recovered.
 *
 * Layout: "MUGISEC1" | version (1 byte) | rounds (int) | salt (16) | nonce (12) | ciphertext+tag.
 */
object MugiSecretBox {
    private val MAGIC = "MUGISEC1".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    const val DEFAULT_ROUNDS = 310_000
    private const val MIN_ROUNDS = 100_000
    private const val MAX_ROUNDS = 5_000_000
    private const val SALT = 16
    private const val NONCE = 12
    private const val TAG_BITS = 128
    private const val HEADER = 8 + 1 + 4 + SALT + NONCE
    const val MIN_PASSWORD = 8

    class NotASecretBackup : Exception("This isn't a MugiVerse Secret Library backup.")
    class WrongPasswordOrDamaged : Exception("Wrong backup password, or the file is damaged.")

    fun isSecretBackup(head: ByteArray): Boolean = head.size >= MAGIC.size && head.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    private fun key(password: CharArray, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES").also { raw.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }

    fun seal(plain: ByteArray, password: CharArray, rounds: Int = DEFAULT_ROUNDS, random: SecureRandom = SecureRandom()): ByteArray {
        require(password.size >= MIN_PASSWORD) { "The backup password needs at least $MIN_PASSWORD characters." }
        require(rounds in MIN_ROUNDS..MAX_ROUNDS)
        val salt = ByteArray(SALT).also(random::nextBytes)
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).put(VERSION).putInt(rounds).put(salt).put(nonce).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        val body = cipher.doFinal(plain)
        return ByteArrayOutputStream(header.size + body.size).apply { write(header); write(body) }.toByteArray()
    }

    fun open(blob: ByteArray, password: CharArray): ByteArray {
        if (!isSecretBackup(blob)) throw NotASecretBackup()
        if (blob.size < HEADER + TAG_BITS / 8) throw WrongPasswordOrDamaged()
        val buf = ByteBuffer.wrap(blob)
        buf.position(MAGIC.size)
        val version = buf.get()
        if (version != VERSION) throw NotASecretBackup()
        val rounds = buf.int
        if (rounds !in MIN_ROUNDS..MAX_ROUNDS) throw WrongPasswordOrDamaged()
        val salt = ByteArray(SALT).also { buf.get(it) }
        val nonce = ByteArray(NONCE).also { buf.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(blob, 0, HEADER)
        return try {
            cipher.doFinal(blob, HEADER, blob.size - HEADER)
        } catch (_: AEADBadTagException) {
            throw WrongPasswordOrDamaged()
        }
    }
}
