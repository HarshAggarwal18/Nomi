package io.github.harshaggarwal18.nomi.core

/**
 * How big the panel's insides are drawn for a given panel size. A panel shrunk for one hand
 * gets smaller text, pictures and spacing too, so it still shows about as much as a full one,
 * instead of the same big words squeezed into less room.
 */
object PanelFit {
    /** The usual height share: at this height and full width, nothing shrinks. */
    const val USUAL_HEIGHT = 0.7f

    /** Never smaller than this, so words stay readable and buttons can still be hit. */
    const val SMALLEST = 0.7f

    /** How much of the panel's shrinking the insides follow (1 would follow it all the way). */
    private const val FOLLOW = 0.75f

    /**
     * [height] and [width] are the panel's shares of the screen (0 to 1). The tighter of the two
     * decides, since text has to fit both ways.
     */
    fun scale(height: Float, width: Float): Float {
        val tightest = minOf(width, height / USUAL_HEIGHT).coerceIn(0f, 1f)
        return (1f - (1f - tightest) * FOLLOW).coerceIn(SMALLEST, 1f)
    }
}
