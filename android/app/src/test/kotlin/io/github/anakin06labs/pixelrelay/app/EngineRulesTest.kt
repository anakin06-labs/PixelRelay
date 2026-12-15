package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The app's engine, whole, on a PC: the same code the app runs, on a stand-in for Android and a
 * stand-in for the server. This is the layer between the rules (tested in :core) and the screens, where
 * a rule can be right and the app still wrong. Each test is named for the rule it proves; see docs/RULES.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EngineRulesTest {
    private val server = FakeServer().apply { games += FakeServer.Game(5, "gba", "Game"); games += FakeServer.Game(6, "gba", "Other") }
    private lateinit var engine: Engine
    private val saves: File = Files.createTempDirectory("saves").toFile()

    /** A save as an emulator left it some minutes ago. */
    private fun save(folder: File, path: String, seed: Int) =
        File(folder, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }

    private fun until(what: String, seconds: Int = 20, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what" }; Thread.sleep(50) }
    }

    private fun statesOf() = engine.snapshot.value.statuses.associate { it.title to it.state }

    @Before
    fun setUp() {
        Engine.filesAllowed = true
        Engine.transport = server
        engine = Engine.forTest(RuntimeEnvironment.getApplication())
        // The list of emulators is not fetched from the network in a test.
        engine.store.setFlag("listOff", true)
        engine.connect("http://server.test", "token", "this-device")
    }

    @After
    fun tearDown() { Engine.transport = null; Engine.filesAllowed = null }

    // ---- R10 ----

    @Test
    fun `an emulator is added by pointing at its saves folder, and by nothing else`() {
        assertFalse(engine.chosen(Engine.RETROARCH))
        engine.store.setChosen(Engine.RETROARCH, true)
        assertFalse(engine.chosen(Engine.RETROARCH), "ticked without a folder is not added")
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        assertTrue(engine.chosen(Engine.RETROARCH))
        assertEquals(saves.path, engine.given(Engine.RETROARCH))
    }

    // ---- R34 ----

    @Test
    fun `nothing is sent before the first-sync plan, however often a pass runs`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); engine.sync()
        assertEquals(0, server.uploads)
        assertTrue(engine.snapshot.value.awaitingFirstSync)
    }

    @Test
    fun `a plan with nothing to look over starts the first sync by itself`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync starts") { engine.store.firstSyncDone && server.uploads == 1 }
        assertEquals("pixelrelay@mGBA", server.saves.single().slot)
        assertNull(engine.firstPlan.value)
    }

    @Test
    fun `a plan with something to look over waits, is worked out once, and is the same however often it is asked for`() {
        save(saves, "mGBA/Game.srm", 3)
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 })
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the plan is made") { engine.firstPlan.value != null }
        val plan = engine.firstPlan.value!!.getOrThrow()
        assertEquals(GameState.CONFLICT, plan.single().state)
        val asked = server.asked.size
        repeat(3) { engine.compare() }
        Thread.sleep(300)
        assertTrue(plan === engine.firstPlan.value!!.getOrThrow(), "the plan was worked out again")
        assertEquals(asked, server.asked.size, "the server was asked again")
        assertEquals(0, server.uploads)
        assertFalse(engine.store.firstSyncDone)
    }

    @Test
    fun `a plan that cannot be made says so, starts nothing, and can be tried again`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        server.down = true
        engine.compare()
        until("the failure is known") { engine.firstPlan.value?.isFailure == true }
        assertFalse(engine.store.firstSyncDone)
        server.down = false
        engine.compare(again = true)
        until("the first sync starts") { engine.store.firstSyncDone && server.uploads == 1 }
    }

    // ---- R15 ----

    @Test
    fun `changing a folder shows the plan again, and a different save there is asked about, not sent`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        val other = Files.createTempDirectory("other").toFile()
        save(other, "mGBA/Game.srm", 7)
        engine.give(Engine.RETROARCH, other.path, "RetroArch")
        engine.sync()
        assertFalse(engine.store.firstSyncDone, "the plan is owed again after a folder change")
        assertEquals(1, server.uploads)
        engine.compare()
        until("the plan is made") { engine.firstPlan.value != null }
        assertEquals(GameState.CONFLICT, engine.firstPlan.value!!.getOrThrow().single().state)
    }

    @Test
    fun `changing to an empty folder does not stop sync, and the save comes down into it`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        val empty = Files.createTempDirectory("empty").toFile()
        engine.give(Engine.RETROARCH, empty.path, "RetroArch")
        engine.compare()
        until("the plan is made") { engine.firstPlan.value != null }
        assertEquals(GameState.RECEIVED, engine.firstPlan.value!!.getOrThrow().single().state)
        engine.startFirstSync()
        assertTrue(File(empty, "mGBA/Game.srm").isFile)
        assertNull(engine.snapshot.value.problem)
    }

    // ---- R14 ----

    @Test
    fun `removing an emulator takes its saves off every list at once and leaves its files alone`() {
        val file = save(saves, "mGBA/Game.srm", 3)
        val before = file.readBytes()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { statesOf()["Game"] != null }
        engine.remove(Engine.RETROARCH, "RetroArch")
        until("its saves leave the list") { engine.snapshot.value.statuses.isEmpty() }
        assertFalse(engine.chosen(Engine.RETROARCH))
        assertTrue(before.contentEquals(file.readBytes()))
        assertEquals(saves.path, engine.given(Engine.RETROARCH), "the folder is remembered, so adding it again is one press")
    }

    // ---- R21, R22 ----

    @Test
    fun `a folder that appears later is picked up by itself and sent under its own name`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        save(saves, "VBA-M/Other.srm", 4)
        engine.sync()
        assertEquals(setOf("pixelrelay@mGBA", "pixelrelay@VBA-M"), server.saves.map { it.slot }.toSet())
    }

    @Test
    fun `a save from another device comes down into the folder it went up from, made if it is not there`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        val theirs = ByteArray(300) { 5 }
        server.hold(6, "pixelrelay@Snes9x", "Other.srm", theirs)
        engine.sync()
        assertTrue(theirs.contentEquals(File(saves, "Snes9x/Other.srm").readBytes()))
    }

    // ---- R35 ----

    @Test
    fun `a saves folder that has gone is said, loses nothing, and a pass still finishes`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        saves.deleteRecursively()
        engine.sync()
        assertNotNull(engine.snapshot.value.problem)
        assertFalse(engine.snapshot.value.running)
        assertEquals(1, server.saves.size, "nothing on the server was touched")
    }

    // ---- offline ----

    @Test
    fun `with the server out of reach a change is recorded, and sent when it is back`() {
        val file = save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        server.down = true
        file.writeBytes(file.readBytes().also { it[0] = (it[0] + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 300_000)
        engine.sync()
        assertEquals(1, server.saves.size)
        server.down = false
        engine.sync()
        assertEquals(2, server.saves.size)
    }
}
