package io.github.anakin06labs.pixelrelay.app

import android.content.Intent
import android.net.ConnectivityManager
import android.os.Looper
import org.junit.Rule
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The service that keeps saves in step while the app is not on the screen (PR-SYNC-2, PR-SYNC-7), run whole on a stand-in
 * for Android with a stand-in for the server: when it starts a look by itself, when it only asks the server its one short
 * question, and what Sync, Pause and Resume do when they reach it. A look is told by what it does: a save that waited is sent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidWatch::class])
class SyncServiceTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val app get() = RuntimeEnvironment.getApplication()
    private val server = FakeServer().apply { games += FakeServer.Game(5, "gba", "Game"); games += FakeServer.Game(6, "gba", "Other") }
    private lateinit var engine: Engine
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val shelf: File = Files.createTempDirectory("shelf").toFile()
    private var running: ServiceController<SyncService>? = null

    private fun contents(name: String) = ByteArray(64) { (name.hashCode() shr (it % 4 * 8)).toByte() }

    /** The game's save as RetroArch left it some minutes ago. */
    private fun played(seed: Int) = File(saves, "mGBA/Game.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }

    private fun until(what: String, seconds: Int = 30, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what. Asked: ${server.asked.takeLast(8)}, said: ${engine.activity.entries().take(5).map { it.second }}" }; Thread.sleep(40) }
    }

    /** Waits long enough for a look that was asked for to have been made, and for what it would have sent to be there. */
    private fun quiet() { Thread.sleep(900); until("the look is over") { !engine.snapshot.value.running }; Thread.sleep(300) }

    private fun start(): SyncService = Robolectric.buildService(SyncService::class.java).also { running = it }.create().get()
    private fun tell(service: SyncService, action: String) = service.onStartCommand(Intent(app, SyncService::class.java).setAction(action), 0, 1)
    private fun screen(action: String) { app.sendBroadcast(Intent(action)); shadowOf(Looper.getMainLooper()).idle() }

    /** A service that has made its first look: the game's save is on the server, and the device and the server agree. */
    private fun settled(): SyncService {
        played(3); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        val service = start()
        until("the save that waited is sent") { server.uploads == 1 && !engine.snapshot.value.running && engine.store.firstSyncDone }
        return service
    }

    @Before
    fun setUp() {
        Engine.filesAllowed = true
        Engine.transport = server
        io.github.anakin06labs.pixelrelay.core.Ties.settledMillis = 0
        engine = Engine.forTest(app)
        Emulators.listForTest = { null }
        Emulators.forgetForTest(app)
        engine.connect("http://server.test", "token", "this-device")
        engine.store.setupDone = true
        engine.unlockedForTest = true
        server.sameHere = { system, name -> File(shelf, "$system/$name.gba").takeIf { it.isFile }?.readBytes() }
        for (game in server.games) File(shelf, "${game.system}/${game.name}.gba").apply { parentFile.mkdirs(); writeBytes(contents(game.name)) }
        engine.library.useFolder(shelf.path); engine.library.refreshNow()
    }

    @After
    fun tearDown() {
        runCatching { running?.destroy() }
        SyncService.listMillis = 30_000L; SyncService.unseenMillis = 120_000L; SyncService.unlockMillis = 120_000L; ProtectedAccess.wayForTest = null; ProtectedAccess.shut = false; Engine.installedForTest = null; Foreground.frontForTest = null; Engine.lookEveryMillis = 30_000L; Engine.transport = null; Engine.filesAllowed = null
    }

    // ---- PR-SYNC-2: a save this device was not told of ----

    @Test
    fun `with Disko switched off a save another device sent is noticed while a game is open`() {
        SyncService.listMillis = 300; engine.store.setFlag("openOff", true); Foreground.frontForTest = { "com.retroarch.aarch64" }
        settled(); quiet()
        server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { (it * 7 % 250 + 1).toByte() })
        until("the newer save is found") { engine.snapshot.value.statuses.any { it.state == io.github.anakin06labs.pixelrelay.core.GameState.WAITING_FOR_EMULATOR } }
    }

    /**
     * How long a save from another device takes, with the app's own waits, on a device where going through every emulator is slow, as it is
     * where their folders are behind the unlock: until it is in place, until it is said to be, and until the record says so.
     */
    private fun arrives(rom: Long, slot: String, name: String, seed: Int, file: File, ready: ByteArray): Triple<Long, Long, Long> {
        val save = ByteArray(400) { (it * seed % 250 + 1).toByte() }; val key = { engine.snapshot.value.statuses.singleOrNull { engine.romIdOf(it) == rom } }
        val lines = engine.record.lines().size; val was = file.lastModified(); val began = System.currentTimeMillis(); server.hold(rom, slot, name, if (ready.isEmpty()) save else ready); var placed = 0L
        until("it is in place") { file.lastModified() != was && file.length() == 400L }; placed = System.currentTimeMillis() - began; Thread.sleep(20); assertTrue(file.readBytes().contentEquals(save))
        until("it is said to be") { key()?.state == io.github.anakin06labs.pixelrelay.core.GameState.RECEIVED }; val said = System.currentTimeMillis() - began
        until("the record says it") { engine.record.lines().drop(lines).any { it.step == io.github.anakin06labs.pixelrelay.core.Step.PLACED } }
        val steps = engine.record.lines().drop(lines).filter { it.step == io.github.anakin06labs.pixelrelay.core.Step.RECEIVED || it.step == io.github.anakin06labs.pixelrelay.core.Step.PLACED }
        assertEquals(listOf(io.github.anakin06labs.pixelrelay.core.Step.RECEIVED, io.github.anakin06labs.pixelrelay.core.Step.PLACED), steps.map { it.step }, "$steps")
        return Triple(placed, said, steps[1].at - steps[0].at)
    }

    @Test
    fun `a save from another device waits for no other emulator, is in place at once, and is said to be`() {
        val slow = listOf("ppsspp", "azahar", "dolphin", "gopher64"); val poke = Files.createTempDirectory("poke").toFile(); var looked = 0
        File(poke, "Other.sav").apply { writeBytes(ByteArray(400) { (it * 3 % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }
        engine.pairedForTest = true; engine.treeForTest = { path -> if (slow.none { "/$it/" in path }) null else object : io.github.anakin06labs.pixelrelay.core.SaveTree by io.github.anakin06labs.pixelrelay.core.FileTree(Files.createTempDirectory("slow").toFile()) { override fun files(): Map<String, Long> { looked++; Thread.sleep(700); return emptyMap() } } }
        for (id in slow) engine.give(id, "/storage/emulated/0/Android/data/$id/files", id)
        engine.give("pokedaisy", poke.path, "PokeDaisy"); SyncService.listMillis = 300; played(3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); start(); until("both are sent", 60) { server.uploads == 2 && !engine.snapshot.value.running && !engine.wholeOwed() }
        until("a whole look is over") { engine.sync(); true }; Thread.sleep(1_500); until("it is quiet") { !engine.snapshot.value.running && !engine.busy }; looked = 0
        val out = StringBuilder(); val times = mutableListOf<Triple<Long, Long, Long>>()
        times += arrives(5, "pixelrelay@mGBA", "Game.srm", 7, File(saves, "mGBA/Game.srm"), ByteArray(0)).also { out.append("RetroArch $it, looked $looked\n") }
        Thread.sleep(1_500); until("it is quiet") { !engine.snapshot.value.running && !engine.busy }; looked = 0
        val daisy = SaveSources.under("pokedaisy").first(); val packed = server.saves.first { it.romId == 6L }.let { if (it.data.size != 400) io.github.anakin06labs.pixelrelay.core.SaveBundle.pack(mapOf(io.github.anakin06labs.pixelrelay.core.SaveBundle.unpack(it.data).keys.single() to ByteArray(400) { n -> (n * 9 % 250 + 1).toByte() })) else ByteArray(0) }
        times += arrives(6, engine.slotOf(daisy), server.saves.first { it.romId == 6L }.fileName, 9, File(poke, "Other.sav"), packed).also { out.append("PokeDaisy $it, looked $looked\n") }
        File("build/arrival.txt").writeText(out.toString())
        for ((placed, said, record) in times) { assertTrue(placed < 2_500, "in place after $placed ms: $out"); assertTrue(said < 2_500, "said after $said ms: $out"); assertTrue(record < 1_000, "the record says it came to rest $record ms after it had come: $out") }
        assertEquals(0, looked, "another emulator was gone through")
    }

    // ---- PR-SYNC-2.10, PR-DISKO-1.13: games and saves in one folder ----

    /** melonDS keeps its saves beside the games, as it does by itself. The service runs, and both are in step. */
    private fun besideTheGames(): Pair<File, String> {
        AndroidWatch.clear(); val nds = File(shelf, "nds").apply { mkdirs() }
        server.games += FakeServer.Game(8, "nds", "Fourth"); File(nds, "Fourth.nds").writeBytes(contents("Fourth")); server.gameData["Fourth"] = contents("Fourth"); engine.library.refreshNow()
        val save = File(nds, "Fourth.sav").apply { writeBytes(ByteArray(400) { (it * 3 % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }
        engine.give("melonds", nds.path, "melonDS"); start(); until("the save that waited is sent") { server.saves.any { it.romId == 8L } && !engine.snapshot.value.running && engine.store.firstSyncDone }; quiet()
        return save to engine.library.flow.value.games.first { it.title == "Fourth" }.key
    }

    @Test
    fun `app storage that is out of reach is tried for again by itself while the screen is on, and as a network comes back`() {
        File(app.noBackupFilesDir, "bridge-key.pem").apply { parentFile?.mkdirs(); writeText("key") }; shadowOf(app).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS)
        val opens = java.util.concurrent.atomic.AtomicInteger()
        ProtectedAccess.wayForTest = object : DeviceWay {
            override fun port(context: android.content.Context) = 37_000
            override fun pairingPort(context: android.content.Context) = null
            override fun shell(port: Int, command: String, connectMillis: Int, answerMillis: Int): String { if (port == 5555) throw java.net.ConnectException("Connection refused"); opens.incrementAndGet(); return "ok" }
            override fun pair(port: Int, code: String) {}
            override fun pause(millis: Long) {}
            override fun onWifi(context: android.content.Context) = true
        }
        SyncService.unlockMillis = 300; settled(); quiet(); val before = opens.get(); Thread.sleep(900); assertEquals(before, opens.get(), "tried for although nothing is out of reach")
        val from = server.asked.size; ProtectedAccess.shut = true; until("it is tried for") { !ProtectedAccess.shut }; until("a look follows") { server.asked.size > from }
        running!!.destroy(); running = null; SyncService.unlockMillis = 120_000L; start(); quiet(); ProtectedAccess.shut = true
        shadowOf(app.getSystemService(android.net.ConnectivityManager::class.java)).networkCallbacks.single().onAvailable(org.robolectric.shadows.ShadowNetwork.newInstance(78)); until("it is tried for as a network is back", 10) { !ProtectedAccess.shut }
        // Not over a game: Android may ask about the network as it is tried for. It is, as soon as the emulator is left, and once.
        running!!.destroy(); running = null; SyncService.unlockMillis = 300; engine.store.setFlag("openOff", true); Foreground.frontForTest = { "com.retroarch.aarch64" }; start(); quiet(); ProtectedAccess.shut = true
        val during = opens.get(); repeat(60) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); Thread.sleep(40) }; SyncService.unlockMillis = 120_000L; Thread.sleep(500); assertEquals(during, opens.get(), "tried for over a game"); assertTrue(ProtectedAccess.shut)
        Foreground.frontForTest = { "a.launcher" }; until("it is tried for as the emulator is left", 10) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); !ProtectedAccess.shut }
    }

    @Test
    fun `a locked emulator is asked about while it is open and its save goes up during the game, and not while the server is away`() {
        // The app's own patience with a break, only shorter.
        engine = Engine.forTest(app, io.github.anakin06labs.pixelrelay.core.Calm(12_000, 0, 0) { System.nanoTime() / 1_000_000 }).also { it.unlockedForTest = true }; engine.library.refreshNow()
        val own = Files.createTempDirectory("poke").toFile(); val file = File(own, "Other.sav"); fun writes(seed: Int) { file.writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 3_000) }; writes(3)
        val name = Emulators.known.first { it.id == "pokedaisy" }.packages.first(); val folder = "/storage/emulated/0/Android/data/$name/files/saves"; val asked = java.util.concurrent.atomic.AtomicInteger()
        shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply { packageName = name; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = name; this.name = "PokeDaisy"; flags = android.content.pm.ApplicationInfo.FLAG_INSTALLED } }); Emulators.forgetForTest(app)
        engine.pairedForTest = true; engine.treeForTest = { if (it.startsWith(folder)) { asked.incrementAndGet(); io.github.anakin06labs.pixelrelay.core.FileTree(own) } else null }; engine.store.setFlag("openOff", true)
        engine.give("pokedaisy", folder, "PokeDaisy"); engine.giveStatesOf("pokedaisy", Files.createTempDirectory("states").toFile().path); Foreground.frontForTest = { "a.launcher" }; start(); until("the save that waited is sent") { server.uploads == 1 && !engine.snapshot.value.running && engine.store.firstSyncDone }; quiet()
        fun pass(seconds: Int) { val end = System.currentTimeMillis() + seconds * 1_000L; while (System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); Thread.sleep(40) } }
        // At home: noticed while it is open, and up within seconds.
        running!!.destroy(); running = null; Foreground.frontForTest = { name }; start(); pass(6); assertTrue(ProtectedAccess.kept); val began = System.currentTimeMillis(); writes(5)
        until("it goes during the game") { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); server.uploads == 2 }; val took = System.currentTimeMillis() - began; assertTrue(took < 12_000, "$took ms")
        // A short break of the connection at home, which is not said: what is saved in it is noticed as ever, and is not called synced before it is up.
        fun mark() = engine.tiles().single { it.id == "pokedaisy" }.mark
        quiet(); assertEquals(Engine.Mark.SYNCED, mark())
        server.down = true; engine.serverMoved(); assertTrue(engine.away && !engine.standing.away); writes(6); until("it is noticed", 10) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); mark() != Engine.Mark.SYNCED }
        repeat(25) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); Thread.sleep(40); assertTrue(mark() != Engine.Mark.SYNCED, "called synced in the break") }; assertFalse(engine.standing.away); assertTrue(ProtectedAccess.kept)
        server.down = false; io.github.anakin06labs.pixelrelay.core.Reach.forget(); if (engine.serverMoved()) engine.sync()
        until("it goes after the break", 40) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); val said = mark(); (server.uploads == 3).also { up -> assertTrue(up || said != Engine.Mark.SYNCED, "called synced before it is up") } }; quiet()
        // Away, still in the game, for so long that it is said. Nothing is kept open, and its folder is not asked about.
        server.down = true; engine.serverMoved(); until("it is said") { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); engine.standing.away }; pass(4); assertFalse(ProtectedAccess.kept, "debugging stays on through the game"); val from = asked.get(); writes(7); pass(8); assertEquals(from, asked.get(), "its folder was asked about with nowhere to send a save")
        // The server is back in the middle of the game: asked about as before, and what was saved meanwhile goes.
        server.down = false; io.github.anakin06labs.pixelrelay.core.Reach.forget(); SyncService.listMillis = 300; running!!.destroy(); running = null; start()
        until("it goes as the server is back", 40) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); server.uploads == 4 }; pass(4); assertTrue(ProtectedAccess.kept)
    }

    @Test
    fun `without Usage access an emulator nobody tells of is asked about now and then and as the screen goes off, and looked at alone when it saved`() {
        val poke = Files.createTempDirectory("poke").toFile(); val file = File(poke, "Other.sav"); fun writes(seed: Int) { file.writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 3_000) }
        fun usage(mode: Int) = shadowOf(app.getSystemService(android.app.AppOpsManager::class.java)).setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), app.packageName, mode)
        fun whole(from: Int) = server.asked.drop(from).count { it.startsWith("GET /api/platforms") }
        Foreground.frontForTest = null; usage(android.app.AppOpsManager.MODE_IGNORED); writes(3); engine.give("pokedaisy", poke.path, "PokeDaisy"); start()
        until("the save that waited is sent") { server.uploads == 1 && !engine.snapshot.value.running && engine.store.firstSyncDone }; quiet()
        // As the screen goes off, once.
        Thread.sleep(3_500); writes(5); var from = server.asked.size; screen(Intent.ACTION_SCREEN_OFF); until("it goes as the screen goes off", 15) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); server.uploads == 2 }; assertEquals(0, whole(from), "everything was looked at"); screen(Intent.ACTION_SCREEN_ON); quiet()
        // While the screen is on, now and then: no more often than that, and with nothing new no look follows.
        running!!.destroy(); running = null; SyncService.unseenMillis = 700; start(); quiet(); Thread.sleep(1_000); from = server.asked.size; val asked = engine.unseenAsked; Thread.sleep(3_500)
        assertTrue(engine.unseenAsked - asked in 3..6, "asked ${engine.unseenAsked - asked} times"); assertEquals(0, server.asked.drop(from).count { it.startsWith("GET /api/saves") }, "a look with nothing new")
        writes(7); until("it goes while the screen is on", 15) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); server.uploads == 3 }; assertEquals(0, whole(from), "everything was looked at")
        // Told by Android which app is in front, nothing of this runs; nor behind the unlock while no connection stands.
        usage(android.app.AppOpsManager.MODE_ALLOWED); Thread.sleep(800); val then = engine.unseenAsked; Thread.sleep(1_600); assertEquals(then, engine.unseenAsked)
        usage(android.app.AppOpsManager.MODE_IGNORED); engine.pairedForTest = true; engine.treeForTest = { null }; engine.give("pokedaisy", "/storage/emulated/0/Android/data/pokedaisy/files", "PokeDaisy"); Thread.sleep(800); val locked = engine.unseenAsked; Thread.sleep(1_600); assertEquals(locked, engine.unseenAsked)
    }

    @Test
    fun `a game that is copied into a games folder is noticed once it is whole`() {
        settled(); quiet(); val game = File(shelf, "gba/Other.gba"); val whole = game.readBytes(); assertTrue(game.delete()); engine.library.refreshNow()
        fun here() = engine.library.flow.value.games.any { it.title == "Other" && it.here }
        assertTrue(!here()); quiet()
        // As a file manager or a shell copies it: made, written, and closed at the end.
        // Android's clock goes as this computer's does: the app waits by the one and asks by the other how long ago the games were read.
        fun passes(millis: Long) { var at = System.currentTimeMillis(); val end = at + millis; while (at < end) { Thread.sleep(20); val now = System.currentTimeMillis(); org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(now - at)); at = now } }
        game.writeBytes(whole.copyOf(20)); AndroidWatch.happens(game, android.os.FileObserver.CREATE); passes(1_500); assertTrue(!here(), "half a game was taken for one")
        game.writeBytes(whole); AndroidWatch.happens(game, android.os.FileObserver.CLOSE_WRITE)
        until("the game is here") { passes(100); here() }
    }

    @Test
    fun `a game whose save lies beside it is seen to start, also after the watch on the saves was set anew`() {
        val (save, game) = besideTheGames(); val since = System.currentTimeMillis()
        // Recorded on a handheld: another folder came into use, and from then on nothing was heard of the games in the folder of both.
        played(3); engine.give(Engine.RETROARCH, saves.path, "RetroArch"); engine.ask(null); tell(running!!.get(), SyncService.ACTION_SYNC); until("RetroArch's saves are watched too") { AndroidWatch.watched(File(saves, "mGBA")) }; quiet()
        AndroidWatch.happens(save, android.os.FileObserver.OPEN); Thread.sleep(200)
        assertTrue(engine.play.openedSince(game, since), "the emulator opened the game's save, and the app did not hear of it")
    }

    @Test
    fun `a save that lies beside its game is heard as it is written, also after the watch on the games was set anew`() {
        val (save, _) = besideTheGames(); val sent = server.uploads
        // Another game came: the games are watched anew, as on the other handheld, where the saves of that folder went unheard.
        File(shelf, "gba/Third.gba").writeBytes(ByteArray(64) { 9 }); engine.library.refreshNow(); quiet(); assertEquals(sent, server.uploads)
        // Its emulator is on the screen, as when a game saves.
        Foreground.frontForTest = { "me.magnum.melonds" }; save.writeBytes(ByteArray(400) { (it * 7 % 250 + 1).toByte() }); assertTrue(AndroidWatch.happens(save, android.os.FileObserver.CLOSE_WRITE), "nobody hears of a save that is written")
        // Android's clock stands still in these tests, and the look is asked for some seconds after the write: it is moved on as time passes.
        until("the new save goes up", 12) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40)); server.uploads == sent + 1 }
    }

    // ---- PR-SYNC-7: it runs, and looks as it starts ----

    @Test
    fun `the service looks as it starts, with nothing pressed, and a save that waited is sent`() {
        played(3); engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        assertEquals(0, server.uploads)
        start()
        until("the save that waited is sent") { server.uploads == 1 }
        assertTrue(server.saves.any { it.romId == 5L })
    }

    @Test
    fun `started in the middle of a game Disko is back by himself, though Android tells of no app being opened`() {
        settled(); quiet(); running?.destroy(); running = null; OpenDisko.reset()
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); Feedback.appOnScreen = false
        shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply {
            packageName = "com.retroarch.aarch64"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.retroarch.aarch64"; name = "RetroArch"; flags = android.content.pm.ApplicationInfo.FLAG_INSTALLED }
        }); Emulators.forgetForTest(app)
        Foreground.frontForTest = { "com.retroarch.aarch64" }
        start()
        until("Disko stands over the emulator") { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); OpenDisko.emulator == Engine.RETROARCH && OpenDisko.said != null }
        OpenDisko.reset()
    }

    @Test
    fun `ended by Android in the middle of a game he is back with that game and what waits for it at once, whatever is read late, and though the first look never ends`() {
        settled(); quiet(); OpenDisko.reset(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); Feedback.appOnScreen = false; val name = "com.retroarch.aarch64"; val shown = java.util.Collections.synchronizedList(mutableListOf<String>())
        shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply { packageName = name; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = name; this.name = "RetroArch"; flags = android.content.pm.ApplicationInfo.FLAG_INSTALLED } }); Emulators.forgetForTest(app)
        fun shows() = OpenDisko.shows
        // What he says and shows is told as it is when the wait is given up, not as it was when the wait began.
        fun pass(what: String, seconds: Int = 30, so: () -> Boolean): Long {
            val began = System.currentTimeMillis()
            try { until(what, seconds) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); shows()?.let { "${it.kind} ${it.title} ${it.say}" }?.let { if (shown.lastOrNull() != it) shown += it }; so() } }
            catch (gaveUp: IllegalStateException) { throw IllegalStateException("${gaveUp.message}\nHe says ${OpenDisko.said} of ${shows()?.game}; ${engine.toldFrom(Engine.RETROARCH)}; shown $shown") }
            return System.currentTimeMillis() - began
        }
        val started = mutableListOf<Engine>()
        fun begins(): Engine { running?.let { old -> running = null; runCatching { old.destroy() } }; OpenDisko.reset(); shown.clear(); return Engine.forTest(app).also { it.unlockedForTest = true; engine = it; started += it } }
        val game = engine.library.flow.value.games.first { it.title == "Game" }; val over = java.util.concurrent.CountDownLatch(1)
        // Another game of the emulator has a newer save on the server too, and so has the one that is played.
        server.hold(6, "pixelrelay@mGBA", "Other.srm", ByteArray(400) { (it * 3 % 250 + 1).toByte() }); File(saves, "mGBA/Other.srm").let { file -> until("the other game's save is here") { engine.sync(); file.isFile } }
        val gate = java.util.concurrent.atomic.AtomicReference<String?>("run 0"); Foreground.stayedForTest = { _, _ -> true }
        try {
            Diag.keepIn(app, engine.store); begins().runOfForTest = { gate.get() }; engine.library.refreshNow(); Foreground.frontForTest = { name }; start(); pass("he stands over the emulator") { OpenDisko.emulator == Engine.RETROARCH && OpenDisko.said != null }; engine.play.opened(game.key, System.currentTimeMillis())
            server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { (it * 7 % 250 + 1).toByte() }); server.hold(6, "pixelrelay@mGBA", "Other.srm", ByteArray(400) { (it * 9 % 250 + 1).toByte() }); running!!.get().onStartCommand(Intent(app, SyncService::class.java).setAction(SyncService.ACTION_SYNC), 0, 7)
            pass("he names the game, and the newer save that waits") { shows()?.game == game.key && shows()?.say == Engine.Light.Say.NEWER }; pass("it is noted") { "run 0\n${game.key}\n" in engine.store.text("playing:${Engine.RETROARCH}").orEmpty() }
            // Other emulators whose folders are behind the unlock, and none of them ever answers: the first look has no end.
            for (id in listOf("azahar", "dolphin", "gopher64", "pokedaisy")) engine.give(id, "/storage/emulated/0/Android/data/$id/files", id)
            fun ended(runAfter: Long, readAfter: Long, run: String) {
                begins(); val began = System.currentTimeMillis(); engine.runOfForTest = { run.takeIf { System.currentTimeMillis() - began >= runAfter } }; engine.library.readForTest = { Thread.sleep(readAfter) }; engine.pairedForTest = true
                engine.treeForTest = { object : io.github.anakin06labs.pixelrelay.core.SaveTree by io.github.anakin06labs.pixelrelay.core.FileTree(saves) { override fun files(): Map<String, Long> { over.await(); return emptyMap() } } }; start()
                val took = pass("$run, asked for after $runAfter ms, games read after $readAfter ms: he is back with the game and the newer save", 8) { shows()?.game == game.key && shows()?.title == "Game" && shows()?.say == Engine.Light.Say.NEWER && OpenDisko.look == DiskoBubbles.Look.NEEDS }
                assertTrue(shown.none { "NEEDS" in it && " Game " !in it }, "another game's save, or one of no game, was put over it: $shown"); assertTrue(took < 8_000)
            }
            ended(0, 6_000, "run 0"); ended(0, 0, "run 0")
            // RetroArch is opened anew and the game started once more. This app ends seconds after that, while the run is still being asked for.
            for ((round, seconds) in listOf(0L, 5L, 12L).withIndex()) {
                val run = "run ${round + 1}"; val slow = java.util.concurrent.atomic.AtomicBoolean(); begins().runOfForTest = { if (slow.get()) Thread.sleep(20_000); null }; Foreground.frontForTest = { "home" }; engine.library.refreshNow(); start(); Thread.sleep(1_500)
                // Android says of a time before this opening that something else was in front since.
                val opening = System.currentTimeMillis(); Foreground.stayedForTest = { _, since -> since >= opening }; Foreground.frontForTest = { name }; screen(Intent.ACTION_SCREEN_ON); pass("he stands over the emulator") { OpenDisko.emulator == Engine.RETROARCH && OpenDisko.said != null }
                // The other handheld has saved on since: that save waits for the game, as the emulator is open.
                server.hold(5, "pixelrelay@mGBA", "Game.srm", ByteArray(400) { (it * (11 + 2 * round) % 250 + 1).toByte() }); running!!.get().onStartCommand(Intent(app, SyncService::class.java).setAction(SyncService.ACTION_SYNC), 0, 7)
                pass("$run: the newer save waits for its emulator") { engine.snapshot.value.statuses.any { it.title == "Game" && it.state == io.github.anakin06labs.pixelrelay.core.GameState.WAITING_FOR_EMULATOR } }
                slow.set(true); engine.play.opened(game.key, System.currentTimeMillis()); pass("$run: he names it") { shows()?.game == game.key }; pass("$run: it is noted at once", 5) { engine.store.text("playing:${Engine.RETROARCH}").orEmpty().split('\n').let { it.getOrNull(1) == game.key && (it.getOrNull(2)?.toLongOrNull() ?: 0) >= opening } }
                pass("$run: what he shows is in the file") { File(app.filesDir, "diag/routine.log").let { it.isFile && it.lastModified() >= opening && "game being played: ${game.key}" in it.readText().substringAfterLast("retroarch: what was noted") } }
                Thread.sleep(seconds * 1_000); ended(1_000, 4_000, run)
            }
        } finally {
            // The looks that were held are let go, and end here, with this check's server: none of them goes on into the next check and asks a server that is not there.
            over.countDown(); runCatching { until("the looks of the apps that were ended are over", 60) { started.none { it.busy } } }
            Foreground.stayedForTest = null; OpenDisko.reset(); ProtectedAccess.keep(app, false)
        }
    }

    @Test
    fun `until setup is finished the service is not started, and from then on every start of the device starts it`() {
        engine.store.setupDone = false
        runCatching { SyncService.ensureRunning(app) }; runCatching { StartupReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED)) }
        assertNull(shadowOf(app).nextStartedService)
        engine.store.setupDone = true
        runCatching { StartupReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED)) }
        val started = shadowOf(app).nextStartedService
        assertEquals(SyncService::class.java.name, started.component!!.className); assertNull(started.action)
    }

    @Test
    fun `a look or a pause asked for from anywhere in the app reaches the service as its own word`() {
        SyncService.look(app)
        assertEquals(SyncService.ACTION_SYNC, shadowOf(app).nextStartedService.let { assertEquals(SyncService::class.java.name, it.component!!.className); it.action })
        SyncService.send(app, SyncService.ACTION_PAUSE); assertEquals(SyncService.ACTION_PAUSE, shadowOf(app).nextStartedService.action)
        SyncService.send(app, SyncService.ACTION_RESUME); assertEquals(SyncService.ACTION_RESUME, shadowOf(app).nextStartedService.action)
        // The three words are the app's own: no other app's message is taken for one.
        assertTrue(listOf(SyncService.ACTION_SYNC, SyncService.ACTION_PAUSE, SyncService.ACTION_RESUME).all { it.startsWith("io.github.anakin06labs.pixelrelay.") })
    }

    // ---- PR-SYNC-2: when it looks ----

    @Test
    fun `Sync asked of the service is a look at once, and the service stays to be started again`() {
        val service = settled()
        played(4)
        assertEquals(android.app.Service.START_STICKY, tell(service, SyncService.ACTION_SYNC))
        until("the new save is sent") { server.uploads == 2 }
        // A start with no word of its own, as Android makes when it brings the service back, changes nothing that was set.
        assertEquals(android.app.Service.START_STICKY, service.onStartCommand(null, 0, 2))
        assertFalse(engine.store.pausedAll)
    }

    @Test
    fun `Pause from the notification holds every save and says so, and Resume sends what waited`() {
        val service = settled()
        tell(service, SyncService.ACTION_PAUSE)
        assertTrue(engine.store.pausedAll)
        assertEquals("Sync paused on this device.", engine.activity.entries().first().second)
        assertEquals("Resume", SyncService.notification(app, engine.snapshot.value).actions.single().title.toString())
        // A save made while paused stays here, whatever asks for a look.
        played(4); tell(service, SyncService.ACTION_SYNC); quiet()
        assertEquals(1, server.uploads)
        tell(service, SyncService.ACTION_RESUME)
        assertFalse(engine.store.pausedAll)
        until("the save that waited is sent") { server.uploads == 2 }
        assertTrue(engine.activity.entries().any { it.second == "Sync resumed on this device." })
        assertEquals("Pause", SyncService.notification(app, engine.snapshot.value).actions.single().title.toString())
    }

    @Test
    fun `the screen coming on asks the server whether a save changed, and a look follows only when one did`() {
        settled()
        // The first time, the server's list is taken down as it is.
        screen(Intent.ACTION_SCREEN_ON); quiet()
        // A save changed here that nothing has told the app of: only a look through the emulator would find it.
        played(4)
        val before = server.asked.size
        screen(Intent.ACTION_SCREEN_ON)
        until("the server is asked") { server.asked.size > before }
        quiet()
        assertEquals(1, server.uploads, "the screen came on, nothing had changed on the server, and a look was made")
        // Another device sends a save of another game: now there is news, and the look that follows finds the save here as well.
        server.hold(6, "pixelrelay@mGBA", "Other.srm", ByteArray(400) { 9 })
        screen(Intent.ACTION_SCREEN_ON)
        until("the look that follows sends the save") { server.uploads == 2 }
    }

    @Test
    fun `the network coming back asks the same question, and the network that was there at the start is not one coming back`() {
        settled()
        val manager = app.getSystemService(ConnectivityManager::class.java)
        val callback = shadowOf(manager).networkCallbacks.single()
        val there = manager.activeNetwork!!
        screen(Intent.ACTION_SCREEN_ON); quiet()
        played(4)
        // Android names the network that is there as soon as it is asked: nothing is asked of the server for that.
        val before = server.asked.size
        callback.onAvailable(there); quiet()
        assertEquals(before, server.asked.size)
        // Named again, it has come back: the server is asked, and with nothing changed there no look is made.
        callback.onAvailable(there)
        until("the server is asked") { server.asked.size > before }
        quiet()
        assertEquals(1, server.uploads)
        server.hold(6, "pixelrelay@mGBA", "Other.srm", ByteArray(400) { 9 })
        callback.onAvailable(there)
        until("the look that follows sends the save") { server.uploads == 2 }
    }

    @Test
    fun `the network is back before the server can be reached - it is asked again within seconds, also after the break was said, and not for ever nor with the screen off`() {
        var now = 1_000_000L; engine = Engine.forTest(app, io.github.anakin06labs.pixelrelay.core.Calm { now }); engine.unlockedForTest = true; engine.library.refreshNow()
        SyncService.listMillis = 600_000; settled(); quiet(); server.down = true; engine.serverMoved(); now += 31_000; engine.again(); assertEquals(LookEnd.NO_ANSWER, engine.standing)
        // It answers the question, and the look that follows finds it silent once more: the network was not ready yet.
        val there = shadowOf(app.getSystemService(ConnectivityManager::class.java)); server.down = false; var broken = 1
        server.trouble = { if (it.startsWith("GET /api/platforms") && broken-- > 0) throw java.io.IOException("not ready") else null }
        val began = System.currentTimeMillis(); there.networkCallbacks.single().onAvailable(org.robolectric.shadows.ShadowNetwork.newInstance(77))
        until("the break is over") { engine.standing == LookEnd.FINE }; assertTrue(broken < 0, "the look did not fail"); assertTrue(System.currentTimeMillis() - began < 12_000, "it took ${System.currentTimeMillis() - began} ms")
        // By itself: until it is well, one question at a time, and never without end.
        fun asked(well: (Int) -> Boolean = { false }, awake: (Int) -> Boolean = { true }, looking: (Int) -> Boolean = { false }): Pair<List<Long>, Int> { val waits = mutableListOf<Long>(); var asks = 0
            kotlinx.coroutines.runBlocking { WakeLook.askOn({ well(waits.size) }, { awake(waits.size) }, { looking(waits.size) }, { asks++; false }, {}) { waits += it } }; return waits to asks }
        assertEquals(listOf(2_000L, 5_000L, 10_000L, 20_000L) to 4, asked()); assertEquals(listOf(2_000L, 5_000L) to 1, asked(well = { it == 2 })); assertEquals(listOf(2_000L) to 0, asked(awake = { false })); assertEquals(3, asked(looking = { it == 1 }).second)
    }

    @Test
    fun `a service that was ended no longer watches which app is in front`() {
        // An emulator is in front, and he stands over it: the watch has something to go on with.
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); Feedback.appOnScreen = false; OpenDisko.reset()
        shadowOf(app.packageManager).installPackage(android.content.pm.PackageInfo().apply { packageName = "com.retroarch.aarch64"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = "com.retroarch.aarch64"; name = "RetroArch"; flags = android.content.pm.ApplicationInfo.FLAG_INSTALLED } }); Emulators.forgetForTest(app)
        Foreground.frontForTest = { "com.retroarch.aarch64" }; settled()
        try {
            until("he stands over the emulator") { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); OpenDisko.emulator == Engine.RETROARCH }
            fun watches() = Thread.getAllStackTraces().keys.count { it.name == "pixelrelay-watch" && it.isAlive }
            assertEquals(1, watches(), "the service that runs watches, and no other does")
            running!!.destroy(); running = null; OpenDisko.reset()
            // The thread ends by itself once it is told to: a moment is given for that, and the clock moved on, as a watch that went on would look again.
            runCatching { until("the watch has ended", 5) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); watches() == 0 } }
            assertEquals(0, watches(), "the service was ended, and still watches which app is in front")
            // Nothing of it reaches Disko: he is not put over the emulator again by a service that is no more.
            repeat(15) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); Thread.sleep(20) }
            assertNull(OpenDisko.emulator); assertNull(OpenDisko.shows)
        } finally { OpenDisko.reset() }
    }

    @Test
    fun `a service that was stopped asks nothing more when the screen comes on`() {
        settled()
        screen(Intent.ACTION_SCREEN_ON); quiet()
        running!!.destroy(); running = null
        server.hold(6, "pixelrelay@mGBA", "Other.srm", ByteArray(400) { 9 }); played(4)
        val before = server.asked.size
        screen(Intent.ACTION_SCREEN_ON); quiet()
        assertEquals(before, server.asked.size); assertEquals(1, server.uploads)
        assertTrue(shadowOf(app.getSystemService(ConnectivityManager::class.java)).networkCallbacks.isEmpty())
    }
}
