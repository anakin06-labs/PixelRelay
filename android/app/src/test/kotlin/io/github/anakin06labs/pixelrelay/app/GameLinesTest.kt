package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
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
import kotlin.test.assertTrue

/**
 * Lines of the requirements for games that the engine can prove by itself (PR-GAME-3, PR-GAME-6): a game deleted from the
 * device, what stays when it goes, and that no game comes down unasked. The engine runs whole, on a stand-in for Android
 * and a stand-in for the server.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameLinesTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val app get() = RuntimeEnvironment.getApplication()
    private val server = FakeServer().apply { games += FakeServer.Game(5, "gba", "Game", "Game.gba"); games += FakeServer.Game(6, "gba", "Other", "Other.gba") }
    private lateinit var engine: Engine
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val shelf: File = Files.createTempDirectory("shelf").toFile()

    private fun contents(name: String) = ByteArray(4_096) { (name.hashCode() shr (it % 4 * 8)).toByte() }
    private fun until(what: String, seconds: Int = 30, done: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what. Asked: ${server.asked.takeLast(8)}, said: ${engine.activity.entries().take(5).map { it.second }}" }; Thread.sleep(40) }
    }
    private fun game(title: String): LibraryGame = engine.library.flow.value.games.single { it.title == title }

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
        for (one in server.games) { File(shelf, "${one.system}/${one.name}.gba").apply { parentFile.mkdirs(); writeBytes(contents(one.name)) }; server.gameData[one.name] = contents(one.name) }
        engine.library.useFolder(shelf.path); engine.library.refreshNow()
    }

    @After
    fun tearDown() { Engine.installedForTest = null; Foreground.frontForTest = null; Engine.lookEveryMillis = 30_000L; Engine.transport = null; Engine.filesAllowed = null }

    /** What is known of one game deleted from the device: the game played and synced first, so that it has a save. */
    private class Deleted(val file: File, val stayed: List<Pair<String, Kept>>, val save: ByteArray, val asked: List<String>, val savesThere: List<Long>, val gamesThere: List<Long>, val free: Long)

    private fun deleted(): Deleted {
        val save = File(saves, "mGBA/Game.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * 3 % 250 + 1).toByte() }); setLastModified(System.currentTimeMillis() - 600_000) }
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        engine.sync(); until("the game's save is on the server") { server.uploads == 1 && !engine.snapshot.value.running }
        until("the game is known to be the server's") { game("Game").let { it.here && it.onServer } }
        val file = File(game("Game").local!!.path)
        assertTrue(file.isFile)
        val before = server.asked.size; val savesThere = server.saves.map { it.id }; val gamesThere = server.games.map { it.id }; val size = file.length()
        var stayed: List<Pair<String, Kept>>? = null
        engine.library.removeHere(listOf(game("Game"))) { _, why -> stayed = why }
        until("the game was dealt with") { stayed != null }
        return Deleted(file, stayed!!, save.readBytes(), server.asked.drop(before), savesThere, gamesThere, size)
    }

    // ---- PR-GAME-6 ----

    @Test
    fun `a game is deleted from this device's storage, its file and nothing beside it`() {
        val gone = deleted()
        assertEquals(emptyList(), gone.stayed)
        assertFalse(gone.file.exists())
        // The other game of the same folder, and the folder itself, are as they were.
        assertContentEquals(contents("Other"), File(shelf, "gba/Other.gba").readBytes())
        assertEquals(listOf("Other.gba"), File(shelf, "gba").list()!!.toList())
        // It is written down as a game deleted, with the room it gave back.
        assertTrue(gone.free > 0 && engine.activity.entries().any { "Game" in it.second && it.second != "Could not remove Game" }, engine.activity.entries().take(4).toString())
    }

    @Test
    fun `the save of a deleted game stays where it is, on the device and on the server`() {
        val gone = deleted()
        assertFalse(gone.file.exists())
        assertContentEquals(gone.save, File(saves, "mGBA/Game.srm").readBytes())
        assertEquals(gone.savesThere, server.saves.map { it.id })
        // A look afterward takes nothing away either.
        engine.sync(); until("the look is over") { !engine.snapshot.value.running }
        assertContentEquals(gone.save, File(saves, "mGBA/Game.srm").readBytes()); assertEquals(gone.savesThere, server.saves.map { it.id })
    }

    @Test
    fun `a game that was deleted stands on the server alone, whatever save it left, and with it its save comes back`() {
        Engine.installedForTest = { listOf(InstalledEmulator(Emulators.known.first { it.id == Engine.RETROARCH }, "com.retroarch.aarch64", "RetroArch", null)) }; engine.library.refreshNow()
        val gone = deleted(); assertFalse(gone.file.exists()); until("it is known to be gone") { !game("Game").here }
        fun items() = engine.emulatorModel(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses), Engine.RETROARCH, off = false).items
        fun places() = EmulatorPage.Tab.entries.filter { tab -> EmulatorPage.listed(tab, items()).any { it.title == "Game" } }
        fun played() = engine.homeGames(engine.library.entries(engine.library.flow.value.games, engine.snapshot.value.statuses)).map { it.title }
        fun check(case: String) { assertEquals(listOf(EmulatorPage.Tab.SERVER), places(), case); assertEquals(1, items().count { it.title == "Game" }, case); assertEquals(emptyList(), played(), case); assertTrue(EmulatorPage.found("game", items()).single().onServer, case) }
        check("after Delete"); engine.sync(); check("after a look")
        engine = Engine.forTest(RuntimeEnvironment.getApplication()); engine.unlockedForTest = true; engine.library.refreshNow(); engine.sync(); check("after the app was started again")
        engine.library.download(listOf(game("Game"))); until("it is here again") { game("Game").here && engine.library.flow.value.active.isEmpty() }; engine.sync()
        assertEquals(listOf(EmulatorPage.Tab.PLAYED, EmulatorPage.Tab.DEVICE), places()); assertEquals(listOf("Game"), played()); assertContentEquals(gone.save, File(saves, "mGBA/Game.srm").readBytes()); assertEquals(1, server.uploads)
    }

    @Test
    fun `deleting a game only asks the server what it holds, and changes nothing there`() {
        val gone = deleted()
        assertFalse(gone.file.exists())
        // It was asked: the game goes only once the server has just said it holds the same one.
        assertTrue(gone.asked.isNotEmpty())
        assertEquals(emptyList(), gone.asked.filter { !it.startsWith("GET ") })
        assertEquals(gone.gamesThere, server.games.map { it.id }); assertEquals(gone.savesThere, server.saves.map { it.id })
    }

    @Test
    fun `a deleted game is listed as the server's, and comes back whole when it is downloaded again`() {
        val gone = deleted()
        until("it is listed as on the server only") { game("Game").let { !it.here && it.onServer && it.canFetch } }
        assertEquals(0, server.gamesFetched)
        engine.library.download(listOf(game("Game")))
        until("it is back") { gone.file.isFile && gone.file.length() == contents("Game").size.toLong() && game("Game").here }
        assertContentEquals(contents("Game"), gone.file.readBytes())
        assertEquals(1, server.gamesFetched)
    }

    // ---- PR-GAME-3 ----

    @Test
    fun `no game the server alone has is downloaded by a look, however many are made`() {
        server.games += FakeServer.Game(7, "snes", "Third", "Third.sfc"); server.gameData["Third"] = contents("Third")
        File(saves, "mGBA/Game.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { 5 }); setLastModified(System.currentTimeMillis() - 600_000) }
        engine.give(Engine.RETROARCH, saves.path, "RetroArch")
        repeat(3) { engine.sync(); until("the look is over") { !engine.snapshot.value.running }; engine.library.refreshNow() }
        until("the server's game is listed") { engine.library.flow.value.games.any { it.title == "Third" } }
        assertTrue(game("Third").let { !it.here && it.onServer })
        assertEquals(0, server.gamesFetched)
        assertTrue(engine.library.comingDown().isEmpty()); assertTrue(engine.library.flow.value.transfers.isEmpty())
        assertFalse(File(shelf, "snes").exists())
        // Asked for, it comes: the one way a game is downloaded.
        engine.library.download(listOf(game("Third")))
        until("it arrived") { game("Third").here }
        assertEquals(1, server.gamesFetched)
    }
}
