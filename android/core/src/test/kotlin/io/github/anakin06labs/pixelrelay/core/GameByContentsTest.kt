package io.github.anakin06labs.pixelrelay.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A server with game files and saves, that works out checksums as RomM does: of an archive, of what is in it. */
class ServerWithGames : ServerFiles, SaveServer {
    class Held(val rom: RemoteRom, var files: List<Pair<RemoteFile, ByteArray>>)
    val held = mutableListOf<Held>()
    var away = false
    /** How many pieces were asked for. */
    var asked = 0
    private var nextId = 1L

    private fun md5(name: String, data: ByteArray): String? = if (!name.endsWith(".zip")) RommClient.md5(data) else
        ZipInputStream(data.inputStream()).use { zip -> val all = ByteArrayOutputStream(); while (zip.nextEntry != null) zip.copyTo(all); RommClient.md5(all.toByteArray()) }

    fun put(system: String, name: String, data: ByteArray, id: Long = nextId++, hashed: Boolean = true): RemoteRom {
        val md5 = if (hashed) md5(name, data) else null
        val rom = RemoteRom(id, system, name.substringBeforeLast('.'), name, data.size.toLong(), md5)
        held += Held(rom, listOf(RemoteFile(id * 1000, name, "", data.size.toLong(), md5) to data)); return rom
    }
    fun putFolder(system: String, name: String, files: Map<String, ByteArray>): RemoteRom {
        val id = nextId++
        val rom = RemoteRom(id, system, name, name, files.values.sumOf { it.size.toLong() }, null, singleFile = false)
        held += Held(rom, files.entries.mapIndexed { at, (file, data) -> RemoteFile(id * 1000 + at, file, "", data.size.toLong(), md5(file, data)) to data }); return rom
    }
    val roms get() = held.map { it.rom }

    private fun reach() { if (away) throw RommException(0, "could not reach the server") }
    override fun files(romId: Long): List<RemoteFile> { reach(); return held.first { it.rom.id == romId }.files.map { it.first } }
    override fun piece(rom: RemoteRom, file: RemoteFile?, from: Long, length: Int): ByteArray {
        reach(); asked++
        return held.first { it.rom.id == rom.id }.files.first { file == null || it.first.id == file.id }.second.copyOfRange(from.toInt(), from.toInt() + length)
    }

    val saves = mutableMapOf<Long, MutableList<Pair<RemoteSave, ByteArray>>>()
    private var nextSave = 1L
    fun save(rom: RemoteRom): ByteArray? = saves[rom.id]?.last()?.second
    override fun currentSaves(): Map<Long, RemoteSave> { reach(); return saves.mapValues { it.value.last().first } }
    override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
        reach(); val save = RemoteSave(nextSave++, rom.id, RommClient.md5(data), "t%06d".format(nextSave), fileName, data.size.toLong(), null)
        saves.getOrPut(rom.id) { mutableListOf() } += save to data; return UploadResult.Stored(save.id)
    }
    override fun download(save: RemoteSave): ByteArray { reach(); return saves.getValue(save.romId).first { it.first.id == save.id }.second }
    override fun folderOf(save: RemoteSave): String? = null
}

private fun contents(seed: Int, size: Int = 9_000) = Random(seed).nextBytes(size)
private fun zipOf(vararg files: Pair<String, ByteArray>, level: Int = 9): ByteArray = ByteArrayOutputStream().also { out ->
    ZipOutputStream(out).use { zip -> zip.setLevel(level); for ((name, data) in files) { zip.putNextEntry(ZipEntry(name).apply { time = 0 }); zip.write(data); zip.closeEntry() } }
}.toByteArray()

/** A handheld as the app sees one: games in folders, found by the app's own look, and told by their contents. */
private class Handheld(val server: ServerWithGames, var now: () -> Long) {
    val games: File = Files.createTempDirectory("games").toFile()
    val saves: File = Files.createTempDirectory("saves").toFile()
    private val kept: File = Files.createTempDirectory("kept").toFile()
    val ledger = BackupLedger(File(kept, "ledger"), clock = now)
    var gamesReadable = true
    var ties = newTies()
    private fun newTies() = Ties(LinkLedger(File(kept, "links.json")), SignatureBook(File(kept, "signatures.txt")), server)
    /** The app is closed and opened again. */
    fun restart() { ties.persist(); ties = newTies() }

    private var tick = 0L
    fun game(path: String, data: ByteArray): File = File(games, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now() - 500_000 + 1000 * tick++) }
    fun save(name: String, data: ByteArray): File = File(saves, name).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now() - 120_000) }
    fun saved(name: String): ByteArray? = File(saves, name).takeIf { it.isFile }?.readBytes()

    fun list(): List<LocalGame> = RomFolders.scan(games).also { ties.list(it, server.roms) }
    fun one(name: String): LocalGame = list().single { it.fileName == name }
    fun here(): GamesHere {
        val all = list()
        val by = GamesByName(all, ties, inside = { game -> if (!game.fileName.endsWith(".zip")) emptyList() else ZipInputStream(File(game.path).inputStream()).use { zip -> generateSequence { zip.nextEntry }.map { it.name.substringBeforeLast('.') }.toList() } }, choose = RetroArchChoice(emptyList()).let { choice -> { games, save -> choice(games, save) } })
        return if (gamesReadable) by else GamesInPart(by)
    }
    fun sync(): List<GameStatus> {
        saves.walkTopDown().filter { it.isFile && it.lastModified() > now() }.forEach { it.setLastModified(now() - 120_000) }
        return runner().run(saves)
    }
    fun runner() = SyncRunner(ledger, server.roms, server, here(), emptyLayout = SaveLayout.FLAT)
    fun state(rom: RemoteRom): GameState? = sync().firstOrNull { it.key == "rom:${rom.id}" }?.state
}

/** PR-MATCH-1: a game is known by what is in its file, never by its name. */
class GameByContentsTest {
    private var now = 2_000_000_000L
    private val server = ServerWithGames()
    private fun handheld() = Handheld(server) { now }
    private fun Handheld.tie(name: String) = one(name).let { ties.of(it) }
    private fun assertIsGame(rom: RemoteRom, tie: Tie) = assertEquals(rom.id, assertIs<Tie.Same>(tie).rom.id)

    @Test fun `the same contents under another name are the same game, and the same name with other contents is not`() {
        val usa = server.put("gba", "Zelda (USA).gba", contents(1)); server.put("gba", "Zelda (Europe).gba", contents(2))
        val a = handheld()
        a.game("gba/my zelda.gba", contents(1)); a.game("gba/Zelda (Europe).gba", contents(3)); a.game("gba/Zelda (USA).gba", contents(2, 9_001))
        assertIsGame(usa, a.tie("my zelda.gba"))
        assertEquals(Tie.NotThere, a.tie("Zelda (Europe).gba")); assertEquals(Tie.NotThere, a.tie("Zelda (USA).gba"))
        assertEquals("my zelda.gba", assertIs<Presence.Here>(a.ties.here(usa)).game.fileName)
    }

    @Test fun `a compressed copy is another game than the plain one, and so is one packed otherwise`() {
        val game = ByteArray(9_000) { (it / 50).toByte() }; val packed = zipOf("Zelda.gba" to game)
        server.put("gba", "Zelda.gba", game); val zipped = server.put("gba", "Zelda.zip", packed)
        val a = handheld()
        a.game("gba/other name.zip", packed); a.game("gba/Zelda.zip", zipOf("Zelda.gba" to game, level = 0)); a.game("gba/Zelda.7z", game + 1)
        assertIsGame(zipped, a.tie("other name.zip")); assertEquals(Tie.NotThere, a.tie("Zelda.zip")); assertEquals(Tie.NotThere, a.tie("Zelda.7z"))
    }

    @Test fun `a difference anywhere in a large file is found, by the whole of it, and that wins over the pieces`() {
        val size = (Ties.READ_AT_ONCE + 100_000).toInt(); val data = ByteArray(size) { (it % 251).toByte() }
        val rom = server.put("psx", "Long Game.bin", data)
        val a = handheld(); a.game("psx/Long Game.bin", data.copyOf().also { it[size / 8] = 99 }); a.game("psx/Copy.bin", data)
        // Not in any of the pieces: at first it is taken for the same.
        assertIsGame(rom, a.tie("Long Game.bin")); assertIsGame(rom, a.tie("Copy.bin"))
        assertEquals(setOf("Long Game.bin", "Copy.bin"), a.ties.unfinished().map { it.fileName }.toSet())
        assertEquals(mapOf("Long Game.bin" to false, "Copy.bin" to true), a.ties.unfinished().associate { it.fileName to a.ties.finish(it) })
        assertEquals(Tie.NotThere, a.tie("Long Game.bin")); assertIsGame(rom, a.tie("Copy.bin")); assertTrue(a.ties.unfinished().isEmpty())
        // Read again after a restart, it is still so.
        a.restart(); assertEquals(Tie.NotThere, a.tie("Long Game.bin")); assertIsGame(rom, a.tie("Copy.bin"))
    }

    @Test fun `the same game twice on the server is one game for every device`() {
        val second = server.put("gba", "Zelda copy.gba", contents(1), id = 40); val first = server.put("gba", "Zelda.gba", contents(1), id = 7)
        val a = handheld(); val b = handheld(); a.game("gba/Zelda copy.gba", contents(1)); b.game("gba/Zelda.gba", contents(1))
        assertIsGame(first, a.tie("Zelda copy.gba")); assertIsGame(first, b.tie("Zelda.gba")); assertNotEquals(first.id, second.id)
    }

    @Test fun `with the server away nothing is concluded, and what was found before still holds`() {
        val rom = server.put("gba", "Zelda.gba", contents(1, 400_000), hashed = false)
        val a = handheld(); a.game("gba/Zelda.gba", contents(1, 400_000)); assertIsGame(rom, a.tie("Zelda.gba"))
        server.put("gba", "Metroid.gba", contents(2, 400_000), hashed = false)
        server.away = true; a.game("gba/Metroid.gba", contents(3, 400_000)); a.restart()
        assertIsGame(rom, a.tie("Zelda.gba")); assertEquals(Tie.Unknown, a.tie("Metroid.gba"))
        assertEquals(Presence.Unknown, a.ties.here(server.roms[1]))
        server.away = false; assertEquals(Tie.NotThere, a.tie("Metroid.gba")); assertEquals(Presence.NotHere, a.ties.here(server.roms[1]))
    }

    @Test fun `a file replaced under the same name is looked at anew`() {
        val zelda = server.put("gba", "Zelda.gba", contents(1)); val metroid = server.put("gba", "Metroid.gba", contents(2))
        val a = handheld(); a.game("gba/Game.gba", contents(1)); assertIsGame(zelda, a.tie("Game.gba"))
        a.game("gba/Game.gba", contents(2)); assertIsGame(metroid, a.tie("Game.gba")); assertEquals(Presence.NotHere, a.ties.here(zelda))
        a.game("gba/Game.gba", contents(3)); assertEquals(Tie.NotThere, a.tie("Game.gba"))
    }

    @Test fun `nothing is read of games that are not asked about, and nothing is read twice`() {
        repeat(300) { server.put("gba", "Game $it.gba", contents(it, 400_000 + it % 7), hashed = false) }
        val a = handheld(); repeat(40) { a.game("gba/mine $it.gba", contents(it, 400_000 + it % 7)) }
        a.list(); assertEquals(0, server.asked)
        assertIsGame(server.roms[5], a.tie("mine 5.gba")); val once = server.asked
        // Of the others only the first piece, and only of those as large as it.
        assertTrue(once <= 5 + 300 / 7 + 1, "$once pieces were asked for")
        assertIsGame(server.roms[5], a.tie("mine 5.gba")); a.restart(); assertIsGame(server.roms[5], a.tie("mine 5.gba")); assertEquals(once, server.asked)
    }

    @Test fun `a game of several files is known by the files that hold it, whatever its sheet is called`() {
        val one = contents(1, 700_000); val two = contents(2, 700_000)
        val rom = server.putFolder("psx", "Fighter (USA)", mapOf("Fighter (USA).cue" to "FILE \"Fighter (USA).bin\" BINARY".toByteArray(), "Fighter (USA).bin" to one))
        val discs = server.putFolder("psx", "Long Game", mapOf("Long Game (Disc 1).chd" to one + 1, "Long Game (Disc 2).chd" to two + 1))
        val a = handheld()
        a.game("psx/fight.cue", "FILE \"fight.bin\" BINARY".toByteArray()); a.game("psx/fight.bin", one)
        a.game("psx/Long.m3u", "Long 1.chd\nLong 2.chd".toByteArray()); a.game("psx/Long 1.chd", one + 1); a.game("psx/Long 2.chd", two + 1)
        assertIsGame(rom, a.tie("fight.cue")); assertIsGame(discs, a.tie("Long.m3u"))
        // One disc of another game makes it another game.
        val b = handheld(); b.game("psx/Long Game.m3u", "Long 1.chd\nLong 2.chd".toByteArray()); b.game("psx/Long 1.chd", one + 1); b.game("psx/Long 2.chd", one + 2)
        assertNotEquals(discs.id, (b.tie("Long Game.m3u") as? Tie.Same)?.takeIf { it.whole }?.rom?.id)
    }

    @Test fun `a game is deleted from here only when the server holds the same one to the last byte`() {
        val zip = zipOf("Zelda.gba" to contents(1, 900_000)); val disc = contents(2, 900_000); val noSum = contents(3, 900_000)
        server.put("gba", "Zelda.zip", zip); server.put("psx", "Disc.chd", disc); server.put("psx", "Plain.bin", noSum, hashed = false)
        server.putFolder("psx", "Two", mapOf("a.chd" to contents(4, 900_000), "b.chd" to contents(5, 900_000)))
        val a = handheld(); a.game("gba/Zelda.zip", zip); a.game("psx/Disc.chd", disc); a.game("psx/Plain.bin", noSum)
        a.game("psx/Two.m3u", "a.chd\nb.chd".toByteArray()); a.game("psx/a.chd", contents(4, 900_000)); a.game("psx/b.chd", contents(5, 900_000))
        val names = listOf("Zelda.zip", "Disc.chd", "Plain.bin", "Two.m3u")
        for (name in names) { assertTrue(a.ties.holds(a.one(name)), name); assertIs<Tie.Same>(a.tie(name)) }
        // One byte on the server differs, in none of the pieces. Of a plain file its checksum says so; the others have to be read.
        for (held in server.held) held.files = held.files.mapIndexed { at, (file, data) -> file.copy(md5 = null) to if (at == held.files.size - 1) data.copyOf().also { it[data.size / 8] = (it[data.size / 8] + 1).toByte() } else data }
        server.held.replaceAll { if (it.rom.fileName == "Disc.chd") ServerWithGames.Held(it.rom.copy(md5 = RommClient.md5(it.files[0].second)), it.files) else it }
        for (name in names) assertFalse(a.ties.holds(a.one(name)), name)
    }

    /** Whether two files are one game is decided by nothing but their bytes, however a library is made up. */
    @Test fun `in any library each file is tied to the server's game of the same contents, and to no other`() {
        repeat(60) { seed ->
            val random = Random(seed); val server = ServerWithGames(); val a = Handheld(server) { now }
            val systems = listOf("gba", "snes", "psx", "nds").shuffled(random).take(random.nextInt(1, 4))
            val endings = mapOf("gba" to "gba", "snes" to "sfc", "psx" to "chd", "nds" to "nds")
            // Few names and few sizes, so that wrong ones are always near.
            val names = List(random.nextInt(2, 9)) { "Game ${it / 2}" + listOf("", " (USA)", " (Europe)").random(random) }
            fun data(of: Int) = Random(of).nextBytes(listOf(3_000, 3_000, 400_000).random(Random(of)))
            val there = mutableListOf<Triple<String, Int, RemoteRom>>()
            repeat(random.nextInt(0, 12)) { val system = systems.random(random); val of = random.nextInt(14)
                val name = names.random(random) + "." + endings.getValue(system)
                if (server.roms.none { it.platform == system && it.fileName == name }) there += Triple(system, of, server.put(system, name, data(of), hashed = random.nextInt(4) != 0)) }
            val mine = mutableMapOf<String, Pair<String, Int>>()
            repeat(random.nextInt(1, 12)) { val system = systems.random(random); val of = random.nextInt(14); val path = "$system/${names.random(random)}.${endings.getValue(system)}"; a.game(path, data(of)); mine[File(a.games, path).path] = system to of }
            val listed = a.list()
            assertEquals(mine.keys, listed.map { it.path }.toSet())
            fun right(system: String, of: Int) = there.filter { it.first == system && it.second == of }.minOfOrNull { it.third.id }
            // Asked from both ends, in any order.
            for (ask in (listed.map { it as Any } + server.roms).shuffled(random)) when (ask) {
                is LocalGame -> { val (system, of) = mine.getValue(ask.path); assertEquals(right(system, of), (a.ties.of(ask) as? Tie.Same)?.rom?.id, "seed $seed: ${ask.path}") }
                is RemoteRom -> { val (system, of) = there.single { it.third.id == ask.id }.let { it.first to it.second }
                    val expected = right(system, of) == ask.id && mine.values.any { it == system to of }
                    val found = a.ties.here(ask); assertEquals(expected, found is Presence.Here, "seed $seed: ${ask.fileName}")
                    if (found is Presence.Here) assertEquals(system to of, mine[found.game.path], "seed $seed") }
            }
            // The list on the screen says the same once all is known.
            val rows = LibraryBuilder.build(listed, server.roms, known = { a.ties.of(it) }, apart = a.ties::apart)
            assertEquals(rows.size, rows.map { it.key }.toSet().size, "seed $seed: two rows of one key")
            assertEquals(mine.size, rows.count { it.here }, "seed $seed")
            for (row in rows) row.local?.let { local -> val (system, of) = mine.getValue(local.path); assertEquals(right(system, of), row.rom?.id, "seed $seed: the row of ${local.path}") }
        }
    }
}

/** PR-MATCH-2 and PR-MATCH-4: a save goes with the contents of its game, between devices that call it what they like. */
class SaveByContentsTest {
    private var now = 2_000_000_000L
    private var server = ServerWithGames()
    private var a = Handheld(server) { now }
    private var b = Handheld(server) { now }
    /** Two handhelds and a server that know nothing yet. */
    private fun fresh() { server = ServerWithGames(); a = Handheld(server) { now }; b = Handheld(server) { now } }
    private val zelda = contents(1); private val metroid = contents(2)
    private fun v(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
    private fun further(save: ByteArray, by: Int = 1) = save.copyOf().also { for (i in 0 until 60) it[i] = (it[i] + by).toByte() }

    @Test fun `a save reaches a device where the game has another name, both ways`() {
        val rom = server.put("gba", "Zelda - Minish Cap (USA).gba", zelda)
        a.game("gba/Minish.gba", zelda); b.game("gba/The Legend of Zelda.gba", zelda)
        a.save("Minish.srm", v(1)); assertEquals(GameState.SENT, a.state(rom)); assertEquals(GameState.RECEIVED, b.state(rom))
        assertContentEquals(v(1), b.saved("The Legend of Zelda.srm")); assertEquals(1, b.saves.list()!!.size)
        now += 600_000; b.save("The Legend of Zelda.srm", further(v(1))); assertEquals(GameState.SENT, b.state(rom)); assertEquals(GameState.RECEIVED, a.state(rom))
        assertContentEquals(further(v(1)), a.saved("Minish.srm"))
        assertEquals(GameState.IN_SYNC, a.state(rom)); assertEquals(GameState.IN_SYNC, b.state(rom))
    }

    @Test fun `saves of two games that share a name never meet`() {
        val rom = server.put("gba", "Zelda.gba", zelda)
        a.game("gba/Zelda.gba", zelda); b.game("gba/Zelda.gba", metroid)
        a.save("Zelda.srm", v(1)); b.save("Zelda.srm", v(2)); a.sync()
        // The server lacks the game on the second device: its save is not looked after, and nothing is said of it (PR-GAME-3).
        assertEquals(emptyList(), b.sync().map { it.state })
        assertContentEquals(v(2), b.saved("Zelda.srm")); assertContentEquals(v(1), server.save(rom))
        // Once its own game is on the server, it goes there, and still to nobody else.
        val other = server.put("gba", "Zelda (2).gba", metroid)
        assertEquals(GameState.SENT, b.state(other)); a.sync()
        assertContentEquals(v(2), server.save(other)); assertContentEquals(v(1), server.save(rom)); assertContentEquals(v(1), a.saved("Zelda.srm"))
    }

    @Test fun `a game renamed on the device keeps its save, and its history`() {
        val rom = server.put("gba", "Zelda.gba", zelda); server.put("gba", "Metroid.gba", metroid)
        val file = a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", v(1)); a.save("Other.srm", v(9)); a.sync()
        file.renameTo(File(a.games, "gba/Zelda, my copy.gba")); now += 600_000
        assertEquals(GameState.IN_SYNC, a.state(rom)); assertContentEquals(v(1), a.saved("Zelda, my copy.srm"))
        now += 600_000; a.save("Zelda, my copy.srm", further(v(1))); assertEquals(GameState.SENT, a.state(rom))
        assertContentEquals(further(v(1)), server.save(rom)); assertContentEquals(v(1), a.saved("Zelda.srm"), "the file from before stays as it was")
        assertEquals(GameState.IN_SYNC, a.state(rom)); assertTrue(a.ledger.record("rom:${rom.id}")!!.versions.size >= 2)
    }

    @Test fun `a game renamed while one of the games folders cannot be read opens with its save the first time, and nothing is ever asked`() {
        val rom = server.put("gba", "Zelda.gba", zelda); server.put("gba", "Metroid.gba", metroid); val key = "rom:${rom.id}"; a.gamesReadable = false
        val file = a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", v(1)); assertEquals(GameState.SENT, a.state(rom)); now += 600_000; a.sync()
        file.renameTo(File(a.games, "gba/Zelda3.gba")); now += 600_000
        fun looks(state: GameState, save: ByteArray, case: String) {
            val said = a.sync().filter { it.key == key }; assertEquals(listOf(state), said.map { it.state }, "$case: " + said.map { it.path + " " + it.state + " " + it.detail }); assertEquals("Zelda3.srm", said.single().path, case)
            assertContentEquals(save, a.saved("Zelda3.srm"), case); assertEquals("Zelda3.srm", a.ledger.sourcePath(key), "$case: the record names the file from before"); assertContentEquals(v(1), a.saved("Zelda.srm"), "$case: the file from before was written")
        }
        looks(GameState.IN_SYNC, v(1), "the look after the rename"); looks(GameState.IN_SYNC, v(1), "one more")
        var last = v(1); for (n in 1..3) { now += 600_000; last = further(last); a.save("Zelda3.srm", last); looks(GameState.SENT, last, "played $n"); looks(GameState.IN_SYNC, last, "after $n"); assertContentEquals(last, server.save(rom)) }
        // Opened under its new name before a look had seen it: what an earlier version of the app left behind is mended too.
        a.ledger.edit(key) { it.sourcePath = "Zelda.srm" }; looks(GameState.IN_SYNC, last, "with the record as it was left")
        // The same with progress that is kept and not sent yet.
        server.away = true; now += 600_000; last = further(last); a.save("Zelda3.srm", last); a.sync(); a.ledger.edit(key) { it.sourcePath = "Zelda.srm" }; server.away = false; looks(GameState.SENT, last, "progress made away from the server")
    }

    /**
     * What a player does one after another, in any order: renames the game's file, plays, is without Wi-Fi, has the app ended, plays on another
     * handheld, picks, restores. After each step the same is asked: the newest progress is in the file the emulator opens, it is kept, and what is
     * called synced is on the server and in the game.
     */
    @Test fun `whatever a player does one after another with a game that is renamed, its newest progress is in the game and what is called synced is`() {
        val names = listOf("Zelda", "Zelda3", "My copy", "Zelda Link"); val wrong = mutableListOf<String>(); val calm = setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)
        for (readable in listOf(true, false)) for (seed in 1..80) {
            fresh(); val chance = Random(seed); val rom = server.put("gba", "Zelda.gba", zelda); server.put("gba", "Metroid.gba", metroid); val key = "rom:${rom.id}"; a.gamesReadable = readable
            var name = "Zelda"; a.game("gba/Zelda.gba", zelda); var newest = v(1); a.save("Zelda.srm", newest); a.sync(); var turn = 1; val steps = mutableListOf("a first save")
            fun file() = a.saved("$name.srm")
            fun told(all: List<GameStatus>) = all.filter { it.key == key }.map { it.state }
            for (n in 1..9) {
                now += 600_000; turn++
                val step = listOf("renamed", "played", "played", "Wi-Fi", "app ended", "played elsewhere", "restored")[chance.nextInt(7)]
                when (step) {
                    "renamed" -> { val to = (names - name).random(chance); check(File(a.games, "gba/$name.gba").renameTo(File(a.games, "gba/$to.gba"))); name = to; steps += "renamed to $to" }
                    "played" -> { newest = further(newest, turn); a.save("$name.srm", newest); steps += "played" }
                    "Wi-Fi" -> { server.away = !server.away; steps += if (server.away) "no Wi-Fi" else "Wi-Fi is back" }
                    "app ended" -> { a.restart(); steps += "app ended" }
                    "played elsewhere" -> { if (server.away) continue; val theirs = further(server.save(rom) ?: continue, 40 + turn); val both = !server.save(rom)!!.contentEquals(newest); server.upload(rom, "z.srm", theirs, null, true); steps += "played elsewhere"
                        if (both) { a.sync(); val mine = chance.nextBoolean(); steps += if (mine) "picked this device" else "picked the server's"; if (mine) a.runner().keepMine(key, a.saves) else a.runner().takeTheirs(key, a.saves); if (!mine) newest = theirs } else newest = theirs }
                    else -> { val kept = a.ledger.record(key)!!.versions.random(chance).hash; if (a.runner().restoreVersion(key, kept, a.saves).state == GameState.FAILED) continue; newest = a.ledger.readVersion(key, kept); steps += "restored"
                        if (file()?.contentEquals(newest) != true) { wrong += "readable $readable, $steps: it says Restored, and the game has another save"; break } }
                }
                var all = a.sync(); now += 600_000; all = a.sync(); val here = file(); val states = told(all)
                val fault = when {
                    here == null || !here.contentEquals(newest) -> "the newest progress is not in the game" + if (here != null && a.ledger.knows(key, here)) ", an older one is" else ""
                    !a.ledger.knows(key, newest) -> "it is not kept"
                    !server.away && states.any { it in calm } && server.save(rom)?.contentEquals(newest) != true -> "called synced, and the server has another"
                    states.size != 1 -> "the game has ${states.size} entries"
                    GameState.CONFLICT in states || GameState.HELD in states -> "the player is asked, though one side alone was played"
                    !server.away && states.none { it in calm } -> "it is not synced"
                    else -> null
                }
                if (fault != null) { wrong += "readable $readable, seed $seed, $steps: $fault $states"; break }
            }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of 160 ways:\n" + wrong.joinToString("\n"))
    }

    /** A game's file was renamed and played on under its new name; a newer save came from elsewhere, and the player is asked. The record names the file from before. */
    private fun askedAfterRename(readable: Boolean, then: (RemoteRom, String, ByteArray, ByteArray) -> Unit) {
        val rom = server.put("gba", "Zelda.gba", zelda); server.put("gba", "Metroid.gba", metroid); val key = "rom:${rom.id}"
        val file = a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", v(1)); assertEquals(GameState.SENT, a.state(rom)); now += 600_000; a.sync()
        file.renameTo(File(a.games, "gba/Zelda3.gba")); a.gamesReadable = readable; now += 600_000; a.sync()
        val mine = further(v(1)); val theirs = further(further(v(7))); now += 600_000; a.save("Zelda3.srm", mine); server.upload(rom, "z.srm", theirs, null, true)
        var asked = a.sync(); for (n in 1..3) if (asked.none { it.state == GameState.CONFLICT }) asked = a.sync()
        assertTrue(asked.any { it.key == key && it.state == GameState.CONFLICT }, asked.toString()); assertEquals(BackupLedger.sha256(mine), a.ledger.record(key)!!.conflict!!.localHash)
        // As a look leaves it that has seen both files of the game.
        a.ledger.edit(key) { it.sourcePath = "Zelda.srm" }; then(rom, key, mine, theirs)
    }

    @Test fun `after a rename the save that was shown is the one sent, the emulator's file holds it, and the file from before is left`() {
        for (readable in listOf(true, false)) { fresh(); askedAfterRename(readable) { rom, key, mine, theirs ->
            assertEquals(GameState.SENT, a.runner().keepMine(key, a.saves).state); assertContentEquals(mine, server.save(rom), "another save was sent than the one shown")
            assertContentEquals(mine, a.saved("Zelda3.srm")); assertContentEquals(v(1), a.saved("Zelda.srm")); a.sync(); assertContentEquals(mine, a.saved("Zelda3.srm")); assertContentEquals(mine, server.save(rom))
            assertTrue(theirs.isNotEmpty())
        } }
    }

    @Test fun `after a rename the server's save is put where the emulator reads it, and what it replaces is kept`() {
        for (readable in listOf(true, false)) { fresh(); askedAfterRename(readable) { rom, key, mine, theirs ->
            assertEquals(GameState.RECEIVED, a.runner().takeTheirs(key, a.saves).state); assertContentEquals(theirs, a.saved("Zelda3.srm")); assertContentEquals(v(1), a.saved("Zelda.srm"))
            assertTrue(a.ledger.knows(key, mine)); assertContentEquals(theirs, server.save(rom))
        } }
    }

    @Test fun `after a rename a restored save is in the file the emulator reads, before the game was opened under its new name and after`() {
        for (readable in listOf(true, false)) for (opened in listOf(false, true)) {
            fresh(); val rom = server.put("gba", "Zelda.gba", zelda); val key = "rom:${rom.id}"; val file = a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", v(1)); a.sync(); val first = BackupLedger.sha256(v(1))
            now += 600_000; val last = further(v(1)); a.save("Zelda.srm", last); assertEquals(GameState.SENT, a.state(rom))
            file.renameTo(File(a.games, "gba/Zelda3.gba")); a.gamesReadable = readable; now += 600_000
            if (opened) { a.save("Zelda3.srm", last); a.sync() }; a.ledger.edit(key) { it.sourcePath = "Zelda.srm" }
            val case = "readable $readable, opened $opened"; assertEquals(GameState.SENT, a.runner().restoreVersion(key, first, a.saves).state, case)
            assertContentEquals(v(1), a.saved("Zelda3.srm"), "$case: it is not where the emulator reads it"); assertContentEquals(last, a.saved("Zelda.srm"), "$case: the file from before was written"); assertContentEquals(v(1), server.save(rom), case)
            now += 600_000; a.sync(); assertContentEquals(v(1), a.saved("Zelda3.srm"), case); assertContentEquals(v(1), server.save(rom), case)
        }
    }

    @Test fun `a save made since the question is neither sent for the one that was shown nor written over, and it is asked again with it`() {
        askedAfterRename(true) { rom, key, _, theirs ->
            now += 600_000; val since = further(further(v(3))); a.save("Zelda3.srm", since); File(a.saves, "Zelda3.srm").setLastModified(now - 120_000)
            assertEquals(GameState.CONFLICT, a.runner().keepMine(key, a.saves).state); assertContentEquals(theirs, server.save(rom)); assertContentEquals(since, a.saved("Zelda3.srm"))
            assertEquals(BackupLedger.sha256(since), a.ledger.record(key)!!.conflict!!.localHash); assertEquals(GameState.SENT, a.runner().keepMine(key, a.saves).state); assertContentEquals(since, server.save(rom))
        }
    }

    @Test fun `a save made since the question is never written over by the one that was shown, also when it is kept already`() {
        askedAfterRename(true) { rom, key, _, theirs ->
            now += 600_000; val since = further(further(v(3))); a.save("Zelda3.srm", since)
            // Pressed while the server is away: what was made since is kept from then on, and the question still is about the one before it.
            server.away = true; assertEquals(GameState.FAILED, a.runner().keepMine(key, a.saves).state); server.away = false; assertTrue(a.ledger.knows(key, since))
            assertEquals(GameState.CONFLICT, a.runner().keepMine(key, a.saves).state); assertContentEquals(since, a.saved("Zelda3.srm"), "the newest progress was taken out of the game"); assertContentEquals(theirs, server.save(rom))
            assertEquals(GameState.SENT, a.runner().keepMine(key, a.saves).state); assertContentEquals(since, server.save(rom)); assertContentEquals(since, a.saved("Zelda3.srm"))
        }
    }

    @Test fun `a save made since another was held is never written over by it, also when a look has kept it`() {
        val rom = server.put("gba", "Zelda.gba", zelda); val key = "rom:${rom.id}"; a.game("gba/Zelda.gba", zelda); a.save("Zelda.srm", v(1)); assertEquals(GameState.SENT, a.state(rom))
        now += 600_000; a.save("Zelda.srm", v(5)); assertEquals(GameState.HELD, a.state(rom)); now += 600_000; val since = further(v(5)); a.save("Zelda.srm", since)
        server.away = true; a.sync(); server.away = false; assertTrue(a.ledger.knows(key, since)); a.ledger.edit(key) { if (it.held == null) it.held = HeldChange(BackupLedger.sha256(v(5)), listOf("x"), now) }
        a.runner().sendHeld(key, a.saves); assertContentEquals(since, a.saved("Zelda.srm"), "the newest progress was taken out of the game"); assertContentEquals(v(1), server.save(rom))
    }

    @Test fun `the save that was shown is put back from what is kept when the file holds an older one again`() {
        askedAfterRename(true) { rom, key, mine, _ ->
            now += 600_000; a.save("Zelda3.srm", v(1)); assertEquals(GameState.SENT, a.runner().keepMine(key, a.saves).state); assertContentEquals(mine, server.save(rom)); assertContentEquals(mine, a.saved("Zelda3.srm"))
        }
    }

    @Test fun `another game's file put under the same name does not get the old game's save sent as its own`() {
        val first = server.put("gba", "Zelda.gba", zelda); val second = server.put("gba", "Metroid.gba", metroid)
        a.game("gba/Game.gba", zelda); a.save("Game.srm", v(1)); assertEquals(GameState.SENT, a.state(first))
        a.game("gba/Game.gba", metroid); now += 600_000; a.sync()
        assertEquals(null, server.save(second)); assertContentEquals(v(1), server.save(first))
        // The emulator writes it for the game that is there now: it is that game's from then on.
        now += 600_000; a.save("Game.srm", v(5)); a.sync(); now += 600_000; a.sync()
        assertContentEquals(v(5), server.save(second)); assertContentEquals(v(1), server.save(first))
        // The first game comes back under a name of its own: so does its save.
        a.game("gba/Zelda.gba", zelda); assertEquals(GameState.RECEIVED, a.state(first)); assertContentEquals(v(1), a.saved("Zelda.srm")); assertContentEquals(v(5), a.saved("Game.srm"))
    }

    @Test fun `a game inside an archive is found by the name the emulator gives the save`() {
        val packed = zipOf("Zelda (inside).gba" to zelda); val rom = server.put("gba", "Archive.zip", packed)
        a.game("gba/whatever.zip", packed); a.save("Zelda (inside).srm", v(1)); assertEquals(GameState.SENT, a.state(rom))
        b.game("gba/b.zip", packed); assertEquals(GameState.RECEIVED, b.state(rom)); assertContentEquals(v(1), b.saved("b.srm"))
    }

    @Test fun `an archive renamed on the device takes its save along, though what is in it still has the old name`() {
        val packed = zipOf("Zelda.gba" to zelda); val rom = server.put("gba", "Zelda.zip", packed)
        val file = a.game("gba/Zelda.zip", packed); a.save("Zelda.srm", v(1)); assertEquals(GameState.SENT, a.state(rom)); now += 600_000; a.sync()
        file.renameTo(File(a.games, "gba/My copy.zip")); now += 600_000
        assertEquals(GameState.IN_SYNC, a.state(rom)); assertContentEquals(v(1), a.saved("My copy.srm"))
        now += 600_000; a.save("My copy.srm", further(v(1))); assertEquals(GameState.SENT, a.state(rom)); assertContentEquals(further(v(1)), server.save(rom))
        now += 600_000; assertEquals(GameState.IN_SYNC, a.state(rom)); assertContentEquals(further(v(1)), a.saved("My copy.srm"))
    }

    @Test fun `a game renamed and named back again opens with its newest save, and nothing is asked`() {
        val packed = zipOf("Zelda.gba" to zelda); val rom = server.put("gba", "Zelda.zip", packed)
        // The emulator writes empty space behind the save; the server's copy has none.
        val file = a.game("gba/Zelda.zip", packed); a.save("Zelda.srm", v(1)); a.sync(); now += 600_000; a.save("Zelda.srm", v(1) + ByteArray(60_000)); a.sync()
        val other = File(a.games, "gba/My copy.zip"); file.renameTo(other); now += 600_000; a.sync(); assertContentEquals(v(1), a.saved("My copy.srm")!!.copyOf(4096))
        // Played on for a good while: what is kept of the earliest saves on this device is long gone.
        var last = v(1); repeat(40) { now += 600_000; last = further(last); a.save("My copy.srm", last + ByteArray(60_000)); a.sync() }
        other.renameTo(file); now += 600_000
        assertEquals(GameState.IN_SYNC, a.state(rom)); assertContentEquals(last, a.saved("Zelda.srm")!!.copyOf(4096)); assertContentEquals(last, server.save(rom)!!.copyOf(4096))
    }

    @Test fun `an archive renamed and opened before the app saw it has its save back, and an empty start never takes its place`() {
        val packed = zipOf("Zelda.gba" to zelda); val rom = server.put("gba", "Zelda.zip", packed)
        val file = a.game("gba/Zelda.zip", packed); a.save("Zelda.srm", v(1)); a.sync(); now += 600_000; a.sync()
        file.renameTo(File(a.games, "gba/My copy.zip")); now += 600_000; a.save("My copy.srm", ByteArray(v(1).size)); now += 600_000
        a.sync(); assertContentEquals(v(1), a.saved("My copy.srm")); assertContentEquals(v(1), server.save(rom))
    }

    @Test fun `a game in an archive that is opened the other way is followed where it is written, and gets its saves there`() {
        val packed = zipOf("Zelda (inside).gba" to zelda); val rom = server.put("gba", "Zelda.zip", packed)
        a.game("gba/Zelda.zip", packed); a.save("Zelda.srm", v(1)); a.sync(); now += 600_000; a.sync()
        // Opened from inside the archive: the emulator writes a save of another name.
        now += 600_000; a.save("Zelda (inside).srm", further(v(1))); a.sync(); assertContentEquals(further(v(1)), server.save(rom))
        // A newer one from another handheld lands where it is played now.
        b.game("gba/b.zip", packed); assertEquals(GameState.RECEIVED, b.state(rom)); now += 600_000; b.save("b.srm", further(further(v(1)))); assertEquals(GameState.SENT, b.state(rom))
        now += 600_000; assertEquals(GameState.RECEIVED, a.state(rom)); assertContentEquals(further(further(v(1))), a.saved("Zelda (inside).srm"))
    }

    @Test fun `no save arrives, and none is taken for gone, while the games cannot all be read`() {
        val rom = server.put("gba", "Zelda.gba", zelda); val other = server.put("gba", "Metroid.gba", metroid)
        a.game("gba/Zelda.gba", zelda); a.game("gba/Metroid.gba", metroid); a.save("Zelda.srm", v(1)); a.save("Metroid.srm", v(2)); a.sync()
        val file = b.game("gba/Zelda.gba", zelda); b.save("Mine.srm", v(7)); assertEquals(GameState.RECEIVED, b.state(rom))
        // The card with the games is out: neither is this game gone, nor is the other one here.
        val away = File(b.games.parentFile, b.games.name + "-out"); file.renameTo(away); b.gamesReadable = false; now += 600_000
        val states = b.sync().associate { it.key to it.state }
        assertFalse("rom:${other.id}" in states); assertEquals(GameState.IN_SYNC, states["rom:${rom.id}"], "it is in step, whether its game is seen or not"); assertContentEquals(v(1), b.saved("Zelda.srm"))
        assertFalse(b.ledger.record("rom:${rom.id}")!!.leftWithGame)
        away.renameTo(file); b.gamesReadable = true; assertEquals(GameState.IN_SYNC, b.state(rom))
    }

    @Test fun `a game is deleted while one of the games folders cannot be read, and its save is never called waiting for it, nor is one whose game was never here`() {
        val rom = server.put("gba", "Harvest Moon.gba", zelda); server.put("gba", "Metroid.gba", metroid); a.gamesReadable = false; a.game("gba/Metroid.gba", metroid)
        val file = a.game("gba/Harvest Moon.gba", zelda); a.save("Harvest Moon.srm", v(1)); assertEquals(GameState.SENT, a.state(rom)); a.save("0100152000022000.srm", v(5)); a.sync()
        val last = further(v(1)); now += 600_000; a.save("Harvest Moon.srm", last); a.sync(); assertContentEquals(last, server.save(rom)); assertTrue(file.delete())
        fun waits(case: String) = a.sync().filter { it.state == GameState.WAITING_FOR_SERVER || it.state == GameState.CONFLICT || it.path == "0100152000022000.srm" }.let { assertEquals(emptyList(), it.map { one -> one.path + " " + one.state + " " + one.detail }, case) }
        for (n in 1..3) { now += 600_000; waits("look $n after it") }; assertContentEquals(last, a.saved("Harvest Moon.srm")); assertContentEquals(v(5), a.saved("0100152000022000.srm"))
        // The game is back, played once more, and deleted before a look has come to it: whether its game is gone is not known. It waits and says so, and goes up once the folder can be read.
        a.game("gba/Harvest Moon.gba", zelda); now += 600_000; a.sync(); val more = further(last); now += 600_000; a.save("Harvest Moon.srm", more); assertTrue(File(a.games, "gba/Harvest Moon.gba").delete()); assertEquals(GameState.WAITING_FOR_SERVER, a.state(rom)); assertContentEquals(last, server.save(rom))
        a.gamesReadable = true; now += 600_000; a.sync(); assertContentEquals(more, server.save(rom)); assertNull(a.state(rom), "its game is gone: nothing is said of it")
    }

    @Test fun `with the server away a save waits, and is sent to its own game afterward`() {
        val rom = server.put("gba", "Zelda.gba", zelda, hashed = false); server.away = true
        a.game("gba/x.gba", zelda); a.save("x.srm", v(1)); assertEquals(listOf(GameState.WAITING_FOR_SERVER), a.sync().map { it.state })
        server.away = false; assertEquals(GameState.SENT, a.state(rom)); assertContentEquals(v(1), server.save(rom))
    }

    @Test fun `two games of one name on two systems each keep their own save when the folder says which`() {
        val gb = server.put("gb", "Aladdin.gb", contents(3)); val gba = server.put("gba", "Aladdin.gba", contents(4))
        a.game("gb/Aladdin.gb", contents(3)); a.game("gba/Aladdin.gba", contents(4)); a.save("gb/Aladdin.srm", v(3)); a.save("gba/Aladdin.srm", v(4)); a.sync()
        assertContentEquals(v(3), server.save(gb)); assertContentEquals(v(4), server.save(gba))
        // With one file for both nothing says whose it is: it is sent for neither.
        val c = Handheld(server) { now }; c.game("gb/Aladdin.gb", contents(3)); c.game("gba/Aladdin.gba", contents(4)); c.save("Aladdin.srm", v(8)); c.sync()
        assertContentEquals(v(3), server.save(gb)); assertContentEquals(v(4), server.save(gba)); assertContentEquals(v(8), c.saved("Aladdin.srm"))
    }

    /** melonDS and PokeDaisy: a save is a file named after the game, sent as a bundle. */
    @Test fun `an emulator's bundle goes to the same game under each device's own name for it`() {
        val rom = server.put("gba", "Zelda.gba", zelda)
        class Stage(val on: Handheld) {
            val own = Files.createTempDirectory("own").toFile(); val staging = Files.createTempDirectory("staging").toFile()
            fun file(name: String) = File(own, name)
            fun put(name: String, data: ByteArray) = file(name).apply { writeBytes(data); setLastModified(now - 120_000) }
            fun sync(): GameState? {
                val stage = BundleStaging(FileTree(own), staging, SaveRules.EXTENSION, SaveRules::namedForGame, byGameName = true); stage.pack { it }
                val by = on.here()
                fun of(save: LocalSave) = stage.keyOfBundle(save.relativePath)?.let { save.copy(stem = it) } ?: save
                val games = object : GamesHere { override fun owner(save: LocalSave) = by.owner(of(save)); override fun here(rom: RemoteRom) = by.here(rom); override fun opens(rom: RemoteRom, place: LocalSave) = by.opens(rom, of(place)) }
                val states = SyncRunner(on.ledger, server.roms, server, games, emptyLayout = SaveLayout.FLAT, keyPrefix = "melon:").run(staging); stage.unpack()
                own.listFiles()!!.filter { it.lastModified() > now }.forEach { it.setLastModified(now - 120_000) }
                return states.firstOrNull { it.key == "melon:${rom.id}" }?.state
            }
        }
        a.game("gba/Mine.gba", zelda); b.game("gba/Yours.gba", zelda); val one = Stage(a); val two = Stage(b)
        one.put("Mine.sav", v(1)); assertEquals(GameState.SENT, one.sync()); assertEquals(GameState.RECEIVED, two.sync())
        assertContentEquals(v(1), two.file("Yours.sav").readBytes()); assertFalse(two.file("Mine.sav").exists())
        assertEquals(GameState.IN_SYNC, two.sync()); assertEquals(GameState.IN_SYNC, one.sync())
        now += 600_000; two.put("Yours.sav", further(v(1))); assertEquals(GameState.SENT, two.sync()); assertEquals(GameState.RECEIVED, one.sync())
        assertContentEquals(further(v(1)), one.file("Mine.sav").readBytes()); assertEquals(GameState.IN_SYNC, two.sync()); assertEquals(1, server.saves.size)
    }

    /** Any names, any saves, any order of play and sync: each game's save is one, and is that game's. */
    @Test fun `whatever two devices call their games, each game has one save, the one last played`() {
        repeat(40) { seed ->
            val random = Random(seed); val server = ServerWithGames(); val devices = List(2) { Handheld(server) { now } }
            val games = List(random.nextInt(2, 6)) { contents(100 + it, 5_000) }
            val roms = games.mapIndexed { at, data -> server.put("gba", "Game ${(at + 1) % games.size}.gba", data) }
            // Every device names them its own way, often by a name another game has elsewhere.
            val named = devices.map { device -> games.indices.shuffled(random).let { mix -> games.indices.associateWith { "Game ${mix[it]}" + if (random.nextInt(3) == 0) " x" else "" } }.also { it.forEach { (at, name) -> device.game("gba/$name.gba", games[at]) } } }
            val last = mutableMapOf<Int, ByteArray>()
            repeat(30) {
                val which = random.nextInt(2); val device = devices[which]; val at = games.indices.random(random)
                devices.forEach { it.sync() }; now += 600_000
                val save = last[at]?.let { further(it, random.nextInt(1, 4)) } ?: v(seed * 50 + at)
                device.save(named[which].getValue(at) + ".srm", save); last[at] = save; device.sync(); now += 600_000
            }
            repeat(2) { devices.forEach { it.sync() } }
            for ((at, save) in last) {
                assertContentEquals(save, server.save(roms[at]), "seed $seed: game $at on the server")
                devices.forEachIndexed { which, device -> assertContentEquals(save, device.saved(named[which].getValue(at) + ".srm"), "seed $seed: game $at on device $which") }
            }
        }
    }
}
