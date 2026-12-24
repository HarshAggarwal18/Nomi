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

/** Who floats on screen. Classic is the original cloud; Nomi and Poni come with outfits. */
enum class Avatar(val title: String) { CLASSIC("Classic"), NOMI("Nomi"), PONI("Poni") }

/** The launcher icon. [MATCH] follows the chosen avatar. */
enum class AppIcon(val title: String) { MATCH("Match my avatar"), CLASSIC("Classic"), NOMI("Nomi"), PONI("Poni") }

/** When finished tasks leave the list for Recently deleted (where they wait 30 days). */
enum class ClearDone(val title: String, val after: java.time.Duration?) {
    NOW("Right away", java.time.Duration.ZERO),
    DAY("After a day", java.time.Duration.ofDays(1)),
    WEEK("After a week", java.time.Duration.ofDays(7)),
    NEVER("Never", null),
}

data class NomiSettings(
    val onboarded: Boolean = false,
    val bubbleOn: Boolean = false,
    val listView: ListView = ListView.SIMPLE,
    val hand: Hand = Hand.RIGHT,
    val tapAction: TapAction = TapAction.LIST,
    val bubbleSize: BubbleSize = BubbleSize.M,
    val motion: Motion = Motion.CALM,
    val followBatterySaver: Boolean = true,
    /** Share of the screen's height the open panel takes, from [PANEL_HEIGHT_MIN] to [PANEL_HEIGHT_MAX]. */
    val panelHeight: Float = 0.7f,
    /** Share of the screen's width; below 1 the panel hugs the [hand] side, for big phones. */
    val panelWidth: Float = 1f,
    /** Money opens only after fingerprint, face or screen lock. */
    val moneyLocked: Boolean = false,
    /** A folder the person picked (a tree URI) where Nomi keeps "Nomi backup.json" up to date. */
    val backupFolder: String? = null,
    /** Whether private thoughts go into the backup file. The file is not encrypted. */
    val backupPrivate: Boolean = true,
    /** One backup file the person created, for example in Google Drive, kept up to date. */
    val backupFile: String? = null,
    val avatar: Avatar = Avatar.CLASSIC,
    /** The outfit for [avatar]: 0 is none. */
    val outfit: Int = 0,
    val appIcon: AppIcon = AppIcon.MATCH,
    /** A soft shadow under the floating Nomi. */
    val bubbleShadow: Boolean = true,
    /** Little sounds for saving, ticking off, money and the rest (quiet on silent or vibrate). */
    val sounds: Boolean = true,
    /** A round, icon-style background behind the floating buddy. */
    val bubbleBackdrop: Boolean = false,
    /** While a picture of your own is worn, the whole app takes its colours from it. */
    val themeFromPicture: Boolean = false,
    /** The Google account Nomi backs up to, shown as its email address. Null: not linked. */
    val googleAccount: String? = null,
    val clearDone: ClearDone = ClearDone.DAY,
    /** A one- or two-line summary over long thoughts, made on the phone. The full words are always kept. */
    val summaries: Boolean = true,
    /** Holding Nomi records a voice note (Gemini writes the words) instead of live speech-to-text. */
    val holdToRecord: Boolean = true,
) {
    /** The icon the launcher should show. */
    val launcherIcon: AppIcon get() = if (appIcon != AppIcon.MATCH) appIcon else when (avatar) {
        Avatar.CLASSIC -> AppIcon.CLASSIC
        Avatar.NOMI -> AppIcon.NOMI
        Avatar.PONI -> AppIcon.PONI
    }

    companion object {
        const val PANEL_HEIGHT_MIN = 0.35f
        const val PANEL_HEIGHT_MAX = 0.9f
        const val PANEL_WIDTH_MIN = 0.55f
        const val PANEL_WIDTH_MAX = 1f
    }
}

/** App settings in SharedPreferences, exposed as a [StateFlow] so screens update live. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("nomi_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<NomiSettings> = _state.asStateFlow()

    // Kept as a field: SharedPreferences holds listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> publish(read()) }

    private val watchers = mutableListOf<(NomiSettings) -> Unit>()

    /**
     * Runs [block] now and on every change, before anyone collecting [state] hears of it.
     * The avatar and colours use this, so a screen never redraws with the old ones.
     */
    fun watch(block: (NomiSettings) -> Unit) {
        watchers += block
        block(current)
    }

    private fun publish(next: NomiSettings) {
        watchers.forEach { it(next) }
        _state.value = next
    }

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
            putFloat("panelHeight", next.panelHeight.coerceIn(NomiSettings.PANEL_HEIGHT_MIN, NomiSettings.PANEL_HEIGHT_MAX))
            putFloat("panelWidth", next.panelWidth.coerceIn(NomiSettings.PANEL_WIDTH_MIN, NomiSettings.PANEL_WIDTH_MAX))
            putBoolean("moneyLocked", next.moneyLocked)
            putString("backupFolder", next.backupFolder)
            putBoolean("backupPrivate", next.backupPrivate)
            putString("backupFile", next.backupFile)
            putString("avatar", next.avatar.name)
            putInt("outfit", next.outfit.coerceAtLeast(0))
            putString("appIcon", next.appIcon.name)
            putBoolean("bubbleShadow", next.bubbleShadow)
            putBoolean("sounds", next.sounds)
            putString("clearDone", next.clearDone.name)
            putBoolean("summaries", next.summaries)
            putBoolean("holdToRecord", next.holdToRecord)
            putBoolean("bubbleBackdrop", next.bubbleBackdrop)
            putBoolean("themeFromPicture", next.themeFromPicture)
            putString("googleAccount", next.googleAccount)
        }
        publish(next)
    }

    /** Where the bubble was left, in screen pixels. -1 means "not placed yet". */
    var bubbleX: Int
        get() = prefs.getInt("bubbleX", -1)
        set(v) = prefs.edit { putInt("bubbleX", v) }
    var bubbleY: Int
        get() = prefs.getInt("bubbleY", -1)
        set(v) = prefs.edit { putInt("bubbleY", v) }

    /** Whether Nomi was pushed into the edge to peek: 0 no, -1 the left edge, 1 the right edge. */
    var dockedSide: Int
        get() = prefs.getInt("dockedSide", 0)
        set(v) = prefs.edit { putInt("dockedSide", v) }

    /** The "Nomi is resting at the edge" tip shows only once. */
    var dockTipShown: Boolean
        get() = prefs.getBoolean("dockTipShown", false)
        set(v) = prefs.edit { putBoolean("dockTipShown", v) }

    private fun read() = NomiSettings(
        onboarded = prefs.getBoolean("onboarded", false),
        bubbleOn = prefs.getBoolean("bubbleOn", false),
        listView = enumOr(prefs.getString("listView", null), ListView.SIMPLE),
        hand = enumOr(prefs.getString("hand", null), Hand.RIGHT),
        tapAction = enumOr(prefs.getString("tapAction", null), TapAction.LIST),
        bubbleSize = enumOr(prefs.getString("bubbleSize", null), BubbleSize.M),
        motion = enumOr(prefs.getString("motion", null), Motion.CALM),
        followBatterySaver = prefs.getBoolean("followBatterySaver", true),
        panelHeight = prefs.getFloat("panelHeight", 0.7f).coerceIn(NomiSettings.PANEL_HEIGHT_MIN, NomiSettings.PANEL_HEIGHT_MAX),
        panelWidth = prefs.getFloat("panelWidth", 1f).coerceIn(NomiSettings.PANEL_WIDTH_MIN, NomiSettings.PANEL_WIDTH_MAX),
        moneyLocked = prefs.getBoolean("moneyLocked", false),
        backupFolder = prefs.getString("backupFolder", null),
        backupPrivate = prefs.getBoolean("backupPrivate", true),
        backupFile = prefs.getString("backupFile", null),
        avatar = enumOr(prefs.getString("avatar", null), Avatar.CLASSIC),
        outfit = prefs.getInt("outfit", 0).coerceAtLeast(0),
        appIcon = enumOr(prefs.getString("appIcon", null), AppIcon.MATCH),
        bubbleShadow = prefs.getBoolean("bubbleShadow", true),
        sounds = prefs.getBoolean("sounds", true),
        bubbleBackdrop = prefs.getBoolean("bubbleBackdrop", false),
        themeFromPicture = prefs.getBoolean("themeFromPicture", false),
        googleAccount = prefs.getString("googleAccount", null),
        clearDone = enumOr(prefs.getString("clearDone", null), ClearDone.DAY),
        summaries = prefs.getBoolean("summaries", true),
        holdToRecord = prefs.getBoolean("holdToRecord", true),
    )

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback
}

/**
 * The unfinished thought in the typing box. Saved as you type, so closing the panel, switching
 * apps or a crash never loses a word. A private draft is only shown again after unlocking.
 */
class DraftStore(context: Context, private val vault: Vault? = null) {
    private val prefs = context.getSharedPreferences("nomi_draft", Context.MODE_PRIVATE)
    // Kept encrypted (from 0.8.0). A plain draft from before is read once, then saved encrypted.
    private val _text = MutableStateFlow(
        prefs.getString("sealed", null)?.let { vault?.open(it) }
            ?: prefs.getString("text", "").orEmpty()
    )
    val text: StateFlow<String> = _text.asStateFlow()
    val isPrivate: Boolean get() = prefs.getBoolean("private", false)
    /** The draft right now, for reading once when the typing box opens. */
    val current: String get() = _text.value

    fun save(text: String, isPrivate: Boolean = false) {
        _text.value = text
        prefs.edit {
            val v = vault
            if (v != null && text.isNotEmpty()) {
                putString("sealed", v.seal(text))
                remove("text")
            } else {
                remove("sealed")
                putString("text", if (v != null) "" else text)
            }
            putBoolean("private", isPrivate && text.isNotEmpty())
        }
    }

    fun clear() = save("")
}
