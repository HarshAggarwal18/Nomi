package io.github.harshaggarwal18.nomi.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDateTime

class GeminiTest {
    private class FakeGemini(vararg answers: Pair<Int, String>) : Http {
        val sent = mutableListOf<HttpRequest>()
        private val queue = ArrayDeque(answers.toList())
        override fun send(request: HttpRequest): HttpResponse {
            sent += request
            val (code, body) = queue.removeFirst()
            return HttpResponse(code, body)
        }
    }

    private fun answer(json: String) = JSONObject()
        .put("candidates", org.json.JSONArray().put(JSONObject().put("content", JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", json))))))
        .toString()

    private val now = LocalDateTime.of(2026, 12, 20, 11, 0)

    @Test
    fun voiceNoteSendsTheAudioAndReadsWordsSummaryAndTime() {
        val http = FakeGemini(200 to answer("""{"words":"kal subah 9 baje mummy ko call karna hai train tickets ke baare mein aur Riya ko bhi bolna hai","summary":"Kal subah 9 baje mummy ko train tickets ke liye call","remind_at":"2026-12-21T09:00"}"""))
        val heard = Gemini(http, "k3y").voiceNote(byteArrayOf(1, 2, 3), "audio/aac", now)
        assertTrue(heard.words.startsWith("kal subah 9 baje"))
        assertEquals("Kal subah 9 baje mummy ko train tickets ke liye call", heard.summary)
        assertEquals(LocalDateTime.of(2026, 12, 21, 9, 0), heard.remindAt)
        val req = http.sent.single()
        assertTrue(req.url.endsWith("/models/gemini-flash-latest:generateContent"))
        assertEquals("k3y", req.headers["x-goog-api-key"])
        assertFalse("key never in the address", req.url.contains("k3y"))
        assertTrue(req.bodyText.contains("\"mimeType\":\"audio/aac\""))
        assertTrue(req.bodyText.contains("AQID")) // the audio, base64
    }

    @Test
    fun aTimeInThePastIsIgnored() {
        val http = FakeGemini(200 to answer("""{"words":"call mom","summary":"","remind_at":"2026-12-19T09:00"}"""))
        assertNull(Gemini(http, "k").voiceNote(byteArrayOf(1), "audio/aac", now).remindAt)
    }

    @Test
    fun aMissingModelFallsBackToTheNext() {
        val http = FakeGemini(404 to """{"error":{"message":"not found"}}""", 200 to answer("""{"summary":"Buy milk and bread"}"""))
        assertEquals("Buy milk and bread", Gemini(http, "k").summarize("long text"))
        assertTrue(http.sent[1].url.contains("gemini-2.5-flash"))
    }

    @Test
    fun badKeyAndLimitAreTold() {
        try {
            Gemini(FakeGemini(400 to """{"error":{"message":"API key not valid. Please pass a valid API key."}}"""), "k").summarize("x")
            fail()
        } catch (e: Gemini.BadKey) { }
        try {
            Gemini(FakeGemini(429 to """{"error":{"message":"Resource exhausted"}}"""), "k").summarize("x")
            fail()
        } catch (e: Gemini.Limit) { }
        try {
            Gemini(FakeGemini(403 to "{}"), "k").check()
            fail()
        } catch (e: Gemini.BadKey) { }
    }

    @Test
    fun hinglishSummariesPassTheSafetyCheck() {
        val words = "kal subah 9 baje mummy ko call karna hai train tickets ke baare mein aur Riya ko bhi bolna hai ki paise nahi bheje"
        assertEquals("Call mummy tomorrow 9 am about train tickets; tell Riya paise nahi bheje",
            Summary.pick(words, "Call mummy tomorrow 9 am about train tickets; tell Riya paise nahi bheje"))
        // Dropping the "nahi" flips the meaning: thrown away.
        assertFalse(Summary.safe(words, "Call mummy kal 9 baje; tell Riya paise bheje"))
        // A day that wasn't said: thrown away.
        assertFalse(Summary.safe(words, "Call mummy on Friday 9 baje about tickets, tell Riya nahi"))
    }
}
