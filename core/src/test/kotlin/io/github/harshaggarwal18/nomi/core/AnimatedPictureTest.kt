package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnimatedPictureTest {

    /** A tiny GIF with [frames] frames of 1x1 (the picture data need not be valid to be counted). */
    private fun gif(frames: Int, globalColours: Boolean = true, localColours: Boolean = false): ByteArray {
        val out = mutableListOf<Int>()
        "GIF89a".forEach { out += it.code }
        out += listOf(1, 0, 1, 0, if (globalColours) 0x80 else 0, 0, 0)
        if (globalColours) repeat(6) { out += 0 }
        // A looping extension, as animated GIFs have.
        out += listOf(0x21, 0xFF, 11); "NETSCAPE2.0".forEach { out += it.code }; out += listOf(3, 1, 0, 0, 0)
        repeat(frames) {
            out += listOf(0x21, 0xF9, 4, 0, 10, 0, 0, 0) // frame delay
            out += listOf(0x2C, 0, 0, 0, 0, 1, 0, 1, 0, if (localColours) 0x80 else 0)
            if (localColours) repeat(6) { out += 0 }
            out += listOf(2, 2, 0x4C, 0x01, 0)
        }
        out += 0x3B
        return ByteArray(out.size) { out[it].toByte() }
    }

    @Test
    fun countsGifFrames() {
        assertNull(AnimatedPicture.kind(gif(1)))
        assertEquals(AnimatedPicture.Kind.GIF, AnimatedPicture.kind(gif(2)))
        assertEquals(AnimatedPicture.Kind.GIF, AnimatedPicture.kind(gif(5, globalColours = false, localColours = true)))
        assertEquals(1, AnimatedPicture.gifFrames(gif(1)))
    }

    @Test
    fun damagedOrCutShortGifIsStill() {
        val two = gif(2)
        // Cut off in the middle of the second frame: only one whole frame.
        assertNull(AnimatedPicture.kind(two.copyOf(two.size - 4)))
        assertNull(AnimatedPicture.kind(byteArrayOf()))
        assertNull(AnimatedPicture.kind("GIF89a".toByteArray()))
    }

    @Test
    fun readsWebpAnimationFlag() {
        fun webp(flags: Int): ByteArray {
            val b = ByteArray(30)
            "RIFF".toByteArray().copyInto(b, 0)
            "WEBP".toByteArray().copyInto(b, 8)
            "VP8X".toByteArray().copyInto(b, 12)
            b[20] = flags.toByte()
            return b
        }
        assertEquals(AnimatedPicture.Kind.WEBP, AnimatedPicture.kind(webp(0x02)))
        assertEquals(AnimatedPicture.Kind.WEBP, AnimatedPicture.kind(webp(0x12)))
        assertNull(AnimatedPicture.kind(webp(0x10))) // see-through but still
    }

    @Test
    fun pngIsStill() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0, 0, 13)
        assertNull(AnimatedPicture.kind(png))
    }
}
