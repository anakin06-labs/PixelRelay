package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * What is known of the folders each game's save is in (PR-FIND-2): the one its emulator was last seen to write, and for
 * each folder, how old the file was when it was last known to hold the game's save. Kept in one small text file, or, with none, only for as long as this is.
 */
class HomeBook(private val file: File?) {
    private val main = mutableMapOf<String, String>()
    private val seen = mutableSetOf<String>()
    /** The folder an emulator was last seen to write any save in. */
    @Volatile var latest: String? = null
        private set
    private val level = mutableMapOf<Pair<String, String>, Long>()
    private val even = mutableSetOf<Pair<String, String>>()
    /** When an emulator was last seen to write each, by the file's own date. */
    private val saw = mutableMapOf<String, Long>()

    init {
        runCatching {
            for (line in file?.readLines().orEmpty()) {
                val part = line.split('\t')
                if (part.size == 3 && (part[0] == "used" || part[0] == "main")) { main[part[1]] = part[2]; if (part[0] == "used") seen += part[1] }
                if (part.size == 2 && part[0] == "latest") latest = part[1]
                if (part.size == 3 && part[0] == "saw") saw[part[1]] = part[2].toLongOrNull() ?: continue
                if (part.size == 3 && part[0] == "even") even += part[1] to part[2]
                if (part.size == 4 && part[0] == "level") level[part[1] to part[2]] = part[3].toLongOrNull() ?: continue
            }
        }
    }

    /** The folder this game's save is read from. Null while the game is not known. */
    @Synchronized fun mainOf(key: String): String? = main[key]
    /** Whether an emulator was seen to write it there. */
    @Synchronized fun seen(key: String): Boolean = key in seen
    @Synchronized fun levelOf(key: String, home: String): Long? = level[key to home]

    /** The date of the last save of this game an emulator was seen to write in the folder it is read from. Zero when none was. */
    @Synchronized fun sawAt(key: String): Long = saw[key] ?: 0L
    @Synchronized fun saw(key: String, at: Long) { if (at > (saw[key] ?: 0L)) { saw[key] = at; save() } }

    @Synchronized fun use(key: String, home: String) { val new = seen.add(key); val moved = latest != home; latest = home; if (main.put(key, home) != home || new || moved) save() }
    @Synchronized fun follow(key: String, home: String) { if (main[key] != home) { if (main.put(key, home) != null) saw -= key; seen -= key; save() } }
    @Synchronized fun level(key: String, home: String, at: Long) { if (level.put(key to home, at) != at) save() }

    /** Whether a folder's copy is the same as the save read now. */
    @Synchronized fun isEven(key: String, home: String): Boolean = key to home in even
    @Synchronized fun even(key: String, home: String) { if (even.add(key to home)) save() }
    /** The save itself has changed: no copy is the same any more. */
    @Synchronized fun uneven(key: String) { if (even.removeAll { it.first == key }) save() }

    /** A folder that is none of the emulator's: nothing seen in it is kept. */
    @Synchronized fun leave(home: String) {
        val gone = main.filterValues { it == home }.keys.toList(); main -= gone.toSet(); seen -= gone.toSet(); saw -= gone.toSet()
        level.keys.removeAll { it.second == home }; even.removeAll { it.second == home }; if (latest == home) latest = null
        save()
    }

    /** Everything known is forgotten: the folders were changed by hand. */
    @Synchronized fun clear() { main.clear(); seen.clear(); saw.clear(); level.clear(); even.clear(); latest = null; save() }

    private fun save() {
        val file = file ?: return
        val lines = main.toSortedMap().map { (if (it.key in seen) "used" else "main") + "\t${it.key}\t${it.value}" } + saw.entries.map { "saw\t${it.key}\t${it.value}" } + level.entries.map { "level\t${it.key.first}\t${it.key.second}\t${it.value}" }.sorted() + even.map { "even\t${it.first}\t${it.second}" }.sorted() + listOfNotNull(latest?.let { "latest\t$it" })
        runCatching { file.parentFile?.mkdirs(); SyncRunner.writeSafely(file, lines.joinToString("\n").toByteArray()) }
    }
}

/**
 * The saves of an emulator that keeps them in more than one folder, as one tree (PR-FIND-2). Each game's files are the ones
 * in the folder that game uses. Nothing here is about any emulator: what a file is a save of is said by [keyOf].
 *
 * @param homes the folders, each by its name: the emulator's own first, then every other it was seen to save in.
 */
class HomesTree(private val homes: List<Pair<String, SaveTree>>, private val keyOf: (String) -> String?, private val book: HomeBook,
    /** Whether a file of a folder is one another emulator's save is followed in: found beside this one's, it is not taken. */
    private val anothers: (home: String, path: String) -> Boolean = { _, _ -> false },
    /** Whether a save never seen written, in a folder other than the emulator's own, is one of a game here: such a folder may hold much else. */
    private val counts: (String) -> Boolean = { true }) : SaveTree {
    init { require(homes.isNotEmpty()) }

    private val first get() = homes.first()
    /** The files of every folder, as last listed. */
    private var listed: Map<String, Map<String, Long>> = emptyMap()
    private val wrote = mutableSetOf<String>()

    override val path: String get() = first.second.path

    private fun tree(home: String): SaveTree = homes.first { it.first == home }.second
    private fun list(): Map<String, Map<String, Long>> = homes.associate { (name, tree) -> name to tree.files() }.also { listed = it }
    private fun listing() = listed.ifEmpty { list() }

    private fun filesOf(key: String, home: String): Map<String, Long> = listing()[home].orEmpty().filterKeys { keyOf(it) == key }
    private fun keys(): Set<String> = listing().values.flatMapTo(mutableSetOf()) { files -> files.keys.mapNotNull(keyOf) }

    /**
     * The folder a game's save is read from: the one its emulator was last seen to write it in, else the first that has it.
     * A file gone from there was deleted, unless it turns up where the app never put it: then it was moved.
     */
    private fun homeOf(key: String): String {
        val having = homes.map { it.first }.filter { filesOf(key, it).isNotEmpty() }
        fun may(home: String) = homes.any { (name, tree) -> name == home && takes(tree, key) }
        val main = book.mainOf(key)?.takeIf(::may) ?: return having.firstOrNull() ?: book.latest?.takeIf(::may) ?: first.first
        return if (main in having) main else having.firstOrNull { book.levelOf(key, it) == null } ?: main
    }

    /** Whether a game's save may be put in a folder: one that was picked for one game is no other's, wherever the emulator saved last (PR-FIND-2). */
    private fun takes(tree: SaveTree, key: String) = tree !is OneGameTree || tree.name == key

    override fun files(): Map<String, Long> {
        list()
        return keys().filter { key -> filesOf(key, first.first).isNotEmpty() || book.mainOf(key) != null || counts(key) }.filter { key -> homeOf(key).let { home -> filesOf(key, home).keys.none { anothers(home, it) } } }.flatMap { key -> filesOf(key, homeOf(key)).entries.map { it.key to it.value } }.toMap() + listing().getValue(first.first).filterKeys { keyOf(it) == null }
    }

    private fun at(path: String): SaveTree = keyOf(path)?.let { tree(homeOf(it)) } ?: first.second
    override fun read(path: String): ByteArray = at(path).read(path)
    override fun write(path: String, data: ByteArray) { at(path).write(path, data); keyOf(path)?.let(wrote::add) }
    override fun delete(path: String) = at(path).delete(path)

    /** The games whose save was written at or after [since] by anyone but this app. */
    fun writtenSince(since: Long): Set<String> {
        list()
        return keys().filterTo(mutableSetOf()) { key -> homes.any { (name, _) -> (changed(key, name) ?: 0) >= since } }
    }

    /** When a game's save in a folder was changed, if that was not this app's doing and not known before. Null when nothing changed. */
    private fun changed(key: String, home: String): Long? {
        val at = filesOf(key, home).values.maxOrNull() ?: return null
        val known = book.levelOf(key, home) ?: return at
        // A card keeps a file's time to two seconds, and says it exactly until it is written through.
        val rounded = at % 2_000 == 0L && kotlin.math.abs(at - known) < 2_000
        return at.takeIf { it != known && !rounded }
    }

    private fun bytes(key: String, home: String) = SaveBundle.pack(filesOf(key, home).keys.associateWith(tree(home)::read))

    /**
     * Sees which folder each game's save was last written in, before the saves are read. [open] is when the emulator was
     * last open, and [wrote] says that a game's file in a folder was seen to change while it was, whatever its date: some emulators
     * date a save back. A file in a folder where this game was not known counts only when it was written then. Returns the games
     * now in a folder where they were not known, with other content than before: a save of its own, not the next version.
     * [same] says that a game's files in two folders were one and the same as
     * the emulator was opened, and only the first was written since: that one is then the next version of the other.
     * They are given to [note] before anything is kept of it, so that a stop halfway cannot lose them.
     */
    fun settle(open: LongRange?, wrote: (String, String) -> Boolean = { _, _ -> false },
        same: (String, String, String) -> Boolean = { _, _, _ -> false }, note: (Set<String>) -> Unit = {}): Set<String> {
        list()
        fun played(key: String, home: String, at: Long) = wrote(key, home) || at in (open ?: LongRange.EMPTY)
        val apart = mutableSetOf<String>()
        for (key in keys()) {
            val now = homeOf(key)
            // Its file is not where it was, and another one is there: not known to be the next version of it.
            if (book.mainOf(key).let { it != null && it != now }) { apart += key; note(apart); book.follow(key, now); book.uneven(key) }
            val newest = homes.map { it.first }.mapNotNull { home ->
                val at = changed(key, home) ?: return@mapNotNull null
                if (!played(key, home, at) && home != now && book.levelOf(key, home) == null) null else home to at
            }.maxWithOrNull(compareBy({ played(key, it.first, it.second) }, { it.second })) ?: continue
            val (home, at) = newest
            // Changed where it is read from, while its emulator was closed: not its doing, and nothing to follow.
            if (home == now && !played(key, home, at)) continue
            // Another file of this game's that was not known, or was changed as well: neither is the other's next version.
            // Noted, so that it is asked about once.
            val others = homes.map { it.first }.filter { it != home && filesOf(key, it).isNotEmpty() && (it == now || book.levelOf(key, it) != null) }
                // Nor is it where the file here was an older one, not brought up to date yet: what was written goes on from that.
                .filter { book.levelOf(key, home) == null || changed(key, it) != null || home != now && !book.isEven(key, home) }
            if (others.any { other -> !same(key, home, other) && runCatching { !bytes(key, home).contentEquals(bytes(key, other)) }.getOrDefault(true) }) {
                apart += key; note(apart)
                for (one in others + home) book.level(key, one, filesOf(key, one).values.max())
            }
            if (home != now || key in apart) book.uneven(key)
            book.use(key, home); if (at <= System.currentTimeMillis() + 60_000) book.saw(key, at)
        }
        return apart
    }

    /** What each folder's file of a game holds, as bundles: for keeping a version of every one before they are asked about. */
    fun copies(key: String): List<ByteArray> = homes.map { it.first }.filter { filesOf(key, it).isNotEmpty() }.mapNotNull { runCatching { bytes(key, it) }.getOrNull() }

    /** Whether it is known which file this game uses: its emulator was seen to write it. */
    fun seen(key: String): Boolean = book.seen(key)

    /** When it was last seen to write it, by the file's own date. */
    fun sawAt(key: String): Long = book.sawAt(key)

    /**
     * What the files say themselves at the first sight of a folder where the emulator alone writes: a save changed after [since] was written
     * by it, as this app has put nothing there yet.
     */
    fun wroteAfter(since: Long, home: String) {
        list()
        for (key in keys()) if (book.levelOf(key, home) == null) filesOf(key, home).values.maxOrNull()?.takeIf { it > since && it <= System.currentTimeMillis() + 60_000 }?.let { book.saw(key, it) }
    }

    /** Whether this game has files in more than one folder. */
    fun doubled(key: String): Boolean = homes.count { (name, _) -> filesOf(key, name).isNotEmpty() } > 1

    /**
     * The games whose save in another folder is, byte for byte, the one that is followed.
     */
    fun alike(other: SaveTree): Set<String> {
        list()
        val there = other.files().keys.groupBy(keyOf)
        return keys().filterTo(mutableSetOf()) { key ->
            val files = there[key] ?: return@filterTo false
            runCatching { SaveBundle.pack(files.associateWith(other::read)).contentEquals(bytes(key, homeOf(key))) }.getOrDefault(false)
        }
    }

    /**
     * After a look: notes what this app wrote, and keeps each of the games in [settled] the same in every folder it was seen to be saved in. [known]
     * says whether a file's content is a version of that game's save the app has: anything else is never replaced.
     */
    fun keepLevel(settled: Set<String>, mayWrite: Boolean, known: (String, ByteArray) -> Boolean) {
        list()
        for (key in settled) {
            val now = homeOf(key)
            val files = filesOf(key, now).ifEmpty { continue }
            if (book.mainOf(key) != now) { book.follow(key, now); book.uneven(key) }
            if (key in wrote || changed(key, now) != null) { book.uneven(key); book.level(key, now, files.values.max()) }
            if (homes.size == 1) continue
            var mine: ByteArray? = null
            for ((home, tree) in homes) if (home != now) {
                val there = filesOf(key, home)
                // This game was never saved there: another game's folder, or another emulator's.
                if (book.levelOf(key, home) == null) continue
                // Level already, and neither has changed since.
                if (there.isNotEmpty() && changed(key, home) == null && book.isEven(key, home)) continue
                runCatching {
                    val save = mine ?: bytes(key, now).also { mine = it }
                    val theirs = if (there.isEmpty()) null else bytes(key, home)
                    if (theirs == null || !theirs.contentEquals(save)) {
                        if (!mayWrite || (theirs != null && !known(key, theirs))) return@runCatching
                        for (old in there.keys) if (old !in files) tree.delete(old)
                        for (name in files.keys) tree.write(name, tree(now).read(name))
                    }
                    val at = tree.files().filterKeys { keyOf(it) == key }.values.maxOrNull() ?: return@runCatching
                    book.level(key, home, at); book.even(key, home)
                }
            }
        }
        wrote.clear(); listed = emptyMap()
    }
}

/**
 * A folder where each game has one save file, named after it with either of two endings: `.sav`, or `.srm` where that is the
 * one there. The two are the same bytes. Seen from outside a save is always `.sav`, so it has one name on every device. Only
 * files with these endings that lie in the folder itself are saves: what is below it, or beside them, is something else.
 */
class NamedSaves(private val inner: SaveTree) : SaveTree {
    private var actual: Map<String, String> = emptyMap()
    override val path: String get() = inner.path
    private fun shown(path: String) = keyOf(path)?.let { "$it.sav" } ?: path

    override fun files(): Map<String, Long> {
        val files = inner.files()
        // The .sav is the one used where both are there.
        val named = files.keys.filter { keyOf(it) != null }.sortedBy { if (it.endsWith(".srm", ignoreCase = true)) 0 else 1 }.associateBy(::shown)
        actual = named
        return named.mapValues { files.getValue(it.value) }
    }

    private fun at(path: String): String = shown(path).let { actual[it] ?: files().let { _ -> actual[shown(path)] } ?: it }
    override fun read(path: String): ByteArray = inner.read(at(path))
    override fun write(path: String, data: ByteArray) = inner.write(at(path), data)
    override fun delete(path: String) = inner.delete(at(path))

    companion object {
        /** The game a file is the save of, by its ending alone: for telling a folder of saves from any other. */
        fun keyOf(path: String): String? = path.takeIf { '/' !in it && (it.endsWith(".sav", ignoreCase = true) || it.endsWith(".srm", ignoreCase = true)) }?.dropLast(4)?.takeIf { it.isNotEmpty() }
    }
}

/**
 * The files this app has written lately, so that a look for what an emulator wrote does not take them for its doing.
 * Kept while the app runs; a file changed since by anyone else is no longer one of them.
 */
object OwnWrites {
    private val files = object : LinkedHashMap<String, Long>() { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 2_000 }
    @Synchronized fun note(path: String, at: Long = System.currentTimeMillis()) { files[path] = at }
    /** Whether a file last changed at [at] was last changed by this app. */
    @Synchronized fun has(path: String, at: Long): Boolean = files[path]?.let { kotlin.math.abs(it - at) <= 3_000 } == true
    /** What this app last put in a file, by the file's path: its fingerprint. */
    private val put = object : LinkedHashMap<String, String>() { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 2_000 }
    @Synchronized fun wrote(path: String, data: ByteArray) { files[path] = System.currentTimeMillis(); put[path] = BackupLedger.sha256(data) }
    /**
     * What a watch on a folder is told of a file by its name alone: whether that is this app's own doing. The copy a save is first
     * written as is. A file under its own name is only while it still holds exactly what this app put there in the last seconds:
     * anything else was written by somebody, and is news, however soon after (PR-SYNC-2).
     */
    @Synchronized fun named(name: String, now: Long = System.currentTimeMillis()): Boolean {
        if (name.endsWith(STAGED)) return true
        return put.any { (path, mark) ->
            path.substringAfterLast('/').substringAfterLast('\\') == name && now - (files[path] ?: 0L) in -1_000..3_000 &&
                // Gone for the moment in which this app puts the new one in the old one's place: that is its own doing too.
                (!java.io.File(path).exists() ||
                runCatching { java.io.File(path).takeIf { it.length() <= 8L * 1024 * 1024 }?.readBytes()?.let(BackupLedger::sha256) }.getOrNull() == mark)
        }
    }
    const val STAGED = ".pixelrelay-new"
}

/**
 * A folder that holds one game's save and nothing that says whose it is: one the user picked for that game inside the
 * emulator, under a name of their own (PR-FIND-2). Its files are shown as the game's are everywhere else, under the name the
 * game's save has on every device, so that it is one save wherever it lies.
 */
class OneGameTree(internal val name: String, private val inner: SaveTree) : SaveTree {
    override val path: String get() = inner.path
    override fun files(): Map<String, Long> = inner.files().mapKeys { "$name/${it.key}" }
    /** Another game's file is refused: there is nothing in the folder that would tell it from this game's own. */
    private fun within(path: String): String { require(path.startsWith("$name/")) { "that folder is one game's own" }; return path.removePrefix("$name/") }
    override fun read(path: String): ByteArray = inner.read(within(path))
    override fun write(path: String, data: ByteArray) = inner.write(within(path), data)
    override fun delete(path: String) = inner.delete(within(path))
}
