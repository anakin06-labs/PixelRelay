package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PspSavesTest {
    private fun sfo(vararg pairs: Pair<String, String>): ByteArray {
        val keys = pairs.joinToString("") { it.first + "\u0000" }.toByteArray()
        val values = pairs.map { (it.second + "\u0000").toByteArray() }
        val keyStart = 20 + pairs.size * 16
        val valueStart = keyStart + keys.size
        val out = ByteBuffer.allocate(valueStart + values.sumOf { it.size }).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46535000); out.putInt(0x0101); out.putInt(keyStart); out.putInt(valueStart); out.putInt(pairs.size)
        var keyAt = 0; var valueAt = 0
        pairs.forEachIndexed { index, pair ->
            out.putShort(keyAt.toShort()); out.putShort(0x0204); out.putInt(values[index].size); out.putInt(values[index].size); out.putInt(valueAt)
            keyAt += pair.first.length + 1; valueAt += values[index].size
        }
        out.put(keys); values.forEach(out::put)
        return out.array()
    }

    /** A disc image just big enough to be read: a volume, a root folder, PSP_GAME, and PARAM.SFO inside it. */
    private fun disc(param: ByteArray): File {
        val sector = 2048
        fun record(name: String, at: Int, length: Int): ByteArray {
            val size = 33 + name.length + (if (name.length % 2 == 0) 1 else 0)
            return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply {
                put(size.toByte()); put(0); putInt(at); putInt(0); putInt(length); putInt(0)
                position(32); put(name.length.toByte()); put(name.toByteArray())
            }.array()
        }
        val image = ByteArray(sector * 22)
        image[16 * sector] = 1; "CD001".toByteArray().copyInto(image, 16 * sector + 1)
        record("\u0000", 18, sector).copyInto(image, 16 * sector + 156)
        record("PSP_GAME", 19, sector).copyInto(image, 18 * sector)
        record("PARAM.SFO;1", 20, param.size).copyInto(image, 19 * sector)
        param.copyInto(image, 20 * sector)
        return Files.createTempFile("game", ".iso").toFile().apply { writeBytes(image) }
    }

    @Test
    fun `a game's code is read from its disc image`() {
        assertEquals("ULUS10025", PspDisc.idOf(disc(sfo("CATEGORY" to "UG", "DISC_ID" to "ULUS10025", "TITLE" to "A Game"))))
        assertNull(PspDisc.idOf(Files.createTempFile("not", ".iso").toFile().apply { writeBytes(ByteArray(50_000)) }))
        assertEquals("A Game", Sfo.read(sfo("TITLE" to "A Game"))["TITLE"])
    }

    @Test
    fun `the same save folders always pack to the same bytes, and unpack to what went in`() {
        val files = mapOf("ULUS10025SAVE000/PARAM.SFO" to ByteArray(300) { 3 }, "ULUS10025SAVE000/DATA.BIN" to ByteArray(5000) { (it % 250).toByte() }, "ULUS10025SYS/ICON0.PNG" to ByteArray(10))
        val once = SaveBundle.pack(files)
        assertContentEquals(once, SaveBundle.pack(files.entries.reversed().associate { it.key to it.value }))
        val back = SaveBundle.unpack(once)
        assertEquals(files.keys, back.keys)
        assertContentEquals(files.getValue("ULUS10025SAVE000/DATA.BIN"), back.getValue("ULUS10025SAVE000/DATA.BIN"))
        // A changed byte is a different bundle.
        assertTrue(!once.contentEquals(SaveBundle.pack(files + ("ULUS10025SYS/ICON0.PNG" to ByteArray(10) { 1 }))))
        // A bundle naming a file outside its folder is refused whole.
        assertFailsWith<IllegalArgumentException> { SaveBundle.unpack(SaveBundle.pack(mapOf("../escape.bin" to ByteArray(4)))) }
    }

    @Test
    fun `a game's folders are packed into one bundle, and a bundle the sync replaced is unpacked over them`() {
        val savedata = Files.createTempDirectory("SAVEDATA").toFile()
        val staging = Files.createTempDirectory("staging").toFile()
        fun put(path: String, bytes: ByteArray) = File(savedata, path).apply { parentFile.mkdirs(); writeBytes(bytes) }
        put("ULUS10025SAVE000/DATA.BIN", ByteArray(100) { 1 }); put("ULUS10025SYS/SYS.BIN", ByteArray(20) { 2 }); put("UCUS98618DATA00/DATA.BIN", ByteArray(50) { 5 })
        val stage = PspStaging(savedata, staging)
        stage.pack { code -> if (code == "ULUS10025") "A Game (USA)" else code }
        val bundle = File(staging, "A Game (USA).psp")
        assertTrue(bundle.isFile && File(staging, "UCUS98618.psp").isFile)
        assertEquals(setOf("ULUS10025SAVE000/DATA.BIN", "ULUS10025SYS/SYS.BIN"), SaveBundle.unpack(bundle.readBytes()).keys)
        // Nothing changed: nothing is unpacked, and the bundle is not rewritten.
        val stamp = bundle.lastModified()
        stage.pack { code -> if (code == "ULUS10025") "A Game (USA)" else code }
        assertEquals(stamp, bundle.lastModified())
        assertTrue(stage.unpack().isEmpty())
        // The sync put another device's save in the bundle: its folders replace this device's, whole.
        bundle.writeBytes(SaveBundle.pack(mapOf("ULUS10025SAVE001/DATA.BIN" to ByteArray(100) { 9 })))
        assertEquals(listOf("A Game (USA).psp"), stage.unpack())
        assertTrue(!File(savedata, "ULUS10025SAVE000").exists() && !File(savedata, "ULUS10025SYS").exists())
        assertContentEquals(ByteArray(100) { 9 }, File(savedata, "ULUS10025SAVE001/DATA.BIN").readBytes())
        assertTrue(File(savedata, "UCUS98618DATA00/DATA.BIN").isFile)
        // A save arriving for a game never saved here is unpacked by the folder names it carries.
        File(staging, "New Game.psp").writeBytes(SaveBundle.pack(mapOf("NPJH50459DATA/DATA.BIN" to ByteArray(8) { 4 })))
        stage.pack { it }
        assertTrue(File(savedata, "NPJH50459DATA/DATA.BIN").isFile || stage.unpack().contains("New Game.psp"))
    }
}
