package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Behaviour added after an independent audit: each test is a way a save could have been lost or stuck. */
class AuditFixesTest {
    private var now = 10_000_000L
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val ledgerDir: File = Files.createTempDirectory("ledger").toFile()
    private val ledger = BackupLedger(ledgerDir, clock = { now })

    private fun v(seed: Int) = ByteArray(4096) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
    private fun played(from: ByteArray, by: Int = 1) = from.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + by).toByte() }
    private fun put(path: String, data: ByteArray): File =
        File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - 120_000) }

    private class Server : SaveServer {
        val current = mutableMapOf<Long, Pair<RemoteSave, ByteArray>>()
        var uploads = 0
        var downloads = 0
        private var ids = 100L
        fun other(romId: Long, data: ByteArray) {
            current[romId] = RemoteSave(++ids, romId, RommClient.md5(data), "t$ids", "x.srm", data.size.toLong(), "other") to data
        }
        override fun currentSaves() = current.mapValues { it.value.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            uploads++
            current[rom.id] = RemoteSave(++ids, rom.id, RommClient.md5(data), "t$ids", fileName, data.size.toLong(), null) to data
            return UploadResult.Stored(ids)
        }
        override fun download(save: RemoteSave): ByteArray { downloads++; return current[save.romId]!!.second }
        override fun deleteAll(romId: Long) { current.remove(romId) }
    }

    @Test
    fun `a save arriving for a game whose name two games share is never written over a file here`() {
        val roms = listOf(RemoteRom(1, "snes", "Aladdin (USA)"), RemoteRom(2, "genesis", "Aladdin (USA)"))
        val file = put("Aladdin (USA).srm", v(1))
        val server = Server().apply { other(1, v(50)) }
        SyncRunner(ledger, roms, server).run(saves)
        SyncRunner(ledger, roms, server).run(saves)
        assertContentEquals(v(1), file.readBytes())
        assertEquals(0, server.downloads)
    }

    @Test
    fun `a save that could not arrive while the emulator was open arrives on a later pass`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "gba", "Other (USA)"))
        put("Other (USA).srm", v(3))
        val server = Server().apply { other(1, v(50)) }
        var open = true
        fun pass() = SyncRunner(ledger, roms, server, mayWrite = { !open }).run(saves).single { it.key == "rom:1" }
        assertEquals(GameState.WAITING_FOR_EMULATOR, pass().state)
        assertEquals(GameState.WAITING_FOR_EMULATOR, pass().state)
        open = false
        assertEquals(GameState.RECEIVED, pass().state)
        assertContentEquals(v(50), File(saves, "Game (USA).srm").readBytes())
    }

    @Test
    fun `a game that saves its old progress over a save fetched under it is a conflict, not progress`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"))
        val base = v(1)
        val file = put("Game (USA).srm", base)
        val server = Server()
        fun pass() = SyncRunner(ledger, roms, server).run(saves).single()
        assertEquals(GameState.SENT, pass().state)
        // Another device plays a long way on; it arrives here while the game is still open.
        val far = v(1).also { for (i in 0 until 1500) it[i] = (it[i] + 5).toByte() }
        server.other(1, far)
        assertEquals(GameState.RECEIVED, pass().state)
        // The open game now writes what it had in memory: the old save plus a little.
        file.writeBytes(played(base)); file.setLastModified(now - 120_000)
        val uploadsBefore = server.uploads
        assertEquals(GameState.CONFLICT, pass().state)
        assertEquals(uploadsBefore, server.uploads)
        assertContentEquals(far, server.current[1]!!.second)
    }

    @Test
    fun `playing on after a fetch is still plain progress`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"))
        val file = put("Game (USA).srm", v(1))
        val server = Server()
        fun pass() = SyncRunner(ledger, roms, server).run(saves).single()
        pass()
        val far = v(1).also { for (i in 0 until 1500) it[i] = (it[i] + 5).toByte() }
        server.other(1, far)
        assertEquals(GameState.RECEIVED, pass().state)
        file.writeBytes(played(far)); file.setLastModified(now - 120_000)
        assertEquals(GameState.SENT, pass().state)
    }

    @Test
    fun `a version set aside does not hide a newer save from another device`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"))
        val file = put("Game (USA).srm", v(1))
        val server = Server()
        val runner = { SyncRunner(ledger, roms, server) }
        runner().run(saves)
        file.writeBytes(v(99)); file.setLastModified(now - 120_000)
        assertEquals(GameState.HELD, runner().run(saves).single().state)
        assertTrue(runner().keepEarlier("rom:1"))
        assertEquals(GameState.IN_SYNC, runner().run(saves).single().state)
        server.other(1, played(v(1)))
        // Both sides now differ from what was agreed: the user settles it, and nothing is overwritten.
        assertEquals(GameState.CONFLICT, runner().run(saves).single().state)
        assertContentEquals(v(99), file.readBytes())
    }

    @Test
    fun `the version a fetch replaced is still there after many more versions`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"))
        val file = put("Game (USA).srm", v(1))
        val server = Server()
        fun pass() = SyncRunner(ledger, roms, server).run(saves).single()
        pass()
        val mine = BackupLedger.sha256(v(1))
        var theirs = v(1)
        repeat(8) {
            theirs = played(theirs, it + 1)
            server.other(1, theirs)
            assertEquals(GameState.RECEIVED, pass().state)
            file.setLastModified(now - 120_000)
        }
        // The last one replaced is always kept, whatever else was dropped.
        val record = ledger.record("rom:1")!!
        assertNotNull(record.replacedHash)
        assertTrue(record.versions.any { it.hash == record.replacedHash })
        assertTrue(record.versions.size <= 6)
        assertFalse(mine == record.replacedHash)
    }

    @Test
    fun `memory card games are left alone by the file sync`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(7, "ps2", "Burnout"))
        put("Game (USA).srm", v(1))
        ledger.edit("rom:7") { it.onCard = true; it.sourcePath = "card"; it.uploadedHash = "abc"; it.title = "Burnout" }
        val statuses = SyncRunner(ledger, roms, Server()).run(saves)
        assertTrue(statuses.none { it.key == "rom:7" })
        assertEquals(null, ledger.record("rom:7")!!.goneSinceMillis)
        assertFalse(ledger.hasRecords().not()) // the file save counts
    }

    @Test
    fun `a save skipped in the first-sync plan does not arrive`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "gba", "Other (USA)"))
        put("Other (USA).srm", v(3))
        val server = Server().apply { other(1, v(50)) }
        SyncRunner(ledger, roms, server).leaveOff("rom:1")
        val status = SyncRunner(ledger, roms, server).run(saves).single { it.key == "rom:1" }
        assertEquals(GameState.LEFT_OFF, status.state)
        assertFalse(File(saves, "Game (USA).srm").exists())
    }

    @Test
    fun `after a new server or folder, a save missing here arrives from the server`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "gba", "Other (USA)"))
        val file = put("Game (USA).srm", v(1)); put("Other (USA).srm", v(3))
        val server = Server()
        SyncRunner(ledger, roms, server).run(saves)
        ledger.forgetServer()
        file.delete()
        val status = SyncRunner(ledger, roms, server).run(saves).single { it.key == "rom:1" }
        assertEquals(GameState.RECEIVED, status.state)
        assertContentEquals(v(1), file.readBytes())
    }

    @Test
    fun `a damaged record is set aside and the app starts again instead of failing for good`() {
        put("Game (USA).srm", v(1))
        LocalRunner(ledger).run(saves)
        File(ledgerDir, "ledger.json").writeText("{ this is not")
        val again = BackupLedger(ledgerDir, clock = { now })
        assertTrue(again.recovered)
        assertEquals(GameState.LOCAL, LocalRunner(again).run(saves).single().state)
        assertTrue(ledgerDir.listFiles()!!.any { it.name.startsWith("ledger.damaged") })
    }

    @Test
    fun `with no server a deleted save is noticed and can be put back`() {
        val local = LocalRunner(ledger)
        put("Game (USA).srm", v(1)); put("Other (USA).srm", v(2))
        local.run(saves)
        File(saves, "Game (USA).srm").delete()
        val gone = local.run(saves).single { it.key == "Game (USA).srm" }
        assertEquals(GameState.GONE, gone.state)
        assertTrue(gone.needsUser)
        local.restoreEarlier("Game (USA).srm", saves)
        assertContentEquals(v(1), File(saves, "Game (USA).srm").readBytes())
        File(saves, "Game (USA).srm").setLastModified(now - 120_000)
        assertEquals(GameState.LOCAL, local.run(saves).single { it.key == "Game (USA).srm" }.state)
    }

    @Test
    fun `with no server a deleted save the user does not want back stops being listed`() {
        val local = LocalRunner(ledger)
        put("Game (USA).srm", v(1)); put("Other (USA).srm", v(2))
        local.run(saves)
        File(saves, "Game (USA).srm").delete()
        local.run(saves)
        local.forget("Game (USA).srm")
        assertEquals(1, local.run(saves).size)
    }
}
