package io.github.harshaggarwal18.nomi.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.Board
import io.github.harshaggarwal18.nomi.core.Group
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.ui.ClayIconButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.SectionLabel
import io.github.harshaggarwal18.nomi.ui.Segmented
import io.github.harshaggarwal18.nomi.ui.SoftIconButton
import io.github.harshaggarwal18.nomi.ui.TickCircle

/** Tap Nomi: every task and note, in Simple or Detailed. */
@Composable
fun ListPanel(
    env: PanelEnv,
    view: ListView,
    onView: (ListView) -> Unit,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onToggle: (Long, Boolean) -> Unit,
    onSettings: () -> Unit,
) {
    val groups = Board.group(env.thoughts, env.now)
    val open = groups.filterKeys { it in setOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME) }.values.sumOf { it.size }
    val overdue = groups[Group.OVERDUE].orEmpty().size
    val notes = groups[Group.NOTES].orEmpty().size
    val doneToday = groups[Group.DONE].orEmpty().count { it.doneAt?.toLocalDate() == env.now.toLocalDate() }
    val detailed = view == ListView.DETAILED

    PanelCard(Modifier.fillMaxSize(), color = if (detailed) Nomi.Mist else Nomi.White) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (open == 0 && doneToday > 0) "All eaten up" else "Your thoughts",
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    val (sub, ink) = when {
                        open == 0 && doneToday > 0 -> "Nothing left to do" to Nomi.Success
                        overdue > 0 -> "$overdue overdue, ${open - overdue} more to do" to Nomi.Overdue
                        open == 0 && notes == 0 -> "Empty for now" to Nomi.Muted
                        else -> "$open to do, $notes ${if (notes == 1) "note" else "notes"}" to Nomi.Muted
                    }
                    Text(sub, style = MaterialTheme.typography.labelMedium, color = ink)
                }
                ClayIconButton(Icons.Plus, "Add a thought", onAdd)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Segmented(
                    options = listOf(ListView.SIMPLE, ListView.DETAILED),
                    selected = view,
                    label = { if (it == ListView.SIMPLE) "Simple" else "Detailed" },
                    onSelect = onView,
                    modifier = Modifier.weight(1f),
                    track = if (detailed) Nomi.Segment else Nomi.Mist,
                )
                SoftIconButton(Icons.Settings, "Settings", onSettings, background = if (detailed) Nomi.White else Nomi.Mist)
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pinchToSwitch(onSpread = { onView(ListView.DETAILED) }, onPinch = { onView(ListView.SIMPLE) })
        ) {
            if (env.thoughts.isEmpty()) {
                EmptyList(onAdd)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = if (detailed) 12.dp else 16.dp, end = if (detailed) 12.dp else 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (detailed) 8.dp else 0.dp),
                ) {
                    if (detailed) detailedItems(env, groups, onOpen, onToggle) else simpleItems(env, groups, onOpen, onToggle)
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp, top = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (detailed) Icons.PinchIn else Icons.PinchOut, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (detailed) "Pinch to go back to Simple" else "Spread two fingers for Detailed", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun EmptyList(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NomiPicture(NomiArt.hungry, 120.dp)
        Spacer(Modifier.height(12.dp))
        Text("Nomi is hungry", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "Shake Nomi, or tap +, to feed it your first thought.",
            style = MaterialTheme.typography.bodyMedium,
            color = Nomi.CocoaBody,
        )
        Spacer(Modifier.height(16.dp))
        Pill("Add a thought", Nomi.Star, Nomi.Cocoa, onClick = onAdd)
    }
}

// ---------- Simple ----------

private fun LazyListScope.simpleItems(env: PanelEnv, groups: Map<Group, List<Thought>>, onOpen: (Long) -> Unit, onToggle: (Long, Boolean) -> Unit) {
    val tasks = listOf(Group.OVERDUE, Group.TODAY, Group.LATER, Group.ANYTIME).flatMap { groups[it].orEmpty() }
    items(tasks, key = { it.id }) { t -> SimpleRow(env, t, onOpen, onToggle) }

    val notes = groups[Group.NOTES].orEmpty()
    if (notes.isNotEmpty()) {
        item(key = "notes-label") { SectionLabel("Notes", modifier = Modifier.padding(top = 14.dp, bottom = 6.dp).semantics { heading() }) }
        items(notes, key = { it.id }) { n ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(n.id) }
                    .padding(vertical = 6.dp)
            ) {
                Box(Modifier.width(3.dp).heightIn(min = 24.dp).background(Nomi.Star))
                Spacer(Modifier.width(12.dp))
                Text(n.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
        }
    }
    doneSection(env, groups[Group.DONE].orEmpty(), onToggle)
}

@Composable
private fun SimpleRow(env: PanelEnv, t: Thought, onOpen: (Long) -> Unit, onToggle: (Long, Boolean) -> Unit) {
    val late = t.isOverdue(env.now)
    val soon = t.remindAt?.toLocalDate() == env.now.toLocalDate()
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
            NomiPicture(NomiArt.icon(t.flavour, t.kind), 40.dp, Modifier.alpha(if (t.isDone) 0.45f else 1f))
            Spacer(Modifier.width(8.dp))
            Column(
                Modifier
                    .weight(1f)
                    .clickable(onClickLabel = "Open") { onOpen(t.id) }
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Every word is shown: no cut-off text in the list.
                Text(
                    t.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (t.isDone) Nomi.Faded else Nomi.Cocoa,
                    textDecoration = if (t.isDone) TextDecoration.LineThrough else null,
                )
                t.remindAt?.let {
                    Text(
                        TimeLabel.reminder(it, env.now, env.use24h),
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            t.isDone -> Nomi.Faded
                            late -> Nomi.Overdue
                            soon -> Nomi.Caramel
                            else -> Nomi.Muted
                        },
                    )
                }
            }
            TickCircle(t.isDone, t.text, onToggle = { onToggle(t.id, !t.isDone) })
        }
        HorizontalDivider(color = Color(0xFFEEF2F6))
    }
}

private fun LazyListScope.doneSection(env: PanelEnv, done: List<Thought>, onToggle: (Long, Boolean) -> Unit) {
    if (done.isEmpty()) return
    item(key = "done") {
        var shown by remember { mutableStateOf(false) }
        Column(Modifier.padding(top = 14.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Nomi.Mist, RoundedCornerShape(16.dp))
                    .clickable(onClickLabel = if (shown) "Hide done" else "Show done") { shown = !shown }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val today = done.count { it.doneAt?.toLocalDate() == env.now.toLocalDate() }
                Text(if (today > 0) "$today done today" else "${done.size} done", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(if (shown) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = Nomi.Caramel)
            }
            if (shown) done.forEach { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    NomiPicture(NomiArt.icon(t.flavour, t.kind), 32.dp, Modifier.alpha(0.45f))
                    Spacer(Modifier.width(8.dp))
                    Text(t.text, style = MaterialTheme.typography.bodyMedium, color = Nomi.Faded, textDecoration = TextDecoration.LineThrough, modifier = Modifier.weight(1f))
                    TickCircle(true, t.text, onToggle = { onToggle(t.id, false) })
                }
            }
        }
    }
}

// ---------- Detailed ----------

private fun LazyListScope.detailedItems(env: PanelEnv, groups: Map<Group, List<Thought>>, onOpen: (Long) -> Unit, onToggle: (Long, Boolean) -> Unit) {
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
        items(list, key = { it.id }) { t -> DetailedCard(env, t, onOpen, onToggle) }
    }
    doneSection(env, groups[Group.DONE].orEmpty(), onToggle)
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
private fun DetailedCard(env: PanelEnv, t: Thought, onOpen: (Long) -> Unit, onToggle: (Long, Boolean) -> Unit) {
    val isNote = t.kind == Kind.NOTE
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isNote) Nomi.Dough else Nomi.White, RoundedCornerShape(22.dp))
            .clickable(onClickLabel = "Open") { onOpen(t.id) }
            .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        NomiPicture(NomiArt.icon(t.flavour, t.kind), 44.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val at = t.remindAt
                when {
                    isNote -> Text("Note", style = MaterialTheme.typography.bodySmall)
                    at == null -> Pill("No reminder", Color(0xFFEEF2F6), Nomi.CocoaBody)
                    at.isBefore(env.now) -> Pill(TimeLabel.day(at, env.now) + ", " + TimeLabel.time(at, env.use24h), Nomi.OverdueBg, Nomi.Overdue)
                    at.toLocalDate() == env.now.toLocalDate() -> Pill("Today, " + TimeLabel.time(at, env.use24h), Nomi.TodayBg, Nomi.TodayInk)
                    else -> Pill(TimeLabel.day(at, env.now) + ", " + TimeLabel.time(at, env.use24h), Nomi.LaterBg, Nomi.LaterInk)
                }
                t.flavour?.let { Text(NomiArt.label(it), style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (!isNote) TickCircle(t.isDone, t.text, onToggle = { onToggle(t.id, !t.isDone) })
    }
}
