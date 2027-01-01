package io.github.anakin06labs.pixelrelay.app

import org.junit.Rule
import org.junit.Test
import kotlin.system.measureNanoTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A tab of an emulator's page is worked out as LB or RB is pressed, on the thread that draws: with a large library too it must be done within a few frames. */
class LongListTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @Test
    fun `with thousands of games, a tab of an emulator's page is there at once`() {
        val games = (0 until 3_000).map { at ->
            EmulatorPage.Item("gba/$at", "Legend of Number ${(at * 7919L) % 3_000}, The - A Long Name (USA, Europe) (Rev 1)", "gba", onServer = at % 2 == 0, played = at % 2 == 1, at = at.toLong(), bytes = at.toLong())
        }
        for (tab in EmulatorPage.Tab.entries) {
            var listed = emptyList<EmulatorPage.Item>()
            val best = (1..8).minOf { measureNanoTime { listed = EmulatorPage.listed(tab, games); EmulatorPage.twins(listed); EmulatorPage.letters(listed) } } / 1_000_000
            assertEquals(1_500, listed.size)
            // A handheld is several times slower than the PC this runs on.
            assertTrue(best <= 12, "$tab took $best ms")
        }
    }
}
