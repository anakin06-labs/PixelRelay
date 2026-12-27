package io.github.anakin06labs.pixelrelay.app

/**
 * A folder as it is said on a line of a list: short enough to read at a glance, from the top of the
 * storage it is on. One inside an emulator's own app storage is said from that storage down.
 */
fun shortPlace(path: String): String = when {
    "/Android/data/" in path -> (if (path.startsWith("/storage/emulated/0/")) "App storage" else "SD card app storage") +
        path.substringAfter("/Android/data/").substringAfter('/', "").let { if (it.isEmpty()) "" else "/$it" }.removePrefix("/files")
    path.startsWith("/storage/emulated/0/") -> path.removePrefix("/storage/emulated/0/")
    path.startsWith("/storage/") -> "SD card/" + path.removePrefix("/storage/").substringAfter('/', "")
    else -> path
}

/** True for an emulator whose save states the app syncs. */
fun hasStates(id: String): Boolean = id == Engine.RETROARCH || StateLines.of(id) != null
