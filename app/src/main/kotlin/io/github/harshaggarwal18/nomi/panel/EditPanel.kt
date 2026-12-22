package io.github.harshaggarwal18.nomi.panel

import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Links
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.SectionLabel
import io.github.harshaggarwal18.nomi.ui.SoftIconButton
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * Edit in full: the title (what Simple view shows), details, Task or Note, kind, reminder,
 * links and private. Nothing changes until Save; Back or Cancel leaves the thought as it was.
 */
@Composable
fun EditPanel(
    env: PanelEnv,
    id: Long,
    voice: Voice,
    onDictate: () -> Unit,
    dragHandle: Modifier,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    // Read from the database, not only the list: the list may still be loading when Edit opens.
    var loaded by remember(id) { mutableStateOf<io.github.harshaggarwal18.nomi.core.Thought?>(null) }
    var looked by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        loaded = graph.repo.get(id)
        looked = true
    }
    val t = env.thoughts.firstOrNull { it.id == id } ?: loaded
    if (t == null || t.isDeleted || !env.private.canRead(t)) {
        if (looked) LaunchedEffect(Unit) { onCancel() }
        return
    }
    EditForm(env, t, voice, onDictate, dragHandle, onCancel, onSaved)
}

@Composable
private fun EditForm(
    env: PanelEnv,
    t: io.github.harshaggarwal18.nomi.core.Thought,
    voice: Voice,
    onDictate: () -> Unit,
    dragHandle: Modifier,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val id = t.id

    var title by remember(id) { mutableStateOf(TextFieldValue(t.text, TextRange(t.text.length))) }
    var details by remember(id) { mutableStateOf(TextFieldValue(t.details.orEmpty(), TextRange(t.details.orEmpty().length))) }
    var kind by remember(id) { mutableStateOf(t.kind) }
    var flavour by remember(id) { mutableStateOf(t.flavour) }
    var remindAt by remember(id) { mutableStateOf(t.remindAt) }
    var isPrivate by remember(id) { mutableStateOf(t.isPrivate) }
    var hidePreviews by remember(id) { mutableStateOf(t.hidePreviews) }
    var showKind by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // Which box spoken words go into.
    var talkingInto by remember { mutableStateOf<String?>(null) }
    val heard = rememberTyped(if (voice.busy) voice.partial else "")

    val links = remember(title.text, details.text) { Links.find(title.text + "\n" + details.text) }
    LaunchedEffect(links, isPrivate, hidePreviews) {
        if (!isPrivate && !hidePreviews) links.forEach { graph.previews.want(it) }
    }

    // Words said into the mic join the end of the box you were in.
    LaunchedEffect(voice.state) {
        when (val s = voice.state) {
            is VoiceState.Heard -> {
                val said = s.text.trim()
                if (said.isNotEmpty()) {
                    if (talkingInto == "title") {
                        val joined = listOf(title.text.trimEnd(), said).filter { it.isNotEmpty() }.joinToString(" ")
                        title = TextFieldValue(joined, TextRange(joined.length))
                    } else {
                        val joined = listOf(details.text.trimEnd(), said).filter { it.isNotEmpty() }.joinToString(" ")
                        details = TextFieldValue(joined, TextRange(joined.length))
                    }
                }
                talkingInto = null
                voice.clear()
            }
            is VoiceState.Failed -> {
                Toast.makeText(context, s.reason, Toast.LENGTH_SHORT).show()
                talkingInto = null
                voice.clear()
            }
            else -> Unit
        }
    }

    fun save() {
        val clean = title.text.trim().ifEmpty {
            // No title: the first line of the details becomes it, so nothing is ever blank.
            details.text.trim().lineSequence().firstOrNull()?.take(120).orEmpty()
        }
        if (clean.isEmpty() || busy) return
        if (isPrivate && !t.isPrivate && !env.private.available) {
            Toast.makeText(context, "Set a screen lock in your phone's settings first, so private thoughts can be locked.", Toast.LENGTH_LONG).show()
            return
        }
        busy = true
        scope.launch {
            graph.repo.edit(id, clean, kind, flavour, if (kind == Kind.TASK) remindAt else null, isPrivate, details = details.text)
            if (hidePreviews != t.hidePreviews) graph.repo.setHidePreviews(id, hidePreviews)
            busy = false
            onSaved()
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SheetTop(dragHandle) {
            Row(Modifier.padding(start = 8.dp, end = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Cancel",
                    style = MaterialTheme.typography.labelLarge,
                    color = Nomi.Muted,
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button, onClick = onCancel)
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                )
                Text(
                    "Edit",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).semantics { heading() },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                ClayButton(text = "Save", onClick = ::save, enabled = title.text.isNotBlank() || details.text.isNotBlank(), modifier = Modifier.width(108.dp))
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Field("Title (what Simple view shows)") {
                EditBox(
                    value = title,
                    onValue = { title = it },
                    description = "Title",
                    big = true,
                    listening = voice.busy && talkingInto == "title",
                    partial = heard,
                    onMic = if (voice.available) ({ talkingInto = "title"; onDictate() }) else null,
                    onStop = { voice.stop() },
                )
            }
            Field("Details") {
                EditBox(
                    value = details,
                    onValue = { details = it },
                    description = "Details",
                    placeholder = "Steps, numbers, links… anything more",
                    minLines = 4,
                    listening = voice.busy && talkingInto != "title",
                    partial = heard,
                    onMic = if (voice.available) ({ talkingInto = "details"; onDictate() }) else null,
                    onStop = { voice.stop() },
                )
            }

            Field("Type and kind") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(
                        (if (kind == Kind.TASK) "Task" else "Note") + " · " + (flavour?.let { io.github.harshaggarwal18.nomi.ui.NomiArt.label(it) } ?: "Plain"),
                        if (showKind) Nomi.Star else Nomi.Mist,
                        Nomi.Cocoa,
                        onClick = { showKind = !showKind; showReminder = false },
                    )
                }
                AnimatedVisibility(showKind, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    OptionsCard(kind = kind, flavour = flavour, auto = false, onKind = { kind = it }, onFlavour = { flavour = it })
                }
            }

            if (kind == Kind.TASK) {
                Field("Remind me") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val at = remindAt
                        if (at != null) {
                            Pill(TimeLabel.reminder(at, env.now, env.use24h), Nomi.TodayBg, Nomi.TodayInk, onClick = { showReminder = !showReminder; showKind = false })
                            Pill("None", Nomi.Mist, Nomi.CocoaBody, onClick = { remindAt = null; showReminder = false })
                        } else {
                            Pill("Pick a time", Nomi.Mist, Nomi.CocoaBody, onClick = { showReminder = !showReminder; showKind = false })
                        }
                    }
                    AnimatedVisibility(showReminder, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        ReminderChoices(
                            env = env,
                            suggestion = null,
                            current = remindAt,
                            onPick = { at: LocalDateTime? -> remindAt = at; showReminder = false },
                            onDismiss = { showReminder = false },
                        )
                    }
                }
            }

            Field("Links") {
                if (links.isEmpty()) {
                    Text("Paste a link in the title or details and its preview shows here.", style = MaterialTheme.typography.bodySmall)
                } else {
                    links.forEach { url ->
                        if (isPrivate || hidePreviews) {
                            Text(url, style = MaterialTheme.typography.bodySmall, color = Nomi.Muted, maxLines = 1)
                        } else {
                            LinkStrip(url, height = 46.dp) { CopyButton { copyLink(context, url) } }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Paste a link", Nomi.Mist, Nomi.CocoaBody, onClick = {
                        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                        val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        val found = Links.find(pasted)
                        if (found.isEmpty()) {
                            Toast.makeText(context, "No link copied yet. Copy one, then tap here.", Toast.LENGTH_SHORT).show()
                        } else {
                            val joined = listOf(details.text.trimEnd(), found.joinToString("\n")).filter { it.isNotEmpty() }.joinToString("\n")
                            details = TextFieldValue(joined, TextRange(joined.length))
                        }
                    })
                    if (links.isNotEmpty() && !isPrivate) {
                        Pill(
                            if (hidePreviews) "Show previews" else "Hide previews",
                            Nomi.Mist,
                            Nomi.CocoaBody,
                            onClick = { hidePreviews = !hidePreviews },
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Switch) { isPrivate = !isPrivate }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Lock, contentDescription = null, tint = Nomi.Muted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Private", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    Text("Locked in the list; links never fetch a preview", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = isPrivate,
                    onCheckedChange = { isPrivate = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = Nomi.Caramel),
                )
            }
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(label)
        content()
    }
}

@Composable
private fun EditBox(
    value: TextFieldValue,
    onValue: (TextFieldValue) -> Unit,
    description: String,
    placeholder: String = "",
    big: Boolean = false,
    minLines: Int = 1,
    listening: Boolean,
    partial: String,
    onMic: (() -> Unit)?,
    onStop: () -> Unit,
) {
    val style = if (big) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyLarge
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onValue,
            textStyle = style.copy(color = Nomi.Cocoa),
            cursorBrush = SolidColor(Nomi.Caramel),
            minLines = minLines,
            maxLines = if (big) 4 else 14,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Nomi.Mist)
                        .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.text.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = style, color = Nomi.Placeholder)
                        inner()
                    }
                    when {
                        listening -> SoftIconButton(Icons.Check, "Stop listening", onStop, background = Nomi.Night)
                        onMic != null -> Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(role = Role.Button, onClickLabel = "Add by voice", onClick = onMic)
                                .semantics { contentDescription = "Add to $description by voice" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Mic, contentDescription = null, tint = Nomi.Caramel, modifier = Modifier.size(18.dp)) }
                    }
                }
            },
        )
        if (listening) Text(partial.ifBlank { "Listening… keep talking" }, style = MaterialTheme.typography.bodySmall, color = Nomi.Muted)
    }
}
