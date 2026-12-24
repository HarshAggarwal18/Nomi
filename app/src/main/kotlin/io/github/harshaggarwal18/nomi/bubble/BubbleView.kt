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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.Motion
import io.github.harshaggarwal18.nomi.ui.FittedDrawable
import io.github.harshaggarwal18.nomi.ui.NomiArt

/**
 * Nomi on screen: a picture and a small red badge.
 *
 * Resting is always a still picture. A moment (eating, excited...) plays its animation once
 * and then goes back to still, so nothing animates while Nomi just sits there.
 */
@SuppressLint("ViewConstructor")
class BubbleView(context: Context, sizePx: Int) : FrameLayout(context) {

    /** A soft oval under Nomi, so it looks like it floats above the app. Drawn once, never animated. */
    private val shadow = ShadowView(context)

    /** The optional round background, like the app icon's, behind Nomi. */
    private val backdrop = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        clipToOutline = true
        visibility = View.GONE
    }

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
    @DrawableRes private var restingRes: Int = NomiArt.portrait
    private var playing = false
    private var onMomentEnd: (() -> Unit)? = null
    private var playToken = 0
    private val finishRunnable = Runnable { finishMoment() }

    init {
        addView(shadow, shadowParams(sizePx))
        addView(backdrop, backdropParams(sizePx))
        addView(face, LayoutParams(sizePx, sizePx))
        addView(badge, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
        clipChildren = false
        isFocusable = true
        contentDescription = "Nomi. Tap for your list."
        face.art(restingRes)
    }

    /** Shows a picture by its resource number; [NomiArt.CUSTOM] is the picture of your own. */
    private fun ImageView.art(@DrawableRes res: Int) {
        if (res == NomiArt.CUSTOM) {
            val custom = NomiArt.customPicture
            if (custom != null) setImageBitmap(custom) else setImageResource(NomiArt.faceHappy)
        } else {
            setImageResource(res)
        }
    }

    /**
     * Docked into a screen edge, only part of Nomi shows. The window is narrowed to that part;
     * docked on the left, the face slides left so its right half (one eye) is what shows.
     */
    fun peek(side: Int, hiddenPx: Int, @DrawableRes peekArt: Int? = null) {
        this.peekArt = if (side != 0) peekArt else null
        if (this.peekArt != null) {
            // The peek picture is already half hidden behind its own right edge. On the right of the
            // screen, slide it so that edge meets the screen's; on the left, mirror it instead.
            face.translationX = if (side > 0) -hiddenPx.toFloat() else 0f
            restMirrored = side < 0
        } else {
            face.translationX = if (side < 0) -hiddenPx.toFloat() else 0f
            restMirrored = false
        }
        if (!playing) mirror(restMirrored)
        peeking = side != 0
        updateShadow()
        if (!playing) showStill(restingRes)
        updateDescription()
    }

    @DrawableRes private var peekArt: Int? = null
    /** Docked on the left with a peek picture: the picture is flipped to face the screen. */
    private var restMirrored = false
    /** The moment playing now is flipped, for peeking in and out on the left edge. */
    private var momentMirrored = false

    /** Turns the shadow under Nomi on or off (Settings: "Shadow under Nomi"). */
    fun setShadow(on: Boolean) {
        shadowOn = on
        updateShadow()
    }

    private var shadowOn = true

    private fun updateShadow() {
        // At the edge only part of Nomi shows, so a shadow or circle for the whole of it would look wrong.
        shadow.visibility = if (shadowOn && !peeking) View.VISIBLE else View.GONE
        backdrop.visibility = if (backdropRes != null && !peeking) View.VISIBLE else View.GONE
        // Inside the circle, Nomi shrinks a little so its puffs stay within it.
        val size = face.layoutParams.width
        val circle = backdrop.visibility == View.VISIBLE
        val inset = if (circle) (size * 0.14f).toInt() else 0
        // The circle sits a little high, leaving room for the shadow: centre Nomi in it.
        val lift = if (circle) (size * 0.03f).toInt() else 0
        face.setPadding(inset, inset - lift, inset, inset + lift)
    }

    @DrawableRes private var backdropRes: Int? = null

    /** Shows [res] in a circle behind Nomi, or nothing when null (Settings: "Round background"). */
    fun setBackdrop(@DrawableRes res: Int?) {
        if (res == backdropRes) return
        backdropRes = res
        if (res != null) backdrop.setImageResource(res) else backdrop.setImageDrawable(null)
        updateShadow()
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
            shadow.layoutParams = shadowParams(sizePx)
            backdrop.layoutParams = backdropParams(sizePx)
            updateShadow()
        }
    }

    /** A circle a little smaller than the bubble, so the shadow still shows under it. */
    private fun backdropParams(sizePx: Int) = (sizePx * 0.92f).toInt().let { d ->
        LayoutParams(d, d, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = (sizePx * 0.01f).toInt() }
    }

    /** Under Nomi's feet: most of its width, a sliver of its height, inside the bubble's own square. */
    private fun shadowParams(sizePx: Int) = LayoutParams((sizePx * 0.62f).toInt(), (sizePx * 0.13f).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
        topMargin = (sizePx * 0.84f).toInt()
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
    fun play(moment: Moment, motion: Motion, mirrored: Boolean = false, then: (() -> Unit)? = null) {
        handOff()
        stopAnimation()
        playing = true
        holding = null
        momentMirrored = mirrored
        onMomentEnd = then
        val token = playToken
        val res = NomiArt.animation(moment)
        if (res != null && motion.allows(moment) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Decoding reads the file, so it happens off the main thread to keep touches smooth.
            decoder.execute {
                val drawable = runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources, res)) }.getOrNull()
                post { if (token == playToken && playing) startDecoded(moment, drawable) }
            }
            return
        }
        playStill(moment)
    }

    /**
     * Plays your own moving picture (a GIF) once, then rests on its first frame. [load] opens it
     * off the main thread. Nothing plays when motion is Still or the phone is older than Android 9.
     */
    fun playOutfit(motion: Motion, load: () -> Drawable?) {
        if (motion == Motion.STILL || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        handOff()
        stopAnimation()
        playing = true
        holding = null
        momentMirrored = false
        val token = playToken
        decoder.execute {
            val drawable = runCatching { load() }.getOrNull()
            post {
                if (token != playToken || !playing) return@post
                val animation = (drawable as? FittedDrawable)?.animation
                if (drawable == null || animation == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    finishMoment()
                    return@post
                }
                animation.repeatCount = 0
                animation.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                    override fun onAnimationEnd(d: Drawable?) {
                        post { finishMoment() }
                    }
                })
                current = drawable
                mirror(false)
                face.setImageDrawable(drawable)
                animation.start()
            }
        }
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
            mirror(momentMirrored)
            face.setImageDrawable(drawable)
            drawable.start()
        } else {
            playStill(moment)
        }
    }

    private fun playStill(moment: Moment) {
        mirror(momentMirrored)
        face.art(NomiArt.still(moment))
        postDelayed(finishRunnable, 1_200)
    }

    /** Hold a still face (such as "surprised" for a due reminder) until [setResting] or [clearHold]. */
    fun hold(@DrawableRes res: Int) {
        // Already showing it: don't cut short anything, and don't redraw.
        if (holding == res && playing) return
        handOff()
        stopAnimation()
        playing = true
        holding = res
        mirror(false)
        face.art(res)
    }

    fun clearHold() {
        playing = false
        holding = null
        showStill(restingRes)
    }

    @DrawableRes private var holding: Int? = null

    /**
     * Something new is about to replace the moment playing now: whatever was waiting for that
     * moment to end (docking at the edge, the reminder face) still happens, rather than being lost.
     */
    private fun handOff() {
        val waiting = onMomentEnd ?: return
        onMomentEnd = null
        waiting()
    }

    /** Flips the picture to face the screen, without a press animation undoing it later. */
    private fun mirror(on: Boolean) {
        face.animate().cancel()
        face.scaleX = if (on) -1f else 1f
        face.scaleY = 1f
    }

    /** A gentle bounce for a due reminder: three hops, then still. */
    fun bounce() {
        // Its own animator, so it never cuts short the fade in or out (and isn't cut short by it).
        bounceAnimator?.cancel()
        val hop = -dp(10).toFloat()
        bounceAnimator = android.animation.ObjectAnimator.ofFloat(this, View.TRANSLATION_Y, 0f, hop, 0f, hop, 0f, hop, 0f).apply {
            duration = 1_100
            interpolator = android.view.animation.LinearInterpolator()
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    translationY = 0f
                }
            })
            start()
        }
    }

    private var bounceAnimator: android.animation.Animator? = null

    fun pressed(down: Boolean) {
        // Keeps the picture facing the way it faces (flipped at the left edge).
        val sign = if (face.scaleX < 0) -1f else 1f
        val s = if (down) 0.92f else 1f
        face.animate().scaleX(sign * s).scaleY(s).setDuration(90).start()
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
        holding = null
        stopAnimation()
        showStill(restingRes)
        onMomentEnd?.invoke()
        onMomentEnd = null
    }

    private fun showStill(@DrawableRes res: Int) {
        mirror(peekArt != null && restMirrored)
        face.art(peekArt ?: res)
    }

    private fun stopAnimation() {
        playToken++ // a decode still in flight is ignored when it lands
        val d = (current as? FittedDrawable)?.animation ?: current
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

/** A soft, blurred oval: dark in the middle, fading to nothing at the edge. */
private class ShadowView(context: Context) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // A round gradient, squashed into an oval when drawn.
        paint.shader = android.graphics.RadialGradient(
            w / 2f, w / 2f, w / 2f,
            intArrayOf(0x552B1A0E, 0x332B1A0E, 0x002B1A0E),
            floatArrayOf(0f, 0.55f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        if (width == 0 || height == 0) return
        canvas.save()
        canvas.scale(1f, height.toFloat() / width)
        canvas.drawCircle(width / 2f, width / 2f, width / 2f, paint)
        canvas.restore()
    }
}
