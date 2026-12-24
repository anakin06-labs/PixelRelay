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
    class Game(val id: Long, val system: String, val name: String, val fileName: String? = null) {
        /** The files of a game kept as a folder, by their path below it. Empty for a game that is one file. */
        val files = java.util.concurrent.CopyOnWriteArrayList<Triple<Long, String, ByteArray>>()
    }
    class Save(val id: Long, val romId: Long, val slot: String, val fileName: String, val data: ByteArray, val at: Long, val device: String?)

    val games = java.util.concurrent.CopyOnWriteArrayList<Game>()
    val saves = java.util.concurrent.CopyOnWriteArrayList<Save>()
    /** Every request, as "GET /api/saves". */
    val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    /** Out of reach: every request fails as a dead network would. */
    var down = false
    /** A question that goes wrong, as "GET /api/saves": answered with what this returns instead. Null answers as usual. */
    var trouble: (String) -> HttpResponse? = { null }
    /** Games being sent, by the number given to each; and those sent whole, which are listed only after a scan, as on the real one. */
    private val coming = java.util.concurrent.ConcurrentHashMap<String, Pair<Map<String, String>, java.util.concurrent.ConcurrentSkipListMap<Int, ByteArray>>>()
    private val unlisted = java.util.concurrent.CopyOnWriteArrayList<Game>()
    val gameData = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    /** A game copied into the server's games folder on the PC: listed only once the server scans. */
    fun copiedOnPc(system: String, fileName: String) { unlisted += Game(nextId++, system, fileName.substringBeforeLast('.'), fileName) }
    /** How many games were sent here, and fetched from here. */
    val gamesSent get() = asked.count { it == "POST /api/roms/upload/start" }
    val gamesFetched get() = asked.count { Regex("GET /api/roms/\\d+/content/.*").matches(it) }
    /** A game's file is cut off after this many bytes, as a lost connection does. Negative: it arrives whole. */
    @Volatile var cutAfter = -1
    /** The byte each game file was asked for from. */
    val askedFrom = java.util.concurrent.CopyOnWriteArrayList<Long>()
    override fun download(url: String, headers: Map<String, String>, from: Long, into: (Boolean) -> java.io.OutputStream, progress: (Long) -> Unit): Int {
        askedFrom += from
        val whole = send("GET", url, headers, null)
        if (whole.code != 200) return whole.code
        val rest = whole.body.drop(from.toInt()).toByteArray(); val cut = cutAfter
        into(from > 0).use { it.write(if (cut in 0 until rest.size) rest.copyOf(cut) else rest) }
        if (cut in 0 until rest.size) throw IOException("the connection was lost")
        progress(whole.body.size.toLong())
        return if (from > 0) 206 else 200
    }
    private var nextId = 100L
    private var clock = 1_000L

    val uploads get() = asked.count { it.startsWith("POST /api/saves?") }

    /** What the devices are called. */
    val names = java.util.concurrent.ConcurrentHashMap(mapOf("another" to "Second handheld"))

    /** A save another device sent. */
    fun hold(romId: Long, slot: String, fileName: String, data: ByteArray) { saves += Save(nextId++, romId, slot, fileName, data, clock++, "another") }

    private fun json(text: String) = HttpResponse(200, text.toByteArray())
    private fun quoted(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    private fun stamp(at: Long) = "2026-01-01T00:%02d:%02d".format(at / 60 % 60, at % 60)

    private fun saveJson(save: Save, asking: String? = null) = "{\"id\":${save.id},\"rom_id\":${save.romId},\"slot\":${quoted(save.slot)},\"content_hash\":\"${RommClient.md5(save.data)}\"," +
        "\"updated_at\":\"${stamp(save.at)}\",\"file_name\":${quoted(save.fileName)},\"file_size_bytes\":${save.data.size},\"origin_device_id\":${save.device?.let(::quoted)},\"channel_id\":\"${save.romId}-${save.slot}\"" +
        // Asked as a device, it says with each save which devices have had it, by name.
        (if (asking == null || save.device == null || (save.device != asking && !names.containsKey(save.device))) "" else ",\"device_syncs\":[{\"device_id\":${quoted(save.device)},\"device_name\":${quoted(names[save.device] ?: "This one")}}]") + "}"

    /** Save states by game and file name, as the server lists them. */
    val states = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val stateData = java.util.concurrent.ConcurrentHashMap<Long, ByteArray>()
    fun holdState(romId: Long, name: String, data: ByteArray, emulator: String = "retroarch", core: String? = null): String =
        "{\"id\":${nextId.also { stateData[it] = data; nextId++ }},\"rom_id\":$romId,\"file_name\":${quoted(name)},\"content_hash\":\"${RommClient.md5(data)}\",\"updated_at\":\"${stamp(clock++)}\",\"file_size_bytes\":${data.size},\"core\":${core?.let(::quoted) ?: "null"},\"emulator\":${quoted(emulator)}}".also { states["$romId/$name"] = it }

    override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
        val path = url.substringAfter("://").substringAfter('/', "").let { "/$it" }
        asked += "$method $path"
        if (down) throw IOException("the server cannot be reached")
        trouble("$method $path")?.let { return it }
        val query = path.substringAfter('?', "").split('&').filter { '=' in it }.associate { java.net.URLDecoder.decode(it.substringBefore('='), "UTF-8") to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val plain = path.substringBefore('?')
        return when {
            method == "GET" && plain == "/api/platforms" -> json(games.map { it.system }.distinct().mapIndexed { index, system ->
                "{\"id\":${index + 1},\"fs_slug\":\"$system\",\"name\":\"$system\",\"rom_count\":${games.count { it.system == system }}}" }.joinToString(",", "[", "]"))
            method == "GET" && plain == "/api/roms" -> {
                val system = games.map { it.system }.distinct().getOrNull((query["platform_ids"]?.toIntOrNull() ?: 0) - 1)
                val items = games.filter { it.system == system }
                json("{\"items\":" + items.joinToString(",", "[", "]") { "{\"id\":${it.id},\"fs_name_no_ext\":${quoted(if (it.files.isEmpty()) it.name else it.name.replace(Regex("\\.(([a-z]+\\.)*\\w+)$"), ""))},\"fs_name\":${quoted(if (it.files.isNotEmpty()) it.name else it.fileName ?: (it.name + ".zip"))},\"fs_size_bytes\":${if (it.files.isNotEmpty()) it.files.sumOf { file -> file.third.size } else gameData[it.name]?.size ?: 10},\"has_simple_single_file\":${it.files.isEmpty()},\"has_multiple_files\":${it.files.count { file -> '/' !in file.second } > 1}}" } + ",\"total\":${items.size}}")
            }
            method == "GET" && plain == "/api/saves" -> json(saves.filter { query["rom_id"] == null || it.romId.toString() == query["rom_id"] }.joinToString(",", "[", "]") { saveJson(it, query["device_id"]) })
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
            // Another device is named only here, in the history of a save it sent.
            method == "GET" && plain == "/api/snapshots" -> json(saves.filter { it.device != null && "${it.romId}-${it.slot}" == query["channel_id"] }.joinToString(",", "[", "]") { "{\"save\":{\"id\":${it.id}},\"device\":{\"id\":${quoted(it.device!!)},\"name\":${quoted("The " + it.device)}}}" })
            method == "GET" && plain in setOf("/api/devices", "/api/channels") -> json("[]")
            // A file of that name is already in the system's folder: refused, as the real one does.
            method == "POST" && plain == "/api/roms/upload/start" && "rom_id" !in String(body ?: ByteArray(0)) && (games + unlisted).any { it.fileName == headers["x-upload-filename"] } ->
                HttpResponse(400, "{\"detail\":\"File ${headers["x-upload-filename"]} already exists\"}".toByteArray())
            method == "POST" && plain == "/api/roms/upload/start" -> "up${nextId++}".let {
                coming[it] = (headers + ("body" to String(body ?: ByteArray(0)))) to java.util.concurrent.ConcurrentSkipListMap(); json("{\"upload_id\":\"$it\"}")
            }
            method == "GET" && Regex("/api/roms/\\d+").matches(plain) -> games.firstOrNull { it.id == plain.substringAfterLast('/').toLong() }?.let { game ->
                val own = "roms/${game.system}/${game.name}"
                val files = if (game.files.isEmpty()) listOf(Triple(game.id, game.fileName ?: (game.name + ".zip"), gameData[game.name] ?: ByteArray(10) { 7 })) else game.files
                json("{\"fs_path\":\"roms/${game.system}\",\"fs_name\":${quoted(if (game.files.isEmpty()) files[0].second else game.name)},\"files\":" + files.joinToString(",", "[", "]") { (id, path, data) ->
                    "{\"id\":$id,\"file_name\":${quoted(path.substringAfterLast('/'))},\"file_path\":${quoted(if (game.files.isEmpty()) "roms/${game.system}" else (own + "/" + path.substringBeforeLast('/', "")).trimEnd('/'))},\"file_size_bytes\":${data.size}}" } + "}")
            } ?: HttpResponse(404, ByteArray(0))
            method == "PUT" && plain.startsWith("/api/roms/upload/") -> { coming.getValue(plain.substringAfterLast('/')).second[headers.getValue("x-chunk-index").toInt()] = body ?: ByteArray(0); json("{}") }
            method == "POST" && plain.endsWith("/complete") -> {
                val (said, pieces) = coming.remove(plain.split('/')[4])!!
                val data = java.io.ByteArrayOutputStream().apply { pieces.values.forEach { write(it) } }
                val name = said.getValue("x-upload-filename")
                val into = Regex("\"rom_id\":(\\d+)").find(said.getValue("body"))?.groupValues?.get(1)?.toLong()
                if (into != null) {
                    // Into a game's own folder: a game that was one file becomes a folder holding that file first, as the real one does.
                    val game = games.first { it.id == into }
                    if (game.files.isEmpty()) game.files += Triple(nextId++, game.fileName ?: (game.name + ".zip"), gameData[game.name] ?: ByteArray(0))
                    val folder = Regex("\"folder\":\"([^\"]*)\"").find(said.getValue("body"))?.groupValues?.get(1).orEmpty()
                    game.files += Triple(nextId++, if (folder.isEmpty()) name else "$folder/$name", data.toByteArray())
                } else {
                    unlisted += Game(nextId++, games.map { it.system }.distinct()[said.getValue("x-upload-platform").toInt() - 1], name.substringBeforeLast('.'), name)
                    gameData[name.substringBeforeLast('.')] = data.toByteArray()
                }
                json("{}")
            }
            method == "POST" && plain == "/api/tasks/scan" -> { games += unlisted; unlisted.clear(); json("{\"task_id\":\"scan\"}") }
            method == "GET" && plain.startsWith("/api/tasks/") -> json("{\"status\":\"finished\"}")
            method == "GET" && Regex("/api/roms/\\d+/content/.*").matches(plain) -> games.firstOrNull { it.id == plain.split('/')[3].toLong() }
                ?.let { game -> HttpResponse(200, query["file_ids"]?.let { id -> game.files.first { it.first == id.toLong() }.third } ?: gameData[game.name] ?: ByteArray(10) { 7 }) } ?: HttpResponse(404, ByteArray(0))
            method == "GET" && plain == "/api/states" -> json(states.values.joinToString(",", "[", "]"))
            method == "POST" && plain == "/api/states" -> {
                val text = String(body ?: ByteArray(0), Charsets.ISO_8859_1)
                val data = text.substring(text.indexOf("\r\n\r\n") + 4, text.lastIndexOf("\r\n--")).toByteArray(Charsets.ISO_8859_1)
                HttpResponse(201, holdState(query.getValue("rom_id").toLong(), Regex("filename=\"([^\"]*)\"").find(text)!!.groupValues[1], data, query["emulator"].orEmpty(), query["core"]).toByteArray())
            }
            method == "GET" && Regex("/api/states/\\d+/content").matches(plain) ->
                stateData[plain.split('/')[3].toLong()]?.let { HttpResponse(200, it) } ?: HttpResponse(404, ByteArray(0))
            else -> HttpResponse(404, "{\"detail\":\"not in the stand-in server: $method $plain\"}".toByteArray())
        }
    }
}
