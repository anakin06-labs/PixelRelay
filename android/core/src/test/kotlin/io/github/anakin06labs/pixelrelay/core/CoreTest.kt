package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Makes save contents. With [changeFrom], alters only [share] of it, like normal play. */
private fun save(seed: Int, size: Int = 4096, changeFrom: ByteArray? = null, share: Double = 0.1): ByteArray {
    if (changeFrom == null) return ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
    val data = changeFrom.copyOf()
    for (i in 0 until (data.size * share).toInt()) data[i] = ((data[i] + seed) % 251 + 1).toByte()
    return data
}

private fun tempDir(): File = Files.createTempDirectory("pixelrelay").toFile().apply { deleteOnExit() }

private fun write(root: File, path: String, data: ByteArray = byteArrayOf(1)): File =
    File(root, path).apply { parentFile.mkdirs(); writeBytes(data) }

class SuspicionTest {
    @Test
    fun `normal play is not suspicious`() {
        val before = save(1)
        assertEquals(emptyList(), Suspicion.reasons(before, save(2, changeFrom = before)))
    }

    @Test
    fun `a fresh game of the same size is flagged as rewritten`() {
        val reasons = Suspicion.reasons(save(1), save(99))
        assertTrue(reasons.single().contains("changed in one step"))
    }

    @Test
    fun `a blanked save is flagged`() {
        val reasons = Suspicion.reasons(save(1), ByteArray(4096) { 0xFF.toByte() })
        assertTrue(reasons.any { it.contains("blank") })
    }

    @Test
    fun `a sharply smaller save is flagged`() {
        val before = save(1)
        assertTrue(Suspicion.reasons(before, before.copyOf(1000)).any { it.contains("shrank") })
    }

    @Test
    fun `tiny saves are not checked for rewriting`() {
        assertEquals(emptyList(), Suspicion.reasons(save(1, size = 64), save(9, size = 64)))
    }
}

class SaveScannerTest {
    @Test
    fun `saves sorted into core folders are found with their folder`() {
        val root = tempDir()
        write(root, "mGBA/Advance Game.srm")
        write(root, "Snes9x/Super Game.srm")
        write(root, "Beetle PSX/Disc Game.ldci")
        write(root, "PPSSPP/PSP/SAVEDATA/X/DATA.BIN")
        val result = SaveScanner.scan(root)
        assertEquals(SaveLayout.BY_CORE, result.layout)
        assertEquals(
            listOf("Snes9x" to "Super Game", "mGBA" to "Advance Game"),
            result.saves.map { it.folder to it.stem },
        )
        assertEquals("mGBA/Advance Game.srm", result.saves.last().relativePath)
        assertEquals(listOf("Beetle PSX/Disc Game.ldci", "PPSSPP/PSP/SAVEDATA/X/DATA.BIN"), result.skipped)
    }

    @Test
    fun `saves with other endings are found, and a file kept beside the usual save is not a second save`() {
        val root = tempDir()
        write(root, "melonDS/Touch Game.sav")
        write(root, "Beetle PSX/Disc Game.mcr")
        write(root, "mGBA/Clock Game.srm")
        write(root, "mGBA/Clock Game.sav")
        write(root, "mGBA/Clock Game.rtc")
        val result = SaveScanner.scan(root)
        assertEquals(listOf("Beetle PSX/Disc Game.mcr", "mGBA/Clock Game.srm", "melonDS/Touch Game.sav"), result.saves.map { it.relativePath })
        assertEquals(listOf("Disc Game", "Clock Game", "Touch Game"), result.saves.map { it.stem })
        assertEquals(listOf("mGBA/Clock Game.rtc", "mGBA/Clock Game.sav"), result.skipped)
        assertEquals(".mcr", SaveScanner.extensionOf("Disc Game.MCR"))
        assertEquals(".srm", SaveScanner.extensionOf("anything.bin"))
    }

    @Test
    fun `saves in one flat folder are found without a folder`() {
        val root = tempDir()
        write(root, "Game.srm")
        val result = SaveScanner.scan(root)
        assertEquals(SaveLayout.FLAT, result.layout)
        assertNull(result.saves.single().folder)
    }

    @Test
    fun `an empty or missing folder gives an empty result`() {
        assertEquals(SaveLayout.EMPTY, SaveScanner.scan(tempDir()).layout)
        assertEquals(SaveLayout.EMPTY, SaveScanner.scan(File(tempDir(), "missing")).layout)
    }

    @Test
    fun `scanning changes nothing`() {
        val root = tempDir()
        val file = write(root, "mGBA/Game.srm", save(1))
        val before = file.lastModified()
        SaveScanner.scan(root)
        assertEquals(before, file.lastModified())
        assertTrue(file.readBytes().contentEquals(save(1)))
    }
}

/** What the record of the saves says and does, asked the way the app asks: through a look at the saves folder. */
class BackupLedgerTest {
    private var now = 10_000_000L
    private val key = "rom:1"
    private val roms = listOf(RemoteRom(1, "gba", "Game"))
    private val saves = tempDir()
    private val kept = tempDir()
    private val sent = mutableListOf<ByteArray>()
    /** How long the server takes over an upload. */
    private var takes = 0L
    private val server = object : SaveServer {
        override fun currentSaves(): Map<Long, RemoteSave> =
            sent.lastOrNull()?.let { mapOf(1L to RemoteSave(sent.size.toLong(), 1, RommClient.md5(it), "t${sent.size}", "Game.srm", it.size.toLong(), null)) }.orEmpty()
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult { now += takes; sent += data; return UploadResult.Stored(sent.size.toLong()) }
        override fun download(save: RemoteSave): ByteArray = sent[save.id.toInt() - 1]
    }
    private var ledger = BackupLedger(kept, quietMillis = 60_000, clock = { now })

    private fun runner() = SyncRunner(ledger, roms, server)
    private fun look(): GameState = runner().run(saves).single().state

    /** The emulator writes its save, [ageMillis] ago. */
    private fun saved(data: ByteArray, ageMillis: Long = 120_000): File =
        write(saves, "mGBA/Game.srm", data).apply { setLastModified(now - ageMillis) }

    private val sparse = ByteArray(131072).also { for (i in 0 until 150) it[i * 7] = 0x5A }

    @Test
    fun `a file still being written is left alone`() {
        saved(save(1), ageMillis = 5_000)
        assertEquals(GameState.WRITING, look())
        assertTrue(sent.isEmpty()); assertNull(ledger.record(key), "a save that may be half written was kept as a version")
    }

    @Test
    fun `the first change after a rest is read in seconds, and so is every change after it`() {
        // Progress in a game changes part of its save, never all of it.
        fun later(turn: Int) = save(turn, changeFrom = save(1))
        ledger = BackupLedger(kept, quietMillis = 60_000, soonMillis = 4_000, clock = { now })
        // Still being written a second ago: left alone, rested or not.
        saved(save(1), ageMillis = 1_000); assertEquals(GameState.WRITING, look())
        saved(save(1), ageMillis = 5_000); assertEquals(GameState.SENT, look())
        // Written again every ten seconds: each goes, and one written a second ago is still left alone.
        repeat(6) { turn -> now += 10_000; saved(later(2 + turn), ageMillis = 1_000); assertEquals(GameState.WRITING, look()); saved(later(2 + turn), ageMillis = 5_000); assertEquals(GameState.SENT, look(), "write $turn waits") }
        assertEquals(7, sent.size)
    }

    @Test
    fun `a game that saves all the time does not push the saves of other days out of the history`() {
        fun later(turn: Int) = save(turn, changeFrom = save(1))
        ledger = BackupLedger(kept, quietMillis = 60_000, soonMillis = 4_000, clock = { now })
        val day = 24 * 60 * 60_000L
        for (turn in 1..3) { now += day; saved(later(turn), ageMillis = 5_000); look() }
        val days = ledger.record(key)!!.versions.map { it.hash }; assertEquals(3, days.size)
        now += day
        for (turn in 4..40) { now += 10_000; saved(later(turn), ageMillis = 5_000); look() }
        val kept = ledger.record(key)!!.versions.map { it.hash }
        assertTrue(kept.containsAll(days), "a save of another day is gone"); assertEquals(FEWEST_VERSIONS, kept.size); assertTrue(ledger.readVersion(key, kept.last()).contentEquals(later(40)))
        // Saves of different days alone: the oldest goes, as ever.
        for (turn in 41..46) { now += day; saved(later(turn), ageMillis = 5_000); look() }
        assertTrue(days.none { it in ledger.record(key)!!.versions.map { one -> one.hash } })
    }

    @Test
    fun `when a save last synced is when it did, not when it was first seen`() {
        saved(save(1)); takes = 500_000
        assertEquals(GameState.SENT, look())
        assertEquals(now, ledger.record(key)!!.syncedAtMillis)
        // Looked at again and found the same: nothing synced.
        val then = now; now += 500_000; assertEquals(GameState.IN_SYNC, look())
        assertEquals(then, ledger.record(key)!!.syncedAtMillis)
    }

    @Test
    fun `a first save is uploaded and then not uploaded again`() {
        saved(save(1))
        assertEquals(GameState.SENT, look()); assertEquals(GameState.IN_SYNC, look())
        assertEquals(1, sent.size)
    }

    @Test
    fun `a first file with no data is no save, and the first real one after it goes up`() {
        saved(ByteArray(4096) { 0xFF.toByte() })
        assertEquals(GameState.EMPTY, look()); assertTrue(sent.isEmpty())
        now += 600_000; saved(save(1))
        assertEquals(GameState.SENT, look()); assertTrue(sent.single().contentEquals(save(1)))
    }

    @Test
    fun `a first save that is mostly filler is still uploaded`() {
        saved(sparse); assertEquals(GameState.SENT, look())
    }

    @Test
    fun `a sparse save that is wiped is held`() {
        saved(sparse); assertEquals(GameState.SENT, look())
        now += 600_000; saved(ByteArray(131072)); assertEquals(GameState.HELD, look())
        assertTrue(sent.single().contentEquals(sparse), "the wiped save went over the real one")
    }

    @Test
    fun `normal progress is uploaded and every version is kept`() {
        val v1 = save(1); val v2 = save(2, changeFrom = v1)
        saved(v1); look()
        now += 600_000; saved(v2); assertEquals(GameState.SENT, look())
        assertEquals(listOf(v1.toList(), v2.toList()), ledger.record(key)!!.versions.map { ledger.readVersion(key, it.hash).toList() })
    }

    @Test
    fun `a decision about a save that has since changed is not applied`() {
        saved(save(1)); look()
        now += 600_000; saved(save(99)); assertEquals(GameState.HELD, look())
        // The game wrote once more while the user was deciding: what they said yes to is not what is there now.
        now += 600_000; saved(save(77))
        assertEquals(GameState.FAILED, runner().sendHeld(key, saves).state)
        assertTrue(sent.single().contentEquals(save(1)), "a save the user never saw was sent")
        assertEquals(GameState.HELD, look())
        // Going back to the earlier save keeps the one that is there now, though it was never shown.
        assertEquals(GameState.IN_SYNC, runner().restoreEarlier(key, saves).state)
        assertTrue(ledger.record(key)!!.versions.any { ledger.readVersion(key, it.hash).contentEquals(save(77)) })
    }

    @Test
    fun `the record survives a restart of the app`() {
        saved(save(1)); look()
        ledger = BackupLedger(kept, quietMillis = 60_000, clock = { now })
        // What was agreed is still known: progress made meanwhile goes up, and is not asked about as a first meeting would be.
        now += 600_000; saved(save(2, changeFrom = save(1))); assertEquals(GameState.SENT, look()); assertEquals(2, sent.size)
        now += 600_000; saved(save(99)); assertEquals(GameState.HELD, look())
    }

    @Test
    fun `the save file on the device is never changed`() {
        val file = saved(save(1)); val modified = file.lastModified()
        repeat(2) { look() }
        assertEquals(modified, file.lastModified())
        assertTrue(file.readBytes().contentEquals(save(1)))
    }
}
