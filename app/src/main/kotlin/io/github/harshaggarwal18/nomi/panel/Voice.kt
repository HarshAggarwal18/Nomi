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
    /** Words heard so far, updated while speaking. */
    var partial by mutableStateOf("")
        private set
    /** Loudness from 0 to 1, for the listening animation. */
    var level by mutableFloatStateOf(0f)
        private set

    private var recognizer: SpeechRecognizer? = null
    private var triedOnDevice = false
    private var usingOnDevice = false

    val available: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context) || onDeviceAvailable()

    fun start() {
        release()
        partial = ""
        level = 0f
        state = VoiceState.Starting
        usingOnDevice = onDeviceAvailable() && !triedOnDevice
        val r = if (usingOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        recognizer = r
        r.setRecognitionListener(listener)
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        )
    }

    /** Stop listening and turn what was said into text. */
    fun stop() {
        if (state == VoiceState.Listening || state == VoiceState.Starting) recognizer?.stopListening()
    }

    fun cancel() {
        recognizer?.cancel()
        release()
        state = VoiceState.Idle
    }

    /** For screenshot tests only: show a state without a real recognizer. */
    internal fun preview(state: VoiceState, partial: String = "", level: Float = 0.5f) {
        this.state = state
        this.partial = partial
        this.level = level
    }

    /** Back to idle after the words have been used. */
    fun clear() {
        if (state is VoiceState.Heard || state is VoiceState.Failed) state = VoiceState.Idle
        partial = ""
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
            results.firstText()?.let { if (it.isNotBlank()) partial = it }
        }

        override fun onResults(results: Bundle?) {
            val text = results.firstText()?.takeIf { it.isNotBlank() } ?: partial
            release()
            state = if (text.isBlank()) VoiceState.Failed("Didn't catch that.") else VoiceState.Heard(text)
        }

        override fun onError(error: Int) {
            release()
            // The on-device recognizer may lack this language: try the phone's default one once.
            if (usingOnDevice && error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT &&
                error != SpeechRecognizer.ERROR_CLIENT
            ) {
                triedOnDevice = true
                start()
                return
            }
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

    private fun Bundle?.firstText(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
}
