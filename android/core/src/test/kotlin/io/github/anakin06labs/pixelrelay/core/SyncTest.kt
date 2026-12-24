package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Two devices and one server, with the things owners of two handhelds really do. */
class SyncTest {
    private var now = 10_000_000L
    private val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "gba", "Other (USA)"))

    /** A stand-in server that keeps every version it is sent. */
    private inner class Server : SaveServer {
        val versions = mutableMapOf<Long, MutableList<Pair<RemoteSave, ByteArray>>>()
        var reachable = true
        var corruptDownloads = false
        private var nextId = 1L

        fun put(romId: Long, data: ByteArray): RemoteSave {
            val save = RemoteSave(nextId++, romId, RommClient.md5(data), "t%06d".format(nextId), "x.srm", data.size.toLong(), null)
            versions.getOrPut(romId) { mutableListOf() } += save to data
            return save
        }

        fun current(romId: Long): ByteArray? = versions[romId]?.last()?.second

        override fun currentSaves(): Map<Long, RemoteSave> {
            if (!reachable) throw RommException(0, "could not reach the server")
            return versions.mapValues { it.value.last().first }
        }

        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            if (!reachable) throw RommException(0, "could not reach the server")
            return UploadResult.Stored(put(rom.id, data).id)
        }

        override fun download(save: RemoteSave): ByteArray {
            val data = versions.getValue(save.romId).first { it.first.id == save.id }.second
            return if (corruptDownloads) data.copyOf(data.size / 2) else data
        }

        override fun deleteAll(romId: Long) {
            versions.remove(romId)
        }
    }

    private inner class Device(val server: Server) {
        val saves: File = Files.createTempDirectory("saves").toFile()
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        var emulatorOpen = false
        val log = mutableListOf<String>()
        var gameHere = true
        val runner = SyncRunner(ledger, roms, server, mayWrite = { !emulatorOpen }, wanted = { gameHere }, log = { log += it })

        fun put(path: String, data: ByteArray): File =
            File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - 120_000) }

        fun read(path: String): ByteArray = File(saves, path).readBytes()

        fun sync(paused: Boolean = false): Map<String, GameStatus> {
            // Files the engine wrote carry the real time; put them on the test's clock, settled.
            saves.walkTopDown().filter { it.isFile && it.lastModified() > now }.forEach { it.setLastModified(now - 120_000) }
            return runner.run(saves, paused).associateBy { it.title }
        }

        fun state(title: String = "Game (USA)", paused: Boolean = false): GameState = sync(paused).getValue(title).state
    }

    private val server = Server()
    private val a = Device(server)
    private val b = Device(server)
    private val path = "mGBA/Game (USA).srm"

    private fun v(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }

    /** Normal play: a small part of the save changes. */
    private fun played(from: ByteArray, step: Int = 1) = from.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + step).toByte() }

    /** Both devices hold v1 and have synced it. */
    private fun bothStartWith(data: ByteArray = v(1)) {
        a.put(path, data); assertEquals(GameState.SENT, a.state())
        b.put(path, data); assertEquals(GameState.IN_SYNC, b.state())
    }

    // ---- the handover ----

    @Test
    fun `progress made on one device arrives on the other without being asked for`() {
        bothStartWith()
        val v2 = played(v(1))
        a.put(path, v2)
        assertEquals(GameState.SENT, a.state())
        assertEquals(GameState.RECEIVED, b.state())
        assertContentEquals(v2, b.read(path))
        now += 120_000
        assertEquals(GameState.IN_SYNC, b.state())
        assertEquals(GameState.IN_SYNC, a.state())
    }

    @Test
    fun `the version replaced by a fetch is kept on the device`() {
        bothStartWith()
        a.put(path, played(v(1))); a.sync(); b.sync()
        val kept = b.ledger.record("rom:1")!!.versions.map { b.ledger.readVersion("rom:1", it.hash) }
        assertTrue(kept.any { it.contentEquals(v(1)) })
    }

    @Test
    fun `a save is not written while its emulator is open, and is written once it closes`() {
        bothStartWith()
        a.put(path, played(v(1))); a.sync()
        b.emulatorOpen = true
        assertEquals(GameState.WAITING_FOR_EMULATOR, b.state())
        assertContentEquals(v(1), b.read(path))
        b.emulatorOpen = false
        assertEquals(GameState.RECEIVED, b.state())
    }

    @Test
    fun `an emulator that writes its old save over a fetched one is held, not sent back as progress`() {
        bothStartWith()
        a.put(path, played(v(1))); a.sync(); b.sync()
        b.put(path, v(1)) // the emulator was still holding the old save in memory and wrote it on exit
        assertEquals(GameState.HELD, b.state())
        assertContentEquals(played(v(1)), server.current(1))
    }

    // ---- both changed ----

    @Test
    fun `both devices played offline, and neither save is lost`() {
        bothStartWith()
        val mine = played(v(1), 1)
        val theirs = played(v(1), 2)
        a.put(path, mine); a.sync()
        b.put(path, theirs)
        assertEquals(GameState.CONFLICT, b.state())
        assertContentEquals(theirs, b.read(path))
        assertContentEquals(mine, server.current(1))
        assertEquals(GameState.CONFLICT, b.state()) // asked once, not re-raised as something new
        assertEquals(1, b.log.count { "both changed" in it })
        assertTrue("Here: 4096 bytes. On the server: 4096 bytes" in b.sync().getValue("Game (USA)").detail)

        assertEquals(GameState.SENT, b.runner.keepMine("rom:1", b.saves).state)
        assertContentEquals(theirs, server.current(1))
        assertTrue(server.versions.getValue(1).any { it.second.contentEquals(mine) }) // still on the server as an earlier version
        assertEquals(GameState.RECEIVED, a.state())
    }

    @Test
    fun `in a conflict the server's save can be taken, and this device's is kept in history`() {
        bothStartWith()
        a.put(path, played(v(1), 1)); a.sync()
        val theirs = played(v(1), 2)
        b.put(path, theirs); b.sync()
        assertEquals(GameState.RECEIVED, b.runner.takeTheirs("rom:1", b.saves).state)
        assertContentEquals(played(v(1), 1), b.read(path))
        assertTrue(b.ledger.record("rom:1")!!.versions.any { b.ledger.readVersion("rom:1", it.hash).contentEquals(theirs) })
    }

    // ---- a device joining ----

    @Test
    fun `a new device whose emulator made an empty save receives the real one`() {
        a.put(path, v(1)); a.sync()
        b.put(path, ByteArray(4096) { 0xFF.toByte() })
        assertEquals(GameState.RECEIVED, b.state())
        assertContentEquals(v(1), b.read(path))
    }

    @Test
    fun `a new device with its own different save never overwrites the server or itself`() {
        a.put(path, v(1)); a.sync()
        b.put(path, v(7))
        assertEquals(GameState.CONFLICT, b.state())
        assertContentEquals(v(7), b.read(path))
        assertContentEquals(v(1), server.current(1))
    }

    @Test
    fun `a save arrives for a game never played here when its place is certain`() {
        a.put(path, v(1)); a.sync()
        b.put("mGBA/Other (USA).srm", v(5))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertContentEquals(v(1), b.read(path))
    }

    @Test
    fun `a save does not arrive when its place would be a guess`() {
        a.put(path, v(1)); a.sync()
        // The only folder here belongs to a core this app does not know, so it cannot tell where a GBA save goes.
        b.put("Some New Core/Other (USA).srm", v(5))
        val status = b.sync().getValue("Game (USA)")
        assertEquals(GameState.WAITING_FOR_EMULATOR, status.state)
        assertFalse(File(b.saves, path).exists())
    }

    // ---- restarts and wipes ----

    @Test
    fun `a new game started over a save is held and never reaches the other device`() {
        bothStartWith()
        a.put(path, v(99))
        assertEquals(GameState.HELD, a.state())
        assertEquals(GameState.IN_SYNC, b.state())
        assertContentEquals(v(1), server.current(1))

        assertEquals(GameState.IN_SYNC, a.runner.restoreEarlier("rom:1", a.saves).state)
        assertContentEquals(v(1), a.read(path))
        assertTrue(a.ledger.record("rom:1")!!.versions.any { a.ledger.readVersion("rom:1", it.hash).contentEquals(v(99)) })
    }

    @Test
    fun `a held new game can be sent on purpose, and then syncs like any other save`() {
        bothStartWith()
        a.put(path, v(99)); a.sync()
        assertEquals(GameState.SENT, a.runner.sendHeld("rom:1", a.saves).state)
        assertEquals(GameState.RECEIVED, b.state())
    }

    @Test
    fun `an empty save on the server is never put over a real one`() {
        bothStartWith()
        server.put(1, ByteArray(4096))
        assertEquals(GameState.CONFLICT, b.state())
        assertContentEquals(v(1), b.read(path))
    }

    // ---- deleted saves ----

    @Test
    fun `a deleted save is asked about once, and nothing is deleted or restored by itself`() {
        bothStartWith()
        a.put("mGBA/Other (USA).srm", v(5)); a.sync()
        File(a.saves, path).delete()
        assertEquals(GameState.GONE, a.state())
        assertEquals(GameState.GONE, a.state())
        assertEquals(1, a.log.count { "no longer on this device" in it })
        assertFalse(File(a.saves, path).exists())
        assertContentEquals(v(1), server.current(1))

        assertEquals(GameState.RECEIVED, a.runner.bringBack("rom:1", a.saves).state)
        assertContentEquals(v(1), a.read(path))
    }

    @Test
    fun `a save that is gone together with its game is not asked about, and comes back with it`() {
        bothStartWith()
        b.put("mGBA/Other (USA).srm", v(5)); b.sync()
        // Asked about first, as only the save was gone; then its game goes too.
        File(b.saves, path).delete(); assertEquals(GameState.GONE, b.state())
        b.gameHere = false
        repeat(2) { assertEquals(GameState.EMPTY, b.state()) }
        val newer = played(v(1)); a.put(path, newer); assertEquals(GameState.SENT, a.state())
        b.gameHere = true
        assertEquals(GameState.RECEIVED, b.state()); assertContentEquals(newer, b.read(path))
        // Only the card was out: both are back as they were, and a newer save elsewhere is no clash.
        now += 600_000
        val file = File(b.saves, path); val kept = file.readBytes(); file.delete(); b.gameHere = false; b.sync()
        val newest = played(newer); a.put(path, newest); a.sync()
        b.put(path, kept); b.gameHere = true
        assertEquals(GameState.RECEIVED, b.state()); assertContentEquals(newest, b.read(path))
        // Gone alone after that, it is asked about again.
        now += 600_000; b.sync(); file.delete(); assertEquals(GameState.GONE, b.state())
    }

    @Test
    fun `a save deleted here is brought back or deleted everywhere, and nothing else`() {
        bothStartWith()
        a.put("mGBA/Other (USA).srm", v(5)); a.sync()
        File(a.saves, path).delete(); a.sync()
        // Until the person says which, it is asked about on every pass, whatever other devices do.
        b.put(path, played(v(1))); b.sync()
        assertEquals(GameState.GONE, a.state())
        assertFalse(File(a.saves, path).exists())
        // Brought back: the save as the server now has it.
        a.runner.bringBack("rom:1", a.saves)
        assertContentEquals(played(v(1)), a.read(path))
        // Or deleted everywhere: gone from the server too, and no longer asked about.
        File(a.saves, path).delete(); a.sync()
        assertEquals(GameState.EMPTY, a.runner.deleteEverywhere("rom:1").state)
        assertEquals(null, server.current(1))
    }

    @Test
    fun `deleting everywhere removes the server's copy`() {
        bothStartWith()
        a.put("mGBA/Other (USA).srm", v(5)); a.sync()
        File(a.saves, path).delete(); a.sync()
        a.runner.deleteEverywhere("rom:1")
        assertEquals(null, server.current(1))
    }

    @Test
    fun `a missing saves folder is an error and marks nothing as deleted`() {
        bothStartWith()
        assertFailsWith<SavesFolderUnavailable> { a.runner.run(File(a.saves, "gone")) }
        assertEquals(null, a.ledger.record("rom:1")!!.goneSinceMillis)
    }

    // ---- server away, pause, bad transfers ----

    @Test
    fun `a save made away from the server is recorded and sent later`() {
        bothStartWith()
        server.reachable = false
        a.put(path, played(v(1)))
        assertEquals(GameState.WAITING_FOR_SERVER, a.state())
        assertTrue(a.ledger.record("rom:1")!!.versions.any { a.ledger.readVersion("rom:1", it.hash).contentEquals(played(v(1))) })
        server.reachable = true
        assertEquals(GameState.SENT, a.state())
    }

    @Test
    fun `a paused device records changes but sends and fetches nothing`() {
        bothStartWith()
        a.put(path, played(v(1), 1))
        assertEquals(GameState.PAUSED, a.state(paused = true))
        assertContentEquals(v(1), server.current(1))
        b.put(path, played(v(1), 2)); b.sync()
        assertEquals(GameState.PAUSED, a.state(paused = true))
        assertContentEquals(played(v(1), 1), a.read(path))
        // Resuming finds that both sides changed while paused.
        assertEquals(GameState.CONFLICT, a.state())
    }

    @Test
    fun `a damaged download changes nothing`() {
        bothStartWith()
        a.put(path, played(v(1))); a.sync()
        server.corruptDownloads = true
        assertEquals(GameState.FAILED, b.state())
        assertContentEquals(v(1), b.read(path))
        server.corruptDownloads = false
        assertEquals(GameState.RECEIVED, b.state())
    }

    @Test
    fun `only a handful of versions of a save are kept on the device`() {
        a.put(path, v(1)); a.sync()
        var data = v(1)
        repeat(12) { data = played(data); a.put(path, data); a.sync() }
        val record = a.ledger.record("rom:1")!!
        assertTrue(record.versions.size <= 5)
        assertTrue(record.versions.any { it.hash == record.uploadedHash })
    }
}
