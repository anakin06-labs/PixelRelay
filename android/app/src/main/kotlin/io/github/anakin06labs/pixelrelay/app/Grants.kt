package io.github.anakin06labs.pixelrelay.app

/**
 * The folders a user gave an app in Android's own folder picker, as Android itself records them (PR-FIND-1). An emulator that
 * asks for its folder that way can write nowhere else, so the record says where its saves are: it is evidence, and no search
 * for a folder that looks right can say as much. It is read through the unlock, with `dumpsys activity permissions`.
 */
object Grants {
    /** One entry, of a folder or of anything else an app was given: only as Android is known to word it. */
    private val ONE = Regex("""UriPermission\{\S+ content://(\S+?)[\s\]}][^\n]*\n\s*targetUserId=\d+ sourcePkg=\S+ targetPkg=([\w.]+)(?:[ \t][^\n]*)?\n\s*mode=0x([0-9a-fA-F]+)""")
    private const val ENTRY = "UriPermission{"
    private const val FOLDER = "com.android.externalstorage.documents/tree/"
    /** The whole record where no app was given anything. */
    private val NONE = Regex("""\s*ACTIVITY MANAGER URI PERMISSIONS[^\n]*\n\s*\(nothing\)\s*""")

    /**
     * The folders these apps may write in, as paths on this device. A folder they may only read is their games', not their own. None only
     * where the record was read to its end and names none. Null where it does not say: Android words it in another way, or it is cut off.
     */
    fun written(record: String, packages: Collection<String>): List<String>? = folders(record, packages, 2).ifEmpty { if (readable(record.replace("\r", ""))) emptyList() else null }

    private fun readable(record: String): Boolean = ONE.findAll(record).count().let { read -> if (read == 0) NONE.matches(record) else read == record.split(ENTRY).size - 1 }

    /** Every folder these apps were given, their games' among them. */
    fun given(record: String, /** Null for every app there is. */ packages: Collection<String>?): List<String> = folders(record, packages, 1)

    private fun folders(record: String, packages: Collection<String>?, may: Int): List<String> = ONE.findAll(record.replace("\r", "")).mapNotNull { found ->
        val (what, app, mode) = found.destructured
        val tree = what.removePrefix(FOLDER).takeIf { it != what } ?: return@mapNotNull null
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

    /** When this app itself last opened another one, by its package. Always at its menu, and never with a game, whatever the record calls it. */
    private val byUs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** Opens an app as from the home screen. */
    fun open(context: android.content.Context, packageName: String) {
        byUs[packageName] = System.currentTimeMillis()
        runCatching { context.packageManager.getLaunchIntentForPackage(packageName)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity) }
    }
    /** Whether an app that comes up now was opened by this one. Asked once for each opening. */
    fun wasUs(packageName: String): Boolean = byUs.remove(packageName)?.let { System.currentTimeMillis() - it < 30_000 } == true

    /** One task of the record: what it was opened with, who opened it, and when it was last in use, in the device's own count. */
    private class Task(val intent: String, val calledBy: String?, val activeAt: Long?)

    /** How long an app takes at most from being handed a game to opening its game screen itself. */
    private const val HANDED_ON = 10_000L

    /**
     * Of the app's newest task. Null when the record has none. Some are handed the game on one screen and then open another themselves,
     * for a second display: that one has no file, and the task before it names the game, when it was in use just before. One that is older
     * says nothing: the game may have been picked in the app itself since.
     */
    fun how(record: String, packageName: String): How? {
        val tasks = mutableListOf<Task>(); var intent: String? = null; var by: String? = null; var at: Long? = null
        fun done() { intent?.let { tasks += Task(it, by, at) }; intent = null; by = null; at = null }
        for (line in record.replace("\r", "").lineSequence().map { it.trim() }) when {
            line.startsWith("* Recent #") -> done()
            line.startsWith("intent={") -> { if (intent != null) done(); intent = line }
            line.startsWith("lastActiveTime=") -> at = line.removePrefix("lastActiveTime=").substringBefore(' ').toLongOrNull()
            else -> CALLED.find(line)?.let { by = it.groupValues[1] }
        }
        done()
        val own = tasks.filter { " cmp=$packageName/" in it.intent }; val newest = own.firstOrNull() ?: return null
        val file = fileOf(newest.intent)
        val handed = own.getOrNull(1)?.takeIf { before -> file == null && !atMenu(newest.intent) && newest.calledBy == packageName && newest.activeAt != null && before.activeAt != null && newest.activeAt - before.activeAt in 0..HANDED_ON }
        return How(!atMenu(newest.intent), file ?: handed?.takeIf { !atMenu(it.intent) }?.let { fileOf(it.intent) })
    }
    private val CALLED = Regex("mCallingPackage=(\\S+)")
    private fun atMenu(intent: String) = "android.intent.category.LAUNCHER" in intent || "android.intent.category.HOME" in intent
    private fun fileOf(intent: String): String? = Regex(" dat=(\\S+)").find(intent)?.groupValues?.get(1)?.let(::path)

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
