package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
        assertEquals(listOf("Beetle PSX/Disc Game.ldci", "PPSSPP/PSP/SAVEDATA/X"), result.skipped)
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

class MatcherTest {
    @Test
    fun `a core that runs several systems matches each, whatever the server calls the system's folder`() {
        val roms = listOf(RemoteRom(1, "megadrive", "Sonic"), RemoteRom(2, "sms", "Sonic"), RemoteRom(3, "gamegear", "Columns"), RemoteRom(4, "snes", "Columns"))
        val matcher = Matcher(roms)
        fun save(folder: String, stem: String) = LocalSave(folder, stem, "$folder/$stem.srm", File("$folder/$stem.srm"))
        // One ROM of the name on a system the core runs, under a folder name that is not the usual one.
        assertEquals(3L, assertIs<MatchResult.Matched>(matcher.match(save("genesis plus gx", "Columns"))).rom.id)
        // Two ROMs of the name, both runnable by the core: nothing settles which.
        assertIs<MatchResult.Ambiguous>(matcher.match(save("Genesis Plus GX", "Sonic")))
        // A core that runs only one of them settles it.
        assertEquals(1L, assertIs<MatchResult.Matched>(matcher.match(save("BlastEm", "Sonic"))).rom.id)
        assertEquals(2L, assertIs<MatchResult.Matched>(matcher.match(save("Gearsystem", "Sonic"))).rom.id)
    }

    private val roms = listOf(
        RemoteRom(1, "gba", "Advance Game (USA)"),
        RemoteRom(2, "gba", "Fighter (USA)"),
        RemoteRom(3, "psx", "Fighter (USA)"),
        RemoteRom(4, "gbc", "Colour Game (USA)"),
    )
    private val matcher = Matcher(roms)

    private fun local(folder: String?, stem: String) = LocalSave(folder, stem, "$folder/$stem.srm", File("unused"))

    @Test
    fun `a unique name matches whatever the core`() {
        val result = matcher.match(local("mGBA", "Advance Game (USA)"))
        assertEquals(1, assertIs<MatchResult.Matched>(result).rom.id)
    }

    @Test
    fun `the game outranks the core`() {
        // mGBA lists gba first, but this game is a Game Boy Color one.
        assertEquals(4, assertIs<MatchResult.Matched>(matcher.match(local("mGBA", "Colour Game (USA)"))).rom.id)
    }

    @Test
    fun `a name shared by two systems is settled by what the core can run`() {
        assertEquals(3, assertIs<MatchResult.Matched>(matcher.match(local("Beetle PSX", "Fighter (USA)"))).rom.id)
        assertEquals(2, assertIs<MatchResult.Matched>(matcher.match(local("mGBA", "Fighter (USA)"))).rom.id)
    }

    @Test
    fun `a shared name with no helpful core is left undecided`() {
        assertEquals(2, assertIs<MatchResult.Ambiguous>(matcher.match(local(null, "Fighter (USA)"))).candidates.size)
        assertIs<MatchResult.Ambiguous>(matcher.match(local("Mystery Core", "Fighter (USA)")))
    }

    @Test
    fun `capitals and spacing do not prevent a match`() {
        assertIs<MatchResult.Matched>(matcher.match(local("mGBA", "advance game  (usa)")))
    }

    @Test
    fun `an unknown game is unmatched`() {
        assertIs<MatchResult.Unmatched>(matcher.match(local("mGBA", "Never Seen")))
    }
}

class BackupLedgerTest {
    private class Clock(var now: Long = 10_000_000)

    private fun ledger(dir: File, clock: Clock) = BackupLedger(dir, quietMillis = 60_000, clock = { clock.now })

    /** Writes a save whose last write was [ageMillis] ago. */
    private fun saveFile(root: File, data: ByteArray, clock: Clock, ageMillis: Long = 120_000): File =
        write(root, "mGBA/Game.srm", data).apply { setLastModified(clock.now - ageMillis) }

    private val key = "mGBA/Game.srm"

    @Test
    fun `a file still being written is left alone`() {
        val clock = Clock()
        val file = saveFile(tempDir(), save(1), clock, ageMillis = 5_000)
        assertEquals(Decision.Wait, ledger(tempDir(), clock).consider(key, file))
    }

    @Test
    fun `the first change after a rest is read in seconds, and a save written all the time is not read at every write`() {
        val clock = Clock(); val dir = tempDir()
        // Progress in a game changes part of its save, never all of it.
        fun later(turn: Int) = save(turn, changeFrom = save(1))
        val ledger = BackupLedger(tempDir(), quietMillis = 60_000, soonMillis = 4_000, clock = { clock.now })
        // Still being written a second ago: left alone, rested or not.
        assertEquals(Decision.Wait, ledger.consider(key, saveFile(dir, save(1), clock, ageMillis = 1_000)))
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(dir, save(1), clock, ageMillis = 5_000)))
        ledger.markUploaded(key, first.hash)
        // Written again every ten seconds: the long wait stands.
        repeat(6) { turn -> clock.now += 10_000; assertEquals(Decision.Wait, ledger.consider(key, saveFile(dir, later(2 + turn), clock, ageMillis = 5_000)), "read at write $turn") }
        // Left alone for a minute, it goes; and after a rest, in seconds again.
        val second = assertIs<Decision.Upload>(ledger.consider(key, saveFile(dir, later(7), clock, ageMillis = 60_000)))
        ledger.markUploaded(key, second.hash)
        clock.now += RESTED_MILLIS
        assertIs<Decision.Upload>(ledger.consider(key, saveFile(dir, later(8), clock, ageMillis = 5_000)))
    }

    @Test
    fun `when a save last synced is when it did, not when it was first seen`() {
        val clock = Clock(); val ledger = ledger(tempDir(), clock)
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(tempDir(), save(1), clock)))
        clock.now += 500_000; ledger.markUploaded(key, first.hash)
        assertEquals(clock.now, ledger.record(key)!!.syncedAtMillis)
        // Looked at again and found the same: nothing synced.
        val then = clock.now; clock.now += 500_000; ledger.markUploaded(key, first.hash)
        assertEquals(then, ledger.record(key)!!.syncedAtMillis)
    }

    @Test
    fun `a first save is uploaded and then not uploaded again`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val file = saveFile(tempDir(), save(1), clock)
        val upload = assertIs<Decision.Upload>(ledger.consider(key, file))
        ledger.markUploaded(key, upload.hash)
        assertEquals(Decision.Nothing, ledger.consider(key, file))
    }

    @Test
    fun `a first file with no data is ignored and not recorded`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val file = saveFile(tempDir(), ByteArray(4096) { 0xFF.toByte() }, clock)
        assertEquals(Decision.Nothing, ledger.consider(key, file))
        assertEquals(null, ledger.record(key))
    }

    @Test
    fun `a first save that is mostly filler is still uploaded`() {
        val clock = Clock()
        val sparse = ByteArray(131072).also { for (i in 0 until 150) it[i * 7] = 0x5A }
        assertIs<Decision.Upload>(ledger(tempDir(), clock).consider(key, saveFile(tempDir(), sparse, clock)))
    }

    @Test
    fun `a sparse save that is wiped is held`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val saves = tempDir()
        val sparse = ByteArray(131072).also { for (i in 0 until 150) it[i * 7] = 0x5A }
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(saves, sparse, clock)))
        ledger.markUploaded(key, first.hash)
        assertIs<Decision.Hold>(ledger.consider(key, saveFile(saves, ByteArray(131072), clock)))
    }

    @Test
    fun `normal progress is uploaded and every version is kept`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val saves = tempDir()
        val v1 = save(1)
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(saves, v1, clock)))
        ledger.markUploaded(key, first.hash)
        val v2 = save(2, changeFrom = v1)
        val second = assertIs<Decision.Upload>(ledger.consider(key, saveFile(saves, v2, clock)))
        ledger.markUploaded(key, second.hash)
        assertEquals(2, ledger.record(key)!!.versions.size)
        assertTrue(ledger.readVersion(key, first.hash).contentEquals(v1))
    }

    @Test
    fun `an accidental new game is held even though it is the newest file`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val saves = tempDir()
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(saves, save(1), clock)))
        ledger.markUploaded(key, first.hash)
        clock.now += 3_600_000
        val hold = assertIs<Decision.Hold>(ledger.consider(key, saveFile(saves, save(99), clock)))
        assertTrue(hold.reasons.single().contains("changed in one step"))
        assertEquals(first.hash, ledger.record(key)!!.uploadedHash)
        assertEquals(setOf(key), ledger.held().keys)
        // Seeing it again does not raise a second hold.
        assertEquals(Decision.Nothing, ledger.consider(key, saveFile(saves, save(99), clock)))
    }

    @Test
    fun `approving a held change uploads it and keeps the old version`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val saves = tempDir()
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(saves, save(1), clock)))
        ledger.markUploaded(key, first.hash)
        val hold = assertIs<Decision.Hold>(ledger.consider(key, saveFile(saves, save(99), clock)))
        assertEquals(hold.hash, ledger.approveHeld(key, hold.hash))
        ledger.markUploaded(key, hold.hash)
        assertEquals(hold.hash, ledger.record(key)!!.uploadedHash)
        assertTrue(ledger.held().isEmpty())
        assertTrue(ledger.readVersion(key, first.hash).contentEquals(save(1)))
    }

    @Test
    fun `declining a held change keeps the previous backup and is not asked again`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val saves = tempDir()
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(saves, save(1), clock)))
        ledger.markUploaded(key, first.hash)
        val hold = assertIs<Decision.Hold>(ledger.consider(key, saveFile(saves, save(99), clock)))
        assertTrue(ledger.declineHeld(key, hold.hash))
        assertEquals(first.hash, ledger.record(key)!!.uploadedHash)
        assertEquals(Decision.Nothing, ledger.consider(key, saveFile(saves, save(99), clock)))
        assertTrue(ledger.readVersion(key, hold.hash).contentEquals(save(99)))
    }

    @Test
    fun `a decision about a save that has since changed is not applied`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val saves = tempDir()
        val first = assertIs<Decision.Upload>(ledger.consider(key, saveFile(saves, save(1), clock)))
        ledger.markUploaded(key, first.hash)
        val seen = assertIs<Decision.Hold>(ledger.consider(key, saveFile(saves, save(99), clock)))
        assertIs<Decision.Hold>(ledger.consider(key, saveFile(saves, save(77), clock))) // changed while deciding
        assertNull(ledger.approveHeld(key, seen.hash))
        assertFalse(ledger.declineHeld(key, seen.hash))
    }

    @Test
    fun `the record survives a restart of the app`() {
        val clock = Clock()
        val dir = tempDir()
        val saves = tempDir()
        val first = ledger(dir, clock)
        val upload = assertIs<Decision.Upload>(first.consider(key, saveFile(saves, save(1), clock)))
        first.markUploaded(key, upload.hash)
        val second = ledger(dir, clock)
        assertEquals(upload.hash, second.record(key)!!.uploadedHash)
        assertEquals(Decision.Nothing, second.consider(key, saveFile(saves, save(1), clock)))
        assertEquals(4096, second.historyBytes())
    }

    @Test
    fun `the save file on the device is never changed`() {
        val clock = Clock()
        val ledger = ledger(tempDir(), clock)
        val file = saveFile(tempDir(), save(1), clock)
        val modified = file.lastModified()
        ledger.consider(key, file)
        assertEquals(modified, file.lastModified())
        assertTrue(file.readBytes().contentEquals(save(1)))
    }
}
