package io.github.anakin06labs.pixelrelay.app.screens

import io.github.anakin06labs.pixelrelay.app.Alone
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import io.github.anakin06labs.pixelrelay.app.FakeServer
import io.github.anakin06labs.pixelrelay.app.HighlightShape
import io.github.anakin06labs.pixelrelay.app.Px
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The way the highlight goes from one thing to the next (PR-SCREEN-7.1), read from the pictures the real app draws, one
 * for every frame of its own clock: what a player sees, and not what the app believes it shows. A highlight that is
 * drawn at its goal for one frame before it sets out, or that goes back to the thing left when the next press comes,
 * is what a player calls shaking.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HighlightPathTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    @get:Rule val rule = createEmptyComposeRule()
    private val stage = Stage(rule)

    @After
    fun close() = stage.close()

    /** One frame of a move: where the outline is drawn, and where the thing lies that the controller is on. */
    private class Frame(val outline: Rect?, val thing: Rect?)

    private val frame = 16L
    /** What rounding to whole pixels may add or take. */
    private val hair = 2f
    /** By when it is as good as there: about 200 ms, and the frames a page needs to hear of a press. */
    private val AT_REST = 280L

    /** Where the outline is drawn: from its long upper edge to its long lower edge. Nothing else under the bar has an edge that long in its color. */
    private fun outline(): Rect? {
        val shot = stage.drawn()
        val color = android.graphics.Color.argb(255, (Px.Focus.red * 255).toInt(), (Px.Focus.green * 255).toInt(), (Px.Focus.blue * 255).toInt())
        fun like(pixel: Int) = abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(color)) + abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(color)) + abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(color)) < 200
        val line = IntArray(shot.width)
        var box: Rect? = null
        for (y in shot.height / 9 until shot.height) {
            shot.getPixels(line, 0, shot.width, 0, y, shot.width, 1)
            var x = 0
            while (x < line.size) {
                if (!like(line[x])) { x++; continue }
                val from = x
                while (x < line.size && like(line[x])) x++
                if (x - from >= 120) box = box?.let { Rect(minOf(it.left, from.toFloat()), it.top, maxOf(it.right, x.toFloat()), y + 1f) } ?: Rect(from.toFloat(), y.toFloat(), x.toFloat(), y + 1f)
            }
        }
        val edges = box ?: return null
        // The upper edge begins beside the steps of the corner: the left side is read half way down, where it is straight.
        shot.getPixels(line, 0, shot.width, 0, ((edges.top + edges.bottom) / 2).toInt(), shot.width, 1)
        var left = edges.left.toInt()
        while (left > 0 && !like(line[left])) left--
        while (left > 0 && like(line[left - 1])) left--
        // The outline ends outside its thing: what is given back is what it lies round.
        return edges.copy(left = left.toFloat()).deflate(HighlightShape.Gap.value * stage.density)
    }

    private fun now() = Frame(outline(), stage.highlighted()?.bounds)

    /** Every frame of a move: [keys], one every [apart] frames, then on until the page has stood still for a while. */
    private fun move(keys: List<Key>, apart: Int = 3): List<Frame> {
        val frames = mutableListOf(now())
        for (key in keys) { stage.send(key); repeat(apart) { stage.step(frame); frames += now() } }
        repeat(30) { stage.step(frame); frames += now() }
        return frames
    }

    private fun List<Frame>.told() = joinToString("\n") { "  outline ${it.outline?.box()}  thing ${it.thing?.box()}" }

    /** The highlight is drawn in every frame, begins where it stood and ends on its thing. */
    private fun List<Frame>.whole(): List<Rect> {
        val seen = map { assertNotNull(it.outline, "a frame shows no highlight:\n" + told()) }
        val thing = assertNotNull(last().thing); val end = seen.last()
        assertTrue(abs(end.top - thing.top) <= hair && abs(end.bottom - thing.bottom) <= hair, "it does not end on its thing:\n" + told())
        return seen
    }

    /** Along one side, the outline goes one way only and never past its goal: [side] of each frame, in order. */
    private fun List<Rect>.oneWay(what: String, told: String, side: (Rect) -> Float) {
        val places = map(side); val way = if (places.last() >= places.first()) 1 else -1
        for ((a, b) in places.zipWithNext()) assertTrue((b - a) * way >= -hair, "$what goes back, from $a to $b:\n$told")
        assertTrue(places.all { (places.last() - it) * way >= -hair }, "$what goes past its goal:\n$told")
    }

    /** An emulator with more games than the page can show, on "On device". */
    private fun manyGames(size: Size) {
        stage.setUp()
        for (at in 10..45) {
            stage.server.games += FakeServer.Game(at.toLong(), "gba", "Game $at")
            File(stage.games, "gba/Game $at.gba").writeBytes(ByteArray(64) { (at * 7 + it).toByte() })
        }
        stage.engine.library.refreshNow()
        stage.engine.store.setFlag("emu:list", false)
        stage.open("emu|retroarch", size)
        // The app opens on the tab that was shown last.
        stage.press(Key.LB, 2); stage.press(Key.RB)
        // The games are read on another thread, and the highlight stands in the bar until they are there.
        runCatching { stage.until("the games are read", 10) { stage.settle(100); stage.things().any { it.name.startsWith("Game 1") } } }.onFailure { error("the games are not on the page:\n" + stage.describe()) }
        for (n in 1..4) if (stage.highlighted()?.scroll == null) stage.press(Key.DOWN)
        check(stage.highlighted()?.scroll != null) { "no game is highlighted:\n" + stage.describe() }
    }

    @Test
    fun `the highlight goes from one game to the next without showing at its goal first, going back or going past it, and in the time of one glide`() {
        for (size in Size.entries) {
            manyGames(size)
            for (key in listOf(Key.RIGHT, Key.LEFT, Key.DOWN, Key.UP)) {
                val frames = move(listOf(key)); val told = "$size $key\n" + frames.told(); val seen = frames.whole()
                assertTrue(seen.first() != seen.last(), "it did not move: $told")
                seen.oneWay("the left side", told) { it.left }; seen.oneWay("the upper side", told) { it.top }
                // It sets out from where it stood: the first frame it is seen to move in is not already most of the way.
                val far = abs(seen.last().left - seen.first().left) + abs(seen.last().top - seen.first().top)
                val first = seen.first { it != seen.first() }
                assertTrue(abs(first.left - seen.first().left) + abs(first.top - seen.first().top) < far * 0.5f, "it jumps: $told")
                val took = seen.indexOfFirst { abs(it.left - seen.last().left) + abs(it.top - seen.last().top) <= far * 0.03f + hair } * frame
                assertTrue(took <= AT_REST, "it took $took ms: $told")
            }
            stage.close()
        }
    }

    @Test
    fun `from one tab or page to another the highlight is never seen on its way, only where it stood and on its new thing`() {
        for (size in Size.entries) {
            manyGames(size)
            fun check(what: String, frames: List<Frame>) {
                val told = "$size $what\n" + frames.told(); /* half faded, only one of its long edges may be read */ val seen = frames.mapNotNull { it.outline }.filter { it.height > 20f }; val from = seen.first(); val to = seen.last()
                // Its left side is the one that cannot be read while it is half faded.
                fun near(a: Rect, b: Rect) = abs(a.right - b.right) + abs(a.top - b.top) + abs(a.bottom - b.bottom) <= hair * 3
                assertNotNull(frames.last().outline, "it is not there in the end: $told")
                assertTrue(seen.all { near(it, from) || near(it, to) }, "it is seen on its way: $told")
            }
            stage.press(Key.RIGHT); stage.press(Key.DOWN)
            check("another tab of the emulator", move(listOf(Key.LB))); check("and back", move(listOf(Key.RB)))
            stage.press(Key.B); stage.settle(600); stage.press(Key.RIGHT)
            check("Home to Activity", move(listOf(Key.RB))); check("Activity to Settings", move(listOf(Key.RB))); check("Settings to Activity", move(listOf(Key.LB)))
            stage.close()
        }
    }

    @Test
    fun `a press that comes while the highlight is on its way turns it from where it is drawn, and never sends it back to the thing left`() {
        manyGames(Size.DUO)
        // Two to the right, the second before the first has ended.
        move(listOf(Key.RIGHT, Key.RIGHT)).let { frames -> frames.whole().oneWay("the left side", "right, right\n" + frames.told()) { it.left } }
        move(listOf(Key.LEFT, Key.LEFT)).let { frames -> frames.whole().oneWay("the left side", "left, left\n" + frames.told()) { it.left } }
        // Right and at once back: it turns where it is. It comes nowhere near a jump.
        val calm = move(listOf(Key.RIGHT)).let { frames -> frames.whole().zipWithNext { a, b -> abs(b.left - a.left) }.max() }
        move(listOf(Key.LEFT, Key.RIGHT)).let { frames ->
            val seen = frames.whole()
            assertTrue(seen.zipWithNext { a, b -> abs(b.left - a.left) }.max() <= calm * 1.1f + hair, "it jumps as it turns, more than $calm:\n" + frames.told())
        }
    }

    @Test
    fun `with down held in a long list the highlight goes down and then stands still while the games pass under it`() {
        for (size in Size.entries) {
            manyGames(size)
            val frames = move(List(7) { Key.DOWN }); val told = "$size\n" + frames.told()
            frames.whole().oneWay("the upper side", told) { it.top }
            assertTrue(assertNotNull(stage.highlighted()?.scroll).at > 0f, "the list did not scroll: $told")
            // And back up, the same.
            val back = move(List(7) { Key.UP })
            back.whole().oneWay("the upper side", "$size, up\n" + back.told()) { it.top }
            stage.close()
        }
    }

    @Test
    fun `with down and up held in any column, at any speed, the outline has the sides of that column in every frame`() {
        val wrong = mutableListOf<String>()
        for (size in Size.entries) for (list in listOf(false, true)) {
            manyGames(size); if (list) { stage.engine.store.setFlag("emu:list", true); stage.open("emu|retroarch", size); stage.settle(600); for (n in 1..4) if (stage.highlighted()?.scroll == null) stage.press(Key.DOWN) }
            val columns = if (list) 1 else if (size == Size.NOVA) 3 else 4
            for (column in 0 until columns) {
                for (apart in listOf(1, 2, 3, 6)) for (key in listOf(Key.DOWN, Key.UP)) {
                    val stood = assertNotNull(stage.highlighted()).bounds; val frames = move(List(8) { key }, apart); val seen = frames.whole(); val from = seen.first()
                    val off = frames.withIndex().filter { (at, _) -> abs(seen[at].left - from.left) > 3f || abs(seen[at].right - from.right) > 14f }
                    val told = frames.withIndex().filter { (_, one) -> one.thing != null && abs(one.thing.left - stood.left) > 3f }
                    if (off.isNotEmpty()) wrong += "$size list $list column ${column + 1}, $key every ${apart * 16} ms: the outline begins at ${from.left} and stands at " + off.map { (at, _) -> "$at:" + seen[at].left.toInt() } + "; its game is told to lie at " + told.map { (at, one) -> "$at:" + one.thing!!.box() }.take(6)
                }
                if (column < columns - 1) stage.press(Key.RIGHT)
            }
            stage.engine.store.setFlag("emu:list", false); stage.close()
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} ways:\n" + wrong.joinToString("\n"))
    }

    @Test
    fun `when a list scrolls to bring a game into view, the highlight and the list arrive together, and the highlight never leaves its game behind`() {
        manyGames(Size.DUO)
        // To the lowest row that is whole on the page, then one more: the next row is partly covered or off the page.
        repeat(8) {
            val frames = move(listOf(Key.DOWN)); val told = "step ${it + 1}\n" + frames.told(); val seen = frames.whole()
            seen.oneWay("the upper side", told) { one -> one.top }
            // How far the outline is from the thing it goes to only becomes less.
            val apart = frames.drop(1).mapIndexed { at, one -> abs(seen[at + 1].top - assertNotNull(one.thing, told).top) }.dropWhile { one -> one <= hair }
            for ((a, b) in apart.zipWithNext()) assertTrue(b <= a + hair, "the highlight falls behind its game, from $a to $b:\n$told")
        }
    }
}
