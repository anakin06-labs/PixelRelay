package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Builds small, valid PS2 card images so the reader can be tested without anyone's real saves. */
internal object CardBuilder {
    private const val CLUSTER = 1024
    private const val CLUSTERS = 256
    private const val ALLOC = 3

    /** [games] maps a folder name to its files. [spare] adds the 16 bytes real card files carry after each page. */
    fun card(games: Map<String, Map<String, ByteArray>>, spare: Boolean = false): ByteArray {
        val clusters = Array(CLUSTERS) { ByteArray(CLUSTER) }
        val fat = IntArray(256) { -1 }
        var next = 0 // next free data cluster, relative to ALLOC

        fun store(bytes: ByteArray): Int {
            val count = maxOf(1, (bytes.size + CLUSTER - 1) / CLUSTER)
            val first = next
            for (i in 0 until count) {
                val part = bytes.copyOfRange(minOf(i * CLUSTER, bytes.size), minOf((i + 1) * CLUSTER, bytes.size))
                System.arraycopy(part, 0, clusters[ALLOC + next], 0, part.size)
                fat[next] = if (i == count - 1) -1 else (next + 1) or Int.MIN_VALUE
                next++
            }
            return first
        }

        fun entry(mode: Int, length: Int, cluster: Int, name: String): ByteArray {
            val e = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)
            e.putShort(0, mode.toShort()); e.putInt(4, length); e.putInt(0x10, cluster)
            // modified: 2026-12-12 16:18:39
            e.put(0x19, 39); e.put(0x1A, 18); e.put(0x1B, 16); e.put(0x1C, 12); e.put(0x1D, 12); e.putShort(0x1E, 2026)
            name.toByteArray(Charsets.ISO_8859_1).forEachIndexed { i, b -> e.put(0x40 + i, b) }
            return e.array()
        }

        fun directory(entries: List<ByteArray>) = entries.fold(ByteArray(0)) { all, e -> all + e }

        // Root comes first so it sits at cluster 0; its entries are filled in once the folders are stored.
        val rootSize = 2 + games.size
        val rootFirst = store(ByteArray(rootSize * 512))
        val rootEntries = mutableListOf(entry(0x8427, rootSize, 0, "."), entry(0x8427, 0, 0, ".."))
        for ((folder, files) in games) {
            val fileEntries = mutableListOf(entry(0x8427, 0, 0, "."), entry(0x8427, 0, 0, ".."))
            for ((name, content) in files) fileEntries += entry(0x8497, content.size, if (content.isEmpty()) -1 else store(content), name)
            rootEntries += entry(0x8427, fileEntries.size, store(directory(fileEntries)), folder)
        }
        val root = directory(rootEntries)
        for (i in 0 until (root.size + CLUSTER - 1) / CLUSTER) {
            val part = root.copyOfRange(i * CLUSTER, minOf((i + 1) * CLUSTER, root.size))
            System.arraycopy(part, 0, clusters[ALLOC + rootFirst + i], 0, part.size)
        }

        val head = ByteBuffer.wrap(clusters[0]).order(ByteOrder.LITTLE_ENDIAN)
        "Sony PS2 Memory Card Format ".toByteArray().forEachIndexed { i, b -> head.put(i, b) }
        head.putShort(0x28, 512); head.putShort(0x2A, 2); head.putShort(0x2C, 16)
        head.putInt(0x30, CLUSTERS); head.putInt(0x34, ALLOC); head.putInt(0x38, CLUSTERS - ALLOC); head.putInt(0x3C, rootFirst)
        head.putInt(0x50, 1) // the indirect table is cluster 1
        ByteBuffer.wrap(clusters[1]).order(ByteOrder.LITTLE_ENDIAN).putInt(0, 2) // the allocation table is cluster 2
        val table = ByteBuffer.wrap(clusters[2]).order(ByteOrder.LITTLE_ENDIAN)
        fat.forEachIndexed { i, value -> table.putInt(i * 4, value) }

        val out = java.io.ByteArrayOutputStream()
        for (cluster in clusters) for (page in 0 until 2) {
            out.write(cluster, page * 512, 512)
            if (spare) out.write(ByteArray(16))
        }
        return out.toByteArray()
    }
}

class Ps2CardTest {
    private val burnout = mapOf("BASLUS-21242-BR" to mapOf("icon.sys" to ByteArray(964) { 3 }, "save.dat" to ByteArray(3000) { (it % 200).toByte() }))
    private val gta = mapOf("BASLUS-20552GTA40000" to mapOf("icon.sys" to ByteArray(964) { 5 }, "empty" to ByteArray(0)))

    @Test
    fun `every game's saves are found, with their files`() {
        val card = Ps2Card(CardBuilder.card(burnout + gta))
        assertTrue(card.formatted)
        assertEquals(listOf("BASLUS-21242-BR", "BASLUS-20552GTA40000"), card.folders().map { it.name })
        val save = card.foldersOf("BASLUS-21242").single()
        assertEquals(listOf("icon.sys", "save.dat"), save.files.map { it.first })
        assertContentEquals(ByteArray(3000) { (it % 200).toByte() }, save.files[1].second)
        assertEquals("2026-12-12 16:18:39", save.modified)
        assertEquals(0, card.foldersOf("BASLUS-20552").single().files.single { it.first == "empty" }.second.size)
    }

    @Test
    fun `card files with spare bytes after each page read the same`() {
        val plain = Ps2Card(CardBuilder.card(burnout + gta))
        val spare = Ps2Card(CardBuilder.card(burnout + gta, spare = true))
        assertEquals(Ps2Card.fingerprint(plain.foldersOf("BASLUS-21242")), Ps2Card.fingerprint(spare.foldersOf("BASLUS-21242")))
    }

    @Test
    fun `a game's fingerprint changes only when that game's saves do`() {
        val before = Ps2Card(CardBuilder.card(burnout + gta))
        val played = mapOf("BASLUS-21242-BR" to mapOf("icon.sys" to ByteArray(964) { 3 }, "save.dat" to ByteArray(3000) { (it % 199).toByte() }))
        val after = Ps2Card(CardBuilder.card(played + gta))
        assertNotEquals(Ps2Card.fingerprint(before.foldersOf("BASLUS-21242")), Ps2Card.fingerprint(after.foldersOf("BASLUS-21242")))
        assertEquals(Ps2Card.fingerprint(before.foldersOf("BASLUS-20552")), Ps2Card.fingerprint(after.foldersOf("BASLUS-20552")))
    }

    @Test
    fun `a game with no save on the card has no fingerprint, and a blank card has no games`() {
        assertEquals(null, Ps2Card.fingerprint(Ps2Card(CardBuilder.card(gta)).foldersOf("BASLUS-21242")))
        val blank = Ps2Card(ByteArray(8_650_752) { 0xFF.toByte() })
        assertFalse(blank.formatted)
        assertEquals(emptyList(), blank.folders())
    }

    @Test
    fun `a real card, when one is available on this machine, lists its games`() {
        // Runs only when a developer points PIXELRELAY_TEST_CARD at a card file of their own.
        val real = System.getenv("PIXELRELAY_TEST_CARD")?.let(::File)?.takeIf { it.isFile } ?: return
        val card = Ps2Card(real.readBytes())
        assertTrue(card.formatted)
        assertTrue(card.folders().isNotEmpty())
        assertTrue(card.folders().all { it.files.isNotEmpty() })
    }
}
