package io.github.anakin06labs.pixelrelay.app

import org.junit.Rule
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackedCardTest {
    @get:Rule(order = Int.MIN_VALUE) val alone = Alone()
    private val card = ByteArray(8_650_752) { 0xFF.toByte() }.also { for (at in 100_000 until 180_000) it[at] = (at * 31 % 251).toByte() }

    @Test
    fun `a memory card comes whole through its packed form, and one that is cut short, damaged or of another size does not`() {
        val packed = Packed.of(card)
        assertTrue("a card that is mostly empty is not small: ${packed.size}", packed.size < card.size / 20)
        assertArrayEquals(card, Packed.open(packed, card.size))
        assertNull(Packed.open(packed.copyOf(packed.size / 2), card.size))
        assertNull(Packed.open(packed.copyOf().also { it[packed.size / 2] = (it[packed.size / 2] + 1).toByte() }, card.size))
        assertNull(Packed.open(packed, card.size - 512))
        assertNull(Packed.open(ByteArray(0), card.size))
    }
}
