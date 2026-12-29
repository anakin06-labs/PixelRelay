package io.github.anakin06labs.pixelrelay.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GameInPlayTest {
    @Test
    fun `the game being played is the one opened by itself, or the one that saved`() {
        val play = GameInPlay()
        // Read as its emulator opens, then again and again as it is played.
        play.opened("a", 1_000); assertNull(play.current(1_500, 0), "said before a second file could have followed")
        assertEquals("a", play.current(3_000, 0))
        play.opened("a", 60_000); assertEquals("a", play.current(70_000, 0))
        // Another one is started.
        play.opened("b", 100_000); assertEquals("b", play.current(102_000, 0))
        // One from before the emulator was opened is not being played in it.
        assertNull(play.current(102_000, 101_000))
        // A list being drawn, of any size and order, changes nothing.
        val dice = Random(4)
        for (count in listOf(2, 3, 40, 170)) {
            var at = 200_000L + count * 1_000_000
            repeat(count) { play.opened("list$it", at); at += dice.nextLong(0, 1_400) }
            assertEquals("b", play.current(at + 10_000, 0), "a list of $count files was taken for a game")
        }
        // The one chosen from that list is read by itself.
        play.opened("c", 900_000_000); assertEquals("c", play.current(900_002_000, 0))
        // A save settles it, whatever was read.
        play.opened("d", 900_010_000); play.saved("e", 900_010_500); assertEquals("e", play.current(900_020_000, 0))
        play.clear(); assertNull(play.current(900_030_000, 0))
    }

    @Test
    fun `only games the open emulator can play say which one it is playing`() {
        val play = GameInPlay()
        // One emulator lets go of its game as it is closed; another opens, starts its own, and looks through folders of others.
        play.opened("psp/x", 10_000); play.opened("nds/y", 11_000)
        repeat(170) { play.opened("gba/$it", 11_100L + it * 5) }
        assertEquals("nds/y", play.current(20_000, 9_000) { it.startsWith("nds/") })
        assertNull(play.current(20_000, 9_000), "a folder being looked through was taken for a game")
        assertNull(play.current(20_000, 9_000) { it.startsWith("n64/") })
        // The same game read twice at once is that game.
        play.opened("nds/z", 30_000); play.opened("nds/z", 30_010); play.opened("nds/z", 30_500)
        assertEquals("nds/z", play.current(40_000, 9_000) { it.startsWith("nds/") })
    }

    @Test
    fun `a game its emulator keeps open is known from its start, and one let go of is no game being started`() {
        val play = GameInPlay()
        play.opened("a", 10_000); assertEquals("a", play.current(12_000, 9_000), "a file that is never let go of was not told")
        assertEquals("a", play.current(4_000_000, 9_000))
        // Another emulator, still behind this one, lets go of its own game.
        play.closed("b", 50_000); assertEquals("a", play.current(60_000, 9_000), "a file let go of was taken for a start")
        val other = GameInPlay(); other.closed("b", 50_000); assertNull(other.current(60_000, 9_000))
    }

    @Test
    fun `the game being played stays known while its emulator reads its file again`() {
        val play = GameInPlay()
        play.opened("a", 10_000); play.closed("a", 10_200)
        for (at in listOf(24_000L, 24_600L, 90_000L)) { play.opened("a", at); for (later in listOf(1L, 700L, 1_600L)) assertEquals("a", play.current(at + later, 9_000), "forgotten ${later} ms after it was read again") }
    }

    @Test
    fun `a game started while its list is still looked through is told by the screen it runs on, and never guessed`() {
        // NetherSX2: every disc of the list is looked into; one is started meanwhile, looked into once more and kept open.
        fun list(play: GameInPlay, from: Long) { for (n in 0..40) { play.opened("ps2/${n % 5}", from + n * 250L); play.closed("ps2/${n % 5}", from + 40 + n * 250L) } }
        val disc = GameInPlay(); list(disc, 1_000); disc.opened("ps2/3", 9_260); disc.closed("ps2/3", 9_280); disc.opened("ps2/3", 9_290)
        assertNull(disc.current(60_000, 0), "the files alone say it: this test shows nothing"); assertNull(disc.underScreen(10_000, 9_100), "told before it is sure")
        assertEquals("ps2/3", disc.underScreen(14_000, 9_100)); assertEquals("ps2/3", disc.underScreen(4_000_000, 9_100))
        // Peanuts: the file is opened and let go of for as long as the game runs, and the list goes on for a moment.
        val nuts = GameInPlay(); list(nuts, 1_000); for (n in 0..100) { nuts.opened("ps2/2", 9_200 + n * 700L); nuts.closed("ps2/2", 9_210 + n * 700L) }
        assertEquals("ps2/2", nuts.underScreen(40_000, 9_100))
        // The game that runs is none of these: they were looked through and let go of. Nobody is named, nor is one where only one was looked into.
        val strange = GameInPlay(); list(strange, 1_000); assertNull(strange.underScreen(60_000, 9_100)); val single = GameInPlay(); single.opened("ps2/1", 9_200); single.closed("ps2/1", 9_240); assertNull(single.underScreen(60_000, 9_100))
        // Two that stay open; one that was open since long before the screen.
        disc.opened("ps2/4", 9_400); assertNull(disc.underScreen(60_000, 9_100)); val before = GameInPlay(); before.opened("ps2/1", 1_000); assertNull(before.underScreen(60_000, 9_100))
        // Only games the emulator can play.
        assertNull(nuts.underScreen(40_000, 9_100) { it.startsWith("gba/") })
    }

    @Test
    fun `an evening of a game whose file is opened without a pause leaves room in the notes, and what was seen is still told`() {
        val notes = GameFileNotes(); val lines = mutableListOf<String>(); val hours = 4 * 3_600_000L; var at = 0L
        for (n in 0 until 170) { notes.take("switch/$n", true, n * 5L)?.let(lines::add); notes.take("switch/$n", false, n * 5L + 2)?.let(lines::add) }
        while (at < hours) { at += 400; notes.take("switch/Mina", true, at)?.let(lines::add); notes.take("switch/Mina", false, at + 20)?.let(lines::add) }
        notes.rest()?.let(lines::add); assertNull(notes.rest())
        assertEquals(true, lines.size in 200..260, "${lines.size} lines"); assertEquals(true, lines.sumOf { it.length + 40 } < 64_000, "${lines.sumOf { it.length }}")
        assertEquals(true, "171 in all" in lines.first() && "switch/Mina opened" in lines.first(), lines.first()); assertEquals("game files: switch/Mina opened 150, let go of 150, after 0 to 59620 ms", lines[5])
        assertEquals(hours / 400, lines.sumOf { Regex("Mina opened (\\d+)").find(it)!!.groupValues[1].toLong() })
        // A clock that was set back begins a new line, and loses nothing.
        notes.take("gba/a", true, 5_000); assertEquals("game files: gba/a opened 1, let go of 0, after 0 to 0 ms", notes.take("gba/a", false, 1_000))
    }

    @Test
    fun `a game file this app opens is told apart from one an emulator opens, for that moment only`() {
        val file = java.io.File.createTempFile("game", ".iso").apply { writeBytes(ByteArray(40_000) { it.toByte() }); deleteOnExit() }
        assertEquals(false, OwnReads.has(file.path))
        Signature.of(file)
        assertEquals(true, OwnReads.has(file.path), "the app's own look into a game reads as the game being started")
        assertEquals(false, OwnReads.has(file.path, System.currentTimeMillis() + 5_000), "a start later on is taken for the app's own")
    }

    @Test
    fun `a game started while its emulator opens every other game of its list is the one that was read`() {
        val play = GameInPlay(); val list = listOf("psp/Ape", "psp/Daxter", "psp/War", "psp/Sky")
        // As PPSSPP does: the game is opened first, the list right after it, and the game alone is opened and let go of again and again.
        play.opened("psp/Plus", 1_000); for ((n, one) in list.withIndex()) play.opened(one, 1_020 + n * 10L)
        for (n in 0..5) { play.closed("psp/Plus", 1_080 + n * 20L); play.opened("psp/Plus", 1_090 + n * 20L) }
        assertNull(play.current(1_400, 0), "told before it is sure"); assertEquals("psp/Plus", play.current(3_000, 0)); assertEquals("psp/Plus", play.current(60_000, 0))
        // Another is started without leaving the emulator: the one before is let go of in the same moment.
        play.opened("psp/Hunter", 70_000); play.closed("psp/Plus", 70_010); for (n in 0..3) { play.opened("psp/Hunter", 70_020 + n * 20L); play.closed("psp/Hunter", 70_030 + n * 20L) }
        assertEquals("psp/Hunter", play.current(73_000, 0))
        // Peanuts: its list is drawn, then a game is started whose file is opened again and again for as long as it runs.
        val nuts = GameInPlay(); for (n in 0..9) { nuts.opened("switch/Mina", 1_000 + n * 60L); nuts.closed("switch/Mina", 1_020 + n * 60L); nuts.opened("switch/Test", 1_030 + n * 60L); nuts.closed("switch/Test", 1_040 + n * 60L) }
        nuts.opened("switch/Mina", 1_700); assertNull(nuts.current(9_000, 0))
        for (n in 0..100) { nuts.closed("switch/Mina", 10_000 + n * 200L); nuts.opened("switch/Mina", 10_010 + n * 200L) }
        assertNull(nuts.current(10_500, 0).takeIf { it != "switch/Mina" }); assertEquals("switch/Mina", nuts.current(30_050, 0), "never named while the file is in use")
        // Its list is up, and a game of it is opened over and over without being let go of. That names nobody; the start that follows does.
        val shelf = GameInPlay(); for (n in 0..60) { shelf.opened("switch/Mina", 370 + n * 2L); shelf.closed("switch/Mina", 371 + n * 2L) }; shelf.opened("switch/Test", 520); shelf.closed("switch/Test", 527)
        for (n in 0..60) { shelf.opened("switch/Mina", 530 + n * 30L); shelf.closed("switch/Mina", 540 + n * 30L) }; for (n in 0..25) shelf.opened("switch/Mina", 2_396 + n * 300L)
        for (at in listOf(3_000L, 4_500L, 9_900L)) assertNull(shelf.current(at, 0), "named over the list, after $at ms")
        for (n in 0..100) { shelf.closed("switch/Mina", 10_215 + n * 5L); shelf.opened("switch/Mina", 10_217 + n * 5L) }
        assertEquals("switch/Mina", shelf.current(12_500, 0))
        // The list is still being drawn as the game is started: there is no pause between the two.
        val busy = GameInPlay(); for (n in 0..9) { busy.opened("switch/Test", 1_000 + n * 100L); busy.closed("switch/Test", 1_020 + n * 100L); busy.opened("switch/Mina", 1_050 + n * 100L); busy.closed("switch/Mina", 1_070 + n * 100L) }
        assertNull(busy.current(3_600, 0)); for (n in 0..100) { busy.opened("switch/Mina", 2_100 + n * 100L); busy.closed("switch/Mina", 2_120 + n * 100L) }
        assertEquals("switch/Mina", busy.current(20_000, 0))
        // The list alone, as the emulator is opened: no game is being played.
        val shown = GameInPlay(); for ((n, one) in list.withIndex()) shown.opened(one, 1_000 + n * 10L); assertNull(shown.current(9_000, 0))
        // A list whose files are looked into says nothing either.
        val read = GameInPlay(); for ((n, one) in list.withIndex()) { read.opened(one, 1_000 + n * 10L); read.closed(one, 1_005 + n * 10L) }; assertNull(read.current(9_000, 0))
        // Then one of it is started.
        shown.opened("psp/War", 20_000); shown.closed("psp/War", 20_050); assertEquals("psp/War", shown.current(22_000, 0))
    }
}
