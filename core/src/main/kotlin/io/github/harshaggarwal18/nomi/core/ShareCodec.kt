package io.github.harshaggarwal18.nomi.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.Inflater

/** A thought as it travels in a share link: no id, no dates of its own, never private. */
data class SharedThought(
    val text: String,
    val kind: Kind = Kind.TASK,
    val flavour: Flavour? = null,
    val remindAt: LocalDateTime? = null,
)

/**
 * Turns a few thoughts into a link and back, with no server: the thoughts travel inside the
 * link itself, after the "#", so even the web page the link points to never receives them.
 *
 * Format: `1.` then the JSON `{"v":1,"t":[{"x":text,"k":"T"|"N","f":flavour,"r":time}]}`,
 * compressed with raw deflate and written in URL-safe Base64 without padding.
 * docs/add/index.html reads the same format in the browser.
 */
object ShareCodec {
    const val MAX_THOUGHTS = 10
    const val MAX_TEXT = 500
    const val WEB = "https://harshaggarwal18.github.io/Nomi/add/"
    private const val PREFIX = "1."
    private const val MAX_JSON_BYTES = 64 * 1024

    fun encode(thoughts: List<SharedThought>, withTimes: Boolean): String {
        val items = JSONArray()
        thoughts.take(MAX_THOUGHTS).forEach { t ->
            items.put(
                JSONObject().apply {
                    put("x", t.text.take(MAX_TEXT))
                    put("k", if (t.kind == Kind.NOTE) "N" else "T")
                    t.flavour?.let { put("f", it.name) }
                    if (withTimes) t.remindAt?.let { put("r", it.withSecond(0).withNano(0).toString()) }
                }
            )
        }
        val json = JSONObject().put("v", 1).put("t", items).toString().toByteArray(Charsets.UTF_8)
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setInput(json)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        deflater.end()
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    fun link(payload: String): String = "$WEB#$payload"

    /**
     * The payload of the first Nomi link in [text]: `https://harshaggarwal18.github.io/Nomi/add/#1.…`
     * (with or without the last slash) or `nomi://add?d=1.…`. Null when there is none, so a
     * whole shared message works as well as the bare link.
     */
    fun find(text: String): String? = LINK.find(text)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }

    fun payloadFrom(link: String): String? = find(link)

    /**
     * The thoughts in a payload, at most [MAX_THOUGHTS], or null when it is not something Nomi
     * made. Reminders already in the past are dropped; the thought is kept without one.
     */
    fun decode(payload: String, now: LocalDateTime): List<SharedThought>? = runCatching {
        if (!payload.startsWith(PREFIX)) return null
        val bytes = Base64.getUrlDecoder().decode(payload.removePrefix(PREFIX).trim())
        val inflater = Inflater(true)
        inflater.setInput(bytes)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        while (!inflater.finished()) {
            val n = inflater.inflate(buffer)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_JSON_BYTES) return null
        }
        inflater.end()
        val root = JSONObject(out.toString(Charsets.UTF_8.name()))
        if (root.optInt("v") != 1) return null
        val items = root.getJSONArray("t")
        (0 until minOf(items.length(), MAX_THOUGHTS)).mapNotNull { i ->
            val o = items.optJSONObject(i) ?: return@mapNotNull null
            val text = o.optString("x").trim().take(MAX_TEXT)
            if (text.isEmpty()) return@mapNotNull null
            SharedThought(
                text = text,
                kind = if (o.optString("k") == "N") Kind.NOTE else Kind.TASK,
                flavour = Flavour.entries.firstOrNull { it.name == o.optString("f") },
                remindAt = o.optString("r").takeIf { it.isNotEmpty() }
                    ?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
                    ?.takeIf { it.isAfter(now) },
            )
        }
    }.getOrNull()

    /** What goes into the chat app: the thoughts as plain text, so they read fine without Nomi, then the link. */
    fun message(thoughts: List<SharedThought>, withTimes: Boolean, link: String): String = buildString {
        val n = thoughts.size
        append(if (n == 1) "A thought from my Nomi:" else "$n thoughts from my Nomi:")
        append('\n')
        thoughts.forEach { t ->
            append("\u2022 ").append(t.text.take(MAX_TEXT))
            if (withTimes && t.remindAt != null) append(" (").append(WHEN.format(t.remindAt)).append(')')
            append('\n')
        }
        append('\n').append("Add ").append(if (n == 1) "it" else "them").append(" to your Nomi: ").append(link)
    }

    private val LINK = Regex(
        """https://harshaggarwal18\.github\.io/Nomi/add/?#(1\.[A-Za-z0-9_-]+)|nomi://add/?\?(?:[^\s#]*&)?d=(1\.[A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE,
    )

    private val WHEN = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)
}
