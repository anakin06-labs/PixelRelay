package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * A folder this app cannot open as plain files, kept as a working copy that it can. Before a look the
 * copy is brought up to date with the folder; after it, whatever changed in the copy is put back. In
 * between, everything that works on a folder of files works on the copy, unchanged.
 *
 * The copy carries each file's own time of last change, so "was this written a moment ago" is asked of
 * the real file's time, not of when it was copied.
 */
class MirrorFolder(private val far: SaveTree, val dir: File, private val wanted: (String) -> Boolean = { true }) {
    /** Each file in the copy as it stood after the last [pull] or [push]: its size and time. */
    private var stood: Map<String, Pair<Long, Long>> = emptyMap()

    /** When each file in the folder was last changed, as of the last [pull]. */
    private var thereAt: Map<String, Long> = emptyMap()

    /** The files that were not put back since the last [pull] began, because the emulator has written them since they were read. They stay as they are. */
    val left = mutableListOf<String>()

    /** What was to be put back and has not been yet: each path, and the folder's time for it when it was read. */
    private val owed = File(dir.parentFile, dir.name + ".owed")

    /**
     * How the copy stood after the last [pull], kept until the [push] that follows it is done. Found at
     * the next pull, it means the look in between was cut short: what it changed in the copy is still owed.
     */
    private val standing = File(dir.parentFile, dir.name + ".stood")

    private fun now(): Map<String, Pair<Long, Long>> = if (!dir.isDirectory) emptyMap()
    else dir.walkTopDown().filter { it.isFile && !it.name.endsWith(".pixelrelay-new") }
        .associate { it.relativeTo(dir).invariantSeparatorsPath to (it.length() to it.lastModified()) }

    /**
     * Brings the copy up to date: files that are new or changed in the folder are read, files gone from it
     * are removed from the copy. A file that has not changed is not read again.
     */
    fun pull() {
        dir.mkdirs()
        left.clear()
        recover()
        settle()
        val there = far.files().filterKeys(wanted)
        thereAt = there
        for (path in now().keys - there.keys) File(dir, path).delete()
        for ((path, changed) in there) {
            val copy = File(dir, path)
            if (copy.isFile && copy.lastModified() == changed) continue
            SyncRunner.writeSafely(copy, far.read(path))
            copy.setLastModified(changed)
        }
        stood = now()
        runCatching { standing.writeText(stood.entries.joinToString("\n") { (path, stamp) -> "$path\t${stamp.first}\t${stamp.second}\t${thereAt[path] ?: 0}" }) }
    }

    /** A look that was cut short before [push]: whatever it wrote in the copy is noted as owed, to be settled like any other. */
    private fun recover() {
        if (!standing.isFile || owed.isFile) return
        val was = runCatching { standing.readLines() }.getOrDefault(emptyList()).mapNotNull { line ->
            line.split('\t').takeIf { it.size == 4 }?.let { it[0] to Triple(it[1].toLongOrNull(), it[2].toLongOrNull(), it[3].toLongOrNull() ?: 0) }
        }.toMap()
        val written = now().filter { (path, stamp) -> was[path]?.let { it.first to it.second } != stamp }.keys
        if (written.isNotEmpty()) owed.writeText(written.joinToString("\n") { it + "\t" + (was[it]?.third ?: 0) })
        standing.delete()
    }

    /**
     * Puts back what changed in the copy since it was brought up to date: files written or replaced in it
     * are written to the folder, files removed from it are removed there. Returns the paths put back.
     * One the emulator has written since it was read is left as the emulator left it, see [left] (PR-SAFE-1).
     */
    fun push(): List<String> {
        val after = now()
        val changed = after.filter { (path, stamp) -> stood[path] != stamp }.keys.toList()
        val gone = stood.keys - after.keys
        val there = if (changed.isEmpty() && gone.isEmpty()) emptyMap() else far.files()
        val (written, played) = changed.partition { untouched(it, there[it], thereAt[it]) }
        // The copy takes the emulator's file at the next look.
        for (path in played) { left += path; File(dir, path).delete() }
        if (written.isNotEmpty()) owed.writeText(written.joinToString("\n") { it + "\t" + (thereAt[it] ?: 0) })
        for (path in written) far.write(path, File(dir, path).readBytes())
        owed.delete()
        for (path in gone) if (there[path] == thereAt[path]) far.delete(path)
        // The copy takes the time the folder now gives each file, so the next look does not read it again.
        if (written.isNotEmpty()) far.files().let { now -> for (path in written) now[path]?.let { File(dir, path).setLastModified(it) } }
        stood = now()
        standing.delete()
        return written
    }

    /**
     * Whether the folder's file is still the one that was read. One that has come since and holds nothing is no save. One that is in no
     * list and can be read all the same is there: its folder fell out of the look, and it is not written over (PR-SAFE-1).
     */
    private fun untouched(path: String, now: Long?, was: Long?): Boolean = when {
        now == null && was == null -> runCatching { far.read(path) }.getOrNull()?.let { it.isEmpty() || Suspicion.hasNoData(it) } != false
        else -> now == was || (was == null && Suspicion.hasNoData(far.read(path)))
    }

    /**
     * Finishes a putting-back that was cut short. A file is put back only if the folder's own copy has not
     * changed since it was read: one the emulator has written to in the meantime is left as the emulator
     * left it, and the copy takes it again. Fails, leaving everything as it is, while the folder is out of reach.
     */
    private fun settle() {
        if (!owed.isFile) return
        val there = far.files()
        for (line in owed.readLines()) {
            val path = line.substringBefore('\t'); val was = line.substringAfter('\t', "0").toLongOrNull() ?: 0
            val copy = File(dir, path)
            if (!copy.isFile) continue
            if (untouched(path, there[path], was.takeIf { it > 0 })) far.write(path, copy.readBytes()) else { left += path; copy.delete() }
        }
        owed.delete()
    }
}
