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
import androidx.compose.ui.unit.dp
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

    /** These save states and no others, once the look for them that ends a pass is over: it would replace them. */
    private fun statesAre(list: List<io.github.anakin06labs.pixelrelay.core.StateStatus>) { do { engine.statesForTest(list); Thread.sleep(400) } while (engine.states.value != list) }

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
        // A device whose setup is finished, unless a check says otherwise.
        engine.store.setupDone = true
    }

    @After
    fun tearDown() { Engine.installedForTest = null; Engine.wifiForTest = null; Engine.chargingForTest = null; Foreground.frontForTest = null; Engine.lookEveryMillis = 30_000L; RetroArchRecord.listForTest = null; RetroArchRecord.settingsForTest = null; Foreground.openingsForTest = null; Engine.transport = null; Engine.filesAllowed = null }

    // ---- R10 ----

    // ---- R13 ----

    @Test
    fun `every emulator the app calls working is one the device checks prove with a real save`() {
        val proven = File("../qa/emulators.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split(' ') }
        assertEquals((SaveSources.all.map { it.id } + Engine.CARD_EMULATORS + Engine.RETROARCH).toSet(), proven.map { it[0] }.toSet())
        assertEquals(Engine.CARD_EMULATORS, proven.filter { it[1] == "card" }.map { it[0] }.toSet())
    }

    // ---- R09 ----

    @Test
    fun `put on the launcher's list, everything already on it stays, and it is put there once`() {
        assertEquals("me", StayRunning.with("null\n", "me"))
        assertEquals("me", StayRunning.with(null, "me"))
        assertEquals("a.b,c.d,me", StayRunning.with("a.b,c.d\n", "me"))
        // Part of another app's name is not the app.
        assertEquals("me.too,me", StayRunning.with("me.too", "me"))
        assertNull(StayRunning.with("a.b,me,c.d", "me"))
        assertEquals("a.b,c.d", StayRunning.without("a.b,me,c.d", "me"))
        assertNull(StayRunning.without("a.b", "me"))
    }

    @Test
    fun `only a launcher that can force-stop an app is dealt with`() {
        val app = RuntimeEnvironment.getApplication()
        assertFalse(StayRunning.concerns(app))
        org.robolectric.Shadows.shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply {
            packageName = "com.android.launcher3"; requestedPermissions = arrayOf("android.permission.FORCE_STOP_PACKAGES")
            requestedPermissionsFlags = intArrayOf(android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED)
        })
        assertTrue(StayRunning.concerns(app))
    }

    // ---- R103 ----

    @Test
    fun `a look that moves nothing never says syncing, one that moves a save does, and so does one that was asked for`() {
        // What the screens are shown is taken down at every question the server is asked.
        val shown = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
        Engine.transport = object : io.github.anakin06labs.pixelrelay.core.HttpTransport by server {
            override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
                if (engine.snapshot.value.running) shown += engine.snapshot.value.syncing
                return server.send(method, url, headers, body)
            }
        }
        save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the save is sent") { server.uploads == 1 && !engine.snapshot.value.running }
        assertTrue(true in shown, "a save went up and nothing was shown")
        assertFalse(engine.snapshot.value.syncing, "still shown after the look")
        engine.sync(); shown.clear()
        engine.sync()
        assertTrue(shown.isNotEmpty(), "the server was not asked"); assertFalse(true in shown, "nothing moved, and syncing was shown")
        shown.clear(); engine.pressed = true; engine.sync()
        assertTrue(shown.all { it } && shown.isNotEmpty(), "pressed, and not shown")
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
        engine.sync()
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
    private fun look() { engine.sync(); engine.sync(); until("the look has ended") { engine.store.firstSyncDone }; engine.sync() }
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
        // The emulator is played for the first time: it was on the screen, and left.
        val opened = System.currentTimeMillis() - 1_000
        File(place, "files/saves/Fourth.sav").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * 9 % 250 + 1).toByte() }) }
        engine.used("melonds", opened)
        engine.sync()
        assertEquals(File(place, "files/saves"), File(engine.given("melonds")!!))
        settled(place)
        until("the new save is sent") { sentFourth() }
    }

    // ---- R45 ----

    private val retroArchApp = "com.retroarch.aarch64"
    private fun retroArchOpen(): InstalledEmulator {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the first sync") { server.uploads == 1 && !engine.snapshot.value.running }
        // The game is played and saved: from then on the folder is known to be the one RetroArch saves in.
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        until("the save made in the emulator is sent") { server.uploads == 2 && !engine.snapshot.value.running }
        return InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
    }

    private fun roms(vararg names: String): File = Files.createTempDirectory("roms").toFile().also { root ->
        for (name in names) File(root, "gba/$name.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 1 }) }
        engine.library.useFolder(root.path); engine.library.refreshNow()
        assertEquals(names.toSet(), engine.library.flow.value.games.filter { it.here }.map { it.title }.toSet())
    }
    /** The game's file is read by itself, some time ago, as it is when a game is started. */
    private fun started(title: String) = engine.play.saved(engine.library.flow.value.games.first { it.title == title }.key, System.currentTimeMillis() + 1)
    private fun kind(app: InstalledEmulator) = engine.atOpen(app)?.kind

    @Test
    fun `an emulator that opens with its save in place is safe, and one question to the server settles it`() {
        val app = retroArchOpen(); roms("Game")
        Foreground.frontForTest = { retroArchApp }
        // Before a game is known he speaks of the emulator.
        assertEquals("RetroArch" to Engine.Light.Kind.SAFE, engine.atOpen(app)!!.let { it.title to it.kind })
        started("Game")
        val light = engine.light(app)!!
        assertEquals(Triple(Engine.Light.Kind.SAFE, "Game", "Synced"), Triple(light.kind, light.title, light.line)); assertNotNull(light.syncedAt); assertNull(light.press)
        // Opened again with nothing changed anywhere: one question to the server.
        val before = server.asked.size
        assertEquals(Engine.Light.Kind.SAFE, kind(app))
        assertEquals(1, server.asked.size - before)
    }

    @Test
    fun `a newer save is shown for the game it belongs to, and lands once the emulator is left`() {
        val app = retroArchOpen(); roms("Game", "Unplayed")
        val newer = ByteArray(400) { (it * 5 % 250 + 1).toByte() }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", newer)
        Foreground.frontForTest = { retroArchApp }
        // No game is known yet: it has to be loaded before that game is started, so it is said.
        assertEquals(Engine.Light.Kind.NEEDS to "Game", engine.atOpen(app)!!.let { it.kind to it.title })
        started("Game"); assertEquals(Engine.Light.Kind.NEEDS, engine.light(app)!!.kind)
        started("Unplayed"); assertEquals(Engine.Light.Kind.SAFE to "No saves", engine.light(app)!!.let { it.kind to it.line })
        // Nothing was put in under the open emulator.
        assertFalse(File(saves, "mGBA/Game.srm").readBytes().contentEquals(newer))
        Foreground.frontForTest = { "home" }
        engine.sync()
        assertTrue(File(saves, "mGBA/Game.srm").readBytes().contentEquals(newer))
        Foreground.frontForTest = { retroArchApp }
        assertEquals(Engine.Light.Kind.SAFE, kind(app))
    }

    @Test
    fun `with the server out of reach that is said, never that the save is synced`() {
        val app = retroArchOpen(); roms("Game")
        Foreground.frontForTest = { retroArchApp }
        assertEquals(Engine.Light.Kind.SAFE, kind(app)); started("Game")
        server.down = true
        assertEquals(Engine.Light.Kind.WAITING to "Server cannot be reached", engine.atOpen(app)!!.let { it.kind to it.line })
        assertEquals(Engine.Light.Kind.WAITING, engine.light(app)!!.kind)
        // Back in reach, the next opening finds out.
        server.down = false
        assertEquals(Engine.Light.Kind.SAFE, kind(app))
    }

    @Test
    fun `switched off, nothing is shown, and nothing else is ever met with silence`() {
        val app = retroArchOpen()
        Foreground.frontForTest = { retroArchApp }
        engine.store.setFlag("openOff", true)
        assertNull(engine.atOpen(app)); assertNull(engine.light(app))
        engine.store.setFlag("openOff", false)
        engine.store.pausedAll = true
        assertEquals(Engine.Light.Kind.WAITING to Engine.Light.Press.RESUME, engine.atOpen(app)!!.let { it.kind to it.press })
        engine.store.pausedAll = false
        assertEquals(Engine.Light.Kind.SAFE, kind(app))
        fun other(id: String) = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", id, null)
        assertEquals("Save once to start syncing", engine.atOpen(other("ppsspp"))!!.line)
        assertEquals("Not supported", engine.atOpen(other("eden"))!!.line)
    }

    @Test
    fun `a save of another emulator that arrives does not say which game is being played`() {
        server.hold(8, "pixelrelay-melonds", "Fourth.prsave", io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("roms/Fourth.sav" to ByteArray(400) { 5 })))
        fun real(id: String) = Emulators.known.first { it.id == id }.let { InstalledEmulator(it, it.packages.first(), it.name, null) }
        melonDsHere(); val melon = real("melonds"); val daisy = real("pokedaisy")
        Engine.installedForTest = { listOf(melon, daisy) }
        Foreground.frontForTest = { daisy.packageName }; engine.atOpen(daisy, System.currentTimeMillis() - 2_000)
        repeat(3) { engine.sync() }
        assertTrue(File(games, "nds/Fourth.sav").isFile, "it arrived")
        assertNull(engine.playing("pokedaisy"))
        // The emulator that owns it is another matter: what it writes says what it plays.
        Foreground.frontForTest = { melon.packageName }; engine.atOpen(melon, System.currentTimeMillis() - 200_000)
        save(games, "nds/Fourth.sav", 9).setLastModified(System.currentTimeMillis() - 100_000); engine.sync()
        assertEquals("nds/Fourth.nds", engine.playing("melonds"))
    }

    @Test
    fun `what is wrong with another game is not said over the game being played`() {
        val app = retroArchOpen(); save(saves, "mGBA/Only here.srm", 9); roms("Game", "Only here")
        engine.autoUpload = false; engine.sync()
        Foreground.frontForTest = { retroArchApp }; engine.atOpen(app)
        started("Game"); assertEquals(Engine.Light.Kind.SAFE to "Game", engine.light(app)!!.let { it.kind to it.title })
        started("Only here"); assertEquals(Engine.NOT_ON_SERVER, engine.light(app)!!.line)
        // A save that wants a decision is said over its own game, and over no other.
        Foreground.frontForTest = { "home" }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        assertTrue(engine.snapshot.value.needUser.isNotEmpty())
        started("Game"); assertEquals(Engine.Light.Kind.NEEDS to Engine.Light.Press.REVIEW, engine.light(app)!!.let { it.kind to it.press })
        started("Only here"); assertEquals(Engine.NOT_ON_SERVER, engine.light(app)!!.line)
    }

    @Test
    fun `the game being played is still the one after going away and coming back, until its emulator was closed`() {
        val app = retroArchOpen(); roms("Game"); var run = "100"; engine.runOfForTest = { run }
        Foreground.frontForTest = { retroArchApp }; engine.atOpen(app, System.currentTimeMillis() - 60_000); started("Game")
        val game = engine.playing(Engine.RETROARCH); assertTrue(game != null)
        engine.used(Engine.RETROARCH, System.currentTimeMillis() - 60_000)
        engine.atOpen(app, System.currentTimeMillis() + 10_000)
        assertEquals(game, engine.playing(Engine.RETROARCH))
        // Another emulator in between, and back again.
        engine.atOpen(app("ppsspp", "PPSSPP"), System.currentTimeMillis() + 20_000); engine.atOpen(app, System.currentTimeMillis() + 30_000)
        assertEquals(game, engine.playing(Engine.RETROARCH))
        run = "200"; engine.used(Engine.RETROARCH, 0); run = "300"; engine.atOpen(app, System.currentTimeMillis() + 40_000)
        assertNull(engine.playing(Engine.RETROARCH))
    }

    @Test
    fun `a version the user decided against sending is not called synced`() {
        val status = io.github.anakin06labs.pixelrelay.core.GameStatus("5", "Game", "gba", "mGBA/Game.srm", GameState.IN_SYNC, io.github.anakin06labs.pixelrelay.core.SyncRunner.KEPT_HERE, seen = false)
        assertFalse(engine.calledSynced(status)); assertNull(engine.markOf(status))
    }

    @Test
    fun `a game that is not on the server is asked about once`() {
        val app = retroArchOpen(); save(saves, "mGBA/Only here.srm", 9); roms("Game", "Only here")
        engine.autoUpload = false; engine.sync()
        Foreground.frontForTest = { retroArchApp }; engine.atOpen(app); started("Only here")
        val asked = engine.light(app)!!
        assertEquals(Engine.Light.Kind.NEEDS to Engine.Light.Press.OPEN, asked.kind to asked.press)
        // Asked until it has been seen, and never again.
        assertEquals(asked, engine.light(app)); engine.lightSeen(asked)
        assertEquals(Engine.Light.Kind.WAITING to Engine.NOT_ON_SERVER, engine.light(app)!!.let { it.kind to it.line })
    }

    @Test
    fun `a folder is the emulator's own only once it has been seen to save there`() {
        // Saves that were lying in a folder and went up at the first sync say nothing about who writes there: it may be a copy.
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the first sync") { server.uploads == 1 && !engine.snapshot.value.running }
        val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        assertFalse(engine.live(Engine.RETROARCH))
        roms("Game"); engine.atOpen(app); started("Game")
        engine.light(app)!!.let { assertEquals(Engine.Light.Kind.WAITING, it.kind); assertTrue(it.line.startsWith("Last save: Today"), it.line) }
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        until("the save made in the emulator is sent") { server.uploads == 2 && !engine.snapshot.value.running }
        assertTrue(engine.live(Engine.RETROARCH))
        assertEquals(Engine.Light.Kind.SAFE to "Synced", engine.light(app)!!.let { it.kind to it.line })
        // Pointed somewhere else, it has to be seen again.
        engine.give(Engine.RETROARCH, Files.createTempDirectory("elsewhere").toFile().path, "RetroArch")
        assertFalse(engine.live(Engine.RETROARCH))
    }

    // ---- R46 ----

    // ---- the redesign of 2026-12-20: the app finds saves itself (R08, R10, R15, R16, R19, R46) ----

    private fun app(id: String, name: String) = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", name, null)
    private val games: File = Files.createTempDirectory("games").toFile()
    /** melonDS is installed, and the games are kept in [games]: in two folders when [apart], so that where it will save is not known (R120). */
    private fun melonDsHere(apart: Boolean = false) {
        if (apart) File(games, "nds/more/Tenth.nds").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 3 }) }
        server.games += FakeServer.Game(8, "nds", "Fourth")
        Engine.installedForTest = { listOf(app("melonds", "melonDS")) }
        File(games, "nds/Fourth.nds").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 1 }) }
        engine.library.addFolder(games.path); engine.library.refreshNow()
    }
    /** A save written just now, as an emulator that is being played writes it. */
    private fun written(folder: File, path: String, seed: Int) = File(folder, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }) }
    /** The minute a save just written is left alone (R40) has passed: every save in [folder] is as old as that. */
    private fun settled(folder: File) { folder.walkTopDown().filter { it.isFile }.forEach { it.setLastModified(System.currentTimeMillis() - 600_000) }; engine.sync() }

    @Test
    fun `an installed emulator whose saves are found is added by itself, with nothing asked`() {
        save(games, "nds/Fourth.sav", 9)
        melonDsHere()
        engine.sync()
        assertTrue(engine.chosen("melonds"))
        assertEquals(File(games, "nds"), File(engine.given("melonds")!!))
        until("its save is sent") { sentFourth() }
        assertTrue(engine.snapshot.value.needUser.isEmpty())
        assertTrue(engine.activity.entries().any { "melonDS" in it.second && "found in" in it.second }, engine.activity.entries().takeLast(4).toString())
    }

    @Test
    fun `an installed emulator with no saves found waits, and is added at its first save`() {
        melonDsHere(apart = true)
        engine.sync()
        assertFalse(engine.chosen("melonds")); assertTrue(engine.waiting("melonds"))
        val opened = System.currentTimeMillis() - 1_000
        written(games, "nds/Fourth.sav", 9)
        engine.used("melonds", opened)
        engine.sync()
        assertTrue(engine.chosen("melonds")); assertTrue(engine.live("melonds"))
        settled(games)
        until("its first save is sent") { sentFourth() }
    }

    // ---- R121 ----

    @Test
    fun `a save written behind the unlock is noticed while its emulator is open, and Disko does not call it safe meanwhile`() {
        save(games, "nds/Fourth.sav", 9); melonDsHere()
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        val app = app("melonds", "melonDS"); Foreground.frontForTest = { app.packageName }
        engine.atOpen(app); started("Fourth")
        assertEquals(Engine.Light.Kind.SAFE, engine.light(app)!!.kind)
        engine.alwaysPeek = true
        assertFalse(engine.peek("melonds"), "the first look is what later ones are compared with")
        assertFalse(engine.peek("melonds"), "nothing was written")
        // What is not a save is not noticed.
        written(games, "nds/notes.txt", 3); assertFalse(engine.peek("melonds"))
        written(games, "nds/Fourth.sav", 21)
        assertTrue(engine.peek("melonds")); assertEquals(Engine.Light.Kind.UP, engine.light(app)!!.kind)
        assertFalse(engine.peek("melonds"), "said once")
        written(games, "nds/Fourth.ml1", 5); assertTrue(engine.peek("melonds"), "a save state")
        // The look it asks for settles it.
        settled(File(games, "nds")); engine.peek("melonds"); engine.sync(); assertEquals(Engine.Light.Kind.SAFE, engine.light(app)!!.kind)
        assertEquals(2, server.saves.count { it.romId == 8L })
        // Its folder out of reach: nothing is known, and nothing is called safe.
        engine.peekFails = true; engine.peek("melonds")
        assertEquals(Engine.Light.Kind.WAITING, engine.light(app)!!.kind)
        engine.peekFails = false; engine.peek("melonds")
        assertEquals(Engine.Light.Kind.SAFE, engine.light(app)!!.kind)
    }

    @Test
    fun `where an emulator saves is not known yet, Disko says that the server has a save for the game`() {
        server.hold(8, "pixelrelay-melonds", "Fourth.prsave", io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("roms/Fourth.sav" to ByteArray(400) { 5 })))
        melonDsHere(apart = true); engine.sync()
        val app = app("melonds", "melonDS"); engine.atOpen(app); started("Fourth")
        engine.light(app)!!.let { assertEquals(Engine.Light.Kind.NEEDS, it.kind); assertTrue("on the server" in it.line, it.line) }
    }

    // ---- R120 ----

    @Test
    fun `every emulator has a way to be known before its first save`() {
        for (one in SaveSources.all.map { it.emulator } + Engine.CARD_EMULATORS) if (one != Engine.RETROARCH)
            assertTrue(FirstRun.of(one) != null || one in FirstRun.BESIDE_GAMES, one)
    }

    @Test
    fun `an emulator is known by the folders it made when it was opened, before there is a save`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            for ((id, saves) in listOf("dolphin" to "files", "armsx2" to "files/memcards", "nethersx2" to "files/memcards", "gopher64" to "files/data/saves", "pokedaisy" to "files/saves", "peanuts" to "files/saves")) {
                val own = "${root.path}/Android/data/app.$id"; val made = mutableSetOf<String>()
                engine.foldersForTest = { asked -> asked.filter { it in made } }
                Engine.installedForTest = { listOf(app(id, id)) }
                engine.sync(); assertNull(engine.given(id), "$id, never opened")
                assertFalse(engine.madeItsFolders(id), "$id, never opened")
                val first = FirstRun.of(id)!!
                made += "$own/${first.own}"; made += first.signs.map { "$own/${first.own}/$it" }
                assertTrue(engine.madeItsFolders(id), id); engine.sync()
                assertEquals("$own/$saves", engine.given(id)); assertTrue(engine.trusted(id), id); assertFalse(engine.waiting(id), id)
            }
        } finally { Storage.rootsForTest = null; engine.foldersForTest = null }
    }

    @Test
    fun `an emulator whose folder the user picks is found by what it made there, wherever that is, and not RetroArch's own`() {
        for ((id, inside, saves) in listOf(Triple("ppsspp", listOf("SAVEDATA", "SYSTEM", "GAME"), "SAVEDATA"), Triple("azahar", listOf("sdmc", "nand", "config"), "sdmc"))) for (where in listOf("PSP", "Emulation/data/$id")) {
            val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
            try {
                Engine.installedForTest = { listOf(app(id, id)) }; engine.store.undecide(id); engine.store.setText("src:$id", ""); engine.store.clearFlags("looked:"); engine.store.setText("first:$id", "")
                val core = File(root, "RetroArch/saves"); inside.forEach { File(core, "PPSSPP/PSP/$it").mkdirs() }; engine.give(Engine.RETROARCH, core.path, "RetroArch")
                engine.sync(); assertFalse(engine.chosen(id), "$id: RetroArch's folder was taken")
                inside.forEach { File(root, "$where/$it").mkdirs() }
                assertTrue(engine.madeItsFolders(id)); engine.sync()
                assertEquals(File(root, "$where/$saves"), File(engine.given(id)!!), "$id in $where")
            } finally { Storage.rootsForTest = null }
        }
    }

    @Test
    fun `of two folders an emulator could be using, the one it writes in as it is opened is taken`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val azahar = app("azahar", "Azahar"); Engine.installedForTest = { listOf(azahar) }
            for (where in listOf("games", "games/3ds")) for (one in listOf("sdmc", "nand", "config", "log")) File(root, "$where/$one").mkdirs()
            val log = File(root, "games/log/azahar_log.txt"); log.writeText("a"); log.setLastModified(System.currentTimeMillis() - 86_400_000)
            engine.sync(); assertNull(engine.given("azahar"))
            val at = System.currentTimeMillis(); engine.atOpen(azahar, at)
            assertFalse(engine.madeItsFolders("azahar"), "nothing written yet: it cannot be told")
            File(root, "games/3ds/log/azahar_log.txt").apply { writeText("b"); setLastModified(at + 1_000) }
            assertTrue(engine.madeItsFolders("azahar")); engine.sync()
            assertEquals(File(root, "games/3ds/sdmc"), File(engine.given("azahar")!!))
        } finally { Storage.rootsForTest = null }
    }

    @Test
    fun `a new device gets the save of a game before the game is first played`() {
        val far = ByteArray(400) { (it * 9 % 250 + 1).toByte() }
        server.hold(8, "pixelrelay-melonds", "Fourth.prsave", io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("roms/Fourth.sav" to far)))
        server.states["8/Fourth.ml1"] = server.holdState(8, "Fourth.ml1", ByteArray(64) { 7 }, emulator = "melonds")
        // Its states folder has not been made here either.
        val states = File(games, "melonDS states"); engine.store.setText("src:states:melonds", states.path)
        melonDsHere(); engine.sync()
        assertTrue(File(games, "nds/Fourth.sav").isFile, engine.snapshot.value.statuses.toString())
        assertTrue(File(games, "nds/Fourth.sav").readBytes().contentEquals(far))
        until("its save state arrives") { File(states, "Fourth.ml1").isFile }
        // Nothing here was seen to be written by the emulator yet: it is not called its own.
        assertFalse(engine.trusted("melonds"))
    }

    @Test
    fun `RetroArch's save states are looked after from the first look, where its settings say`() {
        val states = folder("states"); save(saves, "mGBA/Game.srm", 3); save(states, "mGBA/Game.state", 4)
        retroArchSays(saves, states)
        Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch")) }
        engine.library.addFolder(roms.path); repeat(2) { engine.sync() }
        assertEquals(states.canonicalPath, engine.statesRoot()?.canonicalPath)
        assertEquals(emptyList(), engine.movedFolders(), "nothing moved, nothing to say")
        until("its state goes up") { server.states.isNotEmpty() }
    }

    @Test
    fun `an emulator turned off is not added again by finding its saves`() {
        save(games, "nds/Fourth.sav", 9)
        engine.doNotSync("melonds", "melonDS")
        melonDsHere()
        engine.sync()
        engine.used("melonds", 0); engine.sync()
        assertFalse(engine.chosen("melonds"))
        assertEquals("Off", engine.tiles().single().words)
        assertFalse(sentFourth())
    }

    @Test
    fun `an emulator's saves are looked for in its own storage and where the games are, and nowhere else`() {
        val elsewhere = Files.createTempDirectory("elsewhere").toFile()
        save(elsewhere, "nds/Fourth.sav", 9)
        melonDsHere(apart = true)
        engine.sync()
        assertFalse(engine.chosen("melonds"))
        save(games, "saves/Fourth.sav", 9)
        engine.store.clearFlags("looked:"); engine.sync()
        assertEquals(File(games, "saves"), File(engine.given("melonds")!!))
    }

    @Test
    fun `saves found in two folders are not asked about, and the one the emulator writes to next is taken`() {
        save(games, "one/Fourth.sav", 9); save(games, "backup/Fourth.sav", 5)
        melonDsHere()
        engine.sync()
        assertEquals(setOf(File(games, "one"), File(games, "backup")), engine.severalPlaces("melonds").map(::File).toSet())
        assertFalse(engine.chosen("melonds")); assertTrue(engine.snapshot.value.needUser.isEmpty())
        assertEquals("Save once to start syncing", engine.atOpen(app("melonds", "melonDS"))!!.line)
        assertFalse(sentFourth())
        val opened = System.currentTimeMillis() - 1_000
        written(games, "one/Fourth.sav", 11)
        engine.used("melonds", opened); engine.sync()
        assertEquals(File(games, "one"), File(engine.given("melonds")!!))
        assertTrue(engine.severalPlaces("melonds").isEmpty()); assertTrue(engine.live("melonds"))
        settled(File(games, "one"))
        until("the save it wrote is sent") { sentFourth() }
        assertTrue(File(games, "backup/Fourth.sav").isFile)
    }

    @Test
    fun `an emulator is not looked for again on a timer, only after it was used`() {
        Engine.lookEveryMillis = 0
        melonDsHere(apart = true)
        engine.sync()
        val opened = System.currentTimeMillis() - 1_000
        written(games, "nds/Fourth.sav", 9)
        repeat(3) { engine.sync() }
        assertFalse(engine.chosen("melonds"))
        engine.used("melonds", opened); engine.sync()
        assertTrue(engine.chosen("melonds"))
    }

    @Test
    fun `an emulator used with no new save in its folder is looked for again, and followed to a save written elsewhere`() {
        save(games, "nds/Fourth.sav", 9)
        melonDsHere()
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        val opened = System.currentTimeMillis() - 1_000
        // Its folder was changed inside the emulator: the next save goes to the new one.
        written(games, "moved/Fourth.sav", 9)
        engine.used("melonds", opened); engine.sync()
        assertEquals(listOf("nds", "moved").map { File(games, it) }, engine.homesOf("melonds").map(::File))
        assertTrue(engine.live("melonds"))
        assertTrue(engine.activity.entries().any { "a save is now in" in it.second }, engine.activity.entries().takeLast(4).toString())
    }

    @Test
    fun `a look after a use goes by what changed during it, not by what was there before`() {
        save(games, "nds/Fourth.sav", 9)
        melonDsHere()
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        // An old copy elsewhere, not written while the emulator was open.
        save(games, "old/Fourth.sav", 5)
        engine.used("melonds", System.currentTimeMillis() - 1_000); engine.sync()
        assertEquals(File(games, "nds"), File(engine.given("melonds")!!))
    }

    @Test
    fun `a save written elsewhere moves that game alone, and a different save there is a clash`() {
        server.games += FakeServer.Game(9, "nds", "Fifth"); File(games, "nds").mkdirs(); File(games, "nds/Fifth.nds").writeBytes(ByteArray(64) { 2 })
        save(games, "nds/Fourth.sav", 9); save(games, "nds/Fifth.sav", 6)
        melonDsHere()
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        val there = server.saves.single { it.romId == 8L }.data
        val opened = System.currentTimeMillis() - 1_000
        written(games, "moved/Fourth.sav", 13)
        engine.used("melonds", opened); engine.sync()
        settled(File(games, "moved"))
        val now = engine.snapshot.value.statuses.filter { it.source == "melonds" }.associateBy { it.title }
        assertEquals(GameState.CONFLICT, now.getValue("Fourth").state)
        // The other game stays where it is, and nothing of it is asked.
        assertTrue(engine.calledSynced(now.getValue("Fifth")), now.toString())
        assertEquals(File(games, "nds"), File(engine.given("melonds")!!)); assertFalse(File(games, "moved/Fifth.sav").exists())
        assertTrue(server.saves.filter { it.romId == 8L }.last().data.contentEquals(there))
    }

    @Test
    fun `one look asks the server for each list once, however many emulators there are`() {
        val every = SaveSources.all.map { it.emulator }.distinct().filter { it != Engine.RETROARCH }
        melonDsHere(); Engine.installedForTest = { every.map { app(it, it) } }
        for (id in every) { File(games, "saves-$id").mkdirs(); engine.store.setText("src:$id", "${games.path}/saves-$id"); engine.store.setChosen(id, true); File(games, "states-$id").mkdirs(); engine.giveStatesOf(id, "${games.path}/states-$id") }
        save(games, "nds/Fourth.sav", 9); engine.store.setText("src:melonds", "${games.path}/nds")
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        Thread.sleep(1_500); server.asked.clear()
        engine.sync(); Thread.sleep(1_500)
        fun times(what: String) = server.asked.count { Regex(what).containsMatchIn(it) }
        val said = server.asked.toString()
        assertTrue(times("/api/saves$") == 1, said)
        // The states are looked at on their own, after the saves.
        assertTrue(times("/api/states$") == 1, said)
        assertTrue(times("/api/platforms$") <= 2, said)
    }

    @Test
    fun `what a person presses is done before a look that is under way goes on, and the look is then finished`() {
        val (first, _, last) = three(); val before = server.saves.size
        save(saves, "mGBA/Game.srm", 11); save(last.parentFile, "Fourth.sav", 13)
        // The look is held at the first save it sends, with an emulator still to come.
        val reached = java.util.concurrent.CountDownLatch(1); val go = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if (it.startsWith("POST /api/saves?") && reached.count > 0) { reached.countDown(); go.await(20, java.util.concurrent.TimeUnit.SECONDS) }; null }
        val look = kotlin.concurrent.thread { engine.sync() }
        assertTrue(reached.await(20, java.util.concurrent.TimeUnit.SECONDS))
        var sent: Boolean? = null
        val press = kotlin.concurrent.thread { engine.decide(null, "rom:1") { _, _ -> sent = 8L in sentSince(before); null } }
        until("the press waits its turn") { press.state == Thread.State.BLOCKED }
        go.countDown(); press.join(20_000); look.join(60_000)
        assertEquals(false, sent, "the press waited for every emulator")
        assertEquals(listOf(5L, 8L), sentSince(before), "the look was not finished"); assertTrue(first.exists()); assertFalse(engine.snapshot.value.running)
    }

    @Test
    fun `a press does not wait for the search of the whole device`() {
        save(games, "nds/Fourth.sav", 9); save(saves, "mGBA/Game.srm", 3); melonDsHere(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        // An emulator was left without a new save: the rest of the device is searched, which can take long on a large card.
        val searching = java.util.concurrent.CountDownLatch(1); val go = java.util.concurrent.CountDownLatch(1)
        engine.changedForTest = { searching.countDown(); go.await(20, java.util.concurrent.TimeUnit.SECONDS); emptyMap() }
        engine.used("melonds", System.currentTimeMillis() - 1_000)
        val look = kotlin.concurrent.thread { engine.sync() }
        assertTrue(searching.await(20, java.util.concurrent.TimeUnit.SECONDS))
        var done = false
        val press = kotlin.concurrent.thread { engine.decide(null, "rom:5") { _, _ -> done = true; null } }
        press.join(3_000); val before = done
        go.countDown(); press.join(20_000); look.join(60_000); engine.changedForTest = null
        assertTrue(before, "the press waited for the search")
    }

    @Test
    fun `only where an emulator can write is searched, not what other apps keep`() {
        val root = Files.createTempDirectory("storage").toFile()
        for (path in listOf("ROMs/nds/Game.sav", "Android/data/other.app/files/Game.sav", "Games/Android/Game.sav")) File(root, path).apply { parentFile!!.mkdirs(); writeText("x") }
        assertEquals(setOf("ROMs/nds/Game.sav", "Games/Android/Game.sav"), Engine.changedIn(root.path, 0).map { File(it.first).relativeTo(root).invariantSeparatorsPath }.toSet())
        // Through the unlock only the emulator's own folder is asked for: everything else that needs it waits meanwhile.
        val asked = Engine.changedCommand(listOf("/storage/emulated/0", "/storage/AB CD"), "emu.lator", 3)
        assertTrue(asked.startsWith("find '/storage/emulated/0/Android/data/emu.lator' '/storage/AB CD/Android/data/emu.lator' -type f"), asked)
    }

    @Test
    fun `a device does not answer its own message that something changed`() {
        val mine = java.net.NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.filter { !it.isLoopbackAddress }
        assertTrue(mine.isNotEmpty() && mine.all(Nudge::ownVoice))
        assertFalse(Nudge.ownVoice(java.net.InetAddress.getByName("203.0.113.7")))
    }

    @Test
    fun `a memory card save sent by another device is noticed without being told, and Disko does not call the earlier one synced`() {
        server.games += FakeServer.Game(8, "ps2", "Racer"); File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(ByteArray(64) { 1 })
        val cards = File(games, "memcards").apply { mkdirs() }; File(cards, "Mcd001.ps2").writeBytes(ByteArray(8_650_752) { -1 })
        val ps2 = app("nethersx2", "NetherSX2"); Engine.installedForTest = { listOf(ps2) }
        engine.library.addFolder(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2")
        var snapshot = 1
        server.trouble = { asked ->
            when {
                "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":64,\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80}]}],\"total\":1}".toByteArray())
                "/api/channels" in asked -> HttpResponse(200, "[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"someone else's\",\"is_own\":true,\"current_snapshot_id\":$snapshot,\"current\":null}]".toByteArray())
                else -> null
            }
        }
        engine.sync(); until("the look is over") { !engine.snapshot.value.running }
        engine.serverMoved(); assertFalse(engine.serverMoved(), "nothing has changed")
        engine.atOpen(ps2); val before = server.asked.size
        engine.atOpen(ps2); val quiet = server.asked.size - before
        snapshot = 2
        assertTrue(engine.serverMoved(), "another device has saved: " + server.asked)
        val from = server.asked.size; engine.atOpen(ps2)
        assertTrue(server.asked.size - from > quiet, "looked at before anything is said: " + server.asked.drop(from))
    }

    @Test
    fun `saves copied to another folder and played on there go on from the copy, with nothing asked`() {
        save(games, "nds/Fourth.sav", 9); save(games, "moved/Fourth.sav", 9)
        engine.library.addFolder(games.path); engine.library.refreshNow()
        melonDsHere(); engine.store.setText("src:melonds", "${games.path}/nds"); engine.store.setChosen("melonds", true)
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        engine.atOpen(app("melonds", "melonDS")); val opened = System.currentTimeMillis()
        val played = File(games, "moved/Fourth.sav").apply { val was = readBytes(); was[7] = 77; writeBytes(was); setLastModified(System.currentTimeMillis() + 2_000) }
        engine.used("melonds", opened); engine.sync(); settled(File(games, "moved")); engine.sync()
        assertEquals(listOf(File(games, "nds"), File(games, "moved")), engine.homesOf("melonds").map(::File))
        until("the look is over") { !engine.snapshot.value.running }
        assertEquals(listOf(GameState.IN_SYNC), engine.snapshot.value.statuses.filter { it.source == "melonds" }.map { it.state }, engine.snapshot.value.statuses.toString())
        assertTrue(io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(server.saves.last { it.romId == 8L }.data).values.single().contentEquals(played.readBytes()))
    }

    @Test
    fun `a save seen in another folder moves the emulator there, and a different save there is a clash`() {
        save(games, "nds/Fourth.sav", 9)
        melonDsHere()
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        val opened = System.currentTimeMillis() - 1_000
        // The folder was changed inside the emulator, and nothing of it is left in the old one.
        File(games, "nds/Fourth.sav").delete(); written(games, "moved/Fourth.sav", 13)
        engine.used("melonds", opened); engine.sync()
        assertEquals(listOf(File(games, "moved")), engine.homesOf("melonds").map(::File))
        settled(File(games, "moved"))
        assertEquals(GameState.CONFLICT, engine.snapshot.value.statuses.single { it.source == "melonds" }.state)
    }

    @Test
    fun `after a use, a save written anywhere on the device is found`() {
        save(games, "nds/Fourth.sav", 9)
        melonDsHere()
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        val far = Files.createTempDirectory("far").toFile(); val opened = System.currentTimeMillis() - 1_000
        var asked = 0
        engine.changedForTest = { asked++; far.walkTopDown().filter { it.isFile }.associate { "/" + it.invariantSeparatorsPath.removePrefix("/") to it.lastModified() } }
        // Written where it is known: the rest of the device is not looked through.
        written(games, "nds/Fourth.sav", 11); engine.used("melonds", opened); engine.sync()
        assertEquals(0, asked)
        settled(games)
        written(far, "saves/Fourth.sav", 12); engine.used("melonds", System.currentTimeMillis() - 1_000); engine.sync()
        assertEquals(1, asked); assertEquals(2, engine.homesOf("melonds").size)
        assertTrue(engine.homesOf("melonds").last().endsWith("saves"))
    }

    @Test
    fun `a game whose save lies in two folders is not called synced until its emulator was seen to write one`() {
        save(games, "nds/Fourth.sav", 9); save(games, "nds/Fifth.sav", 6)
        server.games += FakeServer.Game(9, "nds", "Fifth"); File(games, "nds/Fifth.nds").writeBytes(ByteArray(64) { 2 })
        melonDsHere()
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        fun fifth() = engine.snapshot.value.statuses.single { it.title == "Fifth" }
        assertTrue(engine.calledSynced(fifth()))
        // Its emulator saves another game in a folder that holds a copy of this one.
        save(games, "other/Fifth.sav", 3); val opened = System.currentTimeMillis() - 1_000
        written(games, "other/Fourth.sav", 9); engine.used("melonds", opened); engine.sync()
        assertFalse(engine.calledSynced(fifth()), fifth().toString())
        written(games, "nds/Fifth.sav", 6); engine.used("melonds", System.currentTimeMillis() - 1_000); engine.sync(); settled(games)
        assertTrue(engine.calledSynced(fifth()), fifth().toString())
    }

    @Test
    fun `an older list does not bring back an emulator that was taken out`() {
        val own = org.json.JSONObject(Emulators::class.java.getResourceAsStream("/emulators.json")!!.readBytes().decodeToString()).getInt("version")
        val kept = File(app.filesDir, "emulators.json")
        fun list(version: Int) = """{"version": $version, "emulators": [{"id": "gone", "name": "Gone", "systems": "Any", "plays": [], "packages": ["com.gone.app"]}]}"""
        try {
            kept.writeText(list(own)); Emulators.load(app)
            assertFalse(Emulators.known.any { it.id == "gone" })
            kept.writeText(list(own + 1)); Emulators.load(app)
            assertTrue(Emulators.known.any { it.id == "gone" }, "a newer list is taken")
        } finally { kept.delete(); Emulators.forgetForTest(app) }
    }

    @Test
    fun `every emulator's saves are looked for after a use, wherever it wrote them`() {
        // A save of each, as that emulator lays it out, in a folder nobody told the app about.
        val layouts = mapOf(
            "ppsspp" to "ULUS10025DATA00/DATA.BIN", "azahar" to "Nintendo 3DS/${"0".repeat(32)}/${"0".repeat(32)}/title/00040000/000edf00/data/00000001/main",
            "dolphin" to "GC/USA/Card A/69-GGEE-beyond.gci", "pokedaisy" to "Some Game.srm", "melonds" to "Some Game.sav",
            "gopher64" to "Some Game-${"A".repeat(64)}.eep", "armsx2" to "mcd001.ps2", "nethersx2" to "Mcd001.ps2",
            "peanuts" to "0100ABCD12340000/save.dat",
        )
        val named = Emulators.known.map { it.id }.filter { Emulators.synced(it) && it != Engine.RETROARCH }
        assertEquals(emptySet(), named.toSet() - layouts.keys.toSet(), "an emulator with no layout here is one this does not look at")
        Engine.installedForTest = { layouts.keys.map { app(it, it) } }
        for ((id, path) in layouts) {
            val far = Files.createTempDirectory("far-$id").toFile(); written(far, path, 7)
            SaveSources.under(id).firstOrNull()?.marker?.invoke(path)?.let { File(far, it).createNewFile() }
            engine.changedForTest = { far.walkTopDown().filter { it.isFile }.associate { "/" + it.invariantSeparatorsPath.removePrefix("/") to it.lastModified() } }
            engine.used(id, System.currentTimeMillis() - 1_000); engine.sync()
            assertTrue(engine.given(id)?.contains(far.name) == true, "$id: ${engine.given(id)}")
        }
    }

    @Test
    fun `one game file with two titles has one save, made of both`() {
        val first = 0x0100ABCD12340000L; val second = 0x0100ABCD56780000L
        val file = java.nio.ByteBuffer.allocate(0x80 + 0x30 + 2 * 0x40 + 10).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        file.putInt(0, 0x0150554E); file.putLong(8, 0x80); file.putInt(0x48, 2); file.putLong(0xB0, first); file.putLong(0xF0, second)
        File(games, "switch/Two In One.nup").apply { parentFile.mkdirs(); writeBytes(file.array()) }
        server.games += FakeServer.Game(31, "switch", "Two In One")
        val own = Files.createTempDirectory("peanuts").toFile(); Engine.installedForTest = { listOf(app("peanuts", "Peanuts Native")) }
        save(own, "%016X/save.dat".format(first), 3); save(own, "%016X/save.dat".format(second), 4)
        engine.store.setText("src:peanuts", own.path); engine.store.setChosen("peanuts", true)
        engine.library.addFolder(games.path); engine.library.refreshNow(); engine.sync()
        assertEquals(mapOf("Two In One" to GameState.SENT), statesOf())
        assertEquals(setOf("%016X/save.dat".format(first), "%016X/save.dat".format(second)), io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(server.saves.single { it.romId == 31L }.data).keys)
        // Before the games are read again, the save is no smaller than it was.
        engine = Engine.forTest(RuntimeEnvironment.getApplication()); engine.sync()
        assertEquals(1, server.saves.count { it.romId == 31L })
        // Playing the second title is a new save of the same game.
        save(own, "%016X/save.dat".format(second), 5); engine.sync()
        assertEquals(2, server.saves.count { it.romId == 31L }); assertEquals(mapOf("Two In One" to GameState.SENT), statesOf())
    }

    @Test
    fun `a folder that only looks like an emulator's saves is not taken for them`() {
        val number = "0100ABCD12340000"; val far = Files.createTempDirectory("peanuts").toFile()
        Engine.installedForTest = { listOf(app("peanuts", "Peanuts Native")) }
        // The game as it was made ready to play, and copies of its save beside the game: neither is where it saves.
        written(far, "files/packs/$number/main.bin", 3); written(far, "game/save-backups/$number/20261204-205646/main/save.dat", 4)
        engine.changedForTest = { far.walkTopDown().filter { it.isFile }.associate { it.invariantSeparatorsPath.let { p -> if (p.startsWith("/")) p else "/$p" } to it.lastModified() } }
        fun use() { engine.used("peanuts", System.currentTimeMillis() - 1_000); engine.sync() }
        use(); assertNull(engine.given("peanuts"))
        written(far, "files/saves/$number/save.dat", 5); File(far, "files/saves/$number.lock").createNewFile()
        use(); assertTrue(engine.given("peanuts")!!.endsWith("/files/saves"), engine.given("peanuts"))
    }

    @Test
    fun `a save beside its game is followed there, whichever name it has, and a blank one elsewhere is not it`() {
        server.games += FakeServer.Game(8, "gba", "Pok\u00e9mon Test (v2.1)")
        val own = Files.createTempDirectory("app").toFile(); val beside = File(games, "Pokemon")
        File(own, "Pok\u00e9mon Test (v2.1).sav").writeBytes(ByteArray(400) { -1 }); File(own, "Pok\u00e9mon Test (v2.1).sav").setLastModified(System.currentTimeMillis() - 900_000)
        Engine.installedForTest = { listOf(app("pokedaisy", "PokeDaisy")) }
        File(beside, "Pok\u00e9mon Test (v2.1).gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 1 }) }
        save(beside, "pokedaisy-backups/Pok\u00e9mon Test (v2.1).backup-1.srm", 3); save(beside, "Pok\u00e9mon Test (v2.1).backup-2.srm", 4)
        engine.store.setText("src:pokedaisy", own.path); engine.store.setChosen("pokedaisy", true)
        engine.library.addFolder(games.path); engine.library.refreshNow(); engine.sync()
        val played = written(beside, "Pok\u00e9mon Test (v2.1).srm", 5); played.setLastModified(System.currentTimeMillis() - 3_600_000)
        engine.atOpen(app("pokedaisy", "PokeDaisy")); val opened = System.currentTimeMillis()
        assertTrue(engine.used("pokedaisy", opened, last = false), "nothing seen yet: asked once more"); engine.sync()
        // It writes the save out some seconds after it was left, and gives it an earlier date.
        written(beside, "Pok\u00e9mon Test (v2.1).srm", 9); played.setLastModified(opened - 700_000)
        assertFalse(engine.used("pokedaisy", opened)); engine.sync()
        assertEquals(listOf(own, beside), engine.homesOf("pokedaisy").map(::File))
        until("the save it plays is sent") { server.saves.any { it.romId == 8L } && !engine.snapshot.value.running }
        val sent = server.saves.filter { it.romId == 8L }.map { one -> io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(one.data).mapValues { it.value.take(4) } }
        assertEquals(played.readBytes().take(4), sent.last().values.single(), "$sent " + engine.snapshot.value.statuses)
        assertEquals(1, engine.snapshot.value.statuses.count { it.source == "pokedaisy" }, engine.snapshot.value.statuses.toString())
    }

    @Test
    fun `an emulator waiting for its first save is shown, and nothing is asked`() {
        melonDsHere(apart = true)
        engine.sync()
        val tile = engine.tiles().single()
        assertEquals("melonds", tile.id); assertNull(tile.mark); assertTrue(tile.dimmed); assertEquals("Save once to start", tile.words)
        assertTrue(engine.notSetUp(listOf(app("melonds", "melonDS"))).isEmpty())
        assertTrue(engine.snapshot.value.needUser.isEmpty())
    }

    @Test
    fun `an emulator still waiting for its first save is told to save once when it opens`() {
        melonDsHere(apart = true)
        engine.sync()
        assertEquals("Save once to start syncing", engine.atOpen(app("melonds", "melonDS"))!!.line)
    }

    // ---- R08 ----

    @Test
    fun `a folder found alone by looking is trusted at once, and a place pointed at only once a save is seen there`() {
        save(games, "nds/Fourth.sav", 9)
        melonDsHere()
        engine.sync()
        assertTrue(engine.trusted("melonds"))
        val place = Files.createTempDirectory("card").toFile()
        save(place, "emu/files/saves/Fourth.sav", 9)
        engine.give("melonds", place.path, "melonDS")
        engine.sync()
        assertEquals(File(place, "emu/files/saves"), File(engine.given("melonds")!!))
        assertFalse(engine.trusted("melonds"))
        val opened = System.currentTimeMillis() - 1_000
        written(place, "emu/files/saves/Fourth.sav", 15)
        engine.used("melonds", opened); engine.sync()
        assertTrue(engine.trusted("melonds"))
    }

    @Test
    fun `Disko says the same of a folder not yet trusted, whether or not the game is known`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the first sync") { server.uploads == 1 && !engine.snapshot.value.running }
        val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        roms("Game")
        val unknown = engine.atOpen(app)!!
        started("Game"); val known = engine.light(app)!!
        assertEquals(known.kind to known.line, unknown.kind to unknown.line)
        assertFalse("synced" in unknown.line, unknown.line)
    }

    @Test
    fun `a game is called synced only once its emulator's folder is trusted`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        val first = engine.snapshot.value.statuses.single()
        assertTrue(first.state == GameState.SENT || first.state == GameState.IN_SYNC)
        assertFalse(engine.calledSynced(first))
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        assertTrue(engine.calledSynced(engine.snapshot.value.statuses.single()))
    }

    @Test
    fun `an emulator is seen to save by a save that appears or changes after it was first looked at`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        assertFalse(engine.live(Engine.RETROARCH))
        // A save for another game appears: only the emulator makes one.
        save(saves, "mGBA/Other.srm", 7); engine.sync()
        assertTrue(engine.live(Engine.RETROARCH))
    }

    // ---- R05, R07, R34 ----

    @Test
    fun `nothing is sent or fetched before a server is connected`() {
        engine.disconnect()
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); engine.sync()
        assertEquals(0, server.uploads)
        assertTrue(server.asked.none { it.startsWith("GET /api/saves") })
    }

    @Test
    fun `saves sync from the first look after a server is connected, with no plan`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        assertEquals(1, server.uploads)
        assertFalse(engine.snapshot.value.awaitingFirstSync)
    }

    @Test
    fun `on a new device, a differing save is a clash, not an upload over the server's`() {
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 })
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        assertEquals(GameState.CONFLICT, statesOf()["Game"])
        assertEquals(0, server.uploads)
        assertTrue(server.saves.single().data.all { it == 9.toByte() })
    }

    // ---- R71, R100, R101 ----

    private val raHere get() = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)

    @Test
    fun `an emulator's mark is the worst of its games`() {
        retroArchOpen()
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet(); engine.autoUpload = true; Engine.wifiForTest = { false }
        assertEquals(Engine.Mark.SYNCED, engine.tiles(listOf(raHere)).single().mark)
        // A save for a game the server lacks, whose game file is here: on its way there.
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        assertEquals(Engine.Mark.GOING, engine.tiles(listOf(raHere)).single().mark)
        // A clash as well: that is the worst.
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        assertEquals(Engine.Mark.NEEDS, engine.tiles(listOf(raHere)).single().mark)
    }

    @Test
    fun `a game's card and its emulator's card never disagree on what needs the user`() {
        retroArchOpen()
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet(); Engine.wifiForTest = { false }
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        // However the games stand: uploads by themselves or not, with a clash or without.
        for (clash in listOf(false, true)) {
            if (clash) { server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync() }
            for (off in listOf(false, true)) {
                engine.autoUpload = !off
                val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
                val cards = engine.pageGames(entries, Engine.RETROARCH).filter { engine.markOf(it) == Engine.Mark.NEEDS }.map { it.title }.sorted()
                assertEquals(engine.partsOf(Engine.RETROARCH).needs.map { it.title }.distinct().sorted(), cards, "clash $clash, upload off $off")
                assertEquals(listOfNotNull("Game".takeIf { clash }), cards)
                assertEquals(if (off) Engine.Mark.OFF else Engine.Mark.GOING, engine.pageGames(entries, Engine.RETROARCH).first { it.title == "Only here" }.let { engine.markOf(it) })
            }
        }
    }

    @Test
    fun `the status page has one tile per emulator the app can look after, those that need the user first`() {
        retroArchOpen()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        val tiles = engine.tiles(listOf(app("melonds", "melonDS"), raHere, app("eden", "Eden")))
        assertEquals(listOf(Engine.RETROARCH, "melonds"), tiles.map { it.id })
        assertEquals(Engine.Mark.NEEDS, tiles.first().mark)
    }

    @Test
    fun `a card keeps its place on the home page unless it needs the user`() {
        val installed = listOf(app("melonds", "melonDS"), retroArchOpen(), app("ppsspp", "PPSSPP")); engine.autoUpload = false
        fun order() = engine.tiles(installed).map { it.id }
        val before = order()
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        assertEquals(Engine.Mark.OFF, engine.tiles(installed).first { it.id == Engine.RETROARCH }.mark)
        assertEquals(listOf("melonds", Engine.RETROARCH, "ppsspp"), before)
        assertEquals(before, order())
    }

    @Test
    fun `as the app opens, an emulator's card has no mark until the games here have been read, and then the right one`() {
        val installed = listOf(retroArchOpen()); engine.autoUpload = false
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        val closed = engine.tiles(installed)
        assertEquals(Engine.Mark.OFF to "1 game not on server", closed.single().let { it.mark to it.words })
        assertTrue(closed.single().at > 0)
        // Opened again: nothing has been read, and nothing has been asked.
        val opened = Engine.forTest(RuntimeEnvironment.getApplication())
        assertFalse(opened.library.flow.value.read)
        assertEquals(listOf(Engine.Tile(Engine.RETROARCH, "RetroArch", null, "", false)), opened.tiles(installed))
        opened.library.refreshNow()
        assertTrue(opened.library.flow.value.read)
        assertEquals(closed, opened.tiles(installed))
    }

    @Test
    fun `a tile says all synced only when everything of that emulator is in sync and its folder is trusted`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        assertTrue(engine.tiles(listOf(raHere)).single().mark != Engine.Mark.SYNCED)
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        assertEquals(Engine.Mark.SYNCED to "All synced", engine.tiles(listOf(raHere)).single().let { it.mark to it.words })
    }

    @Test
    fun `an emulator's page is what needs the user, then its saves, a save whose game is uploading among them`() {
        retroArchOpen()
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet(); engine.autoUpload = true; Engine.wifiForTest = { false }
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Other.srm", 5); save(saves, "mGBA/Only here.srm", 9); engine.sync()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        val parts = engine.partsOf(Engine.RETROARCH)
        assertEquals(listOf("Game"), parts.needs.map { it.title })
        assertEquals(listOf("Only here", "Other"), parts.saves.map { it.title }.sorted())
        assertEquals(Engine.Mark.GOING, parts.saves.first { it.title == "Only here" }.let { engine.markOf(it) })
    }

    @Test
    fun `a save whose game cannot go up by itself is said to be not on the server, and never asks`() {
        retroArchOpen()
        engine.autoUpload = false
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        assertEquals(emptyList(), engine.partsOf(Engine.RETROARCH).needs.map { it.title })
        assertEquals(Engine.Mark.OFF to "1 game not on server", engine.tiles(listOf(raHere)).single().let { it.mark to it.words })
        // A clash beside it is what the card speaks of.
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        assertEquals(Engine.Mark.NEEDS to "1 game to review", engine.tiles(listOf(raHere)).single().let { it.mark to it.words })
    }

    @Test
    fun `Played is what needs the user, then the last played first, a game with only a save state among them`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        engine.autoUpload = false
        rom("gba/Only here.gba"); rom("gba/Never played.gba"); rom("gba/Only a state.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); save(saves, "mGBA/Other.srm", 5); engine.sync()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        statesAre(listOf(io.github.anakin06labs.pixelrelay.core.StateStatus(null, "Only a state", null, "0", "mGBA/Only a state.state", io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, "", 10, 5_000, false)))
        val page = engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH)
        assertTrue(page.any { it.title == "Never played" }, "All games lacks one never played")
        for (order in listOf(page, page.reversed(), page.shuffled(kotlin.random.Random(3)))) {
            val played = engine.playedGames(order)
            assertEquals("Game", played.first().title)
            assertEquals(setOf("Game", "Only here", "Other", "Only a state"), played.map { it.title }.toSet())
            assertTrue(played.none { engine.markOf(it) == null }, "a played game says nothing of how it stands")
            // Not being on the server does not move a game: after what needs the user, only when it was played counts.
            assertEquals(played.drop(1).map { it.at }.sortedDescending(), played.drop(1).map { it.at })
        }
    }

    @Test
    fun `under a game's name stand its system and when it was last saved`() {
        val zone = java.time.ZoneId.of("America/Denver"); val us = java.util.Locale.US
        fun at(text: String) = java.time.LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-22T18:00:00")
        fun short(text: String) = savedShort(at(text), now, zone, us)
        fun long(text: String) = savedLong(at(text), now, zone, us)
        assertEquals(listOf("4:30 PM", "12:00 AM", "Yesterday", "Yesterday", "20 Dec", "28 Nov", "31 Dec 2025"), listOf("2026-12-22T16:30:00", "2026-12-22T00:00:00", "2026-12-21T23:59:00", "2026-12-21T00:01:00", "2026-12-20T23:00:00", "2026-11-28T10:00:00", "2025-12-31T10:00:00").map(::short))
        assertEquals(listOf("Today, 4:30 PM", "Yesterday, 9:15 PM", "13 Dec, 9:43 PM", "3 Feb 2024, 8:05 AM"), listOf("2026-12-22T16:30:00", "2026-12-21T21:15:00", "2026-12-13T21:43:00", "2024-02-03T08:05:00").map(::long))
        assertEquals("", savedShort(0, now, zone, us)); assertEquals("", savedLong(0, now, zone, us))
        // On a card: where it belongs, then when. One never played has only the first, and nothing says how it stands in words.
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        rom("gba/Never played.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        val page = engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH)
        assertEquals("GBA", cardLine("GBA", page.first { it.title == "Never played" }))
        val played = page.first { it.title == "Game" }
        assertEquals("GBA · " + savedShort(played.at), cardLine("GBA", played))
    }

    @Test
    fun `every mark has a shape and a colour of its own, and is read easily on its card`() {
        assertEquals(Engine.Mark.entries.toSet(), MarkLook.entries.map { it.mark }.toSet())
        assertEquals(MarkLook.entries.size, MarkLook.entries.map { it.icon }.toSet().size, "two marks have one shape")
        assertEquals(MarkLook.entries.size, MarkLook.entries.map { it.spoken }.toSet().size, "two marks are said alike")
        fun light(colour: androidx.compose.ui.graphics.Color): Double {
            fun part(v: Float) = if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            return 0.2126 * part(colour.red) + 0.7152 * part(colour.green) + 0.0722 * part(colour.blue)
        }
        fun apart(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color) = listOf(light(a), light(b)).sorted().let { (low, high) -> (high + 0.05) / (low + 0.05) }
        val dark = Px.dark
        try {
            for (theme in listOf(true, false)) {
                Px.dark = theme
                assertEquals(MarkLook.entries.size, MarkLook.entries.map { it.colour() }.toSet().size, "two marks have one colour")
                for (look in MarkLook.entries) for ((name, ground) in listOf("card" to Px.Card, "panel" to Px.Panel)) apart(look.colour(), ground).let { assertTrue(it >= 4.5, "$look on a $name, dark $theme: $it") }
            }
        } finally { Px.dark = dark }
    }

    // ---- R79, a game's history ----

    private fun historyNow(title: String = "Game"): List<HistoryRow> {
        val saves = engine.snapshot.value.statuses.filter { it.title == title }
        return historyOf(engine, saves, engine.states.value.filter { it.title == title }, engine.serverHistory(listOf(5L), saves)!!)
    }

    @Test
    fun `a game played on save states alone carries a mark as well`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        rom("gba/Leaf.gba"); server.games += FakeServer.Game(44, "gba", "Leaf"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        fun marked(outcome: io.github.anakin06labs.pixelrelay.core.StateOutcome, there: Boolean): Engine.Mark? {
            statesAre(listOf(io.github.anakin06labs.pixelrelay.core.StateStatus(44, "Leaf", "gba", "0", "mGBA/Leaf.state", outcome, "", 10, 5_000, there)))
            return engine.markOf(engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH).first { it.title == "Leaf" })
        }
        assertEquals(Engine.Mark.SYNCED, marked(io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, true))
        assertEquals(Engine.Mark.GOING, marked(io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING, false))
    }

    @Test
    fun `a game's history has every save and state, on this device and on the server, whoever sent it`() {
        retroArchOpen()
        // On the server besides: an old one on the line every save was once on, one of another emulator, one of another app, and the file kept beside a save.
        server.hold(5, "autosave", "Game.srm", ByteArray(900) { 1 })
        server.hold(5, "pixelrelay-" + SaveSources.of("ppsspp-core")!!.line, "Game.prsave", ByteArray(800) { 2 })
        server.hold(5, "someone's own", "Theirs.sav", ByteArray(700) { 3 })
        server.hold(5, "pixelrelay-beside", "Game.rtc", ByteArray(16) { 4 })
        server.holdState(5, "Game.state1", ByteArray(60) { 5 }, core = "mGBA")
        statesAre(listOf(io.github.anakin06labs.pixelrelay.core.StateStatus(5, "Game", null, "0", "mGBA/Game.state", io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, "", 50, 5_000, true)))
        val rows = historyNow()
        assertEquals(listOf("mGBA", "mGBA", "autosave", SaveSources.of("ppsspp-core")!!.name, "someone's own").sorted(), rows.filter { !it.state }.map { it.by }.sorted())
        assertEquals(listOf("Game.state", "Game.state1"), rows.filter { it.state }.map { it.name }.sorted())
        assertTrue(rows.first().current, "the save in use is not the first")
        assertEquals(rows.drop(1).map { it.at }.sortedDescending(), rows.drop(1).map { it.at }, "not the newest first")
        assertEquals(rows.size, rows.map { it.id }.toSet().size, "two rows are one to the list")
        // One is in use. What RetroArch can open can be put back; another emulator's or another app's cannot be from here.
        assertEquals(1, rows.count { it.current })
        assertEquals(setOf("mGBA", "autosave"), rows.filter { it.status != null }.map { it.by }.toSet())
        // The server out of reach: what is on this device is still listed.
        server.down = true
        assertNull(engine.serverHistory(listOf(5L), emptyList()))
        val here = historyOf(engine, engine.snapshot.value.statuses.filter { it.title == "Game" }, emptyList(), null)
        assertEquals(2, here.size); assertEquals(1, here.count { it.current })
    }

    @Test
    fun `a save in a game's history is said to be from the device that sent it`() {
        retroArchOpen()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 })
        server.names["third"] = "Desk"
        server.saves += FakeServer.Save(990, 5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 8 }, 2_000, "third")
        val by = historyNow().groupBy { it.device }.mapValues { it.value.size }
        assertEquals(mapOf<String?, Int>(THIS_DEVICE to 2, "Second handheld" to 1, "Desk" to 1), by)
    }

    @Test
    fun `a save keeps its device's name when the server drops its first copy`() {
        retroArchOpen()
        val theirs = ByteArray(400) { 9 }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", theirs)
        assertEquals(1, historyNow().count { it.device == "Second handheld" })
        // Put back on another device, it is sent again from there; then the server lets go of its first copy.
        server.names["third"] = "Desk"
        server.saves.removeAll { it.data.contentEquals(theirs) }
        server.saves += FakeServer.Save(991, 5, "pixelrelay@mGBA", "Game.srm", theirs, 9_000, "third")
        assertEquals(listOf(1, 0), listOf("Second handheld", "Desk").map { name -> historyNow().count { it.device == name } })
        // Gone from the server altogether and put back from here: still theirs.
        server.saves.removeAll { it.data.contentEquals(theirs) }
        server.saves += FakeServer.Save(992, 5, "pixelrelay@mGBA", "Game.srm", theirs, 9_500, engine.store.deviceId)
        assertEquals(1, historyNow().count { it.device == "Second handheld" })
    }

    @Test
    fun `a save is called what its emulator called it, not what it was packed as`() {
        val inside = mapOf("ULUS10025SAVE000/DATA.BIN" to ByteArray(40) { 1 }, "ULUS10025SAVE000/ICON0.PNG" to ByteArray(9) { 2 })
        assertEquals("ULUS10025SAVE000", io.github.anakin06labs.pixelrelay.core.saveNameOf(inside.keys))
        assertEquals("Fourth.sav", io.github.anakin06labs.pixelrelay.core.saveNameOf(listOf("Fourth.sav")))
        assertEquals("A.gci, B.gci +1", io.github.anakin06labs.pixelrelay.core.saveNameOf(listOf("USA/A.gci", "USA/B.gci", "USA/C.gci").map { it.removePrefix("USA/") }))
        assertNull(io.github.anakin06labs.pixelrelay.core.saveNameOf(emptyList()))
        fun name(vararg paths: String) = io.github.anakin06labs.pixelrelay.core.saveNameOf(paths.toList())
        // Files of one name are named once, and a folder with only a number is no name.
        assertEquals("Game-0CA3.eep, .mpk", name("Game-0CA3.eep", "Game-0CA3.mpk"))
        val title = "title/00040000/0010bf00/data"
        assertEquals("savedata.dat", name("$title/00000001/savedata.dat", "$title/00000001.metadata"))
        assertEquals("save_data", name("$title/00000001/save_data/a.bin", "$title/00000001/save_data/b.bin", "$title/00000001.metadata"))
        assertEquals("main", name("$title/00000001/main", "$title/00000001.metadata", "extdata/00000000/0000055D/icon", "extdata/00000000/0000055D/user/x.bin"))
        assertEquals("a.bin, b.bin", name("$title/00000001/a.bin", "$title/00000001/b.bin", "$title/00000001.metadata"))
        assertEquals("ULUS1DATA00, ULUS1SYS", name("ULUS1DATA00/A.BIN", "ULUS1DATA00/B.PNG", "ULUS1SYS/A.BIN"))
        // The time the server puts in a name is not part of it, wherever it stands; a year in brackets is the game's own.
        assertEquals("Zelda (USA).srm", io.github.anakin06labs.pixelrelay.core.ownName("Zelda (USA) [2026-12-22_22-27-59-569].srm"))
        assertEquals("Game [1999] [!].srm", io.github.anakin06labs.pixelrelay.core.ownName("Game [1999] [!].srm"))
        // A save that goes up as a package of this app's is still listed by the name its emulator gave it.
        melonDsHere()
        written(games, "nds/Fourth.sav", 9); settled(games); written(games, "nds/Fourth.sav", 4); settled(games)
        until("the save is sent") { server.saves.any { it.romId == 8L } && !engine.snapshot.value.running }
        assertTrue(server.saves.filter { it.romId == 8L }.all { it.fileName.endsWith(".prsave") })
        val status = engine.snapshot.value.statuses.single { it.source == "melonds" }
        val rows = historyOf(engine, listOf(status), emptyList(), engine.serverHistory(listOf(8L), listOf(status)))
        assertTrue(rows.isNotEmpty() && rows.all { it.name == "Fourth.sav" && it.by == "melonDS" }, rows.joinToString { it.name + " " + it.by })
    }

    @Test
    fun `a choice between two devices names the other one`() {
        retroArchOpen()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        val clash = engine.snapshot.value.statuses.single { it.title == "Game" }
        assertEquals(GameState.CONFLICT, clash.state)
        assertEquals("Second handheld" to false, engine.senderOf(clash)?.let { it.device to it.own })
    }

    @Test
    fun `Sync on a game's page is there exactly when the game does not go by itself`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet(); Engine.wifiForTest = { false }
        rom("gba/Only here.gba"); rom("gba/Never played.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        for (off in listOf(false, true)) {
            engine.autoUpload = !off
            val page = engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH)
            fun offered(title: String) = page.first { it.title == title }.let { game -> engine.offersSync(game.entries.mapNotNull { it.game }, game.played) }
            assertEquals(off, offered("Only here"), "uploads off $off")
            // The mark says the same: struck through exactly where Sync is offered.
            assertEquals(off, engine.markOf(page.first { it.title == "Only here" }) == Engine.Mark.OFF)
            assertTrue(offered("Never played"), "one never played goes only when it is sent")
            assertFalse(offered("Game"), "one that is on the server")
        }
    }

    @Test
    fun `a game on its way up is said as an upload, never as a sync`() {
        retroArchOpen()
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet(); Engine.wifiForTest = { false }
        engine.autoUpload = false
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        engine.autoUpload = true
        Engine.wifiForTest = { true }
        assertEquals(Engine.Mark.GOING to "Uploading 1 game", engine.tiles(listOf(raHere)).single().let { it.mark to it.words })
        Engine.wifiForTest = { false }
        assertEquals(Engine.Mark.GOING to "Waiting for Wi-Fi", engine.tiles(listOf(raHere)).single().let { it.mark to it.words })
    }

    // ---- R106 ----

    @Test
    fun `setup says how many games the server holds, and which of this device's games it lacks, by folder`() {
        rom("gba/Game.zip"); rom("gba/Mine.gba"); rom("snes/Other.sfc")
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        val gap = engine.library.serverGap()!!
        assertEquals(server.games.size.toLong(), gap.serverGames)
        assertEquals(mapOf("gba" to 1, "snes" to 1), gap.lacking)
    }

    @Test
    fun `Scan asks the server to look for games copied to it`() {
        rom("gba/Mine.gba")
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        assertEquals(mapOf("gba" to 1), engine.library.serverGap()!!.lacking)
        server.copiedOnPc("gba", "Mine.gba")
        assertTrue(engine.library.scanServer())
        assertEquals(emptyMap<String, Int>(), engine.library.serverGap()!!.lacking)
    }

    @Test
    fun `two new devices with different games need no first sync between them`() {
        Engine.wifiForTest = { true }
        val scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet()
        fun onServer(name: String) = server.games.firstOrNull { it.name == name }
        fun saveOn(name: String) = onServer(name)?.let { game -> server.saves.any { it.romId == game.id } } == true
        // Device A: its own games, each with a save, set up against the server first.
        engine.store.scopes = scopes; engine.autoUpload = true
        rom("gba/Shared.gba"); rom("gba/Only A.gba"); save(saves, "mGBA/Shared.srm", 3); save(saves, "mGBA/Only A.srm", 4)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
        until("device A's games and saves are on the server", seconds = 60) { saveOn("Shared") && saveOn("Only A") }
        // Device B: a new device with nothing of A's but the server. One game in common, the same file, with its own save.
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("pixelrelay", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        // Device A's background work may still be writing or tidying its files: one that vanishes mid-wipe is already gone.
        app.filesDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        engine = Engine.forTest(app); engine.store.setFlag("listOff", true); engine.connect("http://server.test", "token", "device-b"); engine.store.scopes = scopes; engine.store.setupDone = true; engine.autoUpload = true
        val romsB = Files.createTempDirectory("romsB").toFile(); val savesB = Files.createTempDirectory("savesB").toFile()
        File(roms, "gba/Shared.gba").copyTo(File(romsB, "gba/Shared.gba")); File(romsB, "gba/Only B.gba").writeBytes(ByteArray(12) { (it + 40).toByte() })
        save(savesB, "mGBA/Shared.srm", 7); save(savesB, "mGBA/Only B.srm", 8)
        engine.library.addFolder(romsB.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, savesB.path, "RetroArch"); engine.sync()
        until("device B's own game and save are on the server", seconds = 60) { saveOn("Only B") }
        engine.sync()
        // The game they share is one game on the server; its two saves are a question for this one game, nothing overwritten.
        assertEquals(1, server.games.count { it.name == "Shared" })
        assertEquals(GameState.CONFLICT, statesOf()["Shared"])
        assertTrue(saveOn("Only A"), "device A's own game was touched")
    }

    // ---- R104 ----

    @Test
    fun `an emulator that starts syncing is said once, and not again at its next save`() {
        engine.store.setupDone = true
        melonDsHere()
        engine.sync()
        val opened = System.currentTimeMillis() - 1_000
        written(games, "nds/Fourth.sav", 9)
        engine.used("melonds", opened); engine.sync()
        assertEquals(listOf("melonds"), engine.takeLiveNewsForApp())
        written(games, "nds/Fourth.sav", 10); engine.sync()
        assertTrue(engine.takeLiveNewsForApp().isEmpty()); assertTrue(engine.liveNews().isEmpty())
    }

    @Test
    fun `an emulator that starts syncing is written in Activity`() {
        engine.store.setupDone = true
        save(games, "nds/Fourth.sav", 9)
        melonDsHere()
        engine.sync()
        assertTrue(engine.activity.entries().any { "melonDS" in it.second && "synced from now on" in it.second }, engine.activity.entries().takeLast(4).toString())
    }

    // ---- R92, R96 ----

    @Test
    fun `a game with a save that is not on the server is sent by itself, and its save after it`() {
        Engine.wifiForTest = { true }
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet()
        engine.autoUpload = true
        rom("gba/Mine.gba"); save(saves, "mGBA/Mine.srm", 3)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        until("the game is sent, and its save after it", seconds = 30) { server.gamesSent == 1 && server.saves.any { save -> server.games.any { it.name == "Mine" && it.id == save.romId } } }
    }

    /** A device as setup leaves it: the server takes games from it, and it is on Wi-Fi. No setting is touched. */
    private fun newDevice(setupDone: Boolean = true) {
        Engine.wifiForTest = { true }
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet()
        engine.store.setupDone = setupDone
    }

    @Test
    fun `a game with a save uploads on a new device without a setting being touched, and one never saved in does not`() {
        newDevice()
        rom("gba/Mine.gba"); rom("gba/Never saved.gba"); save(saves, "mGBA/Mine.srm", 3)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        until("the played game is sent, its save after it", seconds = 30) { server.gamesSent == 1 && server.saves.any { save -> server.games.any { it.name == "Mine" && it.id == save.romId } } }
        repeat(2) { engine.sync() }; Thread.sleep(300)
        assertEquals(1, server.gamesSent); assertTrue(server.games.none { it.name == "Never saved" })
    }

    @Test
    fun `nothing is uploaded before setup is finished, and its last step says how many games and how large`() {
        newDevice(setupDone = false)
        rom("gba/Mine.gba"); rom("gba/Second.gba"); rom("gba/Never saved.gba"); save(saves, "mGBA/Mine.srm", 3); save(saves, "mGBA/Second.srm", 4)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        repeat(3) { engine.sync() }; Thread.sleep(500)
        assertEquals(0, server.gamesSent)
        assertEquals("2 games" to 20L, engine.playedToUpload())
        engine.store.setupDone = true; engine.sync()
        until("after setup they go", seconds = 30) { server.gamesSent == 2 }
    }

    @Test
    fun `a device where uploads were turned off before stays off`() {
        RuntimeEnvironment.getApplication().getSharedPreferences("pixelrelay", android.content.Context.MODE_PRIVATE).edit().putBoolean("autoSendOff", true).commit()
        newDevice()
        rom("gba/Mine.gba"); save(saves, "mGBA/Mine.srm", 3)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        assertFalse(engine.autoUpload)
        repeat(3) { engine.sync() }; Thread.sleep(500)
        assertEquals(0, server.gamesSent)
        engine.autoUpload = true; engine.sync()
        until("turned on, the game is sent", seconds = 30) { server.gamesSent == 1 }
    }

    @Test
    fun `a game with only a save state is uploaded by itself as well`() {
        // The server knows the console; the game is not there.
        server.games += FakeServer.Game(20, "ps2", "Another")
        three(); newDevice()
        File(roms, "ps2/Racer.iso").apply { parentFile.mkdirs(); writeBytes(ps2Disc("SLUS_212.42")) }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        val top = Files.createTempDirectory("ps2").toFile(); File(top, "memcards").mkdirs()
        old(File(top, "sstates/SLUS-21242 (D224D348).00.p2s"), 4)
        engine.give("armsx2", File(top, "memcards").invariantSeparatorsPath, "ARMSX2")
        until("the game goes up", seconds = 30) { engine.sync(); Thread.sleep(200); server.games.any { it.name == "Racer" } }
    }

    @Test
    fun `a game taken off the queue is said to be not on the server`() {
        retroArchOpen(); newDevice(); Engine.wifiForTest = { false }
        rom("gba/Only here.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        assertEquals(Engine.Mark.GOING, engine.tiles(listOf(raHere)).single().mark)
        val game = engine.library.flow.value.games.single { it.title == "Only here" }
        engine.library.sendByItself(listOf(game)); engine.library.cancel(game.key)
        assertEquals(Engine.Mark.OFF to "1 game not on server", engine.tiles(listOf(raHere)).single().let { it.mark to it.words })
        val card = engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH).first { it.title == "Only here" }
        assertEquals(Engine.Mark.OFF, engine.markOf(card))
        assertEquals(null, engine.playedToUpload(), "it was counted among those that will go")
    }

    @Test
    fun `a game on its way is said to be going once, however often the app looks meanwhile`() {
        newDevice()
        rom("gba/Mine.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        server.trouble = { if (it == "POST /api/roms/upload/start") Thread.sleep(1_500); null }
        val game = engine.library.flow.value.games.filter { it.title == "Mine" }
        engine.library.sendByItself(game)
        // Sent, it leaves the queue before the server has listed it, and the next look finds it still missing there.
        File(RuntimeEnvironment.getApplication().filesDir, "upload-queue.txt").writeText("")
        engine.library.sendByItself(game)
        assertEquals(1, engine.activity.entries().count { "game queued for upload" in it.second })
    }

    @Test
    fun `a picked game that was cut off goes on by itself, with Upload played games off`() {
        Engine.wifiForTest = { true }
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet()
        rom("gba/Picked.gba"); rom("gba/Not picked.gba")
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        server.down = true
        engine.library.upload(engine.library.flow.value.games.filter { it.title == "Picked" })
        until("it was tried") { engine.library.flow.value.transfers.size == 1 && engine.library.flow.value.active.isEmpty() }
        server.down = false
        until("it goes on", seconds = 40) { engine.sync(); Thread.sleep(300); server.gamesSent == 1 }
        until("it leaves the list") { engine.library.pickedToGo().isEmpty() }
        repeat(2) { engine.sync() }; Thread.sleep(300)
        assertEquals(1, server.gamesSent)
    }

    @Test
    fun `no game is sent by itself over mobile data`() {
        Engine.wifiForTest = { false }
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet()
        engine.autoUpload = true
        rom("gba/Mine.gba"); save(saves, "mGBA/Mine.srm", 3)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        repeat(3) { engine.sync() }
        Thread.sleep(500)
        assertEquals(0, server.gamesSent)
    }

    @Test
    fun `a game without a save, or one already on the server, does not move by itself`() {
        Engine.wifiForTest = { true }
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet()
        engine.autoUpload = true
        rom("gba/Game.zip"); rom("gba/Unplayed.gba"); save(saves, "mGBA/Game.srm", 3)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        repeat(3) { engine.sync() }
        Thread.sleep(500)
        assertEquals(0, server.gamesSent)
    }

    @Test
    fun `the queue is kept across a restart, and goes smallest first`() {
        File(roms, "gba/Big.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(5_000) { 1 }) }
        File(roms, "gba/Small.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(50) { 2 }) }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        server.down = true
        engine.library.sendByItself(engine.library.flow.value.games.filter { it.title in setOf("Big", "Small") })
        until("both have tried") { engine.library.flow.value.transfers.size == 2 && engine.library.flow.value.active.isEmpty() }
        assertEquals(listOf("Small", "Big"), engine.library.flow.value.transfers.map { it.title })
        // The app starts again: the queue is still there.
        val again = Engine.forTest(RuntimeEnvironment.getApplication())
        assertEquals(engine.library.queued().toSet(), again.library.queued().toSet())
        assertEquals(2, again.library.queued().size)
    }

    /** Two games ready to be sent, the smaller first. */
    private fun twoToSend(): List<io.github.anakin06labs.pixelrelay.core.LibraryGame> {
        File(roms, "gba/Big.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(5_000) { 1 }) }
        File(roms, "gba/Small.gba").apply { writeBytes(ByteArray(50) { 2 }) }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        return engine.library.flow.value.games.filter { it.title in setOf("Big", "Small") }.sortedBy { it.sizeBytes }
    }

    @Test
    fun `the next game is sent while the server puts the last one together`() {
        val games = twoToSend()
        val joined = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if (it.endsWith("/complete")) joined.await(20, java.util.concurrent.TimeUnit.SECONDS); null }
        try {
            engine.library.upload(games)
            until("the second is sent while the first is still being put together") { server.gamesSent == 2 }
        } finally { joined.countDown() }
        until("both are there") { engine.library.flow.value.active.isEmpty() && server.games.count { it.name in setOf("Big", "Small") } == 2 }
        assertTrue(engine.library.flow.value.transfers.all { it.error == null })
    }

    @Test
    fun `a game is done when the server lists it, not when the whole batch is`() {
        val games = twoToSend()
        val second = java.util.concurrent.CountDownLatch(1)
        // The second game's bytes take their time.
        server.trouble = { if (it.startsWith("PUT") && server.gamesSent == 2) second.await(20, java.util.concurrent.TimeUnit.SECONDS); null }
        try {
            engine.library.upload(games)
            until("the first is done while the second is on its way") { engine.library.flow.value.let { now -> now.transfers.any { it.title == "Small" && it.done } && now.active.map { it.title } == listOf("Big") } }
        } finally { second.countDown() }
        until("both are done") { engine.library.flow.value.active.isEmpty() }
    }

    // ---- R98 ----

    @Test
    fun `a game picked for later goes up only while the device charges on Wi-Fi`() {
        rom("gba/Mine.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        Engine.wifiForTest = { true }; Engine.chargingForTest = { false }
        engine.library.uploadLater(engine.library.flow.value.games.filter { it.title == "Mine" })
        repeat(2) { engine.sync() }; Thread.sleep(500)
        assertEquals(0, server.gamesSent)
        assertTrue(engine.activity.entries().any { "scheduled" in it.second }, engine.activity.entries().takeLast(3).toString())
        Engine.chargingForTest = { true }
        engine.sync()
        until("the game goes up while charging") { server.gamesSent == 1 && engine.library.flow.value.active.isEmpty() }
        assertTrue(engine.library.later().isEmpty())
    }

    @Test
    fun `games picked for later are kept across a restart`() {
        rom("gba/Mine.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        engine.library.uploadLater(engine.library.flow.value.games.filter { it.title == "Mine" })
        val again = Engine.forTest(RuntimeEnvironment.getApplication())
        assertEquals(engine.library.later(), again.library.later())
        assertEquals(1, again.library.later().size)
    }

    // ---- R91 ----

    @Test
    fun `Scan sees a game put into or taken out of a folder it already has`() {
        val roms = Files.createTempDirectory("roms").toFile()
        fun rom(path: String) = File(roms, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { path.hashCode().toByte() }) }
        fun here() = engine.library.flow.value.games.filter { it.here }.map { it.key }.toSet()
        engine.library.lookForTest = { emptyList() }
        val first = rom("gba/First.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        assertEquals(setOf("gba/First.gba"), here())
        assertFalse(engine.library.scanFolders(), "nothing changed, and Scan says something did")
        rom("snes/Second.sfc")
        assertTrue(engine.library.scanFolders(), "a game was put in, and Scan says nothing is new")
        assertEquals(setOf("gba/First.gba", "snes/Second.sfc"), here())
        first.delete(); engine.library.scanFolders()
        assertEquals(setOf("snes/Second.sfc"), here(), "a game that is gone is still said to be here")
    }

    @Test
    fun `a games folder added while the app is still looking for one is kept`() {
        rom("gba/Mine.gba")
        val begun = java.util.concurrent.CountDownLatch(1); val go = java.util.concurrent.CountDownLatch(1)
        engine.library.refreshNow()
        engine.store.romsFolder = null; engine.store.romsAsked = false
        engine.library.lookForTest = { begun.countDown(); go.await(20, java.util.concurrent.TimeUnit.SECONDS); emptyList() }
        engine.library.refresh(); assertTrue(begun.await(20, java.util.concurrent.TimeUnit.SECONDS))
        engine.library.addFolder(roms.path); go.countDown(); engine.library.refreshNow()
        assertEquals(listOf(roms.path), engine.library.romsRoots.map { it.path })
        assertTrue(engine.library.flow.value.games.any { it.title == "Mine" && it.here })
    }

    // ---- R110: the queue ----

    private fun going() = engine.library.going().associate { it.title to it.how }

    @Test
    fun `cancelling one game leaves the rest going, and says nothing of a failure`() {
        val games = twoToSend() // Small, then Big
        val held = java.util.concurrent.CountDownLatch(1)
        val reached = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if (it.startsWith("PUT /api/roms/upload/")) { reached.countDown(); held.await(20, java.util.concurrent.TimeUnit.SECONDS) }; null }
        try {
            engine.library.upload(games)
            assertTrue(reached.await(20, java.util.concurrent.TimeUnit.SECONDS))
            assertEquals(setOf("Small", "Big"), going().keys)
            assertTrue(engine.library.cancel(games.first().key))
            assertEquals(setOf("Big"), going().keys)
        } finally { held.countDown() }
        until("the other is there") { engine.library.flow.value.active.isEmpty() && server.games.any { it.name == "Big" } }
        assertTrue(server.games.none { it.name == "Small" }, "the cancelled game went up all the same")
        assertTrue(engine.activity.entries().none { "Could not" in it.second }, engine.activity.entries().toString())
        // It can be asked for again.
        engine.library.goNow(games.first().key)
        until("asked for again, it goes") { server.games.any { it.name == "Small" } }
    }

    @Test
    fun `a game cancelled is in no queue, and is not put back by itself`() {
        Engine.wifiForTest = { true }; engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet(); engine.autoUpload = true
        server.trouble = { if ("/upload/" in it) throw java.io.IOException("no route"); null }
        rom("gba/Mine.gba"); save(saves, "mGBA/Mine.srm", 3)
        engine.library.addFolder(roms.path); engine.library.refreshNow(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        repeat(2) { engine.sync() }
        until("it waits to go up by itself") { going()["Mine"] == Going.WAITING }
        val key = engine.library.flow.value.games.single { it.title == "Mine" }.key
        assertTrue(engine.library.cancel(key))
        val tries = server.gamesSent
        server.trouble = { null }
        repeat(2) { engine.sync() }; Thread.sleep(500)
        assertTrue(going().isEmpty(), going().toString()); assertEquals(tries, server.gamesSent); assertTrue(server.games.none { it.name == "Mine" })
        // Put off and cancelled: gone from that queue as well.
        engine.library.uploadLater(engine.library.flow.value.games.filter { it.key == key })
        assertEquals(Going.LATER, going()["Mine"])
        engine.library.cancel(key)
        assertTrue(engine.library.later().isEmpty() && going().isEmpty())
    }

    @Test
    fun `a game that failed stays in the queue until it is tried again or cancelled`() {
        val (small, big) = twoToSend()
        server.trouble = { if (it == "POST /api/roms/upload/start") HttpResponse(400, "{\"detail\":\"no\"}".toByteArray()) else null }
        engine.library.upload(listOf(small, big))
        until("both failed") { engine.library.flow.value.failed.size == 2 }
        engine.library.clearFinished()
        assertEquals(mapOf("Small" to Going.FAILED, "Big" to Going.FAILED), going())
        server.trouble = { null }
        engine.library.cancel(big.key); engine.library.goNow(small.key)
        until("tried again, it is there") { server.games.any { it.name == "Small" } && engine.library.flow.value.active.isEmpty() }
        assertTrue(going().isEmpty(), going().toString()); assertTrue(server.games.none { it.name == "Big" })
    }

    // ---- R122 ----

    /** A game only the server has, of [size] bytes. */
    private fun farGame(size: Int): ByteArray {
        rom("gba/Mine.gba"); engine.library.addFolder(roms.path)
        server.games += FakeServer.Game(77, "gba", "Far", "Far.gba")
        return ByteArray(size) { (it * 3).toByte() }.also { server.gameData["Far"] = it; engine.library.refreshNow() }
    }

    @Test
    fun `a download that was cut off goes on from where it stopped, also after a restart`() {
        Engine.wifiForTest = { true }
        val whole = farGame(5_000); server.cutAfter = 2_000
        engine.library.download(engine.library.flow.value.games.filter { it.title == "Far" })
        until("it was cut off") { engine.library.flow.value.transfers.any { it.error == WAITING } }
        assertEquals(2_000L, File(roms, "gba/Far.gba.part").length())
        assertEquals(Going.WAITING, going()["Far"])
        assertFalse(File(roms, "gba/Far.gba").exists())
        // The app starts again, knowing nothing of it but what is on the device.
        engine = Engine.forTest(RuntimeEnvironment.getApplication()); engine.library.refreshNow()
        assertEquals(Going.WAITING, going()["Far"], "it is still in the queue")
        server.cutAfter = -1
        until("it goes on") { engine.sync(); Thread.sleep(200); File(roms, "gba/Far.gba").exists() }
        assertTrue(whole.contentEquals(File(roms, "gba/Far.gba").readBytes()))
        assertEquals(listOf(0L, 2_000L), server.askedFrom.toList(), "nothing was fetched twice")
        assertTrue(engine.library.comingDown().isEmpty()); assertFalse(File(roms, "gba/Far.gba.part").exists())
    }

    @Test
    fun `a game's page finds a game another device has just uploaded, and one removed outside the app`() {
        rom("gba/Mine.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        fun at(name: String) = engine.library.flow.value.games.singleOrNull { it.title == name }
        fun later() { val field = Library::class.java.getDeclaredField("lastRefresh").apply { isAccessible = true }; field.setLong(engine.library, 0) }
        server.games += FakeServer.Game(78, "gba", "New there", "New there.gba")
        assertNull(at("New there")); later(); engine.library.upToDate(); assertNotNull(at("New there"))
        assertTrue(at("Mine")!!.here); File(roms, "gba/Mine.gba").delete()
        later(); engine.library.upToDate(); assertNull(at("Mine"))
        // Just done: opening page after page does not ask each time.
        val asked = server.asked.size; engine.library.upToDate(); assertEquals(asked, server.asked.size)
    }

    @Test
    fun `a game that has arrived is here at once, while others still come`() {
        Engine.wifiForTest = { true }
        farGame(5_000); server.games += FakeServer.Game(79, "gba", "Second", "Second.gba"); server.gameData["Second"] = ByteArray(50) { 1 }
        engine.library.refreshNow()
        val held = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if ("/79/" in it) held.await(20, java.util.concurrent.TimeUnit.SECONDS); null }
        try {
            engine.library.download(engine.library.flow.value.games.filter { it.title == "Far" || it.title == "Second" }.sortedBy { it.title })
            until("the first is here") { engine.library.flow.value.games.single { it.title == "Far" }.here }
            assertFalse(engine.library.flow.value.games.single { it.title == "Second" }.here)
        } finally { held.countDown() }
        until("the second is too") { engine.library.flow.value.games.single { it.title == "Second" }.here }
    }

    @Test
    fun `a game is shown under the emulator it was last played in, by a save or a save state`() {
        val entry = Entry("ngc", "Game", null, null)
        val save = Entry("ngc", "Game", null, io.github.anakin06labs.pixelrelay.core.GameStatus("rom:1", "Game", "ngc", "Game.srm", GameState.IN_SYNC, ""))
        fun state(at: Long, source: String?) = io.github.anakin06labs.pixelrelay.core.StateStatus(1, "Game", "ngc", "0", "Game.s01", io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, "", 1, at, true).copy(source = source)
        fun last(saveAt: Long?, stateAt: Long?) = Game("ngc", "Game", null, listOfNotNull(saveAt?.let { save to it }), listOf(entry), stateAt = stateAt ?: 0, stateCount = if (stateAt == null) 0 else 1, state = stateAt?.let { state(it, "dolphin") }).lastIn(engine.library)
        assertEquals(Engine.RETROARCH, last(200, 100)); assertEquals("dolphin", last(100, 200)); assertEquals("dolphin", last(null, 5)); assertNull(last(null, null))
    }

    @Test
    fun `two bars mean that sync is off, and a question that was begun stays until it is answered`() {
        fun light(line: String, press: Engine.Light.Press? = null) = Engine.Light(Engine.Light.Kind.WAITING, "Game", line, press = press)
        assertTrue(light(Engine.Light.OFF).paused); assertTrue(light("Sync is paused", Engine.Light.Press.RESUME).paused)
        listOf(Engine.NOT_ON_SERVER, "Save state not synced", "No save seen yet", "Server cannot be reached").forEach { assertFalse(light(it, Engine.Light.Press.OPEN).paused, it) }
        val app = RuntimeEnvironment.getApplication(); val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        while (OpenDisko.rehearse(app) != "Newer save") looper.idle(); looper.idle()
        OpenDisko.press(); looper.idle(); OpenDisko.pressButton(); looper.idle()
        looper.idleFor(java.time.Duration.ofSeconds(10))
        assertTrue(OpenDisko.lines().any { it.text.toString() == "RESTART" }, "it is still asked")
        OpenDisko.press(); looper.idle(); assertTrue(OpenDisko.lines().isEmpty())
    }

    @Test
    fun `cancelling a download removes what came of it, and it does not come back`() {
        Engine.wifiForTest = { true }
        farGame(5_000); server.cutAfter = 2_000
        val far = engine.library.flow.value.games.single { it.title == "Far" }
        engine.library.download(listOf(far))
        until("it was cut off") { engine.library.flow.value.transfers.any { it.error == WAITING } }
        assertTrue(engine.library.cancel(far.key))
        assertFalse(File(roms, "gba/Far.gba.part").exists())
        server.cutAfter = -1; repeat(3) { engine.sync() }; Thread.sleep(300)
        assertFalse(File(roms, "gba/Far.gba").exists()); assertTrue(going().isEmpty())
    }

    @Test
    fun `a game of several files that was cut off keeps the files that came`() {
        Engine.wifiForTest = { true }
        rom("gba/Mine.gba"); engine.library.addFolder(roms.path)
        server.games += FakeServer.Game(9, "psx", "Long Way").apply {
            files += Triple(91L, "Long Way (Disc 1).chd", ByteArray(30) { 1 }); files += Triple(92L, "Long Way (Disc 2).chd", ByteArray(400) { 2 }); files += Triple(93L, "Manual.pdf", ByteArray(5) { 3 })
        }
        engine.library.refreshNow(); server.cutAfter = 100
        engine.library.download(listOf(game("Long Way")))
        until("it was cut off") { engine.library.flow.value.transfers.any { it.error == WAITING } }
        assertTrue(engine.library.flow.value.games.none { it.title == "Long Way" && it.here }, "not a game until it is whole")
        server.cutAfter = -1
        engine.library.goNow(game("Long Way").key)
        until("it is here") { game("Long Way").here }
        assertEquals(listOf(0L, 0L, 100L, 0L), server.askedFrom.toList())
        // The playlist it is given names its discs, and not what else is with them (R123).
        assertEquals(listOf("Long Way (Disc 1).chd", "Long Way (Disc 2).chd"), File(roms, "psx/Long Way/Long Way.m3u").readLines())
    }

    @Test
    fun `a game that could not be written here says so in plain words`() {
        rom("gba/Mine.gba"); engine.library.addFolder(roms.path); engine.library.refreshNow()
        val game = engine.library.flow.value.games.first { it.canFetch }
        // Something is in the way where the file would be written.
        val folder = File(roms, game.system); File(folder, game.rom!!.fileName + ".part/x").apply { parentFile.mkdirs(); writeText("x") }
        engine.library.download(listOf(game))
        until("it failed") { engine.library.flow.value.transfers.any { it.error != null } }
        assertEquals("The games folder could not be opened", engine.library.flow.value.transfers.single().why)
    }

    @Test
    fun `games put off are in the queue, and those held back by the switch are not`() {
        val (small, big) = twoToSend()
        File(RuntimeEnvironment.getApplication().filesDir, "upload-queue.txt").writeText(big.key)
        engine.library.uploadLater(listOf(small))
        engine.store.scopes = io.github.anakin06labs.pixelrelay.core.RommClient.LIBRARY_SCOPES.toSet(); engine.autoUpload = false
        assertEquals(mapOf("Small" to Going.LATER), going())
        engine.autoUpload = true
        assertEquals(mapOf("Big" to Going.WAITING, "Small" to Going.LATER), going())
    }

    // ---- R111: removing a game from this device ----

    private fun removed(vararg titles: String): List<Pair<String, String>> {
        var stayed: List<Pair<String, String>>? = null
        engine.library.removeHere(engine.library.flow.value.games.filter { it.title in titles }) { _, why -> stayed = why }
        until("it was dealt with") { stayed != null }
        return stayed!!
    }

    @Test
    fun `a game is removed only when the server holds the same file, and its save stays`() {
        val save = save(saves, "mGBA/Game.srm", 3)
        val same = rom("gba/Game.zip"); val other = File(roms, "gba/Other.zip").apply { writeBytes(ByteArray(11)) }; val mine = rom("gba/Mine.gba")
        engine.library.addFolder(roms.path); engine.library.refreshNow(); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
        val before = server.games.size
        val stayed = removed("Game", "Other", "Mine")
        assertFalse(same.exists(), "it is on the server and still here"); assertTrue(File(roms, "gba").isDirectory)
        assertTrue(other.exists(), "the server has another file, and this one was removed"); assertTrue(mine.exists(), "it is nowhere else, and was removed")
        assertEquals(setOf("Other", "Mine"), stayed.map { it.first }.toSet())
        assertTrue(save.exists()); assertEquals(before, server.games.size)
        engine.sync(); assertEquals(1, server.saves.size, "the save left the server with the game")
        until("it can be downloaded again") { engine.library.flow.value.games.single { it.title == "Game" }.canFetch }
    }

    @Test
    fun `a game of several files is removed whole, and a file another game needs is left`() {
        fun sheet(name: String, vararg files: String) = File(roms, "psx/Set/$name").apply { parentFile.mkdirs(); writeText(files.joinToString("\n") { "FILE \"$it\" BINARY\n  TRACK 01 MODE2/2352\n    INDEX 01 00:00:00" }) }
        val one = sheet("One.cue", "One.bin", "Shared.bin"); val two = sheet("Two.cue", "Two.bin", "Shared.bin")
        val parts = listOf("One.bin", "Two.bin", "Shared.bin").associateWith { rom("psx/Set/$it") }
        server.games += FakeServer.Game(40, "psx", "One").apply {
            files += Triple(41L, "One.cue", one.readBytes()); files += Triple(42L, "One.bin", parts.getValue("One.bin").readBytes()); files += Triple(43L, "Shared.bin", parts.getValue("Shared.bin").readBytes())
        }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        assertEquals(emptyList(), removed("One"))
        assertFalse(one.exists() || parts.getValue("One.bin").exists())
        assertTrue(two.exists() && parts.getValue("Two.bin").exists() && parts.getValue("Shared.bin").exists(), "a file of the other game was removed")
    }

    @Test
    fun `a game is never removed while the server cannot be asked`() {
        val file = rom("gba/Game.zip")
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        server.trouble = { throw java.io.IOException("no route") }
        assertEquals(1, removed("Game").size); assertTrue(file.exists())
        server.trouble = { null }
        assertEquals(0, removed("Game").size); assertFalse(file.exists())
    }

    // ---- R97, R109, R112 ----

    @Test
    fun `a search on Games finds what its tab lists, a game only the server has too`() {
        rom("gba/My own.gba"); engine.library.addFolder(roms.path); server.games += FakeServer.Game(41, "ngc", "Cube Racer"); engine.library.refreshNow()
        val all = engine.library.entries(engine.library.flow.value.games, emptyList())
        fun found(side: List<Entry>, words: String) = searched(side, words).map { it.title }
        assertEquals(listOf("Cube Racer"), found(all.filter { it.onlyServer }, "racer")); assertEquals(listOf("My own"), found(all.filter { it.onlyHere }, " OWN "))
        assertEquals(emptyList(), found(all.filter { it.onlyHere }, "racer"), "the tab that is open is what counts")
    }

    @Test
    fun `Games sorts by name, size and last played`() {
        fun entry(name: String, size: Int): Entry { File(roms, "gba/$name.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(size)) }; return Entry("gba", name, null, null) }
        for ((name, size) in listOf("b" to 30, "A" to 10, "c" to 20)) entry(name, size)
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        val all = engine.library.entries(engine.library.flow.value.games, emptyList()).filter { it.game?.here == true }
        fun by(order: Order, played: Map<String, Long> = emptyMap()) = inOrder(all, order, played).map { it.title }
        assertEquals(listOf("A", "b", "c"), by(Order.NAME)); assertEquals(listOf("b", "c", "A"), by(Order.SIZE))
        assertEquals(listOf("c", "A", "b"), by(Order.PLAYED, mapOf(all.single { it.title == "c" }.key to 5L)))
    }

    @Test
    fun `Activity is by day, and the same thing on end is one line`() {
        val zone = java.time.ZoneId.of("UTC"); val day = 86_400_000L
        fun line(at: Long, said: String) = io.github.anakin06labs.pixelrelay.core.ActivityLine.of(at, said)
        val days = byDay(listOf(line(3 * day + 9, "Game: uploaded"), line(3 * day + 8, "Game: uploaded"), line(3 * day + 7, "Other: uploaded"), line(3 * day + 6, "Game: uploaded"), line(3 * day - 1, "Game: uploaded")), zone)
        assertEquals(listOf("1970-01-04", "1970-01-03"), days.map { it.first.toString() })
        assertEquals(listOf("Game" to 2, "Other" to 1, "Game" to 1), days[0].second.map { it.line.game to it.times })
        assertEquals(3 * day + 9, days[0].second[0].line.at, "the time is not that of the latest")
    }

    @Test
    fun `a save written as its emulator closes is looked at again in seconds`() {
        // While an emulator may still be writing, the long wait stands.
        engine.closedAt = 0
        assertTrue(engine.lookAgainMillis() >= 60_000, "a save is read while its emulator may still be writing it")
        engine.closedAt = System.currentTimeMillis()
        assertTrue(engine.lookAgainMillis() <= 6_000, "a save written on closing waits ${engine.lookAgainMillis()} ms")
        // The service asks the engine for the wait, and has no other for a fresh save.
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("snapshot.settling && !snapshot.running) request(engine.lookAgainMillis())" in service)
    }

    @Test
    fun `a save written while its emulator stays open is looked at in seconds, and one written without end once a minute`() {
        engine.closedAt = 0; val start = 1_800_000_000_000L
        val waits = (0 until 180 step 10).map { engine.afterWriteMillis(start + it * 1_000L) }
        assertTrue(waits.first() <= 6_000, "the first write waits ${waits.first()} ms")
        // Three minutes of a write every ten seconds: a soon look at the start of each minute, and the long wait between.
        for (minute in 0..2) { val part = waits.subList(minute * 6, minute * 6 + 6); assertTrue(part.first() <= 6_000 && part.drop(2).all { it >= 60_000 }, "minute $minute: $part") }
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("request(engine.afterWriteMillis())" in service)
    }

    // ---- R113 ----

    /** The screen going off and on, with the looks the service would make. */
    private inner class Sleeping {
        private var due = false
        private val hand = android.os.Handler(android.os.Looper.getMainLooper())
        val asleep: Asleep = Asleep(app, engine, hand, { due }) { wait -> ask(wait) }
        fun ask(wait: Long) { if (!due) { due = true; hand.postDelayed({ due = false; asleep.look { engine.sync() } }, wait) } }
        val kept get() = org.robolectric.shadows.ShadowPowerManager.getLatestWakeLock()?.isHeld == true
        /** Lets time go by until the device is let go, and says how many seconds that was. */
        fun untilLetGo(): Int { var seconds = 0; while (kept && seconds < 300) { pass(1_000); Thread.sleep(30); seconds++ }; return seconds }
    }
    /** Changed in the game and written [ago] milliseconds back. */
    private fun wrote(file: File, ago: Long) { file.writeBytes(file.readBytes().also { it[0] = (it[0] + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - ago) }

    @Test
    fun `a device put to sleep right after a save is kept awake until it is sent, and no longer`() {
        val file = synced(onTop = true); inPlay()
        val sleeping = Sleeping(); val before = server.uploads
        wrote(file, 5_000)
        sleeping.asleep.off()
        assertTrue(sleeping.kept, "nothing keeps the device awake")
        val seconds = sleeping.untilLetGo()
        assertEquals(before + 1, server.uploads, "let go before the save was sent")
        assertTrue(seconds in 4..20, "kept awake $seconds s")
        // One look after another is asked for, as when devices answer each other: they are not waited for.
        sleeping.asleep.on(); wrote(file, 5_000); sleeping.asleep.off()
        var more = true
        object : Runnable { override fun run() { if (more) { sleeping.ask(500); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this, 1_000) } } }.run()
        val withMore = sleeping.untilLetGo(); more = false; pass(3_000)
        assertTrue(withMore in 0..20, "kept awake $withMore s by looks that have nothing to do with a save"); assertEquals(before + 2, server.uploads)
        // The server out of reach: let go all the same.
        sleeping.asleep.on(); server.down = true; wrote(file, 5_000)
        sleeping.asleep.off(); val away = sleeping.untilLetGo(); assertTrue(away < 30, "kept awake $away s without a server")
        server.down = false
        // Nothing open and nothing waiting: not kept awake at all.
        sleeping.asleep.on(); engine.sync(); until("the look is over") { !engine.busy }
        Foreground.frontForTest = { "a.launcher" }
        sleeping.asleep.off(); pass(100); assertFalse(sleeping.kept, "kept awake for nothing")
        // Waking lets go at once.
        Foreground.frontForTest = { retroArchApp }
        sleeping.asleep.off(); pass(100); assertTrue(sleeping.kept); sleeping.asleep.on(); assertFalse(sleeping.kept)
    }

    @Test
    fun `asleep, a second save soon after another is sent without the long wait`() {
        val file = synced(onTop = true); inPlay()
        val before = server.uploads
        wrote(file, 5_000); engine.sync(); assertEquals(before + 1, server.uploads)
        // The next within ten minutes waits while the game may go on writing.
        wrote(file, 5_000); engine.sync(); assertEquals(before + 1, server.uploads); assertTrue(engine.unsettled())
        val sleeping = Sleeping(); sleeping.asleep.off(); sleeping.untilLetGo()
        assertEquals(before + 2, server.uploads, "the second save was left for waking")
    }

    @Test
    fun `a save state made just before sleep goes before the device is let go`() {
        synced(onTop = true); inPlay()
        val folder = Files.createTempDirectory("states").toFile(); File(folder, "mGBA").mkdirs(); engine.giveStates(folder.path)
        until("the states are looked at") { !engine.busy }
        // Written as the screen goes off: too fresh to be read at the first look.
        val sleeping = Sleeping(); val state = File(folder, "mGBA/Game.state").apply { writeBytes(ByteArray(900) { 5 }) }
        assertTrue(state.setLastModified(System.currentTimeMillis() - 500))
        engine.sync(); until("the first look") { !engine.busy }
        assertTrue(server.states.isEmpty() && engine.unsettled(), "a state still being written was sent, or is not looked at again")
        sleeping.asleep.off(); state.setLastModified(System.currentTimeMillis() - 5_000); sleeping.untilLetGo()
        assertTrue(server.states.isNotEmpty(), "let go before the state was sent")
    }

    @Test
    fun `the service hears the screen go off, and what is written after it`() {
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("addAction(Intent.ACTION_SCREEN_OFF)" in service && "Intent.ACTION_SCREEN_OFF) { slept = true; return sleep.off() }" in service && "sleep.wrote(); request(" in service)
        assertTrue("android.permission.WAKE_LOCK" in File("src/main/AndroidManifest.xml").readText())
    }

    @Test
    fun `the devices are those that sent a save, each with its last`() {
        fun sent(id: Long, device: String?, at: Long) { server.saves += FakeServer.Save(id, 5, "pixelrelay@mGBA", "Game.srm", ByteArray(4), at, device) }
        sent(901, "nova", 100); sent(902, "odin", 900); sent(903, "nova", 500); sent(904, null, 3_000)
        // A server that names no other device: they are listed all the same, without a name.
        server.trouble = { if (it.startsWith("GET /api/snapshots")) HttpResponse(200, "[]".toByteArray()) else null }
        assertEquals(listOf(null, null), engine.devicesSending().map { it.name })
        server.trouble = { null }
        engine.devicesSending()
        // A name seen once is remembered.
        server.trouble = { if (it.startsWith("GET /api/snapshots")) HttpResponse(200, "[]".toByteArray()) else null }
        val devices = engine.devicesSending()
        assertEquals(listOf("odin", "nova"), devices.map { it.id }); assertEquals(listOf("The odin", "The nova"), devices.map { it.name }); val start = java.time.Instant.parse("2026-01-01T00:00:00Z").toEpochMilli()
        assertEquals(listOf(900_000L, 500_000L), devices.map { it.lastSave - start })
        // Newer servers say with a save who has had it, by name. One connected twice under one name is one line, with its latest save.
        sent(905, "odin-before", 200); sent(906, "other", 50); server.names["odin-before"] = "The odin"; server.names["other"] = "Other"
        assertEquals(listOf("The odin" to 900_000L, "The nova" to 500_000L, "Other" to 50_000L), engine.devicesSending().map { it.name to it.lastSave - start })
    }

    // ---- R105 ----

    @Test
    fun `setup asks nothing about emulators, and ends with what the app found`() {
        // Its steps, as the app has them: nothing about an emulator, no folder to pick, and the last says what was found.
        val setup = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Setup.kt").readText()
        val steps = setup.substringAfter("when (index) {").substringBefore("\n        }")
        assertTrue("FoundPage" in steps && "SavesPage" !in steps && "EmulatorLinkPage" !in steps, steps)
        assertFalse("setChosen" in setup.substringAfter("val finish = {").substringBefore("\n    }"))
        // What its last step does: looks, and an emulator not found waits, undecided, for its first save.
        save(games, "nds/Fourth.sav", 9)
        Engine.installedForTest = { listOf(app("melonds", "melonDS"), app("ppsspp", "PPSSPP")) }
        engine.library.addFolder(games.path); engine.library.refreshNow()
        engine.sync("setup")
        assertTrue(engine.chosen("melonds"))
        assertNull(engine.store.chosen("ppsspp")); assertEquals("Save once to start", engine.tiles().single { it.id == "ppsspp" }.words)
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

    // ---- R15 ----

    @Test
    fun `changing to an empty folder does not stop sync, and the save comes down into it`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        until("the first sync") { server.uploads == 1 }
        val empty = Files.createTempDirectory("empty").toFile()
        engine.give(Engine.RETROARCH, empty.path, "RetroArch")
        engine.sync()
        assertEquals(GameState.RECEIVED, engine.snapshot.value.statuses.single().state)
        assertTrue(File(empty, "mGBA/Game.srm").isFile)
        assertNull(engine.snapshot.value.problem)
    }

    @Test
    fun `what was said of the saves in the old folder goes with it`() {
        save(saves, "mGBA/Game.srm", 3); save(saves, "mGBA/Not on the server.srm", 4)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        assertEquals(2, engine.snapshot.value.statuses.size)
        engine.give(Engine.RETROARCH, Files.createTempDirectory("empty").toFile().path, "RetroArch")
        engine.sync()
        // Nothing said of the old folder's saves stands: the save that was only there is not listed, and the one the server has came down.
        assertEquals(listOf("Game" to GameState.RECEIVED), engine.snapshot.value.statuses.map { it.title to it.state })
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
        engine.sync()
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
        engine.sync()
        assertEquals(1, server.uploads, "the save RetroArch really uses is sent")
        assertEquals(MovedWhy.CHOSEN, engine.movedFolders().single().why)
    }

    @Test
    fun `a different save in the folder RetroArch moved to is asked about, not overwritten`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(saves)
        engine.sync()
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
        engine.sync()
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
        engine.sync()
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
        engine.sync()
        assertNull(engine.retroArchHeld)
        assertEquals(1, server.uploads)
        retroArchSays(null)
        engine.sync()
        assertNull(engine.retroArchHeld)
        assertEquals(saves.path, engine.given(Engine.RETROARCH))
        assertFalse(engine.followed(states = false), "the user can still change it")
    }

    @Test
    fun `a game's page stays with its game when it is fetched or removed, whatever the file is called`() {
        val rom = io.github.anakin06labs.pixelrelay.core.RemoteRom(9, "psx", "Two Discs (USA)", fileName = "Two Discs (USA)")
        val file = io.github.anakin06labs.pixelrelay.core.LocalGame("psx", "Two Discs (USA).m3u", "/roms/psx/Two Discs (USA)/Two Discs (USA).m3u", 5)
        fun entry(here: Boolean, there: Boolean = true) = Entry("psx", "Two Discs (USA)", io.github.anakin06labs.pixelrelay.core.LibraryGame("psx", "Two Discs (USA)", file.takeIf { here }, rom.takeIf { there }), null)
        val other = Entry("psx", "Other", io.github.anakin06labs.pixelrelay.core.LibraryGame("psx", "Other", null, rom.copy(id = 10, fileName = "Other.chd")), null)
        val gone = entry(false); val got = entry(true); val only = entry(true, false)
        kotlin.test.assertNotEquals(gone.key, got.key)
        kotlin.test.assertSame(got, listOf(other, got).sameAs(gone.key, gone)); kotlin.test.assertSame(gone, listOf(other, gone).sameAs(got.key, got))
        kotlin.test.assertSame(got, listOf(other, got).sameAs("psx/else.m3u", only), "sent, it is still the same game")
        assertNull(listOf(other).sameAs(gone.key, gone)); assertNull(listOf(other, got).sameAs(gone.key, null))
    }

    @Test
    fun `a game whose save cannot be told from its copies is not marked synced for its save states`() {
        fun mark(state: GameState?): Engine.Mark? {
            val rom = io.github.anakin06labs.pixelrelay.core.RemoteRom(6, "gba", "Other"); val local = io.github.anakin06labs.pixelrelay.core.LibraryGame("gba", "Other", null, rom)
            val entry = Entry("gba", "Other", local, state?.let { io.github.anakin06labs.pixelrelay.core.GameStatus("rom:6", "Other", "gba", "mGBA/Other.srm", it, "") })
            val shown = io.github.anakin06labs.pixelrelay.core.StateStatus(6, "Other", "gba", "0", "mGBA/Other.state", io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, "", 1, 1, true)
            return engine.markOf(Game("gba", "Other", local, if (state == null) emptyList() else listOf(entry to 1L), listOf(entry), 1, 1, setOf(Engine.RETROARCH), shown))
        }
        assertNull(mark(GameState.OTHER_COPY)); assertNull(mark(GameState.WRITING))
        assertEquals(Engine.Mark.SYNCED, mark(null)); assertEquals(Engine.Mark.SYNCED, mark(GameState.EMPTY))
    }

    @Test
    fun `RetroArch's saves kept beside the games are synced there, in every games folder`() {
        val card = folder("card"); val other = folder("other")
        fun put(root: File, path: String) = File(root, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { path.length.toByte() }) }
        put(card, "gba/Here.gba"); put(card, "snes/Coming.sfc"); put(other, "gba/Second.gba")
        for ((id, game) in listOf(21L to ("gba" to "Here"), 22L to ("snes" to "Coming"), 23L to ("gba" to "Second"))) server.games += FakeServer.Game(id, game.first, game.second)
        save(card, "gba/Here.srm", 3); save(other, "gba/Second.srm", 4)
        // Another emulator's save beside the same game, and a front end's folder: neither is RetroArch's.
        save(card, "gba/Here.sav", 9); save(card, "saves/gba/Here.srm", 9)
        server.hold(22, "retroarch-saves-none", "x", ByteArray(1))
        engine.library.addFolder(card.path); engine.library.addFolder(other.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        settings.writeText("savefile_directory = \"${saves.path}\"\nsavefiles_in_content_dir = \"true\"\nsort_savefiles_enable = \"false\""); RetroArchRecord.settingsForTest = settings
        engine.sync()
        assertNull(engine.retroArchHeld)
        assertEquals(mapOf("Here" to GameState.SENT, "Second" to GameState.SENT), statesOf())
        assertTrue(File(card, "gba/Here.srm").readBytes().contentEquals(server.saves.first { it.romId == 21L }.data))
        // A save from another device goes beside its game.
        val slot = server.saves.first { it.romId == 21L }.slot; val coming = ByteArray(300) { 8 }
        server.hold(22, slot, "Coming.srm", coming); server.hold(23, slot, "Second.srm", ByteArray(300) { 7 })
        engine.sync()
        assertTrue(coming.contentEquals(File(card, "snes/Coming.srm").readBytes()))
        assertEquals(7, File(other, "gba/Second.srm").readBytes().first().toInt())
        assertEquals(9.toByte().toInt() % 250 + 1, File(card, "gba/Here.sav").readBytes()[1].toInt(), "the other emulator's save is as it was")
        // A card that is out is not a device without saves.
        val sent = server.uploads; val away = File(other.parentFile, other.name + "-out"); assertTrue(other.renameTo(away))
        engine.sync(); assertEquals(sent, server.uploads); assertTrue(engine.snapshot.value.statuses.none { it.state == GameState.GONE })
        assertTrue(away.renameTo(other)); engine.sync()
        assertTrue(engine.snapshot.value.statuses.none { it.state == GameState.GONE })
    }

    @Test
    fun `kept with the games and sorted by core, a save is in the core's folder there, and another emulator's folder there stays its own`() {
        val card = folder("card")
        for ((id, game) in listOf(21L to ("gba" to "Here"), 22L to ("gba" to "Coming"), 24L to ("psp" to "Disc"))) { server.games += FakeServer.Game(id, game.first, game.second); File(card, "${game.first}/${game.second}.${if (id == 24L) "iso" else "gba"}").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { id.toByte() }) } }
        save(card, "gba/mGBA/Here.srm", 3)
        // PPSSPP itself keeps its saves right beside the games.
        save(card, "psp/PSP/SAVEDATA/ULUS10000DATA/A.BIN", 4); File(card, "psp/PSP/SYSTEM").mkdirs()
        engine.library.addFolder(card.path); engine.library.refreshNow()
        engine.give("ppsspp", File(card, "psp/PSP/SAVEDATA").path, "PPSSPP"); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        for (byCore in listOf("true", "false")) {
            settings.writeText("savefiles_in_content_dir = \"true\"\nsort_savefiles_enable = \"$byCore\""); RetroArchRecord.settingsForTest = settings
            engine.sync()
            assertNull(SaveSources.of("ppsspp-core")!!.tree(engine), "PPSSPP's own folder was taken for RetroArch's, by core $byCore")
        }
        settings.writeText("savefiles_in_content_dir = \"true\"\nsort_savefiles_enable = \"true\""); RetroArchRecord.settingsForTest = settings; engine.sync()
        val here = server.saves.first { it.romId == 21L }; assertEquals("pixelrelay@mGBA", here.slot)
        server.hold(22, here.slot, "Coming.srm", ByteArray(300) { 8 }); engine.sync()
        assertTrue(ByteArray(300) { 8 }.contentEquals(File(card, "gba/mGBA/Coming.srm").readBytes())); assertFalse(File(card, "gba/Coming.srm").exists())
        // The core's own folder, once there is one.
        save(card, "psp/PPSSPP/PSP/SAVEDATA/ULUS10001DATA/A.BIN", 5)
        assertEquals(File(card, "psp/PPSSPP/PSP/SAVEDATA").path, SaveSources.of("ppsspp-core")!!.tree(engine)!!.path)
    }

    @Test
    fun `the save states folder is followed too, and an empty one is not taken for deleted states`() {
        val states = folder("states"); save(states, "mGBA/Game.state1", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.giveStates(states.path)
        retroArchSays(saves, states)
        engine.sync()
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
        engine.sync()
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
        engine.sync()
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
        engine.sync()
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
        engine.sync()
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
        engine.sync()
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
        engine.sync()
        until("the first sync") { statesOf()["Game"] != null }
        engine.remove(Engine.RETROARCH, "RetroArch")
        until("its saves leave the list") { engine.snapshot.value.statuses.isEmpty() }
        assertFalse(engine.chosen(Engine.RETROARCH))
        assertTrue(before.contentEquals(file.readBytes()))
        assertEquals(saves.path, engine.given(Engine.RETROARCH), "the folder is remembered, so adding it again is one press")
    }

    @Test
    fun `an emulator turned off and on again goes on in the folder it had`() {
        Diag.init(RuntimeEnvironment.getApplication(), engine.store)
        val techLog = File(Diag.crashFile.parentFile, "tech.log").apply { parentFile.mkdirs(); delete() }
        // Its folder was given by hand, and there is another with saves: looking for it anew would not know which.
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
        until("the first sync") { server.uploads == 1 }
        // Another emulator stays on, so the looks go on without this one.
        engine.give("ppsspp", Files.createTempDirectory("psp").toFile().path, "PPSSPP")
        engine.remove(Engine.RETROARCH, "RetroArch")
        until("its saves leave the list") { engine.snapshot.value.statuses.isEmpty() }
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        assertEquals(1, server.uploads, "a save moved while the emulator was off")
        val trouble = techLog.takeIf { it.isFile }?.readLines().orEmpty().filter { "ERROR" in it }
        assertEquals(emptyList(), trouble, "a look went wrong inside while the emulator was off")
        engine.turnOn(Engine.RETROARCH, "RetroArch")
        until("the change goes up") { server.uploads == 2 }
        assertEquals(saves.path, engine.given(Engine.RETROARCH)); assertTrue(engine.chosen(Engine.RETROARCH))
    }

    @Test
    fun `an emulator that was paused by an earlier version is off, and stays so`() {
        val app = RuntimeEnvironment.getApplication()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        app.getSharedPreferences("pixelrelay", 0).edit().putBoolean("paused:retroarch", true).putBoolean("paused:ppsspp", false).commit()
        val later = Engine.forTest(app)
        assertTrue(later.skipped(Engine.RETROARCH)); assertFalse(later.chosen(Engine.RETROARCH)); assertFalse(later.skipped("ppsspp"))
        // Turned on by hand, the old pause is not found again.
        later.turnOn(Engine.RETROARCH, "RetroArch")
        assertFalse(Engine.forTest(app).skipped(Engine.RETROARCH))
    }

    // ---- R21, R22 ----

    @Test
    fun `a folder that appears later is picked up by itself and its saves are sent`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        until("the first sync") { server.uploads == 1 }
        save(saves, "VBA-M/Other.srm", 4)
        engine.sync()
        assertEquals(listOf("pixelrelay@mGBA", "pixelrelay@VBA-M"), server.saves.map { it.slot })
    }

    @Test
    fun `a save from another device comes down into the folder it went up from, made if it is not there`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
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
        engine.sync()
        assertTrue(theirs.contentEquals(File(saves, "gpSP/Other.srm").readBytes()))
        assertFalse(File(saves, "VBA-M/Other.srm").exists())
    }

    @Test
    fun `a game keeps its slot on the server when this device plays it with another core`() {
        server.hold(5, "pixelrelay@gpSP", "Game.srm", ByteArray(400) { (it * 3 % 250 + 1).toByte() })
        val file = save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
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
        engine.sync()
        assertTrue(ByteArray(400) { 6 }.contentEquals(File(saves, "gpSP/Game.srm").readBytes()))
        assertEquals(1, engine.snapshot.value.statuses.size)
    }

    // ---- R43 ----

    @Test
    fun `a save sent by another device is noticed without being told`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        assertFalse(engine.serverMoved(), "nothing is looked for before the first sync has started")
        engine.sync()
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
        engine.sync()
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
    fun `a states folder given by the user is the one used, and saves never wait for it`() {
        val folder = n3dsStates()
        // No states folder yet: saves have synced all the same, and no state has gone anywhere.
        assertTrue(server.saves.any { it.romId == 8L })
        engine.syncStatesSoon(); Thread.sleep(400)
        assertTrue(server.states.isEmpty())
        engine.giveStatesOf("azahar", folder.path)
        until("the state goes up") { engine.syncStatesSoon(); server.states.keys == setOf("9/$smash") }
        until("the app says so too") { engine.states.value.any { it.romId == 9L && it.slot == "1" } }
        // Another device saved over that slot later: it arrives, under the name Azahar reads.
        server.holdState(9, smash, ByteArray(700) { 9 }, "azahar")
        engine.syncStatesSoon()
        until("the newer state arrives") { File(folder, smash).length() == 700L }
        // RetroArch's own states are not mixed up with it.
        assertTrue(engine.states.value.none { it.romId == 5L })
    }

    @Test
    fun `a state goes only to the emulator it is filed under, whatever its name looks like`() {
        val folder = n3dsStates(); File(folder, smash).delete()
        // One name that Azahar could read, filed under another emulator; one filed under Azahar.
        val other = smash.replace(".01.", ".02.")
        server.holdState(9, other, ByteArray(700) { 9 }, "retroarch"); server.holdState(9, smash, ByteArray(600) { 8 }, "azahar")
        engine.giveStatesOf("azahar", folder.path)
        until("its own arrives") { engine.syncStatesSoon(); File(folder, smash).length() == 600L }
        assertFalse(File(folder, other).exists(), "a state of another emulator was put in Azahar's folder")
    }

    @Test
    fun `a save state that moved is a line of its game, and a save that arrived is said once`() {
        val folder = n3dsStates()
        engine.giveStatesOf("azahar", folder.path)
        until("the state goes up") { engine.syncStatesSoon(); server.states.keys == setOf("9/$smash") }
        server.holdState(9, smash, ByteArray(700) { 9 }, "azahar"); engine.syncStatesSoon()
        until("the newer state arrives") { File(folder, smash).length() == 700L }
        fun lines() = engine.activity.entries().map { io.github.anakin06labs.pixelrelay.core.ActivityLine.of(it.first, it.second) }
        until("both are said") { lines().map { it.game to it.word }.containsAll(listOf("Smash" to "State uploaded", "Smash" to "State downloaded")) }
        assertTrue(engine.activity.entries().none { it.second.startsWith("Save states:") || it.second.endsWith("put in place.") })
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

    /** A plain disc image that says to start one program, as a PS2 game's does. */
    private fun ps2Disc(program: String): ByteArray {
        val image = ByteArray(2048 * 20); val order = java.nio.ByteBuffer.wrap(image).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        "CD001".toByteArray().copyInto(image, 16 * 2048 + 1)
        order.putInt(16 * 2048 + 156 + 2, 18); order.putInt(16 * 2048 + 156 + 10, 2048)
        val name = "SYSTEM.CNF;1".toByteArray(); val at = 18 * 2048; val text = "BOOT2 = cdrom0:\\$program;1\r\nVER = 1.00\r\n".toByteArray()
        image[at] = (33 + name.size + 1).toByte(); order.putInt(at + 2, 19); order.putInt(at + 10, text.size); image[at + 32] = name.size.toByte(); name.copyInto(image, at + 33)
        text.copyInto(image, 19 * 2048)
        return image
    }

    private fun old(file: File, fill: Int, size: Int = 900) = file.apply { parentFile.mkdirs(); writeBytes(ByteArray(size) { fill.toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }

    @Test
    fun `every emulator's states are found from where its saves are, and sync without being asked about`() {
        three()
        val top = Files.createTempDirectory("emulators").toFile()
        val disc = "ULUS10025"
        // Each emulator's own layout: the saves folder, one state where that emulator puts it, and the game it is of.
        class Case(val id: String, val system: String, val game: String, val saves: String, val state: String, val sent: String, val rom: ByteArray)
        val n64 = ByteArray(8192).also { byteArrayOf(0x80.toByte(), 0x37, 0x12, 0x40).copyInto(it) }
        val print = java.security.MessageDigest.getInstance("SHA-256").digest(n64).joinToString("") { "%02X".format(it) }
        val gba = ByteArray(5000) { (it % 7).toByte() }
        val sum = "%08x".format(java.util.zip.CRC32().apply { update(gba) }.value)
        val cases = listOf(
            Case("dolphin", "ngc", "Cube.iso", "dolphin/files", "dolphin/files/StateSaves/GAFE01.s03", "GAFE01.s03", "GAFE01".toByteArray() + ByteArray(200)),
            Case("gopher64", "n64", "Sixty.z64", "g64/data/saves", "g64/data/states/SIXTY-$print.state1", "SIXTY-$print.state1", n64),
            Case("melonds", "nds", "Dual.nds", "nds", "nds/Dual.ml1", "Dual.ml1", ByteArray(100)),
            Case("pokedaisy", "gba", "Leaf.gba", "poke/saves", "poke/states/$sum/ss2", "$sum.ss2", gba),
        )
        cases.forEachIndexed { index, case ->
            server.games += FakeServer.Game(40L + index, case.system, case.game.substringBeforeLast('.'))
            File(roms, case.system + "/" + case.game).apply { parentFile.mkdirs(); writeBytes(case.rom) }
            File(top, case.saves).mkdirs(); old(File(top, case.state), index + 1)
        }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        for (case in cases) {
            engine.give(case.id, File(top, case.saves).invariantSeparatorsPath, case.id)
            val folder = File(top, case.state).parentFile.let { if (case.id == "pokedaisy") it.parentFile else it }
            assertEquals(folder, File(engine.statesFolderOf(case.id)!!), case.id)
        }
        until("every state goes up") { engine.syncStatesSoon(); Thread.sleep(50); server.states.keys.containsAll(cases.mapIndexed { index, case -> "${40 + index}/${case.sent}" }) }
        assertEquals(cases.size, server.states.size, server.states.keys.toString())
        // Every emulator the app looks after has its states looked after; Peanuts Native is the one that has none.
        assertEquals(listOf("peanuts"), Emulators.known.map { it.id }.filter { Emulators.synced(it) && !hasStates(it) })
        assertEquals("ULUS10025" to "0", StateLines.of("ppsspp")!!.kind.parse("${disc}_1.00_0.ppst"))
        assertEquals("/a/PSP/PPSSPP_STATE", StateLines.of("ppsspp")!!.kind.beside("/a/PSP/SAVEDATA")); assertEquals("/b/sstates", StateLines.of("armsx2")!!.kind.beside("/b/memcards"))
    }

    @Test
    fun `states of two emulators for one game are told apart on its page`() {
        fun state(source: String?, path: String) = io.github.anakin06labs.pixelrelay.core.StateStatus(5, "Game", "gba", "0", path, io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, "", 10, 1, true, source)
        // Two rows with one key would close the app.
        val both = listOf(state(null, "mGBA/Game.state"), state("pokedaisy", "mGBA/Game.state"), state(null, "VBA/Game.state"))
        val rows = historyOf(engine, emptyList(), both, null)
        assertEquals(3, rows.map { it.id }.toSet().size)
        assertEquals(setOf("mGBA", "VBA", "PokeDaisy"), rows.map { it.by }.toSet())
        assertEquals(listOf(Engine.RETROARCH, "pokedaisy"), listOf(state(null, "mGBA/Game.state"), state("pokedaisy", "4b3d4957/ss0")).map(::stateOwner))
    }

    @Test
    fun `a state in a folder of its own for each game goes back to that folder`() {
        three()
        server.games += FakeServer.Game(44, "gba", "Leaf")
        File(roms, "gba/Leaf.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(5000) { 3 }) }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        val top = Files.createTempDirectory("poke").toFile(); File(top, "saves").mkdirs(); File(top, "states").mkdirs()
        server.holdState(44, "4b3d4957.ss1", ByteArray(700) { 9 }, "pokedaisy", "4b3d4957")
        engine.give("pokedaisy", File(top, "saves").invariantSeparatorsPath, "PokeDaisy")
        until("the state arrives") { engine.syncStatesSoon(); File(top, "states/4b3d4957/ss1").length() == 700L }
        // Nothing of another emulator's is taken for it, nor it for theirs.
        assertEquals(listOf("ss1"), top.walkTopDown().filter { it.isFile }.map { it.name }.toList())
    }

    @Test
    fun `a save on a memory card whose game the server lacks is said to be not on the server, on the emulator's page and by Disko`() {
        three(); engine.autoUpload = false
        File(roms, "ps2/Racer.iso").apply { parentFile.mkdirs(); writeBytes(ps2Disc("SLUS_212.42")) }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        val ps2 = app("armsx2", "ARMSX2"); Engine.installedForTest = { listOf(ps2) }
        val card = File(Files.createTempDirectory("ps2").toFile(), "memcards/mcd001.ps2").apply { parentFile.mkdirs() }
        card.writeBytes(io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-21242-X" to mapOf("data" to ByteArray(3000) { 5 }), "BASLUS-99999-Y" to mapOf("data" to ByteArray(300) { 6 }))))
        card.setLastModified(System.currentTimeMillis() - 600_000)
        engine.give("armsx2", card.parentFile.invariantSeparatorsPath, "ARMSX2")
        until("the save is seen") { engine.sync(); engine.savesOf("armsx2").isNotEmpty() }
        assertEquals(listOf("Racer" to Engine.Mark.OFF), engine.savesOf("armsx2").map { it.title to engine.markOf(it, engine.sendableKeys()) })
        assertEquals(Engine.Mark.OFF, engine.tiles().single { it.id == "armsx2" }.mark)
        assertEquals("1 game not on server", engine.light(ps2)!!.line)
        engine.atOpen(ps2); engine.play.saved(engine.library.flow.value.games.single { it.title == "Racer" }.key, System.currentTimeMillis())
        assertEquals("Racer" to Engine.NOT_ON_SERVER, engine.light(ps2)!!.let { it.title to it.line })
        assertEquals(3, server.saves.size, "nothing of it was sent")
    }

    @Test
    fun `a game of a file type its emulator's saves cannot be told by is never called safe`() {
        three(); server.games += FakeServer.Game(9, "ps2", "Racer")
        for ((system, name) in listOf("ps2" to "Racer.iso", "ps2" to "Packed.chd", "psp" to "Packed.cso", "gba" to "Plain.gba")) rom("$system/$name")
        File(roms, "ps2/Racer.iso").writeBytes(ps2Disc("SLUS_212.42"))
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        fun over(id: String, game: String): Engine.Light {
            val emulator = app(id, id); Engine.installedForTest = { listOf(emulator) }
            val folder = Files.createTempDirectory(id).toFile()
            // A save of some other game, so that where the emulator saves is known.
            old(File(folder, mapOf("armsx2" to "mcd001.ps2", "ppsspp" to "ULUS10000DATA/A.BIN", "pokedaisy" to "Else.sav").getValue(id)), 3)
            engine.give(id, folder.invariantSeparatorsPath, id); until("$id is looked after") { engine.sync(); !engine.waiting(id) }; engine.atOpen(emulator)
            engine.play.saved(engine.library.flow.value.games.single { it.key == game }.key, System.currentTimeMillis())
            return engine.light(emulator)!!
        }
        for ((id, game) in listOf("armsx2" to "ps2/Packed.chd", "ppsspp" to "psp/Packed.cso"))
            assertEquals(Engine.Light.Kind.WAITING to "File type not supported", over(id, game).let { it.kind to it.line }, id)
        // One that can be read is told by its code, compressed or not.
        File(roms, "ps2/Small.chd").writeBytes(File("../core/src/test/resources/discs/dvd.chd").readBytes()); File(roms, "psp/Small.cso").writeBytes(File("../core/src/test/resources/discs/psp.cso").readBytes()); engine.library.refreshNow()
        assertEquals(listOf("No saves", "No saves"), listOf(over("armsx2", "ps2/Small.chd").line, over("ppsspp", "psp/Small.cso").line))
        // A game that says its code, and an emulator whose saves go by the file's name, are not held to it.
        assertEquals("No saves", over("armsx2", "ps2/Racer.iso").line)
        assertEquals("No saves", over("pokedaisy", "gba/Plain.gba").line)
    }

    @Test
    fun `a games folder added while the app is looking for one is never lost`() {
        until("the start is over") { !engine.library.flow.value.loading }
        val folder = File(roms.path).apply { mkdirs() }
        // The look ends at a moment nobody can choose, so many are tried, each a little further from its end.
        val ended = java.util.concurrent.atomic.AtomicInteger(-1)
        var now = 0
        engine.library.lookForTest = { ended.set(now); emptyList() }
        val lost = (0 until 3000).count { round ->
            now = round; engine.store.romsFolder = null; engine.store.romsAsked = false
            val adding = Thread { while (ended.get() != round) Thread.onSpinWait(); repeat(round % 200) { Thread.onSpinWait() }; engine.library.addFolder(folder.path) }
            adding.start(); engine.library.refresh(); adding.join(); engine.library.refreshNow()
            engine.library.linkedRoots != listOf(folder)
        }
        assertEquals(0, lost, "times the folder was lost")
    }

    @Test
    fun `a compressed disc's save is synced, also when an earlier version could not read it`() {
        three(); server.games += FakeServer.Game(9, "psp", "Packed")
        val game = File(roms, "psp/Packed.chd").apply { parentFile.mkdirs(); writeBytes(File("../core/src/test/resources/discs/psp.chd").readBytes()) }
        // What a version that could not read it wrote down: that it says nothing.
        File(RuntimeEnvironment.getApplication().filesDir, "codes-ppsspp.txt").writeText("${game.path}\t${game.length()}\t")
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        val emulator = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(emulator) }
        val folder = Files.createTempDirectory("ppsspp").toFile()
        old(File(folder, "ULUS10025DATA/A.BIN"), 3)
        engine.give("ppsspp", folder.invariantSeparatorsPath, "PPSSPP")
        until("the save is on the server") { engine.sync(); server.saves.any { it.romId == 9L } }
    }

    @Test
    fun `PS2 states go by the disc's code, and those of a game the server lacks are said to be not on the server`() {
        three()
        File(roms, "ps2/Racer.iso").apply { parentFile.mkdirs(); writeBytes(ps2Disc("SLUS_212.42")) }
        engine.library.addFolder(roms.path); engine.library.refreshNow()
        val top = Files.createTempDirectory("ps2").toFile(); File(top, "memcards").mkdirs()
        old(File(top, "sstates/SLUS-21242 (D224D348).00.p2s"), 4); old(File(top, "sstates/SLUS-21242 (D224D348).00.p2s.backup"), 5)
        engine.give("armsx2", File(top, "memcards").invariantSeparatorsPath, "ARMSX2")
        until("the state is known by its game's name") { engine.syncStatesSoon(); engine.states.value.any { it.title == "Racer" && it.source == "armsx2" } }
        assertEquals(1, engine.states.value.count { it.source == "armsx2" })
        assertTrue(server.states.isEmpty())
        assertEquals(listOf("Racer"), engine.statesWithoutServer("armsx2").map { it.title })
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
        val card = engine.pageGames(entries, "armsx2").single()
        assertEquals("Racer" to Engine.Mark.OFF, card.title to engine.markOf(card))
    }

    // ---- R35 ----

    @Test
    fun `a saves folder that has gone is said, loses nothing, and a pass still finishes`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        until("the first sync") { server.uploads == 1 }
        saves.deleteRecursively()
        engine.sync()
        assertNotNull(engine.snapshot.value.problem)
        assertFalse(engine.snapshot.value.running)
        assertEquals(1, server.saves.size, "nothing on the server was touched")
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
        OpenDisko.reset(); Feedback.appOnScreen = false
        val file = save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        until("the first sync") { server.uploads == 1 && engine.snapshot.value.statuses.any { it.state in SYNCED } }
        play(file); engine.sync(); until("the save made in play") { server.uploads == 2 && !engine.snapshot.value.running }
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

    /** RetroArch is open with the game being played, and Disko over it. */
    private fun inPlay(): InstalledEmulator {
        roms("Game")
        val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        Foreground.frontForTest = { retroArchApp }
        OpenDisko.opened(this.app, engine, app); pass(100); started("Game"); again()
        return app
    }
    private fun again() { OpenDisko.refresh(app, engine); Thread.sleep(400); pass(300) }
    private fun shows() = OpenDisko.shows?.let { it.kind to it.line }

    @Test
    fun `Disko is there while the server is still being asked, and does not call the save synced before it has answered`() {
        synced(onTop = true); roms("Game")
        val emulator = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        Foreground.frontForTest = { retroArchApp }
        val go = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if (go.count > 0) go.await(20, java.util.concurrent.TimeUnit.SECONDS); null }
        val opening = kotlin.concurrent.thread { OpenDisko.opened(app, engine, emulator) }
        Thread.sleep(300); pass(2_000)
        assertEquals(Engine.Light.Kind.WAITING to "Checking the server", shows()); assertEquals(1, overScreen())
        go.countDown(); opening.join(20_000); pass(100)
        assertEquals(Engine.Light.Kind.SAFE, shows()?.first, shows().toString())
        // Left before the answer: nothing comes over the next screen.
        OpenDisko.left(app); pass(3_000); assertEquals(0, overScreen())
    }

    @Test
    fun `Disko is there while an emulator is open and gone when it is left, and changes without a word`() {
        val file = synced(onTop = true); inPlay()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows()); assertEquals(1, overScreen()); assertFalse(OpenDisko.isOpen)
        pass(600_000); assertEquals(1, overScreen(), "he left while the emulator is open")
        clash(file); again()
        assertEquals(Engine.Light.Kind.NEEDS to "Save conflict", shows()); assertEquals(1, overScreen()); assertFalse(OpenDisko.isOpen, "his words opened by themselves")
        // Pressed, he says it; they close by themselves.
        OpenDisko.press(); assertTrue(OpenDisko.isOpen)
        // Every word can be read: no line is held to the width of the button.
        assertEquals(listOf("GAME", "Save conflict"), OpenDisko.lines().take(2).map { it.text.toString() }); assertEquals("REVIEW", OpenDisko.lines().last().text.toString())
        assertTrue(OpenDisko.lines().all { it.layoutParams.width == android.view.ViewGroup.LayoutParams.WRAP_CONTENT }, "a line is held to the width of another")
        pass(10_000); assertFalse(OpenDisko.isOpen); assertEquals(1, overScreen())
        OpenDisko.left(app); pass(300)
        assertEquals(0, overScreen()); assertNull(OpenDisko.said); assertEquals(0, toasts())
    }

    @Test
    fun `Disko's button opens the page of the game, also when the app is already running`() {
        val file = synced(onTop = true); inPlay(); clash(file); again()
        OpenDisko.press(); OpenDisko.pressButton()
        val sent = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
        assertEquals("game|" + engine.library.flow.value.games.first { it.title == "Game" }.key, sent.getStringExtra("open"))
        assertTrue(sent.flags and android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP != 0, "a running app is not told the page")
    }

    @Test
    fun `pushed to the edge a sliver of Disko stays, and he is there again when pulled`() {
        synced(onTop = true); inPlay()
        OpenDisko.tuck(true); assertTrue(OpenDisko.said!!.endsWith("|edge")); assertEquals(1, overScreen())
        // He is where he was put the next time as well.
        OpenDisko.left(app); pass(300); inPlay(); assertTrue(OpenDisko.said!!.endsWith("|edge"), OpenDisko.said)
        OpenDisko.tuck(false); assertFalse(OpenDisko.said!!.endsWith("|edge"))
    }

    /** A finger on Disko, from one place to another. [during] happens before it is lifted. */
    private fun drag(byX: Float, byY: Float, during: () -> Unit = {}) {
        val row = OpenDisko.row!!; val face = row.getChildAt(row.childCount - 1)
        fun touch(action: Int, x: Float, y: Float) { val event = android.view.MotionEvent.obtain(0, 0, action, x, y, 0); row.dispatchTouchEvent(event); event.recycle() }
        val x = face.left + face.width / 2f; val y = face.top + face.height / 2f
        touch(android.view.MotionEvent.ACTION_DOWN, x, y)
        for (part in 1..4) touch(android.view.MotionEvent.ACTION_MOVE, x + byX * part / 4, y + byY * part / 4)
        during()
        touch(android.view.MotionEvent.ACTION_UP, x + byX, y + byY)
        pass(100)
        // Android lays out and passes on what it knows to every view in the window: none of them may be gone.
        assertTrue((0 until row.childCount).all { row.getChildAt(it) != null }, "a view was lost while he was dragged")
        assertEquals(1, overScreen())
    }

    @Test
    fun `Disko is dragged by a finger, whatever happens meanwhile`() {
        val file = synced(onTop = true); inPlay()
        val row = OpenDisko.row!!
        row.measure(0, 0); row.layout(0, 0, row.measuredWidth, row.measuredHeight)
        drag(400f, 0f); assertTrue(OpenDisko.said!!.endsWith("|edge"), OpenDisko.said)
        row.measure(0, 0); row.layout(0, 0, row.measuredWidth, row.measuredHeight)
        drag(-200f, 40f); assertFalse(OpenDisko.said!!.endsWith("|edge"), OpenDisko.said)
        // How things stand changes under the finger: shown when it is lifted.
        row.measure(0, 0); row.layout(0, 0, row.measuredWidth, row.measuredHeight)
        drag(0f, 60f) { clash(file); again() }
        assertTrue(OpenDisko.said!!.startsWith("NEEDS"), OpenDisko.said)
        row.measure(0, 0); row.layout(0, 0, row.measuredWidth, row.measuredHeight)
        drag(0f, 0f); assertTrue(OpenDisko.isOpen, "a press does not open his words")
    }

    @Test
    fun `a save that goes is an arrow up, and is called synced only once it is`() {
        val file = synced(onTop = true); inPlay()
        play(file); engine.sync(); pass(200)
        assertEquals(Engine.Light.Kind.UP to "Uploading", shows())
        pass(3_000); again()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
    }

    @Test
    fun `a decision stays in view while the game goes on writing its save`() {
        val file = synced(onTop = true); inPlay()
        clash(file); pass(3_000); again()
        assertEquals(Engine.Light.Kind.NEEDS to "Save conflict", shows())
        file.setLastModified(System.currentTimeMillis()); engine.sync()
        assertEquals(GameState.WRITING, engine.snapshot.value.statuses.single { it.key == "rom:5" }.state)
        pass(3_000); again()
        assertEquals(Engine.Light.Kind.NEEDS to "Save conflict", shows())
        assertEquals(Engine.Light.Press.REVIEW, OpenDisko.shows?.press)
    }

    @Test
    fun `while a look is still going the arrow stays, and nothing is called synced`() {
        synced(onTop = true); inPlay()
        val slow = java.util.concurrent.CountDownLatch(1)
        // The save has gone, and the look that sent it is held up at the server.
        server.trouble = { slow.await(5, java.util.concurrent.TimeUnit.SECONDS); null }
        val pass = kotlin.concurrent.thread { engine.sync() }
        until("the look") { engine.snapshot.value.running }
        OpenDisko.moving(Engine.RETROARCH, up = true, title = "Game")
        repeat(6) { pass(1_000); Thread.sleep(20) }
        assertEquals(Engine.Light.Kind.UP to "Uploading", shows())
        slow.countDown(); server.trouble = { null }; pass.join(10_000)
        pass(1_000); again()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
    }

    @Test
    fun `a save that comes is an arrow down`() {
        synced(onTop = true); inPlay()
        OpenDisko.moving(Engine.RETROARCH, up = false, title = "Game"); pass(200)
        assertEquals(Engine.Light.Kind.DOWN to "Downloading", shows())
        // One of another game is not said over this one.
        pass(3_000); again(); OpenDisko.moving(Engine.RETROARCH, up = true, title = "Another"); pass(200)
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
        // Nor one of another emulator, whatever it is called and whether or not the game is known.
        OpenDisko.moving("gopher64", up = true, title = "Game"); pass(200)
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
    }

    @Test
    fun `a save that cannot go for want of a connection is waiting, never called synced`() {
        val file = synced(onTop = true); inPlay()
        server.down = true; play(file); engine.sync(); pass(3_000); again()
        assertEquals(Engine.Light.Kind.WAITING to "Server cannot be reached", shows())
    }

    @Test
    fun `with no emulator open nothing is put over the screen, whatever moved or needs a decision`() {
        val file = synced(onTop = true)
        play(file); engine.sync(); pass(500); assertEquals(0, overScreen(), "for a save that went")
        server.hold(5, "pixelrelay@mGBA", "Game.srm", file.readBytes().also { it[0] = (it[0] + 1).toByte() })
        engine.sync(); pass(500); assertEquals(0, overScreen(), "for a save that came")
        clash(file); pass(500); assertEquals(0, overScreen(), "for a decision"); assertEquals(0, toasts())
    }

    @Test
    fun `where the app may not appear over others, what needs the user is Android's own message, once`() {
        val file = synced(onTop = false); inPlay()
        assertEquals(0, toasts(), "said although nothing is needed")
        clash(file); again(); again()
        assertEquals("Game: Save conflict", toast()); assertEquals(1, toasts()); assertEquals(0, overScreen())
    }

    @Test
    fun `a save that needs a decision is in the notification`() {
        clash(synced(onTop = true))
        val note = SyncService.notification(app, engine.snapshot.value)
        assertEquals("1 save needs your decision", note.extras.getString(android.app.Notification.EXTRA_TEXT))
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
        val (older, newer) = versionsOf(status.key).sortedBy { it.seenAtMillis }.takeLast(2).map { it.hash }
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
        engine.sync()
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
            // This computer refuses while a look still has a file in it open.
            until("the folder is taken away") { folder.renameTo(away) }
            for (file in files) if (file != gone) play(file)
            engine.sync()
            assertEquals(games - games[index], sentSince(before), "with ${folder.name} gone")
            until("the folder is back") { away.renameTo(folder) }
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
        engine.sync(); until("the first sync") { engine.store.firstSyncDone && !engine.snapshot.value.running }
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
        engine.sync(); until("the first sync") { server.uploads == 2 && !engine.snapshot.value.running }
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses).filter { it.status != null }
        assertEquals(2, entries.size); assertEquals(1, entries.count { it.game != null })
        assertEquals(listOf(5L, 5L), entries.map { engine.library.gameOf(it)?.rom?.id })
    }

    @Test
    fun `with no games folder one is offered on each storage, the card first, and a download goes into it`() {
        val home = Files.createTempDirectory("home").toFile(); val card = Files.createTempDirectory("card").toFile()
        Storage.rootsForTest = listOf(home, card)
        try {
            server.games += FakeServer.Game(40, "ngc", "Cube")
            engine.library.refreshNow()
            assertEquals(emptyList(), engine.library.romsRoots, "nothing is taken for a games folder")
            assertEquals(listOf(File(card, "ROMs"), File(home, "ROMs")), engine.library.newFolders())
            assertFalse(File(card, "ROMs").exists(), "nothing is made before it is asked for")
            assertTrue(engine.library.createFolder(engine.library.newFolders().first())); engine.library.refreshNow()
            engine.library.download(engine.library.flow.value.games.filter { it.title == "Cube" })
            until("the game is here") { engine.library.flow.value.games.any { it.title == "Cube" && it.here } }
            assertEquals("gc", File(engine.library.flow.value.games.single { it.title == "Cube" }.local!!.path).parentFile.name)
            assertTrue(File(card, "ROMs/gc").isDirectory); assertFalse(File(home, "ROMs").exists())
        } finally { Storage.rootsForTest = null }
    }

    @Test
    fun `no game moves by itself, and one that is picked moves alone`() {
        rom("gba/Game.zip"); val mine = rom("gba/My own.gba"); rom("gba/Also mine.gba")
        save(saves, "mGBA/Game.srm", 3)
        engine.library.addFolder(roms.path); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the first sync") { server.uploads == 1 }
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
    fun `a game with a folder of its own on the server is fetched as the file it is`() {
        rom("gba/Game.zip"); engine.library.addFolder(roms.path)
        // One file in its folder, whose name has dots in it; one with more below it; and a disc, which needs no playlist.
        server.games += FakeServer.Game(9, "switch", "Far Game v2.1").apply { files += Triple(91L, "Far Game v2.1.nup", ByteArray(30) { 1 }) }
        server.games += FakeServer.Game(10, "switch", "Kept Game").apply { files += Triple(92L, "Kept Game.nup", ByteArray(20) { 2 }); files += Triple(93L, "save-backups/one.bin", ByteArray(5) { 3 }) }
        server.games += FakeServer.Game(11, "psp", "Disc Game").apply { files += Triple(94L, "Disc Game.iso", ByteArray(25) { 4 }) }
        engine.library.refreshNow()
        engine.library.download(listOf(game("Far Game v2.1"), game("Kept Game"), game("Disc Game")))
        until("the games are fetched") { gamesBy { it.onServer && it.here }.containsAll(listOf("Far Game v2.1", "Kept Game", "Disc Game")) && engine.library.flow.value.active.isEmpty() }
        assertTrue(File(roms, "switch/Far Game v2.1/Far Game v2.1.nup").readBytes().contentEquals(ByteArray(30) { 1 }))
        assertTrue(File(roms, "switch/Kept Game/Kept Game.nup").readBytes().contentEquals(ByteArray(20) { 2 }))
        assertEquals(listOf("Disc Game.iso"), File(roms, "psp/Disc Game").list()!!.toList())
        // Each is one game, here and there, with nothing left to send or fetch.
        assertTrue(engine.library.flow.value.games.none { it.system in setOf("switch", "psp") && (it.canSend || it.canFetch) })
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
    fun `away from the server, the games are its kept list, and no game's files are asked about`() {
        longGame("Half Game")
        server.games += FakeServer.Game(10, "psx", "Half Game", "Half Game.m3u")
        engine.library.refreshNow()
        assertTrue(game("Half Game").canSend)
        server.down = true; server.asked.clear()
        val started = System.currentTimeMillis()
        engine.library.refreshNow()
        assertTrue(System.currentTimeMillis() - started < 5_000)
        assertEquals(listOf("Elsewhere", "Game", "Other", "Third"), gamesBy { it.onServer && !it.here }, "the kept list stands for the server's")
        assertTrue(server.asked.none { Regex("GET /api/roms/\\d+$").matches(it) }, server.asked.toString())
    }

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
        engine.sync()
        until("the first sync") { server.uploads == 1 }
        server.down = true
        file.writeBytes(file.readBytes().also { it[0] = (it[0] + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 300_000)
        engine.sync()
        assertEquals(1, server.saves.size)
        server.down = false
        engine.sync()
        assertEquals(2, server.saves.size)
    }

    // ---- R101, R108 ----


    @Test
    fun `the letters along the foot lead to the page that holds them`() {
        for (each in listOf(1, 6, 18, 21)) for (seed in 1..20) {
            val random = kotlin.random.Random(seed)
            val titles = List(random.nextInt(1, 300)) { (random.nextInt('0'.code, 'z'.code + 1).toChar()).toString() + it }.sortedBy { it.lowercase() }
            val pages = letterPages(titles.map(::letterOf), each)
            assertEquals(titles.map(::letterOf).toSet(), pages.keys)
            for ((letter, page) in pages) {
                assertTrue(titles.drop(page * each).take(each).any { letterOf(it) == letter }, "$letter is not on page $page")
                assertTrue(titles.take(page * each).none { letterOf(it) == letter }, "$letter begins before page $page")
            }
        }
    }

    // ---- R100, the bar ----

    @Test
    fun `three buttons in the bar never reach RB, on any width`() {
        for (width in 720..1500 step 7) assertTrue(ChipSize * 3 + 7.dp * 2 <= besideSections(width.dp), "$width wide")
    }

    // ---- R108, LB and RB ----

    @Test
    fun `LB and RB go one tab to the side and stop at the last`() {
        for (count in 1..5) for (on in 0 until count) {
            assertEquals(if (on == 0) null else on - 1, tabBeside(on, -1, count))
            assertEquals(if (on == count - 1) null else on + 1, tabBeside(on, 1, count))
        }
    }

    @Test
    fun `the tabs are in the middle of the bar, and move aside before the page's name is cut`() {
        assertEquals(222, middleAt(816, 212 - 12, 372, 140, 12))
        for (whole in 600..1300 step 13) for (name in 60..500 step 11) for (middle in 100..400 step 17) for (right in listOf(0, 42, 140, 200)) {
            if (name + middle + right + 24 > whole) continue
            val at = middleAt(whole, name, middle, right, 12)
            assertTrue(at >= name + 12, "over the name")
            assertTrue(at + middle + 12 <= whole - right, "over the actions")
            val centred = (whole - middle) / 2
            if (centred >= name + 12 && centred + middle + 12 <= whole - right) assertEquals(centred, at)
        }
    }

    // ---- R107 ----

    @Test
    fun `a card is the largest of which three rows fit, on a square and on a wide screen`() {
        for (width in 300..1500 step 37) for (height in 260..900 step 23) {
            val card = cardSize(width.dp, height.dp)
            assertTrue(card.width * card.across + CardGap * (card.across - 1) <= width.dp + 0.1.dp, "$width x $height: too wide")
            if (card.across == 16) continue
            assertTrue(card.height * 3 + CardGap * 2 <= height.dp, "$width x $height: three rows do not fit")
            // One card fewer across, and so larger, would not have fitted.
            val larger = (width.dp - CardGap * (card.across - 2)) / (card.across - 1)
            if (card.across > 2) assertTrue((larger + (card.height - card.width)) * 3 + CardGap * 2 > height.dp, "$width x $height: a larger card fits")
        }
    }

    @Test
    fun `what is round the cards is one fixed step larger than they are, and the cards keep their size and three rows`() {
        assertTrue(ROUND_CARDS > 1f, "nothing is larger than the cards")
        // A square handheld and a wide one, as wide and tall as they are inside the page's edges, in the cards' own scale.
        for ((width, height, across) in listOf(Triple(922, 698, 6), Triple(1242, 698, 8))) {
            val before = cardSize(width.dp, height.dp - 86.dp)
            val card = cardsBeside(width.dp / ROUND_CARDS, height.dp / ROUND_CARDS)
            assertEquals(across, card.across, "$width x $height")
            assertEquals(3, card.down, "$width x $height")
            assertTrue(kotlin.math.abs(card.width.value - before.width.value) < 0.1f, "$width x $height: ${before.width} became ${card.width}")
        }
    }
}
