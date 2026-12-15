package io.github.anakin06labs.pixelrelay.core

/**
 * Counting what is in a folder, for showing the user what they are pointing at. A saves folder is never
 * looked for and never checked: the user points at it and it is taken exactly as given. What the app
 * can do is say, for any folder, how many saves it would find there by an emulator's own layout, so a
 * folder that is not the right one shows as holding none.
 */
object SavePlaces {
    /**
     * How many saves a folder holds, by the rule that says which game a file belongs to.
     *
     * @param paths every file below the folder, as paths from it.
     * @param keyOf the emulator's rule: the game a file belongs to, or null for a file that is nobody's.
     */
    fun count(paths: Collection<String>, keyOf: (String) -> String?): Int = paths.mapNotNull(keyOf).distinct().size

    /** The same for one folder among many: [all] holds paths from some top, and [folder] is a path from that top. */
    fun countIn(all: Collection<String>, folder: String, keyOf: (String) -> String?): Int {
        val prefix = if (folder.isEmpty()) "" else folder.trimEnd('/') + "/"
        return count(all.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }, keyOf)
    }
}
