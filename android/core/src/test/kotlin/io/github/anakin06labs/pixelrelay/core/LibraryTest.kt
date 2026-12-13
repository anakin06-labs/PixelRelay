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
    fun `a front end's own setting is read`() {
        val found = RomFolders.fromEsDe("<string name=\"ROMDirectory\" value=\"~/ROMs\" />", "/storage/emulated/0")
        assertEquals(File("/storage/emulated/0/ROMs").path, found?.path)
    }

    @Test
    fun `games are listed by system and clutter is left out`() {
        val root = temp()
        root.game("GBA/Minish Cap (USA).gba")
        root.game("GBA/Minish Cap (USA).srm")
        root.game("GBA/media/covers/Minish Cap (USA).png")
        root.game("psx/Crash/Crash.cue")
        root.game("psx/Crash/Crash.bin")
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
    fun `an emulator's and a front end's own settings are read`() {
        val cfg = "savestate_directory = \"/sd/states\"\nsavefile_directory = \"/sd/saves\"\nrgui_browser_directory = \"default\"\n"
        assertEquals("/sd/saves", RomFolders.retroArchSetting(cfg, "savefile_directory"))
        assertNull(RomFolders.retroArchSetting(cfg, "rgui_browser_directory"))
        assertEquals("ARMSX2 (Standalone)", RomFolders.esDeEmulator("<gameList>\n<alternativeEmulator>\n\t<label>ARMSX2 (Standalone)</label>\n</alternativeEmulator>"))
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
        assertEquals(7L, games.first().sizeBytes)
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
        // No server, or one without the game: the discs are listed, each a file that can be sent.
        val apart = LibraryBuilder.build(games, emptyList())
        assertEquals(listOf("Long Game (Disc 1)", "Long Game (Disc 2)", "Short Game"), apart.map { it.title }.sorted())
        assertTrue(apart.all { it.local!!.singleFile })
    }

    @Test
    fun `a disc's name gives the game it belongs to and which disc it is`() {
        assertEquals("Final Fantasy IX (USA) (Rev 1)", Discs.gameTitle("Final Fantasy IX (USA) (Disc 1) (Rev 1)"))
        assertEquals("Alone in the Dark - The New Nightmare (USA)", Discs.gameTitle("Alone in the Dark - The New Nightmare (USA) (Disc 2)"))
        assertEquals("Riven", Discs.gameTitle("Riven [CD 3 of 5]"))
        assertEquals("Disc 2", Discs.label("Alone in the Dark (USA) (Disc 2)"))
        assertEquals("Disc B", Discs.label("Some Game (Disk b)"))
        assertNull(Discs.label("Disc Golf (USA)"))
        assertEquals("Disc Golf (USA)", Discs.gameTitle("Disc Golf (USA)"))
    }
}
