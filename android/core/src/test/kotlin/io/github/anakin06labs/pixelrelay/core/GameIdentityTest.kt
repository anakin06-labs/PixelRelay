package io.github.anakin06labs.pixelrelay.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bytesOf(seed: Int, size: Int = 9_000) = Random(seed).nextBytes(size)
private fun packed(name: String, data: ByteArray): ByteArray = ByteArrayOutputStream().also { out -> ZipOutputStream(out).use { zip -> zip.putNextEntry(ZipEntry(name).apply { time = 0 }); zip.write(data); zip.closeEntry() } }.toByteArray()
private fun sv(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
private fun more(save: ByteArray, by: Int = 1) = save.copyOf().also { for (i in 0 until 60) it[i] = (it[i] + by).toByte() }

private class Handset(var server: ServerWithGames, var now: () -> Long) {
    val games: File = Files.createTempDirectory("games").toFile()
    val saves: File = Files.createTempDirectory("saves").toFile()
    val kept: File = Files.createTempDirectory("kept").toFile()
    val ledger = BackupLedger(File(kept, "ledger"), clock = now)
    val links = LinkLedger(File(kept, "links.json"))
    var readable = true
    var ties = Ties(links, SignatureBook(File(kept, "s.txt")), server, now)
    fun use(other: ServerWithGames) { ties.persist(); server = other; ties = Ties(links, SignatureBook(File(kept, "s.txt")), other, now) }
    private var tick = 0L
    fun game(path: String, data: ByteArray, at: Long? = null): File = File(games, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(at ?: (now() - 500_000 + 1000 * tick++)) }
    fun save(name: String, data: ByteArray): File = File(saves, name).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now() - 120_000) }
    fun saved(name: String): ByteArray? = File(saves, name).takeIf { it.isFile }?.readBytes()
    fun list(): List<LocalGame> = RomFolders.scan(games).also { ties.list(it, server.roms) }
    fun one(name: String) = list().single { it.fileName == name }
    fun here(): GamesHere = GamesByName(list(), ties, choose = RetroArchChoice(emptyList()).let { c -> { g, s -> c(g, s) } }).let { if (readable) it else GamesInPart(it) }
    val log = mutableListOf<String>()
    fun sync(layout: SaveLayout = SaveLayout.FLAT): List<GameStatus> {
        saves.walkTopDown().filter { it.isFile && it.lastModified() > now() }.forEach { it.setLastModified(now() - 120_000) }
        return SyncRunner(ledger, server.roms, server, here(), log = { log += it }, emptyLayout = layout).run(saves)
    }
    fun state(rom: RemoteRom) = sync().firstOrNull { it.key == "rom:${rom.id}" }?.state
}

/**
 * Games and saves that change places: files replaced, renamed, put back or cut short, another server, a server set up anew.
 * Whatever happens, no game's save becomes another game's (PR-MATCH-1, PR-MATCH-2, PR-SAFE-1). Written by a separate tester.
 */
class GameIdentityTest {
    private var now = 2_000_000_000L
    private val server = ServerWithGames()
    private val a = Handset(server) { now }
    private val zelda = bytesOf(1); private val metroid = bytesOf(2)
    private fun later() { now += 600_000 }

    // ---- links that outlive what they were about ----

    @Test fun `the server's file of a game is replaced by another version, and the one here is that game no longer`() {
        val rom = server.put("gba", "Zelda.gba", zelda); a.game("gba/Zelda.gba", zelda)
        assertIs<Tie.Same>(a.ties.of(a.one("Zelda.gba")))
        // The user puts version 1.1 there under the same name; RomM keeps the id.
        val new = bytesOf(7, 9_500); server.held.clear(); server.put("gba", "Zelda.gba", new, id = rom.id)
        assertEquals(Tie.NotThere, a.ties.of(a.one("Zelda.gba")))
    }

    @Test fun `progress in the version here does not go to the one the server has now`() {
        val rom = server.put("gba", "Zelda.gba", zelda); a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", sv(1)); a.sync()
        val new = bytesOf(7, 9_500); server.held.clear(); server.put("gba", "Zelda.gba", new, id = rom.id)
        val b = Handset(server) { now }; b.game("gba/Zelda.gba", new)
        later(); a.save("Zelda.srm", more(sv(1))); a.sync(); b.sync()
        assertContentEquals(sv(1), server.save(rom), "progress in version 1.0 went to 1.1")
        // The server lacks the version here now: its save stays on the device as it is, and is not looked after (PR-GAME-3).
        assertContentEquals(more(sv(1)), a.saved("Zelda.srm"))
    }

    @Test fun `a game the server had a wrong file of is found once that is put right`() {
        val rom = server.put("gba", "Zelda.gba", bytesOf(5)); a.game("gba/Zelda.gba", zelda)
        assertEquals(Tie.NotThere, a.ties.of(a.one("Zelda.gba")))
        server.held.clear(); server.put("gba", "Zelda.gba", zelda, id = rom.id)
        assertIs<Tie.Same>(a.ties.of(a.one("Zelda.gba")))
    }

    @Test fun `a server set up anew at the same address gets every save under its own game`() {
        server.put("gba", "Zelda.gba", zelda, id = 1); server.put("gba", "Metroid.gba", metroid, id = 2)
        a.game("gba/Zelda.gba", zelda); a.game("gba/Metroid.gba", metroid); a.save("Zelda.srm", sv(1)); a.sync()
        val fresh = ServerWithGames(); val m = fresh.put("gba", "Metroid.gba", metroid, id = 1); val z = fresh.put("gba", "Zelda.gba", zelda, id = 2)
        a.use(fresh); later(); a.sync(); a.sync()
        assertNull(fresh.save(m), "Zelda's save was sent as Metroid's"); assertContentEquals(sv(1), fresh.save(z))
    }

    @Test fun `another server gets every save under its own game, and none is put in place for another`() {
        server.put("gba", "Zelda.gba", zelda, id = 1); server.put("gba", "Metroid.gba", metroid, id = 2)
        a.game("gba/Zelda.gba", zelda); a.game("gba/Metroid.gba", metroid); a.save("Zelda.srm", sv(1)); a.links.useServer("one"); a.sync()
        val other = ServerWithGames(); val m = other.put("gba", "Metroid.gba", metroid, id = 1); val z = other.put("gba", "Zelda.gba", zelda, id = 2)
        // As Engine.connect does.
        a.use(other); a.links.useServer("two"); a.ledger.forgetServer(); later(); a.sync(); later(); a.sync()
        assertContentEquals(sv(1), other.save(z))
        assertNull(a.saved("Metroid.srm"), "Zelda's save was put in place for Metroid")
        assertNull(other.save(m), "Zelda's save was sent as Metroid's")
    }

    // ---- a game file that makes way for another of the same name ----

    @Test fun `two games that take turns under one name each keep their own save`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        later(); a.game("gba/Game.gba", metroid); a.sync(); later(); a.save("Game.srm", more(sv(1), 3)); a.sync()
        assertContentEquals(more(sv(1), 3), server.save(second)); assertContentEquals(sv(1), server.save(first))
        later(); a.game("gba/Game.gba", zelda); a.sync(); later(); a.sync()
        assertContentEquals(sv(1), server.save(first), "the second game's save was sent as the first's")
    }

    @Test fun `a game is renamed and another gets its name, and the save goes with the first`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        val file = a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        later(); file.renameTo(File(a.games, "gba/Zelda mine.gba")); a.game("gba/Game.gba", metroid)
        repeat(3) { a.sync(); later() }
        assertContentEquals(sv(1), server.save(first)); assertContentEquals(sv(1), a.saved("Zelda mine.srm"))
        assertNull(server.save(second), "the first game's save was sent as the second's")
    }

    @Test fun `an old copy of a save in another core's folder is not the save of the game that comes next`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        a.game("gba/Game.gba", zelda); a.save("mGBA/Game.srm", sv(1)); a.sync(SaveLayout.BY_CORE)
        a.save("gpSP/Game.srm", sv(1)); later(); a.sync(SaveLayout.BY_CORE); assertContentEquals(sv(1), server.save(first))
        later(); a.game("gba/Game.gba", metroid); repeat(2) { a.sync(SaveLayout.BY_CORE); later() }
        assertNull(server.save(second), "the first game's save was sent as the second's")
    }

    @Test fun `a game replaced and played with the server away has a save of its own`() {
        val one = packed("a.gba", zelda); val two = packed("a.gba", bytesOf(2, 9_700))
        val first = server.put("gba", "Zelda.zip", one); val second = server.put("gba", "Metroid.zip", two)
        a.game("gba/Game.zip", one); a.save("Game.srm", sv(1)); a.sync(); assertContentEquals(sv(1), server.save(first))
        server.away = true; later(); a.game("gba/Game.zip", two); a.save("Game.srm", more(sv(1), 3)); a.sync()
        server.away = false; later(); a.sync(); later(); a.sync()
        assertContentEquals(sv(1), server.save(first), "the second game's save was sent as the first's")
        assertContentEquals(more(sv(1), 3), server.save(second))
    }

    @Test fun `progress nobody looked at before the game was replaced goes to neither game`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        later(); a.save("Game.srm", more(sv(1))).setLastModified(now - 400_000); a.game("gba/Game.gba", metroid, at = now - 100_000); a.sync()
        assertNull(server.save(second), "progress in the first game was sent as the second's"); assertContentEquals(sv(1), server.save(first))
    }

    @Test fun `a game replaced by one of the same size and time sends nothing to the one before`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid); val at = now - 900_000
        a.game("gba/Game.gba", zelda, at); a.save("Game.srm", sv(1)); a.sync()
        later(); a.game("gba/Game.gba", metroid, at); a.save("Game.srm", more(sv(1), 3)); a.sync()
        assertContentEquals(sv(1), server.save(first)); later(); a.sync()
        assertContentEquals(sv(1), server.save(first)); assertContentEquals(more(sv(1), 3), server.save(second))
        // The same for one that arrives.
        val b = Handset(server) { now }; b.game("gba/Game.gba", zelda, at); b.ties.of(b.one("Game.gba")); b.game("gba/Game.gba", metroid, at)
        b.sync(); assertFalse(b.saved("Game.srm").let { it != null && it.contentEquals(sv(1)) }); later(); b.sync(); assertContentEquals(more(sv(1), 3), b.saved("Game.srm"))
    }

    @Test fun `the same game here under two names, and the save of the second is kept and said`() {
        val rom = server.put("gba", "Zelda.gba", zelda); a.game("gba/A.gba", zelda); a.game("gba/B.gba", zelda)
        a.save("A.srm", sv(1)); a.sync(); later(); a.save("B.srm", sv(4)); val said = a.sync()
        val kept = a.ledger.records().values.any { r -> r.versions.any { it.hash == BackupLedger.sha256(sv(4)) } }
        assertTrue(kept || said.any { it.path == "B.srm" }, "B.srm is neither kept nor spoken of; said: ${said.map { "${it.path} ${it.state}" }}; server ${server.save(rom)?.size}")
    }

    // ---- removal ----

    @Test fun `a game is not deleted from here when the server's file was cut short since its last scan`() {
        val data = bytesOf(9, 900_000); server.put("gba", "Big.gba", data); a.game("gba/Big.gba", data)
        val held = server.held.single(); held.files = listOf(held.files[0].first to data.copyOf(1000))
        val holds = runCatching { a.ties.holds(a.one("Big.gba")) }.getOrDefault(false)
        assertFalse(holds, "nothing of the server's file was looked at")
    }

    @Test fun `nor for a zip, nor for one disc of two`() {
        val zip = packed("a.gba", bytesOf(9, 900_000)); server.put("gba", "Z.zip", zip); a.game("gba/Z.zip", zip)
        server.held[0].files = listOf(server.held[0].files[0].first to zip.copyOf(1000))
        assertFalse(runCatching { a.ties.holds(a.one("Z.zip")) }.getOrDefault(false))
        val one = bytesOf(3, 700_000); val two = bytesOf(4, 700_000)
        server.putFolder("psx", "Two", mapOf("a.chd" to one, "b.chd" to two)); a.game("psx/Two.m3u", "a.chd\nb.chd".toByteArray()); a.game("psx/a.chd", one); a.game("psx/b.chd", two)
        server.held[1].files = server.held[1].files.mapIndexed { i, f -> f.first to if (i == 1) two.copyOf(500_000) else f.second }
        assertFalse(runCatching { a.ties.holds(a.one("Two.m3u")) }.getOrDefault(false))
    }

    // ---- a server that answers oddly ----

    private fun client(answer: (String, Long, Int) -> HttpResponse) = RommClient("http://x", "t", object : HttpTransport {
        override fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpResponse {
            val (from, to) = Regex("bytes=(\\d+)-(\\d+)").find(headers["Range"].orEmpty())!!.destructured
            return answer(url, from.toLong(), (to.toLong() - from.toLong() + 1).toInt())
        }
    })

    @Test fun `a server that answers oddly does not hide a game for good`() {
        val data = bytesOf(1, 400_000); val rom = RemoteRom(1, "gba", "Zelda", "Zelda.gba", 400_000, null)
        val whole = client { _, _, _ -> HttpResponse(200, data) }.pieces()
        assertContentEquals(data.copyOfRange(100_000, 165_536), whole.piece(rom, null, 100_000, 65_536))
        assertTrue(runCatching { client { _, from, _ -> HttpResponse(206, data.copyOfRange(from.toInt(), from.toInt() + 10)) }.pieces().piece(rom, null, 0, 65_536) }.isFailure)
        // Every request is answered by some other machine's page: is the game then for good taken not to be there?
        a.game("gba/Zelda.gba", data); var odd = true
        val files = client { _, from, length -> if (odd) HttpResponse(200, "<html>sign in</html>".repeat(30_000).toByteArray()) else HttpResponse(206, data.copyOfRange(from.toInt(), from.toInt() + length)) }.pieces()
        val ties = Ties(LinkLedger(File(a.kept, "l2.json")), SignatureBook(File(a.kept, "s2.txt")), files)
        val mine = RomFolders.scan(a.games); ties.list(mine, listOf(rom)); ties.of(mine.single()); odd = false
        ties.list(mine, listOf(rom)); assertIs<Tie.Same>(ties.of(mine.single()), "one odd answer and the game is never found again")
    }

    // ---- save states ----

    private class States : StateServer {
        val held = linkedMapOf<Pair<Long, String>, Pair<RemoteState, ByteArray>>(); var time = 0L; private var next = 1L
        override fun states() = held.values.map { it.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?): RemoteState {
            val at = rom.id to fileName
            return RemoteState(held[at]?.first?.id ?: next++, rom.id, fileName, RommClient.md5(data), time, data.size.toLong(), core).also { held[at] = it to data }
        }
        override fun download(state: RemoteState) = held.getValue(state.romId to state.fileName).second
        fun newest(rom: RemoteRom) = held.values.filter { it.first.romId == rom.id }.maxBy { it.first.updatedAtMillis }.second
    }
    private inner class StateUnit(val on: Handset, val there: States) {
        val root: File = Files.createTempDirectory("states").toFile(); val keep: File = Files.createTempDirectory("keep").toFile()
        val ledger = StateLedger(File(keep, "states.json"))
        fun put(name: String, data: ByteArray, at: Long = now - 300_000) = File(root, name).apply { writeBytes(data); setLastModified(at) }
        fun read(name: String) = File(root, name).takeIf { it.isFile }?.readBytes()
        fun sync() = StateSyncRunner(ledger, on.server.roms, there, keep, on.here(), clock = { now }).run(root)
    }

    @Test fun `states of two games of one size and one second stay apart`() {
        val z = server.put("gba", "Zelda.gba", zelda); val m = server.put("gba", "Metroid.gba", metroid); val there = States()
        val b = Handset(server) { now }
        for (on in listOf(a, b)) { on.game("gba/Zelda.gba", zelda); on.game("gba/Metroid.gba", metroid) }
        val one = StateUnit(a, there); val two = StateUnit(b, there)
        there.time = now - 200_000; one.put("Zelda.state", sv(1)); one.put("Metroid.state", sv(2)); one.sync(); two.sync(); two.sync()
        assertContentEquals(sv(1), two.read("Zelda.state")); assertContentEquals(sv(2), two.read("Metroid.state"))
        later(); one.put("Metroid.state", sv(3)); there.time = now; one.sync(); assertContentEquals(sv(3), there.newest(m))
        later(); two.sync(); two.sync()
        assertContentEquals(sv(1), two.read("Zelda.state"), "Zelda's state was replaced by Metroid's"); assertContentEquals(sv(3), two.read("Metroid.state"))
        later(); two.put("Zelda.state", sv(6)); there.time = now; two.sync(); assertContentEquals(sv(6), there.newest(z)); assertContentEquals(sv(3), there.newest(m))
    }

    @Test fun `states go between devices that name the game otherwise`() {
        val z = server.put("gba", "Zelda.gba", zelda); val there = States(); val b = Handset(server) { now }
        a.game("gba/Mine.gba", zelda); b.game("gba/Yours.gba", zelda); b.game("gba/Mine.gba", metroid)
        val one = StateUnit(a, there); val two = StateUnit(b, there)
        there.time = now - 200_000; one.put("Mine.state", sv(1)); one.sync(); two.sync(); assertContentEquals(sv(1), two.read("Yours.state")); assertNull(two.read("Mine.state"))
        later(); two.put("Yours.state", sv(2)); two.put("Mine.state", sv(9), now - 310_000); there.time = now - 100_000; two.sync(); later(); one.sync(); assertContentEquals(sv(2), one.read("Mine.state"))
        later(); one.put("Mine.state", sv(3)); there.time = now; one.sync(); later(); two.sync(); assertContentEquals(sv(3), two.read("Yours.state")); assertContentEquals(sv(9), two.read("Mine.state")); assertContentEquals(sv(3), there.newest(z))
    }

    @Test fun `a state of a game that was replaced and comes back stays that game's`() {
        val z = server.put("gba", "Zelda.gba", zelda); val m = server.put("gba", "Metroid.gba", metroid); val there = States(); val one = StateUnit(a, there)
        a.game("gba/Game.gba", zelda); one.put("Game.state", sv(1)); there.time = now - 200_000; one.sync()
        later(); a.game("gba/Game.gba", metroid); one.sync(); assertEquals(1, there.held.size)
        later(); one.put("Game.state", sv(2)); there.time = now; one.sync(); assertContentEquals(sv(2), there.newest(m)); assertContentEquals(sv(1), there.newest(z))
        later(); a.game("gba/Game.gba", zelda); one.sync(); one.sync(); assertContentEquals(sv(1), there.newest(z), "Metroid's state was sent as Zelda's")
    }

    // ---- memory cards ----

    private class Cards : CardServer {
        val current = mutableMapOf<Long, Pair<ChannelSave, ByteArray>>(); private var next = 1L
        fun parse(card: ByteArray) = Ps2Card(card).folders().associate { it.name to it.files.toMap() }
        override fun current(game: CardGame) = current[game.rom.id]?.first
        override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?): ChannelSave? {
            if (current[game.rom.id]?.first?.snapshotId != expected?.snapshotId) return null
            val unit = CardBuilder.card(parse(card).filterKeys { it.startsWith(game.saveTarget) })
            return ChannelSave("ch${game.rom.id}", next++, next++, RommClient.md5(unit), "x").also { current[game.rom.id] = it to unit }
        }
        override fun unit(save: ChannelSave) = current.values.first { it.first.saveId == save.saveId }.second
        override fun merge(save: ChannelSave, card: ByteArray): ByteArray { val theirs = parse(unit(save)); return CardBuilder.card(parse(card).filterKeys { it.take(12) != theirs.keys.first().take(12) } + theirs) }
    }

    @Test fun `two kinds of file of one disc take turns under one memory card, each with its own save`() {
        val iso = CardGame(RemoteRom(1, "ps2", "Burnout"), "BASLUS-21242", 11); val chd = CardGame(RemoteRom(2, "ps2", "Burnout c"), "BASLUS-21242", 12)
        val there = Cards(); var here = iso; val games = listOf(iso, chd)
        val pairs = mapOf(iso to gameFile("ps2", "Burnout.iso"), chd to gameFile("ps2", "Burnout.chd"))
        val card = object : CardFile {
            var data = CardBuilder.card(emptyMap()); override val path = "m/1.ps2"; override fun stat() = data.size.toLong() to now - 120_000
            override fun read() = data; override fun write(data: ByteArray) { this.data = data }; override fun keepUndo(data: ByteArray) {}; override fun emulatorRunning() = false
        }
        val ledger = BackupLedger(Files.createTempDirectory("l").toFile(), clock = { now })
        fun sync() = CardSyncRunner(ledger, games, there, GamesByCode(KnownTies(now = { listOf(pairs.getValue(here) to here.rom as RemoteRom?) }), { pairs.getValue(here) }), clock = { now }).run(card).associate { it.title to it.state }
        fun put(seed: ByteArray) { card.data = CardBuilder.card(mapOf("BASLUS-21242-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to seed))) }
        fun data(of: CardGame) = there.current[of.rom.id]?.second?.let { there.parse(it).values.single().getValue("data") }
        put(sv(1)); sync(); assertContentEquals(sv(1), data(iso))
        here = chd; later(); sync(); assertNull(data(chd)); later(); put(more(sv(1), 3)); sync(); assertContentEquals(more(sv(1), 3), data(chd)); assertContentEquals(sv(1), data(iso))
        here = iso; later(); sync(); later(); sync()
        assertContentEquals(sv(1), data(iso), "the other file's save was sent as this one's")
    }

    @Test fun `a card save an earlier version noted for the patched copy goes up once as its game's, and never a second time`() {
        val original = CardGame(RemoteRom(1, "ps2", "Burnout"), "BASLUS-21242", 11); val there = Cards(); var uploads = 0
        val server = object : CardServer by there { override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?) = there.push(game, card, expected).also { uploads++ } }
        val copy = gameFile("ps2", "Burnout (patched).iso"); val file = gameFile("ps2", "Burnout.iso")
        val card = object : CardFile {
            var data = CardBuilder.card(mapOf("BASLUS-21242-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to sv(1)))); override val path = "m/1.ps2"; override fun stat() = data.size.toLong() to now - 120_000
            override fun read() = data; override fun write(data: ByteArray) { this.data = data }; override fun keepUndo(data: ByteArray) {}; override fun emulatorRunning() = false
        }
        val ledger = BackupLedger(Files.createTempDirectory("l").toFile(), clock = { now })
        val ties = KnownTies(now = { listOf(copy to null, file to original.rom) })
        fun sync(both: Boolean): GameStatus? {
            val files = listOf(copy, file); val stands = if (both) GamesByCode.standing(files, ledger.records().values.mapNotNull { it.game }, ties) else copy
            return CardSyncRunner(ledger, listOf(original), server, GamesByCode(ties, { stands }, allOf = { if (both) files else listOf(copy) }), clock = { now }).run(card).singleOrNull()
        }
        // The copy is the first by its name: the version before took it for the game, and noted the save as its own.
        assertNull(sync(both = false)); assertEquals(0, uploads)
        later(); assertEquals(GameState.SENT, sync(both = true)?.state); assertContentEquals(sv(1), there.current[1]?.second?.let { there.parse(it).values.single().getValue("data") })
        repeat(2) { later(); assertEquals(GameState.IN_SYNC, sync(both = true)?.state) }
        assertEquals(1, uploads)
    }

    @Test fun `of two files with one code the one its save is recorded for stays, and before that one the server has`() {
        val copy = gameFile("ps2", "Burnout (patched).iso"); val file = gameFile("ps2", "Burnout.iso"); val files = listOf(copy, file)
        val a = RemoteRom(1, "ps2", "Burnout"); val b = RemoteRom(2, "ps2", "Burnout (patched)")
        fun of(copyIs: RemoteRom?, fileIs: RemoteRom?, vararg recorded: LocalGame) = GamesByCode.standing(files, recorded.map { "sig:" + it.path }, KnownTies(listOf(copy to copyIs, file to fileIs)))
        assertEquals(file, of(null, a)); assertEquals(copy, of(b, a)); assertEquals(file, of(b, a, file)); assertEquals(copy, of(b, null, file))
        // Neither is there: the one that was, stays.
        assertEquals(file, of(null, null, file)); assertEquals(copy, of(null, null))
    }

    // ---- time ----

    @Test fun `a clock that was wrong twice does not stop a save`() {
        var clock = 5_000_000_000L; val ledger = BackupLedger(Files.createTempDirectory("l").toFile(), clock = { clock }); val f = File(a.saves, "x.srm").apply { writeBytes(sv(1)); setLastModified(6_000_000_000L) }
        assertNull(ledger.capture("k", f)); clock = 3_000_000_000L; ledger.capture("k", f); clock += 120_000; ledger.capture("k", f); clock += 120_000
        assertTrue(ledger.capture("k", f) != null)
    }

    // ---- the games folder goes and comes back ----

    @Test fun `the card with the games is out and comes back, with a save changed meanwhile`() {
        val z = server.put("gba", "Zelda.gba", zelda); a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", sv(1)); a.sync()
        val gba = File(a.games, "gba"); val out = File(a.games.parentFile, a.games.name + "-out"); gba.renameTo(out); a.readable = false
        later(); a.save("Zelda.srm", more(sv(1))); a.sync(); assertContentEquals(sv(1), server.save(z)); out.renameTo(gba); a.readable = true
        later(); a.sync(); assertContentEquals(more(sv(1)), server.save(z)); assertEquals(GameState.IN_SYNC, a.state(z))
    }

    @Test fun `a game still being copied in is not taken for another game`() {
        val z = server.put("gba", "Zelda.gba", zelda); server.saves[z.id] = mutableListOf(RemoteSave(99, z.id, RommClient.md5(sv(1)), "t0", "Zelda.srm", 4096, null) to sv(1))
        a.game("gba/Zelda.gba", zelda.copyOf(4000), at = now - 5_000); a.sync(); assertNull(a.saved("Zelda.srm")); later(); a.save("Zelda.srm", sv(2)); a.game("gba/Zelda.gba", zelda.copyOf(6000), at = now - 5_000); a.sync(); assertContentEquals(sv(1), server.save(z))
        later(); a.game("gba/Zelda.gba", zelda); assertEquals(GameState.CONFLICT, a.state(z)); assertContentEquals(sv(2), a.saved("Zelda.srm"))
    }

    @Test fun `the save of a patched disc of the same size is not sent before all of the file was read`() {
        val size = (Ties.READ_AT_ONCE + 100_000).toInt(); val data = ByteArray(size) { (it % 251).toByte() }
        val rom = server.put("psx", "Game.bin", data); a.game("psx/Game patched.bin", data.copyOf().also { it[size / 8] = 99 })
        a.save("Game patched.srm", sv(1)); a.sync()
        val sent = server.save(rom); a.ties.unfinished().forEach { a.ties.finish(it) }; later(); a.sync()
        assertNull(sent, "the save of another game was sent before the whole of the file was compared")
    }

    @Test fun `nor does the original's save come for it`() {
        val size = (Ties.READ_AT_ONCE + 100_000).toInt(); val data = ByteArray(size) { (it % 251).toByte() }
        val rom = server.put("psx", "Game.bin", data); server.saves[rom.id] = mutableListOf(RemoteSave(99, rom.id, RommClient.md5(sv(5)), "t0", "Game.srm", 4096, null) to sv(5))
        a.game("psx/Game patched.bin", data.copyOf().also { it[size / 8] = 99 }); a.sync()
        assertNull(a.saved("Game patched.srm"), "the original's save was put in place for another game")
    }

    @Test fun `a state sent on the first look does not become the next game's`() {
        val z = server.put("gba", "Zelda.gba", zelda); val m = server.put("gba", "Metroid.gba", metroid); val there = States(); val one = StateUnit(a, there)
        a.game("gba/Game.gba", zelda); one.put("Game.state", sv(1)); there.time = now - 200_000; one.sync()
        later(); a.game("gba/Game.gba", metroid); one.sync(); assertTrue(there.held.values.none { it.first.romId == m.id }, "Zelda's state was sent as Metroid's"); z.id
    }

    @Test fun `a state another game wrote over comes back with its own game`() {
        val z = server.put("gba", "Zelda.gba", zelda); val m = server.put("gba", "Metroid.gba", metroid); val there = States(); val one = StateUnit(a, there)
        a.game("gba/Game.gba", zelda); one.put("Game.state", sv(1)); there.time = now - 200_000; one.sync(); one.sync()
        later(); a.game("gba/Game.gba", metroid); one.sync(); assertEquals(1, there.held.size)
        later(); one.put("Game.state", sv(2)); there.time = now; one.sync(); assertContentEquals(sv(2), there.newest(m)); one.sync()
        later(); a.game("gba/Game.gba", zelda); one.sync(); one.sync(); assertContentEquals(sv(1), there.newest(z), "Metroid's state was sent as Zelda's")
        a.game("gba/Game.gba", metroid); a.game("gba/Zelda.gba", zelda); one.sync(); assertContentEquals(sv(1), one.read("Zelda.state"), "Zelda's state never comes back")
    }

    @Test fun `a save left behind by a renamed game makes way for the one of the game that has its name`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        val file = a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        server.saves[second.id] = mutableListOf(RemoteSave(99, second.id, RommClient.md5(sv(5)), "t0", "M.srm", 4096, null) to sv(5))
        later(); file.renameTo(File(a.games, "gba/Zelda mine.gba")); a.game("gba/Game.gba", metroid)
        repeat(3) { a.sync(); later() }
        assertEquals(GameState.IN_SYNC, a.state(second), "asked to choose between two games' saves"); assertContentEquals(sv(5), a.saved("Game.srm")); first.id
    }

    @Test fun `another server with other numbers, and both games have a save here`() {
        server.put("gba", "Zelda.gba", zelda, id = 1); server.put("gba", "Metroid.gba", metroid, id = 2)
        a.game("gba/Zelda.gba", zelda); a.game("gba/Metroid.gba", metroid); a.save("Zelda.srm", sv(1)); a.save("Metroid.srm", sv(2)); a.links.useServer("one"); a.sync()
        val other = ServerWithGames(); val m = other.put("gba", "Metroid.gba", metroid, id = 1); val z = other.put("gba", "Zelda.gba", zelda, id = 2)
        a.use(other); a.links.useServer("two"); a.ledger.forgetServer(); later(); repeat(2) { a.sync(); later() }
        assertContentEquals(sv(1), other.save(z)); assertContentEquals(sv(2), other.save(m)); assertContentEquals(sv(1), a.saved("Zelda.srm")); assertContentEquals(sv(2), a.saved("Metroid.srm"))
        val history = a.ledger.record("rom:${m.id}")!!.versions.map { it.hash }
        assertFalse(BackupLedger.sha256(sv(1)) in history, "Zelda's save is in Metroid's history")
    }

    @Test fun `a game removed from here, its save changed, comes back under another name with that save`() {
        val z = server.put("gba", "Zelda.gba", zelda); val f = a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", sv(1)); a.sync(); f.delete()
        later(); a.save("Zelda.srm", more(sv(1))); a.sync(); assertContentEquals(more(sv(1)), server.save(z))
        File(a.saves, "Zelda.srm").delete(); a.save("Other.srm", sv(8)); later(); a.sync(); a.game("gba/New name.gba", zelda); later(); a.sync(); assertContentEquals(more(sv(1)), a.saved("New name.srm"))
    }

    // ---- PR-MATCH-4: the games here, and no others ----

    @Test fun `a save whose game is not on this device is not shown, kept or sent, and its file is left alone`() {
        server.put("gba", "Metroid.gba", bytesOf(4, 5_000)); a.game("gba/Zelda.gba", zelda); a.save("Metroid.srm", sv(2)); a.save("Nobody.srm", sv(3))
        repeat(2) { assertTrue(a.sync().none { it.title in setOf("Metroid", "Nobody") }); later() }
        assertTrue(a.ledger.records().keys.none { "Metroid" in it || "Nobody" in it }); assertContentEquals(sv(2), a.saved("Metroid.srm")); assertContentEquals(sv(3), a.saved("Nobody.srm"))
    }

    @Test fun `a save with no known game that is written again is said to be not synced`() {
        a.game("gba/Zelda.gba", zelda); a.save("Elsewhere.srm", sv(3)); assertTrue(a.sync().none { it.title == "Elsewhere" })
        later(); a.save("Elsewhere.srm", more(sv(3))); repeat(2) { assertEquals(GameState.NO_GAME, a.sync().single { it.title == "Elsewhere" }.state); later() }
    }

    @Test fun `what was played before a game was removed is still sent, and nothing is shown of it`() {
        val z = server.put("gba", "Zelda.gba", zelda); val f = a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", sv(1)); a.sync()
        later(); a.save("Zelda.srm", more(sv(1))); f.delete(); later()
        assertEquals(emptyList(), a.sync()); assertContentEquals(more(sv(1)), server.save(z)); assertContentEquals(more(sv(1)), a.saved("Zelda.srm"))
        File(a.saves, "Zelda.srm").delete(); later(); assertEquals(emptyList(), a.sync()); assertEquals(null, a.saved("Zelda.srm"))
    }

    // ---- what a set of deliberate breakages showed no test would notice ----

    private fun hash(data: ByteArray) = BackupLedger.sha256(data)
    private fun hashes(unit: Handset, key: String) = unit.ledger.record(key)?.versions.orEmpty().map { it.hash }

    @Test fun `every piece of a file counts, wherever it differs`() {
        val disc = bytesOf(3, 1_000_000); val rom = server.put("psx", "Disc.chd", disc, hashed = false)
        for (at in listOf(10, 250_100, 500_100, 750_100, 999_990)) {
            val one = Handset(server) { now }; one.game("psx/Disc.chd", disc.copyOf().also { it[at] = (it[at] + 1).toByte() })
            assertEquals(Tie.NotThere, one.ties.of(one.one("Disc.chd")), "one that differs at $at")
        }
        a.game("psx/Disc.chd", disc); assertEquals(rom.id, (a.ties.of(a.one("Disc.chd")) as Tie.Same).rom.id)
    }

    @Test fun `a small file is held to the server's checksum at once, so a difference between its pieces is seen`() {
        val data = bytesOf(3, 2_000_000); server.put("gba", "Big.gba", data)
        a.game("gba/Big.gba", data.copyOf().also { it[300_000] = (it[300_000] + 1).toByte() }); assertEquals(Tie.NotThere, a.ties.of(a.one("Big.gba")))
    }

    @Test fun `before a game is deleted from here the server's file is read anew, not from memory`() {
        val data = bytesOf(3, 1_000_000); val rom = server.put("psx", "Disc.chd", data, hashed = false); a.game("psx/Disc.chd", data)
        assertTrue(a.ties.holds(a.one("Disc.chd")))
        // Damaged on the server since, with its size and its number as they were.
        val at = server.held.single { it.rom.id == rom.id }; at.files = at.files.map { it.first to it.second.copyOf().also { d -> d[10] = (d[10] + 1).toByte() } }
        assertFalse(a.ties.holds(a.one("Disc.chd")))
    }

    @Test fun `a file that is gone is not compared, and is the same game when it is back`() {
        server.put("gba", "Zelda.gba", zelda); val file = a.game("gba/Zelda.gba", zelda); val game = a.one("Zelda.gba"); val at = file.lastModified()
        file.delete(); assertEquals(Tie.Unknown, a.ties.of(game))
        file.writeBytes(zelda); file.setLastModified(at); assertIs<Tie.Same>(a.ties.of(game))
    }

    @Test fun `some of a game's files are that game's begun upload only under the name it was begun with`() {
        val one = bytesOf(3); val two = bytesOf(4)
        a.game("psx/Two.m3u", "a.chd\nb.chd".toByteArray()); a.game("psx/a.chd", one); a.game("psx/b.chd", two)
        val other = server.putFolder("psx", "Somebody's", mapOf("a.chd" to one)); assertEquals(Tie.NotThere, a.ties.of(a.one("Two.m3u")))
        server.held.removeAll { it.rom.id == other.id }; val begun = server.putFolder("psx", "Two", mapOf("a.chd" to one))
        assertEquals(Tie.Same(begun, whole = false), a.ties.of(a.one("Two.m3u")))
    }

    @Test fun `the save of a replaced game is not taken for that of the next one, which the server does not have`() {
        val first = server.put("gba", "Zelda.gba", zelda); a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        later(); a.game("gba/Game.gba", metroid); assertEquals(emptyList(), a.sync(), "the save is the first game's, which is not here"); assertContentEquals(sv(1), a.saved("Game.srm"))
        later(); val second = server.put("gba", "Metroid.gba", metroid); a.sync()
        assertNull(server.save(second)); assertContentEquals(sv(1), server.save(first)); assertTrue(hash(sv(1)) !in hashes(a, "rom:${second.id}"))
    }

    @Test fun `a save the server does not have as it is does not make way for another game's`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        // It looks like a restart, so it is held and not sent. Then its game makes way for one that has a save on the server.
        later(); a.save("Game.srm", sv(77)); assertEquals(GameState.HELD, a.state(first))
        server.saves[second.id] = mutableListOf(RemoteSave(99, second.id, RommClient.md5(sv(5)), "t0", "M.srm", 4096, null) to sv(5))
        later(); a.game("gba/Game.gba", metroid); repeat(2) { a.sync(); later() }
        assertContentEquals(sv(77), a.saved("Game.srm")); assertContentEquals(sv(1), server.save(first))
    }

    @Test fun `a newer save waits on the server for a game that is not here, though its old save is`() {
        val rom = server.put("gba", "Zelda.gba", zelda); val file = a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", sv(1)); a.sync(); file.delete()
        val b = Handset(server) { now }; b.game("gba/Zelda.gba", zelda); b.sync(); later(); b.save("Zelda.srm", more(sv(1))); b.sync(); later(); a.sync()
        assertContentEquals(sv(1), a.saved("Zelda.srm")); a.game("gba/Zelda.gba", zelda); a.sync(); assertContentEquals(more(sv(1)), a.saved("Zelda.srm")); rom.id
    }

    @Test fun `with a games folder out, a game that is not seen is neither here nor gone`() {
        val rom = server.put("gba", "Zelda.gba", zelda); server.put("gba", "Metroid.gba", metroid); a.game("gba/Zelda.gba", zelda); a.game("gbc/Other.gbc", metroid)
        a.save("Zelda.srm", sv(1)); a.save("Other.srm", sv(8)); a.sync()
        val gba = File(a.games, "gba"); val out = File(a.games.parentFile, a.games.name + "-out"); gba.renameTo(out); a.readable = false
        assertEquals(Where.Unknown, a.here().here(rom)); File(a.saves, "Zelda.srm").delete(); later(); a.sync()
        assertNull(a.saved("Zelda.srm")); assertFalse(a.ledger.record("rom:${rom.id}")!!.leftWithGame)
        out.renameTo(gba); a.readable = true; assertEquals(Where.NotHere, a.here().here(server.roms.last())); later(); a.sync(); assertContentEquals(sv(1), a.saved("Zelda.srm"))
    }

    @Test fun `nothing is kept for a game the server lacks, and its save does not become the next game's`() {
        a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        val second = server.put("gba", "Metroid.gba", metroid); later(); a.game("gba/Game.gba", metroid); later(); a.save("Game.srm", more(sv(1), 3)); a.sync()
        assertContentEquals(more(sv(1), 3), server.save(second)); assertEquals(listOf(hash(more(sv(1), 3))), hashes(a, "rom:${second.id}"))
        assertTrue(a.ledger.records().values.none { r -> r.versions.any { it.hash == hash(sv(1)) } }, "a save of a game the server lacks was kept in versions")
    }

    @Test fun `a game whose save made way has none here until it is back`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); a.sync()
        server.saves[second.id] = mutableListOf(RemoteSave(99, second.id, RommClient.md5(sv(5)), "t0", "M.srm", 4096, null) to sv(5))
        later(); a.game("gba/Game.gba", metroid); a.sync(); assertContentEquals(sv(5), a.saved("Game.srm"))
        val left = a.ledger.record("rom:${first.id}")!!; assertTrue(left.leftWithGame); assertNull(left.sourcePath)
        later(); a.game("gba/Zelda.gba", zelda); a.sync(); assertContentEquals(sv(1), a.saved("Zelda.srm")); assertContentEquals(sv(5), a.saved("Game.srm"))
    }

    @Test fun `on a memory card, a save makes way only when the server has it, and is kept as its own game's`() {
        val iso = CardGame(RemoteRom(1, "ps2", "Burnout"), "BASLUS-21242", 11); val chd = CardGame(RemoteRom(2, "ps2", "Burnout c"), "BASLUS-21242", 12)
        val pairs = mapOf(iso to gameFile("ps2", "Burnout.iso"), chd to gameFile("ps2", "Burnout.chd"))
        fun cardOf(data: ByteArray) = CardBuilder.card(mapOf("BASLUS-21242-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to data)))
        fun blob(card: ByteArray) = hash(Ps2Card.blobOf(Ps2Card(card).folders()))
        for (known in listOf(true, false)) {
            val there = Cards(); var here = iso; val ledger = BackupLedger(Files.createTempDirectory("l").toFile(), clock = { now })
            val card = object : CardFile {
                var data = cardOf(sv(1)); override val path = "m/1.ps2"; override fun stat() = data.size.toLong() to now - 120_000
                override fun read() = data; override fun write(data: ByteArray) { this.data = data }; override fun keepUndo(data: ByteArray) {}; override fun emulatorRunning() = false
            }
            fun sync() = CardSyncRunner(ledger, listOf(iso, chd), there, GamesByCode(KnownTies(now = { listOf(pairs.getValue(here) to here.rom as RemoteRom?) }), { pairs.getValue(here) }), clock = { now }).run(card)
            sync(); if (!known) { later(); card.data = cardOf(sv(77)); assertEquals(GameState.HELD, sync().single().state) }
            val before = card.data
            there.current.getValue(1).let { one -> there.push(chd, cardOf(sv(5)), null); there.current[1] = one }
            later(); here = chd; sync()
            if (known) {
                assertEquals(blob(cardOf(sv(5))), blob(card.data)); assertTrue(blob(before) in ledger.record("rom:1")!!.versions.map { it.hash }); assertFalse(blob(before) in ledger.record("rom:2")!!.versions.map { it.hash })
            } else assertContentEquals(before, card.data)
        }
    }

    @Test fun `a file that arrived is held to the server's, a checksum where there is one and its pieces otherwise`() {
        val rom = server.put("gba", "Zelda.gba", zelda); val zip = packed("a.gba", bytesOf(9, 900_000)); val zipped = server.put("gba", "Z.zip", zip)
        val good = a.game("gba/one", zelda); val bad = a.game("gba/two", zelda.copyOf().also { it[4_000] = 1 }); val whole = a.game("gba/three", zip); val mixed = a.game("gba/four", zip.copyOf().also { it[zip.size / 2 + 9] = 1 })
        assertTrue(a.ties.arrivedWhole(good, rom)); assertFalse(a.ties.arrivedWhole(bad, rom)); assertTrue(a.ties.arrivedWhole(whole, zipped)); assertFalse(a.ties.arrivedWhole(mixed, zipped))
    }

    @Test fun `a game changed while the whole of it is read is not concluded on`() {
        val size = (Ties.READ_AT_ONCE + 100_000).toInt(); val data = ByteArray(size) { (it % 251).toByte() }
        server.putFolder("psx", "Game", mapOf("Game.bin" to data)); val file = a.game("psx/Game.bin", data)
        assertIs<Tie.Same>(a.ties.of(a.one("Game.bin"))); a.ties.persist()
        // The app is opened again, and the file is replaced by a patched one of the same size just as the reading of it begins.
        val meanwhile = object : ServerFiles by server {
            override fun files(romId: Long) = server.files(romId).also { file.writeBytes(data.copyOf().also { it[size / 8] = 99 }); file.setLastModified(file.lastModified() + 5_000) }
        }
        a.ties = Ties(a.links, SignatureBook(File(a.kept, "s.txt")), meanwhile, a.now)
        val game = a.one("Game.bin")
        assertTrue(a.ties.finish(game), "the file that was there before was judged by the contents of the one that took its place")
    }

    @Test fun `a state recorded before its game's signature was known stays that game's when another takes the name`() {
        server.put("gba", "Zelda.gba", zelda); val m = server.put("gba", "Metroid.gba", metroid); val there = States(); val one = StateUnit(a, there)
        a.game("gba/Game.gba", zelda); one.put("Game.state", sv(1)); there.time = now - 200_000; one.sync()
        // As a record that knows no game: one kept before the game's file could be read.
        val book = File(one.keep, "states.json"); book.writeText(book.readText().replace(Regex(""","game":"[^"]*""""), ""))
        assertFalse("\"game\"" in book.readText())
        fun sync() = StateSyncRunner(StateLedger(book), a.server.roms, there, one.keep, a.here(), clock = { now }).run(one.root)
        sync()
        later(); a.game("gba/Game.gba", metroid); sync()
        assertTrue(there.held.values.none { it.first.romId == m.id }, "Zelda's state was sent as Metroid's")
    }

    @Test fun `nothing is said of a state whose game has made way for another`() {
        val z = server.put("gba", "Zelda.gba", zelda); server.put("gba", "Metroid.gba", metroid); val there = States(); val one = StateUnit(a, there)
        a.game("gba/Game.gba", zelda); one.put("Game.state", sv(1)); there.time = now - 200_000; one.sync()
        later(); a.game("gba/Game.gba", metroid)
        assertTrue(one.sync().none { it.romId == z.id }, "a state of a game that is not here was shown")
    }

    @Test fun `a save of a game the server lacks syncs from the moment the server has the game, and its history begins then`() {
        a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); assertEquals(emptyList(), a.sync())
        later(); a.save("Game.srm", more(sv(1))); assertEquals(emptyList(), a.sync())
        assertTrue(a.ledger.records().values.all { it.versions.isEmpty() }, "a save of a game the server lacks was kept in versions")
        // The server is found to have the same file: nothing is asked and nothing is downloaded.
        val rom = server.put("gba", "Zelda (USA).gba", zelda); later()
        assertEquals(listOf(GameState.SENT), a.sync().map { it.state }); assertContentEquals(more(sv(1)), server.save(rom))
        assertEquals(listOf(hash(more(sv(1)))), hashes(a, "rom:${rom.id}"), "its history did not begin when the server had the game")
    }

    @Test fun `a save state of a game the server lacks is not listed and not sent, and is looked after once the server has the game`() {
        val there = States(); val one = StateUnit(a, there)
        a.game("gba/Game.gba", zelda); one.put("Game.state", sv(1)); there.time = now - 200_000
        assertEquals(emptyList(), one.sync()); assertTrue(there.held.isEmpty(), "a state of a game the server lacks was sent")
        assertContentEquals(sv(1), one.read("Game.state"))
        val rom = server.put("gba", "Zelda (USA).gba", zelda); later()
        assertEquals(listOf(rom.id), one.sync().map { it.romId }); assertTrue(there.held.values.any { it.first.romId == rom.id }, "the state was not sent once the server had its game")
    }

    @Test fun `nothing is kept or said of two games the server lacks that take turns under one name`() {
        a.game("gba/Game.gba", zelda); a.save("Game.srm", sv(1)); assertEquals(emptyList(), a.sync())
        later(); a.game("gba/Game.gba", metroid); later(); a.save("Game.srm", sv(2)); assertEquals(emptyList(), a.sync())
        assertTrue(a.ledger.records().values.all { it.versions.isEmpty() }, "a save of a game the server lacks was kept in versions")
        assertContentEquals(sv(2), a.saved("Game.srm"))
    }
}
