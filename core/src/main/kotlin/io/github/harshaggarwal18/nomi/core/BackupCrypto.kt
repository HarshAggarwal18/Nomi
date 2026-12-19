package io.github.harshaggarwal18.nomi.core

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locks a backup with a password, so the file in Google Drive (or wherever it is kept) can't be
 * read without it.
 *
 * - The password becomes a 256-bit key with PBKDF2-HMAC-SHA256 and a random salt, many
 *   thousands of rounds, so guessing passwords is slow.
 * - The backup is sealed with AES-256-GCM, which also detects any change to the file.
 * - What's stored: the salt, the number of rounds, a fresh random IV and the sealed bytes.
 *   Never the password or the key.
 *
 * If the password is forgotten, the backup cannot be opened, by Nomi or anyone else.
 */
object BackupCrypto {
    const val ROUNDS = 210_000
    const val MIN_PASSWORD = 8
    private const val SCHEME = "aes-256-gcm/pbkdf2-sha256"

    /** A key made from a password, with what's needed to make it again. */
    class Key(val bytes: ByteArray, val salt: ByteArray, val rounds: Int) {
        val saltText: String get() = b64(salt)
    }

    /** The backup is locked and this key (or password) doesn't open it. */
    class WrongPassword : Exception("That password doesn't open this backup")

    fun newKey(password: String, rounds: Int = ROUNDS): Key {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        return Key(derive(password, salt, rounds), salt, rounds)
    }

    fun derive(password: String, salt: ByteArray, rounds: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, rounds, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Whether [text] is a locked backup (rather than an older, plain one). */
    fun isSealed(text: String): Boolean = runCatching { JSONObject(text).optString("sealed") == SCHEME }.getOrDefault(false)

    /** The salt and rounds of a locked backup, to make its key from a password. */
    fun saltOf(text: String): Pair<ByteArray, Int> {
        val o = JSONObject(text)
        return unb64(o.getString("salt")) to o.getInt("rounds")
    }

    fun seal(plain: String, key: Key): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.bytes, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD)
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject().apply {
            put("app", "Nomi")
            put("sealed", SCHEME)
            put("rounds", key.rounds)
            put("salt", b64(key.salt))
            put("iv", b64(iv))
            put("data", b64(data))
        }.toString()
    }

    /** Opens a locked backup with [key] made for its salt. Throws [WrongPassword] if it doesn't fit. */
    fun open(sealed: String, key: ByteArray): String {
        val o = JSONObject(sealed)
        require(o.optString("sealed") == SCHEME) { "Not a locked Nomi backup" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, unb64(o.getString("iv"))))
        cipher.updateAAD(AAD)
        return try {
            String(cipher.doFinal(unb64(o.getString("data"))), Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            throw WrongPassword()
        }
    }

    /** Opens a locked backup with its password. */
    fun open(sealed: String, password: String): String {
        val (salt, rounds) = saltOf(sealed)
        return open(sealed, derive(password, salt, rounds))
    }

    private val AAD = "Nomi backup".toByteArray()
    private val random = SecureRandom()
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = Base64.getDecoder().decode(s)
}
