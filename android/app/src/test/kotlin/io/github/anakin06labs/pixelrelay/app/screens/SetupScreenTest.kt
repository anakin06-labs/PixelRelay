package io.github.anakin06labs.pixelrelay.app.screens

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.Discovery
import io.github.anakin06labs.pixelrelay.app.FoundServer
import io.github.anakin06labs.pixelrelay.app.HelperFetch
import io.github.anakin06labs.pixelrelay.app.HelperPage
import io.github.anakin06labs.pixelrelay.app.LocalWeb
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The pages of setup and the Unlock page, in both shapes and both themes: everything on them can be read and pressed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupScreenTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After fun close() = stage.close()

    private val looks = listOf(Size.NOVA to true, Size.NOVA to false, Size.DUO to true, Size.DUO to false)

    private fun unlock(name: String) {
        stage.engine.store.setupDone = true
        val found = mutableListOf<String>()
        for ((size, light) in looks) {
            stage.open("pairing", size, light); stage.settle(1_500); stage.picture(name)
            assertTrue(stage.has("Unlock is used for"), stage.describe())
            // Nothing on the page has to be scrolled to: the highlight never stands on what is at its foot.
            val foot = stage.words().first { it.text == "Keeping PixelRelay running once closed" }
            if (foot.seen.height < foot.bounds.height - 1) found += "$size light=$light: the last use of Unlock is cut away"
            found += LayoutChecks.all(stage).map { "$size light=$light $it" }
        }
        assertEquals(emptyList(), found.distinct())
    }

    @Test
    fun `before it is unlocked the Unlock page shows every step in full words and everything Unlock is used for`() { stage.fresh(); unlock("todo") }

    @Test
    fun `once unlocked the Unlock page shows every step ticked and everything Unlock is used for`() { stage.setUp(); unlock("done") }

    @Test
    fun `the six steps of setup can be read and pressed in both shapes`() {
        stage.library()
        val found = mutableListOf<String>()
        for ((size, light) in looks) for (page in 0..5) {
            stage.open("home", size, light) { putExtra("setupPage", page) }; stage.settle(1_500); stage.picture("step" + (page + 1))
            found += LayoutChecks.all(stage).map { "step ${page + 1} $size light=$light $it" }
        }
        assertEquals(emptyList(), found.distinct())
    }

    private fun code(size: Size, light: Boolean) {
        stage.library(); stage.engine.disconnect(); Thread.sleep(500)
        stage.engine.store.setText("setup:code", listOf("http://server.test", "device", "WXYZ-2468", "http://server.test/pair", System.currentTimeMillis() + 600_000, 5).joinToString("\n"))
        stage.open("home", size, light) { putExtra("setupPage", 2) }; stage.settle(1_500); stage.picture("code")
        assertTrue(stage.words().any { it.text == "WXYZ-2468" }, stage.describe())
        assertEquals(emptyList(), LayoutChecks.all(stage))
    }

    @Test
    fun `the code to approve is shown whole on the nearly square screen`() = code(Size.NOVA, light = true)

    @Test
    fun `the code to approve is shown whole on the wide screen`() = code(Size.DUO, light = false)

    // ---- PR-SETUP-1.5: a button lights up, and the player presses it ----

    private fun heading(what: String) = stage.words().any { it.text == what }
    private fun button(name: String) = stage.things().firstOrNull { it.name == name || it.name == "A $name" }

    /** What the page waited for has come true: its button is lit, and the page is still there after ten more seconds. */
    private fun stays(heading: String, main: String) {
        stage.settle()
        for (after in listOf(0L, 10_000L)) {
            stage.step(after); stage.settle()
            assertTrue(heading(heading), "after $after ms '$heading' is no longer the page:\n" + stage.describe())
            assertTrue(button(main)?.dimmed == false, "after $after ms '$main' is not lit:\n" + stage.describe())
        }
    }
    private fun waits(heading: String, main: String) {
        assertTrue(heading(heading), stage.describe())
        assertTrue(button(main)?.dimmed != false, "'$main' is lit before there is a reason:\n" + stage.describe())
    }
    private fun step(number: Int) { stage.engine.store.setupDone = false; stage.open("home") { putExtra("setupPage", number - 1) }; stage.settle(1_500) }

    @Test
    fun `Access stays on the screen once everything is allowed, and Next lights up`() {
        stage.setUp(); stage.allow(false, false, false, false, false)
        step(2); waits("ACCESS", "Next")
        stage.allow(); stage.step(2_000)
        stays("ACCESS", "Next")
    }

    @Test
    fun `the server step stays on the screen once the code is approved, and Next lights up`() {
        val approved = java.util.concurrent.atomic.AtomicBoolean()
        LocalWeb { _, address, _ ->
            if (!address.endsWith("/api/auth/device/token")) 404 to ""
            else if (approved.get()) 200 to """{"access_token":"token","device_id":"this-device","scopes":[]}""" else 400 to """{"detail":"authorization_pending"}"""
        }.forEveryAddress().use { web ->
            stage.setUp(); stage.engine.disconnect()
            stage.engine.store.setText("setup:code", listOf("http://192.0.2.7:8080", "device", "WXYZ-2468", "http://192.0.2.7:8080/pair", System.currentTimeMillis() + 600_000, 5).joinToString("\n"))
            step(3); waits("ROMM SERVER", "Next"); assertTrue(heading("WXYZ-2468"), stage.describe())
            stage.step(6_000); stage.until("the server was asked about the code") { web.asked.isNotEmpty() }
            approved.set(true)
            repeat(40) { if (!stage.engine.store.paired) { stage.step(1_000); Thread.sleep(50) } }
            assertTrue(stage.engine.store.paired, "the approved code never connected the handheld: " + web.asked)
            stays("ROMM SERVER", "Next"); assertTrue(heading("Connected"), stage.describe())
        }
    }

    @Test
    fun `the page of the server setup stays on the screen once the new server is found, and Continue lights up`() {
        val there = java.util.concurrent.atomic.AtomicBoolean()
        Discovery.neighborsForTest = { listOf("192.0.2.5") }
        Discovery.lookForTest = { url, _ -> if (there.get() && url == "http://192.0.2.5:8080") FoundServer(url, "5.5.2", fresh = false) else null }
        HelperPage.fetch = object : HelperFetch { override val state = MutableStateFlow<HelperFetch.State>(HelperFetch.State.Fetched); override fun fetch() = Unit }
        try {
            stage.setUp(); stage.engine.disconnect(); step(3)
            stage.tap(stage.begins("I NEED A SERVER")!!); waits("ROMM SERVER", "Continue"); assertTrue(heading("Waiting for your server"), stage.describe())
            there.set(true)
            repeat(40) { if (!heading("Server found")) { stage.step(1_000); Thread.sleep(50) } }
            stays("ROMM SERVER", "Continue"); assertTrue(heading("Server found"), stage.describe())
        } finally { HelperPage.fetch = null; Discovery.neighborsForTest = null; Discovery.lookForTest = null }
    }

    @Test
    fun `Set up game library stays on the screen once the ticked console is downloaded, and Next is there to press`() {
        stage.library(); step(4)
        stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.tap("Download")
        stage.until("the games are here") { Stage.THERE.all { title -> java.io.File(stage.games, "gba/$title.gba").isFile } }
        stays("SET UP GAME LIBRARY", "Next")
    }

    @Test
    fun `the last step stays on the screen once the first sync is over, and Done lights up`() {
        stage.setUp(); step(6)
        assertTrue(heading("YOUR SAVES") && button("Sync")?.dimmed == false, stage.describe())
        stage.tap(button("Sync")!!)
        val end = System.currentTimeMillis() + 60_000
        while (button("Done")?.dimmed != false && System.currentTimeMillis() < end) { stage.step(1_000); Thread.sleep(50) }
        stays("YOUR SAVES", "Done"); assertFalse(stage.engine.store.setupDone, "setup ended by itself")
    }

    @Test
    fun `the Unlock page stays on the screen once Unlock is done, and Done lights up`() {
        stage.setUp(unlocked = false); stage.open("pairing"); stage.settle(1_500); waits("UNLOCK", "Done")
        stage.unlockNow(); stage.step(3_000)
        stays("UNLOCK", "Done")
    }
}
