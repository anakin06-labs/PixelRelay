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
 * Save states by their names and as files (PR-STATE-1, PR-STATE-2), and the names of systems' folders (PR-GAME-1): which
 * file is a state, of which game and slot, for every emulator's way of naming; how a folder of states is read and written.
 */
class StateNamesTest {
    @Test
    fun `RetroArch's state says its game and its slot by its name, and a slot's name leads back to the slot`() {
        assertEquals("Game (USA)" to "0", StateScanner.parse("Game (USA).state"))
        assertEquals("Game (USA)" to "3", StateScanner.parse("Game (USA).state3"))
        assertEquals("Game (USA)" to "3", StateScanner.parse("Game (USA).state03"))
        assertEquals("Game (USA)" to "0", StateScanner.parse("Game (USA).state00"))
        assertEquals("Game (USA)" to "12", StateScanner.parse("Game (USA).state12"))
        assertEquals("Game (USA)" to "auto", StateScanner.parse("Game (USA).state.auto"))
        assertEquals("Game" to "auto", StateScanner.parse("Game.STATE.AUTO"))
        // A game with ".state" in its own name is still told from its slot.
        assertEquals("My.state of mind" to "2", StateScanner.parse("My.state of mind.state2"))
        for (other in listOf("Game.srm", "Game.state123", "Game.state.png", ".state", "Game.state.auto.bak", "Game.statex")) assertNull(StateScanner.parse(other), other)
        for (slot in (0..9).map { it.toString() } + "auto") assertEquals("Game (USA)" to slot, StateScanner.parse(StateScanner.fileName("Game (USA)", slot)))
        assertEquals(listOf("Game.state", "Game.state7", "Game.state.auto"), listOf("0", "7", "auto").map { StateScanner.fileName("Game", it) })
    }

    @Test
    fun `every other emulator's state is known by that emulator's own way of naming it, and what it keeps beside its states is not one`() {
        assertEquals("ULUS10025" to "0", StateRules.ppsspp("ULUS10025_1.00_0.ppst")); assertEquals("ULUS10025" to "3", StateRules.ppsspp("ulus10025_1.02_3.ppst"))
        assertNull(StateRules.ppsspp("ULUS10025_1.00_0.ppst.undo")); assertNull(StateRules.ppsspp("ULUS10025.ppst"))
        // Azahar's saves go by the last eight digits of the title's number.
        assertEquals("000ec300" to "1", StateRules.azahar("00040000000EC300.01.cst")); assertEquals("000ec300" to "0", StateRules.azahar("00040000000ec300.00.cst")); assertEquals("000ec300" to "10", StateRules.azahar("00040000000EC300.10.cst"))
        assertNull(StateRules.azahar("000EC300.01.cst"))
        assertEquals("SLUS-21242" to "0", StateRules.pcsx2("SLUS-21242 (D224D348).00.p2s")); assertEquals("SLUS-21242" to "9", StateRules.pcsx2("slus-21242 (d224d348).09.p2s"))
        // The one made when a game is closed is the automatic slot; the copy of the one before is no slot.
        assertEquals("SLUS-21242" to "auto", StateRules.pcsx2("SLUS-21242 (D224D348).resume.p2s"))
        assertNull(StateRules.pcsx2("SLUS-21242 (D224D348).00.p2s.backup"))
        // Dolphin's saves go by the first four of the disc's six characters; its own way back is not a slot.
        assertEquals("GAFE" to "0", StateRules.dolphin("GAFE01.s00")); assertEquals("GAFE" to "7", StateRules.dolphin("gafe01.s07"))
        assertNull(StateRules.dolphin("lastState.sav")); assertNull(StateRules.dolphin("GAFE01.sav"))
        val print = "0123456789abcdef".repeat(4)
        assertEquals(print.uppercase() to "0", StateRules.gopher64("Super Game (USA)-$print.state0")); assertNull(StateRules.gopher64("Super Game (USA)-${print.dropLast(1)}.state0"))
        assertEquals("4b3d4957" to "0", StateRules.pokeDaisy("4b3d4957.ss0")); assertNull(StateRules.pokeDaisy("4b3d4957.sav")); assertNull(StateRules.pokeDaisy("settings.ss0"))
        assertEquals("Game (Europe)" to "1", StateRules.melonDs("Game (Europe).ml1")); assertEquals("Game" to "3", StateRules.melonDs("Game.ML3")); assertNull(StateRules.melonDs("Game.mlx"))
        // By its name alone, whichever emulator made it.
        val states = listOf("Game.state", "Game.state.auto", "ULUS10025_1.00_0.ppst", "00040000000EC300.01.cst", "SLUS-21242 (D224D348).00.p2s", "GAFE01.s00", "Super Game (USA)-$print.state0", "4b3d4957.ss0", "Game.ml1")
        for (name in states) assertTrue(StateRules.isState(name), name)
        for (name in listOf("Game.srm", "Game.sav", "lastState.sav", "notes.txt", "Game.state123", "SLUS-21242 (D224D348).00.p2s.backup", "Mcd001.ps2", "")) assertFalse(StateRules.isState(name), name)
    }

    @Test
    fun `states that two emulators name alike are kept apart on the server by a mark, which comes off again as it was put on`() {
        val name = "SLUS-21242 (D224D348).00.p2s"
        assertEquals("SLUS-21242 (D224D348).00.armsx2.p2s", StateRules.marked(name, "armsx2"))
        assertEquals("SLUS-21242 (D224D348).00.nethersx2.p2s", StateRules.marked(name, "nethersx2"))
        for (line in listOf("armsx2", "nethersx2", "aethersx2")) {
            assertEquals(name, StateRules.plain(StateRules.marked(name, line), line))
            // Marked, it is still that game's state in that slot.
            assertEquals("SLUS-21242" to "0", StateRules.pcsx2(StateRules.marked(name, line)))
            assertEquals("SLUS-21242" to "auto", StateRules.pcsx2(StateRules.marked("SLUS-21242 (D224D348).resume.p2s", line)))
        }
        // Another emulator's mark is not taken off.
        assertEquals("SLUS-21242 (D224D348).00.armsx2.p2s", StateRules.plain("SLUS-21242 (D224D348).00.armsx2.p2s", "nethersx2"))
    }

    @Test
    fun `states are found down to the depth saves are, a file that holds nothing is none, and a state may go by its folder`() {
        val deep = (1..StateScanner.MAX_DEPTH).joinToString("/") { "f$it" }
        val files = mapOf(
            "mGBA/Game.state1" to StateStamp(10, 5), "Top.state" to StateStamp(7, 6), "Empty.state" to StateStamp(0, 7), "notes.txt" to StateStamp(3, 8),
            "$deep/Deep.state" to StateStamp(4, 9), "$deep/more/Too deep.state" to StateStamp(4, 9),
        )
        val found = StateScanner.scan(files)
        assertEquals(listOf("Top.state", "$deep/Deep.state", "mGBA/Game.state1").sorted(), found.map { it.relativePath })
        val one = found.single { it.relativePath == "mGBA/Game.state1" }
        assertEquals(listOf("mGBA", "Game", "1", 10L, 5L), listOf(one.folder, one.gameStem, one.slot, one.sizeBytes, one.modifiedMillis))
        assertNull(found.single { it.relativePath == "Top.state" }.folder)
        // PokeDaisy keeps a folder for each game and calls the file by its slot alone: the state goes by the folder's name.
        val byFolder = StateScanner.scan(mapOf("4b3d4957/ss0" to StateStamp(9, 1), "4b3d4957/thumb.png" to StateStamp(9, 1), "ss1" to StateStamp(9, 1)), StateRules::pokeDaisy) { it.replace('/', '.') }
        assertEquals(listOf(Triple("4b3d4957", "0", "4b3d4957/ss0")), byFolder.map { Triple(it.gameStem, it.slot, it.relativePath) })
    }

    @Test
    fun `a folder of states opened as plain files says how each file stands, and a state put there is as old as it was made`() {
        val root = Files.createTempDirectory("states").toFile()
        val folder = PlainStateFolder(root)
        assertTrue(folder.files().isEmpty()); assertNull(folder.stamp("mGBA/Game.state"))
        val made = 1_600_000_000_000
        val stamp = folder.write("mGBA/Game.state", byteArrayOf(1, 2, 3), made)
        assertEquals(StateStamp(3, made), stamp); assertEquals(made, File(root, "mGBA/Game.state").lastModified())
        assertEquals(mapOf("mGBA/Game.state" to StateStamp(3, made)), folder.files()); assertEquals(stamp, folder.stamp("mGBA/Game.state"))
        assertContentEquals(byteArrayOf(1, 2, 3), folder.read("mGBA/Game.state"))
        // Written over, it is the newer one whole; with no time given it is as old as now.
        val now = System.currentTimeMillis()
        val next = folder.write("mGBA/Game.state", byteArrayOf(9, 9), 0)
        assertEquals(2, next.sizeBytes); assertTrue(next.modifiedMillis >= now - 5_000, "written at ${next.modifiedMillis}")
        assertContentEquals(byteArrayOf(9, 9), folder.read("mGBA/Game.state"))
        // A folder that is not there has no states, and that is not an error.
        assertTrue(PlainStateFolder(File(root, "gone")).files().isEmpty())
        // A folder that only lists its files answers for one file from that list.
        val listed = object : StateFolder {
            override fun files() = mapOf("a.state" to StateStamp(4, 44))
            override fun read(path: String) = ByteArray(4)
            override fun write(path: String, data: ByteArray, atMillis: Long) = StateStamp(data.size.toLong(), atMillis)
        }
        assertEquals(StateStamp(4, 44), listed.stamp("a.state")); assertNull(listed.stamp("b.state"))
    }

    @Test
    fun `a state that waits for its emulator to be closed is told from one that waits for anything else`() {
        fun status(outcome: StateOutcome, detail: String) = StateStatus(1, "Game", "gba", "1", "mGBA/Game.state1", outcome, detail, 10, 5, onServer = true)
        assertTrue(status(StateOutcome.WAITING, "Whatever it says.").copy(waits = StateWait.EMULATOR).waitsForEmulator)
        // The words alone decide nothing.
        assertFalse(status(StateOutcome.WAITING, "A newer state is on the server. Close the emulator and it will arrive.").waitsForEmulator)
        assertFalse(status(StateOutcome.WAITING, "The server cannot be reached right now.").waitsForEmulator)
        assertFalse(status(StateOutcome.FAILED, "Close the emulator and it will arrive.").copy(waits = StateWait.EMULATOR).waitsForEmulator)
        // A state found here, before anything is known of the server: it is on this device, and that is all that is said.
        val here = foundHere(StateScanner.scan(mapOf("mGBA/Game.state1" to StateStamp(10, 5))).single(), "/games/gba/Game.gba")
        assertEquals(StateStatus(null, "Game", null, "1", "mGBA/Game.state1", StateOutcome.LOCAL_ONLY, "On this device.", 10, 5, false, game = "/games/gba/Game.gba"), here)
        assertFalse(here.waitsForEmulator)
    }

    @Test
    fun `a system's folder is known however its name is written, and a folder the app does not know is a system of its own`() {
        for (written in listOf("gba", "GBA", "Gba Roms", "gba-games", "Nintendo GBA", "nintendo_gba_roms")) assertEquals("gba", Systems.canon(written), written)
        assertEquals("my stuff", Systems.canon("My Stuff")); assertNull(Systems.of("My Stuff"))
        // Written out where there is room, and by its short name otherwise; one the app does not know by its folder's name in capitals.
        assertEquals("Game Boy Advance", Systems.fullName("gba")); assertEquals("Game Boy Advance", Systems.fullName("GBA roms")); assertEquals("PlayStation", Systems.fullName("psx"))
        assertEquals("Super Nintendo", Systems.fullName("snes")); assertEquals("Nintendo 64", Systems.fullName("n64"))
        assertEquals("ZZZZ", Systems.fullName("zzzz")); assertEquals("ZZZZ", Systems.name("zzzz"))
        assertTrue(Systems.ids.all { Systems.canon(it) == it && Systems.fullName(it).isNotBlank() && Systems.name(it).isNotBlank() })
    }

    @Test
    fun `saves are counted by game - once for copies in several cores' folders, and twice for one name on two systems`() {
        assertEquals(1, SaveScanner.games(listOf("Zelda" to listOf("mGBA"), "zelda" to listOf("gpSP"), "Zelda" to emptyList())))
        assertEquals(2, SaveScanner.games(listOf("Tetris" to listOf("gb"), "Tetris" to listOf("gba"))))
        assertEquals(2, SaveScanner.games(listOf("Aladdin" to listOf("Snes9x"), "Aladdin" to listOf("Genesis Plus GX"), "Aladdin" to listOf("snes", "Snes9x"))))
        assertEquals(3, SaveScanner.games(listOf("A" to listOf("x"), "B" to listOf("x"), "C" to emptyList()))); assertEquals(0, SaveScanner.games(emptyList()))
    }
}
