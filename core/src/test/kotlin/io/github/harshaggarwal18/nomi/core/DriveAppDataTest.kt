package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The Drive calls Nomi makes, answered by a pretend Google that records what it was sent. */
class DriveAppDataTest {

    private class FakeGoogle(vararg answers: Pair<Int, String>) : Http {
        val sent = mutableListOf<HttpRequest>()
        private val queue = ArrayDeque(answers.toList())
        override fun send(request: HttpRequest): HttpResponse {
            sent += request
            val (code, body) = queue.removeFirst()
            return HttpResponse(code, body)
        }
    }

    @Test fun `first backup creates the file in the hidden app folder`() {
        val google = FakeGoogle(
            200 to """{"files":[]}""",
            200 to """{"id":"abc","modifiedTime":"2026-12-19T10:00:00Z"}""",
        )
        val file = DriveAppData(google).upload("t0k", """{"app":"Nomi"}""")

        assertEquals("abc", file.id)
        val list = google.sent[0]
        assertEquals("GET", list.method)
        assertTrue(list.url.contains("spaces=appDataFolder"))
        assertEquals("Bearer t0k", list.headers["Authorization"])
        val create = google.sent[1]
        assertEquals("POST", create.method)
        assertTrue(create.url.contains("/upload/drive/v3/files?uploadType=multipart"))
        assertTrue(create.headers["Content-Type"]!!.startsWith("multipart/related; boundary="))
        assertTrue("goes in the hidden folder", create.bodyText.contains(""""parents":["appDataFolder"]"""))
        assertTrue(create.bodyText.contains(""""name":"Nomi backup.json""""))
        assertTrue(create.bodyText.contains("""{"app":"Nomi"}"""))
    }

    @Test fun `later backups replace the same file instead of adding more`() {
        val google = FakeGoogle(
            200 to """{"files":[{"id":"abc","modifiedTime":"2026-12-19T10:00:00Z"}]}""",
            200 to """{"id":"abc","modifiedTime":"2026-12-19T11:00:00Z"}""",
        )
        DriveAppData(google).upload("t0k", "new")

        val update = google.sent[1]
        assertEquals("POST", update.method)
        assertEquals("PATCH", update.headers["X-HTTP-Method-Override"])
        assertTrue(update.url.contains("/upload/drive/v3/files/abc?uploadType=media"))
        assertEquals("new", update.bodyText)
    }

    @Test fun `no backup yet is null, not an error`() {
        assertNull(DriveAppData(FakeGoogle(200 to """{"files":[]}""")).find("t0k"))
    }

    @Test fun `download reads the newest backup`() {
        val google = FakeGoogle(200 to """{"app":"Nomi","thoughts":[]}""")
        val text = DriveAppData(google).download("t0k", DriveFile("abc", null))
        assertEquals("""{"app":"Nomi","thoughts":[]}""", text)
        assertTrue(google.sent[0].url.endsWith("/drive/v3/files/abc?alt=media"))
    }

    @Test fun `an expired token is told apart from other errors`() {
        try {
            DriveAppData(FakeGoogle(401 to "{}")).find("old")
            fail("should throw")
        } catch (e: DriveAppData.Unauthorized) {
            // The app gets a fresh token and tries once more.
        }
    }

    @Test fun `Drive switched off in the Cloud project gives its reason`() {
        val body = """{"error":{"code":403,"message":"Google Drive API has not been used in project 1 before or it is disabled.","errors":[{"reason":"accessNotConfigured"}]}}"""
        try {
            DriveAppData(FakeGoogle(403 to body)).find("t0k")
            fail("should throw")
        } catch (e: DriveAppData.DriveError) {
            assertEquals(403, e.code)
            assertEquals("accessNotConfigured", e.reason)
        }
    }

    @Test fun `the linked account's email comes from userinfo`() {
        val google = FakeGoogle(200 to """{"sub":"1","email":"student@example.com"}""")
        assertEquals("student@example.com", DriveAppData(google).email("t0k"))
        assertTrue(google.sent[0].url.endsWith("/oauth2/v3/userinfo"))
    }
}
