package io.github.harshaggarwal18.nomi.core

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Currency
import java.util.Locale

/** Which way money went between you and someone. */
enum class MoneyWay {
    /** You gave or lent them money, or paid for them: they owe you more. */
    GAVE,

    /** They gave you money, lent you some, or paid you back: you owe them more. */
    GOT,
}

/** One time money changed hands. */
data class MoneyEntry(
    val id: Long,
    val person: String,
    /** In the currency's smallest unit (paise, cents). Always above zero; [way] gives the direction. */
    val amountMinor: Long,
    val way: MoneyWay,
    val date: LocalDate,
    val note: String = "",
    val createdAt: LocalDateTime,
    /** Added by a [MoneyRepeat], not by hand. */
    val auto: Boolean = false,
) {
    /** Above zero when this entry adds to what they owe you. */
    val signed: Long get() = if (way == MoneyWay.GAVE) amountMinor else -amountMinor
}

/** Everything with one person, and where it leaves you. */
data class PersonBalance(
    val name: String,
    /** Above zero: they owe you. Below zero: you owe them. */
    val balanceMinor: Long,
    /** Newest first. */
    val entries: List<MoneyEntry>,
) {
    val owesYou: Boolean get() = balanceMinor > 0
    val youOwe: Boolean get() = balanceMinor < 0
    val settled: Boolean get() = balanceMinor == 0L
    val lastDate: LocalDate get() = entries.first().date
}

/** The two numbers at the top of the Money screen. */
data class MoneyTotals(
    /** Sum of what everyone who owes you owes you. */
    val youGet: Long,
    /** Sum of what you owe everyone you owe. */
    val youOwe: Long,
)

/** Who owes whom: a small ledger, the kind shopkeepers keep in a notebook. */
object Ledger {

    /** "  Riya  " and "riya" are the same person. */
    fun key(name: String): String = name.trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

    /**
     * One balance per person. People with money still open come first, most recent first;
     * settled people go to the end.
     */
    fun people(entries: List<MoneyEntry>): List<PersonBalance> =
        entries.groupBy { key(it.person) }
            .filterKeys { it.isNotEmpty() }
            .map { (_, list) ->
                val newest = list.sortedWith(compareByDescending<MoneyEntry> { it.date }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                PersonBalance(
                    name = newest.first().person.trim().replace(WHITESPACE, " "),
                    balanceMinor = list.sumOf { it.signed },
                    entries = newest,
                )
            }
            .sortedWith(compareBy<PersonBalance> { it.settled }.thenByDescending { it.lastDate }.thenBy { key(it.name) })

    fun totals(entries: List<MoneyEntry>): MoneyTotals {
        val people = people(entries)
        return MoneyTotals(
            youGet = people.filter { it.owesYou }.sumOf { it.balanceMinor },
            youOwe = people.filter { it.youOwe }.sumOf { -it.balanceMinor },
        )
    }

    /** The entry that brings someone back to zero, or null when they already are. */
    fun settleUp(person: PersonBalance): Pair<MoneyWay, Long>? = when {
        person.owesYou -> MoneyWay.GOT to person.balanceMinor
        person.youOwe -> MoneyWay.GAVE to -person.balanceMinor
        else -> null
    }

    /** Names you have used, most recent first, for the suggestions under the name box. */
    fun names(entries: List<MoneyEntry>): List<String> = people(entries).sortedByDescending { it.lastDate }.map { it.name }

    private val WHITESPACE = Regex("\\s+")
}

/** Reading and writing amounts of money. */
object Amount {

    /** A billion of anything is surely a typo. */
    const val MAX_UNITS = 1_000_000_000L

    /**
     * "250", "1,250.5", "₹ 300" or "300.00" in the currency's smallest unit, or null when it is
     * not an amount above zero. Commas and spaces are read as thousands separators, as in India
     * and the US; a dot is the decimal point.
     */
    fun parse(text: String, fractionDigits: Int = 2): Long? {
        if ('-' in text || '\u2212' in text) return null
        val cleaned = text.trim().filterNot { it == ',' || it.isWhitespace() || it == '\'' || it == '_' }
            .dropWhile { !it.isDigit() && it != '.' }
        if (cleaned.isEmpty() || !NUMBER.matches(cleaned)) return null
        val value = runCatching { BigDecimal(cleaned) }.getOrNull() ?: return null
        if (value.scale() > fractionDigits && value.stripTrailingZeros().scale() > fractionDigits) return null
        if (value.signum() <= 0 || value > BigDecimal.valueOf(MAX_UNITS)) return null
        return value.movePointRight(fractionDigits).setScale(0).longValueExact()
    }

    /** "₹1,250" for a whole amount, "₹1,250.50" otherwise. */
    fun format(minor: Long, currency: Currency, locale: Locale): String {
        val digits = currency.defaultFractionDigits.coerceAtLeast(0)
        val format = NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            val whole = minor % pow10(digits) == 0L
            minimumFractionDigits = if (whole) 0 else digits
            maximumFractionDigits = digits
        }
        return format.format(BigDecimal.valueOf(minor, digits))
    }

    /** The text to put back in the amount box when editing: "1250" or "1250.5". */
    fun plain(minor: Long, fractionDigits: Int = 2): String =
        BigDecimal.valueOf(minor, fractionDigits).stripTrailingZeros().toPlainString()

    private fun pow10(n: Int): Long = (1..n).fold(1L) { acc, _ -> acc * 10 }

    private val NUMBER = Regex("""\d*\.?\d*""")
}
