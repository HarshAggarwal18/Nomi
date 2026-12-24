package io.github.harshaggarwal18.nomi.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import io.github.harshaggarwal18.nomi.core.OutfitFit

/**
 * A moving picture of your own (a GIF), sized and placed in the buddy's square the same way
 * as a still one: every frame gets the size and position you chose.
 */
class FittedDrawable(
    val inner: Drawable,
    var scale: Float,
    var dx: Float,
    var dy: Float,
) : Drawable(), Drawable.Callback {

    init {
        inner.callback = this
    }

    /** The animation inside, on Android 9 and newer. */
    val animation: AnimatedImageDrawable?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) inner as? AnimatedImageDrawable else null

    fun fit(scale: Float, dx: Float, dy: Float) {
        this.scale = scale
        this.dx = dx
        this.dy = dy
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val side = minOf(b.width(), b.height()).toFloat()
        if (side <= 0f) return
        val w = inner.intrinsicWidth.takeIf { it > 0 } ?: return
        val h = inner.intrinsicHeight.takeIf { it > 0 } ?: return
        val left = b.left + (b.width() - side) / 2f
        val top = b.top + (b.height() - side) / 2f
        val box = OutfitFit.place(w, h, side, scale, dx, dy)
        canvas.save()
        canvas.clipRect(left, top, left + side, top + side)
        inner.setBounds(
            (left + box.left).toInt(), (top + box.top).toInt(),
            (left + box.right).toInt(), (top + box.bottom).toInt(),
        )
        inner.draw(canvas)
        canvas.restore()
    }

    override fun getIntrinsicWidth() = SIDE
    override fun getIntrinsicHeight() = SIDE
    override fun setAlpha(alpha: Int) {
        inner.alpha = alpha
    }
    override fun setColorFilter(colorFilter: ColorFilter?) {
        inner.colorFilter = colorFilter
    }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun invalidateDrawable(who: Drawable) = invalidateSelf()
    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) = scheduleSelf(what, `when`)
    override fun unscheduleDrawable(who: Drawable, what: Runnable) = unscheduleSelf(what)

    private companion object {
        const val SIDE = 384
    }
}
