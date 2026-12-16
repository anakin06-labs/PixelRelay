package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * RetroArch's mGBA core writes a game's save padded to 128 KB while the game runs, and only its own 8 KB when the
 * game is closed. Seen on a real device on 2026-12-16: the first 8 KB were the same, the rest was empty.
 */
class PaddingTest {
    private var now = 10_000_000L
    private val rom = RemoteRom(1, "gba", "Game (USA)")
    private val path = "mGBA/Game (USA).srm"

    private inner class Server : SaveServer {
        val versions = mutableListOf<Pair<RemoteSave, ByteArray>>()
        override fun currentSaves() = versions.lastOrNull()?.let { mapOf(1L to it.first) }.orEmpty()
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            val id = versions.size + 1L
            versions += RemoteSave(id, rom.id, RommClient.md5(data), "t%06d".format(id), fileName, data.size.toLong(), null) to data
            return UploadResult.Stored(id)
        }
        override fun download(save: RemoteSave) = versions.first { it.first.id == save.id }.second
        override fun deleteAll(romId: Long) { versions.clear() }
        override fun folderOf(save: RemoteSave) = "mGBA"
    }

    private val server = Server()
    private inner class Device {
        val saves: File = Files.createTempDirectory("saves").toFile()
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        fun runner() = SyncRunner(ledger, listOf(rom), server)
        fun put(data: ByteArray) = File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - 120_000) }
        fun read(): ByteArray = File(saves, path).readBytes()
        fun state(): GameState {
            now += 300_000
            saves.walkTopDown().filter { it.isFile && it.lastModified() > now }.forEach { it.setLastModified(now - 120_000) }
            return runner().run(saves).single().state
        }
    }

    private val a = Device()
    private val b = Device()
    /** 8 KB as Minish Cap keeps it: a little data, much of it filler. */
    private fun save(seed: Int) = ByteArray(8192) { if (it % 3 == 0) ((seed * 31 + it * 7) % 251 + 1).toByte() else 0 }
    private fun further(from: ByteArray, step: Int = 1) = from.copyOf().also { for (i in 0 until 300 step 3) it[i] = (it[i] + step).toByte() }
    private fun padded(data: ByteArray) = ByteArray(131_072) { if (it < data.size) data[it] else 0xFF.toByte() }

    @Test
    fun `the same save with or without empty space at its end is no change at all`() {
        a.put(padded(save(1))); assertEquals(GameState.SENT, a.state())
        a.put(save(1)); assertEquals(GameState.IN_SYNC, a.state())
        a.put(padded(save(1))); assertEquals(GameState.IN_SYNC, a.state())
        assertEquals(1, server.versions.size, "no version of its history is spent on it")
        assertEquals(1, a.ledger.record("rom:1")!!.versions.size, "nor on this device")
        // And it is still the save that was agreed on: a newer one from another device simply arrives.
        b.put(save(1)); b.state()
        b.put(further(save(1))); assertEquals(GameState.SENT, b.state())
        a.put(save(1))
        assertEquals(GameState.RECEIVED, a.state())
        assertContentEquals(further(save(1)), a.read())
    }

    @Test
    fun `a save written without the empty space it had before is ordinary progress`() {
        a.put(padded(save(1))); a.state()
        a.put(further(save(1)))
        assertEquals(GameState.SENT, a.state())
        assertTrue(Suspicion.reasons(padded(save(1)), save(1).copyOf(1024)).isNotEmpty(), "a save cut short is still caught")
    }

    /** Seen between mGBA and gpSP: 97.5% of the short file was empty and 99.8% of the padded one, which read as a wipe. */
    @Test
    fun `a save written with empty space it did not have before is not a wiped one`() {
        fun sparse(seed: Int) = ByteArray(8192) { if (it % 41 == 0) ((seed * 31 + it * 7) % 251 + 1).toByte() else 0xFF.toByte() }
        a.put(sparse(1)); a.state()
        a.put(padded(sparse(1).also { for (i in 0 until 400 step 41) it[i] = 9 }))
        assertEquals(GameState.SENT, a.state())
        assertTrue(Suspicion.reasons(sparse(1), ByteArray(131_072) { -1 }).isNotEmpty(), "a save that really was wiped is still caught")
        assertTrue(Suspicion.reasons(sparse(1), ByteArray(131_072) { if (it == 0 || it == 8000) 5 else -1 }).isNotEmpty(), "and one with almost nothing left in it")
    }

    @Test
    fun `two devices whose saves differ only by empty space do not clash`() {
        a.put(padded(save(1))); a.state()
        b.put(save(1))
        assertTrue(b.state() in setOf(GameState.IN_SYNC, GameState.RECEIVED))
        assertEquals(GameState.IN_SYNC, b.state())
        assertEquals(1, server.versions.size)
    }

    @Test
    fun `an old save written back without its empty space is still caught`() {
        val v1 = save(1); val v2 = further(v1)
        a.put(padded(v1)); a.state(); b.put(padded(v1)); b.state()
        a.put(padded(v2)); assertEquals(GameState.SENT, a.state())
        assertEquals(GameState.RECEIVED, b.state())
        // The game was still open on the other device, and is closed now: it writes the save it had in memory.
        b.put(v1)
        assertTrue(b.state() in setOf(GameState.HELD, GameState.CONFLICT))
        assertContentEquals(padded(v2), server.versions.last().second)
    }

    @Test
    fun `an old save is caught without its empty space however long ago it was`() {
        val first = save(1)
        a.put(padded(first)); a.state()
        // Far more play than versions are kept of: the first is no longer here to set beside anything.
        var now = first
        repeat(12) { now = further(now); a.put(now); assertEquals(GameState.SENT, a.state()) }
        assertTrue(a.ledger.record("rom:1")!!.versions.size < 12)
        a.put(first)
        assertEquals(GameState.HELD, a.state())
        assertContentEquals(now, server.versions.last().second)
    }

    /**
     * Cores do not all keep a save in the same place in the file. VBA Next looks for Minish Cap's 128 KB into it, finds
     * nothing where mGBA put it at the start, and adds a new, empty save there. Seen on a real device on 2026-12-16.
     */
    @Test
    fun `a save another core could not read, and wrote its own behind, is held`() {
        val mine = padded(save(1))
        a.put(mine); a.state()
        a.put(mine + save(2))
        assertEquals(GameState.HELD, a.state())
        assertContentEquals(mine, server.versions.last().second)
        // A core that adds the time of its clock to the end of a save it did read is ordinary play.
        assertEquals(emptyList(), Suspicion.reasons(mine, mine + ByteArray(16) { (it + 1).toByte() }))
        // So is a save of no fixed size that grows.
        assertEquals(emptyList(), Suspicion.reasons(save(1).copyOf(5000), save(1).copyOf(5000) + save(2).copyOf(900)))
    }

    @Test
    fun `a plan shows a save that was changed a moment ago too`() {
        a.put(save(1)); a.state()
        b.put(save(60)).setLastModified(now - 5_000)
        assertEquals(listOf(GameState.CONFLICT), b.runner().plan(b.saves).map { it.state })
    }
}
