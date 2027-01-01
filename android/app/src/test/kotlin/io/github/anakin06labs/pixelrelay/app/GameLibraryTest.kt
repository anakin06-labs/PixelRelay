package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.LibraryGame
import io.github.anakin06labs.pixelrelay.core.LocalGame
import io.github.anakin06labs.pixelrelay.core.RemoteFile
import io.github.anakin06labs.pixelrelay.core.RemoteRom
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Set up game library (PR-SETUP-3, PR-PROJECT-2.2): what goes with the helper, and a folder whose console is not known. The talk with the helper is HelperTalkTest. Every name in here is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameLibraryTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private fun source(name: String) = File("src/main/kotlin/io/github/anakin06labs/pixelrelay/app/$name").readText().replace("\r\n", "\n")
    private fun part(file: String, signature: String) = source(file).substringAfter(signature).substringBefore("\n}\n")

    private val card = "/storage/1A2B-3C4D/ROMs"
    private fun here(system: String, file: String, bytes: Long = 1L shl 20) = LibraryGame(system, file.substringBeforeLast('.'), LocalGame(system, file, "$card/$system/$file", bytes), null)
    private fun both(system: String, file: String) = LibraryGame(system, file.substringBeforeLast('.'), LocalGame(system, file, "$card/$system/$file", 1L shl 20), RemoteRom(file.hashCode().toLong(), system, file.substringBeforeLast('.'), file, 1L shl 20))
    private fun there(platform: String, file: String, bytes: Long = 1L shl 20, single: Boolean = true) =
        LibraryGame(io.github.anakin06labs.pixelrelay.core.Systems.canon(platform), file.substringBeforeLast('.'), null, RemoteRom(file.hashCode().toLong(), platform, file.substringBeforeLast('.'), file, bytes, singleFile = single))

    // ---- PR-SETUP-3.8: what goes with the helper ----

    @Test
    fun `every game missing on either side can be copied, whatever its console, and a game that is several files here stays`() {
        val disc = LibraryGame("psx", "Disc Game (USA)", LocalGame("psx", "Disc Game (USA).cue", "$card/psx/Disc Game (USA).cue", 700, singleFile = false, members = listOf("Disc Game (USA).bin")), null)
        val games = listOf(here("gba", "Mine (USA) [!].gba", 40), here("nds", "Über Spiel.nds", 77), both("gba", "On Both.gba"), disc, there("snes", "Só Lá.sfc", 8), there("gc", "Cube.rvz", 9), there("psx", "Two Discs", 900, single = false))
        val content = GamePackage.build(games, console = { if (it == "nds") "nintendo-ds" else it }, parts = { listOf(RemoteFile(1, "a.chd", "", 500), RemoteFile(2, "b.chd", "", 400)) })
        assertEquals(listOf("$card/gba/Mine (USA) [!].gba" to "gba", "$card/nds/Über Spiel.nds" to "nintendo-ds"), content.upload.map { it.path to it.console })
        assertEquals(listOf("Cube.rvz" to 0, "Two Discs" to 2, "Só Lá.sfc" to 0), content.download.map { it.rom.fileName to it.parts.size })
        assertEquals(117L, content.upBytes); assertEquals(917L, content.downBytes)
    }

    // ---- PR-SETUP-3.9: counting what arrives ----

    // ---- PR-SETUP-3.8, PR-SETUP-3.9: the helper's page while games move ----

    // ---- PR-PROJECT-2.2: a folder whose console is not known ----

    @Test
    fun `the bar of a console counts the games that are whole and the bytes of the one on its way`() {
        fun tile(vararg transfers: Transfer): LibraryTiles.Tile {
            val games = listOf(there("gba", "One.gba"), there("gba", "Two.gba"), there("gba", "Three.gba")).take(transfers.size)
            val named = transfers.zip(games).map { (one, game) -> one.copy(key = game.key) }
            return LibraryTiles.tiles(games, LibraryTiles.going(games.associateBy { it.key }, named, emptySet()), MoveState()).single()
        }
        val half = Transfer("", "", 50, 100); val whole = Transfer("", "", 100, 100, done = true); val waits = Transfer("", "", 0, 100)
        assertEquals(0.5f, tile(half).share); assertEquals("0 of 1 games", tile(half).line)
        assertEquals(0.5f, tile(whole, half, waits).share, 0.006f); assertEquals(1, tile(whole, half, waits).arrived)
        assertEquals(0f, tile(waits).share); assertEquals("Waiting", tile(waits).line)
        // One whose size the server does not say counts once it is whole, and more bytes than were said fill no more than its part.
        assertEquals(0f, tile(Transfer("", "", 50, 0)).share); assertEquals(0.5f, tile(Transfer("", "", 300, 100), waits).share)
        // What the helper brings is counted by its games, as nothing here sees its bytes.
        val move = MoveState(MoveState.Stage.MOVING, GamePackage.run(GamePackage.build(emptyList(), { it }, { emptyList() }), emptyList()))
        assertEquals(LibraryTiles.Kind.OPEN, LibraryTiles.tiles(listOf(there("gba", "One.gba")), emptyMap(), move).single().kind)
        assertEquals(0.25f, LibraryTiles.Tile("gba", "Game Boy Advance", LibraryTiles.Kind.HELPER, 4, arrived = 1).share)
    }

    @Test
    fun `a folder whose console the app cannot tell has a row of its own with Choose, and one press on the list of consoles answers it`() {
        // In setup it is asked about before the tiles, once the games were read and compared, and can be left as it is: "Next" is lit.
        assertEquals(LibraryStep.Phase.UNKNOWN, LibraryStep.phase(asked = false, read = 2214, compared = true, tried = true, unknown = true))
        assertEquals(LibraryStep.Phase.TILES, LibraryStep.phase(asked = false, read = 2214, compared = true, tried = true, unknown = false))
        assertEquals(LibraryStep.Phase.READING, LibraryStep.phase(asked = true, read = null, compared = true, tried = false, unknown = true))
        assertEquals(Main("Next", true), LibraryStep.foot(LibraryStep.Phase.UNKNOWN, null, side = 0, begun = false, helper = true, inSetup = true).main)
        assertEquals(LibraryStep.At.UNKNOWN, LibraryStep.highlight(LibraryStep.Phase.UNKNOWN, null))
        assertEquals("Which console are these for?", LibraryStep.disko(LibraryStep.Phase.UNKNOWN).second)
        // The strip, the games folder's row with its count, and the folder's own row.
        assertEquals(Strip("2,214 games found · 1 folder needs its console"), LibraryStep.found(2214, 1)); assertEquals(Strip("40 games found · 2 folders need their console"), LibraryStep.found(40, 2))
        assertEquals("SD card/ROMs · 2,200 games, 14 consoles", LibraryStep.folderLine("/storage/1A2B-3C4D/ROMs", 2200, 14)); assertEquals("Internal storage/Games · 1 game, 1 console", LibraryStep.folderLine("/storage/emulated/0/Games", 1, 1))
        assertEquals("ROMs/misc", LibraryStep.unknownName("/storage/1A2B-3C4D/ROMs/misc")); assertEquals("14 games · console not known", LibraryStep.unknownLine(14))
        // The list: every system the app knows, by its name written out, in order.
        val consoles = LibraryStep.consoles()
        assertEquals(io.github.anakin06labs.pixelrelay.core.Systems.ids.toSet(), consoles.map { it.first }.toSet()); assertEquals(consoles.map { it.second.lowercase() }.sorted(), consoles.map { it.second.lowercase() })
        assertTrue("gba" to "Game Boy Advance" in consoles && "psx" to "PlayStation" in consoles)
        // One press: the console is kept for that folder, and the games are read and compared again.
        val page = part("GameLibrary.kt", "internal fun ConsolePage(")
        assertTrue("engine.library.chooseConsole(folder, console.first)" in page && "session.compare()" in page)
        val library = source("Library.kt")
        assertTrue("RomFolders.scanAny(folder, chosen)" in library && "RomFolders.unknown(root, chosen)" in library && "val chosen = consoles()" in library)
        // Opened from Settings, where there is no "Next", the folder's row stands under the tiles.
        val rows = part("Setup.kt", "private fun LibraryPage(")
        assertTrue("unknown = inSetup && unknown.isNotEmpty() && !session.passedUnknown" in rows && Regex("unknownRows\\(\\)").findAll(rows).count() == 2)
        assertTrue("phase == LibraryStep.Phase.UNKNOWN -> session.passedUnknown = true" in rows)
    }
}
