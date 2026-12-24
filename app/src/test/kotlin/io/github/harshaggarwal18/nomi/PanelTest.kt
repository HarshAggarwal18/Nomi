package io.github.harshaggarwal18.nomi

import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import io.github.harshaggarwal18.nomi.core.Ledger
import io.github.harshaggarwal18.nomi.core.RepeatEvery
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import io.github.harshaggarwal18.nomi.data.GoogleBackup
import io.github.harshaggarwal18.nomi.data.ListView
import io.github.harshaggarwal18.nomi.core.Http
import io.github.harshaggarwal18.nomi.core.HttpRequest
import io.github.harshaggarwal18.nomi.core.HttpResponse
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
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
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
        // Never the real internet: link previews come from a pretend web.
        graph.previews.fetcher = fakeWeb
        graph.drafts.clear()
        withContext(Dispatchers.IO) { graph.db.clearAllTables() }
        if (!graph.vault.hasBackupKey) graph.vault.setBackupPassword("test backup password")
        graph.settings.update { it.copy(listView = ListView.SIMPLE, moneyLocked = false, panelHeight = 0.7f, panelWidth = 1f, summaries = false) }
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
        graph.outfits.all.value.forEach { graph.outfits.delete(it.id) }
        graph.settings.update { it.copy(backupFolder = null, backupFile = null, moneyLocked = false, avatar = Avatar.CLASSIC, outfit = 0, bubbleBackdrop = false, googleAccount = null, themeFromPicture = false) }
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

    /** A panel shrunk for one hand draws its insides smaller too, instead of squeezing big words. */
    @Test
    fun smallPanelShrinksItsInsides() {
        graph.settings.update { it.copy(panelHeight = 0.45f, panelWidth = 0.6f) }
        panel("32_small_panel", PanelScreen.List())
        compose.onNodeWithText("Submit DBMS assignment", substring = true).assertExists()
    }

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
        compose.onNodeWithText("VOICE AND SUMMARIES").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/26_home_how_to_use.png")
        compose.onNodeWithText("MONEY").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/26b_home_how_to_use_more.png")
        compose.onNodeWithText("Link Google account").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/27_home_backup.png")
    }

    /** Check for updates: a newer release opens its APK straight away; the same version says so. */
    @Test
    fun updateButtonOpensTheNewestApk() {
        val apk = "https://github.com/HarshAggarwal18/Nomi/releases/download/v9.9.9/Nomi-v9.9.9.apk"
        val latest = "v9.9.9"
        graph.updates.fetcher = io.github.harshaggarwal18.nomi.core.Fetcher { url, _ ->
            assertEquals(io.github.harshaggarwal18.nomi.core.Updates.LATEST_API, url)
            val json = """{"tag_name":"$latest","prerelease":false,"draft":false,
                "html_url":"https://github.com/HarshAggarwal18/Nomi/releases/tag/$latest",
                "assets":[{"name":"Nomi-$latest.apk","browser_download_url":"$apk"}]}"""
            io.github.harshaggarwal18.nomi.core.Fetched(url, "application/json", json.toByteArray())
        }
        compose.setContent {
            NomiTheme { Home(Access(overlay = true, notifications = true, exactAlarms = true, batteryFree = true), AccessActions({}, {}, {}, {}, {}, {}, {}, {}, {})) }
        }
        compose.onNodeWithText("Check for updates").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Download version 9.9.9 again").fetchSemanticsNodes().isNotEmpty() }
        val opened = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
        assertEquals(android.content.Intent.ACTION_VIEW, opened.action)
        assertEquals(apk, opened.dataString)
        compose.onNodeWithText("Download version 9.9.9 again").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/28_update_found.png")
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
        assertTrue(Palette.current === Palette.blue)
        assertEquals(NomiArt.nomi.happy, NomiArt.portrait)
        // An outfit number the buddy doesn't have means no outfit, not a crash.
        graph.settings.update { it.copy(avatar = Avatar.PONI, outfit = 99) }
        assertEquals(NomiArt.poni.happy, NomiArt.portrait)
    }

    /**
     * The wardrobe keeps every Classic plus the newer outfits picked out for it. Outfits are saved
     * by a fixed number, so removing some never changes what a buddy is wearing.
     */
    @Test
    fun wardrobeHasEveryOutfitOnItsShelf() {
        assertEquals(17, NomiArt.nomi.outfits.size)
        assertEquals(18, NomiArt.poni.outfits.size)
        assertEquals((1..12).toList() + listOf(18, 29, 32, 33, 35), NomiArt.nomi.outfits.map { it.id })
        assertEquals((1..8).toList() + listOf(15, 19, 21, 24, 25, 26, 27, 28, 30, 31), NomiArt.poni.outfits.map { it.id })
        // Saved outfit numbers still mean the same outfit.
        assertEquals("UFO hat", NomiArt.nomi.outfits.first { it.id == 12 }.name)
        assertEquals("Angel halo", NomiArt.poni.outfits.first { it.id == 8 }.name)
        assertEquals("Kulhad chai", NomiArt.nomi.outfits.first { it.id == 32 }.name)
        assertEquals("Pahadi gulabi", NomiArt.poni.outfits.first { it.id == 28 }.name)
        for (set in listOf(NomiArt.nomi, NomiArt.poni)) {
            for (g in io.github.harshaggarwal18.nomi.ui.OutfitGroup.entries - io.github.harshaggarwal18.nomi.ui.OutfitGroup.MINE) {
                assertTrue(g.name, set.outfits.any { it.group == g })
            }
            assertEquals(set.outfits.size, set.outfits.map { it.picture }.toSet().size)
            assertTrue(set.outfits.none { it.group == io.github.harshaggarwal18.nomi.ui.OutfitGroup.MINE })
        }
        // A removed outfit number means no outfit, not a crash.
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = 20) }
        assertEquals(null, NomiArt.outfit)
        assertEquals(NomiArt.nomi.happy, NomiArt.portrait)
        // A Classic is worn: the wardrobe opens on Classic, the row resting on it.
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = 4) }
        home()
        assertEquals(2, compose.onAllNodesWithText("Pirate hat").fetchSemanticsNodes().size)
        compose.onNodeWithText("Surprise me").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/32_wardrobe_classic.png")
        // Others: tap Kulhad chai to wear it.
        compose.onAllNodesWithText("Others").filterToOne(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        compose.onNodeWithTag("outfit-row").performScrollToNode(hasContentDescription("Kulhad chai"))
        compose.onNodeWithContentDescription("Kulhad chai").performClick()
        compose.waitForIdle()
        assertEquals(32, graph.settings.current.outfit)
        compose.onNodeWithText("Surprise me").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/33_wardrobe_others.png")
        // Scrolling on: whatever comes to rest in the middle is put on.
        compose.onNodeWithTag("outfit-row").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertTrue("wore ${graph.settings.current.outfit}", graph.settings.current.outfit in listOf(33, 35))
        // Take off: back to no outfit.
        compose.onNodeWithText("Take off").performClick()
        compose.waitForIdle()
        assertEquals(0, graph.settings.current.outfit)
    }

    /**
     * A picture of your own: trimmed of its empty edges, stored encrypted, worn by the floating
     * buddy (only the buddy it was added for), resized, and deleted.
     */
    @Test
    fun customOutfitIsAddedWornResizedAndDeleted() = runBlocking {
        val outfits = graph.outfits
        // 300 x 240 with a 100 x 60 block in it: the rest is see-through.
        val picture = android.graphics.Bitmap.createBitmap(300, 240, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(picture).drawRect(50f, 40f, 150f, 100f, android.graphics.Paint().apply { color = 0xFFE0457B.toInt() })
        val item = withContext(Dispatchers.IO) { outfits.add(picture, Avatar.NOMI, "Spider cape") }
        assertTrue(item.id >= NomiArt.CUSTOM_FIRST)
        val kept = outfits.picture(item.id)!!
        assertEquals(100, kept.width)
        assertEquals(60, kept.height)
        // Encrypted on disk: not a readable PNG.
        val file = java.io.File(app.filesDir, "outfits/${item.id}.png.nomi")
        assertTrue(file.exists())
        assertFalse(file.readBytes().copyOfRange(1, 4).contentEquals("PNG".toByteArray()))

        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = item.id) }
        assertEquals("Spider cape", NomiArt.outfit?.name)
        assertEquals(NomiArt.CUSTOM, NomiArt.portrait)
        io.github.harshaggarwal18.nomi.core.RestingFace.entries.forEach { assertEquals(it.name, NomiArt.CUSTOM, NomiArt.resting(it)) }
        val before = NomiArt.customPicture!!
        assertEquals(io.github.harshaggarwal18.nomi.data.CustomOutfits.RENDER_PX, before.width)

        // Bigger: the worn picture is redrawn for the bubble.
        withContext(Dispatchers.IO) { outfits.update(item.copy(scale = 1.5f, dx = 0.1f)) }
        withTimeout(5_000) { while (graph.customLook.value?.picture === before) delay(10) }
        assertTrue(NomiArt.customPicture !== before)
        // Saved, encrypted, and read back by a fresh copy of the store.
        val again = io.github.harshaggarwal18.nomi.data.CustomOutfits(app, graph.vault).find(item.id)!!
        assertEquals(1.5f, again.scale, 0.001f)
        assertEquals(0.1f, again.dx, 0.001f)
        // Sizes are kept within limits.
        withContext(Dispatchers.IO) { outfits.update(item.copy(scale = 9f)) }
        assertEquals(io.github.harshaggarwal18.nomi.core.OutfitFit.MAX_SCALE, outfits.find(item.id)!!.scale, 0.001f)

        // Nomi's own outfit is not Poni's.
        graph.settings.update { it.copy(avatar = Avatar.PONI, outfit = item.id) }
        assertEquals(null, NomiArt.outfit)
        assertEquals(NomiArt.poni.happy, NomiArt.portrait)

        // A file picked from the phone: read, trimmed and named "My outfit" when its name says nothing.
        val png = java.io.File(app.cacheDir, "IMG_0042.png")
        png.outputStream().use { picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val fromFile = withContext(Dispatchers.IO) { outfits.add(android.net.Uri.fromFile(png), Avatar.PONI) }
        assertEquals(Avatar.PONI, fromFile.avatar)
        assertEquals(100, outfits.picture(fromFile.id)!!.width)

        // Not a picture: a clear message, nothing added.
        val text = java.io.File(app.cacheDir, "notes.png").apply { writeText("not a picture") }
        val count = outfits.all.value.size
        val problem = runCatching { withContext(Dispatchers.IO) { outfits.add(android.net.Uri.fromFile(text), Avatar.NOMI) } }.exceptionOrNull()
        assertTrue(problem is io.github.harshaggarwal18.nomi.data.CustomOutfits.Problem)
        assertEquals(count, outfits.all.value.size)

        withContext(Dispatchers.IO) {
            outfits.delete(item.id)
            outfits.delete(fromFile.id)
        }
        assertEquals(null, outfits.find(item.id))
        assertFalse(file.exists())
        assertEquals(null, outfits.look(Avatar.NOMI, item.id))
    }

    /**
     * A GIF of your own: kept whole and encrypted next to a still of its first frame (not trimmed,
     * so every frame lines up), worn like any outfit, opened ready to play, and deleted with it.
     */
    @Test
    fun gifOutfitIsKeptWornAndDeleted() = runBlocking {
        val outfits = graph.outfits
        val gifBytes = javaClass.getResourceAsStream("/outfit_dance.gif")!!.readBytes()
        val gif = java.io.File(app.cacheDir, "dancing ball.gif").apply { writeBytes(gifBytes) }
        val item = withContext(Dispatchers.IO) { outfits.add(android.net.Uri.fromFile(gif), Avatar.NOMI) }
        assertTrue(item.animated)
        assertEquals("My GIF", item.name) // a file link carries no name
        // The still is the whole first frame: 120 x 80, see-through edges kept.
        val still = outfits.picture(item.id)!!
        assertEquals(120, still.width)
        assertEquals(80, still.height)
        assertEquals(0, android.graphics.Color.alpha(still.getPixel(2, 2)))
        // The GIF itself is kept, encrypted.
        val anim = java.io.File(app.filesDir, "outfits/${item.id}.anim.nomi")
        assertTrue(anim.exists())
        assertFalse(anim.readBytes().copyOfRange(0, 4).contentEquals("GIF8".toByteArray()))
        assertTrue(graph.vault.openBytes(anim.readBytes()).contentEquals(gifBytes))
        // Read back by a fresh copy of the store: still a GIF.
        assertTrue(io.github.harshaggarwal18.nomi.data.CustomOutfits(app, graph.vault).find(item.id)!!.animated)

        // Worn: the art knows it moves, so a tap plays it.
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = item.id) }
        withTimeout(5_000) { while (graph.customLook.value?.id != item.id) delay(10) }
        assertEquals(item.id, NomiArt.customAnimation)
        // Opened ready to play, sized as set.
        val fitted = withContext(Dispatchers.IO) { outfits.animation(item.copy(scale = 1.2f)) }
        if (fitted != null) {
            assertEquals(1.2f, fitted.scale, 0.001f)
            assertTrue(fitted.animation != null)
        }
        // A still picture of your own doesn't play.
        val png = android.graphics.Bitmap.createBitmap(40, 40, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3366CC.toInt()) }
        val plain = withContext(Dispatchers.IO) { outfits.add(png, Avatar.NOMI, "Blue") }
        assertFalse(plain.animated)
        assertEquals(null, outfits.animation(plain))
        graph.settings.update { it.copy(outfit = plain.id) }
        withTimeout(5_000) { while (graph.customLook.value?.id != plain.id) delay(10) }
        assertEquals(null, NomiArt.customAnimation)

        // Too big a GIF: a clear message, nothing added. (Two frames, then 11 MB of padding.)
        val big = java.io.File(app.cacheDir, "huge.gif").apply { writeBytes(gifBytes + ByteArray(11 * 1024 * 1024)) }
        val count = outfits.all.value.size
        val problem = runCatching { withContext(Dispatchers.IO) { outfits.add(android.net.Uri.fromFile(big), Avatar.NOMI) } }.exceptionOrNull()
        assertTrue(problem is io.github.harshaggarwal18.nomi.data.CustomOutfits.Problem)
        assertTrue(problem!!.message!!.contains("10 MB"))
        assertEquals(count, outfits.all.value.size)

        withContext(Dispatchers.IO) {
            outfits.delete(item.id)
            outfits.delete(plain.id)
        }
        assertFalse(anim.exists())
        assertEquals(null, outfits.find(item.id))
    }

    /** The wardrobe with a GIF worn: an Add GIF tile, a GIF tag on its tile, and "tap it to play". */
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test
    fun gifInTheWardrobe() {
        val gifBytes = javaClass.getResourceAsStream("/outfit_dance.gif")!!.readBytes()
        val gif = java.io.File(app.cacheDir, "Pink dance.gif").apply { writeBytes(gifBytes) }
        val item = runBlocking(Dispatchers.IO) { graph.outfits.add(android.net.Uri.fromFile(gif), Avatar.NOMI) }
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = item.id) }
        home()
        compose.onNodeWithText("Your own GIF · tap it to play").assertExists()
        compose.onNodeWithText("Add GIF").assertExists()
        assertEquals(2, compose.onAllNodesWithText("GIF").fetchSemanticsNodes().size) // the Add GIF tile and the tag on yours
        compose.onNodeWithTag("outfit-row").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/36_wardrobe_gif.png")
        // Its size screen plays it and still saves the size.
        compose.onNodeWithText("Adjust size").performScrollTo().performClick()
        compose.onNodeWithText("It plays here so you can see every frame.", substring = true).assertExists()
        compose.onNodeWithText("+ Bigger").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        runBlocking { withTimeout(5_000) { while (graph.outfits.find(item.id)!!.scale < 1.04f) delay(10) } }
        assertTrue(graph.outfits.find(item.id)!!.animated)
        runBlocking(Dispatchers.IO) { graph.outfits.delete(item.id) }
    }

    /** The Mine shelf, and fitting a picture: + makes it bigger, and Save keeps the new size. */
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test
    fun mineShelfAndFitting() {
        val star = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(star).apply {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = 0xFFFFC93C.toInt()
            drawCircle(120f, 130f, 90f, paint)
            paint.color = 0xFF2B1A0E.toInt()
            drawCircle(90f, 120f, 10f, paint)
            drawCircle(150f, 120f, 10f, paint)
            paint.color = 0xFF2E8A55.toInt()
            drawRect(60f, 20f, 180f, 50f, paint)
        }
        val item = runBlocking(Dispatchers.IO) { graph.outfits.add(star, Avatar.NOMI, "Sunny cap") }
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = item.id) }
        home()
        compose.onNodeWithText("Adjust size").assertExists()
        compose.onNodeWithText("Your own picture").assertExists()
        compose.onNodeWithText("Add yours").assertExists()
        compose.onNodeWithTag("outfit-row").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/34_wardrobe_mine.png")

        compose.onNodeWithText("Adjust size").performScrollTo().performClick()
        compose.onNodeWithText("100%").assertExists()
        compose.onNodeWithText("+ Bigger").performClick()
        compose.onNodeWithText("+ Bigger").performClick()
        compose.onNodeWithText("110%").assertExists()
        com.github.takahirom.roborazzi.captureScreenRoboImage("src/test/screenshots/35_outfit_fitter.png")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        runBlocking { withTimeout(5_000) { while (graph.outfits.find(item.id)!!.scale < 1.09f) delay(10) } }
        assertEquals(1.1f, graph.outfits.find(item.id)!!.scale, 0.001f)
        assertEquals(item.id, graph.settings.current.outfit)
        runBlocking(Dispatchers.IO) { graph.outfits.delete(item.id) }
    }

    /**
     * "Colour Nomi from this picture": off, the buddy's own palette; on, the whole app in soft
     * colours from the picture; back to its own when another outfit is worn or it's switched off.
     */
    @Test
    fun themeFromYourPicture() {
        val berry = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(berry).apply {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = 0xFFE0457B.toInt() // berry body
            drawCircle(120f, 135f, 90f, paint)
            paint.color = 0xFF2B1A0E.toInt()
            drawCircle(90f, 125f, 10f, paint)
            drawCircle(150f, 125f, 10f, paint)
            paint.color = 0xFF3FA36B.toInt() // leafy hat
            drawOval(30f, 0f, 210f, 80f, paint)
        }
        val item = runBlocking(Dispatchers.IO) { graph.outfits.add(berry, Avatar.NOMI, "Berry") }
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = item.id, themeFromPicture = false) }
        assertTrue(Palette.current === Palette.blue)

        graph.settings.update { it.copy(themeFromPicture = true) }
        val themed = Palette.current
        assertTrue(themed !== Palette.blue)
        val skyHue = io.github.harshaggarwal18.nomi.core.PictureTheme.hsl(themed.sky.toArgb()).first
        assertTrue("sky hue $skyHue", skyHue > 320f || skyHue < 10f)
        // The leaves are the second colour: "later" is green.
        val laterHue = io.github.harshaggarwal18.nomi.core.PictureTheme.hsl(themed.laterBg.toArgb()).first
        assertTrue("later hue $laterHue", laterHue in 120f..170f)
        // Same colours, same palette: no needless redraws.
        graph.settings.update { it.copy(panelHeight = 0.69f) }
        assertTrue(Palette.current === themed)

        home()
        compose.onNodeWithText("Colour Nomi from this picture").performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/45_theme_from_picture.png")

        // Another outfit: the buddy's own colours, though the switch stays on.
        graph.settings.update { it.copy(outfit = 3) }
        assertTrue(Palette.current === Palette.blue)
        graph.settings.update { it.copy(outfit = item.id) }
        assertTrue(Palette.current === themed)
        graph.settings.update { it.copy(themeFromPicture = false) }
        assertTrue(Palette.current === Palette.blue)

        // A grey picture can't theme.
        val grey = android.graphics.Bitmap.createBitmap(100, 100, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF777777.toInt()) }
        val plain = runBlocking(Dispatchers.IO) { graph.outfits.add(grey, Avatar.NOMI, "Grey") }
        graph.settings.update { it.copy(outfit = plain.id, themeFromPicture = true) }
        assertTrue(Palette.current === Palette.blue)
    }

    /** The list sheet in a picture's colours. */
    @Test
    fun themeFromYourPictureList() {
        // A berry with a leafy hat: pink leads, green answers.
        val berry = android.graphics.Bitmap.createBitmap(240, 240, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(berry).apply {
            drawCircle(120f, 140f, 90f, android.graphics.Paint().apply { color = 0xFFE0457B.toInt() })
            drawOval(30f, 0f, 210f, 80f, android.graphics.Paint().apply { color = 0xFF3FA36B.toInt() })
        }
        val item = runBlocking(Dispatchers.IO) { graph.outfits.add(berry, Avatar.NOMI, "Berry") }
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = item.id, themeFromPicture = true) }
        assertTrue(Palette.current !== Palette.blue)
        // Switches and the chosen "Simple" take the green.
        val toggleHue = io.github.harshaggarwal18.nomi.core.PictureTheme.hsl(Palette.current.toggle.toArgb()).first
        assertTrue("switch hue $toggleHue", toggleHue in 120f..170f)
        panel("46_theme_from_picture_list", PanelScreen.List())
    }

    private fun home() {
        compose.setContent {
            NomiTheme { Home(Access(overlay = true, notifications = true, exactAlarms = true, batteryFree = true), AccessActions({}, {}, {}, {}, {}, {}, {}, {}, {})) }
        }
    }

    /**
     * The floating buddy keeps its outfit on: when something is overdue (worried), sleepy or
     * full, and when it rests half-hidden at the screen edge. The moods without an outfit stay.
     */
    @Test
    fun outfitStaysOnTheFloatingBuddy() {
        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = 3) }
        val dressed = NomiArt.nomi.outfits[2].picture
        io.github.harshaggarwal18.nomi.core.RestingFace.entries.forEach { assertEquals(it.name, dressed, NomiArt.resting(it)) }
        assertEquals(null, NomiArt.facePeek)
        assertEquals(null, NomiArt.animation(io.github.harshaggarwal18.nomi.core.Moment.PEEK_IN))
        assertEquals(dressed, NomiArt.still(io.github.harshaggarwal18.nomi.core.Moment.PEEK_IN))

        graph.settings.update { it.copy(avatar = Avatar.NOMI, outfit = 0) }
        assertEquals(NomiArt.nomi.worried, NomiArt.resting(io.github.harshaggarwal18.nomi.core.RestingFace.WORRIED))
        assertEquals(NomiArt.nomi.peek, NomiArt.facePeek)
    }

    /** Every sound loads from the app's files, and the switch in settings is remembered. */
    @Test
    fun soundsCanBeSwitchedOff() {
        io.github.harshaggarwal18.nomi.ui.Sfx.entries.forEach { sfx ->
            app.resources.openRawResource(sfx.res).use { assertTrue(sfx.name, it.available() > 1000) }
        }
        graph.settings.update { it.copy(sounds = false) }
        assertFalse(graph.settings.current.sounds)
        io.github.harshaggarwal18.nomi.ui.Sounds.play(io.github.harshaggarwal18.nomi.ui.Sfx.DONE) // switched off: does nothing, no crash
        graph.settings.update { it.copy(sounds = true) }
        io.github.harshaggarwal18.nomi.ui.Sounds.play(io.github.harshaggarwal18.nomi.ui.Sfx.DONE)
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
        // Locked: the file on its own shows nothing, the password opens it.
        assertTrue(io.github.harshaggarwal18.nomi.core.BackupCrypto.isSealed(written))
        assertFalse(written.contains("Submit DBMS assignment"))
        assertTrue(opened(written).contains("Submit DBMS assignment"))
        assertFalse(written.contains("old"))
        // Settings name Drive's files by place, not by their long document id.
        assertEquals("Google Drive", graph.backup.fileName("content://com.google.android.apps.docs.storage/document/acc%3D1%3Bdoc%3Dencoded%3Dabc"))
    }

    /** Opens a locked backup (or the locked JSON part of an upload) with the test password. */
    private fun opened(text: String): String {
        val start = text.indexOf("{\"app\":\"Nomi\",\"sealed\"").let { if (it < 0) text.indexOf('{') else it }
        val json = org.json.JSONObject(org.json.JSONTokener(text.substring(start)).nextValue().toString())
        return io.github.harshaggarwal18.nomi.core.BackupCrypto.open(json.toString(), "test backup password")
    }

    /** Without a password nothing is written: a backup is never left readable. */
    @Test
    fun noPasswordMeansNoBackup(): Unit = runBlocking {
        val app2 = app
        val vaultDir = File(app2.noBackupFilesDir, "vault/backup.keys")
        val saved = vaultDir.takeIf { it.exists() }?.readBytes()
        vaultDir.delete()
        try {
            assertFalse(graph.vault.hasBackupKey)
            val file = File(app.cacheDir, "no-password.json").apply { writeText("") }
            graph.settings.update { it.copy(backupFile = Uri.fromFile(file).toString(), backupFolder = null) }
            assertFalse(graph.backup.writeNow(force = true))
            assertEquals("", file.readText())
            assertEquals(io.github.harshaggarwal18.nomi.data.Backup.NEEDS_PASSWORD, graph.backup.status.value.problem)
        } finally {
            saved?.let { vaultDir.writeBytes(it) }
            graph.settings.update { it.copy(backupFile = null) }
        }
    }

    /** A locked backup from another phone asks for its password, then restores. */
    @Test
    fun lockedBackupNeedsItsPassword(): Unit = runBlocking {
        val plain = """{"app":"Nomi","format":1,"thoughts":[{"text":"Only with the password","kind":"NOTE","createdAt":1000,"updatedAt":1000}],"money":[]}"""
        val locked = io.github.harshaggarwal18.nomi.core.BackupCrypto.seal(plain, io.github.harshaggarwal18.nomi.core.BackupCrypto.newKey("other phone password", rounds = 1000))
        val e = runCatching { graph.backup.restore(locked) }.exceptionOrNull()
        assertTrue(e is io.github.harshaggarwal18.nomi.data.BackupLocked)
        assertFalse(graph.vault.unlockBackup(locked, "wrong password"))
        assertTrue(graph.vault.unlockBackup(locked, "other phone password"))
        graph.backup.restore(locked)
        assertTrue(graph.repo.live.first().any { it.text == "Only with the password" })
    }

    /** The half-typed draft is kept sealed, never as plain text. */
    @Test
    fun draftIsKeptSealed() {
        graph.drafts.save("my secret draft words", false)
        val prefs = File(app.dataDir, "shared_prefs").listFiles().orEmpty().joinToString("") { it.readText() }
        assertFalse(prefs.contains("my secret draft words"))
        assertEquals("my secret draft words", io.github.harshaggarwal18.nomi.data.DraftStore(app, graph.vault).current)
        graph.drafts.clear()
    }

    /** A pretend Google: answers in order and keeps what Nomi sent. */
    private class FakeGoogle(vararg answers: Pair<Int, String>) : Http {
        val sent = mutableListOf<HttpRequest>()
        private val queue = ArrayDeque(answers.toList())
        override fun send(request: HttpRequest): HttpResponse {
            sent += request
            val (code, body) = queue.removeFirst()
            return HttpResponse(code, body)
        }
    }

    /**
     * Linking on a new phone (or after a reinstall) must never overwrite the backup in Google
     * with less: it brings the old backup in first, then uploads both together.
     */
    @Test
    fun linkingGoogleBringsTheOldBackupInBeforeUploading(): Unit = runBlocking {
        val old = """{"app":"Nomi","format":1,"thoughts":[{"text":"From the old phone","kind":"TASK","createdAt":1000,"updatedAt":1000}],"money":[]}"""
        val google = FakeGoogle(
            200 to """{"email":"student@example.com"}""",
            200 to """{"files":[{"id":"abc","modifiedTime":"2026-12-01T10:00:00Z"}]}""",
            200 to old,
            200 to """{"files":[{"id":"abc","modifiedTime":"2026-12-01T10:00:00Z"}]}""",
            200 to """{"id":"abc","modifiedTime":"2026-12-19T10:00:00Z"}""",
        )
        val account = GoogleBackup(app, graph.db, graph.settings, graph.backup, google)

        val said = account.link("t0k")

        assertTrue(said, said.contains("brought back 1 thought"))
        assertEquals("student@example.com", graph.settings.current.googleAccount)
        assertTrue(graph.repo.live.first().any { it.text == "From the old phone" })
        val upload = google.sent.last()
        assertEquals("PATCH", upload.headers["X-HTTP-Method-Override"])
        assertFalse("sent locked", upload.bodyText.contains("Submit DBMS assignment"))
        assertTrue("old backup kept", opened(upload.bodyText).contains("From the old phone"))
        assertTrue("this phone's thoughts added", opened(upload.bodyText).contains("Submit DBMS assignment"))
        assertTrue(account.status.value.lastAt != null)
    }

    /**
     * Android's own phone-to-phone transfer can bring the "linked" setting to a new phone. Its
     * first backup must still bring the Drive backup in first, not replace it.
     */
    @Test
    fun aRestoredLinkMergesBeforeItsFirstBackup(): Unit = runBlocking {
        java.io.File(app.noBackupFilesDir, "google-merged").delete()
        graph.settings.update { it.copy(googleAccount = "student@example.com") }
        val newer = """{"app":"Nomi","format":1,"thoughts":[{"text":"Written on the old phone last night","kind":"NOTE","createdAt":2000,"updatedAt":2000}],"money":[]}"""
        val google = FakeGoogle(
            200 to """{"files":[{"id":"abc","modifiedTime":"2026-12-18T22:00:00Z"}]}""",
            200 to newer,
            200 to """{"files":[{"id":"abc","modifiedTime":"2026-12-18T22:00:00Z"}]}""",
            200 to """{"id":"abc","modifiedTime":"2026-12-19T10:00:00Z"}""",
        )
        val account = GoogleBackup(app, graph.db, graph.settings, graph.backup, google)

        assertTrue(account.backUp("t0k"))

        assertTrue("downloaded first", google.sent[1].url.endsWith("alt=media"))
        assertTrue(opened(google.sent.last().bodyText).contains("Written on the old phone last night"))
        // Merged once: later backups just upload.
        val later = FakeGoogle(
            200 to """{"files":[{"id":"abc","modifiedTime":"2026-12-19T10:00:00Z"}]}""",
            200 to """{"id":"abc","modifiedTime":"2026-12-19T11:00:00Z"}""",
        )
        assertTrue(GoogleBackup(app, graph.db, graph.settings, graph.backup, later).backUp("t0k", force = true))
        assertEquals(2, later.sent.size)
    }

    /** If Google Drive is switched off in the Cloud project, Nomi says so and stays unlinked. */
    @Test
    fun linkingGoogleExplainsDriveSwitchedOff(): Unit = runBlocking {
        val off = """{"error":{"code":403,"message":"Google Drive API has not been used in project 1 before or it is disabled.","errors":[{"reason":"accessNotConfigured"}]}}"""
        val account = GoogleBackup(app, graph.db, graph.settings, graph.backup, FakeGoogle(200 to """{"email":"student@example.com"}""", 403 to off))

        val said = account.link("t0k")

        assertTrue(said, said.contains("Google Drive API is switched off"))
        assertEquals(null, graph.settings.current.googleAccount)
    }

    /** "Add ₹100 to what I owe Aman every day": each day is added once, even after days off. */
    @Test
    fun repeatingMoneyAddsEachDayOnce(): Unit = runBlocking {
        val today = java.time.LocalDate.now()
        val id = graph.money.repeat("Aman", 10000, MoneyWay.GOT, RepeatEvery.DAY, today.minusDays(2), null, "Rent share")

        // Two days ago, yesterday and today, at once.
        val auto = graph.money.entries.first().filter { it.auto }
        assertEquals(listOf(today, today.minusDays(1), today.minusDays(2)), auto.map { it.date })
        assertEquals(0, graph.money.catchUp())
        val aman = Ledger.people(graph.money.entries.first()).single { it.name == "Aman" }
        assertEquals(-(120000L + 3 * 10000), aman.balanceMinor)

        graph.money.stopRepeat(id)
        assertTrue(graph.money.repeats.first().isEmpty())
        assertEquals(3, graph.money.entries.first().count { it.auto })
    }

    /** Undo right after making a repeat takes back what it added straight away. */
    @Test
    fun undoingANewRepeatTakesBackWhatItAdded(): Unit = runBlocking {
        val before = graph.money.entries.first().size
        val id = graph.money.repeat("Riya", 10000, MoneyWay.GAVE, RepeatEvery.DAY, java.time.LocalDate.now().minusDays(29), null, "")
        assertEquals(before + 30, graph.money.entries.first().size)

        graph.money.undoRepeat(id)

        assertEquals(before, graph.money.entries.first().size)
        assertTrue(graph.money.repeats.first().isEmpty())
        assertEquals(0, graph.money.catchUp())
    }

    /** "I gave 5000, and add 100 every day": the 5000 goes in once, then the repeat adds 100s. */
    @Test
    fun repeatWithAStartingAmount(): Unit = runBlocking {
        panel(null, PanelScreen.MoneyEdit(person = "Meera"), private = unlocked)
        compose.onNodeWithText("Daily").performClick()
        compose.onNodeWithContentDescription("Starting amount (added once)").performTextInput("5000")
        compose.onNodeWithContentDescription("Add each time").performTextInput("100")
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/37_money_start_and_repeat.png")
        compose.onNodeWithText("Save").performScrollTo().performClick()
        compose.waitUntil(5_000) { runBlocking { graph.money.entries.first() }.filter { it.person == "Meera" }.sumOf { it.amountMinor } == 510000L }
        val kabir = graph.money.entries.first().filter { it.person == "Meera" }
        // Today's start (5000) plus today's first daily 100.
        assertEquals(500000L + 10000L, kabir.sumOf { it.amountMinor })
        assertEquals(10000L, graph.money.repeats.first().single().amountMinor)
    }

    /** A repeat and what it added come back from a backup, and don't run twice. */
    @Test
    fun repeatsComeBackFromABackup(): Unit = runBlocking {
        val today = java.time.LocalDate.now()
        graph.money.repeat("Kabir", 5000, MoneyWay.GAVE, RepeatEvery.WEEK, today.minusWeeks(1), 4, "")
        val json = graph.backup.json(includePrivate = true)
        assertTrue(json.contains("moneyRepeats"))

        withContext(Dispatchers.IO) { graph.db.clearAllTables() }
        graph.backup.restore(json)
        graph.backup.restore(json)

        assertEquals(0, graph.money.catchUp())
        val repeat = graph.money.repeats.first().single()
        assertEquals(2, repeat.added)
        assertEquals(4, repeat.times)
        assertEquals(2, graph.money.entries.first().count { it.auto })
    }

    @Test
    fun moneyRepeatCard(): Unit = runBlocking {
        graph.money.repeat("Aman", 10000, MoneyWay.GOT, RepeatEvery.DAY, java.time.LocalDate.now().minusDays(1), 10, "Rent share")
        panel("33_money_repeat", PanelScreen.MoneyPerson("Aman"), private = unlocked)
        compose.onNodeWithText("Stop").assertExists()
    }

    @Test
    fun moneyAddRepeat() {
        panel(null, PanelScreen.MoneyEdit(person = "Aman"), private = unlocked)
        compose.onNodeWithText("Daily").performClick()
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("100")
        compose.waitForIdle()
        compose.onNodeWithText("Adds", substring = true).assertExists()
        compose.onRoot().captureRoboImage("src/test/screenshots/34_money_add_repeat.png")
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

    /** Tap a task: its actions open under it. Delete asks "Sure?" before it moves anything. */
    @Test
    fun tapShowsActionsAndDeleteAsksFirst(): Unit = runBlocking {
        panel(null, PanelScreen.List())
        compose.onNodeWithText("Buy milk, bread and printer paper").performClick()
        // A single tap waits a moment, in case it is the first half of a double-tap.
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/35_row_actions.png")
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.waitForIdle()
        assertTrue("one tap only asks", graph.repo.live.first().any { it.text.startsWith("Buy milk") })
        compose.onNodeWithContentDescription("Tap again to delete").performClick()
        compose.waitForIdle()
        compose.waitUntil(5_000) { runBlocking { graph.repo.live.first() }.none { it.text.startsWith("Buy milk") } }
        assertTrue("kept in Recently deleted", graph.repo.deleted.first().any { it.text.startsWith("Buy milk") })
    }

    /** Double-tap a task: the full Edit screen, where a title and details are saved together. */
    @Test
    fun doubleTapEdits(): Unit = runBlocking {
        panel(null, PanelScreen.List())
        compose.onNodeWithText("Buy milk, bread and printer paper").performTouchInput { doubleClick() }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Title (what Simple view shows)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Title").performTextReplacement("Buy milk and bread")
        compose.onNodeWithContentDescription("Details").performTextReplacement("Amul toned milk, 2 packets. Brown bread from the bakery near gate 2.")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(5_000) { runBlocking { graph.repo.live.first() }.any { it.text == "Buy milk and bread" } }
        val t = graph.repo.live.first().single { it.text == "Buy milk and bread" }
        assertEquals("Amul toned milk, 2 packets. Brown bread from the bakery near gate 2.", t.details)
        assertEquals(Flavour.SHOPPING, t.flavour)
        // Back in the list: one line, with a small mark that there's more.
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Has details").fetchSemanticsNodes().isNotEmpty() }
        // Cancel leaves everything as it was.
        compose.onNodeWithText("Buy milk and bread").performTouchInput { doubleClick() }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Cancel").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Title").performTextReplacement("Something else")
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals("Buy milk and bread", graph.repo.get(t.id)?.text)
    }

    /** The Edit screen in full: title, details, kind, reminder, links with their previews, private. */
    @Test
    fun editScreen(): Unit = runBlocking {
        val id = graph.repo.live.first().single { it.text.startsWith("Submit DBMS") }.id
        graph.repo.edit(
            id, "Submit DBMS assignment 3", Kind.TASK, Flavour.STUDY, now.plusHours(5), false,
            details = "ER diagram for the library system. Normalise Book, Member and Issue tables up to 3NF.\nBrief: https://moodle.example.ac.in/assign3.pdf",
        )
        graph.previews.fetchNow("https://moodle.example.ac.in/assign3.pdf")
        panel("42_edit_full", PanelScreen.Edit(id))
        compose.onNodeWithText("assign3.pdf").assertExists()
    }

    /** Links show their page's picture and title; the address itself leaves the words. */
    @Test
    fun linksShowAPreview(): Unit = runBlocking {
        withContext(Dispatchers.IO) { graph.db.clearAllTables() }
        graph.repo.add("Watch before exam youtu.be/Tk1Kq2abcd", Kind.TASK, Flavour.STUDY, now.plusHours(3))
        graph.repo.add("Gift for Riya, under ₹2,000 – check the headphones Kabir suggested https://shop.example.com/headphones", Kind.TASK, Flavour.SHOPPING, now.plusDays(3))
        graph.repo.add("https://forms.example.com/mess", Kind.TASK, null, null)
        graph.repo.add("Evening run, 3 km", Kind.TASK, Flavour.EXERCISE, null)
        val sec = graph.repo.add("Router admin https://192.168.1.1/setup", Kind.NOTE, null, null, isPrivate = true)
        listOf("https://youtu.be/Tk1Kq2abcd", "https://shop.example.com/headphones", "https://forms.example.com/mess").forEach { graph.previews.fetchNow(it) }
        panel("40_links_simple", PanelScreen.List())
        compose.onNodeWithText("DBMS Normalisation one shot: 1NF, 2NF, 3NF").assertExists()
        compose.onNodeWithText("Watch before exam").assertExists()
        // A link with no words around it is named by its page.
        compose.onAllNodesWithText("Hostel mess form").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        // A private thought never fetches: that would tell the website.
        assertEquals(null, graph.db.previews().get("https://192.168.1.1/setup"))
        assertTrue(fakeWeb.asked.none { it.contains("192.168") })
        graph.settings.update { it.copy(listView = ListView.DETAILED) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/41_links_detailed.png")
        graph.repo.discard(sec)
    }

    /** Pasting a link shows its preview above the box; ✕ keeps just the link. */
    @Test
    fun pastedLinkShowsAPreview(): Unit = runBlocking {
        graph.previews.fetchNow("https://youtu.be/Tk1Kq2abcd")
        graph.drafts.save("Watch before exam youtu.be/Tk1Kq2abcd")
        panel("43_paste_preview", PanelScreen.List(typing = true))
        compose.onNodeWithText("DBMS Normalisation one shot: 1NF, 2NF, 3NF").assertExists()
        compose.onNodeWithContentDescription("Remove the preview").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("DBMS Normalisation one shot: 1NF, 2NF, 3NF").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        compose.onNodeWithContentDescription("Save").performClick()
        compose.waitUntil(5_000) { runBlocking { graph.repo.live.first() }.any { it.text.startsWith("Watch before exam") } }
        assertTrue(graph.repo.live.first().single { it.text.startsWith("Watch before exam") }.hidePreviews)
    }

    /** Tapping a Simple row opens it in place: every word, the details and the actions. */
    @Test
    fun tapOpensDetailsInPlace(): Unit = runBlocking {
        val id = graph.repo.live.first().single { it.text.startsWith("Submit DBMS") }.id
        graph.repo.edit(id, "Submit DBMS assignment 3", Kind.TASK, Flavour.STUDY, now.plusHours(5), false, details = "Handwritten, scanned as one PDF. Ma'am wants Book, Member and Issue tables in 3NF.")
        panel(null, PanelScreen.List())
        compose.onAllNodesWithText("Handwritten", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        compose.onNodeWithText("Submit DBMS assignment 3").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Handwritten", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage("src/test/screenshots/44_tap_opens_details.png")
    }

    /** A link shared from another app lands in the quick note with its preview. */
    @Test
    fun sharedLinkShowsAPreview(): Unit = runBlocking {
        graph.previews.fetchNow("https://youtu.be/Tk1Kq2abcd")
        graph.drafts.save("DBMS Normalisation one shot\nhttps://youtu.be/Tk1Kq2abcd?si=abc")
        panel(null, PanelScreen.Note(from = "YouTube"))
        // The shared address carries YouTube's "?si=" tag, so its own preview is fetched right away.
        compose.waitUntil(5_000) { compose.onAllNodesWithText("DBMS Normalisation one shot: 1NF, 2NF, 3NF").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/45_shared_link.png")
    }

    /** Opening a thought shows a Copy button on each link; it puts the link on the clipboard. */
    @Test
    fun copyALinkBackOut(): Unit = runBlocking {
        graph.repo.add("Watch before exam youtu.be/Tk1Kq2abcd", Kind.TASK, Flavour.STUDY, null)
        graph.previews.fetchNow("https://youtu.be/Tk1Kq2abcd")
        panel(null, PanelScreen.List())
        compose.onNodeWithText("Watch before exam").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Copy link").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Copy link").performClick()
        val clip = app.getSystemService(android.content.ClipboardManager::class.java).primaryClip
        assertEquals("https://youtu.be/Tk1Kq2abcd", clip?.getItemAt(0)?.text?.toString())
    }

    /** Details and hidden previews survive a backup and restore. */
    @Test
    fun backupKeepsDetails(): Unit = runBlocking {
        val id = graph.repo.live.first().single { it.text.startsWith("Buy milk") }.id
        graph.repo.edit(id, "Buy milk", Kind.TASK, Flavour.SHOPPING, null, false, details = "2 packets, toned")
        graph.repo.setHidePreviews(id, true)
        val json = graph.backup.json(includePrivate = true)
        withContext(Dispatchers.IO) { graph.db.clearAllTables() }
        graph.backup.restore(json)
        val back = graph.repo.live.first().single { it.text == "Buy milk" }
        assertEquals("2 packets, toned", back.details)
        assertTrue(back.hidePreviews)
    }

    /** Finished tasks clear away after the chosen time, into Recently deleted. */
    @Test
    fun finishedTasksClearAway(): Unit = runBlocking {
        val milk = graph.repo.live.first().single { it.text.startsWith("Buy milk") }
        graph.repo.setDone(milk.id, true)

        graph.settings.update { it.copy(clearDone = io.github.harshaggarwal18.nomi.data.ClearDone.DAY) }
        assertTrue("not yet a day", graph.clearFinished().isEmpty())
        graph.settings.update { it.copy(clearDone = io.github.harshaggarwal18.nomi.data.ClearDone.NEVER) }
        assertTrue(graph.clearFinished().isEmpty())

        graph.settings.update { it.copy(clearDone = io.github.harshaggarwal18.nomi.data.ClearDone.NOW) }
        assertEquals(listOf(milk.id), graph.clearFinished())
        assertTrue(graph.repo.live.first().none { it.id == milk.id })
        assertTrue(graph.repo.deleted.first().any { it.id == milk.id })
        graph.settings.update { it.copy(clearDone = io.github.harshaggarwal18.nomi.data.ClearDone.DAY) }
    }

    /** "Clear" on the Done group sends what's finished to Recently deleted, with Undo. */
    @Test
    fun clearButtonEmptiesDone(): Unit = runBlocking {
        val milk = graph.repo.live.first().single { it.text.startsWith("Buy milk") }
        graph.repo.setDone(milk.id, true)
        panel(null, PanelScreen.List())
        compose.onNodeWithText("Clear").performClick()
        compose.waitForIdle()
        compose.waitUntil(5_000) { runBlocking { graph.repo.live.first() }.none { it.id == milk.id } }
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(5_000) { runBlocking { graph.repo.live.first() }.any { it.id == milk.id } }
    }

    /** A long thought shows its summary first, with every word kept under it. */
    @Test
    fun summaryShowsOverYourWords(): Unit = runBlocking {
        val words = "Umm so basically I need to call Riya tomorrow at 6 about the DBMS project because the report is due on Friday and she has the slides"
        val id = graph.repo.add(words, Kind.TASK, Flavour.CALL, null)
        graph.repo.setSummary(id, words, "Call Riya tomorrow at 6 about the DBMS report due Friday")
        panel("36_summary", PanelScreen.List())
        compose.onNodeWithText("Call Riya tomorrow at 6 about the DBMS report due Friday").assertExists()
        compose.onNodeWithText(words).assertExists()

        // New words throw the old summary away; it may no longer be true.
        graph.repo.edit(id, "Call Riya on Monday instead", Kind.TASK, Flavour.CALL, null, false)
        assertEquals(null, graph.repo.get(id)?.summary)
    }

    /** The phone's AI is only trusted when its summary keeps every number, name and day. */
    @Test
    fun summariesCheckTheAi(): Unit = runBlocking {
        val words = "Umm so basically I need to call Riya tomorrow at 6 about the DBMS project because the report is due on Friday and she has the slides"
        val good = io.github.harshaggarwal18.nomi.data.Summaries(app, graph.repo, graph.settings, graph.scope, ai = { "• Call Riya tomorrow at 6 about the DBMS report due Friday" })
        assertEquals("Call Riya tomorrow at 6 about the DBMS report due Friday", good.make(words))
        val wrong = io.github.harshaggarwal18.nomi.data.Summaries(app, graph.repo, graph.settings, graph.scope, ai = { "Call Riya at 7" })
        assertEquals(io.github.harshaggarwal18.nomi.core.Summary.tidy(words), wrong.make(words))
        val none = io.github.harshaggarwal18.nomi.data.Summaries(app, graph.repo, graph.settings, graph.scope, ai = { null })
        assertEquals(null, none.make("Buy milk"))
    }

    /** A pretend web for link previews, with real little pictures. */
    private class FakeWeb : io.github.harshaggarwal18.nomi.core.Fetcher {
        val asked = java.util.Collections.synchronizedList(mutableListOf<String>())

        private fun picture(bg: Int, draw: (android.graphics.Canvas, android.graphics.Paint) -> Unit): ByteArray {
            val b = android.graphics.Bitmap.createBitmap(320, 180, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            c.drawColor(bg)
            draw(c, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG))
            return java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }

        override fun get(url: String, maxBytes: Int): io.github.harshaggarwal18.nomi.core.Fetched? {
            asked += url
            fun page(html: String) = io.github.harshaggarwal18.nomi.core.Fetched(url, "text/html; charset=utf-8", html.toByteArray())
            return when {
                url.startsWith("https://www.youtube.com/oembed") ->
                    io.github.harshaggarwal18.nomi.core.Fetched(url, "application/json", """{"title":"DBMS Normalisation one shot: 1NF, 2NF, 3NF"}""".toByteArray())
                url.startsWith("https://i.ytimg.com/") -> io.github.harshaggarwal18.nomi.core.Fetched(url, "image/png", picture(0xFF1D2B2A.toInt()) { c, p ->
                    p.color = 0xFFF4F6F2.toInt(); c.drawRect(14f, 14f, 200f, 130f, p)
                    p.color = 0xFFD3302F.toInt(); p.textSize = 54f; p.isFakeBoldText = true; c.drawText("3NF", 60f, 110f, p)
                    p.color = 0xFF3F6FB5.toInt(); c.drawCircle(262f, 190f, 70f, p)
                    p.color = 0xFFE0B48C.toInt(); c.drawCircle(262f, 80f, 32f, p)
                })
                url == "https://shop.example.com/headphones" -> page("""<meta property="og:title" content="boAt Rockerz 450 Bluetooth Headphones"><meta property="og:image" content="/img/h.png"><meta property="og:site_name" content="shop.example.com">""")
                url == "https://shop.example.com/img/h.png" -> io.github.harshaggarwal18.nomi.core.Fetched(url, "image/png", picture(0xFFFFFFFF.toInt()) { c, p ->
                    p.color = 0xFF1C1C1F.toInt(); p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 16f
                    c.drawArc(100f, 30f, 220f, 150f, 180f, 180f, false, p)
                    p.style = android.graphics.Paint.Style.FILL
                    c.drawRoundRect(84f, 90f, 120f, 160f, 14f, 14f, p); c.drawRoundRect(200f, 90f, 236f, 160f, 14f, 14f, p)
                })
                url == "https://forms.example.com/mess" -> page("<title>Hostel mess form</title>")
                url == "https://moodle.example.ac.in/assign3.pdf" -> io.github.harshaggarwal18.nomi.core.Fetched(url, "application/pdf", ByteArray(10))
                else -> null
            }
        }
    }

    private val fakeWeb = FakeWeb()

    /** A pretend Gemini that answers every request with [json] (as the model's text). */
    private class FakeGeminiHttp(private val json: String, private val code: Int = 200) : Http {
        val sent = mutableListOf<HttpRequest>()
        override fun send(request: HttpRequest): HttpResponse {
            sent += request
            if (code != 200) return HttpResponse(code, """{"error":{"message":"API key not valid"}}""")
            val body = org.json.JSONObject().put(
                "candidates",
                org.json.JSONArray().put(org.json.JSONObject().put("content", org.json.JSONObject().put("parts", org.json.JSONArray().put(org.json.JSONObject().put("text", json))))),
            )
            return HttpResponse(200, body.toString())
        }
    }

    private fun voiceNotes(http: Http) = io.github.harshaggarwal18.nomi.data.VoiceNotes(app, graph.repo, graph.vault, http, clock = { now }, useWorkManager = false)

    /** Record, save at once, then Gemini's words, summary and time replace the placeholder. */
    @Test
    fun voiceNoteBecomesWordsAndSummary(): Unit = runBlocking {
        val words = "kal subah 9 baje mummy ko call karna hai train tickets ke baare mein aur Riya ko bolna hai paise nahi bheje abhi tak"
        val gemini = FakeGeminiHttp("""{"words":"$words","summary":"Kal subah 9 baje mummy ko train tickets ke liye call; Riya ko bolna paise nahi bheje","remind_at":"${now.plusDays(1).toLocalDate()}T09:00"}""")
        graph.vault.geminiKey = "AIzaTestKeyThatIsLongEnough123"
        try {
            val notes = voiceNotes(gemini)
            val audio = File(app.cacheDir, "test.aac").apply { writeBytes(ByteArray(2000) { it.toByte() }) }
            val id = notes.save(audio, 23_000, isPrivate = false)
            assertFalse("plain recording removed", audio.exists())
            val waiting = graph.repo.get(id)!!
            assertEquals("Voice note \u00B7 0:23", waiting.text)
            assertTrue(waiting.waitingForWords)
            // Stored encrypted: the file is not the audio, but opens back to it.
            val stored = File(app.filesDir, "recordings/" + waiting.recording).readBytes()
            assertFalse(stored.contentEquals(ByteArray(2000) { it.toByte() }))
            assertTrue(notes.audio(waiting.recording!!)!!.contentEquals(ByteArray(2000) { it.toByte() }))

            assertTrue(notes.processAll())
            val done = graph.repo.get(id)!!
            assertEquals(words, done.text)
            assertEquals("Kal subah 9 baje mummy ko train tickets ke liye call; Riya ko bolna paise nahi bheje", done.summary)
            assertEquals(now.plusDays(1).toLocalDate().atTime(9, 0), done.remindAt)
            assertFalse(done.waitingForWords)
            val sent = org.json.JSONObject(gemini.sent.single().bodyText)
            val audioPart = sent.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData")
            assertEquals("audio sent", "audio/aac", audioPart.getString("mimeType"))
            panel("38_voice_note_words", PanelScreen.List())
        } finally {
            graph.vault.geminiKey = null
        }
    }

    /** Private voice notes keep their recording and are never sent. */
    @Test
    fun privateVoiceNotesStayOnThePhone(): Unit = runBlocking {
        val gemini = FakeGeminiHttp("""{"words":"secret","summary":"","remind_at":""}""")
        graph.vault.geminiKey = "AIzaTestKeyThatIsLongEnough123"
        try {
            val notes = voiceNotes(gemini)
            val id = notes.save(File(app.cacheDir, "p.aac").apply { writeBytes(ByteArray(100)) }, 5_000, isPrivate = true)
            notes.processAll()
            assertTrue(gemini.sent.isEmpty())
            assertTrue(graph.repo.get(id)!!.waitingForWords)
        } finally {
            graph.vault.geminiKey = null
        }
    }

    /** Without a key, voice notes wait and say why. */
    @Test
    fun voiceNotesWaitForAKey(): Unit = runBlocking {
        val notes = voiceNotes(FakeGeminiHttp("{}"))
        notes.save(File(app.cacheDir, "w.aac").apply { writeBytes(ByteArray(100)) }, 12_000, isPrivate = false)
        assertTrue(notes.processAll())
        assertEquals(io.github.harshaggarwal18.nomi.data.GeminiState.NO_KEY, notes.state.value)
        panel("39_voice_note_waiting", PanelScreen.List())
        compose.onNodeWithText("Add a Gemini key in Settings to turn this into words").assertExists()
    }

    /** A refused key is caught before it is saved. */
    @Test
    fun aBadKeyIsNotSaved(): Unit = runBlocking {
        val said = voiceNotes(FakeGeminiHttp("{}", code = 400)).setKey("AIzaWrongKeyButLongEnough12345")
        assertTrue(said!!.contains("refused"))
        assertEquals(null, graph.vault.geminiKey)
    }

    /** Long typed thoughts are summarized by Gemini; private ones never go to it. */
    @Test
    fun geminiSummarizesTypedThoughtsButNotPrivateOnes(): Unit = runBlocking {
        val words = "I need to call Riya tomorrow at 6 about the DBMS project because the report is due on Friday and she has the slides"
        var asked = 0
        val cloud = io.github.harshaggarwal18.nomi.data.SummaryMaker { asked++; "Call Riya tomorrow at 6 about the DBMS report due Friday" }
        val s = io.github.harshaggarwal18.nomi.data.Summaries(app, graph.repo, graph.settings, graph.scope, ai = { null }, cloud = { cloud })
        graph.settings.update { it.copy(summaries = true) }
        val open = graph.repo.add(words, Kind.TASK, null, null)
        val secret = graph.repo.add(words + " and the locker code", Kind.TASK, null, null, isPrivate = true)
        s.request(open, words)
        s.request(secret, words + " and the locker code")
        repeat(100) { if (graph.repo.get(open)?.summary == null) Thread.sleep(50) }
        assertEquals("asked=$asked pick=${io.github.harshaggarwal18.nomi.core.Summary.pick(words, "Call Riya tomorrow at 6 about the DBMS report due Friday")} on=${graph.settings.current.summaries}", "Call Riya tomorrow at 6 about the DBMS report due Friday", graph.repo.get(open)!!.summary)
        Thread.sleep(300)
        assertEquals("only the open one went to Gemini", 1, asked)
        graph.settings.update { it.copy(summaries = false) }
    }

    /** Summaries survive a reinstall with the rest. */
    @Test
    fun summariesComeBackFromABackup(): Unit = runBlocking {
        val words = "Umm so basically I need to call Riya tomorrow at 6 about the DBMS project because the report is due on Friday and she has the slides"
        val id = graph.repo.add(words, Kind.TASK, null, null)
        graph.repo.setSummary(id, words, "Call Riya tomorrow at 6")
        val file = File(app.cacheDir, "Nomi backup.json")
        file.writeText(graph.backup.json(includePrivate = true))
        withContext(Dispatchers.IO) { graph.db.clearAllTables() }
        graph.backup.restore(Uri.fromFile(file))
        assertEquals("Call Riya tomorrow at 6", graph.repo.live.first().single { it.text == words }.summary)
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
