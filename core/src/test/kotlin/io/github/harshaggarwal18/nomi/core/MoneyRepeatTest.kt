package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MoneyRepeatTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun repeat(every: RepeatEvery = RepeatEvery.DAY, start: LocalDate = today, added: Int = 0, times: Int? = null, stopped: Boolean = false) =
        MoneyRepeat(1, "Riya", 10_000, MoneyWay.GAVE, every, start, added, times, stopped = stopped)

    @Test
    fun startingTodayAddsTodayRightAway() {
        assertEquals(listOf(today), Repeats.due(repeat(), today))
    }

    @Test
    fun startingTomorrowAddsNothingYet() {
        val r = repeat(start = today.plusDays(1))
        assertEquals(emptyList<LocalDate>(), Repeats.due(r, today))
        assertEquals(today.plusDays(1), Repeats.next(r))
    }

    @Test
    fun catchesUpOnDaysThePhoneWasOff() {
        // Started 5 days ago, added once: 4 more are due, today included.
        val r = repeat(start = today.minusDays(5), added = 1)
        assertEquals((4 downTo 0).map { today.minusDays(it.toLong()) }, Repeats.due(r, today))
    }

    @Test
    fun alreadyAddedDaysAreNotAddedAgain() {
        val r = repeat(start = today.minusDays(2), added = 3)
        assertEquals(emptyList<LocalDate>(), Repeats.due(r, today))
        assertEquals(today.plusDays(1), Repeats.next(r))
    }

    @Test
    fun weeklyAndMonthly() {
        assertEquals(listOf(today.minusWeeks(2), today.minusWeeks(1), today), Repeats.due(repeat(RepeatEvery.WEEK, start = today.minusWeeks(2)), today))
        assertEquals(LocalDate.of(2027, 1, 19), Repeats.next(repeat(RepeatEvery.MONTH, added = 1)))
    }

    @Test
    fun monthlyFromThe31stKeepsItsDay() {
        val r = repeat(RepeatEvery.MONTH, start = LocalDate.of(2027, 1, 31))
        assertEquals(LocalDate.of(2027, 2, 28), Repeats.date(r, 1))
        assertEquals(LocalDate.of(2027, 3, 31), Repeats.date(r, 2))
    }

    @Test
    fun stopsAfterTheTimesAsked() {
        val r = repeat(start = today.minusDays(9), times = 3)
        assertEquals(3, Repeats.due(r, today).size)
        val done = r.copy(added = 3)
        assertTrue(done.finished)
        assertNull(Repeats.next(done))
        assertEquals(emptyList<LocalDate>(), Repeats.due(done, today))
    }

    @Test
    fun stoppedAddsNothing() {
        val r = repeat(start = today.minusDays(3), stopped = true)
        assertEquals(emptyList<LocalDate>(), Repeats.due(r, today))
        assertNull(Repeats.next(r))
    }

    @Test
    fun yearsOffAreAddedInChunks() {
        val r = repeat(start = today.minusYears(3))
        assertEquals(Repeats.MOST_AT_ONCE, Repeats.due(r, today).size)
    }

    @Test
    fun sameRepeatWhateverTheNameCase() {
        assertEquals(Repeats.key(repeat()), Repeats.key(repeat().copy(id = 9, person = " riya ", added = 4)))
    }
}
