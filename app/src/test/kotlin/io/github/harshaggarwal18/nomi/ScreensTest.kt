package io.github.harshaggarwal18.nomi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.Thought
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.main.Access
import io.github.harshaggarwal18.nomi.main.AccessActions
import io.github.harshaggarwal18.nomi.main.Home
import io.github.harshaggarwal18.nomi.main.Onboarding
import io.github.harshaggarwal18.nomi.panel.CapturePanel
import io.github.harshaggarwal18.nomi.panel.ItemPanel
import io.github.harshaggarwal18.nomi.panel.ListPanel
import io.github.harshaggarwal18.nomi.panel.PanelEnv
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
        Thought(4, "Pay the hostel mess fees", flavour = Flavour.MONEY,
            remindAt = now.plusDays(3).withHour(9).withMinute(0), createdAt = now.minusHours(1)),
        Thought(5, "Evening run, 3 km around the campus loop", flavour = Flavour.EXERCISE, createdAt = now.minusMinutes(40)),
        Thought(6, "Idea: Nomi could hum a little tune when everything for the day is done. Maybe a sparkle too.", kind = Kind.NOTE,
            createdAt = now.minusMinutes(20)),
        Thought(7, "Book a dentist appointment", createdAt = now.minusDays(1), doneAt = now.withHour(9).withMinute(10)),
    )

    private val env = PanelEnv(now = now, use24h = false, thoughts = sample)

    private val graph get() = (RuntimeEnvironment.getApplication() as NomiApp).graph

    private val noActions = AccessActions({}, {}, {}, {}, {}, {}, {}, {}, {})

    @Before
    fun clearDraft() {
        graph.drafts.clear()
    }

    @Test
    fun listSimple() = shot("01_list_simple") {
        OverApp { ListPanel(env, ListView.SIMPLE, {}, {}, {}, { _, _ -> }, {}) }
    }

    @Test
    fun listDetailed() = shot("02_list_detailed") {
        OverApp { ListPanel(env, ListView.DETAILED, {}, {}, {}, { _, _ -> }, {}) }
    }

    @Test
    fun captureSimple() {
        graph.drafts.save("Call the bank tomorrow morning about the new card")
        shot("03_capture_simple") {
            OverApp { CapturePanel(env, detailed = false, editId = null, onExpand = {}, onDone = {}) }
        }
    }

    @Test
    fun captureDetailed() {
        graph.drafts.save("Revise OS scheduling notes before Friday's quiz")
        shot("04_capture_detailed") {
            OverApp { CapturePanel(env, detailed = true, editId = null, onExpand = {}, onDone = {}) }
        }
    }

    @Test
    fun item() = shot("05_item") {
        OverApp { ItemPanel(env, id = 2, onBack = {}, onEdit = {}, onDeleted = {}) }
    }

    @Test
    fun listEmpty() = shot("06_list_empty") {
        OverApp { ListPanel(PanelEnv(now, false, emptyList()), ListView.SIMPLE, {}, {}, {}, { _, _ -> }, {}) }
    }

    @Test
    fun onboarding() {
        compose.setContent {
            NomiTheme { Onboarding(Access(false, false, false, false), onPickView = {}, actions = noActions, onFinish = {}) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/07_welcome.png")
        compose.onNodeWithText("Let's go").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/08_choose_view.png")
        compose.onNodeWithText("Next").performClick()
        compose.onRoot().captureRoboImage("src/test/screenshots/09_permissions.png")
    }

    @Test
    fun home() = shot("10_home") {
        Home(Access(overlay = true, notifications = true, exactAlarms = true, batteryFree = false), noActions)
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { NomiTheme(content) }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}

/**
 * The panel as it really appears: another app dimmed behind, Nomi parked at the top right,
 * and the panel hanging below it.
 */
@Composable
private fun OverApp(panel: @Composable BoxScope.() -> Unit) {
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
        NomiPicture(NomiArt.faceHappy, 64.dp, Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 10.dp))
        Box(
            Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 84.dp, bottom = 12.dp),
            content = panel,
        )
    }
}
