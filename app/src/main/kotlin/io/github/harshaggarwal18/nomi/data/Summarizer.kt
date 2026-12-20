package io.github.harshaggarwal18.nomi.data

import android.content.Context
import android.util.Log
import com.google.common.util.concurrent.ListenableFuture
import com.google.mlkit.genai.common.DownloadCallback
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.summarization.Summarization
import com.google.mlkit.genai.summarization.SummarizationRequest
import com.google.mlkit.genai.summarization.SummarizerOptions
import io.github.harshaggarwal18.nomi.core.Summary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Writes a short summary of [text], or returns null. May be slow; never called on the main thread's critical path. */
fun interface SummaryMaker {
    suspend fun summarize(text: String): String?
}

/** What the phone can do, shown in settings. */
enum class AiStatus { CHECKING, GEMINI, READY, DOWNLOADING, NOT_ON_THIS_PHONE }

/**
 * Summaries of long thoughts, written on the phone.
 *
 * On phones with Google's on-device AI (Gemini Nano, through ML Kit), it writes the summary.
 * Nothing is sent to a server to do it. On other phones, Nomi only tidies your words
 * (see [Summary.tidy]). Either way [Summary.pick] checks the result before it is kept, and the
 * full words always stay.
 */
class Summaries(
    private val context: Context,
    private val repo: ThoughtRepository,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    /** Tests pass their own; the app uses the phone's AI. */
    private val ai: SummaryMaker = OnDeviceAi(context),
    /** Gemini with the person's own key, when one is set. Never used for private thoughts. */
    private val cloud: () -> SummaryMaker? = { null },
) {
    private val oneAtATime = Mutex()

    /** Summarizes thought [id] in the background, if it is long enough and summaries are on. */
    fun request(id: Long, text: String) {
        if (!settings.current.summaries || !Summary.worthIt(text)) return
        scope.launch {
            runCatching {
                oneAtATime.withLock {
                    val private = repo.get(id)?.isPrivate == true
                    val gemini = if (private) null else cloud()
                    var fromAi: String? = null
                    if (gemini != null) {
                        try {
                            fromAi = withTimeoutOrNull(25_000) { gemini.summarize(text) }
                        } catch (e: java.io.IOException) {
                            // No internet or the free limit for now: leave it unsummarized and try again later.
                            Log.w("Nomi", "Gemini summary not made yet", e)
                            synchronized(tried) { tried.remove(id to text) }
                            return@withLock
                        }
                    }
                    if (fromAi == null) fromAi = withTimeoutOrNull(20_000) { runCatching { ai.summarize(text) }.getOrNull() }
                    repo.setSummary(id, text.trim(), Summary.pick(text, fromAi))
                }
            }.onFailure { Log.w("Nomi", "Summary failed", it) }
        }
    }

    private val tried = HashSet<Pair<Long, String>>()

    /**
     * Keeps every long thought summarized, however it was added (typed, spoken, shared, edited
     * or restored), including ones from before this version. Each wording is tried once.
     */
    fun watch() {
        scope.launch {
            repo.live.collect { list ->
                if (!settings.current.summaries) return@collect
                list.filter { it.summary == null && !it.waitingForWords && Summary.worthIt(it.text) && synchronized(tried) { tried.add(it.id to it.text) } }
                    .forEach { request(it.id, it.text) }
            }
        }
    }

    /** Summarizes [text] now, for tests and for the voice screen. */
    suspend fun make(text: String): String? {
        if (!Summary.worthIt(text)) return null
        val fromAi = withTimeoutOrNull(20_000) { runCatching { ai.summarize(text) }.getOrNull() }
        return Summary.pick(text, fromAi)
    }

    suspend fun status(): AiStatus = if (cloud() != null) AiStatus.GEMINI else (ai as? OnDeviceAi)?.status() ?: AiStatus.READY

    /** Tries again every long thought without a summary (after a key is added, or back online). */
    fun retryAll() {
        synchronized(tried) { tried.clear() }
        scope.launch {
            if (!settings.current.summaries) return@launch
            repo.live.first().filter { it.summary == null && !it.waitingForWords && Summary.worthIt(it.text) && synchronized(tried) { tried.add(it.id to it.text) } }
                .forEach { request(it.id, it.text) }
        }
    }
}

/** Google's on-device summarizer. Every call fails quietly to null on phones without it. */
class OnDeviceAi(private val context: Context) : SummaryMaker {
    private var askedForDownload = false

    private fun client(text: String) = Summarization.getClient(
        SummarizerOptions.builder(context)
            .setInputType(SummarizerOptions.InputType.ARTICLE)
            // One line for most thoughts; two for long ones.
            .setOutputType(if (text.length > 320) SummarizerOptions.OutputType.TWO_BULLETS else SummarizerOptions.OutputType.ONE_BULLET)
            .setLanguage(SummarizerOptions.Language.ENGLISH)
            .setLongInputAutoTruncationEnabled(true)
            .build()
    )

    suspend fun status(): AiStatus = runCatching {
        val c = client("")
        try {
            when (c.checkFeatureStatus().await()) {
                FeatureStatus.AVAILABLE -> AiStatus.READY
                FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> AiStatus.DOWNLOADING
                else -> AiStatus.NOT_ON_THIS_PHONE
            }
        } finally {
            c.close()
        }
    }.getOrDefault(AiStatus.NOT_ON_THIS_PHONE)

    override suspend fun summarize(text: String): String? {
        val c = client(text)
        var keepOpen = false
        try {
            return when (c.checkFeatureStatus().await()) {
                FeatureStatus.AVAILABLE -> c.runInference(SummarizationRequest.builder(text.trim()).build()).await().summary
                FeatureStatus.DOWNLOADABLE -> {
                    // The phone fetches the model itself (through Google's AI service), once.
                    // Until it is ready, Nomi tidies instead.
                    if (!askedForDownload) {
                        askedForDownload = true
                        keepOpen = true // closing the client would stop the download
                        c.downloadFeature(object : DownloadCallback {
                            override fun onDownloadStarted(bytesToDownload: Long) = Unit
                            override fun onDownloadProgress(totalBytesDownloaded: Long) = Unit
                            override fun onDownloadCompleted() = c.close()
                            override fun onDownloadFailed(e: GenAiException) {
                                askedForDownload = false
                                c.close()
                            }
                        })
                    }
                    null
                }
                else -> null
            }
        } finally {
            if (!keepOpen) c.close()
        }
    }
}

private val direct = Executor { it.run() }

private suspend fun <T> ListenableFuture<T>.await(): T = suspendCancellableCoroutine { cont ->
    addListener({
        try {
            cont.resume(get())
        } catch (e: java.util.concurrent.ExecutionException) {
            cont.resumeWithException(e.cause ?: e)
        } catch (e: Throwable) {
            cont.resumeWithException(e)
        }
    }, direct)
    cont.invokeOnCancellation { cancel(true) }
}
