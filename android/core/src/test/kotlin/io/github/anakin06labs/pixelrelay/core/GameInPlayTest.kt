package io.github.anakin06labs.pixelrelay.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GameInPlayTest {
    @Test
    fun `the game being played is the one read by itself, or the one that saved`() {
        val play = GameInPlay()
        // Read as its emulator opens, then again and again as it is played.
        play.read("a", 1_000); assertNull(play.current(1_500, 0), "said before a second file could have followed")
        assertEquals("a", play.current(3_000, 0))
        play.read("a", 60_000); assertEquals("a", play.current(70_000, 0))
        // Another one is started.
        play.read("b", 100_000); assertEquals("b", play.current(102_000, 0))
        // One from before the emulator was opened is not being played in it.
        assertNull(play.current(102_000, 101_000))
        // A list being drawn, of any size and order, changes nothing.
        val dice = Random(4)
        for (count in listOf(2, 3, 40, 170)) {
            var at = 200_000L + count * 1_000_000
            repeat(count) { play.read("list$it", at); at += dice.nextLong(0, 1_400) }
            assertEquals("b", play.current(at + 10_000, 0), "a list of $count files was taken for a game")
        }
        // The one chosen from that list is read by itself.
        play.read("c", 900_000_000); assertEquals("c", play.current(900_002_000, 0))
        // A save settles it, whatever was read.
        play.read("d", 900_010_000); play.saved("e", 900_010_500); assertEquals("e", play.current(900_020_000, 0))
        play.clear(); assertNull(play.current(900_030_000, 0))
    }

    @Test
    fun `only games the open emulator can play say which one it is playing`() {
        val play = GameInPlay()
        // One emulator lets go of its game as it is closed; another opens, starts its own, and looks through folders of others.
        play.read("psp/x", 10_000); play.read("nds/y", 11_000)
        repeat(170) { play.read("gba/$it", 11_100L + it * 5) }
        assertEquals("nds/y", play.current(20_000, 9_000) { it.startsWith("nds/") })
        assertNull(play.current(20_000, 9_000), "a folder being looked through was taken for a game")
        assertNull(play.current(20_000, 9_000) { it.startsWith("n64/") })
        // The same game read twice at once is that game.
        play.read("nds/z", 30_000); play.read("nds/z", 30_010); play.read("nds/z", 30_500)
        assertEquals("nds/z", play.current(40_000, 9_000) { it.startsWith("nds/") })
    }
}
