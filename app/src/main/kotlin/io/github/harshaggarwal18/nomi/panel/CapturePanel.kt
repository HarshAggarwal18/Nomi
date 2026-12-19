package io.github.harshaggarwal18.nomi.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.NomiEvent
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.FlavourGuesser
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.TimeHintParser
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.SectionLabel
import io.github.harshaggarwal18.nomi.ui.Segmented
import io.github.harshaggarwal18.nomi.ui.SoftIconButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Quick add. Simple: one box and Save, with Nomi's guesses as optional chips.
 * Detailed: the same box plus Task or Note, a flavour picker and a reminder.
 * Every letter is saved as a draft while you type.
 */
@Composable
fun CapturePanel(env: PanelEnv, detailed: Boolean, editId: Long?, onExpand: () -> Unit, onDone: (Long?) -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }

    var field by remember {
        val draft = if (editId == null) graph.drafts.text.value else ""
        mutableStateOf(TextFieldValue(draft, selection = TextRange(draft.length)))
    }
    var kind by remember { mutableStateOf(Kind.TASK) }
    var picked by remember { mutableStateOf<Flavour?>(null) }
    var userPicked by remember { mutableStateOf(false) }
    var reminder by remember { mutableStateOf<LocalDateTime?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    // Editing: start from the thought as it is.
    LaunchedEffect(editId) {
        if (editId != null) graph.repo.get(editId)?.let { t ->
            field = TextFieldValue(t.text, selection = TextRange(t.text.length))
            kind = t.kind
            picked = t.flavour
            userPicked = true
            reminder = t.remindAt
        }
    }

    val text = field.text
    val flavour = if (userPicked) picked else FlavourGuesser.guess(text)
    val hint = remember(text, env.now) { TimeHintParser.parse(text, env.now) }

    // Save the draft shortly after each change, and once more on the way out.
    if (editId == null) {
        LaunchedEffect(text) {
            delay(250)
            if (!saved) graph.drafts.save(text)
        }
        val latest by rememberUpdatedState(text)
        DisposableEffect(Unit) {
            onDispose { if (!saved) graph.drafts.save(latest) }
        }
    }

    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }

    fun save() {
        val clean = text.trim()
        if (clean.isEmpty() || saved) return
        saved = true
        scope.launch {
            if (editId != null) {
                graph.repo.edit(editId, clean, kind, flavour, if (kind == Kind.TASK) reminder else null)
                onDone(editId)
            } else {
                val id = graph.repo.add(clean, kind, flavour, if (kind == Kind.TASK) reminder else null)
                graph.drafts.clear()
                graph.events.emit(NomiEvent.Saved(id, flavour, clean))
                onDone(null)
            }
        }
    }

    Box(Modifier.fillMaxWidth()) {
        PanelCard {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NomiPicture(if (text.isBlank()) NomiArt.hungry else NomiArt.faceThinking, 48.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (editId != null) "Edit thought" else "Feed Nomi a thought",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        if (editId == null && text.isNotBlank()) Text("Draft saved", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!detailed) SoftIconButton(Icons.Expand, "More options", onExpand)
                }

                BasicTextField(
                    value = field,
                    onValueChange = { field = it },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    cursorBrush = SolidColor(Nomi.Caramel),
                    minLines = 3,
                    maxLines = 10,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .semantics { contentDescription = "Your thought" },
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(Nomi.Mist, RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            if (text.isEmpty()) Text("What's on your mind?", style = MaterialTheme.typography.bodyLarge, color = Nomi.Faded)
                            inner()
                        }
                    },
                )

                if (detailed) {
                    Segmented(
                        options = listOf(Kind.TASK, Kind.NOTE),
                        selected = kind,
                        label = { if (it == Kind.TASK) "Task" else "Note" },
                        onSelect = { kind = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlavourPicker(
                        current = flavour,
                        auto = !userPicked,
                        onPick = { f ->
                            userPicked = true
                            picked = f
                        },
                    )
                }

                // Nomi's guesses, each one optional.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!detailed && flavour != null) {
                        Row(
                            Modifier
                                .background(Nomi.Mist, RoundedCornerShape(999.dp))
                                .clickable(onClickLabel = "Change flavour", onClick = onExpand)
                                .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NomiPicture(NomiArt.flavour(flavour), 28.dp)
                            Spacer(Modifier.width(4.dp))
                            Text(NomiArt.label(flavour), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (kind == Kind.TASK) {
                        val r = reminder
                        when {
                            r != null -> Pill("Reminder " + TimeLabel.day(r, env.now) + ", " + TimeLabel.time(r, env.use24h), Nomi.LaterBg, Nomi.LaterInk, onClick = { showPicker = true })
                            hint != null -> Pill(TimeLabel.suggestion(hint.at, env.now, env.use24h), Nomi.White, Nomi.Caramel, dashed = true, onClick = { reminder = hint.at })
                            detailed -> Pill("Add a reminder", Nomi.Mist, Nomi.CocoaBody, onClick = { showPicker = true })
                        }
                    }
                }

                ClayButton(
                    text = if (editId != null) "Save changes" else "Save",
                    onClick = ::save,
                    enabled = text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (editId == null) {
                    Text(
                        "Done on the keyboard saves too. Tap outside and Nomi keeps this as a draft.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (showPicker) {
            ReminderSheet(
                env = env,
                suggestion = hint?.at,
                current = reminder,
                onPick = {
                    reminder = it
                    showPicker = false
                },
                onDismiss = { showPicker = false },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Eight flavour icons. Nomi picks one from your words; tap to choose another, tap again to clear. */
@Composable
private fun FlavourPicker(current: Flavour?, auto: Boolean, onPick: (Flavour?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Flavour", modifier = Modifier.weight(1f))
            if (auto && current != null) Text("picked by Nomi", style = MaterialTheme.typography.bodySmall)
        }
        Flavour.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { f ->
                    val on = f == current
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 72.dp)
                            .background(if (on) Nomi.Dough else Nomi.Mist, RoundedCornerShape(14.dp))
                            .border(2.5.dp, if (on) Nomi.Cocoa else Nomi.Mist, RoundedCornerShape(14.dp))
                            .clickable(role = Role.RadioButton) { onPick(if (on) null else f) }
                            .semantics { selected = on }, // the label below is read out
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        NomiPicture(NomiArt.flavour(f), 36.dp, Modifier.padding(top = 6.dp))
                        Text(
                            NomiArt.label(f),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (on) Nomi.Cocoa else Nomi.Muted,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderIcon() = Icon(Icons.Bell, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(20.dp))
