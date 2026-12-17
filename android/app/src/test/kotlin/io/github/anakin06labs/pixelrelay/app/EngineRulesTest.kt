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
    private val server = FakeServer().apply { games += FakeServer.Game(5, "gba", "Game"); games += FakeServer.Game(6, "gba", "Other"); games += FakeServer.Game(7, "snes", "Third") }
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
    fun tearDown() { RetroArchRecord.listForTest = null; RetroArchRecord.settingsForTest = null; Foreground.openingsForTest = null; Engine.transport = null; Engine.filesAllowed = null }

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

    @Test
    fun `what was said of the saves in the old folder goes with it`() {
        save(saves, "mGBA/Game.srm", 3); save(saves, "mGBA/Not on the server.srm", 4)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.startFirstSync()
        assertEquals(2, engine.snapshot.value.statuses.size)
        engine.give(Engine.RETROARCH, Files.createTempDirectory("empty").toFile().path, "RetroArch")
        engine.sync()
        assertEquals(emptyList(), engine.snapshot.value.statuses)
    }

    // ---- R17 ----

    private val settings = File(Files.createTempDirectory("ra").toFile(), "retroarch.cfg")
    private fun retroArchSays(saves: File?, states: File? = null) {
        settings.writeText(listOfNotNull("video_driver = \"gl\"", saves?.let { "savefile_directory = \"${it.path}\"" }, states?.let { "savestate_directory = \"${it.path}\"" }).joinToString("\n"))
        RetroArchRecord.settingsForTest = settings
    }
    private fun folder(name: String) = Files.createTempDirectory(name).toFile()

    @Test
    fun `RetroArch's folder is followed by itself, and said afterwards with the reason`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(saves)
        engine.startFirstSync()
        assertEquals(1, server.uploads)
        assertEquals(emptyList(), engine.movedFolders(), "nothing moved, nothing to say")
        val empty = folder("empty")
        retroArchSays(empty)
        engine.sync()
        assertTrue(engine.store.firstSyncDone, "nobody is asked to start again")
        assertEquals(empty.canonicalPath, File(engine.given(Engine.RETROARCH)!!).canonicalPath)
        assertTrue(File(empty, "mGBA/Game.srm").isFile, "the empty folder is filled")
        assertTrue(File(saves, "mGBA/Game.srm").isFile, "the old folder is left as it is")
        assertNull(engine.snapshot.value.problem)
        assertEquals(MovedWhy.CHANGED, engine.movedFolders().single().why)
        assertEquals(saves.path, engine.movedFolders().single().from)
        engine.movedFoldersSeen()
        engine.sync()
        assertEquals(emptyList(), engine.movedFolders(), "said once")
    }

    @Test
    fun `a wrong folder given here is put right, and the reason is that one`() {
        val real = folder("real"); save(real, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(real)
        engine.startFirstSync()
        assertEquals(1, server.uploads, "the save RetroArch really uses is sent")
        assertEquals(MovedWhy.CHOSEN, engine.movedFolders().single().why)
    }

    @Test
    fun `a different save in the folder RetroArch moved to is asked about, not overwritten`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(saves)
        engine.startFirstSync()
        val other = folder("other"); val theirs = save(other, "mGBA/Game.srm", 7); val before = theirs.readBytes()
        retroArchSays(other)
        engine.sync()
        assertEquals(GameState.CONFLICT, statesOf()["Game"])
        assertEquals(1, server.uploads)
        assertTrue(before.contentEquals(theirs.readBytes()))
    }

    @Test
    fun `a folder RetroArch names that is not there stops RetroArch, and the old folder is kept`() {
        val file = save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(saves)
        engine.startFirstSync()
        val card = File(folder("card"), "saves")
        retroArchSays(card)
        save(saves, "mGBA/Game.srm", 5)
        engine.sync()
        assertEquals(saves.path, engine.given(Engine.RETROARCH))
        assertNotNull(engine.retroArchHeld)
        assertNotNull(engine.snapshot.value.problem)
        assertEquals(1, server.uploads, "nothing is sent from a folder RetroArch does not use")
        assertEquals(1, engine.snapshot.value.statuses.size, "its saves are still listed")
        assertFalse(card.exists(), "no folder is made"); assertTrue(file.isFile)
        // The card is back.
        card.mkdirs()
        engine.sync()
        assertNull(engine.retroArchHeld); assertNull(engine.snapshot.value.problem)
        assertTrue(File(card, "mGBA/Game.srm").isFile)
    }

    @Test
    fun `settings that were read before and cannot be read now stop RetroArch`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(saves)
        engine.startFirstSync()
        settings.delete()
        save(saves, "mGBA/Game.srm", 5)
        engine.sync()
        assertNotNull(engine.retroArchHeld)
        assertEquals(1, server.uploads)
        retroArchSays(saves)
        engine.sync()
        assertNull(engine.retroArchHeld)
        assertEquals(2, server.uploads)
    }

    @Test
    fun `settings never readable, or that name no folder, leave the folder that was given`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        RetroArchRecord.settingsForTest = settings
        engine.startFirstSync()
        assertNull(engine.retroArchHeld)
        assertEquals(1, server.uploads)
        retroArchSays(null)
        engine.sync()
        assertNull(engine.retroArchHeld)
        assertEquals(saves.path, engine.given(Engine.RETROARCH))
        assertFalse(engine.followed(states = false), "the user can still change it")
    }

    @Test
    fun `the save states folder is followed too, and an empty one is not taken for deleted states`() {
        val states = folder("states"); save(states, "mGBA/Game.state1", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.giveStates(states.path)
        retroArchSays(saves, states)
        engine.startFirstSync()
        until("the state is sent") { engine.states.value.any { it.onServer } }
        val empty = folder("states2")
        retroArchSays(saves, empty)
        engine.sync()
        until("the state comes down into the new folder") { File(empty, "mGBA/Game.state1").isFile }
        assertEquals(true, engine.movedFolders().single().states)
    }

    // ---- R18 ----

    private fun opened(app: String, vararg at: Long, front: String = "home") { Foreground.openingsForTest = { io.github.anakin06labs.pixelrelay.core.Openings(mapOf(app to at.toList()), front) } }

    @Test
    fun `an emulator opened without a new save no longer counts as all good, until a save or a folder comes`() {
        val now = System.currentTimeMillis()
        val file = File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }); setLastModified(now - 900_000) }
        engine.give("ppsspp", saves.path, "PPSSPP")
        engine.store.setText("use:given:ppsspp", (now - 1_000_000).toString())
        opened("org.ppsspp.ppsspp", now - 600_000, front = "org.ppsspp.ppsspp")
        engine.startFirstSync()
        assertFalse(engine.useOf("ppsspp").noNewSave, "it is still open")
        opened("org.ppsspp.ppsspp", now - 600_000)
        engine.sync()
        assertTrue(engine.useOf("ppsspp").noNewSave)
        assertFalse(engine.useOf("ppsspp").flagged, "once is not a flag")
        assertEquals(emptyList(), engine.unsaidUses())
        file.setLastModified(now - 300_000)
        engine.sync()
        assertFalse(engine.useOf("ppsspp").noNewSave, "a save came")
        opened("org.ppsspp.ppsspp", now - 200_000)
        engine.sync()
        assertTrue(engine.useOf("ppsspp").noNewSave)
        engine.give("ppsspp", folder("moved").path, "PPSSPP")
        assertFalse(engine.useOf("ppsspp").noNewSave, "another folder was given")
    }

    @Test
    fun `it is flagged at the fifth opening in a row, said once on the home page, and a save ends it`() {
        val now = System.currentTimeMillis(); fun ago(hours: Int) = now - hours * 3_600_000L
        val file = File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }); setLastModified(ago(200)) }
        engine.give("ppsspp", saves.path, "PPSSPP")
        engine.store.setText("use:given:ppsspp", ago(300).toString())
        opened("org.ppsspp.ppsspp", ago(100), ago(99), ago(98), ago(76), ago(52), ago(28))
        engine.startFirstSync()
        assertFalse(engine.useOf("ppsspp").flagged, "four days, however many openings")
        assertEquals(emptyList(), engine.unsaidUses())
        opened("org.ppsspp.ppsspp", ago(100), ago(99), ago(98), ago(76), ago(52), ago(28), ago(4))
        engine.sync()
        assertTrue(engine.useOf("ppsspp").flagged)
        assertEquals(listOf("ppsspp"), engine.unsaidUses())
        engine.useSeen("ppsspp")
        opened("org.ppsspp.ppsspp", ago(28), ago(4), ago(1))
        engine.sync()
        assertEquals(emptyList(), engine.unsaidUses(), "said once")
        assertTrue(engine.useOf("ppsspp").flagged, "its own page goes on saying it")
        file.setLastModified(now - 300_000)
        engine.sync()
        assertFalse(engine.useOf("ppsspp").flagged); assertFalse(engine.useOf("ppsspp").noNewSave)
    }

    @Test
    fun `both numbers can be changed, and what was counted is counted again by them`() {
        val now = System.currentTimeMillis(); fun ago(hours: Int) = now - hours * 3_600_000L
        File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }); setLastModified(ago(200)) }
        engine.give("ppsspp", saves.path, "PPSSPP")
        engine.store.setText("use:given:ppsspp", ago(300).toString())
        opened("org.ppsspp.ppsspp", ago(10), ago(8), ago(6))
        assertEquals(5, engine.flagAfter); assertEquals(12, engine.flagHours)
        engine.startFirstSync()
        assertFalse(engine.useOf("ppsspp").flagged)
        engine.flagAfter = 3
        assertFalse(engine.useOf("ppsspp").flagged, "they are still one opening")
        engine.flagHours = 2
        engine.sync()
        assertTrue(engine.useOf("ppsspp").flagged)
        engine.flagAfter = 4
        assertFalse(engine.useOf("ppsspp").flagged)
        engine.flagAfter = 0; assertEquals(1, engine.flagAfter, "never none")
    }

    @Test
    fun `without usage access nothing is claimed of an emulator`() {
        val at = System.currentTimeMillis() / 1000 * 1000 - 900_000
        File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }); setLastModified(at) }
        engine.give("ppsspp", saves.path, "PPSSPP")
        Foreground.openingsForTest = { null }
        engine.startFirstSync()
        val use = engine.useOf("ppsspp")
        assertFalse(use.noNewSave); assertFalse(use.known)
        assertEquals(at, use.savedAt)
    }

    @Test
    fun `RetroArch is not asked about while its folder is followed`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.store.setText("use:given:retroarch", "1")
        opened("com.retroarch.aarch64", System.currentTimeMillis() - 60_000)
        retroArchSays(saves)
        engine.startFirstSync()
        assertFalse(engine.useOf(Engine.RETROARCH).noNewSave)
        retroArchSays(null)
        engine.sync()
        assertTrue(engine.useOf(Engine.RETROARCH).noNewSave, "its folder is the user's to change again")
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
    fun `a folder that appears later is picked up by itself and its saves are sent`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        save(saves, "VBA-M/Other.srm", 4)
        engine.sync()
        assertEquals(listOf("pixelrelay@mGBA", "pixelrelay@VBA-M"), server.saves.map { it.slot })
    }

    @Test
    fun `a save from another device comes down into the folder it went up from, made if it is not there`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 }
        val theirs = ByteArray(300) { 5 }
        server.hold(7, "pixelrelay@Snes9x", "Third.srm", theirs)
        engine.sync()
        assertTrue(theirs.contentEquals(File(saves, "Snes9x/Third.srm").readBytes()))
    }

    @Test
    fun `a save from another device comes down into the folder RetroArch plays the game from`() {
        File(saves, "gpSP").mkdirs(); File(saves, "VBA-M").mkdirs()
        val list = File(Files.createTempDirectory("list").toFile(), "content_history.lpl")
        list.writeText("{\"items\":[{\"path\":\"/ROMs/gba/Other.zip\",\"core_name\":\"Nintendo - Game Boy Advance (gpSP)\"}]}")
        RetroArchRecord.listForTest = list
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        val theirs = ByteArray(300) { 5 }
        server.hold(6, "pixelrelay@VBA-M", "Other.srm", theirs)
        engine.startFirstSync()
        assertTrue(theirs.contentEquals(File(saves, "gpSP/Other.srm").readBytes()))
        assertFalse(File(saves, "VBA-M/Other.srm").exists())
    }

    @Test
    fun `a game keeps its slot on the server when this device plays it with another core`() {
        server.hold(5, "pixelrelay@gpSP", "Game.srm", ByteArray(400) { (it * 3 % 250 + 1).toByte() })
        val file = save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.startFirstSync()
        assertEquals(GameState.IN_SYNC, statesOf()["Game"])
        play(file); engine.sync()
        assertEquals(GameState.SENT, statesOf()["Game"])
        assertEquals(listOf("pixelrelay@gpSP", "pixelrelay@gpSP"), server.saves.map { it.slot })
    }

    @Test
    fun `of what earlier versions filed by folder, the newest is the save`() {
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 5 })
        server.hold(5, "pixelrelay@gpSP", "Game.srm", ByteArray(400) { 6 })
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.startFirstSync()
        assertTrue(ByteArray(400) { 6 }.contentEquals(File(saves, "gpSP/Game.srm").readBytes()))
        assertEquals(1, engine.snapshot.value.statuses.size)
    }

    // ---- R43 ----

    @Test
    fun `a save sent by another device is noticed without being told`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        assertFalse(engine.serverMoved(), "nothing is looked for before the first sync has started")
        engine.startFirstSync()
        engine.serverMoved()
        assertFalse(engine.serverMoved(), "nothing has changed")
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 7 })
        assertTrue(engine.serverMoved())
        assertFalse(engine.serverMoved(), "said once")
        engine.store.pausedAll = true
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 8 })
        val asked = server.asked.size
        assertFalse(engine.serverMoved()); assertEquals(asked, server.asked.size, "a paused app asks nothing")
        engine.store.pausedAll = false
        server.down = true
        assertFalse(engine.serverMoved(), "a server out of reach has not moved")
        server.down = false
        assertTrue(engine.serverMoved())
    }

    // ---- R60 ----

    @Test
    fun `a state goes as soon as the emulator is left, and one sent by another device is noticed`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.startFirstSync()
        until("the first sync") { server.uploads == 1 }
        val folder = Files.createTempDirectory("states").toFile()
        File(folder, "mGBA").mkdirs()
        engine.giveStates(folder.path)
        File(folder, "mGBA/Game.state").apply { writeBytes(ByteArray(900) { 5 }); setLastModified(System.currentTimeMillis() - 10_000) }
        engine.closedAt = System.currentTimeMillis()
        engine.sync()
        until("the state goes up") { server.states.isNotEmpty() }
        engine.serverMoved()
        assertFalse(engine.serverMoved(), "nothing has changed")
        server.holdState(5, "Game.state", ByteArray(900) { 6 })
        assertTrue(engine.serverMoved())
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

    @Test
    fun `a plan made before a folder was given is let go of`() {
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        // A plan is on show, and the first sync has not been started.
        engine.askAgain()
        engine.firstPlan.value = Result.success(emptyList())
        val other = Files.createTempDirectory("ppsspp").toFile()
        engine.give("ppsspp", other.path, "PPSSPP")
        assertEquals(null, engine.firstPlan.value, "Start would sync an emulator the plan never showed")
    }

    @Test
    fun `before the first sync no save is called synced`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 && engine.snapshot.value.statuses.any { it.state in SYNCED } }
        // The server is connected afresh: what an earlier sync said is no longer known to be so.
        engine.askAgain()
        assertEquals(emptyList(), engine.snapshot.value.statuses.filter { it.state in SYNCED }.map { it.title }, "saves called synced before the first sync")
    }

    // ---- R76, R77: what is said outside the app ----

    private val app get() = RuntimeEnvironment.getApplication()
    private val main get() = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
    private fun pass(millis: Long) = main.idleFor(java.time.Duration.ofMillis(millis))
    private fun overScreen(): Int =
        (org.robolectric.shadow.api.Shadow.extract<Any>(app.getSystemService(android.view.WindowManager::class.java)) as org.robolectric.shadows.ShadowWindowManagerImpl).views.size
    private fun toasts() = org.robolectric.shadows.ShadowToast.shownToastCount()
    private fun toast() = org.robolectric.shadows.ShadowToast.getTextOfLatestToast()

    /** Synced once, with whatever that said out of the way. */
    private fun synced(onTop: Boolean): File {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(onTop)
        Feedback.reset()
        val file = save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the first sync") { server.uploads == 1 && engine.snapshot.value.statuses.any { it.state in SYNCED } }
        engine.sync()
        pass(20_000)
        org.robolectric.shadows.ShadowToast.reset()
        assertEquals(0, overScreen())
        return file
    }
    private fun play(file: File) { file.writeBytes(file.readBytes().also { it[0] = (it[0] + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 300_000) }
    private fun clash(file: File) {
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { (it * 7 % 250 + 1).toByte() })
        file.writeBytes(ByteArray(400) { (it * 11 % 250 + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 300_000)
        engine.sync()
        assertEquals(1, engine.snapshot.value.needUser.size)
    }

    @Test
    fun `a save that goes is an arrow up, then a check mark`() {
        play(synced(onTop = true)); engine.sync()
        pass(300)
        assertEquals(Mark.UP to "Game", Feedback.shown); assertEquals(1, overScreen())
        pass(1_200)
        assertEquals(Mark.DONE to "Game", Feedback.shown)
        pass(5_000)
        assertEquals(0, overScreen()); assertEquals(0, toasts())
    }

    @Test
    fun `a save that comes is an arrow down, then a check mark`() {
        val file = synced(onTop = true)
        server.hold(5, "pixelrelay@mGBA", "Game.srm", file.readBytes().also { it[0] = (it[0] + 1).toByte() })
        engine.sync()
        pass(300)
        assertEquals(Mark.DOWN to "Game", Feedback.shown)
        pass(1_200)
        assertEquals(Mark.DONE to "Game", Feedback.shown)
    }

    @Test
    fun `several saves are one pop-up, with their number`() {
        play(synced(onTop = true)); save(saves, "mGBA/Other.srm", 5)
        engine.sync()
        pass(300)
        assertEquals(Mark.UP to "2 games", Feedback.shown); assertEquals(1, overScreen())
    }

    @Test
    fun `a save that cannot go for want of a connection is a pause mark, never a check mark`() {
        val file = synced(onTop = true)
        server.down = true
        play(file); engine.sync()
        val seen = mutableListOf<Mark?>()
        repeat(40) { pass(100); seen += Feedback.shown?.first }
        assertTrue(Mark.PAUSED in seen, "no pause mark: $seen"); assertFalse(Mark.DONE in seen, "a check mark for a save that did not go")
        // Said once, not on every look while the server is away.
        pass(5_000); engine.sync(); pass(300)
        assertEquals(0, overScreen())
    }

    @Test
    fun `a save that needs a decision is Disko at the edge alone, for a few seconds, and again at a reminder`() {
        clash(synced(onTop = true))
        pass(500)
        assertTrue(Feedback.peekShown, "Disko is not at the edge"); assertEquals(1, overScreen(), "something as well as Disko"); assertEquals(0, toasts())
        pass(10_000)
        assertEquals(0, overScreen(), "he stays")
        engine.sync(); pass(500)
        assertEquals(0, overScreen(), "he comes back without a reason")
        Feedback.remind(app, overGame = true); pass(500)
        assertEquals(0, overScreen(), "he is over a game")
        pass(120_000)
        Feedback.remind(app, overGame = false); pass(500)
        assertTrue(Feedback.peekShown, "no reminder")
        pass(10_000)
        Feedback.waiting(app, emptyList())
        pass(120_000); Feedback.remind(app, overGame = false); pass(500)
        assertEquals(0, overScreen(), "he comes back for a save that is settled")
    }

    @Test
    fun `where the app may not appear over others, a save that moved is Android's own message`() {
        val file = synced(onTop = false)
        play(file); engine.sync(); pass(500)
        assertEquals("\u2191 \u2713 Game", toast()); assertEquals(1, toasts()); assertEquals(0, overScreen())
        server.hold(5, "pixelrelay@mGBA", "Game.srm", file.readBytes().also { it[0] = (it[0] + 1).toByte() })
        engine.sync(); pass(500)
        assertEquals("\u2193 \u2713 Game", toast()); assertEquals(2, toasts())
    }

    @Test
    fun `where the app may not appear over others, a connection lost is Android's own message`() {
        val file = synced(onTop = false)
        server.down = true
        play(file); engine.sync(); pass(500)
        assertEquals("Game, waiting for connection", toast()); assertEquals(1, toasts())
    }

    @Test
    fun `where the app may not appear over others, a decision is Android's own message, and again at a reminder`() {
        clash(synced(onTop = false)); pass(500)
        assertEquals("Game needs your decision", toast()); assertEquals(1, toasts()); assertEquals(0, overScreen())
        pass(120_000)
        Feedback.remind(app, overGame = false); pass(500)
        assertEquals(2, toasts())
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
