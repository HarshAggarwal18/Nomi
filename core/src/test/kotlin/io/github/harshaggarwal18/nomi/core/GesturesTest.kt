package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesTest {

    private fun classifier() = BubbleGestureClassifier(touchSlopPx = 16f, minSwingPx = 40f, holdMs = 500)

    /** Plays a touch: down at the first point, moves through the rest, up at the last. */
    private fun play(c: BubbleGestureClassifier, points: List<Triple<Float, Float, Long>>): List<BubbleGesture> {
        val out = mutableListOf<BubbleGesture>()
        val (x0, y0, t0) = points.first()
        out += c.onDown(x0, y0, t0)
        points.drop(1).forEach { (x, y, t) -> out += c.onMove(x, y, t) }
        val (xn, yn, tn) = points.last()
        out += c.onUp(xn, yn, tn)
        return out
    }

    @Test fun `quick still touch is a tap`() {
        val events = play(classifier(), listOf(Triple(100f, 100f, 0L), Triple(103f, 101f, 80L), Triple(103f, 101f, 150L)))
        assertEquals(listOf(BubbleGesture.Tap), events)
    }

    @Test fun `long still touch is a hold`() {
        val c = classifier()
        c.onDown(100f, 100f, 0L)
        assertEquals(emptyList<BubbleGesture>(), c.onHoldTimer(300L))
        assertEquals(listOf(BubbleGesture.Hold), c.onHoldTimer(500L))
        assertEquals(listOf(BubbleGesture.HoldEnd), c.onUp(100f, 100f, 900L))
    }

    @Test fun `lifting after a hold ends it, for hold to talk`() {
        val c = classifier()
        c.onDown(0f, 0f, 0L)
        assertEquals(listOf(BubbleGesture.Hold), c.onHoldTimer(500L))
        assertEquals(emptyList<BubbleGesture>(), c.onMove(30f, 0f, 700L))
        assertEquals(listOf(BubbleGesture.HoldEnd), c.onUp(30f, 0f, 2_000L))
    }

    @Test fun `a hold the system cancels is reported as cancelled`() {
        val c = classifier()
        c.onDown(0f, 0f, 0L)
        c.onHoldTimer(500L)
        assertEquals(listOf(BubbleGesture.HoldCancel), c.onCancel())
    }

    @Test fun `a late lift with no timer still gives hold then hold end`() {
        val c = classifier()
        c.onDown(0f, 0f, 0L)
        assertEquals(listOf(BubbleGesture.Hold, BubbleGesture.HoldEnd), c.onUp(0f, 0f, 900L))
    }

    @Test fun `hold timer does nothing once dragging`() {
        val c = classifier()
        c.onDown(100f, 100f, 0L)
        c.onMove(200f, 100f, 100L)
        assertEquals(emptyList<BubbleGesture>(), c.onHoldTimer(600L))
    }

    @Test fun `slow drag is a drag, never a shake`() {
        val path = (0..20).map { i -> Triple(100f + i * 20f, 100f + i * 5f, i * 50L) }
        val events = play(classifier(), path)
        assertEquals(BubbleGesture.DragStart, events.first())
        assertTrue(events.last() is BubbleGesture.DragEnd)
        assertFalse(events.contains(BubbleGesture.Shake))
    }

    @Test fun `quick left-right wiggle is a shake`() {
        val xs = listOf(200f, 260f, 190f, 260f, 190f, 260f)
        val path = xs.mapIndexed { i, x -> Triple(x, 300f, i * 90L) }
        val events = play(classifier(), path)
        assertTrue(BubbleGesture.Shake in events)
        // After the shake, the rest of the touch is ignored: no drag end, no tap.
        assertFalse(events.any { it is BubbleGesture.DragEnd })
    }

    @Test fun `slow wiggle spread over seconds is not a shake`() {
        val xs = listOf(200f, 260f, 190f, 260f, 190f, 260f)
        val path = xs.mapIndexed { i, x -> Triple(x, 300f, i * 700L) }
        val events = play(classifier(), path)
        assertFalse(BubbleGesture.Shake in events)
    }

    @Test fun `small jitter below the swing size is not a shake`() {
        val xs = listOf(200f, 220f, 200f, 220f, 200f, 220f, 200f, 220f)
        val path = xs.mapIndexed { i, x -> Triple(x, 300f, i * 50L) }
        val events = play(classifier(), path)
        assertFalse(BubbleGesture.Shake in events)
    }

    @Test fun `snap goes to the nearest edge`() {
        assertEquals(8, EdgeSnap.targetX(bubbleX = 100, bubbleWidth = 64, screenWidth = 1080, marginPx = 8))
        assertEquals(1080 - 64 - 8, EdgeSnap.targetX(bubbleX = 700, bubbleWidth = 64, screenWidth = 1080, marginPx = 8))
        assertEquals(8, EdgeSnap.clampY(bubbleY = -50, bubbleHeight = 64, screenHeight = 2000, marginPx = 8))
        assertEquals(2000 - 64 - 8, EdgeSnap.clampY(bubbleY = 5000, bubbleHeight = 64, screenHeight = 2000, marginPx = 8))
    }

    @Test fun `motion levels decide which moments animate`() {
        assertTrue(Motion.LIVELY.allows(Moment.EATING))
        assertFalse(Motion.CALM.allows(Moment.EATING))
        assertTrue(Motion.CALM.allows(Moment.SAD))
        assertFalse(Motion.STILL.allows(Moment.SAD))
    }
}
