package io.github.harshaggarwal18.nomi.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.MoneyEntry
import io.github.harshaggarwal18.nomi.core.MoneyRepeat
import io.github.harshaggarwal18.nomi.core.MoneyWay
import io.github.harshaggarwal18.nomi.core.RepeatEvery
import io.github.harshaggarwal18.nomi.core.Thought
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** One row per thought. Times are epoch milliseconds; deleting only sets [deletedAt]. */
@Entity(tableName = "thoughts", indices = [Index("deletedAt"), Index("remindAt")])
data class ThoughtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val kind: String,
    val flavour: String?,
    val remindAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
    val doneAt: Long?,
    val deletedAt: Long?,
    /** Added in version 2. Existing thoughts stay public. */
    @ColumnInfo(defaultValue = "0") val isPrivate: Boolean = false,
    /** Added in version 5: a short summary of a long thought, made on the phone. */
    val summary: String? = null,
    /** Added in version 6: the encrypted voice recording's file name. */
    val recording: String? = null,
    /** Added in version 6: a voice note not yet turned into words. */
    @ColumnInfo(defaultValue = "0") val waitingForWords: Boolean = false,
    /** Added in version 7: more about the thought, from the full Edit screen. */
    val details: String? = null,
    /** Added in version 7: link previews removed with ✕. */
    @ColumnInfo(defaultValue = "0") val hidePreviews: Boolean = false,
)

/**
 * A link's preview, fetched once and kept (the database is encrypted, and so is the picture file).
 * Added in version 7. [failedAt] marks a page that couldn't be read, to try again later.
 */
@Entity(tableName = "link_previews")
data class LinkPreviewEntity(
    @PrimaryKey val url: String,
    val title: String?,
    val site: String,
    /** The encrypted picture's file name in the app's own storage, if the page had one. */
    val image: String?,
    val fetchedAt: Long,
    val failedAt: Long? = null,
)

@Dao
interface LinkPreviewDao {
    @Query("SELECT * FROM link_previews")
    fun observe(): Flow<List<LinkPreviewEntity>>

    @Query("SELECT * FROM link_previews WHERE url = :url")
    suspend fun get(url: String): LinkPreviewEntity?

    @Query("SELECT * FROM link_previews")
    suspend fun all(): List<LinkPreviewEntity>

    @androidx.room.Upsert
    suspend fun put(entity: LinkPreviewEntity)

    @Query("DELETE FROM link_previews WHERE url IN (:urls)")
    suspend fun delete(urls: List<String>)
}

@Dao
interface ThoughtDao {
    @Query("SELECT * FROM thoughts WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeLive(): Flow<List<ThoughtEntity>>

    @Query("SELECT * FROM thoughts WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<ThoughtEntity>>

    @Query("SELECT * FROM thoughts WHERE id = :id")
    suspend fun get(id: Long): ThoughtEntity?

    /** Every row, deleted ones included: for the backup file. */
    @Query("SELECT * FROM thoughts ORDER BY createdAt")
    suspend fun all(): List<ThoughtEntity>

    @Insert
    suspend fun insert(entity: ThoughtEntity): Long

    @Update
    suspend fun update(entity: ThoughtEntity)

    @Query("UPDATE thoughts SET doneAt = :doneAt, updatedAt = :now WHERE id = :id")
    suspend fun setDone(id: Long, doneAt: Long?, now: Long)

    @Query("UPDATE thoughts SET remindAt = :remindAt, updatedAt = :now WHERE id = :id")
    suspend fun setReminder(id: Long, remindAt: Long?, now: Long)

    @Query("UPDATE thoughts SET hidePreviews = :hide, updatedAt = :now WHERE id = :id")
    suspend fun setHidePreviews(id: Long, hide: Boolean, now: Long)

    @Query("UPDATE thoughts SET isPrivate = :isPrivate, updatedAt = :now WHERE id = :id")
    suspend fun setPrivate(id: Long, isPrivate: Boolean, now: Long)

    @Query("UPDATE thoughts SET deletedAt = :deletedAt, updatedAt = :now WHERE id = :id")
    suspend fun setDeleted(id: Long, deletedAt: Long?, now: Long)

    @Query("UPDATE thoughts SET deletedAt = :deletedAt, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setDeletedAll(ids: List<Long>, deletedAt: Long?, now: Long)

    /** Only if the words are still the ones that were summarized. */
    // A later attempt that found nothing better never erases a summary already made for the same words.
    @Query("UPDATE thoughts SET summary = COALESCE(:summary, summary) WHERE id = :id AND text = :text")
    suspend fun setSummary(id: Long, text: String, summary: String?)

    /** Open tasks with a reminder still ahead: rescheduled after a reboot. */
    @Query("SELECT * FROM thoughts WHERE deletedAt IS NULL AND doneAt IS NULL AND remindAt IS NOT NULL AND remindAt > :now")
    suspend fun upcomingReminders(now: Long): List<ThoughtEntity>

    /** Recently deleted is kept for 30 days, then really removed. */
    @Query("DELETE FROM thoughts WHERE id = :id")
    suspend fun deleteForever(id: Long)

    @Query("DELETE FROM thoughts WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun purgeDeletedBefore(cutoff: Long): Int
}

/** Money that changed hands with someone. Added in version 3. [date] is an epoch day. */
@Entity(tableName = "money", indices = [Index("person")])
data class MoneyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val person: String,
    val amountMinor: Long,
    val way: String,
    val date: Long,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** Added by a repeat, not by hand. Added in version 4. */
    @ColumnInfo(defaultValue = "0") val auto: Boolean = false,
)

/** An amount added to someone by itself every day, week or month. Added in version 4. [start] is an epoch day. */
@Entity(tableName = "money_repeat")
data class MoneyRepeatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val person: String,
    val amountMinor: Long,
    val way: String,
    val every: String,
    val start: Long,
    val added: Int,
    val times: Int?,
    val note: String,
    val stopped: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface MoneyRepeatDao {
    @Query("SELECT * FROM money_repeat ORDER BY createdAt")
    fun observe(): Flow<List<MoneyRepeatEntity>>

    @Query("SELECT * FROM money_repeat ORDER BY createdAt")
    suspend fun all(): List<MoneyRepeatEntity>

    @Query("SELECT * FROM money_repeat WHERE id = :id")
    suspend fun get(id: Long): MoneyRepeatEntity?

    @Insert
    suspend fun insert(entity: MoneyRepeatEntity): Long

    @Update
    suspend fun update(entity: MoneyRepeatEntity)

    @Query("DELETE FROM money_repeat WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface MoneyDao {
    @Query("SELECT * FROM money ORDER BY date DESC, createdAt DESC")
    fun observe(): Flow<List<MoneyEntity>>

    @Query("SELECT * FROM money ORDER BY createdAt")
    suspend fun all(): List<MoneyEntity>

    @Query("SELECT * FROM money WHERE id = :id")
    suspend fun get(id: Long): MoneyEntity?

    @Insert
    suspend fun insert(entity: MoneyEntity): Long

    @Update
    suspend fun update(entity: MoneyEntity)

    @Query("DELETE FROM money WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM money WHERE auto = 1 AND person = :person AND amountMinor = :amountMinor AND way = :way AND createdAt IN (:createdAt)")
    suspend fun deleteAuto(person: String, amountMinor: Long, way: String, createdAt: List<Long>)
}

@Database(
    entities = [ThoughtEntity::class, MoneyEntity::class, MoneyRepeatEntity::class, LinkPreviewEntity::class],
    version = 7,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
    ],
)
abstract class NomiDatabase : RoomDatabase() {
    abstract fun thoughts(): ThoughtDao
    abstract fun money(): MoneyDao
    abstract fun repeats(): MoneyRepeatDao
    abstract fun previews(): LinkPreviewDao

    companion object {
        /**
         * The app's database. With a [vault] it is encrypted with SQLCipher (AES-256), using the
         * vault's key; a database from before 0.8.0 is encrypted in place the first time.
         * [name] is only changed by tests, so they never touch the database the app has open.
         */
        fun create(context: Context, name: String = "nomi.db", vault: Vault? = null): NomiDatabase {
            val builder = Room.databaseBuilder(context, NomiDatabase::class.java, name)
            // The JVM test machine has no SQLCipher library; tests use plain SQLite.
            if (vault == null || android.os.Build.FINGERPRINT == "robolectric") return builder.build()
            System.loadLibrary("sqlcipher")
            val file = context.getDatabasePath(name)
            if (vault.databaseKeyLost()) {
                // The phone's Keystore was reset, so this database can never be opened again.
                // Keep it aside rather than crash; backups bring the data back.
                setAside(file)
                vault.forgetDatabaseKey()
            }
            val passphrase = rawKey(vault.databaseKey())
            if (isPlain(file)) {
                // One-time move to the encrypted form. If it fails, keep using the plain file this
                // time (nothing is lost) and try again on the next start.
                val moved = runCatching { encryptInPlace(file, passphrase) }
                    .onFailure { android.util.Log.w("Nomi", "Couldn't encrypt the database yet", it) }
                    .isSuccess
                if (!moved) return builder.build()
            } else if (file.exists() && !opens(file, passphrase)) {
                setAside(file)
            }
            // Keep the key in memory (third argument false) so Room can reopen the database.
            return builder.openHelperFactory(net.zetetic.database.sqlcipher.SupportOpenHelperFactory(passphrase, null, false)).build()
        }

        /** SQLCipher's form for a raw 256-bit key, so no slow password stretching is needed. */
        private fun rawKey(key: ByteArray): ByteArray =
            ("x'" + key.joinToString("") { "%02X".format(it) } + "'").toByteArray()

        private fun isPlain(file: java.io.File): Boolean {
            if (!file.exists() || file.length() < 16) return false
            val head = ByteArray(16)
            file.inputStream().use { it.read(head) }
            return String(head, Charsets.US_ASCII) == "SQLite format 3\u0000"
        }

        private fun opens(file: java.io.File, passphrase: ByteArray): Boolean = runCatching {
            net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                file.path, passphrase, null, net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READONLY, null, null,
            ).use { db -> db.rawQuery("SELECT count(*) FROM sqlite_master", null).use { it.moveToFirst() } }
        }.getOrDefault(false)

        /** Copies a plain database into an encrypted one (with its schema version), then swaps them. */
        private fun encryptInPlace(file: java.io.File, passphrase: ByteArray) {
            val tmp = java.io.File(file.path + ".encrypting")
            listOf("", "-wal", "-shm", "-journal").forEach { java.io.File(tmp.path + it).delete() }
            val plain = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                file.path, "", null, net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE, null,
            )
            plain.use { db ->
                // Fold any recent writes into the main file first, so nothing lives only in the WAL.
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                val version = db.version
                db.execSQL("ATTACH DATABASE ? AS encrypted KEY ?", arrayOf<Any>(tmp.path, String(passphrase)))
                db.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { it.moveToFirst() }
                db.execSQL("PRAGMA encrypted.user_version = $version")
                db.execSQL("DETACH DATABASE encrypted")
            }
            // Everything from the WAL is in the copy now. Replace the plain file in one step, so a
            // crash leaves either the full plain file (tried again next start) or the encrypted one.
            listOf("-wal", "-shm", "-journal").forEach { java.io.File(file.path + it).delete() }
            check(tmp.renameTo(file)) { "Could not swap in the encrypted database" }
            check(!isPlain(file)) { "The database is still plain" }
        }

        private fun setAside(file: java.io.File) {
            if (!file.exists()) return
            val stamp = System.currentTimeMillis()
            listOf("", "-wal", "-shm", "-journal").forEach { java.io.File(file.path + it).renameTo(java.io.File(file.path + ".unreadable-$stamp$it")) }
        }
    }
}

private val zone: ZoneId get() = ZoneId.systemDefault()

fun Long.toLocal(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), zone)
fun LocalDateTime.toMillis(): Long = atZone(zone).toInstant().toEpochMilli()

fun ThoughtEntity.toThought(): Thought = Thought(
    id = id,
    text = text,
    kind = if (kind == Kind.NOTE.name) Kind.NOTE else Kind.TASK,
    flavour = flavour?.let { name -> Flavour.entries.firstOrNull { it.name == name } },
    remindAt = remindAt?.toLocal(),
    createdAt = createdAt.toLocal(),
    doneAt = doneAt?.toLocal(),
    deletedAt = deletedAt?.toLocal(),
    isPrivate = isPrivate,
    summary = summary,
    recording = recording,
    waitingForWords = waitingForWords,
    details = details,
    hidePreviews = hidePreviews,
)

fun MoneyEntity.toEntry(): MoneyEntry = MoneyEntry(
    id = id,
    person = person,
    amountMinor = amountMinor,
    way = if (way == MoneyWay.GOT.name) MoneyWay.GOT else MoneyWay.GAVE,
    date = LocalDate.ofEpochDay(date),
    note = note,
    createdAt = createdAt.toLocal(),
    auto = auto,
)

fun MoneyRepeatEntity.toRepeat(): MoneyRepeat = MoneyRepeat(
    id = id,
    person = person,
    amountMinor = amountMinor,
    way = if (way == MoneyWay.GOT.name) MoneyWay.GOT else MoneyWay.GAVE,
    every = RepeatEvery.entries.firstOrNull { it.name == every } ?: RepeatEvery.DAY,
    start = LocalDate.ofEpochDay(start),
    added = added,
    times = times,
    note = note,
    stopped = stopped,
)
