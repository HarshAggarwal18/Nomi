package io.github.harshaggarwal18.nomi.data

import androidx.room.withTransaction
import io.github.harshaggarwal18.nomi.core.MoneyEntry
import io.github.harshaggarwal18.nomi.core.MoneyRepeat
import io.github.harshaggarwal18.nomi.core.MoneyWay
import io.github.harshaggarwal18.nomi.core.RepeatEvery
import io.github.harshaggarwal18.nomi.core.Repeats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** The one place that changes the Money list. */
class MoneyRepository(
    private val db: NomiDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = LocalDate::now,
) {
    private val dao = db.money()
    private val repeatDao = db.repeats()
    private val catchingUp = Mutex()

    val entries: Flow<List<MoneyEntry>> = dao.observe().map { rows -> rows.map { it.toEntry() } }

    /** Repeats still running, oldest first. */
    val repeats: Flow<List<MoneyRepeat>> = repeatDao.observe().map { rows -> rows.map { it.toRepeat() }.filter { it.active } }

    suspend fun get(id: Long): MoneyEntry? = dao.get(id)?.toEntry()

    suspend fun add(person: String, amountMinor: Long, way: MoneyWay, date: LocalDate, note: String): Long {
        val now = clock()
        return dao.insert(
            MoneyEntity(
                person = tidy(person),
                amountMinor = amountMinor,
                way = way.name,
                date = date.toEpochDay(),
                note = note.trim(),
                createdAt = now,
                updatedAt = now,
            )
        )
    }

    suspend fun edit(id: Long, person: String, amountMinor: Long, way: MoneyWay, date: LocalDate, note: String) {
        val row = dao.get(id) ?: return
        dao.update(
            row.copy(
                person = tidy(person),
                amountMinor = amountMinor,
                way = way.name,
                date = date.toEpochDay(),
                note = note.trim(),
                updatedAt = clock(),
            )
        )
    }

    /** Removes an entry and hands it back, so Undo can put it back exactly as it was. */
    suspend fun delete(id: Long): MoneyEntity? {
        val row = dao.get(id) ?: return null
        dao.delete(id)
        return row
    }

    suspend fun putBack(row: MoneyEntity) {
        dao.insert(row)
    }

    /**
     * Starts adding [amountMinor] to [person] [every] day, week or month from [start]. If [start]
     * is today or earlier, what is due is added straight away. [times] stops it after that many.
     */
    suspend fun repeat(person: String, amountMinor: Long, way: MoneyWay, every: RepeatEvery, start: LocalDate, times: Int?, note: String): Long {
        val now = clock()
        val id = repeatDao.insert(
            MoneyRepeatEntity(
                person = tidy(person),
                amountMinor = amountMinor,
                way = way.name,
                every = every.name,
                start = start.toEpochDay(),
                added = 0,
                times = times?.coerceIn(1, Repeats.MOST_TIMES),
                note = note.trim(),
                stopped = false,
                createdAt = now,
                updatedAt = now,
            )
        )
        catchUp()
        return id
    }

    /** Undo for a repeat just made: it goes, and so does everything it added. */
    suspend fun undoRepeat(id: Long) = catchingUp.withLock {
        db.withTransaction {
            val row = repeatDao.get(id) ?: return@withTransaction
            val repeat = row.toRepeat()
            val made = (0 until row.added).map { autoCreatedAt(Repeats.date(repeat, it))(row) }
            made.chunked(500).forEach { dao.deleteAuto(row.person, row.amountMinor, row.way, it) }
            repeatDao.delete(id)
        }
    }

    /** Stops a repeat. What it already added stays; Undo starts it again. */
    suspend fun stopRepeat(id: Long, stopped: Boolean = true) {
        val row = repeatDao.get(id) ?: return
        repeatDao.update(row.copy(stopped = stopped, updatedAt = clock()))
        if (!stopped) catchUp()
    }

    /**
     * Adds every repeat's amounts that are due by today and not added yet. Safe to call often:
     * each date is added once. The entries are dated the day they were due, even if the phone
     * was off then, and their creation time is that day's start, so the same repeat on two
     * phones adds the same entries and a backup merge doesn't count them twice.
     */
    suspend fun catchUp(): Int = catchingUp.withLock {
        val day = today()
        var count = 0
        db.withTransaction {
            for (row in repeatDao.all()) {
                val repeat = row.toRepeat()
                val due = Repeats.due(repeat, day)
                if (due.isEmpty()) continue
                for (date in due) {
                    val at = autoCreatedAt(date)(row)
                    dao.insert(
                        MoneyEntity(
                            person = row.person,
                            amountMinor = row.amountMinor,
                            way = row.way,
                            date = date.toEpochDay(),
                            note = row.note,
                            createdAt = at,
                            updatedAt = at,
                            auto = true,
                        )
                    )
                }
                repeatDao.update(row.copy(added = row.added + due.size, updatedAt = clock()))
                count += due.size
            }
        }
        count
    }

    /** The same for this repeat on any phone, and different from other repeats. */
    private fun autoCreatedAt(date: LocalDate): (MoneyRepeatEntity) -> Long = { row -> date.atStartOfDay().toMillis() + row.createdAt % 60_000 }

    private fun tidy(person: String) = person.trim().replace(Regex("\\s+"), " ")
}
