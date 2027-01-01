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
        /** Its cover on the server, as a picture's file. Null for a game the server has no cover of. */
        @Volatile var cover: ByteArray? = null
    }
    class Save(val id: Long, val romId: Long, val slot: String, val fileName: String, val data: ByteArray, val at: Long, val device: String?)

    val games = object : java.util.concurrent.CopyOnWriteArrayList<Game>() {
        override fun add(element: Game): Boolean = super.add(element).also { if (Thread.currentThread() === mine) added() }
    }
    private val mine = Thread.currentThread()
    /** Called when a check itself gives the server a game, and not when one was sent there. */
    var added: () -> Unit = {}
    val saves = java.util.concurrent.CopyOnWriteArrayList<Save>()
    /** Every request, as "GET /api/saves". */
    val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    /** Out of reach: every request fails as a dead network would. */
    var down = false
    /** A question that goes wrong, as "GET /api/saves": answered with what this returns instead. Null answers as usual. */
    var trouble: (String) -> HttpResponse? = { null }
    /** Games copied into the games folder on the PC: listed only after a scan, as on the real one. No game is taken from a device: asked to, this one answers 404 (PR-GAME-3). */
    private val unlisted = java.util.concurrent.CopyOnWriteArrayList<Game>()
    val gameData = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    /** The size the server says a game has, by its name, for one that is larger than a test can hold. */
    val sizes = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /**
     * What a game is that a check says nothing about: the same file as the one of that name on the device, for as long as the
     * server has it. A check about contents says them, in [gameData].
     */
    var sameHere: (system: String, name: String) -> ByteArray? = { _, _ -> null }
    private val found = java.util.concurrent.ConcurrentHashMap<Long, ByteArray>()
    /** Looks again at what the device has of the games a check says nothing about: it was given another games folder. */
    fun lookAgain(here: (system: String, name: String) -> Boolean) { for (game in games) if (here(game.system, game.name)) found.remove(game.id) }
    private fun dataOf(game: Game): ByteArray = gameData[game.name] ?: found[game.id] ?: sameHere(game.system, game.name)?.also { found[game.id] = it } ?: ByteArray(10) { 7 }
    /** The checksum the real one gives of a file: of what is inside an archive, which this one does not work out. */
    private fun md5Of(fileName: String, data: ByteArray) = if (fileName.substringAfterLast('.').lowercase() in setOf("zip", "7z")) "" else ",\"md5_hash\":\"${RommClient.md5(data)}\""
    /** A game copied into the server's games folder on the PC: listed only once the server scans. */
    fun copiedOnPc(system: String, fileName: String) { unlisted += Game(nextId++, system, fileName.substringBeforeLast('.'), fileName) }
    /** How many games were fetched from here. */
    /** Not the pieces of one that are read to compare it with a file here. */
    val gamesFetched get() = askedFrom.size
    /** Whether a piece of a file is handed over when only that is asked for. Off, the whole file comes, as from some servers. */
    @Volatile var givesPieces = true
    /** A game's file is cut off after this many bytes, as a lost connection does. Negative: it arrives whole. */
    @Volatile var cutAfter = -1
    /** Set: a game file stops at its half until this is let go. */
    @Volatile var halfway: java.util.concurrent.CountDownLatch? = null
    /** The byte each game file was asked for from. */
    val askedFrom = java.util.concurrent.CopyOnWriteArrayList<Long>()
    override fun download(url: String, headers: Map<String, String>, from: Long, into: (Boolean) -> java.io.OutputStream, progress: (Long) -> Unit): Int {
        val piece = headers["Range"]?.removePrefix("bytes=")?.split('-')?.map { it.toInt() }
        if (piece == null) askedFrom += from
        val whole = send("GET", url, headers, null)
        if (whole.code != 200) return whole.code
        if (piece != null && givesPieces) { into(true).use { it.write(whole.body.copyOfRange(piece[0], minOf(piece[1] + 1, whole.body.size))) }; return 206 }
        halfway?.let { progress(whole.body.size / 2L); it.await(60, java.util.concurrent.TimeUnit.SECONDS) }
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
    /** When its clock began, in seconds, and how far apart two saves on it are: a check of a page that shows the time of a save gives it a real day. */
    var began: Long? = null
    /** The next save that comes falls on this moment, and those before it as long before as they were: a check of what a page says of a save's day and hour does not go by the hour at which it runs. */
    fun nextFallsOn(moment: java.time.Instant) { began = moment.epochSecond - (clock - 1_000) * 60 }
    private fun stamp(at: Long) = began?.let { java.time.Instant.ofEpochSecond(it + (at - 1_000) * 60).toString().removeSuffix("Z") } ?: "2026-01-01T00:%02d:%02d".format(at / 60 % 60, at % 60)

    private fun saveJson(save: Save, asking: String? = null) = "{\"id\":${save.id},\"rom_id\":${save.romId},\"slot\":${quoted(save.slot)},\"content_hash\":\"${RommClient.md5(save.data)}\"," +
        "\"updated_at\":\"${stamp(save.at)}\",\"file_name\":${quoted(save.fileName)},\"file_size_bytes\":${save.data.size},\"origin_device_id\":${save.device?.let(::quoted)},\"channel_id\":\"${save.romId}-${save.slot}\"" +
        // Asked as a device, it says with each save which devices have had it, by name.
        (if (asking == null || save.device == null || (save.device != asking && !names.containsKey(save.device))) "" else ",\"device_syncs\":[{\"device_id\":${quoted(save.device)},\"device_name\":${quoted(names[save.device] ?: "This one")}}]") + "}"

    /** Save states by game and file name, as the server lists them. */
    val states = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val stateData = java.util.concurrent.ConcurrentHashMap<Long, ByteArray>()
    fun holdState(romId: Long, name: String, data: ByteArray, emulator: String = "retroarch", core: String? = null, device: String? = null): String =
        "{\"id\":${nextId.also { stateData[it] = data; nextId++ }},\"rom_id\":$romId,\"file_name\":${quoted(name)},\"content_hash\":\"${RommClient.md5(data)}\",\"updated_at\":\"${stamp(clock++)}\",\"file_size_bytes\":${data.size},\"core\":${core?.let(::quoted) ?: "null"},\"origin_device_id\":${device?.let(::quoted) ?: "null"},\"emulator\":${quoted(emulator)}}".also { states["$romId/$name"] = it }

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
                json("{\"items\":" + items.joinToString(",", "[", "]") { "{\"id\":${it.id},${if (it.cover != null) "\"path_cover_small\":\"covers/${it.id}.png\"," else ""}\"fs_name_no_ext\":${quoted(if (it.files.isEmpty()) it.name else it.name.replace(Regex("\\.(([a-z]+\\.)*\\w+)$"), ""))},\"fs_name\":${quoted(if (it.files.isNotEmpty()) it.name else it.fileName ?: (it.name + ".zip"))},\"fs_size_bytes\":${if (it.files.isNotEmpty()) it.files.sumOf { file -> file.third.size } else sizes[it.name] ?: dataOf(it).size},\"has_simple_single_file\":${it.files.isEmpty()}${if (it.files.isEmpty()) md5Of(it.fileName ?: (it.name + ".zip"), dataOf(it)) else ""},\"has_multiple_files\":${it.files.count { file -> '/' !in file.second } > 1}}" } + ",\"total\":${items.size}}")
            }
            method == "GET" && plain.startsWith("/assets/romm/resources/covers/") -> games.firstOrNull { "${it.id}.png" == plain.substringAfterLast('/') }?.cover?.let { HttpResponse(200, it) } ?: HttpResponse(404, ByteArray(0))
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
            method == "GET" && Regex("/api/roms/\\d+").matches(plain) -> games.firstOrNull { it.id == plain.substringAfterLast('/').toLong() }?.let { game ->
                val own = "roms/${game.system}/${game.name}"
                val files = if (game.files.isEmpty()) listOf(Triple(game.id, game.fileName ?: (game.name + ".zip"), dataOf(game))) else game.files
                json("{\"fs_path\":\"roms/${game.system}\",\"fs_name\":${quoted(if (game.files.isEmpty()) files[0].second else game.name)},\"files\":" + files.joinToString(",", "[", "]") { (id, path, data) ->
                    "{\"id\":$id,\"file_name\":${quoted(path.substringAfterLast('/'))},\"file_path\":${quoted(if (game.files.isEmpty()) "roms/${game.system}" else (own + "/" + path.substringBeforeLast('/', "")).trimEnd('/'))},\"file_size_bytes\":${data.size}${md5Of(path, data)}}" } + "}")
            } ?: HttpResponse(404, ByteArray(0))
            method == "POST" && plain == "/api/tasks/scan" -> { val copied = unlisted.toList(); games += copied; unlisted.removeAll(copied); json("{\"task_id\":\"scan\"}") }
            method == "GET" && plain.startsWith("/api/tasks/") -> json("{\"status\":\"finished\"}")
            method == "GET" && Regex("/api/roms/\\d+/content/.*").matches(plain) -> games.firstOrNull { it.id == plain.split('/')[3].toLong() }
                ?.let { game -> HttpResponse(200, query["file_ids"]?.let { id -> game.files.first { it.first == id.toLong() }.third } ?: dataOf(game)) } ?: HttpResponse(404, ByteArray(0))
            method == "GET" && plain == "/api/states" -> json(states.values.joinToString(",", "[", "]"))
            method == "POST" && plain == "/api/states" -> {
                val text = String(body ?: ByteArray(0), Charsets.ISO_8859_1)
                val data = text.substring(text.indexOf("\r\n\r\n") + 4, text.lastIndexOf("\r\n--")).toByteArray(Charsets.ISO_8859_1)
                HttpResponse(201, holdState(query.getValue("rom_id").toLong(), Regex("filename=\"([^\"]*)\"").find(text)!!.groupValues[1], data, query["emulator"].orEmpty(), query["core"], query["device_id"]).toByteArray())
            }
            method == "GET" && Regex("/api/states/\\d+/content").matches(plain) ->
                stateData[plain.split('/')[3].toLong()]?.let { HttpResponse(200, it) } ?: HttpResponse(404, ByteArray(0))
            else -> HttpResponse(404, "{\"detail\":\"not in the stand-in server: $method $plain\"}".toByteArray())
        }
    }
}
