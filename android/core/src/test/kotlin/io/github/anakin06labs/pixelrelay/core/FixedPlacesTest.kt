package io.github.anakin06labs.pixelrelay.core

import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** PR-SAFE-3: a save is only judged by what can be read from it. Found by playing Mina the Hollower, whose save is text. */
class FixedPlacesTest {
    private fun noise(seed: Long, size: Int) = ByteArray(size).also { Random(seed).nextBytes(it) }
    private fun chip(seed: Int, size: Int) = ByteArray(size) { ((seed * 31 + it * 7) % 251 + 1).toByte() }

    /** A save written as text, as many Switch games do: a value with more digits moves everything after it. */
    private fun text(time: String, vararg names: String) = buildString {
        append("[YCD Version: 1]\nSaveMasterData\n{\n\tuSaveID: 12428070,\n\tfTotalPlayTime: $time,\n\tm_rSlots: [\n")
        for (slot in 0 until 10) append("\tSaveSlot\n\t{\n\t\tplayerName: \"${names.getOrElse(slot) { "" }}\",\n\t\tuHealthUpgrades: $slot,\n\t\tuBones: ${slot * 37},\n\t\tzone: \"Tenebrous Sea\"\n\t},\n")
        append("\t]\n}\n")
    }.toByteArray()

    @Test
    fun `a save written as text is plain progress when its values get longer`() {
        assertEquals(emptyList(), Suspicion.reasons(text("65.3833", "AA8"), text("216.300012", "AA8", "BABB")))
    }

    @Test
    fun `an encrypted save that changes throughout is plain progress`() {
        assertEquals(emptyList(), Suspicion.reasons(noise(1, 63_216), noise(2, 63_216)), "the same size")
        assertEquals(emptyList(), Suspicion.reasons(noise(1, 13_519), noise(2, 14_002)), "a little longer")
        val icon = chip(3, 900)
        fun psp(seed: Long) = SaveBundle.pack(mapOf("ULUS10025SAVE000/DATA.BIN" to noise(seed, 63_216), "ULUS10025SAVE000/ICON0.PNG" to icon))
        assertEquals(emptyList(), Suspicion.reasons(psp(1), psp(2)), "beside files that are not")
    }

    @Test
    fun `a readable save that turns into noise is still held`() {
        assertTrue(Suspicion.reasons(chip(1, 8192), noise(2, 8192)).isNotEmpty())
        assertTrue(Suspicion.reasons(noise(1, 8192), ByteArray(8192)).isNotEmpty(), "and an encrypted one that was wiped")
        assertTrue(Suspicion.reasons(noise(1, 8192), noise(2, 900)).isNotEmpty(), "or cut short")
    }

    @Test
    fun `which of two text saves another came from can be told`() {
        val old = text("65.3833", "AA8"); val fetched = text("2160.300012", "AA8", "BABB", "CARLA", "DORA")
        val stale = text("70.12", "AA8"); val onwards = text("2201.5", "AA8", "BABB", "CARLA", "DORA")
        fun from(a: ByteArray, b: ByteArray) = Suspicion.rewritten(a, b).first
        assertTrue(from(old, stale) < from(fetched, stale))
        assertTrue(from(fetched, onwards) < from(old, onwards))
        assertEquals(from(noise(1, 5000), noise(3, 5000)), from(noise(2, 5000), noise(3, 5000)), "an encrypted one never leans either way")
    }
}
