package io.github.anakin06labs.pixelrelay.app

/**
 * The folders a user gave an app in Android's own folder picker, as Android itself records them (PR-FIND-1). An emulator that
 * asks for its folder that way can write nowhere else, so the record says where its saves are: it is evidence, and no search
 * for a folder that looks right can say as much. It is read through the unlock, with `dumpsys activity permissions`.
 */
object Grants {
    private val ONE = Regex("""UriPermission\{\S+ content://com\.android\.externalstorage\.documents/tree/(\S+?)[\s\]}][^\n]*\n\s*targetUserId=\d+ sourcePkg=\S+ targetPkg=(\S+)[^\n]*\n\s*mode=0x([0-9a-fA-F]+)""")

    /** The folders these apps may write in, as paths on this device. A folder they may only read is their games', not their own. */
    fun written(record: String, packages: Collection<String>): List<String> = folders(record, packages, 2)

    /** Every folder these apps were given, their games' among them. */
    fun given(record: String, packages: Collection<String>): List<String> = folders(record, packages, 1)

    private fun folders(record: String, packages: Collection<String>, may: Int): List<String> = ONE.findAll(record.replace("\r", "")).mapNotNull { found ->
        val (tree, app, mode) = found.destructured
        if (app !in packages || (mode.toIntOrNull(16) ?: 0) and may == 0) return@mapNotNull null
        val place = runCatching { java.net.URLDecoder.decode(tree, "UTF-8") }.getOrNull() ?: return@mapNotNull null
        val volume = place.substringBefore(':'); val below = place.substringAfter(':', "").trim('/')
        if (volume.isEmpty() || ".." in below.split('/')) return@mapNotNull null
        (if (volume == "primary") "/storage/emulated/0" else "/storage/$volume") + if (below.isEmpty()) "" else "/$below"
    }.distinct().toList()
}
