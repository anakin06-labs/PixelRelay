package io.github.anakin06labs.pixelrelay.core

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private typealias CardSaves = Map<String, Map<String, ByteArray>>

/** One device with a memory card in each slot, and the settings file that names them. */
class TwoCardsTest {
    private var now = 10_000_000L
    private val burnout = CardGame(RemoteRom(1, "ps2", "Burnout"), "BASLUS-21242", 11)
    private val gta = CardGame(RemoteRom(2, "ps2", "Vice City"), "BASLUS-20552", 12)

    private fun saveOf(game: CardGame, seed: Int): CardSaves =
        mapOf(game.saveTarget + "-X" to mapOf("icon.sys" to ByteArray(600) { 1 }, "data" to ByteArray(4000) { ((seed * 31 + it * 7) % 251 + 1).toByte() }))

    private fun parse(card: ByteArray): CardSaves = Ps2Card(card).folders().associate { it.name to it.files.toMap() }

    private val server = object : CardServer {
        val current = mutableMapOf<Long, Pair<ChannelSave, ByteArray>>()
        private var nextId = 1L

        override fun current(game: CardGame): ChannelSave? = current[game.rom.id]?.first

        override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?): ChannelSave? {
            if (current[game.rom.id]?.first?.snapshotId != expected?.snapshotId) return null
            val unit = CardBuilder.card(parse(card).filterKeys { it.startsWith(game.saveTarget) })
            val save = ChannelSave("ch${game.rom.id}", nextId++, nextId++, RommClient.md5(unit), "other")
            current[game.rom.id] = save to unit
            return save
        }

        override fun unit(save: ChannelSave): ByteArray = current.values.first { it.first.saveId == save.saveId }.second

        override fun merge(save: ChannelSave, card: ByteArray): ByteArray {
            val theirs = parse(current.values.first { it.first.saveId == save.saveId }.second)
            val target = theirs.keys.first().substringBefore("-X")
            return CardBuilder.card(parse(card).filterKeys { !it.startsWith(target) } + theirs)
        }
    }

    private inner class Card(override val path: String) : CardFile {
        var bytes: ByteArray? = CardBuilder.card(emptyMap())
        var modified = 0L
        var writes = 0
        override fun stat() = bytes?.let { it.size.toLong() to modified }
        override fun read() = bytes!!
        override fun write(data: ByteArray) { bytes = data; modified = now - 120_000; writes++ }
        override fun keepUndo(data: ByteArray) {}
        override fun emulatorRunning() = false
        fun save(saves: CardSaves) { bytes = CardBuilder.card(saves); modified = now - 120_000 }
        fun has(game: CardGame) = parse(bytes!!).keys.any { it.startsWith(game.saveTarget) }
    }

    private val one = Card("memcards/mcd001.ps2")
    private val two = Card("memcards/mcd002.ps2")
    private val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
    private val runner = CardSyncRunner(ledger, listOf(burnout, gta), server, clock = { now })

    private fun sync() = runner.run(listOf(one, two)).associateBy { it.title }

    @Test
    fun `a game on the second card is synced from the second card`() {
        one.save(saveOf(burnout, 1))
        two.save(saveOf(gta, 2))
        val states = sync()
        assertEquals(GameState.SENT, states.getValue("Burnout").state)
        assertEquals(GameState.SENT, states.getValue("Vice City").state)
        assertEquals("memcards/mcd002.ps2", states.getValue("Vice City").path)
        assertEquals("memcards/mcd001.ps2", states.getValue("Burnout").path)
        // What the server holds for each game came from the right card.
        assertContentEquals(saveOf(gta, 2).values.single().getValue("data"), parse(server.unit(server.current(gta)!!)).values.single().getValue("data"))
        assertEquals(GameState.IN_SYNC, sync().getValue("Vice City").state)
    }

    @Test
    fun `a newer save arrives on the card its game is on, and the other card is not written`() {
        one.save(saveOf(burnout, 1))
        two.save(saveOf(gta, 2))
        sync()
        // Another device sends a newer Vice City.
        server.push(gta, CardBuilder.card(saveOf(gta, 9)), server.current(gta))
        assertEquals(GameState.RECEIVED, sync().getValue("Vice City").state)
        assertContentEquals(saveOf(gta, 9).values.single().getValue("data"), parse(two.bytes!!).values.single().getValue("data"))
        assertEquals(0, one.writes)
        assertEquals(1, two.writes)
        assertTrue(one.has(burnout) && !one.has(gta))
    }

    @Test
    fun `a save for a game on neither card goes to the first card`() {
        server.push(gta, CardBuilder.card(saveOf(gta, 4)), null)
        one.save(saveOf(burnout, 1))
        two.save(emptyMap())
        assertEquals(GameState.RECEIVED, sync().getValue("Vice City").state)
        assertTrue(one.has(gta))
        assertEquals(0, two.writes)
    }

    @Test
    fun `a game moved to the other card is not reported gone`() {
        one.save(saveOf(burnout, 1) + saveOf(gta, 2))
        two.save(emptyMap())
        sync()
        one.save(saveOf(burnout, 1))
        two.save(saveOf(gta, 2))
        val status = sync().getValue("Vice City")
        assertEquals(GameState.IN_SYNC, status.state)
        assertEquals("memcards/mcd002.ps2", status.path)
    }

    @Test
    fun `a game on both cards is followed where it was before, and the other copy is mentioned`() {
        one.save(saveOf(gta, 2))
        two.save(emptyMap())
        sync()
        two.save(saveOf(gta, 7))
        val status = sync().getValue("Vice City")
        assertEquals(GameState.IN_SYNC, status.state)
        assertEquals("memcards/mcd001.ps2", status.path)
        assertTrue("mcd002.ps2" in status.detail)
        assertEquals(one, runner.cardOf("rom:2", listOf(one, two)))
    }

    @Test
    fun `a second card that is not there does not stop the first`() {
        one.save(saveOf(burnout, 1))
        two.bytes = null
        assertEquals(GameState.SENT, sync().getValue("Burnout").state)
    }

    @Test
    fun `the cards in the slots are read from the emulator's settings`() {
        val files = listOf(
            "/sd/Android/data/x/files/PCSX2-Android.ini",
            "/sd/Android/data/x/files/memcard-backups/mcd001.ps2",
            "/sd/Android/data/x/files/memcards/mcd001.ps2",
            "/sd/Android/data/x/files/memcards/mcd002.ps2",
            "/sd/Android/data/x/files/memcards/Spare.ps2",
        )
        val ini = "[Folders]\nMemoryCards = memcards\n\n[MemoryCards]\nSlot1_Enable = true\nSlot1_Filename = Spare.ps2\nSlot2_Enable = true\nSlot2_Filename = mcd002.ps2\nMultitap1_Slot2_Enable = false\n"
        assertEquals(listOf("/sd/Android/data/x/files/memcards/Spare.ps2", "/sd/Android/data/x/files/memcards/mcd002.ps2"), CardSlots.pick(files, ini))
        // Slot 2 switched off: one card.
        assertEquals(listOf("/sd/Android/data/x/files/memcards/Spare.ps2"), CardSlots.pick(files, ini.replace("Slot2_Enable = true", "Slot2_Enable = false")))
        // No settings: the usual names, never the backups folder.
        assertEquals(listOf("/sd/Android/data/x/files/memcards/mcd001.ps2", "/sd/Android/data/x/files/memcards/mcd002.ps2"), CardSlots.pick(files, null))
        assertEquals(emptyList(), CardSlots.pick(listOf("/sd/a.ini"), null))
        assertNull(CardSlots.value(ini, "MemoryCards", "Slot3_Filename"))
    }
}

/** The user's own word on which game a file belongs to. */
class ByHandTest {
    @Test
    fun `a game file tied by hand stays tied, and one said to be none is left untied`() {
        val local = listOf(LocalGame("gba", "Zelda.gba", "/r/gba/Zelda.gba", 10), LocalGame("gba", "Hack.gba", "/r/gba/Hack.gba", 11))
        val remote = listOf(RemoteRom(1, "gba", "Zelda", "Zelda.gba"), RemoteRom(2, "gba", "Zelda DX", "Zelda DX.gba"), RemoteRom(3, "gba", "Hack", "Hack.gba"))
        val built = LibraryBuilder.build(local, remote, kept = { if (it.stem == "Zelda") 2L else LinkLedger.NONE })
        assertEquals(2L, built.first { it.local?.stem == "Zelda" }.rom?.id)
        assertNull(built.first { it.local?.stem == "Hack" }.rom)
        // The games nothing here is tied to are still listed as on the server only.
        assertEquals(setOf(1L, 3L), built.filter { !it.here }.mapNotNull { it.rom?.id }.toSet())
    }
}

/** A device that arrives with the same save the server has, and then plays on. */
class JoinedWithSameSaveTest {
    @Test
    fun `a device whose save already matched the server's can still send its next change`() {
        val root = Files.createTempDirectory("saves").toFile()
        val file = java.io.File(root, "mGBA/Game.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(4096) { (it % 200 + 1).toByte() }) }
        val rom = RemoteRom(7, "gba", "Game")
        // A stand-in for the server's rule: a change is refused from a device it has no note of having the current save.
        val server = object : SaveServer {
            var current: RemoteSave? = RemoteSave(1, 7, RommClient.md5(file.readBytes()), "t", "Game.srm", 4096, "other")
            val knows = mutableSetOf<Long>()
            var told = 0
            override fun currentSaves() = listOfNotNull(current).associateBy { it.romId }
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
                val had = current
                if (had != null && had.id !in knows && !overwrite) return UploadResult.Conflict("Slot has a newer save since your last sync")
                val stored = RemoteSave((had?.id ?: 0) + 1, rom.id, RommClient.md5(data), "t", fileName, data.size.toLong(), "me")
                current = stored; knows += stored.id
                return UploadResult.Stored(stored.id)
            }
            override fun download(save: RemoteSave) = error("nothing should be fetched")
            override fun deleteAll(romId: Long) {}
            override fun holds(save: RemoteSave) { knows += save.id; told++ }
        }
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
        fun pass() = SyncRunner(ledger, listOf(rom), server).run(root).single()
        assertEquals(GameState.IN_SYNC, pass().state)
        assertEquals(1, server.told)
        file.writeBytes(file.readBytes().also { it[100] = 9 })
        assertEquals(GameState.SENT, pass().state)
        // A device already stuck from before the fix: the server forgets, the send is refused, the device says so and tries again.
        server.knows.clear()
        file.writeBytes(file.readBytes().also { it[101] = 9 })
        assertEquals(GameState.SENT, pass().state)
        assertEquals(2, server.told)
    }
}

/** Which saves are brought to a device that has never saved in their game. */
class ArrivingSavesTest {
    private val wantedRom = RemoteRom(1, "gba", "Here Game")
    private val otherRom = RemoteRom(2, "gba", "Elsewhere Game")

    private fun server(vararg roms: RemoteRom) = object : SaveServer {
        val fetched = mutableListOf<Long>()
        override fun currentSaves() = roms.associate { it.id to RemoteSave(it.id * 10, it.id, RommClient.md5(byteArrayOf(1, 2, 3, 4)), "t", "${it.nameNoExtension}.srm", 4, "other") }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult = error("nothing should be sent")
        override fun download(save: RemoteSave): ByteArray { fetched += save.romId; return byteArrayOf(1, 2, 3, 4) }
        override fun deleteAll(romId: Long) {}
    }

    @Test
    fun `a save arrives only for a game whose file is on this device`() {
        val root = Files.createTempDirectory("saves").toFile()
        java.io.File(root, "Seed.srm").writeBytes(ByteArray(64) { 7 })
        val server = server(wantedRom, otherRom)
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
        val statuses = SyncRunner(ledger, listOf(wantedRom, otherRom), server, wanted = { it.id == 1L }).run(root)
        assertEquals(listOf(1L), server.fetched)
        assertTrue(java.io.File(root, "Here Game.srm").isFile)
        assertTrue(!java.io.File(root, "Elsewhere Game.srm").exists())
        // The one left on the server is not listed as anything: nothing is wrong and nothing is waiting on the user.
        assertTrue(statuses.none { it.title == "Elsewhere Game" })
        // Once its game is here, the next pass brings it.
        SyncRunner(ledger, listOf(wantedRom, otherRom), server).run(root)
        assertTrue(java.io.File(root, "Elsewhere Game.srm").isFile)
    }

    @Test
    fun `an empty saves folder takes arriving saves when the emulator's own settings say how it is laid out`() {
        val root = Files.createTempDirectory("saves").toFile()
        val server = server(wantedRom)
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
        // Nothing to go by: the save waits.
        assertEquals(GameState.WAITING_FOR_EMULATOR, SyncRunner(ledger, listOf(wantedRom), server).run(root).single().state)
        assertTrue(server.fetched.isEmpty())
        // The settings say every save goes in the one folder: it is put there.
        assertEquals(GameState.RECEIVED, SyncRunner(ledger, listOf(wantedRom), server, emptyLayout = SaveLayout.FLAT).run(root).single().state)
        assertTrue(java.io.File(root, "Here Game.srm").isFile)
    }
}

/** The same game saved by two emulators on one device. */
class TwoEmulatorsTest {
    @Test
    fun `each emulator's pass sees only its own records, and neither calls the other's save gone`() {
        val rom = RemoteRom(5, "gba", "Shared Game")
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
        val sent = mutableListOf<String>()
        fun server(line: String) = object : SaveServer {
            val held = mutableMapOf<Long, RemoteSave>()
            override fun currentSaves() = held.toMap()
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
                sent += "$line:$fileName"
                held[rom.id] = RemoteSave(held.size + 1L, rom.id, RommClient.md5(data), "t", fileName, data.size.toLong(), "me")
                return UploadResult.Stored(held.getValue(rom.id).id)
            }
            override fun download(save: RemoteSave): ByteArray = error("nothing should be fetched")
            override fun deleteAll(romId: Long) {}
        }
        val retroArch = Files.createTempDirectory("saves").toFile().also { java.io.File(it, "mGBA/Shared Game.srm").apply { parentFile.mkdirs(); writeBytes(ByteArray(200) { 1 }) } }
        val other = Files.createTempDirectory("staging").toFile().also { java.io.File(it, "Shared Game.prsave").writeBytes(ByteArray(300) { 2 }) }
        val first = server("retroarch"); val second = server("other")
        fun passes() = SyncRunner(ledger, listOf(rom), first).run(retroArch) + SyncRunner(ledger, listOf(rom), second, emptyLayout = SaveLayout.FLAT, keyPrefix = "other:").run(other)
        assertEquals(listOf(GameState.SENT, GameState.SENT), passes().map { it.state })
        assertEquals(listOf("rom:5", "other:5"), passes().map { it.key })
        assertEquals(listOf(GameState.IN_SYNC, GameState.IN_SYNC), passes().map { it.state })
        assertEquals(listOf("retroarch:Shared Game.srm", "other:Shared Game.prsave"), sent)
        // Each keeps its own versions, of its own save only.
        assertEquals(1, ledger.record("rom:5")!!.versions.size)
        assertEquals(1, ledger.record("other:5")!!.versions.size)
    }

    @Test
    fun `two emulators' saves of one name, for a game not on the server, keep apart`() {
        val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), quietMillis = 0)
        val server = object : SaveServer {
            override fun currentSaves() = emptyMap<Long, RemoteSave>()
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult = error("nothing should be sent")
            override fun download(save: RemoteSave): ByteArray = error("nothing should be fetched")
            override fun deleteAll(romId: Long) {}
        }
        val one = Files.createTempDirectory("one").toFile().also { java.io.File(it, "Some Game.psp").writeBytes(ByteArray(300) { 1 }) }
        val two = Files.createTempDirectory("two").toFile().also { java.io.File(it, "Some Game.psp").writeBytes(ByteArray(300) { 2 }) }
        fun passes() = SyncRunner(ledger, emptyList(), server, emptyLayout = SaveLayout.FLAT, keyPrefix = "one:").run(one) +
            SyncRunner(ledger, emptyList(), server, emptyLayout = SaveLayout.FLAT, keyPrefix = "two:").run(two)
        assertEquals(listOf("one:Some Game.psp", "two:Some Game.psp"), passes().map { it.key })
        passes()
        assertEquals(1, ledger.record("one:Some Game.psp")!!.versions.size)
        assertEquals(1, ledger.record("two:Some Game.psp")!!.versions.size)
        // The game turns up on the server: each save's history goes to its own emulator's record of the game.
        val rom = RemoteRom(9, "psp", "Some Game")
        val held = mutableMapOf<String, MutableMap<Long, RemoteSave>>()
        fun line(name: String) = object : SaveServer {
            val mine = held.getOrPut(name) { mutableMapOf() }
            override fun currentSaves() = mine.toMap()
            override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
                mine[rom.id] = RemoteSave(1, rom.id, RommClient.md5(data), "t", fileName, data.size.toLong(), "me"); return UploadResult.Stored(1)
            }
            override fun download(save: RemoteSave): ByteArray = error("nothing should be fetched")
            override fun deleteAll(romId: Long) {}
        }
        val after = SyncRunner(ledger, listOf(rom), line("one"), emptyLayout = SaveLayout.FLAT, keyPrefix = "one:").run(one) +
            SyncRunner(ledger, listOf(rom), line("two"), emptyLayout = SaveLayout.FLAT, keyPrefix = "two:").run(two)
        assertEquals(listOf("one:9", "two:9"), after.map { it.key })
        assertEquals(1, ledger.record("one:9")!!.versions.size)
        assertEquals(1, ledger.record("two:9")!!.versions.size)
    }
}
