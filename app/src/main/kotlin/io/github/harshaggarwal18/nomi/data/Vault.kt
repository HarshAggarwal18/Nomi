package io.github.harshaggarwal18.nomi.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import io.github.harshaggarwal18.nomi.core.BackupCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Nomi's keys, kept so that nothing readable is left lying around.
 *
 * - One AES key lives in Android's Keystore (in the phone's secure hardware where it has one).
 *   It never leaves it; it only wraps Nomi's other keys.
 * - The database key: 32 random bytes, wrapped by that key, in a file Android never backs up.
 * - Backup keys, made from your backup password, wrapped the same way. The first one locks
 *   new backups; others open older backups you've unlocked on this phone.
 *
 * Uninstalling deletes the Keystore key, so a copy of these files elsewhere is useless.
 */
class Vault(private val context: Context) {
    private val dir = File(context.noBackupFilesDir, "vault").apply { mkdirs() }

    /** False only where the Keystore can't be used (the test machine). Keys are then kept unwrapped. */
    val hardwareKey: Boolean by lazy { runCatching { masterKey(); true }.getOrElse { Log.w(TAG, "No Keystore", it); false } }

    // ---------- the database ----------

    /** The database key, made on first use. */
    fun databaseKey(): ByteArray = readSecret("database.key") ?: ByteArray(32).also {
        SecureRandom().nextBytes(it)
        writeSecret("database.key", it)
    }

    /** True if a database key existed and could not be unwrapped (Keystore was reset). */
    fun databaseKeyLost(): Boolean = File(dir, "database.key").exists() && runCatching { readSecret("database.key") }.getOrNull() == null

    fun forgetDatabaseKey() {
        File(dir, "database.key").delete()
    }

    // ---------- files, like voice recordings ----------

    /** A software AES key for files (fast for big files), itself wrapped by the Keystore key. */
    private fun fileKey(): ByteArray = readSecret("files.key") ?: ByteArray(32).also {
        SecureRandom().nextBytes(it)
        writeSecret("files.key", it)
    }

    /** [plain] encrypted with AES-256-GCM: 12-byte IV, then the sealed bytes. */
    fun sealBytes(plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(fileKey(), "AES"), GCMParameterSpec(128, iv))
        return iv + c.doFinal(plain)
    }

    fun openBytes(sealed: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(fileKey(), "AES"), GCMParameterSpec(128, sealed, 0, 12))
        return c.doFinal(sealed, 12, sealed.size - 12)
    }

    // ---------- the Gemini key ----------

    /** The person's own Gemini API key, kept sealed. Null if none is set. */
    var geminiKey: String?
        get() = File(dir, "gemini.key").takeIf { it.exists() }?.let { f -> runCatching { readSecret("gemini.key")?.toString(Charsets.UTF_8) }.getOrNull() }
        set(value) {
            if (value.isNullOrBlank()) File(dir, "gemini.key").delete() else writeSecret("gemini.key", value.trim().toByteArray(Charsets.UTF_8))
        }

    // ---------- small strings, like the unsent draft ----------

    fun seal(text: String): String {
        val bytes = wrap(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun open(sealed: String): String? = runCatching {
        String(unwrap(Base64.decode(sealed, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()

    // ---------- backup password ----------

    /** Whether a backup password is set, so backups can be locked. */
    val hasBackupKey: Boolean get() = backupKeys().isNotEmpty()

    /** The key that locks new backups, or null until a password is set. */
    fun backupKey(): BackupCrypto.Key? = backupKeys().firstOrNull()

    /** A key this phone knows for a backup locked with [salt]. */
    fun backupKeyFor(salt: ByteArray): ByteArray? = backupKeys().firstOrNull { it.salt.contentEquals(salt) }?.bytes

    /** Sets (or changes) the password that locks new backups. */
    fun setBackupPassword(password: String) {
        require(password.length >= BackupCrypto.MIN_PASSWORD) { "Use at least ${BackupCrypto.MIN_PASSWORD} characters" }
        saveBackupKeys(listOf(BackupCrypto.newKey(password)) + backupKeys())
    }

    /**
     * Tries [password] on a locked backup. If it opens, its key is remembered (and locks new
     * backups too, if no password was set yet). Returns false for the wrong password.
     */
    fun unlockBackup(sealed: String, password: String): Boolean {
        val (salt, rounds) = BackupCrypto.saltOf(sealed)
        val bytes = BackupCrypto.derive(password, salt, rounds)
        return try {
            BackupCrypto.open(sealed, bytes)
            val keys = backupKeys()
            if (keys.none { it.salt.contentEquals(salt) }) saveBackupKeys(keys + BackupCrypto.Key(bytes, salt, rounds))
            true
        } catch (e: BackupCrypto.WrongPassword) {
            false
        }
    }

    private fun backupKeys(): List<BackupCrypto.Key> {
        val raw = readSecret("backup.keys") ?: return emptyList()
        return runCatching {
            val a = JSONArray(String(raw, Charsets.UTF_8))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                BackupCrypto.Key(
                    Base64.decode(o.getString("key"), Base64.NO_WRAP),
                    Base64.decode(o.getString("salt"), Base64.NO_WRAP),
                    o.getInt("rounds"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveBackupKeys(keys: List<BackupCrypto.Key>) {
        val a = JSONArray()
        keys.take(8).forEach { k ->
            a.put(JSONObject().apply {
                put("key", Base64.encodeToString(k.bytes, Base64.NO_WRAP))
                put("salt", Base64.encodeToString(k.salt, Base64.NO_WRAP))
                put("rounds", k.rounds)
            })
        }
        writeSecret("backup.keys", a.toString().toByteArray(Charsets.UTF_8))
    }

    // ---------- wrapping ----------

    private fun readSecret(name: String): ByteArray? {
        val f = File(dir, name)
        if (!f.exists()) return null
        return unwrap(f.readBytes())
    }

    private fun writeSecret(name: String, secret: ByteArray) {
        val f = File(dir, "$name.new")
        f.writeBytes(wrap(secret))
        f.renameTo(File(dir, name))
    }

    /** "K" + IV + AES-GCM bytes with the Keystore key; or "P" + the bytes where there is no Keystore. */
    private fun wrap(secret: ByteArray): ByteArray {
        if (!hardwareKey) return byteArrayOf('P'.code.toByte()) + secret
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey())
        return byteArrayOf('K'.code.toByte()) + cipher.iv + cipher.doFinal(secret)
    }

    private fun unwrap(stored: ByteArray): ByteArray = when (stored.firstOrNull()?.toInt()?.toChar()) {
        'P' -> stored.copyOfRange(1, stored.size)
        'K' -> {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, stored.copyOfRange(1, 13)))
            cipher.doFinal(stored.copyOfRange(13, stored.size))
        }
        else -> error("Unknown key format")
    }

    private fun masterKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private companion object {
        const val ALIAS = "nomi-vault"
        const val TAG = "Nomi"
    }
}
