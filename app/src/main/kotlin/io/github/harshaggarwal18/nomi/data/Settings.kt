package io.github.harshaggarwal18.nomi.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.harshaggarwal18.nomi.core.Motion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ListView { SIMPLE, DETAILED }

/** The hand that holds the phone: Nomi starts on that side, and the composer's buttons sit under that thumb. */
enum class Hand { RIGHT, LEFT }

/** What a single tap on Nomi does. */
enum class TapAction { LIST, TYPE }
enum class BubbleSize(val dp: Int) { S(56), M(64), L(72) }

data class NomiSettings(
    val onboarded: Boolean = false,
    val bubbleOn: Boolean = false,
    val listView: ListView = ListView.SIMPLE,
    val hand: Hand = Hand.RIGHT,
    val tapAction: TapAction = TapAction.LIST,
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
            putString("hand", next.hand.name)
            putString("tapAction", next.tapAction.name)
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
        hand = enumOr(prefs.getString("hand", null), Hand.RIGHT),
        tapAction = enumOr(prefs.getString("tapAction", null), TapAction.LIST),
        bubbleSize = enumOr(prefs.getString("bubbleSize", null), BubbleSize.M),
        motion = enumOr(prefs.getString("motion", null), Motion.CALM),
        followBatterySaver = prefs.getBoolean("followBatterySaver", true),
    )

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}

/**
 * The unfinished thought in the typing box. Saved as you type, so closing the panel, switching
 * apps or a crash never loses a word. A private draft is only shown again after unlocking.
 */
class DraftStore(context: Context) {
    private val prefs = context.getSharedPreferences("nomi_draft", Context.MODE_PRIVATE)
    private val _text = MutableStateFlow(prefs.getString("text", "") ?: "")
    val text: StateFlow<String> = _text.asStateFlow()
    val isPrivate: Boolean get() = prefs.getBoolean("private", false)
    /** The draft right now, for reading once when the typing box opens. */
    val current: String get() = _text.value

    fun save(text: String, isPrivate: Boolean = false) {
        _text.value = text
        prefs.edit {
            putString("text", text)
            putBoolean("private", isPrivate && text.isNotEmpty())
        }
    }

    fun clear() = save("")
}
