package io.github.anakin06labs.pixelrelay.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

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

    // ---- the two blocks a console keeps at the end of a card for a write that is under way ----

    /** The block with the new content, and the one with the note of which block it is for. A block is 16 pages. */
    const val COPY = 31
    const val NOTE = 30

    /** One game's save as [card] makes it, on a card with those two blocks, erased, and the check codes after each page where it has [spare] bytes. */
    fun console(games: Map<String, Map<String, ByteArray>>, spare: Boolean = true): ByteArray = card(games, spare).also { data ->
        val head = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        head.putInt(0x38, NOTE * 8 - ALLOC); head.putInt(0x40, COPY); head.putInt(0x44, NOTE); data[0x151] = 0x2B
        for (block in listOf(COPY, NOTE)) data.fill(0xFF.toByte(), block * block(data), (block + 1) * block(data)); codes(data)
    }

    /** How many bytes of the file a block takes. */
    fun block(data: ByteArray) = data.size / 32

    /** Writes the check codes of every page that is not erased. */
    fun codes(data: ByteArray, blocks: IntRange = 0..31) {
        if (block(data) != 16 * 528) return
        for (page in blocks.first * 16 until (blocks.last + 1) * 16) {
            val at = page * 528; if ((0 until 512).all { data[at + it] == 0xFF.toByte() }) continue
            for (part in 0 until 4) code(data, at + part * 128).copyInto(data, at + 512 + part * 3)
        }
    }

    /** The code of 128 bytes, as the console's own driver works it out: written here by itself, so that the app's is held against another. */
    private fun code(data: ByteArray, from: Int): ByteArray {
        var column = 0x77; var even = 0x7F; var odd = 0x7F
        for (i in 0 until 128) {
            val b = data[from + i].toInt() and 0xFF; fun odds(mask: Int) = Integer.bitCount(b and mask) and 1
            column = column xor (odds(0x55) or (odds(0x33) shl 1) or (odds(0x0F) shl 2) or (odds(0xAA) shl 4) or (odds(0xCC) shl 5) or (odds(0xF0) shl 6))
            if (odds(0xFF) == 1) { even = even xor (i.inv() and 0x7F); odd = odd xor i }
        }
        return byteArrayOf(column.toByte(), even.toByte(), odd.toByte())
    }

    /** [card] as an emulator leaves it that ended while [target] was being written, whose new content is as on [after]: the note is there on its first page, and on its second once the copy was whole. */
    fun unfinished(card: ByteArray, after: ByteArray, target: Int, whole: Boolean = true, number: Int = target): ByteArray = card.copyOf().also { data ->
        val size = block(data); after.copyInto(data, COPY * size, target * size, (target + 1) * size)
        for (page in 0..(if (whole) 1 else 0)) { val at = NOTE * size + page * size / 16; ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putInt(at, number) }
        codes(data, NOTE..NOTE)
    }

    /** What the console does with a card at the next start of any game, by its own driver: nothing without a note; the copy to its block with a whole one; then the note is erased. */
    fun atNextStart(card: ByteArray): ByteArray = card.copyOf().also { data ->
        val size = block(data); fun note(page: Int) = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getInt(NOTE * size + page * size / 16)
        if (note(0) == -1 && note(1) == -1) return@also
        if (note(1) != -1) data.copyInto(data, (note(0) and Int.MAX_VALUE) * size, COPY * size, (COPY + 1) * size)
        data.fill(0xFF.toByte(), NOTE * size, (NOTE + 1) * size)
    }
}
