package io.github.harshaggarwal18.nomi.bubble

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.Motion
import io.github.harshaggarwal18.nomi.ui.NomiArt

/**
 * Nomi on screen: a picture and a small red badge.
 *
 * Resting is always a still picture. A moment (eating, excited...) plays its animation once
 * and then goes back to still, so nothing animates while Nomi just sits there.
 */
@SuppressLint("ViewConstructor")
class BubbleView(context: Context, sizePx: Int) : FrameLayout(context) {

    private val face = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val badge = TextView(context).apply {
        setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        gravity = Gravity.CENTER
        val pad = dp(5)
        setPadding(pad, 0, pad, 0)
        minWidth = dp(20)
        minHeight = dp(20)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor("#C4314B".toColorInt())
            setStroke(dp(2), Color.WHITE)
        }
        visibility = View.GONE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private var current: Drawable? = null
    @DrawableRes private var restingRes: Int = NomiArt.faceHappy
    private var playing = false
    private var onMomentEnd: (() -> Unit)? = null
    private var playToken = 0
    private val finishRunnable = Runnable { finishMoment() }

    init {
        addView(face, LayoutParams(sizePx, sizePx))
        addView(badge, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
        clipChildren = false
        isFocusable = true
        contentDescription = "Nomi. Tap for your list."
        face.setImageResource(restingRes)
    }

    /**
     * Docked into a screen edge, only part of Nomi shows. The window is narrowed to that part;
     * docked on the left, the face slides left so its right half (one eye) is what shows.
     */
    fun peek(side: Int, hiddenPx: Int) {
        face.translationX = if (side < 0) -hiddenPx.toFloat() else 0f
        peeking = side != 0
        updateDescription()
    }

    private var peeking = false
    private var badgeCount = 0

    private fun updateDescription() {
        contentDescription = when {
            peeking -> "Nomi, resting at the edge. Tap to bring it back."
            badgeCount > 0 -> "Nomi. $badgeCount overdue. Tap for your list."
            else -> "Nomi. Tap for your list."
        }
    }

    private val exclusion = android.graphics.Rect()
    private val exclusionList = listOf(exclusion)

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // Dragging Nomi off a screen edge must not turn into the system's back gesture.
        if (changed && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            exclusion.set(0, 0, right - left, bottom - top)
            systemGestureExclusionRects = exclusionList
        }
    }

    fun setSize(sizePx: Int) {
        val lp = face.layoutParams
        if (lp.width != sizePx) {
            lp.width = sizePx
            lp.height = sizePx
            face.layoutParams = lp
        }
    }

    /** The still face Nomi shows when nothing is happening. */
    fun setResting(@DrawableRes res: Int) {
        restingRes = res
        if (!playing) showStill(res)
    }

    fun setBadge(count: Int) {
        badge.visibility = if (count > 0) View.VISIBLE else View.GONE
        badge.text = if (count > 9) "9+" else count.toString()
        badgeCount = count
        updateDescription()
    }

    /**
     * Plays a moment once, if [motion] allows it and the phone can play animated WebP natively
     * (Android 9+). Otherwise shows a still stand-in for a moment. Either way, ends at rest.
     */
    fun play(moment: Moment, motion: Motion, then: (() -> Unit)? = null) {
        stopAnimation()
        playing = true
        onMomentEnd = then
        val token = playToken
        if (motion.allows(moment) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val res = NomiArt.animation(moment)
            // Decoding reads the file, so it happens off the main thread to keep touches smooth.
            decoder.execute {
                val drawable = runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources, res)) }.getOrNull()
                post { if (token == playToken && playing) startDecoded(moment, drawable) }
            }
            return
        }
        playStill(moment)
    }

    private fun startDecoded(moment: Moment, drawable: Drawable?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) {
            drawable.repeatCount = 0 // play once; the files themselves are set to loop forever
            drawable.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                override fun onAnimationEnd(d: Drawable?) {
                    post { finishMoment() }
                }
            })
            current = drawable
            face.setImageDrawable(drawable)
            drawable.start()
        } else {
            playStill(moment)
        }
    }

    private fun playStill(moment: Moment) {
        face.setImageResource(NomiArt.still(moment))
        postDelayed(finishRunnable, 1_200)
    }

    /** Hold a still face (such as "surprised" for a due reminder) until [setResting] or [clearHold]. */
    fun hold(@DrawableRes res: Int) {
        stopAnimation()
        playing = true
        face.setImageResource(res)
    }

    fun clearHold() {
        playing = false
        showStill(restingRes)
    }

    /** A gentle bounce for a due reminder: three hops, then still. */
    fun bounce() {
        animate().cancel()
        translationY = 0f
        val hop = -dp(10).toFloat()
        fun hopOnce(left: Int) {
            if (left == 0) return
            animate().translationY(hop).setDuration(160).withEndAction {
                animate().translationY(0f).setInterpolator(OvershootInterpolator()).setDuration(220).withEndAction { hopOnce(left - 1) }.start()
            }.start()
        }
        hopOnce(3)
    }

    fun pressed(down: Boolean) {
        face.animate().scaleX(if (down) 0.92f else 1f).scaleY(if (down) 0.92f else 1f).setDuration(90).start()
    }

    /** Lets TalkBack users type or talk without shaking or holding. */
    fun setAccessibilityActions(onType: () -> Unit, onTalk: () -> Unit) {
        ViewCompat.replaceAccessibilityAction(this, AccessibilityActionCompat.ACTION_LONG_CLICK, "Talk to Nomi") { _, _ ->
            onTalk()
            true
        }
        ViewCompat.addAccessibilityAction(this, "Type a thought") { _, _ ->
            onType()
            true
        }
    }

    private fun finishMoment() {
        if (!playing) return
        playing = false
        stopAnimation()
        showStill(restingRes)
        onMomentEnd?.invoke()
        onMomentEnd = null
    }

    private fun showStill(@DrawableRes res: Int) {
        face.setImageResource(res)
    }

    private fun stopAnimation() {
        playToken++ // a decode still in flight is ignored when it lands
        val d = current
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && d is AnimatedImageDrawable) {
            d.clearAnimationCallbacks()
            d.stop()
        }
        current = null
        removeCallbacks(finishRunnable)
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private companion object {
        /** One small background thread for decoding animations, shared by every bubble. */
        val decoder: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor()
    }
}
