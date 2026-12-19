package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FlavourGuesserTest {

    private fun guess(text: String) = FlavourGuesser.guess(text)

    @Test fun `examples from the design`() {
        assertEquals(Flavour.STUDY, guess("Ask the lab assistant if we can submit the DBMS mini project on Monday, the lab is closed on Friday"))
        assertEquals(Flavour.CALL, guess("Call Mom back about the train tickets"))
        assertEquals(Flavour.SHOPPING, guess("Buy a new phone charger"))
        assertEquals(Flavour.MONEY, guess("Pay the hostel mess bill"))
    }

    @Test fun `each flavour has a plain example`() {
        assertEquals(Flavour.FOOD, guess("Cook dinner for the flatmates"))
        assertEquals(Flavour.EXERCISE, guess("Gym at 6"))
        assertEquals(Flavour.TRAVEL, guess("Book a cab to the airport"))
        assertEquals(Flavour.SLEEP, guess("Sleep before midnight"))
    }

    @Test fun `word forms are understood`() {
        assertEquals(Flavour.CALL, guess("calling the landlord"))
        assertEquals(Flavour.EXERCISE, guess("running 5k"))
        assertEquals(Flavour.SHOPPING, guess("shopping list for Sunday"))
        assertEquals(Flavour.MONEY, guess("paid the fees?"))
    }

    @Test fun `no match gives no flavour`() {
        assertNull(guess("3NF removes transitive dependencies"))
        assertNull(guess(""))
        assertNull(guess("   "))
    }

    @Test fun `health, work and gift have their own pictures now`() {
        assertEquals(Flavour.HEALTH, guess("Dentist appointment on Thursday"))
        assertEquals(Flavour.HEALTH, guess("Take the fever medicine after lunch"))
        assertEquals(Flavour.WORK, guess("Prepare slides for the internship interview"))
        assertEquals(Flavour.GIFT, guess("Birthday gift for Riya"))
    }

    @Test fun `a book to read is study, not travel`() {
        // v0.3 read "book" as booking a ticket.
        assertEquals(Flavour.STUDY, guess("Ask the librarian if the OS book is back"))
        assertEquals(Flavour.TRAVEL, guess("Book a train ticket home"))
    }

    @Test fun `a weak word alone still counts`() {
        assertEquals(Flavour.CALL, guess("reply to Riya"))
    }

    @Test fun `forms strips suffixes and doubled letters`() {
        assertEquals(true, "run" in FlavourGuesser.forms("running"))
        assertEquals(true, "call" in FlavourGuesser.forms("calling"))
        assertEquals(true, "ticket" in FlavourGuesser.forms("tickets"))
        assertEquals(true, "submit" in FlavourGuesser.forms("submitted"))
    }
}
