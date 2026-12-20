package io.github.harshaggarwal18.nomi.core

import java.time.LocalDateTime

/** What kind of thing the user wrote down. */
enum class Kind { TASK, NOTE }

/**
 * One captured thought. This is the app's domain model: the database stores it,
 * the list shows it, and the rules in this module work on it.
 *
 * Times are local wall-clock times, because reminders are about "Friday 9 AM where I am",
 * not about an instant in UTC.
 */
data class Thought(
    val id: Long,
    val text: String,
    val kind: Kind = Kind.TASK,
    val flavour: Flavour? = null,
    val remindAt: LocalDateTime? = null,
    val createdAt: LocalDateTime,
    val doneAt: LocalDateTime? = null,
    val deletedAt: LocalDateTime? = null,
    /** Hidden in the list until unlocked with fingerprint, face or the phone's PIN. */
    val isPrivate: Boolean = false,
    /** A one- or two-line summary of a long thought. [text] always keeps every word. */
    val summary: String? = null,
    /** The voice recording this thought came from (an encrypted file name), if any. */
    val recording: String? = null,
    /** A voice note still waiting for Gemini to turn it into words. */
    val waitingForWords: Boolean = false,
    /** More about the thought, written in the full Edit screen. [text] stays the one-line title. */
    val details: String? = null,
    /** The link previews were removed with ✕: links show as plain text only. */
    val hidePreviews: Boolean = false,
) {
    /** Every link in the title and details, in order. */
    val links: List<String> get() = Links.find(listOfNotNull(text, details).joinToString("\n"))

    val isDone: Boolean get() = doneAt != null
    val isDeleted: Boolean get() = deletedAt != null

    fun isOverdue(now: LocalDateTime): Boolean =
        kind == Kind.TASK && !isDone && remindAt != null && remindAt.isBefore(now)
}
