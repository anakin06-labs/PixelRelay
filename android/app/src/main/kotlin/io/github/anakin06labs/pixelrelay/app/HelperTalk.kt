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

    /** The name this handheld has in the helper's list. */
    val name: String

    /** Works out what can go each way: which way it is, and which consoles, is chosen in the helper. Null when the server did not say what it holds. Not for the main thread. */
    fun prepare(): GamePackage.Run?

    /**
     * The helper's page is open, for this run: the helper is looked for until it answers, and again after each run, with what there is to
     * move by then. While games move the page only shows them.
     */
    fun open(run: GamePackage.Run)

    /** What the page said of a run, or of new games, was read: it is at its steps again, for more. */
    fun again()

    /** Whether the page is in front: behind another app the server is not asked to look through its library. */
    fun front(on: Boolean)

    /** The page is left: the looking ends, and so does what the page said of a run that is over. A move goes on. */
    fun leave()
}

class HelperMover(
    private val engine: Engine, called: String, private val port: Int = PORT,
    /** The PC the server runs on: the helper is on that one, and nothing is typed (PR-SETUP-3.21). */
    private val host: () -> String? = { engine.store.serverUrl?.let { address -> runCatching { java.net.URI(address).host }.getOrNull() } },
    /** Told when games begin to move, and when they no longer do. */
    private val hold: (Boolean) -> Unit = {},
    private val silence: Int = SILENCE_MILLIS, private val apart: Long = 1_000,
    /** How long after one look of the server through its library the next is asked for, while the page waits. 0: never. */
    private val every: Long = LibraryStep.LOOKS_AGAIN_MILLIS,
) : GameMover {
    // As the helper shows it.
    override val name = called.filterNot(Char::isISOControl).take(48).trim().ifEmpty { "Handheld" }
    private val now = MutableStateFlow(MoveState())
    override val state: StateFlow<MoveState> get() = now
    /** The one talk that counts, and its connection. */
    private class Turn {
        /** How it stands with the helper, also while the page still says what a run came to. */
        @Volatile var stage = MoveState.Stage.WAITING
        @Volatile var over = false
        @Volatile var socket: Socket? = null
        /** The server has other games than the lists say: they are made anew. */
        @Volatile var renew = false
        /** How many games the server had before it was asked to look through its library, and when it was last counted. */
        @Volatile var first: Int? = null
        @Volatile var had: Int? = null
        /** The number the lists were last made for. */
        @Volatile var listed: Int? = null
    }
    private var turn: Turn? = null
    /** The page is open. */
    @Volatile private var open = false
    @Volatile private var front = true
    override fun front(on: Boolean) { front = on }
    /** The files of each game the server keeps as a folder, by its number and size: the server is asked about each of them only once. */
    private val parts = java.util.concurrent.ConcurrentHashMap<Pair<Long, Long>, List<io.github.anakin06labs.pixelrelay.core.RemoteFile>>()
    /** One look of the server through its library at a time. */
    private val scans = Any()

    override fun prepare(): GamePackage.Run? = runCatching {
        val games = engine.library.flow.value.games
        val client = engine.client()
        // The server's own folder for each system: the one with the most games, where it has several.
        val folders = client.platforms().sortedBy { it.romCount }.associate { Systems.canon(it.folder) to it.folder }
        GamePackage.run(GamePackage.build(games, console = { folders[it] ?: it }, parts = { rom ->
            parts.getOrPut(rom.id to rom.sizeBytes) {
                // One the server cannot tell the files of is left out. With no answer at all there is nothing to say of any.
                try { client.romFiles(rom.id) } catch (error: IOException) { throw error } catch (error: Exception) { Diag.error("the files of a game", error); emptyList() }
            }
        }, download = engine.library.romsRoots.isNotEmpty()), games.mapNotNull { it.rom })
    }.onFailure { Diag.error("what the helper is to move", it) }.getOrNull()

    @Synchronized override fun open(run: GamePackage.Run) {
        open = true
        if (now.value.moving) return
        turn?.let { it.over = true; close(it.socket) }
        now.value = MoveState(MoveState.Stage.WAITING, run)
        val mine = Turn().also { turn = it }
        kotlin.concurrent.thread(name = "pixelrelay-helper-talk", isDaemon = true) { talk(mine, run) }
        if (every > 0) kotlin.concurrent.thread(name = "pixelrelay-server-count", isDaemon = true) { count(mine) }
    }

    @Synchronized override fun again() {
        val mine = turn?.takeIf { !now.value.moving } ?: return
        mine.first = mine.had
        now.value = MoveState(mine.stage, now.value.run)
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

    /** How it stands with the helper, before games move. What a run came to stays until the next one begins. */
    private fun stands(mine: Turn, stage: MoveState.Stage): Boolean { mine.stage = stage; return say(mine) { if (it.ended) it else it.copy(stage = stage) } }

    /**
     * Games that go from the PC to the server are told of by nobody. While the page waits the server is asked again and again to look
     * through its library, and is counted after each look: it lists what was copied only then (PR-SETUP-3.25).
     */
    private fun count(mine: Turn) {
        fun idle(millis: Long) { val until = System.currentTimeMillis() + millis; while (!mine.over && System.currentTimeMillis() < until) Thread.sleep(minOf(apart, 200)) }
        fun waits() = !mine.over && front && !now.value.moving
        while (!mine.over) {
            // What it lists before the first look is what new games are told from (UX-SLIB-121).
            if (mine.first == null && waits()) CableLink.total(engine)?.let { counted(mine, it) }
            val n = if (waits() && mine.first != null) synchronized(scans) { CableLink.listed(engine, ::waits, ::idle) } else null
            if (n != null && waits()) counted(mine, n)
            // Come back to, the page has it asked at once.
            if (front) idle(if (n == null) minOf(every, LibraryStep.LOOKS_SOON_MILLIS) else every)
            while (!front && !mine.over) idle(apart)
        }
    }

    /**
     * The first count is what the server listed as the page was opened: none of that is new. After it a number
     * that differs from the one before means that games are still coming, and nothing is said. One that has stood still for a whole look is said.
     */
    private fun counted(mine: Turn, n: Int) {
        val last = mine.had; mine.had = n
        val first = mine.first ?: run { mine.first = n; mine.listed = n; return }
        val new = (n - first).takeIf { n == last && it > 0 }
        if (new != null && mine.listed != n) { mine.listed = n; mine.renew = true }
        say(mine) { it.copy(newGames = new) }
    }

    private fun talk(mine: Turn, first: GamePackage.Run) {
        var run = first
        while (!mine.over) {
            val moved = Moved()
            val end = try {
                val socket = Socket().also { mine.socket = it }
                socket.use {
                    val pc = host() ?: throw IOException("no server")
                    it.connect(InetSocketAddress(pc.removeSurrounding("[", "]"), port), CONNECT_MILLIS)
                    it.soTimeout = silence; it.tcpNoDelay = true
                    if (mine.over) return
                    Line(it).run(mine, run, moved)
                }
            } catch (error: Exception) {
                if (moved.began) Diag.error("the move with the helper", error) else stands(mine, MoveState.Stage.WAITING)
                MoveState.Stage.STOPPED
            }
            if (moved.began) {
                end(mine, run, moved, end)
                // The page is open still: the player may go on at the PC, with the other way or with what is left. The page keeps what this run came to until then.
                do { if (!open || mine.over) return; runCatching { Thread.sleep(apart) }; val next = prepare(); if (next != null) run = next } while (next == null)
                continue
            }
            if (mine.renew) { mine.renew = false; runCatching { engine.library.refreshNow() }; prepare()?.let { run = it } }
            // No helper there, or it is at work with another handheld: it is looked for again for as long as the page is open.
            if (!mine.over) runCatching { Thread.sleep(apart) }
        }
    }

    private class Moved {
        var began = false; var up = false; var down = false
        /** The bytes of this run, of those the games that are behind it, and what was said of them last. */
        var all = 0L; var behind = 0L; var said = 0L
    }

    /** So much of the game in hand has moved. Said only now and then: a page follows it. */
    private fun went(mine: Turn, moved: Moved, bytes: Long, done: Boolean = false) {
        val at = moved.behind + bytes; if (done) moved.behind = at
        if (at - moved.said < moved.all / 200 && !(done && at >= moved.all)) return
        moved.said = at; say(mine) { it.copy(bytes = at) }
    }

    /** The run is over. Before the page says so the server has looked through its games and they are read again, so what "Continue" leads to is right already. */
    private fun end(mine: Turn, run: GamePackage.Run, moved: Moved, end: MoveState.Stage) {
        try {
            if (moved.up) say(mine) { it.copy(stage = MoveState.Stage.READING) }
            if (moved.up) synchronized(scans) { UploadReport(
                run, scan = { CableLink.scan(engine, run) }, ended = { engine.client().taskEnded(it) },
                roms = { engine.roms().let { (all, reached) -> check(reached) { "the server did not answer" }; all } },
            ).settle() }
            engine.library.dropPartials()
            runCatching { engine.library.refreshNow() }
        } finally {
            // What this run brought to the server is not told as news again.
            mine.first = null; mine.had = null; mine.renew = false; mine.stage = MoveState.Stage.WAITING
            say(mine) { it.copy(stage = end) }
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
            .put("say", "hello").put("form", FORM).put("name", name).put("room", room(content)).also { said -> free()?.let { said.put("free", it) } }
            .put("up", JSONArray(content.upload.map { JSONObject().put("console", it.console).put("name", File(it.path).name).put("bytes", it.bytes) }))
            .put("down", JSONArray(content.download.map { game ->
                JSONObject().put("console", game.console).put("name", game.rom.fileName).also { one ->
                    if (game.parts.isEmpty()) one.put("bytes", game.bytes) else one.put("parts", JSONArray(game.parts.map { JSONObject().put("path", it.path).put("bytes", it.sizeBytes) }))
                }
            }))
            // An earlier helper passes over these two.
            .put("both", content.both).put("left", JSONArray(content.left))

        /** Whether what is to come has room here. */
        private fun room(content: GamePackage.Content): Boolean = content.download.isEmpty() || (engine.library.freeBytes() ?: 0) > content.downBytes + SPARE

        /** The free room where the games go: with it the helper counts what is ticked there. */
        private fun free(): Long? = engine.library.freeBytes()

        /** From the first word to the last. Returns how it ended; before games move that says nothing. */
        fun run(mine: Turn, run: GamePackage.Run, moved: Moved): MoveState.Stage {
            val content = run.content
            tell(hello(content))
            when (hear().optString("state")) {
                "ready" -> stands(mine, MoveState.Stage.CONNECTED)
                "busy" -> { stands(mine, MoveState.Stage.BUSY); return MoveState.Stage.STOPPED }
                else -> { stands(mine, MoveState.Stage.OTHER); return MoveState.Stage.STOPPED }
            }
            var go: JSONObject
            while (true) {
                go = ask("ask", *listOfNotNull("room" to room(content), free()?.let { "free" to it }).toTypedArray())
                if (go.optString("state") == "go") break
                if (mine.renew) return MoveState.Stage.STOPPED
                Thread.sleep(apart)
            }
            val key = go.getString("key"); val ups = ints(go, "up"); val downs = ints(go, "down")
            val coming = downs.sumOf { content.download[it].bytes }
            moved.all = coming + ups.sumOf { content.upload[it].bytes }
            // From here on the move goes on whatever page is open.
            if (!say(mine) { it.copy(stage = MoveState.Stage.MOVING, run = run, here = emptyMap(), arrived = go.getInt("arrived"), total = go.getInt("total"), coming = coming, expected = downs.groupingBy { at -> content.download[at].system }.eachCount(), bytes = 0, allBytes = moved.all, newGames = null) }) throw IOException("left")
            moved.began = true; moved.up = go.getInt("arrived") > 0
            hold(true)
            // What a run that was cut off left behind (PR-SETUP-3.23).
            engine.library.dropPartials()
            for (at in downs) {
                val game = content.download[at]
                val came = fetch(key, at, game) { went(mine, moved, it) }
                went(mine, moved, game.bytes, done = true)
                ask("got", "key" to key, "game" to at, "ok" to came)
                if (came) moved.down = true
                say(mine) { it.copy(arrived = it.arrived + if (came) 1 else 0, here = if (came) it.here + (game.system to (it.here[game.system] ?: 0) + 1) else it.here, coming = it.coming - game.bytes) }
            }
            for (at in ups) {
                val game = content.upload[at]
                val sent = send(key, at, game) { went(mine, moved, it) }
                went(mine, moved, game.bytes, done = true)
                if (sent) { moved.up = true; say(mine) { it.copy(arrived = it.arrived + 1) } }
            }
            return if (ask("end", "key" to key).optString("state") == "done") MoveState.Stage.DONE else MoveState.Stage.SOME
        }

        private fun ints(said: JSONObject, name: String): List<Int> = said.getJSONArray(name).let { all -> (0 until all.length()).map(all::getInt) }

        /** One game for the server. It is sent only as it was announced. */
        private fun send(key: String, at: Int, game: GamePackage.Up, went: (Long) -> Unit): Boolean {
            val file = File(game.path)
            if (!file.isFile || file.length() != game.bytes) return false
            file.inputStream().use { source ->
                if (ask("send", "key" to key, "game" to at).optString("state") != "go") return false
                val sum = MessageDigest.getInstance("SHA-256"); val block = ByteArray(BLOCK); var left = game.bytes
                while (left > 0) {
                    val n = source.read(block, 0, minOf(left, block.size.toLong()).toInt())
                    if (n <= 0) throw EOFException("the game became shorter")
                    to.write(block, 0, n); sum.update(block, 0, n); left -= n; went(game.bytes - left)
                }
                to.write(sum.digest()); to.flush()
            }
            return hear().optBoolean("ok")
        }

        /** One game for this handheld: under a partial name until it is whole, then in its place. */
        private fun fetch(key: String, at: Int, game: GamePackage.Down, went: (Long) -> Unit): Boolean {
            val library = engine.library
            if (library.hasAlready(game.rom)) return true
            while (true) {
                val picked = library.gamesFolder
                val folder = library.placeOf(game.system) ?: return false
                if (fetchInto(folder, key, at, game, went)) return true
                // Another games folder was picked as it came: it begins anew there (PR-GAME-1.11).
                if (library.gamesFolder == picked) return false
            }
        }

        private fun fetchInto(folder: File, key: String, at: Int, game: GamePackage.Down, went: (Long) -> Unit): Boolean {
            val library = engine.library
            val rom = game.rom
            if (!safeFileName(rom.fileName) || game.parts.any { part -> part.path.split('/').any { !safeFileName(it) } }) return false
            if (!(folder.isDirectory || folder.mkdirs()) || folder.usableSpace < game.bytes + SPARE) return false
            val part = File(folder, (if (game.parts.isEmpty()) "" else ".") + rom.fileName + GamePackage.PARTIAL)
            part.deleteRecursively()
            var kept = false
            try {
                val sums = HashMap<String, String>(); var before = 0L
                if (game.parts.isEmpty()) sums[""] = receive(key, at, 0, game.bytes, part, went) ?: return false
                else for ((n, file) in game.parts.withIndex()) {
                    sums[file.path] = receive(key, at, n, file.sizeBytes, File(part, file.path).apply { parentFile!!.mkdirs() }) { went(before + it) } ?: return false
                    before += file.sizeBytes
                }
                kept = library.takeIn(game, folder, part, sums)
                return kept
            } finally { if (!kept) part.deleteRecursively() }
        }

        /** One file into [into]. Returns its MD5, or null when it did not arrive as it was read, or this handheld would not take it. */
        private fun receive(key: String, at: Int, file: Int, bytes: Long, into: File, went: (Long) -> Unit): String? {
            if (ask("fetch", "key" to key, "game" to at, "file" to file).optString("state") != "go") return null
            val sum = MessageDigest.getInstance("SHA-256"); val md5 = MessageDigest.getInstance("MD5"); val block = ByteArray(BLOCK); var left = bytes
            var out = runCatching { into.outputStream() }.getOrNull()
            try {
                while (left > 0) {
                    val n = from.read(block, 0, minOf(left, block.size.toLong()).toInt())
                    if (n < 0) throw EOFException("cut off")
                    sum.update(block, 0, n); md5.update(block, 0, n); left -= n; went(bytes - left)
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
