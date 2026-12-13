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
        assertEquals(setOf("ULUS10025", "UCUS98618"), stage.codes())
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

    @Test
    fun `each emulator's rule says which game a save file belongs to, and leaves other files alone`() {
        val zeros = "0".repeat(32)
        assertEquals("0011c500", SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/title/00040000/0011C500/data/00000001/main"))
        assertEquals("0011c500", SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/extdata/00000000/000011C5/user/icon"))
        assertNull(SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/extdata/00000000/f00000C5/user/icon"))
        assertNull(SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/title/0004000e/0011C500/content/a.app"))
        assertEquals("GZLE", SaveRules.dolphin("GC/USA/Card A/01-GZLE-gczelda.gci"))
        assertEquals("RMGE", SaveRules.dolphin("Wii/title/00010000/524d4745/data/GameData.bin"))
        assertNull(SaveRules.dolphin("GC/USA/Card A/readme.txt"))
        assertNull(SaveRules.dolphin("Wii/title/00010000/524d4745/content/title.tmd"))
        assertEquals("Pokemon Unbound (v2.1.1.1)", SaveRules.byName("Pokemon Unbound (v2.1.1.1).sav"))
        assertNull(SaveRules.byName("folder/Other.sav"))
        // A game file says which game it is.
        val rom3ds = Files.createTempFile("game", ".3ds").toFile().apply {
            writeBytes(ByteArray(0x200).also { "NCSD".toByteArray().copyInto(it, 0x100); ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putLong(0x108, 0x000400000011C500L) })
        }
        assertEquals("0011c500", GameIds.n3ds(rom3ds))
        val iso = Files.createTempFile("game", ".iso").toFile().apply { writeBytes(ByteArray(0x100).also { "GZLE01".toByteArray().copyInto(it) }) }
        assertEquals("GZLE", GameIds.dolphin(iso))
        val rvz = Files.createTempFile("game", ".rvz").toFile().apply { writeBytes(ByteArray(0x100).also { "RVZ".toByteArray().copyInto(it); it[3] = 1; "GQSE01".toByteArray().copyInto(it, 0x58) }) }
        assertEquals("GQSE", GameIds.dolphin(rvz))
    }

    @Test
    fun `a save that is one file among many is bundled and put back without touching its neighbours`() {
        val zeros = "0".repeat(32)
        val root = Files.createTempDirectory("sdmc").toFile()
        val staging = Files.createTempDirectory("staging").toFile()
        fun put(path: String, bytes: ByteArray) = File(root, path).apply { parentFile.mkdirs(); writeBytes(bytes) }
        val mine = "Nintendo 3DS/$zeros/$zeros/title/00040000/0011c500/data/00000001/main"
        val other = "Nintendo 3DS/$zeros/$zeros/title/00040000/000edf00/data/00000001/main"
        val extra = "Nintendo 3DS/$zeros/$zeros/extdata/00000000/000099C5/user/icon"
        put(mine, ByteArray(40) { 1 }); put(other, ByteArray(40) { 2 }); put(extra, ByteArray(8) { 3 })
        val stage = BundleStaging(FileTree(root), staging, SaveRules.EXTENSION, SaveRules::n3ds)
        stage.pack { key -> if (key == "0011c500") "A 3DS Game" else key }
        assertEquals(setOf(mine), SaveBundle.unpack(File(staging, "A 3DS Game.prsave").readBytes()).keys)
        File(staging, "A 3DS Game.prsave").writeBytes(SaveBundle.pack(mapOf(mine.replace("/main", "/slot2") to ByteArray(40) { 9 })))
        assertEquals(listOf("A 3DS Game.prsave"), stage.unpack())
        assertTrue(!File(root, mine).exists() && File(root, mine.replace("/main", "/slot2")).isFile)
        assertContentEquals(ByteArray(40) { 2 }, File(root, other).readBytes())
        assertContentEquals(ByteArray(8) { 3 }, File(root, extra).readBytes())
        // A bundle carrying another game's files, or files outside any game, is refused whole.
        File(staging, "A 3DS Game.prsave").writeBytes(SaveBundle.pack(mapOf(mine to ByteArray(4), other to ByteArray(4))))
        assertFailsWith<IllegalArgumentException> { stage.unpack() }
        assertContentEquals(ByteArray(40) { 2 }, File(root, other).readBytes())
    }

    @Test
    fun `a save that is one file at the top of its folder is bundled and put back`() {
        val root = Files.createTempDirectory("saves").toFile()
        val staging = Files.createTempDirectory("staging").toFile()
        File(root, "Pocket Game (v1.0).sav").writeBytes(ByteArray(64) { 1 })
        File(root, "notes.txt").writeBytes(ByteArray(4) { 7 })
        val stage = BundleStaging(FileTree(root), staging, SaveRules.EXTENSION, SaveRules::byName)
        stage.pack { it }
        val bundle = File(staging, "Pocket Game (v1.0).prsave")
        assertEquals(setOf("Pocket Game (v1.0).sav"), SaveBundle.unpack(bundle.readBytes()).keys)
        bundle.writeBytes(SaveBundle.pack(mapOf("Pocket Game (v1.0).sav" to ByteArray(64) { 9 })))
        assertEquals(listOf("Pocket Game (v1.0).prsave"), stage.unpack())
        assertContentEquals(ByteArray(64) { 9 }, File(root, "Pocket Game (v1.0).sav").readBytes())
        assertContentEquals(ByteArray(4) { 7 }, File(root, "notes.txt").readBytes())
    }

    @Test
    fun `in a folder of saves named after their games any file or folder is its game's save`() {
        assertEquals("Pocket Game (v1.0)", SaveRules.namedForGame("Pocket Game (v1.0).sav"))
        assertEquals("Pocket Game", SaveRules.namedForGame("Pocket Game.dsv"))
        assertEquals("Pocket Game", SaveRules.namedForGame("Pocket Game.anything"))
        assertEquals("Pocket Game 3D", SaveRules.namedForGame("Pocket Game 3D/data/00000001/main"))
        assertNull(SaveRules.namedForGame(".nomedia"))
        assertNull(SaveRules.namedForGame(".cache/x"))
    }
}
