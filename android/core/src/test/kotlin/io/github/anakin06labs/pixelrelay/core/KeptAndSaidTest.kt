package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The parts of the engine the other tests pass by: what is kept on the device between looks, the list of what the app did,
 * the lines of saves on the server as a device sees them, what an error is called, and the trees of saves that lie beside
 * the games or in a folder picked for one game.
 */
class KeptAndSaidTest {
    private fun folder(): File = Files.createTempDirectory("kept").toFile()

    // ---- what is kept between looks ----

    @Test
    fun `the server's lists kept on the device come back as they were written, and a list that is missing or damaged is none`() {
        val at = folder()
        val roms = listOf(RemoteRom(1, "gba", "Game (USA)", "Game (USA).gba", 64, "ab12", "roms/1/cover.png", true), RemoteRom(2, "psx", "Folder Game", "Folder Game", singleFile = false))
        val file = File(at, "deeper/roms.json")
        assertNull(RomCache.read(file))
        RomCache.write(file, roms)
        assertEquals(roms, RomCache.read(file))
        // Written again, the newer list is the one there, and nothing half-written is left beside it.
        RomCache.write(file, roms.take(1))
        assertEquals(roms.take(1), RomCache.read(file)); assertEquals(listOf("roms.json"), file.parentFile.list()!!.toList())
        file.writeText("[{\"id\":1,\"platf"); assertNull(RomCache.read(file))
        file.writeText(""); assertNull(RomCache.read(file))

        val cards = listOf(CardGame(roms[0], "BASLUS-00001", 77), CardGame(roms[1], "BASLUS-00002", 78))
        val cardFile = File(at, "cards/cards.json")
        assertNull(CardGameCache.read(cardFile))
        CardGameCache.write(cardFile, cards)
        assertEquals(cards, CardGameCache.read(cardFile)); assertEquals(listOf("cards.json"), cardFile.parentFile.list()!!.toList())
        cardFile.writeText("not a list"); assertNull(CardGameCache.read(cardFile))
    }

    @Test
    fun `what the last look found is shown again after a restart, and a file from a newer version of the app is still read`() {
        val at = folder()
        val statuses = listOf(
            GameStatus("rom:1", "Game (USA)", "gba", "mGBA/Game (USA).srm", GameState.IN_SYNC, "Up to date.", source = null, seen = true, game = "/games/gba/Game (USA).gba"),
            GameStatus("rom:2@dolphin", "Other", null, null, GameState.WAITING_FOR_SERVER, "It will be put back.", source = "dolphin"),
        )
        val file = File(at, "new/statuses.json")
        assertTrue(StatusCache.read(file).isEmpty())
        StatusCache.write(file, statuses)
        assertEquals(statuses, StatusCache.read(file)); assertEquals(listOf("statuses.json"), file.parentFile.list()!!.toList())
        // A part this version does not know is passed over; the rest is read.
        file.writeText(file.readText().replace("\"title\"", "\"added_later\":[1,2],\"title\""))
        assertEquals(statuses, StatusCache.read(file))
        file.writeText("{"); assertTrue(StatusCache.read(file).isEmpty())

        val states = listOf(
            StateStatus(1, "Game (USA)", "gba", "state1", "mGBA/Game (USA).state1", StateOutcome.SENT, "Sent.", 900, 1_700_000_000_000, onServer = true, source = null, game = "/games/gba/Game (USA).gba"),
            StateStatus(null, "Unknown", null, "auto", null, StateOutcome.LOCAL_ONLY, "Its game is not on the server.", 0, 0, onServer = false, source = "ppsspp"),
        )
        val stateFile = File(at, "states.json")
        assertTrue(StateCache.read(stateFile).isEmpty())
        StateCache.write(stateFile, states)
        assertEquals(states, StateCache.read(stateFile))
        stateFile.writeText(stateFile.readText().replace("\"slot\"", "\"added_later\":true,\"slot\""))
        assertEquals(states, StateCache.read(stateFile))
        stateFile.writeText("[1,2"); assertTrue(StateCache.read(stateFile).isEmpty())
    }

    @Test
    fun `the list of what the app did is read newest first, keeps only its last lines, and a line that cannot be written stops nothing`() {
        var now = 1_000L
        val file = File(folder(), "made/activity.log")
        val log = ActivityLog(file, maxLines = 3) { now }
        assertTrue(log.entries().isEmpty())
        for (said in listOf("first", "second", "third on\ntwo lines", "fourth", "fifth\twith a tab")) { log.add(said); now += 10 }
        assertEquals(listOf(1_040L to "fifth with a tab", 1_030L to "fourth", 1_020L to "third on two lines"), log.entries())
        assertEquals(3, file.readLines().size)
        // What an event is about stands on its line, apart from what was said.
        log.add("sixth", "5|retroarch|ab"); assertEquals(ActivityLog.Record(1_050L, "sixth", "5|retroarch|ab"), log.records().first()); assertEquals(3, file.readLines().size); assertNull(log.records()[1].about)
        assertEquals(listOf("activity.log"), file.parentFile.list()!!.toList())
        // Lines that are no entries, as from a file damaged or written by hand, are passed over.
        file.appendText("no tab in this one\nnot-a-time\tsaid\n\n")
        assertEquals(3, log.entries().size)
        // Where nothing can be written, nothing is, and nothing is thrown.
        val blocked = File(folder(), "a file").apply { writeText("x") }
        val nowhere = ActivityLog(File(blocked, "activity.log"))
        nowhere.add("lost"); assertTrue(nowhere.entries().isEmpty())
    }

    // ---- the lines of saves on the server, as a device sees them ----

    private fun save(id: Long, rom: Long, hash: String, at: String, slot: String, more: String = "") =
        """{"id":$id,"rom_id":$rom,"slot":"$slot","content_hash":"$hash","updated_at":"$at","file_name":"Game.srm","file_size_bytes":8$more}"""

    @Test
    fun `one emulator's line of saves is asked and written as this device, and a pin is noted only when one was made`() {
        val pins = mutableListOf<Pin>()
        StandInServer { asked ->
            when {
                asked.method == "POST" && asked.path.startsWith("/api/saves?") -> says(201, """{"id":40}""")
                asked.method == "POST" -> says(200, "{}")
                asked.method == "PATCH" -> says(200, "{}")
                asked.path.startsWith("/api/saves/") -> StandInAnswer(200, byteArrayOf(1, 2, 3))
                asked.path.startsWith("/api/snapshots") -> says(200, """[{"id":71,"save":{"id":1}}]""")
                else -> says(200, "[" + save(1, 9, "aa", "2026-01-01T10:00:00Z", "dolphin", ""","channel_id":"ch-1"""") + "," + save(2, 9, "bb", "2026-01-02T10:00:00Z", "autosave") + "]")
            }
        }.use { server ->
            val line = RommSaves(server.direct().inSlot("dolphin"), "dev 1") { pins += it }
            assertEquals(setOf(1L), line.currentSaves().values.map { it.id }.toSet())
            assertEquals(UploadResult.Stored(40), line.upload(RemoteRom(9, "gc", "Game"), "Game.gci", byteArrayOf(7), "Dolphin", overwrite = false))
            assertTrue(server.lines.last().let { "slot=dolphin" in it && "device_id=dev%201" in it && "core=Dolphin" in it && "overwrite" !in it }, server.lines.last())
            line.upload(RemoteRom(9, "gc", "Game"), "Game.gci", byteArrayOf(7), null, overwrite = true)
            assertTrue("overwrite=true" in server.lines.last())
            val current = line.currentSaves().getValue(9)
            assertContentEquals(byteArrayOf(1, 2, 3), line.download(current)); assertEquals("GET /api/saves/1/content?device_id=dev%201", server.lines.last())
            line.holds(current)
            assertEquals("POST /api/saves/1/downloaded", server.lines.last()); assertEquals("""{"device_id":"dev 1","content_hash":"aa"}""", server.asked.last().text)
            // The version that holds the save is pinned and noted, to be let go of later; a save with no place in a history is not.
            line.pin(9, 1); assertEquals(listOf(Pin("ch-1", 71)), pins)
            line.pin(9, 2); line.pin(9, 99); assertEquals(1, pins.size)
            // A device the server has no number for says nothing of what it holds.
            val before = server.asked.size
            RommSaves(server.direct(), null).holds(current)
            assertEquals(before, server.asked.size)
            assertContentEquals(byteArrayOf(1, 2, 3), RommSaves(server.direct(), null).download(current)); assertEquals("GET /api/saves/1/content", server.lines.last())
        }
    }

    @Test
    fun `RetroArch's save of a game is the newest in any of its folders' lines, and each save says which folder it came from`() {
        val list = listOf(
            save(1, 9, "aa", "2026-01-01T10:00:00Z", "pixelrelay@mGBA"), save(2, 9, "bb", "2026-01-03T10:00:00Z", "pixelrelay@gpSP"),
            save(3, 8, "cc", "2026-01-02T10:00:00Z", "pixelrelay@"), save(4, 7, "dd", "2026-01-09T10:00:00Z", "autosave"), save(5, 9, "ee", "2026-01-09T10:00:00Z", "dolphin"),
            save(6, 8, "ff", "2026-01-02T10:00:00Z", "pixelrelay@Snes9x"),
        ).joinToString(",")
        StandInServer { says(200, "[$list]") }.use { server ->
            val line = RetroArchSaves(server.direct(), "dev-1")
            val current = line.currentSaves()
            // Another emulator's line and another app's are not RetroArch's. Of two taken in the same second, the later one.
            assertEquals(mapOf(9L to 2L, 8L to 6L), current.mapValues { it.value.id })
            assertEquals("gpSP", line.folderOf(current.getValue(9))); assertEquals("Snes9x", line.folderOf(current.getValue(8)))
            // A save sent from the top of the saves folder came from no folder.
            assertNull(line.folderOf(RemoteSave(3, 8, "cc", "", "Game.srm", 8, null)))
            // Of a save that was in no list the server gave, nothing is made up.
            assertEquals("the server does not say which folder the save came from", assertFailsWith<RommException> { line.folderOf(RemoteSave(99, 9, "zz", "", "Game.srm", 8, null)) }.message)
            assertEquals("pixelrelay@gpSP", line.slotOf(9)); assertNull(line.slotOf(7)); assertNull(line.slotOf(1))
        }
    }

    @Test
    fun `RetroArch's save goes to the line of the folder it was made in, and a first save is not sent beside another device's`() {
        val mine = byteArrayOf(1, 2, 3)
        var theirs = "[]"
        StandInServer { asked ->
            when {
                asked.method == "POST" && asked.path.startsWith("/api/saves?") -> says(201, """{"id":40}""")
                asked.method == "POST" -> says(200, "{}")
                asked.path == "/api/saves" -> says(200, "[" + save(1, 9, "aa", "2026-01-01T10:00:00Z", "pixelrelay@mGBA") + "]")
                asked.path == "/api/saves?rom_id=6" -> says(200, theirs)
                else -> says(404, "{}")
            }
        }.use { server ->
            val line = RetroArchSaves(server.direct(), "dev-1")
            line.currentSaves()
            // A game that had a save at the last look: the next version, in the line of the folder it is in here.
            assertEquals(UploadResult.Stored(40), line.upload(RemoteRom(9, "gba", "Game"), "Game.srm", mine, "gpSP", overwrite = false))
            assertTrue("slot=pixelrelay%40gpSP" in server.lines.last(), server.lines.last())
            assertEquals(2, server.asked.size)
            // A save at the top of the saves folder goes to the line with no folder's name.
            line.upload(RemoteRom(9, "gba", "Game"), "Game.srm", mine, null, overwrite = false)
            assertTrue(server.lines.last().let { "slot=pixelrelay%40&" in it }, server.lines.last())
            // A game with no save at the last look: the server is asked once more, and with none there it is sent.
            server.asked.clear()
            assertEquals(UploadResult.Stored(40), line.upload(RemoteRom(6, "gba", "Other"), "Other.srm", mine, "mGBA", overwrite = false))
            assertEquals(listOf("GET /api/saves?rom_id=6"), server.lines.dropLast(1)); assertTrue(server.lines.last().startsWith("POST /api/saves?rom_id=6&"))
            // Another device sent a different save since: a conflict, and nothing is sent.
            theirs = "[" + save(50, 6, "9999", "2026-01-05T10:00:00Z", "pixelrelay@Snes9x") + "]"
            server.asked.clear()
            assertEquals(UploadResult.Conflict("another device has sent a save of this game"), line.upload(RemoteRom(6, "gba", "Other"), "Other.srm", mine, "mGBA", overwrite = false))
            assertEquals(listOf("GET /api/saves?rom_id=6"), server.lines)
            // The same save: it is there already, and the server is told that this device holds it too.
            theirs = "[" + save(51, 6, RommClient.md5(mine), "2026-01-05T10:00:00Z", "pixelrelay@Snes9x") + "]"
            server.asked.clear()
            assertEquals(UploadResult.Stored(51), line.upload(RemoteRom(6, "gba", "Other"), "Other.srm", mine, "mGBA", overwrite = false))
            assertEquals(listOf("GET /api/saves?rom_id=6", "POST /api/saves/51/downloaded"), server.lines)
            // The user chose this save over the server's: it is sent, and nothing is asked first.
            server.asked.clear()
            assertEquals(UploadResult.Stored(40), line.upload(RemoteRom(6, "gba", "Other"), "Other.srm", mine, "mGBA", overwrite = true))
            assertEquals(1, server.asked.size); assertTrue("overwrite=true" in server.lines.single())
        }
    }

    // ---- what an error is called ----

    @Test
    fun `every kind of error is said in the app's own words, and one it has no words for goes to the logs`() {
        val unknown = mutableListOf<Throwable>()
        val before = onUnknownError
        onUnknownError = { unknown += it }
        try {
            val said = listOf(
                java.net.SocketTimeoutException("Read timed out") to "The server took too long to respond",
                java.io.InterruptedIOException("timeout") to "The server took too long to respond",
                java.net.ConnectException("Connection refused") to "The server could not be reached",
                java.net.UnknownHostException("server.test") to "The server could not be reached",
                java.net.NoRouteToHostException("No route to host") to "The server could not be reached",
                java.io.IOException(Reach.SAID) to "The server could not be reached",
                RommException(401, "the server answered 401: Not authenticated") to "The server did not allow it",
                RommException(403, "the server answered 403") to "The server did not allow it",
                RommException(507, "the server answered 507") to "Not enough storage space",
                java.io.IOException("write failed: ENOSPC (No space left on device)") to "Not enough storage space",
                java.io.IOException("No space left on device") to "Not enough storage space",
                java.io.IOException(NO_SPACE) to "Not enough storage space",
                java.io.IOException("write failed: EFBIG (File too large)") to "Too large for this SD card",
                RommException(500, "the server answered 500: Traceback (most recent call last)") to "The server had a problem (500)",
                RommException(503, "the server answered 503") to "The server had a problem (503)",
                RommException(404, "the server answered 404: Rom not found") to "The server refused the request (404)",
                RommException(409, "the server answered 409") to "The server refused the request (409)",
                java.io.FileNotFoundException("/storage/emulated/0/x (Permission denied)") to "A file or folder could not be opened",
                java.net.SocketException("Connection reset") to "The connection was lost",
                javax.net.ssl.SSLException("handshake failed") to "The connection was lost",
                // What the app found wrong itself is said as it wrote it, as a sentence without its full stop.
                RommException(0, "the server's list of saves could not be read") to "The server's list of saves could not be read",
                SavesFolderUnavailable("the saves folder is not there.") to "The saves folder is not there",
                IllegalStateException("a games folder is not there") to "A games folder is not there",
            )
            for ((error, words) in said) assertEquals(words, plainly(error), error.toString())
            assertTrue(unknown.isEmpty(), "sent to the logs: $unknown")
            // No words for these: the system's own never reach the screen.
            val none = listOf(
                NullPointerException("Attempt to invoke virtual method 'int java.lang.String.length()' on a null object reference"),
                RommException(0, "unexpected {\"detail\": [1, 2]}"), IllegalStateException("x = <null>"), IllegalStateException(""), RuntimeException("a sentence, but from nowhere the app knows"),
                java.io.IOException("unexpected end of stream"),
            )
            for (error in none) assertEquals("Something went wrong. The logs say what", plainly(error), error.toString())
            assertEquals<List<Throwable>>(none, unknown)
        } finally { onUnknownError = before }
    }

    // ---- discs ----

    @Test
    fun `discs that no playlist names are separate games, and the ones a playlist names are one`() {
        val root = folder()
        fun put(path: String, text: String = "disc of " + path) = File(root, path).apply { parentFile.mkdirs(); writeText(text) }
        put("psx/Lone (Disc 1).chd"); put("psx/Lone (Disc 2).chd")
        put("psx/Long (Disc 1).chd"); put("psx/Long (Disc 2).chd"); put("psx/Long (Disc 3).chd"); put("psx/Long.m3u", "Long (Disc 1).chd\nLong (Disc 2).chd\n")
        val games = RomFolders.scan(root)
        // The two discs with no playlist are two games; of the three with one, the two it names are one game and the third is its own.
        assertEquals(setOf("Lone (Disc 1).chd", "Lone (Disc 2).chd", "Long (Disc 3).chd", "Long.m3u"), games.map { it.fileName }.toSet()); assertEquals(4, games.size)
        assertEquals(listOf("Long (Disc 1).chd", "Long (Disc 2).chd"), games.single { it.fileName == "Long.m3u" }.discs.map { it.fileName })
        assertTrue(games.filter { it.fileName != "Long.m3u" }.all { it.discs.isEmpty() && it.playlist == null })
        // Without the playlist all five are games of their own.
        File(root, "psx/Long.m3u").delete()
        assertEquals(5, RomFolders.scan(root).size)
    }

    // ---- saves beside the games, and in a folder picked for one game ----

    @Test
    fun `saves kept beside the games are one tree over every games folder, and only RetroArch's own files in it are saves`() {
        val first = folder(); val second = folder()
        fun put(root: File, path: String, bytes: ByteArray = byteArrayOf(1)) = File(root, path).apply { parentFile.mkdirs(); writeBytes(bytes); setLastModified(1_700_000_000_000) }
        put(first, "gba/Game.srm", byteArrayOf(5, 5)); put(first, "gba/Game.rtc"); put(first, "gba/Game.gba"); put(first, "nds/Game.sav"); put(first, "gba/Game.state")
        put(first, "gba/.trash/Old.srm"); put(first, "psx/a/b/c/d/Too deep.srm"); put(first, "psx/a/b/c/Deep enough.SRM")
        put(second, "snes/Zelda.srm", byteArrayOf(9))
        val tree = BesideTree(listOf(first, second))
        assertEquals(first.path, tree.path)
        // The first folder's files go by their path in it, the second's with its number before that.
        assertEquals(setOf("gba/Game.srm", "gba/Game.rtc", "psx/a/b/c/Deep enough.SRM", "~2/snes/Zelda.srm"), tree.files().keys)
        assertEquals(1_700_000_000_000, tree.files().getValue("~2/snes/Zelda.srm"))
        assertEquals("~2/snes/Zelda.srm", tree.nameOf(File(second, "snes/Zelda.srm"))); assertEquals("gba/Game.srm", tree.nameOf(File(first, "gba/Game.srm")))
        assertNull(tree.nameOf(File(folder(), "gba/Game.srm"))); assertNull(tree.nameOf(first))
        assertContentEquals(byteArrayOf(9), tree.read("~2/snes/Zelda.srm")); assertContentEquals(byteArrayOf(5, 5), tree.read("gba/Game.srm"))
        // A save that arrives is written into the games folder it is named in, and one taken away leaves its game's folder.
        tree.write("~2/snes/New.srm", byteArrayOf(4, 4, 4)); tree.write("gba/Other.srm", byteArrayOf(3))
        assertContentEquals(byteArrayOf(4, 4, 4), File(second, "snes/New.srm").readBytes()); assertContentEquals(byteArrayOf(3), File(first, "gba/Other.srm").readBytes())
        assertFalse(File(first, "snes/New.srm").exists())
        tree.delete("~2/snes/Zelda.srm"); tree.delete("~2/snes/New.srm")
        assertFalse(File(second, "snes/Zelda.srm").exists()); assertTrue(File(second, "snes").isDirectory)
        // A card that is out is not a folder without saves: nothing may be concluded from it.
        second.deleteRecursively()
        assertEquals("a games folder is not there", assertFailsWith<IllegalStateException> { tree.files() }.message)
        assertFailsWith<IllegalStateException> { BesideTree(emptyList()).files() }; assertEquals("", BesideTree(emptyList()).path)
    }

    @Test
    fun `a save of another game is never put into the folder that was picked for one game`() {
        val root = Files.createTempDirectory("homes").toFile(); val own = File(root, "saves").apply { mkdirs() }; val picked = File(root, "Peanuts/Mina").apply { mkdirs() }
        File(picked, "saveData.yc").writeBytes(ByteArray(50) { 7 }); val book = HomeBook(null); val key: (String) -> String? = { it.substringBefore('/', "").ifEmpty { null } }
        fun homes() = HomesTree(listOf(own.path to FileTree(own), picked.path to OneGameTree("0100MINA", FileTree(picked))), key, book)
        // The emulator saved there last, in the one game the folder is for.
        book.use("0100MINA", picked.path); assertEquals(picked.path, book.latest)
        homes().write("0100OTHER/save.dat", ByteArray(20) { 3 })
        assertEquals(listOf("saveData.yc"), picked.walkTopDown().filter { it.isFile }.map { it.relativeTo(picked).invariantSeparatorsPath }.toList(), "another game's save is in Mina's folder")
        assertTrue(File(own, "0100OTHER/save.dat").isFile)
        // Its own still goes there, and one that was noted there for another game by mistake does not.
        homes().write("0100MINA/saveData.yc", ByteArray(50) { 8 }); assertEquals(8, File(picked, "saveData.yc").readBytes()[0].toInt())
        book.use("0100OTHER", picked.path); homes().write("0100OTHER/save.dat", ByteArray(20) { 4 }); assertEquals(1, picked.walkTopDown().count { it.isFile })
        assertTrue(runCatching { OneGameTree("0100MINA", FileTree(picked)).write("0100OTHER/save.dat", ByteArray(3)) }.isFailure)
    }

    @Test
    fun `a folder picked for one game is shown under the game's own name, and what is written to that name lands in the folder`() {
        val picked = folder()
        File(picked, "slot0.sav").writeBytes(byteArrayOf(1)); File(picked, "extra/data.bin").apply { parentFile.mkdirs(); writeBytes(byteArrayOf(2, 2)) }
        val tree = OneGameTree("Mina the Hollower", FileTree(picked))
        assertEquals(picked.path, tree.path)
        assertEquals(setOf("Mina the Hollower/slot0.sav", "Mina the Hollower/extra/data.bin"), tree.files().keys)
        assertContentEquals(byteArrayOf(2, 2), tree.read("Mina the Hollower/extra/data.bin"))
        tree.write("Mina the Hollower/slot1.sav", byteArrayOf(7, 7, 7))
        assertContentEquals(byteArrayOf(7, 7, 7), File(picked, "slot1.sav").readBytes())
        assertFalse(File(picked, "Mina the Hollower").exists())
        tree.delete("Mina the Hollower/slot0.sav")
        assertEquals(setOf("Mina the Hollower/slot1.sav", "Mina the Hollower/extra/data.bin"), tree.files().keys)
        // A game whose name begins like the folder's own files is still told apart by the whole name.
        val odd = OneGameTree("extra", FileTree(picked))
        assertContentEquals(byteArrayOf(2, 2), odd.read("extra/extra/data.bin"))
    }
}
