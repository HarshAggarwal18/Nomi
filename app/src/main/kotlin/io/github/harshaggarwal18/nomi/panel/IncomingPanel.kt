package io.github.harshaggarwal18.nomi.panel

import io.github.harshaggarwal18.nomi.ui.Sfx
import io.github.harshaggarwal18.nomi.ui.Sounds
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.ShareCodec
import io.github.harshaggarwal18.nomi.core.TimeLabel
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import kotlinx.coroutines.launch

/**
 * A friend's link: their thoughts, each ticked, to keep or untick. Nothing is added until
 * "Add". What is added is a copy: nothing syncs back to them.
 */
@Composable
fun IncomingPanel(env: PanelEnv, payload: String, dragHandle: Modifier, onSeeList: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val thoughts = remember(payload) { ShareCodec.decode(payload, env.now) }
    var keep by remember(payload) { mutableStateOf(thoughts.orEmpty().indices.toSet()) }
    var keepTimes by remember { mutableStateOf(true) }
    var added by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxWidth()) {
        SheetTop(dragHandle, grabBar = false) {
            Spacer(Modifier.height(58.dp))
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val done = added
            when {
                thoughts.isNullOrEmpty() -> {
                    Title("This link didn't open")
                    Text(
                        "It may have been cut off when it was copied. Ask your friend to send it again.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    ClayButton("Close", onClick = onClose)
                }
                done != null -> {
                    Title("Nom! Added $done")
                    Text("They're in your list now, as your own copies.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    ClayButton("See my list", onClick = onSeeList)
                }
                else -> {
                    val n = thoughts.size
                    Title(if (n == 1) "A thought for you" else "$n thoughts for you")
                    Text("From a shared link. Untick what you don't want.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        thoughts.forEachIndexed { i, t ->
                            val on = i in keep
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (on) Nomi.Mist else Nomi.White)
                                    .border(1.5.dp, if (on) Nomi.Segment else Nomi.Mist, RoundedCornerShape(16.dp))
                                    .clickable(role = Role.Checkbox) { keep = if (on) keep - i else keep + i }
                                    .semantics {
                                        contentDescription = t.text
                                        stateDescription = if (on) "Will be added" else "Left out"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (on) Nomi.Star else Nomi.White)
                                        .border(2.dp, if (on) Nomi.Cocoa else Nomi.Muted, RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (on) Icon(Icons.Check, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(15.dp))
                                }
                                NomiPicture(NomiArt.icon(t.flavour, t.kind), 34.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(t.text, style = MaterialTheme.typography.bodyMedium)
                                    val at = t.remindAt
                                    if (at != null && keepTimes && t.kind == Kind.TASK) {
                                        Text(TimeLabel.reminder(at, env.now, env.use24h), style = MaterialTheme.typography.labelSmall, color = Nomi.LaterInk)
                                    }
                                }
                            }
                        }
                    }
                    if (thoughts.any { it.remindAt != null }) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable(role = Role.Switch) { keepTimes = !keepTimes },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Keep their reminder times", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Switch(
                                checked = keepTimes,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(checkedTrackColor = Nomi.Success, uncheckedThumbColor = Nomi.Muted, uncheckedTrackColor = Nomi.White, uncheckedBorderColor = Nomi.Muted),
                            )
                        }
                    }
                    Pill("These are copies. Nothing syncs back.", Nomi.TodayBg, Nomi.TodayInk)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Not now",
                            style = MaterialTheme.typography.labelLarge,
                            color = Nomi.Caramel,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button, onClick = onClose)
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                        )
                        val count = keep.size
                        ClayButton(
                            if (count == 0) "Pick at least one" else "Add $count to my list",
                            enabled = count > 0,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val chosen = thoughts.filterIndexed { i, _ -> i in keep }
                                scope.launch {
                                    context.graph.repo.addShared(chosen, keepTimes)
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    Sounds.play(Sfx.NOM)
                                    added = chosen.size
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
}

@Suppress("unused")
private val spacer = Modifier.width(0.dp)
