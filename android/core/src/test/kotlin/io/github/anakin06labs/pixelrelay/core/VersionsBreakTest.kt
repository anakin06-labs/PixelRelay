package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Attempts to break putting an earlier version back. A failing test here is a finding. */
class VersionsBreakTest {
    private var now = 10_000_000L
    private val saves: File = Files.createTempDirectory("saves").toFile()
    private val ledgerDir: File = Files.createTempDirectory("ledger").toFile()
    private val ledger = BackupLedger(ledgerDir, clock = { now })
    private val roms = listOf(RemoteRom(1, "gba", "Game (USA)"))
    private val key = "rom:1"
    private val server = Server()
    private val file = File(saves, "Game (USA).srm")

    private fun v(seed: Int) = ByteArray(4096) { ((seed * 31 + it * 7) % 251 + 1).toByte() }
    private fun played(from: ByteArray, by: Int = 1) = from.copyOf().also { for (i in 0 until 200) it[i] = (it[i] + by).toByte() }
    private fun sha(data: ByteArray) = BackupLedger.sha256(data)
    /** The file as the emulator would leave it: written a while ago, so it counts as quiet. */
    private fun write(data: ByteArray) { file.parentFile.mkdirs(); file.writeBytes(data); quiet() }
    private fun quiet() { file.setLastModified(now - 120_000) }
    private fun runner(mayWrite: Boolean = true) = SyncRunner(ledger, roms, server, mayWrite = { mayWrite })
    private fun pass() = runner().run(saves, paused = false).single().also { quiet() }
    private fun inHistory(data: ByteArray): Boolean =
        ledger.record(key)!!.versions.any { it.hash == sha(data) } &&
            runCatching { ledger.readVersion(key, sha(data)) }.getOrNull()?.contentEquals(data) == true
    private fun assertSettled(status: GameStatus, expected: ByteArray) {
        assertEquals(GameState.IN_SYNC, status.state, status.detail)
        assertContentEquals(expected, file.readBytes())
        val record = ledger.record(key)!!
        assertNull(record.held, "held")
        assertNull(record.conflict, "conflict")
        assertContentEquals(expected, server.current[1]!!.second, "the server's current save")
    }

    /** Sends [count] versions one after another; returns them oldest first. The last is on disk and on the server. */
    private fun history(count: Int): List<ByteArray> {
        val all = mutableListOf(v(1))
        for (i in 1 until count) all += played(all.last(), i)
        for (data in all) { write(data); assertEquals(GameState.SENT, pass().state) }
        return all
    }

    @Test
    fun `clearing old versions never takes one that waits for a decision or was replaced under an open emulator`() {
        fun set(what: String, change: (SaveRecord, String) -> Unit) {
            val one = BackupLedger(Files.createTempDirectory("l").toFile(), clock = { now }); val hash = one.addVersion(key, v(1)); one.edit(key) { change(it, hash) }
            for (seed in 2..20) one.addVersion(key, v(seed))
            assertContentEquals(v(1), one.readVersion(key, hash), "$what was cleared"); assertEquals(FEWEST_VERSIONS, one.record(key)!!.versions.size)
        }
        set("a held save") { record, hash -> record.held = HeldChange(hash, listOf("x"), now) }
        set("a save in a conflict") { record, hash -> record.conflict = Conflict(hash, 1, "m", "x", now) }
        set("a replaced save") { record, hash -> record.replacedHash = hash }
        set("a save waiting to be sent") { record, hash -> record.pending = hash }
        set("the server's save") { record, hash -> record.uploadedHash = hash }
    }

    private class Server : SaveServer {
        val current = mutableMapOf<Long, Pair<RemoteSave, ByteArray>>()
        /** Everything the server ever held, as a real server keeps earlier versions. */
        val everHeld = mutableListOf<ByteArray>()
        var uploads = 0
        var failUploads = false
        var unreachable = false
        private var ids = 100L
        fun other(romId: Long, data: ByteArray) {
            current[romId] = RemoteSave(++ids, romId, RommClient.md5(data), "t$ids", "x.srm", data.size.toLong(), "other") to data
            everHeld += data
        }
        override fun currentSaves(): Map<Long, RemoteSave> {
            if (unreachable) throw java.io.IOException("no route to host")
            return current.mapValues { it.value.first }
        }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult {
            if (failUploads || unreachable) throw java.io.IOException("no route to host")
            uploads++
            current[rom.id] = RemoteSave(++ids, rom.id, RommClient.md5(data), "t$ids", fileName, data.size.toLong(), null) to data
            everHeld += data
            return UploadResult.Stored(ids)
        }
        override fun download(save: RemoteSave): ByteArray = current[save.romId]!!.second
        val pinned = mutableListOf<Long>()
        override fun pin(romId: Long, saveId: Long) { pinned += saveId }
        fun holds(data: ByteArray) = everHeld.any { it.contentEquals(data) }
    }

    // ---- 1 ----

    @Test
    fun `1 a restored version survives an ordinary sync pass`() {
        val (old, new) = history(2)
        val restored = runner().restoreVersion(key, sha(old), saves)
        assertTrue(restored.state == GameState.SENT || restored.state == GameState.IN_SYNC, "restore said ${restored.state}: ${restored.detail}")
        assertContentEquals(old, file.readBytes())
        quiet()
        assertSettled(pass(), old)
        assertSettled(pass(), old)
        assertFalse(new.contentEquals(file.readBytes()))
    }

    // ---- 2 ----

    @Test
    fun `2 the save that was current before a restore is still in history`() {
        val (old, new) = history(2)
        runner().restoreVersion(key, sha(old), saves)
        assertTrue(inHistory(new), "the replaced save is not in history")
        assertTrue(inHistory(old), "the restored save is not in history")
        quiet(); pass()
        assertTrue(inHistory(new), "the replaced save left history after a pass")
    }

    @Test
    fun `2b a current save the app had not yet looked at is kept in history by a restore`() {
        val (old, _) = history(2)
        val unseen = played(v(1), 9)
        write(unseen) // no pass: the ledger has never seen this content
        runner().restoreVersion(key, sha(old), saves)
        assertContentEquals(old, file.readBytes())
        assertTrue(inHistory(unseen), "the unseen current save was lost")
    }

    // ---- 3 ----

    @Test
    fun `3 restoring and then restoring back gives the original bytes and sync leaves them alone`() {
        val (old, new) = history(2)
        runner().restoreVersion(key, sha(old), saves)
        val back = runner().restoreVersion(key, sha(new), saves)
        assertTrue(back.state == GameState.SENT || back.state == GameState.IN_SYNC, "second restore said ${back.state}: ${back.detail}")
        assertContentEquals(new, file.readBytes())
        quiet()
        val uploads = server.uploads
        assertSettled(pass(), new)
        assertSettled(pass(), new)
        assertEquals(uploads, server.uploads, "a pass sent something after the round trip")
        assertTrue(inHistory(old))
    }

    @Test
    fun `3b a round trip with a pass in between gives the original bytes`() {
        val (old, new) = history(2)
        runner().restoreVersion(key, sha(old), saves)
        quiet(); assertSettled(pass(), old)
        runner().restoreVersion(key, sha(new), saves)
        quiet()
        assertSettled(pass(), new)
    }

    // ---- 4 ----

    @Test
    fun `4 with five versions in history restoring the oldest keeps both it and the one replaced`() {
        val all = history(5)
        assertEquals(5, ledger.record(key)!!.versions.size)
        val status = runner().restoreVersion(key, sha(all.first()), saves)
        assertTrue(status.state == GameState.SENT || status.state == GameState.IN_SYNC, "restore said ${status.state}: ${status.detail}")
        assertContentEquals(all.first(), file.readBytes())
        assertTrue(inHistory(all.last()), "the replaced current save is not in history")
        assertTrue(inHistory(all.first()), "the restored save is not in history")
        quiet()
        assertSettled(pass(), all.first())
        assertTrue(inHistory(all.last()), "the replaced current save left history after a pass")
    }

    @Test
    fun `4b with five versions in history and a current save not yet looked at restoring the oldest keeps both`() {
        val all = history(5)
        val unseen = played(all.last(), 7)
        write(unseen) // played on; no pass has seen it yet
        val status = runner().restoreVersion(key, sha(all.first()), saves)
        assertContentEquals(all.first(), file.readBytes())
        assertTrue(inHistory(unseen), "the replaced current save is not in history")
        assertTrue(inHistory(all.first()), "the restored save is not in history right after the restore")
        assertTrue(status.state == GameState.SENT || status.state == GameState.IN_SYNC, "restore said ${status.state}: ${status.detail}")
    }

    @Test
    fun `4d the restore in 4b reports truthfully that the server has the restored save`() {
        val all = history(5)
        write(played(all.last(), 7))
        val status = runner().restoreVersion(key, sha(all.first()), saves)
        assertContentEquals(all.first(), server.current[1]!!.second, "the server's current save")
        assertTrue(status.state == GameState.SENT || status.state == GameState.IN_SYNC, "restore said ${status.state}: ${status.detail}")
        assertEquals(sha(all.first()), ledger.record(key)!!.uploadedHash, "the ledger's record of what the server holds")
    }

    @Test
    fun `4c after the restore in 4b a pass settles and the replaced save is still there`() {
        val all = history(5)
        val unseen = played(all.last(), 7)
        write(unseen)
        runner().restoreVersion(key, sha(all.first()), saves)
        quiet()
        assertSettled(pass(), all.first())
        assertTrue(inHistory(unseen), "the replaced current save is not in history after a pass")
        assertTrue(inHistory(all.first()), "the restored save is not in history after a pass")
    }

    // ---- restores must not use up the server's limited history ----

    @Test
    fun `a restore pins the copy it sends so it takes no place in the server's history`() {
        val all = history(3)
        runner().restoreVersion(key, sha(all.first()), saves)
        assertEquals(listOf(server.current[1]!!.first.id), server.pinned)
    }

    @Test
    fun `ordinary progress is never pinned`() {
        history(3)
        assertTrue(server.pinned.isEmpty())
    }

    @Test
    fun `a restore made offline is pinned once it is finally sent`() {
        val all = history(3)
        server.failUploads = true
        runner().restoreVersion(key, sha(all.first()), saves)
        assertTrue(server.pinned.isEmpty())
        server.failUploads = false
        quiet(); pass()
        assertEquals(listOf(server.current[1]!!.first.id), server.pinned)
    }

    @Test
    fun `a server-only version put back is not pinned because this device never sent it before`() {
        history(2)
        runner().restoreData(key, played(v(1), 40), saves)
        assertTrue(server.pinned.isEmpty())
    }

    // ---- 5 ----

    @Test
    fun `5 a server-only version put back survives a pass and the replaced save stays in history`() {
        val (_, new) = history(2)
        val fromServer = played(v(1), 40)
        assertFalse(ledger.record(key)!!.versions.any { it.hash == sha(fromServer) })
        val status = runner().restoreData(key, fromServer, saves)
        assertTrue(status.state == GameState.SENT || status.state == GameState.IN_SYNC, "restore said ${status.state}: ${status.detail}")
        assertContentEquals(fromServer, file.readBytes())
        assertTrue(inHistory(new), "the replaced save is not in history")
        assertTrue(inHistory(fromServer), "the restored save is not in history")
        quiet()
        assertSettled(pass(), fromServer)
        assertTrue(inHistory(new))
    }

    @Test
    fun `5b a server-only version put back over a full history and an unseen current save loses neither`() {
        val all = history(5)
        val unseen = played(all.last(), 7)
        write(unseen)
        val fromServer = played(v(1), 40)
        val status = runner().restoreData(key, fromServer, saves)
        assertContentEquals(fromServer, file.readBytes())
        assertTrue(inHistory(unseen), "the replaced current save is not in history")
        assertTrue(inHistory(fromServer), "the restored save is not in history")
        assertTrue(status.state == GameState.SENT || status.state == GameState.IN_SYNC, "restore said ${status.state}: ${status.detail}")
        quiet()
        assertSettled(pass(), fromServer)
    }

    @Test
    fun `5c a very different server-only version put back is not held`() {
        history(2)
        val fromServer = v(77) // nothing like the current save: would be "rewritten" if judged
        runner().restoreData(key, fromServer, saves)
        quiet()
        assertSettled(pass(), fromServer)
    }

    // ---- 6 ----

    @Test
    fun `6 a restore while uploads fail is sent on a later pass and not pulled back`() {
        val (old, new) = history(2)
        server.failUploads = true
        val status = runner().restoreVersion(key, sha(old), saves)
        assertContentEquals(old, file.readBytes())
        assertEquals(GameState.WAITING_FOR_SERVER, status.state, status.detail)
        assertContentEquals(new, server.current[1]!!.second)
        server.failUploads = false
        quiet()
        val later = pass()
        assertContentEquals(old, file.readBytes(), "the old save was pulled back")
        assertTrue(later.state == GameState.SENT || later.state == GameState.IN_SYNC, "the later pass said ${later.state}: ${later.detail}")
        assertContentEquals(old, server.current[1]!!.second, "the server's current save")
        assertSettled(pass(), old)
    }

    @Test
    fun `6b a restore while the server is wholly unreachable is sent once it is back`() {
        val (old, _) = history(2)
        server.unreachable = true
        runner().restoreVersion(key, sha(old), saves)
        quiet()
        val offline = pass()
        assertEquals(GameState.WAITING_FOR_SERVER, offline.state, offline.detail)
        assertContentEquals(old, file.readBytes())
        server.unreachable = false
        val later = pass()
        assertContentEquals(old, file.readBytes(), "the old save was pulled back")
        assertTrue(later.state == GameState.SENT || later.state == GameState.IN_SYNC, "the later pass said ${later.state}: ${later.detail}")
        assertContentEquals(old, server.current[1]!!.second, "the server's current save")
    }

    @Test
    fun `6c a server-only version restored while uploads fail is sent on a later pass`() {
        history(2)
        val fromServer = v(77)
        server.failUploads = true
        runner().restoreData(key, fromServer, saves)
        assertContentEquals(fromServer, file.readBytes())
        server.failUploads = false
        quiet()
        val later = pass()
        assertContentEquals(fromServer, file.readBytes())
        assertTrue(later.state == GameState.SENT || later.state == GameState.IN_SYNC, "the later pass said ${later.state}: ${later.detail}")
        assertContentEquals(fromServer, server.current[1]!!.second, "the server's current save")
    }

    // ---- 7 ----

    @Test
    fun `7 a restore while the emulator is open changes nothing and says so`() {
        val (old, new) = history(2)
        val uploads = server.uploads
        val modified = file.lastModified()
        val status = runner(mayWrite = false).restoreVersion(key, sha(old), saves)
        assertEquals(GameState.WAITING_FOR_EMULATOR, status.state)
        assertTrue("emulator" in status.detail.lowercase(), status.detail)
        assertContentEquals(new, file.readBytes())
        assertEquals(modified, file.lastModified())
        assertEquals(uploads, server.uploads)
        assertContentEquals(new, server.current[1]!!.second)
        assertEquals(listOf("Game (USA).srm"), saves.list()!!.toList())
        assertSettled(pass(), new)
    }

    @Test
    fun `7b a server-only restore while the emulator is open changes nothing and says so`() {
        val (_, new) = history(2)
        val uploads = server.uploads
        val status = runner(mayWrite = false).restoreData(key, v(77), saves)
        assertEquals(GameState.WAITING_FOR_EMULATOR, status.state)
        assertContentEquals(new, file.readBytes())
        assertEquals(uploads, server.uploads)
        assertSettled(pass(), new)
    }

    // ---- 8 ----

    @Test
    fun `8 a newer save from another device after a restore is fetched and nothing is lost`() {
        val (old, new) = history(2)
        runner().restoreVersion(key, sha(old), saves)
        quiet()
        val theirs = played(old, 3)
        server.other(1, theirs)
        val status = pass()
        assertTrue(status.state == GameState.RECEIVED || status.state == GameState.CONFLICT, "the pass said ${status.state}: ${status.detail}")
        if (status.state == GameState.RECEIVED) assertContentEquals(theirs, file.readBytes())
        assertTrue(file.readBytes().contentEquals(old) || inHistory(old) || server.holds(old), "the restored save is gone")
        assertTrue(inHistory(old), "the restored save is not in this device's history")
        assertTrue(file.readBytes().contentEquals(theirs) || server.current[1]!!.second.contentEquals(theirs), "the other device's save is gone")
        assertTrue(inHistory(new), "the save from before the restore is gone from history")
    }

    @Test
    fun `8b a newer save from another device after an unsent restore is not silently lost`() {
        val (old, _) = history(2)
        server.failUploads = true
        runner().restoreVersion(key, sha(old), saves)
        server.failUploads = false
        quiet()
        val theirs = played(old, 3)
        server.other(1, theirs)
        val status = pass()
        assertTrue(status.state == GameState.CONFLICT || status.state == GameState.RECEIVED, "the pass said ${status.state}: ${status.detail}")
        assertTrue(file.readBytes().contentEquals(old) || inHistory(old), "the restored save is gone")
        assertTrue(file.readBytes().contentEquals(theirs) || server.current[1]!!.second.contentEquals(theirs), "the other device's save is gone")
    }

    @Test
    fun `8c a restore made after another device uploaded a save this device never saw keeps that save first`() {
        val (old, _) = history(2)
        val theirs = played(old, 3)
        server.other(1, theirs) // no pass here: this device has not seen it
        val status = runner().restoreVersion(key, sha(old), saves)
        // The user asked for the restore, so it goes ahead; but the save it displaces on the server must
        // first be kept on this device too, so it is in the history on both sides.
        assertTrue(
            status.state == GameState.CONFLICT || server.current[1]!!.second.contentEquals(theirs) || inHistory(theirs),
            "the restore said ${status.state} and replaced a save from another device that this device had never seen",
        )
    }

    @Test
    fun `8d in the case of 8c the other device's save is at least still in the server's history`() {
        val (old, _) = history(2)
        val theirs = played(old, 3)
        server.other(1, theirs)
        runner().restoreVersion(key, sha(old), saves)
        assertTrue(server.holds(theirs))
        assertTrue(file.readBytes().contentEquals(old))
    }

    // ---- 9 ----

    @Test
    fun `9 restoring a version the server confirmed before is not held as going backwards`() {
        val all = history(3)
        assertTrue(sha(all.first()) in ledger.record(key)!!.uploadedHashes)
        val status = runner().restoreVersion(key, sha(all.first()), saves)
        assertTrue(status.state == GameState.SENT || status.state == GameState.IN_SYNC, "restore said ${status.state}: ${status.detail}")
        assertNull(ledger.record(key)!!.held)
        quiet()
        assertSettled(pass(), all.first())
    }

    @Test
    fun `9b playing on from a restored version is sent as plain progress`() {
        val all = history(3)
        runner().restoreVersion(key, sha(all.first()), saves)
        quiet(); pass()
        val onward = played(all.first(), 11)
        write(onward)
        assertEquals(GameState.SENT, pass().state)
        assertContentEquals(onward, server.current[1]!!.second)
    }

    @Test
    fun `9c restoring a version that was held and set aside sends it and stops holding it`() {
        val (old, _) = history(2)
        val odd = v(99)
        write(odd)
        assertEquals(GameState.HELD, pass().state)
        assertTrue(ledger.declineHeld(key, ledger.record(key)!!.held!!.hash)) // as an older version of the app recorded it
        write(old); pass() // back on an earlier save; held as going backwards or in sync, either is fine here
        val status = runner().restoreVersion(key, sha(odd), saves)
        assertTrue(status.state == GameState.SENT || status.state == GameState.IN_SYNC, "restore said ${status.state}: ${status.detail}")
        quiet()
        assertSettled(pass(), odd)
    }
}

class PinSaveTest {
    private val calls = mutableListOf<String>()
    private var history = """[{"id":40,"save":{"id":9}},{"id":41,"save":{"id":8}}]"""
    private fun client() = RommClient("http://x", "t", transport = HttpTransport { method, url, _, body ->
        calls += "$method ${url.removePrefix("http://x")} ${body?.toString(Charsets.UTF_8).orEmpty()}".trim()
        val text = when {
            method == "PATCH" -> "{}"
            "/api/saves" in url -> """[{"id":7,"channel_id":"c1"},{"id":8,"channel_id":"c2"}]"""
            else -> history
        }
        HttpResponse(200, text.toByteArray())
    })
    private fun patches() = calls.filter { it.startsWith("PATCH") }
    private fun row(id: Int, hash: String, pinned: Boolean = false) = """{"id":$id,"is_pinned":$pinned,"save":{"id":$id,"content_hash":"$hash"}}"""

    @Test
    fun `pinning a save pins the version that holds it and nothing else`() {
        assertEquals(Pin("c2", 41), client().pinSave(5, 8))
        assertEquals(listOf("""PATCH /api/snapshots/41 {"is_pinned":true}"""), patches())
    }

    @Test
    fun `a save the server does not list is not pinned`() {
        assertNull(client().pinSave(5, 99))
        assertTrue(patches().isEmpty())
    }

    @Test
    fun `a pin is kept while its version is current`() {
        history = "[" + row(9, "a", pinned = true) + "," + row(8, "b") + "]"
        assertEquals(setOf(Pin("c", 9)), client().releasePins(listOf(Pin("c", 9))))
        assertTrue(patches().isEmpty())
    }

    @Test
    fun `a pin is kept while a counted copy of the same content is still there`() {
        history = "[" + row(10, "b") + "," + row(9, "a", pinned = true) + "," + row(8, "a") + "]"
        assertEquals(setOf(Pin("c", 9)), client().releasePins(listOf(Pin("c", 9))))
        assertTrue(patches().isEmpty())
    }

    @Test
    fun `a pin is let go once its version is the only copy and no longer current`() {
        history = "[" + row(10, "b") + "," + row(9, "a", pinned = true) + "," + row(7, "c") + "]"
        assertTrue(client().releasePins(listOf(Pin("c", 9))).isEmpty())
        assertEquals(listOf("""PATCH /api/snapshots/9 {"is_pinned":false}"""), patches())
    }

    @Test
    fun `a pin this app did not make is never touched`() {
        history = "[" + row(10, "b") + "," + row(9, "a", pinned = true) + "," + row(6, "z", pinned = true) + "]"
        client().releasePins(listOf(Pin("c", 9)))
        assertTrue(patches().none { "/6 " in it })
    }
}
