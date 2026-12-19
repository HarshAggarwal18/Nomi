package io.github.harshaggarwal18.nomi.panel

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.SoftIconButton
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** One thought in full: room to read a long note, and every action in one place. */
@Composable
fun ItemPanel(env: PanelEnv, id: Long, onBack: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val t = env.thoughts.firstOrNull { it.id == id }
    var showPicker by remember { mutableStateOf(false) }

    if (t == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    Box(Modifier.fillMaxWidth()) {
        PanelCard {
            Column(Modifier.background(Nomi.Sky, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SoftIconButton(Icons.Back, "Back to the list", onBack, background = Nomi.White)
                    Spacer(Modifier.weight(1f))
                    SoftIconButton(Icons.Edit, "Edit", onEdit, background = Nomi.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    NomiPicture(NomiArt.icon(t.flavour, t.kind), 84.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            (t.flavour?.let { NomiArt.label(it) } ?: "Plain") + if (t.kind == Kind.NOTE) " note" else " task",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        t.remindAt?.let {
                            Pill(
                                TimeLabel.reminder(it, env.now, env.use24h),
                                if (t.isOverdue(env.now)) Nomi.OverdueBg else Nomi.White,
                                if (t.isOverdue(env.now)) Nomi.Overdue else Nomi.Cocoa,
                            )
                        }
                    }
                }
            }
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(t.text, fontSize = 22.sp, lineHeight = 31.sp, style = MaterialTheme.typography.bodyLarge)

                if (t.kind == Kind.TASK) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Nomi.Mist, RoundedCornerShape(18.dp))
                            .clickable(role = Role.Button, onClickLabel = "Change reminder") { showPicker = true }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Bell, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Reminder", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text(t.remindAt?.let { TimeLabel.reminder(it, env.now, env.use24h) } ?: "None", style = MaterialTheme.typography.bodyMedium, color = Nomi.Caramel)
                    }
                }
                Text(
                    "Caught: " + TimeLabel.day(t.createdAt, env.now) + ", " + TimeLabel.time(t.createdAt, env.use24h),
                    style = MaterialTheme.typography.bodySmall,
                )

                if (t.kind == Kind.TASK) {
                    ClayButton(
                        text = if (t.isDone) "Not done yet" else "Done",
                        onClick = { scope.launch { graph.repo.setDone(t.id, !t.isDone) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (t.kind == Kind.TASK && !t.isDone) {
                        QuietButton("Snooze 15 min", Modifier.weight(1f)) { scope.launch { graph.repo.snooze(t.id) } }
                    }
                    QuietButton("Delete", Modifier.weight(1f), ink = Nomi.Overdue) {
                        scope.launch {
                            graph.repo.delete(t.id)
                            onDeleted()
                        }
                    }
                }
            }
        }

        if (showPicker) {
            ReminderSheet(
                env = env,
                suggestion = null,
                current = t.remindAt,
                onPick = { at ->
                    showPicker = false
                    scope.launch { graph.repo.setReminder(t.id, at) }
                },
                onDismiss = { showPicker = false },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun QuietButton(text: String, modifier: Modifier = Modifier, ink: androidx.compose.ui.graphics.Color = Nomi.Cocoa, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .background(Nomi.Mist, RoundedCornerShape(999.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

/** Quick reminder choices, plus any day or time Nomi spotted in the text. */
@Composable
fun ReminderSheet(
    env: PanelEnv,
    suggestion: LocalDateTime?,
    current: LocalDateTime?,
    onPick: (LocalDateTime?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val now = env.now
    val choices = buildList {
        suggestion?.let { add("From your words" to it) }
        add("In 1 hour" to now.plusHours(1).withSecond(0).withNano(0))
        if (now.toLocalTime().isBefore(LocalTime.of(17, 0))) add("This evening" to now.toLocalDate().atTime(18, 0))
        add("Tomorrow morning" to now.toLocalDate().plusDays(1).atTime(9, 0))
        add("Next week" to now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(9, 0))
    }

    Column(
        modifier
            .fillMaxWidth()
            .padding(8.dp)
            .background(Nomi.White, RoundedCornerShape(26.dp))
            .clickable(enabled = false) {}
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Remind me", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            SoftIconButton(Icons.Close, "Close", onDismiss)
        }
        choices.forEach { (label, at) ->
            ChoiceRow(label, TimeLabel.day(at, now) + ", " + TimeLabel.time(at, env.use24h)) { onPick(at) }
        }
        ChoiceRow("Pick a date and time", "") {
            val start = current ?: now.plusHours(1)
            DatePickerDialog(context, { _, y, m, d ->
                TimePickerDialog(context, { _, h, min ->
                    onPick(LocalDateTime.of(y, m + 1, d, h, min))
                }, start.hour, start.minute, env.use24h).show()
            }, start.year, start.monthValue - 1, start.dayOfMonth).apply {
                datePicker.minDate = System.currentTimeMillis() - 1000
            }.show()
        }
        if (current != null) ChoiceRow("No reminder", "", ink = Nomi.Overdue) { onPick(null) }
    }
}

@Composable
private fun ChoiceRow(label: String, detail: String, ink: androidx.compose.ui.graphics.Color = Nomi.Cocoa, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Nomi.Mist, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Nomi.Muted)
    }
}
