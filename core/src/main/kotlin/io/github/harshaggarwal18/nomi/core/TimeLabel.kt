package io.github.harshaggarwal18.nomi.core

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Short, human labels for reminder times, as the list shows them:
 * "Today, 7:00 PM", "Tomorrow, 9:00 AM", "Fri, 9:00 AM", "Overdue, yesterday 6:00 PM".
 */
object TimeLabel {

    fun time(at: LocalDateTime, use24h: Boolean, locale: Locale = Locale.getDefault()): String =
        at.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a", locale))
            .replace("am", "AM").replace("pm", "PM")

    /** Day words only: "Today", "Tomorrow", "Yesterday", "Fri", or "24 Dec". */
    fun day(at: LocalDateTime, now: LocalDateTime, locale: Locale = Locale.getDefault()): String {
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        return when {
            days == 0L -> "Today"
            days == 1L -> "Tomorrow"
            days == -1L -> "Yesterday"
            days in 2..6 -> at.format(DateTimeFormatter.ofPattern("EEE", locale))
            at.year == now.year -> at.format(DateTimeFormatter.ofPattern("d MMM", locale))
            else -> at.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
        }
    }

    /** The label under a task. Overdue ones say so first. */
    fun reminder(at: LocalDateTime, now: LocalDateTime, use24h: Boolean, locale: Locale = Locale.getDefault()): String {
        val day = day(at, now, locale)
        val time = time(at, use24h, locale)
        return if (at.isBefore(now)) "Overdue, ${day.lowercaseFirst(locale)} $time" else "$day, $time"
    }

    /** The chip offered in quick add: "Fri 9 AM?". Minutes are left out when they are zero. */
    fun suggestion(at: LocalDateTime, now: LocalDateTime, use24h: Boolean, locale: Locale = Locale.getDefault()): String {
        val day = day(at, now, locale)
        val time = when {
            use24h -> time(at, true, locale)
            at.minute == 0 -> at.format(DateTimeFormatter.ofPattern("h a", locale)).replace("am", "AM").replace("pm", "PM")
            else -> time(at, false, locale)
        }
        return "$day $time?"
    }

    private fun String.lowercaseFirst(locale: Locale): String =
        if (this == "Today" || this == "Tomorrow" || this == "Yesterday") replaceFirstChar { it.lowercase(locale) } else this
}
