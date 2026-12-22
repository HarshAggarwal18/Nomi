package io.github.harshaggarwal18.nomi.panel

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import io.github.harshaggarwal18.nomi.ui.Sfx
import io.github.harshaggarwal18.nomi.ui.Sounds
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.harshaggarwal18.nomi.NomiEvent
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.core.SpokenThoughtParser
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Hold Nomi and talk. While your finger stays on Nomi it listens; let go and what you said
 * is saved as a task, with any time you mentioned ("tomorrow at 6") as its reminder.
 * The result shows for a moment with Undo and Edit, then the sheet closes by itself.
 */
@Composable
fun VoicePanel(
    env: PanelEnv,
    voice: Voice,
    dragHandle: Modifier,
    onStart: () -> Unit,
    onEdit: (Long) -> Unit,
    onType: () -> Unit,
    onDone: () -> Unit,
) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var savedId by remember { mutableStateOf<Long?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var touched by remember { mutableStateOf(false) }

    LaunchedEffect(voice.state) {
        when (val s = voice.state) {
            VoiceState.Listening -> {
                haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                Sounds.play(Sfx.LISTEN)
            }
            is VoiceState.Heard -> {
                val spoken = SpokenThoughtParser.parse(s.text, env.now)
                voice.clear()
                if (spoken == null) {
                    problem = "Didn't catch that."
                } else {
                    val id = graph.repo.add(spoken.text, Kind.TASK, spoken.flavour, spoken.remindAt)
                    graph.events.emit(NomiEvent.Saved(id, spoken.flavour, spoken.text))
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    Sounds.play(Sfx.NOM)
                    savedId = id
                }
            }
            is VoiceState.Recorded -> {
                voice.clear()
                val id = runCatching { graph.voiceNotes.save(s.file, s.durationMs, isPrivate = false) }.getOrElse {
                    android.util.Log.w("Nomi", "Couldn't save the voice note", it)
                    problem = "Couldn't save that voice note."
                    return@LaunchedEffect
                }
                graph.events.emit(NomiEvent.Saved(id, null, "Voice note"))
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                Sounds.play(Sfx.NOM)
                savedId = id
                graph.voiceNotes.sendNow(graph.scope)
            }
            is VoiceState.Failed -> {
                problem = s.reason
                voice.clear()
            }
            else -> Unit
        }
    }

    val saved: Thought? = savedId?.let { id -> env.thoughts.firstOrNull { it.id == id } }
    val waiting = saved?.waitingForWords == true && !saved.isPrivate && graph.voiceNotes.hasKey

    // Close on its own after a moment, unless you touch the sheet. A voice note stays a little
    // longer, so you can see Gemini's words arrive.
    LaunchedEffect(savedId, touched, waiting) {
        if (savedId != null && !touched) {
            delay(if (waiting) 12_000 else 2_600)
            onDone()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touched = true
                }
            }
    ) {
        SheetTop(dragHandle) {}
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                saved != null -> Result(env, saved, onUndo = {
                    scope.launch { graph.repo.discard(saved.id) }
                    onDone()
                }, onEdit = { onEdit(saved.id) }, onPrivate = {
                    touched = true
                    if (env.private.available) scope.launch { graph.repo.setPrivate(saved.id, !saved.isPrivate) }
                }, onDone = onDone)

                savedId != null -> NomiPicture(NomiArt.still(Moment.EATING), 96.dp)

                problem != null -> {
                    NomiPicture(NomiArt.faceSad, 96.dp)
                    Text(problem.orEmpty(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text("Hold Nomi to try again, or type it.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Try again", Nomi.Mist, Nomi.Cocoa, onClick = {
                            problem = null
                            onStart()
                        })
                        Pill("Type instead", Nomi.Mist, Nomi.Cocoa, onClick = onType)
                    }
                }

                else -> Listening(voice, onStop = { voice.stop() }, onCancel = {
                    voice.cancel()
                    onDone()
                })
            }
        }
    }
}

@Composable
private fun Listening(voice: Voice, onStop: () -> Unit, onCancel: () -> Unit) {
    val ready = voice.state == VoiceState.Listening
    val pulse by animateFloatAsState(1f + voice.level * 0.18f, spring(stiffness = 500f), label = "level")
    Box(Modifier.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(120.dp)
                .scale(if (ready) pulse * 1.08f else 1f)
                .clip(CircleShape)
                .background(if (ready) Nomi.Sky else Nomi.Mist)
        )
        NomiPicture(if (ready) NomiArt.faceListening else NomiArt.faceThinking, 96.dp, Modifier.scale(if (ready) pulse else 1f))
    }
    if (voice.recordingMode) {
        val s = voice.elapsedMs / 1000
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (ready) "Recording  %d:%02d".format(s / 60, s % 60) else "Getting ready…", style = MaterialTheme.typography.headlineSmall)
            Text(
                "English, Hindi or Hinglish. Let go, tap Done, or just stop talking",
                style = MaterialTheme.typography.bodyMedium,
                color = Nomi.Muted,
                textAlign = TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill("Cancel", Nomi.Mist, Nomi.Cocoa, onClick = onCancel)
            Pill("Done", Nomi.Star, Nomi.Cocoa, onClick = onStop)
        }
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (ready) "Listening…" else "Getting ready…", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (ready) "Pauses are fine. Let go of Nomi when you're done" else "Start talking when Nomi's eyes go wide",
            style = MaterialTheme.typography.bodyMedium,
            color = Nomi.Muted,
        )
    }
    // The words type themselves out as you talk, a letter a frame, with a soft caret at the end:
    // settled words in full ink, words still being worked out a shade lighter. Long thoughts
    // scroll to keep the newest words in view.
    val typed = rememberTyped(voice.partial)
    val caret = caretAlpha()
    val words = buildAnnotatedString {
        if (typed.isBlank()) {
            withStyle(SpanStyle(color = Nomi.Faded)) { append("Try: “Call mom tomorrow at 6”") }
        } else {
            val firm = typed.commonPrefixWith(voice.settled).length
            withStyle(SpanStyle(color = Nomi.Cocoa)) { append(typed.substring(0, firm)) }
            withStyle(SpanStyle(color = Nomi.CocoaBody)) { append(typed.substring(firm)) }
            if (ready) withStyle(SpanStyle(color = Nomi.Caramel.copy(alpha = caret))) { append("\u2009\u258F") }
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(typed.length / 24) { scroll.animateScrollTo(scroll.maxValue) }
    Text(
        words,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .heightIn(min = 56.dp, max = 170.dp)
            .verticalScroll(scroll),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill("Cancel", Nomi.Mist, Nomi.Cocoa, onClick = onCancel)
        Pill("Done talking", Nomi.Star, Nomi.Cocoa, onClick = onStop)
    }
}

@Composable
private fun Result(env: PanelEnv, t: Thought, onUndo: () -> Unit, onEdit: () -> Unit, onPrivate: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Nomi.Mist)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NomiPicture(NomiArt.icon(t.flavour, t.kind), 56.dp)
        Column(Modifier.padding(start = 10.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ThoughtWords(t, MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                t.remindAt?.let { Pill(TimeLabel.reminder(it, env.now, env.use24h), Nomi.LaterBg, Nomi.LaterInk) }
                if (t.isPrivate) Pill("Private", Nomi.TodayBg, Nomi.TodayInk)
            }
        }
    }
    Text(if (t.recording != null) "Nom! Voice note saved." else "Nom! Saved as a task.", style = MaterialTheme.typography.labelLarge, color = Nomi.Success)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill("Undo", Nomi.Mist, Nomi.Overdue, onClick = onUndo)
        Pill("Edit", Nomi.Mist, Nomi.Cocoa, onClick = onEdit)
        Pill(if (t.isPrivate) "Unhide" else "Make private", Nomi.Mist, Nomi.Cocoa, onClick = onPrivate)
    }
    ClayButton("Done", onClick = onDone, modifier = Modifier.fillMaxWidth())
}
