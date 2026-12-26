package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SAFE-1: how many versions of a save are kept is the user's to raise. */
class KeptVersionsTest {
    @Test
    fun `an emulator that was left is noticed however late Android says so, and once`() {
        val fronts = Fronts(startedAt = 1_000)
        assertEquals("emulator", fronts.news(sequenceOf("old" to 900L, "emulator" to 2_000L)))
        // Left at 9 s, and nothing of it is heard for a while.
        repeat(5) { assertEquals(null, fronts.news(sequenceOf("old" to 900L, "emulator" to 2_000L))) }
        // Then it is, though it happened several looks ago.
        val all = listOf("old" to 900L, "emulator" to 2_000L, "home" to 9_000L)
        assertEquals("home", fronts.news(all.asSequence()))
        assertEquals(null, fronts.news(all.asSequence()))
        // Back in the same emulator is news again; of several at once the last one counts.
        assertEquals("emulator", fronts.news((all + ("home" to 11_000L) + ("emulator" to 12_000L)).asSequence()))
    }

    @Test
    fun `as many versions of a save are kept as the user chose, and never fewer than five`() {
        var chosen = 5
        val ledger = BackupLedger(java.nio.file.Files.createTempDirectory("kept").toFile(), quietMillis = 0, maxVersions = { chosen })
        var seed = 0
        fun play(times: Int): Int { repeat(times) { seed++; ledger.addVersion("rom:1", ByteArray(100) { (it * seed % 251 + 1).toByte() }) }; return ledger.record("rom:1")!!.versions.size }
        assertEquals(5, play(8))
        chosen = 10
        assertEquals(10, play(8), "raised, the next ones stay")
        chosen = 1
        assertEquals(5, play(1), "never fewer than five")
    }
}

/** FIND-7: all is well only when a save was seen. */
class LastSaveTest {
    @Test
    fun `an emulator is opened when it comes up from another app, not each time its own pages change`() {
        val seen = LastSave.openings(sequenceOf("home" to 10L, "psp" to 20L, "psp" to 30L, "home" to 40L, "psp" to 50L, "psp" to 60L))
        assertEquals(listOf(20L, 50L), seen.at["psp"])
        assertEquals("psp", seen.front)
        assertEquals(emptyMap(), LastSave.openings(emptySequence()).at)
    }

    private val hour = 3_600_000L
    private fun count(vararg hours: Int, before: Streak = Streak(0, 0), saved: Int = 0, given: Int = 0, open: Boolean = false) =
        LastSave.streak(before, hours.map { it * hour }, saved * hour, given * hour, open)

    @Test
    fun `five openings without a save, each 12 hours after the last counted, are a flag, and openings close together are one`() {
        assertEquals(1, count(100, 101, 102, 103, 104).count, "back to back is one")
        assertEquals(2, count(100, 111, 112).count, "11 hours is not enough, 12 is")
        assertEquals(5, count(100, 123, 147, 170, 194).count, "an evening player, a little earlier some days")
        assertFalse(count(100, 123, 147, 170).flagged())
        assertTrue(count(100, 123, 147, 170, 194).flagged())
        assertEquals(4, count(100, 123, 147, 170, 194, open = true).count, "the one still open may yet save")
        // Counted a few at a time, as the passes come, it is the same.
        val first = count(100, 101, 123)
        assertEquals(count(100, 101, 123, 130, 147), count(100, 101, 123, 130, 147, before = first))
        assertEquals(first, count(100, 101, 123, before = first), "looked at again, nothing is counted twice")
        assertEquals(4, count(194, before = Streak(3, 170 * hour)).count, "Android has forgotten the first ones, the count has not")
    }

    @Test
    fun `the number of openings and the hours between them can be others`() {
        val times = listOf(100, 101, 102).map { it * hour }
        val every = LastSave.streak(Streak(0, 0), times, 0, 0, false, apart = 0)
        assertEquals(3, every.count)
        assertEquals(every, LastSave.streak(every, times, 0, 0, false, apart = 0), "looked at again, nothing is counted twice")
        assertEquals(2, LastSave.streak(Streak(0, 0), times, 0, 0, false, apart = 2 * hour).count)
        assertTrue(every.flagged(enough = 3)); assertFalse(every.flagged(enough = 4))
    }

    @Test
    fun `a new save or another folder starts the count again`() {
        val four = count(100, 123, 147, 170)
        assertEquals(0, count(100, 123, 147, 170, before = four, saved = 171).count)
        assertEquals(1, count(100, 123, 147, 170, 194, before = four, saved = 171).count)
        assertEquals(1, count(100, 123, 147, 170, 194, saved = 150, given = 180).count)
        assertEquals(0, count(100, 123, before = four, given = 180).count)
    }

    @Test
    fun `no new save is said only of an emulator that was left, opened after its last save and after its folder was given`() {
        assertTrue(LastSave.missing(openedAt = 50, savedAt = 40, givenAt = 10, open = false))
        assertTrue(LastSave.missing(openedAt = 50, savedAt = 0, givenAt = 10, open = false), "no save at all")
        assertFalse(LastSave.missing(openedAt = 50, savedAt = 55, givenAt = 10, open = false), "saved while open")
        assertFalse(LastSave.missing(openedAt = 50, savedAt = 40, givenAt = 10, open = true), "still open: it may yet save")
        assertFalse(LastSave.missing(openedAt = 50, savedAt = 40, givenAt = 60, open = false), "not opened since the folder was given")
        assertFalse(LastSave.missing(openedAt = 0, savedAt = 40, givenAt = 10, open = false), "never opened")
    }
}
