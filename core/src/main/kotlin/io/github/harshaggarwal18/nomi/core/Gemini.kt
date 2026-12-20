package io.github.harshaggarwal18.nomi.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

/**
 * Google's Gemini API, called with the person's own key (from aistudio.google.com).
 *
 * Two jobs:
 * - [voiceNote]: listens to a recording (English, Hindi or Hinglish) and returns the exact words,
 *   a short summary and, if a time was said, when to remind.
 * - [summarize]: a short summary of typed words.
 *
 * Every summary is checked again by [Summary.pick] before Nomi keeps it, and the full words
 * are always kept, so a wrong summary can never replace what was said.
 */
class Gemini(
    private val http: Http,
    private val key: String,
    private val api: String = "https://generativelanguage.googleapis.com",
    /** Tried in order: the first is Google's alias for its current Flash model. */
    private val models: List<String> = MODELS,
) {
    /** The key was refused (wrong, deleted, or the Gemini API isn't allowed for it). */
    class BadKey(message: String) : IOException(message)

    /** Too many requests for the free tier right now; try again later. */
    class Limit(message: String) : IOException(message)

    /** Any other answer Nomi couldn't use. */
    class GeminiError(val code: Int, message: String) : IOException(message)

    /** What Gemini made of a voice note. [words] is empty if no speech was heard. */
    data class Heard(val words: String, val summary: String?, val remindAt: LocalDateTime?)

    /** True if the key works. Throws [BadKey] if it doesn't, [IOException] with no internet. */
    fun check(): Boolean {
        val r = http.send(HttpRequest("GET", "$api/v1beta/models?pageSize=1", mapOf("x-goog-api-key" to key)))
        if (r.code == 400 || r.code == 401 || r.code == 403) throw BadKey(message(r.body) ?: "The key was refused")
        if (r.code !in 200..299) throw GeminiError(r.code, message(r.body) ?: "Gemini answered ${r.code}")
        return true
    }

    fun voiceNote(audio: ByteArray, mimeType: String, now: LocalDateTime): Heard {
        val parts = JSONArray()
            .put(JSONObject().put("inlineData", JSONObject().put("mimeType", mimeType).put("data", Base64.getEncoder().encodeToString(audio))))
            .put(JSONObject().put("text", voicePrompt(now)))
        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("words", JSONObject().put("type", "STRING"))
                    .put("summary", JSONObject().put("type", "STRING"))
                    .put("remind_at", JSONObject().put("type", "STRING")),
            )
            .put("required", JSONArray().put("words").put("summary").put("remind_at"))
        val out = JSONObject(generate(parts, schema))
        val words = out.optString("words").trim()
        val summary = out.optString("summary").trim().takeIf { it.isNotEmpty() && words.isNotEmpty() }
        val remindAt = out.optString("remind_at").trim().takeIf { it.isNotEmpty() }
            ?.let { runCatching { LocalDateTime.parse(it.take(16)) }.getOrNull() }
            ?.takeIf { it.isAfter(now) }
        return Heard(words, summary, remindAt)
    }

    fun summarize(text: String): String? {
        val parts = JSONArray().put(JSONObject().put("text", textPrompt(text)))
        val schema = JSONObject()
            .put("type", "OBJECT")
            .put("properties", JSONObject().put("summary", JSONObject().put("type", "STRING")))
            .put("required", JSONArray().put("summary"))
        return JSONObject(generate(parts, schema)).optString("summary").trim().takeIf { it.isNotEmpty() }
    }

    /** Sends one request; returns the model's JSON text. Falls back to the next model if one is gone. */
    private fun generate(parts: JSONArray, schema: JSONObject): String {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.1)
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", schema),
            )
            .toString()
            .toByteArray(Charsets.UTF_8)
        var last: IOException = GeminiError(0, "No model answered")
        for (model in models) {
            val r = http.send(
                HttpRequest(
                    "POST",
                    "$api/v1beta/models/$model:generateContent",
                    mapOf("x-goog-api-key" to key, "Content-Type" to "application/json; charset=utf-8"),
                    body,
                ),
            )
            when {
                r.code in 200..299 -> return textOf(r.body)
                r.code == 404 -> last = GeminiError(404, "Model $model isn't available")
                r.code == 429 -> throw Limit(message(r.body) ?: "Gemini's free limit is used up for now")
                r.code == 401 || r.code == 403 -> throw BadKey(message(r.body) ?: "The key was refused")
                r.code == 400 && (message(r.body)?.contains("API key", ignoreCase = true) == true) -> throw BadKey(message(r.body)!!)
                else -> throw GeminiError(r.code, message(r.body) ?: "Gemini answered ${r.code}")
            }
        }
        throw last
    }

    private fun textOf(body: String): String {
        val root = JSONObject(body)
        root.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotEmpty() }?.let {
            throw GeminiError(200, "Gemini declined this ($it)")
        }
        val parts = root.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw GeminiError(200, "Gemini sent no answer")
        val text = (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text").orEmpty() }.trim()
        if (text.isEmpty()) throw GeminiError(200, "Gemini sent an empty answer")
        // Some models wrap JSON in a code fence even when asked not to.
        return text.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    }

    private fun message(body: String): String? =
        runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()?.takeIf { it.isNotBlank() }

    companion object {
        val MODELS = listOf("gemini-flash-latest", "gemini-2.5-flash")

        private val STAMP = DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd HH:mm", Locale.ENGLISH)

        fun voicePrompt(now: LocalDateTime): String = """
            This is a short voice note one person recorded for their own to-do list. They may speak English, Hindi, or Hinglish (Hindi and English mixed).
            Now it is ${STAMP.format(now)} (their local time).

            Return JSON with:
            - "words": exactly what they said, transcribed faithfully. Write Hindi in Roman letters, the way Indians type Hinglish (for example "kal subah 9 baje mummy ko call karna"). Keep English words in English. Do not translate. Do not add, guess or correct anything. Leave out only filler sounds like umm and uh. If there is no speech, return "".
            - "summary": if the words are longer than about 15 words, one short line (two only if needed) that says the same thing, in the same language mix they used. Keep every number, amount, name, place, time, day and every "not"/"nahi"/"mat" exactly. Never add anything they didn't say. Otherwise "".
            - "remind_at": if they gave a time or day for this ("kal 5 baje", "tomorrow at 6", "in 2 hours", "Friday"), the local date and time as YYYY-MM-DDTHH:MM. With a day but no time, use 09:00. "kal" about a plan means tomorrow. If no time was given, "".
        """.trimIndent()

        fun textPrompt(text: String): String = """
            Summarize this note someone wrote for themselves into one short line (two only if it is long). Use the same language mix they used (English, Hindi in Roman letters, or Hinglish). Keep every number, amount, name, place, time, day and every "not"/"nahi"/"mat" exactly. Never add anything that isn't in the note. Return JSON with "summary".

            Note:
            $text
        """.trimIndent()
    }
}
