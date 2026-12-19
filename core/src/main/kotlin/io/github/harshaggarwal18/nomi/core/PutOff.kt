package io.github.harshaggarwal18.nomi.core

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Where a task can be dragged to put it off. */
enum class PutOffChoice { TONIGHT, IN_AN_HOUR, TOMORROW, WEEKEND }

/** The three drop targets that appear when you drag a task down. */
object PutOff {

    /**
     * Tonight at 8 (or in an hour, once it is nearly 8), tomorrow at 9, and Saturday at 10.
     * On a weekend, "Weekend" means the next one.
     */
    fun choices(now: LocalDateTime): List<Pair<PutOffChoice, LocalDateTime>> {
        val today = now.toLocalDate()
        val later = if (now.toLocalTime().isBefore(LocalTime.of(19, 30))) {
            PutOffChoice.TONIGHT to today.atTime(20, 0)
        } else {
            PutOffChoice.IN_AN_HOUR to now.plusHours(1).truncatedTo(ChronoUnit.MINUTES)
        }
        val saturday = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        return listOf(
            later,
            PutOffChoice.TOMORROW to today.plusDays(1).atTime(9, 0),
            PutOffChoice.WEEKEND to saturday.atTime(10, 0),
        )
    }
}
