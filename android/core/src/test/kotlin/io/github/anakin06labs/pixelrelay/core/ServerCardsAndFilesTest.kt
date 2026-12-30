package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The calls for memory cards and for game files, asked of a stand-in over HTTP on this computer: the lines of card saves,
 * sending and merging a card, and a game file fetched whole, in parts, and after a connection was lost.
 */
class ServerCardsAndFilesTest {
    private val game = CardGame(RemoteRom(9, "ps2", "Game"), "BASLUS-00001", 77)
    private fun line(id: String, file: Long, label: String = "Main", own: Boolean = true, snapshot: Long? = 5, hash: String = "ABCD") =
        """{"id":"$id","label":"$label","is_own":$own,"rom_file_id":$file""" +
            (if (snapshot == null) "" else ""","current_snapshot_id":$snapshot,"current":{"id":$snapshot,"channel_id":"$id","save":{"id":${snapshot * 10},"content_hash":"$hash","updated_at":"2026-02-01T08:00:00Z"},"device":{"name":"Nova"}}""") + "}"

    // ---- the lines of card saves ----

    @Test
    fun `a card game's save is the current one of this emulator's own line, and a game with no line or an empty one has none`() {
        var lines = "[" + line("other", 77, label = "Other") + "," + line("theirs", 77, own = false, snapshot = 4) + "," + line("mine", 77) + "]"
        StandInServer { says(200, lines) }.use { server ->
            assertEquals(ChannelSave("mine", 5, 50, "abcd", "Nova", Instant.parse("2026-02-01T08:00:00Z").toEpochMilli()), server.client().channelSave(game))
            assertEquals("GET /api/channels?rom_file_id=77", server.lines.single())
            // Another emulator's line of the same game is that emulator's save.
            assertEquals("other", server.client().forCards("Other").channelSave(game)!!.channelId)
            // No line of this account's own: the one of that name is gone by.
            lines = "[" + line("theirs", 77, own = false, snapshot = 4) + "]"
            assertEquals(4, server.client().channelSave(game)!!.snapshotId)
            for (none in listOf("[]", "[" + line("other", 77, label = "Other") + "]", "[" + line("mine", 77, snapshot = null) + "]", """[{"id":"mine","label":"Main","rom_file_id":77,"current":{"id":5}}]""")) {
                lines = none
                assertNull(server.client().channelSave(game), none)
            }
        }
    }

    @Test
    fun `a card game's save has the time it was sent, which the server says of the snapshot alone`() {
        StandInServer { says(200, """[{"id":"mine","label":"Main","is_own":true,"rom_file_id":77,"current":{"id":5,"channel_id":"mine","created_at":"2026-02-03T08:00:00Z","save":{"id":50,"content_hash":"ABCD"}}}]""") }.use { server ->
            assertEquals(Instant.parse("2026-02-03T08:00:00Z").toEpochMilli(), server.client().channelSave(game)!!.madeAt)
        }
    }

    @Test
    fun `the card saves of many games are asked for together, a hundred to a question, each game once`() {
        val games = (1L..150L).map { CardGame(RemoteRom(it, "ps2", "Game $it"), "CODE-$it", 1000 - it) } + CardGame(RemoteRom(999, "ps2", "Twice"), "CODE-1", 999)
        StandInServer { asked ->
            val files = Regex("rom_file_id=(\\d+)").findAll(asked.path).map { it.groupValues[1].toLong() }.toList()
            says(200, "[" + files.filter { it % 2 == 0L }.joinToString(",") { line("ch-$it", it, snapshot = it) } + "]")
        }.use { server ->
            val saves = server.client().channelSaves(games)
            assertEquals(2, server.asked.size)
            assertEquals(listOf(100, 50), server.asked.map { Regex("rom_file_id=").findAll(it.path).count() })
            assertEquals((850L..999L).filter { it % 2 == 0L }.toSet(), saves.keys)
            assertEquals(ChannelSave("ch-900", 900, 9000, "abcd", "Nova", Instant.parse("2026-02-01T08:00:00Z").toEpochMilli()), saves[900])
        }
    }

    @Test
    fun `one game gone from the server does not hide the card saves of the others`() {
        val games = listOf(CardGame(RemoteRom(1, "ps2", "A"), "A", 11), CardGame(RemoteRom(2, "ps2", "Gone"), "B", 12), CardGame(RemoteRom(3, "ps2", "C"), "C", 13))
        StandInServer { asked ->
            val files = Regex("rom_file_id=(\\d+)").findAll(asked.path).map { it.groupValues[1].toLong() }.toList()
            if (12L in files) says(404, """{"detail":"Rom file not found"}""") else says(200, "[" + files.joinToString(",") { line("ch-$it", it) } + "]")
        }.use { server ->
            assertEquals(setOf(11L, 13L), server.client().channelSaves(games).keys)
            assertEquals(4, server.asked.size)
            // The only game asked about being gone: no saves, and no error.
            assertTrue(server.client().channelSaves(listOf(games[1])).isEmpty())
            assertEquals(5, server.asked.size)
            assertTrue(server.client().channelSaves(emptyList()).isEmpty())
            assertEquals(5, server.asked.size)
        }
        // Any other trouble is trouble, for the whole question and for one game of it: "no saves there" would be acted on.
        StandInServer { says(503, """{"detail":"busy"}""") }.use { server -> assertEquals(503, assertFailsWith<RommException> { server.client().channelSaves(games) }.code) }
        StandInServer { asked -> if ("&" in asked.path) says(404, "{}") else says(500, "{}") }.use { server -> assertEquals(500, assertFailsWith<RommException> { server.client().channelSaves(games) }.code) }
        StandInServer { says(200, """{"detail":"later"}""") }.use { server -> assertFailsWith<RommException> { server.client().channelSaves(games) } }
    }

    @Test
    fun `the mark of the server's card saves changes when a game's current save does, and not with their order`() {
        val games = listOf(CardGame(RemoteRom(1, "ps2", "A"), "A", 11), CardGame(RemoteRom(3, "ps2", "C"), "C", 13))
        fun mark(vararg lines: String) = StandInServer { says(200, "[${lines.joinToString(",")}]") }.use { it.client().cardsMark(games) }
        assertEquals(mark(line("a", 11), line("c", 13)), mark(line("c", 13), line("a", 11)))
        assertTrue(mark(line("a", 11), line("c", 13)) != mark(line("a", 11), line("c", 13, snapshot = 6)))
        assertTrue(mark(line("a", 11)) != mark(line("a", 11), line("c", 13, snapshot = null)))
        // A line that names its current save only by the save itself is read the same.
        assertEquals(mark(line("a", 11)), mark("""{"id":"a","current":{"id":5}}"""))
    }

    @Test
    fun `a card game's versions are listed newest first with who sent each, and a game without a line has none`() {
        StandInServer { asked ->
            when {
                asked.path.startsWith("/api/channels") -> says(200, if ("rom_file_id=77" in asked.path) "[" + line("ch 1", 77) + "]" else "[]")
                "limit=3" in asked.path -> says(200, """{"detail":"no list"}""")
                else -> says(200, """{"items":[
                    {"id":5,"created_at":"2026-02-01T08:00:00Z","save":{"id":50,"content_hash":"ABCD","file_size_bytes":8192,"file_name":"card [2026-02-01_08-00-00-000].ps2"},"device":{"id":"me","name":"Nova"}},
                    {"id":7,"created_at":"2026-02-03T08:00:00Z","save":{"id":70},"device":{"id":"dev-2","name":"Duo"}},
                    {"id":6,"created_at":"2026-02-02T08:00:00Z"},
                    {"id":8,"created_at":"2026-02-03T08:00:00Z","save":{"id":80}}]}""")
            }
        }.use { server ->
            val versions = server.client().cardVersions(game, ownDeviceId = "me")
            assertEquals(listOf(80L, 70L, 50L), versions.map { it.saveId })
            assertEquals(listOf(null, "Duo", "Nova"), versions.map { it.device })
            assertEquals(listOf(false, false, true), versions.map { it.own })
            assertEquals(ServerVersion(50, "abcd", "2026-02-01T08:00:00Z", 8192, "Nova", null, true, "ch 1", 5, 9, "card.ps2"), versions[2])
            assertEquals(listOf("GET /api/channels?rom_file_id=77", "GET /api/snapshots?channel_id=ch%201&limit=20"), server.lines)
            // Asked as nobody, none is this device's.
            assertTrue(server.client().cardVersions(game).none { it.own })
            assertTrue(server.client().cardVersions(game, limit = 3).isEmpty())
            assertTrue(server.client().cardVersions(game.copy(fileId = 78)).isEmpty())
        }
    }

    // ---- a card sent, and a card merged ----

    @Test
    fun `a game's first card save starts this emulator's line, and a later one names the save it follows`() {
        val card = ByteArray(4_096) { (it % 200).toByte() }
        var moves = 0
        StandInServer { asked ->
            if ("device_id" in asked.path) says(201, """{"id":6,"channel_id":"new-line","save":{"id":60,"content_hash":"FFEE","updated_at":"2026-02-02T08:00:00Z"},"device":{"name":"Duo"}}""")
            else says(200, """{"id":7,"save":{"id":70,"content_hash":"aa"}}""")
        }.use { server ->
            val romm = server.client().forCards("NetherSX2").also { it.onMove = { moves++ } }
            assertEquals(ChannelSave("new-line", 6, 60, "ffee", "Duo", Instant.parse("2026-02-02T08:00:00Z").toEpochMilli()), romm.pushCard(game, card, expected = null, deviceId = "dev 1"))
            val first = server.asked.single()
            assertEquals("POST /api/snapshots?device_id=dev%201", first.line)
            val boundary = first.headers["content-type"]!!.substringAfter("multipart/form-data; boundary=")
            val parts = first.text.split("--$boundary")
            assertEquals(4, parts.size)
            assertTrue("name=\"manifest\"" in parts[1] && "Content-Type: application/json" in parts[1])
            val manifest = parts[1].substringAfter("\r\n\r\n").trimEnd()
            assertEquals("""{"rom_file_id":77,"label":"NetherSX2","expected_current_id":null,"save":{"hash":"${RommClient.md5(card)}","shape":"SINGLE","format":"native"},"emulator":"pcsx2"}""", manifest)
            assertTrue("name=\"save\"; filename=\"${game.rom.nameNoExtension}.ps2\"" in parts[2], parts[2].take(200)); assertTrue(game.rom.nameNoExtension.isNotEmpty())
            assertContentEquals(card, parts[2].substringAfter("\r\n\r\n").removeSuffix("\r\n").toByteArray(Charsets.ISO_8859_1))
            assertEquals("--\r\n", parts[3])

            // The next one says which save it was made from: the server refuses it when that is no longer the current one.
            val next = romm.pushCard(game, card, expected = ChannelSave("new-line", 6, 60, "ffee", null), deviceId = null)
            assertEquals(ChannelSave("new-line", 7, 70, "aa", null, null), next)
            assertEquals("POST /api/snapshots", server.lines.last())
            val second = server.asked.last().text
            assertTrue("\"channel_id\":\"new-line\",\"expected_current_id\":6," in second, second)
            assertFalse("\"label\"" in second)
            assertEquals(2, moves)
        }
    }

    @Test
    fun `a card the server's save has moved on from is set aside there and not stored, and any other refusal is an error`() {
        val card = ByteArray(64) { 3 }
        StandInServer { says(409, """{"detail":"expected_current_id does not match"}""") }.use { server ->
            assertNull(server.client().pushCard(game, card, ChannelSave("ch", 5, 50, "aa", null), "dev-1"))
        }
        StandInServer { says(422, """{"detail":"not a memory card"}""") }.use { server ->
            val error = assertFailsWith<RommException> { server.client().pushCard(game, card, null, "dev-1") }
            assertEquals(422, error.code); assertEquals("the server answered 422: not a memory card", error.message)
        }
        // "Stored", with nothing said of what was stored, is not gone by.
        StandInServer { says(201, """{"id":6}""") }.use { server ->
            assertEquals("the server stored the card but did not describe its save", assertFailsWith<RommException> { server.client().pushCard(game, card, null, "dev-1") }.message)
        }
    }

    @Test
    fun `the server puts one game's save into the card it is sent, and what it gives back is the card`() {
        val card = ByteArray(2_048) { (it % 100).toByte() }; val merged = ByteArray(2_048) { (it % 90).toByte() }
        StandInServer { asked -> if ("/api/saves/50/" in asked.path) StandInAnswer(200, merged) else says(404, """{"detail":"Save not found"}""") }.use { server ->
            val save = ChannelSave("ch", 5, 50, "aa", null)
            assertContentEquals(merged, server.client().mergeIntoCard(save, card, "dev 1"))
            val asked = server.asked.single()
            assertEquals("POST /api/saves/50/content?core=pcsx2_standalone&container_path=memcards%2FMcd001.ps2&device_id=dev%201", asked.line)
            assertTrue("name=\"container\"; filename=\"card.ps2\"" in asked.text)
            assertContentEquals(card, asked.text.substringAfter("\r\n\r\n").substringBeforeLast("\r\n--").toByteArray(Charsets.ISO_8859_1))
            assertTrue(asked.headers["accept"] != "application/json")
            assertContentEquals(merged, server.client().mergeIntoCard(save, card, null))
            assertEquals("POST /api/saves/50/content?core=pcsx2_standalone&container_path=memcards%2FMcd001.ps2", server.lines.last())
            assertEquals(404, assertFailsWith<RommException> { server.client().mergeIntoCard(save.copy(saveId = 51), card, null) }.code)
        }
    }

    @Test
    fun `the PS2 games are those the server read a save code from, and a game listed without its files is asked about by itself`() {
        StandInServer { asked ->
            when {
                asked.path.startsWith("/api/roms?") && "offset=0" in asked.path -> says(200, """{"items":[
                    {"id":1,"fs_name_no_ext":"With files","save_target":"BASLUS-00001","files":[{"id":101},{"id":102}]},
                    {"id":2,"fs_name_no_ext":"No code","save_target":" ","files":[{"id":201}]},
                    {"id":3,"fs_name_no_ext":"Files asked for","save_target":"BASLUS-00003","files":[]}],"total":5}""")
                asked.path.startsWith("/api/roms?") -> says(200, """{"items":[{"id":4,"fs_name_no_ext":"No files at all","save_target":"BASLUS-00004"},{"id":5,"fs_name_no_ext":"Never a code"}],"total":5}""")
                asked.path == "/api/roms/3" -> says(200, """{"id":3,"files":[{"id":301}]}""")
                asked.path == "/api/roms/4" -> says(200, """{"id":4,"files":[]}""")
                else -> says(404, "{}")
            }
        }.use { server ->
            val ps2 = RemotePlatform(6, "ps2", "PlayStation 2", 5)
            assertEquals(listOf(CardGame(RemoteRom(1, "ps2", "With files"), "BASLUS-00001", 101), CardGame(RemoteRom(3, "ps2", "Files asked for"), "BASLUS-00003", 301)), server.client().cardGames(ps2))
            assertEquals(listOf("offset=0", "offset=3"), server.lines.filter { "/api/roms?" in it }.map { Regex("offset=\\d+").find(it)!!.value })
            assertTrue(server.asked.first().path.let { "platform_ids=6" in it && "with_files=true" in it })
            assertEquals(listOf("GET /api/roms/3", "GET /api/roms/4"), server.lines.filter { "/api/roms/" in it })
        }
    }

    // ---- game files ----

    private val whole = ByteArray(700_000) { (it * 31 % 251).toByte() }
    private fun folder(): File = Files.createTempDirectory("fetched").toFile()

    /** Answers as a server that hands over a file, or the rest of one that was asked for from some byte on. */
    private fun file(asked: StandInAsked, bytes: ByteArray = whole, parts: Boolean = true): StandInAnswer {
        val range = asked.headers["range"]?.removePrefix("bytes=")?.split('-') ?: return StandInAnswer(200, bytes)
        if (!parts) return StandInAnswer(200, bytes)
        val from = range[0].toInt()
        if (from >= bytes.size) return says(416, "")
        val to = range[1].toIntOrNull()?.coerceAtMost(bytes.size - 1) ?: (bytes.size - 1)
        return StandInAnswer(206, bytes.copyOfRange(from, to + 1))
    }

    @Test
    fun `a game is fetched whole into its file under its own name, and the count of what arrived ends at its size`() {
        StandInServer { file(it) }.use { server ->
            val to = File(folder(), "My Game (USA).gba"); val counted = mutableListOf<Long>()
            server.client().downloadRom(RemoteRom(3, "gba", "My Game (USA)", "My Game (USA).gba", whole.size.toLong()), to) { counted += it }
            assertContentEquals(whole, to.readBytes())
            assertEquals("GET /api/roms/3/content/My%20Game%20%28USA%29.gba", server.lines.single())
            assertNull(server.asked.single().headers["range"])
            assertEquals(whole.size.toLong(), counted.last()); assertEquals(counted.sorted(), counted)
            // A game listed by an older version of the app has no file name: it is asked for by the name it goes by.
            server.client().downloadRom(RemoteRom(4, "gba", "Old List"), File(folder(), "Old List"))
            assertEquals("GET /api/roms/4/content/Old%20List", server.lines.last())
        }
    }

    @Test
    fun `a game that is here already is not fetched again`() {
        StandInServer { file(it) }.use { server ->
            val to = File(folder(), "Game.gba").apply { writeBytes(whole) }; val counted = mutableListOf<Long>()
            server.client().downloadRom(RemoteRom(3, "gba", "Game", "Game.gba", whole.size.toLong()), to) { counted += it }
            assertTrue(server.asked.isEmpty()); assertEquals(listOf(whole.size.toLong()), counted)
        }
    }

    @Test
    fun `a game partly here goes on from what is there, and is fetched whole when the server sends the whole or says that part is no part of it`() {
        val rom = RemoteRom(3, "gba", "Game", "Game.gba", whole.size.toLong())
        StandInServer { file(it) }.use { server ->
            val to = File(folder(), "Game.gba").apply { writeBytes(whole.copyOf(300_000)) }; val counted = mutableListOf<Long>()
            server.client().downloadRom(rom, to) { counted += it }
            assertContentEquals(whole, to.readBytes())
            assertEquals("bytes=300000-", server.asked.single().headers["range"])
            // The count goes on from what was there, and does not start again.
            assertTrue(counted.first() > 300_000); assertEquals(whole.size.toLong(), counted.last())
        }
        // A server that sends the whole file whatever was asked for: the file is the whole, not the part with the whole behind it.
        StandInServer { file(it, parts = false) }.use { server ->
            val to = File(folder(), "Game.gba").apply { writeBytes(whole.copyOf(300_000)) }; val counted = mutableListOf<Long>()
            server.client().downloadRom(rom, to) { counted += it }
            assertContentEquals(whole, to.readBytes()); assertEquals(whole.size.toLong(), counted.last())
        }
        // What is here is of another file, longer than the server's: asked for from there, the server says it has no such part.
        val shorter = whole.copyOf(200_000)
        StandInServer { asked -> if (asked.headers["range"] != null) says(416, "") else StandInAnswer(200, shorter) }.use { server ->
            val to = File(folder(), "Game.gba").apply { writeBytes(whole.copyOf(300_000)) }
            server.client().downloadRom(rom, to)
            assertContentEquals(shorter, to.readBytes())
            assertEquals(listOf("bytes=300000-", null), server.asked.map { it.headers["range"] })
        }
        // More here than the server says the game has, or a size the server does not give: from the start.
        StandInServer { file(it) }.use { server ->
            val to = File(folder(), "Game.gba").apply { writeBytes(ByteArray(whole.size + 5)) }
            server.client().downloadRom(rom, to)
            val unknown = File(folder(), "Game.gba").apply { writeBytes(whole.copyOf(300_000)) }
            server.client().downloadRom(rom.copy(sizeBytes = 0), unknown)
            assertContentEquals(whole, to.readBytes()); assertContentEquals(whole, unknown.readBytes())
            assertTrue(server.asked.all { it.headers["range"] == null })
        }
    }

    @Test
    fun `a game the server does not hand over is an error with its number, and nothing is written for it`() {
        for (code in listOf(404, 403, 500, 416)) StandInServer { says(code, """{"detail":"no"}""") }.use { server ->
            val to = File(folder(), "Game.gba")
            val error = assertFailsWith<RommException> { server.client().downloadRom(RemoteRom(3, "gba", "Game", "Game.gba", 100), to) }
            assertEquals(code, error.code); assertEquals("the server answered $code", error.message)
            assertFalse(to.exists())
            assertEquals(1, server.asked.size)
        }
    }

    @Test
    fun `a connection lost in the middle of a game keeps what arrived, and the next try goes on from there`() {
        val rom = RemoteRom(3, "gba", "Game", "Game.gba", whole.size.toLong())
        // Cut as a network that went away cuts it, and closed as a server that stopped closes it.
        for (reset in listOf(true, false)) {
            val to = File(folder(), "Game.gba")
            DroppingServer(promised = whole.size, sent = whole.copyOf(250_000), reset = reset).use { dropping ->
                val fetched = runCatching { RommClient(dropping.url, "rmm_test").downloadRom(rom, to) }
                if (reset) assertTrue(fetched.exceptionOrNull() is IOException, "a connection that was cut: ${fetched.exceptionOrNull()}")
            }
            val arrived = to.length()
            assertTrue(arrived in 1..250_000, "arrived: $arrived")
            assertContentEquals(whole.copyOf(arrived.toInt()), to.readBytes())
            StandInServer { file(it) }.use { server ->
                server.client().downloadRom(rom, to)
                assertEquals("bytes=$arrived-", server.asked.single().headers["range"])
                assertContentEquals(whole, to.readBytes())
            }
        }
    }

    @Test
    fun `one file of a game kept as a folder is asked for by its number, and goes on from what is there of it`() {
        StandInServer { file(it) }.use { server ->
            val to = File(folder(), "Disc 1.chd").apply { writeBytes(whole.copyOf(1_000)) }
            server.client().downloadRomFile(RemoteRom(4, "psx", "Game (Disc Set)", "Game (Disc Set)"), RemoteFile(42, "Disc 1.chd", "discs", whole.size.toLong()), to)
            assertContentEquals(whole, to.readBytes())
            assertEquals("GET /api/roms/4/content/Disc%201.chd?file_ids=42", server.lines.single())
            assertEquals("bytes=1000-", server.asked.single().headers["range"])
        }
    }

    @Test
    fun `a piece of a game file is exactly the bytes asked for, also from a server that sends the whole file all the same`() {
        val rom = RemoteRom(3, "gba", "Game", "Game.gba", whole.size.toLong())
        for (parts in listOf(true, false)) StandInServer { file(it, parts = parts) }.use { server ->
            val pieces = server.client().pieces()
            assertContentEquals(whole.copyOfRange(400_000, 400_064), pieces.piece(rom, null, 400_000, 64), "parts: $parts")
            assertContentEquals(whole.copyOfRange(0, 16), pieces.piece(rom, null, 0, 16))
            assertContentEquals(whole.copyOfRange(whole.size - 8, whole.size), pieces.piece(rom, null, whole.size - 8L, 8))
            assertEquals(listOf("bytes=400000-400063", "bytes=0-15", "bytes=${whole.size - 8}-${whole.size - 1}"), server.asked.map { it.headers["range"] })
            assertEquals("GET /api/roms/3/content/Game.gba", server.lines.first())
            // Of one file of a game kept as a folder.
            assertContentEquals(whole.copyOfRange(10, 20), pieces.piece(rom, RemoteFile(42, "Disc 1.chd", "discs", whole.size.toLong()), 10, 10))
            assertEquals("GET /api/roms/3/content/Disc%201.chd?file_ids=42", server.lines.last())
        }
        // The same without a connection between, for a transport that gives a whole answer at once.
        val asked = mutableListOf<Map<String, String>>()
        val direct = RommClient("http://192.0.2.10", "rmm_test", HttpTransport { _, _, headers, _ -> asked += headers; HttpResponse(200, whole) })
        assertContentEquals(whole.copyOfRange(123, 133), direct.pieces().piece(rom, null, 123, 10))
        assertEquals("bytes=123-132", asked.single()["Range"]); assertFalse("Accept" in asked.single())
    }

    @Test
    fun `a page in place of the file, a file that ends too soon, or a refusal is no piece of the game`() {
        val rom = RemoteRom(3, "gba", "Game", "Game.gba", 1_000)
        for (page in listOf("<!DOCTYPE html><html><body>Sign in</body></html>", "  \n<html><head></head></html>")) StandInServer { says(200, page) }.use { server ->
            assertEquals("the server sent a page and not the file", assertFailsWith<IOException> { server.client().pieces().piece(rom, null, 0, 8) }.message)
        }
        // A real piece that happens to begin like a page is the game's own bytes: only a whole answer is looked at.
        val looksLike = "<html> is how this game begins".toByteArray()
        StandInServer { asked -> if (asked.headers["range"] == "bytes=0-5") StandInAnswer(206, looksLike.copyOf(6)) else says(404, "") }.use { server ->
            assertContentEquals(looksLike.copyOf(6), server.client().pieces().piece(rom, null, 0, 6))
        }
        StandInServer { StandInAnswer(206, ByteArray(5)) }.use { server ->
            assertEquals("the server sent less than was asked for", assertFailsWith<IOException> { server.client().pieces().piece(rom, null, 100, 8) }.message)
        }
        StandInServer { StandInAnswer(200, ByteArray(104)) }.use { server -> assertFailsWith<IOException> { server.client().pieces().piece(rom, null, 100, 8) } }
        StandInServer { says(404, """{"detail":"Rom not found"}""") }.use { server ->
            assertEquals(404, assertFailsWith<RommException> { server.client().pieces().piece(rom, null, 0, 8) }.code)
        }
        StandInServer { asked -> if (asked.path == "/api/roms/3") says(200, """{"id":3,"files":[{"id":31,"file_name":"Game.gba","file_size_bytes":1000}]}""") else says(404, "") }.use { server ->
            assertEquals(listOf(RemoteFile(31, "Game.gba", "", 1_000)), server.client().pieces().files(3))
        }
    }

    // ---- the connection itself ----

    @Test
    fun `what is sent arrives as it was sent, and an answer that is an error is given with its number and its words`() {
        StandInServer { asked -> if (asked.method == "POST") StandInAnswer(201, asked.body.reversedArray()) else if (asked.path == "/empty") says(204) else says(418, "short and stout") }.use { server ->
            val transport = UrlConnectionTransport(5_000)
            val body = ByteArray(100_000) { (it % 256).toByte() }
            val stored = transport.send("POST", server.url + "/api/anything?x=1", mapOf("X-Made-Up" to "yes", "Content-Type" to "application/octet-stream"), body)
            assertEquals(201, stored.code); assertContentEquals(body.reversedArray(), stored.body)
            assertEquals("yes", server.asked.single().headers["x-made-up"]); assertEquals("/api/anything?x=1", server.asked.single().path)
            assertContentEquals(body, server.asked.single().body)
            val refused = transport.send("GET", server.url + "/teapot", emptyMap(), null)
            assertEquals(418, refused.code); assertEquals("short and stout", refused.text)
            val empty = transport.send("GET", server.url + "/empty", emptyMap(), null)
            assertEquals(204, empty.code); assertEquals(0, empty.body.size)
        }
    }

    @Test
    fun `a large answer is written as it comes, into what is there when the server gives a part and afresh when it gives the whole`() {
        StandInServer { asked -> if (asked.path == "/gone") says(404, "no") else file(asked, parts = asked.path != "/whole") }.use { server ->
            val transport = UrlConnectionTransport(5_000)
            fun fetch(path: String, from: Long): Triple<Int, Boolean?, Pair<ByteArray, List<Long>>> {
                val out = java.io.ByteArrayOutputStream(); var wentOn: Boolean? = null; val counted = mutableListOf<Long>()
                val code = transport.download(server.url + path, mapOf("X-Made-Up" to "yes"), from, { goOn -> wentOn = goOn; out }, { counted += it })
                return Triple(code, wentOn, out.toByteArray() to counted)
            }
            fetch("/part", 0).let { (code, wentOn, got) -> assertEquals(200, code); assertEquals(false, wentOn); assertContentEquals(whole, got.first); assertEquals(whole.size.toLong(), got.second.last()) }
            fetch("/part", 650_000).let { (code, wentOn, got) ->
                assertEquals(206, code); assertEquals(true, wentOn); assertContentEquals(whole.copyOfRange(650_000, whole.size), got.first)
                assertTrue(got.second.first() > 650_000); assertEquals(whole.size.toLong(), got.second.last())
            }
            fetch("/whole", 650_000).let { (code, wentOn, got) -> assertEquals(200, code); assertEquals(false, wentOn); assertContentEquals(whole, got.first); assertEquals(whole.size.toLong(), got.second.last()) }
            // Nothing is opened for an answer that is no file.
            fetch("/gone", 0).let { (code, wentOn, got) -> assertEquals(404, code); assertNull(wentOn); assertTrue(got.second.isEmpty()) }
            assertEquals(listOf(null, "bytes=650000-", "bytes=650000-", null), server.asked.map { it.headers["range"] })
            assertTrue(server.asked.all { it.headers["x-made-up"] == "yes" })
        }
    }

    @Test
    fun `a transport that gives a whole answer at once writes a part into what is there, and nothing for an answer that is no file`() {
        val sent = mutableListOf<Map<String, String>>()
        var code = 206
        val transport = HttpTransport { _, _, headers, _ -> sent += headers; HttpResponse(code, byteArrayOf(7, 8, 9)) }
        fun fetch(from: Long): Triple<Int, Boolean?, List<Long>> {
            var wentOn: Boolean? = null; val counted = mutableListOf<Long>()
            return Triple(transport.download("http://192.0.2.10/file", mapOf("A" to "b"), from, { goOn -> wentOn = goOn; java.io.ByteArrayOutputStream() }, { counted += it }), wentOn, counted)
        }
        assertEquals(Triple(206, true, listOf(103L)), fetch(100))
        code = 200; assertEquals(Triple(200, false, listOf(3L)), fetch(100))
        code = 404; assertEquals(Triple(404, null, emptyList()), fetch(0))
        assertEquals(listOf(mapOf("A" to "b", "Range" to "bytes=100-"), mapOf("A" to "b", "Range" to "bytes=100-"), mapOf("A" to "b")), sent)
    }
}
