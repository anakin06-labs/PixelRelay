package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The record of the way of each save (PR-PROJECT-1.5, PR-PROJECT-1.7). */
class RecorderTest {
    private fun folder() = Files.createTempDirectory("record").toFile()
    private var now = 1_000L
    private fun recorder(at: File, bytes: Long = Recorder.BYTES) = Recorder(at, bytes) { now++ }
    private fun stood(key: String, state: GameState, why: String = "", tie: String = "") = Recorder.Stood(key, "retroarch", "Game $key", state, why, tie)

    @Test
    fun `each way a save can end is in the record, with every step before it`() {
        for (state in GameState.entries) {
            val record = recorder(folder())
            record.step(Step.WRITTEN, "retroarch", "rom:1", "Game"); record.step(Step.NOTICED, "retroarch", "rom:1", "Game", "abcdef12")
            record.look(listOf(stood("rom:1", state, "the reason", "abcdef12")))
            val lines = record.lines(); assertEquals(listOf(Step.WRITTEN, Step.NOTICED), lines.take(2).map { it.step }); assertEquals(3, lines.size, "$state")
            val end = lines.last()
            when (state) {
                GameState.SENT -> assertEquals(Step.CONFIRMED, end.step); GameState.RECEIVED -> assertEquals(Step.PLACED, end.step); GameState.IN_SYNC -> assertEquals(Step.AGREES, end.step)
                GameState.EMPTY -> assertEquals(Step.LEFT, end.step)
                else -> { assertEquals(Step.STOPPED, end.step); assertEquals("$state: the reason", end.why) }
            }
            assertEquals(end.step.ends, record.open().isEmpty(), "$state")
        }
    }

    @Test
    fun `a save that stands as it stood writes nothing, also after a restart and after a list that was emptied`() {
        val at = folder(); val states = GameState.entries
        val saves = (1..3_000).map { stood("rom:$it", states[it % states.size], "why $it", "tie$it") }
        recorder(at).look(saves)
        val before = recorder(at).lines().size; assertTrue(before > 1_500, "$before")
        val again = recorder(at); again.look(saves); again.look(emptyList()); again.look(saves)
        assertEquals(before, recorder(at).lines().size)
        // The next version of one of them is a step of its own.
        again.look(listOf(stood("rom:1", GameState.SENT, tie = "another"))); assertEquals(before + 1, recorder(at).lines().size)
        // Not compared, the server's silence ends no way.
        again.look(listOf(stood("rom:2", GameState.HELD, "blank"))); again.look(listOf(stood("rom:2", GameState.IN_SYNC)), compared = false)
        assertEquals(Step.STOPPED, again.lines().last { it.key == "rom:2" }.step)
    }

    @Test
    fun `the record stays within its size, the oldest goes first, and the last step of a save that stopped stays known`() {
        val at = folder(); val record = recorder(at, 64_000)
        record.look(listOf(stood("rom:old", GameState.HELD, "blank")))
        for (i in 1..4_000) { record.step(Step.SENT, "retroarch", "rom:$i", "A game with a name of usual length (USA) (Rev 1)", "abcdef12"); record.step(Step.CONFIRMED, "retroarch", "rom:$i", "A game with a name of usual length (USA) (Rev 1)", "abcdef12 #$i") }
        assertTrue(File(at, "saves.log").length() + File(at, "saves.log.1").length() <= 64_000, "${record.bytes()}")
        val lines = record.lines(); assertEquals("rom:4000", lines.last().key); assertTrue(lines.none { it.key == "rom:old" }); assertTrue(lines.zipWithNext().all { (a, b) -> a.at < b.at })
        for (one in listOf(record, recorder(at, 64_000))) assertEquals("HELD: blank", one.open().single().why)
        // And it is not written down anew at every look.
        val count = record.lines().size; record.look(listOf(stood("rom:old", GameState.HELD, "blank"))); assertEquals(count, record.lines().size)
        // What a line takes, for the choice of the size.
        val each = lines.map { it.toString().length }.average(); println("a line of the record: about ${File(at, "saves.log").length() / File(at, "saves.log").readLines().size} bytes ($each as text)")
    }

    @Test
    fun `the record goes on after a restart and after a last line that was cut off`() {
        val at = folder(); recorder(at).run { step(Step.SENT, "retroarch", "rom:1", "Game", "abcdef12"); step(Step.CONFIRMED, "retroarch", "rom:1", "Game", "abcdef12 #7") }
        File(at, "saves.log").appendText("1005\tSTOPPED\tretroarch\trom:1\tGame\t\tHELD: bla")
        val after = recorder(at); assertEquals(2, after.lines().size); assertTrue(after.open().isEmpty())
        after.step(Step.NOTICED, "retroarch", "rom:1", "Game"); assertEquals(listOf(Step.SENT, Step.CONFIRMED, Step.NOTICED), recorder(at).lines().map { it.step })
        // A file that is no text at all, and one that has only half a line.
        for (bad in listOf(ByteArray(9_000) { (it * 31).toByte() }, "half".toByteArray())) { val there = folder(); File(there, "saves.log").writeBytes(bad); recorder(there).run { step(Step.SENT, "a", "b", "c"); assertEquals("b", lines().last().key) } }
    }

    @Test
    fun `where nothing can be written nothing is thrown, and the steps go on once there is room`() {
        val blocked = File(folder(), "a file").apply { writeText("x") }
        val record = recorder(File(blocked, "diag")); record.step(Step.SENT, "retroarch", "rom:1", "Game"); record.look(listOf(stood("rom:1", GameState.FAILED, "no room")))
        assertTrue(record.lines().isEmpty())
        assertTrue(blocked.delete()); record.step(Step.CONFIRMED, "retroarch", "rom:1", "Game"); assertEquals(listOf(Step.CONFIRMED), record.lines().map { it.step })
    }

    @Test
    fun `a save that leaves the list before it was confirmed keeps its last step, with the reason`() {
        val record = recorder(folder()); record.look(listOf(stood("rom:1", GameState.WAITING_FOR_SERVER, "waits"), stood("rom:2", GameState.HELD, "blank"))); record.step(Step.CONFIRMED, "retroarch", "rom:3", "Game")
        record.left("its emulator is not installed any more") { it.emulator == "retroarch" }; record.left("its emulator is not installed any more") { true }
        assertEquals(listOf("rom:1", "rom:2"), record.lines().filter { it.step == Step.LEFT }.map { it.key })
        assertTrue(record.open().all { "not installed any more" in it.why && "stopped" in it.why })
        // Back again, how it stands is said anew.
        record.look(listOf(stood("rom:2", GameState.HELD, "blank"))); assertEquals(Step.STOPPED, record.lines().last().step)
    }

    @Test
    fun `a look the player asked for says so on its line, and is not said again by the next look`() {
        val record = recorder(folder())
        // A reason may have more than one part.
        for (why in listOf("why", "it shrank; it is blank")) {
            val count = record.lines().size; record.look(listOf(stood("rom:1", GameState.FAILED, why)), by = "the player's press")
            assertEquals("FAILED: $why (at the player's press)", record.lines().last().why)
            record.look(listOf(stood("rom:1", GameState.FAILED, why))); assertEquals(count + 1, record.lines().size)
        }
    }
}
