package io.github.harshaggarwal18.nomi.panel

import io.github.harshaggarwal18.nomi.graph
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import io.github.harshaggarwal18.nomi.core.ShareCodec
import io.github.harshaggarwal18.nomi.ui.ClayButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.Board
import io.github.harshaggarwal18.nomi.core.Group
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.SectionLabel
import io.github.harshaggarwal18.nomi.ui.Segmented
import io.github.harshaggarwal18.nomi.ui.SoftIconButton
import io.github.harshaggarwal18.nomi.ui.TickCircle
import kotlin.math.abs
import kotlin.math.roundToInt

/** Picking thoughts to share, tick off or delete together. [selected] is null when not picking. */
class SelectionActions(
    val selected: Set<Long>?,
    val set: (Set<Long>?) -> Unit,
    val share: (ids: Set<Long>, withTimes: Boolean) -> Unit,
    val done: (Set<Long>) -> Unit,
    val delete: (Set<Long>) -> Unit,
)

/**
 * Tap Nomi: every task and note, in Simple or Detailed, with the typing box at the bottom.
 * Everything you do often sits in the lower half of the sheet, within reach of one thumb.
 */
@Composable
fun ListPanel(
    env: PanelEnv,
    view: ListView,
    dragHandle: Modifier,
    keyboardUp: Boolean,
    onView: (ListView) -> Unit,
    onOpen: (Long) -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onSettings: () -> Unit,
    onClose: () -> Unit,
    composer: @Composable () -> Unit,
    onMoney: () -> Unit = {},
    /** The big Nomi sits above the header, so the header leaves room for it and has no grab bar. */
    withCloud: Boolean = false,
    selection: SelectionActions? = null,
    lift: LiftActions? = null,
    /** Replaces the typing box and the bar under it, as the resize controls do. */
    bottom: (@Composable () -> Unit)? = null,
    /** Double-tap a row: change its words. */
    onEdit: (Long) -> Unit = {},
    /** "Clear" in the Done group: these finished thoughts move to Recently deleted. */
    onClearDone: (List<Long>) -> Unit = {},
) {
    val groups = Board.group(env.thoughts, env.now)
    val picking = selection?.selected != null
    val detailed = view == ListView.DETAILED && !picking
    // Tapping a row opens its actions under it; one row at a time.
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    if (picking && expanded != null) expanded = null
    val previews by androidx.compose.ui.platform.LocalContext.current.graph.previews.all.collectAsState()
    val rowActions = RowActions(env, onOpen, onToggle, onDelete, selection, lift, expanded, { expanded = it }, onEdit, onClearDone, previews)

    Column(Modifier.fillMaxSize()) {
        SheetTop(dragHandle, grabBar = !withCloud) {
            if (withCloud) CloudHeader(env, groups, detailed, selection) else ListHeader(env, groups, detailed)
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pinchToSwitch(onSpread = { onView(ListView.DETAILED) }, onPinch = { onView(ListView.SIMPLE) })
        ) {
            if (env.thoughts.isEmpty()) {
                EmptyList()
            } else {
                LazyColumn(
                    // Newest things sit nearest the thumb is not how lists are read, so the list
                    // reads top-down as usual; the sheet just starts low.
                    contentPadding = PaddingValues(start = if (detailed) 12.dp else 16.dp, end = if (detailed) 12.dp else 16.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(if (detailed) 8.dp else 0.dp),
                ) {
                    if (detailed) detailedItems(groups, rowActions) else simpleItems(groups, rowActions)
                }
            }
        }

        // The typing box and the bar under it sit on the sheet in both views, like a chat app's.
        Column(Modifier.fillMaxWidth().background(Nomi.Sheet)) {
            when {
                bottom != null -> bottom()
                picking -> SelectionBar(env, selection)
                else -> {
                    composer()
                    if (!keyboardUp) BottomBar(env.hand, view, onView, onSettings, onMoney, onClose)
                }
            }
        }
    }
}

/** Thoughts that can be picked for sharing: open, and not private. */
private fun pickable(env: PanelEnv): List<Thought> = env.thoughts.filter { !it.isDone && !it.isDeleted && !it.isPrivate }

/**
 * Under the big Nomi: the lock on one side, the pick button on the other, and the count in
 * the middle. While picking, Cancel and All take their places.
 */
@Composable
private fun CloudHeader(env: PanelEnv, groups: Map<Group, List<Thought>>, detailed: Boolean, selection: SelectionActions?) {
    val picked = selection?.selected
    val pickable = pickable(env)
    val anyPrivate = env.thoughts.any { it.isPrivate }
    Box(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 12.dp)) {
        if (picked != null) {
            TextAction("Cancel", Modifier.align(Alignment.CenterStart)) { selection.set(null) }
            val all = pickable.map { it.id }.toSet()
            TextAction(if (picked.containsAll(all) && all.isNotEmpty()) "None" else "All", Modifier.align(Alignment.CenterEnd)) {
                selection.set(if (picked.containsAll(all)) emptySet() else all)
            }
        } else {
            if (anyPrivate) {
                val unlocked = env.private.unlocked
                SoftIconButton(
                    if (unlocked) Icons.Unlock else Icons.Lock,
                    if (unlocked) "Hide private thoughts again" else "Show private thoughts",
                    onClick = { if (unlocked) env.private.lock() else env.private.unlock {} },
                    modifier = Modifier.align(Alignment.CenterStart),
                    background = if (unlocked) Nomi.TodayBg else if (detailed) Nomi.White else Nomi.Mist,
                )
            }
            if (selection != null && pickable.isNotEmpty()) {
                SoftIconButton(
                    Icons.Select,
                    "Pick thoughts to share",
                    onClick = { selection.set(emptySet()) },
                    modifier = Modifier.align(Alignment.CenterEnd),
                    background = if (detailed) Nomi.White else Nomi.Mist,
                )
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (picked != null) {
            Text(
                if (picked.isEmpty()) "Pick thoughts" else "${picked.size} selected",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            val privateCount = env.thoughts.count { it.isPrivate && !it.isDone }
            Text(
                if (privateCount > 0) "$privateCount private ${if (privateCount == 1) "thought" else "thoughts"}, not shareable" else "Tap thoughts to pick them",
                style = MaterialTheme.typography.labelMedium,
                color = Nomi.Muted,
            )
        } else {
            val (title, sub, ink) = summary(env, groups)
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text(sub, style = MaterialTheme.typography.labelMedium, color = ink, textAlign = TextAlign.Center)
        }
    }
}

/** The words under Nomi: how the list is doing. */
private fun summary(env: PanelEnv, groups: Map<Group, List<Thought>>): Triple<String, String, Color> {
    val open = listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME).sumOf { groups[it].orEmpty().size }
    val overdue = groups[Group.OVERDUE].orEmpty().size
    val notes = groups[Group.NOTES].orEmpty().size
    val doneToday = groups[Group.DONE].orEmpty().count { it.doneAt?.toLocalDate() == env.now.toLocalDate() }
    val hidden = env.thoughts.count { !env.private.canRead(it) && !it.isDone }
    val (sub, ink) = when {
        open == 0 && doneToday > 0 -> "Nothing left to do" to Nomi.Success
        overdue > 0 -> "$overdue overdue, ${open - overdue} more to do" to Nomi.Overdue
        open == 0 && notes == 0 -> "Empty for now" to Nomi.Muted
        else -> "$open to do, $notes ${if (notes == 1) "note" else "notes"}" to Nomi.Muted
    }
    return Triple(
        if (open == 0 && doneToday > 0) "All eaten up" else "Your thoughts",
        sub + if (hidden > 0) " \u00B7 $hidden private" else "",
        ink,
    )
}

@Composable
private fun TextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Nomi.Caramel,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 10.dp, vertical = 12.dp),
    )
}

@Composable
private fun ListHeader(env: PanelEnv, groups: Map<Group, List<Thought>>, detailed: Boolean) {
    val anyPrivate = env.thoughts.any { it.isPrivate }
    val (title, sub, ink) = summary(env, groups)
    Row(
        Modifier.padding(start = 16.dp, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NomiPicture(listFace(env), 40.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text(sub, style = MaterialTheme.typography.labelMedium, color = ink)
        }
        if (anyPrivate) {
            val unlocked = env.private.unlocked
            SoftIconButton(
                if (unlocked) Icons.Unlock else Icons.Lock,
                if (unlocked) "Hide private thoughts again" else "Show private thoughts",
                onClick = { if (unlocked) env.private.lock() else env.private.unlock {} },
                background = if (unlocked) Nomi.TodayBg else if (detailed) Nomi.White else Nomi.Mist,
            )
        }
    }
}

/** Settings, Money, the view switch and close: at the very bottom, where the thumb rests. */
@Composable
private fun BottomBar(hand: Hand, view: ListView, onView: (ListView) -> Unit, onSettings: () -> Unit, onMoney: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val closeButton: @Composable () -> Unit = { SoftIconButton(Icons.Down, "Close", onClose) }
        val settingsButton: @Composable () -> Unit = { SoftIconButton(Icons.Settings, "Settings", onSettings) }
        val moneyButton: @Composable () -> Unit = { SoftIconButton(Icons.Money, "Money: who owes whom", onMoney) }
        val views: @Composable RowScope.() -> Unit = {
            Segmented(
                options = listOf(ListView.SIMPLE, ListView.DETAILED),
                selected = view,
                label = { if (it == ListView.SIMPLE) "Simple" else "Detailed" },
                onSelect = onView,
                modifier = Modifier.weight(1f),
            )
        }
        if (hand == Hand.LEFT) {
            closeButton()
            views()
            moneyButton()
            settingsButton()
        } else {
            settingsButton()
            moneyButton()
            views()
            closeButton()
        }
    }
}

/** While picking: share the picked thoughts as a link, or tick off or delete them together. */
@Composable
private fun SelectionBar(env: PanelEnv, selection: SelectionActions) {
    val ids = selection.selected.orEmpty()
    val picked = env.thoughts.filter { it.id in ids }
    var withTimes by remember { mutableStateOf(true) }
    val n = picked.size
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HorizontalDivider(color = Nomi.Line)
        if (picked.any { it.remindAt != null && it.kind == Kind.TASK }) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable(role = Role.Switch) { withTimes = !withTimes },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Send reminder times too", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Switch(
                    checked = withTimes,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = Nomi.Toggle, uncheckedThumbColor = Nomi.Muted, uncheckedTrackColor = Nomi.White, uncheckedBorderColor = Nomi.Muted),
                )
            }
        }
        if (n > ShareCodec.MAX_THOUGHTS) {
            Text("A link holds ${ShareCodec.MAX_THOUGHTS} thoughts, so the first ${ShareCodec.MAX_THOUGHTS} go.", style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tasks = picked.filter { it.kind == Kind.TASK }.map { it.id }.toSet()
            val doneButton: @Composable () -> Unit = {
                SoftIconButton(Icons.Check, "Mark ${tasks.size} done", onClick = { if (tasks.isNotEmpty()) selection.done(tasks) })
            }
            val deleteButton: @Composable () -> Unit = {
                SoftIconButton(Icons.Trash, "Delete $n", onClick = { if (ids.isNotEmpty()) selection.delete(ids) })
            }
            val shareButton: @Composable RowScope.() -> Unit = {
                ClayButton(
                    if (n == 0) "Pick some first" else "Share $n ${if (n == 1) "thought" else "thoughts"}",
                    onClick = { selection.share(ids, withTimes) },
                    enabled = n > 0,
                    modifier = Modifier.weight(1f),
                    leading = { Icon(Icons.Share, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(20.dp)) },
                )
            }
            if (env.hand == Hand.LEFT) {
                shareButton()
                deleteButton()
                doneButton()
            } else {
                doneButton()
                deleteButton()
                shareButton()
            }
        }
    }
}

@Composable
private fun EmptyList() {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NomiPicture(NomiArt.hungry, 112.dp)
        Spacer(Modifier.height(10.dp))
        Text("Nomi is hungry", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "Type your first thought below. Next time, hold Nomi and just say it.",
            style = MaterialTheme.typography.bodyMedium,
            color = Nomi.CocoaBody,
        )
    }
}

/** What a row can do. Kept together so both views behave the same. */
private class RowActions(
    val env: PanelEnv,
    private val onOpen: (Long) -> Unit,
    val toggle: (Long, Boolean) -> Unit,
    val delete: (Long) -> Unit,
    val selection: SelectionActions?,
    val lift: LiftActions?,
    val expanded: Long?,
    private val setExpanded: (Long?) -> Unit,
    private val onEdit: (Long) -> Unit,
    val clearDone: (List<Long>) -> Unit,
    val previews: Map<String, io.github.harshaggarwal18.nomi.data.LinkPreviewEntity> = emptyMap(),
) {
    /** The thought with its links taken out of the words, when they show as previews below. */
    fun shown(t: Thought): Thought = t.copy(text = shownText(t, previews))

    val picking: Boolean get() = selection?.selected != null

    fun isPicked(t: Thought) = selection?.selected?.contains(t.id) == true

    fun isExpanded(t: Thought) = !picking && expanded == t.id

    /** The full screen for one thought: reminders, private, snooze. */
    fun more(id: Long) {
        setExpanded(null)
        onOpen(id)
    }

    fun edit(id: Long) {
        setExpanded(null)
        onEdit(id)
    }

    fun collapse() = setExpanded(null)

    /** Tapping a row shows its actions (tap again to hide them), or picks it while picking. */
    fun open(id: Long) {
        val sel = selection?.selected
        if (sel == null) {
            setExpanded(if (expanded == id) null else id)
            return
        }
        val t = env.thoughts.firstOrNull { it.id == id } ?: return
        if (t.isPrivate || t.isDone) return
        selection.set(if (id in sel) sel - id else sel + id)
    }
}

/** The tick, or while picking, a round checkbox. Private thoughts cannot be picked. */
@Composable
private fun RowTick(t: Thought, a: RowActions) {
    if (!a.picking) {
        TickCircle(t.isDone, t.text, onToggle = { a.toggle(t.id, !t.isDone) })
        return
    }
    val on = a.isPicked(t)
    val can = !t.isPrivate
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = can, role = Role.Checkbox) { a.open(t.id) }
            .semantics {
                contentDescription = (if (on) "Picked: " else "Pick: ") + if (t.isPrivate) "private thought" else t.text
                stateDescription = if (on) "Picked" else "Not picked"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .alpha(if (can) 1f else 0.35f)
                .clip(RoundedCornerShape(8.dp))
                .background(if (on) Nomi.Star else Nomi.White)
                .border(2.5.dp, if (on) Nomi.Cocoa else Nomi.Muted, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (on) Icon(Icons.Check, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Holding a row lifts it: drag it up into Nomi, down onto a time, or let go to pick it.
 * The row stays behind, faded, until the card is dropped.
 */
@Composable
private fun Liftable(t: Thought, a: RowActions, content: @Composable () -> Unit) {
    val lift = a.lift
    if (lift == null || a.picking || t.isDone || !a.env.private.canRead(t)) {
        content()
        return
    }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestThought by rememberUpdatedState(t)
    val latestLift by rememberUpdatedState(lift)
    Box(
        Modifier
            .onGloballyPositioned { coords = it }
            .liftable(t.id, { latestThought }, { latestLift }) { coords }
            .alpha(if (lift.state.thought?.id == t.id) 0.25f else 1f)
    ) { content() }
}

// ---------- Simple ----------

private fun LazyListScope.simpleItems(groups: Map<Group, List<Thought>>, a: RowActions) {
    val tasks = listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME).flatMap { groups[it].orEmpty() }
    items(tasks, key = { it.id }) { t ->
        Column {
            Liftable(t, a) {
                SwipeRow(t, a, background = Nomi.Sheet) {
                    Column {
                        SimpleRow(t, a)
                        RowStrip(t, a)
                    }
                }
            }
            HorizontalDivider(color = Nomi.Line)
        }
    }

    val notes = groups[Group.NOTES].orEmpty()
    if (notes.isNotEmpty()) {
        item(key = "notes-label") { SectionLabel("Notes", modifier = Modifier.padding(top = 14.dp, bottom = 6.dp).semantics { heading() }) }
        items(notes, key = { it.id }) { n ->
            Liftable(n, a) {
                SwipeRow(n, a, background = Nomi.Sheet) {
                    if (!a.env.private.canRead(n)) {
                        LockedRow(n, a, compact = true)
                    } else Column {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .rowTap(n, a)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(3.dp).heightIn(min = 24.dp).background(if (n.isPrivate) Nomi.Caramel else Nomi.Star))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ThoughtWords(a.shown(n), MaterialTheme.typography.bodyLarge, Modifier.weight(1f, fill = false), full = a.isExpanded(n), maxLines = if (a.isExpanded(n)) Int.MAX_VALUE else 2)
                                    if (!n.details.isNullOrBlank() && !a.isExpanded(n)) DetailsMark()
                                }
                                if (a.isExpanded(n)) Details(n)
                                RowLinks(n, big = false, copy = a.isExpanded(n))
                            }
                            if (n.isPrivate) PrivateMark()
                            if (a.picking) RowTick(n, a)
                        }
                        RowStrip(n, a)
                    }
                }
            }
        }
    }
    doneSection(groups[Group.DONE].orEmpty(), a)
}

@Composable
private fun SimpleRow(t: Thought, a: RowActions) {
    if (!a.env.private.canRead(t)) {
        LockedRow(t, a, compact = false)
        return
    }
    val env = a.env
    val late = t.isOverdue(env.now)
    val soon = t.remindAt?.toLocalDate() == env.now.toLocalDate()
    val open = a.isExpanded(t)
    HandRow(env.hand, tick = { RowTick(t, a) }) {
        NomiPicture(NomiArt.icon(t.flavour, t.kind), 30.dp, Modifier.padding(top = 9.dp).alpha(if (t.isDone) 0.45f else 1f))
        Spacer(Modifier.width(10.dp))
        Column(
            Modifier
                .weight(1f)
                .rowTap(t, a)
                .padding(top = 2.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // One line (two at most) until tapped; a tap shows every word, the details and the actions.
            Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                ThoughtWords(
                    a.shown(t),
                    MaterialTheme.typography.bodyLarge,
                    Modifier.weight(1f),
                    color = if (t.isDone) Nomi.Faded else Nomi.Cocoa,
                    decoration = if (t.isDone) TextDecoration.LineThrough else null,
                    full = open,
                    maxLines = if (open) Int.MAX_VALUE else 2,
                )
                if (!t.details.isNullOrBlank() && !open) DetailsMark()
                if (t.isPrivate) PrivateMark()
                t.remindAt?.let { at ->
                    Spacer(Modifier.width(6.dp))
                    val label = if (at.toLocalDate() == env.now.toLocalDate()) TimeLabel.time(at, env.use24h) else TimeLabel.day(at, env.now)
                    Pill(
                        label,
                        when {
                            t.isDone -> Nomi.Line
                            late -> Nomi.OverdueBg
                            soon -> Nomi.TodayBg
                            else -> Nomi.Line
                        },
                        when {
                            t.isDone -> Nomi.Faded
                            late -> Nomi.Overdue
                            soon -> Nomi.TodayInk
                            else -> Nomi.CocoaBody
                        },
                        modifier = Modifier.semantics { contentDescription = TimeLabel.reminder(at, env.now, env.use24h) },
                    )
                }
            }
            if (open) Details(t)
            RowLinks(t, big = false, copy = open)
        }
    }
}

/** A small page icon: this thought has details, shown with a tap. */
@Composable
private fun DetailsMark() {
    Icon(
        Icons.Details,
        contentDescription = "Has details",
        tint = Nomi.Faded,
        modifier = Modifier.padding(start = 6.dp).size(15.dp),
    )
}

/** A thought's details, every word (shown once it's tapped open). */
@Composable
private fun Details(t: Thought, maxLines: Int = Int.MAX_VALUE) {
    val d = t.details
    if (d.isNullOrBlank()) return
    Text(
        d,
        style = MaterialTheme.typography.bodyMedium,
        color = Nomi.CocoaBody,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { contentDescription = "Details: $d" },
    )
}

/** Puts the tick on the side of the hand holding the phone. */
@Composable
private fun HandRow(hand: Hand, tick: @Composable () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        if (hand == Hand.LEFT) tick()
        content()
        if (hand != Hand.LEFT) tick()
    }
}

/**
 * A private thought while locked: you can see that it is there, and when it is due,
 * but not a word of it. Tap to unlock with your fingerprint or screen lock.
 */
@Composable
private fun LockedRow(t: Thought, a: RowActions, compact: Boolean) {
    val env = a.env
    val at = t.remindAt
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = "Unlock") { env.private.unlock {} }
            .clearAndSetSemantics {
                contentDescription = "Private " + (if (t.kind == Kind.NOTE) "note" else "task") +
                    (at?.let { ", " + TimeLabel.reminder(it, env.now, env.use24h) } ?: "") + ". Locked."
                onClick("Unlock") { env.private.unlock {}; true }
            }
            .padding(vertical = if (compact) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(if (compact) 28.dp else 40.dp)
                .clip(CircleShape)
                .background(Nomi.Mist),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Lock, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(if (compact) 15.dp else 20.dp))
        }
        Spacer(Modifier.width(if (compact) 12.dp else 8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Dashes in place of words: something is there, nothing can be read.
            Box(Modifier.width(150.dp).height(10.dp).clip(RoundedCornerShape(99.dp)).background(Nomi.Placeholder))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Private", style = MaterialTheme.typography.labelMedium, color = Nomi.Muted)
                if (at != null && !t.isDone) {
                    Text(
                        "· " + TimeLabel.reminder(at, env.now, env.use24h),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (t.isOverdue(env.now)) Nomi.Overdue else Nomi.Muted,
                    )
                }
            }
        }
        Text("Unlock", style = MaterialTheme.typography.labelLarge, color = Nomi.Caramel, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

@Composable
private fun PrivateMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Lock, contentDescription = null, tint = Nomi.Caramel, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        Text("Private", style = MaterialTheme.typography.labelSmall, color = Nomi.Caramel)
    }
}

/**
 * One finger across a row: right to tick it, left to delete it (with Undo).
 * Private rows stay put until unlocked. TalkBack gets the same as named actions.
 */
@Composable
private fun SwipeRow(t: Thought, a: RowActions, background: Color, content: @Composable () -> Unit) {
    val locked = !a.env.private.canRead(t)
    if (locked || a.picking) {
        content()
        return
    }
    val haptic = LocalHapticFeedback.current
    var dx by remember(t.id) { mutableFloatStateOf(0f) }
    val canTick = t.kind == Kind.TASK
    var armed by remember { mutableStateOf(false) }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .semantics {
                customActions = buildList {
                    if (canTick) add(CustomAccessibilityAction(if (t.isDone) "Mark not done" else "Mark done") { a.toggle(t.id, !t.isDone); true })
                    add(CustomAccessibilityAction("Delete") { a.delete(t.id); true })
                }
            }
    ) {
        val width = with(LocalDensity.current) { maxWidth.toPx() }
        val trigger = width * 0.32f
        val x = dx
        val towardDone = x > 0
        val tint by animateColorAsState(
            when {
                x == 0f -> Color.Transparent
                towardDone -> if (abs(x) >= trigger) Nomi.Success else Nomi.SuccessBg
                else -> if (abs(x) >= trigger) Nomi.Overdue else Nomi.OverdueBg
            },
            tween(120),
            label = "swipe",
        )
        // What is underneath while the row slides.
        Row(
            Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(16.dp))
                .background(tint)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val strong = abs(x) >= trigger
            val ink = if (strong) Nomi.White else if (towardDone) Nomi.Success else Nomi.Overdue
            if (towardDone && x != 0f) {
                Icon(Icons.Check, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (t.isDone) "Not done" else "Done", color = ink, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            if (!towardDone && x != 0f) {
                Text("Delete", color = ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Trash, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            }
        }
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), 0) }
                .background(background)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val next = (dx + delta).let { if (!canTick) it.coerceAtMost(0f) else it }
                        val nowArmed = abs(next) >= trigger
                        if (nowArmed != armed) {
                            armed = nowArmed
                            if (nowArmed) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        }
                        dx = next
                    },
                    onDragStopped = { velocity ->
                        val v = dx
                        val flung = abs(velocity) > 2400f && (velocity > 0) == (v > 0)
                        val slide = Animatable(v)
                        when {
                            v >= trigger || (flung && v > 0 && canTick) -> {
                                slide.animateTo(width, tween(140)) { dx = value }
                                a.toggle(t.id, !t.isDone)
                                dx = 0f
                            }
                            v <= -trigger || (flung && v < 0) -> {
                                slide.animateTo(-width, tween(160)) { dx = value }
                                a.delete(t.id)
                            }
                            else -> slide.animateTo(0f, spring(stiffness = 700f)) { dx = value }
                        }
                        armed = false
                    },
                )
        ) { content() }
    }
}

private fun LazyListScope.doneSection(done: List<Thought>, a: RowActions) {
    if (done.isEmpty()) return
    item(key = "done") {
        var shown by remember { mutableStateOf(false) }
        val env = a.env
        Column(Modifier.padding(top = 14.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Nomi.Mist)
                    .clickable(onClickLabel = if (shown) "Hide done" else "Show done") { shown = !shown }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val today = done.count { it.doneAt?.toLocalDate() == env.now.toLocalDate() }
                Text(if (today > 0) "$today done today" else "${done.size} done", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                // Clears the ones you can see; locked private ones stay until unlocked.
                val clearable = done.filter { env.private.canRead(it) }.map { it.id }
                if (clearable.isNotEmpty()) {
                    Text(
                        "Clear",
                        style = MaterialTheme.typography.labelLarge,
                        color = Nomi.Overdue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .clickable(role = Role.Button, onClickLabel = "Clear ${clearable.size} done") { a.clearDone(clearable) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
                Text(if (shown) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = Nomi.Caramel)
            }
            Text(
                env.clearDoneNote,
                style = MaterialTheme.typography.labelSmall,
                color = Nomi.Muted,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
            if (shown) done.forEach { t ->
                if (!env.private.canRead(t)) {
                    LockedRow(t, a, compact = true)
                } else Column {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        NomiPicture(NomiArt.icon(t.flavour, t.kind), 32.dp, Modifier.alpha(0.45f))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            t.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Nomi.Faded,
                            textDecoration = TextDecoration.LineThrough,
                            modifier = Modifier.weight(1f).rowTap(t, a).padding(vertical = 6.dp),
                        )
                        TickCircle(true, t.text, onToggle = { a.toggle(t.id, false) })
                    }
                    RowStrip(t, a)
                }
            }
        }
    }
}

// ---------- Detailed ----------

private fun LazyListScope.detailedItems(groups: Map<Group, List<Thought>>, a: RowActions) {
    for (group in listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME, Group.NOTES)) {
        val list = groups[group].orEmpty()
        if (list.isEmpty()) continue
        item(key = "label-$group") {
            SectionLabel(
                label(group),
                color = if (group == Group.OVERDUE) Nomi.Overdue else Nomi.Muted,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() },
            )
        }
        items(list, key = { it.id }) { t ->
            val isNote = t.kind == Kind.NOTE
            Liftable(t, a) { SwipeRow(t, a, background = Color.Transparent) { DetailedCard(t, a, if (isNote) Nomi.Dough else Nomi.White) } }
        }
    }
    doneSection(groups[Group.DONE].orEmpty(), a)
}

private fun label(group: Group) = when (group) {
    Group.OVERDUE -> "Overdue"
    Group.TODAY -> "Today"
    Group.LATER -> "Later"
    Group.ANYTIME -> "Anytime"
    Group.NOTES -> "Notes"
    Group.DONE -> "Done"
}

@Composable
private fun DetailedCard(t: Thought, a: RowActions, card: Color) {
    val env = a.env
    if (!env.private.canRead(t)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(card).padding(horizontal = 10.dp)) {
            LockedRow(t, a, compact = false)
        }
        return
    }
    val isNote = t.kind == Kind.NOTE
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(card)
            .then(if (a.isPicked(t)) Modifier.border(2.dp, Nomi.Cocoa, RoundedCornerShape(22.dp)) else Modifier)
    ) {
    Row(
        Modifier
            .fillMaxWidth()
            .rowTap(t, a)
            .padding(start = if (env.hand == Hand.LEFT) 4.dp else 10.dp, end = if (env.hand == Hand.LEFT) 10.dp else 4.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        val tick: @Composable () -> Unit = { if (!isNote || a.picking) RowTick(t, a) }
        if (env.hand == Hand.LEFT) tick()
        NomiPicture(NomiArt.icon(t.flavour, t.kind), 44.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ThoughtWords(a.shown(t), MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), full = a.isExpanded(t))
            Details(t, maxLines = if (a.isExpanded(t)) Int.MAX_VALUE else 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val at = t.remindAt
                when {
                    isNote -> Text("Note", style = MaterialTheme.typography.bodySmall)
                    at == null -> Pill("No reminder", Nomi.Line, Nomi.CocoaBody)
                    at.isBefore(env.now) -> Pill(TimeLabel.day(at, env.now) + ", " + TimeLabel.time(at, env.use24h), Nomi.OverdueBg, Nomi.Overdue)
                    at.toLocalDate() == env.now.toLocalDate() -> Pill("Today, " + TimeLabel.time(at, env.use24h), Nomi.TodayBg, Nomi.TodayInk)
                    else -> Pill(TimeLabel.day(at, env.now) + ", " + TimeLabel.time(at, env.use24h), Nomi.LaterBg, Nomi.LaterInk)
                }
                t.flavour?.let { Text(NomiArt.label(it), style = MaterialTheme.typography.bodySmall) }
                if (t.isPrivate) PrivateMark()
            }
            RowLinks(t, big = !a.isExpanded(t), copy = a.isExpanded(t))
        }
        if (env.hand != Hand.LEFT) tick()
    }
    Box(Modifier.padding(start = 10.dp, end = 10.dp, bottom = if (a.isExpanded(t)) 10.dp else 0.dp)) { RowStrip(t, a) }
    }
}

/**
 * Tap: show this row's actions. Double-tap: edit its words straight away.
 * While picking, a tap picks instead.
 */
private fun Modifier.rowTap(t: Thought, a: RowActions): Modifier = combinedClickable(
    onClickLabel = when {
        a.picking -> "Pick"
        a.isExpanded(t) -> "Hide actions"
        else -> "Show actions"
    },
    onDoubleClick = if (a.picking || t.isPrivate && !a.env.private.canRead(t)) null else ({ a.edit(t.id) }),
    onClick = { a.open(t.id) },
)

/**
 * What you can do with one thought, shown under it after a tap: Done, Edit, More and Delete.
 * Delete asks once more ("Sure?") before it moves the thought to Recently deleted, with Undo.
 */
@Composable
private fun RowStrip(t: Thought, a: RowActions) {
    AnimatedVisibility(
        a.isExpanded(t),
        enter = expandVertically(spring(stiffness = 700f)) + fadeIn(),
        exit = shrinkVertically(spring(stiffness = 700f)) + fadeOut(),
    ) {
        var sure by remember(t.id) { mutableStateOf(false) }
        LaunchedEffect(sure) {
            if (sure) {
                delay(3_000)
                sure = false
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (t.kind == Kind.TASK) {
                StripButton(
                    if (t.isDone) Icons.Back else Icons.Check,
                    if (t.isDone) "Not done" else "Done",
                    Modifier.weight(1f),
                    background = if (t.isDone) Nomi.Mist else Nomi.SuccessBg,
                    ink = if (t.isDone) Nomi.Cocoa else Nomi.Success,
                ) {
                    a.collapse()
                    a.toggle(t.id, !t.isDone)
                }
            }
            StripButton(Icons.Edit, "Edit", Modifier.weight(1f)) { a.edit(t.id) }
            StripButton(Icons.Bell, "More", Modifier.weight(1f), label = "More: reminder, private, snooze") { a.more(t.id) }
            StripButton(
                Icons.Trash,
                if (sure) "Sure?" else "Delete",
                Modifier.weight(1f),
                background = if (sure) Nomi.Overdue else Nomi.OverdueBg,
                ink = if (sure) Nomi.White else Nomi.Overdue,
                label = if (sure) "Tap again to delete" else "Delete",
            ) {
                if (sure) {
                    a.collapse()
                    a.delete(t.id)
                } else {
                    sure = true
                }
            }
        }
    }
}

@Composable
private fun StripButton(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Nomi.Mist,
    ink: Color = Nomi.Cocoa,
    label: String = text,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
    }
}

/**
 * A thought's words. With a summary, the summary leads and your own words sit under it,
 * smaller: two lines until [full], then every word.
 */
@Composable
internal fun ThoughtWords(
    t: Thought,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Nomi.Cocoa,
    decoration: TextDecoration? = null,
    full: Boolean = true,
    /** Lines for the words (or the summary) before "…"; tapping a row shows them all. */
    maxLines: Int = Int.MAX_VALUE,
) {
    val summary = t.summary
    if (t.waitingForWords) {
        val graph = androidx.compose.ui.platform.LocalContext.current.graph
        val gemini by graph.voiceNotes.state.collectAsState()
        Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("\uD83C\uDF99 " + t.text, style = style, color = color, textDecoration = decoration)
            Text(
                when {
                    t.isPrivate -> "Private: kept as a recording, not sent to Gemini"
                    gemini == io.github.harshaggarwal18.nomi.data.GeminiState.NO_KEY -> "Add a Gemini key in Settings to turn this into words"
                    gemini == io.github.harshaggarwal18.nomi.data.GeminiState.BAD_KEY -> "Gemini refused the key. Check it in Settings"
                    gemini == io.github.harshaggarwal18.nomi.data.GeminiState.LIMIT -> "Gemini's free limit is used up for now. Nomi will try again"
                    gemini == io.github.harshaggarwal18.nomi.data.GeminiState.OFFLINE -> "Waiting for internet to write it down"
                    else -> "Gemini is writing it down\u2026"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Nomi.Muted,
            )
        }
        return
    }
    if (summary.isNullOrBlank()) {
        Text(t.text, style = style, color = color, textDecoration = decoration, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    Column(modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            summary,
            style = style.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            textDecoration = decoration,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { contentDescription = "Summary: $summary" },
        )
        Text(
            t.text,
            style = MaterialTheme.typography.bodySmall,
            color = Nomi.Muted,
            textDecoration = decoration,
            maxLines = if (full) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { contentDescription = "Your words: ${t.text}" },
        )
    }
}
