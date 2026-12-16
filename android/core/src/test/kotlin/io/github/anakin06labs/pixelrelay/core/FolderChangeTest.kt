package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The user points an emulator at a different saves folder. Nothing about the old folder is held against the new one. */
class FolderChangeTest {
    private val rom = RemoteRom(5, "gba", "Some Game")

    private class Server : SaveServer {
        val held = mutableMapOf<Long, RemoteSave>()
        val data = mutableMapOf<Long, ByteArray>()
        var sent = 0
        override fun currentSaves() = held.toMap()
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            sent++
            held[rom.id] = RemoteSave(sent.toLong(), rom.id, RommClient.md5(data), "t$sent", fileName, data.size.toLong(), "me")
            this.data[rom.id] = data
            return UploadResult.Stored(sent.toLong())
        }
        override fun download(save: RemoteSave): ByteArray = data.getValue(save.romId)
        override fun deleteAll(romId: Long) {}
        override fun folderOf(save: RemoteSave) = "mGBA"
    }

    private val server = Server()
    private val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
    private fun sync() = SyncRunner(ledger, listOf(rom), server)

    private fun folderWith(seed: Int?): File = Files.createTempDirectory("saves").toFile().also { root ->
        if (seed != null) File(root, "mGBA/Some Game.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }) }
    }

    @Test
    fun `a folder that lost its saves by itself is not taken for an empty one`() {
        val first = folderWith(3)
        assertEquals(GameState.SENT, sync().run(first).single().state)
        File(first, "mGBA/Some Game.srm").delete()
        assertFailsWith<SavesFolderUnavailable> { sync().run(first) }
    }

    @Test
    fun `changed to an empty folder, sync goes on and the save comes down into it`() {
        assertEquals(GameState.SENT, sync().run(folderWith(3)).single().state)
        // What the app does when the folder is changed: the server and the old places are forgotten for these saves.
        ledger.forgetServer(places = true) { it.startsWith("rom:") }
        val second = folderWith(null)
        assertEquals(GameState.RECEIVED, sync().run(second).single().state)
        assertTrue(File(second, "mGBA/Some Game.srm").isFile)
        assertEquals(1, server.sent)
    }

    @Test
    fun `an empty folder is not refused because another emulator has saves`() {
        assertEquals(GameState.SENT, SyncRunner(ledger, listOf(rom), server, keyPrefix = "eden:").run(folderWith(3)).single().state)
        val empty = folderWith(null)
        assertEquals(GameState.RECEIVED, sync().run(empty).single().state)
        assertTrue(File(empty, "mGBA/Some Game.srm").isFile)
    }

    @Test
    fun `changed to a folder with a different save, the person is asked and nothing is overwritten`() {
        assertEquals(GameState.SENT, sync().run(folderWith(3)).single().state)
        ledger.forgetServer(places = true) { it.startsWith("rom:") }
        val second = folderWith(7)
        val before = File(second, "mGBA/Some Game.srm").readBytes()
        assertEquals(GameState.CONFLICT, sync().run(second).single().state)
        assertTrue(before.contentEquals(File(second, "mGBA/Some Game.srm").readBytes()))
        assertEquals(1, server.sent)
    }
}
