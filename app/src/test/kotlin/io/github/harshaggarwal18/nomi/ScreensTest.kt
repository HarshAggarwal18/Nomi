package io.github.harshaggarwal18.nomi

import android.content.ComponentName
import android.content.IntentFilter
import android.speech.RecognitionService
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.main.Access
import io.github.harshaggarwal18.nomi.main.AccessActions
import io.github.harshaggarwal18.nomi.main.Home
import io.github.harshaggarwal18.nomi.main.Onboarding
import io.github.harshaggarwal18.nomi.panel.Composer
import io.github.harshaggarwal18.nomi.panel.ItemPanel
import io.github.harshaggarwal18.nomi.panel.ListPanel
import io.github.harshaggarwal18.nomi.panel.PanelEnv
import io.github.harshaggarwal18.nomi.panel.PrivateAccess
import io.github.harshaggarwal18.nomi.panel.Voice
import io.github.harshaggarwal18.nomi.panel.VoicePanel
import io.github.harshaggarwal18.nomi.panel.VoiceState
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiPicture
import io.github.harshaggarwal18.nomi.ui.NomiTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Draws Nomi's real screens with sample thoughts and saves them as pictures in
 * app/src/test/screenshots. Record: ./gradlew recordRoborazziDebug
 * Compare with the saved pictures: ./gradlew verifyRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ScreensTest {

    @get:Rule
    val compose = createComposeRule()

    /** A fixed Friday morning, so "overdue" and "today" never change between runs. */
    private val now = LocalDateTime.of(2026, 12, 18, 10, 30)

    private val sample = listOf(
        Thought(1, "Call Mom about the train tickets for the holidays and ask if Papa needs anything from the city", flavour = Flavour.CALL,
            remindAt = now.minusDays(1).withHour(18).withMinute(0), createdAt = now.minusDays(2)),
        Thought(2, "Submit DBMS assignment: ER diagram and normalisation up to 3NF, upload the PDF on the portal", flavour = Flavour.STUDY,
            remindAt = now.withHour(17).withMinute(0), createdAt = now.minusDays(1)),
        Thought(3, "Buy milk, bread and printer paper", flavour = Flavour.SHOPPING,
            remindAt = now.withHour(19).withMinute(0), createdAt = now.minusHours(3)),
        Thought(8, "Order the blue notebook for Riya's birthday and hide it in the cupboard", flavour = Flavour.SHOPPING,
            remindAt = now.plusDays(2).withHour(20).withMinute(0), createdAt = now.minusHours(2), isPrivate = true),
        Thought(4, "Pay the hostel mess fees", flavour = Flavour.MONEY,
            remindAt = now.plusDays(3).withHour(9).withMinute(0), createdAt = now.minusHours(1)),
        Thought(5, "Evening run, 3 km around the campus loop", flavour = Flavour.EXERCISE, createdAt = now.minusMinutes(40)),
        Thought(6, "Idea: Nomi could hum a little tune when everything for the day is done. Maybe a sparkle too.", kind = Kind.NOTE,
            createdAt = now.minusMinutes(20)),
        Thought(9, "Things I want to say to Dad when we talk this weekend", kind = Kind.NOTE, createdAt = now.minusMinutes(10), isPrivate = true),
        Thought(7, "Book a dentist appointment", createdAt = now.minusDays(1), doneAt = now.withHour(9).withMinute(10)),
    )

    private val locked = PrivateAccess(unlocked = false, available = true, unlock = {}, lock = {})
    private val unlocked = PrivateAccess(unlocked = true, available = true, unlock = {}, lock = {})

    private fun env(private: PrivateAccess = locked, hand: Hand = Hand.RIGHT, thoughts: List<Thought> = sample) =
        PanelEnv(now = now, use24h = false, thoughts = thoughts, private = private, hand = hand)

    private val graph get() = (RuntimeEnvironment.getApplication() as NomiApp).graph

    private val noActions = AccessActions({}, {}, {}, {}, {}, {}, {}, {}, {})

    @Before
    fun setUp() {
        graph.drafts.clear()
        // Pretend the phone has a speech service, so the mic button shows.
        val app = RuntimeEnvironment.getApplication()
        val speech = ComponentName("com.example.speech", "com.example.speech.Service")
        shadowOf(app.packageManager).apply {
            addServiceIfNotPresent(speech)
            addIntentFilterForService(speech, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        }
    }

    @Test
    fun listSimple() = shot("01_list_simple") { Sheet { List(env(), ListView.SIMPLE) } }

    @Test
    fun listDetailed() = shot("02_list_detailed") { Sheet(color = Nomi.Mist) { List(env(), ListView.DETAILED) } }

    @Test
    fun listUnlocked() = shot("03_list_private_unlocked") { Sheet { List(env(private = unlocked), ListView.SIMPLE) } }

    @Test
    fun typing() {
        graph.drafts.save("Revise OS scheduling notes before Friday's quiz")
        shot("04_typing") { Sheet(keyboard = true) { List(env(), ListView.SIMPLE, keyboardUp = true) } }
        compose.onNodeWithText("Study task").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/05_typing_details.png")
    }

    @Test
    fun typingPrivate() {
        graph.drafts.save("Ask Riya's sister which colour she likes", isPrivate = true)
        shot("06_typing_private") { Sheet(keyboard = true) { List(env(private = unlocked), ListView.SIMPLE, keyboardUp = true) } }
    }

    @Test
    fun leftHand() = shot("07_list_left_hand") { Sheet { List(env(hand = Hand.LEFT), ListView.SIMPLE) } }

    @Test
    fun item() = shot("08_item") { Sheet(wrap = true) { ItemPanel(env(), id = 2, dragHandle = Modifier, onBack = {}, onEdit = {}, onDeleted = {}) } }

    @Test
    fun listEmpty() = shot("09_list_empty") { Sheet { List(env(thoughts = emptyList()), ListView.SIMPLE) } }

    @Test
    fun voiceListening() {
        val voice = Voice(RuntimeEnvironment.getApplication())
        voice.preview(VoiceState.Listening, partial = "Remind me to call the bank tomorrow at", level = 0.6f)
        shot("10_voice_listening") {
            Sheet(wrap = true, bubble = true) { VoicePanel(env(), voice, Modifier, onStart = {}, onEdit = {}, onType = {}, onDone = {}) }
        }
    }

    @Test
    fun voiceSaved() {
        val voice = Voice(RuntimeEnvironment.getApplication())
        // The first row saved in an empty database gets id 1.
        val heard = Thought(1, "Call the bank tomorrow at 11", flavour = Flavour.CALL, remindAt = now.plusDays(1).withHour(11).withMinute(0), createdAt = now)
        voice.preview(VoiceState.Heard("remind me to call the bank tomorrow at 11"))
        shot("11_voice_saved", wait = "Nom! Saved as a task.") {
            Sheet(wrap = true, bubble = true) { VoicePanel(env(thoughts = listOf(heard)), voice, Modifier, onStart = {}, onEdit = {}, onType = {}, onDone = {}) }
        }
    }

    @Test
    fun onboarding() {
        compose.setContent {
            NomiTheme { Onboarding(Access(false, false, false, false), onPickView = {}, onPickHand = {}, actions = noActions, onFinish = {}) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/12_welcome.png")
        compose.onNodeWithText("Let's go").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/13_make_it_yours.png")
        compose.onNodeWithText("Next").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/14_permissions.png")
    }

    @Test
    fun home() = shot("15_home") {
        Home(Access(overlay = true, notifications = true, exactAlarms = true, batteryFree = false), noActions)
    }

    @Composable
    private fun List(env: PanelEnv, view: ListView, keyboardUp: Boolean = false) {
        val voice = Voice(RuntimeEnvironment.getApplication())
        ListPanel(
            env = env,
            view = view,
            dragHandle = Modifier,
            keyboardUp = keyboardUp,
            onView = {},
            onOpen = {},
            onToggle = { _, _ -> },
            onDelete = {},
            onSettings = {},
            onClose = {},
            composer = {
                key(null) {
                    Composer(env, editId = null, autoFocus = false, voice = voice, onStartVoice = {}, onSaved = { _, _ -> }, onCancelEdit = {})
                }
            },
        )
    }

    private fun shot(name: String, wait: String? = null, content: @Composable () -> Unit) {
        compose.setContent { NomiTheme(content) }
        if (wait != null) {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(wait).fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}

/**
 * The panel as it really appears: another app dimmed behind, and the sheet rising from the
 * bottom. Nomi fades out while the sheet is up, except while it listens. [keyboard] leaves
 * room for the keyboard, which tests cannot draw.
 */
@Composable
private fun Sheet(
    color: Color = Nomi.White,
    wrap: Boolean = false,
    bubble: Boolean = false,
    keyboard: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color(0xFFF6F4F0))) {
        // A stand-in for whatever app was open underneath.
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(9) { i ->
                Box(
                    Modifier
                        .fillMaxWidth(if (i % 3 == 0) 0.6f else 1f)
                        .height(if (i % 3 == 0) 22.dp else 64.dp)
                        .background(Color(0xFFE3DED6), RoundedCornerShape(12.dp))
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Nomi.Scrim))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(if (wrap) Modifier else Modifier.fillMaxHeight(if (keyboard) 0.55f else 0.7f))
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(color)
            ) { content() }
            if (keyboard) {
                Box(
                    Modifier.fillMaxWidth().height(290.dp).background(Color(0xFFDDE1E6)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text("keyboard", color = Color(0xFF8A939E))
                }
            }
        }
        if (bubble) {
            NomiPicture(NomiArt.faceExcited, 64.dp, Modifier.align(Alignment.TopEnd).offset(y = 470.dp).padding(end = 6.dp))
        }
    }
}
