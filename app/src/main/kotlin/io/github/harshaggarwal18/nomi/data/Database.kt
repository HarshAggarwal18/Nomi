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
)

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

    @Query("UPDATE thoughts SET isPrivate = :isPrivate, updatedAt = :now WHERE id = :id")
    suspend fun setPrivate(id: Long, isPrivate: Boolean, now: Long)

    @Query("UPDATE thoughts SET deletedAt = :deletedAt, updatedAt = :now WHERE id = :id")
    suspend fun setDeleted(id: Long, deletedAt: Long?, now: Long)

    @Query("UPDATE thoughts SET deletedAt = :deletedAt, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setDeletedAll(ids: List<Long>, deletedAt: Long?, now: Long)

    /** Only if the words are still the ones that were summarized. */
    @Query("UPDATE thoughts SET summary = :summary WHERE id = :id AND text = :text")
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
    entities = [ThoughtEntity::class, MoneyEntity::class, MoneyRepeatEntity::class],
    version = 5,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class NomiDatabase : RoomDatabase() {
    abstract fun thoughts(): ThoughtDao
    abstract fun money(): MoneyDao
    abstract fun repeats(): MoneyRepeatDao

    companion object {
        /** [name] is only changed by tests, so they never touch the database the app itself has open. */
        fun create(context: Context, name: String = "nomi.db"): NomiDatabase =
            Room.databaseBuilder(context, NomiDatabase::class.java, name).build()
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
