package io.github.harshaggarwal18.nomi.panel

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.Segmented
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * The typing box at the bottom of the panel, like a chat app's:
 * [lock] [your thought] [send, or the mic when empty]. Mirrored for left hands.
 *
 * Above it, Nomi's guesses as chips (flavour, a time it spotted), each optional.
 * Every letter is kept as a draft; the panel can close at any moment without losing it.
 */
@Composable
fun Composer(
    env: PanelEnv,
    editId: Long?,
    autoFocus: Boolean,
    voice: Voice,
    onStartVoice: () -> Unit,
    onSaved: (id: Long, wasEdit: Boolean) -> Unit,
    onCancelEdit: () -> Unit,
    divider: Boolean = true,
    /** Raised by the thinking note's expand button: keep the draft, then [onExpand]. */
    expandRequest: Int = 0,
    onExpand: () -> Unit = {},
) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val drafts = graph.drafts

    // A private draft only comes back once private thoughts are unlocked.
    val draftIsPrivate = remember { editId == null && drafts.isPrivate && drafts.current.isNotEmpty() }
    var draftWaiting by remember { mutableStateOf(draftIsPrivate && !env.private.unlocked) }
    var field by remember {
        val draft = if (editId == null && !draftWaiting) drafts.current else ""
        mutableStateOf(TextFieldValue(draft, selection = TextRange(draft.length)))
    }
    var isPrivate by remember { mutableStateOf(draftIsPrivate && !draftWaiting) }
    var kind by remember { mutableStateOf(Kind.TASK) }
    var picked by remember { mutableStateOf<Flavour?>(null) }
    var userPicked by remember { mutableStateOf(false) }
    var reminder by remember { mutableStateOf<LocalDateTime?>(null) }
    var showOptions by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var justSaved by remember { mutableStateOf<String?>(null) }
    var voiceNote by remember { mutableStateOf<String?>(null) }
    // ✕ on the pasted link's preview: the link stays, as plain text.
    var hidePreview by remember { mutableStateOf(false) }

    LaunchedEffect(env.private.unlocked) {
        if (draftWaiting && env.private.unlocked) {
            val draft = drafts.current
            field = TextFieldValue(draft, selection = TextRange(draft.length))
            isPrivate = true
            draftWaiting = false
        }
    }

    // Editing: start from the thought as it is.
    LaunchedEffect(editId) {
        if (editId != null) graph.repo.get(editId)?.let { t ->
            field = TextFieldValue(t.text, selection = TextRange(t.text.length))
            kind = t.kind
            picked = t.flavour
            userPicked = true
            reminder = t.remindAt
            isPrivate = t.isPrivate
        }
    }

    val text = field.text
    val links = remember(text) { io.github.harshaggarwal18.nomi.core.Links.find(text) }
    if (links.isEmpty() && hidePreview) hidePreview = false
    // A pasted link gets its preview fetched straight away (never for a private thought: fetching tells the site).
    LaunchedEffect(links, isPrivate) {
        if (links.isNotEmpty() && !isPrivate) {
            delay(500)
            links.forEach { graph.previews.want(it) }
        }
    }
    val flavour = if (userPicked) picked else FlavourGuesser.guess(text)
    val hint = remember(text, env.now) { TimeHintParser.parse(text, env.now) }
    val listening = voice.busy
    // The words as they flow in, typed out smoothly rather than jumping.
    val heard = rememberTyped(if (listening) voice.partial else "")

    // Save the draft shortly after each change, and once more on the way out.
    if (editId == null) {
        LaunchedEffect(text, isPrivate) {
            delay(250)
            if (!draftWaiting) drafts.save(text, isPrivate)
        }
        val latestText by rememberUpdatedState(text)
        val latestPrivate by rememberUpdatedState(isPrivate)
        val latestWaiting by rememberUpdatedState(draftWaiting)
        DisposableEffect(Unit) {
            onDispose { if (!latestWaiting) drafts.save(latestText, latestPrivate) }
        }
    }

    // Save every letter before moving to the full list, which reads the draft straight away.
    LaunchedEffect(expandRequest) {
        if (expandRequest > 0) {
            if (!draftWaiting) drafts.save(text, isPrivate)
            onExpand()
        }
    }

    LaunchedEffect(Unit) {
        if (autoFocus) {
            focus.requestFocus()
            keyboard?.show()
        }
    }

    // Words from the mic go into the box, to check before sending.
    LaunchedEffect(voice.state) {
        when (val s = voice.state) {
            is VoiceState.Heard -> {
                val joined = listOf(text.trimEnd(), s.text.trim()).filter { it.isNotEmpty() }.joinToString(" ")
                field = TextFieldValue(joined, selection = TextRange(joined.length))
                voice.clear()
                focus.requestFocus()
            }
            is VoiceState.Failed -> {
                voiceNote = s.reason
                voice.clear()
                delay(3_000)
                voiceNote = null
            }
            else -> Unit
        }
    }
    LaunchedEffect(justSaved) {
        if (justSaved != null) {
            delay(1_600)
            justSaved = null
        }
    }

    fun setPrivate(on: Boolean) {
        if (on && !env.private.available) {
            Toast.makeText(context, "Set a screen lock in your phone's settings first, so private thoughts can be locked.", Toast.LENGTH_LONG).show()
            return
        }
        isPrivate = on
    }

    fun save() {
        val clean = text.trim()
        if (clean.isEmpty() || busy) return
        busy = true
        val remindAt = if (kind == Kind.TASK) reminder else null
        scope.launch {
            if (editId != null) {
                graph.repo.edit(editId, clean, kind, flavour, remindAt, isPrivate)
                busy = false
                onSaved(editId, true)
            } else {
                val id = graph.repo.add(clean, kind, flavour, remindAt, isPrivate, hidePreviews = hidePreview)
                drafts.clear()
                graph.events.emit(NomiEvent.Saved(id, flavour, clean, isPrivate))
                justSaved = if (isPrivate) "Saved privately" else "Nom! Saved"
                field = TextFieldValue("")
                hidePreview = false
                kind = Kind.TASK
                picked = null
                userPicked = false
                reminder = null
                showOptions = false
                showReminder = false
                // Private stays on, so a run of private thoughts never slips out in the open.
                busy = false
                onSaved(id, false)
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        if (divider) HorizontalDivider(color = Nomi.Line)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(showOptions, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                OptionsCard(
                    kind = kind,
                    flavour = flavour,
                    auto = !userPicked,
                    onKind = { kind = it },
                    onFlavour = { f ->
                        userPicked = true
                        picked = f
                    },
                )
            }
            AnimatedVisibility(showReminder, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                ReminderChoices(
                    env = env,
                    suggestion = hint?.at,
                    current = reminder,
                    onPick = {
                        reminder = it
                        showReminder = false
                    },
                    onDismiss = { showReminder = false },
                )
            }

            // Chips: what Nomi guessed, what is set, and a word after saving.
            val chips = editId != null || text.isNotBlank() || isPrivate || draftWaiting || justSaved != null || voiceNote != null
            if (chips) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    justSaved?.let { Pill(it, Nomi.SuccessBg, Nomi.Success) }
                    voiceNote?.let { Pill(it, Nomi.OverdueBg, Nomi.Overdue) }
                    if (draftWaiting) {
                        Pill("Private draft kept · Unlock", Nomi.TodayBg, Nomi.TodayInk, onClick = { env.private.unlock {} })
                    }
                    if (editId != null) {
                        Pill("Editing · Cancel", Nomi.Night, Nomi.NightInk, onClick = onCancelEdit)
                    }
                    if (text.isNotBlank() || showOptions) {
                        FlavourChip(flavour, kind, open = showOptions) {
                            showOptions = !showOptions
                            if (showOptions) showReminder = false
                        }
                    }
                    if (kind == Kind.TASK && (text.isNotBlank() || reminder != null)) {
                        val r = reminder
                        when {
                            r != null -> Pill(
                                "Reminder " + TimeLabel.day(r, env.now) + ", " + TimeLabel.time(r, env.use24h),
                                Nomi.LaterBg,
                                Nomi.LaterInk,
                                onClick = { showReminder = !showReminder; showOptions = false; if (showReminder) keyboard?.hide() },
                            )
                            hint != null -> Pill(TimeLabel.suggestion(hint.at, env.now, env.use24h), Nomi.White, Nomi.Caramel, dashed = true, onClick = { reminder = hint.at })
                            else -> Pill("Remind me", Nomi.Mist, Nomi.CocoaBody, onClick = { showReminder = true; showOptions = false; keyboard?.hide() })
                        }
                    }
                    if (isPrivate) Pill("Private", Nomi.TodayBg, Nomi.TodayInk, onClick = { setPrivate(false) })
                }
            }

            // Talking into a box that already has words: the new ones show here as you speak,
            // then join the end of the text.
            if (listening && text.isNotEmpty()) {
                Text(
                    heard.ifBlank { "Listening… keep talking" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (heard.isBlank()) Nomi.Faded else Nomi.CocoaBody,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Nomi.Mist)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .animateContentSize(),
                )
            }

            // A pasted link shows its preview in one line, like a chat app; ✕ keeps just the link.
            if (links.isNotEmpty() && !isPrivate && !hidePreview) {
                LinkStrip(links.first(), height = 46.dp) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clickable(role = Role.Button, onClickLabel = "Remove the preview") { hidePreview = true }
                            .semantics { contentDescription = "Remove the preview" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Close, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val lock: @Composable () -> Unit = {
                    RoundButton(
                        icon = if (isPrivate) Icons.Lock else Icons.Unlock,
                        description = "Private",
                        state = if (isPrivate) "On" else "Off",
                        background = if (isPrivate) Nomi.TodayBg else Nomi.Mist,
                        tint = if (isPrivate) Nomi.Caramel else Nomi.Muted,
                        onClick = { setPrivate(!isPrivate) },
                    )
                }
                val send: @Composable () -> Unit = {
                    when {
                        listening -> RoundButton(
                            icon = Icons.Check,
                            description = "Stop listening",
                            background = Nomi.Night,
                            tint = Nomi.NightInk,
                            modifier = Modifier.scale(1f + voice.level * 0.15f),
                            onClick = { voice.stop() },
                        )
                        text.isBlank() && voice.available -> RoundButton(
                            icon = Icons.Mic,
                            description = "Say it instead",
                            background = Nomi.Star,
                            tint = Nomi.Cocoa,
                            outlined = true,
                            onClick = onStartVoice,
                        )
                        else -> RoundButton(
                            icon = Icons.Send,
                            description = if (editId != null) "Save changes" else "Save",
                            background = Nomi.Star,
                            tint = Nomi.Cocoa,
                            outlined = true,
                            enabled = text.isNotBlank(),
                            onClick = ::save,
                        )
                    }
                }
                if (env.hand == Hand.LEFT) send() else lock()
                BasicTextField(
                    value = field,
                    onValueChange = { field = it },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    cursorBrush = SolidColor(Nomi.Caramel),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { save() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus)
                        .semantics { contentDescription = if (isPrivate) "Your private thought" else "Your thought" },
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(if (isPrivate) Nomi.Dough else Nomi.Mist)
                                .then(if (isPrivate) Modifier.border(1.5.dp, Nomi.TodayBg, RoundedCornerShape(24.dp)) else Modifier)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            // With words already typed (or while editing), the mic sits inside
                            // the box, so you can add to them by voice.
                            if (text.isNotEmpty() && voice.available && !listening) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(x = 6.dp, y = 4.dp)
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button, onClickLabel = "Add by voice", onClick = onStartVoice)
                                        .semantics { contentDescription = "Add to it by voice" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Mic, contentDescription = null, tint = Nomi.Caramel, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (text.isEmpty()) {
                                Text(
                                    when {
                                        listening && heard.isNotBlank() -> heard
                                        listening -> "Listening… say it"
                                        isPrivate -> "A private thought…"
                                        else -> "What's on your mind?"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (listening && heard.isNotBlank()) Nomi.Cocoa else Nomi.Faded,
                                )
                            }
                            Box(Modifier.padding(end = if (text.isNotEmpty() && voice.available && !listening) 28.dp else 0.dp)) { inner() }
                        }
                    },
                )
                if (env.hand == Hand.LEFT) lock() else send()
            }
        }
    }
}

/** Round 48dp button used beside the typing box. */
@Composable
private fun RoundButton(
    icon: ImageVector,
    description: String,
    background: Color,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: String? = null,
    outlined: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(CircleShape)
            .background(background)
            .then(if (outlined) Modifier.border(2.5.dp, Nomi.Cocoa, CircleShape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics {
                contentDescription = description
                if (state != null) stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun FlavourChip(flavour: Flavour?, kind: Kind, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (open) Nomi.Dough else Nomi.Mist)
            .then(if (open) Modifier.border(1.5.dp, Nomi.Cocoa, RoundedCornerShape(999.dp)) else Modifier)
            .clickable(role = Role.Button, onClickLabel = if (open) "Hide details" else "Change type and flavour", onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (flavour != null) {
            NomiPicture(NomiArt.flavour(flavour), 28.dp)
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(
            flavour?.let { NomiArt.label(it) + if (kind == Kind.NOTE) " note" else " task" } ?: if (kind == Kind.NOTE) "Note" else "Task",
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Task or note, and the flavour. Opened from the flavour chip. */
@Composable
internal fun OptionsCard(kind: Kind, flavour: Flavour?, auto: Boolean, onKind: (Kind) -> Unit, onFlavour: (Flavour?) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Nomi.Mist)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Segmented(
            options = listOf(Kind.TASK, Kind.NOTE),
            selected = kind,
            label = { if (it == Kind.TASK) "Task" else "Note" },
            onSelect = onKind,
            modifier = Modifier.fillMaxWidth(),
            track = Nomi.Segment,
        )
        Flavour.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { f ->
                    val on = f == flavour
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (on) Nomi.Dough else Nomi.White)
                            .border(2.dp, if (on) Nomi.Cocoa else Nomi.White, RoundedCornerShape(14.dp))
                            .clickable(role = Role.RadioButton) { onFlavour(if (on) null else f) }
                            .semantics { selected = on },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        NomiPicture(NomiArt.flavour(f), 30.dp, Modifier.padding(top = 4.dp))
                        Text(
                            NomiArt.label(f),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (on) Nomi.Cocoa else Nomi.Muted,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
            }
        }
        if (auto && flavour != null) Text("Nomi picked ${NomiArt.label(flavour)} from your words. Tap another to change it.", style = MaterialTheme.typography.bodySmall)
    }
}
