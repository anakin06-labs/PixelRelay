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
        override fun states() = held.values.map { it.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?): RemoteState {
            val state = RemoteState(held[fileName]?.first?.id ?: nextId++, rom.id, fileName, RommClient.md5(data), time, data.size.toLong(), core)
            held[fileName] = state to data
            return state
        }
        override fun download(state: RemoteState) = held.getValue(state.fileName).second
    }

    private inner class Device(val server: Server) {
        val root: File = Files.createTempDirectory("states").toFile()
        val keep: File = Files.createTempDirectory("keep").toFile()
        val ledger = StateLedger(Files.createTempDirectory("ledger").toFile().resolve("states.json"))
        var open = false
        fun put(path: String, bytes: ByteArray, at: Long = now - 300_000) = File(root, path).apply { parentFile.mkdirs(); writeBytes(bytes); setLastModified(at) }
        fun sync(wanted: Boolean = true) = StateSyncRunner(ledger, listOf(rom), server, keep, mayWrite = { !open }, wanted = { wanted }, clock = { now }).run(root)
            .associate { it.slot to it.outcome }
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

    @Test
    fun `a state arrives in the folder it was sent from on a device with no states yet`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        assertEquals(StateOutcome.RECEIVED, b.sync()["0"])
        assertContentEquals(ByteArray(500) { 1 }, File(b.root, "mGBA/Game.state").readBytes())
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
    fun `a state for a game that is not on this device is not fetched`() {
        val server = Server()
        val a = Device(server); val b = Device(server)
        a.put("mGBA/Game.state", ByteArray(500) { 1 }); a.sync()
        b.put("mGBA/Other.state", ByteArray(500) { 7 })
        assertTrue(StateOutcome.RECEIVED !in b.sync(wanted = false).values)
        assertTrue(!File(b.root, "mGBA/Game.state").exists())
    }
}
