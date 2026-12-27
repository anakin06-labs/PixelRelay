package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** PR-SAFE-1: a save arrives whole. One of several files that is stopped halfway is finished, never sent back as a new save. */
class InterruptedUnpackTest {
    /** A folder that stops taking writes after [allowed] of them, as when the app is closed or the folder goes away. */
    private class Flaky(private val inner: SaveTree, var allowed: Int) : SaveTree by inner {
        override fun write(path: String, data: ByteArray) {
            if (allowed-- <= 0) throw java.io.IOException("stopped")
            inner.write(path, data)
        }
    }

    @Test fun `a save of several files stopped halfway is finished before the folder is read again`() {
        val root = Files.createTempDirectory("saves").toFile()
        val staging = Files.createTempDirectory("staging").toFile()
        File(root, "Pocket Game 3D/data").mkdirs()
        File(root, "Pocket Game 3D/data/a").writeBytes(ByteArray(8) { 1 })
        File(root, "Pocket Game 3D/data/b").writeBytes(ByteArray(8) { 1 })
        val tree = Flaky(FileTree(root), Int.MAX_VALUE)
        val stage = BundleStaging(tree, staging, SaveRules.EXTENSION, SaveRules::namedForGame)
        stage.pack { it }
        val bundle = File(staging, "Pocket Game 3D" + SaveRules.EXTENSION)
        val old = RommClient.md5(bundle.readBytes())

        // A newer save arrives, and putting it in place stops after the first of its two files.
        val newer = SaveBundle.pack(mapOf("Pocket Game 3D/data/a" to ByteArray(8) { 9 }, "Pocket Game 3D/data/b" to ByteArray(8) { 9 }))
        bundle.writeBytes(newer)
        tree.allowed = 1
        assertFailsWith<java.io.IOException> { stage.unpack() }
        val files = listOf("a", "b").map { File(root, "Pocket Game 3D/data/$it").readBytes().first().toInt() }
        assertEquals(setOf(1, 9), files.toSet(), "the folder should be half old, half new for this check to mean anything")

        // The next look finishes it first. What is then packed is the save that arrived, not a mix of the two.
        tree.allowed = Int.MAX_VALUE
        val next = BundleStaging(tree, staging, SaveRules.EXTENSION, SaveRules::namedForGame)
        next.pack { it }
        assertContentEquals(ByteArray(8) { 9 }, File(root, "Pocket Game 3D/data/a").readBytes())
        assertContentEquals(ByteArray(8) { 9 }, File(root, "Pocket Game 3D/data/b").readBytes())
        val packedNow = RommClient.md5(bundle.readBytes())
        assertEquals(RommClient.md5(newer), packedNow)
        assert(packedNow != old)
    }
}
