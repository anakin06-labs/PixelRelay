package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StateSyncTest {
    private val rom = RemoteRom(1, "gba", "Game")
    private var now = System.currentTimeMillis()

    /** A stand-in server: one state per game and file name, no earlier copies, as the real one keeps them. */
    private class Server : StateServer {
        val held = mutableMapOf<String, Pair<RemoteState, ByteArray>>()
        private var nextId = 1L
        var time = 0L
        var onUpload: () -> Unit = {}
        override fun states() = held.values.map { it.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?): RemoteState {
            val state = RemoteState(held[fileName]?.first?.id ?: nextId++, rom.id, fileName, RommClient.md5(data), time, data.size.toLong(), core)
            held[fileName] = state to data; onUpload()
            return state
        }
        var onDownload: () -> Unit = {}
        override fun download(state: RemoteState) = held.getValue(state.fileName).second.also { onDownload() }
    }

    private inner class Device(val server: Server) {
        var root: File = Files.createTempDirectory("states").toFile()
        val keep: File = Files.createTempDirectory("keep").toFile()
        val ledger = StateLedger(Files.createTempDirectory("ledger").toFile().resolve("states.json"))
        var open = false
        var pausedNow = false
        fun put(path: String, bytes: ByteArray, at: Long = now - 300_000) = File(root, path).apply { parentFile.mkdirs(); writeBytes(bytes); setLastModified(at) }
        var reads = 0
        fun paths() = StateSyncRunner(ledger, listOf(rom), server, keep, clock = { now }).run(root).map { it.path }
        fun sync(wanted: Boolean = true) = StateSyncRunner(ledger, listOf(rom), server, keep, mayWrite = { !open }, wanted = { wanted }, clock = { now }, read = { reads++; it.readBytes() }, pausedNow = { pausedNow }, cores = StateCores(listOf(Played("Game", "", "mGBA")))).run(root)
            .associate { it.slot to it.outcome }
    }

    @Test
    fun `a state in step whose record does not say where it lies is noted once, and is no new one at every look`() {
        val server = Server(); val root = Files.createTempDirectory("states").toFile(); val book = Files.createTempDirectory("ledger").toFile().resolve("states.json")
        val file = File(root, rom.nameNoExtension + ".state").apply { writeBytes(ByteArray(900) { 1 }); setLastModified(now - 300_000) }; server.time = now - 200_000
        fun look() = StateSyncRunner(StateLedger(book), listOf(rom), server, Files.createTempDirectory("keep").toFile(), clock = { now }).run(root).single().outcome
        fun known() = StateLedger(book).madeIn("0", file.name, StateStamp(file.length(), file.lastModified())).isNotEmpty()
        look(); assertTrue(known())
        // As it was kept before.
        book.writeText(book.readText().replace(Regex(",?\"path\":\"[^\"]*\""), "")); assertTrue(!known(), book.readText())
        assertEquals(StateOutcome.IN_SYNC, look()); assertTrue(known(), "its game's file is read at every look"); assertEquals(1, server.held.size)
    }

    @Test
    fun `state files are told from their names`() {
        assertEquals("Game" to "0", StateScanner.parse("Game.state"))
        assertEquals("Game" to "3", StateScanner.parse("Game.state3"))
        assertEquals("Game (USA)" to "auto", StateScanner.parse("Game (USA).state.auto"))
        assertNull(StateScanner.parse("Game.state.png"))
        assertNull(StateScanner.parse("Game.srm"))
        assertEquals("Game.state.auto", StateScanner.fileName("Game", "auto"))
        assertEquals("Game.state", StateScanner.fileName("Game", "0"))
    }

    // ---- PR-SYNC-1 ----

    @Test
    fun `Pause in the middle of a look at save states stops the rest of it`() {
        val server = Server(); val a = Device(server); val b = Device(server); val name = rom.nameNoExtension
        a.put("$name.state", ByteArray(900) { 1 }); a.put("$name.state1", ByteArray(900) { 2 }); server.time = now - 200_000
        server.onUpload = { a.pausedNow = true }; a.sync(); assertEquals(1, server.held.size, "it went on while paused")
        server.onUpload = {}; a.pausedNow = false; a.sync(); assertEquals(2, server.held.size)
        b.pausedNow = true; b.sync(); assertTrue(b.root.walk().none { it.isFile }, "a state arrived while paused")
        b.pausedNow = false; b.sync(); assertEquals(2, b.root.walk().count { it.isFile })
    }

    // ---- PR-STATE-2 ----

    @Test
    fun `each emulator's state names give the game and the slot`() {
        assertEquals("UCUS98737" to "0", StateRules.ppsspp("UCUS98737_2.00_0.ppst"))
        assertNull(StateRules.ppsspp("UCUS98737_2.00_0.jpg"))
        assertEquals("000ec300" to "0", StateRules.azahar("00040000000EC300.00.cst"))
        assertEquals("00033500" to "1", StateRules.azahar("0004000000033500.01.cst"))
        assertNull(StateRules.azahar("00033500.01.cst"))
        assertEquals("Origin Heart Gold (4.0.3-EN-1.0.0-RC8)" to "1", StateRules.melonDs("Origin Heart Gold (4.0.3-EN-1.0.0-RC8).ml1"))
        assertNull(StateRules.melonDs("Game.sav"))
        assertEquals("SLUS-21242" to "0", StateRules.pcsx2("SLUS-21242 (D224D348).00.p2s"))
        assertEquals("SCUS-97481" to "1", StateRules.pcsx2("SCUS-97481 (2F123FD8).01.armsx2.p2s"))
        assertEquals("SCUS-97481" to "auto", StateRules.pcsx2("SCUS-97481 (2F123FD8).resume.p2s"))
        for (not in listOf("SLUS-21242 (D224D348).00.p2s.backup", "SLUS-21242 (D224D348).autosave.p2s", "SLUS-21242 (D224D348).00.p2s.drop")) assertNull(StateRules.pcsx2(not), not)
        assertEquals("GAFE" to "0", StateRules.dolphin("GAFE01.s00"))
        assertEquals("GAFE" to "9", StateRules.dolphin("GAFE01.s09"))
        assertNull(StateRules.dolphin("lastState.sav"))
        val print = "0CA3CC4A85BE56220FD52BCB853010A1CC1A6C723CAAB68A04E03C5203B8EF58"
        assertEquals(print to "2", StateRules.gopher64("EEPROMFS Test 4k-$print.state2"))
        assertEquals("4b3d4957" to "0", StateRules.pokeDaisy("4b3d4957.ss0"))
        for (not in listOf("4b3d4957.ss0.bak", "4b3d4957.ss0.png", "4b3d4957.resume", "4b3d4957.game.txt")) assertNull(StateRules.pokeDaisy(not), not)
        // None of them takes another's file, or RetroArch's, for its own.
        for (name in listOf("Game.state", "Game.state1", "Game.srm")) assertNull(StateRules.ppsspp(name) ?: StateRules.azahar(name) ?: StateRules.melonDs(name))
        assertNull(StateScanner.parse("UCUS98737_2.00_0.ppst") ?: StateScanner.parse("Game.ml1"))
    }

    @Test
    fun `a state of another emulator goes to a second device under the name the emulator there reads`() {
        val server = Server()
        val psp = RemoteRom(7, "psp", "Daxter (USA)"); val ds = RemoteRom(8, "nds", "Heart Gold")
        fun device(dsName: String?): Pair<File, () -> List<StateStatus>> {
            val root = Files.createTempDirectory("states").toFile()
            val ledgers = Files.createTempDirectory("ledger").toFile()
            fun run(kind: String, parse: (String) -> Pair<String, String>?, rom: RemoteRom, key: String?, name: (String, String) -> String?) = StateSyncRunner(
                StateLedger(File(ledgers, "$kind.json")), listOf(psp, ds), server, File(ledgers, "keep-$kind"), (gameFile(rom.platform, "Game file.bin") to rom as RemoteRom?).let { one -> GamesByCode(KnownTies(listOf(one)), { save -> one.first.takeIf { save.stem == key } }) }, clock = { now }, parse = parse,
                named = { _, slot, sent -> name(slot, sent) },
            ).run(root)
            return root to { run("ppsspp", StateRules::ppsspp, psp, "UCUS98737") { _, sent -> sent } + run("melonds", StateRules::melonDs, ds, dsName) { slot, _ -> dsName?.let { "$it.ml$slot" } } }
        }
        val (a, syncA) = device("Heart Gold (USA)"); val (b, syncB) = device("heart gold")
        File(a, "UCUS98737_2.00_0.ppst").apply { writeBytes(ByteArray(300) { 1 }); setLastModified(now - 300_000) }
        File(a, "Heart Gold (USA).ml1").apply { writeBytes(ByteArray(200) { 2 }); setLastModified(now - 300_000) }
        // A RetroArch state in the same folder is not theirs.
        File(a, "Daxter (USA).state").apply { writeBytes(ByteArray(100) { 3 }); setLastModified(now - 300_000) }
        assertEquals(listOf(StateOutcome.SENT, StateOutcome.SENT), syncA().map { it.outcome })
        assertEquals(setOf("UCUS98737_2.00_0.ppst", "Heart Gold (USA).ml1"), server.held.keys)
        assertEquals(listOf(StateOutcome.RECEIVED, StateOutcome.RECEIVED), syncB().map { it.outcome })
        // PPSSPP's keeps the name it was given; melonDS's takes the name of the game file on that device.
        assertContentEquals(ByteArray(300) { 1 }, File(b, "UCUS98737_2.00_0.ppst").readBytes())
        assertContentEquals(ByteArray(200) { 2 }, File(b, "heart gold.ml1").readBytes())
        assertEquals(listOf(StateOutcome.IN_SYNC, StateOutcome.IN_SYNC), syncB().map { it.outcome })
    }

    @Test
    fun `two emulators that name their states alike keep them apart on the server`() {
        val name = "SLUS-21242 (D224D348).00.p2s"
        val a = StateRules.marked(name, "armsx2"); val b = StateRules.marked(name, "nethersx2")
        assertTrue(a != b)
        for ((sent, line) in listOf(a to "armsx2", b to "nethersx2")) { assertEquals("SLUS-21242" to "0", StateRules.pcsx2(sent)); assertEquals(name, StateRules.plain(sent, line)) }
        assertEquals("Game_1.state", StateRules.plain(StateRules.marked("Game_1.state", "other"), "other"))
    }

    @Test
    fun `a state whose fingerprint on the server is not the file's own is still in step, and moves only when it changes`() {
        // The server reads into an archive and works out a fingerprint of its own.
        val inner = Server()
        val server = object : StateServer {
            fun own(state: RemoteState) = state.copy(md5 = "of the archive " + state.md5)
            override fun states() = inner.states().map(::own)
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?) = own(inner.upload(rom, fileName, data, core))
            override fun download(state: RemoteState) = inner.download(state)
        }
        fun archive(fill: Int) = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4) + ByteArray(500) { fill.toByte() }
        class Side { val root = Files.createTempDirectory("s").toFile(); val ledger = StateLedger(Files.createTempDirectory("l").toFile().resolve("s.json"))
            fun sync() = StateSyncRunner(ledger, listOf(rom), server, Files.createTempDirectory("k").toFile(), clock = { now }).run(root).single().outcome }
        val a = Side(); val b = Side()
        File(a.root, "Game.state").apply { writeBytes(archive(1)); setLastModified(now - 300_000) }
        inner.time = now - 300_000
        assertEquals(listOf(StateOutcome.SENT, StateOutcome.IN_SYNC), listOf(a.sync(), a.sync()))
        assertEquals(listOf(StateOutcome.RECEIVED, StateOutcome.IN_SYNC), listOf(b.sync(), b.sync()))
        inner.time = now - 100_000
        File(b.root, "Game.state").apply { writeBytes(archive(2)); setLastModified(now - 100_000) }
        assertEquals(listOf(StateOutcome.SENT, StateOutcome.IN_SYNC), listOf(b.sync(), b.sync()))
        assertEquals(listOf(StateOutcome.RECEIVED, StateOutcome.IN_SYNC), listOf(a.sync(), a.sync()))
        assertContentEquals(archive(2), File(a.root, "Game.state").readBytes())
    }

    @Test
    fun `a state made while a newer one is being fetched is not written over`() {
        for (first in listOf(true, false)) {
            val server = Server(); val a = Device(server); val b = Device(server)
            server.time = now - 300_000; b.put("Game.state", ByteArray(500) { 1 }, now - 300_000); b.sync()
            if (!first) { a.sync(); server.time = now - 200_000; b.put("Game.state", ByteArray(500) { 2 }, now - 200_000); b.sync() }
            server.onDownload = { a.put("Game.state", ByteArray(500) { 3 }, now - 5_000); server.onDownload = {} }
            assertEquals(StateOutcome.WAITING, a.sync()["0"]); assertEquals(3, File(a.root, "Game.state").readBytes()[0].toInt())
            now += 200_000; server.time = now; assertEquals(StateOutcome.SENT, a.sync()["0"]); assertEquals(3, server.held.values.single().second[0].toInt())
        }
    }

    @Test
    fun `another core's state is never put over this one's`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        server.time = now - 300_000
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        b.put("gpSP/Game.state", ByteArray(500) { 2 }, now - 100_000); server.time = now - 100_000
        assertEquals(StateOutcome.SENT, b.sync()["0"])
        a.sync(); a.sync()
        assertContentEquals(ByteArray(500) { 1 }, File(a.root, "mGBA/Game.state").readBytes())
        assertTrue(!File(a.root, "gpSP/Game.state").exists())
        // Nor on the server: it has both, and each core's goes on by itself, on every device that has that core's.
        assertEquals(mapOf("mGBA" to 1, "gpSP" to 2), server.held.values.associate { (state, data) -> state.folder.orEmpty() to data[0].toInt() })
        val other = Device(server); other.put("mGBA/Game.state", ByteArray(500) { 1 }); other.sync()
        now += 600_000; server.time = now; a.put("mGBA/Game.state", ByteArray(500) { 3 }, now - 100_000); assertEquals(StateOutcome.SENT, a.sync()["0"]); assertEquals(StateOutcome.IN_SYNC, b.sync()["0"])
        assertEquals(StateOutcome.RECEIVED, other.sync()["0"]); assertEquals(3, File(other.root, "mGBA/Game.state").readBytes()[0].toInt()); assertEquals(2, File(b.root, "gpSP/Game.state").readBytes()[0].toInt())
        b.put("gpSP/Game.state", ByteArray(500) { 4 }, now - 90_000); assertEquals(StateOutcome.SENT, b.sync()["0"])
        assertEquals(mapOf("mGBA" to 3, "gpSP" to 4), server.held.values.associate { (state, data) -> state.folder.orEmpty() to data[0].toInt() })
        // One device with states of both: the slot is the one made last, and it settles.
        val c = Device(Server())
        c.put("mGBA/Game.state", ByteArray(500) { 1 }, now - 300_000); c.put("gpSP/Game.state", ByteArray(500) { 2 }, now - 200_000)
        c.sync(); val sent = c.server.held.values.single().second
        c.sync(); c.sync()
        assertContentEquals(sent, c.server.held.values.single().second); assertEquals(2, sent[0].toInt())
    }

    @Test
    fun `a state is not replaced when the copy of it could not be kept`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync(); b.sync()
        // The place the older one is kept in cannot be written to.
        b.keep.deleteRecursively(); b.keep.writeText("not a folder")
        server.time = now - 100_000
        a.put("mGBA/Game.state", ByteArray(500) { 2 }, now - 100_000); a.sync()
        assertEquals(StateOutcome.FAILED, b.sync()["0"])
        assertContentEquals(ByteArray(500) { 1 }, File(b.root, "mGBA/Game.state").readBytes())
        // With room for it again, the newer one arrives and the older is kept.
        b.keep.delete(); b.keep.mkdirs()
        assertEquals(StateOutcome.RECEIVED, b.sync()["0"])
        assertContentEquals(ByteArray(500) { 1 }, b.keep.walkTopDown().single { it.isFile }.readBytes())
    }

    @Test
    fun `a state arrives in the folder it was sent from on a device with no states yet`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        assertEquals(StateOutcome.RECEIVED, b.sync()["0"])
        assertContentEquals(ByteArray(500) { 1 }, File(b.root, "mGBA/Game.state").readBytes())
        // One made a moment ago elsewhere has arrived whole: it is not taken for one still being written.
        server.time = now - 5_000
        a.put("mGBA/Game.state", ByteArray(500) { 2 }, now - 120_000); a.sync()
        assertEquals(listOf(StateOutcome.RECEIVED, StateOutcome.IN_SYNC), listOf(b.sync()["0"], b.sync()["0"]))
    }

    @Test
    fun `a state that was downloaded is as old as it was on the server`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        server.time = now - 864_000_000
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync(); b.sync()
        fun age() = (now - File(b.root, "mGBA/Game.state").lastModified()) / 1000
        assertEquals(864_000, age())
        server.time = now - 432_000_000
        a.put("mGBA/Game.state", ByteArray(500) { 2 }, now - 200_000); a.sync(); b.sync()
        assertEquals(432_000, age())
        assertEquals(StateOutcome.IN_SYNC, b.sync()["0"], "and nothing is sent back because of it")
    }

    @Test
    fun `a device that sorts its states and has no folder for the system takes the folder the state was sent from`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        b.put("Snes9x/Else.state", ByteArray(500) { 7 })
        assertEquals(StateOutcome.RECEIVED, b.sync()["0"])
        assertTrue(File(b.root, "mGBA/Game.state").isFile)
    }

    @Test
    fun `a state goes in the folder it was sent from, whatever this device's own states look like`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        b.put("Else.state", ByteArray(500) { 7 })
        b.sync()
        assertTrue(File(b.root, "mGBA/Game.state").isFile)
        assertTrue(!File(b.root, "Game.state").exists())
    }

    @Test
    fun `a state is never put in a folder whose name could point outside the states folder`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        val (state, data) = server.held.getValue("Game.state")
        server.held["Game.state"] = state.copy(folder = "../out") to data
        b.put("Snes9x/Else.state", ByteArray(500) { 7 })
        assertEquals(StateOutcome.WAITING, b.sync()["0"])
        assertEquals(listOf("Snes9x"), b.root.listFiles()!!.map { it.name })
    }

    @Test
    fun `a state made on one device arrives on another, slot by slot`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.put("mGBA/Game.state2", ByteArray(500) { 2 })
        assertEquals(mapOf("0" to StateOutcome.SENT, "2" to StateOutcome.SENT), a.sync())
        // B has made one state of its own in this game, so where the game's states go is known.
        b.put("mGBA/Game.state.auto", ByteArray(500) { 9 })
        val got = b.sync()
        assertEquals(StateOutcome.RECEIVED, got["0"]); assertEquals(StateOutcome.RECEIVED, got["2"]); assertEquals(StateOutcome.SENT, got["auto"])
        assertContentEquals(ByteArray(500) { 2 }, File(b.root, "mGBA/Game.state2").readBytes())
        assertEquals(StateOutcome.IN_SYNC, a.sync()["0"])
        assertTrue(File(a.root, "mGBA/Game.state.auto").isFile)
    }

    @Test
    fun `a name from the server that could point outside the folder is never used as a file name`() {
        for (bad in listOf("../Game.srm", "..", "a/b.srm", "a\\b.srm", "", "Game\u0000.srm")) assertTrue(!safeFileName(bad), bad)
        for (fine in listOf("Game.srm", "Game: The Sequel (USA).state.auto", "..Game.srm")) assertTrue(safeFileName(fine), fine)
        // A state whose game is named that way on the server is not written anywhere.
        val server = Server()
        val bad = RemoteRom(2, "gba", "../../Escape")
        server.upload(bad, "../../Escape.state", ByteArray(100) { 1 }, null)
        val root = Files.createTempDirectory("states").toFile().resolve("deep/er/states").apply { mkdirs() }
        StateSyncRunner(StateLedger(Files.createTempDirectory("ledger").toFile().resolve("s.json")), listOf(bad), server, Files.createTempDirectory("keep").toFile(), clock = { now }).run(root)
        assertEquals(emptyList(), root.parentFile.parentFile.walkTopDown().filter { it.isFile }.toList())
    }

    @Test
    fun `what the last look at the states found is the same when read back`() {
        val a = Device(Server()); a.put("mGBA/Game.state", ByteArray(50) { 1 }); a.sync()
        val found = StateSyncRunner(a.ledger, listOf(rom), a.server, a.keep, clock = { now }).run(a.root)
        val file = Files.createTempDirectory("cache").toFile().resolve("s.json")
        StateCache.write(file, found)
        assertEquals(found, StateCache.read(file)); assertEquals(1, found.size)
        assertEquals(emptyList(), StateCache.read(File(file.parentFile, "none.json")))
    }

    @Test
    fun `a state that has not been touched is not read again`() {
        val a = Device(Server())
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.put("mGBA/Game.state2", ByteArray(500) { 2 })
        a.sync()
        a.reads = 0
        assertEquals(mapOf("0" to StateOutcome.IN_SYNC, "2" to StateOutcome.IN_SYNC), a.sync())
        assertEquals(0, a.reads, "state files read whole although nothing had touched them")
        // One is written again: that one is read, and goes up.
        a.put("mGBA/Game.state2", ByteArray(500) { 3 }, now - 200_000)
        assertEquals(mapOf("0" to StateOutcome.IN_SYNC, "2" to StateOutcome.SENT), a.sync())
        assertEquals(1, a.reads)
    }

    @Test
    fun `a change goes across, and when both changed the newer one wins and the older is kept once`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        b.put("mGBA/Game.state", ByteArray(500) { 1 }); b.sync()
        // Only A changes: B takes it.
        server.time = now - 200_000
        a.put("mGBA/Game.state", ByteArray(500) { 2 }, now - 200_000); assertEquals(StateOutcome.SENT, a.sync()["0"])
        assertEquals(StateOutcome.RECEIVED, b.sync()["0"])
        assertContentEquals(ByteArray(500) { 1 }, b.keep.listFiles()!!.single().readBytes())
        // Both change: B's is newer, so B's goes up and A takes it.
        server.time = now - 150_000
        a.put("mGBA/Game.state", ByteArray(500) { 3 }, now - 150_000); a.sync()
        b.put("mGBA/Game.state", ByteArray(500) { 4 }, now - 100_000)
        server.time = now - 100_000
        assertEquals(StateOutcome.SENT, b.sync()["0"])
        assertEquals(StateOutcome.RECEIVED, a.sync()["0"])
        assertContentEquals(ByteArray(500) { 4 }, File(a.root, "mGBA/Game.state").readBytes())
    }

    @Test
    fun `of two states the server took in the same second, the one it took last is the slot's`() {
        // The server dates a state to the whole second. Two under different names for one slot, taken in the same second (F38).
        val server = Server(); val b = Device(server)
        server.time = now - 400_000
        val first = ByteArray(600) { 1 }; val last = ByteArray(600) { 2 }
        server.upload(rom, "Game.state", first, null)
        server.upload(rom, "Game (mGBA).state", last, null)
        File(b.root, "Game.gba").writeBytes(ByteArray(10))
        b.sync()
        val got = b.root.walk().filter { it.isFile && it.name.endsWith(".state") }.toList()
        assertEquals(1, got.size, "both came, or none: " + got.map { it.name })
        assertContentEquals(last, got.single().readBytes(), "the one the server took first was taken as the slot's")
    }

    // ---- PR-STATE-1: a state never goes backwards (F139) ----

    @Test
    fun `an older state found where the emulator went back to never goes over the newer one`() {
        val server = Server(); val duo = Device(server); val nova = Device(server)
        val first = duo.root; val custom = Files.createTempDirectory("custom").toFile()
        val old = ByteArray(700) { 1 }; val new = ByteArray(900) { 2 }
        // The state as it was in the emulator's own folder, in step everywhere.
        server.time = now - 5_000_000
        duo.put("Game.state", old, now - 5_000_000); assertEquals(StateOutcome.SENT, duo.sync()["0"])
        nova.sync()
        // The emulator is pointed at another folder, and a state is made there.
        duo.root = custom; server.time = now - 600_000
        duo.put("Game.state", new, now - 600_000); assertEquals(StateOutcome.SENT, duo.sync()["0"])
        assertEquals(StateOutcome.RECEIVED, nova.sync()["0"])
        // And back: the old one is still lying in the first folder. It is older than what went up, and is no change made now.
        duo.root = first; server.time = now - 300_000
        val said = duo.sync()["0"]
        assertContentEquals(new, server.held.getValue("Game.state").second, "the older state went over the newer one on the server ($said)")
        nova.sync(); assertContentEquals(new, File(nova.root, "Game.state").readBytes(), "the other device went back to the older state")
        // The emulator here gets the newer one, and the older is kept once.
        assertEquals(StateOutcome.RECEIVED, said)
        assertContentEquals(new, File(first, "Game.state").readBytes())
        assertContentEquals(old, duo.keep.listFiles()!!.single().readBytes())
        // The emulator still open: nothing is written under it, and nothing goes up either.
        duo.root = custom; duo.sync(); duo.root = Files.createTempDirectory("third").toFile(); duo.put("Game.state", old, now - 5_000_000); duo.open = true
        assertEquals(StateOutcome.WAITING, duo.sync()["0"])
        assertContentEquals(new, server.held.getValue("Game.state").second)
    }

    @Test
    fun `an older copy put back by hand does not go up, and one made since does`() {
        val server = Server(); val a = Device(server)
        server.time = now - 900_000
        a.put("Game.state", ByteArray(500) { 1 }, now - 900_000); a.sync()
        server.time = now - 600_000
        a.put("Game.state", ByteArray(500) { 2 }, now - 600_000); assertEquals(StateOutcome.SENT, a.sync()["0"])
        // A copy from before is put back with its old time: it is not a newer state.
        a.put("Game.state", ByteArray(500) { 1 }, now - 900_000); a.sync()
        assertContentEquals(ByteArray(500) { 2 }, server.held.getValue("Game.state").second, "an older copy went up")
        // One made after what was sent is a change, and goes.
        server.time = now - 200_000
        a.put("Game.state", ByteArray(500) { 3 }, now - 200_000); assertEquals(StateOutcome.SENT, a.sync()["0"])
        assertContentEquals(ByteArray(500) { 3 }, server.held.getValue("Game.state").second)
    }

    @Test
    fun `whichever folders an emulator is moved between, with older states lying in them, the server never goes back`() {
        for (seed in 1..40) {
            val lot = java.util.Random(seed.toLong())
            val server = Server(); val a = Device(server); val b = Device(server)
            val folders = List(4) { Files.createTempDirectory("f$it").toFile() }
            // The time each content was made at, so that "older" can be told by the test.
            val madeAt = mutableMapOf<Int, Long>()
            var tick = now - 9_000_000; var next = 1; var newest = 0
            // Older states lying about in some of the folders from the start.
            for (folder in folders) if (lot.nextBoolean()) { tick += 10_000; madeAt[next] = tick; File(folder, "Game.state").apply { writeBytes(ByteArray(300) { next.toByte() }); setLastModified(tick) }; next++ }
            repeat(12) { step ->
                a.root = folders[lot.nextInt(folders.size)]; tick += 60_000; server.time = tick
                if (lot.nextInt(3) == 0) { madeAt[next] = tick; a.put("Game.state", ByteArray(300) { next.toByte() }, tick); next++ }
                a.sync(); b.sync()
                val held = server.held["Game.state"]?.second?.first()?.toInt() ?: return@repeat
                assertTrue(madeAt.getValue(held) >= madeAt.getOrDefault(newest, 0), "seed $seed step $step: the server went back from state $newest to $held")
                newest = held
                File(b.root, "Game.state").takeIf { it.isFile }?.let { assertEquals(held, it.readBytes().first().toInt(), "seed $seed step $step: the other device does not have the server's") }
            }
        }
    }

    @Test
    fun `a state is left alone while it is being written or the emulator is open, and one deleted here stays deleted`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }, now - 5_000)
        assertEquals(StateOutcome.WAITING, a.sync()["0"])
        now += 120_000
        assertEquals(StateOutcome.SENT, a.sync()["0"])
        b.put("mGBA/Game.state", ByteArray(500) { 1 }); b.sync()
        server.time = now
        a.put("mGBA/Game.state", ByteArray(500) { 2 }, now - 90_000); a.sync()
        b.open = true
        assertEquals(StateOutcome.WAITING, b.sync()["0"])
        assertContentEquals(ByteArray(500) { 1 }, File(b.root, "mGBA/Game.state").readBytes())
        b.open = false
        assertEquals(StateOutcome.RECEIVED, b.sync()["0"])
        // Deleted on B: not fetched back, and the server's copy is untouched.
        File(b.root, "mGBA/Game.state").delete()
        b.put("mGBA/Game.state5", ByteArray(500) { 5 })
        b.sync(); b.sync()
        assertTrue(!File(b.root, "mGBA/Game.state").exists())
        assertTrue(server.held.containsKey("Game.state"))
    }

    @Test
    fun `a save state that arrived is as old as when it was made`() {
        val server = Server().apply { time = now - 200_000 }
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync(); b.sync()
        // Not every folder lets a file be given its time: then it has that of its arriving.
        File(b.root, "mGBA/Game.state").setLastModified(now - 150_000)
        fun at(device: Device) = StateSyncRunner(device.ledger, listOf(rom), server, device.keep, clock = { now }).run(device.root).single().atMillis
        assertEquals(now - 200_000, at(b)); assertEquals(now - 300_000, at(a))
        // Saved again there, it is new again.
        b.put("mGBA/Game.state", ByteArray(500) { 2 }, now - 100_000); assertEquals(now - 100_000, at(b))
    }

    @Test
    fun `a slot deleted here takes a newer state made elsewhere, and never the deleted one`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync(); b.sync()
        val file = File(b.root, "mGBA/Game.state")
        assertTrue(file.delete())
        repeat(3) { b.sync(); assertTrue(!file.exists()) }
        now += 600_000; server.time = now
        a.put("mGBA/Game.state", ByteArray(500) { 2 }, now - 90_000); a.sync()
        assertEquals(StateOutcome.RECEIVED, b.sync()["0"])
        assertContentEquals(ByteArray(500) { 2 }, file.readBytes())
        // Deleted again: that one stays away too, and the device that made it keeps it.
        assertTrue(file.delete())
        repeat(3) { b.sync(); a.sync(); assertTrue(!file.exists()) }
        assertContentEquals(ByteArray(500) { 2 }, File(a.root, "mGBA/Game.state").readBytes())
    }

    @Test
    fun `a save state whose game is not on this device is not shown`() {
        val a = Device(Server()); a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.put("mGBA/Nobody.state", ByteArray(500) { 7 })
        assertEquals(listOf("mGBA/Game.state"), a.paths()); assertTrue(File(a.root, "mGBA/Nobody.state").isFile)
    }

    @Test
    fun `a state for a game that is not on this device is not fetched`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        b.put("mGBA/Other.state", ByteArray(500) { 7 })
        assertTrue(StateOutcome.RECEIVED !in b.sync(wanted = false).values)
        assertTrue(!File(b.root, "mGBA/Game.state").exists())
    }
}
