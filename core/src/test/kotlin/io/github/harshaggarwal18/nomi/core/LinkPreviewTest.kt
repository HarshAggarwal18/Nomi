package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewTest {
    @Test
    fun findsLinksInWords() {
        val text = "Watch before exam youtu.be/Tk1Kq2abcd, and (see https://en.wikipedia.org/wiki/Database_(disambiguation)). Also www.amazon.in/dp/B0C."
        assertEquals(
            listOf(
                "https://youtu.be/Tk1Kq2abcd",
                "https://en.wikipedia.org/wiki/Database_(disambiguation)",
                "https://www.amazon.in/dp/B0C",
            ),
            Links.find(text),
        )
        assertEquals(listOf("https://example.com/a"), Links.find("http://example.com/a and http://example.com/a again"))
        assertTrue(Links.find("no links here, just 3.5 kg and e.g. stuff").isEmpty())
    }

    @Test
    fun namesSitesAndYoutubeVideos() {
        assertEquals("youtube.com", Links.site("https://m.youtube.com/watch?v=abc"))
        assertEquals("amazon.in", Links.site("https://www.amazon.in/dp/1"))
        assertEquals("Tk1Kq2abcd", Links.youtubeId("https://youtu.be/Tk1Kq2abcd?si=xyz"))
        assertEquals("Tk1Kq2abcd", Links.youtubeId("https://www.youtube.com/watch?feature=share&v=Tk1Kq2abcd"))
        assertEquals("Tk1Kq2abcd", Links.youtubeId("https://youtube.com/shorts/Tk1Kq2abcd"))
        assertNull(Links.youtubeId("https://www.youtube.com/@channel"))
        assertNull(Links.youtubeId("https://example.com/watch?v=Tk1Kq2abcd"))
    }

    @Test
    fun neverFetchesHomeNetworks() {
        assertTrue(Links.isLocal("https://192.168.1.1/admin"))
        assertTrue(Links.isLocal("https://localhost/x"))
        assertTrue(Links.isLocal("https://10.0.0.5"))
        assertFalse(Links.isLocal("https://moodle.example.ac.in/x"))
    }

    @Test
    fun readsOpenGraphTitleAndPicture() {
        val html = """<html><head>
            <title>Fallback title</title>
            <meta content="boAt Rockerz 450 &amp; more" property="og:title">
            <meta property='og:image' content='/images/I/61u.jpg'>
            <meta property="og:site_name" content="Amazon.in">
            </head><body></body></html>"""
        val p = PagePreview.parse(html, "https://www.amazon.in/dp/B0C")
        assertEquals("boAt Rockerz 450 & more", p.title)
        assertEquals("https://www.amazon.in/images/I/61u.jpg", p.imageUrl)
        assertEquals("Amazon.in", p.site)
    }

    @Test
    fun fallsBackToThePageTitle() {
        val p = PagePreview.parse("<title>\n  Hostel mess form &#8211; GEU\n</title>", "https://forms.gle/abc")
        assertEquals("Hostel mess form – GEU", p.title)
        assertNull(p.imageUrl)
        assertEquals("forms.gle", p.site)
    }

    @Test
    fun youtubeUsesTheVideoThumbnail() {
        val asked = mutableListOf<String>()
        val previewer = Previewer { url, _ ->
            asked += url
            when {
                url.contains("oembed") -> Fetched(url, "application/json", """{"title":"DBMS Normalisation one shot"}""".toByteArray())
                url.contains("ytimg") -> Fetched(url, "image/jpeg", byteArrayOf(1, 2, 3))
                else -> null
            }
        }
        val r = previewer.preview("https://youtu.be/Tk1Kq2abcd")!!
        assertEquals("DBMS Normalisation one shot", r.preview.title)
        assertEquals("https://i.ytimg.com/vi/Tk1Kq2abcd/hqdefault.jpg", r.preview.imageUrl)
        assertEquals(3, r.image!!.size)
        assertTrue(asked.none { it.startsWith("https://youtu.be") })
    }

    @Test
    fun aPageGetsItsPictureAndOfflineGivesNothing() {
        val previewer = Previewer { url, _ ->
            when (url) {
                "https://shop.example.com/p" -> Fetched(url, "text/html; charset=utf-8", """<meta property="og:title" content="Lamp"><meta property="og:image" content="https://cdn.example.com/l.png">""".toByteArray())
                "https://cdn.example.com/l.png" -> Fetched(url, "image/png", byteArrayOf(9))
                else -> null
            }
        }
        val r = previewer.preview("https://shop.example.com/p")!!
        assertEquals("Lamp", r.preview.title)
        assertEquals(1, r.image!!.size)
        assertNull(Previewer { _, _ -> null }.preview("https://shop.example.com/p"))
    }
}
