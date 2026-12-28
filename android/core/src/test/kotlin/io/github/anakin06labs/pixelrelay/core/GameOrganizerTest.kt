package io.github.anakin06labs.pixelrelay.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs the real helper (PR-PROJECT-2) on made-up libraries. It is a Windows program, so elsewhere there is nothing to run. */
class GameOrganizerTest {
    private val script = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "docs/REQUIREMENTS.md").exists() }.resolve("server/windows/PixelRelay-Game-Organizer.cmd")
    private val home = Files.createTempDirectory("organizer").toFile()
    private val pile = File(home, "My games").apply { mkdirs() }
    private val roms = File(home, "RomM/library/roms").apply { mkdirs() }

    /** Set to have the files copied, as they are from another drive. */
    private var copies = false

    private fun run(vararg options: String): String {
        val own = File(home, "tool").apply { mkdirs() }.resolve(script.name).also { script.copyTo(it, overwrite = true) }
        if (copies) own.writeText(own.readText().also { check(ANOTHER_DRIVE in it) }.replace(ANOTHER_DRIVE, "Copy = \$true"))
        val line = listOf("cmd.exe", "/c", own.path) + options
        val process = ProcessBuilder(line).directory(home).redirectErrorStream(true).apply { environment()["PR_NOPAUSE"] = "1" }.start()
        process.outputStream.close()
        val said = process.inputStream.bufferedReader().readText()
        assertEquals(0, process.waitFor(), said)
        return said
    }
    private fun organize(vararg more: String) = run("-Source", pile.path, "-Library", roms.path, "-Yes", *more)
    private fun put(path: String, data: ByteArray) = File(pile, path).apply { parentFile.mkdirs(); writeBytes(data) }
    private fun tree(root: File) = root.walk().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.toSortedSet()
    private fun bytes(size: Int, vararg at: Pair<Int, ByteArray>) = ByteArray(size) { (it * 7 % 251).toByte() }.also { for ((from, what) in at) what.copyInto(it, from) }
    private fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun zip(vararg files: Pair<String, ByteArray>) = ByteArrayOutputStream().also { out -> ZipOutputStream(out).use { z -> for ((name, data) in files) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() } } }.toByteArray()
    private fun disc(name: String) = javaClass.getResourceAsStream("/discs/$name")!!.readBytes()

    private val gba = bytes(4096, 4 to hex("24ffae51"), 0xB2 to hex("96"))
    private val gb = bytes(4096, 0x104 to hex("ceed6666"))
    private val n64 = bytes(4096, 0 to hex("80371240"))
    private val snes = bytes(0x8000, 0x7FD5 to hex("20000900000000"), 0x7FDC to hex("34edcb12"))
    private val sms = bytes(0x8000, 0x7FF0 to "TMR SEGA".toByteArray(), 0x7FFF to hex("4c"))
    private val genesis = bytes(4096, 0x100 to "SEGA MEGA DRIVE ".toByteArray())
    private val nsp = bytes(4096, 0 to "PFS0".toByteArray() + ByteArray(12))
    private val xci = bytes(4096, 0x100 to "HEAD".toByteArray())
    /** A raw CD: sixteen sectors, then one that says it is a PlayStation's, whose list of files names what starts it. */
    private fun psx(tag: Int): ByteArray {
        val out = ByteArray(2352 * 24)
        fun sector(n: Int, data: ByteArray) { (hex("00ffffffffffffffffffff00") + byteArrayOf(0, 2, 0, 2)).copyInto(out, n * 2352); data.copyInto(out, n * 2352 + 24) }
        for (n in 0 until 24) sector(n, ByteArray(0))
        fun le(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), 0, 0)
        fun entry(name: String, lba: Int, size: Int) = ByteArray(33 + name.length + (name.length + 1) % 2).also { it[0] = it.size.toByte(); le(lba).copyInto(it, 2); le(size).copyInto(it, 10); it[32] = name.length.toByte(); name.toByteArray().copyInto(it, 33) }
        val start = "BOOT = cdrom:\\SLUS_000.0$tag;1\r\n".toByteArray()
        sector(16, ByteArray(2048).also { it[0] = 1; "CD001".toByteArray().copyInto(it, 1); "PLAYSTATION".toByteArray().copyInto(it, 8); le(20).copyInto(it, 158); le(2048).copyInto(it, 166) })
        sector(20, entry("SYSTEM.CNF;1", 21, start.size)); sector(21, start)
        return out
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer sorts a mixed pile by what is in the files`() {
        put("a/Advance (USA).gba", gba); put("a/Zipped (USA).zip", zip("Zipped (USA).gba" to bytes(4096, 4 to hex("24ffae51"), 0xB2 to hex("96"), 900 to hex("01"))))
        put("a/Boy.gb", gb); put("a/Sixty Four.z64", n64); put("b/Drive.md", genesis); put("b/Drive two.bin", genesis + 1); put("b/High.sfc", snes)
        put("b/README.md", "SEGA MEGA DRIVE is what this tool is for, and more text of the kind that is in such a file.\n".repeat(20).toByteArray())
        put("New folder/Two.chd", disc("none.chd")); put("New folder/Two b.chd", disc("lzma.chd")); put("New folder/Portable.chd", disc("psp.chd")); put("New folder/Portable b.cso", disc("psp.cso"))
        put("New folder/CD.chd", disc("cd.chd")); put("Mix [EU] & more's/One.bin", psx(1)); put("Mix [EU] & more's/One.cue", "FILE \"One.bin\" BINARY\r\n  TRACK 01 MODE2/2352\r\n".toByteArray())
        // As a file of whole sectors, the first of them one letter over and over, as a PlayStation 2's is.
        val plain = ByteArray(1 shl 21); psx(1).let { raw -> for (n in 0 until 24) raw.copyInto(plain, n * 2048, n * 2352 + 24, n * 2352 + 24 + 2048) }; plain.fill('U'.code.toByte(), 0, 4096)
        put("b/Letters.iso", plain)
        val said = organize()
        assertEquals(
            sortedSetOf(
                "gba/Advance (USA).gba", "gba/Zipped (USA).zip", "gb/Boy.gb", "n64/Sixty Four.z64", "genesis/Drive.md", "genesis/Drive two.bin", "snes/High.sfc",
                "ps2/Two.chd", "ps2/Two b.chd", "ps2/CD.chd", "psp/Portable.chd", "psp/Portable b.cso", "psx/One/One.bin", "psx/One/One.cue", "psx/Letters.iso",
            ), tree(roms), said,
        )
        assertEquals(sortedSetOf("b/README.md"), tree(pile))
        // A console the library already has a folder for, by another of the names RomM takes, keeps that one.
        File(roms, "megadrive").mkdirs(); File(roms, "genesis").deleteRecursively()
        put("c/Drive three.md", genesis + 2); organize()
        assertEquals(listOf("Drive three.md"), File(roms, "megadrive").list()!!.toList())
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer is not misled by a file's name`() {
        val games = mapOf(
            "gba" to gba, "gb" to gb, "n64" to n64, "genesis" to genesis, "snes" to snes, "sms" to sms, "nes" to hex("4e45531a") + bytes(4096), "switch" to xci,
            "ps2" to disc("lzma.chd"), "psp" to disc("psp.cso"), "psx" to psx(1), "nds" to bytes(4096, 0xC0 to hex("24ffae51")),
        )
        // Each under every ending of another, one that means nothing, one of a note, and none.
        for ((console, data) in games) for ((n, ending) in listOf(".nup", ".gba", ".iso", ".sfc", ".txt", ".xyz", "").withIndex()) put("a pile/$console$n$ending", data + n.toByte())
        put("a pile/zipped.nup", zip("a.nup" to gba + 9)); put("a pile/Super Nintendo.bin", bytes(5000)); put("a pile/Game Boy.a26", bytes(4096)); put("a pile/Zipped old one.zip", zip("x.pce" to bytes(8192))); put("PlayStation 2/Game Boy.iso", n64 + 77)
        val said = organize()
        // Each is known for what it is: it moves when its ending is one that console's emulators open, and else the user is told which it needs.
        val list = File(home, "tool").listFiles()!!.first { it.name.endsWith("Left.txt") }.readText()
        val names = mapOf("gba" to "Game Boy Advance", "gb" to "Game Boy", "n64" to "Nintendo 64", "genesis" to "Sega Genesis / Mega Drive", "snes" to "SNES", "sms" to "Master System", "nes" to "NES", "switch" to "Switch", "ps2" to "PlayStation 2", "psp" to "PSP", "psx" to "PlayStation", "nds" to "Nintendo DS")
        for (console in games.keys) for ((n, ending) in listOf(".nup", ".gba", ".iso", ".sfc", ".txt", ".xyz", "").withIndex()) {
            val name = "$console$n$ending"
            assertTrue(File(roms, "$console/$name").exists() || Regex("   Change the file ending +${Regex.escape(name)}   -> \\.\\w+ \\(${Regex.escape(names[console]!!)}\\)").containsMatchIn(list), "$name\n$list")
        }
        assertTrue("zipped.nup   -> .zip (Game Boy Advance)" in list && "Game Boy.iso   -> .z64 (Nintendo 64)" in list, list)
        // Nothing in these says what they are, so their ending does.
        assertTrue(File(roms, "atari2600/Game Boy.a26").exists()); assertTrue(File(roms, "tg16/Zipped old one.zip").exists())
        assertTrue(File(pile, "a pile/Super Nintendo.bin").exists())
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer keeps the files of one game together`() {
        for (n in 1..2) put("psx/Long (USA) (Disc $n).chd", disc("cd.chd") + n.toByte())
        put("psx/Long (USA).m3u", "Long (USA) (Disc 1).chd\nLong (USA) (Disc 2).chd\n".toByteArray())
        for (n in 1..2) { put("psx/Other (Disc $n).bin", psx(n)); put("psx/Other (Disc $n).cue", "FILE \"Other (Disc $n).bin\" BINARY\n".toByteArray()) }
        val id = "0100ABC000120000"; val update = "0100ABC000120800"; val dlc = "0100ABC000121001"
        put("Switch/loose [$id][v0].nsp", nsp); put("Switch/loose [$update][v65536].nsp", nsp + 1); put("Switch/loose extra [$dlc][v0].nsp", nsp + 2)
        put("Switch/Kart/Kart.xci", xci); put("Switch/Kart/v-kart_v131072.nsp", nsp + 3); put("Switch/Kart/packs/Kart - Pack (DLC).nsp", nsp + 4); put("Switch/Kart/cover.jpg", bytes(50))
        put("Switch/Chronicles 3 (En-GB,Ja)/Chronicles 3.xci", xci + 7); put("Switch/Chronicles 3 (En-GB,Ja)/Chronicles 3 (Update).nsp", nsp + 11)
        // Two games in one folder: each its own, and an update that does not say whose it is stays.
        put("Switch/two/A [0100000000010000][v0].nsp", nsp + 5); put("Switch/two/B [0100000000020000][v0].nsp", nsp + 6); put("Switch/two/A up [0100000000010800][v65536].nsp", nsp + 7); put("Switch/two/some (Update).nsp", nsp + 8)
        // An update beside a game is not that game's because nothing else is there.
        put("switch/Alone.xci", xci + 9); put("Switch/another game (Update).nsp", nsp + 9)
        val said = organize()
        assertEquals(
            sortedSetOf(
                "ps2/Long (USA)/Long (USA) (Disc 1).chd", "ps2/Long (USA)/Long (USA) (Disc 2).chd", "ps2/Long (USA)/Long (USA).m3u",
                // No list names these two, so each is its own (PR-GAME-2).
                "psx/Other (Disc 1)/Other (Disc 1).bin", "psx/Other (Disc 1)/Other (Disc 1).cue", "psx/Other (Disc 2)/Other (Disc 2).bin", "psx/Other (Disc 2)/Other (Disc 2).cue",
                "switch/Chronicles 3 (En-GB,Ja)/Chronicles 3.xci", "switch/Chronicles 3 (En-GB,Ja)/update/Chronicles 3 (Update).nsp",
                "switch/loose [$id][v0]/loose [$id][v0].nsp", "switch/loose [$id][v0]/update/loose [$update][v65536].nsp", "switch/loose [$id][v0]/dlc/loose extra [$dlc][v0].nsp",
                "switch/Kart/Kart.xci", "switch/Kart/update/v-kart_v131072.nsp", "switch/Kart/dlc/Kart - Pack (DLC).nsp",
                "switch/A [0100000000010000][v0]/A [0100000000010000][v0].nsp", "switch/A [0100000000010000][v0]/update/A up [0100000000010800][v65536].nsp", "switch/B [0100000000020000][v0].nsp", "switch/Alone.xci",
            ), tree(roms), said,
        )
        assertEquals(sortedSetOf("Switch/Kart/cover.jpg", "Switch/another game (Update).nsp", "Switch/two/some (Update).nsp"), tree(pile))
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer leaves and lists what it cannot tell or already has`() {
        val chips = zip("a.c1" to bytes(99), "a.p1" to bytes(77))
        put("ARCADE/fight.zip", chips); put("ARCADE/race.zip", chips + 0); put("Things/odd.zip", chips); put("Things/many.zip", zip("One.gba" to gba, "Two.gba" to gba + 1))
        put("cut/Gone.cue", "FILE \"Gone.bin\" BINARY\n".toByteArray()); put("broken.chd", disc("dvd.chd").copyOf(300)); put("empty.gba", ByteArray(0))
        put("Have.gba", gba); File(roms, "gba").mkdirs(); File(roms, "gba/Have.gba").writeText("the one that is there")
        File(roms, "gba/Kept.zip").writeBytes(zip("inside.gba" to gba + 5)); put("Same by another name.zip", zip("other.gba" to gba + 5))
        put("x/Twice.gb", gb); put("y/Twice.gb", gb + 1)
        val before = tree(pile)
        val said = organize()
        // Another game of a name that is taken stays too, and is the user's to rename: it is neither there nor a second copy.
        assertEquals(before - "x/Twice.gb", tree(pile), said)
        assertEquals(sortedSetOf("gba/Have.gba", "gba/Kept.zip", "gb/Twice.gb"), tree(roms))
        assertEquals("the one that is there", File(roms, "gba/Have.gba").readText())
        val list = File(home, "tool").listFiles()!!.first { it.name.endsWith("Left.txt") }.readText()
        // The list holds what is the user's to place, and nothing else.
        val theirs = before - setOf("x/Twice.gb", "Same by another name.zip")
        for (left in theirs) assertTrue(left.substringAfterLast('/') in list, "$left is not listed:\n$list")
        assertTrue("Same by" !in list, list); assertEquals(2, Regex("Name is taken: rename it").findAll(list).count(), list)
        // Asked, the folder is the user's to name, and only that folder.
        organize("-Answer", "ARCADE=arcade")
        assertEquals(sortedSetOf("fight.zip", "race.zip"), File(roms, "arcade").list()!!.toSortedSet())
        assertTrue(File(pile, "Things/odd.zip").exists())
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer knows a game that is there by its files, never by its name`() {
        fun there(path: String, data: ByteArray) = File(roms, path).apply { parentFile.mkdirs(); writeBytes(data) }
        val sheet = { name: String -> "FILE \"$name.bin\" BINARY\n".toByteArray() }
        // There already under other names: one file, a disc with its sheet, and discs in a folder.
        there("gba/Old name.gba", gba); there("psx/A disc/A disc.bin", psx(1)); there("psx/A disc/A disc.cue", sheet("A disc")); there("ps2/Set/one.chd", disc("cd.chd")); there("ps2/Set/two.chd", disc("cd.chd") + 1)
        put("New name.gba", gba); put("p/Disc.bin", psx(1)); put("p/Disc.cue", sheet("Disc")); put("q/First.chd", disc("cd.chd")); put("q/Second.chd", disc("cd.chd") + 1); put("q/Both.m3u", "First.chd\nSecond.chd\n".toByteArray())
        // Another game of the same size, one byte apart where the few places looked at first do not show it; and half of a set.
        val large = bytes(2_000_000, 4 to hex("24ffae51"), 0xB2 to hex("96")); there("gba/Large.gba", large); put("Large two.gba", large.copyOf().also { it[300_000] = 0 }); put("Same large.gba", large)
        put("r/Second alone.chd", disc("cd.chd") + 1)
        // The same game twice in the pile, under two names.
        put("one/Boy.gb", gb); put("two/Another boy.gb", gb)
        val before = tree(roms); val said = organize()
        val came = tree(roms) - before
        assertEquals(setOf("gba/Large two.gba", "ps2/Second alone.chd"), came.filterNot { it.startsWith("gb/") }.toSet(), said)
        assertEquals(1, came.count { it.startsWith("gb/") }, said)
        assertTrue("Same large.gba" in tree(pile) && "New name.gba" in tree(pile) && "p/Disc.bin" in tree(pile) && "q/First.chd" in tree(pile))
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer asks for a yes in a few lines, however many games there are`() {
        for (n in 1..150) { put("Game Boy/Plain game $n.gb", gb + n.toByte()); put("ARCADE/board$n.zip", zip("a.c1" to bytes(90 + n))); put("folder $n/thing.bin", bytes(3000 + n)); put("notes/note $n.txt", "a note".toByteArray()) }
        put("Two discs/Two (Disc 1).chd", disc("cd.chd")); put("Two discs/Two (Disc 2).chd", disc("cd.chd") + 1); put("Two discs/Two.m3u", "Two (Disc 1).chd\nTwo (Disc 2).chd\n".toByteArray())
        File(roms, "gba").mkdirs(); File(roms, "gba/There.gba").writeBytes(gba); put("GBA/There.gba", gba); put("Game Boy/again/Plain game 7.gb", gb + 7); put("lost/Nothing.m3u", "Gone.chd\n".toByteArray())
        put("Sega Genesis/Really a cartridge.nes", hex("4e45531a") + bytes(4096)); put("Sega Genesis/Fine.md", genesis)
        val step = organize("-Preview").substringAfter("Step 5 of 5").trim().lines()
        assertTrue(step.size <= 50, "${step.size} lines:\n" + step.joinToString("\n"))
        val said = step.joinToString("\n")
        // Every file that was looked at is accounted for.
        fun files(row: String) = Regex("(?m)^ +$row +[\\d-]* +(\\d+) ").find(said)?.groupValues?.get(1)?.toInt() ?: error("no row $row:\n$said")
        assertEquals(tree(pile).size, files("Total"), said)
        assertEquals(1, files("Already in RomM"), said); assertEquals(1, files("Duplicate"), said)
        assertEquals(files("Total"), files("Safe to move") + files("Already in RomM") + files("Duplicate") + files("Action needed") + files("Not a game"), said)
        assertTrue(Regex("Game Boy +150").containsMatchIn(said) && "Plain game" !in said && ".txt" !in said.replace("Organizer-Left.txt", ""), said)
        assertTrue(Regex("Really a cartridge +Sega Genesis / Mega Drive +NES").containsMatchIn(said) && "Fine" !in said, said)
        assertTrue(Regex("ARCADE +150 +Console unknown +board").containsMatchIn(said), said)
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer says what to put right before anything moves`() {
        val rar = hex("526172211a0700") + bytes(500); val seven = hex("377abcaf271c") + bytes(500)
        put("Switch/packed.rar", rar); put("Switch/packed too.zip", zip("Game.xci" to xci)); put("GBA/fine.zip", zip("Game.gba" to gba)); put("GBA/pair.zip", zip("One.gba" to gba + 1, "Two.gba" to gba + 2)); put("ARCADE/board.7z", seven)
        put("Switch/QXZ/A Long Name.xci", xci); put("Switch/QXZ/A Long Name (Update) v1.nsp", nsp + 1); put("Switch/QXZ/A Long Name (Update) v2.nsp", nsp + 2)
        put("Switch/Named Well/Named Well.xci", xci + 1); put("Switch/Named Well/Named Well (Update).nsp", nsp + 3)
        put("PS1/Short.m3u", "Not there.chd\n".toByteArray()); put("GBA/nothing.gba", ByteArray(0))
        // Two PlayStation 3 discs, whose folders lead to a program: one that begins as a program does, and one encrypted.
        fun ps3(start: ByteArray) = ByteArray(2048 * 30).also { out ->
            fun le(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), 0, 0)
            fun entry(name: String, lba: Int) = ByteArray(33 + name.length + 1).also { it[0] = it.size.toByte(); le(lba).copyInto(it, 2); le(2048).copyInto(it, 10); it[32] = name.length.toByte(); name.toByteArray().copyInto(it, 33) }
            val at = 16 * 2048; "\u0001CD001".toByteArray().copyInto(out, at); le(20).copyInto(out, at + 158); le(2048).copyInto(out, at + 166)
            entry("PS3_GAME", 21).copyInto(out, 20 * 2048); entry("USRDIR", 22).copyInto(out, 21 * 2048); entry("EBOOT.BIN;1", 23).copyInto(out, 22 * 2048); start.copyInto(out, 23 * 2048)
        }
        put("PS3/Open.iso", ps3("SCE\u0000".toByteArray())); put("PS3/Shut.iso", ps3(hex("7c78de29")))
        val said = organize("-Preview").substringAfter("Step 3 of 5").substringBefore("Step 5 of 5")
        fun part(title: String) = said.substringAfter(title, "").substringBefore("\n\n").replace("\r", "").also { assertTrue(it.isNotEmpty(), "no $title:\n$said") }
        val extract = part("EXTRACT THESE ARCHIVES (3)")
        for (one in listOf("packed.rar", "packed too.zip", "pair.zip")) assertTrue(one in extract, said)
        assertTrue("QXZ" in part("RENAME THESE FOLDERS (1)"), said); assertTrue("QXZ" in part("KEEP ONLY THE NEWEST UPDATE (1)"), said)
        assertTrue("Short.m3u" in part("ADD THE MISSING FILES (1)"), said); assertTrue("nothing.gba" in part("REPLACE THESE FILES (1)"), said)
        assertTrue("Shut.iso" in part("DECRYPT THESE DISCS (1)"), said)
        for (fine in listOf("Open.iso", "fine.zip", "board.7z", "Named Well")) assertTrue(fine !in said, "$fine:\n$said")
        // Nothing to put right is said as well. An archive that has to be extracted never moves, whatever it is named for.
        organize("-Answer", "Switch=switch", "-Answer", "ARCADE=arcade")
        assertTrue(File(pile, "Switch/packed.rar").exists() && File(pile, "Switch/packed too.zip").exists() && File(roms, "arcade/board.7z").exists() && File(roms, "gba/fine.zip").exists())
        pile.deleteRecursively(); put("GBA/Good.gba", gba + 9)
        assertTrue("No problems found" in organize("-Preview"))
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer keeps a 3DS game's updates and DLC with it`() {
        // An update and DLC of a 3DS game say so themselves, and go with it.
        fun title(kind: String) = bytes(0x3000, 0 to hex("20200000000000000000000000000000000b0000"), 0x2040 + 0x18C to hex(kind + "0018f100"))
        put("N3DS/Dragon.cci", bytes(4096, 0x100 to "NCSD".toByteArray(), 0x108 to hex("00f1180000000400"))); put("N3DS/one.cia", title("0004000e")); put("N3DS/two.cia", title("0004008c")); put("N3DS/lost.cia", bytes(0x3000, 0 to hex("20200000000000000000000000000000000b0000"), 0x2040 + 0x18C to hex("0004000e00aaaa00")))
        val said = organize()
        assertEquals(sortedSetOf("3ds/Dragon/Dragon.cci", "3ds/Dragon/update/one.cia", "3ds/Dragon/dlc/two.cia"), tree(roms), said)
        assertTrue(Regex("ADD THE MISSING FILES \\(1\\)[^(]*lost.cia").containsMatchIn(said), said)
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer says where RomM is once the games are there`() {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/api/heartbeat") { it.responseHeaders.add("Content-Type", "application/json"); it.sendResponseHeaders(200, 0); it.responseBody.use { out -> out.write("{\"SYSTEM\":{\"VERSION\":\"5.5.2\"}}".toByteArray()) } }
        val root = File(home, "a server").apply { mkdirs() }; val library = File(root, "library/roms").apply { mkdirs() }; val port = server.address.port
        val desktop = File(root, "desktop").apply { mkdirs() }; val shortcut = File(desktop, "RomM.url")
        File(root, "docker-compose.yml").writeText("services:\n  romm:\n    ports:\n      - \"$port:8080\"\n")
        fun move(n: Int): String { put("GBA/Game $n.gba", gba + n.toByte()); return run("-Source", pile.path, "-Library", library.path, "-Yes", "-Desktop", desktop.path) }
        server.start()
        val on = move(1); assertTrue("at http://localhost:$port" in on, on)
        // The way back once the window is closed. One that is there is not replaced, nor called right when it is not.
        assertTrue("URL=http://localhost:$port" in shortcut.readText() && "RomM shortcut on your Desktop" in on, on)
        shortcut.writeText("[InternetShortcut]\r\nURL=http://elsewhere:1\r\n")
        server.stop(0)
        // Not running: how to start it, by the setup file when it is there.
        val off = move(2); assertTrue("RomM did not answer at http://localhost:$port" in off && "Docker Desktop" in off && "is running on this PC" !in off, off)
        assertTrue("elsewhere" in shortcut.readText() && "shortcut" !in off, off)
        val starter = File(root, "PixelRelay-Server-Setup.cmd").apply { writeText("") }
        val again = move(3); assertTrue("Double-click ${starter.path}" in again, again)
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer moves nothing in a preview, and undoes a run`() {
        put("a/One.gba", gba); put("b/Two (Disc 1).chd", disc("cd.chd")); put("b/Two (Disc 2).chd", disc("cd.chd") + 1); put("deep/${"n".repeat(120)}/${"m".repeat(110)}.gba", gba + 3)
        val before = pile.walk().filter { it.isFile }.associate { it.relativeTo(pile).path to it.readBytes().toList() }
        organize("-Preview")
        assertEquals(emptyList(), roms.list()!!.toList()); assertEquals(before.keys, pile.walk().filter { it.isFile }.map { it.relativeTo(pile).path }.toSet())
        val said = organize()
        assertEquals(emptySet(), tree(pile), said); assertEquals(4, tree(roms).size)
        assertTrue("will be moved, not copied" in said && "undo only the most recent run" in said, said)
        run("-Undo", "-Yes")
        assertEquals(before, pile.walk().filter { it.isFile }.associate { it.relativeTo(pile).path to it.readBytes().toList() })
        assertEquals(emptyList(), roms.list()!!.toList())
    }

    /** Another program has the file open, and lets it be read and not moved. */
    private fun <T> held(file: File, work: () -> T): T = java.nio.channels.FileChannel.open(file.toPath(), java.nio.file.StandardOpenOption.READ, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE).use { work() }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer never undoes a copy that is the last there is`() {
        copies = true
        val one = put("a/One.gba", gba); put("a/Two.gba", gba + 3); organize(); assertEquals(setOf("gba/One.gba", "gba/Two.gba"), tree(roms))
        // The original of one is another game by now, of the same size.
        one.writeBytes(gba.copyOf().also { it[900] = (it[900] + 1).toByte() })
        val said = run("-Undo", "-Yes"); assertEquals(setOf("gba/One.gba"), tree(roms), said); assertContentEquals(gba, File(roms, "gba/One.gba").readBytes())
        // What was not undone can be, once the original is back.
        one.writeBytes(gba); run("-Undo", "-Yes"); assertEquals(emptySet(), tree(roms)); assertEquals(setOf("a/One.gba", "a/Two.gba"), tree(pile))
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer goes on after a copy that was cut off`() {
        copies = true
        put("a/One.gba", gba); File(roms, "gba").mkdirs(); File(roms, "gba/One.gba.pixelrelay-partial").writeBytes(gba.copyOf(100))
        organize(); assertEquals(setOf("gba/One.gba"), tree(roms)); assertContentEquals(gba, File(roms, "gba/One.gba").readBytes())
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer looks through every folder that was chosen`() {
        put("PS1/One.gba", gba); put("PS2/Two.gba", gba + 3)
        run("-Source", File(pile, "PS1").path, "-Source", File(pile, "PS2").path, "-Source", File(pile, "ps1").path, "-Library", roms.path, "-Yes")
        assertEquals(setOf("gba/One.gba", "gba/Two.gba"), tree(roms))
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer keeps the way back when a later run moves nothing`() {
        put("a/One.gba", gba); organize(); val stuck = put("nds2/deep/Two.gba", gba + 3)
        val said = held(stuck) { organize() }; assertTrue("nds2/deep/Two.gba" in tree(pile), said)
        run("-Undo", "-Yes"); assertEquals(setOf("a/One.gba", "nds2/deep/Two.gba"), tree(pile)); assertEquals(emptySet(), tree(roms))
    }

    @Test @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    fun `the game organizer knows a game that RomM has with its update, and one it has only some of`() {
        fun nsp(tag: Int) = "PFS0".toByteArray() + ByteArray(12) + ByteArray(4080) { (it * 5 + tag).toByte() }
        File(roms, "switch/Game/update").mkdirs(); File(roms, "switch/Game/Game.nsp").writeBytes(nsp(1)); File(roms, "switch/Game/update/U.nsp").writeBytes(nsp(2))
        File(roms, "switch/Other").mkdirs(); File(roms, "switch/Other/Other.nsp").writeBytes(nsp(5))
        put("Mine [0100ABC000120000].nsp", nsp(1)); put("Second/Second [0100ABC000340000].nsp", nsp(5)); put("Second/Second [0100ABC000340800][v65536].nsp", nsp(6))
        val before = tree(roms); val said = organize()
        assertEquals(before, tree(roms), said); assertTrue(Regex("Already in RomM +1 +1").containsMatchIn(said), said); assertTrue(Regex("Action needed +- +2").containsMatchIn(said), said)
    }
}

private const val ANOTHER_DRIVE = "Copy = ([IO.Path]::GetPathRoot(\$f.Path) -ne [IO.Path]::GetPathRoot(\$library))"
