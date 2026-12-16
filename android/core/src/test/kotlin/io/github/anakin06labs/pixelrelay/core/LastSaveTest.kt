package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** R18: all is well only when a save was seen. */
class LastSaveTest {
    @Test
    fun `an emulator is opened when it comes up from another app, not each time its own pages change`() {
        val seen = LastSave.openings(sequenceOf("home" to 10L, "psp" to 20L, "psp" to 30L, "home" to 40L, "psp" to 50L, "psp" to 60L))
        assertEquals(50L, seen.at["psp"])
        assertEquals("psp", seen.front)
        assertEquals(emptyMap(), LastSave.openings(emptySequence()).at)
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
