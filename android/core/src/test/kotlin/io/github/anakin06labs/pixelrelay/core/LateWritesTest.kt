package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** PR-SAFE-1, PR-SAFE-2: a save the emulator writes while a look is under way is never written over by what the look brings. */
class LateWritesTest {
    private val old = 1_600_000_000_000L
    private fun folder(name: String) = Files.createTempDirectory(name).toFile()
    private fun File.put(path: String, seed: Int, at: Long = old + seed * 60_000L) =
        File(this, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(300) { (it * seed % 250 + 1).toByte() }); setLastModified(at) }
    private fun save(seed: Int) = ByteArray(300) { (it * seed % 250 + 1).toByte() }

    // ---- a folder worked on through a copy ----

    @Test
    fun `what the emulator wrote since the copy was made is not written over, and is read at the next look`() {
        val far = folder("far"); val mirror = MirrorFolder(FileTree(far), File(folder("copy"), "saves"))
        far.put("mGBA/Played.srm", 1); far.put("mGBA/Other.srm", 2)
        mirror.pull()
        // The look brings three newer saves, one of them for a game that had none here.
        for (name in listOf("Played", "Other", "First")) File(mirror.dir, "mGBA/$name.srm").writeBytes(save(9))
        // Meanwhile two of those games are saved in.
        far.put("mGBA/Played.srm", 5); far.put("mGBA/First.srm", 6)
        assertEquals(listOf("mGBA/Other.srm"), mirror.push())
        assertContentEquals(save(5), File(far, "mGBA/Played.srm").readBytes()); assertContentEquals(save(6), File(far, "mGBA/First.srm").readBytes())
        assertContentEquals(save(9), File(far, "mGBA/Other.srm").readBytes())
        assertEquals(setOf("mGBA/Played.srm", "mGBA/First.srm"), mirror.left.toSet())
        mirror.pull()
        assertContentEquals(save(5), File(mirror.dir, "mGBA/Played.srm").readBytes()); assertContentEquals(save(6), File(mirror.dir, "mGBA/First.srm").readBytes())
        assertTrue(mirror.left.isEmpty())
    }

    @Test
    fun `a look cut short leaves what was played after it, and says which`() {
        val far = folder("far"); val at = File(folder("copy"), "saves")
        far.put("mGBA/Played.srm", 1); far.put("mGBA/Other.srm", 2)
        MirrorFolder(FileTree(far), at).pull()
        for (name in listOf("Played", "Other")) File(at, "mGBA/$name.srm").writeBytes(save(9))
        // The app is closed before anything was put back, and one of the games is played.
        far.put("mGBA/Played.srm", 5)
        val next = MirrorFolder(FileTree(far), at); next.pull()
        assertContentEquals(save(5), File(far, "mGBA/Played.srm").readBytes()); assertContentEquals(save(9), File(far, "mGBA/Other.srm").readBytes())
        assertEquals(listOf("mGBA/Played.srm"), next.left)
    }

    // ---- saves kept as bundles ----

    private fun bundle(vararg files: Pair<String, Int>) = SaveBundle.pack(files.associate { (path, seed) -> "Game/data/$path" to save(seed) })
    private fun stage(root: SaveTree, staging: File, closed: () -> Boolean = { true }) = BundleStaging(root, staging, SaveRules.EXTENSION, SaveRules::namedForGame, closed)
    private val name = "Game" + SaveRules.EXTENSION

    @Test
    fun `a bundled save played while a newer one was fetched stays as it was played`() {
        val root = folder("saves"); val staging = folder("staging")
        root.put("Game/data/a", 1); root.put("Game/data/b", 1)
        val stage = stage(FileTree(root), staging); stage.pack { it }
        File(staging, name).writeBytes(bundle("a" to 9, "b" to 9))
        root.put("Game/data/b", 5)
        assertTrue(stage.unpack().isEmpty()); assertEquals(listOf(name), stage.left)
        assertContentEquals(save(1), File(root, "Game/data/a").readBytes()); assertContentEquals(save(5), File(root, "Game/data/b").readBytes())
        stage(FileTree(root), staging).pack { it }
        assertContentEquals(bundle("a" to 1, "b" to 5), File(staging, name).readBytes())
    }

    @Test
    fun `a first save made while the server's was fetched stays, and a file that holds nothing makes way`() {
        for (blank in listOf(false, true)) {
            val root = folder("saves"); val staging = folder("staging")
            val stage = stage(FileTree(root), staging); stage.pack { it }
            File(staging, name).writeBytes(bundle("a" to 9))
            root.put("Game/data/a", 5); if (blank) File(root, "Game/data/a").writeBytes(ByteArray(300))
            assertEquals(blank, stage.unpack().isNotEmpty())
            assertContentEquals(if (blank) save(9) else save(5), File(root, "Game/data/a").readBytes())
        }
    }

    /** A folder that stops taking writes after [allowed] of them. */
    private class Flaky(private val inner: SaveTree, var allowed: Int) : SaveTree by inner {
        override fun write(path: String, data: ByteArray) { if (allowed-- <= 0) throw java.io.IOException("stopped"); inner.write(path, data) }
    }

    @Test
    fun `a save still owed to the folder is not put over what was played since`() {
        for (stoppedAfter in 0..1) for (open in listOf(true, false)) {
            val root = folder("saves"); val staging = folder("staging"); var closed = true
            root.put("Game/data/a", 1); root.put("Game/data/b", 1)
            val tree = Flaky(FileTree(root), Int.MAX_VALUE)
            stage(tree, staging).apply { pack { it }; File(staging, name).writeBytes(bundle("a" to 9, "b" to 9)); tree.allowed = stoppedAfter; assertFailsWith<java.io.IOException> { unpack() } }
            tree.allowed = Int.MAX_VALUE
            root.put("Game/data/b", 5); closed = !open
            val next = stage(tree, staging) { closed }; next.pack { it }
            assertContentEquals(save(5), File(root, "Game/data/b").readBytes(), "stopped after $stoppedAfter, open $open")
            assertEquals(listOf(name), next.left); assertFalse(name in next.waiting)
            assertContentEquals(SaveBundle.pack(mapOf("Game/data/a" to File(root, "Game/data/a").readBytes(), "Game/data/b" to save(5))), File(staging, name).readBytes())
            // Said once, and over with.
            val after = stage(tree, staging); after.pack { it }; assertTrue(after.left.isEmpty()); assertTrue(after.unpack().isEmpty())
        }
    }

    // ---- the save sync itself ----

    private var now = 10_000_000L
    private val rom = RemoteRom(1, "gba", "Game")

    private inner class Server : SaveServer {
        val had = mutableListOf<Pair<RemoteSave, ByteArray>>()
        var onDownload: () -> Unit = {}
        var reachable = true
        fun put(data: ByteArray) { had += RemoteSave(had.size + 1L, 1, RommClient.md5(data), "t%03d".format(had.size), "Game.srm", data.size.toLong(), null) to data }
        override fun currentSaves(): Map<Long, RemoteSave> { if (!reachable) throw RommException(0, "could not reach the server"); return had.lastOrNull()?.let { mapOf(1L to it.first) }.orEmpty() }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult { put(data); return UploadResult.Stored(had.size.toLong()) }
        override fun download(save: RemoteSave) = had.first { it.first.id == save.id }.second.also { onDownload() }
        override fun folderOf(save: RemoteSave) = "mGBA"
        val current get() = had.last().second
    }

    private inner class Device(val server: Server) {
        val saves = folder("saves"); val ledger = BackupLedger(folder("ledger"), clock = { now }); val file = File(saves, "mGBA/Game.srm")
        val runner = SyncRunner(ledger, listOf(rom), server)
        fun play(data: ByteArray) { file.parentFile.mkdirs(); file.writeBytes(data); file.setLastModified(now - 120_000) }
        fun sync(): GameState? { now += 300_000; if (file.isFile && file.lastModified() > now) file.setLastModified(now - 120_000); return runner.run(saves).firstOrNull { it.key == "rom:1" }?.state }
        // A folder that lost its only save is another matter (PR-SAFE-4).
        init { File(saves, "mGBA/Homebrew.srm").apply { parentFile.mkdirs(); writeBytes(v(8)); setLastModified(1_000) } }
    }

    private fun v(seed: Int) = ByteArray(4096) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
    private fun further(from: ByteArray, step: Int = 1) = from.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + step).toByte() }

    @Test
    fun `a save made while the server's is being fetched is asked about, whether it is the first here or not`() {
        for (first in listOf(true, false)) {
            val server = Server(); val a = Device(server)
            if (first) server.put(v(1)) else { a.play(v(1)); a.sync(); server.put(further(v(1))) }
            server.onDownload = { a.play(v(3)); server.onDownload = {} }
            assertEquals(GameState.WRITING, a.sync()); assertContentEquals(v(3), a.file.readBytes())
            assertEquals(GameState.CONFLICT, a.sync()); assertContentEquals(v(3), a.file.readBytes())
        }
    }

    @Test
    fun `a save changed away from the server and then missing comes back as it was played, not as the server has it`() {
        for (moved in listOf(false, true)) {
            val server = Server(); val a = Device(server)
            a.play(v(1)); a.sync(); val mine = further(v(1)); a.play(mine); server.reachable = false; a.sync()
            a.file.delete(); if (moved) server.put(further(v(1), 7)); server.reachable = true
            a.sync(); assertContentEquals(mine, a.file.readBytes())
            assertEquals(if (moved) GameState.CONFLICT else GameState.SENT, a.sync()); assertContentEquals(mine, a.file.readBytes())
            if (!moved) assertContentEquals(mine, server.current)
        }
        // One the server had, and then a newer one of the server's: that one comes.
        val server = Server(); val a = Device(server); a.play(v(1)); a.sync(); server.put(further(v(1))); a.file.delete()
        a.sync(); assertContentEquals(further(v(1)), a.file.readBytes())
    }

    @Test
    fun `this device's save does not go over one that was sent after the user was asked`() {
        val server = Server(); val a = Device(server)
        a.play(v(1)); a.sync(); a.play(further(v(1))); server.put(further(v(1), 5)); assertEquals(GameState.CONFLICT, a.sync())
        val newer = further(v(1), 9); server.put(newer)
        assertEquals(GameState.CONFLICT, a.runner.keepMine("rom:1", a.saves).state); assertContentEquals(newer, server.current)
        assertEquals(RommClient.md5(newer), a.ledger.record("rom:1")!!.conflict!!.serverMd5)
        assertEquals(GameState.SENT, a.runner.keepMine("rom:1", a.saves).state); assertContentEquals(further(v(1)), server.current)
        // Out of reach, the choice is kept: carried out once the server answers, and asked again when it has another save by then.
        for (moved in listOf(true, false)) {
            val mine = further(v(1), if (moved) 2 else 3); val sixth = further(v(1), if (moved) 6 else 8)
            a.play(mine); server.put(sixth); assertEquals(GameState.CONFLICT, a.sync()); server.reachable = false
            assertEquals(GameState.WAITING_FOR_SERVER, a.runner.keepMine("rom:1", a.saves).state); assertEquals(GameState.WAITING_FOR_SERVER, a.sync()); assertContentEquals(sixth, server.current)
            if (moved) server.put(further(v(1), 7)); server.reachable = true
            assertEquals(if (moved) GameState.CONFLICT else GameState.SENT, a.sync()); assertContentEquals(if (moved) further(v(1), 7) else mine, server.current)
        }
    }

    @Test
    fun `a save that goes back to one never sent is held as one that was sent is`() {
        val server = Server(); val a = Device(server)
        a.play(v(1)); a.sync(); server.reachable = false
        val second = further(v(1)); val third = further(second); a.play(second); a.sync(); a.play(third); a.sync()
        a.play(second); a.sync(); server.reachable = true
        assertEquals(GameState.HELD, a.sync()); assertContentEquals(v(1), server.current)
        // Played on from there, it is progress.
        a.play(further(second, 4)); assertEquals(GameState.SENT, a.sync())
    }
}
