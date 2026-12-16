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
        override fun deleteAll(romId: Long) { versions.remove(romId) }
        override fun folderOf(save: RemoteSave) = filed[save.id]
        fun now(rom: RemoteRom) = versions[rom.id]?.last()?.second
    }

    private inner class Device {
        val saves: File = Files.createTempDirectory("saves").toFile()
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        val played = mutableListOf<Played>()
        /** What RetroArch's settings say about sorting, for a device where they can be read. */
        var sorting: SaveSorting? = null
        fun runner() = SyncRunner(ledger, roms, server, playsFrom = RetroArchPlaces(saves, played.toList(), sorting, roms))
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
    private fun places(root: File, text: String, sorting: SaveSorting? = null) = RetroArchPlaces(root, RetroArchFiles.played(text), sorting, roms)

    @Test
    fun `RetroArch's list is read newest first, by game and by system`() {
        val text = list(
            entry("/storage/X/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (gpSP)"),
            entry("/storage/X/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (mGBA)"),
            entry("/storage/X/ROMs/genesis/Oasis (USA).zip#Oasis (USA).md", "Sega - MS/GG/MD/CD (Genesis Plus GX)"),
        )
        assertEquals(listOf("gpSP", "mGBA", "Genesis Plus GX"), RetroArchFiles.played(text).map { it.core })
        val here = places(root("gpSP", "mGBA", "Genesis Plus GX"), text)
        assertEquals(listOf("gpSP"), here.game(roms[0], null))
        assertEquals(emptyList(), here.game(roms[1], null))
        assertEquals("gpSP", here.system(roms[1]))
        assertEquals(listOf("Genesis Plus GX"), here.game(roms[2], null))
        assertNull(here.system(roms[3]), "a core's game of the same name on another system says nothing about this one: gpSP runs no Game Boy games")
    }

    @Test
    fun `the name of the game's file on this device counts as well as the server's`() {
        val text = list(entry("/ROMs/gba/my game.gba", "Nintendo - Game Boy Advance (mGBA)"))
        assertEquals(listOf("mGBA"), places(root("mGBA"), text).game(roms[0], "my game"))
    }

    @Test
    fun `a folder in RetroArch's list that is not here is not used`() {
        val text = list(entry("/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (mGBA)"))
        assertEquals(emptyList(), places(root("Snes9x"), text).game(roms[0], null))
        assertEquals(listOf("MGBA"), places(root("MGBA"), text).game(roms[0], null), "another spelling of the folder is that folder")
    }

    @Test
    fun `how RetroArch sorts saves decides the folder when its settings can be read`() {
        val text = list(entry("/ROMs/gba/Game (USA).zip", "Nintendo - Game Boy Advance (mGBA)"))
        val here = root("mGBA", "gba/mGBA")
        fun with(core: String, games: String, beside: String = "false") = places(here, text,
            RetroArchFiles.sorting("x = \"y\"\nsort_savefiles_enable = \"$core\"\nsort_savefiles_by_content_enable = \"$games\"\nsavefiles_in_content_dir = \"$beside\"\n")).game(roms[0], null).singleOrNull()
        assertEquals("mGBA", with("true", "false"))
        assertEquals("gba", with("false", "true"))
        assertEquals("gba/mGBA", with("true", "true"))
        assertEquals("", with("false", "false"), "not sorted at all: the top, whatever folders an earlier setting left")
        assertNull(with("true", "false", beside = "true"), "saves kept beside the games are not in this folder at all")
        assertNull(RetroArchFiles.sorting("video_driver = \"gl\""), "settings that do not say are not settings")
    }

    @Test
    fun `the folders RetroArch saves to are read from its settings, and nothing is made up`() {
        fun read(vararg lines: String) = RetroArchFiles.folders(lines.joinToString("\n"))
        assertEquals(SaveFolders("/storage/emulated/0/RetroArch/saves", "/storage/1234-ABCD/My states"),
            read("# savefile_directory = \"/no\"", "savefile_directory = \"/storage/emulated/0/RetroArch/saves/\"", "savestate_directory = \"/storage/1234-ABCD/My states\""))
        assertEquals(SaveFolders(null, "/b"), read("savefile_directory = \"/a\"", "savefiles_in_content_dir = \"true\"", "savestate_directory = \"/b\""), "saves beside the games are in no one folder")
        assertEquals(SaveFolders("/a", null), read("savefile_directory = \"/a\"", "savestates_in_content_dir = \"true\"", "savestate_directory = \"/b\""))
        for (none in listOf("\"default\"", "\"\"", "\":/saves\"", "\"/cut short")) assertEquals(SaveFolders(null, null), read("savefile_directory = $none"), none)
    }

    @Test
    fun `a damaged or strange list says nothing`() {
        for (text in listOf("", "not json", "{", "[]", "{\"items\":5}", "{\"items\":[5,null,{\"path\":7}]}", list(entry("", "")), list(entry("/a/Game (USA).zip", "DETECT")), list(entry("/a/Game (USA).zip", "X (../../etc)"))))
            assertEquals(emptyList(), places(root("mGBA"), text).game(roms[0], null), text)
    }
}
