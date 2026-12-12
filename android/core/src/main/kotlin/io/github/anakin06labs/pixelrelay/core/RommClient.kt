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

    /**
     * Uploads one save. It goes into the "autosave" slot, where the server keeps
     * each upload as its own version, and is never sent with `overwrite`, so a
     * copy changed by another device is reported as a conflict, not replaced.
     */
    fun uploadSave(romId: Long, fileName: String, data: ByteArray, core: String?, deviceId: String?): UploadResult {
        val query = buildString {
            append("rom_id=$romId&emulator=retroarch&slot=$SLOT&content_hash=${md5(data)}")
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
     * The id of a save the server already holds for this ROM with exactly these bytes, if there is one.
     * When another device uploaded the same save first, the server refuses ours as a conflict even though
     * nothing differs; that save is already safe.
     */
    private fun storedCopyOf(romId: Long, contentHash: String): Long? {
        val body = try {
            parse(get("/api/saves?rom_id=$romId"))
        } catch (error: RommException) {
            return null
        }
        val saves = (body as? JsonArray) ?: (body as? JsonObject)?.get("items") as? JsonArray ?: return null
        return saves.map { it.jsonObject }
            .firstOrNull { it["content_hash"]?.jsonPrimitive?.contentOrNull.equals(contentHash, ignoreCase = true) }
            ?.long("id")
    }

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

        /** Only what a backup needs: read the library, read and write saves, manage this device. */
        val SCOPES = listOf("platforms.read", "roms.read", "assets.read", "assets.write", "devices.read", "devices.write")

        /** RomM identifies save content by lower-case MD5. */
        fun md5(data: ByteArray): String =
            MessageDigest.getInstance("MD5").digest(data).joinToString("") { "%02x".format(it) }

        private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
