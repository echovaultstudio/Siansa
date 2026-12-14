package app.siansa.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * A backup locked with the backup password (issue #1735; the owner, 14 Dec 2026: "the backup would be protected by a
 * password"), as it leaves the phone for Siansa Beats. Siansa Beats takes only this form and can't read it, which is
 * why such a backup can hold the passwords, tokens and API keys too.
 *
 * The form, the same as written down in Siansa Beats' `beats/backups.py`:
 *
 *     MAGIC    14 bytes: "SIANSA-BACKUP" and the form's number, 1
 *     salt     16 bytes
 *     rounds   4 bytes, big-endian: of PBKDF2-HMAC-SHA256, which makes the key from the password
 *     nonce    12 bytes
 *     backup   AES-256-GCM of the backup's JSON, gzipped; its 16-byte tag at the end
 *
 * The salt and the nonce are new for every backup. Nothing but the password opens it: a forgotten one can't be reset.
 */
object BackupLock {
    val MAGIC: ByteArray = "SIANSA-BACKUP".toByteArray(Charsets.US_ASCII) + byteArrayOf(1)

    /** PBKDF2-HMAC-SHA256's rounds for a new backup: about a second on a phone, once a day. */
    const val ROUNDS = 600_000

    /** The shortest backup password. */
    const val SHORTEST = 8

    private const val SALT = 16
    private const val NONCE = 12
    private const val TAG_BITS = 128
    private val HEAD = MAGIC.size + SALT + 4 + NONCE
    /** What a backup's rounds may say: fewer is no lock, and more would keep the phone busy for minutes. */
    private val ROUNDS_READ = 100_000..5_000_000
    /** The most a backup opens to, so a file made to swell can't fill the phone's memory. */
    private const val MOST_OPEN = 512L * 1024 * 1024

    fun isLocked(bytes: ByteArray): Boolean = bytes.size >= MAGIC.size && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    private fun key(password: CharArray, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** [text] locked with [password]. */
    fun lock(text: String, password: String, random: SecureRandom = SecureRandom(), rounds: Int = ROUNDS): ByteArray {
        require(password.length >= SHORTEST) { "A backup password has $SHORTEST characters or more" }
        val salt = ByteArray(SALT).also(random::nextBytes)
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val squeezed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) } }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password.toCharArray(), salt, rounds), GCMParameterSpec(TAG_BITS, nonce))
        return MAGIC + salt + ByteBuffer.allocate(4).putInt(rounds).array() + nonce + cipher.doFinal(squeezed)
    }

    /**
     * The backup's text, opened with [password]. Throws [BackupException], in words to show: it isn't a locked backup,
     * it's from a newer Siansa, or the password isn't this backup's (which is also what a damaged one says: the two
     * can't be told apart, and nothing of either is used).
     */
    fun unlock(bytes: ByteArray, password: String): String {
        if (bytes.size >= MAGIC.size && bytes.copyOfRange(0, MAGIC.size - 1).contentEquals(MAGIC.copyOfRange(0, MAGIC.size - 1)) && bytes[MAGIC.size - 1] != MAGIC.last()) {
            throw BackupException("This backup is from a newer Siansa. Update the app first.")
        }
        if (!isLocked(bytes) || bytes.size < HEAD + TAG_BITS / 8) throw BackupException("This isn't a backup locked with a backup password")
        val salt = bytes.copyOfRange(MAGIC.size, MAGIC.size + SALT)
        val rounds = ByteBuffer.wrap(bytes, MAGIC.size + SALT, 4).int
        if (rounds !in ROUNDS_READ) throw BackupException("This backup can't be read")
        val nonce = bytes.copyOfRange(HEAD - NONCE, HEAD)
        val squeezed = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password.toCharArray(), salt, rounds), GCMParameterSpec(TAG_BITS, nonce))
            cipher.doFinal(bytes, HEAD, bytes.size - HEAD)
        } catch (e: GeneralSecurityException) {
            throw BackupException(WRONG_PASSWORD)
        }
        return try {
            GZIPInputStream(ByteArrayInputStream(squeezed)).use { input ->
                val out = ByteArrayOutputStream()
                val piece = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(piece)
                    if (n < 0) break
                    total += n
                    if (total > MOST_OPEN) throw BackupException("This backup is too big to open")
                    out.write(piece, 0, n)
                }
                out.toString("UTF-8")
            }
        } catch (e: java.io.IOException) {
            throw BackupException("This backup can't be read")
        }
    }

    const val WRONG_PASSWORD = "That isn't this backup's password"
}
