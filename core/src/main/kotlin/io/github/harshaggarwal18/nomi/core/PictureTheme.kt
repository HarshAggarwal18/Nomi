package io.github.harshaggarwal18.nomi.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Colours for the whole app, taken from a picture of your own.
 *
 * The picture's main colour leads: the page, the big card, the buttons, links and dividers.
 * Its second colour (or, if it has none, a neighbouring hue) answers: switches, the chosen
 * option in "Simple | Detailed" style choices, and reminders. Nomi's look stays: cocoa ink,
 * tinted rather than loud surfaces, and text at least as readable as in its own palettes.
 * A muted picture gives a muted app.
 *
 * Colours are ARGB ints, as Android uses.
 */
object PictureTheme {

    /** A colour found in the picture: hue 0..360, saturation 0..1. */
    data class Hue(val hue: Float, val saturation: Float)

    /** The same parts as the app's palette. */
    data class Colors(
        val sky: Int,
        val mist: Int,
        val segment: Int,
        val star: Int,
        val caramel: Int,
        val laterBg: Int,
        val laterInk: Int,
        val line: Int,
        val placeholder: Int,
        /** A switch that is on: the second colour, deep enough to see on white. */
        val toggle: Int,
        /** The chosen option of a few side by side: the second colour, light. */
        val chosen: Int,
        /** The list panel's sheet: the main colour, barely there. */
        val sheet: Int,
    )

    /** Ink colours that stay the same in every palette. */
    const val COCOA = 0xFF2B1A0E.toInt()
    const val MUTED = 0xFF5A4434.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()

    /** The picture's main colour and, if it has one, a second clearly different one. Null: mostly grey. */
    fun hues(pixels: IntArray): Pair<Hue, Hue?>? {
        val bins = DoubleArray(BINS)
        var opaque = 0
        val kept = ArrayList<FloatArray>()
        for (p in pixels) {
            if ((p ushr 24) < 160) continue
            opaque++
            val (h, s, l) = hsl(p)
            if (s < 0.22f || l < 0.12f || l > 0.93f) continue
            // Vivid mid-tones count most; pale and dark ones less.
            val weight = s.toDouble().pow(1.5) * (1.0 - abs(l - 0.5) * 1.4).coerceAtLeast(0.15)
            bins[(h / (360f / BINS)).toInt().coerceIn(0, BINS - 1)] += weight
            kept += floatArrayOf(h, s, weight.toFloat())
        }
        if (opaque == 0) return null
        val score = DoubleArray(BINS) { i -> bins[i] + 0.5 * (bins[(i + 1) % BINS] + bins[(i + BINS - 1) % BINS]) }
        val first = score.indices.maxByOrNull { score[it] } ?: return null
        // Too little colour to theme from.
        if (score[first] < 0.04 * opaque) return null
        val main = meanAround(kept, centre(first)) ?: return null
        val second = score.indices
            .filter { distance(centre(it), main.hue) >= 45f && score[it] >= 0.15 * score[first] }
            .maxByOrNull { score[it] }
            ?.let { meanAround(kept, centre(it)) }
            ?.takeIf { distance(it.hue, main.hue) >= 40f }
        return main to second
    }

    /** The whole palette from the picture's colours, kept soft and readable. */
    fun palette(main: Hue, second: Hue? = null): Colors {
        val h = main.hue
        // A muted picture gives a muted palette, never a loud one.
        val k = (main.saturation / 0.55f).coerceIn(0.5f, 1f)
        val later = second?.hue ?: ((h + 320f) % 360f) // no second colour: a neighbouring hue
        val kl = ((second?.saturation ?: main.saturation) / 0.55f).coerceIn(0.5f, 1f)

        // The main colour: clearly there on every screen, from a light page to a full button.
        var sky = color(h, 0.85f * k, 0.86f)
        val mist = color(h, 0.85f * k, 0.95f)
        val segment = color(h, 0.7f * k, 0.89f)
        var star = color(h, 0.85f * k, 0.70f)
        var caramel = color(h, 0.65f * k, 0.40f)
        // The second colour.
        val laterBg = color(later, 0.6f * kl, 0.88f)
        var laterInk = color(later, 0.6f * kl, 0.28f)
        var toggle = color(later, 0.65f * kl, 0.42f)
        val chosen = color(later, 0.65f * kl, 0.87f)

        // Readable whatever the hue: darken or lighten until the contrast is there.
        sky = lighten(sky, h, 0.85f * k, 0.86f) { contrast(MUTED, it) >= 5.5 }
        star = lighten(star, h, 0.85f * k, 0.70f) { contrast(COCOA, it) >= 7.0 }
        caramel = darken(caramel, h, 0.65f * k, 0.40f) { contrast(it, WHITE) >= 5.5 && contrast(it, mist) >= 5.0 && contrast(it, sky) >= 4.5 }
        laterInk = darken(laterInk, later, 0.6f * kl, 0.28f) { contrast(it, laterBg) >= 5.0 }
        toggle = darken(toggle, later, 0.65f * kl, 0.42f) { contrast(it, WHITE) >= 3.5 && contrast(it, mist) >= 3.0 }
        return Colors(
            sky = sky, mist = mist, segment = segment, star = star, caramel = caramel,
            laterBg = laterBg, laterInk = laterInk,
            line = color(h, 0.55f * k, 0.90f),
            placeholder = color(h, 0.5f * k, 0.88f),
            toggle = toggle,
            chosen = chosen,
            sheet = color(h, 0.8f * k, 0.978f),
        )
    }

    /** Colours from the picture's pixels, or null if it is mostly black, white or grey. */
    fun from(pixels: IntArray): Colors? = hues(pixels)?.let { (main, second) -> palette(main, second) }

    // ---------- colour maths ----------

    /** WCAG contrast ratio of two colours, 1 to 21. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    fun luminance(c: Int): Double {
        fun ch(v: Int): Double {
            val x = v / 255.0
            return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch((c shr 16) and 255) + 0.7152 * ch((c shr 8) and 255) + 0.0722 * ch(c and 255)
    }

    /** Hue 0..360, saturation 0..1, lightness 0..1. */
    fun hsl(c: Int): Triple<Float, Float, Float> {
        val r = ((c shr 16) and 255) / 255f
        val g = ((c shr 8) and 255) / 255f
        val b = (c and 255) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        if (max == min) return Triple(0f, 0f, l)
        val d = max - min
        val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        val h = when (max) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } * 60f
        return Triple(h, s, l)
    }

    fun color(h: Float, s: Float, l: Float): Int {
        val sat = s.coerceIn(0f, 1f)
        val light = l.coerceIn(0f, 1f)
        val q = if (light < 0.5f) light * (1 + sat) else light + sat - light * sat
        val p = 2 * light - q
        fun t(x: Float): Float {
            var v = x
            if (v < 0) v += 1f
            if (v > 1) v -= 1f
            return when {
                v < 1f / 6 -> p + (q - p) * 6 * v
                v < 1f / 2 -> q
                v < 2f / 3 -> p + (q - p) * (2f / 3 - v) * 6
                else -> p
            }
        }
        val hh = ((h % 360f) + 360f) % 360f / 360f
        val r = (t(hh + 1f / 3) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val g = (t(hh) * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b = (t(hh - 1f / 3) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    // ---------- inside ----------

    private const val BINS = 36

    private fun centre(bin: Int) = (bin + 0.5f) * (360f / BINS)

    private fun distance(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    /** Weighted average hue and saturation of the colours within 20 degrees of [around]. */
    private fun meanAround(kept: List<FloatArray>, around: Float): Hue? {
        var x = 0.0
        var y = 0.0
        var sat = 0.0
        var w = 0.0
        for ((h, s, weight) in kept) {
            if (distance(h, around) > 20f) continue
            val rad = Math.toRadians(h.toDouble())
            x += cos(rad) * weight
            y += sin(rad) * weight
            sat += s * weight
            w += weight
        }
        if (w == 0.0) return null
        val hue = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
        return Hue(hue, (sat / w).toFloat())
    }

    private operator fun FloatArray.component1() = this[0]
    private operator fun FloatArray.component2() = this[1]
    private operator fun FloatArray.component3() = this[2]

    private inline fun darken(start: Int, h: Float, s: Float, l: Float, ok: (Int) -> Boolean): Int {
        var light = l
        var c = start
        while (!ok(c) && light > 0.05f) {
            light -= 0.02f
            c = color(h, s, light)
        }
        return c
    }

    private inline fun lighten(start: Int, h: Float, s: Float, l: Float, ok: (Int) -> Boolean): Int {
        var light = l
        var c = start
        while (!ok(c) && light < 0.95f) {
            light += 0.02f
            c = color(h, s, light)
        }
        return c
    }
}
