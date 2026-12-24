package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The `.chd` files here were made by chdman 0.289 from a made-up disc, one for each way it packs; the `.cso` by its published layout. */
class DiscImageTest {
    private fun disc(name: String): ByteArray = javaClass.getResourceAsStream("/discs/$name")!!.readBytes()
    private fun file(name: String, data: ByteArray): File = Files.createTempDirectory("discs").resolve(name).toFile().apply { writeBytes(data) }

    @Test
    fun `a compressed disc says which game it is, as a plain one does`() {
        for (name in listOf("dvd.chd", "cd.chd", "none.chd", "huff.chd", "zlib.chd", "lzma.chd")) assertEquals("SLUS-21242", PspDisc.ps2(file(name, disc(name))), name)
        for (name in listOf("psp.chd", "psp.cso")) assertEquals("ULUS10025", PspDisc.idOf(file(name, disc(name))), name)
        // What a file is, is told by what is in it, never by its name.
        assertEquals("SLUS-21242", PspDisc.ps2(file("Game.iso", disc("dvd.chd"))))
    }

    @Test
    fun `a compressed disc that is damaged or packed in an unknown way says nothing, and stops nothing`() {
        // Zstandard is not one this app unpacks.
        assertNull(PspDisc.ps2(file("zstd.chd", disc("zstd.chd"))))
        val wrong = kotlin.random.Random(7)
        for (name in listOf("dvd.chd", "cd.chd", "huff.chd", "psp.cso")) {
            val whole = disc(name)
            for (length in listOf(0, 3, 8, 20, 60, 123, 124, 200, whole.size / 2)) PspDisc.ps2(file(name, whole.copyOf(length)))
            repeat(150) {
                val bad = whole.copyOf(); repeat(4) { bad[wrong.nextInt(if (wrong.nextBoolean()) 140 else bad.size)] = wrong.nextInt().toByte() }
                val said = PspDisc.ps2(file(name, bad)) ?: PspDisc.idOf(file(name, bad))
                check(said == null || said.length in 9..10) { "$name said $said" }
            }
        }
    }
}
