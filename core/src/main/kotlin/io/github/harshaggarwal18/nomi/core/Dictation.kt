package io.github.harshaggarwal18.nomi.core

/**
 * Makes spoken words read like typed ones, on the phone, without changing what was said:
 * capitals at the start of sentences, "I" on its own, and spoken punctuation
 * ("comma", "full stop", "question mark", "new line") turned into the marks.
 */
object Dictation {
    private val spoken = listOf(
        Regex("""\s*\b(?:full stop|period)\b""", RegexOption.IGNORE_CASE) to ".",
        Regex("""\s*\bcomma\b""", RegexOption.IGNORE_CASE) to ",",
        Regex("""\s*\bquestion mark\b""", RegexOption.IGNORE_CASE) to "?",
        Regex("""\s*\bexclamation (?:mark|point)\b""", RegexOption.IGNORE_CASE) to "!",
        Regex("""\s*\b(?:new|next) line\b\s*""", RegexOption.IGNORE_CASE) to "\n",
    )
    private val loneI = Regex("""(?<![\p{L}'’])i(?=(?:['’](?:m|ll|d|ve|re))?(?![\p{L}]))""")
    private val spaceBeforeMark = Regex("""[ \t]+([.,?!])""")
    private val markThenWord = Regex("""([.,?!])(?=\p{L})""")
    private val spaces = Regex("""[ \t]{2,}""")
    private val sentenceStart = Regex("""(^|[.?!]\s+|\n\s*)(\p{Ll})""")
    private val doubled = Regex("""([.,?!])\1+""")

    /** Tidy [text]. Safe to run again on its own output. */
    fun tidy(text: String): String {
        if (text.isBlank()) return text.trim()
        var s = text.trim()
        for ((pattern, mark) in spoken) s = pattern.replace(s, mark)
        s = s.replace(loneI, "I")
        s = spaceBeforeMark.replace(s, "$1")
        s = doubled.replace(s, "$1")
        s = markThenWord.replace(s, "$1 ")
        s = spaces.replace(s, " ")
        s = s.lines().joinToString("\n") { it.trim() }.trim()
        s = sentenceStart.replace(s) { it.groupValues[1] + it.groupValues[2].uppercase() }
        return s
    }

    /** Adds [next] after [sofar], keeping one space (or none after a new line). */
    fun join(sofar: String, next: String): String = when {
        sofar.isBlank() -> next.trim()
        next.isBlank() -> sofar.trimEnd()
        sofar.endsWith("\n") -> sofar + next.trim()
        else -> sofar.trimEnd() + " " + next.trim()
    }
}
