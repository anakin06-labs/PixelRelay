package io.github.anakin06labs.pixelrelay.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads a PSP game's own code (such as `ULUS10025`) from its disc image. Save folders are named after it. */
object PspDisc {
    private const val SECTOR = 2048

    /** The game's code, or null when the file is not a disc image with one in it. */
    fun idOf(iso: File): String? = fileOn(iso, "PSP_GAME", "PARAM.SFO")?.let { Sfo.read(it)["DISC_ID"] }?.takeIf { it.isNotBlank() }

    private val BOOT = Regex("BOOT2\\s*=\\s*cdrom0:\\\\?([A-Za-z]{4})_(\\d{3})\\.(\\d{2})", RegexOption.IGNORE_CASE)

    /** A PS2 game's code, `SLUS-21242`, from the program its disc says to start. Null when the file is not a disc image with one in it. */
    fun ps2(iso: File): String? = fileOn(iso, "SYSTEM.CNF")?.let { BOOT.find(String(it, Charsets.US_ASCII)) }?.destructured?.let { (letters, first, last) -> "${letters.uppercase()}-$first$last" }

    /** How a disc image may hold its sectors: each one's length, and where its data starts. Plain first, then a CD's own two, then those with what a compressed CD keeps beside each. */
    private val LAYOUTS = listOf(SECTOR to 0, 2352 to 16, 2352 to 24, 2448 to 0, 2448 to 16, 2448 to 24)

    /** The start of one file on a disc image, compressed or not, by the folders down to it. */
    private fun fileOn(iso: File, vararg path: String): ByteArray? = runCatching {
        DiscImage.open(iso).use { disc ->
            fun read(layout: Pair<Int, Int>, sector: Int, length: Int) = ByteArray(length).also {
                for (part in 0..(length - 1) / SECTOR) { disc.read((sector.toLong() + part) * layout.first + layout.second, minOf(SECTOR, length - part * SECTOR)).copyInto(it, part * SECTOR) }
            }
            // Looked for in the wrong layout, it may lie in a block that cannot be unpacked: then it is not that one.
            val layout = LAYOUTS.firstOrNull { disc.length >= 17L * it.first && runCatching { String(read(it, 16, 6), 1, 5, Charsets.US_ASCII) == "CD001" }.getOrDefault(false) } ?: return null
            val volume = read(layout, 16, SECTOR)
            // The root folder's own entry sits inside the volume descriptor.
            var (sector, length) = extent(volume, 156)
            for (name in path) {
                val folder = read(layout, sector, length.coerceAtMost(64 * SECTOR))
                val found = entries(folder).firstOrNull { it.first.substringBefore(';').equals(name, ignoreCase = true) } ?: return null
                sector = found.second; length = found.third
            }
            read(layout, sector, length.coerceAtMost(SECTOR * 8))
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
 * file, so a zip sent by this app could never be recognized as the one it sent.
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
            // A long path is split at a folder boundary: up to 155 bytes of folders, then up to 100 of the rest.
            val full = name.toByteArray(Charsets.UTF_8)
            val cut = if (full.size <= 100) -1 else name.indices.filter { name[it] == '/' }
                .firstOrNull { name.substring(it + 1).toByteArray(Charsets.UTF_8).size <= 100 && name.substring(0, it).toByteArray(Charsets.UTF_8).size <= 155 }
                ?: throw IllegalArgumentException("a file in the save has a name too long to pack: $name")
            val bytes = (if (cut < 0) name else name.substring(cut + 1)).toByteArray(Charsets.UTF_8)
            require(bytes.isNotEmpty()) { "a file in the save has no name" }
            val header = ByteArray(BLOCK)
            bytes.copyInto(header)
            if (cut >= 0) name.substring(0, cut).toByteArray(Charsets.UTF_8).copyInto(header, 345)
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

    fun isOne(data: ByteArray): Boolean = data.size >= BLOCK && String(data, 257, 5, Charsets.ISO_8859_1) == "ustar"

    /** The files a bundle holds. A name that would land outside its folder is refused. */
    fun unpack(bundle: ByteArray): Map<String, ByteArray> {
        val files = linkedMapOf<String, ByteArray>()
        var at = 0
        while (at + BLOCK <= bundle.size) {
            if ((at until at + BLOCK).all { bundle[it].toInt() == 0 }) break
            fun text(from: Int, length: Int) = String(bundle, at + from, length, Charsets.UTF_8).substringBefore('\u0000')
            val name = (text(345, 155).let { if (it.isEmpty()) "" else "$it/" } + text(0, 100)).replace('\\', '/')
            val size = text(124, 12).trim().toInt(8)
            require(at + BLOCK + size <= bundle.size) { "the save is cut short" }
            if (bundle[at + 156].toInt().toChar().let { it == '0' || it.code == 0 }) {
                require(!name.startsWith("/") && name.split('/').none { it == ".." || it == "." || it.isEmpty() }) { "the save holds a file it should not: $name" }
                files[name] = bundle.copyOfRange(at + BLOCK, at + BLOCK + size)
            }
            at += BLOCK + (size + BLOCK - 1) / BLOCK * BLOCK
        }
        return files
    }
}

/**
 * What a player would call a save kept as these files: the one file's own name, or the folder they are in. Several side
 * by side are named one after another, two at most and then how many more. Files that differ in their ending alone are
 * named once, with each ending. A folder with only a number says nothing, and what is in it is named instead; so does the
 * 3DS's extra data beside a save. Null when there are none.
 */
fun saveNameOf(paths: Collection<String>): String? {
    val own = paths.filterNot { it.startsWith("extdata/") || "/extdata/" in it }
    if (own.isNotEmpty() && own.size < paths.size) return saveNameOf(own)
    val split = paths.map { it.split('/').filter(String::isNotEmpty) }.filter { it.isNotEmpty() }
    if (split.size <= 1) return split.firstOrNull()?.last()
    val shared = split.minOf { it.size - 1 }.let { most -> (0 until most).takeWhile { at -> split.all { it[at] == split[0][at] } }.size }
    if (shared > 0 && split.all { it.size == shared + 1 } && !split[0][shared - 1].all(Char::isDigit)) return split[0][shared - 1]
    val at = split.groupBy { it[shared] }.toSortedMap()
    val numbered = at.keys.filter { name -> name.all(Char::isDigit) && at.getValue(name).all { it.size > shared + 1 } }
    if (numbered.isNotEmpty() && at.keys.all { it.substringBeforeLast('.') in numbered })
        return saveNameOf(numbered.flatMap { at.getValue(it) }.map { it.drop(shared + 1).joinToString("/") })
    val names = at.keys.groupBy { it.substringBeforeLast('.') }.values.map { alike -> alike.first() + alike.drop(1).joinToString("") { ", ." + it.substringAfterLast('.') } }
    return names.take(2).joinToString(", ") + if (names.size > 2) " +${names.size - 2}" else ""
}

/**
 * The place an emulator keeps its saves, as a tree of files. It may be an ordinary folder, or one only
 * reachable some other way; everything above this deals in paths below the tree's top, with forward slashes.
 */
interface SaveTree {
    /** For showing to the user. */
    val path: String

    /** Every file in the tree: its path, and when it was last changed. */
    fun files(): Map<String, Long>

    fun read(path: String): ByteArray

    fun write(path: String, data: ByteArray)

    fun delete(path: String)
}

/** The emulator lets nothing new be made in its folder: it has to make the file itself, by the game being started once. */
class MadeByEmulator : java.io.IOException("the emulator has to create this save first. Start the game once")

/** A tree that is an ordinary folder. */
class FileTree(private val root: File) : SaveTree {
    override val path: String get() = root.path
    override fun files(): Map<String, Long> = if (!root.isDirectory) emptyMap()
    else root.walkTopDown().filter { it.isFile }.associate { it.relativeTo(root).invariantSeparatorsPath to it.lastModified() }
    override fun read(path: String): ByteArray = OwnReads.of(File(root, path)).readBytes()
    override fun write(path: String, data: ByteArray) = SyncRunner.writeSafely(File(root, path), data)
    override fun delete(path: String) {
        val file = File(root, path)
        file.delete()
        // A folder left empty by this is removed too, up to the tree's top.
        var folder = file.parentFile
        while (folder != null && folder != root && folder.listFiles()?.isEmpty() == true) { folder.delete(); folder = folder.parentFile }
    }
}

/**
 * A tree seen under other names. Some emulators file a save under something that belongs to the device
 * and not to the game (a profile's number, made up when the emulator was first opened); a save kept under
 * those names would land where no other device looks. [shared] gives a file the name every device agrees
 * on, or null for a file that is nobody's; [local] gives back where that name lives on this device.
 */
class MappedTree(val inner: SaveTree, private val shared: (String) -> String?, private val local: (String) -> String?) : SaveTree {
    override val path: String get() = inner.path
    override fun files(): Map<String, Long> = inner.files().mapNotNull { (name, time) -> shared(name)?.let { it to time } }.toMap()
    private fun here(path: String) = local(path) ?: error("this device has nowhere to keep that save yet. Open the emulator once")
    override fun read(path: String): ByteArray = inner.read(here(path))
    override fun write(path: String, data: ByteArray) = inner.write(here(path), data)
    override fun delete(path: String) = inner.delete(here(path))
}

/**
 * Switch emulators of the yuzu family (Eden and its kin). A game's save is the folder
 * `<profile>/<title>` below [ROOT], where the profile's 32 characters are made up on each device. Saves
 * a game keeps for the whole console sit under a profile of all zeros. Shared names are
 * `<title>/user/...` and `<title>/device/...`, so a save lands in this device's own profile.
 */
object SwitchSaves {
    /** Where saves are, below the NAND folder or the user's own saves folder. Paths in a tree are below this. */
    const val ROOT = "user/save/0000000000000000"
    /** The list of profiles, below the NAND folder. */
    const val PROFILES = "system/save/8000000000000010/su/avators/profiles.dat"
    private const val NOBODY = "00000000000000000000000000000000"
    private val SAVE = Regex("^([0-9A-Fa-f]{32})/([0-9A-Fa-f]{16})/(.+)$")

    private val SHARED = Regex("^([0-9A-F]{16})/(user|device)/(.+)$")

    /** The profile saves are filed under: the first one in the emulator's own list of profiles. */
    fun profileOf(profiles: ByteArray): String? = runCatching {
        val buffer = ByteBuffer.wrap(profiles).order(ByteOrder.LITTLE_ENDIAN)
        (0 until 8).firstNotNullOfOrNull { index ->
            val at = 0x10 + index * 0xC8
            if (at + 16 > profiles.size) return@firstNotNullOfOrNull null
            val low = buffer.getLong(at); val high = buffer.getLong(at + 8)
            if (low == 0L && high == 0L) null else "%016X%016X".format(high, low)
        }
    }.getOrNull()

    /** The profile most of the saves in [paths] are under, for when the list of profiles cannot be read. */
    fun profileIn(paths: Collection<String>): String? =
        paths.mapNotNull { SAVE.find(it)?.groupValues?.get(1)?.uppercase() }.filter { it != NOBODY }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    fun shared(path: String, profile: String?): String? {
        val (user, title, rest) = SAVE.find(path)?.destructured ?: return null
        return when (user.uppercase()) {
            NOBODY -> "${title.uppercase()}/device/$rest"
            profile -> "${title.uppercase()}/user/$rest"
            else -> null
        }
    }

    fun local(path: String, profile: String?): String? {
        val (title, kind, rest) = SHARED.find(path)?.destructured ?: return null
        return if (kind == "device") "$NOBODY/$title/$rest" else profile?.let { "$it/$title/$rest" }
    }

    /** Which game a shared name belongs to: its title's sixteen characters. */
    fun keyOf(path: String): String? = SHARED.find(path)?.groupValues?.get(1)
}

/**
 * Keeps an emulator's own save files and their bundles in step, on this device. This is the one way any
 * emulator outside RetroArch is synced, whatever shape its saves have.
 *
 * Every file in the emulator's save tree belongs to one game, told by [keyOf] from the file's path (a
 * game's code in a folder name, a title's number, the file's own name). Each game's files are packed
 * into one bundle in a staging folder, named after the game; the ordinary save sync then works on the
 * bundles, with its versions, clashes and restores; and a bundle the sync replaced is unpacked back over
 * the game's files. A file [keyOf] does not claim is never touched.
 */
open class BundleStaging(
    private val tree: SaveTree,
    private val staging: File,
    private val extension: String,
    private val keyOf: (String) -> String?,
    /** Whether the emulator is closed, so that a save can be put in its folder. */
    private val mayWrite: () -> Boolean = { true },
    /**
     * True for an emulator that names a save after the game's file: a bundle then goes by that name, and the name inside it is
     * the one it was first sent under. The same game may be called otherwise on each device, and its save is one (PR-MATCH-1).
     */
    private val byGameName: Boolean = false,
) {
    /** The name each save goes by inside its bundle, where that is not the one it has here. */
    private val sentAs = File(staging, ".sent-as")
    private fun readSentAs(): Map<String, String> = runCatching { sentAs.readLines().filter { '\t' in it }.associate { it.substringBefore('\t') to it.substringAfter('\t') } }.getOrDefault(emptyMap())
    private fun noteSentAs(key: String, name: String) {
        val before = readSentAs()
        val now = if (name == key) before - key else before + (key to name)
        if (now != before) SyncRunner.writeSafely(sentAs, now.toSortedMap().entries.joinToString("\n") { it.key + "\t" + it.value }.toByteArray())
    }

    /** The same file of a save whose game is called [to] instead of [from]. */
    private fun renamed(path: String, from: String, to: String): String {
        val file = path.substringAfterLast('/')
        return if (from == to || !file.startsWith(from)) path else path.dropLast(file.length) + to + file.drop(from.length)
    }

    /** A save's files as they are here, under the names they go by in its bundle. */
    private fun asSent(key: String, files: Map<String, ByteArray>, names: Map<String, String> = readSentAs()): Map<String, ByteArray> =
        names[key]?.takeIf { byGameName }?.let { name -> files.mapKeys { renamed(it.key, key, name) } } ?: files

    /** A bundle made of one game's files as they lie here, as it would be in step with the server. */
    fun asSent(key: String, bundle: ByteArray): ByteArray = if (!byGameName || key !in readSentAs()) bundle else SaveBundle.pack(asSent(key, SaveBundle.unpack(bundle)))

    /** The game here a bundle is the save of: by the bundle's own name, where saves go by names. */
    private fun keyIn(bundle: String, files: Map<String, ByteArray>): String? {
        val inside = files.keys.firstNotNullOfOrNull(keyOf) ?: return null
        return if (byGameName) bundle.removeSuffix(extension) else inside
    }
    /**
     * The bundles that have arrived and are not in the emulator's folder yet (PR-FIND-2). True for one whose file is there and
     * waits only for the emulator to be closed; false for one the emulator has to make the file for first.
     */
    val waiting = mutableMapOf<String, Boolean>()

    /** The bundles that were not put in the folder, because the game was saved in since its files were read. Its files stay as they are. */
    val left = mutableListOf<String>()

    /** The game each bundle packed on this pass is the save of. */
    fun keyOfBundle(name: String): String? = packed[name]?.first
    fun bundleOf(key: String): String? = packed.entries.firstOrNull { it.value.first == key }?.key

    /** The bundle each game's files were packed into on this pass, and what its bytes were then. */
    private val packed = mutableMapOf<String, Pair<String, String>>()

    /** The games that have saves, each with its files. */
    fun games(): Map<String, List<String>> = tree.files().keys.mapNotNull { path -> keyOf(path)?.let { it to path } }.groupBy({ it.first }, { it.second })

    /**
     * Packs every game's files into its bundle, rewriting a bundle only when the save has changed.
     * [nameOf] gives the bundle's name for a game's key: the game's own name, or the key itself when the
     * game is not on this device. A save whose game has gone keeps the name it had: the save is still here,
     * and under another name it would look deleted.
     */
    /** Games whose save could not be made into one file on the last [pack], and why. The others are packed all the same. */
    val unpackable = mutableMapOf<String, String>()

    fun pack(nameOf: (String) -> String) {
        staging.mkdirs()
        packed.clear()
        unpackable.clear()
        waiting.clear()
        left.clear()
        finish()
        val times = tree.files()
        val names = readNames()
        val before = names.toMap()
        val aliases = readSentAs()
        for ((key, paths) in times.keys.mapNotNull { path -> keyOf(path)?.let { it to path } }.groupBy({ it.first }, { it.second })) {
            // Once named, always so: its record goes by the bundle. Two saves never share a bundle.
            val name = if (byGameName) key else names[key] ?: nameOf(key).takeIf { it != key }?.let { said -> (if (names.any { (other, taken) -> other != key && taken.equals(said, ignoreCase = true) }) "$said [$key]" else said).also { names[key] = it } } ?: key
            val target = File(staging, name.replace('/', '_') + extension)
            // The save that arrived is still to be put over these files: they are not this game's save.
            if (target.name in waiting) continue
            // A save that cannot be made into one file is that game's trouble only. A folder that cannot be read is everyone's, and is not caught here.
            val files = asSent(key, paths.associateWith(tree::read), aliases)
            val bytes = try { SaveBundle.pack(files) } catch (refused: IllegalArgumentException) { unpackable[key] = refused.message ?: "it could not be packed"; packed[target.name] = key to ""; continue }
            val md5 = RommClient.md5(bytes)
            if (!target.isFile || RommClient.md5(target.readBytes()) != md5) SyncRunner.writeSafely(target, bytes)
            // The bundle is as old as the newest file in the save, so "still being written" is judged by the save itself.
            val newest = paths.maxOf { times.getValue(it) }
            if (newest > 0 && target.lastModified() != newest) target.setLastModified(newest)
            packed[target.name] = key to md5
        }
        // A bundle whose files have gone from the device is removed, so the sync sees the save as gone too.
        for (stale in staging.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(extension) && it.name !in packed }) {
            if (stale.name in known()) stale.delete()
        }
        remember(packed.keys)
        if (names != before) writeNames(names)
    }

    /**
     * Unpacks every bundle the sync changed or brought in since [pack], over the game's own files.
     * Returns the names of the bundles unpacked.
     */
    fun unpack(): List<String> {
        val done = mutableListOf<String>()
        var refused: IllegalArgumentException? = null
        val names = readNames()
        val named = names.toMap()
        for (bundle in staging.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(extension) }) {
            val before = packed[bundle.name]
            // A game whose files could not be packed this time is left exactly as it is.
            if (before != null && before.first in unpackable) continue
            val bytes = bundle.readBytes()
            if (before != null && before.second == RommClient.md5(bytes)) continue
            val files = SaveBundle.unpack(bytes)
            if (files.isEmpty()) continue
            // Only what belongs to one game, by this emulator's own rule, is ever written or removed.
            val key = before?.first ?: keyIn(bundle.name, files) ?: continue
            // A save refused is refused whole, and is said once the others have been put in place.
            if (!ofOne(key, files)) { refused = refused ?: IllegalArgumentException("the save holds files that are not this game's"); continue }
            // Played since it was packed: what the emulator wrote is never written over (PR-SAFE-1). It is packed at the next look.
            val here = filesOf(key)
            val asPacked = if (before == null) here.isEmpty() else runCatching { RommClient.md5(SaveBundle.pack(asSent(key, here))) == before.second }.getOrDefault(false)
            if (!asPacked && !here.values.all(Suspicion::hasNoData)) { left += bundle.name; continue }
            // Noted before the first file is touched and crossed off after the last: a save of several files
            // that was stopped halfway is finished before anything is read from the folder again.
            owe(bundle.name, true, here)
            // One that its emulator has to make the file for waits, and holds up no other.
            try { place(key, files) } catch (none: MadeByEmulator) { waiting[bundle.name] = false; continue }
            owe(bundle.name, false)
            if (before == null && !byGameName) names[key] = bundle.name.removeSuffix(extension)
            done += bundle.name
        }
        if (names != named) writeNames(names)
        if (done.isNotEmpty()) remember(staging.listFiles().orEmpty().filter { it.name.endsWith(extension) }.map { it.name }.toSet())
        refused?.let { throw it }
        return done
    }

    /** Whether every file is of one game, and of this one where the files say which. */
    private fun ofOne(key: String, files: Map<String, ByteArray>): Boolean = files.keys.map(keyOf).distinct().singleOrNull()?.let { byGameName || it == key } == true

    private fun place(key: String, sent: Map<String, ByteArray>) {
        val files = asHere(key, sent)
        if (byGameName) noteSentAs(key, sent.keys.firstNotNullOf(keyOf))
        for (old in games()[key].orEmpty()) if (old !in files) tree.delete(old)
        for ((name, data) in files) tree.write(name, data)
    }

    /** A bundle's files under the names they have here. */
    private fun asHere(key: String, sent: Map<String, ByteArray>): Map<String, ByteArray> = if (byGameName) sent.keys.firstNotNullOf(keyOf).let { name -> sent.mapKeys { renamed(it.key, name, key) } } else sent

    private fun filesOf(key: String): Map<String, ByteArray> = games()[key].orEmpty().associateWith(tree::read)

    /**
     * Whether a file is byte for byte as it was when it was last packed: an emulator may write its save anew without a change
     * (PR-DISKO-1.9). False wherever that cannot be told.
     */
    fun asPacked(path: String): Boolean = runCatching {
        val key = keyOf(path) ?: return false; val name = if (byGameName) key else readNames()[key] ?: key
        val bundle = File(staging, name.replace('/', '_') + extension).takeIf { it.isFile } ?: return false
        val (inside, here) = asSent(key, mapOf(path to tree.read(path))).entries.single()
        SaveBundle.unpack(bundle.readBytes())[inside]?.contentEquals(here) == true
    }.getOrDefault(false)

    private val owed = File(staging, ".unpacking")
    /** What a game's files were when a save was begun to be put over them. Empty for a game that had none. */
    private fun wasHere(name: String) = File(staging, "$name.was")

    /** Whether a game was played since a save was begun to be put over its files: one of them is neither what it was nor what arrived. */
    private fun playedSince(name: String, key: String, sent: Map<String, ByteArray>): Boolean {
        val was = runCatching { wasHere(name).readBytes().let { if (it.isEmpty()) emptyMap() else SaveBundle.unpack(it) } }.getOrDefault(emptyMap())
        val arrived = asHere(key, sent)
        return filesOf(key).any { (path, data) -> !Suspicion.hasNoData(data) && was[path]?.contentEquals(data) != true && arrived[path]?.contentEquals(data) != true }
    }

    /**
     * Finishes an unpacking that was stopped halfway (the app was closed, the device slept, the folder
     * went away). Until it is finished the game's folder is part old save, part new, and must not be
     * read as if the user had played: it would be packed and sent as a save of its own.
     * When the user did play since, it is not finished: the files are read as they are, see [left].
     */
    private fun finish() {
        for (name in owing()) {
            val bundle = File(staging, name)
            val files = if (bundle.isFile) SaveBundle.unpack(bundle.readBytes()) else emptyMap()
            val key = keyIn(name, files)
            if (key != null && ofOne(key, files) && playedSince(name, key, files)) {
                left += name
                if (!byGameName) readNames().let { if (key !in it) { it[key] = name.removeSuffix(extension); writeNames(it) } }
            } else if (key != null && ofOne(key, files)) {
                val open = !mayWrite()
                val done = !open && try { place(key, files); true } catch (none: MadeByEmulator) { false }
                if (!done) { waiting[name] = open && games()[key].orEmpty().isNotEmpty(); packed[name] = key to RommClient.md5(bundle.readBytes()); continue }
            }
            owe(name, false)
        }
    }

    private fun owing(): List<String> = runCatching { owed.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
    private fun owe(name: String, on: Boolean, was: Map<String, ByteArray> = emptyMap()) {
        if (on) SyncRunner.writeSafely(wasHere(name), if (was.isEmpty()) ByteArray(0) else SaveBundle.pack(was))
        val now = owing().filter { it != name } + listOfNotNull(name.takeIf { on })
        runCatching { if (now.isEmpty()) owed.delete() else owed.writeText(now.joinToString("\n")) }
        if (!on) wasHere(name).delete()
    }

    /** The name each game's save was last known by. */
    private val named = File(staging, ".names")
    private fun readNames(): MutableMap<String, String> =
        runCatching { named.readLines().filter { '\t' in it }.associate { it.substringBefore('\t') to it.substringAfter('\t') } }.getOrDefault(emptyMap()).toMutableMap()

    private fun writeNames(names: Map<String, String>) { runCatching { SyncRunner.writeSafely(named, names.toSortedMap().entries.joinToString("\n") { it.key + "\t" + it.value }.toByteArray()) } }

    private val list = File(staging, ".bundles")
    private fun known(): Set<String> = runCatching { list.readLines().toSet() }.getOrDefault(emptySet())
    private fun remember(names: Set<String>) { runCatching { staging.mkdirs(); list.writeText(names.sorted().joinToString("\n")) } }
}

/** PPSSPP: a game's save is one or more folders whose names start with the game's nine-character code. */
class PspStaging(savedata: File, staging: File) : BundleStaging(FileTree(savedata), staging, EXTENSION, ::keyOf) {
    /** The game codes that have save folders. */
    fun codes(): Set<String> = games().keys

    companion object {
        /** The ending a PPSSPP bundle has. It is a tar archive, under a name the save scanner knows as a save. */
        const val EXTENSION = ".psp"

        private val CODE = Regex("^[A-Za-z]{4}[0-9]{5}")

        /** Codes of the same shape that no PSP game has: PlayStation 3 discs and downloads, and PlayStation Vita cards. */
        private val NOT_PSP = Regex("^(B[CL][A-Z]{2}|NP[A-Z][AB]|PCS[A-Z])", RegexOption.IGNORE_CASE)

        /**
         * A PSP save is a folder named after its disc's code, four letters and five digits. Any other folder is nobody's, and so
         * is one that carries another console's code of the same shape: a PlayStation 3 game kept as a folder is no PSP save.
         */
        fun keyOf(path: String): String? = path.substringBefore('/', "").takeIf { '/' in path }?.let { CODE.find(it)?.value?.uppercase() }?.takeIf { !NOT_PSP.containsMatchIn(it) }
    }
}

/** How each emulator outside RetroArch groups its save files by game, and how a game file says which game it is. */
object SaveRules {
    /** The ending every bundle has except PPSSPP's, which keeps the one it started with. */
    const val EXTENSION = ".prsave"

    private val N3DS = Regex("^Nintendo 3DS/[0-9a-f]{32}/[0-9a-f]{32}/title/00040000/([0-9a-f]{8})/data/.+", RegexOption.IGNORE_CASE)
    private val GCI = Regex("^GC/(?:USA|EUR|JAP)/Card [AB]/[0-9A-Za-z]{2}-([0-9A-Za-z]{4})-.+\\.gci$")

    private val N3DS_EXTRA = Regex("^Nintendo 3DS/[0-9a-f]{32}/[0-9a-f]{32}/extdata/00000000/00([0-9a-f]{6})/.+", RegexOption.IGNORE_CASE)

    /**
     * Azahar and Citra: below `sdmc`, a game's save is the `data` folder under its title's number. Many
     * games keep more beside it, in "extra data" filed under the same number without its last two
     * digits; that goes with the save, since a game may hold part of its progress there.
     */
    fun n3ds(path: String): String? = N3DS.find(path)?.groupValues?.get(1)?.lowercase()
        ?: N3DS_EXTRA.find(path)?.groupValues?.get(1)?.lowercase()?.let { it + "00" }

    /** Dolphin: a GameCube game's saves are files carrying its four-character code. A Wii game's are not looked after yet. */
    fun dolphin(path: String): String? = GCI.find(path)?.groupValues?.get(1)?.uppercase()

    private val N64 = Regex("^[^/]*-([0-9A-Fa-f]{64})\\.(?:eep|sra|fla|mpk|romsave)$")

    /**
     * melonDS: a game's save is one file named after the game file, ending `.sav`. It sits beside the
     * game, or in melonDS's own folder when the game was started from a front end melonDS had not
     * listed it for. Both places are looked at, each under a short name: the game is the file's own name.
     */
    fun melonDs(path: String): String? = path.substringAfter('/', "").takeIf { it.endsWith(".sav", ignoreCase = true) }?.substringAfterLast('/')?.dropLast(4)?.takeIf { it.isNotEmpty() }

    private val PEANUTS = Regex("^([0-9A-F]{16})(?:_device)?/.+$", RegexOption.IGNORE_CASE)

    /**
     * Peanuts Native: a folder for each game, named by its number, and one beside it for what the game keeps for every
     * user of the device. Working copies, locks and swaps it has not finished lie beside them and are its own; so are
     * the saves of a second user, whose folder is named by a number no other device has.
     */
    fun peanuts(path: String): String? = PEANUTS.find(path)?.groupValues?.get(1)?.uppercase()

    private val PEANUTS_SAVE = Regex("^((?:.*/)?[0-9A-F]{16})(?:_device)?/", RegexOption.IGNORE_CASE)

    /** The file Peanuts Native keeps beside a game's save, and beside nothing else it names by the game's number. */
    fun peanutsLock(path: String): String? = PEANUTS_SAVE.find(path)?.groupValues?.get(1)?.let { "$it.lock" }

    /** Gopher64: a game's saves are files that end with the game file's own fingerprint. */
    fun gopher64(path: String): String? = N64.find(path)?.groupValues?.get(1)?.uppercase()

    /** An emulator that keeps one save file per game, named after the game: the file's name is the game. */
    fun byName(path: String): String? = path.takeIf { '/' !in it && SaveScanner.SAVE_EXTENSIONS.any { end -> it.endsWith(end, ignoreCase = true) } }?.substringBeforeLast('.')

    /**
     * A folder that holds nothing but saves, each named after its game, whatever the system: a file of any
     * ending, or a folder of files, is the save of the game it is named for. For a front end that plays
     * several systems, where a DS save is one file and a 3DS save may be a folder.
     */
    fun namedForGame(path: String): String? {
        val first = path.substringBefore('/')
        if (first.isEmpty() || first.startsWith(".")) return null
        return if ('/' in path) first else first.substringBeforeLast('.', first).takeIf { it.isNotEmpty() }
    }
}

/** Reads which game a game file is, from the file itself, for the systems whose saves are filed by a code. */
object GameIds {
    /** A 3DS game's title number, as the eight characters its save folder is named: from a `.3ds` or `.cci` file. */
    fun n3ds(file: File): String? = runCatching {
        RandomAccessFile(OwnReads.of(file), "r").use { rom ->
            val head = ByteArray(0x110).also { rom.readFully(it) }
            if (String(head, 0x100, 4, Charsets.US_ASCII) != "NCSD") return null
            "%08x".format(ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN).getInt(0x108))
        }
    }.getOrNull()

    /**
     * A Switch game's number, from the `.nup` that Peanuts Native makes of it and plays: a list of what is in the file,
     * the game, its update and its add-ons, each with its number, in no fixed order. An update's number is its game's
     * with 800 at the end.
     */
    fun nup(file: File): List<String> = runCatching {
        RandomAccessFile(OwnReads.of(file), "r").use { game ->
            val head = ByteArray(0x80).also { game.readFully(it) }
            val fields = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            if (fields.getInt(0) != 0x0150554E) return emptyList()
            val count = fields.getInt(0x48).takeIf { it in 1..4096 } ?: return emptyList()
            game.seek(fields.getLong(8) + 0x30)
            val list = ByteBuffer.wrap(ByteArray(count * 0x40).also { game.readFully(it) }).order(ByteOrder.LITTLE_ENDIAN)
            val parts = (0 until count).map { list.getLong(it * 0x40) to list.get(it * 0x40 + 0x18).toInt() }
            parts.filter { it.second == 0 }.ifEmpty { parts.filter { it.second == 1 } }.map { "%016X".format(it.first and 0xFFFL.inv()) }.distinct()
        }
    }.getOrDefault(emptyList())

    private val TITLE_IN_NAME = Regex("\\[(01[0-9A-Fa-f]{14})]")

    /**
     * A Switch game's title number. A game bought as a download carries a ticket named by it, which is
     * read from the file; otherwise it is taken from the file's name, where it is by custom written in
     * square brackets. An update's or add-on's number is turned back into the game's own.
     */
    fun switch(file: File): String? {
        val ticket = runCatching {
            RandomAccessFile(OwnReads.of(file), "r").use { rom ->
                val head = ByteArray(16).also { rom.readFully(it) }
                if (String(head, 0, 4, Charsets.US_ASCII) != "PFS0") return@use null
                val buffer = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
                val count = buffer.getInt(4); val names = buffer.getInt(8)
                if (count !in 1..4096 || names !in 1..1_000_000) return@use null
                rom.seek(16L + count * 24L)
                val table = ByteArray(names).also { rom.readFully(it) }
                String(table, Charsets.US_ASCII).split('\u0000').firstOrNull { it.endsWith(".tik", ignoreCase = true) && it.length >= 20 }?.take(16)
            }
        }.getOrNull()
        val found = (ticket?.takeIf { id -> id.all { it.isLetterOrDigit() } } ?: TITLE_IN_NAME.find(file.name)?.groupValues?.get(1))?.uppercase() ?: return null
        // A game's own number ends in 000; its update's in 800; its add-ons' sit just above.
        return if (found.endsWith("000")) found else found.take(13) + "000"
    }

    /** A game file's checksum, as eight characters. Of the game inside, for one that is zipped: its archive says it without unpacking. */
    fun checksum(file: File): String? = runCatching {
        if (file.extension.equals("zip", ignoreCase = true)) return java.util.zip.ZipFile(OwnReads.of(file)).use { zip -> zip.entries().toList().filter { !it.isDirectory }.maxByOrNull { it.size }?.crc }?.let { "%08x".format(it) }
        val sum = java.util.zip.CRC32(); val block = ByteArray(1 shl 18)
        OwnReads.of(file).inputStream().use { stream -> while (true) { val got = stream.read(block); if (got < 0) break; sum.update(block, 0, got) } }
        "%08x".format(sum.value)
    }.getOrNull()

    /** An N64 game's fingerprint, as Gopher64 names its saves by: the SHA-256 of the game in its natural byte order. */
    fun n64(file: File): String? = runCatching {
        if (file.length() !in 4096..(128L shl 20)) return null
        val data = OwnReads.of(file).readBytes()
        when ((data[0].toInt() and 255 shl 24) or (data[1].toInt() and 255 shl 16) or (data[2].toInt() and 255 shl 8) or (data[3].toInt() and 255)) {
            0x80371240.toInt() -> Unit
            0x37804012 -> for (i in 0 until data.size - 1 step 2) { val t = data[i]; data[i] = data[i + 1]; data[i + 1] = t }
            0x40123780 -> for (i in 0 until data.size - 3 step 4) { val a = data[i]; val b = data[i + 1]; data[i] = data[i + 3]; data[i + 1] = data[i + 2]; data[i + 2] = b; data[i + 3] = a }
            else -> return null
        }
        java.security.MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02X".format(it) }
    }.getOrNull()

    /** A GameCube or Wii game's four-character code: from a plain disc image, or from Dolphin's compressed ones. */
    fun dolphin(file: File): String? = runCatching {
        RandomAccessFile(OwnReads.of(file), "r").use { rom ->
            val head = ByteArray(0x60).also { rom.readFully(it) }
            val at = if (String(head, 0, 3, Charsets.US_ASCII).let { it == "RVZ" || it == "WIA" }) 0x58 else 0
            String(head, at, 4, Charsets.US_ASCII).takeIf { code -> code.all { it.isLetterOrDigit() } }?.uppercase()
                // The first four letters of a disc kept in that form, whatever its file is called: no game's code.
                ?.takeIf { it != "CISO" }
        }
    }.getOrNull()
}
