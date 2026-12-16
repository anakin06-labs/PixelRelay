package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** R30: ordinary progress is never held, whatever the save is made of. */
class BundleProgressTest {
    private fun data(size: Int, seed: Int) = ByteArray(size) { ((it * 31 + seed) % 251 + 1).toByte() }

    @Test fun `a save of several files where one file grew a little is plain progress`() {
        val first = data(2048, 3)
        val second = data(40_000, 7)
        val before = SaveBundle.pack(mapOf("Game/a.eep" to first, "Game/b.mpk" to second))
        // The first file grows by three bytes. Every byte of the second now sits three places on in the bundle.
        val after = SaveBundle.pack(mapOf("Game/a.eep" to first + byteArrayOf(1, 2, 3), "Game/b.mpk" to second))
        assertEquals(emptyList(), Suspicion.reasons(before, after))
    }

    @Test fun `a save of several files replaced by another game's is still held`() {
        val before = SaveBundle.pack(mapOf("Game/a.eep" to data(2048, 3), "Game/b.mpk" to data(40_000, 7)))
        val after = SaveBundle.pack(mapOf("Game/a.eep" to data(2048, 90), "Game/b.mpk" to data(40_000, 120)))
        assertTrue(Suspicion.reasons(before, after).isNotEmpty())
    }
}
