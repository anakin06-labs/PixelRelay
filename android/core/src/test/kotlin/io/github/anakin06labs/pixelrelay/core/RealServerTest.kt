package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The app's own server code against a real RomM (PR-PROJECT-3). It runs only when `server/try-romm.py` has started a throwaway
 * server and says where it is, and only on one that nobody has set up: a server somebody uses is never touched.
 */
class RealServerTest {
    private val base = System.getenv("PIXELRELAY_TRY_ROMM").orEmpty()
    private val json = Json { ignoreUnknownKeys = true }

    /** The cookie RomM gives a browser, which it wants to see again with whatever the browser sends. */
    private var cookie: String? = null

    private fun ask(method: String, path: String, body: JsonObject? = null, login: String? = null): JsonElement {
        val to = URI(base + path).toURL().openConnection() as HttpURLConnection
        to.requestMethod = method; login?.let { to.setRequestProperty("Authorization", it) }
        cookie?.let { to.setRequestProperty("Cookie", "romm_csrftoken=$it"); to.setRequestProperty("x-csrftoken", it) }
        if (body != null) { to.doOutput = true; to.setRequestProperty("Content-Type", "application/json"); to.outputStream.use { it.write(body.toString().toByteArray()) } }
        val text = (if (to.responseCode < 400) to.inputStream else to.errorStream)?.bufferedReader()?.readText().orEmpty()
        to.headerFields.filterKeys { it.equals("Set-Cookie", ignoreCase = true) }.values.flatten().firstOrNull { it.startsWith("romm_csrftoken=") }?.let { cookie = it.substringAfter('=').substringBefore(';') }
        check(to.responseCode < 400) { "$method $path: ${to.responseCode} $text" }
        return if (text.isEmpty()) JsonNull else json.parseToJsonElement(text)
    }

    /** Puts a game file in a system's folder on the server, as its owner signed in to RomM: the app itself has no way to (PR-GAME-3). */
    private fun added(platformId: Long, file: File, login: String) {
        fun call(method: String, path: String, headers: Map<String, String>, body: ByteArray): String {
            val to = URI(base + path).toURL().openConnection() as HttpURLConnection
            to.requestMethod = method; to.setRequestProperty("Authorization", login); headers.forEach { (name, value) -> to.setRequestProperty(name, value) }
            cookie?.let { to.setRequestProperty("Cookie", "romm_csrftoken=$it"); to.setRequestProperty("x-csrftoken", it) }
            to.doOutput = true; to.outputStream.use { it.write(body) }
            val text = (if (to.responseCode < 400) to.inputStream else to.errorStream)?.bufferedReader()?.readText().orEmpty()
            check(to.responseCode < 400) { "$method $path: ${to.responseCode} $text" }
            return text
        }
        val start = call("POST", "/api/roms/upload/start", mapOf("x-upload-platform" to platformId.toString(), "x-upload-filename" to file.name, "x-upload-total-size" to file.length().toString(), "x-upload-total-chunks" to "1", "Content-Type" to "application/json"), buildJsonObject { put("filename", file.name) }.toString().toByteArray())
        val id = json.parseToJsonElement(start).jsonObject.getValue("upload_id").jsonPrimitive.content
        call("PUT", "/api/roms/upload/$id", mapOf("x-chunk-index" to "0", "Content-Type" to "application/octet-stream"), file.readBytes())
        call("POST", "/api/roms/upload/$id/complete", emptyMap(), ByteArray(0))
    }

    @Test
    fun `pairing, a game, its saves and its save states work with a real server`() {
        assumeTrue(base.isNotEmpty(), "no server to try")
        val system = ask("GET", "/api/heartbeat").jsonObject.getValue("SYSTEM").jsonObject
        check(base.startsWith("http://127.0.0.1:") && system.getValue("SHOW_SETUP_WIZARD").jsonPrimitive.boolean) { "this server is in use" }
        // The user's part, in RomM: an account, and a yes to each device.
        val word = "Try-" + java.util.UUID.randomUUID()
        ask("POST", "/api/users", buildJsonObject { put("username", "tester"); put("email", "tester@example.com"); put("password", word); put("role", "admin") })
        val login = "Basic " + java.util.Base64.getEncoder().encodeToString("tester:$word".toByteArray())
        fun pair(name: String): Pair<RommClient, String> {
            val start = RommClient(base).startPairing("try-$name", name, "0.1.0")
            assertEquals(PairingStatus.Pending, RommClient(base).pollPairing(start.deviceCode))
            ask("POST", "/api/auth/device/approve", buildJsonObject { put("user_code", start.userCode); put("approved_scopes", buildJsonArray { RommClient.SCOPES.forEach { add(it) } }) }, login)
            Thread.sleep(start.pollEverySeconds * 1000 + 500)
            val yes = assertIs<PairingStatus.Approved>(RommClient(base).pollPairing(start.deviceCode))
            return RommClient(base, yes.token).inSlot("pixelrelay@mGBA") to yes.deviceId
        }
        val (one, first) = pair("One"); val (two, second) = pair("Two")

        // A game put on the server by its owner, as from the PC and not by the app (PR-GAME-3), is listed after a scan with its checksum, and any stretch of it can be read by itself.
        val work = Files.createTempDirectory("real").toFile(); val game = File(work, "Try me (USA).gba").apply { writeBytes(ByteArray(700_000) { (it * 31 % 253).toByte() }) }
        val platform = one.platforms().firstOrNull { it.folder == "gba" } ?: run { ask("POST", "/api/platforms", buildJsonObject { put("fs_slug", "gba") }, login); one.platforms().first { it.folder == "gba" } }
        fun scanned() { val task = one.startScan(listOf(platform.id)); val end = System.currentTimeMillis() + 180_000; while (!one.taskEnded(task)) { check(System.currentTimeMillis() < end) { "the scan did not end" }; Thread.sleep(1_000) } }
        added(platform.id, game, login); scanned()
        fun games() = one.platforms().filter { it.folder == "gba" }.flatMap(one::roms)
        val rom = games().single { it.fileName == game.name }
        assertEquals(game.length(), rom.sizeBytes); assertEquals(Signature.md5(game), rom.md5?.lowercase())
        assertContentEquals(game.readBytes().copyOfRange(300_000, 300_500), one.pieces().piece(rom, null, 300_000, 500))
        // A game is known by its contents, whatever each side calls it.
        val renamed = File(work, "roms/gba/Another name.gba").apply { parentFile.mkdirs(); game.copyTo(this) }; val local = LocalGame("gba", renamed.name, renamed.path, renamed.length())
        val ties = Ties(LinkLedger(File(work, "links.json")), SignatureBook(File(work, "signatures.txt")), one.pieces()).apply { list(listOf(local), games()) }
        assertEquals(rom.id, assertIs<Tie.Same>(ties.of(local)).rom.id); assertTrue(ties.holds(local))
        val back = File(work, "back.gba"); two.downloadRom(rom, back); assertContentEquals(game.readBytes(), back.readBytes())

        // A save goes from one device to the other. One that did not see the newest is refused, and what it replaces stays in the history.
        val a = ByteArray(8_192) { (it % 199).toByte() }; val b = a.copyOf().also { it[5] = 99 }; val c = a.copyOf().also { it[6] = 98 }
        assertIs<UploadResult.Stored>(one.uploadSave(rom.id, "Try me (USA).srm", a, "mgba", first))
        val there = assertNotNull(two.currentSaves()[rom.id]); assertContentEquals(a, two.downloadSave(there.id, second)); two.confirmHolds(there.id, second, RommClient.md5(a))
        assertIs<UploadResult.Stored>(two.uploadSave(rom.id, "Try me (USA).srm", b, "mgba", second))
        assertIs<UploadResult.Conflict>(one.uploadSave(rom.id, "Try me (USA).srm", c, "mgba", first))
        assertEquals(RommClient.md5(b), one.currentSaves().getValue(rom.id).md5?.lowercase())
        assertIs<UploadResult.Stored>(one.uploadSave(rom.id, "Try me (USA).srm", c, "mgba", first, overwrite = true))
        val versions = one.saveVersions(rom.id, one.deviceNames(), first)
        assertEquals(listOf(a, b, c).map(RommClient::md5).toSet(), versions.mapNotNull { it.md5 }.toSet(), "an earlier save is gone from the history")

        // A save state, and which device it is from.
        one.uploadState(rom.id, "Try me (USA).state1", ByteArray(5_000) { 7 }, "mgba", first)
        val state = two.statesOf(rom.id).single(); assertEquals("Try me (USA).state1", state.fileName); assertEquals(first, state.fromDeviceId)
        assertContentEquals(ByteArray(5_000) { 7 }, two.downloadState(state.id))
    }
}
