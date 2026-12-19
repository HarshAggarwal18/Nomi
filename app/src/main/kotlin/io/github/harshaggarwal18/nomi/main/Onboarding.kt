package io.github.harshaggarwal18.nomi.main

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.core.Moment
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.NomiMoment
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Segmented
import io.github.harshaggarwal18.nomi.ui.SoftIconButton

/** First run: say hello, pick a list style, then ask Android for what Nomi needs. */
@Composable
fun Onboarding(
    access: Access,
    onPickView: (ListView) -> Unit,
    onPickHand: (Hand) -> Unit,
    actions: AccessActions,
    onFinish: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }

    Column(
        Modifier
            .fillMaxSize()
            .background(Nomi.Sky)
            .systemBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) SoftIconButton(Icons.Back, "Back", onClick = { step-- }, background = Nomi.White)
            Spacer(Modifier.weight(1f))
            StepDots(current = step, total = 3)
            Spacer(Modifier.weight(1f))
            if (step > 0) Spacer(Modifier.size(44.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (step) {
                0 -> Welcome(onNext = { step = 1 }, onRestore = actions.restoreBackup, onRestoreGoogle = actions.linkGoogle)
                1 -> ChooseView(onPick = onPickView, onPickHand = onPickHand, onNext = { step = 2 })
                else -> Permissions(access, actions, onFinish)
            }
        }
    }
}

@Composable
private fun StepDots(current: Int, total: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        repeat(total) { i ->
            Box(
                Modifier
                    .size(width = if (i == current) 22.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(if (i == current) Nomi.Cocoa else Nomi.White)
            )
        }
    }
}

/** A white sheet that rises from the bottom, holding each step's words and button. */
@Composable
private fun Sheet(
    picture: Int,
    title: String,
    body: String,
    moment: Moment? = null,
    momentKey: Any = Unit,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (moment != null) {
            NomiMoment(moment, 148.dp, Modifier.padding(vertical = 12.dp), key = momentKey, rest = picture)
        } else {
            NomiPicture(picture, 148.dp, Modifier.padding(vertical = 12.dp))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Nomi.White)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            Text(body, style = MaterialTheme.typography.bodyLarge, color = Nomi.Muted)
            content()
        }
    }
}

@Composable
private fun Welcome(onNext: () -> Unit, onRestore: () -> Unit, onRestoreGoogle: () -> Unit) {
    val graph = LocalContext.current.graph
    val settings by graph.settings.state.collectAsState()
    Sheet(
        picture = NomiArt.portrait,
        // Waves hello, and again for each buddy you try.
        moment = Moment.WAVE,
        momentKey = settings.avatar,
        title = "Hi, I'm ${NomiArt.name}",
        body = "A little cloud that floats at the edge of your screen and eats your thoughts before they slip away.",
    ) {
        Text("Pick your buddy", style = MaterialTheme.typography.labelLarge)
        BuddyPicker(settings.avatar) { a -> graph.settings.update { if (it.avatar == a) it else it.copy(avatar = a, outfit = 0) } }
        Hint("Tap me", "see everything you've told me")
        Hint("Shake me", "jot a quick note")
        Hint("Hold me and talk", "let go and I'll write it down")
        Hint("Push me into the edge", "I'll peek with one eye")
        Spacer(Modifier.height(4.dp))
        ClayButton("Let's go", onClick = onNext)
        // Coming back after reinstalling, or on a new phone: bring everything back first.
        Text(
            "Restore from my Google account",
            style = MaterialTheme.typography.labelLarge,
            color = Nomi.Caramel,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onRestoreGoogle)
                .padding(vertical = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Text(
            "I have a Nomi backup file",
            style = MaterialTheme.typography.labelLarge,
            color = Nomi.Caramel,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onRestore)
                .padding(vertical = 14.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun Hint(gesture: String, what: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Nomi.Star).border(1.5.dp, Nomi.Cocoa, CircleShape))
        Text(
            buildString { append(gesture); append(": "); append(what) },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ChooseView(onPick: (ListView) -> Unit, onPickHand: (Hand) -> Unit, onNext: () -> Unit) {
    val settings by LocalContext.current.graph.settings.state.collectAsState()
    Sheet(
        picture = NomiArt.faceThinking,
        title = "Make me yours",
        body = "Which hand holds your phone? I'll sit on that side, low, where your thumb can reach.",
    ) {
        Segmented(
            options = listOf(Hand.LEFT, Hand.RIGHT),
            selected = settings.hand,
            label = { if (it == Hand.LEFT) "Left hand" else "Right hand" },
            onSelect = onPickHand,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "And your list? Switch any time: pinch it, or use the switch at its bottom.",
            style = MaterialTheme.typography.bodyLarge,
            color = Nomi.Muted,
        )
        ViewChoice(
            title = "Simple",
            body = "Just your words, in full. Tick and go.",
            selected = settings.listView == ListView.SIMPLE,
            onClick = { onPick(ListView.SIMPLE) },
        )
        ViewChoice(
            title = "Detailed",
            body = "Grouped by Overdue, Today and Later, with reminders and flavours.",
            selected = settings.listView == ListView.DETAILED,
            onClick = { onPick(ListView.DETAILED) },
        )
        Spacer(Modifier.height(4.dp))
        ClayButton("Next", onClick = onNext)
    }
}

@Composable
private fun ViewChoice(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Nomi.TodayBg else Nomi.Mist)
            .border(if (selected) 2.5.dp else 0.dp, if (selected) Nomi.Cocoa else Nomi.Mist, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Nomi.Muted)
        }
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (selected) Nomi.Cocoa else Nomi.White)
                .border(2.dp, Nomi.Cocoa, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Check, contentDescription = null, tint = Nomi.Star, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Permissions(access: Access, actions: AccessActions, onFinish: () -> Unit) {
    Sheet(
        picture = if (access.overlay) NomiArt.faceExcited else NomiArt.faceSurprised,
        title = "A few things Android asks",
        body = "Only the first one is needed. You can change all of them later.",
    ) {
        AccessRow(
            title = "Float over other apps",
            why = "So I can sit at the edge of your screen.",
            granted = access.overlay,
            needed = true,
            onClick = actions.overlay,
        )
        AccessRow(
            title = "Notifications",
            why = "So reminders can reach you.",
            granted = access.notifications,
            onClick = actions.notifications,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AccessRow(
                title = "Alarms & reminders",
                why = "So reminders ring on time, not a few minutes late.",
                granted = access.exactAlarms,
                onClick = actions.exactAlarms,
            )
        }
        AccessRow(
            title = "Battery: unrestricted",
            why = "Some phones stop floating apps to save battery. Nomi only wakes for reminders, so it stays light.",
            granted = access.batteryFree,
            onClick = actions.battery,
            extra = "Steps for my phone" to actions.brandHelp,
        )
        AccessRow(
            title = "Microphone",
            why = "So you can hold me and talk. Optional: I'll ask the first time anyway.",
            granted = access.mic,
            onClick = actions.mic,
        )
        Spacer(Modifier.height(4.dp))
        ClayButton("Start floating", onClick = onFinish, enabled = access.overlay)
        if (!access.overlay) {
            Text(
                "Allow \u201cFloat over other apps\u201d to start.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Skip for now",
                style = MaterialTheme.typography.labelLarge,
                color = Nomi.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onFinish)
                    .padding(12.dp),
            )
        }
    }
}

/** One thing Android must allow, with a plain reason and a button to the right settings page. */
@Composable
fun AccessRow(
    title: String,
    why: String,
    granted: Boolean,
    onClick: () -> Unit,
    needed: Boolean = false,
    extra: Pair<String, () -> Unit>? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (granted) Nomi.Mist else if (needed) Nomi.TodayBg else Nomi.Dough)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (granted) {
                Text("Allowed", style = MaterialTheme.typography.labelSmall, color = Nomi.Success)
            } else if (needed) {
                Text("Needed", style = MaterialTheme.typography.labelSmall, color = Nomi.Caramel)
            }
        }
        Text(why, style = MaterialTheme.typography.bodySmall)
        if (!granted || extra != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!granted) SmallAction("Allow", primary = true, onClick = onClick)
                extra?.let { (label, go) -> SmallAction(label, primary = false, onClick = go) }
            }
        }
    }
}

@Composable
fun SmallAction(text: String, primary: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (primary) Nomi.Cocoa else Nomi.White)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (primary) Nomi.NightInk else Nomi.Cocoa,
        )
    }
}
