package io.github.anakin06labs.pixelrelay.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest

class HttpResponse(val code: Int, val body: ByteArray) {
    val text: String get() = body.toString(Charsets.UTF_8)
}

/** The one place HTTP happens, so the client can be tested without a server. */
fun interface HttpTransport {
    fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse

    /**
     * Fetches a large body, from byte [from] on. [into] opens where it goes: it is told whether what is there is gone on
     * with, for a server may send the whole of it all the same. [progress] counts from the first byte. Returns the status code.
     */
    fun download(url: String, headers: Map<String, String>, from: Long, into: (Boolean) -> java.io.OutputStream, progress: (Long) -> Unit): Int {
        val response = send("GET", url, headers + rangeFrom(from), null)
        if (response.code == 200 || response.code == 206) {
            into(response.code == 206).use { it.write(response.body) }
            progress((if (response.code == 206) from else 0) + response.body.size)
        }
        return response.code
    }

    /** What asks a server for the rest of a file. Nothing for the whole of it. */
    fun rangeFrom(from: Long): Map<String, String> = if (from > 0) mapOf("Range" to "bytes=$from-") else emptyMap()
}

/** Plain `HttpURLConnection`, which exists on Android and on the desktop JVM alike. */
class UrlConnectionTransport(private val timeoutMillis: Int = 30_000) : HttpTransport {
    override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
        val connection = (URI(url).toURL().openConnection() as HttpURLConnection)
        val server = URI(url).authority ?: url
        Reach.check(server)
        try {
            connection.requestMethod = method
            connection.connectTimeout = minOf(timeoutMillis, Reach.CONNECT_MILLIS)
            connection.readTimeout = timeoutMillis
            connection.instanceFollowRedirects = false
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
            }
            Reach.noting(server) { connection.connect() }
            if (body != null) connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            return HttpResponse(code, stream?.use { it.readBytes() } ?: ByteArray(0))
        } finally {
            connection.disconnect()
        }
    }

    override fun download(url: String, headers: Map<String, String>, from: Long, into: (Boolean) -> java.io.OutputStream, progress: (Long) -> Unit): Int {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        val server = URI(url).authority ?: url
        Reach.check(server)
        try {
            connection.connectTimeout = minOf(timeoutMillis, Reach.CONNECT_MILLIS)
            connection.readTimeout = timeoutMillis
            (headers + rangeFrom(from)).forEach { (name, value) -> connection.setRequestProperty(name, value) }
            Reach.noting(server) { connection.connect() }
            val code = connection.responseCode
            if (code != 200 && code != 206) return code
            connection.inputStream.use { input ->
                val buffer = ByteArray(256 * 1024)
                var done = if (code == 206) from else 0L
                into(code == 206).use { out ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        done += read
                        progress(done)
                    }
                }
            }
            return code
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * Whether a server could be reached a moment ago. A server that is away is found out in seconds, not
 * after the long wait a slow answer is allowed; and for a short while after, nothing tries it again. A
 * pass asks the server many things, and without this each one would wait its turn to find out the same.
 */
object Reach {
    /** How long opening a connection may take. A slow answer after that is still given its full time. */
    const val CONNECT_MILLIS = 5_000
    /** How long a server found away is left alone. Short, so one that is back is noticed soon. */
    const val AWAY_MILLIS = 10_000L

    const val SAID = "The server cannot be reached right now."

    @Volatile var clock: () -> Long = System::currentTimeMillis
    private val away = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Throws at once when [server] was found away a moment ago. */
    fun check(server: String) {
        val until = away[server] ?: return
        if (clock() < until) throw java.io.IOException(SAID)
        away.remove(server)
    }

    /** Runs [connect], and remembers the server as away when it cannot be reached at all. */
    fun <T> noting(server: String, connect: () -> T): T = try {
        connect().also { away.remove(server) }
    } catch (error: java.io.IOException) {
        away[server] = clock() + AWAY_MILLIS
        throw error
    }

    fun forget() = away.clear()
}

class RommException(val code: Int, message: String) : Exception(message)

/** What answered is no RomM: the sign-in page of a hotel, or a router's own page. The server was not reached. */
class NotRomM(message: String) : java.io.IOException(message)

/** What an error says of the server (PR-SYNC-4): that it did not answer, that it answered with an error, or that it does not know this device. */
enum class Answer { NONE, ERROR, REFUSED }

/** What [error] says of the server. Null for one that is not about the server: a fault of the app itself, or of a file on this device. */
fun answerOf(error: Throwable): Answer? = when {
    error is RommException && (error.code == 401 || error.code == 403) -> Answer.REFUSED
    // Sent on to another page, or an answer that has nothing in it a RomM would say: something else answered in its place.
    error is RommException && (error.code == 0 || error.code in 300..399 || error.code == 511) -> Answer.NONE
    error is RommException -> Answer.ERROR
    error is java.io.FileNotFoundException || error is java.nio.file.FileSystemException -> null
    error is java.io.IOException -> Answer.NONE
    else -> null
}

data class PairingStart(
    /** Secret the app keeps and polls with. Never shown. */
    val deviceCode: String,
    /** Short code the user checks against the one the server shows. */
    val userCode: String,
    /** Address the user opens to approve this device. */
    val approvalUrl: String,
    val expiresInSeconds: Long,
    val pollEverySeconds: Long,
)

sealed interface PairingStatus {
    data object Pending : PairingStatus
    data object SlowDown : PairingStatus
    data object Denied : PairingStatus
    data object Expired : PairingStatus
    data class Approved(val token: String, val deviceId: String, val scopes: List<String> = emptyList()) : PairingStatus
}

data class RemotePlatform(val id: Long, val folder: String, val name: String, val romCount: Long)

/** One file of a game on the server. */
data class RemoteFile(
    val id: Long,
    val name: String,
    /** The folder it is in below the game's own folder, with forward slashes. Empty for the game's folder itself. */
    val folder: String,
    val sizeBytes: Long,
    /** As the server worked it out: of an archive, of what is in it. */
    val md5: String? = null,
) {
    val path: String get() = if (folder.isEmpty()) name else "$folder/$name"
}

/** What the server holds for one game. */
data class RemoteSave(
    val id: Long,
    val romId: Long,
    /** The server's hash of the content, lower-case MD5. */
    val md5: String,
    val updatedAt: String,
    val fileName: String,
    val sizeBytes: Long,
    val fromDeviceId: String?,
    /** The server's line of versions this save belongs to. What a save was sent with is read from it. */
    val channelId: String? = null,
) {
    /** When the server was given this save. Null when it does not say. */
    val madeAt: Long? get() = timeOf(updatedAt)
}

/** A time as the server writes it. Null when there is none, or it cannot be read. */
internal fun timeOf(text: String?): Long? = runCatching { java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
    // Written without a zone, it is the server's own, which is UTC.
    ?: runCatching { java.time.LocalDateTime.parse(text).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }.getOrNull()

/** One version of a game's save as the server keeps it. */
data class ServerVersion(
    /** The server's id for the stored save file. */
    val saveId: Long,
    /** The server's hash of the content, lower-case MD5, when it gives one. */
    val md5: String?,
    /** When the server stored it, as the server writes times (ISO, UTC). */
    val storedAt: String,
    val sizeBytes: Long,
    /** The name of the device that sent it, when the server knows. */
    val device: String?,
    /** That device's number on the server. */
    val deviceId: String? = null,
    /** True when this device sent it. */
    val own: Boolean = false,
    /** For a memory-card game: the line of saves this version is on, and its place on it. */
    val channelId: String? = null,
    val snapshotId: Long? = null,
    /** The game it is a save of. */
    val romId: Long = 0,
    /** The name it was sent under, without the time the server puts in it. */
    val fileName: String = "",
    /** The line of saves it is on, and the emulator it was filed under, as the app that sent it named them. */
    val slot: String? = null,
    val emulator: String? = null,
)

private val STORED_AT = Regex("\\s*\\[\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}(?:-\\d+)?]")

/** A save's own file name: the server writes the time it stored each version into it, "Game [2026-01-31_10-20-30-400].srm". */
fun ownName(fileName: String): String = fileName.replace(STORED_AT, "")

/** A device that has sent saves to the server, and when it last did. No name when the server does not give one. */
data class SendingDevice(val id: String, val name: String?, val lastSave: Long)

/** A version this app pinned on the server, so that it can let go of it later. */
data class Pin(val channelId: String, val snapshotId: Long)

sealed interface UploadResult {
    data class Stored(val saveId: Long) : UploadResult

    /** The server's copy changed since this device last backed up, so nothing was overwritten. */
    data class Conflict(val detail: String) : UploadResult
}

/**
 * Talks to a RomM server. Written against RomM 5.5.2's API.
 *
 * The app never sees or stores the user's RomM password: the user approves the
 * device in RomM's own web page and the server hands back a scoped token.
 */
class RommClient(
    baseUrl: String,
    private val token: String? = null,
    private val transport: HttpTransport = UrlConnectionTransport(),
) {
    /** Told every device's id and name as a save's history gives them. RomM names another device nowhere else. */
    var onName: (String, String) -> Unit = { _, _ -> }

    /**
     * The line of saves this client reads and writes for each game. The server keeps one line per name:
     * RetroArch's saves are in one, and each other emulator's in its own, so the same game saved by two
     * emulators is two separate saves there, as it is on the device.
     */
    private var slot: String = SLOT

    /** Told each time a save or a save state is about to go up or come down: what "syncing" means to the user (PR-SYNC-6). */
    var onMove: () -> Unit = {}

    /** The same server and account, on another emulator's line of saves. */
    fun inSlot(name: String): RommClient = RommClient(base, token, transport).also { it.slot = name; it.cardLabel = cardLabel; it.onMove = onMove; it.onName = onName }

    /**
     * The name of the line a memory-card game's saves are kept under on the server. One for each emulator:
     * the same game on two emulators' cards is two saves, and each has its own history.
     */
    private var cardLabel: String = CHANNEL_LABEL

    /** The same server and account, on one emulator's line of memory-card saves. */
    fun forCards(label: String): RommClient = RommClient(base, token, transport).also { it.slot = slot; it.cardLabel = label; it.onMove = onMove }

    /** This emulator's line among a game's lines on the server, or null when it has none yet. */
    private fun ownChannel(channels: List<JsonObject>): JsonObject? =
        channels.firstOrNull { it["label"]?.jsonPrimitive?.contentOrNull == cardLabel && it["is_own"]?.jsonPrimitive?.contentOrNull == "true" }
            ?: channels.firstOrNull { it["label"]?.jsonPrimitive?.contentOrNull == cardLabel }

    private val base = baseUrl.trim().trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }

    /** Asks the server to start pairing this device. Needs no login. */
    fun startPairing(deviceIdentifier: String, deviceName: String, appVersion: String): PairingStart {
        val body = buildJsonObject {
            put("client_device_identifier", deviceIdentifier)
            put("name", deviceName)
            put("client", CLIENT_NAME)
            put("platform", "android")
            put("client_version", appVersion)
            put("requested_scopes", buildJsonArray { SCOPES.forEach { add(JsonPrimitive(it)) } })
        }
        val reply = parse(postJson("/api/auth/device/init", body, authorized = false, expected = setOf(200, 201))).jsonObject
        return PairingStart(
            deviceCode = reply.string("device_code"),
            userCode = reply.string("user_code"),
            approvalUrl = base + reply.string("verification_path_complete"),
            expiresInSeconds = reply["expires_in"]?.jsonPrimitive?.longOrNull ?: 600,
            pollEverySeconds = reply["interval"]?.jsonPrimitive?.longOrNull ?: 5,
        )
    }

    /** Checks whether the user has approved the device yet. */
    fun pollPairing(deviceCode: String): PairingStatus {
        val response = send("POST", "/api/auth/device/token", buildJsonObject { put("device_code", deviceCode) }, authorized = false)
        if (response.code == 200) {
            val reply = parse(response).jsonObject
            val scopes = (reply["scopes"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
            return PairingStatus.Approved(reply.string("access_token"), reply.string("device_id"), scopes)
        }
        return when (detailOf(response)) {
            "authorization_pending" -> PairingStatus.Pending
            "slow_down" -> PairingStatus.SlowDown
            "access_denied" -> PairingStatus.Denied
            "expired_token" -> PairingStatus.Expired
            else -> throw failure(response)
        }
    }

    fun platforms(): List<RemotePlatform> =
        listIn(parse(get("/api/platforms")), "consoles").map { it.jsonObject }.map {
            RemotePlatform(
                id = it.long("id"),
                folder = it.string("fs_slug"),
                name = it["custom_name"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: it.string("name"),
                romCount = it["rom_count"]?.jsonPrimitive?.longOrNull ?: 0,
            )
        }

    /** Lists every ROM of one platform, a page at a time. */
    fun roms(platform: RemotePlatform, pageSize: Int = 1000): List<RemoteRom> {
        val roms = mutableListOf<RemoteRom>()
        var offset = 0
        while (true) {
            val page = parse(
                get(
                    "/api/roms?platform_ids=${platform.id}&limit=$pageSize&offset=$offset" +
                        "&with_char_index=false&with_rom_id_index=false&with_provider_metadata=false",
                ),
            ).jsonObject
            val items = listIn(page, "games")
            for (item in items.map { it.jsonObject }) {
                // A game with a folder of its own goes by the folder's name, also when one file is all it holds (PR-GAME-2). A
                // folder has no ending: what the server takes for one, after a dot, is part of its name.
                val single = (item["has_simple_single_file"]?.jsonPrimitive?.contentOrNull ?: (item["has_multiple_files"]?.jsonPrimitive?.contentOrNull != "true").toString()) == "true"
                val fileName = item["fs_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                roms += RemoteRom(
                    item.long("id"), platform.folder, if (single) item.string("fs_name_no_ext") else fileName.ifEmpty { item.string("fs_name_no_ext") },
                    fileName = fileName,
                    sizeBytes = item["fs_size_bytes"]?.jsonPrimitive?.longOrNull ?: 0,
                    md5 = item["md5_hash"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                    cover = item["path_cover_small"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                    singleFile = single,
                )
            }
            offset += items.size
            val total = page["total"]?.jsonPrimitive?.longOrNull ?: offset.toLong()
            if (items.isEmpty() || offset >= total) break
        }
        return roms
    }

    // ---- games that share a memory card ----

    /**
     * The games of one platform whose saves live on a shared memory card, with the save-folder code the
     * server read from each disc. A game the server could not read a code from is left out.
     */
    fun cardGames(platform: RemotePlatform): List<CardGame> {
        val items = mutableListOf<kotlinx.serialization.json.JsonElement>()
        while (true) {
            val page = parse(
                get("/api/roms?platform_ids=${platform.id}&limit=1000&offset=${items.size}&with_char_index=false&with_rom_id_index=false&with_provider_metadata=false&with_files=true"),
            ).jsonObject
            val more = listIn(page, "games")
            items.addAll(more)
            if (more.isEmpty() || items.size >= (page["total"]?.jsonPrimitive?.longOrNull ?: 0)) break
        }
        return items.map { it.jsonObject }.mapNotNull { item ->
            val target = item["save_target"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val id = item.long("id")
            // A server that leaves a game's files out of the list is asked for each.
            val files = (item["files"] as? JsonArray)?.takeIf { it.isNotEmpty() } ?: parse(get("/api/roms/$id")).jsonObject["files"] as? JsonArray
            val fileId = files?.firstOrNull()?.jsonObject?.long("id") ?: return@mapNotNull null
            CardGame(RemoteRom(id, platform.folder, item.string("fs_name_no_ext")), target, fileId)
        }
    }

    /** The server's current save for a card game, or null when it has none. */
    fun channelSave(game: CardGame): ChannelSave? {
        val channels = parse(get("/api/channels?rom_file_id=${game.fileId}")).jsonArray.map { it.jsonObject }
        val channel = ownChannel(channels) ?: return null
        return channelSaveOf(channel.string("id"), channel["current"] as? JsonObject ?: return null)
    }

    /** The lines of saves of these games, in as few questions as there can be. A game that is gone from the server has none. */
    private fun channelsOf(games: List<CardGame>): List<JsonObject> = games.map { it.fileId }.distinct().sorted().chunked(100).flatMap { ids ->
        fun ask(some: List<Long>) = listIn(parse(get("/api/channels?" + some.joinToString("&") { "rom_file_id=$it" })), "memory card saves").map { it.jsonObject }
        // One game that is gone has the whole question refused: each is then asked about by itself.
        try { ask(ids) } catch (error: RommException) {
            if (error.code != 404 || ids.size == 1) { if (error.code == 404) emptyList() else throw error }
            else ids.flatMap { id -> try { ask(listOf(id)) } catch (one: RommException) { if (one.code == 404) emptyList() else throw one } }
        }
    }

    /** The server's current save for each of these card games that has one, by the game's file. */
    fun channelSaves(games: List<CardGame>): Map<Long, ChannelSave> = channelsOf(games).groupBy { it["rom_file_id"]?.jsonPrimitive?.longOrNull ?: -1 }
        .mapNotNull { (file, lines) -> ownChannel(lines)?.let { line -> (line["current"] as? JsonObject)?.let { channelSaveOf(line.string("id"), it) } }?.let { file to it } }.toMap()

    /** A short mark of which memory card saves the server holds of these games: [savesMark] does not say. */
    fun cardsMark(games: List<CardGame>): String =
        md5(channelsOf(games).map { "${it.string("id")} ${it["current_snapshot_id"]?.jsonPrimitive?.contentOrNull ?: (it["current"] as? JsonObject)?.long("id")}" }.sorted().joinToString("\n").toByteArray())

    private fun channelSaveOf(channelId: String, snapshot: JsonObject): ChannelSave? {
        val save = snapshot["save"] as? JsonObject ?: return null
        return ChannelSave(
            channelId = snapshot["channel_id"]?.jsonPrimitive?.contentOrNull ?: channelId,
            snapshotId = snapshot.long("id"),
            saveId = save.long("id"),
            md5 = save.string("content_hash").lowercase(),
            fromDevice = (snapshot["device"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull,
            // The save inside has no time of its own there: it is as old as the snapshot it came with.
            madeAt = timeOf(save["updated_at"]?.jsonPrimitive?.contentOrNull) ?: timeOf(snapshot["created_at"]?.jsonPrimitive?.contentOrNull),
        )
    }

    /**
     * Sends a whole memory card as one game's save; the server keeps only that game's part. Returns
     * null when the server's save was not the one [expected], in which case the server sets what was
     * sent aside and its current save stays.
     */
    fun pushCard(game: CardGame, card: ByteArray, expected: ChannelSave?, deviceId: String?): ChannelSave? {
        onMove()
        val manifest = buildJsonObject {
            put("rom_file_id", game.fileId)
            if (expected == null) {
                put("label", cardLabel)
                put("expected_current_id", null as Long?)
            } else {
                put("channel_id", expected.channelId)
                put("expected_current_id", expected.snapshotId)
            }
            put("save", buildJsonObject { put("hash", md5(card)); put("shape", "SINGLE"); put("format", "native") })
            put("emulator", CARD_EMULATOR)
        }
        // The server keeps the name of a card that holds this one game alone: it is the game's, as for any other save.
        val sent = game.rom.nameNoExtension.ifEmpty { "card" } + ".ps2"
        val boundary = "PixelRelay" + md5(card).take(16)
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Disposition: form-data; name=\"manifest\"\r\nContent-Type: application/json\r\n\r\n".toByteArray())
            write(manifest.toString().toByteArray())
            write("\r\n--$boundary\r\nContent-Disposition: form-data; name=\"save\"; filename=\"${sent.replace("\"", "%22")}\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
            write(card)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val query = deviceId?.let { "?device_id=${encode(it)}" }.orEmpty()
        val response = transport.send(
            "POST", "$base/api/snapshots$query",
            authHeaders() + ("Content-Type" to "multipart/form-data; boundary=$boundary"), body,
        )
        return when (response.code) {
            200, 201 -> channelSaveOf(expected?.channelId.orEmpty(), parse(response).jsonObject) ?: throw RommException(0, "the server stored the card but did not describe its save")
            409 -> null
            else -> throw failure(response)
        }
    }

    /** Returns [card] with one game's saves replaced by the server's, every other game untouched. */
    fun mergeIntoCard(save: ChannelSave, card: ByteArray, deviceId: String?): ByteArray {
        onMove()
        val boundary = "PixelRelay" + md5(card).take(16)
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Disposition: form-data; name=\"container\"; filename=\"card.ps2\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
            write(card)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val query = "core=$CARD_LAYOUT&container_path=${encode(CARD_PATH)}" + deviceId?.let { "&device_id=${encode(it)}" }.orEmpty()
        val response = transport.send(
            "POST", "$base/api/saves/${save.saveId}/content?$query",
            (authHeaders() - "Accept") + ("Content-Type" to "multipart/form-data; boundary=$boundary"), body,
        )
        if (response.code != 200) throw failure(response)
        return response.body
    }

    /**
     * Uploads one save. It goes into the "autosave" slot, where the server keeps
     * each upload as its own version, and is never sent with `overwrite`, so a
     * copy changed by another device is reported as a conflict, not replaced.
     */
    fun uploadSave(
        romId: Long,
        fileName: String,
        data: ByteArray,
        core: String?,
        deviceId: String?,
        /** Replace the server's current save even though another device changed it. Only ever set by the user's choice. */
        overwrite: Boolean = false,
    ): UploadResult {
        onMove()
        val query = buildString {
            append("rom_id=$romId&emulator=retroarch&slot=${encode(slot)}&content_hash=${md5(data)}")
            if (overwrite) append("&overwrite=true")
            if (core != null) append("&core=${encode(core)}")
            if (deviceId != null) append("&device_id=${encode(deviceId)}")
        }
        val boundary = "PixelRelay" + md5(fileName.toByteArray() + data.size.toString().toByteArray())
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\n".toByteArray())
            write("Content-Disposition: form-data; name=\"saveFile\"; filename=\"${fileName.replace("\"", "%22")}\"\r\n".toByteArray())
            write("Content-Type: application/octet-stream\r\n\r\n".toByteArray())
            write(data)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val response = transport.send(
            "POST",
            "$base/api/saves?$query",
            authHeaders() + ("Content-Type" to "multipart/form-data; boundary=$boundary"),
            body,
        )
        return when (response.code) {
            200, 201 -> UploadResult.Stored(parse(response).jsonObject.long("id"))
            409 -> storedCopyOf(romId, md5(data))?.let { UploadResult.Stored(it) }
                ?: UploadResult.Conflict(detailOf(response) ?: "the server's copy changed")
            else -> throw failure(response)
        }
    }

    /**
     * The id of the server's current save for this ROM, when it has exactly these bytes. When another
     * device uploaded the same save first, the server refuses ours as a conflict even though nothing
     * differs; that save is already safe. An older version with these bytes does not count: the server
     * has moved on, and this device is behind.
     */
    private fun storedCopyOf(romId: Long, contentHash: String): Long? {
        val body = try {
            parse(get("/api/saves?rom_id=$romId"))
        } catch (error: RommException) {
            return null
        }
        val saves = (body as? JsonArray) ?: (body as? JsonObject)?.get("items") as? JsonArray ?: return null
        val current = saves.map { it.jsonObject }
            .filter { it["slot"]?.jsonPrimitive?.contentOrNull == slot }
            .maxWithOrNull(newer)
            ?: return null
        return current.takeIf { it["content_hash"]?.jsonPrimitive?.contentOrNull.equals(contentHash, ignoreCase = true) }
            ?.long("id")
    }

    /** Which of two saves is the newer one. The server's times are whole seconds: of two in one second it is the one it took last, which has the higher number. */
    private val newer = compareBy<JsonObject> { it["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty() }.thenBy { it.long("id") }

    /** The server's current save for each game, by ROM id: the newest one in this app's slot. */
    fun currentSaves(): Map<Long, RemoteSave> = currentSavesBySlot { it == slot }[slot].orEmpty()

    /**
     * The server's current save for each game in every line of saves whose name [wanted] takes, by the
     * line's name and then by ROM id. One question to the server however many lines there are.
     */
    fun currentSavesBySlot(wanted: (String) -> Boolean): Map<String, Map<Long, RemoteSave>> {
        val body = parse(get("/api/saves"))
        val saves = listIn(body, "saves")
        return saves.map { it.jsonObject }
            .groupBy { it["slot"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            .filterKeys { it.isNotEmpty() && wanted(it) }
            .mapValues { (_, inLine) -> currentOf(inLine) }
    }

    /** The newest save the server has of one game in any of the lines [wanted] takes. One small question. */
    fun newestOf(romId: Long, wanted: (String) -> Boolean): RemoteSave? = listIn(parse(get("/api/saves?rom_id=$romId")), "saves").map { it.jsonObject }
        .filter { it.long("rom_id") == romId && it["slot"]?.jsonPrimitive?.contentOrNull.orEmpty().let { slot -> slot.isNotEmpty() && wanted(slot) } }
        .let(::currentOf)[romId]

    /** One save the server holds: what tells it from every other, the line it is filed under, and its game. */
    data class HeldThere(val mark: String, val slot: String, val romId: Long)

    /** Every save the server holds, in one small question. */
    fun savesHeld(): List<HeldThere> = listIn(parse(get("/api/saves")), "saves").map { it.jsonObject }
        .map { HeldThere("${it.long("id")} ${it["content_hash"]?.jsonPrimitive?.contentOrNull}", it["slot"]?.jsonPrimitive?.contentOrNull.orEmpty(), it.long("rom_id")) }

    /** A short mark of which saves the server holds. It changes when one is added, replaced or removed. */
    fun savesMark(): String = markOf(savesHeld())
    fun markOf(saves: List<HeldThere>): String = md5(saves.map { it.mark }.sorted().joinToString("\n").toByteArray())

    private fun currentOf(saves: List<JsonObject>): Map<Long, RemoteSave> =
        saves
            .mapNotNull { save ->
                val hash = save["content_hash"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                RemoteSave(
                    id = save.long("id"),
                    romId = save.long("rom_id"),
                    md5 = hash.lowercase(),
                    updatedAt = save["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    fileName = save["file_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    sizeBytes = save["file_size_bytes"]?.jsonPrimitive?.longOrNull ?: 0,
                    fromDeviceId = save["origin_device_id"]?.jsonPrimitive?.contentOrNull,
                    channelId = save["channel_id"]?.jsonPrimitive?.contentOrNull,
                )
            }
            .groupBy { it.romId }
            .mapValues { (_, versions) -> versions.maxWith(compareBy<RemoteSave> { it.updatedAt }.thenBy { it.id }) }

    /** Every version the server keeps of a game's save in this app's slot, newest first. */
    fun saveVersions(romId: Long, deviceNames: Map<String, String> = emptyMap(), ownDeviceId: String? = null): List<ServerVersion> =
        versions(romId, deviceNames, ownDeviceId) { it == slot }

    /** Every save the server has of a game, on every line and whoever sent it, newest first. */
    fun allVersions(romId: Long, deviceNames: Map<String, String> = emptyMap(), ownDeviceId: String? = null): List<ServerVersion> =
        versions(romId, deviceNames, ownDeviceId) { true }

    private fun versions(romId: Long, deviceNames: Map<String, String>, ownDeviceId: String?, wanted: (String?) -> Boolean): List<ServerVersion> {
        // Asked as this device, the server says with each save which devices have had it, by name. It no longer knowing
        // this device is no reason to show nothing.
        val body = ownDeviceId?.let { runCatching { parse(get("/api/saves?rom_id=$romId&device_id=${encode(it)}")) }.getOrNull() } ?: parse(get("/api/saves?rom_id=$romId"))
        val mine = listIn(body, "saves").map { it.jsonObject }.filter { wanted(it["slot"]?.jsonPrimitive?.contentOrNull) }
        val names = deviceNames.toMutableMap()
        for (save in mine) for (sync in (save["device_syncs"] as? JsonArray).orEmpty()) {
            val device = sync as? JsonObject ?: continue
            names[device["device_id"]?.jsonPrimitive?.contentOrNull ?: continue] = device["device_name"]?.jsonPrimitive?.contentOrNull ?: continue
        }
        // A sender not named there may be in the save's own history, which records who sent each version.
        // (The server's "is_own" on a device means it belongs to this account, not that it is this device.)
        val senders = mutableMapOf<Long, Pair<String?, Boolean>>()
        val unnamed = mine.filter { it["origin_device_id"]?.jsonPrimitive?.contentOrNull !in names }
        for (channel in unnamed.mapNotNull { it["channel_id"]?.jsonPrimitive?.contentOrNull }.distinct()) runCatching {
            for (snapshot in history(channel, 50)) {
                val id = (snapshot["save"] as? JsonObject)?.long("id") ?: continue
                val device = snapshot["device"] as? JsonObject ?: continue
                senders[id] = device["name"]?.jsonPrimitive?.contentOrNull to (ownDeviceId != null && device["id"]?.jsonPrimitive?.contentOrNull == ownDeviceId)
            }
        }
        return mine
            .map { save ->
                val from = save["origin_device_id"]?.jsonPrimitive?.contentOrNull
                val sender = senders[save.long("id")]
                ServerVersion(
                    saveId = save.long("id"),
                    md5 = save["content_hash"]?.jsonPrimitive?.contentOrNull?.lowercase(),
                    storedAt = save["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    sizeBytes = save["file_size_bytes"]?.jsonPrimitive?.longOrNull ?: 0,
                    // A sender the server will not name to this device is still known to be a different device.
                    device = from?.let { names[it] } ?: sender?.first ?: if (from != null && from != ownDeviceId) "Another device" else null,
                    deviceId = from,
                    own = (from != null && from == ownDeviceId) || sender?.second == true,
                    romId = romId,
                    fileName = ownName(save["file_name"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                    slot = save["slot"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                    emulator = save["emulator"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                )
            }
            .sortedWith(compareBy<ServerVersion> { it.storedAt }.thenBy { it.saveId }.reversed())
    }

    /** Every version the server keeps of a memory-card game's save, newest first. */
    fun cardVersions(game: CardGame, limit: Int = 20, ownDeviceId: String? = null): List<ServerVersion> {
        val channels = parse(get("/api/channels?rom_file_id=${game.fileId}")).jsonArray.map { it.jsonObject }
        val channel = ownChannel(channels) ?: return emptyList()
        val id = channel.string("id")
        val body = parse(get("/api/snapshots?channel_id=${encode(id)}&limit=$limit"))
        val list = (body as? JsonArray) ?: (body as? JsonObject)?.get("items") as? JsonArray ?: return emptyList()
        return list.map { it.jsonObject }.mapNotNull { snapshot ->
            val save = snapshot["save"] as? JsonObject ?: return@mapNotNull null
            val device = snapshot["device"] as? JsonObject
            ServerVersion(
                saveId = save.long("id"),
                md5 = save["content_hash"]?.jsonPrimitive?.contentOrNull?.lowercase(),
                storedAt = snapshot["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                sizeBytes = save["file_size_bytes"]?.jsonPrimitive?.longOrNull ?: 0,
                device = device?.get("name")?.jsonPrimitive?.contentOrNull,
                own = ownDeviceId != null && device?.get("id")?.jsonPrimitive?.contentOrNull == ownDeviceId,
                channelId = id,
                snapshotId = snapshot.long("id"),
                romId = game.rom.id,
                fileName = ownName(save["file_name"]?.jsonPrimitive?.contentOrNull.orEmpty()),
            )
        }.sortedWith(compareBy<ServerVersion> { it.storedAt }.thenBy { it.saveId }.reversed())
    }

    /** Fetches a save's bytes. With [deviceId] the server records that this device now has it. */
    fun downloadSave(saveId: Long, deviceId: String?): ByteArray {
        onMove()
        val query = deviceId?.let { "?device_id=${encode(it)}" }.orEmpty()
        val response = transport.send("GET", "$base/api/saves/$saveId/content$query", authHeaders() - "Accept", null)
        if (response.code != 200) throw failure(response)
        return response.body
    }

    /** Pins or unpins one version in a channel's history. A pinned version is never pruned and is not counted against the limit. */
    // ---- save states ----

    private fun stateOf(item: JsonObject): RemoteState = RemoteState(
        id = item.long("id"),
        romId = item.long("rom_id"),
        fileName = item["file_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        md5 = item["content_hash"]?.jsonPrimitive?.contentOrNull?.lowercase(),
        updatedAtMillis = timeOf(item["updated_at"]?.jsonPrimitive?.contentOrNull) ?: 0,
        sizeBytes = item["file_size_bytes"]?.jsonPrimitive?.longOrNull ?: 0,
        folder = item["core"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
        emulator = item["emulator"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
        fromDeviceId = item["origin_device_id"]?.jsonPrimitive?.contentOrNull,
    )


    /** Every save state this account has on the server. */
    fun states(): List<RemoteState> {
        val body = parse(get("/api/states"))
        return listIn(body, "save states").map { stateOf(it.jsonObject) }
    }

    /** Every save state the server has of one game, whichever emulator or app made it. */
    fun statesOf(romId: Long): List<RemoteState> = listIn(parse(get("/api/states?rom_id=$romId")), "save states").map { stateOf(it.jsonObject) }.filter { it.romId == romId }

    /** Stores a save state under its own file name, replacing the one of that name the game already has. */
    fun uploadState(romId: Long, fileName: String, data: ByteArray, core: String?, deviceId: String?, emulator: String = "retroarch"): RemoteState {
        onMove()
        val query = buildString {
            append("rom_id=$romId&emulator=${encode(emulator)}")
            if (core != null) append("&core=${encode(core)}")
            if (deviceId != null) append("&device_id=${encode(deviceId)}")
        }
        val boundary = "PixelRelay" + md5(fileName.toByteArray() + data.size.toString().toByteArray())
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\n".toByteArray())
            write("Content-Disposition: form-data; name=\"stateFile\"; filename=\"${fileName.replace("\"", "%22")}\"\r\n".toByteArray())
            write("Content-Type: application/octet-stream\r\n\r\n".toByteArray())
            write(data)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val response = transport.send("POST", "$base/api/states?$query", authHeaders() + ("Content-Type" to "multipart/form-data; boundary=$boundary"), body)
        if (response.code !in setOf(200, 201)) throw failure(response)
        return stateOf(parse(response).jsonObject)
    }

    fun downloadState(stateId: Long): ByteArray {
        onMove()
        val response = transport.send("GET", "$base/api/states/$stateId/content", authHeaders() - "Accept", null)
        if (response.code != 200) throw failure(response)
        return response.body
    }

    /** Records on the server that a device holds a save with these contents, without it having fetched the save. */
    fun confirmHolds(saveId: Long, deviceId: String, md5: String) {
        postJson("/api/saves/$saveId/downloaded", buildJsonObject { put("device_id", JsonPrimitive(deviceId)); put("content_hash", JsonPrimitive(md5)) }, authorized = true, expected = setOf(200, 201))
    }

    fun pinSnapshot(snapshotId: Long, pinned: Boolean = true) {
        val response = send("PATCH", "/api/snapshots/$snapshotId", buildJsonObject { put("is_pinned", JsonPrimitive(pinned)) }, authorized = true)
        if (response.code !in setOf(200, 204)) throw failure(response)
    }

    /** Pins the version that holds one stored save. Returns the pin, or null when that version cannot be found. */
    fun pinSave(romId: Long, saveId: Long): Pin? {
        val body = parse(get("/api/saves?rom_id=$romId"))
        val saves = (body as? JsonArray) ?: (body as? JsonObject)?.get("items") as? JsonArray ?: return null
        val channel = saves.map { it.jsonObject }.firstOrNull { it.long("id") == saveId }?.get("channel_id")?.jsonPrimitive?.contentOrNull ?: return null
        val snapshot = history(channel, 10).firstOrNull { (it["save"] as? JsonObject)?.long("id") == saveId } ?: return null
        pinSnapshot(snapshot.long("id"))
        return Pin(channel, snapshot.long("id"))
    }

    private fun history(channelId: String, limit: Int): List<JsonObject> {
        val listed = parse(get("/api/snapshots?channel_id=${encode(channelId)}&limit=$limit"))
        return ((listed as? JsonArray) ?: (listed as? JsonObject)?.get("items") as? JsonArray).orEmpty().map { it.jsonObject }.onEach { one ->
            val device = one["device"] as? JsonObject ?: return@onEach
            onName(device["id"]?.jsonPrimitive?.contentOrNull ?: return@onEach, device["name"]?.jsonPrimitive?.contentOrNull ?: return@onEach)
        }
    }

    /**
     * Lets go of pins this app made, once they have done their job. A pin is kept while its version is
     * the current one, or while the server still holds another, counted copy of the same content: until
     * then, unpinning would put a duplicate in the limited history. After that the pinned version is the
     * only copy, an ordinary earlier version, and is unpinned so pins do not pile up. Only [pins] are
     * touched, never a pin the user made. Returns the pins still in place.
     */
    fun releasePins(pins: Collection<Pin>): Set<Pin> {
        val kept = mutableSetOf<Pin>()
        for ((channel, mine) in pins.groupBy { it.channelId }) {
            val rows = runCatching { history(channel, 50) }.getOrElse { kept += mine; continue }
            fun hash(row: JsonObject) = (row["save"] as? JsonObject)?.get("content_hash")?.jsonPrimitive?.contentOrNull
            fun pinned(row: JsonObject) = row["is_pinned"]?.jsonPrimitive?.contentOrNull == "true"
            val current = rows.firstOrNull()?.long("id")
            for (pin in mine) {
                val row = rows.firstOrNull { it.long("id") == pin.snapshotId } ?: continue // gone from the server: nothing to keep track of
                if (!pinned(row)) continue // unpinned by someone else
                val twin = hash(row) != null && rows.any { it.long("id") != pin.snapshotId && !pinned(it) && hash(it) == hash(row) }
                if (pin.snapshotId == current || twin) { kept += pin; continue }
                runCatching { pinSnapshot(pin.snapshotId, pinned = false) }.onFailure { kept += pin }
            }
        }
        return kept
    }

    /** The names devices paired with this account gave themselves, by device id, for saying where a save came from. */
    fun deviceNames(): Map<String, String> = runCatching {
        parse(get("/api/devices")).jsonArray.map { it.jsonObject }
            .associate { it.string("id") to (it["name"]?.jsonPrimitive?.contentOrNull ?: "another device") }
    }.getOrDefault(emptyMap())

    /**
     * Every device that has sent a save to this account, and when it last did, the latest first. Read from the saves
     * themselves: the server shows a device only itself. Asked as this device ([own]), it says with each save which devices
     * have had it, by name; else a name comes from [known], or from the history of the device's latest saves.
     * A device that was connected twice under one name is one line, with its latest save.
     */
    fun devicesSending(known: Map<String, String> = emptyMap(), own: String? = null): List<SendingDevice> {
        val body = own?.let { runCatching { parse(get("/api/saves?device_id=${encode(it)}")) }.getOrNull() } ?: parse(get("/api/saves"))
        val all = listIn(body, "saves").map { it.jsonObject }
        val told = all.flatMap { (it["device_syncs"] as? JsonArray).orEmpty() }.mapNotNull { it as? JsonObject }
            .mapNotNull { (it["device_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null) to (it["device_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null) }.toMap()
        val sent = all
            .filter { it["origin_device_id"]?.jsonPrimitive?.contentOrNull != null }
            .groupBy { it.string("origin_device_id") }
            .mapValues { (_, all) -> all.sortedWith(newer.reversed()) }
        val names = known + told + deviceNames()
        return sent.map { (id, saves) ->
            val name = names[id] ?: saves.mapNotNull { it["channel_id"]?.jsonPrimitive?.contentOrNull }.distinct().take(5).firstNotNullOfOrNull { channel ->
                runCatching { history(channel, 50) }.getOrDefault(emptyList()).firstNotNullOfOrNull { one ->
                    (one["device"] as? JsonObject)?.takeIf { it["id"]?.jsonPrimitive?.contentOrNull == id }?.get("name")?.jsonPrimitive?.contentOrNull
                }
            }
            val at = saves.first()["updated_at"]?.jsonPrimitive?.contentOrNull
            // A time without a zone is the server's own, which is UTC.
            SendingDevice(id, name, timeOf(at) ?: timeOf(at + "Z") ?: 0)
        }.sortedWith(compareBy({ it.id != own }, { -it.lastSave })).distinctBy { it.name ?: it.id }.sortedByDescending { it.lastSave }
    }

    // ---- the game library: fetching games, and pictures. No game is sent: the server is filled on the PC (PR-GAME-3) ----

    /** Asks the server to look at its games folder again, so games copied there on the PC are listed (PR-SETUP-3). Returns the job to wait on. */
    fun startScan(platformIds: List<Long>): String {
        val body = buildJsonObject {
            put("type", "quick")
            put("platforms", buildJsonArray { platformIds.forEach { add(JsonPrimitive(it)) } })
        }
        val reply = parse(postJson("/api/tasks/scan", body, authorized = true, expected = setOf(200, 201, 202))).jsonObject
        return reply.string("task_id")
    }

    /** True once a job the server was given has ended, whether it worked or not. */
    fun taskEnded(taskId: String): Boolean {
        val status = parse(get("/api/tasks/$taskId")).jsonObject["status"]?.jsonPrimitive?.contentOrNull
        return status in setOf("finished", "failed", "stopped", "canceled")
    }

    /** Fetches one game file into [into], streaming. [progress] is told how many bytes have arrived. */
    fun downloadRom(rom: RemoteRom, to: java.io.File, progress: (Long) -> Unit = {}) =
        fetch("$base/api/roms/${rom.id}/content/${encode(rom.fileName.ifEmpty { rom.nameNoExtension })}", to, rom.sizeBytes, progress)

    /**
     * Fetches a file into [to], going on from what is there of it already (PR-GAME-4). [size] is what the server says it has;
     * zero when it does not say, and then it is fetched from the start.
     */
    private fun fetch(url: String, to: java.io.File, size: Long, progress: (Long) -> Unit) {
        val there = to.length()
        if (size > 0 && there == size) return progress(size)
        val from = if (there in 1 until size) there else 0
        var code = transport.download(url, authHeaders() - "Accept", from, { goOn -> java.io.FileOutputStream(to, goOn) }, progress)
        // What is here is not part of what is there now: the whole of it is fetched.
        if (code == 416 && from > 0) code = transport.download(url, authHeaders() - "Accept", 0, { java.io.FileOutputStream(to) }, progress)
        if (code != 200 && code != 206) throw RommException(code, "the server answered $code")
    }

    /**
     * The files of one game as the server keeps it: one for most, and every file of a game kept as a folder.
     * The server's list of games does not say; it is asked game by game.
     */
    fun romFiles(romId: Long): List<RemoteFile> {
        val rom = parse(get("/api/roms/$romId")).jsonObject
        val own = (rom["fs_path"]?.jsonPrimitive?.contentOrNull.orEmpty().trim('/') + "/" + rom["fs_name"]?.jsonPrimitive?.contentOrNull.orEmpty()).trim('/')
        return (rom["files"] as? JsonArray).orEmpty().map { it.jsonObject }
            .filter { it["missing_from_fs"]?.jsonPrimitive?.contentOrNull != "true" }
            .map { file ->
                val at = file["file_path"]?.jsonPrimitive?.contentOrNull.orEmpty().trim('/')
                RemoteFile(file.long("id"), file.string("file_name"), if (at.startsWith("$own/")) at.removePrefix("$own/") else "", file["file_size_bytes"]?.jsonPrimitive?.longOrNull ?: 0,
                    file["md5_hash"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank))
            }
    }

    /** The files of the server's games, piece by piece, for telling which game a file is (PR-MATCH-1). */
    fun pieces(): ServerFiles = object : ServerFiles {
        override fun files(romId: Long) = romFiles(romId)
        override fun piece(rom: RemoteRom, file: RemoteFile?, from: Long, length: Int): ByteArray {
            val url = "$base/api/roms/${rom.id}/content/" + if (file == null) encode(rom.fileName.ifEmpty { rom.nameNoExtension }) else "${encode(file.name)}?file_ids=${file.id}"
            val into = Piece(length)
            val code = try {
                transport.download(url, authHeaders() - "Accept" + ("Range" to "bytes=$from-${from + length - 1}"), 0, { part -> into.apply { skip = if (part) 0 else from; whole = !part } }, {})
            } catch (_: PieceComplete) { 200 }
            if (code != 200 && code != 206) throw RommException(code, "the server answered $code")
            if (into.size() < length) throw java.io.IOException("the server sent less than was asked for")
            return into.toByteArray()
        }
    }

    /** Takes [length] bytes and no more. A server that sends the whole file all the same is cut off when they are there. */
    private class Piece(private val length: Int) : java.io.ByteArrayOutputStream(length) {
        var skip = 0L
        /** The answer begins at the start of the file, whatever was asked for. */
        var whole = false
        private var begun = false
        override fun write(b: ByteArray, off: Int, len: Int) {
            // A page in place of the file, such as a sign-in page of something between: that is no answer, and says nothing of the game.
            if (!begun && len > 0) { begun = true; if (skip > 0 || whole) String(b, off, minOf(len, 64), Charsets.ISO_8859_1).trimStart().lowercase().let { if (it.startsWith("<!doctype") || it.startsWith("<html")) throw java.io.IOException("the server sent a page and not the file") } }
            val over = minOf(skip, len.toLong()).toInt()
            skip -= over
            val take = minOf(len - over, length - count)
            if (take > 0) super.write(b, off + over, take)
            if (count == length && len - over > take) throw PieceComplete()
        }
        override fun write(b: ByteArray) = write(b, 0, b.size)
        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
    }
    private class PieceComplete : RuntimeException(null, null, false, false)

    /** Fetches one file of a game kept as a folder, going on from what is there of it. */
    fun downloadRomFile(rom: RemoteRom, file: RemoteFile, to: java.io.File, progress: (Long) -> Unit = {}) =
        fetch("$base/api/roms/${rom.id}/content/${encode(file.name)}?file_ids=${file.id}", to, file.sizeBytes, progress)

    /** A game's small cover picture, or null when the server has none. */
    fun cover(rom: RemoteRom): ByteArray? {
        val path = rom.cover ?: return null
        // The server gives the whole path from its own root, or only the part below its pictures: either is asked for as it is meant.
        val below = path.trimStart('/').replace(" ", "%20")
        val whole = if (below.startsWith("assets/")) below else "assets/romm/resources/$below"
        val response = transport.send("GET", "$base/$whole", authHeaders() - "Accept", null)
        return response.body.takeIf { response.code == 200 && it.isNotEmpty() }
    }

    private fun get(path: String): HttpResponse =
        transport.send("GET", base + path, authHeaders(), null).also { if (it.code != 200) throw failure(it) }

    private fun postJson(path: String, body: JsonObject, authorized: Boolean, expected: Set<Int>): HttpResponse =
        send("POST", path, body, authorized).also { if (it.code !in expected) throw failure(it) }

    private fun send(method: String, path: String, body: JsonObject, authorized: Boolean): HttpResponse =
        transport.send(
            method,
            base + path,
            (if (authorized) authHeaders() else emptyMap()) + ("Content-Type" to "application/json"),
            body.toString().toByteArray(),
        )

    private fun authHeaders(): Map<String, String> {
        val value = requireNotNull(token) { "this call needs a paired device" }
        return mapOf("Authorization" to "Bearer $value", "Accept" to "application/json")
    }

    private fun parse(response: HttpResponse): JsonElement = runCatching { json.parseToJsonElement(response.text) }.getOrElse { unusable(); throw NotRomM("the answer is not one of RomM's") }

    private fun unusable() { (transport as? AskedOnce)?.forget() }

    /** The list in an answer. An answer without one is trouble, never an empty list: "no saves there" would be acted on. */
    private fun listIn(body: JsonElement, what: String): JsonArray =
        (body as? JsonArray) ?: (body as? JsonObject)?.get("items") as? JsonArray ?: run { unusable(); throw RommException(0, "the server's list of $what could not be read") }

    private fun detailOf(response: HttpResponse): String? = runCatching {
        when (val detail = parse(response).jsonObject["detail"]) {
            is JsonPrimitive -> detail.contentOrNull
            null -> null
            else -> detail.toString()
        }
    }.getOrNull()

    /** Builds an error that never includes the token or the request body. */
    private fun failure(response: HttpResponse) =
        RommException(response.code, "the server answered ${response.code}" + (detailOf(response)?.let { ": $it" } ?: ""))

    private fun JsonObject.string(name: String): String =
        this[name]?.jsonPrimitive?.contentOrNull ?: throw RommException(0, "the server's answer has no '$name'")

    private fun JsonObject.long(name: String): Long =
        this[name]?.jsonPrimitive?.longOrNull ?: throw RommException(0, "the server's answer has no '$name'")

    companion object {
        const val CLIENT_NAME = "PixelRelay"
        const val SLOT = "autosave"

        /** The server's names for standalone PS2 emulators' card layout, and the label of the save line this app keeps. */
        const val CARD_LAYOUT = "pcsx2_standalone"
        const val CARD_PATH = "memcards/Mcd001.ps2"
        const val CARD_EMULATOR = "pcsx2"
        const val CHANNEL_LABEL = "Main"

        /**
         * All that is asked for when pairing: read the library, read and write saves, manage this device, and have the server
         * look at its games folder again (PR-SETUP-3). Never the right to add or change a game or a system's folder (PR-GAME-3).
         */
        val SCOPES = listOf("platforms.read", "roms.read", "assets.read", "assets.write", "devices.read", "devices.write", "tasks.run")

        /** RomM identifies save content by lower-case MD5. */
        fun md5(data: ByteArray): String =
            MessageDigest.getInstance("MD5").digest(data).joinToString("") { "%02x".format(it) }

        private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
