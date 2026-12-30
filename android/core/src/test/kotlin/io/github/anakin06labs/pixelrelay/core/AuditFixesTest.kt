package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Behavior added after an independent audit: each test is a way a save could have been lost or stuck. */
class AuditFixesTest {
    @Test
    fun `what a screen reads of a save does not change while it is being read`() {
        val ledger = BackupLedger(java.nio.file.Files.createTempDirectory("ledger").toFile())
        ledger.addVersion("rom:1", byteArrayOf(0, 1))
        val failed = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val writing = java.util.concurrent.atomic.AtomicBoolean(true)
        val screen = kotlin.concurrent.thread {
            runCatching { while (writing.get()) ledger.look("rom:1")!!.let { seen -> seen.versions.forEach { Thread.sleep(0, 200_000) }; seen.uploadedHashes.forEach { Thread.yield() } } }.onFailure(failed::set)
        }
        for (one in 1..400) { val hash = ledger.addVersion("rom:1", byteArrayOf(one.toByte(), (one / 256).toByte(), 7)); ledger.markUploaded("rom:1", hash) }
        writing.set(false); screen.join()
        failed.get()?.let { throw AssertionError("a screen would have crashed", it) }
    }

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
    fun `old progress over a save fetched under a game that may still be open is a conflict, where the device does not say whether it is`() {
        for ((then, later, lost) in listOf(Triple("1", RUN_NOT_TOLD, true), Triple(RUN_NOT_TOLD, "1", true), Triple(RUN_NOT_TOLD, RUN_NOT_TOLD, true), Triple(RUN_NOT_TOLD, null, false), Triple(null, RUN_NOT_TOLD, false), Triple("1", "2", false))) {
            val roms = listOf(RemoteRom(1, "gba", "Game (USA)")); val base = v(1); val file = put("Game (USA).srm", base); val server = Server(); var run: String? = then
            val kept = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
            fun pass() = SyncRunner(kept, roms, server, running = { run }).run(saves).single()
            assertEquals(GameState.SENT, pass().state); val far = v(1).also { for (i in 0 until 1500) it[i] = (it[i] + 5).toByte() }; server.other(1, far); assertEquals(GameState.RECEIVED, pass().state)
            run = later; file.writeBytes(played(base)); file.setLastModified(now - 120_000)
            assertEquals(if (lost) GameState.CONFLICT else GameState.SENT, pass().state, "$then, then $later")
        }
    }

    @Test
    fun `a game that saves its old progress over a save fetched under it is a conflict, not progress`() {
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)"))
        val base = v(1)
        val file = put("Game (USA).srm", base)
        val server = Server()
        val run: String? = "1"; val started = false
        fun pass() = SyncRunner(ledger, roms, server, running = { run }, startedSince = { _, _ -> started }).run(saves).single()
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
    fun `a game left open behind a restore that saves its old progress over it is a conflict, not progress`() {
        for (started in listOf(false, true)) {
            val roms = listOf(RemoteRom(1, "gba", "Game (USA)")); val earlier = v(1); val server = Server(); val file = put("Game (USA).srm", earlier); val ledger = BackupLedger(java.nio.file.Files.createTempDirectory("ledger").toFile(), clock = { now })
            fun runner() = SyncRunner(ledger, roms, server, running = { "1" }, startedSince = { _, _ -> started })
            assertEquals(GameState.SENT, runner().run(saves).single().state)
            // Played a long way on in the same run, then the player goes back to the earlier save while the game is still open behind.
            val far = v(1).also { for (i in 0 until 1500) it[i] = (it[i] + 5).toByte() }; file.writeBytes(far); file.setLastModified(now - 120_000)
            assertEquals(GameState.SENT, runner().run(saves).single().state)
            runner().restoreVersion("rom:1", BackupLedger.sha256(earlier), saves); assertContentEquals(earlier, file.readBytes())
            // The open game writes what it had in memory: where it was, plus a little. Started anew since, it goes on from the restored one.
            file.writeBytes(played(if (started) earlier else far)); file.setLastModified(now - 120_000); val before = server.uploads
            assertEquals(if (started) GameState.SENT else GameState.CONFLICT, runner().run(saves).single().state); assertEquals(before + (if (started) 1 else 0), server.uploads)
            if (!started) assertContentEquals(earlier, server.current[1]!!.second)
        }
    }

    @Test
    fun `after a fetch, a save is only a clash when its emulator ran all the while and the game was not started since`() {
        // The run as the save is put in place, the run that writes, whether the game was started in between, and whether it is a clash.
        val cases = listOf(listOf(null, "2", false, false), listOf("1", "2", false, false), listOf("1", "1", true, false), listOf("1", null, false, false), listOf("1", "1", false, true))
        for ((at, case) in cases.withIndex()) {
            val roms = listOf(RemoteRom(100L + at, "gba", "Case $at (USA)"))
            val file = put("Case $at (USA).srm", v(1)); val server = Server()
            var run = case[0] as String?; var started = false
            fun pass() = SyncRunner(ledger, roms, server, running = { run }, startedSince = { _, _ -> started }).run(saves).single { it.title == "Case $at (USA)" }
            pass()
            server.other(100L + at, v(1).also { for (i in 0 until 1500) it[i] = (it[i] + 5).toByte() })
            assertEquals(GameState.RECEIVED, pass().state)
            run = case[1] as String?; started = case[2] as Boolean
            file.writeBytes(played(v(1))); file.setLastModified(now - 120_000)
            assertEquals(if (case[3] as Boolean) GameState.CONFLICT else GameState.SENT, pass().state, "case $at")
        }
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
        // Older versions of the app let the user do this; what they recorded still stands.
        ledger.edit("rom:1") { it.declined += it.held!!.hash; it.held = null }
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
        assertEquals("abc", ledger.record("rom:7")!!.uploadedHash)
        assertFalse(ledger.hasRecords().not()) // the file save counts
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
        ledger.capture("Game (USA).srm", File(saves, "Game (USA).srm"))
        File(ledgerDir, "ledger.json").writeText("{ this is not")
        val again = BackupLedger(ledgerDir, clock = { now })
        assertTrue(again.recovered)
        // It works again from nothing: the save is taken stock of as if met for the first time.
        assertTrue(again.capture("Game (USA).srm", File(saves, "Game (USA).srm"))!!.isNew)
        assertTrue(ledgerDir.listFiles()!!.any { it.name.startsWith("ledger.damaged") })
    }

}
