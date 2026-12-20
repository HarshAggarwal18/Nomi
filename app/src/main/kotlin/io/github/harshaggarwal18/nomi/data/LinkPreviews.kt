package io.github.harshaggarwal18.nomi.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import io.github.harshaggarwal18.nomi.core.Fetched
import io.github.harshaggarwal18.nomi.core.Fetcher
import io.github.harshaggarwal18.nomi.core.Links
import io.github.harshaggarwal18.nomi.core.Previewer
import io.github.harshaggarwal18.nomi.core.Thought
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Link previews like WhatsApp's: the page's title and picture, fetched once by the phone and kept.
 * The text lives in the (encrypted) database and the picture in an encrypted file, so the list
 * shows them offline. Private thoughts never fetch: opening a page tells the website.
 */
class LinkPreviews(
    context: Context,
    private val dao: LinkPreviewDao,
    private val vault: Vault,
    private val scope: CoroutineScope,
    /** Changed only by tests, which never reach the internet. */
    internal var fetcher: Fetcher = WebFetcher,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dir = File(context.filesDir, "previews")
    private val running = HashSet<String>()
    private val gate = Semaphore(2)
    private val pictures = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Every preview kept, by link. */
    val all: StateFlow<Map<String, LinkPreviewEntity>> =
        dao.observe().map { rows -> rows.associateBy { it.url } }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Fetches previews for these thoughts' links, skipping private ones and ones with previews removed. */
    fun want(thoughts: List<Thought>) {
        thoughts.filter { !it.isPrivate && !it.hidePreviews && !it.isDeleted }.flatMap { it.links }.forEach { want(it) }
    }

    /** Fetches [url]'s preview in the background unless it's kept already, or failed a little while ago. */
    fun want(url: String) {
        synchronized(running) { if (!running.add(url)) return }
        scope.launch(Dispatchers.IO) {
            try {
                val kept = dao.get(url)
                val retryAfter = clock() - TimeUnit.HOURS.toMillis(6)
                if (kept != null && (kept.failedAt == null || kept.failedAt > retryAfter)) return@launch
                gate.withPermit { fetchNow(url) }
            } finally {
                synchronized(running) { running.remove(url) }
            }
        }
    }

    /** Fetches and keeps [url]'s preview now. */
    suspend fun fetchNow(url: String) = withContext(Dispatchers.IO) {
        val now = clock()
        val result = runCatching { Previewer(fetcher).preview(url) }.getOrNull()
        if (result == null) {
            // Offline or blocked: keep what we know (the site) and try again later.
            val old = dao.get(url)
            dao.put(old?.copy(failedAt = now) ?: LinkPreviewEntity(url, null, Links.site(url), null, now, failedAt = now))
            return@withContext
        }
        val image = result.image?.let { bytes -> runCatching { savePicture(url, bytes) }.getOrNull() }
        dao.put(LinkPreviewEntity(url, result.preview.title, result.preview.site, image, now, failedAt = null))
    }

    /** The preview's picture, made small, decrypted and decoded. Null if it has none. */
    suspend fun picture(name: String): Bitmap? {
        pictures.get(name)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val plain = vault.openBytes(File(dir, name).readBytes())
                BitmapFactory.decodeByteArray(plain, 0, plain.size)
            }.getOrNull()?.also { pictures.put(name, it) }
        }
    }

    /** Shown right away from memory, if it was drawn before. */
    fun pictureNow(name: String): Bitmap? = pictures.get(name)

    /** Removes previews no thought uses any more, and their pictures. */
    suspend fun cleanUp(thoughts: List<Thought>) = withContext(Dispatchers.IO) {
        val used = thoughts.flatMap { it.links }.toSet()
        val unused = dao.all().filter { it.url !in used }
        if (unused.isNotEmpty()) dao.delete(unused.map { it.url })
        val keep = dao.all().mapNotNull { it.image }.toSet()
        dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    private fun savePicture(url: String, bytes: ByteArray): String? {
        val small = shrink(bytes) ?: return null
        dir.mkdirs()
        val name = sha(url) + ".jpg.nomi"
        val tmp = File(dir, "$name.tmp")
        tmp.writeBytes(vault.sealBytes(small))
        check(tmp.renameTo(File(dir, name)))
        pictures.remove(name)
        return name
    }

    /** A picture at most 480 pixels wide, as JPEG: enough for a card, small to keep. */
    private fun shrink(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 480) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scaled = if (bitmap.width > 480) Bitmap.createScaledBitmap(bitmap, 480, bitmap.height * 480 / bitmap.width, true) else bitmap
        return ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            out.toByteArray()
        }
    }

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
}

/** Fetches pages and pictures over HTTPS only, following a few redirects, never into a home network. */
internal object WebFetcher : Fetcher {
    private const val AGENT = "Mozilla/5.0 (Linux; Android) NomiLinkPreview/1.0 (+https://github.com/HarshAggarwal18/Nomi)"

    override fun get(url: String, maxBytes: Int): Fetched? {
        var next = Links.normalize(url) ?: return null
        repeat(6) {
            if (Links.isLocal(next)) return null
            val c = URL(next).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 8_000
                c.readTimeout = 10_000
                c.setRequestProperty("User-Agent", AGENT)
                c.setRequestProperty("Accept", "text/html,application/xhtml+xml,image/*;q=0.9,*/*;q=0.5")
                c.setRequestProperty("Accept-Language", "en-IN,en;q=0.9,hi;q=0.6")
                val code = c.responseCode
                if (code in 300..399) {
                    val to = c.getHeaderField("Location") ?: return null
                    next = runCatching { URL(URL(next), to).toString() }.getOrNull()?.let(Links::normalize) ?: return null
                    return@repeat
                }
                if (code !in 200..299) return null
                val type = c.contentType.orEmpty().lowercase()
                val body = c.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    while (out.size() < maxBytes) {
                        val n = input.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
                        if (n < 0) break
                        out.write(buf, 0, n)
                    }
                    // A picture cut short is useless; a page cut short still has its head.
                    if (type.startsWith("image/") && input.read() >= 0) return null
                    out.toByteArray()
                }
                return Fetched(next, type, body)
            } catch (_: Exception) {
                return null
            } finally {
                c.disconnect()
            }
        }
        return null
    }
}
