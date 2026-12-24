package io.github.harshaggarwal18.nomi.bubble

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import io.github.harshaggarwal18.nomi.NomiEvent
import io.github.harshaggarwal18.nomi.R
import io.github.harshaggarwal18.nomi.core.Board
import io.github.harshaggarwal18.nomi.core.BubbleGesture
import io.github.harshaggarwal18.nomi.core.BubbleGestureClassifier
import io.github.harshaggarwal18.nomi.core.EdgeSnap
import io.github.harshaggarwal18.nomi.core.Group
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.Motion
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.data.Avatar
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.NomiSettings
import io.github.harshaggarwal18.nomi.data.TapAction
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.main.HomeActivity
import io.github.harshaggarwal18.nomi.panel.PanelActivity
import io.github.harshaggarwal18.nomi.reminders.Notifications
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.currentMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.hypot

/**
 * Keeps Nomi floating over other apps.
 *
 * Tap: your list (or typing, if chosen in settings). Shake: a quick note. Hold: talk, and let
 * go to save. Drag: move, then snap to the nearest edge. Push it past an edge: it docks and
 * peeks with one eye until tapped. Drop on the X at the bottom: hide.
 *
 * Nomi never moves when the panel opens: it fades out where it is, so your thumb finds it
 * in the same place afterwards. While you hold it to talk it stays on screen.
 *
 * Battery: nothing here runs on a timer. Nomi redraws only when your thoughts change, a
 * reminder fires, or you touch it.
 */
class BubbleService : Service() {

    private lateinit var wm: WindowManager
    private var bubble: BubbleView? = null
    private lateinit var params: WindowManager.LayoutParams
    private var target: View? = null
    private var toast: View? = null

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var classifier: BubbleGestureClassifier

    private var dragFromX = 0
    private var dragFromY = 0
    private var overTarget = false
    private var hidden = false
    private var listeningFace = false
    /** A save made while Nomi was hidden behind the panel, shown when it comes back. */
    private var pendingSave: Pair<NomiEvent.Saved, Long>? = null
    private var snapAnimator: ValueAnimator? = null

    private val dueReminders = MutableStateFlow<Set<Long>>(emptySet())
    private var lastOpen = -1
    private var holdingSurprise = false
    private var nudging = false
    private var sizePx = 0
    /** Pushed into an edge to peek: -1 left, 1 right, 0 not docked. */
    private var docked = 0
    private var dockedAtDown = 0
    /** Peeking further out, because something is due. */
    private var peekWide = false
    private var shownLook: Triple<Avatar, Int, NomiArt.CustomLook?>? = null
    /** The buddy and outfit last seen, to play a GIF once when it is put on. */
    private var wornOutfit: Pair<Avatar, Int>? = null
    private var playWhenReady = false

    private val holdCheck = Runnable { handle(classifier.onHoldTimer(SystemClock.uptimeMillis())) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // Must be called promptly after startForegroundService, even if we stop right away.
        ServiceCompat.startForeground(
            this,
            Notifications.BUBBLE_ID,
            notification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        wm = getSystemService(WindowManager::class.java)
        classifier = BubbleGestureClassifier(touchSlopPx = dp(10).toFloat(), minSwingPx = dp(24).toFloat())
        addBubble()
        observe()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            graph.settings.update { it.copy(bubbleOn = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        handler.removeCallbacksAndMessages(null)
        snapAnimator?.cancel()
        listOfNotNull(bubble, target, toast).forEach { runCatching { wm.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Screen rotated or resized: put Nomi back on a side edge, inside the screen.
        handler.postDelayed({ placeAtEdge() }, 300)
    }

    // ---------- Building the windows ----------

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        sizePx = dp(graph.settings.current.bubbleSize.dp)
        val view = BubbleView(this, sizePx)
        val screen = screen()
        val savedX = graph.settings.bubbleX
        val savedY = graph.settings.bubbleY
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // First time: low on the side of the hand you use, where the thumb rests.
            val left = graph.settings.current.hand == Hand.LEFT
            x = if (savedX >= 0) savedX else if (left) margin() else screen.width() - sizePx - margin()
            y = if (savedY >= 0) savedY else (screen.height() * 0.62f).toInt()
        }
        docked = graph.settings.dockedSide
        view.setOnTouchListener { _, e -> onTouch(e); true }
        view.setAccessibilityActions(onType = { openType() }, onTalk = { openVoice() })
        view.setOnClickListener { onTap() } // for TalkBack's double tap
        view.setShadow(graph.settings.current.bubbleShadow)
        view.setBackdrop(if (graph.settings.current.bubbleBackdrop) NomiArt.art.backdrop else null)
        wm.addView(view, params)
        bubble = view
        handler.post {
            placeAtEdge()
            // Pops onto the screen with a sparkle (Lively only).
            if (docked == 0) view.play(Moment.POP_IN, motion())
        }
    }

    private fun notification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 1, Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val openList = PendingIntent.getActivity(
            this, 2, PanelActivity.listIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val hide = PendingIntent.getService(
            this, 3, Intent(this, BubbleService::class.java).setAction(ACTION_HIDE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, Notifications.CHANNEL_BUBBLE)
            .setSmallIcon(R.drawable.ic_stat_nomi)
            .setContentTitle(getString(R.string.bubble_notification_title))
            .setContentText(getString(R.string.bubble_notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.action_open_list), openList)
            .addAction(0, getString(R.string.action_hide), hide)
            .build()
    }

    // ---------- Reacting to data ----------

    private fun observe() {
        val graph = graph
        scope.launch {
            combine(graph.repo.live, graph.settings.state, dueReminders, graph.customLook) { thoughts, settings, due, _ -> Triple(thoughts, settings, due) }
                .collect { (thoughts, settings, due) -> render(thoughts, settings, due) }
        }
        scope.launch {
            graph.events.events.collect { event ->
                when (event) {
                    is NomiEvent.Saved -> when {
                        // Behind the panel: eat it when Nomi comes back.
                        hidden -> pendingSave = event to SystemClock.uptimeMillis()
                        // Held to talk: Nomi is on screen and the panel shows Undo itself.
                        graph.events.panelOpen.value -> bubble?.play(Moment.EATING, motion())
                        else -> {
                            bubble?.play(Moment.EATING, motion())
                            showSavedToast(event)
                        }
                    }
                    is NomiEvent.ReminderDue -> {
                        val motion = motion()
                        if (motion.allows(Moment.SAD)) {
                            // Lively and Calm: a short "don't forget me" animation, then the surprised face.
                            nudging = true
                            bubble?.play(Moment.SAD, motion) {
                                nudging = false
                                if (dueReminders.value.isNotEmpty()) {
                                    bubble?.hold(dressed(NomiArt.faceSurprised))
                                    holdingSurprise = true
                                }
                            }
                        }
                        dueReminders.value = dueReminders.value + event.id
                        bubble?.bounce()
                    }
                    NomiEvent.AllDone -> bubble?.play(Moment.FULL, motion())
                    NomiEvent.HideBubble -> stopSelf()
                }
            }
        }
        scope.launch {
            combine(graph.events.panelOpen, graph.events.voiceActive) { open, voice -> open && !voice }
                .collect { hide -> setHidden(hide) }
        }
    }

    private fun render(thoughts: List<Thought>, settings: NomiSettings, due: Set<Long>) {
        val view = bubble ?: return
        val now = LocalDateTime.now()
        view.setShadow(settings.bubbleShadow)
        view.setBackdrop(if (settings.bubbleBackdrop) NomiArt.art.backdrop else null)
        val look = Triple(settings.avatar, settings.outfit, graph.customLook.value)
        if (look != shownLook) {
            // A new buddy or outfit has its own picture at the edge.
            shownLook = look
            if (docked != 0) applyDock()
        }
        val worn = settings.avatar to settings.outfit
        if (worn != wornOutfit) {
            // Not when Nomi first appears: only when you change what it wears.
            playWhenReady = wornOutfit != null
            wornOutfit = worn
        }
        // Your picture may still be opening; it plays as soon as it is ready.
        if (playWhenReady && (settings.outfit < NomiArt.CUSTOM_FIRST || graph.customLook.value?.id == settings.outfit)) {
            playWhenReady = false
            playGif()
        }
        val newSize = dp(settings.bubbleSize.dp)
        if (newSize != sizePx) {
            sizePx = newSize
            view.setSize(newSize)
            handler.post { placeAtEdge() }
        }
        view.setResting(NomiArt.resting(Board.restingFace(thoughts, now, quietHours = false)))
        val badge = Board.badge(thoughts, now)
        view.setBadge(badge)

        // A reminder just fired and has not been looked at yet: surprised face.
        val stillDue = due.filter { id -> thoughts.any { it.id == id && !it.isDone } }.toSet()
        if (stillDue != due) dueReminders.value = stillDue
        if (nudging) {
            // The reminder animation is playing; it sets the surprised face when it ends.
        } else if (stillDue.isNotEmpty()) {
            view.hold(dressed(NomiArt.faceSurprised))
            holdingSurprise = true
        } else if (holdingSurprise) {
            view.clearHold()
            holdingSurprise = false
        }

        // Docked: something due makes Nomi peek out further, badge and all.
        val wide = badge > 0 || stillDue.isNotEmpty()
        if (wide != peekWide) {
            peekWide = wide
            if (docked != 0) applyDock()
        }

        // Last open task just ticked off: Nomi's tummy is full.
        val groups = Board.group(thoughts, now)
        val open = listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME).sumOf { groups[it].orEmpty().size }
        if (lastOpen > 0 && open == 0 && groups.containsKey(Group.DONE)) graph.events.emit(NomiEvent.AllDone)
        lastOpen = open
    }

    /** Lively, Calm or Still, made still by battery saver or "remove animations". */
    private fun motion(): Motion = currentMotion()

    // ---------- Touch ----------

    private fun onTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                snapAnimator?.cancel()
                dockingTo = 0
                dragFromX = params.x
                dragFromY = params.y
                dockedAtDown = docked
                handle(classifier.onDown(e.rawX, e.rawY, e.eventTime))
                handler.postDelayed(holdCheck, classifier.holdMs)
                bubble?.pressed(true)
            }
            MotionEvent.ACTION_MOVE -> handle(classifier.onMove(e.rawX, e.rawY, e.eventTime))
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(holdCheck)
                bubble?.pressed(false)
                handle(classifier.onUp(e.rawX, e.rawY, e.eventTime))
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(holdCheck)
                bubble?.pressed(false)
                handle(classifier.onCancel())
            }
        }
    }

    private fun handle(events: List<BubbleGesture>) {
        for (g in events) when (g) {
            BubbleGesture.Tap -> onTap()
            BubbleGesture.Hold -> {
                buzz()
                graph.events.setHolding(true)
                openVoice()
            }
            BubbleGesture.HoldEnd, BubbleGesture.HoldCancel -> {
                graph.events.setHolding(false)
                bubble?.pressed(false)
                if (listeningFace) {
                    listeningFace = false
                    if (holdingSurprise) bubble?.hold(dressed(NomiArt.faceSurprised)) else bubble?.clearHold()
                }
            }
            BubbleGesture.Shake -> {
                handler.removeCallbacks(holdCheck)
                bubble?.pressed(false)
                buzz()
                io.github.harshaggarwal18.nomi.ui.Sounds.play(io.github.harshaggarwal18.nomi.ui.Sfx.SHAKE)
                hideTarget()
                // A shake is not a move: back to where it was, docked or not.
                if (dockedAtDown != 0) setDocked(dockedAtDown) else moveTo(dragFromX, dragFromY, animate = true)
                openType()
            }
            BubbleGesture.DragStart -> {
                handler.removeCallbacks(holdCheck)
                if (graph.events.panelOpen.value) graph.events.requestClosePanel()
                // Pulled out of the edge: whole again while it moves.
                if (docked != 0) setDocked(0)
                showTarget()
            }
            is BubbleGesture.DragMove -> {
                params.x = dragFromX + g.dx.toInt()
                params.y = dragFromY + g.dy.toInt()
                bubble?.let { wm.updateViewLayout(it, params) }
                highlightTarget(isOverTarget())
            }
            is BubbleGesture.DragEnd -> {
                val drop = isOverTarget()
                hideTarget()
                // Where Nomi would be if the screen edge did not stop it.
                val intended = dragFromX + g.dx
                val width = screen().width()
                when {
                    drop -> hideBubble()
                    intended < -DOCK_PUSH * sizePx -> dock(-1)
                    intended > width - (1 - DOCK_PUSH) * sizePx -> dock(1)
                    else -> snapToEdge(animate = true)
                }
            }
        }
    }

    private fun onTap() {
        if (docked != 0) {
            // Resting at the edge: a tap brings Nomi back out.
            buzz()
            val side = docked
            setDocked(0)
            snapToEdge(animate = true)
            // Your GIF plays; otherwise Nomi slides back out of the edge (Lively only).
            if (!playGif()) bubble?.play(Moment.PEEK_OUT, motion(), mirrored = side < 0)
            return
        }
        if (graph.events.panelOpen.value) {
            graph.events.requestClosePanel()
        } else {
            dueReminders.value = emptySet()
            if (graph.settings.current.tapAction == TapAction.TYPE) openType() else startActivity(PanelActivity.listIntent(this))
        }
    }

    /** Plays the GIF of your own being worn, once. False if what Nomi wears isn't a GIF. */
    private fun playGif(): Boolean {
        val id = NomiArt.customAnimation ?: return false
        bubble?.playOutfit(motion()) { graph.outfits.find(id)?.let { graph.outfits.animation(it) } }
        return true
    }

    private fun openType() {
        bubble?.play(Moment.HUNGRY, motion())
        startActivity(PanelActivity.typeIntent(this))
    }

    /** Hold: Nomi listens with wide eyes. Phones without a speech service get the typing box. */
    private fun openVoice() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            openType()
            return
        }
        bubble?.hold(dressed(NomiArt.faceListening))
        listeningFace = true
        startActivity(PanelActivity.voiceIntent(this))
    }

    /** Fades Nomi out in place while the panel is up, and back in afterwards. Never moves it. */
    private fun setHidden(hide: Boolean) {
        val view = bubble ?: return
        if (hide == hidden) return
        hidden = hide
        params.flags = if (hide) {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        runCatching { wm.updateViewLayout(view, params) }
        view.animate().cancel()
        if (hide) {
            removeToast()
            view.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(140).start()
        } else {
            view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(DecelerateInterpolator()).start()
            val (event, at) = pendingSave ?: return
            pendingSave = null
            if (SystemClock.uptimeMillis() - at < 6_000) {
                bubble?.play(Moment.EATING, motion())
                showSavedToast(event)
            }
        }
    }

    private fun hideBubble() {
        graph.settings.update { it.copy(bubbleOn = false) }
        Toast.makeText(this, "Nomi is resting. Open the app to bring it back.", Toast.LENGTH_LONG).show()
        stopSelf()
    }

    private fun buzz() {
        bubble?.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        )
    }

    // ---------- Position ----------

    /** With an outfit on, the floating buddy stays dressed instead of switching to a plain face. */
    @androidx.annotation.DrawableRes
    private fun dressed(@androidx.annotation.DrawableRes face: Int): Int = if (NomiArt.outfit != null) NomiArt.portrait else face

    /** The side Nomi is sliding into while its "peek in" plays; 0 when none. */
    private var dockingTo = 0

    /** On start or after rotating: docked stays docked, otherwise snap to the nearest side. */
    private fun placeAtEdge() {
        if (docked != 0) applyDock() else snapToEdge(animate = false)
    }

    /** Pushed past an edge: tuck Nomi in so only one eye peeks out. */
    private fun dock(side: Int) {
        buzz()
        io.github.harshaggarwal18.nomi.ui.Sounds.play(io.github.harshaggarwal18.nomi.ui.Sfx.DOCK)
        val view = bubble
        val motion = motion()
        if (view != null && NomiArt.facePeek != null && NomiArt.animation(Moment.PEEK_IN) != null &&
            motion.allows(Moment.PEEK_IN) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        ) {
            // Lively: Nomi slides into the edge first, then the window narrows to the part that peeks out.
            snapAnimator?.cancel()
            params.x = if (side < 0) 0 else screen().width() - sizePx
            runCatching { wm.updateViewLayout(view, params) }
            dockingTo = side
            view.play(Moment.PEEK_IN, motion, mirrored = side < 0) {
                // Grabbed again while sliding in: it stays out.
                if (dockingTo == side) {
                    dockingTo = 0
                    setDocked(side)
                }
            }
        } else {
            setDocked(side)
        }
        if (!graph.settings.dockTipShown) {
            graph.settings.dockTipShown = true
            Toast.makeText(this, "Nomi is resting at the edge. Tap it to bring it back.", Toast.LENGTH_LONG).show()
        }
    }

    private fun setDocked(side: Int) {
        docked = side
        graph.settings.dockedSide = side
        applyDock()
    }

    private fun applyDock() {
        val view = bubble ?: return
        snapAnimator?.cancel()
        val s = screen()
        val i = insets()
        if (docked == 0) {
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            view.peek(0, 0)
            params.x = params.x.coerceIn(margin(), s.width() - sizePx - margin())
        } else {
            val visible = (sizePx * if (peekWide) 0.62f else 0.5f).toInt()
            params.width = visible
            params.x = if (docked < 0) 0 else s.width() - visible
            // Something due: the whole face peeks out further, so the badge shows. Otherwise the peek picture.
            view.peek(docked, sizePx - visible, if (peekWide) null else NomiArt.facePeek)
        }
        params.y = params.y.coerceIn(i.top + margin(), (s.height() - i.bottom - sizePx - margin()).coerceAtLeast(i.top + margin()))
        graph.settings.bubbleY = params.y
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun snapToEdge(animate: Boolean) {
        val s = screen()
        val i = insets()
        val x = EdgeSnap.targetX(params.x, sizePx, s.width(), margin())
        val y = params.y.coerceIn(i.top + margin(), (s.height() - i.bottom - sizePx - margin()).coerceAtLeast(i.top + margin()))
        moveTo(x, y, animate)
    }

    private fun moveTo(x: Int, y: Int, animate: Boolean, save: Boolean = true) {
        val view = bubble ?: return
        snapAnimator?.cancel()
        if (save) {
            graph.settings.bubbleX = x
            graph.settings.bubbleY = y
        }
        if (!animate) {
            params.x = x
            params.y = y
            runCatching { wm.updateViewLayout(view, params) }
            return
        }
        val fromX = params.x
        val fromY = params.y
        snapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                params.x = (fromX + (x - fromX) * f).toInt()
                params.y = (fromY + (y - fromY) * f).toInt()
                runCatching { wm.updateViewLayout(view, params) }
            }
            start()
        }
    }

    // ---------- The X target for hiding ----------

    private fun showTarget() {
        if (target != null) return
        val size = dp(64)
        val view = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor("#E61C2541".toColorInt())
            }
            addView(TextView(context).apply {
                text = "✕"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(size, size))
            alpha = 0f
            contentDescription = "Drop Nomi here to hide it"
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = insets().bottom + dp(32)
        }
        wm.addView(view, lp)
        view.animate().alpha(1f).setDuration(150).start()
        target = view
    }

    private fun hideTarget() {
        target?.let { runCatching { wm.removeView(it) } }
        target = null
        overTarget = false
    }

    private fun isOverTarget(): Boolean {
        if (target == null) return false
        val s = screen()
        val tx = s.width() / 2f
        val ty = s.height() - insets().bottom - dp(32) - dp(32).toFloat()
        val bx = params.x + sizePx / 2f
        val by = params.y + sizePx / 2f
        return hypot(bx - tx, by - ty) < dp(80)
    }

    private fun highlightTarget(over: Boolean) {
        if (over == overTarget) return
        overTarget = over
        target?.animate()?.scaleX(if (over) 1.25f else 1f)?.scaleY(if (over) 1.25f else 1f)?.setDuration(120)?.start()
        if (over) buzz()
    }

    // ---------- "Nom! Saved" with Undo ----------

    private fun showSavedToast(event: NomiEvent.Saved) {
        toast?.let { runCatching { wm.removeView(it) } }
        val pad = dp(14)
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor("#1C2541".toColorInt())
            }
            addView(TextView(context).apply {
                text = when {
                    event.isPrivate -> "Nom! Saved privately"
                    event.flavour != null -> "Nom! Saved to ${NomiArt.label(event.flavour)}"
                    else -> "Nom! Saved"
                }
                setTextColor("#FFF5E8".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            })
            addView(TextView(context).apply {
                text = "Undo"
                setTextColor("#FFC83A".toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                minHeight = dp(44)
                gravity = Gravity.CENTER
                setOnClickListener {
                    scope.launch {
                        graph.repo.discard(event.id)
                        graph.drafts.save(event.text, event.isPrivate)
                    }
                    removeToast()
                    Toast.makeText(context, "Undone. Your words are back in the draft.", Toast.LENGTH_SHORT).show()
                }
            })
        }
        val onRight = params.x + sizePx / 2 > screen().width() / 2
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or if (onRight) Gravity.END else Gravity.START
            x = margin() + sizePx + dp(8)
            y = params.y + sizePx / 2 - dp(24)
        }
        wm.addView(view, lp)
        toast = view
        handler.postDelayed({ removeToast() }, 4_000)
    }

    private fun removeToast() {
        toast?.let { runCatching { wm.removeView(it) } }
        toast = null
    }

    // ---------- Screen helpers ----------

    private fun screen(): Rect =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.currentWindowMetrics.bounds
        } else {
            val m = resources.displayMetrics
            Rect(0, 0, m.widthPixels, m.heightPixels)
        }

    /** Status bar and navigation bar heights, so Nomi never hides under them. */
    private fun insets(): Rect =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val i = wm.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()
            )
            Rect(i.left, i.top, i.right, i.bottom)
        } else {
            Rect(0, dp(24), 0, dp(48))
        }

    private fun margin() = dp(6)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val ACTION_HIDE = "io.github.harshaggarwal18.nomi.HIDE_BUBBLE"

        /** How far past the edge (as a share of Nomi's size) a push must go to dock. */
        private const val DOCK_PUSH = 0.3f

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            ContextCompat.startForegroundService(context, Intent(context, BubbleService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BubbleService::class.java))
        }
    }
}
