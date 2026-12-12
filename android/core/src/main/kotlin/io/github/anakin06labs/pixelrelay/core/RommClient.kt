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
}

/** Plain `HttpURLConnection`, which exists on Android and on the desktop JVM alike. */
class UrlConnectionTransport(private val timeoutMillis: Int = 30_000) : HttpTransport {
    override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            connection.instanceFollowRedirects = false
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            return HttpResponse(code, stream?.use { it.readBytes() } ?: ByteArray(0))
        } finally {
            connection.disconnect()
        }
    }
}

class RommException(val code: Int, message: String) : Exception(message)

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
    data class Approved(val token: String, val deviceId: String) : PairingStatus
}

data class RemotePlatform(val id: Long, val folder: String, val name: String, val romCount: Long)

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
)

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
        val reply = parse(postJson("/api/auth/device/init", body, authorised = false, expected = setOf(200, 201))).jsonObject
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
        val response = send("POST", "/api/auth/device/token", buildJsonObject { put("device_code", deviceCode) }, authorised = false)
        if (response.code == 200) {
            val reply = parse(response).jsonObject
            return PairingStatus.Approved(reply.string("access_token"), reply.string("device_id"))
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
        parse(get("/api/platforms")).jsonArray.map { it.jsonObject }.map {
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
            val items = page["items"] as? JsonArray ?: break
            for (item in items.map { it.jsonObject }) {
                roms += RemoteRom(item.long("id"), platform.folder, item.string("fs_name_no_ext"))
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
        val page = parse(
            get("/api/roms?platform_ids=${platform.id}&limit=1000&with_char_index=false&with_rom_id_index=false&with_provider_metadata=false"),
        ).jsonObject
        val items = page["items"] as? JsonArray ?: return emptyList()
        return items.map { it.jsonObject }.mapNotNull { item ->
            val target = item["save_target"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val id = item.long("id")
            // The list leaves a game's files out, so each is asked for.
            val files = parse(get("/api/roms/$id")).jsonObject["files"] as? JsonArray
            val fileId = files?.firstOrNull()?.jsonObject?.long("id") ?: return@mapNotNull null
            CardGame(RemoteRom(id, platform.folder, item.string("fs_name_no_ext")), target, fileId)
        }
    }

    /** The server's current save for a card game, or null when it has none. */
    fun channelSave(game: CardGame): ChannelSave? {
        val channels = parse(get("/api/channels?rom_file_id=${game.fileId}")).jsonArray.map { it.jsonObject }
        val channel = channels.firstOrNull { it["is_own"]?.jsonPrimitive?.contentOrNull == "true" } ?: channels.firstOrNull() ?: return null
        return channelSaveOf(channel.string("id"), channel["current"] as? JsonObject ?: return null)
    }

    private fun channelSaveOf(channelId: String, snapshot: JsonObject): ChannelSave? {
        val save = snapshot["save"] as? JsonObject ?: return null
        return ChannelSave(
            channelId = snapshot["channel_id"]?.jsonPrimitive?.contentOrNull ?: channelId,
            snapshotId = snapshot.long("id"),
            saveId = save.long("id"),
            md5 = save.string("content_hash").lowercase(),
            fromDevice = (snapshot["device"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull,
        )
    }

    /**
     * Sends a whole memory card as one game's save; the server keeps only that game's part. Returns
     * null when the server's save was not the one [expected], in which case the server sets what was
     * sent aside and its current save stays.
     */
    fun pushCard(game: CardGame, card: ByteArray, expected: ChannelSave?, deviceId: String?): ChannelSave? {
        val manifest = buildJsonObject {
            put("rom_file_id", game.fileId)
            if (expected == null) {
                put("label", CHANNEL_LABEL)
                put("expected_current_id", null as Long?)
            } else {
                put("channel_id", expected.channelId)
                put("expected_current_id", expected.snapshotId)
            }
            put("save", buildJsonObject { put("hash", md5(card)); put("shape", "SINGLE"); put("format", "native") })
            put("emulator", CARD_EMULATOR)
        }
        val boundary = "PixelRelay" + md5(card).take(16)
        val body = ByteArrayOutputStream().apply {
            write("--$boundary\r\nContent-Disposition: form-data; name=\"manifest\"\r\nContent-Type: application/json\r\n\r\n".toByteArray())
            write(manifest.toString().toByteArray())
            write("\r\n--$boundary\r\nContent-Disposition: form-data; name=\"save\"; filename=\"card.ps2\"\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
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
        val query = buildString {
            append("rom_id=$romId&emulator=retroarch&slot=$SLOT&content_hash=${md5(data)}")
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
            .filter { it["slot"]?.jsonPrimitive?.contentOrNull == SLOT }
            .maxByOrNull { it["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            ?: return null
        return current.takeIf { it["content_hash"]?.jsonPrimitive?.contentOrNull.equals(contentHash, ignoreCase = true) }
            ?.long("id")
    }

    /** The server's current save for each game, by ROM id: the newest one in this app's slot. */
    fun currentSaves(): Map<Long, RemoteSave> {
        val body = parse(get("/api/saves"))
        val saves = (body as? JsonArray) ?: (body as? JsonObject)?.get("items") as? JsonArray ?: return emptyMap()
        return saves.map { it.jsonObject }
            .filter { it["slot"]?.jsonPrimitive?.contentOrNull == SLOT }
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
                )
            }
            .groupBy { it.romId }
            .mapValues { (_, versions) -> versions.maxBy { it.updatedAt } }
    }

    /** Fetches a save's bytes. With [deviceId] the server records that this device now has it. */
    fun downloadSave(saveId: Long, deviceId: String?): ByteArray {
        val query = deviceId?.let { "?device_id=${encode(it)}" }.orEmpty()
        val response = transport.send("GET", "$base/api/saves/$saveId/content$query", authHeaders() - "Accept", null)
        if (response.code != 200) throw failure(response)
        return response.body
    }

    /** Removes every version of a game's save in this app's slot. Only ever called on the user's explicit, confirmed choice. */
    fun deleteSavesOf(romId: Long) {
        val body = parse(get("/api/saves?rom_id=$romId"))
        val saves = (body as? JsonArray) ?: (body as? JsonObject)?.get("items") as? JsonArray ?: return
        val ids = saves.map { it.jsonObject }.filter { it["slot"]?.jsonPrimitive?.contentOrNull == SLOT }.map { it.long("id") }
        if (ids.isNotEmpty()) deleteSaves(ids)
    }

    /** Removes saves from the server for good. */
    fun deleteSaves(saveIds: List<Long>) {
        val body = buildJsonObject { put("saves", buildJsonArray { saveIds.forEach { add(JsonPrimitive(it)) } }) }
        postJson("/api/saves/delete", body, authorised = true, expected = setOf(200, 204))
    }

    /** The names devices paired with this account gave themselves, by device id, for saying where a save came from. */
    fun deviceNames(): Map<String, String> = runCatching {
        parse(get("/api/devices")).jsonArray.map { it.jsonObject }
            .associate { it.string("id") to (it["name"]?.jsonPrimitive?.contentOrNull ?: "another device") }
    }.getOrDefault(emptyMap())

    private fun get(path: String): HttpResponse =
        transport.send("GET", base + path, authHeaders(), null).also { if (it.code != 200) throw failure(it) }

    private fun postJson(path: String, body: JsonObject, authorised: Boolean, expected: Set<Int>): HttpResponse =
        send("POST", path, body, authorised).also { if (it.code !in expected) throw failure(it) }

    private fun send(method: String, path: String, body: JsonObject, authorised: Boolean): HttpResponse =
        transport.send(
            method,
            base + path,
            (if (authorised) authHeaders() else emptyMap()) + ("Content-Type" to "application/json"),
            body.toString().toByteArray(),
        )

    private fun authHeaders(): Map<String, String> {
        val value = requireNotNull(token) { "this call needs a paired device" }
        return mapOf("Authorization" to "Bearer $value", "Accept" to "application/json")
    }

    private fun parse(response: HttpResponse): JsonElement = json.parseToJsonElement(response.text)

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

        /** Only what a backup needs: read the library, read and write saves, manage this device. */
        val SCOPES = listOf("platforms.read", "roms.read", "assets.read", "assets.write", "devices.read", "devices.write")

        /** RomM identifies save content by lower-case MD5. */
        fun md5(data: ByteArray): String =
            MessageDigest.getInstance("MD5").digest(data).joinToString("") { "%02x".format(it) }

        private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
