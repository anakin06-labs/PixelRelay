package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A game has one save in RetroArch, whichever core plays it, and it comes down where this device will open
 * it. Devices here differ the way real ones do: in which core plays a system, and in how saves are sorted.
 */
class OneSaveTest {
    private var now = 10_000_000L
    private val game = RemoteRom(1, "gba", "Game (USA)")
    private val other = RemoteRom(2, "gba", "Other (USA)")
    private val oasis = RemoteRom(3, "genesis", "Oasis (USA)")
    private val roms = listOf(game, other, oasis)

    private inner class Server : SaveServer {
        val versions = mutableMapOf<Long, MutableList<Pair<RemoteSave, ByteArray>>>()
        val filed = mutableMapOf<Long, String?>()
        private var nextId = 1L
        /** The server's own time for what is sent next, where a test is about time. */
        var at: String? = null
        override fun currentSaves(): Map<Long, RemoteSave> = versions.mapValues { it.value.last().first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            val save = RemoteSave(nextId++, rom.id, RommClient.md5(data), at ?: "t%06d".format(nextId), fileName, data.size.toLong(), null)
            versions.getOrPut(rom.id) { mutableListOf() } += save to data
            filed[save.id] = core
            return UploadResult.Stored(save.id)
        }
        override fun download(save: RemoteSave) = versions.getValue(save.romId).first { it.first.id == save.id }.second
        override fun folderOf(save: RemoteSave) = filed[save.id]
        fun now(rom: RemoteRom) = versions[rom.id]?.last()?.second
    }

    private inner class Device {
        val saves: File = Files.createTempDirectory("saves").toFile()
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        val played = mutableListOf<Played>()
        /** What RetroArch's settings say about sorting, for a device where they can be read. */
        var sorting: SaveSorting? = null
        /** The server's games, and which of them are on this device: null for all. */
        var games = roms
        var here: Set<Long>? = null
        /** Where each game's file is, for a device that keeps saves with the games. */
        var beside: Map<Long, GameAt>? = null
        fun runner() = SyncRunner(ledger, games, server, wanted = { rom -> here?.contains(rom.id) != false },
            playsFrom = RetroArchPlaces(saves, played.toList(), sorting, hereOf(games), beside = beside?.let { where -> { where[it.id] } }),
            choose = RetroArchChoice(played.toList(), beside?.let { { game: LocalGame -> game.path.split('/')[2] } }).let { choice -> { games, save -> choice(games, save) } })
        fun file(path: String) = File(saves, path)
        /** RetroArch runs a game with a core: it makes the core's folder, notes it in its list, and saves there. */
        fun play(rom: RemoteRom, core: String, data: ByteArray?) {
            val entry = Played(rom.nameNoExtension, rom.platform, core)
            played.remove(entry); played.add(0, entry)
            file(core).mkdirs()
            if (data != null) put("$core/${rom.nameNoExtension}.srm", data)
        }
        fun put(path: String, data: ByteArray) = file(path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - 120_000) }
        fun sync(): Map<String, GameStatus> {
            now += 300_000
            saves.walkTopDown().filter { it.isFile && it.lastModified() > now }.forEach { it.setLastModified(now - 120_000) }
            return runner().run(saves).associateBy { it.title }
        }
        fun state(rom: RemoteRom) = sync()[rom.nameNoExtension]?.state
    }

    private val server = Server()
    private val a = Device()
    private val b = Device()
    private fun v(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
    private fun further(from: ByteArray, step: Int = 1) = from.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + step).toByte() }

    @Test
    fun `a saves folder gone back to brings its old saves up to date, and only one never sent is asked about`() {
        a.play(game, "mGBA", v(1)); a.play(other, "mGBA", v(2)); a.sync(); b.played += a.played; b.sync()
        // Another folder for a while: both games go on, here and on the other device.
        val moved = further(v(1)); a.put("mGBA/Game (USA).srm", moved); a.sync()
        b.put("mGBA/Other (USA).srm", further(v(2))); b.sync(); val theirs = server.now(other)
        a.ledger.forgetServer(places = true)
        // The first folder again, with the files as they were left in it.
        a.put("mGBA/Game (USA).srm", v(1)); a.put("mGBA/Other (USA).srm", v(2)); val after = a.sync()
        assertEquals(setOf(GameState.RECEIVED), after.values.map { it.state }.toSet())
        assertContentEquals(moved, a.file("mGBA/Game (USA).srm").readBytes()); assertContentEquals(theirs, a.file("mGBA/Other (USA).srm").readBytes())
        // Played in the meantime and never sent: not the app's to choose.
        a.ledger.forgetServer(places = true); a.put("mGBA/Game (USA).srm", further(v(1), 9)); assertEquals(GameState.CONFLICT, a.state(game))
        assertContentEquals(moved, server.now(game))
        // Another server never agreed to any of it.
        a.put("mGBA/Other (USA).srm", v(2)); a.ledger.forgetServer(); assertEquals(GameState.CONFLICT, a.state(other))
    }

    @Test
    fun `a save missing where it is played is put back there, whatever old copies other cores' folders still have`() {
        a.play(game, "mGBA", v(1)); a.sync(); a.put("mGBA/Game (USA).srm", further(v(1))); a.sync()
        val server1 = server.now(game)
        a.put("gpSP/Game (USA).srm", v(1)); a.put("VBA-M/Game (USA).srm", v(7)); assertEquals(GameState.IN_SYNC, a.state(game))
        a.file("mGBA/Game (USA).srm").delete()
        assertEquals(GameState.RECEIVED, a.state(game))
        assertContentEquals(server1, a.file("mGBA/Game (USA).srm").readBytes()); assertContentEquals(server1, server.now(game))
        // The old copies are neither sent nor written.
        assertContentEquals(v(1), a.file("gpSP/Game (USA).srm").readBytes()); assertContentEquals(v(7), a.file("VBA-M/Game (USA).srm").readBytes())
        assertEquals(GameState.IN_SYNC, a.state(game))
        // Played in another core with something new in it, it goes on from there.
        a.file("VBA-M/Game (USA).srm").delete(); a.file("mGBA/Game (USA).srm").delete(); a.play(game, "gpSP", further(v(1), 2)); assertEquals(GameState.SENT, a.state(game))
    }

    @Test
    fun `an empty save that was deleted is not put back, and one with something in it is`() {
        for (nothing in listOf(ByteArray(0), ByteArray(512) { 0xFF.toByte() })) {
            val device = Device(); server.versions.clear(); val path = "mGBA/Game (USA).srm"
            // As an emulator makes it when a game is opened, and as another device may have left it on the server.
            device.play(game, "mGBA", nothing); device.sync(); if (game.id !in server.versions) { server.upload(game, "Game (USA).srm", nothing, "mGBA", false); device.sync() }
            device.file(path).delete(); repeat(2) { val now = device.sync()["Game (USA)"]?.state; assertTrue(now == null || now == GameState.EMPTY, "$now") }
            assertFalse(device.file(path).exists(), "a save with nothing in it was put back")
            // Saved in on another device: that one comes, and deleted it is put back.
            server.upload(game, "Game (USA).srm", v(4), "mGBA", false); device.sync(); assertContentEquals(v(4), device.file(path).readBytes())
            device.file(path).delete(); device.sync(); assertContentEquals(v(4), device.file(path).readBytes(), "a save was not put back")
        }
    }

    private val aladdins = listOf(RemoteRom(11, "snes", "Aladdin (USA)"), RemoteRom(12, "genesis", "Aladdin (USA)"))

    @Test
    fun `two games by one name on two systems keep a save each, and each arrives where it is told apart`() {
        for (device in listOf(a, b)) { device.games = aladdins; device.sorting = SaveSorting(byCore = true, byGamesFolder = false, besideGames = false) }
        a.play(aladdins[0], "Snes9x", v(1)); a.play(aladdins[1], "Genesis Plus GX", v(2)); a.sync()
        assertContentEquals(v(1), server.now(aladdins[0])); assertContentEquals(v(2), server.now(aladdins[1]))
        // The second device has played neither: the folders the saves came from tell them apart there too.
        b.sync(); assertContentEquals(v(1), b.file("Snes9x/Aladdin (USA).srm").readBytes()); assertContentEquals(v(2), b.file("Genesis Plus GX/Aladdin (USA).srm").readBytes())
        b.put("Snes9x/Aladdin (USA).srm", further(v(1))); b.sync(); a.sync()
        assertContentEquals(further(v(1)), a.file("Snes9x/Aladdin (USA).srm").readBytes()); assertContentEquals(v(2), a.file("Genesis Plus GX/Aladdin (USA).srm").readBytes())
    }

    @Test
    fun `of two games by one name in one folder without sorting, the one on this device has the save, and with both here none is guessed`() {
        for (device in listOf(a, b)) { device.games = aladdins; device.sorting = SaveSorting(byCore = false, byGamesFolder = false, besideGames = false) }
        a.here = setOf(12); a.put("Aladdin (USA).srm", v(3)); a.sync()
        assertContentEquals(v(3), server.now(aladdins[1])); assertNull(server.now(aladdins[0]))
        b.sync(); assertFalse(b.file("Aladdin (USA).srm").exists(), "RetroArch would open it for either")
        b.here = setOf(12); b.sync(); assertContentEquals(v(3), b.file("Aladdin (USA).srm").readBytes())
    }

    @Test
    fun `a save goes between a device that keeps saves with the games and one that does not, both ways`() {
        a.sorting = SaveSorting(byCore = true, byGamesFolder = false, besideGames = true); a.beside = mapOf(1L to GameAt("gba", "gba"), 3L to GameAt("genesis", "genesis"))
        b.sorting = SaveSorting(byCore = true, byGamesFolder = false, besideGames = false)
        a.played.add(0, Played("Game (USA)", "gba", "mGBA")); a.put("gba/mGBA/Game (USA).srm", v(1)); a.sync()
        assertEquals("mGBA", server.filed.values.single(), "where the games are on one device is nothing to another")
        b.sync(); assertContentEquals(v(1), b.file("mGBA/Game (USA).srm").readBytes())
        b.put("mGBA/Game (USA).srm", further(v(1))); b.sync(); a.sync()
        assertContentEquals(further(v(1)), a.file("gba/mGBA/Game (USA).srm").readBytes())
        // A game this device never played, of a system it never played.
        b.play(oasis, "Genesis Plus GX", v(4)); b.sync(); a.sync()
        assertContentEquals(v(4), a.file("genesis/Genesis Plus GX/Oasis (USA).srm").readBytes())
        assertFalse(a.file("Genesis Plus GX").exists() || a.file("genesis/Oasis (USA).srm").exists())
        // Two games by one name, told apart by where each is.
        a.games = aladdins; a.sorting = SaveSorting(byCore = false, byGamesFolder = false, besideGames = true); a.beside = mapOf(11L to GameAt("snes", "snes"), 12L to GameAt("genesis", "genesis"))
        a.put("snes/Aladdin (USA).srm", v(5)); a.put("genesis/Aladdin (USA).srm", v(6)); a.sync()
        assertContentEquals(v(5), server.now(aladdins[0])); assertContentEquals(v(6), server.now(aladdins[1]))
    }

    @Test
    fun `two cores on two devices play one save, and it goes back and forth between them`() {
        a.play(game, "mGBA", v(1)); assertEquals(GameState.SENT, a.state(game))
        b.play(other, "gpSP", v(9)); b.sync()
        assertContentEquals(v(1), b.file("gpSP/Game (USA).srm").readBytes())
        val v2 = further(v(1)); b.play(game, "gpSP", v2)
        assertEquals(GameState.SENT, b.state(game))
        assertEquals(GameState.RECEIVED, a.state(game))
        assertContentEquals(v2, a.file("mGBA/Game (USA).srm").readBytes())
        assertEquals(2, server.versions.getValue(1).size, "one save with two versions, not two saves")
    }

    @Test
    fun `a save that was downloaded is as old as it was on the server`() {
        server.at = "1970-01-01T02:00:00.123456+00:00"
        a.play(game, "mGBA", v(1)); a.sync()
        b.sync()
        val record = b.ledger.record(b.ledger.records().keys.single { it.startsWith("rom:1") })!!
        assertEquals(7_200_123, record.versions.single().seenAtMillis)
        // Played on here, it is as new as the playing.
        b.play(game, "mGBA", further(v(1))); b.sync()
        assertTrue(b.ledger.record(b.ledger.records().keys.single { it.startsWith("rom:1") })!!.versions.last().seenAtMillis > 10_000_000)
    }

    @Test
    fun `a save arrives in the folder RetroArch played that game from here`() {
        a.play(game, "mGBA", v(1)); a.sync()
        // It was opened here once, and nothing was saved. The system's other game is played with another core.
        b.play(game, "gpSP", null); b.play(other, "VBA-M", v(9))
        assertEquals(GameState.RECEIVED, b.state(game))
        assertContentEquals(v(1), b.file("gpSP/Game (USA).srm").readBytes())
        assertFalse(b.file("mGBA").exists())
    }

    @Test
    fun `a save for a game not played here arrives in the folder used for its system`() {
        a.play(game, "mGBA", v(1)); a.play(oasis, "PicoDrive", v(2)); a.sync()
        b.play(other, "gpSP", v(9))
        b.sync()
        assertTrue(b.file("gpSP/Game (USA).srm").isFile)
        // Nothing of that system was ever played here: it comes down where it went up.
        assertTrue(b.file("PicoDrive/Oasis (USA).srm").isFile)
    }

    @Test
    fun `with nothing in RetroArch's list, a save comes down where it went up`() {
        a.play(game, "mGBA", v(1)); a.put("Other (USA).srm", v(2)); a.sync()
        b.sync()
        assertContentEquals(v(1), b.file("mGBA/Game (USA).srm").readBytes())
        assertContentEquals(v(2), b.file("Other (USA).srm").readBytes())
    }

    @Test
    fun `a save already here is copied to the folder the game is now played from, and the old file stays`() {
        a.play(game, "mGBA", v(1)); a.play(other, "mGBA", v(2)); a.sync(); b.sync()
        assertTrue(b.file("mGBA/Game (USA).srm").isFile)
        // The first game of the system is started here, with another core. Nothing is saved yet.
        b.play(game, "gpSP", null)
        val states = b.sync()
        assertContentEquals(v(1), b.file("gpSP/Game (USA).srm").readBytes())
        assertContentEquals(v(2), b.file("gpSP/Other (USA).srm").readBytes(), "the system's other games follow, before they are opened")
        assertContentEquals(v(1), b.file("mGBA/Game (USA).srm").readBytes())
        assertTrue(states.values.none { it.needsUser })
        assertEquals("gpSP/Game (USA).srm", states.getValue("Game (USA)").path)
        assertEquals(1, server.versions.getValue(1).size)
    }

    @Test
    fun `a save started over in another core's folder is asked about, and neither is lost`() {
        a.play(game, "mGBA", v(1)); a.sync(); b.sync()
        b.play(game, "gpSP", v(50))
        assertEquals(GameState.CONFLICT, b.state(game))
        assertContentEquals(v(1), server.now(game))
        // Played further before it is answered: still asked, never sent by itself.
        b.play(game, "gpSP", further(v(50)))
        assertEquals(GameState.CONFLICT, b.state(game))
        assertEquals(GameState.RECEIVED, b.runner().takeTheirs("rom:1", b.saves).state)
        assertContentEquals(v(1), b.file("gpSP/Game (USA).srm").readBytes())
        val kept = b.ledger.record("rom:1")!!.versions.map { b.ledger.readVersion("rom:1", it.hash) }
        assertTrue(kept.any { it.contentEquals(further(v(50))) })
        assertEquals(GameState.IN_SYNC, b.state(game))
    }

    @Test
    fun `an old copy left in the folder of a core used before is brought up to date when it is played again`() {
        a.play(game, "mGBA", v(1)); a.sync()
        a.play(game, "gpSP", null); a.sync()
        val v2 = further(v(1)); a.play(game, "gpSP", v2); assertEquals(GameState.SENT, a.state(game))
        // Back to the first core: its folder still holds the old save.
        a.play(game, "mGBA", null)
        val state = a.state(game)
        assertTrue(state == GameState.IN_SYNC, "$state")
        assertContentEquals(v2, a.file("mGBA/Game (USA).srm").readBytes())
        assertContentEquals(v2, server.now(game))
    }

    @Test
    fun `a copy the user made beside the save is never sent and never written`() {
        a.play(game, "mGBA", v(1)); a.sync()
        a.put("mGBA backup/Game (USA).srm", v(77))
        val states = a.sync()
        assertEquals(1, states.size, "the copy is not a second save")
        assertEquals(1, server.versions.getValue(1).size)
        val v2 = further(v(1)); a.play(game, "mGBA", v2); a.sync()
        b.play(game, "gpSP", null); b.sync(); b.play(game, "gpSP", further(v2, 2)); b.sync(); a.sync()
        assertContentEquals(further(v2, 2), a.file("mGBA/Game (USA).srm").readBytes())
        assertContentEquals(v(77), a.file("mGBA backup/Game (USA).srm").readBytes())
    }

    @Test
    fun `what earlier versions kept by folder is carried over with its history`() {
        val bytes = v(1); a.play(game, "mGBA", bytes)
        // The record an earlier version left: filed by game and folder, agreed with the server under that name.
        val hash = a.ledger.addVersion("rom:1@mGBA", v(40)).let { a.ledger.addVersion("rom:1@mGBA", bytes) }
        a.ledger.markUploaded("rom:1@mGBA", hash)
        a.ledger.edit("rom:1@mGBA") { it.syncedMd5 = RommClient.md5(bytes); it.sourcePath = "mGBA/Game (USA).srm" }
        assertEquals(GameState.SENT, a.state(game))
        assertNull(a.ledger.record("rom:1@mGBA"))
        assertEquals(2, assertNotNull(a.ledger.record("rom:1")).versions.size)
        assertEquals(GameState.IN_SYNC, a.state(game))
    }

    @Test
    fun `every send of a game's save is filed under one name on the server, whichever core played it`() {
        a.play(game, "mGBA", v(1)); a.sync()
        b.play(game, "gpSP", null); b.sync()
        b.play(game, "gpSP", further(v(1))); assertEquals(GameState.SENT, b.state(game))
        a.sync(); a.play(game, "mGBA", further(v(1), 2)); a.sync()
        assertEquals(setOf<String?>("mGBA"), server.filed.values.toSet())
    }

    @Test
    fun `a folder this app made for a download does not make it look as if saves are sorted here`() {
        a.play(game, "mGBA", v(1)); a.sync()
        b.sync()
        assertTrue(b.file("mGBA/Game (USA).srm").isFile)
        // This device keeps every save at the top: its RetroArch never looks in that folder, and starts over.
        b.played.add(Played("Game (USA)", "gba", "mGBA")); b.put("Game (USA).srm", v(50))
        assertEquals(GameState.CONFLICT, b.state(game))
        assertEquals(GameState.RECEIVED, b.runner().takeTheirs("rom:1", b.saves).state)
        assertContentEquals(v(1), b.file("Game (USA).srm").readBytes())
        // With its settings at hand it is known beforehand, and nothing is started over.
        val c = Device(); c.sorting = SaveSorting(byCore = false, byGamesFolder = false, besideGames = false)
        c.played.add(Played("Game (USA)", "gba", "mGBA"))
        c.sync()
        assertContentEquals(v(1), c.file("Game (USA).srm").readBytes())
    }

    @Test
    fun `saves sorted by both games folder and core come down in both`() {
        a.put("gba/mGBA/Game (USA).srm", v(1)); a.sync()
        assertEquals("gba/mGBA", server.filed.values.single())
        b.sync()
        assertTrue(b.file("gba/mGBA/Game (USA).srm").isFile)
    }
}

/** RetroArch's own two files, as they are and as they might be. */
class RetroArchFilesTest {
    private fun entry(path: String, core: String) = "{\"path\":\"$path\",\"label\":\"\",\"core_path\":\"/data/x.so\",\"core_name\":\"$core\",\"crc32\":\"DETECT\",\"db_name\":\"\"}"
    private fun list(vararg entries: String) = "{\"version\":\"1.5\",\"items\":[${entries.joinToString(",")}]}"
    private val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "gba", "Other (USA)"), RemoteRom(3, "genesis", "Oasis (USA)"), RemoteRom(4, "gb", "Game (USA)"))
    private fun root(vararg folders: String) = Files.createTempDirectory("saves").toFile().also { top -> folders.forEach { File(top, it).mkdirs() } }
    @Test
    fun `a line of RetroArch's list is about the file at its path, and is told by its name only while that file is not here`() {
        val gb = RemoteRom(21, "gb", "Tetris"); val gba = RemoteRom(22, "gba", "Tetris"); val moved = RemoteRom(23, "gba", "Moved")
        val files = mapOf("/storage/emulated/0/ROMs/gb/Tetris.gb" to "gb", "/storage/emulated/0/ROMs/gba/Tetris.gba" to "gba", "/storage/1A2B-3C4D/ROMs/gba/Moved.gba" to "gba")
        fun at(rom: RemoteRom) = files.keys.first { "/${rom.platform}/${rom.nameNoExtension}." in it }
        fun list(vararg paths: String) = RetroArchFiles.played("{\"items\":[" + paths.joinToString(",") { "{\"path\":\"$it\",\"core_name\":\"System (mGBA)\"}" } + "]}")
        val root = Files.createTempDirectory("places").toFile()
        fun place(rom: RemoteRom, vararg paths: String) = RetroArchPlaces(root, list(*paths), SaveSorting(byCore = false, byGamesFolder = true, besideGames = false), files.map { File(it.key).nameWithoutExtension to it.value }, files = files).game(rom, rom.nameNoExtension, at(rom))
        // Written with another of Android's names for the same storage, and in other letters.
        val both = arrayOf("/sdcard/roms/gba/Tetris.gba", "/storage/emulated/0/ROMs/gb/Tetris.gb")
        for (order in listOf(both, both.reversedArray())) { assertEquals(listOf("gb"), place(gb, *order)); assertEquals(listOf("gba"), place(gba, *order)) }
        // Only the other of that name was played: nothing is known of this one.
        assertEquals(emptyList(), place(gb, both[0]))
        // The file was moved since: its name still leads to it. Of two games of a name the folder says which, and without that nothing does.
        assertEquals(listOf("gba"), place(moved, "/storage/emulated/0/Old/gba/Moved.gba")); assertEquals(listOf("gb"), place(gb, "/old/gb/Tetris.gb")); assertEquals(emptyList(), place(gb, "/old/games/Tetris.gb"))
        // Of the two, the one the line has is the one a save under the core's name is of.
        val games = listOf("gb/Tetris.gb" to "gb", "gba/Tetris.gba" to "gba").map { (path, system) -> LocalGame(system = system, fileName = File(path).name, path = "/storage/emulated/0/ROMs/$path", sizeBytes = 64) }
        val choice = RetroArchChoice(list(*both)); val save = LocalSave("mGBA", "Tetris", "mGBA/Tetris.srm", File(root, "mGBA/Tetris.srm"))
        assertEquals("gba", choice(games, save)?.system)
    }

    private fun places(root: File, text: String, sorting: SaveSorting? = null) = RetroArchPlaces(root, RetroArchFiles.played(text), sorting, hereOf(roms))

    @Test
    fun `RetroArch's list is read newest first, by game and by system`() {
        val text = list(
            entry("/storage/X/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (gpSP)"),
            entry("/storage/X/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (mGBA)"),
            entry("/storage/X/ROMs/genesis/Oasis (USA).zip#Oasis (USA).md", "Sega - MS/GG/MD/CD (Genesis Plus GX)"),
        )
        assertEquals(listOf("gpSP", "mGBA", "Genesis Plus GX"), RetroArchFiles.played(text).map { it.core })
        val here = places(root("gpSP", "mGBA", "Genesis Plus GX"), text)
        assertEquals(listOf("gpSP"), here.game(roms[0], roms[0].nameNoExtension))
        assertEquals(emptyList(), here.game(roms[1], roms[1].nameNoExtension))
        assertEquals("gpSP", here.system(roms[1]))
        assertEquals(listOf("Genesis Plus GX"), here.game(roms[2], roms[2].nameNoExtension))
        assertNull(here.system(roms[3]), "a core's game of the same name on another system says nothing about this one: gpSP runs no Game Boy games")
    }

    @Test
    fun `the name of the game's file on this device counts, and what the server calls it does not`() {
        val text = list(entry("/ROMs/gba/my game.gba", "Nintendo - Game Boy Advance (mGBA)"))
        assertEquals(listOf("mGBA"), places(root("mGBA"), text).game(roms[0], "my game"))
        assertEquals(emptyList(), places(root("mGBA"), text).game(RemoteRom(9, "gba", "my game"), "another name"))
        assertEquals(emptyList(), places(root("mGBA"), text).game(RemoteRom(9, "gba", "my game"), null))
    }

    @Test
    fun `a folder in RetroArch's list that is not here is not used`() {
        val text = list(entry("/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (mGBA)"))
        assertEquals(emptyList(), places(root("Snes9x"), text).game(roms[0], roms[0].nameNoExtension))
        assertEquals(listOf("MGBA"), places(root("MGBA"), text).game(roms[0], roms[0].nameNoExtension), "another spelling of the folder is that folder")
    }

    @Test
    fun `how RetroArch sorts saves decides the folder when its settings can be read`() {
        val text = list(entry("/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (mGBA)"))
        val here = root("mGBA", "gba/mGBA")
        fun with(core: String, games: String, beside: String = "false") = places(here, text,
            RetroArchFiles.sorting("x = \"y\"\nsort_savefiles_enable = \"$core\"\nsort_savefiles_by_content_enable = \"$games\"\nsavefiles_in_content_dir = \"$beside\"\n")).game(roms[0], roms[0].nameNoExtension).singleOrNull()
        assertEquals("mGBA", with("true", "false"))
        assertEquals("gba", with("false", "true"))
        assertEquals("gba/mGBA", with("true", "true"))
        assertEquals("", with("false", "false"), "not sorted at all: the top, whatever folders an earlier setting left")
        assertNull(with("true", "false", beside = "true"), "saves kept beside the games are not in this folder at all")
        assertNull(RetroArchFiles.sorting("video_driver = \"gl\""), "settings that do not say are not settings")
    }

    @Test
    fun `kept with the games, saves are sorted from each game's own folder as RetroArch sorts them anywhere`() {
        // As RetroArch 1.22.2 was seen to do it, for each way of sorting.
        val here = root("gba", "snes"); val gba = roms[0]
        val where = mapOf(gba.id to GameAt("gba", "gba"))
        fun with(core: Boolean, games: Boolean, text: String, at: Map<Long, GameAt> = where) = RetroArchPlaces(here, RetroArchFiles.played(text), SaveSorting(core, games, besideGames = true), hereOf(roms), beside = { at[it.id] })
        val played = list(entry("/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (mGBA)")); val never = "{}"
        assertEquals(listOf("gba/mGBA"), with(true, false, played).game(gba, gba.nameNoExtension))
        assertEquals(listOf("gba/gba"), with(false, true, played).game(gba, gba.nameNoExtension))
        assertEquals(listOf("gba/gba/mGBA"), with(true, true, played).game(gba, gba.nameNoExtension))
        assertEquals(listOf("gba"), with(false, false, never).game(gba, gba.nameNoExtension))
        // On a second card, and in a folder that was linked by itself.
        assertEquals(listOf("~2/gba/mGBA"), with(true, false, played, mapOf(gba.id to GameAt("~2/gba", "gba"))).game(gba, gba.nameNoExtension))
        assertEquals(listOf("mine/mGBA"), with(true, true, played, mapOf(gba.id to GameAt("", "mine"))).game(gba, gba.nameNoExtension))
        // Another game of the system was played: that core is the one. None was: the core the save was played with elsewhere.
        val another = list(entry("/ROMs/gba/Other (USA).zip", "Nintendo - Game Boy Advance (mGBA)"))
        assertEquals("gba/mGBA", with(true, false, another).system(gba))
        assertNull(with(true, false, never).system(gba))
        assertEquals("gba/gpSP", with(true, false, never).unplayed(gba, "gpSP")); assertEquals("gba/gba/gpSP", with(true, true, never).unplayed(gba, "gba/gpSP"))
        assertNull(with(true, false, never).unplayed(gba, "Snes9x"), "a core that cannot play it says nothing")
        assertEquals("mGBA", with(true, false, played).plain(gba, "gba/mGBA")); assertEquals("", with(false, false, played).plain(gba, "gba"))
        // A game that is not here has no folder.
        assertEquals(emptyList(), with(true, false, played, emptyMap()).game(gba, gba.nameNoExtension))
    }

    @Test
    fun `the folders RetroArch saves to are read from its settings, and nothing is made up`() {
        fun read(vararg lines: String) = RetroArchFiles.folders(lines.joinToString("\n"))
        assertEquals(SaveFolders("/storage/emulated/0/RetroArch/saves", "/storage/1234-ABCD/My states"),
            read("# savefile_directory = \"/no\"", "savefile_directory = \"/storage/emulated/0/RetroArch/saves/\"", "savestate_directory = \"/storage/1234-ABCD/My states\""))
        assertEquals(SaveFolders(null, "/b", besideGames = true), read("savefile_directory = \"/a\"", "savefiles_in_content_dir = \"true\"", "savestate_directory = \"/b\""), "saves beside the games are in no one folder")
        assertEquals(SaveFolders("/a", null, statesBeside = true), read("savefile_directory = \"/a\"", "savestates_in_content_dir = \"true\"", "savestate_directory = \"/b\""))
        for (none in listOf("\"default\"", "\"\"", "\":/saves\"", "\"/cut short")) assertEquals(SaveFolders(null, null), read("savefile_directory = $none"), none)
        // The states' folder is spoken of and not named: that is said, and is another thing than settings with no such line.
        assertEquals(SaveFolders("/a", null, statesUnnamed = true), read("savefile_directory = \"/a\"", "savestate_directory = \"default\""))
    }

    @Test
    fun `a damaged or strange list says nothing`() {
        for (text in listOf("", "not json", "{", "[]", "{\"items\":5}", "{\"items\":[5,null,{\"path\":7}]}", list(entry("", "")), list(entry("/a/Game (USA).zip", "DETECT")), list(entry("/a/Game (USA).zip", "X (../../etc)"))))
            assertEquals(emptyList(), places(root("mGBA"), text).game(roms[0], roms[0].nameNoExtension), text)
    }
}
