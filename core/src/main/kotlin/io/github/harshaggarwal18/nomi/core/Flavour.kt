package io.github.harshaggarwal18.nomi.core

/**
 * The task flavours. Each one has its own Nomi icon in the app.
 *
 * [strong] words are clear signals ("pay", "call"); [weak] words only hint at a flavour
 * ("phone" can be a call or a thing to buy), so they count for less.
 */
enum class Flavour(val strong: Set<String>, val weak: Set<String> = emptySet()) {
    FOOD(
        strong = setOf("eat", "ate", "cook", "lunch", "dinner", "breakfast", "recipe", "snack", "meal", "tiffin", "bake"),
        weak = setOf("food", "fruit", "milk", "tea", "coffee"),
    ),
    SHOPPING(
        strong = setOf("buy", "bought", "shop", "purchase", "grocery", "groceries", "amazon", "flipkart", "myntra"),
        weak = setOf("order", "charger", "store", "cart", "get"),
    ),
    CALL(
        strong = setOf("call", "ring", "dial", "whatsapp", "facetime"),
        weak = setOf("phone", "text", "message", "msg", "reply"),
    ),
    STUDY(
        strong = setOf(
            "study", "exam", "assignment", "homework", "lecture", "lab", "viva", "revise", "revision",
            "syllabus", "quiz", "chapter", "practical", "semester", "dbms", "dsa",
        ),
        weak = setOf(
            "read", "notes", "class", "project", "submit", "test", "unit", "college", "teacher", "professor",
            "library", "librarian", "textbook",
        ),
    ),
    EXERCISE(
        strong = setOf("gym", "workout", "exercise", "yoga", "jog", "pushup", "pushups", "squat", "squats", "swim", "cardio"),
        weak = setOf("run", "walk", "steps", "cycle", "stretch"),
    ),
    MONEY(
        strong = setOf("pay", "paid", "bill", "rent", "fee", "fees", "emi", "upi", "salary", "refund", "recharge", "budget"),
        weak = setOf("bank", "money", "transfer", "cash", "loan"),
    ),
    TRAVEL(
        strong = setOf("train", "flight", "trip", "travel", "cab", "uber", "ola", "airport", "station", "irctc"),
        // Not "book": "the OS book" is a book, and "book a cab" already has "cab".
        weak = setOf("bus", "ticket", "pack", "visa", "hotel"),
    ),
    SLEEP(
        strong = setOf("sleep", "nap", "bedtime"),
        weak = setOf("bed", "rest", "wake"),
    ),
    HEALTH(
        strong = setOf("doctor", "medicine", "pill", "dentist", "hospital", "clinic", "checkup", "vaccine", "prescription", "pharmacy"),
        weak = setOf("health", "fever", "blood", "dose", "physio"),
    ),
    WORK(
        strong = setOf("meeting", "office", "standup", "deadline", "client", "interview", "internship", "resume"),
        weak = setOf("work", "report", "boss", "team", "email", "mail", "slides"),
    ),
    GIFT(
        strong = setOf("gift", "birthday", "bday", "anniversary"),
        weak = setOf("present", "wrap", "party", "wedding", "surprise"),
    ),
}

/**
 * Guesses a thought's flavour from its words, so the user never has to pick one.
 *
 * Scoring: a strong word is worth 2, a weak word 1, and the very first word gets +1
 * (notes often start with the verb: "Call Mom", "Pay rent"). Ties go to the flavour whose
 * word appears first. No match returns null, and the thought shows a plain Nomi.
 */
object FlavourGuesser {

    fun guess(text: String): Flavour? {
        val words = tokens(text)
        if (words.isEmpty()) return null

        val score = mutableMapOf<Flavour, Int>()
        val firstSeen = mutableMapOf<Flavour, Int>()
        words.forEachIndexed { index, word ->
            for (flavour in Flavour.entries) {
                val points = when {
                    matches(word, flavour.strong) -> 2
                    matches(word, flavour.weak) -> 1
                    else -> 0
                }
                if (points > 0) {
                    score[flavour] = (score[flavour] ?: 0) + points + if (index == 0) 1 else 0
                    firstSeen.putIfAbsent(flavour, index)
                }
            }
        }
        return score.entries
            .sortedWith(compareByDescending<Map.Entry<Flavour, Int>> { it.value }.thenBy { firstSeen[it.key] })
            .firstOrNull()?.key
    }

    internal fun tokens(text: String): List<String> =
        text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }

    private fun matches(word: String, set: Set<String>): Boolean =
        forms(word).any { it in set }

    /**
     * The word plus a few guesses at its base form, a tiny English stemmer:
     * "tickets" -> "ticket", "calling" -> "call", "running" -> "run", "messages" -> "message".
     */
    internal fun forms(word: String): Set<String> {
        val out = linkedSetOf(word)
        for (suffix in listOf("ing", "ed", "es", "s")) {
            if (word.endsWith(suffix) && word.length - suffix.length >= 3) {
                val base = word.dropLast(suffix.length)
                out += base
                // "runn" -> "run", "submitt" -> "submit"
                if (base.length >= 4 && base[base.length - 1] == base[base.length - 2]) out += base.dropLast(1)
            }
        }
        return out
    }
}
