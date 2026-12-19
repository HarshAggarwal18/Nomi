package io.github.harshaggarwal18.nomi.panel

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
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.Nomi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** What the panel is showing. */
sealed interface PanelScreen {
    /** The list, with the composer at the bottom. [typing] opens the keyboard straight away. */
    data class List(val typing: Boolean = false, val editId: Long? = null) : PanelScreen
    data class Item(val id: Long) : PanelScreen
    /** Nomi is being held: listen, then save what was said. */
    data object Voice : PanelScreen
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
)

/**
 * The panel is a sheet that rises from the bottom of the screen, where the thumb is.
 * Drag its top edge up for more room, down to close. Tapping above it, pressing back or
 * tapping Nomi also closes it. Anything typed is kept as a draft.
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

    // A deleted thought can be brought back for a few seconds.
    var undoDelete by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(undoDelete) {
        if (undoDelete != null) {
            delay(4_000)
            undoDelete = null
        }
    }

    // Slide in on open, slide out on close. 1 = fully hidden below the screen.
    val hidden = remember { Animatable(1f) }
    LaunchedEffect(Unit) { hidden.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 700f)) }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                hidden.animateTo(1f, tween(170))
                onClose()
            }
        }
    }
    LaunchedEffect(closeSignal) { if (closeSignal > 0) close() }

    var expanded by remember { mutableStateOf(false) }
    val back: () -> Unit = {
        when {
            screen is PanelScreen.Item -> onNavigate(PanelScreen.List())
            screen is PanelScreen.List && screen.editId != null -> onNavigate(PanelScreen.Item(screen.editId))
            else -> close()
        }
    }
    BackHandler(onBack = back)

    val env = PanelEnv(
        now = now,
        use24h = DateFormat.is24HourFormat(context),
        thoughts = thoughts.orEmpty(),
        private = private,
        hand = settings.hand,
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val bottom = with(density) { WindowInsets.ime.union(WindowInsets.navigationBars).getBottom(this).toDp() }
        val keyboardUp = with(density) { WindowInsets.ime.getBottom(this) } > 0
        val room = maxHeight - top - bottom - 12.dp
        // Listening and a single thought are as tall as their content; the list takes 70%.
        val wrap = screen is PanelScreen.Voice || screen is PanelScreen.Item
        val target: Dp = when {
            expanded || keyboardUp -> room
            else -> min(room, maxHeight * 0.7f)
        }
        val height by animateDpAsState(target, spring(dampingRatio = 0.9f, stiffness = 900f), label = "sheet")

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

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { sheetPx = it.height }
                .offset {
                    val slide = hidden.value * (if (sheetPx > 0) sheetPx.toFloat() else maxPx)
                    IntOffset(0, (slide + dragPx.coerceAtLeast(0f) + settle.value).roundToInt())
                }
                .then(if (wrap) Modifier.heightIn(max = room + bottom) else Modifier.height(height + bottom))
                .nestedScroll(pullDown)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(if (screen is PanelScreen.List && settings.listView == ListView.DETAILED) Nomi.Mist else Nomi.White)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* keep taps inside */ }
                .padding(bottom = bottom)
        ) {
            when (screen) {
                is PanelScreen.List -> ListPanel(
                    env = env,
                    view = settings.listView,
                    dragHandle = dragHandle,
                    keyboardUp = keyboardUp,
                    onView = { v -> graph.settings.update { it.copy(listView = v) } },
                    onOpen = { id -> onNavigate(PanelScreen.Item(id)) },
                    onToggle = { id, done ->
                        haptic.performHapticFeedback(if (done) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                        scope.launch { graph.repo.setDone(id, done) }
                    },
                    onDelete = { id ->
                        scope.launch { graph.repo.delete(id) }
                        undoDelete = id
                    },
                    onSettings = {
                        context.startActivity(io.github.harshaggarwal18.nomi.main.MainActivity.settingsIntent(context))
                        onClose()
                    },
                    onClose = close,
                    composer = {
                        key(screen.editId) { Composer(
                            env = env,
                            editId = screen.editId,
                            autoFocus = screen.typing || screen.editId != null,
                            voice = voice,
                            onStartVoice = onStartVoice,
                            onSaved = { id, wasEdit ->
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                when {
                                    wasEdit -> onNavigate(PanelScreen.Item(id))
                                    closeAfterSave -> close()
                                }
                            },
                            onCancelEdit = { screen.editId?.let { onNavigate(PanelScreen.Item(it)) } },
                        ) }
                    },
                )
                is PanelScreen.Item -> ItemPanel(
                    env = env,
                    id = screen.id,
                    dragHandle = dragHandle,
                    onBack = { onNavigate(PanelScreen.List()) },
                    onEdit = { onNavigate(PanelScreen.List(typing = true, editId = screen.id)) },
                    onDeleted = {
                        undoDelete = screen.id
                        onNavigate(PanelScreen.List())
                    },
                )
                PanelScreen.Voice -> VoicePanel(
                    env = env,
                    voice = voice,
                    dragHandle = dragHandle,
                    onStart = onStartVoice,
                    onEdit = { id -> onNavigate(PanelScreen.List(typing = true, editId = id)) },
                    onType = { onNavigate(PanelScreen.List(typing = true)) },
                    onDone = close,
                )
            }
        }

        AnimatedVisibility(
            visible = undoDelete != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottom + 150.dp),
        ) {
            UndoPill("Moved to Recently deleted") {
                val id = undoDelete
                undoDelete = null
                if (id != null) scope.launch { graph.repo.restore(id) }
            }
        }
    }
}

/** A dark pill with one action, used for Undo. */
@Composable
fun UndoPill(message: String, action: String = "Undo", onAction: () -> Unit) {
    Row(
        Modifier
            .background(Nomi.Night, RoundedCornerShape(18.dp))
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(message, color = Nomi.NightInk)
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

/**
 * The top strip of every sheet: a grab handle, then whatever [content] puts beside it.
 * Dragging anywhere on it moves the sheet.
 */
@Composable
fun SheetTop(dragHandle: Modifier, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .then(dragHandle)
            .semantics { contentDescription = "Drag to resize or close" }
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0x332B1A0E)))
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
