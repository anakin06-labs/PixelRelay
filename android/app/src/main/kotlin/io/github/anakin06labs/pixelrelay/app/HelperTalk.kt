package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.net.wifi.WifiManager
import android.os.PowerManager
import io.github.anakin06labs.pixelrelay.core.Systems
import io.github.anakin06labs.pixelrelay.core.safeFileName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest

/*
 * The talk with PixelRelay Helper on the server's PC (PR-SETUP-3.8, PR-SETUP-3.21). The app connects to the PC the server
 * runs on, at one fixed port, says its name and what is to go each way, and asks how it stands until Start is pressed
 * there. Then it goes through both lists. A message is its length (four bytes, the highest first) and that many bytes of
 * JSON; a file is its bytes and after them the SHA-256 of what was read. The helper's side is server/windows/helper/Talk.cs.
 */

/** What moves games with the helper (PR-SETUP-3.8). One for as long as the app runs: a move goes on when its page is left. */
interface GameMover {
    val state: StateFlow<MoveState>

    /** Works out what goes each way for the ticked consoles [down]. Null when the server did not say what it holds. Not for the main thread. */
    fun prepare(down: Set<String>): GamePackage.Run?

    /**
     * The helper's page is open, for this run: the helper is looked for until it answers, and again after each run, with what there is to
     * move by then. While games move the page only shows them.
     */
    fun open(run: GamePackage.Run)

    /** The page is left: the looking ends, and so does what the page said of a run that is over. A move goes on. */
    fun leave()
}

class HelperMover(
    private val engine: Engine, private val called: String, private val port: Int = PORT,
    /** The PC the server runs on: the helper is on that one, and nothing is typed (PR-SETUP-3.21). */
    private val host: () -> String? = { engine.store.serverUrl?.let { address -> runCatching { java.net.URI(address).host }.getOrNull() } },
    /** Told when games begin to move, and when they no longer do. */
    private val hold: (Boolean) -> Unit = {},
    private val silence: Int = SILENCE_MILLIS, private val apart: Long = 1_000,
) : GameMover {
    private val now = MutableStateFlow(MoveState())
    override val state: StateFlow<MoveState> get() = now
    /** The one talk that counts, and its connection. */
    private class Turn { @Volatile var over = false; @Volatile var socket: Socket? = null }
    private var turn: Turn? = null
    /** The page is open. */
    @Volatile private var open = false
    /** The consoles the page asked for last. */
    @Volatile private var wanted = emptySet<String>()

    override fun prepare(down: Set<String>): GamePackage.Run? = runCatching {
        wanted = down
        val games = engine.library.flow.value.games
        val client = engine.client()
        // The server's own folder for each system: the one with the most games, where it has several.
        val folders = client.platforms().sortedBy { it.romCount }.associate { Systems.canon(it.folder) to it.folder }
        GamePackage.run(GamePackage.build(games, down, console = { folders[it] ?: it }, parts = { client.romFiles(it.id) }), games.mapNotNull { it.rom })
    }.onFailure { Diag.error("what the helper is to move", it) }.getOrNull()

    @Synchronized override fun open(run: GamePackage.Run) {
        open = true
        if (now.value.moving) return
        turn?.let { it.over = true; close(it.socket) }
        now.value = MoveState(MoveState.Stage.WAITING, run)
        val mine = Turn().also { turn = it }
        kotlin.concurrent.thread(name = "pixelrelay-helper-talk", isDaemon = true) { talk(mine, run) }
    }

    @Synchronized override fun leave() {
        open = false
        if (now.value.moving) return
        turn?.let { it.over = true; close(it.socket) }
        turn = null
        now.value = MoveState()
    }

    private fun close(socket: Socket?) { runCatching { socket?.close() } }

    /** Tells how it stands, unless this talk no longer counts. */
    @Synchronized private fun say(mine: Turn, next: (MoveState) -> MoveState): Boolean {
        if (mine.over || turn !== mine) return false
        now.update(next)
        return true
    }

    private fun talk(mine: Turn, first: GamePackage.Run) {
        var run = first
        while (!mine.over) {
            val moved = Moved()
            val whole = try {
                val socket = Socket().also { mine.socket = it }
                socket.use {
                    val pc = host() ?: throw IOException("no server")
                    it.connect(InetSocketAddress(pc.removeSurrounding("[", "]"), port), CONNECT_MILLIS)
                    it.soTimeout = silence; it.tcpNoDelay = true
                    if (mine.over) return
                    Line(it).run(mine, run, moved)
                }
            } catch (error: Exception) {
                if (moved.began) Diag.error("the move with the helper", error)
                false
            }
            if (moved.began) {
                end(mine, run, moved, whole)
                // The page is open still: the player may go on at the PC, with "Copy more" or with what is left. The page keeps what this run came to until then.
                do { if (!open || mine.over) return; runCatching { Thread.sleep(apart) }; val next = prepare(wanted); if (next != null) run = next } while (next == null)
                continue
            }
            // No helper there, or it is at work with another handheld: it is looked for again for as long as the page is open.
            if (!mine.over) runCatching { Thread.sleep(apart) }
        }
    }

    private class Moved { var began = false; var up = false; var down = false }

    /** The run is over. Before the page says so the server has looked through its games and they are read again, so what "Continue" leads to is right already. */
    private fun end(mine: Turn, run: GamePackage.Run, moved: Moved, whole: Boolean) {
        try {
            if (moved.up) UploadReport(
                run, scan = { CableLink.scan(engine, run) }, ended = { engine.client().taskEnded(it) },
                roms = { engine.roms().let { (all, reached) -> check(reached) { "the server did not answer" }; all } },
            ).settle()
            engine.library.dropPartials()
            runCatching { engine.library.refreshNow() }
        } finally {
            say(mine) { it.copy(stage = if (whole) MoveState.Stage.DONE else MoveState.Stage.STOPPED) }
            hold(false)
        }
        // The saves of games that are on both sides now. In setup nothing syncs before the player presses Sync (PR-SETUP-3.14).
        if ((moved.up || moved.down) && engine.store.setupDone) engine.sync()
    }

    /** One connection to the helper. */
    private inner class Line(socket: Socket) {
        private val from = DataInputStream(socket.getInputStream().buffered(1 shl 16))
        private val to: OutputStream = socket.getOutputStream()

        private fun ask(what: String, vararg more: Pair<String, Any>): JSONObject {
            tell(JSONObject().put("say", what).also { said -> more.forEach { (name, value) -> said.put(name, value) } })
            return hear()
        }

        private fun tell(said: JSONObject) {
            val body = said.toString().toByteArray()
            to.write(java.nio.ByteBuffer.allocate(4 + body.size).putInt(body.size).put(body).array()); to.flush()
        }

        private fun hear(): JSONObject {
            val length = from.readInt()
            if (length !in 2..LONGEST) throw IOException("a message of that length is not read")
            return try { JSONObject(String(ByteArray(length).also(from::readFully))) } catch (error: org.json.JSONException) { throw IOException("not a message", error) }
        }

        private fun hello(content: GamePackage.Content): JSONObject = JSONObject()
            .put("say", "hello").put("form", FORM).put("name", called).put("room", room(content))
            .put("up", JSONArray(content.upload.map { JSONObject().put("console", it.console).put("name", File(it.path).name).put("bytes", it.bytes) }))
            .put("down", JSONArray(content.download.map { game ->
                JSONObject().put("console", game.console).put("name", game.rom.fileName).also { one ->
                    if (game.parts.isEmpty()) one.put("bytes", game.bytes) else one.put("parts", JSONArray(game.parts.map { JSONObject().put("path", it.path).put("bytes", it.sizeBytes) }))
                }
            }))

        /** Whether what is to come has room here. */
        private fun room(content: GamePackage.Content): Boolean = content.download.isEmpty() || (engine.library.freeBytes() ?: 0) > content.downBytes + SPARE

        /** From the first word to the last. Returns whether everything the helper was to move has moved. */
        fun run(mine: Turn, run: GamePackage.Run, moved: Moved): Boolean {
            val content = run.content
            tell(hello(content))
            if (hear().optString("state") != "ready") return false
            var go: JSONObject
            while (true) {
                go = ask("ask", "room" to room(content))
                if (go.optString("state") == "go") break
                Thread.sleep(apart)
            }
            val key = go.getString("key"); val ups = ints(go, "up"); val downs = ints(go, "down")
            val coming = downs.sumOf { content.download[it].bytes }
            // From here on the move goes on whatever page is open.
            if (!say(mine) { it.copy(stage = MoveState.Stage.MOVING, run = run, here = emptyMap(), arrived = go.getInt("arrived"), total = go.getInt("total"), coming = coming) }) throw IOException("left")
            moved.began = true; moved.up = go.getInt("arrived") > 0
            hold(true)
            // What a run that was cut off left behind (PR-SETUP-3.23).
            engine.library.dropPartials()
            for (at in downs) {
                val game = content.download[at]
                val came = fetch(key, at, game)
                ask("got", "key" to key, "game" to at, "ok" to came)
                if (came) moved.down = true
                say(mine) { it.copy(arrived = it.arrived + if (came) 1 else 0, here = if (came) it.here + (game.system to (it.here[game.system] ?: 0) + 1) else it.here, coming = it.coming - game.bytes) }
            }
            for (at in ups) if (send(key, at, content.upload[at])) { moved.up = true; say(mine) { it.copy(arrived = it.arrived + 1) } }
            return ask("end", "key" to key).optString("state") == "done"
        }

        private fun ints(said: JSONObject, name: String): List<Int> = said.getJSONArray(name).let { all -> (0 until all.length()).map(all::getInt) }

        /** One game for the server. It is sent only as it was announced. */
        private fun send(key: String, at: Int, game: GamePackage.Up): Boolean {
            val file = File(game.path)
            if (!file.isFile || file.length() != game.bytes) return false
            file.inputStream().use { source ->
                if (ask("send", "key" to key, "game" to at).optString("state") != "go") return false
                val sum = MessageDigest.getInstance("SHA-256"); val block = ByteArray(BLOCK); var left = game.bytes
                while (left > 0) {
                    val n = source.read(block, 0, minOf(left, block.size.toLong()).toInt())
                    if (n <= 0) throw EOFException("the game became shorter")
                    to.write(block, 0, n); sum.update(block, 0, n); left -= n
                }
                to.write(sum.digest()); to.flush()
            }
            return hear().optBoolean("ok")
        }

        /** One game for this handheld: under a partial name until it is whole, then in its place. */
        private fun fetch(key: String, at: Int, game: GamePackage.Down): Boolean {
            val library = engine.library
            if (library.hasAlready(game.rom)) return true
            val folder = library.placeOf(game.system) ?: return false
            val rom = game.rom
            if (!safeFileName(rom.fileName) || game.parts.any { part -> part.path.split('/').any { !safeFileName(it) } }) return false
            if (!(folder.isDirectory || folder.mkdirs()) || folder.usableSpace < game.bytes + SPARE) return false
            val part = File(folder, (if (game.parts.isEmpty()) "" else ".") + rom.fileName + GamePackage.PARTIAL)
            part.deleteRecursively()
            var kept = false
            try {
                val sums = HashMap<String, String>()
                if (game.parts.isEmpty()) sums[""] = receive(key, at, 0, game.bytes, part) ?: return false
                else for ((n, file) in game.parts.withIndex()) sums[file.path] = receive(key, at, n, file.sizeBytes, File(part, file.path).apply { parentFile!!.mkdirs() }) ?: return false
                kept = library.takeIn(game, folder, part, sums)
                return kept
            } finally { if (!kept) part.deleteRecursively() }
        }

        /** One file into [into]. Returns its MD5, or null when it did not arrive as it was read, or this handheld would not take it. */
        private fun receive(key: String, at: Int, file: Int, bytes: Long, into: File): String? {
            if (ask("fetch", "key" to key, "game" to at, "file" to file).optString("state") != "go") return null
            val sum = MessageDigest.getInstance("SHA-256"); val md5 = MessageDigest.getInstance("MD5"); val block = ByteArray(BLOCK); var left = bytes
            var out = runCatching { into.outputStream() }.getOrNull()
            try {
                while (left > 0) {
                    val n = from.read(block, 0, minOf(left, block.size.toLong()).toInt())
                    if (n < 0) throw EOFException("cut off")
                    sum.update(block, 0, n); md5.update(block, 0, n); left -= n
                    // After the storage refused, the rest is read and dropped: the talk goes on with the next game.
                    try { out?.write(block, 0, n) } catch (error: IOException) { runCatching { out?.close() }; out = null }
                }
            } finally { runCatching { out?.close() } }
            val same = ByteArray(32).also(from::readFully).contentEquals(sum.digest())
            return if (out != null && same && into.length() == bytes) md5.digest().joinToString("") { "%02x".format(it) } else null
        }
    }

    companion object {
        /** The helper's one port, on the server's PC. */
        const val PORT = 28792
        private const val FORM = 1
        private const val CONNECT_MILLIS = 3_000
        /** The helper flushes a game to its disk before it answers, and lets a handheld go after thirty seconds itself. */
        private const val SILENCE_MILLIS = 60_000
        private const val BLOCK = 1 shl 17
        /** The longest answer: the numbers of every game of both lists. */
        private const val LONGEST = 4 * 1024 * 1024
        private const val SPARE = 64L * 1024 * 1024

        /** Keeps the handheld awake, its Wi-Fi at work and the app running while games move, and lets go after. */
        fun holder(context: Context): (Boolean) -> Unit {
            val app = context.applicationContext
            val awake = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PixelRelay:games").apply { setReferenceCounted(false) }
            @Suppress("DEPRECATION")
            val wifi = app.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "PixelRelay:games").apply { setReferenceCounted(false) }
            return { on ->
                // Android lets go by itself after this long, whatever happens here.
                runCatching { if (on) awake.acquire(12 * 60 * 60_000L) else awake.release() }
                runCatching { if (on) wifi.acquire() else wifi.release() }
                if (on) GamesService.start(app)
            }
        }
    }
}
