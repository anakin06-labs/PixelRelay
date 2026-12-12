package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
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
    private var upload: (ByteArray) -> UploadResult = { UploadResult.Stored(100) }
    private val runner = BackupRunner(ledger, Matcher(roms)) { rom, _, data ->
        upload(data).also { if (it is UploadResult.Stored) uploaded += rom.id to data }
    }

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
        assertIs<SaveOutcome.Uploaded>(runner.run(saves).single())
        File(saves, "mGBA/Game (USA).srm").delete()
        // The same game, now saved by another core in its own folder, with a fresh game in it.
        put("gpSP/Game (USA).srm", dense(99))
        assertIs<SaveOutcome.Held>(runner.run(saves).single())
        assertEquals(1, uploaded.size)
    }

    @Test
    fun `two saves for one game are not both uploaded`() {
        put("mGBA/Game (USA).srm", dense(1))
        runner.run(saves)
        put("gpSP/Game (USA).srm", dense(2))
        val outcomes = runner.run(saves).associateBy { it.save.relativePath }
        assertIs<SaveOutcome.AlreadyBackedUp>(outcomes.getValue("mGBA/Game (USA).srm"))
        assertIs<SaveOutcome.OtherCopy>(outcomes.getValue("gpSP/Game (USA).srm"))
        assertEquals(1, uploaded.size)
    }

    @Test
    fun `a record kept under the file's path is carried over`() {
        val file = put("mGBA/Game (USA).srm", dense(1))
        val hash = assertIs<Decision.Upload>(ledger.consider("mGBA/Game (USA).srm", file)).hash
        ledger.markUploaded("mGBA/Game (USA).srm", hash)
        assertIs<SaveOutcome.AlreadyBackedUp>(runner.run(saves).single())
        assertEquals(hash, ledger.record("rom:1")!!.uploadedHash)
        assertTrue(ledger.readVersion("rom:1", hash).contentEquals(dense(1)))
    }

    @Test
    fun `a save that goes back to an earlier backed-up version is held`() {
        val v1 = dense(1)
        val v2 = v1.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + 1).toByte() }
        put("mGBA/Game (USA).srm", v1)
        runner.run(saves)
        put("mGBA/Game (USA).srm", v2)
        assertIs<SaveOutcome.Uploaded>(runner.run(saves).single())
        put("mGBA/Game (USA).srm", v1)
        val held = assertIs<SaveOutcome.Held>(runner.run(saves).single())
        assertTrue(held.reasons.single().contains("earlier version"))
        assertEquals(2, uploaded.size)
    }

    // --- matching ---

    @Test
    fun `a game of the same name on a system the core cannot run is not matched`() {
        put("Snes9x/Aladdin (USA).srm", dense(1))
        assertIs<MatchResult.Unmatched>(Matcher(roms).match(local("Snes9x/Aladdin (USA).srm")))
    }

    @Test
    fun `a save from a core this app does not know still matches by name`() {
        put("Some New Core/Aladdin (USA).srm", dense(1))
        assertIs<MatchResult.Matched>(Matcher(roms).match(local("Some New Core/Aladdin (USA).srm")))
    }

    // --- finding saves ---

    @Test
    fun `saves sorted by both ROM folder and core are found`() {
        put("gba/mGBA/Game (USA).srm", dense(1))
        val save = SaveScanner.scan(saves).saves.single()
        assertEquals(listOf("gba", "mGBA"), save.folders)
        assertIs<SaveOutcome.Uploaded>(runner.run(saves).single())
    }

    @Test
    fun `a missing saves folder is an error, not an empty result`() {
        assertTrue(SaveScanner.scan(File(saves, "gone")).rootMissing)
        assertFailsWith<SavesFolderUnavailable> { runner.run(File(saves, "gone")) }
    }

    @Test
    fun `a saves folder that lost every save is an error, not a set of deletions`() {
        put("mGBA/Game (USA).srm", dense(1))
        runner.run(saves)
        File(saves, "mGBA/Game (USA).srm").delete()
        assertFailsWith<SavesFolderUnavailable> { runner.run(saves) }
    }

    // --- capture without the server ---

    @Test
    fun `a save is captured on the device even when the upload cannot reach the server`() {
        put("mGBA/Game (USA).srm", dense(1))
        upload = { throw RommException(0, "could not reach the server") }
        assertIs<SaveOutcome.Failed>(runner.run(saves).single())
        val record = ledger.record("rom:1")!!
        assertTrue(ledger.readVersion("rom:1", record.versions.single().hash).contentEquals(dense(1)))
        // Back in reach: the same version goes up without being judged again.
        upload = { UploadResult.Stored(1) }
        assertIs<SaveOutcome.Uploaded>(runner.run(saves).single())
    }

    // --- clocks ---

    @Test
    fun `a file time ahead of the clock is confirmed by a second look, not waited on forever`() {
        val file = put("mGBA/Game (USA).srm", dense(1), modified = now + 86_400_000)
        assertEquals(Decision.Wait, ledger.consider("k", file))
        now += 30_000
        assertEquals(Decision.Wait, ledger.consider("k", file))
        now += 60_000
        assertIs<Decision.Upload>(ledger.consider("k", file))
    }

    @Test
    fun `a file time ahead of the clock that keeps changing keeps waiting`() {
        val file = put("mGBA/Game (USA).srm", dense(1), modified = now + 86_400_000)
        assertEquals(Decision.Wait, ledger.consider("k", file))
        now += 90_000
        file.writeBytes(dense(2))
        file.setLastModified(now + 86_400_000)
        assertEquals(Decision.Wait, ledger.consider("k", file))
    }
}
