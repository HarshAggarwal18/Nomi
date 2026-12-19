package io.github.harshaggarwal18.nomi.panel

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.ui.NomiTheme
import kotlinx.coroutines.launch

/**
 * The panel, in a see-through window over whatever app was open: the list with its typing box,
 * or Nomi listening while you hold it. Swipe it down, tap above it, press back, tap Nomi or
 * go home and it closes. Typed text is kept as a draft; private thoughts lock again.
 */
class PanelActivity : FragmentActivity() {

    private var screen by mutableStateOf<PanelScreen>(PanelScreen.List())
    private var closeSignal by mutableIntStateOf(0)
    private var unlocked by mutableStateOf(false)
    private var closeAfterSave by mutableStateOf(false)

    private lateinit var voice: Voice
    private lateinit var lock: PrivateLock

    /** True while a system dialog (fingerprint, microphone permission) is over the panel. */
    private var systemDialog = false
    private var afterMic: (() -> Unit)? = null

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        systemDialog = false
        if (finishIfHidden()) return@registerForActivityResult
        if (granted) {
            afterMic?.invoke()
        } else {
            Toast.makeText(this, "Nomi needs the microphone to listen. You can type instead.", Toast.LENGTH_LONG).show()
            if (screen is PanelScreen.Voice) navigate(PanelScreen.List(typing = true))
        }
        afterMic = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        voice = Voice(this)
        lock = PrivateLock(this)
        open(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { graph.events.closePanel.collect { closeSignal++ } }
                // Lifting the finger off Nomi ends the listening, once it has begun. Let go
                // before Nomi is ready and it listens until you stop talking instead.
                launch {
                    graph.events.holding.collect { down ->
                        if (!down && voice.state == VoiceState.Listening) voice.stop()
                    }
                }
            }
        }

        setContent {
            NomiTheme {
                PanelRoot(
                    screen = screen,
                    onNavigate = ::navigate,
                    onClose = ::finish,
                    closeSignal = closeSignal,
                    private = PrivateAccess(
                        unlocked = unlocked,
                        available = lock.canUse(),
                        unlock = ::unlock,
                        lock = { unlocked = false },
                    ),
                    voice = voice,
                    onStartVoice = ::startVoice,
                    closeAfterSave = closeAfterSave,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        open(intent)
    }

    override fun onStart() {
        super.onStart()
        // Nomi hides while the panel is on screen (except while listening), and comes back
        // whenever it is not, whatever the reason.
        graph.events.setPanelOpen(true)
        graph.events.setVoiceActive(screen is PanelScreen.Voice)
    }

    override fun onStop() {
        super.onStop()
        graph.events.setPanelOpen(false)
        graph.events.setVoiceActive(false)
        // Leaving for another app (or locking the phone) closes the panel and locks private
        // thoughts again. Older phones show the screen-lock check as its own screen, which
        // must not close the panel.
        if (!isChangingConfigurations && !systemDialog) finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        voice.cancel()
        if (!isChangingConfigurations) {
            graph.events.setVoiceActive(false)
            graph.events.setPanelOpen(false)
        }
    }

    private fun open(intent: Intent?) {
        when (intent?.getStringExtra(EXTRA_MODE)) {
            MODE_VOICE -> {
                closeAfterSave = true
                navigate(PanelScreen.Voice)
                startVoice()
            }
            MODE_TYPE -> {
                closeAfterSave = true
                navigate(PanelScreen.List(typing = true))
            }
            else -> {
                closeAfterSave = false
                navigate(PanelScreen.List())
            }
        }
    }

    private fun navigate(to: PanelScreen) {
        if (screen is PanelScreen.Voice && to !is PanelScreen.Voice) voice.cancel()
        screen = to
        // Nomi stays on screen while it listens, so there is something to hold.
        graph.events.setVoiceActive(to is PanelScreen.Voice)
    }

    private fun startVoice() {
        if (!voice.available) {
            Toast.makeText(this, "This phone has no speech service, so type it instead.", Toast.LENGTH_LONG).show()
            if (screen is PanelScreen.Voice) navigate(PanelScreen.List(typing = true))
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            voice.start()
        } else {
            systemDialog = true
            afterMic = { voice.start() }
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun unlock(then: () -> Unit) {
        when {
            unlocked -> then()
            !lock.canUse() -> {
                // No screen lock on the phone: there is nothing to check against, and hiding
                // the thoughts for good would lose them. Show them, and say why.
                unlocked = true
                Toast.makeText(this, "No screen lock is set, so private thoughts can't be locked.", Toast.LENGTH_LONG).show()
                then()
            }
            else -> {
                systemDialog = true
                lock.unlock(
                    onUnlocked = {
                        systemDialog = false
                        unlocked = true
                        if (!finishIfHidden()) then()
                    },
                    onFailed = { message ->
                        systemDialog = false
                        if (!finishIfHidden()) message?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
                    },
                )
            }
        }
    }

    /** If the person left while a system dialog was up, close now rather than linger unseen. */
    private fun finishIfHidden(): Boolean {
        val hidden = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (hidden) finish()
        return hidden
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val MODE_LIST = "list"
        private const val MODE_TYPE = "type"
        private const val MODE_VOICE = "voice"

        private fun intent(context: Context, mode: String): Intent =
            Intent(context, PanelActivity::class.java)
                .putExtra(EXTRA_MODE, mode)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Tap Nomi: the list, with the typing box closed. */
        fun listIntent(context: Context): Intent = intent(context, MODE_LIST)

        /** Shake Nomi: straight to typing. */
        fun typeIntent(context: Context): Intent = intent(context, MODE_TYPE)

        /** Hold Nomi: listen while held. */
        fun voiceIntent(context: Context): Intent = intent(context, MODE_VOICE)
    }
}
