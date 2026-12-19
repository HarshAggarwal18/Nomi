package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

class TimeLabelTest {

    private val now = LocalDateTime.of(2024, 12, 18, 10, 30) // a Wednesday
    private val uk = Locale.UK

    @Test fun `labels for the list`() {
        assertEquals("Today, 7:00 PM", TimeLabel.reminder(now.withHour(19).withMinute(0), now, false, uk))
        assertEquals("Tomorrow, 9:00 AM", TimeLabel.reminder(LocalDateTime.of(2024, 12, 19, 9, 0), now, false, uk))
        assertEquals("Fri, 9:00 AM", TimeLabel.reminder(LocalDateTime.of(2024, 12, 20, 9, 0), now, false, uk))
        assertEquals("Overdue, yesterday 6:00 PM", TimeLabel.reminder(LocalDateTime.of(2024, 12, 17, 18, 0), now, false, uk))
        assertEquals("Today, 19:00", TimeLabel.reminder(now.withHour(19).withMinute(0), now, true, uk))
    }

    @Test fun `far dates show day and month`() {
        assertEquals("2 Jan 2025", TimeLabel.day(LocalDateTime.of(2025, 1, 2, 9, 0), now, uk))
        assertEquals("28 Dec", TimeLabel.day(LocalDateTime.of(2024, 12, 28, 9, 0), now, uk))
    }

    @Test fun `suggestion chip drops zero minutes`() {
        assertEquals("Fri 9 AM?", TimeLabel.suggestion(LocalDateTime.of(2024, 12, 20, 9, 0), now, false, uk))
        assertEquals("Tomorrow 5:30 PM?", TimeLabel.suggestion(LocalDateTime.of(2024, 12, 19, 17, 30), now, false, uk))
    }
}
