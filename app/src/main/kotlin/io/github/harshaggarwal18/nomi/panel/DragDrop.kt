package io.github.harshaggarwal18.nomi.panel

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.ui.NomiMoment
import io.github.harshaggarwal18.nomi.ui.OutfitGif
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.PutOffChoice
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Nunito
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * A thought lifted off the list by holding it. It follows the finger until it is dropped on
 * Nomi (done), on a time (put off), or anywhere else (nothing happens). Holding and letting go
 * without moving selects it instead.
 *
 * All positions are in the panel's root coordinates, which cover the whole screen.
 */
class DragState {
    var thought by mutableStateOf<Thought?>(null)
        private set
    /** Where the finger is. */
    var pointer by mutableStateOf(Offset.Zero)
        private set
    /** How far the finger has travelled since lifting, to tell a drag from a hold. */
    var moved by mutableFloatStateOf(0f)
        private set
    /** Where the finger held the card, so the card does not jump under it. */
    var grab: Offset = Offset.Zero
        private set
    var size: IntSize = IntSize.Zero
        private set

    /** The big Nomi's bounds, and the put-off tiles', set as they are laid out. */
    var cloud: Rect = Rect.Zero
    val tiles = HashMap<PutOffChoice, Rect>()

    val active: Boolean get() = thought != null

    fun start(t: Thought, at: Offset, grabAt: Offset, cardSize: IntSize) {
        thought = t
        pointer = at
        grab = grabAt
        size = cardSize
        moved = 0f
    }

    fun move(by: Offset) {
        pointer += by
        moved += by.getDistance()
    }

    fun cancel() {
        thought = null
        moved = 0f
        tiles.clear()
    }

    /** Over Nomi, with some room to spare: a thumb is not precise. */
    fun overCloud(slop: Float): Boolean =
        thought != null && moved > slop && cloud != Rect.Zero && cloud.inflate(slop * 3).contains(pointer)

    fun overTile(): PutOffChoice? =
        if (thought?.kind != Kind.TASK) null else tiles.entries.firstOrNull { it.value.contains(pointer) }?.key
}

/** What the list needs to let rows be lifted. */
class LiftActions(val state: DragState, val onStart: () -> Unit, val onDrop: () -> Unit)

/**
 * Hold a row for a moment to lift it. Until then the row scrolls, swipes and taps as usual.
 * Once lifted, every touch goes to the drag, so the row underneath neither opens nor swipes.
 */
fun Modifier.liftable(id: Long, thought: () -> Thought, lift: () -> LiftActions?, coords: () -> LayoutCoordinates?): Modifier =
    // Keyed on the row alone: lifting redraws the panel, and restarting here mid-gesture would
    // lose the finger's release and leave the card stuck in the air. The latest thought and
    // actions are read when they are needed instead.
    pointerInput(id) {
        awaitEachGesture2 { downAt ->
            val actions = lift() ?: return@awaitEachGesture2 null
            val c = coords() ?: return@awaitEachGesture2 null
            actions.state.start(thought(), c.localToRoot(downAt), downAt, c.size)
            actions.onStart()
            object : LiftCallbacks {
                override fun move(by: Offset) = actions.state.move(by)
                override fun end() = (lift() ?: actions).onDrop()
                override fun cancel() = actions.state.cancel()
            }
        }
    }

private interface LiftCallbacks {
    fun move(by: Offset)
    fun end()
    fun cancel()
}

/**
 * Waits for a long press in the Initial pass, before the row's own handlers act, then owns the
 * gesture. A move past the touch slop or a lift before the timeout leaves the gesture alone.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.awaitEachGesture2(
    onLongPress: (Offset) -> LiftCallbacks?,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        val outcome = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) return@withTimeoutOrNull false
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                if (!change.pressed || change.isConsumed) return@withTimeoutOrNull false
                if ((change.position - down.position).getDistance() > slop) return@withTimeoutOrNull false
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
        if (outcome != null) return@awaitEachGesture
        val callbacks = onLongPress(down.position) ?: return@awaitEachGesture
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                callbacks.cancel()
                return@awaitEachGesture
            }
            val by = change.positionChange()
            change.consume()
            if (!change.pressed) {
                callbacks.end()
                return@awaitEachGesture
            }
            if (by != Offset.Zero) callbacks.move(by)
        }
    }
}

/** The lifted card, drawn over everything under the finger, tilted a little as if picked up. */
@Composable
fun LiftedCard(drag: DragState) {
    val t = drag.thought ?: return
    val density = LocalDensity.current
    val width = with(density) { drag.size.width.toDp() }
    Row(
        Modifier
            .offset { (drag.pointer - drag.grab).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
            .width(width)
            .rotate(-2.5f)
            .scale(1.03f)
            .shadow(14.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(if (t.kind == Kind.NOTE) Nomi.Dough else Nomi.White)
            .border(2.dp, Nomi.Cocoa, RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NomiPicture(NomiArt.icon(t.flavour, t.kind), 36.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            if (t.isPrivate) "Private " + if (t.kind == Kind.NOTE) "note" else "task" else t.text,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The big Nomi perched on top of the panel. Tap: close. Hold: fit the panel to your thumb.
 * While a thought is being dragged it opens its mouth, and drawing near makes it hungry.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigCloud(
    @DrawableRes picture: Int,
    moment: Moment? = null,
    momentKey: Int = 0,
    onMomentEnd: () -> Unit = {},
    drag: DragState?,
    slop: Float,
    onTap: () -> Unit,
    onHold: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val over = drag?.overCloud(slop) == true
    val dragging = drag?.active == true
    val scale by animateFloatAsState(if (over) 1.14f else if (dragging) 1.05f else 1f, label = "cloud")
    Box(
        modifier
            .size(124.dp)
            .onGloballyPositioned { if (drag != null) drag.cloud = it.boundsInRoot() },
        contentAlignment = Alignment.Center,
    ) {
        if (dragging) {
            Canvas(Modifier.size(132.dp)) {
                drawCircle(
                    color = if (over) Nomi.Star else Nomi.White,
                    style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
            }
        }
        val pictureModifier = Modifier
            .scale(scale)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Close",
                onLongClickLabel = if (onHold != null) "Fit the panel to your thumb" else null,
                onLongClick = onHold,
                onClick = onTap,
            )
            .semantics { contentDescription = "Nomi" }
        // Wearing a GIF of your own: it plays once as the panel opens.
        val gif = if (picture == NomiArt.CUSTOM) NomiArt.customAnimation else null
        var gifPlayed by remember(gif) { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(dragging) { if (dragging) gifPlayed = true }
        if (moment != null && !dragging) {
            NomiMoment(moment, 112.dp, pictureModifier, key = momentKey, rest = picture, onEnd = onMomentEnd)
        } else if (gif != null && !gifPlayed && !dragging) {
            OutfitGif(gif, 112.dp, pictureModifier, onEnd = { gifPlayed = true }) { NomiPicture(picture, 112.dp, pictureModifier) }
        } else {
            NomiPicture(if (dragging) NomiArt.hungry else picture, 112.dp, pictureModifier)
        }
    }
}

/** The hint over Nomi while dragging: where to drop. */
@Composable
fun DropHint(drag: DragState, slop: Float, modifier: Modifier = Modifier) {
    val t = drag.thought ?: return
    val over = drag.overCloud(slop)
    Text(
        if (t.kind == Kind.TASK) "Drop it on me to finish" else "Drop it on me to clear it",
        style = MaterialTheme.typography.labelLarge,
        color = if (over) Nomi.Cocoa else Nomi.NightInk,
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (over) Nomi.Star else Nomi.Night)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    )
}

/**
 * Drag a task down: three times to put it off to. They cover the typing box while a task is
 * held, which is where the thumb already is.
 */
@Composable
fun PutOffTiles(drag: DragState, choices: List<Pair<PutOffChoice, LocalDateTime>>, now: LocalDateTime, use24h: Boolean, modifier: Modifier = Modifier) {
    val hover = drag.overTile()
    Column(
        modifier
            .fillMaxWidth()
            .background(Nomi.Sheet)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Put it off?", style = MaterialTheme.typography.headlineSmall, fontSize = 19.sp)
            Spacer(Modifier.width(8.dp))
            Text("Drop it on a time below", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 2.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { (choice, at) ->
                val on = hover == choice
                Column(
                    Modifier
                        .weight(1f)
                        .height(80.dp)
                        .onGloballyPositioned { drag.tiles[choice] = it.boundsInRoot() }
                        .scale(if (on) 1.05f else 1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (on) Nomi.Star else Nomi.Mist)
                        .border(2.dp, if (on) Nomi.Cocoa else Nomi.Segment, RoundedCornerShape(18.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(putOffName(choice), fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = 17.sp, color = Nomi.Cocoa, textAlign = TextAlign.Center)
                    Text(
                        putOffTime(choice, at, now, use24h),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (on) Nomi.Cocoa else Nomi.Muted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

fun putOffName(choice: PutOffChoice): String = when (choice) {
    PutOffChoice.TONIGHT -> "Tonight"
    PutOffChoice.IN_AN_HOUR -> "In 1 hour"
    PutOffChoice.TOMORROW -> "Tomorrow"
    PutOffChoice.WEEKEND -> "Weekend"
}

fun putOffTime(choice: PutOffChoice, at: LocalDateTime, now: LocalDateTime, use24h: Boolean): String = when (choice) {
    PutOffChoice.WEEKEND -> at.format(java.time.format.DateTimeFormatter.ofPattern("EEE")) + " " + TimeLabel.time(at, use24h)
    else -> TimeLabel.time(at, use24h)
}
