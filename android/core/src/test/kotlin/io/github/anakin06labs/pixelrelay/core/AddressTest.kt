package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A save comes down where it went up: in the folder it sat in on the device that sent it, below the
 * saves folder of the device it arrives on, unless that device has its own answer.
 */
class AddressTest {
    private var now = 10_000_000L
    private val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "gba", "Other (USA)"), RemoteRom(3, "genesis", "Oasis (USA)"))

    /** A stand-in server that remembers the folder each save was sent from, as the real one does. */
    private inner class Server : SaveServer {
        val versions = mutableMapOf<Long, MutableList<Pair<RemoteSave, ByteArray>>>()
        val folders = mutableMapOf<Long, String?>()
        var asked = 0
        private var nextId = 1L

        override fun currentSaves(): Map<Long, RemoteSave> = versions.mapValues { it.value.last().first }

        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            val save = RemoteSave(nextId++, rom.id, RommClient.md5(data), "t%06d".format(nextId), fileName, data.size.toLong(), null)
            versions.getOrPut(rom.id) { mutableListOf() } += save to data
            folders[save.id] = core
            return UploadResult.Stored(save.id)
        }

        override fun download(save: RemoteSave): ByteArray = versions.getValue(save.romId).first { it.first.id == save.id }.second
        override fun folderOf(save: RemoteSave): String? { asked++; return folders[save.id] }
    }

    private inner class Device(val server: Server, layout: SaveLayout? = null, names: Map<Long, String> = emptyMap()) {
        val saves: File = Files.createTempDirectory("saves").toFile()
        val runner = SyncRunner(
            BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now }), roms, server,
            emptyLayout = layout, nameHere = { names[it.id] },
        )

        fun put(path: String, data: ByteArray): File =
            File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - 120_000) }

        fun sync(): Map<String, GameStatus> {
            saves.walkTopDown().filter { it.isFile && it.lastModified() > now }.forEach { it.setLastModified(now - 120_000) }
            return runner.run(saves).associateBy { it.title }
        }
    }

    private val server = Server()
    private fun v(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }

    /** Device A sends one game's save from [path]; returns nothing, the server now holds it. */
    private fun sent(path: String, seed: Int = 1) {
        val a = Device(server)
        a.put(path, v(seed)); a.sync()
    }

    @Test
    fun `a save arrives in the folder it was sent from when this device has no folder for its system`() {
        sent("Genesis Plus GX/Oasis (USA).srm")
        val b = Device(server)
        b.put("mGBA/Other (USA).srm", v(5))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Oasis (USA)").state)
        assertContentEquals(v(1), File(b.saves, "Genesis Plus GX/Oasis (USA).srm").readBytes())
    }

    @Test
    fun `a folder this app has no list entry for is still the place, because the save says so`() {
        sent("Brand New Core/Game (USA).srm")
        val b = Device(server)
        b.put("Snes9x/whatever.srm", v(9))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertTrue(File(b.saves, "Brand New Core/Game (USA).srm").isFile)
    }

    @Test
    fun `an empty saves folder takes the save where it was sent from`() {
        sent("mGBA/Game (USA).srm")
        val b = Device(server)
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertContentEquals(v(1), File(b.saves, "mGBA/Game (USA).srm").readBytes())
    }

    @Test
    fun `a device that keeps its saves flat takes the save at the top, whatever folder it was sent from`() {
        sent("mGBA/Game (USA).srm")
        val b = Device(server)
        b.put("Other (USA).srm", v(5))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertTrue(File(b.saves, "Game (USA).srm").isFile)
        assertFalse(File(b.saves, "mGBA").exists())
    }

    @Test
    fun `this device's own single folder for the system is used, and the server is not asked`() {
        sent("mGBA/Game (USA).srm")
        val b = Device(server)
        b.put("gpSP/Other (USA).srm", v(5))
        val before = server.asked
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertTrue(File(b.saves, "gpSP/Game (USA).srm").isFile)
        assertFalse(File(b.saves, "mGBA").exists())
        assertEquals(before, server.asked)
    }

    @Test
    fun `with two folders here for the system, the one the save was sent from is used`() {
        sent("mGBA/Game (USA).srm")
        val b = Device(server)
        b.put("gpSP/Other (USA).srm", v(5))
        File(b.saves, "mGBA").mkdirs()
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertTrue(File(b.saves, "mGBA/Game (USA).srm").isFile)
    }

    @Test
    fun `a folder here under other capitals is that folder, not a second one`() {
        sent("mGBA/Game (USA).srm")
        val b = Device(server)
        File(b.saves, "MGBA").mkdirs()
        File(b.saves, "gpSP").mkdirs()
        b.put("Snes9x/whatever.srm", v(9))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertEquals(1, b.saves.listFiles()!!.count { it.name.equals("mgba", ignoreCase = true) })
    }

    @Test
    fun `a save sent from the top of a saves folder comes down at the top when nothing here says where`() {
        sent("Game (USA).srm")
        val b = Device(server)
        b.put("Snes9x/whatever.srm", v(9))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertTrue(File(b.saves, "Game (USA).srm").isFile)
    }

    @Test
    fun `a folder name that could point outside the saves folder is never used`() {
        val a = Device(server)
        a.put("mGBA/Game (USA).srm", v(1)); a.sync()
        for (bad in listOf("..", "../x", "x/../..", "a/b/c/d", "a\\b", " mGBA")) {
            server.folders[server.currentSaves().getValue(1).id] = bad
            val b = Device(server)
            b.put("Snes9x/whatever.srm", v(9))
            assertEquals(GameState.WAITING_FOR_EMULATOR, b.sync().getValue("Game (USA)").state, "folder '$bad'")
            assertEquals(listOf("Snes9x"), b.saves.listFiles()!!.map { it.name })
        }
    }

    @Test
    fun `the save is named as this device's game file is, when that is the same name in other capitals`() {
        sent("mGBA/Game (USA).srm")
        val b = Device(server, names = mapOf(1L to "game (usa)"))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertTrue(File(b.saves, "mGBA").list()!!.contains("game (usa).srm"))
        // It is known as this game's on the next pass, and nothing more moves.
        assertEquals(GameState.IN_SYNC, b.sync().getValue("Game (USA)").state)
    }

    @Test
    fun `a save is named as this device's game file is, whatever the game is called on the server`() {
        sent("mGBA/Game (USA).srm")
        val b = Device(server, names = mapOf(1L to "Game - The Sequel"))
        assertEquals(GameState.RECEIVED, b.sync().getValue("Game (USA)").state)
        assertContentEquals(v(1), File(b.saves, "mGBA/Game - The Sequel.srm").readBytes())
        assertFalse(File(b.saves, "mGBA/Game (USA).srm").exists())
        assertEquals(GameState.IN_SYNC, b.sync().getValue("Game (USA)").state)
    }

    @Test
    fun `a file already where the save would go is never written over`() {
        sent("Genesis Plus GX/Oasis (USA).srm")
        val b = Device(server)
        b.put("mGBA/Other (USA).srm", v(5))
        val mine = b.put("Genesis Plus GX/Oasis (USA).srm", v(7))
        val status = b.sync().getValue("Oasis (USA)")
        assertEquals(GameState.CONFLICT, status.state)
        assertContentEquals(v(7), mine.readBytes())
    }
}
