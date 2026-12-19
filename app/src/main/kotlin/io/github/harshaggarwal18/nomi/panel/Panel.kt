package io.github.harshaggarwal18.nomi.panel

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.Nomi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** Shared bits every panel screen needs. */
class PanelEnv(
    val now: LocalDateTime,
    val use24h: Boolean,
    val thoughts: List<Thought>,
)

@Composable
fun PanelRoot(screen: PanelScreen, onNavigate: (PanelScreen) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val scope = rememberCoroutineScope()
    val thoughts by graph.repo.live.collectAsState(initial = null)
    val settings by graph.settings.state.collectAsState()

    // "Now" moves on once a minute while the panel is open, so "overdue" stays true.
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = LocalDateTime.now()
        }
    }

    // A deleted thought can be brought back for a few seconds.
    var undoDelete by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(undoDelete) {
        if (undoDelete != null) {
            delay(4_000)
            undoDelete = null
        }
    }

    val back: () -> Unit = {
        when (screen) {
            is PanelScreen.List -> onClose()
            is PanelScreen.Capture -> if (screen.editId != null) onNavigate(PanelScreen.Item(screen.editId)) else onClose()
            is PanelScreen.Item -> onNavigate(PanelScreen.List)
        }
    }
    BackHandler(onBack = back)

    Box(Modifier.fillMaxSize()) {
        // Tap outside to close. Anything typed stays as a draft.
        Box(
            Modifier
                .fillMaxSize()
                .background(Nomi.Scrim)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close", onClick = onClose)
        )

        val env = PanelEnv(now = now, use24h = DateFormat.is24HourFormat(context), thoughts = thoughts.orEmpty())
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 8.dp, end = 8.dp, top = 84.dp, bottom = 12.dp)
        ) {
            when (screen) {
                is PanelScreen.List -> if (thoughts != null) ListPanel(
                    env = env,
                    view = settings.listView,
                    onView = { v -> graph.settings.update { it.copy(listView = v) } },
                    onAdd = { onNavigate(PanelScreen.Capture(detailed = settings.listView == ListView.DETAILED)) },
                    onOpen = { onNavigate(PanelScreen.Item(it)) },
                    onToggle = { id, done -> scope.launch { graph.repo.setDone(id, done) } },
                    onSettings = {
                        context.startActivity(io.github.harshaggarwal18.nomi.main.MainActivity.settingsIntent(context))
                        onClose()
                    },
                )
                is PanelScreen.Capture -> CapturePanel(
                    env = env,
                    detailed = screen.detailed,
                    editId = screen.editId,
                    onExpand = { onNavigate(screen.copy(detailed = true)) },
                    onDone = { savedEditId ->
                        if (savedEditId != null) onNavigate(PanelScreen.Item(savedEditId)) else onClose()
                    },
                )
                is PanelScreen.Item -> ItemPanel(
                    env = env,
                    id = screen.id,
                    onBack = { onNavigate(PanelScreen.List) },
                    onEdit = { onNavigate(PanelScreen.Capture(detailed = true, editId = screen.id)) },
                    onDeleted = {
                        undoDelete = screen.id
                        onNavigate(PanelScreen.List)
                    },
                )
            }

            AnimatedVisibility(
                visible = undoDelete != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp),
            ) {
                Row(
                    Modifier
                        .background(Nomi.Night, RoundedCornerShape(18.dp))
                        .padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Moved to Recently deleted", color = Nomi.NightInk)
                    Text(
                        "Undo",
                        color = Nomi.Star,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable {
                                val id = undoDelete
                                undoDelete = null
                                if (id != null) scope.launch { graph.repo.restore(id) }
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

/**
 * Two fingers spread: Detailed. Two fingers pinch: Simple. One finger still scrolls,
 * because single-finger events are left alone.
 */
fun Modifier.pinchToSwitch(onSpread: () -> Unit, onPinch: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        var fired = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } >= 2) {
                zoom *= event.calculateZoom()
                if (!fired && zoom > 1.25f) {
                    fired = true
                    onSpread()
                } else if (!fired && zoom < 0.8f) {
                    fired = true
                    onPinch()
                }
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

/** The white card everything sits in, with room under the status bar for Nomi. */
@Composable
fun PanelCard(modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = Nomi.White, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(color, RoundedCornerShape(30.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { /* keep taps inside */ }
    ) { content() }
}
