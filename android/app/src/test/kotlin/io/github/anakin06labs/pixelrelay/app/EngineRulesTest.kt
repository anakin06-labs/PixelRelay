package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.graphics.asImageBitmap
import io.github.anakin06labs.pixelrelay.core.plainly
import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.HttpResponse
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The app's engine, whole, on a PC: the same code the app runs, on a stand-in for Android and a
 * stand-in for the server. This is the layer between the rules (tested in :core) and the screens, where
 * a rule can be right and the app still wrong. Each test is named for the rule it proves; see docs/REQUIREMENTS.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EngineRulesTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val server = FakeServer().apply { games += FakeServer.Game(5, "gba", "Game"); games += FakeServer.Game(6, "gba", "Other"); games += FakeServer.Game(7, "snes", "Third") }
    private lateinit var engine: Engine
    private val saves: File = Files.createTempDirectory("saves").toFile()

    /** What a game's file holds in these checks: the same under one name everywhere, and nothing two games share. */
    private fun contents(name: String) = ByteArray(64) { (name.hashCode() shr (it % 4 * 8)).toByte() }

    /**
     * The games folder of a device that has every game the server has, for the checks that are not about games: a save syncs only
     * with its game. A check that gives a games folder of its own says with it what is here.
     */
    private val shelf: File = Files.createTempDirectory("shelf").toFile()
    private val endings = mapOf("gba" to "gba", "snes" to "sfc", "nds" to "nds", "n64" to "z64")
    private fun shelved() {
        var more = false
        for (game in server.games) File(shelf, "${game.system}/${game.name}.${endings[game.system] ?: continue}").let { if (!it.exists()) { it.parentFile.mkdirs(); it.writeBytes(contents(game.name)); more = true } }
        if (more && engine.store.romsFolder == shelf.path) engine.library.refreshNow()
    }

    /** A games folder of the check's own: what is in it is here, and nothing else. */
    private fun addGames(path: String) {
        if (engine.store.romsFolder == shelf.path) { engine.store.romsFolder = null }
        engine.library.addFolder(path)
        val names = File(path).walkTopDown().filter(File::isFile).map { io.github.anakin06labs.pixelrelay.core.Systems.canon(it.parentFile!!.name) to it.nameWithoutExtension }.toSet()
        server.lookAgain { system, name -> io.github.anakin06labs.pixelrelay.core.Systems.canon(system) to name in names }
    }

    /** A save as an emulator left it some minutes ago. */
    private fun save(folder: File, path: String, seed: Int) =
        File(folder, path).apply { shelved();  parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }

    private fun until(what: String, seconds: Int = 20, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what. " + soFar() }; Thread.sleep(50) }
    }

    /** These save states and no others, once the look for them that ends a pass is over: it would replace them. */
    private fun statesAre(list: List<io.github.anakin06labs.pixelrelay.core.StateStatus>) { do { engine.statesForTest(list); Thread.sleep(400) } while (engine.states.value != list) }

    /** What the app was doing, for a check that waited in vain. */
    private fun soFar(): String = engine.library.flow.value.let { now ->
        "Transfers ${now.transfers.map { it.title + " " + it.error + " " + it.why }}, coming down ${engine.library.comingDown().keys}, " +
            "saves ${engine.snapshot.value.statuses.map { it.key + " " + it.state + " " + it.detail }}, problem ${engine.snapshot.value.problem}, said ${engine.activity.entries().take(6).map { it.second }}, asked ${server.asked.toList().takeLast(8)}"
    }

    private fun statesOf() = engine.snapshot.value.statuses.associate { it.title to it.state }

    @Before
    fun setUp() {
        Engine.filesAllowed = true
        Engine.transport = server
        // The files a check makes are there, and not being copied in, unless it says otherwise.
        io.github.anakin06labs.pixelrelay.core.Ties.settledMillis = 0
        engine = Engine.forTest(RuntimeEnvironment.getApplication())
        // The list of emulators is not fetched from the network in a test.
        Emulators.listForTest = { null }
        Emulators.forgetForTest(RuntimeEnvironment.getApplication())
        engine.connect("http://server.test", "token", "this-device")
        // A device whose setup is finished, unless a check says otherwise.
        engine.store.setupDone = true
        engine.unlockedForTest = true
        server.sameHere = { system, name -> engine.library.linkedRoots.flatMap { it.walkTopDown().filter(File::isFile).sorted() }.firstOrNull { it.nameWithoutExtension == name && io.github.anakin06labs.pixelrelay.core.Systems.canon(it.parentFile!!.name) == io.github.anakin06labs.pixelrelay.core.Systems.canon(system) }?.readBytes() }
        server.added = { shelved() }
        shelved(); engine.library.useFolder(shelf.path); engine.library.refreshNow()
    }

    @After
    fun tearDown() { Engine.installedForTest = null; Foreground.frontForTest = null; Engine.lookEveryMillis = 30_000L; RetroArchRecord.listForTest = null; RetroArchRecord.settingsForTest = null; Foreground.openingsForTest = null; Engine.transport = null; Engine.filesAllowed = null }

    // ---- PR-SYNC-7 ----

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
        // There, closing the app stops sync, and the user is told, until the app is on the launcher's list.
        assertTrue(StayRunning.stopsWhenClosed(app))
        android.provider.Settings.System.putString(app.contentResolver, "app_whiteList", "a.b"); assertTrue(StayRunning.stopsWhenClosed(app))
        android.provider.Settings.System.putString(app.contentResolver, "app_whiteList", "a.b," + app.packageName); assertFalse(StayRunning.stopsWhenClosed(app))
        // On any other device there is nothing to tell, whatever the list says.
        org.robolectric.Shadows.shadowOf(app.packageManager).removePackage("com.android.launcher3")
        android.provider.Settings.System.putString(app.contentResolver, "app_whiteList", "a.b"); assertFalse(StayRunning.stopsWhenClosed(app))
    }

    // ---- PR-SAFE-5: fewer earlier saves ----

    @Test
    fun `fewer earlier saves are taken one step at a time`() {
        assertEquals(listOf(5, 10, 20), listOf(10, 20, 50).map(::fewerVersions))
        assertEquals(io.github.anakin06labs.pixelrelay.core.FEWEST_VERSIONS, KEPT_AMOUNTS.first())
    }

    // ---- PR-SYNC-6 ----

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

    // ---- PR-MATCH-3 ----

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

    // ---- PR-FIND-1 ----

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

    // ---- PR-DISKO-1 ----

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
        for (name in names) File(root, "gba/$name.gba").apply { parentFile.mkdirs(); writeBytes(contents(name)) }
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
        val app = retroArchOpen(); roms("Game", "Other")
        val newer = ByteArray(400) { (it * 5 % 250 + 1).toByte() }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", newer)
        Foreground.frontForTest = { retroArchApp }
        // No game is known yet: it has to be loaded before that game is started, so it is said.
        assertEquals(Engine.Light.Kind.NEEDS to "Game", engine.atOpen(app)!!.let { it.kind to it.title })
        started("Game"); assertEquals(Engine.Light.Kind.NEEDS, engine.light(app)!!.kind)
        started("Other"); assertEquals(Engine.Light.Kind.SAFE to "No saves", engine.light(app)!!.let { it.kind to it.line })
        // Nothing was put in under the open emulator.
        assertFalse(File(saves, "mGBA/Game.srm").readBytes().contentEquals(newer))
        Foreground.frontForTest = { "home" }
        engine.sync()
        assertTrue(File(saves, "mGBA/Game.srm").readBytes().contentEquals(newer))
        Foreground.frontForTest = { retroArchApp }
        assertEquals(Engine.Light.Kind.SAFE, kind(app))
    }

    @Test
    fun `with Disko switched off an emulator that opens is synced all the same`() {
        val app = retroArchOpen(); roms("Game"); engine.store.setFlag("openOff", true)
        val newer = ByteArray(400) { (it * 5 % 250 + 1).toByte() }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", newer)
        Foreground.frontForTest = { retroArchApp }
        assertNull(engine.atOpen(app), "Disko is off, and shown")
        assertEquals(GameState.WAITING_FOR_EMULATOR, statesOf()["Game"], "the newer save was not found as the emulator opened")
        // Said the same way on its emulator and on the game itself as at Disko and on the bottom card (PR-FIND-7.2).
        assertEquals(Sign.NEWER, HomePage.sign(engine.tiles().single { it.id == Engine.RETROARCH })); assertEquals("Newer save found", Sign.NEWER.word)
        assertEquals(Sign.NEWER, engine.games(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), null).single { it.title.startsWith("Game") }.let(engine::signOf))
        // Nothing is on the screen of the emulator: it lands as it is left.
        Foreground.frontForTest = { "home" }; engine.sync("left", setOf(Engine.RETROARCH))
        assertTrue(File(saves, "mGBA/Game.srm").readBytes().contentEquals(newer))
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
        engine.sync()
        Foreground.frontForTest = { retroArchApp }; engine.atOpen(app)
        started("Game"); assertEquals(Engine.Light.Kind.SAFE to "Game", engine.light(app)!!.let { it.kind to it.title })
        // A game that is missing on the server: that is said, and nothing of the other game (PR-DISKO-1.4).
        started("Only here"); engine.light(app)!!.let { assertTrue(it.missing); assertEquals("Only here", it.title); assertNull(it.press) }
        // A save that wants a decision is said over its own game, and over no other.
        Foreground.frontForTest = { "home" }
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        assertTrue(engine.snapshot.value.needUser.isNotEmpty())
        started("Game"); assertEquals(Engine.Light.Kind.NEEDS to Engine.Light.Press.REVIEW, engine.light(app)!!.let { it.kind to it.press })
        // A game that is missing on the server: that is said, and nothing of the other game (PR-DISKO-1.4).
        started("Only here"); engine.light(app)!!.let { assertTrue(it.missing); assertEquals("Only here", it.title); assertNull(it.press) }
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
    fun `the game being played is known again when this app was stopped in the middle of it and started anew`() {
        val open = retroArchOpen(); roms("Game"); engine.runOfForTest = { "100" }
        Foreground.frontForTest = { retroArchApp }; engine.atOpen(open, System.currentTimeMillis() - 60_000); started("Game")
        val game = engine.playing(Engine.RETROARCH); assertTrue(game != null); engine.noteRunning()
        // Android stopped the app and started it again: nothing it held in memory is left, and the game's file is not opened again.
        fun anew(run: String) { engine = Engine.forTest(app); until("the library is read") { !engine.library.flow.value.loading }; engine.runOfForTest = { run }; engine.atOpen(open, System.currentTimeMillis() + 60_000) }
        anew("100"); assertEquals(game, engine.playing(Engine.RETROARCH))
        // The emulator was closed and opened meanwhile: that game is over.
        anew("200"); assertNull(engine.playing(Engine.RETROARCH))
        // Back at its menu before the app was stopped: nothing is kept of a game.
        engine.noteRunning(); anew("200"); assertNull(engine.playing(Engine.RETROARCH))
    }

    @Test
    fun `a game and the newer save that waits for it are known again though nothing can be asked in the first seconds after this app was stopped`() {
        val open = retroArchOpen(); roms("Game"); var run: String? = "100"; engine.runOfForTest = { run }
        Foreground.frontForTest = { retroArchApp }; engine.atOpen(open, System.currentTimeMillis() - 60_000); started("Game")
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { (it * 5 % 250 + 1).toByte() }); engine.sync()
        val game = engine.playing(Engine.RETROARCH); assertTrue(game != null); engine.noteRunning(); assertEquals(Engine.Light.Kind.NEEDS, engine.light(open)!!.kind)
        fun anew() { engine = Engine.forTest(app); until("the library is read") { !engine.library.flow.value.loading }; engine.runOfForTest = { run }; engine.ranFromForTest = { 1_000 }; engine.gamesWatchedFrom = System.currentTimeMillis(); engine.atOpen(open); engine.sync() }
        fun look() = DiskoBubbles.look(engine.diskoFacts(open, engine.light(open)))
        // The way to ask is not there yet: nothing is supposed, and no other game is spoken of as over a menu.
        run = null; anew(); assertNull(engine.playing(Engine.RETROARCH), "a game was supposed"); assertFalse(engine.atItsMenu(Engine.RETROARCH)); engine.noteRunning()
        // It is there now, and it is the same run.
        run = "100"; until("it is asked again") { engine.askWhatRuns(); engine.playing(Engine.RETROARCH) != null }
        assertEquals(game, engine.playing(Engine.RETROARCH)); assertEquals(Engine.Light.Kind.NEEDS to Engine.Light.Say.NEWER, engine.light(open)!!.let { it.kind to it.say }); assertEquals(DiskoBubbles.Look.NEEDS, look()); assertEquals("Game", engine.light(open)!!.title)
        // Another run: that game is over, also when that is known only later.
        engine.noteRunning(); run = null; anew(); run = "200"; until("it is asked again") { engine.askWhatRuns(); !engine.toldFrom(Engine.RETROARCH).contains("noted") }; assertNull(engine.playing(Engine.RETROARCH))
    }

    @Test
    fun `without a way to ask for its run a game is known again only while nothing came to the front since`() {
        val open = retroArchOpen(); roms("Game"); Foreground.frontForTest = { retroArchApp }; engine.atOpen(open, System.currentTimeMillis() - 60_000); started("Game")
        val game = engine.playing(Engine.RETROARCH); assertTrue(game != null); val from = System.currentTimeMillis(); engine.noteRunning(); var stayed = true
        fun anew() { engine = Engine.forTest(app); until("the library is read") { !engine.library.flow.value.loading }; engine.atOpen(open) }
        try {
            Foreground.stayedForTest = { name, since -> assertEquals(retroArchApp, name); assertTrue(since in from..System.currentTimeMillis()); stayed }
            anew(); assertEquals(game, engine.playing(Engine.RETROARCH)); engine.noteRunning()
            stayed = false; anew(); assertNull(engine.playing(Engine.RETROARCH), "another app was in front meanwhile")
        } finally { Foreground.stayedForTest = null }
    }

    @Test
    fun `saves in a folder its emulator was never seen to write in are said to be not synced in the same way on Home, on the game and at Disko, until one save in the game`() {
        val file = save(saves, "mGBA/Game.srm", 3); roms("Game"); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync(); until("it is sent") { server.uploads == 1 && !engine.snapshot.value.running }
        val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        fun home() = HomePage.sign(engine.tiles().single { it.id == Engine.RETROARCH })
        fun game() = engine.games(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), null).single { it.title == "Game" }.let(engine::signOf)
        fun disko(): String { Foreground.frontForTest = { retroArchApp }; engine.atOpen(app); started("Game"); return DiskoBubbles.bubble(engine.diskoFacts(app, engine.light(app))).cards.single().lines.joinToString { it.text } }
        assertEquals(io.github.anakin06labs.pixelrelay.core.Because.UNSEEN, engine.standOf(Engine.RETROARCH)?.because)
        // Gray, with the words Disko has, and nothing is asked of the player: neither "No save yet", nor red.
        for (sign in listOf(home(), game())) { assertEquals("Not synced", sign?.word); assertEquals(SignTone.QUIET, sign?.tone) }; assertEquals("Not synced · Save once in the game", disko())
        file.writeBytes(ByteArray(400) { if (it == 3) 9 else 3 }); file.setLastModified(System.currentTimeMillis() - 120_000); Foreground.frontForTest = { "home" }; engine.sync()
        until("all of it is synced") { engine.sync(); home() == Sign.SYNCED }; assertEquals(Sign.SYNCED, game()); assertTrue(disko().startsWith("Synced"), disko())
    }

    @Test
    fun `a console's games stand with the emulator that works, and not with one that is only planned`() {
        server.games += FakeServer.Game(71, "psx", "Disc game", "Disc game.chd"); server.games += FakeServer.Game(72, "switch", "Cart game", "Cart game.nsp"); engine.library.refreshNow()
        val planned = Emulators.known.filter { "psx" in it.plays && !Emulators.synced(it.id) }; assertTrue(planned.any { it.id == "armsx1" } && planned.any { it.id == "duckstation" })
        fun there(id: String) = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), id, off = false).items.filter { it.onServer }
        for (one in planned) for (chosen in listOf(true, false)) {
            Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch"), app(one.id, one.name)) }; engine = Engine.forTest(app); engine.unlockedForTest = true
            if (chosen) engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.library.refreshNow(); until("the games are read") { engine.library.flow.value.games.any { it.title == "Disc game" } }
            assertEquals(Engine.RETROARCH, engine.library.owner("psx"), "${one.id} beside it, chosen $chosen"); assertEquals(setOf(Engine.RETROARCH), engine.library.owners("psx"))
            // On its page, in Search, and as the console of the library step: the same games at every place.
            assertEquals(listOf("Disc game"), there(Engine.RETROARCH).filter { it.system == "psx" }.map { it.title }); assertEquals(listOf("Disc game"), EmulatorPage.found("disc", there(Engine.RETROARCH)).map { it.title }); assertEquals(emptyList(), there(one.id))
        }
        // Nothing here that works plays it: it is no emulator's, and is not offered as if one could.
        Engine.installedForTest = { listOf(app(planned.first().id, "x")) }; engine = Engine.forTest(app); assertEquals(Library.OTHER, engine.library.owner("psx"))
    }

    @Test
    fun `a version the user decided against sending is not called synced`() {
        val status = io.github.anakin06labs.pixelrelay.core.GameStatus("5", "Game", "gba", "mGBA/Game.srm", GameState.IN_SYNC, io.github.anakin06labs.pixelrelay.core.SyncRunner.KEPT_HERE, seen = false)
        assertFalse(engine.calledSynced(status)); assertNull(engine.markOf(status))
    }

    @Test
    fun `Disko says of a running game that it is missing on the server, and nothing of its save`() {
        val app = retroArchOpen(); save(saves, "mGBA/Only here.srm", 9); roms("Game", "Only here")
        engine.sync()
        Foreground.frontForTest = { retroArchApp }; engine.atOpen(app); started("Only here")
        val light = engine.light(app)!!
        // The game is named, and nothing is asked of the player. It is not called synced, and no time of a save is given.
        assertTrue(light.missing); assertEquals("Only here", light.title); assertEquals(Engine.Light.Kind.WAITING, light.kind); assertNull(light.press); assertNull(light.syncedAt)
        // Nothing of the game's save is listed.
        assertTrue(engine.snapshot.value.statuses.none { it.title == "Only here" })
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
        // Disko says what settles it, not only that it is not synced.
        assertEquals("Not synced · Save once in the game", DiskoBubbles.bubble(engine.diskoFacts(app, engine.light(app))).cards.single().lines.joinToString { it.text })
        save(saves, "mGBA/Game.srm", 4); engine.sync()
        until("the save made in the emulator is sent") { server.uploads == 2 && !engine.snapshot.value.running }
        assertTrue(engine.live(Engine.RETROARCH))
        assertEquals(Engine.Light.Kind.SAFE to "Synced", engine.light(app)!!.let { it.kind to it.line })
        // Pointed somewhere else, it has to be seen again.
        engine.give(Engine.RETROARCH, Files.createTempDirectory("elsewhere").toFile().path, "RetroArch")
        assertFalse(engine.live(Engine.RETROARCH))
    }

    // ---- the redesign of 2026-12-20: the app finds saves itself (PR-SYNC-5, PR-FIND-1, PR-FIND-2, PR-FIND-1) ----

    private fun app(id: String, name: String) = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", name, null)
    private val games: File = Files.createTempDirectory("games").toFile()
    /** melonDS is installed, and the games are kept in [games]: in two folders when [apart], so that where it will save is not known (PR-FIND-1). */
    private fun melonDsHere(apart: Boolean = false) {
        if (apart) File(games, "nds/more/Tenth.nds").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 3 }) }
        server.games += FakeServer.Game(8, "nds", "Fourth")
        Engine.installedForTest = { listOf(app("melonds", "melonDS")) }
        File(games, "nds/Fourth.nds").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 1 }) }
        addGames(games.path); engine.library.refreshNow()
    }
    /** A save written just now, as an emulator that is being played writes it. */
    private fun written(folder: File, path: String, seed: Int) = File(folder, path).apply { shelved(); parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }) }
    /** The minute a save just written is left alone (PR-SYNC-2) has passed: every save in [folder] is as old as that. */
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

    // ---- PR-SYNC-5 ----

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
        assertTrue(engine.peek("melonds")); assertEquals(Engine.Light.Kind.WAITING to "Save found", engine.light(app)!!.let { it.kind to it.line })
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
    fun `after its game's file was renamed, a restored save and a picked one are in the file the emulator reads, for a save that is sent as a package too`() {
        val file = save(games, "nds/Fourth.sav", 9); melonDsHere(); engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }; val first = file.readBytes()
        settled(save(games, "nds/Fourth.sav", 21).parentFile); engine.sync(); until("the second is sent") { server.saves.count { it.romId == 8L } == 2 && !engine.snapshot.value.running }; val second = file.readBytes()
        assertTrue(File(games, "nds/Fourth.nds").renameTo(File(games, "nds/Renamed.nds"))); engine.library.refreshNow(); fun status() = engine.snapshot.value.statuses.single { it.source == "melonds" }
        fun rows() = historyFor(engine, "melonds", listOf(status()), emptyList(), engine.serverHistory(listOf(8L), listOf(status()))!!).rows
        val new = File(games, "nds/Renamed.sav"); val end = engine.restoreEnd(rows().first { !it.current && it.localHash != null }); assertTrue(end is RestoreEnd.Done, end.toString())
        assertContentEquals(first, new.takeIf { it.isFile }?.readBytes(), "it says Restored, and the emulator reads another save"); assertContentEquals(second, file.readBytes(), "the file from before was written")
        settled(new.parentFile); engine.sync(); assertContentEquals(first, new.readBytes()); assertEquals(GameState.IN_SYNC, status().state)
        // Its package has the name it was first sent by in it: the player is told the one it has here.
        assertEquals("Renamed.sav", engine.saveFileOf(status()))
        // Both sides change: the pick is about the save of the new name.
        val slot = server.saves.last { it.romId == 8L }; val theirs = io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(slot.data).mapValues { (_, data) -> data.copyOf().also { it[9] = 99 } })
        server.hold(8, slot.slot, slot.fileName, theirs); val mine = settled(save(games, "nds/Renamed.sav", 33).parentFile).let { new.readBytes() }; engine.sync(); assertEquals(GameState.CONFLICT, status().state)
        engine.choose(status(), Choice.MINE); assertContentEquals(mine, new.readBytes()); assertContentEquals(second, file.readBytes()); assertContentEquals(mine, io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(server.saves.last { it.romId == 8L }.data).values.single())
    }

    @Test
    fun `an emulator nobody tells the app of is looked at as the app is opened, and is not called synced before`() {
        val folder = Files.createTempDirectory("poke").toFile(); val file = save(folder, "saves/Game.sav", 7); roms("Game"); engine.store.setupDone = true
        val ops = RuntimeEnvironment.getApplication().getSystemService(android.app.AppOpsManager::class.java)
        fun usage(mode: Int) = org.robolectric.Shadows.shadowOf(ops).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), RuntimeEnvironment.getApplication().packageName, mode)
        val front = Foreground.frontForTest; Foreground.frontForTest = null; Engine.installedForTest = { listOf(app("pokedaisy", "PokeDaisy")) }
        try {
            usage(android.app.AppOpsManager.MODE_IGNORED); engine.give("pokedaisy", File(folder, "saves").invariantSeparatorsPath, "PokeDaisy"); engine.sync(); until("it is sent") { server.uploads == 1 && !engine.snapshot.value.running }
            fun says() = engine.tiles().single { it.id == "pokedaisy" }.words
            // Played with the app closed: the emulator writes where Android tells nobody of it. Then the app is opened.
            play(file); engine.sync(); until("it is seen to save there") { server.uploads == 2 && !engine.snapshot.value.running }; assertEquals("All synced", says()); play(file); Thread.sleep(10_500)
            var during = ""; server.trouble = { if (during.isEmpty()) during = says(); null }; engine.appOpened(); until("the new save goes up by itself") { server.uploads == 3 }; server.trouble = { null }
            assertTrue(during.isNotEmpty() && during != "All synced", "before it was looked at it says: $during"); until("then it is synced") { says() == "All synced" }
            // The look cannot be made: that is said, and "Checking" does not stand for ever.
            fun opened(want: String) { Thread.sleep(10_500); engine.appOpened(); until("it says: $want") { says() == want }; Thread.sleep(1_500); assertEquals(want, says()) }
            server.down = true; opened("Server cannot be reached"); server.down = false; engine.sync(); until("synced again") { says() == "All synced" }
            val shut = ProtectedAccess.shut
            try { engine.give("pokedaisy", "/storage/emulated/0/Android/data/pokedaisy/files/saves", "PokeDaisy"); engine.pairedForTest = true; var open = true
                engine.treeForTest = { if (open) io.github.anakin06labs.pixelrelay.core.FileTree(File(folder, "saves")) else { ProtectedAccess.shut = true; null } }; engine.sync(); play(file); val sent = server.uploads; engine.sync()
                until("behind the lock it is synced") { server.uploads > sent && says() == "All synced" }; open = false; opened("Saves cannot be reached") }
            finally { ProtectedAccess.shut = shut; engine.treeForTest = null; engine.pairedForTest = null; engine.give("pokedaisy", File(folder, "saves").invariantSeparatorsPath, "PokeDaisy") }
            // Told by Android which app is in front, nothing is looked at for the opening alone.
            usage(android.app.AppOpsManager.MODE_ALLOWED); Thread.sleep(10_500); val asked = server.asked.size; engine.appOpened(); Thread.sleep(800); assertEquals(asked, server.asked.size)
        } finally { Foreground.frontForTest = front }
    }

    @Test
    fun `Disko says that there is no save only where that is known`() {
        // The server has a save of the game just started, and where the emulator saves is not known yet.
        server.hold(8, "pixelrelay-melonds", "Fourth.prsave", io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("roms/Fourth.sav" to ByteArray(400) { 5 })))
        melonDsHere(apart = true); engine.sync(); val app = app("melonds", "melonDS"); Foreground.frontForTest = { app.packageName }; engine.atOpen(app); started("Fourth")
        fun says() = DiskoBubbles.bubble(engine.diskoFacts(app, engine.light(app))).let { bubble -> bubble.note ?: bubble.cards.single().lines.joinToString { it.text } }
        assertEquals("Not synced · Save once in the game", says())
    }

    @Test
    fun `at an emulator's menu Disko does not say that there are no saves while the server is away or sync is off`() {
        save(saves, "mGBA/Game.srm", 3); roms("Game"); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync(); until("it is sent") { server.uploads == 1 && !engine.snapshot.value.running }
        val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null); Foreground.frontForTest = { retroArchApp }; engine.atOpen(app)
        fun note() = DiskoBubbles.bubble(engine.diskoFacts(app, engine.light(app))).let { it.note to it.cards.size }
        assertEquals("Not synced · Save once in the game" to 0, note())
        server.down = true; engine.sync(); assertEquals("Not synced · Server not reached" to 0, note()); server.down = false; engine.sync()
        engine.store.pausedAll = true; engine.sync(); assertEquals("Not synced · Paused" to 0, note()); engine.store.pausedAll = false
        engine.store.setFlag("skip:" + Engine.RETROARCH, true); engine.sync(); assertEquals("Not synced · Sync off" to 0, note()); engine.store.setFlag("skip:" + Engine.RETROARCH, false)
    }

    @Test
    fun `a save written anew without a change is no save found, and one with a change is`() {
        val file = save(games, "nds/Fourth.sav", 9); melonDsHere(); engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        val app = app("melonds", "melonDS"); Foreground.frontForTest = { app.packageName }; engine.atOpen(app); started("Fourth"); engine.alwaysPeek = true; assertFalse(engine.peek("melonds")); val sent = server.uploads
        fun anew(bytes: ByteArray, at: Long) { file.writeBytes(bytes); file.setLastModified(at) }
        val same = file.readBytes(); anew(same, System.currentTimeMillis()); assertTrue(engine.peek("melonds"), "it is looked at all the same"); assertTrue(engine.noticedSame && engine.asLastSeen("melonds", file.path))
        assertEquals(Engine.Light.Kind.SAFE to "Synced", engine.light(app)!!.let { it.kind to it.line }); assertFalse(engine.writePending("melonds"))
        settled(file.parentFile); engine.sync(); assertEquals(sent, server.uploads); assertEquals(Engine.Light.Kind.SAFE, engine.light(app)!!.kind); engine.peek("melonds")
        // One byte is another save, and so is the old content written back before a look has seen that.
        anew(same.copyOf().also { it[7] = (it[7] + 1).toByte() }, System.currentTimeMillis() + 1_500); assertFalse(engine.asLastSeen("melonds", file.path)); assertTrue(engine.peek("melonds")); assertFalse(engine.noticedSame)
        assertEquals("Save found", engine.light(app)!!.line)
        settled(file.parentFile); engine.peek("melonds"); engine.sync(); until("it is sent") { server.uploads == sent + 1 }; assertEquals("Synced", engine.light(app)!!.line); assertTrue(engine.asLastSeen("melonds", file.path))
    }

    @Test
    fun `the same is told of RetroArch's own saves, and of no file that nothing is known of`() {
        val plain = synced(onTop = true); assertTrue(engine.asLastSeen(Engine.RETROARCH, plain.path)); play(plain); assertFalse(engine.asLastSeen(Engine.RETROARCH, plain.path)); assertFalse(engine.asLastSeen(Engine.RETROARCH, File(plain.parentFile, "Not there.srm").path))
    }

    @Test
    fun `where an emulator saves is not known yet, Disko says that the server has a save for the game`() {
        server.hold(8, "pixelrelay-melonds", "Fourth.prsave", io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("roms/Fourth.sav" to ByteArray(400) { 5 })))
        melonDsHere(apart = true); engine.sync()
        val app = app("melonds", "melonDS"); engine.atOpen(app); started("Fourth")
        engine.light(app)!!.let { assertEquals(Engine.Light.Kind.NEEDS, it.kind); assertTrue("on the server" in it.line, it.line) }
    }

    // ---- PR-FIND-1 ----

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
                val core = File(root, "RetroArch/saves"); inside.forEach { File(core, (if (id == "azahar") "Citra" else "PPSSPP/PSP") + "/$it").mkdirs() }; engine.give(Engine.RETROARCH, core.path, "RetroArch")
                engine.sync(); assertFalse(engine.chosen(id), "$id: RetroArch's folder was taken")
                inside.forEach { File(root, "$where/$it").mkdirs() }
                assertTrue(engine.madeItsFolders(id)); engine.sync()
                assertEquals(File(root, "$where/$saves"), File(engine.given(id)!!), "$id in $where")
            } finally { Storage.rootsForTest = null }
        }
    }

    // ---- PR-FIND-1: where a folder sits never says whose it is ----

    private val shapes = mapOf("ppsspp" to (listOf("SAVEDATA", "SYSTEM") to "SAVEDATA"), "azahar" to (listOf("sdmc", "nand", "config") to "sdmc"))
    private fun anew(id: String) { engine.store.undecide(id); engine.store.setText("src:$id", ""); engine.store.clearFlags("looked:"); engine.store.setText("first:$id", "") }
    /** RetroArch's own record of what it has run: one game for each of these cores. */
    /** Where the app has found an emulator's saves, after it looked again. Null while it has not. */
    private fun foundAt(id: String): File? { engine.madeItsFolders(id); engine.sync(); return engine.given(id)?.ifEmpty { null }?.let(::File) }
    private fun retroArchRan(vararg cores: String) {
        RetroArchRecord.listForTest = File(Files.createTempDirectory("ra-list").toFile(), "content_history.lpl").apply {
            writeText("{\"items\":[" + cores.joinToString(",") { "{\"path\":\"/games/x/Game $it.rom\",\"label\":\"\",\"core_path\":\"/cores/x.so\",\"core_name\":\"System ($it)\"}" } + "]}")
        }
    }

    @Test
    fun `an emulator's own folder inside the folder RetroArch saves in is that emulator's, as on a card with one saves folder`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            // One saves folder on the card: RetroArch's cores each have a folder in it, and so do PPSSPP and Azahar, put there by the user.
            val saves = File(root, "saves"); File(saves, "mGBA").mkdirs(); File(saves, "Snes9x").mkdirs(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
            retroArchRan("mGBA", "Snes9x")
            for ((id, name) in listOf("ppsspp" to "psp", "azahar" to "n3ds")) {
                Engine.installedForTest = { listOf(app(id, id)) }; anew(id)
                shapes.getValue(id).first.forEach { File(saves, "$name/$it").mkdirs() }
                assertEquals(File(saves, "$name/${shapes.getValue(id).second}"), foundAt(id), "$id, whose folder is inside RetroArch's")
            }
            // RetroArch has never run a PSP game: nothing in PPSSPP's folder is RetroArch's.
            File(saves, "psp/SAVEDATA/ULUS10025SAVE000").mkdirs(); File(saves, "psp/SAVEDATA/ULUS10025SAVE000/DATA.BIN").writeBytes(ByteArray(300) { 3 }); engine.sync()
            assertTrue(engine.snapshot.value.statuses.none { it.source == "ppsspp-core" }, engine.snapshot.value.statuses.map { it.source to it.title }.toString())
        } finally { Storage.rootsForTest = null }
    }

    @Test
    fun `the folder the user gave an emulator in Android's folder picker is its folder, whatever else looks like one`() {
        // Android's own record, as it reads on a handheld: Azahar may write in one folder and read its games in another; another app has one too.
        val record = """
          * UID 10135 holds:
            UriPermission{e10fd0b content://com.android.externalstorage.documents/tree/1A2B-3C4D%3Asaves%2Fn3ds [user 0] [prefix]}
              targetUserId=0 sourcePkg=com.android.externalstorage targetPkg=app.azahar
              mode=0x3 owned=0x0 global=0x0 persistable=0x3 persisted=0x3 persistedCreate=1798190128245
            UriPermission{2c5bf4e content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AROMs%2Fn3ds [user 0] [prefix]}
              targetUserId=0 sourcePkg=com.android.externalstorage targetPkg=app.azahar
              mode=0x1 owned=0x0 global=0x0 persistable=0x3 persisted=0x1 persistedCreate=1797316290625
          * UID 10137 holds:
            UriPermission{87c0583 content://com.android.externalstorage.documents/tree/primary%3AEmulation%2Fother [user 0] [prefix]}
              targetUserId=0 sourcePkg=com.android.externalstorage targetPkg=app.other
              mode=0x3 owned=0x0 global=0x0 persistable=0x3 persisted=0x3 persistedCreate=1
        """.trimIndent()
        assertEquals(listOf("/storage/1A2B-3C4D/saves/n3ds"), Grants.written(record, listOf("app.azahar")))
        assertEquals(listOf("/storage/emulated/0/Emulation/other"), Grants.written(record, listOf("app.other")))
        assertEquals(emptyList(), Grants.written(record, listOf("app.none")))
        // Two folders look like Azahar's, and it has written in neither since it was opened: only Android's record says which is its own.
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            Engine.installedForTest = { listOf(app("azahar", "azahar")) }; anew("azahar")
            for (where in listOf("old copy", "saves/n3ds")) shapes.getValue("azahar").first.forEach { File(root, "$where/$it").mkdirs() }
            assertNull(foundAt("azahar"), "one of two look-alikes was picked")
            engine.grantsForTest = { listOf(File(root, "saves/n3ds").path) }
            assertEquals(File(root, "saves/n3ds/sdmc"), foundAt("azahar"))
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null }
    }

    /** Android's record of picked folders as two versions of Android word it, with [app] among those that hold one to write in. */
    private fun records(app: String) = listOf("""
        ACTIVITY MANAGER URI PERMISSIONS (dumpsys activity permissions)
          Granted Uri Permissions:
          * UID 10114 holds:
            UriPermission{38a08e2 content://com.android.externalstorage.documents/tree/1A2B-3C4D%3Aroms%2Fps2 [user 0] [prefix]}
              targetUserId=0 sourcePkg=com.android.externalstorage targetPkg=app.other
              mode=0x3 owned=0x0 global=0x0 persistable=0x3 persisted=0x3 persistedCreate=1794169128447
          * UID 10117 holds:
            UriPermission{e43d12e content://com.android.externalstorage.documents/tree/1A2B-3C4D%3Asaves%2Fmine [user 0] [prefix]}
              targetUserId=0 sourcePkg=com.android.externalstorage targetPkg=$app
              mode=0x3 owned=0x0 global=0x0 persistable=0x3 persisted=0x3 persistedCreate=1798006385599
    """, """
        ACTIVITY MANAGER URI PERMISSIONS (dumpsys activity permissions)
          Granted Uri Permissions:
          * UID 10115 holds:
            UriPermission{214dafb content://com.android.externalstorage.documents/tree/1A2B-3C4D%3Asaves%2Fmine [user 0] [prefix]}
              targetUserId=0 sourcePkg=com.android.externalstorage targetPkg=$app
              mode=0x3 owned=0x0 global=0x0 persistable=0x3 persisted=0x3 persistedCreate=1797833854880
          * UID 10120 holds:
            UriPermission{bb0651f content://com.android.externalstorage.documents/document/1A2B-3C4D%3Aroms%2Fa(1)%2Fb.bin [user 0]}
              targetUserId=0 sourcePkg=com.android.externalstorage targetPkg=app.other
              mode=0x1 owned=0x0 global=0x0 persistable=0x3 persisted=0x1 persistedCreate=1796587387993
    """).map { it.trimIndent() }
    private val nonePicked = "ACTIVITY MANAGER URI PERMISSIONS (dumpsys activity permissions)\n  (nothing)\n"
    /** Texts that say nothing of any app: none at all, a refusal, other words for the same, and one cut off before its first entry ends. */
    private fun unreadable(app: String) = records(app).flatMap { one -> listOf(one.replace("UriPermission{", "UriGrant{"), one.replace("targetPkg=", "grantee="), one.replace("mode=0x", "access="), one.substringBefore("targetPkg="), one.substringBefore("UriPermission{")) } +
        listOf("", "\n", "Can't find service: activity", "URI GRANTS\n  none\n")

    @Test
    fun `a record of picked folders that cannot be read says nothing, and one that can says also that none was picked`() {
        val own = listOf("/storage/1A2B-3C4D/saves/mine")
        for (one in records("app.mine")) for (text in listOf(one, one.replace("\n", "\r\n"))) { assertEquals(own, Grants.written(text, listOf("app.mine"))); assertEquals(emptyList(), Grants.written(text, listOf("app.none"))) }
        assertEquals(emptyList(), Grants.written(nonePicked, listOf("app.mine")))
        // Only a file was opened, and no folder picked: that is read as well.
        assertEquals(emptyList(), Grants.written(records("app.mine")[1].substringBefore("  * UID 10115") + "  * UID 10120" + records("app.mine")[1].substringAfter("  * UID 10120"), listOf("app.mine")))
        for (text in unreadable("app.mine")) { assertNull(Grants.written(text, listOf("app.mine")), text); assertEquals(emptyList(), Grants.given(text, null), text) }
        // Cut off after its first entry: what it names is so, and of an app it does not name it says nothing.
        val (last, first) = records("app.mine").map { it.substringBeforeLast("mode=") }
        assertEquals(own, Grants.written(first, listOf("app.mine"))); assertNull(Grants.written(last, listOf("app.mine")))
    }

    @Test
    fun `whose a picked folder is stays known while Android's record cannot be read, and ends when it says that none was picked`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            // Two folders were picked for it, and nothing says yet which one it uses: both are its own, by the record alone.
            Engine.installedForTest = { listOf(app("azahar", "Azahar")) }; anew("azahar"); val picked = listOf("a", "b").map { File(root, it).also { base -> shapes.getValue("azahar").first.forEach { File(base, it).mkdirs() } } }
            engine.grantsForTest = { picked.map { it.path } }; engine.sync(); assertFalse(engine.chosen("azahar")); for (one in picked) assertEquals("azahar", engine.ownerOf(one.path))
            engine.grantsForTest = null; for (text in unreadable("app.azahar")) { engine.recordForTest = { text }; engine.sync(); for (one in picked) assertEquals("azahar", engine.ownerOf(one.path), "it is nobody's any more: $text") }
            engine.recordForTest = { nonePicked }; engine.sync(); for (one in picked) assertNull(engine.ownerOf(one.path))
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.recordForTest = null }
    }

    @Test
    fun `where Android's record of picked folders cannot be read, an emulator is found as without Unlock, at setup and after its folder was moved`() {
        for ((id, shape) in shapes) for (text in unreadable("app.$id") + nonePicked) {
            val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
            try {
                Engine.installedForTest = { listOf(app(id, id)) }; anew(id); engine.recordForTest = { text }
                shape.first.forEach { File(root, "mine/$it").mkdirs() }
                if (text == nonePicked) { assertNull(foundAt(id), "$id: taken although Android says that none was picked"); continue }
                assertEquals(File(root, "mine/${shape.second}"), foundAt(id), "$id: $text")
                assertTrue(File(root, "mine").renameTo(File(root, "moved"))); engine.sync()
                assertEquals(File(root, "moved/${shape.second}"), engine.given(id)?.let(::File), "$id, moved: $text")
            } finally { Storage.rootsForTest = null; engine.recordForTest = null }
        }
    }

    @Test
    fun `whose a folder is comes from evidence, and another emulator's folder inside RetroArch's is not read as RetroArch's`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val saves = File(root, "saves"); File(saves, "mGBA").mkdirs(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
            // Nothing says whose a folder elsewhere is. One in an app's own storage is that app's. RetroArch's is the one its settings name.
            assertNull(engine.ownerOf(File(root, "elsewhere").path))
            assertEquals("dolphin", engine.ownerOf("/storage/emulated/0/Android/data/${Emulators.known.first { it.id == "dolphin" }.packages.first()}/files/GC"))
            assertEquals(Engine.RETROARCH, engine.ownerOf(File(saves, "mGBA").path))
            // The DS emulator keeps its saves in a folder named like RetroArch's core of that name, inside RetroArch's saves folder.
            server.games += FakeServer.Game(8, "nds", "Fourth"); rom("nds/Fourth.nds"); rom("gba/Game.gba"); addGames(roms.path); engine.library.refreshNow()
            Engine.installedForTest = { listOf(app("melonds", "melonDS")) }
            save(saves, "mGBA/Game.srm", 3); save(saves, "melonDS/Fourth.sav", 7)
            engine.give("melonds", File(saves, "melonDS").path, "melonDS")
            engine.sync(); until("both saves go") { server.saves.any { it.romId == 8L } && server.saves.any { it.romId == 5L } && !engine.snapshot.value.running }
            val fourth = server.saves.filter { it.romId == 8L }
            assertEquals(listOf("pixelrelay-melonds"), fourth.map { it.slot }, "the DS emulator's save went as RetroArch's too")
            assertEquals(1, engine.snapshot.value.statuses.count { it.title == "Fourth" }, soFar())
            assertEquals("melonds", engine.ownerOf(File(saves, "melonDS").path)); assertEquals("melonds", engine.ownerOf(File(saves, "melonDS/deeper").path))
            assertEquals(Engine.RETROARCH, engine.ownerOf(File(saves, "mGBA").path))
            // The folder the user gave an emulator in Android's picker is known as its own before anything was saved in it.
            Engine.installedForTest = { listOf(app("melonds", "melonDS"), app("azahar", "Azahar")) }
            shapes.getValue("azahar").first.forEach { File(saves, "n3ds/$it").mkdirs() }
            engine.grantsForTest = { apps -> if ("app.azahar" in apps) listOf(File(saves, "n3ds").path) else emptyList() }
            engine.sync()
            assertEquals("azahar", engine.ownerOf(File(saves, "n3ds/sdmc").path))
            // A place only pointed at is where to look, not whose it is.
            assertNull(engine.ownerOf(File(root, "games").path))
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null }
    }

    @Test
    fun `while RetroArch keeps its saves beside the games, a save beside a game is not taken for another emulator's`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        val settings = File(folder("ra"), "retroarch.cfg")
        try {
            val card = File(root, "ROMs"); File(card, "gba/Here.gba").apply { parentFile.mkdirs(); writeBytes(contents("Here")) }
            server.games += FakeServer.Game(21, "gba", "Here")
            // RetroArch's save beside its game, and one of another ending there as well. PokeDaisy is installed; its own storage cannot be seen yet.
            save(card, "gba/Here.srm", 3); save(card, "gba/Here.sav", 9)
            addGames(card.path); engine.library.refreshNow()
            engine.give(Engine.RETROARCH, saves.path, "RetroArch")
            settings.writeText("savefile_directory = \"${saves.path}\"\nsavefiles_in_content_dir = \"true\"\nsort_savefiles_enable = \"false\""); RetroArchRecord.settingsForTest = settings
            Engine.installedForTest = { listOf(app("pokedaisy", "PokeDaisy")) }; engine.foldersForTest = { emptyList() }
            repeat(2) { engine.sync() }
            assertTrue(engine.besideGames)
            assertNull(engine.given("pokedaisy")?.ifEmpty { null }, "a save beside a game was taken for PokeDaisy's folder")
            assertFalse(engine.chosen("pokedaisy"))
        } finally { Storage.rootsForTest = null; engine.foldersForTest = null; RetroArchRecord.settingsForTest = null }
    }

    @Test
    fun `RetroArch's own PSP core keeps its folder, under its own name or where RetroArch's record shows it played`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val saves = File(root, "saves"); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); Engine.installedForTest = { listOf(app("ppsspp", "ppsspp")) }
            // Under the core's own name it is the core's, whatever the record says.
            anew("ppsspp"); shapes.getValue("ppsspp").first.forEach { File(saves, "PPSSPP/PSP/$it").mkdirs() }; retroArchRan("mGBA")
            assertNull(foundAt("ppsspp"), "the core's own folder was taken for PPSSPP's")
            // The older place, with a record that says the core was played: the core's as well.
            File(saves, "PPSSPP").deleteRecursively(); shapes.getValue("ppsspp").first.forEach { File(saves, "PSP/$it").mkdirs() }; retroArchRan("PPSSPP")
            assertNull(foundAt("ppsspp"), "a folder RetroArch's core plays from was taken for PPSSPP's")
        } finally { Storage.rootsForTest = null }
    }

    /** A PSP disc image just big enough to be read: a volume, a root folder, PSP_GAME, and in it PARAM.SFO with the game's code. */
    private fun pspDisc(code: String, fill: Int = 0): ByteArray {
        val order = java.nio.ByteOrder.LITTLE_ENDIAN
        val key = "DISC_ID\u0000".toByteArray(); val value = (code + "\u0000").toByteArray()
        val keyStart = 20 + 16; val valueStart = keyStart + key.size
        val param = java.nio.ByteBuffer.allocate(valueStart + value.size).order(order).apply {
            putInt(0x46535000); putInt(0x0101); putInt(keyStart); putInt(valueStart); putInt(1)
            putShort(0); putShort(0x0204); putInt(value.size); putInt(value.size); putInt(0)
            put(key); position(valueStart); put(value)
        }.array()
        val sector = 2048
        fun record(name: String, at: Int, length: Int): ByteArray {
            val size = 33 + name.length + (if (name.length % 2 == 0) 1 else 0)
            return java.nio.ByteBuffer.allocate(size).order(order).apply { put(size.toByte()); put(0); putInt(at); putInt(0); putInt(length); putInt(0); position(32); put(name.length.toByte()); put(name.toByteArray()) }.array()
        }
        val image = ByteArray(sector * 22)
        image[16 * sector] = 1; "CD001".toByteArray().copyInto(image, 16 * sector + 1)
        record("\u0000", 18, sector).copyInto(image, 16 * sector + 156)
        record("PSP_GAME", 19, sector).copyInto(image, 18 * sector)
        record("PARAM.SFO;1", 20, param.size).copyInto(image, 19 * sector)
        param.copyInto(image, 20 * sector)
        // What tells two files of one code apart: the rest of the disc.
        image[21 * sector] = fill.toByte()
        return image
    }

    @Test
    fun `the saves of RetroArch's PSP core are no longer listed once their folder is PPSSPP's own`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val games = File(root, "ROMs"); server.games += FakeServer.Game(24, "psp", "Disc"); server.gameData["Disc"] = pspDisc("ULUS10025")
            File(games, "psp/Disc.iso").apply { parentFile.mkdirs(); writeBytes(pspDisc("ULUS10025")) }
            addGames(games.path); engine.library.refreshNow()
            val saves = File(root, "saves"); File(saves, "mGBA").mkdirs(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
            // RetroArch's record shows that its PSP core played: the older place in its saves folder is the core's, and the game's save is listed as the core's.
            File(saves, "PSP/SAVEDATA/ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { 3 }); setLastModified(System.currentTimeMillis() - 600_000) }
            retroArchRan("mGBA", "PPSSPP"); engine.sync()
            fun ofCore() = engine.snapshot.value.statuses.filter { it.source == "ppsspp-core" }
            assertEquals(listOf("Disc"), ofCore().map { it.title }, "the core's save was not listed to begin with: " + engine.snapshot.value.statuses.map { it.source to it.title })
            // The page says the core's own folder, not the top of RetroArch's saves (PR-SCREEN-3).
            assertEquals(File(saves, "PSP/SAVEDATA").invariantSeparatorsPath, engine.savePlace(ofCore().single()))
            // The record shows the core no longer, and PPSSPP itself is found to save there: the folder is PPSSPP's.
            retroArchRan("mGBA"); Engine.installedForTest = { listOf(app("ppsspp", "ppsspp")) }; anew("ppsspp"); File(saves, "PSP/SYSTEM").mkdirs()
            assertEquals(File(saves, "PSP/SAVEDATA"), foundAt("ppsspp"))
            engine.sync()
            // Nothing of the core's stays on any page: what was said of it before does not stand. The save is PPSSPP's now.
            assertTrue(ofCore().isEmpty(), "rows of RetroArch's PSP core stayed: " + ofCore().map { it.title + " " + it.state })
            assertNull(SaveSources.of("ppsspp-core")!!.tree(engine))
            assertEquals(listOf("Disc"), engine.snapshot.value.statuses.filter { it.source == "ppsspp" }.map { it.title })
        } finally { Storage.rootsForTest = null }
    }

    @Test
    fun `wherever a folder is put and wherever it is moved to, its emulator's saves are found and followed`() {
        // The emulator and the game are fixed; where the folder is, what it is called and where it goes next are drawn by lot (PR-FIND-1, PR-FIND-2).
        val names = listOf("saves", "psp", "PSP", "n3ds", "3ds", "Emulation", "data", "my stuff", "backup", "ROMs", "RetroArch", "x")
        val failed = mutableListOf<String>()
        for (seed in 1..24) {
            val random = kotlin.random.Random(seed); val id = if (seed % 2 == 0) "ppsspp" else "azahar"; val (signs, below) = shapes.getValue(id)
            val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
            try {
                // RetroArch saves somewhere on the same storage, and has never run this system.
                val retroArch = File(root, if (random.nextBoolean()) "saves" else "RetroArch/saves").apply { File(this, "mGBA").mkdirs() }
                engine.give(Engine.RETROARCH, retroArch.path, "RetroArch"); retroArchRan("mGBA")
                Engine.installedForTest = { listOf(app(id, id)) }; anew(id)
                fun place(): File {
                    val inside = when (random.nextInt(4)) { 0 -> retroArch; 1 -> File(root, "ROMs"); else -> root }
                    return File(inside, List(random.nextInt(1, 3)) { names.random(random) }.joinToString("/") + "-$seed")
                }
                val first = place(); signs.forEach { File(first, it).mkdirs() }
                if (foundAt(id) != File(first, below)) { failed += "seed $seed, $id at ${first.relativeTo(root)}: found ${engine.given(id)}"; continue }
                // The user moves the whole folder somewhere else, and the emulator goes on there.
                var next = place(); while (next.path.startsWith(first.path)) next = place()
                next.parentFile.mkdirs(); if (!first.renameTo(next)) { failed += "seed $seed: the test could not move the folder"; continue }
                val emulator = app(id, id); engine.atOpen(emulator, System.currentTimeMillis()); File(next, signs.first() + "/written.bin").apply { writeText("x"); setLastModified(System.currentTimeMillis() + 1_000) }
                engine.sync()
                if (foundAt(id) != File(next, below)) failed += "seed $seed, $id moved ${first.relativeTo(root)} -> ${next.relativeTo(root)}: follows ${engine.given(id)}"
            } finally { Storage.rootsForTest = null }
        }
        assertTrue(failed.isEmpty(), "${failed.size} of 24 layouts:\n" + failed.joinToString("\n"))
    }

    /** PPSSPP with one game, given the folder "old" on the card, in which it makes its own, whose save [byte] is on the server. Then it is installed again: [install] is when Android says it was. */
    private fun pspHere(root: File, byte: Int): InstalledEmulator {
        val games = File(root, "ROMs"); server.games += FakeServer.Game(24, "psp", "Disc"); server.gameData["Disc"] = pspDisc("ULUS10025")
        File(games, "psp/Disc.iso").apply { parentFile.mkdirs(); writeBytes(pspDisc("ULUS10025")) }; addGames(games.path); engine.library.refreshNow()
        val psp = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(psp) }; anew("ppsspp"); engine.installedAtForTest = { 1_000 }
        shapes.getValue("ppsspp").first.forEach { File(root, "old/PSP/$it").mkdirs() }; pspSave(root, "old", byte); engine.grantsForTest = { listOf(File(root, "old").path) }
        assertEquals(File(root, "old/PSP/SAVEDATA"), foundAt("ppsspp")); engine.sync(); assertTrue(server.saves.any { it.romId == 24L }, soFar()); assertTrue(engine.calledSynced(engine.snapshot.value.statuses.single { it.source == "ppsspp" }))
        return psp
    }
    private fun pspFile(root: File, where: String) = File(root, "$where/PSP/SAVEDATA/ULUS10025SAVE000/DATA.BIN")
    private fun pspSave(root: File, where: String, byte: Int, ago: Long = 600_000) = pspFile(root, where).apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { byte.toByte() }); setLastModified(System.currentTimeMillis() - ago) }
    /** Nothing is known of PPSSPP from the case before. */
    private fun pspUnknown() { anew("ppsspp"); for (flag in listOf("again", "live", "base", "alone")) engine.store.setFlag("$flag:ppsspp", false); engine.store.setText("installed:ppsspp", "") }
    private fun pspStatus() = engine.snapshot.value.statuses.single { it.source == "ppsspp" }

    @Test
    fun `an emulator installed again and pointed at another folder has the server's saves there before it is played, and the old folder is left as it is`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val psp = pspHere(root, 3); val history = engine.snapshot.value.statuses.size
            engine.installedAtForTest = { 2_000 }; engine.grantsForTest = { emptyList() }
            // Installed, and no folder picked yet: the old one is not looked after as its own, and nothing is called synced.
            engine.sync(); assertEquals(File(root, "old/PSP/SAVEDATA"), File(engine.given("ppsspp")!!)); assertFalse(engine.calledSynced(pspStatus()), "called synced in a folder it may not use any more")
            // Opened, the player picks another folder, and the emulator makes its own in it. Known while it is open, before a game was played.
            engine.atOpen(psp); assertTrue(engine.peeks("ppsspp")); assertFalse(engine.madeItsFolders("ppsspp"))
            shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }; engine.grantsForTest = { listOf(File(root, "new").path) }
            assertTrue(engine.madeItsFolders("ppsspp")); engine.sync()
            assertEquals(File(root, "new/PSP/SAVEDATA"), File(engine.given("ppsspp")!!)); assertFalse(engine.madeItsFolders("ppsspp"), "it is looked for without end")
            repeat(2) { engine.sync() }; assertTrue(pspFile(root, "new").isFile, "the server's save is not in the new folder: " + soFar()); assertTrue(pspFile(root, "new").readBytes().all { it == 3.toByte() })
            assertTrue(engine.calledSynced(pspStatus())); assertEquals(history, engine.snapshot.value.statuses.size)
            // The old folder is as it was, and what changes in it is nobody's.
            assertTrue(pspFile(root, "old").readBytes().all { it == 3.toByte() }); val sent = server.uploads; pspSave(root, "old", 9, ago = 30_000); engine.sync(); assertEquals(sent, server.uploads)
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null }
    }

    @Test
    fun `an emulator installed again in a folder with another save asks, and sends no older one as progress`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            pspHere(root, 3); val sent = server.uploads
            shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }; pspSave(root, "new", 7, ago = 40L * 86_400_000)
            engine.installedAtForTest = { 2_000 }; engine.grantsForTest = { listOf(File(root, "new").path) }; repeat(2) { engine.sync() }
            assertEquals(File(root, "new/PSP/SAVEDATA"), File(engine.given("ppsspp")!!)); assertEquals(sent, server.uploads, "an older save went up as progress")
            assertTrue(pspFile(root, "new").readBytes().all { it == 7.toByte() }, "a save was written over without a word"); assertTrue(pspStatus().needsUser, soFar())
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null }
    }

    @Test
    fun `installed again in the same folder an emulator goes on as before, an update changes nothing, and without the unlock its next save says where it is`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val psp = pspHere(root, 3); val sent = server.uploads
            // An update keeps the time it was installed at.
            engine.sync(); assertTrue(engine.calledSynced(pspStatus()))
            engine.atOpen(psp); assertFalse(engine.madeItsFolders("ppsspp"))
            // Installed again, and the same folder picked.
            engine.installedAtForTest = { 2_000 }; engine.grantsForTest = { listOf(File(root, "old").path) }; engine.sync()
            assertEquals(File(root, "old/PSP/SAVEDATA"), File(engine.given("ppsspp")!!)); assertTrue(engine.calledSynced(pspStatus()), soFar()); assertEquals(sent, server.uploads)
            // Once more, with Android's record out of reach: nothing is known, so nothing is called synced until it saves.
            engine.installedAtForTest = { 3_000 }; engine.grantsForTest = null; engine.sync(); assertFalse(engine.calledSynced(pspStatus())); assertEquals(File(root, "old/PSP/SAVEDATA"), File(engine.given("ppsspp")!!))
            pspSave(root, "old", 4, ago = 20_000); engine.sync(); assertTrue(server.uploads > sent); engine.sync(); assertTrue(engine.calledSynced(pspStatus()), "its own save did not settle it: " + soFar())
            engine.grantsForTest = { error("asked again") }; engine.sync()
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null }
    }

    /** What Home, the games, Disko and the settings say of PPSSPP, each asked for itself. */
    private fun pspSays(psp: InstalledEmulator): Map<String, String> {
        val tile = engine.tiles().single { it.id == "ppsspp" }; val games = engine.games(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), "ppsspp").filter { it.played }
        val light = engine.light(psp)!!; val facts = engine.settingsFacts(RuntimeEnvironment.getApplication(), engine.snapshot.value, psp)
        return mapOf("tile" to HomePage.sign(tile).name, "words" to tile.words, "games" to games.map { engine.signOf(it)?.name }.distinct().joinToString(), "Disko" to light.kind.name, "folder" to (facts.folder?.let { File(it).parentFile.parentFile.name } ?: "none"), "row" to EmulatorSettings.rows(facts).single { it.id == "saves" }.thing.let { if (it == EmulatorSettings.WAITING) it else "a folder" })
    }

    @Test
    fun `an emulator installed again and not opened yet waits for its first save at every place, however sure its old folder was, and its settings name no folder`() {
        for (left in listOf(true, false)) {
            val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
            try {
                server.games.removeAll { it.id == 24L }; server.saves.clear(); pspUnknown(); val byte = if (left) 3 else 13; val psp = pspHere(root, byte)
                // It was seen to save there itself.
                engine.atOpen(psp); pspSave(root, "old", byte + 1, ago = 20_000); repeat(2) { engine.sync() }; assertTrue(engine.live("ppsspp"))
                assertEquals(mapOf("tile" to "SYNCED", "words" to "All synced", "games" to "SYNCED", "Disko" to "SAFE", "folder" to "old", "row" to "a folder"), pspSays(psp))
                engine.installedAtForTest = { System.currentTimeMillis() - 1_000 }; engine.grantsForTest = { emptyList() }; if (!left) File(root, "old").deleteRecursively()
                repeat(3) { engine.sync(); assertEquals(mapOf("tile" to "WAITING", "words" to "Save once to start", "games" to "WAITING", "Disko" to "WAITING", "folder" to "none", "row" to EmulatorSettings.WAITING), pspSays(psp), "old folder left: $left") }
                assertNull(engine.needOf("ppsspp")); if (!left) assertFalse(File(root, "old/PSP").exists(), "a save was put into a folder that is gone")
            } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null }
        }
    }

    /** Six games of PPSSPP, each with a save of its own in the folder "old", all on the server, and seen to be saved in. The byte of each is its number and [plus]. */
    private val six = (1..6).associate { "ULUS1010$it" to 30L + it }
    private fun sixSave(root: File, where: String, code: String, byte: Int, ago: Long = 600_000) = File(root, "$where/PSP/SAVEDATA/${code}SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { byte.toByte() }); setLastModified(System.currentTimeMillis() - ago) }
    private fun sixHere(root: File): InstalledEmulator {
        val games = File(root, "ROMs")
        for ((code, id) in six) { server.games += FakeServer.Game(id, "psp", "Six $code"); server.gameData["Six $code"] = pspDisc(code); File(games, "psp/Six $code.iso").apply { parentFile.mkdirs(); writeBytes(pspDisc(code)) } }
        addGames(games.path); engine.library.refreshNow(); val psp = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(psp) }; pspUnknown(); engine.installedAtForTest = { 1_000 }
        shapes.getValue("ppsspp").first.forEach { File(root, "old/PSP/$it").mkdirs() }; engine.grantsForTest = { listOf(File(root, "old").path) }
        for ((code, id) in six) sixSave(root, "old", code, id.toInt()); assertEquals(File(root, "old/PSP/SAVEDATA"), foundAt("ppsspp")); repeat(2) { engine.sync() }
        assertEquals(6, server.saves.count { it.romId in six.values }, soFar()); return psp
    }
    /** What each of the six has in this folder: the byte its save is made of, or null for none. */
    private fun sixIn(root: File, where: String) = six.keys.map { code -> File(root, "$where/PSP/SAVEDATA/${code}SAVE000/DATA.BIN").takeIf { it.isFile }?.readBytes()?.first()?.toInt() }
    /** It is opened, a save is made in [where] while it is open, and it is left: what the app sees without Android's record of the folder. */
    private fun savedIn(root: File, where: String, code: String, byte: Int, psp: InstalledEmulator) {
        engine.changedForTest = { since -> root.walkTopDown().filter { it.isFile && it.lastModified() >= since }.associate { it.invariantSeparatorsPath.let { p -> if (p.startsWith("/")) p else "/$p" } to it.lastModified() } }
        engine.atOpen(psp); val opened = System.currentTimeMillis(); Thread.sleep(30); val file = sixSave(root, where, code, byte, ago = 0); Thread.sleep(30); engine.used("ppsspp", opened)
        Thread.sleep(2_600); repeat(4) { engine.sync(); Thread.sleep(100); until("it is quiet") { !engine.busy } }; assertTrue(file.isFile)
    }

    @Test
    fun `one save in the new folder of an emulator installed again says where all its saves are now, and none is called synced that is not there`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val psp = sixHere(root); savedIn(root, "old", "ULUS10101", 41, psp); assertTrue(engine.live("ppsspp"), soFar()); val old = sixIn(root, "old"); assertEquals(listOf(41, 32, 33, 34, 35, 36), old)
            // Installed again; the player picks another folder, and Android's record of it cannot be read. One game is saved in there.
            val now = System.currentTimeMillis() - 1_000; engine.installedAtForTest = { now }; engine.grantsForTest = null; engine.sync(); assertTrue(engine.unplaced("ppsspp"))
            shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }; savedIn(root, "new", "ULUS10102", 52, psp)
            // It differs from the server's: asked, and nothing of either is lost.
            assertEquals(File(root, "new/PSP/SAVEDATA").invariantSeparatorsPath, File(engine.given("ppsspp")!!).invariantSeparatorsPath, soFar()); assertFalse(engine.unplaced("ppsspp"))
            assertEquals(listOf(41, 52, 33, 34, 35, 36), sixIn(root, "new"), "the server's saves are not in the new folder: " + soFar()); assertEquals("ULUS10102", engine.snapshot.value.needUser.single().title.removePrefix("Six "))
            engine.choose(engine.snapshot.value.needUser.single(), Choice.MINE); repeat(2) { engine.sync() }
            assertEquals(listOf(41, 52, 33, 34, 35, 36), sixIn(root, "new")); assertEquals(old, sixIn(root, "old"), "the old folder was changed")
            assertEquals(mapOf("tile" to "SYNCED", "words" to "All synced", "games" to "SYNCED", "Disko" to "SAFE", "folder" to "new", "row" to "a folder"), pspSays(psp)); assertTrue(engine.gameHomes("ppsspp").isEmpty() && engine.homesOf("ppsspp").size == 1)
            // What changes in the old one is nobody's from now on.
            val sent = server.uploads; sixSave(root, "old", "ULUS10103", 99, ago = 20_000); repeat(2) { engine.sync() }; assertEquals(sent, server.uploads)
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null; engine.changedForTest = null }
    }

    @Test
    fun `an emulator installed again that saves in its old folder goes on there, and a place without its own folders around it stays that one game's`() {
        for (again in listOf(true, false)) {
            val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
            try {
                server.saves.clear(); server.games.removeAll { it.id in six.values }; val psp = sixHere(root); savedIn(root, "old", "ULUS10101", if (again) 61 else 62, psp)
                if (again) {
                    val now = System.currentTimeMillis() - 1_000; engine.installedAtForTest = { now }; engine.grantsForTest = null; repeat(2) { engine.sync() }; assertTrue(engine.unplaced("ppsspp"), "settled with no save since")
                    savedIn(root, "old", "ULUS10102", 63, psp); assertFalse(engine.unplaced("ppsspp"), soFar()); assertEquals("old", pspSays(psp).getValue("folder")); assertEquals("SYNCED", pspSays(psp).getValue("tile"))
                } else {
                    engine.grantsForTest = null; savedIn(root, "new", "ULUS10102", 64, psp)
                    assertEquals(listOf("old", "new"), engine.homesOf("ppsspp").map { File(it).parentFile.parentFile.name }); assertEquals("old", pspSays(psp).getValue("folder")); assertEquals(64, sixIn(root, "new")[1]); assertEquals(32, sixIn(root, "old")[1])
                }
            } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null; engine.changedForTest = null }
        }
    }

    @Test
    fun `a folder changed inside the emulator is followed whole by the first save there, and changing it back puts no older save or state over a newer one`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        fun state(where: String) = File(root, "$where/PSP/PPSSPP_STATE/ULUS10101_1.00_0.ppst")
        fun made(where: String, byte: Int, ago: Long) = state(where).apply { parentFile.mkdirs(); writeBytes(ByteArray(900) { byte.toByte() }); setLastModified(System.currentTimeMillis() - ago) }
        /** The state the server has of the first game, by the byte it is made of. */
        fun there() = server.states.values.filter { "\"rom_id\":31," in it }.map { one -> (1..9).firstOrNull { io.github.anakin06labs.pixelrelay.core.RommClient.md5(ByteArray(900) { _ -> it.toByte() }) in one } ?: 0 }
        fun quiet() { repeat(3) { engine.sync(); Thread.sleep(300); until("the states are looked at") { !engine.busy } } }
        try {
            val psp = sixHere(root); savedIn(root, "old", "ULUS10101", 71, psp); made("old", 5, 500_000); quiet(); assertEquals(5, there().last(), soFar()); engine.grantsForTest = null
            // Its memory stick is another folder now, in which it makes its folders at once. One game is saved in there.
            File(root, "new/PSP/PPSSPP_STATE").mkdirs()
            shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }; savedIn(root, "new", "ULUS10102", 72, psp)
            assertEquals("new", pspSays(psp).getValue("folder"), soFar()); assertEquals(listOf(71, 72, 33, 34, 35, 36), sixIn(root, "new"), soFar()); assertEquals(listOf(71, 32, 33, 34, 35, 36), sixIn(root, "old"))
            engine.choose(engine.snapshot.value.needUser.single(), Choice.MINE); quiet(); assertEquals("SYNCED", pspSays(psp).getValue("tile")); assertEquals(1, engine.homesOf("ppsspp").size)
            assertEquals(5, state("new").readBytes()[0].toInt(), "its save states did not come along"); made("new", 6, 100_000); quiet(); assertEquals(6, there().last())
            // And back again: what lies there is older than what the server has by now.
            savedIn(root, "old", "ULUS10103", 73, psp); assertEquals("old", pspSays(psp).getValue("folder"), soFar()); assertEquals(listOf(71, 72, 73, 34, 35, 36), sixIn(root, "old"), soFar())
            assertEquals("ULUS10103", engine.snapshot.value.needUser.single().title.removePrefix("Six ")); engine.choose(engine.snapshot.value.needUser.single(), Choice.MINE); quiet()
            fun newest(code: String) = server.saves.last { it.romId == six.getValue(code) }.data.count { one -> one == (if (code == "ULUS10102") 72 else 73).toByte() }
            assertTrue(newest("ULUS10102") > 250 && newest("ULUS10103") > 250, "an older save went over the newer one"); assertEquals(6, there().last(), "an older save state went over the newer one"); assertEquals(6, state("old").readBytes()[0].toInt())
            assertEquals("SYNCED", pspSays(psp).getValue("tile"), soFar()); assertEquals(listOf(71, 72, 33, 34, 35, 36), sixIn(root, "new"), "the folder that was left was changed")
            // An earlier version of the app had noted the other folder for the one game alone.
            sixSave(root, "new", "ULUS10104", 74, ago = 500); engine.store.setText("homes:ppsspp", File(root, "new/PSP/SAVEDATA").invariantSeparatorsPath); engine.sync(); assertEquals("new", pspSays(psp).getValue("folder")); assertEquals(1, engine.homesOf("ppsspp").size)
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null; engine.changedForTest = null }
    }

    /** PPSSPP writes its settings in the folder it uses, [ago] milliseconds ago. */
    private fun settingsIn(root: File, where: String, ago: Long) = File(root, "$where/PSP/SYSTEM/ppsspp.ini").apply { parentFile.mkdirs(); writeText("[General]"); setLastModified(System.currentTimeMillis() - ago) }

    @Test
    fun `a folder changed inside the emulator is followed before anything is saved there, by the settings it writes, and so is the change back`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val psp = sixHere(root); savedIn(root, "old", "ULUS10101", 71, psp); settingsIn(root, "old", 50_000); val uploads = server.uploads
            // Another, empty folder is picked: PPSSPP makes its folders there and writes its settings. It is opened again, and nothing was saved.
            shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }; settingsIn(root, "new", 5_000)
            engine.changedForTest = { emptyMap() }; engine.grantsForTest = { listOf(File(root, "old").path, File(root, "new").path) }; engine.atOpen(psp)
            assertEquals("new", pspSays(psp).getValue("folder"), soFar()); repeat(2) { engine.sync() }
            assertEquals(listOf(71, 32, 33, 34, 35, 36), sixIn(root, "new"), "the server's saves are not there: " + soFar()); assertEquals("SYNCED", pspSays(psp).getValue("tile")); assertTrue(engine.snapshot.value.needUser.isEmpty()); assertEquals(uploads, server.uploads)
            assertEquals(1, engine.homesOf("ppsspp").size); assertTrue(engine.activity.entries().take(6).none { "where it saved last" in it.second }, "said to have saved where it did not")
            // Played on there, and changed back: the old folder has the older save. Known as the emulator is left, before a game is started.
            savedIn(root, "new", "ULUS10102", 72, psp); assertEquals(listOf(71, 72, 33, 34, 35, 36), sixIn(root, "new")); assertEquals(listOf(71, 32, 33, 34, 35, 36), sixIn(root, "old")); Thread.sleep(2_200)
            engine.changedForTest = { emptyMap() }; val opened = System.currentTimeMillis(); engine.atOpen(psp); settingsIn(root, "old", 0); engine.used("ppsspp", opened, last = false); engine.ask("ppsspp"); engine.syncAsked()
            assertEquals("old", pspSays(psp).getValue("folder"), soFar()); repeat(2) { engine.sync() }
            assertEquals(listOf(71, 72, 33, 34, 35, 36), sixIn(root, "old"), "the older save stayed: " + soFar()); assertTrue(engine.snapshot.value.needUser.isEmpty()); assertEquals("SYNCED", pspSays(psp).getValue("tile"))
            // The watch of the folder that is not in use tells of a change there: that emulator alone is looked at, and Android is not asked.
            assertEquals(listOf(File(root, "new/PSP/SYSTEM").path), engine.watchedPlaces("ppsspp").map { File(it).path }); engine.grantsForTest = { error("asked") }
            Thread.sleep(2_200); settingsIn(root, "new", 0); engine.ask("ppsspp"); engine.syncAsked(); assertEquals("new", pspSays(psp).getValue("folder"), soFar())
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null; engine.changedForTest = null }
    }

    /** Every file of a folder, for seeing that nothing was written in it. */
    private fun all(folder: File) = folder.walkTopDown().filter { it.isFile }.associate { it.relativeTo(folder).invariantSeparatorsPath to it.readBytes().toList() }
    /** A copy of its folders the player keeps on the card, with one older save in it. */
    private fun copyOf(root: File): File { shapes.getValue("ppsspp").first.forEach { File(root, "keep/PSP/$it").mkdirs() }; sixSave(root, "keep", "ULUS10101", 11, ago = 9_000_000); settingsIn(root, "keep", 1_000); return File(root, "keep") }

    @Test
    fun `an emulator taken off together with its folder takes no other that lies on the card, writes in none, and goes on in the one that is picked`() {
        for (asked in listOf(true, false)) {
            val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root); server.games.removeAll { it.id in six.values }; server.saves.clear()
            try {
                val psp = sixHere(root); savedIn(root, "old", "ULUS10101", if (asked) 71 else 81, psp); engine.changedForTest = { emptyMap() }; val copy = copyOf(root); val was = all(copy)
                File(root, "old").deleteRecursively(); val now = System.currentTimeMillis() - 1_000; engine.installedAtForTest = { now }; engine.grantsForTest = if (asked) ({ emptyList() }) else null; engine.pairedForTest = null
                for (n in 1..3) { engine.atOpen(psp); engine.sync(); assertTrue(engine.unplaced("ppsspp"), "asked $asked: the mark was used up by a guess: " + soFar()); assertEquals("none", pspSays(psp).getValue("folder")); assertEquals("WAITING", pspSays(psp).getValue("tile")) }
                assertEquals(was, all(copy), "asked $asked: something was written into the player's copy")
                // Picked, or seen to save.
                shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }
                if (asked) { engine.grantsForTest = { listOf(File(root, "new").path) }; engine.atOpen(psp); repeat(2) { engine.sync() } } else savedIn(root, "new", "ULUS10102", 92, psp)
                assertFalse(engine.unplaced("ppsspp"), "asked $asked: " + soFar()); assertEquals("new", File(engine.given("ppsspp")!!).parentFile.parentFile.name); assertEquals(listOf(if (asked) 71 else 81, if (asked) 32 else 92, 33, 34, 35, 36), sixIn(root, "new"), soFar()); assertEquals(was, all(copy))
            } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null; engine.changedForTest = null }
        }
    }

    @Test
    fun `a picked folder that was renamed is followed by the saves in it, and a copy with an older save is not taken for it`() {
        var byte = 70; for (asked in listOf(true, false)) for (renamed in listOf(true, false)) {
            byte += 3; val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root); server.games.removeAll { it.id in six.values }; server.saves.clear()
            try {
                val psp = sixHere(root); savedIn(root, "old", "ULUS10101", byte, psp); if (!asked) { engine.grantsForTest = null; engine.pairedForTest = null }; engine.changedForTest = { emptyMap() }; val copy = copyOf(root); val was = all(copy)
                if (renamed) assertTrue(File(root, "old").renameTo(File(root, "mine"))) else File(root, "old").deleteRecursively()
                repeat(3) { engine.sync() }
                if (renamed) { assertEquals("mine", pspSays(psp).getValue("folder"), "asked $asked: " + soFar()); assertEquals("SYNCED", pspSays(psp).getValue("tile")) } else { assertFalse(engine.given("ppsspp")!!.contains("keep"), "asked $asked: " + soFar()); assertFalse(pspSays(psp).getValue("tile") == "SYNCED") }
                assertEquals(was, all(copy), "asked $asked: something was written into the player's copy")
                // Its next save says where it is, and all of its saves go there.
                if (!asked && !renamed) {
                    shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }; savedIn(root, "new", "ULUS10102", 95, psp)
                    assertEquals("new", File(engine.given("ppsspp")!!).parentFile.parentFile.name, soFar()); assertEquals(listOf(byte, 95, 33, 34, 35, 36), sixIn(root, "new"), soFar()); assertEquals(was, all(copy))
                }
            } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null; engine.changedForTest = null }
        }
    }

    @Test
    fun `at a first setup a folder that Android does not name is not taken for an emulator's, whatever is in it`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val games = File(root, "ROMs"); for ((code, id) in six) { server.games += FakeServer.Game(id, "psp", "Six $code"); server.gameData["Six $code"] = pspDisc(code); File(games, "psp/Six $code.iso").apply { parentFile.mkdirs(); writeBytes(pspDisc(code)) } }
            addGames(games.path); engine.library.refreshNow(); val psp = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(psp) }; engine.installedAtForTest = { 1_000 }
            // Beside the games as well, where its saves are looked for.
            shapes.getValue("ppsspp").first.forEach { File(games, "kept/PSP/$it").mkdirs() }; val beside = File(games, "kept/PSP/SAVEDATA/ULUS10101SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { 9 }) }; val copy = copyOf(root); val was = all(copy)
            engine.grantsForTest = { emptyList() }; repeat(3) { engine.atOpen(psp); engine.madeItsFolders("ppsspp"); engine.sync() }
            assertFalse(engine.chosen("ppsspp"), soFar()); assertEquals(0, server.saves.count { it.romId in six.values }); assertEquals(was, all(copy)); assertTrue(beside.isFile)
            shapes.getValue("ppsspp").first.forEach { File(root, "new/PSP/$it").mkdirs() }; engine.grantsForTest = { listOf(File(root, "new").path) }; engine.madeItsFolders("ppsspp"); repeat(2) { engine.sync() }
            assertEquals("new", File(engine.given("ppsspp")!!).parentFile.parentFile.name, soFar()); assertEquals(was, all(copy))
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null }
    }

    @Test
    fun `Azahar's folder is told by the log it makes at every start, not by its settings`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        fun wrote(where: String, file: String, ago: Long) = File(root, "$where/$file").apply { parentFile.mkdirs(); writeText("x"); setLastModified(System.currentTimeMillis() - ago) }
        try {
            for (one in listOf("a", "b")) for (dir in listOf("sdmc", "nand", "config")) File(root, "$one/$dir").mkdirs()
            Engine.installedForTest = { listOf(app("azahar", "Azahar")) }; engine.installedAtForTest = { 1_000 }; engine.give("azahar", File(root, "a/sdmc").path, "Azahar", byHand = false); engine.grantsForTest = { listOf(File(root, "a").path, File(root, "b").path) }
            fun uses() = File(engine.given("azahar")!!).parentFile.name
            // Its settings are written when one is changed: they are no sign of where it is.
            wrote("a", "log/azahar_log.txt", 60_000); wrote("a", "config/config.ini", 60_000); wrote("b", "config/config.ini", 1_000); engine.sync(); assertEquals("a", uses())
            wrote("b", "log/azahar_log.txt", 20_000); engine.sync(); assertEquals("b", uses(), soFar())
            wrote("a", "log/azahar_log.txt", 1_000); engine.sync(); assertEquals("a", uses(), soFar())
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null }
    }

    @Test
    fun `which folder an emulator uses is not decided by a copy the player made, by dates that are alike or missing, by this app's own writing, or against a save made since`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        try {
            val psp = sixHere(root); savedIn(root, "old", "ULUS10101", 71, psp); engine.changedForTest = { emptyMap() }; for (one in listOf("new", "copy")) shapes.getValue("ppsspp").first.forEach { File(root, "$one/PSP/$it").mkdirs() }
            val both = listOf(File(root, "old").path, File(root, "new").path); fun stays(why: String) { engine.atOpen(psp); engine.sync(); assertEquals("old", pspSays(psp).getValue("folder"), "$why: " + soFar()) }
            engine.grantsForTest = { both }; settingsIn(root, "old", 50_000); stays("the new one has no settings yet")
            settingsIn(root, "copy", 0); settingsIn(root, "new", 60_000); stays("a copy nobody picked is newer")
            val at = System.currentTimeMillis() / 2_000 * 2_000 - 40_000; settingsIn(root, "old", 0).setLastModified(at); settingsIn(root, "new", 0).setLastModified(at + 2_000); stays("dates that a card cannot tell apart")
            settingsIn(root, "new", 3_000).let { io.github.anakin06labs.pixelrelay.core.OwnWrites.note(File(root, "new").path + "/PSP/SYSTEM/ppsspp.ini", it.lastModified()) }; stays("this app wrote it")
            settingsIn(root, "new", 30_000); sixSave(root, "old", "ULUS10103", 73, ago = 10_000); stays("a save was made in the old one since")
            engine.grantsForTest = null; engine.pairedForTest = null; settingsIn(root, "new", 0); stays("Android cannot be asked")
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null; engine.changedForTest = null }
    }

    @Test
    fun `an emulator lives where its own folders lie around the saves, by what is there, and a saves folder alone says nothing of its others`() {
        val top = Files.createTempDirectory("lives").toFile(); fun at(path: String, vararg beside: String) = File(top, path).also { it.mkdirs(); for (one in beside) File(it.parentFile, one).mkdirs() }.path
        fun lives(id: String, path: String) = FirstRun.of(id)?.around(path) != null
        assertTrue(lives("ppsspp", at("any name/SAVEDATA", "SYSTEM"))); assertFalse(lives("ppsspp", at("copies/SAVEDATA"))); assertFalse(lives("ppsspp", at("loose")))
        assertTrue(lives("azahar", at("3ds/sdmc", "nand", "config"))); assertFalse(lives("azahar", at("else/sdmc", "nand")))
        File(top, "wii/GC").mkdirs(); assertTrue(lives("dolphin", File(top, "wii").path)); assertFalse(lives("dolphin", at("cards")))
        // These two make nothing but the saves folder, which any place could have; the others have no such folders or save beside their games.
        for (id in listOf("pokedaisy", "peanuts", "gopher64", "melonds")) assertFalse(lives(id, at("$id/saves")), id)
    }

    /** What the player picks for PPSSPP, and where its saves are then: it makes "PSP" in the folder picked, unless that is called so itself. */
    private val picked = listOf("card/Emulation" to "card/Emulation/PSP", "card/PSP" to "card/PSP", "card/psp" to "card/psp")

    @Test
    fun `an emulator is found where it makes its folders in the one the player picked, whether it was installed again or is new, and whatever lies beside`() {
        for ((given, base) in picked) for (mixed in listOf(false, true)) for (again in listOf(true, false)) {
            val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root); val case = "$given, mixed $mixed, again $again"
            try {
                server.games.removeAll { it.id == 24L }; server.saves.clear(); pspUnknown()
                if (again) { pspHere(root, 3); engine.installedAtForTest = { 2_000 } } else { Engine.installedForTest = { listOf(app("ppsspp", "PPSSPP")) }; anew("ppsspp") }
                // Picked, and the emulator has made nothing in it yet: nothing is known.
                File(root, given).mkdirs(); engine.grantsForTest = { listOf(File(root, given).path) }; engine.sync()
                assertTrue(engine.given("ppsspp").orEmpty().let { it.isEmpty() || "old" in it }, "$case: ${engine.given("ppsspp")}"); if (again) assertFalse(engine.calledSynced(pspStatus()), case)
                val signs = shapes.getValue("ppsspp").first; signs.forEach { File(root, "$base/$it").mkdirs() }
                // Another copy: folders of the same names right in the picked one, or a further "PSP" inside. The emulator uses neither.
                if (mixed) signs.forEach { File(root, (if (base == given) "$given/PSP/" else "$given/") + it).mkdirs() }
                if (again) { engine.sync(); repeat(2) { engine.sync() } } else foundAt("ppsspp")
                assertEquals(File(root, "$base/SAVEDATA").invariantSeparatorsPath, engine.given("ppsspp")?.let { File(it).invariantSeparatorsPath }, case)
                assertEquals("ppsspp", engine.ownerOf(File(root, "$base/SAVEDATA").path), case); if (base != given) assertNull(engine.ownerOf(File(root, "$given/other").path), case)
                if (again) { assertTrue(File(root, "$base/SAVEDATA/ULUS10025SAVE000/DATA.BIN").isFile, "$case: the server's save is not there: " + soFar()); assertTrue(engine.calledSynced(pspStatus()), case) }
            } finally { Storage.rootsForTest = null; engine.grantsForTest = null; engine.installedAtForTest = null }
        }
    }

    @Test
    fun `where an emulator's folders lie in a picked one is said once for each, and the others use the picked one itself`() {
        fun home(id: String, picked: String) = FirstRun.of(id)!!.homeIn(picked)
        for ((given, base) in picked) { assertEquals("/$base", home("ppsspp", "/$given")); assertEquals("/$given", home("azahar", "/$given")) }
        val engineCode = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Engine.kt").readText()
        assertFalse(Regex("grantedTo\\([^)]*\\)+\\.filter").containsMatchIn(engineCode), "a picked folder is judged in a second place")
    }

    @Test
    fun `RetroArch and an emulator that saves in its own app storage are not looked for afresh when they are installed again`() {
        synced(onTop = false); Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch"), app("pokedaisy", "PokeDaisy")) }
        val own = Files.createTempDirectory("poke").toFile(); engine.give("pokedaisy", own.path, "PokeDaisy", byHand = false); engine.store.setFlag("live:pokedaisy", true)
        engine.installedAtForTest = { 1_000 }; engine.sync(); val folder = engine.given(Engine.RETROARCH)
        engine.installedAtForTest = { 2_000 }; engine.grantsForTest = { listOf("/somewhere/else") }
        try { engine.sync(); assertEquals(folder, engine.given(Engine.RETROARCH)); assertEquals(own.path, engine.given("pokedaisy")); assertTrue(engine.trusted("pokedaisy")); assertFalse(engine.madeItsFolders("pokedaisy")) }
        finally { engine.grantsForTest = null; engine.installedAtForTest = null }
    }

    @Test
    fun `while setup is open nothing goes up before its Sync is pressed, also when it is run again with another server, and a device that was synced goes on`() {
        save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        // As after "Erase everything", or on a new device: connected, and the last page still offers "Sync".
        engine.store.setupDone = false; engine.store.setText(SetupSession.SYNCED_WITH, "")
        engine.syncAsked(); engine.sync(); engine.sync("turned on"); engine.syncStatesSoon(); Thread.sleep(200); until("it is quiet") { !engine.busy }
        assertEquals(0, server.uploads, "a save went up before Sync was pressed")
        engine.sync(Engine.FIRST_SYNC); assertEquals(1, server.uploads); engine.store.setText(SetupSession.SYNCED_WITH, engine.store.serverUrl!!)
        // Setup is run again on this device, with the same server, and left open: its saves go on.
        val anew = Engine.forTest(app); play(File(saves, "mGBA/Game.srm")); anew.sync(); assertEquals(2, server.uploads, "a synced device stopped syncing while setup was open"); engine = anew
        // Another server: that one waits for its own "Sync".
        server.saves.clear(); engine.connect("http://other.test", "token", "device-a"); play(File(saves, "mGBA/Game.srm")); val sent = server.uploads; engine.sync(); assertEquals(sent, server.uploads); engine.store.setupDone = true; engine.sync(); assertTrue(server.uploads > sent, soFar())
    }

    @Test
    fun `an emulator's card says nothing is synced from the moment a save is written until the look that saw to it, nor while a save is on its way`() {
        val file = synced(onTop = false); fun tile() = engine.tiles().single { it.id == Engine.RETROARCH }
        assertEquals(Engine.Mark.SYNCED, tile().mark)
        Thread.sleep(5); play(file); engine.wrote(Engine.RETROARCH); assertTrue(tile().let { it.mark == Engine.Mark.GOING && it.words != "All synced" }, "it says ${tile().words} of a save that nobody has looked at")
        // While that save goes up, and for no other emulator.
        val during = java.util.concurrent.CopyOnWriteArrayList<Engine.Tile>(); server.trouble = { if (it.startsWith("POST /api/saves")) during += tile(); null }
        Thread.sleep(2_200); engine.sync(); server.trouble = { null }; assertTrue(during.isNotEmpty() && during.none { it.mark == Engine.Mark.SYNCED }, during.toString()); assertEquals("Syncing", during.first().words)
        assertEquals(Engine.Mark.SYNCED, tile().mark, soFar())
    }

    @Test
    fun `back at an emulator's own list after a game, the game just left is not named any more, and its last saves are listed again`() {
        synced(onTop = true); val top = Files.createTempDirectory("games").toFile()
        fun gameFor(id: String): String {
            val file = File(top, mapOf("nethersx2" to "ps2/Own $id.iso", "peanuts" to "switch/Own $id.nsp", "gopher64" to "n64/Own $id.z64", "melonds" to "nds/Own $id.nds", "azahar" to "3ds/Own $id.3ds", "dolphin" to "ngc/Own $id.iso").getOrDefault(id, "gba/Own $id.gba"))
            file.apply { parentFile.mkdirs(); writeBytes(contents(id)) }; addGames(top.path); engine.library.refreshNow(); return engine.library.flow.value.games.first { it.title == "Own $id" }.key
        }
        try {
            for ((id, screens) in mapOf("nethersx2" to ("x.MainActivity" to "x.EmulationActivity"), "pokedaisy" to ("x.LibraryActivity" to "x.PokeDaisyActivity"), "peanuts" to ("x.MainActivity" to "x.GameActivity"), "gopher64" to ("x.SlintActivity" to "x.N64Activity"),
                "melonds" to ("x.RomListActivity" to "x.EmulatorActivity"), "azahar" to ("x.MainActivity" to "x.EmulationActivity"), "dolphin" to ("x.TvMainActivity" to "x.EmulationActivity"))) {
                val game = gameFor(id); var screen = screens.first; Foreground.screenForTest = { screen }; engine.runOfForTest = { "run of $id" }; val open = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", id, null)
                engine.atOpen(open, System.currentTimeMillis() - 30_000); screen = screens.second; engine.play.saved(game, System.currentTimeMillis() - 20_000); assertEquals(game, engine.playing(id), "$id: the game being played is not known")
                // "Exit Game": the same run of the emulator, over its own list.
                screen = screens.first; assertNull(engine.playing(id), "$id: the game just left is still named"); assertTrue(engine.atItsMenu(id), "$id: its last saves are not listed"); assertNull(engine.diskoFacts(open, engine.light(open)).game, id)
                // Another opening of it: at its menu from the start.
                engine.runOfForTest = { "another run of $id" }; engine.atOpen(open, System.currentTimeMillis()); assertTrue(engine.atItsMenu(id), id)
            }
        } finally { Foreground.screenForTest = null; engine.runOfForTest = null }
    }

    @Test
    fun `after this app itself has started RetroArch again the game that was closed is not named, until one is started`() {
        val file = synced(onTop = true); val open = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null); roms("Game"); val game = engine.library.flow.value.games.first { it.title == "Game" }
        val list = File(Files.createTempDirectory("ra").toFile(), "content_history.lpl"); RetroArchRecord.listForTest = list; list.writeText("{\"items\":[{\"path\":\"${game.local!!.path.replace('\\', '/')}\",\"core_name\":\"mGBA\"}]}")
        var run: String? = null; var runs = 0; Foreground.frontForTest = { if (run == null) "home" else retroArchApp }
        // As Android's record was read on a handheld: this app's own start stands there as one by another app.
        engine.howForTest = { Opened.How(true, null) }; engine.runOfForTest = { run }; engine.stopForTest = { run = null }
        // What another test opened a moment ago is not this one's.
        Opened.wasUs(retroArchApp)
        fun opens() { run = "run ${++runs}" }
        /** RetroArch has been open for so long that its list would have been written by now. */
        fun longOpen() { engine.atOpen(open, System.currentTimeMillis() - 9_000); engine.play.clear(); engine.askWhatRuns() }
        fun named() = engine.diskoFacts(open, engine.light(open)).game?.name
        try {
            list.setLastModified(System.currentTimeMillis() - 3_600_000)
            opens(); longOpen(); assertEquals(game.key, engine.playing(Engine.RETROARCH), "started by a front end with the game at the top of the list: that is known as before")
            server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { (it * 7 % 250 + 1).toByte() }); engine.sync(); assertEquals(GameState.WAITING_FOR_EMULATOR, statesOf()["Game"])
            assertTrue(engine.restartToLoad(open)); assertEquals(server.saves.last { it.romId == 5L }.data.toList(), file.readBytes().toList())
            opens(); longOpen(); assertNull(engine.playing(Engine.RETROARCH), engine.toldFrom(Engine.RETROARCH)); assertNull(named()); assertTrue(engine.atItsMenu(Engine.RETROARCH))
            // Another app came up and he is back: it is the same run, and still at its menu.
            longOpen(); assertNull(engine.playing(Engine.RETROARCH), "come back to: " + engine.toldFrom(Engine.RETROARCH))
            // A game that is started there is named.
            engine.play.opened(game.key, System.currentTimeMillis()); Thread.sleep(1_600); assertEquals("Game", named())
            // Closed, and started by a front end with that game: known again.
            opens(); longOpen(); assertEquals(game.key, engine.playing(Engine.RETROARCH), "a front end's start is not told any more")
        } finally { engine.stopForTest = null; RetroArchRecord.listForTest = null; engine.howForTest = null; engine.runOfForTest = null }
    }

    @Test
    fun `in RetroArch's own menu the game that was closed is not named any more, and a game that runs is`() {
        synced(onTop = true); val apart = Files.createTempDirectory("ra").toFile(); val list = File(apart, "content_history.lpl"); RetroArchRecord.listForTest = list
        val open = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null); val game = engine.library.flow.value.games.first { it.title == "Game" }
        fun starts(at: Long) { list.writeText("{\"items\":[{\"path\":\"${game.local!!.path.replace('\\', '/')}\",\"core_name\":\"mGBA\"}]}"); list.setLastModified(at) }
        fun closes(name: String, at: Long) = File(apart, "logs/mGBA/$name.lrtl").apply { parentFile.mkdirs(); writeText("{}"); setLastModified(at) }
        fun named() = engine.diskoFacts(open, engine.light(open)).let { it.game?.name to it.synced.map { one -> one.name } }
        val again = Engine.CLOSED_AGAIN
        try {
            Engine.CLOSED_AGAIN = -1; engine.runOfForTest = { "1" }; val now = System.currentTimeMillis()
            // Another game was closed an hour ago: that says nothing of the one started now.
            closes("Third", now - 3_600_000); engine.atOpen(open, now - 60_000); starts(now - 50_000); engine.askWhatRuns(); assertEquals(game.key, engine.playing(Engine.RETROARCH)); engine.noteRunning()
            closes("Game", now - 50_500); engine.askWhatRuns(); assertEquals(game.key, engine.playing(Engine.RETROARCH), "the game before it was closed as this one was started")
            // "Close Content": it saves as it closes. The last saves of the emulator stand there, as at any other emulator's menu.
            closes("Game", now - 30_000); engine.play.saved(game.key, now - 29_500); engine.askWhatRuns(); assertNull(engine.playing(Engine.RETROARCH)); assertTrue(engine.atItsMenu(Engine.RETROARCH)); named().let { (one, saves) -> assertNull(one); assertTrue("Game" in saves, saves.toString()) }
            // The same game again: RetroArch leaves its list as it is, and opens the game's file.
            engine.play.opened(game.key, now - 20_000); engine.askWhatRuns(); assertEquals(game.key, engine.playing(Engine.RETROARCH)); engine.noteRunning()
            // This app was stopped and started again in the middle of it.
            engine = Engine.forTest(app); until("the library is read") { !engine.library.flow.value.loading }; engine.runOfForTest = { "1" }; engine.atOpen(open); engine.askWhatRuns(); assertEquals(game.key, engine.playing(Engine.RETROARCH), "it runs on, and was closed before that")
            // RetroArch was closed, and opened again from the home screen; then by a front end with that game.
            closes("Game", System.currentTimeMillis() + 5_000); engine.runOfForTest = { "2" }; engine.howForTest = { Opened.How(false, null) }; engine.atOpen(open, System.currentTimeMillis() + 10_000); engine.askWhatRuns(); assertNull(engine.playing(Engine.RETROARCH)); assertTrue(engine.atItsMenu(Engine.RETROARCH))
            closes("Game", System.currentTimeMillis() - 60_000); engine.runOfForTest = { "3" }; engine.howForTest = { Opened.How(true, null) }; engine.atOpen(open, System.currentTimeMillis() - 20_000); engine.askWhatRuns(); assertEquals(game.key, engine.playing(Engine.RETROARCH)); assertTrue(engine.onGameScreen(Engine.RETROARCH))
            // Closed there too: it is at its menu, though a front end opened it.
            closes("Game", System.currentTimeMillis() + 5_000); engine.askWhatRuns(); assertNull(engine.playing(Engine.RETROARCH)); assertFalse(engine.onGameScreen(Engine.RETROARCH)); assertTrue(engine.atItsMenu(Engine.RETROARCH))
        } finally { Engine.CLOSED_AGAIN = again; engine.runOfForTest = null; engine.howForTest = null }
    }

    @Test
    fun `a game started while the emulator still looks through its list is named, and one that nothing names is looked for again`() {
        synced(onTop = true); val top = Files.createTempDirectory("discs").toFile(); for (n in 0..4) File(top, "ps2/Disc $n.iso").apply { parentFile.mkdirs(); writeBytes(contents("Disc $n")) }
        addGames(top.path); engine.library.refreshNow(); val open = InstalledEmulator(Emulators.known.first { it.id == "nethersx2" }, "app.nethersx2", "NetherSX2", null)
        val now = System.currentTimeMillis(); var screen = "x.MainActivity"; val root = Files.createTempDirectory("storage").toFile()
        try {
            Foreground.screenForTest = { screen }; Foreground.screenSinceForTest = { now - 40_000 }; engine.runOfForTest = { "a run" }; engine.howForTest = { null }; Storage.rootsForTest = listOf(root)
            engine.atOpen(open, now - 49_000)
            for (n in 0..45) { engine.play.opened("ps2/Disc ${n % 5}.iso", now - 48_000 + n * 200L); engine.play.closed("ps2/Disc ${n % 5}.iso", now - 47_950 + n * 200L) }
            screen = "x.EmulationActivity"; engine.askWhatRuns(); assertNull(engine.playing("nethersx2"), "a game was guessed from a list")
            assertTrue(engine.onGameScreen("nethersx2")); assertFalse(engine.atItsMenu("nethersx2"))
            engine.play.opened("ps2/Disc 3.iso", now - 38_900); engine.askWhatRuns(); assertEquals("ps2/Disc 3.iso", engine.playing("nethersx2"))
            // Nothing names it: its folder is looked for as the game is found to run, and again later, less often each time. Nothing is named meanwhile.
            engine.runOfForTest = { "another run" }; engine.unknownPause = 300; engine.atOpen(open, System.currentTimeMillis() - 20_000); engine.play.clear(); Foreground.screenSinceForTest = { System.currentTimeMillis() - 10_000 }
            var looks = 0; var last = 0L; fun ask() { engine.askWhatRuns(); if (engine.lookedForFoldersAt != last) { last = engine.lookedForFoldersAt; looks++ } }
            last = engine.lookedForFoldersAt; Thread.sleep(5); ask(); assertEquals(1, looks); repeat(5) { ask() }; assertEquals(1, looks, "asked every time")
            File(root, "Other/ps2/Late.iso").apply { parentFile.mkdirs(); writeBytes(ByteArray(900) { 3 }) }
            until("it is looked for again") { ask(); engine.library.linkedRoots.any { it.name == "Other" } }; val until = System.currentTimeMillis() + 2_500; while (System.currentTimeMillis() < until) { ask(); Thread.sleep(20) }
            assertTrue(looks in 3..5, "asked $looks times"); assertNull(engine.playing("nethersx2"))
        } finally { Foreground.screenForTest = null; Foreground.screenSinceForTest = null; Storage.rootsForTest = null; engine.runOfForTest = null; engine.howForTest = null }
    }

    @Test
    fun `a game that is renamed on the server while it waits in the queue keeps its place, what has come of it and its failure`() {
        for (newNumber in listOf(false, true)) for (failed in listOf(false, true)) {
            val whole = farGame(5_000); server.cutAfter = 2_000; val was = server.games.first { it.name == "Far" }
            engine.library.download(listOf(engine.library.flow.value.games.first { it.title == "Far" })); until("it was cut off") { engine.library.flow.value.active.isEmpty() && engine.library.comingDown().isNotEmpty() }
            val part = File(engine.library.comingDown().values.single()); assertEquals(2_000, part.length())
            if (failed) { val key = engine.library.comingDown().keys.single(); engine.library.failForTest(key, "Failed") }
            // The same file under another name; a server that was scanned anew may give it another number too.
            server.games.remove(was); server.games += FakeServer.Game(if (newNumber) was.id + 500 else was.id, was.system, "Quite another name", "Quite another name.gba"); server.gameData["Quite another name"] = whole; engine.library.refreshNow()
            assertEquals(listOf("gba/Quite another name.gba"), engine.library.comingDown().keys.toList(), soFar()); assertEquals(2_000, File(engine.library.comingDown().values.single()).length(), "what had come of it is gone")
            if (failed) assertEquals(listOf("gba/Quite another name.gba" to "Failed"), engine.library.flow.value.failed.map { it.key to it.error })
            server.cutAfter = -1; val asked = server.askedFrom.size; engine.library.goNow("gba/Quite another name.gba")
            until("it is here") { engine.library.flow.value.games.any { it.title == "Quite another name" && it.here } }; assertEquals(listOf(2_000L), server.askedFrom.drop(asked), "it was fetched from the start")
            val here = File(engine.library.flow.value.games.first { it.title == "Quite another name" }.local!!.path); assertTrue(here.readBytes().contentEquals(whole)); assertTrue(engine.library.comingDown().isEmpty())
            until("the queue is quiet") { engine.library.flow.value.active.isEmpty() && !engine.busy }; here.delete(); server.games.removeAll { it.name == "Quite another name" }; engine.library.refreshNow()
        }
    }

    @Test
    fun `another server connected in setup waits for Sync there, one connected from Settings does not, and nothing else in the app undoes setup`() {
        save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync(); assertEquals(1, server.uploads)
        // Set up before the app kept which server its first sync went through with: it goes on, whatever page is open.
        assertTrue(engine.store.setupDone && engine.store.text(SetupSession.SYNCED_WITH).isNullOrEmpty()); assertFalse(engine.waitsForFirstSync)
        // From Settings: there is no "Sync" to wait for.
        server.saves.clear(); engine.disconnect(); engine.connect("http://second.test", "token", "device-a"); assertTrue(engine.store.setupDone); assertFalse(engine.waitsForFirstSync)
        play(File(saves, "mGBA/Game.srm")); var sent = server.uploads; engine.sync(); assertTrue(server.uploads > sent, soFar())
        // In setup: the device is new to it, also after the app was closed, until "Sync" is pressed.
        server.saves.clear(); engine.disconnect(); engine.connect("http://third.test", "token", "device-a", inSetup = true); assertFalse(engine.store.setupDone)
        play(File(saves, "mGBA/Game.srm")); sent = server.uploads; engine.sync(); val anew = Engine.forTest(app); anew.sync(); assertEquals(sent, server.uploads, "a save went up before Sync was pressed"); engine = anew
        engine.sync(Engine.FIRST_SYNC); assertTrue(server.uploads > sent, soFar()); engine.store.setText(SetupSession.SYNCED_WITH, "http://third.test"); engine.store.setupDone = true
        // The same server again in setup: nothing is new.
        engine.disconnect(); engine.connect("http://third.test", "token", "device-a", inSetup = true); assertTrue(engine.store.setupDone)
        // No page and no press undoes it: only connecting another server in setup does.
        val undone = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app").listFiles()!!.flatMap { file -> file.readLines().filter { "setupDone = false" in it }.map { file.name to it.trim() } }
        assertEquals(1, undone.size, undone.toString()); assertTrue(undone.single().let { (name, line) -> name == "Engine.kt" && line.startsWith("if (inSetup &&") }, undone.toString())
    }

    @Test
    fun `a cover kept from one server is not shown for the game that has its number on the next`() {
        rom("gba/Game.gba"); addGames(roms.path); engine.library.refreshNow()
        val kept = File(app.cacheDir, "covers/5").apply { parentFile.mkdirs(); writeBytes(ByteArray(9) { 1 }) }
        engine.connect("http://server.test", "token", "device-a"); assertTrue(kept.isFile, "the same server again took its covers away")
        engine.connect("http://other.test", "token", "device-a"); assertFalse(kept.exists(), "the other server's game 5 would have this cover")
    }

    // ---- PR-MATCH-2: which game a line of RetroArch's list is about ----

    /** RetroArch's own list, the newest first, as it writes it: the whole path of each game's file, and the core. */
    private fun retroArchPlayed(vararg lines: Pair<File, String>) {
        RetroArchRecord.listForTest = File(Files.createTempDirectory("ra-list").toFile(), "content_history.lpl").apply {
            writeText("{\"items\":[" + lines.joinToString(",") { (file, core) -> "{\"path\":\"${file.invariantSeparatorsPath}\",\"label\":\"\",\"core_path\":\"/cores/x.so\",\"core_name\":\"System ($core)\"}" } + "]}")
        }
    }

    @Test
    fun `two games of one name that one core plays keep a save each, whichever was played last, and each save arrives with its own game`() {
        val old = 61L; val advance = 62L
        for ((id, system) in listOf(old to "gb", advance to "gba")) server.games += FakeServer.Game(id, system, "Tetris")
        val here = listOf("gb/Tetris.gb" to 11, "gba/Tetris.gba" to 12).map { (path, byte) -> File(roms, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { byte.toByte() }) } }
        server.sameHere = { system, name -> here.firstOrNull { it.parentFile.name == system && it.nameWithoutExtension == name }?.readBytes() }
        addGames(roms.path); engine.library.refreshNow(); assertEquals(2, engine.library.flow.value.games.count { it.title == "Tetris" && it.here && it.onServer }, "the games are not both known")
        val settings = File(folder("ra"), "retroarch.cfg").apply { writeText("savefile_directory = \"${saves.invariantSeparatorsPath}\"\nsort_savefiles_enable = \"false\"\nsort_savefiles_by_content_enable = \"true\"") }; RetroArchRecord.settingsForTest = settings
        try {
            engine.give(Engine.RETROARCH, saves.path, "RetroArch", byHand = false)
            val mine = save(saves, "gb/Tetris.srm", 3); val other = save(saves, "gba/Tetris.srm", 5); val before = listOf(mine.readBytes(), other.readBytes())
            // The one for the Advance was played last. RetroArch sorts by the folder a game is in, and runs both with one core.
            retroArchPlayed(here[1] to "mGBA", here[0] to "mGBA"); repeat(3) { engine.sync() }
            fun there(id: Long) = server.saves.last { it.romId == id }.data
            assertTrue(there(old).contentEquals(before[0]) && there(advance).contentEquals(before[1]), "a save went to the other game: " + soFar())
            assertTrue(mine.readBytes().contentEquals(before[0]) && other.readBytes().contentEquals(before[1]), "a save was copied into the other game's folder")
            // Each goes on, whichever stands on top of the list, and nothing of the other changes.
            for ((file, id) in listOf(mine to old, other to advance)) { play(file); retroArchPlayed(here[0] to "mGBA", here[1] to "mGBA"); repeat(2) { engine.sync() }; assertTrue(there(id).contentEquals(file.readBytes()), soFar()) }
            // Gone here, each comes back into its own folder.
            val now = listOf(mine.readBytes(), other.readBytes()); for (order in listOf(here, here.reversed())) {
                mine.delete(); other.delete(); retroArchPlayed(order[0] to "mGBA", order[1] to "mGBA"); repeat(2) { engine.sync() }
                assertTrue(mine.isFile && other.isFile, "a save did not come back: " + soFar()); assertTrue(mine.readBytes().contentEquals(now[0]) && other.readBytes().contentEquals(now[1]), "a save came back into the other game's folder")
            }
        } finally { RetroArchRecord.settingsForTest = null }
    }

    // ---- PR-MATCH-5: an emulator that is not installed ----

    /** What Android says of each app in these tests; what is not named is not installed. */
    private val apps = mutableMapOf<String, Boolean?>()
    private fun packagesOf(id: String) = Emulators.known.first { it.id == id }.packages
    private fun install(id: String, there: Boolean?) = packagesOf(id).forEachIndexed { at, one -> apps[one] = if (at == 0) there else if (there == null) null else false }
    private val pokeFile get() = File(saves, "poke/saves/Game.sav")
    /** One game saved in two emulators, both synced: RetroArch and PokeDaisy. */
    private fun twoEmulators() {
        engine.presentForTest = { apps[it] }; for (id in listOf(Engine.RETROARCH, "pokedaisy")) install(id, true)
        Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch"), app("pokedaisy", "PokeDaisy")).filter { apps[packagesOf(it.emulator.id).first()] == true } }
        save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch", byHand = false); engine.store.setFlag("live:retroarch", true)
        pokeFile.apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 77 }); setLastModified(System.currentTimeMillis() - 6_000_000) }
        engine.give("pokedaisy", pokeFile.parent, "PokeDaisy", byHand = false); engine.store.setFlag("live:pokedaisy", true)
        lookNow(); assertEquals(1, ofPoke().size, soFar()); assertTrue(engine.calledSynced(ofPoke().single()), soFar()); assertTrue(server.saves.any { it.romId == 5L && "pokedaisy" in it.slot })
    }
    private fun lookNow() { engine.sync(); Thread.sleep(100); until("the states are looked at") { !engine.busy } }
    private fun ofPoke() = engine.snapshot.value.statuses.filter { it.source == "pokedaisy" }
    private fun ofRetroArch() = engine.snapshot.value.statuses.filter { it.source == null }.map { listOf(it.key, it.state, it.path) }
    /** Android says that it was taken off: known at once. */
    private fun uninstall(id: String) { install(id, false); assertTrue(engine.removed(packagesOf(id).first())) }

    @Test
    fun `an emulator is gone only when Android has said so twice some time apart, or says that it was removed`() {
        twoEmulators(); val now = System.currentTimeMillis(); val poke = "pokedaisy"
        // Android does not answer: nothing is concluded, however often it is asked.
        install(poke, null); for (at in 0..10) engine.whoIsHere(now + at * 60_000L); assertFalse(engine.gone(poke))
        // Missing for the moment of an update.
        install(poke, false); engine.whoIsHere(now + 700_000); assertFalse(engine.gone(poke)); install(poke, true); engine.whoIsHere(now + 705_000); install(poke, false); engine.whoIsHere(now + 780_000); assertFalse(engine.gone(poke), "two gaps with it there between them were taken for one")
        // No answer between two looks breaks the count as well.
        install(poke, null); engine.whoIsHere(now + 800_000); install(poke, false); engine.whoIsHere(now + 850_000); assertFalse(engine.gone(poke))
        assertTrue(engine.whoIsHere(now + 850_000 + Engine.GONE_AFTER)); assertTrue(engine.gone(poke)); assertFalse(engine.gone(Engine.RETROARCH)); assertEquals(Engine.Presence.GONE, engine.presence(poke))
        install(poke, true); assertTrue(engine.whoIsHere(now + 900_000)); assertFalse(engine.gone(poke))
        // Android's own word that it was removed counts at once, and only for the app it names, and only when it is really not there.
        assertFalse(engine.removed(packagesOf(poke).first())); assertFalse(engine.removed("some.other.app")); uninstall(poke); assertTrue(engine.gone(poke))
        // Another version that shares its saves is still there: nothing is gone.
        assertTrue(engine.whoIsHere().let { install(poke, true); engine.whoIsHere() }); val others = packagesOf(Engine.RETROARCH)
        if (others.size > 1) { apps[others[0]] = false; apps[others[1]] = true; assertFalse(engine.removed(others[0])); assertFalse(engine.gone(Engine.RETROARCH)) }
    }

    @Test
    fun `for an emulator that is not installed nothing is written, and the other emulator of the same game goes on unchanged`() {
        twoEmulators(); val before = ofRetroArch(); uninstall("pokedaisy")
        assertTrue(ofPoke().isEmpty(), "its save is still listed"); assertEquals(before, ofRetroArch())
        lookNow(); until("nothing of it is left to go") { lookNow(); engine.safeThere("pokedaisy") }; assertTrue(ofPoke().isEmpty())
        // Its save is deleted here, and a newer one comes to the server: neither is put in its folder, and no folder is made.
        val slot = server.saves.last { it.romId == 5L && "pokedaisy" in it.slot }.let { it.slot to it.fileName }; pokeFile.delete()
        server.hold(5, slot.first, slot.second, ByteArray(400) { 78 }); repeat(3) { lookNow() }; assertFalse(pokeFile.exists(), "a save was put back for an app that is not here")
        pokeFile.parentFile.deleteRecursively(); repeat(2) { lookNow() }; assertFalse(pokeFile.parentFile.exists(), "its folder was made again")
        // Another emulator's save of the same game is sent as before, and that emulator alone is said to have it.
        val other = File(saves, "mGBA/Game.srm"); play(other); lookNow(); assertTrue(server.saves.any { it.romId == 5L && it.data.contentEquals(other.readBytes()) }, soFar()); assertTrue(engine.calledSynced(engine.snapshot.value.statuses.single { it.source == null && it.title == "Game" }))
        assertEquals(setOf(Engine.RETROARCH), engine.library.owners("gba"))
        // Nothing of it was deleted on the server.
        assertTrue(server.saves.any { it.romId == 5L && "pokedaisy" in it.slot })
        val tile = engine.tiles().single { it.id == "pokedaisy" }; assertEquals("PokeDaisy" to "Not installed", tile.name to tile.words); assertNull(tile.mark)
        engine.hide("pokedaisy"); assertEquals(listOf(Engine.RETROARCH), engine.tiles().map { it.id })
    }

    @Test
    fun `what was last saved in an emulator still reaches the server after it was taken off, and before that it cannot be hidden`() {
        twoEmulators()
        // Saved, and taken off while the server is out of reach.
        pokeFile.writeBytes(ByteArray(400) { 79 }); pokeFile.setLastModified(System.currentTimeMillis() - 300_000); server.down = true
        uninstall("pokedaisy"); repeat(2) { lookNow() }; assertFalse(engine.safeThere("pokedaisy")); engine.hide("pokedaisy"); assertEquals(Engine.Presence.GONE, engine.presence("pokedaisy"), "hidden with a save that is nowhere else"); assertTrue(ofPoke().isEmpty())
        server.down = false; until("it goes up") { lookNow(); engine.safeThere("pokedaisy") }
        assertTrue(server.saves.any { it.romId == 5L && "pokedaisy" in it.slot && String(it.data, Charsets.ISO_8859_1).contains(String(ByteArray(64) { 79 })) || it.data.count { one -> one == 79.toByte() } > 300 }, "its last save is not on the server")
        engine.hide("pokedaisy"); assertEquals(Engine.Presence.HIDDEN, engine.presence("pokedaisy"))
    }

    @Test
    fun `installed again an emulator is back by itself, hidden or not, with its missing save, and a new empty one never goes over the server's`() {
        for (hidden in listOf(false, true)) for (fresh in listOf(false, true)) {
            if (hidden || fresh) { server.saves.clear(); engine.store.setFlag("gone:pokedaisy", false) }
            twoEmulators(); val history = engine.ledger.records().keys; uninstall("pokedaisy"); until("nothing of it is left to go") { lookNow(); engine.safeThere("pokedaisy") }
            if (hidden) engine.hide("pokedaisy")
            pokeFile.delete(); if (fresh) pokeFile.apply { parentFile.mkdirs(); writeBytes(ByteArray(400)); setLastModified(System.currentTimeMillis() - 100_000) }
            val sent = server.saves.count { "pokedaisy" in it.slot }
            install("pokedaisy", true); lookNow(); assertEquals(Engine.Presence.HERE, engine.presence("pokedaisy")); assertTrue(engine.tiles().any { it.id == "pokedaisy" && it.words != Engine.NOT_INSTALLED }); repeat(2) { lookNow() }
            assertTrue(engine.ledger.records().keys.containsAll(history), "its history was lost")
            if (!fresh) assertTrue(pokeFile.isFile && pokeFile.readBytes().all { it == 77.toByte() }, "hidden $hidden: its save did not come back: " + soFar())
            else assertEquals(sent, server.saves.count { "pokedaisy" in it.slot }, "an empty save of the new install went up")
        }
    }

    private fun note(id: String = "pokedaisy") = engine.tiles().single { it.id == id }.also { assertEquals(Engine.NOT_INSTALLED, it.words); assertNull(it.mark) }.note
    /** Nothing of it is said to be on the server, and it can be hidden. */
    private fun mayBeHidden(why: String) { val said = note(); assertFalse("on your server" in said, "$why: $said"); assertFalse(Warning.hide("x", engine.left("pokedaisy")).text.startsWith("Its saves stay on your server")); engine.hide("pokedaisy"); assertEquals(Engine.Presence.HIDDEN, engine.presence("pokedaisy"), "$why: its card can never be hidden: $said") }
    /** PokeDaisy's folder moved into its own app storage: [there] is what stands for it, or null while it cannot be reached. */
    private fun inAppStorage(there: () -> File?) {
        val path = "/storage/emulated/0/Android/data/${packagesOf("pokedaisy").first()}/files/saves"
        engine.treeForTest = { if (it.startsWith(path)) there()?.let { folder -> io.github.anakin06labs.pixelrelay.core.FileTree(folder) } else null }
        // Its save states are no part of this: they lie in an ordinary folder.
        engine.giveStatesOf("pokedaisy", Files.createTempDirectory("states").toFile().path)
        engine.give("pokedaisy", path, "PokeDaisy", byHand = false); engine.store.setFlag("live:pokedaisy", true)
    }

    /** The device's own debugging service: [answers] are what the next connections come to, and the last one stays. Null opens. */
    private class Device(var wifi: Boolean = true, vararg answers: Exception?) : DeviceWay {
        val next = answers.toMutableList(); var tries = 0; val pauses = mutableListOf<Long>()
        /** Whether Android has opened its port. */
        var opened = true; var at = 0L
        override fun port(context: android.content.Context) = 37_000.takeIf { wifi && opened }
        override fun onWifi(context: android.content.Context) = wifi
        override fun clock() = at
        override fun pairingPort(context: android.content.Context) = 38_000
        override fun shell(port: Int, command: String, connectMillis: Int, answerMillis: Int): String {
            if (port == 5555) throw java.net.ConnectException("Connection refused")
            tries++; (if (next.size > 1) next.removeAt(0) else next.first())?.let { throw it }; return "ok\n"
        }
        override fun pair(port: Int, code: String) { if (code != "123456") throw java.io.IOException("Pairing required or trust missing"); next.clear(); next += null }
        override fun pause(millis: Long) { pauses += millis; at += millis }
    }
    private val turnedDown get() = javax.net.ssl.SSLProtocolException("Read error: ssl=0x7a: Failure in SSL library, usually a protocol error\nerror:10000416:SSL routines:OPENSSL_internal:SSLV3_ALERT_CERTIFICATE_UNKNOWN")
    /** Unlock was done on this device, whose debugging service is [device]. */
    private fun unlockedOn(device: Device, then: (android.app.Application) -> Unit) {
        val app = RuntimeEnvironment.getApplication(); File(app.noBackupFilesDir, "bridge-key.pem").apply { parentFile?.mkdirs(); writeText("key") }
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS)
        ProtectedAccess.wayForTest = device; ProtectedAccess.shut = false; engine.unlockedForTest = null; engine.pairedForTest = null; try { then(app) } finally { ProtectedAccess.wayForTest = null; ProtectedAccess.shut = false; engine.treeForTest = null }
    }

    @Test
    fun `only a key that the device turns down twice takes Unlock away, and nothing that may be a matter of Wi-Fi does`() {
        // What the sign-in says of the key, however it is wrapped, and what says nothing of it.
        assertTrue(DeviceWay.refused(turnedDown)); assertTrue(DeviceWay.refused(java.io.IOException("x", turnedDown))); assertTrue(DeviceWay.refused(javax.net.ssl.SSLHandshakeException("certificate_unknown")))
        val unclear = listOf(java.net.ConnectException("Connection refused"), java.net.SocketTimeoutException("timeout"), java.io.EOFException(), java.io.IOException("Connection reset"), javax.net.ssl.SSLException("EOF during handshake"),
            javax.net.ssl.SSLException("Channel closed during handshake"), java.io.IOException("TLS handshake timeout"), java.io.IOException("certificate_unknown"))
        for (one in unclear) {
            assertFalse(DeviceWay.refused(one), one.toString())
            unlockedOn(Device(true, one)) { app -> repeat(3) { assertNull(ProtectedAccess.atPort(app) { "open" }) }; assertTrue(ProtectedAccess.paired(app), one.toString()); assertTrue(ProtectedAccess.shut, one.toString()) }
        }
        // No Wi-Fi since a restart: no port. Out of reach, and not locked; with Wi-Fi it opens.
        Device(false, null).let { device -> unlockedOn(device) { app ->
            repeat(3) { assertNull(ProtectedAccess.atPort(app) { "open" }) }; assertTrue(ProtectedAccess.paired(app) && ProtectedAccess.shut); assertEquals(0, device.tries)
            device.wifi = true; assertEquals("open", ProtectedAccess.atPort(app) { "open" }); assertTrue(ProtectedAccess.paired(app)); assertFalse(ProtectedAccess.shut)
        } }
        // Once may be chance.
        unlockedOn(Device(true, turnedDown, null)) { app -> assertEquals("open", ProtectedAccess.atPort(app) { "open" }); assertTrue(ProtectedAccess.paired(app)); assertFalse(ProtectedAccess.shut) }
        // Twice, with a pause between: it is locked, nothing is tried any more, and the key file is still there.
        Device(true, turnedDown).let { device -> unlockedOn(device) { app ->
            assertNull(ProtectedAccess.atPort(app) { "open" }); assertEquals(2, device.tries); assertTrue(device.pauses.last() >= 1_000); assertFalse(ProtectedAccess.paired(app))
            assertNull(ProtectedAccess.atPort(app) { "open" }); assertEquals(2, device.tries); assertTrue(File(app.noBackupFilesDir, "bridge-key.pem").isFile)
            // Kept where a restart of the app finds it. A wrong code changes nothing, the right one ends it.
            assertTrue(app.getSharedPreferences("protected", 0).getBoolean("refused", false))
            assertEquals(ProtectedAccess.NOT_ACCEPTED, ProtectedAccess.pair(app, "000000")); assertFalse(ProtectedAccess.paired(app))
            assertNull(ProtectedAccess.pair(app, "123456")); assertTrue(ProtectedAccess.paired(app)); assertEquals("open", ProtectedAccess.atPort(app) { "open" })
        } }
        // Reset app lets go of it.
        unlockedOn(Device(true, turnedDown)) { app -> ProtectedAccess.atPort(app) { }; assertTrue(ProtectedAccess.forget(app)); assertFalse(File(app.noBackupFilesDir, "bridge-key.pem").exists() || app.getSharedPreferences("protected", 0).getBoolean("refused", false)) }
    }

    @Test
    fun `where no connection opens for minutes although Wi-Fi is there, Unlock is offered whatever the reason, and goes by itself with a connection`() {
        val minute = 60_000L
        fun tried(app: android.app.Application, device: Device, times: Int, apart: Long) = repeat(times) { assertNull(ProtectedAccess.atPort(app) { "open" }); device.at += apart }
        val reasons = listOf(java.net.ConnectException("Connection refused"), java.net.SocketTimeoutException("timeout"), java.io.EOFException(), javax.net.ssl.SSLException("Verbindung abgelehnt"), java.io.IOException("KEY_NOT_KNOWN"), IllegalStateException("?"), null)
        for (reason in reasons) Device(true, reason).let { device -> unlockedOn(device) { app ->
            // Null: Android never opens its port, as with its developer options switched off.
            if (reason == null) device.opened = false
            tried(app, device, 3, 2 * minute); assertTrue(ProtectedAccess.paired(app), "too soon: $reason"); assertTrue(ProtectedAccess.shut)
            tried(app, device, 1, 0); assertFalse(ProtectedAccess.paired(app), "never offered: $reason"); assertFalse(app.getSharedPreferences("protected", 0).getBoolean("refused", false))
            // It is tried for again, seldom, and not without Wi-Fi: that takes nothing back either.
            val tries = device.pauses.size; device.at += minute; assertFalse(ProtectedAccess.again(app)); assertEquals(tries, device.pauses.size); device.at += 20 * minute; assertFalse(ProtectedAccess.again(app)); assertTrue(device.pauses.size > tries)
            device.wifi = false; val then = device.pauses.size; assertFalse(ProtectedAccess.again(app, now = true)); assertEquals(then, device.pauses.size); assertFalse(ProtectedAccess.paired(app))
            // Reset app keeps the key, as with any connection that cannot be opened now.
            device.wifi = true; assertFalse(ProtectedAccess.forget(app)); assertTrue(File(app.noBackupFilesDir, "bridge-key.pem").isFile)
            device.opened = true; device.next.clear(); device.next += null; assertTrue(ProtectedAccess.again(app, now = true)); assertTrue(ProtectedAccess.paired(app)); assertFalse(ProtectedAccess.shut); assertEquals("open", ProtectedAccess.atPort(app) { "open" })
        } }
    }

    @Test
    fun `no Wi-Fi, a restart, a handheld that just woke and a single failure never lead to Unlock`() {
        val minute = 60_000L; val broken = java.net.ConnectException("Connection refused")
        fun stays(what: String, device: Device = Device(true, broken), then: (Device, () -> Unit) -> Unit) = unlockedOn(device) { app -> then(device) { ProtectedAccess.atPort(app) { "open" } }; assertTrue(ProtectedAccess.paired(app), what) }
        stays("one failure") { _, look -> look() }
        stays("every emulator of one look") { device, look -> repeat(20) { look(); device.at += 1_000 } }
        stays("a day without Wi-Fi", Device(false, null)) { device, look -> repeat(100) { look(); device.at += 15 * minute } }
        stays("Android opens its port two minutes after a restart") { device, look -> device.opened = false; repeat(8) { look(); device.at += 15_000 }; device.opened = true; device.next.clear(); device.next += null; look() }
        stays("woken again and again, each time with one failure") { device, look -> repeat(10) { look(); device.at += 60 * minute } }
        stays("Wi-Fi goes in between") { device, look -> repeat(10) { repeat(3) { device.wifi = true; look(); device.at += 2 * minute }; device.wifi = false; look(); device.at += minute } }
        stays("it opens in between") { device, look -> repeat(5) { device.next.clear(); device.next += broken; repeat(3) { look(); device.at += 2 * minute }; device.next.clear(); device.next += null; look() } }
    }

    @Test
    fun `an emulator that no connection reaches for minutes is locked everywhere, and its save made meanwhile goes up once one opens`() {
        twoEmulators(); val device = Device(true, null)
        unlockedOn(device) { app ->
            val own = pokeFile.parentFile; inAppStorage { ProtectedAccess.atPort(app) { own } }; repeat(2) { lookNow() }
            fun tile() = engine.tiles().single { it.id == "pokedaisy" }
            assertEquals(Engine.Mark.SYNCED, tile().mark, soFar()); val other = ofRetroArch()
            device.next.clear(); device.next += java.io.IOException("in words nobody knows"); pokeFile.writeBytes(ByteArray(400) { 78 }); pokeFile.setLastModified(System.currentTimeMillis() - 90_000); val sent = server.uploads
            lookNow(); assertEquals(Engine.TileSay.WAITS, tile().say); assertFalse(engine.needsUnlock("pokedaisy"))
            repeat(4) { device.at += 120_000; lookNow() }
            assertEquals(Engine.TileSay.LOCKED, tile().say); assertNull(tile().mark); assertEquals(EmulatorSettings.Need.LOCKED, engine.needOf("pokedaisy")?.need); assertEquals(sent, server.uploads); assertEquals(other, ofRetroArch(), "the other emulator was touched")
            device.next.clear(); device.next += null; assertTrue(ProtectedAccess.again(app, now = true)); repeat(2) { lookNow() }
            assertFalse(engine.needsUnlock("pokedaisy")); assertEquals(Engine.Mark.SYNCED, tile().mark, soFar()); assertEquals(1, pokeThere(ByteArray(400) { 78 }), soFar()); assertTrue(engine.snapshot.value.needUser.isEmpty())
        }
    }

    @Test
    fun `an emulator whose pairing was taken away in Android is locked everywhere, and unlocked again its save made meanwhile goes up`() {
        twoEmulators(); val device = Device(true, null)
        unlockedOn(device) { app ->
            val own = pokeFile.parentFile; inAppStorage { ProtectedAccess.atPort(app) { own } }; repeat(2) { lookNow() }
            fun tile() = engine.tiles().single { it.id == "pokedaisy" }
            assertEquals(Engine.Mark.SYNCED, tile().mark, soFar()); assertFalse(engine.needsUnlock("pokedaisy")); val other = ofRetroArch()
            // Taken away, and played on.
            device.next.clear(); device.next += turnedDown; pokeFile.writeBytes(ByteArray(400) { 78 }); pokeFile.setLastModified(System.currentTimeMillis() - 90_000); val sent = server.uploads; repeat(2) { lookNow() }
            assertEquals(Engine.TileSay.LOCKED, tile().say); assertNull(tile().mark); assertTrue(engine.needsUnlock("pokedaisy")); assertFalse(engine.allInSync("pokedaisy")); assertEquals(sent, server.uploads)
            assertEquals(EmulatorSettings.Need.LOCKED, engine.needOf("pokedaisy")?.need); assertEquals(other, ofRetroArch(), "the other emulator was touched")
            val rows = UnlockRows.rows(ProtectedAccess.paired(app), developer = true, wireless = false, wifi = true, notifications = true); assertEquals(3, UnlockRows.highlight(rows)); assertFalse(UnlockRows.done(rows))
            // Unlocked again: by itself the save goes up, and nothing is asked.
            assertNull(ProtectedAccess.pair(app, "123456")); repeat(2) { lookNow() }
            assertEquals(Engine.Mark.SYNCED, tile().mark, soFar()); assertEquals(1, pokeThere(ByteArray(400) { 78 }), soFar()); assertTrue(engine.snapshot.value.needUser.isEmpty())
        }
    }

    @Test
    fun `an emulator whose sync was off when it was taken off keeps its gray card, says that its saves are on this device, and sends nothing`() {
        for (kept in listOf(true, false)) {
            server.saves.clear(); twoEmulators(); engine.remove("pokedaisy", "PokeDaisy"); lookNow()
            pokeFile.writeBytes(ByteArray(400) { 81 }); pokeFile.setLastModified(System.currentTimeMillis() - 300_000); val sent = server.uploads
            if (!kept) pokeFile.parentFile.deleteRecursively()
            uninstall("pokedaisy"); repeat(2) { lookNow() }; assertEquals(sent, server.uploads, "a save went up although its sync was off")
            if (kept) { assertEquals("1 game · saves on this device", note()); assertEquals(81, pokeFile.readBytes()[0].toInt()) } else assertFalse("on this device" in note(), note())
            engine.hide("pokedaisy"); assertEquals(Engine.Presence.HIDDEN, engine.presence("pokedaisy")); assertTrue(engine.tiles().none { it.id == "pokedaisy" })
            // Installed again its card is back as it was: its sync is still off.
            install("pokedaisy", true); lookNow(); assertEquals(Engine.Presence.HERE, engine.presence("pokedaisy")); assertEquals("Off", engine.tiles().single { it.id == "pokedaisy" }.words); assertEquals(sent, server.uploads)
            engine.turnOn("pokedaisy", "PokeDaisy"); Thread.sleep(300); until("it is looked at") { !engine.busy }
        }
    }

    /** The server does not answer, and the break has lasted: every page says so. */
    private fun saidAway() { engine.calm.silentForThePlayer(); engine.pressed = true; lookNow(); assertTrue(engine.standing.away) }

    @Test
    fun `away from the server a locked emulator is left alone, and home again its newest save goes up by itself`() {
        twoEmulators(); var opened = 0; inAppStorage { opened++; pokeFile.parentFile }; engine.pairedForTest = true; repeat(2) { lookNow() }; fun tile() = engine.tiles().single { it.id == "pokedaisy" }
        assertEquals(Engine.Mark.SYNCED, tile().mark, soFar()); val stood = ofPoke().map { it.state to it.path }
        // Away, and that is said. From then on its folder is not opened, and the other emulator is looked at as ever.
        server.down = true; saidAway(); opened = 0
        for (seed in 81..83) { pokeFile.writeBytes(ByteArray(400) { seed.toByte() }); pokeFile.setLastModified(System.currentTimeMillis() - 90_000); save(saves, "mGBA/Game.srm", seed); lookNow() }
        assertEquals(0, opened, "its folder was opened with nowhere to send a save"); assertEquals(GameState.WAITING_FOR_SERVER, engine.snapshot.value.statuses.single { it.source == null }.state)
        // It says what everything says then, and not that it is locked, empty, or cannot be reached.
        assertEquals(engine.tiles().single { it.id == Engine.RETROARCH }.say, tile().say); assertNull(tile().mark); assertFalse(engine.needsUnlock("pokedaisy") || engine.outOfReach("pokedaisy") || engine.allInSync("pokedaisy") || ProtectedAccess.shut); assertEquals(stood, ofPoke().map { it.state to it.path })
        assertFalse(engine.unsettled(), "it would be looked at again and again"); assertEquals(0, opened)
        // Home, the emulator closed long ago: the question asked every half minute says that a look is due, and that is all it takes.
        val sent = server.uploads; server.down = false; io.github.anakin06labs.pixelrelay.core.Reach.forget(); assertTrue(engine.serverMoved()); lookNow()
        assertEquals(1, pokeThere(ByteArray(400) { 83 }), soFar()); assertEquals(0, pokeThere(ByteArray(400) { 82 }), "one made in between was recorded after all"); assertTrue(server.uploads > sent); lookNow(); assertEquals(Engine.Mark.SYNCED, tile().mark, soFar()); assertTrue(engine.snapshot.value.needUser.isEmpty())
    }

    @Test
    fun `a locked emulator played on both handhelds while this one was away is asked about at home`() {
        twoEmulators(); inAppStorage { pokeFile.parentFile }; engine.pairedForTest = true; repeat(2) { lookNow() }
        server.down = true; saidAway(); pokeFile.writeBytes(ByteArray(400) { 81 }); pokeFile.setLastModified(System.currentTimeMillis() - 90_000); lookNow()
        val line = server.saves.last { "pokedaisy" in it.slot }; server.hold(5, line.slot, line.fileName, io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("Game.sav" to ByteArray(400) { 55 })))
        server.down = false; io.github.anakin06labs.pixelrelay.core.Reach.forget(); lookNow(); assertEquals(GameState.CONFLICT, ofPoke().single().state, soFar()); assertEquals(81, pokeFile.readBytes()[0].toInt()); assertEquals(0, pokeThere(ByteArray(400) { 81 }))
    }

    @Test
    fun `an emulator that was left alone while away and is taken off before it was looked at is never said to be on the server`() {
        twoEmulators(); inAppStorage { pokeFile.parentFile.takeIf { it.isDirectory } }; engine.pairedForTest = true; repeat(2) { lookNow() }
        server.down = true; saidAway(); pokeFile.writeBytes(ByteArray(400) { 81 }); pokeFile.setLastModified(System.currentTimeMillis() - 90_000); lookNow()
        // Home: the server has just answered, and before the look comes to it the emulator is taken off, and its storage with it.
        var off = false; server.trouble = { asked -> if (!off && asked.startsWith("GET /api/saves")) { off = true; assertFalse(engine.away); pokeFile.parentFile.deleteRecursively(); uninstall("pokedaisy") }; null }
        server.down = false; io.github.anakin06labs.pixelrelay.core.Reach.forget(); repeat(3) { lookNow() }; assertTrue(off); assertEquals("Some saves may not be on server", note()); mayBeHidden("left alone")
    }

    /** PokeDaisy is taken off with its own storage, and with a last save of [last] in it that was read and has not gone up. */
    private fun goneUnsent(last: ByteArray = ByteArray(400) { 99 }) {
        // The server has just stopped answering, and that is not said yet: the save is still read.
        engine = Engine.forTest(RuntimeEnvironment.getApplication(), io.github.anakin06labs.pixelrelay.core.Calm(600_000, 0, 0) { System.nanoTime() / 1_000_000 }); engine.unlockedForTest = true; engine.library.refreshNow()
        server.saves.clear(); server.down = false; twoEmulators(); inAppStorage { pokeFile.parentFile }; engine.pairedForTest = true; lookNow(); lookNow(); assertTrue(engine.calledSynced(ofPoke().single()), soFar())
        server.down = true; pokeFile.writeBytes(last); pokeFile.setLastModified(System.currentTimeMillis() - 300_000); lookNow(); pokeFile.parentFile.deleteRecursively(); uninstall("pokedaisy")
    }
    private fun pokeThere(last: ByteArray) = server.saves.count { it.romId == 5L && "pokedaisy" in it.slot && String(it.data, Charsets.ISO_8859_1).contains(String(last, Charsets.ISO_8859_1)) }

    @Test
    fun `a last save that went with its emulator's own storage goes up by itself from the copy the app kept, and nothing is written here`() {
        val last = ByteArray(400) { 99 }; goneUnsent(last); assertEquals(0, pokeThere(last)); assertFalse("on your server" in note(), note())
        // The app is started anew twice before the server answers.
        repeat(2) {
            engine = Engine.forTest(RuntimeEnvironment.getApplication()); engine.unlockedForTest = true; engine.pairedForTest = true; engine.presentForTest = { apps[it] }; engine.treeForTest = { null }
            engine.library.refreshNow(); lookNow(); assertEquals(0, pokeThere(last)); assertFalse(engine.canHide("pokedaisy"), "it can be hidden before it is known what becomes of its save")
        }
        // Paused, nothing goes.
        server.down = false; engine.store.pausedAll = true; repeat(2) { lookNow() }; assertEquals(0, pokeThere(last)); engine.store.pausedAll = false
        lookNow(); assertEquals(1, pokeThere(last), soFar()); lookNow(); assertEquals("1 game · saves on your server", note()); assertTrue(engine.safeThere("pokedaisy"))
        assertFalse(pokeFile.parentFile.exists(), "something was written for it"); assertTrue(ofPoke().isEmpty())
        val steps = engine.record.lines().filter { it.key == "pokedaisy:5" }.map { it.step }.takeLast(2); assertEquals(listOf(io.github.anakin06labs.pixelrelay.core.Step.SENT, io.github.anakin06labs.pixelrelay.core.Step.CONFIRMED), steps)
        val sent = server.uploads; repeat(3) { lookNow() }; assertEquals(sent, server.uploads, "it went up again"); assertTrue(engine.store.flag("settled:pokedaisy"))
        // Installed again, its save comes back from the server.
        engine.treeForTest = null; inAppStorage { pokeFile.parentFile.apply { mkdirs() } }; install("pokedaisy", true); repeat(3) { lookNow() }; assertTrue(pokeFile.isFile && pokeFile.readBytes().contentEquals(last), soFar()); assertEquals(1, pokeThere(last)); assertTrue(engine.snapshot.value.needUser.isEmpty())
    }

    @Test
    fun `the copy kept of a save whose emulator is gone never goes over another save, and one that looks wrong stays`() {
        // The other handheld has saved since.
        val last = ByteArray(400) { 99 }; goneUnsent(last); val line = server.saves.last { "pokedaisy" in it.slot }; server.hold(5, line.slot, line.fileName, io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("Game.sav" to ByteArray(400) { 55 })))
        server.down = false; val sent = server.uploads; repeat(3) { lookNow() }; assertEquals(0, pokeThere(last)); assertEquals(sent, server.uploads); assertEquals("Some saves may not be on server", note())
        assertTrue(engine.ledger.look("pokedaisy:5")!!.versions.isNotEmpty(), "the copy here is gone"); install("pokedaisy", true); lookNow()
        // Much smaller, and with nothing in it: never judged, as the server was away.
        for (wrong in listOf(ByteArray(8) { 99 }, ByteArray(400))) {
            assertTrue(io.github.anakin06labs.pixelrelay.core.Suspicion.reasons(ByteArray(400) { 77 }, wrong).isNotEmpty())
            goneUnsent(wrong); server.down = false; val before = server.uploads; repeat(3) { lookNow() }; assertEquals(before, server.uploads, "${wrong.size} bytes went up"); install("pokedaisy", true); lookNow()
        }
        // Held already: the question it waits with is not answered for the player.
        server.saves.clear(); server.down = false; twoEmulators(); inAppStorage { pokeFile.parentFile }; engine.pairedForTest = true; lookNow(); pokeFile.writeBytes(ByteArray(400)); pokeFile.setLastModified(System.currentTimeMillis() - 300_000); lookNow(); assertEquals(GameState.HELD, ofPoke().single().state)
        pokeFile.parentFile.deleteRecursively(); uninstall("pokedaisy"); val before = server.uploads; repeat(3) { lookNow() }; assertEquals(before, server.uploads); assertEquals("Some saves may not be on server", note())
    }

    @Test
    fun `installed again before the server is back, its last save is put back and goes up once, with no question`() {
        val last = ByteArray(400) { 99 }; goneUnsent(last); pokeFile.parentFile.mkdirs(); install("pokedaisy", true); repeat(2) { lookNow() }
        server.down = false; repeat(4) { lookNow() }; settled(pokeFile.parentFile); lookNow()
        assertTrue(pokeFile.readBytes().contentEquals(last), soFar()); assertEquals(1, pokeThere(last), soFar()); assertTrue(engine.snapshot.value.needUser.isEmpty()); assertTrue(engine.calledSynced(ofPoke().single()))
    }

    @Test
    fun `a last save that went with its emulator is never said to be on the server, and its card can be hidden all the same`() {
        // Its own storage was deleted with it; its storage is there and Unlock was never done; the folder picked for it was deleted.
        for ((at, way) in listOf("storage deleted", "locked", "folder deleted").withIndex()) {
            server.saves.clear(); server.down = false; twoEmulators(); var there: File? = pokeFile.parentFile
            if (way != "folder deleted") { inAppStorage { there }; engine.pairedForTest = true; lookNow(); lookNow(); assertTrue(engine.calledSynced(ofPoke().single()), "$way: " + soFar()) }
            pokeFile.writeBytes(ByteArray(400) { (100 + at).toByte() }); pokeFile.setLastModified(System.currentTimeMillis() - 300_000); server.down = true
            // It was seen to be written, and no look has read it: nothing of it is kept, so nothing of it can go up.
            if (way == "locked") lookNow() else engine.wrote("pokedaisy")
            if (way == "locked") { there = null; engine.pairedForTest = false } else pokeFile.parentFile.deleteRecursively()
            uninstall("pokedaisy"); assertFalse("on your server" in note(), "$way: ${note()}"); server.down = false; repeat(3) { lookNow() }
            if (way == "locked") {
                // Unlocked in the end, before it is hidden or after: what was saved last goes up after all, and that is said.
                assertFalse("on your server" in note(), note()); there = pokeFile.parentFile; engine.pairedForTest = true; until("it goes up") { lookNow(); engine.safeThere("pokedaisy") }; assertEquals("1 game · saves on your server", note())
            } else { mayBeHidden(way); assertFalse(pokeFile.exists(), "$way: something was written for it") }
            install("pokedaisy", true); lookNow(); engine.treeForTest = null; engine.pairedForTest = null
            // A folder just written in is left alone for two seconds.
            Thread.sleep(2_100)
        }
        // Everything was on the server before its storage went: that is said, though nothing can be read any more.
        server.saves.clear(); twoEmulators(); pokeFile.parentFile.deleteRecursively(); uninstall("pokedaisy"); repeat(2) { lookNow() }; assertEquals("1 game · saves on your server", note())
    }

    @Test
    fun `a locked last save that cannot be read does not keep the gray card for good`() {
        twoEmulators(); inAppStorage { null }; engine.pairedForTest = false; lookNow(); uninstall("pokedaisy"); repeat(2) { lookNow() }; mayBeHidden("locked")
    }

    @Test
    fun `a save that waits for a choice, or fails at every look, is not said to be on the server when its emulator is gone, and does not keep its card`() {
        twoEmulators(); val slot = server.saves.last { it.romId == 5L && "pokedaisy" in it.slot }.let { it.slot to it.fileName }
        server.hold(5, slot.first, slot.second, ByteArray(400) { 90 }); pokeFile.writeBytes(ByteArray(400) { 91 }); pokeFile.setLastModified(System.currentTimeMillis() - 300_000); lookNow()
        assertTrue(ofPoke().single().needsUser, soFar()); val sent = server.uploads; uninstall("pokedaisy"); repeat(2) { lookNow() }; mayBeHidden("two different saves"); assertEquals(sent, server.uploads)
        // Back again it is asked about as before: nothing was settled for the player.
        install("pokedaisy", true); repeat(2) { lookNow() }; assertTrue(ofPoke().single().needsUser, "the choice was lost: " + soFar())
        // One that fails each time.
        server.saves.clear(); engine.store.setFlag("gone:pokedaisy", false); pokeFile.delete(); twoEmulators()
        val failing = engine.snapshot.value.statuses.single { it.source == "pokedaisy" }.copy(state = GameState.FAILED); uninstall("pokedaisy")
        repeat(3) { engine.lastSavesOf(listOf(failing), setOf("pokedaisy")) }; engine.lastStatesOf(emptyList()) { true }; mayBeHidden("a save that fails")
    }

    @Test
    fun `a save state that never goes up does not keep the gray card, and nothing says that everything is on the server`() {
        fun state(detail: String, outcome: io.github.anakin06labs.pixelrelay.core.StateOutcome) = io.github.anakin06labs.pixelrelay.core.StateStatus(5, "Game", "gba", "1", "Game.st1", outcome, detail, 1, 1, false, source = "pokedaisy")
        val outcome = io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING
        for ((detail, waits) in listOf("Too large to upload." to false, "Still being written." to true)) {
            twoEmulators(); val saves = engine.snapshot.value.statuses; uninstall("pokedaisy"); engine.lastSavesOf(saves, setOf("pokedaisy")); engine.lastStatesOf(listOf(state(detail, outcome).copy(waits = io.github.anakin06labs.pixelrelay.core.StateWait.WRITING.takeIf { waits }))) { true }
            if (waits) { engine.hide("pokedaisy"); assertEquals(Engine.Presence.GONE, engine.presence("pokedaisy"), "hidden while a state is on its way") } else mayBeHidden(detail)
            install("pokedaisy", true); lookNow()
        }
    }

    @Test
    fun `the saves of an installed emulator are not called synced once its folder in app storage is gone`() {
        twoEmulators(); val own = pokeFile.parentFile; var writable = true
        val path = "/storage/emulated/0/Android/data/${packagesOf("pokedaisy").first()}/files/saves"; inAppStorage { own }; engine.pairedForTest = true
        engine.treeForTest = { if (it.startsWith(path)) object : io.github.anakin06labs.pixelrelay.core.SaveTree by io.github.anakin06labs.pixelrelay.core.FileTree(own) { override fun write(path: String, data: ByteArray) { check(writable) { "no folder" }; File(own, path).apply { parentFile.mkdirs(); writeBytes(data) } } } else null }
        repeat(2) { lookNow() }; assertTrue(engine.calledSynced(ofPoke().single()), soFar())
        // Its folder is gone and nothing can be put there: that is no "Synced".
        own.deleteRecursively(); writable = false; repeat(2) { lookNow() }; assertTrue(ofPoke().none(engine::calledSynced), soFar()); assertTrue(engine.tiles().single { it.id == "pokedaisy" }.mark != Engine.Mark.SYNCED, engine.tiles().toString())
        // Once it can be written in, the save is back, and only then it is synced.
        writable = true; until("its save is back") { lookNow(); pokeFile.isFile }; lookNow(); assertTrue(engine.calledSynced(ofPoke().single()), soFar())
        engine.treeForTest = null; engine.pairedForTest = null
    }

    @Test
    fun `the last save on a PS2 memory card still goes up after its emulator was taken off, and nothing is written on that card`() {
        server.games += FakeServer.Game(8, "ps2", "Racer"); val disc = ps2Disc("SLUS_200.01"); server.gameData["Racer"] = disc
        File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(disc); val cards = File(games, "memcards").apply { mkdirs() }; val card = File(cards, "Mcd001.ps2")
        fun write(step: Int) { card.writeBytes(io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { if (it < 40) step.toByte() else 50 })))); card.setLastModified(System.currentTimeMillis() - 600_000) }
        write(1); val ps2 = app("nethersx2", "NetherSX2"); install("nethersx2", true); engine.presentForTest = { apps[it] }; Engine.installedForTest = { listOf(ps2).filter { apps[packagesOf("nethersx2").first()] == true } }
        val pushed = java.util.concurrent.atomic.AtomicInteger(); var out = false; var theirs = 0
        fun current(at: Int) = "{\"id\":$at,\"channel_id\":\"c1\",\"save\":{\"id\":${900 + at},\"content_hash\":\"$at\",\"updated_at\":\"2026-01-01T00:00:00\"}}"
        server.trouble = { asked ->
            when {
                out && asked.startsWith("POST") -> HttpResponse(503, ByteArray(0))
                "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":64,\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80}]}],\"total\":1}".toByteArray())
                asked.startsWith("POST /api/snapshots") -> HttpResponse(201, current(pushed.incrementAndGet()).toByteArray())
                "/api/channels" in asked -> HttpResponse(200, maxOf(pushed.get(), theirs).let { at -> if (at == 0) "[]" else "[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"nethersx2\",\"is_own\":true,\"current_snapshot_id\":$at,\"current\":${current(at)}}]" }.toByteArray())
                else -> null
            }
        }
        addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2"); until("the first save is sent") { lookNow(); pushed.get() == 1 }; lookNow()
        // Saved once more, not sent for want of the server, and then the emulator is taken off.
        write(2); server.down = true; lookNow(); uninstall("nethersx2"); val before = card.readBytes(); lookNow()
        engine.hide("nethersx2"); assertEquals(Engine.Presence.GONE, engine.presence("nethersx2"), "hidden with its last save nowhere else"); assertFalse("on your server" in note("nethersx2"), note("nethersx2"))
        server.down = false; until("the last save goes up") { lookNow(); pushed.get() == 2 }; until("that is known") { lookNow(); engine.safeThere("nethersx2") }
        // A newer one from another device is not put on the card of an emulator that is not here.
        theirs = 7; repeat(2) { lookNow() }; assertTrue(card.readBytes().contentEquals(before), "its card was written on"); assertTrue(engine.savesOf("nethersx2").isEmpty()); assertEquals(2, pushed.get())
    }

    @Test
    fun `RetroArch that is not installed is left alone in the same way`() {
        twoEmulators(); val folder = File(saves, "mGBA"); uninstall(Engine.RETROARCH); assertTrue(ofRetroArch().isEmpty()); until("nothing of it is left to go") { lookNow(); engine.safeThere(Engine.RETROARCH) }
        File(folder, "Game.srm").delete(); repeat(2) { lookNow() }; assertFalse(File(folder, "Game.srm").exists(), "a save was put back for RetroArch"); assertTrue(engine.calledSynced(ofPoke().single()))
        assertEquals(Engine.NOT_INSTALLED, engine.tiles().single { it.id == Engine.RETROARCH }.words); assertNull(engine.snapshot.value.problem)
        install(Engine.RETROARCH, true); repeat(2) { lookNow() }; assertTrue(File(folder, "Game.srm").isFile, soFar())
    }

    @Test
    fun `every emulator is found by its own evidence, on whichever storage and in whatever folder that is`() {
        // The lot for the emulators whose folder the user does not pick: RetroArch says where in its settings and may be moved there;
        // one that keeps its saves in its own app storage has that on either storage; one that saves beside its games is where they are.
        val names = listOf("saves", "Emulation", "data", "my stuff", "backup", "ROMs", "RetroArch", "games", "x", "nds", "old")
        val own = listOf("dolphin", "gopher64", "pokedaisy", "peanuts", "armsx2", "nethersx2")
        val failed = mutableListOf<String>()
        server.games += FakeServer.Game(8, "nds", "Fourth")
        var gamesWere: File? = null
        for (seed in 1..24) {
            val random = kotlin.random.Random(seed)
            val inside = Files.createTempDirectory("storage").toFile(); val card = Files.createTempDirectory("card").toFile(); Storage.rootsForTest = listOf(inside, card)
            fun place() = File(if (random.nextBoolean()) inside else card, List(random.nextInt(1, 4)) { names.random(random) }.joinToString("/") + "-$seed")
            try {
                when (seed % 3) {
                    0 -> {
                        Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch")) }
                        val first = place().apply { mkdirs() }; retroArchSays(first); repeat(2) { engine.sync() }
                        if (engine.given(Engine.RETROARCH)?.let(::File) != first) { failed += "seed $seed, RetroArch at ${first.name}: follows ${engine.given(Engine.RETROARCH)}"; continue }
                        val next = place().apply { mkdirs() }; retroArchSays(next); repeat(2) { engine.sync() }
                        if (engine.given(Engine.RETROARCH)?.let(::File) != next) failed += "seed $seed, RetroArch moved to ${next.name}: follows ${engine.given(Engine.RETROARCH)}"
                    }
                    1 -> {
                        val id = own[seed / 3 % own.size]; val first = FirstRun.of(id)!!; val made = mutableSetOf<String>()
                        val base = "${(if (random.nextBoolean()) inside else card).path}/Android/data/app.$id"
                        engine.foldersForTest = { asked -> asked.filter { it in made } }
                        Engine.installedForTest = { listOf(app(id, id)) }; anew(id)
                        made += "$base/${first.own}"; made += first.signs.map { "$base/${first.own}/$it" }
                        engine.madeItsFolders(id); engine.sync()
                        if (engine.given(id) != first.savesIn("$base/${first.own}")) failed += "seed $seed, $id in $base: found ${engine.given(id)}"
                        if (engine.ownerOf(first.savesIn("$base/${first.own}")).let { it != null && it != id }) failed += "seed $seed, $id: its own storage is said to be ${engine.ownerOf(base)}'s"
                    }
                    else -> {
                        gamesWere?.let { engine.library.removeFolder(it.path) }
                        val games = place(); File(games, "nds/Fourth.nds").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 1 }) }; gamesWere = games
                        Engine.installedForTest = { listOf(app("melonds", "melonDS")) }; anew("melonds")
                        addGames(games.path); engine.library.refreshNow(); repeat(2) { engine.sync() }
                        if (engine.given("melonds")?.let(::File) != File(games, "nds")) failed += "seed $seed, melonDS with its games in ${games.name}: found ${engine.given("melonds")}"
                    }
                }
            } finally { Storage.rootsForTest = null; engine.foldersForTest = null }
        }
        assertTrue(failed.isEmpty(), "${failed.size} of 24 layouts:\n" + failed.joinToString("\n"))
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
        rom("gba/Game.gba"); addGames(roms.path); repeat(2) { engine.sync() }
        assertEquals(states.canonicalPath, engine.statesRoot()?.canonicalPath)
        assertEquals(emptyList(), followedTo(), "nothing moved, nothing to say")
        until("its state goes up") { server.states.isNotEmpty() }
    }

    @Test
    fun `a state in no core's folder is sent with the core RetroArch's list has for its game, and another core's of that slot stays beside it`() {
        val states = folder("states"); val state = save(states, "Game.state", 4); save(saves, "mGBA/Game.srm", 3)
        retroArchSays(saves, states); Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch")) }
        val game = rom("gba/Game.gba"); addGames(roms.path)
        val list = File(folder("ra-list"), "content_history.lpl"); RetroArchRecord.listForTest = list
        fun played(core: String) = list.writeText("{\"items\":[{\"path\":\"${game.invariantSeparatorsPath}\",\"core_name\":\"Nintendo - Game Boy Advance ($core)\"}]}")
        fun cores() = server.states.values.map { Regex("\"core\":\"([^\"]*)\"").find(it)?.groupValues?.get(1)?.substringAfter('/') }.toSet()
        played("mGBA"); repeat(2) { engine.sync() }
        until("its state goes up with its core") { engine.syncStatesSoon(); Thread.sleep(100); cores() == setOf<String?>("mGBA") }
        // Another core is played now, and its state is in the same file.
        played("gpSP"); state.writeBytes(ByteArray(700) { 9 }); state.setLastModified(System.currentTimeMillis() - 120_000); list.setLastModified(System.currentTimeMillis() - 200_000)
        until("the other core's goes beside it") { engine.syncStatesSoon(); Thread.sleep(100); cores() == setOf<String?>("mGBA", "gpSP") }
    }

    @Test
    fun `save states whose folder RetroArch's settings no longer name are held until the player chooses it, and the saves go on`() {
        val states = folder("states"); val state = save(states, "mGBA/Game.state", 4); val game = save(saves, "mGBA/Game.srm", 3)
        retroArchSays(saves, states); Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch")) }
        rom("gba/Game.gba"); addGames(roms.path); repeat(2) { engine.sync() }; until("its state goes up") { server.states.size == 1 }
        fun looks() { repeat(2) { engine.sync(); engine.syncStatesSoon(); Thread.sleep(300) } }
        fun sent() = server.asked.count { it.startsWith("POST /api/states") }
        fun card() = engine.cardFacts(RuntimeEnvironment.getApplication()).choose.map { it.id to it.states }
        assertEquals(1, sent()); assertEquals(emptyList(), card())
        // The folder is put back to "default" in RetroArch. What is in the one of before says nothing of the states made now.
        settings.writeText("savefile_directory = \"${saves.path}\"\nsavestate_directory = \"default\""); looks()
        state.writeBytes(ByteArray(700) { 9 }); state.setLastModified(System.currentTimeMillis() - 300_000)
        game.writeBytes(game.readBytes().also { it[40] = 99; it[41] = 98 }); game.setLastModified(System.currentTimeMillis() - 300_000); looks()
        assertEquals(1, sent(), "a state was taken from a folder nothing names"); assertEquals(2, server.uploads, "its saves were held as well")
        assertFalse(engine.allInSync(Engine.RETROARCH)); assertEquals(listOf(Engine.RETROARCH to true), card())
        // Chosen: they go on, the state of before is not sent a second time, and it is not asked again.
        engine.giveStatesOf(Engine.RETROARCH, states.path); until("the new state goes up") { engine.syncStatesSoon(); Thread.sleep(100); sent() == 2 }; looks()
        assertEquals(2, sent()); assertEquals(emptyList(), card())
    }

    @Test
    fun `RetroArch is looked for until its settings can be read, however long that takes`() {
        save(saves, "mGBA/Game.srm", 3); retroArchSays(saves); settings.renameTo(File(settings.path + ".away"))
        Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch")) }
        repeat(3) { engine.sync() }
        assertFalse(engine.chosen(Engine.RETROARCH)); assertEquals(0, server.uploads)
        File(settings.path + ".away").renameTo(settings); engine.sync()
        assertTrue(engine.chosen(Engine.RETROARCH), "RetroArch was looked for once and never again")
        until("its save goes up") { engine.sync(); server.uploads == 1 }
        // Turned off, it stays off.
        engine.remove(Engine.RETROARCH, "RetroArch"); repeat(2) { engine.sync() }
        assertFalse(engine.chosen(Engine.RETROARCH) && !engine.skipped(Engine.RETROARCH))
    }

    // ---- PR-SETUP-2 ----

    @Test
    fun `app storage that could not be opened since a restart is not within reach, and its emulator is not called synced until it opens again`() {
        val folder = "/storage/emulated/0/Android/data/org.dolphinemu.dolphinemu/files"
        val dolphin = app("dolphin", "Dolphin"); Engine.installedForTest = { listOf(dolphin) }
        engine.give("dolphin", folder, "Dolphin", byHand = false); engine.pairedForTest = true
        try {
            // Unlock was done, and app storage opens: the folder is within reach.
            ProtectedAccess.shut = false
            assertTrue(engine.reachable(folder)); assertFalse(engine.outOfReach("dolphin"))
            // The handheld was restarted and Wi-Fi has not been on since: no connection opens. Unlock is still done, and the folder is not within reach.
            ProtectedAccess.shut = true
            assertFalse(engine.reachable(folder)); assertTrue(engine.outOfReach("dolphin"))
            assertFalse(engine.allInSync("dolphin")); assertEquals(Engine.OUT_OF_REACH, engine.tiles(listOf(dolphin)).single().words)
            assertFalse(engine.needsUnlock("dolphin"), "it is not Unlock that is missing")
            // A folder outside app storage is as it was.
            assertTrue(engine.reachable(saves.path))
            // A connection opens again: within reach, by itself.
            ProtectedAccess.shut = false
            assertTrue(engine.reachable(folder)); assertFalse(engine.outOfReach("dolphin"))
        } finally { ProtectedAccess.shut = false; engine.pairedForTest = null }
        // What says so is the one place a connection is opened in: when no port is found or none can be opened it is shut, and once the work runs on one it is not.
        val whole = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Protected.kt").readText().replace("\r\n", "\n"); assertTrue("private fun failed(context: Context, why: String) {\n        shut = true\n" in whole)
        val access = whole.substringAfter("fun <T> atPort(").substringBefore("\n    }\n")
        assertEquals(4, Regex("reached\\(context, \\w+, work\\)").findAll(access).count()); assertFalse("work(" in access)
        assertTrue("val found = port ?: run { failed(context, \"no port\"); return null }" in access && "if (!opened) failed(context, " in access)
    }

    @Test
    fun `an emulator whose saves Android locks says that it needs Unlock, never that the user should save once`() {
        engine.unlockedForTest = false; retroArchSays(saves); settings.delete()
        val all = Emulators.known.filter { Emulators.synced(it.id) }.map { app(it.id, it.name) }; Engine.installedForTest = { all }
        val lockedOnes = all.filter { engine.keepsInAppStorage(it.emulator.id) || it.emulator.id == Engine.RETROARCH }.map { it.emulator.id }.toSet()
        assertTrue(lockedOnes.size in 2 until all.size, "both kinds are among them: $lockedOnes")
        fun words() = engine.tiles().associate { it.id to it.words }
        for ((id, said) in words()) assertEquals(if (id in lockedOnes) "Needs Unlock" else "Save once to start", said, id)
        for (one in all) assertEquals(if (one.emulator.id in lockedOnes) "Needs Unlock" else "Save once to start syncing", engine.atOpen(one)!!.line, one.emulator.id)
        // One Unlock is for all of them. RetroArch's settings can be read then.
        engine.unlockedForTest = true
        assertEquals(setOf("Save once to start"), words().values.toSet())
        // One that saves in an ordinary folder is not locked, and one added in app storage is, when the unlock is lost.
        engine.unlockedForTest = false
        engine.give("ppsspp", Files.createTempDirectory("psp").toFile().path, "PPSSPP", byHand = false); engine.give("dolphin", "/storage/emulated/0/Android/data/org.dolphinemu.dolphinemu/files", "Dolphin", byHand = false)
        assertFalse(engine.needsUnlock("ppsspp")); assertTrue(engine.needsUnlock("dolphin"))
        // Turned off, nothing is wanted of it.
        engine.remove("dolphin", "Dolphin"); assertFalse(engine.needsUnlock("dolphin"))
    }

    // ---- PR-FIND-4 ----

    @Test
    fun `a newer list of emulators is taken once a day, also on a device where that was once switched off`() {
        // A switch that is gone since left this behind on devices that had it off.
        engine.store.setFlag("listOff", true); engine.store.setText("listAt", "")
        var asked = 0; val own = Emulators.known.map { it.id }.toSet()
        Emulators.listForTest = { asked++; """{"version": 9999, "emulators": [{"id": "brandnew", "name": "Brand New", "systems": "NES", "packages": ["com.example.brandnew"], "plays": ["nes"]}]}""" }
        try {
            repeat(3) { engine.sync() }
            assertEquals(1, asked); assertEquals(own + "brandnew", Emulators.known.map { it.id }.toSet())
            engine.store.setText("listAt", (System.currentTimeMillis() - 25 * 3_600_000L).toString()); engine.sync(); assertEquals(2, asked)
        } finally { File(RuntimeEnvironment.getApplication().filesDir, "emulators.json").delete(); Emulators.forgetForTest(RuntimeEnvironment.getApplication()) }
    }

    // ---- PR-FIND-1 ----

    @Test
    fun `an emulator turned off is not added again by finding its saves`() {
        save(games, "nds/Fourth.sav", 9)
        engine.remove("melonds", "melonDS")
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
        server.games += FakeServer.Game(9, "nds", "Fifth"); File(games, "nds").mkdirs(); File(games, "nds/Fifth.nds").writeBytes(contents("Fifth"))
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
        addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2")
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
    fun `a memory card is left alone where nothing tells whether its emulator is running, and the user is told what is missing`() {
        server.games += FakeServer.Game(8, "ps2", "Racer"); val disc = ps2Disc("SLUS_200.01"); server.gameData["Racer"] = disc
        File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(disc)
        val cards = File(games, "memcards").apply { mkdirs() }; val theirs = io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { 5 }))); val blank = ByteArray(theirs.size) { -1 }
        val card = File(cards, "Mcd001.ps2").apply { writeBytes(blank); setLastModified(System.currentTimeMillis() - 600_000) }
        // Nothing is unlocked here, and Usage access is not given.
        val here = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(here.getSystemService(android.app.AppOpsManager::class.java)).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), here.packageName, android.app.AppOpsManager.MODE_IGNORED)
        val ps2 = app("nethersx2", "NetherSX2"); Engine.installedForTest = { listOf(ps2) }
        server.trouble = { asked ->
            when {
                "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":${disc.size},\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80}]}],\"total\":1}".toByteArray())
                "/api/channels" in asked -> HttpResponse(200, ("[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"nethersx2\",\"is_own\":true,\"current_snapshot_id\":1,\"current\":{\"id\":1,\"channel_id\":\"c1\"," +
                    "\"save\":{\"id\":900,\"content_hash\":\"${io.github.anakin06labs.pixelrelay.core.RommClient.md5(theirs)}\",\"updated_at\":\"2026-01-01T00:00:00\"}}}]").toByteArray())
                "/api/saves/900/content" in asked -> HttpResponse(200, theirs)
                else -> null
            }
        }
        addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2")
        until("it waits") { engine.sync(); engine.savesOf("nethersx2").any { it.state == GameState.WAITING_FOR_EMULATOR } }
        assertTrue(card.readBytes().contentEquals(blank), "the card was replaced, and its emulator could have been running")
        assertEquals(Engine.NEEDS_USAGE, engine.tiles().single { it.id == "nethersx2" }.words)
        assertTrue("Usage access" in engine.savesOf("nethersx2").single { it.state == GameState.WAITING_FOR_EMULATOR }.detail)
        // The emulator is the app in front: still not. Something else is: now it goes on the card.
        Foreground.frontForTest = { ps2.packageName }; engine.sync(); assertTrue(card.readBytes().contentEquals(blank))
        Foreground.frontForTest = { "home" }; until("the save is on the card") { engine.sync(); card.readBytes().contentEquals(theirs) }
        // Played on while the server was away, and undone: that version is only here, and its history has it to restore (PR-SAFE-5).
        fun rows() = engine.savesOf("nethersx2").single { it.title == "Racer" }.let { status -> status to historyFor(engine, "nethersx2", listOf(status), emptyList(), engine.serverHistory(listOf(8L), listOf(status))).rows }
        assertEquals(1, rows().second.size, rows().second.toString())
        val played = io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { if (it < 40) 6 else 5 })))
        fun put(what: ByteArray) { card.writeBytes(what); card.setLastModified(System.currentTimeMillis() - 600_000); engine.sync() }
        server.down = true; put(played); server.down = false; put(theirs)
        val (status, history) = rows(); val only = history.single { it.localHash != null && it.server == null && !it.current }
        assertFalse(only.current); assertEquals(THIS_DEVICE, only.device)
        assertNotNull(engine.restoreKeptVersion(status, only.localHash!!), "the server took nothing"); assertTrue(card.readBytes().contentEquals(theirs))
    }

    @Test
    fun `a save on a memory card is noticed and sent while its emulator is open, and Sync pressed at once waits out the writing and sends it`() {
        server.games += FakeServer.Game(8, "ps2", "Racer"); val disc = ps2Disc("SLUS_200.01"); server.gameData["Racer"] = disc
        File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(disc)
        val cards = File(games, "memcards").apply { mkdirs() }; val card = File(cards, "Mcd001.ps2")
        fun write(step: Int, agoMillis: Long) { card.writeBytes(io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { if (it < 40) step.toByte() else 50 })))); card.setLastModified(System.currentTimeMillis() - agoMillis) }
        write(1, 600_000)
        val ps2 = app("nethersx2", "NetherSX2"); Engine.installedForTest = { listOf(ps2) }
        val pushed = java.util.concurrent.atomic.AtomicInteger()
        fun current(at: Int) = "{\"id\":$at,\"channel_id\":\"c1\",\"save\":{\"id\":${900 + at},\"content_hash\":\"$at\",\"updated_at\":\"2026-01-01T00:00:00\"}}"
        server.trouble = { asked ->
            when {
                "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":${disc.size},\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80}]}],\"total\":1}".toByteArray())
                asked.startsWith("POST /api/snapshots") -> HttpResponse(201, current(pushed.incrementAndGet()).toByteArray())
                "/api/channels" in asked -> HttpResponse(200, pushed.get().let { at -> if (at == 0) "[]" else "[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"nethersx2\",\"is_own\":true,\"current_snapshot_id\":$at,\"current\":${current(at)}}]" }.toByteArray())
                else -> null
            }
        }
        addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2")
        until("the first save is sent") { engine.sync(); pushed.get() == 1 && !engine.snapshot.value.running }
        // A card whose note of an unfinished writing cannot be trusted: its folder is there, so no other is asked for. It is not synced, and nothing is to press.
        val whole = io.github.anakin06labs.pixelrelay.core.CardBuilder.console(sortedMapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { 50 }))); val builder = io.github.anakin06labs.pixelrelay.core.CardBuilder
        val good = card.readBytes(); card.writeBytes(builder.unfinished(whole, whole, 1).also { it[builder.NOTE * builder.block(whole) + 513] = 1 }); card.setLastModified(System.currentTimeMillis() - 500_000); engine.sync()
        fun tile() = engine.tiles().single { it.id == "nethersx2" }
        assertEquals(Engine.TileSay.TROUBLE, tile().say); assertEquals(Sign.AWAY, HomePage.sign(tile())); assertNull(engine.needOf("nethersx2")); assertFalse(engine.allInSync("nethersx2")); assertEquals(1, pushed.get())
        card.writeBytes(good); card.setLastModified(System.currentTimeMillis() - 400_000); engine.sync(); assertEquals(Engine.Mark.SYNCED, tile().mark, soFar())
        Foreground.frontForTest = { ps2.packageName }; engine.closedAt = 0; engine.atOpen(ps2)
        // The emulator keeps its card open, so Android never says that the card was closed: the card is asked about, in an ordinary folder too.
        assertTrue(engine.peeks("nethersx2")); engine.peek("nethersx2")
        write(2, 0); assertTrue(engine.peek("nethersx2"), "the save was not noticed")
        engine.ask("nethersx2"); engine.syncAsked()
        assertEquals(1, pushed.get(), "read while it may still be written"); assertTrue(engine.unsettled()); assertTrue(engine.lookAgainMillis() <= 2_500, "looked at again only after ${engine.lookAgainMillis()} ms")
        Thread.sleep(2_100); engine.ask("nethersx2"); engine.syncAsked()
        assertEquals(2, pushed.get(), "not sent two seconds after it was written")
        // Saved again a moment later: Sync does not end in "still being written".
        val key = engine.library.flow.value.games.first { it.title == "Racer" }.key
        write(3, 0); engine.wrote("nethersx2"); engine.syncPressed("nethersx2", key)
        assertEquals(3, pushed.get(), "Sync did not send the save: " + engine.snapshot.value.statuses)
        write(4, 0); engine.syncPressed("nethersx2", null)
        assertEquals(4, pushed.get(), "Sync for the whole emulator did not send the save")
        // Written once more and found the same: from the moment the result is out Disko calls it synced, not found (PR-DISKO-1.9).
        Thread.sleep(3_200); engine.peek("nethersx2"); write(4, 2_500); assertTrue(engine.peek("nethersx2")); assertEquals(Engine.Light.FOUND, engine.light(ps2)!!.line)
        val said = java.util.concurrent.CopyOnWriteArrayList<String>()
        val watch = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch { engine.snapshot.collect { if (!it.running) said += engine.light(ps2)!!.line } }
        said.clear(); engine.ask("nethersx2"); engine.syncAsked(); watch.cancel()
        assertEquals("Synced", said.lastOrNull(), said.toString())
    }

    @Test
    fun `a save an emulator writes in an ordinary folder is asked about while it is open, and one that a look has seen is no news`() {
        val file = save(games, "nds/Fourth.sav", 9); addGames(games.path); engine.library.refreshNow()
        melonDsHere(); engine.store.setText("src:melonds", "${games.path}/nds"); engine.store.setChosen("melonds", true); engine.sync()
        // Written through Android's file picker: Android tells the app nothing of it.
        engine.atOpen(app("melonds", "melonDS")); assertTrue(engine.peeks("melonds"), "nobody asks about its saves"); engine.peek("melonds")
        file.writeBytes(ByteArray(400) { 77 }); file.setLastModified(System.currentTimeMillis() + 1_000); assertTrue(engine.peek("melonds"), "the save was not noticed"); assertFalse(engine.peek("melonds"), "noticed twice")
        Thread.sleep(3_500); engine.ask("melonds"); engine.syncAsked()
        file.setLastModified(System.currentTimeMillis() - 2_000); assertFalse(engine.peek("melonds"), "a look has seen it since")
    }

    @Test
    fun `a look for one PS2 emulator leaves the other's memory cards alone`() {
        server.games += FakeServer.Game(8, "ps2", "Racer"); File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(ByteArray(64) { 1 })
        val folders = listOf("nethersx2", "armsx2").associateWith { File(games, "cards-$it").apply { mkdirs(); File(this, "Mcd001.ps2").writeBytes(ByteArray(8_650_752) { -1 }) } }
        Engine.installedForTest = { listOf(app("nethersx2", "NetherSX2"), app("armsx2", "ARMSX2")) }
        addGames(games.path); engine.library.refreshNow(); for ((id, folder) in folders) engine.give(id, folder.invariantSeparatorsPath, id)
        engine.sync(); until("the look is over") { !engine.snapshot.value.running }
        val away = File(games, "away"); assertTrue(folders.getValue("armsx2").renameTo(away))
        engine.sync(only = setOf("nethersx2")); assertFalse("ARMSX2" in engine.snapshot.value.problem.orEmpty(), engine.snapshot.value.problem)
        engine.sync(only = setOf("armsx2")); assertTrue("ARMSX2" in engine.snapshot.value.problem.orEmpty(), "it was not looked at either: ${engine.snapshot.value.problem}")
    }

    @Test
    fun `the few seconds a save waits count from its writing, not from its being noticed`() {
        engine.closedAt = 0; val now = 1_800_000_000_000L
        assertEquals(2_300, engine.afterWriteMillis(now, "nethersx2"))
        assertEquals(600, engine.afterWriteMillis(now + 10_000, "nethersx2", written = now + 8_500))
        assertEquals(0, engine.afterWriteMillis(now + 20_000, "nethersx2", written = now + 17_000))
        // And the look that comes then does not take the save for one still being written.
        assertTrue("engine.wrote(id, engine.noticedWrite)" in File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText())
        assertEquals(2_300, engine.afterWriteMillis(now + 30_000, "nethersx2", written = now + 90_000), "a file's time ahead of the clock")
    }

    @Test
    fun `saves copied to another folder and played on there go on from the copy, with nothing asked`() {
        save(games, "nds/Fourth.sav", 9); save(games, "moved/Fourth.sav", 9)
        addGames(games.path); engine.library.refreshNow()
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
    fun `a saves folder switched inside an emulator is followed as the emulator is left, by the look at that emulator alone`() {
        save(games, "nds/Fourth.sav", 9); save(games, "moved/Fourth.sav", 9)
        addGames(games.path); engine.library.refreshNow()
        melonDsHere(); engine.store.setText("src:melonds", "${games.path}/nds"); engine.store.setChosen("melonds", true)
        engine.syncAsked(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        Thread.sleep(300); until("the states of the whole look") { !engine.statesGoing }
        engine.atOpen(app("melonds", "melonDS")); val opened = System.currentTimeMillis()
        until("the look at opening") { !engine.snapshot.value.running }
        val played = File(games, "moved/Fourth.sav").apply { val was = readBytes(); was[7] = 77; writeBytes(was); setLastModified(System.currentTimeMillis() + 2_000) }
        // Left: the look is for this emulator alone, and it finds where the save was written.
        engine.used("melonds", opened); engine.ask("melonds"); engine.syncAsked()
        assertEquals(setOf("melonds"), engine.lastOnly, "the look was a whole one")
        assertEquals(listOf(File(games, "nds"), File(games, "moved")), engine.homesOf("melonds").map(::File), "the folder was not followed by the look at the emulator alone")
        settled(File(games, "moved")); engine.ask("melonds"); engine.syncAsked()
        assertEquals(setOf("melonds"), engine.lastOnly)
        assertTrue(io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(server.saves.last { it.romId == 8L }.data).values.single().contentEquals(played.readBytes()), "the save made in the new folder did not go")
    }

    @Test
    fun `the copies an emulator makes of its saves under other names are not a place it saves in`() {
        save(games, "nds/Fourth.sav", 9)
        addGames(games.path); engine.library.refreshNow()
        melonDsHere(); engine.store.setText("src:melonds", "${games.path}/nds"); engine.store.setChosen("melonds", true)
        engine.sync(); until("the first save is sent") { sentFourth() && !engine.snapshot.value.running }
        engine.atOpen(app("melonds", "melonDS")); val opened = System.currentTimeMillis()
        // While it is open the emulator backs its saves up, each under a dated name, in a folder of its own for that.
        File(games, "backups/Fourth.backup-20261225-194726.sav").apply { parentFile.mkdirs(); writeBytes(File(games, "nds/Fourth.sav").readBytes()); setLastModified(System.currentTimeMillis() + 2_000) }
        engine.used("melonds", opened); repeat(2) { engine.sync() }
        // No game here has a save of that name: the folder is not one the emulator saves a game in, and nothing is ever put there.
        assertEquals(listOf(File(games, "nds")), engine.homesOf("melonds").map(::File), "the backup folder was taken for a place it saves in")
        assertTrue(engine.activity.entries().none { "a save is now in" in it.second }, engine.activity.entries().takeLast(3).toString())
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
            // Each is used long after the one before was left.
            engine.store.setText("fronts", ""); engine.used(id, System.currentTimeMillis() - 1_000); engine.sync()
            assertTrue(engine.given(id)?.contains(far.name) == true, "$id: ${engine.given(id)}")
        }
    }





    @Test
    fun `while an emulator's own folder cannot be read, a folder goes back to RetroArch and nothing is let go of the emulator's own records`() {
        val third = pokeAndRetroArch(); save(saves, "mGBA/Other.srm", 8); until("the other is in step") { lookNow(); server.saves.any { it.romId == 6L } && !engine.busy }
        // The game that PokeDaisy has a save of too, and one it never had, both seen in RetroArch's folder. Its own folder is behind the unlock, and that is off now.
        var open = true; inAppStorage { pokeFile.parentFile.takeIf { open } }; val own = engine.given("pokedaisy")!!
        until("it is in step in its new place") { lookNow(); engine.ledger.look("pokedaisy:5")?.let { it.sourcePath != null && it.uploadedHash != null } == true && !engine.busy }; open = false
        fun agreed() = engine.ledger.look("pokedaisy:5")!!.let { Triple(it.sourcePath, it.uploadedHash, it.syncedMd5) }
        val before = agreed(); assertTrue(before.first != null && before.second != null, "$before")
        writtenAt(File(third.parentFile, "Game.sav"), System.currentTimeMillis() - 100_000, 45); val stray = writtenAt(File(third.parentFile, "Other.sav"), System.currentTimeMillis() - 100_000, 44)
        engine.ledger.capture("pokedaisy:6", stray, "Other.prsave"); engine.store.setText("homes:pokedaisy", third.parentFile.invariantSeparatorsPath); lookNow()
        assertEquals(listOf(own), engine.homesOf("pokedaisy")); assertEquals(before, agreed(), "what was agreed of a save that could not be seen was let go of")
        // Read again: the save that is there keeps all of it, and only the one that never was is let go of.
        open = true; repeat(2) { lookNow() }; assertEquals(before, agreed()); assertEquals(null, engine.ledger.look("pokedaisy:6")?.sourcePath); assertEquals(listOf("pokedaisy:5" to GameState.IN_SYNC), ofPoke().map { it.key to it.state }, soFar())
    }






    /** A save of each emulator as it lays it out, in a folder of its own. */
    private val layoutOfEach = mapOf(
        "ppsspp" to "ULUS10025DATA00/DATA.BIN", "azahar" to "Nintendo 3DS/${"0".repeat(32)}/${"0".repeat(32)}/title/00040000/000edf00/data/00000001/main",
        "dolphin" to "GC/USA/Card A/69-GGEE-beyond.gci", "pokedaisy" to "Some Game.srm", "melonds" to "Some Game.sav", "gopher64" to "Some Game-${"A".repeat(64)}.eep",
        "armsx2" to "mcd001.ps2", "nethersx2" to "Mcd001.ps2", "peanuts" to "0100ABCD12340000/save.dat",
    )
    /** Every file below these folders that was changed since a moment, as the search of the device lists them. */
    private fun deviceIs(vararg folders: File) { engine.changedForTest = { since -> folders.flatMap { it.walkTopDown().filter { one -> one.isFile && one.lastModified() >= since } }.associate { "/" + it.invariantSeparatorsPath.removePrefix("/") to it.lastModified() } } }
    private fun writtenAt(file: File, at: Long, byte: Int) = file.apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { byte.toByte() }); setLastModified(at) }
    private fun same(one: String?, other: File) = one != null && File(one).canonicalPath == other.canonicalPath

    /** PokeDaisy and RetroArch with two saves each app follows, RetroArch's in a folder for each core, all in step. */
    private fun pokeAndRetroArch(): File {
        twoEmulators(); val third = save(saves, "Snes9x/Third.srm", 6); lookNow(); until("RetroArch's saves are in step") { lookNow(); server.saves.any { it.romId == 7L } && !engine.busy }
        assertEquals(GameState.IN_SYNC, engine.snapshot.value.statuses.single { it.title == "Third" }.also { lookNow() }.let { engine.snapshot.value.statuses.single { one -> one.title == "Third" }.state }); return third
    }

    @Test
    fun `what RetroArch writes 28 seconds after another emulator was left is RetroArch's, though that one is asked about again after it`() {
        val third = pokeAndRetroArch(); val poke = app("pokedaisy", "PokeDaisy"); val homes = engine.homesOf("pokedaisy"); val base = System.currentTimeMillis() - 300_000
        deviceIs(saves, pokeFile.parentFile)
        // Recorded on a handheld: opened, left after 40.4 s, RetroArch opened 19.5 s later, its save written 8.8 s after that and dated to the second, asked again 2.2 s later.
        engine.atOpen(poke, base); assertTrue(engine.used("pokedaisy", base - 5_000, last = false, now = base + 40_406)); lookNow()
        engine.atOpen(app(Engine.RETROARCH, "RetroArch"), base + 59_932); writtenAt(third, (base + 68_737) / 1_000 * 1_000, 91)
        engine.used("pokedaisy", base - 5_000, last = true, now = base + 70_936); repeat(3) { lookNow() }
        assertEquals(homes, engine.homesOf("pokedaisy"), "RetroArch's folder was taken for PokeDaisy's: " + soFar())
        until("RetroArch's new save goes up") { lookNow(); server.saves.last { it.romId == 7L }.data.let { it.contentEquals(third.readBytes()) || third.readBytes().contentEquals(io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(it).values.first()) } }
        assertTrue(engine.snapshot.value.statuses.none { it.state == GameState.WAITING_FOR_EMULATOR }, soFar()); assertEquals(91, third.readBytes()[0].toInt()); assertEquals(1, ofPoke().size, soFar())
    }

    @Test
    fun `a file is of the emulator that alone was open when it was written, whichever two follow each other 5, 20 or 40 seconds apart`() {
        val all = layoutOfEach.keys + Engine.RETROARCH; assertEquals(emptySet(), Emulators.known.map { it.id }.filter(Emulators::synced).toSet() - all)
        engine.presentForTest = { null }; Engine.installedForTest = { all.map { app(it, it) } }; val wrong = mutableListOf<String>(); var round = 0
        for (gap in listOf(5, 20, 40)) for (first in all) for (second in all) {
            if (first == second) continue
            val places = all.associateWith { Files.createTempDirectory("of-$it-").toFile() }; val ra = places.getValue(Engine.RETROARCH); deviceIs(*places.values.toTypedArray()); round++
            for (id in all) { engine.store.undecide(id); for (key in listOf("src", "homes", "several", "open")) engine.store.setText("$key:$id", ""); engine.store.setText("due:$id", "-1"); engine.store.setFlag("looked:$id", true) }
            engine.store.setText("fronts", ""); engine.give(Engine.RETROARCH, ra.path, "RetroArch", byHand = false)
            val base = System.currentTimeMillis() - 400_000; val left = base + 60_000; val next = left + gap * 1_000
            fun home(id: String) = if (id == Engine.RETROARCH) File(ra, "mGBA") else places.getValue(id)
            fun saves(id: String, at: Long) { val path = layoutOfEach[id] ?: "New Game.srm"; writtenAt(File(home(id), path), at, 7); SaveSources.under(id).firstOrNull()?.marker?.invoke(path)?.let { writtenAt(File(home(id), it), at, 1) } }
            val steps = sortedMapOf<Long, MutableList<() -> Unit>>(); fun at(time: Long, what: () -> Unit) { steps.getOrPut(time) { mutableListOf() } += what }
            // The first finishes writing two seconds after it was left; the second writes while it is open.
            at(base) { engine.atOpen(app(first, first), base) }; at(left) { engine.used(first, base - 5_000, last = false, now = left) }; at(left + 2_000) { saves(first, left + 2_000) }
            at(next) { engine.atOpen(app(second, second), next) }; at(next + 9_000) { saves(second, next + 9_000) }; at(left + 30_000) { engine.used(first, base - 5_000, last = true, now = left + 30_000); repeat(2) { engine.sync() } }
            at(next + 60_000) { engine.used(second, next - 5_000, last = false, now = next + 60_000) }; at(next + 90_000) { engine.used(second, next - 5_000, last = true, now = next + 90_000); repeat(2) { engine.sync() } }
            steps.values.forEach { it.forEach { step -> step() } }
            for (id in listOf(first, second)) if (id != Engine.RETROARCH && engine.given(id)?.contains(home(id).name) != true || id != Engine.RETROARCH && engine.homesOf(id).size > 1)
                wrong += "$first, $gap s, $second: $id is in ${engine.homesOf(id).map { it.replace('\\', '/').takeLast(60) }}"
        }
        assertEquals(emptyList(), wrong, "of $round")
    }

    @Test
    fun `a folder of RetroArch's that an earlier version took for another emulator's is RetroArch's again at the first look, with no file written`() {
        val third = pokeAndRetroArch(); save(saves, "mGBA/Other.srm", 8); until("the other is in step") { lookNow(); server.saves.any { it.romId == 6L } && !engine.busy }
        val own = engine.given("pokedaisy")!!; val folder = third.parentFile.invariantSeparatorsPath; val sent = server.uploads
        fun taken(main: Boolean) {
            if (main) engine.store.setText("src:pokedaisy", folder) else engine.store.setText("homes:pokedaisy", folder)
            engine.homeBook("pokedaisy").use("Third", folder); engine.homeBook("pokedaisy").saw("Third", third.lastModified())
        }
        fun files() = listOf(saves, pokeFile.parentFile).flatMap { it.walkTopDown().filter(File::isFile) }.associate { it.path to (it.lastModified() to it.readBytes().toList()) }
        // Beside its own, as it was found on a handheld. RetroArch's save is a newer one than the server's.
        taken(main = false); writtenAt(third, System.currentTimeMillis() - 200_000, 92)
        // Recorded as well: a save of PokeDaisy's put in there, of a game RetroArch has in another folder. It stays, and is nobody's.
        val stray = writtenAt(File(third.parentFile, "Other.sav"), System.currentTimeMillis() - 100_000, 44); engine.ledger.capture("pokedaisy:6", stray, "Other.prsave")
        val was = files(); lookNow()
        fun other() = engine.snapshot.value.statuses.filter { it.title == "Other" }.map { Triple(it.source, it.path, it.state) }
        assertEquals(listOf(Triple(null, "mGBA/Other.srm", GameState.IN_SYNC)), other(), soFar()); assertEquals(null, engine.ledger.look("pokedaisy:6")?.sourcePath)
        assertEquals(listOf(own), engine.homesOf("pokedaisy")); assertEquals(was, files(), "a file was written"); assertTrue(engine.snapshot.value.needUser.isEmpty(), soFar())
        until("the newer save goes up") { lookNow(); server.uploads == sent + 1 && !engine.busy }; assertEquals(was, files()); assertEquals(null, engine.homeBook("pokedaisy").mainOf("Third"))
        assertTrue(engine.snapshot.value.statuses.none { it.state in setOf(GameState.WAITING_FOR_EMULATOR, GameState.CONFLICT) }, soFar())
        // In place of its own: it is looked for anew, and RetroArch's save stays RetroArch's.
        taken(main = true); lookNow(); assertFalse(same(engine.given("pokedaisy"), third.parentFile), "${engine.given("pokedaisy")}"); lookNow()
        assertEquals(was, files()); assertEquals(GameState.IN_SYNC, engine.snapshot.value.statuses.single { it.title == "Third" }.state, soFar())
    }

    @Test
    fun `beside the games, a save that is followed for one emulator is never taken for another's, and each one's own is found`() = besideTheGames("melonds", "pokedaisy")

    @Test
    fun `and the other way round, a save that is followed for one emulator beside the games is never taken for another's`() = besideTheGames("pokedaisy", "melonds")

    private fun besideTheGames(first: String, second: String) {
        val theirs = "Followed by $first"; val mine = "Mine of $second"
        val here = Files.createTempDirectory("beside").toFile(); val roms = File(here, "nds").apply { mkdirs() }; Engine.installedForTest = { listOf(app("melonds", "melonDS"), app("pokedaisy", "PokeDaisy")) }; deviceIs(here)
        for (id in listOf(first, second)) { engine.store.undecide(id); for (key in listOf("src", "homes", "several", "open")) engine.store.setText("$key:$id", ""); engine.store.setText("due:$id", "-1"); engine.store.setFlag("looked:$id", true); engine.homeBook(id).clear() }
        engine.store.setText("fronts", ""); val base = System.currentTimeMillis() - 500_000; val left = base + 60_000; val own = Files.createTempDirectory("own-$second").toFile()
        for ((at, name) in listOf(theirs, mine).withIndex()) { if (server.games.none { it.name == name }) server.games += FakeServer.Game(77L + at, "nds", name); File(roms, "$name.nds").writeBytes(contents(name)); server.gameData[name] = contents(name) }
        addGames(here.path); engine.library.refreshNow(); engine.give(first, roms.path, first, byHand = false); engine.give(second, own.path, second, byHand = false)
        val followed = writtenAt(File(roms, "$theirs.sav"), base - 100_000, 5); until("the save of $first is followed") { engine.sync(); engine.ledger.records().any { (key, record) -> key == "$first:77" && record.sourcePath != null } }
        // The first one's save is written while the second alone is open: by the first in the background, or by hand.
        engine.atOpen(app(second, second), base); writtenAt(followed, base + 30_000, 6)
        engine.used(second, base - 5_000, last = false, now = left); engine.used(second, base - 5_000, last = true, now = left + 30_000); repeat(2) { engine.sync() }
        assertEquals(listOf(own.canonicalPath), engine.homesOf(second).map { File(it).canonicalPath }, "$first follows it, and $second took it. $first in ${engine.homesOf(first)}, its records ${engine.ledger.records().filter { it.key.startsWith("$first:") }.map { it.key + " " + it.value.sourcePath }}, " + soFar())
        // One of its own in the very same folder is found there, and the followed one stays the first one's.
        engine.atOpen(app(second, second), base + 200_000); writtenAt(File(roms, "$mine.sav"), base + 230_000, 7)
        engine.used(second, base + 195_000, last = false, now = base + 240_000); engine.used(second, base + 195_000, last = true, now = base + 270_000); repeat(2) { engine.sync() }
        assertTrue(engine.homesOf(second).any { File(it).canonicalPath == roms.canonicalPath }, "$second saved beside its game, and was not found: ${engine.homesOf(second)}")
        assertTrue(engine.ledger.records().none { (key, record) -> key.startsWith("$second:") && record.sourcePath == "$theirs.prsave" }, "$second follows the save of $first as well")
    }

    @Test
    fun `an emulator that saves in a folder of its own inside RetroArch's is still found there`() {
        val third = pokeAndRetroArch(); Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch"), app("ppsspp", "PPSSPP")) }; deviceIs(saves)
        val base = System.currentTimeMillis() - 300_000; val psp = app("ppsspp", "PPSSPP"); engine.atOpen(psp, base); writtenAt(File(saves, "psp/PSP/SAVEDATA/ULUS10025DATA00/DATA.BIN"), base + 20_000, 7)
        engine.used("ppsspp", base - 5_000, last = false, now = base + 40_000); engine.used("ppsspp", base - 5_000, last = true, now = base + 70_000); repeat(3) { engine.sync() }
        assertTrue(engine.given("ppsspp")?.replace('\\', '/')?.contains("saves") == true && "psp" in engine.given("ppsspp")!!, "${engine.given("ppsspp")}: " + soFar()); assertTrue(third.isFile)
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
        addGames(games.path); engine.library.refreshNow(); engine.sync()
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
    fun `a save folder picked for one game inside the emulator is that game's save, wherever it is and whatever it is called`() {
        val number = 0x0100ABCD12340000L; val name = "%016X".format(number)
        val file = java.nio.ByteBuffer.allocate(0x80 + 0x30 + 0x40 + 10).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        file.putInt(0, 0x0150554E); file.putLong(8, 0x80); file.putInt(0x48, 1); file.putLong(0xB0, number)
        File(games, "switch/Mina.nup").apply { parentFile.mkdirs(); writeBytes(file.array()) }
        server.games += FakeServer.Game(31, "switch", "Mina")
        val own = Files.createTempDirectory("peanuts").toFile(); val peanuts = app("peanuts", "Peanuts Native"); Engine.installedForTest = { listOf(peanuts) }
        save(own, "$name/saveData.yc", 3); File(own, "$name.lock").createNewFile()
        engine.store.setText("src:peanuts", own.path); engine.store.setChosen("peanuts", true)
        addGames(games.path); engine.library.refreshNow(); engine.sync()
        assertEquals(mapOf("Mina" to GameState.SENT), statesOf())
        // In the emulator a folder of the user's own choosing is picked for this game. The emulator copies the save there and the
        // game is played on: the new save is written there, and the old copy stays where it was.
        // The folder picked lies inside the folder RetroArch's own settings name for its saves, as on the handheld this was seen on.
        val card = Files.createTempDirectory("card").toFile()
        File(card, "saves").mkdirs(); engine.give(Engine.RETROARCH, File(card, "saves").path, "RetroArch")
        engine.atOpen(peanuts); val opened = System.currentTimeMillis(); started("Mina")
        File(card, "saves/Peanuts/Mina.work").mkdirs(); File(card, "saves/Peanuts").mkdirs(); File(card, "saves/Peanuts/Mina.lock").createNewFile()
        val played = written(card, "saves/Peanuts/Mina/saveData.yc", 9)
        engine.changedForTest = { card.walkTopDown().filter { it.isFile }.associate { it.invariantSeparatorsPath.let { p -> if (p.startsWith("/")) p else "/$p" } to it.lastModified() } }
        engine.used("peanuts", opened); repeat(2) { engine.sync() }
        assertEquals(mapOf("%016X".format(number) to File(card, "saves/Peanuts/Mina").invariantSeparatorsPath), engine.gameHomes("peanuts"), "the picked folder was not tied to the game that was played")
        settled(card)
        // The app never saw what lay there before the emulator was opened, so it asks, once: that a save was copied there first is not known to it.
        assertEquals(listOf("Mina"), engine.snapshot.value.needUser.map { it.title }, soFar()); assertEquals(1, server.saves.count { it.romId == 31L })
        engine.choose(engine.snapshot.value.needUser.single(), Choice.MINE); until("the choice is on the server") { lookNow(); server.saves.count { it.romId == 31L } == 2 }
        // It is that game's save: it goes up as the game's save, under the name it has on every device.
        val sent = io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(server.saves.last { it.romId == 31L }.data)
        assertEquals(setOf("$name/saveData.yc"), sent.keys, "the save in the picked folder did not go up as the game's")
        assertTrue(sent.values.single().contentEquals(played.readBytes()), "what went up is not the save that was just made: " + engine.snapshot.value.statuses.filter { it.source == "peanuts" } + " | " + engine.activity.entries().takeLast(4).map { it.second } + " | uploads of it: " + server.saves.count { it.romId == 31L })
        assertEquals(listOf(GameState.IN_SYNC), engine.snapshot.value.statuses.filter { it.source == "peanuts" }.map { it.state }.distinct().let { if (it == listOf(GameState.SENT)) listOf(GameState.IN_SYNC) else it })
        // A save of the game made on another device comes to the folder the game is played from here, not to the old copy.
        val newer = ByteArray(400) { 77 }
        server.hold(31, server.saves.last { it.romId == 31L }.slot, server.saves.last { it.romId == 31L }.fileName, io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("$name/saveData.yc" to newer)))
        engine.sync()
        assertTrue(played.readBytes().contentEquals(newer), "the save from the other device did not come to the picked folder")
        // A folder with that mark beside it while no game is known to be played is nobody's: nothing is tied by a guess.
        assertEquals(1, engine.gameHomes("peanuts").size)
        // The folder is the emulator's that saved in it, wherever it lies.
        assertEquals("peanuts", engine.ownerOf(File(card, "saves/Peanuts/Mina").invariantSeparatorsPath))
    }

    /** What came of a save made in a folder that was not the one followed. [there]: the file in it now, [left]: the one in the folder before. */
    private class Came(val sent: Int, val asked: List<String>, val there: ByteArray, val left: ByteArray)
    private fun saveOf(byte: Int) = ByteArray(400) { (byte + it % 7).toByte() }
    /**
     * Fourth is followed in one folder, where the server's save (20) lies and before it another (10). In [other] lies [before], from long ago; Fourth is
     * played from there and saved (90). melonDS and PokeDaisy, whose folder is only found by what they write.
     */
    private fun playedElsewhere(id: String, before: Int?): Came {
        server.games += FakeServer.Game(8, "nds", "Fourth"); server.games += FakeServer.Game(9, "nds", "Fifth"); val app = app(id, id); Engine.installedForTest = { listOf(app) }
        for (name in listOf("Fourth", "Fifth")) { File(games, "nds/$name.nds").apply { parentFile.mkdirs(); writeBytes(contents(name)) }; server.gameData[name] = contents(name) }
        val main = File(games, "followed"); val other = File(games, "other"); fun put(folder: File, name: String, byte: Int, ago: Long) = File(folder, "$name.sav").apply { parentFile.mkdirs(); writeBytes(saveOf(byte)); setLastModified(System.currentTimeMillis() - ago) }
        put(main, "Fifth", 70, 900_000); val left = put(main, "Fourth", 10, 900_000); addGames(games.path); engine.library.refreshNow(); engine.give(id, main.path, id, byHand = false)
        fun ups() = server.saves.count { it.romId == 8L }
        until("the first is up") { lookNow(); ups() == 1 }; put(main, "Fourth", 20, 600_000); until("the second is up") { lookNow(); ups() == 2 }
        if (before != null) put(other, "Fourth", before, if (before == 30) 100_000 else 800_000); engine.sync()
        engine.atOpen(app); val opened = System.currentTimeMillis(); Thread.sleep(30); val played = put(other, "Fourth", 90, 0); Thread.sleep(30); engine.used(id, opened); repeat(2) { engine.sync() }
        other.walkTopDown().filter { it.isFile }.forEach { it.setLastModified(System.currentTimeMillis() - 120_000) }; repeat(3) { lookNow() }
        return Came(ups() - 2, engine.snapshot.value.needUser.map { it.title }, played.readBytes(), left.readBytes())
    }

    @Test
    fun `a save of melonDS made where an older one lay is asked about, with nothing sent or written`() = goesOn("melonds", 10)

    @Test
    fun `a save of melonDS made where a newer one lay is asked about, with nothing sent or written`() = goesOn("melonds", 30)

    @Test
    fun `a save of melonDS made where none lay is asked about, with nothing sent or written`() = goesOn("melonds", null)

    @Test
    fun `a save of melonDS made where the same one lay goes up unasked`() = goesOn("melonds", 20)

    @Test
    fun `a save of PokeDaisy made where an older one lay is asked about, with nothing sent or written`() = goesOn("pokedaisy", 10)

    @Test
    fun `a save of PokeDaisy made where a newer one lay is asked about, with nothing sent or written`() = goesOn("pokedaisy", 30)

    @Test
    fun `a save of PokeDaisy made where none lay is asked about, with nothing sent or written`() = goesOn("pokedaisy", null)

    @Test
    fun `a save of PokeDaisy made where the same one lay goes up unasked`() = goesOn("pokedaisy", 20)

    /** What an emulator saves goes on from what lay in that very folder: only where it was the save that is in step is it the next version of it. */
    private fun goesOn(id: String, before: Int?) {
        val came = playedElsewhere(id, before); assertTrue(came.there.contentEquals(saveOf(90)), "the save just made was written over with ${came.there[0]}")
        assertEquals(if (before == 20) 1 to emptyList() else 0 to listOf("Fourth"), came.sent to came.asked, soFar())
        if (before != 20) assertTrue(came.left.contentEquals(saveOf(20)), "the save in the folder that was left was written over with ${came.left[0]}")
    }

    @Test
    fun `a save made in RetroArch's new folder, where an older one lay, is asked about, and nothing is sent or written`() = retroArchElsewhere(10)

    @Test
    fun `a save made in RetroArch's new folder, where none lay, is asked about, and nothing is sent or written`() = retroArchElsewhere(null)

    private fun retroArchElsewhere(before: Int?) {
        val main = folder("ra-old"); val other = folder("ra-new")
        fun put(folder: File, byte: Int, ago: Long) = File(folder, "mGBA/Game.srm").apply { parentFile.mkdirs(); writeBytes(saveOf(byte)); setLastModified(System.currentTimeMillis() - ago) }
        engine.give(Engine.RETROARCH, main.path, "RetroArch", byHand = false); retroArchSays(main); val left = put(main, 10, 900_000); until("the first is up") { lookNow(); server.saves.size == 1 }; put(main, 20, 600_000); until("the second is up") { lookNow(); server.saves.size == 2 }
        // RetroArch is given the other folder, and a game is played from there before the app has looked again.
        if (before != null) put(other, before, 800_000); val played = put(other, 90, 120_000); retroArchSays(other); repeat(3) { lookNow() }
        assertEquals(listOf("Game"), engine.snapshot.value.needUser.map { it.title }, soFar()); assertEquals(2, server.saves.size); assertTrue(played.readBytes().contentEquals(saveOf(90))); assertTrue(left.readBytes().contentEquals(saveOf(20)))
    }

    @Test
    fun `a save made in a folder that was picked for one game, where an older save lay, is asked about and written over nothing`() {
        // Recorded: Android says nothing of the folder; the card's save of three days ago is known to the server, and the newer one lies in app storage.
        server.games += FakeServer.Game(31, "switch", "Mina"); for (byte in listOf(44, 10)) server.hold(31, "pixelrelay-peanuts", "Mina.prsave", packed("Mina", byte))
        pickedBefore(mapOf("Mina" to 200_000L, "Second" to 200_000L, "Third" to 200_000L), there = 44) { app, folder, _ ->
            engine.grantsForTest = { emptyList() }; repeat(2) { engine.sync() }; assertTrue(engine.gameHomes("peanuts").isEmpty()); val before = server.saves.count { it.romId == 31L }
            val own = engine.treeForTest!!(engine.given("peanuts")!!)!!; fun inApp() = own.read("${code("Mina")}/save.dat")
            assertTrue(inApp().contentEquals(body(10)))
            // It grew out of the one on the card (44), and has more bytes in common with the other (10): so it was with the real files, 7606 bytes against 7441.
            val grown = body(10).also { for (at in it.indices) if (at % 2 == 0) it[at] = 61 }; fun apart(from: ByteArray) = grown.indices.count { grown[it] != from[it] }
            assertTrue(apart(body(10)) < apart(body(44)), "what a save holds would tell where it came from")
            val opened = System.currentTimeMillis(); engine.atOpen(app, opened); started("Mina"); File(folder, "save.dat").writeBytes(grown)
            engine.changedForTest = { folder.walkTopDown().filter { it.isFile }.associate { it.invariantSeparatorsPath.let { p -> if (p.startsWith("/")) p else "/$p" } to it.lastModified() } }
            engine.used("peanuts", opened); repeat(2) { engine.sync() }; File(folder, "save.dat").setLastModified(System.currentTimeMillis() - 120_000); repeat(3) { engine.sync(); until("quiet") { !engine.busy } }
            assertEquals(mapOf(code("Mina") to folder.invariantSeparatorsPath), engine.gameHomes("peanuts"), soFar()); assertEquals(listOf("Mina"), engine.snapshot.value.needUser.map { it.title }, soFar())
            assertEquals(before, server.saves.count { it.romId == 31L }, "it was sent as the newest"); assertTrue(inApp().contentEquals(body(10)), "the newer save in app storage was written over"); assertTrue(File(folder, "save.dat").readBytes().contentEquals(grown))
            // Settled once, it is one save again, and the next one made there goes up unasked.
            engine.choose(engine.snapshot.value.needUser.single(), Choice.MINE); // A look at the save states follows every look at the saves, on a thread of its own: it is waited for before the next look is asked for. Asked for anew every moment, the engine is never found at rest on a slow computer.
            until("the choice is on the server") { engine.sync(); until("quiet") { !engine.busy }; server.saves.count { it.romId == 31L } == before + 1 }
            val again = System.currentTimeMillis(); engine.atOpen(app, again); started("Mina"); File(folder, "save.dat").writeBytes(body(62)); engine.used("peanuts", again); File(folder, "save.dat").setLastModified(System.currentTimeMillis() - 120_000)
            until("the next one goes up") { engine.sync(); until("quiet") { !engine.busy }; server.saves.count { it.romId == 31L } == before + 2 }; assertTrue(engine.snapshot.value.needUser.isEmpty(), soFar())
        }
    }

    private val picks = listOf("Mina" to 0x0100ABCD12340000L, "Second" to 0x0100ABCD12350000L, "Third" to 0x0100ABCD12360000L)
    private fun code(game: String) = "%016X".format(picks.toMap().getValue(game))
    /** A save that holds something: every byte the same is taken for an empty one. */
    private fun body(byte: Int) = ByteArray(400) { (byte + it % 5).toByte() }
    private fun packed(game: String, byte: Int) = io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf(code(game) + "/save.dat" to body(byte)))
    /**
     * Peanuts Native with three games, saved in its app storage [ago] milliseconds ago each, and a folder that was picked for one of them before this
     * app came: under a name that says nothing, with the emulator's mark beside it since 100 seconds and [there] in it. Null: it is picked later.
     */
    private fun pickedBefore(ago: Map<String, Long>, there: Int?, then: (InstalledEmulator, File, () -> Unit) -> Unit) {
        for ((at, one) in picks.withIndex()) {
            val file = java.nio.ByteBuffer.allocate(0x80 + 0x30 + 0x40 + 10).order(java.nio.ByteOrder.LITTLE_ENDIAN); file.putInt(0, 0x0150554E); file.putLong(8, 0x80); file.putInt(0x48, 1); file.putLong(0xB0, one.second)
            File(games, "switch/${one.first}.nup").apply { parentFile.mkdirs(); writeBytes(file.array()) }; if (server.games.none { it.id == 31L + at }) server.games += FakeServer.Game(31L + at, "switch", one.first)
        }
        val root = Files.createTempDirectory("own").toFile(); val path = "/storage/emulated/0/Android/data/${packagesOf("peanuts").first()}/files/saves"; val card = Files.createTempDirectory("card").toFile()
        engine.treeForTest = { if (it.startsWith(path)) io.github.anakin06labs.pixelrelay.core.FileTree(File(root.path + it.removePrefix(path)).apply { mkdirs() }) else null }; engine.pairedForTest = true
        for ((game, before) in ago) { save(root, "${code(game)}/save.dat", 1).apply { writeBytes(body(10 + 10 * picks.indexOfFirst { it.first == game })); setLastModified(System.currentTimeMillis() - before) }; File(root, code(game) + ".lock").createNewFile() }
        val folder = File(card, "my things/x"); fun pick() { File(folder, "save.dat").apply { parentFile.mkdirs(); writeBytes(body(there ?: 60)); setLastModified(System.currentTimeMillis() - 90_000) }; File(folder.path + ".lock").apply { createNewFile(); setLastModified(System.currentTimeMillis() - 100_000) } }
        if (there != null) pick(); engine.grantsForTest = { packages -> if (folder.isDirectory && packages.any { it.startsWith("app.peanuts") }) listOf(folder.invariantSeparatorsPath) else emptyList() }
        val app = app("peanuts", "Peanuts Native"); Engine.installedForTest = { listOf(app) }; addGames(games.path); engine.library.refreshNow(); engine.give("peanuts", path, "Peanuts Native", byHand = false); engine.store.setFlag("live:peanuts", true)
        try { then(app, folder) { pick() } } finally { engine.treeForTest = null; engine.pairedForTest = null; engine.grantsForTest = null; engine.changedForTest = null }
    }
    private fun ofPeanuts() = engine.snapshot.value.statuses.filter { it.source == "peanuts" }.associate { it.title to engine.standOf(it) }
    private fun peanutsSays() = engine.tiles().single { it.id == "peanuts" }.let { it.mark to it.say }

    @Test
    fun `a folder picked for one game before this app came is that game's by the save in it, and a different one is asked about`() {
        // It holds an older save of Mina, known on the server; the emulator's own storage holds the newer one that came from there.
        server.games += FakeServer.Game(31, "switch", "Mina"); for (byte in listOf(44, 10)) server.hold(31, "pixelrelay-peanuts", "Mina.prsave", packed("Mina", byte))
        pickedBefore(mapOf("Mina" to 200_000L, "Second" to 200_000L, "Third" to 200_000L), there = 44) { _, folder, _ ->
            engine.sync(); assertEquals(mapOf(code("Mina") to folder.invariantSeparatorsPath), engine.gameHomes("peanuts"), soFar())
            val one = engine.snapshot.value.needUser.single(); assertEquals("Mina", one.title); assertEquals(Engine.Mark.NEEDS, peanutsSays().first); for (game in listOf("Second", "Third")) assertEquals(io.github.anakin06labs.pixelrelay.core.Stand.SYNCED, ofPeanuts()[game]?.stand, game)
            assertTrue(File(folder, "save.dat").readBytes().contentEquals(body(44)), "it was written over unasked")
            engine.choose(one, Choice.THEIRS); repeat(2) { engine.sync() }; assertTrue(File(folder, "save.dat").readBytes().contentEquals(body(10)), "what was picked did not come to the folder the game reads"); assertEquals(Engine.Mark.SYNCED, peanutsSays().first, soFar())
        }
    }

    @Test
    fun `while it is not known for which game a folder was picked only the games saved since are called synced, and one save in that game settles it for all`() {
        pickedBefore(mapOf("Mina" to 200_000L, "Second" to 50_000L, "Third" to 200_000L), there = 60) { app, folder, _ ->
            repeat(2) { engine.sync() }; assertTrue(engine.gameHomes("peanuts").isEmpty()); assertEquals(3, server.saves.count { it.romId in 31L..33L }, "a save did not go up"); assertTrue(engine.snapshot.value.needUser.isEmpty())
            val unseen = io.github.anakin06labs.pixelrelay.core.Because.UNSEEN; val proven = io.github.anakin06labs.pixelrelay.core.Because.PROVEN
            fun how() = picks.map { ofPeanuts()[it.first]?.because }
            assertEquals(listOf(unseen, proven, unseen), how(), soFar()); assertFalse(peanutsSays().first == Engine.Mark.SYNCED); assertFalse(engine.allInSync("peanuts")); assertNull(engine.needOf("peanuts"))
            assertTrue(File(folder, "save.dat").readBytes().contentEquals(body(60)))
            // A new start of the app knows it still.
            engine.sync(); assertEquals(listOf(unseen, proven, unseen), how())
            // Mina is played: what it saves is written in the picked folder.
            val opened = System.currentTimeMillis(); engine.atOpen(app, opened); started("Mina"); File(folder, "save.dat").writeBytes(body(61))
            engine.changedForTest = { folder.walkTopDown().filter { it.isFile }.associate { it.invariantSeparatorsPath.let { p -> if (p.startsWith("/")) p else "/$p" } to it.lastModified() } }
            engine.used("peanuts", opened); repeat(3) { engine.sync() }
            assertEquals(mapOf(code("Mina") to folder.invariantSeparatorsPath), engine.gameHomes("peanuts"), soFar()); assertEquals(proven, ofPeanuts()["Second"]?.because); assertEquals(proven, ofPeanuts()["Third"]?.because, "one game's folder is known, and the others are still in doubt")
        }
    }

    @Test
    fun `a folder that is picked later is seen as the emulator is opened, and one that is no save's folder says nothing`() {
        pickedBefore(picks.associate { it.first to 200_000L }, there = null) { app, folder, pick ->
            repeat(2) { engine.sync() }; assertEquals(Engine.Mark.SYNCED, peanutsSays().first, soFar())
            // Given to the emulator, with no mark of its own beside it: games, or anything.
            folder.mkdirs(); File(folder, "readme.txt").writeText("x"); engine.atOpen(app); assertEquals(Engine.Mark.SYNCED, peanutsSays().first)
            pick(); engine.atOpen(app); assertFalse(peanutsSays().first == Engine.Mark.SYNCED, "called synced from a folder the game may not read")
            // The pick is taken back.
            File(folder.path + ".lock").delete(); engine.sync(); assertEquals(Engine.Mark.SYNCED, peanutsSays().first, soFar())
        }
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
        File(beside, "Pok\u00e9mon Test (v2.1).gba").apply { parentFile.mkdirs(); writeBytes(contents("Pok\u00e9mon Test (v2.1)")) }; server.gameData["Pok\u00e9mon Test (v2.1)"] = contents("Pok\u00e9mon Test (v2.1)")
        save(beside, "pokedaisy-backups/Pok\u00e9mon Test (v2.1).backup-1.srm", 3); save(beside, "Pok\u00e9mon Test (v2.1).backup-2.srm", 4)
        engine.store.setText("src:pokedaisy", own.path); engine.store.setChosen("pokedaisy", true)
        addGames(games.path); engine.library.refreshNow(); engine.sync()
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
        assertTrue(engine.snapshot.value.needUser.isEmpty())
    }

    @Test
    fun `an emulator still waiting for its first save is told to save once when it opens`() {
        melonDsHere(apart = true)
        engine.sync()
        assertEquals("Save once to start syncing", engine.atOpen(app("melonds", "melonDS"))!!.line)
    }

    // ---- PR-SYNC-5 ----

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

    // ---- PR-SETUP-1, PR-SYNC-7, PR-SYNC-1 ----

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
    fun `nothing of the old server is left after another is connected`() {
        save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); engine.library.refreshNow()
        assertEquals(1, server.uploads); assertTrue(engine.rememberedRoms()!!.isNotEmpty())
        engine.store.pins = setOf("5-pixelrelay|12")
        // The new one cannot be reached at first: the old one's games are not taken for its own.
        server.saves.clear(); server.down = true
        engine.disconnect(); engine.connect("http://other.test", "token", "this-device")
        assertNull(engine.rememberedRoms()); assertEquals(emptySet(), engine.store.pins)
        engine.sync(); engine.library.refreshNow()
        assertTrue(engine.library.flow.value.games.none { it.onServer }, "a game of the old server is shown as this one's")
        assertTrue(engine.snapshot.value.statuses.none { engine.calledSynced(it) }, "a save is called synced with a server that never had it")
        server.down = false; engine.sync()
        assertEquals("Game.srm", server.saves.single().fileName.let { if (it.startsWith("Game")) "Game.srm" else it })
    }

    @Test
    fun `saves sync from the first look after a server is connected, with no plan`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync()
        assertEquals(1, server.uploads)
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

    // ---- PR-SCREEN-3, PR-SCREEN-5 ----

    private val raHere get() = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)

    @Test
    fun `an emulator's mark is the worst of its games`() {
        retroArchOpen()
        assertEquals(Engine.Mark.SYNCED, engine.tiles(listOf(raHere)).single().mark)
        // A save for a game the server lacks, whose game file is here: the game is not looked after, and changes nothing here (PR-GAME-3).
        rom("gba/Only here.gba"); rom("gba/Game.gba"); rom("gba/Other.gba"); addGames(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        assertEquals(Engine.Mark.SYNCED, engine.tiles(listOf(raHere)).single().mark)
        // A clash as well: that is the worst.
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        assertEquals(Engine.Mark.NEEDS, engine.tiles(listOf(raHere)).single().mark)
    }

    @Test
    fun `a game's card and its emulator's card never disagree on what needs the user`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        rom("gba/Only here.gba"); rom("gba/Game.gba"); rom("gba/Other.gba"); addGames(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        // However the games stand: with a clash or without.
        for (clash in listOf(false, true)) {
            if (clash) { server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync() }
            val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
            val cards = engine.pageGames(entries, Engine.RETROARCH).filter { engine.markOf(it) == Engine.Mark.NEEDS }.map { it.title }.sorted()
            assertEquals(engine.partsOf(Engine.RETROARCH).needs.map { it.title }.distinct().sorted(), cards, "clash $clash")
            assertEquals(listOfNotNull("Game".takeIf { clash }), cards)
            // The game that is missing on the server has no mark at all.
            assertTrue(engine.pageGames(entries, Engine.RETROARCH).first { it.title == "Only here" }.let { it.missing && engine.markOf(it) == null })
        }
    }

    @Test
    fun `Home has one card for each emulator the app can look after, and one that needs the player keeps its place`() {
        retroArchOpen()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        val tiles = engine.tiles(listOf(app("melonds", "melonDS"), raHere, app("eden", "Eden")))
        // The one with a choice to make is marked where it stands: it is not moved to the front.
        assertEquals(listOf("melonds", Engine.RETROARCH), tiles.map { it.id })
        assertEquals(Engine.Mark.NEEDS, tiles.single { it.id == Engine.RETROARCH }.mark)
        // On Home the cards stand in the order of the list of supported emulators, whatever order they were found in.
        val order = Emulators.known.map { it.id }
        val cards = HomePage.cards(tiles, order)
        assertEquals(tiles.map { it.id }.sortedBy(order::indexOf), cards.map { it.id })
        assertEquals(Sign.NEEDS, cards.single { it.id == Engine.RETROARCH }.sign)
        assertEquals(cards.map { it.id }, HomePage.cards(tiles.reversed(), order).map { it.id })
    }

    @Test
    fun `a card never changes its place on Home`() {
        val installed = listOf(app("melonds", "melonDS"), retroArchOpen(), app("ppsspp", "PPSSPP"))
        fun order() = engine.tiles(installed).map { it.id }
        val before = order()
        rom("gba/Game.gba"); addGames(roms.path); engine.library.refreshNow()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        assertEquals(Engine.Mark.NEEDS, engine.tiles(installed).first { it.id == Engine.RETROARCH }.mark)
        assertEquals(listOf("melonds", Engine.RETROARCH, "ppsspp"), before)
        assertEquals(before, order())
    }

    @Test
    fun `as the app opens, an emulator's card has no mark until the games here have been read, and then the right one`() {
        val installed = listOf(retroArchOpen())
        rom("gba/Game.gba"); addGames(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Game.srm", 9); engine.sync()
        val closed = engine.tiles(installed)
        assertTrue(closed.single().words.isNotEmpty())
        assertTrue(closed.single().at > 0)
        // Opened again: nothing has been read, and nothing has been asked.
        val opened = Engine.forTest(RuntimeEnvironment.getApplication())
        assertFalse(opened.library.flow.value.read)
        assertEquals(listOf(tileOf(Engine.RETROARCH, "RetroArch", null, "", false)), opened.tiles(installed))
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
    fun `an emulator's saves are what needs the user, then the others, and none of a game that is missing on the server`() {
        retroArchOpen()
        rom("gba/Only here.gba"); rom("gba/Game.gba"); rom("gba/Other.gba"); addGames(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Other.srm", 5); save(saves, "mGBA/Only here.srm", 9); engine.sync()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        val parts = engine.partsOf(Engine.RETROARCH)
        assertEquals(listOf("Game"), parts.needs.map { it.title })
        assertEquals(listOf("Other"), parts.saves.map { it.title }.sorted())
    }

    @Test
    fun `a game that is missing on the server has no state, on its emulator's card or anywhere, and never asks`() {
        retroArchOpen()
        rom("gba/Only here.gba"); rom("gba/Game.gba"); rom("gba/Other.gba"); addGames(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); engine.sync()
        assertEquals(emptyList(), engine.partsOf(Engine.RETROARCH).needs.map { it.title })
        assertTrue(engine.partsOf(Engine.RETROARCH).saves.none { it.title == "Only here" })
        // No count of games that are missing on the server: the emulator's card stands as it stood.
        engine.tiles(listOf(raHere)).single().let { assertEquals(Engine.Mark.SYNCED, it.mark); assertFalse("server" in it.words, it.words) }
        // A clash beside it is what the card speaks of.
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        assertEquals(Engine.Mark.NEEDS to "1 game needs your decision", engine.tiles(listOf(raHere)).single().let { it.mark to it.words })
    }

    @Test
    fun `Played is the games played in the emulator, the one played last first, a game with only a save state among them and none that is missing on the server`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        rom("gba/Game.gba"); rom("gba/Other.gba"); rom("gba/Only here.gba"); rom("gba/Never played.gba"); rom("snes/Third.sfc"); addGames(roms.path); engine.library.refreshNow()
        save(saves, "mGBA/Only here.srm", 9); save(saves, "mGBA/Other.srm", 5); engine.sync()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        statesAre(listOf(io.github.anakin06labs.pixelrelay.core.StateStatus(7, "Third", "snes", "0", "Snes9x/Third.state", io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, "", 10, 5_000, true)))
        val items = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items
        assertTrue(items.any { it.title == "Never played" && !it.played }, "On device lacks one never played")
        for (order in listOf(items, items.reversed(), items.shuffled(kotlin.random.Random(3)))) {
            val played = EmulatorPage.listed(EmulatorPage.Tab.PLAYED, order)
            assertEquals(setOf("Game", "Other", "Third"), played.map { it.title }.toSet())
            assertTrue(played.none { it.sign == null }, "a played game says nothing of how it stands")
            // What needs the player is not moved to the front: only when a game was played counts.
            assertEquals(played.map { it.at }.sortedDescending(), played.map { it.at })
        }
        assertEquals(Sign.NEEDS, items.single { it.title == "Game" }.sign)
        // The game that is missing on the server is under "On device" only, in its place in the order, with no mark; and the page lists no save without a game.
        val device = EmulatorPage.listed(EmulatorPage.Tab.DEVICE, items)
        assertEquals(listOf("Game", "Never played", "Only here", "Other", "Third"), device.map { it.title })
        assertTrue(device.single { it.title == "Only here" }.let { it.missing && it.sign == null && !it.played })
        // While the emulator's sync is off, its games are listed as usual and carry no mark.
        val off = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = true).items
        assertEquals(items.map { it.title }, off.map { it.title }); assertTrue(off.all { it.sign == null })
    }

    @Test
    fun `a game with no save yet carries the gray mark on its card and its row, as on its page`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
        val items = engine.emulatorModel(entries, Engine.RETROARCH, off = false).items.filter { !it.onServer }
        // "Game" was played and is synced: the tick. Every other game here is on the server too and was never played: the gray mark.
        assertEquals(Sign.SYNCED, items.single { it.title == "Game" }.sign)
        val never = items.filter { !it.played && !it.missing }
        assertTrue(never.isNotEmpty(), "no game here was never played: " + items.map { it.title })
        assertTrue(never.all { it.sign == Sign.WAITING }, never.map { it.title to it.sign }.toString()); assertEquals(SignTone.QUIET, Sign.WAITING.tone)
        // The card, the row and the page say it by the one rule.
        assertEquals(Sign.WAITING, GamePage.sign(off = false, played = false, mark = null, downloading = false))
        // While the emulator's sync is off no game carries a mark, played or not.
        assertTrue(engine.emulatorModel(entries, Engine.RETROARCH, off = true).items.all { it.sign == null })
        // While its saves cannot be got at, how a game stood says nothing: none is called synced, and one with no save yet stays gray (PR-SYNC-5.2).
        val unread = engine.emulatorModel(entries, Engine.RETROARCH, off = false, unread = true).items.filter { !it.onServer }
        assertEquals(Sign.NEEDS, unread.single { it.title == "Game" }.sign); assertTrue(unread.filter { !it.played && !it.missing }.all { it.sign == Sign.WAITING })
        fun facts(vararg choose: BottomCards.Emulator) = BottomCards.Facts(choose = choose.toList())
        assertTrue(facts(BottomCards.Emulator("retroarch", "RetroArch", Engine.OUT_OF_REACH, unreachable = true)).unread("retroarch")); assertTrue(BottomCards.Facts(locked = listOf(BottomCards.Emulator("ppsspp", "PPSSPP"))).unread("ppsspp"))
        assertFalse(facts(BottomCards.Emulator("retroarch", "RetroArch", "No new saves here")).unread("retroarch")); assertFalse(facts(BottomCards.Emulator("retroarch", "RetroArch", Engine.OUT_OF_REACH, unreachable = true)).unread("ppsspp"))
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
        assertEquals("", savedShort(0, now, zone, us)); assertEquals("", savedLong(0, now, zone, us)); assertEquals("", savedDay(0, now, zone, us))
        // On a card: the console, then the day it was last saved, never a time of day. One never played has only the first, and nothing says how it stands in words.
        fun day(text: String) = savedDay(at(text), now, zone, us)
        assertEquals(listOf("Today", "Today", "Yesterday", "20 Dec", "31 Dec 2025"), listOf("2026-12-22T16:30:00", "2026-12-22T00:00:00", "2026-12-21T23:59:00", "2026-12-20T23:00:00", "2025-12-31T10:00:00").map(::day))
        val played = EmulatorPage.Item("gba/Game.gba", "Game", "gba", played = true, at = at("2026-12-20T23:00:00"))
        assertEquals("GBA · 20 Dec", EmulatorPage.line(played, false, null) { savedDay(it, now, zone, us) }.text)
        assertEquals("GBA", EmulatorPage.line(played.copy(played = false, at = 0), false, null) { savedDay(it, now, zone, us) }.text)
        // The emulator's page and Search on Home give their cards the day, and the tile of a save last synced its time as well: the save beside it may be of the same day.
        val src = "src/main/kotlin/io/github/anakin06labs/pixelrelay/app/"
        assertTrue("{ at: Long -> savedDay(at) }" in File(src + "EmulatorPage.kt").readText() && "::savedDay" in File(src + "HomePage.kt").readText() && "tileTime(good?.seenAtMillis), \"Last synced\"" in File(src + "BottomCard.kt").readText())
    }

    @Test
    fun `every mark has a shape and a color of its own, and is read easily on its card`() {
        assertEquals(Engine.Mark.entries.toSet(), MarkLook.entries.map { it.mark }.toSet())
        assertEquals(MarkLook.entries.size, MarkLook.entries.map { it.icon }.toSet().size, "two marks have one shape")
        assertEquals(MarkLook.entries.size, MarkLook.entries.map { it.spoken }.toSet().size, "two marks are said alike")
        fun light(color: androidx.compose.ui.graphics.Color): Double {
            fun part(v: Float) = if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            return 0.2126 * part(color.red) + 0.7152 * part(color.green) + 0.0722 * part(color.blue)
        }
        fun apart(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color) = listOf(light(a), light(b)).sorted().let { (low, high) -> (high + 0.05) / (low + 0.05) }
        val dark = Px.dark
        try {
            for (theme in listOf(true, false)) {
                Px.dark = theme
                assertEquals(MarkLook.entries.size, MarkLook.entries.map { it.color() }.toSet().size, "two marks have one color")
                for (look in MarkLook.entries) for ((name, ground) in listOf("card" to Px.Card, "panel" to Px.Panel)) apart(look.color(), ground).let { assertTrue(it >= 4.5, "$look on a $name, dark $theme: $it") }
            }
        } finally { Px.dark = dark }
    }

    // ---- PR-SCREEN-5, a game's history ----

    /** A game's page as it is opened for an emulator: that emulator's rows, and the other emulators that saved the game. */
    private fun pageNow(emulator: String, title: String = "Game"): GameHistory {
        val saves = engine.snapshot.value.statuses.filter { it.title == title }
        return historyFor(engine, emulator, saves, engine.states.value.filter { it.title == title }, engine.serverHistory(listOf(5L), saves)!!)
    }
    private fun historyNow(title: String = "Game"): List<HistoryRow> = pageNow(Engine.RETROARCH, title).rows

    /** One game saved in two emulators on this device, RetroArch and PokeDaisy, each with its save on the server. */
    private fun savedInTwo() {
        retroArchOpen()
        val poke = Files.createTempDirectory("poke").toFile()
        Engine.installedForTest = { listOf(raHere, app("pokedaisy", "PokeDaisy")) }
        save(poke, "saves/Game.sav", 7); engine.give("pokedaisy", File(poke, "saves").invariantSeparatorsPath, "PokeDaisy")
        val line = engine.slotOf(SaveSources.under("pokedaisy").first())
        until("PokeDaisy's save is sent") { engine.sync(); server.saves.any { it.romId == 5L && it.slot == line } && !engine.snapshot.value.running }
        assertEquals(setOf(null, "pokedaisy"), engine.snapshot.value.statuses.filter { it.title == "Game" }.map { it.source }.toSet())
    }

    @Test
    fun `a game's page shows the saves of the emulator it was opened from, and none of another emulator's`() {
        savedInTwo()
        val daisy = pageNow("pokedaisy"); val retro = pageNow(Engine.RETROARCH)
        // PokeDaisy's page: its own save and nothing of RetroArch's, with one in use.
        assertTrue(daisy.rows.isNotEmpty() && daisy.rows.all { it.by == "PokeDaisy" && it.status?.source == "pokedaisy" }, daisy.rows.joinToString { it.by + " " + it.name })
        assertEquals(1, daisy.rows.count { it.current })
        // RetroArch's page: its own, and nothing of PokeDaisy's.
        assertTrue(retro.rows.isNotEmpty() && retro.rows.all { it.by == "mGBA" && it.status?.source == null }, retro.rows.joinToString { it.by + " " + it.name })
        assertEquals(1, retro.rows.count { it.current })
        // No row is on both, and together they are every save of the game that is on the server.
        assertTrue(daisy.rows.map { it.id }.intersect(retro.rows.map { it.id }.toSet()).isEmpty())
        assertEquals(server.saves.filter { it.romId == 5L }.map { io.github.anakin06labs.pixelrelay.core.RommClient.md5(it.data) }.toSet().size, (daisy.rows + retro.rows).count { it.server != null })
        // Save states go the same way: each emulator's on its own page.
        fun state(source: String?, path: String) = io.github.anakin06labs.pixelrelay.core.StateStatus(5, "Game", "gba", "0", path, io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, "", 10, 1, false, source)
        statesAre(listOf(state(null, "mGBA/Game.state"), state("pokedaisy", "4b3d4957/ss0")))
        assertEquals(listOf("ss0"), pageNow("pokedaisy").rows.filter { it.state }.map { it.name }); assertEquals(listOf("Game.state"), pageNow(Engine.RETROARCH).rows.filter { it.state }.map { it.name })
        // A game's details are read for the emulator, and list, mark and date by that emulator's saves only; the bar of its page is that emulator's.
        val games = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Games.kt").readText().replace("\r\n", "\n")
        val page = games.substringAfter("internal fun gameView(").substringBefore("\n}\n") + games.substringAfter("fun GameScreen(").substringBefore("\n}\n")
        for (part in listOf("historyFor(engine, owner, saves, states,", "engine.games(parts, owner)", "saveOwner(Entry(it.platform.orEmpty(), it.title, null, it)) == owner", "played = game?.takeIf { it.played }?.at?.let { savedLong(it) }")) assertTrue(part in page, "a game's page lacks: $part")
    }

    @Test
    fun `the time beside Synced is that of the save in use, also after an earlier one was put back`() {
        val app = retroArchOpen(); roms("Game"); val file = File(saves, "mGBA/Game.srm"); Thread.sleep(1_100); save(saves, "mGBA/Game.srm", 9); engine.sync(); until("it is sent") { server.uploads == 3 && !engine.snapshot.value.running }
        fun status() = engine.snapshot.value.statuses.single { it.title == "Game" }
        val newest = historyNow().single { it.current }; val earlier = historyNow().first { !it.current && it.localHash != null }
        assertTrue(earlier.at < newest.at)
        fun agrees(row: HistoryRow, case: String) {
            assertEquals(row.at, engine.usedAt(status()), case); assertEquals(row.at, GamePage.timeOf(historyNow(), null, 99), case); assertEquals(row.at, GamePage.timeOf(emptyList(), engine.usedAt(status()), 99), "$case, before its saves are listed")
            Foreground.frontForTest = { retroArchApp }; engine.atOpen(app); assertEquals(row.at, engine.diskoFacts(app, engine.light(app)).synced.single { it.name == "Game" }.at, "$case, at Disko over the menu")
            started("Game"); engine.light(app)!!.let { assertEquals(Engine.Light.Say.SYNCED, it.say, case); assertEquals(row.at, it.syncedAt, "$case, at Disko over the game") }; engine.play.clear(); Foreground.frontForTest = { "home" }
        }
        agrees(newest, "as it was saved")
        val done = engine.restoreEnd(earlier); assertTrue(done is RestoreEnd.Done, done.toString()); until("it is synced") { engine.sync(); engine.calledSynced(status()) }
        val used = historyNow().single { it.current }; assertEquals(earlier.at, used.at); assertTrue(file.isFile); agrees(used, "after a restore")
        assertEquals(99, GamePage.timeOf(emptyList(), null, 99))
    }

    @Test
    fun `a game saved in another emulator as well says so in one line, and nothing of it can be restored from here`() {
        savedInTwo()
        // Each page names the other emulator, once, and has no row of it: so nothing of it is in use or put back from here.
        assertEquals(listOf("pokedaisy"), pageNow(Engine.RETROARCH).also); assertEquals(listOf(Engine.RETROARCH), pageNow("pokedaisy").also)
        assertEquals("Also in PokeDaisy", alsoIn(listOf("pokedaisy"))); assertEquals("Also in RetroArch", alsoIn(listOf(Engine.RETROARCH))); assertEquals("Also in 2 emulators", alsoIn(listOf("pokedaisy", Engine.RETROARCH)))
        // With several, pressing on comes to each of them and back to the first.
        val three = listOf("dolphin", "ppsspp", Engine.RETROARCH); var at = "dolphin"
        assertEquals(listOf("ppsspp", Engine.RETROARCH, "dolphin"), List(3) { GamePage.others(at, three - at).first().also { next -> at = next } })
        assertTrue(pageNow(Engine.RETROARCH).rows.none { it.status?.source == "pokedaisy" || it.by == "PokeDaisy" })
        // A save state alone names its emulator too.
        Engine.installedForTest = { listOf(raHere, app("pokedaisy", "PokeDaisy"), app("melonds", "melonDS")) }
        // On the server only, on the line of an emulator that is on this device: named. Of one that is not here, or of another app: neither listed nor named.
        server.hold(5, engine.slotOf(SaveSources.under("melonds").first()), "Game.prsave", ByteArray(300) { 2 })
        server.hold(5, engine.slotOf(SaveSources.under("ppsspp").first()), "Game.prsave", ByteArray(300) { 3 })
        server.hold(5, "someone's own", "Theirs.sav", ByteArray(700) { 4 })
        val retro = pageNow(Engine.RETROARCH)
        assertEquals(listOf("melonds", "pokedaisy"), retro.also)
        assertTrue(retro.rows.all { it.by == "mGBA" }, retro.rows.joinToString { it.by })
        // Opened for that emulator, its save on the server is listed, and is not this device's to put back.
        val melon = pageNow("melonds")
        assertEquals(listOf("melonDS"), melon.rows.map { it.by }); assertTrue(melon.rows.none { it.current || it.status != null })
        assertEquals(listOf("pokedaisy", Engine.RETROARCH), melon.also)
        // A game with no save in the emulator it was opened for has no rows, and the lines to the others.
        val none = pageNow("dolphin")
        assertEquals(emptyList<HistoryRow>(), none.rows); assertEquals(listOf("melonds", "pokedaisy", Engine.RETROARCH), none.also)
        assertEquals("also:pokedaisy", GamePage.alsoId("pokedaisy"))
    }

    @Test
    fun `a game opened from an emulator's search opens that emulator's page for it`() {
        // The way to a game's page names the emulator, and the page reads it back.
        assertEquals("game|@pokedaisy|gba/Game.gba", gamePage("gba/Game.gba", "pokedaisy")); assertEquals("pokedaisy" to "gba/Game.gba", gameRoute(gamePage("gba/Game.gba", "pokedaisy")))
        assertEquals(Engine.RETROARCH to "save:a@b", gameRoute(gamePage("save:a@b", Engine.RETROARCH)))
        // A way made before pages were an emulator's still opens the game.
        assertEquals(null to "gba/Game.gba", gameRoute("game|gba/Game.gba"))
        // An emulator's page, its search included, opens every game as its own; no page opens one without saying whose.
        val screens = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/EmulatorPage.kt").readText().replace("\r\n", "\n")
        val emulator = screens.substringAfter("fun EmulatorScreen(").substringBefore("\n}\n")
        assertEquals(1, Regex("open\\(gamePage\\(item\\.key, id\\)\\)").findAll(emulator).count(), "an emulator's page opens a game for another emulator")
        assertEquals(1, Regex("gamePage\\(").findAll(screens).count(), "an emulator's page opens a game some other way")
        // Search on Home lists a game under each emulator's name, and opens it for the emulator it is listed under.
        assertTrue("open(gamePage(item.key, group.id))" in File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/HomePage.kt").readText())
        for (file in File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app").listFiles()!!) assertFalse("\"game|\" +" in file.readText() || "\"game|$" in file.readText().replace("\"game|\$key\"", ""), "${file.name} opens a game's page for no emulator")
        // From a place that is no emulator's: the emulator of the save shown, else the one that plays the system.
        savedInTwo()
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses).filter { it.title == "Game" }
        assertEquals(setOf(Engine.RETROARCH, "pokedaisy"), entries.filter { it.status != null }.map { engine.library.pageOwner(it) }.toSet())
        assertEquals(engine.library.owner("snes"), engine.library.pageOwner(Entry("snes", "Third", engine.library.flow.value.games.first { it.title == "Third" }, null)))
        // Disko, over an emulator, opens the game for that emulator.
        assertTrue(Regex("game\\|(@[A-Za-z0-9~._-]{1,80}\\|)?[^\\n|]{1,300}").matches(gamePage("gba/Game.gba", "pokedaisy")))
    }

    @Test
    fun `a game played on save states alone carries a mark as well`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        rom("gba/Leaf.gba"); server.games += FakeServer.Game(44, "gba", "Leaf"); addGames(roms.path); engine.library.refreshNow()
        fun marked(outcome: io.github.anakin06labs.pixelrelay.core.StateOutcome, there: Boolean): Engine.Mark? {
            statesAre(listOf(io.github.anakin06labs.pixelrelay.core.StateStatus(44, "Leaf", "gba", "0", "mGBA/Leaf.state", outcome, "", 10, 5_000, there)))
            return engine.markOf(engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH).first { it.title == "Leaf" })
        }
        assertEquals(Engine.Mark.SYNCED, marked(io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, true))
        assertEquals(Engine.Mark.GOING, marked(io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING, false))
    }

    @Test
    fun `a save state's history says which device made it, as a save's does`() {
        retroArchOpen(); val mine = engine.store.deviceId
        // Made elsewhere and only there, made elsewhere and fetched, made here and sent, and made here and not sent.
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(90) { 9 })
        server.holdState(5, "Game.state1", ByteArray(60) { 1 }, core = "mGBA", device = "another"); server.holdState(5, "Game.state2", ByteArray(60) { 2 }, core = "mGBA", device = "another")
        server.holdState(5, "Game.state3", ByteArray(60) { 3 }, core = "mGBA", device = mine); server.holdState(5, "Game.state5", ByteArray(60) { 3 }, core = "mGBA", device = "never seen")
        fun state(slot: String, outcome: io.github.anakin06labs.pixelrelay.core.StateOutcome, there: Boolean) = io.github.anakin06labs.pixelrelay.core.StateStatus(5, "Game", null, slot, "mGBA/Game.state$slot", outcome, "", 60, 5_000, there)
        statesAre(listOf(state("2", io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, true), state("3", io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, true), state("4", io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, false)))
        assertEquals(
            mapOf("Game.state1" to "Second handheld", "Game.state2" to "Second handheld", "Game.state3" to THIS_DEVICE, "Game.state4" to THIS_DEVICE, "Game.state5" to "Another device"),
            historyNow().filter { it.state }.associate { it.name to it.device },
        )
    }

    // ---- PR-SCREEN-4 ----

    @Test
    fun `an error is said in the app's words, whatever the system calls it`() {
        val system = listOf(
            java.net.SocketTimeoutException("failed to connect to /192.168.1.20 (port 8080) from /192.168.1.20 after 10000ms"), java.net.ConnectException("ECONNREFUSED (Connection refused)"),
            java.net.UnknownHostException("Unable to resolve host \"romm\""), java.io.IOException("write failed: ENOSPC (No space left on device)"), java.io.IOException("unexpected end of stream on com.android.okhttp.Address@3f"),
            java.io.FileNotFoundException("/storage/1234/x: open failed: EACCES"), NullPointerException(), IllegalStateException("Expected BEGIN_OBJECT but was [STRING] at {line: 1}"), RuntimeException("java.lang.X: y"),
            io.github.anakin06labs.pixelrelay.core.RommException(500, "the server answered 500: Traceback"), io.github.anakin06labs.pixelrelay.core.RommException(403, "x"), io.github.anakin06labs.pixelrelay.core.RommException(507, "x"),
        )
        for (one in system) plainly(one).let { said ->
            assertTrue(said.first().isUpperCase() && !said.endsWith("."), said)
            assertTrue(listOf("EACCES", "ENO", "ECONN", "java", "Exception", "/", "{", "@", "Traceback").none { it in said }, said)
        }
        assertEquals("Not enough storage", plainly(system[3])); assertEquals("Not enough storage", plainly(system[11])); assertEquals("The server had a problem (500)", plainly(system[9]))
        // What the app found wrong itself is said as it wrote it.
        assertEquals("The file arrived incomplete", plainly(IllegalStateException("the file arrived incomplete")))
        // Found away a moment ago, the server is not asked again for a while: that has a name too.
        assertEquals("The server could not be reached", plainly(java.io.IOException(io.github.anakin06labs.pixelrelay.core.Reach.SAID)))
    }

    @Test
    fun `a game's history has every save and state, on this device and on the server, whoever sent it`() {
        retroArchOpen()
        // On the server besides: an old one on the line every save was once on, one of a RetroArch core that keeps a folder, one of another app, and the file kept beside a save.
        server.hold(5, "autosave", "Game.srm", ByteArray(900) { 1 })
        server.hold(5, "pixelrelay-" + SaveSources.of("ppsspp-core")!!.line, "Game.prsave", ByteArray(800) { 2 })
        server.hold(5, "someone's own", "Theirs.sav", ByteArray(700) { 3 })
        server.hold(5, "pixelrelay-beside", "Game.rtc", ByteArray(16) { 4 })
        server.holdState(5, "Game.state1", ByteArray(60) { 5 }, core = "mGBA")
        statesAre(listOf(io.github.anakin06labs.pixelrelay.core.StateStatus(5, "Game", null, "0", "mGBA/Game.state", io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, "", 50, 5_000, true)))
        val rows = historyNow()
        // Another app's line is not RetroArch's, and is not on its page.
        assertEquals(listOf("mGBA", "mGBA", "autosave", SaveSources.of("ppsspp-core")!!.name).sorted(), rows.filter { !it.state }.map { it.by }.sorted())
        assertEquals(listOf("Game.state", "Game.state1"), rows.filter { it.state }.map { it.name }.sorted())
        assertEquals(rows.map { it.at }.sortedDescending(), rows.map { it.at }, "not the newest first")
        assertEquals(rows.size, rows.map { it.id }.toSet().size, "two rows are one to the list")
        // One is in use. What RetroArch can open can be put back; what has no save here cannot be from here.
        assertEquals(1, rows.count { it.current })
        assertEquals(setOf("mGBA", "autosave"), rows.filter { it.status != null }.map { it.by }.toSet())
        // The server out of reach: what is on this device is still listed.
        server.down = true
        assertNull(engine.serverHistory(listOf(5L), emptyList()))
        val here = historyFor(engine, Engine.RETROARCH, engine.snapshot.value.statuses.filter { it.title == "Game" }, emptyList(), null).rows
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
        val rows = historyFor(engine, "melonds", listOf(status), emptyList(), engine.serverHistory(listOf(8L), listOf(status))).rows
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

    // ---- PR-SETUP-3 ----

    /** What a page of setup is made of, as it is written. */
    private fun setupPage(name: String) = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Setup.kt").readText().replace("\r\n", "\n").substringAfter("fun $name(").substringBefore("\n}\n")

    @Test
    fun `two new devices with different games need no first sync between them`() {
        // The server was filled on the PC with every game the two devices have (PR-SETUP-3).
        theirs(41, "Shared", contents("Shared")); theirs(42, "Only A", contents("Only A")); theirs(43, "Only B", ByteArray(12) { (it + 40).toByte() })
        fun onServer(name: String) = server.games.firstOrNull { it.name == name }
        fun saveOn(name: String) = onServer(name)?.let { game -> server.saves.any { it.romId == game.id } } == true
        // Device A: its own games, each with a save, set up against the server first.
        rom("gba/Shared.gba"); rom("gba/Only A.gba"); save(saves, "mGBA/Shared.srm", 3); save(saves, "mGBA/Only A.srm", 4)
        addGames(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
        until("device A's saves are on the server", seconds = 60) { saveOn("Shared") && saveOn("Only A") }
        // Device B: a new device with nothing of A's but the server. One game in common, the same file, with its own save.
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("pixelrelay", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        // Device A's background work may still be writing or tidying its files: one that vanishes mid-wipe is already gone.
        app.filesDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        engine = Engine.forTest(app); Emulators.listForTest = { null }; engine.connect("http://server.test", "token", "device-b"); engine.store.setupDone = true
        val romsB = Files.createTempDirectory("romsB").toFile(); val savesB = Files.createTempDirectory("savesB").toFile()
        File(roms, "gba/Shared.gba").copyTo(File(romsB, "gba/Shared.gba")); File(romsB, "gba/Only B.gba").writeBytes(ByteArray(12) { (it + 40).toByte() })
        save(savesB, "mGBA/Shared.srm", 7); save(savesB, "mGBA/Only B.srm", 8)
        addGames(romsB.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, savesB.path, "RetroArch"); engine.sync()
        until("device B's own save is on the server", seconds = 60) { saveOn("Only B") }
        engine.sync()
        // The game they share is one game on the server; its two saves are a question for this one game, nothing overwritten.
        assertEquals(1, server.games.count { it.name == "Shared" })
        assertEquals(GameState.CONFLICT, statesOf()["Shared"])
        assertTrue(saveOn("Only A"), "device A's own game was touched"); noUpload()
    }

    // ---- PR-DISKO-2 ----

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

    // ---- PR-GAME-3, PR-GAME-4 ----

    /** No game was sent to the server, and no system's folder was made there (PR-GAME-3). */
    private fun noUpload() = assertTrue(server.asked.none { "/api/roms/upload" in it || it == "POST /api/platforms" }, "a game was uploaded: " + server.asked.filter { "/api/roms/upload" in it || it == "POST /api/platforms" })

    /** Two games only the server has, the smaller first. */
    private fun twoFar(): List<io.github.anakin06labs.pixelrelay.core.LibraryGame> {
        rom("gba/Mine.gba"); addGames(roms.path)
        theirs(81, "Small", ByteArray(50) { 2 }); theirs(82, "Big", ByteArray(5_000) { 1 })
        engine.library.refreshNow()
        return engine.library.flow.value.games.filter { it.title in setOf("Big", "Small") }.sortedBy { it.sizeBytes }
    }

    // ---- PR-GAME-4 ----

    @Test
    fun `a download is held by Pause in the middle of it, and one asked for meanwhile waits`() {
        farGame(5_000); val far = engine.library.flow.value.games.filter { it.title == "Far" }
        engine.store.pausedAll = true; engine.library.download(far)
        until("it is set aside") { engine.library.flow.value.active.isEmpty() }; repeat(2) { engine.sync() }; Thread.sleep(300)
        assertEquals(0, server.gamesFetched); assertEquals(Going.WAITING, going()["Far"])
        engine.store.pausedAll = false; server.cutAfter = 2_000; engine.sync(); until("it was cut off") { server.gamesFetched == 1 && engine.library.flow.value.active.isEmpty() }
        engine.store.pausedAll = true; server.cutAfter = -1; repeat(2) { engine.sync() }; Thread.sleep(300)
        assertEquals(1, server.gamesFetched); assertFalse(File(roms, "gba/Far.gba").exists())
        // Over mobile data, as it is one the user picked.
        engine.store.pausedAll = false; until("it goes on") { engine.sync(); Thread.sleep(200); File(roms, "gba/Far.gba").exists() }
        assertEquals(listOf(0L, 2_000L), server.askedFrom.toList())
    }

    // ---- PR-GAME-1 ----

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

    // ---- PR-GAME-4: the queue ----

    private fun going() = engine.library.going().associate { it.title to it.how }

    @Test
    fun `canceling one game leaves the rest going, and says nothing of a failure`() {
        val games = twoFar() // Small, then Big
        val held = java.util.concurrent.CountDownLatch(1)
        val reached = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if ("/81/content/" in it) { reached.countDown(); held.await(20, java.util.concurrent.TimeUnit.SECONDS) }; null }
        try {
            engine.library.download(games)
            assertTrue(reached.await(20, java.util.concurrent.TimeUnit.SECONDS))
            assertEquals(setOf("Small", "Big"), going().keys)
            engine.library.cancel(games.first().key)
            assertEquals(setOf("Big"), going().keys)
        } finally { held.countDown() }
        until("the other is here") { engine.library.flow.value.active.isEmpty() && File(roms, "gba/Big.gba").isFile }
        assertFalse(File(roms, "gba/Small.gba").exists(), "the canceled game came all the same"); assertFalse(File(roms, "gba/Small.gba.part").exists())
        assertTrue(engine.activity.entries().none { "Could not" in it.second }, engine.activity.entries().toString())
        // It can be asked for again.
        engine.library.goNow(games.first().key)
        until("asked for again, it comes") { File(roms, "gba/Small.gba").isFile }
    }

    @Test
    fun `a game that failed stays in the queue until it is tried again or canceled`() {
        val (small, big) = twoFar()
        server.trouble = { if ("/content/" in it) answer(500) else null }
        engine.library.download(listOf(small, big))
        until("both failed") { engine.library.flow.value.failed.size == 2 }
        engine.library.clearFinished()
        assertEquals(mapOf("Small" to Going.FAILED, "Big" to Going.FAILED), going())
        server.trouble = { null }
        engine.library.cancel(big.key); engine.library.goNow(small.key)
        until("tried again, it is here") { File(roms, "gba/Small.gba").isFile && engine.library.flow.value.active.isEmpty() }
        assertTrue(going().isEmpty(), going().toString()); assertFalse(File(roms, "gba/Big.gba").exists())
    }

    // ---- PR-GAME-4 ----

    /** A game only the server has, of [size] bytes. */
    private fun farGame(size: Int): ByteArray {
        rom("gba/Mine.gba"); addGames(roms.path)
        server.games += FakeServer.Game(77, "gba", "Far", "Far.gba")
        return ByteArray(size) { (it * 3).toByte() }.also { server.gameData["Far"] = it; engine.library.refreshNow() }
    }

    @Test
    fun `a download that was cut off goes on from where it stopped, also after a restart`() {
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
    fun `a game's page finds a game just added to the server, and one put in or removed outside the app`() {
        rom("gba/Mine.gba"); addGames(roms.path); engine.library.refreshNow()
        fun at(name: String) = engine.library.flow.value.games.singleOrNull { it.title == name }
        fun later() { val field = Library::class.java.getDeclaredField("lastRefresh").apply { isAccessible = true }; field.setLong(engine.library, 0) }
        server.games += FakeServer.Game(78, "gba", "New there", "New there.gba")
        assertNull(at("New there")); later(); engine.library.upToDate(); assertNotNull(at("New there"))
        // One the user put into the folder by themselves, and one they took out of it.
        rom("gba/Put in.gba"); later(); engine.library.upToDate(); assertTrue(at("Put in")!!.here)
        assertTrue(at("Mine")!!.here); File(roms, "gba/Mine.gba").delete()
        later(); engine.library.upToDate(); assertNull(at("Mine"))
        // Just done: opening page after page does not ask each time.
        val asked = server.asked.size; engine.library.upToDate(); assertEquals(asked, server.asked.size)
    }

    @Test
    fun `a game that has arrived is here at once, while others still come`() {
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
    fun `the button for a newer save is called Restart, and a second tap on Disko closes his bubble`() {
        val app = RuntimeEnvironment.getApplication(); val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); OpenDisko.reset()
        while (OpenDisko.rehearse(app) != "Newer save") looper.idle(); looper.idle()
        // The button for a newer save says what it does (PR-DISKO-1): the emulator closes and opens again. His line says why.
        OpenDisko.press(); looper.idle()
        val said = OpenDisko.lines().map { it.text.toString() }
        assertEquals(listOf("The Minish Cap", "The Minish Cap (USA).srm", "Newer save found", "Found a newer save. Restart closes RetroArch to load it.", "Save · Today, 11:02 AM", "Nova · 8 KB", "The Minish Cap (USA).srm", "Restart"), said)
        // A second tap on him closes the bubble, the same as a tap anywhere else.
        OpenDisko.press(); looper.idle(); assertTrue(OpenDisko.lines().isEmpty()); assertFalse(OpenDisko.isOpen)
    }

    @Test
    fun `canceling a download removes what came of it, and it does not come back`() {
        farGame(5_000); server.cutAfter = 2_000
        val far = engine.library.flow.value.games.single { it.title == "Far" }
        engine.library.download(listOf(far))
        until("it was cut off") { engine.library.flow.value.transfers.any { it.error == WAITING } }
        engine.library.cancel(far.key)
        assertFalse(File(roms, "gba/Far.gba.part").exists())
        server.cutAfter = -1; repeat(3) { engine.sync() }; Thread.sleep(300)
        assertFalse(File(roms, "gba/Far.gba").exists()); assertTrue(going().isEmpty())
    }

    @Test
    fun `a game of several files that was cut off keeps the files that came`() {
        rom("gba/Mine.gba"); addGames(roms.path)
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
        // The playlist it is given names its discs, and not what else is with them (PR-GAME-1).
        assertEquals(listOf("Long Way (Disc 1).chd", "Long Way (Disc 2).chd"), File(roms, "psx/Long Way/Long Way.m3u").readLines())
    }

    @Test
    fun `a game of several discs that was deleted stands on the server alone, and comes back whole with its save`() {
        Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch")) }; rom("gba/Mine.gba"); addGames(roms.path); val discs = listOf("Long Way (Disc 1).chd" to ByteArray(30) { 1 }, "Long Way (Disc 2).chd" to ByteArray(400) { 2 })
        server.games += FakeServer.Game(9, "psx", "Long Way").apply { for ((n, one) in discs.withIndex()) files += Triple(91L + n, one.first, one.second) }
        engine.library.refreshNow(); engine.library.download(listOf(game("Long Way"))); until("it is here") { game("Long Way").here && engine.library.flow.value.active.isEmpty() }
        val played = save(saves, "Beetle PSX/Long Way.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.store.setFlag("live:${Engine.RETROARCH}", true); until("its save is on the server") { engine.sync(); server.saves.any { it.romId == 9L } }; val bytes = played.readBytes(); val there = server.saves.size
        fun items() = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items
        fun places() = EmulatorPage.Tab.entries.filter { tab -> EmulatorPage.listed(tab, items()).any { it.title.startsWith("Long Way") } }
        assertEquals(listOf(EmulatorPage.Tab.PLAYED, EmulatorPage.Tab.DEVICE), places())
        // As its page deletes it: every disc that is here.
        val page = engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH).single { it.title.startsWith("Long Way") }
        var stayed: List<Pair<String, Kept>>? = null; engine.library.removeHere(page.entries.mapNotNull { it.game }.filter { it.here }.distinctBy { it.key }) { _, why -> stayed = why }; until("it was dealt with") { stayed != null }; assertEquals(emptyList(), stayed)
        until("it is known to be gone") { engine.library.flow.value.games.none { it.title.startsWith("Long Way") && it.here } }; assertTrue(discs.none { (name, _) -> File(roms, "psx/Long Way/$name").exists() })
        fun check(case: String) { assertEquals(listOf(EmulatorPage.Tab.SERVER), places(), case); assertEquals(1, items().count { it.title.startsWith("Long Way") }, case) }
        check("after Delete"); engine.sync(); check("after a look"); assertTrue(played.readBytes().contentEquals(bytes), "its save is gone"); assertEquals(there, server.saves.size)
        engine.library.download(listOf(game("Long Way"))); until("it is here again") { game("Long Way").here && engine.library.flow.value.active.isEmpty() }; engine.sync()
        for ((name, data) in discs) assertTrue(File(roms, "psx/Long Way/$name").readBytes().contentEquals(data), name)
        assertEquals(listOf(EmulatorPage.Tab.PLAYED, EmulatorPage.Tab.DEVICE), places()); assertEquals(Sign.SYNCED, items().single { it.title.startsWith("Long Way") }.sign); assertTrue(played.readBytes().contentEquals(bytes)); assertEquals(there, server.saves.size)
    }

    @Test
    fun `a game that could not be written here says so in plain words`() {
        rom("gba/Mine.gba"); addGames(roms.path); engine.library.refreshNow()
        val game = engine.library.flow.value.games.first { it.canFetch }
        // Something is in the way where the file would be written.
        val folder = File(roms, game.system); File(folder, game.rom!!.fileName + ".part/x").apply { parentFile.mkdirs(); writeText("x") }
        engine.library.download(listOf(game))
        until("it failed") { engine.library.flow.value.transfers.any { it.error != null } }
        assertEquals("The games folder could not be opened", engine.library.flow.value.transfers.single().why)
    }

    // ---- PR-GAME-6: removing a game from this device ----

    private fun removed(vararg titles: String): List<Pair<String, Kept>> {
        var stayed: List<Pair<String, Kept>>? = null
        engine.library.removeHere(engine.library.flow.value.games.filter { it.title in titles }) { _, why -> stayed = why }
        until("it was dealt with") { stayed != null }
        return stayed!!
    }

    // ---- PR-SCREEN-3, PR-SYNC-5: a look that failed ----

    @Test
    fun `an emulator that lost every save at once gets them back, and one whose look failed is not called synced until a look goes well`() {
        val here = retroArchOpen(); Engine.installedForTest = { listOf(here) }; engine.sync()
        fun tile() = engine.tiles().single { it.id == Engine.RETROARCH }
        assertEquals("All synced", tile().words); assertTrue(engine.allInSync(Engine.RETROARCH))
        val file = File(saves, "mGBA/Game.srm"); val data = file.readBytes(); file.delete(); engine.sync()
        assertContentEquals(data, file.readBytes()); assertEquals("All synced", tile().words)
        val out = File(saves.path + "-out"); assertTrue(saves.renameTo(out)); engine.sync()
        assertEquals(null to Engine.OUT_OF_REACH, tile().let { it.mark to it.words }); assertFalse(engine.allInSync(Engine.RETROARCH)); assertEquals(Engine.OUT_OF_REACH, engine.atOpen(here)!!.line)
        assertTrue(out.renameTo(saves)); engine.sync()
        assertEquals("All synced", tile().words); assertTrue(engine.allInSync(Engine.RETROARCH))
    }

    @Test
    fun `Pause counts in the middle of a look, and Resume goes on`() {
        for ((at, name) in listOf("One", "Two", "Three").withIndex()) { server.games += FakeServer.Game(60L + at, "gba", name); save(saves, "mGBA/$name.srm", 3 + at) }
        server.trouble = { if (it.startsWith("POST /api/saves?")) engine.store.pausedAll = true; null }
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
        assertEquals(1, server.uploads, "it went on while paused")
        server.trouble = { null }; engine.store.pausedAll = false; engine.sync(); until("the others go") { server.uploads == 3 }
    }

    // ---- PR-GAME-3, PR-GAME-4: what is waiting stays, and what failed is not tried for ever ----

    @Test
    fun `a file that arrives other than the server lists it is not put in place, and comes when it is tried again`() {
        server.games += FakeServer.Game(40, "gba", "Far", "Far.gba"); server.gameData["Far"] = bytes(4, 200_000); addGames(roms.path); engine.library.refreshNow()
        val bad = java.util.concurrent.atomic.AtomicBoolean(true)
        server.trouble = { if (bad.get() && it.startsWith("GET /api/roms/40/content")) io.github.anakin06labs.pixelrelay.core.HttpResponse(200, bytes(4, 200_000).also { d -> d[90_000] = 1; d[90_001] = 2 }) else null }
        val far = engine.library.flow.value.games.single { it.title == "Far" }; engine.library.download(listOf(far))
        until("it failed") { going()["Far"] == Going.FAILED }; assertFalse(File(roms, "gba/Far.gba").exists()); assertTrue(roms.walk().none { it.name.endsWith(".part") })
        bad.set(false); engine.library.goNow(far.key); until("it comes", seconds = 40) { File(roms, "gba/Far.gba").exists() }; assertTrue(File(roms, "gba/Far.gba").readBytes().contentEquals(bytes(4, 200_000)))
    }

    @Test
    fun `while one system's game is being deleted, the games of the others are still known`() {
        rom("gba/Goes.gba"); rom("snes/Stays.sfc"); server.games += FakeServer.Game(40, "gba", "Goes", "Goes.gba"); server.games += FakeServer.Game(41, "snes", "Stays", "Stays.sfc")
        addGames(roms.path); engine.library.refreshNow(); val stays = engine.library.flow.value.games.single { it.title == "Stays" }.local!!
        assertTrue(engine.library.ties.of(stays) is io.github.anakin06labs.pixelrelay.core.Tie.Same)
        val seen = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
        server.trouble = { if (it.startsWith("GET /api/roms/40")) seen += engine.library.ties.known(stays) is io.github.anakin06labs.pixelrelay.core.Tie.Same; null }
        assertEquals(emptyList(), removed("Goes")); assertTrue(seen.isNotEmpty() && seen.all { it }, seen.toString())
    }

    @Test
    fun `an emulator used with nothing new in the folders that can be read says that it needs Unlock`() {
        engine.unlockedForTest = false; val psp = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(psp) }; engine.sync()
        assertEquals("Save once to start", engine.tiles().single().words)
        engine.used("ppsspp", System.currentTimeMillis() - 1_000); engine.sync()
        assertEquals(Engine.NEEDS_UNLOCK, engine.tiles().single().words); assertEquals(Engine.NEEDS_UNLOCK, engine.atOpen(psp)!!.line)
        engine.unlockedForTest = true; assertEquals("Save once to start", engine.tiles().single().words)
    }

    /** A device with RetroArch and these game files, by name and contents. */
    private fun deviceWith(vararg files: Pair<String, ByteArray>) {
        for ((name, data) in files) File(roms, "gba/$name").apply { parentFile.mkdirs(); writeBytes(data) }
        addGames(roms.path); engine.library.refreshNow(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
    }
    private fun theirs(id: Long, name: String, data: ByteArray) { server.games += FakeServer.Game(id, "gba", name, "$name.gba"); server.gameData[name] = data }
    private fun bytes(seed: Int, size: Int = 9_000) = ByteArray(size) { (it * 7 + seed).toByte() }
    private fun quiet(what: String, done: () -> Boolean) = until(what, seconds = 40) { engine.sync(); Thread.sleep(100); done() && engine.library.flow.value.active.isEmpty() }

    @Test
    fun `a game here beside another one of its name on the server stays apart, and its save does not go to the other`() {
        theirs(40, "Twin", bytes(1)); server.hold(40, "pixelrelay@mGBA", "Twin.srm", ByteArray(400) { 9 })
        val mine = save(saves, "mGBA/Twin.srm", 3).readBytes()
        deviceWith("Twin.gba" to bytes(2)); repeat(3) { engine.sync(); Thread.sleep(100) }
        assertEquals(1, server.saves.size, "its save went to the other game"); assertEquals(1, server.games.count { it.name.startsWith("Twin") }); noUpload()
        assertTrue(File(saves, "mGBA/Twin.srm").readBytes().contentEquals(mine), "the other game's save took its place")
        // They are two games: the one here is not on the server (PR-GAME-3).
        assertEquals(2, engine.library.flow.value.games.count { it.title.startsWith("Twin") }); assertNull(engine.library.flow.value.games.single { it.here }.rom)
        // The one here is missing on the server: nothing is said of its save.
        assertEquals(emptyList(), engine.snapshot.value.statuses.map { it.title })
    }

    @Test
    fun `a game comes down beside another one of its name, and its save comes to it and not to the other`() {
        theirs(40, "Twin", bytes(1)); server.hold(40, "pixelrelay@mGBA", "Twin.srm", ByteArray(400) { 9 })
        deviceWith("Twin.gba" to bytes(2))
        val mine = save(saves, "mGBA/Twin.srm", 3).readBytes(); repeat(2) { engine.sync() }
        assertTrue(File(saves, "mGBA/Twin.srm").readBytes().contentEquals(mine)); assertEquals(1, server.saves.size)
        // Of the same name and size, the two stand as one game in the list until a look has found them to differ and the list was read again: only then is there one to fetch.
        until("the server's game is listed as one that is not here") { engine.library.flow.value.games.any { it.rom?.id == 40L && it.canFetch } }
        engine.library.download(engine.library.flow.value.games.filter { it.rom?.id == 40L })
        quiet("it is here with its save") { File(saves, "mGBA/Twin (2).srm").isFile }
        assertTrue(File(roms, "gba/Twin.gba").readBytes().contentEquals(bytes(2)), "a game here was written over"); assertTrue(File(roms, "gba/Twin (2).gba").readBytes().contentEquals(bytes(1)))
        assertTrue(File(saves, "mGBA/Twin (2).srm").readBytes().all { it == 9.toByte() }); assertTrue(File(saves, "mGBA/Twin.srm").readBytes().contentEquals(mine))
    }

    @Test
    fun `saves and save states reach a game that has another name here, both ways`() {
        theirs(40, "Alpha", bytes(1)); server.hold(40, "pixelrelay@mGBA", "Alpha.srm", ByteArray(400) { 9 }); server.holdState(40, "Alpha.state1", ByteArray(900) { 6 }, core = "mGBA")
        val states = Files.createTempDirectory("states").toFile(); File(states, "mGBA").mkdirs(); old(File(states, "mGBA/Beta.state2"), 5)
        deviceWith("Beta.gba" to bytes(1)); engine.giveStates(states.path)
        quiet("both have come") { engine.syncStatesSoon(); File(saves, "mGBA/Beta.srm").isFile && File(states, "mGBA/Beta.state1").isFile }
        assertTrue(File(saves, "mGBA/Beta.srm").readBytes().all { it == 9.toByte() })
        quiet("its own has gone") { engine.syncStatesSoon(); server.states.keys.any { it.startsWith("40/") && it.endsWith(".state2") } }
        assertTrue(server.states.keys.all { it.startsWith("40/") }); noUpload()
        assertEquals(1, engine.library.flow.value.games.count { it.rom?.id == 40L }); assertTrue(engine.library.flow.value.games.none { !it.onServer && it.local?.fileName == "Beta.gba" }, "the same game stands there twice")
    }

    @Test
    fun `a server that does not hand over pieces of a game still has it recognized, or nothing is claimed`() {
        // It answers a request for a piece with the whole file, as a server behind some proxies does.
        server.givesPieces = false
        theirs(40, "Alpha", bytes(1, 500_000)); theirs(41, "Beta", bytes(2, 500_000)); server.hold(40, "pixelrelay@mGBA", "Alpha.srm", ByteArray(400) { 9 })
        deviceWith("Beta.gba" to bytes(1, 500_000)); repeat(3) { engine.sync() }
        val here = File(saves, "mGBA/Beta.srm")
        assertTrue(!here.exists() || here.readBytes().all { it == 9.toByte() }, "another game's save"); assertTrue(server.saves.none { it.romId == 41L })
        assertEquals(40L, engine.library.flow.value.games.single { it.here }.rom?.id)
    }

    @Test
    fun `two games of one name are counted as two, and neither is opened or shown in place of the other`() {
        rom("gba/Pair.gba"); rom("snes/Pair.sfc"); save(saves, "mGBA/Pair.srm", 3); save(saves, "Snes9x/Pair.srm", 4)
        addGames(roms.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); repeat(2) { engine.sync() }
        assertEquals(2, engine.library.flow.value.games.count { it.title == "Pair" && it.here && !it.onServer })
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
        val pair = entries.filter { it.title == "Pair" }; assertEquals(2, pair.size, pair.map { it.key }.toString())
        // A row of Activity is about a game by the server's number of it: two the server lacks have none, and no row opens either.
        assertTrue(byRom(engine, pair).isEmpty(), byRom(engine, pair).keys.toString())
        // The open page's game is gone: the page does not turn into the other one's.
        assertNull(entries.filter { it !== pair[0] }.sameAs(pair[0].key, pair[0]))
    }

    @Test
    fun `two different files of one title are two games on every page, each with its own save`() {
        theirs(40, "Same", bytes(1)); File(roms, "gba/Hacks").mkdirs()
        save(saves, "mGBA/Same.srm", 3); deviceWith("Same.gba" to bytes(1))
        File(roms, "gba/Hacks/Same.gba").writeBytes(bytes(2)); engine.library.refreshNow(); repeat(2) { engine.sync() }
        val games = engine.library.flow.value.games.filter { it.title == "Same" }
        assertEquals(2, games.size); assertEquals(2, games.map { it.key }.toSet().size, "two lines with one key"); assertEquals(listOf(40L), games.mapNotNull { it.rom?.id })
        // One save file for both, as RetroArch makes it: it belongs to neither for sure, and is not sent as the one's.
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
        assertTrue(entries.count { it.status != null } <= 1, entries.toString())
    }

    @Test
    fun `a game is deleted only when the server holds the same file, and its save stays`() {
        val save = save(saves, "mGBA/Game.srm", 3)
        val same = rom("gba/Game.zip"); val other = File(roms, "gba/Other.zip").apply { writeBytes(ByteArray(11)) }; server.gameData["Other"] = ByteArray(11) { 9 }; val mine = rom("gba/Mine.gba")
        addGames(roms.path); engine.library.refreshNow(); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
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
    fun `a game of several files is deleted whole, and a file another game needs is left`() {
        fun sheet(name: String, vararg files: String) = File(roms, "psx/Set/$name").apply { parentFile.mkdirs(); writeText(files.joinToString("\n") { "FILE \"$it\" BINARY\n  TRACK 01 MODE2/2352\n    INDEX 01 00:00:00" }) }
        val one = sheet("One.cue", "One.bin", "Shared.bin"); val two = sheet("Two.cue", "Two.bin", "Shared.bin")
        val parts = listOf("One.bin", "Two.bin", "Shared.bin").associateWith { rom("psx/Set/$it") }
        server.games += FakeServer.Game(40, "psx", "One").apply {
            files += Triple(41L, "One.cue", one.readBytes()); files += Triple(42L, "One.bin", parts.getValue("One.bin").readBytes()); files += Triple(43L, "Shared.bin", parts.getValue("Shared.bin").readBytes())
        }
        addGames(roms.path); engine.library.refreshNow()
        assertEquals(emptyList(), removed("One"))
        assertFalse(one.exists() || parts.getValue("One.bin").exists())
        assertTrue(two.exists() && parts.getValue("Two.bin").exists() && parts.getValue("Shared.bin").exists(), "a file of the other game was removed")
    }

    @Test
    fun `a game is never deleted while the server cannot be asked`() {
        val file = rom("gba/Game.zip")
        addGames(roms.path); engine.library.refreshNow()
        server.trouble = { throw java.io.IOException("no route") }
        assertEquals(1, removed("Game").size); assertTrue(file.exists())
        server.trouble = { null }
        assertEquals(0, removed("Game").size); assertFalse(file.exists())
    }

    // ---- PR-GAME-5, PR-SCREEN-5 ----

    @Test
    fun `Search in an emulator looks through its games on all three tabs and shows played games first`() {
        fun item(title: String, played: Boolean = false, server: Boolean = false, missing: Boolean = false) = EmulatorPage.Item("gba/$title", title, "gba", onServer = server, missing = missing, played = played, at = if (played) 5 else 0)
        val items = listOf(item("Zelda II"), item("Legend of Zelda, The - The Minish Cap (USA)", played = true), item("Zelda Classic", server = true), item("Tetris", played = true), item("Zelda Homebrew", missing = true))
        val found = EmulatorPage.found(" ZELDA ", items)
        assertEquals(listOf("The Legend of Zelda - The Minish Cap", "Zelda Homebrew", "Zelda II", "Zelda Classic"), found.map { it.name })
        assertEquals(emptyList(), EmulatorPage.found("", items)); assertEquals(emptyList(), EmulatorPage.found("   ", items)); assertEquals(emptyList(), EmulatorPage.found("mario", items))
        // A result acts as it does on its tab: a game here opens its page, one missing on the server does nothing, one on the server is ticked.
        assertEquals(listOf(EmulatorPage.Press.OPEN, EmulatorPage.Press.NOTHING, EmulatorPage.Press.OPEN, EmulatorPage.Press.TICK), found.map { EmulatorPage.press(it, false, null) })
        // Before anything is typed the place of the games says so; with nothing found it says that.
        assertEquals("Results appear here, played games first", EmulatorPage.empty(EmulatorPage.Tab.SERVER, searching = true, typed = false, read = true, LookEnd.FINE))
        assertEquals("No results", EmulatorPage.empty(EmulatorPage.Tab.PLAYED, searching = true, typed = true, read = true, LookEnd.FINE))
    }

    @Test
    fun `each tab of an emulator has one order - Played by last played, the others by name`() {
        fun item(title: String, at: Long, bytes: Long, server: Boolean = false) = EmulatorPage.Item("gba/$title", title, "gba", onServer = server, played = at > 0, at = at, bytes = bytes)
        val items = listOf(item("b", 10, 30), item("A", 30, 10), item("c", 20, 20), item("never", 0, 5), item("y", 0, 7, server = true), item("X", 0, 9, server = true))
        assertEquals(listOf(Order.PLAYED, Order.NAME, Order.NAME), EmulatorPage.Tab.entries.map(EmulatorPage::order))
        fun titles(tab: EmulatorPage.Tab) = EmulatorPage.listed(tab, items).map { it.title }
        // The game played last first; a game never played is not under "Played".
        assertEquals(listOf("A", "c", "b"), titles(EmulatorPage.Tab.PLAYED))
        assertEquals(listOf("A", "b", "c", "never"), titles(EmulatorPage.Tab.DEVICE)); assertEquals(listOf("X", "y"), titles(EmulatorPage.Tab.SERVER))
        // A game on the server is under "On server" and nowhere else; a game here is never under it.
        assertTrue(titles(EmulatorPage.Tab.DEVICE).none { it in setOf("X", "y") })
    }

    @Test
    fun `a save written as its emulator closes is looked at again in seconds`() {
        // While its emulator is open, a little longer: it may still be writing.
        engine.closedAt = 0
        assertTrue(engine.lookAgainMillis() in 2_000L..2_500L, "a save still being written is looked at again in ${engine.lookAgainMillis()} ms")
        engine.closedAt = System.currentTimeMillis()
        assertTrue(engine.lookAgainMillis() <= 1_500, "a save written on closing waits ${engine.lookAgainMillis()} ms")
        // The service asks the engine for the wait, and has no other for a fresh save. It looks again at the emulators it looked at.
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("snapshot.settling && !snapshot.running) request(engine.lookAgainMillis(), engine.leftWriting.ifEmpty { null } ?: engine.lastOnly)" in service)
    }

    @Test
    fun `a save written while its emulator stays open is looked at in seconds, every time`() {
        engine.closedAt = 0; val start = 1_800_000_000_000L
        val waits = (0 until 180 step 10).map { engine.afterWriteMillis(start + it * 1_000L) }
        // Three minutes of a write every ten seconds: none of them waits.
        assertTrue(waits.all { it <= 2_500 }, "$waits")
        // Written every second without a pause: it cannot be read before it stops, and is asked about every ten seconds, never less.
        val without = (0 until 60).map { engine.afterWriteMillis(start + 1_000_000 + it * 1_000L) }
        assertTrue(without.take(20).all { it <= 2_500 } && without.drop(20).all { it in 2_501..10_000 }, "$without")
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("request(engine.afterWriteMillis(emulatorId = id), setOf(id))" in service)
        // Another emulator's save, in the same minute, does not wait for it.
        assertTrue(engine.afterWriteMillis(start + 185_000, "melonds") <= 2_500 && engine.afterWriteMillis(start + 186_000, "dolphin") <= 2_500)
    }

    @Test
    fun `a look asked for one emulator sees to that emulator alone, and asks the server for no games again`() {
        val (gba, _, ds) = three()
        engine.syncAsked(); until("the whole look") { !engine.snapshot.value.running }
        assertNull(engine.lastOnly, "the first look was not a whole one")
        // Both were played; only melonDS was seen to write.
        play(gba); play(ds)
        // The save states of the whole look are looked at on a thread of their own: that is over first.
        Thread.sleep(300); until("the states of the whole look") { !engine.statesGoing }
        val from = server.asked.size
        engine.ask("melonds"); engine.syncAsked()
        assertEquals(setOf("melonds"), engine.lastOnly)
        assertEquals(4, server.uploads, "the save that was written did not go, or another went with it")
        val since = server.asked.drop(from)
        assertTrue(since.none { it.startsWith("GET /api/roms") || it.startsWith("GET /api/platforms") }, "the games were asked for again: $since")
        assertTrue(engine.snapshot.value.statuses.any { it.title == "Fourth" && it.state == GameState.SENT }, soFar())
        // The others keep what was last found of them, and are not called anything new.
        assertEquals(3, engine.snapshot.value.statuses.size, soFar())
        // With nothing named, or everything asked for, the look is a whole one, and the other save goes.
        engine.syncAsked(); assertNull(engine.lastOnly); assertEquals(5, server.uploads)
        play(gba); engine.ask("melonds"); engine.ask(null); engine.syncAsked(); assertNull(engine.lastOnly); assertEquals(6, server.uploads)
        // An emulator whose saves are not known yet cannot be looked at alone: everything is.
        play(gba); engine.ask("dolphin"); engine.syncAsked(); assertNull(engine.lastOnly); assertEquals(7, server.uploads)
    }

    @Test
    fun `a look at one emulator goes before a look at everything, whether both are due or one waits for the other`() {
        val (gba, other, ds) = three(); fun went(from: Int) = server.asked.drop(from).filter { it.startsWith("POST /api/saves?") }.map { it.substringAfter("rom_id=").substringBefore('&') }
        engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.snapshot.value.running && !engine.statesGoing }
        // Both are due at the same moment.
        play(gba); play(ds); var from = server.asked.size
        engine.ask(null); engine.ask("melonds"); engine.syncAsked(); assertEquals(listOf("8", "5"), went(from), "the save just written waited for the whole look"); assertNull(engine.lastOnly)
        // Everything is being looked at, by another part of the app, when the service begins the look at one: it waits, and is let past.
        play(gba); play(other); play(ds); from = server.asked.size; var service: Thread? = null
        server.trouble = { asked -> if (service == null && asked.startsWith("POST /api/saves?rom_id=5&")) { service = kotlin.concurrent.thread { engine.ask("melonds"); engine.syncAsked() }; Thread.sleep(500) }; null }
        engine.sync(); service!!.join(); server.trouble = { null }
        assertEquals(listOf("5", "8", "6"), went(from), "the save just written waited for the whole look")
    }

    @Test
    fun `a save written while everything is being looked at goes once it was left alone, and not after everything was begun again`() {
        val (gba, _, ds) = three()
        engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.snapshot.value.running && !engine.statesGoing }
        for ((emulator, rom, file) in listOf(Triple(Engine.RETROARCH, 5L, gba), Triple("melonds", 8L, ds))) {
            // Recorded on a handheld: the emulator writes as another part of the app looks at everything, and is left a moment later. The server's list takes long.
            var wrote = 0L; var went = 0L; var lists = 0
            server.trouble = { asked ->
                // The list is asked for console by console: it is slow each time it is begun anew, and the write comes with the last console of the first time.
                if (asked.startsWith("GET /api/platforms")) { lists++; if (lists > 1) Thread.sleep(4_000) }
                if (wrote == 0L && asked.startsWith("GET /api/roms?platform_ids=3&")) { play(file); file.setLastModified(System.currentTimeMillis()); wrote = System.currentTimeMillis(); engine.wrote(emulator); engine.ask(emulator) }
                if (went == 0L && asked.startsWith("POST /api/saves?rom_id=$rom&")) went = System.currentTimeMillis()
                null
            }
            engine.sync(); server.trouble = { null }
            assertTrue(went > 0, "$emulator: it did not go"); assertTrue(went - wrote in 1_000..3_500, "$emulator: it went after ${went - wrote} ms")
            until("the look is over") { !engine.snapshot.value.running && !engine.statesGoing }; Thread.sleep(300)
        }
    }

    @Test
    fun `a look at everything makes way before it asks for the games or reads the saves`() {
        val (gba, _, _) = three()
        engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.snapshot.value.running && !engine.statesGoing }
        play(gba); val from = server.asked.size
        // Another part of the app begins to look at everything as a save has just been asked for.
        engine.ask(Engine.RETROARCH); engine.sync()
        val before = server.asked.drop(from).takeWhile { !it.startsWith("POST /api/saves?rom_id=5&") }
        assertTrue(before.size < server.asked.size - from, "the save did not go"); assertTrue(before.none { it.startsWith("GET /api/roms") }, "the games were asked for first: $before")
        assertTrue(server.asked.drop(from).any { it.startsWith("GET /api/roms") }, "everything was not looked at after it")
    }

    @Test
    fun `what a look has seen to while others waited for it is not gone through once more for each of them`() {
        three(); engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.snapshot.value.running && !engine.statesGoing }
        fun lists(work: () -> Unit): Int { val from = server.asked.size; work(); return server.asked.drop(from).count { it.startsWith("GET /api/saves") } }
        val one = lists { engine.ask(Engine.RETROARCH); engine.syncAsked() }; assertTrue(one > 0); Thread.sleep(300); until("its states") { !engine.statesGoing }
        server.trouble = { asked -> if (asked.startsWith("GET /api/saves")) Thread.sleep(600); null }
        // The first is under way when two more are asked for: one look sees to both.
        val three = lists { (1..3).map { kotlin.concurrent.thread { engine.ask(Engine.RETROARCH); engine.syncAsked() }.also { Thread.sleep(100) } }.forEach { it.join() } }
        server.trouble = { null }; assertEquals(2 * one, three)
    }

    @Test
    fun `an emulator that saves again and again keeps nothing else waiting for ever, and no save of it is read half`() {
        val (gba, _, ds) = three()
        engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.snapshot.value.running && !engine.statesGoing }
        val was = Engine.putOffMillis; Engine.putOffMillis = 3_000; val over = java.util.concurrent.atomic.AtomicBoolean(false); val whole = gba.length().toInt()
        // The game writes its save in two halves, over and over, and the app is told of each write.
        val game = kotlin.concurrent.thread {
            var turn = 1
            while (!over.get()) { turn++; val data = ByteArray(whole) { (it * turn % 250 + 1).toByte() }; for (half in listOf(data.copyOf(whole / 2), data)) { gba.writeBytes(half); engine.wrote(Engine.RETROARCH); engine.ask(Engine.RETROARCH); Thread.sleep(400) } }
        }
        try {
            for (asked in listOf(false, true)) {
                play(ds); val began = System.currentTimeMillis(); val gone = server.asked.size
                // As another part of the app looks at everything, and as the service does, again and again.
                if (asked) { engine.ask(null); until("the other emulator's save goes", 25) { engine.syncAsked(); Thread.sleep(100); server.asked.drop(gone).any { it.startsWith("POST /api/saves?rom_id=8&") } } } else engine.sync()
                assertTrue(server.asked.drop(gone).any { it.startsWith("POST /api/saves?rom_id=8&") }, "by the service $asked: the other emulator's save waits still"); assertTrue(System.currentTimeMillis() - began < 25_000, "by the service $asked: it took ${System.currentTimeMillis() - began} ms")
            }
            assertTrue(server.saves.filter { it.romId == 5L }.all { it.data.size == whole }, "half a save went up")
        } finally { over.set(true); game.join(); Engine.putOffMillis = was }
    }

    @Test
    fun `a save written while everything is being looked at is seen to before the rest, and the rest still is`() {
        val (gba, other, ds) = three()
        engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.snapshot.value.running && !engine.statesGoing }
        play(gba); play(other); play(ds)
        // As RetroArch's save goes up, the DS emulator is seen to write.
        var told = false
        server.trouble = { asked -> if (!told && asked.startsWith("POST /api/saves?rom_id=5&")) { told = true; engine.ask("melonds") }; null }
        val from = server.asked.size
        engine.syncAsked()
        val went = server.asked.drop(from).filter { it.startsWith("POST /api/saves?") }.map { it.substringAfter("rom_id=").substringBefore('&') }
        assertEquals(listOf("5", "8"), went, "the save just written waited for the whole look")
        // The whole look is made again in a while, not at once: the next save would wait for it. Then the rest goes.
        assertTrue(engine.wholeLater); server.trouble = { null }
        engine.syncAsked()
        assertEquals(listOf("5", "8", "6"), server.asked.drop(from).filter { it.startsWith("POST /api/saves?") }.map { it.substringAfter("rom_id=").substringBefore('&') })
        assertFalse(engine.wholeLater); assertNull(engine.lastOnly); assertTrue(engine.snapshot.value.statuses.size == 3, soFar())
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("if (engine.wholeLater) request(WHOLE_LATER_MILLIS, emptySet())" in service)
        // An emulator opened is looked at alone.
        val code = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Engine.kt").readText()
        assertTrue("sync(\"opened\", setOf(id))" in code)
    }

    @Test
    fun `a save is read a second after its emulator was left, and two seconds after it was written while open`() {
        val file = save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.syncAsked()
        until("the first sync") { server.uploads == 1 && !engine.snapshot.value.running }
        fun written(agoMillis: Long) { file.writeBytes(file.readBytes().also { it[0] = (it[0] + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - agoMillis) }
        // Its emulator is still on the screen: under two seconds it may still be writing.
        engine.closedAt = 0; Foreground.frontForTest = { retroArchApp }
        written(1_200); engine.ask(Engine.RETROARCH); engine.syncAsked(); assertEquals(1, server.uploads, "read while it may still be written")
        assertTrue(engine.unsettled(), "it is not looked at again")
        written(2_200); engine.ask(Engine.RETROARCH); engine.syncAsked(); assertEquals(2, server.uploads, "not read two seconds after it was written")
        // Left: a second is enough.
        Foreground.frontForTest = { "launcher" }; engine.closedAt = System.currentTimeMillis()
        written(400); engine.ask(Engine.RETROARCH); engine.syncAsked(); assertEquals(2, server.uploads, "read at once")
        written(1_100); engine.ask(Engine.RETROARCH); engine.syncAsked(); assertEquals(3, server.uploads, "not read a second after its emulator was left")
        assertTrue(Engine.SOON_MILLIS <= 1_500 && engine.lookAgainMillis() <= 1_500)
        // What Android says of a file's time can be behind: a save its emulator was seen to write a moment ago is left, whatever its time says.
        written(60_000); engine.wrote(Engine.RETROARCH); engine.ask(Engine.RETROARCH); engine.syncAsked()
        assertEquals(3, server.uploads, "read a moment after it was seen being written"); assertTrue(engine.unsettled()); assertEquals(setOf(Engine.RETROARCH), engine.leftWriting)
        engine.wrote(Engine.RETROARCH, System.currentTimeMillis() - 1_100); engine.ask(Engine.RETROARCH); engine.syncAsked()
        assertEquals(4, server.uploads); assertEquals(emptySet<String>(), engine.leftWriting)
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("engine.wrote(id); sleep.wrote(); request(engine.afterWriteMillis(emulatorId = id), setOf(id))" in service)
        // A save the app has just put in place is not news; the same file changed by anybody a moment later is.
        val own = File(saves, "mGBA/Own.srm"); io.github.anakin06labs.pixelrelay.core.SyncRunner.writeSafely(own, ByteArray(64) { 5 })
        assertTrue(io.github.anakin06labs.pixelrelay.core.OwnWrites.named("Own.srm")); assertTrue(io.github.anakin06labs.pixelrelay.core.OwnWrites.named("Own.srm.pixelrelay-new"))
        own.writeBytes(ByteArray(64) { 6 })
        assertFalse(io.github.anakin06labs.pixelrelay.core.OwnWrites.named("Own.srm"), "a save changed right after the app wrote it was taken for the app's own")
        assertTrue("OwnWrites.named(path)) return" in service)
    }

    @Test
    fun `another device is told which emulator's save went, and looks at that one alone`() {
        val url = "http://romm.test"
        assertEquals(emptySet<String>(), Nudge.heard(Nudge.told(url, emptySet()), url))
        assertEquals(setOf("melonds", "retroarch"), Nudge.heard(Nudge.told(url, setOf("retroarch", "melonds")), url))
        // Another server's devices are not heard, and nothing but emulators' names is taken from a message.
        assertNull(Nudge.heard(Nudge.told("http://other.test", setOf("melonds")), url))
        assertEquals(setOf("melonds"), Nudge.heard(Nudge.told(url, emptySet()) + ":melonds,../x,A B".toByteArray(), url))
        // It is said three times, as one can be lost on the way, and one heard again within moments counts once.
        val heard = Nudge.Heard(); val one = Nudge.told(url, setOf("melonds"))
        assertFalse(heard.again(one, "one handheld", 1_000)); assertTrue(heard.again(one, "one handheld", 1_150)); assertTrue(heard.again(one, "one handheld", 1_500))
        assertFalse(heard.again(one, "another handheld", 1_600), "another device's is its own"); assertFalse(heard.again(one, "another handheld", 9_000), "the next save is news")
        assertTrue("for (pause in REPEATS)" in File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Nudge.kt").readText())
        // Devices that greeted each other are told by their address as well, since what is said to all can be lost. A greeting is no news of a save.
        val other = java.net.InetAddress.getByName("192.0.2.7")
        assertEquals(true, Nudge.greeted(Nudge.greeting(url, true), url)); assertEquals(false, Nudge.greeted(Nudge.greeting(url, false), url)); assertNull(Nudge.greeted(Nudge.greeting("http://other.test", true), url))
        assertNull(Nudge.heard(Nudge.greeting(url, true), url)); assertNull(Nudge.greeted(Nudge.told(url, setOf("melonds")), url))
        assertTrue(Nudge.meet(other)); assertFalse(Nudge.meet(other)); assertTrue(other in Nudge.to() && Nudge.to().size >= 2)
        for (n in 1..40) Nudge.meet(java.net.InetAddress.getByName("192.0.2.${100 + n}")); assertTrue(Nudge.to().size <= 9 && other !in Nudge.to())
        // Nothing of the user's is in it: the word, a mark of the server, the emulators.
        assertTrue(Regex("pixelrelay-changed:[0-9a-f]{12}:melonds").matches(String(Nudge.told(url, setOf("melonds")))))
        // What went is said by the look that sent it, and the one who hears looks at once.
        val engineCode = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Engine.kt").readText()
        assertTrue("Nudge.send(url, setOf(Emulators.familyOf(emulatorId)))" in engineCode, "the others are not told as the save goes up")
        val service = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("request(HEARD_MILLIS, named)" in service && "HEARD_MILLIS = 200L" in service)
        // The emulator that was left is looked at alone, within the second.
        assertTrue("request(if (known == null) 0 else LEFT_MILLIS, known)" in service && "LEFT_MILLIS = 300L" in service)
    }

    // ---- PR-SYNC-3 ----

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

    private val launcherOpen = "ProcessRecord{1a2b 812:com.android.launcher3/u0a40}"
    /** What the device says of an app that is open, and of one that is closed: with no process, or with an empty one. */
    private fun openNow(name: String) = "17721\nscreens 0\n$launcherOpen\nProcessRecord{77af 17721:$name/u0a114}\nend\n"
    private val closedNow = listOf("\nscreens 1\n$launcherOpen\nend\n", "17972\nscreens 0\n$launcherOpen\nend\n")
    /** Answers from which nobody can tell that this app is closed: cut off at every place, worded in another way, given up on by Android, or never made. */
    private fun unclear(name: String) = listOf("", "\n", "17721\n", "17721\nscreens 0\n", "\nscreens 1\n", "\nscreens 1\n$launcherOpen\n", "17721\nscreens 0\n$launcherOpen\n", "17721\nscreens 0\n$launcherOpen\nen",
        "17721\nscreens 0\nend\n", "17721\nscreens 0\nProcessRecord{1a2b pid=812 com.android.launcher3}\nProcessRecord{77af pid=17721 $name}\nend\n", "17721\nscreens 0\n$launcherOpen\nProcessRecord{77af pid=17721 $name}\nend\n",
        "17721\nscreens 0\n$launcherOpen\nProcessRecord{77af 17721:$name}\nend\n", "17721\nscreens 0\n$launcherOpen\nDUMP TIMEOUT\nend\n", "\nscreens 127\n$launcherOpen\nend\n")
    private fun noUsageAccess() = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication().getSystemService(android.app.AppOpsManager::class.java)).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), RuntimeEnvironment.getApplication().packageName, android.app.AppOpsManager.MODE_IGNORED)

    @Test
    fun `a memory card stays as it is while the device does not say clearly that its emulator is closed, and is replaced once it does`() {
        server.games += FakeServer.Game(8, "ps2", "Racer"); val disc = ps2Disc("SLUS_200.01"); server.gameData["Racer"] = disc
        File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(disc)
        val cards = File(games, "memcards").apply { mkdirs() }; val theirs = io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { 5 }))); val blank = ByteArray(theirs.size) { -1 }
        val card = File(cards, "Mcd001.ps2").apply { writeBytes(blank); setLastModified(System.currentTimeMillis() - 600_000) }
        noUsageAccess(); val ps2 = InstalledEmulator(Emulators.known.first { it.id == "nethersx2" }, packagesOf("nethersx2").first(), "NetherSX2", null); Engine.installedForTest = { listOf(ps2) }
        server.trouble = { asked ->
            when {
                "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":${disc.size},\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80}]}],\"total\":1}".toByteArray())
                "/api/channels" in asked -> HttpResponse(200, ("[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"nethersx2\",\"is_own\":true,\"current_snapshot_id\":1,\"current\":{\"id\":1,\"channel_id\":\"c1\"," +
                    "\"save\":{\"id\":900,\"content_hash\":\"${io.github.anakin06labs.pixelrelay.core.RommClient.md5(theirs)}\",\"updated_at\":\"2026-01-01T00:00:00\"}}}]").toByteArray())
                "/api/saves/900/content" in asked -> HttpResponse(200, theirs)
                else -> null
            }
        }
        var says = openNow(ps2.packageName); engine.runningForTest = { says }
        addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2")
        until("it waits") { engine.sync(); engine.savesOf("nethersx2").any { it.state == GameState.WAITING_FOR_EMULATOR } }
        for (one in unclear(ps2.packageName)) { says = one; engine.sync(); assertTrue(card.readBytes().contentEquals(blank), "the card was replaced, and its emulator could have been open: $one"); assertTrue(engine.stillHeld(setOf(ps2.packageName)), one) }
        for (one in closedNow) {
            card.writeBytes(blank); card.setLastModified(System.currentTimeMillis() - 600_000); says = one; assertFalse(engine.stillHeld(setOf(ps2.packageName)), one)
        }
        until("the save is on the card") { engine.sync(); card.readBytes().contentEquals(theirs) }
    }

    @Test
    fun `a save is not restored under a RetroArch that may be open, and is once it is closed`() {
        val open = retroArchOpen(); noUsageAccess(); Foreground.frontForTest = null; val status = engine.savesOf(Engine.RETROARCH).single(); var says = ""; engine.runningForTest = { says }
        for (one in unclear(open.packageName) + openNow(open.packageName)) { says = one; assertEquals("Close RetroArch first", engine.restoreBlocked(status), one) }
        for (one in closedNow) { says = one; assertNull(engine.restoreBlocked(status), one) }
        // Where it cannot be asked at all nothing is known, and nothing is refused.
        engine.runningForTest = null; assertNull(engine.restoreBlocked(status))
    }

    @Test
    fun `a game left open behind a newer save that writes its old progress only as it quits is asked about, and the newer save stays on the server`() {
        val open = retroArchOpen(); val file = File(saves, "mGBA/Game.srm"); val old = file.readBytes(); var says = openNow(open.packageName); engine.runningForTest = { says }; Foreground.frontForTest = { "home" }
        // It lies behind the home screen as the other handheld's save comes.
        val newer = old.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + 5).toByte() }; server.hold(5, "pixelrelay@mGBA", "Game.srm", newer); until("it is put in place") { engine.sync(); file.readBytes().contentEquals(newer) }
        // Gone back to, played on, and quit: only now it is written, from what was in memory.
        Thread.sleep(1_100); val sent = server.uploads; file.writeBytes(old.copyOf().also { for (i in 0 until 20) it[i] = (it[i] + 1).toByte() }); says = closedNow.first(); engine.closedAt = System.currentTimeMillis()
        until("it was looked at") { engine.sync(); statesOf()["Game"] !in setOf(GameState.WRITING, GameState.RECEIVED, GameState.IN_SYNC) }
        assertEquals(GameState.CONFLICT, statesOf()["Game"], soFar()); assertEquals(sent, server.uploads); assertTrue(server.saves.last { it.romId == 5L }.data.contentEquals(newer)); assertEquals(1, engine.snapshot.value.needUser.size)
    }

    @Test
    fun `an answer that does not say whether an emulator runs is neither a new run of it nor its end`() {
        // Running before the app watched its games: which one is on was not seen, and that stays so until it is known to be closed.
        val app = RuntimeEnvironment.getApplication(); retroArchOpen(); roms("Game", "Third")
        val retroArch = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        engine = Engine.forTest(app); until("the library is read") { !engine.library.flow.value.loading }
        var says = openNow(retroArchApp); engine.runningForTest = { says }; engine.gamesWatchedFrom = 9_000; engine.ranFromForTest = { 5_000 }
        engine.atOpen(retroArch); assertFalse(engine.atItsMenu(Engine.RETROARCH))
        for (one in unclear(retroArchApp)) { says = one; engine.atOpen(retroArch); assertFalse(engine.atItsMenu(Engine.RETROARCH), "taken for another run: $one") }
        says = openNow(retroArchApp).replace("17721", "18000"); engine.atOpen(retroArch); assertTrue(engine.atItsMenu(Engine.RETROARCH), "opened anew")
        // A game that is known to be played is still the one after an answer like that.
        says = openNow(retroArchApp); engine.atOpen(retroArch, System.currentTimeMillis() - 60_000); started("Game"); val game = engine.playing(Engine.RETROARCH); assertNotNull(game)
        engine.atOpen(app("ppsspp", "PPSSPP"), System.currentTimeMillis() + 10_000); says = ""; engine.atOpen(retroArch, System.currentTimeMillis() + 20_000); says = openNow(retroArchApp)
        until("it is asked again, and known") { engine.askWhatRuns(); engine.playing(Engine.RETROARCH) == game }
    }

    @Test
    fun `an emulator counts as open while it has a screen, and an empty process of it holds nothing`() {
        val home = "ProcessRecord{1a2b 812:com.android.launcher3/u0a40}"; val name = "com.armsx2"
        fun open(vararg lines: String) = Running.hasScreen(name, (lines.toList() + "end").joinToString("\n"))
        assertFalse(open("", "screens", home), "it is closed")
        assertTrue(open("17721", "screens", home, "ProcessRecord{77af 17721:$name/u0a114}"), "it is open, on the screen or behind it")
        assertFalse(open("17972", "screens", home), "a process with no screen holds the card")
        assertFalse(open("17972", "screens", home, "ProcessRecord{77af 17972:$name.other/u0a115}"), "another app's screen")
        // Asked in this one way wherever it matters: a process alone is never taken for an open emulator.
        val asking = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Protected.kt").readText().substringAfter("override fun emulatorRunning(): Boolean =").substringBefore("}\n")
        assertTrue("Running.hasScreen(" in asking)
        // The game played before is not taken over into a process that was started after the emulator was closed.
        fun run(vararg lines: String) = Running.run(name, (lines.toList() + "end").joinToString("\n"))
        assertNull(run("17972", "screens", home)); assertNull(run("", "screens", home)); assertEquals("17721", run("17721", "screens", home, "ProcessRecord{77af 17721:$name/u0a114}"))
        // Android's answer is not understood: a running process is taken for an open emulator.
        assertTrue(open("17972", "screens")); assertTrue(open("17972"))
        // Nor is one that is cut off, or that does not come from Android at all: "closed" needs an answer that proves it.
        for (one in unclear(name)) assertTrue(Running.hasScreen(name, one), one)
        for (one in closedNow) assertFalse(Running.hasScreen(name, one), one)
        // Its game may run in a process of its own, beside the main one or alone. One that has gone is none.
        val apart = "ProcessRecord{77b0 18001:$name:game/u0a114}"
        assertTrue(open("17721", "screens 0", home, apart), "its game has a process of its own"); assertTrue(open("", "screens 1", home, apart), "and is all that is left of it"); assertEquals("18001", run("", "screens 1", home, apart))
        assertFalse(open("", "screens 1", home, apart.replace("18001", "0"))); assertFalse(open("", "screens 1", home, apart.replace("$name:", "$name.other:")), "another app's")
        // The command ends with the mark that tells a whole answer from one that was cut off, and says how the first question ended.
        assertTrue(Running.command(name).startsWith("pidof $name; echo screens \$?; ") && Running.command(name).endsWith("; echo end"), Running.command(name))
    }

    @Test
    fun `asleep, a second save soon after another is sent without the long wait`() {
        val file = synced(onTop = true); inPlay()
        val before = server.uploads
        wrote(file, 5_000); engine.sync(); assertEquals(before + 1, server.uploads)
        // The next is being written at this moment.
        wrote(file, 0); engine.sync(); assertEquals(before + 1, server.uploads); assertTrue(engine.unsettled())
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
        assertTrue("addAction(Intent.ACTION_SCREEN_OFF)" in service && "Intent.ACTION_SCREEN_OFF) { slept = true; engine.screen(on = false); sleep.off(); return askUnseen(awake = true) }" in service && "woke = true; engine.screen(on = true)" in service && "sleep.wrote(); request(" in service)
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

    // ---- PR-SETUP-1 ----

    @Test
    fun `setup asks nothing about emulators, and ends with what the app found`() {
        // Its steps, as the app has them: nothing about an emulator, no folder to pick, and the last says what was found.
        val setup = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Setup.kt").readText()
        val steps = setup.substringAfter("when (index) {").substringBefore("\n        }")
        assertTrue("SavesPage" in steps && "EmulatorLinkPage" !in steps && "BrowsePage" !in steps, steps)
        assertFalse("setChosen" in setup.substringAfter("val finish = {").substringBefore("\n    }"))
        // What its last step does: looks, and an emulator not found waits, undecided, for its first save.
        save(games, "nds/Fourth.sav", 9)
        Engine.installedForTest = { listOf(app("melonds", "melonDS"), app("ppsspp", "PPSSPP")) }
        addGames(games.path); engine.library.refreshNow()
        engine.sync("setup")
        assertTrue(engine.chosen("melonds"))
        assertNull(engine.store.chosen("ppsspp")); assertEquals("Save once to start", engine.tiles().single { it.id == "ppsspp" }.words)
    }

    @Test
    fun `setup's last step gives each emulator the mark Home gives it - synced, waiting for its first save, or locked`() {
        fun sign(mark: Engine.Mark?, words: String) = SavesStep.cards(HomePage.cards(listOf(tileOf("x", "X", mark, words, false)), listOf("x")), SavesStep.Phase.ENDED, null, emptySet()).single().sign
        // The same mark as on Home, so Home shows nothing that this step did not (PR-SETUP-3.16).
        assertEquals(Sign.SYNCED, sign(Engine.Mark.SYNCED, "All synced"))
        // The gray mark where the emulator has no save yet, and the red lock where Android locks its saves: never "save once".
        for (words in listOf("Save once to start", "No saves yet")) assertEquals(Sign.WAITING, sign(null, words), words); assertEquals(Sign.AWAY, sign(null, Engine.LAST_SAVE))
        assertEquals(Sign.LOCKED, sign(null, Engine.NEEDS_UNLOCK))
        // A save that needs a decision turns its emulator's card red, and is asked about on Home.
        assertEquals(Sign.NEEDS, sign(Engine.Mark.NEEDS, "1 game needs your decision"))
        // The engine's own tiles, a real one that waits and a real one that is found, read the same way.
        server.games += FakeServer.Game(8, "nds", "Fourth")
        save(games, "nds/Fourth.sav", 9); File(games, "nds/Fourth.nds").writeBytes(contents("Fourth"))
        Engine.installedForTest = { listOf(app("melonds", "melonDS"), app("ppsspp", "PPSSPP")) }
        addGames(games.path); engine.library.refreshNow(); engine.sync("setup")
        val cards = SavesStep.cards(HomePage.cards(engine.tiles(), Emulators.known.map { it.id }), SavesStep.Phase.ENDED, null, emptySet())
        assertEquals(mapOf("melonds" to Sign.SYNCED, "ppsspp" to Sign.WAITING), cards.associate { it.id to it.sign })
        assertEquals(LookEnd.FINE, engine.standing)
    }

    @Test
    fun `a game's card and page say where it is - the storage by an icon, the folder in words, and two of one title by their folders`() {
        // A card that can be taken out, or the device's own storage.
        assertEquals(PxIcon.Card, TilePlace.icon("/storage/1A2B-3C4D/saves/mGBA")); assertEquals(PxIcon.Handheld, TilePlace.icon("/storage/emulated/0/RetroArch/saves"))
        assertEquals(PxIcon.Handheld, TilePlace.icon("/storage/emulated/0/Android/data/app.one/files/saves"))
        // Two cards of one title in a list are the ones told apart by their folders.
        fun card(title: String, place: String, at: Long = 0) = EmulatorPage.Item(place + "/" + title, title, "gba", played = at > 0, at = at, place = place)
        val two = listOf(card("Unbound (v2)", "/storage/1A2B-3C4D/ROMs/gba"), card("Minish Cap", "/storage/emulated/0/ROMs/gba"), card("Unbound", "/storage/emulated/0/ROMs/hacks", 5), card("Tetris", "/storage/emulated/0/ROMs/gba"))
        assertEquals(setOf("Unbound"), EmulatorPage.twins(two))
        // In one and the same folder the folder tells nothing: the console stands there as on every other card.
        assertEquals(emptySet<String>(), EmulatorPage.twins(two.map { it.copy(place = "/roms/gba") }))
        // Each of the two shows the folder it is in, in the place of the console; every other card shows the console.
        assertEquals(listOf("gba", "GBA", "hacks · 25 Dec", "GBA"), two.map { EmulatorPage.line(it, it.name in EmulatorPage.twins(two), null) { "25 Dec" }.text })
        // The storage icon is where the game's file is: on a card that can be taken out, or on the device itself.
        assertEquals(listOf(PxIcon.Card, PxIcon.Handheld, PxIcon.Handheld, PxIcon.Handheld), two.map { EmulatorPage.storage(it) })
        // The page says it in full, as the app names places everywhere.
        assertEquals("Saves: SD card/saves/mGBA", GamePage.way("Saves", "/storage/1A2B-3C4D/saves/mGBA").spoken()); assertEquals("Game: This device/ROMs/gba", GamePage.way("Game", "/storage/emulated/0/ROMs/gba").spoken())
        assertEquals("Saves: SD card", GamePage.way("Saves", "/storage/1A2B-3C4D").spoken()); assertEquals("Saves: This device", GamePage.way("Saves", "/storage/emulated/0").spoken())
        // The place of a save is the folder it lies in: RetroArch's below its saves folder.
        val file = save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
        val status = engine.snapshot.value.statuses.single { it.source == null }
        assertEquals(file.parentFile.invariantSeparatorsPath, engine.savePlace(status))
    }

    @Test
    fun `what answers the player's own press stands above Paused while everything is paused, and never above Unlock, Choose or Games not found otherwise`() {
        val release = Release("0.9.2", 1, "", ""); val file = BottomCards.GameFile("gba/a.gba", "Astro Boy", "gba", 8, why = "no", noRoom = true)
        val facts = BottomCards.Facts(locked = listOf(BottomCards.Emulator("ppsspp", "PPSSPP")), choose = listOf(BottomCards.Emulator("melonds", "melonDS", "Saves cannot be reached")), gamesFolder = false, server = false,
            gameOpen = BottomCards.GameSave("Metroid", ""), failedDownloads = listOf(file), update = UpdateState.Failed(release, "no", again = true))
        fun kinds(facts: BottomCards.Facts) = BottomCards.all(facts).map { it.kind.name }
        val own = listOf("GAME_OPEN", "DOWNLOAD_FAILED", "UPDATE_FAILED"); val blocks = listOf("LOCKED", "SAVE_FOLDER", "GAMES_FOLDER")
        assertEquals(listOf("NO_SERVER") + blocks + own, kinds(facts))
        // A download that failed can only be tried again, and waits below: Resume is always seen.
        assertEquals(listOf("NO_SERVER", "GAME_OPEN", "UPDATE_FAILED", "PAUSED") + blocks + "DOWNLOAD_FAILED", kinds(facts.copy(paused = true)))
        assertEquals("PAUSED", kinds(BottomCards.Facts(paused = true, failedDownloads = listOf(file))).first())
        // An update on its way as well.
        for (going in listOf(UpdateState.Downloading(release, 0.5f), UpdateState.Installing(release))) {
            assertEquals(blocks + "UPDATING", kinds(facts.copy(server = true, gameOpen = null, failedDownloads = emptyList(), update = going)))
            assertEquals(listOf("UPDATING", "PAUSED") + blocks, kinds(facts.copy(server = true, gameOpen = null, failedDownloads = emptyList(), update = going, paused = true)))
        }
        // A game that downloads by itself, and a save on its way, are no answer: they stay behind.
        assertEquals(listOf("PAUSED", "DOWNLOADING"), kinds(BottomCards.Facts(paused = true, download = BottomCards.Download(file, 1, 1, 0.5f))))
    }

    @Test
    fun `with Unlock done and no connection to this device Restart is not offered`() {
        val app = RuntimeEnvironment.getApplication(); File(app.noBackupFilesDir, "bridge-key.pem").apply { parentFile?.mkdirs(); writeText("key") }; org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS)
        try { ProtectedAccess.shut = false; assertTrue(engine.canRestart()); ProtectedAccess.shut = true; assertFalse(engine.canRestart()) } finally { ProtectedAccess.shut = false; File(app.noBackupFilesDir, "bridge-key.pem").delete() }
    }

    @Test
    fun `the bottom card is the most pressing thing there is to show, one at a time, and never says that all is synced`() {
        fun status(state: GameState, detail: String = "") = io.github.anakin06labs.pixelrelay.core.GameStatus("gba/zelda", "The Minish Cap (USA)", "gba", "mGBA/The Minish Cap (USA).srm", state, detail)
        val tiles = listOf(BottomCards.SaveTile("11:10 AM", THIS_DEVICE, "8 KB", Choice.MINE), BottomCards.SaveTile("11:02 AM", "Nova", "8 KB", Choice.THEIRS))
        // Nothing to say: no card. It never comes up to say that all is synced.
        assertNull(BottomCards.first(BottomCards.Facts())); assertNull(BottomCards.first(BottomCards.Facts(emulators = 10)))
        // Everything at once: one card at a time, in the order Home lists them.
        val all = BottomCards.Facts(
            decisions = listOf(BottomCards.Decision(status(GameState.CONFLICT), tiles), BottomCards.Decision(status(GameState.HELD), tiles, doubt = io.github.anakin06labs.pixelrelay.core.Doubt.SMALLER)), server = false,
            locked = listOf(BottomCards.Emulator("ppsspp", "PPSSPP"), BottomCards.Emulator("dolphin", "Dolphin")), choose = listOf(BottomCards.Emulator("retroarch", "RetroArch", "Saves cannot be reached", unreachable = true)),
            gamesFolder = false, background = false, emulators = 0, standing = LookEnd.NO_ANSWER, moving = Engine.MovingSave(true, "The Minish Cap", "The Minish Cap (USA).srm", "retroarch", 5),
        )
        val kinds = BottomCards.all(all).map { it.kind }
        assertEquals(listOf(BottomCards.Kind.CHOICE, BottomCards.Kind.HELD, BottomCards.Kind.NO_SERVER, BottomCards.Kind.LOCKED, BottomCards.Kind.SAVE_FOLDER, BottomCards.Kind.GAMES_FOLDER, BottomCards.Kind.BACKGROUND, BottomCards.Kind.NO_EMULATORS, BottomCards.Kind.SERVER_AWAY, BottomCards.Kind.MOVING), kinds)
        assertEquals(kinds, kinds.sorted(), "the order of the kinds is the order they come up in")
        assertEquals(BottomCards.Kind.CHOICE, BottomCards.first(all)!!.kind)
        // Each settled, the next comes up.
        assertEquals(BottomCards.Kind.NO_SERVER, BottomCards.first(all.copy(decisions = emptyList()))!!.kind)
        assertEquals(BottomCards.Kind.LOCKED, BottomCards.first(all.copy(decisions = emptyList(), server = true))!!.kind)
        // The words are the page's own, and the same at every level.
        fun card(facts: BottomCards.Facts) = BottomCards.first(facts)!!
        fun said(card: BottomCards.Card) = listOf(card.name, card.file, card.first, card.second, card.button)
        assertEquals(listOf("The Minish Cap", "The Minish Cap (USA).srm", "Two different saves", "Pick the one to play · Both are kept", null), said(card(BottomCards.Facts(decisions = listOf(BottomCards.Decision(status(GameState.CONFLICT), tiles))))))
        assertEquals(tiles, card(BottomCards.Facts(decisions = listOf(BottomCards.Decision(status(GameState.CONFLICT), tiles)))).saves)
        // A save held back is the same card with the same two tiles: only its first line changes, to the reason.
        val held = card(BottomCards.Facts(decisions = listOf(BottomCards.Decision(status(GameState.HELD), tiles, doubt = io.github.anakin06labs.pixelrelay.core.Doubt.SMALLER))))
        assertEquals(listOf("The Minish Cap", "The Minish Cap (USA).srm", "Smaller save", "Pick the one to play · Both are kept", null), said(held)); assertEquals(tiles, held.saves)
        assertEquals(setOf("Blank save", "Smaller save", "Missing files", "Major change", "Different format", "Older save"),
            io.github.anakin06labs.pixelrelay.core.Doubt.entries.map(BottomCards::heldReason).toSet()); assertEquals("Two different saves", BottomCards.heldReason(null))
        assertEquals(listOf("Server", "Not connected", "Not synced", "Connect your server", "Connect"), said(card(BottomCards.Facts(server = false))))
        assertEquals(listOf("PPSSPP", "Saves locked by Android", "Not synced", "Unlock to sync its saves", "Unlock"), said(card(BottomCards.Facts(locked = listOf(BottomCards.Emulator("ppsspp", "PPSSPP"))))))
        // Android locks all of them together: one card, with one Unlock for all.
        val four = card(BottomCards.Facts(locked = List(4) { BottomCards.Emulator("e$it", "E$it") }))
        assertEquals(listOf("4 emulators", "Saves locked by Android", "Not synced", "Unlock once, for all of them", "Unlock"), said(four)); assertEquals(Sign.LOCKED, four.sign)
        assertEquals(1, BottomCards.all(BottomCards.Facts(locked = List(4) { BottomCards.Emulator("e$it", "E$it") })).size)
        assertEquals(listOf("RetroArch", "Saves cannot be reached", "Not synced", "Choose its save folder", "Choose"), said(card(BottomCards.Facts(choose = listOf(BottomCards.Emulator("retroarch", "RetroArch", "Saves cannot be reached", unreachable = true))))))
        assertEquals(listOf("Games not found", "Choose"), card(BottomCards.Facts(gamesFolder = false)).let { listOf(it.first, it.button) })
        assertEquals(listOf("Sync stops in games", "Allow"), card(BottomCards.Facts(background = false)).let { listOf(it.first, it.button) })
        assertEquals(listOf("This device", "", "No emulators found", "", null), said(card(BottomCards.Facts(emulators = 0))))
        assertEquals(listOf("Server", "", "Server not reached", "Saves sync when it is back", null), said(card(BottomCards.Facts(standing = LookEnd.NO_ANSWER))))
        val moving = card(BottomCards.Facts(moving = Engine.MovingSave(true, "The Minish Cap", "The Minish Cap (USA).srm", "retroarch", 5)))
        assertEquals(listOf("The Minish Cap", "Save · The Minish Cap (USA).srm", "Uploading", "", null), said(moving)); assertTrue(moving.bar); assertEquals(Sign.UP, moving.sign)
        assertEquals("Downloading" to Sign.DOWN, card(BottomCards.Facts(moving = Engine.MovingSave(false, "A", "a.srm", "retroarch", 5))).let { it.first to it.sign })
        // "No emulators found" comes after every card that has a button.
        assertEquals(BottomCards.Kind.BACKGROUND, card(BottomCards.Facts(background = false, emulators = 0)).kind)
        // The launcher stops a closed app: said, and Unlock ends it. Where an emulator is locked, its own card asks for the same.
        assertEquals(listOf("Sync stops when closed", "Unlock"), card(BottomCards.Facts(stops = true)).let { listOf(it.first, it.button) })
        assertEquals("pairing", BottomCards.route(card(BottomCards.Facts(stops = true))))
        assertEquals(BottomCards.Kind.LOCKED, BottomCards.all(BottomCards.Facts(stops = true, locked = listOf(BottomCards.Emulator("nethersx2", "NetherSX2")))).single().kind)
        // What needs the player is red, with one button or the two saves; what the app waits out by itself is gray and has nothing to press.
        for (one in BottomCards.all(all)) {
            assertEquals(one.sign.tone == SignTone.NEEDS, one.pressable, one.kind.name)
            assertTrue(one.button == null || one.saves.isEmpty(), "one thing to press: ${one.kind}")
            assertTrue(one.button?.matches(Regex("[A-Z][a-z]+( [a-z]+)?")) != false, "a button of more than two words: ${one.button}")
        }
        // At the end of a move the card says "Synced" for a moment and goes; it never keeps a card with something to press waiting.
        val done = BottomCards.synced(Engine.Ended(Engine.MovingSave(true, "The Minish Cap", "The Minish Cap (USA).srm", "retroarch", 5), 1))!!
        assertEquals(listOf("The Minish Cap", "Save · The Minish Cap (USA).srm", "Synced", "Just now", null), said(done)); assertFalse(done.bar); assertEquals(Sign.SYNCED, done.sign)
        assertEquals(done, BottomCards.shown(null, done)); assertNull(BottomCards.shown(null, null))
        assertEquals(four, BottomCards.shown(four, done)); card(BottomCards.Facts(standing = LookEnd.NO_ANSWER)).let { assertEquals(it, BottomCards.shown(it, done), "\"Synced\" stands over what is wrong") }
        // One press leads to the page where it is settled; Allow opens Android's own screen, and a card with nothing to press leads nowhere.
        assertEquals(listOf(null, null, "server", "pairing", "browse|retroarch", "browse|@games", null, null, null, null), BottomCards.all(all).map(BottomCards::route))
        // No card comes up over the pages that settle what it asks for.
        for (page in listOf("home", "history", "settings", "emu|retroarch", "game|@retroarch|gba/a.gba", "about", "link|retroarch", "browse|retroarch")) assertTrue(BottomCards.onPage(page), page)
        for (page in listOf("pairing", "pairing|ppsspp", "server", "library")) assertFalse(BottomCards.onPage(page), page)
        // The app draws it once, for every page: no page makes a card of its own.
        val main = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        assertTrue("val up = BottomCards.first(facts, onEmulator, onGame, " in main && "BottomCardHost(engine, card, saveTiles" in main && "LocalCardFacts provides facts" in main)
        // Setup has no frame: there the folder browser, and nothing else, is given the folder's card by the card's own file.
        val hosts = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app").listFiles()!!.associate { it.name to Regex("BottomCardHost\\(engine, card").findAll(it.readText()).count() }.filterValues { it > 0 }
        assertEquals(mapOf("MainActivity.kt" to 1, "BottomCard.kt" to 1), hosts)
        assertTrue("BrowsePage(engine, which, \"Games folder\", pick, back)\n            BottomCardHost(engine, card" in java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/BottomCard.kt").readText().replace("\r\n", "\n"))
    }

    @Test
    fun `on an emulator's page the bottom card is that emulator's and its games', in the order the page gives, each with its own words and its one button`() {
        fun status(title: String, state: GameState, detail: String = "") = io.github.anakin06labs.pixelrelay.core.GameStatus("gba/$title", title, "gba", "mGBA/$title.srm", state, detail)
        val tiles = listOf(BottomCards.SaveTile("11:10 AM", THIS_DEVICE, "8 KB", Choice.MINE), BottomCards.SaveTile("11:02 AM", "Nova", "8 KB", Choice.THEIRS))
        val nova = BottomCards.SaveTile("11:02 AM", "Nova", "8 KB", Choice.THEIRS)
        val file = BottomCards.GameFile("gba/Astro Boy (USA).gba", "Astro Boy (USA)", "gba", 8L shl 20)
        val free = (203.2 * (1L shl 30)).toLong()
        val all = BottomCards.Facts(
            decisions = listOf(BottomCards.Decision(status("Zelda", GameState.CONFLICT), tiles, "retroarch"), BottomCards.Decision(status("Mario", GameState.HELD), tiles, "retroarch", io.github.anakin06labs.pixelrelay.core.Doubt.SMALLER), BottomCards.Decision(status("Other", GameState.CONFLICT), tiles, "ppsspp")),
            server = false, locked = listOf(BottomCards.Emulator("retroarch", "RetroArch"), BottomCards.Emulator("ppsspp", "PPSSPP")),
            choose = listOf(BottomCards.Emulator("retroarch", "RetroArch", "No new saves here"), BottomCards.Emulator("dolphin", "Dolphin", "Saves cannot be reached")),
            gamesFolder = false, background = false, standing = LookEnd.NO_ANSWER, moving = Engine.MovingSave(true, "Zelda", "Zelda.srm", "retroarch", 5),
            ticked = BottomCards.Ticked(3, 24L shl 20, free, "SD card/ROMs"),
            newer = listOf(BottomCards.Newer(status("Metroid", GameState.WAITING_FOR_EMULATOR), nova, "retroarch", true), BottomCards.Newer(status("Theirs", GameState.WAITING_FOR_EMULATOR), null, "ppsspp", false)),
            failedDownloads = listOf(file.copy(why = "Not enough storage", noRoom = true)),
            failedSyncs = listOf(BottomCards.Failed(status("Tetris", GameState.FAILED), "retroarch"), BottomCards.Failed(status("Lumines", GameState.FAILED), "ppsspp")),
            download = BottomCards.Download(file, 2, 3, 0.55f), off = listOf(BottomCards.Emulator("retroarch", "RetroArch")),
        )
        // The order when several apply: games ticked; two different saves; a save held back; (a newer save;) no server; the emulator locked; a save folder
        // to choose; no games folder; not allowed in the background; a download that failed; the server not reached; a sync that failed; a download
        // running; a save moving; sync switched off.
        val here = BottomCards.all(all, "retroarch")
        assertEquals(listOf(K.TICKED, K.CHOICE, K.HELD, K.NEWER, K.NO_SERVER, K.LOCKED, K.SAVE_FOLDER, K.GAMES_FOLDER, K.BACKGROUND, K.DOWNLOAD_FAILED, K.SERVER_AWAY, K.SYNC_FAILED, K.DOWNLOADING, K.MOVING, K.SYNC_OFF), here.map { it.kind })
        assertEquals(here.map { it.kind }.sorted(), here.map { it.kind }, "the order of the kinds is the order they come up in")
        assertEquals(K.TICKED, BottomCards.first(all, "retroarch")!!.kind)
        // Kept to this emulator and its games: nothing of another emulator's comes up here.
        assertEquals(listOf("Zelda", "Mario", "Metroid", "Tetris", "Zelda"), here.filter { it.kind in setOf(K.CHOICE, K.HELD, K.NEWER, K.SYNC_FAILED, K.MOVING) }.map { it.name })
        assertEquals(listOf("RetroArch", "RetroArch", "RetroArch"), here.filter { it.kind in setOf(K.LOCKED, K.SAVE_FOLDER, K.SYNC_OFF) }.map { it.name })
        assertEquals("Unlock to sync its saves", here.single { it.kind == K.LOCKED }.second)
        val other = BottomCards.all(all, "ppsspp")
        assertEquals(listOf(K.TICKED, K.CHOICE, K.NEWER, K.NO_SERVER, K.LOCKED, K.GAMES_FOLDER, K.BACKGROUND, K.DOWNLOAD_FAILED, K.SERVER_AWAY, K.SYNC_FAILED, K.DOWNLOADING), other.map { it.kind })
        assertEquals(listOf("Other", "Theirs", "PPSSPP", "Lumines"), other.filter { it.kind in setOf(K.CHOICE, K.NEWER, K.LOCKED, K.SYNC_FAILED) }.map { it.name })
        // On the other pages: every emulator's, the two locked ones as one card; no games are ticked there, and "Sync off" is said on the emulator's own page only.
        val home = BottomCards.all(all)
        assertTrue(K.TICKED !in home.map { it.kind } && K.SYNC_OFF !in home.map { it.kind }); assertEquals("2 emulators", home.single { it.kind == K.LOCKED }.name)
        assertEquals(3, home.count { it.kind == K.CHOICE || it.kind == K.HELD }); assertEquals(1, home.count { it.kind == K.DOWNLOADING })
        // A download is shown on every page, the same card: the game, its console and size, how far the queue is, and the bar. Its one button is Cancel.
        fun said(card: BottomCards.Card) = listOf(card.name, card.file, card.first, card.second, card.button)
        fun one(kind: BottomCards.Kind, cards: List<BottomCards.Card> = here) = cards.single { it.kind == kind }
        val down = one(K.DOWNLOADING)
        assertEquals(listOf("Astro Boy", "GBA · 8 MB", "Downloading 2 of 3", "", "Cancel"), said(down)); assertTrue(down.bar); assertEquals(0.55f, down.fraction); assertEquals(Sign.DOWN, down.sign)
        assertEquals(said(down), said(one(K.DOWNLOADING, home))); assertEquals(BottomCards.Act.Cancel(file.key), BottomCards.act(down))
        // Games ticked under "On server": the count, the size and the room left, then where they go. To press: Download.
        val ticked = one(K.TICKED)
        assertEquals(listOf("3 games chosen", "24 MB · 203.2 GB free", "Ready to download", "To ROMs", "Download"), said(ticked)); assertEquals(BottomCards.Act.Download, BottomCards.act(ticked))
        assertEquals("1 game chosen", BottomCards.first(BottomCards.Facts(ticked = BottomCards.Ticked(1, 8L shl 20, null, "ROMs")), "retroarch")!!.name)
        assertNull(BottomCards.first(BottomCards.Facts(ticked = BottomCards.Ticked(0, 0, free, "ROMs")), "retroarch"))
        // A download that failed: the game with its console and size, "Not downloaded" and the one reason. To press: Retry.
        val failed = one(K.DOWNLOAD_FAILED)
        assertEquals(listOf("Astro Boy", "GBA · 8 MB", "Not downloaded", "Not enough storage", "Retry"), said(failed)); assertEquals(BottomCards.Act.Retry(file.key), BottomCards.act(failed))
        assertEquals(Sign.NOT_DOWNLOADED, failed.sign); assertEquals(SignTone.NEEDS, failed.sign.tone)
        assertEquals("The file that arrived is not the one the server lists", BottomCards.downloadReason("The file that arrived is not the one the server lists."))
        // A newer save waits for its emulator to be closed and opened again: the save itself is shown, and Restart does both.
        val newer = one(K.NEWER)
        assertEquals(listOf("Metroid", "Metroid.srm", "Newer save found", "Closes RetroArch to load it", "Restart"), said(newer)); assertEquals(nova, newer.shown); assertTrue(newer.saves.isEmpty())
        assertEquals(Sign.NEWER, newer.sign); assertEquals(BottomCards.Act.Restart("retroarch"), BottomCards.act(newer))
        // Where the app cannot restart the emulator itself the card has no button, and says what loads it then.
        one(K.NEWER, other).let { assertEquals(listOf("Theirs", "Theirs.srm", "Newer save found", "Close PPSSPP to load it", null), said(it)); assertNull(it.shown); assertNull(BottomCards.act(it)) }
        // A sync that did not go through: nothing to press.
        assertEquals(listOf("Tetris", "Tetris.srm", "Sync failed", "Trying again by itself", null), said(one(K.SYNC_FAILED)))
        // Sync switched off: the emulator, the gray pause mark, and "Turn on". It stays up for as long as no other card applies, and is the last.
        val off = one(K.SYNC_OFF)
        assertEquals(listOf("RetroArch", "Saves stay on this device", "Sync off", "Turn on to sync its saves", "Turn on"), said(off)); assertEquals(Sign.PAUSED, off.sign)
        assertEquals(BottomCards.Act.TurnOn("retroarch", "RetroArch"), BottomCards.act(off))
        assertEquals(K.SYNC_OFF, BottomCards.first(BottomCards.Facts(off = listOf(BottomCards.Emulator("retroarch", "RetroArch"))), "retroarch")!!.kind)
        assertNull(BottomCards.first(BottomCards.Facts(off = listOf(BottomCards.Emulator("retroarch", "RetroArch"))))); assertNull(BottomCards.first(BottomCards.Facts(off = listOf(BottomCards.Emulator("retroarch", "RetroArch"))), "ppsspp"))
        // The three reasons a save folder is to be chosen are the line under the emulator's name; the two lines in the middle and the button are the same.
        for (reason in listOf("Saves found in 2 folders", "Saves cannot be reached", "No new saves here"))
            assertEquals(listOf("PPSSPP", reason, "Not synced", "Choose its save folder", "Choose"), said(BottomCards.first(BottomCards.Facts(choose = listOf(BottomCards.Emulator("ppsspp", "PPSSPP", reason))), "ppsspp")!!))
        // What each button does: one press leads to where it is settled.
        assertEquals(BottomCards.Act.Go("pairing"), BottomCards.act(one(K.LOCKED))); assertEquals(BottomCards.Act.Go("browse|retroarch"), BottomCards.act(one(K.SAVE_FOLDER)))
        assertEquals(BottomCards.Act.Go("server"), BottomCards.act(one(K.NO_SERVER))); assertEquals(BottomCards.Act.Go("browse|@games"), BottomCards.act(one(K.GAMES_FOLDER)))
        assertEquals(BottomCards.Act.Saves, BottomCards.act(one(K.CHOICE))); assertEquals(BottomCards.Act.Allow, BottomCards.act(one(K.BACKGROUND))); assertNull(BottomCards.act(one(K.SERVER_AWAY)))
        for (card in here + home) {
            assertTrue(card.button == null || card.saves.isEmpty(), "one thing to press: ${card.kind}")
            assertTrue(card.button?.matches(Regex("[A-Z][a-z]+( [a-z]+)?")) != false, "a button of more than two words: ${card.button}")
        }
        // Which page is an emulator's.
        assertEquals("retroarch", BottomCards.emulatorOf("emu|retroarch")); assertNull(BottomCards.emulatorOf("home")); assertNull(BottomCards.emulatorOf("game|@retroarch|gba/a.gba")); assertEquals("retroarch", BottomCards.emulatorOf("link|retroarch"))
        // The frame works the card out for the page shown and does what its button says; X presses it from anywhere.
        val main = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        assertTrue("val onEmulator = BottomCards.emulatorOf(screen)" in main && "when (val act = card?.let(BottomCards::act))" in main && "engine.library.cancel(act.game)" in main && "engine.library.goNow(act.game)" in main && "engine.restartToLoad(it)" in main && "engine.turnOn(act.emulator, act.name)" in main)
    }

    @Test
    fun `a download that runs is shown by its game, its place in the queue and how far it is, and a game that waits says Waiting and has no box to tick`() {
        fun game(title: String, id: Long, bytes: Long) = io.github.anakin06labs.pixelrelay.core.LibraryGame("gba", title, null, io.github.anakin06labs.pixelrelay.core.RemoteRom(id, "gba", title, "$title.gba", bytes))
        val games = listOf(game("Aladdin", 1, 2L shl 20), game("Astro Boy", 2, 8L shl 20), game("Banjo Pilot", 3, 8L shl 20), game("Axelay", 4, 1L shl 20))
        val state = LibraryState(games = games, transfers = listOf(Transfer(games[0].key, "Aladdin", 2L shl 20, 2L shl 20, done = true), Transfer(games[1].key, "Astro Boy", 55, 100), Transfer(games[2].key, "Banjo Pilot", 0, 8L shl 20)))
        val (now, failed) = downloadFacts(state)
        assertEquals(BottomCards.Download(BottomCards.GameFile(games[1].key, "Astro Boy", "gba", 100), 2, 3, 0.55f), now); assertEquals(emptyList(), failed)
        // The game with bytes on their way downloads; the others of the queue wait; one that has arrived is neither.
        val moves = EmulatorPage.moves(state)
        assertEquals(mapOf(games[1].key to EmulatorPage.Moving(EmulatorPage.Move.DOWNLOADING, 0.55f), games[2].key to EmulatorPage.Moving(EmulatorPage.Move.WAITING)), moves)
        val items = games.map { EmulatorPage.Item(it.key, it.title, "gba", onServer = true, bytes = it.sizeBytes) }
        fun line(at: Int) = EmulatorPage.line(items[at], false, moves[items[at].key]) { "" }
        // A bar in the place of the size while it downloads, "Waiting" there while it waits, and the size otherwise. No storage icon and no day.
        assertEquals(EmulatorPage.Line("GBA", 0.55f), line(1)); assertEquals(EmulatorPage.Line("GBA · Waiting"), line(2)); assertEquals(EmulatorPage.Line("GBA · 1 MB"), line(3))
        assertTrue(items.all { EmulatorPage.storage(it) == null })
        // Neither has a box to tick, and A on it does nothing, in the grid and in the list; the other games keep their boxes while a download runs.
        assertEquals(listOf(false, false, true), listOf(1, 2, 3).map { EmulatorPage.tickable(items[it], moves[items[it].key]) })
        assertEquals(listOf(EmulatorPage.Press.NOTHING, EmulatorPage.Press.NOTHING, EmulatorPage.Press.TICK), listOf(1, 2, 3).map { EmulatorPage.press(items[it], false, moves[items[it].key]) })
        assertEquals(listOf(EmulatorPage.Press.NOTHING, EmulatorPage.Press.NOTHING, EmulatorPage.Press.DETAILS), listOf(1, 2, 3).map { EmulatorPage.press(items[it], true, moves[items[it].key]) })
        // What is ticked and can still be downloaded is what the card counts: a game that began to download meanwhile is no longer among it.
        val picked = setOf(items[1].key, items[3].key, "gba/Gone.gba")
        assertEquals(listOf("Axelay"), EmulatorPage.ticked(items, picked, moves).map { it.title })
        assertEquals(BottomCards.Ticked(1, 1L shl 20, 5, "ROMs"), EmulatorPage.chosen(EmulatorPage.ticked(items, picked, moves), 5, "ROMs")); assertNull(EmulatorPage.chosen(emptyList(), 5, "ROMs"))
        // One cut off on its way goes on by itself, and waits; one that failed is not in the queue any more, and comes up as its own card.
        val cut = state.copy(transfers = listOf(Transfer(games[1].key, "Astro Boy", 55, 100, error = WAITING), Transfer(games[2].key, "Banjo Pilot", 0, 100, error = NO_ROOM, why = "Not enough storage")))
        assertEquals(mapOf(games[1].key to EmulatorPage.Moving(EmulatorPage.Move.WAITING)), EmulatorPage.moves(cut))
        val (none, bad) = downloadFacts(cut)
        assertNull(none); assertEquals(listOf(BottomCards.GameFile(games[2].key, "Banjo Pilot", "gba", 100, why = "Not enough storage", noRoom = true)), bad)
        assertEquals("Not enough storage", BottomCards.first(BottomCards.Facts(failedDownloads = bad))!!.second)
        // Nothing on its way: no card, and nothing waits.
        assertEquals(null to emptyList<BottomCards.GameFile>(), downloadFacts(LibraryState(games = games))); assertTrue(EmulatorPage.moves(LibraryState(games = games)).isEmpty())
    }

    @Test
    fun `Delete brings up the warning with the game's name, Cancel first, and deletes nothing before Delete is pressed - a Delete that is refused is said until the next press`() {
        val bytes = (1.9 * (1L shl 30)).toLong()
        val warning = Warning.delete("Armored Core 3", bytes)
        assertEquals("Delete Armored Core 3?", warning.heading)
        assertEquals("Are you sure you want to delete this from your storage? 1.9 GB. Its save stays, and the game can be downloaded again.", warning.text)
        assertEquals("Delete", warning.act); assertEquals("Cancel", Warning.CANCEL)
        var deleted = 0
        try {
            Warnings.ask(warning) { deleted++ }; assertEquals(warning, Warnings.up!!.warning); assertEquals(0, deleted)
            // Cancel, or B: the warning closes, and nothing is deleted.
            Warnings.cancel(); assertNull(Warnings.up); assertEquals(0, deleted); Warnings.confirm(); assertEquals(0, deleted)
            Warnings.ask(warning) { deleted++ }; Warnings.confirm(); assertNull(Warnings.up); assertEquals(1, deleted)
        } finally { Warnings.cancel() }
        // Cancel is what the highlight stands on first, B is Cancel, and the highlight cannot leave the warning.
        val code = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Warning.kt").readText()
        assertTrue("{ Warnings.cancel() }, primary = false, autoFocus = asked to touched, key = PadKey.B)" in code && "BackHandler { Warnings.cancel() }" in code && "onExit = { cancelFocusChange() }" in code)
        assertTrue(code.indexOf("PixelButton(Warning.CANCEL") < code.indexOf("DangerButton(asked.warning.act)"))
        // It is the one pop-up there is: drawn once by the frame, and nothing else covers a page.
        val app = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app").listFiles()!!
        assertEquals(1, app.sumOf { Regex("^\\s+WarningHost\\(\\)", RegexOption.MULTILINE).findAll(it.readText()).count() })
        for (other in listOf("AlertDialog(", "Dialog(", "Popup(", "ModalBottomSheet(")) assertTrue(app.none { other in it.readText() }, "$other covers a page")
        // "Delete" asks first wherever it stands, and a game is deleted in no other way.
        assertEquals(setOf("Games.kt"), app.filter { "Warnings.ask(Warning.delete(" in it.readText() }.map { it.name }.toSet())
        assertEquals(setOf("Games.kt", "Library.kt"), app.filter { "removeHere(" in it.readText() }.map { it.name }.toSet())
        // Refused: the bottom card shows the game with its console and size, "Not deleted" and the one reason. Nothing to press.
        val game = BottomCards.GameFile("ps2/Armored Core 3.iso", "Armored Core 3", "ps2", bytes, Kept.NotThere)
        try {
            PageCards.refused(game, now = 10_000)
            val card = BottomCards.first(BottomCards.Facts(notDeleted = PageCards.notDeleted, decisions = emptyList(), standing = LookEnd.NO_ANSWER))!!
            assertEquals(listOf("Armored Core 3", "PS2 · 1.9 GB", "Not deleted", "The server does not have this game", null), listOf(card.name, card.file, card.first, card.second, card.button))
            assertFalse(card.pressable); assertEquals(Sign.NOT_DELETED, card.sign); assertEquals(SignTone.NEEDS, card.sign.tone); assertNull(BottomCards.act(card))
            // It goes with the next press, of a button or a tap; the press that asked for it is not that one.
            PageCards.pressed(now = 10_100); assertNotNull(PageCards.notDeleted); PageCards.pressed(now = 11_000); assertNull(PageCards.notDeleted)
        } finally { PageCards.pressed(now = Long.MAX_VALUE) }
        assertEquals("The server does not have this game", Kept.Different.words); assertEquals("Server not reached", Kept.of(java.net.ConnectException("refused")).words); assertEquals("The game is downloading", Kept.Moving.words)
        val main = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        assertTrue("PageCards.pressed()" in main.substringAfter("override fun dispatchKeyEvent").substringBefore("override fun dispatchTouchEvent") && "PageCards.pressed()" in main.substringAfter("override fun dispatchTouchEvent").substringBefore("override fun onStart"))
    }

    @Test
    fun `the details of a game in the list view use the words of the game's page, and those of a game on the server say where it goes and the room left`() {
        val gb = 1L shl 30
        // A game on this device: its console and size, and in full where the game and its saves are, as on the game's page.
        assertEquals("PlayStation 2 · 1.9 GB", GamePage.about("ps2", (1.9 * gb).toLong(), 1, 1))
        val ways = GamePage.ways("/storage/1A2B-3C4D/ROMs/ps2", "/storage/emulated/0/Android/data/xyz.aethersx2.android/files/memcards", "/storage/emulated/0/states/ps2")
        assertEquals(listOf("Game: SD card/ROMs/ps2", "Saves: This device/NetherSX2/memcards", "States: This device/states/ps2"), ways.map { it.spoken() })
        assertEquals(listOf(PxIcon.InCard, PxIcon.InDevice, PxIcon.InDevice), ways.map { it.storage })
        // An app the list does not know is named by its package, and a folder that is the app's whole storage by the app alone.
        assertEquals(listOf("com.some.app", "saves"), GamePage.steps("/data/data/com.some.app/files/saves")); assertEquals(listOf("com.some.app"), GamePage.steps("/data/user/0/com.some.app/files"))
        // On the server: the size and where it goes, with the room left, and the newest save the server holds.
        val there = EmulatorPage.Item("ps2/God of War.iso", "God of War", "ps2", onServer = true, bytes = (7.8 * gb).toLong())
        assertEquals(
            listOf("Game: SD card/ROMs/ps2", "Saves: 25 Dec, 10:40 PM from Nova"),
            EmulatorPage.serverWays("/storage/1A2B-3C4D/ROMs/ps2", "25 Dec, 10:40 PM from Nova").map { it.spoken() },
        )
        // With no save on the server the line "Saves" is left out.
        assertEquals(listOf("Game"), EmulatorPage.serverWays("/storage/emulated/0/ROMs/ps2", null).map { it.label })
        assertEquals("203.2 GB free", EmulatorPage.room((203.2 * gb).toLong())); assertEquals("", EmulatorPage.room(null)); assertEquals("PlayStation 2 · 7.8 GB", GamePage.about(there.system, there.bytes, 1, 1))
        assertEquals("25 Dec, 10:40 PM from Nova", EmulatorPage.newestSave(5, "Nova") { "25 Dec, 10:40 PM" }); assertEquals("25 Dec, 10:40 PM", EmulatorPage.newestSave(5, null) { "25 Dec, 10:40 PM" }); assertNull(EmulatorPage.newestSave(0, "Nova") { "x" })
        val code = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/EmulatorPage.kt").readText().replace("\r\n", "\n")
        // The empty lines: one for each tab, and under "On server" that the server is not reached, while it is not.
        assertEquals("No games played", EmulatorPage.empty(EmulatorPage.Tab.PLAYED, searching = false, typed = false, read = true, LookEnd.FINE))
        assertEquals("No games found", EmulatorPage.empty(EmulatorPage.Tab.DEVICE, searching = false, typed = false, read = true, LookEnd.NO_ANSWER))
        assertEquals("No games found", EmulatorPage.empty(EmulatorPage.Tab.SERVER, searching = false, typed = false, read = true, LookEnd.FINE))
        assertEquals("Server not reached", EmulatorPage.empty(EmulatorPage.Tab.SERVER, searching = false, typed = false, read = true, LookEnd.NO_ANSWER))
        // Nor is a search without a result, or an empty server list, known before that.
        assertNull(EmulatorPage.empty(EmulatorPage.Tab.DEVICE, searching = true, typed = true, read = false, LookEnd.FINE)); assertNull(EmulatorPage.empty(EmulatorPage.Tab.SERVER, searching = false, typed = false, read = false, LookEnd.NO_ANSWER))
        // A game's saves: "none" is said only when they are known, and not while the server could not be asked.
        // Nor is a game never played here marked "No save yet" while the server may have saves of it, or has.
        assertNull(GamePage.sign(off = false, played = false, mark = null, downloading = false, unsaid = true)); assertEquals(Sign.SYNCED, GamePage.sign(off = false, played = true, mark = Sign.SYNCED, downloading = false, unsaid = true))
        assertNull(GamePage.none(known = false, LookEnd.FINE)); assertEquals("No saves yet", GamePage.none(known = true, LookEnd.FINE)); assertEquals("Server not reached", GamePage.none(known = true, LookEnd.NO_ANSWER))
        // Settings: a folder that was just added has no number of games yet, and one that is read again keeps the number it had.
        fun folder(games: Int, known: Boolean) = SettingsParts.Facts(folders = listOf(SettingsParts.Folder("ROMs", true, games)), gamesKnown = known).let { facts -> (SettingsParts.first(facts) + SettingsParts.part(SettingsParts.GAMES, facts)).toString() }
        assertFalse("0 games" in folder(0, false)); assertTrue("reading" in folder(0, false)); assertTrue("0 games" in folder(0, true)); assertTrue("12 games" in folder(12, false))
        // Its devices: read, not reached, or there.
        fun devices(known: List<SettingsParts.Device>?, away: Boolean) = SettingsParts.part(SettingsParts.SERVER, SettingsParts.Facts(paired = true, address = "http://192.0.2.10:8080", devices = known, devicesSaid = awayIf(away))).toString()
        assertTrue("Reading" in devices(null, false)); assertTrue("Server not reached" in devices(null, true)); for (one in LookEnd.entries.filter { it != LookEnd.FINE }) assertTrue(one.words in SettingsParts.part(SettingsParts.SERVER, SettingsParts.Facts(paired = true, address = "http://192.0.2.10:8080", devicesSaid = one)).toString(), one.name); assertTrue("Nova" in devices(listOf(SettingsParts.Device("Nova", "", true)), false))
        assertFalse(LibraryState().known); assertFalse(LibraryState(read = true, folderNew = true).known); assertTrue(LibraryState(read = true).known)
        // Nothing is said before the games have been read.
        assertNull(EmulatorPage.empty(EmulatorPage.Tab.PLAYED, searching = false, typed = false, read = false, LookEnd.FINE))
        // The view is one choice for all emulators, and it is remembered; the gear carries a dot only when the emulator needs the player, never for sync switched off.
        val page = code.substringAfter("fun EmulatorScreen(").substringBefore("\n}\n")
        assertTrue("engine.store.flag(\"emu:list\", true)" in page)
        assertTrue("val needs = !off && (facts.locked.any { it.id == id } || facts.choose.any { it.id == id })" in page && "dot = needs" in page)
    }

    @Test
    fun `a game on the server is under On server until its download ends, then under On device, and after Delete it is under On server again`() {
        Engine.installedForTest = { listOf(raHere) }
        farGame(5_000); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        fun under(tab: EmulatorPage.Tab) = EmulatorPage.listed(tab, engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items).map { it.title }
        assertTrue("Far" in under(EmulatorPage.Tab.SERVER)); assertFalse("Far" in under(EmulatorPage.Tab.DEVICE)); assertTrue("Mine" in under(EmulatorPage.Tab.DEVICE)); assertFalse("Mine" in under(EmulatorPage.Tab.SERVER))
        // No game is downloaded by itself.
        repeat(2) { engine.sync() }; assertEquals(0, server.gamesFetched); assertTrue("Far" in under(EmulatorPage.Tab.SERVER))
        engine.library.download(listOf(engine.library.flow.value.games.single { it.title == "Far" }))
        until("it is here") { File(roms, "gba/Far.gba").exists() && engine.library.flow.value.active.isEmpty() && engine.library.flow.value.games.any { it.title == "Far" && it.here } }
        assertTrue("Far" in under(EmulatorPage.Tab.DEVICE)); assertFalse("Far" in under(EmulatorPage.Tab.SERVER))
        // Delete: the server holds the same game, so it goes from this device, and can be downloaded again.
        assertEquals(emptyList(), removed("Far")); assertFalse(File(roms, "gba/Far.gba").exists())
        until("it is on the server only") { engine.library.flow.value.games.single { it.title == "Far" }.canFetch }
        assertTrue("Far" in under(EmulatorPage.Tab.SERVER)); assertFalse("Far" in under(EmulatorPage.Tab.DEVICE))
        // A game that is missing on the server is never deleted: it stays, and the reason is the card's.
        val why = removed("Mine").single().second
        assertTrue(File(roms, "gba/Mine.gba").isFile); assertEquals("The server does not have this game", why.words)
    }

    @Test
    fun `the two saves of a choice are each named by its time, then its device, then its size`() {
        val zone = java.time.ZoneId.of("UTC"); val locale = java.util.Locale.US
        val now = java.time.LocalDateTime.of(2026, 12, 27, 12, 0).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        val here = java.time.LocalDateTime.of(2026, 12, 27, 11, 10).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        val detail = io.github.anakin06labs.pixelrelay.core.Conflict("h", 1, "m", "Played on two devices", 1, thereBytes = 4096, sentAtMillis = here - 480_000)
        val (mine, theirs) = conflictTiles(detail, here, 8192, "Nova", null, now, zone, locale)
        assertEquals(BottomCards.SaveTile("11:10 AM", THIS_DEVICE, size(8192), Choice.MINE), mine)
        assertEquals(BottomCards.SaveTile("11:02 AM", "Nova", size(4096), Choice.THEIRS), theirs)
        // The server could not be asked who sent it: nothing is guessed.
        assertEquals("Server", conflictTiles(detail, here, 8192, null, null, now, zone, locale)[1].from)
        // A save of another day carries its day; one whose time is not known carries none.
        assertEquals("Yesterday, 11:10 AM", tileTime(here - 86_400_000, now, zone, locale)); assertEquals("", tileTime(null)); assertEquals("", tileTime(0))
        // Pressing a tile keeps that save: read in the frame's own code.
        val main = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        assertTrue("card?.status?.let { status -> PageCards.picks++; scope.background { engine.choose(status, choice) } }" in main)
    }

    @Test
    fun `a waiting choice comes up in the bottom card with its two saves, and goes once it is answered`() {
        retroArchOpen()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); save(saves, "mGBA/Game.srm", 6); engine.sync()
        Engine.installedForTest = { listOf(raHere) }
        val facts = engine.cardFacts(RuntimeEnvironment.getApplication())
        val card = BottomCards.first(facts.copy(background = true))!!
        assertEquals(BottomCards.Kind.CHOICE, card.kind); assertEquals("Game", card.name); assertEquals("Game.srm", card.file)
        assertEquals(listOf(Choice.MINE, Choice.THEIRS), card.saves.map { it.choice })
        assertEquals(THIS_DEVICE, card.saves[0].from); assertEquals("Second handheld", card.saves[1].from)
        assertEquals("I have two saves of Game.", BottomCards.asks(card)); assertEquals(Mood.ALERT, BottomCards.mood(card, syncing = false, carrying = false))
        // Answered on the card itself: the save picked is kept, and the card is gone.
        engine.choose(card.status!!, Choice.MINE)
        assertTrue(engine.cardFacts(RuntimeEnvironment.getApplication()).decisions.isEmpty())
    }

    @Test
    fun `a save the player kept as this device's own is from this device on Last played, whichever device first sent the same contents`() {
        retroArchOpen()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 9 }); val file = save(saves, "mGBA/Game.srm", 6); engine.sync()
        val status = engine.snapshot.value.needUser.single()
        // The same contents were once another device's: so it was noted when that save was first seen.
        val content = io.github.anakin06labs.pixelrelay.core.RommClient.md5(file.readBytes())
        engine.store.setText("from:${status.key}:$content", "0"); engine.store.setText("by:${status.key}:$content", "Second handheld")
        engine.choose(status, Choice.MINE)
        assertEquals(1, server.saves.count { it.data.contentEquals(file.readBytes()) }, "the save picked was not sent")
        val game = engine.homeGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)).single { it.title == "Game" }
        assertEquals(engine.thisDeviceName(), engine.savedFrom(game))
        // A save that was fetched keeps the device it came from: nothing is noted for a pick of the other save.
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 11 }); save(saves, "mGBA/Game.srm", 7); engine.sync()
        val again = engine.snapshot.value.needUser.single(); val theirs = io.github.anakin06labs.pixelrelay.core.RommClient.md5(ByteArray(400) { 11 })
        engine.choose(again, Choice.THEIRS)
        assertNull(engine.store.text("from:${again.key}:$theirs"))
    }

    @Test
    fun `Home is the emulators only, each card with the one mark, and Search finds the games of every emulator`() {
        fun tile(mark: Engine.Mark?, words: String = "", id: String = "x") = tileOf(id, id, mark, words, mark == null)
        // Green for synced, gray for waiting or off, red for what needs the player; that a game is missing on the server is not said here.
        assertEquals(Sign.SYNCED, HomePage.sign(tile(Engine.Mark.SYNCED, "All synced")))
        assertEquals(Sign.WAITING, HomePage.sign(tile(null, "Save once to start"))); assertEquals(Sign.AWAY, HomePage.sign(tile(null, Engine.LAST_SAVE)))
        assertEquals(Sign.WAITING, HomePage.sign(tile(Engine.Mark.SYNCED, "No saves yet")))
        assertEquals(Sign.PAUSED, HomePage.sign(tile(null, "Off"))); assertEquals(Sign.PAUSED, HomePage.sign(tile(null, "Paused")))
        assertEquals(Sign.LOCKED, HomePage.sign(tile(null, Engine.NEEDS_UNLOCK)))
        for (words in listOf(Engine.OUT_OF_REACH, Engine.NEEDS_USAGE, Engine.TileSay.REFUSED.words)) assertEquals(Sign.NEEDS, HomePage.sign(tile(null, words)), words)
        assertEquals(Sign.NEEDS, HomePage.sign(tile(Engine.Mark.NEEDS, "1 game needs your decision")))
        // Its save folder is to be chosen: red, where it stands, however it stood before.
        assertEquals(Sign.NEEDS, HomePage.sign(tile(Engine.Mark.SYNCED, "All synced", "ppsspp"), setOf("ppsspp")))
        assertEquals(Sign.CHECKING, HomePage.sign(tile(Engine.Mark.GOING, "Syncing"))); assertEquals(Sign.NEWER, HomePage.sign(tile(Engine.Mark.GOING, Engine.NEWER_WAITS))); assertEquals(Sign.CHECKING, HomePage.sign(tile(null, "")))
        // What the app waits out by itself is gray: nothing is shown as something to do.
        assertEquals(Sign.AWAY, HomePage.sign(tile(null, Engine.AWAY))); assertEquals(Sign.AWAY, HomePage.sign(tile(null, Engine.NOT_SYNCED)))
        assertEquals(SignTone.QUIET, Sign.AWAY.tone); assertEquals(SignTone.QUIET, Sign.WAITING.tone); assertEquals(SignTone.QUIET, Sign.PAUSED.tone)
        assertEquals(SignTone.NEEDS, Sign.LOCKED.tone); assertEquals(SignTone.NEEDS, Sign.NEEDS.tone); assertEquals(SignTone.FINE, Sign.SYNCED.tone)
        // The cards stand in the order of the list of supported emulators, and none changes its place when its mark changes.
        val order = listOf("retroarch", "armsx2", "ppsspp", "dolphin")
        val found = listOf(tile(Engine.Mark.SYNCED, "All synced", "dolphin"), tile(null, Engine.NEEDS_UNLOCK, "ppsspp"), tile(Engine.Mark.SYNCED, "All synced", "retroarch"), tile(Engine.Mark.NEEDS, "1 game", "armsx2"))
        assertEquals(order, HomePage.cards(found, order).map { it.id })
        assertEquals(order, HomePage.cards(found.map { it.copy(mark = Engine.Mark.NEEDS) }.shuffled(kotlin.random.Random(3)), order).map { it.id })
        // Four in a row on the wide screen, three on the nearly square one.
        assertEquals(4, HomePage.across(832f, 468f)); assertEquals(3, HomePage.across(640f, 480f)); assertEquals(3, HomePage.across(600f, 540f))
        // The last game played: its time today, its day before that.
        assertEquals("Last played · 10:40 PM", HomePage.lastLine(5, { "Today, 10:40 PM" }) { "Today" }); assertEquals("Last played · 25 Dec", HomePage.lastLine(5, { "25 Dec, 10:40 PM" }) { "25 Dec" })
        // The carousel: left and right move one card and stop at the ends; the one in the middle adds a line.
        assertEquals(listOf(0, 0, 1, 10, 10), listOf(0 to -1, 1 to -1, 0 to 1, 9 to 1, 10 to 1).map { (at, by) -> HomePage.step(at, by, 11) }); assertEquals(0, HomePage.step(0, 1, 0))
        assertEquals("91 games · Today, 10:40 PM", HomePage.played(91, 5) { "Today, 10:40 PM" }); assertEquals("1 game", HomePage.played(1, 0) { "x" })
        // A press on an emulator's card opens the emulator; one whose sync is off opens the same page, where the bottom card has "Turn on".
        assertEquals("emu|ppsspp", HomePage.route("ppsspp"))
        // Search: the games whose name has the words, under each emulator's name in the order of Home's cards, played first; an emulator with no result is not named.
        val cards = HomePage.cards(found, order)
        fun game(title: String, played: Boolean = false, there: Boolean = false) = EmulatorPage.Item(title, title, "gba", onServer = there, played = played)
        val games = mapOf("retroarch" to listOf(game("Zelda: A Fan Game", there = true), game("Zelda: A Link to the Past"), game("Zelda: The Minish Cap", played = true), game("Tetris", played = true)), "dolphin" to listOf(game("Zelda: The Wind Waker", there = true)), "ppsspp" to listOf(game("Lumines", played = true)))
        val hits = HomePage.found(" zelda ", cards) { games[it].orEmpty() }
        assertEquals(listOf("retroarch" to listOf("Zelda: The Minish Cap", "Zelda: A Link to the Past", "Zelda: A Fan Game"), "dolphin" to listOf("Zelda: The Wind Waker")), hits.map { it.id to it.games.map { game -> game.title } })
        assertTrue(HomePage.found("", cards) { games[it].orEmpty() }.isEmpty()); assertTrue(HomePage.found("mario", cards) { games[it].orEmpty() }.isEmpty())
        assertEquals("Results appear here, played games first", HomePage.SEARCH_HINT); assertEquals("No results", HomePage.NO_RESULTS)
    }

    @Test
    fun `waking the device or its network coming back starts no look unless a save changed`() {
        var asked = 0
        // Nothing owed and the server's saves as they were: no look, and the server was asked once.
        assertFalse(WakeLook.needed(unsettled = false, owed = false) { asked++; false }); assertEquals(1, asked)
        // The server's saves changed, a save here still waits to be read, or a look is owed: a look.
        assertTrue(WakeLook.needed(false, false) { true })
        assertTrue(WakeLook.needed(true, false) { error("not asked") })
        assertTrue(WakeLook.needed(false, true) { error("not asked") })
        // And that is what the screen coming on and the network coming back do: neither asks for a look by itself.
        val service = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText()
        assertTrue("sleep.on()\n            lookIfNews(\"screen on\")" in service.replace("\r\n", "\n"), "the screen coming on")
        assertTrue("else { lookIfNews(\"network back\"); scope.launch(Dispatchers.IO) { kotlinx.coroutines.delay(NETWORK_MILLIS); askUnlock(now = true) } }" in service, "the network coming back")
        // App storage that was out of reach is asked for as well, and a look follows only when that changed something.
        assertTrue("if (runCatching { ProtectedAccess.again(this, now) }.getOrDefault(false)) request(0)" in service, "app storage asked for again")
    }

    @Test
    fun `the three tabs stay ready side by side, and only the one shown answers Back`() {
        // On a tab: Home alone, or Activity or Settings on top of it. A page opened from one is not a tab.
        assertEquals(listOf(1, 2, 2, 1), listOf(listOf("home"), listOf("home", "history"), listOf("home", "settings"), listOf("settings")).map(Sections::under))
        // A page opened from a tab is on top of it, and the tab stays beneath.
        assertEquals(listOf(1, 1, 2, 0), listOf(listOf("home", "emu|retroarch"), listOf("home", "game|@retroarch|gba/a.gba"), listOf("home", "settings", "about"), listOf("server")).map(Sections::under))
        // The tabs are Home, Activity and Settings, and every tab the bar names is one of the pages kept.
        assertEquals(listOf("Home", "Activity", "Settings"), Section.entries.map { it.word })
        assertEquals(Sections.PAGES, Section.entries.map { it.page })
        val main = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        // What is come to is never drawn whole before its movement has begun: until then it stands at the start of it.
        val slide = Slide("home")
        assertEquals(1f, slide.at("home")); assertEquals(0f, slide.at("history"))
        assertEquals(0.25f, Slide.alpha(0f)); assertEquals(1f, Slide.alpha(1f)); assertEquals(40f, Slide.aside(0f, 40f)); assertEquals(0f, Slide.aside(1f, 40f))
        // Back is the shown page's alone, and the controller returns to where it stood there.
        assertTrue("val back = if (here && real != null) real else idle" in main, "Back")
        assertTrue("if (visit > 1) place.owed = stood.value" in main, "the controller's place")
        // The same games and the same saves are handed to the pages as the same list, so no page goes through thousands of them.
        val library = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Library.kt").readText()
        val engineCode = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Engine.kt").readText()
        assertTrue("state.value.games.takeIf { it == made } ?: made" in library && "was.statuses.takeIf { it == statuses } ?: statuses" in engineCode, "unchanged lists")
        // What a page does as it is opened it does at each coming to it; what it reads again by the clock, only while shown.
        val home = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/HomePage.kt").readText()
        assertTrue("LaunchedEffect(LocalVisit.current) { SyncService.ensureRunning(context); engine.library.refreshSoon() }" in home && "LaunchedEffect(shownNow) { while (shownNow) { delay(6_000); tick++ } }" in home)
    }

    @Test
    fun `there is one highlight, on exactly one thing, and it glides from the thing it left`() {
        val highlight = Highlight()
        val a = Any(); val b = Any()
        val first = androidx.compose.ui.geometry.Rect(0f, 0f, 100f, 100f); val second = androidx.compose.ui.geometry.Rect(200f, 0f, 300f, 100f)
        // The controller is on nothing that shows it: no highlight.
        assertNull(highlight.at)
        highlight.on(a, first, 14f, false)
        assertEquals(first, highlight.drawn()); assertFalse(highlight.going); assertEquals(1, highlight.moves)
        // It goes to the next thing: it is on that one alone, and starts from where it stood.
        highlight.on(b, second, 14f, false)
        assertEquals(second, highlight.at); assertEquals(first, highlight.drawn()); assertTrue(highlight.going); assertEquals(2, highlight.moves)
        // The thing it left cannot take it away, in whatever order the two hear of it.
        highlight.off(a); assertEquals(second, highlight.at)
        // Half way after about 70 ms, there soon after 200, and the same at every rate of the display.
        fun glide(rate: Int, millis: Int) { repeat(rate * millis / 1000) { highlight.advance(1f / rate) } }
        glide(100, 70); val half = highlight.drawn()!!; assertTrue(half.left in 90f..115f, "after 70 ms: $half")
        glide(100, 180); assertTrue(highlight.drawn()!!.left in 195f..200f, "after 250 ms: ${highlight.drawn()}")
        glide(100, 500); assertEquals(second, highlight.drawn()); assertFalse(highlight.going)
        highlight.on(a, first, 14f, false); glide(50, 100); val slow = highlight.drawn()!!.left
        highlight.arrive(); highlight.on(b, second, 14f, false); highlight.arrive(); highlight.on(a, first, 14f, false); glide(200, 100); assertEquals(slow, highlight.drawn()!!.left, 0.5f)
        highlight.arrive(); highlight.on(b, second, 14f, false); highlight.arrive()
        val moves = highlight.moves
        // A list scrolls under it: it follows the thing it is on, and that is no move to another thing.
        val scrolled = second.translate(0f, -40f)
        highlight.on(b, scrolled, 14f, false); assertEquals(scrolled, highlight.drawn()); assertEquals(moves, highlight.moves)
        // Left before the next thing has it: it starts from where it last stood, never from nowhere.
        highlight.off(b); assertNull(highlight.at); assertNull(highlight.drawn())
        highlight.on(a, first, 14f, false); assertEquals(scrolled, highlight.drawn())
        // It is drawn once, over every page.
        val main = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        assertTrue("LocalHighlight provides highlight" in main && "HighlightLayer(highlight)" in main)
    }

    @Test
    fun `in the carousel Last played is a wide card among the emulators, and no card ever lies on another`() {
        // A game among emulators has another shape, large and at the side, also without a cover.
        assertTrue(Turn.large(true) > Turn.High && Turn.small(true) > Turn.SideHigh, "Last played does not lie wide"); assertTrue(Turn.large(false) < Turn.High && Turn.small(false) < Turn.SideHigh)
        for (last in listOf(true, false)) for (step in 0..40) {
            val at = step / 10f
            fun half(stop: Int): Float { val near = (1f - kotlin.math.abs(stop - at)).coerceIn(0f, 1f); val wide = last && stop == 0; return Turn.between(Turn.small(wide).value, Turn.large(wide).value, near) / 2 }
            for (stop in 0..3) { val room = (Turn.x(stop + 1, at, last) - half(stop + 1)) - (Turn.x(stop, at, last) + half(stop)); assertTrue(room in 9f..13f, "between $stop and ${stop + 1} at $at, last $last: $room") }
            if (at == at.toInt().toFloat()) assertEquals(0f, Turn.x(at.toInt(), at, last))
        }
    }

    @Test
    fun `on another page the highlight does not glide, but is on its thing from the start, goes with it, and fades in`() {
        val highlight = Highlight(); val a = Any(); val b = Any(); val c = Any()
        fun box(left: Float) = androidx.compose.ui.geometry.Rect(left, 0f, left + 100f, 100f)
        highlight.on(a, box(0f), 14f, false, on = "home"); assertEquals(1f, highlight.shade()); assertFalse(highlight.going)
        // The page comes in from the side: the highlight is never anywhere but on its card.
        highlight.off(a); highlight.on(b, box(900f), 14f, false, on = "activity"); assertEquals(box(900f), highlight.drawn()); assertEquals(0f, highlight.shade()); assertTrue(highlight.going)
        val shades = (0..30).map { at -> highlight.on(b, box(900f - at * 20), 14f, false, on = "activity"); highlight.advance(0.01f); assertEquals(box(900f - at * 20), highlight.drawn()); highlight.shade() }
        assertEquals(shades.sorted(), shades); assertTrue(shades[8] == 0f && shades[14] in 0.2f..0.8f && shades[24] == 1f, shades.toString()); assertFalse(highlight.going)
        // Within that page it glides as ever.
        highlight.on(c, box(0f), 14f, false, on = "activity"); assertEquals(box(300f), highlight.drawn()); assertEquals(1f, highlight.shade()); assertTrue(highlight.going)
    }

    @Test
    fun `a button of the controller does the same thing on every page`() {
        // The six that have a control of their own; the D-pad, A and B are Android's.
        assertEquals(PadKey.LB, Pad.of(android.view.KeyEvent.KEYCODE_BUTTON_L1)); assertEquals(PadKey.RB, Pad.of(android.view.KeyEvent.KEYCODE_BUTTON_R1))
        assertEquals(PadKey.X, Pad.of(android.view.KeyEvent.KEYCODE_BUTTON_X)); assertEquals(PadKey.Y, Pad.of(android.view.KeyEvent.KEYCODE_BUTTON_Y))
        assertEquals(PadKey.SELECT, Pad.of(android.view.KeyEvent.KEYCODE_BUTTON_SELECT)); assertEquals(PadKey.START, Pad.of(android.view.KeyEvent.KEYCODE_BUTTON_START))
        for (own in listOf(android.view.KeyEvent.KEYCODE_BUTTON_A, android.view.KeyEvent.KEYCODE_BUTTON_B, android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_BACK)) assertNull(Pad.of(own))
        assertEquals(listOf("LB", "RB", "X", "Y", "SEL", "ST", "B"), PadKey.entries.map { it.letter })
        // A button with nothing to do on a page does nothing. It never does another button's work.
        Pad.clear()
        try {
            var searched = 0; var pressed = 0
            assertFalse(Pad.press(PadKey.Y))
            val search = { searched++; Unit }; val card = { pressed++; Unit }
            Pad.give(PadKey.Y, search); Pad.give(PadKey.X, card)
            assertTrue(Pad.press(PadKey.Y)); assertEquals(1 to 0, searched to pressed)
            assertTrue(Pad.press(PadKey.X)); assertEquals(1 to 1, searched to pressed)
            assertFalse(Pad.press(PadKey.SELECT)); assertFalse(Pad.press(PadKey.START))
            // A page on top says what the button does there; when it goes, the page under it has its own again.
            var inner = 0; val other = { inner++; Unit }
            Pad.give(PadKey.Y, other); Pad.press(PadKey.Y); assertEquals(1 to 1, searched to inner)
            Pad.take(PadKey.Y, other); Pad.press(PadKey.Y); assertEquals(2 to 1, searched to inner)
            Pad.take(PadKey.Y, search); assertFalse(Pad.press(PadKey.Y))
        } finally { Pad.clear() }
        // The activity takes these keys whatever the page, in setup as well, so that none of them is ever read as A or B.
        val main = java.io.File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText().replace("\r\n", "\n")
        assertTrue("val key = Pad.of(event.keyCode) ?: return false" in main && "Pad.framed" !in main && "Pad.press(key)\n        }\n        return true" in main)
        // X presses the bottom card's button from anywhere, and with two saves to pick from it moves the highlight onto them.
        assertTrue("OnPad(PadKey.X, enabled = card?.pressable == true) { pressCard.value() }" in main && "runCatching { saveTiles.requestFocus() }" in main)
    }

    @Test
    fun `a list scrolls until the row the highlight is on is clear of the floating pieces and the bottom card`() {
        // A list 600 long, of which the top 80 is under the floating pieces and the foot 120 under the bottom card.
        fun by(offset: Float, size: Float) = scrollToClear(offset, size, 600f, 80f, 120f)
        // Clear already: nothing moves.
        assertEquals(0f, by(80f, 100f)); assertEquals(0f, by(380f, 100f)); assertEquals(0f, by(200f, 100f))
        // Under the pieces at the top, wholly or partly: down until it begins under them.
        assertEquals(-50f, by(30f, 100f)); assertEquals(-180f, by(-100f, 100f))
        // Under the bottom card, wholly or partly: up until its foot is above the card.
        assertEquals(60f, by(440f, 100f)); assertEquals(200f, by(580f, 100f))
        // With no card up, the last row comes to the foot of the list.
        assertEquals(80f, scrollToClear(580f, 100f, 600f, 80f, 0f))
        // Taller than the clear room: brought to its start.
        assertEquals(20f, by(100f, 500f))
        for (offset in -300..900 step 17) for (size in listOf(40f, 150f, 399f)) {
            val moved = offset - by(offset.toFloat(), size)
            assertTrue(moved >= 80f - 0.01f && moved + size <= 480f + 0.01f, "$offset, $size")
        }
    }

    @Test
    fun `Disko's mood is how things stand, as the bottom card has it`() {
        fun card(kind: BottomCards.Kind, button: String? = null) = BottomCards.Card(kind, BottomCards.Picture.DEVICE, "PPSSPP", "", if (button != null) Sign.NEEDS else Sign.AWAY, "", button = button, emulator = "ppsspp")
        // His mood is how things stand, as the bottom card has it.
        assertEquals(Mood.HAPPY, BottomCards.mood(null, syncing = false, carrying = false)); assertEquals(Mood.ALERT, BottomCards.mood(card(BottomCards.Kind.LOCKED, "Unlock"), false, false))
        assertEquals(Mood.ASLEEP, BottomCards.mood(card(BottomCards.Kind.SERVER_AWAY), false, false)); assertEquals(Mood.CARRY, BottomCards.mood(card(BottomCards.Kind.MOVING), false, false))
        assertEquals(Mood.WORKING, BottomCards.mood(null, syncing = true, carrying = false)); assertEquals(Mood.DONE, BottomCards.mood(card(BottomCards.Kind.SYNCED), false, false))
    }

    @Test
    fun `the first sync says where it stands - the emulator in hand, and which one it is of how many`() {
        // While it works the strip names the emulator in hand, with the count and the bar. Never a bare word that only says it is busy.
        assertEquals(Strip("PPSSPP", count = "4 of 10", bar = true), SavesStep.strip(SavesStep.Phase.SYNCING, 10, "PPSSPP", 4, 10, 0, 0, 0))
        assertEquals(Strip("10 emulators found", bar = true), SavesStep.strip(SavesStep.Phase.SYNCING, 10, null, null, null, 0, 0, 0))
        // A look at everything says where it stands, and says nothing once it is over.
        three(); engine.syncAsked(); Thread.sleep(300); until("the look") { !engine.busy }
        assertNull(engine.progress.value, "the look is over and is still said to be going")
        val seen = java.util.concurrent.CopyOnWriteArrayList<Engine.Progress>()
        server.trouble = { engine.progress.value?.let { if (seen.lastOrNull() != it) seen += it }; null }
        engine.sync(); Thread.sleep(300); until("the look") { !engine.busy }; server.trouble = { null }
        assertEquals("RetroArch", seen.first().name, "the emulator in hand was not named: $seen"); assertEquals(3, seen.first().of)
        assertTrue(seen.all { it.step in 1..it.of }, seen.toString()); assertEquals(seen.map { it.step }.sorted(), seen.map { it.step }, "it went backwards")
    }

    // ---- PR-FIND-4 ----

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

    // ---- PR-FIND-2 ----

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
        assertEquals(1, engine.snapshot.value.statuses.size)
        engine.give(Engine.RETROARCH, Files.createTempDirectory("empty").toFile().path, "RetroArch")
        engine.sync()
        // Nothing said of the old folder's saves stands: the save that was only there is not listed, and the one the server has came down.
        assertEquals(listOf("Game" to GameState.RECEIVED), engine.snapshot.value.statuses.map { it.title to it.state })
    }

    // ---- PR-FIND-2 ----

    private val settings = File(Files.createTempDirectory("ra").toFile(), "retroarch.cfg")
    private fun retroArchSays(saves: File?, states: File? = null) {
        settings.writeText(listOfNotNull("video_driver = \"gl\"", saves?.let { "savefile_directory = \"${it.path}\"" }, states?.let { "savestate_directory = \"${it.path}\"" }).joinToString("\n"))
        RetroArchRecord.settingsForTest = settings
    }
    private fun folder(name: String) = Files.createTempDirectory(name).toFile()

    /** What Activity says of the folders the app followed RetroArch to: the row's line for each. */
    private fun followedTo(): List<String> = engine.activity.records().mapNotNull(ActivityRows::of).filter { it.kind == ActivityRows.Kind.FOLDER_FOLLOWED && it.name == "RetroArch" }.map { it.line }
    private fun saidOf(what: String, folder: File) = "$what folder is now ${shortPlace(folder.canonicalPath)}, as its settings say"

    @Test
    fun `RetroArch's folder is followed by itself, and said afterward with the reason`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(saves)
        engine.sync()
        assertEquals(1, server.uploads)
        assertEquals(emptyList(), followedTo(), "nothing moved, nothing to say")
        val empty = folder("empty")
        retroArchSays(empty)
        engine.sync()
        assertTrue(engine.store.firstSyncDone, "nobody is asked to start again")
        assertEquals(empty.canonicalPath, File(engine.given(Engine.RETROARCH)!!).canonicalPath)
        assertTrue(File(empty, "mGBA/Game.srm").isFile, "the empty folder is filled")
        assertTrue(File(saves, "mGBA/Game.srm").isFile, "the old folder is left as it is")
        assertNull(engine.snapshot.value.problem)
        // It is told on Activity, as a row of RetroArch's: the new folder with its reason.
        assertEquals(listOf(saidOf("Saves", empty)), followedTo())
        engine.sync()
        assertEquals(1, followedTo().size, "said once")
    }

    @Test
    fun `a wrong folder given here is put right, and Activity says so`() {
        val real = folder("real"); save(real, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        retroArchSays(real)
        engine.sync()
        assertEquals(1, server.uploads, "the save RetroArch really uses is sent")
        assertEquals(real.canonicalPath, File(engine.given(Engine.RETROARCH)!!).canonicalPath)
        assertEquals(listOf(saidOf("Saves", real)), followedTo())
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
        assertNull(mark(GameState.OTHER_COPY)); assertEquals(Engine.Mark.GOING, mark(GameState.WRITING))
        assertEquals(Engine.Mark.SYNCED, mark(null)); assertEquals(Engine.Mark.SYNCED, mark(GameState.EMPTY))
    }

    @Test
    fun `RetroArch's saves kept beside the games are synced there, in every games folder`() {
        val card = folder("card"); val other = folder("other")
        fun put(root: File, path: String) = File(root, path).apply { parentFile.mkdirs(); writeBytes(contents(nameWithoutExtension)) }
        put(card, "gba/Here.gba"); put(card, "snes/Coming.sfc"); put(other, "gba/Second.gba")
        for ((id, game) in listOf(21L to ("gba" to "Here"), 22L to ("snes" to "Coming"), 23L to ("gba" to "Second"))) server.games += FakeServer.Game(id, game.first, game.second)
        save(card, "gba/Here.srm", 3); save(other, "gba/Second.srm", 4)
        // Another emulator's save beside the same game, and a front end's folder: neither is RetroArch's.
        save(card, "gba/Here.sav", 9); save(card, "saves/gba/Here.srm", 9)
        server.hold(22, "retroarch-saves-none", "x", ByteArray(1))
        addGames(card.path); addGames(other.path); engine.library.refreshNow()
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
        val sent = server.uploads; val away = File(other.parentFile, other.name + "-out"); until("the folder can be renamed") { other.renameTo(away) }
        engine.sync(); assertEquals(sent, server.uploads); assertTrue(File(card, "gba/Here.srm").isFile)
        until("the folder is back") { away.renameTo(other) }; engine.sync()
        assertEquals(sent, server.uploads); assertEquals(7, File(other, "gba/Second.srm").readBytes().first().toInt())
    }

    @Test
    fun `another main games folder picked while a look runs waits for it, and two games of one file name in two folders keep a save each`() {
        val card = folder("card"); val other = folder("other"); val changed = java.util.concurrent.CountDownLatch(1)
        for ((id, root, name) in listOf(Triple(21L, card, "Twin One"), Triple(23L, other, "Twin Two"))) {
            val data = ByteArray(900 + id.toInt()) { id.toByte() }; server.games += FakeServer.Game(id, "gba", name); server.gameData[name] = data
            File(root, "gba/Twin.gba").apply { parentFile.mkdirs(); writeBytes(data) }
        }
        val mine = save(card, "gba/Twin.srm", 3); val theirs = save(other, "gba/Twin.srm", 4)
        addGames(card.path); engine.library.addFolder(other.path); engine.library.refreshNow(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        settings.writeText("savefile_directory = \"${saves.path}\"\nsavefiles_in_content_dir = \"true\"\nsort_savefiles_enable = \"false\""); RetroArchRecord.settingsForTest = settings
        // The look has its names, and is held as the first save goes up.
        val reached = java.util.concurrent.CountDownLatch(1); val go = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if (it.startsWith("POST /api/saves")) { reached.countDown(); go.await(20, java.util.concurrent.TimeUnit.SECONDS) }; null }
        val look = kotlin.concurrent.thread { engine.sync() }; assertTrue(reached.await(20, java.util.concurrent.TimeUnit.SECONDS))
        val change = kotlin.concurrent.thread { engine.changeFolders { engine.library.changeMain(other.path) }; changed.countDown() }
        assertFalse(changed.await(1, java.util.concurrent.TimeUnit.SECONDS), "the folders changed under a look"); assertEquals(card, engine.library.romsRoot)
        go.countDown(); look.join(); change.join(); assertEquals(other, engine.library.romsRoot); server.trouble = { null }; repeat(3) { engine.sync() }
        fun there(id: Long) = server.saves.filter { it.romId == id }
        // Neither game has the other's save: not on the server, and not here.
        assertTrue(there(21).all { it.data.contentEquals(mine.readBytes()) }, "the first game's save is another's"); assertTrue(there(23).all { it.data.contentEquals(theirs.readBytes()) }, "the second game's save is another's")
        assertEquals(listOf(4, 5), listOf(mine, theirs).map { it.readBytes()[1].toInt() })
    }

    @Test
    fun `with another main games folder picked every save beside its game is synced on, each as its own game's`() {
        val (card, other) = twoGamesFolders(); val mine = save(card, "gba/Here.srm", 3); val theirs = save(other, "gba/Second.srm", 4)
        settings.writeText("savefile_directory = \"${saves.path}\"\nsavefiles_in_content_dir = \"true\"\nsort_savefiles_enable = \"false\""); RetroArchRecord.settingsForTest = settings
        fun there(id: Long, file: File) = server.saves.filter { it.romId == id }.maxByOrNull { it.id }?.data?.contentEquals(file.readBytes()) == true
        until("both are on the server") { engine.sync(); there(21, mine) && there(23, theirs) }; val were = listOf(mine, theirs).map { it.readBytes().toList() }
        engine.changeFolders { engine.library.changeMain(other.path); engine.library.addFolder(card.path) }; repeat(2) { engine.sync() }
        assertTrue(there(21, mine) && there(23, theirs)); assertEquals(were, listOf(mine, theirs).map { it.readBytes().toList() })
        play(mine); play(theirs); val now = listOf(mine, theirs).map { it.readBytes().toList() }
        until("what was played after it is there too") { engine.sync(); there(21, mine) && there(23, theirs) }; assertEquals(now, listOf(mine, theirs).map { it.readBytes().toList() })
    }

    /** Two games folders with a game in each, both on the server, and RetroArch saving in a folder of its own. */
    private fun twoGamesFolders(): Pair<File, File> {
        val card = folder("card"); val other = folder("other")
        for ((id, root, name) in listOf(Triple(21L, card, "Here"), Triple(23L, other, "Second"))) { server.games += FakeServer.Game(id, "gba", name); File(root, "gba/$name.gba").apply { parentFile.mkdirs(); writeBytes(contents(name)) } }
        addGames(card.path); addGames(other.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch")) }
        return card to other
    }
    private fun statesSaid(beside: Boolean, states: File, byCore: Boolean = false) {
        settings.writeText("savefile_directory = \"${saves.path}\"\nsavestate_directory = \"${states.path}\"\nsavestates_in_content_dir = \"$beside\"\nsort_savestates_enable = \"$byCore\""); RetroArchRecord.settingsForTest = settings
    }
    /** Null while it is not there, also for the moment in which another takes its place. */
    private fun filled(file: File) = runCatching { file.takeIf { it.isFile }?.readBytes()?.get(1)?.toInt() }.getOrNull()

    @Test
    fun `RetroArch's save states kept beside the games are synced there, in every games folder, and nothing is asked`() {
        val (card, other) = twoGamesFolders(); statesSaid(true, folder("states"))
        val here = save(card, "gba/Here.state", 3); save(other, "gba/Second.state1", 4); save(card, "gba/Here.ml1", 9)
        // Both games were played with one core, as RetroArch's own list says: only a state of that core takes the place of one here.
        RetroArchRecord.listForTest = File(folder("ra-list"), "content_history.lpl").apply { writeText(listOf(File(other, "gba/Second.gba"), File(card, "gba/Here.gba")).joinToString(",", "{\"items\":[", "]}") { "{\"path\":\"${it.invariantSeparatorsPath}\",\"core_name\":\"Nintendo - Game Boy Advance (mGBA)\"}" }) }
        engine.sync(); until("both states go up") { server.states.size == 2 }; until("the look is over") { !engine.busy }; Thread.sleep(500)
        assertTrue(server.states.values.none { "\"core\":\"gba\"" in it }, "the console's folder went as a core's")
        assertFalse(engine.statesLost(Engine.RETROARCH)); assertEquals(emptyList(), engine.cardFacts(RuntimeEnvironment.getApplication()).choose.map { it.id })
        // A newer one from another device comes beside its game, and one of a slot that is empty here does too.
        server.holdState(23, "Second.state1", ByteArray(900) { 6 }, core = "/mGBA"); server.holdState(21, "Here.state.auto", ByteArray(900) { 7 }, core = "mGBA")
        engine.syncStatesSoon(); until("they come down") { filled(File(other, "gba/Second.state1")) == 6 && filled(File(card, "gba/Here.state.auto")) == 7 }
        // A state written there is known for one at once, and both games' folders are watched.
        assertTrue(engine.statesWatched().map { it.path }.containsAll(listOf(File(card, "gba").path, File(other, "gba").path)))
        assertTrue(engine.found(Engine.RETROARCH, here)); assertTrue(engine.found(Engine.RETROARCH, File(other, "gba/Second.state1"))); assertFalse(engine.found(Engine.RETROARCH, File(card, "gba/Here.gba")))
        // A card that is out is not a device without states.
        until("quiet") { !engine.busy }; Thread.sleep(300)
        val asked = server.asked.count { it.startsWith("POST /api/states") }; val away = File(other.path + "-out"); assertTrue(other.renameTo(away))
        repeat(2) { engine.sync(); engine.syncStatesSoon(); Thread.sleep(300) }
        assertFalse(other.exists()); assertTrue(away.renameTo(other))
        engine.syncStatesSoon(); Thread.sleep(500)
        assertEquals(asked, server.asked.count { it.startsWith("POST /api/states") }); assertEquals(6, filled(File(other, "gba/Second.state1"))); assertEquals(7, filled(File(card, "gba/Here.state.auto")))
    }

    @Test
    fun `RetroArch switched to keep states beside the games and back is followed, and no state is taken for deleted or lost`() {
        val (card, other) = twoGamesFolders(); val states = folder("states"); statesSaid(false, states, byCore = true)
        server.began = System.currentTimeMillis() / 1000 // Its clock agrees with this device's: which state is the newer one is told by it.
        val first = save(states, "mGBA/Here.state", 3); save(states, "mGBA/Second.state", 4)
        engine.sync(); until("both go up") { server.states.size == 2 }
        statesSaid(true, states, byCore = true); engine.sync()
        until("both come beside their games") { File(card, "gba/mGBA/Here.state").isFile && File(other, "gba/mGBA/Second.state").isFile }
        assertTrue(first.isFile)
        File(card, "gba/mGBA/Here.state").apply { writeBytes(ByteArray(900) { 8 }); setLastModified(System.currentTimeMillis() + 60_000) }
        until("the new one goes up") { engine.syncStatesSoon(); Thread.sleep(100); server.asked.count { it.startsWith("POST /api/states") } == 3 }
        statesSaid(false, states, byCore = true); engine.sync()
        until("the newer one is in the folder again") { filled(first) == 8 }
        assertEquals(states.canonicalPath, engine.statesRoot()?.canonicalPath); assertEquals(8, filled(File(card, "gba/mGBA/Here.state")), "what is beside the game was touched")
        assertEquals(3, server.asked.count { it.startsWith("POST /api/states") }, "an older state went up")
    }

    @Test
    fun `kept with the games and sorted by core, a save is in the core's folder there, and another emulator's folder there stays its own`() {
        val card = folder("card")
        for ((id, game) in listOf(21L to ("gba" to "Here"), 22L to ("gba" to "Coming"), 24L to ("psp" to "Disc"))) { server.games += FakeServer.Game(id, game.first, game.second); File(card, "${game.first}/${game.second}.${if (id == 24L) "iso" else "gba"}").apply { parentFile.mkdirs(); writeBytes(contents(game.second)) } }
        save(card, "gba/mGBA/Here.srm", 3)
        // PPSSPP itself keeps its saves right beside the games.
        save(card, "psp/PSP/SAVEDATA/ULUS10000DATA/A.BIN", 4); File(card, "psp/PSP/SYSTEM").mkdirs()
        addGames(card.path); engine.library.refreshNow()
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
        assertEquals(listOf(saidOf("Save states", empty)), followedTo())
    }

    @Test
    fun `an emulator counts as open only while it is on the screen, and a save just made there is on its way until it was looked at`() {
        val one = InstalledEmulator(Emulators.known.first { it.id == "ppsspp" }, "org.ppsspp.ppsspp", "PPSSPP", null); Foreground.frontForTest = { "org.ppsspp.ppsspp" }; engine.atOpen(one); assertTrue(engine.emulatorOpen)
        Foreground.frontForTest = { "home" }; assertFalse(engine.emulatorOpen, "once one was opened it counts as open for good"); until("the look is over") { !engine.busy }
        engine.closedAt = 0; assertFalse(engine.saveMoves); engine.closedAt = System.currentTimeMillis(); assertTrue(engine.saveMoves, "it was closed this moment, and its save is not looked at yet")
        engine.closedAt = System.currentTimeMillis() - 60_000; assertFalse(engine.saveMoves)
    }

    // ---- PR-FIND-8 ----

    /** What each emulator's page says of its games: by game, its mark. */
    private fun marks(id: String): Map<String, Sign?> = engine.library.flow.value.games.let { games -> engine.emulatorModel(engine.library.entries(games, engine.snapshot.value.statuses), id, off = false).items.associate { it.key to it.sign } }

    /** A game for each line of the table and some of no line, with the emulators that play them. */
    private fun everyLimit(): List<String> {
        val here = listOf("dc/Shore.chd", "dc/Tide.chd", "segacd/Disc.chd", "segacd/Other disc.chd", "arcade/Cabinet.zip", "wii/Kart.wbfs", "3ds/Own.3ds", "saturn/Ring.chd", "snes/Plain.sfc", "gba/Game.gba")
        here.forEach { rom(it) }; File(roms, "3ds/Own.3ds").writeBytes(ByteArray(0x200).also { "NCSD".toByteArray().copyInto(it, 0x100); it[0x108] = 1 })
        for ((at, one) in listOf("ngc" to "Packed.gcz", "ngc" to "Whole.rvz", "3ds" to "Store.cia").withIndex()) server.games += FakeServer.Game(300L + at, one.first, one.second.substringBefore('.'), one.second)
        for ((at, one) in here.withIndex()) if (one != "gba/Game.gba") server.games += FakeServer.Game(320L + at, one.substringBefore('/'), one.substringAfter('/').substringBeforeLast('.'), one.substringAfter('/'))
        retroArchPlayed(File(roms, "segacd/Disc.chd") to "Genesis Plus GX", File(roms, "segacd/Other disc.chd") to "PicoDrive")
        val ids = listOf(Engine.RETROARCH, "dolphin", "pokedaisy", "azahar"); Engine.installedForTest = { ids.map { app(it, it) } }
        save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); addGames(roms.path); engine.library.refreshNow()
        for (id in ids.drop(1)) engine.give(id, folder("saves-$id").path, id)
        // RetroArch is seen to save there, as after a while of use.
        until("the first look") { lookNow(); server.uploads > 0 }; play(File(saves, "mGBA/Game.srm")); server.uploads.let { was -> until("the save made in play") { lookNow(); server.uploads > was } }
        until("the game that is synced is so") { lookNow(); marks(Engine.RETROARCH)["gba/Game.gba"] == Sign.SYNCED && engine.tiles().single { it.id == Engine.RETROARCH }.mark == Engine.Mark.SYNCED }; return ids
    }

    @Test
    fun `a game whose saves cannot be synced is not supported, by its emulator, its console, the core it was played with and its kind of file, and any other has no save yet`() {
        everyLimit(); val ra = marks(Engine.RETROARCH)
        for (game in listOf("dc/Shore.chd", "segacd/Disc.chd", "arcade/Cabinet.zip")) assertEquals(Sign.UNSUPPORTED, ra[game], game)
        // Played with a core that keeps a save for each game, or a console whose core is not known to share: that no save was made is all that is known.
        for (game in listOf("segacd/Other disc.chd", "saturn/Ring.chd", "snes/Plain.sfc")) assertEquals(Sign.WAITING, ra[game], game)
        assertEquals(Sign.SYNCED, ra["gba/Game.gba"])
        marks("dolphin").let { assertEquals(Sign.UNSUPPORTED, it["wii/Kart.wbfs"]); assertEquals(Sign.UNSUPPORTED, it["ngc/Packed.gcz"], it.toString()); assertNull(it["ngc/Whole.rvz"], "one that can be downloaded and synced has the mark of a game that cannot") }
        assertEquals(Sign.WAITING to Sign.UNSUPPORTED, marks("azahar").let { it["3ds/Own.3ds"] to it["3ds/Store.cia"] })
        // It changes nothing of its emulator, and is no game to settle.
        assertEquals(Engine.Mark.SYNCED, engine.tiles().single { it.id == Engine.RETROARCH }.mark); assertTrue(engine.savesOf(Engine.RETROARCH).none { it.needsUser })
    }

    @Test
    fun `a save of its own or a save state comes before any list, and one the server lacks says that first`() {
        everyLimit(); save(saves, "Flycast/Shore.srm", 9); until("its save is sent") { lookNow(); marks(Engine.RETROARCH)["dc/Shore.chd"] == Sign.SYNCED }
        val states = folder("states"); engine.giveStatesOf(Engine.RETROARCH, states.path); old(File(states, "FinalBurn Neo/Cabinet.state1"), 5, 3_000); lookNow()
        until("its state is known") { lookNow(); marks(Engine.RETROARCH)["arcade/Cabinet.zip"] != Sign.UNSUPPORTED }
        rom("dc/Only here.chd"); engine.library.refreshNow()
        engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items.single { it.key.startsWith("dc/Only here") }.let { if (it.missing) assertNull(it.sign) }
    }

    @Test
    fun `with any one line of the table taken out that console alone changes, and every other game, mark and save is as before`() {
        val ids = everyLimit(); val all = SaveSources.limits
        fun now() = ids.flatMap { id -> marks(id).map { (game, sign) -> (id to game) to sign } }.toMap()
        val before = now(); val sent = server.uploads; val tiles = engine.tiles().map { it.id to it.mark }
        try {
            for (line in all) {
                SaveSources.limitsForTest = all - line; val after = now()
                val changed = before.keys.filter { before[it] != after[it] }
                assertTrue(changed.all { (id, game) -> id == line.emulator && game.substringBefore('/') in line.systems && before[id to game] == Sign.UNSUPPORTED && after[id to game] != Sign.UNSUPPORTED }, "${line.emulator} ${line.systems}: $changed")
                engine.sync(); assertEquals(sent, server.uploads); assertEquals(tiles, engine.tiles().map { it.id to it.mark })
            }
        } finally { SaveSources.limitsForTest = null }
        // Every line has a game in this test that shows it, but for the core of RetroArch's own that no page lists twice.
        assertEquals(before, now())
    }

    @Test
    fun `a device that ran while a console was not supported finds and sends its saves once it is, keeps nothing of the time before, and overwrites nothing`() {
        everyLimit(); fun one(title: String) = engine.library.flow.value.games.singleOrNull { it.title == title } ?: error("$title is not among " + engine.library.flow.value.games.map { it.key })
        val dc = one("Shore"); val arcade = one("Cabinet"); val kart = one("Kart")
        engine.atOpen(app(Engine.RETROARCH, "RetroArch")); engine.play.saved(dc.key, System.currentTimeMillis()); assertTrue(engine.light(app(Engine.RETROARCH, "RetroArch"))!!.unsupported); engine.noteRunning(); repeat(2) { engine.sync() }
        // What follows a look writes its own files: they are read once it is over.
        until("the look is over") { !engine.busy && !engine.library.flow.value.loading }
        val kept = app.filesDir.walkTopDown().filter { it.isFile && it.length() < 200_000 }.map { it.readText() }.joinToString() + app.getSharedPreferences("pixelrelay", 0).all.toString()
        assertFalse("not supported" in kept.lowercase() || "unsupported" in kept.lowercase(), "it was written down that a game is not supported")
        // The version that supports it: saves were made here meanwhile, one is on the server alone, and of one there are two.
        Foreground.frontForTest = { "home" }; val before = server.uploads
        save(saves, "Flycast/Shore.srm", 21); server.hold(one("Tide").rom!!.id, "pixelrelay@Flycast", "Tide.srm", ByteArray(400) { 33 }); save(saves, "FinalBurn Neo/Cabinet.srm", 5); server.hold(arcade.rom!!.id, "pixelrelay@FinalBurn Neo", "Cabinet.srm", ByteArray(400) { 44 })
        try {
            SaveSources.limitsForTest = SaveSources.limits.filter { "dc" !in it.systems && "arcade" !in it.systems }; engine = Engine.forTest(app); engine.library.refreshNow()
            until("what was saved meanwhile is sent") { engine.sync(); server.saves.any { it.romId == dc.rom!!.id && it.data.contentEquals(File(saves, "Flycast/Shore.srm").readBytes()) } }
            assertTrue(server.uploads > before); assertTrue(server.saves.none { it.data.isEmpty() }); until("it is synced like any other") { engine.sync(); marks(Engine.RETROARCH)["dc/Shore.chd"] == Sign.SYNCED }
            assertEquals(GameState.CONFLICT, engine.savesOf(Engine.RETROARCH).firstOrNull { it.title == "Cabinet" }?.state, "one of two different saves was taken unasked: " + engine.savesOf(Engine.RETROARCH) + server.saves.filter { it.romId == arcade.rom!!.id }.map { it.slot + " " + it.data.first() })
            assertEquals(5, File(saves, "FinalBurn Neo/Cabinet.srm").readBytes()[1].toInt() - File(saves, "FinalBurn Neo/Cabinet.srm").readBytes()[0], "the save here was written over"); assertTrue(server.saves.any { it.romId == arcade.rom!!.id && it.data.all { one -> one == 44.toByte() } }, "the save there is gone")
            assertEquals(Sign.NEEDS, marks(Engine.RETROARCH)["arcade/Cabinet.zip"]); assertTrue(engine.savesOf(Engine.RETROARCH).any { it.title == "Tide" }, "the save on the server alone is not known: " + engine.savesOf(Engine.RETROARCH)); assertTrue(marks(Engine.RETROARCH)["dc/Tide.chd"] != Sign.UNSUPPORTED)
        } finally { SaveSources.limitsForTest = null }
        assertEquals("wii", kart.system)
    }

    @Test
    fun `no other file of the app names a console, a core or a kind of file as not supported`() {
        val named = SaveSources.limits.flatMap { line -> (if (line.cores.isEmpty() && line.kinds.isEmpty()) line.systems else emptySet()) + line.kinds + line.cores }.toSet() + "segacd"; assertTrue(named.size > 10)
        val app = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app").listFiles()!!.filter { it.extension == "kt" && it.name != "Sources.kt" }
        // PokeDaisy's line is about 3DS games, which other emulators sync: that name alone says nothing.
        val found = app.flatMap { file -> file.readLines().filter { line -> (named - "3ds").any { "\"$it\"" in line } }.map { file.name + ": " + it.trim() } }
        assertEquals(emptyList(), found)
    }

    @Test
    fun `an emulator used for games that are not supported alone is not said to save somewhere else`() {
        val now = System.currentTimeMillis(); val dolphin = app("dolphin", "Dolphin")
        fun ago(hours: Int) = now - hours * 3_600_000L
        Engine.installedForTest = { listOf(dolphin) }
        rom("wii/Kart.wbfs"); server.games += FakeServer.Game(61, "wii", "Kart", "Kart.wbfs"); addGames(roms.path); engine.library.refreshNow()
        val folder = folder("dolphin-saves"); old(File(folder, "GC/USA/Card A/01-GZLE-cube.gci"), 3).setLastModified(ago(200)); engine.give("dolphin", folder.path, "Dolphin"); engine.store.setText("use:given:dolphin", ago(300).toString())
        val apps = Emulators.known.first { it.id == "dolphin" }.packages.first()
        opened(apps, ago(100), ago(76), ago(52), ago(28), ago(4)); engine.sync(); assertTrue(engine.useOf("dolphin").flagged, "the check itself does nothing")
        // The same five openings, in the last of which a Wii game was played.
        engine.runOfForTest = { "a run" }; try { engine.atOpen(dolphin, now - 10_000); engine.play.saved(engine.library.flow.value.games.single { it.title == "Kart" }.key, now); engine.noteRunning() } finally { engine.runOfForTest = null }
        engine.sync(); assertFalse(engine.useOf("dolphin").flagged); assertFalse(engine.useOf("dolphin").noNewSave)
    }

    // ---- PR-FIND-7 ----

    private fun opened(app: String, vararg at: Long, front: String = "home") { Foreground.openingsForTest = { io.github.anakin06labs.pixelrelay.core.Openings(mapOf(app to at.toList()), front) } }

    @Test
    fun `an opening without a new save is counted and nothing is shown for it, and a save or a folder chosen ends the count`() {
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
        // Before the fifth opening nothing is shown (PR-FIND-7.3): the emulator needs nothing of the player, on any page.
        assertNull(engine.needOf("ppsspp")); assertTrue(engine.cardFacts(RuntimeEnvironment.getApplication()).choose.none { it.id == "ppsspp" })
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
    fun `it is flagged at the fifth opening in a row, stays so at every opening after, and a save ends it`() {
        val now = System.currentTimeMillis(); fun ago(hours: Int) = now - hours * 3_600_000L
        val file = File(saves, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 7 }); setLastModified(ago(200)) }
        engine.give("ppsspp", saves.path, "PPSSPP")
        engine.store.setText("use:given:ppsspp", ago(300).toString())
        opened("org.ppsspp.ppsspp", ago(100), ago(99), ago(98), ago(76), ago(52), ago(28))
        engine.sync()
        assertFalse(engine.useOf("ppsspp").flagged, "four days, however many openings")
        opened("org.ppsspp.ppsspp", ago(100), ago(99), ago(98), ago(76), ago(52), ago(28), ago(4))
        engine.sync()
        assertTrue(engine.useOf("ppsspp").flagged)
        assertEquals(EmulatorSettings.Need.NO_NEW_SAVES, engine.needOf("ppsspp")?.need)
        opened("org.ppsspp.ppsspp", ago(28), ago(4), ago(1))
        engine.sync()
        assertTrue(engine.useOf("ppsspp").flagged, "it is not said once and then dropped")
        assertEquals(EmulatorSettings.Need.NO_NEW_SAVES, engine.needOf("ppsspp")?.need)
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

    // ---- PR-FIND-6 ----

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

    // ---- PR-FIND-1, PR-FIND-3 ----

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

    // ---- PR-SYNC-2 ----

    @Test
    fun `a code being approved is still there after Android has closed the app, until it runs out or ends`() {
        val code = io.github.anakin06labs.pixelrelay.core.PairingStart("d", "ABCD-1234", "http://pc/approve", 600, 5); val now = 1_800_000_000_000L
        PendingCode.keep(engine.store, code, "http://pc", now)
        val (url, back) = PendingCode.kept(engine.store, now + 60_000)!!
        assertEquals("http://pc", url); assertEquals(listOf("d", "ABCD-1234", "http://pc/approve"), listOf(back.deviceCode, back.userCode, back.approvalUrl)); assertEquals(540, back.expiresInSeconds)
        assertNull(PendingCode.kept(engine.store, now + 600_000), "a code that ran out")
        PendingCode.keep(engine.store, null, "http://pc", now); assertNull(PendingCode.kept(engine.store, now))
    }

    @Test
    fun `a save another device sends right after this one's own is noticed`() {
        val file = save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync(); engine.serverMoved(); engine.serverMoved()
        file.writeBytes(ByteArray(400) { if (it == 3) 9 else 3 }); file.setLastModified(System.currentTimeMillis() - 120_000)
        val sent = server.uploads; val asked = server.asked.size; engine.sync(); assertEquals(sent + 1, server.uploads)
        Thread.sleep(1_500)
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 11 })
        assertTrue(engine.serverMoved(), "it was taken for this device's own: " + server.asked.drop(asked))
    }

    @Test
    fun `a network that is back before the server can be reached is asked through again, and the save that waited goes`() {
        val file = save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync(); engine.serverMoved()
        server.down = true; file.writeBytes(ByteArray(400) { if (it == 3) 9 else 3 }); file.setLastModified(System.currentTimeMillis() - 120_000); engine.sync()
        val sent = server.uploads; val waited = mutableListOf<Long>()
        // Not there for the first two questions.
        assertTrue(kotlinx.coroutines.runBlocking { WakeLook.untilAnswered(engine::serverMoved, { engine.away }) { waited += it; if (waited.size == 2) server.down = false } }, "nothing is looked at")
        assertEquals(2, waited.size); assertTrue(waited.sum() < 3_000); engine.sync(); assertEquals(sent + 1, server.uploads)
        // Found away a moment ago it is left alone for a while. A network that is back ends that: it is asked at once.
        val reach = io.github.anakin06labs.pixelrelay.core.Reach; runCatching { reach.noting("192.0.2.1:80") { throw java.io.IOException("no route") } }
        assertTrue(runCatching { reach.check("192.0.2.1:80") }.isFailure); var tried = false
        WakeLook.afresh { tried = runCatching { reach.check("192.0.2.1:80") }.isSuccess; false }; assertTrue(tried, "the server is not even asked")
        assertTrue("WakeLook.afresh(engine::serverMoved)" in File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/SyncService.kt").readText())
        // A server that is there and has nothing new is asked once.
        waited.clear(); engine.serverMoved(); assertFalse(kotlinx.coroutines.runBlocking { WakeLook.untilAnswered(engine::serverMoved, { engine.away }) { waited += it } }); assertTrue(waited.isEmpty())
    }

    @Test
    fun `a save that waits for the server is the one in use on its game's page, and not one to restore`() {
        val file = save(saves, "mGBA/Game.srm", 3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync(); assertEquals(1, server.uploads)
        server.down = true; file.writeBytes(ByteArray(400) { if (it == 3) 9 else 3 }); file.setLastModified(System.currentTimeMillis() - 120_000); engine.sync()
        val status = engine.savesOf(Engine.RETROARCH).single { it.title == "Game" }; assertEquals(GameState.WAITING_FOR_SERVER, status.state)
        val rows = historyFor(engine, Engine.RETROARCH, listOf(status), emptyList(), null).rows
        assertEquals(2, rows.size); assertEquals(io.github.anakin06labs.pixelrelay.core.BackupLedger.sha256(file.readBytes()), rows.single { it.current }.localHash)
    }

    @Test
    fun `whose saves another device changed is told, so that no other emulator is gone through, and what is more than that is a look at everything`() {
        three(); until("the server's list is known") { engine.serverMoved(); !engine.serverMoved() }
        fun moved(what: () -> Unit): Set<String>? { what(); assertTrue(engine.serverMoved()); return engine.movedIn.also { assertFalse(engine.serverMoved()); assertNull(engine.movedIn) } }
        val daisy = engine.slotOf(SaveSources.under("pokedaisy").first())
        assertEquals(setOf(Engine.RETROARCH), moved { server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { 7 }) }); assertEquals(setOf("pokedaisy"), moved { server.hold(6, daisy, "Other.sav", ByteArray(400) { 8 }) })
        assertEquals(setOf(Engine.RETROARCH, "pokedaisy"), moved { server.hold(5, "pixelrelay@Snes9x", "Game.srm", ByteArray(400) { 9 }); server.hold(6, daisy, "Other.sav", ByteArray(400) { 10 }) })
        // One that went away there; a game this device has not heard of; a line nothing here keeps; a save state.
        assertEquals(setOf(Engine.RETROARCH), moved { server.saves.remove(server.saves.last { it.romId == 5L }) })
        assertNull(moved { server.hold(999, "pixelrelay@mGBA", "New.srm", ByteArray(400) { 7 }) }); assertNull(moved { server.hold(5, "another app", "x.srm", ByteArray(400) { 7 }) })
    }

    @Test
    fun `what this device sends itself is no news from the server, also when it is asked in the middle of the look that sends it`() {
        val files = three(); until("the server's list is known") { engine.serverMoved(); !engine.serverMoved() }; val asked = mutableListOf<Boolean>(); var sent = 0
        files.forEach(::play); server.trouble = { if (it.startsWith("POST /api/saves?") && ++sent == 2) asked += engine.serverMoved(); null }
        engine.sync(); server.trouble = { null }; assertEquals(listOf(false), asked, "its own save is taken for another device's"); assertEquals(3, sent)
    }

    @Test
    fun `a save sent by another device is noticed without being told`() {
        save(saves, "mGBA/Game.srm", 3)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.store.firstSyncDone = false; assertFalse(engine.serverMoved(), "nothing is looked for before the first sync has started"); engine.store.firstSyncDone = true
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

    // ---- PR-STATE-1 ----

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

    @Test
    fun `a look asked for one emulator sees to its save states alone, and the other devices are told whose went`() {
        val (_, _, ds) = three()
        engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.busy }
        val folder = Files.createTempDirectory("states").toFile(); File(folder, "mGBA").mkdirs()
        val ra = File(folder, "mGBA/Game.state").apply { writeBytes(ByteArray(900) { 5 }); setLastModified(System.currentTimeMillis() - 600_000) }
        val dual = File(ds.parentFile, "Fourth.ml1").apply { writeBytes(ByteArray(900) { 6 }); setLastModified(System.currentTimeMillis() - 600_000) }
        engine.giveStates(folder.path); engine.sync()
        Thread.sleep(300); until("both states go up") { server.states.size == 2 && !engine.busy }
        // Both are made anew; only the DS emulator is asked about.
        ra.apply { writeBytes(ByteArray(900) { 7 }); setLastModified(System.currentTimeMillis() - 20_000) }
        dual.apply { writeBytes(ByteArray(900) { 8 }); setLastModified(System.currentTimeMillis() - 20_000) }
        val from = server.asked.size; val sentBefore = server.asked.count { it.startsWith("POST /api/states") }
        engine.ask("melonds"); engine.syncAsked()
        Thread.sleep(300); until("the look at the states") { !engine.busy }
        val since = server.asked.drop(from)
        assertEquals(1, server.asked.count { it.startsWith("POST /api/states") } - sentBefore, "not the one state alone went: $since")
        assertEquals(setOf("melonds"), engine.lastStatesTold, "the other devices were not told whose state went")
        assertEquals(1, since.count { it.startsWith("GET /api/states") }, "the server's states were asked for more than once: $since")
        // The look at everything sees to the other.
        engine.ask(null); engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.busy }
        assertEquals(2, server.asked.count { it.startsWith("POST /api/states") } - sentBefore)
        assertEquals(setOf("retroarch"), engine.lastStatesTold)
    }

    @Test
    fun `Restart fetches for its emulator alone and ahead of a look at everything, its save states too`() {
        val (gba, _, ds) = three()
        engine.syncAsked(); Thread.sleep(300); until("the whole look") { !engine.busy }
        val state = File(ds.parentFile, "Fourth.ml1").apply { writeBytes(ByteArray(900) { 6 }); setLastModified(System.currentTimeMillis() - 600_000) }
        engine.sync(); Thread.sleep(300); until("the state goes up") { server.states.size == 1 && !engine.busy }
        // Another device has played on: a newer save and a newer state are on the server.
        val newer = ByteArray(400) { 5 }
        server.hold(8, "pixelrelay-melonds", "Fourth.prsave", io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf("roms/Fourth.sav" to newer)))
        server.holdState(8, "Fourth.ml1", ByteArray(900) { 9 }, emulator = "melonds")
        // A look at everything is under way, held up at RetroArch's save, when Restart is pressed.
        play(gba)
        val held = java.util.concurrent.CountDownLatch(1); val go = java.util.concurrent.CountDownLatch(1)
        server.trouble = { asked -> if (asked.startsWith("POST /api/saves?rom_id=5&") && held.count == 1L) { held.countDown(); go.await(10, java.util.concurrent.TimeUnit.SECONDS) }; null }
        val whole = kotlin.concurrent.thread { engine.sync() }
        assertTrue(held.await(10, java.util.concurrent.TimeUnit.SECONDS), "the look at everything never began")
        val from = server.asked.size
        var loaded: Boolean? = null
        val restart = kotlin.concurrent.thread { loaded = engine.loadFor("melonds") }
        Thread.sleep(200); go.countDown(); restart.join(20_000)
        assertEquals(true, loaded, "something of the emulator's was left waiting")
        assertTrue(ds.readBytes().contentEquals(newer), "the newer save is not in place")
        assertTrue(state.readBytes().contentEquals(ByteArray(900) { 9 }), "the newer state is not in place")
        // The emulator's save came before anything else was begun again: no game list asked for, no other save sent, on the way to it.
        val since = server.asked.drop(from).filterNot { it.startsWith("POST /api/saves?rom_id=5&") }
        val first = since.takeWhile { !(it.startsWith("GET /api/saves/") && "/content" in it) }
        assertTrue(first.size < since.size, "the save was never fetched: $since")
        assertTrue(first.none { it.startsWith("GET /api/roms") || it.startsWith("GET /api/platforms") || it.startsWith("POST /api/saves") }, "the look at everything went on first: $since")
        server.trouble = { null }; whole.join(20_000)
    }

    // ---- PR-STATE-2 ----

    private val smash = "00040000000EDF00.01.cst"

    /** Azahar added, with a game of its own here and on the server, and one real-looking state in a folder not yet given. */
    private fun n3dsStates(): File {
        three()
        server.games += FakeServer.Game(9, "3ds", "Smash")
        // A 3DS game file says which title it is at a fixed place: the same number its states are named by.
        File(roms, "3ds/Smash.3ds").apply { parentFile.mkdirs(); writeBytes(ByteArray(0x200).also { "NCSD".toByteArray().copyInto(it, 0x100); byteArrayOf(0x00, 0xDF.toByte(), 0x0E, 0x00).copyInto(it, 0x108) }) }
        addGames(roms.path); engine.library.refreshNow()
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
            server.gameData[case.game.substringBeforeLast('.')] = case.rom
            server.games += FakeServer.Game(40L + index, case.system, case.game.substringBeforeLast('.'))
            File(roms, case.system + "/" + case.game).apply { parentFile.mkdirs(); writeBytes(case.rom) }
            File(top, case.saves).mkdirs(); old(File(top, case.state), index + 1)
        }
        rom("gba/Game.gba"); rom("gba/Other.gba"); rom("nds/Fourth.nds")
        addGames(roms.path); engine.library.refreshNow()
        for (case in cases) {
            engine.give(case.id, File(top, case.saves).invariantSeparatorsPath, case.id)
            val folder = File(top, case.state).parentFile.let { if (case.id == "pokedaisy") it.parentFile else it }
            assertEquals(folder, File(engine.statesFolderOf(case.id)!!), case.id)
        }
        until("every state goes up") { engine.syncStatesSoon(); Thread.sleep(50); server.states.keys.containsAll(cases.mapIndexed { index, case -> "${40 + index}/${case.sent}" }) }
        assertEquals(cases.size, server.states.size, server.states.keys.toString())
        // PR-SETUP-5: another server, which has the same games under other numbers and nothing else, gets every state and every save as well.
        // The saves of the folders still looked after: PokeDaisy and melonDS were given another since.
        val before = server.saves.filter { it.romId == 5L }.map { it.fileName }.toSet(); assertTrue(before.isNotEmpty())
        engine.disconnect()
        server.saves.clear(); server.states.clear()
        val again = server.games.map { FakeServer.Game(it.id + 500, it.system, it.name, it.fileName) }; server.games.clear(); server.games += again
        engine.connect("http://other.test", "token", "this-device")
        until("every state is on the other server") { engine.syncStatesSoon(); Thread.sleep(50); server.states.keys.containsAll(cases.mapIndexed { index, case -> "${540 + index}/${case.sent}" }) }
        engine.sync(); until("every save is on the other server") { server.saves.map { it.fileName }.toSet().containsAll(before) }
        // Every emulator the app looks after has its states looked after; Peanuts Native is the one that has none.
        assertEquals(listOf("peanuts"), Emulators.known.map { it.id }.filter { Emulators.synced(it) && !hasStates(it) })
        assertEquals("ULUS10025" to "0", StateLines.of("ppsspp")!!.kind.parse("${disc}_1.00_0.ppst"))
        assertEquals("/a/PSP/PPSSPP_STATE", StateLines.of("ppsspp")!!.kind.beside("/a/PSP/SAVEDATA")); assertEquals("/b/sstates", StateLines.of("armsx2")!!.kind.beside("/b/memcards"))
    }

    @Test
    fun `a memory card save on the server is never said to be RetroArch's`() {
        // A PS2 game's page, opened from a PS2 emulator that has no save of it here yet: the server holds another PS2 emulator's.
        Engine.installedForTest = { listOf(app(Engine.RETROARCH, "RetroArch"), app("nethersx2", "NetherSX2")) }
        val card = io.github.anakin06labs.pixelrelay.core.ServerVersion(7, "a", "2026-01-01T00:00:00", 10, null, channelId = "line", romId = 5, fileName = "Game.ps2", slot = io.github.anakin06labs.pixelrelay.core.RommClient.SLOT)
        val history = historyFor(engine, "nethersx2", emptyList(), emptyList(), Engine.ServerHistory(listOf(card), emptyList(), emptyMap()))
        assertEquals(emptyList(), history.also, "another emulator is named that has no save of this game")
        assertEquals(emptyList(), history.rows.map { it.id })
        // The same for a save state of a PS2 game that an old build filed under RetroArch's name on the server.
        server.games += FakeServer.Game(77, "ps2", "Burn"); rom("ps2/Burn.iso"); addGames(roms.path); engine.library.refreshNow()
        val state = io.github.anakin06labs.pixelrelay.core.RemoteState(9, 77, "SLUS-1 (AB).01.p2s", "m", 5, 10, emulator = "retroarch")
        assertEquals(emptyList(), historyFor(engine, "nethersx2", emptyList(), emptyList(), Engine.ServerHistory(emptyList(), listOf(state), emptyMap())).also)
    }

    @Test
    fun `states of two emulators for one game are told apart on its page`() {
        fun state(source: String?, path: String) = io.github.anakin06labs.pixelrelay.core.StateStatus(5, "Game", "gba", "0", path, io.github.anakin06labs.pixelrelay.core.StateOutcome.IN_SYNC, "", 10, 1, true, source)
        // Two rows with one key would close the app.
        val both = listOf(state(null, "mGBA/Game.state"), state("pokedaisy", "mGBA/Game.state"), state(null, "VBA/Game.state"))
        // Each is on its own emulator's page (PR-SCREEN-5).
        val rows = historyFor(engine, Engine.RETROARCH, emptyList(), both, null).rows + historyFor(engine, "pokedaisy", emptyList(), both, null).rows
        assertEquals(listOf("PokeDaisy"), historyFor(engine, "pokedaisy", emptyList(), both, null).rows.map { it.by })
        assertEquals(3, rows.map { it.id }.toSet().size)
        assertEquals(setOf("mGBA", "VBA", "PokeDaisy"), rows.map { it.by }.toSet())
        assertEquals(listOf(Engine.RETROARCH, "pokedaisy"), listOf(state(null, "mGBA/Game.state"), state("pokedaisy", "4b3d4957/ss0")).map(::stateOwner))
    }

    @Test
    fun `a state in a folder of its own for each game goes back to that folder`() {
        three()
        server.games += FakeServer.Game(44, "gba", "Leaf")
        File(roms, "gba/Leaf.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(5000) { 3 }) }
        addGames(roms.path); engine.library.refreshNow()
        val top = Files.createTempDirectory("poke").toFile(); File(top, "saves").mkdirs(); File(top, "states").mkdirs()
        server.holdState(44, "4b3d4957.ss1", ByteArray(700) { 9 }, "pokedaisy", "4b3d4957")
        engine.give("pokedaisy", File(top, "saves").invariantSeparatorsPath, "PokeDaisy")
        until("the state arrives") { engine.syncStatesSoon(); File(top, "states/4b3d4957/ss1").length() == 700L }
        // Nothing of another emulator's is taken for it, nor it for theirs.
        assertEquals(listOf("ss1"), top.walkTopDown().filter { it.isFile }.map { it.name }.toList())
    }

    @Test
    fun `a save on a memory card whose game is missing on the server is not listed and has no state, and Disko says only that it is missing`() {
        three()
        File(roms, "ps2/Racer.iso").apply { parentFile.mkdirs(); writeBytes(ps2Disc("SLUS_212.42")) }
        addGames(roms.path); engine.library.refreshNow()
        val ps2 = app("armsx2", "ARMSX2"); Engine.installedForTest = { listOf(ps2) }
        val card = File(Files.createTempDirectory("ps2").toFile(), "memcards/mcd001.ps2").apply { parentFile.mkdirs() }
        card.writeBytes(io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-21242-X" to mapOf("data" to ByteArray(3000) { 5 }), "BASLUS-99999-Y" to mapOf("data" to ByteArray(300) { 6 }))))
        card.setLastModified(System.currentTimeMillis() - 600_000)
        val before = card.readBytes()
        engine.give("armsx2", card.parentFile.invariantSeparatorsPath, "ARMSX2")
        repeat(3) { engine.sync(); Thread.sleep(150) }
        // Neither save is listed: one is of a game the server lacks, the other of a game that is not here (PR-GAME-3, PR-MATCH-4).
        assertEquals(emptyList(), engine.savesOf("armsx2").map { it.title })
        val items = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), "armsx2", off = false).items
        assertEquals(listOf("Racer"), EmulatorPage.listed(EmulatorPage.Tab.DEVICE, items).map { it.title }); assertEquals(emptyList(), EmulatorPage.listed(EmulatorPage.Tab.PLAYED, items))
        assertTrue(items.single().let { it.missing && it.sign == null && !it.played })
        assertTrue(engine.tiles().single { it.id == "armsx2" }.let { it.mark != Engine.Mark.NEEDS && "server" !in it.words })
        // Disko says of that game that it is missing, and nothing of a save.
        engine.atOpen(ps2); engine.play.saved(engine.library.flow.value.games.single { it.title == "Racer" }.key, System.currentTimeMillis())
        engine.light(ps2)!!.let { assertTrue(it.missing); assertEquals("Racer", it.title); assertNull(it.syncedAt) }
        assertEquals(3, server.saves.size, "nothing of it was sent")
        // The card stays exactly as it is.
        assertTrue(card.readBytes().contentEquals(before))
    }

    @Test
    fun `a game file the app reads in a look is not taken for the game being played`() {
        fun card(racer: Int, chaser: Int) = io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { racer.toByte() }), "BASLUS-20002-X" to mapOf("data" to ByteArray(3000) { chaser.toByte() })))
        File(games, "ps2").mkdirs()
        for ((id, name) in listOf(8L to "Racer", 9L to "Chaser")) { val disc = ps2Disc("SLUS_200.0${id - 7}"); server.games += FakeServer.Game(id, "ps2", name); server.gameData[name] = disc; File(games, "ps2/$name.iso").writeBytes(disc) }
        val cards = File(games, "memcards").apply { mkdirs() }; val ps2 = app("nethersx2", "NetherSX2"); Engine.installedForTest = { listOf(ps2) }; Foreground.frontForTest = { "home" }
        fun put(what: ByteArray) = File(cards, "Mcd001.ps2").apply { writeBytes(what); setLastModified(System.currentTimeMillis() - 600_000) }
        put(card(1, 1)); addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2"); until("the card is looked at") { engine.sync(); !engine.snapshot.value.running && !engine.waiting("nethersx2") }
        val keys = engine.library.flow.value.games.filter { it.here }.associate { File(it.local!!.path).path to it.key }
        val read = java.util.Collections.synchronizedList(mutableListOf<String>())
        // Android tells the watch of every file opened and let go of, and not by whom.
        io.github.anakin06labs.pixelrelay.core.OwnReads.heardForTest = { file -> keys[file.path]?.let { key ->
            read += file.name + " by " + Throwable().stackTrace.filter { "pixelrelay" in it.className && "Test" !in it.className }.take(7).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }
            engine.gameFile(key, file.path, opened = true); engine.gameFile(key, file.path, opened = false)
        } }
        try {
            // Some emulators let go of the game's file once it has started, others keep it open.
            for ((round, kept) in listOf(false, true).withIndex()) {
                // The app read this very file in the look before: a start counts again a second later.
                Thread.sleep(1_100)
                val racer = File(games, "ps2/Racer.iso").path; engine.play.clear(); Foreground.frontForTest = { "app.nethersx2" }; engine.atOpen(ps2)
                engine.gameFile(keys.getValue(racer), racer, opened = true); if (!kept) engine.gameFile(keys.getValue(racer), racer, opened = false)
                Thread.sleep(1_600); assertEquals(keys.getValue(racer), engine.playing("nethersx2"))
                // The other game's save on the same card is another one than was last seen: its disc is read again.
                read.clear(); put(card(1, 5 + round)); engine.sync()
                assertTrue(read.any { it.startsWith("Chaser") }, "the look read no other game, so nothing was tried: $read")
                Thread.sleep(1_600); assertEquals(keys.getValue(racer), engine.playing("nethersx2"), "taken for the game being played: " + read.joinToString("\n"))
            }
        } finally { io.github.anakin06labs.pixelrelay.core.OwnReads.heardForTest = null }
    }

    @Test
    fun `a card the player named is left alone, and an older save on the standard card never goes over the one that was synced from it`() {
        fun card(vararg data: Int) = io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { data[it * data.size / 3000].toByte() })))
        server.games += FakeServer.Game(8, "ps2", "Racer"); val disc = ps2Disc("SLUS_200.01"); server.gameData["Racer"] = disc
        File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(disc)
        val cards = File(games, "memcards").apply { mkdirs() }; val ps2 = app("nethersx2", "NetherSX2"); Engine.installedForTest = { listOf(ps2) }; Foreground.frontForTest = { "home" }
        fun put(name: String, what: ByteArray) = File(cards, name).apply { writeBytes(what); setLastModified(System.currentTimeMillis() - 600_000) }
        val newer = card(5, 5, 5, 6); val older = card(5, 5, 5, 5)
        addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2"); engine.sync(); until("the folder is taken") { !engine.snapshot.value.running }
        var sent = 0
        server.trouble = { asked ->
            when {
                "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":${disc.size},\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80}]}],\"total\":1}".toByteArray())
                asked.startsWith("POST /api/saves") || asked.startsWith("POST /api/channels") -> { sent++; HttpResponse(500, ByteArray(0)) }
                "/api/channels" in asked -> HttpResponse(200, ("[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"nethersx2\",\"is_own\":true,\"current_snapshot_id\":1,\"current\":{\"id\":1,\"channel_id\":\"c1\"," +
                    "\"save\":{\"id\":900,\"content_hash\":\"${io.github.anakin06labs.pixelrelay.core.RommClient.md5(newer)}\",\"updated_at\":\"2026-01-01T00:00:00\"}}}]").toByteArray())
                "/api/saves/900/content" in asked -> HttpResponse(200, newer)
                else -> null
            }
        }
        // As the version before left it: the save was followed on the player's own card, and is in step with the server.
        val own = put("MyCard.ps2", newer); val folders = io.github.anakin06labs.pixelrelay.core.Ps2Card(newer).foldersOf("BASLUS-20001")
        val key = "rom:8@nethersx2"; val print = io.github.anakin06labs.pixelrelay.core.Ps2Card.fingerprint(folders)!!
        engine.ledger.addVersion(key, io.github.anakin06labs.pixelrelay.core.Ps2Card.blobOf(folders)); engine.ledger.markUploaded(key, print)
        engine.ledger.edit(key) { it.onCard = true; it.sourcePath = own.path; it.syncedMd5 = io.github.anakin06labs.pixelrelay.core.RommClient.md5(newer) }
        val standard = put("Mcd001.ps2", older)
        until("the standard card is looked at") { engine.sync(); engine.savesOf("nethersx2").any { it.path?.endsWith("Mcd001.ps2") == true } }
        repeat(2) { engine.sync() }
        assertEquals(listOf("Mcd001.ps2"), engine.cardPaths("nethersx2").map { File(it).name })
        assertEquals(GameState.CONFLICT, engine.savesOf("nethersx2").single().state, "the older save was not asked about"); assertEquals(0, sent, "it was sent")
        assertTrue(own.readBytes().contentEquals(newer)); assertTrue(standard.readBytes().contentEquals(older))
        assertTrue(engine.ledger.look(key)!!.versions.any { it.hash == print }, "the version kept here is gone")
    }

    /** The server's lines of memory card saves, in front of the stand-in: it cuts one game's save out of a card and joins one to a card, as the real one does. */
    private inner class CardLines(private val label: String, /** By the game's number. */ private val games: Map<Long, Triple<String, String, ByteArray>>) : io.github.anakin06labs.pixelrelay.core.HttpTransport by server {
        private inner class Held(val snapshot: Long, val save: Long, val unit: ByteArray)
        private val now = java.util.concurrent.ConcurrentHashMap<Long, Held>(); private val units = java.util.concurrent.ConcurrentHashMap<Long, ByteArray>(); private var next = 500L
        val sent = java.util.concurrent.CopyOnWriteArrayList<Pair<Long, Int>>()
        private fun only(card: ByteArray, target: String) = io.github.anakin06labs.pixelrelay.core.Ps2Card(card).foldersOf(target).associate { it.name to it.files.toMap() }
        fun holds(rom: Long): Int? = now[rom]?.let { seedOn(it.unit, games.getValue(rom).second) }
        @Synchronized fun put(rom: Long, card: ByteArray): Any = Held(next++, next++, io.github.anakin06labs.pixelrelay.core.CardBuilder.card(only(card, games.getValue(rom).second))).also { now[rom] = it; units[it.save] = it.unit }
        private fun said(rom: Long, one: Held) = "{\"id\":${one.snapshot},\"channel_id\":\"c$rom\",\"save\":{\"id\":${one.save},\"content_hash\":\"${io.github.anakin06labs.pixelrelay.core.RommClient.md5(one.unit)}\",\"updated_at\":\"2026-01-01T00:00:00\"}}"
        private fun part(body: ByteArray, name: String): ByteArray { val text = String(body, Charsets.ISO_8859_1); val from = text.indexOf("\r\n\r\n", text.indexOf("name=\"$name\"")) + 4; return body.copyOfRange(from, text.indexOf("\r\n--PixelRelay", from)) }
        override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
            val path = url.substringAfter("://").substringAfter('/', "").let { "/$it" }; fun ok(text: String) = HttpResponse(200, text.toByteArray())
            return when {
                "/api/roms?platform_ids" in path && "with_files=true" in path -> ok("{\"items\":[" + games.entries.joinToString(",") { (id, one) -> "{\"id\":$id,\"fs_name_no_ext\":\"${one.first}\",\"fs_name\":\"${one.first}.iso\",\"fs_size_bytes\":${one.third.size},\"save_target\":\"${one.second}\",\"files\":[{\"id\":${id * 10}}]}" } + "],\"total\":${games.size}}")
                path.startsWith("/api/channels?") -> ok(now.entries.filter { (id, _) -> "rom_file_id=${id * 10}" in path.substringAfter('?').split('&') }.joinToString(",", "[", "]") { (id, one) -> "{\"id\":\"c$id\",\"rom_file_id\":${id * 10},\"label\":\"$label\",\"is_own\":true,\"current_snapshot_id\":${one.snapshot},\"current\":${said(id, one)}}" })
                method == "POST" && path.startsWith("/api/snapshots") -> {
                    val asked = String(part(body!!, "manifest")); val rom = Regex("\"rom_file_id\":(\\d+)").find(asked)!!.groupValues[1].toLong() / 10; val card = part(body, "save")
                    if (Regex("\"expected_current_id\":(\\d+)").find(asked)?.groupValues?.get(1)?.toLong() != now[rom]?.snapshot) HttpResponse(409, ByteArray(0))
                    else { sent += rom to seedOn(card, games.getValue(rom).second)!!; put(rom, card); ok(said(rom, now.getValue(rom))) }
                }
                Regex("/api/saves/\\d+/content.*").matches(path) -> { val unit = units.getValue(path.substringAfter("/saves/").substringBefore('/').toLong())
                    if (method == "GET") HttpResponse(200, unit) else { val card = part(body!!, "container"); val target = games.values.map { it.second }.single { only(unit, it).isNotEmpty() }
                        val all = io.github.anakin06labs.pixelrelay.core.Ps2Card(card).folders().associate { it.name to it.files.toMap() }.filterKeys { !it.startsWith(target) } + only(unit, target); HttpResponse(200, io.github.anakin06labs.pixelrelay.core.CardBuilder.card(all)) } }
                else -> server.send(method, url, headers, body)
            }
        }
    }
    /** What a game's save on a card was made from. */
    private fun seedOn(card: ByteArray, target: String): Int? = io.github.anakin06labs.pixelrelay.core.Ps2Card(card).foldersOf(target).singleOrNull()?.files?.toMap()?.getValue("data")?.first()?.toInt()

    @Test
    fun `the memory cards ARMSX2's own settings name in its two slots are followed through a change of cards and back, and every other card stays as it is`() {
        val racer = "BASLUS-20001"; val chaser = "BASLUS-20002"; val discs = listOf(8L to "Racer", 9L to "Chaser").associate { (id, name) -> id to Triple(name, if (id == 8L) racer else chaser, ps2Disc("SLUS_200.0${id - 7}")) }
        File(games, "ps2").mkdirs(); for ((id, one) in discs) { server.games += FakeServer.Game(id, "ps2", one.first); server.gameData[one.first] = one.third; File(games, "ps2/${one.first}.iso").writeBytes(one.third) }
        val lines = CardLines("armsx2", discs); Engine.transport = lines; val files = File(games, "armsx2/files"); val cards = File(files, "memcards").apply { mkdirs() }; val ps2 = app("armsx2", "ARMSX2")
        Engine.installedForTest = { listOf(ps2) }; Foreground.frontForTest = { "home" }
        fun card(vararg saves: Pair<String, Int>) = io.github.anakin06labs.pixelrelay.core.CardBuilder.card(saves.associate { (target, seed) -> "$target-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to ByteArray(3000) { if (it < 3) seed.toByte() else 5 }) })
        fun put(name: String, what: ByteArray) = File(cards, name).apply { writeBytes(what); setLastModified(System.currentTimeMillis() - 600_000) }
        fun slots(first: String, second: String) = File(files, "PCSX2-Android.ini").writeText("[UI]\nLanguage = en\n[MemoryCards]\nSlot1_Enable = true\nSlot1_Filename = $first\nSlot2_Enable = true\nSlot2_Filename = $second\n")
        fun all() = cards.listFiles()!!.filter { it.name.endsWith(".ps2") }.associate { it.name to io.github.anakin06labs.pixelrelay.core.RommClient.md5(it.readBytes()) }
        fun others(was: Map<String, String>, vararg used: String) = assertEquals(was - used.toSet(), all() - used.toSet(), "a card that is in no slot was changed")
        fun seen() = engine.savesOf("armsx2").associate { it.title to (it.state to File(it.path!!).name) }
        fun looks(what: String, so: () -> Boolean) = until(what + ": " + seen()) { engine.sync(); !engine.snapshot.value.running && so() }
        val mine = put("My card.ps2", card(racer to 1)); val second = put("Second.ps2", card(chaser to 1)); put("Mcd001.ps2", card(racer to 71, chaser to 72)); put("Mcd002.ps2", card(chaser to 73)); put("Other.ps2", card(racer to 9)); slots("My card.ps2", "Second.ps2"); val start = all()
        addGames(games.path); engine.library.refreshNow(); engine.give("armsx2", cards.invariantSeparatorsPath, "ARMSX2")
        // One save goes up from each of the two.
        looks("both are on the server") { lines.holds(8) == 1 && lines.holds(9) == 1 }; assertEquals(setOf(8L to 1, 9L to 1), lines.sent.toSet()); assertEquals(listOf("My card.ps2", "Second.ps2"), engine.cardPaths("armsx2").map { File(it).name }); others(start)
        // What another device sends lands on the card that has the game.
        lines.put(8, card(racer to 2)); lines.put(9, card(chaser to 2)); looks("both are here") { seedOn(mine.readBytes(), racer) == 2 && seedOn(second.readBytes(), chaser) == 2 }
        assertNull(seedOn(mine.readBytes(), chaser)); assertNull(seedOn(second.readBytes(), racer)); others(start, "My card.ps2", "Second.ps2"); assertEquals(2, lines.sent.size)
        // Another card in slot 1, with a save that never was on the server: it is asked about, and the card that was left stays as it is.
        val left = all(); slots("Other.ps2", "Second.ps2"); looks("it is asked about") { seen()["Racer"] == (GameState.CONFLICT to "Other.ps2") }; repeat(2) { engine.sync() }
        assertEquals(listOf("Other.ps2", "Second.ps2"), engine.cardPaths("armsx2").map { File(it).name }); assertEquals(left, all()); assertEquals(2, lines.sent.size); assertEquals(2, lines.holds(8))
        // Back again: it is in step as it was, and nothing is asked or sent.
        slots("My card.ps2", "Second.ps2"); looks("it is as it was") { seen()["Racer"] == (GameState.IN_SYNC to "My card.ps2") }; repeat(2) { engine.sync() }; assertEquals(left, all()); assertEquals(2, lines.sent.size); assertTrue(engine.snapshot.value.needUser.isEmpty())
        // A card with a save the server has had from here is brought up to date without a question.
        put("Older.ps2", card(racer to 1)); val older = all(); slots("Older.ps2", "Second.ps2"); looks("it is brought up to date") { seedOn(File(cards, "Older.ps2").readBytes(), racer) == 2 }; others(older, "Older.ps2"); assertEquals(2, lines.sent.size)
        // The two change places: each save stays on its card.
        val swapped = all(); slots("Second.ps2", "Older.ps2"); repeat(3) { engine.sync() }; assertEquals(swapped, all()); assertEquals(listOf("Second.ps2", "Older.ps2"), engine.cardPaths("armsx2").map { File(it).name }); assertEquals(2, lines.sent.size)
    }

    @Test
    fun `a PS2 card that is missing in a slot is made again with its own saves, whatever the other slot holds, and what is out of reach is not taken for missing`() {
        val racer = "BASLUS-20001"; val chaser = "BASLUS-20002"; val discs = listOf(8L to "Racer", 9L to "Chaser").associate { (id, name) -> id to Triple(name, if (id == 8L) racer else chaser, ps2Disc("SLUS_200.0${id - 7}")) }
        File(games, "ps2").mkdirs(); for ((id, one) in discs) { server.games += FakeServer.Game(id, "ps2", one.first); server.gameData[one.first] = one.third; File(games, "ps2/${one.first}.iso").writeBytes(one.third) }
        addGames(games.path); engine.library.refreshNow(); Foreground.frontForTest = { "home" }
        fun card(vararg saves: Pair<String, Int>) = io.github.anakin06labs.pixelrelay.core.CardBuilder.card(saves.associate { (target, seed) -> "$target-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to ByteArray(3000) { if (it < 3) seed.toByte() else 5 }) })
        for ((id, names) in mapOf("armsx2" to ("mcd001.ps2" to "mcd002.ps2"), "nethersx2" to ("Mcd001.ps2" to "Mcd002.ps2"))) {
            val lines = CardLines(id, discs); Engine.transport = lines; val emulator = app(id, id); Engine.installedForTest = { listOf(emulator) }; val cards = File(games, "$id/files/memcards").apply { mkdirs() }
            val first = File(cards, names.first); val second = File(cards, names.second); fun put(file: File, what: ByteArray) = file.apply { writeBytes(what); setLastModified(System.currentTimeMillis() - 600_000) }
            fun slots(one: Boolean = true, two: Boolean = true) = File(cards.parentFile, "PCSX2-Android.ini").writeText("[MemoryCards]\nSlot1_Enable = $one\nSlot1_Filename = ${names.first}\nSlot2_Enable = $two\nSlot2_Filename = ${names.second}\n")
            fun on(file: File) = file.takeIf { it.isFile }?.readBytes()?.let { seedOn(it, racer) to seedOn(it, chaser) }
            fun looks(what: String, so: () -> Boolean) { until("$id, $what: ${on(first)} ${on(second)} " + engine.savesOf(id).map { it.title + " " + it.state + " " + it.detail + " " + it.path }) { engine.sync(); !engine.snapshot.value.running && so() }; repeat(2) { engine.sync() }; assertTrue(so(), "$id, $what: it did not stay so") }
            slots(); put(first, card(racer to 1, chaser to 1)); put(second, card()); engine.give(id, cards.invariantSeparatorsPath, id)
            looks("both go up") { lines.holds(8) == 1 && lines.holds(9) == 1 }; val sent = lines.sent.size; val empty = second.readBytes()
            // The first alone is deleted, and the second is there and empty.
            assertTrue(first.delete()); looks("the first is there again, with both") { on(first) == (1 to 1) && engine.savesOf(id).all { it.state == GameState.IN_SYNC && it.path == first.path } }; assertContentEquals(empty, second.readBytes(), "$id: the second card was written")
            // Two cards that are there: a save stays on the one it is on, and one that was on none goes to the first.
            put(first, card(racer to 1)); put(second, card(chaser to 1)); looks("each is followed where it is") { engine.savesOf(id).associate { it.title to it.path } == mapOf("Racer" to first.path, "Chaser" to second.path) }
            lines.put(9, card(chaser to 3)); looks("it stays on the second") { on(second) == (null to 3) && on(first) == (1 to null) }
            assertTrue(second.delete()); looks("the second is there again") { on(second) == (null to 3) && on(first) == (1 to null) }
            // Nothing is made while the folder is out of reach, and none of it is lost.
            val away = File(cards.parentFile, "away"); assertTrue(cards.renameTo(away)); repeat(2) { engine.sync() }; assertFalse(cards.exists(), "$id: a folder was made in the place of one out of reach"); assertTrue(away.renameTo(cards)); looks("as it was") { on(second) == (null to 3) && on(first) == (1 to null) }
            // No card at all, as after its data was deleted, and as after it was installed again and has made its folder: each save comes back on the card it was on, also while it is open at its menu.
            for (front in listOf("home", emulator.packageName)) { assertTrue(first.delete() && second.delete()); Foreground.frontForTest = { front }; looks("no card at all, $front in front") { on(first) == (1 to null) && on(second) == (null to 3) && engine.savesOf(id).all { it.state == GameState.IN_SYNC } }; Foreground.frontForTest = { "home" } }
            // Open with the other slot's card in it, it may play: nothing is written, and the games are not called synced until the card is there.
            put(first, card(racer to 1, chaser to 3)); put(second, card()); looks("both on the first") { engine.savesOf(id).all { it.path == first.path && it.state == GameState.IN_SYNC } }
            assertTrue(second.delete()); looks("an empty card is not made for nothing") { on(first) == (1 to 3) && !second.exists() }; put(second, card())
            assertTrue(first.delete()); Foreground.frontForTest = { emulator.packageName }; repeat(3) { engine.sync() }; assertFalse(first.exists(), "$id: written under an open emulator")
            assertTrue(engine.savesOf(id).isNotEmpty() && engine.savesOf(id).none(engine::calledSynced), "$id: called synced with no save on a card: " + engine.savesOf(id).map { it.title + " " + it.state }); Foreground.frontForTest = { "home" }
            looks("closed, it is there again") { on(first) == (1 to 3) }; assertContentEquals(card(), second.readBytes())
            // The first slot is off: its card is not made, and both saves are on the second.
            slots(one = false); assertTrue(first.delete()); looks("all on the slot that is on") { on(second) == (1 to 3) }; assertFalse(first.exists(), "$id: a card was made for a slot that is off"); assertEquals(sent, lines.sent.size, "$id: something was sent")
            engine.store.setFlag("skip:$id", true)
        }
    }

    /** A GameCube disc of one code, told from another by [fill]. */
    private fun cube(name: String, fill: Int) = File(roms, "ngc/$name").apply { parentFile.mkdirs(); writeBytes(ByteArray(2_000) { fill.toByte() }.also { "GZLE01".toByteArray().copyInto(it) }) }
    private fun dolphin(): File {
        val folder = Files.createTempDirectory("dolphin").toFile(); Engine.installedForTest = { listOf(app("dolphin", "Dolphin")) }
        engine.give("dolphin", folder.invariantSeparatorsPath, "Dolphin")
        return old(File(folder, "GC/USA/Card A/01-GZLE-cube.gci"), 3)
    }

    @Test
    fun `the save of a game and its patched copy goes up though the copy comes first and is not on the server, and not a second time`() {
        three(); val copy = cube("Cube (patched).iso", 1); server.gameData["Cube"] = ByteArray(2_000) { 2 }.also { "GZLE01".toByteArray().copyInto(it) }; server.games += FakeServer.Game(62, "ngc", "Cube")
        addGames(roms.path); engine.library.refreshNow(); val before = server.uploads
        // The copy alone: a game the server lacks, so its save stays here, noted as the copy's.
        val gci = dolphin(); repeat(3) { engine.sync(); Thread.sleep(150) }
        assertEquals(before, server.uploads)
        // Its game beside it: the save is of both, though nothing has written it since.
        cube("Cube.iso", 2); engine.library.refreshNow()
        until("the save goes up") { engine.sync(); server.uploads == before + 1 }
        repeat(3) { engine.sync() }; assertEquals(before + 1, server.uploads, "it went up again")
        assertEquals(listOf(62L), engine.savesOf("dolphin").mapNotNull(engine::romIdOf)); assertTrue(copy.isFile && gci.isFile)
        // The copy itself is still a game the server lacks (PR-GAME-3).
        val games = engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), "dolphin").associateBy { it.title }
        assertTrue(games.getValue("Cube").played); assertTrue(games.getValue("Cube (patched)").let { it.missing && !it.played })
    }

    @Test
    fun `the save of a game and its patched copy is on both games' pages, and is one save`() {
        three(); val before = server.uploads
        for ((id, name) in listOf(61L to "Cube (patched)", 62L to "Cube")) { val file = cube("$name.iso", id.toInt()); server.gameData[name] = file.readBytes(); server.games += FakeServer.Game(id, "ngc", name) }
        addGames(roms.path); engine.library.refreshNow(); val gci = dolphin()
        until("the save goes up") { engine.sync(); server.uploads == before + 1 }
        repeat(2) { engine.sync() }
        fun games() = engine.pageGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), "dolphin")
        assertEquals(listOf("Cube", "Cube (patched)"), games().filter { it.played }.map { it.title }.sorted())
        assertEquals(1, games().flatMap { it.keys }.distinct().size); assertEquals(1, engine.savesOf("dolphin").size, "one save is counted as two")
        // Played on in either, it goes up once more, under the same game.
        val filed = engine.savesOf("dolphin").single().key
        gci.writeBytes(ByteArray(900) { if (it < 9) 7 else 3 }); gci.setLastModified(System.currentTimeMillis() - 500_000)
        until("the new one goes up") { engine.sync(); server.uploads == before + 2 }
        repeat(2) { engine.sync() }; assertEquals(before + 2, server.uploads); assertEquals(filed, engine.savesOf("dolphin").single().key)
    }

    @Test
    fun `a system whose saves are Soon is never called safe, and its saves are left alone`() {
        three(); for ((system, name) in listOf("wii" to "Kart.iso", "ngc" to "Cube.iso")) { rom("$system/$name"); File(roms, "$system/$name").writeBytes(ByteArray(2_000).also { (if (system == "wii") "RMCE01" else "GZLE01").toByteArray().copyInto(it) }) }
        server.games += FakeServer.Game(61, "wii", "Kart"); server.games += FakeServer.Game(62, "ngc", "Cube")
        addGames(roms.path); engine.library.refreshNow()
        val folder = Files.createTempDirectory("dolphin").toFile(); val emulator = app("dolphin", "Dolphin"); Engine.installedForTest = { listOf(emulator) }
        old(File(folder, "GC/USA/Card A/01-GZLE-cube.gci"), 3); val wii = old(File(folder, "Wii/title/00010000/524d4345/data/save.bin"), 4)
        val before = server.uploads
        engine.give("dolphin", folder.invariantSeparatorsPath, "Dolphin"); until("Dolphin is looked after") { engine.sync(); server.uploads > before && !engine.waiting("dolphin") }
        engine.store.setFlag("live:dolphin", true); repeat(3) { engine.sync() }
        assertEquals(before + 1, server.uploads, "only the GameCube save goes up"); assertTrue(wii.isFile)
        fun over(key: String): Engine.Light { engine.atOpen(emulator); engine.play.saved(key, System.currentTimeMillis()); return engine.light(emulator)!! }
        over("wii/Kart.iso").let { assertEquals(Engine.Light.Kind.WAITING to "Not supported", it.kind to it.line); assertTrue(it.unsupported && it.silent && it.press == null) }
        assertEquals(Engine.Light.Kind.SAFE, over("ngc/Cube.iso").kind)
    }

    @Test
    fun `a game of a file type its emulator's saves cannot be told by is never called safe`() {
        three(); server.games += FakeServer.Game(9, "ps2", "Racer")
        // Every game here is on the server: of one that is missing there, Disko says nothing at all (PR-GAME-3).
        for ((id, system, name) in listOf(Triple(10L, "ps2", "Packed"), Triple(11L, "psp", "Packed"), Triple(12L, "ps2", "Small"), Triple(13L, "psp", "Small"), Triple(14L, "gba", "Plain"))) server.games += FakeServer.Game(id, system, name)
        for ((system, name) in listOf("ps2" to "Racer.iso", "ps2" to "Packed.chd", "psp" to "Packed.cso", "gba" to "Plain.gba")) rom("$system/$name")
        File(roms, "ps2/Racer.iso").writeBytes(ps2Disc("SLUS_212.42"))
        addGames(roms.path); engine.library.refreshNow()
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
            assertEquals(Engine.Light.Kind.WAITING to "Not supported", over(id, game).let { it.kind to it.line }, id)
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
        addGames(roms.path); engine.library.refreshNow()
        val emulator = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(emulator) }
        val folder = Files.createTempDirectory("ppsspp").toFile()
        old(File(folder, "ULUS10025DATA/A.BIN"), 3)
        engine.give("ppsspp", folder.invariantSeparatorsPath, "PPSSPP")
        until("the save is on the server") { engine.sync(); server.saves.any { it.romId == 9L } }
    }

    @Test
    fun `a game the server took in while the app was stopped is on the server as soon as the app runs again, with no scan asked for`() {
        val games = folder("games"); File(games, "gba/Late.gba").apply { parentFile.mkdirs(); writeBytes(contents("Late")) }
        addGames(games.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); save(saves, "mGBA/Late.srm", 3); engine.sync()
        fun late() = engine.library.flow.value.games.single { it.title == "Late" }
        // The server lacks it: missing on the server, and nothing of it is sent.
        assertTrue(late().here && !late().onServer); assertTrue(server.saves.isEmpty())
        // The app is stopped. On the PC the game is put on the server, which takes it in.
        server.gameData["Late"] = contents("Late"); server.games += FakeServer.Game(77, "gba", "Late")
        // The app runs again: it reads its games and asks the server by itself. Nobody presses Scan.
        engine = Engine.forTest(RuntimeEnvironment.getApplication()); engine.unlockedForTest = true
        engine.library.refresh(); until("the games are read again") { engine.library.flow.value.let { it.read && !it.loading } }
        assertTrue(late().here && late().onServer, "the game still counts as missing on the server")
        // And from then on its save is looked after like any other (PR-GAME-3.4).
        engine.sync(); until("its save is sent") { server.saves.any { it.romId == 77L } && !engine.snapshot.value.running }
    }

    @Test
    fun `a game the server takes in while the app runs is on the server after the next look, with no scan asked for`() {
        val games = folder("games"); File(games, "gba/Later.gba").apply { parentFile.mkdirs(); writeBytes(contents("Later")) }
        addGames(games.path); engine.library.refreshNow()
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); save(saves, "mGBA/Later.srm", 3); engine.sync()
        fun later() = engine.library.flow.value.games.single { it.title == "Later" }
        assertTrue(later().here && !later().onServer)
        server.gameData["Later"] = contents("Later"); server.games += FakeServer.Game(78, "gba", "Later")
        // The app's own look asks the server what it has: no page is opened and nothing is pressed.
        engine.sync(); until("the game is known to be on the server") { later().onServer }
        engine.sync(); until("its save is sent") { server.saves.any { it.romId == 78L } && !engine.snapshot.value.running }
    }

    @Test
    fun `the save states of a PS2 game that is missing on the server are not listed, not counted and not sent`() {
        three()
        File(roms, "ps2/Racer.iso").apply { parentFile.mkdirs(); writeBytes(ps2Disc("SLUS_212.42")) }
        addGames(roms.path); engine.library.refreshNow()
        val top = Files.createTempDirectory("ps2").toFile(); File(top, "memcards").mkdirs()
        old(File(top, "sstates/SLUS-21242 (D224D348).00.p2s"), 4); old(File(top, "sstates/SLUS-21242 (D224D348).00.p2s.backup"), 5)
        engine.give("armsx2", File(top, "memcards").invariantSeparatorsPath, "ARMSX2")
        repeat(4) { engine.syncStatesSoon(); Thread.sleep(400) }
        assertTrue(server.states.isEmpty())
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)
        val card = engine.pageGames(entries, "armsx2").single()
        // The game is listed where its file is, and nothing of it counts: it was not played, and it has no mark.
        assertEquals("Racer", card.title); assertTrue(card.missing && !card.played && card.stateCount == 0 && engine.markOf(card) == null)
        assertTrue(engine.homeGames(entries).none { it.title == "Racer" })
        // The state files stay exactly where they are.
        assertTrue(File(top, "sstates/SLUS-21242 (D224D348).00.p2s").isFile && File(top, "sstates/SLUS-21242 (D224D348).00.p2s.backup").isFile)
    }

    // ---- PR-SAFE-6 ----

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

    // ---- PR-DISKO-2: what is said outside the app ----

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
    fun `a game is not called synced while a newer save state waits on the server for its emulator to be closed`() {
        synced(onTop = true)
        val folder = Files.createTempDirectory("states").toFile(); File(folder, "mGBA").mkdirs()
        File(folder, "mGBA/Game.state").apply { writeBytes(ByteArray(900) { 5 }); setLastModified(System.currentTimeMillis() - 600_000) }
        engine.giveStates(folder.path); engine.sync(); Thread.sleep(300); until("the state goes up") { server.states.isNotEmpty() && !engine.busy }
        inPlay()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
        // Another device makes a newer state in that slot while the game is open here.
        server.holdState(5, "Game.state", ByteArray(900) { 6 }, core = "mGBA")
        engine.sync(); Thread.sleep(300); until("the states are looked at") { !engine.busy }; Thread.sleep(600); pass(300) // He is told by the look itself.
        assertEquals(Engine.Light.Kind.NEEDS, shows()?.first, "called ${shows()} with a newer state waiting")
        assertTrue(shows()!!.second.startsWith("Newer save state on the server"), shows().toString())
        assertTrue(File(folder, "mGBA/Game.state").readBytes().all { it == 5.toByte() }, "it was written under the running emulator")
    }

    @Test
    fun `Disko is there while the server is still being asked, and does not call the save synced before it has answered`() {
        synced(onTop = true); roms("Game")
        val emulator = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        Foreground.frontForTest = { retroArchApp }
        val go = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if (go.count > 0) go.await(20, java.util.concurrent.TimeUnit.SECONDS); null }
        val opening = kotlin.concurrent.thread { OpenDisko.opened(app, engine, emulator) }
        Thread.sleep(300); pass(2_000); until("he is there") { pass(20); shows() != null }
        assertEquals(Engine.Light.Kind.WAITING to "Checking the server", shows()); assertEquals(1, overScreen())
        go.countDown(); opening.join(20_000); pass(100)
        assertEquals(Engine.Light.Kind.SAFE, shows()?.first, shows().toString())
        // Left: he stays five seconds, and then he goes.
        OpenDisko.left(app); pass(4_500); assertEquals(1, overScreen()); pass(1_000); assertEquals(0, overScreen())
    }

    @Test
    fun `after an emulator is left Disko goes in five seconds, also when the look at its saves is not over, and shows a save that is found meanwhile`() {
        val file = synced(onTop = true); inPlay(); val sent = server.uploads
        // Written in the last moment before it is left: nobody has told the app of it, and the look finds it.
        play(file); OpenDisko.left(app); Foreground.frontForTest = { "home" }; pass(2_000); assertEquals(1, overScreen(), "he went before the save was looked for")
        Thread.sleep(1_200); engine.closedAt = System.currentTimeMillis(); engine.ask(Engine.RETROARCH); engine.syncAsked(); pass(300); assertEquals(sent + 1, server.uploads)
        until("the tick") { again(); shows()?.second == "Synced" && OpenDisko.look?.name == "DONE" }; pass(7_000); assertEquals(0, overScreen(), "he stays for ever")
        // Nothing was written, and no look has come to an end: he does not wait for one.
        inPlay(); OpenDisko.left(app); pass(4_000); assertEquals(1, overScreen()); pass(1_500); assertEquals(0, overScreen(), "he waits for a look")
    }

    @Test
    fun `once an emulator is left Disko goes on speaking of the game he spoke of, and never of the emulator's menu`() {
        val file = synced(onTop = true); inPlay(); val sent = server.uploads
        val screenBefore = Foreground.screenForTest
        try {
            assertEquals("Game", OpenDisko.shows?.title); OpenDisko.left(app); pass(100)
            // Closed: for the app it is at its menu now.
            engine.play.closed(engine.library.flow.value.games.first { it.title == "Game" }.key, System.currentTimeMillis()); Foreground.screenForTest = { "x.MainActivity" }
            again(); assertEquals("Game", OpenDisko.shows?.title, "he shows the emulator's menu over the next app"); pass(5_500); assertEquals(0, overScreen())
            // With a save written as it was closed: its way is shown, and the tick, still under the game's name.
            Foreground.screenForTest = null; inPlay(); play(file); file.setLastModified(System.currentTimeMillis()); engine.wrote(Engine.RETROARCH); engine.found(Engine.RETROARCH, file); again()
            assertEquals(Engine.Light.FOUND, shows()?.second); OpenDisko.left(app); Foreground.frontForTest = { "home" }; pass(100); Foreground.screenForTest = { "x.MainActivity" }; again()
            assertEquals("Game" to Engine.Light.FOUND, OpenDisko.shows?.let { it.title to it.line })
            Thread.sleep(1_200); engine.closedAt = System.currentTimeMillis(); engine.ask(Engine.RETROARCH); engine.syncAsked(); assertEquals(sent + 1, server.uploads)
            until("the tick") { again(); OpenDisko.look == DiskoBubbles.Look.DONE }; assertEquals("Game" to "Synced", OpenDisko.shows?.let { it.title to it.line })
            pass(9_000); assertEquals(0, overScreen(), "he stays for ever")
        } finally { Foreground.screenForTest = screenBefore }
    }

    @Test
    fun `a save written as its emulator is left goes up while Disko is there, and he says synced only then`() {
        val file = synced(onTop = true); inPlay(); val sent = server.uploads
        // Written as it is left, and not left alone yet: the look passes the emulator by, and that is no answer.
        play(file); file.setLastModified(System.currentTimeMillis()); engine.wrote(Engine.RETROARCH); engine.found(Engine.RETROARCH, file); OpenDisko.left(app); Foreground.frontForTest = { "home" }; pass(100)
        engine.closedAt = System.currentTimeMillis(); engine.ask(Engine.RETROARCH); engine.syncAsked(); again()
        assertEquals(sent, server.uploads); assertTrue(shows()?.second != "Synced", "called synced before it went up: ${shows()}")
        pass(6_000); assertEquals(1, overScreen(), "he went before the save was up")
        Thread.sleep(1_200); engine.ask(Engine.RETROARCH); engine.syncAsked(); pass(200); assertEquals(sent + 1, server.uploads)
        until("he says so") { again(); shows()?.second == "Synced" }; assertEquals(1, overScreen(), "he went without saying so")
        pass(7_000); assertEquals(0, overScreen(), "he stays for ever")
    }

    @Test
    fun `Disko is there while an emulator is open, never opens by himself, and goes five seconds after it is left`() {
        val file = synced(onTop = true); inPlay()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows()); assertEquals(1, overScreen()); assertFalse(OpenDisko.isOpen)
        assertEquals(DiskoBubbles.Look.RESTING, OpenDisko.look)
        pass(600_000); assertEquals(1, overScreen(), "he left while the emulator is open")
        clash(file); again()
        assertEquals(Engine.Light.Kind.NEEDS to "Save conflict", shows()); assertEquals(1, overScreen()); assertFalse(OpenDisko.isOpen, "his bubble opened by itself")
        assertEquals(DiskoBubbles.Look.NEEDS, OpenDisko.look)
        // Tapped, he opens the one bubble, in the action form: the game's card, his line, and the two saves as tiles. Sync is not there.
        OpenDisko.press(); assertTrue(OpenDisko.isOpen)
        val said = OpenDisko.lines().map { it.text.toString() }
        assertEquals(listOf("Game", "Game.srm", "Two different saves", "Pick the one to play. Both are kept."), said.take(4))
        assertTrue(said.any { it.startsWith(THIS_DEVICE) } && said.none { it == "Sync" || it == "Review" }, said.toString())
        // Open, his window is the whole screen, so that a tap anywhere else is his and not the emulator's; and he takes no key.
        assertEquals(android.view.WindowManager.LayoutParams.MATCH_PARENT, OpenDisko.windowParams!!.width); assertEquals(android.view.WindowManager.LayoutParams.MATCH_PARENT, OpenDisko.windowParams!!.height)
        assertTrue(OpenDisko.windowParams!!.flags and android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0, "he takes the controller")
        // It stays until it is tapped away: it never closes by itself. A tap anywhere else closes it, and the red badge stays.
        pass(60_000); assertTrue(OpenDisko.isOpen)
        OpenDisko.pressElsewhere(); assertFalse(OpenDisko.isOpen); assertEquals(1, overScreen()); assertEquals(DiskoBubbles.Look.NEEDS, OpenDisko.look)
        assertEquals(android.view.WindowManager.LayoutParams.WRAP_CONTENT, OpenDisko.windowParams!!.width)
        // Left: his bubble closes at once, he stays five seconds, and then he goes. Nothing is said over the screen (PR-DISKO-1).
        OpenDisko.press(); OpenDisko.left(app); pass(300)
        assertEquals(1, overScreen(), "he went at once"); assertFalse(OpenDisko.isOpen); assertNull(OpenDisko.shownOver)
        pass(5_000)
        assertEquals(0, overScreen(), "he stayed after the emulator was left"); assertNull(OpenDisko.said); assertEquals(0, toasts())
        // Left as the screen goes off, or for PixelRelay itself, he goes with it.
        inPlay(); assertEquals(1, overScreen()); OpenDisko.left(app, stay = false); pass(100); assertEquals(0, overScreen())
    }

    @Test
    fun `while the emulator starts again after a pick Disko shows that the save is on its way, and red no more`() {
        val file = synced(onTop = true); inPlay(); clash(file); again(); assertEquals(DiskoBubbles.Look.NEEDS, OpenDisko.look)
        val looks = java.util.Collections.synchronizedList(mutableListOf<Pair<DiskoBubbles.Look?, List<String>>>()); fun see() { looks += OpenDisko.look to OpenDisko.bubble!!.cards.flatMap { one -> one.lines.map { it.text } } }
        engine.stopForTest = { see(); Foreground.frontForTest = { "home" } }
        try {
            again(); OpenDisko.press(); fun pressable(from: android.view.View): android.view.View? { var up: android.view.View? = from; while (up != null && !up.hasOnClickListeners()) up = up.parent as? android.view.View; return up }
            val tile = OpenDisko.lines().groupBy(::pressable) { it.text.toString() }.entries.firstOrNull { (view, said) -> view != null && said.none { THIS_DEVICE in it || it == "Game" } }?.key; assertNotNull(tile, "no tile of the other save: " + OpenDisko.lines().map { it.text })
            tile.performClick(); pass(50); until("the emulator is closed") { pass(50); looks.isNotEmpty() }; see()
            until("it is over") { pass(100); looks += OpenDisko.look to emptyList(); OpenDisko.shows?.line != "Restarting" }
            assertTrue(looks.none { it.first == DiskoBubbles.Look.NEEDS }, "red while it is carried out: $looks"); assertEquals(DiskoBubbles.Look.DOWN, looks.first().first); assertEquals(listOf("Downloading"), looks.first().second)
            assertFalse(engine.toDecide().isNotEmpty())
        } finally { engine.stopForTest = null }
    }

    @Test
    fun `Disko says a save is synced the moment it is on the server, before the rest of the look is over`() {
        val (gba, other, _) = three()
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); OpenDisko.reset(); Feedback.appOnScreen = false
        val app = inPlay()
        play(gba); play(other); started("Game")
        // While the next emulator's save is going up, the look is still under way; RetroArch's is on the server already.
        var seen: Pair<Engine.Light.Kind, String>? = null; var running = false; var sent: Boolean? = null
        server.trouble = { asked -> if (asked.startsWith("POST /api/saves?rom_id=6&")) { seen = engine.light(app)?.let { it.kind to it.line }; running = engine.snapshot.value.running; sent = engine.sentJustNow(app) }; null }
        engine.sync()
        assertTrue(running, "the look was over already")
        assertEquals(Engine.Light.Kind.SAFE to "Synced", seen); assertEquals(true, sent)
        assertFalse(engine.sentJustNow(app), "kept after the look was over")
        // A save seen being written that no look has seen to yet is never called synced, whatever the last look found (PR-SYNC-5).
        assertEquals(Engine.Light.Kind.SAFE to "Synced", engine.light(app)?.let { it.kind to it.line })
        play(gba); engine.wrote(Engine.RETROARCH)
        assertEquals(Engine.Light.Kind.WAITING to "Checking", engine.light(app)?.let { it.kind to it.line }, "called synced, or said to be going up, with a save just written and not yet looked at")
        assertTrue(engine.writePending(Engine.RETROARCH))
        // The look a moment later leaves it, as it may still be being written: still not synced. The one after that sends it.
        engine.sync(); assertEquals(Engine.Light.Kind.WAITING to "Checking", engine.light(app)?.let { it.kind to it.line })
        engine.wrote(Engine.RETROARCH, System.currentTimeMillis() - 5_000); server.trouble = { null }; engine.sync()
        assertFalse(engine.writePending(Engine.RETROARCH)); assertEquals(Engine.Light.Kind.SAFE to "Synced", engine.light(app)?.let { it.kind to it.line })
        server.trouble = { asked -> if (asked.startsWith("POST /api/saves?rom_id=6&")) { seen = engine.light(app)?.let { it.kind to it.line }; running = engine.snapshot.value.running; sent = engine.sentJustNow(app) }; null }
        // Written again since it went up, it is not said of that save: the one on the server is the earlier one.
        play(gba); play(other); engine.wrote(Engine.RETROARCH, System.currentTimeMillis() + 60_000); sent = null
        engine.sync()
        assertEquals(false, sent)
    }

    @Test
    fun `Disko's button for an emulator opens the page that settles it, also when the app is already running`() {
        synced(onTop = true); inPlay()
        // Its saves are found in two folders: the emulator's bubble stands alone, also with a game running, with the one button "Choose".
        engine.store.setText("several:" + Engine.RETROARCH, "/storage/emulated/0/RetroArch/saves\n/storage/emulated/0/Saves"); again()
        assertEquals(DiskoBubbles.Look.NEEDS, OpenDisko.look)
        OpenDisko.press()
        assertEquals(listOf("RetroArch", "Found in 2 folders", "Not synced", "Its saves are in more than one folder.", "Choose"), OpenDisko.lines().map { it.text.toString() })
        assertTrue(OpenDisko.tap("Choose"))
        val sent = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
        assertEquals("browse|" + Engine.RETROARCH, sent.getStringExtra("open"))
        assertTrue(sent.flags and android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP != 0, "a running app is not told the page")
        assertFalse(OpenDisko.isOpen)
    }

    @Test
    fun `pushed to the edge a sliver of Disko stays, and he is there again when pulled`() {
        synced(onTop = true); inPlay()
        OpenDisko.tuck(true); assertTrue(OpenDisko.said!!.endsWith("|edge")); assertEquals(1, overScreen())
        // Come back to before he went he is where he was put, and so he is after the device slept.
        OpenDisko.left(app); pass(300); inPlay(); assertTrue(OpenDisko.said!!.endsWith("|edge"), OpenDisko.said)
        OpenDisko.left(app, stay = false, asleep = true); pass(100); assertEquals(0, overScreen()); inPlay(); assertTrue(OpenDisko.said!!.endsWith("|edge"), OpenDisko.said)
        OpenDisko.tuck(false); assertFalse(OpenDisko.said!!.endsWith("|edge"))
    }

    @Test
    fun `Disko starts as the player chose at every opening, and is as large and as see-through as chosen`() {
        synced(onTop = true); inPlay()
        fun atEdge() = OpenDisko.said!!.endsWith("|edge")
        fun gone() { OpenDisko.left(app); pass(6_000); assertEquals(0, overScreen()) }
        assertFalse(atEdge()); OpenDisko.tuck(true); assertTrue(atEdge())
        // Pushed there he stayed until the emulator was left: that was no choice for the next time.
        gone(); inPlay(); assertFalse(atEdge()); assertFalse(engine.store.flag(OpenDisko.STARTS_AT_EDGE))
        // Chosen in Settings he starts as the strip, comes out when he is touched, stays out, and is the strip again at the next opening.
        gone(); engine.store.setFlag(OpenDisko.STARTS_AT_EDGE, true); inPlay(); assertTrue(atEdge()); OpenDisko.press(); assertFalse(atEdge()); again(); assertFalse(atEdge()); gone(); inPlay(); assertTrue(atEdge())
        engine.store.setFlag(OpenDisko.STARTS_AT_EDGE, false); gone()
        fun face(): android.view.View { inPlay(); return (OpenDisko.row!!.getChildAt(0) as android.view.ViewGroup).getChildAt(0).also { it.measure(0, 0) } }
        val usual = face().let { assertEquals(0.5f, it.alpha); it.measuredWidth }; gone()
        engine.store.setText(OpenDisko.SIZE, "0"); engine.store.setText(OpenDisko.CLEARNESS, "0"); face().let { assertTrue(it.measuredWidth < usual); assertEquals(0.8f, it.alpha) }; gone()
        engine.store.setText(OpenDisko.SIZE, "2"); engine.store.setText(OpenDisko.CLEARNESS, "2"); face().let { assertTrue(it.measuredWidth > usual); assertEquals(0.25f, it.alpha) }; gone()
    }

    /** A finger on Disko, from one place to another. [during] happens before it is lifted. */
    private fun drag(byX: Float, byY: Float, end: Int = android.view.MotionEvent.ACTION_UP, during: () -> Unit = {}) {
        val row = OpenDisko.row!!; val face = row.getChildAt(row.childCount - 1)
        fun touch(action: Int, x: Float, y: Float) { val event = android.view.MotionEvent.obtain(0, 0, action, x, y, 0); row.dispatchTouchEvent(event); event.recycle() }
        val x = face.left + face.width / 2f; val y = face.top + face.height / 2f
        touch(android.view.MotionEvent.ACTION_DOWN, x, y)
        for (part in 1..4) touch(android.view.MotionEvent.ACTION_MOVE, x + byX * part / 4, y + byY * part / 4)
        during()
        touch(end, x + byX, y + byY)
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
    fun `touched at the edge Disko comes out at once and stays out, and the strip there is large enough for a finger`() {
        synced(onTop = true); inPlay()
        OpenDisko.tuck(true); pass(300)
        assertTrue(OpenDisko.said!!.endsWith("|edge"), OpenDisko.said)
        // One touch: he is out, at rest, and his bubble is not open. He stays out, and goes back only when pushed.
        OpenDisko.press(); pass(300)
        assertFalse(OpenDisko.isOpen); assertFalse("edge" in OpenDisko.said!!, OpenDisko.said)
        OpenDisko.press(); pass(300); assertTrue(OpenDisko.isOpen)
        OpenDisko.pressElsewhere(); pass(10_000)
        assertFalse(OpenDisko.isOpen); assertFalse("edge" in OpenDisko.said!!, "he slipped back to the edge by himself: " + OpenDisko.said)
        OpenDisko.tuck(true); pass(300); assertTrue(OpenDisko.said!!.endsWith("|edge"))
        // A see-through strip is drawn there, in a strip that a finger finds at the first try: 56 by 100.
        val strip = OpenDisko.row!!.getChildAt(0); strip.measure(0, 0)
        assertEquals(56 to 100, strip.layoutParams.width to strip.layoutParams.height)
        OpenDisko.tuck(false)
    }

    @Test
    fun `at the edge an unsteady touch brings Disko out, a slide along the edge moves the strip, and it never stands in the middle`() {
        synced(onTop = true); inPlay()
        fun edge() { OpenDisko.tuck(true); pass(100); val row = OpenDisko.row!!; row.measure(0, 0); row.layout(0, 0, row.measuredWidth, row.measuredHeight); assertTrue(OpenDisko.said!!.endsWith("|edge")) }
        fun out() = !OpenDisko.said!!.endsWith("|edge")
        val high = app.resources.displayMetrics.heightPixels
        edge(); assertTrue(OpenDisko.windowParams!!.y < 0, "he stands where the handheld's own menu is pulled in")
        // A finger is never still: a little inward, a little along, outward, and straight inward.
        for ((x, y) in listOf(-12f to 0f, -14f to 8f, 8f to 6f, 0f to 18f, -100f to 40f)) { edge(); drag(x, y); assertTrue(out(), "$x, $y") }
        // Android takes a pull for its own gesture and calls the touch off: he comes out all the same. A touch called off that did not pull changes nothing.
        edge(); drag(-20f, 0f, android.view.MotionEvent.ACTION_CANCEL); assertTrue(out()); edge(); drag(0f, 0f, android.view.MotionEvent.ACTION_CANCEL); assertFalse(out())
        // Along the edge the strip goes with the finger, and stays a strip.
        edge(); val from = OpenDisko.windowParams!!.y; drag(0f, -40f); assertFalse(out()); assertEquals((from - 40).coerceAtLeast(-(high - 100) / 2), OpenDisko.windowParams!!.y)
        OpenDisko.tuck(false)
    }

    @Test
    fun `in a game Disko has one Sync button, for this game only, and it is not there where a choice is asked`() {
        val file = synced(onTop = true); inPlay()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
        OpenDisko.press(); pass(300)
        // The status form: the game, how its save stands, and Sync.
        val said = OpenDisko.lines().map { it.text.toString() }
        assertEquals("Game", said[0]); assertTrue(said[1].startsWith("Synced · "), said.toString()); assertEquals("Sync", said[2]); assertEquals(3, said.size, said.toString())
        // The player has just saved, and says so: the save goes without waiting for the app to notice it. The bubble stays.
        val before = server.uploads
        play(file); assertTrue(OpenDisko.tap("Sync"))
        until("the look he was asked for") { server.uploads == before + 1 }
        assertTrue(OpenDisko.isOpen)
        // The arrow of the save that went stays a moment; then he says how it stands.
        Thread.sleep(600); pass(3_000); again()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
        // Where a choice is asked, the choice is the only thing to press: Sync is not there.
        clash(file); again(); if (!OpenDisko.isOpen) OpenDisko.press(); pass(300)
        assertTrue(OpenDisko.lines().none { it.text.toString() == "Sync" }, OpenDisko.lines().map { it.text }.toString())
        assertNull(OpenDisko.bubble!!.foot)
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
        OpenDisko.moving(Engine.RETROARCH, up = true, title = "Game", romId = 5)
        repeat(6) { pass(1_000); Thread.sleep(20) }
        assertEquals(Engine.Light.Kind.UP to "Uploading", shows())
        slow.countDown(); server.trouble = { null }; pass.join(10_000)
        pass(1_000); again()
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
    }

    @Test
    fun `a save that comes is an arrow down`() {
        synced(onTop = true); inPlay()
        OpenDisko.moving(Engine.RETROARCH, up = false, title = "Game", romId = 5); pass(200)
        assertEquals(Engine.Light.Kind.DOWN to "Downloading", shows())
        // One of another game is not said over this one.
        pass(3_000); again(); OpenDisko.moving(Engine.RETROARCH, up = true, title = "Another", romId = 6); pass(200)
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
        // Nor one of another emulator, whatever it is called and whether or not the game is known.
        OpenDisko.moving("gopher64", up = true, title = "Game", romId = 5); pass(200)
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
    }

    @Test
    fun `the arrow is the played game's by its number on the server, whatever its file is called here, and never another game's of that name`() {
        synced(onTop = true); inPlay()
        // The server calls the game otherwise than the file here is called.
        OpenDisko.moving(Engine.RETROARCH, up = true, title = "The Game, as the server has it", romId = 5); pass(200)
        assertEquals(Engine.Light.Kind.UP to "Uploading", shows(), "no arrow for the game being played"); assertEquals("Game", OpenDisko.shows?.title)
        // Another game that has the very same name.
        pass(3_000); again(); OpenDisko.moving(Engine.RETROARCH, up = true, title = "Game", romId = 77); pass(200)
        assertEquals(Engine.Light.Kind.SAFE to "Synced", shows(), "an arrow for another game's save")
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
    fun `where the app may not appear over others, what needs the player is a notification`() {
        val file = synced(onTop = false); Notes.reset(); inPlay()
        assertEquals(0, toasts(), "said although nothing is needed"); assertTrue(notes().none { it.second == "Two different saves" })
        clash(file); again(); again()
        until("the notification") { notes().any { it == "Game" to "Two different saves" } }
        // Nothing is put over the emulator, and nothing is said in a line of Android's own.
        assertEquals(0, toasts()); assertEquals(0, overScreen()); assertNull(OpenDisko.shownOver)
        // An emulator that needs the player is a notification there as well, by its name; it goes once nothing stands in the way.
        engine.store.setText("several:" + Engine.RETROARCH, "/a\n/b"); again()
        until("the emulator's notification") { notes().any { it == "RetroArch" to "Found in 2 folders" } }
        engine.store.setText("several:" + Engine.RETROARCH, ""); again()
        until("it goes") { notes().none { it.first == "RetroArch" } }
    }

    /** The notifications on show, each by its title and its text. */
    private fun notes(): List<Pair<String?, String?>> = app.getSystemService(android.app.NotificationManager::class.java).activeNotifications
        .map { it.notification.extras.getString(android.app.Notification.EXTRA_TITLE) to it.notification.extras.getString(android.app.Notification.EXTRA_TEXT) }

    @Test
    fun `a press on the notification that names the last save that moved opens that game's page`() {
        retroArchOpen()
        // The save of "Game" went up: the notification names it, and a press on it opens the game's page in the emulator whose save it was.
        val page = gamePage(engine.library.flow.value.games.first { it.title == "Game" }.key, Engine.RETROARCH)
        val moved = engine.store.lastMoved!!
        assertEquals("Game" to page, moved.title to moved.route)
        assertEquals(Notes.Note("Game", "Save uploaded", "Pause", page), Notes.last(false, moved))
        val shown = Notes.ongoing(app, engine.store) { android.app.PendingIntent.getBroadcast(app, 0, android.content.Intent(it), android.app.PendingIntent.FLAG_IMMUTABLE) }
        assertEquals(page, org.robolectric.Shadows.shadowOf(shown.contentIntent).savedIntent.getStringExtra("open"))
        // One that arrived leads to its game the same way, and what was kept by an earlier version of the app, without a page, still reads.
        assertEquals(page, Notes.last(false, Moved("Game", 1, true, 5, "Nova", page)).route)
        engine.store.lastMoved = Moved("Game", 1, true, 5, "Nova"); assertEquals(Moved("Game", 1, true, 5, "Nova"), engine.store.lastMoved); assertNull(Notes.last(false, engine.store.lastMoved).route)
        engine.store.lastMoved = moved; assertEquals(moved, engine.store.lastMoved)
        // While everything is paused, and before any save has moved, it names no game: a press opens the app as it was left.
        assertNull(Notes.last(true, moved).route); assertNull(Notes.last(false, null).route)
    }

    @Test
    fun `a save that needs a decision is a notification by its game, unless Disko shows it over its emulator`() {
        val file = synced(onTop = true); Notes.reset(); clash(file)
        // No emulator is open: it does not wait for Disko. The game's name, what the matter is, and no button: a press opens the game's page.
        Notes.decisions(app, engine, engine.snapshot.value.needUser, null)
        val shown = app.getSystemService(android.app.NotificationManager::class.java).activeNotifications.single { it.tag?.startsWith("save:") == true }.notification
        assertEquals("Game" to "Two different saves", shown.extras.getString(android.app.Notification.EXTRA_TITLE) to shown.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertTrue(shown.actions.isNullOrEmpty(), "a button on a decision")
        val opens = org.robolectric.Shadows.shadowOf(shown.contentIntent).savedIntent
        assertEquals(gamePage(engine.library.flow.value.games.first { it.title == "Game" }.key, Engine.RETROARCH), opens.getStringExtra("open"))
        // Silent: its channel makes no sound and does not vibrate.
        app.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel(shown.channelId).let { assertNull(it.sound); assertFalse(it.shouldVibrate()) }
        // Its emulator is opened: Disko has it, red, and it is not a notification as well.
        inPlay(); until("Disko has it") { notes().none { it.second == "Two different saves" } }
        assertEquals(Engine.RETROARCH, OpenDisko.shownOver); assertEquals(DiskoBubbles.Look.NEEDS, OpenDisko.look)
        // The emulator is left and the matter is not answered: it is a notification again.
        OpenDisko.left(app); pass(300); until("it is a notification again") { notes().any { it == "Game" to "Two different saves" } }
        // Answered, it goes when the check after the answer finds nothing left to ask.
        pass(3_000); engine.choose(engine.snapshot.value.needUser.single(), Choice.MINE); engine.sync()
        Notes.decisions(app, engine, engine.snapshot.value.needUser, null)
        assertTrue(notes().none { it.second == "Two different saves" })
    }

    @Test
    fun `the one notification names the last save that moved, and says Paused with Resume while everything is paused`() {
        fun note() = SyncService.notification(app, engine.snapshot.value)
        fun said() = note().let { Triple(it.extras.getString(android.app.Notification.EXTRA_TITLE), it.extras.getString(android.app.Notification.EXTRA_TEXT), it.actions.map { action -> action.title.toString() }) }
        // Before any save has moved: it is there all the same, and says so. Its one button is Pause.
        engine.sync(); assertEquals(Triple("PixelRelay", "No saves synced yet", listOf("Pause")), said())
        // A save went up: the game's name, and "Save uploaded" only now that the server has it.
        val file = synced(onTop = true)
        assertEquals(Triple("Game", "Save uploaded", listOf("Pause")), said())
        // A newer save came down from another device: the same card, naming the device.
        server.names["another"] = "Nova"
        server.hold(5, "pixelrelay@mGBA", "Game.srm", file.readBytes().also { it[0] = (it[0] + 1).toByte() })
        engine.sync(); until("the newer save") { engine.store.lastMoved?.arrived == true }
        assertEquals("Game", said().first); assertTrue(said().second!!.startsWith("Newer save downloaded"), said().toString())
        // While everything is paused: the app's name, "Paused", and Resume in the place of Pause.
        engine.store.pausedAll = true; assertEquals(Triple("PixelRelay", "Paused", listOf("Resume")), said()); engine.store.pausedAll = false
        // Silent and always there.
        assertTrue(note().flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun `turned off in Settings Disko is not shown, and an emulator that needs the player is a notification`() {
        synced(onTop = true); Notes.reset(); roms("Game")
        engine.store.setFlag("openOff", true); engine.store.setText("several:" + Engine.RETROARCH, "/a\n/b")
        Foreground.frontForTest = { retroArchApp }
        OpenDisko.opened(app, engine, InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)); pass(300)
        assertEquals(0, overScreen()); assertNull(OpenDisko.shownOver)
        assertTrue(notes().any { it == "RetroArch" to "Found in 2 folders" }, notes().toString())
        engine.store.setFlag("openOff", false)
    }

    @Test
    fun `Disko's Sync in a game looks at that game alone, and a write of another game is still owed its look`() {
        val game = save(saves, "mGBA/Game.srm", 3); val other = save(saves, "mGBA/Other.srm", 5)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
        until("the first sync") { server.uploads == 2 && !engine.snapshot.value.running }
        val key = engine.library.flow.value.games.first { it.title == "Game" }.key
        // Both games are played on, and the emulator was seen to write: after the look that synced them, and long enough ago to be read.
        Thread.sleep(3_000); play(game); play(other); engine.wrote(Engine.RETROARCH, System.currentTimeMillis() - 2_200)
        val before = server.uploads; val was = statesOf()["Other"]
        engine.syncGame(Engine.RETROARCH, key)
        assertEquals(before + 1, server.uploads, "more than this game's save went up: " + server.asked.takeLast(6))
        assertTrue("rom_id=5&" in server.asked.last { it.startsWith("POST /api/saves?") }, "another game's save went up")
        assertEquals(GameState.SENT, statesOf()["Game"]); assertEquals(was, statesOf()["Other"], "what was last found of the other game does not stand")
        // The other game's write is still owed a look: nothing of this emulator is called synced for it meanwhile (PR-SYNC-5).
        assertTrue(engine.writePending(Engine.RETROARCH), "a look at one game counted as a look at its emulator")
        engine.sync()
        assertEquals(before + 2, server.uploads); assertFalse(engine.writePending(Engine.RETROARCH))
        // A game the server lacks is not looked after: nothing is asked for it.
        val asked = server.asked.size
        engine.syncGame(Engine.RETROARCH, "gba/Nowhere.gba"); assertEquals(asked, server.asked.size)
    }

    @Test
    fun `Disko lists the open emulator's own games only, the newest synced first`() {
        val file = synced(onTop = true)
        // Another game of RetroArch's is saved after it, and a game of another emulator.
        Thread.sleep(20); save(saves, "Snes9x/Third.srm", 9); engine.sync()
        val pokemon = Files.createTempDirectory("pokedaisy").toFile(); save(pokemon, "Other.sav", 5)
        engine.give("pokedaisy", pokemon.path, "PokeDaisy"); engine.sync()
        until("all three are on the server") { server.uploads >= 4 && !engine.snapshot.value.running }
        val retroArch = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        val facts = engine.diskoFacts(retroArch, engine.light(retroArch))
        assertEquals(listOf("Third", "Game"), facts.synced.map { it.name }, "not RetroArch's own saves, the newest first")
        assertTrue(facts.synced.none { it.state })
        assertTrue(engine.diskoFacts(app("pokedaisy", "PokeDaisy"), null).let { (it.synced.map { one -> one.name } + it.needs.map { one -> one.name }).none { name -> name == "Game" || name == "Third" } }, "another emulator's games are listed")
        // Each is named by its file, also where it travels as a package of the app's: then by the file in it, never by the package.
        assertEquals(listOf("Third.srm", "Game.srm"), facts.synced.map { it.file })
        val packed = engine.snapshot.value.statuses.single { it.source == "pokedaisy" }; assertEquals("Other.sav", engine.saveFileOf(packed))
        val rom = engine.romIdOf(packed)!!; val known = engine.saveFiles()
        assertEquals("Other.sav", known[movedKey("pokedaisy", rom)]); assertEquals("Third.srm", known.entries.single { it.value == "Third.srm" }.value)
        val moving = Engine.MovingSave(true, "Other", "Other.prsave", "pokedaisy", rom)
        assertEquals("Save · Other.sav", BottomCards.first(BottomCards.Facts(moving = moving, files = known))!!.file); assertEquals("Save · Other.sav", BottomCards.synced(Engine.Ended(moving, 1), files = known)!!.file)
        assertEquals("Save", BottomCards.first(BottomCards.Facts(moving = moving))!!.file, "a package of the app's is named to the player")
        // One that comes down is called as on the other device: it is named as its file is called here, and not at all while that is not known.
        val down = Engine.MovingSave(false, "Third", "Third (Europe).srm", Engine.RETROARCH, 7)
        assertEquals("Save · Third.srm", BottomCards.first(BottomCards.Facts(moving = down, files = known))!!.file); assertEquals("Save · Third.srm", BottomCards.synced(Engine.Ended(down, 1), files = known)!!.file)
        assertEquals("Save", BottomCards.first(BottomCards.Facts(moving = down))!!.file); assertEquals("Save", BottomCards.synced(Engine.Ended(down, 1))!!.file, "the other device's file is named")
        // The bubble: the emulator's name, the cards, and Sync for everything of this emulator.
        val bubble = DiskoBubbles.bubble(facts)
        assertEquals("RetroArch", bubble.header); assertEquals(listOf("Third", "Game"), bubble.cards.map { it.name }); assertEquals(DiskoBubbles.Foot(null), bubble.foot)
        assertEquals("Save", bubble.cards.first().lines.first().bold); assertTrue(bubble.cards.all { it.opens == null && it.sign == Sign.SYNCED })
        // A save that needs the player stands on top, and is the only card that can be pressed.
        clash(file)
        val asked = DiskoBubbles.bubble(engine.diskoFacts(retroArch, engine.light(retroArch)))
        assertEquals(listOf("Game" to true, "Third" to false), asked.cards.map { it.name to (it.opens != null) }); assertEquals(listOf("Game.srm", "Two different saves"), asked.cards.first().lines.map { it.text })
    }

    @Test
    fun `a package on this device is named by its headers alone as by all of it, and one that is broken has no name`() {
        val bundle = io.github.anakin06labs.pixelrelay.core.SaveBundle; val file = File.createTempFile("package", ".prsave"); val long = "deep/".repeat(20) + "folder/" + "Long name ".repeat(8) + ".sav"
        for (one in listOf(mapOf("roms/Game.sav" to ByteArray(400)), mapOf("Pokémon.sav" to ByteArray(512)), mapOf("A/x.bin" to ByteArray(0), "A/y.bin" to ByteArray(513)), mapOf("ULUS1/DATA.BIN" to ByteArray(3_000), "ULUS2/DATA.BIN" to ByteArray(5)), mapOf(long to ByteArray(1_024)))) {
            val data = bundle.pack(one); file.writeBytes(data); assertNotNull(packedName(file)); assertEquals(packedName(data), packedName(file), one.keys.toString())
        }
        file.writeBytes(bundle.pack(mapOf("Game.sav" to ByteArray(4_000))).copyOf(2_000)); assertNull(packedName(file)); file.writeBytes(ByteArray(3_000) { 7 }); assertNull(packedName(file)); file.delete(); assertNull(packedName(file))
    }

    @Test
    fun `in a game Disko never names another game's save, also while the game is not known`() {
        val file = synced(onTop = true); Thread.sleep(20); save(saves, "Snes9x/Third.srm", 9); engine.sync()
        until("both are on the server") { server.uploads >= 3 && !engine.snapshot.value.running }
        clash(file); roms("Game", "Third")
        val retroArch = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        fun named() = engine.diskoFacts(retroArch, engine.light(retroArch)).let { facts -> facts.synced.map { it.name } + facts.needs.map { it.name } }
        fun said() = DiskoBubbles.bubble(engine.diskoFacts(retroArch, engine.light(retroArch))).let { it.cards.map { card -> card.name } }
        // At its menu, opened where the app could see it: the emulator's saves.
        engine.runOfForTest = { "run 1" }; engine.gamesWatchedFrom = 1_000; engine.ranFromForTest = { 5_000 }
        engine.atOpen(retroArch); assertTrue("Game" in named())
        // Third is started: Game's save, which needs the player, is not spoken of in it.
        engine.play.saved(engine.library.flow.value.games.first { it.title == "Third" }.key, System.currentTimeMillis() + 1)
        assertEquals(emptyList(), named()); assertEquals(listOf("Third"), said())
        // The app was started while the emulator was already running: a game may be on, and which one was not seen.
        engine = Engine.forTest(app); until("the library is read") { !engine.library.flow.value.loading }
        engine.runOfForTest = { "run 2" }; engine.gamesWatchedFrom = 9_000; engine.ranFromForTest = { 5_000 }
        engine.sync(); engine.atOpen(retroArch)
        assertEquals(emptyList(), named(), "another game's save is named in a game that is not known"); assertEquals(emptyList(), said())
        assertTrue(engine.light(retroArch)!!.title == "RetroArch", engine.light(retroArch)!!.title)
        // Closed and opened again it is a new run, seen from its start.
        engine.runOfForTest = { "run 3" }; engine.atOpen(retroArch); assertTrue("Game" in named())
    }

    @Test
    fun `a game RetroArch started from a folder that is not linked is known by its contents, and no other game's save is named while it is not`() {
        synced(onTop = true); Thread.sleep(20); save(saves, "Snes9x/Third.srm", 9); engine.sync()
        until("both are on the server") { server.uploads >= 3 && !engine.snapshot.value.running }
        roms("Game", "Third")
        val retroArch = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        fun facts() = engine.diskoFacts(retroArch, engine.light(retroArch))
        engine.runOfForTest = { "run 1" }; engine.gamesWatchedFrom = 1_000; engine.ranFromForTest = { 5_000 }
        val third = engine.library.flow.value.games.first { it.title == "Third" }
        val apart = Files.createTempDirectory("apart").toFile()
        val list = File(apart, "content_history.lpl").also { RetroArchRecord.listForTest = it }
        fun started(file: File, at: Long = System.currentTimeMillis()) { list.writeText("{\"items\":[{\"path\":\"${file.invariantSeparatorsPath}\",\"core_name\":\"System (mGBA)\"}]}"); list.setLastModified(at) }
        try {
            // A launcher keeps the same file in a folder of its own, under another name.
            val copy = File(apart, "gba/Any name.${File(third.local!!.path).extension}").apply { parentFile.mkdirs(); writeBytes(File(third.local!!.path).readBytes()) }
            // Played from there earlier, RetroArch may run it again now without writing its list anew: no game's save is named.
            started(copy, System.currentTimeMillis() - 3_600_000); engine.atOpen(retroArch); engine.askRetroArch()
            assertNull(engine.playing(Engine.RETROARCH)); assertEquals(emptyList(), facts().synced.map { it.name }, "another game's save is named while the game is not known")
            // Started now: it is Third, by its contents.
            started(copy); engine.askRetroArch()
            assertEquals(third.key, engine.playing(Engine.RETROARCH)); assertFalse(engine.atItsMenu(Engine.RETROARCH)); assertEquals(emptyList(), facts().synced.map { it.name })
            // The same game started again: RetroArch leaves its list as it is, since that game is at its top. Opened from the home screen it is at its menu.
            for ((byAnother, wanted) in listOf(true to third.key, false to null)) {
                engine.howForTest = { Opened.How(byAnother, null) }; engine.runOfForTest = { "again, $byAnother" }; list.setLastModified(System.currentTimeMillis() - 3_600_000)
                engine.atOpen(retroArch, System.currentTimeMillis() + if (byAnother) 100_000 else 200_000); engine.askWhatRuns(); assertNull(engine.playing(Engine.RETROARCH), "named before the list could be written")
                engine.atOpen(retroArch, System.currentTimeMillis() - 9_000); engine.play.saved("gba/none", 0); engine.askWhatRuns()
                if (wanted != null) assertEquals(wanted, engine.playing(Engine.RETROARCH), "the same game started again is not known")
            }
            engine.howForTest = null
            // Another game that is not among the games here: it is not taken for one of them.
            engine.runOfForTest = { "run 2" }; engine.atOpen(retroArch, System.currentTimeMillis() + 10_000)
            val other = File(apart, "gba/Third.gba").apply { writeBytes(ByteArray(777) { 5 }) }
            started(other, System.currentTimeMillis() + 11_000); engine.askRetroArch()
            until("the game from the other folder is known") { engine.playing(Engine.RETROARCH) != null }
            val known = engine.library.flow.value.games.single { it.key == engine.playing(Engine.RETROARCH) }
            assertEquals(other.canonicalPath, File(known.local!!.path).canonicalPath); assertTrue(known.key != third.key); assertEquals(emptyList(), facts().synced.map { it.name })
            assertEquals("Third", engine.light(retroArch)!!.title)
            // The player takes that folder out: it stays out, and he still says which game is played and that its folder is not one of theirs.
            // One that was put there a moment ago, and that the app has not read yet, is known as well.
            val fresh = File(other.parentFile, "Fresh (USA).gba").apply { writeBytes(ByteArray(779) { 7 }) }
            engine.runOfForTest = { "run 2b" }; engine.atOpen(retroArch, System.currentTimeMillis() + 15_000); started(fresh, System.currentTimeMillis() + 16_000); engine.askRetroArch()
            assertEquals("Fresh", engine.light(retroArch)!!.title)
            // The games folder that was taken in is the one its consoles are in.
            assertTrue(engine.library.linkedRoots.any { it.canonicalPath == apart.canonicalPath }, engine.library.linkedRoots.toString())
            engine.library.removeFolder(apart.invariantSeparatorsPath); engine.library.refreshNow()
            val more = File(other.parentFile, "Wanderer (USA).gba").apply { writeBytes(ByteArray(778) { 6 }) }
            engine.runOfForTest = { "run 3" }; engine.atOpen(retroArch, System.currentTimeMillis() + 20_000); started(more, System.currentTimeMillis() + 21_000); engine.askRetroArch()
            assertEquals("Wanderer" to Engine.Light.NOT_IN_GAMES, engine.light(retroArch)!!.let { it.title to it.line }); assertEquals(emptyList(), facts().synced.map { it.name })
            assertEquals(listOf("Wanderer") to "Not in your games folders. Saves won't sync.", DiskoBubbles.bubble(facts()).let { it.cards.map { card -> card.name } to it.note })
            assertTrue(engine.library.linkedRoots.none { other.canonicalPath.startsWith(it.canonicalPath) }, "a folder the player took out came back")
        } finally { RetroArchRecord.listForTest = null }
    }

    @Test
    fun `in every emulator a game that runs is told from the menu before any save is made, and an unknown one is said to be unknown`() {
        synced(onTop = true); roms("Game")
        // The screens each emulator shows, as Android names them: its menu's, and the one it plays on. One screen for both says nothing.
        val screens = mapOf(
            "pokedaisy" to ("com.pokedaisy.app.LibraryActivity" to "com.pokedaisy.app.PokeDaisyActivity"), "peanuts" to ("dev.peanuts.app.MainActivity" to "dev.peanuts.app.GameActivity"),
            "gopher64" to ("io.github.gopher64.gopher64.SlintActivity" to "io.github.gopher64.gopher64.N64Activity"), "melonds" to ("me.magnum.melonds.ui.romlist.RomListActivity" to "me.magnum.melonds.ui.emulator.EmulatorActivity"),
            "azahar" to ("org.citra.citra_emu.ui.main.MainActivity" to "org.citra.citra_emu.activities.EmulationActivity"), "dolphin" to ("org.dolphinemu.dolphinemu.ui.main.TvMainActivity" to "org.dolphinemu.dolphinemu.activities.EmulationActivity"),
            "nethersx2" to ("xyz.aethersx2.android.MainActivity" to "xyz.aethersx2.android.EmulationActivity"), "armsx2" to ("com.armsx2.Main" to "com.armsx2.Main"),
            "ppsspp" to ("org.ppsspp.ppsspp.PpssppActivity" to "org.ppsspp.ppsspp.PpssppActivity"), Engine.RETROARCH to ("com.retroarch.browser.retroactivity.RetroActivityFuture" to "com.retroarch.browser.retroactivity.RetroActivityFuture"),
        )
        // Each is opened after the one before it was played in.
        var clock = System.currentTimeMillis() - 1_000_000
        val oneForBoth = setOf("armsx2", "ppsspp", Engine.RETROARCH)
        assertTrue(Emulators.known.map { it.id }.filter(Emulators::synced).all { it in screens }, "an emulator has no line here: " + (Emulators.known.map { it.id }.filter(Emulators::synced) - screens.keys))
        try {
            for ((id, both) in screens) {
                clock += 60_000; val (menu, game) = both; val app = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", id, null); var screen = menu
                Foreground.screenForTest = { screen }; engine.runOfForTest = { "run of $id" }
                engine.atOpen(app, clock)
                assertFalse(engine.onGameScreen(id), "$id: its menu is taken for a game")
                // It looks through its games there: none of them is being played.
                if (id !in oneForBoth) { engine.play.saved(engine.library.flow.value.games.first { it.title == "Game" }.key, clock + 1_000); assertNull(engine.playing(id), "$id: a game is named at its menu"); assertTrue(engine.atItsMenu(id), "$id: its last saves are not listed at its menu while it looks through its games") }
                screen = game
                assertEquals(id !in oneForBoth, engine.onGameScreen(id), "$id: its game screen")
                if (id !in oneForBoth) assertFalse(engine.atItsMenu(id), "$id: other games' saves may be listed while a game runs")
                // One screen for both: how it was opened says it. From the home screen it is at its menu; by a front end a game was started.
                for (byAnother in listOf(false, true)) {
                    screen = menu; engine.howForTest = { Opened.How(byAnother, null) }; engine.runOfForTest = { "run of $id, $byAnother" }
                    engine.atOpen(app, clock + if (byAnother) 20_000 else 10_000); engine.askWhatRuns()
                    if (id in oneForBoth) { assertEquals(byAnother, engine.onGameScreen(id), "$id opened by another app: $byAnother"); if (byAnother) assertFalse(engine.atItsMenu(id), "$id: other games' saves may be listed while a game runs") }
                }
                // With the file itself in the record, the game is known at once, in every emulator and from any folder.
                val gba = engine.library.flow.value.games.first { it.title == "Game" && it.here }
                if (Emulators.known.first { it.id == id }.plays.let { it.isEmpty() || "gba" in it }) {
                    val copy = File(Files.createTempDirectory("front-end").toFile(), "gba/Another name.gba").apply { parentFile.mkdirs(); writeBytes(File(gba.local!!.path).readBytes()) }
                    screen = game; engine.howForTest = { Opened.How(true, copy.invariantSeparatorsPath) }; engine.runOfForTest = { "run of $id with a file" }; engine.atOpen(app, clock + 30_000); engine.askWhatRuns()
                    assertEquals(gba.key, engine.playing(id), "$id: the game a front end started is not known")
                }
                engine.howForTest = null
            }
            // What he says of it: that he does not know the game, on the card of one, with nothing of any other game.
            val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
            Foreground.screenForTest = { "some.fork.EmulationActivity" }; engine.runOfForTest = { "another run" }; engine.atOpen(app, System.currentTimeMillis() - 15_000)
            assertEquals(Engine.Light.UNKNOWN_GAME to Engine.Light.NOT_KNOWN, engine.light(app)!!.let { it.title to it.line })
            val facts = engine.diskoFacts(app, engine.light(app)); assertEquals(emptyList(), facts.synced.map { it.name })
            assertEquals(listOf("Unknown game") to "I can't tell which game this is.", DiskoBubbles.bubble(facts).let { it.cards.map { card -> card.name } to it.note })
        } finally { Foreground.screenForTest = null; engine.howForTest = null }
    }

    @Test
    fun `a game is said to be unknown only once its screen has stood for some seconds, in every emulator, and until then he says Checking`() {
        synced(onTop = true); val wrong = mutableListOf<String>()
        val screens = mapOf("pokedaisy" to "x.PokeDaisyActivity", "peanuts" to "x.GameActivity", "gopher64" to "x.N64Activity", "melonds" to "x.EmulatorActivity", "azahar" to "x.EmulationActivity", "dolphin" to "x.EmulationActivity", "nethersx2" to "x.EmulationActivity",
            "armsx2" to "com.armsx2.Main", "ppsspp" to "org.ppsspp.ppsspp.PpssppActivity", Engine.RETROARCH to "com.retroarch.browser.retroactivity.RetroActivityFuture"); val one = setOf("armsx2", "ppsspp", Engine.RETROARCH)
        assertEquals(emptyList(), Emulators.known.map { it.id }.filter(Emulators::synced) - screens.keys)
        // Each is set up, and was seen to save.
        engine.presentForTest = { null }; for (id in screens.keys - Engine.RETROARCH) { engine.give(id, folder("of-$id").path, id, byHand = false); engine.store.setFlag("live:$id", true) }; engine.sync()
        try {
            for ((id, screen) in screens) {
                val app = InstalledEmulator(Emulators.known.first { it.id == id }, "app.$id", id, null); Foreground.screenForTest = { screen }; var run = 0
                // Seconds since the emulator was opened, and since its game screen is up: picked from its list after a while, or opened with the game by another app.
                for ((opened, up, unknown) in listOf(Triple(60, 1, false), Triple(60, 5, false), Triple(60, 15, true), Triple(3, 3, false), Triple(15, 15, true))) {
                    val now = System.currentTimeMillis(); if (id in one && opened != up) continue
                    Foreground.screenSinceForTest = { now - up * 1_000L }; engine.howForTest = { Opened.How(opened == up, null) }; val name = "run ${run++} of $id"; engine.runOfForTest = { name }
                    engine.atOpen(app, now - opened * 1_000L); engine.askWhatRuns(); val light = engine.light(app)!!
                    if (unknown && (light.title to light.line) != Engine.Light.UNKNOWN_GAME to Engine.Light.NOT_KNOWN || !unknown && light.line != "Checking") wrong += "$id, opened $opened s ago, its game screen up for $up s: ${light.title}, ${light.line}"
                }
                // One screen for both, opened at its menu: nothing says that a game runs, and none is called unknown.
                if (id in one) { engine.howForTest = { Opened.How(false, null) }; engine.runOfForTest = { "menu of $id" }; engine.atOpen(app, System.currentTimeMillis() - 30_000); engine.askWhatRuns(); if (engine.light(app)!!.title == Engine.Light.UNKNOWN_GAME) wrong += "$id: a game is unknown at its menu" }
            }
        } finally { Foreground.screenForTest = null; Foreground.screenSinceForTest = null; engine.howForTest = null }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `Android's record of how an app was opened tells its menu from a game a front end started, and names the file`() {
        val record = """
              * Recent #0: Task{1 #20 type=standard A=10:com.armsx2}
                baseIntent=Intent { act=android.intent.action.VIEW dat=content://com.android.externalstorage.documents/... flg=0x10000000 cmp=com.armsx2/.MainActivity }
                intent={act=android.intent.action.VIEW dat=content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AROMs%2Fps2/document/1A2B-3C4D%3AROMs%2Fps2%2FBurnout%20Revenge%20(USA%2C%20Canada).iso flg=0x10000000 xflg=0x4 cmp=com.armsx2/.MainActivity}
                intent={act=android.intent.action.MAIN cat=[android.intent.category.LAUNCHER] flg=0x10200000 cmp=org.ppsspp.ppsspp/.PpssppActivity}
                intent={flg=0x10000000 xflg=0x4 cmp=com.retroarch.aarch64/com.retroarch.browser.retroactivity.RetroActivityFuture}
                intent={act=android.intent.action.VIEW dat=file:///storage/emulated/0/Games/A+B%20(USA).gba cmp=com.pokedaisy.app/.LibraryActivity}
                intent={act=android.intent.action.VIEW dat=content://some.front.end/game/7 cmp=org.dolphinemu.dolphinemu/.activities.EmulationActivity}
        """.trimIndent()
        assertEquals(Opened.How(true, "/storage/1A2B-3C4D/ROMs/ps2/Burnout Revenge (USA, Canada).iso"), Opened.how(record, "com.armsx2"))
        assertEquals(Opened.How(false, null), Opened.how(record, "org.ppsspp.ppsspp")); assertEquals(Opened.How(true, null), Opened.how(record, "com.retroarch.aarch64"))
        assertEquals(Opened.How(true, "/storage/emulated/0/Games/A+B (USA).gba"), Opened.how(record, "com.pokedaisy.app")); assertEquals(Opened.How(true, null), Opened.how(record, "org.dolphinemu.dolphinemu"))
        assertNull(Opened.how(record, "com.armsx")); assertNull(Opened.how("", "com.armsx2"))
    }

    @Test
    fun `a games folder nobody named is found and taken in once, its games are known, and the same file in two folders is one game`() {
        val root = Files.createTempDirectory("storage").toFile(); Storage.rootsForTest = listOf(root)
        fun put(path: String, byte: Int, size: Int = 900) = File(root, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(size) { byte.toByte() }) }
        try {
            server.games += FakeServer.Game(61, "gba", "Known"); server.gameData["Known"] = ByteArray(900) { 1 }; server.games += FakeServer.Game(62, "gba", "Apart"); server.gameData["Apart"] = ByteArray(901) { 2 }
            put("ROMs/gba/Known.gba", 1); addGames(File(root, "ROMs").path); engine.library.refreshNow()
            val saves = File(root, "saves").apply { mkdirs() }; engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.sync()
            // A launcher plays from a folder of its own: one game that is known already, and one that is not. Beside it lies what is no games folder.
            put("Launcher/gba/Known.gba", 1); put("Launcher/gba/Apart.gba", 2, 901)
            put("Front end/gamelists/gba/gamelist.xml", 3); put("Front end/downloaded_media/gba/Known.png", 3); put("saves/gba/Known.srm", 3); put("Music/song.mp3", 3); put("Other/gba/notes.txt", 3)
            fun linked() = engine.library.linkedRoots.map { it.name }.toSet()
            engine.lookedForFoldersAt = 0; engine.findGamesFolders(); engine.library.refreshNow()
            assertEquals(setOf("ROMs", "Launcher"), linked())
            assertEquals(1, engine.activity.records().mapNotNull(ActivityRows::of).count { it.kind == ActivityRows.Kind.FOLDER_ADDED && it.name == "Launcher" }, "Activity does not say it, or says it twice")
            until("the contents of all three files were compared with the server's") { engine.sync(); engine.library.flow.value.games.count { it.here && it.rom != null } == 3 }
            assertTrue(engine.library.flow.value.games.filter { it.here }.none(engine.library::missing), "a copy is taken for missing on the server")
            val listed = engine.games(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), null)
            assertEquals(listOf("Apart", "Known"), listed.map { it.title }.sorted(), "the same file in two folders is listed twice, or one is not listed"); assertEquals(900, engine.itemOf(listed.first { it.title == "Known" }, false).bytes)
            // Taken out by the player, it stays out, however often it is looked for.
            engine.library.removeFolder(engine.library.linkedRoots.first { it.name == "Launcher" }.invariantSeparatorsPath); engine.lookedForFoldersAt = 0; engine.findGamesFolders(); assertEquals(setOf("ROMs"), linked())
            // One that Android says any app was given, deeper than the look goes.
            put("a/b/c/Deep/gba/Third.gba", 5); engine.grantsForTest = { listOf(File(root, "a/b/c/Deep").invariantSeparatorsPath) }
            engine.findGamesFolders(); assertEquals(setOf("ROMs", "Deep"), linked())
            // The player named one console's folder only: the others beside it are found, and the one folder over them takes its place.
            put("Whole/gba/Fourth.gba", 6); put("Whole/snes/Fifth.sfc", 7); engine.library.addFolder(File(root, "Whole/gba").invariantSeparatorsPath); engine.library.refreshNow()
            engine.lookedForFoldersAt = 0; engine.findGamesFolders(); engine.library.refreshNow(); assertEquals(setOf("ROMs", "Deep", "Whole"), linked())
            assertEquals(1, engine.library.flow.value.games.count { it.here && it.title == "Fourth" }); assertEquals(1, engine.library.flow.value.games.count { it.here && it.title == "Fifth" })
            assertTrue(File(root, "Launcher/gba/Apart.gba").isFile && File(root, "Launcher/gba/Known.gba").isFile, "something in the folder was changed")
        } finally { Storage.rootsForTest = null; engine.grantsForTest = null }
    }

    @Test
    fun `a game handed to an emulator that opens its game screen itself is named, and never one of an earlier start`() {
        val own = "com.pokedaisy.app"
        fun task(at: Int, id: Int, by: String, intent: String, active: Long) = "  * Recent #$at: Task{a$id #$id type=standard}\n    userId=0 mCallingUid=1 mUserSetupComplete=true mCallingPackage=$by mCallingFeatureId=null\n    intent={$intent}\n    lastActiveTime=$active (inactive for 3s)\n"
        fun handed(at: Int, active: Long) = task(at, 912, "app.front", "act=android.intent.action.VIEW dat=content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AROMs/document/1A2B-3C4D%3AROMs%2Fgba%2FApart%20(USA)%20(En%2CFr).zip typ=application/zip flg=0x10800083 cmp=$own/.LaunchActivity clip={text/uri-list}", active)
        fun screen(at: Int, active: Long, by: String = own) = task(at, 913, by, "flg=0x10000000 cmp=$own/.PokeDaisyActivity", active)
        val file = "/storage/1A2B-3C4D/ROMs/gba/Apart (USA) (En,Fr).zip"
        // Handed the game by a front end, it opens a screen of its own for it, on the second display.
        assertEquals(Opened.How(true, file), Opened.how(screen(0, 100_900) + task(1, 5, "x", "cmp=app.front/.MainActivity", 90_000) + handed(2, 100_000), own))
        assertEquals(Opened.How(true, file), Opened.how(handed(0, 100_000), own))
        // Opened at its menu since: the older one says nothing.
        val menu = task(0, 914, "com.android.launcher", "act=android.intent.action.MAIN cat=[android.intent.category.LAUNCHER] flg=0x10000000 cmp=$own/.MainActivity", 200_000)
        assertEquals(Opened.How(false, null), Opened.how(menu + handed(1, 100_000), own)); assertEquals(null, Opened.how(screen(0, 201_000) + menu + handed(2, 200_500), own)!!.file)
        // A game picked in the emulator itself much later, with the older task still in the list; one whose times are not told; one another app opened.
        assertEquals(null, Opened.how(screen(0, 400_000) + handed(1, 100_000), own)!!.file)
        assertEquals(null, Opened.how((screen(0, 100_900) + handed(1, 100_000)).lines().filter { "lastActive" !in it }.joinToString("\n"), own)!!.file)
        assertEquals(null, Opened.how(screen(0, 100_900, by = "app.other") + handed(1, 100_000), own)!!.file)
    }

    @Test
    fun `Disko's first answer has the emulator's logo, before the server is asked`() {
        synced(onTop = true)
        val icon = with(android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)) { asImageBitmap() }
        val gopher = InstalledEmulator(Emulators.known.first { it.id == "gopher64" }, "app.gopher64", "Gopher64", icon)
        assertFalse(OpenDisko.has("emulator:gopher64"))
        val asked = server.asked.size
        assertNotNull(OpenDisko.factsOf(engine, gopher, Engine.Light(Engine.Light.Kind.WAITING, "Gopher64", "Checking the server", Engine.Light.Say.CHECKING), ask = false))
        assertTrue(OpenDisko.has("emulator:gopher64"), "the logo waits for the server"); assertEquals(asked, server.asked.size, "the server was asked for it")
    }

    @Test
    fun `a save state made in a game that was started unseen says which game it is, and one that came from the server does not`() {
        synced(onTop = true); Thread.sleep(20); save(saves, "Snes9x/Third.srm", 9); engine.sync()
        until("both are on the server") { server.uploads >= 3 && !engine.snapshot.value.running }
        roms("Game", "Third")
        val retroArch = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)
        Foreground.frontForTest = { retroArchApp }
        try {
            engine.runOfForTest = { "run 1" }; engine.atOpen(retroArch, System.currentTimeMillis() - 5_000)
            val third = engine.library.flow.value.games.first { it.title == "Third" }
            fun state(outcome: io.github.anakin06labs.pixelrelay.core.StateOutcome, at: Long) = io.github.anakin06labs.pixelrelay.core.StateStatus(third.rom?.id, "Third", "gba", "1", "mGBA/Third.state1", outcome, "", 9, at, true, game = third.local!!.path)
            engine.statesInPlay(listOf(state(io.github.anakin06labs.pixelrelay.core.StateOutcome.RECEIVED, System.currentTimeMillis()))); assertNull(engine.playing(Engine.RETROARCH), "a state that arrived was taken for one that was made")
            engine.statesInPlay(listOf(state(io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT, 1_000))); assertNull(engine.playing(Engine.RETROARCH), "a state of an earlier day was taken for one made now")
            engine.statesInPlay(listOf(state(io.github.anakin06labs.pixelrelay.core.StateOutcome.SENT, System.currentTimeMillis())))
            assertEquals(third.key, engine.playing(Engine.RETROARCH))
        } finally { Foreground.frontForTest = null }
    }

    @Test
    fun `a games folder the user gave an emulator is a games folder here too, once`() {
        until("the start is over") { !engine.library.flow.value.loading }
        roms("Game")
        val apart = Files.createTempDirectory("apart").toFile(); File(apart, "Handheld games/Solo.nds").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 1 }) }
        val given = File(apart, "Handheld games").invariantSeparatorsPath; val empty = File(apart, "Empty").apply { mkdirs() }.invariantSeparatorsPath
        // Its saves and BIOS folders are given to it in the same picker, and may be named after the system and hold files that end as games do.
        val others = listOf("saves/nds", "BIOS/nds").map { File(apart, "$it/bios.nds").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { 2 }) }.parentFile.invariantSeparatorsPath }
        Engine.installedForTest = { listOf(app("melonds", "melonDS")) }
        try {
            engine.grantsForTest = { listOf(given, empty) + others }
            engine.sync(); until("its games are listed") { engine.library.flow.value.games.any { it.title == "Solo" && it.here } }
            assertTrue(engine.library.linkedRoots.none { it.name == "Empty" }, "a folder with no games was linked")
            assertEquals(emptyList(), engine.library.linkedRoots.map { it.invariantSeparatorsPath }.filter { it in others }, "a saves or BIOS folder is a games folder")
            assertTrue(engine.library.flow.value.games.any { it.title == "Game" && it.here }, "the folder that was linked before is gone")
            // Taken out by the user, it stays out.
            engine.library.removeFolder(given); assertTrue(engine.library.linkedRoots.none { it.name == "Handheld games" }); repeat(2) { engine.sync() }
            assertTrue(engine.library.linkedRoots.none { it.name == "Handheld games" }, "a folder the user removed came back")
            // A game may be started from there unseen: over that emulator no game is named that is not known to be the one played.
            assertFalse(engine.atItsMenu("melonds"), "another game's save may be named in a game of a folder that is not linked")
        } finally { engine.grantsForTest = null }
    }

    @Test
    fun `with no game known Disko lists the last saves synced, and a card that needs the player opens its choice in the same bubble`() {
        val file = synced(onTop = true); roms("Game")
        Foreground.frontForTest = { retroArchApp }
        OpenDisko.opened(app, engine, InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null)); pass(300)
        assertNull(OpenDisko.shows!!.game); assertEquals(DiskoBubbles.Look.RESTING, OpenDisko.look)
        OpenDisko.press(); pass(100)
        val said = OpenDisko.lines().map { it.text.toString() }
        assertEquals(listOf("RetroArch", "Game"), said.take(2)); assertTrue(said[2].startsWith("Save · "), said.toString()); assertEquals("Sync", said.last())
        // A synced card is complete in itself: a tap on it does nothing.
        assertFalse(OpenDisko.tap("Game")); assertTrue(OpenDisko.isOpen)
        // A save needs the player: red, and its card on top is the only one to press. One press, two views, in the same bubble.
        clash(file); again()
        assertEquals(DiskoBubbles.Look.NEEDS, OpenDisko.look); assertTrue(OpenDisko.isOpen)
        assertEquals(listOf("RetroArch", "Game", "Game.srm", "Two different saves", "Sync"), OpenDisko.lines().map { it.text.toString() })
        assertTrue(OpenDisko.tap("Game")); pass(100)
        val choice = OpenDisko.lines().map { it.text.toString() }
        assertEquals(listOf("RetroArch", "Game", "Game.srm", "Two different saves", "Pick the one to play. Both are kept."), choice.take(5)); assertTrue(choice.none { it == "Sync" }, choice.toString())
        assertTrue(OpenDisko.bubble!!.back)
        // Back, the header's icon, returns to the list.
        assertTrue(OpenDisko.tap("Back")); pass(100)
        assertEquals("Sync", OpenDisko.lines().last().text.toString()); assertFalse(OpenDisko.bubble!!.back)
    }

    @Test
    fun `a save that was picked is on its way at once at every place, without the whole list of games, and nothing stays so once the pick is over`() {
        val file = synced(onTop = true); inPlay(); clash(file); again()
        val status = engine.snapshot.value.needUser.single(); val app = RuntimeEnvironment.getApplication()
        fun red() = listOf(engine.toDecide().isNotEmpty(), engine.cardFacts(app).decisions.isNotEmpty(), engine.snapshot.value.statuses.first { it.key == status.key && it.source == status.source }.let(engine::standOf)?.stand == io.github.anakin06labs.pixelrelay.core.Stand.NEEDS, engine.light(raHere)?.kind == Engine.Light.Kind.NEEDS)
        assertEquals(listOf(true, true, true, true), red())
        val there = java.util.concurrent.CountDownLatch(1); val goOn = java.util.concurrent.CountDownLatch(1); var told = 0; server.asked.clear()
        server.trouble = { asked -> if (asked.startsWith("POST /api/saves")) { there.countDown(); goOn.await(30, java.util.concurrent.TimeUnit.SECONDS) }; null }
        val pick = kotlin.concurrent.thread { engine.choose(status, Choice.MINE) { told++ } }
        try {
            assertTrue(there.await(20, java.util.concurrent.TimeUnit.SECONDS), "it never went up"); assertEquals(1, told)
            assertEquals(listOf(false, false, false, false), red()); assertEquals(io.github.anakin06labs.pixelrelay.core.Because.UPLOADING, engine.standOf(status)?.because); assertEquals(Engine.Light.Say.MOVING, engine.light(raHere)?.say)
            assertTrue(server.asked.none { "/api/roms?" in it }, "every game was listed for one save: " + server.asked)
        } finally { goOn.countDown(); pick.join(20_000) }
        assertFalse(engine.decided(status)); assertEquals(listOf(false, false, false, false), red()); assertEquals(status.game, engine.snapshot.value.statuses.first { it.key == status.key && it.source == status.source }.game, "the save lost its game"); assertTrue(server.saves.last().data.contentEquals(file.readBytes()))
        // A pick that ends with an error is over as well: how the save stands is what the engine knows of it.
        server.trouble = { null }; kotlin.test.assertFailsWith<IllegalStateException> { engine.deciding(status, true, {}) { error("x") } }; assertFalse(engine.decided(status))
    }

    @Test
    fun `the server's save picked while the emulator is open is put in place once it is closed, and not asked about again`() {
        val file = synced(onTop = true); inPlay(); clash(file); again()
        val status = engine.snapshot.value.statuses.first { it.state == GameState.CONFLICT }; val mine = file.readBytes(); val sent = server.uploads
        engine.choose(status, Choice.THEIRS)
        assertTrue(mine.contentEquals(file.readBytes()), "put under the open emulator"); engine.sync()
        assertEquals(GameState.WAITING_FOR_EMULATOR, engine.snapshot.value.statuses.first { it.key == status.key }.state, "asked again, or gone up")
        Foreground.frontForTest = { "launcher" }; engine.closedAt = System.currentTimeMillis(); engine.sync()
        assertEquals(GameState.RECEIVED, engine.snapshot.value.statuses.first { it.key == status.key }.state); assertFalse(mine.contentEquals(file.readBytes())); assertEquals(sent, server.uploads)
        // The one that made way is kept, and another save made after the pick is asked about as ever.
        assertTrue(engine.ledger.record(status.key)!!.versions.any { it.hash == io.github.anakin06labs.pixelrelay.core.BackupLedger.sha256(mine) }); assertNull(engine.ledger.record(status.key)!!.picked)
    }

    @Test
    fun `over its own list an emulator with a save that waits for the player is not called synced`() {
        val file = synced(onTop = true); clash(file); engine.sync()
        val app = InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, retroArchApp, "RetroArch", null); Foreground.frontForTest = { retroArchApp }; engine.play.clear(); engine.atOpen(app)
        assertNull(engine.playing(Engine.RETROARCH)); assertTrue(engine.atItsMenu(Engine.RETROARCH)); assertEquals(Engine.Light.Kind.NEEDS, engine.light(app)!!.kind, engine.light(app)!!.line)
    }

    @Test
    fun `a tap on a tile picks that save, the bubble closes, and nothing is overwritten before the pick`() {
        val file = synced(onTop = true); inPlay(); clash(file); again()
        val mine = file.readBytes(); val uploads = server.uploads
        OpenDisko.press(); pass(100)
        val tiles = OpenDisko.bubble!!.tiles
        assertEquals(listOf(Choice.MINE, Choice.THEIRS), tiles.map { it.choice }); assertTrue(tiles.all { it.button == null }, "a tile has a button")
        assertTrue(tiles.first().second.startsWith(THIS_DEVICE) && !tiles.last().second.startsWith(THIS_DEVICE), tiles.toString())
        // Until a tile is tapped nothing moves: the save here and the one on the server are as they were.
        assertContentEquals(mine, file.readBytes()); assertEquals(uploads, server.uploads)
        assertTrue(OpenDisko.tap(tiles.first().time), "the tile of this device cannot be tapped")
        assertFalse(OpenDisko.isOpen)
        until("the picked save goes up") { server.uploads == uploads + 1 && engine.snapshot.value.needUser.isEmpty() }
        assertContentEquals(mine, file.readBytes())
        Thread.sleep(500); pass(300); again()
        assertTrue(OpenDisko.look != DiskoBubbles.Look.NEEDS, "red after the answer: " + OpenDisko.look)
    }

    /** The strip Disko is at the edge, as it is said to a screen reader: the step it shows. */
    private fun strip() = OpenDisko.row!!.getChildAt(0).contentDescription?.toString()
    private fun words() = OpenDisko.lines().map { it.text.toString() }

    @Test
    fun `from the moment a save is found until it is synced Disko shows it, at the edge as well`() {
        val file = synced(onTop = true); inPlay(); engine.alwaysPeek = true; engine.peek(Engine.RETROARCH)
        // The emulator touched its folder and wrote no save: he has nothing to show.
        engine.wrote(Engine.RETROARCH, System.currentTimeMillis()); again()
        assertEquals("RESTING", OpenDisko.look?.name); Thread.sleep(engine.afterWriteMillis(emulatorId = Engine.RETROARCH) + 200); engine.sync(); pass(300); again()
        // It wrote one: shown before anything has left the device, and until it is there.
        OpenDisko.tuck(true)
        play(file); assertTrue(engine.peek(Engine.RETROARCH)); again()
        assertEquals("FOUND", OpenDisko.look?.name); assertEquals("Save found", strip()); assertEquals(Engine.Light.Kind.WAITING to "Save found", shows())
        engine.sync(); pass(200)
        assertEquals("UP", OpenDisko.look?.name); assertEquals("Uploading", strip())
        pass(3_000); again()
        assertEquals("DONE", OpenDisko.look?.name); assertEquals("Synced", strip())
        pass(3_100); assertEquals("RESTING", OpenDisko.look?.name)
        OpenDisko.tuck(false)
    }

    @Test
    fun `a file an emulator writes is a save that is found only where that emulator keeps its saves`() {
        val root = Files.createTempDirectory("all").toFile()
        for ((id, save, other) in listOf(
            Triple(Engine.RETROARCH, "mGBA/Game.srm", "mGBA/shader.cfg"), Triple("melonds", "Game.sav", "firmware.bin"), Triple("pokedaisy", "Game.srm", "settings.json"),
            Triple("ppsspp", "ULUS10025SAVE000/DATA.BIN", "ppsspp.ini"), Triple("nethersx2", "Mcd001.ps2", "log.txt"),
        )) {
            val home = File(root, id); for (path in listOf(save, other)) File(home, path).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(300) { 3 }) }
            engine.give(id, home.path, id)
            assertTrue(engine.found(id, File(home, save)), "$id: $save is not seen to be a save")
            assertFalse(engine.found(id, File(home, other)), "$id: $other is taken for a save")
        }
        // Written while the game runs, it is on Disko at once: no look has been made.
        val file = synced(onTop = true); inPlay()
        assertTrue(engine.found(Engine.RETROARCH, file)); OpenDisko.found(app, engine, Engine.RETROARCH); pass(50); Thread.sleep(400); pass(100)
        assertEquals("FOUND", OpenDisko.look?.name)
    }

    @Test
    fun `a press on Sync is answered at once, and he is at work until the look is over`() {
        synced(onTop = true); inPlay(); OpenDisko.press(); pass(100)
        val go = java.util.concurrent.CountDownLatch(1)
        server.trouble = { go.await(20, java.util.concurrent.TimeUnit.SECONDS); null }
        assertTrue(OpenDisko.tap("Sync"))
        // Nothing has come back from the server, and nothing was waited for.
        assertEquals("FOUND", OpenDisko.look?.name); assertTrue("Checking" in words(), words().toString()); assertTrue("Sync" !in words(), "Sync can be pressed again: ${words()}")
        // What is known meanwhile does not take the answer back.
        again(); assertEquals("FOUND", OpenDisko.look?.name); assertTrue("Checking" in words() && "Sync" !in words(), words().toString())
        go.countDown(); server.trouble = { null }
        until("the look is over") { pass(50); "Sync" in words() }
        assertEquals("DONE", OpenDisko.look?.name); assertTrue(words().any { it.startsWith("Synced") }, words().toString())
        OpenDisko.pressElsewhere(); pass(3_100); assertEquals("RESTING", OpenDisko.look?.name)
    }

    @Test
    fun `a running game that is missing on the server is said on Disko, and is the usual one once the server has it`() {
        synced(onTop = true); File(saves, "mGBA/Only here.srm").writeBytes(ByteArray(400) { 7 }); inPlay()
        roms("Game", "Only here"); started("Only here"); again()
        assertEquals("MISSING", OpenDisko.look?.name); assertFalse(OpenDisko.isOpen, "he opened by himself")
        OpenDisko.tuck(true); assertEquals("Not on server", strip()); OpenDisko.tuck(false)
        // Pressed: that game, its console, and that its saves do not sync. No other game, no Sync, nothing to press.
        OpenDisko.press(); pass(100)
        assertEquals(listOf("Only here", "Game Boy Advance", "Not on your server. Saves won't sync."), words())
        // A save it writes is not shown as one that is found or synced.
        engine.wrote(Engine.RETROARCH); engine.sync(); again(); assertEquals("MISSING", OpenDisko.look?.name)
        OpenDisko.pressElsewhere()
        server.games += FakeServer.Game(77, "gba", "Only here"); engine.library.refreshNow(); Thread.sleep(engine.afterWriteMillis(emulatorId = Engine.RETROARCH) + 200); engine.sync(); pass(3_000); again()
        assertTrue(OpenDisko.look?.name != "MISSING", "still called missing"); OpenDisko.press(); pass(100)
        assertTrue("Sync" in words(), words().toString())
    }

    @Test
    fun `a DS game that melonDS starts from its own copy is told by its save being opened, and not by the app's own reading of it`() {
        save(games, "nds/Fourth.sav", 9); addGames(games.path); engine.library.refreshNow(); melonDsHere(); engine.store.setText("src:melonds", "${games.path}/nds"); engine.store.setChosen("melonds", true)
        val told = engine.savesThatTell().entries.single { File(it.key).name == "Fourth.sav" }; assertEquals("nds/Fourth.nds", told.value)
        val at = System.currentTimeMillis() - 5_000; engine.atOpen(app("melonds", "melonDS"), at - 1_000); engine.play.clear(); assertNull(engine.playing("melonds"))
        io.github.anakin06labs.pixelrelay.core.FileTree(File(told.key).parentFile).read("Fourth.sav"); engine.gameFile(told.value, told.key, opened = true); engine.gameFile(told.value, told.key, opened = false); assertNull(engine.playing("melonds"))
        // Equal events in a row are told once: a second letting go of what the app itself had open is its own as well.
        engine.gameFile(told.value, told.key, opened = false); assertNull(engine.playing("melonds"))
        engine.gameFile(told.value, told.key, opened = true, at = at + 2_500); engine.gameFile(told.value, told.key, opened = false, at = at + 2_540)
        assertEquals("nds/Fourth.nds", engine.playing("melonds"))
    }

    @Test
    fun `a file of a system PokeDaisy only looks through is not called the game being played, and no other game is spoken of`() {
        server.games += FakeServer.Game(31, "gba", "Leaf"); File(games, "gba").mkdirs(); File(games, "gba/Leaf.gba").writeBytes(contents("Leaf")); File(games, "3ds").mkdirs(); File(games, "3ds/Other.3ds").writeBytes(ByteArray(900) { 5 })
        addGames(games.path); engine.library.refreshNow(); engine.sync()
        val daisy = app("pokedaisy", "PokeDaisy"); Engine.installedForTest = { listOf(daisy) }; Foreground.frontForTest = { daisy.packageName }; val at = System.currentTimeMillis() - 5_000; engine.atOpen(daisy, at - 1_000)
        assertTrue(engine.atItsMenu("pokedaisy"))
        engine.play.opened("3ds/Other.3ds", at); engine.play.closed("3ds/Other.3ds", at + 100)
        assertNull(engine.playing("pokedaisy")); assertFalse(engine.atItsMenu("pokedaisy"), "other games' saves are listed while one may be played")
        engine.play.opened("gba/Leaf.gba", at + 2_000); engine.play.closed("gba/Leaf.gba", at + 2_100)
        assertEquals("gba/Leaf.gba", engine.playing("pokedaisy"))
        // Its library goes on being looked through while the game runs, one file after another: the game stands all the same.
        engine.play.clear(); engine.play.opened("gba/Leaf.gba", at + 1_000); engine.play.closed("gba/Leaf.gba", at + 1_050)
        for (n in 0..8) { engine.play.opened("3ds/Other.3ds", at + 500 + n * 400); engine.play.closed("3ds/Other.3ds", at + 600 + n * 400) }
        assertEquals("gba/Leaf.gba", engine.playing("pokedaisy")); assertFalse(engine.atItsMenu("pokedaisy"))
    }

    @Test
    fun `a game is not called missing while the server's games are not known`() {
        val app = retroArchOpen(); roms("Game", "Only here"); Foreground.frontForTest = { retroArchApp }; engine.atOpen(app); started("Only here")
        assertEquals("gba/Only here.gba", engine.light(app)!!.game)
        // The server was never asked for its games, and is out of reach: he speaks of this game all the same, and does not call it missing or synced.
        File(this.app.filesDir, "roms.json").delete(); server.down = true; engine.library.refreshNow()
        val light = engine.light(app)!!; assertEquals("gba/Only here.gba", light.game); assertFalse(light.missing); assertTrue(light.kind != Engine.Light.Kind.SAFE, light.line)
    }

    private fun png() = java.io.ByteArrayOutputStream().also { android.graphics.Bitmap.createBitmap(30, 40, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    private fun covers(): Int {
        fun count(view: android.view.View): Int = if (view is android.widget.ImageView) 1 else (view as? android.view.ViewGroup)?.let { group -> (0 until group.childCount).sumOf { count(group.getChildAt(it)) } } ?: 0
        return count(OpenDisko.row!!)
    }

    @Test
    fun `a cover the server has got since is shown, in Disko's bubble too, without the app starting again`() {
        synced(onTop = true); inPlay(); OpenDisko.press(); again()
        assertEquals(0, covers())
        server.games.first { it.id == 5L }.cover = png(); engine.library.refreshNow()
        assertNotNull(engine.library.flow.value.games.first { it.title == "Game" }.rom!!.cover)
        // It is fetched beside the screen, and shown as soon as it is here.
        until("the cover is in the bubble") { again(); covers() > 0 }
        assertEquals(1, covers(), "the cover is on the server and the bubble has none")
    }

    @Test
    fun `a save made while the server is out of reach has a mark from the moment it is made until it is on the server, and nothing else has one`() {
        val file = synced(onTop = true); inPlay(); assertEquals(DiskoBubbles.Look.RESTING, OpenDisko.look)
        server.down = true; engine.syncAsked(); again(); assertEquals("Server cannot be reached", shows()?.second); assertEquals(DiskoBubbles.Look.RESTING, OpenDisko.look, "a mark with every save on the server: nothing waits")
        // As it was on the handheld: the network is gone already, and the player saves.
        play(file); file.setLastModified(System.currentTimeMillis()); engine.wrote(Engine.RETROARCH); engine.found(Engine.RETROARCH, file); again()
        assertEquals(DiskoBubbles.Look.MISSING, OpenDisko.look, "the save just made waits, and nothing shows it: ${shows()}"); assertEquals(listOf("Not synced · Server not reached"), OpenDisko.bubble!!.cards.single().lines.map { it.text })
        // Looks that reach nobody, a minute, his bubble opened and closed: it still waits.
        repeat(2) { engine.syncAsked(); again(); assertEquals(DiskoBubbles.Look.MISSING, OpenDisko.look, "gone after a look that reached nobody: ${shows()}") }; pass(60_000); again(); assertEquals(DiskoBubbles.Look.MISSING, OpenDisko.look)
        val sent = server.uploads; server.down = false; Thread.sleep(1_200); engine.syncAsked(); until("it is on the server") { again(); server.uploads == sent + 1 && shows()?.second == "Synced" }
        pass(4_000); again(); assertEquals(DiskoBubbles.Look.RESTING, OpenDisko.look)
    }

    @Test
    fun `the tick is shown for three seconds once a save arrived, and then he rests`() {
        val file = synced(onTop = true); inPlay()
        play(file); engine.sync(); pass(200)
        assertEquals(DiskoBubbles.Look.UP, OpenDisko.look)
        // With the save moving the bar stands in the place of Sync.
        assertTrue(OpenDisko.bubble!!.bar); assertNull(OpenDisko.bubble!!.foot)
        pass(3_000); again()
        assertEquals(DiskoBubbles.Look.DONE, OpenDisko.look); assertEquals(Engine.Light.Kind.SAFE to "Synced", shows())
        pass(3_100)
        assertEquals(DiskoBubbles.Look.RESTING, OpenDisko.look)
    }

    // ---- PR-SCREEN-3 ----

    @Test
    fun `with the SD card out, and after a restart before Wi-Fi was on, Disko stays gray, says what the saves wait for, and asks for no folder`() {
        val here = app("ppsspp", "PPSSPP"); Engine.installedForTest = { listOf(here) }; engine.pairedForTest = true; engine.unlockedForTest = true
        try {
            for ((folder, shut, then) in listOf(Triple("/storage/1A2B-3C4D/PSP/SAVEDATA", false, "SD card not found"), Triple("/storage/emulated/0/Android/data/org.ppsspp.ppsspp/files/PSP/SAVEDATA", true, "Turn Wi-Fi on once"))) {
                sinceLast(RuntimeEnvironment.getApplication(), restarted = true, wifi = false)
                engine.give("ppsspp", folder, "PPSSPP"); engine.store.setFlag("look:ppsspp", false); engine.store.setFlag("live:ppsspp", true); engine.sync(); ProtectedAccess.shut = shut
                Foreground.frontForTest = { here.packageName }; engine.atOpen(here)
                val facts = engine.diskoFacts(here, engine.light(here), ask = false); val bubble = DiskoBubbles.bubble(facts)
                assertNull(facts.emulator.matter, then); assertNull(bubble.button, then); assertEquals(DiskoBubbles.Look.RESTING, DiskoBubbles.look(facts), then)
                assertTrue("Not synced · $then" in (bubble.cards.flatMap { card -> card.lines.map { it.text } } + bubble.note), "$bubble")
            }
            // A restart is named only where both are so: started again since a connection last opened, and not on Wi-Fi. Else no connection opens for another
            // reason: the folder is the right one all the same, it is said in gray, and none is asked for.
            for ((restarted, wifi) in listOf(false to false, true to true, false to true)) { sinceLast(RuntimeEnvironment.getApplication(), restarted, wifi); 
                val how = "restarted $restarted, on Wi-Fi $wifi"; assertEquals(EmulatorSettings.Need.SHUT, engine.needOf("ppsspp")?.need, how)
                val facts = engine.cardFacts(RuntimeEnvironment.getApplication()); assertTrue(facts.choose.isEmpty(), how); val card = BottomCards.first(facts, "ppsspp")!!
                assertEquals(listOf("PPSSPP", "Saves cannot be reached", "Not synced", "", null, Sign.WAITING), listOf(card.name, card.file, card.first, card.second, card.button, card.sign), how)
                HomePage.cards(engine.tiles(), listOf("ppsspp")).single().let { assertEquals(Sign.WAITING to "Not synced", it.sign to it.said, how) }
                assertEquals(listOf("Cannot be reached", Sign.WAITING, null), EmulatorSettings.rows(engine.settingsFacts(RuntimeEnvironment.getApplication(), engine.snapshot.value, here)).single { it.id == "saves" }.let { listOf(it.under, it.sign, it.button) }, how)
                val disko = engine.diskoFacts(here, engine.light(here), ask = false); assertNull(disko.emulator.matter, how); assertNull(DiskoBubbles.bubble(disko).button, how); assertEquals(DiskoBubbles.Look.RESTING, DiskoBubbles.look(disko), how)
            }
            sinceLast(RuntimeEnvironment.getApplication(), restarted = true, wifi = false); assertEquals(EmulatorSettings.Need.RESTARTED, engine.needOf("ppsspp")?.need)
        } finally { ProtectedAccess.shut = false; engine.pairedForTest = null }
    }

    @Test
    fun `an emulator whose folder cannot be reached is not called synced anywhere, and is again once it is back`() {
        val away = { folder: File -> File(folder.path + ".out").also { assertTrue(folder.renameTo(it)) } }
        // One whose saves are files, one with memory cards, and RetroArch: whatever the emulator, the same is said.
        for (id in listOf("ppsspp", "nethersx2", Engine.RETROARCH)) {
            val folder = Files.createTempDirectory(id).toFile(); val name = Emulators.nameOf(id); val here = app(id, name)
            Engine.installedForTest = { listOf(here) }
            engine.store.chosenIds().forEach { engine.store.undecide(it) }
            engine.give(id, folder.path, name); engine.store.setFlag("look:$id", false); engine.store.setFlag("live:$id", true); engine.sync()
            assertEquals(Engine.Mark.SYNCED, engine.tiles().single().mark, id + engine.tiles() + soFar())
            val out = away(folder); engine.sync()
            engine.tiles().single().let { tile ->
                assertNull(tile.mark, "$id keeps its mark"); assertTrue(tile.dimmed); assertEquals("Saves cannot be reached", tile.words)
                assertEquals(EmulatorSettings.Need.UNREACHABLE, engine.needOf(id)?.need)
            }
            assertFalse(engine.allInSync(id)); assertEquals(Engine.Light.Kind.WAITING to "Saves cannot be reached", engine.atOpen(here)!!.let { it.kind to it.line })
            assertTrue(out.renameTo(folder)); engine.sync(); assertEquals(Engine.Mark.SYNCED, engine.tiles().single().mark, id)
        }
    }

    // ---- PR-SAFE-5 ----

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

    // ---- PR-SAFE-1, PR-SAFE-2: the emulator saves while a newer save is on its way into its place ----

    private fun answer(code: Int, body: String = "{}") = HttpResponse(code, body.toByteArray())
    /** The emulator writes [file] at the moment the server hands over a save. */
    private fun playedAsItArrives(file: File, seed: Int): ByteArray {
        val mine = ByteArray(400) { (it * seed % 250 + 1).toByte() }; var once = true
        server.trouble = { if (once && Regex("GET /api/saves/\\d+/content.*").matches(it)) { once = false; file.writeBytes(mine) }; null }
        return mine
    }

    @Test
    fun `a save the emulator makes while a newer one arrives is left as it is, and the user chooses`() {
        val ds = three()[2]; val first = server.saves.single { it.romId == 8L }; val slot = first.slot
        val theirs = io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(first.data).mapValues { (_, bytes) -> bytes.copyOf().also { it[9] = 99 } })
        server.hold(8, slot, first.fileName, theirs); val mine = playedAsItArrives(ds, 11); val sent = server.uploads
        engine.sync(); assertContentEquals(mine, ds.readBytes()); assertEquals(GameState.WRITING, statesOf()["Fourth"])
        settled(ds.parentFile); assertEquals(GameState.CONFLICT, statesOf()["Fourth"]); assertContentEquals(mine, ds.readBytes()); assertEquals(sent, server.uploads)
        // The same at the moment the user has chosen the server's.
        val again = playedAsItArrives(ds, 13); val key = engine.snapshot.value.statuses.single { it.title == "Fourth" }.let { it.source to it.key }
        assertEquals(GameState.FAILED, engine.decide(key.first, key.second) { runner, root -> runner.takeTheirs(key.second, root) }?.state)
        assertContentEquals(again, ds.readBytes()); settled(ds.parentFile); assertEquals(GameState.CONFLICT, statesOf()["Fourth"])
    }

    @Test
    fun `the same in RetroArch, where its saves are reached through a copy of their folder`() {
        val card = folder("card"); File(card, "gba/Here.gba").apply { parentFile.mkdirs(); writeBytes(contents("Here")) }; server.games += FakeServer.Game(21, "gba", "Here")
        val file = save(card, "gba/Here.srm", 3); addGames(card.path); engine.library.refreshNow(); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        settings.writeText("savefiles_in_content_dir = \"true\"\nsort_savefiles_enable = \"false\""); RetroArchRecord.settingsForTest = settings
        engine.sync(); assertEquals(GameState.SENT, statesOf()["Here"])
        server.hold(21, server.saves.single().slot, "Here.srm", file.readBytes().also { it[9] = 99 }); val mine = playedAsItArrives(file, 11)
        engine.sync(); assertContentEquals(mine, file.readBytes()); assertEquals(GameState.WRITING, statesOf()["Here"])
        settled(card); assertEquals(GameState.CONFLICT, statesOf()["Here"]); assertContentEquals(mine, file.readBytes()); assertEquals(1, server.uploads)
    }

    // ---- PR-SYNC-5, PR-SYNC-4: a server that is away, or takes this device no longer ----

    @Test
    fun `while the server is away or refuses this device nothing is called synced, and its games are still known`() {
        val here = retroArchOpen(); Engine.installedForTest = { listOf(here) }; engine.sync()
        fun tile() = engine.tiles().single { it.id == Engine.RETROARCH }.let { it.mark to it.words }
        val good = Engine.Mark.SYNCED to "All synced"; assertEquals(good, tile())
        val known = engine.library.flow.value.games.count { it.onServer }; assertTrue(known > 0)
        server.trouble = { answer(401) }; engine.sync(); engine.library.refreshNow()
        assertEquals(null to Engine.TileSay.REFUSED.words, tile()); assertFalse(engine.allInSync(Engine.RETROARCH)); assertEquals(known, engine.library.flow.value.games.count { it.onServer })
        server.trouble = { null }; engine.sync(); assertEquals(good, tile())
        server.down = true; engine.sync(); assertEquals(null to "Server cannot be reached", tile()); server.down = false; engine.sync(); assertEquals(good, tile())
    }

    @Test
    fun `a save made while the server refuses this device is not called synced after it was approved again before it went up`() {
        val here = retroArchOpen(); Engine.installedForTest = { listOf(here) }; engine.sync(); assertEquals(Engine.Mark.SYNCED, engine.tiles().single { it.id == Engine.RETROARCH }.mark)
        fun called() = engine.snapshot.value.statuses.any(engine::calledSynced) || engine.tiles().single { it.id == Engine.RETROARCH }.mark == Engine.Mark.SYNCED || engine.allInSync(Engine.RETROARCH)
        var refused = true; val early = mutableListOf<String>()
        server.trouble = { if (refused) answer(401) else { if (server.uploads < 3 && called()) early += it; null } }
        engine.sync(); assertFalse(engine.cardFacts(RuntimeEnvironment.getApplication()).server)
        save(saves, "mGBA/Game.srm", 5); engine.wrote(Engine.RETROARCH, System.currentTimeMillis() - 200_000); engine.sync(); assertFalse(called())
        refused = false; engine.connect(engine.store.serverUrl!!, "new", engine.store.deviceId!!)
        // Connected again at once, and nothing is said of the saves before they were looked at.
        assertTrue(engine.cardFacts(RuntimeEnvironment.getApplication()).server, "still not connected after it was approved"); assertFalse(called(), "called synced before any look: " + soFar())
        engine.sync(); until("the save goes up") { server.uploads == 3 && !engine.snapshot.value.running }; assertEquals(emptyList(), early); assertTrue(called(), soFar())
    }

    @Test
    fun `between the approval and the end of the first look a page says Checking, and not that the server refuses this device`() {
        val here = retroArchOpen(); Engine.installedForTest = { listOf(here) }; engine.sync(); Foreground.frontForTest = { retroArchApp }; engine.atOpen(here); started("Game")
        server.trouble = { answer(401) }; engine.sync(); assertEquals("Connect to the server again", engine.light(here)!!.line)
        engine.connect(engine.store.serverUrl!!, "new", engine.store.deviceId!!)
        assertTrue(engine.readmitted); assertEquals("Checking" to Engine.Light.Say.CHECKING, engine.light(here)!!.let { it.line to it.say })
        assertEquals("Checking", EmulatorPage.empty(EmulatorPage.Tab.SERVER, false, false, true, engine.standing, engine.readmitted)); assertEquals("Checking", GamePage.none(true, engine.standing, engine.readmitted))
        assertTrue(DiskoBubbles.bubble(engine.diskoFacts(here, engine.light(here), ask = false)).toString().let { "no longer accepts" !in it && "Checking" in it })
        server.trouble = { null }; engine.sync(); assertFalse(engine.readmitted); assertEquals(LookEnd.FINE, engine.standing)
    }

    @Test
    fun `the same of a save on a memory card - made while the server refuses this device, it is not called synced before it went up`() {
        server.games += FakeServer.Game(8, "ps2", "Racer"); val disc = ps2Disc("SLUS_200.01"); server.gameData["Racer"] = disc
        File(games, "ps2").mkdirs(); File(games, "ps2/Racer.iso").writeBytes(disc); val cards = File(games, "memcards").apply { mkdirs() }; val card = File(cards, "Mcd001.ps2")
        fun write(step: Int) { card.writeBytes(io.github.anakin06labs.pixelrelay.core.CardBuilder.card(mapOf("BASLUS-20001-X" to mapOf("data" to ByteArray(3000) { if (it < 40) step.toByte() else 50 })))); card.setLastModified(System.currentTimeMillis() - 600_000) }
        write(1); val ps2 = app("nethersx2", "NetherSX2"); Engine.installedForTest = { listOf(ps2) }
        val pushed = java.util.concurrent.atomic.AtomicInteger(); var refused = false; val early = mutableListOf<String>()
        fun called() = engine.snapshot.value.statuses.any(engine::calledSynced) || engine.tiles().single { it.id == "nethersx2" }.mark == Engine.Mark.SYNCED || engine.allInSync("nethersx2")
        fun current(at: Int) = "{\"id\":$at,\"channel_id\":\"c1\",\"save\":{\"id\":${900 + at},\"content_hash\":\"$at\",\"updated_at\":\"2026-01-01T00:00:00\"}}"
        var watched = false
        server.trouble = { asked ->
            if (watched && pushed.get() < 2 && called()) early += asked
            when {
                refused -> answer(401)
                "/api/roms?platform_ids" in asked && "with_files=true" in asked -> HttpResponse(200, "{\"items\":[{\"id\":8,\"fs_name_no_ext\":\"Racer\",\"fs_name\":\"Racer.iso\",\"fs_size_bytes\":${disc.size},\"save_target\":\"BASLUS-20001\",\"files\":[{\"id\":80}]}],\"total\":1}".toByteArray())
                asked.startsWith("POST /api/snapshots") -> HttpResponse(201, current(pushed.incrementAndGet()).toByteArray())
                "/api/channels" in asked -> HttpResponse(200, pushed.get().let { at -> if (at == 0) "[]" else "[{\"id\":\"c1\",\"rom_file_id\":80,\"label\":\"nethersx2\",\"is_own\":true,\"current_snapshot_id\":$at,\"current\":${current(at)}}]" }.toByteArray())
                else -> null
            }
        }
        addGames(games.path); engine.library.refreshNow(); engine.give("nethersx2", cards.invariantSeparatorsPath, "NetherSX2")
        until("the first save is sent") { engine.sync(); pushed.get() == 1 && !engine.snapshot.value.running }; engine.store.setFlag("live:nethersx2", true); engine.sync(); assertTrue(called(), soFar())
        refused = true; engine.sync(); write(2); engine.wrote("nethersx2", System.currentTimeMillis() - 200_000); engine.sync(); assertFalse(called())
        refused = false; watched = true; engine.connect(engine.store.serverUrl!!, "new", engine.store.deviceId!!)
        assertTrue(engine.cardFacts(RuntimeEnvironment.getApplication()).server); assertFalse(called(), "called synced before any look: " + soFar())
        until("the save goes up") { engine.sync(); pushed.get() == 2 && !engine.snapshot.value.running }; engine.sync(); assertEquals(emptyList(), early); assertTrue(called(), soFar())
    }

    // ---- PR-SETUP-5, PR-GAME-4: queues ----

    @Test
    fun `connected to another server, nothing goes on that was on its way to the one before`() {
        val two = twoFar(); val held = java.util.concurrent.CountDownLatch(1); val reached = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if ("/content/" in it) { reached.countDown(); held.await(20, java.util.concurrent.TimeUnit.SECONDS) }; null }
        engine.library.download(two); assertTrue(reached.await(20, java.util.concurrent.TimeUnit.SECONDS))
        engine.connect("http://another.test", "token", "this-device"); held.countDown()
        until("all is let go of") { engine.library.going().isEmpty() && engine.library.flow.value.active.isEmpty() }; Thread.sleep(500)
        assertTrue(engine.library.comingDown().isEmpty(), engine.library.comingDown().toString())
        assertEquals(listOf("Mine.gba"), File(roms, "gba").list()!!.toList()); assertEquals(1, server.gamesFetched)
    }

    @Test
    fun `the games card taken out during a download leaves the others waiting, not moving`() {
        val out = File(shelf.path + "-out"); val away = java.util.concurrent.atomic.AtomicBoolean()
        for ((id, name) in listOf(40L to "A far one", 41L to "B far one")) { server.games += FakeServer.Game(id, "gba", name, "$name.gba"); server.gameData[name] = bytes(id.toInt()) }
        engine.library.refreshNow(); val far = engine.library.flow.value.games.filter { it.title.endsWith("far one") && !it.here }; assertEquals(2, far.size)
        server.trouble = { if ("/content/" in it && away.compareAndSet(false, true)) { shelf.renameTo(out); throw java.io.IOException("the card is out") }; null }
        engine.library.download(far); until("nothing is moving") { away.get() && engine.library.flow.value.active.isEmpty() }
        assertEquals(setOf("A far one", "B far one"), engine.library.comingDown().keys.map { it.substringAfter('/').substringBefore('.') }.toSet(), engine.library.comingDown().toString()); out.renameTo(shelf); shelf.mkdirs()
    }

    @Test
    fun `what could not be moved is still said after a restart, until it is tried again and goes`() {
        val one = twoFar().first(); server.trouble = { if ("/content/" in it) answer(500) else null }
        engine.library.download(listOf(one)); until("it failed") { engine.library.flow.value.failed.size == 1 }
        val why = engine.library.flow.value.failed.single().why
        fun restarted() = Engine.forTest(RuntimeEnvironment.getApplication()).library.flow.value.failed
        assertEquals(listOf("Small" to why), restarted().map { it.title to it.why })
        server.trouble = { null }; engine.library.goNow(one.key); until("it is here", seconds = 40) { File(roms, "gba/Small.gba").isFile && engine.library.flow.value.active.isEmpty() }
        assertTrue(restarted().isEmpty())
    }

    // ---- PR-SAFE-6 ----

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
    fun `setup counts the saves that were passed over, and by themselves the games here that the server lacks`() {
        val (gba, _, ds) = three(); engine.sync(); until("all are synced") { !engine.snapshot.value.running }; assertEquals(Engine.SavesCounted(3, 0, 0), engine.savesCounted())
        // A save that could not go, and a game that is only here.
        play(gba); server.trouble = { if (it.startsWith("POST /api/saves?rom_id=5&")) answer(500) else null }; engine.sync(); until("the look is over") { !engine.snapshot.value.running }
        assertEquals(Engine.SavesCounted(2, 0, 1), engine.savesCounted(), soFar()); server.trouble = { null }; engine.sync(); until("it went") { !engine.snapshot.value.running }; assertEquals(Engine.SavesCounted(3, 0, 0), engine.savesCounted())
        save(shelf, "gba/Mine alone.gba", 41); engine.library.refreshNow(); save(saves, "mGBA/Mine alone.srm", 12); engine.sync(); until("the look is over") { !engine.snapshot.value.running }; assertEquals(Engine.SavesCounted(3, 0, 0, missing = 1), engine.savesCounted(), soFar())
        // An emulator that failed: what was found of it before is not called synced.
        val out = File(ds.parentFile.path + "-out"); assertTrue(ds.parentFile.renameTo(out)); engine.sync(); until("the look is over") { !engine.snapshot.value.running }
        assertEquals(Engine.SavesCounted(2, 0, 1, missing = 1), engine.savesCounted(), soFar()); assertTrue(out.renameTo(ds.parentFile))
    }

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
        engine = Engine.forTest(RuntimeEnvironment.getApplication(), io.github.anakin06labs.pixelrelay.core.Calm { System.nanoTime() / 1_000_000 }); /* However long this takes, no emulator is taken for one that was removed. */ engine.presentForTest = { null }; val files = three()
        val wrong = listOf(HttpResponse(500, "{}".toByteArray()), HttpResponse(200, "<html>Sign in</html>".toByteArray()), HttpResponse(200, "{}".toByteArray()))
        for (answer in wrong) for (turn in 1..3) {
            // Only the one question goes wrong: the first emulator's, then the second's, then the third's. The list that is asked for
            // beside the looks, after one that moved a save, is none of these, and may come at any moment.
            var asked = 0; val looks = Thread.currentThread()
            server.trouble = { if (Thread.currentThread() === looks && it.startsWith("GET /api/saves") && ++asked == turn) answer else null }
            val before = server.saves.size
            files.forEach(::play)
            engine.sync()
            server.trouble = { null }
            assertEquals(2, sentSince(before).distinct().size, "when question $turn is answered ${answer.code} ${answer.text}: ${sentSince(before)}")
            assertEquals(LookEnd.FINE, engine.standing); assertFalse(engine.snapshot.value.problem.orEmpty().startsWith("Offline"), "the server is said to be away: ${engine.snapshot.value.problem}")
            engine.sync()
            assertEquals(listOf(5L, 6L, 8L), sentSince(before).distinct(), "the next look puts it right")
        }
        // That list going wrong holds up no save. What the server has is then not known, and it is looked at once more.
        for (answer in wrong) {
            val beside = java.util.concurrent.CompletableFuture<Thread>(); val looks = Thread.currentThread(); val before = server.saves.size; files.forEach(::play)
            server.trouble = { if (Thread.currentThread() !== looks && it.startsWith("GET /api/saves")) { beside.complete(Thread.currentThread()); answer } else null }
            engine.sync(); assertEquals(listOf(5L, 6L, 8L), sentSince(before)); beside.get(60, java.util.concurrent.TimeUnit.SECONDS).join()
            server.trouble = { null }; assertEquals(LookEnd.FINE, engine.standing); assertTrue(engine.serverMoved(), "what another device sent meanwhile would not be seen")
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

    // ---- PR-MATCH-1, PR-GAME-3: games ----

    private val roms: File = Files.createTempDirectory("ROMs").toFile()
    private fun rom(name: String) = File(roms, name).apply { parentFile.mkdirs(); writeBytes(contents(File(name).nameWithoutExtension)) }
    private fun gamesBy(how: (io.github.anakin06labs.pixelrelay.core.LibraryGame) -> Boolean) = engine.library.flow.value.games.filter(how).map { it.title }.sorted()

    @Test
    fun `games are the files in the folders given, tied to the server's by the app itself`() {
        rom("gba/Game.zip"); rom("gba/My own.gba"); rom("notes/readme.bin")
        addGames(roms.path); engine.library.refreshNow()
        assertEquals(listOf("Game", "My own"), gamesBy { it.here })
        assertEquals(listOf("Game"), gamesBy { it.here && it.onServer })
        // The tie holds while the server is away, and after.
        server.down = true; engine.library.refreshNow(); server.down = false
        repeat(2) { engine.library.refreshNow() }
        assertEquals(listOf("Game"), gamesBy { it.here && it.onServer }, "the tie did not stay")
        // A second folder adds to the first, and taking it away takes only its own.
        val more = Files.createTempDirectory("more").toFile(); File(more, "snes").mkdirs(); File(more, "snes/Third.zip").writeBytes(ByteArray(10))
        addGames(more.path); engine.library.refreshNow()
        assertEquals(listOf("Game", "My own", "Third"), gamesBy { it.here })
        engine.library.removeFolder(more.path); engine.library.refreshNow()
        assertEquals(listOf("Game", "My own"), gamesBy { it.here })
        assertTrue(File(more, "snes/Third.zip").isFile)
    }

    // ---- PR-FIND-5 ----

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
        rom("nds/Zelda.nds"); addGames(roms.path); engine.library.refreshNow()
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
        rom("gba/Game.zip"); addGames(roms.path); engine.library.refreshNow()
        val pokemon = Files.createTempDirectory("pokedaisy").toFile()
        save(saves, "mGBA/Game.srm", 3); save(pokemon, "Game.sav", 5)
        engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.give("pokedaisy", pokemon.path, "PokeDaisy")
        engine.sync(); until("the first sync") { server.uploads == 2 && !engine.snapshot.value.running }
        val entries = engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses).filter { it.status != null }
        assertEquals(2, entries.size); assertEquals(1, entries.count { it.game != null })
        assertEquals(listOf(5L, 5L), entries.map { engine.library.gameOf(it)?.rom?.id })
    }

    @Test
    fun `a new game goes into the main games folder, however many games of its console lie in another one, and nowhere while that is away`() {
        val (main, other) = listOf("main", "other").map { File(Files.createTempDirectory(it).toFile(), "ROMs") }
        fun put(root: File, path: String) = File(root, path).apply { parentFile.mkdirs(); writeBytes(contents(nameWithoutExtension)) }
        for (n in 1..5) put(main, "Game Boy Advance/Mine $n.gba"); for (n in 1..40) put(other, "gba/Apart $n.gba"); put(other, "snes/Apart.sfc")
        for ((at, one) in listOf("gba" to "Far", "snes" to "Farther", "gba" to "Later").withIndex()) server.games += FakeServer.Game(80L + at, one.first, one.second)
        addGames(main.path); engine.library.addFolder(other.path); engine.library.refreshNow()
        fun get(name: String) { engine.library.refreshNow(); engine.library.download(engine.library.flow.value.games.filter { it.title == name }) }
        fun lies(name: String) = listOf(main, other).flatMap { it.walkTopDown().filter { file -> file.isFile && file.name.startsWith("$name.") }.toList() }.map { it.parentFile }
        get("Far"); until("it is here") { engine.library.comingDown().isEmpty() && lies("Far").isNotEmpty() }; assertEquals(listOf(File(main, "Game Boy Advance")), lies("Far"))
        // A console the main folder has none of gets its folder there.
        get("Farther"); until("it is here") { engine.library.comingDown().isEmpty() && lies("Farther").isNotEmpty() }; assertEquals(listOf(File(main, "snes")), lies("Farther"))
        // A file of it may still be read, which holds a folder on a PC.
        val out = File(main.parentFile, "out"); until("the card is out") { main.renameTo(out) }; assertEquals(null, engine.library.placeOf("gba")); get("Later"); Thread.sleep(1_000); assertEquals(emptyList(), lies("Later")); assertFalse(main.exists())
        assertEquals(1, engine.library.comingDown().size); assertTrue(out.renameTo(main)); engine.library.refreshNow(); engine.library.kickDownloads(); until("it is here") { engine.library.comingDown().isEmpty() && lies("Later").isNotEmpty() }; assertEquals(listOf(File(main, "Game Boy Advance")), lies("Later"))
    }

    @Test
    fun `with no games folder one is offered on each storage, the card first, and a download goes into it`() {
        val home = Files.createTempDirectory("home").toFile(); val card = Files.createTempDirectory("card").toFile()
        Storage.rootsForTest = listOf(home, card)
        try {
            engine.store.romsFolder = null; server.games += FakeServer.Game(40, "ngc", "Cube")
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
    fun `a game the server lacks is not looked after - its save is not listed, kept or sent, it has no state, and no game is ever uploaded`() {
        Engine.installedForTest = { listOf(raHere) }
        retroArchOpen()
        rom("gba/Only here.gba"); rom("gba/Game.gba"); addGames(roms.path); engine.library.refreshNow()
        val mine = save(saves, "mGBA/Only here.srm", 9).readBytes(); val before = server.saves.size
        repeat(3) { engine.sync(); Thread.sleep(150) }
        assertTrue(engine.snapshot.value.statuses.none { it.title == "Only here" }, "its save is listed")
        assertNull(engine.ledger.look("mGBA/Only here.srm"), "its save was kept in versions")
        engine.tiles(listOf(raHere)).single().let { assertTrue("server" !in it.words, it.words) }
        // On its emulator's page it is under "On device" only, grayed, with no mark; nothing of it can be pressed, in either view.
        val item = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items.single { it.title == "Only here" }
        assertTrue(item.missing && item.sign == null && !item.played && !item.onServer)
        assertEquals(EmulatorPage.Press.NOTHING, EmulatorPage.press(item, list = false, moving = null)); assertEquals(EmulatorPage.Press.NOTHING, EmulatorPage.press(item, list = true, moving = null))
        assertEquals("Missing on server", EmulatorPage.line(item, false, null) { "" }.text)
        assertTrue(server.saves.drop(before).isEmpty() && server.saves.none { it.fileName.startsWith("Only here") }, "its save was sent")
        noUpload(); assertTrue(engine.library.going().isEmpty())
        // The game stays exactly as it is, and so does its save (PR-GAME-3).
        assertTrue(File(roms, "gba/Only here.gba").isFile && File(saves, "mGBA/Only here.srm").readBytes().contentEquals(mine))
    }

    @Test
    fun `a game already on this device is tied to the server's once the server has the same file, with nothing downloaded`() {
        Engine.installedForTest = { listOf(raHere) }
        deviceWith("Mine.gba" to bytes(3)); save(saves, "mGBA/Mine.srm", 3); repeat(2) { engine.sync() }
        // Missing on the server: nothing is said of its save, and nothing is kept of it.
        assertNull(statesOf()["Mine"]); assertTrue(server.saves.isEmpty()); assertNull(engine.ledger.look("mGBA/Mine.srm"))
        assertTrue(engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items.single { it.title == "Mine" }.missing)
        // Added to the server on the PC: the same file, under another name there.
        theirs(40, "Mine (USA)", bytes(3))
        quiet("its save has gone") { server.saves.any { it.romId == 40L } }
        assertTrue(engine.snapshot.value.statuses.single().state in setOf(GameState.SENT, GameState.IN_SYNC), statesOf().toString())
        assertEquals(0, server.gamesFetched); noUpload()
        assertEquals(listOf("Mine.gba"), File(roms, "gba").list()!!.toList()); assertTrue(File(roms, "gba/Mine.gba").readBytes().contentEquals(bytes(3)))
        assertTrue(engine.library.flow.value.games.single { it.rom?.id == 40L }.here, "the game here is not the server's")
        // The badge goes: the game is like any other, with its mark, and its history begins with the save that went.
        val now = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items.single { it.title == "Mine" }
        assertTrue(!now.missing && now.played, "it is still shown as missing on the server")
        assertEquals(1, engine.ledger.look("rom:40")!!.versions.size)
    }

    @Test
    fun `the upload lists an earlier version left are cleared`() {
        val files = RuntimeEnvironment.getApplication().filesDir
        rom("gba/Mine.gba"); addGames(roms.path); engine.library.refreshNow(); val key = game("Mine").key
        val lists = listOf("upload-queue.txt", "upload-picked.txt", "upload-later.txt", "upload-declined.txt")
        for (name in lists) File(files, name).writeText(key)
        File(files, "uploads/abc").apply { parentFile.mkdirs(); writeText("up1\t0,1") }
        File(files, "transfers-failed.txt").writeText(listOf(key, "up", "Mine", "64", "Failed", "The server refused it").joinToString("\t"))
        engine = Engine.forTest(RuntimeEnvironment.getApplication()); engine.library.refreshNow(); repeat(2) { engine.sync() }; Thread.sleep(300)
        for (name in lists + "uploads") assertFalse(File(files, name).exists(), "$name is still there")
        assertTrue(engine.library.flow.value.failed.isEmpty() && engine.library.going().isEmpty(), engine.library.going().map { it.title }.toString()); noUpload()
    }

    @Test
    fun `no game moves by itself, and one that is picked moves alone`() {
        rom("gba/Game.zip"); rom("gba/My own.gba"); rom("gba/Also mine.gba")
        save(saves, "mGBA/Game.srm", 3)
        addGames(roms.path); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the first sync") { server.uploads == 1 }
        repeat(3) { engine.sync(); engine.library.refreshNow() }
        assertEquals(0, server.gamesFetched); noUpload()
        engine.library.download(engine.library.flow.value.games.filter { it.title == "Other" })
        until("the game is fetched") { File(roms, "gba/Other.zip").isFile && engine.library.flow.value.active.isEmpty() }
        assertEquals(1, server.gamesFetched); noUpload()
        assertFalse(File(roms, "snes/Third.zip").exists())
    }

    // ---- PR-GAME-2 ----

    private fun longGame(name: String) {
        rom("psx/$name (Disc 1).chd"); rom("psx/discs/$name (Disc 2).chd")
        File(roms, "psx/$name.m3u").writeText("$name (Disc 1).chd\ndiscs/$name (Disc 2).chd\n")
        server.games += FakeServer.Game(8, "psx", "Elsewhere")
        addGames(roms.path); engine.library.refreshNow()
    }
    private fun game(title: String) = engine.library.flow.value.games.single { it.title == title }

    @Test
    fun `a game of several files is fetched whole, and is a game here only once every file has arrived`() {
        rom("gba/Game.zip"); addGames(roms.path)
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
        assertFalse(game("Far Game").onlyHere)
    }

    @Test
    fun `a game with a folder of its own on the server is fetched as the file it is`() {
        rom("gba/Game.zip"); addGames(roms.path)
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
        assertTrue(engine.library.flow.value.games.none { it.system in setOf("switch", "psp") && (it.onlyHere || it.canFetch) })
    }

    // ---- offline ----

    @Test
    fun `away from the server, the games are its kept list, and no game's files are asked about`() {
        longGame("Half Game")
        server.games += FakeServer.Game(10, "psx", "Half Game", "Half Game.m3u")
        engine.library.refreshNow()
        assertTrue(game("Half Game").onlyHere)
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
    fun `a short break of the connection is not shown, and a server that stays away is said once, everywhere together, also while a look still goes through the emulators`() {
        var now = 1_000_000L; engine = Engine.forTest(RuntimeEnvironment.getApplication(), io.github.anakin06labs.pixelrelay.core.Calm { now })
        three(); engine.sync(); assertEquals(LookEnd.FINE, engine.standing); val before = engine.activity.entries().size
        server.down = true; engine.sync(); now += 20_000; engine.again(); assertEquals(LookEnd.FINE, engine.standing); assertTrue(engine.inBreak); assertEquals(before, engine.activity.entries().size)
        // The time is over in the middle of a look: it is said then, and not at that look's end.
        var during: Pair<Boolean, LookEnd>? = null
        server.down = false; server.trouble = { if (it.startsWith("GET /api/saves")) { now += 11_000; engine.again(); during = engine.snapshot.value.let { one -> one.running to one.standing }; throw java.io.IOException("connection reset") } else null }
        engine.sync(); assertEquals(true to LookEnd.NO_ANSWER, during); assertTrue(engine.tiles().all { it.say == Engine.TileSay.NO_ANSWER }, engine.tiles().toString())
        assertEquals(listOf("Offline. Will sync later."), engine.activity.entries().let { it.take(it.size - before) }.map { it.second })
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

    // ---- PR-SCREEN-5 ----

    @Test
    fun `a letter at the edge of the games leads to the first game of that letter`() {
        for (seed in 1..20) {
            val random = kotlin.random.Random(seed)
            val items = List(random.nextInt(1, 300)) { EmulatorPage.Item("k$it", (random.nextInt('0'.code, 'z'.code + 1).toChar()).toString() + it, "gba") }
            val shown = EmulatorPage.listed(EmulatorPage.Tab.DEVICE, items)
            val letters = EmulatorPage.letters(shown)
            assertEquals(shown.map { letterOf(it.name) }.toSet(), letters)
            for (letter in letters) {
                val at = EmulatorPage.firstOf(shown, letter)
                assertEquals(letter, letterOf(shown[at].name)); assertTrue(shown.take(at).none { letterOf(it.name) == letter }, "$letter begins before $at")
            }
            assertEquals(-1, EmulatorPage.firstOf(emptyList(), 'A'))
        }
        // The letters stand there while the games are sorted by name, on every tab and in both views. Search has none.
        assertTrue(EmulatorPage.hasLetters(Order.NAME, searching = false))
        assertFalse(EmulatorPage.hasLetters(Order.PLAYED, searching = false)); assertFalse(EmulatorPage.hasLetters(Order.NAME, searching = true))
        // The highlight passes over a game that is missing on the server: the first game it can stand on is the next one.
        val some = listOf(EmulatorPage.Item("a", "A", "gba", missing = true), EmulatorPage.Item("b", "B", "gba"))
        assertEquals("b", EmulatorPage.first(some)!!.key); assertEquals(setOf('B'), EmulatorPage.letters(some)); assertNull(EmulatorPage.first(some.take(1)))
    }

    // ---- PR-GAME-3, the tabs of Games ----

    @Test
    fun `an emulator's page has the three tabs Played, On device and On server`() {
        assertEquals(listOf("Played", "On device", "On server"), EmulatorPage.Tab.entries.map { it.word })
        // The page opens on Played; the tab that was shown is kept, and a name that is no tab is Played too.
        assertEquals(EmulatorPage.Tab.PLAYED, EmulatorPage.Tab.kept(null)); assertEquals(EmulatorPage.Tab.PLAYED, EmulatorPage.Tab.kept("all"))
        assertEquals(EmulatorPage.Tab.SERVER, EmulatorPage.Tab.kept("server")); assertEquals(EmulatorPage.Tab.DEVICE, EmulatorPage.Tab.kept("device"))
        // RB goes Played, On device, On server and stops; LB goes back the same way.
        assertEquals(listOf(1, 2, null), (0..2).map { tabBeside(it, 1, EmulatorPage.Tab.entries.size) }); assertEquals(listOf(null, 0, 1), (0..2).map { tabBeside(it, -1, EmulatorPage.Tab.entries.size) })
    }

    // ---- PR-SETUP-4, the code ----

    @Test
    fun `a pairing code that ran out is said, and a new one is given only when asked`() {
        val link = ServerLink(engine, RuntimeEnvironment.getApplication(), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        val before = server.asked.size
        link.ended(io.github.anakin06labs.pixelrelay.core.PairingStatus.Expired)
        assertEquals("Code expired", link.lapsed); assertNull(link.pairing); assertNull(link.message); assertFalse(link.busy)
        link.ended(io.github.anakin06labs.pixelrelay.core.PairingStatus.Denied)
        assertEquals("Code refused", link.lapsed)
        // Nothing was asked of the server: no code is started by itself.
        assertEquals(before, server.asked.size)
        val setup = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Setup.kt").readText().replace("\r\n", "\n")
        for (part in listOf("fun ended(", "suspend fun awaitApproval(")) assertFalse(Regex("startPairing|again\\(|[^.]connect\\(").containsMatchIn(setup.substringAfter(part).substringBefore("\n    }\n")), "$part starts a new code")
        // The one way to a new code is the button of the code's own row, "Try again", and nothing else asks.
        val page = setup.substringAfter("private fun ServerPage(").substringBefore("\n}\n")
        assertTrue("button = ServerStep.AGAIN" in page && "({ link.again() })" in page); assertEquals("Try again", ServerStep.AGAIN)
        assertEquals(1, Regex("link\\.again\\(\\)").findAll(setup).count())
    }

    // ---- PR-SCREEN-5, LB and RB ----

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
            val centered = (whole - middle) / 2
            if (centered >= name + 12 && centered + middle + 12 <= whole - right) assertEquals(centered, at)
        }
    }

    // ---- a game's page ----

    private fun saveOf(title: String, state: GameState, source: String? = null) = io.github.anakin06labs.pixelrelay.core.GameStatus("gba/$title", title, "gba", "mGBA/$title.srm", state, "", source)
    private fun rowOf(id: String, at: Long, current: Boolean = false, state: Boolean = false, status: io.github.anakin06labs.pixelrelay.core.GameStatus? = saveOf("Game", GameState.IN_SYNC), hash: String? = "h$id", device: String? = THIS_DEVICE) =
        HistoryRow(id, state, if (state) "Game.state" else "Game.srm", "mGBA", at, device, 8L shl 10, current, if (state) null else status, if (state) null else hash)

    @Test
    fun `a game's page shows the game by its lines, with Discs for a game in several`() {
        val gb = 1L shl 30
        assertEquals(listOf("Game", "Saves"), GamePage.ways("/storage/1A2B-3C4D/ROMs/ps2", "/storage/emulated/0/ARMSX2/memcards").map { it.label })
        assertEquals(listOf("Game"), GamePage.ways("/storage/1A2B-3C4D/ROMs/ps2", null).map { it.label })
        assertEquals(listOf("Game", "Saves", "States"), GamePage.ways("/a/ROMs", "/a/saves", "/a/states").map { it.label })
        // Beside the list a long way keeps its first folder and its last ones; one that fits is left whole.
        assertEquals(listOf("ROMs", "gba"), GamePage.short(listOf("ROMs", "gba"), 23)); assertEquals(listOf("saves", "PPSSPP", "PSP", "SAVEDATA"), GamePage.short(listOf("saves", "PPSSPP", "PSP", "SAVEDATA"), 44))
        assertEquals(listOf("Emulation", "…", "data", "saves", "Genesis Plus GX"), GamePage.short(listOf("Emulation", "storage", "retroarch", "data", "saves", "Genesis Plus GX"), 44)); assertEquals(listOf("Emulation", "…", "gamecube"), GamePage.short(listOf("Emulation", "my games", "gamecube"), 23))
        // A game in several discs says how many are here.
        assertEquals("PlayStation · 1.0 GB · 1 of 2 discs", GamePage.about("psx", gb, 1, 2))
    }

    @Test
    fun `Also in lights up the game it leads to for a moment, ends with any press, and never piles up pages`() {
        // The full for a fifth of a second, then less with every picture, and nothing after six tenths.
        assertEquals(1f, Arrival.of(0)); assertEquals(1f, Arrival.of(200)); assertEquals(0f, Arrival.of(600)); assertEquals(0f, Arrival.of(5_000))
        (200L..600L step 16).map(Arrival::of).zipWithNext().forEach { (one, next) -> assertTrue(next < one) }
        val arrival = Arrival("gba/Game.gba"); assertEquals(1f, arrival.strength); arrival.at(300); assertTrue(arrival.strength in 0.1f..0.9f); arrival.end(); assertEquals(0f, arrival.strength)
        // Three emulators in a circle: each page is open once, and going on to one that is open closes those after it.
        val a = listOf("home", "emu|a"); val b = AlsoIn.stack(a, "emu|b"); val c = AlsoIn.stack(b, "emu|c")
        assertEquals(listOf("home", "emu|a", "emu|b", "emu|c"), c); assertEquals(a, AlsoIn.stack(c, "emu|a")); assertEquals(b, AlsoIn.stack(c, "emu|b"))
        var stack = a; repeat(50) { stack = AlsoIn.stack(stack, "emu|" + "bca"[it % 3]) }; assertTrue(stack.size <= 4)
    }

    @Test
    fun `versions of one game in one folder have what tells them apart beside their name everywhere, and any other name stays short`() {
        val castle = "Castlevania - Circle of the Moon"; val three = listOf("$castle (USA)", "$castle (USA) (Virtual Console)", "$castle (Europe)")
        fun one(name: String, folder: String? = "/ROMs/gba", system: String = "gba", there: String = name) = SameName.One(listOf(name, there).distinct(), system, folder)
        assertEquals(mapOf(three[0] to "(USA)", three[1] to "(USA) (Virtual Console)", three[2] to "(Europe)"), SameName.told(three.map { one(it) }))
        // What is the same in all of them is left out.
        assertEquals(mapOf("$castle (USA) (Rev 1)" to "(Rev 1)"), SameName.told(listOf(one("$castle (USA)"), one("$castle (USA) (Rev 1)"))))
        // Another folder, another console, another name, one alone, the same name twice: nothing is added.
        assertEquals(emptyMap(), SameName.told(listOf(one(three[0]), one(three[1], "/ROMs/hacks"), one(three[2], system = "gb"), one("Aladdin (USA)"), one("Aladdin (USA)"), one("Zelda (USA)"))))
        // The server's name of the same game has it too: Disko and the notifications go by that one.
        assertEquals("(Virtual Console)", SameName.told(listOf(one("$castle (USA)"), one("$castle (USA) (Virtual Console)", there = "Castle VC")))["Castle VC"])
        // On the device: every place that names a game goes by the one way of naming it.
        for (name in three) { server.games += FakeServer.Game(90L + three.indexOf(name), "gba", name); rom("gba/$name.gba") }; rom("gba/Zelda (USA).gba"); addGames(roms.path); engine.library.refreshNow()
        val listed = engine.library.flow.value.games.filter { castle in it.title && it.here }.map { EmulatorPage.Item(it.key, it.title, "gba", place = File(it.local!!.path).parent).name }
        assertEquals(setOf("$castle (USA)", "$castle (USA) (Virtual Console)", "$castle (Europe)"), listed.toSet()); assertEquals("Zelda", shortTitle("Zelda (USA)"))
        // On a line that is too narrow the least that tells it apart is kept in sight.
        SameName.learn(three.map { one(it) }); assertEquals(listOf("(USA)", "(Virtual Console)", "(Europe)"), three.map { SameName.leastOf(shortTitle(it)).trim() }); assertEquals("", SameName.leastOf("Zelda"))
        assertEquals("$castle (Europe)", Notes.decision(saveOf(three[2], GameState.CONFLICT), "retroarch", "x").title); assertEquals("Delete $castle (Europe)?", Warning.delete(shortTitle(three[2]), 1).heading)
        // One of them alone again: its name alone says which it is.
        for (name in three.drop(1)) File(roms, "gba/$name.gba").delete(); server.games.removeAll { it.name in three.drop(1) }; engine.library.refreshNow(); assertEquals(castle, shortTitle(three[0]))
    }

    @Test
    fun `a save's row says its time, its device, its file, what made it and its size, and the rows are the newest first`() {
        val row = rowOf("a", 5, device = "Nova")
        assertEquals("Save · 25 Dec, 10:40 PM", GamePage.rowTime(row) { "25 Dec, 10:40 PM" })
        assertEquals("Save state · 25 Dec, 9:12 PM", GamePage.rowTime(rowOf("b", 4, state = true)) { "25 Dec, 9:12 PM" })
        assertEquals("Nova · 8 KB", GamePage.rowFrom(row)); assertEquals("This device · 8 KB", GamePage.rowFrom(rowOf("b", 4)))
        // Nothing says where it came from when nothing is known.
        assertEquals("8 KB", GamePage.rowFrom(rowOf("c", 4, device = null)), "what made it stands where the device is said"); assertEquals("8 KB", GamePage.rowFrom(rowOf("c", 4, device = "")))
        assertEquals("Game.srm · mGBA", GamePage.rowFile(row)); assertEquals("Game.state · mGBA", GamePage.rowFile(rowOf("s", 9, state = true)))
        // The newest first: the save in use is told by its row, wherever it stands.
        retroArchOpen()
        server.hold(5, "autosave", "Game.srm", ByteArray(900) { 1 })
        val rows = historyNow()
        assertTrue(rows.size >= 2 && rows.count { it.current } == 1); assertEquals(rows.map { it.at }.sortedDescending(), rows.map { it.at })
        // A row keeps its name on the page while the game's history is read again: by the copy kept here, else by the server's.
        assertEquals(GamePage.rowId(rowOf("first name", 5, hash = "abc")), GamePage.rowId(rowOf("second name", 5, hash = "abc")))
        assertEquals("save:s1", GamePage.rowId(rowOf("s1", 5, hash = null))); assertTrue(rows.map(GamePage::rowId).all { it.startsWith("save:") })
    }

    @Test
    fun `the right side of a save's row holds In use, Restore, a bar or Restored, and a save state's row holds nothing`() {
        val used = rowOf("used", 9, current = true); val old = rowOf("old", 5); val state = rowOf("state", 10, state = true)
        val all = listOf(state, used, old).map(GamePage::rowId).toSet()
        fun right(row: HistoryRow, restoring: String? = null, restored: String? = null, listed: Set<String> = all, reached: Boolean = true) = GamePage.right(row, restoring, restored, listed, reached)
        assertEquals(listOf(GamePage.Right.NOTHING, GamePage.Right.IN_USE, GamePage.Right.RESTORE), listOf(state, used, old).map { right(it) })
        assertEquals(listOf("", "In use", "Restore", "", "Restored"), GamePage.Right.entries.map { it.word })
        // While one is being restored its row shows the bar, and no other row offers "Restore".
        val older = rowOf("older", 3)
        assertEquals(listOf(GamePage.Right.BAR, GamePage.Right.NOTHING, GamePage.Right.IN_USE), listOf(old, older, used).map { right(it, restoring = GamePage.rowId(old)) })
        // Restored: the row says so until the page is left, and the save it replaced can be restored in turn.
        val now = rowOf("old", 5, current = true); val before = rowOf("used", 9)
        assertEquals(listOf(GamePage.Right.RESTORED, GamePage.Right.RESTORE), listOf(now, before).map { right(it, restored = GamePage.rowId(old)) })
        // Opened again, that row shows "In use".
        assertEquals(GamePage.Right.IN_USE, right(now))
        // Never two rows in use: until the history is read again, the save that was in use says nothing.
        assertEquals(listOf(GamePage.Right.RESTORED, GamePage.Right.NOTHING), listOf(old, used).map { right(it, restored = GamePage.rowId(old)) })
        // A save the server alone had is known by another name once it is here: the one in use is the one restored.
        assertEquals(GamePage.Right.RESTORED, right(now, restored = "save:gone", listed = setOf(GamePage.rowId(now))))
        // The two saves of a choice hold nothing on their right side: the choice is made on the bottom card.
        val conflict = saveOf("Game", GameState.CONFLICT)
        assertEquals(listOf(GamePage.Right.NOTHING, GamePage.Right.NOTHING), listOf(rowOf("mine", 9, current = true, status = conflict), rowOf("theirs", 8, status = conflict)).map { right(it) })
        // A save with no copy here and none on the server cannot be restored, and a save state never.
        assertEquals(GamePage.Right.NOTHING, right(rowOf("lost", 2, hash = null))); assertEquals(GamePage.Right.NOTHING, right(state, restored = GamePage.rowId(old)))
        // The row is what is pressed; A does something only on a row that shows "Restore", and nothing asks first.
        val games = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Games.kt").readText().replace("\r\n", "\n")
        assertTrue("SaveRow(row, right, small) { if (right == GamePage.Right.RESTORE) restoreNow(engine, scope, restoring, view, row) }" in games)
        val restore = games.substringAfter("internal fun restoreNow(").substringBefore("\n}\n")
        assertTrue("Warnings.ask" !in restore && "RestoreEnd.Done -> { restoring.follow = true; restoring.done = id }" in restore)
    }

    @Test
    fun `a game carries one mark on its page, gray with no save yet, the arrow down while a disc downloads, and none while sync is off`() {
        assertEquals(Sign.SYNCED, GamePage.sign(off = false, played = true, mark = Sign.SYNCED, downloading = false))
        // In the list view the mark is on the row alone; the details beside it say the time, and in words what is not as it should be.
        fun view(sign: Sign?, at: String) = GameView("k", "retroarch", Entry("gba", "Game", null, null), "Game", "Game", "gba", sign, at, "", emptyList(), false, false, emptyList(), null, LookEnd.FINE, false, emptyList(), emptyList(), false, played = "Today, 10:34 AM")
        assertEquals("Synced · Yesterday", view(Sign.SYNCED, "Yesterday").said()); assertEquals("Last played · Today, 10:34 AM", view(Sign.SYNCED, "Yesterday").saidBeside(), "the time of the save in use is not when it was played");
        assertEquals("Synced · Today", view(Sign.SYNCED, "Today").said()); assertEquals("Last played · Today, 10:34 AM", view(null, "").saidBeside()); assertEquals("Not synced · Today", view(Sign.NEEDS, "Today").saidBeside())
        assertEquals(Sign.NEEDS, GamePage.sign(off = false, played = true, mark = Sign.NEEDS, downloading = false)); assertEquals(SignTone.NEEDS, Sign.NEEDS.tone)
        assertEquals(Sign.DOWN, GamePage.sign(off = false, played = true, mark = Sign.SYNCED, downloading = true))
        // No save yet: the gray mark.
        assertEquals(Sign.WAITING, GamePage.sign(off = false, played = false, mark = null, downloading = false)); assertEquals(SignTone.QUIET, Sign.WAITING.tone)
        // While the emulator's sync is switched off the game carries no mark, whatever else is so.
        for (played in listOf(true, false)) for (down in listOf(true, false)) assertNull(GamePage.sign(off = true, played = played, mark = Sign.SYNCED, downloading = down))
    }

    @Test
    fun `Delete keeps its place, and Download stands beside it only while discs are missing and none is downloading`() {
        assertTrue(GamePage.delete(1)); assertTrue(GamePage.delete(2)); assertFalse(GamePage.delete(0))
        assertTrue(GamePage.download(discs = 2, missing = 1, downloading = false))
        assertFalse(GamePage.download(discs = 2, missing = 1, downloading = true)); assertFalse(GamePage.download(discs = 2, missing = 0, downloading = false))
        // A game of one file is downloaded under "On server" only.
        assertFalse(GamePage.download(discs = 1, missing = 1, downloading = false))
    }

    @Test
    fun `on a game's details left and right go along the row of buttons, and the page opens with the highlight on the save in use`() {
        val rows = listOf(rowOf("state", 10, state = true), rowOf("used", 9, current = true), rowOf("old", 5))
        // As the page opens: the save in use; with none in use the first row; with no rows "Delete"; with nothing else "Also in".
        assertEquals(GamePage.rowId(rows[1]), GamePage.main(true, false, rows, emptyList())); assertEquals(GamePage.rowId(rows[2]), GamePage.main(true, false, rows.drop(2), emptyList()))
        assertEquals("delete", GamePage.main(true, true, emptyList(), listOf("pokedaisy"))); assertEquals("download", GamePage.main(false, true, emptyList(), emptyList()))
        assertEquals("also:pokedaisy", GamePage.main(false, false, emptyList(), listOf("pokedaisy"))); assertNull(GamePage.main(false, false, emptyList(), emptyList()))
        // From a game of the list view: "Delete" or "Download", else the first save.
        assertEquals("delete", GamePage.entry(true, false, rows, emptyList())); assertEquals(GamePage.rowId(rows[0]), GamePage.entry(false, false, rows, emptyList()))
        // Left and right go to the button beside, and stop at the ends; from anywhere else on the page they lead nowhere.
        val row = listOf("also:pokedaisy", "download", "delete")
        assertEquals("download", GamePage.beside("delete", right = false, row)); assertEquals("delete", GamePage.beside("download", right = true, row)); assertEquals("also:pokedaisy", GamePage.beside("download", right = false, row))
        assertNull(GamePage.beside("delete", right = true, row)); assertNull(GamePage.beside("also:pokedaisy", right = false, row)); assertNull(GamePage.beside("save:x", right = true, row)); assertNull(GamePage.beside(null, right = false, row))
    }

    @Test
    fun `on a game's page the bottom card is kept to that game and its emulator, and a stop shows the game`() {
        fun status(title: String, state: GameState, source: String? = null) = saveOf(title, state, source)
        val tiles = listOf(BottomCards.SaveTile("11:10 AM", THIS_DEVICE, "8 KB", Choice.MINE), BottomCards.SaveTile("11:02 AM", "Nova", "8 KB", Choice.THEIRS))
        val file = BottomCards.GameFile("gba/Astro Boy (USA).gba", "Astro Boy (USA)", "gba", 8L shl 20, why = "Not enough storage", noRoom = true)
        val mine = status("Zelda", GameState.CONFLICT)
        val game = GamePage.scope("retroarch", "gba/Zelda.gba", "Zelda (USA)", listOf(mine), listOf(rowOf("s", 9, state = true), rowOf("a", 5, current = true, status = mine)), emptyList()).copy(romIds = setOf(5))
        assertEquals(BottomCards.OneGame("retroarch", "gba/Zelda.gba", "Zelda", "Game.srm", setOf("|gba/Zelda"), emptyList(), setOf(5)), game)
        val all = BottomCards.Facts(
            decisions = listOf(BottomCards.Decision(mine, tiles, "retroarch"), BottomCards.Decision(status("Mario", GameState.HELD), tiles, "retroarch"), BottomCards.Decision(status("Zelda", GameState.CONFLICT, "pokedaisy"), tiles, "pokedaisy")),
            locked = listOf(BottomCards.Emulator("retroarch", "RetroArch"), BottomCards.Emulator("ppsspp", "PPSSPP")), standing = LookEnd.NO_ANSWER,
            moving = Engine.MovingSave(true, "Mario", "Mario.srm", "retroarch", 6), ticked = BottomCards.Ticked(3, 24L shl 20, null, "ROMs"),
            failedDownloads = listOf(file), failedSyncs = listOf(BottomCards.Failed(status("Zelda", GameState.FAILED), "retroarch"), BottomCards.Failed(status("Tetris", GameState.FAILED), "retroarch")),
            off = listOf(BottomCards.Emulator("retroarch", "RetroArch")), gameOpen = BottomCards.GameSave("Zelda (USA)", "Zelda.srm", mine),
        )
        val here = BottomCards.all(all.copy(files = mapOf(movedKey("retroarch", 5) to "Zelda.srm")), null, game)
        assertEquals("", BottomCards.all(all, null, game).single { it.kind == K.SERVER_AWAY }.file, "a name that is not known to be that of the file here")
        // The order is the emulator's page's, kept to this game and its emulator; "Game still open" comes before a download that failed.
        assertEquals(listOf(K.CHOICE, K.LOCKED, K.GAME_OPEN, K.DOWNLOAD_FAILED, K.SERVER_AWAY, K.SYNC_FAILED), here.map { it.kind })
        assertEquals(here.map { it.kind }.sorted(), here.map { it.kind })
        // Nothing of another game, of another emulator's save of this game, or of the emulator's own page: no games ticked, no "Sync off".
        assertEquals(listOf("Zelda", "RetroArch", "Zelda", "Astro Boy", "Zelda", "Zelda"), here.map { it.name })
        // The choice: the game and the save's file name, "Two different saves", "Pick the one to play · Both are kept", and the two saves to press.
        fun said(card: BottomCards.Card) = listOf(card.name, card.file, card.first, card.second, card.button)
        assertEquals(listOf("Zelda", "Zelda.srm", "Two different saves", "Pick the one to play · Both are kept", null), said(here[0])); assertEquals(tiles, here[0].saves); assertEquals(BottomCards.Act.Saves, BottomCards.act(here[0]))
        // In the three stops the card shows the game and the save's file name on its left, and nothing to press.
        assertEquals(listOf("Zelda", "Zelda.srm", "Game still open", "Close it to restore", null), said(here[2]))
        assertEquals(listOf("Zelda", "Zelda.srm", "Server not reached", "Saves sync when it is back", null), said(here[4])); assertEquals(BottomCards.Picture.GAME, here[4].picture)
        assertEquals(listOf("Zelda", "Zelda.srm", "Sync failed", "Trying again by itself", null), said(here[5]))
        for (stop in listOf(here[2], here[4], here[5])) { assertFalse(stop.pressable); assertNull(BottomCards.act(stop)) }
        // On every other page the server's stop is the server's.
        assertEquals("Server", BottomCards.all(all).single { it.kind == K.SERVER_AWAY }.name)
        // A save of this game that moves is shown; another game's is not.
        assertEquals(0, here.count { it.kind == K.MOVING }); assertEquals(1, BottomCards.all(all.copy(moving = Engine.MovingSave(true, "Zelda", "Zelda.srm", "retroarch", 5)), null, game).count { it.kind == K.MOVING })
        // The frame hands the page's game to the card.
        val main = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        assertTrue("val onGame = PageCards.game.takeIf { screen.startsWith(\"game|\") }" in main && "\"game\"" in main.substringAfter("val UNDER_CARD").substringBefore("\n"))
    }

    @Test
    fun `a restore that cannot start says Game still open, and one that failed says Not restored with the one reason`() {
        val save = BottomCards.GameSave("Armored Core 3 (USA)", "Mcd001.ps2", null, NotRestored.FOLDER)
        try {
            // Failed: the game, "Not restored" and the one reason. Nothing to press, and a red mark that shows what failed.
            PageCards.failed(save, now = 10_000)
            val card = BottomCards.first(BottomCards.Facts(notRestored = PageCards.notRestored, failedDownloads = listOf(BottomCards.GameFile("ps2/a.iso", "A", "ps2", 5, why = "No space"))))!!
            assertEquals(listOf("Armored Core 3", "Mcd001.ps2", "Not restored", "Save folder not reached", null), listOf(card.name, card.file, card.first, card.second, card.button))
            assertFalse(card.pressable); assertNull(BottomCards.act(card)); assertEquals(Sign.NOT_RESTORED, card.sign)
            // It goes with the next press; the press that asked for the restore is not that one.
            PageCards.pressed(now = 10_100); assertNotNull(PageCards.notRestored); PageCards.pressed(now = 11_000); assertNull(PageCards.notRestored)
        } finally { PageCards.pressed(now = Long.MAX_VALUE) }
        assertEquals("Server not reached", BottomCards.restoreReason(NotRestored.NO_ANSWER)); assertEquals("The memory card could not be opened", BottomCards.restoreReason(NotRestored.CARD)); assertEquals("The save could not be put back", BottomCards.restoreReason(null))
        assertEquals("The server's copy did not match its record", BottomCards.restoreReason(NotRestored.other("The server's copy did not match its record"))); assertEquals("The action could not be completed", BottomCards.restoreReason(NotRestored.other("The action could not be completed. Try again")))
        // Each of the three cards of something that failed carries a red mark of its own.
        val marks = listOf(Sign.NOT_DOWNLOADED, Sign.NOT_RESTORED, Sign.NOT_DELETED)
        assertTrue(marks.all { it.tone == SignTone.NEEDS }); assertEquals(3, marks.map { it.icon }.toSet().size)
        // Still open: "Game still open", "Close it to restore", nothing to press; it comes before a download that failed and after what the emulator needs.
        val open = BottomCards.Facts(gameOpen = save.copy(why = null), failedDownloads = listOf(BottomCards.GameFile("ps2/a.iso", "A", "ps2", 5, why = "No space")))
        val first = BottomCards.first(open)!!
        assertEquals(listOf("Armored Core 3", "Mcd001.ps2", "Game still open", "Close it to restore", null), listOf(first.name, first.file, first.first, first.second, first.button))
        assertEquals(Sign.GAME_OPEN, first.sign); assertEquals(SignTone.NEEDS, first.sign.tone); assertEquals(listOf(K.GAME_OPEN, K.DOWNLOAD_FAILED), BottomCards.all(open).map { it.kind })
        // How a restore ends is one of three, and the game still open is not a failure: the row shows "Restore" again and never "Restored".
        retroArchOpen()
        val row = historyNow().first { it.current }
        assertEquals("This save cannot be restored", (engine.restoreEnd(HistoryRow("x", false, "Game.srm", "mGBA", 5, null, 8)) as RestoreEnd.Failed).why.words)
        val games = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/Games.kt").readText().replace("\r\n", "\n")
        val restore = games.substringAfter("internal fun restoreNow(").substringBefore("\n}\n")
        assertTrue("RestoreEnd.GameOpen -> PageCards.gameOpen = save" in restore && "is RestoreEnd.Failed -> PageCards.failed(save.copy(why = end.why))" in restore && row.status != null)
        // The card goes when the game is closed, and when the game's details are left; the restore does not start by itself.
        val view = games.substringAfter("internal fun gameView(").substringBefore("\n}\n")
        assertTrue("engine.restoreBlocked(status) }.getOrNull() } == null) { PageCards.gameOpen = null; break }" in view && "onDispose { PageCards.gameOpen = null }" in view && "restoreNow(" !in view)
    }

    @Test
    fun `a disc that downloads is shown on its game's page by the game, the disc and its size, with Cancel`() {
        val discs = listOf("psx/Alone (Disc 1).chd", "psx/Alone (Disc 2).chd")
        val game = BottomCards.OneGame("retroarch", discs[0], "Alone in the Dark", "Alone.srm", emptySet(), discs, setOf(7, 8))
        val facts = BottomCards.Facts(download = BottomCards.Download(BottomCards.GameFile(discs[1], "Alone (Disc 2)", "psx", 560L shl 20), 1, 1, 0.4f))
        val card = BottomCards.first(facts, null, game)!!
        assertEquals(listOf("Alone in the Dark", "Disc 2 · 560 MB", "Downloading", "Cancel"), listOf(card.name, card.file, card.first, card.button))
        assertTrue(card.bar); assertEquals(0.4f, card.fraction); assertEquals(Sign.DOWN, card.sign); assertEquals(BottomCards.Act.Cancel(discs[1]), BottomCards.act(card))
        // On the emulator's page the same download is the queue's card.
        assertEquals("Downloading 1 of 1", BottomCards.first(facts, "retroarch")!!.first)
        // Another game's download is the queue's card on this page too.
        assertEquals("Downloading 1 of 1", BottomCards.first(facts, null, game.copy(discs = listOf("psx/Other.chd")))!!.first)
    }

    @Test
    fun `the bottom card stands aside while the keyboard is open`() {
        val card = BottomCards.first(BottomCards.Facts(ticked = BottomCards.Ticked(2, 16L shl 20, null, "ROMs")), "retroarch")!!
        assertEquals(card, BottomCards.up(card, "emu|retroarch", keyboard = false)); assertNull(BottomCards.up(card, "emu|retroarch", keyboard = true))
        assertNull(BottomCards.up(card, "pairing", keyboard = false)); assertNull(BottomCards.up(null, "home", keyboard = false))
        val main = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/MainActivity.kt").readText()
        assertTrue("val typing = WindowInsets.ime.getBottom(" in main && "BottomCards.up(BottomCards.shown(up, justMoved), screen, typing)" in main)
    }
}

/** The kinds of the bottom card, by a short name. */
private typealias K = BottomCards.Kind
