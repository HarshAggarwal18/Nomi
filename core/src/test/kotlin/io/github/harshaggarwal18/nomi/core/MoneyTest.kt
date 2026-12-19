package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Currency
import java.util.Locale

class MoneyTest {
    private val day = LocalDate.of(2026, 12, 18)
    private var nextId = 1L

    private fun entry(person: String, rupees: Long, way: MoneyWay, daysAgo: Long = 0, note: String = "") =
        MoneyEntry(nextId++, person, rupees * 100, way, day.minusDays(daysAgo), note, LocalDateTime.of(2026, 12, 18, 10, 0).minusDays(daysAgo))

    @Test
    fun balancePerPersonAddsWhatYouGaveAndTakesAwayWhatYouGot() {
        val people = Ledger.people(
            listOf(
                entry("Riya", 500, MoneyWay.GAVE, daysAgo = 3),
                entry("riya ", 200, MoneyWay.GOT, daysAgo = 1),
                entry("Aman", 300, MoneyWay.GOT, daysAgo = 2),
            )
        )
        assertEquals(listOf("riya", "Aman"), people.map { it.name })
        assertEquals(30_000L, people[0].balanceMinor)
        assertEquals(-30_000L, people[1].balanceMinor)
        assertEquals(2, people[0].entries.size)
    }

    @Test
    fun totalsSplitWhatYouGetFromWhatYouOwe() {
        val totals = Ledger.totals(
            listOf(
                entry("Riya", 500, MoneyWay.GAVE),
                entry("Kabir", 120, MoneyWay.GAVE),
                entry("Aman", 300, MoneyWay.GOT),
                entry("Neha", 50, MoneyWay.GAVE),
                entry("Neha", 50, MoneyWay.GOT),
            )
        )
        assertEquals(62_000L, totals.youGet)
        assertEquals(30_000L, totals.youOwe)
    }

    @Test
    fun settledPeopleGoLast() {
        val people = Ledger.people(
            listOf(
                entry("Neha", 50, MoneyWay.GAVE),
                entry("Neha", 50, MoneyWay.GOT),
                entry("Aman", 10, MoneyWay.GAVE, daysAgo = 5),
            )
        )
        assertEquals(listOf("Aman", "Neha"), people.map { it.name })
    }

    @Test
    fun settleUpIsTheOppositeOfTheBalance() {
        val riya = Ledger.people(listOf(entry("Riya", 500, MoneyWay.GAVE))).single()
        assertEquals(MoneyWay.GOT to 50_000L, Ledger.settleUp(riya))
        val aman = Ledger.people(listOf(entry("Aman", 80, MoneyWay.GOT))).single()
        assertEquals(MoneyWay.GAVE to 8_000L, Ledger.settleUp(aman))
        val even = Ledger.people(listOf(entry("Neha", 5, MoneyWay.GOT), entry("Neha", 5, MoneyWay.GAVE))).single()
        assertNull(Ledger.settleUp(even))
    }

    @Test
    fun amountsAreReadTheWayPeopleTypeThem() {
        assertEquals(25_000L, Amount.parse("250"))
        assertEquals(125_050L, Amount.parse("1,250.5"))
        assertEquals(30_000L, Amount.parse("\u20B9 300"))
        assertEquals(30_000L, Amount.parse("300.00"))
        assertEquals(12_500_000L, Amount.parse("1,25,000"))
        assertEquals(50L, Amount.parse(".5"))
        assertEquals(1_200L, Amount.parse("1200", fractionDigits = 0))
    }

    @Test
    fun nonsenseIsNotAnAmount() {
        listOf("", "abc", "0", "0.00", "-5", "1.2.3", "10.555", "2000000000").forEach {
            assertNull("\"$it\"", Amount.parse(it))
        }
    }

    @Test
    fun formatDropsZeroDecimals() {
        val usd = Currency.getInstance("USD")
        assertEquals("$1,250", Amount.format(125_000, usd, Locale.US))
        assertEquals("$1,250.50", Amount.format(125_050, usd, Locale.US))
        assertEquals("1250.5", Amount.plain(125_050))
        assertEquals("300", Amount.plain(30_000))
    }
}
