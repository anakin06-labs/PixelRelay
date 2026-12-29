package io.github.anakin06labs.pixelrelay.core

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
        /** Takes no save: another device is always a moment earlier. */
        var takesNone = false
        var onPush: () -> Unit = {}
        /** Returns cards of another size than it was given. */
        var larger = false
        /** Every save it ever had, by its number: the earlier ones can be put back. */
        val ever = mutableMapOf<Long, ByteArray>()
        private var nextId = 1L

        override fun current(game: CardGame): ChannelSave? {
            if (!reachable) throw java.io.IOException("could not reach the server")
            return current[game.rom.id]?.first
        }

        override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?): ChannelSave? {
            if (!reachable) throw java.io.IOException("could not reach the server")
            if (takesNone) return null
            onPush()
            if (current[game.rom.id]?.first?.snapshotId != expected?.snapshotId) return null
            val unit = CardBuilder.card(Ps2Card(card).foldersOf(game.saveTarget).associate { it.name to it.files.toMap() })
            val save = ChannelSave("ch${game.rom.id}", nextId++, nextId++, RommClient.md5(unit), "other")
            current[game.rom.id] = save to unit; ever[save.saveId] = unit
            return save
        }

        /** A save another device sent. */
        fun put(game: CardGame, saves: Saves): ChannelSave {
            val unit = CardBuilder.card(saves)
            return ChannelSave("ch${game.rom.id}", nextId++, nextId++, RommClient.md5(unit), "other").also { current[game.rom.id] = it to unit; ever[it.saveId] = unit }
        }
        /** Runs while the server joins a save to a card. */
        var meanwhile: () -> Unit = {}

        override fun unit(save: ChannelSave): ByteArray = ever.getValue(save.saveId)


        override fun merge(save: ChannelSave, card: ByteArray): ByteArray {
            meanwhile()
            val theirs = parse(ever.getValue(save.saveId))
            val target = theirs.keys.first().substringBefore("-X")
            var mine = parse(card).filterKeys { !it.startsWith(target) }
            if (clumsy) mine = mine.mapValues { (_, files) -> files.mapValues { ByteArray(it.value.size) } }
            return CardBuilder.card(mine + theirs).let { if (larger) it + ByteArray(it.size) else it }
        }
    }

    private inner class Device(server: Server, through: CardServer = server) : CardFile {
        var card: ByteArray = CardBuilder.card(emptyMap())
        var modified = 0L
        var running = false
        var undo: ByteArray? = null
        val log = mutableListOf<String>()
        var gameHere = true
        var pausedNow = false
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        val runner = CardSyncRunner(
            ledger,
            listOf(burnout, gta), through, clock = { now }, log = { log += it }, wanted = { it.rom.id != burnout.rom.id || gameHere }, pausedNow = { pausedNow },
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

    /** The device's cards as the app looks at them: two seconds of quiet for a save that is whole, a minute for the rest. */
    private fun Device.look() = CardSyncRunner(ledger, listOf(burnout, gta), server, clock = { now }, soonMillis = 2_000).run(this).associate { it.title to it.state }
    private fun Device.writes(saves: Saves, agoMillis: Long) { save(saves); modified = now - agoMillis }

    @Test
    fun `a save on a card goes up two seconds after it was written while its emulator is open, and a newer one still waits for it to close`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); b.sync()
        a.running = true; a.writes(played(saveOf(burnout, 1)) + saveOf(gta, 2), 1_500)
        assertEquals(GameState.WRITING, a.look()["Burnout"])
        b.save(saveOf(burnout, 1) + played(saveOf(gta, 2))); b.sync()
        now += 700
        val states = a.look()
        assertEquals(GameState.SENT, states["Burnout"])
        // The other game's newer save is not put on the card under the running emulator, however quiet the card is.
        assertEquals(GameState.WAITING_FOR_EMULATOR, states["Vice City"])
        assertContentEquals(saveOf(gta, 2).values.single().getValue("data"), a.on(gta)!!.getValue("data"))
        a.running = false
        assertEquals(GameState.RECEIVED, a.look()["Vice City"])
    }

    @Test
    fun `a save on a card that looks half written is neither sent nor asked about before a quiet minute`() {
        val whole = saveOf(burnout, 1).mapValues { (_, files) -> files + ("more" to ByteArray(3000) { 9 }) }
        a.save(whole); a.sync(); val sent = server.current.getValue(1).first
        val name = whole.keys.single()
        // Between two bursts of writing: the save is away, empty, or without one of its files.
        for (half in listOf(emptyMap(), whole.mapValues { (_, files) -> files.mapValues { ByteArray(it.value.size) } }, mapOf(name to whole.getValue(name) - "more"))) {
            a.writes(half, 5_000)
            assertEquals(GameState.WRITING, a.look()["Burnout"], half.keys.toString()); assertEquals(sent, server.current.getValue(1).first)
        }
        a.writes(played(whole), 2_500)
        assertEquals(GameState.SENT, a.look()["Burnout"])
    }

    @Test
    fun `a second save on a card soon after the first goes in seconds too`() {
        a.save(saveOf(burnout, 1)); a.sync()
        fun playedTo(step: Int, ago: Long) = a.writes(played(saveOf(burnout, 1), step), ago)
        playedTo(1, 3_000); assertEquals(GameState.SENT, a.look()["Burnout"])
        now += 120_000; playedTo(2, 3_000); assertEquals(GameState.SENT, a.look()["Burnout"], "the second save waits")
        now += 10_000; playedTo(3, 1_000); assertEquals(GameState.WRITING, a.look()["Burnout"], "sent while it may still be written")
        a.modified = now - 3_000; assertEquals(GameState.SENT, a.look()["Burnout"])
    }

    @Test
    fun `a card this app has just written is not called still being written because of another save on it that waits for a choice`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        b.save(saveOf(gta, 5)); assertEquals(GameState.CONFLICT, b.sync()["Vice City"])
        b.modified = now
        assertEquals(mapOf("Burnout" to GameState.IN_SYNC, "Vice City" to GameState.CONFLICT), b.look())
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
    fun `the save of a card that was shown is the one sent, whatever the card holds by then`() {
        val first = saveOf(burnout, 1); a.save(first); a.sync(); b.sync()
        a.save(played(first, 1)); a.sync(); val shown = played(first, 2); b.save(shown); assertEquals(GameState.CONFLICT, b.sync()["Burnout"])
        fun data(of: Map<String, Map<String, ByteArray>>) = of.values.single().getValue("data")
        // An older one is on the card again.
        b.save(first); assertEquals(GameState.SENT, b.runner.sendMine("rom:1", b).state)
        assertContentEquals(data(shown), b.on(burnout)!!.getValue("data")); assertEquals(GameState.IN_SYNC, b.sync()["Burnout"]); assertEquals(GameState.RECEIVED, a.sync()["Burnout"]); assertContentEquals(data(shown), a.on(burnout)!!.getValue("data"))
        // One made since the question: it is asked about, and neither sent for the other nor written over.
        a.save(played(shown, 3)); a.sync(); b.save(played(shown, 4)); assertEquals(GameState.CONFLICT, b.sync()["Burnout"]); val since = played(shown, 5); b.save(since)
        // Also when it was kept by a press that found no server.
        server.reachable = false; b.runner.sendMine("rom:1", b); server.reachable = true; assertContentEquals(data(since), b.on(burnout)!!.getValue("data"))
        assertEquals(GameState.CONFLICT, b.runner.sendMine("rom:1", b).state); assertContentEquals(data(since), b.on(burnout)!!.getValue("data")); assertEquals(GameState.IN_SYNC, a.sync()["Burnout"])
        assertEquals(GameState.SENT, b.runner.sendMine("rom:1", b).state); assertEquals(GameState.RECEIVED, a.sync()["Burnout"]); assertContentEquals(data(since), a.on(burnout)!!.getValue("data"))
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
    fun `a save gone from a memory card together with its game stays away, and comes back with it`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        a.save(saveOf(gta, 2)); a.gameHere = false
        repeat(2) { assertEquals(null, a.sync()["Burnout"]) }
        assertEquals(null, a.on(burnout))
        a.gameHere = true
        assertEquals(GameState.RECEIVED, a.sync()["Burnout"]); assertTrue(a.on(burnout) != null)
    }

    @Test
    fun `a save missing from the card is put back, and nothing is asked or deleted`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        val other = a.on(gta)!!.getValue("data")
        a.save(saveOf(gta, 2))
        assertEquals(GameState.RECEIVED, a.sync()["Burnout"])
        assertContentEquals(saveOf(burnout, 1).values.single().getValue("data"), a.on(burnout)!!.getValue("data"))
        assertContentEquals(other, a.on(gta)!!.getValue("data"))
        assertTrue(server.current[1] != null)
        assertEquals(GameState.IN_SYNC, a.sync()["Burnout"])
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

    // ---- PR-CARD-2: as safe as any other save ----

    @Test
    fun `a card that lost every save at once gets them all back`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); a.save(emptyMap())
        assertEquals(setOf(GameState.RECEIVED), a.sync().values.toSet()); assertEquals(2, server.current.size)
        assertContentEquals(data(saveOf(burnout, 1)), a.on(burnout)!!.getValue("data")); assertContentEquals(data(saveOf(gta, 2)), a.on(gta)!!.getValue("data"))
        assertEquals(setOf(GameState.IN_SYNC), a.sync().values.toSet())
    }

    @Test
    fun `a save on a card whose game is not on this device is not shown or kept`() {
        val other = saveOf(CardGame(RemoteRom(9, "ps2", "Other"), "BESLES-99999", 19), 3)
        a.save(other + saveOf(gta, 2)); val runner = { CardSyncRunner(a.ledger, listOf(gta), server, clock = { now }).run(a).map { it.title } }
        assertEquals(listOf("Vice City"), runner()); assertTrue(a.ledger.records().keys.none { "99999" in it }); assertEquals(listOf("Vice City"), runner())
        a.save(played(other) + saveOf(gta, 2)); assertEquals(setOf("Vice City", "SLES-99999"), runner().toSet())
    }

    @Test
    fun `the save a newer one replaces on the card is kept here first`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); b.save(saveOf(gta, 2)); b.sync()
        val before = Ps2Card.blobOf(Ps2Card(b.card).foldersOf(burnout.saveTarget))
        now += 600_000; a.save(played(saveOf(burnout, 1)) + saveOf(gta, 2)); a.sync()
        assertEquals(GameState.RECEIVED, b.sync()["Burnout"])
        assertTrue(b.ledger.knows("rom:1", before)); assertTrue(b.ledger.record("rom:1")!!.versions.size >= 2)
    }

    @Test
    fun `a save missing from the card waits for the server and for the emulator to be closed`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); a.save(saveOf(gta, 2))
        server.reachable = false; assertEquals(GameState.WAITING_FOR_SERVER, a.sync()["Burnout"]); assertEquals(null, a.on(burnout))
        server.reachable = true; a.running = true; assertEquals(GameState.WAITING_FOR_EMULATOR, a.sync()["Burnout"]); assertEquals(null, a.on(burnout))
        a.running = false; assertEquals(GameState.RECEIVED, a.sync()["Burnout"]); assertTrue(a.on(burnout) != null)
    }

    private fun data(saves: Saves) = saves.values.single().getValue("data")

    @Test
    fun `a save on a card that was never sent and goes missing comes back as it was played`() {
        for (moved in listOf(false, true)) {
            val server = Server(); val a = Device(server); val b = Device(server)
            a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
            val mine = played(saveOf(burnout, 1)); server.reachable = false; a.save(mine + saveOf(gta, 2)); a.sync()
            a.save(saveOf(gta, 2)); server.reachable = true
            if (moved) { b.save(saveOf(burnout, 1)); b.sync(); b.save(played(saveOf(burnout, 1), 7)); b.sync() }
            a.running = true
            if (moved) assertEquals(GameState.CONFLICT, a.sync()["Burnout"]) else assertEquals(GameState.WAITING_FOR_EMULATOR, a.sync()["Burnout"])
            a.running = false
            if (moved) assertEquals(GameState.SENT, a.runner.sendMine("rom:1", a).state) else assertEquals(GameState.RECEIVED, a.sync()["Burnout"])
            assertContentEquals(data(mine), a.on(burnout)!!.getValue("data")); assertContentEquals(data(saveOf(gta, 2)), a.on(gta)!!.getValue("data"))
            assertContentEquals(data(mine), data(parse(server.current.getValue(1).second))); assertEquals(GameState.IN_SYNC, a.sync()["Burnout"])
        }
    }

    @Test
    fun `a save gone from the card and from the server is put back from the copy kept here`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        a.save(saveOf(gta, 2)); server.current.remove(1)
        assertEquals(GameState.RECEIVED, a.sync()["Burnout"]); assertContentEquals(data(saveOf(burnout, 1)), a.on(burnout)!!.getValue("data"))
        assertEquals(GameState.IN_SYNC, a.sync()["Burnout"]); assertTrue(server.current[1] != null)
    }

    @Test
    fun `a version of a card's save that only this device has can be restored, and the restore undone`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); b.save(saveOf(burnout, 1)); b.sync()
        val lost = played(saveOf(burnout, 1), 3); val won = played(saveOf(burnout, 1), 7)
        b.save(won); b.sync(); a.save(lost + saveOf(gta, 2)); assertEquals(GameState.CONFLICT, a.sync()["Burnout"])
        assertEquals(GameState.RECEIVED, a.runner.takeServers("rom:1", a).state)
        val record = a.ledger.record("rom:1")!!; val only = record.versions.single { it.serverMd5 == null }.hash
        a.running = true; assertEquals(GameState.FAILED, a.runner.takeKept("rom:1", a, only).state); assertContentEquals(data(won), data(parse(server.current.getValue(1).second)))
        a.running = false; assertEquals(GameState.SENT, a.runner.takeKept("rom:1", a, only).state)
        assertContentEquals(data(lost), a.on(burnout)!!.getValue("data")); assertContentEquals(data(saveOf(gta, 2)), a.on(gta)!!.getValue("data"))
        assertEquals(GameState.RECEIVED, b.sync()["Burnout"]); assertContentEquals(data(lost), b.on(burnout)!!.getValue("data"))
        assertEquals(GameState.SENT, a.runner.takeKept("rom:1", a, record.versions.single { one -> a.ledger.readVersion("rom:1", one.hash).contentEquals(Ps2Card.blobOf(Ps2Card(CardBuilder.card(won)).folders())) }.hash).state)
        assertContentEquals(data(won), a.on(burnout)!!.getValue("data"))
    }

    @Test
    fun `the server's save can be picked over the one on the card also when nothing is in it, and the one that was there can be put back`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); val mine = played(saveOf(burnout, 1), 3)
        // Both changed since they last agreed, and nothing is in the server's.
        val empty = saveOf(burnout, 1).mapValues { (_, files) -> files.mapValues { ByteArray(it.value.size) } }; server.put(burnout, empty); a.save(mine + saveOf(gta, 2)); val before = a.card
        repeat(2) { assertEquals(GameState.CONFLICT, a.sync()["Burnout"]) }; assertContentEquals(before, a.card)
        assertEquals(GameState.RECEIVED, a.runner.takeServers("rom:1", a).state); assertContentEquals(data(empty), a.on(burnout)!!.getValue("data"))
        for ((name, file) in saveOf(gta, 2).values.single()) assertContentEquals(file, a.on(gta)!!.getValue(name))
        // The one it took the place of is kept, whole; nothing more is asked, and nothing goes up.
        val kept = a.ledger.record("rom:1")!!.versions.single { one -> a.ledger.readVersion("rom:1", one.hash).contentEquals(Ps2Card.blobOf(Ps2Card(CardBuilder.card(mine)).folders())) }
        val there = server.current.getValue(1).first; repeat(2) { assertEquals(GameState.IN_SYNC, a.sync()["Burnout"]) }; assertEquals(there, server.current.getValue(1).first)
        assertEquals(GameState.SENT, a.runner.takeKept("rom:1", a, kept.hash).state); assertContentEquals(data(mine), a.on(burnout)!!.getValue("data"))
        for ((name, file) in saveOf(gta, 2).values.single()) assertContentEquals(file, a.on(gta)!!.getValue(name)); assertEquals(GameState.IN_SYNC, a.sync()["Burnout"])
    }

    @Test
    fun `the copy kept of one game's save holds that save whole and nothing of the others`() {
        val card = CardBuilder.card(saveOf(burnout, 1) + saveOf(gta, 2)); val copy = Ps2Card(card).only { it.startsWith(burnout.saveTarget) }
        assertEquals(card.size, copy.size); assertContentEquals(data(saveOf(burnout, 1)), Ps2Card(copy).foldersOf(burnout.saveTarget).single().files.toMap().getValue("data"))
        assertTrue(Ps2Card(copy).foldersOf(gta.saveTarget).single().files.toMap().getValue("data").all { it == 0xFF.toByte() })
    }

    @Test
    fun `nothing is said of a save on a card whose game the server lacks, whether it holds anything or not`() {
        val here = RemoteRom(0, "ps2", "Burnout"); a.save(mapOf(burnout.saveTarget + "-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to ByteArray(4000))))
        fun pass() = CardSyncRunner(a.ledger, listOf(gta), server, clock = { now }, onlyHere = mapOf("SLUS-21242" to here)).run(a).filter { it.title == "Burnout" }
        assertEquals(emptyList(), pass()); a.save(saveOf(burnout, 1)); assertEquals(emptyList(), pass())
    }

    @Test
    fun `a save on a card that lost a part of itself is held`() {
        val whole = saveOf(burnout, 1).mapValues { (_, files) -> files + ("more" to ByteArray(3000) { (it % 97 + 1).toByte() }) }
        a.save(whole + saveOf(gta, 2)); assertEquals(GameState.SENT, a.sync()["Burnout"])
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); assertEquals(GameState.HELD, a.sync()["Burnout"])
        assertEquals(setOf("icon.sys", "data", "more"), parse(server.current.getValue(1).second).values.single().keys)
    }

    @Test
    fun `a save on a card whose game the server lacks is not kept in versions, not listed and not sent, and stays on the card`() {
        val here = RemoteRom(0, "ps2", "Burnout"); val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        fun pass() = CardSyncRunner(ledger, listOf(gta), server, clock = { now }, onlyHere = mapOf("SLUS-21242" to here)).run(a).filter { it.title == "Burnout" }
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); assertEquals(emptyList(), pass())
        val after = played(saveOf(burnout, 1)); a.save(after + saveOf(gta, 2)); assertEquals(emptyList(), pass())
        assertEquals(null, ledger.record("card:SLUS-21242")); assertEquals(setOf(2L), server.current.keys)
        assertContentEquals(data(after), a.on(burnout)!!.getValue("data"))
    }

    private fun blob(saves: Saves, game: CardGame) = Ps2Card.blobOf(Ps2Card(CardBuilder.card(saves)).foldersOf(game.saveTarget))
    private fun dataOn(device: Device, game: CardGame) = device.on(game)!!.getValue("data")

    @Test
    fun `a save on a card is kept here at once, also with the server away and while paused`() {
        a.save(saveOf(burnout, 1)); a.sync(); server.reachable = false
        a.save(played(saveOf(burnout, 1), 1)); assertEquals(GameState.WAITING_FOR_SERVER, a.sync()["Burnout"])
        a.save(played(saveOf(burnout, 1), 2)); assertEquals(GameState.PAUSED, a.sync(paused = true)["Burnout"])
        for (step in 1..2) assertTrue(a.ledger.knows("rom:1", blob(played(saveOf(burnout, 1), step), burnout)), "no copy of version $step")
    }

    @Test
    fun `a card that cannot be read is not replaced, whoever asks for it`() {
        a.save(saveOf(burnout, 1)); a.sync(); val first = server.current.getValue(1).first
        a.save(saveOf(burnout, 77)); assertEquals(GameState.HELD, a.sync()["Burnout"])
        val odd = ByteArray(a.card.size) { (it % 7).toByte() }; a.card = odd
        assertEquals(GameState.FAILED, a.runner.takeServers("rom:1", a).state); assertContentEquals(odd, a.card)
        assertEquals(GameState.FAILED, a.runner.takeVersion("rom:1", a, first).state); assertContentEquals(odd, a.card)
    }

    @Test
    fun `a held save is a conflict once another device has saved, and an approval does not go over what was never shown`() {
        a.save(saveOf(burnout, 1)); a.sync(); b.sync()
        a.save(saveOf(burnout, 77)); assertEquals(GameState.HELD, a.sync()["Burnout"])
        b.save(played(saveOf(burnout, 1), 3)); assertEquals(GameState.SENT, b.sync()["Burnout"])
        // Approved before the next look: the other device's save is shown, not replaced.
        assertEquals(GameState.CONFLICT, a.runner.sendMine("rom:1", a).state)
        assertEquals(GameState.CONFLICT, a.sync()["Burnout"])
        // The same found by the look itself.
        val c = Device(server); c.save(played(saveOf(burnout, 1), 3)); c.sync(); c.save(saveOf(burnout, 55)); assertEquals(GameState.HELD, c.sync()["Burnout"])
        b.save(played(saveOf(burnout, 1), 4)); assertEquals(GameState.SENT, b.sync()["Burnout"])
        assertEquals(GameState.CONFLICT, c.sync()["Burnout"])
        // Shown, and chosen again: now it goes.
        assertEquals(GameState.SENT, c.runner.sendMine("rom:1", c).state)
        assertContentEquals(dataOn(c, burnout), parse(server.current.getValue(1).second).values.single().getValue("data"))
    }

    @Test
    fun `a held save approved with the server away goes when it is back, and is not asked about again`() {
        a.save(saveOf(burnout, 1)); a.sync(); a.save(saveOf(burnout, 77)); assertEquals(GameState.HELD, a.sync()["Burnout"])
        server.reachable = false; a.runner.sendMine("rom:1", a); assertEquals(GameState.WAITING_FOR_SERVER, a.sync()["Burnout"]); server.reachable = true
        assertEquals(GameState.SENT, a.sync()["Burnout"])
    }

    @Test
    fun `Pause in the middle of a look at a memory card stops the rest of it`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); server.onPush = { a.pausedNow = true }; a.sync(); assertEquals(1, server.current.size)
        server.onPush = {}; a.pausedNow = false; a.sync(); assertEquals(2, server.current.size)
        // Nor is a card written once Pause was pressed.
        b.save(emptyMap()); val card = b.card; b.pausedNow = true; b.sync(); assertContentEquals(card, b.card)
        b.pausedNow = false; assertEquals(GameState.RECEIVED, b.sync()["Burnout"])
    }

    @Test
    fun `an old card taken up again gets the later save, and is not asked about`() {
        a.save(saveOf(burnout, 1)); a.sync(); val old = a.card; a.save(played(saveOf(burnout, 1))); a.sync(); val newest = dataOn(a, burnout)
        // The user changed the folder, and the card there is one from before.
        a.ledger.forgetServer(places = true); a.card = old; a.modified = now - 120_000
        assertEquals(GameState.RECEIVED, a.sync()["Burnout"]); assertContentEquals(newest, dataOn(a, burnout))
    }

    @Test
    fun `a card the server returns in another size is refused`() {
        a.save(saveOf(burnout, 1)); a.sync(); b.save(saveOf(gta, 5)); val card = b.card; server.larger = true
        assertEquals(GameState.FAILED, b.sync()["Burnout"]); assertContentEquals(card, b.card)
        server.larger = false; assertEquals(GameState.RECEIVED, b.sync()["Burnout"])
    }

    /** The card with the entry of one save pointing outside it, as a card written half has. */
    private fun damaged(card: ByteArray, game: CardGame): ByteArray {
        val name = (game.saveTarget + "-X").toByteArray(); val out = card.copyOf()
        val at = (0..out.size - name.size).first { i -> name.indices.all { out[i + it] == name[it] } } - 0x40
        java.nio.ByteBuffer.wrap(out).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(at + 0x10, 0x00FFFFF0)
        return out
    }

    @Test
    fun `one damaged save on a card leaves the others syncing, and is itself neither sent nor replaced`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); val theirs = server.current.getValue(2).first
        a.save(played(saveOf(burnout, 1)) + saveOf(gta, 2)); a.card = damaged(a.card, gta); val card = a.card
        val said = a.sync()
        assertEquals(GameState.SENT, said["Burnout"]); assertEquals(GameState.FAILED, said["Vice City"])
        assertContentEquals(card, a.card); assertEquals(theirs, server.current.getValue(2).first)
    }

    @Test
    fun `a server save with nothing in it does not replace a real one, and a real one replaces it`() {
        val none = saveOf(burnout, 1).mapValues { (_, files) -> files.mapValues { (name, data) -> if (name == "data") ByteArray(data.size) else data } }
        a.save(saveOf(burnout, 1)); a.sync(); val card = a.card
        server.put(burnout, none)
        assertEquals(GameState.CONFLICT, a.sync()["Burnout"]); assertEquals(GameState.CONFLICT, a.sync()["Burnout"]); assertContentEquals(card, a.card)
        // On a device that never met the server's, there is nothing to choose.
        b.save(saveOf(burnout, 6)); assertEquals(GameState.SENT, b.sync()["Burnout"])
        // And the other way round: a game only started here takes the server's save.
        val c = Device(server); c.save(none); assertEquals(GameState.RECEIVED, c.sync()["Burnout"]); assertContentEquals(dataOn(b, burnout), dataOn(c, burnout))
    }

    @Test
    fun `of two cards the one that lost every save gets them back, and the other goes on`() {
        val second = Device(server); val one = object : CardFile by a { override val path = "memcards/1.ps2" }; val two = object : CardFile by second { override val path = "memcards/2.ps2" }
        a.save(saveOf(burnout, 1)); second.save(saveOf(gta, 2)); a.runner.run(listOf(one, two))
        a.save(emptyMap()); second.save(played(saveOf(gta, 2)))
        val said = a.runner.run(listOf(one, two)).associate { it.title to it.state }
        assertContentEquals(data(saveOf(burnout, 1)), a.on(burnout)!!.getValue("data")); assertEquals(mapOf("Burnout" to GameState.RECEIVED, "Vice City" to GameState.SENT), said)
        assertEquals(GameState.IN_SYNC, a.runner.run(listOf(one, two)).single { it.title == "Burnout" }.state)
    }

    @Test
    fun `a card changed or opened while the server joins a save to it is not written over`() {
        a.save(saveOf(burnout, 1)); a.sync()
        b.save(saveOf(gta, 5)); server.meanwhile = { b.running = true }; var card = b.card
        assertEquals(GameState.WAITING_FOR_EMULATOR, b.sync()["Burnout"]); assertContentEquals(card, b.card); b.running = false
        server.meanwhile = { b.save(played(saveOf(gta, 5))); b.modified = now - 90_000; card = b.card }
        assertEquals(GameState.WAITING_FOR_EMULATOR, b.sync()["Burnout"]); assertContentEquals(card, b.card)
        server.meanwhile = {}; assertEquals(GameState.RECEIVED, b.sync()["Burnout"])
    }

    @Test
    fun `a newer card save waits on the server for a game that is not here`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); b.sync(); b.save(played(saveOf(burnout, 1)) + saveOf(gta, 2)); b.sync()
        a.gameHere = false; val card = a.card; assertEquals(null, a.sync()["Burnout"]); assertContentEquals(card, a.card)
        a.gameHere = true; assertEquals(GameState.RECEIVED, a.sync()["Burnout"])
    }

    @Test
    fun `a save on a card that went back to an earlier one is held`() {
        a.save(saveOf(burnout, 1)); a.sync(); a.save(played(saveOf(burnout, 1))); assertEquals(GameState.SENT, a.sync()["Burnout"])
        a.save(saveOf(burnout, 1)); assertEquals(GameState.HELD, a.sync()["Burnout"])
    }

    @Test
    fun `a save that vanished from the card a moment ago is not put back while the card may still be in use`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync()
        a.save(saveOf(gta, 2)); a.modified = now - 5_000
        assertEquals(GameState.WRITING, a.sync()["Burnout"]); assertEquals(null, a.on(burnout))
    }

    @Test
    fun `an earlier save is not restored over one that was never sent, and a restore that cannot be sent is undone`() {
        a.save(saveOf(burnout, 1)); a.sync(); val first = server.current.getValue(1)
        a.save(played(saveOf(burnout, 1))); val unsent = a.card
        assertEquals(GameState.FAILED, a.runner.takeVersion("rom:1", a, first.first).state); assertContentEquals(unsent, a.card)
        assertEquals(GameState.SENT, a.sync()["Burnout"]); val sent = a.card
        // The server hands over the earlier save and is lost before the restored one is sent.
        val losing = object : CardServer by server {
            override fun unit(save: ChannelSave) = if (save.snapshotId == first.first.snapshotId) first.second else server.unit(save)
            override fun merge(save: ChannelSave, card: ByteArray) = CardBuilder.card(parse(first.second)).also { server.reachable = false }
        }
        val runner = CardSyncRunner(a.ledger, listOf(burnout, gta), losing, clock = { now })
        assertEquals(GameState.FAILED, runner.takeVersion("rom:1", a, first.first).state); assertContentEquals(sent, a.card)
        server.reachable = true; assertEquals(GameState.IN_SYNC, a.sync()["Burnout"])
    }

    @Test
    fun `a server's card of another size is not put in place of a new card`() {
        a.save(saveOf(burnout, 1)); a.sync(); val unit = server.current.getValue(1)
        val larger = object : CardServer by server { override fun unit(save: ChannelSave) = unit.second + ByteArray(8192) }
        b.card = ByteArray(b.card.size) { 0xFF.toByte() }; b.modified = now - 120_000; val blank = b.card
        val made = object : CardFile by b { override val made = true }
        CardSyncRunner(b.ledger, listOf(burnout), larger, clock = { now }).run(made)
        assertContentEquals(blank, b.card)
    }

    /** One disc, once as .iso and once as .chd: two games with one code. Each device's save goes with the file it has. */
    @Test
    fun `two kinds of file of one disc are two games, and their saves on two devices never meet`() {
        val iso = burnout; val chd = CardGame(RemoteRom(3, "ps2", "Burnout"), burnout.saveTarget, 11)
        class With(val device: Device, val mine: CardGame) {
            val file = gameFile("ps2", "Burnout.any"); val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
            var rom: RemoteRom? = mine.rom; var signature = "sig-${mine.rom.id}"
            fun sync() = CardSyncRunner(ledger, listOf(iso, chd), server, GamesByCode(KnownTies({ signature }) { listOf(file to rom) }, { file }), clock = { now }).run(device).associate { it.key to it.state }
        }
        val one = With(a, iso); val two = With(b, chd)
        a.save(saveOf(burnout, 1)); b.save(saveOf(burnout, 9))
        assertEquals(mapOf("rom:1" to GameState.SENT), one.sync()); assertEquals(mapOf("rom:3" to GameState.SENT), two.sync())
        assertEquals(mapOf("rom:1" to GameState.IN_SYNC), one.sync()); assertEquals(2, server.current.size)
        // The .iso makes way for the .chd on the first device: the save there is still the .iso's, and the .chd's comes in its place.
        now += 600_000; one.rom = chd.rom; one.signature = "sig-3"
        assertEquals(GameState.RECEIVED, one.sync()["rom:3"])
        assertContentEquals(saveOf(burnout, 9).values.single().getValue("data"), a.on(burnout)!!.getValue("data"))
        assertTrue(one.ledger.knows("rom:1", Ps2Card.blobOf(Ps2Card(CardBuilder.card(saveOf(burnout, 1))).foldersOf(burnout.saveTarget))))
        assertContentEquals(saveOf(burnout, 1).values.single().getValue("data"), parse(server.current.getValue(1).second).values.single().getValue("data"))
    }

    @Test
    fun `a save on a card that lost a part of itself is held, and that a part is gone is said`() {
        val whole = saveOf(burnout, 1).mapValues { (_, files) -> files + ("more" to ByteArray(3000) { (it % 97 + 1).toByte() }) }
        a.save(whole + saveOf(gta, 2)); a.sync()
        a.save(saveOf(burnout, 1) + saveOf(gta, 2))
        val said = a.runner.run(a, false).single { it.title == "Burnout" }
        assertEquals(GameState.HELD, said.state); assertTrue("part of the save is no longer there" in said.detail, said.detail)
    }

    @Test
    fun `what was played on a card after a conflict was shown is kept when the server's save is taken`() {
        a.save(saveOf(burnout, 1)); a.sync(); b.save(saveOf(burnout, 1)); b.sync()
        now += 600_000; b.save(played(saveOf(burnout, 1), 7)); b.sync()
        a.save(played(saveOf(burnout, 1), 3)); assertEquals(GameState.CONFLICT, a.sync()["Burnout"])
        // Played on while the question stood, and not looked at since.
        val since = played(saveOf(burnout, 1), 5); a.save(since)
        assertEquals(GameState.RECEIVED, a.runner.takeServers("rom:1", a).state)
        assertTrue(a.ledger.knows("rom:1", Ps2Card.blobOf(Ps2Card(CardBuilder.card(since)).folders())), "what was played last was replaced with no copy kept")
    }

    @Test
    fun `a good card of another size from the server is not put in place of the card here`() {
        a.save(saveOf(burnout, 1)); a.sync(); b.save(saveOf(gta, 5)); val card = b.card
        // As a card with the 16 spare bytes after each page, which some emulators write and others do not.
        val other = object : CardServer by server { override fun merge(save: ChannelSave, card: ByteArray) = CardBuilder.card(parse(server.merge(save, card)), spare = true) }
        val said = CardSyncRunner(b.ledger, listOf(burnout, gta), other, clock = { now }).run(b, false).single { it.title == "Burnout" }
        assertEquals(GameState.FAILED, said.state); assertContentEquals(card, b.card)
    }

    @Test
    fun `a version kept only here is not restored over a save on the card that was never sent`() {
        a.save(saveOf(burnout, 1)); a.sync(); now += 600_000; a.save(played(saveOf(burnout, 1))); a.sync()
        val first = a.ledger.record("rom:1")!!.versions.first().hash
        a.save(played(saveOf(burnout, 1), 5)); val unsent = a.card
        assertEquals(GameState.FAILED, a.runner.takeKept("rom:1", a, first).state); assertContentEquals(unsent, a.card)
    }

    @Test
    fun `a version kept only here is not restored over a save another device has sent since`() {
        a.save(saveOf(burnout, 1)); a.sync(); now += 600_000; a.save(played(saveOf(burnout, 1))); a.sync()
        val first = a.ledger.record("rom:1")!!.versions.first().hash
        b.sync(); now += 600_000; b.save(played(saveOf(burnout, 1), 7)); assertEquals(GameState.SENT, b.sync()["Burnout"])
        val theirs = server.current.getValue(1).second; val card = a.card
        assertEquals(GameState.CONFLICT, a.runner.takeKept("rom:1", a, first).state)
        assertContentEquals(theirs, server.current.getValue(1).second, "the other device's save was replaced on the server unseen"); assertContentEquals(card, a.card)
    }

    // ---- PR-DISKO-1 ----

    @Test
    fun `a look at one game on a memory card sends and fetches that game's save and no other's`() {
        a.save(saveOf(burnout, 1) + saveOf(gta, 2))
        fun one(device: Device, game: CardGame) = CardSyncRunner(device.ledger, listOf(burnout, gta), server, clock = { now }, only = game.rom.id).run(device).associate { it.title to it.state }
        // Only the game asked about is said and sent: the other's save stays on the card, and the server has nothing of it.
        assertEquals(mapOf("Burnout" to GameState.SENT), one(a, burnout))
        assertEquals(setOf(1L), server.current.keys)
        assertContentEquals(saveOf(gta, 2).values.single().getValue("data"), a.on(gta)!!.getValue("data"))
        // On the other device the same: the one game arrives, and nothing else is fetched.
        a.sync()
        assertEquals(mapOf("Vice City" to GameState.RECEIVED), one(b, gta))
        assertEquals(null, b.on(burnout), "another game's save was fetched by a look at one game")
        // The look at everything that follows sees to the rest.
        assertEquals(GameState.RECEIVED, b.sync()["Burnout"])
    }

    @Test
    fun `a card is read again only when it has changed, and always while its time is of the last seconds`() {
        var now = 1_000_000L; var bytes = ByteArray(4) { 1 }; var at = 900_000L; var reads = 0
        val slow = object : CardFile {
            override val path = "/cards/one.ps2"
            override fun stat() = bytes.size.toLong() to at
            override fun read(): ByteArray { reads++; return bytes.copyOf() }
            override fun write(data: ByteArray) { bytes = data.copyOf(); at = now }
            override fun keepUndo(data: ByteArray) = Unit
            override fun emulatorRunning() = false
        }
        val kept = java.util.concurrent.ConcurrentHashMap<String, CardOnce.Kept>(); fun card() = CardOnce(slow, kept) { now }
        assertEquals(1, card().read()[0].toInt()); assertEquals(1, card().read()[0].toInt()); assertEquals(1, reads)
        // What a caller does with it changes nothing for the next.
        card().read()[0] = 9; assertEquals(1, card().read()[0].toInt())
        // Written in this very second, twice, with the one time a card tells: read each time.
        now = 2_000_500; at = 2_000_000; bytes = ByteArray(4) { 2 }; assertEquals(2, card().read()[0].toInt()); bytes = ByteArray(4) { 3 }; assertEquals(3, card().read()[0].toInt())
        now += 10_000; assertEquals(3, card().read()[0].toInt()); val before = reads; card().read(); assertEquals(before, reads)
        // Written by the app: what was kept says nothing any more.
        val mine = card(); mine.read(); mine.write(ByteArray(4) { 5 }); assertEquals(5, mine.read()[0].toInt()); assertEquals(5, card().read()[0].toInt())
    }

    @Test
    fun `a card that is kept takes a small part of its size, and is read back as it was`() {
        // As a card is: most of it never written, some saves on it, and pictures that hardly pack.
        val lots = java.util.Random(7); val card = ByteArray(8 * 1024 * 1024 + 256 * 1024) { 0xFF.toByte() }
        ByteArray(700_000).also(lots::nextBytes).copyInto(card, 500_000)
        val kept = CardOnce.Kept(card.size.toLong() to 1L, card)
        assertTrue(kept.held < 900_000, "${kept.held} bytes are held"); assertTrue(card.contentEquals(kept.bytes())); assertTrue(card.contentEquals(kept.bytes()))
        val none = CardOnce.Kept(0L to 1L, ByteArray(0)); assertEquals(0, none.bytes()!!.size)
    }

    // ---- a write that was not finished as the emulator ended ----

    /** The server's way of putting a save on a card: every other byte of the card stays as it was given. */
    private fun inPlace(server: Server) = object : CardServer by server {
        override fun merge(save: ChannelSave, card: ByteArray): ByteArray {
            val theirs = parse(server.ever.getValue(save.saveId)); val made = CardBuilder.console(parse(card).toSortedMap(reverseOrder()).mapValues { theirs[it.key] ?: it.value }, card.size == 32 * 16 * 528)
            return card.copyOf().also { made.copyInto(it, 0, 0, CardBuilder.NOTE * CardBuilder.block(card)) }
        }
    }
    /** A device whose card is made by the console, with the write of one block left open: the saves on it [were], and are to be [now]. */
    private fun ended(server: Server, were: Saves, now: Saves, spare: Boolean = true, whole: Boolean = true): Device = Device(server, inPlace(server)).also { a ->
        val before = CardBuilder.console(were.toSortedMap(reverseOrder()), spare); val after = CardBuilder.console(now.toSortedMap(reverseOrder()), spare); val size = CardBuilder.block(before)
        val target = (1 until CardBuilder.NOTE).single { b -> (0 until size).any { before[b * size + it] != after[b * size + it] } }
        a.card = CardBuilder.unfinished(before, after, target, whole); a.modified = this.now - 120_000
    }
    private fun data(saves: Saves, game: CardGame) = saves.getValue(game.saveTarget + "-X").getValue("data")

    @Test
    fun `after an emulator ended in the middle of a write, a save put on the card is still there at the console's next start, and so is every other game's`() {
        for (spare in listOf(true, false)) {
            val server = Server(); val were = saveOf(burnout, 1) + saveOf(gta, 2); val played = saveOf(burnout, 1) + played(saveOf(gta, 2))
            val a = ended(server, were, played, spare); val raw = a.card.copyOf()
            // What the console will see is what the app reads: the other game's save as it was last written.
            assertContentEquals(data(played, gta), Ps2Card(Ps2Card.asSeen(raw)).foldersOf(gta.saveTarget).single().files.toMap()["data"]); assertContentEquals(data(were, gta), Ps2Card(raw).foldersOf(gta.saveTarget).single().files.toMap()["data"])
            a.sync(); assertContentEquals(raw, a.card, "the card was written for the note alone"); assertContentEquals(data(played, gta), data(parse(server.current.getValue(2).second), gta))
            server.put(burnout, saveOf(burnout, 9)); a.sync(); a.sync(); assertContentEquals(data(saveOf(burnout, 9), burnout), a.on(burnout)!!["data"], "spare $spare")
            assertContentEquals(raw, a.undo, "the copy to go back to is not the card as it was")
            // The console starts the next game.
            val then = parse(CardBuilder.atNextStart(a.card))
            assertContentEquals(data(saveOf(burnout, 9), burnout), data(then, burnout), "the save that was put there is gone, spare $spare"); assertContentEquals(data(played, gta), data(then, gta), "another game's save went back")
            assertContentEquals(CardBuilder.atNextStart(a.card), a.card, "a note was left open")
        }
    }

    @Test
    fun `a write whose copy was not whole is dropped as the console drops it, and one that only changed times asks nothing and sends nothing`() {
        val server = Server(); val were = saveOf(burnout, 1) + saveOf(gta, 2); val half = ended(server, were, saveOf(burnout, 1) + played(saveOf(gta, 2)), whole = false)
        assertContentEquals(data(were, gta), Ps2Card(Ps2Card.asSeen(half.card)).foldersOf(gta.saveTarget).single().files.toMap()["data"])
        half.sync(); assertContentEquals(data(were, gta), data(parse(server.current.getValue(2).second), gta))
        // Synced, and then a note is found open whose block differs in the time of a folder alone, as on every handheld at the first look after an update.
        val there = Server(); val a = Device(there, inPlace(there)); val card = CardBuilder.console(were.toSortedMap(reverseOrder())); a.card = card; a.modified = now - 120_000; a.sync(); a.sync()
        val name = "data\u0000\u0000\u0000\u0000".toByteArray(); val at = (0 until card.size - 14).first { i -> name.indices.all { card[i + it] == name[it] } } - 0x40
        val timed = card.copyOf().also { it[at + 0x1A] = 44; CardBuilder.codes(it) }; val block = at / CardBuilder.block(card); val sent = there.ever.size
        a.card = CardBuilder.unfinished(card, timed, block); a.modified = now - 110_000; val raw = a.card.copyOf()
        repeat(2) { assertEquals(mapOf("Burnout" to GameState.IN_SYNC, "Vice City" to GameState.IN_SYNC), a.sync()) }; assertEquals(sent, there.ever.size); assertContentEquals(raw, a.card)
        // One with other content is progress like any other.
        a.card = CardBuilder.unfinished(card, CardBuilder.console((saveOf(burnout, 1) + played(saveOf(gta, 2))).toSortedMap(reverseOrder())), (1 until CardBuilder.NOTE).single { b -> val size = CardBuilder.block(card); val after = CardBuilder.console((saveOf(burnout, 1) + played(saveOf(gta, 2))).toSortedMap(reverseOrder())); (0 until size).any { card[b * size + it] != after[b * size + it] } }); a.modified = now - 100_000
        assertEquals(GameState.SENT, a.sync()["Vice City"]); assertEquals(sent + 1, there.ever.size)
    }

    @Test
    fun `a note that cannot be trusted is never carried out, and its card is neither written nor called synced`() {
        val were = (saveOf(burnout, 1) + saveOf(gta, 2)).toSortedMap(reverseOrder()); val after = CardBuilder.console((saveOf(burnout, 1) + played(saveOf(gta, 2))).toSortedMap(reverseOrder())); val card = CardBuilder.console(were)
        fun open(number: Int) = CardBuilder.unfinished(card, after, 1, number = number)
        val size = CardBuilder.block(card); val bad = mapOf(
            "out of the card" to open(5_000), "the first block, which says what the card is" to open(0), "the copy itself" to open(CardBuilder.COPY), "the note itself" to open(CardBuilder.NOTE),
            "its two pages name two blocks" to open(1).also { it[CardBuilder.NOTE * size + 528] = 2; CardBuilder.codes(it, CardBuilder.NOTE..CardBuilder.NOTE) },
            "the second page alone" to open(1).also { it.fill(0xFF.toByte(), CardBuilder.NOTE * size, CardBuilder.NOTE * size + 528) },
            "a copy whose codes are wrong" to open(1).also { it[CardBuilder.COPY * size + 700] = (it[CardBuilder.COPY * size + 700] + 1).toByte() },
            "a note whose codes are wrong" to open(1).also { it[CardBuilder.NOTE * size + 513] = 1 },
        )
        for ((what, raw) in bad) {
            assertFailsWith<IllegalArgumentException>(what) { Ps2Card.asSeen(raw) }
            val server = Server(); val a = Device(server, inPlace(server)); a.card = raw.copyOf(); a.modified = now - 120_000; server.put(burnout, saveOf(burnout, 9))
            assertFailsWith<SavesFolderUnavailable>(what) { a.sync() }; assertContentEquals(raw, a.card, what); assertEquals(1, server.ever.size, what)
        }
        // A card that has no such blocks, or none that lie behind its saves, has no note, whatever stands there.
        for (other in listOf(CardBuilder.card(were), CardBuilder.card(were, spare = true), ByteArray(4_000), open(1).also { java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(0x44, 5) }, card)) kotlin.test.assertSame(other, Ps2Card.asSeen(other))
    }

    @Test
    fun `a choice about a card's save made without the server is kept, carried out later, and asked again when either has changed`() {
        for (mine in listOf(true, false)) for (moved in listOf(false, true)) {
            val server = Server(); val a = Device(server); a.save(saveOf(burnout, 1) + saveOf(gta, 2)); server.put(burnout, saveOf(burnout, 9))
            assertEquals(GameState.CONFLICT, a.sync()["Burnout"]); server.reachable = false; val card = a.card
            assertEquals(GameState.WAITING_FOR_SERVER, (if (mine) a.runner.sendMine("rom:1", a) else a.runner.takeServers("rom:1", a)).state); assertContentEquals(card, a.card)
            a.sync(); if (moved) server.put(burnout, saveOf(burnout, 7)); server.reachable = true
            assertEquals(if (moved) GameState.CONFLICT else if (mine) GameState.SENT else GameState.RECEIVED, a.sync()["Burnout"], "mine $mine, moved $moved")
            fun data(saves: Saves) = saves.getValue("BASLUS-21242-X").getValue("data")
            assertContentEquals(data(saveOf(burnout, if (moved) 7 else if (mine) 1 else 9)), data(parse(server.current.getValue(1).second)))
            assertContentEquals(data(saveOf(burnout, if (moved || mine) 1 else 9)), a.on(burnout)!!.getValue("data")); assertEquals(parse(card).getValue("BASLUS-20552-X").size, a.on(gta)!!.size)
        }
    }

    @Test
    fun `a card's last save that never went up is sent from the copy kept here, without its card, and over no other save`() {
        val server = Server(); val a = Device(server); a.save(saveOf(burnout, 1) + saveOf(gta, 2)); a.sync(); a.sync()
        val before = server.current.getValue(1).first
        // Played with the server away, and the card gone with its emulator after that.
        server.reachable = false; a.save(played(saveOf(burnout, 1)) + saveOf(gta, 2)); a.sync(); assertFailsWith<java.io.IOException> { a.runner.sendOwed("rom:1") }
        server.reachable = true; val card = a.card
        assertTrue(a.runner.sendOwed("rom:1")); assertContentEquals(played(saveOf(burnout, 1)).getValue("BASLUS-21242-X").getValue("data"), parse(server.current.getValue(1).second).getValue("BASLUS-21242-X").getValue("data"))
        assertContentEquals(card, a.card, "the card here was written"); assertTrue(server.current.getValue(1).first.saveId != before.saveId)
        // Once there it is owed no more, and the other game of the card owes nothing.
        assertTrue(!a.runner.sendOwed("rom:1") && !a.runner.sendOwed("rom:2"))
        // Another handheld was faster.
        server.reachable = false; a.save(played(saveOf(burnout, 1), 2) + saveOf(gta, 2)); a.sync(); server.reachable = true; val theirs = server.put(burnout, saveOf(burnout, 9))
        assertTrue(!a.runner.sendOwed("rom:1")); assertEquals(theirs, server.current.getValue(1).first)
    }
}
