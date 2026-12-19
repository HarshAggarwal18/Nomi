package io.github.harshaggarwal18.nomi.data

import io.github.harshaggarwal18.nomi.core.MoneyEntry
import io.github.harshaggarwal18.nomi.core.MoneyWay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** The one place that changes the Money list. */
class MoneyRepository(
    private val dao: MoneyDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val entries: Flow<List<MoneyEntry>> = dao.observe().map { rows -> rows.map { it.toEntry() } }

    suspend fun get(id: Long): MoneyEntry? = dao.get(id)?.toEntry()

    suspend fun add(person: String, amountMinor: Long, way: MoneyWay, date: LocalDate, note: String): Long {
        val now = clock()
        return dao.insert(
            MoneyEntity(
                person = person.trim().replace(Regex("\\s+"), " "),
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
                person = person.trim().replace(Regex("\\s+"), " "),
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
}
