package io.github.harshaggarwal18.nomi.data

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.harshaggarwal18.nomi.core.FlavourGuesser
import io.github.harshaggarwal18.nomi.core.Gemini
import io.github.harshaggarwal18.nomi.core.Http
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.SpokenThoughtParser
import io.github.harshaggarwal18.nomi.core.Summary
import io.github.harshaggarwal18.nomi.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Gemini's state, shown in settings and on voice notes. */
enum class GeminiState { NO_KEY, READY, BAD_KEY, LIMIT, OFFLINE }

/**
 * Voice notes: the recording is saved (encrypted) with the task at once, and Gemini turns it
 * into words, a summary and a reminder time in the background, as soon as there is internet and
 * a key. Private voice notes are never sent; they keep the recording only.
 */
class VoiceNotes(
    private val context: Context,
    private val repo: ThoughtRepository,
    private val vault: Vault,
    /** Tests pass a pretend Gemini. */
    private val http: Http = Https,
    private val clock: () -> LocalDateTime = { LocalDateTime.now() },
    /** False in tests: no background work machine there. */
    private val useWorkManager: Boolean = true,
) {
    private val dir = File(context.filesDir, "recordings").apply { mkdirs() }
    private val oneAtATime = Mutex()

    private val _state = MutableStateFlow(if (vault.geminiKey == null) GeminiState.NO_KEY else GeminiState.READY)
    val state: StateFlow<GeminiState> = _state.asStateFlow()

    val hasKey: Boolean get() = vault.geminiKey != null

    fun gemini(): Gemini? = vault.geminiKey?.let { Gemini(http, it) }

    /**
     * Checks [key] with Google, then keeps it. Returns null if it works, or what went wrong.
     * Saving a working key sends any waiting voice notes.
     */
    suspend fun setKey(key: String): String? = withContext(Dispatchers.IO) {
        val k = key.trim()
        if (k.length < 20 || k.any { it.isWhitespace() }) return@withContext "That doesn't look like a Gemini key. Copy the whole key from AI Studio."
        try {
            Gemini(http, k).check()
        } catch (e: Gemini.BadKey) {
            return@withContext "Google refused this key: ${e.message}"
        } catch (e: IOException) {
            return@withContext "Couldn't reach Google. Check your internet and try again."
        }
        vault.geminiKey = k
        _state.value = GeminiState.READY
        processSoon()
        null
    }

    fun removeKey() {
        vault.geminiKey = null
        _state.value = GeminiState.NO_KEY
    }

    /** Encrypts the [recorded] audio file and saves a task for it straight away. Returns its id. */
    suspend fun save(recorded: File, durationMs: Long, isPrivate: Boolean): Long = withContext(Dispatchers.IO) {
        val name = UUID.randomUUID().toString() + ".aac.nomi"
        try {
            File(dir, name).writeBytes(vault.sealBytes(recorded.readBytes()))
        } finally {
            recorded.delete()
        }
        val id = repo.add(
            placeholder(durationMs),
            Kind.TASK,
            null,
            null,
            isPrivate = isPrivate,
            recording = name,
            // Private notes wait too, but are only sent if you make them un-private.
            waitingForWords = true,
        )
        id
    }

    /**
     * Sends waiting voice notes now (after a moment, so "Make private" can still stop it), and
     * hands over to background work if that fails.
     */
    fun sendNow(scope: kotlinx.coroutines.CoroutineScope) {
        scope.launch {
            kotlinx.coroutines.delay(1_500)
            if (!processAll()) processSoon()
        }
    }

    /** The recording of [name], decrypted, or null if it is gone. */
    fun audio(name: String): ByteArray? = runCatching { vault.openBytes(File(dir, name).readBytes()) }.getOrNull()

    /** Turns every waiting voice note into words. Returns false if it should be tried again later. */
    suspend fun processAll(): Boolean = oneAtATime.withLock {
        val g = gemini() ?: run {
            _state.value = GeminiState.NO_KEY
            return true // nothing to do until a key is added
        }
        for (t in repo.waitingForWords()) {
            if (t.isPrivate) continue
            val name = t.recording ?: continue
            val sound = audio(name)
            if (sound == null) {
                repo.setHeard(t.id, "", null, null, null)
                continue
            }
            try {
                val now = clock()
                val heard = withContext(Dispatchers.IO) { g.voiceNote(sound, MIME, now) }
                val words = heard.words.trim()
                if (words.isEmpty()) {
                    repo.setHeard(t.id, "", null, null, null)
                } else {
                    // Gemini's summary is kept only if it passes the same strict check as any other.
                    val summary = Summary.pick(words, heard.summary)
                    val time = heard.remindAt ?: SpokenThoughtParser.parse(words, now)?.remindAt
                    repo.setHeard(t.id, words, summary, FlavourGuesser.guess(words), time)
                }
                _state.value = GeminiState.READY
            } catch (e: Gemini.BadKey) {
                _state.value = GeminiState.BAD_KEY
                return true // waits for a new key
            } catch (e: Gemini.Limit) {
                _state.value = GeminiState.LIMIT
                return false
            } catch (e: IOException) {
                Log.w("Nomi", "Voice note not sent yet", e)
                _state.value = GeminiState.OFFLINE
                return false
            }
        }
        true
    }

    /** Sends waiting voice notes when there is internet, retrying with growing gaps. */
    fun processSoon() {
        if (!useWorkManager) return
        val work = OneTimeWorkRequestBuilder<VoiceNotesWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // (The JVM test machine has no WorkManager; there is nothing to send there anyway.)
        runCatching { WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, work) }
            .onFailure { Log.w("Nomi", "Couldn't schedule voice notes", it) }
    }

    /** Deletes recordings no thought uses any more (after Recently deleted empties). */
    suspend fun cleanUp() = withContext(Dispatchers.IO) {
        val used = repo.recordingsInUse()
        dir.listFiles().orEmpty().filter { it.name !in used }.forEach { it.delete() }
    }

    companion object {
        const val MIME = "audio/aac"
        private const val WORK = "voice-notes"

        fun placeholder(durationMs: Long): String {
            val s = (durationMs / 1000).coerceAtLeast(1)
            return "Voice note \u00B7 %d:%02d".format(s / 60, s % 60)
        }
    }
}

class VoiceNotesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (applicationContext.graph.voiceNotes.processAll()) Result.success()
        else if (runAttemptCount < 8) Result.retry() else Result.success()
}
