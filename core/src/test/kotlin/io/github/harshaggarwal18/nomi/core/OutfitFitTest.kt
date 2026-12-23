package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutfitFitTest {
    private val eps = 0.001f

    @Test
    fun aSquarePictureFillsMostOfTheSquareInTheMiddle() {
        val b = OutfitFit.place(200, 200, 100f)
        assertEquals(4f, b.left, eps)
        assertEquals(4f, b.top, eps)
        assertEquals(92f, b.width, eps)
        assertEquals(92f, b.height, eps)
    }

    @Test
    fun aWidePictureKeepsItsShape() {
        val b = OutfitFit.place(400, 200, 100f)
        assertEquals(92f, b.width, eps)
        assertEquals(46f, b.height, eps)
        assertEquals(50f, (b.top + b.bottom) / 2, eps)
    }

    @Test
    fun sizeGrowsAboutTheMiddleAndIsClamped() {
        val big = OutfitFit.place(100, 100, 100f, scale = 1.5f)
        assertEquals(138f, big.width, eps)
        assertEquals(50f, (big.left + big.right) / 2, eps)
        assertEquals(OutfitFit.place(100, 100, 100f, scale = 1.6f), OutfitFit.place(100, 100, 100f, scale = 9f))
        assertEquals(OutfitFit.place(100, 100, 100f, scale = 0.4f), OutfitFit.place(100, 100, 100f, scale = 0f))
    }

    @Test
    fun aShiftIsAFractionOfTheSquareAndIsClamped() {
        val moved = OutfitFit.place(100, 100, 200f, dx = 0.25f, dy = -0.1f)
        assertEquals(150f, (moved.left + moved.right) / 2, eps)
        assertEquals(80f, (moved.top + moved.bottom) / 2, eps)
        assertEquals(OutfitFit.place(100, 100, 200f, dx = 0.5f), OutfitFit.place(100, 100, 200f, dx = 3f))
    }

    @Test
    fun emptyEdgesAreTrimmed() {
        // A 10x10 picture with a solid 3x2 block at x 4..6, y 2..3.
        val bounds = OutfitFit.opaqueBounds(10, 10) { x, y -> if (x in 4..6 && y in 2..3) 255 else 0 }
        assertArrayEquals(intArrayOf(4, 2, 7, 4), bounds)
        assertNull(OutfitFit.opaqueBounds(5, 5) { _, _ -> 0 })
        assertArrayEquals(intArrayOf(0, 0, 3, 3), OutfitFit.opaqueBounds(3, 3) { _, _ -> 255 })
    }

    @Test
    fun namesComeFromTheFileWhenTheyMeanSomething() {
        assertEquals("Spider cape", OutfitFit.nameFrom("spider_cape.png"))
        assertEquals("My outfit", OutfitFit.nameFrom("IMG_20261201_1234.jpg"))
        assertEquals("My outfit", OutfitFit.nameFrom("Screenshot_2026.png"))
        assertEquals("My outfit", OutfitFit.nameFrom(null))
        assertEquals("My outfit", OutfitFit.nameFrom("1234.png"))
    }
}
