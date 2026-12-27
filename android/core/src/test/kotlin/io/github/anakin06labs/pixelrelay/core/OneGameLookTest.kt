package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Disko's Sync in a game is for that game only (PR-DISKO-1): a look at one game compares, sends and fetches that game's
 * save and its save states, and passes every other game by. What it passes by is seen to by the next look at everything.
 */
class OneGameLookTest {
    private var now = 10_000_000L
    private val game = RemoteRom(1, "gba", "Game")
    private val other = RemoteRom(2, "gba", "Other")
    private val third = RemoteRom(3, "gba", "Third")
    private val roms = listOf(game, other, third)

    private inner class Server : SaveServer {
        val versions = mutableMapOf<Long, MutableList<Pair<RemoteSave, ByteArray>>>()
        private var nextId = 1L
        override fun currentSaves(): Map<Long, RemoteSave> = versions.mapValues { it.value.last().first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            val save = RemoteSave(nextId++, rom.id, RommClient.md5(data), "t%06d".format(nextId), fileName, data.size.toLong(), null)
            versions.getOrPut(rom.id) { mutableListOf() } += save to data
            return UploadResult.Stored(save.id)
        }
        override fun download(save: RemoteSave) = versions.getValue(save.romId).first { it.first.id == save.id }.second
        override fun folderOf(save: RemoteSave): String? = null
    }

    private inner class Device(val server: Server) {
        val saves: File = Files.createTempDirectory("saves").toFile()
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        fun put(rom: RemoteRom, seed: Int) = File(saves, rom.nameNoExtension + ".srm").apply { writeBytes(ByteArray(600) { (it * seed % 250 + 1).toByte() }); setLastModified(now - 120_000) }
        /** The game is played on: its save changes a little, as a save does. */
        fun play(rom: RemoteRom, step: Int = 1) = File(saves, rom.nameNoExtension + ".srm").apply { writeBytes(readBytes().also { it[0] = (it[0] + step).toByte() }); setLastModified(now - 120_000) }
        fun look(only: Long? = null): Map<String, GameState> {
            now += 300_000
            return SyncRunner(ledger, roms, server, only = only).run(saves).associate { it.title to it.state }
        }
    }

    @Test
    fun `a look at one game sends that game's save and no other's`() {
        val server = Server(); val a = Device(server)
        a.put(game, 3); a.put(other, 5); a.put(third, 7)
        // Only the game asked about is said, and only its save is on the server afterwards.
        assertEquals(mapOf("Game" to GameState.SENT), a.look(only = game.id))
        assertEquals(setOf(game.id), server.versions.keys)
        // Nothing of the other games was recorded as sent: the next look at everything sends them.
        assertNull(a.ledger.look("rom:${other.id}")?.uploadedHash)
        val all = a.look()
        assertEquals(GameState.IN_SYNC, all["Game"]); assertEquals(GameState.SENT, all["Other"]); assertEquals(GameState.SENT, all["Third"])
    }

    @Test
    fun `a look at one game fetches that game's newer save and leaves every other game's as it is`() {
        val server = Server(); val a = Device(server); val b = Device(server)
        a.put(game, 3); a.put(other, 5); a.look()
        b.look()
        // Both games are played on the other device.
        a.play(game); a.play(other); a.look()
        val before = File(b.saves, "Other.srm").readBytes()
        assertEquals(mapOf("Game" to GameState.RECEIVED), b.look(only = game.id))
        assertContentEquals(File(a.saves, "Game.srm").readBytes(), File(b.saves, "Game.srm").readBytes())
        assertContentEquals(before, File(b.saves, "Other.srm").readBytes(), "another game's save was replaced by a look at one game")
        // A save of a game this device has never saved in does not arrive either.
        a.put(third, 13); a.look()
        assertEquals(emptyMap(), b.look(only = game.id).filterKeys { it != "Game" })
        assertFalse(File(b.saves, "Third.srm").exists())
        assertEquals(GameState.RECEIVED, b.look()["Other"])
    }

    @Test
    fun `a look at one game never sends an older save over a newer one, and asks as a look at everything does`() {
        val server = Server(); val a = Device(server); val b = Device(server)
        a.put(game, 3); a.look(); b.look()
        // Both devices change the save before either has seen the other's.
        a.play(game); a.look()
        b.play(game, 2)
        assertEquals(mapOf("Game" to GameState.CONFLICT), b.look(only = game.id))
        assertContentEquals(File(a.saves, "Game.srm").readBytes(), server.versions.getValue(game.id).last().second, "the server's save was replaced without a choice")
    }

    private class States : StateServer {
        val held = mutableMapOf<String, Pair<RemoteState, ByteArray>>()
        private var nextId = 1L
        override fun states() = held.values.map { it.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?): RemoteState {
            val state = RemoteState(held[fileName]?.first?.id ?: nextId++, rom.id, fileName, RommClient.md5(data), 0, data.size.toLong(), core)
            held[fileName] = state to data
            return state
        }
        override fun download(state: RemoteState) = held.getValue(state.fileName).second
    }

    @Test
    fun `a look at one game sends and fetches that game's save states and no other's`() {
        val server = States()
        fun device() = Triple(Files.createTempDirectory("states").toFile(), Files.createTempDirectory("keep").toFile(), StateLedger(Files.createTempDirectory("ledger").toFile().resolve("states.json")))
        val a = device(); val b = device()
        fun look(on: Triple<File, File, StateLedger>, only: Long? = null) = StateSyncRunner(on.third, roms, server, on.second, clock = { now }, only = only).run(on.first).associate { it.title to it.outcome }
        fun put(on: Triple<File, File, StateLedger>, name: String, fill: Int) = File(on.first, name).apply { writeBytes(ByteArray(900) { fill.toByte() }); setLastModified(now - 300_000) }
        put(a, "Game.state", 1); put(a, "Other.state", 2)
        assertEquals(mapOf("Game" to StateOutcome.SENT), look(a, only = game.id))
        assertEquals(setOf("Game.state"), server.held.keys)
        // The rest goes with the next look at everything; a look at one game on the other device fetches that game's alone.
        assertEquals(StateOutcome.SENT, look(a)["Other"])
        assertEquals(mapOf("Other" to StateOutcome.RECEIVED), look(b, only = other.id))
        assertTrue(File(b.first, "Other.state").isFile); assertFalse(File(b.first, "Game.state").exists())
    }
}
