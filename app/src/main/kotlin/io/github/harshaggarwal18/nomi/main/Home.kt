package io.github.harshaggarwal18.nomi.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.Motion
import io.github.harshaggarwal18.nomi.data.AppIcon
import io.github.harshaggarwal18.nomi.data.Avatar
import io.github.harshaggarwal18.nomi.data.BubbleSize
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.data.TapAction
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Segmented
import io.github.harshaggarwal18.nomi.ui.SectionLabel
import kotlinx.coroutines.launch

/** What you see when you open Nomi from the app drawer: is it floating, and how it behaves. */
@Composable
fun Home(access: Access, actions: AccessActions) {
    val context = LocalContext.current
    val graph = context.graph
    val settings by graph.settings.state.collectAsState()
    val live by graph.repo.live.collectAsState(initial = emptyList())
    val deleted by graph.repo.deleted.collectAsState(initial = emptyList())
    val money by graph.money.entries.collectAsState(initial = emptyList())
    val backup by graph.backup.status.collectAsState()
    val googleStatus by graph.google.status.collectAsState()
    val scope = rememberCoroutineScope()
    var showLicenses by remember { mutableStateOf(false) }
    var showDeleted by remember { mutableStateOf(false) }

    val floating = settings.bubbleOn && access.overlay
    val open = live.count { !it.isDone }

    Column(
        Modifier
            .fillMaxSize()
            .background(Nomi.Mist)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Hello card
        Card(color = Nomi.Sky) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                NomiPicture(if (floating) NomiArt.portrait else NomiArt.faceSleepy, 84.dp)
                Column(Modifier.weight(1f)) {
                    Text(NomiArt.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                    Text(
                        when {
                            !access.overlay -> "Can't float yet: needs one permission."
                            floating -> if (open == 0) "Floating, and all eaten up." else "Floating, holding $open ${if (open == 1) "thought" else "thoughts"}."
                            else -> "Resting. Switch me on to float."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Nomi.Muted,
                    )
                }
            }
            ToggleRow(
                title = "Float on screen",
                checked = floating,
                enabled = access.overlay,
                onChange = { on -> if (on) actions.startBubble() else actions.stopBubble() },
            )
            ClayButton("Open my list", onClick = actions.openList)
        }

        // Anything Android still needs
        if (!access.overlay || !access.notifications || !access.exactAlarms) {
            SectionLabel("Needs your OK")
            if (!access.overlay) {
                AccessRow("Float over other apps", "Needed so I can sit at the edge of your screen.", granted = false, needed = true, onClick = actions.overlay)
            }
            if (!access.notifications) {
                AccessRow("Notifications", "Reminders can't reach you without this.", granted = false, onClick = actions.notifications)
            }
            if (!access.exactAlarms) {
                AccessRow("Alarms & reminders", "Without this, reminders may ring a few minutes late.", granted = false, onClick = actions.exactAlarms)
            }
        }

        SectionLabel("Your buddy")
        Card {
            BuddyPicker(settings.avatar) { a ->
                // Each buddy has its own outfits, so a new buddy starts without one.
                graph.settings.update { if (it.avatar == a) it else it.copy(avatar = a, outfit = 0) }
            }
            val outfits = NomiArt.set(settings.avatar).outfits
            if (outfits.isNotEmpty()) {
                OutfitPicker(settings.avatar, settings.outfit) { n -> graph.settings.update { it.copy(outfit = n) } }
            }
            Setting(
                "App icon",
                when (settings.appIcon) {
                    AppIcon.MATCH -> "Follows your buddy. Changes when you leave the app; some home screens take a moment, or move the icon."
                    else -> "Changes when you leave the app. Some home screens take a moment, or move the icon."
                },
            ) {
                Segmented(
                    options = AppIcon.entries,
                    selected = settings.appIcon,
                    label = { if (it == AppIcon.MATCH) "Match" else it.title },
                    onSelect = { v -> graph.settings.update { it.copy(appIcon = v) } },
                )
            }
            ToggleRow(
                title = "Round background",
                body = "A circle behind ${NomiArt.name} on screen, like its app icon.",
                checked = settings.bubbleBackdrop,
                onChange = { on -> graph.settings.update { it.copy(bubbleBackdrop = on) } },
            )
            ToggleRow(
                title = "Shadow under ${NomiArt.name}",
                body = "A soft shadow, so it looks like it floats above your apps.",
                checked = settings.bubbleShadow,
                onChange = { on -> graph.settings.update { it.copy(bubbleShadow = on) } },
            )
            ToggleRow(
                title = "Sounds",
                body = "Little sounds when you save, tick off, delete, share or settle money. Quiet when your phone is on silent or vibrate.",
                checked = settings.sounds,
                onChange = { on ->
                    graph.settings.update { it.copy(sounds = on) }
                    if (on) io.github.harshaggarwal18.nomi.ui.Sounds.play(io.github.harshaggarwal18.nomi.ui.Sfx.NOM)
                },
            )
        }

        SectionLabel("How to use")
        Card {
            // Grouped so you can find a feature by what you want to do. One line each.
            GestureGroup("The bubble", first = true)
            Gesture("Tap ${NomiArt.name}", if (settings.tapAction == TapAction.LIST) "Your list" else "Start typing")
            Gesture("Shake ${NomiArt.name}", "Quick note")
            Gesture("Push ${NomiArt.name} into the edge", "It peeks; tap to bring it back")
            Gesture("Drag ${NomiArt.name} to \u2715", "Hide it")

            GestureGroup("Add a thought")
            Gesture("Type, then send", "Saved at once")
            Gesture("Lock beside the typing box", "Private (fingerprint)")
            Gesture("Share text from any app", "Lands in a Nomi note")

            GestureGroup("Voice and summaries")
            Gesture("Hold ${NomiArt.name}, talk, let go", "Voice note saved; Gemini writes it down (Hinglish too)")
            Gesture("Tap a voice note, then More", "Play its recording")
            Gesture("Long thought", "Gets a short summary; your words stay under it")

            GestureGroup("Your list")
            Gesture("Tap a task", "Every word, details, links \u00B7 Done \u00B7 Edit \u00B7 More \u00B7 Delete")
            Gesture("Double-tap a task", "Edit in full: title, details, kind, reminder, links")
            Gesture("Swipe a task", "Right: done \u00B7 Left: delete")
            Gesture("Done group \u203A Clear", "Finished tasks go to Recently deleted")
            Gesture("Pinch the list", "Simple \u2194 Detailed")
            Gesture("Hold the big ${NomiArt.name}", "Fit the panel to your thumb; a smaller panel gets smaller text")

            GestureGroup("Drag a task")
            Gesture("Hold, drag up into ${NomiArt.name}", "Done (${NomiArt.name} eats it)")
            Gesture("Hold, drag down", "Put it off: tonight, tomorrow\u2026")
            Gesture("Hold, let go", "Pick some and share")

            GestureGroup("Links")
            Gesture("Paste or share a link", "A small preview with its picture")
            Gesture("Tap a link", "Open it")
            Gesture("Hold a link, or its copy button", "Copy the link")

            GestureGroup("Money")
            Gesture("Money button, bottom of the list", "Who owes whom")
            Gesture("Money \u203A Add \u203A Repeat", "Add an amount every day, week or month")
        }

        SectionLabel("Money")
        Card {
            val totals = io.github.harshaggarwal18.nomi.core.Ledger.totals(money)
            if (settings.moneyLocked) {
                Text("Locked. Open it with your fingerprint to see the sums.", style = MaterialTheme.typography.bodySmall)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Sum("You'll get", io.github.harshaggarwal18.nomi.panel.MoneyFormat.amount(totals.youGet), Nomi.Success, Modifier.weight(1f))
                    Sum("You owe", io.github.harshaggarwal18.nomi.panel.MoneyFormat.amount(totals.youOwe), Nomi.Overdue, Modifier.weight(1f))
                }
            }
            LinkRow("Open Money", onClick = actions.openMoney)
            ToggleRow(
                title = "Lock Money with fingerprint",
                body = "Turning it off asks for your fingerprint first.",
                checked = settings.moneyLocked,
                onChange = { on ->
                    if (on) graph.settings.update { it.copy(moneyLocked = true) } else actions.unlockMoney()
                },
            )
        }

        SectionLabel("Your list")
        Card {
            Setting("List view", "Pinch the list to switch any time.") {
                Segmented(
                    options = ListView.entries,
                    selected = settings.listView,
                    label = { if (it == ListView.SIMPLE) "Simple" else "Detailed" },
                    onSelect = { v -> graph.settings.update { it.copy(listView = v) } },
                )
            }
            Setting("Tapping Nomi", if (settings.tapAction == TapAction.LIST) "Shake Nomi to start typing." else "Opens the typing box. Swipe it up to see your list.") {
                Segmented(
                    options = TapAction.entries,
                    selected = settings.tapAction,
                    label = { if (it == TapAction.LIST) "Shows my list" else "Starts typing" },
                    onSelect = { v -> graph.settings.update { it.copy(tapAction = v) } },
                )
            }
            Setting("The hand you hold your phone with", "Ticks and the send button go on this side, within reach of your thumb.") {
                Segmented(
                    options = listOf(Hand.LEFT, Hand.RIGHT),
                    selected = settings.hand,
                    label = { if (it == Hand.LEFT) "Left" else "Right" },
                    onSelect = { v -> graph.settings.update { it.copy(hand = v) } },
                )
            }
            LinkRow("Panel size: fit it to your thumb", onClick = actions.panelSize)
            Setting("Clear finished tasks", io.github.harshaggarwal18.nomi.core.DoneCleanup.note(settings.clearDone.after) + ". They wait 30 days in Recently deleted.") {
                Segmented(
                    options = io.github.harshaggarwal18.nomi.data.ClearDone.entries,
                    selected = settings.clearDone,
                    label = {
                        when (it) {
                            io.github.harshaggarwal18.nomi.data.ClearDone.NOW -> "Now"
                            io.github.harshaggarwal18.nomi.data.ClearDone.DAY -> "1 day"
                            io.github.harshaggarwal18.nomi.data.ClearDone.WEEK -> "1 week"
                            io.github.harshaggarwal18.nomi.data.ClearDone.NEVER -> "Never"
                        }
                    },
                    onSelect = { v -> graph.settings.update { it.copy(clearDone = v) } },
                )
            }
            val ai by androidx.compose.runtime.produceState(io.github.harshaggarwal18.nomi.data.AiStatus.CHECKING) {
                value = graph.summaries.status()
            }
            ToggleRow(
                title = "Summarize long thoughts",
                body = when (ai) {
                    io.github.harshaggarwal18.nomi.data.AiStatus.CHECKING -> "Checking this phone\u2026"
                    io.github.harshaggarwal18.nomi.data.AiStatus.GEMINI -> "Written by Gemini with your key, for thoughts of about 16 words or 100 characters and more. Private thoughts are never sent. Checked against your words, which always stay under it."
                    io.github.harshaggarwal18.nomi.data.AiStatus.READY -> "Written by this phone's own AI; nothing leaves the phone. Checked against your words, which always stay under it."
                    io.github.harshaggarwal18.nomi.data.AiStatus.DOWNLOADING -> "This phone's AI is getting ready. Until then, Nomi only tidies filler like \u201Cumm\u201D. Your words always stay."
                    io.github.harshaggarwal18.nomi.data.AiStatus.NOT_ON_THIS_PHONE -> "This phone has no on-device AI, so Nomi only tidies filler like \u201Cumm\u201D and repeats. Your words always stay."
                },
                checked = settings.summaries,
                onChange = { on -> graph.settings.update { it.copy(summaries = on) } },
            )
        }

        SectionLabel("Voice notes and Gemini")
        Card { GeminiBlock(settings.holdToRecord) }

        SectionLabel("Private thoughts and talking")
        Card {
            Text(
                "Tap the lock beside the typing box to keep a thought private. It shows as a locked row, and its reminders say only \u201ca private reminder\u201d, until you unlock with your fingerprint, face or screen lock. Like everything in Nomi, it is stored encrypted on the phone.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                if (settings.holdToRecord) {
                    "Hold Nomi and talk, then let go: a voice note is saved as a task straight away, its recording encrypted on the phone. Gemini then writes down your words and a short summary."
                } else {
                    "Hold Nomi and talk, then let go: your words are saved as a task. Your phone's speech service turns them into text as you speak. On some phones that happens on the phone; on others the audio goes to Google. No recording is kept."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            AccessRow(
                "Microphone",
                if (access.mic) "Allowed. Hold Nomi to talk." else "Asked the first time you hold Nomi. You can allow it now.",
                granted = access.mic,
                onClick = actions.mic,
            )
        }

        SectionLabel("${NomiArt.name} on screen")
        Card {
            Setting("Size") {
                Segmented(
                    options = BubbleSize.entries,
                    selected = settings.bubbleSize,
                    label = { when (it) { BubbleSize.S -> "Small"; BubbleSize.M -> "Medium"; BubbleSize.L -> "Large" } },
                    onSelect = { v -> graph.settings.update { it.copy(bubbleSize = v) } },
                )
            }
            Setting(
                "How Nomi moves",
                when (settings.motion) {
                    Motion.LIVELY -> "Plays a short animation when it eats, wakes or cheers. Each plays once, then rests."
                    Motion.CALM -> "Still pictures, plus a small animation only when a reminder is overdue."
                    Motion.STILL -> "Never animates. Lightest on battery."
                },
            ) {
                Segmented(
                    options = Motion.entries,
                    selected = settings.motion,
                    label = { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                    onSelect = { v -> graph.settings.update { it.copy(motion = v) } },
                )
            }
            ToggleRow(
                title = "Follow battery saver",
                body = "Stay still while battery saver is on.",
                checked = settings.followBatterySaver,
                onChange = { on -> graph.settings.update { it.copy(followBatterySaver = on) } },
            )
            if (!access.batteryFree) {
                AccessRow(
                    "Keep Nomi alive",
                    "Some phones stop floating apps after a while. Set Nomi's battery use to \u201cunrestricted\u201d.",
                    granted = false,
                    onClick = actions.battery,
                    extra = "Steps for my phone" to actions.brandHelp,
                )
            }
        }

        SectionLabel("Never lose a thought")
        Card {
            Text(
                "Unfinished words are kept as a draft until you save them. Deleted thoughts wait here for 30 days.",
                style = MaterialTheme.typography.bodySmall,
            )
            GoogleBlock(settings.googleAccount, googleStatus, actions)
            BackupBlock(settings.backupFolder, settings.backupFile, settings.backupPrivate, backup, actions)
            val graphHere = LocalContext.current.graph
            val hasPassword = remember(backup, googleStatus) { graphHere.vault.hasBackupKey }
            LinkRow(
                text = if (hasPassword) "Backups are locked with your password" else "Set a backup password (backups are paused until you do)",
                onClick = actions.backupPassword,
                trailing = if (hasPassword) "Change" else "Set",
            )
            LinkRow(
                text = if (deleted.isEmpty()) "Recently deleted: empty" else "Recently deleted (${deleted.size})",
                enabled = deleted.isNotEmpty(),
                onClick = { showDeleted = !showDeleted },
                trailing = if (deleted.isEmpty()) "" else if (showDeleted) "Hide" else "Show",
            )
            if (showDeleted) {
                deleted.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NomiPicture(NomiArt.icon(t.flavour, t.kind), 36.dp)
                        Text(
                            if (t.isPrivate) "Private thought (restore it, then unlock to read)" else t.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (t.isPrivate) Nomi.Muted else Nomi.Cocoa,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        SmallAction("Restore", primary = false) { scope.launch { graph.repo.restore(t.id) } }
                    }
                }
            }
        }

        SectionLabel("Updates")
        Card { UpdateBlock() }

        SectionLabel("About")
        Card {
            LinkRow("Nomi is open source (MIT). See the code", onClick = actions.openSource)
            LinkRow("Font licenses", onClick = { showLicenses = true })
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showLicenses) {
        val text = remember {
            listOf("OFL-Nunito.txt", "OFL-DMSans.txt").joinToString("\n\n") { name ->
                runCatching { context.assets.open("licenses/$name").bufferedReader().use { it.readText() } }.getOrDefault("")
            }
        }
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Close") } },
            title = { Text("Nunito and DM Sans") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }
            },
            containerColor = Nomi.White,
        )
    }
}

/** Classic, Nomi or Poni: three cards side by side, each showing its smiling face. */
@Composable
internal fun BuddyPicker(selected: Avatar, onSelect: (Avatar) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Avatar.entries.forEach { avatar ->
            val on = avatar == selected
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) Nomi.Sky else Nomi.Mist)
                    .border(if (on) 2.5.dp else 1.dp, if (on) Nomi.Cocoa else Nomi.Line, RoundedCornerShape(18.dp))
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(avatar) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NomiPicture(NomiArt.set(avatar).happy, 60.dp)
                Text(avatar.title, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Black else FontWeight.Bold)
            }
        }
    }
}

/**
 * The wardrobe: the buddy big in what it wears, shelves to pick from (Classics, Dress-up,
 * Onesies, Desi), and a grid of that shelf. One tap dresses; "Surprise me" picks one at random.
 */
@Composable
private fun OutfitPicker(avatar: Avatar, selected: Int, onSelect: (Int) -> Unit) {
    val set = NomiArt.set(avatar)
    val worn = set.outfits.getOrNull(selected - 1)
    val groups = remember(avatar) { io.github.harshaggarwal18.nomi.ui.OutfitGroup.entries.filter { g -> set.outfits.any { it.group == g } } }
    var shelf by remember(avatar) { mutableStateOf(worn?.group ?: groups.first()) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun pick(n: Int) {
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onSelect(n)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Outfit", style = MaterialTheme.typography.labelLarge)
        // The buddy, big, in what it wears now.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nomi.Sky).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            androidx.compose.animation.Crossfade(targetState = worn?.picture ?: set.happy, label = "outfit") { pic ->
                NomiPicture(pic, 96.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(worn?.name ?: "No outfit", style = MaterialTheme.typography.titleMedium, color = Nomi.Cocoa)
                Text(
                    if (worn != null) worn.group.title else "${set.outfits.size} to try on",
                    style = MaterialTheme.typography.bodySmall, color = Nomi.Muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WardrobeChip("Surprise me") {
                        val choices = set.outfits.indices.map { it + 1 }.filter { it != selected }
                        val n = choices.random()
                        set.outfits.getOrNull(n - 1)?.let { shelf = it.group }
                        pick(n)
                    }
                    if (worn != null) WardrobeChip("Take off") { pick(0) }
                }
            }
        }
        // Shelves.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nomi.Mist).padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            groups.forEach { g ->
                val on = g == shelf
                val count = set.outfits.count { it.group == g }
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) Nomi.White else androidx.compose.ui.graphics.Color.Transparent)
                        .selectable(selected = on, role = Role.Tab) { shelf = g }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(g.title, style = MaterialTheme.typography.labelMedium, color = if (on) Nomi.Cocoa else Nomi.Muted, maxLines = 1)
                    Text("$count", style = MaterialTheme.typography.labelSmall, color = Nomi.Faded)
                }
            }
        }
        // The shelf: four to a row, each with its name.
        val onShelf = set.outfits.withIndex().filter { it.value.group == shelf }
        androidx.compose.animation.AnimatedContent(targetState = shelf, label = "shelf") { g ->
            val items = set.outfits.withIndex().filter { it.value.group == g }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (i, outfit) -> OutfitTile(outfit, on = i + 1 == selected, Modifier.weight(1f)) { pick(i + 1) } }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (onShelf.isEmpty()) Text("Nothing here yet.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun WardrobeChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .background(Nomi.White)
            .border(1.dp, Nomi.Line, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = Nomi.Cocoa) }
}

@Composable
private fun OutfitTile(outfit: io.github.harshaggarwal18.nomi.ui.Outfit, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val grow by androidx.compose.animation.core.animateFloatAsState(
        if (on) 1.03f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "tile",
    )
    Column(
        modifier
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .clip(RoundedCornerShape(16.dp))
            .background(if (on) Nomi.Sky else Nomi.Mist)
            .border(if (on) 2.5.dp else 1.dp, if (on) Nomi.Cocoa else Nomi.Line, RoundedCornerShape(16.dp))
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = outfit.name }
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NomiPicture(outfit.picture, 56.dp)
        Text(
            outfit.name, style = MaterialTheme.typography.labelSmall, color = Nomi.CocoaBody,
            maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, minLines = 2,
        )
    }
}

@Composable
private fun Card(color: androidx.compose.ui.graphics.Color = Nomi.White, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(color)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
private fun Setting(title: String, body: String? = null, control: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        control()
        if (body != null) Text(body, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, body: String? = null, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = null, // the whole row is the switch
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Nomi.White,
                checkedTrackColor = Nomi.Success,
                uncheckedThumbColor = Nomi.Muted,
                uncheckedTrackColor = Nomi.White,
                uncheckedBorderColor = Nomi.Muted,
            ),
        )
    }
}

/** "Check for updates": asks GitHub, then opens the newest APK so the browser downloads it. */
@Composable
private fun UpdateBlock() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<io.github.harshaggarwal18.nomi.data.UpdateCheck.Result?>(null) }
    fun open(url: String) {
        runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
    fun check() {
        busy = true
        scope.launch {
            val r = context.graph.updates.check(current)
            busy = false
            result = r
            if (r is io.github.harshaggarwal18.nomi.data.UpdateCheck.Result.Newer) open(r.release.apkUrl ?: r.release.pageUrl)
        }
    }

    Text("You have version $current", style = MaterialTheme.typography.bodyMedium, color = Nomi.Muted)
    when (val r = result) {
        is io.github.harshaggarwal18.nomi.data.UpdateCheck.Result.Newer -> {
            Text(
                if (r.release.apkUrl != null) "Version ${r.release.version} is downloading in your browser. Open it when it finishes to install. Your thoughts and money stay."
                else "Version ${r.release.version} is out. Its page is open in your browser.",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinkRow("Download version ${r.release.version} again", onClick = { open(r.release.apkUrl ?: r.release.pageUrl) })
            LinkRow("What's new", onClick = { open(r.release.pageUrl) })
        }
        is io.github.harshaggarwal18.nomi.data.UpdateCheck.Result.UpToDate ->
            Text("You have the newest version.", style = MaterialTheme.typography.bodyMedium, color = Nomi.Success)
        io.github.harshaggarwal18.nomi.data.UpdateCheck.Result.Failed -> {
            Text("Couldn't reach GitHub. Check your internet, or open the releases page.", style = MaterialTheme.typography.bodyMedium, color = Nomi.Overdue)
            LinkRow("Open the releases page", onClick = { open(io.github.harshaggarwal18.nomi.core.Updates.LATEST_PAGE) })
        }
        null -> Unit
    }
    if (result !is io.github.harshaggarwal18.nomi.data.UpdateCheck.Result.Newer) {
        ClayButton(if (busy) "Checking\u2026" else "Check for updates", onClick = { if (!busy) check() }, enabled = !busy)
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit, enabled: Boolean = true, trailing: String = "\u203A") {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text(trailing, style = MaterialTheme.typography.labelLarge, color = Nomi.Muted)
    }
}

@Composable
private fun Sum(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Nomi.Muted)
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The backup file: one JSON file in a folder you choose (Documents, Drive...). Android keeps
 * such a folder when Nomi is uninstalled, so reinstalling and restoring brings everything back.
 */
@Composable
private fun BackupBlock(folder: String?, file: String?, includePrivate: Boolean, status: io.github.harshaggarwal18.nomi.data.BackupStatus, actions: AccessActions) {
    val graph = LocalContext.current.graph
    val scope = rememberCoroutineScope()
    if (folder == null && file == null) {
        // The account backup above is the main one; a file is for people who want to hold it themselves.
        LinkRow("Or keep a backup file you can see (Drive, Documents\u2026)", onClick = actions.chooseBackupFile)
        LinkRow("Or a folder on this phone", onClick = actions.chooseBackupFolder)
    } else {
        val name = if (file != null) remember(file) { graph.backup.fileName(file) } else remember(folder) { graph.backup.folderName(folder!!) } ?: "your folder"
        val line = when {
            status.problem != null -> status.problem
            status.lastAt != null -> "Backing up to $name \u00B7 saved ${android.text.format.DateUtils.getRelativeTimeSpanString(status.lastAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS)}"
            else -> "Backing up to $name"
        }
        Text(line, style = MaterialTheme.typography.bodySmall, color = if (status.problem != null) Nomi.Overdue else Nomi.CocoaBody)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction("Back up now", primary = true) { scope.launch { graph.backup.writeNow(force = true) } }
            SmallAction(if (file != null) "Change" else "Change folder", primary = false, onClick = if (file != null) actions.chooseBackupFile else actions.chooseBackupFolder)
            SmallAction("Stop", primary = false, onClick = actions.stopBackup)
        }
        ToggleRow(
            title = "Include private thoughts",
            body = "The file is plain text: anyone who opens it can read them.",
            checked = includePrivate,
            // The backup rewrites itself when this changes.
            onChange = { on -> graph.settings.update { it.copy(backupPrivate = on) } },
        )
    }
    LinkRow("Restore from a backup file", onClick = actions.restoreBackup)
    LinkRow("Save a copy somewhere else", onClick = actions.saveBackupCopy)
}

/** "Back up to my Google account": link, then it backs up by itself. */
@Composable
private fun GoogleBlock(account: String?, status: io.github.harshaggarwal18.nomi.data.BackupStatus, actions: AccessActions) {
    if (account == null) {
        Text(
            "Uninstalling Nomi wipes its storage. Link your Google account and Nomi backs up by itself to a private folder in your Google Drive. On a new phone, link the same account to bring everything back.",
            style = MaterialTheme.typography.bodySmall,
        )
        ClayButton("Link Google account", onClick = actions.linkGoogle)
        return
    }
    val line = when {
        status.problem != null -> status.problem
        status.lastAt != null -> "Backing up to $account \u00B7 saved ${android.text.format.DateUtils.getRelativeTimeSpanString(status.lastAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS)}"
        else -> "Backing up to $account"
    }
    Text(line, style = MaterialTheme.typography.bodySmall, color = if (status.problem != null) Nomi.Overdue else Nomi.CocoaBody)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallAction("Back up now", primary = true, onClick = actions.googleBackupNow)
        SmallAction("Bring back", primary = false, onClick = actions.linkGoogle)
        SmallAction("Unlink", primary = false, onClick = actions.unlinkGoogle)
    }
    Text(
        "Kept in a hidden folder only Nomi can open. Unlinking keeps the backup there; you can delete it in your Google account\u2019s Drive settings.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun GestureGroup(title: String, first: Boolean = false) {
    if (!first) androidx.compose.material3.HorizontalDivider(color = Nomi.Muted.copy(alpha = 0.18f))
    Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Nomi.Caramel,
        modifier = Modifier.semantics { heading() })
}

@Composable
private fun Gesture(gesture: String, what: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(gesture, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        Text(what, style = MaterialTheme.typography.bodyMedium, color = Nomi.Muted, modifier = Modifier.weight(1f))
    }
}


/** Hold-to-record and the person's own Gemini key. */
@Composable
private fun GeminiBlock(holdToRecord: Boolean) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val state by graph.voiceNotes.state.collectAsState()
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    ToggleRow(
        title = "Hold Nomi to record a voice note",
        body = if (holdToRecord) {
            "Saved at once with its recording. Gemini writes down your words (English, Hindi or Hinglish), a short summary, and any time you said."
        } else {
            "Off: your words appear live as you talk, with the phone's own speech-to-text, and no recording is kept."
        },
        checked = holdToRecord,
        onChange = { on -> graph.settings.update { it.copy(holdToRecord = on) } },
    )
    if (state == io.github.harshaggarwal18.nomi.data.GeminiState.NO_KEY) {
        Text(
            "Gemini needs your own free key. Make one at aistudio.google.com (Get API key \u203A Create API key) and paste it here. Never share it with anyone.",
            style = MaterialTheme.typography.bodySmall,
        )
        LinkRow("Open aistudio.google.com", onClick = {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://aistudio.google.com/apikey"))) }
        })
        androidx.compose.material3.OutlinedTextField(
            value = key,
            onValueChange = { key = it; problem = null },
            label = { Text("Gemini API key") },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
            isError = problem != null,
            supportingText = problem?.let { p -> { Text(p) } },
            modifier = Modifier.fillMaxWidth(),
        )
        LinkRow(if (busy) "Checking with Google\u2026" else "Check and save key", enabled = !busy && key.isNotBlank(), onClick = {
            busy = true
            scope.launch {
                val said = graph.voiceNotes.setKey(key)
                busy = false
                if (said == null) {
                    key = ""
                    graph.summaries.retryAll()
                    android.widget.Toast.makeText(context, "Gemini key works. Voice notes and summaries are on.", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    problem = said
                }
            }
        })
    } else {
        Text(
            when (state) {
                io.github.harshaggarwal18.nomi.data.GeminiState.BAD_KEY -> "Google refused your Gemini key. Remove it and add a new one."
                io.github.harshaggarwal18.nomi.data.GeminiState.LIMIT -> "Gemini's free limit is used up for now. Waiting notes are sent later by themselves."
                io.github.harshaggarwal18.nomi.data.GeminiState.OFFLINE -> "Gemini key saved. Waiting for internet to send voice notes."
                else -> "Gemini key saved and working. It's kept encrypted on this phone."
            },
            style = MaterialTheme.typography.bodySmall,
        )
        LinkRow("Remove Gemini key", onClick = { graph.voiceNotes.removeKey() }, trailing = "Remove")
    }
    Text(
        "Voice notes and long thoughts are sent to Google's Gemini to be written down and summarized. On the free tier Google may use them to improve its products. Private thoughts are never sent. Your recording and every word are always kept.",
        style = MaterialTheme.typography.bodySmall,
        color = Nomi.Muted,
    )
}
