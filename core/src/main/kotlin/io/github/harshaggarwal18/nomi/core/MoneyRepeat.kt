package io.github.harshaggarwal18.nomi.core

import java.time.LocalDate

/** How often a repeating amount is added. */
enum class RepeatEvery { DAY, WEEK, MONTH }

/**
 * An amount added to someone's balance by itself, again and again: "add ₹100 to what Riya
 * owes me every day". Each time becomes an ordinary [MoneyEntry], so the totals, history,
 * editing and backup all work as for money you add by hand.
 */
data class MoneyRepeat(
    val id: Long,
    val person: String,
    /** In the currency's smallest unit, above zero; [way] gives the direction. */
    val amountMinor: Long,
    val way: MoneyWay,
    val every: RepeatEvery,
    /** The first time it is added. */
    val start: LocalDate,
    /** How many times it has been added so far. */
    val added: Int = 0,
    /** Stop after this many times; null keeps going until you stop it. */
    val times: Int? = null,
    val note: String = "",
    /** You stopped it. What it already added stays. */
    val stopped: Boolean = false,
) {
    /** It ran as many times as it was asked to. */
    val finished: Boolean get() = times != null && added >= times

    val active: Boolean get() = !stopped && !finished
}

object Repeats {
    /** At most this many are added in one go, so a phone left off for years doesn't freeze. */
    const val MOST_AT_ONCE = 400

    /** Longest run you can ask for. */
    const val MOST_TIMES = 1000

    /**
     * The [n]th time, counting from 0 at [MoneyRepeat.start]. Months are counted from the start,
     * so one that starts on the 31st lands on the 30th in short months and goes back to the 31st.
     */
    fun date(repeat: MoneyRepeat, n: Int): LocalDate = when (repeat.every) {
        RepeatEvery.DAY -> repeat.start.plusDays(n.toLong())
        RepeatEvery.WEEK -> repeat.start.plusWeeks(n.toLong())
        RepeatEvery.MONTH -> repeat.start.plusMonths(n.toLong())
    }

    /** The dates not added yet that are due by [today], oldest first. */
    fun due(repeat: MoneyRepeat, today: LocalDate): List<LocalDate> {
        if (!repeat.active) return emptyList()
        val out = mutableListOf<LocalDate>()
        var n = repeat.added
        while (out.size < MOST_AT_ONCE && (repeat.times == null || n < repeat.times)) {
            val d = date(repeat, n)
            if (d.isAfter(today)) break
            out += d
            n++
        }
        return out
    }

    /** When it is added next, or null if it won't be again. */
    fun next(repeat: MoneyRepeat): LocalDate? = if (repeat.active) date(repeat, repeat.added) else null

    /** "every day", "every week", "every month". */
    fun label(every: RepeatEvery): String = when (every) {
        RepeatEvery.DAY -> "every day"
        RepeatEvery.WEEK -> "every week"
        RepeatEvery.MONTH -> "every month"
    }

    /** "Riya" and "riya" with the same amount, direction, rhythm and start are the same repeat. */
    fun key(repeat: MoneyRepeat): List<Any> =
        listOf(Ledger.key(repeat.person), repeat.amountMinor, repeat.way, repeat.every, repeat.start)
}
