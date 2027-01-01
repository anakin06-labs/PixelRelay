package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A stand-in for PixelRelay Helper on the server's PC, on this machine alone: it talks as server/windows/helper/Talk.cs does. */
private class StandInHelper(private val library: Map<String, ByteArray>, private val server: FakeServer) : AutoCloseable {
    private val door = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    val port: Int get() = door.localPort
    /** Start was pressed. */
    @Volatile var started = false
    /** The window's Stop is pressed when this many games have moved. */
    @Volatile var stopAfter = Int.MAX_VALUE
    /** A game whose sum does not fit what was sent, and one that is cut off in the middle. */
    @Volatile var damaged = ""
    @Volatile var cutOff = ""
    /** What came up, by "console/name", what was asked for before Start, and what the handheld said is to move. */
    val received = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    val early = java.util.concurrent.CopyOnWriteArrayList<String>()
    val fetched = java.util.concurrent.CopyOnWriteArrayList<String>()
    @Volatile var hello: JSONObject? = null
    @Volatile var hellos = 0
    /** The consoles ticked in the window, what it answers to "hello", and the room it was told of with each question. */
    @Volatile var take = setOf("snes")
    @Volatile var answer = "ready"
    val free = java.util.concurrent.CopyOnWriteArrayList<Long>()
    /** The last game is held back until this is let go. */
    @Volatile var gate: java.util.concurrent.CountDownLatch? = null

    init { kotlin.concurrent.thread(isDaemon = true) { while (!door.isClosed) runCatching { door.accept().use(::talk) } } }

    override fun close() = door.close()
    @Volatile private var line: Socket? = null
    /** The connection breaks. */
    fun drop() { line?.close() }

    private fun say(to: Socket, vararg said: Pair<String, Any>) {
        val body = JSONObject().also { one -> said.forEach { (name, value) -> one.put(name, value) } }.toString().toByteArray()
        to.getOutputStream().run { write(java.nio.ByteBuffer.allocate(4 + body.size).putInt(body.size).put(body).array()); flush() }
    }

    fun left(): Set<String> = hello!!.getJSONArray("left").let { all -> (0 until all.length()).map(all::getString).toSet() }

    private fun name(list: String, at: Int): String = hello!!.getJSONArray(list).getJSONObject(at).let { it.getString("console") + "/" + it.getString("name") }

    private fun talk(line: Socket) {
        this.line = line
        val from = DataInputStream(line.getInputStream()); var moved = 0; var total = 0
        while (true) {
            val said = JSONObject(String(ByteArray(from.readInt()).also(from::readFully)))
            val what = said.getString("say")
            if (!started && what !in setOf("hello", "ask")) early += what
            if (what in setOf("hello", "ask")) free += said.optLong("free", -1)
            if (what in setOf("send", "fetch", "end") && said.optString("key") != "k") { early += "without the key"; return }
            if (moved >= stopAfter && what in setOf("send", "fetch")) { started = false; return }
            when (what) {
                "hello" -> { hellos++; hello = said; say(line, "state" to answer); if (answer != "ready") return }
                "ask" -> if (!started) say(line, "state" to "ready") else {
                    val ups = (0 until hello!!.getJSONArray("up").length()).filter { name("up", it) !in library && !received.containsKey(name("up", it)) }
                    val downs = (0 until hello!!.getJSONArray("down").length()).filter { name("down", it).substringBefore('/') in take }
                    total = ups.size + downs.size
                    say(line, "state" to "go", "key" to "k", "total" to total, "arrived" to 0, "up" to JSONArray(ups), "down" to JSONArray(downs))
                }
                "send" -> {
                    val at = said.getInt("game"); say(line, "state" to "go")
                    val bytes = ByteArray(hello!!.getJSONArray("up").getJSONObject(at).getInt("bytes")).also(from::readFully)
                    val same = ByteArray(32).also(from::readFully).contentEquals(MessageDigest.getInstance("SHA-256").digest(bytes))
                    if (same) { received[name("up", at)] = bytes; server.gameData[name("up", at).substringAfter('/').substringBeforeLast('.')] = bytes; server.copiedOnPc(name("up", at).substringBefore('/'), name("up", at).substringAfter('/')); moved++ }
                    say(line, "ok" to same)
                }
                "fetch" -> {
                    val which = name("down", said.getInt("game")); fetched += which
                    val bytes = library.getValue(which)
                    say(line, "state" to "go")
                    if (which == cutOff) { started = false; line.getOutputStream().write(bytes, 0, bytes.size / 2); return }
                    val sum = MessageDigest.getInstance("SHA-256").digest(bytes).also { if (which == damaged) it[0] = (it[0] + 1).toByte() }
                    line.getOutputStream().run { write(bytes, 0, bytes.size / 2); flush(); gate?.await(10, java.util.concurrent.TimeUnit.SECONDS); write(bytes, bytes.size / 2, bytes.size - bytes.size / 2); write(sum); flush() }
                }
                "got" -> { if (said.getBoolean("ok")) moved++; say(line, "ok" to true) }
                "end" -> { started = false; say(line, "state" to if (moved >= total) "done" else "stopped"); return }
            }
        }
    }
}

/**
 * Games on their way in Set up game library (PR-SETUP-3): the talk with PixelRelay Helper, against a stand-in for it, and the
 * page's own downloads while setup is not over. What is proved is what a player would lose by: a game replaced or half
 * there, a game sent nobody agreed to, a save moved before its time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HelperTalkTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val server = FakeServer()
    private lateinit var engine: Engine
    private val games: File = Files.createTempDirectory("games").toFile()
    private val pc = LinkedHashMap<String, ByteArray>()
    private var helper: StandInHelper? = null

    private fun bytes(seed: Int, size: Int = 50_000) = ByteArray(size) { (it * seed + seed).toByte() }
    private fun here(path: String, data: ByteArray) { File(games, path).apply { parentFile!!.mkdirs(); writeBytes(data) } }
    private fun there(id: Long, system: String, name: String, file: String, data: ByteArray) { server.games += FakeServer.Game(id, system, name, file); server.gameData[name] = data; pc["$system/$file"] = data }
    private fun until(what: String, done: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!done()) { check(System.currentTimeMillis() < end) { "never happened: $what; $server asked ${server.asked.takeLast(6)}, helper asked ${helper?.fetched}" }; Thread.sleep(20) } }
    private fun halves() = games.walkTopDown().filter { it.name.endsWith(GamePackage.PARTIAL) || it.name.endsWith(".part") }.map { it.name }.toList()

    @Before
    fun setUp() {
        Engine.filesAllowed = true; Engine.transport = server
        io.github.anakin06labs.pixelrelay.core.Ties.settledMillis = 0
        engine = Engine.forTest(RuntimeEnvironment.getApplication())
        Emulators.listForTest = { null }; Emulators.forgetForTest(RuntimeEnvironment.getApplication())
        Engine.installedForTest = { emptyList() }
        engine.connect("http://server.test", "token", "this-device")
        // Setup is not over: nothing may sync.
        engine.store.setupDone = false
        here("gba/Mine (USA) [!].gba", bytes(3)); here("nds/Über Spiel.nds", bytes(5))
        there(11, "snes", "Third", "Third.sfc", bytes(7)); there(12, "snes", "Fourth", "Fourth.sfc", bytes(9)); there(13, "psx", "Disc", "Disc.chd", bytes(11))
        engine.library.addFolder(games.path); engine.library.refreshNow()
    }

    /** Every mover a test has made: one that is left running asks the server of whatever test comes next. */
    private val movers = java.util.concurrent.CopyOnWriteArrayList<HelperMover>()

    @After
    fun tearDown() { movers.forEach { it.leave() }; movers.clear(); helper?.close(); LibraryStep.mover = null; Engine.installedForTest = null; Engine.transport = null; Engine.filesAllowed = null }

    private fun helper(): StandInHelper = StandInHelper(pc, server).also { helper = it }
    private fun mover(helper: StandInHelper) = HelperMover(engine, "Made-up Handheld", helper.port, host = { "127.0.0.1" }, silence = 5_000, apart = 30, every = 0).also(movers::add)

    @Test
    fun `with Upload or Download pressed on the PC the games go that way, and before it nothing moves`() {
        val helper = helper(); val mover = mover(helper)
        val run = assertNotNull(mover.prepare()); mover.open(run)
        until("the helper knows this handheld") { helper.hello != null }; Thread.sleep(300)
        assertEquals(MoveState.Stage.CONNECTED, mover.state.value.stage); assertTrue(helper.received.isEmpty() && helper.fetched.isEmpty())
        assertEquals("Made-up Handheld", helper.hello!!.getString("name"))
        // To the server first: nothing comes down in that run. Then, with the page still open, the consoles ticked on the PC.
        helper.take = emptySet(); helper.started = true
        until("the run is over") { mover.state.value.ended }
        assertEquals(MoveState.Stage.DONE, mover.state.value.stage); assertEquals(2 to 2, mover.state.value.let { it.arrived to it.total }); assertTrue(helper.fetched.isEmpty())
        until("the helper has the handheld again") { helper.hellos == 2 }; helper.take = setOf("snes"); helper.started = true
        until("the other way is over") { helper.fetched.size == 2 && mover.state.value.stage == MoveState.Stage.DONE }; assertEquals(2 to 2, mover.state.value.let { it.arrived to it.total }); assertEquals(2, helper.received.size)
        // A folder that lies in another linked one is not listed beside it.
        engine.library.addFolder(File(games, "gba").path); assertEquals(2, engine.library.romsRoots.size); assertEquals(listOf(games.path), engine.library.shownRoots.map { it.path })
        assertTrue(File(games, "snes/Third.sfc").readBytes().contentEquals(bytes(7)) && File(games, "snes/Fourth.sfc").readBytes().contentEquals(bytes(9)))
        assertEquals(setOf("gba/Mine (USA) [!].gba", "nds/Über Spiel.nds"), helper.received.keys.toSet()); assertTrue(helper.received.getValue("nds/Über Spiel.nds").contentEquals(bytes(5)))
        // The console that was not ticked stays on the server, and nothing was asked for before Start.
        assertEquals(setOf("snes/Third.sfc", "snes/Fourth.sfc"), helper.fetched.toSet()); assertEquals(emptyList(), helper.early.toList())
        // The games that stayed here are here still, no half game is left, and the page has the new numbers already.
        assertTrue(File(games, "gba/Mine (USA) [!].gba").isFile); assertEquals(emptyList(), halves())
        assertTrue(engine.library.flow.value.games.filter { it.system == "snes" || it.system == "gba" || it.system == "nds" }.all { it.here && it.onServer }, engine.library.flow.value.games.map { "${it.title} ${it.here} ${it.onServer}" }.toString())
        // No game went over the server's own way in, and no save moved: setup is not over.
        assertTrue(server.asked.none { "/content/" in it || "/api/saves" in it }, server.asked.toString())
        assertEquals(1, server.asked.count { it == "POST /api/tasks/scan" })
    }

    @Test
    fun `stopped in the middle, the games that arrived stay, half ones go, and the next run moves only what is left`() {
        val helper = helper().apply { started = true; stopAfter = 1 }; val mover = mover(helper)
        mover.open(mover.prepare()!!)
        until("it stopped") { mover.state.value.ended }
        assertEquals(MoveState.Stage.STOPPED, mover.state.value.stage); assertEquals(1, mover.state.value.arrived)
        assertEquals(1, File(games, "snes").listFiles()!!.size); assertEquals(emptyList(), halves())
        mover.leave(); helper.stopAfter = Int.MAX_VALUE; helper.started = true; val before = helper.fetched.toList()
        // What an app that was closed in the middle left behind.
        here("snes/Fourth.sfc${GamePackage.PARTIAL}", bytes(9, 100))
        mover.open(mover.prepare()!!)
        until("the rest is over") { mover.state.value.ended }
        assertEquals(MoveState.Stage.DONE, mover.state.value.stage); assertEquals(3, mover.state.value.arrived)
        assertEquals(1, helper.fetched.drop(before.size).size, "a game that was here was fetched again")
        assertEquals(setOf("Third.sfc", "Fourth.sfc"), File(games, "snes").list()!!.toSet())
    }

    @Test
    fun `a game that arrives damaged or is cut off is not kept, and the others are`() {
        val helper = helper().apply { started = true; damaged = "snes/Fourth.sfc" }; val mover = mover(helper)
        mover.open(mover.prepare()!!)
        until("it is over") { mover.state.value.ended }
        // It went to its end, and one game did not: that is no stop.
        assertEquals(MoveState.Stage.SOME, mover.state.value.stage); assertEquals(3 to 4, mover.state.value.let { it.arrived to it.total })
        assertEquals(listOf("Third.sfc"), File(games, "snes").list()!!.toList()); assertEquals(2, helper.received.size)
        mover.leave(); helper.damaged = ""; helper.cutOff = "snes/Fourth.sfc"; helper.started = true
        mover.open(mover.prepare()!!)
        until("the line was cut") { mover.state.value.ended }
        assertEquals(MoveState.Stage.STOPPED, mover.state.value.stage); assertEquals(listOf("Third.sfc"), File(games, "snes").list()!!.toList())
        assertFalse(engine.library.flow.value.games.single { it.title == "Fourth" }.here)
    }

    @Test
    fun `a file of the same name that is another game is never replaced by one that comes`() {
        val own = bytes(77, 900); here("snes/Third.sfc", own); engine.library.refreshNow()
        val helper = helper().apply { started = true }; val mover = mover(helper)
        mover.open(mover.prepare()!!)
        until("it is over") { mover.state.value.ended }
        assertTrue(File(games, "snes/Third.sfc").readBytes().contentEquals(own), "the game that was here is gone")
        assertTrue(File(games, "snes").listFiles()!!.any { it.name != "Third.sfc" && it.readBytes().contentEquals(bytes(7)) }, "the game that came is not here: " + File(games, "snes").list()!!.toList())
    }

    @Test
    fun `leaving the page before games move ends the looking, and once they move they go on without it`() {
        val helper = helper(); val mover = mover(helper)
        mover.open(mover.prepare()!!); until("it is found") { helper.hello != null }
        mover.leave(); helper.started = true; Thread.sleep(300)
        assertEquals(MoveState.Stage.NONE, mover.state.value.stage); assertTrue(helper.received.isEmpty() && helper.fetched.isEmpty())
        val held = java.util.concurrent.CountDownLatch(1); server.trouble = { if ("tasks/scan" in it) held.await(10, java.util.concurrent.TimeUnit.SECONDS); null }
        mover.open(mover.prepare()!!); until("games move") { mover.state.value.moving }
        mover.leave(); assertTrue(mover.state.value.moving); held.countDown()
        until("the run is over") { mover.state.value.stage == MoveState.Stage.DONE }
        assertEquals(4, mover.state.value.arrived)
    }

    @Test
    fun `what the helper brings goes into the main games folder, also when another one has more of that console`() {
        val other = java.nio.file.Files.createTempDirectory("other").toFile(); for (n in 1..9) File(other, "snes/Apart $n.sfc").apply { parentFile!!.mkdirs(); writeBytes(bytes(20 + n)) }
        engine.library.addFolder(other.path); engine.library.refreshNow(); val before = other.walkTopDown().toSet()
        val helper = helper(); val mover = mover(helper); mover.open(assertNotNull(mover.prepare())); until("the helper knows this handheld") { helper.hello != null }
        helper.take = setOf("snes"); helper.started = true; until("the run is over") { mover.state.value.ended }
        assertTrue(File(games, "snes/Third.sfc").isFile && File(games, "snes/Fourth.sfc").isFile, "not in the main folder"); assertEquals(before, other.walkTopDown().toSet())
    }

    @Test
    fun `the helper is told of every console and of the free room, one game that cannot be read is left out, and without a games folder nothing is to come`() {
        server.games += FakeServer.Game(14, "psx", "In Pieces", "In Pieces").apply { files += Triple(1L, "a.chd", bytes(3)) }; engine.library.refreshNow(); server.trouble = { if (it == "GET /api/roms/14") io.github.anakin06labs.pixelrelay.core.HttpResponse(500, ByteArray(0)) else null }
        val helper = helper(); val mover = mover(helper); mover.open(assertNotNull(mover.prepare(), "one game that cannot be read closes the page")); until("the helper knows this handheld") { helper.free.size > 2 }
        val down = helper.hello!!.getJSONArray("down").let { all -> (0 until all.length()).map { all.getJSONObject(it).getString("name") } }
        assertEquals(setOf("Third.sfc", "Fourth.sfc", "Disc.chd"), down.toSet()); assertTrue(helper.free.all { it > 1_000_000 }, "the free room is not said: ${helper.free}")
        // What the helper's page says beside the two ways: how many are on both, and the games that stay since they are several files. An earlier helper reads neither.
        assertEquals(0, helper.hello!!.getInt("both")); assertEquals(setOf("In Pieces"), helper.left()); mover.leave()
        there(21, "gba", "Mine (USA) [!]", "Mine (USA) [!].gba", bytes(3)); here("psx/Quest.cue", "FILE \"Quest.bin\" BINARY\n  TRACK 01 MODE2/2352\n    INDEX 01 00:00:00\n".toByteArray()); here("psx/Quest.bin", bytes(13)); engine.library.refreshNow()
        val had = helper.hellos; mover.open(mover.prepare()!!); until("the helper has the new lists") { helper.hellos > had }
        assertEquals(1, helper.hello!!.getInt("both"), "a game that is here and on the server"); assertEquals(setOf("In Pieces", "Quest.cue"), helper.left()); assertFalse(helper.hello!!.getJSONArray("up").toString().contains("Quest"), "a disc of two files is offered"); mover.leave()
        for (root in engine.library.romsRoots.map { it.path }) engine.library.removeFolder(root); engine.library.refreshNow()
        assertEquals(0, assertNotNull(mover.prepare()).content.download.size)
    }

    @Test
    fun `what the helper answers is told apart, that it is connected, that another handheld is on, and that its version is another`() {
        val helper = helper().apply { answer = "busy" }; val mover = mover(helper); mover.open(mover.prepare()!!); until("it is busy") { mover.state.value.stage == MoveState.Stage.BUSY }; Thread.sleep(200); assertEquals(MoveState.Stage.BUSY, mover.state.value.stage)
        helper.answer = "other"; until("it is another version") { mover.state.value.stage == MoveState.Stage.OTHER }; helper.answer = "ready"; until("it is connected") { mover.state.value.stage == MoveState.Stage.CONNECTED }
        helper.close(); helper.drop(); until("it is looked for again") { mover.state.value.stage == MoveState.Stage.WAITING }; mover.leave()
    }

    @Test
    fun `the bar goes by what has come and the count by whole games, and only the consoles of this run are shown as coming`() {
        val gate = java.util.concurrent.CountDownLatch(1); val helper = helper().apply { take = setOf("psx"); this.gate = gate }; val mover = mover(helper); mover.open(mover.prepare()!!); helper.started = true
        until("half of the one game has come") { mover.state.value.let { it.moving && it.bytes > 20_000 } }; mover.state.value.let { assertEquals(0, it.arrived); assertTrue(MovePage.fraction(it)!! in 0.1f..0.9f, "$it"); assertEquals(mapOf("psx" to 1), it.expected) }
        val tiles = LibraryTiles.tiles(engine.library.flow.value.games, emptyMap(), mover.state.value).associate { it.system to it.kind }
        assertEquals(LibraryTiles.Kind.HELPER, tiles["psx"]); assertEquals(LibraryTiles.Kind.OPEN, tiles["snes"], "a console nobody chose is shown as coming"); gate.countDown(); until("it is over") { mover.state.value.ended }; mover.leave()
    }

    @Test
    fun `games copied from the PC to the server are said by their own number once no more are coming, never those that were there before, and the helper then has the new lists`() {
        val helper = helper(); val mover = HelperMover(engine, "Made-up Handheld", helper.port, host = { "127.0.0.1" }, silence = 5_000, apart = 30, every = 100).also(movers::add)
        mover.open(mover.prepare()!!); until("it is connected") { mover.state.value.stage == MoveState.Stage.CONNECTED }; until("the server has looked") { server.asked.any { it == "POST /api/tasks/scan" } }
        Thread.sleep(600); assertNull(mover.state.value.newGames, "games are said to be new that were there before")
        // While games are being copied every look finds more, and nothing is said. Once one look has found no more, they are, by their own number.
        val said = java.util.concurrent.CopyOnWriteArrayList<Int>(); val watch = CoroutineScope(Dispatchers.IO).launch { mover.state.collect { it.newGames?.let(said::add) } }
        for (n in 1..60) { server.copiedOnPc("gba", "From the PC $n.gba"); Thread.sleep(25); assertNull(mover.state.value.newGames, "said in the middle of the copy, after $n") }
        until("the new games are said") { mover.state.value.newGames != null }; until("they are said once, by their own number") { said.toList() == listOf(60) }; watch.cancel()
        // Read, and back at the steps: the next ones are counted from here.
        mover.again(); assertNull(mover.state.value.newGames); assertEquals(MoveState.Stage.CONNECTED, mover.state.value.stage); server.copiedOnPc("gba", "One more.gba"); until("the next one is said") { mover.state.value.newGames == 1 }
        until("the helper has the new list") { helper.hello!!.getJSONArray("down").toString().contains("From the PC 60.gba") }; mover.leave(); Thread.sleep(500); val asked = server.asked.size; Thread.sleep(400); assertEquals(asked, server.asked.size, "the server is asked on without the page")
    }

    @Test
    fun `games copied just before the page was opened, and not listed by the server yet, are new`() {
        val helper = helper(); val mover = HelperMover(engine, "Made-up Handheld", helper.port, host = { "127.0.0.1" }, silence = 5_000, apart = 30, every = 60).also(movers::add)
        server.copiedOnPc("snes", "Unlisted.sfc"); mover.open(mover.prepare()!!); until("it is said") { mover.state.value.newGames == 1 }
        // Behind another app the server is not asked.
        fun scans() = server.asked.count { it == "POST /api/tasks/scan" }
        mover.front(false); Thread.sleep(300); val then = scans(); Thread.sleep(400); assertEquals(then, scans(), "asked behind another app"); mover.front(true); until("it goes on") { scans() > then }; mover.leave()
    }

    @Test
    fun `while the server looks through its library already it is not counted and is asked again, and one that takes no order is counted all the same`() {
        val helper = helper(); val mover = HelperMover(engine, "Made-up Handheld", helper.port, host = { "127.0.0.1" }, silence = 5_000, apart = 30, every = 60).also(movers::add)
        fun answer(code: Int) { server.trouble = { if (it == "POST /api/tasks/scan") io.github.anakin06labs.pixelrelay.core.HttpResponse(code, ByteArray(0)) else null } }
        answer(409); mover.open(mover.prepare()!!); Thread.sleep(300); there(31, "gba", "Half Way", "Half Way.gba", bytes(31)); Thread.sleep(500)
        assertNull(mover.state.value.newGames, "counted in the middle of a look"); assertTrue(server.asked.count { it == "POST /api/tasks/scan" } > 2, "it is not asked again")
        answer(403); there(32, "gba", "The Other", "The Other.gba", bytes(32)); until("the new games are said") { mover.state.value.newGames != null }; mover.leave()
    }

    @Test
    fun `with its page still open the handheld is back after a run, with what is left, and what the run came to is said until the next one begins`() {
        val helper = helper().apply { started = true; stopAfter = 1 }; val mover = mover(helper); mover.open(mover.prepare()!!); until("it stopped") { mover.state.value.ended }
        until("the helper has the handheld again") { helper.hellos == 2 }; assertEquals(MoveState.Stage.STOPPED, mover.state.value.stage); assertEquals(1, mover.state.value.arrived)
        assertEquals(2, helper.hello!!.getJSONArray("down").length(), "the list is the one from before the run")
        helper.stopAfter = Int.MAX_VALUE; helper.started = true; until("the rest is over") { mover.state.value.stage == MoveState.Stage.DONE }; assertEquals(3, mover.state.value.arrived); assertEquals(1, mover.state.value.here["snes"])
        // After a run that went to its end as well: the next way finds it.
        until("it is back once more") { helper.hellos == 3 }; assertEquals(MoveState.Stage.DONE, mover.state.value.stage)
        // Read: the page is at its steps again, and the helper still sees this handheld.
        mover.again(); assertEquals(MoveState.Stage.CONNECTED, mover.state.value.stage)
        // The page is left: nobody looks any more.
        mover.leave(); assertEquals(MoveState.Stage.NONE, mover.state.value.stage); Thread.sleep(400); assertEquals(3, helper.hellos)
    }

    @Test
    fun `a page left while games are copied is not looked for after the run, and one opened again meanwhile is`() {
        val helper = helper(); val mover = mover(helper); val held = java.util.concurrent.atomic.AtomicReference(java.util.concurrent.CountDownLatch(1)); server.trouble = { if ("tasks/scan" in it) held.get().await(10, java.util.concurrent.TimeUnit.SECONDS); null }
        val run = mover.prepare()!!; mover.open(run); helper.started = true; until("games move") { mover.state.value.moving }; mover.leave(); held.get().countDown(); until("the run is over") { mover.state.value.ended }
        Thread.sleep(400); assertEquals(1, helper.hellos); mover.leave()
        here("gba/New one.gba", bytes(21)); engine.library.refreshNow(); held.set(java.util.concurrent.CountDownLatch(1)); helper.take = setOf("psx"); mover.open(mover.prepare()!!); helper.started = true; until("games move again") { mover.state.value.moving }
        mover.leave(); mover.open(run); assertTrue(mover.state.value.moving, "opening the page ended the run"); held.get().countDown(); until("it is back after the run") { helper.hellos == 3 }; mover.leave()
    }

    // ---- the page's own downloads, PR-SETUP-3.4, PR-SETUP-3.18 ----

    private fun session() = SetupSession(engine, RuntimeEnvironment.getApplication(), CoroutineScope(Dispatchers.IO))
    private fun page(ticked: Set<String>, free: Long?): LibraryTiles.Page {
        val state = engine.library.flow.value
        val going = LibraryTiles.going(state.games.associateBy { it.key }, state.transfers, engine.library.comingDown().keys)
        return LibraryTiles.Page(LibraryTiles.tiles(state.games, going, MoveState()), LibraryTiles.missing(state.games), true, ticked, free, going.values.sumOf { it.left }, MoveState())
    }

    @Test
    fun `downloads begun in setup arrive and sync no save, and unticking a console stops its games and no others`() {
        val session = session(); val held = java.util.concurrent.CountDownLatch(1); val reached = java.util.concurrent.CountDownLatch(1)
        server.trouble = { if ("/content/" in it) { reached.countDown(); held.await(10, java.util.concurrent.TimeUnit.SECONDS) }; null }
        session.download(setOf("snes", "psx"))
        assertTrue(reached.await(10, java.util.concurrent.TimeUnit.SECONDS))
        assertEquals(setOf("psx", "snes"), page(emptySet(), null).tiles.filter { it.kind == LibraryTiles.Kind.DOWNLOADING }.map { it.system }.toSet())
        session.stop("snes"); until("they are out of the queue") { engine.library.comingDown().size == 1 }; held.countDown()
        until("the other console is here") { File(games, "psx/Disc.chd").isFile && engine.library.flow.value.active.isEmpty() }
        until("the queue is empty") { engine.library.comingDown().isEmpty() }; Thread.sleep(300)
        assertEquals(emptyList(), File(games, "snes").list().orEmpty().toList()); assertEquals(emptyList(), halves())
        assertTrue(server.asked.none { "/api/saves" in it }, "a save was looked at before setup was over: ${server.asked}")
    }

    @Test
    fun `games on their way when the app was closed in setup go on when setup is opened again`() {
        server.trouble = { if ("/content/" in it) throw java.io.IOException("the app was closed") else null }
        session().download(setOf("psx"))
        until("it was cut off") { engine.library.flow.value.active.isEmpty() && server.asked.any { "/content/" in it } }
        assertFalse(File(games, "psx/Disc.chd").exists()); assertEquals(1, engine.library.comingDown().size)
        server.trouble = { null }; engine = Engine.forTest(RuntimeEnvironment.getApplication())
        GamesService.goOn(RuntimeEnvironment.getApplication(), engine)
        until("it is here") { File(games, "psx/Disc.chd").isFile }
        assertTrue(File(games, "psx/Disc.chd").readBytes().contentEquals(bytes(11)))
    }

    @Test
    fun `consoles that do not fit cannot be downloaded, with what is already on its way counted, and one no emulator here plays is a console like any other`() {
        fun lit(page: LibraryTiles.Page) = LibraryStep.foot(LibraryStep.Phase.TILES, page, side = 0, begun = false, helper = true, inSetup = true).main
        assertEquals(Main("Download", true), lit(page(setOf("snes"), 100_000))); assertEquals(Main("Download", false), lit(page(setOf("snes"), 99_999)))
        // Fifty thousand bytes more are already on their way.
        val coming = page(setOf("snes"), 100_000).copy(left = 50_000); assertEquals(Main("Download", false), lit(coming)); 
        val none = page(setOf("psx"), null)
        none.tiles.single { it.system == "psx" }.let { assertTrue(it.pressable); assertTrue(Regex("1 game · .+").matches(it.line), it.line) }; assertEquals(setOf("psx"), none.ticked); assertEquals(Main("Download", true), lit(none))
        assertEquals(listOf("Not enough storage", "SD card · 97 KB free", "97 KB free"), listOf(page(setOf("snes"), 99_999).room("SD card"), page(emptySet(), 99_999).room("SD card"), page(emptySet(), 99_999).roomShort("SD card")))
        // What is ticked against the room: one unit where both have the same.
        assertEquals(listOf("SD card · 97 of 117 KB", "97 of 117 KB", "97 KB of 4.0 GB"), listOf(page(setOf("snes"), 120_000).room("SD card"), page(setOf("snes"), 120_000).roomShort("SD card"), page(setOf("snes"), 4L shl 30).roomShort("SD card")))
    }
}
