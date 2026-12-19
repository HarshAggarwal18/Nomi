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
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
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

class HomeActivity : ComponentActivity() {

    private var access by mutableStateOf(Access(overlay = false, notifications = false, exactAlarms = false, batteryFree = false))

    /** A backup-password question on screen, if any. */
    private var ask by mutableStateOf<PasswordAsk?>(null)

    /** Backups are only ever written locked: ask for a password first if there is none. */
    private fun withPassword(then: () -> Unit) {
        if (graph.vault.hasBackupKey) then() else ask = PasswordAsk.Set(changing = false, then = then)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        googleStep = savedInstanceState?.getString("googleStep")?.let { name -> GoogleStep.entries.firstOrNull { it.name == name } }
        access = readAccess()
        // Backups made before v0.8 were plain. Ask for a password now and rewrite them locked.
        val current = graph.settings.current
        if (savedInstanceState == null && !graph.vault.hasBackupKey &&
            (current.backupFolder != null || current.backupFile != null || current.googleAccount != null)
        ) {
            ask = PasswordAsk.Set(changing = false) {
                lifecycleScope.launch { graph.backup.writeNow(force = true) }
                if (graph.settings.current.googleAccount != null) withGoogle(GoogleStep.BACK_UP)
            }
        }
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
                ask?.let { a ->
                    PasswordDialog(
                        ask = a,
                        onSet = { pw ->
                            graph.vault.setBackupPassword(pw)
                            runOnUiThread {
                                ask = null
                                toast("Backups are locked with your password.")
                                (a as? PasswordAsk.Set)?.then?.invoke()
                            }
                        },
                        onTry = { pw ->
                            val ok = graph.vault.unlockBackup((a as PasswordAsk.Unlock).sealed, pw)
                            if (ok) runOnUiThread {
                                ask = null
                                a.then()
                            }
                            ok
                        },
                        onDismiss = { ask = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        access = readAccess()
        // Repeating money due today shows in the totals here.
        lifecycleScope.launch { runCatching { graph.money.catchUp() } }
        val s = graph.settings.current
        if (s.onboarded && s.bubbleOn && access.overlay) BubbleService.start(this)
    }

    override fun onStop() {
        super.onStop()
        // The home-screen icon changes only once you have left, since swapping it can close the app.
        if (!isChangingConfigurations) LauncherIcons.apply(this, graph.settings.current.launcherIcon)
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

    // Backup: a folder kept up to date, a file to restore from, a one-off copy.
    private val pickBackupFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@registerForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
        releaseBackupPlaces(except = uri.toString())
        graph.settings.update { it.copy(backupFolder = uri.toString(), backupFile = null) }
        lifecycleScope.launch {
            val ok = graph.backup.writeNow(force = true)
            toast(if (ok) "Backed up. Nomi keeps this file up to date." else "Nomi can't write to that folder. Try another, such as Documents.")
        }
    }

    private val pickRestoreFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreFrom(uri)
    }

    private fun restoreFrom(uri: android.net.Uri) {
        lifecycleScope.launch {
            runCatching { graph.backup.restore(uri) }
                .onSuccess { r ->
                    val done = if (r.thoughts + r.money == 0) "Everything in that file is already here."
                    else "Restored ${r.thoughts} ${if (r.thoughts == 1) "thought" else "thoughts"} and ${r.money} money ${if (r.money == 1) "entry" else "entries"}."
                    // After a reinstall the folder is forgotten: say how to keep backing up.
                    val s = graph.settings.current
                    toast(if (s.backupFolder == null && s.backupFile == null) "$done Turn on backup in settings to keep it up to date." else done)
                }
                .onFailure { e ->
                    if (e is io.github.harshaggarwal18.nomi.data.BackupLocked) ask = PasswordAsk.Unlock(e.sealed) { restoreFrom(uri) }
                    else toast("That file isn't a Nomi backup, or it can't be read.")
                }
        }
    }

    // Google account backup. Google's own screen picks the account and asks for the OK.
    private var googleStep: GoogleStep? = null

    private enum class GoogleStep { LINK, BACK_UP }

    private val googleConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val step = googleStep
        googleStep = null
        when (val a = graph.google.tokenFrom(this, r.data)) {
            is io.github.harshaggarwal18.nomi.data.GoogleBackup.Access.Token -> if (step != null) googleNext(step, a.token)
            is io.github.harshaggarwal18.nomi.data.GoogleBackup.Access.Failed -> toast(a.message)
            is io.github.harshaggarwal18.nomi.data.GoogleBackup.Access.NeedsYou -> toast("Not linked.")
        }
    }

    private fun withGoogle(step: GoogleStep) {
        lifecycleScope.launch {
            when (val a = graph.google.authorize(this@HomeActivity)) {
                is io.github.harshaggarwal18.nomi.data.GoogleBackup.Access.Token -> googleNext(step, a.token)
                is io.github.harshaggarwal18.nomi.data.GoogleBackup.Access.NeedsYou -> {
                    googleStep = step
                    runCatching { googleConsent.launch(androidx.activity.result.IntentSenderRequest.Builder(a.intent.intentSender).build()) }
                        .onFailure { toast("Couldn't open Google's sign-in screen.") }
                }
                is io.github.harshaggarwal18.nomi.data.GoogleBackup.Access.Failed -> toast(a.message)
            }
        }
    }

    private fun googleNext(step: GoogleStep, token: String) {
        lifecycleScope.launch {
            try {
                when (step) {
                    GoogleStep.LINK -> {
                        val said = graph.google.link(token)
                        // Linked, but nothing can be uploaded until backups have a password.
                        if (!graph.vault.hasBackupKey && graph.settings.current.googleAccount != null) {
                            ask = PasswordAsk.Set(changing = false) { withGoogle(GoogleStep.BACK_UP) }
                        } else {
                            toast(said)
                        }
                    }
                    GoogleStep.BACK_UP -> {
                        val ok = graph.google.backUp(token, force = true)
                        val problem = graph.google.status.value.problem
                        when {
                            ok -> toast("Backed up to your Google account, locked with your password.")
                            problem == io.github.harshaggarwal18.nomi.data.Backup.NEEDS_PASSWORD ->
                                ask = PasswordAsk.Set(changing = false) { withGoogle(GoogleStep.BACK_UP) }
                            else -> toast(problem ?: "Couldn't back up just now.")
                        }
                    }
                }
            } catch (e: io.github.harshaggarwal18.nomi.data.BackupLocked) {
                // The Google account's backup has a password this phone doesn't know yet.
                ask = PasswordAsk.Unlock(e.sealed) { googleNext(step, token) }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        googleStep?.let { outState.putString("googleStep", it.name) }
    }

    // One file the person creates, usually in Google Drive: Nomi keeps rewriting it and Drive uploads it.
    private val pickBackupFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val kept = runCatching { contentResolver.takePersistableUriPermission(uri, flags) }.isSuccess
        if (!kept) {
            // Some places only allow writing once: save this copy and say so.
            lifecycleScope.launch {
                val ok = graph.backup.saveCopy(uri)
                toast(if (ok) "Saved a copy, but that place won't let Nomi keep it up to date. Try Google Drive or a folder." else "Couldn't save there.")
            }
            return@registerForActivityResult
        }
        releaseBackupPlaces(except = uri.toString())
        graph.settings.update { it.copy(backupFile = uri.toString(), backupFolder = null) }
        lifecycleScope.launch {
            val ok = graph.backup.writeNow(force = true)
            val where = graph.backup.fileName(uri.toString())
            toast(if (ok) "Backed up to $where. Nomi keeps this file up to date." else "Nomi can't write to that file. Try again, or choose a folder.")
        }
    }

    /** Lets go of the old backup folder or file, so Android does not keep Nomi's access to it. */
    private fun releaseBackupPlaces(except: String? = null) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val s = graph.settings.current
        listOfNotNull(s.backupFolder, s.backupFile).filter { it != except }.forEach { old ->
            runCatching { contentResolver.releasePersistableUriPermission(old.toUri(), flags) }
        }
    }

    private val saveBackupCopy = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            toast(if (graph.backup.saveCopy(uri)) "Saved a copy." else "Couldn't save there.")
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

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
        openMoney = { go(io.github.harshaggarwal18.nomi.panel.PanelActivity.moneyIntent(this)) },
        unlockMoney = { go(io.github.harshaggarwal18.nomi.panel.PanelActivity.moneyIntent(this, turnOffLock = true)) },
        panelSize = { go(io.github.harshaggarwal18.nomi.panel.PanelActivity.resizeIntent(this)) },
        chooseBackupFolder = { withPassword { runCatching { pickBackupFolder.launch(null) } } },
        chooseBackupFile = { withPassword { runCatching { pickBackupFile.launch(io.github.harshaggarwal18.nomi.data.Backup.FILE_NAME) } } },
        backupPassword = {
            ask = PasswordAsk.Set(changing = graph.vault.hasBackupKey) {
                // Lock what's already backed up with the new password straight away.
                lifecycleScope.launch { graph.backup.writeNow(force = true) }
                if (graph.settings.current.googleAccount != null) withGoogle(GoogleStep.BACK_UP)
            }
        },
        linkGoogle = { withGoogle(GoogleStep.LINK) },
        googleBackupNow = { withGoogle(GoogleStep.BACK_UP) },
        unlinkGoogle = {
            lifecycleScope.launch {
                graph.google.unlink(this@HomeActivity)
                toast("Unlinked. Your backup stays in your Google account; link again to bring it back.")
            }
        },
        restoreBackup = { runCatching { pickRestoreFile.launch(arrayOf("application/json", "application/octet-stream", "text/*")) } },
        saveBackupCopy = { withPassword { runCatching { saveBackupCopy.launch("Nomi backup ${java.time.LocalDate.now()}.json") } } },
        stopBackup = {
            releaseBackupPlaces()
            graph.settings.update { it.copy(backupFolder = null, backupFile = null) }
        },
    )

    /** Opens a system page or link. Some phones lack a page; then nothing happens instead of a crash. */
    private fun go(intent: Intent): Boolean = runCatching { startActivity(intent) }.isSuccess

    companion object {
        fun settingsIntent(context: Context): Intent =
            Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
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
    val openMoney: () -> Unit = {},
    val unlockMoney: () -> Unit = {},
    val panelSize: () -> Unit = {},
    val chooseBackupFolder: () -> Unit = {},
    /** Create one backup file, usually in Google Drive, through the system's Save screen. */
    val chooseBackupFile: () -> Unit = {},
    /** Link a Google account: brings in its backup, if any, then keeps backing up there. */
    val linkGoogle: () -> Unit = {},
    val googleBackupNow: () -> Unit = {},
    val unlinkGoogle: () -> Unit = {},
    val restoreBackup: () -> Unit = {},
    val saveBackupCopy: () -> Unit = {},
    val stopBackup: () -> Unit = {},
    /** Set or change the password that locks every backup. */
    val backupPassword: () -> Unit = {},
)
