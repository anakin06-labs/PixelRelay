package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalAndPlanTest {
    private var now = 10_000_000L
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
    private val path = "mGBA/Game (USA).srm"

    private fun v(seed: Int) = ByteArray(4096) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
    private fun played(from: ByteArray) = from.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + 1).toByte() }
    private fun put(data: ByteArray): File =
        File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - 120_000) }

    // ---- with no server ----

    // ---- connecting a server after using the app alone ----

    private class Server : SaveServer {
        var current: Pair<RemoteSave, ByteArray>? = null
        var uploads = 0
        var downloads = 0
        override fun currentSaves() = current?.let { mapOf(1L to it.first) }.orEmpty()
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            uploads++
            current = RemoteSave(uploads.toLong(), 1, RommClient.md5(data), "t$uploads", "x.srm", data.size.toLong(), null) to data
            return UploadResult.Stored(uploads.toLong())
        }
        override fun download(save: RemoteSave): ByteArray { downloads++; return current!!.second }
        override fun deleteAll(romId: Long) { current = null }
    }

    private val roms = listOf(RemoteRom(1, "gba", "Game (USA)"))

    // ---- the plan shown before the first sync ----

    @Test
    fun `a plan says what would be sent and fetched, and does neither`() {
        val server = Server()
        val runner = SyncRunner(ledger, roms, server)
        put(v(1))
        assertEquals(GameState.SENT, runner.plan(saves).single().state)
        assertEquals(0, server.uploads)
        assertEquals(null, ledger.record("rom:1")!!.uploadedHash)

        // The real pass then does it.
        assertEquals(GameState.SENT, runner.run(saves).single().state)
        assertEquals(1, server.uploads)

        // Another device moves ahead: the plan says a fetch would happen, and the file is untouched.
        server.upload(roms[0], "x", played(v(1)), null, false)
        assertEquals(GameState.RECEIVED, runner.plan(saves).single().state)
        assertEquals(0, server.downloads)
        assertContentEquals(v(1), File(saves, path).readBytes())
    }

    @Test
    fun `a plan shows a save that would arrive for a game not saved here, without creating it`() {
        val server = Server().apply { upload(roms[0], "x", v(1), null, false) }
        val other = RemoteRom(2, "gba", "Other (USA)")
        File(saves, "mGBA/Other (USA).srm").apply { parentFile.mkdirs(); writeBytes(v(5)); setLastModified(now - 120_000) }
        val plan = SyncRunner(ledger, roms + other, server).plan(saves).associateBy { it.title }
        assertEquals(GameState.RECEIVED, plan.getValue("Game (USA)").state)
        assertFalse(File(saves, path).exists())
        assertEquals(null, ledger.record("rom:1"))
    }

    @Test
    fun `a plan shows a conflict without recording it`() {
        val server = Server().apply { upload(roms[0], "x", v(7), null, false) }
        put(v(1))
        assertEquals(GameState.CONFLICT, SyncRunner(ledger, roms, server).plan(saves).single().state)
        assertEquals(null, ledger.record("rom:1")!!.conflict)
    }
}
