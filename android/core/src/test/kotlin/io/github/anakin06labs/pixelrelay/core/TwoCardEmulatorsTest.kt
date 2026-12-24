package io.github.anakin06labs.pixelrelay.core

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Two PS2 emulators on one device, each with a memory card of its own. A save is a game and the place
 * it sits in: the same game on both cards is two saves, with two records here and two histories on the
 * server, and nothing done to one touches the other. Nothing in this is about which emulators they are;
 * they are told apart only by the name their records carry.
 */
class TwoCardEmulatorsTest {
    private val now = 10_000_000L
    private val burnout = CardGame(RemoteRom(1, "ps2", "Burnout"), "BASLUS-21242", 11)

    private fun saveOf(seed: Int): Map<String, Map<String, ByteArray>> =
        mapOf(burnout.saveTarget + "-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to ByteArray(4000) { ((seed * 31 + it * 7) % 251 + 1).toByte() }))

    private fun parse(card: ByteArray) = Ps2Card(card).folders().associate { it.name to it.files.toMap() }

    /** One emulator's line of saves on the server. */
    private inner class Line : CardServer {
        var current: Pair<ChannelSave, ByteArray>? = null
        var pushes = 0
        private var nextId = 1L
        override fun current(game: CardGame) = current?.first
        override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?): ChannelSave? {
            if (current?.first?.snapshotId != expected?.snapshotId) return null
            val unit = CardBuilder.card(parse(card).filterKeys { it.startsWith(game.saveTarget) })
            return ChannelSave("ch", nextId++, nextId++, RommClient.md5(unit), "other").also { current = it to unit; pushes++ }
        }
        override fun unit(save: ChannelSave) = current!!.second
        override fun delete(save: ChannelSave) { current = null }
        override fun merge(save: ChannelSave, card: ByteArray) = CardBuilder.card(parse(card).filterKeys { !it.startsWith(burnout.saveTarget) } + parse(current!!.second))
    }

    /** One emulator's memory card on a device. */
    private inner class Card(override val path: String) : CardFile {
        var bytes: ByteArray = CardBuilder.card(emptyMap())
        override fun stat() = bytes.size.toLong() to now - 120_000
        override fun read() = bytes
        override fun write(data: ByteArray) { bytes = data }
        override fun keepUndo(data: ByteArray) {}
        override fun emulatorRunning() = false
        fun save(seed: Int) { bytes = CardBuilder.card(saveOf(seed)) }
        /** A little further on in the same save, as playing leaves it. */
        fun play() { bytes = CardBuilder.card(parse(bytes).mapValues { (_, files) -> files.mapValues { (name, data) -> if (name == "data") data.copyOf().also { for (i in 0 until 100) it[i] = (it[i] + 1).toByte() } else data } }) }
        fun data(): ByteArray? = parse(bytes).values.firstOrNull()?.getValue("data")
    }

    /** A device with both emulators: one ledger, a card and a runner for each, as the app builds them. */
    private inner class Device(first: Line, second: Line) {
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        val cardOne = Card("/one/memcards/Mcd001.ps2")
        val cardTwo = Card("/two/memcards/Mcd001.ps2")
        val one = CardSyncRunner(ledger, listOf(burnout), first, clock = { now }, keySuffix = "@one")
        val two = CardSyncRunner(ledger, listOf(burnout), second, clock = { now }, keySuffix = "@two")
        fun syncOne() = one.run(cardOne).singleOrNull()?.state
        fun syncTwo() = two.run(cardTwo).singleOrNull()?.state
    }

    private val lineOne = Line()
    private val lineTwo = Line()
    private val device = Device(lineOne, lineTwo)

    @Test
    fun `a save on a memory card whose game is here and not on the server is listed as that game's, and becomes the game's own save once it is there`() {
        val card = Card("/one/memcards/Mcd001.ps2").apply { save(1) }
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        val here = mapOf("SLUS-21242" to RemoteRom(-1, "ps2", "Burnout"), "SLUS-99999" to RemoteRom(-1, "ps2", "Never saved"))
        val status = CardSyncRunner(ledger, emptyList(), lineOne, clock = { now }, keySuffix = "@one", onlyHere = here).run(card).single()
        assertEquals(Triple(GameState.NO_GAME, "Burnout", "ps2"), Triple(status.state, status.title, status.platform))
        assertEquals(0, lineOne.pushes)
        assertEquals(1, ledger.look(status.key)!!.versions.size)
        // Dated by the console, whose clock is Japan's: 16:18:39 there is 07:18:39 UTC.
        assertEquals(java.time.Instant.parse("2026-12-12T07:18:39Z").toEpochMilli(), Ps2Card(card.bytes).folders().single().modifiedAtMillis)
        // The game is on the server now: its save goes after it, as one save and not two.
        assertEquals(listOf(GameState.SENT), device.one.let { CardSyncRunner(ledger, listOf(burnout), lineOne, clock = { now }, keySuffix = "@one").run(card).map { it.state } })
        assertNull(ledger.look(status.key))
    }

    @Test
    fun `the same game on two emulators' cards is two saves, each sent to its own line`() {
        device.cardOne.save(1); device.cardTwo.save(2)
        assertEquals(GameState.SENT, device.syncOne())
        assertEquals(GameState.SENT, device.syncTwo())
        assertNotEquals(device.one.keyFor(burnout), device.two.keyFor(burnout))
        assertNotEquals(lineOne.current!!.first.md5, lineTwo.current!!.first.md5)
        assertEquals(GameState.IN_SYNC, device.syncOne())
        assertEquals(GameState.IN_SYNC, device.syncTwo())
    }

    @Test
    fun `progress in one emulator is sent on its line and leaves the other's save alone`() {
        device.cardOne.save(1); device.cardTwo.save(2); device.syncOne(); device.syncTwo()
        val twoBefore = device.cardTwo.bytes
        device.cardOne.play()
        assertEquals(GameState.SENT, device.syncOne())
        assertEquals(GameState.IN_SYNC, device.syncTwo())
        assertEquals(2, lineOne.pushes)
        assertEquals(1, lineTwo.pushes)
        assertContentEquals(twoBefore, device.cardTwo.bytes)
    }

    @Test
    fun `a save comes down onto the card of the emulator it went up from, and no other`() {
        device.cardOne.save(1); device.syncOne()
        // A second device with both emulators and nothing saved yet.
        val other = Device(lineOne, lineTwo)
        assertEquals(GameState.RECEIVED, other.syncOne())
        assertNull(other.syncTwo())
        assertContentEquals(device.cardOne.data(), other.cardOne.data())
        assertNull(other.cardTwo.data())
    }

    @Test
    fun `a decision about one emulator's save is carried out on that emulator's card`() {
        device.cardOne.save(1); device.cardTwo.save(2); device.syncOne(); device.syncTwo()
        val key = device.two.keyFor(burnout)
        // The card the app is handed for a key is found by the runner whose key it is.
        assertEquals(device.cardTwo.path, device.two.cardOf(key, listOf(device.cardTwo)).path)
        assertEquals(false, device.one.handles(key))
        assertEquals(true, device.two.handles(key))
    }
}
