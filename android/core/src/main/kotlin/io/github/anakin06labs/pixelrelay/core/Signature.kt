package io.github.anakin06labs.pixelrelay.core

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * The short signature of a file (PR-MATCH-1): its size, and a checksum of five pieces of it, from its start to its end. A small
 * file is one piece, the whole of it. It is the same for the same contents, whatever the file is called and wherever it is.
 */
data class Signature(val sizeBytes: Long, val pieces: List<String>) {
    /** In one short text, for a record. */
    val text: String get() = "$sizeBytes-" + sha1(pieces.joinToString(",").toByteArray())

    companion object {
        const val PIECE = 64 * 1024

        /** Where each piece starts in a file of this size. */
        fun starts(size: Long): List<Long> = if (size <= 5L * PIECE) listOf(0L) else listOf(0L, size / 4, size / 2, size / 4 * 3, size - PIECE)
        fun lengthOf(size: Long): Int = if (size <= 5L * PIECE) size.toInt() else PIECE

        fun sha1(data: ByteArray): String = MessageDigest.getInstance("SHA-1").digest(data).joinToString("") { "%02x".format(it) }

        fun of(file: File): Signature = RandomAccessFile(OwnReads.of(file), "r").use { open ->
            val size = open.length()
            Signature(size, starts(size).map { at -> ByteArray(lengthOf(size)).also { open.seek(at); open.readFully(it) }.let(::sha1) })
        }

        /** The checksum of a whole file, read a little at a time: a disc image does not fit in memory. */
        fun md5(file: File): String {
            val digest = MessageDigest.getInstance("MD5")
            OwnReads.of(file).inputStream().use { input -> val buffer = ByteArray(1024 * 1024); while (true) { val read = input.read(buffer); if (read < 0) break; digest.update(buffer, 0, read) } }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/**
 * What was read of files here and on the server, so that none is read twice. A file here goes by its path, size and time: one
 * that was changed or replaced is read again. Lines of text: what it is of, a tab, what was read.
 */
class SignatureBook(private val file: File) {
    private val known: MutableMap<String, String> = runCatching {
        file.readLines().mapNotNull { row -> row.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap(LinkedHashMap())
    }.getOrDefault(LinkedHashMap())
    private var dirty = false

    @Synchronized operator fun get(key: String): String? = known[key]
    @Synchronized fun remove(key: String) { if (known.remove(key) != null) dirty = true }
    @Synchronized operator fun set(key: String, value: String) { if (known[key] != value) { known[key] = value; dirty = true } }

    /** Forgets what was read of files here that are gone or have changed, and of games the server no longer has. */
    @Synchronized fun keep(wanted: (String) -> Boolean) { if (known.keys.retainAll { wanted(it) }) dirty = true }

    @Synchronized fun persist() {
        if (!dirty) return
        runCatching { SyncRunner.writeSafely(file, known.entries.joinToString("\n") { it.key + "\t" + it.value }.toByteArray()); dirty = false }
    }
}

/** The part of the server that says what is in a game's files there. */
interface ServerFiles {
    fun files(romId: Long): List<RemoteFile>
    /** A piece of a game's file. [file] is null for a game that is one plain file. */
    fun piece(rom: RemoteRom, file: RemoteFile?, from: Long, length: Int): ByteArray
}

/** What is known of a game file here against the server's games. */
sealed interface Tie {
    /**
     * The server has this very game: the same contents. [whole] is false when it holds only some of the game's files. [sure] is
     * false while only pieces of it have been compared and the rest is still to be read: no save goes either way on that (PR-MATCH-1).
     */
    data class Same(val rom: RemoteRom, val whole: Boolean = true, val sure: Boolean = true) : Tie
    /** Every game there that could have been this one was looked at, and none is. */
    object NotThere : Tie
    /** It could not be told now: the server, or the file, could not be read. */
    object Unknown : Tie
}

/** Whether a game of the server's is on this device. */
sealed interface Presence {
    data class Here(val game: LocalGame, val sure: Boolean = true) : Presence
    object NotHere : Presence
    object Unknown : Presence
}

/**
 * Which of the server's games a game file here is (PR-MATCH-1). It is told by the contents and by nothing else. A name only
 * says which one to look at first.
 *
 * It is worked out for a game when it is asked for: when the game has a save here or on the server. Nothing goes through the
 * whole library. What was found is kept until the file changes or the server no longer has the game.
 */
class Ties(private val links: LinkLedger, private val book: SignatureBook, private val server: ServerFiles, private val clock: () -> Long = System::currentTimeMillis) : Tied {
    private var games: List<LocalGame>? = null
    private var there: Map<String, List<RemoteRom>> = emptyMap()
    private var byId: Map<Long, RemoteRom> = emptyMap()

    /** Whether anything was learned since this was last asked: what the screens show of the games is then out of date. */
    @Volatile private var learned = false
    fun learnedSomething(): Boolean = learned.also { learned = false }

    /** The games to go by. [local] is null while the games on this device cannot be read. */
    @Synchronized fun list(local: List<LocalGame>?, remote: List<RemoteRom>) {
        // A disc of a playlist is a game file of its own, where the server lists the discs one by one.
        games = local?.let { all -> all + all.flatMap { it.discs } }
        there = remote.groupBy { Systems.canon(it.platform) }
        byId = remote.associateBy { it.id }
        stamps.clear()
    }

    /** The stamps as of the last list: looking for one game among a thousand does not ask the storage for each of them every time. */
    private val stamps = mutableMapOf<String, String>()
    private fun listedStamp(game: LocalGame): String = stamps.getOrPut(game.path) { runCatching { stampOf(game) }.getOrDefault("") }
    private fun listedAs(game: LocalGame): RomLink? = links.rom(game.path, listedStamp(game))

    /** What a link says, while the server still has that file under that number. */
    private fun tieOf(link: RomLink?): Tie.Same? = link?.let { byId[it.romId] }?.takeIf { it.isStill(link.there) }?.let { Tie.Same(it, link.how != Linked.PART, link.how != Linked.PIECES) }

    private fun relax(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /** The files that hold the game itself. A playlist or a disc sheet only names others, and names change. */
    private fun partsOf(game: LocalGame): List<File> {
        val entry = File(game.path)
        if (game.members.isEmpty()) return listOf(entry)
        return (listOf(entry) + game.members.map { File(entry.parentFile, it) }).filterNot { onlyNames(it.name) }.distinctBy { it.path }.ifEmpty { listOf(entry) }
    }
    private fun onlyNames(name: String) = name.substringAfterLast('.', "").lowercase().let { it == "m3u" || it in GameFiles.SHEETS }

    private fun stamp(file: File) = file.path + "|" + file.length() + "|" + file.lastModified()
    /** What tells this game's files from what they were or will be. */
    fun stampOf(game: LocalGame): String = partsOf(game).let { parts -> parts.sumOf { it.length() }.toString() + "|" + parts.maxOf { it.lastModified() } }

    /**
     * Whether the game's files have been left alone for a while. One that is being copied in is not a game yet, and half of it
     * is no other game either: nothing is concluded from it and it is not sent. One this app fetched is whole when it is here.
     */
    @Synchronized override fun settled(game: LocalGame): Boolean {
        val last = partsOf(game).maxOf { it.lastModified() }
        return clock() - last !in 0 until settledMillis || runCatching { links.rom(game.path, stampOf(game)) }.getOrNull()?.how == Linked.MOVED
    }

    private fun signature(file: File): Signature {
        val at = "f|" + stamp(file)
        book[at]?.let { return Signature(file.length(), it.split(',')) }
        return Signature.of(file).also { book[at] = it.pieces.joinToString(",") }
    }

    /** The game's own signature, for a record of whose save something is. Null when its files cannot be read. */
    @Synchronized override fun signatureOf(game: LocalGame): String? = runCatching {
        val parts = partsOf(game).map { signature(it).text }
        parts.singleOrNull() ?: Signature.sha1(parts.sorted().joinToString(",").toByteArray())
    }.getOrNull()

    /**
     * Whether a game file is still what it was when it was compared, by reading its pieces again. A file can make way for another
     * of the same size and time: every game of a set often has one time. Asked before a save or a state of it is moved, which is
     * seldom; what is not so any more is forgotten and told anew at the next look.
     */
    @Synchronized override fun still(path: String): Boolean {
        val game = games.orEmpty().firstOrNull { it.path == path } ?: return true
        val changed = partsOf(game).filter { file -> val was = book["f|" + stamp(file)] ?: return@filter false; runCatching { Signature.of(file).pieces.joinToString(",") }.getOrNull() != was }
        if (changed.isEmpty()) return true
        for (file in changed) { book.remove("f|" + stamp(file)); book.remove("m|" + stamp(file)) }
        links.forget(path); learned = true
        return false
    }

    private fun md5(file: File): String { val at = "m|" + stamp(file); return book[at] ?: Signature.md5(file).also { book[at] = it } }

    /** While a game is about to be removed from here, the server is read anew: what it held once says nothing then. */
    private var anew = false

    private fun piece(rom: RemoteRom, file: RemoteFile?, size: Long, index: Int): String {
        val at = "r|${rom.id}|${file?.id ?: ""}|$size|${rom.md5.orEmpty()}|$index"
        return book[at]?.takeIf { !anew } ?: Signature.sha1(server.piece(rom, file, Signature.starts(size)[index], Signature.lengthOf(size)).also { check(it.size == Signature.lengthOf(size)) { "the server sent less than was asked for" } }).also { book[at] = it }
    }

    private val filesOf = mutableMapOf<String, List<RemoteFile>>()
    private fun files(rom: RemoteRom): List<RemoteFile> = filesOf.getOrPut("${rom.id}|${rom.sizeBytes}") { server.files(rom.id) }

    /** What the server says a file's checksum is counts for the file as it is only when that is a plain one: of an archive it takes the contents. */
    private fun plain(name: String) = name.substringAfterLast('.', "").lowercase().let { it !in ARCHIVES && it != "chd" }

    /** Whether these are the same contents. [quick] looks at the pieces first, for one game of the server's against many here. */
    private fun same(mine: File, rom: RemoteRom, file: RemoteFile?, quick: Boolean): Boolean {
        val size = file?.sizeBytes ?: rom.sizeBytes
        if (mine.length() != size || size <= 0) return false
        val theirs = (if (file == null) rom.md5 else file.md5)?.lowercase()
        if (!quick && theirs != null && size <= READ_AT_ONCE) {
            // Before a game is removed from here, what the server once worked out is not enough: its file is looked at too.
            if (md5(mine) == theirs && !anew) return true
            if (plain(mine.name) && !anew) return false
        }
        val pieces = signature(mine).pieces
        if (pieces.indices.any { piece(rom, file, size, it) != pieces[it] }) return false
        return quick || theirs == null || size > READ_AT_ONCE || !plain(mine.name) || md5(mine) == theirs
    }

    private enum class Found { SAME, PART, OTHER }

    private fun compare(game: LocalGame, rom: RemoteRom, quick: Boolean): Found {
        val mine = partsOf(game)
        if (rom.singleFile) return if (mine.size == 1 && same(mine.single(), rom, null, quick)) Found.SAME else Found.OTHER
        val left = files(rom).filterNot { onlyNames(it.name) }.toMutableList()
        if (left.isEmpty()) return Found.OTHER
        var lacking = 0
        for (part in mine) left.firstOrNull { same(part, rom, it, quick) }?.let { left -= it } ?: lacking++
        return if (left.isNotEmpty() || lacking == mine.size) Found.OTHER
        else if (lacking == 0) Found.SAME
        // Some of this game's own files and nothing else: an upload that was cut off. Told by the name it was begun under.
        else if (rom.fileName == game.fileName || rom.fileName == game.stem) Found.PART else Found.OTHER
    }

    /** Whether the sizes leave it possible that these are the same game. Beside a game's own files a folder may hold a sheet or a playlist, which are small. */
    private fun possible(game: LocalGame, rom: RemoteRom): Boolean {
        val size = partsOf(game).sumOf { it.length() }
        return if (rom.singleFile) rom.sizeBytes == size else kotlin.math.abs(rom.sizeBytes - game.sizeBytes) <= SHEETS_AT_MOST || relax(rom.nameNoExtension) == relax(game.stem)
    }

    /** The same by the size read with the list, which asks the storage nothing: for a game of one file. */
    private fun couldBe(game: LocalGame, rom: RemoteRom) = !rom.singleFile || game.members.isNotEmpty() || game.sizeBytes == rom.sizeBytes

    /** Whether one file here is the very file the server has as this game. For a game of several files whose first one was sent, and no other. */
    @Synchronized fun sameFile(file: File, rom: RemoteRom): Boolean = rom.singleFile && same(file, rom, null, quick = false)

    /** Which of the server's games this one is. Asks the server for pieces of the likely ones, the first time. */
    @Synchronized override fun of(game: LocalGame): Tie {
        // A file that is gone, or is being changed, is not compared: that it differs then says nothing of the game.
        val stamp = if (partsOf(game).all { it.isFile }) runCatching { stampOf(game) }.getOrNull() ?: return Tie.Unknown else return Tie.Unknown
        tieOf(links.rom(game.path, stamp))?.let { return it }
        // What it is told by is noted before anything is concluded: that is what [still] holds the file against.
        runCatching { partsOf(game).forEach(::signature) }.onFailure { return Tie.Unknown }
        var unsure = false
        val found = mutableListOf<Pair<RemoteRom, Found>>()
        for (rom in there[game.system].orEmpty().filter { possible(game, it) }.sortedWith(compareBy({ relax(it.nameNoExtension) != relax(game.stem) }, { it.id }))) {
            if (links.apart(game.path, stamp, rom)) continue
            val result = try { compare(game, rom, quick = false) } catch (_: Exception) { unsure = true; continue }
            if (result == Found.OTHER) { links.setApart(game.path, stamp, rom); learned = true } else found += rom to result
        }
        if (unsure) return Tie.Unknown
        // The same game twice on the server: every device takes the one it has had longest, so their saves meet.
        val (rom, how) = found.filter { it.second == Found.SAME }.minByOrNull { it.first.id } ?: found.minByOrNull { it.first.id } ?: return Tie.NotThere
        links.linkRom(game.path, stamp, rom.id, if (how == Found.PART) Linked.PART else if (checked(game, rom)) Linked.CONTENTS else Linked.PIECES, rom.content)
        learned = true
        return Tie.Same(rom, how == Found.SAME, how == Found.PART || checked(game, rom))
    }

    /** Whether nothing of it is left to read: no large file of it that the server says the checksum of. */
    private fun checked(game: LocalGame, rom: RemoteRom) = toRead(game, rom).isEmpty()

    /** The large files of a game, each with the checksums it may have on the server: that of the game's one file, or of those of its size in the folder. */
    private fun toRead(game: LocalGame, rom: RemoteRom): List<Pair<File, Set<String>>> = partsOf(game).filter { it.length() > READ_AT_ONCE && plain(it.name) }.mapNotNull { part ->
        val theirs = if (rom.singleFile) listOf(rom.md5) else files(rom).filter { it.sizeBytes == part.length() }.map { it.md5 }
        part.takeIf { theirs.isNotEmpty() && null !in theirs }?.let { it to theirs.map { one -> one!!.lowercase() }.toSet() }
    }

    /** The tie as already known, with nothing read or asked. Null when it has not been worked out. */
    @Synchronized fun known(game: LocalGame): Tie? {
        val stamp = runCatching { stampOf(game) }.getOrNull() ?: return null
        return tieOf(links.rom(game.path, stamp))
    }

    /** Whether this file was found not to be that game. */
    @Synchronized fun apart(game: LocalGame, rom: RemoteRom): Boolean = runCatching { links.apart(game.path, stampOf(game), rom) }.getOrDefault(false)

    /** Whether a game of the server's is on this device, and which file it is. */
    @Synchronized override fun here(rom: RemoteRom): Presence {
        // As the server lists it: what is asked about may say no more than its number.
        val rom = byId[rom.id] ?: return Presence.NotHere
        val all = games ?: return Presence.Unknown
        val of = all.filter { it.system == Systems.canon(rom.platform) }
        of.firstOrNull { listedAs(it)?.romId == rom.id && (known(it) as? Tie.Same)?.rom?.id == rom.id }?.let { return Presence.Here(it, (known(it) as Tie.Same).sure) }
        var unsure = false
        for (game in of.filter { couldBe(it, rom) && File(it.path).isFile && possible(it, rom) && known(it) == null && !apart(it, rom) }.sortedBy { relax(it.stem) != relax(rom.nameNoExtension) }) {
            // The server does not say: what is known here already may be enough, as for a game whose file was only renamed.
            fun looked(): Found = try { compare(game, rom, quick = true) } catch (_: Exception) { compare(game, rom, quick = false) }
            try { if (looked() == Found.OTHER) { links.setApart(game.path, stampOf(game), rom); learned = true; continue } } catch (_: Exception) { unsure = true; continue }
            when (val tie = of(game)) { is Tie.Same -> if (tie.rom.id == rom.id) return Presence.Here(game, tie.sure); Tie.Unknown -> unsure = true; Tie.NotThere -> {} }
        }
        return if (unsure) Presence.Unknown else Presence.NotHere
    }

    /** Whether the server holds every file of this game, the same to the last byte: asked anew. Slow for a disc image. */
    @Synchronized fun holds(game: LocalGame): Boolean {
        val rom = (of(game) as? Tie.Same)?.takeIf { it.whole }?.rom ?: return false
        filesOf.clear()
        val there = server.files(rom.id)
        if (rom.singleFile && there.none { it.sizeBytes == rom.sizeBytes }) return false
        anew = true
        val same = try { compare(game, rom, quick = false) == Found.SAME } finally { anew = false }
        if (!same) return false
        val mine = partsOf(game)
        if (rom.singleFile) return everyByte(mine.single(), rom, null, there.firstOrNull { it.sizeBytes == rom.sizeBytes }?.md5 ?: rom.md5)
        val left = there.filterNot { onlyNames(it.name) }.toMutableList()
        return mine.all { part -> left.firstOrNull { same(part, rom, it, quick = true) && everyByte(part, rom, it, it.md5) }?.let { left.remove(it) } == true }
    }

    /**
     * Whether the server's file is this one to the last byte: by its checksum, where that is of the file as it is. That of an
     * archive is of what is in it, and some files have none: the server's file is then read through beside this one.
     */
    private fun everyByte(mine: File, rom: RemoteRom, file: RemoteFile?, theirs: String?): Boolean {
        if (theirs != null) { if (Signature.md5(mine) == theirs.lowercase()) return true; if (plain(mine.name)) return false }
        val size = mine.length()
        return RandomAccessFile(OwnReads.of(mine), "r").use { open ->
            generateSequence(0L) { it + STRETCH }.takeWhile { it < size }.all { at ->
                val length = minOf(STRETCH, size - at).toInt()
                val here = ByteArray(length).also { open.seek(at); open.readFully(it) }
                here.contentEquals(server.piece(rom, file, at, length))
            }
        }
    }

    /** Whether a file that has just been fetched is the one the server has: by its checksum where that is of the file as it is, else by its pieces (PR-MATCH-1). [md5]: its checksum, when it was worked out as it came. */
    fun arrivedWhole(file: File, rom: RemoteRom, part: RemoteFile? = null, name: String = part?.name ?: rom.fileName, md5: String? = null): Boolean {
        val theirs = (if (part == null) rom.md5 else part.md5)?.lowercase()
        if (theirs != null && plain(name)) return (md5 ?: Signature.md5(file)) == theirs
        val size = file.length()
        return Signature.of(file).pieces.withIndex().all { (at, mine) -> Signature.sha1(server.piece(rom, part, Signature.starts(size)[at], Signature.lengthOf(size))) == mine }
    }

    /** The app has just sent this file to the server, or fetched it from there, byte for byte: it is that game. */
    @Synchronized fun moved(game: LocalGame, romId: Long) { runCatching { links.linkRom(game.path, stampOf(game), romId, Linked.MOVED, byId[romId]?.content) }; learned = true }

    /** The games told by pieces, whose whole contents are still to be held against the server's checksum. */
    @Synchronized fun unfinished(): List<LocalGame> = games.orEmpty().filter { game -> runCatching { links.rom(game.path, stampOf(game)) }.getOrNull()?.let(::tieOf)?.sure == false }

    /** Reads one of those whole. False when it turned out to be another game after all. Slow: a disc image takes a minute. */
    fun finish(game: LocalGame): Boolean {
        val stamp = stampOf(game)
        val rom = (known(game) as? Tie.Same)?.rom ?: return true
        val left = synchronized(this) { toRead(game, rom) }
        // Not held up by this: nobody else waits while the files are read.
        val same = left.all { (file, theirs) -> Signature.md5(file) in theirs }
        return synchronized(this) {
            if (stampOf(game) != stamp) return true
            if (same) { links.linkRom(game.path, stamp, rom.id, Linked.CONTENTS, rom.content); true }
            else { links.unlinkRom(game.path); links.setApart(game.path, stamp, rom); learned = true; false }
        }
    }

    /** Lets go of what was known of files that are gone and games the server no longer has. Only after a look that reached both. */
    @Synchronized fun prune() {
        val here = games ?: return
        links.prune(here.map { it.path }.toSet(), byId.keys)
        val files = here.flatMap(::partsOf).map { stamp(it) }.toSet()
        book.keep { key -> if (key.startsWith("r|")) key.split('|')[1].toLongOrNull() in byId else key.substring(2) in files }
    }

    fun persist() { runCatching { links.persist() }; book.persist() }

    companion object {
        /** Read whole at once, where the server says the checksum. A larger one goes by its pieces first, and is read whole later. */
        const val READ_AT_ONCE = 64L * 1024 * 1024
        /** How long a game file must have been left alone before it counts as whole. */
        const val SETTLED_MILLIS = 60_000L
        /** A test may say another. */
        @Volatile var settledMillis = SETTLED_MILLIS
        /** How much of a file is asked for in one go when all of it is read. */
        private const val STRETCH = 8L * 1024 * 1024
        private const val SHEETS_AT_MOST = 512L * 1024
        val ARCHIVES = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "zst")
    }
}
