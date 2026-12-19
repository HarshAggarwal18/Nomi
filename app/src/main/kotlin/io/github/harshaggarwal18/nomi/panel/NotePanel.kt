package io.github.harshaggarwal18.nomi.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.Pill
import io.github.harshaggarwal18.nomi.ui.SoftIconButton
import kotlin.math.roundToInt

/**
 * Shake Nomi: a small "thinking note" sits just above the keyboard, with Nomi thinking on its
 * corner. The app underneath stays mostly visible. Send saves and closes; the expand button
 * opens the full list with the words kept. Also opens for text shared from another app.
 */
@Composable
fun NoteRoot(
    env: PanelEnv,
    from: String?,
    hidden: () -> Float,
    voice: Voice,
    onStartVoice: () -> Unit,
    onClose: () -> Unit,
    onExpand: () -> Unit,
    onSaved: () -> Unit,
) {
    var expandRequest by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val bottom = with(density) { WindowInsets.ime.union(WindowInsets.navigationBars).getBottom(this).toDp() }
        val h = hidden()

        // Tap outside to close; the words stay as a draft.
        Box(
            Modifier
                .fillMaxSize()
                .background(Nomi.Scrim.copy(alpha = Nomi.Scrim.alpha * 0.6f * (1f - h)))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close", onClick = onClose)
        )

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = bottom + 10.dp)
                .offset { IntOffset(0, (h * 360.dp.toPx()).roundToInt()) }
                .alpha(1f - h)
        ) {
            Column(
                Modifier
                    .padding(top = 34.dp)
                    .fillMaxWidth()
                    .shadow(18.dp, RoundedCornerShape(26.dp))
                    .clip(RoundedCornerShape(26.dp))
                    .background(Nomi.White)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* keep taps inside */ }
                    .padding(top = 10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 78.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("New thought", style = MaterialTheme.typography.labelLarge, color = Nomi.Muted, modifier = Modifier.semantics { heading() })
                    // The source app's name gets whatever room is left, on one line.
                    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        if (from != null) Pill("From " + from, Nomi.Mist, Nomi.CocoaBody)
                    }
                    SoftIconButton(Icons.Expand, "Open my list, keeping these words", onClick = { expandRequest++ })
                }
                Composer(
                    env = env,
                    editId = null,
                    autoFocus = true,
                    voice = voice,
                    onStartVoice = onStartVoice,
                    onSaved = { _, _ -> onSaved() },
                    onCancelEdit = {},
                    divider = false,
                    expandRequest = expandRequest,
                    onExpand = onExpand,
                )
            }
            // Nomi thinking on the card's corner, with two little puffs leading to it.
            Box(Modifier.align(Alignment.TopEnd).offset(x = (-70).dp, y = 30.dp).size(9.dp).clip(CircleShape).background(Nomi.White))
            Box(Modifier.align(Alignment.TopEnd).offset(x = (-62).dp, y = 16.dp).size(13.dp).clip(CircleShape).background(Nomi.White))
            NomiPicture(NomiArt.faceThinking, 76.dp, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-18).dp))
        }
    }
}

/** Keeps the "From" chip to one line. */
@Suppress("unused")
private val oneLine = TextOverflow.Ellipsis
