package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RetroArch's save states of one slot on two handhelds, by the core that made each (PR-STATE-1.2). */
class StateCoresTest {
    private val rom = RemoteRom(1, "gba", "Game")
    private var now = 1_800_000_000_000L

    private inner class Server : StateServer {
        val held = linkedMapOf<String, Pair<RemoteState, ByteArray>>()
        private var next = 1L
        override fun states() = held.values.map { it.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?) =
            RemoteState(held[fileName]?.first?.id ?: next++, rom.id, fileName, RommClient.md5(data), now, data.size.toLong(), core).also { held[fileName] = it to data }
        override fun download(state: RemoteState) = held.getValue(state.fileName).second
        fun fills() = held.values.map { it.second[0].toInt() }.sorted()
    }

    /**
     * RetroArch's list of what was played, as version 1.22 writes it on Android (recorded on two handhelds): a line for each game and core with
     * the file's whole path, the newest first, and no times. It is written five seconds into a game, and not when that line is at the top already.
     * Neither closing the game or RetroArch nor making a state writes it. Its play logs are written as a game is closed, one for each core.
     */
    private class RetroArchList {
        private val lines = mutableListOf<Pair<String, String>>(); var writtenAt: Long? = null; val logs = mutableMapOf<String, MutableMap<String, Long>>()
        fun started(path: String, core: String, at: Long) { if (lines.firstOrNull() == path to core) return; lines.remove(path to core); lines.add(0, path to core); writtenAt = at + 5_000 }
        fun closed(path: String, core: String, at: Long) { logs.getOrPut(File(path).nameWithoutExtension) { mutableMapOf() }[core] = at }
        private fun text() = lines.joinToString(",\n", "{\n  \"version\": \"1.5\",\n  \"default_core_path\": \"\",\n  \"sort_mode\": 2,\n  \"items\": [\n", "\n  ]\n}\n") { (path, core) ->
            "    {\n      \"path\": \"$path\",\n      \"label\": \"\",\n      \"core_path\": \"/data/data/com.retroarch.aarch64/cores/${core.lowercase()}_libretro_android.so\",\n" +
                "      \"core_name\": \"Nintendo - Game Boy Advance ($core)\",\n      \"crc32\": \"\",\n      \"db_name\": \"\"\n    }"
        }
        fun cores(sorting: SaveSorting?) = StateCores(RetroArchFiles.played(text()), writtenAt, sorting, { logs[it].orEmpty() })
    }

    /** A handheld. [known] false: RetroArch's settings cannot be read. [list] false: nor its list of what was played, or it keeps none. */
    private inner class Handheld(val server: Server, val byCore: Boolean, val known: Boolean = true, var list: Boolean = true) {
        val root: File = Files.createTempDirectory("states").toFile(); val keep: File = Files.createTempDirectory("keep").toFile()
        val book: File = Files.createTempDirectory("ledger").toFile().resolve("states.json"); var played = RetroArchList()
        private fun file(core: String) = File(root, if (byCore) "$core/Game.state" else "Game.state")
        /** What RetroArch opens with this core. */
        fun at(core: String): Int? = file(core).takeIf { it.isFile }?.readBytes()?.get(0)?.toInt()
        fun start(core: String, game: String = "Game") { now += 600_000; played.started("/games/gba/$game.rom", core, now); now += 30_000 }
        fun save(core: String, fill: Int) {
            now += 60_000; file(core).apply { parentFile.mkdirs(); writeBytes(ByteArray(500) { fill.toByte() }); setLastModified(now) }
            now += 60_000; played.closed("/games/gba/Game.rom", core, now); now += 90_000
        }
        fun play(core: String, fill: Int): StateOutcome? { start(core); save(core, fill); return sync() }
        fun sync(): StateOutcome? {
            now += 1_000
            val sorting = if (known) SaveSorting(byCore, false, false) else null
            return StateSyncRunner(StateLedger(book), listOf(rom), server, keep, clock = { now }, cores = if (list) played.cores(sorting) else StateCores(sorting = sorting)).run(root).singleOrNull { !it.older }?.outcome
        }
        /** As an app that did not note cores left its record. */
        fun forgetsCores() = book.writeText(book.readText().replace(Regex(",\"(core|name)\":\"[^\"]*\"|,\"ours\":(true|false)"), ""))
    }

    private fun each(check: (String, Server, Handheld, Handheld) -> Unit) {
        for (a in listOf(true, false)) for (b in listOf(true, false)) Server().let { check("sorted by core: $a and $b", it, Handheld(it, a), Handheld(it, b)) }
    }

    @Test
    fun `with one core on both, the newer state arrives and opens, however each sorts its states`() = each { how, server, a, b ->
        assertEquals(StateOutcome.SENT, a.play("mGBA", 1), how); assertEquals(StateOutcome.RECEIVED, b.sync(), how); assertEquals(1, b.at("mGBA"), how)
        assertEquals(StateOutcome.SENT, b.play("mGBA", 2), how); assertEquals(StateOutcome.RECEIVED, a.sync(), how); assertEquals(2, a.at("mGBA"), how)
        a.play("mGBA", 3); b.sync(); assertEquals(3, b.at("mGBA"), how)
        assertEquals(listOf(StateOutcome.IN_SYNC, StateOutcome.IN_SYNC), listOf(a.sync(), b.sync()), how); assertEquals(listOf(3), server.fills(), how)
    }

    @Test
    fun `with two cores, neither state goes over the other, on a handheld or on the server, however each sorts its states`() = each { how, server, a, b ->
        for (arrivedFirst in listOf(false, true)) {
            server.held.clear(); for (one in listOf(a, b)) { one.root.listFiles()!!.forEach { it.deleteRecursively() }; one.book.delete(); one.played = RetroArchList() }
            val said = "$how, the other's had arrived: $arrivedFirst"
            a.play("mGBA", 1); if (arrivedFirst) b.sync()
            assertEquals(StateOutcome.SENT, b.play("gpSP", 2), said); a.sync(); b.sync()
            assertEquals(listOf<Int?>(1, 2), listOf(a.at("mGBA"), b.at("gpSP")), said); assertEquals(listOf(1, 2), server.fills(), said)
            a.play("mGBA", 3); b.sync(); b.play("gpSP", 4); a.sync()
            assertEquals(listOf<Int?>(3, 4), listOf(a.at("mGBA"), b.at("gpSP")), said); assertEquals(listOf(3, 4), server.fills(), said)
            assertEquals(listOf(StateOutcome.IN_SYNC, StateOutcome.IN_SYNC), listOf(a.sync(), b.sync()), said)
        }
    }

    @Test
    fun `two handhelds whose settings cannot be read and that sort alike go on exchanging the states of one core`() {
        for (byCore in listOf(true, false)) {
            val server = Server(); val a = Handheld(server, byCore, known = false); val b = Handheld(server, byCore, known = false)
            a.play("mGBA", 1); b.sync(); assertEquals(1, b.at("mGBA")); b.play("mGBA", 2); a.sync(); assertEquals(2, a.at("mGBA")); assertEquals(listOf(2), server.fills())
        }
    }

    @Test
    fun `where nothing tells the core, no state goes over another, and one that arrived goes on being brought up to date`() {
        val server = Server(); val a = Handheld(server, false, list = false); val b = Handheld(server, false, list = false); val c = Handheld(server, false, list = false)
        a.play("mGBA", 1); assertEquals(StateOutcome.RECEIVED, b.sync(), "a state of an unknown core did not arrive where there was none")
        assertEquals(StateOutcome.LOCAL_ONLY, c.play("gpSP", 9)); assertEquals(9, c.at("gpSP")); assertEquals(listOf(1), server.fills())
        // Its own goes on up, and to where it is untouched since it arrived.
        assertEquals(StateOutcome.SENT, a.play("mGBA", 2)); assertEquals(StateOutcome.RECEIVED, b.sync()); assertEquals(2, b.at("mGBA"))
        // One that arrived without its core is not taken for one of the core played here.
        b.list = true; b.start("gpSP"); assertEquals(StateOutcome.IN_SYNC, b.sync())
        assertEquals(StateOutcome.SENT, b.play("gpSP", 5)); a.sync(); assertEquals(2, a.at("mGBA")); assertEquals(listOf(2, 5), server.fills())
        // The very same state is in step, whoever made it: after the app was installed anew, for one.
        a.book.delete(); assertEquals(StateOutcome.IN_SYNC, a.sync()); assertEquals(listOf(2, 5), server.fills())
    }

    @Test
    fun `the core of a state is noted once, and a second core tried later does not make it an unknown one`() {
        val server = Server(); val a = Handheld(server, false); val b = Handheld(server, false)
        a.play("mGBA", 1); b.sync(); a.start("gpSP"); a.start("mGBA", "Another"); b.start("gpSP"); b.start("gpSP", "Another")
        b.play("mGBA", 2); assertEquals(StateOutcome.RECEIVED, a.sync()); assertEquals(2, a.at("mGBA")); assertEquals(listOf(2), server.fills())
    }

    @Test
    fun `states synced before their core was sent along go on, with one core on both`() {
        val server = Server(); val a = Handheld(server, false); val b = Handheld(server, false); val c = Handheld(server, false)
        a.play("mGBA", 1); b.start("mGBA"); b.sync()
        for (one in listOf(a, b)) one.forgetsCores()
        server.held.replaceAll { _, (state, data) -> state.copy(folder = null) to data }
        assertEquals(listOf(StateOutcome.IN_SYNC, StateOutcome.IN_SYNC), listOf(a.sync(), b.sync()))
        assertEquals(StateOutcome.RECEIVED, c.sync()); assertEquals(1, c.at("mGBA"))
        a.play("mGBA", 2); b.sync(); assertEquals(2, b.at("mGBA")); b.play("mGBA", 3); a.sync(); assertEquals(3, a.at("mGBA"))
        // Made before this app had looked again: it goes beside the old one, and still arrives.
        for (one in listOf(a, b)) one.forgetsCores()
        server.held.replaceAll { _, (state, data) -> state.copy(folder = null) to data }
        a.play("mGBA", 4); b.sync(); assertEquals(4, b.at("mGBA"))
    }

    @Test
    fun `a state that arrived before cores were sent along, on a handheld that never played its game, still gets its newer version`() {
        for (byCore in listOf(true, false)) {
            val server = Server(); val a = Handheld(server, byCore); val b = Handheld(server, false)
            a.play("mGBA", 1); b.sync(); assertEquals(1, b.at("mGBA"))
            for (one in listOf(a, b)) one.forgetsCores()
            server.held.replaceAll { _, (state, data) -> state.copy(folder = if (byCore) "mGBA" else null) to data }
            assertEquals(listOf(StateOutcome.IN_SYNC, StateOutcome.IN_SYNC), listOf(a.sync(), b.sync()))
            a.play("mGBA", 2); assertEquals(StateOutcome.RECEIVED, b.sync(), "sorted by core on the first: $byCore"); assertEquals(2, b.at("mGBA")); assertEquals(listOf(2), server.fills())
        }
    }

    @Test
    fun `an old state of a game played with two cores is of an unknown one, and nothing goes over it or over another's`() {
        val server = Server(); val a = Handheld(server, false); val b = Handheld(server, true)
        b.play("gpSP", 7); a.start("mGBA"); a.save("mGBA", 1); a.start("gpSP"); a.start("mGBA", "Another")
        assertEquals(StateOutcome.LOCAL_ONLY, a.sync()); b.sync(); assertEquals(listOf<Int?>(1, 7), listOf(a.at("mGBA"), b.at("gpSP"))); assertEquals(listOf(7), server.fills())
    }

    @Test
    fun `RetroArch's list tells the core of a state written since it was, and of an older one only where it is whole and one core was played`() {
        val game = "/storage/0123-4567/ROMs/gba/Game (USA).zip"; val stem = "Game (USA)"
        fun list(vararg lines: Pair<String, String>) = RetroArchFiles.played(lines.joinToString(",", "{\"items\":[", "]}") { (path, core) -> "{\"path\":\"$path\",\"core_name\":\"Nintendo - Game Boy Advance ($core)\"}" })
        val both = list(game to "gpSP", game to "mGBA"); val other = "/storage/0123-4567/ROMs/sfc/Else.zip" to "Snes9x"
        assertEquals("gpSP", StateCores(both, 1_000).madeWith(game, stem, 1_000)); assertNull(StateCores(both, 1_000).madeWith(game, stem, 999)); assertNull(StateCores(both).madeWith(game, stem, 5_000))
        assertNull(StateCores(list(other, game to "gpSP", game to "mGBA"), 1_000).madeWith(game, stem, 5_000))
        // The same core twice, as after RetroArch was installed anew, is one core.
        val one = list(other, game to "mGBA", game to "mGBA"); assertEquals("mGBA", StateCores(one, 1_000).madeWith(game, stem, 5))
        // A full list has dropped its oldest lines, and a play log says what the list no longer does.
        assertNull(StateCores(one, 1_000, longest = 3).madeWith(game, stem, 5)); assertNull(StateCores(one, 1_000, logged = { mapOf("mGBA" to 9, "gpSP" to 1) }).madeWith(game, stem, 5))
        // Closed with another core since the list was written: the list is no longer kept.
        assertNull(StateCores(list(game to "mGBA"), 1_000, logged = { mapOf("gpSP" to 2_000) }).madeWith(game, stem, 5_000))
        // A game of several discs is started by its list of discs. One of its name in another folder is another game's.
        assertEquals("Beetle PSX", StateCores(list("/roms/psx/Tekken 2.m3u" to "Beetle PSX")).madeWith("/roms/psx/Tekken 2 (Disc 1).chd", "Tekken 2", 5))
        assertNull(StateCores(list("/roms/gb/Game (USA).zip" to "Gambatte"), 1_000).madeWith(game, stem, 5_000)); assertNull(StateCores().madeWith(game, stem, 5))
    }

    @Test
    fun `the server is told the core beside the folder, and a console's folder is no core`() {
        val cores = StateCores(); fun state(said: String?) = RemoteState(1, 1, "Game.state", null, 0, 1, said)
        for ((folder, core, said) in listOf(Triple("mGBA", "mGBA", "mGBA"), Triple(null, "mGBA", "/mGBA"), Triple("gba", "mGBA", "gba/mGBA"), Triple("gba", null, "gba"), Triple(null, null, null))) {
            assertEquals(said, cores.sent(folder, core)); assertEquals(core, cores.of(state(said)), said); assertEquals(folder, cores.folderOf(state(said)), said)
        }
        assertTrue(cores.sent("a folder of the user's own with a long name", "Genesis Plus GX")!!.length <= 50)
        // Sorted by the games' folders too, with a folder already here under other capitals.
        assertEquals("GBA/mGBA", StateCores(sorting = SaveSorting(true, true, false)).place("/roms/gba/Game.gba", "mGBA", setOf("GBA/gpSP/Else.state")))
        assertEquals("", StateCores(sorting = SaveSorting(false, false, false)).place("/roms/gba/Game.gba", "mGBA", emptySet())); assertNull(StateCores(sorting = SaveSorting(true, false, false)).place("/roms/gba/Game.gba", null, emptySet()))
    }
}
