package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * What an emulator or a game makes before there is a real save: a file filled with one value, an empty formatted card, a short header. The first
 * real save follows it. The shapes are those of real files, seen on two handhelds on 2026-12-29; their contents are made up.
 */
class FilledSaveTest {
    private var now = 10_000_000L
    private val roms = listOf(RemoteRom(1, "gba", "Game (USA)"), RemoteRom(2, "gba", "Other (USA)"))

    /** A stand-in server that keeps every version it is sent. */
    private inner class Server : SaveServer {
        val versions = mutableMapOf<Long, MutableList<Pair<RemoteSave, ByteArray>>>()
        var reachable = true
        var corruptDownloads = false
        private var nextId = 1L

        fun put(romId: Long, data: ByteArray): RemoteSave {
            val save = RemoteSave(nextId++, romId, RommClient.md5(data), "t%06d".format(nextId), "x.srm", data.size.toLong(), null)
            versions.getOrPut(romId) { mutableListOf() } += save to data
            return save
        }

        fun current(romId: Long): ByteArray? = versions[romId]?.last()?.second

        override fun currentSaves(): Map<Long, RemoteSave> {
            if (!reachable) throw RommException(0, "could not reach the server")
            return versions.mapValues { it.value.last().first }
        }

        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            if (!reachable) throw RommException(0, "could not reach the server")
            return UploadResult.Stored(put(rom.id, data).id)
        }

        override fun download(save: RemoteSave): ByteArray {
            val data = versions.getValue(save.romId).first { it.first.id == save.id }.second
            return if (corruptDownloads) data.copyOf(data.size / 2) else data
        }

    }

    private inner class Device(val server: Server) {
        val saves: File = Files.createTempDirectory("saves").toFile()
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        var emulatorOpen = false
        val log = mutableListOf<String>()
        var gameHere = true
        val runner = SyncRunner(ledger, roms, server, mayWrite = { !emulatorOpen }, wanted = { gameHere }, log = { log += it })

        fun put(path: String, data: ByteArray): File =
            File(saves, path).apply { parentFile.mkdirs(); writeBytes(data); setLastModified(now - 120_000) }

        fun read(path: String): ByteArray = File(saves, path).readBytes()

        fun sync(paused: Boolean = false): Map<String, GameStatus> {
            // Files the engine wrote carry the real time; put them on the test's clock, settled.
            saves.walkTopDown().filter { it.isFile && it.lastModified() > now }.forEach { it.setLastModified(now - 120_000) }
            return runner.run(saves, paused).associateBy { it.title }
        }

        fun state(title: String = "Game (USA)", paused: Boolean = false): GameState = sync(paused).getValue(title).state
    }

    private val server = Server()
    private val a = Device(server)
    private val b = Device(server)
    private val path = "mGBA/Game (USA).srm"

    private fun v(seed: Int, size: Int = 4096) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }

    /** Normal play: a small part of the save changes. */
    private fun played(from: ByteArray, step: Int = 1) = from.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + step).toByte() }

    /** Both devices hold v1 and have synced it. */
    private fun bothStartWith(data: ByteArray = v(1)) {
        a.put(path, data); assertEquals(GameState.SENT, a.state())
        b.put(path, data); assertEquals(GameState.IN_SYNC, b.state())
    }

    private val filled = 0x60.toByte()
    /** A file filled with one value, with these bytes written into it. */
    private fun fill(size: Int, vararg others: Pair<Int, Int>) = ByteArray(size) { filled }.also { for ((at, value) in others) it[at] = value.toByte() }
    /** A real save written into such a file: [data] bytes of it, from the start. */
    private fun real(size: Int, data: Int, seed: Int = 1) = fill(size).also { v(seed, data).copyInto(it) }
    private fun doubts(before: ByteArray, after: ByteArray) = Suspicion.suspects(before, after).map { it.doubt }

    @Test
    fun `a new save that is nothing but filler and is then cleared or written in for the first time is ordinary progress`() {
        val eight = fill(8192, *(0 until 8).map { 0x1000 + it to 0 }.toTypedArray()); val six = fill(2048, *(0x7F0..0x7F5).map { it to 0 }.toTypedArray())
        for (first in listOf(eight, six, fill(8192))) {
            // Most of it is cleared to zeros, and a part stays as it was.
            val cleared = ByteArray(first.size).also { for (i in first.size - first.size * 7 / 100 until first.size) it[i] = first[i] }
            assertEquals(emptyList(), doubts(first, cleared), "cleared, ${first.size}"); assertEquals(emptyList(), doubts(first, real(first.size, 700)), "saved in, ${first.size}"); assertEquals(emptyList(), doubts(cleared, v(3, first.size)), "saved in after, ${first.size}")
        }
        // The rest of it is cleared in another step.
        val rest = ByteArray(8192).also { for (i in 7600 until 8192) it[i] = filled }; assertEquals(emptyList(), doubts(rest, ByteArray(8192)))
    }

    /** What a Super Nintendo game that was never saved in leaves within its first minute: filled, cleared but for a stretch, then its first few bytes. */
    private val firstMinute: List<ByteArray> = run {
        val first = fill(8192, *listOf(0x3E5, 0x3E6, 0x8E5, 0x8E6, 0xDE5, 0xDE6, 0x1FFE, 0x1FFF).map { it to 0 }.toTypedArray())
        val second = ByteArray(8192).also { for (i in 0x1E00 until 0x1E00 + 510) it[i] = filled }
        val third = second.copyOf().also { for (n in 0 until 6) it[0x3E0 + n] = (0x31 + n).toByte() }
        // The stretch stays, or goes as well.
        listOf(first, second, third, third.copyOf().also { it[0x10] = -1; it[0x11] = -1; for (n in 0 until 10) it[0x20 + n] = (0x41 + n).toByte() })
    }

    @Test
    fun `the first minute of a game that was never saved in does not send the filled file, holds nothing and asks nothing`() {
        val (first, second, third, fourth) = firstMinute; val gone = fourth.map { if (it == filled) 0 else it }.toByteArray()
        assertEquals(listOf(8184, 510, 510, 510, 0), (firstMinute + listOf(gone)).map { save -> save.count { it == filled } })
        for (last in listOf(fourth, gone)) for ((before, after) in listOf(first, second, third, last).zipWithNext()) assertEquals(emptyList(), doubts(before, after))
        a.put(path, first); assertEquals(GameState.EMPTY, a.state()); assertTrue(server.currentSaves().isEmpty(), "a file of nothing but filling was sent")
        for (next in listOf(second, third, fourth, gone)) { now += 5_000; a.put(path, next); assertEquals(GameState.SENT, a.state()) }
        // Another game, whose first file is as untouched.
        assertTrue(Suspicion.hasNoData(fill(2048, *(0x7F0..0x7F5).map { it to 0 }.toTypedArray())))
    }

    @Test
    fun `a real save on the server goes over the filled file without a question, and nothing is held where an earlier version had sent one`() {
        val save = real(8192, 2560); b.put(path, save); assertEquals(GameState.SENT, b.state())
        for (one in firstMinute.take(1)) { val fresh = Device(server); fresh.put(path, one); assertEquals(GameState.RECEIVED, fresh.state()); assertContentEquals(save, fresh.read(path)); assertEquals(1, server.currentSaves().size) }
        val other = Server(); val old = Device(other); other.upload(roms.first(), "Game (USA).srm", firstMinute[0], null, false); val seen = mutableListOf<GameState>()
        for (one in firstMinute) { now += 5_000; old.put(path, one); seen += old.state() }
        assertTrue(seen.none { it == GameState.HELD || it == GameState.CONFLICT }, seen.toString()); assertContentEquals(firstMinute.last(), old.read(path)); assertEquals(RommClient.md5(firstMinute.last()), other.currentSaves().values.single().md5)
    }

    @Test
    fun `a real save that is wiped is held, whatever it is wiped with and whatever its empty space is made of`() {
        for ((what, save) in listOf("with that filler" to real(8192, 2560), "nearly full of it" to real(2048, 286), "with zeros" to ByteArray(8192).also { v(2, 2560).copyInto(it) }, "without empty space" to v(4, 8192), "a few bytes" to fill(8192, 5 to 9, 6 to 1)))
            for (with in listOf(0x00, 0xFF, 0x60)) assertTrue(Doubt.BLANK in doubts(save, ByteArray(save.size) { with.toByte() }), "$what, wiped with ${with.toString(16)}: " + doubts(save, ByteArray(save.size) { with.toByte() }))
        // And its data changed as a whole is not hidden by the filler around it.
        assertTrue(Doubt.CHANGED in doubts(real(8192, 2560, 1), real(8192, 2560, 9))); assertEquals(emptyList(), doubts(real(8192, 2560), played(real(8192, 2560))))
        assertTrue(Doubt.SMALLER in doubts(real(8192, 6000), v(1, 2000)))
    }

    @Test
    fun `a file of nothing but filling holds nothing, whatever it is filled with, and one with a few real bytes is a save`() {
        for (one in listOf(fill(8192), fill(2048), fill(32768), fill(8192, 0x1fe1 to 0, 0x1fe2 to 0), fill(8192, 0x1fff to 0), fill(8192, 0x1ffe to 0, 0x1fff to 0xFF), ByteArray(512) { 0xDB.toByte() }, ByteArray(8192) { 0x20 })) assertTrue(Suspicion.hasNoData(one))
        for (one in listOf(fill(8192, 7 to 1), fill(2048, *(0 until 28).map { it to it + 1 }.toTypedArray()), ByteArray(8192).also { it[100] = filled }, ByteArray(512).also { for (i in 0 until 512 step 3) it[i] = filled }, firstMinute[1], ByteArray(8192).also { it.fill(1, 0, 200) }, byteArrayOf(4), ByteArray(40) { 7 }, ByteArray(3000) { 9 })) assertFalse(Suspicion.hasNoData(one))
        assertTrue(Suspicion.hasNoData(SaveBundle.pack(mapOf("a/x.bin" to fill(512), "a/y.bin" to ByteArray(20))))); assertFalse(Suspicion.hasNoData(SaveBundle.pack(mapOf("a/x.bin" to fill(512), "a/y.bin" to byteArrayOf(4)))))
    }

    @Test
    fun `a handheld where the game was only opened gives way to the save of the one where it was played, with nothing asked, whichever came first`() {
        val opened = fill(8192, 0x1fe1 to 0, 0x1fe2 to 0); val save = real(8192, 2560)
        // Opened here first: nothing is sent. Then the other one's save comes.
        a.put(path, opened); assertEquals(GameState.EMPTY, a.state()); assertTrue(server.currentSaves().isEmpty(), "an untouched file was sent")
        b.put(path, save); assertEquals(GameState.SENT, b.state()); assertEquals(GameState.RECEIVED, a.state()); assertContentEquals(save, a.read(path))
        now += 600_000; assertEquals(GameState.IN_SYNC, b.state()); assertContentEquals(save, b.read(path))
    }

    @Test
    fun `an untouched file that is on the server already gives way to a real save, and is never put over one`() {
        val save = real(8192, 2560); server.upload(roms.first(), "Game (USA).srm", fill(8192), null, false)
        a.put(path, save); assertEquals(GameState.SENT, a.state()); assertContentEquals(save, a.read(path)); b.put(path, fill(8192)); assertEquals(GameState.RECEIVED, b.state()); assertContentEquals(save, b.read(path))
    }

    /** A memory card as RetroArch's PlayStation core makes it at a game's first start: its header, and fifteen free entries. 33 bytes that are not empty. */
    private val emptyCard = ByteArray(131_072).also { card ->
        card[0] = 'M'.code.toByte(); card[1] = 'C'.code.toByte(); card[127] = 0x0E; for (n in 1..15) { card[n * 128] = 0xA0.toByte(); card[n * 128 + 8] = -1; card[n * 128 + 9] = -1; card[n * 128 + 127] = 0xA1.toByte() }
    }
    /** The first save on it: its entry, and [size] bytes in its block. */
    private fun cardWith(size: Int, seed: Int = 1) = emptyCard.copyOf().also { it[128] = 0x51; v(seed, 40).copyInto(it, 132); v(seed + 1, size).copyInto(it, 8192) }

    @Test
    fun `the first real save on an empty card or behind a game's header goes up with nothing held, and a full one replaced by another is held`() {
        for (size in listOf(800, 2314, 7000)) { assertEquals(emptyList(), doubts(emptyCard, cardWith(size)), "a first save of $size bytes on an empty card") }
        for (header in listOf(8, 50, 300)) for (size in listOf(8192, 65_536)) { val start = ByteArray(size) { -1 }.also { v(5, header).copyInto(it) }; assertEquals(emptyList(), doubts(start, v(6, size)), "$header bytes of a header, then a save") }
        a.put(path, emptyCard); assertEquals(GameState.SENT, a.state()); now += 5_000; a.put(path, cardWith(800)); assertEquals(GameState.SENT, a.state())
        // In a package, file by file: one that was empty fills up beside one that stays.
        assertEquals(emptyList(), doubts(SaveBundle.pack(mapOf("g/a" to v(1, 100), "g/b" to ByteArray(4096))), SaveBundle.pack(mapOf("g/a" to v(1, 100), "g/b" to v(2, 4096)))))
        // Not weaker: the save of another run, on the same card, by its place and moved.
        assertTrue(Doubt.CHANGED in doubts(cardWith(7000, 1), cardWith(7000, 9))); assertTrue(Doubt.CHANGED in doubts(v(1, 8192), v(9, 8192))); assertTrue(Doubt.CHANGED in doubts(v(1, 5000), noisy(3, 6100)))
        assertTrue(Doubt.BLANK in doubts(cardWith(7000), emptyCard) || Doubt.CHANGED in doubts(cardWith(7000), emptyCard), "a card that was formatted anew")
    }
    /** Bytes in no order, over a part of their values: no run of them is in another save. */
    private fun noisy(seed: Int, size: Int) = kotlin.random.Random(seed).let { by -> ByteArray(size) { (by.nextInt(90) + 1).toByte() } }

    @Test
    fun `whatever a new save is filled with and whatever header stands in it, its first real save is never held, and a real one that is lost always is`() {
        for (seed in 1..400) {
            val by = kotlin.random.Random(seed); val size = listOf(512, 2048, 8192, 32_768, 131_072).random(by); val value = by.nextInt(256).toByte(); val header = by.nextInt(0, minOf(500, size / 2)); val at = by.nextInt(0, size - header)
            val start = ByteArray(size) { value }.also { noisy(seed, header).copyInto(it, at) }; val what = "seed $seed: $size bytes of ${value.toInt() and 0xFF}, header of $header at $at"
            val data = by.nextInt(maxOf(600, size / 10), size + 600).coerceAtMost(size); val save = (if (by.nextBoolean()) start.copyOf() else ByteArray(size)).also { noisy(seed + 1_000, data).copyInto(it, by.nextInt(0, size - data + 1)) }
            // Cleared to another value first, in part or whole, or not. Nothing real is lost in it unless the header is taken away with it.
            if (header == 0) { assertTrue(Suspicion.hasNoData(start), what); val part = start.copyOf().also { it.fill(0, 0, by.nextInt(0, size)) }; assertEquals(emptyList(), doubts(start, part), "$what, cleared in part"); assertEquals(emptyList(), doubts(part, save), "$what, saved after") }
            assertEquals(emptyList(), doubts(start, save), "$what, first save of $data")
            if (data >= 1_024) {
                for (other in listOf(0, 0xFF, value.toInt() and 0xFF, by.nextInt(256))) assertTrue(Doubt.BLANK in doubts(save, ByteArray(size) { other.toByte() }), "$what, wiped with $other: " + doubts(save, ByteArray(size) { other.toByte() }))
                assertTrue(Doubt.CHANGED in doubts(save, ByteArray(size).also { for (i in it.indices) it[i] = (save[i] + 91).toByte() }), "$what, all of it another")
            }
        }
    }

    @Test
    fun `a new game started and first saved in without a connection goes up once it is back, with nothing asked`() {
        fun header(at: Int) = ByteArray(8192) { 0 }.also { "HEADER".toByteArray().copyInto(it, at) }
        val made = mapOf("filler" to ByteArray(8192) { 0x60 }, "zeros" to ByteArray(8192), "a header" to header(0), "a pattern of its own" to ByteArray(8192) { (it * 31 + 7).toByte() })
        for ((what, first) in made) for (looks in listOf(1, 3)) {
            val server = Server(); val a = Device(server); server.reachable = false
            a.put("mGBA/Game (USA).srm", first); repeat(looks) { a.sync() }
            val real = first.copyOf().also { for (i in 100 until 900) it[i] = (i * 13 + 5).toByte() }; a.put("mGBA/Game (USA).srm", real); repeat(looks) { a.sync() }
            server.reachable = true; assertEquals(GameState.SENT, a.state(), "$what, $looks looks"); assertContentEquals(real, server.current(1)); assertEquals(GameState.IN_SYNC, a.state(), what)
        }
    }

    @Test
    fun `a small real save in such a file is sent, and two of them are asked about`() {
        a.put(path, fill(8192, 5 to 9, 6 to 1)); assertEquals(GameState.SENT, a.state()); b.put(path, fill(8192, 5 to 7, 6 to 2)); assertEquals(GameState.CONFLICT, b.state())
    }
}
