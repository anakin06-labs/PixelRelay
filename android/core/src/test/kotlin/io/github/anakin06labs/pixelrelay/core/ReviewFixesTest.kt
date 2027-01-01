package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** One test for each way a review found ordinary use could go wrong. */
class ReviewFixesTest {
    private var now = 10_000_000L
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val ledgerDir: File = Files.createTempDirectory("ledger").toFile()
    private val ledger = BackupLedger(ledgerDir, clock = { now })
    private val roms = listOf(
        RemoteRom(1, "gba", "Game (USA)"),
        RemoteRom(2, "genesis", "Aladdin (USA)"),
    )
    private val uploaded = mutableListOf<Pair<Long, ByteArray>>()
    private var reachable = true
    private val server = object : SaveServer {
        override fun currentSaves(): Map<Long, RemoteSave> {
            if (!reachable) throw RommException(0, "could not reach the server")
            return uploaded.withIndex().associate { (at, one) -> one.first to RemoteSave(at + 1L, one.first, RommClient.md5(one.second), "t$at", "x.srm", one.second.size.toLong(), null) }
        }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult { uploaded += rom.id to data; return UploadResult.Stored(uploaded.size.toLong()) }
        override fun download(save: RemoteSave): ByteArray = uploaded[(save.id - 1).toInt()].second
    }
    private fun pass(root: File = saves) = SyncRunner(ledger, roms, server).run(root)
    private fun state() = pass().single().state

    private fun dense(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }

    /** A save file that is mostly empty space, with [used] bytes of data at the front. */
    private fun sparse(seed: Int, used: Int = 2048, size: Int = 32768) =
        ByteArray(size) { 0xFF.toByte() }.also { for (i in 0 until used) it[i] = ((seed * 17 + i * 5) % 251 + 1).toByte() }

    private fun put(path: String, data: ByteArray, modified: Long = now - 120_000): File =
        File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(modified) }

    private fun local(path: String) = SaveScanner.scan(saves).saves.single { it.relativePath == path }

    // --- judging a change ---

    @Test
    fun `a new game over a small save in a large file is held`() {
        assertTrue(Suspicion.reasons(sparse(1), sparse(2)).any { "changed in one step" in it })
    }

    @Test
    fun `normal play on a small save in a large file is not held`() {
        val before = sparse(1)
        val after = before.copyOf().also { for (i in 0 until 100) it[i] = (it[i] + 1).toByte() }
        assertEquals(emptyList(), Suspicion.reasons(before, after))
    }

    @Test
    fun `a save with very little data is not judged as rewritten`() {
        assertEquals(emptyList(), Suspicion.reasons(sparse(1, used = 150, size = 131072), sparse(2, used = 150, size = 131072)))
    }

    // --- following a save by its game ---

    @Test
    fun `a save that moves to another folder keeps its history and is still checked`() {
        put("mGBA/Game (USA).srm", dense(1))
        assertEquals(GameState.SENT, state())
        File(saves, "mGBA/Game (USA).srm").delete()
        // The same game, now saved by another core in its own folder, with a fresh game in it.
        put("gpSP/Game (USA).srm", dense(99))
        assertEquals(GameState.HELD, state())
        assertEquals(1, uploaded.size)
    }

    @Test
    fun `two saves for one game are not both uploaded`() {
        put("mGBA/Game (USA).srm", dense(1)); pass()
        put("gpSP/Game (USA).srm", dense(2)); pass()
        assertEquals(1, uploaded.size)
        assertTrue(File(saves, "gpSP/Game (USA).srm").readBytes().contentEquals(dense(2)))
    }

    @Test
    fun `a record kept under the file's path is carried over`() {
        val file = put("mGBA/Game (USA).srm", dense(1))
        val hash = ledger.capture("mGBA/Game (USA).srm", file)!!.hash
        ledger.markUploaded("mGBA/Game (USA).srm", hash)
        val earlier = ledger.addVersion("mGBA/Game (USA).srm", dense(2))
        pass()
        assertTrue(ledger.readVersion("rom:1", hash).contentEquals(dense(1)))
        assertTrue(ledger.readVersion("rom:1", earlier).contentEquals(dense(2)), "an earlier save is gone from its history")
    }

    @Test
    fun `a save that goes back to an earlier backed-up version is held`() {
        val v1 = dense(1)
        val v2 = v1.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + 1).toByte() }
        put("mGBA/Game (USA).srm", v1); pass()
        put("mGBA/Game (USA).srm", v2); assertEquals(GameState.SENT, state())
        put("mGBA/Game (USA).srm", v1)
        val held = pass().single()
        assertEquals(GameState.HELD, held.state); assertTrue("earlier version" in held.detail)
        assertEquals(2, uploaded.size)
    }

    // --- whose a save is ---

    @Test
    fun `a game of the same name on a system the core cannot run is not the save's`() {
        put("Snes9x/Aladdin (USA).srm", dense(1))
        assertEquals(emptyList(), pass()); assertEquals(0, uploaded.size)
    }

    @Test
    fun `a save from a core this app does not know is its file's all the same`() {
        put("Some New Core/Aladdin (USA).srm", dense(1))
        assertEquals(GameState.SENT, state()); assertEquals(2L, uploaded.single().first)
    }

    // --- finding saves ---

    @Test
    fun `saves sorted by both ROM folder and core are found`() {
        put("gba/mGBA/Game (USA).srm", dense(1))
        val save = SaveScanner.scan(saves).saves.single()
        assertEquals(listOf("gba", "mGBA"), save.folders)
        assertEquals(GameState.SENT, state())
    }

    @Test
    fun `a missing saves folder is an error, not an empty result`() {
        assertTrue(SaveScanner.scan(File(saves, "gone")).rootMissing)
        assertFailsWith<SavesFolderUnavailable> { pass(File(saves, "gone")) }
    }

    @Test
    fun `a saves folder that lost every save gets them all back`() {
        put("mGBA/Game (USA).srm", dense(1))
        pass()
        File(saves, "mGBA/Game (USA).srm").delete()
        assertEquals(GameState.RECEIVED, state()); assertTrue(File(saves, "mGBA/Game (USA).srm").isFile)
    }

    @Test
    fun `a save that is put back never goes over a file that was not seen before`() {
        put("mGBA/Game (USA).srm", dense(1)); pass()
        // The game's file was renamed here, its save is gone, and two files of the new name are found that nothing is known of.
        File(saves, "mGBA/Game (USA).srm").delete(); uploaded.clear()
        val one = put("mGBA/Renamed.srm", dense(5)); put("gpSP/Renamed.srm", dense(6))
        SyncRunner(ledger, roms, server, nameHere = { if (it.id == 1L) "Renamed" else null }).run(saves)
        assertTrue(dense(5).contentEquals(one.readBytes()) || ledger.knows("rom:1", dense(5)), "what the file held is kept nowhere")
    }

    // --- capture without the server ---

    @Test
    fun `a save is captured on the device even when the upload cannot reach the server`() {
        put("mGBA/Game (USA).srm", dense(1))
        reachable = false
        assertEquals(GameState.WAITING_FOR_SERVER, state())
        val record = ledger.record("rom:1")!!
        assertTrue(ledger.readVersion("rom:1", record.versions.single().hash).contentEquals(dense(1)))
        // Back in reach: the same version goes up without being judged again.
        reachable = true
        assertEquals(GameState.SENT, state())
    }

    // --- clocks ---

    @Test
    fun `a file time ahead of the clock is confirmed by a second look, not waited on forever`() {
        put("mGBA/Game (USA).srm", dense(1), modified = now + 86_400_000)
        assertEquals(GameState.WRITING, state())
        now += 30_000
        assertEquals(GameState.WRITING, state())
        now += 60_000
        assertEquals(GameState.SENT, state())
    }

    @Test
    fun `a file time ahead of the clock that keeps changing keeps waiting`() {
        val file = put("mGBA/Game (USA).srm", dense(1), modified = now + 86_400_000)
        assertEquals(GameState.WRITING, state())
        now += 90_000
        file.writeBytes(dense(2))
        file.setLastModified(now + 86_400_000)
        assertEquals(GameState.WRITING, state()); assertEquals(0, uploaded.size)
    }

    // --- a save that goes missing, and what comes back ---

    @Test
    fun `a held save the user declined does not come back when the file goes missing`() {
        val file = put("mGBA/Game (USA).srm", dense(1)); assertEquals(GameState.SENT, state())
        now += 600_000; put("mGBA/Game (USA).srm", dense(99)); assertEquals(GameState.HELD, state())
        // As an earlier version of the app recorded it.
        ledger.edit("rom:1") { it.declined += it.held!!.hash; it.held = null }
        file.delete(); now += 600_000; pass(); pass()
        assertTrue(dense(1).contentEquals(file.readBytes()), "the version that was declined was put back")
    }

    @Test
    fun `a save that is held does not come back when the file goes missing`() {
        val file = put("mGBA/Game (USA).srm", dense(1)); assertEquals(GameState.SENT, state())
        now += 600_000; put("mGBA/Game (USA).srm", dense(99)); assertEquals(GameState.HELD, state())
        file.delete(); now += 600_000; pass(); pass()
        assertTrue(dense(1).contentEquals(file.readBytes()), "the version that was held was put back")
    }

    @Test
    fun `what one server agreed to says nothing on another server, also after the folder was changed`() {
        val file = put("mGBA/Game (USA).srm", dense(1)); assertEquals(GameState.SENT, state())
        // The folder is changed, and then another server is connected, which has another save of this game.
        ledger.forgetServer(places = true); ledger.forgetServer()
        uploaded.clear(); uploaded += 1L to dense(5)
        now += 600_000
        assertEquals(GameState.CONFLICT, state())
        assertTrue(dense(1).contentEquals(file.readBytes()), "the save here was replaced without a question")
    }

    @Test
    fun `a save whose game the server lacks is not kept in versions and nothing is said of it, whether it holds anything or not`() {
        val runner = SyncRunner(ledger, roms, server, gamesByName { onDevice(roms) + (gameFile("gba", "Homebrew.rom") to null) })
        for (data in listOf(ByteArray(8192) { 0xFF.toByte() }, ByteArray(8192) { (it % 200 + 1).toByte() })) {
            put("Homebrew.srm", data)
            assertTrue(runner.run(saves).none { it.title == "Homebrew" }, "a save of a game the server lacks was listed")
            assertTrue(ledger.records().keys.none { "Homebrew" in it }, "a save of a game the server lacks was kept")
            assertTrue(java.io.File(saves, "Homebrew.srm").readBytes().contentEquals(data), "the save did not stay as it was")
        }
    }
}
