package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PictureThemeTest {
    private val clear = 0x00000000

    private fun picture(vararg parts: Pair<Int, Int>): IntArray = parts.flatMap { (color, count) -> List(count) { color } }.toIntArray()

    private fun hueOf(c: Int) = PictureTheme.hsl(c).first

    private fun near(a: Float, b: Float, within: Float = 12f): Boolean {
        val d = abs(a - b) % 360f
        return minOf(d, 360f - d) <= within
    }

    @Test
    fun theMainColourIsTheBiggestVividOne() {
        val (main, second) = PictureTheme.hues(picture(0xFFE53935.toInt() to 600, 0xFF1E88E5.toInt() to 250, clear to 2000))!!
        assertTrue("main ${main.hue}", near(main.hue, 1f))
        assertTrue("second ${second?.hue}", second != null && near(second.hue, 208f))
    }

    @Test
    fun seeThroughPixelsDoNotCount() {
        val (main, _) = PictureTheme.hues(picture(clear to 5000, 0xFF43A047.toInt() to 300))!!
        assertTrue(near(main.hue, 123f))
    }

    @Test
    fun aGreyPictureHasNoTheme() {
        assertNull(PictureTheme.hues(picture(0xFF808080.toInt() to 500, 0xFFFFFFFF.toInt() to 500, 0xFF101010.toInt() to 500)))
        assertNull(PictureTheme.hues(picture(clear to 100)))
        // A speck of colour on a grey picture is not enough either.
        assertNull(PictureTheme.hues(picture(0xFF808080.toInt() to 2000, 0xFFE53935.toInt() to 10)))
    }

    @Test
    fun thePaletteTakesTheHueButStaysSoft() {
        val c = PictureTheme.from(picture(0xFFE53935.toInt() to 500))!!
        assertTrue(near(hueOf(c.sky), 1f))
        assertTrue(near(hueOf(c.caramel), 1f))
        assertTrue(near(hueOf(c.star), 1f))
        // Tinted, not loud: the page is light, the big card clearly coloured, the button full.
        assertTrue(PictureTheme.hsl(c.mist).third in 0.93f..0.97f)
        assertTrue(PictureTheme.hsl(c.sky).third in 0.82f..0.9f)
        assertTrue(PictureTheme.hsl(c.star).third < PictureTheme.hsl(c.sky).third)
        // No second colour: the second-colour parts use a neighbouring hue.
        assertTrue(near(hueOf(c.laterBg), 321f))
        assertTrue(near(hueOf(c.toggle), 321f))
        assertTrue(near(hueOf(c.chosen), 321f))
    }

    @Test
    fun theSecondColourAnswersTheMain() {
        // Mostly red with a green part: red leads, green goes to switches, choices and reminders.
        val c = PictureTheme.from(picture(0xFFE53935.toInt() to 500, 0xFF2E9E4F.toInt() to 150))!!
        assertTrue(near(hueOf(c.sky), 1f))
        assertTrue(near(hueOf(c.star), 1f))
        listOf(c.toggle, c.chosen, c.laterBg, c.laterInk).forEach { assertTrue(near(hueOf(it), 137f, within = 15f)) }
    }

    @Test
    fun aMutedPictureGivesAMutedPalette() {
        val vivid = PictureTheme.from(picture(0xFFE53935.toInt() to 500))!!
        val muted = PictureTheme.from(picture(0xFFB86B6B.toInt() to 500))!!
        assertTrue(PictureTheme.hsl(muted.sky).second < PictureTheme.hsl(vivid.sky).second)
    }

    /** Every hue, vivid or muted: text stays as readable as in Nomi's own palettes. */
    @Test
    fun everyHueIsReadable() {
        for (h in 0 until 360 step 5) for (s in listOf(0.3f, 0.6f, 1f)) {
            val c = PictureTheme.palette(PictureTheme.Hue(h.toFloat(), s), PictureTheme.Hue(((h + 120) % 360).toFloat(), s))
            val at = "hue $h sat $s"
            assertTrue("$at cocoa on button", PictureTheme.contrast(PictureTheme.COCOA, c.star) >= 7.0)
            assertTrue("$at accent on white", PictureTheme.contrast(c.caramel, PictureTheme.WHITE) >= 5.5)
            assertTrue("$at accent on mist", PictureTheme.contrast(c.caramel, c.mist) >= 4.5)
            assertTrue("$at later ink", PictureTheme.contrast(c.laterInk, c.laterBg) >= 5.0)
            assertTrue("$at muted on sky", PictureTheme.contrast(PictureTheme.MUTED, c.sky) >= 5.5)
            assertTrue("$at muted on mist", PictureTheme.contrast(PictureTheme.MUTED, c.mist) >= 6.0)
            assertTrue("$at cocoa on segment", PictureTheme.contrast(PictureTheme.COCOA, c.segment) >= 10.0)
            assertTrue("$at accent on card", PictureTheme.contrast(c.caramel, c.sky) >= 4.5)
            assertTrue("$at switch on white", PictureTheme.contrast(c.toggle, PictureTheme.WHITE) >= 3.5)
            assertTrue("$at cocoa on chosen", PictureTheme.contrast(PictureTheme.COCOA, c.chosen) >= 9.0)
            assertTrue("$at muted on sheet", PictureTheme.contrast(PictureTheme.MUTED, c.sheet) >= 7.0)
            assertTrue("$at accent on sheet", PictureTheme.contrast(c.caramel, c.sheet) >= 5.0)
        }
    }

    @Test
    fun colourMathsRoundTrips() {
        val c = PictureTheme.color(210f, 0.83f, 0.91f)
        val (h, s, l) = PictureTheme.hsl(c)
        assertEquals(210f, h, 2f)
        assertEquals(0.83f, s, 0.03f)
        assertEquals(0.91f, l, 0.01f)
        assertEquals(21.0, PictureTheme.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertNotNull(PictureTheme.from(picture(0xFF8E24AA.toInt() to 100)))
    }
}
