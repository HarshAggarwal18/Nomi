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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.asImageBitmap
import io.github.harshaggarwal18.nomi.core.OutfitFit
import io.github.harshaggarwal18.nomi.data.CustomOutfits
import io.github.harshaggarwal18.nomi.ui.OutfitGroup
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
import io.github.harshaggarwal18.nomi.ui.OutfitGif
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
                OutfitPicker(
                    avatar = settings.avatar,
                    selected = settings.outfit,
                    bubbleSize = settings.bubbleSize.dp.dp,
                    themeOn = settings.themeFromPicture,
                    onTheme = { on -> graph.settings.update { it.copy(themeFromPicture = on) } },
                ) { n -> graph.settings.update { it.copy(outfit = n) } }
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
            Gesture("Outfit \u203A scroll the row", "Whatever stops in the middle is put on")
            Gesture("Outfit \u203A Others \u203A Add yours", "${NomiArt.name} wears your own picture; set its size")
            Gesture("Outfit \u203A Others \u203A Add GIF", "It plays once when you tap ${NomiArt.name} or put it on")
            Gesture("Wearing yours \u203A Colour from this picture", "The whole app in its colours, softly")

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
 * The wardrobe: the buddy big in what it wears, two tabs (Classic, and Others with your own
 * pictures and an Add tile), and a row to scroll through. The row snaps: the outfit that comes
 * to rest in the middle is put on, so scrolling is trying things on. A tap does the same.
 */
@Composable
private fun OutfitPicker(
    avatar: Avatar,
    selected: Int,
    bubbleSize: androidx.compose.ui.unit.Dp,
    themeOn: Boolean,
    onTheme: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val graph = LocalContext.current.graph
    val set = NomiArt.set(avatar)
    val allMine by graph.outfits.all.collectAsState()
    val mine = remember(allMine, avatar) { allMine.filter { it.avatar == avatar } }
    val wornBuiltIn = set.outfits.firstOrNull { it.id == selected }
    val wornMine = mine.firstOrNull { it.id == selected }
    val wornTab = if (wornBuiltIn?.group == OutfitGroup.CLASSICS || selected == 0) OutfitGroup.CLASSICS else OutfitGroup.OTHERS
    var tab by remember(avatar) { mutableStateOf(wornTab) }
    // The picture being fitted, and whether it was just added (Cancel then removes it).
    var fitting by remember { mutableStateOf<Pair<CustomOutfits.Item, Boolean>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var addingGif by remember { mutableStateOf(false) }
    // A new key plays the GIF in the big picture again (tapping it).
    var replay by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latestSelected by androidx.compose.runtime.rememberUpdatedState(selected)
    fun pick(n: Int) {
        if (n == latestSelected) return
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onSelect(n)
    }
    val pickPicture = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        adding = true
        problem = null
        val wantedGif = addingGif
        scope.launch {
            val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { graph.outfits.add(uri, avatar) } }
            adding = false
            added.onSuccess {
                tab = OutfitGroup.OTHERS
                fitting = it to true
                if (wantedGif && !it.animated) problem = "That picture doesn't move, so it was added as a still one."
            }.onFailure { problem = (it as? CustomOutfits.Problem)?.message ?: "Couldn't add that picture. Try a PNG or GIF." }
        }
    }
    fun addPicture(gif: Boolean) {
        if (allMine.size >= CustomOutfits.MAX_ITEMS) {
            problem = "You have ${CustomOutfits.MAX_ITEMS} of your own already. Delete one to add another."
        } else {
            addingGif = gif
            pickPicture.launch(if (gif) arrayOf("image/gif", "image/webp") else arrayOf("image/*"))
        }
    }

    // What each tab holds, in order. Classic starts with no outfit; Others with Add, then yours.
    val classics = remember(avatar) {
        listOf(Choice.Plain(0, "No outfit", set.happy)) +
            set.outfits.filter { it.group == OutfitGroup.CLASSICS }.map { Choice.Plain(it.id, it.name, it.picture) }
    }
    val others = remember(avatar, mine) {
        listOf(Choice.Add, Choice.AddGif) + mine.map { Choice.Yours(it) } +
            set.outfits.filter { it.group != OutfitGroup.CLASSICS }.map { Choice.Plain(it.id, it.name, it.picture) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Outfit", style = MaterialTheme.typography.labelLarge)
        // The buddy, big, in what it wears now.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nomi.Sky).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            androidx.compose.animation.Crossfade(targetState = selected, label = "outfit") { n ->
                val m = mine.firstOrNull { it.id == n }
                when {
                    // A GIF plays once when you put it on, and again when you tap it.
                    m != null && m.animated -> OutfitGif(
                        m.id, 96.dp,
                        Modifier.clickable(role = Role.Button, onClickLabel = "Play") { replay++ },
                        key = replay,
                    ) {
                        Box(Modifier.clickable(role = Role.Button, onClickLabel = "Play") { replay++ }) { CustomPicture(m, 96.dp) }
                    }
                    m != null -> CustomPicture(m, 96.dp)
                    else -> NomiPicture(set.outfits.firstOrNull { it.id == n }?.picture ?: set.happy, 96.dp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(wornBuiltIn?.name ?: wornMine?.name ?: "No outfit", style = MaterialTheme.typography.titleMedium, color = Nomi.Cocoa)
                Text(
                    when {
                        wornMine != null && wornMine.animated -> "Your own GIF · tap it to play"
                        wornMine != null -> "Your own picture"
                        wornBuiltIn != null -> wornBuiltIn.group.title
                        else -> "Scroll to try one on"
                    },
                    style = MaterialTheme.typography.bodySmall, color = Nomi.Muted,
                )
                // Wraps onto a second line rather than hiding a button off the edge.
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (wornMine != null) WardrobeChip("Adjust size") { fitting = wornMine to false }
                    WardrobeChip("Surprise me") {
                        val choices = (set.outfits.map { it.id } + mine.map { it.id }).filter { it != selected }
                        if (choices.isNotEmpty()) {
                            val n = choices.random()
                            tab = if (set.outfits.firstOrNull { it.id == n }?.group == OutfitGroup.CLASSICS) OutfitGroup.CLASSICS else OutfitGroup.OTHERS
                            pick(n)
                        }
                    }
                    if (selected != 0) WardrobeChip("Take off") { pick(0) }
                }
            }
        }
        // Your own picture can colour the whole app.
        if (wornMine != null) ThemeFromPicture(wornMine, themeOn, onTheme)
        // Two tabs.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nomi.Mist).padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(OutfitGroup.CLASSICS to set.outfits.count { it.group == OutfitGroup.CLASSICS }, OutfitGroup.OTHERS to others.count { it is Choice.Plain || it is Choice.Yours })
                .forEach { (g, count) ->
                    val on = g == tab
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) Nomi.White else androidx.compose.ui.graphics.Color.Transparent)
                            .selectable(selected = on, role = Role.Tab) { tab = g }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(g.title, style = MaterialTheme.typography.labelLarge, color = if (on) Nomi.Cocoa else Nomi.Muted, maxLines = 1)
                        Text("$count", style = MaterialTheme.typography.labelMedium, color = Nomi.Faded)
                    }
                }
        }
        androidx.compose.animation.AnimatedContent(targetState = tab, label = "tab") { t ->
            OutfitCarousel(
                choices = if (t == OutfitGroup.CLASSICS) classics else others,
                selected = selected,
                adding = adding,
                onWear = { pick(it) },
                onAdd = { addPicture(gif = it) },
                onFit = { fitting = it to false },
            )
        }
        Text(
            if (tab == OutfitGroup.CLASSICS) "Scroll: whatever stops in the middle is put on. Or tap one."
            else if (mine.isEmpty()) "Add yours: any picture, and ${if (avatar == Avatar.PONI) "Poni" else "Nomi"} floats as it. A PNG with a see-through background looks best. Add GIF: it plays when you tap ${if (avatar == Avatar.PONI) "Poni" else "Nomi"}."
            else "Scroll or tap to wear. Hold one of yours to change its size or name, or delete it.",
            style = MaterialTheme.typography.bodySmall, color = Nomi.Muted,
        )
        problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Nomi.Overdue) }
    }

    fitting?.let { (item, isNew) ->
        OutfitFitter(
            start = item,
            isNew = isNew,
            bubbleSize = bubbleSize,
            onSave = { fitted ->
                fitting = null
                scope.launch {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.outfits.update(fitted) }
                    pick(fitted.id)
                }
            },
            onCancel = {
                fitting = null
                if (isNew) scope.launch(kotlinx.coroutines.Dispatchers.IO) { graph.outfits.delete(item.id) }
            },
            onDelete = {
                fitting = null
                if (selected == item.id) onSelect(0)
                scope.launch(kotlinx.coroutines.Dispatchers.IO) { graph.outfits.delete(item.id) }
            },
        )
    }
}

/**
 * "Colour Nomi from this picture": a switch, and the colours the app would take, so you can
 * see them before switching on. A picture that's mostly grey can't theme, and says so.
 */
@Composable
private fun ThemeFromPicture(item: CustomOutfits.Item, on: Boolean, onChange: (Boolean) -> Unit) {
    val graph = LocalContext.current.graph
    val theme by androidx.compose.runtime.produceState<io.github.harshaggarwal18.nomi.core.PictureTheme.Colors?>(null, item.id) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { graph.outfits.theme(item.id) }.getOrNull() }
    }
    val colors = theme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nomi.Mist).padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        ToggleRow(
            title = "Colour ${NomiArt.name} from this picture",
            checked = on && colors != null,
            enabled = colors != null,
            onChange = onChange,
            body = when {
                colors == null -> "This picture is mostly black, white or grey, so ${NomiArt.name} keeps its own colours."
                on -> "The whole app wears your picture's colours. Switch off for ${NomiArt.name}'s own."
                else -> "The whole app takes these colours, softly."
            },
        )
        if (colors != null) {
            Row(
                Modifier.padding(bottom = 10.dp).semantics { contentDescription = "The colours it would use" },
                horizontalArrangement = Arrangement.spacedBy((-6).dp),
            ) {
                listOf(colors.sky, colors.star, colors.caramel, colors.laterBg, colors.laterInk).forEach { c ->
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(androidx.compose.ui.graphics.Color(c))
                            .border(2.dp, Nomi.White, androidx.compose.foundation.shape.CircleShape),
                    )
                }
            }
        }
    }
}

/** One spot in the wardrobe row. */
private sealed interface Choice {
    val key: Any
    data class Plain(val id: Int, val name: String, @androidx.annotation.DrawableRes val picture: Int) : Choice {
        override val key get() = id
    }
    data class Yours(val item: CustomOutfits.Item) : Choice {
        override val key get() = item.id
    }
    data object Add : Choice {
        override val key get() = "add"
    }
    data object AddGif : Choice {
        override val key get() = "add-gif"
    }
}

private val TILE_WIDTH = 88.dp

/**
 * The row of outfits. It snaps so one tile rests in the middle; tiles grow as they near it and
 * shrink away from it, with a soft tick as each one passes. When your scroll comes to rest,
 * the middle outfit is put on. Tapping a tile puts it on and slides it to the middle.
 */
@Composable
private fun OutfitCarousel(
    choices: List<Choice>,
    selected: Int,
    adding: Boolean,
    onWear: (Int) -> Unit,
    onAdd: (gif: Boolean) -> Unit,
    onFit: (CustomOutfits.Item) -> Unit,
) {
    val start = choices.indexOfFirst { (it as? Choice.Plain)?.id == selected || (it as? Choice.Yours)?.item?.id == selected }
        .takeIf { it >= 0 } ?: choices.indexOfFirst { it is Choice.Plain || it is Choice.Yours }.coerceAtLeast(0)
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = start)
    val scope = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latestChoices by androidx.compose.runtime.rememberUpdatedState(choices)
    val latestWear by androidx.compose.runtime.rememberUpdatedState(onWear)

    fun middle(): Int? {
        val info = state.layoutInfo
        val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
        return info.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset + it.size / 2f - centre) }?.index
    }
    // Put on from elsewhere (Surprise me, Take off): slide it to the middle.
    androidx.compose.runtime.LaunchedEffect(selected) {
        val i = latestChoices.indexOfFirst { (it as? Choice.Plain)?.id == selected || (it as? Choice.Yours)?.item?.id == selected }
        if (i >= 0 && !state.isScrollInProgress && middle() != i) state.animateScrollToItem(i)
    }

    // A soft tick each time a new tile reaches the middle while scrolling.
    androidx.compose.runtime.LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { if (state.isScrollInProgress) middle() else null }
            .collect { if (it != null) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentFrequentTick) }
    }
    // When a scroll comes to rest, put on what's in the middle.
    androidx.compose.runtime.LaunchedEffect(state) {
        var wasScrolling = false
        androidx.compose.runtime.snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (wasScrolling && !scrolling) {
                when (val c = middle()?.let { latestChoices.getOrNull(it) }) {
                    is Choice.Plain -> latestWear(c.id)
                    is Choice.Yours -> latestWear(c.item.id)
                    else -> Unit // resting on Add or Add GIF does nothing
                }
            }
            wasScrolling = scrolling
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = ((maxWidth - TILE_WIDTH) / 2).coerceAtLeast(0.dp)
        androidx.compose.foundation.lazy.LazyRow(
            state = state,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = side),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().selectableGroup().testTag("outfit-row"),
        ) {
            items(choices.size, key = { choices[it].key }) { i ->
                val choice = choices[i]
                val near = Modifier.width(TILE_WIDTH).graphicsLayer {
                    val info = state.layoutInfo
                    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    val item = info.visibleItemsInfo.firstOrNull { it.index == i }
                    val distance = item?.let { kotlin.math.abs(it.offset + it.size / 2f - centre) } ?: Float.MAX_VALUE
                    val t = (1f - distance / (size.width * 2.6f)).coerceIn(0f, 1f)
                    val s = 0.8f + 0.2f * t
                    scaleX = s
                    scaleY = s
                    alpha = 0.55f + 0.45f * t
                }
                fun slideHere() = scope.launch { state.animateScrollToItem(i) }
                when (choice) {
                    Choice.Add -> AddTile(adding, gif = false, near) { onAdd(false) }
                    Choice.AddGif -> AddTile(adding, gif = true, near) { onAdd(true) }
                    is Choice.Plain -> OutfitTile(choice.name, on = choice.id == selected, modifier = near, onClick = {
                        onWear(choice.id)
                        slideHere()
                    }) { NomiPicture(choice.picture, 64.dp) }
                    is Choice.Yours -> OutfitTile(
                        choice.item.name, on = choice.item.id == selected, modifier = near,
                        onLongClick = { onFit(choice.item) },
                        onClick = {
                            onWear(choice.item.id)
                            slideHere()
                        },
                    ) {
                        CustomPicture(choice.item, 64.dp)
                        if (choice.item.animated) GifBadge(Modifier.align(Alignment.BottomEnd))
                    }
                }
            }
        }
    }
}

/** One of your own outfits, drawn as the floating buddy shows it. */
@Composable
private fun CustomPicture(item: CustomOutfits.Item, size: androidx.compose.ui.unit.Dp) {
    val graph = LocalContext.current.graph
    val image by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, item) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            graph.outfits.rendered(item, if (size > 64.dp) CustomOutfits.RENDER_PX else TILE_PX)?.let {
                it.asImageBitmap()
            }
        }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        image?.let { androidx.compose.foundation.Image(it, contentDescription = null, modifier = Modifier.size(size)) }
    }
}

private const val TILE_PX = 192

/** A small "GIF" tag on the tiles of moving pictures. */
@Composable
private fun GifBadge(modifier: Modifier) {
    Text(
        "GIF",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Black,
        color = Nomi.White,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(Nomi.Caramel).padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

@Composable
private fun AddTile(busy: Boolean, gif: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Nomi.White)
            .border(1.5.dp, Nomi.Caramel, RoundedCornerShape(16.dp))
            .clickable(enabled = !busy, role = Role.Button, onClickLabel = if (gif) "Add a GIF of your own" else "Add a picture of your own", onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            if (busy) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp), color = Nomi.Caramel, strokeWidth = 3.dp)
            } else if (gif) {
                Text("GIF", style = MaterialTheme.typography.titleLarge, color = Nomi.Caramel, fontWeight = FontWeight.Black)
            } else {
                Text("+", style = MaterialTheme.typography.headlineMedium, color = Nomi.Caramel, fontWeight = FontWeight.Black)
            }
        }
        Text(
            if (busy) "Adding…" else if (gif) "Add GIF" else "Add yours", style = MaterialTheme.typography.labelSmall, color = Nomi.CocoaBody,
            maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, minLines = 2,
        )
    }
}

/**
 * Fitting your own picture: a big square to pinch and drag it in, the bubble at its real size,
 * a size slider with +/- steps, a name, and Delete for ones already added.
 */
@Composable
private fun OutfitFitter(
    start: CustomOutfits.Item,
    isNew: Boolean,
    bubbleSize: androidx.compose.ui.unit.Dp,
    onSave: (CustomOutfits.Item) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val graph = LocalContext.current.graph
    val source by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, start.id) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            graph.outfits.picture(start.id)?.asImageBitmap()
        }
    }
    var scale by remember(start.id) { mutableStateOf(start.scale) }
    var dx by remember(start.id) { mutableStateOf(start.dx) }
    var dy by remember(start.id) { mutableStateOf(start.dy) }
    var name by remember(start.id) { mutableStateOf(start.name) }
    var sureDelete by remember(start.id) { mutableStateOf(false) }
    val percent = (scale * 100).let { kotlin.math.round(it).toInt() }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onCancel,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Nomi.White)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                if (isNew) "Fit your picture" else "Adjust ${start.name}",
                style = MaterialTheme.typography.titleLarge, color = Nomi.Cocoa,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                if (start.animated) "Pinch or use the slider to size it. Drag it to move. It plays here so you can see every frame."
                else "Pinch or use the slider to size it. Drag it to move.",
                style = MaterialTheme.typography.bodySmall, color = Nomi.Muted)
            // The bubble's square, big: what's outside it is cut off on screen.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            ) {
                Box(
                    Modifier
                        .size(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Nomi.Sky)
                        .border(1.dp, Nomi.Line, RoundedCornerShape(16.dp))
                        .pointerInput(start.id) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = OutfitFit.scale(scale * zoom)
                                dx = OutfitFit.shift(dx + pan.x / size.width)
                                dy = OutfitFit.shift(dy + pan.y / size.height)
                            }
                        }
                        .semantics { contentDescription = "Your picture at $percent percent. Drag to move, pinch to resize." },
                ) {
                    // A GIF keeps playing here, so you can see where every frame lands.
                    if (start.animated) {
                        OutfitGif(start.id, 200.dp, loop = true, scale = scale, dx = dx, dy = dy) {
                            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { source?.let { drawPlaced(it, scale, dx, dy) } }
                        }
                    } else {
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { source?.let { drawPlaced(it, scale, dx, dy) } }
                    }
                }
                // The floating buddy at the size it really is on your screen.
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(bubbleSize)) {
                        if (start.animated) {
                            OutfitGif(start.id, bubbleSize, loop = true, scale = scale, dx = dx, dy = dy) {
                                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { source?.let { drawPlaced(it, scale, dx, dy) } }
                            }
                        } else {
                            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { source?.let { drawPlaced(it, scale, dx, dy) } }
                        }
                    }
                    Text("Real size", style = MaterialTheme.typography.labelSmall, color = Nomi.Faded)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Size", style = MaterialTheme.typography.labelLarge, color = Nomi.Cocoa)
                Text("$percent%", style = MaterialTheme.typography.labelLarge, color = Nomi.Muted, modifier = Modifier.weight(1f))
                WardrobeChip("− Smaller") { scale = OutfitFit.scale(scale - 0.05f) }
                WardrobeChip("+ Bigger") { scale = OutfitFit.scale(scale + 0.05f) }
            }
            androidx.compose.material3.Slider(
                value = scale,
                onValueChange = { scale = OutfitFit.scale(it) },
                valueRange = OutfitFit.MIN_SCALE..OutfitFit.MAX_SCALE,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = Nomi.Caramel, activeTrackColor = Nomi.Caramel, inactiveTrackColor = Nomi.Line,
                ),
                modifier = Modifier.semantics { contentDescription = "Size" },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WardrobeChip("Centre it") { dx = 0f; dy = 0f }
                WardrobeChip("Reset") { scale = 1f; dx = 0f; dy = 0f }
            }
            androidx.compose.material3.OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isNew) {
                    TextButton(onClick = { if (sureDelete) onDelete() else sureDelete = true }) {
                        Text(if (sureDelete) "Tap again to delete" else "Delete", color = Nomi.Overdue)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onCancel) { Text("Cancel", color = Nomi.Cocoa) }
                ClayButton(if (isNew) "Wear it" else "Save", onClick = { onSave(start.copy(name = name, scale = scale, dx = dx, dy = dy)) })
            }
        }
    }
}

/** Draws [image] where [OutfitFit] places it in this square. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlaced(
    image: androidx.compose.ui.graphics.ImageBitmap,
    scale: Float,
    dx: Float,
    dy: Float,
) {
    val b = OutfitFit.place(image.width, image.height, size.minDimension, scale, dx, dy)
    drawImage(
        image,
        dstOffset = androidx.compose.ui.unit.IntOffset(kotlin.math.round(b.left).toInt(), kotlin.math.round(b.top).toInt()),
        dstSize = androidx.compose.ui.unit.IntSize(kotlin.math.round(b.width).toInt().coerceAtLeast(1), kotlin.math.round(b.height).toInt().coerceAtLeast(1)),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
    )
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OutfitTile(
    name: String,
    on: Boolean,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    picture: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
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
            .combinedClickable(
                role = Role.RadioButton,
                onLongClickLabel = if (onLongClick != null) "Change size, name or delete" else null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics {
                contentDescription = name
                selected = on
            }
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) { picture() }
        Text(
            name, style = MaterialTheme.typography.labelSmall, color = Nomi.CocoaBody,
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
