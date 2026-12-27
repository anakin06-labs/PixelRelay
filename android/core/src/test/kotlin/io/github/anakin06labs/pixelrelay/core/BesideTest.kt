package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A file kept beside a save, such as a Game Boy cartridge's clock (PR-MATCH-3). */
class BesideTest {
    private val rom = RemoteRom(1, "gbc", "Crystal (USA)")
    private fun romOf(id: Long) = rom.takeIf { it.id == id }

    private class Server : SaveServer {
        val held = mutableMapOf<Long, Pair<RemoteSave, ByteArray>>()
        var asked = 0
        var away = false
        override fun currentSaves(): Map<Long, RemoteSave> { asked++; return held.mapValues { it.value.first } }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            if (away) throw java.io.IOException("the server is away")
            held[rom.id] = RemoteSave(held.size + 1L, rom.id, RommClient.md5(data), "t", fileName, data.size.toLong(), null) to data
            return UploadResult.Stored(held.getValue(rom.id).first.id)
        }
        override fun download(save: RemoteSave): ByteArray = if (away) throw java.io.IOException("the server is away") else held.getValue(save.romId).second
    }

    private val server = Server()
    private fun device() = Files.createTempDirectory("saves").toFile()
    private fun status(state: GameState, path: String? = "Gambatte/Crystal (USA).srm") = GameStatus("rom:1", rom.nameNoExtension, rom.platform, path, state, "")
    private fun put(root: File, path: String, data: ByteArray) = File(root, path).apply { parentFile.mkdirs(); writeBytes(data) }

    @Test
    fun `a clock file is sent with its save and arrives with it`() {
        val a = device(); val b = device()
        put(a, "Gambatte/Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Gambatte/Crystal (USA).rtc", byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        Beside(server, ::romOf).follow(listOf(status(GameState.SENT)), a)
        assertEquals("Crystal (USA).rtc", server.held.getValue(1).first.fileName)
        // The other device keeps its saves in another folder, under the name its own game file has.
        put(b, "gb/crystal (usa).srm", ByteArray(64) { 1 })
        Beside(server, ::romOf).follow(listOf(status(GameState.RECEIVED, "gb/crystal (usa).srm")), b)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), File(b, "gb/crystal (usa).rtc").readBytes())
    }

    @Test
    fun `a clock moves only when its save moves, so two devices never send theirs back and forth`() {
        val a = device(); val b = device()
        put(a, "Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Crystal (USA).rtc", byteArrayOf(1))
        put(b, "Crystal (USA).srm", ByteArray(64) { 1 }); put(b, "Crystal (USA).rtc", byteArrayOf(2))
        val onA = Beside(server, ::romOf); val onB = Beside(server, ::romOf)
        // A save that was in step before clocks were looked after: the first device to look sends its clock, once.
        onA.follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), a)
        repeat(3) { onB.follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), b); onA.follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), a) }
        assertContentEquals(byteArrayOf(1), server.held.getValue(1).second)
        assertContentEquals(byteArrayOf(2), File(b, "Crystal (USA).rtc").readBytes())
    }

    @Test
    fun `the server is asked once however often a folder is looked at, and a clock is not written under an open emulator`() {
        val a = device(); val b = device()
        put(a, "Crystal (USA).srm", ByteArray(64) { 1 })
        Beside(server, ::romOf).apply { repeat(5) { follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm"), status(GameState.SENT, "Crystal (USA).srm")), a) } }
        assertEquals(1, server.asked)
        put(a, "Crystal (USA).rtc", byteArrayOf(9)); Beside(server, ::romOf).follow(listOf(status(GameState.SENT, "Crystal (USA).srm")), a)
        put(b, "Crystal (USA).srm", ByteArray(64) { 1 })
        var open = true
        val onB = Beside(server, ::romOf, mayWrite = { !open })
        onB.follow(listOf(status(GameState.RECEIVED, "Crystal (USA).srm")), b)
        assertFalse(File(b, "Crystal (USA).rtc").exists())
        // It is put in place on the first look after the emulator has left the screen.
        open = false; onB.follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), b)
        assertTrue(File(b, "Crystal (USA).rtc").isFile)
    }

    @Test
    fun `a clock that was cut off on its way is sent at the next look, also after a restart`() {
        val a = device(); val owed = noted()
        put(a, "Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Crystal (USA).rtc", byteArrayOf(1))
        Beside(server, ::romOf, owed = owed).follow(listOf(status(GameState.SENT, "Crystal (USA).srm")), a)
        // The save goes up again with a newer clock, and the server is lost between the two.
        put(a, "Crystal (USA).rtc", byteArrayOf(2)); server.away = true
        Beside(server, ::romOf, owed = owed).follow(listOf(status(GameState.SENT, "Crystal (USA).srm")), a)
        assertContentEquals(byteArrayOf(1), server.held.getValue(1).second)
        server.away = false
        Beside(server, ::romOf, owed = owed).apply { repeat(3) { follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), a) } }
        assertContentEquals(byteArrayOf(2), server.held.getValue(1).second); assertTrue(owed.paths.isEmpty())
        // Sent, it is not sent again: a clock that only ran on goes with the next save.
        put(a, "Crystal (USA).rtc", byteArrayOf(3)); Beside(server, ::romOf, owed = owed).follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), a)
        assertContentEquals(byteArrayOf(2), server.held.getValue(1).second)
    }

    private fun noted() = object : Beside.Owed { override var paths = emptySet<String>(); override var coming = emptySet<String>() }
    private val gold = RemoteRom(2, "gbc", "Gold (USA)")
    private fun both(id: Long) = listOf(rom, gold).firstOrNull { it.id == id }
    private fun of(one: RemoteRom, state: GameState) = GameStatus("rom:${one.id}", one.nameNoExtension, "gbc", one.nameNoExtension + ".srm", state, "")

    @Test
    fun `two clocks cut off in one look are both sent at the next`() {
        val a = device(); val owed = noted(); for (one in listOf(rom, gold)) { put(a, one.nameNoExtension + ".srm", ByteArray(64) { 1 }); put(a, one.nameNoExtension + ".rtc", byteArrayOf(1)) }
        val all = listOf(rom, gold); Beside(server, ::both, owed = owed).follow(all.map { of(it, GameState.SENT) }, a)
        for (one in all) put(a, one.nameNoExtension + ".rtc", byteArrayOf(2)); server.away = true
        Beside(server, ::both, owed = owed).follow(all.map { of(it, GameState.SENT) }, a); server.away = false
        Beside(server, ::both, owed = owed).follow(all.map { of(it, GameState.IN_SYNC) }, a)
        for (one in all) assertContentEquals(byteArrayOf(2), server.held.getValue(one.id).second, one.nameNoExtension)
        assertTrue(owed.paths.isEmpty())
    }

    @Test
    fun `a clock that could not be fetched or put in place yet comes at a later look, over the old one and after a restart`() {
        val a = device(); put(a, "Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Crystal (USA).rtc", byteArrayOf(2)); Beside(server, ::romOf).follow(listOf(of(rom, GameState.SENT)), a)
        for (trouble in listOf("server away", "emulator open")) {
            val b = device(); val owed = noted(); put(b, "Crystal (USA).srm", ByteArray(64) { 1 }); val clock = put(b, "Crystal (USA).rtc", byteArrayOf(1))
            server.away = trouble == "server away"
            Beside(server, ::romOf, mayWrite = { trouble != "emulator open" }, owed = owed).follow(listOf(of(rom, GameState.RECEIVED)), b); server.away = false
            assertContentEquals(byteArrayOf(1), clock.readBytes(), trouble)
            Beside(server, ::romOf, owed = owed).follow(listOf(of(rom, GameState.IN_SYNC)), b)
            assertContentEquals(byteArrayOf(2), clock.readBytes(), trouble); assertTrue(owed.coming.isEmpty())
        }
    }

    @Test
    fun `a clock still owed is given up when another device's save arrives, and that one's clock comes`() {
        val a = device(); val b = device(); val owed = noted()
        put(a, "Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Crystal (USA).rtc", byteArrayOf(1)); val onA = Beside(server, ::romOf, owed = owed)
        server.away = true; onA.follow(listOf(of(rom, GameState.SENT)), a); server.away = false; assertEquals(setOf("Crystal (USA).srm"), owed.paths)
        put(b, "Crystal (USA).srm", ByteArray(64) { 2 }); put(b, "Crystal (USA).rtc", byteArrayOf(5)); Beside(server, ::romOf).follow(listOf(of(rom, GameState.SENT)), b)
        onA.follow(listOf(of(rom, GameState.RECEIVED)), a)
        assertContentEquals(byteArrayOf(5), File(a, "Crystal (USA).rtc").readBytes()); assertContentEquals(byteArrayOf(5), server.held.getValue(1).second)
        // Another newer save: what the server was seen to hold is asked for again.
        put(b, "Crystal (USA).rtc", byteArrayOf(6)); Beside(server, ::romOf).follow(listOf(of(rom, GameState.SENT)), b)
        onA.follow(listOf(of(rom, GameState.RECEIVED)), a); assertContentEquals(byteArrayOf(6), File(a, "Crystal (USA).rtc").readBytes())
    }

    @Test
    fun `a save that is here without its clock is given it`() {
        val a = device(); val b = device()
        put(a, "Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Crystal (USA).rtc", byteArrayOf(7))
        Beside(server, ::romOf).follow(listOf(status(GameState.SENT, "Crystal (USA).srm")), a)
        put(b, "Crystal (USA).srm", ByteArray(64) { 1 })
        Beside(server, ::romOf).follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), b)
        assertContentEquals(byteArrayOf(7), File(b, "Crystal (USA).rtc").readBytes())
    }

    @Test
    fun `the clock that arrives is the one sent with the save that arrived, not one the server had before`() {
        // A server that hands out exactly the file that is asked for, and keeps the earlier ones.
        val all = mutableListOf<Pair<RemoteSave, ByteArray>>()
        val exact = object : SaveServer {
            override fun currentSaves(): Map<Long, RemoteSave> = all.groupBy { it.first.romId }.mapValues { it.value.last().first }
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
                all += RemoteSave(all.size + 1L, rom.id, RommClient.md5(data), "t", fileName, data.size.toLong(), null) to data
                return UploadResult.Stored(all.size.toLong())
            }
            override fun download(save: RemoteSave): ByteArray = all.first { it.first.id == save.id }.second
        }
        val a = device(); val b = device()
        put(a, "Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Crystal (USA).rtc", byteArrayOf(1)); put(b, "Crystal (USA).srm", ByteArray(64) { 1 })
        val onA = Beside(exact, ::romOf); val onB = Beside(exact, ::romOf)
        onA.follow(listOf(of(rom, GameState.SENT)), a); onB.follow(listOf(of(rom, GameState.RECEIVED)), b)
        assertContentEquals(byteArrayOf(1), File(b, "Crystal (USA).rtc").readBytes())
        put(a, "Crystal (USA).rtc", byteArrayOf(2)); onA.follow(listOf(of(rom, GameState.SENT)), a); onB.follow(listOf(of(rom, GameState.RECEIVED)), b)
        assertContentEquals(byteArrayOf(2), File(b, "Crystal (USA).rtc").readBytes())
    }
}
