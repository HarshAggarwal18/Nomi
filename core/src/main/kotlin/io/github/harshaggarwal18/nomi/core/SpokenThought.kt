package io.github.harshaggarwal18.nomi.core

import java.time.LocalDateTime

/** A thought caught by voice, tidied up and ready to save in one go. */
data class SpokenThought(
    val text: String,
    val flavour: Flavour?,
    val remindAt: LocalDateTime?,
)

/**
 * Turns what was said into a thought. Voice is for the moments when typing is too slow,
 * so Nomi applies what it understands straight away (the list shows it, with Undo):
 *
 * - "Remind me to call Mom at 5pm" becomes "Call Mom at 5pm", reminded today at 5 PM.
 * - Lead-in words people say to an assistant ("remind me to", "note:") are dropped.
 * - The first letter is capitalised; the words themselves are kept as said.
 */
object SpokenThoughtParser {
    private val leadIns = listOf(
        "remind me to ", "remind me ", "remember to ", "don't forget to ", "dont forget to ",
        "i need to ", "i have to ", "note that ", "note ", "nomi ",
    )

    fun parse(raw: String, now: LocalDateTime): SpokenThought? {
        var text = raw.trim().replace(Regex("\\s+"), " ").trimEnd('.', ',', ' ')
        val padded = "$text " // so a bare "remind me to" matches "remind me to "
        leadIns.firstOrNull { padded.lowercase().startsWith(it) }?.let { text = padded.substring(it.length).trim() }
        text = text.trimStart(':', ',', ' ')
        if (text.isEmpty()) return null
        text = text.replaceFirstChar { it.uppercase() }
        return SpokenThought(
            text = text,
            flavour = FlavourGuesser.guess(text),
            remindAt = TimeHintParser.parse(text, now)?.at,
        )
    }
}
