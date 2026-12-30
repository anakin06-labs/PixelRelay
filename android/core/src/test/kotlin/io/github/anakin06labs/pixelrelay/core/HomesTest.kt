package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** PR-FIND-2: a save is followed where its emulator writes it, game by game. */
class HomesTest {
    private val root = Files.createTempDirectory("homes").toFile()
    private val a = File(root, "a").apply { mkdirs() }
    private val b = File(root, "b").apply { mkdirs() }
    private val note = File(root, "book")
    private val keyOf = SaveRules::byName
    private fun tree(vararg homes: File = arrayOf(a, b), book: HomeBook = HomeBook(note)) = HomesTree(homes.map { it.path to FileTree(it) }, keyOf, book)
    private fun File.save(name: String, seed: Int, at: Long) = File(this, name).apply { writeBytes(ByteArray(50) { seed.toByte() }); setLastModified(at) }
    private fun File.says(name: String) = File(this, name).takeIf { it.isFile }?.readBytes()?.first()?.toInt()
    private val t = 1_800_000_000_000L
    private val all: (String, ByteArray) -> Boolean = { _, _ -> true }
    private val none: (String, ByteArray) -> Boolean = { _, _ -> false }

    @Test fun `of a game's files in two folders, the one its emulator wrote is the save, and other games stay where they are`() {
        a.save("One.sav", 1, t); a.save("Two.sav", 2, t); b.save("One.sav", 1, t + 60_000)
        val tree = tree()
        assertTrue(tree.settle(t + 50_000..t + 70_000).isEmpty(), "the same content is nothing to ask about")
        assertTrue(tree.seen("One")); assertFalse(tree.seen("Two"))
        b.save("One.sav", 7, t + 65_000)
        assertEquals(7, tree.files().let { tree.read("One.sav") }.first().toInt())
        assertEquals(2, tree.read("Two.sav").first().toInt())
        // Known again after the app was closed.
        assertEquals(7, tree().let { it.files(); it.read("One.sav") }.first().toInt())
    }

    @Test fun `a save that turns up in another folder is a save of its own, however new it is`() {
        a.save("One.sav", 1, t); b.save("One.sav", 9, t + 60_000)
        // Not written while the emulator was open: a copy, whatever its time.
        assertTrue(tree().settle(null).isEmpty()); assertEquals(1, tree().let { it.files(); it.read("One.sav") }.first().toInt())
        assertTrue(tree().settle(t..t + 10_000).isEmpty())
        assertEquals(setOf("One"), tree().settle(t + 50_000..t + 70_000))
        assertEquals(1, a.says("One.sav"), "the earlier file is left as it is")
    }

    /** One is saved in a and later, with the same content, in b: both are known to be this game's. */
    private fun inBoth(at: Long = t) {
        a.save("One.sav", 1, at); tree().apply { settle(at - 1..at + 1); keepLevel(setOf("One"), true, all) }
        b.save("One.sav", 1, at + 60_000); tree().apply { assertTrue(settle(at + 59_000..at + 61_000).isEmpty()); keepLevel(setOf("One"), true, all) }
    }

    @Test fun `a save known in both folders goes on from whichever its emulator writes`() {
        inBoth()
        val later = System.currentTimeMillis() + 100_000
        a.save("One.sav", 5, later)
        val tree = tree()
        assertTrue(tree.settle(later - 1..later + 1).isEmpty(), "the next version of a save known there")
        tree.files(); assertEquals(5, tree.read("One.sav").first().toInt())
        tree.keepLevel(setOf("One"), true, all); assertEquals(5, b.says("One.sav"))
        // Both written since they were the same: neither is the other's next version.
        a.save("One.sav", 6, later + 200_000); b.save("One.sav", 7, later + 300_000)
        assertEquals(setOf("One"), tree().settle(later + 299_000..later + 301_000))
        assertTrue(tree().settle(later + 299_000..later + 301_000).isEmpty(), "asked about once")
        assertEquals(2, tree().let { it.files(); it.copies("One") }.size)
    }

    @Test fun `a save is kept the same in every folder its emulator saves in, and a copy that is not known is left alone`() {
        inBoth(); a.save("Two.sav", 2, t); b.save("Two.sav", 9, t - 90_000); a.save("Three.sav", 3, t)
        val later = System.currentTimeMillis() + 100_000
        b.save("One.sav", 4, later)
        tree().apply { settle(later - 1..later + 1); keepLevel(setOf("One", "Two", "Three"), mayWrite = false, all) }
        assertEquals(1, a.says("One.sav"), "never under an open emulator")
        tree().keepLevel(setOf("One", "Two", "Three"), mayWrite = true, none)
        assertEquals(1, a.says("One.sav"), "a copy that is not known")
        tree().keepLevel(emptySet(), true, all); assertEquals(1, a.says("One.sav"), "not settled with the server")
        tree().keepLevel(setOf("One", "Two", "Three"), true, all)
        assertEquals(4, a.says("One.sav"))
        // Never saved there: the folder may be another emulator's too.
        assertEquals(9, b.says("Two.sav")); assertEquals(null, b.says("Three.sav"))
        // Deleted where it is read from: gone, and not brought back from the copy.
        File(b, "One.sav").delete()
        assertFalse("One.sav" in tree().files())
        // Moved to a new folder: found there, and a save of its own.
        val c = File(root, "c").apply { mkdirs() }; c.save("One.sav", 3, t)
        assertEquals(setOf("One"), tree(a, b, c).settle(null))
    }

    @Test fun `a save named srm and one named sav are the same save, on every device`() {
        fun named(folder: File) = NamedSaves(FileTree(folder))
        // One of each beside the games, a game with both, and copies kept below: only the saves are saves.
        a.save("One.srm", 1, t); a.save("Two.sav", 2, t); a.save("Three.srm", 3, t); a.save("Three.sav", 4, t); a.save("One.gba", 9, t)
        File(a, "backups").mkdirs(); a.save("backups/One.srm", 8, t)
        assertEquals(setOf("One.sav", "Two.sav", "Three.sav"), named(a).files().keys)
        assertEquals(1, named(a).read("One.sav").first().toInt()); assertEquals(4, named(a).read("Three.sav").first().toInt(), "the one it opens where both are there")
        // A folder of saves alone is read the same way: what is below it is no game's save.
        val own = File(b, "own").apply { mkdirs() }; own.save("Four.sav", 4, t); File(own, "pokedaisy-backups").mkdirs(); own.save("pokedaisy-backups/Four.backup-1.sav", 8, t); own.save("notes.txt", 1, t)
        assertEquals(setOf("Four.sav"), named(own).files().keys)
        // The other device has them the other way round. What is sent is the same, and each goes into the file that is there.
        b.save("One.sav", 1, t); b.save("Two.srm", 2, t)
        val sent = listOf(a, b).map { folder -> named(folder).let { tree -> tree.files(); SaveBundle.pack(mapOf("One.sav" to tree.read("One.sav"), "Two.sav" to tree.read("Two.sav"))) } }
        assertContentEquals(sent[0], sent[1])
        named(a).write("One.sav", ByteArray(50) { 5 }); named(b).write("Two.srm", ByteArray(50) { 6 }); named(b).write("New.srm", ByteArray(50) { 7 })
        assertEquals(5, a.says("One.srm")); assertFalse(File(a, "One.sav").exists())
        assertEquals(6, b.says("Two.srm")); assertFalse(File(b, "Two.sav").exists()); assertEquals(7, b.says("New.sav"))
        // A game played in the emulator's own folder and beside the game, under the other ending.
        val both = HomesTree(listOf("b" to named(b), "a" to named(a)), SaveRules::namedForGame, HomeBook(null)) { false }
        a.save("One.srm", 9, t + 60_000)
        assertEquals(setOf("One"), both.settle(t + 59_000..t + 61_000)); both.files()
        assertEquals(9, both.read("One.sav").first().toInt())
    }

    @Test fun `a file the app wrote itself is not taken for the emulator's`() {
        a.save("One.sav", 1, t)
        val tree = tree(a)
        tree.keepLevel(setOf("One"), true, all)
        val now = System.currentTimeMillis()
        tree.files(); tree.write("One.sav", ByteArray(50) { 4 }); tree.keepLevel(setOf("One"), true, all)
        assertTrue(tree(a).settle(now - 5_000..now + 60_000).isEmpty()); assertFalse(tree(a).seen("One"))
        assertTrue(tree(a).writtenSince(now - 5_000).isEmpty())
        a.save("One.sav", 5, now + 30_000); assertEquals(setOf("One"), tree(a).writtenSince(now - 5_000))
        tree(a).settle(now - 5_000..now + 60_000); assertTrue(tree(a).seen("One"))
    }

    /** An emulator that lets nothing new be made in its folder. */
    private class Locked(private val inner: SaveTree) : SaveTree by inner {
        override fun write(path: String, data: ByteArray) { if (path !in inner.files()) throw MadeByEmulator(); inner.write(path, data) }
    }

    @Test fun `a save its emulator has to make the file for waits alone, and is put in once the file is there`() {
        val staging = File(root, "staging").apply { mkdirs() }; var closed = true
        a.save("Two.sav", 2, t)
        fun stage() = BundleStaging(Locked(FileTree(a)), staging, ".prsave", keyOf, { closed })
        val arrived = SaveBundle.pack(mapOf("One.sav" to ByteArray(50) { 8 }))
        stage().apply { pack { it }; File(staging, "One.prsave").writeBytes(arrived); assertTrue(unpack().isEmpty()); assertEquals(setOf("One.prsave"), waiting.keys); assertFalse(waiting.getValue("One.prsave")) }
        // The other game goes on.
        a.save("Two.sav", 3, t + 1); File(staging, "Two.prsave").delete()
        stage().apply { pack { it }; assertTrue(File(staging, "Two.prsave").isFile); assertEquals(setOf("One.prsave"), waiting.keys); unpack() }
        // The emulator has made its file, and is open: the file is not read as a save, and nothing is put under it.
        a.save("One.sav", 0, t); closed = false
        stage().apply { pack { it }; assertTrue(waiting.getValue("One.prsave")); assertContentEquals(arrived, File(staging, "One.prsave").readBytes()); unpack() }
        assertEquals(0, a.says("One.sav"))
        closed = true
        stage().apply { pack { it }; assertTrue(waiting.isEmpty()); unpack() }
        assertEquals(8, a.says("One.sav")); assertContentEquals(arrived, File(staging, "One.prsave").readBytes())
    }

    /** A folder kept in memory, by a clock the test moves. */
    private class Shelf(private val clock: () -> Long) : SaveTree {
        val held = mutableMapOf<String, Pair<ByteArray, Long>>()
        override val path = "shelf"
        override fun files() = held.mapValues { it.value.second }
        override fun read(path: String) = held.getValue(path).first
        override fun write(path: String, data: ByteArray) { held[path] = data to clock() }
        override fun delete(path: String) { held.remove(path) }
        fun value(path: String) = held[path]?.first?.let { it[0] * 256 + it[1] }
    }

    /** Whatever is played wherever: a save the emulator wrote is never replaced by one nobody has a copy of having been made. */
    @Test fun `on made-up play, no progress is ever replaced unasked`() {
        var asked = 0; var moved = 0
        for (seed in 1..2_000) {
            val dice = Random(seed); var now = t; var value = 0
            val shelves = (0 until 2 + dice.nextInt(2)).map { "$it" to Shelf { now } }
            val book = HomeBook(null)
            val kept = mutableSetOf<Int>(); val games = listOf("P", "Q")
            fun bytes(v: Int) = ByteArray(50).also { it[0] = (v / 256).toByte(); it[1] = (v % 256).toByte() }
            fun all() = shelves.flatMap { (_, shelf) -> games.mapNotNull { shelf.value("$it.sav") } }.toSet()
            repeat(30) {
                now += 100_000
                val game = games.random(dice); val shelf = shelves.random(dice).second
                val open = if (dice.nextInt(4) > 0) { value++; shelf.held["$game.sav"] = bytes(value) to now; now - 1_000..now + 1_000 } else null
                now += 10_000
                val before = all()
                val tree = HomesTree(shelves, keyOf, book)
                val apart = tree.settle(open); asked += apart.size
                // Before two saves are asked about, a version of each is kept.
                tree.files(); for (one in apart) for (copy in tree.copies(one)) kept += SaveBundle.unpack(copy).values.first().let { it[0] * 256 + it[1] }
                val files = tree.files()
                if (open != null) assertEquals(value, tree.read("$game.sav").let { it[0] * 256 + it[1] }, "seed $seed: what was just played is the save")
                // What a look reads it keeps a version of, whether or not it is then asked about.
                for (one in files.keys) kept += tree.read(one).let { it[0] * 256 + it[1] }
                if (dice.nextInt(5) == 0) return@repeat
                tree.keepLevel(games.toSet() - apart, dice.nextInt(3) > 0) { _, held -> SaveBundle.unpack(held).values.first().let { it[0] * 256 + it[1] } in kept }
                assertTrue((before - all()).all { it in kept }, "seed $seed: a save nobody has a copy of was replaced")
                if (all() != before) moved++
            }
        }
        assertTrue(asked > 100 && moved > 1_000, "the play has to reach both: asked $asked, moved $moved")
    }

    // ---- PR-SYNC-2: what a watch on a folder is told of this app's own writing (F146) ----

    @Test
    fun `the old save being taken away as this app puts the new one in its place is not news of the emulator`() {
        val folder = java.nio.file.Files.createTempDirectory("own").toFile(); val save = java.io.File(folder, "Own writing.srm")
        // A name no other test writes: what the app wrote is kept by name for some seconds, whichever test it was.
        val data = ByteArray(300) { 7 }
        // As the app replaces a save: noted, the old file gone for a moment, the new one in place.
        OwnWrites.wrote(save.path, data)
        kotlin.test.assertTrue(OwnWrites.named("Own writing.srm"), "the moment the old file is gone was taken for a write by the emulator")
        save.writeBytes(data); kotlin.test.assertTrue(OwnWrites.named("Own writing.srm"))
        // What the emulator writes over it, however soon, is news.
        save.writeBytes(ByteArray(300) { 8 }); kotlin.test.assertFalse(OwnWrites.named("Own writing.srm"), "a save written by the emulator was taken for this app's own")
        // And a file this app never wrote is always news, there or not.
        kotlin.test.assertFalse(OwnWrites.named("Never written.srm"))
    }
}
