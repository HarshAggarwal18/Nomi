package io.github.harshaggarwal18.nomi.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.harshaggarwal18.nomi.core.Motion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ListView { SIMPLE, DETAILED }
enum class BubbleSize(val dp: Int) { S(56), M(64), L(72) }

data class NomiSettings(
    val onboarded: Boolean = false,
    val bubbleOn: Boolean = false,
    val listView: ListView = ListView.SIMPLE,
    val captureView: ListView = ListView.SIMPLE,
    val bubbleSize: BubbleSize = BubbleSize.M,
    val motion: Motion = Motion.CALM,
    val followBatterySaver: Boolean = true,
)

/** App settings in SharedPreferences, exposed as a [StateFlow] so screens update live. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("nomi_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<NomiSettings> = _state.asStateFlow()

    // Kept as a field: SharedPreferences holds listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _state.value = read() }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    val current: NomiSettings get() = _state.value

    fun update(change: (NomiSettings) -> NomiSettings) {
        val next = change(read())
        prefs.edit {
            putBoolean("onboarded", next.onboarded)
            putBoolean("bubbleOn", next.bubbleOn)
            putString("listView", next.listView.name)
            putString("captureView", next.captureView.name)
            putString("bubbleSize", next.bubbleSize.name)
            putString("motion", next.motion.name)
            putBoolean("followBatterySaver", next.followBatterySaver)
        }
        _state.value = next
    }

    /** Where the bubble was left, in screen pixels. -1 means "not placed yet". */
    var bubbleX: Int
        get() = prefs.getInt("bubbleX", -1)
        set(v) = prefs.edit { putInt("bubbleX", v) }
    var bubbleY: Int
        get() = prefs.getInt("bubbleY", -1)
        set(v) = prefs.edit { putInt("bubbleY", v) }

    private fun read() = NomiSettings(
        onboarded = prefs.getBoolean("onboarded", false),
        bubbleOn = prefs.getBoolean("bubbleOn", false),
        listView = enumOr(prefs.getString("listView", null), ListView.SIMPLE),
        captureView = enumOr(prefs.getString("captureView", null), ListView.SIMPLE),
        bubbleSize = enumOr(prefs.getString("bubbleSize", null), BubbleSize.M),
        motion = enumOr(prefs.getString("motion", null), Motion.CALM),
        followBatterySaver = prefs.getBoolean("followBatterySaver", true),
    )

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}

/**
 * The unfinished quick-add text. Saved as you type, so closing the box, switching apps
 * or a crash never loses a word.
 */
class DraftStore(context: Context) {
    private val prefs = context.getSharedPreferences("nomi_draft", Context.MODE_PRIVATE)
    private val _text = MutableStateFlow(prefs.getString("text", "") ?: "")
    val text: StateFlow<String> = _text.asStateFlow()

    fun save(text: String) {
        _text.value = text
        prefs.edit { putString("text", text) }
    }

    fun clear() = save("")
}
