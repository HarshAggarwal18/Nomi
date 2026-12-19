package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class SpokenThoughtParserTest {
    private val now = LocalDateTime.of(2024, 12, 18, 10, 30) // a Wednesday

    @Test fun `assistant lead-in is dropped and the time is applied`() {
        val t = SpokenThoughtParser.parse("remind me to call mom at 5 pm", now)!!
        assertEquals("Call mom at 5 pm", t.text)
        assertEquals(Flavour.CALL, t.flavour)
        assertEquals(LocalDateTime.of(2024, 12, 18, 17, 0), t.remindAt)
    }

    @Test fun `plain speech keeps its words and gets a capital letter`() {
        val t = SpokenThoughtParser.parse("  buy milk and   bread. ", now)!!
        assertEquals("Buy milk and bread", t.text)
        assertEquals(Flavour.SHOPPING, t.flavour)
        assertNull(t.remindAt)
    }

    @Test fun `nothing said gives nothing to save`() {
        assertNull(SpokenThoughtParser.parse("   ", now))
        assertNull(SpokenThoughtParser.parse("remind me to", now))
    }
}
