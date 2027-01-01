package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How a save stands, and how calmly that is shown (PR-SYNC-4.1, PR-SYNC-5). The clock is the test's own: nothing here waits. */
class StandingTest {
    private fun save(state: GameState, untold: Boolean = false, seen: Boolean? = null) = GameStatus("rom:1", "Game", "gba", "mGBA/Game.srm", state, "", seen = seen, untold = untold)
    private fun state(outcome: StateOutcome, waits: StateWait? = null) = StateStatus(1, "Game", "gba", "0", "mGBA/Game.state", outcome, "", 900, 1, true, waits = waits)

    @Test
    fun `a save is synced with proof alone, whatever else is so of it`() {
        // Every state there is, under everything that can be known: "Synced" comes out only where the server's word is there and nothing speaks against it.
        val flags = listOf(true, false)
        for (state in GameState.entries) for (trusted in flags) for (readable in flags) for (away in flags) for (written in flags) for (up in listOf(null, true, false)) for (untold in flags) for (placed in flags) for (seen in listOf(null, false)) {
            val known = Known(false, placed, trusted, readable, away, written, up); val so = Standing.of(save(state, untold, seen), known)
            val proven = state in setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED) && placed && trusted && readable && !away && !written && up == null && seen == null
            assertEquals(proven, so?.stand == Stand.SYNCED, "$state $known untold=$untold seen=$seen: $so")
        }
        for (outcome in StateOutcome.entries) for (waits in listOf(null) + StateWait.entries) for (placed in flags) for (readable in flags) for (away in flags) for (up in listOf(null, true, false)) {
            val known = Known(placed = placed, readable = readable, away = away, up = up); val so = Standing.of(state(outcome, waits), known)
            val proven = outcome in setOf(StateOutcome.IN_SYNC, StateOutcome.SENT, StateOutcome.RECEIVED) && waits != StateWait.TOO_LARGE && placed && readable && !away && up == null
            assertEquals(proven, so?.stand == Stand.SYNCED, "$outcome $waits $known: $so")
        }
    }

    @Test
    fun `what is said of a save is its one reason, and of several the one that matters most to the player`() {
        fun of(state: GameState, known: Known = Known(), untold: Boolean = false) = Standing.of(save(state, untold), known)
        assertEquals(Verdict(Stand.NEEDS, Because.TWO), of(GameState.CONFLICT, Known(away = true, written = true))); assertEquals(Verdict(Stand.NEEDS, Because.HELD), of(GameState.HELD))
        assertEquals(Verdict(Stand.NEEDS, Because.NEWER), of(GameState.WAITING_FOR_EMULATOR)); assertEquals(Verdict(Stand.MOVING, Because.UPLOADING), of(GameState.WAITING_FOR_SERVER))
        assertEquals(Verdict(Stand.NOT_SYNCED, Because.NO_ANSWER), of(GameState.WAITING_FOR_SERVER, Known(away = true))); assertEquals(Verdict(Stand.NOT_SYNCED, Because.UNTOLD), of(GameState.OTHER_COPY, untold = true))
        assertNull(of(GameState.OTHER_COPY)); assertNull(of(GameState.EMPTY)); assertNull(of(GameState.NO_GAME)); assertEquals(Verdict(Stand.MOVING, Because.WRITTEN), of(GameState.IN_SYNC, Known(written = true)))
        assertEquals(Verdict(Stand.NOT_SYNCED, Because.TOO_LARGE), Standing.of(state(StateOutcome.WAITING, StateWait.TOO_LARGE), Known())); assertEquals(Verdict(Stand.NEEDS, Because.NEWER), Standing.of(state(StateOutcome.WAITING, StateWait.EMULATOR), Known()))
        assertNull(Standing.of(state(StateOutcome.IN_SYNC).copy(path = null), Known())); assertNull(Standing.of(state(StateOutcome.LOCAL_ONLY).copy(older = true), Known())); assertEquals(Because.HERE_ONLY, Standing.of(state(StateOutcome.LOCAL_ONLY), Known())!!.because)
        val synced = Verdict(Stand.SYNCED, Because.PROVEN); val moving = Verdict(Stand.MOVING, Because.UPLOADING); val two = Verdict(Stand.NEEDS, Because.TWO); val untold = Verdict(Stand.NOT_SYNCED, Because.UNTOLD)
        assertEquals(two, Standing.together(listOf(synced, moving, untold, two))); assertEquals(moving, Standing.together(listOf(synced, moving, untold))); assertEquals(untold, Standing.together(listOf(synced, untold))); assertEquals(moving, Standing.together(listOf(synced, moving))); assertNull(Standing.together(emptyList()))
    }

    // ---- calm ----

    /** A handheld with a few saves: what is so of them, and every change that is seen. */
    private class Handheld {
        var now = 1_000_000L
        val calm = Calm { now }
        val so = mutableMapOf("a" to GameState.IN_SYNC, "b" to GameState.IN_SYNC)
        val written = mutableSetOf<String>(); var up: String? = null; var down: String? = null
        val seen = mutableListOf<String>(); private var last = ""
        private fun known(key: String) = Known(away = calm.away, written = key in written, up = if (up == key) true else if (down == key) false else null)
        fun raw(key: String) = Standing.of(GameStatus(key, key, "gba", key, so.getValue(key), ""), known(key))!!
        /** Everything is drawn: one change, however many places show it. */
        fun draw() { calm.tick(); val shown = so.keys.joinToString { it + " " + calm.show(it, raw(it)).stand }; if (shown != last) { seen += shown; last = shown } }
        /** Time goes on, a tenth of a second at a time, and it is drawn all along. */
        fun pass(millis: Long) { val end = now + millis; while (now < end) { now += 100; draw() } }
    }

    @Test
    fun `short breaks of the connection change nothing, and a long one changes all once, and so does its end`() {
        val held = Handheld(); held.draw(); assertEquals(1, held.seen.size)
        // Ten breaks of one to ten seconds within ten minutes.
        for (length in 1..10) { assertTrue(held.calm.silent(), "asked again only for the first of a break"); held.pass(length * 1_000L); assertFalse(held.calm.silent()); held.calm.answered(); held.pass(60_000L - length * 1_000L) }
        assertEquals(listOf("a SYNCED, b SYNCED"), held.seen)
        held.calm.silent(); held.pass(29_900); assertEquals(1, held.seen.size); held.pass(1_100); assertEquals(listOf("a SYNCED, b SYNCED", "a NOT_SYNCED, b NOT_SYNCED"), held.seen)
        held.pass(300_000); assertEquals(2, held.seen.size)
        // It is back once a whole look had its answers.
        held.calm.answered(); held.pass(5_000); assertEquals(3, held.seen.size); assertEquals(held.seen.first(), held.seen.last())
    }

    @Test
    fun `one save makes two changes, and several in a row stay on their way until it is quiet`() {
        val held = Handheld(); held.draw()
        fun saved(fast: Long) { held.written += "a"; held.draw(); held.pass(fast); held.written -= "a"; held.so["a"] = GameState.WAITING_FOR_SERVER; held.up = "a"; held.pass(fast); held.up = null; held.so["a"] = GameState.SENT; held.draw() }
        saved(100); held.pass(30_000); held.so["a"] = GameState.IN_SYNC; held.pass(90_000)
        assertEquals(listOf("a SYNCED, b SYNCED", "a MOVING, b SYNCED", "a SYNCED, b SYNCED"), held.seen)
        // Every two minutes, for an hour: two changes each.
        val before = held.seen.size; repeat(30) { saved(300); held.pass(120_000) }; assertEquals(60, held.seen.size - before)
        // One after the other: on their way as long as that goes on.
        val then = held.seen.size; repeat(8) { saved(200); held.pass(700) }; held.pass(20_000); assertEquals(2, held.seen.size - then, held.seen.drop(then).toString())
    }

    @Test
    fun `synced goes the moment a save is written, also in the middle of a break, and never comes before the proof`() {
        val held = Handheld(); held.draw(); held.calm.silent(); held.pass(8_000)
        held.written += "a"; held.draw(); assertEquals("a MOVING, b SYNCED", held.seen.last())
        // Still on its way as long as the break is not said; then it is said of all of them, once.
        held.written -= "a"; held.so["a"] = GameState.WAITING_FOR_SERVER; held.pass(21_000); assertEquals("a MOVING, b SYNCED", held.seen.last()); held.pass(2_000); assertEquals("a NOT_SYNCED, b NOT_SYNCED", held.seen.last()); assertEquals(3, held.seen.size)
        // Known to be away, a new save says so from the beginning.
        held.written += "b"; held.draw(); held.written -= "b"; held.so["b"] = GameState.WAITING_FOR_SERVER; held.pass(10_000); assertEquals(3, held.seen.size)
        // Back: what waited is on its way until the server has it, never synced before.
        held.calm.answered(); held.pass(3_000); assertEquals("a MOVING, b MOVING", held.seen.last()); held.so["a"] = GameState.SENT; held.so["b"] = GameState.SENT; held.pass(3_000); assertEquals("a SYNCED, b SYNCED", held.seen.last()); assertEquals(5, held.seen.size)
    }

    @Test
    fun `a transfer that fails is tried again before it is said, and one that is through at the second try was never failed`() {
        val held = Handheld(); held.draw(); held.written += "a"; held.draw(); held.written -= "a"
        held.so["a"] = GameState.FAILED; held.calm.failed("a"); held.pass(5_000); held.so["a"] = GameState.SENT; held.pass(5_000); assertEquals(listOf("a SYNCED, b SYNCED", "a MOVING, b SYNCED", "a SYNCED, b SYNCED"), held.seen)
        // Three tries, and it is said. One more try is not a change.
        held.written += "a"; held.draw(); held.written -= "a"; held.so["a"] = GameState.FAILED; held.draw(); held.calm.failed("a"); held.pass(5_000); held.calm.failed("a"); held.pass(10_000); assertEquals("a MOVING, b SYNCED", held.seen.last())
        held.calm.failed("a"); held.pass(3_000); assertEquals("a NOT_SYNCED, b SYNCED", held.seen.last()); val count = held.seen.size
        held.up = "a"; held.pass(4_000); held.up = null; held.pass(60_000); assertEquals(count, held.seen.size, held.seen.toString())
    }

    @Test
    fun `work that is over within a second is not shown, and what is shown stands for two`() {
        val held = Handheld(); held.draw(); held.down = "a"; held.pass(800); held.down = null; held.so["a"] = GameState.RECEIVED; held.pass(10_000); assertEquals(1, held.seen.size, held.seen.toString())
        held.down = "a"; held.pass(1_500); assertEquals("a MOVING, b SYNCED", held.seen.last()); val at = held.now; held.down = null; while (held.seen.size == 2) held.pass(100); assertTrue(held.now - at in 1_000..2_000, "${held.now - at}")
    }

    @Test
    fun `the player's own question is answered at once, and an app started anew goes on with what it said`() {
        val held = Handheld(); held.draw(); held.calm.silentForThePlayer(); held.draw(); assertEquals("a NOT_SYNCED, b NOT_SYNCED", held.seen.last())
        val anew = Handheld(); anew.calm.wasAway(); anew.pass(60_000); assertEquals(listOf("a NOT_SYNCED, b NOT_SYNCED"), anew.seen)
    }

    @Test
    fun `a handheld that slept does not wake with a warning, and one that was away before it slept still says so`() {
        val held = Handheld(); held.draw(); held.calm.screen(on = false); held.calm.silent(); held.pass(3_600_000); assertEquals(1, held.seen.size); assertNull(held.calm.next())
        // Awake: its network is back within seconds.
        held.calm.screen(on = true); held.pass(4_000); held.calm.answered(); held.pass(60_000); assertEquals(1, held.seen.size)
        // Not at home: it is said once the break has lasted awake, and stays said through the next sleep.
        held.calm.screen(on = false); held.calm.silent(); held.pass(600_000); held.calm.screen(on = true); held.pass(29_000); assertEquals(1, held.seen.size); held.pass(2_000); assertEquals(2, held.seen.size)
        held.calm.screen(on = false); held.pass(600_000); held.calm.screen(on = true); held.pass(60_000); assertEquals(2, held.seen.size); assertEquals("a NOT_SYNCED, b NOT_SYNCED", held.seen.last())
    }

    @Test
    fun `the clock it was given is the only one it goes by, and what is gone is forgotten`() {
        // A clock that stands still: however much time passes outside, no break lasts and nothing shown may change.
        var now = 5L; val calm = Calm { now }; val synced = Verdict(Stand.SYNCED, Because.PROVEN); val failed = Verdict(Stand.NOT_SYNCED, Because.FAILED); val moving = Verdict(Stand.MOVING, Because.UPLOADING)
        calm.show("a", synced); calm.silent(); Thread.sleep(30); calm.tick(); assertFalse(calm.away); assertEquals(5L, calm.now()); assertEquals(5L + Calm.PATIENCE, calm.next())
        now += Calm.PATIENCE; calm.tick(); assertTrue(calm.away)
        // Three tries that failed are said; gone and back, it has its tries again.
        calm.answered(); now += 5_000; calm.show("a", moving); repeat(3) { now += 3_000; calm.show("a", failed); calm.failed("a") }; assertEquals(failed, calm.show("a", failed))
        calm.keep(setOf("b")); assertEquals(moving, calm.show("a", failed)); now += 3_000; assertEquals(moving, calm.show("a", failed))
    }

    @Test
    fun `a save whose game was not compared with the server's is on its way only while they are being compared`() {
        val one = save(GameState.WAITING_FOR_SERVER).copy(uncompared = true)
        assertEquals(Stand.MOVING, Standing.of(one, Known(comparing = true))!!.stand); assertEquals(Verdict(Stand.NOT_SYNCED, Because.HERE_ONLY), Standing.of(one, Known())); assertEquals(Stand.MOVING, Standing.of(save(GameState.WAITING_FOR_SERVER), Known())!!.stand)
    }

    @Test
    fun `it is known when something shown may change by itself`() {
        val held = Handheld(); held.draw(); assertNull(held.calm.next()); held.calm.silent(); assertEquals(held.now + Calm.PATIENCE, held.calm.next())
        held.written += "a"; held.draw(); assertEquals(held.now + Calm.STANDS, held.calm.next()); held.calm.keep(emptySet()); held.calm.answered(); assertNull(held.calm.next())
    }
}
