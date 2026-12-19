package io.github.harshaggarwal18.nomi.data

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import io.github.harshaggarwal18.nomi.core.DriveAppData
import io.github.harshaggarwal18.nomi.core.Http
import io.github.harshaggarwal18.nomi.core.HttpRequest
import io.github.harshaggarwal18.nomi.core.HttpResponse
import io.github.harshaggarwal18.nomi.graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * "Back up to my Google account": after the person links an account, Nomi keeps one backup in
 * the hidden app data folder of their Google Drive, a minute or so after anything changes and
 * whenever the phone is online. Linking the same account on another phone brings it all back.
 *
 * Google Play services asks the person which account to use and for their OK; Nomi never sees
 * their password. Access needs an OAuth client for this app in a Google Cloud project, matched
 * by package name and signing certificate (see README, "Google backup setup").
 */
class GoogleBackup(
    private val context: Context,
    private val db: NomiDatabase,
    private val settings: SettingsStore,
    private val backup: Backup,
    /** How requests reach Google. Tests pass a pretend Google. */
    http: Http = Https,
) {
    sealed interface Access {
        class Token(val token: String) : Access
        /** Google needs the person to pick an account or say OK: show this. */
        class NeedsYou(val intent: PendingIntent) : Access
        class Failed(val message: String) : Access
    }

    private val prefs = context.getSharedPreferences("nomi_google", Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(
        BackupStatus(prefs.getLong("lastAt", 0).takeIf { it > 0 }, prefs.getString("problem", null))
    )
    val status: StateFlow<BackupStatus> = _status.asStateFlow()
    private val uploading = Mutex()

    private val drive = DriveAppData(http)

    /**
     * Which account this install has already merged with. Kept where Android's own device backup
     * never copies it: a new phone may get the "linked" setting back from Android, and must still
     * bring the Drive backup in before its first upload, or it could replace a newer backup.
     */
    private val mergedMarker = File(context.noBackupFilesDir, "google-merged")
    private fun mergedHere(email: String) = runCatching { mergedMarker.readText() == email }.getOrDefault(false)
    private fun markMerged(email: String?) {
        if (email == null) mergedMarker.delete() else mergedMarker.writeText(email)
    }

    private fun request(): AuthorizationRequest {
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveAppData.SCOPE_APP_DATA), Scope(DriveAppData.SCOPE_EMAIL)))
        // Once linked, always the same account, so a background backup never lands in another one.
        settings.current.googleAccount?.let { builder.setAccount(Account(it, "com.google")) }
        return builder.build()
    }

    /** From a screen: Google may show its account picker and OK screen ([Access.NeedsYou]). */
    suspend fun authorize(activity: Activity): Access = authorizeWith { Identity.getAuthorizationClient(activity).authorize(request()) }

    /** In the background: only works once the person has said OK. */
    private suspend fun authorizeQuietly(): Access = authorizeWith { Identity.getAuthorizationClient(context).authorize(request()) }

    private suspend fun authorizeWith(start: () -> Task<AuthorizationResult>): Access = try {
        val result = start().await()
        val token = result.accessToken
        val pending = result.pendingIntent
        when {
            result.hasResolution() && pending != null -> Access.NeedsYou(pending)
            token != null -> Access.Token(token)
            else -> Access.Failed("Google didn't give Nomi access. Try again.")
        }
    } catch (e: ApiException) {
        Access.Failed(problemFor(e))
    } catch (e: Exception) {
        Access.Failed("Couldn't reach Google Play services: ${e.message ?: e.javaClass.simpleName}")
    }

    /** After the person said OK on Google's screen. */
    fun tokenFrom(activity: Activity, data: android.content.Intent?): Access = try {
        val token = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data).accessToken
        if (token != null) Access.Token(token) else Access.Failed("Google didn't give Nomi access.")
    } catch (e: ApiException) {
        Access.Failed(problemFor(e))
    }

    /**
     * Links the account: first brings in any backup already there (a new phone, or a reinstall),
     * then uploads this phone's data merged with it. Linking never overwrites an older backup with
     * less. Returns what to tell the person.
     */
    suspend fun link(token: String): String = withContext(Dispatchers.IO) {
        try {
            val email = withFreshToken(token) { drive.email(it) } ?: "your Google account"
            // Bring the old backup in before the account counts as linked, so no background
            // upload can run in between and replace it with this phone's smaller list.
            val restored = restoreFrom(token)
            markMerged(email)
            settings.update { it.copy(googleAccount = email) }
            val ok = uploadNow(token, force = true)
            when {
                !ok -> _status.value.problem ?: "Linked $email, but the first backup didn't go through. Nomi will try again."
                restored != null && restored.thoughts + restored.money > 0 ->
                    "Linked $email and brought back ${restored.thoughts} ${if (restored.thoughts == 1) "thought" else "thoughts"} and ${restored.money} money ${if (restored.money == 1) "entry" else "entries"}."
                else -> "Linked $email. Nomi backs up there by itself."
            }
        } catch (e: BackupLocked) {
            // The account's backup has a password: not linked yet; the screen asks for it, then links again.
            markMerged(null)
            settings.update { it.copy(googleAccount = null) }
            throw e
        } catch (e: Exception) {
            // Not linked after all: nothing half-done is left behind.
            markMerged(null)
            settings.update { it.copy(googleAccount = null) }
            if (e is IOException) problemFor(e) else "That Google account's backup couldn't be read, so Nomi didn't link it."
        }
    }

    /** Adds whatever the Drive backup has that this phone doesn't. Null when there is no backup yet. */
    suspend fun restoreFrom(token: String): RestoreResult? = withContext(Dispatchers.IO) {
        val text = withFreshToken(token) { t -> drive.find(t)?.let { drive.download(t, it) } } ?: return@withContext null
        backup.restore(text)
    }

    /**
     * Backs up: on an install that hasn't merged with this account yet (Android restored the
     * setting from the old phone), brings the Drive backup in first. Used by the worker and by
     * "Back up now".
     */
    suspend fun backUp(token: String, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val email = settings.current.googleAccount ?: return@withContext false
        if (!mergedHere(email)) {
            try {
                restoreFrom(token)
                markMerged(email)
            } catch (e: IOException) {
                setProblem(problemFor(e))
                return@withContext false
            } catch (e: IllegalArgumentException) {
                setProblem("The backup in your Google account couldn't be read, so Nomi didn't replace it.")
                return@withContext false
            } catch (e: org.json.JSONException) {
                setProblem("The backup in your Google account couldn't be read, so Nomi didn't replace it.")
                return@withContext false
            }
        }
        uploadNow(token, force)
    }

    /** Uploads now, skipping it when nothing changed since the last upload. */
    suspend fun uploadNow(token: String, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        uploading.withLock {
            val s = settings.current
            if (s.googleAccount == null) return@withLock false
            val fingerprint = (backup.json(s.backupPrivate, savedAt = null).hashCode() * 31 + s.googleAccount.hashCode()) * 31 + backup.keyMark()
            if (!force && fingerprint == prefs.getInt("fingerprint", 0) && _status.value.problem == null) return@withLock true
            try {
                // Only ever uploaded locked with the backup password.
                val json = backup.sealed(s.backupPrivate) ?: run {
                    setProblem(Backup.NEEDS_PASSWORD)
                    return@withLock false
                }
                withFreshToken(token) { drive.upload(it, json) }
                val now = System.currentTimeMillis()
                _status.value = BackupStatus(now, null)
                prefs.edit {
                    putLong("lastAt", now)
                    putInt("fingerprint", fingerprint)
                    remove("problem")
                }
                true
            } catch (e: IOException) {
                setProblem(problemFor(e))
                false
            }
        }
    }

    /** What the background worker does. */
    internal suspend fun backUpQuietly(): Quiet {
        if (settings.current.googleAccount == null) return Quiet.DONE
        return when (val a = authorizeQuietly()) {
            is Access.Token -> try {
                if (backUp(a.token)) Quiet.DONE else if (_status.value.problem == Backup.NEEDS_PASSWORD) Quiet.DONE else Quiet.RETRY
            } catch (e: BackupLocked) {
                setProblem("The backup in your Google account has another password. Tap \u201cBack up now\u201d to enter it.")
                Quiet.DONE
            }
            is Access.NeedsYou -> {
                setProblem("Google wants you to OK Nomi again. Tap \u201cBack up now\u201d.")
                Quiet.DONE
            }
            is Access.Failed -> {
                setProblem(a.message)
                Quiet.RETRY
            }
        }
    }

    internal enum class Quiet { DONE, RETRY }

    /** Stops backing up and takes back Nomi's access. The backup stays in Drive, for restoring later. */
    suspend fun unlink(activity: Activity) {
        val email = settings.current.googleAccount
        settings.update { it.copy(googleAccount = null) }
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        _status.value = BackupStatus()
        prefs.edit { clear() }
        markMerged(null)
        if (email != null) {
            runCatching {
                Identity.getAuthorizationClient(activity).revokeAccess(
                    RevokeAccessRequest.builder()
                        .setAccount(Account(email, "com.google"))
                        .setScopes(listOf(Scope(DriveAppData.SCOPE_APP_DATA), Scope(DriveAppData.SCOPE_EMAIL)))
                        .build()
                ).await()
            }
        }
    }

    /** Backs up a little after anything changes, while an account is linked. */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun keepUpToDate(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            settings.state.map { it.googleAccount to it.backupPrivate }.distinctUntilChanged()
                .flatMapLatest { (account, _) ->
                    if (account == null) {
                        emptyFlow()
                    } else {
                        combine(db.thoughts().observeLive(), db.thoughts().observeDeleted(), db.money().observe(), db.repeats().observe()) { a, b, c, d -> listOf(a, b, c, d) }
                    }
                }
                .debounce(3_000)
                .collect { runCatching { schedule() } }
        }
    }

    /** One upload, when the phone is online; a newer change replaces a waiting one. */
    fun schedule() {
        val work = OneTimeWorkRequestBuilder<GoogleBackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(20, TimeUnit.SECONDS)
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, work)
    }

    /** Runs [block] with the token; if Google says it expired, clears it, gets a fresh one and tries once more. */
    private suspend fun <T> withFreshToken(token: String, block: (String) -> T): T = try {
        block(token)
    } catch (e: DriveAppData.Unauthorized) {
        runCatching { Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
        when (val again = authorizeQuietly()) {
            is Access.Token -> block(again.token)
            else -> throw e
        }
    }

    private fun setProblem(problem: String) {
        _status.value = _status.value.copy(problem = problem)
        prefs.edit { putString("problem", problem) }
    }

    private fun problemFor(e: Exception): String = when {
        e is ApiException && e.statusCode == DEVELOPER_ERROR ->
            "Google sign-in isn't set up for this copy of Nomi (code 10). The README's \u201cGoogle backup setup\u201d says how."
        e is ApiException && e.statusCode == CANCELED -> "Not linked: Google's screen was closed."
        e is ApiException -> "Google said no (code ${e.statusCode}). Try again in a moment."
        e is DriveAppData.Unauthorized -> "Google wants you to OK Nomi again. Tap \u201cBack up now\u201d."
        e is DriveAppData.DriveError && e.reason == "accessNotConfigured" ->
            "The Google Drive API is switched off in the Google Cloud project. The README's \u201cGoogle backup setup\u201d says how to turn it on."
        e is DriveAppData.DriveError && e.code == 403 && e.reason == "storageQuotaExceeded" -> "Your Google storage is full, so the backup can't be saved."
        e is DriveAppData.DriveError -> "Google Drive said no: ${e.message}"
        else -> "No internet right now. Nomi will back up when you're online."
    }

    companion object {
        const val WORK = "google-backup"
        private const val DEVELOPER_ERROR = 10
        private const val CANCELED = 16
    }
}

/** Uploads in the background, when the phone is online. */
class GoogleBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = when (applicationContext.graph.google.backUpQuietly()) {
        GoogleBackup.Quiet.DONE -> Result.success()
        GoogleBackup.Quiet.RETRY -> if (runAttemptCount < 5) Result.retry() else Result.success()
    }
}

/** Plain HTTPS with Android's own client. Only Google's API host is ever called. */
internal object Https : Http {
    override fun send(request: HttpRequest): HttpResponse {
        val url = URL(request.url)
        require(url.protocol == "https") { "HTTPS only" }
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = request.method
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            request.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            val body = request.body
            if (body != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            return HttpResponse(code, text)
        } finally {
            c.disconnect()
        }
    }
}

/** Waits for a Google Play services task without blocking a thread. */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
