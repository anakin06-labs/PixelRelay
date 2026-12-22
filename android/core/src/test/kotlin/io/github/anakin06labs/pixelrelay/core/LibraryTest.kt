package io.github.anakin06labs.pixelrelay.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryTest {
    private fun temp(): File = Files.createTempDirectory("pixelrelay-lib").toFile()

    private fun File.game(path: String, bytes: Int = 16): File =
        File(this, path).also { it.parentFile.mkdirs(); it.writeBytes(ByteArray(bytes) { 7 }) }

    @Test
    fun `folder names in any spelling are one system`() {
        assertEquals("genesis", Systems.canon("megadrive"))
        assertEquals("genesis", Systems.canon("Genesis"))
        assertEquals("psx", Systems.canon("PS1"))
        assertEquals("ngc", Systems.canon("gamecube"))
        assertEquals("homebrew", Systems.canon("Homebrew"))
    }

    @Test
    fun `the games folder is found by what it holds`() {
        val storage = temp()
        storage.game("Emulation/roms/gba/Minish.gba")
        storage.game("Emulation/roms/snes/Zelda.sfc")
        storage.game("Download/gba/Other.gba")
        for (system in listOf("gba", "snes", "psx", "ps2")) storage.game("ES-DE/downloaded_media/$system/covers/Minish.png")
        storage.game("Android/gba/x.gba")
        assertEquals(File(storage, "Emulation/roms").path, RomFolders.detect(listOf(storage))?.path)
        assertNull(RomFolders.detect(listOf(temp())))
    }

    @Test
    fun `games are listed by system and clutter is left out`() {
        val root = temp()
        root.game("GBA/Minish Cap (USA).gba")
        root.game("GBA/Minish Cap (USA).srm")
        root.game("GBA/media/covers/Minish Cap (USA).png")
        root.game("psx/Crash/Crash.cue")
        root.game("psx/Crash/Crash.bin")
        File(root, "psx/Crash/Crash.cue").writeText("FILE \"Crash.bin\" BINARY\n  TRACK 01 MODE2/2352\n    INDEX 01 00:00:00\n")
        root.game("ps2/Burnout.iso")
        root.game("notes/readme.txt")
        root.game("n3ds/config/play_time.bin")
        root.game("n3ds/nand/data.bin")
        val games = RomFolders.scan(root)
        assertEquals(setOf("Minish Cap (USA).gba", "Crash.cue", "Burnout.iso"), games.map { it.fileName }.toSet())
        assertEquals("gba", games.first { it.fileName.endsWith(".gba") }.system)
        assertFalse(games.first { it.fileName == "Crash.cue" }.singleFile)
    }

    @Test
    fun `one system's own folder can be linked by itself`() {
        val root = temp()
        root.game("Dual/gba/Metroid.gba")
        assertEquals(listOf("gba"), RomFolders.scanAny(File(root, "Dual/gba")).map { it.system })
        assertEquals(listOf("Metroid.gba"), RomFolders.scanAny(File(root, "Dual")).map { it.fileName })
    }

    @Test
    fun `device and server games are put side by side`() {
        val local = listOf(
            LocalGame("gba", "Minish Cap (USA).gba", "/r/gba/Minish Cap (USA).gba", 16),
            LocalGame("gba", "metroid fusion.gba", "/r/gba/metroid fusion.gba", 16),
            LocalGame("gba", "Renamed.gba", "/r/gba/Renamed.gba", 16),
            LocalGame("snes", "Only Here.sfc", "/r/snes/Only Here.sfc", 16),
        )
        val remote = listOf(
            RemoteRom(1, "gba", "Minish Cap (USA)", fileName = "Minish Cap (USA).gba", sizeBytes = 16),
            RemoteRom(2, "gba", "Metroid Fusion", fileName = "Metroid Fusion.gba", sizeBytes = 16),
            RemoteRom(3, "gba", "Golden Sun", fileName = "Golden Sun.gba", sizeBytes = 16, md5 = "abc"),
            RemoteRom(4, "megadrive", "Sonic", fileName = "Sonic.md", sizeBytes = 99),
        )
        val games = LibraryBuilder.build(local, remote) { if (it.fileName == "Renamed.gba") "ABC" else null }
        fun rom(file: String) = games.first { it.local?.fileName == file }.rom?.id
        assertEquals(1, rom("Minish Cap (USA).gba"))
        assertEquals(2, rom("metroid fusion.gba"))
        assertEquals(3, rom("Renamed.gba"))
        assertNull(rom("Only Here.sfc"))
        val sonic = games.single { it.rom?.id == 4L }
        assertEquals("genesis", sonic.system)
        assertFalse(sonic.here)
        assertEquals(5, games.size)
    }

    @Test
    fun `a kept link is used before any name, and says how each tie was made`() {
        val local = listOf(
            LocalGame("gba", "Zelda.gba", "/r/gba/Zelda.gba", 16),
            LocalGame("gba", "Metroid.gba", "/r/gba/Metroid.gba", 16),
        )
        val remote = listOf(
            RemoteRom(1, "gba", "Zelda", fileName = "Zelda.gba", sizeBytes = 16),
            RemoteRom(2, "gba", "Zelda (Rev 1)", fileName = "Zelda (Rev 1).gba", sizeBytes = 16),
            RemoteRom(3, "gba", "metroid", fileName = "metroid.gba", sizeBytes = 16),
        )
        // The file named Zelda.gba was tied to the server's "Rev 1" earlier: it stays tied to it.
        val games = LibraryBuilder.build(local, remote, kept = { if (it.fileName == "Zelda.gba") 2L else null })
        val zelda = games.single { it.local?.fileName == "Zelda.gba" }
        assertEquals(2, zelda.rom?.id)
        assertEquals("kept", zelda.how)
        assertEquals(Linked.LOOSE, games.single { it.local?.fileName == "Metroid.gba" }.how)
        assertNull(games.single { it.rom?.id == 1L }.local)
    }

    @Test
    fun `links are kept on the device and dropped only for a reason`() {
        val file = File(temp(), "links.json")
        val links = LinkLedger(file)
        links.useServer("http://a")
        links.linkRom("/r/gba/Zelda.gba", 16, 2, Linked.NAME)
        links.linkRom("/r/gba/Mine.gba", 16, 9, Linked.HAND)
        links.linkSave("save-1", "gba/Zelda.gba")
        links.persist()

        val again = LinkLedger(file)
        assertEquals(2, again.rom("/r/gba/Zelda.gba", 16)?.romId)
        // A file of another size at the same path is another file.
        assertNull(again.rom("/r/gba/Zelda.gba", 17))
        // A guess does not replace what the user said.
        again.linkRom("/r/gba/Mine.gba", 16, 5, Linked.NAME)
        assertEquals(9, again.rom("/r/gba/Mine.gba", 16)?.romId)
        // A file that is gone, or a game the server no longer has, loses its link.
        again.prune(setOf("/r/gba/Mine.gba"), setOf(9L))
        assertNull(again.rom("/r/gba/Zelda.gba", 16))
        assertEquals(9, again.rom("/r/gba/Mine.gba", 16)?.romId)
        // Another server: the ROM links go, and which save belongs to which ROM stays.
        again.useServer("http://b")
        assertNull(again.rom("/r/gba/Mine.gba", 16))
        assertEquals("gba/Zelda.gba", again.saveRom("save-1"))
    }

    @Test
    fun `a game is sent in exact pieces and then completed`() {
        val file = temp().game("big.gba", (RommClient.CHUNK_BYTES * 2 + 5).toInt())
        val calls = mutableListOf<Triple<String, String, Int>>()
        val client = RommClient("http://s", "t") { method, url, headers, body ->
            calls += Triple(method, url.removePrefix("http://s"), body?.size ?: -1)
            when {
                url.endsWith("/start") -> {
                    assertEquals("3", headers["x-upload-total-chunks"])
                    HttpResponse(201, "{\"upload_id\":\"u1\"}".toByteArray())
                }
                method == "PUT" -> HttpResponse(200, "{}".toByteArray())
                else -> HttpResponse(201, ByteArray(0))
            }
        }
        var seen = 0L
        client.uploadRom(7, file, { seen = it })
        assertEquals(file.length(), seen)
        val pieces = calls.filter { it.first == "PUT" }.map { it.third }
        val each = ((file.length() + 2) / 3).toInt()
        assertEquals(listOf(each, each, (file.length() - 2L * each).toInt()), pieces)
        assertEquals("/api/roms/upload/u1/complete", calls.last().second)
    }

    @Test
    fun `a game's other files are sent into its folder on the server, and fetched one by one`() {
        val file = temp().game("Long Game (Disc 2).chd", 10)
        val asked = mutableListOf<String>()
        val client = RommClient("http://s", "t", object : HttpTransport {
            override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
                asked += "$method ${url.removePrefix("http://s")}" + if (url.endsWith("/start")) " " + String(body!!) else ""
                return when {
                    url.endsWith("/start") -> HttpResponse(201, "{\"upload_id\":\"u1\"}".toByteArray())
                    url.endsWith("/api/roms/7") -> HttpResponse(200, ("{\"fs_path\":\"roms/psx\",\"fs_name\":\"Long Game\",\"files\":[" +
                        "{\"id\":31,\"file_name\":\"Long Game.m3u\",\"file_path\":\"roms/psx/Long Game\",\"file_size_bytes\":40}," +
                        "{\"id\":32,\"file_name\":\"Long Game (Disc 2).chd\",\"file_path\":\"roms/psx/Long Game/discs\",\"file_size_bytes\":10}," +
                        "{\"id\":33,\"file_name\":\"Gone.chd\",\"file_path\":\"roms/psx/Long Game\",\"file_size_bytes\":1,\"missing_from_fs\":true}]}").toByteArray())
                    else -> HttpResponse(200, "{}".toByteArray())
                }
            }
            override fun download(url: String, headers: Map<String, String>, into: java.io.OutputStream, progress: (Long) -> Unit): Int {
                asked += "GET ${url.removePrefix("http://s")}"; into.write(byteArrayOf(1, 2, 3)); return 200
            }
        })
        client.uploadRom(5, file, into = 7, folder = "discs")
        assertTrue("\"rom_id\":7" in asked.first() && "\"folder\":\"discs\"" in asked.first(), asked.first())
        val files = client.romFiles(7)
        assertEquals(listOf("Long Game.m3u", "discs/Long Game (Disc 2).chd"), files.map { it.path })
        client.downloadRomFile(RemoteRom(7, "psx", "Long Game", "Long Game", singleFile = false), files.last(), java.io.ByteArrayOutputStream())
        assertEquals("GET /api/roms/7/content/Long%20Game%20%28Disc%202%29.chd?file_ids=32", asked.last())
    }

    @Test
    fun `a refused piece cancels the upload`() {
        val file = temp().game("a.gba", 10)
        val urls = mutableListOf<String>()
        val client = RommClient("http://s", "t") { method, url, _, _ ->
            urls += url
            when {
                url.endsWith("/start") -> HttpResponse(201, "{\"upload_id\":\"u1\"}".toByteArray())
                method == "PUT" -> HttpResponse(403, "{\"detail\":\"no\"}".toByteArray())
                else -> HttpResponse(204, ByteArray(0))
            }
        }
        val error = runCatching { client.uploadRom(7, file) }.exceptionOrNull()
        assertTrue(error is RommException && error.code == 403)
        assertTrue(urls.last().endsWith("/cancel"))
    }

    /** An upload's progress kept in memory, as the app keeps it in a file: the server's id for it and the pieces it took. */
    private class Kept : UploadMemory {
        var held: Pair<String, Set<Int>>? = null
        override fun recall() = held
        override fun note(id: String, taken: Set<Int>) { held = id to taken }
        override fun forget() { held = null }
    }

    @Test
    fun `pieces go side by side, and each is sent once and whole`() {
        val file = temp().game("a.gba", 41)
        val taken = java.util.concurrent.ConcurrentHashMap<Int, ByteArray>()
        val sends = java.util.concurrent.atomic.AtomicInteger()
        // Every piece waits until another is on its way too: one at a time, this would never end.
        val together = java.util.concurrent.CyclicBarrier(2)
        var completedWith = -1
        val client = RommClient("http://s", "t") { method, url, headers, body ->
            when {
                url.endsWith("/start") -> HttpResponse(201, "{\"upload_id\":\"u1\"}".toByteArray())
                method == "PUT" -> {
                    together.await(5, java.util.concurrent.TimeUnit.SECONDS)
                    sends.incrementAndGet(); taken[headers.getValue("x-chunk-index").toInt()] = body!!
                    HttpResponse(200, "{}".toByteArray())
                }
                else -> { completedWith = taken.size; HttpResponse(201, ByteArray(0)) }
            }
        }
        val seen = java.util.Collections.synchronizedList(mutableListOf<Long>())
        val kept = Kept()
        client.uploadRom(7, file, { seen += it }, memory = kept, pieceBytes = 11, lanes = 2)
        assertEquals(4, sends.get()); assertEquals(4, completedWith)
        assertEquals(file.readBytes().toList(), (0 until 4).flatMap { taken.getValue(it).toList() })
        // What is said of how far it has come only grows, and ends at the whole file.
        assertEquals(seen.sorted(), seen.toList()); assertEquals(41L, seen.last())
        assertNull(kept.held)
    }

    @Test
    fun `an upload cut off carries on from the last piece the server took`() {
        val file = temp().game("a.gba", 10)
        val calls = mutableListOf<String>()
        var cut = true
        val client = RommClient("http://s", "t") { method, url, headers, _ ->
            val piece = headers["x-chunk-index"]
            calls += method + " " + url.substringAfterLast("/api/roms/upload") + (piece?.let { " #$it" } ?: "")
            when {
                url.endsWith("/start") -> HttpResponse(201, "{\"upload_id\":\"u1\"}".toByteArray())
                method == "PUT" && piece == "1" && cut -> throw java.io.IOException("connection lost")
                else -> HttpResponse(200, "{}".toByteArray())
            }
        }
        val kept = Kept()
        assertTrue(runCatching { client.uploadRom(7, file, memory = kept, pieceBytes = 4) }.exceptionOrNull() is java.io.IOException)
        // The server is not told to drop it: what it took is still there to build on.
        assertTrue(calls.none { it.endsWith("/cancel") }, calls.toString())
        assertEquals("u1" to setOf(0), kept.held)
        calls.clear(); cut = false
        client.uploadRom(7, file, memory = kept, pieceBytes = 4)
        assertEquals(listOf("PUT /u1 #1", "PUT /u1 #2", "POST /u1/complete"), calls)
        assertNull(kept.held)
    }

    @Test
    fun `an upload the server no longer holds starts again from the first piece`() {
        val file = temp().game("a.gba", 10)
        val calls = mutableListOf<String>()
        val client = RommClient("http://s", "t") { method, url, headers, _ ->
            val piece = headers["x-chunk-index"]
            calls += method + " " + url.substringAfterLast("/api/roms/upload") + (piece?.let { " #$it" } ?: "")
            when {
                url.endsWith("/start") -> HttpResponse(201, "{\"upload_id\":\"u2\"}".toByteArray())
                // A day has passed: the server dropped what it had taken.
                "/u1" in url -> HttpResponse(404, "{\"detail\":\"Upload session not found or expired\"}".toByteArray())
                else -> HttpResponse(200, "{}".toByteArray())
            }
        }
        val kept = Kept().apply { held = "u1" to setOf(0) }
        client.uploadRom(7, file, memory = kept, pieceBytes = 4)
        assertEquals(listOf("PUT /u1 #1", "POST /start", "PUT /u2 #0", "PUT /u2 #1", "PUT /u2 #2", "POST /u2/complete"), calls)
        assertNull(kept.held)
    }

    @Test
    fun `a game is fetched into a stream`() {
        val client = RommClient("http://s", "t") { _, url, _, _ ->
            assertTrue(url.endsWith("/api/roms/9/content/My%20Game.gba"))
            HttpResponse(200, byteArrayOf(1, 2, 3))
        }
        val out = ByteArrayOutputStream()
        client.downloadRom(RemoteRom(9, "gba", "My Game", fileName = "My Game.gba"), out)
        assertEquals(3, out.size())
    }

    @Test
    fun `a playlist of discs is one game, and a games folder is found on each storage`() {
        val internal = Files.createTempDirectory("internal").toFile()
        val sd = Files.createTempDirectory("sd").toFile()
        fun put(root: File, path: String, text: String = "x") = File(root, path).apply { parentFile.mkdirs(); writeText(text) }
        put(internal, "ROMs/psx/Long Game (Disc 1).chd", "one")
        put(internal, "ROMs/psx/Long Game (Disc 2).chd", "two!")
        put(internal, "ROMs/psx/Long Game.m3u", "Long Game (Disc 1).chd\n# a note\nLong Game (Disc 2).chd\n")
        put(internal, "ROMs/psx/Short Game.chd")
        put(sd, "Games/gba/Pocket Game.gba")
        put(sd, "Games/snes/Super Game.sfc")
        val games = RomFolders.scan(File(internal, "ROMs"))
        assertEquals(listOf("Long Game.m3u", "Short Game.chd"), games.map { it.fileName })
        assertEquals(7L + File(internal, "ROMs/psx/Long Game.m3u").length(), games.first().sizeBytes)
        assertEquals(listOf("Long Game (Disc 1).chd", "Long Game (Disc 2).chd"), games.first().members)
        assertEquals(false, games.first().singleFile)
        assertEquals(listOf(File(sd, "Games"), File(internal, "ROMs")), RomFolders.detectAll(listOf(internal, sd)))
        // A playlist that names one file changes nothing: the file is the game.
        put(internal, "ROMs/psx/Short Game.m3u", "Short Game.chd\n")
        assertEquals(listOf("Long Game.m3u", "Short Game.chd"), RomFolders.scan(File(internal, "ROMs")).map { it.fileName })
        // A server holding the discs one by one is followed: the discs are listed, each tied to its own.
        val split = LibraryBuilder.build(games, listOf(RemoteRom(1, "psx", "Long Game (Disc 1)", "Long Game (Disc 1).chd"), RemoteRom(2, "psx", "Long Game (Disc 2)", "Long Game (Disc 2).chd")))
        assertEquals(listOf(1L, 2L), split.filter { it.here && it.onServer }.mapNotNull { it.rom?.id }.sorted())
        // A server that holds the game as one game: the playlist is that game.
        val whole = LibraryBuilder.build(games, listOf(RemoteRom(7, "psx", "Long Game", "Long Game", singleFile = false)))
        assertEquals(listOf("Long Game", "Short Game"), whole.map { it.title }.sorted())
        assertEquals(7L, whole.first { it.title == "Long Game" }.rom?.id)
        // No server, or one without the game: it is one game still, and is sent whole.
        val alone = LibraryBuilder.build(games, emptyList())
        assertEquals(listOf("Long Game", "Short Game"), alone.map { it.title }.sorted())
    }

    @Test
    fun `a playlist is one game with every file it names, down to a disc's tracks`() {
        val root = temp()
        fun put(path: String, text: String = "x") = File(root, path).apply { parentFile.mkdirs(); writeText(text) }
        put("psx/Epic/Epic (Disc 1).cue", "FILE \"Epic (Disc 1) (Track 1).bin\" BINARY\n  TRACK 01 MODE2/2352\nFILE \"epic (disc 1) (track 2).BIN\" BINARY\n  TRACK 02 AUDIO\n")
        put("psx/Epic/Epic (Disc 1) (Track 1).bin", "11"); put("psx/Epic/Epic (Disc 1) (Track 2).bin", "12")
        put("psx/Epic/discs/Epic (Disc 2).chd", "2222")
        put("psx/Epic/Epic.m3u", "\uFEFFEpic (Disc 1).cue\r\ndiscs\\Epic (Disc 2).chd\r\n../../elsewhere.chd\r\nGone (Disc 3).chd\r\n")
        val game = RomFolders.scan(root).single()
        assertEquals("Epic.m3u", game.fileName)
        assertEquals(listOf("Epic (Disc 1).cue", "Epic (Disc 1) (Track 1).bin", "Epic (Disc 1) (Track 2).bin", "discs/Epic (Disc 2).chd"), game.members)
        assertEquals(File(root, "psx/Epic").walkTopDown().filter { it.isFile }.sumOf { it.length() }, game.sizeBytes)
        assertEquals(listOf(false, true), game.discs.map { it.singleFile })
    }

    @Test
    fun `a disc sheet and its tracks are one game, and a file no sheet names is its own`() {
        val root = temp()
        fun put(path: String, text: String = "x") = File(root, path).apply { parentFile.mkdirs(); writeText(text) }
        put("dc/Racer/Racer.gdi", "3\n1 0 4 2352 track01.bin 0\n2 600 0 2352 \"track 02.raw\" 0\n3 45000 4 2352 track03.bin 0\n")
        put("dc/Racer/track01.bin"); put("dc/Racer/track 02.raw"); put("dc/Racer/track03.bin")
        put("psx/Solo.cue", "FILE \"Solo.bin\" BINARY\n"); put("psx/Solo.bin", "12345"); put("psx/Other.bin", "9")
        val games = RomFolders.scan(root)
        assertEquals(listOf("Racer.gdi", "Other.bin", "Solo.cue"), games.map { it.fileName })
        assertEquals(listOf("track01.bin", "track 02.raw", "track03.bin"), games.first().members)
        assertEquals(listOf(false, true, false), games.map { it.singleFile })
        assertEquals(File(root, "psx/Solo.cue").length() + 5, games.last().sizeBytes)
    }

    @Test
    fun `a disc's name says which disc it is, and its playlist which game it belongs to`() {
        assertEquals("Disc 2", Discs.label("Alone in the Dark (USA) (Disc 2)"))
        assertEquals("Disc B", Discs.label("Some Game (Disk b)"))
        assertNull(Discs.label("Disc Golf (USA)"))
        val root = temp()
        fun put(path: String, text: String = "x") = File(root, path).apply { parentFile.mkdirs(); writeText(text) }
        put("psx/Saga (Disc 1).chd"); put("psx/Saga (Disc 2).chd"); put("psx/Saga.m3u", "Saga (Disc 1).chd\nSaga (Disc 2).chd\n")
        put("psx/Loose (Disc 1).chd"); put("psx/Loose (Disc 2).chd")
        val games = RomFolders.scan(root)
        assertEquals(listOf("Saga", "Saga"), games.single { it.fileName == "Saga.m3u" }.discs.map { it.playlist })
        // Discs that no playlist names are games of their own.
        assertEquals(listOf(null, null), games.filter { it.fileName.startsWith("Loose") }.map { it.playlist })
    }
}
