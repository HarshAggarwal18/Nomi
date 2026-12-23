package io.github.harshaggarwal18.nomi.core

/**
 * Where a picture of your own sits inside the buddy's square, so the floating buddy can wear it.
 *
 * The picture first fits the square with a little room around it (like the built-in outfits),
 * keeping its shape. Then the size slider makes it bigger or smaller about the middle, and a
 * drag moves it. Shift is a fraction of the square, so it looks the same at every size.
 */
object OutfitFit {
    const val MIN_SCALE = 0.4f
    const val MAX_SCALE = 1.6f
    const val MAX_SHIFT = 0.5f
    /** How much of the square a picture fills at 100%. */
    const val ROOM = 0.92f

    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
    }

    fun scale(value: Float): Float = value.coerceIn(MIN_SCALE, MAX_SCALE)
    fun shift(value: Float): Float = value.coerceIn(-MAX_SHIFT, MAX_SHIFT)

    /** Where a [w] x [h] picture goes in a square of [size], at [scale] and moved by [dx], [dy]. */
    fun place(w: Int, h: Int, size: Float, scale: Float = 1f, dx: Float = 0f, dy: Float = 0f): Box {
        require(w > 0 && h > 0) { "empty picture" }
        val fit = size * ROOM / maxOf(w, h)
        val k = fit * scale(scale)
        val pw = w * k
        val ph = h * k
        val cx = size / 2f + shift(dx) * size
        val cy = size / 2f + shift(dy) * size
        return Box(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f)
    }

    /**
     * The smallest box holding every pixel that shows, so a picture with lots of empty space
     * around it isn't drawn tiny. [alpha] gives a pixel's alpha, 0 to 255. Null if nothing shows.
     */
    fun opaqueBounds(w: Int, h: Int, threshold: Int = 8, alpha: (x: Int, y: Int) -> Int): IntArray? {
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (alpha(x, y) > threshold) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        return if (right < 0) null else intArrayOf(left, top, right + 1, bottom + 1)
    }

    /** A name for a picked file: its name without the extension, tidied, or [fallback]. */
    fun nameFrom(fileName: String?, fallback: String = "My outfit"): String {
        val base = fileName.orEmpty().substringBeforeLast('.').replace('_', ' ').replace('-', ' ').trim()
            .replace(Regex("\\s+"), " ")
        if (base.isEmpty() || base.all { it.isDigit() || it == ' ' } || base.startsWith("IMG", ignoreCase = true) ||
            base.startsWith("Screenshot", ignoreCase = true)
        ) return fallback
        return base.take(24).replaceFirstChar { it.uppercase() }
    }
}
