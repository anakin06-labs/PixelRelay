package io.github.anakin06labs.pixelrelay.core

import org.tukaani.xz.LZMAInputStream
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater

/**
 * A disc image, read as the disc it holds, whatever way it is packed. Only the parts asked for are read and unpacked, so
 * looking into a disc of several gigabytes takes a few kilobytes of it. What a file is, is told by its first bytes.
 */
interface DiscImage : Closeable {
    val length: Long
    /** The bytes from [at] on. Throws when they are not there or cannot be unpacked. */
    fun read(at: Long, count: Int): ByteArray

    companion object {
        fun open(file: File): DiscImage {
            val disc = RandomAccessFile(OwnReads.of(file), "r")
            try {
                val magic = ByteArray(8).also { if (disc.length() >= 8) disc.readFully(it) }
                return when {
                    String(magic, Charsets.US_ASCII) == "MComprHD" -> ChdImage(disc)
                    String(magic, 0, 4, Charsets.US_ASCII) == "CISO" -> CsoImage(disc)
                    else -> PlainImage(disc)
                }
            } catch (failure: Throwable) { disc.close(); throw failure }
        }
    }
}

private class PlainImage(private val disc: RandomAccessFile) : DiscImage {
    override val length: Long = disc.length()
    override fun read(at: Long, count: Int) = ByteArray(count).also { disc.seek(at); disc.readFully(it) }
    override fun close() = disc.close()
}

/** An image packed in blocks of one size. The last block unpacked is kept, as what is asked for next is mostly in it. */
private abstract class PackedImage(protected val disc: RandomAccessFile) : DiscImage {
    protected abstract val blockSize: Int
    protected abstract fun block(index: Int): ByteArray
    private var last: Pair<Int, ByteArray>? = null

    override fun read(at: Long, count: Int): ByteArray {
        if (at < 0 || at + count > length) throw EOFException()
        val out = ByteArray(count)
        var done = 0
        while (done < count) {
            val index = ((at + done) / blockSize).toInt(); val from = ((at + done) % blockSize).toInt()
            val block = last?.takeIf { it.first == index }?.second ?: block(index).also { last = index to it }
            val part = minOf(count - done, blockSize - from)
            block.copyInto(out, done, from, from + part)
            done += part
        }
        return out
    }

    protected fun raw(at: Long, count: Int): ByteArray {
        if (count < 0 || at < 0 || at + count > disc.length()) throw EOFException()
        return ByteArray(count).also { disc.seek(at); disc.readFully(it) }
    }

    protected fun inflate(data: ByteArray, from: Int, count: Int, size: Int): ByteArray {
        val inflater = Inflater(true)
        try {
            // One more byte than there is: what the JDK asks of a stream without a header.
            inflater.setInput(data.copyOfRange(from, from + count) + 0)
            val out = ByteArray(size); var done = 0
            while (done < size) { val got = inflater.inflate(out, done, size - done); if (got == 0) throw IOException("cut short"); done += got }
            return out
        } finally { inflater.end() }
    }

    override fun close() = disc.close()

    companion object { const val LARGEST_BLOCK = 1 shl 20 }
}

/** `.cso`: a list of where each block starts, and the blocks, each deflated or kept as it is. */
private class CsoImage(disc: RandomAccessFile) : PackedImage(disc) {
    private val header = ByteBuffer.wrap(raw(0, 24)).order(ByteOrder.LITTLE_ENDIAN)
    override val length: Long = header.getLong(8)
    override val blockSize: Int = header.getInt(16)
    private val shift = header.get(21).toInt()

    init { if (header.get(20) > 1 || blockSize !in 2048..LARGEST_BLOCK || shift !in 0..15 || length !in 0..(1L shl 40)) throw IOException("not a known layout") }

    override fun block(index: Int): ByteArray {
        val ends = ByteBuffer.wrap(raw(24 + 4L * index, 8)).order(ByteOrder.LITTLE_ENDIAN)
        fun place(at: Int) = (ends.getInt(at).toLong() and 0x7fffffff) shl shift
        val size = minOf(blockSize.toLong(), length - index.toLong() * blockSize).toInt()
        val packed = raw(place(0), Math.toIntExact(place(4) - place(0)))
        return (if (ends.getInt(0) < 0) packed.copyOf(size) else inflate(packed, 0, packed.size, size)).copyOf(blockSize)
    }
}

/**
 * `.chd`, version 5, as chdman has made them since 2012. Blocks are packed with deflate, LZMA or Huffman codes; a CD's are packed
 * without what can be worked out again. FLAC, which is for sound, and Zstandard, which has to be asked for, are not unpacked: a disc whose
 * files are in such a block does not say which game it is.
 */
private class ChdImage(disc: RandomAccessFile) : PackedImage(disc) {
    private val header = ByteBuffer.wrap(raw(0, 124))
    private val codecs = List(4) { String(header.array(), 16 + 4 * it, 4, Charsets.ISO_8859_1) }
    override val length: Long = header.getLong(32)
    override val blockSize: Int = header.getInt(56)
    private val unit: Int = header.getInt(60)
    private val blocks: Int

    /** Of each block: how it is kept, where, and how long it is there. */
    private val kind: ByteArray
    private val place: LongArray
    private val size: IntArray

    init {
        if (header.getInt(12) != 5 || blockSize !in 512..LARGEST_BLOCK || unit !in 1..blockSize || length <= 0) throw IOException("not a known layout")
        val count = (length + blockSize - 1) / blockSize
        // A two-layer DVD in the smallest blocks chdman makes of one is under this.
        if (count > 8_000_000) throw IOException("not a disc")
        blocks = count.toInt()
        kind = ByteArray(blocks); place = LongArray(blocks); size = IntArray(blocks)
        val map = header.getLong(40)
        if (header.getInt(16) == 0) {
            val list = ByteBuffer.wrap(raw(map, Math.multiplyExact(blocks, 4)))
            for (index in 0 until blocks) { kind[index] = KEPT; place[index] = (list.getInt(4 * index).toLong() and 0xffffffffL) * blockSize; size[index] = blockSize }
        } else readMap(map)
    }

    private fun readMap(at: Long) {
        val head = ByteBuffer.wrap(raw(at, 16))
        val bits = Bits(raw(at + 16, head.getInt(0)))
        var next = head.getLong(2) and 0xffffffffffffL
        val sizeBits = head.get(12).toInt(); val sameBits = head.get(13).toInt(); val parentBits = head.get(14).toInt()
        val codes = Huffman.ofRuns(bits, 16, 8)
        var index = 0; var before = 0
        while (index < blocks) {
            val code = codes.next(bits)
            // The one it stands for, and how many more of it: two, or eighteen, and what is written.
            val again = when (code) {
                SAME_AS_LAST -> 3 + codes.next(bits)
                SAME_AS_LAST_LONG -> 19 + (codes.next(bits) shl 4) + codes.next(bits)
                else -> { before = code; 1 }
            }
            repeat(minOf(again, blocks - index)) { kind[index++] = before.toByte() }
        }
        var same = 0L
        for (i in 0 until blocks) when (kind[i].toInt()) {
            in 0..3 -> { size[i] = bits.read(sizeBits); bits.read(16); place[i] = next; next += size[i] }
            KEPT.toInt() -> { bits.read(16); size[i] = blockSize; place[i] = next; next += blockSize }
            COPY.toInt() -> { same = bits.long(sameBits); place[i] = same }
            COPY_LAST -> { place[i] = same; kind[i] = COPY }
            COPY_NEXT -> { place[i] = ++same; kind[i] = COPY }
            IN_PARENT -> { bits.long(parentBits); kind[i] = ELSEWHERE }
            else -> kind[i] = ELSEWHERE
        }
    }

    override fun block(index: Int): ByteArray {
        var at = index
        // A block that is the same as another names one before it, which is never a copy itself.
        if (kind[at] == COPY) at = place[at].takeIf { it in 0 until blocks }?.toInt() ?: throw IOException("no such block")
        if (kind[at] == KEPT) return raw(place[at], blockSize)
        if (kind[at] !in 0..3) throw IOException("kept in another file")
        val packed = raw(place[at], size[at])
        return when (val codec = codecs[kind[at].toInt()]) {
            "zlib" -> inflate(packed, 0, packed.size, blockSize)
            "lzma" -> lzma(packed, 0, packed.size, blockSize)
            "huff" -> { val bits = Bits(packed); val codes = Huffman.ofCodes(bits, 256, 16); ByteArray(blockSize) { codes.next(bits).toByte() } }
            "cdzl", "cdlz" -> {
                // The sectors of the block together, then what goes with them on a CD, which no file is in.
                val frames = blockSize / FRAME; val start = (frames + 7) / 8 + if (blockSize < 65536) 2 else 3
                var length = 0
                for (i in (frames + 7) / 8 until start) length = (length shl 8) or (packed[i].toInt() and 255)
                if (start + length > packed.size) throw EOFException()
                val sectors = if (codec == "cdzl") inflate(packed, start, length, frames * SECTOR) else lzma(packed, start, length, frames * SECTOR)
                ByteArray(blockSize).also { for (i in 0 until frames) sectors.copyInto(it, i * FRAME, i * SECTOR, (i + 1) * SECTOR) }
            }
            else -> throw IOException("packed with $codec")
        }
    }

    /** chdman leaves out LZMA's own header: always the usual settings, and no more to look back at than the block. */
    private fun lzma(data: ByteArray, from: Int, count: Int, size: Int): ByteArray =
        LZMAInputStream(ByteArrayInputStream(data, from, count), size.toLong(), LZMA_USUAL, maxOf(size, 4096)).use { stream -> ByteArray(size).also { DataInputStream(stream).readFully(it) } }

    private companion object {
        const val KEPT: Byte = 4
        const val COPY: Byte = 5
        const val IN_PARENT = 6
        const val SAME_AS_LAST = 7
        const val SAME_AS_LAST_LONG = 8
        const val COPY_LAST = 9
        const val COPY_NEXT = 10
        const val ELSEWHERE: Byte = 99
        const val LZMA_USUAL: Byte = 93
        /** A CD sector whole, and with what goes with it. */
        const val SECTOR = 2352
        const val FRAME = 2448
    }
}

/** Bits, highest first. Past the end there are only zeros. */
private class Bits(private val data: ByteArray) {
    private var at = 0L
    fun peek(count: Int): Int {
        var held = 0L; val first = (at shr 3).toInt()
        for (i in first until first + 4) held = (held shl 8) or (if (i < data.size) (data[i].toLong() and 255) else 0)
        return ((held shr (32 - (at and 7).toInt() - count)) and ((1L shl count) - 1)).toInt()
    }
    fun skip(count: Int) { at += count }
    /** Up to 24 bits. */
    fun read(count: Int): Int { if (count !in 0..24) throw IOException("not a known layout"); return if (count == 0) 0 else peek(count).also { skip(count) } }
    fun long(count: Int): Long { var out = 0L; var left = count; while (left > 0) { val part = minOf(left, 16); out = (out shl part) or read(part).toLong(); left -= part }; return out }
    val over: Boolean get() = at > data.size * 8L + 64
}

/** The codes of a `.chd`: the longest come first, counting from nothing. */
private class Huffman(lengths: IntArray, private val longest: Int) {
    /** For every run of [longest] bits, the code it starts with: its value, and its length in the low five bits. */
    private val table = IntArray(1 shl longest)

    init {
        val count = IntArray(longest + 1); for (length in lengths) count[length]++
        val start = IntArray(longest + 1); var at = 0
        for (length in longest downTo 1) { start[length] = at; at = (at + count[length]) shr 1 }
        lengths.forEachIndexed { value, length ->
            if (length == 0) return@forEachIndexed
            val from = start[length]++ shl (longest - length)
            for (i in from until minOf(table.size, from + (1 shl (longest - length)))) table[i] = (value shl 5) or length
        }
    }

    fun next(bits: Bits): Int {
        val found = table[bits.peek(longest)]
        if (found == 0 || bits.over) throw IOException("not a code")
        bits.skip(found and 31)
        return found shr 5
    }

    companion object {
        /** The lengths written one after another, with a mark before a run of the same. */
        fun ofRuns(bits: Bits, codes: Int, longest: Int): Huffman {
            val wide = if (longest >= 16) 5 else if (longest >= 8) 4 else 3
            val lengths = IntArray(codes); var at = 0
            while (at < codes) {
                var length = bits.read(wide); var again = 1
                if (length == 1) { length = bits.read(wide); if (length != 1) again = bits.read(wide) + 3 }
                if (length > longest) throw IOException("not a code")
                repeat(minOf(again, codes - at)) { lengths[at++] = length }
            }
            return Huffman(lengths, longest)
        }

        /** The lengths written in codes of their own. */
        fun ofCodes(bits: Bits, codes: Int, longest: Int): Huffman {
            val small = IntArray(24)
            small[0] = bits.read(3)
            val start = bits.read(3) + 1; var count = 0
            for (i in 1 until 24) if (i >= start && count != 7) { count = bits.read(3); small[i] = if (count == 7) 0 else count }
            val of = Huffman(small, 7)
            val runBits = 32 - Integer.numberOfLeadingZeros(codes - 9)
            val lengths = IntArray(codes); var at = 0; var last = 0
            while (at < codes) {
                val value = of.next(bits)
                if (value != 0) { last = value - 1; lengths[at++] = last; if (last > longest) throw IOException("not a code") }
                else { var again = bits.read(3) + 2; if (again == 9) again += bits.read(runBits); repeat(minOf(again, codes - at)) { lengths[at++] = last } }
            }
            return Huffman(lengths, longest)
        }
    }
}
