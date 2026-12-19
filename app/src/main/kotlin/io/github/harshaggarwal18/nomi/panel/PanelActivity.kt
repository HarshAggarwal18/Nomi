package io.github.harshaggarwal18.nomi.panel

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.NomiTheme
import kotlinx.coroutines.launch

/** What the panel is showing. */
sealed interface PanelScreen {
    data object List : PanelScreen
    data class Capture(val detailed: Boolean, val editId: Long? = null) : PanelScreen
    data class Item(val id: Long) : PanelScreen
}

/**
 * The list and quick add, in a see-through window over whatever app was open.
 * Tap outside, press back, tap Nomi or go home and it closes. Typed text is kept as a draft.
 */
class PanelActivity : ComponentActivity() {

    private var screen by mutableStateOf<PanelScreen>(PanelScreen.List)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        screen = screenFrom(intent)
        graph.events.setPanelOpen(true)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                graph.events.closePanel.collect { finish() }
            }
        }
        setContent {
            NomiTheme {
                PanelRoot(
                    screen = screen,
                    onNavigate = { screen = it },
                    onClose = ::finish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        screen = screenFrom(intent)
    }

    override fun onStop() {
        super.onStop()
        // Leaving for another app closes the panel; the bubble stays.
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!isChangingConfigurations) graph.events.setPanelOpen(false)
    }

    private fun screenFrom(intent: Intent?): PanelScreen {
        val detailedCapture = graph.settings.current.captureView == ListView.DETAILED
        return when (intent?.getStringExtra(EXTRA_MODE)) {
            MODE_CAPTURE -> PanelScreen.Capture(detailed = detailedCapture)
            else -> PanelScreen.List
        }
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val MODE_LIST = "list"
        private const val MODE_CAPTURE = "capture"

        fun listIntent(context: Context): Intent =
            Intent(context, PanelActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_LIST)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun captureIntent(context: Context): Intent =
            Intent(context, PanelActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_CAPTURE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
