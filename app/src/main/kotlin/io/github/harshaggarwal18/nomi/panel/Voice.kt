package io.github.harshaggarwal18.nomi.panel

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where listening has got to. */
sealed interface VoiceState {
    data object Idle : VoiceState
    data object Starting : VoiceState
    data object Listening : VoiceState
    /** Final words, ready to use. */
    data class Heard(val text: String) : VoiceState
    /** A voice note was recorded into [file] (plain, in the cache; the caller encrypts it). */
    data class Recorded(val file: java.io.File, val durationMs: Long) : VoiceState
    data class Failed(val reason: String) : VoiceState
}

/**
 * Speech to text with Android's own recognizer. Nomi records nothing itself and keeps no audio.
 *
 * On Android 12+ phones that have an on-device recognizer, it is used, so speech stays on the
 * phone. Otherwise the phone's default speech service is used, which on many phones is Google's
 * and may send the audio to Google to turn it into text.
 *
 * Must be used on the main thread. Call [release] when done.
 */
class Voice(private val context: Context) {
    var state by mutableStateOf<VoiceState>(VoiceState.Idle)
        private set
    /** Words heard so far, updated while speaking: [settled] words, then the ones still being worked out. */
    val partial: String get() = join(settled, live)
    /** Words the recognizer has finished with. They no longer change. */
    var settled by mutableStateOf("")
        private set
    /** Words still being recognized; they may change as you keep talking. */
    var live by mutableStateOf("")
        private set
    /** Loudness from 0 to 1, for the listening animation. */
    var level by mutableFloatStateOf(0f)
        private set
    /** True while recording a voice note instead of turning speech into text. */
    var recordingMode by mutableStateOf(false)
        private set
    /** How long the voice note has been recording. */
    var elapsedMs by androidx.compose.runtime.mutableLongStateOf(0L)
        private set
    private var recorder: android.media.MediaRecorder? = null
    private var recordFile: java.io.File? = null
    private var recordStart = 0L

    private var recognizer: SpeechRecognizer? = null
    private var triedOnDevice = false
    private var usingOnDevice = false
    /** Keep listening through pauses until [stop] is called. */
    private var continuous = false
    private var stopping = false
    /** Restarts in a row that heard nothing: after a few, Nomi stops by itself. */
    private var emptyRounds = 0
    private var busyRetries = 0
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    val available: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context) || onDeviceAvailable()

    /**
     * Starts listening. With [keepGoing], a pause does not end it: the recognizer is started
     * again straight away and the new words are added, until [stop] (or about 10 seconds of quiet).
     */
    fun start(keepGoing: Boolean = true) {
        release()
        recordingMode = false
        settled = ""
        live = ""
        level = 0f
        continuous = keepGoing
        stopping = false
        emptyRounds = 0
        busyRetries = 0
        state = VoiceState.Starting
        begin()
    }

    /**
     * Records a voice note (AAC, mono, small) until [stop] or [letGo]. Nothing is turned into text
     * here: Gemini does that later from the recording.
     */
    fun startRecording() {
        cancel()
        recordingMode = true
        settled = ""
        live = ""
        level = 0f
        elapsedMs = 0L
        state = VoiceState.Starting
        val file = java.io.File(context.cacheDir, "voice-${System.currentTimeMillis()}.aac")
        recordFile = file
        try {
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.media.MediaRecorder(context) else android.media.MediaRecorder()
            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.AAC_ADTS)
            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(32_000)
            r.setMaxDuration(MAX_RECORDING_MS)
            r.setOnInfoListener { _, what, _ ->
                if (what == android.media.MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) handler.post { stop() }
            }
            r.setOutputFile(file.path)
            r.prepare()
            r.start()
            recorder = r
            recordStart = android.os.SystemClock.elapsedRealtime()
            state = VoiceState.Listening
            tick()
        } catch (e: Exception) {
            android.util.Log.w("Nomi", "Couldn't record", e)
            releaseRecorder()
            file.delete()
            state = VoiceState.Failed("Couldn't use the microphone. Is another app using it?")
        }
    }

    private fun tick() {
        val r = recorder ?: return
        elapsedMs = android.os.SystemClock.elapsedRealtime() - recordStart
        val amp = runCatching { r.maxAmplitude }.getOrDefault(0)
        level = kotlin.math.sqrt((amp / 32767f).coerceIn(0f, 1f))
        handler.postDelayed(::tick, 80)
    }

    private fun finishRecording() {
        handler.removeCallbacksAndMessages(null)
        val r = recorder ?: return
        val file = recordFile
        val took = android.os.SystemClock.elapsedRealtime() - recordStart
        val ok = runCatching { r.stop() }.isSuccess // fails if almost nothing was recorded
        releaseRecorder()
        level = 0f
        state = if (ok && file != null && took >= MIN_RECORDING_MS && file.length() > 0) {
            VoiceState.Recorded(file, took)
        } else {
            file?.delete()
            VoiceState.Failed("That was too short. Hold Nomi a little longer while you talk.")
        }
        recordFile = null
    }

    private fun releaseRecorder() {
        runCatching { recorder?.release() }
        recorder = null
    }

    private fun begin() {
        usingOnDevice = onDeviceAvailable() && !triedOnDevice
        val r = if (usingOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        recognizer = r
        r.setRecognitionListener(listener)
        r.startListening(intent())
    }

    private fun intent(): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                // Give people time to think mid-sentence before a round ends.
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_500L)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2_000L)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4_000L)

    /** One round ended with [words]: keep them, then listen again or finish. */
    private fun roundEnded(words: String) {
        live = ""
        if (words.isNotBlank()) {
            settled = join(settled, words)
            emptyRounds = 0
        } else {
            emptyRounds++
        }
        if (continuous && !stopping && emptyRounds < MAX_EMPTY_ROUNDS) {
            // Same recognizer, started again at once: no gap to set one up.
            val r = recognizer
            if (r != null) r.startListening(intent()) else begin()
            return
        }
        finish()
    }

    private fun finish() {
        release()
        val text = partial
        state = if (text.isBlank()) VoiceState.Failed("Didn't catch that.") else VoiceState.Heard(text)
    }

    /** Stop listening and turn what was said into text. */
    fun stop() {
        if (recorder != null) {
            finishRecording()
            return
        }
        stopping = true
        if (state == VoiceState.Listening || state == VoiceState.Starting) {
            val r = recognizer
            if (r == null) finish() else r.stopListening()
        }
    }

    /**
     * The finger came off Nomi. Once listening, that ends it. Before Nomi is ready, it listens
     * for one sentence instead, so a quick hold-and-let-go still works.
     */
    fun letGo() {
        when (state) {
            VoiceState.Listening -> stop()
            VoiceState.Starting -> continuous = false
            else -> Unit
        }
    }

    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        if (recorder != null) {
            runCatching { recorder?.stop() }
            releaseRecorder()
            recordFile?.delete()
            recordFile = null
        }
        recognizer?.cancel()
        release()
        state = VoiceState.Idle
    }

    /** For screenshot tests only: show a state without a real recognizer. */
    internal fun preview(state: VoiceState, partial: String = "", level: Float = 0.5f) {
        this.state = state
        this.settled = partial
        this.live = ""
        this.level = level
    }

    /** Back to idle after the words have been used. */
    fun clear() {
        if (state is VoiceState.Heard || state is VoiceState.Failed || state is VoiceState.Recorded) state = VoiceState.Idle
        settled = ""
        live = ""
        level = 0f
    }

    val busy: Boolean get() = state == VoiceState.Starting || state == VoiceState.Listening

    fun release() {
        recognizer?.setRecognitionListener(null)
        recognizer?.destroy()
        recognizer = null
    }

    private fun onDeviceAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            state = VoiceState.Listening
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            // Roughly -2 dB (quiet) to 10 dB (loud) on most phones.
            level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(results: Bundle?) {
            results.firstText()?.let { if (it.isNotBlank()) live = it }
        }

        override fun onResults(results: Bundle?) {
            roundEnded(results.firstText()?.takeIf { it.isNotBlank() } ?: live)
        }

        override fun onError(error: Int) {
            val quiet = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            // A pause with nothing said, or a round cut short: keep what was heard and go on.
            if (quiet || (error == SpeechRecognizer.ERROR_CLIENT && settled.isNotBlank())) {
                roundEnded(live)
                return
            }
            release()
            // The on-device recognizer may lack this language: try the phone's default one once.
            if (usingOnDevice && error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT &&
                error != SpeechRecognizer.ERROR_CLIENT
            ) {
                triedOnDevice = true
                begin()
                return
            }
            // Some speech services need a moment between rounds: start a fresh one instead.
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && continuous && !stopping && busyRetries < 2) {
                busyRetries++
                handler.postDelayed({ if (recognizer == null && busy) begin() }, 200)
                return
            }
            live = ""
            state = if (partial.isNotBlank()) {
                VoiceState.Heard(partial)
            } else {
                VoiceState.Failed(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_CLIENT -> "Didn't catch that."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Nomi needs the microphone to listen."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                            "Your phone's speech service needs internet right now."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The speech service is busy. Try again."
                        else -> "Couldn't listen right now."
                    }
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private companion object {
        const val MAX_RECORDING_MS = 5 * 60_000
        const val MIN_RECORDING_MS = 600L
        /** About ten seconds of saying nothing. */
        const val MAX_EMPTY_ROUNDS = 2

        fun join(a: String, b: String): String = when {
            a.isBlank() -> b.trim()
            b.isBlank() -> a.trim()
            else -> a.trim() + " " + b.trim()
        }
    }

    private fun Bundle?.firstText(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
}
