package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.HttpResponse
import io.github.anakin06labs.pixelrelay.core.Step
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What the app writes down of the way of each save, and what a shared report holds (PR-PROJECT-1.5 to 1.8). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val server = FakeServer().apply { games += FakeServer.Game(5, "gba", "Game"); games += FakeServer.Game(6, "gba", "Other") }
    private val app = RuntimeEnvironment.getApplication()
    private lateinit var engine: Engine
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val shelf: File = Files.createTempDirectory("shelf").toFile()

    @Before
    fun setUp() {
        Engine.filesAllowed = true; Engine.transport = server
        io.github.anakin06labs.pixelrelay.core.Ties.settledMillis = 0
        File(app.filesDir, "diag").deleteRecursively(); File(app.filesDir, "activity.log").delete()
        engine = Engine.forTest(app); Diag.keepIn(app, engine.store)
        Emulators.listForTest = { null }; Emulators.forgetForTest(app)
        engine.connect("http://server.test", "token-of-this-device", "this-device-id")
        engine.store.setupDone = true; engine.unlockedForTest = true
        for (game in server.games) File(shelf, "gba/${game.name}.gba").apply { parentFile.mkdirs(); writeBytes(ByteArray(64) { (game.name.hashCode() shr (it % 4 * 8)).toByte() }) }
        server.sameHere = { _, name -> File(shelf, "gba/$name.gba").takeIf { it.isFile }?.readBytes() }
        engine.library.useFolder(shelf.path); engine.library.refreshNow()
    }

    @After
    fun tearDown() { Engine.installedForTest = null; Engine.transport = null; RetroArchRecord.settingsForTest = null }

    private fun save(name: String, seed: Int) = File(saves, "mGBA/$name.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }
    private fun picked() = engine.give(Engine.RETROARCH, saves.path, "RetroArch")
    private fun stands(title: String) = engine.snapshot.value.statuses.single { it.title == title }.state
    private fun steps(key: String) = engine.record.lines().filter { it.key == key }
    private fun report() = Diag.parts(app, engine).toMap()

    @Test
    fun `a save that goes up and one that comes down have each step in the record, tied by the server's number of them`() {
        save("Game", 3); server.hold(6, "pixelrelay@mGBA", "Other.srm", ByteArray(400) { (it * 7 % 250 + 1).toByte() })
        picked(); engine.sync(); assertEquals(GameState.SENT, stands("Game")); assertEquals(GameState.RECEIVED, stands("Other"))
        val up = steps("rom:5"); assertEquals(listOf(Step.NOTICED, Step.SENT, Step.CONFIRMED), up.map { it.step }, "$up")
        assertEquals(1, up.map { it.tie.substringBefore(' ') }.distinct().size); assertEquals("#" + server.saves.single { it.romId == 5L }.id, up.last().tie.substringAfter(' ')); assertEquals("Game", up.last().title)
        val down = steps("rom:6"); assertEquals(listOf(Step.RECEIVED, Step.PLACED), down.map { it.step }, "$down"); assertEquals("#" + server.saves.single { it.romId == 6L }.id, down.first().tie.substringAfter(' '))
        // Looked at again, nothing has moved and nothing is written; nor after a restart, nor once a list was emptied.
        val count = engine.record.lines().size; engine.sync(); assertEquals(count, engine.record.lines().size)
        engine = Engine.forTest(app); engine.unlockedForTest = true; engine.library.refreshNow(); engine.sync(); assertEquals(count, engine.record.lines().size, "${engine.record.lines().drop(count)}")
        assertTrue(engine.record.open().isEmpty())
    }

    @Test
    fun `a save the server does not take has the reason with the server's own answer, and its way goes on once it is taken`() {
        save("Game", 3); picked(); server.trouble = { if ("/api/saves" in it && it.startsWith("POST")) HttpResponse(503, "{}".toByteArray()) else null }
        engine.sync(); assertEquals(GameState.FAILED, stands("Game"))
        assertTrue(steps("rom:5").any { it.step == Step.STOPPED && "503" in it.why && it.why.startsWith("sending") }, "${steps("rom:5")}")
        engine.record.open().single().let { assertEquals("rom:5", it.key); assertTrue(it.why.startsWith("FAILED"), it.why) }
        assertTrue("Game | stopped: FAILED" in report().getValue("about.txt"), report().getValue("about.txt"))
        val count = steps("rom:5").size; engine.sync(); assertTrue(steps("rom:5").drop(count).all { it.step == Step.SENT || it.step == Step.STOPPED })
        server.trouble = { null }; engine.sync(); assertEquals(GameState.SENT, stands("Game")); assertEquals(Step.CONFIRMED, steps("rom:5").last().step)
        assertTrue("(0) ==" in report().getValue("about.txt"))
    }

    @Test
    fun `an emulator switched off keeps the last step of a save that was not confirmed, with the reason`() {
        val file = save("Game", 3); picked(); engine.sync(); server.down = true
        file.writeBytes(ByteArray(400) { (it * 11 % 250 + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 300_000); engine.sync(); assertEquals(GameState.WAITING_FOR_SERVER, stands("Game"))
        assertEquals(Step.STOPPED, steps("rom:5").last().step)
        engine.remove(Engine.RETROARCH, "RetroArch")
        steps("rom:5").last().let { assertEquals(Step.LEFT, it.step); assertTrue("its sync was switched off" in it.why && "WAITING_FOR_SERVER" in it.why, it.why) }
    }

    @Test
    fun `what the player pressed is told from what a look did`() {
        val file = save("Game", 3); picked(); engine.sync(); file.writeBytes(ByteArray(400) { (it * 11 % 250 + 1).toByte() }); file.setLastModified(System.currentTimeMillis() - 300_000); engine.sync()
        val status = engine.snapshot.value.statuses.single { it.title == "Game" }
        // A version that is not there: the press is on the line of what became of it.
        assertNotNull(engine.restoreKeptVersion(status, "0000"))
        assertTrue(steps("rom:5").last().let { it.step == Step.STOPPED && "at the player's press" in it.why }, "${steps("rom:5")}")
    }

    @Test
    fun `a file an emulator was seen to write, in which the look after it found no new save, is in the record`() {
        val file = save("Game", 3); picked(); engine.sync()
        assertTrue(engine.found(Engine.RETROARCH, file)); engine.found(Engine.RETROARCH, file); Thread.sleep(5); engine.wrote(Engine.RETROARCH)
        Thread.sleep(engine.afterWriteMillis(emulatorId = Engine.RETROARCH) + 2_500); engine.sync()
        assertEquals(listOf(Step.WRITTEN, Step.UNSEEN), steps("file:Game.srm").map { it.step }, "${engine.record.lines()}")
    }

    @Test
    fun `where the record cannot be written, saves are synced all the same`() {
        val diag = File(app.filesDir, "diag"); diag.deleteRecursively(); diag.writeText("in its place")
        try { save("Game", 3); picked(); engine.sync(); assertEquals(1, server.uploads); assertEquals(GameState.SENT, stands("Game")); assertTrue(engine.record.lines().isEmpty()) } finally { diag.delete() }
    }

    @Test
    fun `no address, token or identifier is in the report after three servers, one of them a plain name, and the names of games are`() {
        save("Game", 3); picked(); engine.sync()
        // What an earlier version wrote down, of a server nobody is connected to any more.
        engine.activity.add("Connected to http://oldbox:8080."); engine.activity.add("Something of oldbox went wrong")
        Diag.error("sync pass", java.net.UnknownHostException("Unable to resolve host \"shelf-nas\": No address associated with hostname"))
        for ((url, id) in listOf("http://gamebox:8080" to "second-device-id", "https://romm.example.org" to "third-device-id")) {
            engine.connect(url, "token-$id", id)
            Diag.note("asked $url/api/saves, by the name ${android.net.Uri.parse(url).host}, with token-$id for $id"); Diag.detail("Failed to connect to ${android.net.Uri.parse(url).host}/198.51.100.7:8080")
        }
        val all = report(); val text = all.values.joinToString("\n")
        for (secret in listOf("server.test", "oldbox", "shelf-nas", "gamebox", "romm.example.org", "198.51.100.7", "token-", "this-device-id", "second-device-id", "third-device-id")) assertFalse(secret in text, "$secret: " + text.lines().filter { secret in it }.take(3))
        assertTrue("Game" in all.getValue("saves.txt")); assertEquals("about.txt", Diag.parts(app, engine).first().first)
        // Never written down in the first place: the files themselves have none of the servers of this version.
        Diag.written()
        val files = File(app.filesDir, "diag").walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() } + File(app.filesDir, "activity.log").readText()
        for (secret in listOf("server.test", "gamebox", "romm.example.org", "198.51.100.7", "token-")) assertFalse(secret in files, "$secret: " + files.lines().filter { secret in it }.take(3))
        // The row of Activity names each server as before.
        assertEquals(listOf("romm.example.org", "gamebox:8080", "oldbox:8080", "server.test"), engine.activityHere().mapNotNull { ActivityRows.of(it) }.filter { it.kind == ActivityRows.Kind.CONNECTED }.map { it.line })
    }

    @Test
    fun `thousands of lines of the routine push out no error and no step, and stay within their size`() {
        save("Game", 3); picked(); engine.sync(); Diag.error("the one that matters", IllegalStateException("kept")); val steps = engine.record.lines().size
        repeat(40_000) { Diag.detail("game file: $it of a game with a name of usual length (USA) (Rev 1) opened") }; Diag.written()
        assertEquals(steps, engine.record.lines().size); assertTrue("the one that matters" in report().getValue("technical.txt"))
        val routine = File(app.filesDir, "diag").listFiles()!!.filter { it.name.startsWith("routine") }.sumOf { it.length() }; assertTrue(routine in 300_000..(1L shl 20), "$routine")
        assertTrue("39999 of a game" in report().getValue("routine.txt"))
    }

    @Test
    fun `four hours of a game whose file is opened without a pause are in the routine from their first minute`() {
        Diag.detail("the evening begins"); val from = System.currentTimeMillis()
        // Beside it what an hour of the rest is made of, by a log of a handheld: some 620 lines.
        for (n in 0 until 36_000) { val at = from + n * 400L; engine.gameFile("switch/Mina the Hollower.nsp", "/a/Mina the Hollower.nsp", true, at); engine.gameFile("switch/Mina the Hollower.nsp", "/a/Mina the Hollower.nsp", false, at + 20); if (n % 14 == 0) Diag.detail("retroarch: each save seen to in 994ms, and some more of the usual length, line $n") }
        val routine = report().getValue("routine.txt"); assertTrue("the evening begins" in routine, "${routine.lines().size} lines"); assertTrue("Mina the Hollower.nsp opened 150, let go of 150" in routine)
    }

    @Test
    fun `an app's version that looks like an address stays, and every address is taken out`() {
        val packages = org.robolectric.Shadows.shadowOf(app.packageManager); val joey = Emulators.known.first { it.id == "joey64" }; val own = joey.packages.first()
        packages.installPackage(android.content.pm.PackageInfo().apply { packageName = own; versionName = "0.9.4.2"; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = own } })
        Engine.installedForTest = { listOf(InstalledEmulator(joey, own, "Joey64", null)) }
        Diag.note("asked 192.0.2.7 and 192.0.2.8:8080 and http://198.51.100.7:3000/api and http://nas.local/x, 0.9.4.2 too"); Diag.detail("Failed to connect to box.home/203.0.113.9:80")
        val all = report(); assertTrue("  $own 0.9.4.2" in all.getValue("about.txt"), all.getValue("about.txt")); assertTrue("$own 0.9.4.2:" in all.getValue("state.txt"))
        val text = all.values.joinToString("\n"); for (secret in listOf("192.0.2.", "198.51.100", "203.0.113", "nas.local", "box.home")) assertFalse(secret in text, secret)
        // In a line of the log nothing says that it is a version.
        assertFalse("0.9.4.2" in all.getValue("technical.txt")); assertFalse('\u0001' in text)
    }

    @Test
    fun `nothing of the record leaves the device before Share`() {
        save("Game", 3); picked(); engine.sync(); Diag.written()
        val shared = File(app.cacheDir, "share"); shared.deleteRecursively(); engine.sync(); assertFalse(shared.exists())
        assertTrue(server.asked.none { "log" in it.lowercase() }); assertTrue(Diag.bundle(app, engine).isFile)
    }
}
