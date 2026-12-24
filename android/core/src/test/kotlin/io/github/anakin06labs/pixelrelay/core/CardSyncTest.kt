package io.github.anakin06labs.pixelrelay.core

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private typealias Saves = Map<String, Map<String, ByteArray>>

/** Two devices sharing games on PS2 memory cards, through one server. */
class CardSyncTest {
    private var now = 10_000_000L
    private val burnout = CardGame(RemoteRom(1, "ps2", "Burnout"), "BASLUS-21242", 11)
    private val gta = CardGame(RemoteRom(2, "ps2", "Vice City"), "BASLUS-20552", 12)

    private fun saveOf(game: CardGame, seed: Int): Saves =
        mapOf(game.saveTarget + "-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to ByteArray(4000) { ((seed * 31 + it * 7) % 251 + 1).toByte() }))

    private fun played(saves: Saves, step: Int = 1): Saves = saves.mapValues { (_, files) ->
        files.mapValues { (name, data) -> if (name == "data") data.copyOf().also { for (i in 0 until 100) it[i] = (it[i] + step).toByte() } else data }
    }

    private fun parse(card: ByteArray): Saves = Ps2Card(card).folders().associate { it.name to it.files.toMap() }

    /** A stand-in server that cuts and joins cards the way the real one does. */
    private inner class Server : CardServer {
        val current = mutableMapOf<Long, Pair<ChannelSave, ByteArray>>()
        var reachable = true
        /** Makes the server return cards that damage another game, to check the client refuses them. */
        var clumsy = false
        private var nextId = 1L

        override fun current(game: CardGame): ChannelSave? {
            check(reachable) { "could not reach the server" }
            return current[game.rom.id]?.first
        }

        override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?): ChannelSave? {
            check(reachable) { "could not reach the server" }
            if (current[game.rom.id]?.first?.snapshotId != expected?.snapshotId) return null
            val unit = CardBuilder.card(parse(card).filterKeys { it.startsWith(game.saveTarget) })
            val save = ChannelSave("ch${game.rom.id}", nextId++, nextId++, RommClient.md5(unit), "other")
            current[game.rom.id] = save to unit
            return save
        }

        override fun unit(save: ChannelSave): ByteArray = current.values.first { it.first.saveId == save.saveId }.second

        override fun delete(save: ChannelSave) { current.entries.removeIf { it.value.first.saveId == save.saveId } }

        override fun merge(save: ChannelSave, card: ByteArray): ByteArray {
            val (_, unit) = current.values.first { it.first.saveId == save.saveId }
            val theirs = parse(unit)
            val target = theirs.keys.first().substringBefore("-X")
            var mine = parse(card).filterKeys { !it.startsWith(target) }
            if (clumsy) mine = mine.mapValues { (_, files) -> files.mapValues { ByteArray(it.value.size) } }
            return CardBuilder.card(mine + theirs)
        }
    }

    private inner class Device(server: Server) : CardFile {
        var card: ByteArray = CardBuilder.card(emptyMap())
        var modified = 0L
        var running = false
        var undo: ByteArray? = null
        val log = mutableListOf<String>()
        var gameHere = true
        val runner = CardSyncRunner(
            BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now }),
            listOf(burnout, gta), server, clock = { now }, log = { log += it }, wanted = { it.rom.id != burnout.rom.id || gameHere },
        )
        override val path = "memcards/mcd001.ps2"
        override fun stat() = card.size.toLong() to modified
        override fun read() = card
        override fun write(data: ByteArray) { card = data; modified = now - 120_000 }
        override fun keepUndo(data: ByteArray) { undo = data }
        override fun emulatorRunning() = running

        fun save(saves: Saves) { card = CardBuilder.card(saves); modified = now - 120_000 }
        fun sync(paused: Boolean = false) = runner.run(this, paused).associate { it.title to it.state }
        fun on(game: CardGame): Map<String, ByteArray>? = parse(card).entries.firstOrNull { it.key.startsWith(game.saveTarget) }?.value
    }

    private val server = Server()
    private val a = Device(server)
    private val b = Device(server)

    @Test
    fun `a game saved on one device arrives on the other's card, and its other games are untouched`() {
        a.save(saveOf(burnout, 1))
        assertEquals(GameState.SENT, a.sync()["Burnout"])
        b.save(saveOf(gta, 5))
        val states = b.sync()
        assertEquals(GameState.RECEIVED, states["Burnout"])
        assertEquals(GameState.SENT, states["Vice City"])
        assertContentEquals(saveOf(burnout, 1).values.single().getValue("data"), b.on(burnout)!!.getValue("data"))
        assertContentEquals(saveOf(gta, 5).values.single().getValue("data"), b.on(gta)!!.getValue("data"))
        assertTrue(b.undo != null)
        assertEquals(GameState.IN_SYNC, b.sync()["Burnout"])
    }

    @Test
    fun `progress goes back and forth, one game at a time`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        b.sync()
        b.save(played(saveOf(burnout, 1)) + saveOf(gta, 2))
        val sent = b.sync()
        assertEquals(GameState.SENT, sent["Burnout"])
        assertEquals(GameState.IN_SYNC, sent["Vice City"])
        assertEquals(GameState.RECEIVED, a.sync()["Burnout"])
        assertContentEquals(b.on(burnout)!!.getValue("data"), a.on(burnout)!!.getValue("data"))
    }

    @Test
    fun `the card is never replaced while the emulator is running`() {
        a.save(saveOf(burnout, 1)); a.sync()
        b.save(saveOf(gta, 5)); b.running = true
        val before = b.card
        assertEquals(GameState.WAITING_FOR_EMULATOR, b.sync()["Burnout"])
        assertContentEquals(before, b.card)
        b.running = false
        assertEquals(GameState.RECEIVED, b.sync()["Burnout"])
    }

    @Test
    fun `a card that is still being written is left alone`() {
        a.save(saveOf(burnout, 1)); a.sync()
        a.save(played(saveOf(burnout, 1))); a.modified = now - 5_000
        assertEquals(GameState.WRITING, a.sync()["Burnout"])
    }

    @Test
    fun `a card the server returns with another game damaged is refused`() {
        a.save(saveOf(burnout, 1)); a.sync()
        b.save(saveOf(gta, 5))
        server.clumsy = true
        val before = b.card
        assertEquals(GameState.FAILED, b.sync()["Burnout"])
        assertContentEquals(before, b.card)
    }

    @Test
    fun `a card that already holds the server's newer save is in step, not a clash`() {
        a.save(saveOf(burnout, 1)); a.sync(); b.sync()
        a.save(played(saveOf(burnout, 1), 1)); a.sync()
        // The newer save was written to B's card, and the app was stopped before that was noted.
        b.save(played(saveOf(burnout, 1), 1))
        assertEquals(GameState.IN_SYNC, b.sync()["Burnout"])
        assertEquals(GameState.IN_SYNC, b.sync()["Burnout"])
    }

    @Test
    fun `both devices changed one game, and neither is lost`() {
        a.save(saveOf(burnout, 1)); a.sync(); b.sync()
        a.save(played(saveOf(burnout, 1), 1)); a.sync()
        b.save(played(saveOf(burnout, 1), 2))
        assertEquals(GameState.CONFLICT, b.sync()["Burnout"])
        assertEquals(GameState.CONFLICT, b.sync()["Burnout"])
        assertEquals(1, b.log.count { "both changed" in it })
        assertEquals(GameState.SENT, b.runner.sendMine("rom:1", b).state)
        assertEquals(GameState.RECEIVED, a.sync()["Burnout"])
    }

    @Test
    fun `a new game started over a save is held, and the server's save can be put back`() {
        a.save(saveOf(burnout, 1)); a.sync()
        a.save(saveOf(burnout, 77))
        assertEquals(GameState.HELD, a.sync()["Burnout"])
        assertEquals(GameState.RECEIVED, a.runner.takeServers("rom:1", a).state)
        assertContentEquals(saveOf(burnout, 1).values.single().getValue("data"), a.on(burnout)!!.getValue("data"))
    }

    @Test
    fun `a PS2 emulator that has no memory card yet gets one with the server's save on it`() {
        a.save(saveOf(burnout, 1)); a.sync()
        var made: ByteArray? = null
        val unmade = object : CardFile {
            override val path = "memcards/Mcd001.ps2"
            override fun stat() = made?.let { it.size.toLong() to now - 120_000 }
            override fun read() = made!!
            override fun write(data: ByteArray) { made = data }
            override fun keepUndo(data: ByteArray) {}
            override fun emulatorRunning() = b.running
        }
        // Nothing for it on the server: no card is made.
        assertTrue(CardSyncRunner(BackupLedger(Files.createTempDirectory("ledger").toFile()), listOf(gta), server, clock = { now }).run(FirstCard(unmade)).isEmpty()); assertEquals(null, made)
        // The emulator may be open: without a card it has no game running.
        b.running = true
        assertEquals(GameState.RECEIVED, b.runner.run(FirstCard(unmade)).single().state)
        assertContentEquals(saveOf(burnout, 1).values.single().getValue("data"), parse(made!!).entries.single().value.getValue("data"))
        assertEquals(GameState.IN_SYNC, b.runner.run(FirstCard(unmade)).single().state)
        // The card is there now, and in use: a newer save waits as on any card.
        a.save(saveOf(burnout, 1).mapValues { (_, files) -> files.mapValues { (_, data) -> data.copyOf().also { it[5] = (it[5] + 1).toByte() } } }); assertEquals(GameState.SENT, a.sync()["Burnout"])
        assertEquals(GameState.WAITING_FOR_EMULATOR, b.runner.run(FirstCard(unmade)).single().state)
    }

    @Test
    fun `a save gone from a memory card together with its game is not asked about, and comes back with it`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        a.save(saveOf(gta, 2)); assertEquals(GameState.GONE, a.sync()["Burnout"])
        a.gameHere = false
        repeat(2) { assertEquals(null, a.sync()["Burnout"]) }
        a.gameHere = true
        assertEquals(GameState.RECEIVED, a.sync()["Burnout"]); assertTrue(a.on(burnout) != null)
        a.sync(); a.save(saveOf(gta, 2)); assertEquals(GameState.GONE, a.sync()["Burnout"])
    }

    @Test
    fun `a save deleted from the card is brought back or deleted everywhere, and nothing else`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        a.save(saveOf(gta, 2))
        assertEquals(GameState.GONE, a.sync()["Burnout"])
        assertEquals(1, a.log.count { "no longer on the memory card" in it })
        assertEquals(GameState.RECEIVED, a.runner.takeServers("rom:1", a).state)
        assertTrue(a.on(burnout) != null)

        a.save(saveOf(gta, 2))
        assertEquals(GameState.GONE, a.sync()["Burnout"])
        assertEquals(GameState.EMPTY, a.runner.deleteEverywhere("rom:1").state)
        assertEquals(null, server.current[1])
        assertEquals(null, a.on(burnout))
        assertEquals(null, a.sync()["Burnout"])
    }

    @Test
    fun `devices that start with the same save agree without sending anything`() {
        a.save(saveOf(burnout, 1)); a.sync()
        b.save(saveOf(burnout, 1))
        assertEquals(GameState.IN_SYNC, b.sync()["Burnout"])
        assertEquals(null, b.undo)
    }

    @Test
    fun `a card nothing has used yet becomes the server's card, and further games are joined onto it`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 5)); a.sync()
        // As the emulator makes a card before anything formats it: all filler.
        b.card = ByteArray(b.card.size) { 0xFF.toByte() }; b.modified = now - 120_000
        val states = b.sync()
        assertEquals(GameState.RECEIVED, states["Burnout"])
        assertEquals(GameState.RECEIVED, states["Vice City"])
        assertTrue(Ps2Card(b.card).formatted)
        assertContentEquals(saveOf(burnout, 1).values.single().getValue("data"), b.on(burnout)!!.getValue("data"))
        assertContentEquals(saveOf(gta, 5).values.single().getValue("data"), b.on(gta)!!.getValue("data"))
        assertEquals(GameState.IN_SYNC, b.sync()["Burnout"])
    }

    @Test
    fun `a card that is neither formatted nor blank is left exactly as it is`() {
        a.save(saveOf(burnout, 1)); a.sync()
        val odd = ByteArray(b.card.size) { (it % 7).toByte() }
        b.card = odd; b.modified = now - 120_000
        assertEquals(GameState.WAITING_FOR_EMULATOR, b.sync()["Burnout"])
        assertContentEquals(odd, b.card)
    }

    @Test
    fun `devices that start with different saves get a conflict, not an overwrite`() {
        a.save(saveOf(burnout, 1)); a.sync()
        b.save(saveOf(burnout, 9))
        assertEquals(GameState.CONFLICT, b.sync()["Burnout"])
        assertContentEquals(saveOf(burnout, 9).values.single().getValue("data"), b.on(burnout)!!.getValue("data"))
    }

    @Test
    fun `away from the server a change waits, and while paused nothing moves`() {
        a.save(saveOf(burnout, 1)); a.sync()
        a.save(played(saveOf(burnout, 1)))
        server.reachable = false
        assertEquals(GameState.WAITING_FOR_SERVER, a.sync()["Burnout"])
        server.reachable = true
        assertEquals(GameState.PAUSED, a.sync(paused = true)["Burnout"])
        assertEquals(GameState.SENT, a.sync()["Burnout"])
    }
}
