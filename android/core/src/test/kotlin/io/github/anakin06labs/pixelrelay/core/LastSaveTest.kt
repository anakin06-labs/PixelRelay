package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** PR-SAFE-1: how many versions of a save are kept is the user's to raise. */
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

/** PR-FIND-7: all is well only when a save was seen. */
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

    // ---- PR-DISKO-1, PR-SYNC-5: a device with two screens (F133) ----

    @Test
    fun `an app that comes up on a second screen has not taken the place of an emulator still shown on the first`() {
        val fronts = Fronts(startedAt = 1_000); val held = setOf("emulator")
        fun came(app: String, at: Long) = Shown(app, "Main", at, true)
        fun went(app: String, at: Long) = Shown(app, "Main", at, false)
        assertEquals("emulator", fronts.news(sequenceOf(came("emulator", 2_000)), held))
        // The launcher on the other screen is touched, and let go again: the emulator was never left.
        assertEquals(null, fronts.news(sequenceOf(came("emulator", 2_000), came("launcher", 3_000)), held), "the emulator was taken as left")
        assertEquals(null, fronts.news(sequenceOf(came("launcher", 3_000), went("launcher", 3_500)), held))
        assertEquals(null, fronts.news(sequenceOf(came("launcher", 4_000), went("launcher", 4_200)), held))
        // Left for real: the launcher comes up and the emulator goes, said in one look or in two.
        assertEquals(null, fronts.news(sequenceOf(came("launcher", 5_000)), held))
        assertEquals("launcher", fronts.news(sequenceOf(came("launcher", 5_000), went("emulator", 5_300)), held), "the emulator's leaving was missed")
        // On one screen nothing changes: what comes up takes the place of what goes, in whichever order Android says it.
        assertEquals("emulator", fronts.news(sequenceOf(went("launcher", 6_000), came("emulator", 6_000)), held))
        assertEquals("other", fronts.news(sequenceOf(went("emulator", 7_000), came("other", 7_100)), held))
        // As the device wakes, both screens come up at once: the emulator is the news, not the launcher beside it (seen on the Pocket Duo).
        val woke = Fronts(startedAt = 1_000)
        assertEquals("emulator", woke.news(sequenceOf(came("emulator", 2_000), Shown("launcher", "Second", 2_100, true)), held), "the emulator's coming up was lost")
        assertEquals(null, woke.news(sequenceOf(Shown("launcher", "Second", 2_100, true), Shown("launcher", "Second", 2_900, false), Shown("settings", "Home", 3_000, true)), held))
        // Asked which is in front: the emulator still shown, whatever came up after it.
        val screen = OnScreen()
        listOf(came("emulator", 1), came("launcher", 2)).forEach(screen::take)
        assertEquals("emulator", screen.front(held)); screen.take(went("emulator", 3)); assertEquals("launcher", screen.front(held))
    }

    @Test
    fun `an app that was closed by this one is off the screen at once, until it comes up again`() {
        val screen = OnScreen(); val up = Shown("retro", "Game", 1_000, true); screen.take(Shown("home", "Main", 500, true)); screen.take(up)
        assertEquals("retro", screen.front(setOf("retro"))); screen.gone("retro", 2_000); assertNull(screen.shown(setOf("retro"))); assertEquals(null, screen.front(setOf("retro")))
        // What Android said before is told again, and is still over.
        screen.take(up); screen.gone("retro", 2_000); assertNull(screen.shown(setOf("retro")))
        screen.take(Shown("retro", "Game", 3_000, true)); screen.gone("retro", 2_000); assertEquals("retro", screen.front(setOf("retro")))
    }

    @Test
    fun `an app stayed in front only while nothing came up after it`() {
        val opened = listOf(Shown("home", "Main", 100, true), Shown("home", "Main", 190, false), Shown("retro", "Game", 200, true)); fun stayed(vararg then: Shown) = OnScreen.stayed((opened + then).asSequence(), "retro", 1_000)
        assertEquals(true, stayed()); assertEquals(false, OnScreen.stayed(opened.asSequence(), "home", 1_000))
        // Ended and opened again, from the launcher or straight away: another run of it.
        assertEquals(false, stayed(Shown("home", "Main", 2_000, true), Shown("retro", "Game", 3_000, true))); assertEquals(false, stayed(Shown("retro", "Game", 3_000, true)))
        // It went off the screen and nothing is known to have come up.
        assertEquals(false, stayed(Shown("retro", "Game", 2_000, false))); assertEquals(false, OnScreen.stayed(emptySequence(), "retro", 1_000))
        // What came up before the moment asked about says nothing.
        assertEquals(true, OnScreen.stayed((listOf(Shown("retro", "Game", 10, true)) + opened).asSequence(), "retro", 1_000))
    }
}
