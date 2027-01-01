package io.github.anakin06labs.pixelrelay.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** PR-SAFE-3: ordinary progress is never held, whatever the save is made of. */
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

    @Test fun `a save of several files that only lost some of them is held, and one a game wrote with fewer files is not`() {
        val parts = mapOf("Game/ICON.PNG" to data(9000, 1), "Game/MAIN.BIN" to data(2048, 3), "Game/PARAM.SFO" to data(700, 5))
        fun reasons(after: Map<String, ByteArray>, before: Map<String, ByteArray> = parts) = Suspicion.reasons(SaveBundle.pack(before), SaveBundle.pack(after))
        for (lost in parts.keys) assertEquals(1, reasons(parts - lost).size, lost)
        // A game that puts one file away as it saves has written another.
        assertEquals(emptyList(), reasons(parts - "Game/MAIN.BIN" + ("Game/PARAM.SFO" to data(700, 5).also { it[9] = 77 }) + ("Game/MAIN2.BIN" to data(2048, 3))))
        assertEquals(emptyList(), reasons(parts + ("Game/MORE.BIN" to data(500, 9))))
        // A file that never held anything is no loss.
        assertEquals(emptyList(), reasons(parts, parts + ("Game/empty.mpk" to ByteArray(4096))))
    }

    @Test fun `a save cut short that still holds data is smaller, and one that holds nothing is blank`() {
        val save = data(8192, 7)
        // As a cut save is: a little of it, and the rest of its 512 bytes empty.
        val cut = ByteArray(512).also { save.copyInto(it, 0, 0, 87) }
        assertTrue(Suspicion.reasons(save, cut).any { "shrank" in it }); assertTrue(Suspicion.reasons(save, cut).none { "blank" in it })
        assertTrue(Suspicion.reasons(save, ByteArray(512)).any { "blank" in it }); assertTrue(Suspicion.reasons(save, ByteArray(8192)).any { "blank" in it })
    }

    @Test fun `a save of several files replaced by another game's is still held`() {
        val before = SaveBundle.pack(mapOf("Game/a.eep" to data(2048, 3), "Game/b.mpk" to data(40_000, 7)))
        val after = SaveBundle.pack(mapOf("Game/a.eep" to data(2048, 90), "Game/b.mpk" to data(40_000, 120)))
        assertTrue(Suspicion.reasons(before, after).isNotEmpty())
    }
}
