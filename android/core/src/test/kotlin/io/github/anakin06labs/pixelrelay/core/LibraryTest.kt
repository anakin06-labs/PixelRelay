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
    fun `a game goes to the folder that holds its system's games, then to the common name, then to a new one`() {
        val a = temp(); val b = temp()
        fun goes(system: String) = RomFolders.folderFor(listOf(a, b), system)
        assertEquals(File(a, "gc"), goes("ngc"), "none yet: made in the main folder")
        // A front end made both; the first of them by name is not the one it is about.
        for (name in listOf("famicom", "nes", "GameCube")) File(a, name).mkdirs()
        assertEquals(File(a, "nes"), goes("nes"), "both empty: the common name")
        assertEquals(File(a, "GameCube"), goes("ngc"), "the only one there is, whatever it is called")
        a.game("famicom/One.nes"); assertEquals(File(a, "famicom"), goes("nes"), "the one with games")
        b.game("nes/Two.nes"); b.game("nes/Three.nes"); assertEquals(File(b, "nes"), goes("nes"), "the one with the most, in any linked folder")
        // Files that are no games count for nothing.
        File(a, "nes/notes.txt").writeText("x"); File(a, "nes/Four.srm").writeText("x"); assertEquals(File(b, "nes"), goes("nes"))
        // One system's own folder can be linked by itself, and another system's game then goes beside it, never into it.
        val own = File(temp(), "psp").apply { mkdirs() }
        assertEquals(own, RomFolders.folderFor(listOf(own), "psp")); assertEquals(File(own.parentFile, "gba"), RomFolders.folderFor(listOf(own), "gba"))
    }

    @Test
    fun `a new system folder has the short name in widest use, and the app reads it back as that system`() {
        for (id in Systems.ids) assertEquals(id, Systems.canon(Systems.folderName(id)), id)
        assertEquals(Systems.ids.size, Systems.ids.map(Systems::folderName).toSet().size)
        // The short names in widest use, where the server's own differ.
        val known = mapOf("ngc" to "gc", "3ds" to "n3ds", "dc" to "dreamcast", "sms" to "mastersystem", "sega32" to "sega32x", "neogeoaes" to "neogeo", "lynx" to "atarilynx",
            "neo-geo-pocket" to "ngp", "neo-geo-pocket-color" to "ngpc", "wonderswan-color" to "wonderswancolor")
        assertEquals(known, Systems.ids.associateWith(Systems::folderName).filter { it.key != it.value })
        assertEquals("homebrew", Systems.folderName("homebrew"), "a system the app does not know keeps the server's name")
    }

    @Test
    fun `a system's folder is known however its name is written, and no name stands for two systems`() {
        val written = mapOf(
            "gba" to listOf("GBA", "Game Boy Advance", "game-boy-advance", "Game_Boy_Advance", "Nintendo - Game Boy Advance", "Nintendo Game Boy Advance", "GBA Games", "gba roms"),
            "gb" to listOf("Game Boy", "Nintendo - Game Boy"), "gbc" to listOf("Game Boy Color", "Nintendo - Game Boy Color"),
            "nes" to listOf("Nintendo Entertainment System", "Nintendo - Nintendo Entertainment System"), "snes" to listOf("Super Nintendo", "Super Nintendo Entertainment System", "Nintendo - Super Nintendo Entertainment System", "Super Famicom"),
            "n64" to listOf("Nintendo 64", "Nintendo - Nintendo 64"), "nds" to listOf("Nintendo DS", "Nintendo - Nintendo DS"), "3ds" to listOf("Nintendo 3DS", "Nintendo - Nintendo 3DS"),
            "ngc" to listOf("GameCube", "Game Cube", "Nintendo GameCube", "Nintendo - GameCube"), "wiiu" to listOf("Wii U", "Nintendo - Wii U"), "psx" to listOf("PlayStation", "Sony - PlayStation", "PlayStation 1", "PSOne"),
            "ps2" to listOf("PlayStation 2", "Sony - PlayStation 2"), "psp" to listOf("PlayStation Portable", "Sony - PlayStation Portable"), "psvita" to listOf("PS Vita", "Sony - PlayStation Vita"),
            "genesis" to listOf("Sega Genesis", "Mega Drive", "Sega - Mega Drive - Genesis", "Sega Mega Drive"), "sms" to listOf("Master System", "Sega - Master System - Mark III"), "gamegear" to listOf("Game Gear", "Sega - Game Gear"),
            "dc" to listOf("Dreamcast", "Sega - Dreamcast"), "segacd" to listOf("Mega CD", "Sega CD", "Sega - Mega-CD - Sega CD"), "sega32" to listOf("32X", "Sega - 32X"), "saturn" to listOf("Sega - Saturn"),
            "tg16" to listOf("PC Engine", "TurboGrafx-16", "NEC - PC Engine - TurboGrafx 16"), "neo-geo-pocket" to listOf("Neo Geo Pocket", "SNK - Neo Geo Pocket"), "neo-geo-pocket-color" to listOf("SNK - Neo Geo Pocket Color"),
            "atari2600" to listOf("Atari 2600", "Atari - 2600"), "lynx" to listOf("Atari - Lynx"), "wonderswan" to listOf("Bandai - WonderSwan"), "virtualboy" to listOf("Virtual Boy", "Nintendo - Virtual Boy"),
        )
        for ((id, names) in written) for (name in names) assertEquals(id, Systems.canon(name), name)
        assertEquals(emptyMap<String, Any>(), Systems.namesOfSeveral())
        // What is no system stays none: a maker alone, a word of its own, or a folder for something else.
        for (name in listOf("Nintendo", "Sega", "Games", "ROMs", "Nintendo - Family Computer Disk System", "Homebrew", "Sony", "")) assertNull(Systems.of(name), name)
        // A front end nobody has heard of, with full names: its games are found, and a download joins them.
        val card = temp()
        card.game("My Launcher/Nintendo - Game Boy Advance/One.gba"); File(card, "My Launcher/Nintendo - GameCube").mkdirs()
        val root = RomFolders.detectAll(listOf(card)).single(); assertEquals("My Launcher", root.name)
        assertEquals(listOf("gba"), RomFolders.scan(root).map { it.system })
        assertEquals("Nintendo - Game Boy Advance", RomFolders.folderFor(listOf(root), "gba").name); assertEquals("Nintendo - GameCube", RomFolders.folderFor(listOf(root), "ngc").name)
    }

    @Test
    fun `system folders are found while still empty, and only when there are no games`() {
        val card = temp(); val home = temp()
        for (name in listOf("gba", "snes", "psx")) File(card, "ROMs/$name").mkdirs()
        File(card, "ROMs/gba/notes.txt").writeText("notes")
        assertEquals(listOf(File(card, "ROMs")), RomFolders.detectAll(listOf(home, card)))
        // Whatever lists and empty folders the front end keeps in them.
        File(card, "ROMs/snes/list.xml").writeText("x"); File(card, "ROMs/psx/index.json").writeText("x"); File(card, "ROMs/psx/covers").mkdirs()
        assertEquals(listOf(File(card, "ROMs")), RomFolders.detectAll(listOf(home, card)))
        // Two folders of such names can be anything, and a tree with files that are no games is something else's.
        for (name in listOf("gba", "snes")) File(home, "Things/$name").mkdirs()
        for (name in listOf("gba", "snes", "psx", "ps2")) File(home, "Art/$name/a.png").apply { parentFile.mkdirs(); writeText("x") }
        for (name in listOf("gba", "snes", "psx", "ps2")) File(home, "saves/$name").mkdirs()
        assertEquals(listOf(File(card, "ROMs")), RomFolders.detectAll(listOf(home, card)))
        // Games anywhere: those are what counts.
        home.game("Games/gba/One.gba"); assertEquals(listOf(File(home, "Games")), RomFolders.detectAll(listOf(home, card)))
    }

    @Test
    fun `a save or a save state beside a game is not listed as a game, whichever emulator made it`() {
        val states = listOf(
            "Mine.state", "Mine.state1", "Mine.state12", "Mine.state.auto", "Mine_1.state", "ULUS10025_1.00_0.ppst", "00040000000EC300.01.cst",
            "SLUS-21242 (D224D348).00.p2s", "GAFE01.s00", "MINE-${"0A".repeat(32)}.state0", "Mine.ml1", "Mine.ML8", "4b3d4957.ss0",
        )
        for (name in states + SaveScanner.SAVE_EXTENSIONS.map { "Mine$it" }) {
            val root = temp()
            root.game("nds/Mine.nds"); root.game("nds/$name")
            assertEquals(listOf("Mine.nds"), RomFolders.scan(root).map { it.fileName }, name)
        }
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
            override fun download(url: String, headers: Map<String, String>, from: Long, into: (Boolean) -> java.io.OutputStream, progress: (Long) -> Unit): Int {
                asked += "GET ${url.removePrefix("http://s")}"; into(false).use { it.write(byteArrayOf(1, 2, 3)) }; return 200
            }
        })
        client.uploadRom(5, file, into = 7, folder = "discs")
        assertTrue("\"rom_id\":7" in asked.first() && "\"folder\":\"discs\"" in asked.first(), asked.first())
        val files = client.romFiles(7)
        assertEquals(listOf("Long Game.m3u", "discs/Long Game (Disc 2).chd"), files.map { it.path })
        client.downloadRomFile(RemoteRom(7, "psx", "Long Game", "Long Game", singleFile = false), files.last(), File.createTempFile("disc", ".chd").apply { deleteOnExit() })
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
    fun `a game is fetched into a file`() {
        val client = RommClient("http://s", "t") { _, url, _, _ ->
            assertTrue(url.endsWith("/api/roms/9/content/My%20Game.gba"))
            HttpResponse(200, byteArrayOf(1, 2, 3))
        }
        val out = File.createTempFile("game", ".part").apply { deleteOnExit() }
        client.downloadRom(RemoteRom(9, "gba", "My Game", fileName = "My Game.gba"), out)
        assertEquals(3, out.length())
    }

    @Test
    fun `a file cut off on its way is gone on with from the byte it stopped at`() {
        val whole = ByteArray(1000) { (it * 7).toByte() }
        // A real server, over a real connection: one that sends the rest when asked, and one that sends the whole of it all the same.
        for (sendsTheRest in listOf(true, false)) {
            val asked = java.util.concurrent.CopyOnWriteArrayList<String?>()
            val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { call ->
                val range = call.requestHeaders.getFirst("Range"); asked += range
                val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                val body = if (sendsTheRest) whole.copyOfRange(from, whole.size) else whole
                call.sendResponseHeaders(if (from > 0 && sendsTheRest) 206 else 200, body.size.toLong()); call.responseBody.use { it.write(body) }
            }
            server.start()
            try {
                val out = File.createTempFile("game", ".part").apply { writeBytes(whole.copyOf(400)); deleteOnExit() }
                val said = mutableListOf<Long>()
                RommClient("http://127.0.0.1:${server.address.port}", "t", UrlConnectionTransport()).downloadRom(RemoteRom(9, "gba", "My Game", fileName = "My Game.gba", sizeBytes = 1000), out) { said += it }
                assertEquals(listOf<String?>("bytes=400-"), asked.toList())
                assertTrue(whole.contentEquals(out.readBytes()), "sendsTheRest=$sendsTheRest")
                assertEquals(1000L, said.last())
            } finally { server.stop(0) }
        }
    }

    @Test
    fun `every system says which files are its games, and any other file is none`() {
        assertEquals(Systems.ids.toSet(), RomFolders.systemsListed)
        val top = Files.createTempDirectory("roms").toFile()
        fun put(path: String) = File(top, path).apply { parentFile.mkdirs(); writeText("x") }
        put("gba/Game.gba"); put("switch/Game.nup"); put("psp/Game.cso"); put("3ds/Game.zcci")
        // What emulators, front ends and people leave in a games folder.
        for (stray in listOf("gba/Game.srm", "gba/Game.state3", "gba/Game.cht", "gba/Game.ups", "gba/readme.md", "switch/prod.keys", "switch/title.keys", "switch/Game.nup.tmp", "psp/PARAM.SFO", "psp/Game.cso.aria2", "3ds/seeddb.bin", "gba/play_time", "gba/Thumbs.db")) put(stray)
        assertEquals(listOf("Game.zcci", "Game.gba", "Game.cso", "Game.nup"), RomFolders.scan(top).map { it.fileName })
        // The same on the server, which lists every file; a game kept as a folder, and a system without a name here, are left as they are.
        val there = listOf(RemoteRom(1, "switch", "prod", "prod.keys"), RemoteRom(2, "switch", "Far", "Far.nup"), RemoteRom(3, "psx", "Long v1.1", "Long v1.1", singleFile = false), RemoteRom(4, "msx", "Old", "Old.dsk"))
        assertEquals(setOf(2L, 3L, 4L), LibraryBuilder.build(emptyList(), there).mapNotNull { it.rom?.id }.toSet())
    }

    @Test
    fun `a playlist and a disc sheet are read through to the first disc`() {
        val top = Files.createTempDirectory("roms").toFile()
        fun put(path: String, data: ByteArray) = File(top, path).apply { parentFile.mkdirs(); writeBytes(data) }
        /** A PS2 disc that starts [program], its sectors [length] bytes long with the data [at] so many bytes into each. */
        fun disc(program: String, length: Int = 2048, at: Int = 0): ByteArray {
            val plain = ByteArray(2048 * 20); val order = java.nio.ByteBuffer.wrap(plain).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            "CD001".toByteArray().copyInto(plain, 16 * 2048 + 1); order.putInt(16 * 2048 + 158, 18); order.putInt(16 * 2048 + 166, 2048)
            val name = "SYSTEM.CNF;1".toByteArray(); val text = "BOOT2 = cdrom0:\\$program;1\r\n".toByteArray(); val entry = 18 * 2048
            plain[entry] = (34 + name.size).toByte(); order.putInt(entry + 2, 19); order.putInt(entry + 10, text.size); plain[entry + 32] = name.size.toByte(); name.copyInto(plain, entry + 33); text.copyInto(plain, 19 * 2048)
            return ByteArray(20 * length).also { raw -> for (sector in 0 until 20) plain.copyInto(raw, sector * length + at, sector * 2048, (sector + 1) * 2048) }
        }
        put("ps2/Plain.iso", disc("SLUS_111.11"))
        put("ps2/Sheet.bin", disc("SLUS_222.22", 2352, 24)); put("ps2/Sheet.cue", "FILE \"Sheet.bin\" BINARY".toByteArray())
        put("ps2/Long (Disc 1).iso", disc("SLUS_333.33")); put("ps2/Long (Disc 2).iso", disc("SLUS_333.34")); put("ps2/Long.m3u", "Long (Disc 1).iso\nLong (Disc 2).iso".toByteArray())
        put("ps2/Both (Disc 1).bin", disc("SLUS_444.44", 2352, 16)); put("ps2/Both (Disc 1).cue", "FILE \"Both (Disc 1).bin\" BINARY".toByteArray()); put("ps2/Both (Disc 2).iso", disc("SLUS_444.45")); put("ps2/Both.m3u", "Both (Disc 1).cue\nBoth (Disc 2).iso".toByteArray())
        assertEquals(mapOf("Plain" to "SLUS-11111", "Sheet" to "SLUS-22222", "Long" to "SLUS-33333", "Both" to "SLUS-44444"), RomFolders.scan(top).associate { it.stem to PspDisc.ps2(File(it.firstDisc)) })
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
