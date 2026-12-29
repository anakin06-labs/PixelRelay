package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A save is missing only when its file is not there (PR-SAFE-1, PR-SAFE-4). Whatever keeps a look from listing a folder, a save lying in it is never
 * written over as one that is gone: recorded on two handhelds, where a folder of 62 saves was taken for another emulator's.
 */
class UnlistedSaveTest {
    private val names = listOf("Newer here", "The same", "Newer there", "Both", "Gone")
    private val roms = names.mapIndexed { at, name -> RemoteRom(at + 1L, "gba", name) }
    private var now = 10_000_000L

    private class Server : SaveServer {
        val held = mutableMapOf<Long, Pair<RemoteSave, ByteArray>>(); var next = 1L; var uploads = 0
        fun put(rom: Long, data: ByteArray) = RemoteSave(next++, rom, RommClient.md5(data), "t%06d".format(next), "x.srm", data.size.toLong(), null).also { held[rom] = it to data }
        override fun currentSaves() = held.mapValues { it.value.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult { uploads++; return UploadResult.Stored(put(rom.id, data).id) }
        override fun folderOf(save: RemoteSave) = "mGBA"
        override fun download(save: RemoteSave) = held.values.first { it.first.id == save.id }.second
    }

    private val server = Server(); private val saves = Files.createTempDirectory("saves").toFile()
    private val ledgerAt = Files.createTempDirectory("ledger").toFile(); private var ledger = BackupLedger(ledgerAt, clock = { now }); private var out = false
    private fun data(seed: Int, more: Int = 0) = ByteArray(2_000) { if (it < 1_900) (it * seed % 250 + 1).toByte() else (more + 1).toByte() }
    private fun file(name: String) = File(saves, "mGBA/$name.srm")
    private fun put(name: String, bytes: ByteArray) = file(name).apply { parentFile.mkdirs(); writeBytes(bytes); setLastModified(now - 120_000) }
    /** A look. While [out], the core's folder is not listed. */
    private fun look() = SyncRunner(ledger, roms, server, anothers = { out && it.name == "mGBA" }).run(saves).associate { it.title to it.state }

    @Test
    fun `with their folder out of the look, no save that lies there is written over, a newer one goes up, and two that changed are asked about`() {
        for ((at, name) in names.withIndex()) put(name, data(at + 3)); look(); assertEquals(5, server.uploads)
        // Played here without a connection, elsewhere, and in both; one was deleted.
        put("Newer here", data(3, 1)); put("Both", data(6, 1)); server.put(3, data(5, 2)); server.put(4, data(6, 2)); file("Gone").delete()
        val same = file("The same").lastModified(); out = true; now += 600_000
        val said = look()
        assertContentEquals(data(3, 1), file("Newer here").readBytes(), "the player's progress was written over"); assertContentEquals(data(3, 1), server.held.getValue(1).second)
        assertEquals(same, file("The same").lastModified(), "a file was written for nothing"); assertContentEquals(data(5, 2), file("Newer there").readBytes())
        assertContentEquals(data(6, 1), file("Both").readBytes()); assertEquals(GameState.CONFLICT, said["Both"]); assertContentEquals(data(7), file("Gone").readBytes(), "a save that is gone comes back")
        val times = names.associateWith { file(it).lastModified() }; val sent = server.uploads; look(); assertEquals(times, names.associateWith { file(it).lastModified() }); assertEquals(sent, server.uploads)
        // The folder is found again: all as it was, and nothing goes twice.
        out = false; val after = look(); assertEquals(times, names.associateWith { file(it).lastModified() }); assertEquals(sent, server.uploads); assertEquals(GameState.IN_SYNC, after["Newer here"])
    }

    @Test
    fun `a save that lies where the server's would go is compared with it, though nothing is recorded of it`() {
        put("The same", data(4)); put("Both", data(6)); server.put(2, data(4)); server.put(4, data(9)); val was = listOf("The same", "Both").associateWith { file(it).lastModified() }; out = true
        val said = look()
        assertEquals(was, was.keys.associateWith { file(it).lastModified() }, "written over unseen"); assertContentEquals(data(6), file("Both").readBytes()); assertEquals(GameState.CONFLICT, said["Both"]); assertEquals(0, server.uploads)
    }

    /** A folder of an emulator's reached through a copy, with some of it out of the list. */
    private class Hiding(root: File) : SaveTree {
        val inner = FileTree(root); var hidden = false
        override val path get() = inner.path
        override fun files() = if (hidden) emptyMap() else inner.files()
        override fun read(path: String) = inner.read(path)
        override fun write(path: String, data: ByteArray) = inner.write(path, data)
        override fun delete(path: String) = inner.delete(path)
    }

    @Test
    fun `an emulator's own folder that falls out of the look has nothing written over in it, and a save that is gone still comes back`() {
        val far = Files.createTempDirectory("far").toFile(); val tree = Hiding(far); val dir = File(Files.createTempDirectory("copy").toFile(), "saves"); val mirror = MirrorFolder(tree, dir)
        val here = File(far, "Game.sav").apply { writeBytes(data(3, 1)); setLastModified(1_700_000_000_000) }; val gone = File(far, "Gone.sav"); mirror.pull()
        tree.hidden = true; mirror.pull(); File(dir, "Game.sav").writeBytes(data(3)); File(dir, "Gone.sav").writeBytes(data(5)); mirror.push()
        assertContentEquals(data(3, 1), here.readBytes(), "written over unseen"); assertEquals(1_700_000_000_000, here.lastModified()); assertContentEquals(data(5), gone.readBytes()); assertEquals(listOf("Game.sav"), mirror.left)
        // Cut short before it was put back: the same at the next look.
        gone.delete(); mirror.pull(); File(dir, "Game.sav").writeBytes(data(3)); MirrorFolder(tree, dir).pull(); assertContentEquals(data(3, 1), here.readBytes())
    }

    @Test
    fun `a save state whose folder falls out of the look is not written over either`() {
        val root = Files.createTempDirectory("states").toFile(); val book = Files.createTempDirectory("book").toFile().resolve("states.json"); var hidden = false
        val plain = PlainStateFolder(root); val folder = object : StateFolder by plain { override fun files() = if (hidden) emptyMap() else plain.files() }
        val held = mutableMapOf<String, Pair<RemoteState, ByteArray>>(); var time = now
        val states = object : StateServer {
            override fun states() = held.values.map { it.first }
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?) = RemoteState(1, rom.id, fileName, RommClient.md5(data), time, data.size.toLong(), core).also { held[fileName] = it to data }
            override fun download(state: RemoteState) = held.getValue(state.fileName).second
        }
        fun look() = StateSyncRunner(StateLedger(book), roms, states, Files.createTempDirectory("keep").toFile(), clock = { now }).run(folder)
        val state = File(root, "mGBA/Both.state").apply { parentFile.mkdirs(); writeBytes(data(3)); setLastModified(now - 120_000) }; look(); assertEquals(1, held.size)
        state.writeBytes(data(3, 1)); state.setLastModified(now - 100_000); time = now + 1; states.upload(roms[3], "Both.state", data(9), "mGBA"); hidden = true; look(); look()
        assertContentEquals(data(3, 1), state.readBytes()); assertTrue(held.size == 1)
    }
}
