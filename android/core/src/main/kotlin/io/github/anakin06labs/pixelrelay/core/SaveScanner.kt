package io.github.anakin06labs.pixelrelay.core

import java.io.File

/** How RetroArch has laid out the saves folder, inferred from the folder itself. */
enum class SaveLayout {
    /** `<saves>/<Core Name>/<Game>.srm` */
    BY_CORE,

    /** `<saves>/<Game>.srm` */
    FLAT,

    /** Both kinds of file were found. */
    MIXED,

    /** No save files were found. */
    EMPTY,
}

/** One save file found on the device. */
data class LocalSave(
    /** The folder the save sits in, when saves are sorted into folders; a core name or a ROM folder name. */
    val folder: String?,
    /** File name without its ending. RetroArch names a save after its game. */
    val stem: String,
    /** Path below the saves folder, with forward slashes. Says where the save is on this device. */
    val relativePath: String,
    val file: File,
    /** Every folder between the saves folder and the file, outermost first. One of them may be the core. */
    val folders: List<String> = listOfNotNull(folder),
) {
    val sizeBytes: Long get() = file.length()
    val lastModifiedMillis: Long get() = file.lastModified()
}

data class ScanResult(
    val layout: SaveLayout,
    val saves: List<LocalSave>,
    /** Things in the saves folder that are not save files this app knows, by relative path. Not backed up in this version. */
    val skipped: List<String>,
    /** True when the saves folder itself could not be found or read, for example with the SD card out. */
    val rootMissing: Boolean = false,
)

/**
 * Finds RetroArch save files by looking at the saves folder.
 *
 * RetroArch's settings file sits in `Android/data`, which other apps cannot
 * read on Android 13, so the layout is worked out from what the folder holds.
 * RetroArch can sort saves by core, by the ROM's folder, or both, so saves are
 * looked for below it too, up to [MAX_DEPTH] folders down.
 */
object SaveScanner {
    /**
     * File endings a game's own save can have, the usual one first. Each is one file named after its
     * game. Files that only accompany a save (a clock beside it, for one) are not in the list.
     */
    val SAVE_EXTENSIONS = listOf(".srm", ".sav", ".dsv", ".mcr", ".mcd", ".eep", ".sra", ".fla", ".mpk", ".brm", ".bkr", PspStaging.EXTENSION, SaveRules.EXTENSION)
    /** How far below the folder saves are looked for: more than any emulator sorts them, so that none is left out. */
    const val MAX_DEPTH = 5

    /** The ending of a save's file name when it is one this app knows, else the usual one. */
    fun extensionOf(fileName: String): String = SAVE_EXTENSIONS.firstOrNull { fileName.endsWith(it, ignoreCase = true) } ?: SAVE_EXTENSIONS.first()

    /**
     * How many games these saves are of, each by its name and the folders it is in. A game's save is counted once, however many cores have a copy of
     * it in a folder of their own; two games of one name are two where their folders say that they are of different systems.
     */
    fun games(saves: List<Pair<String, List<String>>>): Int = saves.groupBy({ it.first.lowercase() }, { (_, folders) ->
        folders.asReversed().firstNotNullOfOrNull { Matcher.platformsOf(it)?.map(Systems::canon)?.toSet() ?: Systems.of(it)?.let { system -> setOf(system.id) } }
    }).values.sumOf { systems ->
        // A folder that says no system may hold a copy of any of them.
        val apart = mutableListOf<Set<String>>()
        for (one in systems.filterNotNull().distinct().sortedBy { it.size }) if (apart.none { kept -> kept.any { it in one } }) apart += one
        apart.size.coerceAtLeast(1)
    }

    /**
     * @param depth how many folders down saves are looked for; 0 looks only at the files in the folder itself.
     * @param anothers a folder below that is known to be another emulator's: nothing in it is this one's, whatever it looks like (PR-FIND-1).
     */
    fun scan(savesRoot: File, depth: Int = MAX_DEPTH, anothers: (File) -> Boolean = { false }): ScanResult {
        val top = savesRoot.takeIf { it.isDirectory }?.listFiles()
            ?: return ScanResult(SaveLayout.EMPTY, emptyList(), emptyList(), rootMissing = true)
        val saves = mutableListOf<LocalSave>()
        val skipped = mutableListOf<String>()

        fun walk(entries: List<File>, folders: List<String>) {
            // Beside a game's usual save file, another file of the same name is something kept with it, not a second save.
            val usual = entries.filter { it.isFile && it.name.endsWith(SAVE_EXTENSIONS.first(), ignoreCase = true) }.map { stemOf(it).lowercase() }.toSet()
            for (entry in entries.sortedBy { it.name }) {
                val relative = (folders + entry.name).joinToString("/")
                when {
                    entry.isFile && isSave(entry) && (entry.name.endsWith(SAVE_EXTENSIONS.first(), ignoreCase = true) || stemOf(entry).lowercase() !in usual) ->
                        saves += LocalSave(folders.lastOrNull(), stemOf(entry), relative, entry, folders)
                    entry.isDirectory && anothers(entry) -> skipped += relative
                    entry.isDirectory && folders.size < depth ->
                        walk(entry.listFiles()?.toList().orEmpty(), folders + entry.name)
                    else -> skipped += relative
                }
            }
        }
        walk(top.toList(), emptyList())

        val flat = saves.count { it.folders.isEmpty() }
        val sorted = saves.size - flat
        val layout = when {
            saves.isEmpty() -> SaveLayout.EMPTY
            flat == 0 -> SaveLayout.BY_CORE
            sorted == 0 -> SaveLayout.FLAT
            else -> SaveLayout.MIXED
        }
        return ScanResult(layout, saves, skipped)
    }

    private fun isSave(file: File) = SAVE_EXTENSIONS.any { file.name.endsWith(it, ignoreCase = true) }

    private fun stemOf(file: File) = file.name.substringBeforeLast('.')
}
