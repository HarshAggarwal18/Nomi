package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class TimeHintParserTest {

    // Wednesday 18 December 2024, 10:30 AM
    private val now = LocalDateTime.of(2024, 12, 18, 10, 30)

    private fun at(text: String) = TimeHintParser.parse(text, now)?.at

    @Test fun `weekday without a time is the next one at 9 AM`() {
        assertEquals(LocalDateTime.of(2024, 12, 20, 9, 0), at("the lab is closed on Friday"))
        assertEquals(LocalDateTime.of(2024, 12, 23, 9, 0), at("viva on monday"))
    }

    @Test fun `today's weekday counts only if the time is still ahead`() {
        assertEquals(LocalDateTime.of(2024, 12, 18, 17, 0), at("wednesday 5pm"))
        assertEquals(LocalDateTime.of(2024, 12, 25, 9, 0), at("wednesday"))
    }

    @Test fun `tomorrow and today`() {
        assertEquals(LocalDateTime.of(2024, 12, 19, 9, 0), at("tomorrow"))
        assertEquals(LocalDateTime.of(2024, 12, 19, 17, 30), at("tomorrow 5:30 pm"))
        assertEquals(LocalDateTime.of(2024, 12, 18, 18, 0), at("finish it today"))
        assertEquals(LocalDateTime.of(2024, 12, 18, 20, 0), at("call him tonight"))
    }

    @Test fun `a time alone is today, or tomorrow once it has passed`() {
        assertEquals(LocalDateTime.of(2024, 12, 18, 17, 0), at("gym 5pm"))
        assertEquals(LocalDateTime.of(2024, 12, 19, 8, 0), at("8am standup"))
        assertEquals(LocalDateTime.of(2024, 12, 18, 14, 45), at("meet at 14:45"))
    }

    @Test fun `at a bare hour guesses am or pm`() {
        assertEquals(LocalDateTime.of(2024, 12, 18, 17, 0), at("gym at 5"))
        assertEquals(LocalDateTime.of(2024, 12, 19, 9, 0), at("class at 9"))
    }

    @Test fun `relative times`() {
        assertEquals(LocalDateTime.of(2024, 12, 18, 12, 30), at("check in 2 hours"))
        assertEquals(LocalDateTime.of(2024, 12, 18, 10, 45), at("in 15 minutes"))
        assertEquals(LocalDateTime.of(2024, 12, 18, 11, 30), at("in an hour"))
        assertEquals(LocalDateTime.of(2024, 12, 18, 11, 0), at("in half an hour"))
    }

    @Test fun `next week means next Monday`() {
        assertEquals(LocalDateTime.of(2024, 12, 23, 9, 0), at("sort it next week"))
    }

    @Test fun `no time words means no hint`() {
        assertNull(at("Buy a new phone charger"))
        assertNull(at("3NF removes transitive dependencies"))
        assertNull(at("I sat in the sun on wed"))
    }

    @Test fun `the matched words are reported for the chip`() {
        assertEquals("friday", TimeHintParser.parse("Lab closed on Friday", now)?.matched)
        assertEquals("tomorrow 5pm", TimeHintParser.parse("tomorrow 5pm call", now)?.matched)
    }
}
