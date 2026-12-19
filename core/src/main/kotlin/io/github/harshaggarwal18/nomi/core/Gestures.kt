package io.github.harshaggarwal18.nomi.core

/**
 * Spots a "shake" while the user drags Nomi: quick left-right swings.
 *
 * It watches only the horizontal position. A swing counts once the finger has travelled at
 * least [minSwingPx] the other way from the last turning point. When [reversals] turns
 * happen within [windowMs], that is a shake. A slow drag never turns fast enough.
 *
 * This only runs while a finger is on Nomi, so it costs no battery the rest of the time.
 */
class ShakeDetector(
    private val minSwingPx: Float,
    private val reversals: Int = 3,
    private val windowMs: Long = 800,
) {
    private var extreme = 0f
    private var direction = 0 // -1 left, +1 right, 0 not moving yet
    private val turns = ArrayDeque<Long>()
    private var started = false

    fun reset() {
        started = false
        direction = 0
        turns.clear()
    }

    /** Feed one finger position. Returns true the moment a shake is recognised. */
    fun onMove(x: Float, timeMs: Long): Boolean {
        if (!started) {
            started = true
            extreme = x
            return false
        }
        when (direction) {
            0 -> if (kotlin.math.abs(x - extreme) >= minSwingPx) {
                direction = if (x > extreme) 1 else -1
                extreme = x
            }
            1 -> if (x > extreme) extreme = x else if (extreme - x >= minSwingPx) turn(-1, x, timeMs)
            -1 -> if (x < extreme) extreme = x else if (x - extreme >= minSwingPx) turn(1, x, timeMs)
        }
        while (turns.isNotEmpty() && timeMs - turns.first() > windowMs) turns.removeFirst()
        if (turns.size >= reversals) {
            reset()
            return true
        }
        return false
    }

    private fun turn(newDirection: Int, x: Float, timeMs: Long) {
        direction = newDirection
        extreme = x
        turns.addLast(timeMs)
    }
}

/** What a touch on the bubble turned out to be. */
sealed interface BubbleGesture {
    data object Tap : BubbleGesture
    /** Finger held still: start talking to Nomi. Always followed by [HoldEnd] or [HoldCancel]. */
    data object Hold : BubbleGesture
    /** Finger lifted after a [Hold]: stop listening and keep what was said. */
    data object HoldEnd : BubbleGesture
    /** The system took the touch away after a [Hold]: stop listening, keep nothing new. */
    data object HoldCancel : BubbleGesture
    data object Shake : BubbleGesture
    data object DragStart : BubbleGesture
    /** Finger moved while dragging; [dx], [dy] are measured from where the touch started. */
    data class DragMove(val dx: Float, val dy: Float) : BubbleGesture
    data class DragEnd(val dx: Float, val dy: Float) : BubbleGesture
}

/**
 * Turns raw touch events on the bubble into gestures: Tap, Hold, Drag and Shake.
 *
 * - Tap: finger lifts before [holdMs] without moving past [touchSlopPx].
 * - Hold: finger stays still for [holdMs]. The caller schedules a timer and calls [onHoldTimer].
 *   Lifting the finger afterwards gives HoldEnd, so "hold to talk, let go to save" works.
 * - Drag: finger moves past [touchSlopPx]. Shake is only checked during a drag.
 * - Shake: recognised mid-drag; after it, the rest of that touch is ignored, so the caller
 *   can put the bubble back where it was.
 *
 * Pure logic with no Android types, so it can be tested on any computer.
 */
class BubbleGestureClassifier(
    private val touchSlopPx: Float,
    minSwingPx: Float,
    val holdMs: Long = 500,
) {
    private enum class State { IDLE, PRESSED, HOLDING, DRAGGING, DONE }

    private val shake = ShakeDetector(minSwingPx)
    private var state = State.IDLE
    private var startX = 0f
    private var startY = 0f
    private var downAt = 0L

    fun onDown(x: Float, y: Float, timeMs: Long): List<BubbleGesture> {
        state = State.PRESSED
        startX = x
        startY = y
        downAt = timeMs
        shake.reset()
        return emptyList()
    }

    fun onMove(x: Float, y: Float, timeMs: Long): List<BubbleGesture> {
        val dx = x - startX
        val dy = y - startY
        return when (state) {
            State.PRESSED -> {
                if (dx * dx + dy * dy < touchSlopPx * touchSlopPx) return emptyList()
                state = State.DRAGGING
                shake.onMove(startX, downAt)
                if (shake.onMove(x, timeMs)) shook() else listOf(BubbleGesture.DragStart, BubbleGesture.DragMove(dx, dy))
            }
            State.DRAGGING -> if (shake.onMove(x, timeMs)) shook() else listOf(BubbleGesture.DragMove(dx, dy))
            State.IDLE, State.HOLDING, State.DONE -> emptyList()
        }
    }

    fun onUp(x: Float, y: Float, timeMs: Long): List<BubbleGesture> {
        val result = when (state) {
            State.PRESSED -> if (timeMs - downAt < holdMs) listOf(BubbleGesture.Tap) else listOf(BubbleGesture.Hold, BubbleGesture.HoldEnd)
            State.HOLDING -> listOf(BubbleGesture.HoldEnd)
            State.DRAGGING -> listOf(BubbleGesture.DragEnd(x - startX, y - startY))
            State.IDLE, State.DONE -> emptyList()
        }
        state = State.IDLE
        return result
    }

    /** Call this [holdMs] after [onDown]. Fires Hold if the finger is still down and still. */
    fun onHoldTimer(timeMs: Long): List<BubbleGesture> {
        if (state != State.PRESSED || timeMs - downAt < holdMs) return emptyList()
        state = State.HOLDING
        return listOf(BubbleGesture.Hold)
    }

    fun onCancel(): List<BubbleGesture> {
        val result = when (state) {
            State.DRAGGING -> listOf(BubbleGesture.DragEnd(0f, 0f))
            State.HOLDING -> listOf(BubbleGesture.HoldCancel)
            else -> emptyList()
        }
        state = State.IDLE
        return result
    }

    private fun shook(): List<BubbleGesture> {
        state = State.DONE
        return listOf(BubbleGesture.Shake)
    }
}

/** Where the bubble settles after a drag: the nearest side edge, never off screen. */
object EdgeSnap {
    fun targetX(bubbleX: Int, bubbleWidth: Int, screenWidth: Int, marginPx: Int): Int {
        val centre = bubbleX + bubbleWidth / 2
        return if (centre < screenWidth / 2) marginPx else screenWidth - bubbleWidth - marginPx
    }

    fun clampY(bubbleY: Int, bubbleHeight: Int, screenHeight: Int, marginPx: Int): Int =
        bubbleY.coerceIn(marginPx, (screenHeight - bubbleHeight - marginPx).coerceAtLeast(marginPx))
}
