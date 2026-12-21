package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun comparesVersionsByNumberNotByText() {
        assertTrue(Updates.isNewer("v1.0.1", "1.0.0"))
        assertTrue(Updates.isNewer("1.10.0", "1.9.9"))
        assertTrue(Updates.isNewer("2", "1.9"))
        assertFalse(Updates.isNewer("1.0.0", "1.0.0"))
        assertFalse(Updates.isNewer("v1.0", "1.0.0"))
        assertFalse(Updates.isNewer("0.10.0", "1.0.0"))
        assertFalse(Updates.isNewer("nonsense", "1.0.0"))
        assertFalse(Updates.isNewer("1.0.1", "not a version"))
    }

    private fun reply(tag: String, url: String, pre: Boolean = false) = """
        {"tag_name":"$tag","prerelease":$pre,"draft":false,
         "html_url":"https://github.com/HarshAggarwal18/Nomi/releases/tag/$tag",
         "assets":[{"name":"x.apk.sha256","browser_download_url":"$url.sha256"},
                   {"name":"x.apk","browser_download_url":"$url"}]}
    """.trimIndent()

    @Test
    fun findsTheApkOfTheLatestRelease() {
        val apk = "https://github.com/HarshAggarwal18/Nomi/releases/download/v1.0.1/Nomi-v1.0.1.apk"
        val r = Updates.parseLatest(reply("v1.0.1", apk))!!
        assertEquals("1.0.1", r.version)
        assertEquals(apk, r.apkUrl)
        assertEquals("https://github.com/HarshAggarwal18/Nomi/releases/tag/v1.0.1", r.pageUrl)
    }

    @Test
    fun neverTrustsLinksOutsideThisRepo() {
        val r = Updates.parseLatest(reply("v1.0.1", "https://evil.example/Nomi.apk"))!!
        assertNull(r.apkUrl)
        val other = Updates.parseLatest(reply("v1.0.1", "https://github.com/someone/Nomi/releases/download/v1.0.1/Nomi.apk"))!!
        assertNull(other.apkUrl)
    }

    @Test
    fun ignoresPreReleasesAndBrokenReplies() {
        assertNull(Updates.parseLatest(reply("v2.0.0", "https://github.com/HarshAggarwal18/Nomi/releases/download/v2.0.0/a.apk", pre = true)))
        assertNull(Updates.parseLatest("<html>rate limited</html>"))
        assertNull(Updates.parseLatest("""{"message":"Not Found"}"""))
    }
}
