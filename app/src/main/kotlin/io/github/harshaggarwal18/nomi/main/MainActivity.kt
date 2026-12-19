package io.github.harshaggarwal18.nomi.main

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.github.harshaggarwal18.nomi.bubble.BubbleService
import io.github.harshaggarwal18.nomi.graph
import io.github.harshaggarwal18.nomi.reminders.Notifications
import io.github.harshaggarwal18.nomi.ui.NomiTheme

/** What Android lets Nomi do right now. Checked again every time the app comes back. */
data class Access(
    val overlay: Boolean,
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val batteryFree: Boolean,
    val mic: Boolean = false,
)

class MainActivity : ComponentActivity() {

    private var access by mutableStateOf(Access(overlay = false, notifications = false, exactAlarms = false, batteryFree = false))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        access = readAccess()
        setContent {
            NomiTheme {
                val settings by graph.settings.state.collectAsState()
                if (!settings.onboarded) {
                    Onboarding(
                        access = access,
                        onPickView = { v -> graph.settings.update { it.copy(listView = v) } },
                        onPickHand = { h -> graph.settings.update { it.copy(hand = h) } },
                        actions = actions,
                        onFinish = {
                            graph.settings.update { it.copy(onboarded = true, bubbleOn = access.overlay) }
                            if (access.overlay) BubbleService.start(this)
                        },
                    )
                } else {
                    Home(access = access, actions = actions)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        access = readAccess()
        val s = graph.settings.current
        if (s.onboarded && s.bubbleOn && access.overlay) BubbleService.start(this)
    }

    private fun readAccess(): Access {
        val alarms = getSystemService(AlarmManager::class.java)
        val power = getSystemService(PowerManager::class.java)
        return Access(
            overlay = Settings.canDrawOverlays(this),
            notifications = Notifications.canPost(this),
            exactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms(),
            batteryFree = power.isIgnoringBatteryOptimizations(packageName),
            mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        )
    }

    private val permissionRequest = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        access = readAccess()
    }

    /** Buttons that open the right system page. */
    val actions = AccessActions(
        overlay = {
            go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri()))
        },
        notifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        },
        exactAlarms = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                go(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$packageName".toUri()))
            }
        },
        battery = {
            // Opens the list of apps; Android does not allow jumping straight to Nomi here
            // without a special permission that app stores restrict.
            if (!go(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
                go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
            }
        },
        brandHelp = {
            go(Intent(Intent.ACTION_VIEW, "https://dontkillmyapp.com/".toUri()))
        },
        startBubble = {
            graph.settings.update { it.copy(bubbleOn = true) }
            BubbleService.start(this)
        },
        stopBubble = {
            graph.settings.update { it.copy(bubbleOn = false) }
            BubbleService.stop(this)
        },
        mic = {
            if (access.mic) {
                go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
            } else {
                permissionRequest.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        openList = {
            go(io.github.harshaggarwal18.nomi.panel.PanelActivity.listIntent(this))
        },
        openSource = {
            go(Intent(Intent.ACTION_VIEW, "https://github.com/HarshAggarwal18/Nomi".toUri()))
        },
    )

    /** Opens a system page or link. Some phones lack a page; then nothing happens instead of a crash. */
    private fun go(intent: Intent): Boolean = runCatching { startActivity(intent) }.isSuccess

    companion object {
        fun settingsIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

class AccessActions(
    val overlay: () -> Unit,
    val notifications: () -> Unit,
    val exactAlarms: () -> Unit,
    val battery: () -> Unit,
    val brandHelp: () -> Unit,
    val startBubble: () -> Unit,
    val stopBubble: () -> Unit,
    val openList: () -> Unit,
    val openSource: () -> Unit,
    val mic: () -> Unit = {},
)
