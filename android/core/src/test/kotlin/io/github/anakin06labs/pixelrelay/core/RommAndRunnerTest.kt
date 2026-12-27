package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private class Call(val method: String, val url: String, val headers: Map<String, String>, val body: ByteArray?)

private class FakeServer(private val answer: (Call) -> HttpResponse) : HttpTransport {
    val calls = mutableListOf<Call>()

    override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
        val call = Call(method, url, headers, body)
        calls += call
        return answer(call)
    }
}

private fun reply(code: Int, text: String) = HttpResponse(code, text.toByteArray())

class RommClientTest {
    private val base = "http://romm.test:8080"

    @Test
    fun `pairing asks only for the scopes a backup needs and builds the approval address`() {
        val server = FakeServer {
            reply(201, """{"device_code":"secret","user_code":"ABCD2345","verification_path":"/pair/device",
                "verification_path_complete":"/pair/device?user_code=ABCD2345","expires_in":600,"interval":5}""")
        }
        val start = RommClient("$base/", transport = server).startPairing("id-1", "Handheld", "0.1.0")
        assertEquals("ABCD2345", start.userCode)
        assertEquals("$base/pair/device?user_code=ABCD2345", start.approvalUrl)
        val call = server.calls.single()
        assertEquals("$base/api/auth/device/init", call.url)
        assertFalse("Authorization" in call.headers)
        val sent = call.body!!.toString(Charsets.UTF_8)
        assertTrue(listOf("platforms.read", "roms.read", "assets.read", "assets.write", "devices.read", "devices.write", "tasks.run").all { "\"$it\"" in sent }, sent)
        assertFalse("users" in sent)
        // Never the right to add or change a game or a system's folder: the app uploads no game (PR-GAME-3).
        assertFalse("roms.write" in sent || "platforms.write" in sent, sent)
    }

    @Test
    fun `polling reports waiting, refusal, expiry and approval`() {
        fun poll(code: Int, body: String) = RommClient(base, transport = FakeServer { reply(code, body) }).pollPairing("secret")
        assertEquals(PairingStatus.Pending, poll(400, """{"detail":"authorization_pending"}"""))
        assertEquals(PairingStatus.SlowDown, poll(400, """{"detail":"slow_down"}"""))
        assertEquals(PairingStatus.Denied, poll(400, """{"detail":"access_denied"}"""))
        assertEquals(PairingStatus.Expired, poll(400, """{"detail":"expired_token"}"""))
        val approved = poll(200, """{"id":7,"access_token":"rmm_abc","device_id":"dev-1","scopes":[],"expires_at":null}""")
        assertEquals(PairingStatus.Approved("rmm_abc", "dev-1"), approved)
    }

    @Test
    fun `roms are listed page by page with the token`() {
        val server = FakeServer { call ->
            when {
                "offset=0" in call.url -> reply(200, """{"items":[{"id":1,"fs_name_no_ext":"A"},{"id":2,"fs_name_no_ext":"B"}],"total":3}""")
                else -> reply(200, """{"items":[{"id":3,"fs_name_no_ext":"C"}],"total":3}""")
            }
        }
        val roms = RommClient(base, "rmm_abc", server).roms(RemotePlatform(5, "gba", "Game Boy Advance", 3), pageSize = 2)
        assertEquals(listOf(1L to "A", 2L to "B", 3L to "C"), roms.map { it.id to it.nameNoExtension })
        assertTrue(roms.all { it.platform == "gba" })
        assertEquals(2, server.calls.size)
        assertTrue(server.calls.all { it.headers["Authorization"] == "Bearer rmm_abc" })
        assertTrue("platform_ids=5" in server.calls.first().url)
    }

    @Test
    fun `a server that takes the call and says nothing is given up on, not waited for without end`() {
        java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress()).use { silent ->
            val from = System.nanoTime()
            assertFailsWith<java.io.IOException> { UrlConnectionTransport(400).send("GET", "http://127.0.0.1:${silent.localPort}/api/saves", emptyMap(), null) }
            assertTrue((System.nanoTime() - from) / 1_000_000 < 5_000, "it was waited for")
            Reach.forget()
        }
        // One that does not even take the call is given up on sooner (PR-SYNC-6).
        assertTrue(Reach.CONNECT_MILLIS <= 5_000)
    }

    @Test
    fun `an answer that is not a list is trouble, never an empty server`() {
        val gba = RemotePlatform(5, "gba", "Game Boy Advance", 3)
        for (text in listOf("{}", "{\"detail\":\"try later\"}", "{\"items\":null}", "null", "\"\"", "<html>Sign in</html>", "")) {
            val romm = RommClient(base, "rmm_abc", FakeServer { reply(200, text) })
            for (ask in listOf<() -> Any>({ romm.platforms() }, { romm.roms(gba) }, { romm.cardGames(gba) }, { romm.currentSaves() }, { romm.savesMark() }, { romm.states() }))
                assertFailsWith<Exception>("answered with: $text") { ask() }
        }
        val none = RommClient(base, "rmm_abc", FakeServer { reply(200, "[]") })
        assertTrue(none.currentSaves().isEmpty() && none.states().isEmpty() && none.platforms().isEmpty())
    }

    @Test
    fun `an upload goes to the autosave slot with its hash and never asks to overwrite`() {
        val server = FakeServer { reply(201, """{"id":42}""") }
        val data = byteArrayOf(1, 2, 3)
        val result = RommClient(base, "rmm_abc", server).uploadSave(9, "Game (USA).srm", data, "Genesis Plus GX", "dev-1")
        assertEquals(UploadResult.Stored(42), result)
        val call = server.calls.single()
        assertTrue(call.url.startsWith("$base/api/saves?rom_id=9&emulator=retroarch&slot=autosave&content_hash=${RommClient.md5(data)}"))
        assertTrue("core=Genesis%20Plus%20GX" in call.url)
        assertTrue("device_id=dev-1" in call.url)
        assertFalse("overwrite" in call.url)
        val body = call.body!!.toString(Charsets.ISO_8859_1)
        assertTrue("name=\"saveFile\"; filename=\"Game (USA).srm\"" in body)
        assertTrue(call.headers.getValue("Content-Type").startsWith("multipart/form-data; boundary="))
    }

    @Test
    fun `a changed server copy is a conflict, and errors never contain the token`() {
        val conflict = RommClient(base, "rmm_abc", FakeServer { reply(409, """{"detail":"slot changed"}""") })
            .uploadSave(9, "Game.srm", byteArrayOf(1), null, null)
        assertEquals(UploadResult.Conflict("slot changed"), conflict)

        val error = assertFailsWith<RommException> {
            RommClient(base, "rmm_abc", FakeServer { reply(403, """{"detail":"Forbidden"}""") }).platforms()
        }
        assertEquals(403, error.code)
        assertFalse("rmm_abc" in error.message!!)
    }
}

class RommClientSameCopyTest {
    @Test
    fun `of a game's saves in several lines of RetroArch's the newest is the save`() {
        fun save(id: Long, core: String, day: Int) = """{"id":$id,"rom_id":9,"slot":"pixelrelay@$core","file_name":"Game.srm","updated_at":"2026-01-0${day}T00:00:00+00:00","content_hash":"h$id"}"""
        val all = listOf(save(7, "mGBA", 3), save(8, "gpSP", 1), save(9, "VBA-M", 2))
        for (listed in listOf(all, all.reversed(), listOf(all[1], all[0], all[2]))) {
            val client = RommClient("http://romm.test:8080", "rmm_abc", FakeServer { reply(200, listed.toString()) })
            assertEquals(7, RetroArchSaves(client, null).currentSaves().getValue(9).id)
        }
    }

    @Test
    fun `of two saves the server took in the same second the later one is current, in whatever order it lists them`() {
        fun save(id: Long, hash: String) = """{"id":$id,"rom_id":9,"slot":"pixelrelay@mGBA","file_name":"Game.srm","updated_at":"2026-01-01T00:00:00+00:00","content_hash":"$hash"}"""
        for (listed in listOf(listOf(save(7, "old"), save(8, "new")), listOf(save(8, "new"), save(7, "old")))) {
            val client = RommClient("http://romm.test:8080", "rmm_abc", FakeServer { if (it.method == "POST") reply(409, """{"detail":"slot changed"}""") else reply(200, listed.toString()) }).inSlot("pixelrelay@mGBA")
            assertEquals(8, client.currentSaves().getValue(9).id); assertEquals(8, RetroArchSaves(client, null).currentSaves().getValue(9).id)
            assertEquals(listOf(8L, 7L), client.saveVersions(9).map { it.saveId })
        }
    }

    @Test
    fun `a refused upload is stored when the server already holds the same bytes`() {
        val data = byteArrayOf(1, 2, 3)
        fun client(older: String, current: String) = RommClient("http://romm.test:8080", "rmm_abc", FakeServer {
            if (it.method == "POST") reply(409, """{"detail":"slot changed"}""")
            else reply(
                200,
                """[{"id":7,"slot":"autosave","updated_at":"2026-01-01T00:00:00+00:00","content_hash":"$older"},
                    {"id":8,"slot":"autosave","updated_at":"2026-02-01T00:00:00+00:00","content_hash":"$current"},
                    {"id":9,"slot":"other","updated_at":"2026-03-01T00:00:00+00:00","content_hash":"$older"}]""",
            )
        })
        val mine = RommClient.md5(data)
        assertEquals(UploadResult.Stored(8), client("x", mine).uploadSave(9, "Game.srm", data, null, null))
        // The server has moved on to a newer save: holding an old version is not "already backed up".
        assertEquals(UploadResult.Conflict("slot changed"), client(mine, "newer").uploadSave(9, "Game.srm", data, null, null))
        assertEquals(UploadResult.Conflict("slot changed"), client("a", "b").uploadSave(9, "Game.srm", data, null, null))
    }
}

class RommListsTest {
    private val base = "http://romm.test:8080"
    private fun saved(id: Int, slot: String, data: ByteArray) = """{"id":$id,"rom_id":7,"slot":"$slot","content_hash":"${RommClient.md5(data)}","updated_at":"2026-01-01T00:00:0$id","file_name":"G.srm","file_size_bytes":${data.size}}"""

    @Test
    fun `every PS2 game is read, however many the server has`() {
        val all = (1..2_300).toList()
        val server = FakeServer { call ->
            val from = Regex("offset=(\\d+)").find(call.url)?.groupValues?.get(1)?.toInt() ?: 0
            reply(200, all.drop(from).take(1000).joinToString(",", "{\"total\":${all.size},\"items\":[", "]}") { """{"id":$it,"fs_name_no_ext":"G$it","save_target":"BASLUS-$it","files":[{"id":$it}]}""" })
        }
        assertEquals(all.map { it.toLong() }, RommClient(base, "rmm_abc", server).cardGames(RemotePlatform(1, "ps2", "PS2", 2_300)).map { it.rom.id })
        assertEquals(3, server.calls.size)
    }

    @Test
    fun `a first save is not sent beside one another device sent since the look began, whatever folder that came from`() {
        val theirs = byteArrayOf(1, 2, 3); var there = "[]"
        val server = FakeServer { call -> if (call.method == "GET") reply(200, there) else reply(201, """{"id":9}""") }
        val saves = RetroArchSaves(RommClient(base, "rmm_abc", server), "me"); val rom = RemoteRom(7, "gba", "G")
        assertTrue(saves.currentSaves().isEmpty())
        there = "[" + saved(1, "pixelrelay@mGBA", theirs) + "]"
        assertIs<UploadResult.Conflict>(saves.upload(rom, "G.srm", byteArrayOf(4), "gpSP", false))
        assertTrue(server.calls.none { it.method == "POST" && "/api/saves?" in it.url })
        assertEquals(1L, assertIs<UploadResult.Stored>(saves.upload(rom, "G.srm", theirs, "gpSP", false)).saveId)
        // Another line of saves is no save of RetroArch's, and what the user chose goes.
        there = "[" + saved(1, "pixelrelay-ppsspp", theirs) + "]"
        assertIs<UploadResult.Stored>(saves.upload(rom, "G.srm", byteArrayOf(4), "gpSP", false))
        there = "[" + saved(1, "pixelrelay@mGBA", theirs) + "]"
        assertIs<UploadResult.Stored>(saves.upload(rom, "G.srm", byteArrayOf(4), "gpSP", true))
    }

    // ---- PR-GAME-5: a game's picture is the server's cover (F144) ----

    @Test
    fun `a game's cover is asked for at the address the server gives, whichever way it writes it`() {
        val asked = mutableListOf<String>()
        val server = FakeServer { call -> asked += call.url; HttpResponse(if (call.url.count { it == '?' } <= 1 && "resources/assets" !in call.url && ' ' !in call.url) 200 else 404, byteArrayOf(1, 2, 3)) }
        val romm = RommClient("http://server:8080", "rmm_abc", server)
        // As RomM 5.5 gives it: the whole path, with the time it was made after it.
        assertTrue(romm.cover(RemoteRom(1, "gba", "Game", cover = "/assets/romm/resources/roms/1/195/cover/small.png?ts=2026-12-12 02:09:50")) != null, "not found at ${asked.last()}")
        assertEquals("http://server:8080/assets/romm/resources/roms/1/195/cover/small.png?ts=2026-12-12%2002:09:50", asked.last())
        // As an older server gives it: the path below its pictures.
        assertTrue(romm.cover(RemoteRom(2, "gba", "Game", cover = "roms/1/200/cover/small.png")) != null)
        assertEquals("http://server:8080/assets/romm/resources/roms/1/200/cover/small.png", asked.last())
        // A game without one is not asked about.
        assertEquals(null, romm.cover(RemoteRom(3, "gba", "Game"))); assertEquals(2, asked.size)
    }
}
