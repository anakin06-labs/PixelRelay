package io.github.anakin06labs.pixelrelay.core

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How many games a folder holds with all that is below it, as the folder browser says it (PR-GAME-1). */
class GamesBelowTest {
    private val root = java.nio.file.Files.createTempDirectory("below").toFile()
    @AfterTest fun over() { root.deleteRecursively() }
    private fun game(path: String, bytes: Int = 4) = File(root, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(bytes) { 1 }) }
    private fun count(at: String = "") = RomFolders.below(if (at.isEmpty()) root else File(root, at))?.size

    @Test
    fun `the games of every folder below count, however deep a library lies, and each once`() {
        repeat(3) { game("All/gba/Top $it.gba") }
        repeat(94) { game("All/lib/snes/Deep $it.sfc") }
        repeat(5) { game("All/old/2019/backup/ROMs/nes/Deeper $it.nes") }
        assertEquals(102, count("All")); assertEquals(94, count("All/lib")); assertEquals(5, count("All/old")); assertEquals(3, count("All/gba"))
        // A folder of no console, one level down: its file is seen from above and from within, and is one game.
        game("All/new/One.gba"); assertEquals(103, count("All")); assertEquals(1, count("All/new"))
        // A disc with its tracks is one game, in a folder of its own too.
        game("All/psx/Far Disc/Far Disc.bin"); File(root, "All/psx/Far Disc/Far Disc.cue").writeText("FILE \"Far Disc.bin\" BINARY"); assertEquals(104, count("All"))
    }

    @Test
    fun `what is no game's place adds nothing, at any depth`() {
        game("All/gba/One.gba"); game("All/saves/gba/One.gba"); game("All/lib/media/snes/Two.sfc"); game("All/lib/.hidden/snes/Three.sfc"); game("All/lib/bios/nes/Four.nes")
        assertEquals(1, count("All")); assertEquals(0, count("All/lib")); assertEquals(0, count("All/saves"))
        assertEquals(0, RomFolders.below(File(root, "All")) { it.name != "gba" }!!.count { "lib" in it.path })
    }

    @Test
    fun `a folder with more folders than can be read in a moment has no count, and none that is wrong`() {
        repeat(RomFolders.MOST_FOLDERS + 1) { File(root, "Many/f$it").mkdirs() }; game("Many/f1/One.gba")
        assertNull(count("Many")); assertEquals(1, count("Many/f1"))
    }

    @Test
    fun `three thousand games in many folders are counted in a moment`() {
        val consoles = listOf("gba" to "gba", "snes" to "sfc", "nes" to "nes", "n64" to "z64", "nds" to "nds", "genesis" to "md")
        repeat(3_000) { n -> val (system, ending) = consoles[n % 6]; game("All/part ${n % 5}/set ${n % 4}/$system/" + (if (n % 3 == 0) "Game $n/" else "") + "Game $n.$ending") }
        val took = (1..3).map { val began = System.nanoTime(); assertEquals(3_000, count("All")); (System.nanoTime() - began) / 1_000_000 }
        println("3,000 games below one folder: $took ms"); assertTrue(took.min() < 5_000, "$took ms")
    }
}
