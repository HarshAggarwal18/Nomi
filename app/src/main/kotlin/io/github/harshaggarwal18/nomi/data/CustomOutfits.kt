package io.github.harshaggarwal18.nomi.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import android.util.LruCache
import io.github.harshaggarwal18.nomi.core.AnimatedPicture
import io.github.harshaggarwal18.nomi.core.OutfitFit
import io.github.harshaggarwal18.nomi.ui.FittedDrawable
import io.github.harshaggarwal18.nomi.ui.NomiArt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer

/**
 * Outfits made from your own pictures, one shelf for Nomi and one for Poni.
 *
 * The picture is copied in (trimmed of empty edges, at most 512 px) so the original file can
 * go; the copy and the list of names and sizes are both encrypted with the [Vault]'s file key.
 * Size and position are kept apart from the picture, so changing them never loses quality.
 *
 * A moving picture (animated GIF or WebP) is kept whole as well, encrypted, next to a still of
 * its first frame. Its edges are not trimmed, so the still and every frame line up.
 */
class CustomOutfits(private val context: Context, private val vault: Vault) {

    data class Item(
        val id: Int,
        val avatar: Avatar,
        val name: String,
        /** 1 is "fits the bubble", 0.4 to 1.6. */
        val scale: Float = 1f,
        /** Moved right and down, as a fraction of the bubble, -0.5 to 0.5. */
        val dx: Float = 0f,
        val dy: Float = 0f,
        /** A GIF or animated WebP: plays once when tapped or put on. */
        val animated: Boolean = false,
    )

    class Problem(message: String) : Exception(message)

    private val dir = File(context.filesDir, "outfits")
    private val index = File(dir, "outfits.json.nomi")
    private val _all = MutableStateFlow(load())
    val all: StateFlow<List<Item>> = _all.asStateFlow()

    // Kept in memory by size, not count: up to 40 pictures would be too much to keep at once.
    private val pictures = bitmapCache<Int>(12 * 1024 * 1024)
    private val renders = bitmapCache<String>(8 * 1024 * 1024)

    fun forAvatar(avatar: Avatar): List<Item> = _all.value.filter { it.avatar == avatar }
    fun find(id: Int): Item? = _all.value.firstOrNull { it.id == id }

    /** Copies in the picture at [uri] for [avatar]'s shelf. Runs off the main thread. */
    fun add(uri: Uri, avatar: Avatar): Item {
        val cr = context.contentResolver
        val name = runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val bytes = cr.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_FILE_BYTES) throw Problem("That picture is too big. Pick one under 25 MB.")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: throw Problem("Couldn't open that picture.")
        if (AnimatedPicture.kind(bytes) != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (bytes.size > MAX_ANIMATED_BYTES) throw Problem("That GIF is too big. Pick one under 10 MB.")
            val first = decode(bytes) ?: throw Problem("That GIF is damaged, so Nomi can't play it.")
            return addAnimated(bytes, first, avatar, OutfitFit.nameFrom(name, fallback = "My GIF"))
        }
        val bitmap = decode(bytes) ?: throw Problem("That file isn't a picture Nomi can read. Try a PNG.")
        return add(bitmap, avatar, OutfitFit.nameFrom(name))
    }

    /** Adds a moving picture: [bytes] as they were, and [firstFrame] as its still. */
    fun addAnimated(bytes: ByteArray, firstFrame: Bitmap, avatar: Avatar, name: String): Item {
        if (_all.value.size >= MAX_ITEMS) throw Problem("You have $MAX_ITEMS of your own already. Delete one to add another.")
        // Not trimmed: frames can move into the edges the first one leaves empty.
        val still = shrink(firstFrame.copy(Bitmap.Config.ARGB_8888, false) ?: throw Problem("That GIF is damaged, so Nomi can't play it."), KEEP_PX)
        val id = nextId()
        val png = ByteArrayOutputStream().also { still.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        dir.mkdirs()
        File(dir, "$id.anim.nomi").writeBytes(vault.sealBytes(bytes))
        File(dir, "$id.png.nomi").writeBytes(vault.sealBytes(png))
        pictures.put(id, still)
        val item = Item(id, avatar, name.ifBlank { "My GIF" }, animated = true)
        save(_all.value + item)
        return item
    }

    /**
     * The moving picture of [item], sized and placed as you set it, ready to play; null if it
     * is a still one, its file is gone, or the phone is older than Android 9. Runs off the main thread.
     */
    fun animation(item: Item): FittedDrawable? {
        if (!item.animated || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val bytes = animationBytes(item.id) ?: return null
        val drawable = runCatching {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                // Frames are drawn at most this big, which keeps memory small on any GIF.
                val longest = maxOf(info.size.width, info.size.height)
                var sample = 1
                while (longest / (sample * 2) >= KEEP_PX) sample *= 2
                decoder.setTargetSampleSize(sample)
            }
        }.onFailure { Log.w(TAG, "Couldn't play outfit ${item.id}", it) }.getOrNull()
        if (drawable !is AnimatedImageDrawable) return null
        return FittedDrawable(drawable, item.scale, item.dx, item.dy)
    }

    /** The last moving picture opened, kept so tapping again doesn't decrypt it again. */
    private var lastAnimation: Pair<Int, ByteArray>? = null

    private fun animationBytes(id: Int): ByteArray? {
        synchronized(this) { lastAnimation?.takeIf { it.first == id }?.let { return it.second } }
        val file = File(dir, "$id.anim.nomi")
        if (!file.exists()) return null
        val bytes = runCatching { vault.openBytes(file.readBytes()) }
            .onFailure { Log.w(TAG, "Couldn't open outfit $id", it) }.getOrNull() ?: return null
        synchronized(this) { lastAnimation = id to bytes }
        return bytes
    }

    private fun nextId(): Int =
        (_all.value.maxOfOrNull { it.id } ?: (NomiArt.CUSTOM_FIRST - 1)).coerceAtLeast(NomiArt.CUSTOM_FIRST - 1) + 1

    /** Adds a picture already in memory. */
    fun add(bitmap: Bitmap, avatar: Avatar, name: String): Item {
        if (_all.value.size >= MAX_ITEMS) throw Problem("You have $MAX_ITEMS of your own already. Delete one to add another.")
        val picture = prepare(bitmap) ?: throw Problem("That picture is empty: every pixel is see-through.")
        val id = nextId()
        val png = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        dir.mkdirs()
        File(dir, "$id.png.nomi").writeBytes(vault.sealBytes(png))
        pictures.put(id, picture)
        val item = Item(id, avatar, name.ifBlank { "My outfit" })
        save(_all.value + item)
        return item
    }

    /** Saves a new name, size or position. */
    fun update(item: Item) {
        val fixed = item.copy(
            name = item.name.trim().take(24).ifBlank { "My outfit" },
            scale = OutfitFit.scale(item.scale),
            dx = OutfitFit.shift(item.dx),
            dy = OutfitFit.shift(item.dy),
        )
        save(_all.value.map { if (it.id == item.id) fixed else it })
    }

    fun delete(id: Int) {
        File(dir, "$id.png.nomi").delete()
        File(dir, "$id.anim.nomi").delete()
        synchronized(this) { if (lastAnimation?.first == id) lastAnimation = null }
        pictures.remove(id)
        synchronized(themes) { themes.remove(id) }
        renders.snapshot().keys.filter { it.startsWith("$id:") }.forEach { renders.remove(it) }
        save(_all.value.filterNot { it.id == id })
    }

    /** The picture as it was added (trimmed), or null if its file is gone. */
    fun picture(id: Int): Bitmap? {
        pictures.get(id)?.let { return it }
        val file = File(dir, "$id.png.nomi")
        if (!file.exists()) return null
        val bitmap = runCatching {
            val png = vault.openBytes(file.readBytes())
            BitmapFactory.decodeByteArray(png, 0, png.size)
        }.onFailure { Log.w(TAG, "Couldn't open outfit $id", it) }.getOrNull() ?: return null
        pictures.put(id, bitmap)
        return bitmap
    }

    /** The picture placed in a square of [px], as the floating buddy shows it. */
    fun rendered(item: Item, px: Int = RENDER_PX): Bitmap? {
        val key = "${item.id}:$px:${item.scale}:${item.dx}:${item.dy}"
        renders.get(key)?.let { return it }
        val source = picture(item.id) ?: return null
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val b = OutfitFit.place(source.width, source.height, px.toFloat(), item.scale, item.dx, item.dy)
        Canvas(out).drawBitmap(source, null, RectF(b.left, b.top, b.right, b.bottom), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        renders.snapshot().keys.filter { it.startsWith("${item.id}:$px:") }.forEach { renders.remove(it) }
        renders.put(key, out)
        return out
    }

    private val themes = HashMap<Int, io.github.harshaggarwal18.nomi.core.PictureTheme.Colors?>()

    /**
     * Colours for the app taken from your picture [id], or null if it is mostly black, white
     * or grey (or gone). Worked out once per picture from a 64 px copy.
     */
    fun theme(id: Int): io.github.harshaggarwal18.nomi.core.PictureTheme.Colors? {
        synchronized(themes) { if (themes.containsKey(id)) return themes[id] }
        val source = picture(id) ?: return null
        val longest = maxOf(source.width, source.height)
        val k = minOf(1f, 64f / longest)
        val small = Bitmap.createScaledBitmap(source, (source.width * k).toInt().coerceAtLeast(1), (source.height * k).toInt().coerceAtLeast(1), true)
        val px = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
        val colors = io.github.harshaggarwal18.nomi.core.PictureTheme.from(px)
        synchronized(themes) { themes[id] = colors }
        return colors
    }

    /** What [NomiArt] needs to draw the outfit worn now, or null if it isn't one of yours. */
    fun look(avatar: Avatar, outfit: Int): NomiArt.CustomLook? {
        if (outfit < NomiArt.CUSTOM_FIRST) return null
        val item = find(outfit)?.takeIf { it.avatar == avatar } ?: return null
        val picture = rendered(item) ?: return null
        return NomiArt.CustomLook(item.id, item.name, picture, item.animated)
    }

    // ---------- inside ----------

    private fun decode(bytes: ByteArray): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Turns phone photos the right way up, which BitmapFactory doesn't.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                var sample = 1
                while (longest / (sample * 2) >= WORK_PX) sample *= 2
                decoder.setTargetSampleSize(sample)
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= WORK_PX) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.onFailure { Log.w(TAG, "Couldn't read picture", it) }.getOrNull()

    /** Shrinks to at most [WORK_PX], trims see-through edges, then shrinks to at most [KEEP_PX]. */
    private fun prepare(input: Bitmap): Bitmap? {
        var b = shrink(input.copy(Bitmap.Config.ARGB_8888, false) ?: return null, WORK_PX)
        val w = b.width
        val h = b.height
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val box = OutfitFit.opaqueBounds(w, h) { x, y -> px[y * w + x] ushr 24 } ?: return null
        if (box[0] > 0 || box[1] > 0 || box[2] < w || box[3] < h) {
            b = Bitmap.createBitmap(b, box[0], box[1], box[2] - box[0], box[3] - box[1])
        }
        return shrink(b, KEEP_PX)
    }

    private fun shrink(b: Bitmap, max: Int): Bitmap {
        val longest = maxOf(b.width, b.height)
        if (longest <= max) return b
        val k = max.toFloat() / longest
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }

    private fun load(): List<Item> = runCatching {
        if (!index.exists()) return emptyList()
        val json = JSONArray(String(vault.openBytes(index.readBytes()), Charsets.UTF_8))
        (0 until json.length()).mapNotNull { i ->
            val o = json.getJSONObject(i)
            val avatar = runCatching { Avatar.valueOf(o.getString("avatar")) }.getOrNull() ?: return@mapNotNull null
            Item(
                id = o.getInt("id"),
                avatar = avatar,
                name = o.optString("name", "My outfit"),
                scale = OutfitFit.scale(o.optDouble("scale", 1.0).toFloat()),
                dx = OutfitFit.shift(o.optDouble("dx", 0.0).toFloat()),
                dy = OutfitFit.shift(o.optDouble("dy", 0.0).toFloat()),
                animated = o.optBoolean("animated", false),
            )
        }
    }.onFailure { Log.w(TAG, "Couldn't read your outfits", it) }.getOrDefault(emptyList())

    private fun save(items: List<Item>) {
        val json = JSONArray()
        items.forEach {
            json.put(
                JSONObject()
                    .put("id", it.id).put("avatar", it.avatar.name).put("name", it.name)
                    .put("scale", it.scale.toDouble()).put("dx", it.dx.toDouble()).put("dy", it.dy.toDouble())
                    .put("animated", it.animated),
            )
        }
        dir.mkdirs()
        val tmp = File(dir, "outfits.json.nomi.tmp")
        tmp.writeBytes(vault.sealBytes(json.toString().toByteArray(Charsets.UTF_8)))
        if (!tmp.renameTo(index)) {
            index.delete()
            tmp.renameTo(index)
        }
        _all.value = items
    }

    companion object {
        private const val TAG = "NomiOutfits"

        private fun <K : Any> bitmapCache(bytes: Int) = object : LruCache<K, Bitmap>(bytes) {
            override fun sizeOf(key: K, value: Bitmap) = value.byteCount
        }
        const val MAX_ITEMS = 40
        const val MAX_FILE_BYTES = 25 * 1024 * 1024
        const val MAX_ANIMATED_BYTES = 10 * 1024 * 1024
        private const val WORK_PX = 1024
        private const val KEEP_PX = 512
        const val RENDER_PX = 384
    }
}
