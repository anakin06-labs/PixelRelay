package io.github.anakin06labs.pixelrelay.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Every call the app makes of the server, asked of a stand-in over HTTP on this computer: what is sent, what is read from
 * the answer, and what an answer that is an error becomes.
 */
class ServerCallsTest {
    private fun save(id: Long, rom: Long, hash: String?, at: String, slot: String = "autosave", more: String = "") =
        """{"id":$id,"rom_id":$rom,"slot":"$slot",${if (hash == null) "" else "\"content_hash\":\"$hash\","}"updated_at":"$at","file_name":"Game [2026-01-31_10-20-30-400].srm","file_size_bytes":${id * 10}$more}"""

    // ---- pairing ----

    @Test
    fun `a pairing code is asked for without a token, and what the server leaves out takes the usual values`() {
        StandInServer { says(200, """{"device_code":"dc","user_code":"WXYZ","verification_path_complete":"/pair?user_code=WXYZ"}""") }.use { server ->
            val start = server.client(token = null).startPairing("made-up-id", "Handheld", "0.3.0")
            assertEquals(PairingStart("dc", "WXYZ", server.url + "/pair?user_code=WXYZ", 600, 5), start)
            val asked = server.asked.single()
            assertEquals("POST /api/auth/device/init", asked.line)
            assertNull(asked.headers["authorization"])
            assertEquals("application/json", asked.headers["content-type"])
            for (part in listOf("\"client_device_identifier\":\"made-up-id\"", "\"name\":\"Handheld\"", "\"client\":\"PixelRelay\"", "\"platform\":\"android\"", "\"client_version\":\"0.3.0\"")) assertTrue(part in asked.text, asked.text)
        }
    }

    @Test
    fun `a server too old to pair a device answers that it has no such page, and that is an error with its number`() {
        StandInServer { says(404, """{"detail":"Not Found"}""") }.use { server ->
            val error = assertFailsWith<RommException> { server.client(token = null).startPairing("made-up-id", "Handheld", "0.3.0") }
            assertEquals(404, error.code)
            assertEquals("the server answered 404: Not Found", error.message)
        }
        // An answer that is no pairing code at all is not taken for one.
        StandInServer { says(200, """{"user_code":"WXYZ"}""") }.use { server ->
            val error = assertFailsWith<RommException> { server.client(token = null).startPairing("made-up-id", "Handheld", "0.3.0") }
            assertEquals("the server's answer has no 'device_code'", error.message)
        }
    }

    @Test
    fun `an approved code gives the token, the device and what it may do, and an answer the app does not know is an error`() {
        StandInServer { says(200, """{"access_token":"rmm_new","device_id":"dev-7","scopes":["roms.read","assets.write"]}""") }.use { server ->
            assertEquals(PairingStatus.Approved("rmm_new", "dev-7", listOf("roms.read", "assets.write")), server.client(token = null).pollPairing("dc"))
            assertEquals("POST /api/auth/device/token", server.lines.single())
            assertEquals("""{"device_code":"dc"}""", server.asked.single().text)
        }
        for ((code, body, said) in listOf(
            Triple(400, """{"detail":"invalid_grant"}""", "the server answered 400: invalid_grant"),
            Triple(500, "<html>Bad gateway</html>", "the server answered 500"),
            Triple(422, """{"detail":[{"msg":"field required"}]}""", """the server answered 422: [{"msg":"field required"}]"""),
        )) StandInServer { says(code, body) }.use { server ->
            val error = assertFailsWith<RommException> { server.client(token = null).pollPairing("dc") }
            assertEquals(code, error.code); assertEquals(said, error.message)
        }
    }

    // ---- what goes wrong ----

    @Test
    fun `a call that needs a paired device is not made without one`() {
        StandInServer { says(200, "[]") }.use { server ->
            val unpaired = server.client(token = null)
            for (ask in listOf<() -> Any?>({ unpaired.platforms() }, { unpaired.currentSaves() }, { unpaired.states() }, { unpaired.downloadSave(1, null) }, { unpaired.uploadSave(1, "a.srm", byteArrayOf(1), null, null) }, { unpaired.startScan(listOf(1)) }))
                assertFailsWith<IllegalArgumentException> { ask() }
            assertTrue(server.asked.isEmpty(), "asked: ${server.lines}")
        }
    }

    @Test
    fun `a refused question is an error with the server's number and reason, and never the token`() {
        StandInServer { asked -> if (asked.method == "GET") says(401, """{"detail":"Not authenticated"}""") else says(403, """{"detail":"Forbidden"}""") }.use { server ->
            val romm = server.client()
            val asks = listOf<Pair<Int, () -> Any?>>(
                401 to { romm.platforms() }, 401 to { romm.roms(RemotePlatform(1, "gba", "GBA", 0)) }, 401 to { romm.currentSaves() }, 401 to { romm.savesMark() },
                401 to { romm.newestOf(1) { true } }, 401 to { romm.states() }, 401 to { romm.statesOf(1) }, 401 to { romm.downloadSave(1, "dev") }, 401 to { romm.downloadState(1) },
                401 to { romm.romFiles(1) }, 401 to { romm.taskEnded("t") }, 401 to { romm.allVersions(1) }, 401 to { romm.pinSave(1, 2) },
                403 to { romm.startScan(listOf(1)) }, 403 to { romm.confirmHolds(1, "dev", "aa") }, 403 to { romm.uploadState(1, "a.state", byteArrayOf(1), null, null) },
                403 to { romm.uploadSave(1, "a.srm", byteArrayOf(1), null, null) },
            )
            for ((code, ask) in asks) {
                val error = assertFailsWith<RommException> { ask() }
                assertEquals(code, error.code)
                assertTrue(error.message!!.endsWith(if (code == 401) ": Not authenticated" else ": Forbidden"), error.message)
                assertFalse(StandInServer.TOKEN in error.message!!)
            }
            // The token went with every one of them, and nowhere but in its own header.
            assertTrue(server.asked.all { it.headers["authorization"] == "Bearer ${StandInServer.TOKEN}" && StandInServer.TOKEN !in it.path })
        }
    }

    @Test
    fun `an answer with a part missing is an error that names the part`() {
        StandInServer { says(200, """[{"fs_slug":"gba","name":"Game Boy Advance"}]""") }.use { server ->
            assertEquals("the server's answer has no 'id'", assertFailsWith<RommException> { server.client().platforms() }.message)
        }
        StandInServer { says(200, """{"items":[{"id":"not a number","rom_id":1,"slot":"autosave","content_hash":"aa"}]}""") }.use { server ->
            assertEquals("the server's answer has no 'id'", assertFailsWith<RommException> { server.client().currentSaves() }.message)
        }
    }

    @Test
    fun `the server is not followed to another address`() {
        StandInServer { asked -> if (asked.path == "/api/platforms") StandInAnswer(302, headers = mapOf("Location" to "/elsewhere")) else says(200, "[]") }.use { server ->
            assertEquals(302, assertFailsWith<RommException> { server.client().platforms() }.code)
            assertEquals(listOf("GET /api/platforms"), server.lines)
        }
    }

    // ---- systems and games ----

    @Test
    fun `a system goes by the name the user gave it on the server, and by its own when that is empty`() {
        StandInServer {
            says(200, """[{"id":1,"fs_slug":"gba","name":"Game Boy Advance","custom_name":"My GBA","rom_count":12},
                {"id":2,"fs_slug":"snes","name":"Super Nintendo","custom_name":"  "},{"id":3,"fs_slug":"n64","name":"Nintendo 64","custom_name":null}]""")
        }.use { server ->
            assertEquals(listOf(RemotePlatform(1, "gba", "My GBA", 12), RemotePlatform(2, "snes", "Super Nintendo", 0), RemotePlatform(3, "n64", "Nintendo 64", 0)), server.client().platforms())
            assertEquals("application/json", server.asked.single().headers["accept"])
        }
    }

    @Test
    fun `a game of one file goes by its name without the ending, and a game kept as a folder by the folder's whole name`() {
        StandInServer {
            says(200, """{"items":[
                {"id":1,"fs_name":"One (USA).gba","fs_name_no_ext":"One (USA)","has_simple_single_file":true,"fs_size_bytes":64,"md5_hash":"ab12","path_cover_small":"roms/1/cover.png"},
                {"id":2,"fs_name":"Two v1.5","fs_name_no_ext":"Two v1","has_simple_single_file":false,"md5_hash":" ","path_cover_small":""},
                {"id":3,"fs_name":"Three.bin","fs_name_no_ext":"Three","has_multiple_files":true},
                {"id":4,"fs_name":"Four.bin","fs_name_no_ext":"Four","has_multiple_files":false},
                {"id":5,"fs_name_no_ext":"Five","has_simple_single_file":false}],"total":5}""")
        }.use { server ->
            val roms = server.client().roms(RemotePlatform(8, "gba", "GBA", 5))
            assertEquals(listOf("One (USA)", "Two v1.5", "Three.bin", "Four", "Five"), roms.map { it.nameNoExtension })
            assertEquals(listOf(true, false, false, true, false), roms.map { it.singleFile })
            assertEquals(RemoteRom(1, "gba", "One (USA)", "One (USA).gba", 64, "ab12", "roms/1/cover.png", true), roms[0])
            // A checksum or a cover that is only blanks is none.
            assertNull(roms[1].md5); assertNull(roms[1].cover); assertEquals(0, roms[1].sizeBytes)
            assertEquals(1, server.asked.size)
        }
    }

    @Test
    fun `the list of games ends at an empty page, and at a page that gives no total`() {
        // The server says there are more than it then gives: the empty page ends it, and it is not asked without end.
        StandInServer { asked -> if ("offset=0" in asked.path) says(200, """{"items":[{"id":1,"fs_name_no_ext":"A"}],"total":9}""") else says(200, """{"items":[],"total":9}""") }.use { server ->
            assertEquals(1, server.client().roms(RemotePlatform(8, "gba", "GBA", 9), pageSize = 1).size)
            assertEquals(2, server.asked.size)
            assertTrue("limit=1&offset=1&" in server.asked[1].path, server.asked[1].path)
        }
        StandInServer { says(200, """{"items":[{"id":1,"fs_name_no_ext":"A"},{"id":2,"fs_name_no_ext":"B"}]}""") }.use { server ->
            assertEquals(listOf(1L, 2L), server.client().roms(RemotePlatform(8, "gba", "GBA", 2), pageSize = 2).map { it.id })
            assertEquals(1, server.asked.size)
        }
    }

    @Test
    fun `a game's files are listed by their place below the game's own folder, without the ones the server has lost`() {
        StandInServer {
            says(200, """{"id":4,"fs_path":"roms/psx","fs_name":"Game (Disc Set)","files":[
                {"id":41,"file_name":"Game.m3u","file_path":"roms/psx/Game (Disc Set)","file_size_bytes":30,"md5_hash":"aa"},
                {"id":42,"file_name":"Disc 1.chd","file_path":"/roms/psx/Game (Disc Set)/discs/","file_size_bytes":500,"md5_hash":""},
                {"id":43,"file_name":"Gone.chd","file_path":"roms/psx/Game (Disc Set)/discs","missing_from_fs":true}]}""")
        }.use { server ->
            assertEquals(listOf(RemoteFile(41, "Game.m3u", "", 30, "aa"), RemoteFile(42, "Disc 1.chd", "discs", 500, null)), server.client().romFiles(4))
            assertEquals("discs/Disc 1.chd", server.client().romFiles(4)[1].path)
            assertEquals("GET /api/roms/4", server.lines.first())
        }
        // A game with no list of files has none.
        StandInServer { says(200, """{"id":4}""") }.use { server -> assertTrue(server.client().romFiles(4).isEmpty()) }
    }

    @Test
    fun `the server is asked to look at its games folder again for the systems named, and the job is over when it ended either way`() {
        var status = "queued"
        StandInServer { asked -> if (asked.method == "POST") says(202, """{"task_id":"job-1"}""") else says(200, if (status.isEmpty()) "{}" else """{"status":"$status"}""") }.use { server ->
            assertEquals("job-1", server.client().startScan(listOf(3, 9)))
            assertEquals("POST /api/tasks/scan", server.lines.single())
            assertEquals("""{"type":"quick","platforms":[3,9]}""", server.asked.single().text)
            val ended = listOf("queued", "started", "", "finished", "failed", "stopped", "canceled").associateWith { status = it; server.client().taskEnded("job-1") }
            assertEquals(mapOf("queued" to false, "started" to false, "" to false, "finished" to true, "failed" to true, "stopped" to true, "canceled" to true), ended)
            assertEquals("GET /api/tasks/job-1", server.lines.last())
        }
        StandInServer { says(200, """{"status":"queued"}""") }.use { server ->
            assertEquals("the server's answer has no 'task_id'", assertFailsWith<RommException> { server.client().startScan(listOf(3)) }.message)
        }
    }

    // ---- saves ----

    @Test
    fun `the server's saves are read by line, the newest of each game, and one without a checksum is passed over`() {
        val list = listOf(
            save(1, 9, "AA11", "2026-01-01T10:00:00Z", more = ""","origin_device_id":"dev-1","channel_id":"ch-1""""),
            save(2, 9, "bb22", "2026-01-02T10:00:00Z"),
            save(3, 9, null, "2026-01-03T10:00:00Z"),
            save(4, 9, "cc33", "2026-01-04T10:00:00Z", slot = "dolphin"),
            save(5, 7, "dd44", "2026-01-01T10:00:00Z", slot = ""),
            save(6, 7, "ee55", "2026-01-01T10:00:00Z", slot = "melonds"),
        ).joinToString(",")
        StandInServer { says(200, """{"items":[$list]}""") }.use { server ->
            val romm = server.client()
            val byLine = romm.currentSavesBySlot { it != "melonds" }
            assertEquals(setOf("autosave", "dolphin"), byLine.keys)
            assertEquals(RemoteSave(2, 9, "bb22", "2026-01-02T10:00:00Z", "Game [2026-01-31_10-20-30-400].srm", 20, null, null), byLine["autosave"]!![9])
            assertEquals(4, byLine["dolphin"]!![9]!!.id)
            assertEquals(Instant.parse("2026-01-02T10:00:00Z").toEpochMilli(), byLine["autosave"]!![9]!!.madeAt)
            // Another emulator's line is its own save of the same game.
            assertEquals(2, romm.currentSaves()[9]!!.id)
            assertEquals(4, romm.inSlot("dolphin").currentSaves()[9]!!.id)
            assertTrue(romm.inSlot("ppsspp").currentSaves().isEmpty())
            assertEquals(listOf("GET /api/saves"), server.lines.distinct())
        }
        StandInServer { says(200, "[${save(1, 9, "AA11", "2026-01-01T10:00:00Z", more = ""","origin_device_id":"dev-1","channel_id":"ch-1"""")}]") }.use { server ->
            assertEquals(RemoteSave(1, 9, "aa11", "2026-01-01T10:00:00Z", "Game [2026-01-31_10-20-30-400].srm", 10, "dev-1", "ch-1"), server.client().currentSaves()[9])
        }
    }

    @Test
    fun `the newest save of one game is asked for by that game alone, and another game's or another line's is not it`() {
        val list = listOf(save(1, 9, "aa", "2026-01-01T10:00:00Z"), save(2, 9, "bb", "2026-01-05T10:00:00Z", slot = "dolphin"), save(3, 8, "cc", "2026-01-09T10:00:00Z"), save(4, 9, "dd", "2026-01-03T10:00:00Z", slot = "")).joinToString(",")
        StandInServer { says(200, "[$list]") }.use { server ->
            assertEquals(1, server.client().newestOf(9) { it == "autosave" }!!.id)
            assertEquals(2, server.client().newestOf(9) { true }!!.id)
            assertNull(server.client().newestOf(9) { it == "ppsspp" })
            assertNull(server.client().newestOf(5) { true })
            assertEquals(listOf("GET /api/saves?rom_id=9", "GET /api/saves?rom_id=5"), server.lines.distinct())
        }
    }

    @Test
    fun `the mark of the server's saves changes when a save is added or replaced, and not with the order they are listed in`() {
        fun mark(vararg saves: String) = StandInServer { says(200, "[${saves.joinToString(",")}]") }.use { it.client().savesMark() }
        val one = save(1, 9, "aa", "2026-01-01T10:00:00Z"); val two = save(2, 9, "bb", "2026-01-02T10:00:00Z")
        assertEquals(mark(one, two), mark(two, one))
        assertTrue(mark(one) != mark(one, two))
        assertTrue(mark(one, two) != mark(one, save(2, 9, "cc", "2026-01-02T10:00:00Z")))
        assertEquals(32, mark().length)
    }

    @Test
    fun `a save is sent to its emulator's line, with overwrite only when that was chosen, and a name with a quote in it stays one name`() {
        StandInServer { says(201, """{"id":77}""") }.use { server ->
            val data = byteArrayOf(5, 6, 7, 8)
            assertEquals(UploadResult.Stored(77), server.client().inSlot("dolphin").uploadSave(9, "Say \"hi\".sav", data, null, null, overwrite = true))
            val asked = server.asked.single()
            assertEquals("POST /api/saves?rom_id=9&emulator=retroarch&slot=dolphin&content_hash=${RommClient.md5(data)}&overwrite=true", asked.line)
            assertTrue("name=\"saveFile\"; filename=\"Say %22hi%22.sav\"\r\n" in asked.text, asked.text)
            val boundary = asked.headers["content-type"]!!.substringAfter("boundary=")
            assertTrue(asked.text.startsWith("--$boundary\r\n") && asked.text.endsWith("\r\n--$boundary--\r\n"))
            assertContentEquals(data, asked.body.copyOfRange(asked.text.indexOf("\r\n\r\n") + 4, asked.body.size - "\r\n--$boundary--\r\n".length))
        }
    }

    @Test
    fun `a refused save is a conflict when the server's newest is another, also when its list cannot be read`() {
        val data = byteArrayOf(1, 2, 3); val mine = RommClient.md5(data)
        // An older version with these bytes does not count: the server has moved on.
        val moved = "[" + save(1, 9, mine, "2026-01-01T10:00:00Z") + "," + save(2, 9, "ffff", "2026-01-02T10:00:00Z") + "]"
        StandInServer { asked -> if (asked.method == "POST") says(409, """{"detail":"changed by another device"}""") else says(200, moved) }.use { server ->
            assertEquals(UploadResult.Conflict("changed by another device"), server.client().uploadSave(9, "Game.srm", data, null, "dev-1"))
        }
        // The same bytes in another emulator's line are not this save.
        StandInServer { asked -> if (asked.method == "POST") says(409, "{}") else says(200, "[" + save(1, 9, mine, "2026-01-01T10:00:00Z", slot = "dolphin") + "]") }.use { server ->
            assertEquals(UploadResult.Conflict("the server's copy changed"), server.client().uploadSave(9, "Game.srm", data, null, "dev-1"))
        }
        for (list in listOf(says(500, "{}"), says(200, """{"detail":"later"}"""))) StandInServer { asked -> if (asked.method == "POST") says(409, """{"detail":"changed"}""") else list }.use { server ->
            assertEquals(UploadResult.Conflict("changed"), server.client().uploadSave(9, "Game.srm", data, null, "dev-1"))
        }
        // The newest there has these very bytes, written in capitals: it is safe already.
        StandInServer { asked -> if (asked.method == "POST") says(409, "{}") else says(200, """{"items":[${save(4, 9, mine.uppercase(), "2026-01-01T10:00:00Z")}]}""") }.use { server ->
            assertEquals(UploadResult.Stored(4), server.client().uploadSave(9, "Game.srm", data, null, "dev-1"))
        }
    }

    @Test
    fun `a save is fetched as this device, and a fetch the server refuses is an error`() {
        val bytes = ByteArray(300) { (it % 251).toByte() }
        var moves = 0
        StandInServer { asked -> if ("/api/saves/5/" in asked.path) StandInAnswer(200, bytes) else says(404, """{"detail":"Save not found"}""") }.use { server ->
            val romm = server.client().also { it.onMove = { moves++ } }
            assertContentEquals(bytes, romm.downloadSave(5, "dev 1"))
            assertContentEquals(bytes, romm.downloadSave(5, null))
            assertEquals(listOf("GET /api/saves/5/content?device_id=dev%201", "GET /api/saves/5/content"), server.lines)
            // What comes is the file itself: the server is not asked for a description of it.
            assertTrue(server.asked.none { it.headers["accept"] == "application/json" })
            val error = assertFailsWith<RommException> { romm.downloadSave(6, null) }
            assertEquals(404, error.code); assertEquals("the server answered 404: Save not found", error.message)
            // Each is a save moving, which is what the user is shown as syncing (PR-SYNC-6).
            assertEquals(3, moves)
        }
    }

    @Test
    fun `the server is told that a device holds a save it did not fetch`() {
        StandInServer { asked -> if ("/api/saves/5/" in asked.path) says(200, "{}") else says(404, """{"detail":"gone"}""") }.use { server ->
            server.client().confirmHolds(5, "dev-1", "abcd")
            assertEquals("POST /api/saves/5/downloaded", server.lines.single())
            assertEquals("""{"device_id":"dev-1","content_hash":"abcd"}""", server.asked.single().text)
            assertEquals(404, assertFailsWith<RommException> { server.client().confirmHolds(6, "dev-1", "abcd") }.code)
        }
    }

    // ---- versions, and who sent them ----

    @Test
    fun `a game's versions are listed newest first under their own name, each with the device that sent it`() {
        val list = listOf(
            save(1, 9, "AA", "2026-01-01T10:00:00Z", more = ""","origin_device_id":"dev-1","channel_id":"ch-1","emulator":"retroarch","device_syncs":[{"device_id":"dev-1","device_name":"Nova"},{"device_id":"dev-x"},"odd"]"""),
            save(2, 9, "bb", "2026-01-03T10:00:00Z", more = ""","origin_device_id":"dev-2","channel_id":"ch-1""""),
            save(3, 9, "cc", "2026-01-02T10:00:00Z", more = ""","origin_device_id":"dev-3","channel_id":"ch-2""""),
            save(4, 9, "dd", "2026-01-02T10:00:00Z", more = ""","origin_device_id":"me""""),
            save(5, 9, "ee", "2026-01-05T10:00:00Z", slot = "dolphin", more = ""","origin_device_id":"dev-1","emulator":" """"),
            save(6, 9, null, "2025-12-01T10:00:00Z"),
        ).joinToString(",")
        val named = mutableListOf<Pair<String, String>>()
        StandInServer { asked ->
            when {
                asked.path.startsWith("/api/saves?") -> says(200, "[$list]")
                "channel_id=ch-1" in asked.path -> says(200, """{"items":[{"id":70,"save":{"id":2},"device":{"id":"dev-2","name":"Duo"}},{"id":71,"save":{"id":1}},{"id":72,"device":{"id":"dev-9","name":"Stray"}}]}""")
                else -> says(500, "{}")
            }
        }.use { server ->
            val romm = server.client().also { it.onName = { id, name -> named += id to name } }
            val versions = romm.saveVersions(9, ownDeviceId = "me")
            assertEquals(listOf(2L, 4L, 3L, 1L, 6L), versions.map { it.saveId })
            // Named by the server with the save, by the save's own history, and not at all: that one is still another device.
            assertEquals(listOf("Duo", null, "Another device", "Nova", null), versions.map { it.device })
            assertEquals(listOf(false, true, false, false, false), versions.map { it.own })
            assertEquals(listOf("bb", "dd", "cc", "aa", null), versions.map { it.md5 })
            assertTrue(versions.all { it.fileName == "Game.srm" && it.romId == 9L && it.slot == "autosave" })
            assertEquals("retroarch", versions[3].emulator); assertEquals("dev-1", versions[3].deviceId); assertEquals(10, versions[3].sizeBytes)
            // It was asked as this device, and each line of versions once.
            assertEquals(listOf("GET /api/saves?rom_id=9&device_id=me", "GET /api/snapshots?channel_id=ch-1&limit=50", "GET /api/snapshots?channel_id=ch-2&limit=50"), server.lines)
            // Every device the history names is passed on: the server names another device nowhere else.
            assertEquals(listOf("dev-2" to "Duo", "dev-9" to "Stray"), named)
            // Every line of the game, for the page that lists them all: the other emulator's is there, with a blank emulator as none.
            val all = romm.allVersions(9, deviceNames = mapOf("dev-3" to "Odin"), ownDeviceId = "me")
            assertEquals(listOf(5L, 2L, 4L, 3L, 1L, 6L), all.map { it.saveId })
            assertEquals("dolphin", all[0].slot); assertNull(all[0].emulator); assertEquals("Nova", all[0].device); assertEquals("Odin", all[3].device)
        }
    }

    @Test
    fun `versions are still listed when the server no longer knows this device`() {
        StandInServer { asked -> if ("device_id=" in asked.path) says(404, """{"detail":"Device not found"}""") else says(200, "[${save(1, 9, "aa", "2026-01-01T10:00:00Z", more = ""","origin_device_id":"gone-device"""")}]") }.use { server ->
            val versions = server.client().saveVersions(9, ownDeviceId = "gone-device")
            assertEquals(listOf(1L), versions.map { it.saveId }); assertTrue(versions.single().own); assertNull(versions.single().device)
            assertEquals(listOf("GET /api/saves?rom_id=9&device_id=gone-device", "GET /api/saves?rom_id=9"), server.lines)
        }
        // Asked as nobody, nothing is this device's.
        StandInServer { says(200, "[${save(1, 9, "aa", "2026-01-01T10:00:00Z", more = ""","origin_device_id":"dev-1"""")}]") }.use { server ->
            val one = server.client().saveVersions(9).single()
            assertFalse(one.own); assertEquals("Another device", one.device)
        }
    }

    @Test
    fun `the devices that sent saves are listed latest first, each once, named from wherever the server names them`() {
        val list = listOf(
            save(1, 9, "aa", "2026-01-02T10:00:00", more = ""","origin_device_id":"dev-1""""),
            save(2, 9, "bb", "2026-01-01T10:00:00Z", more = ""","origin_device_id":"dev-1""""),
            save(3, 9, "cc", "2026-01-03T10:00:00Z", more = ""","origin_device_id":"dev-2","channel_id":"ch-2""""),
            save(4, 9, "dd", "2026-01-09T10:00:00Z"),
            save(5, 9, "ee", "2026-01-04T10:00:00Z", more = ""","origin_device_id":"dev-3","device_syncs":[{"device_id":"dev-3","device_name":"Told"}]"""),
            save(6, 9, "ff", "2025-12-25T10:00:00Z", more = ""","origin_device_id":"dev-4","channel_id":"ch-4""""),
            save(7, 9, "ab", "2025-12-24T10:00:00Z", more = ""","origin_device_id":"dev-5""""),
        ).joinToString(",")
        StandInServer { asked ->
            when {
                asked.path.startsWith("/api/saves") -> says(200, """{"items":[$list]}""")
                asked.path == "/api/devices" -> says(200, """[{"id":"dev-1","name":"Nova"},{"id":"dev-0"}]""")
                "channel_id=ch-2" in asked.path -> says(200, """[{"id":70,"save":{"id":3},"device":{"id":"dev-9","name":"Not it"}},{"id":71,"save":{"id":3},"device":{"id":"dev-2","name":"Duo"}}]""")
                else -> says(500, "{}")
            }
        }.use { server ->
            val devices = server.client().devicesSending(known = mapOf("dev-5" to "Nova"), own = "dev-1")
            // A time the server writes without a zone is its own, which is UTC. The one that sent nothing in its own name is not a device.
            assertEquals(
                listOf(
                    SendingDevice("dev-3", "Told", Instant.parse("2026-01-04T10:00:00Z").toEpochMilli()),
                    SendingDevice("dev-2", "Duo", Instant.parse("2026-01-03T10:00:00Z").toEpochMilli()),
                    // Connected twice under one name: one line, and this device's own when it is one of them.
                    SendingDevice("dev-1", "Nova", Instant.parse("2026-01-02T10:00:00Z").toEpochMilli()),
                    // Named nowhere: it is still listed, by its number.
                    SendingDevice("dev-4", null, Instant.parse("2025-12-25T10:00:00Z").toEpochMilli()),
                ),
                devices,
            )
            assertEquals("GET /api/saves?device_id=dev-1", server.lines.first())
        }
        // The list of devices cannot be had: the names it would have given are missing, and nothing else.
        StandInServer { asked -> if (asked.path == "/api/saves") says(200, "[${save(1, 9, "aa", "2026-01-02T10:00:00Z", more = ""","origin_device_id":"dev-1"""")}]") else says(500, "{}") }.use { server ->
            assertEquals(listOf(SendingDevice("dev-1", null, Instant.parse("2026-01-02T10:00:00Z").toEpochMilli())), server.client().devicesSending())
            assertTrue(server.client().deviceNames().isEmpty())
        }
        StandInServer { says(200, """[{"id":"dev-1","name":"Nova"},{"id":"dev-0"}]""") }.use { server ->
            assertEquals(mapOf("dev-1" to "Nova", "dev-0" to "another device"), server.client().deviceNames())
        }
    }

    // ---- keeping a version ----

    @Test
    fun `a version is kept by pinning the place in the history that holds it, and one that cannot be found is not pinned`() {
        StandInServer { asked ->
            when {
                asked.method == "PATCH" -> if (asked.path == "/api/snapshots/71") says(204) else says(500, """{"detail":"no"}""")
                asked.path.startsWith("/api/saves") -> says(200, """{"items":[${save(1, 9, "aa", "2026-01-01T10:00:00Z", more = ""","channel_id":"ch-1"""")},${save(2, 9, "bb", "2026-01-02T10:00:00Z")},${save(3, 9, "cc", "2026-01-02T10:00:00Z", more = ""","channel_id":"ch-3"""")}]}""")
                "channel_id=ch-1" in asked.path -> says(200, """[{"id":70,"save":{"id":8}},{"id":71,"save":{"id":1}}]""")
                else -> says(200, "[]")
            }
        }.use { server ->
            val romm = server.direct()
            assertEquals(Pin("ch-1", 71), romm.pinSave(9, 1))
            assertEquals(listOf("GET /api/saves?rom_id=9", "GET /api/snapshots?channel_id=ch-1&limit=10", "PATCH /api/snapshots/71"), server.lines)
            assertEquals("""{"is_pinned":true}""", server.asked.last().text)
            server.asked.clear()
            // Not among the game's saves, in no line of versions, or not in its line's history: nothing is pinned.
            assertNull(romm.pinSave(9, 99)); assertNull(romm.pinSave(9, 2)); assertNull(romm.pinSave(9, 3))
            assertTrue(server.asked.none { it.method == "PATCH" })
            romm.pinSnapshot(71, pinned = false)
            assertEquals("""{"is_pinned":false}""", server.asked.last().text)
            assertEquals(500, assertFailsWith<RommException> { romm.pinSnapshot(5) }.code)
        }
    }

    @Test
    fun `a pin is let go of only once its version is an ordinary earlier one, and stays when the server cannot say`() {
        val unpinned = mutableListOf<String>()
        StandInServer { asked ->
            when {
                asked.method == "PATCH" -> { unpinned += asked.path + " " + asked.text; if (asked.path.endsWith("/34")) says(500, "{}") else says(200, "{}") }
                "channel_id=ch-1" in asked.path -> says(200, """[
                    {"id":30,"is_pinned":true,"save":{"content_hash":"now"}},
                    {"id":31,"is_pinned":true,"save":{"content_hash":"twin"}},{"id":32,"is_pinned":false,"save":{"content_hash":"twin"}},
                    {"id":33,"is_pinned":true,"save":{"content_hash":"alone"}},{"id":34,"is_pinned":true,"save":{"content_hash":"stuck"}},
                    {"id":35,"is_pinned":false,"save":{"content_hash":"let go by someone"}}]""")
                else -> says(503, "{}")
            }
        }.use { server ->
            val pins = listOf(Pin("ch-1", 30), Pin("ch-1", 31), Pin("ch-1", 33), Pin("ch-1", 34), Pin("ch-1", 35), Pin("ch-1", 99), Pin("ch-2", 40))
            // The current one, the one with a counted copy beside it, the one the server would not unpin, and the line that could not be read stay.
            assertEquals(setOf(Pin("ch-1", 30), Pin("ch-1", 31), Pin("ch-1", 34), Pin("ch-2", 40)), server.direct().releasePins(pins))
            assertEquals(listOf("/api/snapshots/33 {\"is_pinned\":false}", "/api/snapshots/34 {\"is_pinned\":false}"), unpinned)
        }
    }

    // ---- save states ----

    @Test
    fun `save states are read with their emulator and folder, and a game's are its own alone`() {
        val states = """[{"id":1,"rom_id":9,"file_name":"Game.state1","content_hash":"AB","updated_at":"2026-01-02T10:00:00Z","file_size_bytes":900,"core":"mGBA","emulator":"retroarch","origin_device_id":"dev-1"},
            {"id":2,"rom_id":8,"file_name":"Other.state","updated_at":"not a time","core":" ","emulator":""}]"""
        StandInServer { asked -> if (asked.path == "/api/states") says(200, """{"items":$states}""") else says(200, states) }.use { server ->
            val all = server.client().states()
            assertEquals(RemoteState(1, 9, "Game.state1", "ab", Instant.parse("2026-01-02T10:00:00Z").toEpochMilli(), 900, "mGBA", "retroarch", "dev-1"), all[0])
            assertEquals(RemoteState(2, 8, "Other.state", null, 0, 0, null, null, null), all[1])
            assertEquals(listOf(1L), server.client().statesOf(9).map { it.id })
            assertEquals(listOf("GET /api/states", "GET /api/states?rom_id=9"), server.lines)
        }
    }

    @Test
    fun `a save state is sent under its emulator and fetched whole, and one the server does not take is an error`() {
        val data = ByteArray(2_000) { (it * 7).toByte() }
        var moves = 0
        StandInServer { asked ->
            when {
                asked.method == "POST" && "rom_id=9" in asked.path -> says(201, """{"id":31,"rom_id":9,"file_name":"Game.state","content_hash":"${RommClient.md5(data)}"}""")
                asked.method == "POST" -> says(413, """{"detail":"too large"}""")
                asked.path == "/api/states/31/content" -> StandInAnswer(200, data)
                else -> says(404, "{}")
            }
        }.use { server ->
            val romm = server.client().also { it.onMove = { moves++ } }
            assertEquals(31, romm.uploadState(9, "Game.state", data, "Snes9x 2010", "dev 1", emulator = "retro arch").id)
            val asked = server.asked.single()
            assertEquals("POST /api/states?rom_id=9&emulator=retro%20arch&core=Snes9x%202010&device_id=dev%201", asked.line)
            assertTrue("name=\"stateFile\"; filename=\"Game.state\"" in asked.text)
            val boundary = asked.headers["content-type"]!!.substringAfter("boundary=")
            assertContentEquals(data, asked.body.copyOfRange(asked.text.indexOf("\r\n\r\n") + 4, asked.body.size - "\r\n--$boundary--\r\n".length))
            // With nothing more known of it, nothing more is said.
            romm.uploadState(9, "Game.state", data, null, null)
            assertEquals("POST /api/states?rom_id=9&emulator=retroarch", server.lines.last())
            assertContentEquals(data, romm.downloadState(31))
            assertEquals(413, assertFailsWith<RommException> { romm.uploadState(8, "Game.state", data, null, null) }.code)
            assertEquals(404, assertFailsWith<RommException> { romm.downloadState(32) }.code)
            assertEquals(5, moves)
        }
    }

    // ---- small things the calls rest on ----

    @Test
    fun `a save's own name is its file name without the time the server wrote into it`() {
        assertEquals("Game.srm", ownName("Game [2026-01-31_10-20-30-400].srm"))
        assertEquals("Game.srm", ownName("Game [2026-01-31_10-20-30].srm"))
        // What the game itself has in brackets stays.
        assertEquals("Game [USA] (Rev 1).srm", ownName("Game [USA] (Rev 1) [2026-01-31_10-20-30-400].srm"))
        assertEquals("Game [2026].srm", ownName("Game [2026].srm"))
    }

    @Test
    fun `a time is read as the server writes it, with a zone or without, and what is no time is none`() {
        val noon = Instant.parse("2026-03-04T12:00:00Z").toEpochMilli()
        assertEquals(noon, timeOf("2026-03-04T12:00:00Z"))
        assertEquals(noon, timeOf("2026-03-04T14:00:00+02:00"))
        assertEquals(noon, timeOf("2026-03-04T12:00:00"))
        assertEquals(noon + 250, timeOf("2026-03-04T12:00:00.250"))
        assertNull(timeOf(null)); assertNull(timeOf("")); assertNull(timeOf("yesterday"))
    }
}
