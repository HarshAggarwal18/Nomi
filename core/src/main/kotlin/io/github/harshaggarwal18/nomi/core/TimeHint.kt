package io.github.harshaggarwal18.nomi.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** A reminder time Nomi spotted in the text, offered as one optional tap. */
data class TimeHint(val at: LocalDateTime, val matched: String)

/**
 * Finds a day and/or time in what the user typed, such as "Friday", "tomorrow 5pm",
 * "tonight" or "in 2 hours". It only ever suggests: the user taps the chip to accept.
 *
 * Rules, kept simple on purpose:
 * - A day with no time gets a sensible default: 9 AM, or 6 PM for "today".
 *   Parts of the day have their own: "tonight" 8 PM, "evening" 6 PM.
 * - Short day names that are also words ("sun", "sat", "wed") are ignored.
 * - A time with no day means today, or tomorrow if that time has already passed.
 * - A weekday means the next one; today counts only if its time is still ahead.
 * - "at 5" without am/pm: 1 to 6 means PM, 7 to 11 means AM, 12 means noon.
 */
object TimeHintParser {

    private val defaultTime: LocalTime = LocalTime.of(9, 0)

    private val days = mapOf(
        "monday" to DayOfWeek.MONDAY, "mon" to DayOfWeek.MONDAY,
        "tuesday" to DayOfWeek.TUESDAY, "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY,
        "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "thu" to DayOfWeek.THURSDAY, "thur" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY,
        "friday" to DayOfWeek.FRIDAY, "fri" to DayOfWeek.FRIDAY,
        "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY,
    )

    private val partsOfDay = mapOf(
        "morning" to LocalTime.of(9, 0),
        "noon" to LocalTime.of(12, 0),
        "afternoon" to LocalTime.of(14, 0),
        "evening" to LocalTime.of(18, 0),
        "tonight" to LocalTime.of(20, 0),
        "night" to LocalTime.of(21, 0),
    )

    private val relative = Regex("""\bin\s+(\d{1,3}|an?|one|two|three|half an?)\s*(min|mins|minute|minutes|hr|hrs|hour|hours|day|days)\b""")
    private val clock = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm|a\.m\.|p\.m\.)""")
    private val clock24 = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val atHour = Regex("""\bat\s+(\d{1,2})\b(?!\s*(?::|am|pm|%))""")
    private val dayWord = Regex("""\b(today|tomorrow|tmrw|tmr|next week|${days.keys.joinToString("|")})\b""")
    private val partWord = Regex("""\b(${partsOfDay.keys.joinToString("|")})\b""")

    fun parse(text: String, now: LocalDateTime): TimeHint? {
        val s = text.lowercase()

        relative.find(s)?.let { m ->
            val n = when (val raw = m.groupValues[1].trim()) {
                "a", "an", "one" -> 1L
                "two" -> 2L
                "three" -> 3L
                else -> if (raw.startsWith("half")) -1L else raw.toLong()
            }
            val unit = m.groupValues[2]
            val at = when {
                n == -1L -> now.plusMinutes(30)
                unit.startsWith("min") -> now.plusMinutes(n)
                unit.startsWith("h") -> now.plusHours(n)
                else -> now.plusDays(n)
            }
            return TimeHint(at.withSecond(0).withNano(0), m.value)
        }

        val dayMatch = dayWord.find(s)
        val partMatch = partWord.find(s)
        val timeMatch: Pair<LocalTime, String>? = findTime(s)

        if (dayMatch == null && partMatch == null && timeMatch == null) return null

        val part = partMatch?.let { partsOfDay.getValue(it.groupValues[1]) }
        val isToday = dayMatch?.groupValues?.get(1) == "today"
        val time = timeMatch?.first ?: part ?: if (isToday) LocalTime.of(18, 0) else null
        val matched = listOfNotNull(dayMatch?.value, partMatch?.value, timeMatch?.second)
            .sortedBy { s.indexOf(it) }
            .joinToString(" ")

        val date: LocalDate = when (val d = dayMatch?.groupValues?.get(1)) {
            null -> {
                // No day: today, or tomorrow if the time has passed.
                val t = time ?: defaultTime
                if (now.toLocalTime().isBefore(t)) now.toLocalDate() else now.toLocalDate().plusDays(1)
            }
            "today" -> now.toLocalDate()
            "tomorrow", "tmrw", "tmr" -> now.toLocalDate().plusDays(1)
            "next week" -> now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            else -> {
                val dow = days.getValue(d)
                val t = time ?: defaultTime
                val today = now.toLocalDate()
                if (today.dayOfWeek == dow && now.toLocalTime().isBefore(t)) today
                else today.with(TemporalAdjusters.next(dow))
            }
        }

        var at = LocalDateTime.of(date, time ?: defaultTime)
        // "today" with a time that already passed: nudge to an hour from now rather than the past.
        if (!at.isAfter(now)) at = now.plusHours(1).withSecond(0).withNano(0)
        return TimeHint(at, matched)
    }

    private fun findTime(s: String): Pair<LocalTime, String>? {
        clock.find(s)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].ifEmpty { "0" }.toInt()
            if (h !in 1..12 || min !in 0..59) return null
            val pm = m.groupValues[3].startsWith("p")
            val hour24 = when {
                pm && h != 12 -> h + 12
                !pm && h == 12 -> 0
                else -> h
            }
            return LocalTime.of(hour24, min) to m.value
        }
        clock24.find(s)?.let { m ->
            return LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) to m.value
        }
        atHour.find(s)?.let { m ->
            val h = m.groupValues[1].toInt()
            val hour24 = when (h) {
                in 1..6 -> h + 12
                in 7..11 -> h
                12 -> 12
                in 13..23 -> h
                else -> return null
            }
            return LocalTime.of(hour24, 0) to m.value
        }
        return null
    }
}
