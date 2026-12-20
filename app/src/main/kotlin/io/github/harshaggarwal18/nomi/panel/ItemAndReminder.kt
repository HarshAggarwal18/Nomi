package io.github.harshaggarwal18.nomi.panel

import io.github.harshaggarwal18.nomi.ui.Sfx
import io.github.harshaggarwal18.nomi.ui.Sounds
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.data.Hand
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

/**
 * One thought in full: room to read a long note. Every action sits at the bottom of the
 * sheet, with the main one (Done) the widest.
 */
@Composable
fun ItemPanel(env: PanelEnv, id: Long, dragHandle: Modifier, onBack: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val t = env.thoughts.firstOrNull { it.id == id }
    var showReminder by remember { mutableStateOf(false) }

    // Gone, or just made private while locked: back to the list, where it shows as locked.
    if (t == null || !env.private.canRead(t)) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val isTask = t.kind == Kind.TASK

    Column(Modifier.fillMaxWidth()) {
        SheetTop(dragHandle) {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                NomiPicture(NomiArt.icon(t.flavour, t.kind), 64.dp)
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        (t.flavour?.let { NomiArt.label(it) } ?: "Plain") + if (isTask) " task" else " note",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        t.remindAt?.let {
                            Pill(
                                TimeLabel.reminder(it, env.now, env.use24h),
                                if (t.isOverdue(env.now)) Nomi.OverdueBg else Nomi.LaterBg,
                                if (t.isOverdue(env.now)) Nomi.Overdue else Nomi.LaterInk,
                            )
                        }
                        if (t.isPrivate) Pill("Private", Nomi.TodayBg, Nomi.TodayInk)
                        if (t.isDone) Pill("Done", Nomi.SuccessBg, Nomi.Success)
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val summary = t.summary
            if (summary.isNullOrBlank()) {
                Text(t.text, fontSize = 22.sp, lineHeight = 31.sp, style = MaterialTheme.typography.bodyLarge)
            } else {
                // The short version first; every word you said or typed right under it.
                Text(summary, fontSize = 22.sp, lineHeight = 30.sp, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Nomi.Mist)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Your words", style = MaterialTheme.typography.labelMedium, color = Nomi.Muted)
                    Text(t.text, fontSize = 17.sp, lineHeight = 25.sp, style = MaterialTheme.typography.bodyLarge, color = Nomi.CocoaBody)
                }
            }
            t.details?.takeIf { it.isNotBlank() }?.let { d ->
                Text(d, fontSize = 17.sp, lineHeight = 25.sp, style = MaterialTheme.typography.bodyLarge, color = Nomi.CocoaBody)
            }
            RowLinks(t, big = true)
            t.recording?.let { name -> PlayRecording(name) }
            Text(
                "Caught " + TimeLabel.day(t.createdAt, env.now).replaceFirstChar { it.lowercase() } + ", " + TimeLabel.time(t.createdAt, env.use24h),
                style = MaterialTheme.typography.bodySmall,
            )
            if (t.isPrivate) {
                Text(
                    "Private: shown as locked in the list and in reminders until you unlock with your fingerprint or screen lock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Nomi.TodayInk,
                )
            }
        }

        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimatedVisibility(showReminder, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                ReminderChoices(
                    env = env,
                    suggestion = null,
                    current = t.remindAt,
                    onPick = { at ->
                        showReminder = false
                        scope.launch { graph.repo.setReminder(t.id, at) }
                    },
                    onDismiss = { showReminder = false },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isTask) {
                    QuietAction(Icons.Edit, "Edit", Modifier.weight(1f), onClick = onEdit)
                    QuietAction(Icons.Bell, if (t.remindAt == null) "Remind" else "Reminder", Modifier.weight(1f)) { showReminder = !showReminder }
                }
                QuietAction(
                    if (t.isPrivate) Icons.Unlock else Icons.Lock,
                    if (t.isPrivate) "Unhide" else "Private",
                    Modifier.weight(1f),
                ) {
                    if (!t.isPrivate && !env.private.available) {
                        Toast.makeText(context, "Set a screen lock in your phone's settings first, so private thoughts can be locked.", Toast.LENGTH_LONG).show()
                    } else {
                        scope.launch { graph.repo.setPrivate(t.id, !t.isPrivate) }
                    }
                }
                if (isTask && !t.isDone) {
                    QuietAction(Icons.Bell, "15 min", Modifier.weight(1f), label = "Snooze 15 minutes") { scope.launch { graph.repo.snooze(t.id) } }
                }
                QuietAction(Icons.Trash, "Delete", Modifier.weight(1f), ink = Nomi.Overdue) {
                    scope.launch {
                        graph.repo.delete(t.id)
                        onDeleted()
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val back: @Composable () -> Unit = { SoftIconButton(Icons.Back, "Back to the list", onBack) }
                if (env.hand != Hand.LEFT) back()
                if (isTask) {
                    ClayButton(
                        text = if (t.isDone) "Not done yet" else "Done",
                        onClick = {
                            haptic.performHapticFeedback(if (t.isDone) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                            Sounds.play(if (t.isDone) Sfx.UNDONE else Sfx.DONE)
                            scope.launch { graph.repo.setDone(t.id, !t.isDone) }
                            if (!t.isDone) onBack()
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    ClayButton(text = "Edit note", onClick = onEdit, modifier = Modifier.weight(1f))
                }
                if (env.hand == Hand.LEFT) back()
            }
        }
    }
}

/** An icon over a word, in a soft tile. */
@Composable
private fun QuietAction(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    ink: Color = Nomi.Cocoa,
    label: String = text,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Nomi.Mist)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
    }
}

/**
 * Quick reminder choices in a compact grid, plus any day or time Nomi spotted in the text.
 * Shown in place, just above where it was opened, so nothing jumps to the top of the screen.
 */
@Composable
fun ReminderChoices(
    env: PanelEnv,
    suggestion: LocalDateTime?,
    current: LocalDateTime?,
    onPick: (LocalDateTime?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val now = env.now
    val choices = buildList<Triple<String, String, () -> Unit>> {
        suggestion?.let { add(Triple("From your words", TimeLabel.day(it, now) + ", " + TimeLabel.time(it, env.use24h)) { onPick(it) }) }
        val hour = now.plusHours(1).withSecond(0).withNano(0)
        add(Triple("In 1 hour", TimeLabel.time(hour, env.use24h)) { onPick(hour) })
        if (now.toLocalTime().isBefore(LocalTime.of(17, 0))) {
            val evening = now.toLocalDate().atTime(18, 0)
            add(Triple("This evening", TimeLabel.time(evening, env.use24h)) { onPick(evening) })
        }
        val morning = now.toLocalDate().plusDays(1).atTime(9, 0)
        add(Triple("Tomorrow", TimeLabel.time(morning, env.use24h)) { onPick(morning) })
        val monday = now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(9, 0)
        add(Triple("Next week", "Mon, " + TimeLabel.time(monday, env.use24h)) { onPick(monday) })
        add(Triple("Pick a time", "Date and time") {
            val start = current ?: now.plusHours(1)
            DatePickerDialog(context, { _, y, m, d ->
                TimePickerDialog(context, { _, h, min ->
                    onPick(LocalDateTime.of(y, m + 1, d, h, min))
                }, start.hour, start.minute, env.use24h).show()
            }, start.year, start.monthValue - 1, start.dayOfMonth).apply {
                datePicker.minDate = System.currentTimeMillis() - 1000
            }.show()
        })
        if (current != null) add(Triple("No reminder", "Remove it") { onPick(null) })
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Nomi.Mist)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Remind me", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 6.dp))
            SoftIconButton(Icons.Close, "Close reminder choices", onDismiss, background = Nomi.White)
        }
        choices.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (label, detail, pick) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Nomi.White)
                            .clickable(role = Role.Button, onClick = pick)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (label == "No reminder") Nomi.Overdue else Nomi.Cocoa)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = Nomi.Muted)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}


/** Plays a voice note's recording: decrypted into a temporary file only while it plays. */
@androidx.compose.runtime.Composable
private fun PlayRecording(name: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val graph = context.graph
    var player by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<android.media.MediaPlayer?>(null) }
    var temp by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<java.io.File?>(null) }
    var problem by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    fun stop() {
        runCatching { player?.release() }
        player = null
        temp?.delete()
        temp = null
    }
    androidx.compose.runtime.DisposableEffect(name) { onDispose { stop() } }
    val playing = player != null
    io.github.harshaggarwal18.nomi.ui.Pill(
        when {
            problem -> "Recording can't be played"
            playing -> "\u25A0  Stop"
            else -> "\u25B6  Play recording"
        },
        Nomi.LaterBg,
        Nomi.LaterInk,
        onClick = {
            if (playing) {
                stop()
                return@Pill
            }
            val sound = graph.voiceNotes.audio(name)
            if (sound == null) {
                problem = true
                return@Pill
            }
            val f = java.io.File(context.cacheDir, "play-${System.currentTimeMillis()}.aac").apply { writeBytes(sound) }
            temp = f
            runCatching {
                player = android.media.MediaPlayer().apply {
                    setDataSource(f.path)
                    setOnCompletionListener { stop() }
                    prepare()
                    start()
                }
            }.onFailure {
                problem = true
                stop()
            }
        },
    )
}
