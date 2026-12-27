package io.github.anakin06labs.pixelrelay.core

/**
 * Finds where an emulator keeps its saves below a place (PR-FIND-1). Nobody is expected to know that folder: the
 * place may be the emulator's whole app storage, a storage's top, or any folder above the saves. Nothing is
 * known here about any emulator. What it is given is the emulator's own way of telling its saves, the same
 * one they are synced by: how many saves it sees in a folder, from the files below that folder.
 */
object SaveFinder {
    /** A folder that holds saves: its path below the place (empty for the place itself), and how many saves the emulator's layout finds in it. */
    data class Found(val folder: String, val saves: Int)

    /**
     * Every folder at or below the place in which the emulator's layout finds saves, given every file below
     * the place as [paths] (from the place, with forward slashes) and [count], which says how many saves it
     * sees in a folder from the files below that folder.
     *
     * The place itself, when saves are found in it as it stands, is the only answer: it works as given. A
     * folder inside one that already answers is not a second answer. More than one answer means the saves
     * are in more than one place, and choosing between them is not this function's to do.
     */
    fun find(paths: Collection<String>, count: (List<String>) -> Int): List<Found> {
        if (count(paths.toList()) > 0) return listOf(Found("", count(paths.toList())))
        // Every file under each folder it is below, by that folder.
        val below = mutableMapOf<String, MutableList<String>>()
        for (path in paths) {
            var at = path.lastIndexOf('/')
            while (at > 0) {
                val folder = path.substring(0, at)
                below.getOrPut(folder) { mutableListOf() } += path.substring(at + 1)
                at = folder.lastIndexOf('/')
            }
        }
        val found = below.entries.mapNotNull { (folder, files) -> count(files).takeIf { it > 0 }?.let { Found(folder, it) } }.sortedBy { it.folder.length }
        val kept = mutableListOf<Found>()
        for (one in found) if (kept.none { one.folder.startsWith(it.folder + "/") }) kept += one
        return kept.sortedBy { it.folder }
    }
}
