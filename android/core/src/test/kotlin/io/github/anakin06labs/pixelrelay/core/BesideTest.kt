package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A file kept beside a save, such as a Game Boy cartridge's clock (R28). */
class BesideTest {
    private val rom = RemoteRom(1, "gbc", "Crystal (USA)")
    private fun romOf(id: Long) = rom.takeIf { it.id == id }

    private class Server : SaveServer {
        val held = mutableMapOf<Long, Pair<RemoteSave, ByteArray>>()
        var asked = 0
        override fun currentSaves(): Map<Long, RemoteSave> { asked++; return held.mapValues { it.value.first } }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            held[rom.id] = RemoteSave(held.size + 1L, rom.id, RommClient.md5(data), "t", fileName, data.size.toLong(), null) to data
            return UploadResult.Stored(held.getValue(rom.id).first.id)
        }
        override fun download(save: RemoteSave): ByteArray = held.getValue(save.romId).second
        override fun deleteAll(romId: Long) { held.remove(romId) }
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
    fun `a save that is here without its clock is given it`() {
        val a = device(); val b = device()
        put(a, "Crystal (USA).srm", ByteArray(64) { 1 }); put(a, "Crystal (USA).rtc", byteArrayOf(7))
        Beside(server, ::romOf).follow(listOf(status(GameState.SENT, "Crystal (USA).srm")), a)
        put(b, "Crystal (USA).srm", ByteArray(64) { 1 })
        Beside(server, ::romOf).follow(listOf(status(GameState.IN_SYNC, "Crystal (USA).srm")), b)
        assertContentEquals(byteArrayOf(7), File(b, "Crystal (USA).rtc").readBytes())
    }
}
