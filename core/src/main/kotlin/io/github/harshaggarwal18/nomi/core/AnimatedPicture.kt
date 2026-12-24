package io.github.harshaggarwal18.nomi.core

/**
 * Tells a moving picture (an animated GIF or WebP) from a still one by reading its header,
 * without decoding it. A GIF moves if it holds two or more frames; a WebP if its header says so.
 */
object AnimatedPicture {

    enum class Kind { GIF, WEBP }

    /** The kind of moving picture [bytes] holds, or null for a still or unknown picture. */
    fun kind(bytes: ByteArray): Kind? = when {
        gifFrames(bytes) >= 2 -> Kind.GIF
        animatedWebp(bytes) -> Kind.WEBP
        else -> null
    }

    /** Frames in a GIF, counted up to 2; 0 if [b] isn't a GIF. */
    internal fun gifFrames(b: ByteArray): Int {
        if (b.size < 13 || !(b.startsWith("GIF87a") || b.startsWith("GIF89a"))) return 0
        var i = 13
        val packed = b[10].u
        if (packed and 0x80 != 0) i += 3 * (1 shl ((packed and 7) + 1))
        var frames = 0
        while (i < b.size) {
            when (b[i].u) {
                0x21 -> { // extension: label, then sub-blocks
                    i = skipSubBlocks(b, i + 2) ?: return frames
                }
                0x2C -> { // a frame: 9 bytes of placement, maybe its own colours, then the picture
                    if (i + 10 > b.size) return frames
                    val p = b[i + 9].u
                    i += 10
                    if (p and 0x80 != 0) i += 3 * (1 shl ((p and 7) + 1))
                    i = skipSubBlocks(b, i + 1) ?: return frames
                    frames++
                    if (frames >= 2) return frames
                }
                else -> return frames // 0x3B is the end; anything else is damage
            }
        }
        return frames
    }

    /** Index just past the sub-blocks starting at [start], or null if the file ends first. */
    private fun skipSubBlocks(b: ByteArray, start: Int): Int? {
        var i = start
        while (i < b.size) {
            val n = b[i].u
            i += 1 + n
            if (n == 0) return i
        }
        return null
    }

    /** A WebP whose extended header (VP8X) has the animation flag set. */
    internal fun animatedWebp(b: ByteArray): Boolean =
        b.size >= 21 && b.startsWith("RIFF") && b.startsWith("WEBP", 8) && b.startsWith("VP8X", 12) && (b[20].u and 0x02) != 0

    private val Byte.u get() = toInt() and 0xFF

    private fun ByteArray.startsWith(text: String, at: Int = 0): Boolean =
        size >= at + text.length && text.indices.all { this[at + it] == text[it].code.toByte() }
}
