package io.github.anakin06labs.pixelrelay.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads a PSP game's own code (such as `ULUS10025`) from its disc image. Save folders are named after it. */
object PspDisc {
    private const val SECTOR = 2048

    /** The game's code, or null when the file is not a plain disc image with one in it. */
    fun idOf(iso: File): String? = runCatching {
        RandomAccessFile(iso, "r").use { disc ->
            val volume = ByteArray(SECTOR).also { disc.seek(16L * SECTOR); disc.readFully(it) }
            if (String(volume, 1, 5, Charsets.US_ASCII) != "CD001") return null
            // The root folder's own entry sits inside the volume descriptor.
            var (sector, length) = extent(volume, 156)
            for (name in listOf("PSP_GAME", "PARAM.SFO")) {
                val folder = ByteArray(length.coerceAtMost(64 * SECTOR)).also { disc.seek(sector.toLong() * SECTOR); disc.readFully(it) }
                val found = entries(folder).firstOrNull { it.first.substringBefore(';').equals(name, ignoreCase = true) } ?: return null
                sector = found.second; length = found.third
            }
            val sfo = ByteArray(length.coerceAtMost(SECTOR * 8)).also { disc.seek(sector.toLong() * SECTOR); disc.readFully(it) }
            Sfo.read(sfo)["DISC_ID"]?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun extent(record: ByteArray, at: Int): Pair<Int, Int> {
        val buffer = ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN)
        return buffer.getInt(at + 2) to buffer.getInt(at + 10)
    }

    /** Each entry of a folder: its name, the sector it starts at, its length in bytes. */
    private fun entries(folder: ByteArray): List<Triple<String, Int, Int>> {
        val found = mutableListOf<Triple<String, Int, Int>>()
        var at = 0
        while (at < folder.size) {
            val size = folder[at].toInt() and 255
            // A zero length means the rest of this sector is padding: carry on at the next one.
            if (size == 0) { at = (at / SECTOR + 1) * SECTOR; continue }
            if (at + size > folder.size) break
            val nameLength = folder[at + 32].toInt() and 255
            val (sector, length) = extent(folder, at)
            found += Triple(String(folder, at + 33, nameLength, Charsets.US_ASCII), sector, length)
            at += size
        }
        return found
    }
}

/** The small table of facts (`PARAM.SFO`) every PSP disc and save folder carries. Only its text values are read. */
object Sfo {
    fun read(data: ByteArray): Map<String, String> = runCatching {
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.getInt(0) != 0x46535000) return emptyMap()
        val keys = buffer.getInt(8); val values = buffer.getInt(12); val count = buffer.getInt(16)
        (0 until count).mapNotNull { index ->
            val at = 20 + index * 16
            val format = buffer.getShort(at + 2).toInt() and 0xFFFF
            if (format != 0x0204 && format != 0x0004) return@mapNotNull null
            val keyAt = keys + (buffer.getShort(at).toInt() and 0xFFFF)
            val key = String(data, keyAt, (keyAt until data.size).first { data[it].toInt() == 0 } - keyAt, Charsets.US_ASCII)
            val length = buffer.getInt(at + 4)
            val valueAt = values + buffer.getInt(at + 12)
            key to String(data, valueAt, length, Charsets.UTF_8).substringBefore('\u0000')
        }.toMap()
    }.getOrDefault(emptyMap())
}

/**
 * A game's save folders as one file, so a save made of many files can be sent, kept and compared like a
 * save that is one file. It is a plain tar archive, so it can be opened by hand, written so that the same
 * folders always give the same bytes on every device: entries in name order, with no times and no owners.
 * That is what lets two devices tell "the same save" from "a changed save" by comparing the files.
 *
 * It is not a zip on purpose: the server works out a zip's checksum from what is inside it, not from the
 * file, so a zip sent by this app could never be recognised as the one it sent.
 */
object SaveBundle {
    private const val BLOCK = 512

    /** Every file under [folders] of [root], as `folder/path` to its bytes. */
    fun read(root: File, folders: List<String>): Map<String, ByteArray> = folders.sorted().flatMap { name ->
        File(root, name).walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath to it.readBytes() }.toList()
    }.toMap()

    fun pack(files: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        for ((name, data) in files.toSortedMap()) {
            val bytes = name.toByteArray(Charsets.UTF_8)
            require(bytes.size in 1..100) { "a file in the save has a name too long to pack: $name" }
            val header = ByteArray(BLOCK)
            bytes.copyInto(header)
            fun octal(value: Long, at: Int, width: Int) = value.toString(8).padStart(width - 1, '0').toByteArray().copyInto(header, at)
            octal(420, 100, 8); octal(0, 108, 8); octal(0, 116, 8)   // rw-r--r--, no owner
            octal(data.size.toLong(), 124, 12); octal(0, 136, 12)     // size; no time
            header[156] = '0'.code.toByte()
            "ustar\u000000".toByteArray(Charsets.ISO_8859_1).copyInto(header, 257)
            // The checksum is worked out with its own field filled with spaces.
            for (at in 148 until 156) header[at] = ' '.code.toByte()
            val sum = header.sumOf { it.toInt() and 255 }
            (sum.toString(8).padStart(6, '0') + "\u0000 ").toByteArray(Charsets.ISO_8859_1).copyInto(header, 148)
            out.write(header); out.write(data)
            out.write(ByteArray((BLOCK - data.size % BLOCK) % BLOCK))
        }
        out.write(ByteArray(BLOCK * 2))
        return out.toByteArray()
    }

    /** The files a bundle holds. A name that would land outside its folder is refused. */
    fun unpack(bundle: ByteArray): Map<String, ByteArray> {
        val files = linkedMapOf<String, ByteArray>()
        var at = 0
        while (at + BLOCK <= bundle.size) {
            if ((at until at + BLOCK).all { bundle[it].toInt() == 0 }) break
            fun text(from: Int, length: Int) = String(bundle, at + from, length, Charsets.UTF_8).substringBefore('\u0000')
            val name = text(0, 100).replace('\\', '/')
            val size = text(124, 12).trim().toInt(8)
            require(at + BLOCK + size <= bundle.size) { "the save is cut short" }
            if (bundle[at + 156].toInt().toChar().let { it == '0' || it.code == 0 }) {
                require(!name.startsWith("/") && name.split('/').none { it == ".." || it.isEmpty() } && '/' in name) { "the save holds a file it should not: $name" }
                files[name] = bundle.copyOfRange(at + BLOCK, at + BLOCK + size)
            }
            at += BLOCK + (size + BLOCK - 1) / BLOCK * BLOCK
        }
        return files
    }
}

/**
 * Keeps PPSSPP's save folders and their bundles in step, on this device.
 *
 * PPSSPP keeps a game's save as one or more folders named after the game's code. Each game's folders
 * are packed into one bundle in a staging folder, named after the game; the ordinary save sync then
 * works on the bundles, and a bundle the sync replaced is unpacked back over the game's folders.
 */
class PspStaging(private val savedata: File, private val staging: File) {
    /** The bundle each game's folders were packed into on this pass, and what its bytes were then. */
    private val packed = mutableMapOf<String, Pair<String, String>>()

    /** The game codes that have save folders: the first nine characters of each folder's name. */
    fun codes(): Map<String, List<String>> = savedata.listFiles().orEmpty().filter { it.isDirectory && it.name.length >= 9 }
        .groupBy({ it.name.take(9).uppercase() }, { it.name })

    /**
     * Packs every game's folders into its bundle, rewriting a bundle only when the save has changed.
     * [nameOf] gives the bundle's name for a game code: the game's own name when it is known.
     */
    fun pack(nameOf: (String) -> String) {
        staging.mkdirs()
        packed.clear()
        for ((code, folders) in codes()) {
            val files = SaveBundle.read(savedata, folders)
            if (files.isEmpty()) continue
            val bytes = SaveBundle.pack(files)
            val md5 = RommClient.md5(bytes)
            val target = File(staging, nameOf(code) + EXTENSION)
            if (!target.isFile || RommClient.md5(target.readBytes()) != md5) SyncRunner.writeSafely(target, bytes)
            // The bundle is as old as the newest file in the save, so "still being written" is judged by the save itself.
            val newest = folders.flatMap { File(savedata, it).walkTopDown().filter(File::isFile).map(File::lastModified).toList() }.maxOrNull() ?: 0
            if (newest > 0 && target.lastModified() != newest) target.setLastModified(newest)
            packed[target.name] = code to md5
        }
        // A bundle whose folders have gone from the device is removed, so the sync sees the save as gone too.
        for (stale in staging.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(EXTENSION) && it.name !in packed }) {
            if (stale.name in known()) stale.delete()
        }
        remember(packed.keys)
    }

    /**
     * Unpacks every bundle the sync changed or brought in since [pack], over the game's own folders.
     * Returns the names of the bundles unpacked.
     */
    fun unpack(): List<String> {
        val done = mutableListOf<String>()
        for (bundle in staging.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(EXTENSION) }) {
            val before = packed[bundle.name]
            val bytes = bundle.readBytes()
            if (before != null && before.second == RommClient.md5(bytes)) continue
            val files = SaveBundle.unpack(bytes)
            if (files.isEmpty()) continue
            // The folders this save is made of now replace the ones it was made of before, whole.
            val code = before?.first ?: files.keys.first().substringBefore('/').take(9).uppercase()
            for (old in codes()[code].orEmpty()) File(savedata, old).deleteRecursively()
            for ((name, data) in files) SyncRunner.writeSafely(File(savedata, name), data)
            done += bundle.name
        }
        if (done.isNotEmpty()) remember(staging.listFiles().orEmpty().filter { it.name.endsWith(EXTENSION) }.map { it.name }.toSet())
        return done
    }

    private val list = File(staging, ".bundles")
    private fun known(): Set<String> = runCatching { list.readLines().toSet() }.getOrDefault(emptySet())
    private fun remember(names: Set<String>) { runCatching { staging.mkdirs(); list.writeText(names.sorted().joinToString("\n")) } }

    companion object {
        /** The ending a bundle has. It is a tar archive, under a name the save scanner knows as a save. */
        const val EXTENSION = ".psp"
    }
}
