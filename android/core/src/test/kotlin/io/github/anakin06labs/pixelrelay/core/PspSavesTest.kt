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
    fun `removing a game does not make its save look deleted`() {
        val savedata = Files.createTempDirectory("SAVEDATA").toFile()
        val staging = Files.createTempDirectory("staging").toFile()
        val save = File(savedata, "ULUS10025SAVE000/DATA.BIN").apply { parentFile.mkdirs(); writeBytes(ByteArray(100) { 1 }) }
        PspStaging(savedata, staging).pack { "A Game (USA)" }
        val bundle = File(staging, "A Game (USA).psp")
        assertTrue(bundle.isFile)
        // The game file goes, so nothing can say its name any more. Its save is still here, under the name it had.
        repeat(2) { PspStaging(savedata, staging).pack { it } }
        assertTrue(bundle.isFile, "the save was taken for deleted")
        assertTrue(!File(staging, "ULUS10025.psp").exists(), "the same save is kept twice")
        // Deleting the save itself is still seen.
        save.parentFile.deleteRecursively()
        PspStaging(savedata, staging).pack { it }
        assertTrue(!bundle.exists())
    }

    @Test
    fun `each emulator's rule says which game a save file belongs to, and leaves other files alone`() {
        val zeros = "0".repeat(32)
        assertEquals("0011c500", SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/title/00040000/0011C500/data/00000001/main"))
        assertEquals("0011c500", SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/extdata/00000000/000011C5/user/icon"))
        assertNull(SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/extdata/00000000/f00000C5/user/icon"))
        assertNull(SaveRules.n3ds("Nintendo 3DS/$zeros/$zeros/title/0004000e/0011C500/content/a.app"))
        assertEquals("GZLE", SaveRules.dolphin("GC/USA/Card A/01-GZLE-gczelda.gci"))
        // A Wii save is "Soon": it is left alone.
        assertNull(SaveRules.dolphin("Wii/title/00010000/524d4745/data/GameData.bin"))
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
        // A disc kept in another form begins with that form's own name, which is no game's code.
        for (form in listOf("CISO", "\u0001\u00c0\u000b\u00b1")) assertNull(GameIds.dolphin(Files.createTempFile("game", ".iso").toFile().apply { writeBytes(ByteArray(0x9000).also { form.toByteArray(Charsets.ISO_8859_1).copyInto(it) }) }))
    }

    @Test
    fun `a save that is one file among many is bundled and put back without touching its neighbors`() {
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
    fun `one save that cannot be packed does not stop the emulator's other saves`() {
        val zeros = "0".repeat(32)
        val root = Files.createTempDirectory("saves").toFile()
        val staging = Files.createTempDirectory("staging").toFile()
        fun put(path: String) = File(root, path).apply { parentFile.mkdirs(); writeBytes(ByteArray(40) { 1 }) }
        put("Nintendo 3DS/$zeros/$zeros/title/00040000/0011c500/data/00000001/" + "x".repeat(120))
        val fine = "Nintendo 3DS/$zeros/$zeros/title/00040000/000edf00/data/00000001/main"
        put(fine)
        val stage = BundleStaging(FileTree(root), staging, SaveRules.EXTENSION, SaveRules::n3ds)
        stage.pack { it }
        assertEquals(setOf(fine), SaveBundle.unpack(File(staging, "000edf00.prsave").readBytes()).keys)
        assertEquals(setOf("0011c500"), stage.unpackable.keys)
        assertTrue(!File(staging, "0011c500.prsave").exists())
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

    @Test
    fun `a switch save is filed under this device's own profile`() {
        val here = "0123456789ABCDEFFEDCBA9876543210"
        val there = "AAAAAAAAAAAAAAAABBBBBBBBBBBBBBBB"
        val path = "$here/0100DCD01F306000/saveData.yc"
        assertEquals("0100DCD01F306000/user/saveData.yc", SwitchSaves.shared(path, here))
        // Another profile's save is nobody's here; a save for the whole console is kept apart.
        assertNull(SwitchSaves.shared(path, there))
        assertEquals("0100DCD01F306000/device/a/b.bin", SwitchSaves.shared("00000000000000000000000000000000/0100dcd01f306000/a/b.bin", here))
        // The same shared name lands in whichever profile the device has.
        assertEquals("$there/0100DCD01F306000/saveData.yc", SwitchSaves.local("0100DCD01F306000/user/saveData.yc", there))
        assertNull(SwitchSaves.local("0100DCD01F306000/user/saveData.yc", null))
        assertEquals("0100DCD01F306000", SwitchSaves.keyOf("0100DCD01F306000/user/saveData.yc"))
        assertNull(SwitchSaves.keyOf("nand/system/whatever"))
        assertEquals(here, SwitchSaves.profileIn(listOf(path, "00000000000000000000000000000000/0100DCD01F306000/x")))
    }

    @Test
    fun `the profile is read from the emulator's own list`() {
        val data = ByteArray(0x10 + 0xC8)
        val id = byteArrayOf(0x10, 0x32, 0x54, 0x76, 0x98.toByte(), 0xba.toByte(), 0xdc.toByte(), 0xfe.toByte(), 0xef.toByte(), 0xcd.toByte(), 0xab.toByte(), 0x89.toByte(), 0x67, 0x45, 0x23, 0x01)
        id.copyInto(data, 0x10)
        assertEquals("0123456789ABCDEFFEDCBA9876543210", SwitchSaves.profileOf(data))
        assertNull(SwitchSaves.profileOf(ByteArray(0x10 + 0xC8)))
    }

    @Test
    fun `a switch game's number comes from its ticket or its name`() {
        val folder = java.nio.file.Files.createTempDirectory("switch").toFile()
        val named = java.io.File(folder, "Some Game [0100DCD01F306800][v65536].nsp").apply { writeBytes(ByteArray(64)) }
        assertEquals("0100DCD01F306000", GameIds.switch(named))
        // A ticket inside wins over the name.
        val names = "aa.nca\u00000100abcd1234500000000000000000000.tik\u0000".toByteArray(Charsets.US_ASCII)
        val head = java.nio.ByteBuffer.allocate(16 + 2 * 24 + names.size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        head.put("PFS0".toByteArray()); head.putInt(2); head.putInt(names.size); head.putInt(0)
        head.position(16 + 2 * 24); head.put(names)
        val ticketed = java.io.File(folder, "plain.nsp").apply { writeBytes(head.array()) }
        assertEquals("0100ABCD12345000", GameIds.switch(ticketed))
        assertNull(GameIds.switch(java.io.File(folder, "nothing.nsp").apply { writeBytes(ByteArray(64)) }))
        folder.deleteRecursively()
    }

    @Test
    fun `a mapped tree keeps saves under shared names`() {
        val folder = java.nio.file.Files.createTempDirectory("mapped").toFile()
        val user = "0123456789ABCDEFFEDCBA9876543210"
        val saves = java.io.File(folder, SwitchSaves.ROOT)
        java.io.File(saves, "$user/0100DCD01F306000").mkdirs()
        java.io.File(saves, "$user/0100DCD01F306000/saveData.yc").writeText("one")
        java.io.File(saves, "stray.bin").writeText("no")
        val tree = MappedTree(FileTree(saves), { SwitchSaves.shared(it, user) }, { SwitchSaves.local(it, user) })
        assertEquals(setOf("0100DCD01F306000/user/saveData.yc"), tree.files().keys)
        val staging = java.io.File(folder, "staging")
        val stage = BundleStaging(tree, staging, SaveRules.EXTENSION, SwitchSaves::keyOf)
        stage.pack { "Mina" }
        val bundle = java.io.File(staging, "Mina" + SaveRules.EXTENSION)
        assertEquals(setOf("0100DCD01F306000/user/saveData.yc"), SaveBundle.unpack(bundle.readBytes()).keys)
        // A bundle from another device, changed, lands in this device's profile.
        bundle.writeBytes(SaveBundle.pack(mapOf("0100DCD01F306000/user/saveData.yc" to "two".toByteArray())))
        assertEquals(listOf(bundle.name), stage.unpack())
        assertEquals("two", java.io.File(saves, "$user/0100DCD01F306000/saveData.yc").readText())
        assertEquals("no", java.io.File(saves, "stray.bin").readText())
        folder.deleteRecursively()
    }

    @Test
    fun `the rules for melonDS and Gopher64 name the game each save file is for`() {
        assertEquals("Some Game (USA)", SaveRules.melonDs("roms/Some Game (USA).sav"))
        assertEquals("Some Game (USA)", SaveRules.melonDs("app/Some Game (USA).sav"))
        assertEquals("Deep", SaveRules.melonDs("roms/sub/Deep.SAV"))
        assertNull(SaveRules.melonDs("roms/Some Game (USA).nds"))
        assertNull(SaveRules.melonDs("Some Game (USA).sav"))
        val hash = "AB".repeat(32)
        assertEquals(hash, SaveRules.gopher64("SUPER GAME-${hash.lowercase()}.eep"))
        assertEquals(hash, SaveRules.gopher64("-$hash.mpk"))
        assertNull(SaveRules.gopher64("SUPER GAME-$hash.png"))
        assertNull(SaveRules.gopher64("SUPER GAME.eep"))
    }

    @Test
    fun `Peanuts Native's saves are told by their number, and what it keeps beside them is left alone`() {
        val id = "0100ABCD12340000"
        assertEquals(id, SaveRules.peanuts("$id/save.dat"))
        assertEquals(id, SaveRules.peanuts("${id.lowercase()}/0/deep/save.dat"))
        // What a game keeps for all users of the device is part of its progress.
        assertEquals(id, SaveRules.peanuts("${id}_device/save.dat"))
        for (other in listOf("$id.lock", "$id.work/save.dat", "$id.old/save.dat", "$id.pend1/save.dat", "$id.restore-set/save.dat", "${id}_user_${"0A".repeat(16)}/save.dat", "saves/$id/save.dat", "$id"))
            assertNull(SaveRules.peanuts(other), other)
    }

    @Test
    fun `a Peanuts Native game's number is read from its own game file, whatever comes first in it`() {
        fun nup(vararg records: Pair<Long, Int>, toc: Int = 0x80, magic: Int = 0x0150554E, count: Int = records.size): java.io.File {
            val b = java.nio.ByteBuffer.allocate(toc + 0x30 + records.size * 0x40 + 100).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            b.putInt(0, magic); b.putShort(4, toc.toShort()); b.putShort(6, 1); b.putLong(8, toc.toLong()); b.putInt(0x48, count)
            records.forEachIndexed { i, (id, kind) -> b.putLong(toc + 0x30 + i * 0x40, id); b.put(toc + 0x30 + i * 0x40 + 0x18, kind.toByte()) }
            return java.io.File.createTempFile("game", ".nup").apply { writeBytes(b.array()); deleteOnExit() }
        }
        val base = 0x0100ABCD12340000L
        assertEquals(listOf("0100ABCD12340000"), GameIds.nup(nup(base to 0)))
        assertEquals(listOf("0100ABCD12340000"), GameIds.nup(nup(base + 0x800 to 1)), "an update alone names its game")
        assertEquals(listOf("0100ABCD12340000"), GameIds.nup(nup(base + 0x1001 to 2, base + 0x800 to 1, base to 0)), "the game itself last")
        assertEquals(listOf("0100ABCD12340000"), GameIds.nup(nup(base to 0, toc = 0x100)), "a longer header")
        assertEquals(listOf("0100ABCD12340000", "0100ABCD56780000"), GameIds.nup(nup(base to 0, base + 0x800 to 1, 0x0100ABCD56780000L to 0)), "a file that holds two games")
        assertEquals(emptyList(), GameIds.nup(nup(base + 0x1001 to 2)), "add-ons alone")
        assertEquals(emptyList(), GameIds.nup(nup(base to 0, magic = 0x0250554E)), "a version nobody has described")
        assertEquals(emptyList(), GameIds.nup(nup(base + 0x1001 to 2, count = 2_000_000_000)), "a count that cannot be")
        assertEquals(emptyList(), GameIds.nup(java.io.File.createTempFile("game", ".nup").apply { writeBytes(ByteArray(20)); deleteOnExit() }))
    }

    @Test
    fun `an n64 game's fingerprint is read from the game file`() {
        val folder = java.nio.file.Files.createTempDirectory("ids").toFile()
        // The same game in each of the three byte orders has one fingerprint.
        val z64 = ByteArray(8192) { (it * 7).toByte() }; byteArrayOf(0x80.toByte(), 0x37, 0x12, 0x40).copyInto(z64)
        val v64 = z64.copyOf().also { for (i in 0 until it.size step 2) { val t = it[i]; it[i] = it[i + 1]; it[i + 1] = t } }
        val n64 = z64.copyOf().also { for (i in 0 until it.size step 4) { val a = it[i]; val b = it[i + 1]; it[i] = it[i + 3]; it[i + 1] = it[i + 2]; it[i + 2] = b; it[i + 3] = a } }
        val want = java.security.MessageDigest.getInstance("SHA-256").digest(z64).joinToString("") { "%02X".format(it) }
        assertEquals(want, GameIds.n64(java.io.File(folder, "a.z64").apply { writeBytes(z64) }))
        assertEquals(want, GameIds.n64(java.io.File(folder, "a.v64").apply { writeBytes(v64) }))
        assertEquals(want, GameIds.n64(java.io.File(folder, "a.n64").apply { writeBytes(n64) }))
        folder.deleteRecursively()
    }


    // ---- PR-FIND-1: a folder of another console with a code of the same shape is no PSP save (audit row 6) ----

    @Test
    fun `a PlayStation 3 or Vita game folder is not taken for a PSP save`() {
        // PSP codes, from a disc and from a download.
        for (psp in listOf("ULUS10025", "UCES00001DATA00", "NPUH10023", "NPJH50465SLOT1", "ULJM05500")) kotlin.test.assertEquals(psp.take(9), PspStaging.keyOf("$psp/PARAM.SFO"), psp)
        // The same shape, of another console: a PlayStation 3 disc or download, a Vita card.
        for (other in listOf("BLUS30443", "BLES00932", "BCUS98174", "NPUB30704", "NPEA00123", "PCSE00120")) kotlin.test.assertEquals(null, PspStaging.keyOf("$other/PARAM.SFO"), "$other was taken for a PSP save")
    }
}
