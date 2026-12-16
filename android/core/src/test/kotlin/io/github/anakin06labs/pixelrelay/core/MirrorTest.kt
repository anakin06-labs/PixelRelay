package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A folder that cannot be opened as files, synced through a working copy. */
class MirrorTest {
    /** A folder that counts how often each file is read and written, as one reached the slow way would. */
    private class Far(val root: File) : SaveTree {
        private val inner = FileTree(root)
        val reads = mutableListOf<String>()
        val writes = mutableListOf<String>()
        override val path get() = root.path
        override fun files() = inner.files()
        override fun read(path: String) = inner.read(path).also { reads += path }
        override fun write(path: String, data: ByteArray) { inner.write(path, data); writes += path }
        override fun delete(path: String) = inner.delete(path)
    }

    private val far = Far(Files.createTempDirectory("far").toFile())
    private val mirror = MirrorFolder(far, Files.createTempDirectory("copy").toFile()) { it.endsWith(".srm") }
    private fun there(path: String, seed: Int, at: Long = 1_000_000_000_000L + seed * 60_000L) =
        File(far.root, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { (it * seed % 250 + 1).toByte() }); setLastModified(at) }

    @Test
    fun `the copy holds the folder's saves, with their own times, and nothing else`() {
        val save = there("mGBA/Game.srm", 3)
        there("mGBA/notes.txt", 4)
        mirror.pull()
        val copy = File(mirror.dir, "mGBA/Game.srm")
        assertContentEquals(save.readBytes(), copy.readBytes())
        assertEquals(save.lastModified(), copy.lastModified())
        assertFalse(File(mirror.dir, "mGBA/notes.txt").exists())
    }

    @Test
    fun `a file that has not changed is not read again, and one that has is`() {
        there("mGBA/Game.srm", 3)
        mirror.pull(); mirror.pull()
        assertEquals(listOf("mGBA/Game.srm"), far.reads)
        there("mGBA/Game.srm", 5)
        mirror.pull()
        assertEquals(2, far.reads.size)
    }

    @Test
    fun `only what changed in the copy is put back, and a look that changed nothing writes nothing`() {
        there("mGBA/Game.srm", 3); there("mGBA/Other.srm", 4)
        mirror.pull()
        assertTrue(mirror.push().isEmpty())
        File(mirror.dir, "mGBA/Game.srm").writeBytes(ByteArray(300) { 9 })
        File(mirror.dir, "Snes9x/New.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(10) { 1 }) }
        assertEquals(setOf("mGBA/Game.srm", "Snes9x/New.srm"), mirror.push().toSet())
        assertContentEquals(ByteArray(300) { 9 }, File(far.root, "mGBA/Game.srm").readBytes())
        assertTrue(File(far.root, "Snes9x/New.srm").isFile)
        assertEquals(2, far.writes.size)
        // What was just put back is not read again on the next look.
        val reads = far.reads.size
        mirror.pull()
        assertEquals(reads, far.reads.size)
    }

    @Test
    fun `a save gone from the folder is gone from the copy, and one removed from the copy is removed there`() {
        there("mGBA/Game.srm", 3); there("mGBA/Other.srm", 4)
        mirror.pull()
        File(far.root, "mGBA/Game.srm").delete()
        mirror.pull()
        assertFalse(File(mirror.dir, "mGBA/Game.srm").exists())
        File(mirror.dir, "mGBA/Other.srm").delete()
        mirror.push()
        assertFalse(File(far.root, "mGBA/Other.srm").exists())
    }

    @Test
    fun `a whole sync through the copy sends the folder's save and puts a newer one back in the folder`() {
        val rom = RemoteRom(5, "gba", "Game")
        val held = mutableMapOf<Long, RemoteSave>(); val data = mutableMapOf<Long, ByteArray>()
        val server = object : SaveServer {
            override fun currentSaves() = held.toMap()
            override fun upload(rom: RemoteRom, fileName: String, data0: ByteArray, core: String?, overwrite: Boolean): UploadResult {
                held[rom.id] = RemoteSave(held.size + 1L, rom.id, RommClient.md5(data0), "t", fileName, data0.size.toLong(), "me"); data[rom.id] = data0
                return UploadResult.Stored(1)
            }
            override fun download(save: RemoteSave) = data.getValue(save.romId)
            override fun deleteAll(romId: Long) {}
        }
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
        fun pass(): GameState { mirror.pull(); val state = SyncRunner(ledger, listOf(rom), server).run(mirror.dir).single().state; mirror.push(); return state }
        there("mGBA/Game.srm", 3)
        assertEquals(GameState.SENT, pass())
        assertEquals(GameState.IN_SYNC, pass())
        // Another device sends a newer save.
        val newer = ByteArray(300) { (it % 200 + 2).toByte() }
        held[5] = RemoteSave(9, 5, RommClient.md5(newer), "t2", "Game.srm", 300, "other"); data[5] = newer
        assertEquals(GameState.RECEIVED, pass())
        assertContentEquals(newer, File(far.root, "mGBA/Game.srm").readBytes())
        assertEquals(GameState.IN_SYNC, pass())
    }
}

/** Putting a save back fails half way: the next look finishes it, unless the emulator has saved since. */
class MirrorOwedTest {
    private class Far(val root: File) : SaveTree {
        private val inner = FileTree(root)
        var broken = false
        override val path get() = root.path
        override fun files() = inner.files()
        override fun read(path: String) = inner.read(path)
        override fun write(path: String, data: ByteArray) { check(!broken) { "out of reach" }; inner.write(path, data) }
        override fun delete(path: String) = inner.delete(path)
    }
    private val far = Far(Files.createTempDirectory("far").toFile())
    private val dir = File(Files.createTempDirectory("copies").toFile(), "saves")
    private fun mirror() = MirrorFolder(far, dir)
    private val save get() = File(far.root, "mGBA/Game.srm")

    private fun fetchedButNotPutBack(): ByteArray {
        save.apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { 1 }); setLastModified(1_000_000_000_000L) }
        val newer = ByteArray(300) { 7 }
        val first = mirror(); first.pull()
        File(dir, "mGBA/Game.srm").writeBytes(newer)
        far.broken = true
        assertTrue(runCatching { first.push() }.isFailure)
        far.broken = false
        return newer
    }

    @Test
    fun `a save that could not be put back is put back on the next look`() {
        val newer = fetchedButNotPutBack()
        mirror().pull()
        assertContentEquals(newer, save.readBytes())
        assertContentEquals(newer, File(dir, "mGBA/Game.srm").readBytes())
    }

    @Test
    fun `but not over a save the emulator has written since`() {
        fetchedButNotPutBack()
        val played = ByteArray(300) { 3 }
        save.writeBytes(played); save.setLastModified(1_000_000_600_000L)
        mirror().pull()
        assertContentEquals(played, save.readBytes())
        assertContentEquals(played, File(dir, "mGBA/Game.srm").readBytes())
    }
    @Test
    fun `a save fetched into the copy on a pass that was cut short is still put in the folder`() {
        save.apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { 1 }); setLastModified(1_000_000_000_000L) }
        mirror().pull()
        // A newer save arrives in the copy, and the app is stopped before anything is put back.
        File(dir, "mGBA/Game.srm").writeBytes(ByteArray(300) { 9 })
        mirror().pull()
        assertContentEquals(ByteArray(300) { 9 }, save.readBytes())
        assertContentEquals(ByteArray(300) { 9 }, File(dir, "mGBA/Game.srm").readBytes())
    }

    @Test
    fun `and not over a save the emulator has written since that pass`() {
        save.apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { 1 }); setLastModified(1_000_000_000_000L) }
        mirror().pull()
        File(dir, "mGBA/Game.srm").writeBytes(ByteArray(300) { 9 })
        val played = ByteArray(300) { 3 }
        save.writeBytes(played); save.setLastModified(1_000_000_600_000L)
        mirror().pull()
        assertContentEquals(played, save.readBytes())
        assertContentEquals(played, File(dir, "mGBA/Game.srm").readBytes())
    }
}
