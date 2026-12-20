package io.github.harshaggarwal18.nomi.core

/**
 * A short summary over a long thought, made carefully so it never changes what you meant.
 *
 * Two ways to get one:
 * - The phone's own AI (where the phone has it) writes a one- or two-line summary. Before it is
 *   shown, [Summary.safe] checks it against your words: every number, name, day and "not" must
 *   still be there, and nothing new may appear. A summary that fails is thrown away.
 * - Otherwise, [Summary.tidy] only removes filler ("umm", "you know", "so basically") and
 *   repeated words. It never adds or rewords anything.
 *
 * Your full words are always kept; the summary only sits above them.
 */
object Summary {
    /** Short thoughts are already their own summary. */
    fun worthIt(text: String): Boolean {
        val words = text.trim().split(WHITESPACE).count { it.isNotEmpty() }
        return words >= 16 || text.trim().length >= 100
    }

    /** The summary to keep for [original]: the AI's if it is safe, else the tidied words if they're shorter, else none. */
    fun pick(original: String, ai: String?): String? {
        val text = original.trim()
        if (!worthIt(text)) return null
        val fromAi = ai?.let(::clean)?.takeIf { it.isNotEmpty() && safe(text, it) }
        if (fromAi != null) return fromAi
        val tidy = tidy(text)
        // Only worth showing if it reads noticeably cleaner.
        return tidy.takeIf { it.length <= text.length * 0.9 && it.isNotBlank() }
    }

    /** The AI's answer as one or two plain lines: no bullets, no labels. */
    fun clean(raw: String): String = raw
        .lines()
        .map { it.trim().removePrefix("•").removePrefix("*").removePrefix("-").trim() }
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("\n") { line -> line.replaceFirstChar { it.uppercaseChar() } }

    /**
     * Whether [summary] says nothing that [original] doesn't. Strict on purpose: when in doubt,
     * no summary is better than a wrong one.
     */
    fun safe(original: String, summary: String): Boolean {
        if (summary.isBlank() || summary.length >= original.length * 0.9) return false
        val words = original.lowercase().split(NOT_WORD).filter { it.isNotEmpty() }.toSet()
        val all = original.lowercase()

        // Numbers, amounts and times: each must be in your words.
        if (NUMBER.findAll(summary).any { it.value !in all }) return false

        // Days, months and "today"/"tomorrow": the AI must not move a date.
        val sumWords = summary.lowercase().split(NOT_WORD).filter { it.isNotEmpty() }
        if (sumWords.any { it in WHEN_WORDS && it !in words && SAME_WHEN[it].orEmpty().none { same -> same in words } }) return false

        // Names and places: a capitalised word mid-sentence must be one you said.
        val names = Regex("""(?<![.!?\n]\s)(?<!^)(?<!\n)\b\p{Lu}[\p{L}'’]+""").findAll(summary.trim()).map { it.value.lowercase() }
        if (names.any { it !in words && it.trimEnd('s', '’', '\'') !in words }) return false

        // "Don't", "not", "never": a summary must not flip what you meant.
        val saidNo = words.any { it in NEGATIONS } || all.contains("n't") || all.contains("n’t")
        val sumLower = summary.lowercase()
        val sumNo = sumWords.any { it in NEGATIONS } || sumLower.contains("n't") || sumLower.contains("n’t")
        if (saidNo != sumNo) return false

        return true
    }

    /** Your words with filler and stutters taken out. Nothing is added or reworded. */
    fun tidy(text: String): String {
        var s = " " + text.trim().replace(WHITESPACE, " ") + " "
        for (f in FILLERS) s = s.replace(Regex("""(?i)(^|[\s,.;])$f(?=[\s,.;!?]|$)[,]?"""), "$1")
        // "the the", "I I": a word said twice in a row.
        s = s.replace(Regex("""(?i)\b(\p{L}+)(\s+\1\b)+"""), "$1")
        s = s.replace(Regex("""\s+([,.;!?])"""), "$1")
            .replace(Regex("""([,;])\s*([,;.!?])"""), "$2")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .trimStart(',', ';', '.', ' ')
        return s.replaceFirstChar { it.uppercaseChar() }
    }

    private val WHITESPACE = Regex("""\s+""")
    private val NOT_WORD = Regex("""[^\p{L}\p{N}']+""")
    private val NUMBER = Regex("""\d+(?:[:.,]\d+)*""")

    private val FILLERS = listOf(
        "umm+", "um+", "uhh+", "uh+", "uhm+", "hmm+", "erm+", "er",
        "you know", "i mean", "so basically", "basically", "like,", "okay so", "ok so", "so yeah", "yeah so",
    )

    private val NEGATIONS = setOf(
        "not", "no", "never", "don't", "dont", "doesn't", "didn't", "won't", "can't", "cannot", "nothing", "nobody", "without",
        // Hinglish
        "nahi", "nahin", "nai", "mat", "kabhi", "bina",
    )

    /**
     * Hinglish and English words for the same time, so a summary may say "tomorrow" for "kal"
     * (or keep "kal") without being thrown away. A summary still may not invent a day.
     */
    private val SAME_WHEN: Map<String, Set<String>> = mapOf(
        "today" to setOf("aaj", "aj"), "aaj" to setOf("today"), "aj" to setOf("today"),
        "tomorrow" to setOf("kal"), "yesterday" to setOf("kal"), "kal" to setOf("tomorrow", "yesterday"),
        "parso" to setOf(), "tonight" to setOf("raat"),
        "morning" to setOf("subah", "savere"), "subah" to setOf("morning"),
        "evening" to setOf("shaam", "sham"), "shaam" to setOf("evening"), "sham" to setOf("evening"),
        "night" to setOf("raat"), "raat" to setOf("night", "tonight"),
        "afternoon" to setOf("dopahar", "dopehar"), "dopahar" to setOf("afternoon"),
        "am" to setOf("baje", "subah"), "pm" to setOf("baje", "shaam", "sham", "raat", "dopahar"),
        "baje" to setOf("am", "pm"),
        "monday" to setOf("somvar"), "tuesday" to setOf("mangalvar"), "wednesday" to setOf("budhvar"),
        "thursday" to setOf("guruvar"), "friday" to setOf("shukravar"), "saturday" to setOf("shanivar"), "sunday" to setOf("ravivar", "itvaar"),
    )

    private val WHEN_WORDS = setOf(
        "today", "tonight", "tomorrow", "yesterday", "morning", "evening", "afternoon", "weekend", "week", "month", "year",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
        "am", "pm", "noon", "midnight",
        "aaj", "aj", "kal", "parso", "subah", "shaam", "sham", "raat", "dopahar", "baje",
        "somvar", "mangalvar", "budhvar", "guruvar", "shukravar", "shanivar", "ravivar",
    )
}
