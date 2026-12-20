package io.github.harshaggarwal18.nomi.core

import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder

/** What a link looks like in the list: its title, its site and the address of its picture. */
data class LinkPreview(
    val url: String,
    val title: String?,
    val site: String,
    val imageUrl: String?,
)

/** Finding links in words, and naming their site. */
object Links {
    // A link starts with http(s)://, www. or a known short host, and runs until a space.
    private val FIND = Regex(
        """(?i)\b((?:https?://|www\.)[^\s<>"']+|(?:youtu\.be|wa\.me|t\.me|bit\.ly|forms\.gle|maps\.app\.goo\.gl|amzn\.to|amzn\.in)/[^\s<>"']+)""",
    )
    private const val TRAILING = ".,;:!?)]}'\"…"

    /** Every link in [text], in order, without repeats, each made a full https:// address. */
    fun find(text: String): List<String> =
        FIND.findAll(text)
            .map { m ->
                var raw = m.value
                // A closing bracket belongs to the link only if the link opened one.
                while (raw.isNotEmpty() && raw.last() in TRAILING && !(raw.last() == ')' && raw.count { it == '(' } >= raw.count { it == ')' })) {
                    raw = raw.dropLast(1)
                }
                normalize(raw)
            }
            .filterNotNull()
            .distinct()
            .toList()

    /** A full https address, or null if it isn't a usable web link. */
    fun normalize(raw: String): String? {
        val withScheme = when {
            raw.startsWith("https://", ignoreCase = true) -> raw
            // Android won't open plain-http pages for apps, so ask for the https one.
            raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.substring(7)
            else -> "https://$raw"
        }
        val host = hostOf(withScheme) ?: return null
        if (!host.contains('.') || host.endsWith('.')) return null
        return withScheme
    }

    fun hostOf(url: String): String? = runCatching { URI(url).host?.lowercase() }.getOrNull()

    /** The site as people say it: "youtube.com", "amazon.in". */
    fun site(url: String): String {
        val host = hostOf(url) ?: return url
        return host.removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
    }

    /** The YouTube video id in [url], if it is a YouTube video link. */
    fun youtubeId(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val path = uri.path.orEmpty()
        val id = when {
            host == "youtu.be" -> path.trim('/').substringBefore('/')
            host == "youtube.com" || host == "music.youtube.com" -> when {
                path == "/watch" -> query(uri.rawQuery, "v")
                path.startsWith("/shorts/") || path.startsWith("/live/") || path.startsWith("/embed/") -> path.split('/').getOrNull(2)
                else -> null
            }
            else -> null
        }
        return id?.takeIf { YT_ID.matches(it) }
    }

    private val YT_ID = Regex("[A-Za-z0-9_-]{6,20}")

    private fun query(raw: String?, name: String): String? =
        raw?.split('&')?.firstOrNull { it.substringBefore('=') == name }?.substringAfter('=', "")?.takeIf { it.isNotEmpty() }

    /** Whether the address points into this phone or a home network, which Nomi never fetches. */
    fun isLocal(url: String): Boolean {
        val host = hostOf(url) ?: return true
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".internal")) return true
        val ip4 = host.split('.').mapNotNull { it.toIntOrNull() }
        if (ip4.size == 4 && host.count { it == '.' } == 3) {
            val (a, b) = ip4
            return a == 10 || a == 127 || a == 0 || (a == 169 && b == 254) || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 100 && b in 64..127)
        }
        return host.startsWith("[")
    }
}

/** Reads a web page's preview: the same title and picture WhatsApp and others show. */
object PagePreview {
    private val META = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("""([a-zA-Z_:.-]+)\s*=\s*("([^"]*)"|'([^']*)'|([^\s"'>]+))""")
    private val TITLE = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
    private val LINK = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE)

    fun parse(html: String, pageUrl: String): LinkPreview {
        val metas = HashMap<String, String>()
        META.findAll(html).forEach { tag ->
            val attrs = attrs(tag.value)
            val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])?.lowercase() ?: return@forEach
            val content = attrs["content"] ?: return@forEach
            metas.putIfAbsent(key, content)
        }
        val title = listOf("og:title", "twitter:title", "title").firstNotNullOfOrNull { metas[it] }
            ?: TITLE.find(html)?.groupValues?.get(1)
        val image = listOf("og:image:secure_url", "og:image", "og:image:url", "twitter:image", "twitter:image:src", "image", "thumbnailurl")
            .firstNotNullOfOrNull { metas[it]?.takeIf { v -> v.isNotBlank() } }
            ?: LINK.findAll(html).map { attrs(it.value) }.firstOrNull { it["rel"]?.lowercase() == "image_src" }?.get("href")
        val site = metas["og:site_name"]?.let(::clean)?.takeIf { it.length in 1..40 }
        return LinkPreview(
            url = pageUrl,
            title = title?.let(::clean)?.takeIf { it.isNotEmpty() }?.take(200),
            site = site ?: Links.site(pageUrl),
            imageUrl = image?.let { resolve(pageUrl, decode(it.trim())) },
        )
    }

    private fun attrs(tag: String): Map<String, String> =
        ATTR.findAll(tag).associate { m ->
            m.groupValues[1].lowercase() to (m.groups[3]?.value ?: m.groups[4]?.value ?: m.groups[5]?.value ?: "")
        }

    private fun clean(s: String): String = decode(s).replace(Regex("\\s+"), " ").trim()

    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp|#39);")
    fun decode(s: String): String = ENTITY.replace(s) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos", "#39" -> "'"
            "nbsp" -> " "
            else -> {
                val code = if (e.startsWith("#x")) e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()
                code?.takeIf { Character.isValidCodePoint(it) }?.let { String(Character.toChars(it)) } ?: m.value
            }
        }
    }

    /** Makes a picture address that may be relative ("/img/a.jpg") into a full https one. */
    fun resolve(pageUrl: String, ref: String): String? {
        if (ref.isEmpty() || ref.startsWith("data:", ignoreCase = true)) return null
        val full = runCatching { URI(pageUrl).resolve(ref.replace(" ", "%20")).toString() }.getOrNull() ?: return null
        return Links.normalize(full)
    }
}

/** A downloaded page or picture. */
class Fetched(val url: String, val contentType: String, val bytes: ByteArray)

/** Fetches one address, following redirects, reading at most [maxBytes]. Null when it can't. */
fun interface Fetcher {
    fun get(url: String, maxBytes: Int): Fetched?
}

/** Makes a link's preview, and fetches its picture. */
class Previewer(private val fetch: Fetcher) {
    class Result(val preview: LinkPreview, val image: ByteArray?)

    /** Null when the page can't be read at all (offline, blocked): try again later. */
    fun preview(url: String): Result? {
        if (Links.isLocal(url)) return Result(LinkPreview(url, null, Links.site(url), null), null)
        Links.youtubeId(url)?.let { id -> return youtube(url, id) }
        val page = fetch.get(url, MAX_PAGE) ?: return null
        val preview = if (page.contentType.startsWith("image/")) {
            return Result(LinkPreview(url, null, Links.site(page.url), page.url), page.bytes.takeIf { it.size <= MAX_IMAGE })
        } else if (page.contentType.contains("html") || page.contentType.isEmpty()) {
            PagePreview.parse(page.bytes.toString(charsetOf(page)), page.url).copy(url = url)
        } else {
            // A PDF, a file: no picture to show, the site name is enough.
            LinkPreview(url, page.url.substringAfterLast('/').substringBefore('?').takeIf { it.isNotBlank() }, Links.site(page.url), null)
        }
        val image = preview.imageUrl?.takeUnless { Links.isLocal(it) }?.let { fetch.get(it, MAX_IMAGE) }
            ?.takeIf { it.contentType.startsWith("image/") || it.contentType.isEmpty() }?.bytes
        return Result(preview, image)
    }

    private fun youtube(url: String, id: String): Result? {
        val oembed = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8")
        val title = fetch.get(oembed, 64 * 1024)?.let { runCatching { JSONObject(it.bytes.toString(Charsets.UTF_8)).optString("title") }.getOrNull() }
        val imageUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        val image = fetch.get(imageUrl, MAX_IMAGE)?.bytes
        if (title == null && image == null) return null
        return Result(LinkPreview(url, title?.takeIf { it.isNotBlank() }, "youtube.com", imageUrl), image)
    }

    private fun charsetOf(page: Fetched): java.nio.charset.Charset {
        val fromHeader = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(page.contentType)?.groupValues?.get(1)
        val fromPage = fromHeader ?: Regex("""<meta[^>]+charset=["']?([\w-]+)""", RegexOption.IGNORE_CASE)
            .find(String(page.bytes, 0, minOf(page.bytes.size, 2048), Charsets.ISO_8859_1))?.groupValues?.get(1)
        return fromPage?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8
    }

    companion object {
        const val MAX_PAGE = 768 * 1024
        const val MAX_IMAGE = 3 * 1024 * 1024
    }
}
