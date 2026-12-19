package io.github.harshaggarwal18.nomi

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.harshaggarwal18.nomi.core.Flavour
import io.github.harshaggarwal18.nomi.core.Kind
import io.github.harshaggarwal18.nomi.core.MoneyWay
import io.github.harshaggarwal18.nomi.core.ShareCodec
import io.github.harshaggarwal18.nomi.core.SharedThought
import io.github.harshaggarwal18.nomi.data.AppIcon
import io.github.harshaggarwal18.nomi.data.Avatar
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.main.LauncherIcons
import io.github.harshaggarwal18.nomi.main.Access
import io.github.harshaggarwal18.nomi.main.AccessActions
import io.github.harshaggarwal18.nomi.main.Home
import io.github.harshaggarwal18.nomi.panel.PanelRoot
import io.github.harshaggarwal18.nomi.panel.PanelScreen
import io.github.harshaggarwal18.nomi.panel.PrivateAccess
import io.github.harshaggarwal18.nomi.panel.Voice
import io.github.harshaggarwal18.nomi.ui.NomiArt
import io.github.harshaggarwal18.nomi.ui.NomiTheme
import io.github.harshaggarwal18.nomi.ui.Palette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The whole panel as Nomi shows it (big Nomi on top, sheet sized to your thumb), drawn with
 * real data in the database. Also checks the parts of v0.3 that keep data safe: the backup
 * file brings everything back after a reinstall, and the Money lock hides the sums.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PanelTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NomiApp
    private val graph get() = app.graph
    private val now = LocalDateTime.now().withSecond(0).withNano(0)

    private val locked = PrivateAccess(unlocked = false, available = true, unlock = {}, lock = {})
    private val unlocked = PrivateAccess(unlocked = true, available = true, unlock = { it() }, lock = {})

    @Before
    fun setUp(): Unit = runBlocking {
        graph.drafts.clear()
        withContext(Dispatchers.IO) { graph.db.clearAllTables() }
        graph.settings.update { it.copy(listView = ListView.SIMPLE, moneyLocked = false, panelHeight = 0.7f, panelWidth = 1f) }
        val today = now.toLocalDate()
        graph.repo.add("Call Mom about the train tickets for the holidays", Kind.TASK, Flavour.CALL, now.minusHours(20))
        graph.repo.add("Submit DBMS assignment: ER diagram and normalisation up to 3NF", Kind.TASK, Flavour.STUDY, now.plusHours(5))
        graph.repo.add("Buy milk, bread and printer paper", Kind.TASK, Flavour.SHOPPING, null)
        graph.repo.add("Order the blue notebook for Riya's birthday", Kind.TASK, Flavour.SHOPPING, now.plusDays(2), isPrivate = true)
        graph.repo.add("Idea: Nomi hums a little tune when the day is done", Kind.NOTE, null, null)
        graph.money.add("Riya", 45000, MoneyWay.GAVE, today.minusDays(3), "Concert tickets")
        graph.money.add("Riya", 15000, MoneyWay.GOT, today.minusDays(1), "Paid back part")
        graph.money.add("Aman", 120000, MoneyWay.GOT, today.minusDays(6), "Borrowed for the hostel deposit")
        graph.money.add("Kabir", 8000, MoneyWay.GAVE, today, "Lunch")
        Unit
    }

    @After
    fun tearDown() {
        graph.settings.update { it.copy(backupFolder = null, backupFile = null, moneyLocked = false, avatar = Avatar.CLASSIC, outfit = 0, bubbleBackdrop = false) }
    }

    @Test
    fun bigNomiOnTop() = panel("16_panel_big_nomi", PanelScreen.List())

    @Test
    fun quickNote() {
        graph.drafts.save("Ask the librarian if the OS book is back")
        panel("17_quick_note", PanelScreen.Note(from = "Chrome"))
    }

    @Test
    fun moneyHome() = panel("18_money", PanelScreen.Money, private = unlocked)

    @Test
    fun moneyPerson() = panel("19_money_person", PanelScreen.MoneyPerson("Riya"), private = unlocked)

    @Test
    fun moneyAdd() = panel("20_money_add", PanelScreen.MoneyEdit(person = "Riya"), private = unlocked)

    @Test
    fun moneyLocked() {
        graph.settings.update { it.copy(moneyLocked = true) }
        panel("21_money_locked", PanelScreen.Money, private = locked)
        compose.onNodeWithText("Money is locked").assertExists()
        assertTrue("no sums while locked", compose.onAllNodesWithText("You owe").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun incomingLink() {
        val payload = ShareCodec.encode(
            listOf(
                SharedThought("Bring the lab record and the blue pens", Kind.TASK, Flavour.STUDY, now.plusDays(1).withHour(9).withMinute(0)),
                SharedThought("Trek plan: leave at 6, carry water", Kind.NOTE, null, null),
            ),
            withTimes = true,
        )
        panel("22_incoming_link", PanelScreen.Incoming(payload))
    }

    @Test
    fun fitToThumb() = panel("23_fit_to_thumb", PanelScreen.Resize)

    @Test
    fun holdAndLetGoPicks() {
        panel(null, PanelScreen.List())
        compose.onNodeWithText("Buy milk, bread and printer paper").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/24_pick_to_share.png")
        compose.onNodeWithText("1 selected").assertExists()
    }

    @Test
    fun dragDownToPutOff() {
        panel(null, PanelScreen.List())
        compose.onNodeWithText("Buy milk, bread and printer paper").performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(Offset(0f, 60f))
            advanceEventTime(50)
            moveBy(Offset(0f, 300f))
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/25_drag_to_put_off.png")
        compose.onNodeWithText("Put it off?").assertExists()
    }

    /** Hold a task, drag it up and drop it on the big Nomi: it's done. */
    @Test
    fun dropOnNomiFinishesTheTask() {
        panel(null, PanelScreen.List())
        val row = compose.onNodeWithText("Buy milk, bread and printer paper").fetchSemanticsNode().boundsInRoot.center
        val cloud = compose.onNodeWithContentDescription("Nomi").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            down(row)
            advanceEventTime(800)
            val steps = 12
            for (i in 1..steps) {
                moveTo(row + (cloud - row) * (i / steps.toFloat()))
                advanceEventTime(16)
            }
            up()
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Nom! Done", substring = true).fetchSemanticsNodes().isNotEmpty() }
        val milk = runBlocking { graph.repo.live.first() }.single { it.text.startsWith("Buy milk") }
        assertTrue("dropped on Nomi means done", milk.isDone)
    }

    /** Hold a task, drag it down onto "Tomorrow": the reminder moves to tomorrow 9 AM. */
    @Test
    fun dropOnTomorrowPutsItOff() {
        panel(null, PanelScreen.List())
        val row = compose.onNodeWithText("Buy milk, bread and printer paper").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            down(row)
            advanceEventTime(800)
            moveBy(Offset(0f, 40f))
            advanceEventTime(16)
        }
        compose.waitForIdle()
        val tile = compose.onNodeWithText("Tomorrow").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            val from = row + Offset(0f, 40f)
            for (i in 1..12) {
                moveTo(from + (tile - from) * (i / 12f))
                advanceEventTime(16)
            }
            up()
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) {
            runBlocking { graph.repo.live.first() }.single { it.text.startsWith("Buy milk") }.remindAt != null
        }
        val milk = runBlocking { graph.repo.live.first() }.single { it.text.startsWith("Buy milk") }
        assertEquals(now.toLocalDate().plusDays(1).atTime(9, 0), milk.remindAt)
        assertFalse(milk.isDone)
    }

    @Test
    fun homeHowToUse() {
        compose.setContent {
            NomiTheme { Home(Access(overlay = true, notifications = true, exactAlarms = true, batteryFree = true), AccessActions({}, {}, {}, {}, {}, {}, {}, {}, {})) }
        }
        compose.onNodeWithText("How to use").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/26_home_how_to_use.png")
        compose.onNodeWithText("Back up to Google Drive").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/27_home_backup.png")
    }

    /** Poni: her pictures on the list and the big cloud, and the whole sheet in her pinks. */
    @Test
    fun poniPanel() {
        graph.settings.update { it.copy(avatar = Avatar.PONI, outfit = 5) }
        panel("28_poni_panel", PanelScreen.List())
    }

    @Test
    fun nomiPanel() {
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = 4) }
        panel("29_nomi_panel", PanelScreen.List())
    }

    @Test
    fun poniMoney() {
        graph.settings.update { it.copy(avatar = Avatar.PONI) }
        panel("30_poni_money", PanelScreen.Money, private = unlocked)
    }

    @Test
    fun homeYourBuddy() {
        graph.settings.update { it.copy(avatar = Avatar.PONI, outfit = 3, bubbleBackdrop = true) }
        compose.setContent {
            NomiTheme { Home(Access(overlay = true, notifications = true, exactAlarms = true, batteryFree = true), AccessActions({}, {}, {}, {}, {}, {}, {}, {}, {})) }
        }
        compose.onNodeWithText("Shadow under Poni").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/31_home_your_buddy_poni.png")
    }

    /** Changing the buddy reaches the pictures and colours before any screen hears of it. */
    @Test
    fun buddyChangesArtAndColours() {
        graph.settings.update { it.copy(avatar = Avatar.PONI, outfit = 2) }
        assertEquals(Avatar.PONI, NomiArt.avatar)
        assertEquals("Poni", NomiArt.name)
        assertTrue(Palette.current === Palette.pink)
        assertEquals(NomiArt.poni.outfits[1].picture, NomiArt.portrait)

        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = 0) }
        assertTrue(Palette.current === Palette.sky)
        assertEquals(NomiArt.nomi.happy, NomiArt.portrait)
        // An outfit number the buddy doesn't have means no outfit, not a crash.
        graph.settings.update { it.copy(avatar = Avatar.PONI, outfit = 12) }
        assertEquals(NomiArt.poni.happy, NomiArt.portrait)
    }

    /** Every buddy has a picture for every flavour and a still for every moment. */
    @Test
    fun everyBuddyHasEveryPicture() {
        for (set in listOf(NomiArt.classic, NomiArt.nomi, NomiArt.poni)) {
            Flavour.entries.forEach { assertTrue("${it.name} missing", set.flavours.containsKey(it)) }
        }
        listOf(NomiArt.nomi, NomiArt.poni).forEach { set ->
            io.github.harshaggarwal18.nomi.core.Moment.entries.forEach { assertTrue("${it.name} missing", set.animations.containsKey(it)) }
        }
    }

    /** One home-screen icon at a time: the chosen one is switched on before the others go off. */
    @Test
    fun appIconSwitchesLauncherAlias() {
        val pm = app.packageManager
        fun state(name: String) = pm.getComponentEnabledSetting(android.content.ComponentName(app, "io.github.harshaggarwal18.nomi.main.$name"))
        LauncherIcons.apply(app, AppIcon.PONI)
        assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state("LauncherPoni"))
        assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state("MainActivity"))
        LauncherIcons.apply(app, AppIcon.CLASSIC)
        assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state("MainActivity"))
        assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state("LauncherPoni"))
        assertEquals(AppIcon.NOMI, graph.settings.current.copy(avatar = Avatar.NOMI, appIcon = AppIcon.MATCH).launcherIcon)
    }

    /** "Back up to Google Drive" keeps one file up to date; here, a plain file stands in for Drive's. */
    @Test
    fun backupKeepsOneFileUpToDate(): Unit = runBlocking {
        val file = File(app.cacheDir, "drive-stand-in.json")
        file.writeText("old")
        graph.settings.update { it.copy(backupFile = Uri.fromFile(file).toString(), backupFolder = null) }
        assertTrue(graph.backup.writeNow(force = true))
        val written = file.readText()
        assertTrue(written.contains("Submit DBMS assignment"))
        assertFalse(written.contains("old"))
        // Settings name Drive's files by place, not by their long document id.
        assertEquals("Google Drive", graph.backup.fileName("content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3Dencoded%3Dabc"))
    }

    /** A reinstall wipes the database; the backup file brings every thought and money entry back. */
    @Test
    fun backupRestoresEverythingAfterAWipe(): Unit = runBlocking {
        val file = File(app.cacheDir, "Nomi backup.json")
        file.writeText(graph.backup.json(includePrivate = true))
        val before = graph.repo.live.first().map { it.text }.sorted()
        val moneyBefore = graph.money.entries.first().map { it.person to it.amountMinor }.sortedBy { it.toString() }

        withContext(Dispatchers.IO) { graph.db.clearAllTables() } // what uninstalling does
        assertTrue(graph.repo.live.first().isEmpty())

        val result = graph.backup.restore(Uri.fromFile(file))
        assertEquals(5, result.thoughts)
        assertEquals(4, result.money)
        assertEquals(before, graph.repo.live.first().map { it.text }.sorted())
        assertEquals(moneyBefore, graph.money.entries.first().map { it.person to it.amountMinor }.sortedBy { it.toString() })
        assertTrue("private stays private", graph.repo.live.first().single { it.text.startsWith("Order the blue") }.isPrivate)

        // Restoring the same file twice adds nothing twice.
        val again = graph.backup.restore(Uri.fromFile(file))
        assertEquals(0, again.thoughts + again.money)
    }

    @Test
    fun backupCanLeavePrivateThoughtsOut(): Unit = runBlocking {
        val json = graph.backup.json(includePrivate = false)
        assertFalse(json.contains("blue notebook"))
        assertTrue(json.contains("printer paper"))
    }

    @Test(expected = Exception::class)
    fun restoreRefusesOtherFiles(): Unit = runBlocking {
        val file = File(app.cacheDir, "not-nomi.json").apply { writeText("""{"app":"Other","thoughts":[]}""") }
        graph.backup.restore(Uri.fromFile(file))
        Unit
    }

    private fun panel(name: String?, screen: PanelScreen, private: PrivateAccess = locked) {
        val voice = Voice(app)
        compose.setContent {
            var current by androidx.compose.runtime.remember { mutableStateOf(screen) }
            NomiTheme {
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
                    PanelRoot(
                        screen = current,
                        onNavigate = { current = it },
                        onClose = {},
                        closeSignal = 0,
                        private = private,
                        voice = voice,
                        onStartVoice = {},
                        closeAfterSave = false,
                    )
                }
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        if (name != null) compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
