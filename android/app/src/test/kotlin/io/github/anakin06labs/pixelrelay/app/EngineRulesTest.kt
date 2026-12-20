package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.HttpResponse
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
        Emulators.forgetForTest(RuntimeEnvironment.getApplication())
        engine.connect("http://server.test", "token", "this-device")
    }

    @After
    fun tearDown() { Foreground.frontForTest = null; Engine.lookEveryMillis = 30_000L; RetroArchRecord.listForTest = null; RetroArchRecord.settingsForTest = null; Foreground.openingsForTest = null; Engine.transport = null; Engine.filesAllowed = null }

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

    // ---- R13 ----

    @Test
    fun `every emulator the app calls working is one the device checks prove with a real save`() {
        val proven = File("../qa/emulators.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split(' ') }
        assertEquals((SaveSources.all.map { it.id } + Engine.CARD_EMULATORS + Engine.RETROARCH).toSet(), proven.map { it[0] }.toSet())
        assertEquals(Engine.CARD_EMULATORS, proven.filter { it[1] == "card" }.map { it[0] }.toSet())
    }

    // ---- R12 ----

    @Test
    fun `the pairing step names both presses, in order`() {
        val hint = PairingService.PAIR_HINT
        assertTrue(hint.indexOf("Wireless debugging") in 0 until hint.indexOf("Pair device with pairing code"))
    }

    // ---- R29 ----

    @Test
    fun `the README names the same game files for each emulator as the app does`() {
        val rows = File("../../README.md").readLines().filter { it.startsWith("| ") && it.count { c -> c == '|' } == 5 }.map { row -> row.split('|').map { it.trim() } }
        fun said(emulator: String, system: String? = null) = rows.single { it[1].split(", ").first() == emulator && (system == null || it[2] == system) }[4]
        for (source in SaveSources.all.filter { it.emulator != Engine.RETROARCH }) assertEquals(source.gameFiles, said(Emulators.nameOf(source.emulator)), source.id)
        assertEquals(SaveSources.of("ppsspp-core")!!.gameFiles, said("RetroArch", "PSP"))
        assertEquals(SaveSources.of("dolphin-core")!!.gameFiles, said("RetroArch", "GameCube"))
        assertEquals(SaveSources.gameFiles(Engine.RETROARCH), said("RetroArch", "Many"))
        for (card in Engine.CARD_EMULATORS) assertTrue(SaveSources.gameFiles(card) == rows.single { card in it[1].lowercase().split(", ") }[4], card)
    }

    // ---- R28 ----

    @Test
    fun `a clock file beside a RetroArch save reaches the server with it`() {
        save(saves, "mGBA/Game.srm", 3)
        File(saves, "mGBA/Game.rtc").writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare()
        until("the save and its clock are sent") { server.saves.size == 2 }
        assertEquals(setOf("pixelrelay@mGBA", "pixelrelay-beside"), server.saves.map { it.slot }.toSet())
        assertEquals("Game.rtc", server.saves.single { it.slot == "pixelrelay-beside" }.fileName)
        // The save's own line, and what the app shows of it, hold nothing but the save.
        until("the look has ended") { !engine.snapshot.value.running && engine.snapshot.value.statuses.isNotEmpty() }
        assertEquals(1, engine.snapshot.value.statuses.size)
    }

    // ---- R19 ----

    /** melonDS, never added before, is pointed at [place]: any level above where its saves are. */
    private fun pointMelonDsAt(place: File) {
        server.games += FakeServer.Game(8, "nds", "Fourth"); Engine.lookEveryMillis = 0
        engine.give("melonds", place.path, "melonDS")
    }
    /** A look, and the plan it owes after a folder was given: one with nothing to look over starts the sync by itself. */
    private fun look() { engine.sync(); engine.compare(); until("the plan is settled") { engine.store.firstSyncDone || engine.firstPlan.value != null }; engine.sync() }
    private fun sentFourth() = server.saves.any { it.romId == 8L }

    @Test
    fun `an emulator pointed at a place above its saves is synced from where they are, and the place is said`() {
        val place = Files.createTempDirectory("card").toFile()
        save(place, "emu/files/saves/Fourth.sav", 9); save(place, "emu/files/config.ini", 2); save(place, "Pictures/a.png", 4)
        pointMelonDsAt(place)
        look()
        assertEquals(File(place, "emu/files/saves"), File(engine.given("melonds")!!))
        assertFalse(engine.looking("melonds"))
        until("the save found there is sent") { sentFourth() }
        assertTrue(engine.activity.entries().any { "found in" in it.second && "melonDS" in it.second }, engine.activity.entries().takeLast(4).toString())
    }

    @Test
    fun `with no save yet nothing is claimed, and a save that appears later is found by itself`() {
        val place = Files.createTempDirectory("card").toFile()
        save(place, "files/config.ini", 2)
        pointMelonDsAt(place)
        look()
        assertTrue(engine.looking("melonds"))
        assertFalse(sentFourth())
        assertTrue(engine.snapshot.value.statuses.none { it.source == "melonds" })
        // The emulator is played for the first time: nobody tells the app anything.
        save(place, "files/saves/Fourth.sav", 9)
        engine.sync(); engine.sync()
        assertEquals(File(place, "files/saves"), File(engine.given("melonds")!!))
        until("the new save is sent") { sentFourth() }
    }

    @Test
    fun `saves found in two folders are asked about, and nothing moves until one is chosen`() {
        val place = Files.createTempDirectory("card").toFile()
        save(place, "files/saves/Fourth.sav", 9); save(place, "backup/old saves/Fourth.sav", 5)
        pointMelonDsAt(place)
        look()
        assertEquals(setOf(File(place, "files/saves"), File(place, "backup/old saves")), engine.severalPlaces("melonds").map(::File).toSet())
        assertFalse(sentFourth())
        // The user says which: that folder is the one, and the other is left exactly as it is.
        engine.give("melonds", File(place, "files/saves").path, "melonDS")
        look()
        assertTrue(engine.severalPlaces("melonds").isEmpty())
        until("the chosen folder's save is sent") { sentFourth() }
        assertTrue(File(place, "backup/old saves/Fourth.sav").isFile)
    }

    // ---- R45 ----

    private val retroArchApp = "com.retroarch.aarch64"
    private fun retroArchOpen(): InstalledEmulator {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare(); until("the first sync") { server.uploads == 1 && !engine.snapshot.value.running }
        // The game is played and saved: from then on the folder is known to be the one RetroArch saves in.
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        until("the save made in the emulator is sent") { server.uploads == 2 && !engine.snapshot.value.running }
        return InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
    }

    @Test
    fun `an emulator that opens with its saves in place is told so`() {
        val app = retroArchOpen()
        Foreground.frontForTest = { retroArchApp }
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
        // Asked again with nothing changed anywhere, the answer is the same, and it costs one question to the server.
        val before = server.asked.size
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
        assertEquals(1, server.asked.size - before)
    }

    @Test
    fun `one that opens while a newer save is on the server is told which game, and the save lands once it is left`() {
        val app = retroArchOpen()
        val newer = ByteArray(400) { (it * 5 % 250 + 1).toByte() }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", newer)
        Foreground.frontForTest = { retroArchApp }
        assertEquals(Engine.OpenAnswer.Newer(listOf("Game")), engine.atOpen(app))
        // Nothing was put in under the open emulator.
        assertFalse(File(saves, "mGBA/Game.srm").readBytes().contentEquals(newer))
        Foreground.frontForTest = { "home" }
        engine.sync()
        assertTrue(File(saves, "mGBA/Game.srm").readBytes().contentEquals(newer))
        Foreground.frontForTest = { retroArchApp }
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
    }

    @Test
    fun `with the server out of reach that is the answer, never that all is well`() {
        val app = retroArchOpen()
        Foreground.frontForTest = { retroArchApp }
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
        server.down = true
        assertEquals(Engine.OpenAnswer.Away, engine.atOpen(app))
    }

    @Test
    fun `switched off, nothing is said, and nothing else is ever met with silence`() {
        val app = retroArchOpen()
        Foreground.frontForTest = { retroArchApp }
        engine.store.setFlag("openOff", true)
        assertNull(engine.atOpen(app))
        engine.store.setFlag("openOff", false)
        // Paused, not set up, or one the app cannot look after yet: none of them is in sync, and that is the answer.
        engine.store.setPaused(Engine.RETROARCH, true)
        assertEquals(Engine.OpenAnswer.NotAll, engine.atOpen(app))
        engine.store.setPaused(Engine.RETROARCH, false)
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
        fun other(id: String) = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", id, null)
        assertEquals(Engine.OpenAnswer.NotAll, engine.atOpen(other("ppsspp")))
        assertEquals(Engine.OpenAnswer.NotAll, engine.atOpen(other("eden")))
    }

    @Test
    fun `up to date is said only when every game of the emulator is in sync`() {
        val app = retroArchOpen()
        Foreground.frontForTest = { "home" }
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
        // One game that is only on this device, among however many that are in sync, and it is not so.
        val stray = save(saves, "mGBA/Only here.srm", 9)
        engine.sync()
        assertEquals(Engine.OpenAnswer.NotAll, engine.atOpen(app))
        stray.delete(); engine.sync()
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
        // A save that wants a decision, and it is not so.
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6)
        engine.sync()
        assertTrue(engine.snapshot.value.needUser.isNotEmpty())
        assertEquals(Engine.OpenAnswer.NotAll, engine.atOpen(app))
    }

    @Test
    fun `a folder is the emulator's own only once it has been seen to save there`() {
        // Saves that were lying in a folder and went up at the first sync say nothing about who writes there: it may be a copy.
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare(); until("the first sync") { server.uploads == 1 && !engine.snapshot.value.running }
        val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        assertFalse(engine.live(Engine.RETROARCH))
        assertEquals(Engine.OpenAnswer.NotAll, engine.atOpen(app))
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        until("the save made in the emulator is sent") { server.uploads == 2 && !engine.snapshot.value.running }
        assertTrue(engine.live(Engine.RETROARCH))
        assertEquals(Engine.OpenAnswer.UpToDate, engine.atOpen(app))
        // Pointed somewhere else, it has to be seen again.
        engine.give(Engine.RETROARCH, Files.createTempDirectory("elsewhere").toFile().path, "RetroArch")
        assertFalse(engine.live(Engine.RETROARCH))
    }

    // ---- R46 ----

    @Test
    fun `an emulator that could be synced and is not is asked for, until it is set up or told not to be`() {
        fun app(id: String, name: String) = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", name, null)
        val here = listOf(app("melonds", "melonDS"), app("ppsspp", "PPSSPP"), app("eden", "Eden"))
        // One the app cannot look after yet is not something the user can do anything about.
        assertEquals(listOf("melonds", "ppsspp"), engine.notSetUp(here).map { it.emulator.id })
        engine.give("melonds", Files.createTempDirectory("ds").toFile().path, "melonDS")
        assertEquals(listOf("ppsspp"), engine.notSetUp(here).map { it.emulator.id })
        engine.doNotSync("ppsspp", "PPSSPP")
        assertTrue(engine.notSetUp(here).isEmpty())
        // Changing their mind is giving it a folder: it is then looked after like any other.
        engine.give("ppsspp", Files.createTempDirectory("psp").toFile().path, "PPSSPP")
        assertFalse(engine.skipped("ppsspp")); assertTrue(engine.chosen("ppsspp"))
    }

    // ---- R27 ----

    @Test
    fun `a Switch emulator is Soon, and one added before is no longer looked after`() {
        assertFalse(Emulators.synced("eden"))
        val folder = Files.createTempDirectory("eden").toFile()
        save(folder, "0000000000000000/0123456789ABCDEFFEDCBA9876543210/0100DCD01F306000/saveData.yc", 3)
        engine.give("eden", folder.path, "Eden")
        assertFalse(engine.chosen("eden"))
        engine.sync()
        assertEquals(0, server.uploads)
        assertTrue(engine.snapshot.value.statuses.none { it.source == "eden" })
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

    // ---- R61 ----

    private val smash = "00040000000EDF00.01.cst"

    /** Azahar added, with a game of its own here and on the server, and one real-looking state in a folder not yet given. */
    private fun n3dsStates(): File {
        three()
        server.games += FakeServer.Game(9, "3ds", "Smash")
        // A 3DS game file says which title it is at a fixed place: the same number its states are named by.
        File(roms, "3ds/Smash.3ds").apply { parentFile.mkdirs(); writeBytes(ByteArray(0x200).also { "NCSD".toByteArray().copyInto(it, 0x100); byteArrayOf(0x00, 0xDF.toByte(), 0x0E, 0x00).copyInto(it, 0x108) }) }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give("azahar", Files.createTempDirectory("azahar").toFile().path, "Azahar")
        return Files.createTempDirectory("3ds-states").toFile().also { File(it, smash).apply { writeBytes(ByteArray(900) { 5 }); setLastModified(System.currentTimeMillis() - 600_000) } }
    }

    @Test
    fun `an emulator's states sync once its states folder is given, and its saves never wait for it`() {
        val folder = n3dsStates()
        // No states folder yet: saves have synced all the same, and no state has gone anywhere.
        assertTrue(server.saves.any { it.romId == 8L })
        engine.syncStatesSoon(); Thread.sleep(400)
        assertTrue(server.states.isEmpty())
        engine.giveStatesOf("azahar", folder.path)
        until("the state goes up") { engine.syncStatesSoon(); server.states.keys == setOf("9/$smash") }
        assertTrue(engine.states.value.any { it.romId == 9L && it.slot == "1" })
        // Another device saved over that slot later: it arrives, under the name Azahar reads.
        server.holdState(9, smash, ByteArray(700) { 9 })
        engine.syncStatesSoon()
        until("the newer state arrives") { File(folder, smash).length() == 700L }
        // RetroArch's own states are not mixed up with it.
        assertTrue(engine.states.value.none { it.romId == 5L })
    }

    @Test
    fun `a states folder taken away again leaves the states on both sides as they are`() {
        val folder = n3dsStates()
        engine.giveStatesOf("azahar", folder.path)
        until("the state goes up") { engine.syncStatesSoon(); server.states.keys == setOf("9/$smash") }
        engine.giveStatesOf("azahar", null)
        until("its states leave the list") { engine.states.value.isEmpty() }
        assertEquals(900L, File(folder, smash).length())
        assertEquals(setOf("9/$smash"), server.states.keys.toSet())
        // Saves go on as before.
        val before = server.saves.size
        save(File(engine.given("melonds")!!), "Fourth.sav", 11); engine.sync()
        until("a save still goes") { server.saves.size == before + 1 }
        // Given again, nothing is lost.
        engine.giveStatesOf("azahar", folder.path)
        until("it is listed again") { engine.states.value.any { it.romId == 9L } }
        assertEquals(900L, File(folder, smash).length())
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

    // ---- R33 ----

    private fun versionsOf(key: String) = engine.ledger.record(key)!!.versions

    @Test
    fun `an earlier save kept here is put back, reaches the server, and the one it replaces can be put back too`() {
        val file = synced(onTop = true)
        val first = file.readBytes()
        play(file); engine.sync()
        val second = file.readBytes()
        val status = engine.snapshot.value.statuses.single { it.title == "Game" }
        val (older, newer) = versionsOf(status.key).sortedBy { it.seenAtMillis }.map { it.hash }
        assertNull(engine.restoreKeptVersion(status, older))
        assertTrue(first.contentEquals(file.readBytes()), "the earlier save is not in place")
        assertTrue(first.contentEquals(server.saves.last().data), "the server does not have it")
        engine.sync()
        assertTrue(first.contentEquals(file.readBytes()), "an ordinary look undid it"); assertEquals(0, engine.snapshot.value.needUser.size)
        assertNull(engine.restoreKeptVersion(status, newer))
        assertTrue(second.contentEquals(file.readBytes()))
    }

    @Test
    fun `an earlier save that could not be put back says why, and is never called restored`() {
        val file = synced(onTop = true)
        play(file); engine.sync()
        val status = engine.snapshot.value.statuses.single { it.title == "Game" }
        val first = versionsOf(status.key).minByOrNull { it.seenAtMillis }!!.hash
        val away = File(saves.path + "-away")
        assertTrue(saves.renameTo(away))
        assertNotNull(engine.restoreKeptVersion(status, first), "a folder that is gone")
        assertFalse(saves.exists(), "the folder was made again")
        assertTrue(away.renameTo(saves))
        assertNotNull(engine.restoreKeptVersion(status, "0000"), "a version that is not kept")
        engine.sync()
        assertEquals(0, engine.snapshot.value.needUser.size)
    }

    // ---- R35 ----

    /** RetroArch, PokeDaisy and melonDS, each synced once. Their files. */
    private fun three(): List<File> {
        server.games += FakeServer.Game(8, "nds", "Fourth")
        val pokemon = Files.createTempDirectory("pokedaisy").toFile(); val ds = Files.createTempDirectory("melonds").toFile()
        val files = listOf(save(saves, "mGBA/Game.srm", 3), save(pokemon, "Other.sav", 5), save(ds, "Fourth.sav", 7))
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.give("pokedaisy", pokemon.path, "PokeDaisy"); engine.give("melonds", ds.path, "melonDS")
        engine.compare()
        until("the first sync") { server.uploads == 3 && !engine.snapshot.value.running }
        return files
    }
    private fun sentSince(before: Int) = server.saves.drop(before).map { it.romId }.sorted()

    @Test
    fun `an emulator whose folder is gone stops no other, whichever it is`() {
        val games = listOf(5L, 6L, 8L)
        val files = three()
        for ((index, gone) in files.withIndex()) {
            val folder = if (index == 0) saves else gone.parentFile
            val away = File(folder.path + "-away"); val before = server.saves.size
            assertTrue(folder.renameTo(away))
            for (file in files) if (file != gone) play(file)
            engine.sync()
            assertEquals(games - games[index], sentSince(before), "with ${folder.name} gone")
            assertTrue(away.renameTo(folder))
            engine.sync()
        }
    }

    @Test
    fun `an emulator whose look goes wrong in any way stops no other, and the server is not called away`() {
        val files = three()
        val wrong = listOf(HttpResponse(500, "{}".toByteArray()), HttpResponse(200, "<html>Sign in</html>".toByteArray()), HttpResponse(200, "{}".toByteArray()))
        for (answer in wrong) for (turn in 1..3) {
            // Only the one question goes wrong: the first emulator's, then the second's, then the third's.
            var asked = 0
            server.trouble = { if (it.startsWith("GET /api/saves") && ++asked == turn) answer else null }
            val before = server.saves.size
            files.forEach(::play)
            engine.sync()
            server.trouble = { null }
            assertEquals(2, sentSince(before).distinct().size, "when question $turn is answered ${answer.code} ${answer.text}: ${sentSince(before)}")
            assertFalse(engine.snapshot.value.problem.orEmpty().startsWith("Offline"), "the server is said to be away: ${engine.snapshot.value.problem}")
            engine.sync()
            assertEquals(listOf(5L, 6L, 8L), sentSince(before).distinct(), "the next look puts it right")
        }
    }

    @Test
    fun `an error on this device in RetroArch's part of a look stops no other emulator`() {
        val files = three()
        val before = server.saves.size
        files.forEach(::play)
        RetroArchRecord.listForTest = object : File("list") { override fun getPath(): String = error("the card gave an error") }
        engine.sync()
        assertEquals(listOf(6L, 8L), sentSince(before))
        val problem = engine.snapshot.value.problem.orEmpty()
        assertTrue(problem.startsWith("RetroArch"), "what is said: $problem")
        RetroArchRecord.listForTest = null
        engine.sync()
        assertEquals(listOf(5L, 6L, 8L), sentSince(before)); assertNull(engine.snapshot.value.problem)
    }

    // ---- R90, R92: games ----

    private val roms: File = Files.createTempDirectory("ROMs").toFile()
    private fun rom(name: String) = File(roms, name).apply { parentFile.mkdirs(); writeBytes(ByteArray(10) { (name.length + it).toByte() }) }
    private fun gamesBy(how: (io.github.anakin06labs.pixelrelay.core.LibraryGame) -> Boolean) = engine.library.flow.value.games.filter(how).map { it.title }.sorted()

    @Test
    fun `games are the files in the folders given, tied to the server's by the app itself`() {
        rom("gba/Game.zip"); rom("gba/My own.gba"); rom("notes/readme.gba")
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        assertEquals(listOf("Game", "My own"), gamesBy { it.here })
        assertEquals(listOf("Game"), gamesBy { it.here && it.onServer })
        // The tie holds while the server is away, and after.
        server.down = true; engine.library.refreshNow(); server.down = false
        repeat(2) { engine.library.refreshNow() }
        assertEquals(listOf("Game"), gamesBy { it.here && it.onServer }, "the tie did not stay")
        // A second folder adds to the first, and taking it away takes only its own.
        val more = Files.createTempDirectory("more").toFile(); File(more, "snes").mkdirs(); File(more, "snes/Third.zip").writeBytes(ByteArray(10))
        engine.library.addFolder(more.path); engine.library.refreshNow()
        assertEquals(listOf("Game", "My own", "Third"), gamesBy { it.here })
        engine.library.removeFolder(more.path); engine.library.refreshNow()
        assertEquals(listOf("Game", "My own"), gamesBy { it.here })
        assertTrue(File(more, "snes/Third.zip").isFile)
    }

    // ---- R26 ----

    private fun install(packageName: String, label: String) {
        val app = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply {
            this.packageName = packageName
            applicationInfo = android.content.pm.ApplicationInfo().apply { this.packageName = packageName; nonLocalizedLabel = label }
        })
        Emulators.forgetForTest(app, members = false)
    }
    private fun installedOf(family: String) = Emulators.installed(RuntimeEnvironment.getApplication()).filter { Emulators.familyOf(it.emulator.id) == family }

    @Test
    fun `two versions of one emulator are two rows that share one save`() {
        server.games += FakeServer.Game(9, "nds", "Zelda")
        rom("nds/Zelda.nds"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        install("me.magnum.melonds", "melonDS"); install("me.magnum.melonds.nightly", "melonDS Nightly")
        val found = installedOf("melonds")
        assertEquals(listOf("melonDS", "melonDS Nightly"), found.map { it.label }, "each version is its own row, under its own name")
        assertEquals(2, found.map { it.emulator.id }.toSet().size)
        assertTrue(found.all { Emulators.synced(it.emulator.id) })
        val first = Files.createTempDirectory("melonds").toFile(); val second = Files.createTempDirectory("melonds-nightly").toFile()
        val mine = save(first, "Zelda.sav", 3)
        engine.give(found[0].emulator.id, first.path, found[0].label); engine.give(found[1].emulator.id, second.path, found[1].label)
        engine.compare(); until("the first sync") { engine.store.firstSyncDone && !engine.snapshot.value.running }
        engine.sync(); engine.sync()
        val other = File(second, "Zelda.sav")
        assertTrue(other.isFile, "the save made in one version is not in the other: ${engine.snapshot.value.statuses.map { it.source + " " + it.state + " " + it.detail }}")
        assertTrue(mine.readBytes().contentEquals(other.readBytes()))
        assertEquals(setOf("pixelrelay-melonds"), server.saves.map { it.slot }.toSet(), "they are one emulator's saves on the server")
        // And back: played in the second, it is in the first.
        play(other); engine.sync(); engine.sync()
        assertTrue(mine.readBytes().contentEquals(other.readBytes()), "a save made in the second version did not reach the first")
        assertTrue(engine.snapshot.value.needUser.isEmpty(), "sharing asked for a decision: ${engine.snapshot.value.needUser.map { it.detail }}")
    }

    @Test
    fun `a version beside another keeps what the first one was given`() {
        install("me.magnum.melonds.nightly", "melonDS Nightly")
        val only = installedOf("melonds").single()
        assertEquals("melonds", only.emulator.id, "the one version here goes by the emulator's own name")
        val folder = Files.createTempDirectory("melonds").toFile()
        engine.give(only.emulator.id, folder.path, only.label)
        install("me.magnum.melonds", "melonDS")
        val both = installedOf("melonds")
        assertEquals(2, both.size)
        val nightly = both.single { it.packageName == "me.magnum.melonds.nightly" }
        assertEquals("melonds", nightly.emulator.id, "the version that was here first lost its name")
        assertEquals(folder.path, engine.given(nightly.emulator.id))
        assertFalse(engine.chosen(both.single { it !== nightly }.emulator.id), "the new version was added without being pointed at a folder")
    }

    @Test
    fun `a game with saves in two emulators is the same game for both, and has its picture on each page`() {
        rom("gba/Game.zip"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        val pokemon = Files.createTempDirectory("pokedaisy").toFile()
        save(saves, "mGBA/Game.srm", 3); save(pokemon, "Game.sav", 5)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.give("pokedaisy", pokemon.path, "PokeDaisy")
        engine.compare(); until("the first sync") { server.uploads == 2 && !engine.snapshot.value.running }
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses).filter { it.status != null }
        assertEquals(2, entries.size); assertEquals(1, entries.count { it.game != null })
        assertEquals(listOf(5L, 5L), entries.map { engine.library.gameOf(it)?.rom?.id })
    }

    @Test
    fun `no game moves by itself, and one that is picked moves alone`() {
        rom("gba/Game.zip"); val mine = rom("gba/My own.gba"); rom("gba/Also mine.gba")
        save(saves, "mGBA/Game.srm", 3)
        engine.library.addFolder(roms.path); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.compare(); until("the first sync") { server.uploads == 1 }
        repeat(3) { engine.sync(); engine.library.refreshNow() }
        assertEquals(0, server.gamesSent); assertEquals(0, server.gamesFetched)
        engine.library.upload(engine.library.flow.value.games.filter { it.title == "My own" })
        until("the game is sent") { gamesBy { it.onServer && it.here } == listOf("Game", "My own") && engine.library.flow.value.active.isEmpty() }
        assertEquals(1, server.gamesSent); assertTrue(mine.readBytes().contentEquals(server.gameData["My own"]!!))
        engine.library.download(engine.library.flow.value.games.filter { it.title == "Other" })
        until("the game is fetched") { File(roms, "gba/Other.zip").isFile && engine.library.flow.value.active.isEmpty() }
        assertEquals(1, server.gamesFetched); assertEquals(1, server.gamesSent)
        assertFalse(File(roms, "snes/Third.zip").exists())
    }

    // ---- R94 ----

    private fun longGame(name: String) {
        rom("psx/$name (Disc 1).chd"); rom("psx/discs/$name (Disc 2).chd")
        File(roms, "psx/$name.m3u").writeText("$name (Disc 1).chd\ndiscs/$name (Disc 2).chd\n")
        server.games += FakeServer.Game(8, "psx", "Elsewhere")
        engine.library.addFolder(roms.path); engine.library.refreshNow()
    }
    private fun game(title: String) = engine.library.flow.value.games.single { it.title == title }

    @Test
    fun `a game of several files is sent whole into one folder on the server`() {
        longGame("Long Game")
        assertEquals(listOf("Long Game"), gamesBy { it.here && it.system == "psx" })
        assertTrue(game("Long Game").canSend)
        engine.library.upload(listOf(game("Long Game")))
        until("the game is sent") { "Long Game" in gamesBy { it.onServer && it.here } && engine.library.flow.value.active.isEmpty() }
        val there = server.games.single { it.name == "Long Game" }
        assertEquals(listOf("Long Game.m3u", "Long Game (Disc 1).chd", "discs/Long Game (Disc 2).chd"), there.files.map { it.second })
        assertTrue(File(roms, "psx/discs/Long Game (Disc 2).chd").readBytes().contentEquals(there.files.last().third))
        assertFalse(game("Long Game").canSend)
    }

    @Test
    fun `a game of several files is fetched whole, and is a game here only once every file has arrived`() {
        rom("gba/Game.zip"); engine.library.addFolder(roms.path)
        server.games += FakeServer.Game(9, "psx", "Far Game").apply { files += Triple(91L, "Far Game (Disc 1).chd", ByteArray(30) { 1 }); files += Triple(92L, "Far Game (Disc 2).chd", ByteArray(40) { 2 }) }
        engine.library.refreshNow()
        assertTrue(game("Far Game").canFetch)
        // The second disc does not arrive: nothing of the game is left here.
        server.trouble = { asked -> if ("file_ids=92" in asked) HttpResponse(500, ByteArray(0)) else null }
        engine.library.download(listOf(game("Far Game")))
        until("the fetch has failed") { engine.library.flow.value.transfers.any { it.error != null } }
        assertTrue(File(roms, "psx").listFiles().orEmpty().isEmpty(), File(roms, "psx").list().orEmpty().toList().toString())
        server.trouble = { null }
        engine.library.download(listOf(game("Far Game")))
        until("the game is fetched") { "Far Game" in gamesBy { it.onServer && it.here } && engine.library.flow.value.active.isEmpty() }
        assertEquals(listOf("Far Game (Disc 1).chd", "Far Game (Disc 2).chd", "Far Game.m3u"), File(roms, "psx/Far Game").list()!!.sorted())
        assertEquals(40L, File(roms, "psx/Far Game/Far Game (Disc 2).chd").length())
        // The playlist it was given here is not something the server lacks: there is nothing to send.
        assertFalse(game("Far Game").canSend)
    }

    @Test
    fun `a game of several files that was only partly sent is sent again, and only what is missing`() {
        longGame("Half Game")
        // An earlier try got as far as the first file: the server holds the playlist and nothing else.
        server.games += FakeServer.Game(10, "psx", "Half Game", "Half Game.m3u")
        engine.library.refreshNow()
        assertTrue(game("Half Game").canSend)
        engine.library.upload(listOf(game("Half Game")))
        until("the rest is sent") { engine.library.flow.value.active.isEmpty() && !game("Half Game").canSend }
        assertEquals(1, server.games.count { it.name == "Half Game" })
        assertEquals(listOf("Half Game.m3u", "Half Game (Disc 1).chd", "discs/Half Game (Disc 2).chd"), server.games.single { it.id == 10L }.files.map { it.second })
    }

    // ---- offline ----

    @Test
    fun `save states found the server away before any look did, and say nothing of their own`() {
        three()
        val before = engine.activity.entries().size
        server.down = true
        // No look has run since it went away, so nothing has said so yet: the states are the first to find out.
        engine.giveStates(Files.createTempDirectory("states").toFile().path)
        repeat(3) { engine.syncStatesSoon(); Thread.sleep(300) }
        val said = engine.activity.entries().let { it.take(it.size - before) }.map { it.second }
        assertTrue(said.none { it.startsWith("Save states could not") }, "said: $said")
    }

    @Test
    fun `the server being away is one line in the activity list, however many emulators and looks there are`() {
        three()
        engine.giveStates(Files.createTempDirectory("states").toFile().path)
        val before = engine.activity.entries().size
        server.down = true
        repeat(3) { engine.sync(); Thread.sleep(200) }
        val said = engine.activity.entries().let { it.take(it.size - before) }.map { it.second }
        assertEquals(listOf("Offline. Will sync later."), said)
    }

    @Test
    fun `a server that goes away in the middle of a look is said the same one way`() {
        three()
        val before = engine.activity.entries().size
        // It still lists its games, and is gone by the time it is asked for saves.
        server.trouble = { asked -> if (asked.startsWith("GET /api/saves")) throw java.io.IOException("Failed to connect") else null }
        repeat(2) { engine.sync(); Thread.sleep(200) }
        val said = engine.activity.entries().let { it.take(it.size - before) }.map { it.second }
        assertEquals(listOf("Offline. Will sync later."), said)
    }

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
