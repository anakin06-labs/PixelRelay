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
        assertTrue("\"assets.write\"" in sent)
        assertFalse("users" in sent)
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

class BackupRunnerTest {
    private var now = 10_000_000L
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
    private val matcher = Matcher(listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "snes", "Other (USA)")))
    private val uploaded = mutableListOf<Pair<Long, ByteArray>>()
    private var nextResult: (ByteArray) -> UploadResult = { UploadResult.Stored(100) }
    private val runner = BackupRunner(ledger, matcher) { rom, _, data ->
        nextResult(data).also { if (it is UploadResult.Stored) uploaded += rom.id to data }
    }

    private fun content(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }

    private fun put(path: String, data: ByteArray, ageMillis: Long = 120_000): File =
        File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - ageMillis) }

    @Test
    fun `a run uploads matched saves once and reports the rest`() {
        put("mGBA/Game (USA).srm", content(1))
        put("mGBA/No Rom Here.srm", content(2))
        put("Snes9x/Other (USA).srm", content(3), ageMillis = 1_000)

        val first = runner.run(saves).associateBy { it.save.stem }
        assertIs<SaveOutcome.Uploaded>(first.getValue("Game (USA)"))
        assertIs<SaveOutcome.NoRom>(first.getValue("No Rom Here"))
        assertIs<SaveOutcome.StillChanging>(first.getValue("Other (USA)"))
        assertEquals(listOf(1L), uploaded.map { it.first })

        val second = runner.run(saves).associateBy { it.save.stem }
        assertIs<SaveOutcome.AlreadyBackedUp>(second.getValue("Game (USA)"))
        assertEquals(1, uploaded.size)
    }

    @Test
    fun `a restart is held, stays held on later runs, and uploads only when approved`() {
        put("mGBA/Game (USA).srm", content(1))
        runner.run(saves)
        val file = put("mGBA/Game (USA).srm", content(99))

        assertIs<SaveOutcome.Held>(runner.run(saves).single())
        assertIs<SaveOutcome.Held>(runner.run(saves).single())
        assertEquals(1, uploaded.size)

        val save = SaveScanner.scan(saves).saves.single()
        val seen = ledger.held().getValue("rom:1").hash
        assertIs<SaveOutcome.Uploaded>(runner.uploadApproved(save, seen))
        assertTrue(uploaded.last().second.contentEquals(content(99)))
        assertTrue(file.readBytes().contentEquals(content(99)))
    }

    @Test
    fun `a failed or conflicting upload is not recorded as backed up`() {
        put("mGBA/Game (USA).srm", content(1))
        nextResult = { throw RommException(500, "the server answered 500") }
        assertIs<SaveOutcome.Failed>(runner.run(saves).single())
        nextResult = { UploadResult.Conflict("slot changed") }
        assertIs<SaveOutcome.ServerChanged>(runner.run(saves).single())
        nextResult = { UploadResult.Stored(1) }
        assertIs<SaveOutcome.Uploaded>(runner.run(saves).single())
    }
}
