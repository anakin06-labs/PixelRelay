package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.HttpResponse
import io.github.anakin06labs.pixelrelay.core.HttpTransport
import io.github.anakin06labs.pixelrelay.core.RommClient
import java.io.IOException

/**
 * A stand-in for the server, answering the questions the app asks of a real one, in memory. It keeps
 * games and save files by line, as the real one does, and counts what it is asked, so a check can say
 * "nothing was sent" or "the server was not asked again".
 */
class FakeServer : HttpTransport {
    class Game(val id: Long, val system: String, val name: String)
    class Save(val id: Long, val romId: Long, val slot: String, val fileName: String, val data: ByteArray, val at: Long, val device: String?)

    val games = mutableListOf<Game>()
    val saves = mutableListOf<Save>()
    /** Every request, as "GET /api/saves". */
    val asked = mutableListOf<String>()
    /** Out of reach: every request fails as a dead network would. */
    var down = false
    private var nextId = 100L
    private var clock = 1_000L

    val uploads get() = asked.count { it.startsWith("POST /api/saves?") }

    /** A save another device sent. */
    fun hold(romId: Long, slot: String, fileName: String, data: ByteArray) { saves += Save(nextId++, romId, slot, fileName, data, clock++, "another") }

    private fun json(text: String) = HttpResponse(200, text.toByteArray())
    private fun quoted(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    private fun stamp(at: Long) = "2026-01-01T00:%02d:%02d".format(at / 60 % 60, at % 60)

    private fun saveJson(save: Save) = "{\"id\":${save.id},\"rom_id\":${save.romId},\"slot\":${quoted(save.slot)},\"content_hash\":\"${RommClient.md5(save.data)}\"," +
        "\"updated_at\":\"${stamp(save.at)}\",\"file_name\":${quoted(save.fileName)},\"file_size_bytes\":${save.data.size},\"origin_device_id\":${save.device?.let(::quoted)},\"channel_id\":\"${save.romId}-${save.slot}\"}"

    /** Save states by game and file name, as the server lists them. */
    val states = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val stateData = java.util.concurrent.ConcurrentHashMap<Long, ByteArray>()
    fun holdState(romId: Long, name: String, data: ByteArray): String =
        "{\"id\":${nextId.also { stateData[it] = data; nextId++ }},\"rom_id\":$romId,\"file_name\":${quoted(name)},\"content_hash\":\"${RommClient.md5(data)}\",\"updated_at\":\"${stamp(clock++)}\",\"file_size_bytes\":${data.size},\"core\":\"mGBA\"}".also { states["$romId/$name"] = it }

    override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
        val path = url.substringAfter("://").substringAfter('/', "").let { "/$it" }
        asked += "$method $path"
        if (down) throw IOException("the server cannot be reached")
        val query = path.substringAfter('?', "").split('&').filter { '=' in it }.associate { java.net.URLDecoder.decode(it.substringBefore('='), "UTF-8") to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val plain = path.substringBefore('?')
        return when {
            method == "GET" && plain == "/api/platforms" -> json(games.map { it.system }.distinct().mapIndexed { index, system ->
                "{\"id\":${index + 1},\"fs_slug\":\"$system\",\"name\":\"$system\",\"rom_count\":${games.count { it.system == system }}}" }.joinToString(",", "[", "]"))
            method == "GET" && plain == "/api/roms" -> {
                val system = games.map { it.system }.distinct().getOrNull((query["platform_ids"]?.toIntOrNull() ?: 0) - 1)
                val items = games.filter { it.system == system }
                json("{\"items\":" + items.joinToString(",", "[", "]") { "{\"id\":${it.id},\"fs_name_no_ext\":${quoted(it.name)},\"fs_name\":${quoted(it.name + ".zip")},\"fs_size_bytes\":10,\"has_multiple_files\":false}" } + ",\"total\":${items.size}}")
            }
            method == "GET" && plain == "/api/saves" -> json(saves.filter { query["rom_id"] == null || it.romId.toString() == query["rom_id"] }.joinToString(",", "[", "]", transform = ::saveJson))
            method == "POST" && plain == "/api/saves" -> {
                // The file is the part of the form between its own header and the closing line.
                val form = body ?: ByteArray(0)
                val text = String(form, Charsets.ISO_8859_1)
                val from = text.indexOf("\r\n\r\n") + 4
                val to = text.lastIndexOf("\r\n--")
                val name = Regex("filename=\"([^\"]*)\"").find(text)?.groupValues?.get(1).orEmpty()
                val save = Save(nextId++, query.getValue("rom_id").toLong(), query["slot"].orEmpty(), name, form.copyOfRange(from, to), clock++, query["device_id"])
                saves += save
                HttpResponse(201, saveJson(save).toByteArray())
            }
            method == "GET" && Regex("/api/saves/\\d+/content").matches(plain) ->
                saves.firstOrNull { it.id == plain.split('/')[3].toLong() }?.let { HttpResponse(200, it.data) } ?: HttpResponse(404, ByteArray(0))
            method == "POST" && plain.endsWith("/downloaded") -> json("{}")
            method == "GET" && plain in setOf("/api/devices", "/api/snapshots", "/api/channels") -> json("[]")
            method == "GET" && plain == "/api/states" -> json(states.values.joinToString(",", "[", "]"))
            method == "POST" && plain == "/api/states" -> {
                val text = String(body ?: ByteArray(0), Charsets.ISO_8859_1)
                val data = text.substring(text.indexOf("\r\n\r\n") + 4, text.lastIndexOf("\r\n--")).toByteArray(Charsets.ISO_8859_1)
                HttpResponse(201, holdState(query.getValue("rom_id").toLong(), Regex("filename=\"([^\"]*)\"").find(text)!!.groupValues[1], data).toByteArray())
            }
            method == "GET" && Regex("/api/states/\\d+/content").matches(plain) ->
                stateData[plain.split('/')[3].toLong()]?.let { HttpResponse(200, it) } ?: HttpResponse(404, ByteArray(0))
            else -> HttpResponse(404, "{\"detail\":\"not in the stand-in server: $method $plain\"}".toByteArray())
        }
    }
}
