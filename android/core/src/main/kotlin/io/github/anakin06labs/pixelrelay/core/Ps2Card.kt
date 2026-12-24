package io.github.anakin06labs.pixelrelay.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Reads a PlayStation 2 memory card image, enough to tell which games have saves on it and whether a
 * game's saves have changed. It never writes: changing a card is left to the server, which knows the
 * format in full.
 *
 * A card is one fixed-size file shared by every game. Each game keeps its saves in folders named after
 * the game's code, such as `BASLUS-21242...`.
 */
class Ps2Card(private val data: ByteArray) {
    /** One folder on the card: one game's save, or one of several a game keeps. */
    class SaveFolder(
        val name: String,
        /** The folder's own "last changed" time as the game wrote it: `yyyy-MM-dd HH:mm:ss`, by the console's clock. */
        val modified: String,
        /** The folder's files by name, in name order. */
        val files: List<Pair<String, ByteArray>>,
    ) {
        val sizeBytes: Int get() = files.sumOf { it.second.size }
        /** [modified] as a moment. The console keeps the time of Japan, wherever it is, and dates its cards by it. Null when it is no date. */
        val modifiedAtMillis: Long? get() = runCatching {
            java.time.LocalDateTime.parse(modified.replace(' ', 'T')).toInstant(java.time.ZoneOffset.ofHours(9)).toEpochMilli()
        }.getOrNull()
    }

    private val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)

    /** True when the file starts the way a formatted PS2 card does. A blank, unformatted card does not. */
    val formatted: Boolean = data.size >= 0x150 && String(data, 0, 28, Charsets.ISO_8859_1) == MAGIC

    /**
     * True for a card as the emulator makes one before anything has used it: every byte the same filler,
     * so there is nothing on it that could be lost. A file that is merely not understood is not blank.
     */
    val blank: Boolean = !formatted && data.isNotEmpty() && data.all { it == data[0] } && (data[0] == 0xFF.toByte() || data[0] == 0.toByte())

    private val pageLength = if (formatted) u16(0x28) else 512
    private val pagesPerCluster = if (formatted) u16(0x2A) else 2
    private val clusters = if (formatted) buffer.getInt(0x30) else 0
    private val allocOffset = if (formatted) buffer.getInt(0x34) else 0
    private val rootCluster = if (formatted) buffer.getInt(0x3C) else 0
    // Card files come with or without 16 spare bytes after each 512-byte page.
    private val rawPage = if (formatted && clusters > 0) data.size / (clusters * pagesPerCluster) else pageLength
    private val clusterSize = pageLength * pagesPerCluster

    /** Every save folder on the card. Empty for a blank card. */
    fun folders(): List<SaveFolder> {
        if (!formatted) return emptyList()
        return entries(rootCluster, null)
            .filter { it.exists && it.isDirectory && it.name != "." && it.name != ".." }
            .map { folder ->
                val files = entries(folder.cluster, folder.length)
                    .filter { it.exists && !it.isDirectory && it.name != "." && it.name != ".." }
                    .sortedBy { it.name }
                    .map { it.name to read(it.cluster, it.length) }
                SaveFolder(folder.name, folder.modified, files)
            }
    }

    /** The folders belonging to one game: those whose name starts with the game's code, such as `BASLUS-21242`. */
    fun foldersOf(saveTarget: String): List<SaveFolder> = folders().filter { it.name.startsWith(saveTarget) }

    private class Entry(val mode: Int, val length: Int, val cluster: Int, val modified: String, val name: String) {
        val exists get() = mode and 0x8000 != 0
        val isDirectory get() = mode and 0x0020 != 0
    }

    private fun entries(startCluster: Int, count: Int?): List<Entry> {
        val bytes = read(startCluster, null)
        val total = count ?: ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(4)
        val view = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return (0 until minOf(total, bytes.size / ENTRY)).map { i ->
            val at = i * ENTRY
            val name = bytes.copyOfRange(at + 0x40, at + 0x60).takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.ISO_8859_1)
            val modified = "%04d-%02d-%02d %02d:%02d:%02d".format(
                view.getShort(at + 0x1E).toInt() and 0xFFFF, bytes[at + 0x1D].toInt() and 0xFF, bytes[at + 0x1C].toInt() and 0xFF,
                bytes[at + 0x1B].toInt() and 0xFF, bytes[at + 0x1A].toInt() and 0xFF, bytes[at + 0x19].toInt() and 0xFF,
            )
            Entry(view.getShort(at).toInt() and 0xFFFF, view.getInt(at + 4), view.getInt(at + 0x10), modified, name)
        }
    }

    /** Follows a chain of clusters from [startCluster] and returns its bytes, cut to [length] when given. */
    private fun read(startCluster: Int, length: Int?): ByteArray {
        if (length == 0 || startCluster == END) return ByteArray(0)
        val out = java.io.ByteArrayOutputStream()
        var cluster = startCluster
        var guard = 0
        while (guard++ < clusters) {
            out.write(clusterBytes(allocOffset + cluster))
            if (length != null && out.size() >= length) break
            val next = fat(cluster)
            if (next == END || next and CHAINED == 0) break
            cluster = next and CHAINED.inv()
        }
        val all = out.toByteArray()
        return if (length != null && length < all.size) all.copyOf(length) else all
    }

    private fun fat(cluster: Int): Int {
        val perCluster = clusterSize / 4
        val indirectIndex = cluster / perCluster
        val indirectCluster = buffer.getInt(0x50 + (indirectIndex / perCluster) * 4)
        val fatCluster = ByteBuffer.wrap(clusterBytes(indirectCluster)).order(ByteOrder.LITTLE_ENDIAN).getInt((indirectIndex % perCluster) * 4)
        return ByteBuffer.wrap(clusterBytes(fatCluster)).order(ByteOrder.LITTLE_ENDIAN).getInt((cluster % perCluster) * 4)
    }

    private fun clusterBytes(cluster: Int): ByteArray {
        val out = ByteArray(clusterSize)
        for (page in 0 until pagesPerCluster) {
            val from = (cluster * pagesPerCluster + page) * rawPage
            if (from < 0 || from + pageLength > data.size) throw IllegalArgumentException("the card is damaged: a save points outside the card")
            System.arraycopy(data, from, out, page * pageLength, pageLength)
        }
        return out
    }

    private fun u16(at: Int) = buffer.getShort(at).toInt() and 0xFFFF

    companion object {
        /** The size of the 8 MB card every PS2 emulator makes. */
        const val NEW_SIZE = 8_650_752

        private const val MAGIC = "Sony PS2 Memory Card Format "
        private const val ENTRY = 512
        private const val END = -1 // 0xFFFFFFFF
        private const val CHAINED = Int.MIN_VALUE // 0x80000000

        /**
         * One game's saves reduced to bytes that change exactly when the saves do: for every file, its
         * folder and name, its length, and its content, in order. Used to compare two cards, or two
         * moments of one.
         */
        fun blobOf(folders: List<SaveFolder>): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            for (folder in folders.sortedBy { it.name }) {
                for ((name, content) in folder.files) {
                    out.write("${folder.name}/$name".toByteArray(Charsets.ISO_8859_1)); out.write(0)
                    out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(content.size).array())
                    out.write(content)
                }
            }
            return out.toByteArray()
        }

        private fun filesIn(blob: ByteArray): Map<String, ByteArray> {
            val files = LinkedHashMap<String, ByteArray>()
            var at = 0
            while (at < blob.size) {
                val end = (at until blob.size).firstOrNull { blob[it] == 0.toByte() } ?: break
                val name = String(blob, at, end - at, Charsets.ISO_8859_1)
                if (end + 5 > blob.size) break
                val length = ByteBuffer.wrap(blob, end + 1, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val from = end + 5
                if (length < 0 || from + length > blob.size) break
                files[name] = blob.copyOfRange(from, from + length)
                at = from + length
            }
            return files
        }

        /**
         * The parts of two versions of a game's saves that actually differ, as two byte runs to compare.
         * Files that are identical in both, such as a save's icon, are left out: they would make a
         * complete restart look like a small change.
         */
        fun changedParts(previousBlob: ByteArray, newBlob: ByteArray): Pair<ByteArray, ByteArray> {
            val before = filesIn(previousBlob)
            val after = filesIn(newBlob)
            val a = java.io.ByteArrayOutputStream()
            val b = java.io.ByteArrayOutputStream()
            for (name in (before.keys + after.keys).toSortedSet()) {
                val old = before[name]
                val new = after[name]
                if (old != null && new != null && old.contentEquals(new)) continue
                // Each file starts at the same place in both runs, so they are compared like for like.
                val width = maxOf(old?.size ?: 0, new?.size ?: 0)
                a.write((old ?: ByteArray(0)).copyOf(width))
                b.write((new ?: ByteArray(0)).copyOf(width))
            }
            return a.toByteArray() to b.toByteArray()
        }

        fun fingerprint(folders: List<SaveFolder>): String? = if (folders.isEmpty()) null
        else MessageDigest.getInstance("SHA-256").digest(blobOf(folders)).joinToString("") { "%02x".format(it) }
    }
}
