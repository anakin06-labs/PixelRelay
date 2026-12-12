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
    /** File name without `.srm`. RetroArch names a save after its game. */
    val stem: String,
    /** Path below the saves folder, with forward slashes. Identifies the save on this device. */
    val relativePath: String,
    val file: File,
) {
    val sizeBytes: Long get() = file.length()
    val lastModifiedMillis: Long get() = file.lastModified()
}

data class ScanResult(
    val layout: SaveLayout,
    val saves: List<LocalSave>,
    /** Things in the saves folder that are not `.srm` files, by relative path. Not backed up in this version. */
    val skipped: List<String>,
)

/**
 * Finds RetroArch save files by looking at the saves folder.
 *
 * RetroArch's settings file sits in `Android/data`, which other apps cannot
 * read on Android 13, so the layout is worked out from what the folder holds.
 */
object SaveScanner {
    private const val SAVE_EXTENSION = ".srm"

    fun scan(savesRoot: File): ScanResult {
        val saves = mutableListOf<LocalSave>()
        val skipped = mutableListOf<String>()
        var flat = 0
        var sorted = 0

        val top = savesRoot.listFiles()?.sortedBy { it.name } ?: emptyList()
        for (entry in top) {
            if (entry.isFile) {
                if (isSave(entry)) {
                    saves += LocalSave(null, stemOf(entry), entry.name, entry)
                    flat++
                } else {
                    skipped += entry.name
                }
                continue
            }
            val children = entry.listFiles()?.sortedBy { it.name } ?: emptyList()
            for (child in children) {
                val relative = "${entry.name}/${child.name}"
                if (child.isFile && isSave(child)) {
                    saves += LocalSave(entry.name, stemOf(child), relative, child)
                    sorted++
                } else {
                    skipped += relative
                }
            }
        }

        val layout = when {
            flat == 0 && sorted == 0 -> SaveLayout.EMPTY
            flat == 0 -> SaveLayout.BY_CORE
            sorted == 0 -> SaveLayout.FLAT
            else -> SaveLayout.MIXED
        }
        return ScanResult(layout, saves, skipped)
    }

    private fun isSave(file: File) = file.name.endsWith(SAVE_EXTENSION, ignoreCase = true)

    private fun stemOf(file: File) = file.name.dropLast(SAVE_EXTENSION.length)
}
