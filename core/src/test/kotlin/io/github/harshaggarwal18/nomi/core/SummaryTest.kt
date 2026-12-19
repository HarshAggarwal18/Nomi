package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryTest {
    private val long = "Umm so basically I need to call Riya tomorrow at 6 about the DBMS project because the the report is due on Friday and she has the slides"

    @Test fun shortThoughtsNeedNoSummary() {
        assertFalse(Summary.worthIt("Buy milk"))
        assertNull(Summary.pick("Buy milk", "Milk"))
    }

    @Test fun tidyOnlyRemovesFillerAndStutters() {
        assertEquals(
            "I need to call Riya tomorrow at 6 about the DBMS project because the report is due on Friday and she has the slides",
            Summary.tidy(long),
        )
    }

    @Test fun tidyKeepsMeaningfulWords() {
        // "like" as a real word stays; only "like," as filler goes.
        assertEquals("I like the blue one", Summary.tidy("uh I like the blue one"))
    }

    @Test fun aSafeAiSummaryIsUsed() {
        val ai = "• Call Riya tomorrow at 6 about the DBMS report due Friday"
        assertEquals("Call Riya tomorrow at 6 about the DBMS report due Friday", Summary.pick(long, ai))
    }

    @Test fun aSummaryThatChangesANumberIsRefused() {
        assertFalse(Summary.safe(long, "Call Riya tomorrow at 7 about the DBMS report"))
    }

    @Test fun aSummaryThatMovesTheDayIsRefused() {
        assertFalse(Summary.safe(long, "Call Riya on Monday about the DBMS report"))
    }

    @Test fun aSummaryWithANewNameIsRefused() {
        assertFalse(Summary.safe(long, "Call Priya tomorrow at 6 about the DBMS report"))
    }

    @Test fun aSummaryThatDropsOrAddsNotIsRefused() {
        val said = "Remember that I should not pay Aman back until he returns the charger he borrowed last week from my bag"
        assertFalse(Summary.safe(said, "Pay Aman back for the charger from last week"))
        assertTrue(Summary.safe(said, "Don't pay Aman back until he returns the charger from last week"))
        assertFalse(Summary.safe("Pay Aman back for the charger he borrowed from my bag last week, it was mine", "Don't pay Aman back"))
    }

    @Test fun refusedAiFallsBackToTidy() {
        val got = Summary.pick(long, "Call Priya on Monday")
        assertEquals(Summary.tidy(long), got)
    }

    @Test fun cleanKeepsAtMostTwoLines() {
        assertEquals("One\nTwo", Summary.clean("• one\n• two\n• three"))
    }
}
