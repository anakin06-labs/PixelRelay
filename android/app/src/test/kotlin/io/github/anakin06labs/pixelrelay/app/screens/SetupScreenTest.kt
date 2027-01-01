package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.Discovery
import io.github.anakin06labs.pixelrelay.app.FakeServer
import io.github.anakin06labs.pixelrelay.app.FoundServer
import io.github.anakin06labs.pixelrelay.app.GameMover
import io.github.anakin06labs.pixelrelay.app.GamePackage
import io.github.anakin06labs.pixelrelay.app.HelperPage
import io.github.anakin06labs.pixelrelay.app.LibraryStep
import io.github.anakin06labs.pixelrelay.app.LocalWeb
import io.github.anakin06labs.pixelrelay.app.MoveState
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
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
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

    /**
     * Lets the page's time pass, [every] milliseconds at a time, until [so]. What is waited for is asked on other threads, which take as long as
     * the computer gives them: it is waited for itself, and not for a number of turns. A search of the network ends by itself after half a
     * minute; the wait is given up after two of them.
     */
    private fun passes(every: Long = 1_000, so: () -> Boolean) { val end = System.nanoTime() + 60_000_000_000L; while (!so() && System.nanoTime() < end) { stage.step(every); Thread.sleep(20) } }
    private fun button(name: String) = stage.things().firstOrNull { it.name == name }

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
            passes { stage.engine.store.paired }
            assertTrue(stage.engine.store.paired, "the approved code never connected the handheld: " + web.asked)
            stays("ROMM SERVER", "Next"); assertTrue(heading("Connected"), stage.describe())
        }
    }

    @Test
    fun `the page for a player without a server stays on the screen once the new server is found, and Continue lights up`() {
        val there = java.util.concurrent.atomic.AtomicBoolean()
        Discovery.neighborsForTest = { listOf("192.0.2.5") }
        Discovery.lookForTest = { url, _ -> if (there.get() && url == "http://192.0.2.5:8080") FoundServer(url, "5.5.2", fresh = false) else null }
        try {
            stage.setUp(); stage.engine.disconnect(); step(3)
            stage.tap(stage.begins("I NEED A SERVER")!!); waits("ROMM SERVER", "Continue"); assertTrue(heading("Waiting for server"), stage.describe())
            there.set(true)
            passes { heading("Server found") }
            stays("ROMM SERVER", "Continue"); assertTrue(heading("Server found"), stage.describe())
        } finally { Discovery.neighborsForTest = null; Discovery.lookForTest = null }
    }

    @Test
    fun `the page for a player without a server shows every state as it is drawn, on both screens, in setup and from Settings, and with larger text nothing is lost`() {
        val server = java.util.concurrent.atomic.AtomicReference<FoundServer?>(null); val wrong = mutableListOf<String>(); val url = "http://192.0.2.5:8080"
        Discovery.neighborsForTest = { listOf("192.0.2.5") }; Discovery.lookForTest = { url, _ -> server.get()?.takeIf { it.url == url } }
        val steps = listOf("Open PixelRelay Helper on your Windows PC", "Get it: github.com/anakin06-labs/PixelRelay", "Select Set up server", "The app finds the server by itself")
        class Shown(val name: String, val server: FoundServer?, val disko: String, val lines: List<String>, val lit: Boolean = false)
        val states = listOf(
            Shown("steps", null, "Let's set one up.", steps + "Waiting for server" + "PC and handheld on the same network"),
            Shown("account", FoundServer(url, "5.5.2", fresh = true), "Almost there.", steps + "Account required" + "Create in PixelRelay Helper on PC"),
            Shown("found", FoundServer(url, "5.5.2"), "There it is!", steps + "Server found", lit = true),
        )
        try {
            stage.setUp(); stage.engine.disconnect()
            for (text in listOf(1f, 1.3f)) for (size in Size.entries) for (setup in listOf(true, false)) {
                if (!setup && text > 1f) continue
                org.robolectric.RuntimeEnvironment.setFontScale(text); server.set(null)
                stage.engine.store.setupDone = !setup; if (setup) stage.open("home", size) { putExtra("setupPage", 2) } else stage.open("server", size); stage.settle(1_500); stage.tap(stage.begins("I NEED A SERVER")!!); stage.settle(500)
                for (one in states) {
                    val how = "$size, x$text, ${if (setup) "setup" else "Settings"}, ${one.name}"; server.set(one.server)
                    passes { stage.words().any { it.text == one.disko && one.lines.all { want -> stage.words().any { word -> word.text == want } } } }
                    stage.settle(400); val said = stage.words().filter { it.seen.height >= it.bounds.height - 1 }.map { it.text }; stage.picture("need-${one.name}" + (if (setup) "-setup" else "") + if (text > 1f) "-x$text" else "")
                    for (want in one.lines + one.disko + listOf("Setup on a Windows PC", if (setup) "ROMM SERVER" else "SERVER")) if (want !in said) wrong += "$how: '$want' is not to be seen in $said"
                    if (setup != ("3 of 6" in said)) wrong += "$how: the counter"
                    if (button("Continue")?.let { it.pressable && !it.dimmed } != one.lit) wrong += "$how: Continue is " + (if (one.lit) "dim" else "lit")
                    if (text == 1f) wrong += LayoutChecks.all(stage, highlights = stage.things().count { it.highlighted }).map { "$how: $it" }
                }
            }
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f); Discovery.neighborsForTest = null; Discovery.lookForTest = null }
        assertTrue(wrong.isEmpty(), wrong.distinct().joinToString("\n"))
    }

    @Test
    fun `Set up game library stays on the screen once the ticked console is downloaded, and Next is there to press`() {
        stage.library(); step(4)
        stage.tap(stage.begins("Game Boy Advance 6 games")!!); stage.settle(); stage.tap(stage.things().single { it.name == "Download" && it.selected == null })
        stage.until("the games are here") { Stage.THERE.all { title -> java.io.File(stage.games, "gba/$title.gba").isFile } }
        stays("SET UP GAME LIBRARY", "Next")
    }

    @Test
    fun `Set up game library says that the server is not reached for as long as that is so, never that it is reading, and goes on by itself once it answers`() {
        stage.library(); step(4); assertTrue(stage.begins("Game Boy Advance") != null, stage.describe())
        // It goes away after the games were compared, and the library is read again, as after a download that failed.
        stage.server.down = true; stage.engine.library.refreshNow(); val wrong = mutableListOf<String>()
        for (n in 0..12) { stage.step(5_000); stage.settle(); if (!heading("Server not reached") || button("Next")?.dimmed != false || stage.words().any { "Reading" in it.text }) wrong += "after ${n * 5} s: " + stage.words().map { it.text } }
        assertEquals(emptyList(), wrong.take(2))
        stage.server.down = false; passes(2_500) { stage.begins("Game Boy Advance") != null }; stage.settle()
        assertTrue(stage.begins("Game Boy Advance") != null && !heading("Server not reached"), "it did not go on by itself:\n" + stage.describe()); assertTrue(button("Skip")?.dimmed == false)
    }

    @Test
    fun `in the last step the strip, Disko and the cards say the same of the server, no card is without a word, and it ends by itself once a look got through`() {
        val names = listOf("RetroArch", "PPSSPP", "NetherSX2"); stage.setUp(); stage.server.down = true; step(6); stage.tap(button("Sync")!!)
        stage.until("the sync is over") { stage.step(1_000); button("Sync")?.dimmed == false }; stage.settle()
        fun cards() = names.map { name -> stage.things().map { it.name }.firstOrNull { it == name || it.startsWith("$name: ") }.orEmpty() }
        assertTrue(heading("Server not reached") && heading("I can't reach your server."), stage.describe()); assertTrue(cards().all { ": " in it && "Synced" !in it }, cards().toString())
        // It is back: the step goes on by itself, with nothing pressed.
        stage.server.down = false; stage.until("it goes on by itself") { stage.step(1_000); button("Done")?.dimmed == false && !stage.engine.busy }; stage.step(2_000); stage.settle()
        assertFalse(heading("Server not reached") || heading("I can't reach your server."), stage.describe()); assertTrue(cards().all { ": " in it }, cards().toString()); assertTrue(button("Done")?.dimmed == false, stage.describe())
    }

    @Test
    fun `the last step opened again while the server is away says so in its line, by Disko and on the cards alike, and can still be left with Done`() {
        stage.setUp(); step(6); stage.tap(button("Sync")!!); stage.until("the sync is over") { stage.step(1_000); button("Done")?.dimmed == false }; stage.settle()
        fun away() = listOf(heading("Server not reached"), heading("I can't reach your server."), stage.words().none { "saves synced" in it.text || "save synced" in it.text || it.text.startsWith("All set.") })
        fun cards() = stage.things().map { it.name }.filter { name -> listOf("RetroArch: ", "PPSSPP: ", "NetherSX2: ").any(name::startsWith) }
        assertEquals(listOf(false, false, false), away(), stage.describe())
        // Left, the server goes, and the step is opened again: nothing was pressed in it.
        stage.open("home"); stage.server.down = true; stage.engine.pressed = true; stage.engine.sync(); stage.until("it is said") { !stage.engine.busy && stage.engine.standing != io.github.anakin06labs.pixelrelay.app.LookEnd.FINE }
        step(6); stage.step(3_000); stage.settle(); assertEquals(listOf(true, true, true), away(), stage.describe()); assertTrue(cards().size == 3 && cards().none { "Synced" in it }, cards().toString())
        assertTrue(button("Done")?.dimmed == false && button("Sync") == null, "a step that was done holds the player: " + stage.describe())
        stage.server.down = false; stage.engine.sync(); stage.until("the look is over") { !stage.engine.busy }; stage.step(3_000); stage.settle(); assertEquals(listOf(false, false, false), away(), stage.describe())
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

    /** A stand-in for the talk with the helper. */
    private class Helper : GameMover {
        override val state = MutableStateFlow(MoveState()); override val name = "Made-up Handheld"
        override fun prepare() = GamePackage.Run(GamePackage.Content(emptyList(), emptyList()))
        override fun open(run: GamePackage.Run) { state.value = MoveState(MoveState.Stage.WAITING, run) }
        override fun front(on: Boolean) = Unit
        override fun again() { state.value = MoveState(MoveState.Stage.WAITING, state.value.run) }
        override fun leave() { state.value = MoveState() }
    }

    @Test
    fun `a game the server has under another name is recognized after the sync without a second Sync, and one copied there afterward brings Sync back`() {
        val mine = "Legend of Zelda, The - The Minish Cap (USA)"; val data = ByteArray(700) { 9 }
        stage.setUp { stage.server.games += FakeServer.Game(600, "gba", "Zelda Minish Cap", "Zelda Minish Cap.gba"); stage.server.gameData["Zelda Minish Cap"] = data; java.io.File(stage.games, "gba/$mine.gba").apply { parentFile!!.mkdirs(); writeBytes(data) } }
        stage.saveFile(mine).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(400) { 55 }); setLastModified(System.currentTimeMillis() - 600_000) }; step(6)
        fun theirs() = stage.engine.library.flow.value.games.firstOrNull { it.local?.fileName == "$mine.gba" }?.rom?.id
        // The games are read again on a thread of their own, and here only once the sync is over.
        stage.engine.library.readForTest = { Thread.sleep(4_000) }
        stage.press(Key.A); stage.until("the sync is over") { stage.step(1_000); button("Done")?.dimmed == false }; assertEquals(null, theirs())
        stage.until("the game is recognized") { stage.step(500); theirs() == 600L }; stage.engine.library.readForTest = null; stage.step(3_000); stage.settle()
        assertTrue(button("Done")?.dimmed == false && button("Sync") == null && stage.words().any { "synced" in it.text }, stage.describe()); assertTrue(stage.server.saves.any { it.romId == 600L })
        java.io.File(stage.games, "gba/Second Find.gba").writeBytes(ByteArray(64) { 71 }); stage.engine.library.refreshNow(); stage.until("it is said to be missing") { stage.settle(200); stage.things().any { "missing on server" in it.words } }
        stage.server.games += FakeServer.Game(601, "gba", "Second Find", "Second Find.gba"); stage.server.gameData["Second Find"] = ByteArray(64) { 71 }; stage.engine.library.refreshNow(); stage.until("Sync is offered again") { stage.settle(200); button("Sync") != null }
    }

    // UX-SSRV-08
    @Test
    fun `the address of a server is never broken inside its port or its numbers, however long it is`() {
        val wrong = mutableListOf<String>(); stage.setUp(); stage.engine.disconnect(); stage.engine.store.setupDone = false
        try {
            for (url in listOf("http://192.0.2.5:8080", "http://192.0.2.135:8080", "http://198.51.100.135:8080", "http://198.51.100.135:18080", "http://a-server-with-a-long-name.local:8080")) for (size in Size.entries) {
                Discovery.neighborsForTest = { listOf("192.0.2.5") }; Discovery.lookForTest = { asked, _ -> if (asked == "http://192.0.2.5:8080") FoundServer(url, "5.5.2") else null }
                stage.open("home", size) { putExtra("setupPage", 2) }; passes { heading("Found on your network") }; stage.settle()
                val address = url.removePrefix("http://"); val row = stage.words().singleOrNull { it.text.replace("\u200B", "").startsWith("$address ") }; if (row == null) { wrong += "$size: no $address: " + stage.describe(); continue }
                if (url == "http://192.0.2.135:8080" || url.endsWith("18080")) stage.picture("server-address-" + address.replace(':', '-'))
                val text = row.layout!!.layoutInput.text.text; for (n in 0 until row.layout.lineCount - 1) {
                    val end = row.layout.getLineEnd(n); val port = text.lastIndexOf(':')
                    // A long name may go on in a second line. Numbers may not, and no port.
                    if (text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit() && (url.startsWith("http://192.") || end > port) || end - 1 == port) wrong += "$size: '$address' is broken before '${text.substring(end)}'" }
                if (row.dots || row.seen.height < row.bounds.height - 1.5f) wrong += "$size: '$address' is cut"
            }
        } finally { Discovery.neighborsForTest = null; Discovery.lookForTest = null }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `the last step names the games the server lacks, Use helper leads to the helper and back, and once they are there Sync ends it with all set`() {
        LibraryStep.mover = Helper()
        try {
            stage.library(); stage.saveFile(Stage.MISSING).writeBytes(ByteArray(400) { 55 }); stage.saveFile(Stage.MISSING).setLastModified(System.currentTimeMillis() - 600_000)
            fun sync() { stage.press(Key.A); stage.until("the sync is over") { stage.step(1_000); button("Done")?.dimmed == false }; stage.settle() }
            step(6); assertEquals("Sync", stage.highlighted()?.name, stage.describe()); sync(); stage.picture("missing")
            val strip = stage.things().firstOrNull { it.pressable && it.words.contains("1 game missing on server") }; assertTrue(strip != null && strip.highlighted, stage.describe())
            assertTrue(heading("Your server needs these games.") && stage.words().none { "All set" in it.text }, stage.describe()); assertEquals(emptyList(), LayoutChecks.all(stage))
            stage.press(Key.A); stage.until("the helper's page is there") { stage.settle(200); heading("PIXELRELAY HELPER") }; assertTrue(heading("6 of 6"), stage.describe())
            // Nothing came of it: the page stands as it was.
            stage.press(Key.B); stage.settle(1_500); assertTrue(heading("YOUR SAVES") && heading("Your server needs these games."), stage.describe()); assertTrue(stage.highlighted()?.words.orEmpty().contains("1 game missing on server"), stage.describe())
            stage.press(Key.A); stage.until("the helper's page is there") { stage.settle(200); heading("PIXELRELAY HELPER") }; stage.server.games += FakeServer.Game(400, "gba", Stage.MISSING)
            stage.press(Key.B); stage.until("Sync is offered again") { stage.settle(200); button("Sync") != null }; assertEquals("Sync", stage.highlighted()?.name, stage.describe()); sync(); stage.picture("missing-over")
            assertTrue(heading("All set. Saves sync by themselves now."), stage.describe()); assertEquals("Done", stage.highlighted()?.name)
            // Without the helper's page as well: a game that is only here is copied on the PC while the step is open.
            java.io.File(stage.games, "gba/Second Find.gba").writeBytes(ByteArray(64) { 71 }); stage.engine.library.refreshNow(); stage.until("it is said to be missing") { stage.settle(200); stage.things().any { "1 game missing on server" in it.words } }
            stage.server.copiedOnPc("gba", "Second Find.gba"); stage.until("Sync is offered again") { stage.step(5_000); stage.settle(200); button("Sync") != null }
        } finally { LibraryStep.mover = null }
    }

    @Test
    fun `a wrong pairing code is told on the Unlock page, in the row of the code, on both screens`() {
        val way = object : io.github.anakin06labs.pixelrelay.app.DeviceWay {
            override fun port(context: android.content.Context): Int? = null
            override fun pairingPort(context: android.content.Context) = 38_000
            override fun shell(port: Int, command: String, connectMillis: Int, answerMillis: Int) = ""
            override fun pair(port: Int, code: String): Unit = throw java.io.IOException("Could not exchange peer info.")
            override fun pause(millis: Long) = Unit
            override fun onWifi(context: android.content.Context) = true
        }
        for (size in Size.entries) for (light in listOf(false, true)) {
            stage.setUp(unlocked = false); io.github.anakin06labs.pixelrelay.app.ProtectedAccess.wayForTest = way
            val service = org.robolectric.Robolectric.buildService(io.github.anakin06labs.pixelrelay.app.PairingService::class.java).create()
            fun tell(action: String, code: String? = null) = service.get().onStartCommand(android.content.Intent().setAction("io.github.anakin06labs.pixelrelay.$action").also { intent -> if (code != null) android.app.RemoteInput.addResultsToIntent(arrayOf(android.app.RemoteInput.Builder("code").build()), intent, android.os.Bundle().apply { putCharSequence("code", code) }) }, 0, 1)
            try {
                stage.open("pairing", size, light = light); stage.settle(1_500); assertFalse(stage.words().any { "Wrong code" in it.text }, stage.describe())
                tell("PAIR_CODE", "11111"); stage.settle(1_500)
                assertTrue(stage.words().any { it.text == "Wrong code \u00b7 Try again" }, stage.describe()); assertTrue(stage.has("Unlock is used for"), stage.describe()); stage.picture("wrong-code")
                assertEquals(emptyList(), LayoutChecks.laidOut(stage))
                tell("PAIR_CANCEL"); stage.settle(1_500); assertFalse(stage.words().any { "Wrong code" in it.text }, stage.describe())
            } finally { tell("PAIR_CANCEL"); io.github.anakin06labs.pixelrelay.app.ProtectedAccess.wayForTest = null }
            stage.close()
        }
    }

    @Test
    fun `the Unlock page stays on the screen once Unlock is done, and Done lights up`() {
        stage.setUp(unlocked = false); stage.open("pairing"); stage.settle(1_500); waits("UNLOCK", "Done")
        stage.unlockNow(); stage.step(3_000)
        stays("UNLOCK", "Done"); assertTrue(button("B Back") == null, "Back and Done lead to one place"); assertEquals("Done", stage.highlighted()?.name)
        stage.press(Key.B); assertFalse(heading("UNLOCK"), "B does not leave the page: " + stage.describe())
    }

    // ---- PR-SCREEN-7.2: a letter stands only on what its button presses from anywhere ----

    @Test
    fun `the highlight is seen round the main button of every step as the step opens`() {
        stage.setUp(); val wrong = mutableListOf<String>()
        for ((size, light) in looks) for (page in 0..5) {
            stage.engine.store.setupDone = false; stage.open("home", size, light) { putExtra("setupPage", page) }; stage.settle(1_500)
            val on = stage.highlighted() ?: continue; val edge = 4 * on.scale
            // Its outline stands a little outside the button, in the accent.
            val ring = androidx.compose.ui.geometry.Rect(on.bounds.left - edge * 1.5f, on.bounds.center.y - 4, on.bounds.left - 1, on.bounds.center.y + 4)
            if (stage.ink(stage.drawn(), ring, like = { red, green, blue -> red > 220 && green in 90..160 && blue < 60 }) == 0) wrong += "$size light=$light step ${page + 1}: '${on.name}' has the highlight, and nothing is drawn round it"
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `no button of setup or of Unlock carries the letter A, wherever the highlight is`() {
        stage.library(); val wrong = mutableListOf<String>()
        fun look(where: String) { if (stage.words().any { it.text == "A" }) wrong += "$where, with the highlight on '${stage.highlighted()?.name}'" }
        for (page in 0..5) { step(page + 1); look("step ${page + 1}"); for (key in listOf(Key.LEFT, Key.UP, Key.DOWN, Key.DOWN, Key.RIGHT, Key.RIGHT)) { stage.press(key); look("step ${page + 1}") } }
        stage.engine.store.setupDone = true; stage.open("pairing"); stage.settle(1_500); look("Unlock"); for (key in listOf(Key.DOWN, Key.DOWN, Key.RIGHT)) { stage.press(key); look("Unlock") }
        assertEquals(emptyList(), wrong.distinct())
    }

    // ---- PR-SETUP-1: Welcome ----

    private fun welcome(size: Size) {
        stage.setUp(); stage.engine.store.setupDone = false
        // In the light look the black outline of a picture stands apart from the page behind it.
        stage.open("home", size, light = true) { putExtra("setupPage", 0) }; stage.settle(1_500); stage.picture("columns")
        val shot = stage.drawn(); val words = stage.words(); val dp = stage.things().first().scale
        val labels = listOf("1" to "YOU SAVE", "2" to "IT'S KEPT SAFE", "3" to "READY WHEN YOU ARE").map { (number, label) -> (words.single { it.text == number }.bounds.left + words.single { it.text == label }.bounds.right) / 2 }
        val foot = (words.single { it.text == "YOU SAVE" }.bounds.top - 17 * dp).toInt()
        // Each picture, by the first and the last black point of its third of the screen, just above the floor.
        val pictures = (0..2).map { at ->
            val third = shot.width / 3; val black = (at * third until (at + 1) * third).filter { x -> (foot - (45 * dp).toInt() until foot).any { y -> shot.getPixel(x, y).let { android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it) < 40 } } }
            (black.first() + black.last()) / 2f
        }
        val said = "$size: labels at $labels, pictures at $pictures, the middle of the screen is ${shot.width / 2}"
        for (at in 0..2) assertTrue(kotlin.math.abs(labels[at] - pictures[at]) <= 4 * dp, "a label is not under its picture. $said")
        assertTrue(kotlin.math.abs(labels[1] - shot.width / 2) <= 2, said); assertTrue(kotlin.math.abs((labels[1] - labels[0]) - (labels[2] - labels[1])) <= 3, "the three are not equally far apart. $said")
        assertEquals(emptyList(), LayoutChecks.all(stage))
    }

    @Test fun `on Welcome the three pictures stand equally far apart, each label under the middle of its own, on the nearly square screen`() = welcome(Size.NOVA)

    @Test fun `on Welcome the three pictures stand equally far apart, each label under the middle of its own, on the wide screen`() = welcome(Size.DUO)

    // ---- PR-SETUP-1.2: the server ----

    private val found = FoundServer("http://192.0.2.5:8080", "5.5.2")
    /** The server step of a handheld with no server, on a made-up network where [there] answers. */
    private fun serverStep(there: java.util.concurrent.atomic.AtomicReference<FoundServer?>, act: () -> Unit) {
        Discovery.neighborsForTest = { listOf("192.0.2.5") }; Discovery.lookForTest = { url, _ -> there.get()?.takeIf { it.url == url } }
        try { stage.setUp(); stage.engine.disconnect(); step(3); act() } finally { Discovery.neighborsForTest = null; Discovery.lookForTest = null }
    }

    @Test
    fun `the first server page goes on searching for as long as it is open, says so, and shows a server that is switched on later`() {
        val there = java.util.concurrent.atomic.AtomicReference<FoundServer?>(null)
        serverStep(there) {
            val wrong = mutableListOf<String>()
            for (n in 1..20) { stage.step(2_000); Thread.sleep(40); if (!heading("Searching the network")) wrong += "after ${n * 2} s: " + stage.words().map { it.text } }
            assertEquals(emptyList(), wrong.take(2)); stage.picture("searching")
            // The server has its row the moment it answers, and the line under the cards counts it once that search is over: both are waited for.
            there.set(found); passes { heading("Found on your network") && heading("Found 1 server") }
            assertTrue(heading("Found on your network") && heading("Found 1 server"), stage.describe())
        }
    }

    /** The keyboard on the screen comes, or goes: Android tells the page the room it takes. */
    private fun keyboard(open: Boolean) {
        val type = android.view.WindowInsets.Type.ime(); val insets = android.view.WindowInsets.Builder().setInsets(type, android.graphics.Insets.of(0, 0, 0, if (open) 300 else 0)).setVisible(type, open).build()
        stage.activity.window.decorView.dispatchApplyWindowInsets(insets); stage.settle(600)
    }

    @Test
    fun `nothing is searched for while another app is in front, and the search goes on when the page is come back to`() {
        val rounds = java.util.concurrent.atomic.AtomicInteger()
        serverStep(java.util.concurrent.atomic.AtomicReference(null)) {
            Discovery.neighborsForTest = { rounds.incrementAndGet(); listOf("192.0.2.5") }
            fun wait() = repeat(30) { stage.step(1_000); Thread.sleep(10) }
            passes { rounds.get() >= 2 }; assertTrue(rounds.get() >= 2, "the page does not search on: $rounds")
            stage.away(); Thread.sleep(200); val then = rounds.get(); wait(); assertEquals(then, rounds.get(), "it searches behind another app")
            stage.back(); passes { rounds.get() > then }; assertTrue(rounds.get() > then, "it does not go on"); assertTrue(heading("Searching the network"), stage.describe())
        }
    }

    @Test
    fun `with Wi-Fi off the server step says to turn it on, and searches once it is`() {
        val app = org.robolectric.RuntimeEnvironment.getApplication(); val wifi = app.getSystemService(android.net.wifi.WifiManager::class.java); val network = org.robolectric.Shadows.shadowOf(app.getSystemService(android.net.ConnectivityManager::class.java))
        serverStep(java.util.concurrent.atomic.AtomicReference(null)) {
            @Suppress("DEPRECATION") wifi.isWifiEnabled = false; network.setActiveNetworkInfo(null); stage.step(3_000); stage.settle(); stage.picture("wifi-off")
            assertTrue(heading("Turn Wi-Fi on") && !heading("Searching the network"), stage.describe())
            stage.tap(stage.begins("I NEED A SERVER")!!); assertTrue(heading("Turn Wi-Fi on") && !heading("Waiting for server"), stage.describe())
            @Suppress("DEPRECATION") wifi.isWifiEnabled = true; stage.step(3_000); stage.settle(); assertTrue(heading("Waiting for server") && !heading("Turn Wi-Fi on"), stage.describe())
        }
    }

    @Test
    fun `closing the keyboard keeps the address that was typed and its field, with the highlight on Connect, and an empty field leads back to the two cards`() {
        serverStep(java.util.concurrent.atomic.AtomicReference(null)) {
            fun cards() = stage.begins("I HAVE A SERVER") != null
            stage.tap(stage.begins("I HAVE A SERVER")!!); keyboard(true); assertFalse(cards()); assertTrue(heading("Server address"), stage.describe())
            keyboard(false); assertTrue(cards(), "nothing was typed, and the field is still there: " + stage.describe())
            stage.tap(stage.begins("I HAVE A SERVER")!!); keyboard(true); stage.type("192.0.2.77:8080"); keyboard(false); stage.picture("typed")
            assertTrue(heading("Server address") && !cards(), "the field is gone with what was typed: " + stage.describe()); assertTrue(button("Connect")?.dimmed == false, stage.describe())
            // Opened with the controller, what comes next has the highlight.
            stage.press(Key.B); assertTrue(cards(), stage.describe()); var most = 8; while (most-- > 0 && stage.highlighted()?.name?.startsWith("I HAVE A SERVER") != true) stage.press(Key.UP)
            stage.press(Key.A); stage.settle(600); keyboard(true); keyboard(false); assertEquals("Connect", stage.highlighted()?.name, stage.describe())
            // The address is reached from there, with the highlight on it, and a press types in it again.
            stage.press(Key.UP); assertEquals("192.0.2.77:8080", stage.highlighted()?.words, stage.describe()); stage.picture("typed-field"); stage.press(Key.A); stage.settle(600); keyboard(true); stage.type("192.0.2.78:8080"); keyboard(false)
            assertEquals("Connect", stage.highlighted()?.name, stage.describe()); assertTrue(heading("192.0.2.78:8080"), stage.describe())
        }
    }

    @Test
    fun `a server that cannot be connected from the page for a player without one is not called found`() {
        val there = java.util.concurrent.atomic.AtomicReference<FoundServer?>(found)
        serverStep(there) {
            stage.tap(stage.begins("I NEED A SERVER")!!); passes { heading("Server found") }
            there.set(null); stage.tap(button("Continue")!!); passes(200) { heading("Server not found") }
            assertTrue(heading("Server not found") && !heading("Server found") && !heading("There it is!"), stage.describe()); assertTrue(button("Continue")?.dimmed == false, "it cannot be tried again: " + stage.describe())
        }
    }

    @Test
    fun `Continue leads to the list where the network has an old server and the new one still waits for its account`() {
        Discovery.neighborsForTest = { listOf("192.0.2.5", "192.0.2.6") }; Discovery.lookForTest = { url, _ -> listOf(found, FoundServer("http://192.0.2.6:8080", "5.5.2", fresh = true)).firstOrNull { it.url == url } }
        try {
            stage.setUp(); stage.engine.disconnect(); step(3); stage.tap(stage.begins("I NEED A SERVER")!!); passes { button("Continue")?.dimmed == false }
            stage.tap(button("Continue")!!); stage.settle(1_000); assertTrue(heading("Found 2 servers") && heading("I NEED A SERVER"), stage.describe())
        } finally { Discovery.neighborsForTest = null; Discovery.lookForTest = null }
    }

    @Test
    fun `Continue on the page for a player without a server goes on to the code of the server that was found`() {
        LocalWeb { _, address, _ ->
            if (address.endsWith("/api/auth/device/init")) 201 to """{"device_code":"secret","user_code":"WXYZ-2468","verification_path_complete":"/pair?user_code=WXYZ-2468","expires_in":600,"interval":5}""" else 400 to """{"detail":"authorization_pending"}"""
        }.forEveryAddress().use { web ->
            serverStep(java.util.concurrent.atomic.AtomicReference(found)) {
                stage.tap(stage.begins("I NEED A SERVER")!!); passes { heading("Server found") }
                stage.tap(button("Continue")!!); passes(200) { heading("WXYZ-2468") }
                assertTrue(heading("WXYZ-2468"), "it does not lead to the code: " + stage.describe()); assertTrue(web.asked.any { it == "POST http://192.0.2.5:8080/api/auth/device/init" }, web.asked.toString())
                // B leads back one page.
                stage.press(Key.B); assertTrue(heading("Server found"), stage.describe())
            }
        }
    }
}
