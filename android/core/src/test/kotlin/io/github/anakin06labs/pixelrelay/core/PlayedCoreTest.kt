package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * RetroArch's saves stay with the core their own game is played with (PR-FIND-3.2 to 3.4, PR-MATCH-1.9). Recorded on a handheld: one game's file was
 * renamed, nothing was played, and forty saves were taken to the folder of a core that another game had once been tried with. Opened under its new
 * name, the game began anew.
 */
class PlayedCoreTest {
    private val roms = listOf("Hero", "Tried", "Quiet", "Calm").mapIndexed { at, name -> RemoteRom(at + 1L, "gba", name) }
    private var now = 1_800_000_000_000L

    private class Server : SaveServer {
        val held = mutableMapOf<Long, Pair<RemoteSave, ByteArray>>(); var next = 1L; var uploads = 0
        fun put(rom: Long, data: ByteArray) = RemoteSave(next++, rom, RommClient.md5(data), "t%06d".format(next), "x.srm", data.size.toLong(), null).also { held[rom] = it to data }
        override fun currentSaves() = held.mapValues { it.value.first }
        override fun upload(rom: RemoteRom, fileName: String, data: ByteArray, core: String?, overwrite: Boolean): UploadResult { uploads++; return UploadResult.Stored(put(rom.id, data).id) }
        override fun download(save: RemoteSave) = held.values.first { it.first.id == save.id }.second
        var from = "gpSP"
        override fun folderOf(save: RemoteSave) = from
    }

    /** A handheld that sorts its saves by core, in a folder of their own or, [beside], with the games. */
    private inner class Handheld(val beside: Boolean) {
        val server = Server(); val saves: File = Files.createTempDirectory("saves").toFile(); val ledger = BackupLedger(Files.createTempDirectory("ledger").toFile(), clock = { now })
        /** RetroArch's list, the newest first: the name a game's file had, and the core. */
        var list = listOf<Pair<String, String>>(); val names = mutableMapOf<Long, String>()
        private fun nameOf(rom: RemoteRom) = names[rom.id] ?: rom.nameNoExtension
        var from by server::from
        /** RetroArch is open. */
        var open = false
        fun file(core: String, name: String) = File(saves, (if (beside) "gba/" else "") + "$core/$name.srm")
        fun put(core: String, name: String, seed: Int, ago: Long = 600_000) = file(core, name).apply { parentFile.mkdirs(); writeBytes(data(seed)); setLastModified(now - ago) }
        fun look(): Map<String, GameStatus> {
            now += 300_000; saves.walkTopDown().filter { it.isFile && it.lastModified() > now }.forEach { it.setLastModified(now - 120_000) }
            val played = list.map { (name, core) -> Played(name, "gba", core, "$name.rom", null, "/games/gba/$name.rom") }
            val places = RetroArchPlaces(saves, played, SaveSorting(byCore = true, byGamesFolder = false, besideGames = beside), roms.map { nameOf(it) to "gba" }, beside = if (beside) { _ -> GameAt("gba", "gba") } else null, files = roms.associate { "/games/gba/${nameOf(it)}.rom" to "gba" })
            return SyncRunner(ledger, roms, server, nameHere = { nameOf(it) }, playsFrom = places, mayWrite = { !open }).run(saves).associateBy { it.title }
        }
        fun all() = saves.walkTopDown().filter { it.isFile }.associate { it.relativeTo(saves).invariantSeparatorsPath.removePrefix("gba/") to (it.lastModified() to it.readBytes().toList()) }
        fun homes() = roms.associate { it.nameNoExtension to ledger.record("rom:${it.id}")?.sourcePath?.removePrefix("gba/") }
        /** Four games saved with mGBA. The list knows two of them: Hero, played last with mGBA and long ago with gpSP, and Tried. */
        fun begin() { list = listOf("Hero" to "mGBA", "Tried" to "mGBA", "Hero" to "gpSP"); for ((at, rom) in roms.withIndex()) put("mGBA", rom.nameNoExtension, at + 3); look(); assertEquals(4, server.uploads) }
    }
    private fun data(seed: Int, more: Int = 0) = ByteArray(2_000) { if (it < 1_900) (it * seed % 250 + 1).toByte() else (more + 1).toByte() }
    private fun each(check: (Handheld) -> Unit) { for (beside in listOf(false, true)) check(Handheld(beside)) }
    private val inMgba = mapOf("Hero" to "mGBA/Hero.srm", "Tried" to "mGBA/Tried.srm", "Quiet" to "mGBA/Quiet.srm", "Calm" to "mGBA/Calm.srm")

    @Test
    fun `a game's file is renamed, and its save lies under the new name with the core it was played with, and no other save moves`() = each { one ->
        // Hero was tried with gpSP long ago, and another game too, the newest line whose file is still here.
        one.begin(); one.list = listOf("Hero" to "mGBA", "Tried" to "gpSP", "Tried" to "mGBA", "Hero" to "gpSP"); one.look(); val was = one.all(); val homes = one.homes()
        one.names[1] = "Hero of old"; repeat(2) { one.look() }
        assertContentEquals(data(3), one.file("mGBA", "Hero of old").takeIf { it.isFile }?.readBytes(), "opened under its new name the game begins anew, beside the games: ${one.beside}")
        assertEquals(homes + ("Hero" to "mGBA/Hero of old.srm"), one.homes()); assertEquals(was, one.all() - "mGBA/Hero of old.srm"); assertEquals(4, one.server.uploads)
        // A newer save of a game the list does not know comes where that game is opened.
        one.server.put(3, data(5, 1)); one.look(); assertContentEquals(data(5, 1), one.file("mGBA", "Quiet").readBytes()); assertFalse(one.file("gpSP", "Quiet").exists())
    }

    @Test
    fun `one try of another core moves the save of that game alone, though its line is the newest`() = each { one ->
        one.begin(); val was = one.all(); one.list = listOf("Tried" to "gpSP") + one.list; repeat(2) { one.look() }
        assertEquals(inMgba + ("Tried" to "gpSP/Tried.srm"), one.homes(), "beside the games: ${one.beside}"); assertEquals(was, one.all() - "gpSP/Tried.srm"); assertContentEquals(data(4), one.file("gpSP", "Tried").readBytes())
        // Played with the first again, it goes on there.
        one.list = listOf("Tried" to "mGBA") + (one.list - ("Tried" to "mGBA")); repeat(2) { one.look() }; assertEquals(inMgba, one.homes()); assertEquals(4, one.server.uploads)
    }

    @Test
    fun `a save that was deleted, alone or with its folder, comes back where it lay, and only a game that never had one here goes by its console's last core`() = each { one ->
        one.begin(); one.list = listOf("Tried" to "gpSP", "Hero" to "mGBA"); one.file("mGBA", "Quiet").delete(); one.look(); assertContentEquals(data(5), one.file("mGBA", "Quiet").takeIf { it.isFile }?.readBytes(), "beside the games: ${one.beside}")
        one.file("mGBA", "Quiet").parentFile.deleteRecursively(); one.look(); assertEquals(mapOf("Hero" to "mGBA/Hero.srm", "Quiet" to "mGBA/Quiet.srm", "Calm" to "mGBA/Calm.srm"), one.homes() - "Tried"); assertContentEquals(data(6), one.file("mGBA", "Calm").readBytes())
        val new = Handheld(one.beside); new.list = one.list; new.server.put(3, data(5)); new.look(); assertEquals("gpSP/Quiet.srm", new.homes()["Quiet"])
    }

    @Test
    fun `on a new handheld the saves that came for a core it never used go to the one its console is played with, before they are opened, and stay there`() = each { one ->
        // They were sent from mGBA's folder, and nothing was played here yet.
        one.from = "mGBA"; for ((at, rom) in roms.withIndex()) one.server.put(rom.id, data(at + 3)); one.look(); assertEquals(inMgba, one.homes(), "beside the games: ${one.beside}")
        one.list = listOf("Hero" to "gpSP"); one.look(); val inGpsp = inMgba.mapValues { it.value.replace("mGBA/", "gpSP/") }
        assertEquals(inGpsp, one.homes(), "beside the games: ${one.beside}"); for ((at, rom) in roms.withIndex()) assertContentEquals(data(at + 3), one.file("gpSP", rom.nameNoExtension).readBytes(), "it begins anew when it is opened")
        // One try of the other core later: that game alone.
        one.list = listOf("Tried" to "mGBA") + one.list; val was = one.all(); repeat(2) { one.look() }; assertEquals(inGpsp + ("Tried" to "mGBA/Tried.srm"), one.homes()); assertEquals(was, one.all()); assertEquals(0, one.server.uploads)
    }

    @Test
    fun `a game opened in another core for the first time has its save there once RetroArch is closed, in silence, though the core made an empty one`() = each { one ->
        for (empty in listOf(ByteArray(2_048), ByteArray(2_048) { -1 }, ByteArray(2_048) { 0x60 })) {
            val here = Handheld(one.beside); here.begin(); val was = here.all(); here.list = listOf("Quiet" to "gpSP") + here.list
            here.put("gpSP", "Quiet", 1).apply { writeBytes(empty); setLastModified(now - 120_000) }; here.open = true; here.look()
            assertContentEquals(empty, here.file("gpSP", "Quiet").readBytes(), "written while RetroArch is open")
            here.open = false; val said = here.look(); here.look()
            assertContentEquals(data(5), here.file("gpSP", "Quiet").readBytes(), "the game begins anew, beside the games: ${one.beside}, the core's file full of ${empty[0]}"); assertFalse(said.values.any { it.needsUser }, "$said")
            assertEquals(inMgba + ("Quiet" to "gpSP/Quiet.srm"), here.homes()); assertEquals(was, here.all() - "gpSP/Quiet.srm"); assertEquals(4, here.server.uploads)
        }
    }

    @Test
    fun `saves that were taken to another core's folder go on where they came from, with nothing asked, sent, written over or deleted`() = each { one ->
        one.begin(); for ((at, name) in listOf("Quiet", "Calm").withIndex()) { one.put("gpSP", name, at + 5, ago = 60_000); one.ledger.edit("rom:${at + 3}") { it.sourcePath = one.file("gpSP", name).relativeTo(one.saves).invariantSeparatorsPath } }
        // After that one of them was brought up to date there, by a save from the other handheld.
        one.server.put(4, data(6, 1)); val old = one.ledger.addVersion("rom:4", data(6)); val new = one.ledger.addVersion("rom:4", data(6, 1)); one.ledger.edit("rom:4") { it.uploadedHash = new; it.syncedMd5 = RommClient.md5(data(6, 1)); it.replacedHash = old }
        one.file("gpSP", "Calm").apply { writeBytes(data(6, 1)); setLastModified(now - 60_000) }
        val was = one.all(); val said = one.look(); one.look()
        assertEquals(inMgba, one.homes(), "beside the games: ${one.beside}"); assertEquals(setOf(GameState.IN_SYNC), said.values.map { it.state }.toSet()); assertEquals(4, one.server.uploads)
        assertEquals(was - "mGBA/Calm.srm", one.all() - "mGBA/Calm.srm"); assertContentEquals(data(6, 1), one.file("mGBA", "Calm").readBytes(), "the older save is played on with")
    }
}
