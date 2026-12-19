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
import io.github.harshaggarwal18.nomi.core.Thought
import kotlinx.coroutines.flow.Flow
import java.time.Instant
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
)

@Dao
interface ThoughtDao {
    @Query("SELECT * FROM thoughts WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeLive(): Flow<List<ThoughtEntity>>

    @Query("SELECT * FROM thoughts WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<ThoughtEntity>>

    @Query("SELECT * FROM thoughts WHERE id = :id")
    suspend fun get(id: Long): ThoughtEntity?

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

    /** Open tasks with a reminder still ahead: rescheduled after a reboot. */
    @Query("SELECT * FROM thoughts WHERE deletedAt IS NULL AND doneAt IS NULL AND remindAt IS NOT NULL AND remindAt > :now")
    suspend fun upcomingReminders(now: Long): List<ThoughtEntity>

    /** Recently deleted is kept for 30 days, then really removed. */
    @Query("DELETE FROM thoughts WHERE id = :id")
    suspend fun deleteForever(id: Long)

    @Query("DELETE FROM thoughts WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun purgeDeletedBefore(cutoff: Long): Int
}

@Database(
    entities = [ThoughtEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class NomiDatabase : RoomDatabase() {
    abstract fun thoughts(): ThoughtDao

    companion object {
        fun create(context: Context): NomiDatabase =
            Room.databaseBuilder(context, NomiDatabase::class.java, "nomi.db").build()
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
)
