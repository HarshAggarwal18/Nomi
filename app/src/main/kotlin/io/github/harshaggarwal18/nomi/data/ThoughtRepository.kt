package io.github.harshaggarwal18.nomi.data

import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.reminders.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** The one place that changes thoughts. It keeps reminders in step with the database. */
class ThoughtRepository(
    private val dao: ThoughtDao,
    private val reminders: ReminderScheduler,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val live: Flow<List<Thought>> = dao.observeLive().map { rows -> rows.map { it.toThought() } }
    val deleted: Flow<List<Thought>> = dao.observeDeleted().map { rows -> rows.map { it.toThought() } }

    suspend fun get(id: Long): Thought? = dao.get(id)?.toThought()

    suspend fun add(
        text: String,
        kind: Kind,
        flavour: Flavour?,
        remindAt: LocalDateTime?,
        isPrivate: Boolean = false,
        recording: String? = null,
        waitingForWords: Boolean = false,
        details: String? = null,
        hidePreviews: Boolean = false,
    ): Long {
        val now = clock()
        val id = dao.insert(
            ThoughtEntity(
                text = text.trim(),
                kind = kind.name,
                flavour = flavour?.name,
                remindAt = remindAt?.toMillis(),
                createdAt = now,
                updatedAt = now,
                doneAt = null,
                deletedAt = null,
                isPrivate = isPrivate,
                recording = recording,
                waitingForWords = waitingForWords,
                details = details?.trim()?.takeIf { it.isNotEmpty() },
                hidePreviews = hidePreviews,
            )
        )
        remindAt?.let { reminders.schedule(id, it.toMillis()) }
        return id
    }

    /** Changes a thought. [details] null keeps the details it has; "" removes them. */
    suspend fun edit(
        id: Long,
        text: String,
        kind: Kind,
        flavour: Flavour?,
        remindAt: LocalDateTime?,
        isPrivate: Boolean,
        details: String? = null,
    ) {
        val row = dao.get(id) ?: return
        dao.update(
            row.copy(
                text = text.trim(),
                details = if (details == null) row.details else details.trim().takeIf { it.isNotEmpty() },
                // New words need a new summary; the old one may no longer be true.
                summary = if (row.text == text.trim()) row.summary else null,
                // Typing your own words over a voice note means they win over Gemini's.
                waitingForWords = row.waitingForWords && row.text == text.trim(),
                kind = kind.name,
                flavour = flavour?.name,
                remindAt = remindAt?.toMillis(),
                updatedAt = clock(),
                isPrivate = isPrivate,
            )
        )
        reminders.cancel(id)
        if (remindAt != null && row.doneAt == null) reminders.schedule(id, remindAt.toMillis())
    }

    suspend fun setDone(id: Long, done: Boolean) {
        val now = clock()
        dao.setDone(id, if (done) now else null, now)
        if (done) {
            reminders.cancel(id)
        } else {
            dao.get(id)?.remindAt?.takeIf { it > now }?.let { reminders.schedule(id, it) }
        }
    }

    suspend fun setPrivate(id: Long, isPrivate: Boolean) = dao.setPrivate(id, isPrivate, clock())

    /** ✕ on a preview: the links stay, shown as plain text. */
    suspend fun setHidePreviews(id: Long, hide: Boolean) = dao.setHidePreviews(id, hide, clock())

    suspend fun setReminder(id: Long, at: LocalDateTime?) {
        dao.setReminder(id, at?.toMillis(), clock())
        reminders.cancel(id)
        at?.let { reminders.schedule(id, it.toMillis()) }
    }

    suspend fun snooze(id: Long, minutes: Long = 15) {
        val at = clock() + TimeUnit.MINUTES.toMillis(minutes)
        dao.setReminder(id, at, clock())
        reminders.schedule(id, at)
    }

    /** Moves a thought to Recently deleted. [restore] brings it back. */
    suspend fun delete(id: Long) {
        dao.setDeleted(id, clock(), clock())
        reminders.cancel(id)
    }

    /** Removes a thought that was saved by mistake, such as an undone voice capture. Not kept in Recently deleted. */
    /**
     * A voice note's words have arrived: they replace the "Voice note" placeholder (unless you've
     * already typed your own), with the summary and, if none is set yet, the time that was said.
     */
    suspend fun setHeard(id: Long, words: String, summary: String?, flavour: Flavour?, remindAt: LocalDateTime?) {
        val row = dao.get(id) ?: return
        val now = clock()
        val keepTyped = !row.waitingForWords
        val newRemind = row.remindAt ?: remindAt?.toMillis()
        dao.update(
            row.copy(
                text = if (keepTyped || words.isBlank()) row.text else words.trim(),
                summary = if (keepTyped) row.summary else summary,
                flavour = row.flavour ?: flavour?.name,
                remindAt = newRemind,
                waitingForWords = false,
                updatedAt = now,
            )
        )
        if (row.remindAt == null && newRemind != null && row.doneAt == null && row.deletedAt == null) reminders.schedule(id, newRemind)
    }

    /** Voice notes still waiting for words. */
    suspend fun waitingForWords(): List<Thought> = dao.all().filter { it.waitingForWords && it.deletedAt == null }.map { it.toThought() }

    /** Every recording file name still in use (including in Recently deleted). */
    suspend fun recordingsInUse(): Set<String> = dao.all().mapNotNull { it.recording }.toSet()

    suspend fun discard(id: Long) {
        reminders.cancel(id)
        dao.deleteForever(id)
    }

    /** Keeps [summary] for [id], but only if its words haven't changed since [text]. */
    suspend fun setSummary(id: Long, text: String, summary: String?) = dao.setSummary(id, text, summary)

    /** Moves finished tasks that are old enough to Recently deleted. Returns their ids. */
    suspend fun clearFinished(after: java.time.Duration?, now: LocalDateTime): List<Long> {
        val ids = io.github.harshaggarwal18.nomi.core.DoneCleanup.due(dao.all().map { it.toThought() }, now, after)
        if (ids.isNotEmpty()) deleteAll(ids)
        return ids
    }

    /** Moves these to Recently deleted together; [restoreAll] brings them back. */
    suspend fun deleteAll(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.setDeletedAll(ids, clock(), clock())
        ids.forEach { reminders.cancel(it) }
    }

    suspend fun restoreAll(ids: List<Long>) = ids.forEach { restore(it) }

    suspend fun restore(id: Long) {
        dao.setDeleted(id, null, clock())
        dao.get(id)?.let { row ->
            if (row.doneAt == null) row.remindAt?.takeIf { it > clock() }?.let { reminders.schedule(id, it) }
        }
    }

    /** Adds copies of thoughts a friend shared. Returns their new ids. */
    suspend fun addShared(thoughts: List<io.github.harshaggarwal18.nomi.core.SharedThought>, keepTimes: Boolean): List<Long> =
        thoughts.map { t -> add(t.text, t.kind, t.flavour, if (keepTimes && t.kind == Kind.TASK) t.remindAt else null) }

    suspend fun purgeOld(days: Long = 30) {
        dao.purgeDeletedBefore(clock() - TimeUnit.DAYS.toMillis(days))
    }

    suspend fun rescheduleAll() {
        dao.upcomingReminders(clock()).forEach { row -> row.remindAt?.let { reminders.schedule(row.id, it) } }
    }
}
