package io.github.harshaggarwal18.nomi.panel

import io.github.harshaggarwal18.nomi.ui.Sfx
import io.github.harshaggarwal18.nomi.ui.Sounds
import io.github.harshaggarwal18.nomi.core.PanelFit
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.harshaggarwal18.nomi.core.Board
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Group
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.PutOff
import io.github.harshaggarwal18.nomi.core.PutOffChoice
import io.github.harshaggarwal18.nomi.core.ShareCodec
import io.github.harshaggarwal18.nomi.core.SharedThought
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.data.NomiSettings
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** What the panel is showing. */
sealed interface PanelScreen {
    /** The list, with the composer at the bottom. [typing] opens the keyboard straight away. */
    data class List(
        val typing: Boolean = false,
        val editId: Long? = null,
        /** Editing started from the list (double-tap), so saving goes back to the list. */
        val editFromList: Boolean = false,
    ) : PanelScreen
    data class Item(val id: Long) : PanelScreen
    /** The full Edit screen for one thought. [back] is where Cancel and Save return to. */
    data class Edit(val id: Long, val back: PanelScreen = List()) : PanelScreen
    /** Nomi is being held: listen, then save what was said. */
    data object Voice : PanelScreen
    /** Shake: a small thinking note above the keyboard. [from] names the app the words came from. */
    data class Note(val from: String? = null) : PanelScreen
    /** Fit the panel to your thumb: height, width and hand, tried out live. */
    data object Resize : PanelScreen
    /** Thoughts a friend shared by link, to pick from. */
    data class Incoming(val payload: String) : PanelScreen
    data object Money : PanelScreen
    data class MoneyPerson(val name: String) : PanelScreen
    data class MoneyEdit(val id: Long? = null, val person: String? = null, val back: PanelScreen = Money) : PanelScreen
}

/** Whether private thoughts can be read right now, and how to unlock them. */
class PrivateAccess(
    val unlocked: Boolean,
    /** False when the phone has no screen lock, so private thoughts can't be protected. */
    val available: Boolean,
    val unlock: (then: () -> Unit) -> Unit,
    val lock: () -> Unit,
) {
    fun canRead(t: Thought) = !t.isPrivate || unlocked

    companion object {
        val Locked = PrivateAccess(unlocked = false, available = true, unlock = {}, lock = {})
    }
}

/** Shared bits every panel screen needs. */
class PanelEnv(
    val now: LocalDateTime,
    val use24h: Boolean,
    val thoughts: List<Thought>,
    val private: PrivateAccess = PrivateAccess.Locked,
    val hand: Hand = Hand.RIGHT,
    /** The line under the Done group saying when finished tasks clear away. */
    val clearDoneNote: String = io.github.harshaggarwal18.nomi.core.DoneCleanup.note(java.time.Duration.ofDays(1)),
)

/** A short message at the bottom of the panel, with Undo (or another action). */
class Notice(
    val text: String,
    val action: String? = "Undo",
    /** The big Nomi reacts to it, such as flipping a coin when you settle up. */
    val cheer: Moment? = null,
    val run: (suspend () -> Unit)? = null,
)

/**
 * The panel is a sheet that rises from the bottom of the screen, where the thumb is, with
 * the big Nomi perched on top. Drag its top edge up for more room, down to close. Tapping
 * above it, tapping either Nomi or pressing back also closes it. Anything typed is kept.
 */
@Composable
fun PanelRoot(
    screen: PanelScreen,
    onNavigate: (PanelScreen) -> Unit,
    onClose: () -> Unit,
    closeSignal: Int,
    private: PrivateAccess,
    voice: Voice,
    onStartVoice: () -> Unit,
    closeAfterSave: Boolean,
    /** The mic inside a typing box: always words, never a voice recording. */
    onDictate: () -> Unit = onStartVoice,
    onShare: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val thoughts by graph.repo.live.collectAsState(initial = null)
    val settings by graph.settings.state.collectAsState()

    // "Now" moves on once a minute while the panel is open, so "overdue" stays true.
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = LocalDateTime.now()
        }
    }

    // Finished tasks that are old enough leave the list each time it opens.
    LaunchedEffect(Unit) { graph.clearFinished() }

    // Undo for the last thing done, for a few seconds.
    var notice by remember { mutableStateOf<Notice?>(null) }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(4_500)
            notice = null
        }
    }

    // Slide in on open, slide out on close. 1 = fully hidden below the screen.
    val hidden = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        Sounds.play(Sfx.OPEN)
        hidden.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 700f))
    }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            Sounds.play(Sfx.CLOSE)
            scope.launch {
                // Close even if something else moved the sheet mid-animation and cut it short.
                try {
                    hidden.animateTo(1f, tween(170))
                } finally {
                    onClose()
                }
            }
        } else {
            // Already closing and still here: a second tap closes at once.
            onClose()
        }
    }
    LaunchedEffect(closeSignal) { if (closeSignal > 0) close() }

    var expanded by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(screen) { if (screen !is PanelScreen.List) selection = null }
    val drag = remember { DragState() }
    // A moment the big Nomi plays once: eating a dropped task, a coin for settling up, a paper plane for sharing.
    var cloudMoment by remember { mutableStateOf<Moment?>(null) }
    var cloudMomentKey by remember { mutableIntStateOf(0) }
    fun cheer(moment: Moment) {
        cloudMoment = moment
        cloudMomentKey++
    }
    LaunchedEffect(notice) { notice?.cheer?.let { cheer(it) } }

    // Resizing tries sizes out live and keeps them only on Done.
    var tryHeight by remember { mutableFloatStateOf(settings.panelHeight) }
    var tryWidth by remember { mutableFloatStateOf(settings.panelWidth) }
    var tryHand by remember { mutableStateOf(settings.hand) }
    val resizing = screen is PanelScreen.Resize
    LaunchedEffect(resizing) {
        if (resizing) {
            tryHeight = settings.panelHeight
            tryWidth = settings.panelWidth
            tryHand = settings.hand
            expanded = false
        }
    }

    val back: () -> Unit = {
        when {
            drag.active -> drag.cancel()
            selection != null -> selection = null
            screen is PanelScreen.Item -> onNavigate(PanelScreen.List())
            screen is PanelScreen.Edit -> onNavigate(screen.back)
            screen is PanelScreen.List && screen.editId != null -> onNavigate(PanelScreen.Item(screen.editId))
            screen is PanelScreen.Resize -> onNavigate(PanelScreen.List())
            screen is PanelScreen.MoneyEdit -> onNavigate(screen.back)
            screen is PanelScreen.MoneyPerson -> onNavigate(PanelScreen.Money)
            screen is PanelScreen.Money -> onNavigate(PanelScreen.List())
            else -> close()
        }
    }
    BackHandler(onBack = back)

    val hand = if (resizing) tryHand else settings.hand
    val env = PanelEnv(
        now = now,
        use24h = DateFormat.is24HourFormat(context),
        thoughts = thoughts.orEmpty(),
        private = private,
        hand = hand,
        clearDoneNote = io.github.harshaggarwal18.nomi.core.DoneCleanup.note(settings.clearDone.after),
    )

    fun short(t: Thought): String =
        if (t.isPrivate) "a private " + (if (t.kind == Kind.NOTE) "note" else "task")
        else t.text.take(26).let { if (t.text.length > 26) it.trimEnd() + "\u2026" else it }

    // Dropped on Nomi: a task is done, a note is cleared away. Either can be undone.
    fun eat(t: Thought) {
        cheer(Moment.EATING)
        Sounds.play(Sfx.NOM)
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        if (t.kind == Kind.TASK) {
            scope.launch { graph.repo.setDone(t.id, true) }
            notice = Notice("Nom! Done: " + short(t)) { graph.repo.setDone(t.id, false) }
        } else {
            scope.launch { graph.repo.delete(t.id) }
            notice = Notice("Nom! Cleared: " + short(t)) { graph.repo.restore(t.id) }
        }
    }

    fun putOff(t: Thought, choice: PutOffChoice, at: LocalDateTime) {
        val before = t.remindAt
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        Sounds.play(Sfx.PUT_OFF)
        scope.launch { graph.repo.setReminder(t.id, at) }
        notice = Notice("Put off to " + putOffName(choice).lowercase().replace("in 1 hour", "an hour from now")) {
            graph.repo.setReminder(t.id, before)
        }
    }

    if (screen is PanelScreen.Note) {
        NoteRoot(
            env = env,
            from = screen.from,
            hidden = { hidden.value },
            voice = voice,
            onStartVoice = onDictate,
            onClose = close,
            onExpand = { onNavigate(PanelScreen.List(typing = true)) },
            onSaved = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                Sounds.play(Sfx.NOM)
                close()
            },
        )
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val bottom = with(density) { WindowInsets.ime.union(WindowInsets.navigationBars).getBottom(this).toDp() }
        val keyboardUp = with(density) { WindowInsets.ime.getBottom(this) } > 0
        val slop = with(density) { 12.dp.toPx() }
        val screenH = maxHeight
        val screenW = maxWidth

        // The big Nomi sits on the list, money and shared-thoughts sheets.
        val cloudPicture: Int? = when (screen) {
            is PanelScreen.List, PanelScreen.Resize -> when {
                cloudMoment != null -> NomiArt.still(cloudMoment!!)
                resizing -> NomiArt.faceWink
                else -> listFace(env)
            }
            PanelScreen.Money, is PanelScreen.MoneyPerson -> NomiArt.flavour(Flavour.MONEY)
            // A link that would not open gets a puzzled look.
            is PanelScreen.Incoming -> if (ShareCodec.decode(screen.payload, now).isNullOrEmpty()) NomiArt.faceConfused else NomiArt.faceExcited
            else -> null
        }
        val share = if (resizing) tryHeight else settings.panelHeight
        val widthShare = if (resizing) tryWidth else settings.panelWidth
        // A panel shrunk for one hand draws its words, pictures and spacing smaller too, so it
        // still shows about as much as a full one.
        val fit = PanelFit.scale(height = share, width = widthShare)
        val small = remember(density, fit) { Density(density.density * fit, density.fontScale) }
        val cloudSpace = if (cloudPicture != null) CLOUD_ABOVE * fit else 0.dp
        val room = maxHeight - top - bottom - 12.dp - cloudSpace
        // Listening, one thought, a form or a shared link are as tall as their content.
        val wrap = screen is PanelScreen.Voice || screen is PanelScreen.Item || screen is PanelScreen.MoneyEdit || screen is PanelScreen.Incoming
        val target: Dp = when {
            (expanded && !resizing) || keyboardUp -> room
            else -> min(room, maxHeight * share)
        }
        val height by animateDpAsState(target, spring(dampingRatio = 0.9f, stiffness = 900f), label = "sheet")
        val sheetWidth = maxWidth * widthShare
        val side = if (hand == Hand.LEFT) Alignment.BottomStart else Alignment.BottomEnd

        // Tap above the sheet to close it.
        Box(
            Modifier
                .fillMaxSize()
                .background(Nomi.Scrim.copy(alpha = Nomi.Scrim.alpha * (1f - hidden.value)))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close", onClick = close)
        )

        var sheetPx by remember { mutableIntStateOf(0) }
        var dragPx by remember { mutableFloatStateOf(0f) }
        val settle = remember { Animatable(0f) }
        val maxPx = with(density) { maxHeight.toPx() }
        // Let go after dragging the sheet: grow, settle back, or close.
        val release: suspend (Float) -> Unit = { velocity ->
            val pulledUp = dragPx < -with(density) { 48.dp.toPx() } || velocity < -900f
            val pulledDown = dragPx > with(density) { 110.dp.toPx() } || velocity > 1400f
            when {
                resizing -> Unit
                pulledUp && !wrap -> {
                    if (!expanded) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    expanded = true
                }
                pulledDown && expanded && dragPx < with(density) { 320.dp.toPx() } -> expanded = false
                pulledDown -> close()
            }
            settle.snapTo(dragPx.coerceAtLeast(0f))
            dragPx = 0f
            settle.animateTo(0f, spring(stiffness = 900f))
        }
        val dragHandle = Modifier.draggable(
            orientation = Orientation.Vertical,
            state = rememberDraggableState { delta -> dragPx = (dragPx + delta).coerceAtLeast(-maxPx) },
            onDragStopped = { velocity -> release(velocity) },
        )
        // Pulling down on the list once it is scrolled to the top moves the sheet too,
        // so a swipe down anywhere closes it.
        val pullDown = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < 0 && dragPx > 0) {
                        val used = available.y.coerceAtLeast(-dragPx)
                        dragPx += used
                        return Offset(0f, used)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y > 0 && source == NestedScrollSource.UserInput) {
                        dragPx += available.y
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragPx > 0) {
                        release(available.y)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val lift = LiftActions(
            state = drag,
            onStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
            onDrop = {
                val t = drag.thought
                val moved = drag.moved
                val overCloud = drag.overCloud(slop)
                val tile = drag.overTile()
                val choices = PutOff.choices(now)
                drag.cancel()
                when {
                    t == null -> Unit
                    // Held and let go without moving: pick it for sharing.
                    moved < slop -> if (t.isPrivate) {
                        notice = Notice("Private thoughts stay on this phone, so they can't be picked for sharing.", action = null)
                    } else {
                        selection = setOf(t.id)
                    }
                    overCloud -> eat(t)
                    tile != null -> choices.firstOrNull { it.first == tile }?.let { putOff(t, it.first, it.second) }
                }
            },
        )

        val selectActions = SelectionActions(
            selected = selection,
            set = { selection = it },
            share = { ids, withTimes ->
                val picked = env.thoughts.filter { it.id in ids && !it.isPrivate }
                    .map { SharedThought(it.text, it.kind, it.flavour, it.remindAt) }
                if (picked.isNotEmpty()) {
                    val payload = ShareCodec.encode(picked, withTimes)
                    selection = null
                    cheer(Moment.SEND)
                    Sounds.play(Sfx.SEND)
                    onShare(ShareCodec.message(picked.take(ShareCodec.MAX_THOUGHTS), withTimes, ShareCodec.link(payload)))
                }
            },
            done = { ids ->
                selection = null
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                Sounds.play(Sfx.DONE)
                scope.launch { ids.forEach { graph.repo.setDone(it, true) } }
                notice = Notice("${ids.size} done") { ids.forEach { graph.repo.setDone(it, false) } }
            },
            delete = { ids ->
                selection = null
                Sounds.play(Sfx.DELETE)
                scope.launch { ids.forEach { graph.repo.delete(it) } }
                notice = Notice("${ids.size} moved to Recently deleted") { ids.forEach { graph.repo.restore(it) } }
            },
        )

        // The sheet, with the big Nomi perched on it.
        Box(
            Modifier
                .align(side)
                .width(sheetWidth)
                .onSizeChanged { sheetPx = it.height }
                .offset {
                    val slide = hidden.value * (if (sheetPx > 0) sheetPx.toFloat() else maxPx)
                    IntOffset(0, (slide + dragPx.coerceAtLeast(0f) + settle.value).roundToInt())
                }
        ) {
            Column {
                if (cloudPicture != null) Box(Modifier.height(cloudSpace))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .then(if (wrap) Modifier.heightIn(max = room + bottom) else Modifier.height(height + bottom))
                        .nestedScroll(pullDown)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(if (screen is PanelScreen.List && settings.listView == ListView.DETAILED && selection == null) Nomi.Mist else Nomi.White)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* keep taps inside */ }
                        .padding(bottom = bottom)
                ) {
                    CompositionLocalProvider(LocalDensity provides small) {
                    when (screen) {
                        is PanelScreen.List, PanelScreen.Resize -> {
                            val list = screen as? PanelScreen.List ?: PanelScreen.List()
                            ListPanel(
                                env = env,
                                view = settings.listView,
                                dragHandle = dragHandle,
                                keyboardUp = keyboardUp,
                                onView = { v -> graph.settings.update { it.copy(listView = v) } },
                                onOpen = { id -> onNavigate(PanelScreen.Item(id)) },
                                onToggle = { id, done ->
                                    haptic.performHapticFeedback(if (done) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                                    // Ticking off the very last open task gets a little fanfare.
                                    val lastOne = env.thoughts.count { it.kind == Kind.TASK && !it.isDone && !it.isDeleted } == 1
                                    Sounds.play(if (!done) Sfx.UNDONE else if (lastOne) Sfx.ALL_CLEAR else Sfx.DONE)
                                    scope.launch { graph.repo.setDone(id, done) }
                                },
                                onDelete = { id ->
                                    Sounds.play(Sfx.DELETE)
                                    scope.launch { graph.repo.delete(id) }
                                    notice = Notice("Moved to Recently deleted") { graph.repo.restore(id) }
                                },
                                onSettings = {
                                    context.startActivity(io.github.harshaggarwal18.nomi.main.HomeActivity.settingsIntent(context))
                                    onClose()
                                },
                                onClose = close,
                                onMoney = { onNavigate(PanelScreen.Money) },
                                onEdit = { id -> onNavigate(PanelScreen.Edit(id, back = PanelScreen.List())) },
                                onClearDone = { ids ->
                                    Sounds.play(Sfx.DELETE)
                                    scope.launch { graph.repo.deleteAll(ids) }
                                    notice = Notice("Cleared ${ids.size} done · in Recently deleted") { graph.repo.restoreAll(ids) }
                                },
                                withCloud = true,
                                selection = if (resizing) null else selectActions,
                                lift = if (resizing || selection != null || keyboardUp) null else lift,
                                bottom = if (resizing) {
                                    {
                                        ResizeControls(
                                            height = tryHeight,
                                            width = tryWidth,
                                            hand = tryHand,
                                            fits = fitsAbout(min(room, screenH * tryHeight) / fit),
                                            onHeight = { tryHeight = it },
                                            onWidth = { tryWidth = it },
                                            onHand = { tryHand = it },
                                            onReset = {
                                                tryHeight = 0.7f
                                                tryWidth = 1f
                                            },
                                            onDone = {
                                                graph.settings.update { it.copy(panelHeight = tryHeight, panelWidth = tryWidth, hand = tryHand) }
                                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                                onNavigate(PanelScreen.List())
                                            },
                                        )
                                    }
                                } else {
                                    null
                                },
                                composer = {
                                    key(list.editId) {
                                        Composer(
                                            env = env,
                                            editId = list.editId,
                                            autoFocus = list.typing || list.editId != null,
                                            voice = voice,
                                            onStartVoice = onDictate,
                                            onSaved = { id, wasEdit ->
                                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                                Sounds.play(Sfx.NOM)
                                                when {
                                                    wasEdit && list.editFromList -> onNavigate(PanelScreen.List())
                                                    wasEdit -> onNavigate(PanelScreen.Item(id))
                                                    closeAfterSave -> close()
                                                }
                                            },
                                            onCancelEdit = {
                                                list.editId?.let { onNavigate(if (list.editFromList) PanelScreen.List() else PanelScreen.Item(it)) }
                                            },
                                        )
                                    }
                                },
                            )
                        }
                        is PanelScreen.Item -> ItemPanel(
                            env = env,
                            id = screen.id,
                            dragHandle = dragHandle,
                            onBack = { onNavigate(PanelScreen.List()) },
                            onEdit = { onNavigate(PanelScreen.Edit(screen.id, back = PanelScreen.Item(screen.id))) },
                            onDeleted = {
                                Sounds.play(Sfx.DELETE)
                                notice = Notice("Moved to Recently deleted") { graph.repo.restore(screen.id) }
                                onNavigate(PanelScreen.List())
                            },
                        )
                        is PanelScreen.Edit -> EditPanel(
                            env = env,
                            id = screen.id,
                            voice = voice,
                            onDictate = onDictate,
                            dragHandle = dragHandle,
                            onCancel = { onNavigate(screen.back) },
                            onSaved = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                Sounds.play(Sfx.NOM)
                                onNavigate(screen.back)
                            },
                        )
                        PanelScreen.Voice -> VoicePanel(
                            env = env,
                            voice = voice,
                            dragHandle = dragHandle,
                            onStart = onStartVoice,
                            onEdit = { id -> onNavigate(PanelScreen.Edit(id, back = PanelScreen.List())) },
                            onType = { onNavigate(PanelScreen.List(typing = true)) },
                            onDone = close,
                        )
                        is PanelScreen.Incoming -> IncomingPanel(
                            env = env,
                            payload = screen.payload,
                            dragHandle = dragHandle,
                            onSeeList = { onNavigate(PanelScreen.List()) },
                            onClose = close,
                        )
                        PanelScreen.Money, is PanelScreen.MoneyPerson, is PanelScreen.MoneyEdit -> MoneyRoot(
                            env = env,
                            screen = screen,
                            locked = settings.moneyLocked && !private.unlocked,
                            dragHandle = dragHandle,
                            onNavigate = onNavigate,
                            onNotice = { notice = it },
                            onClose = close,
                        )
                        is PanelScreen.Note -> Unit
                    }
                    }
                }
            }
            if (cloudPicture != null) CompositionLocalProvider(LocalDensity provides small) {
                BigCloud(
                    picture = cloudPicture,
                    moment = cloudMoment,
                    momentKey = cloudMomentKey,
                    onMomentEnd = { cloudMoment = null },
                    drag = drag,
                    slop = slop,
                    onTap = close,
                    onHold = if (screen is PanelScreen.List) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onNavigate(PanelScreen.Resize)
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = (-6).dp),
                )
                if (drag.active) DropHint(drag, slop, Modifier.align(Alignment.TopCenter).offset(y = (-48).dp))
            }
            if (resizing) {
                ResizeGrip(
                    hand = tryHand,
                    onDrag = { dx, dy ->
                        val w = with(density) { screenW.toPx() }
                        val h = with(density) { screenH.toPx() }
                        tryWidth = (tryWidth + (if (tryHand == Hand.LEFT) dx else -dx) / w)
                            .coerceIn(NomiSettings.PANEL_WIDTH_MIN, NomiSettings.PANEL_WIDTH_MAX)
                        tryHeight = (tryHeight - dy / h).coerceIn(NomiSettings.PANEL_HEIGHT_MIN, NomiSettings.PANEL_HEIGHT_MAX)
                    },
                    modifier = Modifier
                        .align(if (tryHand == Hand.LEFT) Alignment.TopEnd else Alignment.TopStart)
                        .offset(y = cloudSpace),
                )
            }
        }

        // Drag a task down: times to put it off to, over the typing box.
        val held = drag.thought
        if (held != null && held.kind == Kind.TASK) {
            Box(Modifier.align(side).width(sheetWidth).padding(bottom = bottom)) {
                CompositionLocalProvider(LocalDensity provides small) {
                    PutOffTiles(
                        drag = drag,
                        choices = PutOff.choices(now),
                        now = now,
                        use24h = env.use24h,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (resizing) ThumbReach(hand = tryHand, bottomInset = bottom)
        CompositionLocalProvider(LocalDensity provides small) { LiftedCard(drag) }

        AnimatedVisibility(
            visible = notice != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottom + 150.dp, start = 16.dp, end = 16.dp),
        ) {
            val shown = notice
            if (shown != null) {
                UndoPill(shown.text, shown.action) {
                    notice = null
                    shown.run?.let { run ->
                        Sounds.play(Sfx.UNDO)
                        scope.launch { run() }
                    }
                }
            }
        }
    }
}

/** How much of the big Nomi stands above the sheet. */
val CLOUD_ABOVE = 64.dp

/** Nomi's face over the list sums it up: hungry when empty, worried when late, full when done. */
@androidx.annotation.DrawableRes
fun listFace(env: PanelEnv): Int {
    val groups = Board.group(env.thoughts, env.now)
    val open = listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME).sumOf { groups[it].orEmpty().size }
    val doneToday = groups[Group.DONE].orEmpty().count { it.doneAt?.toLocalDate() == env.now.toLocalDate() }
    // With an outfit on, the big buddy stays dressed too.
    if (NomiArt.outfit != null) return NomiArt.portrait
    return when {
        open == 0 && doneToday > 0 -> NomiArt.full
        groups[Group.OVERDUE].orEmpty().isNotEmpty() -> NomiArt.faceWorried
        env.thoughts.isEmpty() -> NomiArt.hungry
        else -> NomiArt.portrait
    }
}

/** Roughly how many thoughts show at once in a sheet this tall, for the resize screen. */
private fun fitsAbout(sheet: Dp): Int = ((sheet - 250.dp) / 66.dp).toInt().coerceAtLeast(1)

/** A dark pill with one action, used for Undo. */
@Composable
fun UndoPill(message: String, action: String? = "Undo", onAction: () -> Unit) {
    Row(
        Modifier
            .background(Nomi.Night, RoundedCornerShape(18.dp))
            .padding(start = 18.dp, end = if (action != null) 6.dp else 18.dp, top = if (action != null) 0.dp else 14.dp, bottom = if (action != null) 0.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, color = Nomi.NightInk, modifier = Modifier.weight(1f, fill = false))
        if (action != null) {
            Text(
                action,
                color = Nomi.Star,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            )
        }
    }
}

/**
 * The top strip of every sheet: a grab handle, then whatever [content] puts beside it.
 * Dragging anywhere on it moves the sheet.
 */
@Composable
fun SheetTop(dragHandle: Modifier, modifier: Modifier = Modifier, grabBar: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .then(dragHandle)
            .semantics { contentDescription = "Drag to resize or close" }
    ) {
        if (grabBar) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0x332B1A0E)))
            }
        }
        content()
    }
}

/** Space that pushes the rest of a Row to the far side. */
@Composable
fun Gap(width: Dp) = Box(Modifier.width(width))

/**
 * Two fingers spread: Detailed. Two fingers pinch: Simple. One finger still scrolls and swipes,
 * because single-finger events are left alone.
 */
fun Modifier.pinchToSwitch(onSpread: () -> Unit, onPinch: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        var fired = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
                zoom *= event.calculateZoom()
                if (!fired && zoom > 1.25f) {
                    fired = true
                    onSpread()
                } else if (!fired && zoom < 0.8f) {
                    fired = true
                    onPinch()
                }
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}
