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
        override fun folderOf(save: RemoteSave) = "mGBA"
    }

    private val server = Server()
    private val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
    private fun sync() = SyncRunner(ledger, listOf(rom), server)

    private fun folderWith(seed: Int?): File = Files.createTempDirectory("saves").toFile().also { root ->
        if (seed != null) File(root, "mGBA/Some Game.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(400) { (it * seed % 250 + 1).toByte() }) }
    }

    @Test
    fun `a folder that lost its saves by itself is filled again`() {
        val first = folderWith(3)
        assertEquals(GameState.SENT, sync().run(first).single().state)
        File(first, "mGBA/Some Game.srm").delete()
        assertEquals(GameState.RECEIVED, sync().run(first).single().state); assertTrue(File(first, "mGBA/Some Game.srm").isFile)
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

    // ---- PR-SAFE-1: a save never goes backwards when its emulator is pointed back to a folder (F139) ----

    private fun bytes(n: Int) = ByteArray(400) { (it * n % 250 + 1).toByte() }
    private fun changeFolder() = ledger.forgetServer(places = true) { it.startsWith("rom:") }

    @Test
    fun `an older save found where the emulator went back to never goes over the newer one`() {
        val first = folderWith(3)
        assertEquals(GameState.SENT, sync().run(first).single().state)
        // Pointed at another folder: the save comes there, and the game is played on.
        changeFolder(); val second = folderWith(null)
        assertEquals(GameState.RECEIVED, sync().run(second).single().state)
        File(second, "mGBA/Some Game.srm").writeBytes(bytes(7))
        assertEquals(GameState.SENT, sync().run(second).single().state)
        // And back: the older save is still lying in the first folder.
        changeFolder()
        val said = sync().run(first).single().state
        assertTrue(server.data.getValue(rom.id).contentEquals(bytes(7)), "the older save went over the newer one on the server ($said)")
        assertEquals(GameState.RECEIVED, said)
        assertTrue(File(first, "mGBA/Some Game.srm").readBytes().contentEquals(bytes(7)))
    }

    @Test
    fun `whichever folders an emulator is moved between, with older saves lying in them, the server never goes back unasked`() {
        for (seed in 1..40) {
            val lot = java.util.Random(seed.toLong())
            val server = Server(); val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
            val folders = List(4) { folderWith(null) }
            var next = 1; var newest = 0
            fun write(folder: File, n: Int) = File(folder, "mGBA/Some Game.srm").apply { parentFile.mkdirs(); writeBytes(bytes(n)) }
            fun held() = server.data[rom.id]?.let { data -> (1 until next).firstOrNull { bytes(it).contentEquals(data) } }
            var at = folders[0]
            write(at, next++); SyncRunner(ledger, listOf(rom), server).run(at)
            repeat(14) { step ->
                if (lot.nextInt(3) == 0) {
                    at = folders[lot.nextInt(folders.size)]
                    ledger.forgetServer(places = true) { it.startsWith("rom:") }
                } else if (File(at, "mGBA/Some Game.srm").isFile) write(at, next++)
                val said = runCatching { SyncRunner(ledger, listOf(rom), server).run(at).singleOrNull()?.state }.getOrNull()
                val now = held() ?: return@repeat
                assertTrue(now >= newest, "seed $seed step $step: the server went back from save $newest to $now ($said)")
                newest = now
            }
        }
    }

    // ---- PR-SCREEN-2: a save has the date it was made (F120) ----

    @Test
    fun `a save found on the device is as old as its file, not as new as the app's first look at it`() {
        val made = System.currentTimeMillis() - 10L * 24 * 60 * 60 * 1000
        val folder = folderWith(3); File(folder, "mGBA/Some Game.srm").setLastModified(made)
        assertEquals(GameState.SENT, sync().run(folder).single().state)
        val seen = ledger.record(ledger.records().keys.single())!!.versions.single().seenAtMillis
        assertTrue(kotlin.math.abs(seen - made) < 2_000, "the save is dated ${(System.currentTimeMillis() - seen) / 1000} s ago, and was made ten days ago")
    }
}
