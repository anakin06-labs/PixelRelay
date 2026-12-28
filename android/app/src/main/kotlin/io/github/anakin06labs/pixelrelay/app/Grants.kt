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
    fun given(record: String, /** Null for every app there is. */ packages: Collection<String>?): List<String> = folders(record, packages, 1)

    private fun folders(record: String, packages: Collection<String>?, may: Int): List<String> = ONE.findAll(record.replace("\r", "")).mapNotNull { found ->
        val (tree, app, mode) = found.destructured
        if (packages != null && app !in packages || (mode.toIntOrNull(16) ?: 0) and may == 0) return@mapNotNull null
        val place = runCatching { java.net.URLDecoder.decode(tree, "UTF-8") }.getOrNull() ?: return@mapNotNull null
        val volume = place.substringBefore(':'); val below = place.substringAfter(':', "").trim('/')
        if (volume.isEmpty() || ".." in below.split('/')) return@mapNotNull null
        (if (volume == "primary") "/storage/emulated/0" else "/storage/$volume") + if (below.isEmpty()) "" else "/$below"
    }.distinct().toList()
}

/**
 * How an app was opened, as Android itself records it (PR-DISKO-1.7), read through the unlock with `dumpsys activity recents`: from
 * the home screen, so at its menu; or by another app, as a front end starts a game, and then often with the very file.
 */
object Opened {
    /** [byAnother]: another app started it, and not at its menu. [file]: the game's file as a path on this device, where the record has it. */
    data class How(val byAnother: Boolean, val file: String?)

    /** Of the app's newest task. Null when the record has none. */
    fun how(record: String, packageName: String): How? {
        val said = record.replace("\r", "").lineSequence().map { it.trim() }.firstOrNull { it.startsWith("intent={") && " cmp=$packageName/" in it } ?: return null
        val data = Regex(" dat=(\\S+)").find(said)?.groupValues?.get(1)
        return How("android.intent.category.LAUNCHER" !in said && "android.intent.category.HOME" !in said, data?.let(::path))
    }

    /** The file an address means: a plain one, or one of Android's own file picker. Null for any other, which says nothing of where the file is. */
    private fun path(address: String): String? = runCatching {
        when {
            address.startsWith("file://") -> java.net.URLDecoder.decode(address.removePrefix("file://").replace("+", "%2B"), "UTF-8")
            address.startsWith("content://com.android.externalstorage.documents/") -> {
                val place = java.net.URLDecoder.decode(address.substringAfterLast("/document/").replace("+", "%2B"), "UTF-8")
                val volume = place.substringBefore(':'); val below = place.substringAfter(':', "")
                if (volume.isEmpty() || below.isEmpty() || ".." in below.split('/')) null else (if (volume == "primary") "/storage/emulated/0" else "/storage/$volume") + "/" + below
            }
            else -> null
        }
    }.getOrNull()
}
