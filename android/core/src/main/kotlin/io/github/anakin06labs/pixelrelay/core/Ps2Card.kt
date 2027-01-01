package io.github.anakin06labs.pixelrelay.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Reads a PlayStation 2 memory card image, enough to tell which games have saves on it and whether a
 * game's saves have changed. It never writes a card's file: changing a card is left to the server, which knows the
 * format in full. A write the console has not finished is taken into account first, see [asSeen].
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
    fun folders(): List<SaveFolder> = foldersWhere { true }

    /** What the save folders on the card are called. It says so of a damaged save too, whose files cannot be read. */
    fun names(): List<String> = saveEntries().map { it.name }

    /** The save folders of these names. Only they are read, so that a damaged save is trouble for its own game and no other (PR-SAFE-6). */
    fun foldersWhere(wanted: (String) -> Boolean): List<SaveFolder> = saveEntries().filter { wanted(it.name) }.map { folder ->
        val files = entries(folder.cluster, folder.length)
            .filter { it.exists && !it.isDirectory && it.name != "." && it.name != ".." }
            .sortedBy { it.name }
            .map { it.name to read(it.cluster, it.length) }
        SaveFolder(folder.name, folder.modified, files)
    }

    private fun saveEntries(): List<Entry> = if (!formatted) emptyList() else entries(rootCluster, null).filter { it.exists && it.isDirectory && it.name != "." && it.name != ".." }

    /** The folders belonging to one game: those whose name starts with the game's code, such as `BASLUS-21242`. */
    fun foldersOf(saveTarget: String): List<SaveFolder> = foldersWhere { it.startsWith(saveTarget) }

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

    /**
     * This card with the contents of every save but the [wanted] ones wiped: what a copy of one game's save is kept as, for the
     * server takes a save only on a card. Nothing else is changed, so it is as good a card as this one.
     */
    fun only(wanted: (String) -> Boolean): ByteArray {
        val copy = data.copyOf()
        if (!formatted) return copy
        val (kept, others) = saveEntries().partition { wanted(it.name) }
        val stay = chain(rootCluster, null).toMutableSet()
        for (folder in kept + others) runCatching { stay += chain(folder.cluster, null) }
        for (folder in kept) for (file in entries(folder.cluster, folder.length)) if (file.exists && !file.isDirectory) stay += chain(file.cluster, file.length)
        // A page nothing was ever written to is all ones, on a card as in its file.
        for (folder in others) runCatching { entries(folder.cluster, folder.length).filter { it.exists && !it.isDirectory }.flatMap { chain(it.cluster, it.length) } }.getOrDefault(emptyList())
            .filter { it !in stay }.forEach { cluster ->
                val from = (allocOffset + cluster) * pagesPerCluster * rawPage
                if (from >= 0 && from + pagesPerCluster * rawPage <= copy.size) copy.fill(0xFF.toByte(), from, from + pagesPerCluster * rawPage)
            }
        return copy
    }

    /** The clusters of a chain, in order, as many as [length] bytes take when that is given. */
    private fun chain(startCluster: Int, length: Int?): List<Int> {
        if (length == 0 || startCluster == END) return emptyList()
        val out = mutableListOf<Int>()
        var cluster = startCluster
        while (out.size < clusters) {
            out += cluster
            if (length != null && out.size.toLong() * clusterSize >= length) break
            val next = fat(cluster)
            if (next == END || next and CHAINED == 0) break
            cluster = next and CHAINED.inv()
        }
        return out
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

        /**
         * The card as the console will see it at the next start of any game. Before a console writes a block it puts the new content into one
         * block kept for that, and the number of the block it is for into another: once before the copy, on that block's first page, and once
         * more after it, on its second. When the write is over, that note is erased. An emulator that ends in between leaves it open, and the console
         * finishes the write at its next start: with both numbers there the copy goes to its block, with the first alone the copy was not
         * whole and nothing goes anywhere; then the note is erased. A card that is read without this shows what is about to be replaced, and
         * one that is changed without it has a block of it put back afterward (PR-CARD-1, PR-SAFE-1).
         *
         * The same array when there is no note, and never changed itself. A note that cannot be trusted is not carried out: what the console
         * makes of it is not known, so the card cannot be read now, nothing is written to it, and nothing on it is called synced. The next start
         * of a game settles it.
         */
        fun asSeen(card: ByteArray): ByteArray {
            if (card.size < 0x154 || String(card, 0, 28, Charsets.ISO_8859_1) != MAGIC) return card
            val head = ByteBuffer.wrap(card).order(ByteOrder.LITTLE_ENDIAN); fun short(at: Int) = head.getShort(at).toInt() and 0xFFFF
            val page = short(0x28); val inCluster = short(0x2A); val inBlock = short(0x2C); val clusters = head.getInt(0x30)
            val copy = head.getInt(0x40); val note = head.getInt(0x44)
            if (page != 512 || inCluster <= 0 || inBlock < 2 || inBlock % inCluster != 0 || clusters <= 0) return card
            val pages = clusters.toLong() * inCluster; val raw = (card.size / pages).toInt(); val blocks = (pages / inBlock).toInt()
            // The two blocks lie behind the saves. A card on which they do not, or that has none, keeps no notes.
            val behind = (head.getInt(0x34).toLong() + head.getInt(0x38)) * inCluster
            if (raw != page && raw != page + SPARE || card.size.toLong() != pages * raw || copy == note) return card
            if (listOf(copy, note).any { it !in 1 until blocks || it.toLong() * inBlock < behind }) return card
            val size = inBlock * raw; val zeroes = card[0x151].toInt() and ERASES_TO_ZERO != 0
            // The console leaves the highest bit out of account.
            fun said(at: Int): Int? = head.getInt(note * size + at * raw).let { if (it == END || zeroes && it == 0) null else it and Int.MAX_VALUE }
            val first = said(0); val second = said(1)
            if (first == null && second == null) return card
            fun sure(block: Int, count: Int) = raw == page || (0 until count).all { codesFit(card, block * size + it * raw) }
            val trusted = first != null && (second == null || second == first) && first in 1 until blocks && first != copy && first != note && sure(note, 2) && (second == null || sure(copy, inBlock))
            require(trusted) { "the card has a write that was not finished, and what it is cannot be told" }
            return card.copyOf().also { seen ->
                if (second != null) card.copyInto(seen, first!! * size, copy * size, (copy + 1) * size)
                seen.fill(if (zeroes) 0 else 0xFF.toByte(), note * size, (note + 1) * size)
            }
        }

        /** Whether the check codes kept after a page are those of what is on it. A page that is erased has none. */
        private fun codesFit(card: ByteArray, at: Int): Boolean {
            if ((at until at + 512 + SPARE).all { card[it] == 0xFF.toByte() }) return true
            for (part in 0 until 4) {
                var column = 0x77; var even = 0x7F; var odd = 0x7F
                for (i in 0 until 128) {
                    val byte = card[at + part * 128 + i].toInt() and 0xFF; val code = CODES[byte]
                    column = column xor code; if (Integer.bitCount(byte) and 1 == 1) { even = even xor (i.inv() and 0x7F); odd = odd xor i }
                }
                val kept = at + 512 + part * 3
                if (card[kept] != column.toByte() || card[kept + 1] != even.toByte() || card[kept + 2] != odd.toByte()) return false
            }
            return true
        }
        /** What each byte adds to the first of the three codes: whether the bits under each of these masks are odd in number. */
        private val CODES = IntArray(256) { byte -> intArrayOf(0x55, 0x33, 0x0F, 0, 0xAA, 0xCC, 0xF0).foldIndexed(0) { at, all, mask -> all or ((Integer.bitCount(byte and mask) and 1) shl at) } }
        /** The bytes after each page of a card's file that has them: twelve of codes, four unused. */
        private const val SPARE = 16
        private const val ERASES_TO_ZERO = 0x10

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

        /** True when files are missing and the rest is as it was: something was lost, and nothing was played. */
        fun onlyLost(previousBlob: ByteArray, newBlob: ByteArray): Boolean {
            val before = filesIn(previousBlob)
            val after = filesIn(newBlob)
            return after.all { (name, data) -> before[name]?.contentEquals(data) == true } && (before - after.keys).values.any { !Suspicion.hasNoData(it) }
        }

        /** True when a game's saves hold nothing but filler. What every save has whatever is in it, its title and its icon, says nothing. */
        fun hasNoData(folders: List<SaveFolder>): Boolean {
            val files = folders.flatMap { it.files }
            val played = files.filter { (name, _) -> !name.equals("icon.sys", ignoreCase = true) && !name.endsWith(".ico", ignoreCase = true) && !name.endsWith(".icn", ignoreCase = true) }
            return played.ifEmpty { files }.all { (_, data) -> Suspicion.hasNoData(data) }
        }

        fun fingerprint(folders: List<SaveFolder>): String? = if (folders.isEmpty()) null
        else MessageDigest.getInstance("SHA-256").digest(blobOf(folders)).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Which of the cards in a PS2 emulator's folder are followed (PR-FIND-2.8): those its own settings have in its two slots, and
 * where nothing says so the standard ones, under the names every one of these emulators gives them. A card that belongs to one
 * game alone is not one of them, and neither is one that merely lies in the folder.
 */
object CardsInUse {
    private val STANDARD = listOf("mcd001.ps2", "mcd002.ps2")
    /** A card named after a disc: the emulator keeps one for each game. */
    private val OF_ONE_GAME = Regex("[A-Z]{4}-\\d{5}\\.ps2", RegexOption.IGNORE_CASE)

    /** The names of the cards in the slots, the first slot first. [settings] is the emulator's settings file, null where it has none that can be read. */
    fun names(settings: String?): List<String> {
        fun said(name: String) = settings?.let { Regex("(?m)^[ \\t]*$name[ \\t]*=[ \\t]*([^\\r\\n]*)").find(it) }?.groupValues?.get(1)?.trim()
        return STANDARD.mapIndexedNotNull { at, standard ->
            val slot = "Slot${at + 1}"
            if (said(slot + "_Enable").equals("false", ignoreCase = true)) null
            else said(slot + "_Filename")?.takeIf { it.isNotEmpty() && '/' !in it && !OF_ONE_GAME.matches(it) } ?: standard
        }.ifEmpty { STANDARD }.distinctBy { it.lowercase() }
    }

    /** Of the cards in the folder, by name, the ones that are followed. */
    fun of(cards: List<String>, settings: String?): List<String> = names(settings).mapNotNull { name -> cards.firstOrNull { it == name } ?: cards.firstOrNull { it.equals(name, ignoreCase = true) } }
}
